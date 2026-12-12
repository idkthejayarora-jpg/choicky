package com.choicky.server

import com.choicky.core.social.PlanChangeKind
import com.choicky.core.social.Updates
import com.choicky.core.social.Answer
import com.choicky.core.social.ApiError
import com.choicky.core.social.AttendanceInput
import com.choicky.core.social.Audience
import com.choicky.core.social.AuthReply
import com.choicky.core.social.Credit
import com.choicky.core.social.Deck
import com.choicky.core.social.Filters
import com.choicky.core.social.Gender
import com.choicky.core.social.LocationInput
import com.choicky.core.social.LookingFor
import com.choicky.core.social.MatchSummary
import com.choicky.core.social.Me
import com.choicky.core.social.Message
import com.choicky.core.social.MessageInput
import com.choicky.core.social.PhotoList
import com.choicky.core.social.PhotoOrder
import com.choicky.core.social.PlanDetail
import com.choicky.core.social.PlanInput
import com.choicky.core.social.PlanSummary
import com.choicky.core.social.ProfileInput
import com.choicky.core.social.Prompts
import com.choicky.core.social.PublicProfile
import com.choicky.core.social.Religion
import com.choicky.core.social.ReportInput
import com.choicky.core.social.SignIn
import com.choicky.core.social.SignUp
import com.choicky.core.social.SocialLimits
import com.choicky.core.social.SwipeInput
import com.choicky.core.social.SwipeReply
import com.choicky.core.social.UserRef
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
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

/** A plain JPEG of [w]×[h] in one colour, optionally with an EXIF block holding a fake GPS tag. */
fun testJpeg(w: Int = 600, h: Int = 800, color: Color = Color(90, 120, 200), exif: Boolean = false): ByteArray {
    val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
    img.createGraphics().apply { this.color = color; fillRect(0, 0, w, h); dispose() }
    val out = ByteArrayOutputStream()
    ImageIO.write(img, "jpeg", out)
    val jpeg = out.toByteArray()
    if (!exif) return jpeg
    // Splice an APP1 "Exif" segment straight after the SOI marker.
    val payload = "Exif\u0000\u0000GPS 18.5204N 73.8567E".toByteArray(Charsets.ISO_8859_1)
    val len = payload.size + 2
    return jpeg.copyOfRange(0, 2) + byteArrayOf(0xFF.toByte(), 0xE1.toByte(), (len shr 8).toByte(), len.toByte()) + payload + jpeg.copyOfRange(2, jpeg.size)
}

private const val ADMIN = "test-admin-key-0123456789abcdef"

class ServerTest {
    private val dbUrl = System.getenv("TEST_DATABASE_URL").orEmpty()
    private val clock = TestClock(Instant.parse("2026-12-07T06:00:00Z"))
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

