package com.choicky.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
import com.choicky.app.ui.components.LocalInsets
import com.choicky.app.ui.components.LocalLight
import com.choicky.app.ui.components.NavBar
import com.choicky.app.ui.components.Note
import com.choicky.app.ui.components.Page
import com.choicky.app.ui.components.Pick
import com.choicky.app.ui.components.Shapes
import com.choicky.app.ui.components.Switch
import com.choicky.app.ui.components.TimeDial
import com.choicky.app.ui.components.clockLabel
import com.choicky.app.ui.components.daylight
import com.choicky.app.ui.components.groupFill
import com.choicky.app.ui.components.pressable
import com.choicky.app.ui.components.tap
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
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull

/*
 * The city: its map, what each part of it is known for, what's on there, and something to do
 * there this month. And the pieces other screens use to say where something is.
 */

/** "Sunday, 10:30 am", or "Sun 17 Jan, 10:30 am" once it's more than a week off. */
private fun ideaTime(at: LocalDateTime, today: LocalDate): String {
    val day = if (ChronoUnit.DAYS.between(today, at.toLocalDate()) < 7) at.format(DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)) else at.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH))
    return "$day, ${clockLabel(at.hour * 60 + at.minute)}"
}

private fun on(p: AreaPulse?): String = listOfNotNull(
    p?.plans?.takeIf { it > 0 }?.let { if (it == 1) "1 plan" else "$it plans" },
    p?.chores?.takeIf { it > 0 }?.let { if (it == 1) "1 chore" else "$it chores" },
).joinToString(", ")

