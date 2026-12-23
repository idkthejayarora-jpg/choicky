package com.choicky.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.choicky.app.net.SocialActions
import com.choicky.app.net.SocialState
import com.choicky.app.ui.components.BarButton
import com.choicky.app.ui.components.Button
import com.choicky.app.ui.components.ButtonStyle
import com.choicky.app.ui.components.Cell
import com.choicky.app.ui.components.Chip
import com.choicky.app.ui.components.ChipFlow
import com.choicky.app.ui.components.CityMap
import com.choicky.app.ui.components.Daylit
import com.choicky.app.ui.components.Dial
import com.choicky.app.ui.components.Empty
import com.choicky.app.ui.components.Field
import com.choicky.app.ui.components.Footer
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.GlyphIcon
import com.choicky.app.ui.components.Group
import com.choicky.app.ui.components.HGap
import com.choicky.app.ui.components.Header
import com.choicky.app.ui.components.LocalInsets
import com.choicky.app.ui.components.LocalLight
import com.choicky.app.ui.components.NavBar
import com.choicky.app.ui.components.Page
import com.choicky.app.ui.components.Shapes
import com.choicky.app.ui.components.arrive
import com.choicky.app.ui.components.daylight
import com.choicky.app.ui.components.groupFill
import com.choicky.app.ui.components.pressable
import com.choicky.app.ui.components.rim
import com.choicky.app.ui.theme.Day
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import com.choicky.core.Clock
import com.choicky.core.social.Area
import com.choicky.core.social.AreaPulse
import com.choicky.core.social.Commute
import com.choicky.core.social.CommuteInput
import com.choicky.core.social.Commutes
import com.choicky.core.social.Geo
import com.choicky.core.social.Idea
import com.choicky.core.social.Outside
import com.choicky.core.social.SocialLimits
import com.choicky.core.social.World
import com.choicky.core.social.Worlds
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.min
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull

/*
 * The city: its map, what each part of it is known for, what's on there, and something to do
 * there this month. And the pieces other screens use to say where something is.
 */

private val clockFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
private fun LocalTime.label() = format(clockFormat).lowercase()

/** "Sunday, 10:30 am", or "Sun 17 Jan, 10:30 am" once it's more than a week off. */
private fun ideaTime(at: LocalDateTime, today: LocalDate): String {
    val day = if (ChronoUnit.DAYS.between(today, at.toLocalDate()) < 7) at.format(DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)) else at.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH))
    return "$day, ${at.toLocalTime().label()}"
}

private fun on(p: AreaPulse?): String = listOfNotNull(
    p?.plans?.takeIf { it > 0 }?.let { if (it == 1) "1 plan" else "$it plans" },
    p?.chores?.takeIf { it > 0 }?.let { if (it == 1) "1 chore" else "$it chores" },
).joinToString(", ")

/** The way into the map from Plans: the city itself, what time of year it is there, and a tap. */
@Composable
fun CityCard(world: World, social: SocialState, clock: Clock, onOpen: () -> Unit) {
    val season = world.season(clock.date)
    Box(Modifier.fillMaxWidth().heightIn(min = 148.dp).clip(Shapes.Card).background(groupFill).rim(Shapes.Card, strong = true).pressable(haptic = true, onClick = onOpen)) {
        CityMap(
            world.city, Modifier.matchParentSize(), lean = 0.36f,
            mine = social.me?.input?.haunts.orEmpty(), pulse = social.pulse?.areas.orEmpty().associateBy { it.area }, labels = false, credit = false,
        )
        // The words sit on the card, not on the city.
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(0f to Color(0xF0171513), 0.42f to Color(0xC0171513), 0.75f to Color.Transparent)))
        Column(Modifier.align(Alignment.CenterStart).padding(horizontal = 18.dp, vertical = 16.dp)) {
            Text(cityName(world.city), style = Ty.title1, color = Palette.Label, maxLines = 1)
            Text(season.name, style = Ty.footnote.copy(fontWeight = FontWeight.SemiBold), color = Palette.Accent)
            Gap(10.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(Glyph.Map, Palette.Label, size = 17.dp)
                HGap(7.dp)
                Text("Open the map", style = Ty.subhead.copy(fontWeight = FontWeight.SemiBold), color = Palette.Label)
            }
        }
    }
}

/** Ideas side by side: each a plan with everything filled in, one tap from being yours. */
@Composable
fun IdeaRow(ideas: List<Idea>, world: World, clock: Clock, onUse: (Idea) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ideas.forEachIndexed { i, idea -> IdeaCard(idea, world, clock, Modifier.width(272.dp).arrive(i)) { onUse(idea) } }
    }
}

