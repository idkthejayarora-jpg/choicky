package com.choicky.server

import com.choicky.core.social.Gender
import com.choicky.core.social.MatchSummary
import com.choicky.core.social.Me
import com.choicky.core.social.MessageInput
import com.choicky.core.social.PlanDetail
import com.choicky.core.social.PlanSummary
import com.choicky.core.social.ReportInput
import com.choicky.core.social.ReportKind
import com.choicky.core.social.SignIn
import com.choicky.core.social.SignUp
import com.choicky.core.social.SwipeInput
import com.choicky.core.social.UserRef
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Keeping people away from someone they, or a moderator, decided they shouldn't meet. */
class SafetyTest : ServerHarness() {
    @Test
    fun someone_the_host_removed_cant_join_again() = run { c ->
        val (host, _) = c.user("hana@example.com", profile("Hana"))
        val (b, bId) = c.user("ben@example.com", profile("Ben", gender = Gender.MAN))
        val id = c.post("/api/plans") { bearerAuth(host); json(plan()) }.body<PlanDetail>().plan.id
        c.post("/api/plans/$id/join") { bearerAuth(b) }
        c.post("/api/plans/$id/remove") { bearerAuth(host); json(UserRef(bId)) }

        val again = c.post("/api/plans/$id/join") { bearerAuth(b) }
        assertEquals(HttpStatusCode.NotFound, again.status, "the app tells the host they won't be able to join again")
        assertFalse("Gate 3" in c.get("/api/plans/$id") { bearerAuth(b) }.bodyAsText(), "nor see where it is")
        assertTrue(c.get("/api/plans") { bearerAuth(b) }.body<List<PlanSummary>>().isEmpty(), "nor find it in the list")
    }

    @Test
    fun blocking_takes_you_off_each_others_plans() = run { c ->
        val (host, _) = c.user("hana@example.com", profile("Hana"))
        val (b, bId) = c.user("ben@example.com", profile("Ben", gender = Gender.MAN))
        val (d, _) = c.user("dia@example.com", profile("Dia"))
        val hers = c.post("/api/plans") { bearerAuth(host); json(plan(title = "Her run")) }.body<PlanDetail>().plan.id
        val his = c.post("/api/plans") { bearerAuth(b); json(plan(title = "His run", inHours = 1)) }.body<PlanDetail>().plan.id
        for (t in listOf(b, d)) c.post("/api/plans/$hers/join") { bearerAuth(t) }
        c.post("/api/plans/$his/join") { bearerAuth(host) }

        c.post("/api/blocks") { bearerAuth(host); json(UserRef(bId)) }
        val left = c.get("/api/plans/$hers") { bearerAuth(host) }.body<PlanDetail>()
        assertEquals(listOf("Hana", "Dia"), left.attendees.map { it.name })
        assertEquals(2, left.plan.going, "he's off it, not just hidden")
        assertEquals(1, c.get("/api/plans/$his") { bearerAuth(b) }.body<PlanDetail>().plan.going, "and she's off his")
        assertEquals(emptyList(), events(), "leaving a plan this way costs nobody anything")
        assertTrue(c.get("/api/plans?scope=mine") { bearerAuth(host) }.body<List<PlanSummary>>().none { it.host.id == bId })
    }

    @Test
    fun on_someone_elses_plan_the_one_who_blocked_is_told_and_can_leave_free() = run { c ->
        val (host, _) = c.user("hana@example.com", profile("Hana"))
        val (a, _) = c.user("asha@example.com", profile("Asha"))
        val (b, bId) = c.user("ben@example.com", profile("Ben", gender = Gender.MAN))
        val id = c.post("/api/plans") { bearerAuth(host); json(plan(inHours = 1)) }.body<PlanDetail>().plan.id
        for (t in listOf(a, b)) c.post("/api/plans/$id/join") { bearerAuth(t) }
        assertFalse(c.get("/api/plans/$id") { bearerAuth(a) }.body<PlanDetail>().blockedGoing)
        c.post("/api/blocks") { bearerAuth(a); json(UserRef(bId)) }
        assertTrue(c.get("/api/plans/$id") { bearerAuth(a) }.body<PlanDetail>().blockedGoing)
        assertFalse(c.get("/api/plans/$id") { bearerAuth(b) }.body<PlanDetail>().blockedGoing, "he isn't told he was blocked")
        c.post("/api/plans/$id/leave") { bearerAuth(a) }
        assertEquals(emptyList(), events(), "an hour before the start, but leaving him behind is free")
    }

    // ------------------------------------------------------------ moderation

