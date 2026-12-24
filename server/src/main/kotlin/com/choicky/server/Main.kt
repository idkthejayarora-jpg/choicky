package com.choicky.server

import com.choicky.core.Stat
import com.choicky.core.social.ApiError
import com.choicky.core.social.AttendanceInput
import com.choicky.core.social.AreaPulse
import com.choicky.core.social.ChoreAfter
import com.choicky.core.social.ChoreAnswer
import com.choicky.core.social.ChoreAsk
import com.choicky.core.social.ChoreInput
import com.choicky.core.social.Cities
import com.choicky.core.social.CityPulse
import com.choicky.core.social.CommuteInput
import com.choicky.core.social.WaitlistInput
import com.choicky.core.social.Filters
import com.choicky.core.social.ForgotPassword
import com.choicky.core.social.LocationInput
import com.choicky.core.social.MessageInput
import com.choicky.core.social.PhotoOrder
import com.choicky.core.social.PlanInput
import com.choicky.core.social.PlanMessageInput
import com.choicky.core.social.ProfileInput
import com.choicky.core.social.PushInput
import com.choicky.core.social.ReportInput
import com.choicky.core.social.ResetPassword
import com.choicky.core.social.SignIn
import com.choicky.core.social.SignUp
import com.choicky.core.social.SocialLimits
import com.choicky.core.social.SparkInput
import com.choicky.core.social.SwipeInput
import com.choicky.core.social.UserRef
import com.choicky.core.social.VerifyEmail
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
import io.ktor.server.plugins.partialcontent.PartialContent
import io.ktor.server.plugins.ratelimit.RateLimit
import io.ktor.server.plugins.ratelimit.RateLimitName
import io.ktor.server.plugins.ratelimit.rateLimit
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.path
import io.ktor.server.request.receive
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondRedirect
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
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import io.ktor.utils.io.readRemaining
import kotlinx.io.readByteArray
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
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
    val photos: PhotoStore?,
    val siteDir: File?,
    val fontsDir: File?,
    val admin: AdminStore? = null,
    /** Null when ADMIN_TOKEN isn't set (or is too short): the admin API then answers 404. */
    val adminKey: AdminKey? = null,
    val clock: Clock = Clock.systemUTC(),
    val zone: ZoneId = ZoneId.of("Asia/Kolkata"),
    val sparks: SparkStore? = null,
    val moderation: ModerationStore? = null,
    val chores: ChoreStore? = null,
    val push: PushStore? = null,
    val commutes: CommuteStore? = null,
    val mailer: Mailer? = null,
    val certFingerprints: List<String> = emptyList(),
    /** Railway's deploy details, shown in the admin console. */
    val commit: String? = null,
    val region: String? = null,
)

