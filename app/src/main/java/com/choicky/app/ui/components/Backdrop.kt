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
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.choicky.app.ui.theme.Palette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private const val TAU = (2 * PI).toFloat()

/** The light behind the glass. Each mood tints the aurora differently. */
enum class Atmosphere { Calm, Focus, Alert, Night }

private data class Orb(val color: Color, val x: Float, val y: Float, val r: Float, val dx: Float, val dy: Float, val phase: Float)
private data class Star(val x: Float, val y: Float, val r: Float, val phase: Float, val k: Int)
private data class Building(val x: Float, val w: Float, val h: Float, val windows: List<Offset>, val far: Boolean)

private fun orbsFor(a: Atmosphere): List<Orb> = when (a) {
    Atmosphere.Calm -> listOf(
        Orb(Palette.Blue.copy(alpha = 0.50f), 0.12f, 0.10f, 0.85f, 0.06f, 0.04f, 0.0f),
        Orb(Palette.Indigo.copy(alpha = 0.40f), 0.95f, 0.38f, 0.80f, -0.05f, 0.05f, 0.3f),
        Orb(Palette.Cyan.copy(alpha = 0.20f), 0.05f, 0.72f, 0.70f, 0.05f, -0.04f, 0.6f),
        Orb(Palette.Purple.copy(alpha = 0.14f), 0.85f, 0.92f, 0.65f, -0.04f, -0.03f, 0.8f),
    )
    Atmosphere.Focus -> listOf(
        Orb(Palette.Blue.copy(alpha = 0.55f), 0.5f, 0.18f, 0.95f, 0.05f, 0.03f, 0.0f),
        Orb(Palette.Cyan.copy(alpha = 0.26f), 0.05f, 0.62f, 0.75f, 0.04f, -0.04f, 0.4f),
        Orb(Palette.Indigo.copy(alpha = 0.32f), 0.95f, 0.78f, 0.75f, -0.05f, 0.03f, 0.7f),
    )
    Atmosphere.Alert -> listOf(
        Orb(Palette.Red.copy(alpha = 0.34f), 0.85f, 0.06f, 0.85f, -0.05f, 0.04f, 0.0f),
        Orb(Palette.Orange.copy(alpha = 0.22f), 0.08f, 0.40f, 0.75f, 0.05f, 0.04f, 0.35f),
        Orb(Palette.Indigo.copy(alpha = 0.30f), 0.7f, 0.88f, 0.80f, -0.04f, -0.04f, 0.7f),
    )
    Atmosphere.Night -> listOf(
        Orb(Palette.Indigo.copy(alpha = 0.42f), 0.2f, 0.12f, 0.85f, 0.05f, 0.03f, 0.0f),
        Orb(Palette.Purple.copy(alpha = 0.18f), 0.9f, 0.55f, 0.75f, -0.05f, 0.04f, 0.5f),
    )
}

/**
 * Obsidian night: slow-drifting aurora light, a few cold stars, and the
 * skyline of Kairos with rim-lit rooftops. Still unless [animated] is set. The glass panels above blur all
 * of this, which is what gives them depth.
 */