    private fun config(databaseUrl: String? = dbUrl, adminToken: String? = ADMIN) = Config(
        port = 0,
        databaseUrl = databaseUrl,
        zone = ZoneOffset.UTC,
        siteDir = File("../web/site"),
        fontsDir = File("../app/src/main/res/font"),
        passwordIterations = 1_000,
        adminToken = adminToken,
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

    private val answers = Prompts.all.take(3).map { Answer(it.id, "A Sunday long run, then dosa") }

    private fun profile(
        name: String,
        gender: Gender = Gender.WOMAN,
        looking: LookingFor = LookingFor.RELATIONSHIP,
        hobbies: List<String> = listOf("running", "books", "pottery", "chess", "cooking"),
        city: String = "pune",
        birth: String = "1997-03-14",
        religion: Religion? = null,
    ) = ProfileInput(name, birth, gender, looking, religion, city, hobbies, answers)

    private suspend fun HttpClient.signUp(email: String, password: String = "bouldering at 7"): AuthReply {
        val res = post("/api/auth/signup") { json(SignUp(email, password)) }
        assertEquals(HttpStatusCode.OK, res.status, res.bodyAsText())
        return res.body()
    }

    private suspend fun HttpClient.upload(token: String, bytes: ByteArray = testJpeg()): HttpResponse =
        post("/api/me/photos") { bearerAuth(token); contentType(ContentType.Image.JPEG); setBody(bytes) }

    /** A complete user: account, four photos, profile and filters. Returns (token, userId). */
    private suspend fun HttpClient.user(
        email: String,
        p: ProfileInput,
        showMe: List<Gender> = listOf(if (p.gender == Gender.WOMAN) Gender.MAN else Gender.WOMAN),
        filters: Filters? = null,
    ): Pair<String, String> {
        val a = signUp(email)
        repeat(SocialLimits.PHOTOS_MIN) { assertEquals(HttpStatusCode.OK, upload(a.token).status) }
        val res = put("/api/me/profile") { bearerAuth(a.token); json(p) }
        assertEquals(HttpStatusCode.OK, res.status, res.bodyAsText())
        val f = filters ?: res.body<Me>().filters.copy(genders = showMe)
        assertEquals(HttpStatusCode.OK, put("/api/me/filters") { bearerAuth(a.token); json(f) }.status)
        return a.token to a.userId
    }

    private suspend fun HttpClient.deck(token: String): Deck = get("/api/discover") { bearerAuth(token) }.body()

    private suspend fun HttpClient.swipe(token: String, to: String, like: Boolean): SwipeReply {
        val res = post("/api/swipes") { bearerAuth(token); json(SwipeInput(to, like)) }
        assertEquals(HttpStatusCode.OK, res.status, res.bodyAsText())
        return res.body()
    }

    private fun plan(title: String = "Saturday long run", hobby: String = "running", capacity: Int = 4, inHours: Long = 30) =
        PlanInput(hobby, title, clock.now.plus(Duration.ofHours(inHours)).toString(), "Koregaon Park", "Gate 3, by the lake", capacity, "Easy pace")

    @Test
    fun landing_page_and_health_without_a_database() {
        val landing = services(config(databaseUrl = null), clock.view())
        run(landing) { c ->
            assertEquals("ok", c.get("/healthz").bodyAsText())
            assertTrue("Choicky" in c.get("/").bodyAsText())
            val font = c.get("/fonts/inter_regular.otf")
            assertEquals(HttpStatusCode.OK, font.status)
            assertEquals("font/otf", font.headers["Content-Type"])
            // Safari only plays a video it can fetch in byte ranges.
            val part = c.get("/img/people.webp") { header(HttpHeaders.Range, "bytes=0-1") }
            assertEquals(HttpStatusCode.PartialContent, part.status)
            assertEquals(2, part.bodyAsBytes().size)
            assertTrue(part.headers[HttpHeaders.ContentRange].orEmpty().startsWith("bytes 0-1/"), part.headers.toString())
            val api = c.get("/api/me") { bearerAuth("x") }
            assertEquals(HttpStatusCode.ServiceUnavailable, api.status)
            assertEquals("no_database", api.error().error)
        }
    }

    @Test
    fun accounts_use_email_and_password() = run { c ->
        assertEquals("weak_password", c.post("/api/auth/signup") { json(SignUp("a@example.com", "password1")) }.error().error)
        assertEquals("bad_email", c.post("/api/auth/signup") { json(SignUp("not an email", "bouldering at 7")) }.error().error)
        val a = c.signUp(" Asha@Example.com ")
        assertFalse(a.hasProfile)
        assertEquals("email_taken", c.post("/api/auth/signup") { json(SignUp("asha@example.com", "another one 9")) }.error().error)
        assertEquals("asha@example.com", c.get("/api/me") { bearerAuth(a.token) }.body<Me>().email)

        val wrong = c.post("/api/auth/signin") { json(SignIn("asha@example.com", "nope nope nope")) }
        assertEquals(HttpStatusCode.Unauthorized, wrong.status)
        assertEquals("wrong_password", wrong.error().error)
        assertEquals("wrong_password", c.post("/api/auth/signin") { json(SignIn("nobody@example.com", "whatever 123")) }.error().error, "same answer for unknown emails")
        val again = c.post("/api/auth/signin") { json(SignIn("ASHA@example.com", "bouldering at 7")) }.body<AuthReply>()
        assertEquals(a.userId, again.userId)

        c.post("/api/auth/logout") { bearerAuth(a.token) }
        assertEquals(HttpStatusCode.Unauthorized, c.get("/api/me") { bearerAuth(a.token) }.status)
        assertEquals(HttpStatusCode.OK, c.get("/api/me") { bearerAuth(again.token) }.status, "other sessions stay")

        val stored = services.db!!.tx { one("SELECT password_hash FROM users WHERE email = 'asha@example.com'") { it.getString(1) } }!!
        assertTrue(stored.startsWith("pbkdf2-sha256$") && "bouldering" !in stored)
    }

    @Test
    fun ten_wrong_passwords_lock_the_account_for_a_while() = run { c ->
        c.signUp("ben@example.com")
        repeat(AuthService.MAX_FAILURES) {
            assertEquals("wrong_password", c.post("/api/auth/signin") { json(SignIn("ben@example.com", "guess $it guess")) }.error().error)
        }
        assertEquals("locked", c.post("/api/auth/signin") { json(SignIn("ben@example.com", "bouldering at 7")) }.error().error)
        clock.now = clock.now.plus(AuthService.LOCKOUT).plusSeconds(1)
        assertEquals(HttpStatusCode.OK, c.post("/api/auth/signin") { json(SignIn("ben@example.com", "bouldering at 7")) }.status)
    }

    @Test
    fun photos_are_reencoded_limited_and_required() = run { c ->
        val a = c.signUp("cara@example.com")
        val notPhoto = c.upload(a.token, "hello".toByteArray())
        assertEquals("photo_unreadable", notPhoto.error().error)
        assertEquals("photo_too_small", c.upload(a.token, testJpeg(200, 200)).error().error)

        val first = c.upload(a.token, testJpeg(3000, 4000, exif = true)).body<PhotoList>()
        val bytes = c.get("/api/photos/${first.ids.single()}") { bearerAuth(a.token) }.readRawBytes()
        assertEquals(0xFF.toByte(), bytes[0])
        assertEquals(0xD8.toByte(), bytes[1])
        assertFalse(String(bytes, Charsets.ISO_8859_1).contains("GPS 18.5204N"), "metadata is stripped")
        val decoded = ImageIO.read(bytes.inputStream())
        assertEquals(SocialLimits.PHOTO_EDGE_MAX, decoded.height, "scaled to the long-edge limit")
        assertEquals(1080, decoded.width)

        val early = c.put("/api/me/profile") { bearerAuth(a.token); json(profile("Cara")) }
        assertEquals("too_few_photos", early.error().error)

        repeat(5) { c.upload(a.token) }
        assertEquals("too_many_photos", c.upload(a.token).error().error)
        val ids = c.get("/api/me") { bearerAuth(a.token) }.body<Me>().photos
        assertEquals(6, ids.size)
        val reordered = c.put("/api/me/photos/order") { bearerAuth(a.token); json(PhotoOrder(ids.reversed())) }.body<PhotoList>()
        assertEquals(ids.reversed(), reordered.ids)

        assertEquals(HttpStatusCode.OK, c.put("/api/me/profile") { bearerAuth(a.token); json(profile("Cara")) }.status)
        c.delete("/api/me/photos/${ids[0]}") { bearerAuth(a.token) }
        c.delete("/api/me/photos/${ids[1]}") { bearerAuth(a.token) }
        assertEquals("too_few_photos", c.delete("/api/me/photos/${ids[2]}") { bearerAuth(a.token) }.error().error, "a finished profile keeps 4")
    }

    @Test
    fun profile_needs_three_hobbies_and_an_adult() = run { c ->
        val a = c.signUp("dev@example.com")
        repeat(4) { c.upload(a.token) }
        val few = c.put("/api/me/profile") { bearerAuth(a.token); json(profile("Dev").copy(hobbies = listOf("chess", "coding"))) }
        assertEquals("invalid_profile", few.error().error)
        val tooMany = c.put("/api/me/profile") { bearerAuth(a.token); json(profile("Dev").copy(answers = answers + answers.first().copy(prompt = "extra"))) }
        assertEquals("invalid_profile", tooMany.error().error)
        val young = c.put("/api/me/profile") { bearerAuth(a.token); json(profile("Dev", birth = "2010-01-01")) }
        assertEquals("invalid_profile", young.error().error)
        val me = c.put("/api/me/profile") { bearerAuth(a.token); json(profile("Dev", birth = "1998-12-07")) }.body<Me>()
        assertEquals(28, me.profile!!.age)
        assertEquals(22, me.filters.ageMin, "filters start a few years either side")
        assertEquals(36, me.filters.ageMax)
        assertEquals(4, me.profile!!.photos.size)
    }

    @Test
    fun a_short_profile_uses_plans_but_not_discover() = run { c ->
        // Sign-up's essentials only: no photos, no prompts, nothing about what they're looking for.
        val short = ProfileInput("Esha", "1997-03-14", Gender.WOMAN, null, null, "pune", listOf("running", "books", "chess"), emptyList())
        val e = c.signUp("esha@example.com")
        val me = c.put("/api/me/profile") { bearerAuth(e.token); json(short) }.body<Me>()
        assertEquals("Esha", me.profile!!.name)
        assertEquals(null, me.profile!!.lookingFor)
        assertEquals("discover_setup", c.get("/api/discover") { bearerAuth(e.token) }.error().error)

        // Plans work straight away.
        val plan = c.post("/api/plans") { bearerAuth(e.token); json(plan()) }
        assertEquals(HttpStatusCode.OK, plan.status)

        // Someone fully set up never sees her in the deck, and can't swipe on her directly.
        val f = c.signUp("fay@example.com")
        repeat(SocialLimits.PHOTOS_MIN) { c.upload(f.token) }
        c.put("/api/me/profile") { bearerAuth(f.token); json(profile("Fay", gender = Gender.MAN)) }
        assertTrue(c.deck(f.token).cards.none { it.id == e.userId })
        assertEquals(HttpStatusCode.NotFound, c.post("/api/swipes") { bearerAuth(f.token); json(SwipeInput(e.userId, true)) }.status)

        // Setting up Discover needs the photos; with them, she's in.
        val early = c.put("/api/me/profile") { bearerAuth(e.token); json(profile("Esha")) }
        assertEquals("too_few_photos", early.error().error)
        repeat(SocialLimits.PHOTOS_MIN) { c.upload(e.token) }
        assertEquals(HttpStatusCode.OK, c.put("/api/me/profile") { bearerAuth(e.token); json(profile("Esha")) }.status)
        assertTrue(c.deck(f.token).cards.any { it.id == e.userId })
    }

    @Test
    fun discovery_respects_every_filter_both_ways() = run { c ->
        val (aarav, _) = c.user("aarav@example.com", profile("Aarav", gender = Gender.MAN, hobbies = listOf("pottery", "bouldering", "chess", "books", "cooking")))
        val (_, meera) = c.user("meera@example.com", profile("Meera", hobbies = listOf("pottery", "bouldering", "yoga", "baking", "trekking")))
        val (_, sana) = c.user("sana@example.com", profile("Sana", hobbies = listOf("running", "yoga", "baking", "trekking", "gym")))
        // Only wants women: Aarav never sees her and she never sees him.
        c.user("tara@example.com", profile("Tara"), showMe = listOf(Gender.WOMAN))
        // Friends only: not shown to someone looking for a relationship.
        c.user("priya@example.com", profile("Priya", looking = LookingFor.FRIENDS))
        // Other city.
        c.user("zoya@example.com", profile("Zoya", city = "mumbai"))
        // Too old for Aarav's starting filters (he's 29: 23 to 37).
        c.user("kiran@example.com", profile("Kiran", birth = "1980-01-01"))
        // A man: not in Aarav's "show me".
        c.user("rohan@example.com", profile("Rohan", gender = Gender.MAN), showMe = listOf(Gender.MAN))

        val deck = c.deck(aarav)
        assertEquals(listOf(meera, sana), deck.cards.map { it.id }, "Meera shares rarer hobbies, so she comes first")
        assertEquals(listOf("pottery", "bouldering"), deck.cards.first().sharedHobbies)
        assertEquals(SocialLimits.PHOTOS_MIN, deck.cards.first().photos.size)
        assertNull(deck.cards.first().distanceKm, "no distance is shown until both share a location")

        // Religion filter: Sana didn't say, so she drops out; Meera says Hindu.
        c.put("/api/me/filters") { bearerAuth(aarav); json(c.get("/api/me") { bearerAuth(aarav) }.body<Me>().filters.copy(religions = listOf(Religion.HINDU))) }
        assertEquals(emptyList(), c.deck(aarav).cards)
        val meeraToken = c.post("/api/auth/signin") { json(SignIn("meera@example.com", "bouldering at 7")) }.body<AuthReply>().token
        c.put("/api/me/profile") { bearerAuth(meeraToken); json(profile("Meera", religion = Religion.HINDU, hobbies = listOf("pottery", "bouldering", "yoga", "baking", "trekking"))) }
        assertEquals(listOf(meera), c.deck(aarav).cards.map { it.id })
        assertEquals("invalid_filters", c.put("/api/me/filters") { bearerAuth(aarav); json(Filters(genders = emptyList())) }.error().error)
    }

    @Test
    fun distance_uses_shared_locations_rounded_to_a_kilometre() = run { c ->
        val (a, _) = c.user("a@example.com", profile("Aarav", gender = Gender.MAN))
        val (b, bId) = c.user("b@example.com", profile("Bela"))
        c.put("/api/me/location") { bearerAuth(a); json(LocationInput(18.53041, 73.84771)) }
        // Measured from Bela's city centre the number would be made up, so none is shown.
        assertNull(c.deck(a).cards.single().distanceKm, "only one of them shared a location")
        c.put("/api/me/location") { bearerAuth(b); json(LocationInput(18.5916, 73.7389)) }
        val card = c.deck(a).cards.single()
        assertEquals(bId, card.id)
        assertEquals(13, card.distanceKm)
        val stored = services.db!!.tx { one("SELECT lat FROM profiles WHERE name = 'Aarav'") { it.getDouble(1) } }
        assertEquals(18.53, stored)
        // Five km or less: Bela drops out.
        c.put("/api/me/filters") { bearerAuth(a); json(c.get("/api/me") { bearerAuth(a) }.body<Me>().filters.copy(maxKm = 5)) }
        assertEquals(emptyList(), c.deck(a).cards)
    }

    @Test
    fun mutual_likes_match_at_once_and_swiped_people_leave_the_deck() = run { c ->
        val (a, aId) = c.user("a@example.com", profile("Aarav", gender = Gender.MAN))
        val (b, bId) = c.user("b@example.com", profile("Bela"))
        val (_, cId) = c.user("c@example.com", profile("Chitra"))

        val first = c.swipe(a, bId, like = true)
        assertNull(first.match)
        assertEquals(SocialLimits.DAILY_LIKES - 1, first.likesLeft)
        assertEquals(listOf(cId), c.deck(a).cards.map { it.id })
        // Bela sees Aarav first because he already liked her.
        assertEquals(aId, c.deck(b).cards.first().id)

        val back = c.swipe(b, aId, like = true)
        val match = assertNotNull(back.match)
        assertEquals(aId, match.other.id)
        assertEquals(SocialLimits.PHOTOS_MIN, match.other.photos.size)
        assertEquals(match.id, c.swipe(b, aId, like = true).match?.id, "a retried swipe answers the same")

        c.swipe(a, cId, like = false)
        assertEquals(emptyList(), c.deck(a).cards)

        val sent = c.post("/api/matches/${match.id}/messages") { bearerAuth(a); json(MessageInput("Pottery on Saturday?")) }.body<Message>()
        val inbox = c.get("/api/matches") { bearerAuth(b) }.body<List<MatchSummary>>().single()
        assertEquals(sent.id, inbox.lastMessage?.id)

        c.delete("/api/matches/${match.id}") { bearerAuth(b) }
        assertEquals(emptyList(), c.get("/api/matches") { bearerAuth(a) }.body<List<MatchSummary>>())
        assertEquals(emptyList(), c.deck(b).cards, "unmatched people don't come back")
    }

    @Test
    fun liking_each_other_at_the_same_moment_still_matches() = run { c ->
        val pairs = (1..8).map { i ->
            val (_, man) = c.user("m$i@example.com", profile("M$i", gender = Gender.MAN))
            val (_, woman) = c.user("w$i@example.com", profile("W$i"))
            UUID.fromString(man) to UUID.fromString(woman)
        }
        val store = services.social!!
        val pool = Executors.newFixedThreadPool(2)
        try {
            for ((man, woman) in pairs) {
                // Both likes leave the gate together, so their transactions overlap.
                val gate = CyclicBarrier(2)
                val a = pool.submit<SwipeReply> { gate.await(); store.swipe(man, SwipeInput(woman.toString(), true)) }
                val b = pool.submit<SwipeReply> { gate.await(); store.swipe(woman, SwipeInput(man.toString(), true)) }
                val replies = listOf(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS))
                assertTrue(replies.any { it.match != null }, "a mutual like made at the same moment must match")
            }
        } finally {
            pool.shutdownNow()
        }
        val matches = services.db!!.tx { one("SELECT count(*) FROM matches") { it.getInt(1) } }
        assertEquals(pairs.size, matches)
    }