data class Config(
    val port: Int,
    val databaseUrl: String?,
    val zone: ZoneId,
    val siteDir: File?,
    val fontsDir: File?,
    /** Lowered only in tests, where hashing at full strength would make every sign-up slow. */
    val passwordIterations: Int = Passwords.DEFAULT_ITERATIONS,
    /** Opens the admin console (/admin). At least [AdminKey.MIN_LENGTH] characters, or the console stays off. */
    val adminToken: String? = null,
    val commit: String? = null,
    val region: String? = null,
    /** Email, for confirming addresses and new passwords: a Resend API key, and who it's from. Both or neither. */
    val resendKey: String? = null,
    val mailFrom: String? = null,
    /** Push notifications: the Firebase service account's JSON key. */
    val fcmAccount: String? = null,
    /** Cities taking new people. */
    val openCities: Set<String> = Cities.open.map { it.id }.toSet(),
    /** SHA-256 fingerprints of the app's signing certificates, so Android opens shared links in the app. */
    val certFingerprints: List<String> = emptyList(),
) {
    companion object {
        private val CERT = Regex("([0-9A-F]{2}:){31}[0-9A-F]{2}")

        fun fromEnv(env: Map<String, String> = System.getenv()): Config {
            fun v(k: String) = env[k]?.trim()?.ifEmpty { null }
            return Config(
                port = v("PORT")?.toIntOrNull() ?: 8080,
                databaseUrl = v("DATABASE_URL"),
                zone = ZoneId.of(v("APP_TIMEZONE") ?: "Asia/Kolkata"),
                siteDir = File(v("SITE_DIR") ?: "site").takeIf { it.isDirectory },
                fontsDir = File(v("FONTS_DIR") ?: "fonts").takeIf { it.isDirectory },
                adminToken = v("ADMIN_TOKEN"),
                commit = v("RAILWAY_GIT_COMMIT_SHA"),
                region = v("RAILWAY_REPLICA_REGION"),
                resendKey = v("RESEND_API_KEY"),
                mailFrom = v("MAIL_FROM"),
                fcmAccount = v("FCM_SERVICE_ACCOUNT"),
                openCities = v("OPEN_CITIES")?.split(',', ' ')?.map { it.trim() }?.filter { Cities[it] != null }?.toSet()?.ifEmpty { null } ?: Cities.open.map { it.id }.toSet(),
                certFingerprints = v("ANDROID_CERT_SHA256").orEmpty().split(',', ' ', '\n').map { it.trim().uppercase() }.filter { CERT.matches(it) },
            )
        }
    }
}

fun services(cfg: Config, clock: Clock = Clock.systemUTC(), mail: Mailer? = null, push: PushSender? = null): Services {
    val log = LoggerFactory.getLogger("choicky")
    val db = cfg.databaseUrl?.let { Db.connectWhenReady(it, log = log::warn) }
    if (db == null) log.warn("DATABASE_URL is not set: serving the landing page only; the API answers 503.")
    val adminKey = cfg.adminToken?.let { t ->
        if (t.length >= AdminKey.MIN_LENGTH) AdminKey(t)
        else null.also { log.warn("ADMIN_TOKEN is shorter than {} characters, so the admin console stays off.", AdminKey.MIN_LENGTH) }
    }
    val mailer = mail ?: if (cfg.resendKey != null && cfg.mailFrom != null) ResendMailer(cfg.resendKey, cfg.mailFrom) else null
    if (db != null && mailer == null) log.warn("RESEND_API_KEY and MAIL_FROM aren't set: nobody can reset a password or confirm an email.")
    // A key that can't be read turns push off and says so; it must never stop the server starting.
    val sender = push ?: cfg.fcmAccount?.let { json ->
        runCatching { FcmSender(json) }.onFailure { log.warn("FCM_SERVICE_ACCOUNT can't be used, so push is off: {}", it.message) }.getOrNull()
    }
    if (db != null && sender == null) log.warn("No FCM_SERVICE_ACCOUNT: phones hear news from their own check, about every 15 minutes.")
    val social = db?.let { SocialStore(it, clock, cfg.zone, apiJson, mail = mailer != null, openCities = cfg.openCities) }
    val pushes = db?.let { PushStore(it, clock, sender) }
    db?.onNews = pushes?.let { p -> { users -> p.wake(users) } }
    return Services(
        db = db,
        auth = db?.let { AuthService(it, clock, Passwords(cfg.passwordIterations), mailer) },
        social = social,
        chores = if (db != null && social != null) ChoreStore(db, clock, cfg.zone, social, needEmail = mailer != null) else null,
        push = pushes,
        commutes = db?.let { CommuteStore(it, clock) },
        mailer = mailer,
        plans = db?.let { PlanStore(it, clock, hostsNeedEmail = mailer != null) },
        sparks = db?.let { SparkStore(it, clock) },
        moderation = db?.let { ModerationStore(it, clock, apiJson) },
        certFingerprints = cfg.certFingerprints,
        photos = db?.let { PhotoStore(it) },
        siteDir = cfg.siteDir,
        fontsDir = cfg.fontsDir,
        admin = db?.let { AdminStore(it, clock, cfg.zone, apiJson) },
        adminKey = adminKey,
        clock = clock,
        zone = cfg.zone,
        commit = cfg.commit,
        region = cfg.region,
    )
}

