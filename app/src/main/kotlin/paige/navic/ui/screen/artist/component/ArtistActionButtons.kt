/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.ui.screen.artist.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import paige.navic.database.entity.DownloadStatus
import paige.navic.ui.component.common.DownloadActionButton
import paige.navic.ui.component.common.PlayButton
import paige.navic.ui.component.common.ShuffleButton

@Composable
fun ArtistActionButtons(
	onPlay: () -> Unit,
	onPlayShuffled: () -> Unit,
	onDownload: () -> Unit,
	onCancelDownload: () -> Unit,
	onDeleteDownload: () -> Unit,
	downloadStatus: DownloadStatus,
	playEnabled: Boolean,
	showDownloadButton: Boolean,
	modifier: Modifier = Modifier
) {
	Row(
		modifier = modifier
			.fillMaxWidth()
			.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
		horizontalArrangement = Arrangement.spacedBy(12.dp),
		verticalAlignment = Alignment.CenterVertically
	) {
		val playButton: @Composable (Modifier) -> Unit = { playModifier ->
			PlayButton(
				onClick = onPlay,
				enabled = playEnabled,
				modifier = playModifier,
				shape = CircleShape,
				colors = ButtonDefaults.buttonColors(
					containerColor = MaterialTheme.colorScheme.primary,
					contentColor = MaterialTheme.colorScheme.onPrimary,
					disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
					disabledContentColor = MaterialTheme.colorScheme.onPrimary
				),
				iconSize = 25.dp,
				iconPaddingEnd = 3.dp,
				textStyle = MaterialTheme.typography.labelLarge,
				fontSize = 16.sp,
				autoSize = false
			)
		}

		if (showDownloadButton) {
			ShuffleButton(
				onClick = onPlayShuffled,
				enabled = playEnabled,
				modifier = Modifier.size(width = 52.dp, height = 44.dp),
				showLabel = false,
				shape = CircleShape,
				contentPadding = PaddingValues(0.dp),
				iconSize = 22.dp
			)
			playButton(
				Modifier
					.weight(1f)
					.height(56.dp)
			)
		} else {
			playButton(
				Modifier
					.weight(1f)
					.height(56.dp)
			)
			ShuffleButton(
				onClick = onPlayShuffled,
				enabled = playEnabled,
				modifier = Modifier
					.weight(1f)
					.height(56.dp),
				showLabel = true,
				shape = CircleShape,
				contentPadding = PaddingValues(0.dp),
				iconSize = 25.dp,
				iconPaddingEnd = 3.dp
			)
		}

		if (showDownloadButton) {
			DownloadActionButton(
				status = downloadStatus,
				enabled = when (downloadStatus) {
					DownloadStatus.DOWNLOADING,
					DownloadStatus.DOWNLOADED,
					DownloadStatus.FAILED -> true

					DownloadStatus.NOT_DOWNLOADED -> playEnabled
				},
				onDownload = onDownload,
				onCancelDownload = onCancelDownload,
				onDeleteDownload = onDeleteDownload,
				modifier = Modifier.size(width = 52.dp, height = 44.dp),
				shape = CircleShape,
				strokeWidth = 2.5.dp
			)
		}
	}
}
