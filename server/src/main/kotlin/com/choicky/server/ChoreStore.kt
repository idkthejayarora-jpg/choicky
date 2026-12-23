package com.choicky.server

import com.choicky.core.social.Audience
import com.choicky.core.social.Chore
import com.choicky.core.social.ChoreAfter
import com.choicky.core.social.ChoreAfterReply
import com.choicky.core.social.ChoreBoard
import com.choicky.core.social.ChoreCandidate
import com.choicky.core.social.ChoreDetail
import com.choicky.core.social.ChoreInput
import com.choicky.core.social.ChoreKind
import com.choicky.core.social.ChoreNews
import com.choicky.core.social.ChoreNewsKind
import com.choicky.core.social.ChoreRequest
import com.choicky.core.social.ChoreStatus
import com.choicky.core.social.Chores
import com.choicky.core.social.Credit
import com.choicky.core.social.Discovery
import com.choicky.core.social.Geo
import com.choicky.core.social.PersonRef
import com.choicky.core.social.Tie
import com.choicky.core.social.Worlds
import com.choicky.core.social.problems
import java.sql.ResultSet
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Chores: rows in the plans table with kind CHORE, so chat, blocking, suspension and check-in
 * treat them like any plan. Nobody joins one: they ask, whoever posted it looks at who they are,
 * and only a yes makes them a member and shows them the place.
 */
