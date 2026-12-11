package com.choicky.app.ui.screens

import com.choicky.app.ui.components.Spinner
import kotlinx.coroutines.delay
import androidx.compose.foundation.lazy.itemsIndexed
import com.choicky.app.ui.components.arrive
import com.choicky.app.ui.components.rim
import com.choicky.app.ui.components.groupFill
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardCapitalization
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
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.Group
import com.choicky.app.ui.components.HGap
import com.choicky.app.ui.components.LargeTitle
import com.choicky.app.ui.components.LocalInsets
import com.choicky.app.ui.components.NavBar
import com.choicky.app.ui.components.RoundButton
import com.choicky.app.ui.components.pressable
import com.choicky.app.ui.components.tap
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import com.choicky.core.Clock
import com.choicky.core.social.MatchSummary
import com.choicky.core.social.SocialLimits

/** New matches as a row of faces, then conversations, newest first. */
@Composable
fun MatchesScreen(social: SocialState, actions: SocialActions, clock: Clock, onOpen: (String) -> Unit) {
    LaunchedEffect(Unit) { actions.refreshChats() }
    val fresh = social.newMatches
    val talks = social.conversations
    Column(Modifier.fillMaxSize()) {
        LargeTitle("Matches")
        if (fresh.isEmpty() && talks.isEmpty()) {
            Empty("No matches yet", "When someone you liked likes you back, they show up here.", glyph = Glyph.Chat)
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
    onBack: () -> Unit,
    onProfile: (MatchSummary) -> Unit,
) {
    val insets = LocalInsets.current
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
    val messages = social.threads[matchId].orEmpty()
    val me = social.me?.userId
    val list = rememberLazyListState()
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) list.animateScrollToItem(messages.lastIndex) }
    var draft by remember(matchId) { mutableStateOf("") }

    Column(Modifier.fillMaxSize().padding(top = insets.top, bottom = insets.ime)) {
        NavBar(
            onBack = onBack,
            backLabel = "Matches",
            center = {
                Row(Modifier.tap { onProfile(match) }, verticalAlignment = Alignment.CenterVertically) {
                    Avatar(match.other.photos.firstOrNull(), match.other.name, 30.dp)
                    HGap(8.dp)
                    Text(match.other.name, style = Ty.headline, color = Palette.Label)
                }
            },
            trailing = { RoundButton(Glyph.Info, size = 40.dp, background = Color.Transparent, tint = Palette.Accent, iconSize = 22.dp, description = "Profile") { onProfile(match) } },
        )
        Divider()
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list) {
            item {
                Column(Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Avatar(match.other.photos.firstOrNull(), match.other.name, 72.dp)
                    Gap(10.dp)
                    Text("You matched with ${match.other.name}", style = Ty.headline, color = Palette.Label)
                    Gap(4.dp)
                    Text(sharedLine(match.other.name, match.other.sharedHobbies), style = Ty.footnote, color = Palette.Label2, textAlign = TextAlign.Center)
                }
            }
            items(messages, key = { it.id }) { msg ->
                val mine = msg.from == me
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
                ) {
                    Text(
                        msg.body,
                        style = Ty.body,
                        color = if (mine) Palette.OnAccent else Palette.Label,
                        modifier = Modifier
                            .widthIn(max = 290.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (mine) Palette.Accent else Palette.Surface2)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
            item { Gap(8.dp) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.Bottom) {
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).background(groupFill).rim(RoundedCornerShape(22.dp)).padding(horizontal = 16.dp, vertical = 11.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (draft.isEmpty()) Text("Message", style = Ty.body, color = Palette.Label3)
                BasicTextField(
                    draft,
                    { draft = it.take(SocialLimits.MESSAGE_MAX) },
                    textStyle = Ty.body.copy(color = Palette.Label),
                    cursorBrush = SolidColor(Palette.Accent),
                    maxLines = 5,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            HGap(8.dp)
            RoundButton(
                Glyph.Send,
                size = 36.dp,
                background = if (draft.isNotBlank()) Palette.Accent else Palette.Surface2,
                tint = if (draft.isNotBlank()) Palette.OnAccent else Palette.Label3,
                iconSize = 18.dp,
                enabled = draft.isNotBlank(),
                description = "Send",
            ) {
                actions.send(matchId, draft)
                draft = ""
            }
        }
    }
}

/** What you can do about someone: unmatch, block, or report (which also blocks). */
@Composable
fun SafetyView(name: String, matched: Boolean, onUnmatch: () -> Unit, onBlock: () -> Unit, onReport: (String) -> Unit, onClose: () -> Unit) {
    var reporting by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 20.dp)) {
        NavBar(if (reporting) "Report $name" else name, trailing = {
            BarButton("Close", onClick = onClose)
        })
        if (!reporting) {
            Group {
                if (matched) {
                    Cell("Unmatch", subtitle = "You won't see each other again", onClick = onUnmatch)
                }
                Cell("Block", subtitle = "Hidden from each other everywhere, including plans", onClick = onBlock)
                Cell("Report", titleColor = Palette.Red, subtitle = "Tell us what happened. They're blocked too.", divider = false, onClick = { reporting = true })
            }
        } else {
            Text("What happened? Only our team sees this.", style = Ty.subhead, color = Palette.Label2, modifier = Modifier.padding(vertical = 10.dp))
            Field(reason, { reason = it }, "Describe it in a few words", lines = 4, maxLength = SocialLimits.REPORT_MAX)
            Gap(16.dp)
            Button(
                "Report and block",
                Modifier.fillMaxWidth(),
                style = ButtonStyle.Destructive,
                enabled = reason.isNotBlank(),
            ) { onReport(reason.trim()) }
        }
    }
}
