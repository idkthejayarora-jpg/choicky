package com.choicky.server

import com.choicky.core.social.Audience
import com.choicky.core.social.Gender
import com.choicky.core.social.MessageInput
import com.choicky.core.social.Passport
import com.choicky.core.social.PlanDetail
import com.choicky.core.social.PlanMessage
import com.choicky.core.social.PlanMessageInput
import com.choicky.core.social.PlanSummary
import com.choicky.core.social.PublicProfile
import com.choicky.core.social.SocialLimits
import com.choicky.core.social.Spark
import com.choicky.core.social.SparkInput
import com.choicky.core.social.Sparks
import com.choicky.core.social.Updates
import com.choicky.core.social.UserRef
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Sparks, picks, the plan's group chat, taking back a pass, second chances and the passport. */
class FunTest : ServerHarness() {
    private suspend fun HttpClient.sparks(token: String): List<Spark> = get("/api/sparks") { bearerAuth(token) }.body()
    private suspend fun HttpClient.spark(token: String, hobby: String, on: Boolean = true): List<Spark> =
        put("/api/sparks/$hobby") { bearerAuth(token); json(SparkInput(on)) }.body()
    private suspend fun HttpClient.updates(token: String, since: String): Updates = get("/api/updates?since=$since") { bearerAuth(token) }.body()

    @Test
    fun three_people_in_make_a_group_and_a_plan_answers_them_all() = run { c ->
        val potters = (1..4).map { c.user("p$it@example.com", profile("P$it", hobbies = listOf("pottery", "books", "chess"))) }
        val (outsider, _) = c.user("m@example.com", profile("M", city = "mumbai", hobbies = listOf("pottery", "books", "chess")))
        val (a, b, d, e) = potters.map { it.first }

        assertEquals(setOf("pottery", "books", "chess"), c.sparks(a).map { it.hobby }.toSet(), "four people here share each, and nobody is hosting")
        assertEquals(emptyList(), c.sparks(outsider), "one person isn't a group")
        assertEquals(Spark("pottery", 4, 1, mine = true, ready = false), c.spark(a, "pottery").first())
        c.spark(a, "pottery")
        assertEquals(2, c.spark(b, "pottery").first { it.hobby == "pottery" }.interested, "saying it twice is still one person")

        val before = clock.now.minusSeconds(1).toString()
        clock.now = clock.now.plusSeconds(60)
        val beforeThird = clock.now.minusSeconds(1).toString()
        assertTrue(c.updates(a, before).ready.isEmpty())
        assertTrue(c.spark(d, "pottery").first().ready)
        assertEquals(listOf("pottery"), c.updates(a, beforeThird).ready)
        assertEquals(emptyList(), c.updates(e, beforeThird).ready, "only people who are in hear about it")
        clock.now = clock.now.plusSeconds(60)
        assertEquals(emptyList(), c.updates(a, clock.now.minusSeconds(1).toString()).ready, "and only once")

        // Someone hosts: the others are told, and the spark is gone while there's a plan.
        val made = c.post("/api/plans") { bearerAuth(a); json(plan(title = "Sunday pottery", hobby = "pottery")) }.body<PlanDetail>().plan
        val since = clock.now.minusSeconds(1).toString()
        assertEquals(listOf("Sunday pottery"), c.updates(b, since).sparked.map { it.title })
        assertEquals(emptyList(), c.updates(a, since).sparked, "not the host")
        assertEquals(emptyList(), c.updates(e, since).sparked, "nor someone who wasn't in")
        assertTrue(c.sparks(b).none { it.hobby == "pottery" })
        c.post("/api/plans/${made.id}/join") { bearerAuth(b) }
        assertEquals(emptyList(), c.updates(b, since).sparked, "nor once you've joined")

        // It falls through: whoever was in still is.
        c.post("/api/plans/${made.id}/cancel") { bearerAuth(a) }
        assertTrue(c.sparks(b).first { it.hobby == "pottery" }.let { it.ready && it.mine && it.interested == 3 })
        assertEquals(2, c.spark(b, "pottery", on = false).first { it.hobby == "pottery" }.interested)
        clock.now = clock.now.plus(Duration.ofDays(Sparks.LASTS_DAYS)).plusSeconds(1)
        assertEquals(0, c.sparks(b).firstOrNull { it.hobby == "pottery" }?.interested ?: 0, "\"I'm in\" lapses")
        assertEquals(HttpStatusCode.NotFound, c.put("/api/sparks/juggling") { bearerAuth(a); json(SparkInput(true)) }.status)
    }

