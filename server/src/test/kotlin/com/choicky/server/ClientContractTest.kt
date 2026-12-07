package com.choicky.server

import com.choicky.app.net.MemoryPrefs
import com.choicky.app.net.SocialController
import com.choicky.app.net.SocialPhase
import com.choicky.app.net.SocialState
import com.choicky.core.Stat
import com.choicky.core.social.Answer
import com.choicky.core.social.Gender
import com.choicky.core.social.LocationInput
import com.choicky.core.social.LookingFor
import com.choicky.core.social.PlanInput
import com.choicky.core.social.ProfileInput
import com.choicky.core.social.Prompts
import com.choicky.core.social.SocialLimits
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import java.awt.Color
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assumptions.assumeTrue

/**
 * The app's own client code (app/…/net, compiled into this test) against the
 * real server on a real port: if a route, a method or a field disagrees, this
 * fails before any phone sees it.
 */
class ClientContractTest {
    private val dbUrl = System.getenv("TEST_DATABASE_URL").orEmpty()
    private lateinit var services: Services
    private lateinit var server: EmbeddedServer<*, *>
    private lateinit var base: String
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @BeforeTest
    fun setUp() {
        if (dbUrl.isEmpty()) {
            if (System.getenv("CI") == "true") fail("TEST_DATABASE_URL must be set in CI")
            assumeTrue(false, "TEST_DATABASE_URL not set: skipping")
        }
        Db.connect(DbUrl.parse(dbUrl), poolSize = 1).use { db ->
            db.tx {
                update("DROP SCHEMA public CASCADE")
                update("CREATE SCHEMA public")
            }
        }
        services = services(
            Config(0, dbUrl, ZoneOffset.UTC, siteDir = null, fontsDir = File("missing"), passwordIterations = 1_000),
        )
        server = embeddedServer(CIO, port = 0, host = "127.0.0.1") { choicky(services) }.start(wait = false)
        val port = runBlocking { server.engine.resolvedConnectors().first().port }
        base = "http://127.0.0.1:$port"
    }

    @AfterTest
    fun tearDown() {
        scope.cancel()
        if (::server.isInitialized) server.stop(100, 500)
        if (::services.isInitialized) services.db?.close()
    }

    private fun SocialController.await(what: String, ok: (SocialState) -> Boolean): SocialState = runBlocking {
        try {
            withTimeout(10_000) { state.first(ok) }
        } catch (e: Exception) {
            fail("timed out waiting for $what; state was ${state.value.phase}, notice=${state.value.notice}")
        }
    }

    private fun profile(name: String, gender: Gender, hobbies: List<String>) = ProfileInput(
        name, "1996-08-21", gender, LookingFor.RELATIONSHIP, null, "pune", hobbies,
        Prompts.all.take(3).map { Answer(it.id, "Bouldering, by a mile") },
    )

    /** A fresh controller taken through sign-up the way the app does it: account, photos, then profile. */
    private fun signedUp(email: String, p: ProfileInput, showMe: Gender): Pair<SocialController, MemoryPrefs> {
        val prefs = MemoryPrefs()
        val c = SocialController(base, prefs, scope, Dispatchers.IO, pollMillis = 150)
        c.await("signed out") { it.phase == SocialPhase.SignedOut }
        c.signUp(email, "bouldering at 7")
        c.await("profile step") { it.phase == SocialPhase.NeedsProfile }
        assertNotNull(prefs.token)
        repeat(SocialLimits.PHOTOS_MIN) { i -> c.uploadPhoto(testJpeg(color = Color(40 * i, 90, 160))) }
        c.await("photos") { it.photos.size == SocialLimits.PHOTOS_MIN && it.uploading == 0 }
        c.finishProfile(p, listOf(showMe), LocationInput(18.5204, 73.8567))
        val ready = c.await("ready") { it.phase == SocialPhase.Ready && it.deckLoaded }
        assertEquals(p.name, ready.me?.profile?.name)
        assertEquals(listOf(showMe), ready.filters.genders)
        assertTrue(ready.me!!.located)
        return c to prefs
    }

