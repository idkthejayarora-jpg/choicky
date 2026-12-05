package com.choicky.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.statColor
import com.choicky.core.Chapter
import com.choicky.core.CompanionStage
import com.choicky.core.Mentor
import com.choicky.core.Mood
import kotlinx.coroutines.delay

/** Text that types itself out, visual-novel style. */
@Composable
fun TypewriterText(text: String, modifier: Modifier = Modifier, charDelayMs: Long = 18, onFinished: () -> Unit = {}) {
    var shown by remember(text) { mutableIntStateOf(0) }
    LaunchedEffect(text) {
        shown = 0
        while (shown < text.length) {
            delay(charDelayMs)
            shown++
        }
        onFinished()
    }
    Text(text.take(shown), style = MaterialTheme.typography.bodyLarge, color = Palette.Text, modifier = modifier)
}

/** Speech bubble anchored above the companion. */
@Composable
fun SpeechBubble(text: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp)
    Box(
        modifier
            .clip(shape)
            .background(Palette.Night0.copy(alpha = 0.72f))
            .border(1.dp, Brush.horizontalGradient(listOf(Palette.Sakura.copy(alpha = 0.7f), Palette.Violet.copy(alpha = 0.3f))), shape)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        TypewriterText(text)
    }
}

/**
 * Full-screen visual-novel scene. Mentors appear as kanji sigils of their
 * district; Yori appears in person. Tap to advance; the last tap closes.
 */
@Composable
fun StoryScene(chapter: Chapter, stage: CompanionStage, companionName: String, onDone: () -> Unit) {
    var index by remember(chapter.id) { mutableIntStateOf(0) }
    var typed by remember(index) { mutableStateOf(false) }
    val line = chapter.lines[index]
    val speaker = if (line.speaker == "Yori") companionName else line.speaker
    val mentor = Mentor.entries.firstOrNull { it.displayName == line.speaker }
    val transition = rememberInfiniteTransition(label = "caret")
    val caret by transition.animateFloat(0.2f, 1f, infiniteRepeatable(tween(700, easing = LinearEasing)), label = "c")

    Box(
        Modifier
            .fillMaxSize()
            .background(Palette.Night0.copy(alpha = 0.6f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                if (index < chapter.lines.lastIndex) index++ else onDone()
            },
    ) {
        NightSky(petals = 26, skyline = true, litFraction = 0.3f + 0.1f * stage.ordinal)
        Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Column {
                Gap(36.dp)
                Text(chapter.title.uppercase(), style = MaterialTheme.typography.labelLarge, color = Palette.Gold)
                Text("Tap to continue", style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (mentor == null) {
                    Companion(stage = stage, mood = Mood.HAPPY, size = 240.dp)
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        KanjiSeal(mentor.stat.kanji, statColor(mentor.stat), size = 150.dp, filled = true)
                        Gap(10.dp)
                        Text("${mentor.role} - ${mentor.district}", style = MaterialTheme.typography.labelMedium, color = statColor(mentor.stat))
                    }
                }
            }
            Column {
                val color = mentor?.let { statColor(it.stat) } ?: Palette.Sakura
                Box(
                    Modifier
                        .offset(x = 12.dp, y = 12.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(color)
                        .padding(horizontal = 14.dp, vertical = 5.dp),
                ) {
                    Text(speaker, style = MaterialTheme.typography.labelLarge, color = Palette.Night0)
                }
                GlassCard(Modifier.fillMaxWidth().heightIn(min = 130.dp), accent = color) {
                    Gap(6.dp)
                    TypewriterText(line.text, onFinished = { typed = true })
                    Spacer(Modifier.weight(1f, fill = false))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Text(
                            if (index < chapter.lines.lastIndex) "▼" else "END",
                            color = color,
                            modifier = Modifier.alpha(if (typed) caret else 0f),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
                Gap(20.dp)
            }
        }
    }
}
