/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.domain.metadata.artist.lastfm

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URI

internal data class LastFmArtistPage(
	val artistUrl: String?,
	val imageUrl: String?,
	val bio: String?,
	val listeners: Long?,
	val similarArtists: List<String>
)

internal object LastFmHtmlParser {
	private val IMAGE_PLACEHOLDERS = listOf(
		"2a96cbd8b46e442fc41c2b86b821562f",
		"star.png",
		"default_artist",
		"noimage",
		"avatar170s/2a96cbd8",
		"770x0/2a96cbd8"
	)

	private val BIO_PLACEHOLDERS = listOf(
		"do you know any background info about this artist",
		"read more on last.fm",
		"add a bio",
		"don't have a bio for this artist yet"
	)

	private val BACKGROUND_IMAGE_REGEX = Regex("""url\(['"]?([^'")]+)""")

	fun parseArtistPage(html: String, baseUrl: String): LastFmArtistPage {
		val doc = Jsoup.parse(html, baseUrl)
		return LastFmArtistPage(
			artistUrl = canonicalUrl(doc),
			imageUrl = extractImage(doc),
			bio = extractTruncatedBio(doc),
			listeners = extractListeners(doc),
			similarArtists = doc.select("h3.artist-similar-artists-sidebar-item-name a")
				.map { it.text().trim() }
		)
	}

	fun parseWiki(html: String, baseUrl: String): String? {
		val doc = Jsoup.parse(html, baseUrl).apply { outputSettings().prettyPrint(false) }
		val content = doc.selectFirst("div.wiki-content") ?: return null
		content.select("a[href]").forEach { it.attr("href", it.absUrl("href")) }
		val paragraphs = content.children()
			.filter { it.tagName() == "p" }
			.joinToString("<br><br>") { it.html() }
			.ifBlank { content.html() }
		return cleanBio(paragraphs)
	}

	fun parseGalleryImage(html: String, baseUrl: String): String? {
		val doc = Jsoup.parse(html, baseUrl)
		return sequence {
			doc.select("a.image-list-item img").forEach { yield(it.absUrl("src")) }
			doc.select("img.js-gallery-image").forEach { yield(it.absUrl("src")) }
			doc.select("div.image-list-item img").forEach { yield(it.absUrl("src")) }
		}.firstNotNullOfOrNull(::upgradeImageUrl)
	}

	fun upgradeImageUrl(rawUrl: String?): String? {
		val trimmed = rawUrl?.trim().orEmpty()
		if (trimmed.isBlank() || isPlaceholder(trimmed)) return null

		return try {
			val uri = URI(trimmed)
			val filename = uri.path?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
			val host = uri.host?.lowercase().orEmpty()
			when {
				filename == null || isPlaceholder(filename) -> trimmed
				host.contains("lastfm") || host.contains("fastly") || host.contains("akamaized") ->
					"https://lastfm.freetls.fastly.net/i/u/$filename"
				else -> trimmed
			}
		} catch (_: Exception) {
			trimmed
		}
	}

	private fun canonicalUrl(doc: Document): String? {
		return doc.selectFirst("link[rel=canonical]")?.absUrl("href")?.takeIf { it.isNotBlank() }
			?: doc.selectFirst("meta[property=og:url]")?.attr("content")?.takeIf { it.isNotBlank() }
	}

	private fun extractImage(doc: Document): String? {
		val candidates = listOfNotNull(
			doc.selectFirst("meta[property=og:image]")?.attr("content"),
			doc.selectFirst("meta[name=twitter:image]")?.attr("content"),
			doc.selectFirst("div.header-new-background-image")?.attr("style")
				?.let { BACKGROUND_IMAGE_REGEX.find(it)?.groupValues?.get(1) }
		)
		return candidates.firstNotNullOfOrNull(::upgradeImageUrl)
	}

	private fun extractTruncatedBio(doc: Document): String? {
		val block = doc.select("div.wiki-block-inner-2").maxByOrNull { it.text().length } ?: return null
		block.select("a").remove()
		return cleanBio(block.wholeText())
	}

	// the desktop and mobile header both render a listeners counter, title holds the exact number
	private fun extractListeners(doc: Document): Long? {
		val item = doc.select("li.header-metadata-tnew-item").firstOrNull { element ->
			element.selectFirst("h4.header-metadata-tnew-title")
				?.text()?.trim()?.equals("Listeners", ignoreCase = true) == true
		} ?: return null
		val raw = item.selectFirst("abbr[title]")?.attr("title") ?: return null
		return raw.filter(Char::isDigit).toLongOrNull()
	}

	private fun cleanBio(raw: String): String? {
		val disclaimer = raw.indexOf("User-contributed text is available under", ignoreCase = true)
		val text = (if (disclaimer > 0) raw.substring(0, disclaimer) else raw).trim()
		if (text.isBlank()) return null
		val lower = text.lowercase()
		if (BIO_PLACEHOLDERS.any { lower.contains(it) }) return null
		return text
	}

	private fun isPlaceholder(url: String): Boolean {
		return IMAGE_PLACEHOLDERS.any { url.contains(it, ignoreCase = true) }
	}
}
