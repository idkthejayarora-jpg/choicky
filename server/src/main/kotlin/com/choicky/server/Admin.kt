package com.choicky.server

import com.choicky.core.social.Answer
import com.choicky.core.social.Cities
import com.choicky.core.social.Credit
import com.choicky.core.social.Gender
import com.choicky.core.social.Hobbies
import com.choicky.core.social.LookingFor
import com.choicky.core.social.Prompts
import com.choicky.core.social.Religion
import com.choicky.core.social.ReportKind
import com.choicky.core.social.SocialLimits
import com.choicky.core.social.Worlds
import com.choicky.core.social.ageOn
import io.ktor.http.ContentDisposition
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.receive
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import java.lang.management.ManagementFactory
import java.security.MessageDigest
import java.sql.ResultSet
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

/*
 * The admin console's API: the app's vitals and its data, for the person running Choicky.
 * Everything here needs the ADMIN_TOKEN from the server's environment; without one set,
 * the whole API answers 404. Message contents are never exposed, only counts, with one
 * exception: a conversation its own reporter chose to send with their report.
 */

// ------------------------------------------------------------------ what it returns

@Serializable
data class AdminVitals(val server: ServerVitals, val database: DbVitals? = null, val counts: AdminCounts? = null)

@Serializable
data class ServerVitals(
    val status: String,
    val now: String,
    val startedAt: String,
    val uptimeSeconds: Long,
    val commit: String? = null,
    val region: String? = null,
    val memoryUsedMb: Int,
    val memoryMaxMb: Int,
    val timezone: String,
)

@Serializable
data class DbVitals(val pingMs: Double, val sizeMb: Double, val schemaVersion: Int, val postgres: String)

@Serializable
data class AdminCounts(
    val accounts: Int,
    val profiles: Int,
    val completeProfiles: Int,
    val signups24h: Int,
    val signups7d: Int,
    val signups30d: Int,
    val active24h: Int,
    val active7d: Int,
    val active30d: Int,
    val photos: Int,
    val swipes: Int,
    val likes: Int,
    val matches: Int,
    val matches7d: Int,
    val messages: Int,
    val messages24h: Int,
    val plansUpcoming: Int,
    val plansPast: Int,
    val plansCancelled: Int,
    val planJoins: Int,
    val verifiedAttendances: Int,
    val blocks: Int,
    val reports: Int,
    val reports7d: Int,
    val deletedAccountsKept: Int,
    /** Waiting for a decision. */
    val reportsOpen: Int = 0,
    val suspended: Int = 0,
    val held: Int = 0,
)

/**
 * The numbers LAUNCH.md's stages are decided on, over the last 30 days. A null is "nothing to
 * measure yet", which isn't the same as zero.
 */
@Serializable
data class AdminGates(
    val activePeople: Int,
    /** Plans attended, as others confirmed, per active person. */
    val attendedPerPerson: Double? = null,
    /** Of everyone still on a plan when it happened, how many came; only plans where people said. */
    val showedUp: Double? = null,
    val plansHeld: Int = 0,
    val hosts: Int = 0,
    /** The share of those plans hosted by whoever hosts most: early on, probably you. */
    val busiestHostShare: Double? = null,
    val womenOfNewProfiles: Double? = null,
    /** Sparks that reached a group at least a week ago, in the last 60 days, and the share that became a plan within a week. */
    val sparkGroups: Int = 0,
    val sparksHosted: Double? = null,
    /** Joins made while some plans were picked out, and the share that were to one of the picks. */
    val joinsWithPicks: Int = 0,
    val joinedAPick: Double? = null,
    val reportsDecided: Int = 0,
    val decidedInADay: Double? = null,
    /** Chores that have started in the last 30 days, taken down or not, and the share anyone asked about. */
    val chores: Int = 0,
    val choresAsked: Double? = null,
    /** Chores someone was let into where anyone said how it went, and the share where two people met. */
    val choresTold: Int = 0,
    val choresMet: Double? = null,
    /** Reports per 100 times two people met, for chores and for plans: reports by someone who'd been on one with them in the week before. */
    val choreReports: Double? = null,
    val planReports: Double? = null,
)

@Serializable
data class DayCount(val day: String, val n: Int)

@Serializable
data class AdminSeries(
    val days: Int,
    val signups: List<DayCount>,
    val swipes: List<DayCount>,
    val matches: List<DayCount>,
    val messages: List<DayCount>,
    val plans: List<DayCount>,
)

@Serializable
data class Share(val label: String, val n: Int)

@Serializable
data class AdminBreakdowns(val cities: List<Share>, val waiting: List<Share>, val areas: List<Share>, val lookingFor: List<Share>, val genders: List<Share>, val hobbies: List<Share>)

@Serializable
data class AdminUser(
    val id: String,
    val email: String? = null,
    val name: String? = null,
    val age: Int? = null,
    val gender: String? = null,
    val city: String? = null,
    val lookingFor: String? = null,
    val signedUpAt: String,
    val lastActiveAt: String,
    val photos: Int,
    val matches: Int,
    val plans: Int,
    val reportsAgainst: Int,
    /** The hidden reliability score, 0 to 100; 50 is a newcomer. */
    val credit: Double,
    val suspendedAt: String? = null,
    val suspendedFor: String? = null,
    /** Out of Discover because enough people reported them, until someone decides. */
    val heldAt: String? = null,
)

