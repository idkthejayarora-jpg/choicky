package com.choicky.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.ui.theme.Day
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

/*
 * What Chores is made of. The rest of Choicky is glass by lamplight; a chore is a paper token,
 * the kind a bank or a repair counter hands you, in daylight. It carries a dial: the hour, with
 * your minutes drawn on it where they really fall. And a yes is a stamp.
 */

/** The room by day, [strength] of the way there. Read while drawing, so fading it in rebuilds nothing. */
fun Modifier.daylight(strength: () -> Float = { 1f }): Modifier = drawBehind { drawRect(Day.Room, alpha = strength()) }

/** Everything in it is lit by the sky, not the lamp: chips, switches, the edge of a field. */
@Composable
fun Daylit(content: @Composable () -> Unit) = CompositionLocalProvider(LocalLight provides Day.Sky, content = content)

// ------------------------------------------------------------------ the slip

/** A token slip: small corners, and a bite out of each side where the stub tears off, [stub] up from the bottom. */
class SlipShape(private val stub: Dp, private val bite: Dp = 7.dp, private val corner: Dp = 10.dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val sheet = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(corner.toPx()))) }
        val y = size.height - stub.toPx()
        val r = bite.toPx()
        if (stub <= 0.dp || y < r) return Outline.Generic(sheet)
        val bites = Path().apply {
            addOval(Rect(Offset(0f, y), r))
            addOval(Rect(Offset(size.width, y), r))
        }
        Outline.Generic(Path().apply { op(sheet, bites, PathOperation.Difference) })
    }
}

/** The height of a slip's stub. Fixed, so the bites meet the perforation. */
val STUB = 54.dp

/** Paper, with [body] above the perforation and [stub] on the tear-off below it. */
@Composable
fun Slip(modifier: Modifier = Modifier, stub: (@Composable () -> Unit)? = null, body: @Composable ColumnScope.() -> Unit) {
    val shape = remember(stub == null) { SlipShape(if (stub == null) 0.dp else STUB) }
    Column(modifier.fillMaxWidth().clip(shape).background(Day.Paper)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), content = body)
        if (stub != null) {
            Box(
                Modifier.fillMaxWidth().height(STUB).drawBehind {
                    drawLine(Day.Print, Offset(13.dp.toPx(), 0f), Offset(size.width - 13.dp.toPx(), 0f), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
                }.padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart,
            ) { stub() }
        }
    }
}


// ------------------------------------------------------------------ the dial

/**
 * An hour, with [minutes] of it drawn where they really fall: a half-past-five start begins at
 * the bottom, and a quarter of an hour is a quarter turn. So a slip can be read from across a
 * list, and the shape means something. [gone] of it (0 to 1) has passed, and has faded.
 */
@Composable
fun Dial(
    startMinute: Int,
    minutes: Int,
    modifier: Modifier = Modifier,
    size: Dp = 60.dp,
    ink: Color = Day.Stamp,
    print: Color = Day.Print,
    text: Color = Day.Ink,
    gone: Float = 0f,
) {
    val past = gone.coerceIn(0f, 1f)
    Box(modifier.size(size).clearAndSetSemantics { }.drawBehind { drawDial(startMinute * 6f, minutes * 6f, past, ink, print) }, contentAlignment = Alignment.Center) {
        Text("$minutes", style = Ty.headline.copy(fontSize = (size.value * 0.3f).sp, lineHeight = (size.value * 0.34f).sp, fontFeatureSettings = "tnum"), color = text)
    }
}

