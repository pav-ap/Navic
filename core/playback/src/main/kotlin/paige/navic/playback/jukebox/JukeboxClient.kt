/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.playback.jukebox

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import paige.navic.core.common.util.Logger
import paige.navic.domain.manager.session.SessionManager
import paige.navic.domain.server.AuthorizationData

/**
 * Direct client for the Subsonic jukebox API.
 *
 * The vendored subsonic-kotlin client's jukebox binding types song ids as Long
 * and throws away the returned status, which is unusable for Navidrome, so
 * this speaks the protocol over plain HTTP instead. Only Subsonic-style
 * servers expose jukeboxControl; Jellyfin and local libraries report
 * unsupported and the UI hides the option.
 */
class JukeboxClient(
	private val sessionManager: SessionManager,
	private val okHttpClient: OkHttpClient
) {
	private companion object {
		const val TAG = "Jukebox"
		const val API_VERSION = "1.16.1"
		const val CLIENT_NAME = "Navic"
	}

	private val json = Json {
		ignoreUnknownKeys = true
		isLenient = true
	}

	/** True when the active account is one we can drive a jukebox on. */
	val isConfigured: Boolean
		get() = credentials() != null

	suspend fun status(): JukeboxStatus = request("status")

	suspend fun start(): JukeboxStatus = request("start")

	suspend fun stop(): JukeboxStatus = request("stop")

	suspend fun clear(): JukeboxStatus = request("clear")

	suspend fun set(ids: List<String>): JukeboxStatus = request("set") { builder ->
		ids.forEach { id -> builder.addQueryParameter("id", id) }
	}

	suspend fun add(ids: List<String>): JukeboxStatus = request("add") { builder ->
		ids.forEach { id -> builder.addQueryParameter("id", id) }
	}

	suspend fun skip(index: Int, offsetSeconds: Int = 0): JukeboxStatus =
		request("skip") { builder ->
			builder.addQueryParameter("index", index.toString())
			if (offsetSeconds > 0) {
				builder.addQueryParameter("offset", offsetSeconds.toString())
			}
		}

	suspend fun setGain(gain: Float): JukeboxStatus = request("setGain") { builder ->
		builder.addQueryParameter("gain", gain.toString())
	}

	private class Credentials(
		val baseUrl: String,
		val username: String,
		val token: String?,
		val salt: String?,
		val password: String?
	)

	private fun credentials(): Credentials? {
		val baseUrl = sessionManager.instanceUrl.trimEnd('/')
		if (baseUrl.isEmpty()) return null
		return when (val auth = sessionManager.authorization) {
			is AuthorizationData.NavidromeToken -> Credentials(
				baseUrl = baseUrl,
				username = auth.username,
				token = auth.subsonicToken,
				salt = auth.subsonicSalt,
				password = null
			)

			is AuthorizationData.SubsonicToken -> Credentials(
				baseUrl = baseUrl,
				username = auth.username,
				token = auth.token,
				salt = auth.salt,
				password = null
			)

			is AuthorizationData.SubsonicUsername -> Credentials(
				baseUrl = baseUrl,
				username = auth.username,
				token = null,
				salt = null,
				password = auth.password
			)

			// API keys, Jellyfin tokens and local folders have no jukeboxControl
			else -> null
		}
	}

	private suspend fun request(
		action: String,
		configure: (HttpUrl.Builder) -> Unit = {}
	): JukeboxStatus {
		val credentials = credentials() ?: throw JukeboxException("Jukebox is not available for this server")

		val url = "${credentials.baseUrl}/rest/jukeboxControl".toHttpUrlOrNull()
			?: throw JukeboxException("Invalid server URL")
		val builder = url.newBuilder()
			.addQueryParameter("u", credentials.username)
			.addQueryParameter("v", API_VERSION)
			.addQueryParameter("c", CLIENT_NAME)
			.addQueryParameter("f", "json")
			.addQueryParameter("action", action)
		if (credentials.token != null && credentials.salt != null) {
			builder.addQueryParameter("t", credentials.token)
			builder.addQueryParameter("s", credentials.salt)
		} else if (credentials.password != null) {
			builder.addQueryParameter("p", credentials.password)
		}
		configure(builder)

		val request = Request.Builder()
			.url(builder.build())
			.get()
			.build()

		val body = withContext(Dispatchers.IO) {
			okHttpClient.newCall(request).execute().use { response ->
				if (!response.isSuccessful) {
					throw JukeboxException("Server returned HTTP ${response.code}")
				}
				response.body?.string().orEmpty()
			}
		}

		val envelope = try {
			json.decodeFromString<JukeboxEnvelope>(body)
		} catch (error: Exception) {
			Logger.w(TAG, "Could not parse jukebox response: ${error.message}")
			throw JukeboxException("Unexpected reply from the server")
		}

		val response = envelope.response
		if (response.status != "ok") {
			throw JukeboxException(
				response.error?.message?.takeIf { it.isNotBlank() }
					?: "Jukebox request failed"
			)
		}
		return response.jukeboxStatus
			?: throw JukeboxException("Jukebox response contained no status")
	}
}

class JukeboxException(message: String) : Exception(message)

@Serializable
data class JukeboxStatus(
	val currentIndex: Int = 0,
	val playing: Boolean = false,
	val gain: Float = 1f,
	val position: Int = 0
)

@Serializable
private data class JukeboxEnvelope(
	@SerialName("subsonic-response")
	val response: JukeboxResponse
)

@Serializable
private data class JukeboxResponse(
	val status: String = "failed",
	val error: JukeboxError? = null,
	val jukeboxStatus: JukeboxStatus? = null
)

@Serializable
private data class JukeboxError(
	val code: Int? = null,
	val message: String = ""
)