@Serializable
data class AdminPage<T>(val total: Int, val offset: Int, val rows: List<T>)

@Serializable
data class AdminUserDetail(
    val user: AdminUser,
    val photos: List<String>,
    val hobbies: List<String>,
    val answers: List<Answer>,
    val religion: String? = null,
    val plans: List<AdminPlan>,
    val reports: List<AdminReport>,
)

@Serializable
data class AdminPlan(
    val id: String,
    val title: String,
    val hobby: String,
    val city: String,
    val area: String,
    val venue: String,
    val startsAt: String,
    val hostId: String,
    val hostName: String? = null,
    val capacity: Int,
    val members: Int,
    val attended: Int,
    val audience: String,
    val cancelled: Boolean,
    val settled: Boolean,
)

@Serializable
data class AdminReport(
    val id: Long,
    val at: String,
    val reason: String,
    val reporterId: String? = null,
    val reporterName: String? = null,
    val reportedId: String? = null,
    val reportedName: String? = null,
    val reportedEmail: String? = null,
    val kind: String = "",
    /** They had matched, or been on a plan together. */
    val met: Boolean = false,
    /** OPEN, UPHELD or DISMISSED. */
    val status: String = "OPEN",
    val resolvedAt: String? = null,
    val note: String? = null,
    /** The reporter sent the conversation with it; read it at /reports/{id}/chat. */
    val hasChat: Boolean = false,
)

@Serializable
data class DecisionInput(val verdict: String, val note: String = "")

@Serializable
data class SuspendInput(val reason: String = "")

// ------------------------------------------------------------------ queries

private val answersList = ListSerializer(Answer.serializer())

class AdminStore(private val db: Db, private val clock: Clock, private val zone: ZoneId, private val json: Json) {
    private fun now(): Instant = Instant.now(clock)
    private fun today(): LocalDate = LocalDate.now(clock.withZone(zone))

    fun database(): DbVitals = db.tx {
        val t0 = System.nanoTime()
        one("SELECT 1") { it.getInt(1) }
        val ping = (System.nanoTime() - t0) / 1e6
        DbVitals(
            pingMs = Math.round(ping * 10) / 10.0,
            sizeMb = Math.round((one("SELECT pg_database_size(current_database())") { it.getLong(1) } ?: 0) / 1048576.0 * 10) / 10.0,
            schemaVersion = one("SELECT coalesce(max(version), 0) FROM schema_version") { it.getInt(1) } ?: 0,
            postgres = one("SHOW server_version") { it.getString(1) } ?: "?",
        )
    }

    fun counts(): AdminCounts = db.tx {
        val now = now()
        val d1 = now.minus(Duration.ofDays(1))
        val d7 = now.minus(Duration.ofDays(7))
        val d30 = now.minus(Duration.ofDays(30))
        one(
            """SELECT
                 (SELECT count(*) FROM users) AS accounts,
                 (SELECT count(*) FROM profiles) AS profiles,
                 (SELECT count(*) FROM profiles p WHERE (SELECT count(*) FROM photos ph WHERE ph.user_id = p.user_id) >= ?) AS complete,
                 (SELECT count(*) FROM users WHERE created_at > ?) AS signups_1,
                 (SELECT count(*) FROM users WHERE created_at > ?) AS signups_7,
                 (SELECT count(*) FROM users WHERE created_at > ?) AS signups_30,
                 (SELECT count(*) FROM users WHERE last_active > ?) AS active_1,
                 (SELECT count(*) FROM users WHERE last_active > ?) AS active_7,
                 (SELECT count(*) FROM users WHERE last_active > ?) AS active_30,
                 (SELECT count(*) FROM photos) AS photos,
                 (SELECT count(*) FROM swipes) AS swipes,
                 (SELECT count(*) FROM swipes WHERE liked) AS likes,
                 (SELECT count(*) FROM matches) AS matches,
                 (SELECT count(*) FROM matches WHERE created_at > ?) AS matches_7,
                 (SELECT count(*) FROM messages) AS messages,
                 (SELECT count(*) FROM messages WHERE created_at > ?) AS messages_1,
                 (SELECT count(*) FROM plans WHERE kind = 'PLAN' AND NOT cancelled AND starts_at > ?) AS plans_upcoming,
                 (SELECT count(*) FROM plans WHERE kind = 'PLAN' AND NOT cancelled AND starts_at <= ?) AS plans_past,
                 (SELECT count(*) FROM plans WHERE kind = 'PLAN' AND cancelled) AS plans_cancelled,
                 (SELECT count(*) FROM plan_members) AS plan_joins,
                 (SELECT count(*) FROM plan_attendance) AS attended,
                 (SELECT count(*) FROM blocks) AS blocks,
                 (SELECT count(*) FROM reports) AS reports,
                 (SELECT count(*) FROM reports WHERE created_at > ?) AS reports_7,
                 (SELECT count(*) FROM deleted_accounts) AS deleted_kept,
                 (SELECT count(*) FROM reports WHERE status = 'OPEN') AS reports_open,
                 (SELECT count(*) FROM users WHERE suspended_at IS NOT NULL) AS suspended,
                 (SELECT count(*) FROM users WHERE held_at IS NOT NULL) AS held""",
            SocialLimits.PHOTOS_MIN, d1, d7, d30, d1, d7, d30, d7, d1, now, now, d7,
        ) { r ->
            AdminCounts(
                accounts = r.getInt("accounts"), profiles = r.getInt("profiles"), completeProfiles = r.getInt("complete"),
                signups24h = r.getInt("signups_1"), signups7d = r.getInt("signups_7"), signups30d = r.getInt("signups_30"),
                active24h = r.getInt("active_1"), active7d = r.getInt("active_7"), active30d = r.getInt("active_30"),
                photos = r.getInt("photos"), swipes = r.getInt("swipes"), likes = r.getInt("likes"),
                matches = r.getInt("matches"), matches7d = r.getInt("matches_7"),
                messages = r.getInt("messages"), messages24h = r.getInt("messages_1"),
                plansUpcoming = r.getInt("plans_upcoming"), plansPast = r.getInt("plans_past"), plansCancelled = r.getInt("plans_cancelled"),
                planJoins = r.getInt("plan_joins"), verifiedAttendances = r.getInt("attended"),
                blocks = r.getInt("blocks"), reports = r.getInt("reports"), reports7d = r.getInt("reports_7"),
                deletedAccountsKept = r.getInt("deleted_kept"),
                reportsOpen = r.getInt("reports_open"), suspended = r.getInt("suspended"), held = r.getInt("held"),
            )
        }!!
    }

