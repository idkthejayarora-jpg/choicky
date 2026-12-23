package com.choicky.server

import com.choicky.app.net.MemoryPrefs
import com.choicky.app.net.SocialApi
import com.choicky.app.net.SocialController
import com.choicky.app.net.SocialJson
import com.choicky.app.net.SocialPhase
import com.choicky.app.net.SocialState
import com.choicky.core.Stat
import com.choicky.core.social.Answer
import com.choicky.core.social.AuthReply
import com.choicky.core.social.ChoreInput
import com.choicky.core.social.ChoreKind
import com.choicky.core.social.ChoreStatus
import com.choicky.core.social.CommuteInput
import com.choicky.core.social.Gender
import com.choicky.core.social.LocationInput
import com.choicky.core.social.LookingFor
import com.choicky.core.social.Me
import com.choicky.core.social.PlanInput
import com.choicky.core.social.ProfileInput
import com.choicky.core.social.Prompts
import com.choicky.core.social.PublicProfile
import com.choicky.core.social.SocialLimits
import com.choicky.core.social.Worlds
import com.sun.net.httpserver.HttpServer
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import java.awt.Color
import java.io.File
import java.net.InetSocketAddress
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
            Config(0, dbUrl, ZoneOffset.UTC, siteDir = null, fontsDir = File("missing"), passwordIterations = 1_000, openCities = setOf("pune", "mumbai")),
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

    /** The phone shows a like at once; this waits until the server has it, so what depends on it can go on. */
    private fun likeLanded(prefs: MemoryPrefs) = until("the like on the server") { SocialApi(base, prefs.token).me().likesLeft == SocialLimits.DAILY_LIKES - 1 }

    private fun until(what: String, ok: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000
        while (!ok()) {
            if (System.nanoTime() > end) fail("timed out waiting: $what")
            Thread.sleep(20)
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
    fun a_new_person_finds_their_way_round_mumbai() {
        val prefs = MemoryPrefs()
        val c = SocialController(base, prefs, scope, Dispatchers.IO, pollMillis = 150)
        c.await("signed out") { it.phase == SocialPhase.SignedOut }
        c.signUp("juhi@example.com", "bouldering at 7")
        assertEquals(listOf("mumbai", "pune"), c.await("profile step") { it.phase == SocialPhase.NeedsProfile }.me?.openCities)
        c.waitForCity("jaipur")
        assertEquals("jaipur", c.await("on the list") { it.me?.waitingFor != null }.me?.waitingFor)
        val mumbai = Worlds["mumbai"]!!
        val idea = mumbai.ideas.single { it.id == "m_prithvi" }
        c.finishProfile(profile("Juhi", Gender.WOMAN, listOf("theatre", "books", "cricket")).copy(city = "mumbai", lookingFor = null, answers = emptyList(), haunts = listOf("juhu")), null, null)
        c.await("ready") { it.phase == SocialPhase.Ready && it.plansLoaded && it.me?.input?.haunts == listOf("juhu") }

        // An idea off the map, posted as it stands.
        val at = idea.next(LocalDateTime.now(ZoneOffset.UTC)).toInstant(ZoneOffset.UTC)
        c.hostPlan(PlanInput(idea.hobby, idea.title, at.toString(), mumbai.area(idea.area)!!.name, Worlds.spot(idea.spot)!!.name, idea.capacity, idea.note, place = idea.area))
        val plan = c.await("hosted") { it.myPlans.size == 1 }.myPlans.single()
        assertEquals("juhu" to 0, plan.place to plan.km)
        c.refreshCity()
        assertEquals("mumbai", c.await("the map") { it.pulse != null }.pulse?.city)

        c.setCommute(CommuteInput("wr", 0, 17, true))
        assertEquals(1, c.await("her train") { it.commutes.isNotEmpty() }.commutes.single().people)
        c.setCommute(CommuteInput("wr", 0, 17, false))
        c.await("off it") { it.commutes.isEmpty() }
    }

    @Test
    fun a_chore_from_putting_it_up_to_doing_it_again() {
        val (asha, prefs) = signedUp("asha@example.com", profile("Asha", Gender.WOMAN, listOf("bouldering", "books", "pottery", "chess", "yoga")), Gender.MAN)
        val (ben, _) = signedUp("ben@example.com", profile("Ben", Gender.MAN, listOf("bouldering", "chess", "cooking", "running", "gym")), Gender.WOMAN)
        assertFalse(asha.state.value.choresSeen, "the introduction is still to come")
        asha.sawChores()
        assertTrue(prefs.choresSeen && asha.state.value.choresSeen, "and comes once")

        // Tomorrow at noon: in the daytime whenever this runs.
        val noon = LocalDate.now(ZoneOffset.UTC).plusDays(1).atTime(12, 0).toInstant(ZoneOffset.UTC)
        asha.postChore(ChoreInput(ChoreKind.CAFE, noon.toString(), 15, "FC Road", "Vaishali, by the door", "Waiting for the bank to open", location = LocationInput(18.52, 73.84)))
        val id = assertNotNull(asha.await("it's up") { it.chorePosted != null && it.chores.mine.size == 1 }.chorePosted)
        asha.choreShown()
        asha.openChore(id)

        ben.refreshChores()
        val slip = ben.await("he sees it") { it.chores.open.size == 1 }.chores.open.single()
        assertEquals(listOf("bouldering", "chess"), slip.shared.sorted())
        assertEquals(null, slip.venue)
        ben.openChore(id)
        ben.askChore(id, "I'm at the bank too")
        ben.await("asked") { it.openChore?.chore?.status == ChoreStatus.ASKED && it.chores.mine.size == 1 && it.chores.open.isEmpty() }

        // Her screen finds out by itself, and so does his.
        val asking = asha.await("she sees him asking") { it.openChore?.requests?.size == 1 }.openChore!!.requests.single()
        assertEquals("Ben" to "I'm at the bank too", asking.who.name to asking.note)
        asha.answerChore(id, asking.who, yes = true)
        val his = ben.await("he's in") { it.openChore?.chore?.status == ChoreStatus.IN }.openChore!!
        assertEquals("Vaishali, by the door", his.chore.venue)
        ben.openPlanChat(id)
        ben.sayInPlan(id, "Blue shirt")
        ben.await("said") { s -> s.planChats[id].orEmpty().any { it.body == "Blue shirt" } && s.outbox[id].isNullOrEmpty() }

        // It's happened: both would do it again, so they match.
        services.db!!.tx { update("UPDATE plans SET starts_at = now() - interval '1 hour' WHERE id = ?::uuid", id) }
        val (ashaId, benId) = asha.state.value.me!!.userId to ben.state.value.me!!.userId
        asha.afterChore(id, listOf(benId), listOf(benId))
        asha.await("saved") { it.openChore?.chore?.answered == true }
        assertEquals(null, asha.state.value.newMatch)
        ben.afterChore(id, listOf(ashaId), listOf(ashaId))
        assertEquals("Asha", ben.await("a match") { it.newMatch != null }.newMatch!!.other.name)

        // One that isn't there says so, and nobody is signed out or shouted at.
        ben.openChore("00000000-0000-0000-0000-000000000000")
        ben.await("gone") { it.choreGone != null && it.phase == SocialPhase.Ready }
        listOf(asha, ben).forEach { it.closeChore(id); it.closePlanChat(id) }
    }

    @Test
    fun two_people_match_by_swiping_then_chat_and_plan() {
        val (asha, _) = signedUp("asha@example.com", profile("Asha", Gender.WOMAN, listOf("bouldering", "books", "pottery", "chess", "yoga")), Gender.MAN)
        val (ben, benPrefs) = signedUp("ben@example.com", profile("Ben", Gender.MAN, listOf("bouldering", "chess", "cooking", "running", "gym")), Gender.WOMAN)

        // Ben signed up second, so Asha is already in his deck. Asha's deck was loaded before Ben existed.
        val card = ben.state.value.deck.single()
        assertEquals("Asha", card.name)
        assertEquals(listOf("bouldering", "chess"), card.sharedHobbies)
        assertEquals(SocialLimits.PHOTOS_MIN, card.photos.size)
        assertEquals(0xD8.toByte(), ben.photo(card.photos.first())[1], "photos load with the session token")

        ben.swipe(card.id, like = true)
        ben.await("liked") { it.deck.isEmpty() && it.likesLeft == SocialLimits.DAILY_LIKES - 1 }
        likeLanded(benPrefs)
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
    fun a_pass_taken_back_a_spark_a_plan_chat_and_a_report_with_its_conversation() {
        val hobbies = listOf("bouldering", "books", "pottery")
        val (asha, _) = signedUp("asha@example.com", profile("Asha", Gender.WOMAN, hobbies), Gender.MAN)
        val (ben, benPrefs) = signedUp("ben@example.com", profile("Ben", Gender.MAN, hobbies), Gender.WOMAN)
        val (cal, _) = signedUp("cal@example.com", profile("Cal", Gender.MAN, hobbies), Gender.WOMAN)

        // Passed by mistake, taken back at once: the card returns, and the server has forgotten the pass.
        val card = ben.state.value.deck.single()
        ben.swipe(card.id, like = false)
        assertEquals(card.id, ben.state.value.passed?.id)
        ben.rewind()
        assertNull(ben.state.value.passed)
        assertEquals(listOf(card.id), ben.state.value.deck.map { it.id })
        ben.swipe(card.id, like = true)
        ben.await("liked") { it.likesLeft == SocialLimits.DAILY_LIKES - 1 && it.deck.isEmpty() }
        likeLanded(benPrefs)
        assertNull(ben.state.value.passed, "a like can't be taken back")
        // The count above is the app's own; wait for the like itself, which follows the pass and its undoing.
        until("his like lands") { services.db!!.tx { exists("SELECT 1 FROM swipes WHERE liked") } }
        asha.refreshDeck()
        val him = asha.await("ben in deck") { s -> s.deck.any { it.name == "Ben" } }.deck.first { it.name == "Ben" }
        asha.swipe(him.id, like = true)
        val match = asha.await("match") { it.matches.isNotEmpty() }.matches.single()

        // Three people in for pottery: enough for a group.
        for (c in listOf(asha, ben, cal)) {
            c.refreshSparks()
            c.await("sparks") { s -> s.sparks.any { it.hobby == "pottery" } }
            c.setSpark("pottery", true)
            c.await("in") { s -> s.sparks.any { it.hobby == "pottery" && it.mine } }
        }
        until("all three are in") { services.db!!.tx { one("SELECT count(*) FROM sparks") { it.getInt(1) } } == 3 }
        // They tapped within the same few milliseconds, so each saw only some of the others. A refresh, as on opening Plans.
        cal.refreshSparks()
        cal.await("a group") { s -> s.sparks.any { it.hobby == "pottery" && it.ready && it.interested == 3 } }

        // Asha hosts it; Ben joins, and they talk in its chat.
        val starts = Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MINUTES)
        asha.hostPlan(PlanInput("pottery", "Sunday pottery", starts.toString(), "Baner", "The Mud House", 6))
        val plan = asha.await("hosted") { it.openPlan != null }.openPlan!!.plan.id
        assertTrue(asha.state.value.sparks.none { it.hobby == "pottery" }, "the plan answers the spark")
        ben.joinPlan(plan)
        ben.await("joined") { it.openPlan?.plan?.joined == true }
        ben.openPlanChat(plan)
        asha.sayInPlan(plan, "Wear old clothes")
        ben.await("line arrives") { s -> s.planChats[plan]?.map { it.body } == listOf("Wear old clothes") }
        asha.await("sent") { it.outbox.isEmpty() && it.planChats[plan]?.size == 1 }
        ben.closePlanChat(plan)
        ben.openPerson(asha.state.value.me!!.userId)
        assertEquals("Asha", ben.await("her profile") { it.person != null }.person!!.name)

        // Ben writes something rude; Asha reports him with the conversation, and he's off her plan.
        ben.refreshChats()
        ben.await("ben's match") { it.matches.isNotEmpty() }
        ben.send(match.id, "Something rude")
        ben.await("sent") { it.outbox.isEmpty() && it.threads[match.id]?.size == 1 }
        asha.report(him.id, com.choicky.core.social.ReportKind.HARASSMENT, "", shareChat = true)
        asha.await("gone") { it.matches.isEmpty() && it.openPlan?.plan?.going == 1 }
        val report = services.admin!!.reports("open", 0, 10).rows.single()
        assertEquals(listOf("Something rude"), services.moderation!!.chat(report.id).map { it.body })
    }

    @Test
    fun a_message_that_cant_be_sent_is_kept_to_send_again() {
        val hobbies = listOf("bouldering", "books", "pottery")
        val (asha, _) = signedUp("asha@example.com", profile("Asha", Gender.WOMAN, hobbies), Gender.MAN)
        val (ben, benPrefs) = signedUp("ben@example.com", profile("Ben", Gender.MAN, hobbies), Gender.WOMAN)
        ben.swipe(ben.state.value.deck.single().id, like = true)
        ben.await("liked") { it.likesLeft == SocialLimits.DAILY_LIKES - 1 }
        likeLanded(benPrefs)
        asha.refreshDeck()
        asha.swipe(asha.await("card") { it.deck.isNotEmpty() }.deck.single().id, like = true)
        val match = asha.await("match") { it.matches.isNotEmpty() }.matches.single().id

        val port = base.substringAfterLast(':').toInt()
        server.stop(100, 500)
        asha.send(match, "Bring chalk?")
        asha.send(match, "And tape")
        val stuck = asha.await("both failed") { s -> s.outbox[match]?.size == 2 && s.outbox[match]!!.all { it.failed } }.outbox[match]!!
        assertEquals(listOf("Bring chalk?", "And tape"), stuck.map { it.body }, "nothing written is lost")

        server = embeddedServer(CIO, port = port, host = "127.0.0.1") { choicky(services) }.start(wait = false)
        asha.resend(match, stuck[0].key)
        asha.discard(match, stuck[1].key)
        asha.await("sent on the second try") { s -> s.outbox.isEmpty() && s.threads[match]?.map { it.body } == listOf("Bring chalk?") }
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

    /**
     * A reply that was on its way when the account went. The server says there's no profile any
     * more, which used to put someone who'd just deleted their account back at the start of
     * sign-up; an old session's 401 could sign out the new one.
     */
    @Test
    fun what_an_ended_session_still_hears_changes_nothing() {
        val held = CountDownLatch(1)
        val asked = CountDownLatch(1)
        val json = SocialJson
        val me = Me("u1", "asha@example.com", PublicProfile("u1", "Asha", 27, "mumbai", Gender.WOMAN, hobbies = listOf("chess"), answers = emptyList(), photos = emptyList()))
        val fake = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        fake.executor = Executors.newCachedThreadPool()
        fake.createContext("/") { x ->
            val (status, body) = when {
                x.requestMethod == "DELETE" -> 204 to ""
                x.requestURI.path == "/api/auth/signin" -> 200 to json.encodeToString(AuthReply.serializer(), AuthReply("token-2", "u2", true))
                x.requestURI.path == "/api/me" -> 200 to json.encodeToString(Me.serializer(), me)
                x.requestURI.path == "/api/matches" && x.requestHeaders.getFirst("Authorization") == "Bearer token-1" -> {
                    asked.countDown()
                    held.await(10, TimeUnit.SECONDS)
                    409 to """{"error":"profile_required","message":"Finish your profile first."}"""
                }
                x.requestURI.path == "/api/discover" -> 200 to """{"cards":[],"likesLeft":30}"""
                x.requestURI.path == "/api/chores" -> 200 to """{"open":[],"mine":[]}"""
                else -> 200 to "[]"
            }
            x.sendResponseHeaders(status, if (body.isEmpty()) -1 else body.toByteArray().size.toLong())
            if (body.isNotEmpty()) x.responseBody.use { it.write(body.toByteArray()) }
            x.close()
        }
        fake.start()
        try {
            val c = SocialController("http://127.0.0.1:${fake.address.port}", MemoryPrefs(token = "token-1"), scope, Dispatchers.IO)
            assertTrue(asked.await(10, TimeUnit.SECONDS), "it was still loading")
            c.deleteAccount()
            c.await("deleted") { it.phase == SocialPhase.SignedOut && it.notice?.text?.contains("deleted") == true }
            held.countDown()
            Thread.sleep(400)
            assertEquals(SocialPhase.SignedOut, c.state.value.phase)
            assertTrue(c.state.value.notice!!.text.contains("deleted"))
        } finally {
            fake.stop(0)
        }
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
