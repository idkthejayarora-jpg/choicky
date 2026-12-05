package com.choicky.server

import com.choicky.core.social.Answer
import com.choicky.core.social.ApiError
import com.choicky.core.social.AuthStart
import com.choicky.core.social.AuthStartReply
import com.choicky.core.social.AuthVerify
import com.choicky.core.social.AuthVerifyReply
import com.choicky.core.social.Gender
import com.choicky.core.social.IncomingLike
import com.choicky.core.social.Intent
import com.choicky.core.social.LikeInput
import com.choicky.core.social.LikeReply
import com.choicky.core.social.LikeTarget
import com.choicky.core.social.MatchSummary
import com.choicky.core.social.Me
import com.choicky.core.social.Message
import com.choicky.core.social.MessageInput
import com.choicky.core.social.Picks
import com.choicky.core.social.PlanDetail
import com.choicky.core.social.PlanInput
import com.choicky.core.social.PlanSummary
import com.choicky.core.social.ProfileInput
import com.choicky.core.social.ReportInput
import com.choicky.core.social.UserRef
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import org.junit.jupiter.api.Assumptions.assumeTrue

/** A clock tests can move. Every zone view shares the same instant. */
class TestClock(start: Instant) {
    var now: Instant = start
    fun view(zone: ZoneId = ZoneOffset.UTC): Clock = object : Clock() {
        override fun getZone(): ZoneId = zone
        override fun withZone(zone: ZoneId): Clock = view(zone)
        override fun instant(): Instant = now
    }
}

class ServerTest {
    private val dbUrl = System.getenv("TEST_DATABASE_URL").orEmpty()
    private val clock = TestClock(Instant.parse("2026-12-05T06:00:00Z"))
    private lateinit var services: Services

    @BeforeTest
    fun setUp() {
        if (dbUrl.isEmpty()) {
            if (System.getenv("CI") == "true") fail("TEST_DATABASE_URL must be set in CI")
            assumeTrue(false, "TEST_DATABASE_URL not set: skipping server tests")
        }
        Db.connect(DbUrl.parse(dbUrl), poolSize = 1).use { db ->
            db.tx {
                update("DROP SCHEMA public CASCADE")
                update("CREATE SCHEMA public")
            }
        }
        services = services(config(), clock.view())
    }

    @AfterTest
    fun tearDown() {
        if (::services.isInitialized) services.db?.close()
    }

    private fun config(databaseUrl: String? = dbUrl) = Config(
        port = 0,
        databaseUrl = databaseUrl,
        zone = ZoneOffset.UTC,
        devMode = true,
        reviewLogin = "+910000000000" to "246810",
        twilio = null,
        siteDir = File("../web/site"),
        fontsDir = File("../app/src/main/res/font"),
    )

    private fun run(s: Services? = null, block: suspend ApplicationTestBuilder.(HttpClient) -> Unit) = testApplication {
        application { choicky(s ?: services) }
        val client = createClient { install(ContentNegotiation) { json(apiJson) } }
        block(client)
    }

