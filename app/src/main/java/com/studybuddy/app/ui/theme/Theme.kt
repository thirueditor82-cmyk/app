package com.studybuddy.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

/** "light", "dark" or "system", as stored in settings. */
enum class ThemeMode { LIGHT, DARK, SYSTEM }

@Composable
fun StudyBuddyTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val p = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) {
        darkColorScheme(
            primary = p.accent, onPrimary = p.onAccent,
            primaryContainer = p.accentTint, onPrimaryContainer = p.text,
            secondary = p.accentDark, onSecondary = p.onAccent,
            background = p.background, onBackground = p.text,
            surface = p.background, onSurface = p.text,
            surfaceVariant = p.userBubble, onSurfaceVariant = p.textMuted,
            surfaceContainer = p.surface, surfaceContainerHigh = p.surface,
            surfaceContainerHighest = p.surface, surfaceContainerLow = p.surface,
            outline = p.border, outlineVariant = p.divider, error = p.error,
        )
    } else {
        lightColorScheme(
            primary = p.accent, onPrimary = p.onAccent,
            primaryContainer = p.accentTint, onPrimaryContainer = p.accentDark,
            secondary = p.accentDark, onSecondary = p.onAccent,
            background = p.background, onBackground = p.text,
            surface = p.background, onSurface = p.text,
            surfaceVariant = p.userBubble, onSurfaceVariant = p.textMuted,
            surfaceContainer = p.surface, surfaceContainerHigh = p.surface,
            surfaceContainerHighest = p.surface, surfaceContainerLow = p.surface,
            outline = p.border, outlineVariant = p.divider, error = p.error,
        )
    }
    CompositionLocalProvider(LocalSbPalette provides p) {
        MaterialTheme(colorScheme = scheme, typography = SbTypography, content = content)
    }
}

/** Shortcut: `SbTheme.colors.accent`. */
object SbTheme {
    val colors: SbPalette
        @Composable @ReadOnlyComposable get() = LocalSbPalette.current
}
