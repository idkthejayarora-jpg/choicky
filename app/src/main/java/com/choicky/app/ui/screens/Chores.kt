package com.choicky.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.choicky.app.net.SocialActions
import com.choicky.app.net.SocialState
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
import com.choicky.app.ui.components.CountCell
import com.choicky.app.ui.components.Daylit
import com.choicky.app.ui.components.Dial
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
import com.choicky.app.ui.components.NavBar
import com.choicky.app.ui.components.Note
import com.choicky.app.ui.components.Page
import com.choicky.app.ui.components.Pick
import com.choicky.app.ui.components.RoundButton
import com.choicky.app.ui.components.Segmented
import com.choicky.app.ui.components.Shapes
import com.choicky.app.ui.components.Slip
import com.choicky.app.ui.components.Spinner
import com.choicky.app.ui.components.Stamped
import com.choicky.app.ui.components.Switch
import com.choicky.app.ui.components.Tally
import com.choicky.app.ui.components.TimeDial
import com.choicky.app.ui.components.chosen
import com.choicky.app.ui.components.clockLabel
import com.choicky.app.ui.components.controlFill
import com.choicky.app.ui.components.daylight
import com.choicky.app.ui.components.feed
import com.choicky.app.ui.components.glint
import com.choicky.app.ui.components.groupFill
import com.choicky.app.ui.components.pressable
import com.choicky.app.ui.components.tap
import com.choicky.app.ui.theme.Day
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import com.choicky.core.Clock
import com.choicky.core.social.Audience
import com.choicky.core.social.Chore
import com.choicky.core.social.ChoreDetail
import com.choicky.core.social.ChoreInput
import com.choicky.core.social.ChoreKind
import com.choicky.core.social.ChoreRequest
import com.choicky.core.social.ChoreStatus
import com.choicky.core.social.Chores
import com.choicky.core.social.Commute
import com.choicky.core.social.Gender
import com.choicky.core.social.LocationInput
import com.choicky.core.social.PersonRef
import com.choicky.core.social.SocialLimits
import com.choicky.core.social.World
import com.choicky.core.social.Worlds
import com.choicky.core.social.problems
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map

/*
 * Chores: company for the small gaps in a day. Its own section, in its own light: what's up now
 * as paper slips, posting one, and one slip up close, from asking to how it went.
 */

/** Something in Chores to open from outside it: one chore, or its chat, or (no [id]) the board, or your [trains]. */
data class ChoreLink(val id: String?, val chat: Boolean = false, val trains: Boolean = false)

val ChoreKind.glyph: Glyph
    get() = when (this) {
        ChoreKind.CAFE -> Glyph.Cup
        ChoreKind.MARKET -> Glyph.Basket
        ChoreKind.REPAIR -> Glyph.Wrench
        ChoreKind.QUEUE -> Glyph.Queue
        ChoreKind.LAUNDRY -> Glyph.Washer
        ChoreKind.WALK -> Glyph.Paw
        ChoreKind.RIDE -> Glyph.Train
        ChoreKind.OTHER -> Glyph.More
    }

/** "Today, 5:30 to 6:00 pm". */
fun choreTime(startsAt: String, minutes: Int, clock: Clock): String {
    val start = runCatching { Instant.parse(startsAt).atZone(clock.zone) }.getOrNull() ?: return ""
    val end = start.plusMinutes(minutes.toLong())
    val day = when (ChronoUnit.DAYS.between(clock.date, start.toLocalDate())) {
        0L -> "Today"
        1L -> "Tomorrow"
        -1L -> "Yesterday"
        else -> start.format(DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH))
    }
    val from = clockLabel(start.hour * 60 + start.minute)
    val to = clockLabel(end.hour * 60 + end.minute)
    // "5:30 to 6:00 pm": the half of the day is said once when it's the same one.
    return "$day, ${if (from.takeLast(2) == to.takeLast(2)) from.dropLast(3) else from} to $to"
}

/** What someone could be doing here. The same train needs a city whose trains we know. */
private fun kindsIn(world: World?): List<ChoreKind> = ChoreKind.entries.filter { it != ChoreKind.RIDE || world != null }

private fun Chore.start(): Instant? = runCatching { Instant.parse(startsAt) }.getOrNull()

