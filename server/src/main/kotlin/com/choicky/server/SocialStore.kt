package com.choicky.server

import com.choicky.core.social.Answer
import com.choicky.core.social.Gender
import com.choicky.core.social.IncomingLike
import com.choicky.core.social.Intent
import com.choicky.core.social.LikeInput
import com.choicky.core.social.LikeReply
import com.choicky.core.social.LikeTarget
import com.choicky.core.social.MatchSummary
import com.choicky.core.social.Matching
import com.choicky.core.social.Me
import com.choicky.core.social.Message
import com.choicky.core.social.Picks
import com.choicky.core.social.ProfileInput
import com.choicky.core.social.PublicProfile
import com.choicky.core.social.Seeker
import com.choicky.core.social.SocialLimits
import com.choicky.core.social.ageOn
import com.choicky.core.social.problems
import java.sql.ResultSet
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** A block in either direction hides two people from each other everywhere. */
private const val NOT_BLOCKED = """NOT EXISTS (SELECT 1 FROM blocks b
    WHERE (b.blocker = ? AND b.blocked = p.user_id) OR (b.blocker = p.user_id AND b.blocked = ?))"""

private val answersJson = ListSerializer(Answer.serializer())

/** A stored profile, with what matching needs. */
private data class Row(
    val id: UUID,
    val input: ProfileInput,
    val lastActive: Instant,
)

class SocialStore(private val db: Db, private val clock: Clock, private val zone: ZoneId, private val json: Json) {
    private fun now(): Instant = Instant.now(clock)
    private fun today(): LocalDate = LocalDate.now(clock.withZone(zone))
    private fun startOfToday(): Instant = today().atStartOfDay(zone).toInstant()

    // ---- profiles ----

    fun me(user: UUID, phone: String? = null): Me = db.tx {
        val p = profileRow(user)
        val ph = phone ?: one("SELECT phone FROM users WHERE id = ?", user) { it.getString(1) } ?: throw notFound()
        Me(user.toString(), ph, p?.let { publicOf(it, viewer = null) }, p?.input, likesLeft(user))
    }

    fun saveProfile(user: UUID, raw: ProfileInput): Me {
        val input = raw.copy(
            name = raw.name.trim(),
            hobbies = raw.hobbies.distinct(),
            answers = raw.answers.map { it.copy(text = it.text.trim()) },
            // Data minimisation: gender is stored only when dating is on the table.
            gender = if (raw.intent.dating) raw.gender else null,
            interestedIn = if (raw.intent.dating) raw.interestedIn.distinct() else emptyList(),
            rank = raw.rank?.take(2),
            paths = raw.paths.take(20).map { it.take(40) },
        )
        input.problems(today()).firstOrNull()?.let { throw badRequest(it, "invalid_profile") }
        db.tx {
            update(
                """INSERT INTO profiles (user_id, name, birth_date, city, intent, gender, interested_in, hobbies, answers, rank, paths, updated_at)
                   VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?)
                   ON CONFLICT (user_id) DO UPDATE SET name = excluded.name, birth_date = excluded.birth_date,
                     city = excluded.city, intent = excluded.intent, gender = excluded.gender,
                     interested_in = excluded.interested_in, hobbies = excluded.hobbies, answers = excluded.answers,
                     rank = excluded.rank, paths = excluded.paths, updated_at = excluded.updated_at""",
                user, input.name, LocalDate.parse(input.birthDate), input.city, input.intent, input.gender,
                input.interestedIn, input.hobbies, json.encodeToString(answersJson, input.answers), input.rank,
                input.paths, now(),
            )
        }
        return me(user)
    }

    fun profile(viewer: UUID, id: UUID): PublicProfile = db.tx {
        val me = profileRow(viewer) ?: throw profileRequired()
        val p = visibleRow(viewer, id) ?: throw notFound()
        publicOf(p, me)
    }

    // ---- people: daily picks ----

    fun picks(viewer: UUID): Picks = db.tx {
        val me = profileRow(viewer) ?: throw profileRequired()
        val day = today()
        var ids = query("SELECT pick_id FROM picks WHERE user_id = ? AND day = ? ORDER BY position", viewer, day) { it.uuid("pick_id") }
        if (ids.isEmpty()) {
            ids = choosePicks(me)
            ids.forEachIndexed { i, id ->
                update("INSERT INTO picks (user_id, day, pick_id, position) VALUES (?, ?, ?, ?) ON CONFLICT DO NOTHING", viewer, day, id, i)
            }
        }
        // Today's picks stay fixed, but anyone you've acted on, or who blocked you, drops out.
        val shown = ids.mapNotNull { id ->
            val acted = exists(
                """SELECT 1 FROM passes WHERE from_id = ? AND to_id = ?
                   UNION ALL SELECT 1 FROM likes WHERE from_id = ? AND to_id = ?""",
                viewer, id, viewer, id,
            )
            if (acted) null else visibleRow(viewer, id)?.let { publicOf(it, me) }
        }
        Picks(shown, likesLeft(viewer))
    }

