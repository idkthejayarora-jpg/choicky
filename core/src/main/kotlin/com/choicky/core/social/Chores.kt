package com.choicky.core.social

import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.serialization.Serializable

/*
 * Chores: company for the small gaps in a day. A coffee while you wait, a market run, a queue.
 * Underneath, a chore is a small, short plan (it lives in the same table, so it has the same
 * chat, hidden place, blocking and removal). What differs is who may come: nobody joins a
 * chore. They ask, and whoever posted it looks at who they are and says yes.
 */

/** What you're doing anyway. [a] is how it reads in a sentence. */
@Serializable
enum class ChoreKind(val label: String, val a: String, val line: String) {
    CAFE("Café wait", "a café wait", "A coffee while you wait"),
    MARKET("Market run", "a market run", "Groceries go quicker with two"),
    REPAIR("Repair wait", "a repair wait", "While the phone or the bike gets fixed"),
    QUEUE("Queue", "a queue", "Bank, passport, parcel"),
    LAUNDRY("Laundry", "a laundry wait", "One spin cycle"),
    WALK("Walk", "a walk", "With a dog or without"),
    RIDE("Train ride", "a train ride", "The same train, together"),
    OTHER("Something else", "an errand", "Say what it is"),
}

@Serializable
data class ChoreInput(
    val kind: ChoreKind,
    val startsAt: String,
    val minutes: Int,
    /** Everyone who can see the chore sees this. */
    val area: String,
    /** Only people let in see this. */
    val venue: String,
    val note: String = "",
    /** You included. */
    val capacity: Int = 2,
    val audience: Audience = Audience.EVERYONE,
    /** Roughly where it is, when the phone is there now. Rounded to about a kilometre. */
    val location: LocationInput? = null,
    /** The [Area] it's in, where the city has a map. It says how far it is, so [location] isn't needed. */
    val place: String? = null,
    /** For a [ChoreKind.RIDE]: the train. */
    val line: String? = null,
    val towards: Int = 0,
)

/** Where someone stands with a chore. */
@Serializable
enum class ChoreStatus {
    /** They could ask to come. */
    OPEN,
    /** They've asked, and it's not been answered. */
    ASKED,
    /** They're going. */
    IN,
    /** It's theirs. */
    HOSTING,
    /** Full, or the answer was no. Which of the two is never said. */
    SORTED,
}

@Serializable
data class Chore(
    val id: String,
    val kind: ChoreKind,
    val startsAt: String,
    val minutes: Int,
    val area: String,
    val note: String = "",
    val capacity: Int,
    val going: Int,
    val audience: Audience = Audience.EVERYONE,
    val host: PersonRef,
    val status: ChoreStatus,
    /** For whoever posted it and people they let in. */
    val venue: String? = null,
    /** Whole kilometres from where you live or last were to the place, when both are known. Never to a person. */
    val km: Int? = null,
    /** Hobbies you share with whoever posted it, rarest first. */
    val shared: List<String> = emptyList(),
    /** One true reason it might suit you. */
    val why: String? = null,
    /** The one that fits you best, when there are enough to choose from. */
    val pick: Boolean = false,
    /** For whoever posted it: people waiting for an answer. */
    val asking: Int = 0,
    val cancelled: Boolean = false,
    /** It has started, and you can say how it went. */
    val afterOpen: Boolean = false,
    /** You've said how it went. */
    val answered: Boolean = false,
    val place: String? = null,
)

/** [open] in the order they suit you; [mine] are yours and the ones you're in or have asked about, soonest first. */
@Serializable
data class ChoreBoard(val open: List<Chore> = emptyList(), val mine: List<Chore> = emptyList())

@Serializable
data class ChoreRequest(val who: PublicProfile, val note: String, val at: String)

@Serializable
data class ChoreDetail(
    val chore: Chore,
    /** Who's going, for people who are. */
    val people: List<PersonRef> = emptyList(),
    /** Who's asking, for whoever posted it. */
    val requests: List<ChoreRequest> = emptyList(),
    /** Someone you blocked was let in too. */
    val blockedGoing: Boolean = false,
)

@Serializable
data class ChoreAsk(val note: String = "")

@Serializable
data class ChoreAnswer(val user: String, val yes: Boolean)

/**
 * How it went: who [came], and who you'd do it [again] with. Nobody is told what you said about
 * them. If two people both say again, they match.
 */