fun main() {
    val cfg = Config.fromEnv()
    val s = services(cfg)
    val plans = s.plans
    val social = s.social
    if (plans != null && social != null) housekeepingEvery10Minutes(plans, social, s.mailer)
    embeddedServer(CIO, port = cfg.port, host = "0.0.0.0") { choicky(s) }.start(wait = true)
}

/**
 * Closes check-in on finished plans and writes their credit, tells people whose city has opened, and forgets deleted accounts'
 * registration records after 180 days. Safe with several servers running.
 */
private fun housekeepingEvery10Minutes(plans: PlanStore, social: SocialStore, mailer: Mailer?) {
    val log = LoggerFactory.getLogger("housekeeping")
    Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "housekeeping").apply { isDaemon = true } }
        .scheduleWithFixedDelay({
            try {
                plans.settle().takeIf { it > 0 }?.let { log.info("settled {} plans", it) }
            } catch (e: Exception) {
                log.error("settling plans failed", e)
            }
            try {
                mailer?.let(social::tellWaiting)?.takeIf { it > 0 }?.let { log.info("told {} people their city is open", it) }
            } catch (e: Exception) {
                log.error("telling people waiting for a city failed", e)
            }
            try {
                social.purgeDeletedAccounts().takeIf { it > 0 }?.let { log.info("forgot {} deleted accounts", it) }
            } catch (e: Exception) {
                log.error("purging deleted accounts failed", e)
            }
        }, 1, 10, TimeUnit.MINUTES)
}

/** Far more than a city signing in at once needs, and about what one small server can hash. */
internal const val AUTH_PER_MINUTE = 300

