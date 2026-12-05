package com.choicky.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.choicky.app.ui.components.HoldButton
import com.choicky.app.ui.components.IconTile
import com.choicky.app.ui.components.ListRow
import com.choicky.app.ui.components.PrimaryButton
import com.choicky.app.ui.components.RowGap
import com.choicky.app.ui.components.ScreenHeader
import com.choicky.app.ui.components.SectionTitle
import com.choicky.app.ui.components.StatRadar
import com.choicky.app.ui.components.Tag
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.numberStyle
import com.choicky.app.ui.theme.statColor
import com.choicky.core.Balance
import com.choicky.core.Clock
import com.choicky.core.Content
import com.choicky.core.GameState
import com.choicky.core.Stat

@Composable
fun PathsScreen(state: GameState, clock: Clock, actions: ChoickyActions, onBack: (() -> Unit)? = null) {
    ScreenColumn {
        if (onBack != null) PageTop(onBack)
        ScreenHeader("Paths", overline = "Level ${state.level} · ${state.rank.letter}-Rank")

        // Status window
        GlassCard(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                StatRadar(Stat.entries.associateWith { state.statLevel(it) }, size = 210.dp)
            }
            Gap(6.dp)
            Stat.entries.forEach { stat ->
                val xp = state.statXp[stat] ?: 0L
                val color = statColor(stat)
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconTile(color, kanji = stat.kanji, size = 28.dp)
                    RowGap(12.dp)
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stat.title, style = MaterialTheme.typography.titleSmall, color = Palette.Label, modifier = Modifier.weight(1f))
                            if (stat in state.focusStats) {
                                Tag("Focus", color)
                                RowGap(8.dp)
                            }
                            Text("Lv ${state.statLevel(stat)}", style = numberStyle(14.sp), color = color)
                        }
                        Gap(5.dp)
                        CapsuleBar(Balance.statProgress(xp), color = color, height = 5.dp)
                    }
                }
            }
        }

        SectionTitle("Skill path")
        val active = state.activePath
        val path = active?.let { Content.path(it.pathId) }
        if (active != null && path != null) {
            val color = statColor(path.stat)
            val day = active.checkIns.size
            val checkedToday = clock.iso in active.checkIns
            GlassCard(Modifier.fillMaxWidth(), accent = color) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(color, kanji = path.kanji, size = 52.dp)
                    RowGap(14.dp)
                    Column(Modifier.weight(1f)) {
                        Text(path.title, style = MaterialTheme.typography.titleLarge, color = Palette.Label)
                        Text("Mentor: ${path.mentor.displayName}", style = MaterialTheme.typography.bodySmall, color = Palette.Label2)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("$day", style = numberStyle(30.sp), color = color)
                        Text("of ${Balance.PATH_DAYS}", style = MaterialTheme.typography.labelMedium, color = Palette.Label3)
                    }
                }
                Gap(12.dp)
                CapsuleBar(day / Balance.PATH_DAYS.toFloat(), color = color)
                Gap(14.dp)
                Text(if (checkedToday) "Today · done" else "Today's training", style = MaterialTheme.typography.labelMedium, color = if (checkedToday) Palette.Green else color)
                Text(path.taskForDay(if (checkedToday) day - 1 else day), style = MaterialTheme.typography.bodyLarge, color = Palette.Label)
                Gap(14.dp)
                if (!checkedToday) {
                    PrimaryButton("I did it, off-screen", Modifier.fillMaxWidth(), color = color, glyph = Glyph.Check, sub = "+${Balance.PATH_CHECKIN_XP} XP to ${path.stat.title}") { actions.checkInPath() }
                } else {
                    Text("Come back tomorrow. Missed days don't reset the path; only check-ins count.", style = MaterialTheme.typography.bodySmall, color = Palette.Label2)
                }
                Gap(10.dp)
                HoldButton("Hold to leave this path", Modifier.fillMaxWidth(), color = Palette.Graphite) { actions.abandonPath() }
            }
        } else {
            GroupedList {
                Content.paths.forEachIndexed { i, p ->
                    val done = p.id in state.completedPaths
                    ListRow(
                        p.title,
                        subtitle = "${p.pitch}\n${p.mentor.displayName} · ${p.stat.title}",
                        leading = { IconTile(statColor(p.stat), kanji = p.kanji, size = 36.dp) },
                        divider = i < Content.paths.lastIndex,
                        onClick = { actions.startPath(p.id) },
                    ) {
                        if (done) Tag("Mastered", Palette.Yellow) else ActionButton("Begin", kind = ButtonKind.Tinted, color = statColor(p.stat), compact = true) { actions.startPath(p.id) }
                    }
                }
            }
            GroupFooter("Pick one path. Doing one habit well beats juggling five. Each path is ${Balance.PATH_DAYS} check-ins, and it steps up each week.")
        }

        SectionTitle("Training log")
        Text(
            "Log it after you do it, away from the screen. Honour system: the only person you can cheat here is you.",
            style = MaterialTheme.typography.bodySmall, color = Palette.Label2, modifier = Modifier.padding(start = 2.dp, bottom = 10.dp),
        )
        Content.actions.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { a ->
                    val count = state.today.actionsLogged[a.id] ?: 0
                    val capped = count >= a.dailyCap
                    val color = statColor(a.stat)
                    GlassCard(
                        Modifier.weight(1f).padding(bottom = 10.dp),
                        padding = 14.dp,
                        accent = if (count > 0) color else null,
                        onClick = if (capped) null else ({ actions.logAction(a.id) }),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconTile(color, kanji = a.stat.kanji, size = 26.dp, dim = capped)
                            Box(Modifier.weight(1f))
                            if (count > 0) GlyphIcon(Glyph.Check, Palette.Green, size = 13.dp)
                            Text(" $count/${a.dailyCap}", style = numberStyle(13.sp, androidx.compose.ui.text.font.FontWeight.Medium), color = Palette.Label3)
                        }
                        Gap(8.dp)
                        Text(a.title, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp), color = if (capped) Palette.Label3 else Palette.Label, minLines = 2, maxLines = 3)
                        Gap(4.dp)
                        Text("+${a.xp} XP", style = numberStyle(13.sp), color = if (capped) Palette.Label3 else Palette.Yellow)
                    }
                }
                if (row.size == 1) Box(Modifier.weight(1f))
            }
        }

        SectionTitle("Titles")
        GroupedList {
            state.titles.forEachIndexed { i, title ->
                val equipped = title == state.equippedTitle
                ListRow(
                    title,
                    divider = i < state.titles.lastIndex,
                    titleColor = if (equipped) Palette.Yellow else Palette.Label,
                    onClick = if (equipped) null else ({ actions.equipTitle(title) }),
                ) {
                    if (equipped) GlyphIcon(Glyph.Check, Palette.Accent, size = 18.dp) else Text("Equip", style = MaterialTheme.typography.bodyMedium, color = Palette.Accent)
                }
            }
        }
        GroupFooter("Earn titles from ranks, streaks, bosses and mastered paths.")
    }
}
