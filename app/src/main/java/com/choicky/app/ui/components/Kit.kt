package com.choicky.app.ui.components

import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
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
import androidx.compose.ui.unit.em
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.drawBehind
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
import com.choicky.app.ui.theme.Day
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/*
 * The whole component kit, in Choicky's own language: warm black, sand light,
 * capsules and soft cards with a faint sand edge, Instrument Serif for the
 * moments that matter. Glass only on the things that float over content.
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

/** A bar's glass: clear and lightly frosted where the phone can blur, clear where it can't. */
@Composable
fun Modifier.barGlass(): Modifier {
    val b = LocalGlassBackdrop.current
    return if (b.blurs) with(b) { this@barGlass.frost(Color(0x26F1E6D5), 24.dp) } else background(Color(0x1FF1E6D5))
}

/** System bar sizes: [top] status bar, [bottom] navigation bar, [ime] bottom including the keyboard. */
data class Insets(val top: Dp = 0.dp, val bottom: Dp = 0.dp, val ime: Dp = 0.dp)

val LocalInsets = staticCompositionLocalOf { Insets() }

/**
 * The Choicky website, which the server also serves: policies live at "$site/privacy.html" and so on.
 * Empty in a build without a server, and then the app shows no policy links.
 */
val LocalSite = staticCompositionLocalOf { "" }

/** The light a section is lit by, which is what chosen things light up in: sand, or in Chores the sky ([Daylit]). */
val LocalLight = staticCompositionLocalOf { Palette.Accent }

// ------------------------------------------------------------------ shapes

/**
 * True inside a sheet. A sheet's surface is a step lighter than the page,
 * so the groups, fields and chips on it step up one shade too.
 */
val LocalRaised = staticCompositionLocalOf { false }

/** Glass for cards, rows and fields: see-through cream over the warm backdrop. A step denser in a sheet. */
val groupFill: Color
    @Composable get() = if (LocalRaised.current) Color(0x1FF1E6D5) else Color(0x14F1E6D5)

/** Glass for controls: a step denser than the cards they sit on. */
val controlFill: Color
    @Composable get() = if (LocalRaised.current) Color(0x2BF1E6D5) else Color(0x1FF1E6D5)

/**
 * The edge of a piece of glass: a hairline that catches the light at the top left, where the
 * light comes from, fades along the sides, and glints again at the bottom right.
 */
fun Modifier.rim(shape: Shape, strong: Boolean = false): Modifier = border(
    1.dp,
    Brush.linearGradient(
        listOf(
            Palette.Glow.copy(alpha = if (strong) 0.6f else 0.42f),
            Palette.Accent.copy(alpha = 0.12f),
            Palette.Accent.copy(alpha = 0.05f),
            Palette.Accent.copy(alpha = if (strong) 0.28f else 0.18f),
        ),
    ),
    shape,
)

/**
 * The room every screen sits in: warm black lit from above right, a little umber low on the
 * left and the logo's peach low on the right, so the glass on it has light to hold.
 */
fun Modifier.backdrop(): Modifier = background(Palette.Bg).drawBehind {
    val m = size.maxDimension
    drawRect(Brush.radialGradient(listOf(Color(0x3DCDB69A), Color(0x149A8068), Color.Transparent), center = Offset(size.width * 0.95f, -size.height * 0.04f), radius = m * 0.62f))
    drawRect(Brush.radialGradient(listOf(Color(0x33655447), Color.Transparent), center = Offset(size.width * 0.02f, size.height * 0.9f), radius = m * 0.55f))
    drawRect(Brush.radialGradient(listOf(Color(0x22D2AC87), Color.Transparent), center = Offset(size.width * 1.02f, size.height * 1.0f), radius = m * 0.38f))
}

