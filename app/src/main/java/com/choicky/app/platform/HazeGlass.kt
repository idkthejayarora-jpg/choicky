package com.choicky.app.platform

import android.os.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.choicky.app.ui.components.GlassBackdrop
import com.choicky.app.ui.theme.Palette
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource

/**
 * Real backdrop blur via Haze (RenderEffect, Android 12+). On older phones
 * [blurs] is false and the glass falls back to a denser solid tint, so it
 * never looks broken, just less frosted.
 */
class HazeGlass(private val state: HazeState) : GlassBackdrop {
    override val blurs: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    override fun Modifier.layer(z: Float): Modifier = if (blurs) hazeSource(state, zIndex = z) else this

    override fun Modifier.frost(tint: Color, radius: Dp): Modifier =
        if (!blurs) {
            this
        } else {
            hazeEffect(
                state,
                HazeStyle(
                    backgroundColor = Palette.Base,
                    tint = HazeTint(tint),
                    blurRadius = radius,
                    noiseFactor = 0.06f,
                ),
            ) {
                // Blur at half resolution: indistinguishable at these radii, a quarter of the pixels.
                inputScale = HazeInputScale.Fixed(0.5f)
            }
        }
}
