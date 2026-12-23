package com.choicky.server

import com.choicky.core.social.ChoreBoard
import com.choicky.core.social.ChoreDetail
import com.choicky.core.social.ChoreInput
import com.choicky.core.social.ChoreKind
import com.choicky.core.social.CityPulse
import com.choicky.core.social.Commute
import com.choicky.core.social.CommuteInput
import com.choicky.core.social.CommuteNews
import com.choicky.core.social.Gender
import com.choicky.core.social.Me
import com.choicky.core.social.PlanDetail
import com.choicky.core.social.PlanSummary
import com.choicky.core.social.ProfileInput
import com.choicky.core.social.Updates
import com.choicky.core.social.UserRef
import com.choicky.core.social.Audience
import com.choicky.core.social.WaitlistInput
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Opening in Delhi and Mumbai: who can join, how far things are, and who takes the same train. */
class CityTest : ServerHarness() {
    private fun here(name: String, vararg haunts: String, city: String = "mumbai", gender: Gender = Gender.WOMAN, hobbies: List<String> = listOf("books", "chess", "theatre")): ProfileInput =
        profile(name, city = city, gender = gender, hobbies = hobbies).copy(haunts = haunts.toList())

    private suspend fun HttpClient.person(name: String, vararg haunts: String, city: String = "mumbai", gender: Gender = Gender.WOMAN) =
        user("${name.lowercase()}@example.com", here(name, *haunts, city = city, gender = gender), showMe = Gender.entries)

    private suspend fun HttpClient.me(token: String): Me = get("/api/me") { bearerAuth(token) }.body()
    private suspend fun HttpClient.host(token: String, title: String, place: String?, area: String = "x", inHours: Long = 30, audience: Audience = Audience.EVERYONE): HttpResponse =
        post("/api/plans") { bearerAuth(token); json(plan(title = title, inHours = inHours).copy(place = place, area = area, audience = audience)) }
    private suspend fun HttpClient.plans(token: String): List<PlanSummary> = get("/api/plans") { bearerAuth(token) }.body()
    private suspend fun HttpClient.ride(token: String, line: String = "wr", towards: Int = 0, slot: Int = 17, on: Boolean = true): HttpResponse =
        put("/api/commutes") { bearerAuth(token); json(CommuteInput(line, towards, slot, on)) }

    // ------------------------------------------------------------ which cities

    @Test
    fun a_closed_city_has_a_waiting_list_and_nobody_already_there_is_moved() {
        // Someone who joined in Pune before the launch moved to Delhi and Mumbai.
        run { c -> c.person("Asha", city = "pune") }
        val launch = services(config(open = setOf("delhi_ncr", "mumbai")), clock.view())
        run(launch) { c ->
            val asha = c.post("/api/auth/signin") { json(com.choicky.core.social.SignIn("asha@example.com", "bouldering at 7")) }.body<com.choicky.core.social.AuthReply>().token
            assertEquals(HttpStatusCode.OK, c.put("/api/me/profile") { bearerAuth(asha); json(here("Asha R", city = "pune").copy(lookingFor = null)) }.status, "she can still edit her profile")

            val new = c.signUp("new@example.com").token
            assertEquals(listOf("mumbai", "delhi_ncr"), c.me(new).openCities)
            assertEquals("city_closed", c.put("/api/me/profile") { bearerAuth(new); json(here("Newt", city = "pune").copy(lookingFor = null)) }.error().error)
            assertEquals("pune", c.put("/api/me/waitlist") { bearerAuth(new); json(WaitlistInput("pune")) }.body<Me>().waitingFor)
            assertEquals("city_open", c.put("/api/me/waitlist") { bearerAuth(new); json(WaitlistInput("mumbai")) }.error().error)
            assertTrue("\"waiting\":[{\"label\":\"Pune\",\"n\":1}]" in c.get("/api/admin/breakdowns") { bearerAuth(ADMIN) }.bodyAsText())
            // She moves to Mumbai instead, and stops waiting.
            assertEquals(HttpStatusCode.OK, c.put("/api/me/profile") { bearerAuth(new); json(here("Newt", "juhu").copy(lookingFor = null)) }.status)
            assertNull(c.me(new).waitingFor)
        }
        launch.db?.close()
    }

    @Test
    fun people_waiting_are_told_once_when_their_city_opens() = run { c ->
        // Before the launch only Pune, Delhi and Mumbai are open in these stories; two people want Jaipur, one Kochi.
        for ((name, city) in listOf("a" to "jaipur", "b" to "jaipur", "c" to "kochi")) {
            val token = c.signUp("$name@example.com").token
            c.put("/api/me/waitlist") { bearerAuth(token); json(WaitlistInput(city)) }
        }
        val out = mutableListOf<Pair<String, String>>()
        val post = Mailer { to, subject, _ -> out += to to subject }
        assertEquals(0, services.social!!.tellWaiting(post), "not open yet")
        val later = services(config(open = setOf("mumbai", "jaipur")), clock.view())
        assertEquals(2, later.social!!.tellWaiting(post))
        assertEquals(0, later.social!!.tellWaiting(post), "once means once")
        assertEquals(listOf("a@example.com" to "Choicky is open in Jaipur", "b@example.com" to "Choicky is open in Jaipur"), out.sortedBy { it.first })
        later.db?.close()
    }

