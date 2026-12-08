package com.choicky.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.net.Notice
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/*
 * The whole component kit. iOS conventions, dark appearance: grouped inset
 * lists, continuous corners, one accent, glass only on the bars that float
 * over content. Nothing decorative.
 */

// ---------------------------------------------------------------- backdrop

/**
 * Where glass gets its blur. Android 12+ supplies a real backdrop blur;
 * previews and older phones get a denser tint instead.
 */
interface GlassBackdrop {
    val blurs: Boolean
    /** Marks a layer that glass may blur. Glass only blurs layers with a lower [z]. */
    fun Modifier.layer(z: Float): Modifier
    /** Draws the blurred backdrop inside this node. Apply after clipping. */
    fun Modifier.frost(tint: Color, radius: Dp): Modifier
}

object NoBlur : GlassBackdrop {
    override val blurs = false
    override fun Modifier.layer(z: Float): Modifier = this
    override fun Modifier.frost(tint: Color, radius: Dp): Modifier = this
}

val LocalGlassBackdrop = staticCompositionLocalOf<GlassBackdrop> { NoBlur }

@Composable
fun Modifier.glassLayer(z: Float): Modifier = with(LocalGlassBackdrop.current) { this@glassLayer.layer(z) }

/** A bar's glass: real blur where the phone can, a near-opaque tint where it can't. */
@Composable
fun Modifier.barGlass(): Modifier {
    val b = LocalGlassBackdrop.current
    return if (b.blurs) with(b) { this@barGlass.frost(Palette.Bar.copy(alpha = 0.72f), 24.dp) } else background(Palette.Bar.copy(alpha = 0.96f))
}

/** System bar sizes: [top] status bar, [bottom] navigation bar, [ime] bottom including the keyboard. */
data class Insets(val top: Dp = 0.dp, val bottom: Dp = 0.dp, val ime: Dp = 0.dp)

val LocalInsets = staticCompositionLocalOf { Insets() }

/**
 * The Choicky website, which the server also serves: policies live at "$site/privacy.html" and so on.
 * Empty in a build without a server, and then the app shows no policy links.
 */
val LocalSite = staticCompositionLocalOf { "" }

// ------------------------------------------------------------------ shapes

/** iOS continuous ("squircle") corners: the curve eases into the straight edge. */
class ContinuousShape(private val radius: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width
        val h = size.height
        val k = 1.52866483f
        val r = min(with(density) { radius.toPx() }, min(w, h) / 2f / k)
        val p = Path().apply {
            moveTo(k * r, 0f)
            lineTo(w - k * r, 0f)
            cubicTo(w - 1.08849323f * r, 0f, w - 0.86840689f * r, 0f, w - 0.63149399f * r, 0.07491100f * r)
            cubicTo(w - 0.37282392f * r, 0.16905899f * r, w - 0.16905899f * r, 0.37282392f * r, w - 0.07491100f * r, 0.63149399f * r)
            cubicTo(w, 0.86840689f * r, w, 1.08849323f * r, w, k * r)
            lineTo(w, h - k * r)
            cubicTo(w, h - 1.08849323f * r, w, h - 0.86840689f * r, w - 0.07491100f * r, h - 0.63149399f * r)
            cubicTo(w - 0.16905899f * r, h - 0.37282392f * r, w - 0.37282392f * r, h - 0.16905899f * r, w - 0.63149399f * r, h - 0.07491100f * r)
            cubicTo(w - 0.86840689f * r, h, w - 1.08849323f * r, h, w - k * r, h)
            lineTo(k * r, h)
            cubicTo(1.08849323f * r, h, 0.86840689f * r, h, 0.63149399f * r, h - 0.07491100f * r)
            cubicTo(0.37282392f * r, h - 0.16905899f * r, 0.16905899f * r, h - 0.37282392f * r, 0.07491100f * r, h - 0.63149399f * r)
            cubicTo(0f, h - 0.86840689f * r, 0f, h - 1.08849323f * r, 0f, h - k * r)
            lineTo(0f, k * r)
            cubicTo(0f, 1.08849323f * r, 0f, 0.86840689f * r, 0.07491100f * r, 0.63149399f * r)
            cubicTo(0.16905899f * r, 0.37282392f * r, 0.37282392f * r, 0.16905899f * r, 0.63149399f * r, 0.07491100f * r)
            cubicTo(0.86840689f * r, 0f, 1.08849323f * r, 0f, k * r, 0f)
            close()
        }
        return Outline.Generic(p)
    }
}

