package com.choicky.app.ui.screens

import androidx.compose.animation.core.Animatable
import kotlin.math.sin
import kotlin.math.cos
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.height
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.choicky.app.ui.components.Button
import com.choicky.app.ui.components.ButtonStyle
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.LocalInsets
import com.choicky.app.ui.components.Photo
import com.choicky.app.ui.components.tap
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import com.choicky.core.social.MatchSummary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val FACE = 136.dp

/** "You both like pottery and bouldering." from what the two of you share. */
fun sharedLine(name: String, shared: List<String>): String {
    val names = shared.take(3).map { hobbyName(it).lowercase() }
    return when (names.size) {
        0 -> "You and $name liked each other."
        1 -> "You and $name both like ${names[0]}."
        2 -> "You and $name both like ${names[0]} and ${names[1]}."
        else -> "You and $name both like ${names[0]}, ${names[1]} and ${names[2]}."
    }
}

/**
 * The match moment, told with the logo: your two photos glide in as its two rings, theirs the
 * lit ring and yours its shadow. The rings draw themselves round you both, the overlap between
 * them fills with light (with a tap you can feel), sparks drift out of it, and the words rise.
 */
@Composable
fun MatchCelebration(match: MatchSummary, myPhoto: String?, onMessage: () -> Unit, onDismiss: () -> Unit) {
    val insets = LocalInsets.current
    val haptics = LocalHapticFeedback.current
    val scrim = remember(match.id) { Animatable(0f) }
    val faces = remember(match.id) { Animatable(0f) }
    val rings = remember(match.id) { Animatable(0f) }
    val lens = remember(match.id) { Animatable(0f) }
    val sparks = remember(match.id) { Animatable(0f) }
    val words = remember(match.id) { Animatable(0f) }
    val actions = remember(match.id) { Animatable(0f) }
    val breathe = rememberInfiniteTransition(label = "breathe")
    val glow by breathe.animateFloat(0.75f, 1f, infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow")

    LaunchedEffect(match.id) {
        launch { scrim.animateTo(1f, tween(320)) }
        launch { faces.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 140f)) }
        launch {
            delay(380)
            rings.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
        }
        launch {
            delay(980)
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            launch { sparks.animateTo(1f, tween(1500, easing = LinearOutSlowInEasing)) }
            lens.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
        }
        launch {
            delay(1080)
            words.animateTo(1f, tween(460, easing = FastOutSlowInEasing))
        }
        launch {
            delay(1400)
            actions.animateTo(1f, tween(360))
        }
    }

    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = scrim.value }
            .background(Brush.radialGradient(listOf(Color(0xFF2A221C), Color(0xFF0E0C0B), Color.Black), radius = 1400f))
            .tap { },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(horizontal = 24.dp).padding(top = insets.top, bottom = insets.bottom),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth().height(FACE * 1.7f), contentAlignment = Alignment.Center) {
                val spread = FACE * 0.38f
                val t = faces.value
                Canvas(Modifier.fillMaxSize()) {
                    val r = FACE.toPx() / 2f + 7.dp.toPx()
                    val dx = spread.toPx()
                    val mine = Offset(center.x - dx, center.y)
                    val theirs = Offset(center.x + dx, center.y)
                    val w = 2.6.dp.toPx()
                    // The light in the overlap, and a soft bloom behind it
                    if (lens.value > 0f) {
                        val a = Path().apply { addOval(Rect(mine, r)) }
                        val b = Path().apply { addOval(Rect(theirs, r)) }
                        val overlap = Path().apply { op(a, b, PathOperation.Intersect) }
                        drawCircle(
                            Brush.radialGradient(listOf(Palette.Glow.copy(alpha = 0.35f * lens.value * glow), Color.Transparent), center = center, radius = r * 2.4f),
                            radius = r * 2.4f, center = center,
                        )
                        drawPath(
                            overlap,
                            Brush.horizontalGradient(
                                listOf(Palette.Clay.copy(alpha = 0.15f * lens.value), Palette.Peach.copy(alpha = 0.75f * lens.value), Palette.Glow.copy(alpha = 0.9f * lens.value * glow)),
                                startX = theirs.x - r, endX = mine.x + r,
                            ),
                        )
                    }
                    // The rings, drawn round you both: yours the shadow, theirs lit and glowing
                    val sweep = 360f * rings.value
                    if (sweep > 0f) {
                        drawArc(Palette.Clay.copy(alpha = 0.85f), 180f, -sweep, false, topLeft = Offset(mine.x - r, mine.y - r), size = Size(r * 2, r * 2), style = Stroke(w * 0.9f))
                        repeat(3) { k ->
                            drawArc(
                                Palette.Glow.copy(alpha = (0.10f - k * 0.03f) * glow),
                                0f, sweep, false, topLeft = Offset(theirs.x - r, theirs.y - r), size = Size(r * 2, r * 2), style = Stroke(w * (3.2f + k * 2.4f)),
                            )
                        }
                        drawArc(
                            Brush.horizontalGradient(listOf(Palette.Clay, Palette.Peach, Palette.Glow, Color(0xFFFFF4E8)), startX = theirs.x - r, endX = theirs.x + r),
                            0f, sweep, false, topLeft = Offset(theirs.x - r, theirs.y - r), size = Size(r * 2, r * 2), style = Stroke(w),
                        )
                    }
                    // Sparks drifting out of the overlap
                    val p = sparks.value
                    if (p > 0f && p < 1f) {
                        SPARKS.forEach { (angle, speed, size) ->
                            val d = r * (0.2f + speed * 1.9f * p)
                            val o = Offset(center.x + cos(angle) * d, center.y + sin(angle) * d * 0.8f)
                            drawCircle(Palette.Glow.copy(alpha = (1f - p) * 0.9f), size.dp.toPx() * (1f - p * 0.5f), o)
                        }
                    }
                }
                Face(
                    myPhoto,
                    Modifier.offset(x = -spread).graphicsLayer {
                        translationX = -(1f - t) * size.width * 2.4f
                        rotationZ = -10f * (1f - t)
                    },
                )
                Face(
                    match.other.photos.firstOrNull(),
                    Modifier.offset(x = spread).graphicsLayer {
                        translationX = (1f - t) * size.width * 2.4f
                        rotationZ = 10f * (1f - t)
                    },
                )
                // Where the two photos overlap, light comes through: a warm veil over both faces.
                Canvas(Modifier.fillMaxSize()) {
                    if (lens.value > 0f) {
                        val r = FACE.toPx() / 2f
                        val dx = spread.toPx()
                        val mine = Offset(center.x - dx, center.y)
                        val theirs = Offset(center.x + dx, center.y)
                        val overlap = Path().apply {
                            op(Path().apply { addOval(Rect(mine, r)) }, Path().apply { addOval(Rect(theirs, r)) }, PathOperation.Intersect)
                        }
                        drawPath(
                            overlap,
                            Brush.horizontalGradient(
                                listOf(Palette.Clay.copy(alpha = 0.08f * lens.value), Palette.Peach.copy(alpha = 0.42f * lens.value), Palette.Glow.copy(alpha = 0.7f * lens.value * glow)),
                                startX = theirs.x - r, endX = mine.x + r,
                            ),
                            blendMode = BlendMode.Screen,
                        )
                    }
                }
            }
            Gap(26.dp)
            Column(
                Modifier.graphicsLayer {
                    alpha = words.value
                    translationY = (1f - words.value) * 22.dp.toPx()
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("It's a match", style = Ty.largeTitle.copy(fontStyle = FontStyle.Italic, fontSize = 52.sp, lineHeight = 54.sp), color = Palette.Glow)
                Gap(10.dp)
                Text(
                    match.other.metAt?.let { "You and ${match.other.name} met at $it." } ?: sharedLine(match.other.name, match.other.sharedHobbies),
                    style = Ty.body,
                    color = Palette.Label2,
                    textAlign = TextAlign.Center,
                )
            }
            Gap(40.dp)
            Column(Modifier.fillMaxWidth().graphicsLayer { alpha = actions.value; translationY = (1f - actions.value) * 12.dp.toPx() }) {
                Button("Send a message", Modifier.fillMaxWidth(), onClick = onMessage)
                Gap(10.dp)
                Button("Keep swiping", Modifier.fillMaxWidth(), style = ButtonStyle.Gray, onClick = onDismiss)
            }
        }
    }
}

/** Where each spark goes: angle (radians), speed, size (dp). Fixed, so every match looks the same. */
private val SPARKS = List(22) { i ->
    val a = i * 2.39996f // the golden angle spreads them evenly
    Triple(a, 0.45f + ((i * 37) % 11) / 11f * 0.55f, 1.6f + ((i * 13) % 5) * 0.55f)
}

@Composable
private fun Face(photo: String?, modifier: Modifier) {
    Box(modifier.size(FACE).clip(CircleShape).background(Palette.Surface2).border(3.dp, Color.Black, CircleShape)) {
        Photo(photo, Modifier.fillMaxSize())
    }
}
