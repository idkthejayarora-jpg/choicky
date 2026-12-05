package com.choicky.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.numberStyle
import com.choicky.app.ui.theme.onColor
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.roundToInt

// ----------------------------------------------------------------- backdrop

/**
 * Where glass gets its blur. The Android app supplies a real backdrop blur;
 * previews and phones older than Android 12 get a denser tint instead, so the
 * UI reads the same either way.
 */
interface GlassBackdrop {
    /** True when glass surfaces really blur what is behind them. */
    val blurs: Boolean

    /** Marks a layer that glass may blur. Glass inside a layer only blurs layers with a lower [z]. */
    fun Modifier.layer(z: Float): Modifier

    /** Draws the blurred backdrop inside this node. Apply after clipping to the surface's shape. */
    fun Modifier.frost(tint: Color, radius: Dp): Modifier
}

object NoBlur : GlassBackdrop {
    override val blurs = false
    override fun Modifier.layer(z: Float): Modifier = this
    override fun Modifier.frost(tint: Color, radius: Dp): Modifier = this
}

val LocalGlassBackdrop = staticCompositionLocalOf<GlassBackdrop> { NoBlur }

@Composable
fun Modifier.glassLayer(z: Float): Modifier {
    val backdrop = LocalGlassBackdrop.current
    return with(backdrop) { this@glassLayer.layer(z) }
}

// ------------------------------------------------------------------- shapes

/**
 * Continuous ("squircle") corners like iOS, rather than circular arcs: the
 * curve starts earlier and eases into the straight edge, so corners never
 * look pinched. Control points follow the well-known iOS 7 approximation.
 */
class ContinuousShape(private val radius: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width
        val h = size.height
        val r = min(with(density) { radius.toPx() }, min(w, h) / 2f / 1.52866483f)
        val p = Path().apply {
            moveTo(1.52866483f * r, 0f)
            lineTo(w - 1.52866483f * r, 0f)
            cubicTo(w - 1.08849323f * r, 0f, w - 0.86840689f * r, 0f, w - 0.63149399f * r, 0.07491100f * r)
            cubicTo(w - 0.37282392f * r, 0.16905899f * r, w - 0.16905899f * r, 0.37282392f * r, w - 0.07491100f * r, 0.63149399f * r)
            cubicTo(w, 0.86840689f * r, w, 1.08849323f * r, w, 1.52866483f * r)
            lineTo(w, h - 1.52866483f * r)
            cubicTo(w, h - 1.08849323f * r, w, h - 0.86840689f * r, w - 0.07491100f * r, h - 0.63149399f * r)
            cubicTo(w - 0.16905899f * r, h - 0.37282392f * r, w - 0.37282392f * r, h - 0.16905899f * r, w - 0.63149399f * r, h - 0.07491100f * r)
            cubicTo(w - 0.86840689f * r, h, w - 1.08849323f * r, h, w - 1.52866483f * r, h)
            lineTo(1.52866483f * r, h)
            cubicTo(1.08849323f * r, h, 0.86840689f * r, h, 0.63149399f * r, h - 0.07491100f * r)
            cubicTo(0.37282392f * r, h - 0.16905899f * r, 0.16905899f * r, h - 0.37282392f * r, 0.07491100f * r, h - 0.63149399f * r)
            cubicTo(0f, h - 0.86840689f * r, 0f, h - 1.08849323f * r, 0f, h - 1.52866483f * r)
            lineTo(0f, 1.52866483f * r)
            cubicTo(0f, 1.08849323f * r, 0f, 0.86840689f * r, 0.07491100f * r, 0.63149399f * r)
            cubicTo(0.16905899f * r, 0.37282392f * r, 0.37282392f * r, 0.16905899f * r, 0.63149399f * r, 0.07491100f * r)
            cubicTo(0.86840689f * r, 0f, 1.08849323f * r, 0f, 1.52866483f * r, 0f)
            close()
        }
        return Outline.Generic(p)
    }
}

object Shapes {
    val Card = ContinuousShape(26.dp)
    val Inner = ContinuousShape(18.dp)
    val Tile = ContinuousShape(11.dp)
    val Small = ContinuousShape(9.dp)
    val Capsule = RoundedCornerShape(50)
}

val Hairline = 0.8.dp

// ------------------------------------------------------------------ surfaces

enum class Material(val blurTint: Float, val solidTint: Float, val radius: Dp) {
    Thin(0.38f, 0.74f, 22.dp),
    Regular(0.52f, 0.84f, 30.dp),
    Thick(0.66f, 0.92f, 40.dp),
}