/**
 * True inside a sheet. A sheet's surface is a step lighter than the page,
 * so the groups, fields and chips on it step up one shade too.
 */
val LocalRaised = staticCompositionLocalOf { false }

/** Fill for grouped rows and fields: one step above what they sit on. */
val groupFill: Color
    @Composable get() = if (LocalRaised.current) Palette.Surface2 else Palette.Surface

/** Fill for chips and gray buttons: two steps above. */
val controlFill: Color
    @Composable get() = if (LocalRaised.current) Palette.Surface3 else Palette.Surface2

object Shapes {
    val Card = ContinuousShape(22.dp)
    val Group = ContinuousShape(12.dp)
    val Field = ContinuousShape(12.dp)
    val Button = ContinuousShape(14.dp)
    val Thumb = ContinuousShape(10.dp)
    val Capsule = RoundedCornerShape(50)
}

const val HAIRLINE = 0.5f

// ------------------------------------------------------------------ basics

@Composable
fun Gap(h: Dp) = Spacer(Modifier.height(h))

@Composable
fun HGap(w: Dp) = Spacer(Modifier.width(w))

@Composable
fun Divider(modifier: Modifier = Modifier, inset: Dp = 0.dp) {
    Box(modifier.padding(start = inset).fillMaxWidth().height(HAIRLINE.dp).background(Palette.Separator))
}

/** Dims and shrinks a touch while pressed, like a UIButton. */
@Composable
fun Modifier.pressable(enabled: Boolean = true, haptic: Boolean = false, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "press")
    val haptics = LocalHapticFeedback.current
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            alpha = if (pressed) 0.7f else 1f
        }
        .clickable(interactionSource = source, indication = null, enabled = enabled) {
            if (haptic) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }
}

/** Taps without the ripple or press effect, for rows that highlight themselves. */
@Composable
fun Modifier.tap(enabled: Boolean = true, onClick: () -> Unit): Modifier =
    clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = enabled, onClick = onClick)

// ----------------------------------------------------------------- buttons

enum class ButtonStyle { Filled, Gray, Plain, Destructive }

/** A full-width iOS "large" button. [loading] swaps the label for a spinner. */
@Composable
fun Button(
    text: String,
    modifier: Modifier = Modifier,
    style: ButtonStyle = ButtonStyle.Filled,
    enabled: Boolean = true,
    loading: Boolean = false,
    onClick: () -> Unit,
) {
    val (bg, fg) = when (style) {
        ButtonStyle.Filled -> Palette.Accent to Palette.OnAccent
        ButtonStyle.Gray -> controlFill to Palette.Label
        ButtonStyle.Plain -> Color.Transparent to Palette.Accent
        ButtonStyle.Destructive -> controlFill to Palette.Red
    }
    val off = !enabled && !loading
    Box(
        modifier
            .heightIn(min = 52.dp)
            .clip(Shapes.Button)
            .background(if (off && style == ButtonStyle.Filled) controlFill else bg)
            .pressable(enabled = enabled && !loading, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            Spinner(color = fg, size = 20.dp)
        } else {
            Text(text, style = Ty.headline, color = if (off) Palette.Label3 else fg, textAlign = TextAlign.Center)
        }
    }
}

/** A round icon button, as on the swipe deck and in nav bars. */
@Composable
fun RoundButton(
    glyph: Glyph,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    background: Color = Palette.Surface2,
    tint: Color = Palette.Label,
    iconSize: Dp = size * 0.46f,
    enabled: Boolean = true,
    description: String? = null,
    onClick: () -> Unit,
) {
    Box(
        modifier.size(size).clip(CircleShape).background(background).pressable(enabled = enabled, haptic = true, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(glyph, if (enabled) tint else Palette.Label3, size = iconSize, description = description)
    }
}

/** Text-only nav bar action. */
@Composable
fun BarButton(text: String, modifier: Modifier = Modifier, bold: Boolean = false, color: Color = Palette.Accent, enabled: Boolean = true, onClick: () -> Unit) {
    Text(
        text,
        style = if (bold) Ty.headline else Ty.body,
        color = if (enabled) color else Palette.Label3,
        modifier = modifier.pressable(enabled = enabled, onClick = onClick).padding(horizontal = 8.dp, vertical = 10.dp),
    )
}

/** The iOS activity indicator: eight spokes fading round. */
@Composable
fun Spinner(modifier: Modifier = Modifier, color: Color = Palette.Label2, size: Dp = 22.dp) {
    var step by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(90)
            step = (step + 1) % 8
        }
    }
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2f
        repeat(8) { i ->
            val a = (i * 45.0 - 90.0) * PI / 180.0
            val age = (step - i + 8) % 8
            val c = Offset(center.x + cos(a).toFloat() * r * 0.62f, center.y + sin(a).toFloat() * r * 0.62f)
            val o = Offset(center.x + cos(a).toFloat() * r, center.y + sin(a).toFloat() * r)
            drawLine(color.copy(alpha = color.alpha * (1f - age / 9f)), c, o, strokeWidth = r * 0.2f, cap = StrokeCap.Round)
        }
    }
}

