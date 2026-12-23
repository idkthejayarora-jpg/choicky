package com.choicky.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.max
import com.choicky.app.net.SocialActions
import com.choicky.app.net.SocialState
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
import com.choicky.app.ui.components.Daylit
import com.choicky.app.ui.components.Dial
import com.choicky.app.ui.components.Field
import com.choicky.app.ui.components.Footer
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.GapMark
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.GlyphIcon
import com.choicky.app.ui.components.Group
import com.choicky.app.ui.components.HGap
import com.choicky.app.ui.components.LargeTitle
import com.choicky.app.ui.components.LocalInsets
import com.choicky.app.ui.components.NavBar
import com.choicky.app.ui.components.Page
import com.choicky.app.ui.components.RoundButton
import com.choicky.app.ui.components.Segmented
import com.choicky.app.ui.components.Shapes
import com.choicky.app.ui.components.Slip
import com.choicky.app.ui.components.Spinner
import com.choicky.app.ui.components.Stamped
import com.choicky.app.ui.components.Switch
import com.choicky.app.ui.components.Tally
import com.choicky.app.ui.components.arrive
import com.choicky.app.ui.components.chosen
import com.choicky.app.ui.components.daylight
import com.choicky.app.ui.components.feed
import com.choicky.app.ui.components.groupFill
import com.choicky.app.ui.components.lit
import com.choicky.app.ui.components.pressable
import com.choicky.app.ui.components.rim
import com.choicky.app.ui.components.tap
import com.choicky.app.ui.theme.Day
import com.choicky.app.ui.theme.LocalFonts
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
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.min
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

private val clockFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
private fun LocalTime.label() = format(clockFormat).lowercase()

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
    val from = start.toLocalTime().label()
    val to = end.toLocalTime().label()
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
private fun hobbyList(ids: List<String>): String {
    val names = ids.map { hobbyName(it).lowercase() }
    return if (names.size < 2) names.firstOrNull().orEmpty() else names.dropLast(1).joinToString(", ") + " and " + names.last()
}

/** How much of it has passed, 0 to 1. */
private fun Chore.gone(clock: Clock): Float {
    val s = start()?.toEpochMilli() ?: return 0f
    return ((clock.nowMillis - s) / (minutes * 60_000f)).coerceIn(0f, 1f)
}

/** The board: what you could be doing, yours, then what's up near you. */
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
    Daylit {
        Column(Modifier.fillMaxSize()) {
            LargeTitle("Chores") {
                RoundButton(Glyph.Info, size = 44.dp, background = Color.Transparent, tint = Day.Sky, iconSize = 21.dp, description = "How Chores works", onClick = onHow)
                HGap(4.dp)
                RoundButton(Glyph.Plus, size = 44.dp, background = Color.Transparent, tint = Day.Sky, iconSize = 22.dp, description = "Post a chore") { onPost(null) }
            }
            Page(padding = 0.dp) {
                Text("What are you doing anyway?", style = Ty.subhead, color = Palette.Label2, modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 14.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    kindsIn(world).forEachIndexed { i, k -> KindTile(k, false, Modifier.arrive(i, distance = 10.dp)) { onPost(k) } }
                }
                if (!social.choresLoaded) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 80.dp), contentAlignment = Alignment.Center) { Spinner(color = Day.Sky) }
                    return@Page
                }
                Column(Modifier.padding(horizontal = 16.dp)) {
                    if (mine.isNotEmpty()) {
                        DayHeader("Yours")
                        mine.forEachIndexed { i, c -> key(c.id) { ChoreSlip(c, clock, Modifier.feed(i).padding(bottom = 12.dp)) { onOpen(c.id) } } }
                    }
                    if (open.isEmpty()) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            GapMark(124.dp)
                            Gap(10.dp)
                            Text(if (mine.isEmpty()) "Nothing up right now" else "Nothing else up right now", style = Ty.title2, color = Palette.Label, textAlign = TextAlign.Center)
                            Gap(8.dp)
                            Text("Got fifteen minutes to kill today or tomorrow? Put it up, and it's here for everyone who looks.", style = Ty.subhead, color = Palette.Label2, textAlign = TextAlign.Center)
                            Gap(20.dp)
                            Button("Post one", style = ButtonStyle.Daylight) { onPost(null) }
                        }
                    } else {
                        DayHeader("Up in ${social.me?.profile?.city?.let(::cityName) ?: "your city"}")
                        open.forEachIndexed { i, c -> key(c.id) { ChoreSlip(c, clock, Modifier.feed(mine.size + i).padding(bottom = if (c.pick) 20.dp else 12.dp)) { onOpen(c.id) } } }
                        Footer("In the order that suits you: what's close, what's soon, and who you'd have something to talk about with.")
                    }
                    if (world != null) {
                        DayHeader("Every day")
                        TrainCell(social.commutes, onTrains)
                    }
                    Footer("Always somewhere public. If anyone asks for money, say no and report them.")
                }
            }
        }
    }
}