@Composable
fun Backdrop(
    modifier: Modifier = Modifier,
    atmosphere: Atmosphere = Atmosphere.Calm,
    skyline: Boolean = true,
    fog: Boolean = false,
    litFraction: Float = 0.4f,
    animated: Boolean = false,
) {
    // Still by default: every glass panel blurs this layer, so a sky that moved
    // each frame would make every panel re-blur each frame and cost battery.
    val t = if (animated) {
        val transition = rememberInfiniteTransition(label = "sky")
        val v by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(36_000, easing = LinearEasing), RepeatMode.Restart), label = "t")
        v
    } else {
        0.12f
    }
    val orbs = remember(atmosphere) { orbsFor(atmosphere) }
    val stars = remember {
        val r = Random(5)
        List(42) { Star(r.nextFloat(), r.nextFloat() * 0.55f, 0.5f + r.nextFloat() * 1.1f, r.nextFloat(), 1 + r.nextInt(3)) }
    }
    val buildings = remember {
        val r = Random(11)
        val list = mutableListOf<Building>()
        for (far in listOf(true, false)) {
            var x = -0.02f
            while (x < 1.02f) {
                val w = 0.05f + r.nextFloat() * 0.08f
                val h = if (far) 0.08f + r.nextFloat() * 0.12f else 0.04f + r.nextFloat() * 0.09f
                val windows = mutableListOf<Offset>()
                val cols = (w * 55).toInt().coerceAtLeast(1)
                val rows = (h * 45).toInt().coerceAtLeast(1)
                for (cx in 0 until cols) for (cy in 0 until rows) if (r.nextFloat() < 0.35f) {
                    windows += Offset(x + (cx + 0.5f) * w / cols, cy / rows.toFloat())
                }
                list += Building(x, w, h, windows, far)
                x += w + r.nextFloat() * 0.012f
            }
        }
        list
    }

    Canvas(modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(Palette.Base, Palette.Base1, Palette.Base2)))
        for (o in orbs) {
            val a = TAU * (t + o.phase)
            val c = Offset((o.x + o.dx * sin(a)) * size.width, (o.y + o.dy * cos(a)) * size.height)
            val r = o.r * size.width
            drawCircle(Brush.radialGradient(listOf(o.color, o.color.copy(alpha = o.color.alpha * 0.35f), Color.Transparent), center = c, radius = r), radius = r, center = c)
        }
        for (s in stars) {
            val a = 0.15f + 0.45f * (0.5f + 0.5f * sin(TAU * (t * 3 * s.k + s.phase)))
            drawCircle(Color.White.copy(alpha = a), radius = s.r, center = Offset(s.x * size.width, s.y * size.height))
        }
        if (skyline) drawSkyline(buildings, litFraction, t)
        if (fog) drawFog(t)
        // Vignette keeps the edges calm so the content stays the brightest thing on screen.
        drawRect(
            Brush.radialGradient(
                listOf(Color.Transparent, Palette.Base.copy(alpha = 0.55f)),
                center = Offset(size.width / 2f, size.height * 0.42f),
                radius = size.maxDimension * 0.75f,
            ),
        )
    }
}

private fun DrawScope.drawSkyline(buildings: List<Building>, lit: Float, t: Float) {
    val base = size.height
    for ((i, b) in buildings.withIndex()) {
        val top = base - b.h * size.height - size.height * (if (b.far) 0.05f else 0.015f)
        val body = if (b.far) Color(0xFF0B0F18) else Color(0xFF05070B)
        drawRect(body, topLeft = Offset(b.x * size.width, top), size = Size(b.w * size.width, base - top))
        // Rim light on the roofline
        drawRect(Palette.Cyan.copy(alpha = if (b.far) 0.10f else 0.18f), topLeft = Offset(b.x * size.width, top), size = Size(b.w * size.width, 1.5f))
        val litCount = (b.windows.size * lit.coerceIn(0.08f, 1f)).toInt()
        for ((j, w) in b.windows.withIndex()) {
            if (j >= litCount) break
            val flicker = 0.55f + 0.45f * sin(TAU * (t * 4 + j * 0.13f + i * 0.07f))
            val warm = (i + j) % 7 == 0
            drawRect(
                (if (warm) Palette.Orange else Palette.Cyan).copy(alpha = (if (b.far) 0.25f else 0.45f) * flicker),
                topLeft = Offset(w.x * size.width - 1f, top + 6f + w.y * (base - top - 10f)),
                size = Size(2.5f, 3.5f),
            )
        }
    }
    drawRect(
        Brush.verticalGradient(listOf(Color.Transparent, Palette.Base), startY = base * 0.78f, endY = base),
        topLeft = Offset(0f, base * 0.78f), size = Size(size.width, base * 0.22f),
    )
}

private fun DrawScope.drawFog(t: Float) {
    for (i in 0 until 5) {
        val cx = ((i * 0.27f + t * (if (i % 2 == 0) 1 else -1)) % 1f + 1f) % 1f
        val cy = 0.22f + 0.14f * i
        val r = size.width * (0.5f + 0.1f * (i % 3))
        drawCircle(
            Brush.radialGradient(listOf(Color(0x2A8A93A8), Color.Transparent), center = Offset(cx * size.width, cy * size.height), radius = r),
            radius = r, center = Offset(cx * size.width, cy * size.height),
        )
    }
}