// ------------------------------------------------------------------ fields

/** An iOS text field on a filled background. */
@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    password: Boolean = false,
    maxLength: Int = Int.MAX_VALUE,
    lines: Int = 1,
    style: TextStyle = Ty.body,
    trailing: (@Composable () -> Unit)? = null,
) {
    var reveal by remember { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth().heightIn(min = 52.dp).clip(Shapes.Field).background(groupFill).padding(start = 16.dp, end = 12.dp),
        verticalAlignment = if (lines > 1) Alignment.Top else Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f).padding(vertical = 15.dp)) {
            if (value.isEmpty()) Text(placeholder, style = style, color = Palette.Label3, maxLines = lines)
            BasicTextField(
                value = value,
                onValueChange = { onChange(it.take(maxLength)) },
                textStyle = style.copy(color = Palette.Label),
                cursorBrush = SolidColor(Palette.Accent),
                singleLine = lines == 1,
                minLines = lines,
                maxLines = if (lines == 1) 1 else lines + 4,
                keyboardOptions = if (password) keyboard.copy(keyboardType = KeyboardType.Password) else keyboard,
                visualTransformation = if (password && !reveal) PasswordVisualTransformation() else VisualTransformation.None,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        when {
            password -> Text(
                if (reveal) "Hide" else "Show",
                style = Ty.subhead,
                color = Palette.Accent,
                modifier = Modifier.align(Alignment.CenterVertically).tap { reveal = !reveal }.padding(6.dp),
            )
            trailing != null -> Box(Modifier.align(Alignment.CenterVertically)) { trailing() }
        }
    }
}

// ------------------------------------------------------------ grouped list

@Composable
fun Header(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = Ty.footnote,
        color = Palette.Label2,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 26.dp, bottom = 7.dp),
    )
}

@Composable
fun Footer(text: String, modifier: Modifier = Modifier) {
    Text(text, style = Ty.footnote, color = Palette.Label2, modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 7.dp))
}

@Composable
fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(Shapes.Group).background(groupFill), content = content)
}

/**
 * One row of a grouped list: optional leading view, title (and subtitle),
 * a trailing value or control, a chevron when it navigates.
 */
@Composable
fun Cell(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    value: String? = null,
    titleColor: Color = Palette.Label,
    chevron: Boolean = false,
    divider: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Column(
        modifier
            .fillMaxWidth()
            .background(if (pressed) Palette.Surface3 else Color.Transparent)
            .then(if (onClick != null) Modifier.clickable(interactionSource = source, indication = null, onClick = onClick) else Modifier),
    ) {
        Row(Modifier.heightIn(min = 46.dp).padding(start = 16.dp, end = 14.dp, top = 11.dp, bottom = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            if (leading != null) {
                leading()
                HGap(12.dp)
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = Ty.body, color = titleColor)
                if (subtitle != null) Text(subtitle, style = Ty.footnote, color = Palette.Label2)
            }
            if (value != null) {
                HGap(8.dp)
                Text(value, style = Ty.body, color = Palette.Label2, maxLines = 1)
            }
            if (trailing != null) {
                HGap(8.dp)
                trailing()
            }
            if (chevron) {
                HGap(6.dp)
                GlyphIcon(Glyph.Chevron, Palette.Label3, size = 14.dp)
            }
        }
        if (divider) Divider(inset = if (leading != null) 60.dp else 16.dp)
    }
}

