/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.ui.component.sheet

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun SheetDragHandle(
	color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
	verticalPadding: Dp = 6.dp
) {
	Surface(
		modifier = Modifier.padding(vertical = verticalPadding),
		color = color,
		shape = CircleShape
	) {
		Box(Modifier.size(width = 32.dp, height = 4.dp))
	}
}
