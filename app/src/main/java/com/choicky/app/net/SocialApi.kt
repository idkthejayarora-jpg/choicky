package com.choicky.app.net

import com.choicky.core.Stat
import com.choicky.core.social.ApiError
import com.choicky.core.social.AuthStart
import com.choicky.core.social.AuthStartReply
import com.choicky.core.social.AuthVerify
import com.choicky.core.social.AuthVerifyReply
import com.choicky.core.social.IncomingLike
import com.choicky.core.social.LikeInput
import com.choicky.core.social.LikeReply
import com.choicky.core.social.MatchSummary
import com.choicky.core.social.Me
import com.choicky.core.social.Message
import com.choicky.core.social.MessageInput
import com.choicky.core.social.Picks
import com.choicky.core.social.PlanDetail
import com.choicky.core.social.PlanInput
import com.choicky.core.social.PlanSummary
import com.choicky.core.social.ProfileInput
import com.choicky.core.social.PublicProfile
import com.choicky.core.social.ReportInput
import com.choicky.core.social.UserRef
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.net.UnknownServiceException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer

/** An API failure: [status] 0 means the server couldn't be reached. [code] is the server's stable error code. */
class SocialException(val status: Int, val code: String, message: String) : Exception(message)

val SocialJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

/**
 * Blocking HTTP client for the Choicky server, on java.net only (no Android
 * dependency). Call it from a background dispatcher.
 */
class SocialApi(baseUrl: String, private val token: String?) {
    private val base = baseUrl.trimEnd('/')

    fun authStart(phone: String): AuthStartReply = call("POST", "/api/auth/start", AuthStart(phone))
    fun authVerify(phone: String, code: String): AuthVerifyReply = call("POST", "/api/auth/verify", AuthVerify(phone, code))
    fun logout(): Unit = call("POST", "/api/auth/logout", null as Unit?)

    fun me(): Me = call("GET", "/api/me", null as Unit?)
    fun saveProfile(input: ProfileInput): Me = call("PUT", "/api/me/profile", input)
    fun deleteAccount(): Unit = call("DELETE", "/api/me", null as Unit?)

    fun picks(): Picks = call("GET", "/api/people/picks", null as Unit?)
    fun person(id: String): PublicProfile = call("GET", "/api/people/${enc(id)}", null as Unit?)
    fun pass(id: String): Unit = call("POST", "/api/people/${enc(id)}/pass", null as Unit?)
    fun like(input: LikeInput): LikeReply = call("POST", "/api/likes", input)
    fun incoming(): List<IncomingLike> = call("GET", "/api/likes/incoming", null as Unit?)

    fun matches(): List<MatchSummary> = call("GET", "/api/matches", null as Unit?)
    fun unmatch(id: String): Unit = call("DELETE", "/api/matches/${enc(id)}", null as Unit?)
    fun messages(id: String, after: Long): List<Message> = call("GET", "/api/matches/${enc(id)}/messages?after=$after", null as Unit?)
    fun send(id: String, body: String): Message = call("POST", "/api/matches/${enc(id)}/messages", MessageInput(body))

    fun plans(stat: Stat?, mine: Boolean = false): List<PlanSummary> {
        val q = when {
            mine -> "?scope=mine"
            stat != null -> "?stat=${stat.name.lowercase()}"
            else -> ""
        }
        return call("GET", "/api/plans$q", null as Unit?)
    }
    fun plan(id: String): PlanDetail = call("GET", "/api/plans/${enc(id)}", null as Unit?)
    fun hostPlan(input: PlanInput): PlanDetail = call("POST", "/api/plans", input)
    fun join(id: String): PlanDetail = call("POST", "/api/plans/${enc(id)}/join", null as Unit?)
    fun leave(id: String): PlanDetail = call("POST", "/api/plans/${enc(id)}/leave", null as Unit?)
    fun cancel(id: String): PlanDetail = call("POST", "/api/plans/${enc(id)}/cancel", null as Unit?)
    fun remove(id: String, user: String): PlanDetail = call("POST", "/api/plans/${enc(id)}/remove", UserRef(user))

    fun block(user: String): Unit = call("POST", "/api/blocks", UserRef(user))
    fun report(user: String, reason: String): Unit = call("POST", "/api/reports", ReportInput(user, reason))

    private inline fun <reified I, reified O> call(method: String, path: String, body: I?): O =
        exchange(method, path, body?.let { SocialJson.encodeToString(serializer<I>(), it) }, serializer<O>())

    @Suppress("UNCHECKED_CAST")
    private fun <O> exchange(method: String, path: String, body: String?, out: KSerializer<O>): O {
        val conn = try {
            URI("$base$path").toURL().openConnection() as HttpURLConnection
        } catch (e: Exception) {
            throw SocialException(0, "bad_server", "The server address isn't valid.")
        }
        try {
            conn.requestMethod = method
            conn.connectTimeout = 10_000
            conn.readTimeout = 20_000
            conn.setRequestProperty("Accept", "application/json")
            token?.let { conn.setRequestProperty("Authorization", "Bearer $it") }
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toByteArray()) }
            }
            val status = conn.responseCode
            val text = (if (status >= 400) conn.errorStream else conn.inputStream)?.use { it.readBytes().decodeToString() }.orEmpty()
            if (status >= 400) {
                val err = runCatching { SocialJson.decodeFromString(ApiError.serializer(), text) }.getOrNull()
                throw SocialException(status, err?.error ?: "http_$status", err?.message ?: "Something went wrong (HTTP $status).")
            }
            if (status == 204 || text.isEmpty()) return Unit as O
            return SocialJson.decodeFromString(out, text)
        } catch (e: UnknownServiceException) {
            // Android refuses plain HTTP outside debug builds (network_security_config.xml).
            throw SocialException(0, "cleartext", "This server needs an https:// address.")
        } catch (e: IOException) {
            throw SocialException(0, "offline", "Can't reach Choicky right now. Check your connection.")
        } finally {
            conn.disconnect()
        }
    }

    // The (String, Charset) overload needs API 33; this one works on every Android version.
    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
}
