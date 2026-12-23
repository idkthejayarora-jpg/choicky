package com.choicky.server

import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.KeyFactory
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.UUID
import java.util.concurrent.Executors
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.slf4j.LoggerFactory

/*
 * Telling phones there's news the moment there is. What Google carries is only that: a knock,
 * with no names, words or kinds of news in it. The phone then asks this server what happened
 * (SocialStore.updates) and words it itself, exactly as its 15-minute check does.
 */

/** Knocks on one phone. False when that phone is gone for good, so its address can be forgotten. */
fun interface PushSender {
    fun knock(token: String): Boolean
}

/**
 * Firebase Cloud Messaging over its HTTP v1 API, on with FCM_SERVICE_ACCOUNT (the service
 * account's JSON key). Signs its own access token, so there's no Google library to carry.
 */
class FcmSender(serviceAccount: String, private val clock: Clock = Clock.systemUTC(), private val endpoint: String = "https://fcm.googleapis.com") : PushSender {
    private val log = LoggerFactory.getLogger("push")
    private val account = Json.parseToJsonElement(serviceAccount).jsonObject
    private fun field(name: String) = requireNotNull(account[name]?.jsonPrimitive?.content) { "FCM_SERVICE_ACCOUNT has no $name" }
    private val project = field("project_id")
    private val email = field("client_email")
    private val tokenUri = field("token_uri")
    private val key: PrivateKey = field("private_key").let { pem ->
        val der = Base64.getMimeDecoder().decode(pem.replace(Regex("-----[A-Z ]+-----"), ""))
        KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(der))
    }
    private val client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()
    private var access: Pair<String, Instant>? = null

    override fun knock(token: String): Boolean {
        val body = buildJsonObject {
            putJsonObject("message") {
                put("token", token)
                putJsonObject("data") { put("news", "1") }
                putJsonObject("android") {
                    // High, or a sleeping phone holds it back; one waiting knock is enough, and an hour-old one is stale.
                    put("priority", "HIGH")
                    put("collapse_key", "news")
                    put("ttl", "3600s")
                }
            }
        }.toString()
        val res = post("$endpoint/v1/projects/$project/messages:send", body, "application/json", "Bearer ${accessToken()}")
        if (res.statusCode() in 200..299) return true
        // 404 UNREGISTERED: uninstalled, or the address was replaced.
        if (res.statusCode() == 404 || "UNREGISTERED" in res.body()) return false
        if (res.statusCode() == 401) access = null
        log.warn("a push was refused with {}", res.statusCode())
        return true
    }

    @Synchronized
    private fun accessToken(): String {
        val now = Instant.now(clock)
        access?.let { (t, until) -> if (now.isBefore(until)) return t }
        val claims = buildJsonObject {
            put("iss", email)
            put("scope", "https://www.googleapis.com/auth/firebase.messaging")
            put("aud", tokenUri)
            put("iat", now.epochSecond)
            put("exp", now.epochSecond + 3600)
        }
        val unsigned = b64("""{"alg":"RS256","typ":"JWT"}""".toByteArray()) + "." + b64(claims.toString().toByteArray())
        val signature = Signature.getInstance("SHA256withRSA").apply { initSign(key); update(unsigned.toByteArray()) }.sign()
        val grant = URLEncoder.encode("urn:ietf:params:oauth:grant-type:jwt-bearer", Charsets.UTF_8)
        val res = post(tokenUri, "grant_type=$grant&assertion=$unsigned.${b64(signature)}", "application/x-www-form-urlencoded", null)
        check(res.statusCode() == 200) { "Google refused the service account (${res.statusCode()})" }
        val json = Json.parseToJsonElement(res.body()).jsonObject
        val token = json.getValue("access_token").jsonPrimitive.content
        val lasts = json["expires_in"]?.jsonPrimitive?.content?.toLongOrNull() ?: 3600
        access = token to now.plusSeconds((lasts - 300).coerceAtLeast(60))
        return token
    }

    private fun post(url: String, body: String, type: String, auth: String?): HttpResponse<String> {
        val req = HttpRequest.newBuilder(URI(url)).timeout(Duration.ofSeconds(20)).header("Content-Type", type)
        if (auth != null) req.header("Authorization", auth)
        return client.send(req.POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString())
    }

    private fun b64(b: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(b)
}

/**
 * Which phones belong to whom. An address hangs off a session, so signing out, a new password or
 * a suspension forgets it with nothing more to remember to do.
 */
class PushStore(private val db: Db, private val clock: Clock, private val sender: PushSender?) {
    private val log = LoggerFactory.getLogger("push")
    private val worker = Executors.newFixedThreadPool(2) { r -> Thread(r, "push").apply { isDaemon = true } }

    fun register(user: UUID, session: String, token: String) {
        if (token.isBlank() || token.length > 4096) throw badRequest("That isn't a push address.")
        db.tx {
            // One phone is one person's: whoever signed in on it last.
            update("DELETE FROM push_tokens WHERE token = ? OR session_hash = ?", token, AuthService.hash(session))
            update("INSERT INTO push_tokens (token, session_hash, user_id, at) VALUES (?, ?, ?, ?)", token, AuthService.hash(session), user, Instant.now(clock))
        }
    }

    /** Knocks on every phone of [users], in the background. Never fails whatever caused the news. */
    fun wake(users: Set<UUID>) {
        if (sender == null || users.isEmpty()) return
        worker.execute {
            try {
                val tokens = db.tx { query("SELECT token FROM push_tokens WHERE user_id = ANY(?::uuid[])", users) { it.getString("token") } }
                for (t in tokens) {
                    if (!sender.knock(t)) db.tx { update("DELETE FROM push_tokens WHERE token = ?", t) }
                }
            } catch (e: Exception) {
                // The phones' own 15-minute check still finds it.
                log.warn("couldn't push: {}", e.message)
            }
        }
    }
}