    /**
     * The numbers LAUNCH.md decides on, for everywhere or one [city]. Two cities averaged
     * together can look fine while one of them is empty.
     */
    fun gates(city: String? = null): AdminGates = db.tx {
        if (city != null && Cities[city] == null) throw badRequest("No such city.")
        // Safe to write into the queries: it's one of our own ids.
        fun only(column: String) = if (city == null) "" else " AND $column = '$city'"
        val now = now()
        val month = now.minus(Duration.ofDays(30))
        fun share(part: Int, of: Int): Double? = if (of == 0) null else Math.round(part * 1000.0 / of) / 1000.0
        fun <T> row(sql: String, vararg args: Any?, map: (ResultSet) -> T): T = one(sql, *args, map = map)!!
        val active = row("SELECT count(*) FROM users u JOIN profiles p ON p.user_id = u.id WHERE u.last_active > ?${only("p.city")}", month) { it.getInt(1) }
        val attended = row("SELECT count(*) FROM plan_attendance a JOIN plans pl ON pl.id = a.plan_id WHERE pl.kind = 'PLAN' AND pl.starts_at > ?${only("pl.city")}", month) { it.getInt(1) }
        val (on, came) = row(
            """SELECT coalesce(sum((SELECT count(*) FROM plan_members m WHERE m.plan_id = pl.id)), 0) AS joined,
                      coalesce(sum((SELECT count(*) FROM plan_attendance a WHERE a.plan_id = pl.id)), 0) AS came
               FROM plans pl WHERE pl.kind = 'PLAN' AND pl.settled_at IS NOT NULL AND NOT pl.cancelled AND pl.starts_at > ?${only("pl.city")}
                 AND EXISTS (SELECT 1 FROM plan_attendance a WHERE a.plan_id = pl.id)""",
            month,
        ) { it.getInt("joined") to it.getInt("came") }
        val byHost = query("SELECT count(*) AS n FROM plans WHERE kind = 'PLAN' AND NOT cancelled AND starts_at > ? AND starts_at <= ?${only("city")} GROUP BY host_id ORDER BY 1 DESC", month, now) { it.getInt("n") }
        val (newOnes, women) = row(
            "SELECT count(*) AS n, count(*) FILTER (WHERE p.gender = 'WOMAN') AS w FROM users u JOIN profiles p ON p.user_id = u.id WHERE u.created_at > ?${only("p.city")}", month,
        ) { it.getInt("n") to it.getInt("w") }
        val (groups, hosted) = row(
            """SELECT count(*) AS n, count(*) FILTER (WHERE answered_at <= ready_at + interval '7 days') AS hosted
               FROM spark_groups WHERE ready_at > ? AND ready_at <= ?${only("city")}""",
            now.minus(Duration.ofDays(60)), now.minus(Duration.ofDays(7)),
        ) { it.getInt("n") to it.getInt("hosted") }
        val (joins, picks) = row("SELECT count(*) AS n, count(*) FILTER (WHERE m.picked) AS p FROM plan_members m JOIN plans pl ON pl.id = m.plan_id WHERE m.picked IS NOT NULL AND pl.starts_at > ?${only("pl.city")}", month) { it.getInt("n") to it.getInt("p") }
        val (decided, quick) = row(
            "SELECT count(*) AS n, count(*) FILTER (WHERE resolved_at <= created_at + interval '24 hours') AS q FROM reports WHERE resolved_at IS NOT NULL AND created_at > ?${if (city == null) "" else " AND EXISTS (SELECT 1 FROM profiles rp WHERE rp.user_id = reports.reported AND rp.city = '$city')"}", month,
        ) { it.getInt("n") to it.getInt("q") }
        val (chores, asked) = row(
            """SELECT count(*) AS n, count(*) FILTER (WHERE EXISTS (SELECT 1 FROM plan_requests r WHERE r.plan_id = pl.id)) AS a
               FROM plans pl WHERE pl.kind = 'CHORE' AND pl.starts_at > ? AND pl.starts_at <= ?${only("pl.city")}""", month, now,
        ) { it.getInt("n") to it.getInt("a") }
        val (told, met) = row(
            """SELECT count(*) AS n, count(*) FILTER (WHERE EXISTS (SELECT 1 FROM plan_attendance a WHERE a.plan_id = pl.id)) AS m
               FROM plans pl WHERE pl.kind = 'CHORE' AND NOT pl.cancelled AND pl.settled_at IS NOT NULL AND pl.starts_at > ?${only("pl.city")}
                 AND EXISTS (SELECT 1 FROM chore_after c WHERE c.plan_id = pl.id)""", month,
        ) { it.getInt("n") to it.getInt("m") }
        fun reportRate(kind: String): Double? {
            val met = row(
                "SELECT coalesce(sum(n), 0) FROM (SELECT count(*) AS n FROM plan_attendance a JOIN plans pl ON pl.id = a.plan_id WHERE pl.kind = ? AND pl.starts_at > ?${only("pl.city")} GROUP BY a.plan_id) x", kind, month,
            ) { it.getInt(1) }
            val reports = row(
                """SELECT count(*) FROM reports r WHERE r.created_at > ? AND EXISTS (
                     SELECT 1 FROM plan_members x JOIN plan_members y ON y.plan_id = x.plan_id JOIN plans pl ON pl.id = x.plan_id
                     WHERE x.user_id = r.reporter AND y.user_id = r.reported AND pl.kind = ?${only("pl.city")} AND pl.starts_at BETWEEN r.created_at - interval '7 days' AND r.created_at)""",
                month, kind,
            ) { it.getInt(1) }
            return if (met == 0) null else Math.round(reports * 1000.0 / met) / 10.0
        }
        AdminGates(
            chores = chores, choresAsked = share(asked, chores), choresTold = told, choresMet = share(met, told), choreReports = reportRate("CHORE"), planReports = reportRate("PLAN"),
            activePeople = active, attendedPerPerson = if (active == 0) null else Math.round(attended * 100.0 / active) / 100.0, showedUp = share(came, on),
            plansHeld = byHost.sum(), hosts = byHost.size, busiestHostShare = share(byHost.firstOrNull() ?: 0, byHost.sum()),
            womenOfNewProfiles = share(women, newOnes), sparkGroups = groups, sparksHosted = share(hosted, groups),
            joinsWithPicks = joins, joinedAPick = share(picks, joins), reportsDecided = decided, decidedInADay = share(quick, decided),
        )
    }

