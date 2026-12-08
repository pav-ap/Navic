/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.ui.component.common

import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.buildAnnotatedString
import paige.navic.core.ui.component.MarqueeText
import paige.navic.domain.model.DomainExplicitStatus
import paige.navic.domain.model.DomainSong
import paige.navic.ui.util.InlineExplicitIcon

@Composable
fun SongTitle(
	song: DomainSong,
	modifier: Modifier = Modifier,
	marquee: Boolean = true,
	maxLines: Int = 1
) {
	val title = buildAnnotatedString {
		append(song.title)
		if (song.explicitStatus == DomainExplicitStatus.Explicit) {
			append(" ")
			appendInlineContent("InlineExplicitIcon")
		}
	}

	if (marquee) {
		MarqueeText(
			text = title,
			inlineContent = InlineExplicitIcon,
			modifier = modifier
		)
	} else {
		Text(
			text = title,
			inlineContent = InlineExplicitIcon,
			modifier = modifier,
			maxLines = maxLines
		)
	}
}
