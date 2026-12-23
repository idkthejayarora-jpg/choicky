package com.choicky.core.social

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.serialization.Serializable

/*
 * A city as people live in it: which side of town, which neighbourhood, where you'd meet, what
 * the weather allows this month, and which train goes there. A city used to be one point on a
 * map, so Dwarka and Noida, 40 km apart, looked equally near to everything.
 *
 * The places themselves are in Delhi.kt and Mumbai.kt. Cities without a world still work: an
 * area there is whatever someone types.
 */

/** A neighbourhood. [also] is what else people call it, or the smaller places inside it. */
data class Area(
    val id: String,
    val name: String,
    val city: String,
    /** Which side of the city: "South", "Bandra to Andheri". */
    val side: String,
    val lat: Double,
    val lng: Double,
    /** What it's known for, in a line. */
    val line: String,
    val also: List<String> = emptyList(),
    val hobbies: List<String> = emptyList(),
)

/** Somewhere public to meet. */
data class Spot(
    val id: String,
    val name: String,
    val area: String,
    val lat: Double,
    val lng: Double,
    val outdoors: Boolean,
    /** When it's at its best. */
    val best: String,
    val line: String,
    val hobbies: List<String> = emptyList(),
)

/** A plan somebody could post, with everything filled in. */
data class Idea(
    val id: String,
    val title: String,
    val hobby: String,
    val area: String,
    val spot: String?,
    /** 1 is Monday, as in [DayOfWeek]. */
    val days: List<Int>,
    val at: String,
    val capacity: Int,
    val kind: Kind,
    /** Only in these months; null for any. */
    val months: List<Int>?,
    val note: String,
) {
    enum class Kind {
        INDOORS,
        /** Outside, at rest or walking. */
        GENTLE,
        /** Outside, out of breath. */
        EFFORT,
        /** Outside because it's raining. */
        RAIN,
    }

    val time: LocalTime get() = LocalTime.parse(at)

    /** The next time it could happen with a day's notice for people to join. */
    fun next(now: LocalDateTime): LocalDateTime {
        var day = now.toLocalDate()
        while (day.dayOfWeek.value !in days || Duration.between(now, day.atTime(time)) < NOTICE) day = day.plusDays(1)
        return day.atTime(time)
    }

    private companion object {
        val NOTICE: Duration = Duration.ofHours(20)
    }
}

/** What being outside is like at some time of year. */
enum class Outside { FINE, EARLY_OR_LATE, CHECK_AIR, RAIN }

data class Season(val name: String, val line: String, val outside: Outside)

/** A train line. [towards] are its ends, which is how people say which way they're going. */
data class TrainLine(val id: String, val name: String, val city: String, val towards: List<String>)

