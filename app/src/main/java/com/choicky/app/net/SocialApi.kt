package com.choicky.app.net

import com.choicky.core.Stat
import com.choicky.core.social.ApiError
import com.choicky.core.social.AttendanceInput
import com.choicky.core.social.AuthReply
import com.choicky.core.social.ChoreAfter
import com.choicky.core.social.ChoreAfterReply
import com.choicky.core.social.ChoreAnswer
import com.choicky.core.social.ChoreAsk
import com.choicky.core.social.ChoreBoard
import com.choicky.core.social.ChoreDetail
import com.choicky.core.social.ChoreInput
import com.choicky.core.social.CityPulse
import com.choicky.core.social.Commute
import com.choicky.core.social.CommuteInput
import com.choicky.core.social.Deck
import com.choicky.core.social.Filters
import com.choicky.core.social.ForgotPassword
import com.choicky.core.social.LocationInput
import com.choicky.core.social.MatchSummary
import com.choicky.core.social.Me
import com.choicky.core.social.Message
import com.choicky.core.social.MessageInput
import com.choicky.core.social.Passport
import com.choicky.core.social.PhotoList
import com.choicky.core.social.PhotoOrder
import com.choicky.core.social.PlanDetail
import com.choicky.core.social.PlanInput
import com.choicky.core.social.PlanMessage
import com.choicky.core.social.PlanMessageInput
import com.choicky.core.social.PlanSummary
import com.choicky.core.social.ProfileInput
import com.choicky.core.social.PublicProfile
import com.choicky.core.social.PushInput
import com.choicky.core.social.ReportInput
import com.choicky.core.social.ResetPassword
import com.choicky.core.social.SignIn
import com.choicky.core.social.SignUp
import com.choicky.core.social.Spark
import com.choicky.core.social.SparkInput
import com.choicky.core.social.SwipeInput
import com.choicky.core.social.SwipeReply
import com.choicky.core.social.Updates
import com.choicky.core.social.UserRef
import com.choicky.core.social.VerifyEmail
import com.choicky.core.social.WaitlistInput
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.net.UnknownServiceException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer

/** An API failure: [status] 0 means the server couldn't be reached. [code] is the server's stable error code. */
class SocialException(val status: Int, val code: String, message: String) : Exception(message) {
    companion object {
        /** The answer came for someone who has since signed out: there's nobody to tell. */
        const val ENDED = "ended"
    }
}

val SocialJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

/**
 * Blocking HTTP client for the Choicky server, on java.net only (no Android
 * dependency). Call it from a background dispatcher. An answer that arrives when the session is
 * no longer [live], good or bad, is [SocialException.ENDED].
 */
class SocialApi(baseUrl: String, private val token: String?, private val live: () -> Boolean = { true }) {
    private val base = baseUrl.trimEnd('/')

    fun signUp(email: String, password: String): AuthReply = call("POST", "/api/auth/signup", SignUp(email, password))
    fun signIn(email: String, password: String): AuthReply = call("POST", "/api/auth/signin", SignIn(email, password))
    /** Emails a code to set a new password, if there's an account. */
    fun forgotPassword(email: String): Unit = call("POST", "/api/auth/forgot", ForgotPassword(email))
    fun resetPassword(email: String, code: String, password: String): AuthReply = call("POST", "/api/auth/reset", ResetPassword(email, code, password))
    fun logout(): Unit = call("POST", "/api/auth/logout", NONE)

    fun me(): Me = call("GET", "/api/me", NONE)
    fun passport(): Passport = call("GET", "/api/me/passport", NONE)
    fun sendEmailCode(): Unit = call("POST", "/api/me/email/code", NONE)
    fun verifyEmail(code: String): Me = call("POST", "/api/me/email/verify", VerifyEmail(code))
    fun saveProfile(input: ProfileInput): Me = call("PUT", "/api/me/profile", input)
    fun saveFilters(filters: Filters): Me = call("PUT", "/api/me/filters", filters)
    fun setLocation(at: LocationInput): Unit = call("PUT", "/api/me/location", at)
    fun deleteAccount(): Unit = call("DELETE", "/api/me", NONE)