    private suspend fun HttpClient.reports(status: String) = get("/api/admin/reports?status=$status") { bearerAuth(ADMIN) }.body<AdminPage<AdminReport>>()

    private suspend fun HttpClient.decide(id: Long, verdict: String) = post("/api/admin/reports/$id") { bearerAuth(ADMIN); json(DecisionInput(verdict, "looked into it")) }

    private suspend fun HttpClient.matched(a: Pair<String, String>, b: Pair<String, String>): String {
        swipe(a.first, b.second, like = true)
        return assertNotNull(swipe(b.first, a.second, like = true).match).id
    }

    @Test
    fun suspending_someone_puts_them_out_everywhere_and_keeps_them_out() = run { c ->
        val her = c.user("asha@example.com", profile("Asha"))
        val him = c.user("ben@example.com", profile("Ben", gender = Gender.MAN))
        val (d, _) = c.user("dia@example.com", profile("Dia"))
        val photo = c.get("/api/me") { bearerAuth(him.first) }.body<Me>().photos.first()
        c.matched(her, him)
        val his = c.post("/api/plans") { bearerAuth(him.first); json(plan(title = "His run")) }.body<PlanDetail>().plan.id
        val hers = c.post("/api/plans") { bearerAuth(her.first); json(plan(title = "Her run")) }.body<PlanDetail>().plan.id
        c.post("/api/plans/$his/join") { bearerAuth(d) }
        c.post("/api/plans/$hers/join") { bearerAuth(him.first) }

        c.post("/api/reports") { bearerAuth(d); json(ReportInput(him.second, "", ReportKind.HARASSMENT)) }
        val report = c.reports("open").rows.single()
        assertEquals("Harassment or threats", report.kind)
        assertEquals(HttpStatusCode.NoContent, c.decide(report.id, "suspend").status)

        assertEquals(HttpStatusCode.Unauthorized, c.get("/api/me") { bearerAuth(him.first) }.status, "signed out")
        val back = c.post("/api/auth/signin") { json(SignIn("ben@example.com", "bouldering at 7")) }
        assertEquals(HttpStatusCode.Forbidden to "suspended", back.status to back.error().error)
        assertEquals("wrong_password", c.post("/api/auth/signin") { json(SignIn("ben@example.com", "a guess at it")) }.error().error, "only said to someone with the password")
        assertTrue(c.get("/api/matches") { bearerAuth(her.first) }.body<List<MatchSummary>>().isEmpty())
        assertEquals(HttpStatusCode.NotFound, c.get("/api/people/${him.second}") { bearerAuth(her.first) }.status)
        assertEquals(HttpStatusCode.NotFound, c.get("/api/photos/$photo") { bearerAuth(her.first) }.status)
        assertEquals(1, c.get("/api/plans/$hers") { bearerAuth(her.first) }.body<PlanDetail>().plan.going)
        assertTrue(c.get("/api/plans?scope=mine") { bearerAuth(d) }.body<List<PlanSummary>>().none { it.id == his && !it.cancelled })

        // Deleting a suspended account doesn't free its address; deleting any other does (ServerTest).
        c.delete("/api/admin/users/${him.second}") { bearerAuth(ADMIN) }
        assertEquals("suspended", c.post("/api/auth/signup") { json(SignUp("BEN@example.com", "bouldering at 7")) }.error().error)
        val kept = services.db!!.tx { one("SELECT email_hash FROM banned_emails") { it.getString(1) } }!!
        assertFalse("ben" in kept, "kept as a hash, not an address")
    }

    @Test
    fun a_suspension_can_be_undone() = run { c ->
        val (_, id) = c.user("asha@example.com", profile("Asha"))
        assertEquals(HttpStatusCode.NoContent, c.post("/api/admin/users/$id/suspend") { bearerAuth(ADMIN); json(SuspendInput("by mistake")) }.status)
        val u = c.get("/api/admin/users/$id") { bearerAuth(ADMIN) }.body<AdminUserDetail>().user
        assertEquals("by mistake", u.suspendedFor)
        assertNotNull(u.suspendedAt)
        c.post("/api/admin/users/$id/reinstate") { bearerAuth(ADMIN) }
        assertEquals(HttpStatusCode.OK, c.post("/api/auth/signin") { json(SignIn("asha@example.com", "bouldering at 7")) }.status)
        assertEquals(HttpStatusCode.Unauthorized, c.post("/api/admin/users/$id/suspend") { json(SuspendInput()) }.status, "admins only")
    }

