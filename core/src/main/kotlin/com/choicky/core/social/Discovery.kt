package com.choicky.core.social

import kotlin.math.ln

/** What discovery needs to know about one person. Built by the server from a stored profile. */
data class Person(
    val id: String,
    val age: Int,
    val gender: Gender,
    val lookingFor: LookingFor,
    val religion: Religion?,
    val city: String,
    /** Their shared location, or their city's centre if they haven't shared one. */
    val lat: Double,
    val lng: Double,
    val hobbies: List<String>,
    val answers: List<Answer>,
    val filters: Filters,
    val lastActiveMillis: Long,
    /** The hidden credit score, 0–100; see [Credit]. */
    val credit: Double = Credit.NEUTRAL,
    /** When they joined Choicky. */
    val joinedMillis: Long = 0L,
)

/**
 * A candidate with what made them rank where they did. [shared] is rarest first; [why] is the
 * one line shown on their card, when there's something true and specific to say.
 */
data class Ranked(val person: Person, val score: Double, val km: Double, val shared: List<String>, val why: String? = null) {
    /** What they mostly have in common with the viewer: the rarest hobby they share. */
    val lead: String? get() = shared.firstOrNull()
}

/** How two people know each other through plans, weakest first. */
enum class Tie(val points: Double) {
    NONE(0.0),

    /** Both going to the same plan, which hasn't started. */
    GOING(2.0),

    /** Both were on a plan that has happened, and nobody said who came. */
    JOINED(3.0),

    /** Both say the other turned up for a chore. Fifteen minutes is less than an evening, and more than a plan nobody vouched for. */
    CHORE(5.0),

    /** Both were checked in at the same plan by people who were there. */
    MET(7.0),
}

/** Things the server knows about the pair that the profiles alone don't say. */
data class PairFacts(val likedViewer: Boolean = false, val tie: Tie = Tie.NONE)

/**
 * Who appears to whom, and in what order. Pure, so the ranking can be tested
 * and explained; the server feeds it one city's pool at a time.
 */
object Discovery {
    /**
     * Whether two people may appear to each other. Symmetric by construction:
     * same city, intents that fit (someone only after friends never sees
     * someone only dating, and the other way round), and each fits every
     * filter the other set.
     */
    fun mutual(a: Person, b: Person): Boolean {
        if (a.id == b.id || a.city != b.city) return false
        if (!intentsFit(a.lookingFor, b.lookingFor)) return false
        val km = distance(a, b)
        return accepts(a.filters, b, km) && accepts(b.filters, a, km)
    }

    fun intentsFit(a: LookingFor, b: LookingFor): Boolean =
        !(a == LookingFor.FRIENDS && b.dating) && !(b == LookingFor.FRIENDS && a.dating)

    fun accepts(f: Filters, other: Person, km: Double): Boolean =
        other.gender in f.genders &&
            other.age in f.ageMin..f.ageMax &&
            (f.maxKm == null || km <= f.maxKm) &&
            (f.lookingFor.isEmpty() || other.lookingFor in f.lookingFor) &&
            (f.religions.isEmpty() || other.religion in f.religions)

    fun distance(a: Person, b: Person): Double = Geo.km(a.lat, a.lng, b.lat, b.lng)

    /**
     * Orders a pool for [viewer]. Hobbies carry the most weight, and rarer
     * shared hobbies count for more: two people who both do pottery have more
     * in common than two who both like cafés, so each shared hobby is weighted
     * by how uncommon it is in the pool (inverse document frequency). Prompts
     * add a little when one person's answers mention a hobby the other has.
     * Someone who already liked you is lifted, so a match is never far away.
     * Having met at a plan lifts someone nearly as much, so matches grow out of
     * plans. The hidden credit score scales what you have in common, up for
     * people who turn up and more so for viewers who do too; recent activity,
     * being nearby and having just joined add smaller amounts.
     * docs/matchmaking.md walks through every term.
     */
    fun rank(viewer: Person, pool: List<Person>, nowMillis: Long, facts: (Person) -> PairFacts = { PairFacts() }): List<Ranked> {
        val visible = pool.filter { mutual(viewer, it) }
        val counts = HashMap<String, Int>()
        pool.forEach { p -> p.hobbies.distinct().forEach { counts[it] = (counts[it] ?: 0) + 1 } }
        fun rarity(h: String) = rarity(counts[h] ?: 0, pool.size)
        val mine = viewer.hobbies.toSet()
        val myStats = viewer.hobbies.mapNotNull { Hobbies[it]?.stat }.toSet()
        val reach = (viewer.filters.maxKm ?: 25).toDouble().coerceAtLeast(5.0)

        return visible.map { p ->
            val km = distance(viewer, p)
            val shared = p.hobbies.distinct().filter { it in mine }.sortedByDescending { rarity(it) }
            val f = facts(p)
            var affinity = shared.sumOf { rarity(it) }
            affinity += 0.5 * p.hobbies.mapNotNull { Hobbies[it]?.stat }.toSet().count { it in myStats }
            val named = named(p.answers, mine)
            affinity += 1.0 * minOf(2, named.size + mentions(viewer.answers, p.hobbies.toSet()))
            var score = affinity * Credit.multiplier(viewer.credit, p.credit)
            if (f.likedViewer) score += 6.0
            score += f.tie.points
            val idleHours = (nowMillis - p.lastActiveMillis) / 3_600_000.0
            score += when {
                idleHours <= 24 -> 1.5
                idleHours <= 24 * 7 -> 0.75
                else -> 0.0
            }
            score += 1.5 * (1 - km / reach).coerceAtLeast(0.0)
            // Nobody has seen a newcomer yet: a hand in their first week, or they'd sink before they start.
            val fresh = isNew(p, nowMillis)
            if (fresh) score += NEWCOMER
            Ranked(p, score, km, shared, why(shared, { counts[it] ?: 0 }, pool.size, named, fresh))
        }.sortedWith(compareByDescending<Ranked> { it.score }.thenByDescending { it.person.lastActiveMillis })
    }

