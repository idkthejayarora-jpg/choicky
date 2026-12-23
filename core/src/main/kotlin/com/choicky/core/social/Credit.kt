package com.choicky.core.social

import kotlin.math.pow
import kotlin.math.tanh

/**
 * The hidden credit score: how reliably someone turns up. Nobody sees the
 * number, its owner included. It only reorders Discover, and it moves only
 * on things people do, never on looks, likes received or who they are:
 *
 * - verified attendance, hosting, and matching with someone met at a plan raise it;
 * - not turning up, leaving or cancelling late, and being reported by someone
 *   they actually met lower it.
 *
 * Every event fades with a 60-day half-life, and the sum is squashed into
 * 0–100 with 50 as everyone's neutral start, so a newcomer is never behind
 * and nobody can bank points for ever. docs/matchmaking.md explains each number.
 */
object Credit {
    const val NEUTRAL = 50.0
    const val HALF_LIFE_DAYS = 60.0

    /** Raw points at which the score reaches 76 (tanh(1) of the way from 50 to 100). */
    const val SCALE = 120.0

    const val ATTENDED = 10.0
    const val HOSTED = 12.0
    const val PLAN_MATCH = 8.0
    const val NO_SHOW = -15.0
    const val LATE_LEAVE = -5.0
    const val LATE_CANCEL = -10.0
    const val REPORTED = -8.0

    /** Not turning up for a chore, from the second different person who says so; see [Chores.STOOD_UP_PEOPLE]. */
    const val STOOD_UP = -8.0

    /** Caps per rolling 7 days, so nobody can farm credit by stacking plans. */
    const val ATTENDED_PER_WEEK = 3
    const val HOSTED_PER_WEEK = 2
    const val PLAN_MATCHES_PER_WEEK = 2

    /** Leaving a plan this close to its start counts as a late leave. */
    const val LATE_LEAVE_HOURS = 2L

    /** A host cancelling this close to the start, with people going, counts as a late cancel. */
    const val LATE_CANCEL_HOURS = 24L

    /** How long after a plan starts its members can say who came. */
    const val CHECK_IN_HOURS = 72L

    /** How far credit can scale shared interests either way, before the assortative boost. */
    const val RANK_SPREAD = 0.25

    /** How much an event still counts after [ageDays]. */
    fun decay(ageDays: Double): Double = 0.5.pow(ageDays.coerceAtLeast(0.0) / HALF_LIFE_DAYS)

    /** 0–100 from the decayed sum of points. */
    fun score(raw: Double): Double = NEUTRAL + 50.0 * tanh(raw / SCALE)

    /** −1 to 1: below or above a newcomer. */
    fun lean(score: Double): Double = ((score - NEUTRAL) / 50.0).coerceIn(-1.0, 1.0)

    /**
     * What a candidate's credit multiplies their shared interests by in
     * [viewer]'s deck: from 0.5 to 1.5, 1 for anyone at the neutral start.
     * The swing doubles for viewers with high credit themselves, so people
     * who show up are matched with people who show up. A multiplier rather
     * than a bonus: credit reorders people you have something in common
     * with, and can't lift someone you have nothing in common with.
     */
    fun multiplier(viewer: Double, candidate: Double): Double =
        1.0 + RANK_SPREAD * lean(candidate) * (1.0 + lean(viewer).coerceAtLeast(0.0))

    /** Small groups count for less: three verified people is the least that counts, five or more counts fully. */
    fun groupWeight(verified: Int): Double = when {
        verified < 3 -> 0.0
        verified == 3 -> 0.5
        verified == 4 -> 0.75
        else -> 1.0
    }

    /** Distinct people met at plans in 60 days for full credit; see [breadth]. */
    const val BREADTH_FULL = 10

    /**
     * Full credit for a group of people you hadn't been to a plan with in the
     * last 60 days, half for a group you all had. Regulars still earn; a ring
     * of friends vouching for each other every week earns less.
     */
    fun novelty(others: Int, metBefore: Int): Double =
        if (others <= 0) 0.0 else 0.5 + 0.5 * (others - metBefore.coerceIn(0, others)).toDouble() / others

    /**
     * How wide a circle someone has met at plans: [distinct] people verified
     * alongside them over the last 60 days, this plan included, out of
     * [BREADTH_FULL]. A closed group of k people never gets past (k − 1) / 10,
     * however often it meets, so a ring of accounts vouching for each other
     * stays near the middle. A real closed friend group looks the same and
     * plateaus too: the credit is for meeting new people.
     */
    fun breadth(distinct: Int): Double = (distinct.toDouble() / BREADTH_FULL).coerceIn(0.0, 1.0)
}

/** Who came to a plan, worked out from members' check-ins. */
object Attendance {
    /** Vouches someone needs from other members: one in a plan of up to three, two in bigger ones. */
    fun needed(members: Int): Int = if (members <= 3) 1 else 2

    /**
     * @property verified members seen by enough other verified members.
     * @property seenBy how many verified members vouched for each member.
     * @property voters verified members who said who came.
     */
    data class Outcome(val verified: Set<String>, val seenBy: Map<String, Int>, val voters: Int)

    /**
     * [vouches] are (voter, subject) pairs from the check-in list. Starts by
     * trusting every member's check-in, then keeps dropping the vouches of
     * anyone who isn't verified themselves until nothing changes, so someone
     * who didn't turn up can't vouch a friend in. Self-vouches and
     * non-members are ignored.
     */
    fun settle(members: Set<String>, vouches: Collection<Pair<String, String>>): Outcome {
        val k = needed(members.size)
        val valid = vouches.filter { (v, s) -> v != s && v in members && s in members }.distinct()
        var trusted = members
        while (true) {
            val seen = valid.filter { it.first in trusted }.groupingBy { it.second }.eachCount()
            val next = members.filter { (seen[it] ?: 0) >= k }.toSet()
            if (next == trusted) {
                return Outcome(next, seen, valid.map { it.first }.filter { it in next }.toSet().size)
            }
            trusted = next
        }
    }
}