    private fun HttpRequestBuilder.json(body: Any) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }

    private suspend fun HttpResponse.error(): ApiError = body()

    private fun profile(
        name: String,
        hobbies: List<String> = listOf("running", "books", "pottery"),
        city: String = "bengaluru",
        intent: Intent = Intent.FRIENDS,
        gender: Gender? = null,
        into: List<Gender> = emptyList(),
    ) = ProfileInput(name, "1997-03-14", city, intent, gender, into, hobbies, listOf(Answer("host", "A Sunday long run")))

    private suspend fun HttpClient.signIn(phone: String): AuthVerifyReply {
        val start = post("/api/auth/start") { json(AuthStart(phone)) }.body<AuthStartReply>()
        return post("/api/auth/verify") { json(AuthVerify(phone, start.devCode!!)) }.body()
    }

    /** Signs a new user up with a profile; returns (token, userId). */
    private suspend fun HttpClient.user(phone: String, p: ProfileInput): Pair<String, String> {
        val v = signIn(phone)
        val res = put("/api/me/profile") { bearerAuth(v.token); json(p) }
        assertEquals(HttpStatusCode.OK, res.status, res.bodyAsText())
        return v.token to v.userId
    }

    private fun plan(title: String = "Saturday long run", hobby: String = "running", capacity: Int = 4, inHours: Long = 30) =
        PlanInput(hobby, title, clock.now.plus(Duration.ofHours(inHours)).toString(), "Cubbon Park", "Gate 3, by the bandstand", capacity, "Easy pace")

    @Test
    fun landing_page_and_health_without_a_database() {
        val landing = services(config(databaseUrl = null), clock.view())
        run(landing) { c ->
            assertEquals("ok", c.get("/healthz").bodyAsText())
            assertTrue("Choicky" in c.get("/").bodyAsText())
            val font = c.get("/fonts/inter_regular.otf")
            assertEquals(HttpStatusCode.OK, font.status)
            assertEquals("font/otf", font.headers["Content-Type"])
            val api = c.get("/api/me") { bearerAuth("x") }
            assertEquals(HttpStatusCode.ServiceUnavailable, api.status)
            assertEquals("no_database", api.error().error)
        }
    }

    @Test
    fun phone_sign_in_limits() = run { c ->
        assertEquals("bad_phone", c.post("/api/auth/start") { json(AuthStart("98765 43210")) }.error().error)

        val start = c.post("/api/auth/start") { json(AuthStart("+91 98765-43210")) }.body<AuthStartReply>()
        assertNotNull(start.devCode)
        val again = c.post("/api/auth/start") { json(AuthStart("+919876543210")) }
        assertEquals(HttpStatusCode.TooManyRequests, again.status)
        assertEquals("resend_too_soon", again.error().error)

        val wrong = if (start.devCode == "000000") "111111" else "000000"
        repeat(AuthService.MAX_ATTEMPTS) {
            assertEquals("wrong_code", c.post("/api/auth/verify") { json(AuthVerify("+919876543210", wrong)) }.error().error)
        }
        // After 5 wrong tries even the right code is refused until a new one is sent.
        assertEquals("too_many_attempts", c.post("/api/auth/verify") { json(AuthVerify("+919876543210", start.devCode!!)) }.error().error)

        clock.now = clock.now.plusSeconds(31)
        val fresh = c.post("/api/auth/start") { json(AuthStart("+919876543210")) }.body<AuthStartReply>()
        val ok = c.post("/api/auth/verify") { json(AuthVerify("+919876543210", fresh.devCode!!)) }.body<AuthVerifyReply>()
        assertFalse(ok.hasProfile)
        assertEquals(HttpStatusCode.OK, c.get("/api/me") { bearerAuth(ok.token) }.status)

        assertEquals(HttpStatusCode.NoContent, c.post("/api/auth/logout") { bearerAuth(ok.token) }.status)
        assertEquals(HttpStatusCode.Unauthorized, c.get("/api/me") { bearerAuth(ok.token) }.status)

        // The Play-review login uses a fixed code and never reveals it.
        val review = c.post("/api/auth/start") { json(AuthStart("+910000000000")) }.body<AuthStartReply>()
        assertNull(review.devCode)
        assertEquals(HttpStatusCode.OK, c.post("/api/auth/verify") { json(AuthVerify("+910000000000", "246810")) }.status)
    }

    @Test
    fun profiles_are_adults_only_and_keep_only_needed_fields() = run { c ->
        val v = c.signIn("+919800000001")
        val minor = c.put("/api/me/profile") { bearerAuth(v.token); json(profile("Teen").copy(birthDate = "2010-01-01")) }
        assertEquals(HttpStatusCode.BadRequest, minor.status)
        assertEquals("invalid_profile", minor.error().error)

        // A Friends profile doesn't store gender even if the app sends it.
        val me = c.put("/api/me/profile") { bearerAuth(v.token); json(profile("Asha", gender = Gender.WOMAN, into = listOf(Gender.MAN))) }.body<Me>()
        assertNull(me.profile!!.gender)
        assertEquals(emptyList(), me.input!!.interestedIn)
        assertEquals(29, me.profile!!.age)
    }

    @Test
    fun picks_respect_city_and_intent_and_likes_become_matches() = run { c ->
        val (a, aId) = c.user("+919800000011", profile("Asha", listOf("running", "books", "pottery")))
        val (b, bId) = c.user("+919800000012", profile("Ben", listOf("running", "books", "chess")))
        val (_, cId) = c.user("+919800000013", profile("Cy", listOf("running", "books", "pottery"), intent = Intent.DATING, gender = Gender.MAN, into = listOf(Gender.WOMAN)))
        val (_, dId) = c.user("+919800000014", profile("Dev", listOf("running", "books", "pottery"), city = "mumbai"))

        val picks = c.get("/api/people/picks") { bearerAuth(a) }.body<Picks>()
        val ids = picks.picks.map { it.id }
        assertEquals(listOf(bId), ids, "friends see friends in their city only")
        assertEquals(listOf("running", "books"), picks.picks.single().sharedHobbies)
        assertFalse(cId in ids || dId in ids)

        // Not eligible: never a pick, no like from them, no shared plan.
        assertEquals("not_eligible", c.post("/api/likes") { bearerAuth(a); json(LikeInput(dId, LikeTarget.hobby("running"))) }.error().error)
        assertEquals("bad_target", c.post("/api/likes") { bearerAuth(a); json(LikeInput(bId, LikeTarget.hobby("pottery"))) }.error().error)

        val liked = c.post("/api/likes") { bearerAuth(a); json(LikeInput(bId, LikeTarget.hobby("running"), "Cubbon Park on Sundays?")) }.body<LikeReply>()
        assertNull(liked.matchId)
        assertEquals(7, liked.likesLeft)
        assertEquals(emptyList(), c.get("/api/people/picks") { bearerAuth(a) }.body<Picks>().picks, "acted-on picks drop out")

        val incoming = c.get("/api/likes/incoming") { bearerAuth(b) }.body<List<IncomingLike>>()
        assertEquals(aId, incoming.single().from.id)
        assertEquals("Cubbon Park on Sundays?", incoming.single().comment)

        val back = c.post("/api/likes") { bearerAuth(b); json(LikeInput(aId, LikeTarget.answer("host"))) }.body<LikeReply>()
        val matchId = assertNotNull(back.matchId)
        assertEquals(emptyList(), c.get("/api/likes/incoming") { bearerAuth(b) }.body<List<IncomingLike>>())

        val sent = c.post("/api/matches/$matchId/messages") { bearerAuth(a); json(MessageInput("  Sunday 7am?  ")) }.body<Message>()
        assertEquals("Sunday 7am?", sent.body)
        c.post("/api/matches/$matchId/messages") { bearerAuth(b); json(MessageInput("I'm in")) }
        val thread = c.get("/api/matches/$matchId/messages") { bearerAuth(b) }.body<List<Message>>()
        assertEquals(listOf(aId, bId), thread.map { it.from })
        assertEquals(1, c.get("/api/matches/$matchId/messages?after=${sent.id}") { bearerAuth(a) }.body<List<Message>>().size)
        assertEquals("I'm in", c.get("/api/matches") { bearerAuth(a) }.body<List<MatchSummary>>().single().lastMessage?.body)

        // A third party can't read the thread.
        val (e, _) = c.user("+919800000015", profile("Eve"))
        assertEquals(HttpStatusCode.NotFound, c.get("/api/matches/$matchId/messages") { bearerAuth(e) }.status)
    }

    @Test
    fun daily_likes_cap_resets_the_next_day() = run { c ->
        val (a, aId) = c.user("+919800000021", profile("Asha"))
        val (_, bId) = c.user("+919800000022", profile("Ben"))
        c.get("/api/people/picks") { bearerAuth(a) }
        // Spend today's likes on 8 other people directly in the database.
        services.db!!.tx {
            repeat(8) { i ->
                val other = one("INSERT INTO users (phone) VALUES (?) RETURNING id", "+91990000000$i") { it.uuid("id") }!!
                update("INSERT INTO likes (from_id, to_id, target, created_at) VALUES (?, ?, 'hobby:running', ?)", UUID.fromString(aId), other, clock.now)
            }
        }
        val capped = c.post("/api/likes") { bearerAuth(a); json(LikeInput(bId, LikeTarget.hobby("running"))) }
        assertEquals("daily_limit", capped.error().error)

        clock.now = clock.now.plus(Duration.ofDays(1))
        val ok = c.post("/api/likes") { bearerAuth(a); json(LikeInput(bId, LikeTarget.hobby("running"))) }
        assertEquals(HttpStatusCode.OK, ok.status, ok.bodyAsText())
        assertEquals(7, ok.body<LikeReply>().likesLeft)
    }

    @Test
    fun blocking_hides_both_people_everywhere() = run { c ->
        val (a, aId) = c.user("+919800000031", profile("Asha"))
        val (b, bId) = c.user("+919800000032", profile("Ben"))
        c.get("/api/people/picks") { bearerAuth(a) }
        c.get("/api/people/picks") { bearerAuth(b) }
        c.post("/api/likes") { bearerAuth(a); json(LikeInput(bId, LikeTarget.hobby("running"))) }
        val matchId = c.post("/api/likes") { bearerAuth(b); json(LikeInput(aId, LikeTarget.hobby("books"))) }.body<LikeReply>().matchId!!

        assertEquals(HttpStatusCode.NoContent, c.post("/api/reports") { bearerAuth(b); json(ReportInput(aId, "Rude messages")) }.status)

        assertEquals(emptyList(), c.get("/api/matches") { bearerAuth(a) }.body<List<MatchSummary>>())
        assertEquals(HttpStatusCode.NotFound, c.get("/api/people/$bId") { bearerAuth(a) }.status)
        assertEquals(HttpStatusCode.NotFound, c.get("/api/people/$aId") { bearerAuth(b) }.status)
        assertEquals(HttpStatusCode.NotFound, c.get("/api/matches/$matchId/messages") { bearerAuth(a) }.status)
        val reports = services.db!!.tx { one("SELECT count(*) FROM reports") { it.getInt(1) } }
        assertEquals(1, reports)
    }

    @Test
    fun plans_capacity_venue_privacy_and_hosting_rules() = run { c ->
        val (host, hostId) = c.user("+919800000041", profile("Hana"))
        val (b, bId) = c.user("+919800000042", profile("Ben"))
        val (d, _) = c.user("+919800000043", profile("Dia"))
        val (m, _) = c.user("+919800000044", profile("Mo", city = "mumbai"))

        val created = c.post("/api/plans") { bearerAuth(host); json(plan(capacity = 2)) }.body<PlanDetail>()
        val id = created.plan.id
        assertEquals(1, created.plan.going)
        assertEquals("Gate 3, by the bandstand", created.plan.venue)

        val seen = c.get("/api/plans") { bearerAuth(b) }.body<List<PlanSummary>>().single()
        assertNull(seen.venue, "venue is hidden until you join")
        assertEquals(emptyList(), c.get("/api/plans/$id") { bearerAuth(b) }.body<PlanDetail>().attendees)
        assertEquals(emptyList(), c.get("/api/plans") { bearerAuth(m) }.body<List<PlanSummary>>(), "other cities don't see it")
        assertEquals(1, c.get("/api/plans?stat=vitality") { bearerAuth(b) }.body<List<PlanSummary>>().size)
        assertEquals(0, c.get("/api/plans?stat=craft") { bearerAuth(b) }.body<List<PlanSummary>>().size)

        val joined = c.post("/api/plans/$id/join") { bearerAuth(b) }.body<PlanDetail>()
        assertEquals("Gate 3, by the bandstand", joined.plan.venue)
        assertEquals(listOf("Hana", "Ben"), joined.attendees.map { it.name })
        assertEquals("plan_full", c.post("/api/plans/$id/join") { bearerAuth(d) }.error().error)

        assertEquals("host_cannot_leave", c.post("/api/plans/$id/leave") { bearerAuth(host) }.error().error)
        assertEquals(HttpStatusCode.Forbidden, c.post("/api/plans/$id/remove") { bearerAuth(b); json(UserRef(hostId)) }.status)
        c.post("/api/plans/$id/remove") { bearerAuth(host); json(UserRef(bId)) }
        assertEquals(2, c.post("/api/plans/$id/join") { bearerAuth(d) }.body<PlanDetail>().plan.going)

        // People who met on a plan can like each other without being picks.
        val (_, dId) = "" to c.get("/api/plans/$id") { bearerAuth(host) }.body<PlanDetail>().attendees.last().id
        val like = c.post("/api/likes") { bearerAuth(host); json(LikeInput(dId, LikeTarget.hobby("running"))) }
        assertEquals(HttpStatusCode.OK, like.status, like.bodyAsText())
        assertEquals("Saturday long run", c.get("/api/people/$dId") { bearerAuth(host) }.body<com.choicky.core.social.PublicProfile>().metAt)

        val bad = c.post("/api/plans") { bearerAuth(host); json(plan(inHours = -1)) }
        assertEquals("invalid_plan", bad.error().error)

        c.post("/api/plans/$id/cancel") { bearerAuth(host) }
        assertEquals(emptyList(), c.get("/api/plans") { bearerAuth(b) }.body<List<PlanSummary>>())
        assertTrue(c.get("/api/plans?scope=mine") { bearerAuth(d) }.body<List<PlanSummary>>().single().cancelled)
    }

    @Test
    fun nobody_joins_a_plan_with_someone_they_blocked() = run { c ->
        val (host, _) = c.user("+919800000051", profile("Hana"))
        val (b, bId) = c.user("+919800000052", profile("Ben"))
        val (x, _) = c.user("+919800000053", profile("Xan"))
        val id = c.post("/api/plans") { bearerAuth(host); json(plan()) }.body<PlanDetail>().plan.id
        c.post("/api/plans/$id/join") { bearerAuth(b) }
        c.post("/api/blocks") { bearerAuth(x); json(UserRef(bId)) }
        val res = c.post("/api/plans/$id/join") { bearerAuth(x) }
        assertEquals(HttpStatusCode.NotFound, res.status, "generic: doesn't reveal who blocked whom")

        clock.now = clock.now.plus(Duration.ofHours(31))
        assertEquals("plan_started", c.post("/api/plans/$id/join") { bearerAuth(c.user("+919800000054", profile("Late")).first) }.error().error)
    }

    @Test
    fun deleting_an_account_removes_everything() = run { c ->
        val (a, aId) = c.user("+919800000061", profile("Asha"))
        val (b, bId) = c.user("+919800000062", profile("Ben"))
        c.get("/api/people/picks") { bearerAuth(a) }
        c.get("/api/people/picks") { bearerAuth(b) }
        c.post("/api/likes") { bearerAuth(a); json(LikeInput(bId, LikeTarget.hobby("running"))) }
        c.post("/api/likes") { bearerAuth(b); json(LikeInput(aId, LikeTarget.hobby("running"))) }
        c.post("/api/plans") { bearerAuth(a); json(plan()) }
        // An unused sign-in code is keyed by phone number, not by user.
        clock.now = clock.now.plusSeconds(31)
        assertEquals(HttpStatusCode.OK, c.post("/api/auth/start") { json(AuthStart("+919800000061")) }.status)

        assertEquals(HttpStatusCode.NoContent, c.delete("/api/me") { bearerAuth(a) }.status)
        assertEquals(HttpStatusCode.Unauthorized, c.get("/api/me") { bearerAuth(a) }.status)
        assertEquals(emptyList(), c.get("/api/matches") { bearerAuth(b) }.body<List<MatchSummary>>())
        assertEquals(emptyList(), c.get("/api/plans") { bearerAuth(b) }.body<List<PlanSummary>>())
        val left = services.db!!.tx {
            listOf("profiles", "likes", "matches", "plans", "sessions").sumOf { t -> one("SELECT count(*) FROM $t WHERE true") { it.getInt(1) }!! }
        }
        assertEquals(2, left, "only Ben's profile and session remain")
        val phones = services.db!!.tx { query("SELECT phone FROM otps UNION ALL SELECT phone FROM users") { it.getString(1) } }
        assertEquals(listOf("+919800000062"), phones, "Asha's number is gone, unused sign-in codes included")
    }
}
