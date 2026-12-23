package com.choicky.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.choicky.app.ui.components.Amber
import com.choicky.app.ui.components.Button
import com.choicky.app.ui.components.ButtonStyle
import com.choicky.app.ui.components.Emphasized
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.Glide
import com.choicky.app.ui.components.Gold
import com.choicky.app.ui.components.HGap
import com.choicky.app.ui.components.Hot
import com.choicky.app.ui.components.LocalInsets
import com.choicky.app.ui.components.Slip
import com.choicky.app.ui.components.backdrop
import com.choicky.app.ui.components.daylight
import com.choicky.app.ui.components.seg
import com.choicky.app.ui.components.tap
import com.choicky.app.ui.theme.Day
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// The story, in milliseconds.
private const val LIFT = 1000f
private const val OTHER = 2100f
private const val CROSS = 3300f
private const val HOME = 4000f
private const val SETTLE = 4700f
private const val DONE = 5700f

/**
 * What Chores is, the first time, in under six seconds: your hour; a quarter of it going spare;
 * someone else's hour, with a quarter spare too; theirs crosses over and clicks into your gap.
 * Then the dial steps up and a slip feeds out with how it works. A tap skips to the slip. With
 * animations off in the phone's settings, it's the slip from the start.
 */
@Composable
fun ChoresIntro(onSee: () -> Unit, onPost: () -> Unit) {
    val insets = LocalInsets.current
    val haptics = LocalHapticFeedback.current
    val t = remember { Animatable(0f) }
    var skip by remember { mutableStateOf(false) }
    LaunchedEffect(skip) {
        if (skip && t.value < SETTLE) t.snapTo(SETTLE)
        if (t.value < HOME) {
            t.animateTo(HOME, tween((HOME - t.value).toInt(), easing = LinearEasing))
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        if (t.value < DONE) t.animateTo(DONE, tween((DONE - t.value).toInt(), easing = LinearEasing))
    }
    val now = t.value
    val up = seg(now, SETTLE, DONE - 200f, Glide)
    val told = now >= SETTLE

    Box(
        Modifier.fillMaxSize().backdrop().daylight(0.35f + 0.65f * seg(now, OTHER, HOME))
            .then(if (told) Modifier else Modifier.semantics { contentDescription = "Skip the introduction" }.tap { skip = true }),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Gap(insets.top + lerp(150.dp, 20.dp, up))
            Story(now, Modifier.size(lerp(300.dp, 132.dp, up)))
            Gap(lerp(26.dp, 4.dp, up))
            if (!told) {
                Box(Modifier.fillMaxWidth().height(84.dp), contentAlignment = Alignment.TopCenter) {
                    Line("You've got fifteen minutes to kill.", seg(now, LIFT, LIFT + 350f, Emphasized) * (1f - seg(now, OTHER - 150f, OTHER + 50f)))
                    Line("So has someone down the road.", seg(now, OTHER + 100f, OTHER + 450f, Emphasized) * (1f - seg(now, HOME - 250f, HOME - 50f)))
                    Line("Same fifteen minutes.", seg(now, HOME, HOME + 300f, Emphasized))
                }
            } else {
                val rise = seg(now, SETTLE, SETTLE + 500f, Emphasized)
                Column(Modifier.fillMaxWidth().graphicsLayer { alpha = rise; translationY = (1f - rise) * 18.dp.toPx() }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Chores", style = Ty.largeTitle.copy(fontSize = 50.sp, lineHeight = 54.sp), color = Palette.Label, modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite })
                    Text("Company for the small stuff", style = Ty.body, color = Day.Sky, textAlign = TextAlign.Center)
                }
                Gap(24.dp)
                val out = seg(now, SETTLE + 250f, DONE - 50f, Emphasized)
                Slip(Modifier.graphicsLayer { alpha = (out * 1.6f).coerceAtMost(1f); translationY = (out - 1f) * 90.dp.toPx(); rotationZ = (1f - out) * -2.5f }) {
                    Step("1", "Post what you're doing anyway", "A café wait, a market run, a queue. Fifteen minutes to an hour.")
                    Gap(16.dp)
                    Step("2", "See who's asking", "People ask to come along. You look at who they are, then say yes or no.")
                    Gap(16.dp)
                    Step("3", "Only a yes shows the place", "Always somewhere public, always in the daytime. Nobody pays anybody.")
                }
                Gap(24.dp)
                val last = seg(now, SETTLE + 550f, DONE, Emphasized)
                Column(Modifier.fillMaxWidth().graphicsLayer { alpha = last; translationY = (1f - last) * 14.dp.toPx() }) {
                    Button("See what's up", Modifier.fillMaxWidth(), style = ButtonStyle.Daylight, onClick = onSee)
                    Gap(10.dp)
                    Button("Post one", Modifier.fillMaxWidth(), style = ButtonStyle.Gray, onClick = onPost)
                }
                Gap(insets.bottom + 16.dp)
            }
        }
    }
}

