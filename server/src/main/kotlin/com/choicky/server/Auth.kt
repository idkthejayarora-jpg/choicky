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
class AuthService(private val db: Db, private val clock: Clock, private val passwords: Passwords) {
    private val random = SecureRandom()

    fun signUp(rawEmail: String, password: String): AuthReply {
        Accounts.emailProblem(rawEmail)?.let { throw badRequest(it, "bad_email") }
        val email = Accounts.normalizeEmail(rawEmail)
        Accounts.passwordProblem(password, email)?.let { throw badRequest(it, "weak_password") }
        val hash = passwords.hash(password)
        val user = db.tx {
            one("INSERT INTO users (email, password_hash) VALUES (?, ?) ON CONFLICT (email) DO NOTHING RETURNING id", email, hash) { it.uuid("id") }
        } ?: throw conflict("There's already an account with that email. Sign in instead.", "email_taken")
        return AuthReply(newSession(user), user.toString(), hasProfile = false)
    }

    fun signIn(rawEmail: String, password: String): AuthReply {
        val email = Accounts.normalizeEmail(rawEmail)
        val now = Instant.now(clock)
        val row = db.tx {
            one("SELECT id, password_hash, failed_logins, locked_until FROM users WHERE email = ?", email) {
                Account(it.uuid("id"), it.getString("password_hash"), it.getInt("failed_logins"), it.getObject("locked_until", java.time.OffsetDateTime::class.java)?.toInstant())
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
        val hasProfile = db.tx {
            update("UPDATE users SET failed_logins = 0, locked_until = NULL, last_active = ? WHERE id = ?", now, row.id)
            exists("SELECT 1 FROM profiles WHERE user_id = ? AND looking_for IS NOT NULL", row.id)
        }
        return AuthReply(newSession(row.id), row.id.toString(), hasProfile)
    }

    /** The user a bearer token belongs to, or null. Also marks the user active (at most every 5 minutes). */
    fun userFor(token: String): UUID? = db.tx {
        val user = one("SELECT user_id FROM sessions WHERE token_hash = ?", hash(token)) { it.uuid("user_id") }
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

    private data class Account(val id: UUID, val hash: String?, val failures: Int, val lockedUntil: Instant?)

    companion object {
        const val MAX_FAILURES = 10
        val LOCKOUT: Duration = Duration.ofMinutes(15)

        fun hash(s: String): String =
            MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
