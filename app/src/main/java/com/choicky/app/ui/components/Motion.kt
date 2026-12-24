package com.choicky.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.ui.theme.LocalFonts
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

// ------------------------------------------------------------------ easing

/** Fast out, long soft landing: for things arriving. */
val Emphasized: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

/** Even on both ends: for things moving across the screen. */
val Glide: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** Lands a touch past where it's going, then settles: the shadow ring casting out. */
private val Overshoot = Easing { x -> 1f + 2.2f * (x - 1f) * (x - 1f) * (x - 1f) + 1.2f * (x - 1f) * (x - 1f) }

private val DrawIn: Easing = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)

// ------------------------------------------------------------------ the opening animation

/**
 * How far the opening animation has got, so the screens beneath can arrive as it hands over
 * to them. Without one provided, there's no intro and everything arrives straight away.
 */
@Stable
class IntroState(played: Boolean) {
    /** The screens beneath may start arriving: the intro is handing over, or isn't playing. */
    var open by mutableStateOf(played)

    /** The intro has gone. */
    var done by mutableStateOf(played)

    /** What's beneath has settled (the session has loaded), so the intro can hand over to it. */
    var ready by mutableStateOf(true)

    /** The first screen is the welcome screen, so the mark and name have somewhere to go. */
    var toWelcome by mutableStateOf(false)

    /** Where the welcome screen's mark and name sit, so the intro can hand its own to them. */
    var markAt by mutableStateOf<Rect?>(null)
    var nameAt by mutableStateOf<Rect?>(null)
}

val LocalIntro = staticCompositionLocalOf { IntroState(played = true) }

/** Plays once per launch: not again on rotation, or when the app comes back from the background. */
@Composable
fun rememberIntro(): IntroState {
    var played by rememberSaveable { mutableStateOf(false) }
    val state = remember { IntroState(played) }
    LaunchedEffect(state.done) { if (state.done) played = true }
    return state
}

// The timeline, in milliseconds.
private const val HOLD = 820f

private const val END = 1120f

private const val WAIT_MS = 3500L

/**
 * The opening, in under a second: the lit ring draws itself, its shadow casts out from behind it,
 * the overlap fills with light and the name comes up. Then it hands over: on the welcome screen
 * the mark and name glide into their places there; into the app, they fade as it appears beneath.
 * It waits while the session loads, so it doubles as the loading screen. A tap skips it.
 *
 * Everything that moves is read while drawing, so a frame of this never rebuilds anything.
 */
@Composable
fun Intro(state: IntroState) {
    if (state.done) return
    val t = remember { Animatable(0f) }
    var skip by remember { mutableStateOf(false) }
    LaunchedEffect(skip) {
        if (skip && t.value < HOLD) t.snapTo(HOLD)
        if (t.value < HOLD) t.animateTo(HOLD, tween((HOLD - t.value).toInt(), easing = LinearEasing))
        if (!state.open && !skip) withTimeoutOrNull(WAIT_MS) { snapshotFlow { state.ready }.first { it } }
        state.open = true
        t.animateTo(END, tween((END - t.value).toInt().coerceAtLeast(1), easing = LinearEasing))
        state.done = true
    }
    fun leaving() = seg(t.value, HOLD, END, Glide)
    var home by remember { mutableStateOf<Rect?>(null) }
    var nameHome by remember { mutableStateOf<Rect?>(null) }

    Box(
        Modifier.fillMaxSize()
            .clearAndSetSemantics { }
            .then(if (!state.open) Modifier.pointerInput(Unit) { detectTapGestures(onTap = { skip = true }) } else Modifier)
            .drawBehind { drawRect(Palette.Bg, alpha = 1f - leaving()) },
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.padding(bottom = 120.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(
                Modifier
                    .onGloballyPositioned { home = it.boundsInRoot() }
                    .graphicsLayer {
                        val e = leaving()
                        val from = home
                        val to = if (state.toWelcome) state.markAt else null
                        if (to != null && from != null) {
                            translationX = (to.center.x - from.center.x) * e
                            translationY = (to.center.y - from.center.y) * e
                        } else alpha = 1f - e
                    }
                    .size(INTRO_MARK, INTRO_MARK * MARK_ASPECT),
            ) {
                val now = t.value
                val cast = Overshoot.transform(seg(now, 260f, 640f, LinearEasing))
                drawMark(
                    cast = cast,
                    ring = seg(now, 0f, 420f, DrawIn),
                    shadow = (cast * 1.6f).coerceIn(0f, 1f),
                    lens = seg(now, 500f, 720f),
                    glow = seg(now, 100f, 480f),
                    merge = seg(now, 480f, 760f),
                )
            }
            Box(Modifier.size(18.dp))
            Wordmark(
                Modifier
                    .onGloballyPositioned { nameHome = it.boundsInRoot() }
                    .graphicsLayer {
                        val e = leaving()
                        val rise = seg(t.value, 420f, 780f, Emphasized)
                        val from = nameHome
                        val to = if (state.toWelcome) state.nameAt else null
                        translationY = (1f - rise) * 10.dp.toPx()
                        if (to != null && from != null) {
                            alpha = rise
                            translationX = (to.center.x - from.center.x) * e
                            translationY += (to.center.y - from.center.y) * e
                        } else alpha = rise * (1f - e)
                    },
            )
        }
    }
}