@Composable
private fun IdeaCard(idea: Idea, world: World, clock: Clock, modifier: Modifier, onUse: () -> Unit) {
    val place = Worlds.spot(idea.spot)?.name ?: world.area(idea.area)?.name.orEmpty()
    Column(modifier.clip(Shapes.Card).background(groupFill).rim(Shapes.Card).pressable(haptic = true, onClick = onUse).padding(18.dp)) {
        Text(hobbyName(idea.hobby), style = Ty.footnote.copy(fontWeight = FontWeight.Medium), color = Palette.Accent)
        Gap(4.dp)
        Text(idea.title, style = Ty.title2, color = Palette.Label, minLines = 2, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Gap(6.dp)
        Text("${ideaTime(idea.next(clock.dateTime), clock.date)} · $place", style = Ty.footnote, color = Palette.Label2)
        Gap(8.dp)
        Text(idea.note, style = Ty.footnote, color = Palette.Label2, minLines = 2, maxLines = 4, overflow = TextOverflow.Ellipsis)
        if (idea.kind == Idea.Kind.GENTLE && world.season(clock.date).outside == Outside.CHECK_AIR) {
            Gap(6.dp)
            Text("Outside: check the AQI first", style = Ty.footnote.copy(fontWeight = FontWeight.SemiBold), color = Palette.Orange)
        }
        Gap(12.dp)
        Text("Host this", style = Ty.subhead.copy(fontWeight = FontWeight.SemiBold), color = Palette.Glow)
    }
}

/** The whole city: the map on top, and the same places as a list you can read, search and open. */
@Composable
fun AtlasScreen(
    social: SocialState,
    actions: SocialActions,
    clock: Clock,
    startArea: String?,
    onBack: () -> Unit,
    onPlan: (String) -> Unit,
    onChore: (String) -> Unit,
    onIdea: (Idea) -> Unit,
    onHost: (String) -> Unit,
    onPostChore: (String) -> Unit,
) {
    val insets = LocalInsets.current
    val world = Worlds[social.me?.profile?.city]
    LaunchedEffect(Unit) {
        actions.refreshCity()
        actions.refreshPlans(null)
        actions.refreshChores()
    }
    var chosen by rememberSaveable { mutableStateOf(startArea) }
    var typed by rememberSaveable { mutableStateOf("") }
    if (world == null) {
        Column(Modifier.fillMaxSize().padding(top = insets.top)) {
            NavBar(onBack = onBack, backLabel = "Plans")
            Empty("No map here yet", "Delhi and Mumbai have one. Yours comes when Choicky opens there.")
        }
        return
    }
    val pulse = social.pulse?.areas.orEmpty().associateBy { it.area }
    val haunts = social.me?.input?.haunts.orEmpty()
    val area = world.area(chosen.orEmpty())
    Column(Modifier.fillMaxSize().padding(bottom = insets.ime)) {
        Box(Modifier.fillMaxWidth().weight(if (area == null) 0.46f else 0.4f)) {
            CityMap(world.city, Modifier.fillMaxSize(), selected = chosen, mine = haunts, pulse = pulse, top = insets.top + 58.dp) { chosen = if (chosen == it.id) null else it.id }
            Box(Modifier.padding(top = insets.top)) {
                NavBar(if (area == null) cityName(world.city) else "", onBack = { if (area != null) chosen = null else onBack() }, backLabel = if (area != null) "the whole city" else "Plans")
            }
        }
        AnimatedContent(area, Modifier.fillMaxWidth().weight(0.6f), transitionSpec = { fadeIn(tween(260, 60)) togetherWith fadeOut(tween(120)) }, label = "area") { a ->
            Page(padding = 0.dp) {
                if (a == null) WholeCity(world, social, clock, pulse, haunts, typed, { typed = it }, onIdea) { chosen = it }
                else OneArea(a, world, social, clock, pulse[a.id], onPlan, onChore, onIdea, onHost, onPostChore) { chosen = it }
                Gap(insets.bottom)
            }
        }
    }
}

@Composable
private fun WholeCity(world: World, social: SocialState, clock: Clock, pulse: Map<String, AreaPulse>, haunts: List<String>, typed: String, onTyped: (String) -> Unit, onIdea: (Idea) -> Unit, onArea: (String) -> Unit) {
    val season = world.season(clock.date)
    Column(Modifier.padding(horizontal = 16.dp)) {
        Gap(14.dp)
        Text(season.name, style = Ty.title2, color = Palette.Label, modifier = Modifier.semantics { heading() })
        Text(season.line, style = Ty.subhead, color = Palette.Label2)
        Gap(14.dp)
        Field(typed, onTyped, "Find an area, like ${if (world.city == "mumbai") "Dadar or BKC" else "Saket or CP"}", trailing = { GlyphIcon(Glyph.Search, Palette.Label3, size = 18.dp) })
    }
    val found = world.search(typed)
    if (typed.isNotBlank()) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Gap(12.dp)
            if (found.isEmpty()) Footer("Nothing by that name. Try a bigger place nearby.") else Group { found.take(8).forEachIndexed { i, a -> AreaCell(a, pulse[a.id], a.id in haunts, i < minOf(found.size, 8) - 1) { onArea(a.id) } } }
        }
        return
    }
    val ideas = world.ideasFor(clock.date, social.me?.profile?.hobbies.orEmpty(), haunts).take(5)
    Header("This month", Modifier.padding(horizontal = 16.dp))
    IdeaRow(ideas, world, clock, onIdea)
    val busy = pulse.values.filter { it.plans + it.chores > 0 }.sortedByDescending { it.plans * 2 + it.chores }.mapNotNull { world.area(it.area) }.take(6)
    Column(Modifier.padding(horizontal = 16.dp)) {
        if (busy.isNotEmpty()) {
            Header("On now")
            Group { busy.forEachIndexed { i, a -> AreaCell(a, pulse[a.id], a.id in haunts, i < busy.lastIndex) { onArea(a.id) } } }
        }
        world.sides.forEach { (side, areas) ->
            Header(side)
            Group { areas.forEachIndexed { i, a -> AreaCell(a, pulse[a.id], a.id in haunts, i < areas.lastIndex) { onArea(a.id) } } }
        }
        Footer("People around an area are only ever shown as a glow, and only from five up. Nobody sees which areas are yours.")
        Footer("Map data © OpenStreetMap contributors.")
    }
}

