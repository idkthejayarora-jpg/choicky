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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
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
    Canvas(modifier.size(width, width * (BOX_H / BOX_W))) {
        val unit = min(size.width / BOX_W, size.height / BOX_H)
        val r = R * unit
        val line = Stroke(LINE * unit)
        val lit = Offset(center.x + D / 2 * unit, center.y)
        val shadow = Offset(lit.x - D * unit * cast, center.y)

        val lens = Path().apply {
            op(Path().apply { addOval(Rect(lit, r)) }, Path().apply { addOval(Rect(shadow, r)) }, PathOperation.Intersect)
        }
        drawPath(lens, Amber, alpha = 0.24f * cast)
        drawCircle(Ember, r, shadow, style = line)
        drawCircle(
            Brush.horizontalGradient(0f to Deep, 0.55f to Amber, 0.86f to Gold, 1f to Hot, startX = lit.x - r, endX = lit.x + r),
            r, lit, style = line,
        )
    }
}

private const val R = 25f
private const val D = 26f
private const val LINE = 3f
private const val BOX_W = 82f
private const val BOX_H = 56f

// The light in the mark: soft peach and cream, hot at its brightest
private val Hot = Color(0xFFFFF4E8)
private val Gold = Color(0xFFF7DCC0)
private val Amber = Color(0xFFEBC7A3)
private val Deep = Color(0xFFD2AC87)
private val Ember = Color(0xFFB8987A)
