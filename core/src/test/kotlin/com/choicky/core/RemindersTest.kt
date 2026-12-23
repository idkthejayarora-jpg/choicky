package com.choicky.core

import com.choicky.core.social.PlanReminders
import com.choicky.core.social.PlanReminders.Kind
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class RemindersTest {
    private val pune = ZoneId.of("Asia/Kolkata")
    private fun t(s: String): Instant = ZonedDateTime.of(java.time.LocalDateTime.parse(s), pune).toInstant()

    @Test
    fun an_evening_plan_gets_both_reminders() {
        val r = PlanReminders.at(t("2026-12-13T19:00"), now = t("2026-12-10T12:00"), zone = pune)
        assertEquals(listOf(Kind.EVENING_BEFORE to t("2026-12-12T20:00"), Kind.SOON to t("2026-12-13T17:00")), r.map { it.kind to it.at })
    }

    @Test
    fun an_early_morning_plan_skips_the_evening_reminder() {
        // 8 pm the night before is only five hours ahead of a 1 am plan: the two-hour one does.
        val r = PlanReminders.at(t("2026-12-13T01:00"), now = t("2026-12-10T12:00"), zone = pune)
        assertEquals(listOf(Kind.SOON), r.map { it.kind })
        // 7 am still gets both: eleven hours of notice.
        assertEquals(2, PlanReminders.at(t("2026-12-13T07:00"), now = t("2026-12-10T12:00"), zone = pune).size)
    }

    @Test
    fun a_chore_gets_a_word_before_and_someone_asks_after() {
        val start = t("2026-12-13T17:30")
        val all = PlanReminders.forChore(start, 30, now = t("2026-12-13T16:00"))
        assertEquals(listOf(Kind.CHORE_SOON to t("2026-12-13T17:15"), Kind.CHORE_AFTER to t("2026-12-13T18:10")), all.map { it.kind to it.at })
        // Let in five minutes before: too late for a reminder, but someone still asks how it went.
        assertEquals(listOf(Kind.CHORE_AFTER), PlanReminders.forChore(start, 30, now = t("2026-12-13T17:25")).map { it.kind })
    }

    @Test
    fun nothing_is_set_for_times_already_gone() {
        // Joined at 9 pm for tomorrow evening: the evening reminder has passed, the two-hour one hasn't.
        assertEquals(listOf(Kind.SOON), PlanReminders.at(t("2026-12-13T19:00"), now = t("2026-12-12T21:00"), zone = pune).map { it.kind })
        // Joined an hour before: no reminder at all.
        assertEquals(emptyList(), PlanReminders.at(t("2026-12-13T19:00"), now = t("2026-12-13T18:00"), zone = pune))
        // Already started.
        assertEquals(emptyList(), PlanReminders.at(t("2026-12-13T19:00"), now = t("2026-12-13T19:30"), zone = pune))
    }
}