/**
 * The base surface: blurred backdrop, a faint top-lit sheen, and a hairline
 * edge that is brighter at the top, like light catching a pane of glass.
 */
@Composable
fun Glass(
    modifier: Modifier = Modifier,
    shape: Shape = Shapes.Card,
    material: Material = Material.Regular,
    tint: Color = Palette.GlassTint,
    accent: Color? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val backdrop = LocalGlassBackdrop.current
    val edge = accent ?: Color.White
    Box(
        modifier
            .clip(shape)
            .then(with(backdrop) { Modifier.frost(tint.copy(alpha = material.blurTint), material.radius) })
            .background(if (backdrop.blurs) Color.Transparent else tint.copy(alpha = material.solidTint))
            .background(
                Brush.verticalGradient(
                    listOf((accent ?: Color.White).copy(alpha = if (accent != null) 0.10f else 0.06f), Color.White.copy(alpha = 0.012f)),
                ),
            )
            .border(
                Hairline,
                Brush.verticalGradient(
                    listOf(edge.copy(alpha = if (accent != null) 0.62f else 0.30f), edge.copy(alpha = 0.06f), Color.White.copy(alpha = 0.10f)),
                ),
                shape,
            ),
        content = content,
    )
}

/** The everyday card: glass with padding and an optional tap action. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    accent: Color? = null,
    shape: Shape = Shapes.Card,
    padding: Dp = 18.dp,
    material: Material = Material.Regular,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tap = if (onClick != null) Modifier.pressable(onClick = onClick) else Modifier
    Glass(modifier.then(tap), shape = shape, material = material, accent = accent) {
        Column(Modifier.fillMaxWidth().padding(padding), content = content)
    }
}

/**
 * Apple-style press feedback: a slight shrink and dim instead of a ripple,
 * plus a light haptic tick.
 */
@Composable
fun Modifier.pressable(enabled: Boolean = true, haptic: Boolean = true, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.965f else 1f, spring(stiffness = Spring.StiffnessMediumLow), label = "press")
    val haptics = LocalHapticFeedback.current
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            alpha = if (pressed) 0.86f else 1f
        }
        .clickable(interactionSource = source, indication = null, enabled = enabled) {
            if (haptic) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }
}

// ------------------------------------------------------------------- buttons

enum class ButtonKind { Filled, Tinted, Glass, Plain }

@Composable
fun ActionButton(
    text: String,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.Filled,
    color: Color = Palette.Accent,
    enabled: Boolean = true,
    sub: String? = null,
    glyph: Glyph? = null,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    val fg = when {
        !enabled -> Palette.Label3
        kind == ButtonKind.Filled -> onColor(color)
        kind == ButtonKind.Glass -> Palette.Label
        else -> color
    }
    val inner: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (glyph != null) {
                    GlyphIcon(glyph, fg, size = if (compact) 16.dp else 18.dp)
                    Spacer(Modifier.width(7.dp))
                }
                Text(
                    text,
                    style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelLarge,
                    color = fg,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (sub != null) {
                Text(sub, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp), color = fg.copy(alpha = 0.72f), textAlign = TextAlign.Center, maxLines = 1)
            }
        }
    }
    val pad = Modifier.padding(horizontal = if (compact) 14.dp else 20.dp, vertical = if (sub != null) 9.dp else if (compact) 8.dp else 14.dp)
    val base = modifier.defaultMinSize(minHeight = if (compact) 36.dp else 50.dp).pressable(enabled = enabled, onClick = onClick)
    when (kind) {
        ButtonKind.Glass -> Glass(base, shape = Shapes.Capsule, material = Material.Thin) {
            Box(pad.align(Alignment.Center), contentAlignment = Alignment.Center) { inner() }
        }
        else -> {
            val bg = when {
                kind == ButtonKind.Plain -> Color.Transparent
                !enabled -> Palette.Fill
                kind == ButtonKind.Filled -> color
                else -> color.copy(alpha = 0.17f)
            }
            Box(
                base
                    .clip(Shapes.Capsule)
                    .background(bg)
                    .then(
                        if (kind == ButtonKind.Filled && enabled) {
                            Modifier.background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Transparent)))
                        } else {
                            Modifier
                        },
                    )
                    .then(pad),
                contentAlignment = Alignment.Center,
            ) { inner() }
        }
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, color: Color = Palette.Accent, enabled: Boolean = true, sub: String? = null, glyph: Glyph? = null, onClick: () -> Unit) =
    ActionButton(text, modifier, ButtonKind.Filled, color, enabled, sub, glyph, onClick = onClick)

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, color: Color = Palette.Accent, enabled: Boolean = true, sub: String? = null, glyph: Glyph? = null, onClick: () -> Unit) =
    ActionButton(text, modifier, ButtonKind.Tinted, color, enabled, sub, glyph, onClick = onClick)