object Shapes {
    val Card = RoundedCornerShape(30.dp)
    val Group = RoundedCornerShape(22.dp)
    val Field = RoundedCornerShape(18.dp)
    val Button = RoundedCornerShape(50)
    val Thumb = RoundedCornerShape(14.dp)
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

/** Squeezes a little while pressed, and springs back. */
@Composable
fun Modifier.pressable(enabled: Boolean = true, haptic: Boolean = false, role: Role? = Role.Button, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium), label = "press")
    val haptics = LocalHapticFeedback.current
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            alpha = if (pressed) 0.88f else 1f
        }
        .clickable(interactionSource = source, indication = null, enabled = enabled, role = role) {
            if (haptic) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }
}

/** Taps without the ripple or press effect, for rows that highlight themselves. */
@Composable
fun Modifier.tap(enabled: Boolean = true, role: Role? = null, onClick: () -> Unit): Modifier =
    clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = enabled, role = role, onClick = onClick)

/** Says whether this is the chosen one, for screen readers: colour alone doesn't. */
fun Modifier.chosen(on: Boolean): Modifier = semantics { selected = on }

// ----------------------------------------------------------------- buttons

enum class ButtonStyle { Filled, Gray, Plain, Destructive, /** The main thing to do in Chores: daylight, not lamplight. */ Daylight }

