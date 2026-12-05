package com.choicky.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.StageColors
import com.choicky.app.ui.theme.stageColors
import com.choicky.core.CompanionStage
import com.choicky.core.Mood
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val TAU = (2 * PI).toFloat()
private val Ink = Color(0xFF0B0E14)

/**
 * Yori, the lantern spirit. Drawn entirely in code (no image assets) so it
 * scales to any density and can react to mood and evolve without new art.
 * Cool steel at first, gold at the final form; no blush, sharp eyes.
 * Drop-in commissioned art can replace this later without touching game logic.
 */
@Composable
fun Companion(
    stage: CompanionStage,
    mood: Mood,
    modifier: Modifier = Modifier,
    size: Dp = 200.dp,
    onTap: (() -> Unit)? = null,
) {
    val transition = rememberInfiniteTransition(label = "yori")
    val t by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(6_000, easing = LinearEasing)), label = "float")
    val blinkT by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(4_300, easing = LinearEasing)), label = "blink")
    val bounce = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val base = stageColors(stage)
    val colors = if (mood == Mood.DRAINED) base.desaturated() else base

    val tapModifier = if (onTap != null) {
        Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
            scope.launch {
                bounce.snapTo(1.14f)
                bounce.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
            }
            onTap()
        }
    } else {
        Modifier
    }

    // Own layer: Yori animates every frame, and that must not invalidate (and re-blur) the glass around it.
    Canvas(modifier.size(size).graphicsLayer().then(tapModifier)) {
        val s = this.size.minDimension
        val floatY = sin(TAU * t) * s * 0.025f * (if (mood == Mood.SLEEPY) 0.4f else 1f)
        val blink = if (blinkT > 0.955f) 1f - sin(PI.toFloat() * (blinkT - 0.955f) / 0.045f) else 1f
        val pulse = 0.8f + 0.2f * sin(TAU * t * 2)
        val cx = this.size.width / 2f
        val cy = this.size.height * 0.5f + floatY
        val bounceScale = bounce.value

        drawAura(cx, cy, s, colors, pulse, mood)
        drawOrbiters(cx, cy, s, colors, stage, t)
        scale(bounceScale, bounceScale, pivot = Offset(cx, cy)) {
            if (stage.ordinal >= CompanionStage.AURORA.ordinal) drawHalo(cx, cy, s, colors, stage, t)
            drawTail(cx, cy, s, colors, t)
            drawEars(cx, cy, s, colors, t, mood)
            drawHead(cx, cy, s, colors)
            drawFace(cx, cy, s, colors, mood, blink, t)
            drawAccessory(cx, cy, s, colors, stage, t)
        }
        drawMoodFx(cx, cy, s, mood, t)
    }
}

private fun StageColors.desaturated(): StageColors {
    val grey = Color(0xFF8A93A6)
    return StageColors(lerp(light, grey, 0.45f), lerp(deep, grey, 0.55f), lerp(glow, grey, 0.6f), lerp(iris, grey, 0.4f))
}

private fun DrawScope.drawAura(cx: Float, cy: Float, s: Float, c: StageColors, pulse: Float, mood: Mood) {
    val strength = when (mood) {
        Mood.RADIANT, Mood.FIRED_UP -> 0.75f
        Mood.DRAINED -> 0.2f
        Mood.SLEEPY -> 0.3f
        else -> 0.5f
    }
    val r = s * 0.48f * (0.92f + 0.08f * pulse)
    drawCircle(Brush.radialGradient(listOf(c.glow.copy(alpha = strength * pulse), c.glow.copy(alpha = 0.08f), Color.Transparent), center = Offset(cx, cy), radius = r), radius = r, center = Offset(cx, cy))
}

private fun DrawScope.drawOrbiters(cx: Float, cy: Float, s: Float, c: StageColors, stage: CompanionStage, t: Float) {
    val n = listOf(2, 3, 5, 7, 9)[stage.ordinal]
    for (i in 0 until n) {
        val a = TAU * (t + i / n.toFloat())
        val x = cx + cos(a) * s * 0.40f
        val y = cy + sin(a) * s * 0.13f + s * 0.05f
        val front = sin(a) > 0
        val r = s * (if (front) 0.018f else 0.012f)
        drawCircle(c.glow.copy(alpha = 0.35f), radius = r * 2.6f, center = Offset(x, y))
        drawCircle(Color.White.copy(alpha = if (front) 0.95f else 0.6f), radius = r, center = Offset(x, y))
    }
}

