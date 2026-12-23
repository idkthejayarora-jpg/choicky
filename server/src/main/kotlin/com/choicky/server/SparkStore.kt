package com.choicky.server

import com.choicky.core.social.Audience
import com.choicky.core.social.Gender
import com.choicky.core.social.Hobbies
import com.choicky.core.social.Spark
import com.choicky.core.social.SparkedPlan
import com.choicky.core.social.Sparks
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID

/*
 * Sparks: saying "I'm in" for a hobby nobody is hosting yet (see Sparks in core). A spark is
 * open until a plan answers it or it lapses. Nobody is told who else is in, only how many.
 */

private fun lapse(now: Instant): Instant = now.minus(Duration.ofDays(Sparks.LASTS_DAYS))

class SparkStore(private val db: Db, private val clock: Clock) {
    private fun now(): Instant = Instant.now(clock)

    fun list(viewer: UUID): List<Spark> = db.tx { sparks(viewer) }

    fun set(viewer: UUID, hobby: String, on: Boolean): List<Spark> = db.tx {
        if (Hobbies[hobby] == null) throw notFound()
        if (!exists("SELECT 1 FROM profiles WHERE user_id = ?", viewer)) throw conflict("Finish your profile first.", "profile_required")
        if (on) {
            // Saying it again while it's open changes nothing, so the count and its timing stay honest.
            update(
                """INSERT INTO sparks AS s (user_id, hobby, created_at) VALUES (?, ?, ?)
                   ON CONFLICT (user_id, hobby) DO UPDATE SET created_at = excluded.created_at, answered_at = NULL, answered_by = NULL
                   WHERE s.answered_at IS NOT NULL OR s.created_at <= ?""",
                viewer, hobby, now(), lapse(now()),
            )
            noteGroup(viewer, hobby)
        } else {
            update("DELETE FROM sparks WHERE user_id = ? AND hobby = ? AND answered_at IS NULL", viewer, hobby)
        }
        sparks(viewer)
    }

    /** Notes the moment a hobby has enough people in a city, once until it's answered or lapses, to see how many become plans. */
    private fun Tx.noteGroup(user: UUID, hobby: String) {
        val now = now()
        val filled = update(
            """INSERT INTO spark_groups (city, hobby, ready_at)
               SELECT me.city, ?, ? FROM profiles me WHERE me.user_id = ?
                 AND (SELECT count(*) FROM sparks s JOIN profiles p ON p.user_id = s.user_id
                      WHERE s.hobby = ? AND p.city = me.city AND s.answered_at IS NULL AND s.created_at > ?) >= ${Sparks.NEEDED}
                 AND NOT EXISTS (SELECT 1 FROM spark_groups g WHERE g.city = me.city AND g.hobby = ? AND g.answered_at IS NULL AND g.ready_at > ?)""",
            hobby, now, user, hobby, lapse(now), hobby, lapse(now),
        ) > 0
        if (filled) query(
            """SELECT s.user_id FROM sparks s JOIN profiles p ON p.user_id = s.user_id
               WHERE s.hobby = ? AND p.city = (SELECT city FROM profiles WHERE user_id = ?) AND s.answered_at IS NULL AND s.created_at > ? AND s.user_id <> ?""",
            hobby, user, lapse(now), user,
        ) { it.uuid("user_id") }.forEach { tell(it) }
    }

    private fun Tx.sparks(viewer: UUID): List<Spark> {
        val now = now()
        val (city, hobbies, woman) = one("SELECT city, hobbies, gender FROM profiles WHERE user_id = ?", viewer) {
            Triple(it.getString("city"), it.strings("hobbies"), it.getString("gender") == Gender.WOMAN.name)
        } ?: throw conflict("Finish your profile first.", "profile_required")
        // Everyone around lately in the city, less anyone blocked either way.
        val around = """FROM profiles p JOIN users u ON u.id = p.user_id
            WHERE p.city = ? AND u.suspended_at IS NULL AND NOT EXISTS (SELECT 1 FROM blocks b
              WHERE (b.blocker = ? AND b.blocked = p.user_id) OR (b.blocker = p.user_id AND b.blocked = ?))"""
        val people = query(
            "SELECT h, count(*) AS n FROM (SELECT unnest(p.hobbies) AS h $around AND u.last_active > ?) x GROUP BY h",
            city, viewer, viewer, now.minus(Duration.ofDays(30)),
        ) { it.getString("h") to it.getInt("n") }.toMap()
        val locals = query(
            """SELECT s.hobby, count(*) AS n, bool_or(s.user_id = ?) AS mine FROM sparks s
               WHERE s.answered_at IS NULL AND s.created_at > ? AND s.user_id IN (SELECT p.user_id $around) GROUP BY s.hobby""",
            viewer, lapse(now), city, viewer, viewer,
        ) { Sparks.Local(it.getString("hobby"), people[it.getString("hobby")] ?: 0, it.getInt("n"), it.getBoolean("mine")) }
        val asked = locals.map { it.hobby }.toSet()
        val covered = query(
            """SELECT DISTINCT pl.hobby FROM plans pl
               WHERE pl.city = ? AND NOT pl.cancelled AND pl.starts_at > ? AND (pl.audience = 'EVERYONE' OR ?)
                 AND ((SELECT count(*) FROM plan_members m WHERE m.plan_id = pl.id) < pl.capacity
                      OR EXISTS (SELECT 1 FROM plan_members m WHERE m.plan_id = pl.id AND m.user_id = ?))
                 AND NOT EXISTS (SELECT 1 FROM blocks b WHERE (b.blocker = ? AND b.blocked = pl.host_id) OR (b.blocker = pl.host_id AND b.blocked = ?))""",
            city, now, woman, viewer, viewer, viewer,
        ) { it.getString("hobby") }.toSet()
        val quiet = hobbies.filter { it !in asked }.map { Sparks.Local(it, people[it] ?: 0, 0, mine = false) }
        return Sparks.choose(locals + quiet, hobbies, covered)
    }
}