    @Test
    fun likes_are_capped_each_day() = run { c ->
        val (a, _) = c.user("a@example.com", profile("Aarav", gender = Gender.MAN))
        val others = (1..3).map { c.user("w$it@example.com", profile("W$it")).second }
        services.db!!.tx {
            // Use up all but one of today's likes.
            val me = one("SELECT id FROM users WHERE email = 'a@example.com'") { it.uuid("id") }!!
            val filler = (1 until SocialLimits.DAILY_LIKES).map {
                one("INSERT INTO users (email) VALUES (?) RETURNING id", "filler$it@example.com") { r -> r.uuid("id") }!!
            }
            filler.forEach { update("INSERT INTO swipes (from_id, to_id, liked, created_at) VALUES (?, ?, true, ?)", me, it, clock.now) }
        }
        assertEquals(0, c.swipe(a, others[0], like = true).likesLeft)
        val over = c.post("/api/swipes") { bearerAuth(a); json(SwipeInput(others[1], true)) }
        assertEquals("daily_limit", over.error().error)
        assertEquals(HttpStatusCode.OK, c.post("/api/swipes") { bearerAuth(a); json(SwipeInput(others[1], false)) }.status, "passing is never capped")
        clock.now = clock.now.plus(Duration.ofDays(1))
        assertEquals(SocialLimits.DAILY_LIKES - 1, c.swipe(a, others[2], like = true).likesLeft)
    }

