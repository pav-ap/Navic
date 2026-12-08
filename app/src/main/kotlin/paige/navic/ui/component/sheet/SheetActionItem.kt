/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.ui.component.sheet

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

@Composable
fun SheetActionItem(
	icon: ImageVector,
	label: String,
	onDismissRequest: () -> Unit,
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
	supportingContent: (@Composable () -> Unit)? = null,
	enabled: Boolean = true,
	dismissOnClick: Boolean = true,
	labelColor: Color = Color.Unspecified,
	iconTint: Color? = null
) {
	ListItem(
		modifier = modifier,
		content = {
			Text(
				text = label,
				color = labelColor
			)
		},
		supportingContent = supportingContent,
		leadingContent = {
			Icon(
				imageVector = icon,
				contentDescription = null,
				tint = iconTint ?: LocalContentColor.current
			)
		},
		onClick = {
			onClick()
			if (dismissOnClick) onDismissRequest()
		},
		enabled = enabled,
		colors = ListItemDefaults.colors(
			containerColor = Color.Transparent,
			trailingIconColor = MaterialTheme.colorScheme.onSurface,
			headlineColor = MaterialTheme.colorScheme.onSurface
		),
		contentPadding = PaddingValues(horizontal = 16.dp)
	)
}
