package com.choicky.server

import com.choicky.core.social.AuthReply
import com.choicky.core.social.ForgotPassword
import com.choicky.core.social.Me
import com.choicky.core.social.ResetPassword
import com.choicky.core.social.SignIn
import com.choicky.core.social.VerifyEmail
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.http.HttpStatusCode
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Codes by email: confirming an address, and setting a new password. */
class EmailTest : ServerHarness() {
    override fun mailer() = Mailer { to, subject, text -> mail += Triple(to, subject, text) }

    private fun code() = Regex("Your code is ([0-9A-Z]{6})").find(mail.last().third)!!.groupValues[1]

    @Test
    fun a_forgotten_password_is_replaced_with_an_emailed_code() = run { c ->
        val old = c.signUp("asha@example.com")
        mail.clear()
        assertEquals(HttpStatusCode.NoContent, c.post("/api/auth/forgot") { json(ForgotPassword(" Asha@Example.com ")) }.status)
        assertEquals("asha@example.com", mail.single().first)
        val code = code()

        // Someone without an account gets the same answer, and no email.
        assertEquals(HttpStatusCode.NoContent, c.post("/api/auth/forgot") { json(ForgotPassword("nobody@example.com")) }.status)
        assertEquals(1, mail.size)
        assertEquals("bad_code", c.post("/api/auth/reset") { json(ResetPassword("nobody@example.com", code, "a new passphrase")) }.error().error)

        assertEquals("weak_password", c.post("/api/auth/reset") { json(ResetPassword("asha@example.com", code, "password1")) }.error().error)
        assertEquals("bad_code", c.post("/api/auth/reset") { json(ResetPassword("asha@example.com", "ZZZZZZ", "a new passphrase")) }.error().error)
        // However it's typed.
        val back = c.post("/api/auth/reset") { json(ResetPassword("asha@example.com", " ${code.lowercase().chunked(3).joinToString(" ")}", "a new passphrase")) }
        assertEquals(HttpStatusCode.OK, back.status)
        assertEquals(old.userId, back.body<AuthReply>().userId)

        assertEquals(HttpStatusCode.Unauthorized, c.get("/api/me") { bearerAuth(old.token) }.status, "every other session is signed out")
        assertEquals("wrong_password", c.post("/api/auth/signin") { json(SignIn("asha@example.com", "bouldering at 7")) }.error().error)
        assertEquals(HttpStatusCode.OK, c.post("/api/auth/signin") { json(SignIn("asha@example.com", "a new passphrase")) }.status)
        assertEquals("bad_code", c.post("/api/auth/reset") { json(ResetPassword("asha@example.com", code, "yet another one")) }.error().error, "a code works once")
        assertTrue(c.get("/api/me") { bearerAuth(back.body<AuthReply>().token) }.body<Me>().emailVerified, "the code proved the address")
    }

    @Test
    fun codes_expire_run_out_of_guesses_and_cant_flood_an_inbox() = run { c ->
        c.signUp("ben@example.com")
        mail.clear()
        suspend fun ask() = c.post("/api/auth/forgot") { json(ForgotPassword("ben@example.com")) }
        suspend fun use(code: String) = c.post("/api/auth/reset") { json(ResetPassword("ben@example.com", code, "a new passphrase")) }

        ask()
        ask()
        assertEquals(1, mail.size, "one a minute")
        repeat(AuthService.CODE_TRIES) { assertEquals("bad_code", use("AAAAAA").error().error) }
        assertEquals("bad_code", use(code()).error().error, "the right code no longer works after five wrong ones")

        clock.now = clock.now.plusSeconds(61)
        ask()
        clock.now = clock.now.plus(AuthService.CODE_LASTS).plusSeconds(1)
        assertEquals("bad_code", use(code()).error().error, "expired")

        // Straight to the service: thirty requests would meet the per-address rate limit first.
        repeat(30) { clock.now = clock.now.plusSeconds(61); services.auth!!.forgot("ben@example.com") }
        assertEquals(AuthService.CODES_PER_DAY, mail.size)
        clock.now = clock.now.plus(Duration.ofDays(1))
        ask()
        assertEquals(HttpStatusCode.OK, use(code()).status, "a day later it works again")
    }

    @Test
    fun hosting_needs_a_confirmed_email_and_joining_doesnt() = run { c ->
        val (a, _) = c.user("asha@example.com", profile("Asha"))
        val first = code()
        assertTrue("confirm" in mail.last().third)
        assertFalse(c.get("/api/me") { bearerAuth(a) }.body<Me>().emailVerified)
        assertEquals("verify_email", c.post("/api/plans") { bearerAuth(a); json(plan()) }.error().error)

        assertEquals("code_wait", c.post("/api/me/email/code") { bearerAuth(a) }.error().error, "one was sent at sign-up")
        clock.now = clock.now.plusSeconds(61)
        assertEquals(HttpStatusCode.NoContent, c.post("/api/me/email/code") { bearerAuth(a) }.status)
        assertEquals("bad_code", c.post("/api/me/email/verify") { bearerAuth(a); json(VerifyEmail(first)) }.error().error, "only the newest works")
        assertTrue(c.post("/api/me/email/verify") { bearerAuth(a); json(VerifyEmail(code())) }.body<Me>().emailVerified)
        val made = c.post("/api/plans") { bearerAuth(a); json(plan()) }
        assertEquals(HttpStatusCode.OK, made.status)

        val (b, _) = c.user("ben@example.com", profile("Ben", gender = com.choicky.core.social.Gender.MAN))
        val id = made.body<com.choicky.core.social.PlanDetail>().plan.id
        assertEquals(HttpStatusCode.OK, c.post("/api/plans/$id/join") { bearerAuth(b) }.status)
    }
}

/** A server with no way to send email says so, and asks nobody to confirm anything. */
class NoEmailTest : ServerHarness() {
    @Test
    fun without_email_reset_says_so_and_hosting_is_open() = run { c ->
        val (a, _) = c.user("asha@example.com", profile("Asha"))
        assertEquals("no_mail", c.post("/api/auth/forgot") { json(ForgotPassword("asha@example.com")) }.error().error)
        assertTrue(c.get("/api/me") { bearerAuth(a) }.body<Me>().emailVerified)
        assertEquals(HttpStatusCode.OK, c.post("/api/plans") { bearerAuth(a); json(plan()) }.status)
    }
}
