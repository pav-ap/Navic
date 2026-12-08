/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.ui.util

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.ImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.kmpalette.rememberDominantColorState
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.rememberDynamicColorScheme
import dev.zt64.compose.pipette.HsvColor
import org.koin.compose.koinInject
import paige.navic.core.ui.util.toImageBitmap
import paige.navic.domain.manager.session.SessionManager
import paige.navic.domain.model.settings.ThemeMode
import paige.navic.domain.model.settings.ThemeMode.Dark
import paige.navic.domain.model.settings.ThemeMode.Light
import paige.navic.domain.model.settings.ThemeMode.System
import paige.navic.playback.PlayerRepository
import paige.navic.preferences.PreferenceManager
import kotlin.math.abs
import coil3.compose.LocalPlatformContext as LocalCoilPlatformContext

@Composable
fun rememberIsDarkTheme(themeMode: ThemeMode): Boolean {
	val inDarkTheme = isSystemInDarkTheme()
	return remember(themeMode, inDarkTheme) {
		when (themeMode) {
			System -> inDarkTheme
			Dark -> true
			Light -> false
		}
	}
}

@Composable
fun rememberHsvNameSeedColor(
	name: String,
	saturation: Float,
	value: Float
): Color = remember(name, saturation, value) {
	HsvColor(
		hue = abs(name.hashCode() % 360).toFloat(),
		saturation = saturation,
		value = value
	).toColor()
}

@Composable
fun rememberColorSchemeFromCoverArt(
	coverArtId: String?,
	forceDark: Boolean = false,
	style: PaletteStyle = PaletteStyle.Content,
	specVersion: ColorSpec.SpecVersion = ColorSpec.SpecVersion.SPEC_2021
): ColorScheme {
	val sessionManager = koinInject<SessionManager>()
	val coverArtUri = remember(coverArtId) {
		coverArtId?.let { sessionManager.getCoverArtUrl(it) }
	}

	val coilPlatformContext = LocalCoilPlatformContext.current
	val loader = koinInject<ImageLoader>()
	val model = remember(coverArtUri) {
		ImageRequest.Builder(coilPlatformContext)
			.data(coverArtUri)
			.memoryCacheKey(coverArtId)
			.diskCacheKey(coverArtId)
			.diskCachePolicy(CachePolicy.ENABLED)
			.memoryCachePolicy(CachePolicy.ENABLED)
			.build()
	}
	val dominantColorState = rememberDominantColorState(cacheSize = 4)

	LaunchedEffect(model) {
		val result = loader.execute(model)
		result.image?.toImageBitmap()?.let { imageBitmap ->
			dominantColorState.updateFrom(imageBitmap)
		}
	}

	val preferenceManager = koinInject<PreferenceManager>()
	val isDark = forceDark || rememberIsDarkTheme(preferenceManager.themeMode)
	val scheme = rememberDynamicColorScheme(
		seedColor = dominantColorState.color,
		isDark = isDark,
		style = style,
		specVersion = specVersion,
		isAmoled = preferenceManager.amoled
	)

	return scheme
}

@Composable
fun rememberColorSchemeForCurrentSong(forceDark: Boolean = true): ColorScheme {
	val player = koinInject<PlayerRepository>()
	val playerState by player.uiState.collectAsStateWithLifecycle()
	val coverArtId = playerState.currentSong?.coverArtId
	return rememberColorSchemeFromCoverArt(
		coverArtId = coverArtId,
		forceDark = forceDark,
		style = if (coverArtId != null) PaletteStyle.Content else PaletteStyle.Monochrome
	)
}
