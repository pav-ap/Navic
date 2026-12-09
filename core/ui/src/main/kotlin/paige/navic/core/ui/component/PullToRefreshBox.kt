/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.core.ui.component

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp

@Composable
fun PullToRefreshBox(
	isRefreshing: Boolean,
	onRefresh: () -> Unit,
	modifier: Modifier = Modifier,
	state: PullToRefreshState = rememberPullToRefreshState(),
	contentAlignment: Alignment = Alignment.TopStart,
	indicatorPadding: PaddingValues = PaddingValues(),
	enabled: Boolean = true,
	threshold: Dp = PullToRefreshDefaults.PositionalThreshold,
	content: @Composable BoxScope.() -> Unit,
) {
	PullToRefreshBox(
		isRefreshing = isRefreshing,
		onRefresh = onRefresh,
		modifier = modifier,
		state = state,
		contentAlignment = contentAlignment,
		indicator = {
			Box(
				modifier = Modifier
					.align(Alignment.TopCenter)
					.padding(indicatorPadding)
					.graphicsLayer {
						val scaleFraction = if (isRefreshing) 1f
						else LinearOutSlowInEasing
							.transform(state.distanceFraction)
							.coerceIn(0f, 1f)
						scaleX = scaleFraction
						scaleY = scaleFraction
					}
			) {
				@OptIn(ExperimentalMaterial3ExpressiveApi::class)
				PullToRefreshDefaults.LoadingIndicator(
					state = state,
					isRefreshing = isRefreshing
				)
			}
		},
		enabled = enabled,
		threshold = threshold,
		content = content
	)
}
