package com.choicky.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import com.choicky.app.ui.components.pressable
import com.choicky.app.ui.components.rim
import com.choicky.app.ui.components.groupFill
import com.choicky.app.ui.components.GlyphIcon
import com.choicky.app.ui.components.LocalSite
import com.choicky.app.ui.CalendarEvent
import com.choicky.app.ui.Device
import com.choicky.app.ui.components.arrive
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import com.choicky.app.net.SocialActions
import com.choicky.app.net.SocialState
import com.choicky.app.ui.components.Alert
import com.choicky.app.ui.components.BarButton
import com.choicky.app.ui.components.Button
import com.choicky.app.ui.components.ButtonStyle
import com.choicky.app.ui.components.Cell
import com.choicky.app.ui.components.Check
import com.choicky.app.ui.components.Chip
import com.choicky.app.ui.components.ChipFlow
import com.choicky.app.ui.components.ChipRow
import com.choicky.app.ui.components.Divider
import com.choicky.app.ui.components.Empty
import com.choicky.app.ui.components.Field
import com.choicky.app.ui.components.Footer
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.Group
import com.choicky.app.ui.components.HGap
import com.choicky.app.ui.components.Header
import com.choicky.app.ui.components.LargeTitle
import com.choicky.app.ui.components.LocalInsets
import com.choicky.app.ui.components.NavBar
import com.choicky.app.ui.components.Page
import com.choicky.app.ui.components.RoundButton
import com.choicky.app.ui.components.Segmented
import com.choicky.app.ui.components.Shapes
import com.choicky.app.ui.components.tap
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import com.choicky.core.Clock
import com.choicky.core.Stat
import com.choicky.core.social.Audience
import com.choicky.core.social.Gender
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

/** Plans this week in your city: yours first, then everything open. */
@Composable
fun PlansScreen(social: SocialState, actions: SocialActions, onOpen: (String) -> Unit, onHost: () -> Unit) {
    LaunchedEffect(Unit) { actions.refreshPlans(social.planFilter) }
    val city = social.me?.profile?.city?.let(::cityName) ?: "your city"
    val mine = social.myPlans.sortedBy { it.startsAt }
    val mineIds = mine.map { it.id }.toSet()
    val open = social.plans.filter { it.id !in mineIds }.sortedBy { it.startsAt }

    Column(Modifier.fillMaxSize()) {
        LargeTitle("Plans") {
            RoundButton(Glyph.Plus, size = 40.dp, background = Color.Transparent, tint = Palette.Accent, iconSize = 22.dp, description = "Host a plan", onClick = onHost)
        }
        Page(padding = 0.dp) {
            ChipRow(Modifier.padding(horizontal = 16.dp)) {
                Chip("All", social.planFilter == null) { actions.refreshPlans(null) }
                Stat.entries.forEach { s -> Chip(s.label, social.planFilter == s) { actions.refreshPlans(s) } }
            }
            Column(Modifier.padding(horizontal = 16.dp)) {
                if (mine.isNotEmpty()) {
                    Header("Your plans")
                    PlanList(mine, onOpen)
                }
                Header(if (social.planFilter == null) "Open in $city" else "${social.planFilter.label} in $city")
                if (open.isEmpty()) {
                    Empty("Nothing open yet", "Host one for 2 to 20 people. Only people who join see where to meet.") {
                        Button("Host a plan", style = ButtonStyle.Gray, onClick = onHost)
                    }
                } else {
                    PlanList(open, onOpen)
                }
                Footer("Meet in public places. The venue is only shown to people who join.")
                Footer("Turning up to plans you join, and saying who came afterwards, helps you in Discover. Not turning up counts against you.")
            }
        }
    }
}

@Composable
private fun PlanList(plans: List<PlanSummary>, onOpen: (String) -> Unit) {
    Group {
        plans.forEachIndexed { i, p ->
            Column(Modifier.arrive(i, distance = 12.dp)) {
                PlanRow(p) { onOpen(p.id) }
                if (i < plans.lastIndex) Divider(inset = 80.dp)
            }
        }
    }
}