@Composable
private fun AreaCell(a: Area, p: AreaPulse?, mine: Boolean, divider: Boolean, onClick: () -> Unit) {
    Cell(a.name, subtitle = a.line, value = on(p).ifEmpty { if (mine) "Yours" else null }, chevron = true, divider = divider, onClick = onClick)
}

@Composable
private fun OneArea(
    a: Area, world: World, social: SocialState, clock: Clock, p: AreaPulse?,
    onPlan: (String) -> Unit, onChore: (String) -> Unit, onIdea: (Idea) -> Unit, onHost: (String) -> Unit, onPostChore: (String) -> Unit, onArea: (String) -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        Gap(16.dp)
        Text(a.side, style = Ty.footnote.copy(fontWeight = FontWeight.Medium), color = Palette.Accent)
        Text(a.name, style = Ty.title1, color = Palette.Label, modifier = Modifier.semantics { heading() })
        Gap(4.dp)
        Text(a.line, style = Ty.body, color = Palette.Label2)
        if (a.also.isNotEmpty()) Text("Also ${a.also.joinToString(", ")}", style = Ty.footnote, color = Palette.Label3, modifier = Modifier.padding(top = 4.dp))
        Gap(16.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button("Host here", Modifier.weight(1f)) { onHost(a.id) }
            Button("Post a chore", Modifier.weight(1f), style = ButtonStyle.Daylight) { onPostChore(a.id) }
        }
        val plans = social.plans.filter { it.place == a.id && !it.cancelled }
        val chores = social.chores.open.filter { it.place == a.id }
        if (plans.isNotEmpty() || chores.isNotEmpty()) {
            Header("On here")
            Group {
                plans.forEachIndexed { i, plan -> Cell(plan.title, subtitle = "${hobbyName(plan.hobby)} · ${planTime(plan.startsAt)}", value = "${plan.going}/${plan.capacity}", chevron = true, divider = i < plans.lastIndex || chores.isNotEmpty(), onClick = { onPlan(plan.id) }) }
                chores.forEachIndexed { i, c ->
                    Cell(c.kind.label, subtitle = choreTime(c.startsAt, c.minutes, clock), chevron = true, divider = i < chores.lastIndex, leading = { GlyphIcon(c.kind.glyph, Day.Sky, size = 22.dp) }, onClick = { onChore(c.id) })
                }
            }
        } else if ((p?.people ?: 0) > 0) {
            Gap(12.dp)
            Text("Nothing on here yet, but there are people around. Somebody goes first.", style = Ty.subhead, color = Palette.Label2)
        }
    }
    val ideas = world.ideasFor(clock.date, social.me?.profile?.hobbies.orEmpty(), emptyList(), area = a.id)
    if (ideas.isNotEmpty()) {
        Header("Something to do here", Modifier.padding(horizontal = 16.dp))
        IdeaRow(ideas, world, clock, onIdea)
    }
    Column(Modifier.padding(horizontal = 16.dp)) {
        val spots = world.spotsIn(a.id)
        if (spots.isNotEmpty()) {
            Header("Places to meet")
            Group { spots.forEachIndexed { i, s -> Cell(s.name, subtitle = "${s.line}. ${s.best}.", divider = i < spots.lastIndex) } }
            Footer("Opening days and times change. Check before you post.")
        }
        Header("Nearby")
        ChipFlow { world.areas.filter { it.id != a.id }.sortedBy { Geo.km(a.lat, a.lng, it.lat, it.lng) }.take(5).forEach { n -> Chip(n.name, selected = false) { onArea(n.id) } } }
    }
}

