package com.choicky.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.choicky.app.ui.components.chosen
import com.choicky.app.ui.components.BarButton
import com.choicky.app.ui.components.Button
import com.choicky.app.ui.components.ButtonStyle
import com.choicky.app.ui.components.Cell
import com.choicky.app.ui.components.Check
import com.choicky.app.ui.components.Field
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.GlyphIcon
import com.choicky.app.ui.components.Group
import com.choicky.app.ui.components.HGap
import com.choicky.app.ui.components.NavBar
import com.choicky.app.ui.components.Photo
import com.choicky.app.ui.components.Shapes
import com.choicky.app.ui.components.Spinner
import com.choicky.app.ui.components.groupFill
import com.choicky.app.ui.components.lit
import com.choicky.app.ui.components.pressable
import com.choicky.app.ui.components.rim
import com.choicky.app.ui.components.tap
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import com.choicky.core.Stat
import com.choicky.core.social.Answer
import com.choicky.core.social.Cities
import com.choicky.core.social.Hobbies
import com.choicky.core.social.Prompts
import com.choicky.core.social.SocialLimits
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

// ------------------------------------------------------------- formatting

fun cityName(id: String): String = Cities[id]?.name ?: id
fun hobbyName(id: String): String = Hobbies[id]?.name ?: id
fun promptText(id: String): String = Prompts[id]?.text ?: id

private fun zoned(iso: String) = runCatching { Instant.parse(iso).atZone(ZoneId.systemDefault()) }.getOrNull()

/** "Sat 14 Dec · 6:30 pm" */
fun planTime(iso: String): String =
    zoned(iso)?.format(DateTimeFormatter.ofPattern("EEE d MMM · h:mm a", Locale.ENGLISH))?.replace("AM", "am")?.replace("PM", "pm") ?: iso

/** "6:30 pm" */
fun clockTime(iso: String): String =
    zoned(iso)?.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))?.lowercase() ?: ""

/** Which part of the coming weeks a plan falls in, for the headings between them. */
fun planWhen(iso: String, today: LocalDate): String {
    val day = zoned(iso)?.toLocalDate() ?: return "Later"
    return when (ChronoUnit.DAYS.between(today, day)) {
        in Long.MIN_VALUE..0L -> "Today"
        1L -> "Tomorrow"
        in 2L..6L -> "This week"
        else -> "Later"
    }
}

/** ("SAT", "14") for the date tile. */
fun planDay(iso: String): Pair<String, String> =
    zoned(iso)?.let { it.format(DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)).uppercase() to it.dayOfMonth.toString() } ?: ("" to "")

/** "now", "5m", "3h", "Tue", "12 Nov": the iOS Messages list style. */
fun shortAgo(iso: String, nowMillis: Long): String {
    val t = zoned(iso) ?: return ""
    val d = Duration.between(t.toInstant(), Instant.ofEpochMilli(nowMillis))
    return when {
        d.toMinutes() < 1 -> "now"
        d.toMinutes() < 60 -> "${d.toMinutes()}m"
        d.toHours() < 24 -> "${d.toHours()}h"
        d.toDays() < 7 -> t.format(DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH))
        else -> t.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))
    }
}

// ------------------------------------------------------------------ photos

/**
 * The 3×2 photo grid used in sign-up and on the profile tab. Tap a photo to
 * select it, then make it the main one or remove it. Empty slots open the
 * system picker; slots still uploading show a spinner.
 */
