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
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import paige.navic.R
import paige.navic.database.entity.DownloadStatus
import paige.navic.designsystem.theme.defaultFont
import paige.navic.domain.manager.session.DownloadManager
import paige.navic.domain.manager.ui.SnackBarManager
import paige.navic.domain.model.DomainSongCollection
import paige.navic.icons.Icons
import paige.navic.icons.filled.Play
import paige.navic.icons.outlined.Shuffle
import paige.navic.playback.PlayerRepository
import paige.navic.ui.component.common.DownloadActionIcon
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
			OutlinedButton(
				modifier = Modifier.size(width = 52.dp, height = buttonHeight),
				onClick = {
					player.setShuffle(true)
					player.playNow(collection, collection.songs.indices.random())
				},
				shape = buttonShape,
				contentPadding = PaddingValues(0.dp),
				enabled = collection.songs.isNotEmpty()
			) {
				Icon(
					Icons.Outlined.Shuffle,
					contentDescription = stringResource(R.string.action_shuffle),
					modifier = Modifier.size(24.dp)
				)
			}
		}
		Button(
			modifier = Modifier
				.weight(1f)
				.fillMaxWidth(),
			onClick = {
				player.setShuffle(false)
				player.playNow(collection)
			},
			shape = buttonShape,
			enabled = collection.songs.isNotEmpty()
		) {
			Icon(
				Icons.Filled.Play,
				null,
				modifier = Modifier
					.size(25.dp)
					.padding(end = 3.dp)
			)
			Text(
				stringResource(R.string.action_play),
				maxLines = 1,
				autoSize = TextAutoSize.StepBased(
					minFontSize = 1.sp,
					maxFontSize = 15.sp
				),
				fontWeight = FontWeight.SemiBold,
				fontFamily = defaultFont(round = 100f)
			)
		}
		if (!showDownloadButton) {
			OutlinedButton(
				modifier = Modifier
					.weight(1f)
					.fillMaxWidth(),
				onClick = {
					player.setShuffle(true)
					player.playNow(collection, collection.songs.indices.random())
				},
				shape = buttonShape,
				enabled = collection.songs.isNotEmpty()
			) {
				Icon(
					Icons.Outlined.Shuffle,
					null,
					modifier = Modifier
						.size(25.dp)
						.padding(end = 3.dp)
				)
				Text(
					stringResource(R.string.action_shuffle),
					maxLines = 1,
					autoSize = TextAutoSize.StepBased(
						minFontSize = 1.sp,
						maxFontSize = 15.sp
					),
					fontWeight = FontWeight.SemiBold,
					fontFamily = defaultFont(round = 100f)
				)
			}
		}
		if (showDownloadButton) {
			OutlinedButton(
				modifier = Modifier.size(width = 52.dp, height = buttonHeight),
				onClick = {
					scope.launch {
						when (downloadStatus) {
							DownloadStatus.NOT_DOWNLOADED, DownloadStatus.FAILED -> {
								downloadManager.downloadCollection(collection.songs.map { it.id })
								snackBarManager.notify(R.string.notice_download_started)
							}

							DownloadStatus.DOWNLOADING -> {
								downloadManager.cancelCollectionDownload(collection.songs.map { it.id })
							}

							DownloadStatus.DOWNLOADED -> {
								downloadDeletionHandler.requestDelete(
									target = DeleteDownloadTarget.Collection.of(collection),
									notifySnackBar = true
								)
							}
						}
					}
				},
				shape = buttonShape,
				enabled = collection.songs.isNotEmpty() ||
					(downloadStatus == DownloadStatus.DOWNLOADED || downloadStatus == DownloadStatus.DOWNLOADING),
				contentPadding = PaddingValues(0.dp)
			) {
				DownloadActionIcon(
					status = downloadStatus,
					cancelDescription = stringResource(R.string.action_cancel)
				)
			}
		}
	}
}
