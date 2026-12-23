package com.choicky.core

import com.choicky.core.social.Cities
import com.choicky.core.social.CommuteInput
import com.choicky.core.social.Commutes
import com.choicky.core.social.Geo
import com.choicky.core.social.Hobbies
import com.choicky.core.social.Idea
import com.choicky.core.social.Outside
import com.choicky.core.social.PlanCandidate
import com.choicky.core.social.PlanPicks
import com.choicky.core.social.SocialLimits
import com.choicky.core.social.Worlds
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WorldTest {
    private val delhi = Worlds["delhi_ncr"]!!
    private val mumbai = Worlds["mumbai"]!!

    @Test
    fun the_two_open_cities_are_the_two_with_a_world() {
        assertEquals(listOf("delhi_ncr", "mumbai"), Cities.open.map { it.id }.sorted())
        assertEquals(Cities.open.map { it.id }.toSet(), Worlds.all.map { it.city }.toSet())
        assertTrue(delhi.areas.size >= 55 && mumbai.areas.size >= 45)
    }

    @Test
    fun every_place_holds_together() {
        val ids = Worlds.all.flatMap { it.areas }.map { it.id }
        assertEquals(ids.size, ids.toSet().size, "an area's id is its own, across cities")
        for (w in Worlds.all) {
            val centre = Cities[w.city]!!
            for (a in w.areas) {
                assertTrue(Geo.km(centre.lat, centre.lng, a.lat, a.lng) < 45, "${a.name} is in ${centre.name}")
                assertTrue(a.line.length in 10..80 && a.hobbies.isNotEmpty(), a.name)
                a.hobbies.forEach { assertNotNull(Hobbies[it], "${a.name}: $it") }
                assertTrue(a.name.length <= SocialLimits.PLAN_PLACE_MAX)
            }
            for (s in w.spots) {
                val a = assertNotNull(w.area(s.area), s.name)
                assertTrue(Geo.km(s.lat, s.lng, a.lat, a.lng) < 6.5, "${s.name} is near ${a.name}")
                s.hobbies.forEach { assertNotNull(Hobbies[it], "${s.name}: $it") }
            }
            for (i in w.ideas) {
                assertNotNull(Hobbies[i.hobby], i.title)
                assertNotNull(w.area(i.area), i.title)
                i.spot?.let { s -> assertEquals(i.area, w.spots.single { it.id == s }.area, i.title) }
                assertTrue(i.title.length in SocialLimits.PLAN_TITLE_MIN..SocialLimits.PLAN_TITLE_MAX && i.note.length <= SocialLimits.PLAN_NOTE_MAX, i.title)
                assertTrue(i.capacity in SocialLimits.PLAN_CAPACITY_MIN..SocialLimits.PLAN_CAPACITY_MAX && i.days.all { it in 1..7 }, i.title)
            }
            assertEquals(w.ideas.size, w.ideas.map { it.id }.toSet().size)
            for (l in w.lines) {
                val stations = Worlds.track(l.id)
                assertTrue(stations.size >= 7, l.name)
                stations.zipWithNext { a, b -> assertTrue(Geo.km(a.first, a.second, b.first, b.second) < 9, "${l.name} doesn't jump") }
            }
            assertTrue(Worlds.water(w.city).sumOf { p -> p.sumOf { it.size } } in 200..1200, "enough to know the city by, and cheap to draw")
        }
    }

    @Test
    fun people_find_a_place_by_whatever_they_call_it() {
        fun first(w: com.choicky.core.social.World, q: String) = w.search(q).firstOrNull()?.name
        assertEquals("Connaught Place", first(delhi, "CP"))
        assertEquals("Hauz Khas", first(delhi, "hkv"))
        assertEquals("Safdarjung Enclave", first(delhi, "humayunpur"))
        assertEquals("Greater Kailash", first(delhi, "gk 2"))
        assertEquals("Fort", first(mumbai, "kala ghoda"))
        assertEquals("Bandra Kurla Complex", first(mumbai, "bkc"))
        assertEquals("Dadar", first(mumbai, "shivaji park"))
        assertEquals(mumbai.areas, mumbai.search("Bombay"), "the old name is understood")
        assertTrue(Worlds.all.flatMap { it.areas }.none { "bombay" in (it.name + it.line).lowercase() } && Cities["mumbai"]!!.name == "Mumbai", "and never said")
        assertTrue(delhi.search("zzz").isEmpty())
        assertEquals("juhu", mumbai.match(" Juhu ")?.id)
        assertNull(mumbai.match("somewhere near juhu"), "a guess would put a plan in the wrong place")
    }

    @Test
    fun suggestions_know_what_month_it_is() {
        val january = LocalDate.of(2027, 1, 9)
        val july = LocalDate.of(2027, 7, 10)
        assertEquals(Outside.CHECK_AIR, delhi.season(january).outside)
        assertEquals(Outside.FINE, delhi.season(LocalDate.of(2027, 2, 16)).outside)
        assertEquals(Outside.RAIN, mumbai.season(july).outside)
        // Nobody is sent running in Delhi's winter air, however much they love it.
        val runner = delhi.ideasFor(january, listOf("running", "cycling", "cricket"), listOf("lodhi"))
        assertTrue(runner.size >= 12 && runner.none { it.kind == Idea.Kind.EFFORT })
        assertTrue(mumbai.ideasFor(january, listOf("running"), emptyList()).any { it.kind == Idea.Kind.EFFORT }, "Mumbai's January is another matter")
        val monsoon = mumbai.ideasFor(july, listOf("cricket"), emptyList())
        assertTrue(monsoon.any { it.id == "m_rain" } && monsoon.none { it.id in setOf("m_cricket", "m_football", "m_kanheri") })
        assertTrue(mumbai.ideasFor(january, emptyList(), emptyList()).none { it.id == "m_rain" })
        for (w in Worlds.all) for (m in 1..12) assertTrue(w.ideasFor(LocalDate.of(2027, m, 12), emptyList(), emptyList()).size >= 10, "something to do in ${w.city} in month $m")
        assertNotNull(delhi.warning("running", january))
        assertNull(delhi.warning("theatre", january))
    }

    @Test
    fun what_you_do_and_where_you_are_come_first() {
        val day = LocalDate.of(2027, 1, 9)
        assertEquals("m_prithvi", mumbai.ideasFor(day, listOf("theatre"), listOf("juhu")).first().id)
        val dadar = mumbai.ideasFor(day, listOf("theatre"), listOf("dadar"))
        assertEquals("m_natak", dadar.first().id, "the same love of theatre, a different side of town")
        assertTrue(delhi.ideasFor(day, emptyList(), emptyList(), area = "cr_park").all { it.area == "cr_park" })
    }

    @Test
    fun an_idea_lands_on_its_day_with_time_to_join() {
        val adda = delhi.ideas.single { it.id == "d_adda" }
        val friday = LocalDateTime.of(2027, 1, 8, 12, 0)
        assertEquals(LocalDateTime.of(2027, 1, 10, 18, 0), adda.next(friday))
        val saturdayNight = LocalDateTime.of(2027, 1, 9, 23, 30)
        assertEquals(LocalDateTime.of(2027, 1, 17, 18, 0), adda.next(saturdayNight), "under a day's notice, so next week")
        for (w in Worlds.all) for (i in w.ideas) assertTrue(i.next(friday).dayOfWeek in i.days.map { DayOfWeek.of(it) })
    }

    @Test
    fun a_plan_across_the_city_needs_to_be_worth_it() {
        val at = 0L
        fun plan(id: String, km: Double?, hobby: String = "books") = PlanCandidate(id, hobby, 48 * 3_600_000L, 6, 3, km = km)
        val hobbies = setOf("books")
        assertTrue(PlanPicks.score(plan("near", 2.0), hobbies, at) > PlanPicks.score(plan("far", 25.0), hobbies, at))
        assertTrue(PlanPicks.score(plan("mine", 25.0), hobbies, at) > PlanPicks.score(plan("not", 1.0, "chess"), hobbies, at), "but doing what you love still wins")
        assertEquals("Close to you", PlanPicks.why(plan("near", 2.0), hobbies))
    }

    @Test
    fun a_commute_is_a_real_train_at_a_real_hour() {
        fun p(line: String = "wr", towards: Int = 0, slot: Int = 17, city: String = "mumbai") = Commutes.problem(CommuteInput(line, towards, slot, true), city)
        assertNull(p())
        assertNotNull(p(line = "dm_yellow"), "not in Mumbai")
        assertNotNull(p(towards = 2))
        assertNotNull(p(slot = 4))
        assertEquals("08:30", Commutes.time(17).toString())
    }
}