    // ------------------------------------------------------------ how far

    @Test
    fun plans_are_measured_from_where_youre_usually_around() = run { c ->
        val (host, _) = c.person("Hana", "colaba")
        val (juhu, _) = c.person("Juhi", "juhu")
        val (both, _) = c.person("Bela", "thane", "dadar")
        val (nowhere, _) = c.person("Nina")
        val made = c.host(host, "Natak", "dadar").body<PlanDetail>().plan
        assertEquals("dadar" to "Dadar", made.place to made.area, "called what the map calls it")
        assertEquals(9, c.plans(juhu).single().km)
        assertEquals(0, c.plans(both).single().km, "from whichever of her areas is nearest")
        assertNull(c.plans(nowhere).single().km, "nobody guesses where she is")
        assertEquals("invalid_area", c.host(host, "Lost", "hauz_khas").error().error, "that's in Delhi")
        // An app from before there were areas types it.
        assertEquals("juhu", c.host(host, "By hand", null, area = " juhu ").body<PlanDetail>().plan.place)
        assertNull(c.host(host, "Somewhere", null, area = "near the big tree").body<PlanDetail>().plan.place)
    }

    @Test
    fun your_areas_are_yours_alone() = run { c ->
        val (asha, ashaId) = c.person("Asha", "juhu", "bkc")
        val (ben, _) = c.person("Ben", "dadar", gender = Gender.MAN)
        assertEquals(listOf("juhu", "bkc"), c.me(asha).input?.haunts)
        for (path in listOf("/api/people/$ashaId", "/api/discover")) {
            val seen = c.get(path) { bearerAuth(ben) }.bodyAsText()
            assertTrue("Asha" in seen)
            for (word in listOf("juhu", "Juhu", "bkc", "haunts")) assertFalse(word in seen, "$word, at $path")
            assertTrue("\"distanceKm\":9" in seen, "only how far, in whole kilometres")
        }
    }

    @Test
    fun an_older_app_leaves_your_areas_alone_and_another_city_clears_them() = run { c ->
        val (asha, _) = c.person("Asha", "juhu", "bkc")
        suspend fun save(p: ProfileInput) = c.put("/api/me/profile") { bearerAuth(asha); json(p) }
        save(here("Asha").copy(haunts = null))
        assertEquals(listOf("juhu", "bkc"), c.me(asha).input?.haunts)
        save(here("Asha", city = "delhi_ncr").copy(haunts = null))
        assertEquals(emptyList(), c.me(asha).input?.haunts)
        assertEquals("invalid_profile", save(here("Asha", "juhu", city = "delhi_ncr")).error().error)
        assertEquals("invalid_profile", save(here("Asha", "cp", "saket", "gk", "lodhi", city = "delhi_ncr")).error().error)
    }

    @Test
    fun a_chore_in_an_area_says_how_far_without_anyones_location() = run { c ->
        val (asha, _) = c.person("Asha", "bandra")
        val (ben, _) = c.person("Ben", "khar", gender = Gender.MAN)
        val at = clock.now.plus(Duration.ofHours(3)).toString()
        c.post("/api/chores") { bearerAuth(asha); json(ChoreInput(ChoreKind.CAFE, at, 15, "Bandra West", "Yoga House", place = "bandra")) }
        val slip = c.get("/api/chores") { bearerAuth(ben) }.body<ChoreBoard>().open.single()
        assertEquals(2, slip.km)
        assertEquals("bandra", slip.place)
    }

    // ------------------------------------------------------------ the map

    @Test
    fun the_map_counts_what_you_could_join_and_never_a_handful_of_people() = run { c ->
        val (asha, _) = c.person("Asha", "juhu")
        val (ben, _) = c.person("Ben", "juhu", gender = Gender.MAN)
        suspend fun pulse(token: String) = c.get("/api/city") { bearerAuth(token) }.body<CityPulse>()
        repeat(2) { c.person("P$it", "juhu") }
        assertTrue(pulse(ben).areas.isEmpty(), "four people are four people someone could work out")
        repeat(3) { c.person("Q$it", "juhu") }
        assertEquals(5, pulse(ben).areas.single { it.area == "juhu" }.people, "seven, said as five or more")
        c.host(asha, "Open", "dadar")
        c.host(asha, "Women", "dadar", audience = Audience.WOMEN, inHours = 40)
        assertEquals(1, pulse(ben).areas.single { it.area == "dadar" }.plans, "only what he could join")
        assertTrue(pulse(asha).areas.none { it.plans > 0 }, "her own aren't news to her")
    }

    // ------------------------------------------------------------ the same train

