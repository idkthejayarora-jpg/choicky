package com.choicky.server

import com.choicky.core.social.Audience
import com.choicky.core.social.Chore
import com.choicky.core.social.ChoreAfter
import com.choicky.core.social.ChoreAfterReply
import com.choicky.core.social.ChoreAnswer
import com.choicky.core.social.ChoreAsk
import com.choicky.core.social.ChoreBoard
import com.choicky.core.social.ChoreDetail
import com.choicky.core.social.ChoreInput
import com.choicky.core.social.ChoreKind
import com.choicky.core.social.ChoreNewsKind
import com.choicky.core.social.ChoreStatus
import com.choicky.core.social.Gender
import com.choicky.core.social.LocationInput
import com.choicky.core.social.MatchSummary
import com.choicky.core.social.Passport
import com.choicky.core.social.PlanMessageInput
import com.choicky.core.social.PlanSummary
import com.choicky.core.social.ProfileInput
import com.choicky.core.social.PushInput
import com.choicky.core.social.ReportInput
import com.choicky.core.social.ReportKind
import com.choicky.core.social.Updates
import com.choicky.core.social.UserRef
import com.sun.net.httpserver.HttpServer
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import java.net.InetSocketAddress
import java.security.KeyPairGenerator
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Company for the small gaps in a day, and the rules that make meeting one stranger all right. The test's day starts at 6 am. */
class ChoreTest : ServerHarness() {
    private val knocks = CopyOnWriteArrayList<String>()
    override fun pusher() = PushSender { token -> knocks += token; token != "gone" }

    private fun chore(inMinutes: Long = 120, kind: ChoreKind = ChoreKind.CAFE, audience: Audience = Audience.EVERYONE, capacity: Int = 2, at: LocationInput? = null) =
        ChoreInput(kind, clock.now.plus(Duration.ofMinutes(inMinutes)).toString(), 30, "FC Road", "Vaishali, by the door", "Waiting for the bank to open", capacity, audience, at)

    private suspend fun HttpClient.put(token: String, c: ChoreInput = chore()): HttpResponse = post("/api/chores") { bearerAuth(token); json(c) }
    private suspend fun HttpClient.posted(token: String, c: ChoreInput = chore()): String {
        val res = put(token, c)
        assertEquals(HttpStatusCode.OK, res.status, res.bodyAsText())
        return res.body<ChoreDetail>().chore.id
    }
    private suspend fun HttpClient.board(token: String): ChoreBoard = get("/api/chores") { bearerAuth(token) }.body()
    private suspend fun HttpClient.see(token: String, id: String): HttpResponse = get("/api/chores/$id") { bearerAuth(token) }
    private suspend fun HttpClient.ask(token: String, id: String, note: String = ""): HttpResponse = post("/api/chores/$id/ask") { bearerAuth(token); json(ChoreAsk(note)) }
    private suspend fun HttpClient.answer(token: String, id: String, user: String, yes: Boolean): HttpResponse = post("/api/chores/$id/answer") { bearerAuth(token); json(ChoreAnswer(user, yes)) }
    private suspend fun HttpClient.after(token: String, id: String, came: List<String>, again: List<String> = emptyList()): HttpResponse =
        post("/api/chores/$id/after") { bearerAuth(token); json(ChoreAfter(came, again)) }
    private suspend fun HttpClient.news(token: String, since: Instant) = get("/api/updates?since=$since") { bearerAuth(token) }.body<Updates>()
    private suspend fun HttpResponse.why() = error().error

    private suspend fun HttpClient.woman(name: String) = user("${name.lowercase()}@example.com", profile(name), showMe = Gender.entries)
    private suspend fun HttpClient.man(name: String, p: ProfileInput = profile(name, gender = Gender.MAN)) = user("${name.lowercase()}@example.com", p, showMe = Gender.entries)

    /** [guest] asked and [host] said yes; then the clock moves to an hour after the start. */
    private suspend fun HttpClient.met(host: Pair<String, String>, guest: Pair<String, String>): String {
        val id = posted(host.first)
        assertEquals(HttpStatusCode.OK, ask(guest.first, id).status)
        assertEquals(HttpStatusCode.OK, answer(host.first, id, guest.second, true).status)
        clock.now = clock.now.plus(Duration.ofHours(3))
        return id
    }