@Composable
private fun PlanRow(p: PlanSummary, onClick: () -> Unit) {
    val (dow, day) = planDay(p.startsAt)
    val full = p.going >= p.capacity
    Row(Modifier.fillMaxWidth().tap(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(50.dp).clip(Shapes.Thumb).background(Palette.Surface2).padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(dow, style = Ty.caption.copy(fontWeight = FontWeight.SemiBold), color = Palette.Accent)
            Text(day, style = Ty.title2, color = Palette.Label)
        }
        HGap(14.dp)
        Column(Modifier.weight(1f)) {
            Text(p.title, style = Ty.headline, color = if (p.cancelled) Palette.Label3 else Palette.Label, maxLines = 2)
            Text(
                "${Hobbies[p.hobby]?.name ?: p.hobby} · ${p.area} · ${planTime(p.startsAt).substringAfter("· ")}",
                style = Ty.footnote,
                color = Palette.Label2,
                maxLines = 1,
            )
            val status = when {
                p.cancelled -> "Cancelled"
                p.checkInOpen -> "Say who came"
                p.isHost -> "You're hosting"
                p.joined -> "You're going"
                else -> "Hosted by ${p.host.name}"
            }
            Text(
                if (p.audience == Audience.WOMEN) "${p.audience.label} · $status" else status,
                style = Ty.footnote,
                color = if (p.cancelled) Palette.Red else if (p.isHost || p.joined) Palette.Accent else Palette.Label3,
            )
        }
        HGap(8.dp)
        Text(if (full) "Full" else "${p.going}/${p.capacity}", style = Ty.subhead, color = Palette.Label2)
    }
}

/** One plan. The venue and guest list appear once you've joined; the host can cancel or remove someone. */
@Composable
fun PlanDetailScreen(id: String, social: SocialState, actions: SocialActions, device: Device, onBack: () -> Unit) {
    val insets = LocalInsets.current
    val site = LocalSite.current
    LaunchedEffect(id) { actions.openPlan(id) }
    val detail: PlanDetail? = social.openPlan?.takeIf { it.plan.id == id }
        ?: (social.myPlans + social.plans).firstOrNull { it.id == id }?.let { PlanDetail(it) }
    val myId = social.me?.userId
    var cancelling by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Pair<String, String>?>(null) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(top = insets.top)) {
            NavBar(onBack = onBack, backLabel = "Plans")
            if (detail == null) return@Column
            val p = detail.plan
            val full = p.going >= p.capacity
            Page {
                Text(Hobbies[p.hobby]?.name ?: p.hobby, style = Ty.subhead, color = Palette.Label2, modifier = Modifier.padding(top = 8.dp))
                Text(p.title, style = Ty.title1, color = Palette.Label, modifier = Modifier.padding(top = 2.dp, bottom = 16.dp))
                Group {
                    if (p.audience == Audience.WOMEN) Cell(p.audience.label, subtitle = "Only women can see or join this plan")
                    Cell(planTime(p.startsAt))
                    Cell(p.area, subtitle = cityName(p.city))
                    val venue = p.venue
                    if (venue != null) {
                        Cell(venue, subtitle = "Only people going can see this", divider = false)
                    } else {
                        Cell("Venue shown when you join", titleColor = Palette.Label2, divider = false)
                    }
                }
                if (!p.cancelled && !p.checkInOpen) PlanActions(p, device)
                if (p.note.isNotBlank()) {
                    Header("From ${p.host.name}")
                    Group { Text(p.note, style = Ty.body, color = Palette.Label, modifier = Modifier.padding(16.dp)) }
                }
                Header("Going · ${p.going} of ${p.capacity}")
                if (detail.attendees.isNotEmpty()) {
                    Group {
                        detail.attendees.forEachIndexed { i, a ->
                            val isHost = a.id == p.host.id
                            Cell(
                                a.name + if (a.id == myId) " (you)" else "",
                                value = if (isHost) "Host" else null,
                                divider = i < detail.attendees.lastIndex,
                            ) {
                                if (!isHost && p.isHost && !p.cancelled && !p.checkInOpen) {
                                    BarButton("Remove", color = Palette.Red) { removing = p.id to a.id }
                                }
                            }
                        }
                    }
                } else {
                    Footer(if (p.joined) "Just you so far." else "Join to see who's going.")
                }
                if (p.checkInOpen && myId != null) {
                    WhoCame(detail, myId, busy = social.busy) { actions.markAttendance(p.id, it) }
                }
                Gap(24.dp)
                when {
                    p.cancelled -> Footer("The host cancelled this plan.")
                    p.checkInOpen -> Unit
                    p.isHost -> Button("Cancel plan", Modifier.fillMaxWidth(), style = ButtonStyle.Destructive) { cancelling = true }
                    p.joined -> Button("Leave plan", Modifier.fillMaxWidth(), style = ButtonStyle.Destructive) { actions.leavePlan(p.id) }
                    full -> Button("Plan is full", Modifier.fillMaxWidth(), enabled = false) {}
                    else -> Button("Join", Modifier.fillMaxWidth(), loading = social.busy) { actions.joinPlan(p.id) }
                }
                // A link anyone can open: the plan's public side, and a way into Choicky to join it.
                if (p.audience == Audience.EVERYONE && !p.cancelled && !p.checkInOpen && site.isNotEmpty()) {
                    Gap(4.dp)
                    Button("Share plan", Modifier.fillMaxWidth(), style = ButtonStyle.Plain) {
                        device.share("${p.title}, ${planTime(p.startsAt)} in ${p.area}. Want to come? $site/p/${p.id}")
                    }
                }
                Footer("Meet in a public place and tell someone where you're going. If anything feels off, leave and report them.")
            }
        }
        Alert(cancelling, "Cancel this plan?", "Everyone who joined will see it's cancelled.", "Cancel plan", destructive = true, cancel = "Keep", onConfirm = {
            detail?.let { actions.cancelPlan(it.plan.id) }
        }, onDismiss = { cancelling = false })
        Alert(removing != null, "Remove from plan?", "They won't be able to join again.", "Remove", destructive = true, onConfirm = {
            removing?.let { (plan, user) -> actions.removeFromPlan(plan, user) }
        }, onDismiss = { removing = null })
    }
}

