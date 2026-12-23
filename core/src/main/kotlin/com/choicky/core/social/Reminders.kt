package com.choicky.core.social

import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/**
 * When to remind someone about a plan they're going to: the evening before, at 8 pm, and two
 * hours before it starts. The evening one is left out when it would land under six hours before
 * the plan (an early-morning plan, say), where the two-hour one is enough; and nothing is set
 * for a time that has already passed.
 *
 * A chore is minutes, not an evening: a word a quarter of an hour before, and one ten minutes
 * after it ends, asking whether it went all right. Someone always asks.
 */
object PlanReminders {
    enum class Kind { EVENING_BEFORE, SOON, CHORE_SOON, CHORE_AFTER }

    data class Reminder(val kind: Kind, val at: Instant)

    val SOON_BEFORE: Duration = Duration.ofHours(2)
    private val EVENING: LocalTime = LocalTime.of(20, 0)
    private val EVENING_MIN_LEAD: Duration = Duration.ofHours(6)

    val CHORE_BEFORE: Duration = Duration.ofMinutes(15)
    val CHORE_ASK: Duration = Duration.ofMinutes(10)

    fun forChore(start: Instant, minutes: Int, now: Instant): List<Reminder> = listOf(
        Reminder(Kind.CHORE_SOON, start.minus(CHORE_BEFORE)),
        Reminder(Kind.CHORE_AFTER, start.plus(Duration.ofMinutes(minutes.toLong())).plus(CHORE_ASK)),
    ).filter { it.at.isAfter(now) }

    fun at(start: Instant, now: Instant, zone: ZoneId): List<Reminder> = buildList {
        if (!start.isAfter(now)) return@buildList
        val evening = start.atZone(zone).toLocalDate().minusDays(1).atTime(EVENING).atZone(zone).toInstant()
        if (evening.isAfter(now) && !Duration.between(evening, start).minus(EVENING_MIN_LEAD).isNegative) {
            add(Reminder(Kind.EVENING_BEFORE, evening))
        }
        val soon = start.minus(SOON_BEFORE)
        if (soon.isAfter(now)) add(Reminder(Kind.SOON, soon))
    }
}
