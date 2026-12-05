package com.choicky.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * A small set of line glyphs at one consistent stroke weight, drawn in code
 * so they match the type at every size and need no icon font or assets.
 */
enum class Glyph {
    Home, Timer, Target, Mountain, Chart, Gear, Flame, Shield, Bolt, Chevron, Back, Plus, Check, Close,
    Lock, Moon, Sparkle, Diamond, Book, Torii, Bell, Battery, Grid, Phone, Eye, Person, Hourglass, Trophy, Leaf,
    Calendar, People, Chat, Heart, HeartFilled, Send, Pin, More, Flag,
}

@Composable
fun GlyphIcon(glyph: Glyph, color: Color, modifier: Modifier = Modifier, size: Dp = 22.dp) {
    Canvas(modifier.size(size)) { drawGlyph(glyph, color) }
}

fun DrawScope.drawGlyph(glyph: Glyph, color: Color) {
    val s = size.minDimension
    val w = s * 0.085f
    val line = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun p(x: Float, y: Float) = Offset(x * s, y * s)
    fun path(block: Path.() -> Unit) = Path().apply(block)
    fun Path.m(x: Float, y: Float) = moveTo(x * s, y * s)
    fun Path.l(x: Float, y: Float) = lineTo(x * s, y * s)
    fun Path.c(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) = cubicTo(x1 * s, y1 * s, x2 * s, y2 * s, x3 * s, y3 * s)

    when (glyph) {
        Glyph.Home -> {
            drawPath(path { m(0.14f, 0.47f); l(0.5f, 0.17f); l(0.86f, 0.47f) }, color, style = line)
            drawPath(path { m(0.24f, 0.4f); l(0.24f, 0.84f); l(0.76f, 0.84f); l(0.76f, 0.4f) }, color, style = line)
            drawPath(path { m(0.42f, 0.84f); l(0.42f, 0.62f); l(0.58f, 0.62f); l(0.58f, 0.84f) }, color, style = line)
        }
        Glyph.Timer -> {
            drawCircle(color, radius = 0.32f * s, center = p(0.5f, 0.56f), style = line)
            drawLine(color, p(0.4f, 0.11f), p(0.6f, 0.11f), w, StrokeCap.Round)
            drawLine(color, p(0.5f, 0.11f), p(0.5f, 0.24f), w, StrokeCap.Round)
            drawLine(color, p(0.5f, 0.56f), p(0.5f, 0.38f), w, StrokeCap.Round)
            drawLine(color, p(0.79f, 0.25f), p(0.85f, 0.31f), w, StrokeCap.Round)
        }
        Glyph.Target -> {
            drawCircle(color, radius = 0.36f * s, center = p(0.5f, 0.5f), style = line)
            drawCircle(color, radius = 0.2f * s, center = p(0.5f, 0.5f), style = line)
            drawCircle(color, radius = 0.06f * s, center = p(0.5f, 0.5f))
        }
        Glyph.Mountain -> {
            drawPath(path { m(0.1f, 0.82f); l(0.38f, 0.34f); l(0.55f, 0.6f); l(0.66f, 0.46f); l(0.9f, 0.82f); close() }, color, style = line)
            drawPath(path { m(0.38f, 0.34f); l(0.38f, 0.14f); l(0.54f, 0.2f); l(0.38f, 0.26f) }, color, style = line)
        }
        Glyph.Chart -> {
            val bars = listOf(0.2f to 0.5f, 0.42f to 0.26f, 0.64f to 0.4f)
            for ((x, top) in bars) {
                drawRoundRect(color, topLeft = p(x, top), size = Size(0.16f * s, (0.84f - top) * s), cornerRadius = CornerRadius(0.05f * s), style = line)
            }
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
        Glyph.Flame -> {
            val f = path {
                m(0.5f, 0.9f)
                c(0.27f, 0.9f, 0.16f, 0.72f, 0.2f, 0.56f)
                c(0.24f, 0.42f, 0.36f, 0.36f, 0.38f, 0.2f)
                c(0.52f, 0.28f, 0.6f, 0.4f, 0.58f, 0.52f)
                c(0.64f, 0.48f, 0.68f, 0.42f, 0.68f, 0.34f)
                c(0.8f, 0.46f, 0.86f, 0.62f, 0.8f, 0.74f)
                c(0.74f, 0.85f, 0.63f, 0.9f, 0.5f, 0.9f)
                close()
            }
            drawPath(f, color)
        }
        Glyph.Shield -> drawPath(
            path {
                m(0.5f, 0.1f); l(0.82f, 0.22f); l(0.82f, 0.46f)
                c(0.82f, 0.68f, 0.68f, 0.82f, 0.5f, 0.9f)
                c(0.32f, 0.82f, 0.18f, 0.68f, 0.18f, 0.46f)
                l(0.18f, 0.22f); close()
            },
            color, style = line,
        )
        Glyph.Bolt -> drawPath(path { m(0.58f, 0.08f); l(0.2f, 0.56f); l(0.47f, 0.56f); l(0.42f, 0.92f); l(0.8f, 0.42f); l(0.53f, 0.42f); close() }, color)
        Glyph.Chevron -> drawPath(path { m(0.36f, 0.18f); l(0.66f, 0.5f); l(0.36f, 0.82f) }, color, style = Stroke(w * 1.25f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        Glyph.Back -> drawPath(path { m(0.62f, 0.16f); l(0.3f, 0.5f); l(0.62f, 0.84f) }, color, style = Stroke(w * 1.3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        Glyph.Plus -> {
            drawLine(color, p(0.5f, 0.18f), p(0.5f, 0.82f), w * 1.2f, StrokeCap.Round)
            drawLine(color, p(0.18f, 0.5f), p(0.82f, 0.5f), w * 1.2f, StrokeCap.Round)
        }
        Glyph.Check -> drawPath(path { m(0.2f, 0.52f); l(0.41f, 0.73f); l(0.81f, 0.3f) }, color, style = Stroke(w * 1.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        Glyph.Close -> {
            drawLine(color, p(0.24f, 0.24f), p(0.76f, 0.76f), w * 1.2f, StrokeCap.Round)
            drawLine(color, p(0.76f, 0.24f), p(0.24f, 0.76f), w * 1.2f, StrokeCap.Round)
        }
        Glyph.Lock -> {
            drawRoundRect(color, topLeft = p(0.22f, 0.44f), size = Size(0.56f * s, 0.44f * s), cornerRadius = CornerRadius(0.1f * s), style = line)
            drawPath(path { m(0.34f, 0.44f); l(0.34f, 0.32f); c(0.34f, 0.14f, 0.66f, 0.14f, 0.66f, 0.32f); l(0.66f, 0.44f) }, color, style = line)
        }
        Glyph.Moon -> {
            val outer = Path().apply { addOval(Rect(p(0.14f, 0.14f), Size(0.72f * s, 0.72f * s))) }
            val bite = Path().apply { addOval(Rect(p(0.36f, 0.02f), Size(0.64f * s, 0.64f * s))) }
            drawPath(Path.combine(PathOperation.Difference, outer, bite), color)
        }
        Glyph.Sparkle -> drawPath(
            path {
                m(0.5f, 0.08f)
                c(0.55f, 0.38f, 0.62f, 0.45f, 0.92f, 0.5f)
                c(0.62f, 0.55f, 0.55f, 0.62f, 0.5f, 0.92f)
                c(0.45f, 0.62f, 0.38f, 0.55f, 0.08f, 0.5f)
                c(0.38f, 0.45f, 0.45f, 0.38f, 0.5f, 0.08f)
                close()
            },
            color,
        )
        Glyph.Diamond -> {
            drawPath(path { m(0.5f, 0.06f); l(0.86f, 0.5f); l(0.5f, 0.94f); l(0.14f, 0.5f); close() }, color)
            drawPath(path { m(0.5f, 0.06f); l(0.62f, 0.5f); l(0.5f, 0.94f); l(0.38f, 0.5f); close() }, Color.White.copy(alpha = 0.35f))
        }
        Glyph.Book -> {
            drawPath(path { m(0.5f, 0.26f); c(0.38f, 0.18f, 0.24f, 0.18f, 0.12f, 0.22f); l(0.12f, 0.8f); c(0.24f, 0.76f, 0.38f, 0.76f, 0.5f, 0.84f) }, color, style = line)
            drawPath(path { m(0.5f, 0.26f); c(0.62f, 0.18f, 0.76f, 0.18f, 0.88f, 0.22f); l(0.88f, 0.8f); c(0.76f, 0.76f, 0.62f, 0.76f, 0.5f, 0.84f); l(0.5f, 0.26f) }, color, style = line)
        }
        Glyph.Torii -> {
            drawPath(path { m(0.08f, 0.2f); c(0.36f, 0.27f, 0.64f, 0.27f, 0.92f, 0.2f) }, color, style = Stroke(w * 1.4f, cap = StrokeCap.Round))
            drawLine(color, p(0.18f, 0.38f), p(0.82f, 0.38f), w, StrokeCap.Round)
            drawLine(color, p(0.28f, 0.26f), p(0.25f, 0.9f), w * 1.2f, StrokeCap.Round)
            drawLine(color, p(0.72f, 0.26f), p(0.75f, 0.9f), w * 1.2f, StrokeCap.Round)
            drawLine(color, p(0.5f, 0.26f), p(0.5f, 0.38f), w, StrokeCap.Round)
        }
        Glyph.Bell -> {
            drawPath(path { m(0.22f, 0.72f); l(0.78f, 0.72f); c(0.7f, 0.62f, 0.72f, 0.5f, 0.72f, 0.44f); c(0.72f, 0.28f, 0.62f, 0.18f, 0.5f, 0.18f); c(0.38f, 0.18f, 0.28f, 0.28f, 0.28f, 0.44f); c(0.28f, 0.5f, 0.3f, 0.62f, 0.22f, 0.72f); close() }, color, style = line)
            drawLine(color, p(0.43f, 0.84f), p(0.57f, 0.84f), w, StrokeCap.Round)
        }
        Glyph.Battery -> {
            drawRoundRect(color, topLeft = p(0.1f, 0.32f), size = Size(0.7f * s, 0.36f * s), cornerRadius = CornerRadius(0.08f * s), style = line)
            drawLine(color, p(0.88f, 0.44f), p(0.88f, 0.56f), w * 1.2f, StrokeCap.Round)
            drawRoundRect(color, topLeft = p(0.18f, 0.4f), size = Size(0.34f * s, 0.2f * s), cornerRadius = CornerRadius(0.03f * s))
        }
        Glyph.Grid -> for (x in listOf(0.16f, 0.54f)) for (y in listOf(0.16f, 0.54f)) {
            drawRoundRect(color, topLeft = p(x, y), size = Size(0.3f * s, 0.3f * s), cornerRadius = CornerRadius(0.08f * s), style = line)
        }
        Glyph.Phone -> {
            drawRoundRect(color, topLeft = p(0.28f, 0.08f), size = Size(0.44f * s, 0.84f * s), cornerRadius = CornerRadius(0.1f * s), style = line)
            drawLine(color, p(0.44f, 0.8f), p(0.56f, 0.8f), w, StrokeCap.Round)
        }
        Glyph.Eye -> {
            drawPath(path { m(0.08f, 0.5f); c(0.3f, 0.2f, 0.7f, 0.2f, 0.92f, 0.5f); c(0.7f, 0.8f, 0.3f, 0.8f, 0.08f, 0.5f); close() }, color, style = line)
            drawCircle(color, radius = 0.11f * s, center = p(0.5f, 0.5f))
        }
        Glyph.Person -> {
            drawCircle(color, radius = 0.16f * s, center = p(0.5f, 0.32f), style = line)
            drawPath(path { m(0.18f, 0.88f); c(0.2f, 0.66f, 0.34f, 0.58f, 0.5f, 0.58f); c(0.66f, 0.58f, 0.8f, 0.66f, 0.82f, 0.88f) }, color, style = line)
        }
        Glyph.Hourglass -> {
            drawLine(color, p(0.24f, 0.1f), p(0.76f, 0.1f), w, StrokeCap.Round)
            drawLine(color, p(0.24f, 0.9f), p(0.76f, 0.9f), w, StrokeCap.Round)
            drawPath(path { m(0.3f, 0.1f); c(0.3f, 0.34f, 0.5f, 0.4f, 0.5f, 0.5f); c(0.5f, 0.6f, 0.3f, 0.66f, 0.3f, 0.9f) }, color, style = line)
            drawPath(path { m(0.7f, 0.1f); c(0.7f, 0.34f, 0.5f, 0.4f, 0.5f, 0.5f); c(0.5f, 0.6f, 0.7f, 0.66f, 0.7f, 0.9f) }, color, style = line)
        }
        Glyph.Trophy -> {
            drawPath(path { m(0.3f, 0.14f); l(0.7f, 0.14f); l(0.7f, 0.38f); c(0.7f, 0.52f, 0.6f, 0.6f, 0.5f, 0.6f); c(0.4f, 0.6f, 0.3f, 0.52f, 0.3f, 0.38f); close() }, color, style = line)
            drawPath(path { m(0.3f, 0.22f); c(0.12f, 0.22f, 0.12f, 0.44f, 0.32f, 0.46f) }, color, style = line)
            drawPath(path { m(0.7f, 0.22f); c(0.88f, 0.22f, 0.88f, 0.44f, 0.68f, 0.46f) }, color, style = line)
            drawLine(color, p(0.5f, 0.6f), p(0.5f, 0.78f), w, StrokeCap.Round)
            drawLine(color, p(0.32f, 0.86f), p(0.68f, 0.86f), w, StrokeCap.Round)
        }
        Glyph.Leaf -> {
            drawPath(path { m(0.18f, 0.82f); c(0.14f, 0.4f, 0.4f, 0.16f, 0.84f, 0.16f); c(0.84f, 0.6f, 0.6f, 0.86f, 0.18f, 0.82f); close() }, color, style = line)
            drawLine(color, p(0.18f, 0.82f), p(0.62f, 0.38f), w, StrokeCap.Round)
        }
        Glyph.Calendar -> {
            drawRoundRect(color, topLeft = p(0.16f, 0.22f), size = Size(0.68f * s, 0.62f * s), cornerRadius = CornerRadius(0.12f * s), style = line)
            drawLine(color, p(0.16f, 0.4f), p(0.84f, 0.4f), w, StrokeCap.Round)
            drawLine(color, p(0.34f, 0.12f), p(0.34f, 0.28f), w, StrokeCap.Round)
            drawLine(color, p(0.66f, 0.12f), p(0.66f, 0.28f), w, StrokeCap.Round)
            drawCircle(color, radius = 0.045f * s, center = p(0.36f, 0.58f))
            drawCircle(color, radius = 0.045f * s, center = p(0.5f, 0.58f))
            drawCircle(color, radius = 0.045f * s, center = p(0.64f, 0.58f))
            drawCircle(color, radius = 0.045f * s, center = p(0.36f, 0.72f))
            drawCircle(color, radius = 0.045f * s, center = p(0.5f, 0.72f))
        }
        Glyph.People -> {
            drawCircle(color, radius = 0.13f * s, center = p(0.38f, 0.34f), style = line)
            drawPath(path { m(0.1f, 0.84f); c(0.12f, 0.64f, 0.24f, 0.56f, 0.38f, 0.56f); c(0.52f, 0.56f, 0.64f, 0.64f, 0.66f, 0.84f) }, color, style = line)
            drawPath(path { m(0.62f, 0.22f); c(0.72f, 0.2f, 0.8f, 0.28f, 0.8f, 0.36f); c(0.8f, 0.44f, 0.74f, 0.5f, 0.66f, 0.5f) }, color, style = line)
            drawPath(path { m(0.72f, 0.58f); c(0.82f, 0.62f, 0.88f, 0.7f, 0.9f, 0.84f) }, color, style = line)
        }
        Glyph.Chat -> {
            drawPath(
                path {
                    m(0.5f, 0.16f); c(0.72f, 0.16f, 0.88f, 0.3f, 0.88f, 0.48f); c(0.88f, 0.66f, 0.72f, 0.8f, 0.5f, 0.8f)
                    c(0.44f, 0.8f, 0.38f, 0.79f, 0.33f, 0.77f); l(0.16f, 0.86f); l(0.2f, 0.7f)
                    c(0.15f, 0.64f, 0.12f, 0.56f, 0.12f, 0.48f); c(0.12f, 0.3f, 0.28f, 0.16f, 0.5f, 0.16f); close()
                },
                color,
                style = line,
            )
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
        Glyph.Pin -> {
            drawPath(path { m(0.5f, 0.88f); c(0.36f, 0.72f, 0.22f, 0.56f, 0.22f, 0.4f); c(0.22f, 0.24f, 0.34f, 0.12f, 0.5f, 0.12f); c(0.66f, 0.12f, 0.78f, 0.24f, 0.78f, 0.4f); c(0.78f, 0.56f, 0.64f, 0.72f, 0.5f, 0.88f); close() }, color, style = line)
            drawCircle(color, radius = 0.09f * s, center = p(0.5f, 0.4f), style = line)
        }
        Glyph.More -> {
            drawCircle(color, radius = 0.07f * s, center = p(0.24f, 0.5f))
            drawCircle(color, radius = 0.07f * s, center = p(0.5f, 0.5f))
            drawCircle(color, radius = 0.07f * s, center = p(0.76f, 0.5f))
        }
        Glyph.Flag -> {
            drawLine(color, p(0.24f, 0.12f), p(0.24f, 0.88f), w, StrokeCap.Round)
            drawPath(path { m(0.24f, 0.16f); c(0.42f, 0.1f, 0.56f, 0.26f, 0.78f, 0.18f); l(0.78f, 0.56f); c(0.56f, 0.64f, 0.42f, 0.48f, 0.24f, 0.54f) }, color, style = line)
        }
    }
}