/** A capsule button. Filled is warm sand light; Gray is an outline; [loading] swaps the label for the rings. */
@Composable
fun Button(
    text: String,
    modifier: Modifier = Modifier,
    style: ButtonStyle = ButtonStyle.Filled,
    enabled: Boolean = true,
    loading: Boolean = false,
    onClick: () -> Unit,
) {
    val off = !enabled && !loading
    val fg = when {
        off -> Palette.Label3
        style == ButtonStyle.Filled -> Palette.OnAccent
        style == ButtonStyle.Daylight -> Day.Ink
        style == ButtonStyle.Plain -> Palette.Accent
        style == ButtonStyle.Destructive -> Palette.Red
        else -> Palette.Label
    }
    val fill = when {
        style == ButtonStyle.Filled && !off -> Modifier.background(Brush.verticalGradient(listOf(Color(0xFFE2CDB2), Palette.Accent, Color(0xFFBFA484))))
        style == ButtonStyle.Daylight && !off -> Modifier.background(Brush.verticalGradient(listOf(Color(0xFFC3DDF0), Day.Sky, Day.SkyDeep)))
        style == ButtonStyle.Filled || style == ButtonStyle.Daylight -> Modifier.background(controlFill)
        style == ButtonStyle.Plain -> Modifier
        else -> Modifier.border(1.dp, if (style == ButtonStyle.Destructive) Palette.Red.copy(alpha = 0.5f) else Palette.EdgeStrong, Shapes.Button)
    }
    Box(
        modifier
            .heightIn(min = 56.dp)
            .clip(Shapes.Button)
            .then(fill)
            .pressable(enabled = enabled && !loading, haptic = true, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 15.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            Spinner(color = fg, size = 22.dp)
        } else {
            Text(text, style = Ty.headline, color = fg, textAlign = TextAlign.Center)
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
    // At least 48 dp to touch, however small it's drawn.
    Box(
        modifier.minimumInteractiveComponentSize().size(size).clip(CircleShape).background(background)
            .then(if (background == Palette.Surface2 || background == Color.Transparent) Modifier.rim(CircleShape) else Modifier)
            .pressable(enabled = enabled, haptic = true, onClick = onClick),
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
        style = if (bold) Ty.headline else Ty.body.copy(fontWeight = FontWeight.Medium),
        color = if (enabled) color else Palette.Label3,
        modifier = modifier.pressable(enabled = enabled, onClick = onClick).padding(horizontal = 8.dp, vertical = 10.dp),
    )
}

/** Waiting: the logo's two rings, the shadow ring sliding out from the lit one and back. */
@Composable
fun Spinner(modifier: Modifier = Modifier, color: Color = Palette.Accent, size: Dp = 26.dp) {
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanosCompat()
        while (true) {
            val now = withFrameNanosCompat()
            t = ((now - start) / 1_000_000_000.0).toFloat()
        }
    }
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension * 0.3f
        val w = this.size.minDimension * 0.075f
        val k = (0.5f - 0.5f * cos(t * 2.6f)) // 0..1..0
        val lit = Offset(center.x + r * 0.5f, center.y)
        val shadow = Offset(lit.x - r * 1.05f * k, center.y)
        drawCircle(color.copy(alpha = color.alpha * 0.45f), r, shadow, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
        drawCircle(color, r, lit, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
    }
}

/** The next frame's time, in nanoseconds. */
private suspend fun withFrameNanosCompat(): Long = androidx.compose.runtime.withFrameNanos { it }

// ------------------------------------------------------------------ fields

/** A text field: a soft card whose sand edge lights up while you type. */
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
    val focus = remember { MutableInteractionSource() }
    val focused by focus.collectIsFocusedAsState()
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).clip(Shapes.Field).background(groupFill)
            .then(if (focused) Modifier.border(1.dp, LocalLight.current.copy(alpha = 0.75f), Shapes.Field) else Modifier.rim(Shapes.Field))
            .padding(start = 18.dp, end = 12.dp),
        verticalAlignment = if (lines > 1) Alignment.Top else Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f).padding(vertical = 15.dp)) {
            if (value.isEmpty()) Text(placeholder, style = style, color = Palette.Label3, maxLines = lines)
            BasicTextField(
                value = value,
                onValueChange = { onChange(it.take(maxLength)) },
                textStyle = style.copy(color = Palette.Label),
                cursorBrush = SolidColor(LocalLight.current),
                singleLine = lines == 1,
                minLines = lines,
                maxLines = if (lines == 1) 1 else lines + 4,
                keyboardOptions = if (password) keyboard.copy(keyboardType = KeyboardType.Password) else keyboard,
                interactionSource = focus,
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

/** A section label: small, spaced capitals with a sand dot, as on the website. */
@Composable
fun Header(text: String, modifier: Modifier = Modifier) {
    Row(modifier.padding(start = 6.dp, end = 16.dp, top = 28.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(5.dp).clip(CircleShape).background(Palette.Accent))
        HGap(8.dp)
        // Read as written: some screen readers spell out capitals.
        Text(
            text.uppercase(),
            style = Ty.caption.copy(letterSpacing = 0.16.em, fontWeight = FontWeight.SemiBold),
            color = Palette.Accent,
            modifier = Modifier.semantics { heading(); contentDescription = text },
        )
    }
}

@Composable
fun Footer(text: String, modifier: Modifier = Modifier) {
    Text(text, style = Ty.footnote, color = Palette.Label3, modifier = modifier.padding(start = 6.dp, end = 16.dp, top = 9.dp))
}

@Composable
fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(Shapes.Group).background(groupFill).rim(Shapes.Group), content = content)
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
            .background(if (pressed) Palette.Surface2 else Color.Transparent)
            .then(if (onClick != null) Modifier.clickable(interactionSource = source, indication = null, onClick = onClick) else Modifier),
    ) {
        Row(Modifier.heightIn(min = 56.dp).padding(start = 18.dp, end = 16.dp, top = 13.dp, bottom = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            if (leading != null) {
                leading()
                HGap(12.dp)
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = Ty.body.copy(fontWeight = FontWeight.Medium), color = titleColor)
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
                HGap(8.dp)
                GlyphIcon(Glyph.Chevron, LocalLight.current.copy(alpha = 0.7f), size = 13.dp)
            }
        }
        if (divider) Box(Modifier.padding(start = if (leading != null) 62.dp else 18.dp, end = 18.dp).fillMaxWidth().height(1.dp).background(Palette.Edge))
    }
}