@Composable
fun PhotoGrid(
    photos: List<String>,
    uploading: Int,
    onAdd: () -> Unit,
    onMakeMain: (String) -> Unit,
    onRemove: (String) -> Unit,
    canRemove: Boolean,
    modifier: Modifier = Modifier,
) {
    var selected by remember { mutableStateOf<String?>(null) }
    if (selected != null && selected !in photos) selected = null
    Column(modifier.fillMaxWidth()) {
        (0 until SocialLimits.PHOTOS_MAX).chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { i ->
                    val id = photos.getOrNull(i)
                    val busy = id == null && i < photos.size + uploading
                    val isSelected = id != null && id == selected
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(0.75f)
                            .clip(Shapes.Thumb)
                            .background(Palette.Surface)
                            .then(if (isSelected) Modifier.border(2.5.dp, Palette.Accent, Shapes.Thumb) else Modifier)
                            .pressable(enabled = !busy) {
                                when {
                                    id != null -> selected = if (isSelected) null else id
                                    else -> onAdd()
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            id != null -> {
                                Photo(id, Modifier.chosen(isSelected).fillMaxSize().padding(if (isSelected) 2.5.dp else 0.dp).clip(Shapes.Thumb), description = "Photo ${i + 1}")
                                if (i == 0) {
                                    Text(
                                        "Main",
                                        style = Ty.caption.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White,
                                        modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
                                            .clip(Shapes.Capsule).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                            busy -> Spinner()
                            else -> Box(Modifier.size(28.dp).clip(CircleShape).background(Palette.Surface2), contentAlignment = Alignment.Center) {
                                GlyphIcon(Glyph.Plus, Palette.Label2, size = 14.dp, description = "Add photo")
                            }
                        }
                    }
                }
            }
            Gap(8.dp)
        }
        val sel = selected
        if (sel != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (photos.firstOrNull() != sel) {
                    Button("Make main", Modifier.weight(1f), style = ButtonStyle.Gray) {
                        onMakeMain(sel)
                        selected = null
                    }
                }
                Button("Remove", Modifier.weight(1f), style = ButtonStyle.Destructive, enabled = canRemove) {
                    onRemove(sel)
                    selected = null
                }
            }
            if (!canRemove) {
                Text(
                    "Keep at least ${SocialLimits.PHOTOS_MIN}. Add another before removing one.",
                    style = Ty.footnote,
                    color = Palette.Label2,
                    modifier = Modifier.padding(top = 8.dp, start = 4.dp),
                )
            }
        }
    }
}

fun List<String>.movedToFront(id: String): List<String> = listOf(id) + filterNot { it == id }

// ----------------------------------------------------------------- hobbies

/**
 * Picking three to ten of 48 hobbies without a wall of capsules: your picks sit on top (tap one
 * to let it go), the six kinds are tabs with how many you've picked in each, and one kind at a
 * time shows its eight as tiles. Swipe sideways, or tap a tab, to move between kinds.
 */