class ChoreStore(
    private val db: Db,
    private val clock: Clock,
    private val zone: ZoneId,
    private val people: SocialStore,
    /** Whether the server can send email; then posting and asking take a confirmed address. */
    private val needEmail: Boolean = false,
) {
    private fun now(): Instant = Instant.now(clock)
    private val after: Duration = Duration.ofHours(Chores.AFTER_HOURS)

    /** What deciding who sees a chore, and ordering them, needs to know about whoever is looking. */
    private class Viewer(val id: UUID, val city: String, val hobbies: List<String>, /** Where they're usually around. */ val near: List<Pair<Double, Double>>, val woman: Boolean, val ties: Map<UUID, PlanTie>, val matched: Set<UUID>) {
        /** People [Audience.KNOWN] means: matched, or met. The same from either side. */
        fun knows(other: UUID) = other in matched || ties[other]?.tie?.let { it >= Tie.JOINED } == true
    }

    private fun Tx.viewer(user: UUID): Viewer = one("SELECT city, hobbies FROM profiles WHERE user_id = ?", user) { r ->
        Viewer(
            user, r.getString("city"), r.strings("hobbies"),
            whereabouts(user),
            womenOnly(user, now()) == WomenOnly.YES, planTies(user, now()),
            query("SELECT CASE WHEN a = ? THEN b ELSE a END AS other FROM matches WHERE a = ? OR b = ?", user, user, user) { it.uuid("other") }.toSet(),
        )
    } ?: throw conflict("Finish your profile first.", "profile_required")

    private class Row(
        val id: UUID, val host: UUID, val hostName: String, val hostPhoto: String?, val hostHobbies: List<String>, val hostJoined: Instant, val hostClear: Boolean,
        val kind: ChoreKind, val startsAt: Instant, val minutes: Int, val city: String, val area: String, val venue: String, val note: String,
        val capacity: Int, val going: Int, val audience: Audience, val lat: Double?, val lng: Double?, val place: String?, val cancelled: Boolean, val settled: Boolean,
        val member: Boolean, val asked: String?, val asking: Int, val answered: Boolean, val blocked: Boolean, val removed: Boolean,
    )

    private val select = """
        SELECT pl.*, p.name AS host_name, p.hobbies AS host_hobbies, u.created_at AS host_joined, $MAIN_PHOTO AS host_photo,
               (u.held_at IS NULL AND u.suspended_at IS NULL) AS host_clear,
               (SELECT count(*) FROM plan_members m WHERE m.plan_id = pl.id) AS going,
               EXISTS (SELECT 1 FROM plan_members m WHERE m.plan_id = pl.id AND m.user_id = ?) AS member,
               (SELECT r.status FROM plan_requests r WHERE r.plan_id = pl.id AND r.user_id = ?) AS asked,
               (SELECT count(*) FROM plan_requests r JOIN users ru ON ru.id = r.user_id AND ru.suspended_at IS NULL AND ru.held_at IS NULL WHERE r.plan_id = pl.id AND r.status = 'ASKED') AS asking,
               EXISTS (SELECT 1 FROM chore_after a WHERE a.plan_id = pl.id AND a.user_id = ?) AS answered,
               EXISTS (SELECT 1 FROM plan_removals x WHERE x.plan_id = pl.id AND x.user_id = ?) AS removed,
               EXISTS (SELECT 1 FROM blocks b WHERE (b.blocker = ? AND b.blocked = pl.host_id) OR (b.blocker = pl.host_id AND b.blocked = ?)) AS blocked
        FROM plans pl JOIN profiles p ON p.user_id = pl.host_id JOIN users u ON u.id = pl.host_id
        WHERE pl.kind = 'CHORE'
    """.trimIndent()

    private fun Tx.rows(viewer: UUID, where: String, vararg args: Any?): List<Row> =
        query("$select AND $where", viewer, viewer, viewer, viewer, viewer, viewer, *args) { r ->
            Row(
                id = r.uuid("id"), host = r.uuid("host_id"), hostName = r.getString("host_name"), hostPhoto = r.getString("host_photo"),
                hostHobbies = r.strings("host_hobbies"), hostJoined = r.instant("host_joined"), hostClear = r.getBoolean("host_clear"),
                kind = ChoreKind.entries.firstOrNull { it.name == r.getString("chore") } ?: ChoreKind.OTHER,
                startsAt = r.instant("starts_at"), minutes = r.getInt("minutes"), city = r.getString("city"), area = r.getString("area"),
                venue = r.getString("venue"), note = r.getString("note"), capacity = r.getInt("capacity"), going = r.getInt("going"),
                audience = Audience.valueOf(r.getString("audience")), lat = r.getDouble("lat").takeUnless { r.wasNull() }, lng = r.getDouble("lng").takeUnless { r.wasNull() }, place = r.getString("place"),
                cancelled = r.getBoolean("cancelled"), settled = r.getObject("settled_at") != null,
                member = r.getBoolean("member"), asked = r.getString("asked"), asking = r.getInt("asking"), answered = r.getBoolean("answered"),
                blocked = r.getBoolean("blocked"), removed = r.getBoolean("removed"),
            )
        }

    /** Whether [v] may know this chore exists. The ones they can't look like they were never posted. */
    private fun visible(r: Row, v: Viewer): Boolean = r.city == v.city && !r.blocked && !r.removed && r.hostClear && when (r.audience) {
        Audience.EVERYONE -> true
        Audience.WOMEN -> v.woman
        Audience.KNOWN -> v.knows(r.host)
    }

    private fun status(r: Row, v: UUID): ChoreStatus = when {
        r.host == v -> ChoreStatus.HOSTING
        r.member -> ChoreStatus.IN
        r.asked == "DECLINED" || r.going >= r.capacity -> ChoreStatus.SORTED
        r.asked == "ASKED" -> ChoreStatus.ASKED
        else -> ChoreStatus.OPEN
    }

    private fun km(r: Row, v: Viewer): Double? = v.near.nearest(r.lat, r.lng)

    private fun chore(r: Row, v: Viewer): Chore {
        val insider = r.member || r.host == v.id
        val now = now()
        return Chore(
            id = r.id.toString(), kind = r.kind, startsAt = r.startsAt.toString(), minutes = r.minutes, area = r.area, note = r.note,
            capacity = r.capacity, going = r.going, audience = r.audience, host = PersonRef(r.host.toString(), r.hostName, r.hostPhoto),
            status = status(r, v.id), venue = if (insider) r.venue else null, km = km(r, v)?.roundToInt(),
            asking = if (r.host == v.id) r.asking else 0, cancelled = r.cancelled,
            afterOpen = insider && !r.cancelled && !r.settled && r.going > 1 && !now.isBefore(r.startsAt) && now.isBefore(r.startsAt.plus(after)),
            answered = r.answered, place = r.place,
        )
    }

    fun board(viewer: UUID): ChoreBoard = db.tx {
        val v = viewer(viewer)
        val now = now()
        val mine = rows(
            viewer,
            """pl.starts_at > ? AND (pl.host_id = ? OR EXISTS (SELECT 1 FROM plan_members m WHERE m.plan_id = pl.id AND m.user_id = ?)
                 OR (pl.starts_at > ? AND EXISTS (SELECT 1 FROM plan_requests r WHERE r.plan_id = pl.id AND r.user_id = ? AND r.status IN ('ASKED', 'DECLINED'))))
               ORDER BY pl.starts_at LIMIT 50""",
            now.minus(after), viewer, viewer, now, viewer,
        ).filter { r ->
            val insider = r.member || r.host == viewer
            when {
                r.blocked || r.removed || (!insider && !r.hostClear) -> false
                r.startsAt.plus(Duration.ofMinutes(r.minutes.toLong())).isAfter(now) -> true
                // Over: kept only while there's something to say about it.
                else -> !r.cancelled && !r.settled && r.going > 1 && !r.answered
            }
        }.map { chore(it, v) }

        val open = rows(viewer, "pl.city = ? AND NOT pl.cancelled AND pl.starts_at > ? AND pl.host_id <> ? ORDER BY pl.starts_at LIMIT 200", v.city, now, viewer)
            .filter { visible(it, v) && status(it, viewer) == ChoreStatus.OPEN }
        ChoreBoard(ordered(open, v), mine)
    }

    private fun Tx.ordered(open: List<Row>, v: Viewer): List<Chore> {
        if (open.isEmpty()) return emptyList()
        val now = now()
        val counts = query("SELECT h, count(*) AS n FROM (SELECT unnest(hobbies) AS h FROM profiles WHERE city = ?) x GROUP BY h", v.city) { it.getString("h") to it.getInt("n") }.toMap()
        val pool = one("SELECT count(*) FROM profiles WHERE city = ?", v.city) { it.getInt(1) } ?: 0
        val credit = credits(open.map { it.host }.distinct(), now)
        val shared = open.associate { r -> r.id to r.hostHobbies.filter { it in v.hobbies }.sortedByDescending { Discovery.rarity(counts[it] ?: 0, pool) } }
        val byId = open.associateBy { it.id.toString() }
        return Chores.order(
            open.map { r ->
                val tie = v.ties[r.host]
                ChoreCandidate(
                    r.id.toString(), r.startsAt.toEpochMilli(), km(r, v), r.minutes, shared.getValue(r.id), shared.getValue(r.id).sumOf { Discovery.rarity(counts[it] ?: 0, pool) },
                    tie?.tie ?: Tie.NONE, r.host in v.matched, tie?.title, credit[r.host] ?: Credit.NEUTRAL,
                    Duration.between(r.hostJoined, now).toDays() < Discovery.NEW_DAYS,
                )
            },
            now.toEpochMilli(),
        ).map { f -> byId.getValue(f.id).let { r -> chore(r, v).copy(shared = shared.getValue(r.id), why = f.why, pick = f.pick) } }
    }

    fun detail(viewer: UUID, id: UUID): ChoreDetail {
        val (chore, going, asking, blocked) = db.tx {
            val v = viewer(viewer)
            val r = rows(viewer, "pl.id = ?", id).firstOrNull() ?: throw gone()
            val insider = r.member || r.host == viewer
            if (!insider && !visible(r, v)) throw gone()
            val shown = if (insider) chore(r, v) else ordered(listOf(r), v).single()
            val people = if (!insider) emptyList() else query(
                """SELECT p.user_id, p.name, $MAIN_PHOTO AS photo FROM plan_members m JOIN profiles p ON p.user_id = m.user_id
                   WHERE m.plan_id = ? AND NOT EXISTS (SELECT 1 FROM blocks b WHERE (b.blocker = ? AND b.blocked = m.user_id) OR (b.blocker = m.user_id AND b.blocked = ?))
                   ORDER BY m.joined_at""",
                id, viewer, viewer,
            ) { PersonRef(it.uuid("user_id").toString(), it.getString("name"), it.getString("photo")) }
            val requests = if (r.host != viewer) emptyList() else query(
                "SELECT r.user_id, r.note, r.created_at FROM plan_requests r JOIN users u ON u.id = r.user_id WHERE r.plan_id = ? AND r.status = 'ASKED' AND u.suspended_at IS NULL AND u.held_at IS NULL ORDER BY r.created_at", id,
            ) { Triple(it.uuid("user_id"), it.getString("note"), it.instant("created_at")) }
            Four(shown, people, requests, insider && exists("SELECT 1 FROM plan_members m JOIN blocks b ON b.blocker = ? AND b.blocked = m.user_id WHERE m.plan_id = ?", viewer, id))
        }
        // Who's asking, as the host would see them anywhere else: photos, hobbies, answers.
        return ChoreDetail(chore, going, asking.mapNotNull { (u, note, at) -> runCatching { ChoreRequest(people.profile(viewer, u), note, at.toString()) }.getOrNull() }, blocked)
    }

    private data class Four<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    fun post(viewer: UUID, raw: ChoreInput): ChoreDetail {
        val input = raw.copy(area = raw.area.trim(), venue = raw.venue.trim(), note = raw.note.trim())
        input.problems(now(), zone).firstOrNull()?.let { throw badRequest(it, "invalid_chore") }
        val id = db.tx {
            val v = viewer(viewer)
            canMeet(viewer, "post")
            when (if (input.audience == Audience.WOMEN) womenOnly(viewer, now()) else WomenOnly.YES) {
                WomenOnly.YES -> Unit
                WomenOnly.WAIT -> throw waitForWomenOnly()
                WomenOnly.NO -> throw forbidden("Only women can post for women only.", "women_only")
            }
            // Locked, so two taps at once can't both be the last one allowed.
            one("SELECT 1 FROM users WHERE id = ? FOR UPDATE", viewer) { 1 }
            val open = one("SELECT count(*) FROM plans WHERE host_id = ? AND kind = 'CHORE' AND NOT cancelled AND starts_at > ?", viewer, now()) { it.getInt(1) } ?: 0
            if (open >= Chores.OPEN_CHORES) throw conflict("You have ${Chores.OPEN_CHORES} chores up already. Do one, or take it down.", "too_many_chores")
            // A train isn't in one place, so it has no distance: what it's called is the line and the way it's going.
            val ride = if (input.kind == ChoreKind.RIDE) Worlds[v.city]?.line(input.line.orEmpty())?.let { l -> l.towards.getOrNull(input.towards)?.let { "${l.name}, towards $it" } } ?: throw badRequest("Pick a train in your city.", "invalid_chore") else null
            val place = if (ride == null) placeOf(v.city, input.place, input.area) else null
            val id = one(
                """INSERT INTO plans (host_id, hobby, title, starts_at, city, area, venue, capacity, note, audience, kind, minutes, chore, lat, lng, place)
                   VALUES (?, '', ?, ?, ?, ?, ?, ?, ?, ?, 'CHORE', ?, ?, ?, ?, ?) RETURNING id""",
                viewer, input.kind.a, Instant.parse(input.startsAt), v.city, ride ?: place?.name ?: input.area, input.venue, input.capacity, input.note, input.audience,
                input.minutes, input.kind, place?.lat ?: input.location?.lat?.takeIf { ride == null }?.let(Geo::coarse), place?.lng ?: input.location?.lng?.takeIf { ride == null }?.let(Geo::coarse), place?.id,
            ) { it.uuid("id") }!!
            update("INSERT INTO plan_members (plan_id, user_id) VALUES (?, ?)", id, viewer)
            id
        }
        return detail(viewer, id)
    }

    /** Meeting one person takes being someone they can look at first: a photo, and an email that's real. */
    private fun Tx.canMeet(user: UUID, what: String) {
        if (needEmail && !exists("SELECT 1 FROM users WHERE id = ? AND email_verified_at IS NOT NULL", user)) throw conflict("Confirm your email before you $what.", "verify_email")
        if (!exists("SELECT 1 FROM photos WHERE user_id = ?", user)) throw conflict("Add a photo of yourself first, so they know who's coming.", "needs_photo")
    }

    fun ask(viewer: UUID, id: UUID, rawNote: String): ChoreDetail {
        val note = rawNote.trim()
        if (note.length > Chores.NOTE_MAX) throw badRequest("Keep it under ${Chores.NOTE_MAX} characters.")
        db.tx {
            val v = viewer(viewer)
            lock(id)
            val r = rows(viewer, "pl.id = ?", id).firstOrNull()?.takeIf { visible(it, v) } ?: throw gone()
            if (r.host == viewer) throw badRequest("It's yours.")
            if (r.member || r.asked == "ASKED") return@tx
            upcoming(r)
            if (r.asked == "DECLINED" || r.going >= r.capacity) throw sorted()
            canMeet(viewer, "ask")
            one("SELECT 1 FROM users WHERE id = ? FOR UPDATE", viewer) { 1 }
            val waiting = one(
                "SELECT count(*) FROM plan_requests r JOIN plans pl ON pl.id = r.plan_id WHERE r.user_id = ? AND r.status = 'ASKED' AND NOT pl.cancelled AND pl.starts_at > ?", viewer, now(),
            ) { it.getInt(1) } ?: 0
            if (waiting >= Chores.OPEN_REQUESTS) throw conflict("You've asked about ${Chores.OPEN_REQUESTS} already. Wait for an answer, or take one back.", "too_many_requests")
            update(
                """INSERT INTO plan_requests (plan_id, user_id, note, status, created_at) VALUES (?, ?, ?, 'ASKED', ?)
                   ON CONFLICT (plan_id, user_id) DO UPDATE SET note = excluded.note, status = 'ASKED', created_at = excluded.created_at, answered_at = NULL""",
                id, viewer, note, now(),
            )
            tell(r.host)
        }
        return detail(viewer, id)
    }

    fun withdraw(viewer: UUID, id: UUID): ChoreDetail {
        db.tx { update("UPDATE plan_requests SET status = 'WITHDRAWN', answered_at = ? WHERE plan_id = ? AND user_id = ? AND status = 'ASKED'", now(), id, viewer) }
        return detail(viewer, id)
    }

    /** Whoever posted it says yes, which shows the place and opens the chat, or no, which nobody is told. */
    fun answer(viewer: UUID, id: UUID, user: UUID, yes: Boolean): ChoreDetail {
        db.tx {
            lock(id)
            val r = mine(viewer, id)
            upcoming(r)
            if (!exists("SELECT 1 FROM plan_requests WHERE plan_id = ? AND user_id = ? AND status = 'ASKED'", id, user)) throw conflict("They've changed their mind.", "request_gone")
            if (yes) {
                if (r.going >= r.capacity) throw conflict("It's full.", "chore_full")
                // Suspended or held since asking, or blocked by or blocking someone already in: nobody is put in a room with that.
                val clash = exists("SELECT 1 FROM users WHERE id = ? AND (suspended_at IS NOT NULL OR held_at IS NOT NULL)", user) || exists(
                    "SELECT 1 FROM plan_members m JOIN blocks b ON (b.blocker = ? AND b.blocked = m.user_id) OR (b.blocker = m.user_id AND b.blocked = ?) WHERE m.plan_id = ?", user, user, id,
                )
                if (clash) throw conflict("They can't make it any more.", "request_gone")
                update("INSERT INTO plan_members (plan_id, user_id) VALUES (?, ?) ON CONFLICT DO NOTHING", id, user)
                tell(user)
            }
            update("UPDATE plan_requests SET status = ?, answered_at = ? WHERE plan_id = ? AND user_id = ?", if (yes) "ACCEPTED" else "DECLINED", now(), id, user)
        }
        return detail(viewer, id)
    }

    /** Can't make it after all. Always free, however late: saying so is what we want people to do. */
    fun leave(viewer: UUID, id: UUID): ChoreBoard {
        db.tx {
            lock(id)
            val r = rows(viewer, "pl.id = ?", id).firstOrNull() ?: throw gone()
            if (r.host == viewer) throw badRequest("It's yours: take it down instead.")
            if (!r.member) return@tx
            upcoming(r)
            update("DELETE FROM plan_members WHERE plan_id = ? AND user_id = ?", id, viewer)
            update("UPDATE plan_requests SET status = 'LEFT', answered_at = ? WHERE plan_id = ? AND user_id = ?", now(), id, viewer)
            tell(r.host)
        }
        return board(viewer)
    }

    fun cancel(viewer: UUID, id: UUID): ChoreBoard {
        db.tx {
            lock(id)
            val r = mine(viewer, id)
            if (r.cancelled) return@tx
            upcoming(r)
            update("UPDATE plans SET cancelled = true, cancelled_at = ? WHERE id = ?", now(), id)
            // People waiting for an answer kept the time free too.
            query("SELECT user_id FROM plan_members WHERE plan_id = ? UNION SELECT user_id FROM plan_requests WHERE plan_id = ? AND status = 'ASKED'", id, id) { it.uuid("user_id") }
                .filter { it != viewer }.forEach { tell(it) }
        }
        return board(viewer)
    }

    /** Takes back a yes. For good, as on a plan. */
    fun remove(viewer: UUID, id: UUID, user: UUID): ChoreDetail {
        db.tx {
            lock(id)
            val r = mine(viewer, id)
            if (user == viewer) throw badRequest("Take it down instead.")
            upcoming(r)
            if (update("DELETE FROM plan_members WHERE plan_id = ? AND user_id = ?", id, user) > 0) {
                update("INSERT INTO plan_removals (plan_id, user_id, removed_at) VALUES (?, ?, ?) ON CONFLICT DO NOTHING", id, user, now())
                update("UPDATE plan_requests SET status = 'DECLINED', answered_at = ? WHERE plan_id = ? AND user_id = ?", now(), id, user)
                tell(user)
            }
        }
        return detail(viewer, id)
    }

    /**
     * How it went, from someone who was on it. Two people who'd both do it again match, there
     * and then: it's how a coffee becomes someone to make plans with, without a swipe.
     */
    fun after(viewer: UUID, id: UUID, input: ChoreAfter): ChoreAfterReply {
        val matched = db.tx {
            lock(id)
            val r = rows(viewer, "pl.id = ?", id).firstOrNull()?.takeIf { it.member } ?: throw gone()
            if (r.cancelled || now().isBefore(r.startsAt)) throw conflict("You can say how it went once it starts.", "not_yet")
            if (r.settled || !now().isBefore(r.startsAt.plus(after))) throw conflict("It's too late to say how this one went.", "too_late")
            val others = query("SELECT user_id FROM plan_members WHERE plan_id = ? AND user_id <> ?", id, viewer) { it.uuid("user_id") }
            val came = input.came.map { it.toUuid() }.toSet()
            val again = input.again.map { it.toUuid() }.toSet() intersect came
            if (!others.containsAll(came)) throw badRequest("Only people on it can be ticked.")
            update("DELETE FROM chore_after WHERE plan_id = ? AND user_id = ?", id, viewer)
            update("DELETE FROM plan_vouches WHERE plan_id = ? AND voter = ?", id, viewer)
            others.forEach { o ->
                update("INSERT INTO chore_after (plan_id, user_id, other_id, came, again, at) VALUES (?, ?, ?, ?, ?, ?)", id, viewer, o, o in came, o in again, now())
                if (o in came) update("INSERT INTO plan_vouches (plan_id, voter, subject, created_at) VALUES (?, ?, ?, ?)", id, viewer, o, now())
            }
            again.filter { o ->
                exists("SELECT 1 FROM chore_after WHERE plan_id = ? AND user_id = ? AND other_id = ? AND again", id, o, viewer) &&
                    !exists("SELECT 1 FROM blocks WHERE (blocker = ? AND blocked = ?) OR (blocker = ? AND blocked = ?)", viewer, o, o, viewer) &&
                    !exists("SELECT 1 FROM matches WHERE (a = ? AND b = ?) OR (a = ? AND b = ?)", viewer, o, o, viewer)
            }.map { o ->
                makeMatch(viewer, o, now())
                tell(o)
                o
            }
        }
        return ChoreAfterReply(matched.mapNotNull { people.matchWith(viewer, it) })
    }

    // ---- helpers ----

    private fun Tx.lock(id: UUID) {
        one("SELECT 1 FROM plans WHERE id = ? AND kind = 'CHORE' FOR UPDATE", id) { 1 } ?: throw gone()
    }

    private fun Tx.mine(viewer: UUID, id: UUID): Row =
        rows(viewer, "pl.id = ?", id).firstOrNull()?.takeIf { it.host == viewer } ?: throw gone()

    private fun upcoming(r: Row) {
        if (r.cancelled) throw conflict("This one was taken down.", "chore_cancelled")
        if (!now().isBefore(r.startsAt)) throw conflict("It's already started.", "chore_started")
    }

    private fun gone() = notFound("That chore isn't there any more.")
    private fun sorted() = conflict("They're sorted for this one.", "chore_sorted")
}

