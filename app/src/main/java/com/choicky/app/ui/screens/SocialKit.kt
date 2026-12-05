package com.choicky.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.net.Notice
import com.choicky.app.net.SocialPhase
import com.choicky.app.net.SocialState
import com.choicky.app.ui.components.ActionButton
import com.choicky.app.ui.components.ButtonKind
import com.choicky.app.ui.components.CircleGlyphButton
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.Glass
import com.choicky.app.ui.components.GlassCard
import com.choicky.app.ui.components.GlassField
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.GlyphIcon
import com.choicky.app.ui.components.Hairline
import com.choicky.app.ui.components.IconTile
import com.choicky.app.ui.components.Material
import com.choicky.app.ui.components.PrimaryButton
import com.choicky.app.ui.components.RowGap
import com.choicky.app.ui.components.ScreenHeader
import com.choicky.app.ui.components.Shapes
import com.choicky.app.ui.components.Tag
import com.choicky.app.ui.components.pressable
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.onColor
import com.choicky.app.ui.theme.statColor
import com.choicky.core.Content
import com.choicky.core.social.Cities
import com.choicky.core.social.Hobbies
import com.choicky.core.social.Intent
import com.choicky.core.social.LikeTarget
import com.choicky.core.social.Prompts
import com.choicky.core.social.PublicProfile
import com.choicky.core.social.SocialLimits
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

/*
 * Pieces shared by the social screens: chips, avatars, the profile card, the
 * like composer, the safety sheet and the notice banner.
 */

// ------------------------------------------------------------------ chips

/** A selectable capsule: hobbies, filters, cities. Filled with [color] when selected. */
@Composable
fun ChoiceChip(text: String, selected: Boolean, modifier: Modifier = Modifier, color: Color = Palette.Accent, glyph: Glyph? = null, onClick: (() -> Unit)? = null) {
    val fg = if (selected) onColor(color) else Palette.Label
    Row(
        modifier
            .clip(Shapes.Capsule)
            .background(if (selected) color else Palette.Fill)
            .border(Hairline, if (selected) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f), Shapes.Capsule)
            .then(if (onClick != null) Modifier.pressable(onClick = onClick) else Modifier)
            .padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (glyph != null) {
            GlyphIcon(glyph, fg, size = 14.dp)
            RowGap(5.dp)
        }
        Text(text, style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp), color = fg, maxLines = 1)
    }
}

/** Wrapping row of chips. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipFlow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

/** A single row of chips that scrolls sideways (filters). */
@Composable
fun ChipScroller(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

/** A hobby as a chip in its stat's colour. Shared hobbies are filled. */
@Composable
fun HobbyChip(id: String, shared: Boolean = false, selected: Boolean = shared, onClick: (() -> Unit)? = null) {
    val h = Hobbies[id] ?: return
    ChoiceChip(h.name, selected, color = statColor(h.stat), glyph = if (shared) Glyph.Check else null, onClick = onClick)
}

// ----------------------------------------------------------------- people

/** Monogram avatar: there are no photos yet (SOCIAL.md §2). Tinted by the person's first hobby. */
@Composable
fun Avatar(name: String, hobbies: List<String>, size: Dp = 44.dp) {
    val c = hobbies.firstNotNullOfOrNull { Hobbies[it] }?.let { statColor(it.stat) } ?: Palette.Graphite
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(c, c.copy(alpha = 0.55f))))
            .border(Hairline, Color.White.copy(alpha = 0.25f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.trim().take(1).uppercase(),
            style = MaterialTheme.typography.titleLarge.copy(fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.SemiBold),
            color = onColor(c),
        )
    }
}

fun cityName(id: String): String = Cities[id]?.name ?: id

fun intentLabel(i: Intent): String = when (i) {
    Intent.FRIENDS -> "Here for friends"
    Intent.DATING -> "Here to date"
    Intent.BOTH -> "Friends or dating"
}

/**
 * A profile the way Hinge lays it out, but built from hobbies and answers:
 * every hobby chip and every answer can be liked on its own, so the first
 * message is about something specific.
 */
