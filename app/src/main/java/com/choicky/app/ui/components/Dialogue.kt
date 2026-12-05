package com.choicky.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.stageColors
import com.choicky.app.ui.theme.statColor
import com.choicky.core.Chapter
import com.choicky.core.CompanionStage
import com.choicky.core.Mentor
import com.choicky.core.Mood
import kotlinx.coroutines.delay

/** Text that types itself out, visual-novel style. */
@Composable
fun TypewriterText(text: String, modifier: Modifier = Modifier, charDelayMs: Long = 16, onFinished: () -> Unit = {}) {
    var shown by remember(text) { mutableIntStateOf(0) }
    LaunchedEffect(text) {
        shown = 0
        while (shown < text.length) {
            delay(charDelayMs)
            shown++
        }
        onFinished()
    }
    Text(text.take(shown), style = MaterialTheme.typography.bodyLarge, color = Palette.Label, modifier = modifier)
}

/** A glass message bubble, like a received iMessage, for Yori's lines. */
@Composable
fun SpeechBubble(text: String, modifier: Modifier = Modifier) {
    Glass(modifier, shape = ContinuousShape(20.dp), material = Material.Thin) {
        TypewriterText(text, Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
    }
}

/**
 * Full-screen visual-novel scene. Mentors appear as kanji tiles of their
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
    val caret by transition.animateFloat(0.25f, 1f, infiniteRepeatable(tween(700, easing = LinearEasing)), label = "c")

    // Overlays sit above the blurred layers, so their glass uses the plain tint.
    CompositionLocalProvider(LocalGlassBackdrop provides NoBlur) {
        Box(
            Modifier
                .fillMaxSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    if (index < chapter.lines.lastIndex) index++ else onDone()
                },
        ) {
            Backdrop(atmosphere = Atmosphere.Night, litFraction = 0.3f + 0.1f * stage.ordinal)
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(20.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Gap(16.dp)
                    Text("CHAPTER", style = MaterialTheme.typography.labelSmall, color = Palette.Label3)
                    Text(chapter.title, style = MaterialTheme.typography.headlineMedium, color = Palette.Label)
                    Text("Tap to continue", style = MaterialTheme.typography.bodySmall, color = Palette.Label3)
                }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (mentor == null) {
                        Companion(stage = stage, mood = Mood.HAPPY, size = 240.dp)
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconTile(statColor(mentor.stat), kanji = mentor.stat.kanji, size = 132.dp)
                            Gap(12.dp)
                            Text("${mentor.role} · ${mentor.district}", style = MaterialTheme.typography.labelMedium, color = Palette.Label2)
                        }
                    }
                }
                Column {
                    val color = mentor?.let { statColor(it.stat) } ?: stageColors(stage).glow
                    GlassCard(Modifier.fillMaxWidth().heightIn(min = 140.dp), accent = color, material = Material.Thick) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Tag(speaker, color, filled = true)
                        }
                        Gap(10.dp)
                        TypewriterText(line.text, onFinished = { typed = true })
                        Spacer(Modifier.weight(1f, fill = false))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Text(
                                if (index < chapter.lines.lastIndex) "${index + 1}/${chapter.lines.size}  ›" else "Done",
                                color = color,
                                modifier = Modifier.alpha(if (typed) caret else 0f),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                    Gap(12.dp)
                }
            }
        }
    }
}