@Composable
fun GlassButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, sub: String? = null, glyph: Glyph? = null, onClick: () -> Unit) =
    ActionButton(text, modifier, ButtonKind.Glass, Palette.Label, enabled, sub, glyph, onClick = onClick)

/** Press and hold to confirm: for anything you might regret. Fills left to right, ticks when done. */
@Composable
fun HoldButton(text: String, modifier: Modifier = Modifier, color: Color = Palette.Red, holdMillis: Int = 1600, onConfirm: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    Box(
        modifier
            .defaultMinSize(minHeight = 50.dp)
            .clip(Shapes.Capsule)
            .background(color.copy(alpha = 0.14f))
            .drawWithContent {
                drawRect(color.copy(alpha = 0.32f), size = Size(size.width * progress.value, size.height))
                drawContent()
            }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    val job = scope.launch {
                        progress.animateTo(1f, tween(holdMillis, easing = LinearEasing))
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onConfirm()
                    }
                    tryAwaitRelease()
                    job.cancel()
                    scope.launch { progress.animateTo(0f, tween(220)) }
                })
            }
            .padding(horizontal = 18.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

// ---------------------------------------------------------------- chips etc.

@Composable
fun Tag(text: String, color: Color, modifier: Modifier = Modifier, filled: Boolean = false) {
    Box(
        modifier
            .clip(Shapes.Capsule)
            .background(if (filled) color else color.copy(alpha = 0.16f))
            .padding(horizontal = 9.dp, vertical = 3.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), color = if (filled) onColor(color) else color, maxLines = 1)
    }
}

/** Ki, the in-game currency, as a small glass capsule. */
@Composable
fun KiChip(ki: Int, modifier: Modifier = Modifier) {
    Glass(modifier, shape = Shapes.Capsule, material = Material.Thin) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphIcon(Glyph.Diamond, Palette.Cyan, size = 14.dp)
            Spacer(Modifier.width(6.dp))
            Text("$ki", style = numberStyle(15.sp, FontWeight.SemiBold), color = Palette.Label)
            Spacer(Modifier.width(3.dp))
            Text("Ki", style = MaterialTheme.typography.labelMedium, color = Palette.Label2)
        }
    }
}

/** Round glass icon button (settings, close, back). */
@Composable
fun CircleGlyphButton(glyph: Glyph, modifier: Modifier = Modifier, size: Dp = 38.dp, tint: Color = Palette.Label, onClick: () -> Unit) {
    Glass(modifier.size(size).pressable(onClick = onClick), shape = CircleShape, material = Material.Thin) {
        GlyphIcon(glyph, tint, size = size * 0.48f, modifier = Modifier.align(Alignment.Center))
    }
}

/** A coloured squircle tile, like a Settings icon, holding a kanji or a glyph. */
@Composable
fun IconTile(color: Color, modifier: Modifier = Modifier, size: Dp = 30.dp, kanji: String? = null, glyph: Glyph? = null, dim: Boolean = false) {
    val c = if (dim) color.copy(alpha = 0.35f) else color
    Box(
        modifier
            .size(size)
            .clip(ContinuousShape(size * 0.3f))
            .background(Brush.verticalGradient(listOf(lerpWhite(c, 0.18f), c)))
            .border(Hairline, Color.White.copy(alpha = 0.18f), ContinuousShape(size * 0.3f)),
        contentAlignment = Alignment.Center,
    ) {
        when {
            kanji != null -> Text(kanji, color = onColor(c), fontSize = (size.value * 0.5f).sp, fontWeight = FontWeight.Bold)
            glyph != null -> GlyphIcon(glyph, onColor(c), size = size * 0.58f)
        }
    }
}

private fun lerpWhite(c: Color, f: Float) = Color(
    red = c.red + (1f - c.red) * f,
    green = c.green + (1f - c.green) * f,
    blue = c.blue + (1f - c.blue) * f,
    alpha = c.alpha,
)

// ------------------------------------------------------------------ headers

/** Large-title header with a small date line above it, as on iOS summary screens. */
@Composable
fun ScreenHeader(title: String, overline: String? = null, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            if (overline != null) Text(overline.uppercase(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp), color = Palette.Label3)
            Text(title, style = MaterialTheme.typography.displaySmall, color = Palette.Label)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), content = trailing)
    }
}

