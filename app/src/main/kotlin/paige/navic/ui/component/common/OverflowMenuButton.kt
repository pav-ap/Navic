/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.ui.component.common

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import paige.navic.R
import paige.navic.core.ui.component.toolbar.TopBarButton
import paige.navic.icons.Icons
import paige.navic.icons.outlined.MoreVert

@Composable
fun OverflowMenuButton(
	modifier: Modifier = Modifier,
	onOpen: (() -> Unit)? = null,
	content: @Composable (onDismissRequest: () -> Unit) -> Unit
) {
	var expanded by rememberSaveable { mutableStateOf(false) }

	Box(modifier = modifier) {
		TopBarButton(onClick = {
			expanded = true
			onOpen?.invoke()
		}) {
			Icon(
				Icons.Outlined.MoreVert,
				stringResource(R.string.action_more)
			)
		}
		if (expanded) {
			content { expanded = false }
		}
	}
}
