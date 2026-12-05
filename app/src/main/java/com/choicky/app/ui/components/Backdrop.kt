package com.choicky.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import com.choicky.app.ui.theme.Palette
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private const val TAU = (2 * PI).toFloat()

private data class Petal(val x: Float, val phase: Float, val speed: Int, val sway: Float, val size: Float, val spin: Int)
private data class Star(val x: Float, val y: Float, val r: Float, val phase: Float, val k: Int)
private data class Building(val x: Float, val w: Float, val h: Float, val windows: List<Offset>)

/**
 * The night sky over Kairos: stars, an optional skyline with lit windows,
 * falling sakura petals, and the Drift fog for the Gate.
 * One looping clock drives everything so loops stay seamless.
 */
@Composable
fun NightSky(
    modifier: Modifier = Modifier,
    petals: Int = 18,
    skyline: Boolean = true,
    fog: Boolean = false,
    litFraction: Float = 0.5f,
) {
    val transition = rememberInfiniteTransition(label = "sky")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(24_000, easing = LinearEasing), RepeatMode.Restart),
        label = "t",
    )
    val rnd = remember { Random(7) }
    val stars = remember { List(70) { Star(rnd.nextFloat(), rnd.nextFloat() * 0.7f, 0.6f + rnd.nextFloat() * 1.6f, rnd.nextFloat(), 1 + rnd.nextInt(4)) } }
    val petalList = remember(petals) {
        List(petals) { Petal(rnd.nextFloat(), rnd.nextFloat(), 1 + rnd.nextInt(3), 0.02f + rnd.nextFloat() * 0.05f, 5f + rnd.nextFloat() * 7f, 1 + rnd.nextInt(3)) }
    }
    val buildings = remember {
        val r = Random(11)
        var x = -0.02f
        val list = mutableListOf<Building>()
        while (x < 1.02f) {
            val w = 0.05f + r.nextFloat() * 0.09f
            val h = 0.05f + r.nextFloat() * 0.13f
            val windows = mutableListOf<Offset>()
            val cols = (w * 60).toInt().coerceAtLeast(1)
            val rows = (h * 50).toInt().coerceAtLeast(1)
            for (cx in 0 until cols) for (cy in 0 until rows) if (r.nextFloat() < 0.45f) {
                windows += Offset(x + (cx + 0.5f) * w / cols, cy / rows.toFloat())
            }
            list += Building(x, w, h, windows)
            x += w + r.nextFloat() * 0.01f
        }
        list
    }

    Canvas(modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(Palette.Night0, Palette.Night1, Palette.Night3, Color(0xFF3A1D5E))))
        // Moon: a soft glow and a faint disc, kept dim so cards scrolling over it stay readable
        val moon = Offset(size.width * 0.84f, size.height * 0.06f)
        drawCircle(
            Brush.radialGradient(listOf(Color(0x40FFD9EC), Color.Transparent), center = moon, radius = size.width * 0.4f),
            radius = size.width * 0.4f, center = moon,
        )
        drawCircle(Color(0x30FFF1F7), radius = size.width * 0.05f, center = moon)

        for (s in stars) {
            val a = 0.25f + 0.75f * (0.5f + 0.5f * sin(TAU * (t * s.k + s.phase)))
            drawCircle(Color.White.copy(alpha = a * 0.9f), radius = s.r, center = Offset(s.x * size.width, s.y * size.height))
        }
        if (skyline) drawSkyline(buildings, litFraction, t)
        if (fog) drawFog(t)
        for (p in petalList) drawPetal(p, t)
    }
}

private fun DrawScope.drawSkyline(buildings: List<Building>, lit: Float, t: Float) {
    val base = size.height
    val far = Color(0xFF1A1040)
    val near = Color(0xFF0D0824)
    for ((i, b) in buildings.withIndex()) {
        val layerColor = if (i % 2 == 0) far else near
        val top = base - b.h * size.height - size.height * 0.02f
        drawRect(layerColor, topLeft = Offset(b.x * size.width, top), size = Size(b.w * size.width, base - top))
        val litCount = (b.windows.size * lit.coerceIn(0.1f, 1f)).toInt()
        for ((j, w) in b.windows.withIndex()) {
            if (j >= litCount) break
            val flicker = 0.6f + 0.4f * sin(TAU * (t * 2 + j * 0.13f + i * 0.07f))
            drawRect(
                Palette.Gold.copy(alpha = 0.55f * flicker),
                topLeft = Offset(w.x * size.width - 1.5f, top + 6f + w.y * (base - top - 10f)),
                size = Size(3f, 4f),
            )
        }
    }
    drawRect(
        Brush.verticalGradient(listOf(Color.Transparent, Palette.Night0.copy(alpha = 0.85f)), startY = base * 0.8f, endY = base),
        topLeft = Offset(0f, base * 0.8f), size = Size(size.width, base * 0.2f),
    )
}

private fun DrawScope.drawFog(t: Float) {
    for (i in 0 until 6) {
        val cx = ((i * 0.23f + t * (if (i % 2 == 0) 1 else -1)) % 1f + 1f) % 1f
        val cy = 0.25f + 0.12f * i
        val r = size.width * (0.45f + 0.1f * (i % 3))
        drawCircle(
            Brush.radialGradient(listOf(Color(0x40785A9E), Color.Transparent), center = Offset(cx * size.width, cy * size.height), radius = r),
            radius = r, center = Offset(cx * size.width, cy * size.height),
        )
    }
}

private fun DrawScope.drawPetal(p: Petal, t: Float) {
    val progress = (t * p.speed + p.phase) % 1f
    val y = progress * (size.height + 60f) - 30f
    val x = p.x * size.width + sin(TAU * (t * p.spin + p.phase)) * size.width * p.sway
    val angle = 360f * (t * p.spin + p.phase)
    val s = p.size * density / 2f
    rotate(angle, pivot = Offset(x, y)) {
        val path = Path().apply {
            moveTo(x, y - s)
            cubicTo(x + s * 0.9f, y - s * 0.8f, x + s * 0.7f, y + s * 0.6f, x, y + s)
            cubicTo(x - s * 0.7f, y + s * 0.6f, x - s * 0.9f, y - s * 0.8f, x, y - s)
            close()
        }
        drawPath(path, Brush.linearGradient(listOf(Color(0xFFFFD1E6), Palette.Sakura), start = Offset(x, y - s), end = Offset(x, y + s)), alpha = 0.85f)
    }
}
