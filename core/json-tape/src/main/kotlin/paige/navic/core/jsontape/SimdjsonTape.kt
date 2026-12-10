/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.core.jsontape

import kotlinx.serialization.SerializationException

class TapeDecodingException(message: String) : SerializationException(message)

class MissingPathException(val path: String) :
	SerializationException("no value at '$path'")

internal class SimdjsonTape private constructor() {
	external fun nativeParse(bytes: ByteArray): Array<Any?>

	companion object {
		fun load(): SimdjsonTape? = try {
			System.loadLibrary("simdjson_tape")
			SimdjsonTape()
		} catch (_: UnsatisfiedLinkError) {
			null
		}
	}
}
