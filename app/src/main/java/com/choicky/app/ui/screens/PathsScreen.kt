package com.choicky.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.ui.ChoickyActions
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.GhostButton
import com.choicky.app.ui.components.GlassCard
import com.choicky.app.ui.components.GlowBar
import com.choicky.app.ui.components.HoldButton
import com.choicky.app.ui.components.KanjiSeal
import com.choicky.app.ui.components.NeonButton
import com.choicky.app.ui.components.Pill
import com.choicky.app.ui.components.RowGap
import com.choicky.app.ui.components.SectionHeader
import com.choicky.app.ui.components.StatRadar
import com.choicky.app.ui.theme.LocalDisplayFont
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.statColor
import com.choicky.core.Balance
import com.choicky.core.Clock
import com.choicky.core.Content
import com.choicky.core.GameState
import com.choicky.core.Stat

@Composable
fun PathsScreen(state: GameState, clock: Clock, actions: ChoickyActions) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Gap(12.dp)
        SectionHeader("状", "Status Window", Palette.Violet)
        GlassCard(Modifier.fillMaxWidth(), accent = Palette.Violet) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                StatRadar(Stat.entries.associateWith { state.statLevel(it) })
            }
            Stat.entries.forEach { stat ->
                val xp = state.statXp[stat] ?: 0L
                val color = statColor(stat)
                Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stat.kanji, color = color, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(28.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stat.title.uppercase(), style = MaterialTheme.typography.labelMedium, color = Palette.Text, modifier = Modifier.weight(1f))
                            if (stat in state.focusStats) Pill("FOCUS", color)
                            RowGap(8.dp)
                            Text("LV ${state.statLevel(stat)}", style = MaterialTheme.typography.labelLarge, color = color)
                        }
                        Gap(3.dp)
                        GlowBar(Balance.statProgress(xp), brush = Brush.horizontalGradient(listOf(color, color.copy(alpha = 0.5f))), height = 6.dp)
                    }
                }
            }
        }
        Gap(18.dp)

        SectionHeader("技", "Skill Path", Palette.Sakura)
        val active = state.activePath
        val path = active?.let { Content.path(it.pathId) }
        if (active != null && path != null) {
            val color = statColor(path.stat)
            val day = active.checkIns.size
            val checkedToday = clock.iso in active.checkIns
            GlassCard(Modifier.fillMaxWidth(), accent = color) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    KanjiSeal(path.kanji, color, size = 56.dp, filled = true)
                    RowGap(14.dp)
                    Column(Modifier.weight(1f)) {
                        Text(path.title, style = MaterialTheme.typography.titleLarge, color = Palette.Text)
                        Text("Mentor: ${path.mentor.displayName}", style = MaterialTheme.typography.bodySmall, color = Palette.TextDim)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("$day", fontFamily = LocalDisplayFont.current, fontWeight = FontWeight.Bold, fontSize = 32.sp, color = color)
                        Text("/ ${Balance.PATH_DAYS}", style = MaterialTheme.typography.labelSmall, color = Palette.TextMuted)
                    }
                }
                Gap(10.dp)
                GlowBar(day / Balance.PATH_DAYS.toFloat(), brush = Brush.horizontalGradient(listOf(color, Palette.Violet)), segments = 3)
                Gap(12.dp)
                Text(if (checkedToday) "TODAY: DONE" else "TODAY'S TRAINING", style = MaterialTheme.typography.labelMedium, color = Palette.Gold)
                Text(path.taskForDay(if (checkedToday) day - 1 else day), style = MaterialTheme.typography.bodyLarge, color = Palette.Text)
                Gap(12.dp)
                if (!checkedToday) {
                    NeonButton("I did it, off-screen", Modifier.fillMaxWidth(), brush = Brush.linearGradient(listOf(color, Palette.Violet)), glow = color,
                        sub = "+${Balance.PATH_CHECKIN_XP} XP to ${path.stat.title}") { actions.checkInPath() }
                } else {
                    Text("Come back tomorrow. Missed days don't reset the path; only check-ins count.", style = MaterialTheme.typography.bodySmall, color = Palette.TextDim)
                }
                Gap(10.dp)
                HoldButton("Hold to leave this path", Modifier.fillMaxWidth(), color = Palette.TextMuted) { actions.abandonPath() }
            }
        } else {
            Text(
                "Pick ONE path. Doing one habit well beats juggling five. Each path is ${Balance.PATH_DAYS} check-ins, " +
                    "and difficulty steps up each week.",
                style = MaterialTheme.typography.bodySmall, color = Palette.TextDim,
            )
            Gap(10.dp)
            Content.paths.forEach { p ->
                val color = statColor(p.stat)
                val done = p.id in state.completedPaths
                GlassCard(Modifier.fillMaxWidth().padding(bottom = 10.dp), padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        KanjiSeal(p.kanji, color, size = 44.dp, filled = done)
                        RowGap(12.dp)
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(p.title, style = MaterialTheme.typography.titleMedium, color = Palette.Text)
                                if (done) {
                                    RowGap(6.dp)
                                    Pill("MASTERED", Palette.Gold)
                                }
                            }
                            Text(p.pitch, style = MaterialTheme.typography.bodySmall, color = Palette.TextDim)
                            Text("${p.mentor.displayName} · ${p.stat.title}", style = MaterialTheme.typography.labelSmall, color = color)
                        }
                    }
                    Gap(8.dp)
                    NeonButton("Begin", Modifier.fillMaxWidth(), brush = Brush.linearGradient(listOf(color, Palette.Violet)), glow = color) { actions.startPath(p.id) }
                }
            }
        }
        Gap(18.dp)

        SectionHeader("練", "Training Log", Palette.Jade)
        Text(
            "Log it after you do it, away from the screen. Honour system: the only person you can cheat here is you.",
            style = MaterialTheme.typography.bodySmall, color = Palette.TextDim,
        )
        Gap(10.dp)
        Content.actions.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { a ->
                    val count = state.today.actionsLogged[a.id] ?: 0
                    val capped = count >= a.dailyCap
                    val color = statColor(a.stat)
                    GlassCard(
                        Modifier.weight(1f).padding(bottom = 10.dp),
                        padding = 12.dp,
                        accent = if (count > 0) color else null,
                        onClick = if (capped) null else ({ actions.logAction(a.id) }),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(a.stat.kanji, color = color, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            RowGap(6.dp)
                            Text("+${a.xp} XP", style = MaterialTheme.typography.labelMedium, color = if (capped) Palette.TextMuted else Palette.Gold, modifier = Modifier.weight(1f))
                            Text("$count/${a.dailyCap}", style = MaterialTheme.typography.labelSmall, color = Palette.TextMuted)
                        }
                        Gap(4.dp)
                        Text(a.title, style = MaterialTheme.typography.bodyMedium, color = if (capped) Palette.TextMuted else Palette.Text, minLines = 2)
                    }
                }
                if (row.size == 1) Box(Modifier.weight(1f))
            }
        }
        Gap(18.dp)

        SectionHeader("称", "Titles", Palette.Gold)
        GlassCard(Modifier.fillMaxWidth()) {
            state.titles.forEach { title ->
                val equipped = title == state.equippedTitle
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.titleSmall, color = if (equipped) Palette.Gold else Palette.Text, modifier = Modifier.weight(1f))
                    if (equipped) {
                        Pill("EQUIPPED", Palette.Gold, filled = true)
                    } else {
                        GhostButton("Equip", color = Palette.TextDim) { actions.equipTitle(title) }
                    }
                }
            }
            Gap(6.dp)
            Text("Earn titles from ranks, streaks, bosses and mastered paths.", style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
        }
        Gap(110.dp)
    }
}
