package com.choicky.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.choicky.app.ui.theme.Palette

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
 * against a limit. Time past the limit is tinted red, with a white tick at the limit.
 */
@Composable
fun UsageBar(segments: List<Pair<Float, Color>>, limit: Float, modifier: Modifier = Modifier, height: Dp = 12.dp) {
    val total = segments.sumOf { it.first.toDouble() }.toFloat()
    val scale = maxOf(limit, total).coerceAtLeast(1f)
    Canvas(modifier.fillMaxWidth().height(height).clip(Shapes.Capsule)) {
        drawRect(Palette.Fill)
        var x = 0f
        for ((v, color) in segments) {
            val w = size.width * v / scale
            drawRect(color, topLeft = Offset(x, 0f), size = Size(w, size.height))
            drawRect(Color.Black.copy(alpha = 0.35f), topLeft = Offset(x + w - 1f, 0f), size = Size(1.5f, size.height))
            x += w
        }
        val lx = size.width * limit / scale
        if (total > limit) drawRect(Palette.Red.copy(alpha = 0.55f), topLeft = Offset(lx, 0f), size = Size(size.width - lx, size.height))
        if (lx < size.width - 1f) drawRect(Color.White, topLeft = Offset(lx - 1f, 0f), size = Size(2f, size.height))
    }
}

fun lerpColor(a: Color, b: Color, f: Float) = Color(
    red = a.red + (b.red - a.red) * f,
    green = a.green + (b.green - a.green) * f,
    blue = a.blue + (b.blue - a.blue) * f,
    alpha = a.alpha + (b.alpha - a.alpha) * f,
)