/** iOS switch: green when on. */
@Composable
fun Switch(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val knob by animateDpAsState(if (checked) 20.dp else 0.dp, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium), label = "knob")
    val haptics = LocalHapticFeedback.current
    Box(
        modifier
            .size(width = 51.dp, height = 31.dp)
            .clip(Shapes.Capsule)
            .background(if (checked) Palette.Accent else Palette.Surface3)
            .tap {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onChange(!checked)
            }
            .padding(2.dp),
    ) {
        Box(Modifier.offset(x = knob).size(27.dp).clip(CircleShape).background(Color.White))
    }
}

/** A circle that fills with a check, for multi-select rows. */
@Composable
fun Check(checked: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier.size(22.dp).clip(CircleShape).background(if (checked) Palette.Accent else Palette.Surface3),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) GlyphIcon(Glyph.Check, Palette.OnAccent, size = 13.dp)
    }
}

// ------------------------------------------------------------------ chips

/** A pill. Selected chips invert to white on black, the quietest strong state. */
@Composable
fun Chip(text: String, selected: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: (() -> Unit)? = null) {
    Box(
        modifier
            .heightIn(min = 36.dp)
            .clip(Shapes.Capsule)
            .background(if (selected) Palette.Label else controlFill)
            .then(if (onClick != null) Modifier.pressable(enabled = enabled, haptic = true, onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = Ty.subhead.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
            color = when {
                selected -> Color.Black
                enabled -> Palette.Label
                else -> Palette.Label3
            },
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipFlow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
fun ChipRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

/** iOS segmented control. */
@Composable
fun <T> Segmented(options: List<T>, selected: T, label: (T) -> String, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    Row(modifier.fillMaxWidth().height(34.dp).clip(Shapes.Thumb).background(controlFill).padding(2.dp)) {
        options.forEach { o ->
            val on = o == selected
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(ContinuousShape(8.dp)).background(if (on) Palette.Surface3 else Color.Transparent).tap { onSelect(o) },
                contentAlignment = Alignment.Center,
            ) {
                Text(label(o), style = Ty.footnote.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium), color = Palette.Label, maxLines = 1)
            }
        }
    }
}

/** A thin progress track, as at the top of sign-up. */
@Composable
fun Progress(fraction: Float, modifier: Modifier = Modifier) {
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(320), label = "progress")
    Box(modifier.fillMaxWidth().height(3.dp).clip(Shapes.Capsule).background(Palette.Surface2)) {
        Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(Shapes.Capsule).background(Palette.Label))
    }
}

// ------------------------------------------------------------------- bars

/** The large title that starts a top-level screen, with optional trailing actions. */
@Composable
fun LargeTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = Ty.largeTitle, color = Palette.Label, modifier = Modifier.weight(1f))
        trailing()
    }
}

/** A pushed screen's bar: back chevron, centred title, trailing actions. */
@Composable
fun NavBar(
    title: String = "",
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backLabel: String? = null,
    glass: Boolean = false,
    center: (@Composable () -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Box(modifier.fillMaxWidth().then(if (glass) Modifier.barGlass() else Modifier).height(48.dp).padding(horizontal = 6.dp)) {
        if (onBack != null) {
            Row(
                Modifier.align(Alignment.CenterStart).pressable(onClick = onBack).padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlyphIcon(Glyph.Back, Palette.Accent, size = 22.dp, description = "Back")
                if (backLabel != null) Text(backLabel, style = Ty.body, color = Palette.Accent)
            }
        }
        Box(Modifier.align(Alignment.Center).widthIn(max = 240.dp)) {
            if (center != null) center() else Text(title, style = Ty.headline, color = Palette.Label, maxLines = 1)
        }
        Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically, content = trailing)
    }
}

/** The standard scrolling page with side margins and a readable width. */
@Composable
fun Page(
    modifier: Modifier = Modifier,
    padding: Dp = 16.dp,
    bottom: Dp = 24.dp,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 640.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = padding),
            horizontalAlignment = horizontalAlignment,
        ) {
            content()
            Gap(bottom)
        }
    }
}

/** An empty state: a title and a line, centred. */
@Composable
fun Empty(title: String, body: String, modifier: Modifier = Modifier, glyph: Glyph? = null, action: (@Composable () -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (glyph != null) {
            GlyphIcon(glyph, Palette.Label3, size = 44.dp)
            Gap(14.dp)
        }
        Text(title, style = Ty.title3, color = Palette.Label, textAlign = TextAlign.Center)
        Gap(6.dp)
        Text(body, style = Ty.subhead, color = Palette.Label2, textAlign = TextAlign.Center)
        if (action != null) {
            Gap(20.dp)
            action()
        }
    }
}