/** Section title in the modern iOS style: bold, sentence case, optional accent action. */
@Composable
fun SectionTitle(title: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 22.dp, bottom = 10.dp, start = 2.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = Palette.Label, modifier = Modifier.weight(1f))
        if (action != null) {
            Text(
                action,
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.Accent,
                modifier = if (onAction != null) Modifier.pressable(onClick = onAction) else Modifier,
            )
        }
    }
}

/** Small-caps footnote header for grouped lists (Settings). */
@Composable
fun GroupHeader(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
        color = Palette.Label3,
        modifier = Modifier.padding(start = 16.dp, top = 22.dp, bottom = 7.dp),
    )
}

@Composable
fun GroupFooter(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = Palette.Label3, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 7.dp))
}

// -------------------------------------------------------------------- lists

/** A grouped, inset list: one glass card, rows separated by inset hairlines. */
@Composable
fun GroupedList(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Glass(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    divider: Boolean = true,
    titleColor: Color = Palette.Label,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Column(modifier.fillMaxWidth().then(if (onClick != null) Modifier.pressable(onClick = onClick) else Modifier)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = if (subtitle != null) 11.dp else 13.dp), verticalAlignment = Alignment.CenterVertically) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(13.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), color = titleColor)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Palette.Label2)
            }
            if (trailing != null) {
                Spacer(Modifier.width(10.dp))
                trailing()
            }
        }
        if (divider) Box(Modifier.padding(start = if (leading != null) 59.dp else 16.dp).fillMaxWidth().height(Hairline).background(Palette.Separator))
    }
}

/** Trailing "value ›" for list rows. */
@Composable
fun ValueChevron(value: String? = null, color: Color = Palette.Label2) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (value != null) {
            Text(value, style = MaterialTheme.typography.bodyLarge, color = color)
            Spacer(Modifier.width(6.dp))
        }
        GlyphIcon(Glyph.Chevron, Palette.Label3, size = 14.dp)
    }
}

// ----------------------------------------------------------------- controls

/** iOS-style switch: green when on, a white knob that glides across. */
@Composable
fun GlassSwitch(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val knob by animateDpAsState(if (checked) 20.dp else 0.dp, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium), label = "knob")
    val haptics = LocalHapticFeedback.current
    Box(
        modifier
            .size(width = 51.dp, height = 31.dp)
            .clip(Shapes.Capsule)
            .background(if (checked) Palette.Green else Palette.Fill2)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onChange(!checked)
            }
            .padding(2.dp),
    ) {
        Box(
            Modifier
                .offset(x = knob)
                .size(27.dp)
                .drawBehind { drawCircle(Color.Black.copy(alpha = 0.25f), radius = size.minDimension / 2f + 1.5f, center = center + Offset(0f, 1.5f)) }
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

/**
 * Thin-track slider with a white knob. Reports a 0..1 fraction; callers snap
 * to their own steps. Ticks a haptic each time the snapped value changes.
 */
@Composable
fun GlassSlider(fraction: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier, color: Color = Palette.Accent, steps: Int = 0) {
    val density = LocalDensity.current
    var widthPx by remember { mutableFloatStateOf(1f) }
    val haptics = LocalHapticFeedback.current
    var lastStep by remember { mutableStateOf(-1) }
    val latestOnChange by rememberUpdatedState(onChange)
    val latestSteps by rememberUpdatedState(steps)
    fun report(x: Float) {
        val f = (x / widthPx).coerceIn(0f, 1f)
        if (latestSteps > 0) {
            val s = (f * latestSteps).roundToInt()
            if (s != lastStep) {
                if (lastStep >= 0) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                lastStep = s
            }
        }
        latestOnChange(f)
    }
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(32.dp)
            .pointerInput(Unit) { detectTapGestures { report(it.x) } }
            .pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> report(change.position.x) } },
        contentAlignment = Alignment.CenterStart,
    ) {
        widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val f = fraction.coerceIn(0f, 1f)
        Box(Modifier.fillMaxWidth().height(4.dp).clip(Shapes.Capsule).background(Palette.Fill2))
        Box(Modifier.fillMaxWidth(f).height(4.dp).clip(Shapes.Capsule).background(color))
        Box(
            Modifier
                .offset(x = (maxWidth - 26.dp) * f)
                .size(26.dp)
                .drawBehind { drawCircle(Color.Black.copy(alpha = 0.3f), radius = size.minDimension / 2f + 1f, center = center + Offset(0f, 2f)) }
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

/** A labelled slider row: title and value on one line, the track below. */
@Composable
fun LabeledSlider(label: String, value: Int, min: Int, max: Int, step: Int, valueText: String = "$value", color: Color = Palette.Accent, onChange: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), color = Palette.Label, modifier = Modifier.weight(1f))
            Text(valueText, style = numberStyle(16.sp, FontWeight.SemiBold), color = color)
        }
        val steps = ((max - min) / step).coerceAtLeast(1)
        GlassSlider(
            fraction = (value - min) / (max - min).toFloat(),
            onChange = { f -> onChange(min + (f * steps).roundToInt() * step) },
            color = color,
            steps = steps,
        )
    }
}

