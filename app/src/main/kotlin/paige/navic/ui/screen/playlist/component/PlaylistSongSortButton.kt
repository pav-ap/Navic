/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.ui.screen.playlist.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import kotlinx.collections.immutable.toImmutableList
import paige.navic.R
import paige.navic.domain.model.DomainPlaylistSongSort
import paige.navic.ui.component.common.SortMenuButton
import paige.navic.ui.component.sheet.SortSheet

/**
 * Ordering control for the songs *inside* an open playlist, kept separate from
 * the button that orders the playlist list itself.
 */
@Composable
fun PlaylistSongSortButton(
	nested: Boolean,
	selectedSorting: DomainPlaylistSongSort,
	onSetSorting: (DomainPlaylistSongSort) -> Unit,
	selectedReversed: Boolean,
	onSetReversed: (Boolean) -> Unit
) {
	val entries = remember { DomainPlaylistSongSort.entries.toImmutableList() }
	SortMenuButton(nested) { onDismissRequest ->
		SortSheet(
			entries = entries,
			onDismissRequest = onDismissRequest,
			selectedSorting = selectedSorting,
			onSetSorting = onSetSorting,
			selectedReversed = selectedReversed,
			label = {
				stringResource(
					when (it) {
						DomainPlaylistSongSort.Position -> R.string.option_sort_playlist_order
						DomainPlaylistSongSort.Bpm -> R.string.option_sort_by_bpm
					}
				)
			},
			onSetReversed = onSetReversed
		)
	}
}
