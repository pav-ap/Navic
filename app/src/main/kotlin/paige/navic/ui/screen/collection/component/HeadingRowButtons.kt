/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.ui.screen.collection.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import paige.navic.R
import paige.navic.database.entity.DownloadStatus
import paige.navic.domain.manager.session.DownloadManager
import paige.navic.domain.manager.ui.SnackBarManager
import paige.navic.domain.model.DomainSongCollection
import paige.navic.playback.PlayerRepository
import paige.navic.ui.component.common.DownloadActionButton
import paige.navic.ui.component.common.PlayButton
import paige.navic.ui.component.common.ShuffleButton
import paige.navic.ui.component.dialog.DeleteDownloadTarget
import paige.navic.ui.component.dialog.rememberDownloadDeletionHandler

@Composable
fun CollectionDetailScreenHeadingRowButtons(
	collection: DomainSongCollection,
	showDownloadButton: Boolean = false
) {
	val player = koinInject<PlayerRepository>()
	val snackBarManager = koinInject<SnackBarManager>()
	val downloadManager = koinInject<DownloadManager>()
	val downloadDeletionHandler = rememberDownloadDeletionHandler()
	val scope = rememberCoroutineScope()

	val downloadStatus by downloadManager
		.getCollectionDownloadStatus(collection.songs.map { it.id })
		.collectAsStateWithLifecycle(initialValue = DownloadStatus.NOT_DOWNLOADED)

	Row(
		modifier = Modifier.padding(horizontal = 31.dp, vertical = 10.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(
			10.dp,
			alignment = Alignment.CenterHorizontally
		)
	) {
		val buttonShape = CircleShape
		val buttonHeight = 44.dp
		if (showDownloadButton) {
			ShuffleButton(
				onClick = {
					player.setShuffle(true)
					player.playNow(collection, collection.songs.indices.random())
				},
				enabled = collection.songs.isNotEmpty(),
				modifier = Modifier.size(width = 52.dp, height = buttonHeight),
				showLabel = false,
				shape = buttonShape,
				contentPadding = PaddingValues(0.dp)
			)
		}
		PlayButton(
			onClick = {
				player.setShuffle(false)
				player.playNow(collection)
			},
			enabled = collection.songs.isNotEmpty(),
			modifier = Modifier
				.weight(1f)
				.fillMaxWidth(),
			shape = buttonShape,
			iconSize = 25.dp,
			iconPaddingEnd = 3.dp
		)
		if (!showDownloadButton) {
			ShuffleButton(
				onClick = {
					player.setShuffle(true)
					player.playNow(collection, collection.songs.indices.random())
				},
				enabled = collection.songs.isNotEmpty(),
				modifier = Modifier
					.weight(1f)
					.fillMaxWidth(),
				shape = buttonShape,
				iconSize = 25.dp,
				iconPaddingEnd = 3.dp
			)
		}
		if (showDownloadButton) {
			DownloadActionButton(
				status = downloadStatus,
				enabled = collection.songs.isNotEmpty() ||
					(downloadStatus == DownloadStatus.DOWNLOADED || downloadStatus == DownloadStatus.DOWNLOADING),
				onDownload = {
					scope.launch {
						downloadManager.downloadCollection(collection.songs.map { it.id })
						snackBarManager.notify(R.string.notice_download_started)
					}
				},
				onCancelDownload = {
					downloadManager.cancelCollectionDownload(collection.songs.map { it.id })
				},
				onDeleteDownload = {
					downloadDeletionHandler.requestDelete(
						target = DeleteDownloadTarget.Collection.of(collection),
						notifySnackBar = true
					)
				},
				modifier = Modifier.size(width = 52.dp, height = buttonHeight),
				shape = buttonShape,
				cancelDescription = stringResource(R.string.action_cancel)
			)
		}
	}
}
