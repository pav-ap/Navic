/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.ui.component.dialog

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.koin.compose.koinInject
import paige.navic.domain.model.DomainSong
import paige.navic.playback.PlayerRepository
import paige.navic.preferences.PreferenceManager

class QueueDuplicateAction internal constructor(
	private val songId: String,
	private val player: PlayerRepository,
	private val preferenceManager: PreferenceManager
) {
	var pending by mutableStateOf<Boolean?>(null)
		private set

	fun request(playNext: Boolean, action: () -> Unit) {
		if (player.checkDuplicate(songId, preferenceManager)) {
			pending = playNext
		} else {
			action()
		}
	}

	fun confirm(onPlayNext: () -> Unit, onAddToQueue: () -> Unit) {
		if (pending == true) onPlayNext() else onAddToQueue()
		pending = null
	}

	fun dismiss() {
		pending = null
	}
}

@Composable
fun rememberQueueDuplicateAction(song: DomainSong): QueueDuplicateAction {
	val player = koinInject<PlayerRepository>()
	val preferenceManager = koinInject<PreferenceManager>()
	return remember(song.id, player, preferenceManager) {
		QueueDuplicateAction(song.id, player, preferenceManager)
	}
}

@Composable
fun QueueDuplicateActionDialog(
	action: QueueDuplicateAction,
	onPlayNext: () -> Unit,
	onAddToQueue: () -> Unit,
	onDismissRequest: () -> Unit = {}
) {
	QueueDuplicateDialog(
		showDialog = action.pending != null,
		onDismissRequest = {
			action.dismiss()
			onDismissRequest()
		},
		onConfirm = { action.confirm(onPlayNext, onAddToQueue) }
	)
}
