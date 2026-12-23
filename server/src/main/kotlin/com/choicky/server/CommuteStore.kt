package com.choicky.server

import com.choicky.core.social.Commute
import com.choicky.core.social.CommuteInput
import com.choicky.core.social.CommuteNews
import com.choicky.core.social.Commutes
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID

/**
 * Who takes the same train (see [Commutes]). What's kept is a line, a direction and a half
 * hour: never a station, because those are where someone lives and works. What anyone sees is
 * how many, never who. Meeting starts with a chore, which has its own rules about saying yes.
 */
class CommuteStore(private val db: Db, private val clock: Clock) {
    private fun now(): Instant = Instant.now(clock)

    fun list(viewer: UUID): List<Commute> = db.tx { commutes(viewer) }

    fun set(viewer: UUID, input: CommuteInput): List<Commute> = db.tx {
        val city = one("SELECT city FROM profiles WHERE user_id = ?", viewer) { it.getString(1) } ?: throw conflict("Finish your profile first.", "profile_required")
        Commutes.problem(input, city)?.let { throw badRequest(it, "invalid_commute") }
        if (!input.on) {
            update("DELETE FROM commutes WHERE user_id = ? AND line = ? AND towards = ? AND slot = ?", viewer, input.line, input.towards, input.slot)
            return@tx commutes(viewer)
        }
        // Locked, so two taps at once can't both be the last one allowed.
        one("SELECT 1 FROM users WHERE id = ? FOR UPDATE", viewer) { 1 }
        update("DELETE FROM commutes WHERE user_id = ? AND created_at <= ?", viewer, lapsed(now()))
        val others = one(
            "SELECT count(*) FROM commutes WHERE user_id = ? AND NOT (line = ? AND towards = ? AND slot = ?)", viewer, input.line, input.towards, input.slot,
        ) { it.getInt(1) } ?: 0
        if (others >= Commutes.MAX) throw conflict("That's ${Commutes.MAX} trains already. Take one off first.", "too_many_commutes")
        val added = update("INSERT INTO commutes (user_id, line, towards, slot, created_at) VALUES (?, ?, ?, ?, ?) ON CONFLICT DO NOTHING", viewer, input.line, input.towards, input.slot, now()) > 0
        // The one who makes it enough: everyone else on that train is told.
        if (added) {
            val on = query("SELECT c.user_id FROM commutes c JOIN users u ON u.id = c.user_id AND u.suspended_at IS NULL WHERE c.line = ? AND c.towards = ? AND c.slot = ? AND c.created_at > ?", input.line, input.towards, input.slot, lapsed(now())) { it.uuid("user_id") }
            if (on.size == Commutes.NEEDED) (on - viewer).forEach { tell(it) }
        }
        commutes(viewer)
    }

    /** Yours first, then a few busy ones you might be on. */
    private fun Tx.commutes(viewer: UUID): List<Commute> = query(
        """SELECT c.line, c.towards, c.slot, count(*) AS n, bool_or(c.user_id = ?) AS mine FROM commutes c JOIN users u ON u.id = c.user_id
           JOIN profiles p ON p.user_id = c.user_id AND p.city = (SELECT city FROM profiles WHERE user_id = ?)
           WHERE c.created_at > ? AND u.suspended_at IS NULL AND $UNBLOCKED
           GROUP BY c.line, c.towards, c.slot ORDER BY mine DESC, n DESC, c.slot, c.line LIMIT 50""",
        viewer, viewer, lapsed(now()), viewer, viewer,
    ) { Commute(it.getString("line"), it.getInt("towards"), it.getInt("slot"), it.getInt("n"), it.getBoolean("mine")) }
        .let { all -> all.filter { it.mine } + all.filter { !it.mine && it.people >= Commutes.NEEDED }.take(3) }
}

private fun lapsed(now: Instant): Instant = now.minus(Duration.ofDays(Commutes.LASTS_DAYS))

private const val UNBLOCKED = "NOT EXISTS (SELECT 1 FROM blocks b WHERE (b.blocker = ? AND b.blocked = c.user_id) OR (b.blocker = c.user_id AND b.blocked = ?))"

/** Trains of [viewer]'s that reached enough people since [from]. */
internal fun Tx.commuteNews(viewer: UUID, from: Instant, now: Instant): List<CommuteNews> = query(
    """WITH riding AS (
         SELECT c.*, row_number() OVER (PARTITION BY c.line, c.towards, c.slot ORDER BY c.created_at, c.user_id) AS nth
         FROM commutes c JOIN users u ON u.id = c.user_id AND u.suspended_at IS NULL WHERE c.created_at > ? AND $UNBLOCKED)
       SELECT r.line, r.towards, r.slot FROM riding r JOIN riding t ON t.line = r.line AND t.towards = r.towards AND t.slot = r.slot AND t.nth = ${Commutes.NEEDED}
       WHERE r.user_id = ? AND t.created_at > ? AND t.user_id <> r.user_id""",
    lapsed(now), viewer, viewer, viewer, from,
) { CommuteNews(it.getString("line"), it.getInt("towards"), it.getInt("slot")) }
