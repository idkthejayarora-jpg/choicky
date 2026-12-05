package com.choicky.server

import com.choicky.core.Stat
import com.choicky.core.social.ApiError
import com.choicky.core.social.AuthStart
import com.choicky.core.social.AuthVerify
import com.choicky.core.social.LikeInput
import com.choicky.core.social.MessageInput
import com.choicky.core.social.PlanInput
import com.choicky.core.social.ProfileInput
import com.choicky.core.social.ReportInput
import com.choicky.core.social.UserRef
import io.ktor.http.CacheControl
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.http.content.staticFiles
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.forwardedheaders.XForwardedHeaders
import io.ktor.server.plugins.origin
import io.ktor.server.plugins.ratelimit.RateLimit
import io.ktor.server.plugins.ratelimit.RateLimitName
import io.ktor.server.plugins.ratelimit.rateLimit
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.path
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import java.io.File
import java.time.Clock
import java.time.ZoneId
import java.util.UUID
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

val apiJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

/** Everything the routes need. [db] is null in landing-page-only mode (no DATABASE_URL yet). */
class Services(
    val db: Db?,
    val auth: AuthService?,
    val social: SocialStore?,
    val plans: PlanStore?,
    val siteDir: File?,
    val fontsDir: File?,
    val devMode: Boolean,
)

data class Config(
    val port: Int,
    val databaseUrl: String?,
    val zone: ZoneId,
    val devMode: Boolean,
    val reviewLogin: Pair<String, String>?,
    val twilio: Triple<String, String, String>?,
    val siteDir: File?,
    val fontsDir: File?,
) {
    companion object {
        fun fromEnv(env: Map<String, String> = System.getenv()): Config {
            fun v(k: String) = env[k]?.trim()?.ifEmpty { null }
            return Config(
                port = v("PORT")?.toIntOrNull() ?: 8080,
                databaseUrl = v("DATABASE_URL"),
                zone = ZoneId.of(v("APP_TIMEZONE") ?: "Asia/Kolkata"),
                devMode = v("OTP_DEV_MODE") == "true",
                reviewLogin = v("REVIEW_LOGIN")?.split(":", limit = 2)?.takeIf { it.size == 2 }?.let { it[0] to it[1] },
                twilio = if (v("TWILIO_ACCOUNT_SID") != null && v("TWILIO_AUTH_TOKEN") != null && v("TWILIO_FROM") != null) {
                    Triple(v("TWILIO_ACCOUNT_SID")!!, v("TWILIO_AUTH_TOKEN")!!, v("TWILIO_FROM")!!)
                } else {
                    null
                },
                siteDir = File(v("SITE_DIR") ?: "site").takeIf { it.isDirectory },
                fontsDir = File(v("FONTS_DIR") ?: "fonts").takeIf { it.isDirectory },
            )
        }
    }
}

fun services(cfg: Config, clock: Clock = Clock.systemUTC()): Services {
    val log = LoggerFactory.getLogger("choicky")
    val db = cfg.databaseUrl?.let { Db.connect(DbUrl.parse(it)).also(Db::migrate) }
    if (db == null) log.warn("DATABASE_URL is not set: serving the landing page only; the API answers 503.")
    if (cfg.devMode) log.warn("OTP_DEV_MODE is on: sign-in codes are returned to the app. Never use this with real users.")
    val sms = cfg.twilio?.let { (sid, token, from) -> TwilioSms(sid, token, from) }
    return Services(
        db = db,
        auth = db?.let { AuthService(it, clock, sms, cfg.devMode, cfg.reviewLogin) },
        social = db?.let { SocialStore(it, clock, cfg.zone, apiJson) },
        plans = db?.let { PlanStore(it, clock) },
        siteDir = cfg.siteDir,
        fontsDir = cfg.fontsDir,
        devMode = cfg.devMode,
    )
}

fun main() {
    val cfg = Config.fromEnv()
    val s = services(cfg)
    embeddedServer(CIO, port = cfg.port, host = "0.0.0.0") { choicky(s) }.start(wait = true)
}

