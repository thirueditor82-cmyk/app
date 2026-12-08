package com.studybuddy.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Raw design tokens from the Study Buddy spec. Use [SbPalette] in UI code, not these directly. */
object SbTokens {
    val Cream = Color(0xFFFAF9F5)
    val White = Color(0xFFFFFFFF)
    val Border = Color(0xFFE6E3D9)
    val Divider = Color(0xFFEFEDE5)
    val UserBubble = Color(0xFFEFEDE5)
    val Ink = Color(0xFF1F1E1D)
    val InkMuted = Color(0xFF6B6962)
    val Sage = Color(0xFF2F6B57)
    val SageDark = Color(0xFF1F4D3E)
    val SageTint = Color(0xFFE8F0EC)
    val Mint = Color(0xFFF1F5F2)
    val MintBorder = Color(0xFFDCE6E0)
    val MintMuted = Color(0xFF5F6B64)
    val WarmGrey = Color(0xFFCFCBC0)
    val Error = Color(0xFFB3261E)

    val DarkBackground = Color(0xFF1F1E1D)
    val DarkSurface = Color(0xFF2B2A27)
    val DarkText = Color(0xFFF5F4EF)
    val DarkMuted = Color(0xFFA8A69E)
    val DarkBorder = Color(0xFF3A3935)
    val DarkDivider = Color(0xFF34332F)
    val DarkSageTint = Color(0xFF26382F)
    val DarkMint = Color(0xFF232B26)
    val DarkWarmGrey = Color(0xFF55534D)
    val SageOnDark = Color(0xFF6FAF95)
}

/** Semantic colours used throughout the app (light and dark variants). */
@Immutable
data class SbPalette(
    val background: Color,
    val surface: Color,
    val border: Color,
    val divider: Color,
    val userBubble: Color,
    val text: Color,
    val textMuted: Color,
    val accent: Color,
    val accentDark: Color,
    val accentTint: Color,
    val onAccent: Color,
    val mint: Color,
    val mintBorder: Color,
    val mintMuted: Color,
    val chartScreen: Color,
    val error: Color,
    val isDark: Boolean,
)

val LightPalette = SbPalette(
    background = SbTokens.Cream,
    surface = SbTokens.White,
    border = SbTokens.Border,
    divider = SbTokens.Divider,
    userBubble = SbTokens.UserBubble,
    text = SbTokens.Ink,
    textMuted = SbTokens.InkMuted,
    accent = SbTokens.Sage,
    accentDark = SbTokens.SageDark,
    accentTint = SbTokens.SageTint,
    onAccent = SbTokens.White,
    mint = SbTokens.Mint,
    mintBorder = SbTokens.MintBorder,
    mintMuted = SbTokens.MintMuted,
    chartScreen = SbTokens.WarmGrey,
    error = SbTokens.Error,
    isDark = false,
)

val DarkPalette = SbPalette(
    background = SbTokens.DarkBackground,
    surface = SbTokens.DarkSurface,
    border = SbTokens.DarkBorder,
    divider = SbTokens.DarkDivider,
    userBubble = SbTokens.DarkDivider,
    text = SbTokens.DarkText,
    textMuted = SbTokens.DarkMuted,
    accent = SbTokens.Sage,
    accentDark = SbTokens.SageOnDark,
    accentTint = SbTokens.DarkSageTint,
    onAccent = SbTokens.White,
    mint = SbTokens.DarkMint,
    mintBorder = SbTokens.DarkBorder,
    mintMuted = SbTokens.DarkMuted,
    chartScreen = SbTokens.DarkWarmGrey,
    error = Color(0xFFF2B8B5),
    isDark = true,
)

val LocalSbPalette = staticCompositionLocalOf { LightPalette }
