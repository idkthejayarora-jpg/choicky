package com.choicky.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.ui.UiEnv
import com.choicky.app.ui.components.BigNumber
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.GlassCard
import com.choicky.app.ui.components.GlowBar
import com.choicky.app.ui.components.Pill
import com.choicky.app.ui.components.RowGap
import com.choicky.app.ui.components.SectionHeader
import com.choicky.app.ui.components.WeekBars
import com.choicky.app.ui.components.formatMinutes
import com.choicky.app.ui.theme.LocalDisplayFont
import com.choicky.app.ui.theme.Palette
import com.choicky.core.Chapter
import com.choicky.core.Clock
import com.choicky.core.GameEngine
import com.choicky.core.GameState
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun ChronicleScreen(state: GameState, clock: Clock, env: UiEnv, onOpenStory: (Chapter) -> Unit) {
    val recent = state.history.takeLast(7)
    val avgScreen = if (recent.isEmpty()) null else recent.map { it.screenMinutes }.average().roundToInt()
    val avgHollow = if (recent.isEmpty()) null else recent.map { it.hollowMinutes }.average().roundToInt()
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Gap(12.dp)
        SectionHeader("録", "Chronicle", Palette.Cyan)

        GlassCard(Modifier.fillMaxWidth(), accent = Palette.Cyan) {
            Text("BEFORE vs NOW", style = MaterialTheme.typography.labelMedium, color = Palette.Cyan)
            Gap(8.dp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                BigNumber(state.baselineScreenMinutes?.let { formatMinutes(it) } ?: "–", "Baseline / day")
                BigNumber(avgScreen?.let { formatMinutes(it) } ?: "–", "7-day avg", color = Palette.Cyan)
                val delta = if (state.baselineScreenMinutes != null && avgScreen != null && state.baselineScreenMinutes!! > 0) {
                    ((avgScreen - state.baselineScreenMinutes!!) * 100f / state.baselineScreenMinutes!!).roundToInt()
                } else {
                    null
                }
                BigNumber(
                    delta?.let { if (it <= 0) "$it%" else "+$it%" } ?: "–", "Change",
                    color = if ((delta ?: 0) <= 0) Palette.Jade else Palette.Ember,
                )
            }
            Gap(8.dp)
            Text(
                if (recent.isEmpty()) "Your first full day lands in the Chronicle at midnight. The baseline is what your phone recorded before you started."
                else "Hollow apps: ${state.baselineHollowMinutes?.let { formatMinutes(it) } ?: "–"} before, ${avgHollow?.let { formatMinutes(it) } ?: "–"} now. " +
                    "Judge the trend over weeks, not any single day.",
                style = MaterialTheme.typography.bodySmall, color = Palette.TextDim,
            )
        }
        Gap(14.dp)

        GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("LAST 7 DAYS", style = MaterialTheme.typography.labelMedium, color = Palette.Text, modifier = Modifier.weight(1f))
                Pill("HOLLOW", Palette.Sakura)
                RowGap(6.dp)
                Pill("GOAL", Palette.Gold)
            }
            Gap(10.dp)
            val bars = state.history.takeLast(6).map { Triple(dayLabel(it.date), it.screenMinutes, it.hollowMinutes) } +
                Triple("Now", state.today.screenMinutes, state.today.hollowMinutes)
            WeekBars(bars, state.settings.screenGoalMinutes)
        }
        Gap(14.dp)

        SectionHeader("今", "Today by App", Palette.Sakura)
        val usage = env.usage
        if (usage == null || usage.perApp.isEmpty()) {
            GlassCard(Modifier.fillMaxWidth()) {
                Text(
                    if (env.permissions.usageAccess) "No app usage recorded yet today." else "Grant Usage Access in Settings to see per-app time.",
                    style = MaterialTheme.typography.bodyMedium, color = Palette.TextDim,
                )
            }
        } else {
            val top = usage.perApp.entries.sortedByDescending { it.value }.take(10)
            val maxMs = top.first().value.coerceAtLeast(1L)
            GlassCard(Modifier.fillMaxWidth()) {
                top.forEach { (pkg, ms) ->
                    val app = env.apps.firstOrNull { it.pkg == pkg }
                    val hollow = pkg in state.hollowApps
                    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        val icon = app?.icon
                        if (icon != null) {
                            Image(icon, contentDescription = null, modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)))
                        } else {
                            Box(Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(Palette.Night3), contentAlignment = Alignment.Center) {
                                Text((app?.label ?: pkg).take(1).uppercase(), color = Palette.TextDim, fontWeight = FontWeight.Bold)
                            }
                        }
                        RowGap(12.dp)
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(app?.label ?: pkg.substringAfterLast('.'), style = MaterialTheme.typography.titleSmall, color = Palette.Text, modifier = Modifier.weight(1f), maxLines = 1)
                                if (hollow) Pill("HOLLOW", Palette.Sakura)
                                RowGap(8.dp)
                                Text(formatMinutes((ms / 60_000L).toInt()), style = MaterialTheme.typography.labelLarge, color = Palette.Text)
                            }
                            Gap(4.dp)
                            GlowBar(
                                ms / maxMs.toFloat(),
                                brush = if (hollow) Brush.horizontalGradient(listOf(Palette.Sakura, Palette.Violet)) else Brush.horizontalGradient(listOf(Palette.Cyan, Palette.Violet)),
                                height = 5.dp,
                            )
                        }
                    }
                }
            }
        }
        Gap(14.dp)

        SectionHeader("歴", "Lifetime", Palette.Gold)
        GlassCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                StatBlock("${state.totalFocusMinutes / 60}h", "Focused", Palette.Cyan)
                StatBlock("${state.totalResists}", "Resists", Palette.Sakura)
                StatBlock("${state.history.size}", "Days kept", Palette.Gold)
            }
            Gap(12.dp)
            val enc = state.today.gateEncounters
            val rate = if (enc == 0) 0f else state.today.resists / enc.toFloat()
            Text("TODAY'S RESIST RATE", style = MaterialTheme.typography.labelSmall, color = Palette.TextMuted)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${(rate * 100).roundToInt()}%", fontFamily = LocalDisplayFont.current, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = Palette.Text)
                RowGap(12.dp)
                GlowBar(rate, Modifier.weight(1f), brush = Brush.horizontalGradient(listOf(Palette.Sakura, Palette.Gold)), height = 8.dp)
            }
            Text("${state.today.resists} of $enc Gate encounters ended with you turning back.", style = MaterialTheme.typography.bodySmall, color = Palette.TextDim)
        }
        Gap(14.dp)

        SectionHeader("話", "Story", Palette.Violet)
        GameEngine.unlockedChapters(state).forEach { ch ->
            GlassCard(Modifier.fillMaxWidth().padding(bottom = 8.dp), padding = 14.dp, onClick = { onOpenStory(ch) }) {
                Text(ch.title, style = MaterialTheme.typography.titleSmall, color = Palette.Text)
                Text("Replay", style = MaterialTheme.typography.labelSmall, color = Palette.Violet)
            }
        }
        val next = com.choicky.core.Content.chapters.firstOrNull { it.unlockLevel > state.level }
        if (next != null) {
            Text("Next chapter unlocks at level ${next.unlockLevel}.", style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
        }
        Gap(110.dp)
    }
}

private fun dayLabel(iso: String): String = runCatching {
    LocalDate.parse(iso).dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
}.getOrDefault(iso.takeLast(2))