/** What happened to [viewer]'s chores since [from]. A no isn't news, so it's never here. */
internal fun Tx.choreNews(viewer: UUID, from: Instant, now: Instant): List<ChoreNews> {
    fun read(what: ChoreNewsKind) = { r: ResultSet ->
        ChoreNews(r.uuid("id").toString(), ChoreKind.entries.firstOrNull { it.name == r.getString("chore") } ?: ChoreKind.OTHER, what, r.getString("who"), r.instant("starts_at").toString())
    }
    val notBlocked = "NOT EXISTS (SELECT 1 FROM blocks b WHERE (b.blocker = ? AND b.blocked = p.user_id) OR (b.blocker = p.user_id AND b.blocked = ?))"
    fun requests(status: String, at: String, what: ChoreNewsKind) = query(
        """SELECT pl.id, pl.chore, pl.starts_at, p.name AS who FROM plan_requests r JOIN plans pl ON pl.id = r.plan_id JOIN profiles p ON p.user_id = r.user_id
           JOIN users u ON u.id = r.user_id AND u.suspended_at IS NULL AND u.held_at IS NULL
           WHERE pl.host_id = ? AND r.status = '$status' AND r.$at > ? AND NOT pl.cancelled AND pl.starts_at > ? AND $notBlocked ORDER BY r.$at""",
        viewer, from, now, viewer, viewer, map = read(what),
    )
    val accepted = query(
        """SELECT pl.id, pl.chore, pl.starts_at, p.name AS who FROM plan_requests r JOIN plans pl ON pl.id = r.plan_id JOIN profiles p ON p.user_id = pl.host_id
           WHERE r.user_id = ? AND r.status = 'ACCEPTED' AND r.answered_at > ? AND NOT pl.cancelled AND $notBlocked ORDER BY r.answered_at""",
        viewer, from, viewer, viewer, map = read(ChoreNewsKind.ACCEPTED),
    )
    val cancelled = query(
        """SELECT pl.id, pl.chore, pl.starts_at, p.name AS who FROM plans pl JOIN profiles p ON p.user_id = pl.host_id
           WHERE pl.kind = 'CHORE' AND pl.cancelled AND pl.cancelled_at > ? AND pl.host_id <> ? AND $notBlocked
             AND (EXISTS (SELECT 1 FROM plan_members m WHERE m.plan_id = pl.id AND m.user_id = ?) OR EXISTS (SELECT 1 FROM plan_requests r WHERE r.plan_id = pl.id AND r.user_id = ? AND r.status = 'ASKED'))""",
        from, viewer, viewer, viewer, viewer, viewer, map = read(ChoreNewsKind.CANCELLED),
    )
    return requests("ASKED", "created_at", ChoreNewsKind.ASKED) + accepted + cancelled + requests("LEFT", "answered_at", ChoreNewsKind.LEFT)
}

