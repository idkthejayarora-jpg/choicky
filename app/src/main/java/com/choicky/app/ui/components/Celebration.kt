package com.choicky.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.numberStyle
import com.choicky.app.ui.theme.stageColors
import com.choicky.app.ui.theme.statColor
import com.choicky.core.CompanionStage
import com.choicky.core.GameEvent
import com.choicky.core.Mood
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Events loud enough for a full-screen anime "impact frame". */
fun GameEvent.isBig(): Boolean = this is GameEvent.LevelUp || this is GameEvent.Evolution ||
    this is GameEvent.TitleUnlocked || this is GameEvent.BossDefeated || this is GameEvent.StatLevelUp

/** Radial speed lines: the manga shorthand for "something big just happened". Kept thin and cool. */
@Composable
fun SpeedLines(color: Color, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "speed")
    val t by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "t")
    val seeds = remember { val r = Random(3); List(120) { Triple(r.nextFloat(), r.nextFloat(), r.nextFloat()) } }
    Canvas(modifier.fillMaxSize()) {
        val c = Offset(size.width / 2, size.height * 0.42f)
        val maxR = size.maxDimension
        rotate(t * 6f, pivot = c) {
            for ((a, len, w) in seeds) {
                val ang = a * 2 * PI
                val inner = maxR * (0.2f + 0.16f * ((len + t) % 1f))
                val dir = Offset(cos(ang).toFloat(), sin(ang).toFloat())
                val p1 = c + dir * inner
                val p2 = c + dir * maxR
                val normal = Offset(-dir.y, dir.x) * (1.5f + w * 7f)
                val path = Path().apply {
                    moveTo(p1.x, p1.y)
                    lineTo(p2.x + normal.x, p2.y + normal.y)
                    lineTo(p2.x - normal.x, p2.y - normal.y)
                    close()
                }
                drawPath(path, (if (w > 0.82f) Color.White else color).copy(alpha = 0.10f + 0.28f * w))
            }
        }
    }
}

private data class Banner(val kicker: String, val title: String, val sub: String, val color: Color)

/**
 * Full-screen impact frame for level-ups, evolutions, titles and boss wins.
 * Big tabular numerals over speed lines; tap anywhere to dismiss.
 */
@Composable
fun CelebrationOverlay(event: GameEvent, stage: CompanionStage, onDismiss: () -> Unit) {
    val b = when (event) {
        is GameEvent.LevelUp -> Banner(
            if (event.rankChanged) "Rank up" else "Level up",
            if (event.rankChanged) "${event.rank.letter}" else "${event.level}",
            if (event.rankChanged) "${event.rank.letter}-Rank · ${event.rank.title}" else "Kairos glows a little brighter.",
            if (event.rankChanged) Palette.Yellow else Palette.Blue,
        )
        is GameEvent.Evolution -> Banner("Evolution", event.stage.title, event.stage.blurb, stageColors(event.stage).glow)
        is GameEvent.TitleUnlocked -> Banner("Title unlocked", event.title, "Equip it in Paths › Titles.", Palette.Indigo)
        is GameEvent.BossDefeated -> Banner("Victory", event.bossName, "The fog retreats.", Palette.Cyan)
        is GameEvent.StatLevelUp -> Banner("${event.stat.kanji}  ${event.stat.title}", "${event.level}", event.stat.blurb, statColor(event.stat))
        else -> Banner("", "", "", Palette.Label)
    }
    val haptics = LocalHapticFeedback.current
    val pop = remember(event) { Animatable(0.6f) }
    LaunchedEffect(event) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
    }
    val numeric = b.title.length <= 3
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Palette.Base.copy(alpha = 0.94f), Palette.Base1.copy(alpha = 0.97f))))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height * 0.42f)
            drawCircle(Brush.radialGradient(listOf(b.color.copy(alpha = 0.35f), Color.Transparent), center = c, radius = size.width * 0.8f), radius = size.width * 0.8f, center = c)
        }
        SpeedLines(b.color)
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.scale(pop.value).padding(28.dp)) {
            if (event is GameEvent.Evolution || event is GameEvent.LevelUp) {
                Companion(stage = stage, mood = Mood.RADIANT, size = 170.dp)
                Gap(6.dp)
            }
            Text(b.kicker.uppercase(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 13.sp, letterSpacing = 4.sp), color = b.color)
            Gap(4.dp)
            Text(
                b.title,
                style = (if (numeric) numberStyle(112.sp) else numberStyle(if (b.title.length > 14) 34.sp else 48.sp)).copy(
                    shadow = Shadow(b.color.copy(alpha = 0.8f), Offset.Zero, 40f),
                ),
                color = Palette.Label,
                textAlign = TextAlign.Center,
            )
            Gap(4.dp)
            Text(b.sub, style = MaterialTheme.typography.bodyLarge, color = Palette.Label2, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 320.dp))
            Gap(34.dp)
            Text("Tap to continue", style = MaterialTheme.typography.bodySmall, color = Palette.Label3)
        }
    }
}

/** Floating glass capsule for XP/Ki gains and notes, like a Dynamic Island alert. Auto-dismisses. */
@Composable
fun RewardToast(event: GameEvent?, onDone: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(event) {
        if (event != null) {
            delay(if (event is GameEvent.Note) 2600 else 1700)
            onDone()
        }
    }
    AnimatedVisibility(
        visible = event != null,
        enter = slideInVertically { -it } + fadeIn() + scaleIn(initialScale = 0.9f),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier,
    ) {
        val e = event ?: return@AnimatedVisibility
        Glass(Modifier.padding(horizontal = 20.dp), shape = Shapes.Capsule, material = Material.Thick) {
            Row(
                Modifier.padding(start = 8.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (e) {
                    is GameEvent.Gain -> {
                        val stat = e.stat
                        if (stat != null) IconTile(statColor(stat), kanji = stat.kanji, size = 32.dp) else IconTile(Palette.Blue, glyph = Glyph.Sparkle, size = 32.dp)
                        Column(Modifier.weight(1f, fill = false)) {
                            Text(e.title, style = MaterialTheme.typography.titleSmall, color = Palette.Label, maxLines = 1)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (e.xp > 0) Text("+${e.xp} XP", style = numberStyle(13.sp), color = Palette.Yellow)
                                if (e.ki > 0) Text("+${e.ki} Ki", style = numberStyle(13.sp), color = Palette.Cyan)
                            }
                        }
                    }
                    is GameEvent.Note -> {
                        IconTile(Palette.Graphite, glyph = Glyph.Bell, size = 32.dp)
                        Text(e.text, style = MaterialTheme.typography.bodyMedium, color = Palette.Label, modifier = Modifier.widthIn(max = 260.dp))
                    }
                    else -> Unit
                }
            }
        }
    }
}