    private fun settleAll() {
        clock.now = clock.now.plus(Duration.ofHours(73))
        services.plans!!.settle()
        // Back to six in the morning, when a chore two hours out is in the daytime.
        clock.now = clock.now.truncatedTo(java.time.temporal.ChronoUnit.DAYS).plus(Duration.ofHours(30))
    }

    // ------------------------------------------------------------ asking

    @Test
    fun the_place_is_shown_only_to_someone_who_was_let_in() = run { c ->
        val asha = c.woman("Asha")
        val ben = c.man("Ben")
        val from = clock.now
        val id = c.posted(asha.first)

        val seen = c.board(ben.first).open.single()
        assertEquals(ChoreKind.CAFE to "Asha", seen.kind to seen.host.name)
        assertEquals(ChoreStatus.OPEN, seen.status)
        suspend fun hidden(what: String) {
            for (path in listOf("/api/chores", "/api/chores/$id", "/api/plans/$id", "/api/plans", "/api/plans/$id/chat", "/p/$id"))
                assertFalse("Vaishali" in c.get(path) { bearerAuth(ben.first) }.bodyAsText(), "$what, at $path")
        }
        hidden("before asking")
        for (way in listOf("join", "leave", "cancel")) assertEquals(HttpStatusCode.NotFound, c.post("/api/plans/$id/$way") { bearerAuth(ben.first) }.status, "plans' ways in don't work on a chore")

        clock.now = clock.now.plusSeconds(60)
        assertEquals(ChoreStatus.ASKED, c.ask(ben.first, id, "I'm at the bank too").body<ChoreDetail>().chore.status)
        hidden("while asking")
        assertEquals(HttpStatusCode.NotFound, c.post("/api/plans/$id/chat") { bearerAuth(ben.first); json(PlanMessageInput("hello?")) }.status, "nor can he write to her")

        val asking = c.see(asha.first, id).body<ChoreDetail>().requests.single()
        assertEquals("Ben" to "I'm at the bank too", asking.who.name to asking.note)
        assertTrue(asking.who.photos.isNotEmpty(), "she sees who he is before she answers")
        assertEquals(listOf(ChoreNewsKind.ASKED to "Ben"), c.news(asha.first, from).chores.map { it.what to it.who })

        clock.now = clock.now.plusSeconds(60)
        c.answer(asha.first, id, ben.second, true)
        val let = c.see(ben.first, id).body<ChoreDetail>()
        assertEquals("Vaishali, by the door", let.chore.venue)
        assertEquals(ChoreStatus.IN, let.chore.status)
        assertEquals(listOf("Asha", "Ben"), let.people.map { it.name })
        assertEquals(HttpStatusCode.OK, c.post("/api/plans/$id/chat") { bearerAuth(ben.first); json(PlanMessageInput("Blue shirt")) }.status)
        assertEquals(listOf(ChoreNewsKind.ACCEPTED to "Asha"), c.news(ben.first, from).chores.map { it.what to it.who })
        assertTrue(c.news(asha.first, from).planMessages.single().chore, "her phone knows it's a chore's chat")
    }

    @Test
    fun a_no_is_never_said_and_a_full_one_looks_the_same() = run { c ->
        val asha = c.woman("Asha")
        val ben = c.man("Ben")
        val dev = c.man("Dev")
        val from = clock.now
        val id = c.posted(asha.first)
        c.ask(ben.first, id)
        c.ask(dev.first, id)
        c.answer(asha.first, id, ben.second, false)
        val told = c.board(ben.first)
        assertEquals(ChoreStatus.SORTED, told.mine.single().status)
        assertTrue(told.open.isEmpty())
        assertTrue(c.news(ben.first, from).chores.isEmpty(), "a no isn't news")
        assertEquals("chore_sorted", c.ask(ben.first, id).why(), "and asking again doesn't bother her")

        val third = c.woman("Dia")
        c.answer(asha.first, id, dev.second, true)
        assertTrue(c.board(third.first).open.isEmpty(), "full, so it isn't offered")
        assertEquals("chore_sorted", c.ask(third.first, id).why(), "the same words as a no")
        assertEquals("request_gone", c.answer(asha.first, id, third.second, true).why(), "nobody is let in who didn't ask")
    }