@Composable
fun ProfileCard(
    p: PublicProfile,
    modifier: Modifier = Modifier,
    onLike: ((target: String) -> Unit)? = null,
    onMore: (() -> Unit)? = null,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
) {
    GlassCard(modifier.fillMaxWidth(), padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(p.name, p.hobbies, 54.dp)
            RowGap(14.dp)
            Column(Modifier.weight(1f)) {
                Text("${p.name}, ${p.age}", style = MaterialTheme.typography.headlineSmall, color = Palette.Label)
                Text("${cityName(p.city)} · ${intentLabel(p.intent)}", style = MaterialTheme.typography.bodySmall, color = Palette.Label2)
            }
            if (onMore != null) CircleGlyphButton(Glyph.More, size = 34.dp, tint = Palette.Label2, onClick = onMore)
        }
        if (p.metAt != null) {
            Gap(12.dp)
            Row(
                Modifier.fillMaxWidth().clip(Shapes.Inner).background(Palette.Purple.copy(alpha = 0.16f)).padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlyphIcon(Glyph.People, Palette.Purple, size = 17.dp)
                RowGap(8.dp)
                Text("You're both on ${p.metAt}", style = MaterialTheme.typography.bodyMedium, color = Palette.Label)
            }
        }

        Gap(16.dp)
        Text("HOBBIES", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), color = Palette.Label3)
        Gap(8.dp)
        ChipFlow {
            p.hobbies.forEach { id ->
                HobbyChip(id, shared = id in p.sharedHobbies, onClick = if (onLike != null) ({ onLike(LikeTarget.hobby(id)) }) else null)
            }
        }
        if (p.sharedHobbies.isNotEmpty()) {
            Gap(6.dp)
            Text(
                "${p.sharedHobbies.size} in common" + if (onLike != null) " · tap a hobby or an answer to like it" else "",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Label3,
            )
        }

        p.answers.forEach { a ->
            Gap(12.dp)
            Glass(Modifier.fillMaxWidth(), shape = Shapes.Inner, material = Material.Thin) {
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = if (onLike != null) 10.dp else 16.dp)) {
                    Text(Prompts[a.prompt]?.text ?: a.prompt, style = MaterialTheme.typography.bodySmall, color = Palette.Label2)
                    Gap(4.dp)
                    Text(a.text, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp), color = Palette.Label)
                    if (onLike != null) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            CircleGlyphButton(Glyph.Heart, size = 40.dp, tint = Palette.Red) { onLike(LikeTarget.answer(a.prompt)) }
                        }
                    }
                }
            }
        }

        val paths = p.paths.mapNotNull { Content.path(it)?.title }
        if (p.rank != null || paths.isNotEmpty()) {
            Gap(14.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (p.rank != null) {
                    Tag("${p.rank}-Rank", Palette.Cyan)
                    RowGap(8.dp)
                }
                Text(
                    (if (paths.isNotEmpty()) "Finished ${paths.joinToString()}. " else "") + "From Choicky, not verified.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.Label3,
                )
            }
        }
        if (footer != null) {
            Gap(16.dp)
            footer()
        }
    }
}

// ----------------------------------------------------------------- sheets

/** A bottom sheet over a dimmed screen. Tapping outside dismisses it. */
@Composable
fun Sheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Glass(
            Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .padding(10.dp)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
            material = Material.Thick,
        ) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp), content = content)
        }
    }
}

