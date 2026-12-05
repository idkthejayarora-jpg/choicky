package com.choicky.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.ui.ChoickyActions
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.GlassCard
import com.choicky.app.ui.components.GlowBar
import com.choicky.app.ui.components.KanjiSeal
import com.choicky.app.ui.components.MicroQuestRunner
import com.choicky.app.ui.components.NeonButton
import com.choicky.app.ui.components.Pill
import com.choicky.app.ui.components.RowGap
import com.choicky.app.ui.components.SectionHeader
import com.choicky.app.ui.theme.LocalDisplayFont
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.statColor
import com.choicky.core.Balance
import com.choicky.core.Clock
import com.choicky.core.Content
import com.choicky.core.GameState
import com.choicky.core.MicroQuest
import com.choicky.core.Quests

@Composable
fun QuestsScreen(state: GameState, clock: Clock, actions: ChoickyActions) {
    var runningMicro by remember { mutableStateOf<MicroQuest?>(null) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            Gap(12.dp)
            SectionHeader("任", "Daily Trial", Palette.Gold) {
                Text("Resets at midnight", style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
            }
            val quests = Quests.dailyProgress(state, clock)
            quests.forEach { q ->
                val color = statColor(q.quest.stat)
                GlassCard(Modifier.fillMaxWidth().padding(bottom = 12.dp), accent = if (q.complete && !q.claimed) Palette.Gold else null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        KanjiSeal(q.quest.stat.kanji, color, size = 42.dp, filled = q.claimed)
                        RowGap(12.dp)
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(q.quest.title, style = MaterialTheme.typography.titleMedium, color = Palette.Text)
                                RowGap(8.dp)
                                Pill(q.quest.kind.name.replace('_', ' '), color)
                            }
                            Text(q.quest.detail, style = MaterialTheme.typography.bodySmall, color = Palette.TextDim)
                        }
                    }
                    Gap(10.dp)
                    GlowBar(q.fraction, brush = Brush.horizontalGradient(listOf(color, Palette.Violet)), height = 8.dp)
                    Gap(8.dp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(q.label, style = MaterialTheme.typography.labelMedium, color = Palette.TextDim, modifier = Modifier.weight(1f))
                        when {
                            q.claimed -> Text("CLAIMED ✓", style = MaterialTheme.typography.labelMedium, color = Palette.Jade)
                            q.complete -> NeonButton("Claim +${Balance.QUEST_XP} XP", brush = Palette.goldGradient, glow = Palette.Gold) { actions.claimQuest(q.quest.id) }
                            else -> Text("+${Balance.QUEST_XP} XP  +${Balance.QUEST_KI} KI", style = MaterialTheme.typography.labelMedium, color = Palette.TextMuted)
                        }
                    }
                }
            }
            val chestReady = Quests.trialChestReady(state, clock)
            GlassCard(Modifier.fillMaxWidth(), accent = if (chestReady) Palette.Gold else null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("宝", fontSize = 30.sp, color = if (chestReady || state.today.trialChestClaimed) Palette.Gold else Palette.TextMuted, fontWeight = FontWeight.Bold)
                    RowGap(14.dp)
                    Column(Modifier.weight(1f)) {
                        Text("Trial Chest", style = MaterialTheme.typography.titleMedium, color = Palette.Text)
                        Text(
                            when {
                                state.today.trialChestClaimed -> "Opened. Come back tomorrow."
                                chestReady -> "All three trials cleared!"
                                else -> "Clear all three trials to open."
                            },
                            style = MaterialTheme.typography.bodySmall, color = Palette.TextDim,
                        )
                    }
                    if (chestReady) NeonButton("Open", brush = Palette.goldGradient, glow = Palette.Gold) { actions.claimChest() }
                }
            }
            Gap(18.dp)

            SectionHeader("炎", "Streak", Palette.Ember)
            GlassCard(Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    StatBlock("${state.streak.current}", "Clean days", Palette.Ember)
                    StatBlock("${state.streak.best}", "Best", Palette.Gold)
                    StatBlock("${state.streak.shields}/${Balance.MAX_SHIELDS}", "Shields", Palette.Cyan)
                }
                Gap(10.dp)
                Text(
                    "A clean day means Hollow apps stayed within your ${state.settings.hollowBudgetMinutes}-minute budget. " +
                        "Shields absorb a missed day automatically. You earn one every ${Balance.SHIELD_EVERY_DAYS} clean days, " +
                        "because one bad day shouldn't erase a good month.",
                    style = MaterialTheme.typography.bodySmall, color = Palette.TextDim,
                )
            }
            Gap(18.dp)

            SectionHeader("瞬", "Micro-Quests", Palette.Sakura) {
                Text("${state.today.microQuests}/${Balance.MICRO_DAILY_CAP}", style = MaterialTheme.typography.labelMedium, color = Palette.TextMuted)
            }
            Text(
                "Urge to scroll? Swap it for a 60-second action instead. Same itch, better outcome.",
                style = MaterialTheme.typography.bodySmall, color = Palette.TextDim,
            )
            Gap(10.dp)
            Content.microQuests.forEach { m ->
                GlassCard(Modifier.fillMaxWidth().padding(bottom = 8.dp), padding = 14.dp, onClick = { runningMicro = m }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        KanjiSeal(m.stat.kanji, statColor(m.stat), size = 32.dp)
                        RowGap(12.dp)
                        Text(m.text, style = MaterialTheme.typography.bodyMedium, color = Palette.Text, modifier = Modifier.weight(1f))
                        RowGap(8.dp)
                        Text("${m.seconds}s", style = MaterialTheme.typography.labelMedium, color = Palette.TextMuted)
                    }
                }
            }
            Gap(110.dp)
        }

        val micro = runningMicro
        if (micro != null) {
            Box(Modifier.fillMaxSize().background(Palette.Night0.copy(alpha = 0.94f)).padding(24.dp), contentAlignment = Alignment.Center) {
                MicroQuestRunner(micro, onDone = {
                    actions.completeMicro(micro.id)
                    runningMicro = null
                }, onCancel = { runningMicro = null })
            }
        }
    }
}

@Composable
fun StatBlock(value: String, label: String, color: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(90.dp)) {
        Text(value, fontFamily = LocalDisplayFont.current, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = color)
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = Palette.TextMuted)
    }
}