    @Test
    fun nobody_asks_everyone_or_posts_all_day() = run { c ->
        val asha = c.woman("Asha")
        val hosts = listOf("Hana", "Isha", "Jaya", "Kiran").map { c.woman(it) }
        val ids = hosts.map { c.posted(it.first) }
        ids.take(3).forEach { assertEquals(HttpStatusCode.OK, c.ask(asha.first, it).status) }
        assertEquals("too_many_requests", c.ask(asha.first, ids[3]).why())
        assertEquals(ChoreStatus.OPEN, c.delete("/api/chores/${ids[0]}/ask") { bearerAuth(asha.first) }.body<ChoreDetail>().chore.status)
        assertEquals(HttpStatusCode.OK, c.ask(asha.first, ids[3]).status, "one back, one more")

        c.posted(asha.first)
        c.posted(asha.first, chore(inMinutes = 300))
        assertEquals("too_many_chores", c.put(asha.first, chore(inMinutes = 500)).why())
        assertEquals("invalid_chore", c.put(hosts[0].first, chore().copy(venue = "my flat, 2nd floor")).why())
    }

    @Test
    fun you_need_a_face_to_meet_someone() = run { c ->
        val asha = c.woman("Asha")
        val id = c.posted(asha.first)
        val a = c.signUp("new@example.com")
        c.put("/api/me/profile") { bearerAuth(a.token); json(profile("Newt").copy(lookingFor = null)) }
        assertEquals("needs_photo", c.ask(a.token, id).why())
        assertEquals("needs_photo", c.put(a.token).why())
        c.upload(a.token)
        assertEquals(HttpStatusCode.OK, c.ask(a.token, id).status)
    }

    // ------------------------------------------------------------ who sees it

    @Test
    fun whoever_posts_it_chooses_who_sees_it() = run { c ->
        val asha = c.woman("Asha")
        val dia = c.woman("Dia")
        val ben = c.man("Ben")
        val women = c.posted(asha.first, chore(audience = Audience.WOMEN))
        assertEquals(listOf(women), c.board(dia.first).open.map { it.id })
        assertTrue(c.board(ben.first).open.isEmpty())
        assertEquals(HttpStatusCode.NotFound, c.see(ben.first, women).status, "it isn't there for him, however he got the id")
        assertEquals(HttpStatusCode.NotFound, c.ask(ben.first, women).status)
        assertEquals("women_only", c.put(ben.first, chore(audience = Audience.WOMEN)).why())

        val known = c.posted(asha.first, chore(audience = Audience.KNOWN))
        assertEquals(HttpStatusCode.NotFound, c.ask(ben.first, known).status)
        c.swipe(asha.first, ben.second, true)
        assertNotNull(c.swipe(ben.first, asha.second, true).match)
        assertEquals(listOf(known), c.board(ben.first).open.map { it.id }, "matched, so she knows him")
        assertEquals("You've matched", c.board(ben.first).open.single().why)
    }

    @Test
    fun blocked_held_and_suspended_people_are_nowhere_near() = run { c ->
        val asha = c.woman("Asha")
        val ben = c.man("Ben")
        val dev = c.man("Dev")
        val id = c.posted(asha.first, chore(capacity = 3))
        c.ask(ben.first, id)
        c.ask(dev.first, id)
        c.post("/api/blocks") { bearerAuth(asha.first); json(UserRef(ben.second)) }
        assertEquals(listOf("Dev"), c.see(asha.first, id).body<ChoreDetail>().requests.map { it.who.name })
        assertTrue(c.board(ben.first).let { it.open + it.mine }.isEmpty())
        assertEquals(HttpStatusCode.NotFound, c.see(ben.first, id).status)

        val his = c.posted(dev.first)
        assertTrue(c.board(asha.first).open.any { it.id == his })
        services.db!!.tx { update("UPDATE users SET held_at = ? WHERE id = ?::uuid", clock.now, dev.second) }
        assertFalse(c.board(asha.first).open.any { it.id == his })
        c.see(asha.first, id).body<ChoreDetail>().let { assertTrue(it.requests.isEmpty() && it.chore.asking == 0, "nor counted") }
        assertEquals("request_gone", c.answer(asha.first, id, dev.second, true).why(), "held since he asked")
    }