/** A switch: a sand capsule with a dark knob when on, a quiet outline when off. */
@Composable
fun Switch(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, label: String? = null) {
    val knob by animateDpAsState(if (checked) 20.dp else 0.dp, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium), label = "knob")
    val haptics = LocalHapticFeedback.current
    Box(
        modifier
            .size(width = 50.dp, height = 30.dp)
            .clip(Shapes.Capsule)
            .background(if (checked) LocalLight.current else Palette.Surface2)
            .border(1.dp, if (checked) Color.Transparent else Palette.EdgeStrong, Shapes.Capsule)
            .semantics {
                toggleableState = ToggleableState(checked)
                label?.let { contentDescription = it }
            }
            .tap(role = Role.Switch) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onChange(!checked)
            }
            .padding(3.dp),
    ) {
        Box(Modifier.offset(x = knob).size(24.dp).clip(CircleShape).background(if (checked) Palette.OnAccent else Palette.Label2))
    }
}

/** A circle that fills with a check, for multi-select rows. */
@Composable
fun Check(checked: Boolean, modifier: Modifier = Modifier) {
    val pop by animateFloatAsState(if (checked) 1f else 0f, spring(dampingRatio = 0.45f, stiffness = 600f), label = "check")
    Box(
        modifier.semantics { stateDescription = if (checked) "Ticked" else "Not ticked" }
            .size(24.dp).clip(CircleShape).border(1.5.dp, if (checked) Color.Transparent else Palette.EdgeStrong, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.fillMaxSize().graphicsLayer { scaleX = pop; scaleY = pop; alpha = pop.coerceIn(0f, 1f) }.clip(CircleShape).background(LocalLight.current),
            contentAlignment = Alignment.Center,
        ) { GlyphIcon(Glyph.Check, Palette.OnAccent, size = 13.dp) }
    }
}

// ------------------------------------------------------------------ chips

/** A capsule: an outline when off; sand, with a check, when on. */
@Composable
fun Chip(text: String, selected: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: (() -> Unit)? = null) {
    Row(
        modifier
            .heightIn(min = 40.dp)
            .lit(selected, Shapes.Capsule, base = Color.Transparent, color = LocalLight.current)
            .border(1.dp, if (selected) Color.Transparent else if (enabled) Palette.EdgeStrong else Palette.Edge, Shapes.Capsule)
            .then(if (onClick != null) Modifier.chosen(selected).pressable(enabled = enabled, haptic = true, onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected) {
            GlyphIcon(Glyph.Check, Palette.OnAccent, size = 12.dp)
            HGap(6.dp)
        }
        Text(
            text,
            style = Ty.subhead.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
            color = when {
                selected -> Palette.OnAccent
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

/** Choosing one of a few: a capsule track with a sand pill that slides to the choice. */
@Composable
fun <T> Segmented(options: List<T>, selected: T, label: (T) -> String, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    val index = options.indexOf(selected).coerceAtLeast(0)
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier.fillMaxWidth().height(42.dp).clip(Shapes.Capsule).background(controlFill).rim(Shapes.Capsule).padding(3.dp),
    ) {
        val w = maxWidth / options.size
        val x by animateDpAsState(w * index, spring(dampingRatio = 0.75f, stiffness = 500f), label = "segment")
        Box(Modifier.offset(x = x).width(w).fillMaxHeight().clip(Shapes.Capsule).background(LocalLight.current))
        Row(Modifier.fillMaxSize()) {
            options.forEach { o ->
                val on = o == selected
                Box(Modifier.weight(1f).fillMaxHeight().chosen(on).tap(role = Role.RadioButton) { onSelect(o) }, contentAlignment = Alignment.Center) {
                    Text(label(o), style = Ty.subhead.copy(fontWeight = FontWeight.SemiBold), color = if (on) Palette.OnAccent else Palette.Label2, maxLines = 1)
                }
            }
        }
    }
}

/** A thin progress track, as at the top of sign-up. */
@Composable
fun Progress(fraction: Float, modifier: Modifier = Modifier) {
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(320), label = "progress")
    Box(modifier.fillMaxWidth().height(4.dp).clip(Shapes.Capsule).background(Palette.Surface2)) {
        Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(Shapes.Capsule).background(Brush.horizontalGradient(listOf(Palette.Clay, Palette.Accent, Palette.Glow))))
    }
}

// ------------------------------------------------------------------- bars

/** The large title that starts a top-level screen, with optional trailing actions. */
@Composable
fun LargeTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = Ty.largeTitle, color = Palette.Label, modifier = Modifier.weight(1f).padding(top = 4.dp).semantics { heading() })
        trailing()
    }
}

