package com.choicky.app.ui.screens

import androidx.compose.animation.core.Animatable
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
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.GlyphIcon
import com.choicky.app.ui.components.LocalInsets
import com.choicky.app.ui.components.Photo
import com.choicky.app.ui.components.tap
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import com.choicky.core.social.MatchSummary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val FACE = 128.dp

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
 * The match moment. Two faces swing in from either side and come to rest
 * overlapping, like the two circles of the logo; a heart pops where they meet,
 * one ring pulses out, then the words and the two choices fade up.
 */
@Composable
fun MatchCelebration(match: MatchSummary, myPhoto: String?, onMessage: () -> Unit, onDismiss: () -> Unit) {
    val insets = LocalInsets.current
    val haptics = LocalHapticFeedback.current
    val scrim = remember(match.id) { Animatable(0f) }
    val faces = remember(match.id) { Animatable(0f) }
    val heart = remember(match.id) { Animatable(0f) }
    val pulse = remember(match.id) { Animatable(0f) }
    val words = remember(match.id) { Animatable(0f) }
    val actions = remember(match.id) { Animatable(0f) }

    LaunchedEffect(match.id) {
        launch { scrim.animateTo(1f, tween(260)) }
        launch { faces.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = 190f)) }
        launch {
            delay(360)
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            launch { heart.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 380f)) }
            pulse.animateTo(1f, tween(900, easing = LinearOutSlowInEasing))
        }
        launch {
            delay(420)
            words.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
        }
        launch {
            delay(620)
            actions.animateTo(1f, tween(320))
        }
    }

    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = scrim.value }.background(Color.Black).tap { },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(horizontal = 24.dp).padding(top = insets.top, bottom = insets.bottom),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth().size(FACE * 2.2f), contentAlignment = Alignment.Center) {
                // One ring pulses outward from where the faces meet.
                Canvas(Modifier.size(FACE * 2.2f).graphicsLayer { alpha = (1f - pulse.value) * 0.5f * heart.value.coerceAtMost(1f) }) {
                    val r = size.minDimension / 2f * (0.35f + 0.65f * pulse.value)
                    drawCircle(Palette.Accent, radius = r, style = Stroke(width = 2.dp.toPx()))
                }
                val t = faces.value
                Face(
                    myPhoto,
                    Modifier.offset(x = (-46).dp).graphicsLayer {
                        translationX = -(1f - t) * size.width * 2.2f
                        rotationZ = -14f * (1f - t) - 5f
                    },
                )
                Face(
                    match.other.photos.firstOrNull(),
                    Modifier.offset(x = 46.dp).graphicsLayer {
                        translationX = (1f - t) * size.width * 2.2f
                        rotationZ = 14f * (1f - t) + 5f
                    },
                )
                Box(
                    Modifier.offset(y = FACE / 2 - 8.dp).size(44.dp).graphicsLayer {
                        scaleX = heart.value
                        scaleY = heart.value
                    }.clip(CircleShape).background(Palette.Accent).border(3.dp, Color.Black, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    GlyphIcon(Glyph.HeartFilled, Palette.OnAccent, size = 22.dp)
                }
            }
            Gap(28.dp)
            Column(
                Modifier.graphicsLayer {
                    alpha = words.value
                    translationY = (1f - words.value) * 18.dp.toPx()
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("It's a match", style = Ty.largeTitle, color = Palette.Label)
                Gap(8.dp)
                Text(
                    match.other.metAt?.let { "You and ${match.other.name} met at $it." } ?: sharedLine(match.other.name, match.other.sharedHobbies),
                    style = Ty.body,
                    color = Palette.Label2,
                    textAlign = TextAlign.Center,
                )
            }
            Gap(40.dp)
            Column(Modifier.fillMaxWidth().graphicsLayer { alpha = actions.value }) {
                Button("Send a message", Modifier.fillMaxWidth(), onClick = onMessage)
                Gap(6.dp)
                Button("Keep swiping", Modifier.fillMaxWidth(), style = ButtonStyle.Plain, onClick = onDismiss)
            }
        }
    }
}

@Composable
private fun Face(photo: String?, modifier: Modifier) {
    Box(modifier.size(FACE).clip(CircleShape).background(Palette.Surface2).border(3.dp, Color.Black, CircleShape)) {
        Photo(photo, Modifier.fillMaxSize())
    }
}