/** "In 40 min", "In 3 hours", "Tomorrow". */
private fun untilStart(c: Chore, clock: Clock): String {
    val start = c.start() ?: return ""
    val min = Duration.between(Instant.ofEpochMilli(clock.nowMillis), start).toMinutes()
    return when {
        min < 1 -> "Now"
        min < 60 -> "In $min min"
        start.atZone(clock.zone).toLocalDate() != clock.date -> "Tomorrow"
        min < 120 -> "In an hour"
        else -> "In ${min / 60} hours"
    }
}

/** "pottery", "pottery and chess", "pottery, chess and books". */
internal fun hobbyList(ids: List<String>): String {
    val names = ids.map { hobbyName(it).lowercase() }
    return if (names.size < 2) names.firstOrNull().orEmpty() else names.dropLast(1).joinToString(", ") + " and " + names.last()
}

/** How much of it has passed, 0 to 1. */
private fun Chore.gone(clock: Clock): Float {
    val s = start()?.toEpochMilli() ?: return 0f
    return ((clock.nowMillis - s) / (minutes * 60_000f)).coerceIn(0f, 1f)
}

/** The board: what you could be doing, then the slips, yours first. */
@Composable
fun ChoresScreen(social: SocialState, actions: SocialActions, clock: Clock, onOpen: (String) -> Unit, onPost: (ChoreKind?) -> Unit, onHow: () -> Unit, onTrains: () -> Unit = {}) {
    // It's about the next few hours, so it keeps itself current while it's on screen.
    val world = Worlds[social.me?.profile?.city]
    LaunchedEffect(Unit) {
        if (world != null) actions.refreshCommutes()
        while (true) {
            actions.refreshChores()
            delay(20_000)
        }
    }
    val (open, mine) = social.chores
    // The slips come out of the machine the first time you look, and are simply there after that.
    var fed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(social.choresLoaded) {
        if (!social.choresLoaded) return@LaunchedEffect
        delay(900)
        fed = true
    }
    Daylit {
        Column(Modifier.fillMaxSize()) {
            LargeTitle("Chores") {
                RoundButton(Glyph.Info, background = Color.Transparent, tint = Palette.Label2, iconSize = 21.dp, description = "How Chores works", onClick = onHow)
                RoundButton(Glyph.Plus, background = Color.Transparent, tint = Day.Sky, iconSize = 24.dp, description = "Post a chore") { onPost(null) }
            }
            LazyColumn(Modifier.widthIn(max = 640.dp).fillMaxWidth().align(Alignment.CenterHorizontally)) {
                item(key = "kinds") {
                    Text("What are you doing anyway?", style = Ty.callout, color = Palette.Label2, modifier = Modifier.padding(horizontal = 20.dp))
                    KindRow(kindsIn(world), null, Modifier.padding(top = 6.dp, bottom = 14.dp)) { onPost(it) }
                }
                if (!social.choresLoaded) {
                    item(key = "wait") { Box(Modifier.fillMaxWidth().padding(vertical = 72.dp), contentAlignment = Alignment.Center) { Spinner(color = Day.Sky) } }
                    return@LazyColumn
                }
                slips("mine", mine, clock, !fed, 0, onOpen)
                if (open.isNotEmpty() && mine.isNotEmpty()) item(key = "up") { Header("More near you", Modifier.animateItem().padding(horizontal = 16.dp)) }
                slips("open", open, clock, !fed, mine.size, onOpen)
                if (open.isEmpty()) item(key = "none") {
                    Empty(if (mine.isEmpty()) "Nothing up right now" else "Nothing else up right now", "Got fifteen minutes to kill today or tomorrow? Put it up.") {
                        Button("Post one", style = ButtonStyle.Daylight) { onPost(null) }
                    }
                }
                item(key = "end") {
                    Column(Modifier.animateItem().padding(horizontal = 16.dp)) {
                        if (world != null) {
                            Gap(8.dp)
                            TrainCell(social.commutes, onTrains)
                        }
                        Footer("Always somewhere public. If anyone asks for money, say no and report them.")
                        Gap(20.dp)
                    }
                }
            }
        }
    }
}

