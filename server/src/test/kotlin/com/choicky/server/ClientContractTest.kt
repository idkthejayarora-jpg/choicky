package com.choicky.server

import com.choicky.app.net.MemoryPrefs
import com.choicky.app.net.SocialController
import com.choicky.app.net.SocialPhase
import com.choicky.app.net.SocialState
import com.choicky.core.Stat
import com.choicky.core.social.Answer
import com.choicky.core.social.Intent
import com.choicky.core.social.LikeTarget
import com.choicky.core.social.PlanInput
import com.choicky.core.social.ProfileInput
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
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
            Config(0, dbUrl, ZoneOffset.UTC, devMode = true, reviewLogin = null, twilio = null, siteDir = null, fontsDir = File("missing")),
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

    private fun profile(name: String, hobbies: List<String>) =
        ProfileInput(name, "1996-08-21", "pune", Intent.FRIENDS, hobbies = hobbies, answers = listOf(Answer("worst", "Bouldering, by a mile")))

    /** Signs a fresh controller in with a dev-mode code and saves a profile. */
    private fun signedUp(phone: String, p: ProfileInput): Pair<SocialController, MemoryPrefs> {
        val prefs = MemoryPrefs()
        val c = SocialController(base, prefs, scope, Dispatchers.IO, pollMillis = 150)
        c.await("signed out") { it.phase == SocialPhase.SignedOut }
        c.startSignIn(phone)
        val sent = c.await("code") { it.phase is SocialPhase.CodeSent }.phase as SocialPhase.CodeSent
        c.verifyCode(assertNotNull(sent.devCode))
        c.await("profile step") { it.phase == SocialPhase.NeedsProfile }
        assertNotNull(prefs.token)
        c.saveProfile(p)
        c.await("ready") { it.phase == SocialPhase.Ready && it.me?.profile?.name == p.name }
        return c to prefs
    }

    @Test
    fun two_people_meet_through_a_plan_match_and_chat() {
        val (asha, _) = signedUp("+919822222201", profile("Asha", listOf("bouldering", "books", "pottery")))
        val (ben, _) = signedUp("+919822222202", profile("Ben", listOf("bouldering", "chess", "cooking")))

        // Asha hosts; Ben finds it under Vitality, joins, and the venue appears.
        val starts = Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MINUTES)
        asha.hostPlan(PlanInput("bouldering", "Thursday bouldering", starts.toString(), "Baner", "Boulder Box, 2nd floor", 6))
        asha.await("hosted") { it.openPlan?.plan?.title == "Thursday bouldering" && it.myPlans.size == 1 }

        ben.refreshPlans(Stat.VITALITY)
        val listed = ben.await("plan listed") { it.plans.size == 1 }.plans.single()
        assertNull(listed.venue)
        ben.joinPlan(listed.id)
        val joined = ben.await("joined") { it.openPlan?.plan?.joined == true }
        assertEquals("Boulder Box, 2nd floor", joined.openPlan!!.plan.venue)
        assertEquals(listOf("Asha", "Ben"), joined.openPlan!!.attendees.map { it.name })
        assertEquals(listed.id, ben.state.value.nextPlan?.id)

        // Ben sees Asha in his picks, "met at" the plan, and likes her answer.
        // (His picks from sign-up predate the plan, so wait for the refreshed ones.)
        ben.refreshPeople()
        val pick = ben.await("picks with met-at") { it.picks.any { p -> p.metAt != null } }.picks.single()
        assertEquals("Thursday bouldering", pick.metAt)
        ben.like(pick.id, LikeTarget.answer("worst"), "Same. See you Thursday")
        ben.await("liked") { it.picks.isEmpty() && it.likesLeft == 7 }

        asha.refreshPeople()
        val like = asha.await("incoming like") { it.incoming.isNotEmpty() }.incoming.single()
        assertEquals("Same. See you Thursday", like.comment)
        asha.like(like.from.id, LikeTarget.hobby("bouldering"), null)
        val match = asha.await("match") { it.matches.isNotEmpty() }.matches.single()
        assertTrue(asha.state.value.notice!!.text.startsWith("It's a match"))

        // Chat: Asha's open thread picks up Ben's message by polling.
        asha.openThread(match.id)
        ben.refreshChats()
        ben.await("ben sees match") { it.matches.size == 1 }
        ben.send(match.id, "Bring chalk?")
        asha.await("message arrives") { it.threads[match.id]?.any { m -> m.body == "Bring chalk?" } == true }
        asha.send(match.id, "Always")
        ben.openThread(match.id)
        ben.await("reply arrives") { it.threads[match.id]?.map { m -> m.body } == listOf("Bring chalk?", "Always") }
        asha.closeThread(match.id)
        ben.closeThread(match.id)

        // Ben blocks Asha: the match disappears from his side.
        ben.block(like.from.id.let { asha.state.value.me!!.userId })
        ben.await("blocked") { it.matches.isEmpty() && it.notice?.text?.startsWith("Blocked") == true }
        asha.refreshChats()
        asha.await("asha's side cleared") { it.matches.isEmpty() }
    }

    @Test
    fun bad_tokens_sign_out_and_deletion_clears_the_session() {
        val prefs = MemoryPrefs(token = "not-a-real-token")
        val c = SocialController(base, prefs, scope, Dispatchers.IO)
        val out = c.await("signed out after 401") { it.phase == SocialPhase.SignedOut && it.notice != null }
        assertTrue(out.notice!!.error)
        assertNull(prefs.token)

        val (asha, ashaPrefs) = signedUp("+919822222203", profile("Asha", listOf("running", "books", "yoga")))
        asha.deleteAccount()
        asha.await("deleted") { it.phase == SocialPhase.SignedOut && it.notice?.text?.contains("deleted") == true }
        assertNull(ashaPrefs.token)

        // No server configured: the social tabs show as unavailable and nothing is called.
        val nonePrefs = MemoryPrefs()
        val none = SocialController("", nonePrefs, scope)
        assertEquals(SocialPhase.Unavailable, none.state.value.phase)

        // Entering a server in Settings turns the social tabs on, and survives a restart.
        none.setServer("$base/")
        assertEquals(SocialPhase.SignedOut, none.state.value.phase)
        assertEquals(base, none.state.value.server)
        assertEquals(base, SocialController("", nonePrefs, scope).state.value.server)
        none.setServer(null)
        assertEquals(SocialPhase.Unavailable, none.state.value.phase)
    }

    @Test
    fun server_errors_reach_the_person_as_readable_notices() {
        val (asha, _) = signedUp("+919822222204", profile("Asha", listOf("running", "books", "yoga")))
        asha.hostPlan(PlanInput("running", "x", Instant.now().plusSeconds(3600).toString(), "Baner", "Track", 4))
        val n = asha.await("validation notice") { it.notice?.error == true }.notice!!
        assertTrue("title" in n.text, n.text)
    }
}
