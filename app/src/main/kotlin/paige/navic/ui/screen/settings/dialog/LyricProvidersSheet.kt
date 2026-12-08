/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.ui.screen.settings.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import paige.navic.R
import paige.navic.core.ui.util.draggableItems
import paige.navic.core.ui.util.rememberDraggableListState
import paige.navic.domain.model.state.UiState
import paige.navic.ui.component.common.ErrorBox
import paige.navic.ui.component.sheet.ModalBottomSheet
import paige.navic.ui.component.sheet.SheetDragHandle
import paige.navic.ui.screen.settings.component.DraggableProviderRow
import paige.navic.ui.screen.settings.viewmodel.LyricsPriorityViewModel
import paige.navic.ui.util.label

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsPrioritySheet(
	presented: Boolean,
	onDismissRequest: () -> Unit
) {
	if (!presented) return

	val viewModel = koinViewModel<LyricsPriorityViewModel>()

	val haptic = LocalHapticFeedback.current
	val state by viewModel.state.collectAsStateWithLifecycle()

	val draggableState = rememberDraggableListState { from, to ->
		viewModel.move(from, to)
		haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
	}

	ModalBottomSheet(
		onDismissRequest = onDismissRequest,
		dragHandle = {
			SheetDragHandle()
		},
		contentWindowInsets = {
			BottomSheetDefaults.modalWindowInsets.add(
				WindowInsets(
					top = 16.dp,
					left = 12.dp,
					right = 12.dp,
					bottom = 8.dp
				)
			)
		}
	) {
		Text(
			text = stringResource(R.string.title_lyric_providers),
			style = MaterialTheme.typography.titleLarge
		)
		Text(
			text = stringResource(R.string.info_lyric_provider_disclaimer),
			style = MaterialTheme.typography.bodyMedium,
			color = MaterialTheme.colorScheme.onSurfaceVariant
		)

		Spacer(Modifier.height(16.dp))

		when (state) {
			is UiState.Loading -> return@ModalBottomSheet
			is UiState.Error -> ErrorBox(state as UiState.Error)
			is UiState.Success -> {
				val config = (state as UiState.Success).data
				LazyColumn(
					modifier = Modifier
						.fillMaxWidth()
						.wrapContentHeight(),
					state = draggableState.listState,
					verticalArrangement = Arrangement.spacedBy(8.dp)
				) {
					draggableItems(
						state = draggableState,
						items = config.providers,
						key = { provider -> provider.id }
					) { provider, isDragging ->
						DraggableProviderRow(
							key = provider.id,
							enabled = provider.enabled,
							state = draggableState,
							isDragging = isDragging,
							horizontalArrangement = Arrangement.SpaceBetween,
							onToggleEnabled = {
								viewModel.toggleEnabled(provider.id)
							},
							content = { Text(provider.id.label()) }
						)
					}
				}
			}
		}
	}
}