/** One chore as its token: the dial, what and when, and on the stub who, and why them or where it stands. */
@Composable
fun ChoreSlip(c: Chore, clock: Clock, modifier: Modifier = Modifier, slam: Boolean = false, onClick: (() -> Unit)? = null) {
    val zoned = c.start()?.atZone(clock.zone)
    val gone = c.gone(clock)
    Box(modifier.then(if (onClick != null) Modifier.pressable(haptic = true, onClick = onClick) else Modifier)) {
        // The yes, coming down on the paper.
        val stamped = c.status == ChoreStatus.IN && !c.cancelled
        // With big text there's no empty corner to stamp, so it gets a line of its own.
        val corner = LocalDensity.current.fontScale <= 1.15f
        Slip(stub = { Stub(c, gone > 0f && gone < 1f, gone >= 1f, clock) }) {
            if (stamped && !corner) {
                Stamped("You're in", Modifier.align(Alignment.End), slam = slam)
                Gap(8.dp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dial(zoned?.minute ?: 0, c.minutes, gone = gone)
                HGap(14.dp)
                Column(Modifier.weight(1f)) {
                    Text(c.kind.label, style = Ty.title3, color = Day.Ink)
                    Text(choreTime(c.startsAt, c.minutes, clock), style = Ty.subhead.copy(fontWeight = FontWeight.Medium), color = Day.Ink)
                    Text(
                        listOfNotNull(c.area, c.km?.takeIf { c.status == ChoreStatus.OPEN }?.let { if (it <= 1) "about 1 km" else "$it km" }, c.audience.label.takeIf { c.audience != Audience.EVERYONE }).joinToString(" · "),
                        style = Ty.subhead, color = Day.Ink2, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (c.note.isNotBlank()) {
                Gap(12.dp)
                Text(c.note, style = Ty.body, color = Day.Ink)
            }
        }
        if (stamped && corner) Stamped("You're in", Modifier.align(Alignment.TopEnd).padding(top = 16.dp, end = 14.dp), slam = slam)
    }
}

@Composable
private fun Stub(c: Chore, live: Boolean, done: Boolean, clock: Clock) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Avatar(c.host.photo, c.host.name, 30.dp)
        HGap(10.dp)
        Text(
            if (c.status == ChoreStatus.HOSTING) "Yours" else c.host.name,
            style = Ty.subhead.copy(fontWeight = FontWeight.SemiBold), color = Day.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 150.dp),
        )
        HGap(10.dp)
        // Who it is always fits; with big text it's the reason that gives way.
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { StubNote(c, live, done, clock) }
    }
}

/** Where it stands, or why it might suit you. */
@Composable
private fun StubNote(c: Chore, live: Boolean, done: Boolean, clock: Clock) {
    val left = c.start()?.let { Duration.between(Instant.ofEpochMilli(clock.nowMillis), it.plusSeconds(c.minutes * 60L)).toMinutes() + 1 }
    val coming = c.going - 1
    when {
        c.cancelled -> Text("Taken down", style = Ty.subhead.copy(fontWeight = FontWeight.SemiBold), color = Day.Ink2)
        done && c.afterOpen -> Tally("How was it?")
        live && (c.status == ChoreStatus.IN || (c.status == ChoreStatus.HOSTING && coming > 0)) -> Tally("$left min left")
        c.asking > 0 -> Tally(if (c.asking == 1) "1 asking" else "${c.asking} asking")
        else -> Text(
            when (c.status) {
                ChoreStatus.HOSTING -> if (c.id.isEmpty()) "Not up yet" else if (coming > 0) "$coming coming" else "Nobody yet"
                ChoreStatus.IN -> untilStart(c, clock)
                ChoreStatus.ASKED -> "Waiting on ${c.host.name}"
                ChoreStatus.SORTED -> "They're sorted"
                ChoreStatus.OPEN -> c.why.orEmpty()
            },
            style = Ty.subhead.copy(fontWeight = FontWeight.SemiBold), color = if (c.status == ChoreStatus.SORTED || (c.status == ChoreStatus.HOSTING && coming == 0)) Day.Ink2 else Day.Stamp,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

// ------------------------------------------------------------------ posting

/** Puts a chore up: what, when and for how long on the clock, and where. */
@Composable
fun PostChoreScreen(social: SocialState, actions: SocialActions, device: Device, clock: Clock, onBack: () -> Unit, onPosted: (String) -> Unit, startKind: ChoreKind? = null, startArea: String? = null, train: Commute? = null) {
    val insets = LocalInsets.current
    val world = Worlds[social.me?.profile?.city]
    val first = rememberSaveable { Chores.firstStart(clock.dateTime.toLocalTime()) }
    var kind by rememberSaveable { mutableStateOf(startKind ?: ChoreKind.CAFE) }
    // A train of yours leaves when it leaves: today if there's still time, else tomorrow.
    var at by rememberSaveable { mutableIntStateOf(train?.let { t -> (t.slot * 30).let { if (it >= first) it else it + 24 * 60 } } ?: first) }
    var minutes by rememberSaveable { mutableIntStateOf(if (kind == ChoreKind.CAFE) 15 else 30) }
    var line by rememberSaveable { mutableStateOf(train?.line) }
    var towards by rememberSaveable { mutableIntStateOf(train?.towards ?: 0) }
    var place by rememberSaveable { mutableStateOf(startArea) }
    var area by rememberSaveable { mutableStateOf(place?.let { world?.area(it)?.name }.orEmpty()) }
    var venue by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var capacity by rememberSaveable { mutableIntStateOf(2) }
    var audience by rememberSaveable { mutableStateOf(Audience.EVERYONE) }
    // Only as long as the screen: where someone is isn't kept to be put back.
    var here by remember { mutableStateOf<LocationInput?>(null) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val day = 24 * 60
    val tomorrow = at >= day
    val startsAt = clock.date.plusDays((at / day).toLong()).atTime(at % day / 60, at % 60).atZone(clock.zone).toInstant()
    val riding = kind == ChoreKind.RIDE
    val where = if (riding) line?.let { trainName(it, towards) }.orEmpty() else area.trim()
    val input = ChoreInput(
        kind, startsAt.toString(), minutes, where, venue.trim(), note.trim(), capacity, audience, here,
        place = place.takeIf { !riding }, line = line.takeIf { riding }, towards = if (riding) towards else 0,
    )
    val problems = input.problems(Instant.ofEpochMilli(clock.nowMillis), clock.zone)
    val woman = social.me?.profile?.gender == Gender.WOMAN
    val faceless = social.photos.isEmpty()

    LaunchedEffect(social.chorePosted) {
        social.chorePosted?.let {
            actions.choreShown()
            onPosted(it)
        }
    }

    Daylit {
        Column(Modifier.fillMaxSize().daylight().padding(top = insets.top, bottom = insets.ime)) {
            NavBar("Post a chore", onBack = onBack, backLabel = "Chores")
            Page(Modifier.weight(1f), padding = 0.dp) {
                if (faceless) Column(Modifier.padding(horizontal = 16.dp)) { FaceNeeded(social, device) }
                KindRow(kindsIn(world).sortedByDescending { it == startKind }, kind) { kind = it }
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Gap(12.dp)
                    // It has to be over by ten at night, and today can't start before it can be got to.
                    fun latest(m: Int) = Chores.LATEST.hour * 60 - m
                    fun range(late: Boolean) = (if (late) Chores.EARLIEST.hour * 60 else first)..latest(minutes)
                    if (first <= latest(Chores.LENGTHS.first())) {
                        Segmented(listOf(false, true), tomorrow, { if (it) "Tomorrow" else "Today" }) { to ->
                            if (to != tomorrow) at = (at % day).coerceIn(if (to) Chores.EARLIEST.hour * 60 else first, latest(minutes).coerceAtLeast(first % day)) + if (to) day else 0
                        }
                        Gap(16.dp)
                    }
                    val times = range(tomorrow)
                    TimeDial(
                        at % day, from = times.first, to = times.last.coerceAtLeast(times.first), length = minutes, lengths = Chores.LENGTHS,
                        onLength = { m ->
                            minutes = m
                            at = (at % day).coerceAtMost(latest(m)).coerceAtLeast(times.first) + at / day * day
                        },
                    ) { at = it + at / day * day }
                    Gap(20.dp)
                    if (riding && world != null) {
                        val l = line?.let(world::line)
                        Group {
                            Pick("Train", l?.name ?: "Choose", world.lines, { it.id == line }, { it.name }, divider = l != null, startOpen = l == null) { line = it.id; towards = 0 }
                            if (l != null) Pick("Towards", l.towards[towards.coerceIn(l.towards.indices)], l.towards.indices.toList(), { it == towards }, { l.towards[it] }, divider = false) { towards = it }
                        }
                        Gap(10.dp)
                        Field(venue, { venue = it }, "Station, platform, and which coach", maxLength = SocialLimits.PLAN_PLACE_MAX)
                        Footer("Only people you say yes to see the station.")
                    } else {
                        AreaField(world, place, area, social.me?.input?.haunts.orEmpty(), "Area, like ${if (world?.city == "mumbai") "Dadar or Bandra" else if (world != null) "Saket or CP" else "FC Road or Baner"}") { p, t -> place = p; area = t }
                        Gap(10.dp)
                        Field(venue, { venue = it }, "The place, and where you'll be", maxLength = SocialLimits.PLAN_PLACE_MAX)
                        Footer("Only people you say yes to see the place.")
                        // A city with a map says how far by the area. Elsewhere the phone can.
                        if (world == null) {
                            Gap(10.dp)
                            Group {
                                Cell("It's near where I am now", subtitle = "Shows how far it is, to the nearest km. Never where you are.", divider = false) {
                                    Switch(here != null, { on -> if (on) device.locate { here = it } else here = null }, label = "It's near where I am now")
                                }
                            }
                        }
                    }
                    Gap(20.dp)
                    Group {
                        Pick("Who can ask", audience.label, Audience.entries.filter { it != Audience.WOMEN || woman }, { it == audience }, { it.label }, detail = {
                            when (it) {
                                Audience.EVERYONE -> "You see who they are, and say yes or no"
                                Audience.WOMEN -> "Only women will see it"
                                Audience.KNOWN -> "Only people you've matched with or met"
                            }
                        }) { audience = it }
                        CountCell(if (capacity == 2) "You and one more" else "You and up to ${capacity - 1} more", capacity, Chores.CAPACITY_MIN, Chores.CAPACITY_MAX, 1, "size", divider = false) { capacity = it }
                    }
                    if (riding && audience == Audience.WOMEN && world != null) Footer(world.womensCoach)
                    Gap(10.dp)
                    Field(note, { note = it }, if (riding) "Reading, but happy to talk" else if (kind == ChoreKind.OTHER) "What it is" else "A line about it, if you like", maxLength = Chores.NOTE_MAX, lines = 2)
                }
            }
            BottomAction {
                if (tried) Problems(problems)
                Button("Put it up for ${choreTime(startsAt.toString(), minutes, clock).replaceFirstChar { it.lowercase() }}", Modifier.fillMaxWidth(), style = ButtonStyle.Daylight, enabled = !faceless, loading = social.busy) {
                    tried = true
                    if (problems.isEmpty()) actions.postChore(input)
                }
            }
        }
    }
}

/** Nobody meets a stranger who hasn't shown their face. */
@Composable
private fun FaceNeeded(social: SocialState, device: Device) {
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp).clip(Shapes.Group).background(groupFill).padding(16.dp)) {
        Text("First, a photo of you", style = Ty.headline, color = Palette.Label)
        Gap(4.dp)
        Text("Each of you sees who's coming before anything is agreed.", style = Ty.subhead, color = Palette.Label2)
        Gap(14.dp)
        Button("Add a photo", style = ButtonStyle.Daylight, loading = social.uploading > 0) { device.pickPhotos(1) }
    }
}

// ------------------------------------------------------------------ one chore

/** One slip, up close: ask, or answer who's asking; then the place and the chat; then how it went. */
@Composable
fun ChoreScreen(
    id: String,
    social: SocialState,
    actions: SocialActions,
    device: Device,
    clock: Clock,
    onBack: () -> Unit,
    onChat: () -> Unit,
    onPerson: (String) -> Unit,
) {
    val insets = LocalInsets.current
    DisposableEffect(id) {
        actions.openChore(id)
        onDispose { actions.closeChore(id) }
    }
    val detail = social.openChore?.takeIf { it.chore.id == id } ?: (social.chores.mine + social.chores.open).firstOrNull { it.id == id }?.let { ChoreDetail(it) }
    var leaving by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<PersonRef?>(null) }
    var line by rememberSaveable(id) { mutableStateOf("") }

    Daylit {
        Box(Modifier.fillMaxSize().daylight()) {
            Column(Modifier.fillMaxSize().padding(top = insets.top, bottom = insets.ime)) {
                NavBar(onBack = onBack, backLabel = "Chores")
                if (detail == null || social.choreGone == id) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (social.choreGone != id) Spinner(color = Day.Sky) else Empty("This one isn't there any more", "It was taken down, or it's sorted.") { Button("See what's up", style = ButtonStyle.Gray, onClick = onBack) }
                    }
                    return@Column
                }
                val c = detail.chore
                val hosting = c.status == ChoreStatus.HOSTING
                val inside = hosting || c.status == ChoreStatus.IN
                val started = c.gone(clock) > 0f
                val others = detail.people.filter { it.id != social.me?.userId }
                // Whether you were waiting to be let in, so the yes and the place can land when they come.
                val waited = remember(id) { booleanArrayOf(false) }
                val there = remember(id) { others.mapTo(HashSet()) { it.id } }
                if (!inside) waited[0] = true
                Page(Modifier.weight(1f)) {
                    Gap(4.dp)
                    ChoreSlip(c, clock, slam = true)
                    if (detail.blockedGoing && !started) {
                        Gap(16.dp)
                        Note("Someone you blocked is coming to this. You don't have to go, and pulling out costs you nothing.")
                    }
                    if (c.cancelled) {
                        Footer("${if (hosting) "You" else c.host.name} took this one down.")
                        return@Page
                    }
                    if (c.afterOpen) HowItWent(detail, social, actions, onPerson)

                    // The place, for the people it's shown to, and what you'd do about it.
                    val venue = c.venue
                    if (inside && venue != null) {
                        Gap(16.dp)
                        Group {
                            val now = c.gone(clock) < 1f
                            Cell(venue, Modifier.glint(true, new = waited[0]), subtitle = if (hosting) "${c.area} · only people you've said yes to see this" else c.area, divider = now || c.going > 1)
                            if (now) {
                                val place = listOf(venue, c.area, social.me?.profile?.city?.let(::cityName)).filterNotNull().joinToString(", ")
                                ActionCell(Glyph.Location, "Directions") { device.openMaps(place) }
                                ActionCell(Glyph.Send, "Tell a friend where you'll be", divider = c.going > 1) {
                                    val who = (detail.people.map { it.name } - social.me?.profile?.name).joinToString(" and ").ifEmpty { "someone" }
                                    device.share("I'm meeting $who from Choicky for ${c.kind.a}: ${choreTime(c.startsAt, c.minutes, clock).lowercase()}, at $place.")
                                }
                            }
                            if (c.going > 1) Cell("Chat", chevron = true, divider = false, onClick = onChat)
                        }
                    }

                    // Once answered, it closes up, and whoever you said yes to lights up below.
                    if (hosting && !started) Column(Modifier.animateContentSize(tween(260, easing = Emphasized))) {
                        detail.requests.forEach { r ->
                            key(r.who.id) {
                                Gap(12.dp)
                                Asking(r, full = c.going >= c.capacity, busy = social.busy, onSee = { onPerson(r.who.id) }) { yes -> actions.answerChore(id, r.who, yes) }
                            }
                        }
                        if (detail.requests.isNotEmpty()) Footer("A no isn't announced. They see that you're sorted.")
                        else if (c.going < c.capacity) Footer(if (others.isEmpty()) "Nobody's asked yet. We'll tell you the moment someone does." else "There's room for ${c.capacity - c.going} more. We'll tell you if someone asks.")
                    }

                    if (inside && others.isNotEmpty() && !c.afterOpen) {
                        Gap(12.dp)
                        Group {
                            others.forEachIndexed { i, p ->
                                Cell(p.name, Modifier.glint(true, new = hosting && p.id !in there), subtitle = if (p.id == c.host.id) "Posted it" else "Coming", leading = { Avatar(p.photo, p.name, 40.dp) }, divider = i < others.lastIndex, onClick = { onPerson(p.id) }) {
                                    if (hosting && !started) BarButton("Remove", color = Palette.Red) { removing = p }
                                }
                            }
                        }
                    }

                    if (!inside) {
                        Gap(16.dp)
                        Group {
                            Cell(
                                c.host.name,
                                subtitle = if (c.shared.isEmpty()) "See who they are" else "You're both into ${hobbyList(c.shared.take(3))}",
                                leading = { Avatar(c.host.photo, c.host.name, 40.dp) }, chevron = true, divider = false, onClick = { onPerson(c.host.id) },
                            )
                        }
                        when (c.status) {
                            ChoreStatus.OPEN -> if (started) Footer("It's already started.") else if (social.photos.isEmpty()) {
                                Gap(12.dp)
                                FaceNeeded(social, device)
                            } else {
                                Gap(12.dp)
                                Field(line, { line = it }, "Say something, if you like", maxLength = Chores.NOTE_MAX, lines = 2)
                                Footer("${c.host.name} sees your profile and says yes or no. A yes shows you the place.")
                            }
                            ChoreStatus.ASKED -> Footer("${c.host.name} has your profile. If you hear nothing, they're sorted.")
                            else -> Footer("They're sorted for this one. There may be another.")
                        }
                    }
                    Footer("Stay somewhere public, and tell a friend where you'll be. If anything feels off, go.")
                }
                val asking = c.status == ChoreStatus.OPEN && !started && social.photos.isNotEmpty()
                if (!c.cancelled && (asking || c.status == ChoreStatus.ASKED || inside && !started)) BottomAction {
                    if (asking) Button("Ask to come", Modifier.fillMaxWidth(), style = ButtonStyle.Daylight, loading = social.busy) { actions.askChore(id, line) }
                    else if (inside) Button(if (hosting) "Take it down" else "I can't make it", Modifier.fillMaxWidth(), style = ButtonStyle.Destructive) { leaving = true }
                    else Button("Take it back", Modifier.fillMaxWidth(), style = ButtonStyle.Gray, loading = social.busy) { actions.unaskChore(id) }
                }
            }
            val hosting = detail?.chore?.status == ChoreStatus.HOSTING
            Alert(
                leaving, if (hosting) "Take it down?" else "Can't make it?",
                if (hosting) "Anyone coming or asking is told it's off. It doesn't count against you." else "They're told straight away, and it doesn't count against you. Not turning up does.",
                if (hosting) "Take it down" else "Tell them", destructive = true, cancel = "Keep it",
                onConfirm = {
                    if (hosting) actions.cancelChore(id) else actions.leaveChore(id)
                    onBack()
                },
                onDismiss = { leaving = false },
            )
            Alert(removing != null, "Remove ${removing?.name.orEmpty()}?", "They won't see the place any more, and can't ask again.", "Remove", destructive = true, onConfirm = {
                removing?.let { actions.removeFromChore(id, it.id) }
            }, onDismiss = { removing = null })
        }
    }
}