    /** Daily counts for the last [days] days, today included, in the app's time zone. */
    fun series(days: Int): AdminSeries = db.tx {
        val from = today().minusDays(days - 1L)
        val start = from.atStartOfDay(zone).toInstant()
        fun per(table: String): List<DayCount> {
            val got = query(
                "SELECT (created_at AT TIME ZONE ?)::date AS d, count(*) AS n FROM $table WHERE created_at >= ? GROUP BY 1",
                zone.id, start,
            ) { it.getObject("d", LocalDate::class.java) to it.getInt("n") }.toMap()
            return (0 until days).map { i -> from.plusDays(i.toLong()).let { d -> DayCount(d.toString(), got[d] ?: 0) } }
        }
        AdminSeries(days, per("users"), per("swipes"), per("matches"), per("messages"), per("plans"))
    }

    fun breakdowns(): AdminBreakdowns = db.tx {
        fun shares(sql: String, label: (String?) -> String) =
            query(sql) { it.getString(1) to it.getInt(2) }.map { (k, n) -> Share(label(k), n) }
        AdminBreakdowns(
            cities = shares("SELECT city, count(*) FROM profiles GROUP BY 1 ORDER BY 2 DESC, 1") { c -> c?.let { Cities[it]?.name ?: it } ?: "Not set" },
            waiting = shares("SELECT city, count(*) FROM waitlist WHERE told_at IS NULL GROUP BY 1 ORDER BY 2 DESC, 1") { c -> c?.let { Cities[it]?.name ?: it } ?: "?" },
            areas = shares("SELECT h, count(*) FROM profiles, unnest(haunts) AS h GROUP BY 1 ORDER BY 2 DESC, 1 LIMIT 20") { h -> Worlds.area(h)?.let { "${it.name}, ${Cities[it.city]?.name}" } ?: h ?: "?" },
            lookingFor = shares("SELECT looking_for, count(*) FROM profiles GROUP BY 1 ORDER BY 2 DESC, 1") { lf -> label(lf, LookingFor.entries.associate { it.name to it.label }) },
            genders = shares("SELECT gender, count(*) FROM profiles GROUP BY 1 ORDER BY 2 DESC, 1") { g -> label(g, Gender.entries.associate { it.name to it.label }) },
            hobbies = shares("SELECT h, count(*) FROM profiles, unnest(hobbies) AS h GROUP BY 1 ORDER BY 2 DESC, 1 LIMIT 15") { h -> h?.let { Hobbies[it]?.name ?: it } ?: "?" },
        )
    }