    private fun Tx.choosePicks(me: Row): List<UUID> {
        val viewer = me.id
        val weekAgo = now().minus(Duration.ofDays(7))
        val candidates = query(
            """SELECT p.*, u.last_active FROM profiles p JOIN users u ON u.id = p.user_id
               WHERE p.city = ? AND p.user_id <> ? AND $NOT_BLOCKED
                 AND NOT EXISTS (SELECT 1 FROM passes WHERE from_id = ? AND to_id = p.user_id)
                 AND NOT EXISTS (SELECT 1 FROM likes WHERE from_id = ? AND to_id = p.user_id)
                 AND NOT EXISTS (SELECT 1 FROM matches m WHERE (m.a = ? AND m.b = p.user_id) OR (m.b = ? AND m.a = p.user_id))
                 AND NOT EXISTS (SELECT 1 FROM picks k WHERE k.user_id = ? AND k.pick_id = p.user_id AND k.day > ?)
               ORDER BY u.last_active DESC
               LIMIT 1000""",
            me.input.city, viewer, viewer, viewer, viewer, viewer, viewer, viewer, viewer, today().minusDays(7),
        ) { rowOf(it) }
        val planMates = planMates(viewer)
        val mine = me.input.hobbies.toSet()
        return candidates
            .filter { Matching.compatible(seeker(me.input), seeker(it.input)) }
            .map { c ->
                val score = Matching.score(
                    sharedHobbies = c.input.hobbies.count { it in mine },
                    sharedPlan = c.id in planMates,
                    activeThisWeek = c.lastActive.isAfter(weekAgo),
                )
                c to score
            }
            .sortedWith(compareByDescending<Pair<Row, Int>> { it.second }.thenByDescending { it.first.lastActive })
            .take(SocialLimits.DAILY_PICKS)
            .map { it.first.id }
    }

    // ---- likes and matches ----

    fun like(viewer: UUID, input: LikeInput): LikeReply = db.tx {
        val to = parseId(input.to)
        if (to == viewer) throw badRequest("You can't like yourself.")
        val me = profileRow(viewer) ?: throw profileRequired()
        val them = visibleRow(viewer, to) ?: throw notFound()
        if (!LikeTarget.valid(input.target, publicOf(them, me))) throw badRequest("Like something on their profile.", "bad_target")
        if (!Matching.compatible(seeker(me.input), seeker(them.input))) throw forbidden("You can't like this profile.", "not_eligible")
        val eligible = exists("SELECT 1 FROM picks WHERE user_id = ? AND pick_id = ?", viewer, to) ||
            exists("SELECT 1 FROM likes WHERE from_id = ? AND to_id = ?", to, viewer) ||
            to in planMates(viewer)
        if (!eligible) throw forbidden("You can like people from your picks, people who liked you, or people from your plans.", "not_eligible")
        if (exists("SELECT 1 FROM likes WHERE from_id = ? AND to_id = ?", viewer, to)) throw conflict("You already liked them.", "already_liked")
        val left = likesLeft(viewer)
        if (left <= 0) throw tooMany("That's today's ${SocialLimits.DAILY_LIKES} likes. More tomorrow.", "daily_limit")
        val comment = input.comment?.trim()?.ifEmpty { null }
        if (comment != null && comment.length > SocialLimits.COMMENT_MAX) {
            throw badRequest("Keep comments under ${SocialLimits.COMMENT_MAX} characters.")
        }
        update(
            "INSERT INTO likes (from_id, to_id, target, comment, created_at) VALUES (?, ?, ?, ?, ?)",
            viewer, to, input.target, comment, now(),
        )
        update("DELETE FROM passes WHERE from_id = ? AND to_id = ?", viewer, to)
        val mutual = exists("SELECT 1 FROM likes WHERE from_id = ? AND to_id = ?", to, viewer)
        val matchId = if (mutual) createMatch(viewer, to) else null
        LikeReply(matchId?.toString(), left - 1)
    }

    private fun Tx.createMatch(x: UUID, y: UUID): UUID {
        // Postgres orders uuids bytewise, which matches their lowercase hex strings.
        val (a, b) = if (x.toString() < y.toString()) x to y else y to x
        update("INSERT INTO matches (a, b, created_at) VALUES (?, ?, ?) ON CONFLICT (a, b) DO NOTHING", a, b, now())
        return one("SELECT id FROM matches WHERE a = ? AND b = ?", a, b) { it.uuid("id") }!!
    }

