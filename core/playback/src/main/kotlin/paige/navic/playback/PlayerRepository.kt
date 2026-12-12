/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.playback

import android.app.Application
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import paige.navic.core.common.util.Logger
import paige.navic.database.dao.AlbumDao
import paige.navic.database.entity.QueueSong
import paige.navic.database.entity.toDomainSong
import paige.navic.database.entity.toQueueSong
import paige.navic.domain.cast.CastController
import paige.navic.domain.manager.playback.AudioGainManager
import paige.navic.domain.manager.session.DownloadState
import paige.navic.domain.manager.session.SessionManager
import paige.navic.domain.manager.session.SessionState
import paige.navic.domain.manager.session.connectivity.ConnectivityManager
import paige.navic.domain.model.DomainAlbum
import paige.navic.domain.model.DomainExplicitStatus
import paige.navic.domain.model.DomainRadio
import paige.navic.domain.model.DomainSong
import paige.navic.domain.model.DomainSongCollection
import paige.navic.domain.model.queue.QueueState
import paige.navic.domain.model.state.PlaybackOutput
import paige.navic.domain.model.state.PlayerUiState
import paige.navic.domain.repository.PlayerStateRepository
import paige.navic.domain.repository.QueueRepository
import paige.navic.domain.repository.SongRepository
import paige.navic.playback.exoplayer.ExoControllerHandler
import paige.navic.playback.exoplayer.impl.cache.StreamCacheManager
import paige.navic.playback.exoplayer.toBareMediaItem
import paige.navic.playback.exoplayer.toMediaItem
import paige.navic.playback.model.PendingQueueReplaceAction
import paige.navic.playback.jukebox.JukeboxClient
import paige.navic.playback.jukebox.JukeboxStatus
import paige.navic.preferences.PreferenceManager
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds


@androidx.annotation.OptIn(UnstableApi::class)
class PlayerRepository(
	private val stateRepository: PlayerStateRepository,
	private val queueRepository: QueueRepository,
	private val songRepository: SongRepository,
	private val downloadManager: DownloadState,
	private val preferenceManager: PreferenceManager,
	private val audioGainManager: AudioGainManager,
	private val application: Application,
	private val albumDao: AlbumDao,
	private val sessionManager: SessionManager,
	private val notifier: PlaybackNotifier,
	private val streamCacheManager: StreamCacheManager,
	private val connectivityManager: ConnectivityManager,
	private val playbackThread: PlaybackThread,
	val castController: CastController,
	private val sessionToken: SessionToken,
	private val playbackSignals: PlaybackSignals,
	private val jukeboxClient: JukeboxClient
) {
	private val _uiState = MutableStateFlow(PlayerUiState())
	val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()
	private val scope = CoroutineScope(playbackThread.dispatcher)
	val queueState: StateFlow<QueueState> = queueRepository.state

	private val _pendingReplaceAction = MutableStateFlow<PendingQueueReplaceAction?>(null)
	val pendingReplaceAction: StateFlow<PendingQueueReplaceAction?> =
		_pendingReplaceAction.asStateFlow()

	val isCasting: Boolean
		get() = castController.isCasting

	fun shouldConfirmQueueReplace(): Boolean =
		queueRepository.state.value.size > 0 && uiState.value.isQueueModified

	private fun markQueueModified(modified: Boolean = true) {
		_uiState.update { it.copy(isQueueModified = modified) }
	}

	// ---- server (jukebox) output -------------------------------------------
	//
	// When output == Server the phone player is paused and the queue is mirrored
	// to the music server's own audio output over the Subsonic jukebox API. The
	// queue of record stays in QueueRepository, so switching back to the phone
	// needs no round trip.

	private var jukeboxPollJob: Job? = null

	private val isServerOutput: Boolean
		get() = _uiState.value.output == PlaybackOutput.Server

	private fun setJukeboxError(message: String?) {
		_uiState.update { it.copy(jukeboxError = message) }
	}

	/** Fold a server status into the UI state the now playing screen renders. */
	private fun applyJukeboxStatus(status: JukeboxStatus) {
		val queue = queueRepository.state.value
		val index = status.currentIndex.takeIf { it in queue.ids.indices }
			?: _uiState.value.currentIndex
		val song = queue.songAt(index)?.toDomainSong() ?: _uiState.value.currentSong
		val durationMs = song?.duration?.inWholeMilliseconds ?: 0L
		val progress = if (durationMs > 0L && status.position > 0) {
			(status.position * 1000f / durationMs).coerceIn(0f, 1f)
		} else {
			0f
		}
		_uiState.update {
			it.copy(
				currentIndex = index,
				currentSong = song ?: it.currentSong,
				isPaused = !status.playing,
				progress = progress,
				isLoading = false
			)
		}
	}

	private suspend fun pushQueueToServer(
		songs: List<QueueSong>,
		index: Int,
		offsetSeconds: Int = 0
	) {
		if (songs.isEmpty()) {
			jukeboxClient.clear()
			_uiState.update { it.copy(isPaused = true, isLoading = false) }
			return
		}
		applyJukeboxStatus(jukeboxClient.set(songs.map { it.id }))
		val target = index.coerceIn(0, songs.size - 1)
		applyJukeboxStatus(jukeboxClient.skip(target, offsetSeconds))
		applyJukeboxStatus(jukeboxClient.start())
	}

	/**
	 * Append songs to the server's playlist, starting it if it was idle. The
	 * local queue is kept in step so the polled server index maps onto it.
	 */
	private suspend fun enqueueOnServer(songs: List<QueueSong>, isUserAction: Boolean) {
		if (songs.isEmpty()) return
		val queue = queueRepository.state.value
		val wasEmpty = queue.size == 0
		val merged = queue.songs + songs
		queueRepository.replace(merged.map { it.id }, merged)

		val failure = runCatching {
			if (wasEmpty) {
				pushQueueToServer(songs, 0)
			} else {
				applyJukeboxStatus(jukeboxClient.add(songs.map { it.id }))
			}
		}.exceptionOrNull()
		if (failure != null) setJukeboxError(failure.message ?: "Could not add to the server queue")
		if (isUserAction) markQueueModified(true)
	}

	private fun startJukeboxPolling() {
		jukeboxPollJob?.cancel()
		jukeboxPollJob = scope.launch {
			while (isServerOutput) {
				runCatching { jukeboxClient.status() }
					.onSuccess { applyJukeboxStatus(it) }
					.onFailure { setJukeboxError(it.message ?: "Lost contact with the server's player") }
				delay(2.seconds)
			}
		}
	}

	private fun stopJukeboxPolling() {
		jukeboxPollJob?.cancel()
		jukeboxPollJob = null
	}

	/** Hand the current queue over to the server's audio output. */
	fun useServerOutput() = launch {
		val state = _uiState.value
		val queue = queueRepository.state.value
		if (queue.size == 0) {
			setJukeboxError("Nothing in the queue to play on the server")
			return@launch
		}
		if (queue.songs.any { it.id.startsWith("radio_") }) {
			setJukeboxError("Radio streams cannot be played on the server")
			return@launch
		}
		if (!jukeboxClient.isConfigured) {
			setJukeboxError("This account cannot control the server's player")
			return@launch
		}

		val index = state.currentIndex.coerceAtLeast(0)
		val offsetSeconds = state.currentSong?.let { song ->
			(state.progress * song.duration.inWholeMilliseconds / 1000L).toInt()
		} ?: 0

		controller?.pause()
		_uiState.update {
			it.copy(output = PlaybackOutput.Server, isLoading = true, jukeboxError = null)
		}

		val failure = runCatching {
			pushQueueToServer(queue.songs, index, offsetSeconds)
		}.exceptionOrNull()
		if (failure != null) {
			Logger.w("MediaPlayer", "Jukebox unavailable: ${failure.message}")
			_uiState.update {
				it.copy(
					output = PlaybackOutput.Phone,
					isLoading = false,
					jukeboxError = failure.message ?: "Could not start server playback"
				)
			}
			return@launch
		}
		startJukeboxPolling()
	}

	/** Take playback back on this device, stopping the server's player. */
	fun usePhoneOutput() = launch {
		if (!isServerOutput) return@launch
		stopJukeboxPolling()
		runCatching {
			jukeboxClient.stop()
			jukeboxClient.clear()
		}
		_uiState.update {
			it.copy(
				output = PlaybackOutput.Phone,
				isPaused = true,
				isLoading = false,
				jukeboxError = null
			)
		}
	}

	private val controllerFuture by lazy {
		MediaController.Builder(
			application,
			sessionToken
		)
			.setApplicationLooper(playbackThread.looper)
			.buildAsync()
	}

	private val controller: MediaController?
		get() = controllerFuture
			.takeIf { it.isDone }
			?.let { runCatching { it.get() }.getOrNull() }

	private var controllerHandler: ExoControllerHandler? = null

	// just because I hate writing boilerplate every single line
	private fun launch(
		context: CoroutineContext = playbackThread.dispatcher,
		block: suspend CoroutineScope.() -> Unit
	) {
		scope.launch(
			context = context,
			block = block
		)
	}

	init {
		connectService()
	}

	fun playNow(song: QueueSong, force: Boolean = false) {
		playNow(listOf(song), 0, force)
	}

	fun playNow(collection: DomainSongCollection, startIndex: Int = 0, force: Boolean = false) {
		if (!force && shouldConfirmQueueReplace()) {
			_pendingReplaceAction.value =
				PendingQueueReplaceAction.Collection(collection, startIndex)
			return
		}
		playNow(
			(if (collection is DomainAlbum) collection.songs.sortedWith(
				compareBy(
					{ it.discNumber },
					{ it.trackNumber }
				)
			) else collection.songs).map { it.toQueueSong() },
			startIndex,
			force = true
		)
	}

	fun playNow(songs: List<QueueSong>, startIndex: Int = 0, force: Boolean = false) {
		if (!force && shouldConfirmQueueReplace()) {
			_pendingReplaceAction.value = PendingQueueReplaceAction.SongList(songs, startIndex)
			return
		}
		if (songs.isEmpty()) {
			playNowInternal(emptyList(), 0)
			return
		}

		val index = startIndex.coerceIn(0, songs.size - 1)
		val seed = songs[index]

		if (isServerOutput) {
			launch {
				queueRepository.replace(songs.map { it.id }, songs)
				val failure = runCatching { pushQueueToServer(songs, index) }.exceptionOrNull()
				if (failure != null) {
					setJukeboxError(failure.message ?: "Could not start server playback")
				} else {
					markQueueModified(false)
				}
			}
			return
		}

		// the lazy seed-then-prepend flow makes the media session see an
		// inconsistent timeline while a cast player is attached, so batch it
		if (castController.isCasting) {
			playNowInternal(songs, index)
			return
		}
		val token = startImmediate(seed)
		if (songs.size > 1) {
			completeLazyQueue(token, songs, seed.id)
		}
	}

	private var lastQueueSnapshot: SavedQueueSnapshot? = null
	private var isRestoring = false
	private var queueLoadGeneration = 0L

	@Volatile
	private var isQueueLoading = false

	@Volatile
	private var isAutoFillingQueue = false

	private fun startImmediate(song: QueueSong): Long {
		val token = ++queueLoadGeneration
		isQueueLoading = false
		launch {
			if (token != queueLoadGeneration) return@launch
			lastQueueSnapshot = null
			markQueueModified(false)
			queueRepository.replace(listOf(song.id), listOf(song))

			controller?.let { player ->
				player.setMediaItem(song.toMediaItem(application))
				player.prepare()
				player.play()
			}
		}
		return token
	}

	fun playNowImmediate(song: QueueSong, force: Boolean = false): Long {
		if (!force && shouldConfirmQueueReplace()) return -1L
		if (isServerOutput) {
			launch {
				queueRepository.replace(listOf(song.id), listOf(song))
				val failure = runCatching {
					pushQueueToServer(listOf(song), 0)
				}.exceptionOrNull()
				if (failure != null) setJukeboxError(failure.message ?: "Could not start server playback")
			}
			return ++queueLoadGeneration
		}
		return startImmediate(song)
	}

	fun completeLazyQueue(token: Long, songs: List<QueueSong>, seedId: String) = launch {
		// the whole queue went to the server in one call already
		if (isServerOutput) return@launch
		if (token != queueLoadGeneration) return@launch

		val seedIndex = songs.indexOfFirst { it.id == seedId }
		if (seedIndex < 0) return@launch

		val player = controller ?: return@launch
		if (player.currentMediaItem?.mediaId != seedId) return@launch

		val head = songs.subList(0, seedIndex)
		val tail = songs.subList(seedIndex + 1, songs.size)
		val (headItems, tailItems) = withContext(Dispatchers.Default) {
			head.map { it.toMediaItem(application) } to tail.map { it.toMediaItem(application) }
		}
		if (token != queueLoadGeneration) return@launch

		isQueueLoading = true
		try {
			if (headItems.isNotEmpty()) player.addMediaItems(0, headItems)
			if (tailItems.isNotEmpty()) player.addMediaItems(seedIndex + 1, tailItems)

			queueRepository.replace(songs.map { it.id }, songs)

			// let the session apply the new timeline before syncing it back
			withTimeoutOrNull(2.seconds) {
				while (player.mediaItemCount != songs.size) delay(10.milliseconds)
			}
		} finally {
			if (token == queueLoadGeneration) isQueueLoading = false
		}

		if (token != queueLoadGeneration) return@launch
		controllerHandler?.refreshQueue()
		checkAndAutoFillQueue()
	}

	private fun playNowInternal(songs: List<QueueSong>, startIndex: Int) =
		launch {
			queueLoadGeneration++
			isQueueLoading = false
			lastQueueSnapshot = null
			markQueueModified(false)
			val index = startIndex.coerceIn(0, (songs.size - 1).coerceAtLeast(0))
			val items = withContext(Dispatchers.Default) { songs.map { it.toMediaItem(application) } }
			queueRepository.replace(songs.map { it.id }, songs)

			controller?.let { player ->
				if (songs.isEmpty()) {
					player.clearMediaItems()
				} else {
					player.setMediaItems(items, index, 0L)
					player.prepare()
					player.play()
				}
			}
			checkAndAutoFillQueue()
		}

	fun togglePlay() {
		if (isServerOutput) {
			launch { toggleJukeboxPlay() }
			return
		}
		if (!uiState.value.isPaused) {
			pause()
		} else {
			resume()
		}
	}

	private suspend fun toggleJukeboxPlay() {
		val wasPlaying = !_uiState.value.isPaused
		runCatching {
			if (wasPlaying) jukeboxClient.stop() else jukeboxClient.start()
		}.onSuccess { applyJukeboxStatus(it) }
			.onFailure { setJukeboxError(it.message ?: "Could not reach the server's player") }
	}

	/** Move the server's playlist cursor by [delta] tracks, clamped to it. */
	private suspend fun skipOnServer(delta: Int) {
		val queue = queueRepository.state.value
		val current = _uiState.value.currentIndex
		val target = (current + delta).coerceIn(0, (queue.size - 1).coerceAtLeast(0))
		runCatching { applyJukeboxStatus(jukeboxClient.skip(target)) }
			.onFailure { setJukeboxError(it.message ?: "Could not skip on the server") }
	}

	fun checkAndAutoFillQueue() {
		if (!preferenceManager.autoFillQueue) return
		if (isAutoFillingQueue) return

		val queue = queueRepository.state.value
		if (queue.size == 0) return
		if (isRestoring) return

		val displayIdx = queue.displayIndex(uiState.value.currentIndex)

		if (queue.songAtDisplay(displayIdx)?.id?.startsWith("radio_") == true) return

		val remainingCount = queue.size - displayIdx

		if (remainingCount <= 1) {
			val token = queueLoadGeneration
			isAutoFillingQueue = true

			launch {
				try {
					val seedIds = queue.displaySongs()
						.take(displayIdx + 1)
						.takeLast(10)
						.reversed()
						.map { it.id }
					val excludeIds = queue.displaySongs().takeLast(200).map { it.id }

					val nextSong = withContext(Dispatchers.IO) {
						if (seedIds.isNotEmpty()) {
							songRepository.getRecommendationForSeeds(seedIds, excludeIds)
						} else {
							songRepository.getRandomSongsList(1).firstOrNull()
						}
					}

					if (token != queueLoadGeneration) return@launch

					if (nextSong != null) {
						playbackSignals.markAutoFilled(nextSong.id)
						appendQueueSongs(listOf(nextSong), notify = false, isUserAction = false)
					}
				} catch (e: CancellationException) {
					throw e
				} catch (e: Exception) {
					Logger.e("AutoFill", "failed: ${e.message}")
				} finally {
					isAutoFillingQueue = false
					if (token != queueLoadGeneration) {
						checkAndAutoFillQueue()
					}
				}
			}
		}
	}

	fun checkDuplicate(
		songId: String,
		preferenceManager: PreferenceManager
	): Boolean {
		return !preferenceManager.shushQueueDuplicateDialog &&
			queueRepository.state.value.ids.any { it == songId }
	}

	suspend fun restoreState(controller: MediaController) {
		sessionManager.sessionState.first { it is SessionState.Authenticated }

		val savedState = stateRepository.getSavedState()
		if (controller.mediaItemCount > 0) {
			queueRepository.markReady()
			controllerHandler?.updatePlaybackState()
			return
		}

		// filter out songs that no longer exist before building the timeline
		isRestoring = true
		val restored = withContext(Dispatchers.IO) {
			queueRepository.loadRemapped(currentIndex = savedState.currentIndex)
		}
		if (restored.queueIds.isEmpty()) {
			isRestoring = false
			controllerHandler?.updatePlaybackState()
			return
		}

		val index = restored.currentIndex.takeIf { it in restored.queueIds.indices } ?: 0

		// resolve only what's needed to start, the rest is filled in by the controller
		val currentSong = restored.queueIds.getOrNull(index)?.let { id ->
			withContext(Dispatchers.IO) {
				songRepository.getQueueSongsByIds(listOf(id)).firstOrNull()
			}
		}
		currentSong?.let(queueRepository::rememberSong)

		// only keep the saved position if the current song survived the remap
		val positionMs = if (restored.currentIndex >= 0) {
			val durationMs = currentSong?.duration?.inWholeMilliseconds ?: 0L
			(savedState.progress * durationMs).toLong().coerceAtLeast(0L)
		} else {
			0L
		}

		val mediaItems = withContext(Dispatchers.Default) {
			restored.queueIds.mapIndexed { itemIndex, id ->
				if (itemIndex == index && currentSong != null) currentSong.toMediaItem(application)
				else id.toBareMediaItem()
			}
		}

		_uiState.value = PlayerUiState(
			currentSong = currentSong?.toDomainSong(),
			currentIndex = index,
			isPaused = true,
			repeatMode = savedState.repeatMode,
			progress = savedState.progress,
			preservePitch = savedState.preservePitch,
			playbackSpeed = savedState.playbackSpeed,
			playbackBitrate = savedState.playbackBitrate,
			playbackBitDepth = savedState.playbackBitDepth,
			playbackSampleRate = savedState.playbackSampleRate,
			playbackMimeType = savedState.playbackMimeType,
			isTranscode = savedState.isTranscode
		)

		if (restored.shuffleEnabled) {
			controllerHandler?.pushOrder(restored.shuffleOrder)
		}
		controller.apply {
			// anchor the restored song at the head of the generated shuffle order
			setMediaItems(mediaItems, index, 0L)

			this.shuffleModeEnabled = restored.shuffleEnabled
			this.repeatMode = savedState.repeatMode
			this.playbackParameters = PlaybackParameters(
				savedState.playbackSpeed,
				if (savedState.preservePitch) 1f else savedState.playbackSpeed
			)
		}

		controller.seekTo(index, positionMs)
		controller.prepare()
		checkAndAutoFillQueue()

		// the controller fills the queue in progressively, only then persist it again
		launch {
			queueRepository.state.first { queue ->
				val count = controller.mediaItemCount
				count > 0 && queue.ids.size == count && queue.songs.size == count
			}
			isRestoring = false
			// the restored items only carry a bare uri, fill in their metadata
			controllerHandler?.refreshQueue()
		}
	}

	private fun observeAndSaveState() = launch {
		uiState
			.distinctUntilChanged { old, new ->
				old.currentIndex == new.currentIndex &&
					old.isPaused == new.isPaused &&
					old.repeatMode == new.repeatMode &&
					old.isQueueModified == new.isQueueModified
			}
			.collect { state ->
				// don't persist a queue that is still being restored
				if (isRestoring) return@collect
				stateRepository.setState(state)
			}
	}

	private fun connectService() {
		controllerFuture.addListener(
			{ setupController() },
			MoreExecutors.directExecutor()
		)
	}

	private fun setupController() = launch {
		controller?.let { controller ->
			controller.addListener(
				ExoControllerHandler(
					context = application,
					controller = controller,
					state = _uiState,
					preferenceManager = preferenceManager,
					downloadManager = downloadManager,
					sessionManager = sessionManager,
					audioGainManager = audioGainManager,
					streamCacheManager = streamCacheManager,
					connectivityManager = connectivityManager,
					albumDao = albumDao,
					songRepository = songRepository,
					queueRepository = queueRepository,
					castController = castController,
					requestAutoFill = ::checkAndAutoFillQueue,
					isRestoring = { isRestoring },
					isQueueLoading = { isQueueLoading }
				).also { handler ->
					controllerHandler = handler
					restoreState(controller)
					observeAndSaveState()
				}
			)
			downloadManager.awaitLoaded()
		}
	}

	fun addToQueueSingle(song: QueueSong, notify: Boolean = true) = launch {
		if (isServerOutput) {
			enqueueOnServer(listOf(song), isUserAction = true)
			if (notify) notifier.addedToQueue()
			return@launch
		}
		controller?.addMediaItem(song.toMediaItem(application))
		markQueueModified(true)
		if (notify) notifier.addedToQueue()
	}

	fun appendQueue(collection: DomainSongCollection, notify: Boolean = true) = launch {
		val songs = withContext(Dispatchers.Default) {
			(if (collection is DomainAlbum) collection.songs.sortedWith(
				compareBy(
					{ it.discNumber },
					{ it.trackNumber }
				)
			) else collection.songs).map { it.toQueueSong() }
		}
		appendQueueSongs(songs, notify)
	}

	fun appendQueue(songs: List<QueueSong>, notify: Boolean = true) = launch {
		appendQueueSongs(songs, notify)
	}

	private suspend fun appendQueueSongs(
		songs: List<QueueSong>,
		notify: Boolean,
		isUserAction: Boolean = true
	) {
		if (isServerOutput) {
			enqueueOnServer(songs, isUserAction)
			if (notify) notifier.addedToQueue()
			return
		}
		val items = withContext(Dispatchers.Default) { songs.map { it.toMediaItem(application) } }
		queueRepository.rememberSongs(songs)
		controller?.addMediaItems(items)
		if (isUserAction) markQueueModified(true)
		if (notify) notifier.addedToQueue()
	}

	fun removeFromQueue(index: Int) = launch {
		val normalIndex = queueRepository.state.value.normalIndex(index)
		if (isServerOutput) {
			val queue = queueRepository.state.value
			val remaining = queue.songs.filterIndexed { position, _ -> position != normalIndex }
			queueRepository.replace(remaining.map { it.id }, remaining)
			val current = _uiState.value.currentIndex
			val target = when {
				current > normalIndex -> current - 1
				current == normalIndex -> current
				else -> current
			}
			val failure = runCatching {
				if (remaining.isEmpty()) {
					jukeboxClient.clear()
					_uiState.update { it.copy(currentSong = null, currentIndex = -1, isPaused = true) }
				} else {
					pushQueueToServer(remaining, target.coerceAtLeast(0))
				}
			}.exceptionOrNull()
			if (failure != null) setJukeboxError(failure.message ?: "Could not edit the server queue")
			markQueueModified(true)
			return@launch
		}
		val player = controller
		player?.removeMediaItem(normalIndex)
		markQueueModified(true)
	}

	fun moveQueueItem(fromIndex: Int, toIndex: Int) = launch {
		val queue = queueRepository.state.value
		if (fromIndex == toIndex ||
			fromIndex !in 0 until queue.size ||
			toIndex !in 0 until queue.size
		) return@launch

		if (isServerOutput) {
			// jukeboxControl has no move, so resend the reordered playlist
			val reordered = queue.songs.toMutableList().apply {
				add(toIndex, removeAt(fromIndex))
			}
			queueRepository.replace(reordered.map { it.id }, reordered)
			val failure = runCatching {
				pushQueueToServer(reordered, _uiState.value.currentIndex.coerceAtLeast(0))
			}.exceptionOrNull()
			if (failure != null) setJukeboxError(failure.message ?: "Could not reorder the server queue")
			markQueueModified(true)
			return@launch
		}

		if (queue.isShuffled) {
			queueRepository.moveDisplay(fromIndex, toIndex)
			controllerHandler?.pushOrder(queueRepository.state.value.shuffleOrder)
		} else {
			controller?.moveMediaItem(fromIndex, toIndex)
		}
		markQueueModified(true)
	}

	fun clearQueue() = launch {
		if (isServerOutput) {
			runCatching { jukeboxClient.clear() }
			queueRepository.clear()
			_uiState.update {
				it.copy(currentSong = null, currentIndex = -1, progress = 0f, isPaused = true)
			}
			markQueueModified(false)
			return@launch
		}
		queueLoadGeneration++
		isQueueLoading = false
		val currentState = uiState.value
		val queue = queueRepository.state.value
		if (queue.size == 0) return@launch

		val activeSong = queue.songAt(currentState.currentIndex)
			?: queue.songAtDisplay(queue.displayIndex(currentState.currentIndex))
			?: return@launch

		lastQueueSnapshot = SavedQueueSnapshot(
			queue = queue,
			currentIndex = currentState.currentIndex,
			progress = currentState.progress,
			isPaused = currentState.isPaused,
			currentSong = currentState.currentSong?.toQueueSong(),
			isQueueModified = currentState.isQueueModified
		)

		if (queue.size > 1) {
			val player = controller
			if (player != null) {
				val currentMediaIdx = player.currentMediaItemIndex
				val totalCount = player.mediaItemCount
				if (totalCount > 1 && currentMediaIdx in 0 until totalCount) {
					if (currentMediaIdx + 1 < totalCount) {
						player.removeMediaItems(currentMediaIdx + 1, totalCount)
					}
					if (currentMediaIdx > 0) {
						player.removeMediaItems(0, currentMediaIdx)
					}
				}
			}
			queueRepository.replace(listOf(activeSong.id), listOf(activeSong))
		} else {
			controller?.clearMediaItems()
			queueRepository.clear()
		}
		markQueueModified(false)

		notifier.queueCleared { restoreQueueState() }
	}

	private fun restoreQueueState() = launch {
		val snapshot = lastQueueSnapshot ?: return@launch
		lastQueueSnapshot = null

		snapshot.currentSong?.let(queueRepository::rememberSong)
		queueRepository.restore(snapshot.queue)
		markQueueModified(snapshot.isQueueModified)

		val player = controller ?: return@launch
		val items = withContext(Dispatchers.Default) {
			snapshot.queue.songs.map { it.toMediaItem(application) }
		}
		if (items.isEmpty()) return@launch

		val index = snapshot.currentIndex.coerceIn(0, items.size - 1)

		player.apply {
			setMediaItems(items, index, 0L)
			this.shuffleModeEnabled = snapshot.queue.shuffleEnabled
		}
		if (snapshot.queue.shuffleEnabled) {
			controllerHandler?.pushOrder(snapshot.queue.shuffleOrder)
		}

		val songDurationMs = items.getOrNull(index)?.mediaMetadata?.durationMs ?: 0L
		val positionMs = if (songDurationMs > 0) {
			(snapshot.progress * songDurationMs).toLong()
		} else {
			0L
		}

		player.seekTo(index, positionMs)
		player.prepare()
		if (!snapshot.isPaused) {
			player.play()
		}
		checkAndAutoFillQueue()
	}

	/**
	 * play song at specified timeline index
	 *
	 * @param index timeline index (that means the normal queue)
	 * @param restart whether playback should restart from the beginning,
	 * if the provided index doesn't differ from the current index
	 */
	fun playAt(index: Int, restart: Boolean = false) = launch {
		if (isServerOutput) {
			runCatching { applyJukeboxStatus(jukeboxClient.skip(index)) }
				.onFailure { setJukeboxError(it.message ?: "Could not skip on the server") }
			return@launch
		}
		val controller = controller ?: return@launch
		if (controller.currentMediaItemIndex == index && !restart) return@launch

		if (index in 0 until controller.mediaItemCount) {
			playbackSignals.markManualNavigation()
			controller.seekTo(index, 0L)
			controller.play()
		}
	}

	fun playNextSingle(song: QueueSong) = launch {
		val player = controller ?: return@launch
		val item = song.toMediaItem(application)

		val insertAt = player.nextInsertIndex()

		queueRepository.rememberSong(song)
		player.addMediaItem(insertAt, item)
		controllerHandler?.pushOrder(queueRepository.state.value.shuffleOrder)
		markQueueModified(true)
		notifier.playNext()
	}

	fun playNext(collection: DomainSongCollection) = launch {
		val (items, songs) = withContext(Dispatchers.Default) {
			val collectionSongs =
				if (collection is DomainAlbum) collection.songs.sortedWith(
					compareBy(
						{ it.discNumber },
						{ it.trackNumber }
					)) else collection.songs
			val newCollection = collectionSongs.map { it.toQueueSong() }
			newCollection.map { it.toMediaItem(application) } to newCollection
		}
		val player = controller ?: return@launch
		val insertAt = player.nextInsertIndex()

		queueRepository.rememberSongs(songs)
		player.addMediaItems(insertAt, items)
		controllerHandler?.pushOrder(queueRepository.state.value.shuffleOrder)
		markQueueModified(true)
		notifier.playNext()
	}

	fun playNext(songs: List<QueueSong>) = launch {
		if (songs.isEmpty()) return@launch
		val player = controller ?: return@launch
		val items = withContext(Dispatchers.Default) { songs.map { it.toMediaItem(application) } }
		val insertAt = player.nextInsertIndex()

		queueRepository.rememberSongs(songs)
		player.addMediaItems(insertAt, items)
		controllerHandler?.pushOrder(queueRepository.state.value.shuffleOrder)
		markQueueModified(true)
		notifier.playNext()
	}

	private fun MediaController.nextInsertIndex(): Int {
		val current = currentMediaItemIndex
		if (current == C.INDEX_UNSET) return 0
		// the cast timeline is unshuffled, so its successor comes from the order
		// the cast player published
		if (castController.isCasting && shuffleModeEnabled) {
			val order = castController.castShuffleOrder.value
			val position = order.indexOf(current)
			if (order.size == mediaItemCount && position >= 0) {
				return order.getOrNull(position + 1) ?: mediaItemCount
			}
		}
		val next = currentTimeline.getNextWindowIndex(
			current,
			Player.REPEAT_MODE_OFF,
			shuffleModeEnabled
		)
		return if (next == C.INDEX_UNSET) mediaItemCount else next
	}

	fun playInstantMix(seed: QueueSong, force: Boolean = false) = this@PlayerRepository.launch {
		if (!force && shouldConfirmQueueReplace()) {
			_pendingReplaceAction.value = PendingQueueReplaceAction.InstantMix(seed)
			return@launch
		}
		val similar = withContext(Dispatchers.IO) {
			songRepository.getSimilarSongs(seed.id)
		}.getOrElse {
			Logger.e("MediaPlayer", "Failed to fetch similar songs: ${it.message}")
			notifier.instantMixFailed()
			return@launch
		}
		val mix = similar.filter { it.id != seed.id }.map { it.toQueueSong() }
		if (mix.isEmpty()) {
			notifier.instantMixEmpty()
			return@launch
		}
		playNow(listOf(seed) + mix, 0, force = true)
	}

	fun playRadio(radio: DomainRadio, force: Boolean = false) = launch {
		if (!force && shouldConfirmQueueReplace()) {
			_pendingReplaceAction.value = PendingQueueReplaceAction.Radio(radio)
			return@launch
		}
		queueLoadGeneration++
		isQueueLoading = false
		val radioId = "radio_${radio.name.hashCode()}"

		val dummyRadioSong = DomainSong(
			id = radioId,
			title = radio.name,
			artistName = "Live Radio",
			albumId = "radio_album",
			albumTitle = "Live Stream",
			duration = Duration.ZERO,
			trackNumber = 1,
			coverArtId = radio.coverArtId,
			artistId = "",
			parentId = "",
			comment = null,
			discNumber = null,
			isrc = emptyList(),
			year = null,
			genre = null,
			genres = emptyList(),
			moods = emptyList(),
			bpm = null,
			contributors = emptyList(),
			playCount = 0,
			userRating = 0,
			averageRating = null,
			bitRate = null,
			bitDepth = null,
			sampleRate = null,
			audioChannelCount = null,
			replayGain = null,
			fileSize = 0,
			fileExtension = "",
			mimeType = "",
			filePath = radio.streamUrl,
			starredAt = null,
			musicBrainzId = null,
			explicitStatus = DomainExplicitStatus.Unknown,
			artists = emptyList(),
			albumArtists = emptyList(),
			isExternal = false
		).toQueueSong()

		val mediaItem = MediaItem.Builder()
			.setUri(radio.streamUrl)
			.setMediaId("radio_${radio.name.hashCode()}")
			.setLiveConfiguration(MediaItem.LiveConfiguration.Builder().build())
			.build()

		queueRepository.replace(listOf(dummyRadioSong.id), listOf(dummyRadioSong))
		markQueueModified(false)

		controller?.let { player ->
			player.stop()
			player.clearMediaItems()
			player.setMediaItem(mediaItem)
			player.prepare()
			player.play()
		}
	}

	fun onConfirmReplaceQueue() {
		val pending = _pendingReplaceAction.value ?: return
		_pendingReplaceAction.value = null
		when (pending) {
			is PendingQueueReplaceAction.SongList -> playNow(
				pending.songs,
				pending.startIndex,
				force = true
			)

			is PendingQueueReplaceAction.Collection -> playNow(
				pending.collection,
				pending.startIndex,
				force = true
			)

			is PendingQueueReplaceAction.InstantMix -> playInstantMix(pending.seed, force = true)
			is PendingQueueReplaceAction.Radio -> playRadio(pending.radio, force = true)
		}
	}

	fun onPlayNextForReplaceAction() {
		val pending = _pendingReplaceAction.value ?: return
		_pendingReplaceAction.value = null
		when (pending) {
			is PendingQueueReplaceAction.SongList -> {
				val songs = reorderSongsFromIndex(pending.songs, pending.startIndex)
				playNext(songs)
			}

			is PendingQueueReplaceAction.Collection -> {
				val sorted =
					(if (pending.collection is DomainAlbum) pending.collection.songs.sortedWith(
						compareBy({ it.discNumber }, { it.trackNumber })
					) else pending.collection.songs).map { it.toQueueSong() }
				val songs = reorderSongsFromIndex(sorted, pending.startIndex)
				playNext(songs)
			}

			is PendingQueueReplaceAction.InstantMix -> launch {
				val similar = songRepository.getSimilarSongs(pending.seed.id).getOrNull().orEmpty()
				val mix = similar.filter { it.id != pending.seed.id }.map { it.toQueueSong() }
				playNext(listOf(pending.seed) + mix)
			}

			is PendingQueueReplaceAction.Radio -> {
				playRadio(pending.radio, force = true)
			}
		}
	}

	fun onAddToQueueForReplaceAction() {
		val pending = _pendingReplaceAction.value ?: return
		_pendingReplaceAction.value = null
		when (pending) {
			is PendingQueueReplaceAction.SongList -> {
				val songs = reorderSongsFromIndex(pending.songs, pending.startIndex)
				appendQueue(songs)
			}

			is PendingQueueReplaceAction.Collection -> {
				val sorted =
					(if (pending.collection is DomainAlbum) pending.collection.songs.sortedWith(
						compareBy({ it.discNumber }, { it.trackNumber })
					) else pending.collection.songs).map { it.toQueueSong() }
				val songs = reorderSongsFromIndex(sorted, pending.startIndex)
				appendQueue(songs)
			}

			is PendingQueueReplaceAction.InstantMix -> launch {
				val similar = songRepository.getSimilarSongs(pending.seed.id).getOrNull().orEmpty()
				val mix = similar.filter { it.id != pending.seed.id }.map { it.toQueueSong() }
				appendQueue(listOf(pending.seed) + mix)
			}

			is PendingQueueReplaceAction.Radio -> {
				playRadio(pending.radio, force = true)
			}
		}
	}

	fun dismissReplaceQueueDialog() {
		_pendingReplaceAction.value = null
	}

	private fun reorderSongsFromIndex(songs: List<QueueSong>, startIndex: Int): List<QueueSong> {
		if (songs.isEmpty()) return songs
		val index = startIndex.coerceIn(0, songs.size - 1)
		if (index == 0) return songs
		return songs.subList(index, songs.size) + songs.subList(0, index)
	}

	fun pause() = launch {
		if (isServerOutput) {
			runCatching { jukeboxClient.stop() }
				.onSuccess { applyJukeboxStatus(it) }
				.onFailure { setJukeboxError(it.message ?: "Could not pause the server") }
			return@launch
		}
		controller?.pause()
	}

	fun resume() = launch {
		if (isServerOutput) {
			runCatching { jukeboxClient.start() }
				.onSuccess { applyJukeboxStatus(it) }
				.onFailure { setJukeboxError(it.message ?: "Could not resume the server") }
			return@launch
		}
		val controller = controller ?: return@launch

		if (controller.playbackState == Player.STATE_ENDED) {
			controller.seekTo(0, 0L)
		}
		controller.play()
	}

	fun next() = launch {
		if (isServerOutput) {
			skipOnServer(1)
			return@launch
		}
		val controller = controller ?: return@launch
		// under shuffle the timeline can't tell that this item still has successors
		if (controller.hasNextMediaItem() || controller.shuffleModeEnabled) {
			controller.seekToNextMediaItem()
		} else if (controller.repeatMode == Player.REPEAT_MODE_ALL && controller.mediaItemCount > 0) {
			controller.seekTo(0, 0L)
		}
	}

	fun previous() = launch {
		if (isServerOutput) {
			skipOnServer(-1)
			return@launch
		}
		val controller = controller ?: return@launch
		if (controller.currentPosition > 3000) {
			controller.seekTo(0)
		} else if (controller.hasPreviousMediaItem() || controller.shuffleModeEnabled) {
			playbackSignals.markManualNavigation()
			controller.seekToPreviousMediaItem()
		} else {
			controller.seekTo(0)
		}
	}

	fun toggleShuffle() = launch {
		if (isServerOutput) {
			setJukeboxError("Shuffle is not available while playing on the server")
			return@launch
		}
		val player = controller ?: return@launch
		val enabled = !player.shuffleModeEnabled
		queueRepository.setShuffleEnabled(enabled)
		player.shuffleModeEnabled = enabled
	}

	fun setShuffle(mode: Boolean) = launch {
		val player = controller ?: return@launch
		queueRepository.setShuffleEnabled(mode)
		if (player.shuffleModeEnabled == mode) {
			if (mode) {
				player.shuffleModeEnabled = false
				player.shuffleModeEnabled = true
			}
			return@launch
		}
		player.shuffleModeEnabled = mode
	}

	fun toggleRepeat() = launch {
		if (isServerOutput) {
			setJukeboxError("Repeat is not available while playing on the server")
			return@launch
		}
		val controller = controller ?: return@launch

		controller.repeatMode = when (controller.repeatMode) {
			Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
			Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
			else -> Player.REPEAT_MODE_OFF
		}
	}

	fun seek(normalized: Float) = launch {
		if (isServerOutput) {
			val durationMs = _uiState.value.currentSong?.duration?.inWholeMilliseconds ?: 0L
			seekOnServer((normalized.coerceIn(0f, 1f) * durationMs).toLong())
			return@launch
		}
		controllerHandler?.seek(normalized)
	}

	fun seek(positionMs: Long) = launch {
		if (isServerOutput) {
			seekOnServer(positionMs)
			return@launch
		}
		controllerHandler?.seek(positionMs)
	}

	private suspend fun seekOnServer(positionMs: Long) {
		val index = _uiState.value.currentIndex.coerceAtLeast(0)
		val offsetSeconds = (positionMs / 1000L).toInt().coerceAtLeast(0)
		runCatching { applyJukeboxStatus(jukeboxClient.skip(index, offsetSeconds)) }
			.onFailure { setJukeboxError(it.message ?: "Could not seek on the server") }
	}

	fun setPlaybackSpeed(value: Float) = launch {
		controllerHandler?.setPlaybackSpeed(value)
	}

	fun setPreservePitch(value: Boolean) = launch {
		controllerHandler?.setPreservePitch(value)
	}
}