    @Test
    fun a_women_only_plan_answers_only_women_and_blocked_people_never_count() = run { c ->
        val (a, _) = c.user("a@example.com", profile("A"))
        val (b, _) = c.user("b@example.com", profile("B"))
        val (m, mId) = c.user("m@example.com", profile("M", gender = Gender.MAN))
        for (t in listOf(a, b, m)) c.spark(t, "pottery")
        assertTrue(c.sparks(a).first().ready)
        c.post("/api/blocks") { bearerAuth(a); json(UserRef(mId)) }
        assertEquals(2, c.sparks(a).first().interested)
        assertTrue(c.sparks(b).first().ready, "for everyone else nothing changed")

        val since = clock.now.minusSeconds(1).toString()
        val womenOnly = c.post("/api/plans") { bearerAuth(a); json(plan(title = "Pottery night", hobby = "pottery").copy(audience = Audience.WOMEN)) }
        assertEquals(HttpStatusCode.OK, womenOnly.status)
        assertEquals(1, c.updates(b, since).sparked.size)
        assertEquals(emptyList(), c.updates(m, since).sparked, "a plan he can't see isn't mentioned")
        assertTrue(c.sparks(m).first { it.hobby == "pottery" }.mine, "so he's still in")
    }

    @Test
    fun a_few_plans_are_picked_for_you_with_a_reason_that_names_nobody() = run { c ->
        val (me, myId) = c.user("vik@example.com", profile("Vik", gender = Gender.MAN, hobbies = listOf("bouldering", "chess", "books")))
        val (friend, friendId) = c.user("asha@example.com", profile("Asha", hobbies = listOf("yoga", "baking", "trekking")))
        c.swipe(me, friendId, like = true)
        assertNotNull(c.swipe(friend, myId, like = true).match)
        val (host, _) = c.user("hana@example.com", profile("Hana"))
        suspend fun host(title: String, hobby: String, hours: Long) =
            c.post("/api/plans") { bearerAuth(host); json(plan(title = title, hobby = hobby, inHours = hours, capacity = 6)) }.body<PlanDetail>().plan.id
        val museum = host("Museum morning", "museums", 200)
        val yoga = host("Rooftop yoga", "yoga", 50)
        val climb = host("Bouldering", "bouldering", 52)
        assertTrue(c.get("/api/plans") { bearerAuth(me) }.body<List<PlanSummary>>().none { it.pick }, "three plans need no picking")
        val film = host("Short films", "film_making", 220)
        c.post("/api/plans/$yoga/join") { bearerAuth(friend) }

        val res = c.get("/api/plans") { bearerAuth(me) }
        val plans = res.body<List<PlanSummary>>()
        assertEquals(listOf(yoga, climb, museum, film), plans.map { it.id }, "the list itself stays in date order")
        assertEquals(setOf(yoga, climb), plans.filter { it.pick }.map { it.id }.toSet())
        assertEquals("One of your matches is going", plans.first { it.id == yoga }.why)
        assertEquals("Hana's first plan", plans.first { it.id == climb }.why)
        assertFalse("Asha" in res.bodyAsText(), "who's going is only for people who join")
    }

