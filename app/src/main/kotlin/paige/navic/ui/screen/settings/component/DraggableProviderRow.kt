/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.ui.screen.settings.component

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import paige.navic.R
import paige.navic.core.ui.util.DraggableListState
import paige.navic.core.ui.util.dragHandle
import paige.navic.icons.Icons
import paige.navic.icons.outlined.DragHandle

@Composable
fun DraggableProviderRow(
	key: Any,
	enabled: Boolean,
	state: DraggableListState,
	isDragging: Boolean,
	onToggleEnabled: () -> Unit,
	modifier: Modifier = Modifier,
	horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(8.dp),
	content: @Composable RowScope.() -> Unit,
	trailingContent: @Composable RowScope.() -> Unit = {}
) {
	val elevation by animateDpAsState(
		targetValue = if (isDragging) 4.dp else 0.dp,
		animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec()
	)

	Surface(
		shadowElevation = elevation,
		modifier = modifier.fillMaxWidth(),
		shape = MaterialTheme.shapes.large,
		color = MaterialTheme.colorScheme.surfaceContainer
	) {
		Row(
			modifier = Modifier
				.fillMaxWidth()
				.padding(horizontal = 16.dp, vertical = 8.dp),
			horizontalArrangement = horizontalArrangement,
			verticalAlignment = Alignment.CenterVertically
		) {
			Checkbox(
				checked = enabled,
				onCheckedChange = { onToggleEnabled() }
			)
			content()
			trailingContent()
			Box(
				modifier = Modifier
					.size(40.dp)
					.dragHandle(state = state, key = key),
				contentAlignment = Alignment.Center
			) {
				Icon(
					imageVector = Icons.Outlined.DragHandle,
					contentDescription = stringResource(R.string.action_reorder),
					tint = MaterialTheme.colorScheme.onSurfaceVariant
				)
			}
		}
	}
}