    fun pass(viewer: UUID, id: UUID) = db.tx {
        if (id == viewer) throw badRequest("You can't pass on yourself.")
        update("INSERT INTO passes (from_id, to_id) VALUES (?, ?) ON CONFLICT DO NOTHING", viewer, id)
    }

    fun incoming(viewer: UUID): List<IncomingLike> = db.tx {
        val me = profileRow(viewer) ?: throw profileRequired()
        query(
            """SELECT l.from_id, l.target, l.comment, l.created_at FROM likes l
               WHERE l.to_id = ?
                 AND NOT EXISTS (SELECT 1 FROM likes r WHERE r.from_id = ? AND r.to_id = l.from_id)
                 AND NOT EXISTS (SELECT 1 FROM passes s WHERE s.from_id = ? AND s.to_id = l.from_id)
               ORDER BY l.created_at DESC LIMIT 100""",
            viewer, viewer, viewer,
        ) { Triple(it.uuid("from_id"), it.getString("target") to it.getString("comment"), it.instant("created_at")) }
            .mapNotNull { (from, tc, at) ->
                visibleRow(viewer, from)?.let { IncomingLike(publicOf(it, me), tc.first, tc.second, at.toString()) }
            }
    }

    fun matches(viewer: UUID): List<MatchSummary> = db.tx {
        val me = profileRow(viewer) ?: throw profileRequired()
        query(
            """SELECT m.id, CASE WHEN m.a = ? THEN m.b ELSE m.a END AS other, m.created_at
               FROM matches m WHERE m.a = ? OR m.b = ?
               ORDER BY coalesce((SELECT max(created_at) FROM messages x WHERE x.match_id = m.id), m.created_at) DESC""",
            viewer, viewer, viewer,
        ) { Triple(it.uuid("id"), it.uuid("other"), it.instant("created_at")) }
            .mapNotNull { (id, other, created) ->
                val p = visibleRow(viewer, other) ?: return@mapNotNull null
                val last = one(
                    "SELECT id, sender, body, created_at FROM messages WHERE match_id = ? ORDER BY id DESC LIMIT 1", id,
                ) { messageOf(it) }
                MatchSummary(id.toString(), publicOf(p, me), last, created.toString())
            }
    }

    fun unmatch(viewer: UUID, matchId: UUID) = db.tx {
        val other = matchOther(viewer, matchId)
        update("DELETE FROM matches WHERE id = ?", matchId)
        // Unmatching is a pass: they won't come back as a pick or an incoming like.
        update("INSERT INTO passes (from_id, to_id) VALUES (?, ?) ON CONFLICT DO NOTHING", viewer, other)
    }

    // ---- messages ----

    fun messages(viewer: UUID, matchId: UUID, after: Long): List<Message> = db.tx {
        val other = matchOther(viewer, matchId)
        if (blockedEitherWay(viewer, other)) throw notFound()
        query(
            "SELECT id, sender, body, created_at FROM messages WHERE match_id = ? AND id > ? ORDER BY id LIMIT 200",
            matchId, after,
        ) { messageOf(it) }
    }

    fun send(viewer: UUID, matchId: UUID, raw: String): Message = db.tx {
        val other = matchOther(viewer, matchId)
        if (blockedEitherWay(viewer, other)) throw notFound()
        val body = raw.trim()
        if (body.isEmpty()) throw badRequest("Write something first.")
        if (body.length > SocialLimits.MESSAGE_MAX) throw badRequest("Keep messages under ${SocialLimits.MESSAGE_MAX} characters.")
        one(
            "INSERT INTO messages (match_id, sender, body, created_at) VALUES (?, ?, ?, ?) RETURNING id, sender, body, created_at",
            matchId, viewer, body, now(),
        ) { messageOf(it) }!!
    }

    // ---- safety ----

    fun block(viewer: UUID, other: UUID) = db.tx {
        if (other == viewer) throw badRequest("You can't block yourself.")
        if (!exists("SELECT 1 FROM users WHERE id = ?", other)) throw notFound()
        update("INSERT INTO blocks (blocker, blocked) VALUES (?, ?) ON CONFLICT DO NOTHING", viewer, other)
        update("DELETE FROM matches WHERE (a = ? AND b = ?) OR (a = ? AND b = ?)", viewer, other, other, viewer)
    }

    /** Reporting always blocks too, so the reporter never has to see them again while the report waits. */
    fun report(viewer: UUID, other: UUID, reason: String) {
        val r = reason.trim()
        if (r.isEmpty() || r.length > SocialLimits.REPORT_MAX) throw badRequest("Say briefly what happened (up to ${SocialLimits.REPORT_MAX} characters).")
        block(viewer, other)
        db.tx { update("INSERT INTO reports (reporter, reported, reason) VALUES (?, ?, ?)", viewer, other, r) }
    }