    @Test
    fun plans_and_everything_built_on_them_never_see_a_chore() = run { c ->
        val asha = c.woman("Asha")
        val ben = c.man("Ben")
        c.posted(asha.first, chore(audience = Audience.KNOWN))
        val id = c.met(asha, ben)
        for (t in listOf(asha.first, ben.first)) {
            assertTrue(c.get("/api/plans") { bearerAuth(t) }.body<List<PlanSummary>>().isEmpty())
            assertTrue(c.get("/api/plans?scope=mine") { bearerAuth(t) }.body<List<PlanSummary>>().isEmpty(), "an older app would fail on one")
        }
        c.after(asha.first, id, listOf(ben.second))
        c.after(ben.first, id, listOf(asha.second))
        settleAll()
        val passport = c.get("/api/me/passport") { bearerAuth(ben.first) }.body<Passport>()
        assertEquals(1, passport.chores)
        assertTrue(passport.stamps.isEmpty() && passport.plans == 0, "a coffee isn't a stamp")
        assertTrue(events().isEmpty(), "and two people can't earn credit over it")
    }

    // ------------------------------------------------------------ order

    @Test
    fun the_board_is_in_the_order_that_suits_you_and_says_why() = run { c ->
        val me = c.woman("Asha")
        c.put("/api/me/location") { bearerAuth(me.first); json(LocationInput(18.52, 73.84)) }
        // Hobbies nobody else has, so distance and time decide; Kavi shares one that's rare.
        fun p(name: String, vararg h: String) = profile(name, Gender.MAN, hobbies = h.toList())
        val far = c.man("Farhan", p("Farhan", "yoga", "gym", "cycling"))
        val near = c.man("Nikhil", p("Nikhil", "yoga", "gym", "cycling"))
        val kin = c.man("Kavi", p("Kavi", "pottery", "gym", "cycling"))
        // Nobody is new here, so that isn't what's being ordered.
        services.db!!.tx { update("UPDATE users SET created_at = ?", clock.now.minus(Duration.ofDays(30))) }
        c.posted(far.first, chore(at = LocationInput(18.60, 73.95)))
        c.posted(near.first, chore(at = LocationInput(18.521, 73.841)))
        c.posted(kin.first, chore(at = LocationInput(18.521, 73.841)))
        val open = c.board(me.first).open
        assertEquals(listOf("Kavi", "Nikhil", "Farhan"), open.map { it.host.name })
        assertEquals(listOf("You're both into pottery", "Close to you", null), open.map { it.why })
        assertEquals(listOf(true, false, false), open.map { it.pick })
        assertEquals(listOf(0, 0, 15), open.map { it.km })
    }

    // ------------------------------------------------------------ how it went

    @Test
    fun two_people_who_would_both_do_it_again_match() = run { c ->
        val asha = c.woman("Asha")
        val ben = c.man("Ben")
        val id = c.met(asha, ben)
        assertTrue(c.board(ben.first).mine.single().afterOpen)
        assertTrue(c.after(asha.first, id, listOf(ben.second), listOf(ben.second)).body<ChoreAfterReply>().matches.isEmpty())
        assertTrue(c.get("/api/matches") { bearerAuth(ben.first) }.body<List<MatchSummary>>().isEmpty(), "he isn't told she said so")
        val made = c.after(ben.first, id, listOf(asha.second), listOf(asha.second)).body<ChoreAfterReply>().matches.single()
        assertEquals("Asha", made.other.name)
        assertTrue(c.board(ben.first).mine.isEmpty(), "said, so it leaves the board")

        val cara = c.woman("Cara")
        val second = c.met(cara, ben)
        c.after(cara.first, second, listOf(ben.second))
        c.after(ben.first, second, listOf(cara.second), listOf(cara.second))
        assertEquals(1, c.get("/api/matches") { bearerAuth(ben.first) }.body<List<MatchSummary>>().size, "one of two isn't both")
        val deck = c.deck(cara.first).cards
        assertEquals(listOf("Ben", "Asha"), deck.map { it.name }, "but someone she's met over a chore comes first in Discover")
        assertEquals("a café wait", deck.first().metAt)
    }

