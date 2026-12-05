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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.ui.theme.LocalDisplayFont
import com.choicky.app.ui.theme.Palette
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

/** Radial speed lines: the manga shorthand for "something big just happened". */
@Composable
fun SpeedLines(color: Color, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "speed")
    val t by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "t")
    val seeds = remember { val r = Random(3); List(150) { Triple(r.nextFloat(), r.nextFloat(), r.nextFloat()) } }
    Canvas(modifier.fillMaxSize()) {
        val c = Offset(size.width / 2, size.height / 2)
        val maxR = size.maxDimension
        rotate(t * 8f, pivot = c) {
            for ((a, len, w) in seeds) {
                val ang = a * 2 * PI
                val inner = maxR * (0.16f + 0.18f * ((len + t) % 1f))
                val dir = Offset(cos(ang).toFloat(), sin(ang).toFloat())
                val p1 = c + dir * inner
                val p2 = c + dir * maxR
                val normal = Offset(-dir.y, dir.x) * (3f + w * 12f)
                val path = Path().apply {
                    moveTo(p1.x, p1.y)
                    lineTo(p2.x + normal.x, p2.y + normal.y)
                    lineTo(p2.x - normal.x, p2.y - normal.y)
                    close()
                }
                drawPath(path, color.copy(alpha = 0.22f + 0.45f * w))
            }
        }
    }
}

@Composable
fun CelebrationOverlay(event: GameEvent, stage: CompanionStage, onDismiss: () -> Unit) {
    val (kicker, title, sub, color) = when (event) {
        is GameEvent.LevelUp -> Quad(
            if (event.rankChanged) "RANK UP" else "LEVEL UP",
            if (event.rankChanged) "${event.rank.letter}-RANK" else "LV ${event.level}",
            if (event.rankChanged) event.rank.title else "Kairos glows a little brighter.",
            Palette.Gold,
        )
        is GameEvent.Evolution -> Quad("EVOLUTION", event.stage.title.uppercase(), event.stage.blurb, Palette.Sakura)
        is GameEvent.TitleUnlocked -> Quad("TITLE UNLOCKED", event.title, "Equip it in Paths > Titles.", Palette.Violet)
        is GameEvent.BossDefeated -> Quad("VICTORY", event.bossName, "The fog retreats.", Palette.Cyan)
        is GameEvent.StatLevelUp -> Quad("${event.stat.kanji} ${event.stat.title.uppercase()}", "LV ${event.level}", event.stat.blurb, statColor(event.stat))
        else -> Quad("", "", "", Palette.Text)
    }
    val pop = remember(event) { Animatable(0.4f) }
    LaunchedEffect(event) { pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)) }
    Box(
        Modifier
            .fillMaxSize()
            .background(Palette.Night0.copy(alpha = 0.88f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        SpeedLines(color)
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.scale(pop.value).padding(24.dp)) {
            if (event is GameEvent.Evolution || event is GameEvent.LevelUp) {
                Companion(stage = stage, mood = Mood.RADIANT, size = 180.dp)
            }
            Text(kicker, style = MaterialTheme.typography.labelLarge, color = color, letterSpacing = 6.sp)
            Text(
                title,
                fontFamily = LocalDisplayFont.current,
                fontWeight = FontWeight.Bold,
                fontSize = if (title.length > 14) 36.sp else 64.sp,
                color = Palette.Text,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.displayLarge.copy(
                    shadow = androidx.compose.ui.graphics.Shadow(color, Offset(0f, 0f), 32f),
                ),
            )
            Text(sub, style = MaterialTheme.typography.bodyLarge, color = Palette.TextDim, textAlign = TextAlign.Center)
            Gap(28.dp)
            Text("TAP TO CONTINUE", style = MaterialTheme.typography.labelSmall, color = Palette.TextMuted)
        }
    }
}

private data class Quad(val a: String, val b: String, val c: String, val d: Color)

/** Small floating reward toast for XP/Ki gains and notes. Auto-dismisses. */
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
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = modifier,
    ) {
        val e = event ?: return@AnimatedVisibility
        val shape = RoundedCornerShape(20.dp)
        Row(
            Modifier
                .padding(horizontal = 20.dp)
                .clip(shape)
                .background(Palette.Night1.copy(alpha = 0.95f))
                .border(1.dp, Brush.horizontalGradient(listOf(Palette.Gold, Palette.Sakura)), shape)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (e) {
                is GameEvent.Gain -> {
                    if (e.stat != null) KanjiSeal(e.stat!!.kanji, statColor(e.stat!!), size = 30.dp, filled = true)
                    Column(Modifier.weight(1f, fill = false)) {
                        Text(e.title, style = MaterialTheme.typography.titleSmall, color = Palette.Text, maxLines = 1)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (e.xp > 0) Text("+${e.xp} XP", style = MaterialTheme.typography.labelMedium, color = Palette.Gold)
                            if (e.ki > 0) Text("+${e.ki} KI", style = MaterialTheme.typography.labelMedium, color = Palette.Cyan)
                        }
                    }
                }
                is GameEvent.Note -> Text(e.text, style = MaterialTheme.typography.bodyMedium, color = Palette.Text, modifier = Modifier.width(280.dp))
                else -> Unit
            }
        }
    }
}