/** A pushed screen's bar: a round back button, the title in serif, trailing actions. */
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
    Box(modifier.fillMaxWidth().then(if (glass) Modifier.barGlass() else Modifier).height(58.dp).padding(horizontal = 12.dp)) {
        if (onBack != null) {
            Box(
                Modifier.align(Alignment.CenterStart).size(48.dp).clip(CircleShape).background(controlFill).rim(CircleShape)
                    .pressable(haptic = true, onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                GlyphIcon(Glyph.Back, Palette.Label, size = 18.dp, description = backLabel?.let { "Back to $it" } ?: "Back")
            }
        }
        Box(Modifier.align(Alignment.Center).widthIn(max = 240.dp)) {
            if (center != null) center() else Text(title, style = Ty.title2.copy(fontSize = 23.sp), color = Palette.Label, maxLines = 1, modifier = Modifier.semantics { heading() })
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

/** An empty state: the mark, a serif title and a line, centred. */
@Composable
fun Empty(title: String, body: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Mark(88.dp)
        Gap(20.dp)
        Text(title, style = Ty.title2, color = Palette.Label, textAlign = TextAlign.Center)
        Gap(8.dp)
        Text(body, style = Ty.subhead, color = Palette.Label2, textAlign = TextAlign.Center)
        if (action != null) {
            Gap(22.dp)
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
                    .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF211E1B), Palette.Surface)))
                    .rim(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp), strong = true)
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
                    Box(Modifier.size(width = 40.dp, height = 5.dp).clip(Shapes.Capsule).background(Palette.Accent.copy(alpha = 0.45f)))
                }
                Column(Modifier.padding(bottom = insets.ime)) {
                    CompositionLocalProvider(LocalRaised provides true) { content() }
                }
            }
        }
    }
}

/** A question that needs an answer: a card with a serif title and two capsules. */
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
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).tap(onClick = onDismiss), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 340.dp).padding(horizontal = 28.dp).clip(Shapes.Card).background(Palette.Surface).rim(Shapes.Card, strong = true).tap { }
                    .padding(22.dp),
            ) {
                Text(title, style = Ty.title2, color = Palette.Label)
                Gap(8.dp)
                Text(message, style = Ty.subhead, color = Palette.Label2)
                Gap(22.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(cancel, Modifier.weight(1f), style = ButtonStyle.Gray, onClick = onDismiss)
                    Button(confirm, Modifier.weight(1f), style = if (destructive) ButtonStyle.Destructive else ButtonStyle.Filled) { onDismiss(); onConfirm() }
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
        // Spoken when it appears: it's often the only sign that something failed.
        modifier = Modifier.align(Alignment.TopCenter).padding(top = insets.top + 8.dp, start = 16.dp, end = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
        enter = slideInVertically(spring(dampingRatio = 0.8f, stiffness = 500f)) { -it * 2 } + fadeIn(),
        exit = slideOutVertically(tween(200)) { -it * 2 } + fadeOut(),
    ) {
        val n = last ?: return@AnimatedVisibility
        Row(
            Modifier.widthIn(max = 560.dp).clip(Shapes.Group).background(Palette.Surface2).rim(Shapes.Group, strong = true).tap(onClick = onDismiss)
                .padding(horizontal = 18.dp, vertical = 12.dp),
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