    @Test
    fun blocking_hides_people_and_their_photos() = run { c ->
        val (a, aId) = c.user("a@example.com", profile("Aarav", gender = Gender.MAN))
        val (b, bId) = c.user("b@example.com", profile("Bela"))
        val photo = c.get("/api/me") { bearerAuth(b) }.body<Me>().photos.first()
        assertEquals(HttpStatusCode.OK, c.get("/api/photos/$photo") { bearerAuth(a) }.status)
        assertEquals(HttpStatusCode.Unauthorized, c.get("/api/photos/$photo").status, "photos need a session")

        c.post("/api/reports") { bearerAuth(b); json(ReportInput(aId, "Rude messages")) }
        assertEquals(emptyList(), c.deck(a).cards)
        assertEquals(emptyList(), c.deck(b).cards)
        assertEquals(HttpStatusCode.NotFound, c.get("/api/photos/$photo") { bearerAuth(a) }.status)
        assertEquals(HttpStatusCode.NotFound, c.get("/api/people/$bId") { bearerAuth(a) }.status)
        assertEquals(HttpStatusCode.NotFound, c.post("/api/swipes") { bearerAuth(a); json(SwipeInput(bId, true)) }.status)
    }

    @Test
    fun plans_capacity_venue_privacy_and_hosting_rules() = run { c ->
        val (host, hostId) = c.user("hana@example.com", profile("Hana"))
        val (b, bId) = c.user("ben@example.com", profile("Ben", gender = Gender.MAN))
        val (d, _) = c.user("dia@example.com", profile("Dia"))
        val (m, _) = c.user("mo@example.com", profile("Mo", city = "mumbai"))

        val created = c.post("/api/plans") { bearerAuth(host); json(plan(capacity = 2)) }.body<PlanDetail>()
        val id = created.plan.id
        assertEquals(1, created.plan.going)
        assertEquals("Gate 3, by the lake", created.plan.venue)

        val seen = c.get("/api/plans") { bearerAuth(b) }.body<List<PlanSummary>>().single()
        assertNull(seen.venue, "venue is hidden until you join")
        assertEquals(emptyList(), c.get("/api/plans/$id") { bearerAuth(b) }.body<PlanDetail>().attendees)
        assertEquals(emptyList(), c.get("/api/plans") { bearerAuth(m) }.body<List<PlanSummary>>(), "other cities don't see it")
        assertEquals(1, c.get("/api/plans?stat=vitality") { bearerAuth(b) }.body<List<PlanSummary>>().size)
        assertEquals(0, c.get("/api/plans?stat=craft") { bearerAuth(b) }.body<List<PlanSummary>>().size)

        val joined = c.post("/api/plans/$id/join") { bearerAuth(b) }.body<PlanDetail>()
        assertEquals("Gate 3, by the lake", joined.plan.venue)
        assertEquals(listOf("Hana", "Ben"), joined.attendees.map { it.name })
        assertEquals("plan_full", c.post("/api/plans/$id/join") { bearerAuth(d) }.error().error)

        assertEquals("host_cannot_leave", c.post("/api/plans/$id/leave") { bearerAuth(host) }.error().error)
        assertEquals(HttpStatusCode.Forbidden, c.post("/api/plans/$id/remove") { bearerAuth(b); json(UserRef(hostId)) }.status)
        val upcoming = c.get("/api/people/$bId") { bearerAuth(host) }.body<PublicProfile>()
        assertEquals("Saturday long run" to null, upcoming.goingTo to upcoming.metAt, "not met yet: the plan hasn't happened")
        c.post("/api/plans/$id/remove") { bearerAuth(host); json(UserRef(bId)) }
        assertEquals(2, c.post("/api/plans/$id/join") { bearerAuth(d) }.body<PlanDetail>().plan.going)

        assertEquals("invalid_plan", c.post("/api/plans") { bearerAuth(host); json(plan(inHours = -1)) }.error().error)
        c.post("/api/plans/$id/cancel") { bearerAuth(host) }
        assertEquals(emptyList(), c.get("/api/plans") { bearerAuth(b) }.body<List<PlanSummary>>())
        assertTrue(c.get("/api/plans?scope=mine") { bearerAuth(d) }.body<List<PlanSummary>>().single().cancelled)
    }

    @Test
    fun nobody_joins_a_plan_with_someone_they_blocked() = run { c ->
        val (host, _) = c.user("hana@example.com", profile("Hana"))
        val (b, bId) = c.user("ben@example.com", profile("Ben", gender = Gender.MAN))
        val (x, _) = c.user("xan@example.com", profile("Xan"))
        val id = c.post("/api/plans") { bearerAuth(host); json(plan()) }.body<PlanDetail>().plan.id
        c.post("/api/plans/$id/join") { bearerAuth(b) }
        c.post("/api/blocks") { bearerAuth(x); json(UserRef(bId)) }
        val res = c.post("/api/plans/$id/join") { bearerAuth(x) }
        assertEquals(HttpStatusCode.NotFound, res.status, "generic: doesn't reveal who blocked whom")

        clock.now = clock.now.plus(Duration.ofHours(31))
        assertEquals("plan_started", c.post("/api/plans/$id/join") { bearerAuth(c.user("late@example.com", profile("Late")).first) }.error().error)
    }

