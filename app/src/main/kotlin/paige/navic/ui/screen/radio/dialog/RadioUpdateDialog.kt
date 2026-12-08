/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.ui.screen.radio.dialog

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import paige.navic.R
import paige.navic.domain.model.DomainRadio
import paige.navic.ui.screen.radio.viewmodel.RadioUpdateDialogViewModel

@Composable
fun RadioUpdateDialog(
	onDismissRequest: () -> Unit,
	radio: DomainRadio,
	onRefresh: () -> Unit
) {
	val viewModel = koinViewModel<RadioUpdateDialogViewModel>(
		parameters = { parametersOf(radio) }
	)
	val state by viewModel.uiState.collectAsStateWithLifecycle()

	LaunchedEffect(Unit) {
		viewModel.events.collect {
			onDismissRequest()
			onRefresh()
		}
	}

	RadioEditorForm(
		title = stringResource(R.string.title_update_radio),
		state = state,
		name = viewModel.name,
		streamUrl = viewModel.streamUrl,
		homepageUrl = viewModel.homepageUrl,
		onSubmit = viewModel::update,
		onDismissRequest = onDismissRequest
	)
}
