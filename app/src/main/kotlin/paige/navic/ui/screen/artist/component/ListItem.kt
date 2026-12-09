/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.ui.screen.artist.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.lifecycle.compose.dropUnlessResumed
import kotlinx.coroutines.launch
import paige.navic.R
import paige.navic.core.navigation.LocalNavStack
import paige.navic.core.navigation.Screen
import paige.navic.core.ui.component.MarqueeText
import paige.navic.domain.model.DomainArtist
import paige.navic.ui.component.layout.ArtListItem

@Composable
fun ArtistListScreenListItem(
	modifier: Modifier = Modifier,
	artist: DomainArtist,
	onLongClick: () -> Unit
) {
	val scope = rememberCoroutineScope()
	val backStack = LocalNavStack.current

	ArtListItem(
		modifier = modifier,
		coverArtId = artist.coverArtId,
		coverVersion = artist.metadataFetchedAt?.toString(),
		isArtist = true,
		title = { MarqueeText(artist.name) },
		supportingContent = {
			MarqueeText(
				pluralStringResource(
					R.plurals.count_albums,
					artist.albumCount,
					artist.albumCount
				)
			)
		},
		onClick = dropUnlessResumed {
			scope.launch {
				backStack.add(Screen.ArtistDetail(artist.id))
			}
		},
		onLongClick = onLongClick
	)
}