class World internal constructor(
    val city: String,
    val areas: List<Area>,
    val spots: List<Spot>,
    val ideas: List<Idea>,
    val lines: List<TrainLine>,
    /** Which coach or compartment is kept for women. */
    val womensCoach: String,
    private val seasonOn: (LocalDate) -> Season,
) {
    private val byId = areas.associateBy { it.id }

    fun area(id: String): Area? = byId[id]
    fun line(id: String): TrainLine? = lines.firstOrNull { it.id == id }

    /** Sides in the order they're written, each with its areas. */
    val sides: List<Pair<String, List<Area>>> = areas.groupBy { it.side }.toList()

    fun spotsIn(area: String): List<Spot> = spots.filter { it.area == area }
    fun season(on: LocalDate): Season = seasonOn(on)

    /** Areas matching what someone typed, best first: the name, then what else it's called. */
    fun search(typed: String): List<Area> {
        val q = plain(typed)
        if (q.isEmpty()) return areas
        fun rank(a: Area): Int? {
            val name = plain(a.name)
            val also = a.also.map(::plain)
            return when {
                name == q || q in also -> 0
                name.startsWith(q) -> 1
                also.any { it.startsWith(q) } -> 2
                q.length >= 3 && (name.contains(q) || also.any { it.contains(q) }) -> 3
                else -> null
            }
        }
        val hits = areas.mapNotNull { a -> rank(a)?.let { it to a } }.sortedBy { it.first }
        // The whole city, by whatever name they know it.
        if (hits.none { it.first == 0 } && Cities[city]?.also.orEmpty().any { plain(it) == q }) return areas
        return hits.map { it.second }
    }

    /** The area someone typed exactly, by any of its names; for text from before there were areas. */
    fun match(typed: String): Area? = plain(typed).let { q ->
        areas.firstOrNull { plain(it.name) == q } ?: areas.singleOrNull { a -> a.also.any { plain(it) == q } }
    }

    /**
     * Ideas that make sense this month, best for this person first: something they do, near
     * where they're around. Never a hard run in smog, or a beach match in the monsoon.
     */
    fun ideasFor(on: LocalDate, hobbies: Collection<String>, haunts: Collection<String>, area: String? = null): List<Idea> {
        val season = season(on)
        val own = hobbies.toSet()
        val stats = own.mapNotNull { Hobbies[it]?.stat }.toSet()
        val home = haunts.mapNotNull(::area)
        fun score(i: Idea): Double {
            var s = if (i.hobby in own) 3.0 else if (Hobbies[i.hobby]?.stat in stats) 1.0 else 0.0
            val at = area(i.area)
            val km = home.minOfOrNull { h -> at?.let { Geo.km(h.lat, h.lng, it.lat, it.lng) } ?: 99.0 }
            if (km != null) s += (2.0 - km / 6).coerceIn(-1.0, 2.0)
            // What only this month offers goes ahead of what's always there.
            if (i.months != null && i.months.size <= 5) s += 0.75
            return s
        }
        return ideas.filter { suits(it, on, season) && (area == null || it.area == area) }
            .sortedWith(compareByDescending<Idea> { score(it) }.thenBy { (it.id.hashCode() + on.dayOfYear / 7) and 0xff }.thenBy { it.id })
    }

    /** Whether [i] is a reasonable thing to suggest on [on]. */
    fun suits(i: Idea, on: LocalDate, season: Season = season(on)): Boolean {
        if (i.months != null && on.monthValue !in i.months) return false
        if (i.kind == Idea.Kind.INDOORS) return true
        return when (season.outside) {
            Outside.FINE -> i.kind != Idea.Kind.RAIN
            Outside.CHECK_AIR -> i.kind == Idea.Kind.GENTLE
            Outside.RAIN -> i.kind == Idea.Kind.RAIN
            Outside.EARLY_OR_LATE -> i.kind != Idea.Kind.RAIN && (i.time <= LocalTime.of(8, 30) || i.time >= LocalTime.of(17, 0))
        }
    }

    /** A word of warning for a plan like this on that day, or null. */
    fun warning(hobby: String, on: LocalDate): String? {
        if (hobby !in OUTDOORS) return null
        return when (season(on).outside) {
            Outside.CHECK_AIR -> "The air is often bad at this time of year. Check the AQI that morning, and have somewhere indoors in mind."
            Outside.RAIN -> "It's the monsoon. Say where you'll go if it pours."
            Outside.EARLY_OR_LATE -> "It gets hot. Before half past eight or after five is kinder."
            Outside.FINE -> null
        }
    }

    companion object {
        /** Hobbies that usually mean being outside. */
        private val OUTDOORS = setOf(
            "running", "cycling", "football", "cricket", "trekking", "nature_walks", "birdwatching", "food_walks", "gardening", "photography", "yoga", "stargazing", "pickleball",
        )

        internal fun plain(s: String): String = s.lowercase().filter { it.isLetterOrDigit() }
    }
}

object Worlds {
    private val delhi = World(
        "delhi_ncr", Delhi.areas, Delhi.spots, Delhi.ideas,
        listOf(
            TrainLine("dm_yellow", "Yellow Line", "delhi_ncr", listOf("Samaypur Badli", "Millennium City Centre")),
            TrainLine("dm_blue", "Blue Line", "delhi_ncr", listOf("Dwarka Sector 21", "Noida Electronic City", "Vaishali")),
            TrainLine("dm_red", "Red Line", "delhi_ncr", listOf("Rithala", "Shaheed Sthal")),
            TrainLine("dm_violet", "Violet Line", "delhi_ncr", listOf("Kashmere Gate", "Raja Nahar Singh")),
            TrainLine("dm_pink", "Pink Line", "delhi_ncr", listOf("Majlis Park", "Shiv Vihar")),
            TrainLine("dm_magenta", "Magenta Line", "delhi_ncr", listOf("Krishna Park Extension", "Botanical Garden")),
            TrainLine("dm_green", "Green Line", "delhi_ncr", listOf("Inderlok", "Brigadier Hoshiyar Singh")),
            TrainLine("dm_airport", "Airport Express", "delhi_ncr", listOf("New Delhi", "Yashobhoomi Dwarka")),
            TrainLine("rapid_ggn", "Rapid Metro, Gurugram", "delhi_ncr", listOf("Sikanderpur", "Sector 55–56")),
            TrainLine("aqua_noida", "Aqua Line, Noida", "delhi_ncr", listOf("Noida Sector 51", "Greater Noida Depot")),
        ),
        womensCoach = "The first coach is for women.",
    ) { d ->
        when {
            d.monthValue >= 11 || d.monthValue == 1 || (d.monthValue == 2 && d.dayOfMonth <= 15) ->
                Season("Winter", "The air is often bad now. Indoors is easy; for anything outside, check the AQI first and go at midday.", Outside.CHECK_AIR)
            d.monthValue <= 3 -> Season("Spring", "The best weeks of the year to be outside.", Outside.FINE)
            d.monthValue <= 6 -> Season("Summer", "Early mornings, late evenings, and air conditioning in between.", Outside.EARLY_OR_LATE)
            d.monthValue <= 8 || (d.monthValue == 9 && d.dayOfMonth <= 15) -> Season("Monsoon", "Carry an umbrella and a second plan.", Outside.RAIN)
            else -> Season("Festival season", "Evenings cool down, and everything is on.", Outside.FINE)
        }
    }

