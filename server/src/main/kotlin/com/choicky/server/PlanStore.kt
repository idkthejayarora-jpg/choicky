package com.choicky.server

import com.choicky.core.Stat
import com.choicky.core.social.Area
import com.choicky.core.social.Attendance
import com.choicky.core.social.Audience
import com.choicky.core.social.Credit
import com.choicky.core.social.Gender
import com.choicky.core.social.Hobbies
import com.choicky.core.social.PersonRef
import com.choicky.core.social.PlanCandidate
import com.choicky.core.social.PlanDetail
import com.choicky.core.social.PlanInput
import com.choicky.core.social.PlanMessage
import com.choicky.core.social.PlanPicks
import com.choicky.core.social.PlanSummary
import com.choicky.core.social.SocialLimits
import com.choicky.core.social.Tie
import com.choicky.core.social.Worlds
import com.choicky.core.social.problems
import java.sql.ResultSet
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Plans: the District side. A plan's area is public; its venue is shown only to
 * the host and people who joined. Open plans stay listed until 3 hours after
 * they start; your own stay until check-in closes, 72 hours after the start,
 * so you can say who came. Women-only plans exist only for women: everyone
 * else gets "not found", as if there were no plan.
 */
class PlanStore(
    private val db: Db,
    private val clock: Clock,
    /** Hosting brings strangers to a place, so once the server can send email it takes a confirmed address. */
    private val hostsNeedEmail: Boolean = false,
) {
    private fun now(): Instant = Instant.now(clock)
    private fun listedSince(): Instant = now().minus(Duration.ofHours(3))
    private val checkIn: Duration = Duration.ofHours(Credit.CHECK_IN_HOURS)

    private val select = """
        SELECT pl.*, h.name AS host_name,
               (SELECT count(*) FROM plan_members m WHERE m.plan_id = pl.id) AS going,
               EXISTS (SELECT 1 FROM plan_members m WHERE m.plan_id = pl.id AND m.user_id = ?) AS joined
        FROM plans pl JOIN profiles h ON h.user_id = pl.host_id AND pl.kind = 'PLAN'
    """.trimIndent()

    private val hostNotBlocked = """NOT EXISTS (SELECT 1 FROM blocks b
        WHERE (b.blocker = ? AND b.blocked = pl.host_id) OR (b.blocker = pl.host_id AND b.blocked = ?))"""

    /** Not on a plan they were removed from: that's for good, and it looks like any plan that isn't there. */
    private val notRemoved = "NOT EXISTS (SELECT 1 FROM plan_removals r WHERE r.plan_id = pl.id AND r.user_id = ?)"

    /** A host held for review keeps the plans people are already on, but nobody new is sent to them. */
    private val hostClear = "EXISTS (SELECT 1 FROM users hu WHERE hu.id = pl.host_id AND hu.held_at IS NULL AND hu.suspended_at IS NULL)"

    /**
     * Upcoming plans in the viewer's city by date, optionally one stat category, with a few picked
     * out for them ([PlanPicks]); or, with [mine], plans they host or joined.
     */
    fun list(viewer: UUID, stat: Stat?, mine: Boolean): List<PlanSummary> = db.tx {
        val city = cityOf(viewer)
        if (mine) {
            query(
                """$select WHERE (pl.starts_at > ? OR (pl.starts_at > ? AND NOT pl.cancelled AND pl.settled_at IS NULL))
                     AND (pl.host_id = ? OR EXISTS (SELECT 1 FROM plan_members m WHERE m.plan_id = pl.id AND m.user_id = ?))
                   ORDER BY pl.starts_at LIMIT 100""",
                viewer, listedSince(), now().minus(checkIn), viewer, viewer,
            ) { summary(it, viewer) }.located(whereabouts(viewer))
        } else {
            val hobbies = stat?.let { s -> Hobbies.of(s).map { it.id } }
            val women = womenOnly(viewer, now()) == WomenOnly.YES
            picked(viewer, open(viewer, city, women, hobbies).located(whereabouts(viewer)))
        }
    }

    /** Every open plan [viewer] may see, by date. */
    private fun Tx.open(viewer: UUID, city: String, women: Boolean, hobbies: List<String>?): List<PlanSummary> = query(
        """$select WHERE pl.city = ? AND NOT pl.cancelled AND pl.starts_at > ? AND $hostNotBlocked
             AND (pl.audience = 'EVERYONE' OR ?)
             AND (($notRemoved AND $hostClear) OR EXISTS (SELECT 1 FROM plan_members m WHERE m.plan_id = pl.id AND m.user_id = ?))
             ${if (hobbies != null) "AND pl.hobby = ANY(?)" else ""}
           ORDER BY pl.starts_at LIMIT 100""",
        *listOfNotNull(viewer, city, listedSince(), viewer, viewer, women, viewer, viewer, hobbies).toTypedArray(),
    ) { summary(it, viewer) }

    /** Says how far each plan's area is from where someone's usually around. */
    private fun List<PlanSummary>.located(near: List<Pair<Double, Double>>): List<PlanSummary> =
        if (near.isEmpty()) this else map { p -> Worlds.area(p.place)?.let { a -> p.copy(km = near.nearest(a.lat, a.lng)?.roundToInt()) } ?: p }

    /** Marks the picks among plans [viewer] could still join, and says why each might suit them. */
    private fun Tx.picked(viewer: UUID, open: List<PlanSummary>): List<PlanSummary> {
        val now = now()
        val joinable = open.filter { !it.joined && !it.isHost && Instant.parse(it.startsAt).isAfter(now) }
        if (joinable.isEmpty()) return open
        val met = planTies(viewer, now).filterValues { it.tie >= Tie.JOINED }.keys
        val matched = query("SELECT CASE WHEN a = ? THEN b ELSE a END AS other FROM matches WHERE a = ? OR b = ?", viewer, viewer, viewer) { it.uuid("other") } - met
        val known = query(
            """SELECT m.plan_id, count(*) FILTER (WHERE m.user_id = ANY(?::uuid[])) AS met, count(*) FILTER (WHERE m.user_id = ANY(?::uuid[])) AS matched
               FROM plan_members m WHERE m.plan_id = ANY(?::uuid[]) GROUP BY m.plan_id""",
            met, matched, joinable.map { it.id },
        ) { it.uuid("plan_id").toString() to (it.getInt("met") to it.getInt("matched")) }.toMap()
        val hosts = joinable.map { UUID.fromString(it.host.id) }.distinct()
        val credit = credits(hosts, now)
        val hosted = query(
            "SELECT DISTINCT host_id FROM plans WHERE host_id = ANY(?::uuid[]) AND kind = 'PLAN' AND NOT cancelled AND starts_at <= ?", hosts, now,
        ) { it.uuid("host_id") }.toSet()
        val mine = one("SELECT hobbies FROM profiles WHERE user_id = ?", viewer) { it.strings("hobbies") }.orEmpty()
        val fits = PlanPicks.choose(
            joinable.map { p ->
                val host = UUID.fromString(p.host.id)
                val (m, k) = known[p.id] ?: (0 to 0)
                PlanCandidate(p.id, p.hobby, Instant.parse(p.startsAt).toEpochMilli(), p.capacity, p.going, m, k, p.host.name, credit[host] ?: Credit.NEUTRAL, host !in hosted, p.km?.toDouble())
            },
            mine, now.toEpochMilli(),
        )
        return open.map { p -> fits[p.id]?.let { p.copy(pick = it.pick, why = it.why) } ?: p }
    }

    fun create(viewer: UUID, input: PlanInput): PlanDetail {
        val clean = input.copy(
            title = input.title.trim(),
            area = input.area.trim(),
            venue = input.venue.trim(),
            note = input.note.trim(),
        )
        clean.problems(now()).firstOrNull()?.let { throw badRequest(it, "invalid_plan") }
        val id = db.tx {
            val city = cityOf(viewer)
            if (hostsNeedEmail && !exists("SELECT 1 FROM users WHERE id = ? AND email_verified_at IS NOT NULL", viewer)) {
                throw conflict("Confirm your email before you host.", "verify_email")
            }
            if (clean.audience == Audience.WOMEN) {
                when (womenOnly(viewer, now())) {
                    WomenOnly.YES -> Unit
                    WomenOnly.WAIT -> throw waitForWomenOnly()
                    WomenOnly.NO -> throw forbidden("Only women can host women-only plans.", "women_only")
                }
            }
            val place = placeOf(city, clean.place, clean.area)
            val id = one(
                """INSERT INTO plans (host_id, hobby, title, starts_at, city, area, venue, capacity, note, audience, place, lat, lng)
                   VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id""",
                viewer, clean.hobby, clean.title, Instant.parse(clean.startsAt), city, place?.name ?: clean.area, clean.venue,
                clean.capacity, clean.note, clean.audience, place?.id, place?.lat, place?.lng,
            ) { it.uuid("id") }!!
            update("INSERT INTO plan_members (plan_id, user_id) VALUES (?, ?)", id, viewer)
            answerSparks(id, clean.hobby, city, clean.audience, now())
            id
        }
        return detail(viewer, id)
    }

    /**
     * What anyone with a shared link may see of a plan, signed in or not: only what the app
     * already shows everyone in the city (hobby, title, time, area, spots, the host's first
     * name), never the venue or who's going. Null for plans that are cancelled, have started,
     * are women-only, or don't exist, so a link can't be used to find any of those.
     */
    fun public(id: UUID): PublicPlan? = db.tx {
        one(
            """SELECT pl.id, pl.hobby, pl.title, pl.starts_at, pl.city, pl.area, pl.capacity, h.name AS host_name,
                      (SELECT count(*) FROM plan_members m WHERE m.plan_id = pl.id) AS going
               FROM plans pl JOIN profiles h ON h.user_id = pl.host_id
               WHERE pl.id = ? AND pl.kind = 'PLAN' AND NOT pl.cancelled AND pl.audience = 'EVERYONE' AND pl.starts_at > ?""",
            id, now(),
        ) {
            PublicPlan(
                id = it.uuid("id").toString(),
                hobby = it.getString("hobby"),
                title = it.getString("title"),
                startsAt = it.instant("starts_at"),
                city = it.getString("city"),
                area = it.getString("area"),
                capacity = it.getInt("capacity"),
                going = it.getInt("going"),
                host = it.getString("host_name"),
            )
        }
    }

    fun detail(viewer: UUID, id: UUID): PlanDetail = db.tx {
        val plan = one("$select WHERE pl.id = ? AND $hostNotBlocked", viewer, id, viewer, viewer) { summary(it, viewer) }
            ?: throw unavailable()
        val insider = plan.joined || plan.isHost
        if (plan.audience == Audience.WOMEN && !insider && womenOnly(viewer, now()) != WomenOnly.YES) throw unavailable()
        if (!insider && removed(viewer, id)) throw unavailable()
        val attendees = if (!insider) emptyList() else query(
            """SELECT p.user_id, p.name, $MAIN_PHOTO AS photo FROM plan_members m JOIN profiles p ON p.user_id = m.user_id
               WHERE m.plan_id = ? AND NOT EXISTS (SELECT 1 FROM blocks b
                 WHERE (b.blocker = ? AND b.blocked = m.user_id) OR (b.blocker = m.user_id AND b.blocked = ?))
               ORDER BY m.joined_at""",
            id, viewer, viewer,
        ) { PersonRef(it.uuid("user_id").toString(), it.getString("name"), it.getString("photo")) }
        val marked = if (!plan.checkInOpen) emptyList() else query(
            "SELECT subject FROM plan_vouches WHERE plan_id = ? AND voter = ?", id, viewer,
        ) { it.uuid("subject").toString() }
        PlanDetail(listOf(plan).located(whereabouts(viewer)).single(), attendees, marked, blockedGoing = insider && blockedGoing(viewer, id))
    }

    private fun Tx.removed(user: UUID, plan: UUID): Boolean = exists("SELECT 1 FROM plan_removals WHERE plan_id = ? AND user_id = ?", plan, user)

    /** Someone [user] blocked is on the plan too. Only ever told to the one who blocked. */
    private fun Tx.blockedGoing(user: UUID, plan: UUID): Boolean =
        exists("SELECT 1 FROM plan_members m JOIN blocks b ON b.blocker = ? AND b.blocked = m.user_id WHERE m.plan_id = ?", user, plan)

    fun join(viewer: UUID, id: UUID): PlanDetail {
        db.tx {
            val city = cityOf(viewer)
            val p = row(id, lock = true)
            if (exists("SELECT 1 FROM plan_members WHERE plan_id = ? AND user_id = ?", id, viewer)) return@tx
            // Removed by the host, or the host is being looked into: as if there were no plan.
            if (removed(viewer, id) || exists("SELECT 1 FROM users WHERE id = ? AND held_at IS NOT NULL", p.host)) throw unavailable()
            if (p.audience == Audience.WOMEN) {
                when (womenOnly(viewer, now())) {
                    WomenOnly.YES -> Unit
                    WomenOnly.WAIT -> throw waitForWomenOnly()
                    WomenOnly.NO -> throw unavailable()
                }
            }
            if (p.cancelled) throw conflict("This plan was cancelled.", "plan_cancelled")
            if (p.startsAt.isBefore(now())) throw conflict("This plan has already started.", "plan_started")
            // Never put someone in a room with a person either of them blocked. The message stays generic.
            val clash = exists(
                """SELECT 1 FROM plan_members m JOIN blocks b
                   ON (b.blocker = ? AND b.blocked = m.user_id) OR (b.blocker = m.user_id AND b.blocked = ?)
                   WHERE m.plan_id = ?""",
                viewer, viewer, id,
            )
            if (clash) throw unavailable()
            val going = one("SELECT count(*) FROM plan_members WHERE plan_id = ?", id) { it.getInt(1) } ?: 0
            if (going >= p.capacity) throw conflict("This plan is full.", "plan_full")
            // Whether this was one of the plans picked out for them, to learn if picking helps. Null when nothing was.
            val shown = picked(viewer, open(viewer, city, womenOnly(viewer, now()) == WomenOnly.YES, null))
            val picked = if (shown.none { it.pick }) null else shown.any { it.pick && it.id == id.toString() }
            update("INSERT INTO plan_members (plan_id, user_id, picked) VALUES (?, ?, ?)", id, viewer, picked)
        }
        return detail(viewer, id)
    }

    /**
     * Leaving is free until [Credit.LATE_LEAVE_HOURS] before the start, costs
     * a little after that, and isn't possible once the plan has started: by
     * then you either went or you didn't, and check-in says which. Leaving
     * because someone you blocked is going is always free.
     */
    fun leave(viewer: UUID, id: UUID): PlanDetail {
        db.tx {
            val p = row(id, lock = true)
            if (p.host == viewer) throw badRequest("Hosts cancel a plan instead of leaving it.", "host_cannot_leave")
            if (!exists("SELECT 1 FROM plan_members WHERE plan_id = ? AND user_id = ?", id, viewer)) return@tx
            if (!p.cancelled && !now().isBefore(p.startsAt)) throw started()
            val awayFrom = blockedGoing(viewer, id)
            update("DELETE FROM plan_members WHERE plan_id = ? AND user_id = ?", id, viewer)
            if (!p.cancelled && !awayFrom && !now().isBefore(p.startsAt.minus(Duration.ofHours(Credit.LATE_LEAVE_HOURS)))) {
                credit(viewer, CreditKind.LATE_LEAVE, "plan:$id", now())
            }
        }
        return detail(viewer, id)
    }

    /** Cancelling with people going, within [Credit.LATE_CANCEL_HOURS] of the start, costs the host. */
    fun cancel(viewer: UUID, id: UUID): PlanDetail {
        db.tx {
            val p = row(id, lock = true)
            if (p.host != viewer) throw forbidden("Only the host can cancel a plan.")
            if (p.cancelled) return@tx
            if (!now().isBefore(p.startsAt)) throw started()
            val others = (one("SELECT count(*) FROM plan_members WHERE plan_id = ?", id) { it.getInt(1) } ?: 1) - 1
            update("UPDATE plans SET cancelled = true, cancelled_at = ? WHERE id = ?", now(), id)
            reopenSparks(id)
            query("SELECT user_id FROM plan_members WHERE plan_id = ? AND user_id <> ?", id, viewer) { it.uuid("user_id") }.forEach { tell(it) }
            if (others > 0 && !now().isBefore(p.startsAt.minus(Duration.ofHours(Credit.LATE_CANCEL_HOURS)))) {
                credit(viewer, CreditKind.LATE_CANCEL, "plan:$id", now())
            }
        }
        return detail(viewer, id)
    }

    /** The host takes someone off the plan, for good: they can't join it again or see it. */
    fun remove(viewer: UUID, id: UUID, user: UUID): PlanDetail {
        db.tx {
            val p = row(id, lock = true)
            if (p.host != viewer) throw forbidden("Only the host can remove people.")
            if (user == viewer) throw badRequest("Cancel the plan instead.")
            if (!now().isBefore(p.startsAt)) throw conflict("The plan has started. If something happened, report them.", "plan_started")
            if (update("DELETE FROM plan_members WHERE plan_id = ? AND user_id = ?", id, user) > 0) {
                update(
                    """INSERT INTO plan_removals (plan_id, user_id, removed_at) VALUES (?, ?, ?)
                       ON CONFLICT (plan_id, user_id) DO UPDATE SET removed_at = excluded.removed_at""",
                    id, user, now(),
                )
                tell(user)
            }
        }
        return detail(viewer, id)
    }

    // ---- the group chat ----

    /**
     * The plan's chat after message [after], for people on it: running late, which gate, who has
     * a spare racket. Someone blocked either way doesn't appear. Leaving or being removed closes it.
     */
    fun chat(viewer: UUID, id: UUID, after: Long): List<PlanMessage> = db.tx {
        onPlan(viewer, id)
        query(
            """SELECT pm.id, pm.sender, pm.body, pm.created_at, p.name, $MAIN_PHOTO AS photo
               FROM plan_messages pm JOIN profiles p ON p.user_id = pm.sender
               WHERE pm.plan_id = ? AND pm.id > ? AND NOT EXISTS (SELECT 1 FROM blocks b
                 WHERE (b.blocker = ? AND b.blocked = pm.sender) OR (b.blocker = pm.sender AND b.blocked = ?))
               ORDER BY pm.id LIMIT 200""",
            id, after, viewer, viewer,
        ) { chatLine(it) }
    }

    /** Open until check-in closes, cancelled plans included, so the group can sort out another day. */
    fun say(viewer: UUID, id: UUID, raw: String): PlanMessage = db.tx {
        onPlan(viewer, id)
        if (!now().isBefore(row(id, any = true).startsAt.plus(checkIn))) throw conflict("This plan's chat has closed.", "chat_closed")
        val body = raw.trim()
        if (body.isEmpty()) throw badRequest("Write something first.")
        if (body.length > SocialLimits.MESSAGE_MAX) throw badRequest("Keep messages under ${SocialLimits.MESSAGE_MAX} characters.")
        val line = one("INSERT INTO plan_messages (plan_id, sender, body, created_at) VALUES (?, ?, ?, ?) RETURNING id", id, viewer, body, now()) { it.getLong(1) }!!
        query("SELECT user_id FROM plan_members WHERE plan_id = ? AND user_id <> ?", id, viewer) { it.uuid("user_id") }.forEach { tell(it) }
        one(
            "SELECT pm.id, pm.sender, pm.body, pm.created_at, p.name, $MAIN_PHOTO AS photo FROM plan_messages pm JOIN profiles p ON p.user_id = pm.sender WHERE pm.id = ?", line,
        ) { chatLine(it) }!!
    }

    private fun Tx.onPlan(viewer: UUID, id: UUID) {
        if (!exists("SELECT 1 FROM plan_members WHERE plan_id = ? AND user_id = ?", id, viewer)) throw unavailable()
    }

    private fun chatLine(rs: ResultSet) = PlanMessage(
        id = rs.getLong("id"),
        from = PersonRef(rs.uuid("sender").toString(), rs.getString("name"), rs.getString("photo")),
        body = rs.getString("body"),
        at = rs.instant("created_at").toString(),
    )

    /**
     * Who [viewer] saw at the plan. Open from the start until
     * [Credit.CHECK_IN_HOURS] later, to members only; sending it again
     * replaces the earlier answer. Ticking yourself does nothing: only other
     * people's check-ins count for you.
     */
    fun attendance(viewer: UUID, id: UUID, present: List<String>): PlanDetail {
        db.tx {
            val p = row(id)
            val members = query("SELECT user_id FROM plan_members WHERE plan_id = ?", id) { it.uuid("user_id") }.toSet()
            if (viewer !in members) throw unavailable()
            if (p.cancelled) throw conflict("This plan was cancelled.", "plan_cancelled")
            if (now().isBefore(p.startsAt)) throw conflict("You can say who came once the plan starts.", "check_in_not_open")
            if (p.settled || !now().isBefore(p.startsAt.plus(checkIn))) throw conflict("Check-in for this plan has closed.", "check_in_closed")
            val seen = present.map { runCatching { UUID.fromString(it) }.getOrNull() ?: throw badRequest("Only people on the plan can be checked in.") }
            if (seen.any { it !in members }) throw badRequest("Only people on the plan can be checked in.")
            update("DELETE FROM plan_vouches WHERE plan_id = ? AND voter = ?", id, viewer)
            seen.distinct().filter { it != viewer }.forEach {
                update("INSERT INTO plan_vouches (plan_id, voter, subject, created_at) VALUES (?, ?, ?, ?)", id, viewer, it, now())
            }
        }
        return detail(viewer, id)
    }

    /**
     * Closes check-in on every plan that started more than
     * [Credit.CHECK_IN_HOURS] ago, oldest first, and turns what happened into
     * credit. Each plan settles in its own transaction, and SKIP LOCKED lets
     * several servers run this at once without settling a plan twice.
     * Returns how many plans it settled.
     */
    fun settle(): Int {
        var settled = 0
        while (true) {
            val more = db.tx {
                val id = one(
                    """SELECT id FROM plans WHERE settled_at IS NULL AND starts_at <= ?
                       ORDER BY starts_at LIMIT 1 FOR UPDATE SKIP LOCKED""",
                    now().minus(checkIn),
                ) { it.uuid("id") } ?: return@tx false
                val p = row(id, any = true)
                if (!p.cancelled) settleOne(id, p)
                update("UPDATE plans SET settled_at = ? WHERE id = ?", now(), id)
                true
            }
            if (!more) return settled
            settled++
        }
    }

    /**
     * Nobody saying who came tells us nothing, so it changes nothing. Otherwise:
     * verified members earn attendance (and the host, hosting), scaled by the
     * group's size, how new the group was to them and how wide a circle they've
     * met at plans lately; members nobody saw,
     * when at least two verified people said who came, are no-shows; and
     * verified pairs who have matched get the plan-match reward.
     */
    private fun Tx.settleOne(id: UUID, p: PlanRow) {
        val members = query("SELECT user_id FROM plan_members WHERE plan_id = ?", id) { it.uuid("user_id") }.toSet()
        val vouches = query("SELECT voter, subject FROM plan_vouches WHERE plan_id = ?", id) {
            it.uuid("voter").toString() to it.uuid("subject").toString()
        }
        if (p.chore) return settleChore(id, p.startsAt, if (vouches.isEmpty()) emptyList() else Attendance.settle(members.map { it.toString() }.toSet(), vouches).verified.map { UUID.fromString(it) })
        if (vouches.isEmpty()) return
        val out = Attendance.settle(members.map { it.toString() }.toSet(), vouches)
        val verified = out.verified.map { UUID.fromString(it) }
        verified.forEach { update("INSERT INTO plan_attendance (plan_id, user_id) VALUES (?, ?) ON CONFLICT DO NOTHING", id, it) }

        val ref = "plan:$id"
        val weight = Credit.groupWeight(verified.size)
        if (weight > 0) {
            verified.forEach { u ->
                val others = verified - u
                val metBefore = one(
                    """SELECT count(DISTINCT b.user_id) FROM plan_attendance a
                       JOIN plan_attendance b ON b.plan_id = a.plan_id AND b.user_id = ANY(?::uuid[])
                       JOIN plans pl ON pl.id = a.plan_id AND pl.kind = 'PLAN'
                       WHERE a.user_id = ? AND a.plan_id <> ? AND pl.starts_at >= ? AND pl.starts_at < ?""",
                    others, u, id, p.startsAt.minus(Duration.ofDays(60)), p.startsAt,
                ) { it.getInt(1) } ?: 0
                val circle = one(
                    """SELECT count(DISTINCT b.user_id) FROM plan_attendance a
                       JOIN plan_attendance b ON b.plan_id = a.plan_id AND b.user_id <> a.user_id
                       JOIN plans pl ON pl.id = a.plan_id AND pl.kind = 'PLAN'
                       WHERE a.user_id = ? AND pl.starts_at > ? AND pl.starts_at <= ?""",
                    u, p.startsAt.minus(Duration.ofDays(60)), p.startsAt,
                ) { it.getInt(1) } ?: 0
                val scale = weight * Credit.novelty(others.size, metBefore) * Credit.breadth(circle)
                credit(u, CreditKind.ATTENDED, ref, p.startsAt, scale)
                if (u == p.host) credit(u, CreditKind.HOSTED, ref, p.startsAt, scale)
            }
        }
        if (verified.size >= 2 && out.voters >= 2) {
            (members - verified.toSet()).filter { (out.seenBy[it.toString()] ?: 0) == 0 }
                .forEach { credit(it, CreditKind.NO_SHOW, ref, p.startsAt) }
        }
        verified.forEachIndexed { i, a -> verified.drop(i + 1).forEach { b -> rewardPlanMatch(a, b, now()) } }
    }

    private data class PlanRow(
        val host: UUID,
        val startsAt: Instant,
        val capacity: Int,
        val cancelled: Boolean,
        val settled: Boolean,
        val audience: Audience,
        val chore: Boolean,
    )

    /** One plan. A chore is "not there" unless [any]: it has its own ways in and out ([ChoreStore]). */
    private fun Tx.row(id: UUID, lock: Boolean = false, any: Boolean = false): PlanRow = one(
        "SELECT host_id, starts_at, capacity, cancelled, settled_at, audience, kind FROM plans WHERE id = ?${if (lock) " FOR UPDATE" else ""}", id,
    ) {
        PlanRow(
            host = it.uuid("host_id"),
            startsAt = it.instant("starts_at"),
            capacity = it.getInt("capacity"),
            cancelled = it.getBoolean("cancelled"),
            settled = it.getObject("settled_at") != null,
            audience = Audience.valueOf(it.getString("audience")),
            chore = it.getString("kind") == "CHORE",
        )
    }?.takeIf { any || !it.chore } ?: throw unavailable()

    private fun unavailable() = notFound("That plan isn't available.")

    private fun started() = conflict("This plan has started. Say who came instead.", "plan_started")

    private fun Tx.cityOf(user: UUID): String =
        one("SELECT city FROM profiles WHERE user_id = ?", user) { it.getString(1) }
            ?: throw conflict("Set up your social profile first.", "profile_required")

    private fun summary(rs: ResultSet, viewer: UUID): PlanSummary {
        val host = rs.uuid("host_id")
        val joined = rs.getBoolean("joined")
        val isHost = host == viewer
        val startsAt = rs.instant("starts_at")
        val cancelled = rs.getBoolean("cancelled")
        val settled = rs.getObject("settled_at") != null
        val now = now()
        return PlanSummary(
            id = rs.uuid("id").toString(),
            hobby = rs.getString("hobby"),
            title = rs.getString("title"),
            startsAt = startsAt.toString(),
            city = rs.getString("city"),
            area = rs.getString("area"),
            capacity = rs.getInt("capacity"),
            going = rs.getInt("going"),
            joined = joined,
            isHost = isHost,
            host = PersonRef(host.toString(), rs.getString("host_name")),
            venue = if (joined || isHost) rs.getString("venue") else null,
            note = rs.getString("note"),
            cancelled = cancelled,
            audience = Audience.valueOf(rs.getString("audience")),
            place = rs.getString("place"),
            checkInOpen = (joined || isHost) && !cancelled && !settled && !now.isBefore(startsAt) && now.isBefore(startsAt.plus(checkIn)),
        )
    }
}

