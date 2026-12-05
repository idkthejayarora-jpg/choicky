package com.choicky.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.net.SocialState
import com.choicky.app.ui.ChoickyActions
import com.choicky.app.ui.UiEnv
import com.choicky.app.ui.components.ActivityRings
import com.choicky.app.ui.components.CapsuleBar
import com.choicky.app.ui.components.CheckCircle
import com.choicky.app.ui.components.CircleGlyphButton
import com.choicky.app.ui.components.Companion
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.GlassCard
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.GlyphIcon
import com.choicky.app.ui.components.GroupedList
import com.choicky.app.ui.components.IconTile
import com.choicky.app.ui.components.KiChip
import com.choicky.app.ui.components.ListRow
import com.choicky.app.ui.components.Metric
import com.choicky.app.ui.components.PrimaryButton
import com.choicky.app.ui.components.Ring
import com.choicky.app.ui.components.RowGap
import com.choicky.app.ui.components.ScreenHeader
import com.choicky.app.ui.components.SectionTitle
import com.choicky.app.ui.components.SpeechBubble
import com.choicky.app.ui.components.Tag
import com.choicky.app.ui.components.UsageBar
import com.choicky.app.ui.components.ValueChevron
import com.choicky.app.ui.components.formatMinutes
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.numberStyle
import com.choicky.app.ui.theme.stageColors
import com.choicky.app.ui.theme.statColor
import com.choicky.core.Balance
import com.choicky.core.Chapter
import com.choicky.core.Clock
import com.choicky.core.Content
import com.choicky.core.GameEngine
import com.choicky.core.GameState
import com.choicky.core.Quests

/** Ring goals: two standard rounds of focus, two real-world actions, every daily quest. */
const val FOCUS_RING_GOAL = 50
const val TRAIN_RING_GOAL = 2

data class RingValues(val focus: Int, val train: Int, val quests: Int, val questTotal: Int) {
    val rings: List<Ring>
        get() = listOf(
            Ring(focus / FOCUS_RING_GOAL.toFloat(), Palette.Blue),
            Ring(train / TRAIN_RING_GOAL.toFloat(), Palette.Green),
            Ring(if (questTotal == 0) 0f else quests / questTotal.toFloat(), Palette.Orange),
        )
}

fun ringValues(state: GameState, clock: Clock): RingValues {
    val t = state.today
    val quests = Quests.dailyProgress(state, clock)
    return RingValues(
        focus = t.focusMinutes,
        train = t.totalActions + (if (t.pathCheckedIn) 1 else 0),
        quests = quests.count { it.claimed },
        questTotal = quests.size,
    )
}