    fun users(search: String, offset: Int, limit: Int): AdminPage<AdminUser> = db.tx {
        val q = search.trim()
        val like = "%" + q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
        val where = "(? = '' OR u.email ILIKE ? OR p.name ILIKE ? OR u.id::text = ?)"
        val total = one("SELECT count(*) FROM users u LEFT JOIN profiles p ON p.user_id = u.id WHERE $where", q, like, like, q) { it.getInt(1) } ?: 0
        val rows = query("$USER_SELECT WHERE $where ORDER BY u.created_at DESC OFFSET ? LIMIT ?", q, like, like, q, offset, limit, map = ::userRow)
        AdminPage(total, offset, withCredit(rows))
    }

    fun user(id: UUID): AdminUserDetail = db.tx {
        val user = withCredit(query("$USER_SELECT WHERE u.id = ?", id, map = ::userRow)).firstOrNull() ?: throw notFound()
        val profile = one("SELECT hobbies, answers, religion FROM profiles WHERE user_id = ?", id) { r ->
            Triple(r.strings("hobbies"), json.decodeFromString(answersList, r.getString("answers")), r.getString("religion"))
        }
        val answers = profile?.second.orEmpty().map { a -> a.copy(prompt = Prompts[a.prompt]?.text ?: a.prompt) }
        AdminUserDetail(
            user = user,
            photos = ids(id),
            hobbies = profile?.first.orEmpty().map { Hobbies[it]?.name ?: it },
            answers = answers,
            religion = profile?.third?.let { r -> Religion.entries.firstOrNull { it.name == r }?.label ?: r },
            plans = plansWhere("pl.host_id = ? OR EXISTS (SELECT 1 FROM plan_members pm WHERE pm.plan_id = pl.id AND pm.user_id = ?)", listOf(id, id), "pl.starts_at DESC", 0, 50),
            reports = reportsWhere("r.reported = ?", listOf(id), 0, 50),
        )
    }

    fun plans(whenFilter: String, offset: Int, limit: Int): AdminPage<AdminPlan> = db.tx {
        val now = now()
        val (where, args, order) = when (whenFilter) {
            "upcoming" -> Triple("NOT pl.cancelled AND pl.starts_at > ?", listOf<Any>(now), "pl.starts_at ASC")
            "past" -> Triple("pl.starts_at <= ?", listOf<Any>(now), "pl.starts_at DESC")
            "cancelled" -> Triple("pl.cancelled", emptyList(), "pl.starts_at DESC")
            else -> Triple("true", emptyList(), "pl.starts_at DESC")
        }
        val total = one("SELECT count(*) FROM plans pl WHERE $where", *args.toTypedArray()) { it.getInt(1) } ?: 0
        AdminPage(total, offset, plansWhere(where, args, order, offset, limit))
    }

    /** [status] open (the most serious kinds first, then oldest), decided, or all (newest first). */
    fun reports(status: String, offset: Int, limit: Int): AdminPage<AdminReport> = db.tx {
        val where = when (status) {
            "open" -> "r.status = 'OPEN'"
            "decided" -> "r.status <> 'OPEN'"
            else -> "true"
        }
        val order = if (status == "open") "(CASE r.kind WHEN 'UNDERAGE' THEN 0 WHEN 'UNSAFE' THEN 1 WHEN 'HARASSMENT' THEN 1 WHEN 'SEXUAL' THEN 1 ELSE 2 END), r.id" else "r.id DESC"
        AdminPage(one("SELECT count(*) FROM reports r WHERE $where") { it.getInt(1) } ?: 0, offset, reportsWhere(where, emptyList(), offset, limit, order))
    }

    fun photo(id: UUID): ByteArray = db.tx { one("SELECT data FROM photos WHERE id = ?", id) { it.getBytes(1) } } ?: throw notFound()

    /** Removes one photo, whatever the count left; a profile under the minimum stops showing in Discover until it has enough again. */
    fun deletePhoto(id: UUID): UUID = db.tx {
        val owner = one("DELETE FROM photos WHERE id = ? RETURNING user_id", id) { it.uuid("user_id") } ?: throw notFound()
        ids(owner).forEachIndexed { i, p -> update("UPDATE photos SET position = ? WHERE id = ?", i, UUID.fromString(p)) }
        owner
    }

    // ---- helpers

    private class UserRow(
        val suspendedAt: Instant?, val suspendedFor: String?, val heldAt: Instant?,
        val id: UUID, val email: String?, val signedUp: Instant, val lastActive: Instant, val name: String?, val born: LocalDate?,
        val gender: String?, val city: String?, val lookingFor: String?, val photos: Int, val matches: Int, val plans: Int, val reported: Int,
    )