private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

fun Application.choicky(s: Services) {
    val log = LoggerFactory.getLogger("api")
    install(XForwardedHeaders)
    install(ContentNegotiation) { json(apiJson) }
    install(CallLogging) {
        filter { it.request.path().startsWith("/api") }
    }
    install(StatusPages) {
        exception<ApiException> { call, e -> call.respond(HttpStatusCode.fromValue(e.status), ApiError(e.code, e.message)) }
        exception<BadRequestException> { call, _ -> call.respond(HttpStatusCode.BadRequest, ApiError("bad_request", "That request didn't make sense.")) }
        exception<Throwable> { call, e ->
            log.error("unhandled", e)
            call.respond(HttpStatusCode.InternalServerError, ApiError("server_error", "Something went wrong on our side."))
        }
        status(HttpStatusCode.TooManyRequests) { call, _ ->
            call.respond(HttpStatusCode.TooManyRequests, ApiError("rate_limited", "Slow down a little and try again."))
        }
    }
    install(RateLimit) {
        register(RateLimitName("auth")) {
            rateLimiter(limit = 20, refillPeriod = 1.minutes)
            requestKey { it.request.origin.remoteHost }
        }
        register(RateLimitName("api")) {
            rateLimiter(limit = 240, refillPeriod = 1.minutes)
            requestKey { it.request.headers[HttpHeaders.Authorization] ?: it.request.origin.remoteHost }
        }
    }

    routing {
        get("/healthz") { call.respondText("ok") }
        get("/api/health") {
            call.respond(mapOf("api" to "ok", "database" to if (s.db != null) "ok" else "missing", "devMode" to s.devMode.toString()))
        }

        route("/api") {
            rateLimit(RateLimitName("auth")) {
                post("/auth/start") {
                    val body = call.receive<AuthStart>()
                    call.respond(io { s.need(s.auth).start(body.phone) })
                }
                post("/auth/verify") {
                    val body = call.receive<AuthVerify>()
                    call.respond(io { s.need(s.auth).verify(body.phone, body.code) })
                }
            }
            rateLimit(RateLimitName("api")) {
                post("/auth/logout") {
                    val token = call.bearer() ?: throw unauthorized()
                    io { s.need(s.auth).logout(token) }
                    call.respond(HttpStatusCode.NoContent)
                }
                meRoutes(s)
                peopleRoutes(s)
                chatRoutes(s)
                planRoutes(s)
            }
        }

        s.siteDir?.let { dir ->
            staticFiles("/", dir) {
                contentType { f -> if (f.extension == "otf") ContentType("font", "otf") else null }
                cacheControl { f ->
                    if (f.extension in setOf("webp", "svg", "png", "otf")) listOf(CacheControl.MaxAge(2_592_000)) else listOf(CacheControl.NoCache(null))
                }
            }
        }
        s.fontsDir?.let { dir ->
            staticFiles("/fonts", dir) {
                contentType { f -> if (f.extension == "otf") ContentType("font", "otf") else null }
                cacheControl { listOf(CacheControl.MaxAge(31_536_000)) }
            }
        }
    }
}

private fun Route.meRoutes(s: Services) {
    get("/me") {
        val me = call.user(s)
        call.respond(io { s.need(s.social).me(me) })
    }
    put("/me/profile") {
        val me = call.user(s)
        val body = call.receive<ProfileInput>()
        call.respond(io { s.need(s.social).saveProfile(me, body) })
    }
    delete("/me") {
        val me = call.user(s)
        io { s.need(s.social).deleteAccount(me) }
        call.respond(HttpStatusCode.NoContent)
    }
    post("/blocks") {
        val me = call.user(s)
        val body = call.receive<UserRef>()
        io { s.need(s.social).block(me, body.user.toUuid()) }
        call.respond(HttpStatusCode.NoContent)
    }
    post("/reports") {
        val me = call.user(s)
        val body = call.receive<ReportInput>()
        io { s.need(s.social).report(me, body.user.toUuid(), body.reason) }
        call.respond(HttpStatusCode.NoContent)
    }
}

