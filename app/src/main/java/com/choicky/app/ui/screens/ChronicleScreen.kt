package com.choicky.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.ui.UiEnv
import com.choicky.app.ui.components.CapsuleBar
import com.choicky.app.ui.components.ContinuousShape
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.GlassCard
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.GroupFooter
import com.choicky.app.ui.components.GroupedList
import com.choicky.app.ui.components.IconTile
import com.choicky.app.ui.components.ListRow
import com.choicky.app.ui.components.Metric
import com.choicky.app.ui.components.RowGap
import com.choicky.app.ui.components.ScreenHeader
import com.choicky.app.ui.components.SectionTitle
import com.choicky.app.ui.components.Segmented
import com.choicky.app.ui.components.Tag
import com.choicky.app.ui.components.ValueChevron
import com.choicky.app.ui.components.WeekBars
import com.choicky.app.ui.components.formatMinutes
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.numberStyle
import com.choicky.core.Chapter
import com.choicky.core.Clock
import com.choicky.core.Content
import com.choicky.core.GameEngine
import com.choicky.core.GameState
import java.time.LocalDate
import kotlin.math.roundToInt

private enum class Range(val label: String) { WEEK("Week"), DAY("Day") }

@Composable
fun ChronicleScreen(state: GameState, clock: Clock, env: UiEnv, onBack: (() -> Unit)? = null, onOpenStory: (Chapter) -> Unit) {
    var range by remember { mutableStateOf(Range.WEEK) }
    ScreenColumn {
        if (onBack != null) PageTop(onBack)
        ScreenHeader("Insights", overline = "Screen time")
        Segmented(Range.entries, range, { it.label }, { range = it })
        Gap(14.dp)
        if (range == Range.WEEK) WeekView(state) else DayView(state, env)

        SectionTitle("Lifetime")
        GlassCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth()) {
                StatBlock("${state.totalFocusMinutes / 60}h", "Focused", Palette.Blue, Modifier.weight(1f))
                StatBlock("${state.totalResists}", "Turned back", Palette.Mint, Modifier.weight(1f))
                StatBlock("${state.history.size}", "Days kept", Palette.Yellow, Modifier.weight(1f))
            }
        }

        SectionTitle("Story")
        val chapters = GameEngine.unlockedChapters(state)
        GroupedList {
            chapters.forEachIndexed { i, ch ->
                ListRow(
                    ch.title,
                    leading = { IconTile(Palette.Indigo, glyph = Glyph.Book) },
                    divider = i < chapters.lastIndex,
                    onClick = { onOpenStory(ch) },
                ) { ValueChevron(if (ch.id in state.seenChapters) "Replay" else "New", if (ch.id in state.seenChapters) Palette.Label3 else Palette.Indigo) }
            }
        }
        val next = Content.chapters.firstOrNull { it.unlockLevel > state.level }
        if (next != null) GroupFooter("Next chapter unlocks at level ${next.unlockLevel}.")
    }
}

@Composable
private fun WeekView(state: GameState) {
    val thisWeek = state.history.takeLast(7)
    val lastWeek = state.history.dropLast(7).takeLast(7)
    val avg = if (thisWeek.isEmpty()) null else thisWeek.map { it.screenMinutes }.average().roundToInt()
    val prevAvg = if (lastWeek.isEmpty()) null else lastWeek.map { it.screenMinutes }.average().roundToInt()
    val avgHollow = if (thisWeek.isEmpty()) null else thisWeek.map { it.hollowMinutes }.average().roundToInt()

    GlassCard(Modifier.fillMaxWidth()) {
        Text("Daily average", style = MaterialTheme.typography.bodySmall, color = Palette.Label2)
        Text(avg?.let { formatMinutes(it) } ?: formatMinutes(state.today.screenMinutes), style = numberStyle(38.sp), color = Palette.Label)
        val delta = deltaText(avg ?: 0, prevAvg, "from last week") ?: deltaText(avg ?: 0, state.baselineScreenMinutes, "vs before Choicky")
        if (avg != null && delta != null) Text(delta.first, style = MaterialTheme.typography.labelMedium, color = delta.second)
        if (avg == null) Text("Today so far. Your first full day lands here at midnight.", style = MaterialTheme.typography.labelMedium, color = Palette.Label3)
        Gap(14.dp)
        val bars = state.history.takeLast(6).map { Triple(dayLabel(it.date), it.screenMinutes, it.hollowMinutes) } +
            Triple("Today", state.today.screenMinutes, state.today.hollowMinutes)
        WeekBars(bars, state.settings.screenGoalMinutes)
        Gap(8.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Legend(Palette.Blue, "All apps")
            RowGap(14.dp)
            Legend(Palette.Orange, "Hollow")
            RowGap(14.dp)
            Legend(Palette.Green, "Goal ${formatMinutes(state.settings.screenGoalMinutes)}")
        }
    }

    SectionTitle("Before vs now")
    GlassCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            Metric(state.baselineScreenMinutes?.let { formatMinutes(it) } ?: "–", "Before", Modifier.weight(1f), size = 22)
            Metric(avg?.let { formatMinutes(it) } ?: "–", "7-day avg", Modifier.weight(1f), size = 22, color = Palette.Blue)
            val base = state.baselineScreenMinutes
            val change = if (base != null && base > 0 && avg != null) ((avg - base) * 100f / base).roundToInt() else null
            Metric(change?.let { if (it <= 0) "$it%" else "+$it%" } ?: "–", "Change", Modifier.weight(1f), size = 22,
                color = if ((change ?: 0) <= 0) Palette.Green else Palette.Orange)
        }
        Gap(10.dp)
        Text(
            "Hollow apps: ${state.baselineHollowMinutes?.let { formatMinutes(it) } ?: "–"} a day before, ${avgHollow?.let { formatMinutes(it) } ?: "–"} now. " +
                "Judge the trend over weeks, not any single day.",
            style = MaterialTheme.typography.bodySmall, color = Palette.Label2,
        )
    }
}

