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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.ui.ChoickyActions
import com.choicky.app.ui.UiEnv
import com.choicky.app.ui.components.BigNumber
import com.choicky.app.ui.components.Companion
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.GhostButton
import com.choicky.app.ui.components.GlassCard
import com.choicky.app.ui.components.GlowBar
import com.choicky.app.ui.components.KanjiSeal
import com.choicky.app.ui.components.KiChip
import com.choicky.app.ui.components.NeonButton
import com.choicky.app.ui.components.Pill
import com.choicky.app.ui.components.RowGap
import com.choicky.app.ui.components.SectionHeader
import com.choicky.app.ui.components.SpeechBubble
import com.choicky.app.ui.components.TwinRing
import com.choicky.app.ui.components.formatMinutes
import com.choicky.app.ui.theme.LocalDisplayFont
import com.choicky.app.ui.theme.Palette
import com.choicky.core.Balance
import com.choicky.core.Chapter
import com.choicky.core.Clock
import com.choicky.core.Content
import com.choicky.core.GameEngine
import com.choicky.core.GameState
import com.choicky.core.Quests
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun SanctuaryScreen(
    state: GameState,
    clock: Clock,
    env: UiEnv,
    actions: ChoickyActions,
    onOpenTab: (Tab) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStory: (Chapter) -> Unit,
) {
    val mood = GameEngine.mood(state, clock)
    var lineSeed by remember { mutableIntStateOf(clock.date.dayOfYear) }
    val t = state.today
    val budget = state.settings.hollowBudgetMinutes

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp),
    ) {
        Gap(10.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(state.heroName, style = MaterialTheme.typography.headlineSmall, color = Palette.Text)
                Text(state.equippedTitle, style = MaterialTheme.typography.labelMedium, color = Palette.Sakura)
            }
            KiChip(state.ki)
            RowGap(10.dp)
            Box(Modifier.size(40.dp)) {
                GlassCard(padding = 0.dp, onClick = onOpenSettings, modifier = Modifier.size(40.dp)) {
                    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                        Text("設", color = Palette.TextDim, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Gap(14.dp)

        // Level / rank / streak
        GlassCard(Modifier.fillMaxWidth(), accent = Palette.Gold) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RankBadge(state.rank.letter)
                RowGap(14.dp)
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("LV", style = MaterialTheme.typography.labelLarge, color = Palette.Gold)
                        RowGap(4.dp)
                        Text("${state.level}", fontFamily = LocalDisplayFont.current, fontWeight = FontWeight.Bold, fontSize = 34.sp, color = Palette.Text)
                        RowGap(8.dp)
                        Text(state.rank.title, style = MaterialTheme.typography.bodySmall, color = Palette.TextDim, modifier = Modifier.padding(bottom = 7.dp))
                    }
                    GlowBar(Balance.levelProgress(state.xp), brush = Palette.goldGradient, height = 8.dp)
                    Gap(4.dp)
                    val into = state.xp - Balance.xpForLevel(state.level)
                    Text("$into / ${Balance.xpStep(state.level)} XP", style = MaterialTheme.typography.labelSmall, color = Palette.TextMuted)
                }
                RowGap(14.dp)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("炎", fontSize = 22.sp, color = Palette.Ember, fontWeight = FontWeight.Bold)
                    Text("${state.streak.current}", fontFamily = LocalDisplayFont.current, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Palette.Text)
                    Text("盾 ${state.streak.shields}", style = MaterialTheme.typography.labelSmall, color = Palette.Cyan)
                }
            }
        }

        if (!env.permissions.guardianReady) {
            Gap(12.dp)
            GlassCard(Modifier.fillMaxWidth(), accent = Palette.Danger, onClick = onOpenSettings) {
                Text("THE GATE IS DOWN", style = MaterialTheme.typography.labelLarge, color = Palette.Danger)
                Text(
                    "Choicky needs Usage Access and Display-over-apps to guard your Hollow apps. Tap to fix.",
                    style = MaterialTheme.typography.bodyMedium, color = Palette.TextDim,
                )
            }
        }

        val chapter = GameEngine.nextUnseenChapter(state)
        if (chapter != null) {
            Gap(12.dp)
            GlassCard(Modifier.fillMaxWidth(), accent = Palette.Violet, onClick = { onOpenStory(chapter) }) {
                Text("NEW CHAPTER", style = MaterialTheme.typography.labelMedium, color = Palette.Violet)
                Text(chapter.title, style = MaterialTheme.typography.titleMedium, color = Palette.Text)
            }
        }

        // Companion
        Gap(8.dp)
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            SpeechBubble(Content.companionLine(mood, lineSeed), Modifier.padding(horizontal = 18.dp))
            Companion(stage = state.stage, mood = mood, size = 220.dp, onTap = { lineSeed++ })
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(state.companionName, style = MaterialTheme.typography.headlineSmall, color = Palette.Text)
                RowGap(8.dp)
                Pill(state.stage.title.uppercase(), Palette.Sakura)
            }
        }
        Gap(14.dp)

        // Today
        GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TwinRing(
                    outer = t.hollowMinutes / budget.coerceAtLeast(1).toFloat(),
                    inner = t.focusMinutes / 50f,
                    outerOver = t.hollowMinutes > budget,
                    size = 150.dp,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            formatMinutes(t.hollowMinutes), fontFamily = LocalDisplayFont.current, fontWeight = FontWeight.Bold,
                            fontSize = 26.sp, color = if (t.hollowMinutes > budget) Palette.Danger else Palette.Text,
                        )
                        Text("/ ${formatMinutes(budget)}", style = MaterialTheme.typography.labelMedium, color = Palette.TextDim)
                        Text("HOLLOW", style = MaterialTheme.typography.labelSmall, color = Palette.TextMuted)
                    }
                }
                RowGap(16.dp)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigNumber(formatMinutes(t.screenMinutes), "Screen / ${formatMinutes(state.settings.screenGoalMinutes)} goal",
                        color = if (t.screenMinutes > state.settings.screenGoalMinutes) Palette.Ember else Palette.Text)
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        BigNumber("${t.focusMinutes}", "Focus min", color = Palette.Cyan)
                        BigNumber("${t.resists}", "Resists", color = Palette.Sakura)
                    }
                    BigNumber("${t.pickups}", "Pickups")
                }
            }
        }
        Gap(14.dp)

        NeonButton(
            if (state.focus != null) "Return to the Dojo" else "Enter the Dojo",
            Modifier.fillMaxWidth(),
            brush = Palette.focusGradient,
            glow = Palette.Cyan,
            sub = if (state.focus != null) "Session in progress" else "Seal your Hollow apps and train",
        ) { onOpenTab(Tab.DOJO) }
        Gap(10.dp)
        GhostButton("Log real-world training", Modifier.fillMaxWidth(), sub = "Read, move, make, connect: earn stat XP") { onOpenTab(Tab.PATHS) }
        Gap(18.dp)

        // Weekly boss
        val bossName = Quests.weeklyBossName(clock)
        val hp = 1f - state.week.focusMinutes / Balance.WEEKLY_BOSS_HP.toFloat()
        SectionHeader("週", "Weekly Boss", Palette.Danger)
        GlassCard(Modifier.fillMaxWidth(), accent = Palette.Danger, onClick = { onOpenTab(Tab.QUESTS) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(bossName, style = MaterialTheme.typography.titleMedium, color = Palette.Text)
                    Text(
                        if (state.week.bossDefeated) "Defeated this week." else "Deal damage with focus minutes. Resets Monday.",
                        style = MaterialTheme.typography.bodySmall, color = Palette.TextDim,
                    )
                }
                Text(
                    if (state.week.bossDefeated) "撃破" else "${(hp.coerceAtLeast(0f) * Balance.WEEKLY_BOSS_HP).toInt()} HP",
                    style = MaterialTheme.typography.labelLarge, color = Palette.Danger,
                )
            }
            Gap(8.dp)
            GlowBar(hp, brush = Brush.horizontalGradient(listOf(Palette.Danger, Palette.Ember)), height = 10.dp, segments = 10)
        }
        Gap(18.dp)

        // Daily quests preview
        SectionHeader("任", "Daily Trial", Palette.Gold)
        GlassCard(Modifier.fillMaxWidth(), onClick = { onOpenTab(Tab.QUESTS) }) {
            Quests.dailyProgress(state, clock).forEach { q ->
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    KanjiSeal(q.quest.stat.kanji, com.choicky.app.ui.theme.statColor(q.quest.stat), size = 30.dp, filled = q.claimed)
                    RowGap(10.dp)
                    Column(Modifier.weight(1f)) {
                        Text(q.quest.title, style = MaterialTheme.typography.titleSmall, color = if (q.claimed) Palette.TextMuted else Palette.Text)
                        Text(q.quest.detail, style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
                    }
                    Text(
                        if (q.claimed) "✓" else if (q.complete) "CLAIM" else q.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (q.complete && !q.claimed) Palette.Gold else Palette.TextDim,
                    )
                }
            }
        }
        Gap(110.dp)
    }
}

/** Hexagonal rank crest. */
@Composable
fun RankBadge(letter: String, size: androidx.compose.ui.unit.Dp = 64.dp) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val c = Offset(this.size.width / 2, this.size.height / 2)
            val r = this.size.minDimension / 2 * 0.95f
            val p = Path()
            for (i in 0 until 6) {
                val a = PI / 6 + i * PI / 3
                val x = c.x + (cos(a) * r).toFloat()
                val y = c.y + (sin(a) * r).toFloat()
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close()
            drawPath(p, Brush.linearGradient(listOf(Palette.Night3, Palette.Night1)))
            drawPath(p, Brush.sweepGradient(listOf(Palette.Gold, Palette.Ember, Palette.Sakura, Palette.Gold), c), style = Stroke(5f))
        }
        Text(letter, fontFamily = LocalDisplayFont.current, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.5f).sp, color = Palette.Gold)
    }
}
