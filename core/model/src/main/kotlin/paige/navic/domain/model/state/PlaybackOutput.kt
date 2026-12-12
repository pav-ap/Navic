/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.domain.model.state

/**
 * Where audio is currently being rendered.
 *
 * Phone  - this device's ExoPlayer
 * Server - the music server's own audio output, driven through the Subsonic
 * jukebox API (Navidrome "player" / jukebox role). The queue is mirrored to the
 * server and the phone stays silent.
 */
enum class PlaybackOutput {
	Phone,
	Server
}
