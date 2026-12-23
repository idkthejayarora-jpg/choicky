package com.choicky.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.choicky.app.net.SocialActions
import com.choicky.app.net.SocialState
import com.choicky.app.ui.components.Avatar
import com.choicky.app.ui.components.BarButton
import com.choicky.app.ui.components.Button
import com.choicky.app.ui.components.ButtonStyle
import com.choicky.app.ui.components.Cell
import com.choicky.app.ui.components.Divider
import com.choicky.app.ui.components.Empty
import com.choicky.app.ui.components.Field
import com.choicky.app.ui.components.Footer
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.Group
import com.choicky.app.ui.components.HGap
import com.choicky.app.ui.components.LargeTitle
import com.choicky.app.ui.components.LocalInsets
import com.choicky.app.ui.components.NavBar
import com.choicky.app.ui.components.RoundButton
import com.choicky.app.ui.components.Sheet
import com.choicky.app.ui.components.Spinner
import com.choicky.app.ui.components.Switch
import com.choicky.app.ui.components.arrive
import com.choicky.app.ui.components.groupFill
import com.choicky.app.ui.components.pressable
import com.choicky.app.ui.components.rim
import com.choicky.app.ui.components.tap
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import com.choicky.core.Clock
import com.choicky.core.social.Audience
import com.choicky.core.social.Hobbies
import com.choicky.core.social.MatchSummary
import com.choicky.core.social.Openers
import com.choicky.core.social.PlanInvite
import com.choicky.core.social.ReportKind
import com.choicky.core.social.SocialLimits
import kotlinx.coroutines.delay