@Serializable
data class ChoreAfter(val came: List<String>, val again: List<String> = emptyList())

@Serializable
data class ChoreAfterReply(val matches: List<MatchSummary> = emptyList())

/** One open chore as ordering sees it, for one viewer. */
data class ChoreCandidate(
    val id: String,
    val startsAtMillis: Long,
    /** To the place; null when either end isn't known. */
    val km: Double?,
    val minutes: Int = 15,
    /** Hobbies shared with whoever posted it, rarest first, and what they're worth together ([Discovery.rarity]). */
    val shared: List<String> = emptyList(),
    val affinity: Double = 0.0,
    val tie: Tie = Tie.NONE,
    val matched: Boolean = false,
    /** Where they met, when [tie] says they did. */
    val metAt: String? = null,
    val hostCredit: Double = Credit.NEUTRAL,
    val hostNew: Boolean = false,
)

data class ChoreFit(val id: String, val score: Double, val why: String?, val pick: Boolean = false)

object Chores {
    val LENGTHS = listOf(15, 30, 45, 60)
    const val CAPACITY_MIN = 2
    const val CAPACITY_MAX = 4
    const val NOTE_MAX = 140

    /** Long enough for someone to be told, ask, be looked at and get there. */
    val LEAD: Duration = Duration.ofMinutes(20)
    val EARLIEST: LocalTime = LocalTime.of(6, 0)
    val LATEST: LocalTime = LocalTime.of(22, 0)

    /** Nobody asks everyone, and nobody posts all day. */
    const val OPEN_REQUESTS = 3
    const val OPEN_CHORES = 2

    /** How long after the start you can say how it went. */
    const val AFTER_HOURS = 72L

    /**
     * Not turning up costs nothing the first time someone says so, since it's one person's word.
     * It counts from the second different person within this many days.
     */
    const val STOOD_UP_DAYS = 60L
    const val STOOD_UP_PEOPLE = 2

    /** With fewer than this there's nothing to choose between, so none is lifted out. */
    const val MIN_TO_PICK = 3

    /** Below this, the best of them still isn't a particularly good fit, and isn't called one. */
    const val WORTH_PICKING = 3.0

    /** How far [minutes] of company is worth going, in km: about 2 for a quarter of an hour, 6 for an hour. */
    fun reach(minutes: Int): Double = 1 + minutes / 12.0

    /**
     * What a chore is worth to someone. The same signals Discover uses, weighed for fifteen
     * minutes instead of an evening. Nobody crosses a city for a coffee, so being near counts
     * most, for how long it is, and being out of [reach] counts against it; then soon; then
     * having something to talk about.
     */
    fun score(c: ChoreCandidate, nowMillis: Long): Double {
        val hours = (c.startsAtMillis - nowMillis) / 3_600_000.0
        var s = if (c.km == null) 1.0 else (4 * (1 - c.km / reach(c.minutes))).coerceIn(-2.0, 4.0)
        s += when {
            hours <= 3 -> 2.0
            hours <= 12 -> 1.0
            else -> 0.5
        }
        s += minOf(3.0, 0.5 * c.affinity)
        s += when {
            c.tie == Tie.MET || c.tie == Tie.CHORE -> 2.0
            c.matched -> 2.0
            else -> 0.0
        }
        s += Credit.lean(c.hostCredit)
        if (c.hostNew) s += 0.75
        return s
    }

    /** The strongest true thing to say. Unlike a plan's, it can name: whoever posted a chore is on it. */
    fun why(c: ChoreCandidate, nowMillis: Long): String? {
        val lead = c.shared.firstOrNull()?.let { Hobbies[it]?.name?.lowercase() }
        val minutes = (c.startsAtMillis - nowMillis) / 60_000
        return when {
            (c.tie == Tie.MET || c.tie == Tie.CHORE) && c.metAt != null -> "You met at ${c.metAt}"
            c.matched -> "You've matched"
            c.shared.size >= 3 -> "${c.shared.size} hobbies in common"
            lead != null -> "You're both into $lead"
            c.km != null && c.km < 1.5 -> "Close to you"
            minutes in 0..90 -> "Starts in $minutes minutes"
            c.hostNew -> "New here this week"
            else -> null
        }
    }