/**
 * Where something is: type any name people use for it and pick the area. In a city with no map
 * it's just a field. Empty, it offers the areas you're usually around.
 */
@Composable
fun AreaField(world: World?, place: String?, typed: String, haunts: List<String>, placeholder: String, onChange: (place: String?, typed: String) -> Unit) {
    if (world == null) {
        Field(typed, { onChange(null, it) }, placeholder, maxLength = SocialLimits.PLAN_PLACE_MAX)
        return
    }
    val picked = place?.let(world::area)
    if (picked != null) {
        Group {
            Cell(picked.name, subtitle = picked.side, divider = false, leading = { GlyphIcon(Glyph.Pin, LocalLight.current, size = 20.dp) }) {
                BarButton("Change", color = LocalLight.current) { onChange(null, "") }
            }
        }
        return
    }
    Field(typed, { onChange(null, it) }, placeholder, maxLength = SocialLimits.PLAN_PLACE_MAX, trailing = { GlyphIcon(Glyph.Search, Palette.Label3, size = 18.dp) })
    val offer = if (typed.isBlank()) haunts.mapNotNull(world::area) else world.search(typed).take(6)
    if (offer.isNotEmpty()) {
        Gap(8.dp)
        ChipFlow { offer.forEach { a -> Chip(a.name, selected = false) { onChange(a.id, a.name) } } }
    } else if (typed.isNotBlank()) {
        Footer("Nothing by that name. Try a bigger place nearby.")
    }
}

/** Up to three areas you're usually around, picked on the map, by name, or from the list. */
@Composable
fun HauntsPicker(world: World, haunts: List<String>, onChange: (List<String>) -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    val full = haunts.size >= SocialLimits.HAUNTS_MAX
    fun toggle(id: String) {
        if (id in haunts) onChange(haunts - id) else if (!full) onChange(haunts + id)
        typed = ""
    }
    Box(Modifier.fillMaxWidth().height(260.dp).clip(Shapes.Card).background(groupFill).rim(Shapes.Card)) {
        CityMap(world.city, Modifier.fillMaxSize(), selected = null, mine = haunts) { toggle(it.id) }
    }
    if (haunts.isNotEmpty()) {
        Gap(12.dp)
        ChipFlow { haunts.mapNotNull(world::area).forEach { a -> Chip(a.name, selected = true) { toggle(a.id) } } }
    }
    Gap(12.dp)
    if (full) {
        Footer("Three is the most. Tap one to change it.", Modifier.padding(top = 0.dp))
        return
    }
    Field(typed, { typed = it }, "Type an area", trailing = { GlyphIcon(Glyph.Search, Palette.Label3, size = 18.dp) })
    if (typed.isNotBlank()) {
        Gap(10.dp)
        val found = world.search(typed).filter { it.id !in haunts }.take(8)
        if (found.isEmpty()) Footer("Nothing by that name. Try a bigger place nearby.") else ChipFlow { found.forEach { a -> Chip(a.name, selected = false) { toggle(a.id) } } }
    } else {
        world.sides.forEach { (side, areas) ->
            Header(side)
            ChipFlow { areas.filter { it.id !in haunts }.forEach { a -> Chip(a.name, selected = false) { toggle(a.id) } } }
        }
    }
}

// ------------------------------------------------------------------ the same train

/** "Western line, towards Churchgate". */
fun trainName(line: String, towards: Int): String = Worlds.line(line)?.let { l -> "${l.name}, towards ${l.towards.getOrNull(towards).orEmpty()}" }.orEmpty()