/**
 * A chore, once the time to say how it went is over. Who was there is recorded, which is what
 * Discover and the passport read; it earns nobody credit, or two people could farm it over coffee.
 *
 * Someone who didn't come costs whoever waited their quarter of an hour. But it's one person's
 * word against silence, so the first time is only written down. It counts once a second,
 * different person says the same within [Chores.STOOD_UP_DAYS] days. If they answered too, the
 * two disagree or missed each other, and it counts for nothing.
 */
internal fun Tx.settleChore(id: UUID, startsAt: Instant, verified: Collection<UUID>) {
    verified.forEach { update("INSERT INTO plan_attendance (plan_id, user_id) VALUES (?, ?) ON CONFLICT DO NOTHING", id, it) }
    val missed = query(
        """SELECT a.user_id, a.other_id FROM chore_after a WHERE a.plan_id = ? AND NOT a.came
             AND NOT EXISTS (SELECT 1 FROM chore_after o WHERE o.plan_id = a.plan_id AND o.user_id = a.other_id)""",
        id,
    ) { it.uuid("other_id") to it.uuid("user_id") }
    missed.forEach { (who, by) -> update("INSERT INTO stood_up (plan_id, user_id, by_id, at) VALUES (?, ?, ?, ?) ON CONFLICT DO NOTHING", id, who, by, startsAt) }
    missed.map { it.first }.distinct().forEach { who ->
        val people = one("SELECT count(DISTINCT by_id) FROM stood_up WHERE user_id = ? AND at > ? AND at <= ?", who, startsAt.minus(Duration.ofDays(Chores.STOOD_UP_DAYS)), startsAt) { it.getInt(1) } ?: 0
        if (people >= Chores.STOOD_UP_PEOPLE) credit(who, CreditKind.STOOD_UP, "plan:$id", startsAt)
    }
}
