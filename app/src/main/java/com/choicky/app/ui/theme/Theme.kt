package com.choicky.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.choicky.core.CompanionStage
import com.choicky.core.Stat

/** Night-city palette: deep indigo sky, sakura pink, neon cyan, lantern gold. */
object Palette {
    val Night0 = Color(0xFF07051A)
    val Night1 = Color(0xFF110B2E)
    val Night2 = Color(0xFF1D1450)
    val Night3 = Color(0xFF2B1A63)

    val Sakura = Color(0xFFFF7EB6)
    val SakuraDeep = Color(0xFFE0457F)
    val Cyan = Color(0xFF59F3FF)
    val Violet = Color(0xFFA98BFF)
    val Gold = Color(0xFFFFD36E)
    val Ember = Color(0xFFFF9F5A)
    val Jade = Color(0xFF7CFFB2)
    val Danger = Color(0xFFFF5C7A)

    val Text = Color(0xFFF4F1FF)
    val TextDim = Color(0xFFB7AEDB)
    val TextMuted = Color(0xFF7C74A6)

    val GlassTop = Color(0x1FFFFFFF)
    val GlassBottom = Color(0x0AFFFFFF)
    val GlassStroke = Color(0x2EFFFFFF)

    val Ink = Color(0xFF2A1B4A)

    val heroGradient = Brush.linearGradient(listOf(Sakura, Violet))
    val focusGradient = Brush.linearGradient(listOf(Cyan, Violet))
    val goldGradient = Brush.linearGradient(listOf(Gold, Ember))
}

fun statColor(stat: Stat): Color = when (stat) {
    Stat.FOCUS -> Palette.Cyan
    Stat.INTELLECT -> Palette.Violet
    Stat.VITALITY -> Palette.Jade
    Stat.SPIRIT -> Palette.Sakura
    Stat.CRAFT -> Palette.Ember
    Stat.BOND -> Palette.Gold
}

/** Body (light, deep) and glow colours for each of Yori's evolutions. */
data class StageColors(val light: Color, val deep: Color, val glow: Color, val iris: Color)

fun stageColors(stage: CompanionStage): StageColors = when (stage) {
    CompanionStage.SPARK -> StageColors(Color(0xFFFFF4D6), Color(0xFFFFC36B), Color(0xFFFFD36E), Color(0xFFFF8A3D))
    CompanionStage.EMBER -> StageColors(Color(0xFFFFE2C7), Color(0xFFFF7E4F), Color(0xFFFF9F5A), Color(0xFFE0457F))
    CompanionStage.LANTERN -> StageColors(Color(0xFFFFEAF3), Color(0xFFFF8CC0), Color(0xFFFF7EB6), Color(0xFF8A4DFF))
    CompanionStage.AURORA -> StageColors(Color(0xFFE6FDFF), Color(0xFF8FB8FF), Color(0xFF59F3FF), Color(0xFF6A3DFF))
    CompanionStage.KAIROS -> StageColors(Color(0xFFFFFFFF), Color(0xFFFFD98A), Color(0xFFFFF0B0), Color(0xFF00B8D9))
}

/** Display font (numbers, headings). Injected so the UI stays platform-neutral. */
val LocalDisplayFont = staticCompositionLocalOf<FontFamily> { FontFamily.Default }

@Composable
fun ChoickyTheme(displayFont: FontFamily = FontFamily.Default, content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = Palette.Sakura,
        onPrimary = Palette.Night0,
        secondary = Palette.Cyan,
        onSecondary = Palette.Night0,
        tertiary = Palette.Gold,
        background = Palette.Night0,
        onBackground = Palette.Text,
        surface = Palette.Night1,
        onSurface = Palette.Text,
        surfaceVariant = Palette.Night2,
        onSurfaceVariant = Palette.TextDim,
        outline = Palette.GlassStroke,
        error = Palette.Danger,
    )
    val type = Typography(
        displayLarge = TextStyle(fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 56.sp, letterSpacing = (-0.5).sp),
        displayMedium = TextStyle(fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 40.sp),
        displaySmall = TextStyle(fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 30.sp),
        headlineMedium = TextStyle(fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 26.sp, letterSpacing = 0.5.sp),
        headlineSmall = TextStyle(fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = 0.5.sp),
        titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp),
        titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
        titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
        bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
        bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
        labelLarge = TextStyle(fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = 1.sp),
        labelMedium = TextStyle(fontFamily = displayFont, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, letterSpacing = 1.sp),
        labelSmall = TextStyle(fontFamily = displayFont, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = 1.2.sp),
    )
    CompositionLocalProvider(LocalDisplayFont provides displayFont) {
        MaterialTheme(colorScheme = scheme, typography = type, content = content)
    }
}
