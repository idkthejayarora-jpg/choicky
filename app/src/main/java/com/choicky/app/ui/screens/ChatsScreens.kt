package com.choicky.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import com.choicky.app.net.SocialActions
import com.choicky.app.net.SocialState
import com.choicky.app.ui.components.CircleGlyphButton
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.GlassField
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.GroupFooter
import com.choicky.app.ui.components.GroupedList
import com.choicky.app.ui.components.ListRow
import com.choicky.app.ui.components.RowGap
import com.choicky.app.ui.components.ScreenHeader
import com.choicky.app.ui.components.Tag
import com.choicky.app.ui.components.ValueChevron
import com.choicky.app.ui.components.pressable
import com.choicky.app.ui.theme.Palette
import com.choicky.core.social.Hobbies
import com.choicky.core.social.MatchSummary
import com.choicky.core.social.Message
import com.choicky.core.social.SocialLimits

/** One thread per match. No read receipts, typing dots or "online now", on purpose (SOCIAL.md §2). */
@Composable
fun ChatsScreen(social: SocialState, actions: SocialActions, nowMillis: Long, onOpenThread: (String) -> Unit, onOpenPeople: () -> Unit, onOpenYou: () -> Unit) {
    LaunchedEffect(Unit) { actions.refreshChats() }
    ScreenColumn {
        ScreenHeader("Chats") {
            CircleGlyphButton(Glyph.Person, onClick = onOpenYou)
        }
        if (social.incoming.isNotEmpty()) {
            GroupedList {
                ListRow(
                    if (social.incoming.size == 1) "1 person likes you" else "${social.incoming.size} people like you",
                    subtitle = "Like back to start a chat",
                    leading = { CircleGlyphButton(Glyph.HeartFilled, size = 36.dp, tint = Palette.Red, onClick = onOpenPeople) },
                    divider = false,
                    onClick = onOpenPeople,
                ) { ValueChevron() }
            }
            Gap(14.dp)
        }
        val matches = social.matches.sortedByDescending { it.lastMessage?.at ?: it.createdAt }
        if (matches.isEmpty()) {
            EmptyCard(
                Glyph.Chat,
                "No chats yet",
                "When a like goes both ways, a chat opens here. A specific comment on a hobby or an answer is the best way in.",
                action = "See today's picks",
                onAction = onOpenPeople,
            )
        } else {
            GroupedList {
                matches.forEachIndexed { i, m ->
                    val last = m.lastMessage
                    val mine = last != null && last.from == social.me?.userId
                    ListRow(
                        m.other.name,
                        subtitle = when {
                            last == null -> "New match · say hi"
                            mine -> "You: ${last.body}"
                            else -> last.body
                        }.replace('\n', ' ').take(80),
                        leading = { Avatar(m.other.name, m.other.hobbies, 44.dp) },
                        divider = i < matches.lastIndex,
                        onClick = { onOpenThread(m.id) },
                    ) {
                        if (last == null) Tag("New", Palette.Accent) else Text(shortAgo(last.at, nowMillis), style = MaterialTheme.typography.bodySmall, color = Palette.Label3)
                    }
                }
            }
        }
        GroupFooter("No read receipts, no typing dots, no “online now”. Reply when you're ready.")
    }
}

/**
 * A conversation. It polls for new messages only while open. The top of the
 * thread reminds both people what they share, so the first message is easy.
 */
@Composable
fun ThreadScreen(matchId: String, social: SocialState, actions: SocialActions, nowMillis: Long, onBack: () -> Unit, onOpenPlans: () -> Unit) {
    DisposableEffect(matchId) {
        actions.openThread(matchId)
        onDispose { actions.closeThread(matchId) }
    }
    val match: MatchSummary? = social.matches.firstOrNull { it.id == matchId }
    // Unmatched or blocked from here or by them: leave the thread.
    LaunchedEffect(match == null, social.matches.isEmpty()) {
        if (match == null && social.ready) onBack()
    }
    if (match == null) return
    val messages = social.threads[matchId].orEmpty()
    val me = social.me?.userId
    var draft by remember(matchId) { mutableStateOf("") }
    var safety by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) list.animateScrollToItem(0) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                CircleGlyphButton(Glyph.Back, onClick = onBack)
                RowGap(12.dp)
                Avatar(match.other.name, match.other.hobbies, 36.dp)
                RowGap(10.dp)
                Column(Modifier.weight(1f)) {
                    Text(match.other.name, style = MaterialTheme.typography.titleMedium, color = Palette.Label)
                    Text("${match.other.age} · ${cityName(match.other.city)}", style = MaterialTheme.typography.bodySmall, color = Palette.Label2)
                }
                CircleGlyphButton(Glyph.More, tint = Palette.Label2) { safety = true }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, reverseLayout = true, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(messages.asReversed(), key = { it.id }) { m -> Bubble(m, mine = m.from == me, nowMillis) }
                item(key = "intro") { ThreadIntro(match, onOpenPlans) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
                GlassField("Message", draft, { draft = it }, Modifier.weight(1f), maxLength = SocialLimits.MESSAGE_MAX, lines = 1)
                RowGap(8.dp)
                CircleGlyphButton(Glyph.Send, size = 46.dp, tint = if (draft.isBlank()) Palette.Label3 else Palette.Accent) {
                    if (draft.isNotBlank()) {
                        actions.send(matchId, draft.trim())
                        draft = ""
                    }
                }
            }
        }
        if (safety) {
            SafetySheet(
                match.other.name,
                onBlock = { actions.block(match.other.id) },
                onReport = { actions.report(match.other.id, it) },
                onUnmatch = { actions.unmatch(matchId) },
                onDismiss = { safety = false },
            )
        }
    }
}

@Composable
private fun ThreadIntro(m: MatchSummary, onOpenPlans: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Avatar(m.other.name, m.other.hobbies, 64.dp)
        Gap(10.dp)
        Text("You matched with ${m.other.name}", style = MaterialTheme.typography.titleMedium, color = Palette.Label)
        val shared = m.other.sharedHobbies.mapNotNull { Hobbies[it]?.name }
        Text(
            if (shared.isNotEmpty()) "You both like ${shared.joinToString()}." else "Ask about one of their hobbies.",
            style = MaterialTheme.typography.bodySmall,
            color = Palette.Label2,
        )
        m.other.metAt?.let { Text("You're both on $it.", style = MaterialTheme.typography.bodySmall, color = Palette.Purple) }
        Gap(10.dp)
        Text(
            "Suggest a plan",
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.Accent,
            modifier = Modifier
                .pressable(onClick = onOpenPlans)
                .clip(RoundedCornerShape(50))
                .background(Palette.Accent.copy(alpha = 0.14f))
                .padding(horizontal = 14.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun Bubble(m: Message, mine: Boolean, nowMillis: Long) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Column(horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
            Box(
                Modifier
                    .widthIn(max = 290.dp)
                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = if (mine) 20.dp else 6.dp, bottomEnd = if (mine) 6.dp else 20.dp))
                    .background(if (mine) Palette.Accent else Palette.Raised)
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            ) {
                Text(m.body, style = MaterialTheme.typography.bodyLarge, color = Palette.Label)
            }
            Text(shortAgo(m.at, nowMillis), style = MaterialTheme.typography.labelSmall, color = Palette.Label3, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
        }
    }
}
