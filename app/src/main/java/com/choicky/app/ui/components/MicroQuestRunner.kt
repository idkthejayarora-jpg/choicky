package com.choicky.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.numberStyle
import com.choicky.app.ui.theme.statColor
import com.choicky.core.MicroQuest
import kotlin.math.ceil

/**
 * A 20-60 second off-screen action with a countdown ring. "Done" unlocks
 * only when the timer ends, so the reward follows the action, not the tap.
 */
@Composable
fun MicroQuestRunner(micro: MicroQuest, onDone: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    val progress = remember(micro.id) { Animatable(0f) }
    LaunchedEffect(micro.id) { progress.animateTo(1f, tween(micro.seconds * 1000, easing = LinearEasing)) }
    val color = statColor(micro.stat)
    val left = ceil(micro.seconds * (1f - progress.value)).toInt()
    val done = progress.value >= 1f
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Tag("${micro.stat.kanji}  Micro-quest", color)
        Gap(10.dp)
        Text(micro.text, style = MaterialTheme.typography.titleLarge, color = Palette.Label, textAlign = TextAlign.Center)
        Gap(20.dp)
        ActivityRings(listOf(Ring(progress.value, color)), size = 168.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (left > 0) "$left" else "✓", style = numberStyle(54.sp), color = Palette.Label)
                if (left > 0) Text("seconds", style = MaterialTheme.typography.labelMedium, color = Palette.Label3)
            }
        }
        Gap(22.dp)
        PrimaryButton(if (done) "Done" else "Do it off-screen…", Modifier.fillMaxWidth(), color = color, enabled = done, glyph = if (done) Glyph.Check else null) { onDone() }
        Gap(8.dp)
        ActionButton("Cancel", Modifier.fillMaxWidth(), kind = ButtonKind.Plain, color = Palette.Label2) { onCancel() }
    }
}