    private val mumbai = World(
        "mumbai", Mumbai.areas, Mumbai.spots, Mumbai.ideas,
        listOf(
            TrainLine("wr", "Western line", "mumbai", listOf("Churchgate", "Virar")),
            TrainLine("cr", "Central line", "mumbai", listOf("CSMT", "Kalyan")),
            TrainLine("hr", "Harbour line", "mumbai", listOf("CSMT", "Panvel")),
            TrainLine("thr", "Trans-Harbour line", "mumbai", listOf("Thane", "Vashi")),
            TrainLine("mm_1", "Metro Line 1", "mumbai", listOf("Versova", "Ghatkopar")),
            TrainLine("mm_2a", "Metro Line 2A", "mumbai", listOf("Dahisar East", "Andheri West")),
            TrainLine("mm_7", "Metro Line 7", "mumbai", listOf("Dahisar East", "Gundavali")),
            TrainLine("mm_3", "Aqua Line, Metro 3", "mumbai", listOf("Aarey JVLR", "Cuffe Parade")),
        ),
        womensCoach = "Every local has ladies' compartments.",
    ) { d ->
        when (d.monthValue) {
            in 6..9 -> Season("Monsoon", "Trains run late and plans get wet. Have an indoor one ready.", Outside.RAIN)
            10 -> Season("October heat", "Hot again for a few weeks. Evenings, mostly.", Outside.EARLY_OR_LATE)
            in 3..5 -> Season("Summer", "Early, late, or by the sea.", Outside.EARLY_OR_LATE)
            else -> Season("The good months", "Cool mornings, clear evenings. Go outside.", Outside.FINE)
        }
    }

    val all: List<World> = listOf(delhi, mumbai)
    private val byCity = all.associateBy { it.city }
    private val areas = all.flatMap { it.areas }.associateBy { it.id }

    operator fun get(city: String?): World? = byCity[city]
    fun area(id: String?): Area? = areas[id]
    fun spot(id: String?): Spot? = all.firstNotNullOfOrNull { w -> w.spots.firstOrNull { it.id == id } }
    fun line(id: String?): TrainLine? = all.firstNotNullOfOrNull { w -> w.lines.firstOrNull { it.id == id } }

    /** What the map is drawn from: water outlines, and each line's stations. Latitude, then longitude. */
    fun water(city: String): List<List<List<Pair<Double, Double>>>> = MapShapes.water[city].orEmpty().map { piece -> piece.map(::points) }
    fun track(line: String): List<Pair<Double, Double>> = MapShapes.lines[line]?.let(::points).orEmpty()

    private fun points(s: String): List<Pair<Double, Double>> = s.split(' ').map { p -> p.substringBefore(',').toInt() / 1000.0 to p.substringAfter(',').toInt() / 1000.0 }
}

// ------------------------------------------------------------------ the same train

/** A train someone takes: which line, towards which of its ends (an index into [TrainLine.towards]), and the half hour it leaves in. */
@Serializable
data class CommuteInput(val line: String, val towards: Int, /** Half hours since midnight: 17 is half past eight. */ val slot: Int, val on: Boolean)

/** A train of yours, or a busy one on your side: how many here take it, and never who, or from where. */
@Serializable
data class Commute(val line: String, val towards: Int, val slot: Int, val people: Int, val mine: Boolean)

/** Enough of you take the same train for someone to suggest riding it together. */
@Serializable
data class CommuteNews(val line: String, val towards: Int, val slot: Int)

object Commutes {
    /** With this many, everyone on it is told. */
    const val NEEDED = 3
    /** There and back, and one more. */
    const val MAX = 3
    /** Jobs change. After this it lapses unless it's said again. */
    const val LASTS_DAYS = 45L
    /** Six in the morning to ten at night, as for any chore. */
    val SLOTS = 12..43

    fun time(slot: Int): LocalTime = LocalTime.of(slot / 2, slot % 2 * 30)

    fun problem(c: CommuteInput, city: String): String? {
        val line = Worlds[city]?.line(c.line)
        return when {
            line == null -> "Pick a line in your city."
            c.towards !in line.towards.indices -> "Pick which way you're going."
            c.slot !in SLOTS -> "Pick a time between 6 am and 10 pm."
            else -> null
        }
    }
}

// ------------------------------------------------------------------ what's on, by area

/** One area now: open plans and chores this person could join, and roughly how many people are around it. */
@Serializable
data class AreaPulse(val area: String, val plans: Int = 0, val chores: Int = 0, /** Rounded down to fives, and 0 under five: never a handful of people. */ val people: Int = 0)

@Serializable
data class CityPulse(val city: String, val areas: List<AreaPulse> = emptyList())

@Serializable
data class WaitlistInput(val city: String)
