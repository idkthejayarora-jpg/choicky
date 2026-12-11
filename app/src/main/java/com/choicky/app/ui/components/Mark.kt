package com.choicky.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min

/**
 * The logo: two rings. The right one is lit, brightest on its right where the
 * light comes from; the left one is its shadow; where they overlap, the light
 * comes through. Flat, the way brand/make.js draws the logo: radius 25, centres
 * 26 apart, a line of 3, in an 82 x 56 box. (The glowing version is for the film
 * and the website.)
 *
 * [cast] slides the shadow out from behind the lit ring: 0 hidden, 1 in place.
 */
@Composable
fun Mark(width: Dp, modifier: Modifier = Modifier, cast: Float = 1f) {
    Canvas(modifier.size(width, width * (BOX_H / BOX_W))) { drawMark(cast = cast) }
}

/**
 * Draws the mark filling this scope, as [Mark] does; the opening animation draws it in stages.
 * [ring] is how much of the lit ring is drawn, growing both ways from its brightest point on the
 * right; [shadow] is the shadow ring's opacity; [lens] how full the lens is. [glow] gives the
 * lit ring the soft light the film and website have, and [merge] draws the shadow ring as they
 * do: plain where it stands alone, out of focus where it passes inside the lit ring and merges
 * into its light (0 for both is the flat logo).
 */
internal fun DrawScope.drawMark(
    cast: Float = 1f,
    ring: Float = 1f,
    shadow: Float = 1f,
    lens: Float = 1f,
    glow: Float = 0f,
    merge: Float = 0f,
) {
    val unit = min(size.width / BOX_W, size.height / BOX_H)
    val r = R * unit
    val line = LINE * unit
    val lit = Offset(center.x + D / 2 * unit, center.y)
    val back = Offset(lit.x - D * unit * cast, center.y)
    val litBrush = Brush.horizontalGradient(0f to Deep, 0.55f to Amber, 0.86f to Gold, 1f to Hot, startX = lit.x - r, endX = lit.x + r)
    val litDisc = Path().apply { addOval(Rect(lit, r)) }

    if (lens > 0f && cast > 0f) {
        val path = Path().apply { op(litDisc, Path().apply { addOval(Rect(back, r)) }, PathOperation.Intersect) }
        drawPath(path, Amber, alpha = (0.24f * cast * lens).coerceIn(0f, 1f))
    }
    val a = shadow.coerceIn(0f, 1f)
    if (a > 0f) {
        val m = merge.coerceIn(0f, 1f)
        if (m <= 0f) {
            drawCircle(Ember, r, back, alpha = a, style = Stroke(line))
        } else {
            // Plain outside the lit ring; inside it, crisp fading to soft as [merge] comes up.
            // The switch is under the lit ring's line, so it doesn't show.
            clipPath(litDisc, ClipOp.Difference) { drawCircle(Ember, r, back, alpha = a, style = Stroke(line)) }
            clipPath(litDisc) {
                if (m < 1f) drawCircle(Ember, r, back, alpha = a * (1f - m), style = Stroke(line))
                softRing(back, r, line * 1.2f, line * 0.55f, Deep, 0.9f * a * m)
            }
        }
    }
    if (ring > 0f) {
        val g = (glow * ring).coerceIn(0f, 1f)
        if (g > 0f) {
            // The glow: a soft halo round the lit ring, strongest on its bright side
            val bounds = Rect(lit, r * 1.6f)
            drawContext.canvas.saveLayer(bounds, Paint())
            softRing(lit, r, line * 1.5f, line * 1.1f, Gold, 0.95f * g)
            drawRect(
                Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.18f), 0.6f to Color.Black.copy(alpha = 0.45f), 1f to Color.Black, startX = lit.x - r, endX = lit.x + r),
                bounds.topLeft, bounds.size, blendMode = BlendMode.DstIn,
            )
            drawContext.canvas.restore()
        }
        if (ring >= 1f) {
            drawCircle(litBrush, r, lit, style = Stroke(line))
        } else {
            ringArc(litBrush, lit, r, ring, Stroke(line, cap = StrokeCap.Round), 1f)
        }
    }
}

/**
 * A ring out of focus: a line [width] wide blurred by [sigma], drawn as a radial gradient so it
 * looks the same on every Android version (a blur effect needs Android 12).
 */
private fun DrawScope.softRing(c: Offset, r: Float, width: Float, sigma: Float, color: Color, alpha: Float) {
    val reach = width / 2f + 3f * sigma
    val outer = r + reach
    val inner = (r - reach).coerceAtLeast(0f)
    val n = 18
    val stops = Array(n + 1) { i ->
        val d = inner + (outer - inner) * i / n
        (d / outer) to color.copy(alpha = (alpha * cover(d - r, width, sigma)).coerceIn(0f, 1f))
    }
    drawCircle(Brush.radialGradient(*stops, center = c, radius = outer), outer, c)
}

/** How much of a line [width] wide, blurred by [sigma], covers a point [x] from its middle. */
private fun cover(x: Float, width: Float, sigma: Float): Float {
    val k = 1f / (sigma * 1.41421356f)
    return 0.5f * (erf((x + width / 2f) * k) - erf((x - width / 2f) * k))
}

/** The error function, to about 1e-7 (Abramowitz and Stegun 7.1.26). */
private fun erf(x: Float): Float {
    val t = 1f / (1f + 0.3275911f * abs(x))
    val y = 1f - ((((1.061405429f * t - 1.453152027f) * t + 1.421413741f) * t - 0.284496736f) * t + 0.254829592f) * t * exp(-x * x)
    return if (x >= 0f) y else -y
}

private fun DrawScope.ringArc(brush: Brush, c: Offset, r: Float, part: Float, stroke: Stroke, alpha: Float) {
    val sweep = 360f * part.coerceIn(0f, 1f)
    drawArc(brush, -sweep / 2f, sweep, false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), alpha, stroke)
}

/** Height over width of the mark's box. */
const val MARK_ASPECT = 56f / 82f

private const val R = 25f
private const val D = 26f
private const val LINE = 3f
private const val BOX_W = 82f
private const val BOX_H = 56f

// The light in the mark: soft peach and cream, hot at its brightest
internal val Hot = Color(0xFFFFF4E8)
internal val Gold = Color(0xFFF7DCC0)
internal val Amber = Color(0xFFEBC7A3)
internal val Deep = Color(0xFFD2AC87)
private val Ember = Color(0xFFB8987A)
