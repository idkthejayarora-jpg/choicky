package com.choicky.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.net.SocialActions
import com.choicky.app.net.SocialState
import com.choicky.app.ui.components.ActionButton
import com.choicky.app.ui.components.ButtonKind
import com.choicky.app.ui.components.CapsuleBar
import com.choicky.app.ui.components.CircleGlyphButton
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.GlassCard
import com.choicky.app.ui.components.GlassField
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.GlyphIcon
import com.choicky.app.ui.components.GroupFooter
import com.choicky.app.ui.components.GroupHeader
import com.choicky.app.ui.components.GroupedList
import com.choicky.app.ui.components.HoldButton
import com.choicky.app.ui.components.LabeledSlider
import com.choicky.app.ui.components.ListRow
import com.choicky.app.ui.components.PrimaryButton
import com.choicky.app.ui.components.RowGap
import com.choicky.app.ui.components.ScreenHeader
import com.choicky.app.ui.components.SectionTitle
import com.choicky.app.ui.components.Shapes
import com.choicky.app.ui.components.Tag
import com.choicky.app.ui.components.pressable
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.numberStyle
import com.choicky.app.ui.theme.statColor
import com.choicky.core.Clock
import com.choicky.core.Stat
import com.choicky.core.social.Hobbies
import com.choicky.core.social.PlanDetail
import com.choicky.core.social.PlanInput
import com.choicky.core.social.PlanSummary
import com.choicky.core.social.SocialLimits
import com.choicky.core.social.problems
import java.time.Instant
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun hobbyColor(id: String): Color = Hobbies[id]?.let { statColor(it.stat) } ?: Palette.Graphite

private fun statLabel(s: Stat): String = s.name.lowercase().replaceFirstChar { it.uppercase() }

/** Plans this week in your city: the District side. Your own plans first, then everything open. */
@Composable
fun PlansScreen(social: SocialState, actions: SocialActions, onOpenPlan: (String) -> Unit, onHost: () -> Unit, onOpenYou: () -> Unit) {
    LaunchedEffect(Unit) { actions.refreshPlans(social.planFilter) }
    val city = social.me?.profile?.city?.let(::cityName) ?: "your city"
    val mine = social.myPlans.sortedBy { it.startsAt }
    val mineIds = mine.map { it.id }.toSet()
    val open = social.plans.filter { it.id !in mineIds }.sortedBy { it.startsAt }

    ScreenColumn {
        ScreenHeader("Plans", overline = city) {
            CircleGlyphButton(Glyph.Plus, tint = Palette.Accent, onClick = onHost)
            CircleGlyphButton(Glyph.Person, onClick = onOpenYou)
        }
        ChipScroller {
            ChoiceChip("All", social.planFilter == null) { actions.refreshPlans(null) }
            Stat.entries.forEach { s ->
                ChoiceChip(statLabel(s), social.planFilter == s, color = statColor(s)) { actions.refreshPlans(s) }
            }
        }

        if (mine.isNotEmpty()) {
            SectionTitle("Yours")
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                mine.forEach { PlanCard(it) { onOpenPlan(it.id) } }
            }
        }

        SectionTitle(if (social.planFilter == null) "Open in $city" else "${statLabel(social.planFilter)} in $city")
        if (open.isEmpty()) {
            EmptyCard(
                Glyph.Calendar,
                "Nothing open yet",
                "Plans start small. Host one for 2 to 20 people, and the people who join will see where to meet.",
                action = "Host a plan",
                onAction = onHost,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                open.forEach { PlanCard(it) { onOpenPlan(it.id) } }
            }
        }
        GroupFooter("Meet in public places. The venue is only shown to people who join.")
    }
}

@Composable
fun PlanCard(p: PlanSummary, onClick: () -> Unit) {
    val c = hobbyColor(p.hobby)
    val (dow, day) = planDay(p.startsAt)
    GlassCard(Modifier.fillMaxWidth(), padding = 14.dp, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.width(54.dp).clip(Shapes.Inner).background(c.copy(alpha = 0.16f)).padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(dow, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold), color = c)
                Text(day, style = numberStyle(22.sp), color = Palette.Label)
            }
            RowGap(14.dp)
            Column(Modifier.weight(1f)) {
                Text(p.title, style = MaterialTheme.typography.titleMedium, color = Palette.Label, maxLines = 2)
                Text(
                    "${Hobbies[p.hobby]?.name ?: p.hobby} · ${p.area} · ${planTime(p.startsAt).substringAfter("· ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.Label2,
                    maxLines = 1,
                )
                Gap(6.dp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    when {
                        p.cancelled -> Tag("Cancelled", Palette.Red)
                        p.isHost -> Tag("Hosting", Palette.Accent)
                        p.joined -> Tag("Going", Palette.Green)
                        else -> Text("Hosted by ${p.host.name}", style = MaterialTheme.typography.bodySmall, color = Palette.Label3)
                    }
                }
            }
            RowGap(10.dp)
            Column(horizontalAlignment = Alignment.End) {
                Text("${p.going}/${p.capacity}", style = numberStyle(17.sp, FontWeight.SemiBold), color = if (p.going >= p.capacity) Palette.Orange else Palette.Label)
                Text(if (p.going >= p.capacity) "full" else "going", style = MaterialTheme.typography.bodySmall, color = Palette.Label3)
            }
        }
    }
}