    @Test
    fun people_on_a_plan_can_talk_and_nobody_else_can() = run { c ->
        val (host, _) = c.user("hana@example.com", profile("Hana"))
        val (a, _) = c.user("asha@example.com", profile("Asha"))
        val (b, bId) = c.user("ben@example.com", profile("Ben", gender = Gender.MAN))
        val id = c.post("/api/plans") { bearerAuth(host); json(plan()) }.body<PlanDetail>().plan.id
        for (t in listOf(a, b)) c.post("/api/plans/$id/join") { bearerAuth(t) }
        suspend fun say(token: String, text: String) = c.post("/api/plans/$id/chat") { bearerAuth(token); json(PlanMessageInput(text)) }
        suspend fun read(token: String, after: Long = 0) = c.get("/api/plans/$id/chat?after=$after") { bearerAuth(token) }.body<List<PlanMessage>>()

        val start = clock.now.minusSeconds(1).toString()
        val first = say(host, " Meet at gate 3 ").body<PlanMessage>()
        assertEquals("Meet at gate 3", first.body)
        assertEquals("Hana", first.from.name)
        assertNotNull(first.from.photo)
        say(b, "Running 10 late")
        assertEquals(listOf("Meet at gate 3", "Running 10 late"), read(a).map { it.body })
        assertEquals(listOf("Running 10 late"), read(a, first.id).map { it.body })
        val told = c.updates(a, start).planMessages.single()
        assertEquals(listOf(id, "Saturday long run", 2, "Ben", "Running 10 late"), listOf(told.planId, told.title, told.count, told.from, told.last))
        assertEquals(1, c.updates(b, start).planMessages.single().count, "not your own")

        val (x, _) = c.user("xan@example.com", profile("Xan"))
        assertEquals(HttpStatusCode.NotFound, say(x, "Hello?").status)
        assertEquals(HttpStatusCode.NotFound, c.get("/api/plans/$id/chat") { bearerAuth(x) }.status)
        c.post("/api/blocks") { bearerAuth(a); json(UserRef(bId)) }
        assertEquals(listOf("Meet at gate 3"), read(a).map { it.body }, "someone she blocked isn't there")
        c.post("/api/plans/$id/remove") { bearerAuth(host); json(UserRef(bId)) }
        assertEquals(HttpStatusCode.NotFound, c.get("/api/plans/$id/chat") { bearerAuth(b) }.status, "removed: the chat is closed to him")

        clock.now = clock.now.plus(Duration.ofHours(30 + 72)).plusSeconds(1)
        assertEquals("chat_closed", say(host, "Same time next week?").error().error)
        // The guest list has faces, for people on the plan.
        assertTrue(c.get("/api/plans/$id") { bearerAuth(a) }.body<PlanDetail>().attendees.all { it.photo != null })
    }

    @Test
    fun the_last_pass_can_be_taken_back_but_a_like_cant() = run { c ->
        val (a, _) = c.user("a@example.com", profile("Aarav", gender = Gender.MAN))
        val (_, bId) = c.user("b@example.com", profile("Bela"))
        val (_, dId) = c.user("d@example.com", profile("Dia"))
        suspend fun rewind() = c.post("/api/swipes/rewind") { bearerAuth(a) }

        assertEquals("nothing_to_rewind", rewind().error().error)
        c.swipe(a, bId, like = false)
        assertTrue(c.deck(a).cards.none { it.id == bId })
        assertEquals(bId, rewind().body<PublicProfile>().id)
        assertTrue(c.deck(a).cards.any { it.id == bId })
        assertEquals("nothing_to_rewind", rewind().error().error)

        clock.now = clock.now.plusSeconds(1)
        c.swipe(a, bId, like = false)
        clock.now = clock.now.plusSeconds(1)
        c.swipe(a, dId, like = true)
        assertEquals("nothing_to_rewind", rewind().error().error, "the last swipe was a like")
        assertEquals(SocialLimits.DAILY_LIKES - 1, c.deck(a).likesLeft)
    }

    @Test
    fun a_pass_lapses_an_unmatch_never_does_and_likes_arent_spent_on_someone_who_passed() = run { c ->
        val a = c.user("a@example.com", profile("Aarav", gender = Gender.MAN))
        val b = c.user("b@example.com", profile("Bela"))
        val d = c.user("d@example.com", profile("Dia"))
        c.swipe(a.first, b.second, like = false)
        assertTrue(c.deck(b.first).cards.none { it.id == a.second }, "he passed on her, so her like would go nowhere")
        c.swipe(a.first, d.second, like = true)
        val match = assertNotNull(c.swipe(d.first, a.second, like = true).match)
        c.post("/api/matches/${match.id}/messages") { bearerAuth(d.first); json(MessageInput("Hi")) }
        assertEquals(HttpStatusCode.NoContent, c.delete("/api/matches/${match.id}") { bearerAuth(d.first) }.status)

        clock.now = clock.now.plus(Duration.ofDays(SocialLimits.PASS_DAYS)).plusSeconds(1)
        assertEquals(listOf(b.second), c.deck(a.first).cards.map { it.id }, "Bela comes round again; Dia, who unmatched, doesn't")
        assertEquals(listOf(a.second), c.deck(b.first).cards.map { it.id })
        assertTrue(c.deck(d.first).cards.isEmpty())
        // This time he likes her, and it counts.
        c.swipe(a.first, b.second, like = true)
        assertNotNull(c.swipe(b.first, a.second, like = true).match)
    }

