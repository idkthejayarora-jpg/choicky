package com.choicky.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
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
private const val HOLD = 1560f
private const val END = 2160f
private const val WAIT_MS = 3500L

/**
 * The opening: on black, the lit ring draws itself in light from its brightest point, its shadow
 * casts out from behind it and goes soft where it merges into the lit ring, and the overlap
 * fills with light. The name rises under it. Then it hands over: on the welcome screen the mark
 * and the name glide into their places there; into the app, the mark opens up and the app
 * arrives beneath it. It waits (breathing) while the session loads, so it doubles as the
 * loading screen. A tap skips to the hand-over.
 */
@Composable
fun Intro(state: IntroState) {
    if (state.done) return
    val t = remember { Animatable(0f) }
    var skip by remember { mutableStateOf(false) }
    val breathing = rememberInfiniteTransition(label = "intro")
    val pulse by breathing.animateFloat(0f, 1f, infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse")

    LaunchedEffect(skip) {
        if (skip && t.value < HOLD) t.snapTo(HOLD)
        if (t.value < HOLD) t.animateTo(HOLD, tween((HOLD - t.value).toInt(), easing = LinearEasing))
        if (!state.open && !skip) withTimeoutOrNull(WAIT_MS) { snapshotFlow { state.ready }.first { it } }
        state.open = true
        t.animateTo(END, tween((END - t.value).toInt().coerceAtLeast(1), easing = LinearEasing))
        state.done = true
    }

    val now = t.value
    val e = seg(now, HOLD, END, Glide)
    val warm = seg(now, 120f, 1400f)
    var home by remember { mutableStateOf<Rect?>(null) }
    var nameHome by remember { mutableStateOf<Rect?>(null) }
    val markTo = if (state.toWelcome) state.markAt else null
    val nameTo = if (state.toWelcome) state.nameAt else null

    Box(
        Modifier.fillMaxSize()
            .clearAndSetSemantics { }
            .then(if (!state.open) Modifier.pointerInput(Unit) { detectTapGestures(onTap = { skip = true }) } else Modifier)
            .drawBehind {
                // The room: black, warming as the light comes up, then gone to show the app
                val a = 1f - e
                drawRect(Palette.Bg, alpha = a)
                val m = size.maxDimension
                val w = warm * a
                drawRect(Brush.radialGradient(listOf(Color(0x3DCDB69A).copy(alpha = 0.24f * w), Color(0x149A8068).copy(alpha = 0.08f * w), Color.Transparent), center = Offset(size.width * 0.95f, -size.height * 0.04f), radius = m * 0.62f))
                drawRect(Brush.radialGradient(listOf(Color(0x33655447).copy(alpha = 0.2f * w), Color.Transparent), center = Offset(size.width * 0.02f, size.height * 0.9f), radius = m * 0.55f))
                drawRect(Brush.radialGradient(listOf(Color(0x22D2AC87).copy(alpha = 0.13f * w), Color.Transparent), center = Offset(size.width * 1.02f, size.height * 1.0f), radius = m * 0.38f))
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.padding(bottom = 120.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val ring = seg(now, 60f, 780f, DrawIn)
            val cast = Overshoot.transform(seg(now, 560f, 1200f, LinearEasing))
            // While it waits for the session, the lit ring's light breathes
            val hold = if (now >= HOLD) pulse else 0f
            Box(
                Modifier
                    .onGloballyPositioned { home = it.boundsInRoot() }
                    .graphicsLayer {
                        val from = home
                        if (markTo != null && from != null) {
                            translationX = (markTo.center.x - from.center.x) * e
                            translationY = (markTo.center.y - from.center.y) * e
                            val s = 1f + (markTo.width / from.width - 1f) * e
                            scaleX = s
                            scaleY = s
                        } else {
                            val s = 1f + 0.4f * e * e
                            scaleX = s
                            scaleY = s
                            alpha = (1f - e * 1.6f).coerceAtLeast(0f)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                // The mark's light on the room behind it, as on the welcome screen
                Box(
                    Modifier.size(260.dp).graphicsLayer { alpha = (seg(now, 900f, 1500f) * (if (markTo != null) 1f - e else 1f)) }
                        .background(Brush.radialGradient(listOf(Palette.Glow.copy(alpha = 0.22f), Palette.Clay.copy(alpha = 0.06f), Color.Transparent))),
                )
                Canvas(Modifier.size(INTRO_MARK, INTRO_MARK * MARK_ASPECT)) {
                    drawMark(
                        cast = cast,
                        ring = ring,
                        shadow = (cast * 1.6f).coerceIn(0f, 1f),
                        lens = seg(now, 980f, 1380f),
                        glow = seg(now, 200f, 950f) * (1f - 0.18f * hold),
                        merge = seg(now, 950f, 1450f),
                    )
                    // The light's leading edges, travelling round the ring as it draws
                    if (ring > 0f && ring < 1f) {
                        val unit = min(size.width / 82f, size.height / 56f)
                        val r = 25f * unit
                        val lit = Offset(center.x + 13f * unit, center.y)
                        val fade = min(1f, (1f - ring) * 6f)
                        for (sign in listOf(-1f, 1f)) {
                            val a = sign * PI.toFloat() * ring
                            val at = Offset(lit.x + r * cos(a), lit.y + r * sin(a))
                            drawCircle(Brush.radialGradient(listOf(Hot.copy(alpha = 0.7f * fade), Color.Transparent), center = at, radius = 9f * unit), 9f * unit, at)
                            drawCircle(Hot, 1.6f * unit, at, alpha = fade)
                        }
                    }
                }
            }
            Box(Modifier.size(18.dp))
            val rise = seg(now, 1080f, 1560f, Emphasized)
            Text(
                "Choicky",
                style = Ty.largeTitle.copy(fontSize = 58.sp, lineHeight = 60.sp),
                color = Palette.Label,
                modifier = Modifier
                    .onGloballyPositioned { nameHome = it.boundsInRoot() }
                    .graphicsLayer {
                        val from = nameHome
                        if (nameTo != null && from != null) {
                            alpha = rise
                            translationX = (nameTo.center.x - from.center.x) * e
                            translationY = (1f - rise) * 20.dp.toPx() + (nameTo.center.y - from.center.y) * e
                        } else {
                            alpha = rise * (1f - e * 1.6f).coerceAtLeast(0f)
                            translationY = (1f - rise) * 20.dp.toPx() - 14.dp.toPx() * e
                        }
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

// ------------------------------------------------------------------ arriving

/** When the screen these things are on came up (System.nanoTime), or 0 for "just now". */
val LocalArrival = staticCompositionLocalOf { 0L }

/** Marks a screen's arrival, so things on it arrive once, not again as they scroll back into view. */
@Composable
fun Arrival(content: @Composable () -> Unit) {
    val at = remember { System.nanoTime() }
    CompositionLocalProvider(LocalArrival provides at, content = content)
}

/**
 * Arrives on screen: rises a little and fades in, [index] beats after the first thing, once the
 * intro has handed over. Only while its screen is new: scrolled into view later, it's just there.
 */
@Composable
fun Modifier.arrive(index: Int = 0, distance: Dp = 18.dp): Modifier {
    val intro = LocalIntro.current
    val since = LocalArrival.current
    val p = remember {
        val fresh = since == 0L || System.nanoTime() - since < 650_000_000L
        Animatable(if (fresh && index < 12) 0f else 1f)
    }
    LaunchedEffect(Unit) {
        if (p.value >= 1f) return@LaunchedEffect
        snapshotFlow { intro.open }.first { it }
        p.animateTo(1f, tween(560, delayMillis = 45 * index.coerceIn(0, 10), easing = Emphasized))
    }
    return graphicsLayer {
        alpha = p.value
        translationY = (1f - p.value) * distance.toPx()
    }
}

/**
 * For the things that stay put across screens (the dock): they arrive with the app after the
 * opening animation, and otherwise are simply there.
 */
@Composable
fun Modifier.afterIntro(distance: Dp = 40.dp): Modifier {
    val intro = LocalIntro.current
    val p = remember { Animatable(if (intro.open) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (p.value >= 1f) return@LaunchedEffect
        snapshotFlow { intro.open }.first { it }
        p.animateTo(1f, tween(640, delayMillis = 180, easing = Emphasized))
    }
    return graphicsLayer {
        alpha = p.value
        translationY = (1f - p.value) * distance.toPx()
    }
}

// ------------------------------------------------------------------ choosing

/**
 * A surface that lights up when it's chosen: [color] floods out from its middle over [base],
 * with a small pop. Clips to [shape].
 */
@Composable
fun Modifier.lit(on: Boolean, shape: Shape, base: Color, color: Color = Palette.Accent): Modifier {
    val f by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.9f, stiffness = 340f), label = "lit")
    return graphicsLayer {
        val k = f.coerceIn(0f, 1f)
        val s = 1f + 0.12f * k * (1f - k)
        scaleX = s
        scaleY = s
    }
        .clip(shape)
        .background(base)
        .drawBehind {
            val k = f.coerceIn(0f, 1f)
            if (k > 0.002f) {
                val reach = sqrt(size.width * size.width + size.height * size.height) / 2f
                drawCircle(color, reach * k, center, alpha = (0.4f + 0.6f * k).coerceIn(0f, 1f))
            }
        }
}
