package com.choicky.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.choicky.app.ui.components.Button
import com.choicky.app.ui.components.ButtonStyle
import com.choicky.app.ui.components.Emphasized
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.LocalInsets
import com.choicky.app.ui.components.Photo
import com.choicky.app.ui.components.tap
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import com.choicky.core.social.MatchSummary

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
 * The match: your two photos come together as the logo's two rings, with a tap you can feel when
 * they meet. The words and the buttons are there from the start, so nobody waits for it.
 */
@Composable
fun MatchCelebration(match: MatchSummary, myPhoto: String?, onMessage: () -> Unit, onDismiss: () -> Unit) {
    val insets = LocalInsets.current
    val haptics = LocalHapticFeedback.current
    val apart = remember(match.id) { Animatable(1f) }
    LaunchedEffect(match.id) {
        apart.animateTo(0f, tween(420, easing = Emphasized))
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    Column(
        Modifier.fillMaxSize().background(Palette.Bg).tap { }.padding(horizontal = 24.dp).padding(top = insets.top, bottom = insets.bottom + 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(contentAlignment = Alignment.Center) {
                Face(myPhoto, Palette.Clay, Modifier.graphicsLayer { translationX = -FACE.toPx() * (0.36f + 0.5f * apart.value) })
                Face(match.other.photos.firstOrNull(), Palette.Accent, Modifier.graphicsLayer { translationX = FACE.toPx() * (0.36f + 0.5f * apart.value) })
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
private fun Face(photo: String?, ring: Color, modifier: Modifier) {
    Box(modifier.size(FACE).clip(CircleShape).background(Palette.Surface2).border(3.dp, ring, CircleShape).padding(3.dp).clip(CircleShape)) {
        Photo(photo, Modifier.fillMaxSize())
    }
}
