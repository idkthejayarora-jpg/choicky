package com.choicky.app.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.choicky.core.CompanionStage
import com.choicky.core.Stat

/**
 * Obsidian glass: near-black graphite surfaces, the dark-appearance system
 * colours people know from iOS, and a single electric-blue accent. Colour is
 * used for meaning (stats, rings, warnings), never for decoration.
 */
object Palette {
    // Surfaces, darkest first
    val Base = Color(0xFF030406)
    val Base1 = Color(0xFF080A0F)
    val Base2 = Color(0xFF0E1118)
    val Raised = Color(0xFF161A22)

    // Label hierarchy (primary → quaternary)
    val Label = Color(0xFFF5F6F8)
    val Label2 = Color(0xA8EBEBF5)
    val Label3 = Color(0x66EBEBF5)
    val Label4 = Color(0x33EBEBF5)
    val Separator = Color(0x24FFFFFF)

    // System accents, dark appearance
    val Blue = Color(0xFF0A84FF)
    val Cyan = Color(0xFF64D2FF)
    val Indigo = Color(0xFF5E5CE6)
    val Purple = Color(0xFFBF5AF2)
    val Green = Color(0xFF30D158)
    val Mint = Color(0xFF63E6E2)
    val Yellow = Color(0xFFFFD60A)
    val Orange = Color(0xFFFF9F0A)
    val Red = Color(0xFFFF453A)
    val Graphite = Color(0xFF8E8E93)

    val Accent = Blue

    // Glass
    val GlassTint = Color(0xFF181B23)
    val GlassEdge = Color(0x5CFFFFFF)
    val Fill = Color(0x2E787880)
    val Fill2 = Color(0x3D787880)
}

fun statColor(stat: Stat): Color = when (stat) {
    Stat.FOCUS -> Palette.Blue
    Stat.INTELLECT -> Palette.Indigo
    Stat.VITALITY -> Palette.Green
    Stat.SPIRIT -> Palette.Mint
    Stat.CRAFT -> Palette.Orange
    Stat.BOND -> Palette.Purple
}

/** Text that sits on a filled colour: dark on the bright accents, white on the rest. */
fun onColor(color: Color): Color {
    val l = 0.2126f * color.red + 0.7152f * color.green + 0.0722f * color.blue
    return if (l > 0.62f) Color(0xFF0A0B0E) else Color.White
}

/** Body (light, deep), aura and eye colours for each of Yori's evolutions: steel to gold. */
data class StageColors(val light: Color, val deep: Color, val glow: Color, val iris: Color)

fun stageColors(stage: CompanionStage): StageColors = when (stage) {
    CompanionStage.SPARK -> StageColors(Color(0xFFF2F5FA), Color(0xFF8A97AD), Color(0xFFB8C7E0), Color(0xFF0A84FF))
    CompanionStage.EMBER -> StageColors(Color(0xFFE6EEF9), Color(0xFF5F7FB0), Color(0xFF64D2FF), Color(0xFF0A84FF))
    CompanionStage.LANTERN -> StageColors(Color(0xFFE4EAFF), Color(0xFF3F55C8), Color(0xFF6E86FF), Color(0xFF0A84FF))
    CompanionStage.AURORA -> StageColors(Color(0xFFE2FBFF), Color(0xFF2F9FC4), Color(0xFF63E6E2), Color(0xFF0A84FF))
    CompanionStage.KAIROS -> StageColors(Color(0xFFFFF7E3), Color(0xFFB8913F), Color(0xFFFFD60A), Color(0xFFFF9F0A))
}

/** Two cuts of one family, the way Apple splits Text and Display: Display above ~20 sp. */
@Immutable
data class ChoickyFonts(val text: FontFamily = FontFamily.Default, val display: FontFamily = FontFamily.Default)

val LocalFonts = staticCompositionLocalOf { ChoickyFonts() }

/** Bold display numerals with tabular figures, so counters don't jitter as they tick. */
@Composable
@ReadOnlyComposable
fun numberStyle(size: TextUnit, weight: FontWeight = FontWeight.Bold): TextStyle = TextStyle(
    fontFamily = LocalFonts.current.display,
    fontWeight = weight,
    fontSize = size,
    letterSpacing = (-0.025).em,
    fontFeatureSettings = "tnum",
)

@Composable
fun ChoickyTheme(fonts: ChoickyFonts = ChoickyFonts(), content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = Palette.Accent,
        onPrimary = Color.White,
        secondary = Palette.Cyan,
        onSecondary = Palette.Base,
        tertiary = Palette.Yellow,
        background = Palette.Base,
        onBackground = Palette.Label,
        surface = Palette.Base1,
        onSurface = Palette.Label,
        surfaceVariant = Palette.Raised,
        onSurfaceVariant = Palette.Label2,
        outline = Palette.Separator,
        error = Palette.Red,
    )
    val d = fonts.display
    val t = fonts.text
    val type = Typography(
        displayLarge = TextStyle(fontFamily = d, fontWeight = FontWeight.Bold, fontSize = 60.sp, lineHeight = 64.sp, letterSpacing = (-0.03).em, fontFeatureSettings = "tnum"),
        displayMedium = TextStyle(fontFamily = d, fontWeight = FontWeight.Bold, fontSize = 44.sp, lineHeight = 50.sp, letterSpacing = (-0.025).em, fontFeatureSettings = "tnum"),
        displaySmall = TextStyle(fontFamily = d, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.022).em),
        headlineLarge = TextStyle(fontFamily = d, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.02).em),
        headlineMedium = TextStyle(fontFamily = d, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.018).em),
        headlineSmall = TextStyle(fontFamily = d, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.016).em),
        titleLarge = TextStyle(fontFamily = d, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 25.sp, letterSpacing = (-0.014).em),
        titleMedium = TextStyle(fontFamily = t, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp, letterSpacing = (-0.012).em),
        titleSmall = TextStyle(fontFamily = t, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = (-0.01).em),
        bodyLarge = TextStyle(fontFamily = t, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 23.sp, letterSpacing = (-0.011).em),
        bodyMedium = TextStyle(fontFamily = t, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 21.sp, letterSpacing = (-0.009).em),
        bodySmall = TextStyle(fontFamily = t, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = (-0.004).em),
        labelLarge = TextStyle(fontFamily = t, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 21.sp, letterSpacing = (-0.011).em),
        labelMedium = TextStyle(fontFamily = t, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 17.sp, fontFeatureSettings = "tnum"),
        labelSmall = TextStyle(fontFamily = t, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.06.em),
    )
    CompositionLocalProvider(LocalFonts provides fonts) {
        MaterialTheme(colorScheme = scheme, typography = type) {
            CompositionLocalProvider(LocalContentColor provides Palette.Label, content = content)
        }
    }
}
