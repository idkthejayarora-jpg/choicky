package com.choicky.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.ui.ChoickyActions
import com.choicky.app.ui.components.ActionButton
import com.choicky.app.ui.components.ButtonKind
import com.choicky.app.ui.components.CapsuleBar
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.GlassCard
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.GlyphIcon
import com.choicky.app.ui.components.GroupFooter
import com.choicky.app.ui.components.GroupedList
import com.choicky.app.ui.components.IconTile
import com.choicky.app.ui.components.ListRow
import com.choicky.app.ui.components.Material
import com.choicky.app.ui.components.MicroQuestRunner
import com.choicky.app.ui.components.RowGap
import com.choicky.app.ui.components.ScreenHeader
import com.choicky.app.ui.components.SectionTitle
import com.choicky.app.ui.components.Tag
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.numberStyle
import com.choicky.app.ui.theme.statColor
import com.choicky.core.Balance
import com.choicky.core.Clock
import com.choicky.core.Content
import com.choicky.core.GameState
import com.choicky.core.MicroQuest
import com.choicky.core.QuestKind
import com.choicky.core.Quests

private fun QuestKind.label() = when (this) {
    QuestKind.FOCUS -> "Focus"
    QuestKind.REAL_WORLD -> "Real world"
    QuestKind.RESTRAINT -> "Restraint"
}

@Composable
fun QuestsScreen(state: GameState, clock: Clock, actions: ChoickyActions, onBack: (() -> Unit)? = null) {
    var runningMicro by remember { mutableStateOf<MicroQuest?>(null) }
    Box(Modifier.fillMaxSize()) {
        ScreenColumn {
            if (onBack != null) PageTop(onBack)
            ScreenHeader("Quests", overline = "Resets at midnight")
            val quests = Quests.dailyProgress(state, clock)
            quests.forEach { q ->
                val color = statColor(q.quest.stat)
                GlassCard(Modifier.fillMaxWidth().padding(bottom = 12.dp), accent = if (q.complete && !q.claimed) Palette.Yellow else null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconTile(color, kanji = q.quest.stat.kanji, size = 40.dp, dim = q.claimed)
                        RowGap(12.dp)
                        Column(Modifier.weight(1f)) {
                            Text(q.quest.title, style = MaterialTheme.typography.titleMedium, color = Palette.Label)
                            Text(q.quest.detail, style = MaterialTheme.typography.bodySmall, color = Palette.Label2)
                        }
                        RowGap(8.dp)
                        Tag(q.quest.kind.label(), color)
                    }
                    Gap(12.dp)
                    CapsuleBar(q.fraction, color = color)
                    Gap(10.dp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(q.label, style = MaterialTheme.typography.labelMedium, color = Palette.Label2, modifier = Modifier.weight(1f))
                        when {
                            q.claimed -> Row(verticalAlignment = Alignment.CenterVertically) {
                                GlyphIcon(Glyph.Check, Palette.Green, size = 14.dp)
                                Text(" Claimed", style = MaterialTheme.typography.labelMedium, color = Palette.Green)
                            }
                            q.complete -> ActionButton("Claim +${Balance.QUEST_XP} XP", kind = ButtonKind.Filled, color = Palette.Yellow, compact = true) { actions.claimQuest(q.quest.id) }
                            else -> Text("+${Balance.QUEST_XP} XP · +${Balance.QUEST_KI} Ki", style = MaterialTheme.typography.labelMedium, color = Palette.Label3)
                        }
                    }
                }
            }
            val chestReady = Quests.trialChestReady(state, clock)
            val opened = state.today.trialChestClaimed
            GlassCard(Modifier.fillMaxWidth(), accent = if (chestReady) Palette.Yellow else null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(Palette.Yellow, glyph = Glyph.Trophy, size = 40.dp, dim = !chestReady && !opened)
                    RowGap(12.dp)
                    Column(Modifier.weight(1f)) {
                        Text("Trial chest", style = MaterialTheme.typography.titleMedium, color = Palette.Label)
                        Text(
                            when {
                                opened -> "Opened. Come back tomorrow."
                                chestReady -> "All three trials cleared."
                                else -> "Clear all three trials to open."
                            },
                            style = MaterialTheme.typography.bodySmall, color = Palette.Label2,
                        )
                    }
                    if (chestReady) ActionButton("Open", color = Palette.Yellow, compact = true) { actions.claimChest() }
                }
            }

            SectionTitle("Streak")
            GlassCard(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth()) {
                    StatBlock("${state.streak.current}", "Clean days", Palette.Orange, Modifier.weight(1f))
                    StatBlock("${state.streak.best}", "Best", Palette.Yellow, Modifier.weight(1f))
                    StatBlock("${state.streak.shields}/${Balance.MAX_SHIELDS}", "Shields", Palette.Cyan, Modifier.weight(1f))
                }
            }
            GroupFooter(
                "A clean day means Hollow apps stayed within your ${state.settings.hollowBudgetMinutes}-minute budget. " +
                    "A shield absorbs a missed day automatically; you earn one every ${Balance.SHIELD_EVERY_DAYS} clean days, " +
                    "because one bad day shouldn't erase a good month.",
            )

            SectionTitle("Micro-quests")
            Text(
                "Urge to scroll? Swap it for a 60-second action instead. ${state.today.microQuests} of ${Balance.MICRO_DAILY_CAP} rewarded today.",
                style = MaterialTheme.typography.bodySmall, color = Palette.Label2, modifier = Modifier.padding(start = 2.dp, bottom = 10.dp),
            )
            GroupedList {
                Content.microQuests.forEachIndexed { i, m ->
                    ListRow(
                        m.text,
                        leading = { IconTile(statColor(m.stat), kanji = m.stat.kanji) },
                        divider = i < Content.microQuests.lastIndex,
                        onClick = { runningMicro = m },
                    ) {
                        Text("${m.seconds}s", style = numberStyle(14.sp, androidx.compose.ui.text.font.FontWeight.Medium), color = Palette.Label3)
                    }
                }
            }
        }

        val micro = runningMicro
        if (micro != null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Palette.Base.copy(alpha = 0.78f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                GlassCard(Modifier.widthIn(max = 460.dp).fillMaxWidth(), material = Material.Thick, padding = 22.dp) {
                    MicroQuestRunner(micro, onDone = {
                        actions.completeMicro(micro.id)
                        runningMicro = null
                    }, onCancel = { runningMicro = null })
                }
            }
        }
    }
}

@Composable
fun StatBlock(value: String, label: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(value, style = numberStyle(28.sp), color = color)
        Text(label, style = MaterialTheme.typography.bodySmall, color = Palette.Label2)
    }
}
