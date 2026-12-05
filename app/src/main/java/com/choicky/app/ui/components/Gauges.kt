package com.choicky.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.statColor
import com.choicky.core.Stat
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** One ring: progress toward today's goal (may exceed 1) in a colour. */
data class Ring(val progress: Float, val color: Color)

/**
 * Concentric "close your rings" gauges. Each arc brightens toward its tip
 * and laps itself past 100%, with a soft shadow at the tip so the overlap
 * stays readable.
 */
@Composable
fun ActivityRings(rings: List<Ring>, modifier: Modifier = Modifier, size: Dp = 150.dp, content: @Composable BoxScope.() -> Unit = {}) {
    val animated = rings.mapIndexed { i, r ->
        val v by animateFloatAsState(r.progress.coerceIn(0f, 2f), tween(1100, delayMillis = 90 * i, easing = FastOutSlowInEasing), label = "ring$i")
        r.copy(progress = v)
    }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = this.size.minDimension * 0.105f
            val gap = stroke * 0.16f
            val c = Offset(this.size.width / 2f, this.size.height / 2f)
            animated.forEachIndexed { i, ring ->
                val r = this.size.minDimension / 2f - stroke / 2f - i * (stroke + gap)
                if (r <= stroke / 2f) return@forEachIndexed
                val box = Size(r * 2, r * 2)
                val tl = Offset(c.x - r, c.y - r)
                drawCircle(ring.color.copy(alpha = 0.2f), radius = r, center = c, style = Stroke(stroke))
                val p = ring.progress
                if (p <= 0.002f) return@forEachIndexed
                val sweep = 360f * p
                val dark = lerpColor(ring.color, Color.Black, 0.22f)
                val bright = lerpColor(ring.color, Color.White, 0.18f)
                rotate(-90f, c) {
                    val brush = Brush.sweepGradient(listOf(dark, ring.color, bright), c)
                    if (p < 1f) {
                        drawArc(brush, 0f, sweep, false, tl, box, style = Stroke(stroke, cap = StrokeCap.Round))
                    } else {
                        drawArc(ring.color, 0f, 360f, false, tl, box, style = Stroke(stroke))
                        val tip = (sweep % 360f).toDouble()
                        val tipPos = Offset(c.x + (cos(Math.toRadians(tip)) * r).toFloat(), c.y + (sin(Math.toRadians(tip)) * r).toFloat())
                        drawCircle(Color.Black.copy(alpha = 0.35f), radius = stroke * 0.62f, center = tipPos + Offset(stroke * 0.12f, stroke * 0.18f))
                        drawArc(bright, (tip - 40.0).toFloat(), 40f, false, tl, box, style = Stroke(stroke, cap = StrokeCap.Round))
                    }
                }
            }
        }
        content()
    }
}

/** Slim capsule progress bar. */
@Composable
fun CapsuleBar(progress: Float, modifier: Modifier = Modifier, color: Color = Palette.Accent, height: Dp = 6.dp, track: Color = Palette.Fill) {
    val v by animateFloatAsState(progress.coerceIn(0f, 1f), tween(700, easing = FastOutSlowInEasing), label = "bar")
    Box(modifier.fillMaxWidth().height(height).clip(Shapes.Capsule).background(track)) {
        if (v > 0f) Box(Modifier.fillMaxHeight().fillMaxWidth(v).clip(Shapes.Capsule).background(Brush.horizontalGradient(listOf(lerpColor(color, Color.Black, 0.12f), color))))
    }
}

/**
 * Screen-Time style stacked bar: each app is a coloured segment, measured
 * against a budget. Usage past the budget turns the overflow red.
 */
@Composable
fun UsageBar(segments: List<Pair<Float, Color>>, budget: Float, modifier: Modifier = Modifier, height: Dp = 12.dp) {
    val total = segments.sumOf { it.first.toDouble() }.toFloat()
    val scale = maxOf(budget, total).coerceAtLeast(1f)
    Canvas(modifier.fillMaxWidth().height(height).clip(Shapes.Capsule)) {
        drawRect(Palette.Fill)
        var x = 0f
        for ((v, color) in segments) {
            val w = size.width * v / scale
            drawRect(color, topLeft = Offset(x, 0f), size = Size(w, size.height))
            drawRect(Color.Black.copy(alpha = 0.35f), topLeft = Offset(x + w - 1f, 0f), size = Size(1.5f, size.height))
            x += w
        }
        if (total > budget) {
            val bx = size.width * budget / scale
            drawRect(Palette.Red.copy(alpha = 0.55f), topLeft = Offset(bx, 0f), size = Size(size.width - bx, size.height))
            drawRect(Color.White, topLeft = Offset(bx - 1f, 0f), size = Size(2f, size.height))
        }
    }
}