    @Test
    fun deleting_an_account_removes_everything() = run { c ->
        val (a, aId) = c.user("a@example.com", profile("Asha"))
        val (b, bId) = c.user("b@example.com", profile("Ben", gender = Gender.MAN))
        c.swipe(a, bId, like = true)
        assertNotNull(c.swipe(b, aId, like = true).match)
        c.post("/api/plans") { bearerAuth(a); json(plan()) }

        assertEquals(HttpStatusCode.NoContent, c.delete("/api/me") { bearerAuth(a) }.status)
        assertEquals(HttpStatusCode.Unauthorized, c.get("/api/me") { bearerAuth(a) }.status)
        assertEquals(emptyList(), c.get("/api/matches") { bearerAuth(b) }.body<List<MatchSummary>>())
        assertEquals(emptyList(), c.get("/api/plans") { bearerAuth(b) }.body<List<PlanSummary>>())
        val left = services.db!!.tx {
            listOf("users", "profiles", "photos", "swipes", "matches", "plans", "sessions")
                .associateWith { t -> one("SELECT count(*) FROM $t WHERE true") { it.getInt(1) }!! }
        }
        assertEquals(mapOf("users" to 1, "profiles" to 1, "photos" to 4, "swipes" to 0, "matches" to 0, "plans" to 0, "sessions" to 1), left)

        // Only the registration record stays, for 180 days (IT Rules 2021, rule 3(1)(h)).
        fun kept() = services.db!!.tx { query("SELECT user_id, email FROM deleted_accounts") { it.uuid("user_id").toString() to it.getString("email") } }
        assertEquals(listOf(aId to "a@example.com"), kept())
        clock.now = clock.now.plus(Duration.ofDays(179))
        assertEquals(0, services.social!!.purgeDeletedAccounts())
        clock.now = clock.now.plus(Duration.ofDays(2))
        assertEquals(1, services.social!!.purgeDeletedAccounts())
        assertEquals(emptyList(), kept())
        // The address is free again straight away: deleting isn't a ban.
        c.signUp("a@example.com")
    }

    private suspend fun HttpClient.checkIn(token: String, plan: String, present: List<String>): HttpResponse =
        post("/api/plans/$plan/attendance") { bearerAuth(token); json(AttendanceInput(present)) }

    private fun events(): List<Triple<String, String, Double>> = services.db!!.tx {
        query("SELECT user_id, kind, points FROM credit_events ORDER BY id") {
            Triple(it.uuid("user_id").toString(), it.getString("kind"), it.getDouble("points"))
        }
    }

    @Test
    fun updates_tell_what_happened_since_and_nothing_twice() = run { c ->
        val (u, uId) = c.user("una@example.com", profile("Una"))
        val (v, vId) = c.user("ved@example.com", profile("Ved", gender = Gender.MAN))
        val start = clock.now.minusSeconds(1).toString()
        suspend fun updates(token: String, since: String) = c.get("/api/updates?since=$since") { bearerAuth(token) }.body<Updates>()

        c.swipe(v, uId, true)
        val match = c.swipe(u, vId, true).match!!
        c.post("/api/matches/${match.id}/messages") { bearerAuth(v); json(MessageInput("Chess on Sunday?")) }
        c.post("/api/matches/${match.id}/messages") { bearerAuth(v); json(MessageInput("Vaishali at 10?")) }
        c.post("/api/matches/${match.id}/messages") { bearerAuth(u); json(MessageInput("Yes!")) }

        val first = updates(u, start)
        assertEquals(listOf("Ved"), first.matches.map { it.name })
        assertEquals(1, first.messages.size)
        assertEquals(2, first.messages.single().count, "only what the other person sent")
        assertEquals("Vaishali at 10?", first.messages.single().last)
        assertEquals(1, first.likes)

        // Asking again from the server's "now" tells nothing twice.
        clock.now = clock.now.plusSeconds(5)
        val again = updates(u, first.now)
        assertTrue(again.matches.isEmpty() && again.messages.isEmpty() && again.likes == 0)

        // Plans: cancelled by the host, or being removed by them.
        val p1 = c.post("/api/plans") { bearerAuth(v); json(plan(title = "Saturday long run")) }.body<PlanDetail>().plan
        val p2 = c.post("/api/plans") { bearerAuth(v); json(plan(title = "Sunday chess", hobby = "chess")) }.body<PlanDetail>().plan
        c.post("/api/plans/${p1.id}/join") { bearerAuth(u) }
        c.post("/api/plans/${p2.id}/join") { bearerAuth(u) }
        val beforePlans = clock.now.minusSeconds(1).toString()
        clock.now = clock.now.plusSeconds(5)
        c.post("/api/plans/${p1.id}/cancel") { bearerAuth(v) }
        c.post("/api/plans/${p2.id}/remove") { bearerAuth(v); json(UserRef(uId)) }
        val plans = updates(u, beforePlans).plans
        assertEquals(setOf(p1.id to PlanChangeKind.CANCELLED, p2.id to PlanChangeKind.REMOVED), plans.map { it.planId to it.kind }.toSet())
        assertTrue(updates(v, beforePlans).plans.isEmpty(), "the host isn't told about their own changes")

        // Someone blocked is never mentioned.
        c.post("/api/blocks") { bearerAuth(u); json(UserRef(vId)) }
        val blocked = updates(u, start)
        assertTrue(blocked.matches.isEmpty() && blocked.messages.isEmpty() && blocked.likes == 0)
    }

    @Test
    fun a_match_can_be_invited_to_a_plan_you_are_going_to() = run { c ->
        val (u, uId) = c.user("ula@example.com", profile("Ula"))
        val (v, vId) = c.user("vik@example.com", profile("Vik", gender = Gender.MAN))
        val (w, _) = c.user("wes@example.com", profile("Wes", gender = Gender.MAN))
        c.swipe(v, uId, true)
        val match = c.swipe(u, vId, true).match!!
        suspend fun invite(token: String, planId: String, body: String = "") =
            c.post("/api/matches/${match.id}/messages") { bearerAuth(token); json(MessageInput(body, planId)) }

        // Ula hosts a run; an invitation with no words of its own gets a line.
        val run = c.post("/api/plans") { bearerAuth(u); json(plan(title = "Saturday long run", capacity = 2)) }.body<PlanDetail>().plan
        val sent = invite(u, run.id).body<Message>()
        assertEquals("Want to come to Saturday long run?", sent.body)
        assertEquals(run.id, sent.plan?.id)
        assertEquals("Saturday long run", sent.plan?.title)
        val read = c.get("/api/matches/${match.id}/messages") { bearerAuth(v) }.body<List<Message>>().single()
        assertEquals("Koregaon Park", read.plan?.area, "the card shows the public side of the plan")

        // Joining from the card is an ordinary join, and the plan's capacity still holds.
        assertEquals(HttpStatusCode.OK, c.post("/api/plans/${run.id}/join") { bearerAuth(v) }.status)
        assertEquals(HttpStatusCode.Conflict, c.post("/api/plans/${run.id}/join") { bearerAuth(w) }.status, "two places, both taken")

        // Only plans the sender is on, open to everyone, not cancelled or started.
        val theirs = c.post("/api/plans") { bearerAuth(w); json(plan(title = "Chess at the cafe", hobby = "chess")) }.body<PlanDetail>().plan
        assertEquals("invalid_invite", invite(u, theirs.id).error().error, "not on that plan")
        val women = c.post("/api/plans") { bearerAuth(u); json(plan(title = "Pottery night", hobby = "pottery").copy(audience = Audience.WOMEN)) }.body<PlanDetail>().plan
        assertEquals("invalid_invite", invite(u, women.id).error().error, "a women-only plan can't be passed on")
        val soon = c.post("/api/plans") { bearerAuth(u); json(plan(title = "Morning yoga", hobby = "yoga", inHours = 1)) }.body<PlanDetail>().plan
        c.post("/api/plans/${soon.id}/cancel") { bearerAuth(u) }
        assertEquals("invalid_invite", invite(u, soon.id).error().error, "cancelled")
        val later = c.post("/api/plans") { bearerAuth(u); json(plan(title = "Evening ride", hobby = "cycling", inHours = 2)) }.body<PlanDetail>().plan
        clock.now = clock.now.plusSeconds(3 * 3600)
        assertEquals("invalid_invite", invite(u, later.id).error().error, "started")
    }