/** Segmented control: a glass track with a lighter pill that slides to the choice. */
@Composable
fun <T> Segmented(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val index = options.indexOf(selected).coerceAtLeast(0)
    BoxWithConstraints(modifier.fillMaxWidth().height(36.dp).clip(Shapes.Capsule).background(Palette.Fill).padding(2.dp)) {
        val segW = maxWidth / options.size
        val x by animateDpAsState(segW * index, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow), label = "seg")
        Box(
            Modifier
                .offset(x = x)
                .width(segW)
                .fillMaxHeight()
                .clip(Shapes.Capsule)
                .background(Color.White.copy(alpha = 0.2f))
                .border(Hairline, Color.White.copy(alpha = 0.18f), Shapes.Capsule),
        )
        Row(Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEachIndexed { i, opt ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            if (opt != selected) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(opt)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label(opt), style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp), color = if (i == index) Palette.Label else Palette.Label2)
                }
            }
        }
    }
}

/**
 * Glass text field with a placeholder. [maxLength] trims input as it is typed;
 * [lines] above 1 makes it a multi-line field of at least that height.
 */
@Composable
fun GlassField(
    placeholder: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    glyph: Glyph? = null,
    keyboard: KeyboardType = KeyboardType.Text,
    maxLength: Int? = null,
    lines: Int = 1,
) {
    Glass(modifier.fillMaxWidth(), shape = Shapes.Inner, material = Material.Thin) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = if (lines > 1) Alignment.Top else Alignment.CenterVertically) {
            if (glyph != null) {
                GlyphIcon(glyph, Palette.Label3, size = 17.dp)
                Spacer(Modifier.width(9.dp))
            }
            BasicTextField(
                value = value,
                onValueChange = { onChange(if (maxLength != null) it.take(maxLength) else it) },
                singleLine = lines == 1,
                minLines = lines,
                maxLines = if (lines == 1) 1 else lines + 4,
                keyboardOptions = KeyboardOptions(
                    keyboardType = keyboard,
                    capitalization = if (keyboard == KeyboardType.Text) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
                ),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Palette.Label),
                cursorBrush = SolidColor(Palette.Accent),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    Box {
                        if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = Palette.Label3)
                        inner()
                    }
                },
            )
        }
    }
}

/** Round selection mark used in pickers. */
@Composable
fun CheckCircle(checked: Boolean, color: Color = Palette.Accent, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (checked) color else Color.Transparent)
            .border(1.5.dp, if (checked) color else Palette.Label3, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) GlyphIcon(Glyph.Check, Color.White, size = 14.dp)
    }
}

// ------------------------------------------------------------------ numbers

@Composable
fun Metric(value: String, label: String, modifier: Modifier = Modifier, color: Color = Palette.Label, align: Alignment.Horizontal = Alignment.Start, size: Int = 24) {
    Column(modifier, horizontalAlignment = align) {
        Text(value, style = numberStyle(size.sp), color = color, maxLines = 1)
        Text(label, style = MaterialTheme.typography.bodySmall, color = Palette.Label2, maxLines = 1)
    }
}

@Composable
fun Gap(h: Dp) = Spacer(Modifier.height(h))

@Composable
fun RowGap(w: Dp) = Spacer(Modifier.width(w))

fun formatMinutes(minutes: Int): String = when {
    minutes < 60 -> "${minutes}m"
    minutes % 60 == 0 -> "${minutes / 60}h"
    else -> "${minutes / 60}h ${minutes % 60}m"
}

fun formatClock(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0)
    val m = s / 60
    val sec = s % 60
    return if (m >= 60) {
        "${m / 60}:${(m % 60).toString().padStart(2, '0')}:${sec.toString().padStart(2, '0')}"
    } else {
        "${m.toString().padStart(2, '0')}:${sec.toString().padStart(2, '0')}"
    }
}