    @Test
    fun three_on_the_same_train_are_told_and_never_who() = run { c ->
        val asha = c.person("Asha")
        val ben = c.person("Ben", gender = Gender.MAN)
        val dia = c.person("Dia")
        val from = clock.now
        c.ride(asha.first)
        clock.now = clock.now.plusSeconds(60)
        assertEquals(listOf(Commute("wr", 0, 17, 2, true)), c.ride(ben.first).body<List<Commute>>())
        c.ride(ben.first, towards = 1)
        suspend fun news(t: String) = c.get("/api/updates?since=$from") { bearerAuth(t) }.body<Updates>().commutes
        assertTrue(news(asha.first).isEmpty(), "two isn't enough")
        clock.now = clock.now.plusSeconds(60)
        val seen = c.ride(dia.first).bodyAsText()
        assertTrue("\"people\":3" in seen)
        for (who in listOf("Asha", "Ben", asha.second, ben.second)) assertFalse(who in seen)
        assertEquals(listOf(CommuteNews("wr", 0, 17)), news(asha.first))
        assertTrue(news(dia.first).isEmpty(), "she made it three, and is looking at it")

        // A block takes each off the other's count.
        c.post("/api/blocks") { bearerAuth(asha.first); json(UserRef(ben.second)) }
        assertEquals(2, c.get("/api/commutes") { bearerAuth(asha.first) }.body<List<Commute>>().single().people)
        // It lapses, because jobs change.
        clock.now = clock.now.plus(Duration.ofDays(46))
        assertTrue(c.get("/api/commutes") { bearerAuth(asha.first) }.body<List<Commute>>().isEmpty())
    }

    @Test
    fun a_busy_train_is_shown_to_people_it_might_suit_and_three_is_the_most_anyone_takes() = run { c ->
        val riders = listOf("Asha", "Bela", "Cara").map { c.person(it) }
        riders.forEach { c.ride(it.first, line = "mm_1") }
        val (dia, _) = c.person("Dia")
        assertEquals(listOf(Commute("mm_1", 0, 17, 3, false)), c.get("/api/commutes") { bearerAuth(dia) }.body<List<Commute>>())
        listOf(14, 15, 16).forEach { c.ride(dia, slot = it) }
        assertEquals("too_many_commutes", c.ride(dia, slot = 18).error().error)
        c.ride(dia, slot = 14, on = false)
        assertEquals(HttpStatusCode.OK, c.ride(dia, slot = 18).status)
        assertEquals("invalid_commute", c.ride(dia, line = "dm_yellow").error().error)
        assertTrue(c.get("/api/commutes") { bearerAuth(c.person("Del", city = "delhi_ncr").first) }.body<List<Commute>>().isEmpty())
    }

    @Test
    fun riding_together_is_a_chore_with_the_platform_kept_back() = run { c ->
        val (asha, _) = c.person("Asha", "borivali")
        val (ben, _) = c.person("Ben", "borivali", gender = Gender.MAN)
        val ride = ChoreInput(ChoreKind.RIDE, clock.now.plus(Duration.ofHours(3)).toString(), 45, "Western line", "Borivali, platform 6, under the clock", line = "wr", towards = 0)
        val id = c.post("/api/chores") { bearerAuth(asha); json(ride) }.body<ChoreDetail>().chore.id
        val slip = c.get("/api/chores") { bearerAuth(ben) }.body<ChoreBoard>().open.single()
        assertEquals("Western line, towards Churchgate", slip.area)
        assertNull(slip.km, "a train isn't in one place")
        assertFalse("platform" in c.get("/api/chores/$id") { bearerAuth(ben) }.bodyAsText())
        assertEquals("invalid_chore", c.post("/api/chores") { bearerAuth(asha); json(ride.copy(line = "dm_red")) }.error().error)
        assertEquals("invalid_chore", c.post("/api/chores") { bearerAuth(asha); json(ride.copy(line = null)) }.error().error)
    }

    // ------------------------------------------------------------ is it working

    @Test
    fun each_city_answers_for_itself() = run { c ->
        c.person("Asha", "juhu")
        c.person("Ben", "dadar", gender = Gender.MAN)
        val (dev, _) = c.person("Dev", "saket", city = "delhi_ncr", gender = Gender.MAN)
        c.host(dev, "Adda", "cr_park", inHours = 2)
        services.db!!.tx { update("UPDATE users SET created_at = ?, last_active = ?", clock.now, clock.now) }
        clock.now = clock.now.plus(Duration.ofHours(4))
        suspend fun gates(city: String) = c.get("/api/admin/gates?city=$city") { bearerAuth(ADMIN) }.body<AdminGates>()
        assertEquals(listOf(3, 2, 1), listOf("", "mumbai", "delhi_ncr").map { gates(it).activePeople })
        assertEquals(listOf(1, 0, 1), listOf("", "mumbai", "delhi_ncr").map { gates(it).plansHeld })
        assertEquals(listOf(0.5, 0.0), listOf("mumbai", "delhi_ncr").map { gates(it).womenOfNewProfiles })
        assertEquals(HttpStatusCode.BadRequest, c.get("/api/admin/gates?city=x' OR '1'='1") { bearerAuth(ADMIN) }.status)
    }
}
