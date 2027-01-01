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
    /** A rest day: its bar in the week and its card on Today. */
    val rest: Color,
    /** The two colours of the lesson prompt card. */
    val lessonFrom: Color = Color(0xFFFF6FA1),
    val lessonTo: Color = Color(0xFFFF8A6B),
) {
    /** The lesson prompt card, and nothing else. Text on it is [lessonInk] (6:1 or better on every theme). */
    val lessonGradient: Brush get() = Brush.linearGradient(listOf(lessonFrom, lessonTo))
    val lessonInk: Color get() = Color(0xFF17080E)
}

val DarkTokens = Tokens(
    dark = true,
    bg = Color(0xFF0D1319), card = Color(0xFF19232C), ink = Color(0xFFF3F8FC),
    muted = Color(0xFFB2C4CF), line = Color(0xFF384A56), accent = Color(0xFF85E6C3),
    onAccent = Color(0xFF082B23), done = Color(0xFF8EE6AE), partly = Color(0xFFFFCD81),
    missed = Color(0xFFFF9698), rest = Color(0xFFA3BCFF),
    lessonFrom = Color(0xFF93E9C9), lessonTo = Color(0xFFACC7FF),
)

val RoseDark = Tokens(
    dark = true,
    bg = Color(0xFF17080E), card = Color(0xFF26111A), ink = Color(0xFFFBEFF2), muted = Color(0xFFD1A9B5), line = Color(0xFF432030),
    accent = Color(0xFFFF6FA1), onAccent = Color(0xFF17080E),
    done = Color(0xFF6FD3A0), partly = Color(0xFFF2B84B), missed = Color(0xFFFF7A7A), rest = Color(0xFF8EC5FF),
)

val LightTokens = Tokens(
    dark = false,
    bg = Color(0xFFEFF5F4), card = Color.White, ink = Color(0xFF112727),
    muted = Color(0xFF455F62), line = Color(0xFFCBDEDC), accent = Color(0xFF006850),
    onAccent = Color.White, done = Color(0xFF1F6B45), partly = Color(0xFF805100),
    missed = Color(0xFFB3303F), rest = Color(0xFF3F5FB8),
    lessonFrom = Color(0xFF93E9C9), lessonTo = Color(0xFFACC7FF),
)

val RoseLight = Tokens(
    dark = false,
    bg = Color(0xFFF5E9EC), card = Color(0xFFFDF6F7), ink = Color(0xFF2A0E18), muted = Color(0xFF6B4452), line = Color(0xFFEBD3D9),
    accent = Color(0xFF8E1B45), onAccent = Color(0xFFFFFFFF),
    done = Color(0xFF1F6B45), partly = Color(0xFF8A5A00), missed = Color(0xFFB3303F), rest = Color(0xFF3F5FB8),
)

private fun darkTheme(bg: Long, card: Long, ink: Long, muted: Long, line: Long, accent: Long, rest: Long, partly: Long = 0xFFF2B84B, from: Long, to: Long) = Tokens(
    dark = true, bg = Color(bg), card = Color(card), ink = Color(ink), muted = Color(muted), line = Color(line),
    accent = Color(accent), onAccent = Color(bg),
    done = Color(0xFF6FD3A0), partly = Color(partly), missed = Color(0xFFFF7A7A), rest = Color(rest),
    lessonFrom = Color(from), lessonTo = Color(to),
)

private fun lightTheme(bg: Long, card: Long, ink: Long, muted: Long, line: Long, accent: Long, rest: Long, from: Long, to: Long) = Tokens(
    dark = false, bg = Color(bg), card = Color(card), ink = Color(ink), muted = Color(muted), line = Color(line),
    accent = Color(accent), onAccent = Color(0xFFFFFFFF),
    done = Color(0xFF1F6B45), partly = Color(0xFF8A5A00), missed = Color(0xFFB3303F), rest = Color(rest),
    lessonFrom = Color(from), lessonTo = Color(to),
)

/** Extra themes. Every pair of text and background is at least 4.5:1 (checked in ThemesTest). */
val MidnightTokens = darkTheme(0xFF0B1220, 0xFF141D31, 0xFFE8EEFB, 0xFFA3B1CC, 0xFF24304A, 0xFF6FA8FF, 0xFFB79CFF, from = 0xFF6FA8FF, to = 0xFF8F7BFF)
val ForestTokens = darkTheme(0xFF0C1710, 0xFF14241A, 0xFFE9F5EC, 0xFFA6C4AF, 0xFF223A2A, 0xFFE0B341, 0xFF8EC5FF, partly = 0xFFF29B4B, from = 0xFFE0B341, to = 0xFFF29B4B)
val VioletTokens = darkTheme(0xFF120C1F, 0xFF1D1530, 0xFFF1EBFB, 0xFFB9A9D4, 0xFF33274D, 0xFFB892FF, 0xFF5CC8D6, from = 0xFFB892FF, to = 0xFFFF8FD0)
val GraphiteTokens = darkTheme(0xFF0D0D0F, 0xFF1A1A1E, 0xFFF2F2F4, 0xFFA8A8B2, 0xFF2C2C32, 0xFF7DD3FC, 0xFFC4B5FD, from = 0xFF7DD3FC, to = 0xFFA5B4FC)
val OceanTokens = lightTheme(0xFFE6F2F6, 0xFFF6FBFD, 0xFF0A2530, 0xFF3F6272, 0xFFCDE3EB, 0xFF0B6E8A, 0xFF5B4BB8, from = 0xFF7FD6EA, to = 0xFF8FB4FF)
val SandTokens = lightTheme(0xFFF3EDE0, 0xFFFBF8F1, 0xFF2B2418, 0xFF6A5C45, 0xFFE3D8C2, 0xFF9A4A12, 0xFF2F6E8C, from = 0xFFF2C46B, to = 0xFFEE9A6B)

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
    bodySmall = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    labelSmall = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
)

/** Numbers that should line up: tabular figures in Bricolage. */
val Numbers = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")

/** The stored names DARK, LIGHT and SYSTEM stay as they were; [tokens] is null for SYSTEM, which follows the phone. */
enum class ThemeMode(val label: String, val tokens: Tokens?) {
    DARK("Mint dark", DarkTokens),
    LIGHT("Mint light", LightTokens),
    ROSE_DARK("Rose dark", RoseDark),
    ROSE_LIGHT("Rose light", RoseLight),
    MIDNIGHT("Midnight", MidnightTokens),
    FOREST("Forest", ForestTokens),
    VIOLET("Violet", VioletTokens),
    GRAPHITE("Graphite", GraphiteTokens),
    OCEAN("Ocean", OceanTokens),
    SAND("Sand", SandTokens),
    SYSTEM("Same as phone", null),
}

@Composable
fun AppTheme(mode: ThemeMode = ThemeMode.DARK, content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val t = mode.tokens ?: if (systemDark) DarkTokens else LightTokens
    val dark = t.dark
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
