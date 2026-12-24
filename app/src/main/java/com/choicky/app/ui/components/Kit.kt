package com.choicky.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.net.Notice
import com.choicky.app.ui.theme.Day
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import kotlinx.coroutines.delay

/*
 * The whole component kit. Flat surfaces in three shades, one typeface, one light. Things that
 * are part of the page sit on the page; only what you pick up or type in gets a surface.
 * Nothing moves by itself, and nothing blurs, glows or fades from one colour to another.
 */

// ------------------------------------------------------------------ the page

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

/** True inside a sheet, whose surface is a step lighter than the page, so what's on it steps up too. */
val LocalRaised = staticCompositionLocalOf { false }

/** Cards, rows and fields. */
val groupFill: Color
    @Composable get() = if (LocalRaised.current) Palette.Surface2 else Palette.Surface

/** Controls on them. */
val controlFill: Color
    @Composable get() = if (LocalRaised.current) Palette.Surface3 else Palette.Surface2

/** The room every screen sits in. */
fun Modifier.backdrop(): Modifier = background(Palette.Bg)

object Shapes {
    val Card = RoundedCornerShape(16.dp)
    val Group = RoundedCornerShape(14.dp)
    val Field = RoundedCornerShape(12.dp)
    val Button = RoundedCornerShape(14.dp)
    val Thumb = RoundedCornerShape(10.dp)
    /** Only for what slides: a switch, a track. */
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

/** Gives a little while pressed. */
@Composable
fun Modifier.pressable(enabled: Boolean = true, haptic: Boolean = false, role: Role? = Role.Button, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press = animateFloatAsState(if (pressed) 1f else 0f, tween(if (pressed) 60 else 160), label = "press")
    val haptics = LocalHapticFeedback.current
    return this
        .graphicsLayer {
            val s = 1f - 0.025f * press.value
            scaleX = s
            scaleY = s
            alpha = 1f - 0.18f * press.value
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

/** A button. Filled is the one thing to do; Gray is another; [loading] swaps the label for a spinner. */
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
        style == ButtonStyle.Filled || style == ButtonStyle.Daylight -> Palette.OnAccent
        style == ButtonStyle.Plain -> LocalLight.current
        style == ButtonStyle.Destructive -> Palette.Red
        else -> Palette.Label
    }
    val fill = when {
        style == ButtonStyle.Plain -> Color.Transparent
        off || style == ButtonStyle.Gray || style == ButtonStyle.Destructive -> controlFill
        style == ButtonStyle.Daylight -> Day.Sky
        else -> Palette.Accent
    }
    Box(
        modifier
            .heightIn(min = 52.dp)
            .clip(Shapes.Button)
            .background(fill)
            .pressable(enabled = enabled && !loading, haptic = true, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) Spinner(color = fg, size = 22.dp) else Text(text, style = Ty.headline, color = fg, textAlign = TextAlign.Center)
    }
}

/** A round icon button. With no [background] it's just the icon. */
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
        modifier.minimumInteractiveComponentSize().size(size).clip(CircleShape).background(background).pressable(enabled = enabled, haptic = true, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(glyph, if (enabled) tint else Palette.Label4, size = iconSize, description = description)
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

/** Waiting. */
@Composable
fun Spinner(modifier: Modifier = Modifier, color: Color = Palette.Accent, size: Dp = 26.dp) {
    val turn = rememberInfiniteTransition(label = "spinner").animateFloat(0f, 360f, infiniteRepeatable(tween(850, easing = LinearEasing)), label = "turn")
    Canvas(modifier.size(size).graphicsLayer { rotationZ = turn.value }) {
        val w = this.size.minDimension * 0.1f
        drawArc(color, 0f, 270f, false, Offset(w / 2, w / 2), Size(this.size.width - w, this.size.height - w), style = Stroke(w, cap = StrokeCap.Round))
    }
}


// ------------------------------------------------------------------ fields

/** A text field. Its edge lights up while you type. */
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
        modifier.fillMaxWidth().heightIn(min = 52.dp).clip(Shapes.Field).background(groupFill)
            .border(1.5.dp, if (focused) LocalLight.current else Color.Transparent, Shapes.Field)
            .padding(start = 16.dp, end = 12.dp),
        verticalAlignment = if (lines > 1) Alignment.Top else Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f).padding(vertical = 14.dp)) {
            if (value.isEmpty()) Text(placeholder, style = style, color = Palette.Label3, maxLines = lines, overflow = TextOverflow.Ellipsis)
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
                color = Palette.Label2,
                modifier = Modifier.align(Alignment.CenterVertically).tap { reveal = !reveal }.padding(6.dp),
            )
            trailing != null -> Box(Modifier.align(Alignment.CenterVertically)) { trailing() }
        }
    }
}

