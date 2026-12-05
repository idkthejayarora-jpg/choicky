package com.choicky.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.ui.AppInfo
import com.choicky.app.ui.components.ContinuousShape
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.Hairline
import com.choicky.app.ui.components.lerpColor
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.numberStyle
import com.choicky.core.Clock
import com.choicky.core.GameState
import com.choicky.core.Rank
import com.choicky.core.UsageSnapshot
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The standard scrolling page: side margins, a readable max width, and room for the floating tab bar. */
@Composable
fun ScreenColumn(
    modifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    bottomSpace: Dp = 116.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
            horizontalAlignment = horizontalAlignment,
        ) {
            Gap(6.dp)
            content()
            Gap(bottomSpace)
        }
    }
}

/** "Saturday 5 December", the overline on summary screens. */
fun dateLine(clock: Clock): String = clock.date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault()))

/** Rank crest: a metal squircle, steel for the low ranks and gold for A and S. */
@Composable
fun RankBadge(rank: Rank, size: Dp = 56.dp) {
    val top: Color
    val bottom: Color
    when (rank) {
        Rank.S -> { top = Color(0xFFFFE9A8); bottom = Color(0xFFB8862B) }
        Rank.A -> { top = Color(0xFFFFE08A); bottom = Color(0xFF9E7A2E) }
        Rank.B -> { top = Color(0xFF9FD8FF); bottom = Color(0xFF1F5FA8) }
        Rank.C -> { top = Color(0xFFB3B8FF); bottom = Color(0xFF3F3DB0) }
        else -> { top = Color(0xFFD8DEE8); bottom = Color(0xFF5C6577) }
    }
    val shape = ContinuousShape(size * 0.3f)
    Box(
        Modifier
            .size(size)
            .clip(shape)
            .background(Brush.linearGradient(listOf(top, bottom)))
            .border(Hairline, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.7f), Color.White.copy(alpha = 0.1f))), shape),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(size * 0.82f).clip(ContinuousShape(size * 0.25f)).background(Palette.Base.copy(alpha = 0.82f)), contentAlignment = Alignment.Center) {
            Text(rank.letter, style = numberStyle((size.value * 0.46f).sp), color = lerpColor(top, Color.White, 0.25f))
        }
    }
}

/** One coloured slice of the Hollow usage bar. */
data class UsageSlice(val label: String, val minutes: Int, val color: Color)

private val sliceColors = listOf(Palette.Orange, Palette.Purple, Palette.Cyan)

/**
 * Splits today's Hollow minutes into the three biggest apps plus "Other",
 * like the per-app bar in Screen Time. Falls back to one slice when the OS
 * hasn't given per-app numbers yet.
 */
fun hollowSlices(state: GameState, usage: UsageSnapshot?, apps: List<AppInfo>): List<UsageSlice> {
    val total = state.today.hollowMinutes
    val per = usage?.perApp.orEmpty()
        .filterKeys { it in state.hollowApps }
        .mapValues { (it.value / 60_000L).toInt() }
        .filterValues { it > 0 }
        .entries.sortedByDescending { it.value }
    if (per.isEmpty()) return if (total > 0) listOf(UsageSlice("Hollow apps", total, Palette.Orange)) else emptyList()
    val labels = apps.associate { it.pkg to it.label }
    val top = per.take(3).mapIndexed { i, e -> UsageSlice(labels[e.key] ?: e.key.substringAfterLast('.'), e.value, sliceColors[i]) }
    val rest = (total - top.sumOf { it.minutes }).coerceAtLeast(per.drop(3).sumOf { it.value })
    return if (rest > 0) top + UsageSlice("Other", rest, Palette.Graphite) else top
}

/** Average of the last [days] completed days, or null with no history. */
fun recentAverage(state: GameState, days: Int = 7, pick: (com.choicky.core.DaySummary) -> Int): Int? {
    val recent = state.history.takeLast(days)
    return if (recent.isEmpty()) null else recent.sumOf(pick) / recent.size
}

/** "↓ 23% vs 7-day avg" style comparison; lower is better for screen time. */
fun deltaText(now: Int, before: Int?, label: String): Pair<String, Color>? {
    if (before == null || before <= 0) return null
    val pct = ((now - before) * 100f / before).toInt()
    return when {
        pct <= -1 -> "↓ ${-pct}% $label" to Palette.Green
        pct >= 1 -> "↑ $pct% $label" to Palette.Orange
        else -> "Level with $label" to Palette.Label2
    }
}
