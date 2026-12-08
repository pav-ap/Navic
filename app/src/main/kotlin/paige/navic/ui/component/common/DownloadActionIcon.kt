/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.ui.component.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import paige.navic.R
import paige.navic.database.entity.DownloadStatus
import paige.navic.icons.Icons
import paige.navic.icons.outlined.Close
import paige.navic.icons.outlined.Delete
import paige.navic.icons.outlined.Download
import paige.navic.icons.outlined.DownloadOff

@Composable
fun DownloadActionIcon(
	status: DownloadStatus,
	cancelDescription: String = stringResource(R.string.action_cancel_download),
	strokeWidth: Dp = 2.dp
) {
	when (status) {
		DownloadStatus.DOWNLOADING -> Box(contentAlignment = Alignment.Center) {
			CircularProgressIndicator(
				modifier = Modifier.size(24.dp),
				strokeWidth = strokeWidth,
				color = MaterialTheme.colorScheme.primary
			)
			Icon(
				imageVector = Icons.Outlined.Close,
				contentDescription = cancelDescription,
				modifier = Modifier.size(12.dp),
				tint = MaterialTheme.colorScheme.primary
			)
		}

		DownloadStatus.DOWNLOADED -> Icon(
			imageVector = Icons.Outlined.Delete,
			contentDescription = stringResource(R.string.action_delete_download),
			modifier = Modifier.size(24.dp),
			tint = MaterialTheme.colorScheme.primary
		)

		DownloadStatus.FAILED -> Icon(
			imageVector = Icons.Outlined.DownloadOff,
			contentDescription = stringResource(R.string.info_download_failed),
			modifier = Modifier.size(24.dp),
			tint = MaterialTheme.colorScheme.error
		)

		else -> Icon(
			imageVector = Icons.Outlined.Download,
			contentDescription = null,
			modifier = Modifier.size(24.dp)
		)
	}
}
