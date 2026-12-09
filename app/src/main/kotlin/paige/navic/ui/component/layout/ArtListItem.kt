/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.ui.component.layout

import androidx.compose.foundation.layout.size
import androidx.compose.material3.ListItem
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.koin.compose.koinInject
import paige.navic.preferences.PreferenceManager
import paige.navic.ui.component.common.CoverArt

@Composable
fun ArtListItem(
	modifier: Modifier = Modifier,
	coverArtId: String?,
	title: @Composable () -> Unit,
	supportingContent: @Composable (() -> Unit)?,
	onClick: () -> Unit,
	onLongClick: () -> Unit,
	coverVersion: String? = null,
	isArtist: Boolean = false
) {
	val preferenceManager = koinInject<PreferenceManager>()

	ListItem(
		modifier = modifier,
		leadingContent = {
			CoverArt(
				coverArtId = coverArtId,
				coverVersion = coverVersion,
				isArtist = isArtist,
				modifier = Modifier.size(50.dp),
				shape = (if (isArtist) {
					preferenceManager.artistImageShape
				} else {
					preferenceManager.coverArtShape
				}).decreasedShape
			)
		},
		content = title,
		supportingContent = supportingContent,
		onClick = onClick,
		onLongClick = onLongClick
	)
}