/**
 * For a plan you're going to (the venue is yours to see): get there, keep it in your calendar,
 * and tell someone where you'll be, which is the plan safety advice made one tap.
 */
@Composable
private fun PlanActions(p: PlanSummary, device: Device) {
    val venue = p.venue ?: return
    val start = runCatching { Instant.parse(p.startsAt).toEpochMilli() }.getOrNull() ?: return
    val place = listOf(venue, p.area, cityName(p.city)).joinToString(", ")
    Gap(12.dp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ActionTile(Glyph.Location, "Directions", Modifier.weight(1f)) { device.openMaps(place) }
        ActionTile(Glyph.Calendar, "Calendar", Modifier.weight(1f)) {
            val notes = listOfNotNull(p.note.takeIf { it.isNotBlank() }, "Hosted by ${p.host.name}, on Choicky.").joinToString("\n\n")
            device.addToCalendar(CalendarEvent(p.title, start, start + 2 * 60 * 60 * 1000L, place, notes))
        }
        ActionTile(Glyph.Send, "Tell a friend", Modifier.weight(1f)) {
            device.share("I'm going to ${p.title}, ${planTime(p.startsAt)}, at $place, with a group from Choicky hosted by ${p.host.name}.")
        }
    }
}

@Composable
private fun ActionTile(glyph: Glyph, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(Shapes.Group).background(groupFill).rim(Shapes.Group).pressable(haptic = true, onClick = onClick).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GlyphIcon(glyph, Palette.Accent, size = 20.dp)
        Gap(6.dp)
        Text(label, style = Ty.footnote.copy(fontWeight = FontWeight.Medium), color = Palette.Label, maxLines = 1)
    }
}

/**
 * After a plan starts, everyone on it ticks who they saw. Someone counts as
 * there once others who were there tick them, so nobody can check themselves
 * in. Nobody sees who ticked whom.
 */
@Composable
private fun WhoCame(detail: PlanDetail, me: String, busy: Boolean, onSave: (List<String>) -> Unit) {
    val others = detail.attendees.filter { it.id != me }
    if (others.isEmpty()) return
    var picked by remember(detail.marked) { mutableStateOf(detail.marked.toSet()) }
    val saved = detail.marked.isNotEmpty() && picked == detail.marked.toSet()
    Header("Who came?")
    Group {
        others.forEachIndexed { i, a ->
            Cell(
                a.name,
                leading = { Check(a.id in picked) },
                divider = i < others.lastIndex,
                onClick = { picked = if (a.id in picked) picked - a.id else picked + a.id },
            )
        }
    }
    Footer("Tick everyone you saw there. Nobody sees who ticked whom.")
    Gap(14.dp)
    Button(
        if (saved) "Saved" else "Save",
        Modifier.fillMaxWidth(),
        style = if (saved) ButtonStyle.Gray else ButtonStyle.Filled,
        enabled = !saved,
        loading = busy,
    ) { onSave(picked.toList()) }
}

private val StartTimes = listOf(
    LocalTime.of(7, 0), LocalTime.of(8, 30), LocalTime.of(10, 0), LocalTime.of(12, 0), LocalTime.of(16, 0),
    LocalTime.of(17, 30), LocalTime.of(18, 30), LocalTime.of(19, 30), LocalTime.of(20, 30),
)