private fun DrawScope.drawHalo(cx: Float, cy: Float, s: Float, c: StageColors, stage: CompanionStage, t: Float) {
    val hy = cy - s * 0.37f
    drawOval(
        Brush.horizontalGradient(listOf(c.glow, Color.White, c.glow), startX = cx - s * 0.18f, endX = cx + s * 0.18f),
        topLeft = Offset(cx - s * 0.17f, hy - s * 0.035f), size = Size(s * 0.34f, s * 0.07f),
        style = Stroke(width = s * 0.018f),
    )
    if (stage == CompanionStage.KAIROS) {
        rotate(360f * t, pivot = Offset(cx, cy)) {
            for (i in 0 until 12) {
                val a = TAU * i / 12f
                val r1 = s * 0.44f
                val r2 = s * (if (i % 3 == 0) 0.48f else 0.46f)
                drawLine(
                    c.glow.copy(alpha = 0.8f),
                    Offset(cx + cos(a) * r1, cy + sin(a) * r1), Offset(cx + cos(a) * r2, cy + sin(a) * r2),
                    strokeWidth = s * 0.008f, cap = StrokeCap.Round,
                )
            }
        }
    }
}

private fun DrawScope.drawTail(cx: Float, cy: Float, s: Float, c: StageColors, t: Float) {
    val sway = sin(TAU * t * 2) * s * 0.06f
    val top = cy + s * 0.12f
    val path = Path().apply {
        moveTo(cx - s * 0.17f, top)
        cubicTo(cx - s * 0.2f, top + s * 0.18f, cx - s * 0.05f + sway, top + s * 0.22f, cx + sway * 1.6f, top + s * 0.33f)
        cubicTo(cx + s * 0.07f + sway, top + s * 0.2f, cx + s * 0.2f, top + s * 0.16f, cx + s * 0.17f, top)
        close()
    }
    drawPath(path, Brush.verticalGradient(listOf(c.deep, c.glow.copy(alpha = 0.7f), c.glow.copy(alpha = 0f)), startY = top, endY = top + s * 0.34f))
    val inner = Path().apply {
        moveTo(cx - s * 0.08f, top)
        cubicTo(cx - s * 0.08f, top + s * 0.1f, cx + sway * 0.5f, top + s * 0.14f, cx + sway, top + s * 0.21f)
        cubicTo(cx + s * 0.05f, top + s * 0.1f, cx + s * 0.09f, top + s * 0.08f, cx + s * 0.08f, top)
        close()
    }
    drawPath(inner, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.8f), Color.White.copy(alpha = 0f)), startY = top, endY = top + s * 0.22f))
}

private fun DrawScope.drawEars(cx: Float, cy: Float, s: Float, c: StageColors, t: Float, mood: Mood) {
    val droop = when (mood) {
        Mood.DRAINED -> 22f
        Mood.WORRIED, Mood.SLEEPY -> 12f
        else -> 0f
    }
    val wiggle = sin(TAU * t * 3) * 3f
    for (side in listOf(-1f, 1f)) {
        val pivot = Offset(cx + side * s * 0.15f, cy - s * 0.16f)
        rotate(side * (droop + wiggle * if (side > 0) 1f else 0.5f), pivot = pivot) {
            val outer = Path().apply {
                moveTo(cx + side * s * 0.05f, cy - s * 0.2f)
                quadraticBezierTo(cx + side * s * 0.2f, cy - s * 0.46f, cx + side * s * 0.27f, cy - s * 0.42f)
                quadraticBezierTo(cx + side * s * 0.3f, cy - s * 0.25f, cx + side * s * 0.25f, cy - s * 0.1f)
                close()
            }
            drawPath(outer, Brush.linearGradient(listOf(c.light, c.deep), start = Offset(cx, cy - s * 0.45f), end = Offset(cx, cy - s * 0.1f)))
            val inner = Path().apply {
                moveTo(cx + side * s * 0.1f, cy - s * 0.21f)
                quadraticBezierTo(cx + side * s * 0.2f, cy - s * 0.39f, cx + side * s * 0.245f, cy - s * 0.37f)
                quadraticBezierTo(cx + side * s * 0.26f, cy - s * 0.26f, cx + side * s * 0.22f, cy - s * 0.15f)
                close()
            }
            drawPath(inner, lerp(c.deep, Palette.Base, 0.35f).copy(alpha = 0.85f))
        }
    }
}