// ------------------------------------------------------------ grouped list

/**
 * Names a list. Only for a screen with several that would otherwise be confused: a list that
 * explains itself has no name, and a form's rows carry their own.
 */
@Composable
fun Header(text: String, modifier: Modifier = Modifier) {
    Text(text, style = Ty.headline, color = Palette.Label, modifier = modifier.padding(start = 4.dp, end = 16.dp, top = 28.dp, bottom = 10.dp).semantics { heading() })
}

@Composable
fun Footer(text: String, modifier: Modifier = Modifier) {
    Text(text, style = Ty.footnote, color = Palette.Label3, modifier = modifier.padding(start = 4.dp, end = 16.dp, top = 9.dp))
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
    // With large text the two don't fit side by side, and it's the name that would break.
    val stacked = value != null && value.length > 4 && LocalDensity.current.fontScale > 1.25f
    Column(
        modifier
            .fillMaxWidth()
            .background(if (pressed) controlFill else Color.Transparent)
            .then(if (onClick != null) Modifier.clickable(interactionSource = source, indication = null, onClick = onClick) else Modifier),
    ) {
        Row(Modifier.heightIn(min = 52.dp).padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (leading != null) {
                leading()
                HGap(12.dp)
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = Ty.body, color = titleColor)
                if (stacked) Text(value.orEmpty(), style = Ty.body, color = Palette.Label2)
                if (subtitle != null) Text(subtitle, style = Ty.footnote, color = Palette.Label2)
            }
            if (value != null && !stacked) {
                HGap(12.dp)
                Text(value, style = Ty.body, color = Palette.Label2, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 190.dp))
            }
            if (trailing != null) {
                HGap(8.dp)
                trailing()
            }
            if (chevron) {
                HGap(8.dp)
                GlyphIcon(Glyph.Chevron, Palette.Label3, size = 12.dp)
            }
        }
        if (divider) Box(Modifier.padding(start = if (leading != null) 60.dp else 16.dp).fillMaxWidth().height(HAIRLINE.dp).background(Palette.Separator))
    }
}

/** A switch. */
@Composable
fun Switch(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, label: String? = null) {
    val on = animateFloatAsState(if (checked) 1f else 0f, tween(160), label = "knob")
    val haptics = LocalHapticFeedback.current
    Box(
        modifier
            .size(width = 50.dp, height = 30.dp)
            .clip(Shapes.Capsule)
            .background(if (checked) LocalLight.current else Palette.Surface3)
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
        Box(Modifier.graphicsLayer { translationX = 20.dp.toPx() * on.value }.size(24.dp).clip(CircleShape).background(if (checked) Palette.OnAccent else Palette.Label))
    }
}

/** A circle that fills with a tick, for rows you can choose several of. */
@Composable
fun Check(checked: Boolean, modifier: Modifier = Modifier) {
    val light = LocalLight.current
    Box(
        modifier.semantics { stateDescription = if (checked) "Ticked" else "Not ticked" }.size(24.dp).pop(checked, by = 0.22f).clip(CircleShape)
            .then(if (checked) Modifier.background(light) else Modifier.border(1.5.dp, Palette.Label3, CircleShape)),
        contentAlignment = Alignment.Center,
    ) { if (checked) GlyphIcon(Glyph.Check, Palette.OnAccent, size = 13.dp) }
}

// ------------------------------------------------------------------ chips

