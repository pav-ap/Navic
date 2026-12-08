/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.ui.component.sheet

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import paige.navic.R
import paige.navic.icons.Icons
import paige.navic.icons.outlined.Delete
import paige.navic.icons.outlined.Share

@Composable
fun ShareSheet(
	onDismissRequest: () -> Unit,
	onShare: () -> Unit,
	onDelete: () -> Unit
) {
	ActionSheet(
		onDismissRequest = onDismissRequest,
		containerColor = MaterialTheme.colorScheme.surface
	) {
		Column(Modifier.verticalScroll(rememberScrollState())) {
			SheetActionItem(
				icon = Icons.Outlined.Share,
				label = stringResource(R.string.action_share),
				onDismissRequest = onDismissRequest,
				onClick = onShare
			)
			SheetActionItem(
				icon = Icons.Outlined.Delete,
				label = stringResource(R.string.action_delete),
				onDismissRequest = onDismissRequest,
				onClick = onDelete
			)
		}
	}
}