@Composable
private fun Line(text: String, show: Float) {
    if (show <= 0f) return
    Text(
        text,
        style = Ty.title2,
        color = Palette.Label,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = show; translationY = (1f - show) * 10.dp.toPx() }.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun Step(n: String, title: String, body: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(n, style = Ty.title1, color = Day.Stamp, modifier = Modifier.width(26.dp))
        HGap(8.dp)
        Column(Modifier.weight(1f).padding(top = 4.dp)) {
            Text(title, style = Ty.headline.copy(fontWeight = FontWeight.SemiBold), color = Day.Ink)
            Text(body, style = Ty.subhead, color = Day.Ink2)
        }
    }
}

/** The two hours and the quarter that crosses between them, at [now]. Drawn in a square. */
@Composable
private fun Story(now: Float, modifier: Modifier) {
    Canvas(modifier) {
        val s = size.minDimension
        val r = s * 0.3f
        val w = r * 0.105f
        val c = center
        val area = Size(r * 2, r * 2)
        fun arc(brush: Brush, at: Offset, from: Float, sweep: Float, width: Float, alpha: Float) {
            if (sweep > 0f && alpha > 0f) drawArc(brush, from, sweep, false, Offset(at.x - r, at.y - r), area, alpha.coerceIn(0f, 1f), Stroke(width, cap = StrokeCap.Round))
        }
        fun ticks(at: Offset, color: Color, alpha: Float) = repeat(12) { i ->
            val a = i * PI.toFloat() / 6f
            val dir = Offset(sin(a), -cos(a))
            drawLine(color.copy(alpha = color.alpha * alpha), at + dir * (r * 1.16f), at + dir * (r * (if (i % 3 == 0) 1.27f else 1.22f)), r * 0.022f, StrokeCap.Round)
        }
        val lit = Brush.linearGradient(listOf(Amber, Gold, Hot), start = Offset(c.x - r, c.y + r), end = Offset(c.x + r, c.y - r))

        // Your hour, drawn round from the top; then its first quarter lifts away.
        val draw = seg(now, 0f, 850f)
        val lift = seg(now, LIFT, LIFT + 500f)
        ticks(c, Palette.Label3, seg(now, 200f, 900f))
        arc(lit, c, 5f, (260f * ((draw - 0.25f) / 0.75f).coerceIn(0f, 1f)), w, 1f)
        val spare = (draw / 0.25f).coerceIn(0f, 1f)
        arc(lit, Offset(c.x + r * 0.22f * lift, c.y - r * 0.22f * lift), -85f, 80f * spare, w, 1f - lift)
        // Where it was: a dotted place, waiting.
        val open = lift * (1f - seg(now, HOME - 200f, HOME))
        repeat(9) { i ->
            val a = (-85f + 80f * i / 8f) * PI.toFloat() / 180f
            drawCircle(Palette.Label, r * 0.022f, Offset(c.x + r * cos(a), c.y + r * sin(a)), alpha = 0.5f * open)
        }

        // Someone else's, sliding in beside it, cool where yours is warm.
        val near = seg(now, OTHER, OTHER + 800f, Emphasized)
        val leave = seg(now, HOME - 100f, SETTLE)
        val o = Offset(c.x + r * (3.4f - 1.75f * near + 0.7f * leave), c.y + r * 0.62f)
        val there = near * (1f - leave)
        val sky = Brush.linearGradient(listOf(Day.SkyDeep, Day.Sky), start = Offset(o.x - r, o.y + r), end = Offset(o.x + r, o.y - r))
        ticks(o, Day.Sky, 0.5f * there)
        arc(sky, o, 5f, 260f, w * 0.8f, 0.55f * there)

        // Their quarter lights up, crosses over, and clicks home.
        val cross = seg(now, CROSS, HOME, Glide)
        val bow = sin(cross * PI.toFloat()) * r * 0.5f
        val q = Offset(o.x + (c.x - o.x) * cross, o.y + (c.y - o.y) * cross - bow)
        arc(Brush.linearGradient(listOf(Day.Sky, Color.White), start = Offset(q.x, q.y - r), end = Offset(q.x + r, q.y)), q, -85f, 80f, w * (1f + 0.7f * seg(now, OTHER + 700f, CROSS)), near)

        // The click: one ring of light going out.
        val ping = seg(now, HOME, HOME + 750f)
        if (ping > 0f && ping < 1f) drawCircle(Day.Sky, r * (1.05f + 0.75f * ping), c, alpha = 0.55f * (1f - ping), style = Stroke(w * 0.5f * (1f - ping) + 1f))

        // The two of you: one point of light in each hour, then both in the one, overlapping as the
        // logo's rings do (apart, they'd be a pair of eyes).
        val dot = r * 0.13f
        val you = seg(now, 500f, 900f)
        val both = seg(now, CROSS + 200f, HOME + 200f, Glide)
        drawCircle(Gold, dot * you, Offset(c.x - r * 0.085f * both, c.y))
        val them = Offset(o.x + (c.x + r * 0.085f - o.x) * both, o.y + (c.y - o.y) * both)
        drawCircle(Day.Sky, dot, them, alpha = near * (1f - 0.18f * both))
    }
}
