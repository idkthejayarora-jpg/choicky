package com.choicky.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.choicky.app.net.Outgoing
import com.choicky.app.net.SocialActions
import com.choicky.app.net.SocialState
import com.choicky.app.ui.components.Avatar
import com.choicky.app.ui.components.BarButton
import com.choicky.app.ui.components.Divider
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.HGap
import com.choicky.app.ui.components.LocalInsets
import com.choicky.app.ui.components.NavBar
import com.choicky.app.ui.components.RoundButton
import com.choicky.app.ui.components.Spinner
import com.choicky.app.ui.components.groupFill
import com.choicky.app.ui.components.rim
import com.choicky.app.ui.components.tap
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import com.choicky.core.Clock
import com.choicky.core.social.PlanInvite
import com.choicky.core.social.SocialLimits
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/*
 * What a conversation is made of, whoever it's with: days, lines, what's still on its way, and
 * the box you write in. Used by the chat with a match and a plan's group chat.
 */

/** One line of a chat. [name] and [photo] only in a group, where you need telling who it is. */
data class ChatLine(
    val id: Long,
    val from: String,
    val body: String,
    val at: String,
    val name: String? = null,
    val photo: String? = null,
    val plan: PlanInvite? = null,
)

sealed interface ChatRow {
    val key: String

    data class Day(val label: String, override val key: String) : ChatRow

    /** [first] and [last] of a run: lines by one person within a few minutes. The name goes on the first, the time on the last. */
    data class Line(val line: ChatLine, val first: Boolean, val last: Boolean) : ChatRow {
        override val key get() = "line:${line.id}"
    }

    data class Waiting(val out: Outgoing) : ChatRow {
        override val key get() = "waiting:${out.key}"
    }
}

private val RUN: Duration = Duration.ofMinutes(5)

/** Lines grouped by day and by who's talking, then whatever hasn't been sent yet. */
fun chatRows(lines: List<ChatLine>, waiting: List<Outgoing>, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<ChatRow> = buildList {
    val times = lines.map { l -> runCatching { Instant.parse(l.at) }.getOrDefault(Instant.EPOCH) }
    val days = times.map { it.atZone(zone).toLocalDate() }
    fun joined(i: Int, j: Int) = i >= 0 && j <= lines.lastIndex && lines[i].from == lines[j].from && days[i] == days[j] && Duration.between(times[i], times[j]) <= RUN
    lines.forEachIndexed { i, l ->
        if (i == 0 || days[i] != days[i - 1]) add(ChatRow.Day(dayLabel(days[i], today), "day:${days[i]}"))
        add(ChatRow.Line(l, first = !joined(i - 1, i), last = !joined(i, i + 1)))
    }
    waiting.forEach { add(ChatRow.Waiting(it)) }
}

/** "Today", "Yesterday", "Tuesday", "12 November". */
fun dayLabel(day: LocalDate, today: LocalDate): String = when (ChronoUnit.DAYS.between(day, today)) {
    0L -> "Today"
    1L -> "Yesterday"
    in 2L..6L -> day.format(DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH))
    else -> day.format(DateTimeFormatter.ofPattern(if (day.year == today.year) "d MMMM" else "d MMMM yyyy", Locale.ENGLISH))
}

@Composable
fun DayLine(label: String) {
    Text(
        label,
        style = Ty.caption,
        color = Palette.Label3,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp).semantics { heading() },
    )
}

/** What someone said. In a group, their face and name start a run; its last line carries the time. */
@Composable
fun Bubble(row: ChatRow.Line, mine: Boolean, onPerson: ((String) -> Unit)? = null) {
    val l = row.line
    val group = l.name != null && !mine
    Row(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = if (row.first) 6.dp else 2.dp),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (group) {
            Box(Modifier.width(38.dp)) {
                if (row.last) Avatar(l.photo, l.name.orEmpty(), 30.dp, Modifier.then(if (onPerson != null) Modifier.tap { onPerson(l.from) } else Modifier))
            }
        }
        Column(horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
            if (group && row.first) Text(l.name.orEmpty(), style = Ty.footnote.copy(fontWeight = FontWeight.Medium), color = Palette.Label2, modifier = Modifier.padding(start = 14.dp, bottom = 3.dp))
            Text(
                l.body,
                style = Ty.body,
                color = if (mine) Palette.OnAccent else Palette.Label,
                modifier = Modifier.widthIn(max = 290.dp).clip(RoundedCornerShape(18.dp)).background(if (mine) Palette.Accent else Palette.Surface2).padding(horizontal = 14.dp, vertical = 8.dp),
            )
            if (row.last) Text(clockTime(l.at), style = Ty.caption, color = Palette.Label3, modifier = Modifier.padding(horizontal = 14.dp, vertical = 3.dp))
        }
    }
}