    @Test
    fun enough_separate_people_reporting_someone_holds_them_out_of_discover_until_its_decided() = run { c ->
        val him = c.user("ben@example.com", profile("Ben", gender = Gender.MAN))
        val women = (1..4).map { c.user("w$it@example.com", profile("W$it")) }
        women.take(3).forEach { c.matched(it, him) }
        val watcher = women.last()
        suspend fun seen() = c.deck(watcher.first).cards.any { it.id == him.second }

        // The same person three times is one person.
        repeat(3) { c.post("/api/reports") { bearerAuth(women[0].first); json(ReportInput(him.second, "Rude")) } }
        assertTrue(seen())
        c.post("/api/reports") { bearerAuth(women[1].first); json(ReportInput(him.second, "Rude")) }
        assertTrue(seen())
        c.post("/api/reports") { bearerAuth(women[2].first); json(ReportInput(him.second, "Rude")) }
        assertFalse(seen(), "three people who matched with him")
        assertEquals(1, c.get("/api/admin/vitals") { bearerAuth(ADMIN) }.body<AdminVitals>().counts!!.held)
        assertEquals(HttpStatusCode.OK, c.get("/api/me") { bearerAuth(him.first) }.status, "held isn't suspended: he can still use the app")
        assertEquals(HttpStatusCode.NotFound, c.post("/api/swipes") { bearerAuth(watcher.first); json(SwipeInput(him.second, true)) }.status)

        val open = c.reports("open")
        assertEquals(5, open.total)
        c.decide(open.rows.last().id, "dismiss")
        assertTrue(seen(), "two people's reports left, not enough to hold him")
        assertEquals(50.0, c.get("/api/admin/users/${him.second}") { bearerAuth(ADMIN) }.body<AdminUserDetail>().user.credit)
        assertEquals(1, c.reports("decided").total)
    }

    @Test
    fun strangers_cant_take_someone_down_but_a_possible_minor_is_held_at_once() = run { c ->
        val him = c.user("ben@example.com", profile("Ben", gender = Gender.MAN))
        val women = (1..5).map { c.user("w$it@example.com", profile("W$it")) }
        women.take(3).forEach { c.post("/api/reports") { bearerAuth(it.first); json(ReportInput(him.second, "Fake", ReportKind.FAKE)) } }
        assertTrue(c.deck(women.last().first).cards.any { it.id == him.second }, "three strangers count as one person who met him")
        c.matched(women[3], him)
        c.post("/api/reports") { bearerAuth(women[3].first); json(ReportInput(him.second, "", ReportKind.UNDERAGE)) }
        assertFalse(c.deck(women.last().first).cards.any { it.id == him.second })
        assertEquals("Might be under 18", c.reports("open").rows.first().kind, "and it's the first in the queue")
    }

    @Test
    fun a_conversation_goes_with_a_report_only_if_the_reporter_shares_it() = run { c ->
        val a = c.user("asha@example.com", profile("Asha"))
        val b = c.user("ben@example.com", profile("Ben", gender = Gender.MAN))
        val d = c.user("dia@example.com", profile("Dia"))
        for (w in listOf(a, d)) {
            val m = c.matched(w, b)
            c.post("/api/matches/$m/messages") { bearerAuth(b.first); json(MessageInput("Something awful")) }
            c.post("/api/matches/$m/messages") { bearerAuth(w.first); json(MessageInput("Please stop")) }
        }
        c.post("/api/reports") { bearerAuth(a.first); json(ReportInput(b.second, "", ReportKind.HARASSMENT, shareChat = true)) }
        c.post("/api/reports") { bearerAuth(d.first); json(ReportInput(b.second, "", ReportKind.HARASSMENT)) }
        val (shared, kept) = c.reports("open").rows
        assertTrue(shared.hasChat && !kept.hasChat)
        val lines = c.get("/api/admin/reports/${shared.id}/chat") { bearerAuth(ADMIN) }.body<List<ReportedLine>>()
        assertEquals(listOf("Ben" to "Something awful", "Asha" to "Please stop"), lines.map { it.from to it.body })
        assertTrue(c.get("/api/admin/reports/${kept.id}/chat") { bearerAuth(ADMIN) }.body<List<ReportedLine>>().isEmpty())
        assertEquals(HttpStatusCode.Unauthorized, c.get("/api/admin/reports/${shared.id}/chat") { bearerAuth(a.first) }.status)
        assertEquals(HttpStatusCode.BadRequest, c.post("/api/reports") { bearerAuth(a.first); json(ReportInput(d.second, " ")) }.status, "something else needs a word on what")
    }
}
