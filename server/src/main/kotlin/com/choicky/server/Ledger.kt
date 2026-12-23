package com.choicky.server

import com.choicky.core.social.Attendance
import com.choicky.core.social.Credit
import com.choicky.core.social.Tie
import java.time.Duration
import java.time.Instant
import java.util.UUID

/*
 * The hidden credit ledger and the plan ties discovery ranks by. Only the
 * server writes credit_events; nothing in the API returns them or the score.
 * Each event's (user, kind, ref) is unique, so replaying a settlement, a
 * join-and-leave loop or a second report from the same person changes nothing.
 */

enum class CreditKind(val points: Double, val perWeek: Int? = null) {
    ATTENDED(Credit.ATTENDED, Credit.ATTENDED_PER_WEEK),
    HOSTED(Credit.HOSTED, Credit.HOSTED_PER_WEEK),
    PLAN_MATCH(Credit.PLAN_MATCH, Credit.PLAN_MATCHES_PER_WEEK),
    NO_SHOW(Credit.NO_SHOW),
    LATE_LEAVE(Credit.LATE_LEAVE),
    LATE_CANCEL(Credit.LATE_CANCEL),
    REPORTED(Credit.REPORTED),
    STOOD_UP(Credit.STOOD_UP),
}

private val WEEK: Duration = Duration.ofDays(7)

/**
 * Writes one event worth [scale] of its kind's points, dated [at]. Rewards
 * stop at their weekly cap, counted over the seven days up to [at].
 * Returns whether anything was written.
 */
fun Tx.credit(user: UUID, kind: CreditKind, ref: String, at: Instant, scale: Double = 1.0): Boolean {
    val points = kind.points * scale
    if (points == 0.0) return false
    kind.perWeek?.let { cap ->
        val recent = one(
            "SELECT count(*) FROM credit_events WHERE user_id = ? AND kind = ? AND at > ? AND at <= ?",
            user, kind.name, at.minus(WEEK), at,
        ) { it.getInt(1) } ?: 0
        if (recent >= cap) return false
    }
    return update(
        "INSERT INTO credit_events (user_id, kind, points, ref, at) VALUES (?, ?, ?, ?, ?) ON CONFLICT DO NOTHING",
        user, kind.name, points, ref, at,
    ) > 0
}

/** Everyone's score in [users] as of [now]; people with no events get [Credit.NEUTRAL]. */
fun Tx.credits(users: Collection<UUID>, now: Instant): Map<UUID, Double> {
    if (users.isEmpty()) return emptyMap()
    val raw = query(
        """SELECT user_id, sum(points * power(0.5, greatest(0, extract(epoch FROM (?::timestamptz - at))) / 86400.0 / ?)) AS raw
           FROM credit_events WHERE user_id = ANY(?::uuid[]) GROUP BY user_id""",
        now, Credit.HALF_LIFE_DAYS, users,
    ) { it.uuid("user_id") to it.getDouble("raw") }.toMap()
    return users.associateWith { Credit.score(raw[it] ?: 0.0) }
}

/**
 * Once two people who were both verified at the same plan match, each gets
 * the plan-match reward, once per pair ever. Called when a match is made
 * and when a plan settles, whichever comes second.
 */
fun Tx.rewardPlanMatch(x: UUID, y: UUID, at: Instant) {
    val metThere = exists(
        // Plans only: a chore is two people and fifteen minutes, far too cheap a way to earn it.
        """SELECT 1 FROM plan_attendance a JOIN plan_attendance b ON b.plan_id = a.plan_id JOIN plans pl ON pl.id = a.plan_id AND pl.kind = 'PLAN'
           WHERE a.user_id = ? AND b.user_id = ?""",
        x, y,
    )
    if (!metThere || !exists("SELECT 1 FROM matches WHERE (a = ? AND b = ?) OR (a = ? AND b = ?)", x, y, y, x)) return
    val (lo, hi) = if (x.toString() < y.toString()) x to y else y to x
    credit(x, CreditKind.PLAN_MATCH, "pair:$lo:$hi", at)
    credit(y, CreditKind.PLAN_MATCH, "pair:$lo:$hi", at)
}

/** Makes two people a match, or finds the one they have. */
fun Tx.makeMatch(x: UUID, y: UUID, now: Instant): UUID {
    // Postgres orders uuids bytewise, which matches their lowercase hex strings.
    val (a, b) = if (x.toString() < y.toString()) x to y else y to x
    val made = update("INSERT INTO matches (a, b, created_at) VALUES (?, ?, ?) ON CONFLICT (a, b) DO NOTHING", a, b, now) > 0
    if (made) rewardPlanMatch(a, b, now)
    return one("SELECT id FROM matches WHERE a = ? AND b = ?", a, b) { it.uuid("id") }!!
}

/** The strongest way [Tie] links two people, and the plan it came from. */
data class PlanTie(val tie: Tie, val title: String)

/**
 * For everyone [user] has shared a plan with in the last 180 days (or is
 * about to), the strongest tie. A plan that has happened counts as MET when
 * both were verified, JOINED when nobody said who came, and not at all when
 * check-ins show one of them wasn't there.
 */
fun Tx.planTies(user: UUID, now: Instant): Map<UUID, PlanTie> {
    data class P(val title: String, val startsAt: Instant, val chore: Boolean, val members: MutableSet<String> = mutableSetOf(), val vouches: MutableList<Pair<String, String>> = mutableListOf())
    val plans = LinkedHashMap<UUID, P>()
    val since = now.minus(Duration.ofDays(180))
    query(
        """SELECT pl.id, pl.title, pl.starts_at, pl.kind, m.user_id FROM plan_members mine
           JOIN plans pl ON pl.id = mine.plan_id AND NOT pl.cancelled AND pl.starts_at > ?
           JOIN plan_members m ON m.plan_id = pl.id
           WHERE mine.user_id = ?""",
        since, user,
    ) { rs ->
        plans.getOrPut(rs.uuid("id")) { P(rs.getString("title"), rs.instant("starts_at"), chore = rs.getString("kind") == "CHORE") }.members += rs.uuid("user_id").toString()
    }
    query(
        """SELECT v.plan_id, v.voter, v.subject FROM plan_vouches v
           JOIN plan_members mine ON mine.plan_id = v.plan_id AND mine.user_id = ?
           JOIN plans pl ON pl.id = v.plan_id AND NOT pl.cancelled AND pl.starts_at > ?""",
        user, since,
    ) { rs -> plans[rs.uuid("plan_id")]?.vouches?.add(rs.uuid("voter").toString() to rs.uuid("subject").toString()) }

    val me = user.toString()
    val best = HashMap<UUID, Pair<PlanTie, Instant>>()
    plans.values.forEach { p ->
        val others: Map<String, Tie> = when {
            p.startsAt.isAfter(now) -> p.members.associateWith { Tie.GOING }
            p.vouches.isEmpty() -> p.members.associateWith { Tie.JOINED }
            else -> {
                val verified = Attendance.settle(p.members, p.vouches).verified
                if (me !in verified) emptyMap() else verified.associateWith { if (p.chore) Tie.CHORE else Tie.MET }
            }
        }
        others.forEach { (id, tie) ->
            if (id == me) return@forEach
            val key = UUID.fromString(id)
            val held = best[key]
            if (held == null || tie > held.first.tie || (tie == held.first.tie && p.startsAt.isAfter(held.second))) {
                best[key] = PlanTie(tie, p.title) to p.startsAt
            }
        }
    }
    return best.mapValues { it.value.first }
}
