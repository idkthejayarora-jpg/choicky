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
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * The iOS dark-appearance system colours, and nothing else. One accent (blue)
 * for actions; red only for destructive actions and errors; green only for
 * switches. Photos carry the colour.
 */
/**
 * Warm black glass. The neutrals come from one brown ramp (#171615 #38312B #655447 #9A8068
 * #CDB69A #F1E6D5): near-black surfaces, cream text, and sand as the accent where iOS would
 * use blue. Sand is light, so anything sitting on it uses [OnAccent], not white.
 */
object Palette {
    val Bg = Color(0xFF0C0B0A)
    /** Grouped rows, cards, fields. */
    val Surface = Color(0xFF171615)
    /** Controls on a surface, chips, the second level of a sheet. */
    val Surface2 = Color(0xFF26221F)
    val Surface3 = Color(0xFF38312B)

    val Label = Color(0xFFF1E6D5)
    val Label2 = Color(0xA6F1E6D5)
    val Label3 = Color(0x59F1E6D5)
    val Label4 = Color(0x33F1E6D5)
    val Separator = Color(0x8C655447)

    val Sand = Color(0xFFCDB69A)
    val Clay = Color(0xFF9A8068)
    val Red = Color(0xFFFF6A5E)
    val Green = Color(0xFF7FCF8E)
    val Orange = Color(0xFFE8A867)

    val Accent = Sand
    /** Text and icons on an [Accent] fill. */
    val OnAccent = Color(0xFF171615)
    /** Glass bars: tint over the blurred content. */
    val Bar = Color(0xFF141210)
}

@Immutable
data class ChoickyFonts(val text: FontFamily = FontFamily.Default, val display: FontFamily = FontFamily.Default)

val LocalFonts = staticCompositionLocalOf { ChoickyFonts() }

/** The iOS text styles, set in Inter (Display cut from 20 pt up, as Apple splits SF Pro). */
@Immutable
data class TypeScale(
    val largeTitle: TextStyle,
    val title1: TextStyle,
    val title2: TextStyle,
    val title3: TextStyle,
    val headline: TextStyle,
    val body: TextStyle,
    val callout: TextStyle,
    val subhead: TextStyle,
    val footnote: TextStyle,
    val caption: TextStyle,
) {
    companion object {
        fun of(f: ChoickyFonts): TypeScale {
            val d = f.display
            val t = f.text
            return TypeScale(
                largeTitle = TextStyle(fontFamily = d, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 41.sp, letterSpacing = (-0.022).em),
                title1 = TextStyle(fontFamily = d, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.02).em),
                title2 = TextStyle(fontFamily = d, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.017).em),
                title3 = TextStyle(fontFamily = d, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 25.sp, letterSpacing = (-0.015).em),
                headline = TextStyle(fontFamily = t, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp, letterSpacing = (-0.014).em),
                body = TextStyle(fontFamily = t, fontWeight = FontWeight.Normal, fontSize = 17.sp, lineHeight = 22.sp, letterSpacing = (-0.014).em),
                callout = TextStyle(fontFamily = t, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 21.sp, letterSpacing = (-0.012).em),
                subhead = TextStyle(fontFamily = t, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = (-0.01).em),
                footnote = TextStyle(fontFamily = t, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = (-0.006).em),
                caption = TextStyle(fontFamily = t, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
            )
        }
    }
}

val LocalType = staticCompositionLocalOf { TypeScale.of(ChoickyFonts()) }

/** Shorthand: `Ty.body`, `Ty.headline`. */
object Ty {
    val largeTitle: TextStyle @Composable @ReadOnlyComposable get() = LocalType.current.largeTitle
    val title1: TextStyle @Composable @ReadOnlyComposable get() = LocalType.current.title1
    val title2: TextStyle @Composable @ReadOnlyComposable get() = LocalType.current.title2
    val title3: TextStyle @Composable @ReadOnlyComposable get() = LocalType.current.title3
    val headline: TextStyle @Composable @ReadOnlyComposable get() = LocalType.current.headline
    val body: TextStyle @Composable @ReadOnlyComposable get() = LocalType.current.body
    val callout: TextStyle @Composable @ReadOnlyComposable get() = LocalType.current.callout
    val subhead: TextStyle @Composable @ReadOnlyComposable get() = LocalType.current.subhead
    val footnote: TextStyle @Composable @ReadOnlyComposable get() = LocalType.current.footnote
    val caption: TextStyle @Composable @ReadOnlyComposable get() = LocalType.current.caption
}

@Composable
fun ChoickyTheme(fonts: ChoickyFonts = ChoickyFonts(), content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = Palette.Accent,
        onPrimary = Palette.OnAccent,
        background = Palette.Bg,
        onBackground = Palette.Label,
        surface = Palette.Bg,
        onSurface = Palette.Label,
        surfaceVariant = Palette.Surface,
        onSurfaceVariant = Palette.Label2,
        outline = Palette.Separator,
        error = Palette.Red,
    )
    val type = TypeScale.of(fonts)
    CompositionLocalProvider(LocalFonts provides fonts, LocalType provides type) {
        MaterialTheme(colorScheme = scheme, typography = Typography(bodyLarge = type.body)) {
            CompositionLocalProvider(LocalContentColor provides Palette.Label, content = content)
        }
    }
}