    /** Deletes the account and everything attached to it (sessions, profile, likes, matches, messages, plans). */
    /**
     * Deletes the user and, by cascade, everything that references them. Sign-in
     * codes are keyed by phone number rather than user, so they go explicitly:
     * afterwards the server holds no trace of the number.
     */
    fun deleteAccount(viewer: UUID) = db.tx {
        update("DELETE FROM otps WHERE phone = (SELECT phone FROM users WHERE id = ?)", viewer)
        update("DELETE FROM users WHERE id = ?", viewer)
    }

    // ---- helpers ----

    private fun profileRequired() = conflict("Set up your social profile first.", "profile_required")

    private fun parseId(s: String): UUID = runCatching { UUID.fromString(s) }.getOrElse { throw notFound() }

    private fun Tx.likesLeft(user: UUID): Int {
        val used = one("SELECT count(*) FROM likes WHERE from_id = ? AND created_at >= ?", user, startOfToday()) { it.getInt(1) } ?: 0
        return (SocialLimits.DAILY_LIKES - used).coerceAtLeast(0)
    }

    private fun Tx.profileRow(user: UUID): Row? = one(
        "SELECT p.*, u.last_active FROM profiles p JOIN users u ON u.id = p.user_id WHERE p.user_id = ?", user,
    ) { rowOf(it) }

    /** Their profile, unless either of you blocked the other or they have none. */
    private fun Tx.visibleRow(viewer: UUID, id: UUID): Row? = one(
        "SELECT p.*, u.last_active FROM profiles p JOIN users u ON u.id = p.user_id WHERE p.user_id = ? AND $NOT_BLOCKED",
        id, viewer, viewer,
    ) { rowOf(it) }

    private fun Tx.blockedEitherWay(x: UUID, y: UUID): Boolean =
        exists("SELECT 1 FROM blocks WHERE (blocker = ? AND blocked = ?) OR (blocker = ? AND blocked = ?)", x, y, y, x)

    private fun Tx.matchOther(viewer: UUID, matchId: UUID): UUID = one(
        "SELECT CASE WHEN a = ? THEN b ELSE a END AS other FROM matches WHERE id = ? AND (a = ? OR b = ?)",
        viewer, matchId, viewer, viewer,
    ) { it.uuid("other") } ?: throw notFound()

    /** Everyone who has been on a plan with [user] (host or attendee). */
    fun Tx.planMates(user: UUID): Set<UUID> = query(
        """SELECT DISTINCT o.user_id FROM plan_members mine
           JOIN plan_members o ON o.plan_id = mine.plan_id AND o.user_id <> mine.user_id
           WHERE mine.user_id = ?""",
        user,
    ) { it.uuid("user_id") }.toSet()

    private fun Tx.metAt(viewer: UUID, other: UUID): String? = one(
        """SELECT pl.title FROM plans pl
           JOIN plan_members a ON a.plan_id = pl.id AND a.user_id = ?
           JOIN plan_members b ON b.plan_id = pl.id AND b.user_id = ?
           WHERE NOT pl.cancelled ORDER BY pl.starts_at DESC LIMIT 1""",
        viewer, other,
    ) { it.getString(1) }

    private fun Tx.publicOf(r: Row, viewer: Row?): PublicProfile {
        val i = r.input
        val shared = viewer?.let { v -> i.hobbies.filter { it in v.input.hobbies } } ?: emptyList()
        return PublicProfile(
            id = r.id.toString(),
            name = i.name,
            age = ageOn(LocalDate.parse(i.birthDate), today()),
            city = i.city,
            intent = i.intent,
            gender = i.gender,
            hobbies = i.hobbies,
            answers = i.answers,
            rank = i.rank,
            paths = i.paths,
            sharedHobbies = shared,
            metAt = viewer?.let { metAt(it.id, r.id) },
        )
    }

    private fun rowOf(rs: ResultSet) = Row(
        id = rs.uuid("user_id"),
        input = ProfileInput(
            name = rs.getString("name"),
            birthDate = rs.getObject("birth_date", LocalDate::class.java).toString(),
            city = rs.getString("city"),
            intent = Intent.valueOf(rs.getString("intent")),
            gender = rs.getString("gender")?.let { Gender.valueOf(it) },
            interestedIn = rs.strings("interested_in").map { Gender.valueOf(it) },
            hobbies = rs.strings("hobbies"),
            answers = json.decodeFromString(answersJson, rs.getString("answers")),
            rank = rs.getString("rank"),
            paths = rs.strings("paths"),
        ),
        lastActive = rs.instant("last_active"),
    )

    private fun messageOf(rs: ResultSet) = Message(
        id = rs.getLong("id"),
        from = rs.uuid("sender").toString(),
        body = rs.getString("body"),
        at = rs.instant("created_at").toString(),
    )

    private fun seeker(i: ProfileInput) = Seeker(i.intent, i.gender, i.interestedIn.toSet())
}