/** The id of a profile's main photo, for a row aliased p. */
internal const val MAIN_PHOTO = "(SELECT ph.id::text FROM photos ph WHERE ph.user_id = p.user_id ORDER BY ph.position, ph.created_at LIMIT 1)"

/** The area a plan or chore is in: the one picked, or one typed by its own name. Null where the city has no map, or for words we don't know. */
internal fun placeOf(city: String, picked: String?, typed: String): Area? {
    val world = Worlds[city]
    if (picked != null) return world?.area(picked) ?: throw badRequest("Pick an area in your city.", "invalid_area")
    return world?.match(typed)
}

internal enum class WomenOnly { YES, WAIT, NO }

/**
 * Women-only plans and chores are open to women whose gender hasn't changed in the last
 * [SocialLimits.WOMEN_ONLY_WAIT_DAYS] days. Gender is self-declared, so the wait doesn't prove
 * anything; it stops someone flipping it to get into one plan.
 */
internal fun Tx.womenOnly(user: UUID, now: Instant): WomenOnly {
    val (gender, changed) = one("SELECT gender, gender_changed_at FROM profiles WHERE user_id = ?", user) {
        it.getString("gender") to it.getObject("gender_changed_at", OffsetDateTime::class.java)?.toInstant()
    } ?: return WomenOnly.NO
    if (gender != Gender.WOMAN.name) return WomenOnly.NO
    if (changed != null && changed.isAfter(now.minus(Duration.ofDays(SocialLimits.WOMEN_ONLY_WAIT_DAYS.toLong())))) return WomenOnly.WAIT
    return WomenOnly.YES
}

internal fun waitForWomenOnly() = conflict(
    "Women-only plans open to you ${SocialLimits.WOMEN_ONLY_WAIT_DAYS} days after a change to your gender.", "women_only_wait",
)
