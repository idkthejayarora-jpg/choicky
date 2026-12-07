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
)

/** A candidate with what made them rank where they did. */
data class Ranked(val person: Person, val score: Double, val km: Double, val shared: List<String>)

/** How two people know each other through plans, weakest first. */
enum class Tie(val points: Double) {
    NONE(0.0),

    /** Both going to the same plan, which hasn't started. */
    GOING(2.0),

    /** Both were on a plan that has happened, and nobody said who came. */
    JOINED(3.0),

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
     * people who turn up and more so for viewers who do too; recent activity
     * and being nearby add smaller amounts.
     * docs/matchmaking.md walks through every term.
     */
    fun rank(viewer: Person, pool: List<Person>, nowMillis: Long, facts: (Person) -> PairFacts = { PairFacts() }): List<Ranked> {
        val visible = pool.filter { mutual(viewer, it) }
        val counts = HashMap<String, Int>()
        pool.forEach { p -> p.hobbies.distinct().forEach { counts[it] = (counts[it] ?: 0) + 1 } }
        val n = pool.size.toDouble()
        fun rarity(h: String) = ln((n + 1) / ((counts[h] ?: 0) + 1)) + 1
        val mine = viewer.hobbies.toSet()
        val myStats = viewer.hobbies.mapNotNull { Hobbies[it]?.stat }.toSet()
        val reach = (viewer.filters.maxKm ?: 25).toDouble().coerceAtLeast(5.0)

        return visible.map { p ->
            val km = distance(viewer, p)
            val shared = p.hobbies.filter { it in mine }
            val f = facts(p)
            var affinity = shared.sumOf { rarity(it) }
            affinity += 0.5 * p.hobbies.mapNotNull { Hobbies[it]?.stat }.toSet().count { it in myStats }
            affinity += 1.0 * minOf(2, mentions(p.answers, mine) + mentions(viewer.answers, p.hobbies.toSet()))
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
            Ranked(p, score, km, shared)
        }.sortedWith(compareByDescending<Ranked> { it.score }.thenByDescending { it.person.lastActiveMillis })
    }

    /** How many of [hobbies] the answers name, like "bouldering" in "Bouldering at Equilibrium on Sundays". */
    fun mentions(answers: List<Answer>, hobbies: Set<String>): Int {
        val text = answers.joinToString(" ") { it.text.lowercase() }
        return hobbies.count { id -> Hobbies[id]?.name?.lowercase()?.let { it in text } == true }
    }
}