/** One of many small things to pick among: a hobby, a part of town. Choosing one never moves the others. */
@Composable
fun Chip(text: String, selected: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, /** What it's on: a step up when that's a card. */ fill: Color = groupFill, onClick: (() -> Unit)? = null) {
    Box(
        modifier
            .heightIn(min = 40.dp)
            .pop(selected)
            .clip(Shapes.Thumb)
            .background(if (selected) LocalLight.current else fill)
            .then(if (onClick != null) Modifier.chosen(selected).pressable(enabled = enabled, haptic = true, onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = Ty.subhead.copy(fontWeight = FontWeight.Medium),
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

/** Choosing one of two or three: a track, and the choice slides along it. */
@Composable
fun <T> Segmented(options: List<T>, selected: T, label: (T) -> String, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    val index = animateFloatAsState(options.indexOf(selected).coerceAtLeast(0).toFloat(), tween(180), label = "segment")
    val fill = Palette.Surface3
    Row(
        modifier.fillMaxWidth().height(44.dp).clip(Shapes.Field).background(groupFill).drawBehind {
            val pad = 3.dp.toPx()
            val w = (size.width - pad * 2) / options.size
            drawRoundRect(fill, Offset(pad + w * index.value, pad), Size(w, size.height - pad * 2), CornerRadius(9.dp.toPx()))
        }.padding(3.dp),
    ) {
        options.forEach { o ->
            val on = o == selected
            Box(Modifier.weight(1f).fillMaxHeight().chosen(on).tap(role = Role.RadioButton) { onSelect(o) }, contentAlignment = Alignment.Center) {
                Text(label(o), style = Ty.subhead.copy(fontWeight = FontWeight.SemiBold), color = if (on) Palette.Label else Palette.Label2, maxLines = 1)
            }
        }
    }
}

/** How far along something is. */
@Composable
fun Progress(fraction: Float, modifier: Modifier = Modifier) {
    val f = animateFloatAsState(fraction.coerceIn(0f, 1f), tween(240), label = "progress")
    Box(modifier.fillMaxWidth().height(3.dp).clip(Shapes.Capsule).background(Palette.Surface3).drawBehind { drawRect(Palette.Accent, size = Size(size.width * f.value, size.height)) })
}

// ------------------------------------------------------------------- bars

/** The title that starts a tab, with what you can do there. */
@Composable
fun LargeTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 20.dp, end = 10.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = Ty.largeTitle, color = Palette.Label, modifier = Modifier.weight(1f).semantics { heading() })
        trailing()
    }
}

/** A pushed screen's bar: back, what it is, and what you can do. */
@Composable
fun NavBar(
    title: String = "",
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backLabel: String? = null,
    center: (@Composable () -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Box(modifier.fillMaxWidth().height(54.dp).padding(horizontal = 6.dp)) {
        if (onBack != null) {
            Box(Modifier.align(Alignment.CenterStart).size(48.dp).pressable(onClick = onBack), contentAlignment = Alignment.Center) {
                GlyphIcon(Glyph.Back, Palette.Label, size = 20.dp, description = backLabel?.let { "Back to $it" } ?: "Back")
            }
        }
        Box(Modifier.align(Alignment.Center).widthIn(max = 230.dp)) {
            if (center != null) center() else Text(title, style = Ty.headline, color = Palette.Label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
        }
        Row(Modifier.align(Alignment.CenterEnd).padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically, content = trailing)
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

/** Nothing here yet: what would be, and how to start. */
@Composable
fun Empty(title: String, body: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 28.dp)) {
        Text(title, style = Ty.title2, color = Palette.Label)
        Gap(6.dp)
        Text(body, style = Ty.callout, color = Palette.Label2)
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
        AnimatedVisibility(visible, enter = fadeIn(tween(180)), exit = fadeOut(tween(180))) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).tap(onClick = onDismiss))
        }
        AnimatedVisibility(
            visible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(260, easing = Emphasized)) { it },
            exit = slideOutVertically(tween(180)) { it },
        ) {
            var drag by remember { mutableFloatStateOf(0f) }
            Column(
                modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .padding(top = insets.top + 40.dp)
                    .graphicsLayer { translationY = drag.coerceAtLeast(0f) }
                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                    .background(Palette.Surface)
                    .tap { },
            ) {
                Box(
                    Modifier.fillMaxWidth().height(24.dp).pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = { if (drag > 120f) onDismiss(); drag = 0f },
                            onDragCancel = { drag = 0f },
                        ) { _, dy -> drag += dy }
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(width = 36.dp, height = 4.dp).clip(Shapes.Capsule).background(Palette.Label4))
                }
                Column(Modifier.padding(bottom = insets.ime)) {
                    CompositionLocalProvider(LocalRaised provides true) { content() }
                }
            }
        }
    }
}