/** Someone who wants to come: their face and what you share, one tap from their profile, and yes or no. */
@Composable
private fun Asking(r: ChoreRequest, full: Boolean, busy: Boolean, modifier: Modifier = Modifier, onSee: () -> Unit, onAnswer: (Boolean) -> Unit) {
    val p = r.who
    Column(modifier.fillMaxWidth().clip(Shapes.Group).background(groupFill).padding(16.dp)) {
        Row(Modifier.fillMaxWidth().tap(role = Role.Button, onClick = onSee), verticalAlignment = Alignment.CenterVertically) {
            Avatar(p.photos.firstOrNull(), p.name, 52.dp)
            HGap(14.dp)
            Column(Modifier.weight(1f)) {
                Text("${p.name}, ${p.age}", style = Ty.headline, color = Palette.Label)
                val met = p.metAt
                Text(
                    when {
                        met != null -> "You met at $met"
                        p.sharedHobbies.isNotEmpty() -> "You're both into ${hobbyList(p.sharedHobbies.take(2))}"
                        else -> p.hobbies.take(3).joinToString(", ") { hobbyName(it) }
                    },
                    style = Ty.subhead, color = if (met != null || p.sharedHobbies.isNotEmpty()) Day.Sky else Palette.Label2,
                )
            }
            GlyphIcon(Glyph.Chevron, Palette.Label3, size = 12.dp, description = "See ${p.name}'s profile")
        }
        if (r.note.isNotBlank()) {
            Gap(12.dp)
            Text(r.note, style = Ty.body, color = Palette.Label)
        }
        Gap(14.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button("No", Modifier.weight(1f), style = ButtonStyle.Gray, enabled = !busy) { onAnswer(false) }
            Button(if (full) "It's full" else "Yes, come", Modifier.weight(1.6f), style = ButtonStyle.Daylight, enabled = !full && !busy) { onAnswer(true) }
        }
    }
}