    /** [jpeg] is re-encoded by the server, which strips its metadata. */
    fun uploadPhoto(jpeg: ByteArray): PhotoList =
        decode(exchange("POST", "/api/me/photos", jpeg, "image/jpeg"), serializer())
    fun deletePhoto(id: String): PhotoList = call("DELETE", "/api/me/photos/${enc(id)}", NONE)
    fun reorderPhotos(ids: List<String>): PhotoList = call("PUT", "/api/me/photos/order", PhotoOrder(ids))
    fun photo(id: String): ByteArray = exchange("GET", "/api/photos/${enc(id)}", null, null, accept = "image/jpeg")

    fun deck(): Deck = call("GET", "/api/discover", NONE)
    fun swipe(to: String, like: Boolean): SwipeReply = call("POST", "/api/swipes", SwipeInput(to, like))
    /** Takes back the last pass; answers with the card. */
    fun rewind(): PublicProfile = call("POST", "/api/swipes/rewind", NONE)
    fun person(id: String): PublicProfile = call("GET", "/api/people/${enc(id)}", NONE)

    fun matches(): List<MatchSummary> = call("GET", "/api/matches", NONE)
    /** What happened after [since] (an instant), for the background check. */
    fun updates(since: String): Updates = call("GET", "/api/updates?since=${enc(since)}", NONE)
    fun unmatch(id: String): Unit = call("DELETE", "/api/matches/${enc(id)}", NONE)
    fun messages(id: String, after: Long): List<Message> = call("GET", "/api/matches/${enc(id)}/messages?after=$after", NONE)
    fun send(id: String, body: String, planId: String? = null): Message = call("POST", "/api/matches/${enc(id)}/messages", MessageInput(body, planId))

    fun plans(stat: Stat?, mine: Boolean = false): List<PlanSummary> {
        val q = when {
            mine -> "?scope=mine"
            stat != null -> "?stat=${stat.name.lowercase()}"
            else -> ""
        }
        return call("GET", "/api/plans$q", NONE)
    }
    fun sparks(): List<Spark> = call("GET", "/api/sparks", NONE)
    fun setSpark(hobby: String, on: Boolean): List<Spark> = call("PUT", "/api/sparks/${enc(hobby)}", SparkInput(on))
    fun planChat(id: String, after: Long): List<PlanMessage> = call("GET", "/api/plans/${enc(id)}/chat?after=$after", NONE)
    fun sayInPlan(id: String, body: String): PlanMessage = call("POST", "/api/plans/${enc(id)}/chat", PlanMessageInput(body))
    fun plan(id: String): PlanDetail = call("GET", "/api/plans/${enc(id)}", NONE)
    fun hostPlan(input: PlanInput): PlanDetail = call("POST", "/api/plans", input)
    fun join(id: String): PlanDetail = call("POST", "/api/plans/${enc(id)}/join", NONE)
    fun leave(id: String): PlanDetail = call("POST", "/api/plans/${enc(id)}/leave", NONE)
    fun cancel(id: String): PlanDetail = call("POST", "/api/plans/${enc(id)}/cancel", NONE)
    fun remove(id: String, user: String): PlanDetail = call("POST", "/api/plans/${enc(id)}/remove", UserRef(user))
    fun attendance(id: String, present: List<String>): PlanDetail =
        call("POST", "/api/plans/${enc(id)}/attendance", AttendanceInput(present))

