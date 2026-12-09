/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

plugins {
	alias(libs.plugins.navic.library)
}

android {
	namespace = "paige.navic.core.jsontape"

	defaultConfig {
		ndk {
			abiFilters.addAll(listOf("arm64-v8a", "x86_64"))
		}
		externalNativeBuild {
			cmake {
				arguments += listOf("-DANDROID_STL=c++_static")
			}
		}
	}

	externalNativeBuild {
		cmake {
			path = file("src/main/cpp/CMakeLists.txt")
		}
	}
}

dependencies {
	api(libs.kotlinx.serialization.core)
}