private fun DrawScope.drawHead(cx: Float, cy: Float, s: Float, c: StageColors) {
    val r = s * 0.25f
    val center = Offset(cx, cy - s * 0.02f)
    drawOval(
        Brush.radialGradient(listOf(Color.White, c.light, c.deep), center = Offset(cx - r * 0.35f, center.y - r * 0.45f), radius = r * 2.1f),
        topLeft = Offset(cx - r * 1.08f, center.y - r), size = Size(r * 2.16f, r * 2f),
    )
    // Soft rim light
    drawOval(
        Color.White.copy(alpha = 0.35f),
        topLeft = Offset(cx - r * 1.08f, center.y - r), size = Size(r * 2.16f, r * 2f),
        style = Stroke(width = s * 0.006f),
    )
    // Cheek fluff tufts
    for (side in listOf(-1f, 1f)) {
        val tuft = Path().apply {
            moveTo(cx + side * r * 0.95f, center.y + r * 0.1f)
            quadraticBezierTo(cx + side * r * 1.25f, center.y + r * 0.35f, cx + side * r * 0.98f, center.y + r * 0.55f)
            quadraticBezierTo(cx + side * r * 1.12f, center.y + r * 0.62f, cx + side * r * 0.85f, center.y + r * 0.72f)
            close()
        }
        drawPath(tuft, c.light)
    }
}