/** Write a like: names the part being liked and takes an optional one-line comment. */
@Composable
fun LikeSheet(name: String, target: String, likesLeft: Int, onSend: (comment: String?) -> Unit, onDismiss: () -> Unit) {
    var comment by remember(target) { mutableStateOf("") }
    Sheet(onDismiss) {
        Text("Like ${name}'s", style = MaterialTheme.typography.bodyMedium, color = Palette.Label2)
        Text(LikeTarget.label(target), style = MaterialTheme.typography.headlineSmall, color = Palette.Label)
        Gap(14.dp)
        GlassField("Add a comment (optional)", comment, { comment = it }, maxLength = SocialLimits.COMMENT_MAX, lines = 2)
        Text(
            "${comment.length}/${SocialLimits.COMMENT_MAX} · A specific comment gets more replies than a bare like.",
            style = MaterialTheme.typography.bodySmall,
            color = Palette.Label3,
            modifier = Modifier.padding(top = 6.dp, start = 4.dp),
        )
        Gap(16.dp)
        if (likesLeft <= 0) {
            Text("You've used today's ${SocialLimits.DAILY_LIKES} likes. More tomorrow.", style = MaterialTheme.typography.bodyMedium, color = Palette.Orange)
            Gap(10.dp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ActionButton("Cancel", Modifier.weight(1f), kind = ButtonKind.Glass, onClick = onDismiss)
            PrimaryButton(
                "Send like",
                Modifier.weight(1f),
                color = Palette.Red,
                enabled = likesLeft > 0,
                sub = "$likesLeft left today",
                glyph = Glyph.HeartFilled,
            ) { onSend(comment.trim().ifEmpty { null }) }
        }
    }
}

val ReportReasons = listOf("Fake profile", "Harassment or hate", "Sexual content", "Spam or scam", "Seems under 18", "Unsafe at a plan", "Something else")

/** Block, report and (for matches) unmatch. Reporting also blocks. */
@Composable
fun SafetySheet(
    name: String,
    onBlock: () -> Unit,
    onReport: (reason: String) -> Unit,
    onDismiss: () -> Unit,
    onUnmatch: (() -> Unit)? = null,
) {
    var reporting by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf<String?>(null) }
    var details by remember { mutableStateOf("") }
    Sheet(onDismiss) {
        if (!reporting) {
            Text(name, style = MaterialTheme.typography.headlineSmall, color = Palette.Label)
            Gap(14.dp)
            if (onUnmatch != null) {
                ActionButton("Unmatch", Modifier.fillMaxWidth(), kind = ButtonKind.Glass) { onUnmatch(); onDismiss() }
                Gap(10.dp)
            }
            ActionButton("Block $name", Modifier.fillMaxWidth(), kind = ButtonKind.Tinted, color = Palette.Red) { onBlock(); onDismiss() }
            Gap(10.dp)
            ActionButton("Report $name", Modifier.fillMaxWidth(), kind = ButtonKind.Tinted, color = Palette.Orange, glyph = Glyph.Flag) { reporting = true }
            Gap(10.dp)
            Text(
                "Blocking hides you from each other everywhere: picks, plans and chats. They aren't told.",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Label3,
            )
        } else {
            Text("Report $name", style = MaterialTheme.typography.headlineSmall, color = Palette.Label)
            Text("We read every report. Reporting also blocks them.", style = MaterialTheme.typography.bodySmall, color = Palette.Label2)
            Gap(14.dp)
            ChipFlow {
                ReportReasons.forEach { r -> ChoiceChip(r, reason == r, color = Palette.Orange) { reason = r } }
            }
            Gap(12.dp)
            GlassField("What happened? (optional)", details, { details = it }, maxLength = SocialLimits.REPORT_MAX - 40, lines = 3)
            Gap(16.dp)
            PrimaryButton("Send report", Modifier.fillMaxWidth(), color = Palette.Orange, enabled = reason != null) {
                val r = reason ?: return@PrimaryButton
                onReport(if (details.isBlank()) r else "$r: ${details.trim()}")
                onDismiss()
            }
        }
    }
}

// ----------------------------------------------------------------- gates

/** Shown on a social tab until the person has signed in and made a profile. */
@Composable
fun SocialIntro(
    social: SocialState,
    title: String,
    glyph: Glyph,
    pitch: String,
    onStart: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenYou: () -> Unit,
) {
    ScreenColumn {
        ScreenHeader(title, overline = "Choicky Social") {
            CircleGlyphButton(Glyph.Person, onClick = onOpenYou)
        }
        GlassCard(Modifier.fillMaxWidth(), padding = 22.dp) {
            IconTile(Palette.Purple, size = 52.dp, glyph = glyph)
            Gap(16.dp)
            Text(pitch, style = MaterialTheme.typography.titleMedium.copy(lineHeight = 24.sp), color = Palette.Label)
            Gap(18.dp)
            when (social.phase) {
                SocialPhase.Unavailable -> {
                    Text(
                        "This copy of the app has no social server yet. Add your server's address in Settings → Social.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Palette.Label2,
                    )
                    Gap(14.dp)
                    ActionButton("Open Settings", Modifier.fillMaxWidth(), kind = ButtonKind.Glass, glyph = Glyph.Gear, onClick = onOpenSettings)
                }
                SocialPhase.Loading -> Text("Connecting…", style = MaterialTheme.typography.bodyMedium, color = Palette.Label2)
                SocialPhase.NeedsProfile -> PrimaryButton("Finish your profile", Modifier.fillMaxWidth(), onClick = onStart)
                else -> PrimaryButton("Get started", Modifier.fillMaxWidth(), sub = "18+ · phone number, no password", onClick = onStart)
            }
        }
        Gap(14.dp)
        PrinciplesCard()
    }
}

