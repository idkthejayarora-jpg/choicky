package com.choicky.core.social

import kotlin.math.abs

/**
 * One open plan as ranking sees it, for one viewer. Who is going is only shown to people who
 * join, so the viewer's own people are counts here and are never named in a reason.
 */
data class PlanCandidate(
    val id: String,
    val hobby: String,
    val startsAtMillis: Long,
    val capacity: Int,
    /** Everyone on it, the host included. */
    val going: Int,
    /** People going whom the viewer has been at a plan with. */
    val met: Int = 0,
    /** People going whom the viewer has matched with. */
    val matched: Int = 0,
    val hostName: String = "",
    val hostCredit: Double = Credit.NEUTRAL,
    /** The host has never hosted a plan that happened. */
    val hostFirst: Boolean = false,
    /** From where the viewer is usually around to the plan's area; null when either isn't known. */
    val km: Double? = null,
) {
    val left: Int get() = capacity - going
}

/** How well a plan suits someone, and the one line that says why (null when there's nothing worth saying). */
data class PlanFit(val id: String, val score: Double, val why: String?, val pick: Boolean = false)

/**
 * Which open plans to put in front of someone. The full list stays in date order, because
 * that's how people read a week; this only chooses up to [PICKS] to lift above it, and gives
 * each plan a true, specific reason where there is one. docs/matchmaking.md explains the numbers.
 */
object PlanPicks {
    const val PICKS = 3

    /** With fewer open plans than this the whole list fits on a screen, so nothing is lifted out of it. */
    const val MIN_OPEN = 4

    /** Below this a plan has nothing particular to do with you, and isn't picked. */
    const val WORTH_PICKING = 3.0

    private const val HOUR = 3_600_000.0

    fun score(p: PlanCandidate, hobbies: Set<String>, nowMillis: Long): Double {
        val stats = hobbies.mapNotNull { Hobbies[it]?.stat }.toSet()
        var s = when {
            p.hobby in hobbies -> 4.0
            Hobbies[p.hobby]?.stat in stats -> 1.5
            else -> 0.0
        }
        // Knowing someone there is the best predictor of actually going.
        s += 3.0 * minOf(2, p.met) + 2.5 * minOf(2, p.matched)
        // A plan becomes a group at three: help the ones that are nearly there, and the last places.
        if (p.going == 2 && p.left > 0) s += 1.0
        if (p.left in 1..2 && p.going >= 3) s += 0.75
        // A host nobody joins doesn't host twice, so first plans get a hand.
        if (p.hostFirst) s += 0.75
        s += Credit.lean(p.hostCredit)
        // An evening is worth a ride, but these are cities where the ride can be the evening.
        if (p.km != null) s += (1.5 * (1 - p.km / 10)).coerceIn(-1.5, 1.5)
        // Near enough to picture, far enough to arrange: best around two days out.
        val days = (p.startsAtMillis - nowMillis) / HOUR / 24
        s += (1.5 - 0.25 * abs(days - 2)).coerceAtLeast(0.0)
        return s
    }

    /** The strongest true thing to say about a plan, or null. */
    fun why(p: PlanCandidate, hobbies: Set<String>): String? {
        val name = Hobbies[p.hobby]?.name?.lowercase()
        return when {
            p.left <= 0 -> null
            p.met > 0 -> if (p.met == 1) "Someone you've met is going" else "People you've met are going"
            p.matched > 0 -> if (p.matched == 1) "One of your matches is going" else "Some of your matches are going"
            p.left == 1 -> "One place left"
            p.going == 2 -> "One more makes it a group"
            p.hostFirst && p.hostName.isNotBlank() -> "${p.hostName}'s first plan"
            p.km != null && p.km < 3 -> "Close to you"
            p.hobby in hobbies && name != null -> "You're into $name"
            else -> null
        }
    }

    /** Every plan's fit, with up to [PICKS] marked: the best ones, each a different hobby where possible. */
    fun choose(open: List<PlanCandidate>, hobbies: Collection<String>, nowMillis: Long): Map<String, PlanFit> {
        val mine = hobbies.toSet()
        val fits = open.associate { it.id to PlanFit(it.id, score(it, mine, nowMillis), why(it, mine)) }
        if (open.size < MIN_OPEN) return fits
        val worth = open.filter { it.left > 0 && fits.getValue(it.id).score >= WORTH_PICKING }
            .sortedWith(compareByDescending<PlanCandidate> { fits.getValue(it.id).score }.thenBy { it.startsAtMillis }.thenBy { it.id })
        val firstOfEach = worth.distinctBy { it.hobby }
        val picked = (firstOfEach + (worth - firstOfEach.toSet())).take(PICKS).map { it.id }.toSet()
        return fits.mapValues { (id, f) -> if (id in picked) f.copy(pick = true) else f }
    }
}

/**
 * Sparks: plans that don't exist yet. Hosting is the scarce thing in a young city, and it's
 * scary to post a plan nobody joins. So for a hobby several people share and nobody is hosting,
 * people say "I'm in" first; at [NEEDED] the group exists, everyone in is told, and whoever is
 * keenest picks a time and place knowing people will come.
 */
object Sparks {
    /** The smallest group: also the smallest that earns credit. */
    const val NEEDED = 3

    /** "I'm in" means soon. After this it lapses. */
    const val LASTS_DAYS = 14L

    /** How many are shown at once. */
    const val SHOWN = 3

    /** One hobby in a city: [people] who list it and were around lately, and how many said they're in. */
    data class Local(val hobby: String, val people: Int, val interested: Int, val mine: Boolean)

    /**
     * What to show someone with [hobbies]. [covered] hobbies already have a plan they could
     * join, so they're left out. Hobbies that aren't theirs appear only once others are in.
     */
    fun choose(locals: List<Local>, hobbies: Collection<String>, covered: Set<String>): List<Spark> {
        val own = hobbies.toSet()
        return locals.asSequence()
            .filter { it.hobby !in covered && Hobbies[it.hobby] != null }
            .filter { it.mine || (it.hobby in own && it.people >= NEEDED) || it.interested >= NEEDED - 1 }
            .sortedWith(
                compareByDescending<Local> { it.mine && it.interested >= NEEDED }
                    .thenByDescending { it.mine }
                    .thenByDescending { it.interested }
                    .thenByDescending { it.hobby in own }
                    .thenByDescending { it.people }
                    .thenBy { it.hobby },
            )
            .take(SHOWN)
            .map { Spark(it.hobby, it.people, it.interested, it.mine, ready = it.interested >= NEEDED) }
            .toList()
    }
}
