/*
 * Copyright 2026 Gerhard Klostermeier
 * Compose UI adapted from MCT-Kotlin-Rebuild (https://github.com/ljj13/MCT-Kotlin-Rebuild).
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package de.syss.MifareClassicTool.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import de.syss.MifareClassicTool.Activities.Preferences
import de.syss.MifareClassicTool.Common

private val DarkColorScheme = darkColorScheme(
    primary = MctPrimaryDark,
    onPrimary = MctOnPrimaryDark,
    primaryContainer = MctPrimaryContainerDark,
    onPrimaryContainer = MctOnPrimaryContainerDark,
    secondary = MctSecondaryDark,
    onSecondary = MctOnSecondaryDark,
    secondaryContainer = MctSecondaryContainerDark,
    onSecondaryContainer = MctOnSecondaryContainerDark,
    background = MctBackgroundDark,
    onBackground = MctOnBackgroundDark,
    surface = MctSurfaceDark,
    onSurface = MctOnSurfaceDark,
    surfaceVariant = MctSurfaceVariantDark,
    onSurfaceVariant = MctOnSurfaceVariantDark,
    outline = MctOutlineDark,
    outlineVariant = MctOutlineDark.copy(alpha = 0.5f),
    error = MctErrorDark,
    onError = MctOnErrorDark,
    errorContainer = MctErrorContainerDark,
    onErrorContainer = MctOnErrorContainerDark
)

private val LightColorScheme = lightColorScheme(
    primary = MctPrimaryLight,
    onPrimary = MctOnPrimaryLight,
    primaryContainer = MctPrimaryContainerLight,
    onPrimaryContainer = MctOnPrimaryContainerLight,
    secondary = MctSecondaryLight,
    onSecondary = MctOnSecondaryLight,
    secondaryContainer = MctSecondaryContainerLight,
    onSecondaryContainer = MctOnSecondaryContainerLight,
    background = MctBackgroundLight,
    onBackground = MctOnBackgroundLight,
    surface = MctSurfaceLight,
    onSurface = MctOnSurfaceLight,
    surfaceVariant = MctSurfaceVariantLight,
    onSurfaceVariant = MctOnSurfaceVariantLight,
    outline = MctOutlineLight,
    outlineVariant = MctOutlineLight.copy(alpha = 0.5f),
    error = MctErrorLight,
    onError = MctOnErrorLight,
    errorContainer = MctErrorContainerLight,
    onErrorContainer = MctOnErrorContainerLight
)

/**
 * True if the Compose content is rendered with the dark color scheme.
 * Use this instead of [isSystemInDarkTheme], because the user can
 * override the system theme in the MCT preferences.
 */
val LocalMctDarkTheme = staticCompositionLocalOf { false }

/**
 * Resolve the theme the user chose in the preferences
 * (0 = dark, 1 = light, 2 = follow system). Defaults are the same as
 * in the legacy activities: dark before Android 10, follow system after.
 * @return True if the dark theme should be used.
 */
@Composable
fun isMctDarkTheme(): Boolean {
    val systemDark = isSystemInDarkTheme()
    val defaultTheme = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) 0 else 2
    val themeID = Common.getPreferences().getInt(
        Preferences.Preference.CustomAppTheme.toString(), defaultTheme)
    return when (themeID) {
        0 -> true
        1 -> false
        else -> systemDark
    }
}

/**
 * Material 3 theme of MCT. On Android 12+ the accent colors follow the
 * system (dynamic colors), while background, surfaces and outlines stay
 * fixed so that the app keeps its look.
 * @param darkTheme Use the dark color scheme.
 * @param dynamicColor Use dynamic accent colors (Android 12+).
 * @param content The content to theme.
 */
@Composable
fun MctTheme(
    darkTheme: Boolean = isMctDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme: ColorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) {
                dynamicDarkColorScheme(context).copy(
                    background = MctBackgroundDark,
                    surface = MctSurfaceDark,
                    surfaceVariant = MctSurfaceVariantDark,
                    outline = MctOutlineDark,
                    outlineVariant = MctOutlineDark.copy(alpha = 0.5f)
                )
            } else {
                dynamicLightColorScheme(context).copy(
                    background = MctBackgroundLight,
                    surface = MctSurfaceLight,
                    surfaceVariant = MctSurfaceVariantLight,
                    outline = MctOutlineLight,
                    outlineVariant = MctOutlineLight.copy(alpha = 0.5f)
                )
            }
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    CompositionLocalProvider(LocalMctDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
