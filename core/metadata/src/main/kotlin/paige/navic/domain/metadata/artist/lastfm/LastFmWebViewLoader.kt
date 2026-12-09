/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.domain.metadata.artist.lastfm

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.webkit.WebView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONTokener
import paige.navic.core.common.util.Logger
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.milliseconds

class LastFmWebViewLoader(
	private val context: Context
) {
	private companion object {
		const val TAG = "LastFmWebViewLoader"
		const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
		const val POLL_INTERVAL_MS = 400L
		const val EVALUATE_TIMEOUT_MS = 2_000L
		const val TIMEOUT_MS = 20_000L
		const val READY_SCRIPT =
			"(document.body && document.title && document.title !== 'Client Challenge') ? 'ready' : 'wait'"
		const val HTML_SCRIPT = "document.documentElement.outerHTML"
	}

	@SuppressLint("SetJavaScriptEnabled")
	suspend fun load(url: String): String? = withContext(Dispatchers.Main) {
		val webView = try {
			WebView(context.applicationContext).apply {
				settings.javaScriptEnabled = true
				settings.domStorageEnabled = true
				settings.userAgentString = USER_AGENT
				settings.loadsImagesAutomatically = false
				settings.blockNetworkImage = true
			}
		} catch (e: Exception) {
			Logger.w(TAG, "Could not create a WebView for $url", e)
			return@withContext null
		}

		try {
			webView.loadUrl(url)
			val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
			while (SystemClock.elapsedRealtime() < deadline) {
				val state = withTimeoutOrNull(EVALUATE_TIMEOUT_MS.milliseconds) {
					evaluate(webView, READY_SCRIPT)
				}
				if (state == "ready") {
					return@withContext withTimeoutOrNull(EVALUATE_TIMEOUT_MS.milliseconds) {
						evaluate(webView, HTML_SCRIPT)
					}
				}
				delay(POLL_INTERVAL_MS.milliseconds)
			}
			Logger.w(TAG, "Timed out waiting for $url")
			null
		} catch (e: Exception) {
			Logger.w(TAG, "Failed to load $url", e)
			null
		} finally {
			webView.stopLoading()
			webView.destroy()
		}
	}

	private suspend fun evaluate(webView: WebView, script: String): String? =
		suspendCancellableCoroutine { cont ->
			webView.evaluateJavascript(script) { value ->
				val result = runCatching {
					JSONTokener(value).nextValue() as? String
				}.getOrNull()
				cont.resume(result)
			}
		}
}