private fun DrawScope.drawFace(cx: Float, cy: Float, s: Float, c: StageColors, mood: Mood, blink: Float, t: Float) {
    val r = s * 0.25f
    val fy = cy - s * 0.02f
    val eyeY = fy + r * 0.08f
    val eyeDx = r * 0.42f
    val ew = r * 0.34f
    val eh = r * 0.42f
    val line = Stroke(width = s * 0.014f, cap = StrokeCap.Round)


    for (side in listOf(-1f, 1f)) {
        val ex = cx + side * eyeDx
        when (mood) {
            Mood.RADIANT -> {
                // Happy closed eyes: ^ ^
                val p = Path().apply {
                    moveTo(ex - ew * 0.55f, eyeY + eh * 0.1f)
                    quadraticBezierTo(ex, eyeY - eh * 0.45f, ex + ew * 0.55f, eyeY + eh * 0.1f)
                }
                drawPath(p, Ink, style = line)
            }
            Mood.SLEEPY -> {
                val p = Path().apply {
                    moveTo(ex - ew * 0.5f, eyeY)
                    quadraticBezierTo(ex, eyeY + eh * 0.3f, ex + ew * 0.5f, eyeY)
                }
                drawPath(p, Ink, style = line)
            }
            else -> {
                val lid = if (mood == Mood.DRAINED) 0.55f else 1f
                val h = eh * blink * lid
                if (h < eh * 0.15f) {
                    drawLine(Ink, Offset(ex - ew * 0.5f, eyeY), Offset(ex + ew * 0.5f, eyeY), strokeWidth = s * 0.014f, cap = StrokeCap.Round)
                } else {
                    val top = eyeY + (eh - h) / 2f + if (mood == Mood.DRAINED) eh * 0.2f else 0f
                    drawOval(Ink, topLeft = Offset(ex - ew / 2f, top), size = Size(ew, h))
                    drawOval(
                        Brush.verticalGradient(listOf(Ink, c.iris, lerp(c.iris, Color.White, 0.35f)), startY = top, endY = top + h),
                        topLeft = Offset(ex - ew * 0.38f, top + h * 0.18f), size = Size(ew * 0.76f, h * 0.76f),
                    )
                    drawCircle(Ink, radius = ew * 0.16f, center = Offset(ex, top + h * 0.55f))
                    // Signature anime highlights
                    drawCircle(Color.White, radius = ew * 0.2f, center = Offset(ex - ew * 0.14f, top + h * 0.3f))
                    drawCircle(Color.White.copy(alpha = 0.9f), radius = ew * 0.09f, center = Offset(ex + ew * 0.17f, top + h * 0.68f))
                    // Upper lid, slanting down toward the nose: a calmer, sharper look
                    drawLine(Ink, Offset(ex + side * ew * 0.62f, top + h * 0.02f), Offset(ex - side * ew * 0.52f, top + h * 0.2f), strokeWidth = s * 0.017f, cap = StrokeCap.Round)
                    if (mood == Mood.FIRED_UP) drawSparkle(Offset(ex + ew * 0.05f, top + h * 0.45f), ew * 0.22f, Color.White)
                    if (mood == Mood.DRAINED) {
                        drawLine(Ink, Offset(ex - ew * 0.6f, top), Offset(ex + ew * 0.6f, top), strokeWidth = s * 0.012f, cap = StrokeCap.Round)
                    }
                }
            }
        }
        // Brows
        when (mood) {
            Mood.WORRIED -> drawLine(Ink, Offset(ex - side * ew * 0.5f, eyeY - eh * 0.72f), Offset(ex + side * ew * 0.4f, eyeY - eh * 0.95f), strokeWidth = s * 0.011f, cap = StrokeCap.Round)
            Mood.FIRED_UP -> drawLine(Ink, Offset(ex - side * ew * 0.5f, eyeY - eh * 0.95f), Offset(ex + side * ew * 0.4f, eyeY - eh * 0.68f), strokeWidth = s * 0.013f, cap = StrokeCap.Round)
            else -> Unit
        }
    }

    // Mouth
    val my = fy + r * 0.5f
    when (mood) {
        Mood.FIRED_UP -> drawOval(Ink, topLeft = Offset(cx - r * 0.09f, my - r * 0.06f), size = Size(r * 0.18f, r * 0.16f))
        Mood.DRAINED -> drawLine(Ink, Offset(cx - r * 0.08f, my), Offset(cx + r * 0.08f, my), strokeWidth = s * 0.01f, cap = StrokeCap.Round)
        Mood.WORRIED -> {
            val p = Path().apply {
                moveTo(cx - r * 0.1f, my + r * 0.03f)
                quadraticBezierTo(cx - r * 0.05f, my - r * 0.04f, cx, my + r * 0.02f)
                quadraticBezierTo(cx + r * 0.05f, my - r * 0.04f, cx + r * 0.1f, my + r * 0.03f)
            }
            drawPath(p, Ink, style = Stroke(width = s * 0.009f, cap = StrokeCap.Round))
        }
        Mood.SLEEPY -> drawCircle(Ink.copy(alpha = 0.8f), radius = r * 0.035f, center = Offset(cx, my))
        else -> {
            // Cat-like "w" mouth
            val p = Path().apply {
                moveTo(cx - r * 0.13f, my - r * 0.02f)
                quadraticBezierTo(cx - r * 0.065f, my + r * 0.08f, cx, my - r * 0.01f)
                quadraticBezierTo(cx + r * 0.065f, my + r * 0.08f, cx + r * 0.13f, my - r * 0.02f)
            }
            drawPath(p, Ink, style = Stroke(width = s * 0.009f, cap = StrokeCap.Round))
        }
    }
}

private fun DrawScope.drawAccessory(cx: Float, cy: Float, s: Float, c: StageColors, stage: CompanionStage, t: Float) {
    val r = s * 0.25f
    val fy = cy - s * 0.02f
    when (stage) {
        CompanionStage.SPARK -> Unit
        CompanionStage.EMBER -> drawFlame(Offset(cx, fy - r * 0.98f), s * 0.06f, c, t)
        else -> {
            // Forehead gem that brightens with each evolution
            val gy = fy - r * 0.62f
            val g = s * 0.032f
            val p = Path().apply {
                moveTo(cx, gy - g)
                lineTo(cx + g * 0.7f, gy)
                lineTo(cx, gy + g)
                lineTo(cx - g * 0.7f, gy)
                close()
            }
            drawCircle(c.glow.copy(alpha = 0.5f), radius = g * 1.8f, center = Offset(cx, gy))
            drawPath(p, Brush.linearGradient(listOf(Color.White, c.iris), start = Offset(cx, gy - g), end = Offset(cx, gy + g)))
            if (stage == CompanionStage.KAIROS) drawFlame(Offset(cx, fy - r * 1.02f), s * 0.045f, c, t)
        }
    }
}