    @Test
    fun not_turning_up_counts_from_the_second_person_who_says_so() = run { c ->
        val flake = c.man("Flake")
        val asha = c.woman("Asha")
        val dia = c.woman("Dia")
        c.after(asha.first, c.met(asha, flake), emptyList())
        settleAll()
        assertTrue(events().isEmpty(), "one person's word")
        c.after(asha.first, c.met(asha, flake), emptyList())
        settleAll()
        assertTrue(events().isEmpty(), "still one person, twice over")
        c.after(dia.first, c.met(dia, flake), emptyList())
        settleAll()
        assertEquals(listOf(Triple(flake.second, "STOOD_UP", -8.0)), events())

        // Someone who says how it went too is disagreeing, not absent.
        val ben = c.man("Ben")
        for (h in listOf(asha, dia)) {
            val id = c.met(h, ben)
            c.after(h.first, id, emptyList())
            c.after(ben.first, id, listOf(h.second))
            settleAll()
        }
        assertEquals(1, events().size)
    }

    @Test
    fun pulling_out_is_free_and_everyone_waiting_hears_its_off() = run { c ->
        val asha = c.woman("Asha")
        val ben = c.man("Ben")
        val dev = c.man("Dev")
        val from = clock.now
        val id = c.posted(asha.first, chore(inMinutes = 30, capacity = 3))
        c.ask(ben.first, id)
        c.answer(asha.first, id, ben.second, true)
        c.ask(dev.first, id)
        clock.now = clock.now.plusSeconds(60)
        c.post("/api/chores/$id/leave") { bearerAuth(ben.first) }
        assertTrue(ChoreNewsKind.LEFT to "Ben" in c.news(asha.first, from).chores.map { it.what to it.who })
        assertFalse("Vaishali" in c.see(ben.first, id).bodyAsText(), "and he can't see the place any more")
        assertEquals(HttpStatusCode.OK, c.ask(ben.first, id).status, "he can change his mind")
        c.answer(asha.first, id, ben.second, true)
        c.post("/api/chores/$id/cancel") { bearerAuth(asha.first) }
        for (p in listOf(ben, dev)) assertTrue(c.news(p.first, from).chores.any { it.what == ChoreNewsKind.CANCELLED && it.who == "Asha" })
        clock.now = clock.now.plus(Duration.ofHours(5))
        settleAll()
        assertTrue(events().isEmpty(), "minutes before, and it cost nobody anything")
    }

    @Test
    fun the_launch_gates_say_whether_chores_are_working() = run { c ->
        suspend fun gates() = c.get("/api/admin/gates") { bearerAuth(ADMIN) }.body<AdminGates>()
        val asha = c.woman("Asha")
        val dia = c.woman("Dia")
        val ben = c.man("Ben")
        val good = c.met(asha, ben)
        c.after(asha.first, good, listOf(ben.second))
        c.after(ben.first, good, listOf(asha.second))
        settleAll()
        val bad = c.met(dia, ben)
        c.after(dia.first, bad, emptyList())
        services.db!!.tx { update("UPDATE reports SET created_at = ?", clock.now) }
        c.post("/api/reports") { bearerAuth(dia.first); json(ReportInput(ben.second, "", ReportKind.UNSAFE)) }
        services.db!!.tx { update("UPDATE reports SET created_at = ?", clock.now) }
        settleAll()
        c.posted(asha.first)
        clock.now = clock.now.plus(Duration.ofHours(3))
        val g = gates()
        assertEquals(3 to 0.667, g.chores to g.choresAsked)
        assertEquals(2 to 0.5, g.choresTold to g.choresMet)
        assertEquals(50.0, g.choreReports, "one report, two people met")
        assertNull(g.planReports)
        assertEquals(0 to null, g.plansHeld to g.showedUp, "and none of it counts as a plan")
    }

    @Test
    fun being_asked_for_money_goes_to_the_top_of_the_queue() = run { c ->
        val asha = c.woman("Asha")
        val ben = c.man("Ben")
        c.post("/api/reports") { bearerAuth(asha.first); json(ReportInput(ben.second, "asked me for 500", ReportKind.MONEY)) }
        assertTrue("Asked for money" in c.get("/api/admin/reports?status=open") { bearerAuth(ADMIN) }.bodyAsText())
    }

    // ------------------------------------------------------------ push