/** Host a plan: hobby, title, when, where, how many. */
@Composable
fun HostPlanScreen(social: SocialState, actions: SocialActions, clock: Clock, onBack: () -> Unit, onPosted: (String) -> Unit, startHobby: String? = null) {
    val insets = LocalInsets.current
    val myHobbies = social.me?.profile?.hobbies.orEmpty()
    var hobby by remember { mutableStateOf(startHobby?.takeIf { Hobbies[it] != null } ?: myHobbies.firstOrNull() ?: Hobbies.all.first().id) }
    var showAll by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var dayOffset by remember { mutableIntStateOf(1) }
    var time by remember { mutableStateOf(LocalTime.of(18, 30)) }
    var area by remember { mutableStateOf("") }
    var venue by remember { mutableStateOf("") }
    var capacity by remember { mutableIntStateOf(6) }
    var note by remember { mutableStateOf("") }
    var audience by remember { mutableStateOf(Audience.EVERYONE) }
    val canHostWomenOnly = social.me?.profile?.gender == Gender.WOMAN
    var tried by remember { mutableStateOf(false) }
    var submitted by remember { mutableStateOf(false) }

    val startsAt = clock.date.plusDays(dayOffset.toLong()).atTime(time).atZone(clock.zone).toInstant()
    val input = PlanInput(
        hobby, title.trim(), startsAt.toString(), area.trim(), venue.trim(), capacity, note.trim(),
        audience = if (canHostWomenOnly) audience else Audience.EVERYONE,
    )
    val problems = input.problems(Instant.ofEpochMilli(clock.nowMillis))

    LaunchedEffect(social.openPlan) {
        val p = social.openPlan?.plan
        if (submitted && p != null && p.isHost && p.title == input.title) onPosted(p.id)
    }

    Column(Modifier.fillMaxSize().padding(top = insets.top, bottom = insets.ime)) {
        NavBar("Host a plan", onBack = onBack, trailing = {
            BarButton("Post", bold = true, enabled = !social.busy) {
                tried = true
                if (problems.isEmpty()) {
                    submitted = true
                    actions.hostPlan(input)
                }
            }
        })
        Page {
            Header("Hobby")
            ChipFlow {
                val shown = if (showAll || myHobbies.isEmpty()) Hobbies.all.map { it.id } else myHobbies
                shown.forEach { id -> Chip(hobbyName(id), hobby == id) { hobby = id } }
                if (myHobbies.isNotEmpty()) Chip(if (showAll) "Fewer" else "More…", false) { showAll = !showAll }
            }
            Header("Title")
            Field(title, { title = it }, "Thursday evening bouldering", maxLength = SocialLimits.PLAN_TITLE_MAX)
            Header("When")
            ChipRow {
                (0..13).forEach { d ->
                    val date = clock.date.plusDays(d.toLong())
                    val label = when (d) {
                        0 -> "Today"
                        1 -> "Tomorrow"
                        else -> date.format(DateTimeFormatter.ofPattern("EEE d", Locale.ENGLISH))
                    }
                    Chip(label, dayOffset == d) { dayOffset = d }
                }
            }
            Gap(8.dp)
            ChipRow {
                StartTimes.forEach { t ->
                    Chip(t.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)).lowercase(), time == t) { time = t }
                }
            }
            Header("Where")
            Field(area, { area = it }, "Area, like Baner or Indiranagar", maxLength = SocialLimits.PLAN_PLACE_MAX)
            Gap(8.dp)
            Field(venue, { venue = it }, "Venue, like Boulder Box, 2nd floor", maxLength = SocialLimits.PLAN_PLACE_MAX)
            Footer("Everyone in your city sees the area. Only people who join see the venue.")
            Header("Size")
            Group {
                Row(Modifier.padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("$capacity people, including you", style = Ty.body, color = Palette.Label, modifier = Modifier.weight(1f))
                    Stepper(capacity, SocialLimits.PLAN_CAPACITY_MIN, SocialLimits.PLAN_CAPACITY_MAX) { capacity = it }
                }
            }
            if (canHostWomenOnly) {
                Header("Who can join")
                Segmented(Audience.entries, audience, { it.label }) { audience = it }
                Footer(if (audience == Audience.WOMEN) "Only women in your city will see this plan or be able to join." else "Anyone in your city can see and join.")
            }
            Header("Note")
            Field(note, { note = it }, "What to bring, skill level, how to find you", maxLength = SocialLimits.PLAN_NOTE_MAX, lines = 3)
            if (tried && problems.isNotEmpty()) {
                Gap(14.dp)
                problems.forEach { Text(it, style = Ty.footnote, color = Palette.Red, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)) }
            }
        }
    }
}

/** iOS stepper: minus and plus in one capsule. */
@Composable
fun Stepper(value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Row(Modifier.clip(Shapes.Thumb).background(Palette.Surface2), verticalAlignment = Alignment.CenterVertically) {
        Text("−", style = Ty.title3, color = if (value > min) Palette.Label else Palette.Label3, modifier = Modifier.tap(enabled = value > min) { onChange(value - 1) }.padding(horizontal = 20.dp, vertical = 6.dp))
        Box(Modifier.width(0.5.dp).height(18.dp).background(Palette.Separator))
        Text("+", style = Ty.title3, color = if (value < max) Palette.Label else Palette.Label3, modifier = Modifier.tap(enabled = value < max) { onChange(value + 1) }.padding(horizontal = 20.dp, vertical = 6.dp))
    }
}