private fun DrawScope.drawFlame(at: Offset, h: Float, c: StageColors, t: Float) {
    val flick = 1f + 0.12f * sin(TAU * t * 5)
    val p = Path().apply {
        moveTo(at.x, at.y - h * flick)
        cubicTo(at.x + h * 0.7f, at.y - h * 0.3f, at.x + h * 0.5f, at.y + h * 0.4f, at.x, at.y + h * 0.4f)
        cubicTo(at.x - h * 0.5f, at.y + h * 0.4f, at.x - h * 0.7f, at.y - h * 0.3f, at.x, at.y - h * flick)
        close()
    }
    drawPath(p, Brush.verticalGradient(listOf(Color.White, c.glow, c.iris), startY = at.y - h, endY = at.y + h * 0.4f))
}

private fun DrawScope.drawSparkle(at: Offset, r: Float, color: Color) {
    val p = Path().apply {
        moveTo(at.x, at.y - r)
        quadraticBezierTo(at.x, at.y, at.x + r, at.y)
        quadraticBezierTo(at.x, at.y, at.x, at.y + r)
        quadraticBezierTo(at.x, at.y, at.x - r, at.y)
        quadraticBezierTo(at.x, at.y, at.x, at.y - r)
        close()
    }
    drawPath(p, color)
}

private fun DrawScope.drawMoodFx(cx: Float, cy: Float, s: Float, mood: Mood, t: Float) {
    when (mood) {
        Mood.RADIANT -> for (i in 0 until 4) {
            val phase = (t * 2 + i * 0.25f) % 1f
            val a = TAU * i / 4f + 0.6f
            val d = s * (0.3f + 0.1f * phase)
            drawSparkle(Offset(cx + cos(a) * d, cy - s * 0.05f + sin(a) * d * 0.8f), s * 0.03f * (1f - phase), Palette.Cyan.copy(alpha = 1f - phase))
        }
        Mood.WORRIED -> {
            val drop = Path().apply {
                val x = cx + s * 0.25f
                val y = cy - s * 0.2f + sin(TAU * t) * s * 0.01f
                moveTo(x, y - s * 0.05f)
                cubicTo(x + s * 0.035f, y, x + s * 0.03f, y + s * 0.03f, x, y + s * 0.03f)
                cubicTo(x - s * 0.03f, y + s * 0.03f, x - s * 0.035f, y, x, y - s * 0.05f)
                close()
            }
            drawPath(drop, Color(0xCC8FD8FF))
        }
        Mood.SLEEPY -> for (i in 0 until 3) {
            val phase = (t + i / 3f) % 1f
            val x = cx + s * (0.22f + 0.1f * phase)
            val y = cy - s * (0.25f + 0.2f * phase)
            val z = s * (0.025f + 0.015f * i)
            translate(x, y) {
                drawLine(Color.White.copy(alpha = 1f - phase), Offset(0f, 0f), Offset(z, 0f), strokeWidth = s * 0.008f)
                drawLine(Color.White.copy(alpha = 1f - phase), Offset(z, 0f), Offset(0f, z), strokeWidth = s * 0.008f)
                drawLine(Color.White.copy(alpha = 1f - phase), Offset(0f, z), Offset(z, z), strokeWidth = s * 0.008f)
            }
        }
        Mood.FIRED_UP -> for (i in 0 until 6) {
            val phase = (t * 3 + i / 6f) % 1f
            val x = cx + (i - 2.5f) * s * 0.09f
            val y = cy + s * 0.35f - phase * s * 0.6f
            drawCircle(Palette.Orange.copy(alpha = (1f - phase) * 0.8f), radius = s * 0.012f * (1f - phase), center = Offset(x, y))
        }
        else -> Unit
    }
}