    private fun ResultSet.maybeInstant(col: String): Instant? = getObject(col, java.time.OffsetDateTime::class.java)?.toInstant()

    private fun userRow(r: ResultSet) = UserRow(
        suspendedAt = r.maybeInstant("suspended_at"), suspendedFor = r.getString("suspended_for"), heldAt = r.maybeInstant("held_at"),
        id = r.uuid("id"), email = r.getString("email"), signedUp = r.instant("created_at"), lastActive = r.instant("last_active"),
        name = r.getString("name"), born = r.getObject("birth_date", LocalDate::class.java), gender = r.getString("gender"),
        city = r.getString("city"), lookingFor = r.getString("looking_for"), photos = r.getInt("photo_count"),
        matches = r.getInt("match_count"), plans = r.getInt("plan_count"), reported = r.getInt("reported_count"),
    )

    /** Adds each person's hidden reliability score and turns stored ids into readable labels. */
    private fun Tx.withCredit(rows: List<UserRow>): List<AdminUser> {
        val credit = credits(rows.map { it.id }, now())
        val today = today()
        return rows.map { u ->
            AdminUser(
                id = u.id.toString(), email = u.email, name = u.name, age = u.born?.let { ageOn(it, today) },
                gender = u.gender?.let { g -> Gender.entries.firstOrNull { it.name == g }?.label ?: g },
                city = u.city?.let { Cities[it]?.name ?: it },
                lookingFor = u.lookingFor?.let { lf -> LookingFor.entries.firstOrNull { it.name == lf }?.label ?: lf },
                signedUpAt = u.signedUp.toString(), lastActiveAt = u.lastActive.toString(),
                photos = u.photos, matches = u.matches, plans = u.plans, reportsAgainst = u.reported,
                credit = Math.round((credit[u.id] ?: Credit.NEUTRAL) * 10) / 10.0,
                suspendedAt = u.suspendedAt?.toString(), suspendedFor = u.suspendedFor, heldAt = u.heldAt?.toString(),
            )
        }
    }

    private fun label(raw: String?, labels: Map<String, String>) = raw?.let { labels[it] ?: it } ?: "Not set"

    private fun Tx.plansWhere(where: String, args: List<Any>, order: String, offset: Int, limit: Int): List<AdminPlan> = query(
        """SELECT pl.*, hp.name AS host_name,
             (SELECT count(*) FROM plan_members pm WHERE pm.plan_id = pl.id) AS members,
             (SELECT count(*) FROM plan_attendance pa WHERE pa.plan_id = pl.id) AS attended
           FROM plans pl LEFT JOIN profiles hp ON hp.user_id = pl.host_id
           WHERE $where ORDER BY $order OFFSET ? LIMIT ?""",
        *(args + listOf(offset, limit)).toTypedArray(),
    ) { r ->
        AdminPlan(
            id = r.uuid("id").toString(), title = r.getString("title"), hobby = if (r.getString("kind") == "CHORE") "Chore" else r.getString("hobby").let { Hobbies[it]?.name ?: it },
            city = r.getString("city").let { Cities[it]?.name ?: it }, area = r.getString("area"), venue = r.getString("venue"),
            startsAt = r.instant("starts_at").toString(), hostId = r.uuid("host_id").toString(), hostName = r.getString("host_name"),
            capacity = r.getInt("capacity"), members = r.getInt("members"), attended = r.getInt("attended"),
            audience = r.getString("audience"), cancelled = r.getBoolean("cancelled"), settled = r.getObject("settled_at") != null,
        )
    }

    private fun Tx.reportsWhere(where: String, args: List<Any>, offset: Int, limit: Int, order: String = "r.id DESC"): List<AdminReport> = query(
        """SELECT r.id, r.kind, r.met, r.status, r.resolved_at, r.note, r.chat IS NOT NULL AS has_chat, r.created_at, r.reason, r.reporter, rp.name AS reporter_name, r.reported, dp.name AS reported_name, du.email AS reported_email
           FROM reports r
           LEFT JOIN profiles rp ON rp.user_id = r.reporter
           LEFT JOIN profiles dp ON dp.user_id = r.reported
           LEFT JOIN users du ON du.id = r.reported
           WHERE $where ORDER BY $order OFFSET ? LIMIT ?""",
        *(args + listOf(offset, limit)).toTypedArray(),
    ) { r ->
        AdminReport(
            id = r.getLong("id"), at = r.instant("created_at").toString(), reason = r.getString("reason"),
            reporterId = r.getObject("reporter", UUID::class.java)?.toString(), reporterName = r.getString("reporter_name"),
            reportedId = r.getObject("reported", UUID::class.java)?.toString(), reportedName = r.getString("reported_name"),
            reportedEmail = r.getString("reported_email"),
            kind = r.getString("kind").let { k -> ReportKind.entries.firstOrNull { it.name == k }?.label ?: k },
            met = r.getBoolean("met"), status = r.getString("status"), resolvedAt = r.maybeInstant("resolved_at")?.toString(),
            note = r.getString("note"), hasChat = r.getBoolean("has_chat"),
        )
    }

