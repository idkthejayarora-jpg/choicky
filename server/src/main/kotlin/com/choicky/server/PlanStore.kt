package com.choicky.server

import com.choicky.core.Stat
import com.choicky.core.social.Hobbies
import com.choicky.core.social.PersonRef
import com.choicky.core.social.PlanDetail
import com.choicky.core.social.PlanInput
import com.choicky.core.social.PlanSummary
import com.choicky.core.social.problems
import java.sql.ResultSet
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID

/**
 * Plans: the District side. A plan's area is public; its venue is shown only to
 * the host and people who joined. Plans stay listed until 3 hours after they start.
 */
class PlanStore(private val db: Db, private val clock: Clock) {
    private fun now(): Instant = Instant.now(clock)
    private fun listedSince(): Instant = now().minus(Duration.ofHours(3))

    private val select = """
        SELECT pl.*, h.name AS host_name,
               (SELECT count(*) FROM plan_members m WHERE m.plan_id = pl.id) AS going,
               EXISTS (SELECT 1 FROM plan_members m WHERE m.plan_id = pl.id AND m.user_id = ?) AS joined
        FROM plans pl JOIN profiles h ON h.user_id = pl.host_id
    """.trimIndent()

    private val hostNotBlocked = """NOT EXISTS (SELECT 1 FROM blocks b
        WHERE (b.blocker = ? AND b.blocked = pl.host_id) OR (b.blocker = pl.host_id AND b.blocked = ?))"""