/** A new plan answers the open sparks for its hobby in its city: everyone in is told, and may join. */
internal fun Tx.answerSparks(plan: UUID, hobby: String, city: String, audience: Audience, now: Instant) {
    update(
        """UPDATE sparks s SET answered_at = ?, answered_by = ? FROM profiles p
           WHERE p.user_id = s.user_id AND s.hobby = ? AND p.city = ? AND s.answered_at IS NULL AND s.created_at > ?
             AND (? OR p.gender = 'WOMAN')""",
        now, plan, hobby, city, lapse(now), audience == Audience.EVERYONE,
    )
    query("SELECT user_id FROM sparks WHERE answered_by = ?", plan) { it.uuid("user_id") }.forEach { tell(it) }
    update("UPDATE spark_groups SET answered_at = ?, plan_id = ? WHERE city = ? AND hobby = ? AND answered_at IS NULL AND ready_at > ?", now, plan, city, hobby, lapse(now))
}

/** The plan fell through, so whoever was in for it still is. */
internal fun Tx.reopenSparks(plan: UUID) {
    update("UPDATE sparks SET answered_at = NULL, answered_by = NULL WHERE answered_by = ?", plan)
    update("UPDATE spark_groups SET answered_at = NULL, plan_id = NULL WHERE plan_id = ?", plan)
}

/** Plans posted since [from] for a hobby [viewer] said they're in for, that they could still join. */
internal fun Tx.sparkedSince(viewer: UUID, from: Instant, now: Instant): List<SparkedPlan> = query(
    """SELECT pl.id, pl.title, pl.hobby FROM sparks s JOIN plans pl ON pl.id = s.answered_by
       WHERE s.user_id = ? AND s.answered_at > ? AND NOT pl.cancelled AND pl.starts_at > ? AND pl.host_id <> ?
         AND NOT EXISTS (SELECT 1 FROM plan_members m WHERE m.plan_id = pl.id AND m.user_id = s.user_id)
         AND NOT EXISTS (SELECT 1 FROM blocks b WHERE (b.blocker = s.user_id AND b.blocked = pl.host_id) OR (b.blocker = pl.host_id AND b.blocked = s.user_id))
       ORDER BY s.answered_at""",
    viewer, from, now, viewer,
) { SparkedPlan(it.uuid("id").toString(), it.getString("title"), it.getString("hobby")) }

/** Hobbies [viewer] is in for whose group filled up (its third person came in) since [from], and nobody has hosted. */
internal fun Tx.readySince(viewer: UUID, from: Instant, now: Instant): List<String> = query(
    """WITH open AS (
         SELECT s.hobby, s.user_id, s.created_at, row_number() OVER (PARTITION BY s.hobby ORDER BY s.created_at, s.user_id) AS nth
         FROM sparks s JOIN profiles p ON p.user_id = s.user_id JOIN users u ON u.id = s.user_id
         WHERE s.answered_at IS NULL AND s.created_at > ? AND u.suspended_at IS NULL
           AND p.city = (SELECT city FROM profiles WHERE user_id = ?)
           AND NOT EXISTS (SELECT 1 FROM blocks b WHERE (b.blocker = ? AND b.blocked = s.user_id) OR (b.blocker = s.user_id AND b.blocked = ?)))
       SELECT o.hobby FROM open o WHERE o.nth = ${Sparks.NEEDED} AND o.created_at > ?
         AND EXISTS (SELECT 1 FROM open mine WHERE mine.hobby = o.hobby AND mine.user_id = ?)
       ORDER BY o.created_at""",
    lapse(now), viewer, viewer, viewer, from, viewer,
) { it.getString("hobby") }
