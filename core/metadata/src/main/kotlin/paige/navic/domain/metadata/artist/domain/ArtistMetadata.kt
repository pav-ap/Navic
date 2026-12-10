/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.domain.metadata.artist.domain

data class ArtistMetadataResult(
	val imageUrl: String? = null,
	val bio: String? = null,
	val externalUrl: String? = null,
	val listeners: Long? = null,
	val location: String? = null,
	val bornYear: String? = null,
	val yearsActive: String? = null,
	val genres: List<String> = emptyList(),
	val similarArtistNames: List<String> = emptyList()
)

interface ArtistMetadataProvider {
	suspend fun fetchMetadata(
		artistId: String? = null,
		artistName: String,
		musicBrainzId: String? = null
	): ArtistMetadataResult
}
