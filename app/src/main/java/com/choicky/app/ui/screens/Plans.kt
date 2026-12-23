package com.choicky.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.choicky.app.net.SocialActions
import com.choicky.app.net.SocialState
import com.choicky.app.ui.CalendarEvent
import com.choicky.app.ui.Device
import com.choicky.app.ui.components.Alert
import com.choicky.app.ui.components.Avatar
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
import com.choicky.app.ui.components.GlyphIcon
import com.choicky.app.ui.components.Group
import com.choicky.app.ui.components.HGap
import com.choicky.app.ui.components.Header
import com.choicky.app.ui.components.LargeTitle
import com.choicky.app.ui.components.LocalInsets
import com.choicky.app.ui.components.LocalLight
import com.choicky.app.ui.components.LocalSite
import com.choicky.app.ui.components.NavBar
import com.choicky.app.ui.components.Page
import com.choicky.app.ui.components.RoundButton
import com.choicky.app.ui.components.Segmented
import com.choicky.app.ui.components.Shapes
import com.choicky.app.ui.components.Spinner
import com.choicky.app.ui.components.arrive
import com.choicky.app.ui.components.groupFill
import com.choicky.app.ui.components.pressable
import com.choicky.app.ui.components.rim
import com.choicky.app.ui.components.tap
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import com.choicky.core.Clock
import com.choicky.core.Stat
import com.choicky.core.social.Audience
import com.choicky.core.social.Credit
import com.choicky.core.social.Gender
import com.choicky.core.social.Hobbies
import com.choicky.core.social.Idea
import com.choicky.core.social.PlanDetail
import com.choicky.core.social.PlanInput
import com.choicky.core.social.PlanPicks
import com.choicky.core.social.PlanSummary
import com.choicky.core.social.SocialLimits
import com.choicky.core.social.Spark
import com.choicky.core.social.Worlds
import com.choicky.core.social.problems
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Plans in your city: yours, a few picked for you, the ones that could happen (sparks), then
 * everything open by date. This is where someone new lands, so there's always something to do on it.
 */
