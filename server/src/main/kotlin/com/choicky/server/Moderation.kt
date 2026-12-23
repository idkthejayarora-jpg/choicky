package com.choicky.server

import com.choicky.core.social.Accounts
import com.choicky.core.social.ReportKind
import com.choicky.core.social.SocialLimits
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/*
 * What happens after "Report". A report blocks at once (SocialStore.report) and waits in a queue
 * until a person decides it. Enough separate people reporting someone takes them out of Discover
 * in the meantime. Only a report someone upheld costs credit.
 */

/** A line of the conversation the reporter chose to send with their report. */
@Serializable
data class ReportedLine(val from: String, val body: String, val at: String)

internal val reportedLines = ListSerializer(ReportedLine.serializer())

enum class Verdict { DISMISS, UPHOLD, SUSPEND }

object Hold {
    /** Separate people's open reports add up to this before someone is held. */
    const val AT = 3.0
    val WINDOW: Duration = Duration.ofDays(30)

    /**
     * What one person's report weighs. Someone who matched with them or was on a plan with them
     * counts fully; a stranger who only saw a card counts a third, so a few accounts made for the
     * purpose can't take someone down. A possible minor is held on one report from someone who
     * dealt with them, because waiting is the worse mistake.
     */
    fun weight(kind: ReportKind, met: Boolean): Double = when {
        kind == ReportKind.UNDERAGE -> if (met) AT else AT / 2
        met -> 1.0
        else -> 1.0 / 3
    }
}

/** After a report: holds the person out of Discover once enough separate people have reported them. */
internal fun Tx.holdIfNeeded(reported: UUID, now: Instant) {
    val heaviest = query(
        "SELECT reporter, kind, met FROM reports WHERE reported = ? AND status = 'OPEN' AND created_at > ? AND reporter IS NOT NULL",
        reported, now.minus(Hold.WINDOW),
    ) { r ->
        val kind = ReportKind.entries.firstOrNull { it.name == r.getString("kind") } ?: ReportKind.OTHER
        r.uuid("reporter") to Hold.weight(kind, r.getBoolean("met"))
    }.groupBy({ it.first }, { it.second }).values.sumOf { it.max() }
    // A hair under, so three thirds and the like still reach it.
    if (heaviest >= Hold.AT - 1e-9) update("UPDATE users SET held_at = ? WHERE id = ? AND held_at IS NULL", now, reported)
}

class ModerationStore(private val db: Db, private val clock: Clock, private val json: Json) {
    private fun now(): Instant = Instant.now(clock)

    /** Decides a report, and with it every other open report about the same person when they're suspended. */
    fun decide(reportId: Long, verdict: Verdict, note: String) = db.tx {
        val (reported, reporter, met) = one("SELECT reported, reporter, met FROM reports WHERE id = ? FOR UPDATE", reportId) {
            Triple(it.getObject("reported", UUID::class.java), it.getObject("reporter", UUID::class.java), it.getBoolean("met"))
        } ?: throw notFound()
        val status = if (verdict == Verdict.DISMISS) "DISMISSED" else "UPHELD"
        update("UPDATE reports SET status = ?, resolved_at = ?, note = ? WHERE id = ?", status, now(), note.trim().take(SocialLimits.REPORT_MAX).ifEmpty { null }, reportId)
        if (reported == null) return@tx
        if (verdict != Verdict.DISMISS && met) credit(reported, CreditKind.REPORTED, "by:${reporter ?: "report-$reportId"}", now())
        when (verdict) {
            Verdict.SUSPEND -> {
                update("UPDATE reports SET status = 'UPHELD', resolved_at = ? WHERE reported = ? AND status = 'OPEN'", now(), reported)
                suspend(reported, note)
            }
            // Someone has looked: the hold stays only if what's still open would hold them on its own.
            else -> {
                update("UPDATE users SET held_at = NULL WHERE id = ?", reported)
                holdIfNeeded(reported, now())
            }
        }
    }

    /**
     * Out, everywhere, at once: signed out, unable to sign in, gone from Discover, chats and
     * photos, off every plan that hasn't started, and their own plans cancelled so the people
     * going are told. The account stays, so the email can't simply sign up again.
     */
    fun suspend(user: UUID, reason: String) = db.tx {
        if (!exists("SELECT 1 FROM users WHERE id = ?", user)) throw notFound()
        suspend(user, reason)
    }

    private fun Tx.suspend(user: UUID, reason: String) {
        update("UPDATE users SET suspended_at = ?, suspended_for = ?, held_at = NULL WHERE id = ?", now(), reason.trim().take(SocialLimits.REPORT_MAX).ifEmpty { null }, user)
        update("DELETE FROM sessions WHERE user_id = ?", user)
        update("DELETE FROM email_codes WHERE user_id = ?", user)
        update("DELETE FROM sparks WHERE user_id = ?", user)
        update("DELETE FROM plan_members m USING plans pl WHERE pl.id = m.plan_id AND m.user_id = ? AND pl.host_id <> ? AND pl.starts_at > ?", user, user, now())
        update("DELETE FROM plan_requests WHERE user_id = ? AND status = 'ASKED'", user)
        query("SELECT DISTINCT m.user_id FROM plan_members m JOIN plans pl ON pl.id = m.plan_id WHERE pl.host_id = ? AND m.user_id <> ? AND pl.starts_at > ? AND NOT pl.cancelled", user, user, now()) { it.uuid("user_id") }
            .forEach { tell(it) }
        update("UPDATE plans SET cancelled = true, cancelled_at = ? WHERE host_id = ? AND starts_at > ? AND NOT cancelled", now(), user, now())
    }

    /** Lets someone back in: ends a suspension or a hold. They sign in again; cancelled plans stay cancelled. */
    fun reinstate(user: UUID) = db.tx {
        if (update("UPDATE users SET suspended_at = NULL, suspended_for = NULL, held_at = NULL WHERE id = ?", user) == 0) throw notFound()
    }

    /** The conversation sent with a report, if the reporter chose to. */
    fun chat(reportId: Long): List<ReportedLine> = db.tx {
        (one("SELECT chat FROM reports WHERE id = ?", reportId) { r -> r.getString("chat")?.let { json.decodeFromString(reportedLines, it) } ?: emptyList() })
            ?: throw notFound()
    }
}

/** Before an account is deleted: if it was suspended, its address stays out, kept only as a hash. */
internal fun Tx.keepBan(user: UUID, now: Instant) {
    val email = one("SELECT email FROM users WHERE id = ? AND suspended_at IS NOT NULL", user) { it.getString("email") ?: "" } ?: return
    if (email.isNotEmpty()) update("INSERT INTO banned_emails (email_hash, at) VALUES (?, ?) ON CONFLICT DO NOTHING", AuthService.hash(Accounts.normalizeEmail(email)), now)
}

internal fun suspended() = forbidden("This account is suspended. If you think that's a mistake, write to us: Contact and grievances, on the Choicky website.", "suspended")
