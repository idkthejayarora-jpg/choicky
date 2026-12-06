package com.choicky.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.ui.ScreenTime
import com.choicky.app.ui.ScreenTimeActions
import com.choicky.app.ui.TrackedApp
import com.choicky.app.ui.components.CheckCircle
import com.choicky.app.ui.components.ContinuousShape
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.GlassCard
import com.choicky.app.ui.components.GlassSwitch
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.GroupFooter
import com.choicky.app.ui.components.GroupHeader
import com.choicky.app.ui.components.GroupedList
import com.choicky.app.ui.components.IconTile
import com.choicky.app.ui.components.ListRow
import com.choicky.app.ui.components.RowGap
import com.choicky.app.ui.components.UsageBar
import com.choicky.app.ui.components.ValueChevron
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.numberStyle
import com.choicky.core.Nudge

/*
 * The screen-time nudge: one notification when social apps pass a daily
 * limit. These screens only show and change its settings; the check itself
 * runs in the background (service/NudgeReceiver).
 */

private val AppColors = listOf(Palette.Orange, Palette.Purple, Palette.Cyan)

/** The counted apps used today, most first. */
private fun usedApps(st: ScreenTime): List<TrackedApp> =
    st.apps.filter { it.counted && it.minutesToday > 0 }.sortedByDescending { it.minutesToday }

/** Bar segments: the three biggest apps in colour, everything else in grey. */
private fun segments(used: List<TrackedApp>): List<Pair<Float, Color>> {
    val top = used.take(3).mapIndexed { i, a -> a.minutesToday.toFloat() to AppColors[i] }
    val rest = used.drop(3).sumOf { it.minutesToday }
    return if (rest > 0) top + (rest.toFloat() to Palette.Graphite) else top
}

/** Today's total against the limit, with the per-app bar and a legend. */
@Composable
private fun UsageSummary(st: ScreenTime) {
    val used = usedApps(st)
    val total = st.countedMinutes
    Row(verticalAlignment = Alignment.Bottom) {
        Text(Nudge.duration(total), style = numberStyle(30.sp), color = if (total >= st.limitMinutes) Palette.Orange else Palette.Label)
        RowGap(8.dp)
        Text(
            "of ${Nudge.duration(st.limitMinutes)} on social apps today",
            style = MaterialTheme.typography.bodySmall,
            color = Palette.Label2,
            modifier = Modifier.padding(bottom = 5.dp),
        )
    }
    Gap(12.dp)
    UsageBar(segments(used), st.limitMinutes.toFloat())
    if (used.isNotEmpty()) {
        Gap(10.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            used.take(3).forEachIndexed { i, a ->
                if (i > 0) RowGap(14.dp)
                Box(Modifier.size(8.dp).clip(CircleShape).background(AppColors[i]))
                RowGap(5.dp)
                Text("${a.name} ${Nudge.duration(a.minutesToday)}", style = MaterialTheme.typography.bodySmall, color = Palette.Label2, maxLines = 1)
            }
        }
    }
}

/** The card on the You tab: today's numbers when the nudge is on, a way in when it isn't. */
@Composable
fun ScreenTimeCard(st: ScreenTime, onClick: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), onClick = onClick) {
        if (st.active) {
            UsageSummary(st)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(Palette.Orange, size = 40.dp, glyph = Glyph.Hourglass)
                RowGap(14.dp)
                Column(Modifier.weight(1f)) {
                    Text("Screen-time nudge", style = MaterialTheme.typography.titleMedium, color = Palette.Label)
                    val (line, color) = when {
                        !st.enabled -> "A notification when social apps pass a daily limit you set." to Palette.Label2
                        !st.usageAccess -> "Needs Usage Access to work." to Palette.Orange
                        else -> "Needs permission to send notifications." to Palette.Orange
                    }
                    Text(line, style = MaterialTheme.typography.bodySmall, color = color)
                }
                ValueChevron(if (st.enabled) "Fix" else "Off")
            }
        }
    }
}

@Composable
private fun Status(on: Boolean) {
    if (on) ValueChevron("On") else ValueChevron("Allow", Palette.Red)
}

/** Turn the nudge on or off, grant what it needs, set the limit and choose which apps count. */
@Composable
fun ScreenTimeScreen(st: ScreenTime, actions: ScreenTimeActions, onBack: () -> Unit) {
    ScreenColumn(bottomSpace = 40.dp) {
        PageTop(onBack)
        Text("Screen-time nudge", style = MaterialTheme.typography.displaySmall, color = Palette.Label, modifier = Modifier.padding(top = 10.dp))
        Text(
            "When the social apps on this phone pass your daily limit, Choicky sends a notification. " +
                "It reminds you every ${Nudge.REPEAT_EVERY} minutes after that, at most ${Nudge.MAX_PER_DAY} times a day. Nothing is blocked.",
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.Label2,
            modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
        )
        GroupedList {
            ListRow("Nudge me", leading = { IconTile(Palette.Orange, glyph = Glyph.Bell) }, divider = false) {
                GlassSwitch(st.enabled, actions::setEnabled)
            }
        }
        if (!st.enabled) return@ScreenColumn

        GroupHeader("Permissions")
        GroupedList {
            ListRow("Usage Access", subtitle = "How long each app was open", leading = { IconTile(Palette.Blue, glyph = Glyph.Eye) }, onClick = actions::openUsageAccess) {
                Status(st.usageAccess)
            }
            ListRow("Notifications", leading = { IconTile(Palette.Red, glyph = Glyph.Bell) }, divider = false, onClick = actions::requestNotifications) {
                Status(st.notifications)
            }
        }
        GroupFooter("Usage data stays on this phone. It is never sent to the server.")

        GroupHeader("Daily limit")
        ChipFlow {
            Nudge.LIMITS.forEach { m -> ChoiceChip(Nudge.duration(m), st.limitMinutes == m, color = Palette.Orange) { actions.setLimit(m) } }
        }

        if (!st.usageAccess) return@ScreenColumn

        GroupHeader("Today")
        GlassCard(Modifier.fillMaxWidth()) { UsageSummary(st) }

        GroupHeader("Counted apps")
        if (st.apps.isEmpty()) {
            GroupFooter("None of the social apps Choicky knows about are installed on this phone.")
        } else {
            GroupedList {
                st.apps.forEachIndexed { i, a ->
                    ListRow(
                        a.name,
                        subtitle = if (a.minutesToday > 0) "${Nudge.duration(a.minutesToday)} today" else "Not opened today",
                        leading = { AppIcon(a.name, a.icon) },
                        divider = i < st.apps.lastIndex,
                        onClick = { actions.setCounted(a.pkg, !a.counted) },
                    ) { CheckCircle(a.counted, Palette.Orange) }
                }
            }
            GroupFooter(
                "Untick an app to stop counting it, say if you use YouTube for lectures. " +
                    "Choicky checks about every 15 minutes, so a nudge can come a few minutes after you pass the limit.",
            )
        }
    }
}

@Composable
fun AppIcon(name: String, icon: ImageBitmap?, size: Dp = 32.dp) {
    val shape = ContinuousShape(size * 0.24f)
    if (icon != null) {
        Image(icon, contentDescription = null, modifier = Modifier.size(size).clip(shape))
    } else {
        Box(Modifier.size(size).clip(shape).background(Palette.Raised), contentAlignment = Alignment.Center) {
            Text(name.take(1).uppercase(), color = Palette.Label2, fontWeight = FontWeight.Bold)
        }
    }
}
