package com.studybuddy.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.studybuddy.app.R

/*
 * Bundled variable fonts (SIL Open Font License): Lora for headings, Inter for everything else.
 * Tamil and Devanagari glyphs fall back to the system's Noto Sans Tamil / Noto Sans Devanagari.
 */
@OptIn(ExperimentalTextApi::class)
private fun lora(weight: Int) = Font(
    R.font.lora, FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

@OptIn(ExperimentalTextApi::class)
private fun inter(weight: Int) = Font(
    R.font.inter, FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Lora = FontFamily(lora(400), lora(500), lora(600))
val Inter = FontFamily(inter(400), inter(500), inter(600), inter(700))

private val heading = TextStyle(fontFamily = Lora, fontWeight = FontWeight.Medium)
private val body = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal)

val SbTypography = Typography(
    displaySmall = heading.copy(fontSize = 30.sp, lineHeight = 38.sp),          // Home greeting
    headlineLarge = heading.copy(fontSize = 32.sp, lineHeight = 40.sp),         // Lock screen title
    headlineMedium = heading.copy(fontSize = 26.sp, lineHeight = 34.sp),
    headlineSmall = heading.copy(fontSize = 24.sp, lineHeight = 32.sp),         // Screen titles
    titleLarge = heading.copy(fontSize = 20.sp, lineHeight = 28.sp),
    titleMedium = body.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp),
    titleSmall = body.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp),
    bodyLarge = body.copy(fontSize = 16.sp, lineHeight = 26.sp),                // Chat text (1.6x; sp like the rest so styles can animate)
    bodyMedium = body.copy(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = body.copy(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = body.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp),
    labelMedium = body.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp),
    labelSmall = body.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp),
)
