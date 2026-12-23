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
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * One dark room, one light. Surfaces are flat and step up in three even shades; the only colour
 * is the logo's peach, kept for what you can do. Peach is light, so what sits on it is [OnAccent].
 */
object Palette {
    val Bg = Color(0xFF0F0F0E)
    /** Cards, fields, sheets. */
    val Surface = Color(0xFF1B1A19)
    /** Controls on a surface, and what's pressed. */
    val Surface2 = Color(0xFF282624)
    val Surface3 = Color(0xFF3B3835)

    val Label = Color(0xFFF5F2ED)
    /** Second and third voices. Both stay above 4.5:1 on the page, on cards and in sheets. */
    val Label2 = Color(0xBFF5F2ED)
    val Label3 = Color(0x94F5F2ED)
    val Label4 = Color(0x33F5F2ED)
    val Separator = Color(0x1FF5F2ED)

    val Clay = Color(0xFF9A8068)
    val Red = Color(0xFFFF6A5E)
    val Orange = Color(0xFFE8A867)

    /** The logo's light. */
    val Glow = Color(0xFFF7DCC0)
    val Accent = Color(0xFFEBC7A3)
    /** Text and icons on an [Accent] fill. */
    val OnAccent = Color(0xFF171615)
}

/**
 * Chores' own light. Plans are evenings; a chore happens in the daytime, on a paper token written
 * in ink. Blue is the only cool colour in the app, so it never reads as an error or a warning.
 */
object Day {
    /** The room by day: the same dark, turned cool. */
    val Room = Color(0xFF0D1216)
    val Paper = Color(0xFFF1E9DC)
    val Ink = Color(0xFF171615)
    /** The quieter ink. 6.9:1 on paper. */
    val Ink2 = Color(0xFF574A3E)
    /** What's printed on the slip before anything is written: the dial's ring, the perforation. */
    val Print = Color(0x33171615)
    /** Stamp ink, on paper: 6:1. */
    val Stamp = Color(0xFF245A8D)
    /** The same blue as light, on the dark room. */
    val Sky = Color(0xFFA9CBE3)
}

/** [text] is everything. [display] is only for the name Choicky, as on the website. */
@Immutable
data class ChoickyFonts(val text: FontFamily = FontFamily.Default, val display: FontFamily = FontFamily.Default)

val LocalFonts = staticCompositionLocalOf { ChoickyFonts() }

/** One family, Instrument Sans, and size and weight do the rest. */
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
            // Titles break into even lines, so none ends on a word by itself.
            fun title(size: Int, line: Int, track: Double, weight: FontWeight = FontWeight.SemiBold) =
                TextStyle(fontFamily = f.text, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = track.em, lineBreak = LineBreak.Heading)
            fun text(size: Double, line: Int, weight: FontWeight = FontWeight.Normal) =
                TextStyle(fontFamily = f.text, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)
            return TypeScale(
                largeTitle = title(32, 37, -0.025, FontWeight.Bold),
                title1 = title(27, 32, -0.022, FontWeight.Bold),
                title2 = title(21, 26, -0.015),
                title3 = title(18, 23, -0.01),
                headline = text(16.0, 21, FontWeight.SemiBold),
                body = text(16.0, 22),
                callout = text(15.0, 21),
                subhead = text(14.5, 20),
                footnote = text(13.0, 18),
                caption = text(11.5, 15, FontWeight.Medium),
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