/**
 * After it starts: did they come, and would you do it again? Two people who'd both do it again
 * match there and then. One who wouldn't is never told, and neither is the one who would.
 */
@Composable
private fun HowItWent(detail: ChoreDetail, social: SocialState, actions: SocialActions, onPerson: (String) -> Unit) {
    val others = detail.people.filter { it.id != social.me?.userId }
    if (others.isEmpty()) return
    val c = detail.chore
    Gap(16.dp)
    if (c.answered) {
        Footer("Thanks, that's saved. Nobody sees what you said.", Modifier.padding(top = 0.dp))
    } else {
        var came by rememberSaveable(c.id) { mutableStateOf(emptyList<String>()) }
        var missed by rememberSaveable(c.id) { mutableStateOf(emptyList<String>()) }
        var again by rememberSaveable(c.id) { mutableStateOf(emptyList<String>()) }
        others.forEach { p ->
            val here = p.id in came
            Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(Shapes.Group).background(groupFill).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(p.photo, p.name, 44.dp)
                    HGap(12.dp)
                    Text("Did ${p.name} come?", style = Ty.headline, color = Palette.Label, modifier = Modifier.weight(1f))
                }
                Gap(12.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Yes", here, fill = controlFill) { came = came + p.id; missed = missed - p.id }
                    Chip("No", p.id in missed, fill = controlFill) { missed = missed + p.id; came = came - p.id; again = again - p.id }
                }
                AnimatedVisibility(here) {
                    Column {
                        Gap(8.dp)
                        Cell("I'd do it again", subtitle = "If ${p.name} would too, you'll match", divider = false, onClick = { again = if (p.id in again) again - p.id else again + p.id }) { Check(p.id in again) }
                    }
                }
            }
        }
        val answeredAll = others.all { it.id in came || it.id in missed }
        Button("Save", Modifier.fillMaxWidth(), style = ButtonStyle.Daylight, enabled = answeredAll, loading = social.busy) { actions.afterChore(c.id, came, again) }
        Footer("Nobody sees what you say here. Once two different people say someone didn't turn up, it counts against them.")
    }
    Gap(10.dp)
    Group {
        others.forEachIndexed { i, p -> Cell("Block or report ${p.name}", chevron = true, divider = i < others.lastIndex, onClick = { onPerson(p.id) }) }
    }
    Footer("In danger now? Call 112.")
}

