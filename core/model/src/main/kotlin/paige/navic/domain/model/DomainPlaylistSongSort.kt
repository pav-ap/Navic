/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.domain.model

import androidx.compose.runtime.Immutable

/**
 * Ordering options for the songs *inside* a playlist.
 *
 * Kept separate from [DomainSongListType], which selects what a library-wide
 * song list shows rather than how an existing playlist is ordered.
 */
@Immutable
enum class DomainPlaylistSongSort {
	Position,
	Bpm
}