@Composable
fun PlansScreen(social: SocialState, actions: SocialActions, clock: Clock, onOpen: (String) -> Unit, onHost: (String?) -> Unit, onAtlas: () -> Unit = {}, onIdea: (Idea) -> Unit = {}) {
    LaunchedEffect(Unit) {
        actions.refreshPlans(social.planFilter)
        actions.refreshSparks()
        actions.refreshCity()
    }
    val world = Worlds[social.me?.profile?.city]
    val city = social.me?.profile?.city?.let(::cityName) ?: "your city"
    val mine = social.myPlans.sortedBy { it.startsAt }
    val mineIds = mine.map { it.id }.toSet()
    val open = social.plans.filter { it.id !in mineIds }.sortedBy { it.startsAt }
    val all = social.planFilter == null
    val picks = if (all) open.filter { it.pick } else emptyList()

    Column(Modifier.fillMaxSize()) {
        LargeTitle("Plans") {
            RoundButton(Glyph.Plus, size = 44.dp, background = Color.Transparent, tint = Palette.Accent, iconSize = 22.dp, description = "Host a plan") { onHost(null) }
        }
        Page(padding = 0.dp) {
            if (world != null) {
                Box(Modifier.padding(horizontal = 16.dp)) { CityCard(world, social, clock, onAtlas) }
                Gap(14.dp)
            }
            ChipRow(Modifier.padding(horizontal = 16.dp)) {
                Chip("All", all) { actions.refreshPlans(null) }
                Stat.entries.forEach { s -> Chip(s.label, social.planFilter == s) { actions.refreshPlans(s) } }
            }
            if (!social.plansLoaded) {
                Box(Modifier.fillMaxWidth().padding(vertical = 96.dp), contentAlignment = Alignment.Center) { Spinner() }
                return@Page
            }
            if (mine.isNotEmpty()) Column(Modifier.padding(horizontal = 16.dp)) {
                Header("Your plans")
                PlanList(mine, onOpen)
            }
            if (picks.isNotEmpty()) {
                Header("For you", Modifier.padding(horizontal = 16.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    picks.forEachIndexed { i, p -> PickCard(p, Modifier.arrive(i)) { onOpen(p.id) } }
                }
            }
            // With little on, something to put on: real places, right for the month, filled in.
            val ideas = if (all && world != null) world.ideasFor(clock.date, social.me?.profile?.hobbies.orEmpty(), social.me?.input?.haunts.orEmpty()).take(4) else emptyList()
            val quiet = open.size < PlanPicks.MIN_OPEN
            if (quiet && ideas.isNotEmpty()) {
                Header("Start something", Modifier.padding(horizontal = 16.dp))
                IdeaRow(ideas, world!!, clock, onIdea)
            }
            Column(Modifier.padding(horizontal = 16.dp)) {
                val sparks = if (all) social.sparks else emptyList()
                // With nothing open, what could happen comes first; otherwise it follows the week.
                if (open.isEmpty() && sparks.isNotEmpty()) SparkSection(sparks, actions, onHost)
                if (open.isEmpty()) {
                    if (sparks.isEmpty() && ideas.isEmpty()) {
                        Header(if (all) "Open in $city" else "${social.planFilter?.label} in $city")
                        Empty("Nothing open yet", "Host one for 2 to 20 people. Only people who join see where to meet.") {
                            Button("Host a plan", style = ButtonStyle.Gray) { onHost(null) }
                        }
                    }
                } else {
                    open.groupBy { planWhen(it.startsAt, clock.date) }.forEach { (label, plans) ->
                        Header(label)
                        PlanList(plans, onOpen)
                    }
                    if (sparks.isNotEmpty()) SparkSection(sparks, actions, onHost)
                }
            }
            if (!quiet && ideas.isNotEmpty()) {
                Header("Start something", Modifier.padding(horizontal = 16.dp))
                IdeaRow(ideas, world!!, clock, onIdea)
            }
            Column(Modifier.padding(horizontal = 16.dp)) {
                Gap(14.dp)
                Footer("Meet in public places. The venue is only shown to people who join.")
                Footer("Turning up to plans you join, and saying who came afterwards, helps you in Discover. Not turning up counts against you.")
            }
        }
    }
}

@Composable
private fun SparkSection(sparks: List<Spark>, actions: SocialActions, onHost: (String?) -> Unit) {
    Header("Could happen")
    SparkList(sparks, onSet = actions::setSpark, onHost = { onHost(it) })
    Footer("Say you're in and we'll tell you when there's a group, or a plan. People see how many are in, not who.")
}

/** A plan picked for you, with the reason. */
@Composable
private fun PickCard(p: PlanSummary, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.width(256.dp).clip(Shapes.Card).background(groupFill).rim(Shapes.Card, strong = true).pressable(haptic = true, onClick = onClick).padding(18.dp),
    ) {
        Text(Hobbies[p.hobby]?.name ?: p.hobby, style = Ty.footnote.copy(fontWeight = FontWeight.Medium), color = Palette.Accent)
        Gap(4.dp)
        Text(p.title, style = Ty.title2, color = Palette.Label, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Gap(8.dp)
        Text(planTime(p.startsAt), style = Ty.footnote, color = Palette.Label2, maxLines = 1)
        Text("${p.area}${p.km?.takeIf { it > 1 }?.let { ", $it km" }.orEmpty()} · ${p.going} of ${p.capacity} going", style = Ty.footnote, color = Palette.Label2, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Gap(12.dp)
        Text(p.why ?: "Hosted by ${p.host.name}", style = Ty.subhead.copy(fontWeight = FontWeight.SemiBold), color = Palette.Glow, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    Row(Modifier.fillMaxWidth().tap(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(50.dp).clip(Shapes.Thumb).background(Palette.Surface2).padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(dow, style = Ty.caption.copy(fontWeight = FontWeight.SemiBold), color = Palette.Accent)
            Text(day, style = Ty.title2, color = Palette.Label)
        }
        HGap(14.dp)
        Column(Modifier.weight(1f)) {
            Text(p.title, style = Ty.headline, color = if (p.cancelled) Palette.Label3 else Palette.Label, maxLines = 2)
            Text(
                "${Hobbies[p.hobby]?.name ?: p.hobby} · ${p.area}${p.km?.takeIf { it > 1 }?.let { " · $it km" }.orEmpty()} · ${planTime(p.startsAt).substringAfter("· ")}",
                style = Ty.footnote,
                color = Palette.Label2,
                maxLines = 1,
            )
            val status = when {
                p.cancelled -> "Cancelled"
                p.checkInOpen -> "Say who came"
                p.isHost -> "You're hosting"
                p.joined -> "You're going"
                else -> p.why ?: "Hosted by ${p.host.name}"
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
fun PlanDetailScreen(id: String, social: SocialState, actions: SocialActions, device: Device, clock: Clock, onBack: () -> Unit, onChat: () -> Unit = {}, onPerson: (String) -> Unit = {}) {
    val insets = LocalInsets.current
    val site = LocalSite.current
    LaunchedEffect(id) { actions.openPlan(id) }
    val detail: PlanDetail? = social.openPlan?.takeIf { it.plan.id == id }
        ?: (social.myPlans + social.plans).firstOrNull { it.id == id }?.let { PlanDetail(it) }
    val myId = social.me?.userId
    var cancelling by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Pair<String, String>?>(null) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(top = insets.top)) {
            NavBar(onBack = onBack, backLabel = "Plans")
            if (detail == null) {
                // Still on its way, or it isn't there: cancelled, full of people you've blocked, or not for you.
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (social.busy) Spinner() else Empty("This plan isn't available", "It may have been cancelled or removed. There are more plans this week.") {
                        Button("See plans", style = ButtonStyle.Gray, onClick = onBack)
                    }
                }
                return@Column
            }
            val p = detail.plan
            val full = p.going >= p.capacity
            Page {
                Text(Hobbies[p.hobby]?.name ?: p.hobby, style = Ty.subhead, color = Palette.Label2, modifier = Modifier.padding(top = 8.dp))
                Text(p.title, style = Ty.title1, color = Palette.Label, modifier = Modifier.padding(top = 2.dp, bottom = 16.dp))
                Group {
                    if (p.audience == Audience.WOMEN) Cell(p.audience.label, subtitle = "Only women can see or join this plan")
                    Cell(planTime(p.startsAt))
                    Cell(p.area, subtitle = listOfNotNull(cityName(p.city), p.km?.takeIf { it > 1 }?.let { "$it km from you" }).joinToString(" · "))
                    val venue = p.venue
                    if (venue != null) {
                        Cell(venue, subtitle = "Only people going can see this", divider = false)
                    } else {
                        Cell("Venue shown when you join", titleColor = Palette.Label2, divider = false)
                    }
                }
                if (detail.blockedGoing && !p.checkInOpen) {
                    Gap(12.dp)
                    Text(
                        "Someone you blocked is going to this plan. You don't have to go: leaving costs you nothing.",
                        style = Ty.subhead,
                        color = Palette.Label,
                        modifier = Modifier.fillMaxWidth().clip(Shapes.Group).border(1.dp, Palette.Orange, Shapes.Group).padding(16.dp),
                    )
                }
                if (!p.cancelled && !p.checkInOpen) PlanActions(p, device)
                if (p.joined || p.isHost) {
                    Gap(12.dp)
                    Group { Cell("Group chat", subtitle = "Running late, which gate, who has a spare", chevron = true, divider = false, onClick = onChat) }
                }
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
                                leading = { Avatar(a.photo, a.name, 36.dp) },
                                divider = i < detail.attendees.lastIndex,
                                onClick = if (a.id == myId) null else ({ onPerson(a.id) }),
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
                    p.joined -> Button("Leave plan", Modifier.fillMaxWidth(), style = ButtonStyle.Destructive) { leaving = true }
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
                val late = runCatching { Instant.parse(p.startsAt).atZone(clock.zone).hour >= 20 }.getOrDefault(false)
                if (late && Worlds[p.city] != null && !p.cancelled && !p.checkInOpen) Footer("It's a late one. Look up the last train home before you go.")
                Footer("Meet in a public place and tell someone where you're going. If anything feels off, leave and report them.")
            }
        }
        // What it costs is said before it's done, at the same times the server counts it (Credit).
        val hours = detail?.plan?.startsAt?.let { at -> runCatching { Duration.between(Instant.ofEpochMilli(clock.nowMillis), Instant.parse(at)).toMinutes() / 60.0 }.getOrNull() } ?: 1e6
        val others = (detail?.plan?.going ?: 1) > 1
        Alert(
            leaving,
            "Leave this plan?",
            if (detail?.blockedGoing != true && hours <= Credit.LATE_LEAVE_HOURS) "It starts in under ${Credit.LATE_LEAVE_HOURS} hours. Leaving this late counts against you in Discover." else "Your place opens up for someone else.",
            "Leave",
            destructive = true,
            cancel = "Stay",
            onConfirm = { detail?.let { actions.leavePlan(it.plan.id) } },
            onDismiss = { leaving = false },
        )
        Alert(cancelling, "Cancel this plan?", "Everyone who joined will see it's cancelled." + if (others && hours <= Credit.LATE_CANCEL_HOURS) " It's less than a day away, so this counts against you in Discover." else "", "Cancel plan", destructive = true, cancel = "Keep", onConfirm = {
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
internal fun ActionTile(glyph: Glyph, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(Shapes.Group).background(groupFill).rim(Shapes.Group).pressable(haptic = true, onClick = onClick).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GlyphIcon(glyph, LocalLight.current, size = 20.dp)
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

/** Common starts, one tap each; the buttons beside the time reach the rest. */
private val StartTimes = listOf(
    LocalTime.of(7, 0), LocalTime.of(8, 30), LocalTime.of(10, 0), LocalTime.of(12, 0), LocalTime.of(16, 0),
    LocalTime.of(17, 30), LocalTime.of(18, 30), LocalTime.of(19, 30), LocalTime.of(20, 30),
)
private const val TIME_STEP = 15L
private val clockFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
private fun LocalTime.label() = format(clockFormat).lowercase()

/** "Saturday morning pottery": a title to start from, out of what's already been picked. */
fun suggestTitle(hobby: String, date: LocalDate, time: LocalTime): String {
    val part = when (time.hour) {
        in 0..11 -> "morning"
        in 12..16 -> "afternoon"
        else -> "evening"
    }
    return "${date.format(DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH))} $part ${hobbyName(hobby).lowercase()}"
}

/** Host a plan: hobby, title, when, where, how many. */
@Composable
fun HostPlanScreen(social: SocialState, actions: SocialActions, clock: Clock, onBack: () -> Unit, onPosted: (String) -> Unit, startHobby: String? = null, idea: Idea? = null, startArea: String? = null) {
    val insets = LocalInsets.current
    val myHobbies = social.me?.profile?.hobbies.orEmpty()
    // Saveable, so turning the phone or answering a call doesn't lose a half-written plan.
    val world = Worlds[social.me?.profile?.city]
    val ideaAt = remember(idea) { idea?.next(clock.dateTime) }
    var hobby by rememberSaveable { mutableStateOf(idea?.hobby ?: startHobby?.takeIf { Hobbies[it] != null } ?: myHobbies.firstOrNull() ?: Hobbies.all.first().id) }
    var showAll by rememberSaveable { mutableStateOf(false) }
    var title by rememberSaveable { mutableStateOf(idea?.title.orEmpty()) }
    var dayOffset by rememberSaveable { mutableIntStateOf(ideaAt?.let { ChronoUnit.DAYS.between(clock.date, it.toLocalDate()).toInt() } ?: 1) }
    var minutes by rememberSaveable { mutableIntStateOf(ideaAt?.let { it.hour * 60 + it.minute } ?: (18 * 60 + 30)) }
    val time = LocalTime.of(minutes / 60, minutes % 60)
    var place by rememberSaveable { mutableStateOf(idea?.area ?: startArea) }
    var area by rememberSaveable { mutableStateOf(place?.let { world?.area(it)?.name }.orEmpty()) }
    var venue by rememberSaveable { mutableStateOf(Worlds.spot(idea?.spot)?.name.orEmpty()) }
    var capacity by rememberSaveable { mutableIntStateOf(idea?.capacity ?: 6) }
    var note by rememberSaveable { mutableStateOf(idea?.note.orEmpty()) }
    var audience by rememberSaveable { mutableStateOf(Audience.EVERYONE) }
    val canHostWomenOnly = social.me?.profile?.gender == Gender.WOMAN
    var tried by rememberSaveable { mutableStateOf(false) }
    var submitted by rememberSaveable { mutableStateOf(false) }

    val date = clock.date.plusDays(dayOffset.toLong())
    val startsAt = date.atTime(time).atZone(clock.zone).toInstant()
    val now = Instant.ofEpochMilli(clock.nowMillis)
    val spark = social.sparks.firstOrNull { it.hobby == hobby && it.interested > 0 }
    val input = PlanInput(
        hobby, title.trim(), startsAt.toString(), area.trim(), venue.trim(), capacity, note.trim(),
        audience = if (canHostWomenOnly) audience else Audience.EVERYONE,
        place = place,
    )
    val problems = input.problems(now)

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
                val shown = if (showAll || myHobbies.isEmpty()) Hobbies.all.map { it.id } else (myHobbies + hobby).distinct()
                shown.forEach { id -> Chip(hobbyName(id), hobby == id) { hobby = id } }
                if (myHobbies.isNotEmpty()) Chip(if (showAll) "Fewer" else "More…", false) { showAll = !showAll }
            }
            if (spark != null) {
                val others = spark.interested - if (spark.mine) 1 else 0
                if (others > 0) Footer("$others ${if (others == 1) "person is" else "people are"} already in for ${hobbyName(hobby).lowercase()}. We'll tell them when you post.")
            }
            Header("Title")
            val suggestion = suggestTitle(hobby, date, time)
            Field(title, { title = it }, suggestion, maxLength = SocialLimits.PLAN_TITLE_MAX)
            if (title.isBlank()) {
                Gap(8.dp)
                Chip("Use “$suggestion”", selected = false) { title = suggestion.take(SocialLimits.PLAN_TITLE_MAX) }
            }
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
            // Times already gone today aren't offered.
            val times = StartTimes.filter { date.atTime(it).atZone(clock.zone).toInstant().isAfter(now) }
            if (times.isNotEmpty()) {
                ChipRow { times.forEach { t -> Chip(t.label(), time == t) { minutes = t.hour * 60 + t.minute } } }
                Gap(8.dp)
            }
            Group {
                Row(Modifier.padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val gone = !startsAt.isAfter(now)
                    Text(if (gone) "${time.label()} has passed" else "${when (dayOffset) { 0 -> "Today"; 1 -> "Tomorrow"; else -> date.format(DateTimeFormatter.ofPattern("EEEE d MMM", Locale.ENGLISH)) }}, ${time.label()}", style = Ty.body, color = if (gone) Palette.Red else Palette.Label, modifier = Modifier.weight(1f))
                    val day = 24 * 60
                    Stepper(minutes, 0, day - TIME_STEP.toInt(), TIME_STEP.toInt(), "time") { minutes = it.coerceIn(0, day - TIME_STEP.toInt()) }
                }
            }
            world?.warning(hobby, date)?.let {
                Gap(10.dp)
                Text(it, style = Ty.subhead, color = Palette.Label, modifier = Modifier.fillMaxWidth().clip(Shapes.Group).border(1.dp, Palette.Orange, Shapes.Group).padding(16.dp))
            }
            Header("Where")
            AreaField(world, place, area, social.me?.input?.haunts.orEmpty(), "Area, like ${if (world?.city == "mumbai") "Dadar or Bandra" else if (world != null) "Saket or CP" else "Baner or Indiranagar"}") { p, t -> place = p; area = t }
            Gap(8.dp)
            Field(venue, { venue = it }, "Venue: which one, and where to stand", maxLength = SocialLimits.PLAN_PLACE_MAX)
            val spots = place?.let { world?.spotsIn(it) }.orEmpty().filter { it.name != venue }
            if (spots.isNotEmpty() && venue.isBlank()) {
                Gap(8.dp)
                ChipFlow { spots.forEach { s -> Chip(s.name, selected = false) { venue = s.name } } }
            }
            Footer("Everyone in your city sees the area. Only people who join see the venue.")
            Header("Size")
            Group {
                Row(Modifier.padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("$capacity people, including you", style = Ty.body, color = Palette.Label, modifier = Modifier.weight(1f))
                    Stepper(capacity, SocialLimits.PLAN_CAPACITY_MIN, SocialLimits.PLAN_CAPACITY_MAX, 1, "size") { capacity = it }
                }
            }
            if (canHostWomenOnly) {
                Header("Who can join")
                Segmented(Audience.forPlans, audience, { it.label }) { audience = it }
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

/** Minus and plus in one capsule. [what] names it to a screen reader. */
@Composable
fun Stepper(value: Int, min: Int, max: Int, step: Int, what: String, onChange: (Int) -> Unit) {
    @Composable
    fun Half(sign: String, label: String, on: Boolean, to: Int) = Text(
        sign,
        style = Ty.title3,
        color = if (on) Palette.Label else Palette.Label3,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics { contentDescription = label }.tap(enabled = on, role = Role.Button) { onChange(to) }.width(56.dp).padding(vertical = 12.dp),
    )
    Row(Modifier.clip(Shapes.Thumb).background(Palette.Surface2), verticalAlignment = Alignment.CenterVertically) {
        Half("−", if (what == "time") "Earlier" else "Fewer", value - step >= min, value - step)
        Box(Modifier.width(0.5.dp).height(20.dp).background(Palette.Separator))
        Half("+", if (what == "time") "Later" else "More", value + step <= max, value + step)
    }
}