// ----------------------------------------------------------------- overlays

/**
 * A bottom sheet: dims what is behind, slides up, and goes away on a tap
 * outside or a drag down on its grabber.
 */
@Composable
fun Sheet(visible: Boolean, onDismiss: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val insets = LocalInsets.current
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(visible, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).tap(onClick = onDismiss))
        }
        AnimatedVisibility(
            visible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(spring(dampingRatio = 0.9f, stiffness = 500f)) { it },
            exit = slideOutVertically(tween(220)) { it },
        ) {
            var drag by remember { mutableFloatStateOf(0f) }
            Column(
                modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .padding(top = insets.top + 40.dp)
                    .graphicsLayer { translationY = drag.coerceAtLeast(0f) }
                    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                    .background(Palette.Surface)
                    .tap { },
            ) {
                Box(
                    Modifier.fillMaxWidth().height(22.dp).pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = { if (drag > 120f) onDismiss(); drag = 0f },
                            onDragCancel = { drag = 0f },
                        ) { _, dy -> drag += dy }
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(width = 36.dp, height = 5.dp).clip(Shapes.Capsule).background(Palette.Label3))
                }
                Column(Modifier.padding(bottom = insets.ime)) {
                    CompositionLocalProvider(LocalRaised provides true) { content() }
                }
            }
        }
    }
}

/** An iOS alert: title, message, and a row of buttons. */
@Composable
fun Alert(
    visible: Boolean,
    title: String,
    message: String,
    confirm: String,
    destructive: Boolean = false,
    cancel: String = "Cancel",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AnimatedVisibility(visible, enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)).tap(onClick = onDismiss), contentAlignment = Alignment.Center) {
            Column(Modifier.width(280.dp).clip(Shapes.Group).background(Palette.Surface2).tap { }) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(title, style = Ty.headline, color = Palette.Label, textAlign = TextAlign.Center)
                    Gap(4.dp)
                    Text(message, style = Ty.footnote, color = Palette.Label, textAlign = TextAlign.Center)
                }
                Divider()
                Row(Modifier.height(46.dp)) {
                    Box(Modifier.weight(1f).fillMaxHeight().tap(onClick = onDismiss), contentAlignment = Alignment.Center) {
                        Text(cancel, style = Ty.body, color = Palette.Accent)
                    }
                    Box(Modifier.width(HAIRLINE.dp).fillMaxHeight().background(Palette.Separator))
                    Box(Modifier.weight(1f).fillMaxHeight().tap { onDismiss(); onConfirm() }, contentAlignment = Alignment.Center) {
                        Text(confirm, style = Ty.headline, color = if (destructive) Palette.Red else Palette.Accent)
                    }
                }
            }
        }
    }
}

/** A short message that drops in from the top and leaves by itself. */
@Composable
fun BoxScope.Toast(notice: Notice?, onDismiss: () -> Unit) {
    val insets = LocalInsets.current
    LaunchedEffect(notice?.id) {
        if (notice != null) {
            delay(if (notice.error) 4200 else 2600)
            onDismiss()
        }
    }
    var last by remember { mutableStateOf(notice) }
    if (notice != null) last = notice
    AnimatedVisibility(
        notice != null,
        modifier = Modifier.align(Alignment.TopCenter).padding(top = insets.top + 8.dp, start = 16.dp, end = 16.dp),
        enter = slideInVertically(spring(dampingRatio = 0.8f, stiffness = 500f)) { -it * 2 } + fadeIn(),
        exit = slideOutVertically(tween(200)) { -it * 2 } + fadeOut(),
    ) {
        val n = last ?: return@AnimatedVisibility
        Row(
            Modifier.widthIn(max = 560.dp).clip(Shapes.Capsule).background(Palette.Surface2).tap(onClick = onDismiss).padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (n.error) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(Palette.Red))
                HGap(10.dp)
            }
            Text(n.text, style = Ty.subhead, color = Palette.Label)
        }
    }
}

/** A small rotation helper for icons that point another way. */
fun Modifier.turned(degrees: Float): Modifier = rotate(degrees)

/** Big numerals for counters. */
@Composable
fun Number(text: String, modifier: Modifier = Modifier, size: Int = 28, color: Color = Palette.Label) {
    Text(text, style = Ty.title1.copy(fontSize = size.sp, fontFeatureSettings = "tnum"), color = color, modifier = modifier)
}