/** A question that needs an answer. */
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
    AnimatedVisibility(visible, enter = fadeIn(tween(140)), exit = fadeOut(tween(120))) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.65f)).tap(onClick = onDismiss), contentAlignment = Alignment.Center) {
            CompositionLocalProvider(LocalRaised provides true) {
                Column(Modifier.widthIn(max = 360.dp).padding(horizontal = 28.dp).clip(Shapes.Card).background(Palette.Surface).tap { }.padding(20.dp)) {
                    Text(title, style = Ty.title3, color = Palette.Label)
                    Gap(6.dp)
                    Text(message, style = Ty.subhead, color = Palette.Label2)
                    Gap(20.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(cancel, Modifier.weight(1f), style = ButtonStyle.Gray, onClick = onDismiss)
                        Button(confirm, Modifier.weight(1f), style = if (destructive) ButtonStyle.Destructive else ButtonStyle.Filled) { onDismiss(); onConfirm() }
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
        // Spoken when it appears: it's often the only sign that something failed.
        modifier = Modifier.align(Alignment.TopCenter).padding(top = insets.top + 8.dp, start = 16.dp, end = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
        enter = slideInVertically(tween(220, easing = Emphasized)) { -it } + fadeIn(tween(120)),
        exit = slideOutVertically(tween(160)) { -it } + fadeOut(tween(160)),
    ) {
        val n = last ?: return@AnimatedVisibility
        Row(
            Modifier.widthIn(max = 560.dp).clip(Shapes.Group).background(Palette.Surface3).tap(onClick = onDismiss).padding(horizontal = 16.dp, vertical = 12.dp),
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

/** Something to know before you go on: a line with a bar of colour down its side. */
@Composable
fun Note(text: String, modifier: Modifier = Modifier, color: Color = Palette.Orange) {
    Text(
        text, style = Ty.subhead, color = Palette.Label,
        modifier = modifier.fillMaxWidth().drawBehind { drawRect(color, size = Size(3.dp.toPx(), size.height)) }.padding(start = 14.dp, top = 2.dp, bottom = 2.dp),
    )
}

/**
 * Choosing from a list, in place: the row says what's chosen, and opens to the rest. With
 * [several] it stays open and each one ticks on and off; otherwise choosing closes it.
 */
@Composable
fun <T> Pick(
    title: String,
    value: String,
    options: List<T>,
    isOn: (T) -> Boolean,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    several: Boolean = false,
    divider: Boolean = true,
    startOpen: Boolean = false,
    detail: (T) -> String? = { null },
    onPick: (T) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(startOpen) }
    val turn = animateFloatAsState(if (open) 1f else 0f, tween(180), label = "open")
    Column(modifier.fillMaxWidth()) {
        Cell(
            title, value = value, divider = divider && !open,
            modifier = Modifier.semantics { stateDescription = if (open) "Open" else "Closed" }, onClick = { open = !open },
        ) {
            GlyphIcon(Glyph.Chevron, Palette.Label3, size = 12.dp, modifier = Modifier.graphicsLayer { rotationZ = 90f + 180f * turn.value })
        }
        AnimatedVisibility(open, enter = expandVertically(tween(180)) + fadeIn(tween(180)), exit = shrinkVertically(tween(160)) + fadeOut(tween(100))) {
            Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                options.forEach { o ->
                    val on = isOn(o)
                    Row(
                        Modifier.fillMaxWidth().chosen(on).tap(role = if (several) Role.Checkbox else Role.RadioButton) {
                            onPick(o)
                            if (!several) open = false
                        }.heightIn(min = 46.dp).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.width(28.dp)) { if (on) GlyphIcon(Glyph.Check, LocalLight.current, size = 14.dp) }
                        Column(Modifier.weight(1f)) {
                            Text(label(o), style = Ty.body, color = if (on) Palette.Label else Palette.Label2)
                            detail(o)?.let { Text(it, style = Ty.footnote, color = Palette.Label3) }
                        }
                    }
                }
            }
        }
    }
}

/** A number in a row of a form, with minus and plus. */
@Composable
fun CountCell(text: String, value: Int, min: Int, max: Int, step: Int, what: String, modifier: Modifier = Modifier, divider: Boolean = true, onChange: (Int) -> Unit) {
    Column(modifier) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, style = Ty.body, color = Palette.Label, modifier = Modifier.weight(1f))
            Stepper(value, min, max, step, what, onChange)
        }
        if (divider) Divider(inset = 16.dp)
    }
}

/** Words in a line, one of them current: which part of a list you're looking at. */
@Composable
fun <T> TextTabs(options: List<T>, selected: T, label: (T) -> String, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    val light = LocalLight.current
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
        options.forEach { o ->
            val on = o == selected
            Text(
                label(o),
                style = Ty.callout.copy(fontWeight = FontWeight.SemiBold),
                color = if (on) Palette.Label else Palette.Label3,
                maxLines = 1,
                modifier = Modifier.chosen(on).tap(role = Role.Tab) { onSelect(o) }.padding(horizontal = 12.dp)
                    .drawBehind { if (on) drawRect(light, Offset(0f, size.height - 2.dp.toPx()), Size(size.width, 2.dp.toPx())) }.padding(vertical = 13.dp),
            )
        }
    }
}

/** The one thing to do on a screen, always in reach under what scrolls. */
@Composable
fun BottomAction(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), content = content)
    }
}

/** Minus and plus. [what] names it to a screen reader. */
@Composable
fun Stepper(value: Int, min: Int, max: Int, step: Int, what: String, onChange: (Int) -> Unit) {
    @Composable
    fun Half(sign: String, label: String, on: Boolean, to: Int) = Text(
        sign,
        style = Ty.title2,
        color = if (on) Palette.Label else Palette.Label4,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics { contentDescription = label }.tap(enabled = on, role = Role.Button) { onChange(to) }.width(48.dp).padding(vertical = 10.dp),
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Half("−", if (what == "size") "Fewer" else "Less", value - step >= min, value - step)
        Half("+", "More", value + step <= max, value + step)
    }
}