/** [Header], in Chores' light. */
@Composable
internal fun DayHeader(text: String) {
    Row(Modifier.padding(start = 6.dp, end = 16.dp, top = 28.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        GlyphIcon(Glyph.Gap, Day.Sky, size = 14.dp)
        HGap(7.dp)
        Text(text.uppercase(), style = Ty.caption.copy(letterSpacing = 0.16.em, fontWeight = FontWeight.SemiBold), color = Day.Sky, modifier = Modifier.semantics { heading(); contentDescription = text })
    }
}

@Composable
private fun KindTile(kind: ChoreKind, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.widthIn(min = 92.dp).lit(on, Shapes.Group, base = groupFill, color = Day.Sky).then(if (on) Modifier else Modifier.rim(Shapes.Group))
            .chosen(on).pressable(haptic = true, onClick = onClick).padding(horizontal = 14.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GlyphIcon(kind.glyph, if (on) Day.Ink else Day.Sky, size = 26.dp)
        Gap(8.dp)
        Text(kind.label, style = Ty.footnote.copy(fontWeight = FontWeight.Medium), color = if (on) Day.Ink else Palette.Label, maxLines = 1)
    }
}

/** One chore as its token: the dial, what and when, and on the stub who, and why them or where it stands. */
@Composable
fun ChoreSlip(c: Chore, clock: Clock, modifier: Modifier = Modifier, slam: Boolean = false, onClick: (() -> Unit)? = null) {
    val zoned = c.start()?.atZone(clock.zone)
    val done = c.gone(clock) >= 1f
    val live = c.gone(clock) > 0f && !done
    Box(modifier.then(if (onClick != null) Modifier.pressable(haptic = true, onClick = onClick) else Modifier)) {
        // The yes, coming down on the paper; or the one that suits you best.
        val stamp: (@Composable (Modifier) -> Unit)? = when {
            c.status == ChoreStatus.IN && !c.cancelled -> ({ m -> Stamped("You're in", m, slam = slam) })
            c.pick -> ({ m -> Stamped("Fits you", m, slam = false, turn = 7f) })
            else -> null
        }
        // With big text there's no empty corner to stamp, so it gets a line of its own.
        val corner = LocalDensity.current.fontScale <= 1.15f
        Slip(stacked = c.pick, stub = { Stub(c, live, done, clock) }) {
            if (stamp != null && !corner) {
                stamp(Modifier.align(Alignment.End).padding(top = 4.dp, end = 4.dp))
                Gap(10.dp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dial(zoned?.minute ?: 0, c.minutes, gone = c.gone(clock))
                HGap(14.dp)
                Column(Modifier.weight(1f)) {
                    Text(c.kind.label, style = Ty.title2, color = Day.Ink)
                    Text(choreTime(c.startsAt, c.minutes, clock), style = Ty.subhead.copy(fontWeight = FontWeight.SemiBold), color = Day.Ink)
                    Text(
                        listOfNotNull(c.area, c.km?.takeIf { c.status == ChoreStatus.OPEN }?.let { if (it <= 1) "about 1 km" else "$it km" }, c.audience.label.takeIf { c.audience != Audience.EVERYONE }).joinToString(" · "),
                        style = Ty.subhead, color = Day.Ink2, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (c.note.isNotBlank()) {
                Gap(10.dp)
                Text("“${c.note}”", style = Ty.title3.copy(fontFamily = LocalFonts.current.display, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Normal), color = Day.Ink)
            }
        }
        if (corner) stamp?.invoke(Modifier.align(Alignment.TopEnd).padding(top = 14.dp, end = 14.dp))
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

/** Puts a chore up. The slip at the top is the real one, filling in as you choose. */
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
    fun post() {
        tried = true
        if (problems.isEmpty() && !faceless) actions.postChore(input)
    }

    Daylit {
        Column(Modifier.fillMaxSize().daylight().padding(top = insets.top, bottom = insets.ime)) {
            NavBar("Post a chore", onBack = onBack, backLabel = "Chores")
            Page {
                Gap(6.dp)
                val me = social.me
                ChoreSlip(
                    Chore(
                        "", kind, startsAt.toString(), minutes, where.ifBlank { if (riding) "Which train?" else "Where, roughly?" }, note, capacity, 1, audience,
                        PersonRef(me?.userId.orEmpty(), me?.profile?.name ?: "You", social.photos.firstOrNull()), ChoreStatus.HOSTING,
                    ),
                    clock, Modifier.feed(),
                )
                if (faceless) FaceNeeded(social, device)
                DayHeader("What")
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    kindsIn(world).sortedByDescending { it == startKind }.forEach { k -> KindTile(k, kind == k) { kind = k } }
                }
                DayHeader("When")
                if (first < day) {
                    Segmented(listOf(false, true), tomorrow, { if (it) "Tomorrow" else "Today" }) { to -> if (to != tomorrow) at = if (to) day + 10 * 60 else first }
                    Gap(8.dp)
                }
                Group {
                    Row(Modifier.padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${if (tomorrow) "Tomorrow" else "Today"}, ${LocalTime.of(at % day / 60, at % 60).label()}", style = Ty.body, color = Palette.Label, modifier = Modifier.weight(1f))
                        Stepper(at, 0, 2 * day, 15, "time") { at = Chores.step(at, it, first) }
                    }
                }
                Gap(8.dp)
                ChipRow {
                    val times = if (tomorrow) listOf(8 * 60 + 30, 10 * 60, 13 * 60, 17 * 60 + 30).map { it + day } else listOf(first, first + 30, first + 60, first + 120)
                    times.filter { it % day + minutes <= Chores.LATEST.hour * 60 }.forEach { m -> Chip(LocalTime.of(m % day / 60, m % 60).label(), at == m) { at = m } }
                }
                DayHeader("For how long")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Chores.LENGTHS.forEach { m ->
                        val on = m == minutes
                        Box(
                            Modifier.weight(1f).lit(on, Shapes.Group, base = groupFill, color = Day.Sky).then(if (on) Modifier else Modifier.rim(Shapes.Group)).chosen(on)
                                .semantics { contentDescription = if (m == 60) "An hour" else "$m minutes" }.pressable(haptic = true) { minutes = m }.padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Dial(at % 60, m, size = 56.dp, ink = if (on) Day.Stamp else Day.Sky, print = if (on) Day.Print else Palette.Label4, text = if (on) Day.Ink else Palette.Label)
                        }
                    }
                }
                if (riding && world != null) {
                    DayHeader("Which train")
                    ChipFlow { world.lines.forEach { l -> Chip(l.name, line == l.id) { line = l.id; towards = 0 } } }
                    line?.let(world::line)?.let { l ->
                        Gap(12.dp)
                        ChipFlow { l.towards.forEachIndexed { i, end -> Chip("Towards $end", towards == i) { towards = i } } }
                    }
                    DayHeader("Where to find you")
                    Field(venue, { venue = it }, "Station, platform, and which coach", maxLength = SocialLimits.PLAN_PLACE_MAX)
                    Footer("Everyone who sees it sees the train. Only people you say yes to see the station.")
                } else {
                    DayHeader("Where")
                    AreaField(world, place, area, social.me?.input?.haunts.orEmpty(), "Area, like ${if (world?.city == "mumbai") "Dadar or Bandra" else if (world != null) "Saket or CP" else "FC Road or Baner"}") { p, t -> place = p; area = t }
                    Gap(8.dp)
                    Field(venue, { venue = it }, "The place, and where you'll be sitting", maxLength = SocialLimits.PLAN_PLACE_MAX)
                    Footer("Everyone who sees it sees the area. Only people you say yes to see the place.")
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
                DayHeader("Who can ask")
                Segmented(Audience.entries.filter { it != Audience.WOMEN || woman }, audience, { it.label }) { audience = it }
                Footer(
                    when (audience) {
                        Audience.EVERYONE -> "Anyone here can ask. You see who they are, and say yes or no."
                        Audience.WOMEN -> "Only women will see it. You still say yes or no to each." + if (riding && world != null) " ${world.womensCoach}" else ""
                        Audience.KNOWN -> "Only people you've matched with or met will see it."
                    },
                )
                Gap(10.dp)
                Group {
                    Row(Modifier.padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (capacity == 2) "You and one more" else "You and up to ${capacity - 1} more", style = Ty.body, color = Palette.Label, modifier = Modifier.weight(1f))
                        Stepper(capacity, Chores.CAPACITY_MIN, Chores.CAPACITY_MAX, 1, "size") { capacity = it }
                    }
                }
                DayHeader(if (kind == ChoreKind.OTHER) "What it is" else "A line about it")
                Field(note, { note = it }, if (riding) "Reading, but happy to talk" else if (kind == ChoreKind.OTHER) "Picking up a cake across town" else "Waiting for the bank to open", maxLength = Chores.NOTE_MAX, lines = 2)
                if (tried && problems.isNotEmpty()) {
                    Gap(14.dp)
                    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                        problems.forEach { Text(it, style = Ty.footnote, color = Palette.Red, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)) }
                    }
                }
                Gap(24.dp)
                Button("Put it up", Modifier.fillMaxWidth(), style = ButtonStyle.Daylight, enabled = !faceless, loading = social.busy, onClick = ::post)
            }
        }
    }
}

/** Nobody meets a stranger who hasn't shown their face. */
@Composable
private fun FaceNeeded(social: SocialState, device: Device) {
    Gap(16.dp)
    Column(Modifier.fillMaxWidth().clip(Shapes.Group).border(1.dp, Day.Sky.copy(alpha = 0.6f), Shapes.Group).padding(18.dp)) {
        Text("First, a photo of you", style = Ty.headline, color = Palette.Label)
        Gap(4.dp)
        Text("It's one person meeting another, so each of you sees who's coming before anything is agreed.", style = Ty.subhead, color = Palette.Label2)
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
                        if (social.choreGone != id) Spinner(color = Day.Sky) else Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            GapMark(110.dp)
                            Gap(10.dp)
                            Text("This one isn't there any more", style = Ty.title2, color = Palette.Label, textAlign = TextAlign.Center)
                            Gap(8.dp)
                            Text("It was taken down, or it's sorted. There may be another.", style = Ty.subhead, color = Palette.Label2, textAlign = TextAlign.Center)
                            Gap(20.dp)
                            Button("See what's up", style = ButtonStyle.Gray, onClick = onBack)
                        }
                    }
                    return@Column
                }
                val c = detail.chore
                val hosting = c.status == ChoreStatus.HOSTING
                val inside = hosting || c.status == ChoreStatus.IN
                val started = c.gone(clock) > 0f
                Page {
                    Gap(6.dp)
                    ChoreSlip(c.copy(pick = false), clock, Modifier.feed(), slam = true)
                    if (detail.blockedGoing && !started) {
                        Gap(12.dp)
                        Text(
                            "Someone you blocked is coming to this. You don't have to go, and pulling out costs you nothing.",
                            style = Ty.subhead, color = Palette.Label,
                            modifier = Modifier.fillMaxWidth().clip(Shapes.Group).border(1.dp, Palette.Orange, Shapes.Group).padding(16.dp),
                        )
                    }
                    if (c.cancelled) {
                        Footer("${if (hosting) "You" else c.host.name} took this one down.")
                        return@Page
                    }
                    if (c.afterOpen) HowItWent(detail, social, actions, onPerson)

                    // The place, for the people it's shown to.
                    val venue = c.venue
                    if (inside && venue != null) {
                        DayHeader("The place")
                        Group { Cell(venue, subtitle = "${c.area} · only people you've said yes to can see this".takeIf { hosting } ?: c.area, divider = false) }
                        if (!started || c.gone(clock) < 1f) {
                            Gap(10.dp)
                            val place = listOf(venue, c.area, social.me?.profile?.city?.let(::cityName)).filterNotNull().joinToString(", ")
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                ActionTile(Glyph.Location, "Directions", Modifier.weight(1f)) { device.openMaps(place) }
                                ActionTile(Glyph.Send, "Tell a friend", Modifier.weight(1f)) {
                                    val who = (detail.people.map { it.name } - social.me?.profile?.name).joinToString(" and ").ifEmpty { "someone" }
                                    device.share("I'm meeting $who from Choicky for ${c.kind.a}: ${choreTime(c.startsAt, c.minutes, clock).lowercase()}, at $place.")
                                }
                            }
                        }
                        if (c.going > 1) {
                            Gap(10.dp)
                            Group { Cell("Chat", subtitle = "Running late, blue shirt, second table", chevron = true, divider = false, onClick = onChat) }
                        }
                    }

                    if (hosting && !started) {
                        if (detail.requests.isNotEmpty()) {
                            DayHeader("Asking to come")
                            detail.requests.forEachIndexed { i, r ->
                                key(r.who.id) { Asking(r, full = c.going >= c.capacity, busy = social.busy, Modifier.arrive(i), onSee = { onPerson(r.who.id) }) { yes -> actions.answerChore(id, r.who, yes) } }
                                Gap(10.dp)
                            }
                            Footer("A no isn't announced. They see that you're sorted.")
                        } else if (c.going < c.capacity) {
                            DayHeader("Asking to come")
                            Footer("Nobody yet. We'll tell you the moment someone asks.", Modifier.padding(top = 0.dp))
                        }
                    }

                    val others = detail.people.filter { it.id != social.me?.userId }
                    if (inside && others.isNotEmpty() && !c.afterOpen) {
                        DayHeader("Coming")
                        Group {
                            others.forEachIndexed { i, p ->
                                Cell(p.name, subtitle = if (p.id == c.host.id) "Posted it" else null, leading = { Avatar(p.photo, p.name, 40.dp) }, divider = i < others.lastIndex, onClick = { onPerson(p.id) }) {
                                    if (hosting && !started) BarButton("Remove", color = Palette.Red) { removing = p }
                                }
                            }
                        }
                    }

                    if (!inside) {
                        DayHeader("Who")
                        Group {
                            Cell(
                                c.host.name,
                                subtitle = if (c.shared.isEmpty()) "See who they are" else "You're both into ${hobbyList(c.shared.take(3))}",
                                leading = { Avatar(c.host.photo, c.host.name, 44.dp) }, chevron = true, divider = false, onClick = { onPerson(c.host.id) },
                            )
                        }
                        when (c.status) {
                            ChoreStatus.OPEN -> if (started) Footer("It's already started.") else if (social.photos.isEmpty()) FaceNeeded(social, device) else {
                                DayHeader("Say something, if you like")
                                Field(line, { line = it }, "I'm at the bank too", maxLength = Chores.NOTE_MAX, lines = 2)
                                Gap(18.dp)
                                Button("Ask to come", Modifier.fillMaxWidth(), style = ButtonStyle.Daylight, loading = social.busy) { actions.askChore(id, line) }
                                Footer("${c.host.name} sees your profile and says yes or no. If it's a yes, you see the place and can write to each other.")
                            }
                            ChoreStatus.ASKED -> {
                                Gap(24.dp)
                                Button("Take it back", Modifier.fillMaxWidth(), style = ButtonStyle.Gray, loading = social.busy) { actions.unaskChore(id) }
                                Footer("${c.host.name} has your profile. We'll tell you if it's a yes; if you hear nothing, they're sorted.")
                            }
                            else -> Footer("They're sorted for this one. There may be another.")
                        }
                    }
                    if (inside && !started) {
                        Gap(24.dp)
                        Button(if (hosting) "Take it down" else "I can't make it", Modifier.fillMaxWidth(), style = ButtonStyle.Destructive) { leaving = true }
                    }
                    Footer("Stay somewhere public, and tell a friend where you'll be. If anything feels off, go. You don't owe anyone fifteen minutes.")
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
private fun Asking(r: ChoreRequest, full: Boolean, busy: Boolean, modifier: Modifier, onSee: () -> Unit, onAnswer: (Boolean) -> Unit) {
    val p = r.who
    Column(modifier.fillMaxWidth().clip(Shapes.Group).background(groupFill).rim(Shapes.Group, strong = true).padding(16.dp)) {
        Row(Modifier.fillMaxWidth().tap(role = Role.Button, onClick = onSee), verticalAlignment = Alignment.CenterVertically) {
            Avatar(p.photos.firstOrNull(), p.name, 58.dp)
            HGap(14.dp)
            Column(Modifier.weight(1f)) {
                Text("${p.name}, ${p.age}", style = Ty.title2, color = Palette.Label)
                val met = p.metAt
                Text(
                    when {
                        met != null -> "You met at $met"
                        p.sharedHobbies.isNotEmpty() -> "You're both into ${hobbyList(p.sharedHobbies.take(2))}"
                        else -> p.hobbies.take(3).joinToString(", ") { hobbyName(it) }
                    },
                    style = Ty.footnote, color = if (met != null || p.sharedHobbies.isNotEmpty()) Day.Sky else Palette.Label2,
                )
            }
            GlyphIcon(Glyph.Chevron, Day.Sky, size = 13.dp, description = "See ${p.name}'s profile")
        }
        if (r.note.isNotBlank()) {
            Gap(12.dp)
            Text("“${r.note}”", style = Ty.body, color = Palette.Label)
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
    DayHeader("How was it?")
    if (c.answered) {
        Footer("Thanks, that's saved. Nobody sees what you said.", Modifier.padding(top = 0.dp))
    } else {
        var came by rememberSaveable(c.id) { mutableStateOf(emptyList<String>()) }
        var missed by rememberSaveable(c.id) { mutableStateOf(emptyList<String>()) }
        var again by rememberSaveable(c.id) { mutableStateOf(emptyList<String>()) }
        others.forEach { p ->
            val here = p.id in came
            Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(Shapes.Group).background(groupFill).rim(Shapes.Group).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(p.photo, p.name, 44.dp)
                    HGap(12.dp)
                    Text("Did ${p.name} come?", style = Ty.headline, color = Palette.Label, modifier = Modifier.weight(1f))
                }
                Gap(12.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Yes", here) { came = came + p.id; missed = missed - p.id }
                    Chip("No", p.id in missed) { missed = missed + p.id; came = came - p.id; again = again - p.id }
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
        others.forEachIndexed { i, p -> Cell("Something felt off with ${p.name}?", subtitle = "Open their profile to block or report them", chevron = true, divider = i < others.lastIndex, onClick = { onPerson(p.id) }) }
    }
    Footer("In danger now? Call 112.")
}
