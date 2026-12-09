/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.ui.screen.settings.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.koinInject
import paige.navic.R
import paige.navic.core.ui.component.SegmentedListItemDefaults
import paige.navic.domain.manager.session.connectivity.ReachabilityFlow
import paige.navic.domain.model.settings.StreamingQuality
import paige.navic.domain.model.settings.description
import paige.navic.icons.Icons
import paige.navic.icons.outlined.Info
import paige.navic.ui.util.label

@Composable
fun StreamingQualityRadioButtons(
	value: StreamingQuality,
	enabled: Boolean = true,
	onChangeValue: (StreamingQuality) -> Unit
) {
	StreamingQuality.entries.forEachIndexed { index, quality ->
		val selected = value == quality

		SettingsRadioItem(
			selected = selected,
			onClick = { onChangeValue(quality) },
			enabled = enabled,
			content = { Text(quality.label()) },
			supportingContent = {
				quality.description()?.let { description ->
					AnimatedVisibility(visible = selected) {
						Text(description)
					}
				}
			},
			shapes = SegmentedListItemDefaults.segmentedShapes(
				index = index,
				count = StreamingQuality.entries.count()
			)
		)
	}
}

@Composable
fun CustomQualityOptions(
	maxBitrate: Int,
	format: String,
	formatLabel: String,
	enabled: Boolean = true,
	formatSupportingText: String? = null,
	onMaxBitrateChanged: (Int) -> Unit,
	onFormatChanged: (String) -> Unit
) {
	var bitrateInput by remember {
		mutableStateOf(if (maxBitrate > 0) maxBitrate.toString() else "")
	}

	Column(
		modifier = Modifier.padding(16.dp),
		verticalArrangement = Arrangement.spacedBy(8.dp)
	) {
		OutlinedTextField(
			value = bitrateInput,
			onValueChange = { newValue ->
				if (newValue.isEmpty() || newValue.all { it.isDigit() }) {
					bitrateInput = newValue
					onMaxBitrateChanged(newValue.toIntOrNull() ?: 0)
				}
			},
			label = { Text(stringResource(R.string.option_max_bitrate)) },
			placeholder = { Text("0") },
			keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
			modifier = Modifier.fillMaxWidth(),
			enabled = enabled,
			singleLine = true
		)

		OutlinedTextField(
			value = format,
			onValueChange = onFormatChanged,
			label = { Text(formatLabel) },
			supportingText = formatSupportingText?.let { { Text(it) } },
			modifier = Modifier.fillMaxWidth(),
			enabled = enabled,
			singleLine = true
		)
	}
}

@Composable
fun CustomQualityOptions(
	formatLabel: String,
	enabled: Boolean = true,
	formatSupportingText: String? = null,
	wifiMaxBitrate: Int,
	onWifiMaxBitrateChanged: (Int) -> Unit,
	wifiFormat: String,
	onWifiFormatChanged: (String) -> Unit,
	cellularMaxBitrate: Int,
	onCellularMaxBitrateChanged: (Int) -> Unit,
	cellularFormat: String,
	onCellularFormatChanged: (String) -> Unit
) {
	val reachability = koinInject<ReachabilityFlow>()
	val isReachable by reachability.isReachable.collectAsStateWithLifecycle()
	val isMetered by reachability.isMetered.collectAsStateWithLifecycle()
	var wifiBitrateInput by remember {
		mutableStateOf(if (wifiMaxBitrate > 0) wifiMaxBitrate.toString() else "")
	}
	var cellularBitrateInput by remember {
		mutableStateOf(if (cellularMaxBitrate > 0) cellularMaxBitrate.toString() else "")
	}

	Column(
		modifier = Modifier.padding(16.dp),
		verticalArrangement = Arrangement.spacedBy(8.dp)
	) {
		Text(buildString {
			append(stringResource(R.string.title_wifi))
			if (isReachable && !isMetered) {
				append(' ' + stringResource(R.string.info_in_use))
			}
		})

		OutlinedTextField(
			value = wifiBitrateInput,
			onValueChange = { newValue ->
				if (newValue.isEmpty() || newValue.all { it.isDigit() }) {
					wifiBitrateInput = newValue
					onWifiMaxBitrateChanged(newValue.toIntOrNull() ?: 0)
				}
			},
			label = { Text(stringResource(R.string.option_max_bitrate)) },
			placeholder = { Text("0") },
			keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
			modifier = Modifier.fillMaxWidth(),
			enabled = enabled,
			singleLine = true
		)

		OutlinedTextField(
			value = wifiFormat,
			onValueChange = onWifiFormatChanged,
			label = { Text(formatLabel) },
			modifier = Modifier.fillMaxWidth(),
			enabled = enabled,
			singleLine = true
		)

		Text(buildString {
			append(stringResource(R.string.title_cellular))
			if (isReachable && isMetered) {
				append(' ' + stringResource(R.string.info_in_use))
			}
		})

		OutlinedTextField(
			value = cellularBitrateInput,
			onValueChange = { newValue ->
				if (newValue.isEmpty() || newValue.all { it.isDigit() }) {
					cellularBitrateInput = newValue
					onCellularMaxBitrateChanged(newValue.toIntOrNull() ?: 0)
				}
			},
			label = { Text(stringResource(R.string.option_max_bitrate)) },
			placeholder = { Text("0") },
			keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
			modifier = Modifier.fillMaxWidth(),
			enabled = enabled,
			singleLine = true
		)

		OutlinedTextField(
			value = cellularFormat,
			onValueChange = onCellularFormatChanged,
			label = { Text(formatLabel) },
			supportingText = formatSupportingText?.let { { Text(it) } },
			modifier = Modifier.fillMaxWidth(),
			enabled = enabled,
			singleLine = true
		)
	}
}

@Composable
fun QualityInfoNote(text: String) {
	Row(
		modifier = Modifier.padding(horizontal = 8.dp),
		horizontalArrangement = Arrangement.spacedBy(16.dp)
	) {
		Icon(
			imageVector = Icons.Outlined.Info,
			contentDescription = null,
			tint = MaterialTheme.colorScheme.onSurfaceVariant
		)
		Text(
			text = text,
			color = MaterialTheme.colorScheme.onSurfaceVariant,
			style = MaterialTheme.typography.bodyMedium
		)
	}
}
