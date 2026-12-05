package com.choicky.server

import com.choicky.core.social.AuthStartReply
import com.choicky.core.social.AuthVerifyReply
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.UUID
import org.slf4j.LoggerFactory

/** An error with an HTTP status, a stable code for the app, and a message a person can read. */
class ApiException(val status: Int, val code: String, override val message: String) : RuntimeException(message)

fun badRequest(message: String, code: String = "bad_request") = ApiException(400, code, message)
fun notFound(message: String = "Not found.") = ApiException(404, "not_found", message)
fun forbidden(message: String, code: String = "forbidden") = ApiException(403, code, message)
fun conflict(message: String, code: String) = ApiException(409, code, message)
fun tooMany(message: String, code: String) = ApiException(429, code, message)

interface SmsSender {
    fun send(phone: String, text: String)
}

/**
 * Twilio's Messages API. Untested against the live service from this repo.
 * Indian numbers also need DLT registration through the provider (SOCIAL.md §4).
 */
class TwilioSms(private val sid: String, private val token: String, private val from: String) : SmsSender {
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()

    override fun send(phone: String, text: String) {
        val form = mapOf("To" to phone, "From" to from, "Body" to text).entries
            .joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, Charsets.UTF_8)}" }
        val auth = Base64.getEncoder().encodeToString("$sid:$token".toByteArray())
        val req = HttpRequest.newBuilder(URI("https://api.twilio.com/2010-04-01/Accounts/$sid/Messages.json"))
            .header("Authorization", "Basic $auth")
            .header("Content-Type", "application/x-www-form-urlencoded")
            .timeout(Duration.ofSeconds(15))
            .POST(HttpRequest.BodyPublishers.ofString(form))
            .build()
        val res = http.send(req, HttpResponse.BodyHandlers.ofString())
        if (res.statusCode() !in 200..299) throw ApiException(502, "sms_failed", "Couldn't send the code. Try again shortly.")
    }
}

/**
 * Phone sign-in with a 6-digit code. Codes and session tokens are stored only as
 * SHA-256 hashes. Limits: 10-minute codes, 5 attempts per code, 30 s between
 * sends, 5 sends an hour per number.
 */
class AuthService(
    private val db: Db,
    private val clock: Clock,
    private val sms: SmsSender?,
    private val devMode: Boolean,
    private val reviewLogin: Pair<String, String>?,
) {
    private val log = LoggerFactory.getLogger("auth")
    private val random = SecureRandom()

    fun start(rawPhone: String): AuthStartReply {
        val phone = normalizePhone(rawPhone)
        val review = reviewLogin?.takeIf { it.first == phone }
        if (review == null && sms == null && !devMode) {
            throw ApiException(503, "sms_not_configured", "Sign-in by text isn't set up on this server yet.")
        }
        val now = Instant.now(clock)
        val code = review?.second ?: (100_000 + random.nextInt(900_000)).toString()
        db.tx {
            val row = one("SELECT last_sent, window_start, sends_in_window FROM otps WHERE phone = ? FOR UPDATE", phone) {
                Triple(it.instant("last_sent"), it.instant("window_start"), it.getInt("sends_in_window"))
            }
            var windowStart = now
            var sends = 0
            if (row != null) {
                val (lastSent, ws, n) = row
                val wait = RESEND_SECONDS - Duration.between(lastSent, now).seconds
                if (wait > 0) throw tooMany("Wait $wait seconds before asking for another code.", "resend_too_soon")
                if (Duration.between(ws, now) < Duration.ofHours(1)) {
                    windowStart = ws
                    sends = n
                }
                if (sends >= SENDS_PER_HOUR) throw tooMany("Too many codes for this number. Try again in an hour.", "too_many_codes")
            }
            update(
                """INSERT INTO otps (phone, code_hash, expires_at, attempts, last_sent, window_start, sends_in_window)
                   VALUES (?, ?, ?, 0, ?, ?, ?)
                   ON CONFLICT (phone) DO UPDATE SET code_hash = excluded.code_hash, expires_at = excluded.expires_at,
                     attempts = 0, last_sent = excluded.last_sent, window_start = excluded.window_start,
                     sends_in_window = excluded.sends_in_window""",
                phone, hash("$phone:$code"), now.plus(CODE_TTL), now, windowStart, sends + 1,
            )
        }
        if (review == null && sms != null && !devMode) {
            sms.send(phone, "$code is your Choicky code. It expires in 10 minutes. Don't share it.")
        }
        if (devMode && review == null) log.info("dev-mode code issued for ${mask(phone)}")
        return AuthStartReply(RESEND_SECONDS.toInt(), devCode = if (devMode && review == null) code else null)
    }

    fun verify(rawPhone: String, code: String): AuthVerifyReply {
        val phone = normalizePhone(rawPhone)
        val now = Instant.now(clock)
        val userId = db.tx {
            val row = one("SELECT code_hash, expires_at, attempts FROM otps WHERE phone = ? FOR UPDATE", phone) {
                Triple(it.getString("code_hash"), it.instant("expires_at"), it.getInt("attempts"))
            } ?: throw badRequest("Ask for a new code.", "code_expired")
            val (codeHash, expires, attempts) = row
            if (expires.isBefore(now)) throw badRequest("That code has expired. Ask for a new one.", "code_expired")
            if (attempts >= MAX_ATTEMPTS) throw tooMany("Too many wrong codes. Ask for a new one.", "too_many_attempts")
            val ok = MessageDigest.isEqual(codeHash.toByteArray(), hash("$phone:${code.trim()}").toByteArray())
            if (!ok) {
                update("UPDATE otps SET attempts = attempts + 1 WHERE phone = ?", phone)
                return@tx null
            }
            update("DELETE FROM otps WHERE phone = ?", phone)
            one(
                "INSERT INTO users (phone) VALUES (?) ON CONFLICT (phone) DO UPDATE SET last_active = now() RETURNING id",
                phone,
            ) { it.uuid("id") }!!
        } ?: throw badRequest("That code isn't right.", "wrong_code")

        val token = ByteArray(32).also(random::nextBytes).let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }
        val hasProfile = db.tx {
            update("INSERT INTO sessions (token_hash, user_id) VALUES (?, ?)", hash(token), userId)
            exists("SELECT 1 FROM profiles WHERE user_id = ?", userId)
        }
        return AuthVerifyReply(token, userId.toString(), hasProfile)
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

    companion object {
        const val RESEND_SECONDS = 30L
        const val SENDS_PER_HOUR = 5
        const val MAX_ATTEMPTS = 5
        val CODE_TTL: Duration = Duration.ofMinutes(10)
        private val E164 = Regex("^\\+[1-9]\\d{7,14}$")

        /** "+91 98765-43210" → "+919876543210". Requires the country code. */
        fun normalizePhone(raw: String): String {
            val p = raw.replace(Regex("[\\s()\\-.]"), "")
            if (!E164.matches(p)) throw badRequest("Enter your number with its country code, like +91 98765 43210.", "bad_phone")
            return p
        }

        fun hash(s: String): String =
            MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

        private fun mask(phone: String) = phone.take(3) + "•••" + phone.takeLast(2)
    }
}
