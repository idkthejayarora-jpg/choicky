package com.choicky.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
 * The match, told with the logo: your two photos come together, a ring is drawn round each of
 * you, and where you overlap the light comes through. The words and the buttons are there from
 * the start, so nobody waits for it.
 */
@Composable
fun MatchCelebration(match: MatchSummary, myPhoto: String?, onMessage: () -> Unit, onDismiss: () -> Unit) {
    val insets = LocalInsets.current
    val haptics = LocalHapticFeedback.current
    val apart = remember(match.id) { Animatable(1f) }
    val rings = remember(match.id) { Animatable(0f) }
    val light = remember(match.id) { Animatable(0f) }
    LaunchedEffect(match.id) {
        launch { delay(160); rings.animateTo(1f, tween(620, easing = FastOutSlowInEasing)) }
        apart.animateTo(0f, spring(dampingRatio = 0.68f, stiffness = 190f))
    }
    LaunchedEffect(match.id) {
        delay(620)
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        light.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
    }
    Column(
        Modifier.fillMaxSize().background(Palette.Bg).tap { }.padding(horizontal = 24.dp).padding(top = insets.top, bottom = insets.bottom + 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(
                Modifier.fillMaxWidth().drawWithCache {
                    val r = FACE.toPx() / 2f
                    val dx = FACE.toPx() * APART
                    val mine = Offset(size.width / 2f - dx, size.height / 2f)
                    val theirs = Offset(size.width / 2f + dx, size.height / 2f)
                    fun disc(c: Offset) = Path().apply { addOval(Rect(c, r)) }
                    val both = Path().apply { op(disc(mine), disc(theirs), PathOperation.Intersect) }
                    onDrawWithContent {
                        drawContent()
                        val sweep = 360f * rings.value
                        val out = FACE.toPx() * 0.5f * apart.value
                        fun ring(c: Offset, color: Color, from: Float, way: Float) = drawArc(color, from, way * sweep, false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                        if (sweep > 0f) {
                            ring(mine - Offset(out, 0f), Palette.Clay, 180f, -1f)
                            ring(theirs + Offset(out, 0f), Palette.Accent, 0f, 1f)
                        }
                        if (light.value > 0f) {
                            drawPath(both, Palette.Glow, alpha = 0.34f * light.value)
                            drawCircle(Palette.Accent.copy(alpha = 0.5f * (1f - light.value)), r * (1.2f + 0.9f * light.value), size.center, style = Stroke(2.dp.toPx()))
                        }
                    }
                },
                contentAlignment = Alignment.Center,
            ) {
                Face(myPhoto, Modifier.graphicsLayer { translationX = -FACE.toPx() * (APART + 0.5f * apart.value) })
                Face(match.other.photos.firstOrNull(), Modifier.graphicsLayer { translationX = FACE.toPx() * (APART + 0.5f * apart.value) })
            }
            Gap(32.dp)
            Text("It's a match", style = Ty.largeTitle, color = Palette.Label, modifier = Modifier.semantics { heading() })
            Gap(8.dp)
            Text(
                match.other.metAt?.let { "You and ${match.other.name} met at $it." } ?: sharedLine(match.other.name, match.other.sharedHobbies),
                style = Ty.body,
                color = Palette.Label2,
                textAlign = TextAlign.Center,
            )
        }
        Column(Modifier.widthIn(max = 420.dp)) {
            Button("Send a message", Modifier.fillMaxWidth(), onClick = onMessage)
            Gap(10.dp)
            Button("Keep swiping", Modifier.fillMaxWidth(), style = ButtonStyle.Gray, onClick = onDismiss)
        }
    }
}

@Composable
private fun Face(photo: String?, modifier: Modifier) {
    Box(modifier.size(FACE).clip(CircleShape).background(Palette.Surface2)) { Photo(photo, Modifier.fillMaxSize()) }
}

/** How far each face sits from the middle, in widths of a face. */
private const val APART = 0.36f
