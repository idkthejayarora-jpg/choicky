package com.choicky.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Line glyphs at one stroke weight, drawn in code so they match the type at
 * every size and need no icon font.
 */
enum class Glyph {
    Cards, Calendar, Chat, Person,
    Chevron, Back, Plus, Check, Close, More, Info,
    Heart, HeartFilled, Send, Sliders, Camera, Location, Pin, Lock, Bell, Hourglass, Gear, Flag, People, Rewind,
    /** Chores: the hour with a quarter lifted out of it. Then what you might be doing. */
    Gap, Cup, Basket, Wrench, Queue, Washer, Paw, Train,
    Map, Search,
}

@Composable
fun GlyphIcon(glyph: Glyph, color: Color, modifier: Modifier = Modifier, size: Dp = 22.dp, description: String? = null) {
    val m = if (description != null) modifier.semantics { contentDescription = description } else modifier
    Canvas(m.size(size)) { drawGlyph(glyph, color) }
}

fun DrawScope.drawGlyph(glyph: Glyph, color: Color) {
    val s = size.minDimension
    val w = s * 0.085f
    val line = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val bold = Stroke(width = w * 1.3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun p(x: Float, y: Float) = Offset(x * s, y * s)
    fun path(block: Path.() -> Unit) = Path().apply(block)
    fun Path.m(x: Float, y: Float) = moveTo(x * s, y * s)
    fun Path.l(x: Float, y: Float) = lineTo(x * s, y * s)
    fun Path.c(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) = cubicTo(x1 * s, y1 * s, x2 * s, y2 * s, x3 * s, y3 * s)

    when (glyph) {
        Glyph.Cards -> {
            // Two cards, the back one peeking out: the swipe deck.
            drawPath(path { m(0.3f, 0.2f); l(0.3f, 0.16f); c(0.3f, 0.12f, 0.33f, 0.1f, 0.37f, 0.1f); l(0.76f, 0.1f); c(0.8f, 0.1f, 0.83f, 0.13f, 0.83f, 0.17f); l(0.83f, 0.68f); c(0.83f, 0.72f, 0.8f, 0.75f, 0.76f, 0.75f); l(0.72f, 0.75f) }, color, style = line)
            drawRoundRect(color, topLeft = p(0.17f, 0.23f), size = Size(0.52f * s, 0.67f * s), cornerRadius = CornerRadius(0.08f * s), style = line)
        }
        Glyph.Calendar -> {
            drawRoundRect(color, topLeft = p(0.16f, 0.22f), size = Size(0.68f * s, 0.62f * s), cornerRadius = CornerRadius(0.12f * s), style = line)
            drawLine(color, p(0.16f, 0.4f), p(0.84f, 0.4f), w, StrokeCap.Round)
            drawLine(color, p(0.34f, 0.12f), p(0.34f, 0.28f), w, StrokeCap.Round)
            drawLine(color, p(0.66f, 0.12f), p(0.66f, 0.28f), w, StrokeCap.Round)
        }
        Glyph.Chat -> drawPath(
            path {
                m(0.5f, 0.16f); c(0.72f, 0.16f, 0.88f, 0.3f, 0.88f, 0.48f); c(0.88f, 0.66f, 0.72f, 0.8f, 0.5f, 0.8f)
                c(0.44f, 0.8f, 0.38f, 0.79f, 0.33f, 0.77f); l(0.16f, 0.86f); l(0.2f, 0.7f)
                c(0.15f, 0.64f, 0.12f, 0.56f, 0.12f, 0.48f); c(0.12f, 0.3f, 0.28f, 0.16f, 0.5f, 0.16f); close()
            },
            color,
            style = line,
        )
        Glyph.Person -> {
            drawCircle(color, radius = 0.16f * s, center = p(0.5f, 0.32f), style = line)
            drawPath(path { m(0.18f, 0.88f); c(0.2f, 0.66f, 0.34f, 0.58f, 0.5f, 0.58f); c(0.66f, 0.58f, 0.8f, 0.66f, 0.82f, 0.88f) }, color, style = line)
        }
        Glyph.Chevron -> drawPath(path { m(0.36f, 0.18f); l(0.66f, 0.5f); l(0.36f, 0.82f) }, color, style = bold)
        Glyph.Back -> drawPath(path { m(0.62f, 0.16f); l(0.3f, 0.5f); l(0.62f, 0.84f) }, color, style = bold)
        Glyph.Plus -> {
            drawLine(color, p(0.5f, 0.18f), p(0.5f, 0.82f), w * 1.2f, StrokeCap.Round)
            drawLine(color, p(0.18f, 0.5f), p(0.82f, 0.5f), w * 1.2f, StrokeCap.Round)
        }
        Glyph.Check -> drawPath(path { m(0.2f, 0.52f); l(0.41f, 0.73f); l(0.81f, 0.3f) }, color, style = Stroke(w * 1.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        Glyph.Close -> {
            drawLine(color, p(0.24f, 0.24f), p(0.76f, 0.76f), w * 1.3f, StrokeCap.Round)
            drawLine(color, p(0.76f, 0.24f), p(0.24f, 0.76f), w * 1.3f, StrokeCap.Round)
        }
        Glyph.More -> {
            drawCircle(color, radius = 0.07f * s, center = p(0.24f, 0.5f))
            drawCircle(color, radius = 0.07f * s, center = p(0.5f, 0.5f))
            drawCircle(color, radius = 0.07f * s, center = p(0.76f, 0.5f))
        }
        Glyph.Info -> {
            drawCircle(color, radius = 0.38f * s, center = p(0.5f, 0.5f), style = line)
            drawLine(color, p(0.5f, 0.46f), p(0.5f, 0.7f), w * 1.2f, StrokeCap.Round)
            drawCircle(color, radius = 0.06f * s, center = p(0.5f, 0.32f))
        }
        Glyph.Heart, Glyph.HeartFilled -> {
            val heart = path {
                m(0.5f, 0.84f); c(0.3f, 0.7f, 0.12f, 0.56f, 0.12f, 0.38f); c(0.12f, 0.26f, 0.22f, 0.17f, 0.33f, 0.17f)
                c(0.41f, 0.17f, 0.47f, 0.22f, 0.5f, 0.28f); c(0.53f, 0.22f, 0.59f, 0.17f, 0.67f, 0.17f)
                c(0.78f, 0.17f, 0.88f, 0.26f, 0.88f, 0.38f); c(0.88f, 0.56f, 0.7f, 0.7f, 0.5f, 0.84f); close()
            }
            if (glyph == Glyph.HeartFilled) drawPath(heart, color) else drawPath(heart, color, style = line)
        }
        Glyph.Send -> {
            drawLine(color, p(0.5f, 0.84f), p(0.5f, 0.2f), w * 1.2f, StrokeCap.Round)
            drawPath(path { m(0.24f, 0.44f); l(0.5f, 0.18f); l(0.76f, 0.44f) }, color, style = Stroke(w * 1.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        Glyph.Sliders -> {
            listOf(0.28f to 0.64f, 0.5f to 0.32f, 0.72f to 0.56f).forEach { (y, knob) ->
                drawLine(color, p(0.12f, y), p(0.88f, y), w, StrokeCap.Round)
                drawCircle(color, radius = 0.075f * s, center = p(knob, y))
            }
        }
        Glyph.Camera -> {
            drawPath(path { m(0.12f, 0.36f); c(0.12f, 0.31f, 0.16f, 0.28f, 0.2f, 0.28f); l(0.33f, 0.28f); l(0.39f, 0.18f); l(0.61f, 0.18f); l(0.67f, 0.28f); l(0.8f, 0.28f); c(0.84f, 0.28f, 0.88f, 0.31f, 0.88f, 0.36f); l(0.88f, 0.74f); c(0.88f, 0.79f, 0.84f, 0.82f, 0.8f, 0.82f); l(0.2f, 0.82f); c(0.16f, 0.82f, 0.12f, 0.79f, 0.12f, 0.74f); close() }, color, style = line)
            drawCircle(color, radius = 0.14f * s, center = p(0.5f, 0.54f), style = line)
        }
        Glyph.Location -> drawPath(path { m(0.84f, 0.16f); l(0.16f, 0.46f); l(0.46f, 0.54f); l(0.54f, 0.84f); close() }, color, style = line)
        Glyph.Pin -> {
            drawPath(path { m(0.5f, 0.88f); c(0.36f, 0.72f, 0.22f, 0.56f, 0.22f, 0.4f); c(0.22f, 0.24f, 0.34f, 0.12f, 0.5f, 0.12f); c(0.66f, 0.12f, 0.78f, 0.24f, 0.78f, 0.4f); c(0.78f, 0.56f, 0.64f, 0.72f, 0.5f, 0.88f); close() }, color, style = line)
            drawCircle(color, radius = 0.09f * s, center = p(0.5f, 0.4f), style = line)
        }
        Glyph.Lock -> {
            drawRoundRect(color, topLeft = p(0.22f, 0.44f), size = Size(0.56f * s, 0.44f * s), cornerRadius = CornerRadius(0.1f * s), style = line)
            drawPath(path { m(0.34f, 0.44f); l(0.34f, 0.32f); c(0.34f, 0.14f, 0.66f, 0.14f, 0.66f, 0.32f); l(0.66f, 0.44f) }, color, style = line)
        }
        Glyph.Bell -> {
            drawPath(path { m(0.22f, 0.72f); l(0.78f, 0.72f); c(0.7f, 0.62f, 0.72f, 0.5f, 0.72f, 0.44f); c(0.72f, 0.28f, 0.62f, 0.18f, 0.5f, 0.18f); c(0.38f, 0.18f, 0.28f, 0.28f, 0.28f, 0.44f); c(0.28f, 0.5f, 0.3f, 0.62f, 0.22f, 0.72f); close() }, color, style = line)
            drawLine(color, p(0.43f, 0.84f), p(0.57f, 0.84f), w, StrokeCap.Round)
        }
        Glyph.Hourglass -> {
            drawLine(color, p(0.24f, 0.1f), p(0.76f, 0.1f), w, StrokeCap.Round)
            drawLine(color, p(0.24f, 0.9f), p(0.76f, 0.9f), w, StrokeCap.Round)
            drawPath(path { m(0.3f, 0.1f); c(0.3f, 0.34f, 0.5f, 0.4f, 0.5f, 0.5f); c(0.5f, 0.6f, 0.3f, 0.66f, 0.3f, 0.9f) }, color, style = line)
            drawPath(path { m(0.7f, 0.1f); c(0.7f, 0.34f, 0.5f, 0.4f, 0.5f, 0.5f); c(0.5f, 0.6f, 0.7f, 0.66f, 0.7f, 0.9f) }, color, style = line)
        }
        Glyph.Gear -> {
            drawCircle(color, radius = 0.25f * s, center = p(0.5f, 0.5f), style = line)
            drawCircle(color, radius = 0.09f * s, center = p(0.5f, 0.5f), style = line)
            for (i in 0 until 8) {
                val a = i * PI / 4
                val dir = Offset(cos(a).toFloat(), sin(a).toFloat())
                drawLine(color, p(0.5f, 0.5f) + dir * (0.3f * s), p(0.5f, 0.5f) + dir * (0.4f * s), w * 1.5f, StrokeCap.Round)
            }
        }
        Glyph.Flag -> {
            drawLine(color, p(0.24f, 0.12f), p(0.24f, 0.88f), w, StrokeCap.Round)
            drawPath(path { m(0.24f, 0.16f); c(0.42f, 0.1f, 0.56f, 0.26f, 0.78f, 0.18f); l(0.78f, 0.56f); c(0.56f, 0.64f, 0.42f, 0.48f, 0.24f, 0.54f) }, color, style = line)
        }
        Glyph.Rewind -> {
            // An arrow curling back to the left: take the last one back.
            drawPath(path { m(0.2f, 0.36f); l(0.6f, 0.36f); c(0.74f, 0.36f, 0.84f, 0.46f, 0.84f, 0.59f); c(0.84f, 0.72f, 0.74f, 0.82f, 0.6f, 0.82f); l(0.36f, 0.82f) }, color, style = Stroke(w * 1.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(path { m(0.38f, 0.17f); l(0.18f, 0.36f); l(0.38f, 0.55f) }, color, style = Stroke(w * 1.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        Glyph.Gap -> {
            drawGapGlyph(color, 0f)
        }
        Glyph.Cup -> {
            drawPath(path { m(0.18f, 0.4f); l(0.68f, 0.4f); l(0.68f, 0.6f); c(0.68f, 0.76f, 0.58f, 0.84f, 0.43f, 0.84f); c(0.28f, 0.84f, 0.18f, 0.76f, 0.18f, 0.6f); close() }, color, style = line)
            drawPath(path { m(0.68f, 0.47f); c(0.9f, 0.43f, 0.9f, 0.7f, 0.66f, 0.68f) }, color, style = line)
            drawPath(path { m(0.35f, 0.28f); c(0.29f, 0.22f, 0.41f, 0.18f, 0.35f, 0.1f) }, color, style = line)
            drawPath(path { m(0.52f, 0.28f); c(0.46f, 0.22f, 0.58f, 0.18f, 0.52f, 0.1f) }, color, style = line)
        }
        Glyph.Basket -> {
            drawPath(path { m(0.12f, 0.42f); l(0.88f, 0.42f); l(0.78f, 0.84f); l(0.22f, 0.84f); close() }, color, style = line)
            drawPath(path { m(0.3f, 0.42f); l(0.42f, 0.14f) }, color, style = line)
            drawPath(path { m(0.7f, 0.42f); l(0.58f, 0.14f) }, color, style = line)
            drawLine(color, p(0.4f, 0.55f), p(0.42f, 0.72f), w, StrokeCap.Round)
            drawLine(color, p(0.6f, 0.55f), p(0.58f, 0.72f), w, StrokeCap.Round)
        }
        Glyph.Wrench -> drawPath(
            path {
                m(0.86f, 0.26f); l(0.71f, 0.41f); l(0.59f, 0.29f); l(0.74f, 0.14f); c(0.6f, 0.08f, 0.42f, 0.18f, 0.42f, 0.36f)
                c(0.42f, 0.4f, 0.43f, 0.43f, 0.44f, 0.46f); l(0.16f, 0.74f); c(0.08f, 0.84f, 0.2f, 0.94f, 0.28f, 0.86f); l(0.55f, 0.57f)
                c(0.76f, 0.64f, 0.92f, 0.46f, 0.86f, 0.26f); close()
            },
            color,
            style = line,
        )
        Glyph.Queue -> {
            // The token you're holding while you wait.
            drawPath(
                path {
                    m(0.2f, 0.12f); l(0.8f, 0.12f); l(0.8f, 0.52f); c(0.72f, 0.52f, 0.72f, 0.64f, 0.8f, 0.64f); l(0.8f, 0.88f); l(0.2f, 0.88f)
                    l(0.2f, 0.64f); c(0.28f, 0.64f, 0.28f, 0.52f, 0.2f, 0.52f); close()
                },
                color,
                style = line,
            )
            drawLine(color, p(0.38f, 0.3f), p(0.62f, 0.3f), w * 1.2f, StrokeCap.Round)
            listOf(0.4f, 0.5f, 0.6f).forEach { drawCircle(color, radius = 0.03f * s, center = p(it, 0.58f)) }
        }
        Glyph.Washer -> {
            drawRoundRect(color, topLeft = p(0.16f, 0.1f), size = Size(0.68f * s, 0.8f * s), cornerRadius = CornerRadius(0.1f * s), style = line)
            drawCircle(color, radius = 0.21f * s, center = p(0.5f, 0.57f), style = line)
            drawPath(path { m(0.36f, 0.6f); c(0.43f, 0.53f, 0.49f, 0.66f, 0.64f, 0.56f) }, color, style = line)
            drawCircle(color, radius = 0.035f * s, center = p(0.29f, 0.22f))
            drawLine(color, p(0.56f, 0.22f), p(0.71f, 0.22f), w, StrokeCap.Round)
        }
        Glyph.Paw -> {
            drawPath(path { m(0.5f, 0.5f); c(0.66f, 0.5f, 0.78f, 0.66f, 0.74f, 0.78f); c(0.7f, 0.9f, 0.58f, 0.82f, 0.5f, 0.82f); c(0.42f, 0.82f, 0.3f, 0.9f, 0.26f, 0.78f); c(0.22f, 0.66f, 0.34f, 0.5f, 0.5f, 0.5f); close() }, color, style = line)
            listOf(0.16f to 0.44f, 0.36f to 0.24f, 0.64f to 0.24f, 0.84f to 0.44f).forEach { (x, y) -> drawCircle(color, radius = 0.075f * s, center = p(x, y), style = line) }
        }
        Glyph.Train -> {
            drawRoundRect(color, topLeft = p(0.22f, 0.1f), size = Size(0.56f * s, 0.62f * s), cornerRadius = CornerRadius(0.14f * s), style = line)
            drawLine(color, p(0.22f, 0.44f), p(0.78f, 0.44f), w, StrokeCap.Round)
            drawLine(color, p(0.5f, 0.14f), p(0.5f, 0.44f), w, StrokeCap.Round)
            drawCircle(color, radius = 0.045f * s, center = p(0.36f, 0.58f))
            drawCircle(color, radius = 0.045f * s, center = p(0.64f, 0.58f))
            drawLine(color, p(0.34f, 0.76f), p(0.24f, 0.9f), w, StrokeCap.Round)
            drawLine(color, p(0.66f, 0.76f), p(0.76f, 0.9f), w, StrokeCap.Round)
        }
        Glyph.Map -> {
            drawPath(path { m(0.12f, 0.24f); l(0.37f, 0.14f); l(0.63f, 0.26f); l(0.88f, 0.16f); l(0.88f, 0.76f); l(0.63f, 0.86f); l(0.37f, 0.74f); l(0.12f, 0.84f); close() }, color, style = line)
            drawLine(color, p(0.37f, 0.14f), p(0.37f, 0.74f), w, StrokeCap.Round)
            drawLine(color, p(0.63f, 0.26f), p(0.63f, 0.86f), w, StrokeCap.Round)
        }
        Glyph.Search -> {
            drawCircle(color, radius = 0.27f * s, center = p(0.43f, 0.43f), style = line)
            drawLine(color, p(0.63f, 0.63f), p(0.86f, 0.86f), w * 1.2f, StrokeCap.Round)
        }
        Glyph.People -> {
            drawCircle(color, radius = 0.13f * s, center = p(0.38f, 0.34f), style = line)
            drawPath(path { m(0.1f, 0.84f); c(0.12f, 0.64f, 0.24f, 0.56f, 0.38f, 0.56f); c(0.52f, 0.56f, 0.64f, 0.64f, 0.66f, 0.84f) }, color, style = line)
            drawPath(path { m(0.62f, 0.22f); c(0.72f, 0.2f, 0.8f, 0.28f, 0.8f, 0.36f); c(0.8f, 0.44f, 0.74f, 0.5f, 0.66f, 0.5f) }, color, style = line)
            drawPath(path { m(0.72f, 0.58f); c(0.82f, 0.62f, 0.88f, 0.7f, 0.9f, 0.84f) }, color, style = line)
        }
    }
}

/** Chores' icon: an hour with a quarter lifted out of it. [fit] 1 puts the quarter home. */
fun DrawScope.drawGapGlyph(color: Color, fit: Float) {
    val s = size.minDimension
    val r = 0.33f * s
    val apart = 1f - fit
    fun ring(from: Float, sweep: Float, x: Float, y: Float, width: Float) =
        drawArc(color, from, sweep, false, Offset(x * s - r, y * s - r), Size(r * 2, r * 2), style = Stroke(width, cap = StrokeCap.Round))
    ring(4f, 262f, 0.5f - 0.04f * apart, 0.5f + 0.04f * apart, s * 0.085f)
    ring(-84f, 78f, 0.5f + 0.05f * apart, 0.5f - 0.05f * apart, s * 0.11f)
}
