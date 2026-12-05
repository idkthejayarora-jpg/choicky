package com.choicky.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.ui.ChoickyActions
import com.choicky.app.ui.components.Companion
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.GlassCard
import com.choicky.app.ui.components.GlowBar
import com.choicky.app.ui.components.HoldButton
import com.choicky.app.ui.components.NeonButton
import com.choicky.app.ui.components.Pill
import com.choicky.app.ui.components.RowGap
import com.choicky.app.ui.components.SectionHeader
import com.choicky.app.ui.components.SpeechBubble
import com.choicky.app.ui.components.formatClock
import com.choicky.app.ui.theme.LocalDisplayFont
import com.choicky.app.ui.theme.Palette
import com.choicky.core.Balance
import com.choicky.core.Clock
import com.choicky.core.FocusSession
import com.choicky.core.GameState
import com.choicky.core.Mood

private data class FocusMode(val minutes: Int, val name: String, val kanji: String, val blurb: String)

private val modes = listOf(
    FocusMode(15, "Spar", "試", "A warm-up. Good for restarting momentum."),
    FocusMode(25, "Round", "一", "The classic. 25 on, 5 off."),
    FocusMode(50, "Deep Dive", "深", "Raid tier. Bonus XP and a raid boss."),
    FocusMode(90, "Grand Raid", "極", "One big block for your hardest work."),
)

@Composable
fun DojoScreen(state: GameState, clock: Clock, actions: ChoickyActions) {
    val session = state.focus
    if (session != null) ActiveSession(state, session, clock, actions) else SessionPicker(state, actions)
}

@Composable
private fun SessionPicker(state: GameState, actions: ChoickyActions) {
    var minutes by remember { mutableIntStateOf(state.settings.defaultFocusMinutes) }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
    ) {
        Gap(12.dp)
        SectionHeader("道", "The Dojo", Palette.Cyan)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(54.dp), contentAlignment = Alignment.Center) {
                com.choicky.app.ui.components.KanjiSeal("集", Palette.Cyan, size = 54.dp, filled = true)
            }
            RowGap(12.dp)
            SpeechBubble("Pick your round. Your Hollow apps stay sealed until the bell. Leave early and you keep half.", Modifier.weight(1f))
        }
        Gap(16.dp)
        for (row in modes.chunked(2)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (m in row) {
                    val selected = minutes == m.minutes
                    GlassCard(
                        Modifier.weight(1f).padding(bottom = 12.dp),
                        accent = if (selected) Palette.Cyan else null,
                        onClick = { minutes = m.minutes },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(m.kanji, color = if (selected) Palette.Cyan else Palette.TextMuted, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            RowGap(8.dp)
                            if (m.minutes >= Balance.RAID_MINUTES) Pill("RAID", Palette.Danger)
                        }
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text("${m.minutes}", fontFamily = LocalDisplayFont.current, fontWeight = FontWeight.Bold, fontSize = 40.sp, color = Palette.Text)
                            RowGap(4.dp)
                            Text("MIN", style = MaterialTheme.typography.labelMedium, color = Palette.TextMuted, modifier = Modifier.padding(bottom = 8.dp))
                        }
                        Text(m.name, style = MaterialTheme.typography.titleSmall, color = Palette.Text)
                        Text(m.blurb, style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
                    }
                }
            }
        }
        GlassCard(Modifier.fillMaxWidth()) {
            Text("CUSTOM: $minutes MIN", style = MaterialTheme.typography.labelLarge, color = Palette.Text)
            Slider(
                value = minutes.toFloat(),
                onValueChange = { minutes = (it / 5).toInt() * 5 },
                valueRange = 5f..180f,
                colors = SliderDefaults.colors(thumbColor = Palette.Cyan, activeTrackColor = Palette.Cyan, inactiveTrackColor = Color.White.copy(alpha = 0.1f)),
            )
            val xp = Balance.focusXp(minutes, true) + if (minutes >= Balance.RAID_MINUTES) Balance.RAID_BONUS_XP else 0
            Text(
                "Reward on completion: +$xp XP, +${Balance.focusKi(minutes, true)} Ki, plus Focus stat XP. Weekly boss takes $minutes damage.",
                style = MaterialTheme.typography.bodySmall, color = Palette.TextDim,
            )
        }
        Gap(16.dp)
        NeonButton("Begin training", Modifier.fillMaxWidth(), brush = Palette.focusGradient, glow = Palette.Cyan, sub = "$minutes minutes, Hollow apps sealed") {
            actions.startFocus(minutes)
        }
        Gap(14.dp)
        GlassCard(Modifier.fillMaxWidth()) {
            Text("DOJO RULES", style = MaterialTheme.typography.labelMedium, color = Palette.Gold)
            Gap(4.dp)
            listOf(
                "Every Hollow app hits a sealed Gate for the whole session. No Ki can open it.",
                "Leaving early ends the round: minutes done count at half XP (5+ minutes).",
                "Put the phone face-down, out of reach. The timer keeps running in your notifications.",
                "After the bell, take a real break: stand, water, look far away.",
            ).forEach { Text("・ $it", style = MaterialTheme.typography.bodySmall, color = Palette.TextDim, modifier = Modifier.padding(vertical = 2.dp)) }
        }
        Gap(110.dp)
    }
}

