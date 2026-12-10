/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.domain.cast

internal data class ArtworkFrame(
	val side: Int,
	val left: Int,
	val top: Int,
	val width: Int,
	val height: Int
)

internal fun fitArtworkFrame(sourceWidth: Int, sourceHeight: Int, target: Int): ArtworkFrame {
	val longest = maxOf(sourceWidth, sourceHeight)
	val side = minOf(target, longest).coerceAtLeast(1)
	val width = if (sourceWidth == longest) {
		side
	} else {
		((sourceWidth.toLong() * side + longest / 2) / longest)
			.toInt()
			.coerceIn(1, side)
	}
	val height = if (sourceHeight == longest) {
		side
	} else {
		((sourceHeight.toLong() * side + longest / 2) / longest)
			.toInt()
			.coerceIn(1, side)
	}
	return ArtworkFrame(
		side = side,
		left = (side - width) / 2,
		top = (side - height) / 2,
		width = width,
		height = height
	)
}
