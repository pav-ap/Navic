/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.ui.component.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ListItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.koinInject
import paige.navic.core.ui.component.MarqueeText
import paige.navic.database.entity.DownloadEntity
import paige.navic.database.entity.DownloadStatus
import paige.navic.domain.manager.session.DownloadManager
import paige.navic.domain.manager.session.connectivity.ReachabilityFlow
import paige.navic.domain.model.DomainExplicitStatus
import paige.navic.domain.model.DomainSong
import paige.navic.domain.model.settings.ExplicitContentPlayback
import paige.navic.playback.PlayerRepository
import paige.navic.preferences.PreferenceManager
import paige.navic.ui.util.buildSongInfoString

@Composable
fun SongRow(
	modifier: Modifier = Modifier,
	song: DomainSong,
	onClick: () -> Unit,
	onLongClick: () -> Unit,
	download: DownloadEntity? = null
) {
	val preferenceManager = koinInject<PreferenceManager>()
	val reachability = koinInject<ReachabilityFlow>()
	val isReachable by reachability.isReachable.collectAsStateWithLifecycle()
	val player = koinInject<PlayerRepository>()
	val playerState by player.uiState.collectAsStateWithLifecycle()
	val downloadManager = koinInject<DownloadManager>()
	val unavailableSongs by downloadManager.unavailableSongs.collectAsStateWithLifecycle()
	val progressBySong by downloadManager.progressBySong.collectAsStateWithLifecycle()

	val isDownloaded = download?.status == DownloadStatus.DOWNLOADED
	val isDownloadUnavailable = isDownloaded && song.id in unavailableSongs
	val isCurrentTrack = playerState.currentSong?.id == song.id
	val isExplicit = song.explicitStatus == DomainExplicitStatus.Explicit
		&& preferenceManager.explicitContentPlayback != ExplicitContentPlayback.Allowed
	val maybeUnavailable = !isReachable && !isDownloaded

	ListItem(
		modifier = modifier
			.width(400.dp)
			.alpha(if (isExplicit) .5f else 1f),
		onClick = onClick,
		onLongClick = onLongClick,
		enabled = !isExplicit,
		verticalAlignment = Alignment.CenterVertically,
		content = {
			SongTitle(song = song, marquee = false, maxLines = 2)
		},
		supportingContent = {
			Column {
				MarqueeText(
					buildSongInfoString(
						song = song,
						showPlayCount = true
					)
				)
				val userRating = song.userRating
				if (userRating != null && userRating != 0) {
					SmallRatingRow(rating = userRating)
				}
			}
		},
		leadingContent = {
			CoverArt(
				coverArtId = song.coverArtId,
				modifier = Modifier.size(50.dp),
				shape = preferenceManager.coverArtShape.decreasedShape
			)
		},
		trailingContent = {
			Row(verticalAlignment = Alignment.CenterVertically) {
				SongRowIndicators(
					download = download,
					downloadProgress = progressBySong[song.id]?.percent,
					isStarred = song.starredAt != null,
					isExplicit = isExplicit,
					maybeUnavailable = maybeUnavailable,
					isDownloadUnavailable = isDownloadUnavailable,
					isCurrentTrack = isCurrentTrack,
					isPlaying = !playerState.isPaused
				)
			}
		}
	)
}
