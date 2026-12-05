package com.choicky.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.ui.ChoickyActions
import com.choicky.app.ui.components.ActivityRings
import com.choicky.app.ui.components.CapsuleBar
import com.choicky.app.ui.components.Companion
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.GlassCard
import com.choicky.app.ui.components.GlassSlider
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.GroupedList
import com.choicky.app.ui.components.HoldButton
import com.choicky.app.ui.components.IconTile
import com.choicky.app.ui.components.ListRow
import com.choicky.app.ui.components.Metric
import com.choicky.app.ui.components.PrimaryButton
import com.choicky.app.ui.components.Ring
import com.choicky.app.ui.components.ScreenHeader
import com.choicky.app.ui.components.SectionTitle
import com.choicky.app.ui.components.Segmented
import com.choicky.app.ui.components.Tag
import com.choicky.app.ui.components.formatClock
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.numberStyle
import com.choicky.core.Balance
import com.choicky.core.Clock
import com.choicky.core.FocusSession
import com.choicky.core.GameState
import com.choicky.core.Mood
import kotlin.math.roundToInt

private data class FocusMode(val minutes: Int, val name: String, val blurb: String)

private val modes = listOf(
    FocusMode(15, "Spar", "A warm-up for restarting momentum."),
    FocusMode(25, "Round", "The classic: 25 on, 5 off."),
    FocusMode(50, "Deep Dive", "Raid tier: bonus XP and a raid boss."),
    FocusMode(90, "Grand Raid", "One big block for your hardest work."),
)

@Composable
fun DojoScreen(state: GameState, clock: Clock, actions: ChoickyActions) {
    val session = state.focus
    if (session != null) ActiveSession(state, session, clock, actions) else SessionPicker(state, actions)
}

@Composable
private fun SessionPicker(state: GameState, actions: ChoickyActions) {
    var minutes by remember { mutableIntStateOf(state.settings.defaultFocusMinutes) }
    val preset = modes.firstOrNull { it.minutes == minutes }
    val raid = minutes >= Balance.RAID_MINUTES
    ScreenColumn {
        ScreenHeader("Focus", overline = "The Dojo")

        GlassCard(Modifier.fillMaxWidth(), accent = if (raid) Palette.Red else Palette.Blue) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Gap(4.dp)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("$minutes", style = numberStyle(84.sp), color = Palette.Label)
                    Text(" min", style = MaterialTheme.typography.titleLarge, color = Palette.Label2, modifier = Modifier.padding(bottom = 16.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(preset?.name ?: "Custom", style = MaterialTheme.typography.titleMedium, color = Palette.Label)
                    if (raid) Tag("Raid", Palette.Red)
                }
                Text(preset?.blurb ?: "Your own length, in 5-minute steps.", style = MaterialTheme.typography.bodySmall, color = Palette.Label2, textAlign = TextAlign.Center)
            }
            Gap(16.dp)
            Segmented(
                options = modes.map { it.minutes },
                selected = preset?.minutes ?: -1,
                label = { "$it" },
                onSelect = { minutes = it },
            )
            Gap(8.dp)
            GlassSlider(
                fraction = (minutes - 5) / 175f,
                onChange = { f -> minutes = 5 + (f * 35).roundToInt() * 5 },
                color = if (raid) Palette.Red else Palette.Blue,
                steps = 35,
            )
            Gap(10.dp)
            val xp = Balance.focusXp(minutes, true) + if (raid) Balance.RAID_BONUS_XP else 0
            Row {
                Metric("+$xp", "XP", Modifier.weight(1f), color = Palette.Yellow, size = 20)
                Metric("+${Balance.focusKi(minutes, true)}", "Ki", Modifier.weight(1f), color = Palette.Cyan, size = 20)
                Metric("$minutes", "Boss damage", Modifier.weight(1f), color = Palette.Red, size = 20)
            }
        }
        Gap(16.dp)
        PrimaryButton("Start Focus", Modifier.fillMaxWidth(), color = if (raid) Palette.Red else Palette.Blue, glyph = Glyph.Timer, sub = "$minutes minutes · Hollow apps sealed") {
            actions.startFocus(minutes)
        }

        SectionTitle("How it works")
        GroupedList {
            val rules = listOf(
                Triple(Glyph.Lock, Palette.Blue, "Every Hollow app hits a sealed Gate for the whole session. Ki can't open it."),
                Triple(Glyph.Hourglass, Palette.Orange, "Leave early and the round ends: minutes done count at half XP (5+ minutes)."),
                Triple(Glyph.Phone, Palette.Graphite, "Phone face-down, out of reach. The timer keeps running in your notifications."),
                Triple(Glyph.Leaf, Palette.Green, "After the bell, take a real break: stand, drink water, look far away."),
            )
            rules.forEachIndexed { i, (g, c, text) ->
                ListRow(text, leading = { IconTile(c, glyph = g) }, divider = i < rules.lastIndex)
            }
        }
    }
}

@Composable
private fun ActiveSession(state: GameState, session: FocusSession, clock: Clock, actions: ChoickyActions) {
    val remainingMs = (session.endsAt - clock.nowMillis).coerceAtLeast(0)
    val total = session.plannedMinutes * 60_000f
    val done = 1f - remainingMs / total
    LaunchedEffect(remainingMs <= 0L) {
        if (remainingMs <= 0L) actions.finishFocusIfDue()
    }
    ScreenColumn(horizontalAlignment = Alignment.CenterHorizontally) {
        ScreenHeader(if (session.isRaid) "Raid" else "Focus", overline = "In session")
        ActivityRings(listOf(Ring(done, if (session.isRaid) Palette.Red else Palette.Blue)), size = 272.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Companion(stage = state.stage, mood = Mood.FIRED_UP, size = 92.dp)
                Text(formatClock(remainingMs / 1000), style = numberStyle(52.sp, androidx.compose.ui.text.font.FontWeight.SemiBold), color = Palette.Label)
                Text("of ${session.plannedMinutes} min", style = MaterialTheme.typography.labelMedium, color = Palette.Label3)
            }
        }
        Gap(18.dp)
        GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(Palette.Red, glyph = Glyph.Bolt)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(session.bossName, style = MaterialTheme.typography.titleMedium, color = Palette.Label)
                    Text("Boss HP ${((1f - done) * 100).toInt()}%", style = MaterialTheme.typography.bodySmall, color = Palette.Label2)
                }
            }
            Gap(10.dp)
            CapsuleBar(1f - done, color = Palette.Red, height = 8.dp)
            Gap(12.dp)
            Text(
                "Your Hollow apps are sealed. Put the phone down: the timer and the Gate keep running without you.",
                style = MaterialTheme.typography.bodySmall, color = Palette.Label2,
            )
        }
        Gap(14.dp)
        HoldButton("Hold to end the session early", Modifier.fillMaxWidth()) { actions.abandonFocus() }
    }
}
