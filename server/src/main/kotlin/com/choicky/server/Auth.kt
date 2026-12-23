package com.choicky.server

import com.choicky.core.social.Accounts
import com.choicky.core.social.AuthReply
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** An error with an HTTP status, a stable code for the app, and a message a person can read. */
class ApiException(val status: Int, val code: String, override val message: String) : RuntimeException(message)

fun badRequest(message: String, code: String = "bad_request") = ApiException(400, code, message)
fun notFound(message: String = "Not found.") = ApiException(404, "not_found", message)
fun forbidden(message: String, code: String = "forbidden") = ApiException(403, code, message)
fun conflict(message: String, code: String) = ApiException(409, code, message)
fun tooMany(message: String, code: String) = ApiException(429, code, message)

/**
 * Passwords hashed with PBKDF2-HMAC-SHA256 and a random salt per account,
 * in the JDK so there's no native dependency. The stored form carries its own
 * parameters ("pbkdf2-sha256$iterations$salt$hash"), so the work factor can
 * rise later without breaking old hashes.
 */
class Passwords(private val iterations: Int = DEFAULT_ITERATIONS) {
    private val random = SecureRandom()

    fun hash(password: String): String {
        val salt = ByteArray(16).also(random::nextBytes)
        return "pbkdf2-sha256\$$iterations\$${b64(salt)}\$${b64(derive(password, salt, iterations))}"
    }

    fun verify(password: String, stored: String): Boolean {
        val parts = stored.split('$')
        if (parts.size != 4 || parts[0] != "pbkdf2-sha256") return false
        val n = parts[1].toIntOrNull() ?: return false
        val salt = runCatching { Base64.getDecoder().decode(parts[2]) }.getOrNull() ?: return false
        val expected = runCatching { Base64.getDecoder().decode(parts[3]) }.getOrNull() ?: return false
        return MessageDigest.isEqual(expected, derive(password, salt, n))
    }

    /** Spends the same time as a real check, so an unknown email can't be told apart by timing. */
    fun burn(password: String) {
        derive(password, DUMMY_SALT, iterations)
    }

    private fun derive(password: String, salt: ByteArray, n: Int): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, n, 256)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun b64(b: ByteArray) = Base64.getEncoder().encodeToString(b)

    companion object {
        /** OWASP's 2023 figure for PBKDF2-HMAC-SHA256: about 0.3 s a check on one modern core. */
        const val DEFAULT_ITERATIONS = 600_000
        private val DUMMY_SALT = ByteArray(16)
    }
}

/**
 * Email and password accounts. Session tokens are random 256-bit values,
 * stored only as SHA-256 hashes. After [MAX_FAILURES] wrong passwords in a row
 * an account is locked for [LOCKOUT]; the per-IP rate limit sits in front.
 */
class AuthService(private val db: Db, private val clock: Clock, private val passwords: Passwords, private val mailer: Mailer? = null) {
    private val random = SecureRandom()

    fun signUp(rawEmail: String, password: String): AuthReply {
        Accounts.emailProblem(rawEmail)?.let { throw badRequest(it, "bad_email") }
        val email = Accounts.normalizeEmail(rawEmail)
        Accounts.passwordProblem(password, email)?.let { throw badRequest(it, "weak_password") }
        val hash = passwords.hash(password)
        val user = db.tx {
            if (exists("SELECT 1 FROM banned_emails WHERE email_hash = ?", hash(email))) throw suspended()
            one("INSERT INTO users (email, password_hash) VALUES (?, ?) ON CONFLICT (email) DO NOTHING RETURNING id", email, hash) { it.uuid("id") }
        } ?: throw conflict("There's already an account with that email. Sign in instead.", "email_taken")
        if (mailer != null) sendCode(user, email, Purpose.VERIFY)
        return AuthReply(newSession(user), user.toString(), hasProfile = false)
    }

