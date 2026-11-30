package com.rachitratnammudaliar.target.ui.theme

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.rachitratnammudaliar.target.R

/** The agreed design tokens. Flat colours; the one gradient is [Tokens.lessonGradient]. */
@Immutable
data class Tokens(
    val dark: Boolean,
    val bg: Color,
    val card: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val accent: Color,
    /** Text and icons on [accent]. */
    val onAccent: Color,
    val done: Color,
    val partly: Color,
    val missed: Color,
) {
    /** The lesson prompt card, and nothing else: pink to coral. Text on it is [lessonInk] (7.5:1). */
    val lessonGradient: Brush get() = Brush.linearGradient(listOf(Color(0xFFFF6FA1), Color(0xFFFF8A6B)))
    val lessonInk: Color get() = Color(0xFF17080E)
}

val DarkTokens = Tokens(
    dark = true,
    bg = Color(0xFF17080E), card = Color(0xFF26111A), ink = Color(0xFFFBEFF2), muted = Color(0xFFD1A9B5), line = Color(0xFF432030),
    accent = Color(0xFFFF6FA1), onAccent = Color(0xFF17080E),
    done = Color(0xFF6FD3A0), partly = Color(0xFFF2B84B), missed = Color(0xFFFF7A7A),
)

val LightTokens = Tokens(
    dark = false,
    bg = Color(0xFFF5E9EC), card = Color(0xFFFDF6F7), ink = Color(0xFF2A0E18), muted = Color(0xFF6B4452), line = Color(0xFFEBD3D9),
    accent = Color(0xFF8E1B45), onAccent = Color(0xFFFFFFFF),
    done = Color(0xFF1F6B45), partly = Color(0xFF8A5A00), missed = Color(0xFFB3303F),
)

val LocalTokens = staticCompositionLocalOf { DarkTokens }

/** False when the phone's animation setting is off (Developer options or Accessibility → Remove animations). */
val LocalMotion = staticCompositionLocalOf { true }

@OptIn(ExperimentalTextApi::class)
private fun bricolage(weight: Int) = Font(
    R.font.bricolage_grotesque, FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.Setting("opsz", 24f)),
)
@OptIn(ExperimentalTextApi::class)
private fun figtree(weight: Int) = Font(R.font.figtree, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

/** Headings and numbers. Bundled in the app, no network. */
val Bricolage = FontFamily(bricolage(400), bricolage(500), bricolage(600), bricolage(700), bricolage(800))
/** Body text. Bundled in the app, no network. */
val Figtree = FontFamily(figtree(400), figtree(500), figtree(600), figtree(700))

/** Sizes in sp so the phone's text size setting scales everything. */
private val AppTypography = Typography(
    displayLarge = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight.Bold, fontSize = 48.sp, lineHeight = 52.sp),
    displayMedium = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 40.sp),
    displaySmall = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp),
    headlineLarge = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp),
    headlineMedium = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 32.sp),
    headlineSmall = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 23.sp),
    titleSmall = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
    labelSmall = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp),
)

/** Numbers that should line up: tabular figures in Bricolage. */
val Numbers = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")

enum class ThemeMode(val label: String) { DARK("Dark"), LIGHT("Light"), SYSTEM("Same as phone") }

@Composable
fun AppTheme(mode: ThemeMode = ThemeMode.DARK, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val t = if (dark) DarkTokens else LightTokens
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = t.accent, onPrimary = t.onAccent,
        primaryContainer = t.card, onPrimaryContainer = t.ink,
        secondary = t.muted, onSecondary = t.bg,
        secondaryContainer = t.line, onSecondaryContainer = t.ink,
        background = t.bg, onBackground = t.ink,
        surface = t.bg, onSurface = t.ink, onSurfaceVariant = t.muted,
        surfaceVariant = t.card, surfaceContainerLowest = t.bg, surfaceContainerLow = t.card,
        surfaceContainer = t.card, surfaceContainerHigh = t.card, surfaceContainerHighest = t.line,
        surfaceTint = Color.Transparent,
        outline = t.muted, outlineVariant = t.line,
        error = t.missed, onError = t.bg,
        inverseSurface = t.ink, inverseOnSurface = t.bg, inversePrimary = t.accent,
    )
    val context = LocalContext.current
    val motion = remember(context) {
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f) > 0f
    }
    CompositionLocalProvider(LocalTokens provides t, LocalMotion provides motion) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, content = content)
    }
}
