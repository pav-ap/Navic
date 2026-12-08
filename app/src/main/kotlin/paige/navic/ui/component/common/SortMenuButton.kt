/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.ui.component.common

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import paige.navic.core.ui.component.toolbar.TopBarButton
import paige.navic.icons.Icons
import paige.navic.icons.outlined.Sort

@Composable
fun SortMenuButton(
	nested: Boolean,
	content: @Composable (onDismissRequest: () -> Unit) -> Unit
) {
	var expanded by remember { mutableStateOf(false) }
	val onOpen = { expanded = true }

	if (nested) {
		TopBarButton(onClick = onOpen) {
			Icon(Icons.Outlined.Sort, contentDescription = null)
		}
	} else {
		IconButton(onClick = onOpen) {
			Icon(Icons.Outlined.Sort, contentDescription = null)
		}
	}

	if (expanded) {
		content { expanded = false }
	}
}