private fun LazyListScope.slips(key: String, chores: List<Chore>, clock: Clock, play: Boolean, before: Int, onOpen: (String) -> Unit) =
    itemsIndexed(chores, key = { _, c -> "$key ${c.id}" }) { i, c -> ChoreSlip(c, clock, Modifier.animateItem().feed(before + i, play).padding(horizontal = 16.dp).padding(bottom = 12.dp)) { onOpen(c.id) } }

/** The kinds of chore in a line; with one [chosen], the rest step back. */
@Composable
private fun KindRow(kinds: List<ChoreKind>, chosen: ChoreKind?, modifier: Modifier = Modifier, onPick: (ChoreKind) -> Unit) {
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
        kinds.forEach { k ->
            val dim = chosen != null && chosen != k
            Column(
                Modifier.widthIn(min = 84.dp).then(if (chosen != null) Modifier.chosen(k == chosen) else Modifier).pressable(haptic = true) { onPick(k) }.padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                GlyphIcon(k.glyph, if (dim) Palette.Label3 else Day.Sky, size = 26.dp)
                Gap(7.dp)
                Text(k.label, style = Ty.footnote.copy(fontWeight = FontWeight.Medium), color = if (dim) Palette.Label3 else Palette.Label, maxLines = 1)
            }
        }
    }
}