@Composable
private fun ActiveSession(state: GameState, session: FocusSession, clock: Clock, actions: ChoickyActions) {
    val remainingMs = (session.endsAt - clock.nowMillis).coerceAtLeast(0)
    val total = session.plannedMinutes * 60_000f
    val fraction = remainingMs / total
    LaunchedEffect(remainingMs <= 0L) {
        if (remainingMs <= 0L) actions.finishFocusIfDue()
    }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Gap(16.dp)
        Text(if (session.isRaid) "RAID IN PROGRESS" else "TRAINING", style = MaterialTheme.typography.labelLarge, color = Palette.Cyan)
        Text(session.bossName, style = MaterialTheme.typography.headlineMedium, color = Palette.Text)
        Gap(10.dp)
        GlowBar(fraction, brush = Brush.horizontalGradient(listOf(Palette.Danger, Palette.Ember)), height = 12.dp, segments = 12)
        Text("BOSS HP ${(fraction * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = Palette.TextMuted, modifier = Modifier.padding(top = 4.dp))
        Gap(18.dp)
        Box(Modifier.size(280.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(280.dp)) {
                val stroke = 14.dp.toPx()
                val r = size.minDimension / 2 - stroke
                val c = Offset(size.width / 2, size.height / 2)
                drawCircle(Color.White.copy(alpha = 0.06f), r, c, style = Stroke(stroke))
                drawArc(
                    Brush.sweepGradient(listOf(Palette.Cyan, Palette.Violet, Palette.Sakura, Palette.Cyan), c),
                    -90f, 360f * fraction, false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = Stroke(stroke, cap = StrokeCap.Round),
                )
                for (i in 0 until 60) {
                    val a = Math.toRadians(i * 6.0 - 90)
                    val len = if (i % 5 == 0) 12.dp.toPx() else 5.dp.toPx()
                    val r0 = r - stroke - 6.dp.toPx()
                    drawLine(
                        Color.White.copy(alpha = if (i % 5 == 0) 0.35f else 0.15f),
                        Offset(c.x + (Math.cos(a) * r0).toFloat(), c.y + (Math.sin(a) * r0).toFloat()),
                        Offset(c.x + (Math.cos(a) * (r0 - len)).toFloat(), c.y + (Math.sin(a) * (r0 - len)).toFloat()),
                        strokeWidth = 2f,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Companion(stage = state.stage, mood = Mood.FIRED_UP, size = 110.dp)
                Text(formatClock(remainingMs / 1000), fontFamily = LocalDisplayFont.current, fontWeight = FontWeight.Bold, fontSize = 46.sp, color = Palette.Text)
                Text("OF ${session.plannedMinutes} MIN", style = MaterialTheme.typography.labelSmall, color = Palette.TextMuted)
            }
        }
        Gap(18.dp)
        GlassCard(Modifier.fillMaxWidth()) {
            Text(
                "Your Hollow apps are sealed. Put the phone down: the timer and the Gate keep running without you.",
                style = MaterialTheme.typography.bodyMedium, color = Palette.TextDim,
            )
        }
        Gap(14.dp)
        HoldButton("Hold to abandon the round", Modifier.fillMaxWidth()) { actions.abandonFocus() }
        Gap(110.dp)
    }
}