/** Six-axis "status window" radar for the life stats. */
@Composable
fun StatRadar(levels: Map<Stat, Int>, modifier: Modifier = Modifier, size: Dp = 220.dp) {
    val measurer = rememberTextMeasurer()
    val maxLevel = (levels.values.maxOrNull() ?: 1).coerceAtLeast(5).toFloat()
    val stats = Stat.entries
    Canvas(modifier.size(size)) {
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        val r = this.size.minDimension * 0.35f
        fun point(index: Int, f: Float): Offset {
            val a = -PI / 2 + index * 2 * PI / stats.size
            return Offset(c.x + (cos(a) * r * f).toFloat(), c.y + (sin(a) * r * f).toFloat())
        }
        for (ring in 1..4) {
            val p = Path()
            for (k in stats.indices) {
                val pt = point(k, ring / 4f)
                if (k == 0) p.moveTo(pt.x, pt.y) else p.lineTo(pt.x, pt.y)
            }
            p.close()
            drawPath(p, Color.White.copy(alpha = 0.05f + 0.025f * ring), style = Stroke(1.2f))
        }
        for (k in stats.indices) drawLine(Color.White.copy(alpha = 0.07f), c, point(k, 1f), strokeWidth = 1.2f)
        val shape = Path()
        for ((k, stat) in stats.withIndex()) {
            val f = ((levels[stat] ?: 1) / maxLevel).coerceIn(0.1f, 1f)
            val pt = point(k, f)
            if (k == 0) shape.moveTo(pt.x, pt.y) else shape.lineTo(pt.x, pt.y)
        }
        shape.close()
        drawPath(shape, Brush.radialGradient(listOf(Palette.Accent.copy(alpha = 0.55f), Palette.Indigo.copy(alpha = 0.25f)), center = c, radius = r))
        drawPath(shape, Palette.Cyan.copy(alpha = 0.9f), style = Stroke(2.2f))
        for ((k, stat) in stats.withIndex()) {
            val f = ((levels[stat] ?: 1) / maxLevel).coerceIn(0.1f, 1f)
            drawCircle(statColor(stat), radius = 4.5f, center = point(k, f))
            val label = measurer.measure(stat.kanji, TextStyle(color = statColor(stat), fontSize = 17.sp, fontWeight = FontWeight.Bold))
            val lp = point(k, 1.3f)
            drawText(label, topLeft = Offset(lp.x - label.size.width / 2f, lp.y - label.size.height / 2f))
        }
    }
}

/** Day bars like Screen Time: Hollow minutes in orange under the rest in blue, a dashed goal line. */
@Composable
fun WeekBars(days: List<Triple<String, Int, Int>>, goal: Int, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier.fillMaxWidth().height(164.dp)) {
        if (days.isEmpty()) return@Canvas
        val maxV = (days.maxOf { it.second }.coerceAtLeast(goal) * 1.12f).coerceAtLeast(1f)
        val labelH = 22.dp.toPx()
        val chartH = size.height - labelH
        val slot = size.width / days.size
        val barW = (slot * 0.42f).coerceAtMost(26.dp.toPx())
        for (k in 1..3) {
            val y = chartH * k / 4f
            drawLine(Color.White.copy(alpha = 0.06f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        }
        for ((i, d) in days.withIndex()) {
            val x = slot * i + (slot - barW) / 2f
            val totalH = (chartH * (d.second / maxV)).coerceAtLeast(if (d.second > 0) 3f else 0f)
            val hollowH = chartH * (d.third.coerceAtMost(d.second) / maxV)
            val radius = CornerRadius(barW * 0.28f)
            if (totalH > 0f) drawRoundRect(Palette.Blue, topLeft = Offset(x, chartH - totalH), size = Size(barW, totalH), cornerRadius = radius)
            if (hollowH > 0f) drawRoundRect(Palette.Orange, topLeft = Offset(x, chartH - hollowH), size = Size(barW, hollowH), cornerRadius = radius)
            val today = i == days.lastIndex
            val label = measurer.measure(d.first, TextStyle(color = if (today) Palette.Label else Palette.Label3, fontSize = 11.sp, fontWeight = if (today) FontWeight.Bold else FontWeight.Medium))
            drawText(label, topLeft = Offset(slot * i + slot / 2f - label.size.width / 2f, chartH + 6.dp.toPx()))
        }
        val goalY = chartH * (1f - goal / maxV)
        drawLine(Palette.Green.copy(alpha = 0.85f), Offset(0f, goalY), Offset(size.width, goalY), strokeWidth = 1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 7f)))
    }
}

fun lerpColor(a: Color, b: Color, f: Float) = Color(
    red = a.red + (b.red - a.red) * f,
    green = a.green + (b.green - a.green) * f,
    blue = a.blue + (b.blue - a.blue) * f,
    alpha = a.alpha + (b.alpha - a.alpha) * f,
)