/**
 * One plan. The venue and the guest list appear only once you've joined; the
 * host can cancel or remove someone.
 */
@Composable
fun PlanDetailScreen(
    id: String,
    social: SocialState,
    actions: SocialActions,
    onBack: () -> Unit,
) {
    LaunchedEffect(id) { actions.openPlan(id) }
    val detail: PlanDetail? = social.openPlan?.takeIf { it.plan.id == id }
        ?: (social.myPlans + social.plans).firstOrNull { it.id == id }?.let { PlanDetail(it) }
    val myId = social.me?.userId

    ScreenColumn(bottomSpace = 40.dp) {
        PageTop(onBack)
        if (detail == null) {
            Gap(40.dp)
            Text("Loading…", style = MaterialTheme.typography.bodyLarge, color = Palette.Label2)
            return@ScreenColumn
        }
        val p = detail.plan
        val c = hobbyColor(p.hobby)
        val full = p.going >= p.capacity
        Gap(14.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Tag(Hobbies[p.hobby]?.name ?: p.hobby, c)
            if (p.cancelled) {
                RowGap(8.dp)
                Tag("Cancelled", Palette.Red)
            }
        }
        Text(p.title, style = MaterialTheme.typography.displaySmall, color = Palette.Label, modifier = Modifier.padding(top = 8.dp, bottom = 14.dp))

        GroupedList {
            ListRow(planTime(p.startsAt), leading = { GlyphIcon(Glyph.Calendar, c, size = 22.dp) })
            ListRow(p.area, subtitle = cityName(p.city), leading = { GlyphIcon(Glyph.Pin, c, size = 22.dp) })
            val venue = p.venue
            if (venue != null) {
                ListRow(venue, subtitle = "Venue · only people going can see this", leading = { GlyphIcon(Glyph.Torii, c, size = 22.dp) }, divider = false)
            } else {
                ListRow("Venue shown when you join", titleColor = Palette.Label2, leading = { GlyphIcon(Glyph.Lock, Palette.Label3, size = 22.dp) }, divider = false)
            }
        }

        if (p.note.isNotBlank()) {
            Gap(12.dp)
            GlassCard(Modifier.fillMaxWidth()) {
                Text("From ${p.host.name}", style = MaterialTheme.typography.bodySmall, color = Palette.Label2)
                Gap(4.dp)
                Text(p.note, style = MaterialTheme.typography.bodyLarge, color = Palette.Label)
            }
        }

        SectionTitle("Going")
        GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${p.going}", style = numberStyle(28.sp), color = Palette.Label)
                Text(" of ${p.capacity}", style = MaterialTheme.typography.bodyLarge, color = Palette.Label2, modifier = Modifier.padding(bottom = 3.dp))
                Box(Modifier.weight(1f))
                Text(if (full) "Full" else "${p.capacity - p.going} spots left", style = MaterialTheme.typography.bodyMedium, color = if (full) Palette.Orange else Palette.Green)
            }
            Gap(10.dp)
            CapsuleBar(p.going / p.capacity.toFloat(), color = c)
        }
        if (detail.attendees.isNotEmpty()) {
            Gap(10.dp)
            var confirming by remember { mutableStateOf<String?>(null) }
            GroupedList {
                detail.attendees.forEachIndexed { i, a ->
                    val isHost = a.id == p.host.id
                    ListRow(
                        a.name + if (a.id == myId) " (you)" else "",
                        leading = { Avatar(a.name, listOf(p.hobby), 32.dp) },
                        divider = i < detail.attendees.lastIndex,
                    ) {
                        when {
                            isHost -> Tag("Host", Palette.Accent)
                            p.isHost && !p.cancelled -> Text(
                                if (confirming == a.id) "Confirm" else "Remove",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (confirming == a.id) Palette.Red else Palette.Label2,
                                modifier = Modifier.pressable {
                                    if (confirming == a.id) {
                                        confirming = null
                                        actions.removeFromPlan(p.id, a.id)
                                    } else {
                                        confirming = a.id
                                    }
                                }.padding(4.dp),
                            )
                        }
                    }
                }
            }
        } else if (!p.joined) {
            GroupFooter("Join to see who's going.")
        }

        Gap(20.dp)
        when {
            p.cancelled -> GroupFooter("This plan was cancelled by the host.")
            p.isHost -> HoldButton("Hold to cancel this plan", Modifier.fillMaxWidth()) { actions.cancelPlan(p.id) }
            p.joined -> ActionButton("Leave plan", Modifier.fillMaxWidth(), kind = ButtonKind.Tinted, color = Palette.Red) { actions.leavePlan(p.id) }
            full -> PrimaryButton("Plan is full", Modifier.fillMaxWidth(), enabled = false) {}
            else -> PrimaryButton("Join", Modifier.fillMaxWidth(), color = c, sub = "${p.capacity - p.going} spots left · hosted by ${p.host.name}", enabled = !social.busy) { actions.joinPlan(p.id) }
        }
        Gap(12.dp)
        GroupFooter("Meet in a public place and tell someone where you're going. If anything feels off, leave and report them from their profile.")
    }
}

