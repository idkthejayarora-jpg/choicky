package com.choicky.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.choicky.app.ui.components.BottomAction
import com.choicky.app.ui.components.Button
import com.choicky.app.ui.components.ButtonStyle
import com.choicky.app.ui.components.Daylit
import com.choicky.app.ui.components.Emphasized
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.Glide
import com.choicky.app.ui.components.LocalInsets
import com.choicky.app.ui.components.Page
import com.choicky.app.ui.components.backdrop
import com.choicky.app.ui.components.daylight
import com.choicky.app.ui.components.seg
import com.choicky.app.ui.theme.Day
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// The story, in milliseconds.
private const val LIFT = 420f

private const val OTHER = 760f

private const val CROSS = 1300f

private const val HOME = 1800f

private const val DONE = 2300f

/**
 * What Chores is, the first time: your hour with a quarter of it spare, and someone else's quarter
 * crossing over to fill it, playing once above how it works. The words and the buttons are there
 * from the start; the picture is only a picture.
 */
@Composable
fun ChoresIntro(onSee: () -> Unit, onPost: () -> Unit) {
    val insets = LocalInsets.current
    val haptics = LocalHapticFeedback.current
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        t.animateTo(HOME, tween(HOME.toInt(), delayMillis = 200, easing = LinearEasing))
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        t.animateTo(DONE, tween((DONE - HOME).toInt(), easing = LinearEasing))
    }
    Daylit {
        Column(Modifier.fillMaxSize().backdrop().daylight().padding(top = insets.top, bottom = insets.bottom)) {
            Page(Modifier.weight(1f), padding = 24.dp) {
                Canvas(Modifier.fillMaxWidth().height(250.dp).clearAndSetSemantics { }) { story(t.value) }
                Text("Company for the small stuff", style = Ty.largeTitle, color = Palette.Label, modifier = Modifier.semantics { heading() })
                Gap(20.dp)
                Step("Post what you're doing anyway", "A café wait, a market run, a queue. Fifteen minutes to an hour.")
                Step("See who's asking", "Look at who they are, then say yes or no.")
                Step("Only a yes shows the place", "Always somewhere public, always in the daytime. Nobody pays anybody.")
            }
            BottomAction {
                Button("See what's up", Modifier.fillMaxWidth(), style = ButtonStyle.Daylight, onClick = onSee)
                Gap(10.dp)
                Button("Post one", Modifier.fillMaxWidth(), style = ButtonStyle.Gray, onClick = onPost)
            }
        }
    }
}

@Composable
private fun Step(title: String, body: String) {
    Text(title, style = Ty.headline, color = Palette.Label)
    Text(body, style = Ty.callout, color = Palette.Label2)
    Gap(16.dp)
}

/** The two hours and the quarter that crosses between them, at [now]. */
private fun DrawScope.story(now: Float) {
    val r = size.height * 0.3f
    val w = r * 0.12f
    val area = Size(r * 2, r * 2)
    fun arc(color: Color, at: Offset, from: Float, sweep: Float, width: Float, alpha: Float) {
        if (sweep > 0f && alpha > 0f) drawArc(color, from, sweep, false, Offset(at.x - r, at.y - r), area, alpha.coerceIn(0f, 1f), Stroke(width, cap = StrokeCap.Round))
    }
    fun ticks(at: Offset, color: Color, alpha: Float) = repeat(12) { i ->
        val a = i * PI.toFloat() / 6f
        val dir = Offset(sin(a), -cos(a))
        drawLine(color, at + dir * (r * 1.17f), at + dir * (r * (if (i % 3 == 0) 1.28f else 1.23f)), r * 0.024f, StrokeCap.Round, alpha = alpha)
    }
    // Your hour, drawn round from the top; then its first quarter lifts away. When someone
    // else's comes, yours makes room beside it, and settles back once they've met.
    val near = seg(now, OTHER, OTHER + 420f, Emphasized)
    val leave = seg(now, HOME, DONE)
    val c = Offset(center.x - r * 0.85f * near * (1f - leave), center.y)
    val draw = seg(now, 0f, LIFT)
    val lift = seg(now, LIFT, LIFT + 260f)
    ticks(c, Palette.Label3, draw)
    arc(Palette.Accent, c, 5f, 260f * ((draw - 0.25f) / 0.75f).coerceIn(0f, 1f), w, 1f)
    arc(Palette.Accent, Offset(c.x + r * 0.2f * lift, c.y - r * 0.2f * lift), -85f, 80f * (draw / 0.25f).coerceIn(0f, 1f), w, 1f - lift)
    // Someone else's, in beside it, cool where yours is warm; then their quarter crosses over.
    val o = Offset(center.x + r * (2.6f - 1.3f * near + 0.9f * leave), center.y + r * 0.4f)
    ticks(o, Day.Sky, 0.5f * near * (1f - leave))
    arc(Day.Sky, o, 5f, 260f, w * 0.8f, 0.5f * near * (1f - leave))
    val cross = seg(now, CROSS, HOME, Glide)
    val q = Offset(o.x + (c.x - o.x) * cross, o.y + (c.y - o.y) * cross - sin(cross * PI.toFloat()) * r * 0.45f)
    arc(Day.Sky, q, -85f, 80f, w * 1.5f, near)
}