    /** What sharing a hobby is worth when [with] of [pool] people list it: about 1 if everyone does, more the rarer it is. */
    fun rarity(with: Int, pool: Int): Double = ln((pool + 1.0) / (with + 1)) + 1

    /** Points for someone in their first [NEW_DAYS] days. */
    const val NEWCOMER = 1.5
    const val NEW_DAYS = 7L

    private fun isNew(p: Person, nowMillis: Long) = p.joinedMillis > 0 && nowMillis - p.joinedMillis <= NEW_DAYS * 86_400_000L

    /** Every this many cards, one is someone unlike the rest of the deck; see [deal]. */
    const val WILD_EVERY = 5

    /** What each of the last three cards costs the next one if it's about the same hobby. */
    private const val REPEAT = 1.5

    /**
     * Turns a ranking into a deck worth going through. Straight ranking deals six climbers in a
     * row to someone who climbs; it's right about each of them and dull together. So a card
     * costs a little for repeating the lead hobby of the three before it, and every
     * [WILD_EVERY]th card is the best person whose lead hobby hasn't come up at all. It only
     * reorders people who already fit both ways: nobody appears who ranking wouldn't show, and
     * someone who liked you or met you at a plan is far enough ahead to stay in front.
     */
    fun deal(ranked: List<Ranked>, size: Int): List<Ranked> {
        val left = ranked.toMutableList()
        val out = ArrayList<Ranked>(minOf(size, left.size))
        while (out.size < size && left.isNotEmpty()) {
            val seen = out.map { it.lead }.toSet()
            val wild = if ((out.size + 1) % WILD_EVERY == 0) left.firstOrNull { it.lead !in seen } else null
            val recent = out.takeLast(3).mapNotNull { it.lead }
            // [left] stays in score order, so the first of equals is the higher ranked.
            val next = wild ?: left.maxBy { r -> r.score - REPEAT * recent.count { it == r.lead } }
            out += next
            left.remove(next)
        }
        return out
    }

    /** The one line on a card. Always something true about the two of them, never a score. */
    private fun why(shared: List<String>, count: (String) -> Int, pool: Int, named: List<String>, fresh: Boolean): String? {
        fun name(id: String) = Hobbies[id]?.name?.lowercase() ?: id
        val rarest = shared.firstOrNull()
        // Everyone who does it, the viewer included.
        val both = rarest?.let { count(it) + 1 } ?: 0
        return when {
            rarest != null && pool >= 20 && both <= maxOf(4, pool / 20) ->
                if (both <= 2) "You're the only two here into ${name(rarest)}" else "You're two of $both people here into ${name(rarest)}"
            named.isNotEmpty() -> "Wrote about ${name(named.first())}, one of yours"
            shared.size >= 4 -> "${shared.size} hobbies in common"
            fresh -> "New here this week"
            else -> null
        }
    }

    /** Which of [hobbies] the answers name, like "bouldering" in "Bouldering at Equilibrium on Sundays". */
    fun named(answers: List<Answer>, hobbies: Set<String>): List<String> {
        val text = answers.joinToString(" ") { it.text.lowercase() }
        return hobbies.filter { id -> Hobbies[id]?.name?.lowercase()?.let { it in text } == true }
    }

    fun mentions(answers: List<Answer>, hobbies: Set<String>): Int = named(answers, hobbies).size
}