    /** What's on in your city, by area. */
    fun city(): CityPulse = call("GET", "/api/city", NONE)
    fun waitFor(city: String): Me = call("PUT", "/api/me/waitlist", WaitlistInput(city))
    fun commutes(): List<Commute> = call("GET", "/api/commutes", NONE)
    fun setCommute(input: CommuteInput): List<Commute> = call("PUT", "/api/commutes", input)
    fun chores(): ChoreBoard = call("GET", "/api/chores", NONE)
    fun chore(id: String): ChoreDetail = call("GET", "/api/chores/${enc(id)}", NONE)
    fun postChore(input: ChoreInput): ChoreDetail = call("POST", "/api/chores", input)
    fun askChore(id: String, note: String): ChoreDetail = call("POST", "/api/chores/${enc(id)}/ask", ChoreAsk(note))
    fun unaskChore(id: String): ChoreDetail = call("DELETE", "/api/chores/${enc(id)}/ask", NONE)
    fun answerChore(id: String, user: String, yes: Boolean): ChoreDetail = call("POST", "/api/chores/${enc(id)}/answer", ChoreAnswer(user, yes))
    fun leaveChore(id: String): ChoreBoard = call("POST", "/api/chores/${enc(id)}/leave", NONE)
    fun cancelChore(id: String): ChoreBoard = call("POST", "/api/chores/${enc(id)}/cancel", NONE)
    fun removeFromChore(id: String, user: String): ChoreDetail = call("POST", "/api/chores/${enc(id)}/remove", UserRef(user))
    fun afterChore(id: String, input: ChoreAfter): ChoreAfterReply = call("POST", "/api/chores/${enc(id)}/after", input)
    /** Where Google can knock on this phone. Belongs to this sign-in, and goes with it. */
    fun registerPush(token: String): Unit = call("PUT", "/api/me/push", PushInput(token))

    fun block(user: String): Unit = call("POST", "/api/blocks", UserRef(user))
    fun report(input: ReportInput): Unit = call("POST", "/api/reports", input)

    private inline fun <reified I, reified O> call(method: String, path: String, body: I?): O {
        val json = body?.let { SocialJson.encodeToString(serializer<I>(), it).toByteArray() }
        return decode(exchange(method, path, json, json?.let { "application/json; charset=utf-8" }), serializer<O>())
    }

    @Suppress("UNCHECKED_CAST")
    private fun <O> decode(bytes: ByteArray, out: KSerializer<O>): O =
        if (bytes.isEmpty()) Unit as O else SocialJson.decodeFromString(out, bytes.decodeToString())

    private fun exchange(method: String, path: String, body: ByteArray?, type: String?, accept: String = "application/json"): ByteArray {
        val conn = try {
            URI("$base$path").toURL().openConnection() as HttpURLConnection
        } catch (e: Exception) {
            throw SocialException(0, "bad_server", "This build has no valid server address.")
        }
        try {
            conn.requestMethod = method
            conn.connectTimeout = 10_000
            conn.readTimeout = if (body != null && body.size > 100_000) 60_000 else 20_000
            conn.setRequestProperty("Accept", accept)
            token?.let { conn.setRequestProperty("Authorization", "Bearer $it") }
            if (body != null) {
                conn.doOutput = true
                // Streaming only for photos: in streaming mode a 401's error body can't be read.
                if (body.size > 64_000) conn.setFixedLengthStreamingMode(body.size)
                conn.setRequestProperty("Content-Type", type ?: "application/octet-stream")
                conn.outputStream.use { it.write(body) }
            }
            val status = conn.responseCode
            val bytes = (if (status >= 400) conn.errorStream else conn.inputStream)?.use { it.readBytes() } ?: ByteArray(0)
            if (!live()) throw SocialException(-1, SocialException.ENDED, "Signed out.")
            if (status >= 400) {
                val err = runCatching { SocialJson.decodeFromString(ApiError.serializer(), bytes.decodeToString()) }.getOrNull()
                throw SocialException(status, err?.error ?: "http_$status", err?.message ?: "Something went wrong (HTTP $status).")
            }
            return if (status == 204) ByteArray(0) else bytes
        } catch (e: UnknownServiceException) {
            // Android refuses plain HTTP outside debug builds (network_security_config.xml).
            throw SocialException(0, "cleartext", "This build's server needs an https:// address.")
        } catch (e: IOException) {
            throw SocialException(0, "offline", "Can't reach Choicky right now. Check your connection.")
        } finally {
            conn.disconnect()
        }
    }

    // The (String, Charset) overload needs API 33; this one works on every Android version.
    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private companion object {
        /** "No body": typed as Unit so [call] can infer its input type. */
        val NONE: Unit? = null
    }
}
