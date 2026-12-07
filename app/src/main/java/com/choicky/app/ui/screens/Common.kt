package com.choicky.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.choicky.app.ui.components.Button
import com.choicky.app.ui.components.ButtonStyle
import com.choicky.app.ui.components.Chip
import com.choicky.app.ui.components.ChipFlow
import com.choicky.app.ui.components.Field
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.GlyphIcon
import com.choicky.app.ui.components.Group
import com.choicky.app.ui.components.groupFill
import com.choicky.app.ui.components.Cell
import com.choicky.app.ui.components.HGap
import com.choicky.app.ui.components.NavBar
import com.choicky.app.ui.components.BarButton
import com.choicky.app.ui.components.Photo
import com.choicky.app.ui.components.Shapes
import com.choicky.app.ui.components.Spinner
import com.choicky.app.ui.components.pressable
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
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// ------------------------------------------------------------- formatting

fun cityName(id: String): String = Cities[id]?.name ?: id
fun hobbyName(id: String): String = Hobbies[id]?.name ?: id
fun promptText(id: String): String = Prompts[id]?.text ?: id

private fun zoned(iso: String) = runCatching { Instant.parse(iso).atZone(ZoneId.systemDefault()) }.getOrNull()

/** "Sat 14 Dec · 6:30 pm" */
fun planTime(iso: String): String =
    zoned(iso)?.format(DateTimeFormatter.ofPattern("EEE d MMM · h:mm a", Locale.ENGLISH))?.replace("AM", "am")?.replace("PM", "pm") ?: iso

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
                                Photo(id, Modifier.fillMaxSize().padding(if (isSelected) 2.5.dp else 0.dp).clip(Shapes.Thumb), description = "Photo ${i + 1}")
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

/** Every hobby, grouped by kind. Between five and ten. */
@Composable
fun HobbyPicker(selected: List<String>, onChange: (List<String>) -> Unit, modifier: Modifier = Modifier) {
    val full = selected.size >= SocialLimits.HOBBIES_MAX
    Column(modifier.fillMaxWidth()) {
        Stat.entries.forEach { stat ->
            Text(stat.label, style = Ty.headline, color = Palette.Label, modifier = Modifier.padding(top = 18.dp, bottom = 10.dp))
            ChipFlow {
                Hobbies.of(stat).forEach { h ->
                    val on = h.id in selected
                    Chip(h.name, on, enabled = on || !full) {
                        onChange(if (on) selected - h.id else if (full) selected else selected + h.id)
                    }
                }
            }
        }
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
                    Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(Shapes.Group).background(groupFill).pressable { open(minOf(i, answers.size)) }.padding(16.dp),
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
        if (ok) {
            GlyphIcon(Glyph.Check, Palette.Green, size = 14.dp)
            HGap(6.dp)
        }
        Text(text, style = Ty.footnote, color = if (ok) Palette.Label2 else Palette.Label2)
    }
}