    @Test
    fun the_passport_counts_only_plans_others_saw_you_at() = run { c ->
        val people = (1..4).map { c.user("p$it@example.com", profile("P$it")) }
        val (host, _) = people.first()
        suspend fun passport(token: String) = c.get("/api/me/passport") { bearerAuth(token) }.body<Passport>()
        assertEquals(Passport(), passport(host))
        for ((i, hobby) in listOf("pottery", "running", "pottery").withIndex()) {
            val id = c.post("/api/plans") { bearerAuth(host); json(plan(title = "Plan $i", hobby = hobby, inHours = 2)) }.body<PlanDetail>().plan.id
            people.drop(1).forEach { (t, _) -> c.post("/api/plans/$id/join") { bearerAuth(t) } }
            clock.now = clock.now.plus(Duration.ofHours(3))
            // Everyone but the last turns up, and says so.
            val came = people.dropLast(1)
            came.forEach { (t, me) -> c.checkIn(t, id, came.map { it.second } - me) }
            clock.now = clock.now.plus(Duration.ofHours(73))
            services.plans!!.settle()
        }
        val p = passport(host)
        assertEquals(listOf(3, 3, 2), listOf(p.plans, p.hosted, p.people))
        assertEquals(listOf("pottery" to 2, "running" to 1), p.stamps.map { it.hobby to it.times })
        assertEquals(0, passport(people[1].first).hosted)
        assertEquals(Passport(), passport(people.last().first), "on every list, seen at none")
    }

    @Test
    fun the_launch_gates_count_what_happened() = run { c ->
        suspend fun gates() = c.get("/api/admin/gates") { bearerAuth(ADMIN) }.body<AdminGates>()
        assertEquals(AdminGates(0), gates(), "nothing yet is null, not nought")

        val people = (1..4).map { c.user("p$it@example.com", profile("P$it", gender = if (it == 4) Gender.MAN else Gender.WOMAN)) }
        val (host, _) = people.first()
        // Three in for pottery, and hosted two days later; three in for chess, and nobody hosts.
        for (hobby in listOf("pottery", "chess")) people.take(3).forEach { (t, _) -> c.spark(t, hobby) }
        clock.now = clock.now.plus(Duration.ofDays(2))
        val id = c.post("/api/plans") { bearerAuth(host); json(plan(title = "Pottery", hobby = "pottery", inHours = 2)) }.body<PlanDetail>().plan.id
        people.drop(1).forEach { (t, _) -> c.post("/api/plans/$id/join") { bearerAuth(t) } }
        clock.now = clock.now.plus(Duration.ofHours(3))
        val came = people.dropLast(1)
        came.forEach { (t, me) -> c.checkIn(t, id, came.map { it.second } - me) }
        clock.now = clock.now.plus(Duration.ofDays(8))
        services.plans!!.settle()

        // Four plans open, some picked: he joins one that was and one that wasn't.
        val open = listOf("running" to 40L, "books" to 45L, "chess" to 50L, "museums" to 300L, "karaoke" to 310L).map { (h, at) ->
            c.post("/api/plans") { bearerAuth(host); json(plan(title = "A plan for $h", hobby = h, inHours = at)) }.body<PlanDetail>().plan.id
        }
        val (him, _) = people.last()
        val listed = c.get("/api/plans") { bearerAuth(him) }.body<List<PlanSummary>>()
        val pick = listed.first { it.pick }.id
        c.post("/api/plans/$pick/join") { bearerAuth(him) }
        c.post("/api/plans/${open.last()}/join") { bearerAuth(him) }

        val g = gates()
        assertEquals(4, g.activePeople)
        assertEquals(0.75, g.attendedPerPerson, "three of four came to the one plan")
        assertEquals(0.75, g.showedUp)
        assertEquals(listOf(1, 1), listOf(g.plansHeld, g.hosts))
        assertEquals(1.0, g.busiestHostShare)
        assertEquals(2 to 0.5, g.sparkGroups to g.sparksHosted, "pottery was hosted, chess was not, within a week")
        assertEquals(2 to 0.5, g.joinsWithPicks to g.joinedAPick)
        assertEquals(HttpStatusCode.Unauthorized, c.get("/api/admin/gates") { bearerAuth(host) }.status)
    }

    @Test
    fun android_can_check_which_app_may_open_shared_links() {
        val print = List(32) { "AB" }.joinToString(":")
        assertEquals("[]", assetLinks(emptyList()))
        assertTrue(print in assetLinks(listOf(print)) && "com.choicky.app" in assetLinks(listOf(print)))
        val cfg = Config.fromEnv(mapOf("ANDROID_CERT_SHA256" to "${print.lowercase()}, nonsense"))
        assertEquals(listOf(print), cfg.certFingerprints)
    }
}
