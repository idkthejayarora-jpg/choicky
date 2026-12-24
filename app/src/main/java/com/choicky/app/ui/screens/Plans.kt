package com.choicky.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.choicky.app.net.SocialActions
import com.choicky.app.net.SocialState
import com.choicky.app.ui.CalendarEvent
import com.choicky.app.ui.Device
import com.choicky.app.ui.components.Alert
import com.choicky.app.ui.components.Avatar
import com.choicky.app.ui.components.BarButton
import com.choicky.app.ui.components.BottomAction
import com.choicky.app.ui.components.Button
import com.choicky.app.ui.components.ButtonStyle
import com.choicky.app.ui.components.Cell
import com.choicky.app.ui.components.Check
import com.choicky.app.ui.components.Chip
import com.choicky.app.ui.components.ChipFlow
import com.choicky.app.ui.components.CountCell
import com.choicky.app.ui.components.DayStrip
import com.choicky.app.ui.components.Divider
import com.choicky.app.ui.components.Emphasized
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
import com.choicky.app.ui.components.Note
import com.choicky.app.ui.components.Page
import com.choicky.app.ui.components.Pick
import com.choicky.app.ui.components.RoundButton
import com.choicky.app.ui.components.Spinner
import com.choicky.app.ui.components.TextTabs
import com.choicky.app.ui.components.TimeDial
import com.choicky.app.ui.components.clockLabel
import com.choicky.app.ui.components.glint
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
 * Plans in your city: yours, the ones picked for you, then everything else by date. With little
 * on, there's something to put on. This is where someone new lands.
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
    val all = social.planFilter == null
    val mine = remember(social.myPlans) { social.myPlans.sortedBy { it.startsAt } }
    val open = remember(social.plans, mine) { mine.map { it.id }.toSet().let { ids -> social.plans.filter { it.id !in ids }.sortedBy { it.startsAt } } }
    val picks = if (all) open.filter { it.pick } else emptyList()
    val rest = if (picks.isEmpty()) open else open.filterNot { it.pick }
    val sparks = if (all) social.sparks else emptyList()
    val haunts = social.me?.input?.haunts.orEmpty()
    val ideas = remember(world, clock.date, social.me?.profile?.hobbies, haunts) { world?.ideasFor(clock.date, social.me?.profile?.hobbies.orEmpty(), haunts).orEmpty().take(3) }
    val quiet = open.size < PlanPicks.MIN_OPEN

    fun LazyListScope.ideas() {
        if (!all || world == null || ideas.isEmpty()) return
        item(key = "ideas") {
            Column(Modifier.animateItem().padding(horizontal = 16.dp)) {
                Header("Nobody's hosting these yet")
                IdeaList(ideas, world, clock, onIdea)
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        LargeTitle("Plans") {
            RoundButton(Glyph.Plus, background = Color.Transparent, tint = Palette.Accent, iconSize = 24.dp, description = "Host a plan") { onHost(null) }
        }
        LazyColumn(Modifier.widthIn(max = 640.dp).fillMaxWidth().align(Alignment.CenterHorizontally)) {
            if (world != null) item(key = "city") { Box(Modifier.padding(horizontal = 16.dp)) { CityCard(world, social, onAtlas) } }
            item(key = "kinds") { TextTabs(listOf<Stat?>(null) + Stat.entries, social.planFilter, { it?.label ?: "All" }, Modifier.padding(top = 6.dp)) { actions.refreshPlans(it) } }
            if (!social.plansLoaded) {
                item(key = "wait") { Box(Modifier.fillMaxWidth().padding(vertical = 72.dp), contentAlignment = Alignment.Center) { Spinner() } }
                return@LazyColumn
            }
            planRows("yours", mine, if (open.isEmpty()) null else "Yours", onOpen)
            planRows("picked", picks, "For you", onOpen, below = mine.isNotEmpty())
            if (quiet) ideas()
            planRows("rest", rest, if (mine.isEmpty() && picks.isEmpty()) null else "More in $city", onOpen)
            if (open.isEmpty() && sparks.isEmpty() && (ideas.isEmpty() || !all)) item(key = "none") {
                Empty(if (all) "Nothing on yet" else "No ${social.planFilter?.label?.lowercase()} plans yet", "Host one. Two people is enough, and only those who join see where to meet.") {
                    Button("Host a plan", style = ButtonStyle.Gray) { onHost(null) }
                }
            }
            if (sparks.isNotEmpty()) item(key = "sparks") {
                Column(Modifier.animateItem().padding(horizontal = 16.dp)) {
                    Header("Could happen")
                    SparkList(sparks, onSet = actions::setSpark, onHost = { onHost(it) })
                    Footer("Three makes a group. People see how many are in, not who.")
                }
            }
            if (!quiet) ideas()
            item(key = "end") { Footer("Going to plans you join puts you higher in Discover. Not turning up does the opposite.", Modifier.animateItem().padding(horizontal = 16.dp, vertical = 20.dp)) }
        }
    }
}

@Composable
private fun PlanRow(p: PlanSummary, onClick: () -> Unit) {
    val (dow, day) = planDay(p.startsAt)
    Row(Modifier.fillMaxWidth().tap(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(42.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(dow, style = Ty.caption, color = Palette.Label2)
            Text(day, style = Ty.title2, color = Palette.Label)
        }
        HGap(14.dp)
        Column(Modifier.weight(1f)) {
            Text(p.title, style = Ty.headline, color = if (p.cancelled) Palette.Label3 else Palette.Label, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                "${clockTime(p.startsAt)} · ${p.area}${p.km?.takeIf { it > 1 }?.let { ", $it km" }.orEmpty()}",
                style = Ty.subhead, color = Palette.Label2, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val status = when {
                p.cancelled -> "Cancelled"
                p.checkInOpen -> "Say who came"
                p.isHost -> "You're hosting"
                p.joined -> "You're going"
                else -> p.why
            }
            val said = listOfNotNull(p.audience.label.takeIf { p.audience == Audience.WOMEN }, status).joinToString(" · ")
            if (said.isNotEmpty()) Text(said, style = Ty.subhead, color = if (p.cancelled) Palette.Red else Palette.Accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        HGap(12.dp)
        Text(if (p.going >= p.capacity) "Full" else "${p.going}/${p.capacity}", style = Ty.subhead, color = Palette.Label3)
    }
}

/** One plan. The venue and guest list appear once you've joined; the host can cancel or remove someone. */
@Composable
fun PlanDetailScreen(id: String, social: SocialState, actions: SocialActions, device: Device, clock: Clock, onBack: () -> Unit, onChat: () -> Unit = {}, onPerson: (String) -> Unit = {}) {
    val insets = LocalInsets.current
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
                    if (social.busy) Spinner() else Empty("This plan isn't available", "It was cancelled or removed.") {
                        Button("See plans", style = ButtonStyle.Gray, onClick = onBack)
                    }
                }
                return@Column
            }
            val p = detail.plan
            Page(Modifier.weight(1f)) {
                Gap(4.dp)
                Text(p.title, style = Ty.title1, color = Palette.Label, modifier = Modifier.semantics { heading() })
                Gap(6.dp)
                Text("${hobbyName(p.hobby)}, hosted by ${if (p.isHost) "you" else p.host.name}", style = Ty.callout, color = Palette.Label2)
                if (p.note.isNotBlank()) {
                    Gap(14.dp)
                    Text(p.note, style = Ty.body, color = Palette.Label)
                }
                Gap(20.dp)
                val upcoming = !p.cancelled && !p.checkInOpen
                Group(Modifier.animateContentSize(tween(260, easing = Emphasized))) {
                    if (p.audience == Audience.WOMEN) Cell(p.audience.label, subtitle = "Only women can see or join this plan")
                    Cell(planTime(p.startsAt))
                    val venue = p.venue
                    val inside = p.joined || p.isHost
                    Cell(venue ?: p.area, Modifier.glint(venue != null), subtitle = if (venue != null) "${p.area} · only people going see the venue" else listOfNotNull(p.km?.takeIf { it > 1 }?.let { "$it km from you" }, "You see the venue when you join").joinToString(" · "), divider = venue != null && upcoming || inside)
                    if (upcoming) PlanActions(p, device)
                    if (inside) Cell("Group chat", chevron = true, divider = false, onClick = onChat)
                }
                if (detail.blockedGoing && upcoming) {
                    Gap(16.dp)
                    Note("Someone you blocked is going to this plan. You don't have to go: leaving costs you nothing.")
                }
                Header("${p.going} of ${p.capacity} going")
                if (detail.attendees.isNotEmpty()) {
                    Group(Modifier.animateContentSize(tween(260, easing = Emphasized))) {
                        detail.attendees.forEachIndexed { i, a ->
                            val isHost = a.id == p.host.id
                            Cell(
                                a.name + if (a.id == myId) " (you)" else "",
                                value = if (isHost) "Host" else null,
                                leading = { Avatar(a.photo, a.name, 36.dp) },
                                divider = i < detail.attendees.lastIndex,
                                onClick = if (a.id == myId) null else ({ onPerson(a.id) }),
                            ) {
                                if (!isHost && p.isHost && upcoming) BarButton("Remove", color = Palette.Red) { removing = p.id to a.id }
                            }
                        }
                    }
                } else Footer(if (p.joined) "Just you so far." else "Join to see who's going.", Modifier.padding(top = 0.dp))
                if (p.checkInOpen && myId != null) WhoCame(detail, myId, busy = social.busy) { actions.markAttendance(p.id, it) }
                // A link anyone can open: the plan's public side, and a way into Choicky to join it.
                val site = LocalSite.current
                if (p.audience == Audience.EVERYONE && upcoming && site.isNotEmpty()) {
                    Gap(16.dp)
                    Button("Share plan", Modifier.fillMaxWidth(), style = ButtonStyle.Gray) {
                        device.share("${p.title}, ${planTime(p.startsAt)} in ${p.area}. Want to come? $site/p/${p.id}")
                    }
                }
                if (upcoming && (p.isHost || p.joined)) {
                    Gap(10.dp)
                    Button(if (p.isHost) "Cancel plan" else "Leave plan", Modifier.fillMaxWidth(), style = ButtonStyle.Destructive) { if (p.isHost) cancelling = true else leaving = true }
                }
                val late = runCatching { Instant.parse(p.startsAt).atZone(clock.zone).hour >= 20 }.getOrDefault(false)
                if (late && Worlds[p.city] != null && upcoming) Footer("It's a late one. Look up the last train home before you go.")
                if (p.cancelled) Footer("The host cancelled this plan.") else Footer("Tell someone where you're going. If anything feels off, leave and report them.")
            }
            if (!p.cancelled && !p.checkInOpen && !p.isHost && !p.joined) BottomAction {
                if (p.going >= p.capacity) Button("Plan is full", Modifier.fillMaxWidth(), enabled = false) {}
                else Button("Join", Modifier.fillMaxWidth(), loading = social.busy) { actions.joinPlan(p.id) }
            }
            Gap(insets.bottom)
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
    ActionCell(Glyph.Location, "Directions") { device.openMaps(place) }
    ActionCell(Glyph.Calendar, "Add to calendar") {
        val notes = listOfNotNull(p.note.takeIf { it.isNotBlank() }, "Hosted by ${p.host.name}, on Choicky.").joinToString("\n\n")
        device.addToCalendar(CalendarEvent(p.title, start, start + 2 * 60 * 60 * 1000L, place, notes))
    }
    ActionCell(Glyph.Send, "Tell a friend where you'll be") {
        device.share("I'm going to ${p.title}, ${planTime(p.startsAt)}, at $place, with a group from Choicky hosted by ${p.host.name}.")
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

private const val TIME_STEP = 15

/** "Saturday morning pottery": what a plan is called until you call it something. */
fun suggestTitle(hobby: String, date: LocalDate, time: LocalTime): String {
    val part = when (time.hour) {
        in 0..11 -> "morning"
        in 12..16 -> "afternoon"
        else -> "evening"
    }
    return "${date.format(DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH))} $part ${hobbyName(hobby).lowercase()}"
}

/** Host a plan: what, when, where, how many. */
@Composable
fun HostPlanScreen(social: SocialState, actions: SocialActions, clock: Clock, onBack: () -> Unit, onPosted: (String) -> Unit, startHobby: String? = null, idea: Idea? = null, startArea: String? = null) {
    val insets = LocalInsets.current
    val myHobbies = social.me?.profile?.hobbies.orEmpty()
    // Saveable, so turning the phone or answering a call doesn't lose a half-written plan.
    val world = Worlds[social.me?.profile?.city]
    val ideaAt = remember(idea) { idea?.next(clock.dateTime) }
    var hobby by rememberSaveable { mutableStateOf(idea?.hobby ?: startHobby?.takeIf { Hobbies[it] != null } ?: myHobbies.firstOrNull() ?: Hobbies.all.first().id) }
    var title by rememberSaveable { mutableStateOf(idea?.title.orEmpty()) }
    var dayOffset by rememberSaveable { mutableIntStateOf(ideaAt?.let { ChronoUnit.DAYS.between(clock.date, it.toLocalDate()).toInt() } ?: 1) }
    var minutes by rememberSaveable { mutableIntStateOf(ideaAt?.let { it.hour * 60 + it.minute } ?: (18 * 60 + 30)) }
    var place by rememberSaveable { mutableStateOf(idea?.area ?: startArea) }
    var area by rememberSaveable { mutableStateOf(place?.let { world?.area(it)?.name }.orEmpty()) }
    var venue by rememberSaveable { mutableStateOf(Worlds.spot(idea?.spot)?.name.orEmpty()) }
    var capacity by rememberSaveable { mutableIntStateOf(idea?.capacity ?: 6) }
    var note by rememberSaveable { mutableStateOf(idea?.note.orEmpty()) }
    var audience by rememberSaveable { mutableStateOf(Audience.EVERYONE) }
    val canHostWomenOnly = social.me?.profile?.gender == Gender.WOMAN
    var tried by rememberSaveable { mutableStateOf(false) }
    var submitted by rememberSaveable { mutableStateOf(false) }

    // Today, the clock starts at the next quarter of an hour.
    val next = clock.dateTime.let { it.hour * 60 + it.minute } / TIME_STEP * TIME_STEP + TIME_STEP
    val earliest = if (dayOffset == 0) next.coerceAtMost(DAY - TIME_STEP) else 0
    val at = minutes.coerceAtLeast(earliest)
    val time = LocalTime.of(at / 60, at % 60)
    val date = clock.date.plusDays(dayOffset.toLong())
    val startsAt = date.atTime(time).atZone(clock.zone).toInstant()
    val spark = social.sparks.firstOrNull { it.hobby == hobby && it.interested > 0 }
    val suggestion = suggestTitle(hobby, date, time).take(SocialLimits.PLAN_TITLE_MAX)
    val input = PlanInput(
        hobby, title.trim().ifEmpty { suggestion }, startsAt.toString(), area.trim(), venue.trim(), capacity, note.trim(),
        audience = if (canHostWomenOnly) audience else Audience.EVERYONE,
        place = place,
    )
    val problems = input.problems(Instant.ofEpochMilli(clock.nowMillis))

    LaunchedEffect(social.openPlan) {
        val p = social.openPlan?.plan
        if (submitted && p != null && p.isHost && p.title == input.title) onPosted(p.id)
    }

    Column(Modifier.fillMaxSize().padding(top = insets.top, bottom = insets.ime)) {
        NavBar("Host a plan", onBack = onBack)
        Page(Modifier.weight(1f)) {
            Gap(8.dp)
            Field(title, { title = it }, suggestion, maxLength = SocialLimits.PLAN_TITLE_MAX, style = Ty.title3)
            Gap(10.dp)
            Group {
                val options = remember(myHobbies) { (listOf(hobby) + myHobbies + Hobbies.all.map { it.id }).distinct() }
                Pick("Hobby", hobbyName(hobby), options, { it == hobby }, ::hobbyName, divider = false) { hobby = it }
            }
            val others = (spark?.interested ?: 0) - if (spark?.mine == true) 1 else 0
            if (others > 0) Footer("$others ${if (others == 1) "person is" else "people are"} already in for ${hobbyName(hobby).lowercase()}. We'll tell them when you post.")
            Gap(18.dp)
            DayStrip(clock.date, 14, date) { dayOffset = ChronoUnit.DAYS.between(clock.date, it).toInt() }
            Gap(12.dp)
            TimeDial(at, step = TIME_STEP, from = earliest) { minutes = it }
            world?.warning(hobby, date)?.let {
                Gap(16.dp)
                Note(it)
            }
            Gap(20.dp)
            AreaField(world, place, area, social.me?.input?.haunts.orEmpty(), "Area, like ${if (world?.city == "mumbai") "Dadar or Bandra" else if (world != null) "Saket or CP" else "Baner or Indiranagar"}") { p, t -> place = p; area = t }
            Gap(10.dp)
            Field(venue, { venue = it }, "Venue, and where to stand", maxLength = SocialLimits.PLAN_PLACE_MAX)
            val spots = place?.let { world?.spotsIn(it) }.orEmpty().filter { it.name != venue }
            if (spots.isNotEmpty() && venue.isBlank()) {
                Gap(10.dp)
                ChipFlow { spots.forEach { s -> Chip(s.name, selected = false) { venue = s.name } } }
            }
            Footer("Only people who join see the venue.")
            Gap(20.dp)
            Group {
                CountCell("$capacity people, with you", capacity, SocialLimits.PLAN_CAPACITY_MIN, SocialLimits.PLAN_CAPACITY_MAX, 1, "size", divider = canHostWomenOnly) { capacity = it }
                if (canHostWomenOnly) Pick("Who can join", audience.label, Audience.forPlans, { it == audience }, { it.label }, divider = false) { audience = it }
            }
            Gap(10.dp)
            Field(note, { note = it }, "Anything to bring or know?", maxLength = SocialLimits.PLAN_NOTE_MAX, lines = 3)
        }
        BottomAction {
            if (tried) Problems(problems)
            val day = when (dayOffset) { 0 -> "today"; 1 -> "tomorrow"; else -> date.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)) }
            Button("Post for $day, ${clockLabel(at)}", Modifier.fillMaxWidth(), loading = social.busy) {
                tried = true
                if (problems.isEmpty()) {
                    submitted = true
                    actions.hostPlan(input)
                }
            }
        }
    }
}

/**
 * Plans one under the other, on the page itself, under a [name] if they need one. What comes or
 * goes (another kind picked, a plan just put up) does it where it is, and the rest makes room.
 * The name fades over when it ends up [below] others: sliding there would take it through a row.
 */
private fun LazyListScope.planRows(key: String, plans: List<PlanSummary>, name: String?, onOpen: (String) -> Unit, below: Boolean = false) {
    if (plans.isEmpty()) return
    if (name != null) item(key = if (below) "$key below" else key) { Header(name, Modifier.animateItem(fadeInSpec = tween(180, delayMillis = 120)).padding(horizontal = 16.dp)) }
    itemsIndexed(plans, key = { _, p -> "$key ${p.id}" }) { i, p ->
        Column(Modifier.animateItem()) {
            PlanRow(p) { onOpen(p.id) }
            if (i < plans.lastIndex) Divider(inset = 76.dp)
        }
    }
}

/** Something to do about what's above it in the same group. */
@Composable
internal fun ActionCell(glyph: Glyph, label: String, divider: Boolean = true, onClick: () -> Unit) {
    Cell(label, titleColor = LocalLight.current, leading = { GlyphIcon(glyph, LocalLight.current, size = 20.dp, modifier = Modifier.padding(horizontal = 6.dp)) }, divider = divider, onClick = onClick)
}

private const val DAY = 24 * 60

/** What still has to be put right before this can be sent. */
@Composable
internal fun Problems(problems: List<String>) {
    if (problems.isEmpty()) return
    Column(Modifier.padding(bottom = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
        problems.forEach { Text(it, style = Ty.footnote, color = Palette.Red) }
    }
}
