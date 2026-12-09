/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.ui.screen.artist.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.NumberFormat
import org.koin.compose.koinInject
import paige.navic.R
import paige.navic.icons.Icons
import paige.navic.icons.outlined.External
import paige.navic.preferences.PreferenceManager
import paige.navic.ui.component.common.CoverArt
import paige.navic.ui.component.dialog.LinkConfirmationDialog
import paige.navic.ui.component.sheet.ModalBottomSheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistBioSheet(
	artistName: String,
	coverArtId: String?,
	biography: String?,
	externalUrl: String?,
	listeners: Long?,
	presented: Boolean,
	onDismissRequest: () -> Unit
) {
	if (!presented || biography.isNullOrBlank()) return
	val uriHandler = LocalUriHandler.current
	val preferenceManager = koinInject<PreferenceManager>()
	var linkToOpen by rememberSaveable { mutableStateOf<String?>(null) }
	val linkInteractionListener = remember {
		LinkInteractionListener { link ->
			(link as? LinkAnnotation.Url)?.let { linkToOpen = it.url }
		}
	}
	val linkColor = MaterialTheme.colorScheme.primary
	val bioText = remember(biography, linkColor, linkInteractionListener) {
		biography.asAnnotatedBio(linkColor, linkInteractionListener)
	}

	ModalBottomSheet(
		onDismissRequest = onDismissRequest,
		sheetTitle = artistName
	) {
		Row(
			modifier = Modifier
				.fillMaxWidth()
				.padding(
					PaddingValues(
						start = 24.dp,
						end = 24.dp,
						bottom = 12.dp
					)
				),
			horizontalArrangement = Arrangement.spacedBy(16.dp),
			verticalAlignment = Alignment.CenterVertically
		) {
			CoverArt(
				coverArtId = coverArtId,
				isArtist = true,
				modifier = Modifier.size(48.dp),
				shape = preferenceManager.artistImageShape.shape
			)

			Row(
				verticalAlignment = Alignment.CenterVertically
			) {
				Column(
					modifier = Modifier.weight(1f)
				) {
					Text(
						text = artistName,
						style = MaterialTheme.typography.titleLargeEmphasized,
						color = MaterialTheme.colorScheme.onSurface
					)
					if (listeners != null && listeners > 0) {
						Text(
							text = pluralStringResource(
								R.plurals.count_listeners,
								listeners.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
								NumberFormat.getIntegerInstance().format(listeners)
							),
							style = MaterialTheme.typography.bodyMedium,
							color = MaterialTheme.colorScheme.onSurfaceVariant
						)
					}
				}

				if (!externalUrl.isNullOrBlank()) {
					IconButton(
						onClick = { uriHandler.openUri(externalUrl) }
					) {
						Icon(
							imageVector = Icons.Outlined.External,
							contentDescription = null
						)
					}
				}
			}
		}

		Surface(
			modifier = Modifier
				.fillMaxWidth()
				.verticalScroll(rememberScrollState())
				.padding(
					horizontal = 18.dp
				),
			shape = MaterialTheme.shapes.large
		)
		{
			Text(
				text = bioText,
				style = MaterialTheme.typography.bodyMedium.copy(
					lineHeight = 22.sp
				),
				modifier = Modifier.padding(12.dp)
			)
		}
	}

	LinkConfirmationDialog(
		linkToOpen = linkToOpen,
		onDismissRequest = { linkToOpen = null }
	)
}

private val BIO_HTML_TAG_REGEX = Regex("""<(br|p|b|strong|i|em|u|a)\b""", RegexOption.IGNORE_CASE)

private fun String.asAnnotatedBio(
	linkColor: Color,
	linkInteractionListener: LinkInteractionListener
): AnnotatedString {
	if (!BIO_HTML_TAG_REGEX.containsMatchIn(this)) return AnnotatedString(this)
	return AnnotatedString.fromHtml(
		this,
		linkStyles = TextLinkStyles(
			style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)
		),
		linkInteractionListener = linkInteractionListener
	)
}