private val StartTimes = listOf(
    LocalTime.of(7, 0), LocalTime.of(8, 30), LocalTime.of(10, 0), LocalTime.of(12, 0), LocalTime.of(16, 0),
    LocalTime.of(17, 30), LocalTime.of(18, 30), LocalTime.of(19, 30), LocalTime.of(20, 30),
)

/** Host a plan: hobby, title, when, where, how many. Posting makes you the host and first member. */
@Composable
fun HostPlanScreen(social: SocialState, actions: SocialActions, clock: Clock, onBack: () -> Unit, onPosted: (String) -> Unit) {
    val myHobbies = social.me?.profile?.hobbies.orEmpty()
    var hobby by remember { mutableStateOf(myHobbies.firstOrNull() ?: Hobbies.all.first().id) }
    var showAll by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var dayOffset by remember { mutableIntStateOf(1) }
    var time by remember { mutableStateOf(LocalTime.of(18, 30)) }
    var area by remember { mutableStateOf("") }
    var venue by remember { mutableStateOf("") }
    var capacity by remember { mutableIntStateOf(6) }
    var note by remember { mutableStateOf("") }
    var tried by remember { mutableStateOf(false) }
    var submitted by remember { mutableStateOf(false) }

    val startsAt = clock.date.plusDays(dayOffset.toLong()).atTime(time).atZone(clock.zone).toInstant()
    val input = PlanInput(hobby, title.trim(), startsAt.toString(), area.trim(), venue.trim(), capacity, note.trim())
    val problems = input.problems(Instant.ofEpochMilli(clock.nowMillis))

    // Leave this page once the server has the plan.
    LaunchedEffect(social.openPlan) {
        val p = social.openPlan?.plan
        if (submitted && p != null && p.isHost && p.title == input.title) onPosted(p.id)
    }

    ScreenColumn(bottomSpace = 40.dp) {
        PageTop(onBack)
        Text("Host a plan", style = MaterialTheme.typography.displaySmall, color = Palette.Label, modifier = Modifier.padding(top = 10.dp))
        Text("Small and specific works best: a time, a place, a thing to do.", style = MaterialTheme.typography.bodyMedium, color = Palette.Label2)

        GroupHeader("Hobby")
        ChipFlow {
            val shown = if (showAll || myHobbies.isEmpty()) Hobbies.all.map { it.id } else myHobbies
            shown.forEach { id -> HobbyChip(id, selected = hobby == id) { hobby = id } }
            if (myHobbies.isNotEmpty()) ChoiceChip(if (showAll) "Fewer" else "All hobbies", false) { showAll = !showAll }
        }

        GroupHeader("Title")
        GlassField("Thursday evening bouldering", title, { title = it }, maxLength = SocialLimits.PLAN_TITLE_MAX)

        GroupHeader("When")
        ChipScroller {
            (0..13).forEach { d ->
                val date = clock.date.plusDays(d.toLong())
                val label = when (d) {
                    0 -> "Today"
                    1 -> "Tomorrow"
                    else -> date.format(DateTimeFormatter.ofPattern("EEE d", Locale.ENGLISH))
                }
                ChoiceChip(label, dayOffset == d) { dayOffset = d }
            }
        }
        Gap(8.dp)
        ChipScroller {
            StartTimes.forEach { t ->
                ChoiceChip(t.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)).lowercase(), time == t) { time = t }
            }
        }

        GroupHeader("Where")
        GlassField("Area, like Baner or Indiranagar", area, { area = it }, glyph = Glyph.Pin, maxLength = SocialLimits.PLAN_PLACE_MAX)
        Gap(8.dp)
        GlassField("Venue, like Boulder Box, 2nd floor", venue, { venue = it }, glyph = Glyph.Lock, maxLength = SocialLimits.PLAN_PLACE_MAX)
        GroupFooter("Everyone in your city sees the area. Only people who join see the venue.")

        GroupHeader("Size")
        GroupedList {
            LabeledSlider("People, including you", capacity, SocialLimits.PLAN_CAPACITY_MIN, SocialLimits.PLAN_CAPACITY_MAX, 1, color = hobbyColor(hobby)) { capacity = it }
        }

        GroupHeader("Note")
        GlassField("What to bring, skill level, how to find you", note, { note = it }, maxLength = SocialLimits.PLAN_NOTE_MAX, lines = 3)

        if (tried && problems.isNotEmpty()) {
            Gap(14.dp)
            problems.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, color = Palette.Orange) }
        }
        Gap(20.dp)
        PrimaryButton("Post plan", Modifier.fillMaxWidth(), color = hobbyColor(hobby), sub = planTime(startsAt.toString()), enabled = !social.busy) {
            tried = true
            if (problems.isEmpty()) {
                submitted = true
                actions.hostPlan(input)
            }
        }
    }
}