/** New matches as a row of faces, then conversations, newest first. */
@Composable
fun MatchesScreen(social: SocialState, actions: SocialActions, clock: Clock, onPlans: () -> Unit, onOpen: (String) -> Unit) {
    LaunchedEffect(Unit) { actions.refreshChats() }
    val fresh = social.newMatches
    val talks = social.conversations
    Column(Modifier.fillMaxSize()) {
        LargeTitle("Matches")
        if (fresh.isEmpty() && talks.isEmpty()) {
            if (!social.matchesLoaded) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Spinner() }
            else Empty("No matches yet", "When someone you liked likes you back, they show up here. Going to a plan together puts you near the top of each other's Discover.") {
                Button("Find a plan", style = ButtonStyle.Gray, onClick = onPlans)
            }
            return@Column
        }
        LazyColumn(Modifier.fillMaxSize()) {
            if (fresh.isNotEmpty()) {
                item {
                    Text("New", style = Ty.headline, color = Palette.Label, modifier = Modifier.padding(start = 20.dp, top = 8.dp, bottom = 12.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        fresh.forEach { m ->
                            Column(Modifier.width(76.dp).pressable { onOpen(m.id) }, horizontalAlignment = Alignment.CenterHorizontally) {
                                Avatar(m.other.photos.firstOrNull(), m.other.name, 68.dp)
                                Gap(6.dp)
                                Text(m.other.name, style = Ty.footnote, color = Palette.Label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    Gap(20.dp)
                }
            }
            if (talks.isNotEmpty()) {
                item { Text("Messages", style = Ty.headline, color = Palette.Label, modifier = Modifier.padding(start = 20.dp, bottom = 4.dp)) }
                itemsIndexed(talks, key = { _, m -> m.id }) { i, m ->
                    Box(Modifier.arrive(i + 1, distance = 12.dp)) { ConversationRow(m, social.me?.userId, clock) { onOpen(m.id) } }
                }
            }
            item { Gap(24.dp) }
        }
    }
}

@Composable
private fun ConversationRow(m: MatchSummary, me: String?, clock: Clock, onClick: () -> Unit) {
    val last = m.lastMessage
    Column(Modifier.fillMaxWidth().tap(onClick = onClick)) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(m.other.photos.firstOrNull(), m.other.name, 56.dp)
            HGap(14.dp)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(m.other.name, style = Ty.headline, color = Palette.Label, modifier = Modifier.weight(1f))
                    if (last != null) Text(shortAgo(last.at, clock.nowMillis), style = Ty.subhead, color = Palette.Label2)
                }
                Text(
                    when {
                        last == null -> ""
                        last.from == me -> "You: ${last.body}"
                        else -> last.body
                    },
                    style = Ty.subhead,
                    color = Palette.Label2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Divider(inset = 90.dp)
    }
}

/** One conversation. Polls while open; stops when you leave. */
@Composable
fun ThreadScreen(
    matchId: String,
    social: SocialState,
    actions: SocialActions,
    clock: Clock,
    onBack: () -> Unit,
    onProfile: (MatchSummary) -> Unit,
    onPlan: (String) -> Unit = {},
    onHost: (String?) -> Unit = {},
) {
    val insets = LocalInsets.current
    var inviting by remember(matchId) { mutableStateOf(false) }
    DisposableEffect(matchId) {
        actions.openThread(matchId)
        onDispose { actions.closeThread(matchId) }
    }
    val match = social.matches.firstOrNull { it.id == matchId }
    // A match opened from a notification may still be loading; one that's gone (unmatched) closes.
    LaunchedEffect(match == null) {
        if (match == null) {
            delay(4_000)
            onBack()
        }
    }
    if (match == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Spinner() }
        return
    }
    val me = social.me?.userId
    val waiting = social.outbox[matchId].orEmpty()
    val messages = social.threads[matchId].orEmpty()
    val rows = chatRows(messages.map { ChatLine(it.id, it.from, it.body, it.at, plan = it.plan) }, waiting, clock.date)
    val openers = if (rows.isEmpty()) Openers.suggest(match.other) else emptyList()
    val list = rememberLazyListState()
    KeepAtEnd(list, if (rows.isEmpty()) 0 else rows.size + 2)
    // Kept across rotation and the app being put away: half-written messages are the ones that matter.
    var draft by rememberSaveable(matchId) { mutableStateOf("") }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(top = insets.top, bottom = insets.ime)) {
            NavBar(
                onBack = onBack,
                backLabel = "Matches",
                center = {
                    Row(Modifier.tap(role = Role.Button) { onProfile(match) }, verticalAlignment = Alignment.CenterVertically) {
                        Avatar(match.other.photos.firstOrNull(), match.other.name, 30.dp)
                        HGap(8.dp)
                        Text(match.other.name, style = Ty.headline, color = Palette.Label)
                    }
                },
                trailing = { RoundButton(Glyph.Info, size = 40.dp, background = Color.Transparent, tint = Palette.Accent, iconSize = 22.dp, description = "Profile") { onProfile(match) } },
            )
            Divider()
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list) {
                item(key = "top") {
                    Column(Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Avatar(match.other.photos.firstOrNull(), match.other.name, 72.dp)
                        Gap(10.dp)
                        Text("You matched with ${match.other.name}", style = Ty.headline, color = Palette.Label)
                        Gap(4.dp)
                        Text(sharedLine(match.other.name, match.other.sharedHobbies), style = Ty.footnote, color = Palette.Label2, textAlign = TextAlign.Center)
                    }
                }
                // Nothing said yet: a few ways in, from what you share and what they wrote.
                if (openers.isNotEmpty()) item(key = "openers") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        Text("A few ways to start", style = Ty.footnote, color = Palette.Label3, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
                        openers.forEachIndexed { i, line ->
                            Text(
                                line,
                                style = Ty.callout,
                                color = Palette.Label,
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).arrive(i).clip(RoundedCornerShape(18.dp)).background(groupFill)
                                    .rim(RoundedCornerShape(18.dp)).pressable(haptic = true) { draft = line }.padding(horizontal = 16.dp, vertical = 12.dp),
                            )
                        }
                    }
                }
                items(rows, key = { it.key }) { row ->
                    when (row) {
                        is ChatRow.Day -> DayLine(row.label)
                        is ChatRow.Waiting -> WaitingBubble(row.out, { actions.resend(matchId, row.out.key) }, { actions.discard(matchId, row.out.key) })
                        is ChatRow.Line -> {
                            val mine = row.line.from == me
                            val invite = row.line.plan
                            if (invite == null) Bubble(row, mine) else Row(
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                                horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
                            ) { InviteCard(invite, row.line.body, mine, social, actions, onPlan) }
                        }
                    }
                }
                item(key = "end") { Gap(8.dp) }
            }
            Composer(draft, { draft = it }, onSend = {
                actions.send(matchId, draft)
                draft = ""
            }) {
                RoundButton(Glyph.Calendar, size = 44.dp, background = groupFill, tint = Palette.Accent, iconSize = 20.dp, description = "Ask to a plan") { inviting = true }
            }
        }
        Sheet(inviting, onDismiss = { inviting = false }) {
            InvitePicker(
                social, match,
                onPick = { planId ->
                    actions.invite(matchId, planId)
                    inviting = false
                },
                onHost = { hobby ->
                    inviting = false
                    onHost(hobby)
                },
                onClose = { inviting = false },
            )
        }
    }
}

/**
 * Asking a match to a plan: your upcoming plans that are open to everyone (a women-only plan
 * can't be passed on), or hosting one on a hobby you share.
 */