@Composable
fun HobbyPicker(selected: List<String>, onChange: (List<String>) -> Unit, modifier: Modifier = Modifier) {
    val full = selected.size >= SocialLimits.HOBBIES_MAX
    var kind by remember { mutableStateOf(Stat.entries.first()) }
    var forward by remember { mutableStateOf(true) }
    fun go(to: Stat) {
        forward = to.ordinal > kind.ordinal
        kind = to
    }
    Column(modifier.fillMaxWidth()) {
        // Your picks
        AnimatedVisibility(selected.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                selected.forEach { id ->
                    Row(
                        Modifier.clip(Shapes.Capsule).background(Palette.Accent).pressable(haptic = true) { onChange(selected - id) }
                            .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(hobbyName(id), style = Ty.subhead.copy(fontWeight = FontWeight.SemiBold), color = Palette.OnAccent, maxLines = 1)
                        HGap(6.dp)
                        GlyphIcon(Glyph.Close, Palette.OnAccent.copy(alpha = 0.6f), size = 11.dp, description = "Remove ${hobbyName(id)}")
                    }
                }
            }
        }
        // The kinds, with how many you've picked in each
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat.entries.forEach { stat ->
                val on = stat == kind
                val count = Hobbies.of(stat).count { it.id in selected }
                Row(
                    Modifier.chosen(on).clip(Shapes.Capsule)
                        .background(if (on) Palette.Label else Color.Transparent)
                        .border(1.dp, if (on) Color.Transparent else Palette.EdgeStrong, Shapes.Capsule)
                        .pressable(haptic = true) { go(stat) }
                        .padding(horizontal = 15.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stat.label, style = Ty.subhead.copy(fontWeight = FontWeight.SemiBold), color = if (on) Palette.Bg else Palette.Label)
                    if (count > 0) {
                        HGap(7.dp)
                        Box(Modifier.size(20.dp).clip(CircleShape).background(Palette.Accent), contentAlignment = Alignment.Center) {
                            Text("$count", style = Ty.caption.copy(fontWeight = FontWeight.Bold), color = Palette.OnAccent)
                        }
                    }
                }
            }
        }
        Gap(18.dp)
        // One kind at a time; swipe to the next
        var dragged by remember { mutableStateOf(0f) }
        AnimatedContent(
            kind,
            modifier = Modifier.fillMaxWidth().pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val i = kind.ordinal
                        if (dragged < -80f && i < Stat.entries.lastIndex) go(Stat.entries[i + 1])
                        if (dragged > 80f && i > 0) go(Stat.entries[i - 1])
                        dragged = 0f
                    },
                    onDragCancel = { dragged = 0f },
                ) { _, dx -> dragged += dx }
            },
            transitionSpec = {
                val dir = if (forward) 1 else -1
                (slideInHorizontally(tween(260)) { it / 4 * dir } + fadeIn(tween(200))) togetherWith
                    (slideOutHorizontally(tween(220)) { -it / 4 * dir } + fadeOut(tween(140)))
            },
            label = "kind",
        ) { stat ->
            Column(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(stat.label, style = Ty.title2, color = Palette.Label)
                    HGap(10.dp)
                    Text(stat.blurb, style = Ty.footnote, color = Palette.Label3, modifier = Modifier.padding(bottom = 4.dp))
                }
                Gap(14.dp)
                Hobbies.of(stat).chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { h ->
                            val on = h.id in selected
                            HobbyTile(h.name, on, enabled = on || !full, Modifier.weight(1f)) {
                                onChange(if (on) selected - h.id else if (full) selected else selected + h.id)
                            }
                        }
                        if (pair.size == 1) Box(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** One hobby, a tile you tap: outlined until it's yours, then sand with a check. */
@Composable
private fun HobbyTile(name: String, on: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val ink by animateColorAsState(
        when {
            on -> Palette.OnAccent
            enabled -> Palette.Label
            else -> Palette.Label3
        },
        tween(200),
        label = "ink",
    )
    Row(
        modifier.chosen(on).heightIn(min = 58.dp).lit(on, Shapes.Thumb, base = groupFill)
            .then(if (on) Modifier else Modifier.rim(Shapes.Thumb))
            .pressable(enabled = enabled, haptic = true, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            name,
            style = Ty.callout.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium),
            color = ink,
            modifier = Modifier.weight(1f),
            maxLines = 2,
        )
        if (on) GlyphIcon(Glyph.Check, Palette.OnAccent, size = 14.dp)
    }
}

/** One answer among a few: a card you tap, with a check. */
@Composable
fun Option(title: String, subtitle: String?, on: Boolean, modifier: Modifier = Modifier, leading: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    Row(
        modifier.chosen(on).fillMaxWidth().heightIn(min = 64.dp).lit(on, Shapes.Group, base = groupFill, color = Palette.Accent.copy(alpha = 0.12f))
            .then(if (on) Modifier.border(1.5.dp, Palette.Accent, Shapes.Group) else Modifier.rim(Shapes.Group))
            .pressable(haptic = true, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            HGap(14.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = Ty.body.copy(fontWeight = FontWeight.Medium), color = Palette.Label)
            if (subtitle != null) Text(subtitle, style = Ty.footnote, color = Palette.Label2)
        }
        HGap(12.dp)
        Check(on)
    }
}

// ----------------------------------------------------------------- prompts

/**
 * Three prompt slots. Tapping one opens a full-height editor: pick a prompt,
 * then write the answer. Returns to the slots on Done.
 */
@Composable
fun PromptsEditor(
    answers: List<Answer>,
    onChange: (List<Answer>) -> Unit,
    modifier: Modifier = Modifier,
    onEditing: (Boolean) -> Unit = {},
    header: @Composable () -> Unit = {},
) {
    var editing by remember { mutableStateOf<Int?>(null) }
    var choosing by remember { mutableStateOf(false) }
    var draftPrompt by remember { mutableStateOf<String?>(null) }
    var draftText by remember { mutableStateOf("") }

    fun open(slot: Int) {
        val a = answers.getOrNull(slot)
        editing = slot
        draftPrompt = a?.prompt
        draftText = a?.text.orEmpty()
        choosing = a == null
        onEditing(true)
    }

    fun close() {
        editing = null
        choosing = false
        onEditing(false)
    }

    val slot = editing
    if (slot == null) {
        Column(modifier.fillMaxWidth()) {
            header()
            (0 until SocialLimits.PROMPTS).forEach { i ->
                val a = answers.getOrNull(i)
                Column(
                    Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(Shapes.Group).background(groupFill).rim(Shapes.Group).pressable { open(minOf(i, answers.size)) }.padding(16.dp),
                ) {
                    if (a == null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Choose a prompt", style = Ty.body, color = Palette.Label2, modifier = Modifier.weight(1f))
                            GlyphIcon(Glyph.Plus, Palette.Accent, size = 18.dp)
                        }
                    } else {
                        Text(promptText(a.prompt), style = Ty.footnote, color = Palette.Label2)
                        Gap(4.dp)
                        Text(a.text, style = Ty.title3, color = Palette.Label)
                    }
                }
            }
        }
        return
    }

    val used = answers.mapIndexedNotNull { i, a -> if (i != slot) a.prompt else null }.toSet()
    Column(modifier.fillMaxSize()) {
        if (choosing) {
            NavBar("Choose a prompt", onBack = { if (draftPrompt == null) close() else choosing = false })
            Group(Modifier.padding(top = 8.dp)) {
                val options = Prompts.all.filter { it.id !in used }
                options.forEachIndexed { i, p ->
                    Cell(p.text, divider = i < options.lastIndex, onClick = {
                        draftPrompt = p.id
                        choosing = false
                    }) {
                        if (p.id == draftPrompt) GlyphIcon(Glyph.Check, Palette.Accent, size = 16.dp)
                    }
                }
            }
        } else {
            val prompt = draftPrompt ?: return@Column
            NavBar(onBack = ::close, trailing = {
                BarButton("Done", bold = true, enabled = draftText.isNotBlank()) {
                    val a = Answer(prompt, draftText.trim())
                    onChange(if (slot < answers.size) answers.toMutableList().also { it[slot] = a } else answers + a)
                    close()
                }
            })
            Text(promptText(prompt), style = Ty.title2, color = Palette.Label, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
            Text("Change prompt", style = Ty.subhead, color = Palette.Accent, modifier = Modifier.tap { choosing = true }.padding(vertical = 6.dp))
            Gap(12.dp)
            Field(draftText, { draftText = it }, "Your answer", lines = 4, maxLength = SocialLimits.ANSWER_MAX)
            Text(
                "${draftText.length}/${SocialLimits.ANSWER_MAX}",
                style = Ty.caption,
                color = Palette.Label3,
                modifier = Modifier.align(Alignment.End).padding(top = 6.dp),
            )
            if (slot < answers.size) {
                Gap(20.dp)
                Button("Remove answer", Modifier.fillMaxWidth(), style = ButtonStyle.Destructive) {
                    onChange(answers.filterIndexed { i, _ -> i != slot })
                    close()
                }
            }
        }
    }
}

/** A thin row of "x of n" progress, like "3 of 5–10 picked". */
@Composable
fun CountLine(text: String, ok: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (ok) Palette.Accent else Palette.Surface3))
        HGap(8.dp)
        Text(text, style = Ty.footnote.copy(fontWeight = FontWeight.Medium), color = if (ok) Palette.Accent else Palette.Label2)
    }
}