/** The way into the map from Plans: the city, lit where things are on. */
@Composable
fun CityCard(world: World, social: SocialState, onOpen: () -> Unit) {
    val pulse = remember(social.pulse) { social.pulse?.areas.orEmpty().associateBy { it.area } }
    Column(Modifier.fillMaxWidth().clip(Shapes.Card).background(groupFill).pressable(haptic = true, onClick = onOpen)) {
        CityMap(world.city, Modifier.fillMaxWidth().height(150.dp), near = social.me?.input?.haunts?.firstOrNull() ?: world.areas.maxBy { pulse[it.id]?.people ?: 0 }.id, mine = social.me?.input?.haunts.orEmpty(), pulse = pulse, credit = false)
        Cell(cityName(world.city), value = "Open the map", chevron = true, divider = false)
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
        Gap(insets.top)
        NavBar(cityName(world.city), onBack = { if (area != null) chosen = null else onBack() }, backLabel = if (area != null) "the whole city" else "Plans")
        CityMap(world.city, Modifier.fillMaxWidth().weight(0.44f), selected = chosen, mine = haunts, pulse = pulse) { chosen = if (chosen == it.id) null else it.id }
        // Its own scroll for each place, so a new one starts at the top.
        key(area?.id) {
            val a = area
            Page(Modifier.weight(0.6f)) {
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
    val found = if (typed.isBlank()) emptyList() else world.search(typed).take(8)
    Gap(14.dp)
    Field(typed, onTyped, "Find an area, like ${if (world.city == "mumbai") "Dadar or BKC" else "Saket or CP"}", trailing = { GlyphIcon(Glyph.Search, Palette.Label3, size = 18.dp) })
    if (typed.isNotBlank()) {
        Gap(12.dp)
        if (found.isEmpty()) Footer("Nothing by that name. Try a bigger place nearby.", Modifier.padding(top = 0.dp))
        else Group { found.forEachIndexed { i, a -> AreaCell(a, pulse[a.id], a.id in haunts, i < found.lastIndex) { onArea(a.id) } } }
        return
    }
    if (season.outside != Outside.FINE) {
        Gap(18.dp)
        Note(season.line)
    }
    val busy = remember(pulse) { pulse.values.filter { it.plans + it.chores > 0 }.sortedByDescending { it.plans * 2 + it.chores }.mapNotNull { world.area(it.area) }.take(5) }
    if (busy.isNotEmpty()) {
        Gap(18.dp)
        Group { busy.forEachIndexed { i, a -> AreaCell(a, pulse[a.id], a.id in haunts, i < busy.lastIndex) { onArea(a.id) } } }
    }
    val ideas = remember(world, clock.date, haunts) { world.ideasFor(clock.date, social.me?.profile?.hobbies.orEmpty(), haunts).take(4) }
    Header("To host this month")
    IdeaList(ideas, world, clock, onIdea)
    Header("Every area")
    // The same places as the map, for anyone who'd rather read, or have it read to them.
    Group {
        world.sides.forEachIndexed { i, (side, areas) ->
            Pick(side, "${areas.size}", areas, { it.id in haunts }, { it.name }, divider = i < world.sides.size - 1, detail = { it.line }) { onArea(it.id) }
        }
    }
    Footer("The glow is people around, from five up, never who. Map data © OpenStreetMap contributors.")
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
    Gap(16.dp)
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
        Gap(16.dp)
        Group {
            plans.forEachIndexed { i, plan -> Cell(plan.title, subtitle = planTime(plan.startsAt), value = "${plan.going}/${plan.capacity}", chevron = true, divider = i < plans.lastIndex || chores.isNotEmpty(), onClick = { onPlan(plan.id) }) }
            chores.forEachIndexed { i, c ->
                Cell(c.kind.label, subtitle = choreTime(c.startsAt, c.minutes, clock), chevron = true, divider = i < chores.lastIndex, leading = { GlyphIcon(c.kind.glyph, Day.Sky, size = 22.dp) }, onClick = { onChore(c.id) })
            }
        }
    } else if ((p?.people ?: 0) > 0) {
        Gap(14.dp)
        Text("Nothing on here yet, but there are people around. Somebody goes first.", style = Ty.subhead, color = Palette.Label2)
    }
    val ideas = remember(a.id, clock.date) { world.ideasFor(clock.date, social.me?.profile?.hobbies.orEmpty(), emptyList(), area = a.id) }
    if (ideas.isNotEmpty()) {
        Header("To host here")
        IdeaList(ideas, world, clock, onIdea)
    }
    val spots = world.spotsIn(a.id)
    if (spots.isNotEmpty()) {
        Header("Places to meet")
        Group { spots.forEachIndexed { i, s -> Cell(s.name, subtitle = "${s.line}. ${s.best}.", divider = i < spots.lastIndex) } }
        Footer("Opening days and times change. Check before you post.")
    }
    Header("Nearby")
    val near = remember(a.id) { world.areas.filter { it.id != a.id }.sortedBy { Geo.km(a.lat, a.lng, it.lat, it.lng) }.take(4) }
    Group { near.forEachIndexed { i, n -> Cell(n.name, subtitle = n.line, chevron = true, divider = i < near.lastIndex, onClick = { onArea(n.id) }) } }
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
        Gap(10.dp)
        if (typed.isBlank()) ChipFlow { offer.forEach { a -> Chip(a.name, selected = false) { onChange(a.id, a.name) } } }
        else Group { offer.forEachIndexed { i, a -> Cell(a.name, subtitle = a.side, divider = i < offer.lastIndex, onClick = { onChange(a.id, a.name) }) } }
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
    CityMap(world.city, Modifier.fillMaxWidth().height(280.dp).clip(Shapes.Card).background(groupFill), selected = null, mine = haunts) { toggle(it.id) }
    Gap(12.dp)
    if (haunts.isNotEmpty()) {
        ChipFlow { haunts.mapNotNull(world::area).forEach { a -> Chip(a.name, selected = true) { toggle(a.id) } } }
        Gap(12.dp)
    }
    if (full) {
        Footer("Three is the most. Tap one to change it.", Modifier.padding(top = 0.dp))
        return
    }
    Field(typed, { typed = it }, "Type an area", trailing = { GlyphIcon(Glyph.Search, Palette.Label3, size = 18.dp) })
    Gap(10.dp)
    if (typed.isNotBlank()) {
        val found = world.search(typed).filter { it.id !in haunts }.take(6)
        if (found.isEmpty()) Footer("Nothing by that name. Try a bigger place nearby.", Modifier.padding(top = 0.dp))
        else Group { found.forEachIndexed { i, a -> Cell(a.name, subtitle = a.side, divider = i < found.lastIndex, onClick = { toggle(a.id) }) } }
    } else Group {
        world.sides.forEachIndexed { i, (side, areas) ->
            Pick(side, areas.filter { it.id in haunts }.joinToString { it.name }, areas, { it.id in haunts }, { it.name }, several = true, divider = i < world.sides.size - 1) { toggle(it.id) }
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
            subtitle = if (best == null) "See how many here take yours" else "${clockLabel(best.slot * 30)}: ${riders(best).replaceFirstChar { it.lowercase() }}",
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
    val all = mine + social.commutes.filter { !it.mine }
    Daylit {
        Column(Modifier.fillMaxSize().daylight().padding(top = insets.top, bottom = insets.bottom)) {
            NavBar("Same train", onBack = onBack, backLabel = "Chores")
            Page(Modifier.weight(1f)) {
                Text("Say which train you take. At three people, everyone on it is told.", style = Ty.callout, color = Palette.Label2, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp))
                if (world == null) return@Page
                if (all.isNotEmpty()) {
                    Gap(6.dp)
                    Group { all.forEachIndexed { i, c -> TrainRow(c, i < all.lastIndex, onRide = { onRide(c) }) { actions.setCommute(CommuteInput(c.line, c.towards, c.slot, !c.mine)) } } }
                }
                if (mine.size < Commutes.MAX) {
                    if (all.isNotEmpty()) Header("Add one") else Gap(8.dp)
                    val l = line?.let(world::line)
                    Group {
                        Pick("Train", l?.name ?: "Choose", world.lines, { it.id == line }, { it.name }, divider = l != null) { line = it.id; towards = 0 }
                        if (l != null) Pick("Towards", l.towards[towards.coerceIn(l.towards.indices)], l.towards.indices.toList(), { it == towards }, { l.towards[it] }, divider = false) { towards = it }
                    }
                    if (l != null) {
                        Gap(18.dp)
                        TimeDial(slot * 30, step = 30, from = Commutes.SLOTS.first * 30, to = Commutes.SLOTS.last * 30) { slot = it / 30 }
                        Gap(18.dp)
                        Button("Add the ${clockLabel(slot * 30)}", Modifier.fillMaxWidth(), style = ButtonStyle.Daylight, loading = social.busy) {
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

/** Plans nobody has put on yet, with everything filled in: one tap from being yours. */
@Composable
fun IdeaList(ideas: List<Idea>, world: World, clock: Clock, onUse: (Idea) -> Unit) {
    val checkAir = world.season(clock.date).outside == Outside.CHECK_AIR
    Group {
        ideas.forEachIndexed { i, idea ->
            val place = Worlds.spot(idea.spot)?.name ?: world.area(idea.area)?.name.orEmpty()
            Column(Modifier.fillMaxWidth().tap(role = Role.Button) { onUse(idea) }) {
                Row(Modifier.padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(idea.title, style = Ty.headline, color = Palette.Label)
                        Text("${ideaTime(idea.next(clock.dateTime), clock.date)} · $place", style = Ty.subhead, color = Palette.Label2)
                        if (idea.kind == Idea.Kind.GENTLE && checkAir) Text("Outside, so check the AQI", style = Ty.subhead, color = Palette.Orange)
                    }
                    HGap(12.dp)
                    Text("Host", style = Ty.headline, color = Palette.Accent)
                }
                if (i < ideas.lastIndex) Divider(inset = 16.dp)
            }
        }
    }
}

/** One train: when, which and how many, and whether you take it. Yours can be ridden together. */
@Composable
private fun TrainRow(c: Commute, divider: Boolean, onRide: () -> Unit, onToggle: () -> Unit) {
    Column {
        Row(Modifier.padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(clockLabel(c.slot * 30), style = Ty.title2.copy(fontFeatureSettings = "tnum"), color = Palette.Label)
                Text(trainName(c.line, c.towards), style = Ty.subhead, color = Palette.Label2)
                Text(riders(c), style = Ty.subhead, color = Day.Sky)
                if (c.mine && c.people > 1) Text("Ride together", style = Ty.headline, color = Palette.Label, modifier = Modifier.tap(role = Role.Button, onClick = onRide).padding(top = 10.dp, bottom = 4.dp, end = 24.dp))
            }
            HGap(12.dp)
            Switch(c.mine, { onToggle() }, label = "I take the ${clockLabel(c.slot * 30)}, ${trainName(c.line, c.towards)}")
        }
        if (divider) Divider(inset = 16.dp)
    }
}