@Composable
private fun DayView(state: GameState, env: UiEnv) {
    val t = state.today
    GlassCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            Metric(formatMinutes(t.screenMinutes), "Screen time", Modifier.weight(1.3f), size = 26)
            Metric("${t.pickups}", "Pickups", Modifier.weight(1f), size = 26)
            Metric("${t.gateEncounters}", "Gate visits", Modifier.weight(1f), size = 26)
        }
        Gap(14.dp)
        val rate = if (t.gateEncounters == 0) 0f else t.resists / t.gateEncounters.toFloat()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Turned back", style = MaterialTheme.typography.bodySmall, color = Palette.Label2, modifier = Modifier.weight(1f))
            Text("${(rate * 100).roundToInt()}%", style = numberStyle(15.sp), color = Palette.Mint)
        }
        Gap(6.dp)
        CapsuleBar(rate, color = Palette.Mint)
        Gap(6.dp)
        Text("${t.resists} of ${t.gateEncounters} Gate encounters ended with you turning back.", style = MaterialTheme.typography.bodySmall, color = Palette.Label3)
    }

    SectionTitle("Most used")
    val usage = env.usage
    if (usage == null || usage.perApp.isEmpty()) {
        GlassCard(Modifier.fillMaxWidth()) {
            Text(
                if (env.permissions.usageAccess) "No app usage recorded yet today." else "Allow Usage Access in Settings to see time per app.",
                style = MaterialTheme.typography.bodyMedium, color = Palette.Label2,
            )
        }
        return
    }
    val top = usage.perApp.entries.filter { it.value >= 60_000L }.sortedByDescending { it.value }.take(10)
    val maxMs = top.firstOrNull()?.value?.coerceAtLeast(1L) ?: 1L
    val labels = env.apps.associateBy { it.pkg }
    GroupedList {
        top.forEachIndexed { i, (pkg, ms) ->
            val app = labels[pkg]
            val hollow = pkg in state.hollowApps
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val icon = app?.icon
                    val shape = ContinuousShape(8.dp)
                    if (icon != null) {
                        Image(icon, contentDescription = null, modifier = Modifier.size(30.dp).clip(shape))
                    } else {
                        Box(Modifier.size(30.dp).clip(shape).background(Palette.Raised), contentAlignment = Alignment.Center) {
                            Text((app?.label ?: pkg).take(1).uppercase(), color = Palette.Label2, fontWeight = FontWeight.Bold)
                        }
                    }
                    RowGap(12.dp)
                    Text(app?.label ?: pkg.substringAfterLast('.'), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), color = Palette.Label, modifier = Modifier.weight(1f), maxLines = 1)
                    if (hollow) {
                        Tag("Hollow", Palette.Orange)
                        RowGap(8.dp)
                    }
                    Text(formatMinutes((ms / 60_000L).toInt()), style = numberStyle(15.sp, FontWeight.SemiBold), color = Palette.Label2)
                }
                Gap(7.dp)
                CapsuleBar(ms / maxMs.toFloat(), Modifier.padding(start = 42.dp), color = if (hollow) Palette.Orange else Palette.Blue, height = 4.dp)
            }
            if (i < top.lastIndex) Box(Modifier.padding(start = 58.dp).fillMaxWidth().size(height = 0.8.dp, width = 0.dp).background(Palette.Separator))
        }
    }
}

@Composable
private fun Legend(color: androidx.compose.ui.graphics.Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(ContinuousShape(2.dp)).background(color))
        RowGap(5.dp)
        Text(text, style = MaterialTheme.typography.labelMedium, color = Palette.Label2)
    }
}

private fun dayLabel(iso: String): String = runCatching {
    LocalDate.parse(iso).dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
}.getOrDefault(iso.takeLast(2))