    @Test
    fun a_shared_plan_link_shows_only_what_is_public() = run { c ->
        val (host, _) = c.user("hana@example.com", profile("Hana"))
        val (guest, _) = c.user("gus@example.com", profile("Gus", gender = Gender.MAN))
        val made = c.post("/api/plans") { bearerAuth(host); json(plan(title = "<b>Run & chat</b>")) }.body<PlanDetail>().plan
        c.post("/api/plans/${made.id}/join") { bearerAuth(guest) }

        val page = c.get("/p/${made.id}")
        assertEquals(HttpStatusCode.OK, page.status)
        val html = page.bodyAsText()
        assertTrue("&lt;b&gt;Run &amp; chat&lt;/b&gt;" in html, "what people typed is escaped")
        assertFalse("<b>Run" in html)
        assertTrue("Koregaon Park" in html && "Hana" in html && "2 of 4" in html)
        assertFalse("Gate 3" in html, "the venue is only for people going")
        assertFalse("Gus" in html, "nor who's going")
        assertTrue("choicky://plan/${made.id}" in html && "og:title" in html && "noindex" in html)

        // Women-only, cancelled, unknown or nonsense: the same "not available" page.
        val women = c.post("/api/plans") { bearerAuth(host); json(plan(title = "Pottery night", hobby = "pottery").copy(audience = Audience.WOMEN)) }.body<PlanDetail>().plan
        assertEquals(HttpStatusCode.NotFound, c.get("/p/${women.id}").status)
        assertFalse("Pottery night" in c.get("/p/${women.id}").bodyAsText())
        c.post("/api/plans/${made.id}/cancel") { bearerAuth(host) }
        assertEquals(HttpStatusCode.NotFound, c.get("/p/${made.id}").status)
        assertEquals(HttpStatusCode.NotFound, c.get("/p/${java.util.UUID.randomUUID()}").status)
        assertEquals(HttpStatusCode.NotFound, c.get("/p/not-a-plan").status)
    }

    @Test
    fun women_only_plans_are_only_for_women() = run { c ->
        val (w, _) = c.user("wren@example.com", profile("Wren"))
        val (w2, _) = c.user("ira@example.com", profile("Ira"))
        val (m, _) = c.user("max@example.com", profile("Max", gender = Gender.MAN))
        val (nb, _) = c.user("sky@example.com", profile("Sky", gender = Gender.NONBINARY))
        val womenOnly = plan(title = "Pottery night", hobby = "pottery", inHours = 24 * 40).copy(audience = Audience.WOMEN)

        assertEquals("women_only", c.post("/api/plans") { bearerAuth(m); json(womenOnly) }.error().error)
        val created = c.post("/api/plans") { bearerAuth(w); json(womenOnly) }.body<PlanDetail>().plan
        assertEquals(Audience.WOMEN, created.audience)
        val id = created.id
        for (t in listOf(m, nb)) {
            assertEquals(emptyList(), c.get("/api/plans") { bearerAuth(t) }.body<List<PlanSummary>>(), "not listed")
            assertEquals(HttpStatusCode.NotFound, c.get("/api/plans/$id") { bearerAuth(t) }.status, "not even by id")
            assertEquals(HttpStatusCode.NotFound, c.post("/api/plans/$id/join") { bearerAuth(t) }.status)
        }
        assertEquals(listOf(id), c.get("/api/plans") { bearerAuth(w2) }.body<List<PlanSummary>>().map { it.id })
        assertTrue(c.post("/api/plans/$id/join") { bearerAuth(w2) }.body<PlanDetail>().plan.joined)

        // Changing gender away from woman leaves the plan; changing back waits 30 days.
        assertEquals(HttpStatusCode.OK, c.put("/api/me/profile") { bearerAuth(w2); json(profile("Ira", gender = Gender.MAN)) }.status)
        assertEquals(1, c.get("/api/plans/$id") { bearerAuth(w) }.body<PlanDetail>().plan.going)
        c.put("/api/me/profile") { bearerAuth(w2); json(profile("Ira")) }
        assertEquals("women_only_wait", c.post("/api/plans/$id/join") { bearerAuth(w2) }.error().error)
        assertEquals("women_only_wait", c.post("/api/plans") { bearerAuth(w2); json(womenOnly) }.error().error)
        assertEquals(emptyList(), c.get("/api/plans") { bearerAuth(w2) }.body<List<PlanSummary>>())
        clock.now = clock.now.plus(Duration.ofDays(31))
        assertTrue(c.post("/api/plans/$id/join") { bearerAuth(w2) }.body<PlanDetail>().plan.joined)

        // A host who is no longer a woman can't keep hosting one: it's cancelled, at no cost to her credit.
        c.put("/api/me/profile") { bearerAuth(w); json(profile("Wren", gender = Gender.NONBINARY)) }
        assertTrue(c.get("/api/plans/$id") { bearerAuth(w2) }.body<PlanDetail>().plan.cancelled)
        assertEquals(emptyList(), events())
    }