    companion object {
        private const val USER_SELECT = """SELECT u.id, u.email, u.created_at, u.last_active, u.suspended_at, u.suspended_for, u.held_at, p.name, p.birth_date, p.gender, p.city, p.looking_for,
              (SELECT count(*) FROM photos ph WHERE ph.user_id = u.id) AS photo_count,
              (SELECT count(*) FROM matches m WHERE m.a = u.id OR m.b = u.id) AS match_count,
              (SELECT count(*) FROM plan_members pm WHERE pm.user_id = u.id) AS plan_count,
              (SELECT count(*) FROM reports r WHERE r.reported = u.id) AS reported_count
            FROM users u LEFT JOIN profiles p ON p.user_id = u.id"""
    }
}

// ------------------------------------------------------------------ routes

private val adminLog = LoggerFactory.getLogger("admin")

/** The ADMIN_TOKEN from the environment. Candidates are compared by hash, in constant time. */
class AdminKey(token: String) {
    private val digest = sha256(token)

    fun matches(candidate: String?): Boolean = candidate != null && MessageDigest.isEqual(digest, sha256(candidate))

    companion object {
        const val MIN_LENGTH = 24
        private fun sha256(s: String): ByteArray = MessageDigest.getInstance("SHA-256").digest(s.toByteArray())
    }
}

private fun ApplicationCall.requireAdmin(s: Services) {
    val key = s.adminKey ?: throw ApiException(404, "admin_off", "The admin console is off. Set ADMIN_TOKEN (at least ${AdminKey.MIN_LENGTH} characters) on the server.")
    val token = request.headers[HttpHeaders.Authorization]?.takeIf { it.startsWith("Bearer ", ignoreCase = true) }?.substring(7)?.trim()
    if (!key.matches(token)) throw ApiException(401, "admin_unauthorized", "That admin key isn't right.")
    // Personal data: never kept in a browser or proxy cache.
    response.header(HttpHeaders.CacheControl, "no-store")
}

private fun ApplicationCall.int(name: String, default: Int, range: IntRange): Int =
    (request.queryParameters[name]?.toIntOrNull() ?: default).coerceIn(range)

