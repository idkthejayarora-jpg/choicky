package com.choicky.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.choicky.app.net.SocialActions
import com.choicky.app.net.SocialState
import com.choicky.app.ui.components.ActionButton
import com.choicky.app.ui.components.ButtonKind
import com.choicky.app.ui.components.CircleGlyphButton
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.Glass
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.GlyphIcon
import com.choicky.app.ui.components.GroupFooter
import com.choicky.app.ui.components.Material
import com.choicky.app.ui.components.PrimaryButton
import com.choicky.app.ui.components.RowGap
import com.choicky.app.ui.components.ScreenHeader
import com.choicky.app.ui.components.SectionTitle
import com.choicky.app.ui.components.Shapes
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.numberStyle
import com.choicky.core.social.IncomingLike
import com.choicky.core.social.LikeTarget
import com.choicky.core.social.PublicProfile

/**
 * The Hinge side. People who liked you come first, then today's picks, one at
 * a time: pass, or like one hobby or one answer. Six a day, then it's done.
 */
@Composable
fun PeopleScreen(social: SocialState, actions: SocialActions, onOpenPlans: () -> Unit, onOpenYou: () -> Unit) {
    LaunchedEffect(Unit) { actions.refreshPeople() }
    var liking by remember { mutableStateOf<Pair<PublicProfile, String>?>(null) }
    var safety by remember { mutableStateOf<PublicProfile?>(null) }

    Box(Modifier.fillMaxSize()) {
        ScreenColumn {
            ScreenHeader("People", overline = "Today's picks") {
                LikesLeft(social.likesLeft)
                CircleGlyphButton(Glyph.Person, onClick = onOpenYou)
            }

            if (social.incoming.isNotEmpty()) {
                SectionTitle("Likes you")
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    social.incoming.forEach { like ->
                        IncomingCard(like, onMatch = {
                            val target = like.from.sharedHobbies.firstOrNull() ?: like.from.hobbies.first()
                            actions.like(like.from.id, LikeTarget.hobby(target), null)
                        }, onPass = { actions.pass(like.from.id) }, onMore = { safety = like.from })
                    }
                }
                SectionTitle("Picks")
            }

            val pick = social.picks.firstOrNull()
            if (pick == null) {
                EmptyCard(
                    Glyph.Hourglass,
                    "That's everyone for today",
                    "New picks arrive tomorrow. Plans are the quickest way to meet people in the meantime, and people you meet there show up first in your picks.",
                    action = "Browse plans",
                    onAction = onOpenPlans,
                )
            } else {
                Text(
                    if (social.picks.size > 1) "${social.picks.size} left today" else "Last pick today",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.Label3,
                    modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                )
                ProfileCard(
                    pick,
                    onLike = { target -> liking = pick to target },
                    onMore = { safety = pick },
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ActionButton("Pass", Modifier.weight(1f), kind = ButtonKind.Glass, glyph = Glyph.Close) { actions.pass(pick.id) }
                        PrimaryButton("Like", Modifier.weight(1f), color = Palette.Red, glyph = Glyph.Heart) {
                            liking = pick to (pick.answers.firstOrNull()?.let { LikeTarget.answer(it.prompt) } ?: LikeTarget.hobby(pick.hobbies.first()))
                        }
                    }
                }
            }
            GroupFooter("Picks favour shared hobbies and people you've been on a plan with. Likes reset at midnight.")
        }

        liking?.let { (who, target) ->
            LikeSheet(who.name, target, social.likesLeft, onSend = { comment ->
                actions.like(who.id, target, comment)
                liking = null
            }, onDismiss = { liking = null })
        }
        safety?.let { who ->
            SafetySheet(who.name, onBlock = { actions.block(who.id) }, onReport = { actions.report(who.id, it) }, onDismiss = { safety = null })
        }
    }
}

@Composable
private fun LikesLeft(n: Int) {
    Glass(shape = Shapes.Capsule, material = Material.Thin) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphIcon(Glyph.HeartFilled, Palette.Red, size = 14.dp)
            RowGap(6.dp)
            Text("$n", style = numberStyle(15.sp, FontWeight.SemiBold), color = Palette.Label)
        }
    }
}

/** Someone liked a part of your profile: show what, their comment, and their profile. */
@Composable
private fun IncomingCard(like: IncomingLike, onMatch: () -> Unit, onPass: () -> Unit, onMore: () -> Unit) {
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .clip(Shapes.Inner)
                .background(Palette.Red.copy(alpha = 0.14f))
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlyphIcon(Glyph.HeartFilled, Palette.Red, size = 16.dp)
            RowGap(10.dp)
            Column(Modifier.weight(1f)) {
                val what = if (like.target.startsWith("answer:")) "answer to \u201c${LikeTarget.label(like.target)}\u201d" else "hobby: ${LikeTarget.label(like.target)}"
                Text("Liked your $what", style = MaterialTheme.typography.bodySmall, color = Palette.Label2)
                if (like.comment != null) Text("“${like.comment}”", style = MaterialTheme.typography.bodyLarge, color = Palette.Label)
            }
        }
        ProfileCard(like.from, onMore = onMore) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionButton("Pass", Modifier.weight(1f), kind = ButtonKind.Glass, glyph = Glyph.Close, onClick = onPass)
                PrimaryButton("Match", Modifier.weight(1f), color = Palette.Red, glyph = Glyph.HeartFilled, onClick = onMatch)
            }
        }
    }
}