    fun signIn(rawEmail: String, password: String): AuthReply {
        val email = Accounts.normalizeEmail(rawEmail)
        val now = Instant.now(clock)
        val row = db.tx {
            one("SELECT id, password_hash, failed_logins, locked_until, suspended_at FROM users WHERE email = ?", email) {
                Account(
                    it.uuid("id"), it.getString("password_hash"), it.getInt("failed_logins"),
                    it.getObject("locked_until", java.time.OffsetDateTime::class.java)?.toInstant(),
                    suspended = it.getObject("suspended_at") != null,
                )
            }
        }
        if (row?.hash == null) {
            passwords.burn(password)
            throw wrongPassword()
        }
        if (row.lockedUntil != null && row.lockedUntil.isAfter(now)) {
            val minutes = Duration.between(now, row.lockedUntil).toMinutes() + 1
            throw tooMany("Too many wrong passwords. Try again in $minutes minutes.", "locked")
        }
        if (!passwords.verify(password, row.hash)) {
            db.tx {
                val failures = row.failures + 1
                val lock = if (failures >= MAX_FAILURES) now.plus(LOCKOUT) else null
                update("UPDATE users SET failed_logins = ?, locked_until = ? WHERE id = ?", if (lock != null) 0 else failures, lock, row.id)
            }
            throw wrongPassword()
        }
        // Said only to someone who has the password, so it can't be used to look people up.
        if (row.suspended) throw suspended()
        val hasProfile = db.tx {
            update("UPDATE users SET failed_logins = 0, locked_until = NULL, last_active = ? WHERE id = ?", now, row.id)
            exists("SELECT 1 FROM profiles WHERE user_id = ? AND looking_for IS NOT NULL", row.id)
        }
        return AuthReply(newSession(row.id), row.id.toString(), hasProfile)
    }

    /** The user a bearer token belongs to, or null. Also marks the user active (at most every 5 minutes). */
    fun userFor(token: String): UUID? = db.tx {
        val user = one(
            "SELECT s.user_id FROM sessions s JOIN users u ON u.id = s.user_id WHERE s.token_hash = ? AND u.suspended_at IS NULL", hash(token),
        ) { it.uuid("user_id") }
        if (user != null) {
            update(
                "UPDATE users SET last_active = ? WHERE id = ? AND last_active < ?",
                Instant.now(clock), user, Instant.now(clock).minus(Duration.ofMinutes(5)),
            )
        }
        user
    }

    fun logout(token: String) = db.tx { update("DELETE FROM sessions WHERE token_hash = ?", hash(token)) }