/** On its way: faint until it lands. If it didn't, it says so, with a tap to try again. */
@Composable
fun WaitingBubble(out: Outgoing, onResend: () -> Unit, onDiscard: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp), horizontalAlignment = Alignment.End) {
        Text(
            out.body,
            style = Ty.body,
            color = Palette.OnAccent,
            modifier = Modifier.widthIn(max = 290.dp).graphicsLayer { alpha = 0.6f }.clip(RoundedCornerShape(18.dp)).background(Palette.Accent)
                .then(if (out.failed) Modifier.tap(onClick = onResend) else Modifier).padding(horizontal = 14.dp, vertical = 8.dp),
        )
        if (out.failed) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Not sent.", style = Ty.footnote, color = Palette.Red)
            BarButton("Try again", onClick = onResend)
            BarButton("Delete", color = Palette.Label2, onClick = onDiscard)
        }
    }
}

/** The message box. [leading] sits before it. Sending empties it at once: the outbox keeps the words until they land. */
@Composable
fun Composer(draft: String, onDraft: (String) -> Unit, onSend: () -> Unit, placeholder: String = "Message", leading: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.Bottom) {
        if (leading != null) {
            leading()
            HGap(6.dp)
        }
        Box(
            Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(groupFill).rim(RoundedCornerShape(24.dp)).padding(horizontal = 18.dp, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (draft.isEmpty()) Text(placeholder, style = Ty.body, color = Palette.Label3)
            BasicTextField(
                draft,
                { onDraft(it.take(SocialLimits.MESSAGE_MAX)) },
                textStyle = Ty.body.copy(color = Palette.Label),
                cursorBrush = SolidColor(Palette.Accent),
                maxLines = 5,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        HGap(6.dp)
        val ready = draft.isNotBlank()
        RoundButton(
            Glyph.Send,
            size = 44.dp,
            background = if (ready) Palette.Accent else Palette.Surface2,
            tint = if (ready) Palette.OnAccent else Palette.Label3,
            iconSize = 20.dp,
            enabled = ready,
            description = "Send",
            onClick = onSend,
        )
    }
}

/** Keeps the end of a chat in view: on a new line, and when the keyboard comes up. [count] is every item in the list. */
@Composable
fun KeepAtEnd(list: LazyListState, count: Int) {
    val keyboard = LocalInsets.current.ime
    LaunchedEffect(count, keyboard) { if (count > 0) list.animateScrollToItem(count - 1) }
}

/** The group chat of a plan you're on, for what a plan needs saying: running late, which gate, who has a spare. */
@Composable
fun PlanChatScreen(id: String, social: SocialState, actions: SocialActions, clock: Clock, onBack: () -> Unit, onPerson: (String) -> Unit) {
    val insets = LocalInsets.current
    DisposableEffect(id) {
        actions.openPlanChat(id)
        onDispose { actions.closePlanChat(id) }
    }
    val plan = social.openPlan?.plan?.takeIf { it.id == id } ?: social.myPlans.firstOrNull { it.id == id }
    // A chore's chat is the same chat.
    val chore = social.openChore?.chore?.takeIf { it.id == id } ?: social.chores.mine.firstOrNull { it.id == id }
    val me = social.me?.userId
    val lines = social.planChats[id]
    val rows = chatRows(lines.orEmpty().map { ChatLine(it.id, it.from.id, it.body, it.at, it.from.name, it.from.photo) }, social.outbox[id].orEmpty(), clock.date)
    val list = rememberLazyListState()
    KeepAtEnd(list, rows.size + 2)
    var draft by rememberSaveable(id) { mutableStateOf("") }

    Column(Modifier.fillMaxSize().padding(top = insets.top, bottom = insets.ime)) {
        NavBar(chore?.kind?.label ?: plan?.title ?: "Group chat", onBack = onBack, backLabel = if (chore != null) "the chore" else "the plan")
        Divider()
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list) {
            item(key = "top") {
                Column(Modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        chore?.let { choreTime(it.startsAt, it.minutes, clock) } ?: plan?.let { "${planTime(it.startsAt)} · ${it.going} going" }.orEmpty(),
                        style = Ty.subhead,
                        color = Palette.Label2,
                        textAlign = TextAlign.Center,
                    )
                    Gap(4.dp)
                    Text(if (chore != null) "Only the people coming can read this. It closes three days after." else "Only people on this plan can read this. It closes three days after the plan.", style = Ty.footnote, color = Palette.Label3, textAlign = TextAlign.Center)
                    if (lines == null) {
                        Gap(24.dp)
                        Spinner()
                    } else if (rows.isEmpty()) {
                        Gap(20.dp)
                        Text("Say hello, or how to find you.", style = Ty.body, color = Palette.Label2, textAlign = TextAlign.Center)
                    }
                }
            }
            items(rows, key = { it.key }) { row ->
                when (row) {
                    is ChatRow.Day -> DayLine(row.label)
                    is ChatRow.Line -> Bubble(row, mine = row.line.from == me, onPerson = onPerson)
                    is ChatRow.Waiting -> WaitingBubble(row.out, { actions.resend(id, row.out.key) }, { actions.discard(id, row.out.key) })
                }
            }
            item(key = "end") { Gap(8.dp) }
        }
        Composer(draft, { draft = it }, onSend = {
            actions.sayInPlan(id, draft)
            draft = ""
        }, placeholder = "Message the group")
    }
}