    @Test
    fun two_people_match_by_swiping_then_chat_and_plan() {
        val (asha, _) = signedUp("asha@example.com", profile("Asha", Gender.WOMAN, listOf("bouldering", "books", "pottery", "chess", "yoga")), Gender.MAN)
        val (ben, _) = signedUp("ben@example.com", profile("Ben", Gender.MAN, listOf("bouldering", "chess", "cooking", "running", "gym")), Gender.WOMAN)

        // Ben signed up second, so Asha is already in his deck. Asha's deck was loaded before Ben existed.
        val card = ben.state.value.deck.single()
        assertEquals("Asha", card.name)
        assertEquals(listOf("bouldering", "chess"), card.sharedHobbies)
        assertEquals(SocialLimits.PHOTOS_MIN, card.photos.size)
        assertEquals(0xD8.toByte(), ben.photo(card.photos.first())[1], "photos load with the session token")

        ben.swipe(card.id, like = true)
        ben.await("liked") { it.deck.isEmpty() && it.likesLeft == SocialLimits.DAILY_LIKES - 1 }
        assertNull(ben.state.value.newMatch)

        asha.refreshDeck()
        val benCard = asha.await("ben in deck") { it.deck.isNotEmpty() }.deck.single()
        asha.swipe(benCard.id, like = true)
        val matched = asha.await("match") { it.newMatch != null }
        assertEquals("Ben", matched.newMatch!!.other.name)
        assertEquals(1, matched.newMatches.size)
        asha.dismissMatch()
        val match = asha.state.value.matches.single()

        // Chat: Asha's open thread picks up Ben's message by polling.
        asha.openThread(match.id)
        ben.refreshChats()
        ben.await("ben sees match") { it.matches.size == 1 }
        ben.send(match.id, "Bring chalk?")
        asha.await("message arrives") { it.threads[match.id]?.any { m -> m.body == "Bring chalk?" } == true }
        assertEquals(1, asha.state.value.conversations.size, "a message moves the match into conversations")
        asha.send(match.id, "Always")
        ben.openThread(match.id)
        ben.await("reply arrives") { it.threads[match.id]?.map { m -> m.body } == listOf("Bring chalk?", "Always") }
        asha.closeThread(match.id)
        ben.closeThread(match.id)

        // Plans still work alongside: Asha hosts, Ben finds it under Vitality and joins.
        val starts = Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MINUTES)
        asha.hostPlan(PlanInput("bouldering", "Thursday bouldering", starts.toString(), "Baner", "Boulder Box, 2nd floor", 6))
        asha.await("hosted") { it.openPlan?.plan?.title == "Thursday bouldering" && it.myPlans.size == 1 }
        ben.refreshPlans(Stat.VITALITY)
        val listed = ben.await("plan listed") { it.plans.size == 1 }.plans.single()
        assertNull(listed.venue)
        ben.joinPlan(listed.id)
        val joined = ben.await("joined") { it.openPlan?.plan?.joined == true }
        assertEquals("Boulder Box, 2nd floor", joined.openPlan!!.plan.venue)
        assertEquals(listed.id, ben.state.value.nextPlan?.id)

        // Ben blocks Asha: the match disappears from both sides.
        ben.block(card.id)
        ben.await("blocked") { it.matches.isEmpty() && it.notice?.text?.startsWith("Blocked") == true }
        asha.refreshChats()
        asha.await("asha's side cleared") { it.matches.isEmpty() }
    }

    @Test
    fun accounts_sign_in_sign_out_and_delete() {
        val prefs = MemoryPrefs(token = "not-a-real-token")
        val c = SocialController(base, prefs, scope, Dispatchers.IO)
        val out = c.await("signed out after 401") { it.phase == SocialPhase.SignedOut && it.notice != null }
        assertTrue(out.notice!!.error)
        assertNull(prefs.token)

        // A half-finished sign-up resumes at the profile step, with its photos kept.
        c.signUp("cara@example.com", "pottery and chai")
        c.await("profile step") { it.phase == SocialPhase.NeedsProfile }
        c.uploadPhoto(testJpeg())
        c.await("one photo") { it.photos.size == 1 && it.uploading == 0 }
        c.signOut()
        c.await("signed out") { it.phase == SocialPhase.SignedOut }
        c.signIn("cara@example.com", "wrong password here")
        assertEquals("That email and password don't match.", c.await("wrong") { it.notice != null }.notice!!.text)
        c.dismissNotice()
        c.signIn("CARA@example.com", "pottery and chai")
        assertEquals(1, c.await("back at profile") { it.phase == SocialPhase.NeedsProfile }.photos.size)

        val (asha, ashaPrefs) = signedUp("asha@example.com", profile("Asha", Gender.WOMAN, listOf("running", "books", "yoga", "baking", "trekking")), Gender.MAN)
        asha.deleteAccount()
        asha.await("deleted") { it.phase == SocialPhase.SignedOut && it.notice?.text?.contains("deleted") == true }
        assertNull(ashaPrefs.token)

        // A build without a server address shows the social layer as unavailable and calls nothing.
        assertEquals(SocialPhase.Unavailable, SocialController("", MemoryPrefs(), scope).state.value.phase)
        // Debug builds can be pointed elsewhere; the override survives a restart.
        val debugPrefs = MemoryPrefs()
        val debug = SocialController("", debugPrefs, scope)
        debug.overrideServer("$base/")
        assertEquals(SocialPhase.SignedOut, debug.state.value.phase)
        assertEquals(base, SocialController("", debugPrefs, scope).serverUrl)
    }

    @Test
    fun server_errors_reach_the_person_as_readable_notices() {
        val prefs = MemoryPrefs()
        val c = SocialController(base, prefs, scope, Dispatchers.IO)
        c.await("signed out") { it.phase == SocialPhase.SignedOut }
        c.signUp("dev@example.com", "password1")
        val weak = c.await("weak password") { it.notice?.error == true }.notice!!
        assertEquals("That password is too easy to guess.", weak.text)
        c.dismissNotice()

        c.signUp("dev@example.com", "a much better passphrase")
        c.await("profile step") { it.phase == SocialPhase.NeedsProfile }
        c.uploadPhoto(testJpeg(100, 100))
        val small = c.await("small photo") { it.notice?.error == true && it.uploading == 0 }.notice!!
        assertTrue("too small" in small.text, small.text)
        assertEquals(0, c.state.value.photos.size)
    }
}