@Composable
fun PrinciplesCard() {
    GlassCard(Modifier.fillMaxWidth()) {
        Principle(Glyph.Calendar, "Plans first", "Meet over the thing you both like doing, this week, in your city.")
        Gap(12.dp)
        Principle(Glyph.Hourglass, "Finite by design", "Six picks a day, eight likes, no feed. When it's done, it's done.")
        Gap(12.dp)
        Principle(Glyph.Lock, "Your screen time stays yours", "Usage data never leaves your phone. The social side only knows your profile.")
    }
}

@Composable
private fun Principle(glyph: Glyph, title: String, body: String) {
    Row {
        GlyphIcon(glyph, Palette.Accent, size = 20.dp, modifier = Modifier.padding(top = 2.dp))
        RowGap(12.dp)
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Palette.Label)
            Text(body, style = MaterialTheme.typography.bodySmall, color = Palette.Label2)
        }
    }
}

/** Back button row for pushed pages, with optional trailing buttons. */
@Composable
fun PageTop(onBack: () -> Unit, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        CircleGlyphButton(Glyph.Back, onClick = onBack)
        Box(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = trailing)
    }
}

/** The empty or end-of-list state: a calm card with one optional action. */
@Composable
fun EmptyCard(glyph: Glyph, title: String, body: String, action: String? = null, onAction: (() -> Unit)? = null) {
    GlassCard(Modifier.fillMaxWidth(), padding = 22.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            GlyphIcon(glyph, Palette.Label2, size = 30.dp)
            Gap(10.dp)
            Text(title, style = MaterialTheme.typography.titleMedium, color = Palette.Label, textAlign = TextAlign.Center)
            Gap(4.dp)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = Palette.Label2, textAlign = TextAlign.Center)
            if (action != null && onAction != null) {
                Gap(16.dp)
                ActionButton(action, kind = ButtonKind.Tinted, onClick = onAction)
            }
        }
    }
}

// ----------------------------------------------------------------- notice

/** One-line message from the social layer, at the top; goes away after a few seconds or on tap. */
@Composable
fun BoxScope.NoticeBanner(notice: Notice?, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(notice?.id) {
        if (notice != null) {
            delay(if (notice.error) 5_000L else 3_200L)
            onDismiss()
        }
    }
    AnimatedVisibility(
        visible = notice != null,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier.align(Alignment.TopCenter).padding(horizontal = 18.dp, vertical = 8.dp),
    ) {
        val n = notice ?: Notice("")
        Glass(
            Modifier.widthIn(max = 520.dp).fillMaxWidth().pressable(onClick = onDismiss),
            shape = Shapes.Capsule,
            material = Material.Thick,
            accent = if (n.error) Palette.Red else null,
        ) {
            Row(Modifier.padding(horizontal = 18.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(if (n.error) Glyph.Close else Glyph.Check, if (n.error) Palette.Red else Palette.Green, size = 17.dp)
                RowGap(10.dp)
                Text(n.text, style = MaterialTheme.typography.bodyMedium, color = Palette.Label)
            }
        }
    }
}

// ------------------------------------------------------------------ times

private fun zoned(iso: String) = runCatching { Instant.parse(iso).atZone(ZoneId.systemDefault()) }.getOrNull()

/** "Thu 11 Dec · 7:30 pm" */
fun planTime(iso: String): String =
    zoned(iso)?.format(DateTimeFormatter.ofPattern("EEE d MMM · h:mm a", Locale.ENGLISH))?.replace("AM", "am")?.replace("PM", "pm") ?: iso

/** "THU" and "11", for the date block on plan cards. */
fun planDay(iso: String): Pair<String, String> =
    zoned(iso)?.let { it.format(DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)).uppercase() to it.dayOfMonth.toString() } ?: ("" to "")

/** "now", "5m", "3h", "Tue", "4 Dec": short ages for chat lists. */
fun shortAgo(iso: String, nowMillis: Long): String {
    val t = runCatching { Instant.parse(iso) }.getOrNull() ?: return ""
    val d = Duration.between(t, Instant.ofEpochMilli(nowMillis))
    return when {
        d.toMinutes() < 1 -> "now"
        d.toMinutes() < 60 -> "${d.toMinutes()}m"
        d.toHours() < 24 -> "${d.toHours()}h"
        d.toDays() < 7 -> t.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH))
        else -> t.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))
    }
}
