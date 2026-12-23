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
 * Warm black glass. The neutrals come from one brown ramp (#171615 #38312B #655447 #9A8068
 * #CDB69A #F1E6D5): near-black surfaces, cream text, sand as the accent. Sand is light, so
 * anything sitting on it uses [OnAccent], not white.
 */
object Palette {
    val Bg = Color(0xFF0C0B0A)
    /** Grouped rows, cards, fields. */
    val Surface = Color(0xFF171615)
    /** Controls on a surface, chips, the second level of a sheet. */
    val Surface2 = Color(0xFF26221F)
    val Surface3 = Color(0xFF38312B)

    val Label = Color(0xFFF1E6D5)
    /**
     * Second and third voices. Both stay above 4.5:1 on the page, on cards and in sheets, even
     * where the backdrop is brightest: safety advice is set in the third.
     */
    val Label2 = Color(0xC4F1E6D5)
    val Label3 = Color(0x9CF1E6D5)
    val Label4 = Color(0x33F1E6D5)
    val Separator = Color(0x8C655447)

    val Sand = Color(0xFFCDB69A)
    val Clay = Color(0xFF9A8068)
    val Red = Color(0xFFFF6A5E)
    val Green = Color(0xFF7FCF8E)
    val Orange = Color(0xFFE8A867)

    /** Hairline edges on cards and controls: sand, faint. */
    val Edge = Color(0x24CDB69A)
    val EdgeStrong = Color(0x4DCDB69A)
    /** The logo's light, for the like and match moments. */
    val Glow = Color(0xFFF7DCC0)
    val Peach = Color(0xFFEBC7A3)
    val Accent = Sand
    /** Text and icons on an [Accent] fill. */
    val OnAccent = Color(0xFF171615)
    /** Glass bars: tint over the blurred content. */
    val Bar = Color(0xFF141210)
}

/**
 * Chores' own light. The rest of Choicky is lamplight on dark glass: evenings. A chore happens
 * in the daytime, on paper: a token slip in the brand's cream, written in ink and stamped in
 * blue. Blue is the only cool colour in the app, so it never reads as an error or a warning.
 */
object Day {
    val Paper = Color(0xFFF3E9DA)
    val PaperShade = Color(0xFFE4D6C1)
    val Ink = Color(0xFF171615)
    /** The quieter ink. 6.9:1 on paper. */
    val Ink2 = Color(0xFF574A3E)
    /** What's printed on the slip before anything is written: the dial's ring, the perforation. */
    val Print = Color(0x3D171615)
    /** Stamp ink, on paper: 6:1. */
    val Stamp = Color(0xFF245A8D)
    /** The same blue as light, on the dark room. */
    val Sky = Color(0xFFA9CBE3)
    val SkyDeep = Color(0xFF86B2D1)
}

@Immutable
data class ChoickyFonts(val text: FontFamily = FontFamily.Default, val display: FontFamily = FontFamily.Default)

val LocalFonts = staticCompositionLocalOf { ChoickyFonts() }

/**
 * Choicky's own type: Instrument Serif for names, titles and the big moments (the website's serif),
 * Instrument Sans for everything you read and tap. The style names are kept from the old scale.
 */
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
                largeTitle = TextStyle(fontFamily = d, fontWeight = FontWeight.Normal, fontSize = 42.sp, lineHeight = 44.sp, letterSpacing = (-0.012).em),
                title1 = TextStyle(fontFamily = d, fontWeight = FontWeight.Normal, fontSize = 34.sp, lineHeight = 37.sp, letterSpacing = (-0.01).em),
                title2 = TextStyle(fontFamily = d, fontWeight = FontWeight.Normal, fontSize = 27.sp, lineHeight = 31.sp, letterSpacing = (-0.006).em),
                title3 = TextStyle(fontFamily = t, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 24.sp, letterSpacing = (-0.01).em),
                headline = TextStyle(fontFamily = t, fontWeight = FontWeight.SemiBold, fontSize = 16.5.sp, lineHeight = 22.sp),
                body = TextStyle(fontFamily = t, fontWeight = FontWeight.Normal, fontSize = 16.5.sp, lineHeight = 23.sp),
                callout = TextStyle(fontFamily = t, fontWeight = FontWeight.Normal, fontSize = 15.5.sp, lineHeight = 21.sp),
                subhead = TextStyle(fontFamily = t, fontWeight = FontWeight.Normal, fontSize = 14.5.sp, lineHeight = 20.sp),
                footnote = TextStyle(fontFamily = t, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
                caption = TextStyle(fontFamily = t, fontWeight = FontWeight.Medium, fontSize = 11.5.sp, lineHeight = 15.sp, letterSpacing = 0.02.em),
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
