package com.choicky.server

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.Executors
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.add
import org.slf4j.LoggerFactory

/** Sends one plain-text email. Must return at once: how long it takes mustn't tell anyone whether an account exists. */
fun interface Mailer {
    fun send(to: String, subject: String, text: String)
}

/**
 * Email through Resend's HTTP API, on with RESEND_API_KEY and MAIL_FROM (an address on a domain
 * verified there). Sends in the background, trying a failed one twice more; addresses are never logged.
 */
class ResendMailer(private val key: String, private val from: String, private val endpoint: String = "https://api.resend.com/emails") : Mailer {
    private val log = LoggerFactory.getLogger("mail")
    private val client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()
    private val worker = Executors.newFixedThreadPool(2) { r -> Thread(r, "mail").apply { isDaemon = true } }

    override fun send(to: String, subject: String, text: String) {
        val body = buildJsonObject {
            put("from", from)
            putJsonArray("to") { add(to) }
            put("subject", subject)
            put("text", text)
        }.toString()
        worker.execute {
            repeat(3) { attempt ->
                val status = runCatching {
                    val req = HttpRequest.newBuilder(URI(endpoint)).timeout(Duration.ofSeconds(20))
                        .header("Authorization", "Bearer $key").header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body)).build()
                    client.send(req, HttpResponse.BodyHandlers.discarding()).statusCode()
                }.getOrElse { 0 }
                if (status in 200..299) return@execute
                log.warn("sending \"{}\" failed with {} (attempt {})", subject, if (status == 0) "no answer" else status, attempt + 1)
                // Refused outright (a bad key, an unverified domain): trying again won't help.
                if (status in 400..499 && status != 429) return@execute
                Thread.sleep(2_000L * (attempt + 1))
            }
        }
    }
}