    /** Upcoming plans in the viewer's city, optionally one stat category; or, with [mine], plans they host or joined. */
    fun list(viewer: UUID, stat: Stat?, mine: Boolean): List<PlanSummary> = db.tx {
        val city = cityOf(viewer)
        if (mine) {
            query(
                """$select WHERE pl.starts_at > ?
                     AND (pl.host_id = ? OR EXISTS (SELECT 1 FROM plan_members m WHERE m.plan_id = pl.id AND m.user_id = ?))
                   ORDER BY pl.starts_at LIMIT 100""",
                viewer, listedSince(), viewer, viewer,
            ) { summary(it, viewer) }
        } else {
            val hobbies = stat?.let { s -> Hobbies.of(s).map { it.id } }
            query(
                """$select WHERE pl.city = ? AND NOT pl.cancelled AND pl.starts_at > ? AND $hostNotBlocked
                     ${if (hobbies != null) "AND pl.hobby = ANY(?)" else ""}
                   ORDER BY pl.starts_at LIMIT 100""",
                *listOfNotNull(viewer, city, listedSince(), viewer, viewer, hobbies).toTypedArray(),
            ) { summary(it, viewer) }
        }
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
            val id = one(
                """INSERT INTO plans (host_id, hobby, title, starts_at, city, area, venue, capacity, note)
                   VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id""",
                viewer, clean.hobby, clean.title, Instant.parse(clean.startsAt), city, clean.area, clean.venue,
                clean.capacity, clean.note,
            ) { it.uuid("id") }!!
            update("INSERT INTO plan_members (plan_id, user_id) VALUES (?, ?)", id, viewer)
            id
        }
        return detail(viewer, id)
    }

    fun detail(viewer: UUID, id: UUID): PlanDetail = db.tx {
        val plan = one("$select WHERE pl.id = ? AND $hostNotBlocked", viewer, id, viewer, viewer) { summary(it, viewer) }
            ?: throw notFound("That plan isn't available.")
        val insider = plan.joined || plan.isHost
        val attendees = if (!insider) emptyList() else query(
            """SELECT p.user_id, p.name FROM plan_members m JOIN profiles p ON p.user_id = m.user_id
               WHERE m.plan_id = ? AND NOT EXISTS (SELECT 1 FROM blocks b
                 WHERE (b.blocker = ? AND b.blocked = m.user_id) OR (b.blocker = m.user_id AND b.blocked = ?))
               ORDER BY m.joined_at""",
            id, viewer, viewer,
        ) { PersonRef(it.uuid("user_id").toString(), it.getString("name")) }
        PlanDetail(plan, attendees)
    }

    fun join(viewer: UUID, id: UUID): PlanDetail {
        db.tx {
            cityOf(viewer)
            val (capacity, startsAt, cancelled) = one(
                "SELECT capacity, starts_at, cancelled FROM plans WHERE id = ? FOR UPDATE", id,
            ) { Triple(it.getInt("capacity"), it.instant("starts_at"), it.getBoolean("cancelled")) }
                ?: throw notFound("That plan isn't available.")
            if (exists("SELECT 1 FROM plan_members WHERE plan_id = ? AND user_id = ?", id, viewer)) return@tx
            if (cancelled) throw conflict("This plan was cancelled.", "plan_cancelled")
            if (startsAt.isBefore(now())) throw conflict("This plan has already started.", "plan_started")
            // Never put someone in a room with a person either of them blocked. The message stays generic.
            val clash = exists(
                """SELECT 1 FROM plan_members m JOIN blocks b
                   ON (b.blocker = ? AND b.blocked = m.user_id) OR (b.blocker = m.user_id AND b.blocked = ?)
                   WHERE m.plan_id = ?""",
                viewer, viewer, id,
            )
            if (clash) throw notFound("That plan isn't available.")
            val going = one("SELECT count(*) FROM plan_members WHERE plan_id = ?", id) { it.getInt(1) } ?: 0
            if (going >= capacity) throw conflict("This plan is full.", "plan_full")
            update("INSERT INTO plan_members (plan_id, user_id) VALUES (?, ?)", id, viewer)
        }
        return detail(viewer, id)
    }

    fun leave(viewer: UUID, id: UUID): PlanDetail {
        db.tx {
            val host = hostOf(id)
            if (host == viewer) throw badRequest("Hosts cancel a plan instead of leaving it.", "host_cannot_leave")
            update("DELETE FROM plan_members WHERE plan_id = ? AND user_id = ?", id, viewer)
        }
        return detail(viewer, id)
    }

    fun cancel(viewer: UUID, id: UUID): PlanDetail {
        db.tx {
            if (hostOf(id) != viewer) throw forbidden("Only the host can cancel a plan.")
            update("UPDATE plans SET cancelled = true WHERE id = ?", id)
        }
        return detail(viewer, id)
    }

    fun remove(viewer: UUID, id: UUID, user: UUID): PlanDetail {
        db.tx {
            if (hostOf(id) != viewer) throw forbidden("Only the host can remove people.")
            if (user == viewer) throw badRequest("Cancel the plan instead.")
            update("DELETE FROM plan_members WHERE plan_id = ? AND user_id = ?", id, user)
        }
        return detail(viewer, id)
    }

    private fun Tx.hostOf(id: UUID): UUID =
        one("SELECT host_id FROM plans WHERE id = ?", id) { it.uuid("host_id") } ?: throw notFound("That plan isn't available.")

    private fun Tx.cityOf(user: UUID): String =
        one("SELECT city FROM profiles WHERE user_id = ?", user) { it.getString(1) }
            ?: throw conflict("Set up your social profile first.", "profile_required")

    private fun summary(rs: ResultSet, viewer: UUID): PlanSummary {
        val host = rs.uuid("host_id")
        val joined = rs.getBoolean("joined")
        val isHost = host == viewer
        return PlanSummary(
            id = rs.uuid("id").toString(),
            hobby = rs.getString("hobby"),
            title = rs.getString("title"),
            startsAt = rs.instant("starts_at").toString(),
            city = rs.getString("city"),
            area = rs.getString("area"),
            capacity = rs.getInt("capacity"),
            going = rs.getInt("going"),
            joined = joined,
            isHost = isHost,
            host = PersonRef(host.toString(), rs.getString("host_name")),
            venue = if (joined || isHost) rs.getString("venue") else null,
            note = rs.getString("note"),
            cancelled = rs.getBoolean("cancelled"),
        )
    }
}