    private fun knocked(vararg want: String) {
        val end = System.nanoTime() + 5_000_000_000
        while (knocks.sorted() != want.sorted() && System.nanoTime() < end) Thread.sleep(10)
        assertEquals(want.sorted(), knocks.sorted())
        knocks.clear()
    }

    @Test
    fun phones_are_knocked_on_when_theres_news_and_not_after_signing_out() = run { c ->
        val asha = c.woman("Asha")
        val ben = c.man("Ben")
        suspend fun phone(who: Pair<String, String>, token: String) = assertEquals(HttpStatusCode.NoContent, c.put("/api/me/push") { bearerAuth(who.first); json(PushInput(token)) }.status)
        phone(asha, "asha-old")
        phone(asha, "asha-phone")
        phone(ben, "ben-phone")
        val id = c.posted(asha.first)
        c.ask(ben.first, id)
        knocked("asha-phone")
        c.answer(asha.first, id, ben.second, true)
        knocked("ben-phone")
        c.post("/api/plans/$id/chat") { bearerAuth(ben.first); json(PlanMessageInput("Two minutes away")) }
        knocked("asha-phone")
        // Refused, so nothing happened and nobody is told anything did.
        assertEquals("request_gone", c.answer(asha.first, id, ben.second, true).why())
        // Gone for good, so it isn't tried twice.
        phone(ben, "gone")
        repeat(2) { c.post("/api/plans/$id/chat") { bearerAuth(asha.first); json(PlanMessageInput("Here")) }; Thread.sleep(150) }
        knocked("gone")
        c.post("/api/auth/logout") { bearerAuth(asha.first) }
        c.post("/api/plans/$id/chat") { bearerAuth(ben.first); json(PlanMessageInput("Hello?")) }
        Thread.sleep(200)
        knocked()
    }

    @Test
    fun what_goes_to_google_says_nothing_but_that_theres_news() {
        val key = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val got = CopyOnWriteArrayList<Triple<String, String?, String>>()
        val google = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        google.createContext("/") { x ->
            val body = x.requestBody.readBytes().decodeToString()
            got += Triple(x.requestURI.path, x.requestHeaders.getFirst("Authorization"), body)
            val (status, reply) = when {
                x.requestURI.path == "/token" -> 200 to """{"access_token":"let-me-in","expires_in":3600}"""
                "dead-phone" in body -> 404 to """{"error":{"status":"NOT_FOUND"}}"""
                else -> 200 to "{}"
            }
            x.sendResponseHeaders(status, reply.length.toLong())
            x.responseBody.use { it.write(reply.toByteArray()) }
        }
        google.start()
        try {
            val at = "http://127.0.0.1:${google.address.port}"
            val pem = "-----BEGIN PRIVATE KEY-----\\n" + Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(key.private.encoded).replace("\n", "\\n") + "\\n-----END PRIVATE KEY-----\\n"
            val fcm = FcmSender("""{"project_id":"choicky","client_email":"push@choicky","token_uri":"$at/token","private_key":"$pem"}""", clock.view(), at)
            assertTrue(fcm.knock("a-phone"))
            assertFalse(fcm.knock("dead-phone"), "uninstalled, so its address can go")
            assertEquals(listOf("/token", "/v1/projects/choicky/messages:send", "/v1/projects/choicky/messages:send"), got.map { it.first }, "one sign-in does for both")
            assertEquals("Bearer let-me-in", got[1].second)
            assertEquals(
                """{"message":{"token":"a-phone","data":{"news":"1"},"android":{"priority":"HIGH","collapse_key":"news","ttl":"3600s"}}}""",
                got[1].third, "no name, no words, no kind of news",
            )
            // The sign-in is a claim Google can check with the public half of the key.
            val (head, claims, signature) = got[0].third.substringAfter("assertion=").split('.')
            val ok = java.security.Signature.getInstance("SHA256withRSA").run {
                initVerify(key.public)
                update("$head.$claims".toByteArray())
                verify(Base64.getUrlDecoder().decode(signature))
            }
            assertTrue(ok)
        } finally {
            google.stop(0)
        }
    }

    @Test
    fun a_broken_push_key_turns_push_off_and_nothing_else() {
        val s = services(config().copy(fcmAccount = "not json"), clock.view())
        assertNotNull(s.push)
        s.db?.close()
    }
}
