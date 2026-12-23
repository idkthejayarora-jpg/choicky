package com.choicky.core

import com.choicky.core.social.Audience
import com.choicky.core.social.ChoreCandidate
import com.choicky.core.social.ChoreInput
import com.choicky.core.social.ChoreKind
import com.choicky.core.social.Chores
import com.choicky.core.social.Discovery
import com.choicky.core.social.Tie
import com.choicky.core.social.problems
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChoresTest {
    private val pune = ZoneId.of("Asia/Kolkata")
    /** Half past two in the afternoon in Pune. */
    private val now = Instant.parse("2026-12-23T09:00:00Z")
    private val ok = ChoreInput(ChoreKind.CAFE, "2026-12-23T12:00:00Z", 30, "FC Road", "Vaishali, by the door")

    private fun wrong(c: ChoreInput) = c.problems(now, pune)

    @Test
    fun a_chore_is_short_soon_and_in_the_daytime() {
        assertTrue(wrong(ok).isEmpty())
        assertTrue(wrong(ok.copy(startsAt = "2026-12-23T09:10:00Z")).single().contains("20 minutes"))
        assertTrue(wrong(ok.copy(startsAt = "2026-12-25T06:00:00Z")).single().contains("host a plan"))
        assertTrue(wrong(ok.copy(startsAt = "2026-12-24T06:00:00Z")).isEmpty(), "tomorrow is fine")
        // 9:45 pm in Pune: a quarter of an hour is over by ten, half an hour isn't.
        assertTrue(wrong(ok.copy(startsAt = "2026-12-23T16:15:00Z", minutes = 15)).isEmpty())
        assertTrue(wrong(ok.copy(startsAt = "2026-12-23T16:15:00Z", minutes = 30)).single().contains("10 pm"))
        assertTrue(wrong(ok.copy(startsAt = "2026-12-24T00:00:00Z")).single().contains("6 am"), "half past five in the morning")
        assertFalse(wrong(ok.copy(minutes = 20)).isEmpty())
        assertFalse(wrong(ok.copy(capacity = 5)).isEmpty())
        assertFalse(wrong(ok.copy(kind = ChoreKind.OTHER)).isEmpty(), "something else needs saying what")
        assertTrue(wrong(ok.copy(audience = Audience.KNOWN)).isEmpty())
    }

    @Test
    fun homes_and_rooms_are_turned_away_and_ordinary_places_arent() {
        for (place in listOf("My place", "my flat, 2nd floor", "At our home", "Flat 302, Sai Residency", "Hotel room at the Grand", "OYO near the station", "a friend's house", "Room no. 12"))
            assertTrue(Chores.soundsPrivate(place), place)
        for (place in listOf("Vaishali, by the door", "The House Cafe", "Home Centre, ground floor", "Flat White Coffee", "Roomali Rolls", "Hotel Shreyas, the restaurant", "Car service, Baner", "Laundry Place"))
            assertFalse(Chores.soundsPrivate(place), place)
        assertTrue(wrong(ok.copy(note = "then back to my place")).single().contains("public"))
    }

    private val at = now.toEpochMilli()
    private fun chore(id: String, inHours: Double = 2.0, km: Double? = 1.0) = ChoreCandidate(id, at + (inHours * 3_600_000).toLong(), km)

    @Test
    fun near_beats_soon_and_something_to_talk_about_breaks_the_tie() {
        fun order(vararg c: ChoreCandidate) = Chores.order(c.toList(), at).map { it.id }
        assertEquals(listOf("near", "far"), order(chore("far", inHours = 1.0, km = 6.0), chore("near", inHours = 5.0, km = 0.5)))
        assertEquals(listOf("soon", "later"), order(chore("later", inHours = 20.0), chore("soon")))
        val climber = chore("climber").copy(shared = listOf("bouldering"), affinity = 3.5)
        assertEquals(listOf("climber", "stranger"), order(chore("stranger"), climber))
        assertEquals(listOf("met", "climber"), order(climber, chore("met").copy(tie = Tie.MET, metAt = "Thursday bouldering")))
        // Sharing everything doesn't make up for being across the city.
        assertEquals(listOf("stranger", "soulmate"), order(chore("soulmate", km = 9.0).copy(shared = listOf("a", "b"), affinity = 4.0), chore("stranger", km = 0.2)))
        // Someone who turns up comes before someone who doesn't, all else equal.
        assertEquals(listOf("reliable", "flaky"), order(chore("flaky").copy(hostCredit = 35.0), chore("reliable").copy(hostCredit = 90.0)))
    }

    @Test
    fun one_is_picked_only_when_theres_a_choice_and_it_really_fits() {
        assertTrue(Chores.order(listOf(chore("a"), chore("b")), at).none { it.pick })
        assertEquals(listOf(true, false, false), Chores.order(listOf(chore("a"), chore("b"), chore("c")), at).map { it.pick })
        val poor = listOf("a", "b", "c").map { chore(it, inHours = 20.0, km = 8.0) }
        assertTrue(Chores.order(poor, at).none { it.pick }, "the best of a bad lot isn't a fit")
        assertTrue(Chores.order(emptyList(), at).isEmpty())
    }

    @Test
    fun choosing_a_time_skips_the_night_and_never_goes_back() {
        fun first(h: Int, m: Int) = Chores.firstStart(LocalTime.of(h, m))
        val day = 24 * 60
        assertEquals(17 * 60 + 30, first(16, 40))
        assertEquals(7 * 60, first(3, 0), "up early")
        assertEquals(21 * 60 + 45, first(21, 0))
        assertEquals(day + 600, first(21, 5), "too late today")
        assertEquals(day + 600, first(23, 59))
        val evening = 21 * 60 + 45
        assertEquals(day + 360, Chores.step(evening, evening + 15, first(16, 40)))
        assertEquals(evening, Chores.step(day + 360, day + 345, first(16, 40)))
        assertEquals(first(16, 40), Chores.step(first(16, 40), first(16, 40) - 15, first(16, 40)))
        assertEquals(day + 360, Chores.step(day + 360, day + 345, first(23, 0)), "today is gone, so there's no going back to it")
        assertEquals(day + evening, Chores.step(day + evening, day + evening + 15, first(9, 0)), "nor on to the day after")
    }

    @Test
    fun how_far_is_worth_it_depends_on_how_long() {
        assertTrue(Chores.reach(15) < 2.5 && Chores.reach(60) == 6.0)
        val quarter = chore("quarter", km = 4.0)
        val hour = chore("hour", km = 4.0).copy(minutes = 60)
        assertEquals(listOf("hour", "quarter"), Chores.order(listOf(quarter, hour), at).map { it.id })
        // Everything in common, an hour away, across the city: listed, but nobody is told it fits.
        val far = chore("far", inHours = 1.0, km = 9.0).copy(shared = listOf("pottery", "chess", "books"), affinity = 9.0, tie = Tie.MET, metAt = "a plan")
        val fits = Chores.order(listOf(far, chore("b", 20.0, 8.0), chore("c", 20.0, 8.0)), at)
        assertEquals("far", fits.first().id)
        assertTrue(fits.none { it.pick })
        // Nobody said where it is: that isn't held against it, or for it.
        assertEquals(listOf("near", "unknown", "far"), Chores.order(listOf(chore("far", km = 6.0), chore("unknown", km = null), chore("near", km = 0.5)), at).map { it.id })
    }

    @Test
    fun reasons_are_true_and_the_strongest_comes_first() {
        val c = chore("a", km = 1.0)
        assertEquals("Close to you", Chores.why(c, at))
        assertEquals("You're both into pottery", Chores.why(c.copy(shared = listOf("pottery", "books")), at))
        assertEquals("3 hobbies in common", Chores.why(c.copy(shared = listOf("pottery", "books", "chess")), at))
        assertEquals("You've matched", Chores.why(c.copy(matched = true, shared = listOf("pottery")), at))
        assertEquals("You met at Thursday bouldering", Chores.why(c.copy(tie = Tie.MET, metAt = "Thursday bouldering", matched = true), at))
        assertEquals("Starts in 45 minutes", Chores.why(chore("a", inHours = 0.75, km = null), at))
        assertNull(Chores.why(chore("a", inHours = 8.0, km = 5.0), at))
    }

    @Test
    fun meeting_over_a_chore_counts_in_discover_but_less_than_an_evening() {
        assertTrue(Tie.JOINED < Tie.CHORE && Tie.CHORE < Tie.MET)
        assertTrue(Tie.JOINED.points < Tie.CHORE.points && Tie.CHORE.points < Tie.MET.points)
        assertEquals(1.0, Discovery.rarity(10, 10), 1e-9, "everyone does it")
        assertTrue(Discovery.rarity(2, 400) > Discovery.rarity(200, 400))
    }
}
