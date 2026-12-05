package com.choicky.app.ui.components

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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

/** Segmented, glowing progress bar (XP, boss HP, quest progress). */
@Composable
fun GlowBar(
    progress: Float,
    modifier: Modifier = Modifier,
    brush: Brush = Palette.heroGradient,
    height: Dp = 10.dp,
    segments: Int = 0,
) {
    val animated by animateFloatAsState(progress.coerceIn(0f, 1f), tween(700), label = "bar")
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.08f)),
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(animated).clip(RoundedCornerShape(50)).background(brush))
        if (segments > 1) {
            Canvas(Modifier.fillMaxSize()) {
                for (i in 1 until segments) {
                    val x = size.width * i / segments
                    drawLine(Palette.Night0.copy(alpha = 0.6f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 2f)
                }
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.25f), Color.Transparent)), size = Size(size.width * animated, size.height / 2))
        }
    }
}

/**
 * Twin ring: outer = Hollow minutes vs budget (turns red when over),
 * inner = focus minutes vs a 50-minute daily target.
 */
@Composable
fun TwinRing(
    outer: Float,
    inner: Float,
    modifier: Modifier = Modifier,
    size: Dp = 168.dp,
    outerOver: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val o by animateFloatAsState(outer.coerceIn(0f, 1f), tween(900), label = "outer")
    val i by animateFloatAsState(inner.coerceIn(0f, 1f), tween(900), label = "inner")
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = this.size.minDimension * 0.075f
            val r1 = this.size.minDimension / 2f - stroke
            val r2 = r1 - stroke * 1.6f
            val c = Offset(this.size.width / 2f, this.size.height / 2f)
            drawCircle(Color.White.copy(alpha = 0.07f), radius = r1, center = c, style = Stroke(stroke))
            drawCircle(Color.White.copy(alpha = 0.07f), radius = r2, center = c, style = Stroke(stroke))
            val outerBrush = if (outerOver) Brush.sweepGradient(listOf(Palette.Danger, Palette.Ember, Palette.Danger), c)
            else Brush.sweepGradient(listOf(Palette.Sakura, Palette.Violet, Palette.Sakura), c)
            drawArc(outerBrush, -90f, 360f * o, false, topLeft = Offset(c.x - r1, c.y - r1), size = Size(r1 * 2, r1 * 2), style = Stroke(stroke, cap = StrokeCap.Round))
            drawArc(
                Brush.sweepGradient(listOf(Palette.Cyan, Palette.Jade, Palette.Cyan), c), -90f, 360f * i, false,
                topLeft = Offset(c.x - r2, c.y - r2), size = Size(r2 * 2, r2 * 2), style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        content()
    }
}

/** Hexagonal status radar of the six life stats - the RPG "status window". */
@Composable
fun StatRadar(levels: Map<Stat, Int>, modifier: Modifier = Modifier, size: Dp = 220.dp) {
    val measurer = rememberTextMeasurer()
    val maxLevel = (levels.values.maxOrNull() ?: 1).coerceAtLeast(5).toFloat()
    val stats = Stat.entries
    Canvas(modifier.size(size)) {
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        val r = this.size.minDimension * 0.36f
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
            drawPath(p, Color.White.copy(alpha = 0.08f + 0.02f * ring), style = Stroke(1.5f))
        }
        for (k in stats.indices) drawLine(Color.White.copy(alpha = 0.08f), c, point(k, 1f), strokeWidth = 1.5f)
        val shape = Path()
        for ((k, stat) in stats.withIndex()) {
            val f = ((levels[stat] ?: 1) / maxLevel).coerceIn(0.08f, 1f)
            val pt = point(k, f)
            if (k == 0) shape.moveTo(pt.x, pt.y) else shape.lineTo(pt.x, pt.y)
        }
        shape.close()
        drawPath(shape, Brush.radialGradient(listOf(Palette.Sakura.copy(alpha = 0.55f), Palette.Violet.copy(alpha = 0.35f)), center = c, radius = r))
        drawPath(shape, Palette.Sakura, style = Stroke(3f))
        for ((k, stat) in stats.withIndex()) {
            val f = ((levels[stat] ?: 1) / maxLevel).coerceIn(0.08f, 1f)
            drawCircle(statColor(stat), radius = 5f, center = point(k, f))
            val label = measurer.measure(stat.kanji, TextStyle(color = statColor(stat), fontSize = 18.sp, fontWeight = FontWeight.Bold))
            val lp = point(k, 1.28f)
            drawText(label, topLeft = Offset(lp.x - label.size.width / 2f, lp.y - label.size.height / 2f))
        }
    }
}

/** Simple vertical bar chart for the Chronicle: total screen time with the Hollow share on top. */
@Composable
fun WeekBars(
    days: List<Triple<String, Int, Int>>,
    goal: Int,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier.fillMaxWidth().height(170.dp)) {
        if (days.isEmpty()) return@Canvas
        val maxV = (days.maxOf { it.second }.coerceAtLeast(goal) * 1.15f).coerceAtLeast(1f)
        val labelH = 20.dp.toPx()
        val chartH = size.height - labelH
        val slot = size.width / days.size
        val barW = slot * 0.5f
        val goalY = chartH * (1f - goal / maxV)
        for ((i, d) in days.withIndex()) {
            val x = slot * i + (slot - barW) / 2f
            val totalH = chartH * (d.second / maxV)
            val hollowH = chartH * (d.third.coerceAtMost(d.second) / maxV)
            val over = d.second > goal
            drawRoundRect(
                Brush.verticalGradient(listOf(if (over) Palette.Ember else Palette.Cyan, Palette.Violet.copy(alpha = 0.6f))),
                topLeft = Offset(x, chartH - totalH), size = Size(barW, totalH),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f),
            )
            if (hollowH > 0f) {
                drawRoundRect(
                    Palette.Sakura.copy(alpha = 0.9f),
                    topLeft = Offset(x, chartH - totalH), size = Size(barW, hollowH),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f),
                )
            }
            val label = measurer.measure(d.first, TextStyle(color = Palette.TextMuted, fontSize = 11.sp))
            drawText(label, topLeft = Offset(slot * i + slot / 2f - label.size.width / 2f, chartH + 4.dp.toPx()))
        }
        var x = 0f
        while (x < size.width) {
            drawLine(Palette.Gold.copy(alpha = 0.7f), Offset(x, goalY), Offset((x + 10f).coerceAtMost(size.width), goalY), strokeWidth = 2f)
            x += 18f
        }
    }
}
