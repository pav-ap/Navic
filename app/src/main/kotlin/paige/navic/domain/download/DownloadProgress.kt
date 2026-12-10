/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.domain.download

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

// totalBytes is null when the server didn't tell us a size at all,
// estimated is true when the total came from a transcode estimate
data class DownloadingSong(
	val label: String,
	val bytes: Long = 0,
	val totalBytes: Long? = null,
	val estimated: Boolean = false
) {
	val percent: Float?
		get() = totalBytes?.takeIf { it > 0 }
			?.let { (bytes.toDouble() / it).toFloat().coerceIn(0f, 1f) }
}

// kept out of the download table so per-percent updates don't invalidate every download flow
class DownloadProgress {
	private val state = MutableStateFlow<Map<String, DownloadingSong>>(emptyMap())
	val progress: StateFlow<Map<String, DownloadingSong>> = state.asStateFlow()

	fun begin(songId: String, label: String) {
		state.update { it + (songId to DownloadingSong(label)) }
	}

	fun update(
		songId: String,
		bytes: Long,
		totalBytes: Long?,
		estimated: Boolean = false
	) {
		state.update { songs ->
			val current = songs[songId] ?: return@update songs
			songs + (songId to current.copy(
				bytes = bytes,
				totalBytes = totalBytes,
				estimated = estimated
			))
		}
	}

	fun clear(songId: String) {
		state.update { it - songId }
	}
}