    @Test
    fun saying_who_came_turns_into_credit_once_check_in_closes() = run { c ->
        val (h, hId) = c.user("hana@example.com", profile("Hana"))
        val guests = (1..5).map { c.user("g$it@example.com", profile("G$it")) }
        val id = c.post("/api/plans") { bearerAuth(h); json(plan(capacity = 6, inHours = 2)) }.body<PlanDetail>().plan.id
        guests.forEach { (t, _) -> assertTrue(c.post("/api/plans/$id/join") { bearerAuth(t) }.body<PlanDetail>().plan.joined) }
        val (ghost, ghostId) = guests.last()
        val came = listOf(h to hId) + guests.dropLast(1)
        val cameIds = came.map { it.second }

        assertEquals("check_in_not_open", c.checkIn(h, id, cameIds).error().error)
        clock.now = clock.now.plus(Duration.ofHours(3))
        assertEquals("plan_started", c.post("/api/plans/$id/leave") { bearerAuth(ghost) }.error().error, "too late to leave: you went or you didn't")
        assertEquals("plan_started", c.post("/api/plans/$id/cancel") { bearerAuth(h) }.error().error)
        assertTrue(c.get("/api/plans?scope=mine") { bearerAuth(h) }.body<List<PlanSummary>>().single().checkInOpen, "still listed, to check in")
        came.forEach { (t, me) -> assertEquals(HttpStatusCode.OK, c.checkIn(t, id, cameIds - me).status) }
        // Someone who didn't come ticks everyone, themselves included. Nobody ticked them, so their ticks don't count.
        c.checkIn(ghost, id, cameIds + ghostId)
        assertEquals(HttpStatusCode.BadRequest, c.checkIn(h, id, listOf(UUID.randomUUID().toString())).status)
        assertEquals((cameIds - hId).toSet(), c.get("/api/plans/$id") { bearerAuth(h) }.body<PlanDetail>().marked.toSet())

        assertEquals(0, services.plans!!.settle(), "check-in stays open for 72 hours")
        clock.now = clock.now.plus(Duration.ofHours(72))
        assertEquals(1, services.plans!!.settle())
        assertEquals(0, services.plans!!.settle(), "a plan settles once")
        assertEquals("check_in_closed", c.checkIn(h, id, cameIds).error().error)
        assertEquals(emptyList(), c.get("/api/plans?scope=mine") { bearerAuth(h) }.body<List<PlanSummary>>())

        // Five verified, all strangers to each other: a full-size group, all new faces, but a circle of only
        // four so far. Credit for each, the host's bonus, and one no-show.
        val first = Credit.breadth(4)
        val e = events()
        assertEquals(cameIds.toSet(), e.filter { it.second == "ATTENDED" && it.third == Credit.ATTENDED * first }.map { it.first }.toSet())
        assertEquals(listOf(Triple(hId, "HOSTED", Credit.HOSTED * first)), e.filter { it.second == "HOSTED" })
        assertEquals(listOf(Triple(ghostId, "NO_SHOW", Credit.NO_SHOW)), e.filter { it.second == "NO_SHOW" })
        assertEquals(7, e.size)

        // The same group again a week later earns half, and the circle hasn't grown: credit is for meeting
        // people, and a closed ring vouching for itself never gets far.
        val again = c.post("/api/plans") { bearerAuth(h); json(plan(title = "Run again", capacity = 6, inHours = 24 * 7)) }.body<PlanDetail>().plan.id
        came.drop(1).forEach { (t, _) -> c.post("/api/plans/$again/join") { bearerAuth(t) } }
        clock.now = clock.now.plus(Duration.ofDays(7))
        came.forEach { (t, me) -> c.checkIn(t, again, cameIds - me) }
        clock.now = clock.now.plus(Duration.ofHours(73))
        services.plans!!.settle()
        val second = events().drop(7).filter { it.second == "ATTENDED" }
        assertEquals(5, second.size)
        assertTrue(second.all { it.third == Credit.ATTENDED * 0.5 * first }, "$second")
    }

    @Test
    fun turning_up_lifts_you_and_matches_made_at_plans_earn_more() = run { c ->
        val (v, vId) = c.user("vik@example.com", profile("Vik", gender = Gender.MAN))
        val (_, aId) = c.user("asha@example.com", profile("Asha"))
        val (_, bId) = c.user("bela@example.com", profile("Bela"))
        val before = c.deck(v).cards.map { it.id }
        assertEquals(setOf(aId, bId), before.toSet())

        // Identical profiles. The one ranked second keeps turning up; the one ranked first didn't, once.
        services.db!!.tx {
            credit(UUID.fromString(before[1]), CreditKind.ATTENDED, "test:1", clock.now)
            credit(UUID.fromString(before[0]), CreditKind.NO_SHOW, "test:2", clock.now)
        }
        assertEquals(before.reversed(), c.deck(v).cards.map { it.id })
        // The score itself is never sent anywhere.
        assertFalse("credit" in c.get("/api/discover") { bearerAuth(v) }.bodyAsText())
        assertFalse("credit" in c.get("/api/me") { bearerAuth(v) }.bodyAsText())

        // A plan of five where everyone came.
        val (host, hostId) = c.user("cara@example.com", profile("Cara"))
        val others = (1..2).map { c.user("o$it@example.com", profile("O$it", gender = Gender.MAN)) }
        val id = c.post("/api/plans") { bearerAuth(host); json(plan(title = "Board games at Pagdandi", hobby = "chess", capacity = 6, inHours = 2)) }.body<PlanDetail>().plan.id
        val members = listOf(host to hostId, v to vId) + others
        members.drop(1).forEach { (t, _) -> c.post("/api/plans/$id/join") { bearerAuth(t) } }
        assertEquals("Board games at Pagdandi", c.get("/api/people/$hostId") { bearerAuth(v) }.body<PublicProfile>().goingTo)
        clock.now = clock.now.plus(Duration.ofHours(3))
        members.forEach { (t, me) -> c.checkIn(t, id, members.map { it.second } - me) }
        assertEquals("Board games at Pagdandi", c.get("/api/people/$hostId") { bearerAuth(v) }.body<PublicProfile>().metAt, "verified before settling")
        clock.now = clock.now.plus(Duration.ofHours(72))
        services.plans!!.settle()

        // Met at a plan: she comes first in his deck, and matching earns both of them more credit.
        assertEquals(hostId, c.deck(v).cards.first().id)
        c.swipe(v, hostId, like = true)
        assertNotNull(c.swipe(host, vId, like = true).match)
        val rewards = events().filter { it.second == "PLAN_MATCH" }
        assertEquals(setOf(vId, hostId), rewards.map { it.first }.toSet())
        assertTrue(rewards.all { it.third == Credit.PLAN_MATCH })
        // An ordinary match earns nothing.
        val (w, wId) = c.user("wen@example.com", profile("Wen"))
        c.swipe(v, wId, like = true)
        assertNotNull(c.swipe(w, vId, like = true).match)
        assertEquals(2, events().count { it.second == "PLAN_MATCH" })
    }

    @Test
    fun leaving_or_cancelling_late_and_reports_from_people_you_met_cost_credit() = run { c ->
        val (h, hId) = c.user("hana@example.com", profile("Hana"))
        val (g, gId) = c.user("gia@example.com", profile("Gia"))
        val (stranger, _) = c.user("sam@example.com", profile("Sam", gender = Gender.MAN))
        suspend fun host(title: String, hours: Long) =
            c.post("/api/plans") { bearerAuth(h); json(plan(title = title, inHours = hours)) }.body<PlanDetail>().plan.id

        val early = host("Early one", 30)
        c.post("/api/plans/$early/join") { bearerAuth(g) }
        c.post("/api/plans/$early/leave") { bearerAuth(g) }
        val soon = host("Soon one", 1)
        repeat(2) {
            c.post("/api/plans/$soon/join") { bearerAuth(g) }
            c.post("/api/plans/$soon/leave") { bearerAuth(g) }
        }
        c.post("/api/plans/$soon/cancel") { bearerAuth(h) } // nobody else going: free
        c.post("/api/plans/$early/join") { bearerAuth(g) }
        c.post("/api/plans/$early/cancel") { bearerAuth(h) } // 30 hours ahead: free
        val tonight = host("Tonight", 5)
        c.post("/api/plans/$tonight/join") { bearerAuth(g) }
        c.post("/api/plans/$tonight/cancel") { bearerAuth(h) }
        assertEquals(listOf(Triple(gId, "LATE_LEAVE", Credit.LATE_LEAVE), Triple(hId, "LATE_CANCEL", Credit.LATE_CANCEL)), events())

        // A stranger's report blocks but costs nothing; one from someone she shared a plan with costs, once per reporter.
        c.post("/api/reports") { bearerAuth(stranger); json(ReportInput(hId, "Fake profile")) }
        repeat(2) { c.post("/api/reports") { bearerAuth(g); json(ReportInput(hId, "Rude at the meetup")) } }
        assertEquals(listOf(Triple(hId, "REPORTED", Credit.REPORTED)), events().filter { it.second == "REPORTED" })
    }