internal fun Route.adminRoutes(s: Services) {
    get("/vitals") {
        call.requireAdmin(s)
        val store = s.admin
        val database = store?.let { runCatching { io { it.database() } }.getOrNull() }
        val counts = if (database != null) io { store.counts() } else null
        val rt = Runtime.getRuntime()
        val started = Instant.ofEpochMilli(ManagementFactory.getRuntimeMXBean().startTime)
        call.respond(
            AdminVitals(
                server = ServerVitals(
                    status = when {
                        store == null -> "no_database"
                        database == null -> "database_unreachable"
                        else -> "ok"
                    },
                    now = Instant.now(s.clock).toString(),
                    startedAt = started.toString(),
                    uptimeSeconds = Duration.between(started, Instant.now()).seconds,
                    commit = s.commit,
                    region = s.region,
                    memoryUsedMb = ((rt.totalMemory() - rt.freeMemory()) / 1048576).toInt(),
                    memoryMaxMb = (rt.maxMemory() / 1048576).toInt(),
                    timezone = s.zone.id,
                ),
                database = database,
                counts = counts,
            ),
        )
    }
    get("/series") {
        call.requireAdmin(s)
        val days = call.int("days", 30, 7..365)
        call.respond(io { s.need(s.admin).series(days) })
    }
    get("/gates") {
        call.requireAdmin(s)
        call.respond(io { s.need(s.admin).gates(call.request.queryParameters["city"]?.ifEmpty { null }) })
    }
    get("/breakdowns") {
        call.requireAdmin(s)
        call.respond(io { s.need(s.admin).breakdowns() })
    }
    get("/users") {
        call.requireAdmin(s)
        val q = call.request.queryParameters["q"].orEmpty().take(200)
        call.respond(io { s.need(s.admin).users(q, call.int("offset", 0, 0..Int.MAX_VALUE), call.int("limit", 50, 1..200)) })
    }
    get("/users/{id}") {
        call.requireAdmin(s)
        call.respond(io { s.need(s.admin).user(call.parameters["id"]!!.toUuid()) })
    }
    delete("/users/{id}") {
        call.requireAdmin(s)
        val id = call.parameters["id"]!!.toUuid()
        io { s.need(s.social).deleteAccount(id) }
        adminLog.info("admin deleted account {}", id)
        call.respond(HttpStatusCode.NoContent)
    }
    get("/photos/{id}") {
        call.requireAdmin(s)
        val bytes = io { s.need(s.admin).photo(call.parameters["id"]!!.toUuid()) }
        call.respondBytes(bytes, ContentType.Image.JPEG)
    }
    delete("/photos/{id}") {
        call.requireAdmin(s)
        val id = call.parameters["id"]!!.toUuid()
        val owner = io { s.need(s.admin).deletePhoto(id) }
        adminLog.info("admin removed photo {} of {}", id, owner)
        call.respond(HttpStatusCode.NoContent)
    }
    get("/plans") {
        call.requireAdmin(s)
        val whenFilter = call.request.queryParameters["when"] ?: "all"
        call.respond(io { s.need(s.admin).plans(whenFilter, call.int("offset", 0, 0..Int.MAX_VALUE), call.int("limit", 50, 1..200)) })
    }
    get("/reports") {
        call.requireAdmin(s)
        val status = call.request.queryParameters["status"] ?: "all"
        call.respond(io { s.need(s.admin).reports(status, call.int("offset", 0, 0..Int.MAX_VALUE), call.int("limit", 50, 1..200)) })
    }
    get("/reports/{id}/chat") {
        call.requireAdmin(s)
        val id = call.parameters["id"]?.toLongOrNull() ?: throw notFound()
        val lines = io { s.need(s.moderation).chat(id) }
        adminLog.info("admin read the conversation sent with report {}", id)
        call.respond(lines)
    }
    post("/reports/{id}") {
        call.requireAdmin(s)
        val id = call.parameters["id"]?.toLongOrNull() ?: throw notFound()
        val body = call.receive<DecisionInput>()
        val verdict = Verdict.entries.firstOrNull { it.name == body.verdict.uppercase() } ?: throw badRequest("Decide dismiss, uphold or suspend.")
        io { s.need(s.moderation).decide(id, verdict, body.note) }
        adminLog.info("admin decided report {}: {}", id, verdict)
        call.respond(HttpStatusCode.NoContent)
    }
    post("/users/{id}/suspend") {
        call.requireAdmin(s)
        val id = call.parameters["id"]!!.toUuid()
        val body = call.receive<SuspendInput>()
        io { s.need(s.moderation).suspend(id, body.reason) }
        adminLog.info("admin suspended account {}", id)
        call.respond(HttpStatusCode.NoContent)
    }
    post("/users/{id}/reinstate") {
        call.requireAdmin(s)
        val id = call.parameters["id"]!!.toUuid()
        io { s.need(s.moderation).reinstate(id) }
        adminLog.info("admin reinstated account {}", id)
        call.respond(HttpStatusCode.NoContent)
    }
    get("/export/{dataset}") {
        call.requireAdmin(s)
        val store = s.need(s.admin)
        val all = 0 until 100_000
        val (name, body) = when (call.parameters["dataset"]) {
            "users.csv" -> "users" to io {
                csv(
                    listOf("id", "email", "name", "age", "gender", "city", "looking_for", "signed_up", "last_active", "photos", "matches", "plans", "reports_against", "credit"),
                    store.users("", 0, all.last).rows.map { listOf(it.id, it.email, it.name, it.age, it.gender, it.city, it.lookingFor, it.signedUpAt, it.lastActiveAt, it.photos, it.matches, it.plans, it.reportsAgainst, it.credit) },
                )
            }
            "plans.csv" -> "plans" to io {
                csv(
                    listOf("id", "title", "hobby", "city", "area", "venue", "starts_at", "host_id", "host_name", "capacity", "members", "attended", "audience", "cancelled", "settled"),
                    store.plans("all", 0, all.last).rows.map { listOf(it.id, it.title, it.hobby, it.city, it.area, it.venue, it.startsAt, it.hostId, it.hostName, it.capacity, it.members, it.attended, it.audience, it.cancelled, it.settled) },
                )
            }
            "reports.csv" -> "reports" to io {
                csv(
                    listOf("id", "at", "kind", "reason", "met", "status", "resolved_at", "note", "reporter_id", "reporter_name", "reported_id", "reported_name", "reported_email"),
                    store.reports("all", 0, all.last).rows.map { listOf(it.id, it.at, it.kind, it.reason, it.met, it.status, it.resolvedAt, it.note, it.reporterId, it.reporterName, it.reportedId, it.reportedName, it.reportedEmail) },
                )
            }
            else -> throw notFound()
        }
        adminLog.info("admin exported {}", name)
        call.response.header(
            HttpHeaders.ContentDisposition,
            ContentDisposition.Attachment.withParameter(ContentDisposition.Parameters.FileName, "choicky-$name-${LocalDate.now(s.clock.withZone(s.zone))}.csv").toString(),
        )
        call.respondText(body, ContentType.Text.CSV.withParameter("charset", "utf-8"))
    }
}

/**
 * RFC 4180 CSV. Members write the names, plans and report reasons, so a cell that a
 * spreadsheet would run as a formula (=, +, -, @) is prefixed with ' to keep it text.
 */
internal fun csv(header: List<String>, rows: List<List<Any?>>): String = buildString {
    fun cell(v: Any?): String {
        var t = v?.toString() ?: ""
        if (v is String && t.isNotEmpty() && t[0] in "=+-@\t\r") t = "'$t"
        return if (t.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + t.replace("\"", "\"\"") + "\"" else t
    }
    append(header.joinToString(",") { cell(it) }).append("\r\n")
    rows.forEach { append(it.joinToString(",") { c -> cell(c) }).append("\r\n") }
}