/** [from] and [sweep] in degrees, from the top. */
private fun DrawScope.drawDial(from: Float, sweep: Float, past: Float, ink: Color, print: Color) {
    val s = size.minDimension
    val r = s * 0.41f
    val wide = s * 0.092f
    for (i in 0 until 12) {
        val a = i * PI.toFloat() / 6f
        val dir = Offset(sin(a), -cos(a))
        val long = i % 3 == 0
        drawLine(print, center + dir * (r - s * (if (long) 0.085f else 0.06f)), center + dir * (r - s * 0.03f), s * 0.016f, StrokeCap.Round)
    }
    drawCircle(print, r, center, style = Stroke(s * 0.018f))
    val box = Offset(center.x - r, center.y - r)
    val area = Size(r * 2, r * 2)
    if (past > 0f) drawArc(ink.copy(alpha = 0.25f), from - 90f, sweep * past, false, box, area, style = Stroke(wide, cap = StrokeCap.Butt))
    if (sweep * (1f - past) > 0.5f) {
        // Rounded ends reach past the minutes, so the arc is drawn that much shorter; a whole hour closes.
        val whole = sweep > 356f && past == 0f
        val cap = if (whole) 0f else (wide / 2f) / r * 180f / PI.toFloat()
        drawArc(ink, from - 90f + sweep * past + cap, (sweep * (1f - past) - 2 * cap).coerceAtLeast(0.1f), false, box, area, style = Stroke(wide, cap = if (whole) StrokeCap.Butt else StrokeCap.Round))
    }
}

/** Chores' mark: the hour with a quarter lifted out of it, and someone else's quarter coming to fill it. [fit] 0 is apart, 1 is home. */
@Composable
fun GapMark(size: Dp, modifier: Modifier = Modifier, fit: Float = 0f) {
    Canvas(modifier.size(size)) { drawGap(center, this.size.minDimension * 0.33f, 1f - fit) }
}

internal fun DrawScope.drawGap(c: Offset, r: Float, apart: Float) {
    val w = r * 0.13f
    val d = r * 0.3f * apart
    val area = Size(r * 2, r * 2)
    drawArc(Palette.Accent, 5f, 260f, false, Offset(c.x - r, c.y - r), area, style = Stroke(w, cap = StrokeCap.Round))
    drawArc(Day.Sky, -85f, 80f, false, Offset(c.x - r + d, c.y - r - d), area, style = Stroke(w * 1.5f, cap = StrokeCap.Round))
}

// ------------------------------------------------------------------ the stamp

/**
 * A yes, stamped: it comes down on the paper with a knock you can feel. [slam] false and it was
 * already there.
 */
@Composable
fun Stamped(text: String, modifier: Modifier = Modifier, slam: Boolean = true, color: Color = Day.Stamp, turn: Float = -6f) {
    val haptics = LocalHapticFeedback.current
    val p = remember { Animatable(if (slam) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (p.value >= 1f) return@LaunchedEffect
        delay(220)
        p.animateTo(1f, tween(150, easing = Glide))
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    Text(
        text,
        style = Ty.footnote.copy(fontWeight = FontWeight.Bold),
        color = color,
        maxLines = 1,
        modifier = modifier.graphicsLayer {
            val k = p.value
            alpha = (k * 1.4f).coerceIn(0f, 1f)
            val s = 1f + (1f - k) * 0.9f
            scaleX = s
            scaleY = s
            rotationZ = turn
        }.border(2.dp, color, RoundedCornerShape(5.dp)).padding(horizontal = 9.dp, vertical = 4.dp),
    )
}

/** A count in blue, for what's waiting on an answer. */
@Composable
fun Tally(text: String, modifier: Modifier = Modifier) {
    Text(text, style = Ty.footnote.copy(fontWeight = FontWeight.SemiBold), color = Color.White, maxLines = 1, modifier = modifier.clip(RoundedCornerShape(7.dp)).background(Day.Stamp).padding(horizontal = 9.dp, vertical = 5.dp))
}

/** Fed out like a token from a machine: down from above, a touch crooked, then straight. [play] false and it's simply there. */
@Composable
fun Modifier.feed(index: Int = 0, play: Boolean = true): Modifier {
    val p = remember { Animatable(if (play && index < 5) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (p.value >= 1f) return@LaunchedEffect
        delay(55L * index)
        p.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 320f))
    }
    return graphicsLayer {
        val k = p.value
        alpha = (k * 2f).coerceIn(0f, 1f)
        translationY = (k - 1f) * 46.dp.toPx()
        rotationZ = (1f - k) * (if (index % 2 == 0) -2.2f else 1.8f)
    }
}