    // ---------------------------------------------------------------- admin console

    @Test
    fun admin_console_is_off_without_a_long_enough_token() {
        val off = services(config(adminToken = null), clock.view())
        try {
            run(off) { c ->
                val res = c.get("/api/admin/vitals") { bearerAuth(ADMIN) }
                assertEquals(HttpStatusCode.NotFound, res.status)
                assertEquals("admin_off", res.error().error)
            }
        } finally {
            off.db?.close()
        }
        val short = services(config(adminToken = "too-short"), clock.view())
        assertNull(short.adminKey)
        short.db?.close()
    }

    @Test
    fun admin_needs_the_right_key() = run { c ->
        assertEquals(HttpStatusCode.Unauthorized, c.get("/api/admin/vitals").status)
        assertEquals(HttpStatusCode.Unauthorized, c.get("/api/admin/vitals") { bearerAuth(ADMIN + "x") }.status)
        val (user, _) = c.user("asha@example.com", profile("Asha"))
        assertEquals(HttpStatusCode.Unauthorized, c.get("/api/admin/users") { bearerAuth(user) }.status, "a member's token isn't an admin key")
        assertEquals(HttpStatusCode.OK, c.get("/api/admin/vitals") { bearerAuth(ADMIN) }.status)
    }

    @Test
    fun admin_vitals_work_without_a_database() {
        val landing = services(config(databaseUrl = null), clock.view())
        run(landing) { c ->
            val v = c.get("/api/admin/vitals") { bearerAuth(ADMIN) }.body<AdminVitals>()
            assertEquals("no_database", v.server.status)
            assertNull(v.counts)
            assertEquals("no_database", c.get("/api/admin/users") { bearerAuth(ADMIN) }.error().error)
        }
    }

    @Test
    fun admin_sees_vitals_people_plans_and_reports_but_never_messages() = run { c ->
        val (a, aId) = c.user("asha@example.com", profile("Asha"))
        val (b, bId) = c.user("ben@example.com", profile("Ben", gender = Gender.MAN))
        c.swipe(a, bId, like = true)
        val match = assertNotNull(c.swipe(b, aId, like = true).match)
        c.post("/api/matches/${match.id}/messages") { bearerAuth(a); json(MessageInput("A secret only Ben should read")) }
        c.post("/api/plans") { bearerAuth(a); json(plan()) }

        val v = c.get("/api/admin/vitals") { bearerAuth(ADMIN) }.body<AdminVitals>()
        assertEquals("ok", v.server.status)
        val n = assertNotNull(v.counts)
        assertEquals(2, n.accounts)
        assertEquals(2, n.completeProfiles)
        assertEquals(1, n.matches)
        assertEquals(1, n.messages)
        assertEquals(1, n.plansUpcoming)
        assertNotNull(v.database).also { assertTrue(it.schemaVersion >= 5) }

        // Swipes are dated by the app's clock, so they land on "today" in the series.
        val series = c.get("/api/admin/series?days=7") { bearerAuth(ADMIN) }.body<AdminSeries>()
        assertEquals(7, series.swipes.size)
        assertEquals(2, series.swipes.last().n)

        // Reporting also blocks, which ends the match; the report itself stays visible.
        c.post("/api/reports") { bearerAuth(b); json(ReportInput(aId, "=HYPERLINK(\"x\")")) }
        assertEquals(1, c.get("/api/admin/vitals") { bearerAuth(ADMIN) }.body<AdminVitals>().counts!!.reports)
        assertEquals("Pune", c.get("/api/admin/breakdowns") { bearerAuth(ADMIN) }.body<AdminBreakdowns>().cities.single().label)

        val found = c.get("/api/admin/users?q=ASHA") { bearerAuth(ADMIN) }.body<AdminPage<AdminUser>>()
        assertEquals(1, found.total)
        assertEquals("asha@example.com", found.rows.single().email)
        assertTrue(found.rows.single().credit < 50.0, "a report from her match cost her credit")
        val detail = c.get("/api/admin/users/$aId") { bearerAuth(ADMIN) }
        val text = detail.bodyAsText()
        assertFalse("secret only Ben" in text, "message contents never reach the admin")
        assertFalse("pbkdf2" in text, "nor password hashes")
        val d = detail.body<AdminUserDetail>()
        assertEquals(4, d.photos.size)
        assertEquals(1, d.plans.size)
        assertEquals(1, d.reports.size)
        assertEquals(HttpStatusCode.OK, c.get("/api/admin/photos/${d.photos.first()}") { bearerAuth(ADMIN) }.status)

        assertEquals(1, c.get("/api/admin/plans?when=upcoming") { bearerAuth(ADMIN) }.body<AdminPage<AdminPlan>>().total)
        val csv = c.get("/api/admin/export/reports.csv") { bearerAuth(ADMIN) }
        assertTrue(csv.headers[HttpHeaders.ContentDisposition].orEmpty().contains("choicky-reports-"))
        assertTrue("'=HYPERLINK" in csv.bodyAsText(), "a formula from a member stays text in a spreadsheet")
        assertEquals(HttpStatusCode.NotFound, c.get("/api/admin/export/secrets.csv") { bearerAuth(ADMIN) }.status)

        // Removing a photo, then the account (which keeps only the 180-day registration record).
        assertEquals(HttpStatusCode.NoContent, c.delete("/api/admin/photos/${d.photos.first()}") { bearerAuth(ADMIN) }.status)
        assertEquals(3, c.get("/api/admin/users/$aId") { bearerAuth(ADMIN) }.body<AdminUserDetail>().photos.size)
        assertEquals(HttpStatusCode.NoContent, c.delete("/api/admin/users/$aId") { bearerAuth(ADMIN) }.status)
        assertEquals(HttpStatusCode.Unauthorized, c.get("/api/me") { bearerAuth(a) }.status)
        assertEquals(1, c.get("/api/admin/vitals") { bearerAuth(ADMIN) }.body<AdminVitals>().counts!!.deletedAccountsKept)
    }

    @Test
    fun csv_quotes_and_defuses_cells() {
        assertEquals("a,b\r\n\"x, y\",'=1+1\r\n\"say \"\"hi\"\"\",-5\r\n", csv(listOf("a", "b"), listOf(listOf("x, y", "=1+1"), listOf("say \"hi\"", -5))))
    }
}
