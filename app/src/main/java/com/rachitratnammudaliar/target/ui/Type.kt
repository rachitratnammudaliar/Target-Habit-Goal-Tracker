@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.rachitratnammudaliar.target.ui

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.rachitratnammudaliar.target.R

/** Figtree for reading, Bricolage Grotesque for headings and big numbers. Both are bundled: no network. */
val Figtree = FontFamily(
    Font(R.font.figtree_variable, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.figtree_variable, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.figtree_variable, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.figtree_variable, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)

val Bricolage = FontFamily(
    Font(R.font.bricolage_variable, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.bricolage_variable, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)

private fun TextStyle.heading() = copy(fontFamily = Bricolage, fontWeight = FontWeight.Bold)
private fun TextStyle.reading() = copy(fontFamily = Figtree)

private val base = Typography()

val AppTypography = Typography(
    displayLarge = base.displayLarge.heading(),
    displayMedium = base.displayMedium.heading(),
    displaySmall = base.displaySmall.heading(),
    headlineLarge = base.headlineLarge.heading(),
    headlineMedium = base.headlineMedium.heading(),
    headlineSmall = base.headlineSmall.heading(),
    titleLarge = base.titleLarge.heading(),
    titleMedium = base.titleMedium.reading(),
    titleSmall = base.titleSmall.reading(),
    bodyLarge = base.bodyLarge.reading(),
    bodyMedium = base.bodyMedium.reading(),
    bodySmall = base.bodySmall.reading(),
    labelLarge = base.labelLarge.reading(),
    labelMedium = base.labelMedium.reading(),
    labelSmall = base.labelSmall.reading(),
)