@Composable
private fun InvitePicker(social: SocialState, match: MatchSummary, onPick: (String) -> Unit, onHost: (String?) -> Unit, onClose: () -> Unit) {
    val plans = social.myPlans.filter { !it.cancelled && !it.checkInOpen && it.audience == Audience.EVERYONE }.sortedBy { it.startsAt }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 20.dp)) {
        NavBar("Ask ${match.other.name} to a plan", trailing = { BarButton("Close", onClick = onClose) })
        if (plans.isEmpty()) {
            Text("You're not going to any plans yet. Host one and ask ${match.other.name} along.", style = Ty.body, color = Palette.Label2, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp))
            Gap(8.dp)
            val shared = match.other.sharedHobbies.firstOrNull()
            Button(shared?.let { "Host ${Hobbies[it]?.name?.lowercase() ?: "a plan"}" } ?: "Host a plan", Modifier.fillMaxWidth()) { onHost(shared) }
        } else {
            Group {
                plans.forEachIndexed { i, p ->
                    Cell(p.title, subtitle = "${planTime(p.startsAt)} · ${p.area}", chevron = true, divider = i < plans.lastIndex, onClick = { onPick(p.id) })
                }
            }
            Text(
                "They get a card they can join from in one tap.",
                style = Ty.footnote,
                color = Palette.Label3,
                modifier = Modifier.padding(start = 4.dp, top = 10.dp),
            )
        }
    }
}

/** A plan sent in the chat: what, when and where, and Join (or View once you're going). */
@Composable
private fun InviteCard(invite: PlanInvite, line: String, mine: Boolean, social: SocialState, actions: SocialActions, onPlan: (String) -> Unit) {
    val going = social.myPlans.any { it.id == invite.id && !it.cancelled }
    Column(
        Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(22.dp)).background(if (mine) Palette.Accent.copy(alpha = 0.14f) else groupFill)
            .rim(RoundedCornerShape(22.dp)).padding(16.dp),
    ) {
        Text(line, style = Ty.callout, color = Palette.Label2)
        Gap(10.dp)
        Text(Hobbies[invite.hobby]?.name ?: invite.hobby, style = Ty.footnote, color = Palette.Accent)
        Text(invite.title, style = Ty.title3, color = Palette.Label)
        Text("${planTime(invite.startsAt)} · ${invite.area}", style = Ty.footnote, color = Palette.Label2)
        Gap(12.dp)
        when {
            invite.cancelled -> Text("This plan was cancelled.", style = Ty.footnote, color = Palette.Label3)
            mine || going -> Button("View plan", Modifier.fillMaxWidth(), style = ButtonStyle.Gray) { onPlan(invite.id) }
            else -> Button("Join", Modifier.fillMaxWidth(), loading = social.busy) { actions.joinPlan(invite.id) }
        }
    }
}

/**
 * What you can do about someone: unmatch, block, or report (which also blocks). A report says
 * what it's about first, so the serious ones are read first, and sends the conversation only if
 * you choose to; [talked] is whether there is one.
 */
@Composable
fun SafetyView(
    name: String,
    matched: Boolean,
    talked: Boolean,
    onUnmatch: () -> Unit,
    onBlock: () -> Unit,
    onReport: (ReportKind, String, Boolean) -> Unit,
    onClose: () -> Unit,
) {
    var reporting by rememberSaveable { mutableStateOf(false) }
    var kind by rememberSaveable { mutableStateOf<ReportKind?>(null) }
    var reason by rememberSaveable { mutableStateOf("") }
    var share by rememberSaveable { mutableStateOf(true) }
    val chosen = kind
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 20.dp)) {
        NavBar(
            if (reporting) "Report $name" else name,
            onBack = if (!reporting) null else ({ if (kind != null) kind = null else reporting = false }),
            trailing = { BarButton("Close", onClick = onClose) },
        )
        when {
            !reporting -> Group {
                if (matched) {
                    Cell("Unmatch", subtitle = "You won't see each other again", onClick = onUnmatch)
                }
                Cell("Block", subtitle = "Hidden from each other everywhere, and off each other's plans", onClick = onBlock)
                Cell("Report", titleColor = Palette.Red, subtitle = "Tell us what happened. They're blocked too.", divider = false, onClick = { reporting = true })
            }
            chosen == null -> {
                Text("What's it about? They won't know it was you.", style = Ty.subhead, color = Palette.Label2, modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp))
                Group {
                    ReportKind.entries.forEachIndexed { i, k -> Cell(k.label, chevron = true, divider = i < ReportKind.entries.lastIndex, onClick = { kind = k }) }
                }
                Footer("In danger now? Call 112.")
            }
            else -> {
                Text("${chosen.label}. What happened?", style = Ty.subhead, color = Palette.Label2, modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp))
                Field(reason, { reason = it }, if (chosen == ReportKind.OTHER) "Tell us in a few words" else "Anything that helps (optional)", lines = 4, maxLength = SocialLimits.REPORT_MAX)
                if (talked) {
                    Gap(12.dp)
                    Group { Cell("Send our conversation", subtitle = "Your latest messages with $name, for our team to read", divider = false) { Switch(share, { share = it }, label = "Send our conversation") } }
                    Footer("Blocking deletes the chat, so this is the only way we can see it.")
                }
                Gap(16.dp)
                Button("Report and block", Modifier.fillMaxWidth(), style = ButtonStyle.Destructive, enabled = chosen != ReportKind.OTHER || reason.isNotBlank()) {
                    onReport(chosen, reason.trim(), talked && share)
                }
            }
        }
    }
}