    /** Best fit first, with the very best marked when there's a real choice, it's a real fit, and it's in [reach]. */
    fun order(open: List<ChoreCandidate>, nowMillis: Long): List<ChoreFit> {
        val fits = open.map { it to ChoreFit(it.id, score(it, nowMillis), why(it, nowMillis)) }
            .sortedWith(compareByDescending<Pair<ChoreCandidate, ChoreFit>> { it.second.score }.thenBy { it.first.startsAtMillis }.thenBy { it.first.id })
        return fits.mapIndexed { i, (c, f) ->
            f.copy(pick = i == 0 && fits.size >= MIN_TO_PICK && f.score >= WORTH_PICKING && (c.km == null || c.km <= reach(c.minutes)))
        }
    }

    private const val DAY = 24 * 60
    private val open = EARLIEST.hour * 60
    /** The last start that leaves room for the shortest chore. */
    private val shut = LATEST.hour * 60 - 15

    /**
     * Where posting starts: the next quarter hour with time for people to see it, or ten
     * tomorrow morning when today's gone. In minutes from today's midnight, so tomorrow is
     * past 1440.
     */
    fun firstStart(now: LocalTime): Int {
        val next = (now.hour * 60 + now.minute + 45 + 14) / 15 * 15
        return when {
            next < open -> open + 60
            next > shut -> DAY + 10 * 60
            else -> next
        }
    }

    /** One step from [at] to [to], over the night in one go: ten in the evening is followed by six in the morning. Never before [first]. */
    fun step(at: Int, to: Int, first: Int): Int = when {
        first > shut -> to.coerceIn(DAY + open, DAY + shut)
        to in (shut + 1) until DAY + open -> if (to > at) DAY + open else shut
        else -> to.coerceIn(first, DAY + shut)
    }

    private val PRIVATE = Regex(
        """\b(my|our|your|his|her|a friend'?s)\s+(own\s+)?(place|home|house|flat|room|pg|apartment|terrace|car|hostel)\b|\bhotel\s+room\b|\boyo\b|\b(flat|apartment|room)\s*(no\.?|number|#)?\s*\d+\b""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * Whether a place reads like somebody's home or a room. It catches people who hadn't thought
     * about it, not people determined to get round it: that's what reporting is for.
     */
    fun soundsPrivate(text: String): Boolean = PRIVATE.containsMatchIn(text)
}

/** What's wrong with a chore, in words for whoever is posting it. Empty means it can go up. */
fun ChoreInput.problems(now: Instant, zone: ZoneId): List<String> = buildList {
    val start = runCatching { Instant.parse(startsAt) }.getOrNull()
    if (minutes !in Chores.LENGTHS) add("Pick how long: ${Chores.LENGTHS.joinToString(", ")} minutes.")
    if (start == null) add("Pick a time.") else {
        val local = start.atZone(zone)
        val end = local.plusMinutes(minutes.toLong())
        when {
            start.isBefore(now.plus(Chores.LEAD)) -> add("Give people at least ${Chores.LEAD.toMinutes()} minutes to see it.")
            local.toLocalDate().isAfter(now.atZone(zone).toLocalDate().plusDays(1)) -> add("Chores are for today or tomorrow. For later, host a plan.")
            local.toLocalTime() < Chores.EARLIEST || end.toLocalTime() > Chores.LATEST || end.toLocalDate() != local.toLocalDate() ->
                add("Chores run between 6 am and 10 pm.")
        }
    }
    if (area.isBlank() || area.length > SocialLimits.PLAN_PLACE_MAX) add("Add the area, like a neighbourhood.")
    if (venue.isBlank() || venue.length > SocialLimits.PLAN_PLACE_MAX) add("Add the place. Only people you say yes to see it.")
    if (listOf(area, venue, note).any(Chores::soundsPrivate)) add("Pick somewhere public: a café, a shop, a park. Not a home or a room.")
    if (note.length > Chores.NOTE_MAX) add("Keep the note under ${Chores.NOTE_MAX} characters.")
    if (kind == ChoreKind.RIDE && line == null) add("Pick the train.")
    if (kind == ChoreKind.OTHER && note.isBlank()) add("Say what the errand is.")
    if (capacity !in Chores.CAPACITY_MIN..Chores.CAPACITY_MAX) add("Chores are for ${Chores.CAPACITY_MIN} to ${Chores.CAPACITY_MAX} people.")
}
