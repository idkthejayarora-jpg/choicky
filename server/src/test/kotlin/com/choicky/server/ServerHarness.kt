package com.choicky.server

import com.choicky.core.social.Answer
import com.choicky.core.social.ApiError
import com.choicky.core.social.AttendanceInput
import com.choicky.core.social.AuthReply
import com.choicky.core.social.Deck
import com.choicky.core.social.Filters
import com.choicky.core.social.Gender
import com.choicky.core.social.LookingFor
import com.choicky.core.social.Me
import com.choicky.core.social.PlanInput
import com.choicky.core.social.ProfileInput
import com.choicky.core.social.Prompts
import com.choicky.core.social.Religion
import com.choicky.core.social.SignUp
import com.choicky.core.social.SocialLimits
import com.choicky.core.social.SwipeInput
import com.choicky.core.social.SwipeReply
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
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
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.assertEquals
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

internal const val ADMIN = "test-admin-key-0123456789abcdef"

/**
 * A real server over a fresh Postgres schema for every test, a clock the test moves, and the
 * few steps every story starts with: signing up, a finished profile, a plan, checking in.
 */
abstract class ServerHarness {
    protected val dbUrl = System.getenv("TEST_DATABASE_URL").orEmpty()
    protected val clock = TestClock(Instant.parse("2026-12-07T06:00:00Z"))
    protected lateinit var services: Services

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
        mail.clear()
        services = services(config(), clock.view(), mailer(), pusher())
    }

    /** What was emailed, as (to, subject, text). */
    protected val mail = mutableListOf<Triple<String, String, String>>()

    /** Tests about email return one that adds to [mail]; the rest run as a server without email. */
    protected open fun mailer(): Mailer? = null

    /** Tests about push return one that remembers who it was told to knock on. */
    protected open fun pusher(): PushSender? = null

    @AfterTest
    fun tearDown() {
        if (::services.isInitialized) services.db?.close()
    }

    protected fun config(databaseUrl: String? = dbUrl, adminToken: String? = ADMIN, open: Set<String> = setOf("pune", "delhi_ncr", "mumbai")) = Config(
        port = 0,
        databaseUrl = databaseUrl,
        zone = ZoneOffset.UTC,
        siteDir = File("../web/site"),
        fontsDir = File("../app/src/main/res/font"),
        passwordIterations = 1_000,
        adminToken = adminToken,
        // Stories are set in Pune unless they're about where Choicky is open.
        openCities = open,
    )

    protected fun run(s: Services? = null, block: suspend ApplicationTestBuilder.(HttpClient) -> Unit) = testApplication {
        application { choicky(s ?: services) }
        val client = createClient { install(ContentNegotiation) { json(apiJson) } }
        block(client)
    }

    protected fun HttpRequestBuilder.json(body: Any) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }

    protected suspend fun HttpResponse.error(): ApiError = body()

    protected val answers = Prompts.all.take(3).map { Answer(it.id, "A Sunday long run, then dosa") }

    protected fun profile(
        name: String,
        gender: Gender = Gender.WOMAN,
        looking: LookingFor = LookingFor.RELATIONSHIP,
        hobbies: List<String> = listOf("running", "books", "pottery", "chess", "cooking"),
        city: String = "pune",
        birth: String = "1997-03-14",
        religion: Religion? = null,
    ) = ProfileInput(name, birth, gender, looking, religion, city, hobbies, answers)

    protected suspend fun HttpClient.signUp(email: String, password: String = "bouldering at 7"): AuthReply {
        val res = post("/api/auth/signup") { json(SignUp(email, password)) }
        assertEquals(HttpStatusCode.OK, res.status, res.bodyAsText())
        return res.body()
    }

    protected suspend fun HttpClient.upload(token: String, bytes: ByteArray = testJpeg()): HttpResponse =
        post("/api/me/photos") { bearerAuth(token); contentType(ContentType.Image.JPEG); setBody(bytes) }

    /** A complete user: account, four photos, profile and filters. Returns (token, userId). */
    protected suspend fun HttpClient.user(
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

    protected suspend fun HttpClient.deck(token: String): Deck = get("/api/discover") { bearerAuth(token) }.body()

    protected suspend fun HttpClient.swipe(token: String, to: String, like: Boolean): SwipeReply {
        val res = post("/api/swipes") { bearerAuth(token); json(SwipeInput(to, like)) }
        assertEquals(HttpStatusCode.OK, res.status, res.bodyAsText())
        return res.body()
    }

    protected fun plan(title: String = "Saturday long run", hobby: String = "running", capacity: Int = 4, inHours: Long = 30) =
        PlanInput(hobby, title, clock.now.plus(Duration.ofHours(inHours)).toString(), "Koregaon Park", "Gate 3, by the lake", capacity, "Easy pace")

    protected suspend fun HttpClient.checkIn(token: String, plan: String, present: List<String>): HttpResponse =
        post("/api/plans/$plan/attendance") { bearerAuth(token); json(AttendanceInput(present)) }

    protected fun events(): List<Triple<String, String, Double>> = services.db!!.tx {
        query("SELECT user_id, kind, points FROM credit_events ORDER BY id") {
            Triple(it.uuid("user_id").toString(), it.getString("kind"), it.getDouble("points"))
        }
    }
}