/** The mark's size in the opening, and on the welcome screen it hands over to. */
val INTRO_MARK = 112.dp

/**
 * The glowing mark, as the website and the film have it: the lit ring glowing, the shadow ring
 * going soft where it merges into it. [cast] slides the shadow out (0 hidden, 1 in place).
 */
@Composable
fun GlowMark(width: Dp, modifier: Modifier = Modifier, cast: Float = 1f) {
    Canvas(modifier.size(width, width * MARK_ASPECT)) {
        drawMark(cast = cast, shadow = (cast * 1.6f).coerceIn(0f, 1f), lens = cast, glow = 1f, merge = ((cast - 0.5f) * 2f).coerceIn(0f, 1f))
    }
}

internal fun seg(t: Float, a: Float, b: Float, ease: Easing = FastOutSlowInEasing): Float = ease.transform(((t - a) / (b - a)).coerceIn(0f, 1f))

/**
 * For the dock, which stays put across screens: it comes up with the app after the opening, and
 * otherwise is simply there.
 */
@Composable
fun Modifier.afterIntro(): Modifier {
    val intro = LocalIntro.current
    val p = remember { Animatable(if (intro.open) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (p.value >= 1f) return@LaunchedEffect
        snapshotFlow { intro.open }.first { it }
        p.animateTo(1f, tween(240))
    }
    return graphicsLayer { alpha = p.value }
}

/** The name, in the one place the serif is kept: as the website and the logo's film write it. */
@Composable
fun Wordmark(modifier: Modifier = Modifier) {
    Text("Choicky", style = Ty.largeTitle.copy(fontFamily = LocalFonts.current.display, fontWeight = FontWeight.Normal, fontSize = 56.sp, lineHeight = 60.sp), color = Palette.Label, modifier = modifier)
}

/** Swells and settles when it's switched [on]. Still, when it was on already. */
@Composable
fun Modifier.pop(on: Boolean, by: Float = 0.07f): Modifier {
    val p = remember { Animatable(1f) }
    val was = remember { booleanArrayOf(on) }
    LaunchedEffect(on) {
        if (on && !was[0]) {
            p.snapTo(0f)
            p.animateTo(1f, tween(300, easing = LinearEasing))
        }
        was[0] = on
    }
    return graphicsLayer {
        val s = 1f + by * sin(p.value * PI.toFloat())
        scaleX = s
        scaleY = s
    }
}

/** Lights up for a moment when [now] comes true in front of you: the place, once you're let in. [new] is for something that wasn't there at all until then. */
@Composable
fun Modifier.glint(now: Boolean, new: Boolean = false, color: Color = LocalLight.current): Modifier {
    val p = remember { Animatable(0f) }
    val was = remember { booleanArrayOf(now && !new) }
    LaunchedEffect(now) {
        if (now && !was[0]) {
            p.snapTo(1f)
            p.animateTo(0f, tween(1100, easing = FastOutSlowInEasing))
        }
        was[0] = now
    }
    return drawBehind { if (p.value > 0f) drawRect(color, alpha = 0.32f * p.value) }
}

/** What's in it comes in from the side it lives on: [from] is -1 for the left, 1 for the right, 0 for not at all. */
@Composable
fun FromSide(from: Int, content: @Composable () -> Unit) {
    val p = remember { Animatable(if (from == 0) 0f else 1f) }
    LaunchedEffect(Unit) { p.animateTo(0f, tween(240, easing = Emphasized)) }
    Box(Modifier.fillMaxSize().graphicsLayer { translationX = from * 28.dp.toPx() * p.value; alpha = 1f - 0.4f * p.value }) { content() }
}
