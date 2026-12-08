/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

plugins {
	alias(libs.plugins.navic.library)
	alias(libs.plugins.kotlin.serialization)
}

android {
	namespace = "paige.navic.core.metadata"
}

dependencies {
	implementation(project(":core:common"))

	implementation(libs.kotlinx.coroutines.android)
	implementation(libs.ktor.client.core)
	implementation(libs.kotlinx.serialization.json)
	implementation(libs.jsoup)
}