internal suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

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
    // Byte ranges, so the site's film plays in Safari, which won't play a video without them.
    install(PartialContent)
    install(RateLimit) {
        register(RateLimitName("auth")) {
            rateLimiter(limit = 20, refillPeriod = 1.minutes)
            requestKey { it.request.origin.remoteHost }
        }
        // The one above trusts the proxy's word for who's calling. This one trusts nobody: every
        // sign-in, sign-up and code together, so faking addresses can't buy unlimited guesses.
        register(RateLimitName("auth-all")) {
            rateLimiter(limit = AUTH_PER_MINUTE, refillPeriod = 1.minutes)
            requestKey { "all" }
        }
        register(RateLimitName("admin")) {
            rateLimiter(limit = 300, refillPeriod = 1.minutes)
            requestKey { it.request.origin.remoteHost }
        }
        register(RateLimitName("public")) {
            rateLimiter(limit = 120, refillPeriod = 1.minutes)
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
            // Asks the database, rather than assuming: this is what says whether accounts work.
            val database = when {
                s.db == null -> "missing"
                runCatching { io { s.db.tx { one("SELECT 1") { it.getInt(1) } } } }.isSuccess -> "ok"
                else -> "unreachable"
            }
            call.respond(mapOf("api" to "ok", "database" to database))
        }

        route("/api") {
            rateLimit(RateLimitName("auth-all")) { rateLimit(RateLimitName("auth")) {
                post("/auth/signup") {
                    val body = call.receive<SignUp>()
                    call.respond(io { s.need(s.auth).signUp(body.email, body.password) })
                }
                post("/auth/signin") {
                    val body = call.receive<SignIn>()
                    call.respond(io { s.need(s.auth).signIn(body.email, body.password) })
                }
                post("/auth/forgot") {
                    val body = call.receive<ForgotPassword>()
                    io { s.need(s.auth).forgot(body.email) }
                    call.respond(HttpStatusCode.NoContent)
                }
                post("/auth/reset") {
                    val body = call.receive<ResetPassword>()
                    call.respond(io { s.need(s.auth).reset(body.email, body.code, body.password) })
                }
            } }
            rateLimit(RateLimitName("api")) {
                post("/auth/logout") {
                    val token = call.bearer() ?: throw unauthorized()
                    io { s.need(s.auth).logout(token) }
                    call.respond(HttpStatusCode.NoContent)
                }
                meRoutes(s)
                photoRoutes(s)
                peopleRoutes(s)
                chatRoutes(s)
                planRoutes(s)
                choreRoutes(s)
            }
            rateLimit(RateLimitName("admin")) {
                route("/admin") { adminRoutes(s) }
            }
        }

        // A shared plan: a page for anyone with the link, app or not (see PlanPage).
        rateLimit(RateLimitName("public")) {
            get("/p/{id}") {
                val proto = call.request.headers["X-Forwarded-Proto"] ?: call.request.origin.scheme
                val origin = "$proto://${call.request.headers[HttpHeaders.Host] ?: call.request.origin.serverHost}"
                val id = runCatching { java.util.UUID.fromString(call.parameters["id"]) }.getOrNull()
                val plan = if (id == null || s.plans == null) null else io { s.plans.public(id) }
                val html = if (plan == null) PlanPage.missing(origin) else PlanPage.html(plan, s.zone, origin)
                call.response.header(HttpHeaders.CacheControl, "no-cache")
                call.respondText(html, ContentType.Text.Html, if (plan == null) HttpStatusCode.NotFound else HttpStatusCode.OK)
            }
        }

        // Lets Android open shared plan links in the app without asking; see Config.certFingerprints.
        get("/.well-known/assetlinks.json") {
            call.respondText(assetLinks(s.certFingerprints), ContentType.Application.Json)
        }

        // The admin console's short address.
        get("/admin") { call.respondRedirect("/admin.html") }

        s.siteDir?.let { dir ->
            staticFiles("/", dir) {
                contentType { f ->
                    when (f.extension) {
                        "otf" -> ContentType("font", "otf")
                        "webmanifest" -> ContentType("application", "manifest+json")
                        else -> null
                    }
                }
                cacheControl { f ->
                    if (f.extension in setOf("webp", "svg", "png", "jpg", "otf", "mp4", "webm")) listOf(CacheControl.MaxAge(2_592_000)) else listOf(CacheControl.NoCache(null))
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

/** Digital Asset Links: which signed copies of the app may open this site's links. An empty list until they're set. */
internal fun assetLinks(fingerprints: List<String>): String = buildJsonArray {
    if (fingerprints.isNotEmpty()) addJsonObject {
        putJsonArray("relation") { add("delegate_permission/common.handle_all_urls") }
        putJsonObject("target") {
            put("namespace", "android_app")
            put("package_name", "com.choicky.app")
            putJsonArray("sha256_cert_fingerprints") { fingerprints.forEach { add(it) } }
        }
    }
}.toString()

private fun Route.meRoutes(s: Services) {
    get("/me") {
        val me = call.user(s)
        call.respond(io { s.need(s.social).me(me) })
    }
    get("/me/passport") {
        val me = call.user(s)
        call.respond(io { s.need(s.social).passport(me) })
    }
    // Where to knock when there's news. Belongs to this session, and goes with it.
    put("/me/push") {
        val token = call.bearer() ?: throw unauthorized()
        val me = call.user(s)
        val body = call.receive<PushInput>()
        io { s.need(s.push).register(me, token, body.token) }
        call.respond(HttpStatusCode.NoContent)
    }
    post("/me/email/code") {
        val me = call.user(s)
        io { s.need(s.auth).sendVerification(me) }
        call.respond(HttpStatusCode.NoContent)
    }
    post("/me/email/verify") {
        val me = call.user(s)
        val body = call.receive<VerifyEmail>()
        call.respond(io { s.need(s.auth).verify(me, body.code); s.need(s.social).me(me) })
    }
    put("/me/profile") {
        val me = call.user(s)
        val body = call.receive<ProfileInput>()
        call.respond(io { s.need(s.social).saveProfile(me, body) })
    }
    put("/me/filters") {
        val me = call.user(s)
        val body = call.receive<Filters>()
        call.respond(io { s.need(s.social).saveFilters(me, body) })
    }
    put("/me/location") {
        val me = call.user(s)
        val body = call.receive<LocationInput>()
        io { s.need(s.social).setLocation(me, body.lat, body.lng) }
        call.respond(HttpStatusCode.NoContent)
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
        io { s.need(s.social).report(me, body.user.toUuid(), body) }
        call.respond(HttpStatusCode.NoContent)
    }
}

private fun Route.photoRoutes(s: Services) {
    post("/me/photos") {
        val me = call.user(s)
        val declared = call.request.headers[HttpHeaders.ContentLength]?.toLongOrNull()
        if (declared != null && declared > SocialLimits.PHOTO_BYTES_MAX) throw badRequest("That photo is too large. Use one under 8 MB.", "photo_too_large")
        val bytes = call.receiveChannel().readRemaining(SocialLimits.PHOTO_BYTES_MAX + 1L).readByteArray()
        call.respond(io { s.need(s.photos).upload(me, bytes) })
    }
    delete("/me/photos/{id}") {
        val me = call.user(s)
        call.respond(io { s.need(s.photos).delete(me, call.param("id")) })
    }
    put("/me/photos/order") {
        val me = call.user(s)
        val body = call.receive<PhotoOrder>()
        call.respond(io { s.need(s.photos).reorder(me, body.ids) })
    }
    get("/photos/{id}") {
        val me = call.user(s)
        val bytes = io { s.need(s.photos).bytes(me, call.param("id")) }
        // A photo id never points at different bytes, so phones can keep it.
        call.response.header(HttpHeaders.CacheControl, "private, max-age=2592000, immutable")
        call.respondBytes(bytes, ContentType.Image.JPEG)
    }
}

private fun Route.peopleRoutes(s: Services) {
    get("/discover") {
        val me = call.user(s)
        call.respond(io { s.need(s.social).discover(me) })
    }
    post("/swipes") {
        val me = call.user(s)
        val body = call.receive<SwipeInput>()
        call.respond(io { s.need(s.social).swipe(me, body) })
    }
    // Takes back the last pass.
    post("/swipes/rewind") {
        val me = call.user(s)
        call.respond(io { s.need(s.social).rewind(me) })
    }
    get("/people/{id}") {
        val me = call.user(s)
        call.respond(io { s.need(s.social).profile(me, call.param("id")) })
    }
}

private fun Route.chatRoutes(s: Services) {
    // What happened since the app last looked, for its background check (see SocialStore.updates).
    get("/updates") {
        val me = call.user(s)
        val since = call.request.queryParameters["since"]?.let { runCatching { java.time.Instant.parse(it) }.getOrNull() }
            ?: java.time.Instant.now(s.clock).minus(java.time.Duration.ofHours(1))
        call.respond(io { s.need(s.social).updates(me, since) })
    }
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
        call.respond(io { s.need(s.social).send(me, call.param("id"), body.body, body.planId) })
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
    get("/plans/{id}/chat") {
        val me = call.user(s)
        val after = call.request.queryParameters["after"]?.toLongOrNull() ?: 0L
        call.respond(io { s.need(s.plans).chat(me, call.param("id"), after) })
    }
    post("/plans/{id}/chat") {
        val me = call.user(s)
        val body = call.receive<PlanMessageInput>()
        call.respond(io { s.need(s.plans).say(me, call.param("id"), body.body) })
    }
    get("/sparks") {
        val me = call.user(s)
        call.respond(io { s.need(s.sparks).list(me) })
    }
    put("/sparks/{hobby}") {
        val me = call.user(s)
        val body = call.receive<SparkInput>()
        call.respond(io { s.need(s.sparks).set(me, call.parameters["hobby"].orEmpty(), body.on) })
    }
    post("/plans/{id}/attendance") {
        val me = call.user(s)
        val body = call.receive<AttendanceInput>()
        call.respond(io { s.need(s.plans).attendance(me, call.param("id"), body.present) })
    }
}

private fun Route.choreRoutes(s: Services) {
    // The city now, by area: what this person could join, and roughly how many people are around.
    get("/city") {
        val me = call.user(s)
        call.respond(io {
            val (city, people) = s.need(s.social).around(me)
            val plans = s.need(s.plans).list(me, null, mine = false).filter { !it.isHost && it.going < it.capacity }.mapNotNull { it.place }.groupingBy { it }.eachCount()
            val chores = s.need(s.chores).board(me).open.mapNotNull { it.place }.groupingBy { it }.eachCount()
            CityPulse(city, (people.filterValues { it > 0 }.keys + plans.keys + chores.keys).sorted().map { AreaPulse(it, plans[it] ?: 0, chores[it] ?: 0, people[it] ?: 0) })
        })
    }
    get("/commutes") {
        val me = call.user(s)
        call.respond(io { s.need(s.commutes).list(me) })
    }
    put("/commutes") {
        val me = call.user(s)
        val body = call.receive<CommuteInput>()
        call.respond(io { s.need(s.commutes).set(me, body) })
    }
    put("/me/waitlist") {
        val me = call.user(s)
        val body = call.receive<WaitlistInput>()
        call.respond(io { s.need(s.social).waitFor(me, body.city) })
    }
    get("/chores") {
        val me = call.user(s)
        call.respond(io { s.need(s.chores).board(me) })
    }
    post("/chores") {
        val me = call.user(s)
        val body = call.receive<ChoreInput>()
        call.respond(io { s.need(s.chores).post(me, body) })
    }
    get("/chores/{id}") {
        val me = call.user(s)
        call.respond(io { s.need(s.chores).detail(me, call.param("id")) })
    }
    post("/chores/{id}/ask") {
        val me = call.user(s)
        val body = call.receive<ChoreAsk>()
        call.respond(io { s.need(s.chores).ask(me, call.param("id"), body.note) })
    }
    delete("/chores/{id}/ask") {
        val me = call.user(s)
        call.respond(io { s.need(s.chores).withdraw(me, call.param("id")) })
    }
    post("/chores/{id}/answer") {
        val me = call.user(s)
        val body = call.receive<ChoreAnswer>()
        call.respond(io { s.need(s.chores).answer(me, call.param("id"), body.user.toUuid(), body.yes) })
    }
    post("/chores/{id}/leave") {
        val me = call.user(s)
        call.respond(io { s.need(s.chores).leave(me, call.param("id")) })
    }
    post("/chores/{id}/cancel") {
        val me = call.user(s)
        call.respond(io { s.need(s.chores).cancel(me, call.param("id")) })
    }
    post("/chores/{id}/remove") {
        val me = call.user(s)
        val body = call.receive<UserRef>()
        call.respond(io { s.need(s.chores).remove(me, call.param("id"), body.user.toUuid()) })
    }
    post("/chores/{id}/after") {
        val me = call.user(s)
        val body = call.receive<ChoreAfter>()
        call.respond(io { s.need(s.chores).after(me, call.param("id"), body) })
    }
}

internal fun <T> Services.need(x: T?): T = x ?: throw ApiException(503, "no_database", "Choicky Social isn't switched on for this server yet.")

private fun unauthorized() = ApiException(401, "unauthorized", "Sign in again.")

private fun ApplicationCall.bearer(): String? =
    request.headers[HttpHeaders.Authorization]?.takeIf { it.startsWith("Bearer ", ignoreCase = true) }?.substring(7)?.trim()

private suspend fun ApplicationCall.user(s: Services): UUID {
    val token = bearer() ?: throw unauthorized()
    val auth = s.need(s.auth)
    return io { auth.userFor(token) } ?: throw unauthorized()
}

private fun ApplicationCall.param(name: String): UUID = parameters[name]!!.toUuid()

internal fun String.toUuid(): UUID = runCatching { UUID.fromString(this) }.getOrElse { throw notFound() }