@Composable
fun SanctuaryScreen(
    state: GameState,
    clock: Clock,
    env: UiEnv,
    actions: ChoickyActions,
    social: SocialState,
    onOpenTab: (Tab) -> Unit,
    onOpenPage: (Page) -> Unit,
    onOpenStory: (Chapter) -> Unit,
) {
    val mood = GameEngine.mood(state, clock)
    var lineSeed by remember { mutableIntStateOf(clock.date.dayOfYear) }
    val t = state.today
    val budget = state.settings.hollowBudgetMinutes

    ScreenColumn {
        ScreenHeader("Today", overline = dateLine(clock)) {
            KiChip(state.ki)
            CircleGlyphButton(Glyph.Person) { onOpenPage(Page.You) }
        }

        if (!env.permissions.guardianReady) {
            GlassCard(Modifier.fillMaxWidth().padding(bottom = 12.dp), accent = Palette.Red, onClick = { onOpenPage(Page.Settings) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(Palette.Red, glyph = Glyph.Shield)
                    RowGap(12.dp)
                    Column(Modifier.weight(1f)) {
                        Text("The Gate is down", style = MaterialTheme.typography.titleMedium, color = Palette.Label)
                        Text("Allow Usage Access and Display over other apps so Choicky can guard your Hollow apps.", style = MaterialTheme.typography.bodySmall, color = Palette.Label2)
                    }
                    ValueChevron()
                }
            }
        }

        // Yori
        GlassCard(Modifier.fillMaxWidth(), padding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Companion(stage = state.stage, mood = mood, size = 132.dp, onTap = { lineSeed++ })
                RowGap(6.dp)
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(state.companionName, style = MaterialTheme.typography.titleLarge, color = Palette.Label)
                        RowGap(8.dp)
                        Tag(state.stage.title, stageColors(state.stage).glow)
                    }
                    Gap(8.dp)
                    SpeechBubble(Content.companionLine(mood, lineSeed))
                }
            }
        }

        // Rings
        SectionTitle("Activity")
        val rv = ringValues(state, clock)
        GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ActivityRings(rv.rings, size = 132.dp)
                RowGap(20.dp)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    RingLegend("Focus", "${rv.focus}/$FOCUS_RING_GOAL", "MIN", Palette.Blue)
                    RingLegend("Train", "${rv.train}/$TRAIN_RING_GOAL", "ACTS", Palette.Green)
                    RingLegend("Quests", "${rv.quests}/${rv.questTotal}", "DONE", Palette.Orange)
                }
            }
        }

        // Screen Time style Hollow card
        SectionTitle("Hollow apps", action = "Insights", onAction = { onOpenPage(Page.Insights) })
        val over = t.hollowMinutes > budget
        GlassCard(Modifier.fillMaxWidth(), accent = if (over) Palette.Red else null) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(formatMinutes(t.hollowMinutes), style = numberStyle(36.sp), color = if (over) Palette.Red else Palette.Label)
                RowGap(8.dp)
                Text("of ${formatMinutes(budget)} daily budget", style = MaterialTheme.typography.bodySmall, color = Palette.Label2, modifier = Modifier.padding(bottom = 7.dp))
            }
            val delta = deltaText(t.hollowMinutes, recentAverage(state) { it.hollowMinutes }, "vs 7-day avg")
                ?: deltaText(t.hollowMinutes, state.baselineHollowMinutes, "vs before Choicky")
            if (delta != null) Text(delta.first, style = MaterialTheme.typography.labelMedium, color = delta.second)
            Gap(12.dp)
            val slices = hollowSlices(state, env.usage, env.apps)
            UsageBar(slices.map { it.minutes.toFloat() to it.color }, budget.toFloat())
            if (slices.isNotEmpty()) {
                Gap(10.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    slices.forEach { s ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f, fill = false)) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(s.color))
                            RowGap(5.dp)
                            Text("${s.label} ${formatMinutes(s.minutes)}", style = MaterialTheme.typography.labelMedium, color = Palette.Label2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Gap(14.dp)
            Row {
                Metric(formatMinutes(t.screenMinutes), "Screen · goal ${formatMinutes(state.settings.screenGoalMinutes)}", Modifier.weight(1.4f), size = 20,
                    color = if (t.screenMinutes > state.settings.screenGoalMinutes) Palette.Orange else Palette.Label)
                Metric("${t.pickups}", "Pickups", Modifier.weight(1f), size = 20)
                Metric("${t.resists}", "Turned back", Modifier.weight(1f), size = 20, color = Palette.Mint)
            }
        }

        Gap(16.dp)
        PrimaryButton(
            if (state.focus != null) "Return to Focus" else "Start Focus",
            Modifier.fillMaxWidth(),
            glyph = Glyph.Timer,
            sub = if (state.focus != null) "Session in progress" else "Seal your Hollow apps and train",
        ) { onOpenTab(Tab.FOCUS) }

        val chapter = GameEngine.nextUnseenChapter(state)
        if (chapter != null) {
            Gap(12.dp)
            GlassCard(Modifier.fillMaxWidth(), accent = Palette.Indigo, onClick = { onOpenStory(chapter) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(Palette.Indigo, glyph = Glyph.Book)
                    RowGap(12.dp)
                    Column(Modifier.weight(1f)) {
                        Text("New chapter", style = MaterialTheme.typography.labelMedium, color = Palette.Indigo)
                        Text(chapter.title, style = MaterialTheme.typography.titleMedium, color = Palette.Label)
                    }
                    ValueChevron()
                }
            }
        }

        social.nextPlan?.let { next ->
            SectionTitle("Next plan", action = "Plans", onAction = { onOpenTab(Tab.PLANS) })
            PlanCard(next) { onOpenPage(Page.Plan(next.id)) }
        }

        // Progress
        SectionTitle("Progress")
        GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RankBadge(state.rank)
                RowGap(14.dp)
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("Level ${state.level}", style = MaterialTheme.typography.titleLarge, color = Palette.Label)
                        RowGap(8.dp)
                        Text(state.rank.title, style = MaterialTheme.typography.bodySmall, color = Palette.Label2, modifier = Modifier.padding(bottom = 3.dp))
                    }
                    Gap(8.dp)
                    CapsuleBar(Balance.levelProgress(state.xp), color = Palette.Yellow)
                    Gap(5.dp)
                    val into = state.xp - Balance.xpForLevel(state.level)
                    Text("$into / ${Balance.xpStep(state.level)} XP", style = MaterialTheme.typography.labelMedium, color = Palette.Label3)
                }
                RowGap(14.dp)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    GlyphIcon(Glyph.Flame, Palette.Orange, size = 22.dp)
                    Text("${state.streak.current}", style = numberStyle(22.sp), color = Palette.Label)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlyphIcon(Glyph.Shield, Palette.Cyan, size = 11.dp)
                        Text(" ${state.streak.shields}", style = MaterialTheme.typography.labelMedium, color = Palette.Cyan)
                    }
                }
            }
        }

        // Weekly boss
        SectionTitle("Weekly boss", action = "Quests", onAction = { onOpenPage(Page.Quests) })
        val hpLeft = (Balance.WEEKLY_BOSS_HP - state.week.focusMinutes).coerceAtLeast(0)
        GlassCard(Modifier.fillMaxWidth(), onClick = { onOpenPage(Page.Quests) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(Palette.Red, glyph = Glyph.Bolt, dim = state.week.bossDefeated)
                RowGap(12.dp)
                Column(Modifier.weight(1f)) {
                    Text(Quests.weeklyBossName(clock), style = MaterialTheme.typography.titleMedium, color = Palette.Label)
                    Text(
                        if (state.week.bossDefeated) "Defeated this week" else "Every focus minute is one hit · resets Monday",
                        style = MaterialTheme.typography.bodySmall, color = Palette.Label2,
                    )
                }
                Text(if (state.week.bossDefeated) "Down" else "$hpLeft HP", style = numberStyle(15.sp), color = if (state.week.bossDefeated) Palette.Green else Palette.Red)
            }
            Gap(10.dp)
            CapsuleBar(hpLeft / Balance.WEEKLY_BOSS_HP.toFloat(), color = Palette.Red)
        }

        // Daily quests
        SectionTitle("Daily trial", action = "All", onAction = { onOpenPage(Page.Quests) })
        GroupedList {
            val qs = Quests.dailyProgress(state, clock)
            qs.forEachIndexed { i, q ->
                ListRow(
                    q.quest.title,
                    subtitle = q.quest.detail,
                    leading = { IconTile(statColor(q.quest.stat), kanji = q.quest.stat.kanji, dim = q.claimed) },
                    divider = i < qs.lastIndex,
                    titleColor = if (q.claimed) Palette.Label3 else Palette.Label,
                    onClick = { onOpenPage(Page.Quests) },
                ) {
                    if (q.claimed || q.complete) {
                        CheckCircle(q.claimed, if (q.claimed) Palette.Green else Palette.Yellow)
                    } else {
                        Text(q.label, style = MaterialTheme.typography.labelMedium, color = Palette.Label2)
                    }
                }
            }
        }

        SectionTitle("More")
        GroupedList {
            ListRow("Quests", leading = { IconTile(Palette.Orange, glyph = Glyph.Target) }, onClick = { onOpenPage(Page.Quests) }) { ValueChevron() }
            ListRow("Skill Paths", leading = { IconTile(Palette.Green, glyph = Glyph.Mountain) }, onClick = { onOpenPage(Page.Paths) }) { ValueChevron() }
            ListRow("Insights", leading = { IconTile(Palette.Blue, glyph = Glyph.Chart) }, divider = false, onClick = { onOpenPage(Page.Insights) }) { ValueChevron() }
        }
    }
}

@Composable
private fun RingLegend(label: String, value: String, unit: String, color: Color) {
    Column {
        Text(label, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = Palette.Label)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = numberStyle(20.sp), color = color)
            Text(" $unit", style = MaterialTheme.typography.labelSmall, color = color.copy(alpha = 0.8f), modifier = Modifier.padding(bottom = 3.dp))
        }
    }
}