    private fun newSession(user: UUID): String {
        val token = ByteArray(32).also(random::nextBytes).let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }
        db.tx { update("INSERT INTO sessions (token_hash, user_id) VALUES (?, ?)", hash(token), user) }
        return token
    }

    private fun wrongPassword() = ApiException(401, "wrong_password", "That email and password don't match.")

    private data class Account(val id: UUID, val hash: String?, val failures: Int, val lockedUntil: Instant?, val suspended: Boolean)

    // ---- codes by email ----

    private enum class Purpose { VERIFY, RESET }

    /**
     * Emails a code to set a new password. Says nothing about whether the address has an account:
     * the answer and its timing are the same either way, and too many requests are dropped quietly.
     */
    fun forgot(rawEmail: String) {
        if (mailer == null) throw noMail()
        Accounts.emailProblem(rawEmail)?.let { throw badRequest(it, "bad_email") }
        val email = Accounts.normalizeEmail(rawEmail)
        val user = db.tx { one("SELECT id FROM users WHERE email = ? AND suspended_at IS NULL", email) { it.uuid("id") } } ?: return
        sendCode(user, email, Purpose.RESET)
    }

    /** Sets a new password with the emailed code, signs every other session out, and signs this one in. */
    fun reset(rawEmail: String, code: String, password: String): AuthReply {
        val email = Accounts.normalizeEmail(rawEmail)
        Accounts.passwordProblem(password, email)?.let { throw badRequest(it, "weak_password") }
        val user = db.tx { one("SELECT id FROM users WHERE email = ? AND suspended_at IS NULL", email) { it.uuid("id") } } ?: throw badCode()
        useCode(user, Purpose.RESET, code)
        val hash = passwords.hash(password)
        val hasProfile = db.tx {
            // The code reached their inbox, so the address is theirs too.
            update(
                "UPDATE users SET password_hash = ?, failed_logins = 0, locked_until = NULL, last_active = ?, email_verified_at = coalesce(email_verified_at, ?) WHERE id = ?",
                hash, Instant.now(clock), Instant.now(clock), user,
            )
            update("DELETE FROM sessions WHERE user_id = ?", user)
            exists("SELECT 1 FROM profiles WHERE user_id = ? AND looking_for IS NOT NULL", user)
        }
        return AuthReply(newSession(user), user.toString(), hasProfile)
    }

    /** Emails the signed-in person a code that confirms their address. */
    fun sendVerification(user: UUID) {
        if (mailer == null) throw noMail()
        val email = db.tx { one("SELECT email FROM users WHERE id = ? AND email_verified_at IS NULL", user) { it.getString("email") } } ?: return
        if (!sendCode(user, email, Purpose.VERIFY)) throw tooMany("Give it a minute: the last code may still be on its way.", "code_wait")
    }

    fun verify(user: UUID, code: String) {
        if (db.tx { exists("SELECT 1 FROM users WHERE id = ? AND email_verified_at IS NOT NULL", user) }) return
        useCode(user, Purpose.VERIFY, code)
        db.tx { update("UPDATE users SET email_verified_at = ? WHERE id = ?", Instant.now(clock), user) }
    }

    /** False when one was sent in the last minute, or [CODES_PER_DAY] in the last day. Only the newest code works. */
    private fun sendCode(user: UUID, email: String, purpose: Purpose): Boolean {
        val code = (1..CODE_LENGTH).map { CODE_LETTERS[random.nextInt(CODE_LETTERS.length)] }.joinToString("")
        val now = Instant.now(clock)
        val day = now.minus(Duration.ofDays(1))
        val fresh = db.tx {
            update(
                """INSERT INTO email_codes AS c (user_id, purpose, code_hash, expires_at, attempts, sent_at, window_start, sends)
                   VALUES (?, ?, ?, ?, 0, ?, ?, 1)
                   ON CONFLICT (user_id, purpose) DO UPDATE SET code_hash = excluded.code_hash, expires_at = excluded.expires_at,
                     attempts = 0, sent_at = excluded.sent_at,
                     window_start = CASE WHEN c.window_start <= ? THEN excluded.window_start ELSE c.window_start END,
                     sends = CASE WHEN c.window_start <= ? THEN 1 ELSE c.sends + 1 END
                   WHERE c.sent_at <= ? AND (c.window_start <= ? OR c.sends < ?)""",
                user, purpose, hash("$user:$code"), now.plus(CODE_LASTS), now, now,
                day, day, now.minus(Duration.ofMinutes(1)), day, CODES_PER_DAY,
            ) > 0
        }
        if (!fresh) return false
        val minutes = CODE_LASTS.toMinutes()
        when (purpose) {
            Purpose.VERIFY -> mailer!!.send(
                email, "$code is your Choicky code",
                "Your code is $code\n\nEnter it in Choicky to confirm this is your email. It works for $minutes minutes.\n\nIf you didn't sign up for Choicky, ignore this email.",
            )
            Purpose.RESET -> mailer!!.send(
                email, "$code is your Choicky code",
                "Your code is $code\n\nEnter it in Choicky to set a new password. It works for $minutes minutes.\n\n" +
                    "If you didn't ask for this, ignore it: your password stays as it is. Nobody from Choicky will ever ask you for a code.",
            )
        }
        return true
    }

    /** Uses a code up, or says it's wrong. After [CODE_TRIES] wrong ones it stops working. */
    private fun useCode(user: UUID, purpose: Purpose, typed: String) {
        val clean = typed.uppercase().filter { it.isLetterOrDigit() }
        // The count is committed even when the code is wrong, so this can't throw inside the transaction.
        val ok = db.tx {
            val stored = one(
                "SELECT code_hash FROM email_codes WHERE user_id = ? AND purpose = ? AND expires_at > ? AND attempts < ? FOR UPDATE",
                user, purpose, Instant.now(clock), CODE_TRIES,
            ) { it.getString(1) } ?: return@tx false
            val right = MessageDigest.isEqual(stored.toByteArray(), hash("$user:$clean").toByteArray())
            // Used up when right, but its row stays: it's what counts how many were sent today.
            if (right) update("UPDATE email_codes SET attempts = ? WHERE user_id = ? AND purpose = ?", CODE_TRIES, user, purpose)
            else update("UPDATE email_codes SET attempts = attempts + 1 WHERE user_id = ? AND purpose = ?", user, purpose)
            right
        }
        if (!ok) throw badCode()
    }

    private fun badCode() = badRequest("That code isn't right, or it has expired. Ask for a new one.", "bad_code")

    private fun noMail() = ApiException(503, "no_mail", "Choicky can't send email yet. Write to us: Contact and grievances, on the Choicky website.")

    companion object {
        const val MAX_FAILURES = 10
        val LOCKOUT: Duration = Duration.ofMinutes(15)

        /** No 0, O, 1, I or L, which look alike. Six of these is about 900 million codes, at [CODE_TRIES] guesses each. */
        const val CODE_LETTERS = "23456789ABCDEFGHJKMNPQRSTUVWXYZ"
        const val CODE_LENGTH = 6
        const val CODE_TRIES = 5
        const val CODES_PER_DAY = 10
        val CODE_LASTS: Duration = Duration.ofMinutes(30)

        fun hash(s: String): String =
            MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