private fun riders(c: Commute): String {
    val others = c.people - if (c.mine) 1 else 0
    return when {
        others <= 0 -> "Just you so far"
        others == 1 -> "1 other takes it"
        else -> "$others ${if (c.mine) "others take" else "people take"} it"
    }
}

/** On the Chores board: your trains in a line, or an invitation to say which they are. */
@Composable
fun TrainCell(commutes: List<Commute>, onOpen: () -> Unit) {
    val mine = commutes.filter { it.mine }
    val best = mine.maxByOrNull { it.people }
    Group {
        Cell(
            "Same train",
            subtitle = if (best == null) "See how many here take yours" else "${Commutes.time(best.slot).label()}: ${riders(best).replaceFirstChar { it.lowercase() }}",
            leading = { GlyphIcon(Glyph.Train, Day.Sky, size = 24.dp) }, chevron = true, divider = false, onClick = onOpen,
        )
    }
}

/** Your trains: how many here take each, and adding one. Never a station, and never who. */
@Composable
fun TrainsScreen(social: SocialState, actions: SocialActions, onBack: () -> Unit, onRide: (Commute) -> Unit) {
    val insets = LocalInsets.current
    val world = Worlds[social.me?.profile?.city]
    LaunchedEffect(Unit) { actions.refreshCommutes() }
    var line by rememberSaveable { mutableStateOf<String?>(null) }
    var towards by rememberSaveable { mutableIntStateOf(0) }
    var slot by rememberSaveable { mutableIntStateOf(17) }
    val mine = social.commutes.filter { it.mine }
    val busy = social.commutes.filter { !it.mine }
    Daylit {
        Column(Modifier.fillMaxSize().daylight().padding(top = insets.top, bottom = insets.bottom)) {
            NavBar("Same train", onBack = onBack, backLabel = "Chores")
            Page {
                Text("Say which train you take. You'll see how many people here take it too, and at three, everyone on it is told.", style = Ty.subhead, color = Palette.Label2, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp))
                if (world == null) return@Page
                (mine + busy).forEach { c ->
                    Gap(8.dp)
                    Column(Modifier.fillMaxWidth().clip(Shapes.Group).background(groupFill).rim(Shapes.Group, strong = c.people >= Commutes.NEEDED).padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Dial(c.slot % 2 * 30, 30, size = 54.dp, ink = Day.Sky, print = Palette.Label4, text = Color.Transparent)
                            HGap(12.dp)
                            Column(Modifier.weight(1f)) {
                                Text("About ${Commutes.time(c.slot).label()}", style = Ty.headline, color = Palette.Label)
                                Text(trainName(c.line, c.towards), style = Ty.subhead, color = Palette.Label2)
                                Text(riders(c), style = Ty.subhead.copy(fontWeight = FontWeight.SemiBold), color = Day.Sky)
                            }
                        }
                        Gap(12.dp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Chip(if (c.mine) "I take this" else "I take this too", selected = c.mine) { actions.setCommute(CommuteInput(c.line, c.towards, c.slot, !c.mine)) }
                            if (c.mine && c.people > 1) Chip("Ride together", selected = false) { onRide(c) }
                        }
                    }
                }
                if (mine.size < Commutes.MAX) {
                    DayHeader(if (mine.isEmpty()) "Your train" else "Another train")
                    ChipFlow { world.lines.forEach { l -> Chip(l.name, line == l.id) { line = l.id; towards = 0 } } }
                    val l = line?.let(world::line)
                    if (l != null) {
                        DayHeader("Towards")
                        ChipFlow { l.towards.forEachIndexed { i, end -> Chip(end, towards == i) { towards = i } } }
                        DayHeader("About when")
                        Group {
                            Row(Modifier.padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(Commutes.time(slot).label(), style = Ty.body, color = Palette.Label, modifier = Modifier.weight(1f))
                                Stepper(slot, Commutes.SLOTS.first, Commutes.SLOTS.last, 1, "time") { slot = it }
                            }
                        }
                        Gap(18.dp)
                        Button("Add this train", Modifier.fillMaxWidth(), style = ButtonStyle.Daylight, loading = social.busy) {
                            actions.setCommute(CommuteInput(l.id, towards, slot, true))
                            line = null
                        }
                    }
                }
                Footer("We never ask which station: that's where you live and work. People see a number, not you. It lapses after ${Commutes.LASTS_DAYS} days.")
            }
        }
    }
}