private fun Route.peopleRoutes(s: Services) {
    get("/people/picks") {
        val me = call.user(s)
        call.respond(io { s.need(s.social).picks(me) })
    }
    get("/people/{id}") {
        val me = call.user(s)
        call.respond(io { s.need(s.social).profile(me, call.param("id")) })
    }
    post("/people/{id}/pass") {
        val me = call.user(s)
        io { s.need(s.social).pass(me, call.param("id")) }
        call.respond(HttpStatusCode.NoContent)
    }
    post("/likes") {
        val me = call.user(s)
        val body = call.receive<LikeInput>()
        call.respond(io { s.need(s.social).like(me, body) })
    }
    get("/likes/incoming") {
        val me = call.user(s)
        call.respond(io { s.need(s.social).incoming(me) })
    }
}

private fun Route.chatRoutes(s: Services) {
    get("/matches") {
        val me = call.user(s)
        call.respond(io { s.need(s.social).matches(me) })
    }
    delete("/matches/{id}") {
        val me = call.user(s)
        io { s.need(s.social).unmatch(me, call.param("id")) }
        call.respond(HttpStatusCode.NoContent)
    }
    get("/matches/{id}/messages") {
        val me = call.user(s)
        val after = call.request.queryParameters["after"]?.toLongOrNull() ?: 0L
        call.respond(io { s.need(s.social).messages(me, call.param("id"), after) })
    }
    post("/matches/{id}/messages") {
        val me = call.user(s)
        val body = call.receive<MessageInput>()
        call.respond(io { s.need(s.social).send(me, call.param("id"), body.body) })
    }
}

private fun Route.planRoutes(s: Services) {
    get("/plans") {
        val me = call.user(s)
        val stat = call.request.queryParameters["stat"]?.let { q -> Stat.entries.firstOrNull { it.name.equals(q, ignoreCase = true) } }
        val mine = call.request.queryParameters["scope"] == "mine"
        call.respond(io { s.need(s.plans).list(me, stat, mine) })
    }
    post("/plans") {
        val me = call.user(s)
        val body = call.receive<PlanInput>()
        call.respond(io { s.need(s.plans).create(me, body) })
    }
    get("/plans/{id}") {
        val me = call.user(s)
        call.respond(io { s.need(s.plans).detail(me, call.param("id")) })
    }
    post("/plans/{id}/join") {
        val me = call.user(s)
        call.respond(io { s.need(s.plans).join(me, call.param("id")) })
    }
    post("/plans/{id}/leave") {
        val me = call.user(s)
        call.respond(io { s.need(s.plans).leave(me, call.param("id")) })
    }
    post("/plans/{id}/cancel") {
        val me = call.user(s)
        call.respond(io { s.need(s.plans).cancel(me, call.param("id")) })
    }
    post("/plans/{id}/remove") {
        val me = call.user(s)
        val body = call.receive<UserRef>()
        call.respond(io { s.need(s.plans).remove(me, call.param("id"), body.user.toUuid()) })
    }
}

private fun <T> Services.need(x: T?): T = x ?: throw ApiException(503, "no_database", "Choicky Social isn't switched on for this server yet.")

private fun unauthorized() = ApiException(401, "unauthorized", "Sign in again.")

private fun ApplicationCall.bearer(): String? =
    request.headers[HttpHeaders.Authorization]?.takeIf { it.startsWith("Bearer ", ignoreCase = true) }?.substring(7)?.trim()

private suspend fun ApplicationCall.user(s: Services): UUID {
    val token = bearer() ?: throw unauthorized()
    val auth = s.need(s.auth)
    return io { auth.userFor(token) } ?: throw unauthorized()
}

private fun ApplicationCall.param(name: String): UUID = parameters[name]!!.toUuid()

private fun String.toUuid(): UUID = runCatching { UUID.fromString(this) }.getOrElse { throw notFound() }
