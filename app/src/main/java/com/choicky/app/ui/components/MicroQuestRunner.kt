package com.choicky.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.ui.theme.LocalDisplayFont
import com.choicky.app.ui.theme.Palette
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
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("MICRO-QUEST", style = MaterialTheme.typography.labelLarge, color = color)
        Gap(6.dp)
        Text(micro.text, style = MaterialTheme.typography.titleLarge, color = Palette.Text, textAlign = TextAlign.Center)
        Gap(18.dp)
        Box(Modifier.size(170.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(170.dp)) {
                val stroke = 10.dp.toPx()
                val r = size.minDimension / 2 - stroke
                val c = Offset(size.width / 2, size.height / 2)
                drawCircle(Color.White.copy(alpha = 0.07f), r, c, style = Stroke(stroke))
                drawArc(
                    Brush.sweepGradient(listOf(color, Palette.Violet, color), c), -90f, 360f * progress.value, false,
                    Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
            Text(if (left > 0) "$left" else "✓", fontFamily = LocalDisplayFont.current, fontWeight = FontWeight.Bold, fontSize = 52.sp, color = Palette.Text)
        }
        Gap(18.dp)
        NeonButton(
            if (progress.value >= 1f) "Done" else "Do it off-screen…",
            Modifier.fillMaxWidth(),
            enabled = progress.value >= 1f,
            brush = Brush.linearGradient(listOf(color, Palette.Violet)),
            glow = color,
        ) { onDone() }
        Gap(8.dp)
        GhostButton("Cancel", Modifier.fillMaxWidth(), color = Palette.TextMuted) { onCancel() }
    }
}
