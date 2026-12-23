package com.choicky.server

import com.choicky.core.social.PlanInvite
import com.choicky.core.social.PlanChangeKind
import com.choicky.core.social.PlanChange
import com.choicky.core.social.NewMessages
import com.choicky.core.social.NewMatch
import com.choicky.core.social.Updates
import com.choicky.core.social.Worlds
import com.choicky.core.social.Answer
import com.choicky.core.social.Cities
import com.choicky.core.social.Credit
import com.choicky.core.social.Deck
import com.choicky.core.social.Discovery
import com.choicky.core.social.Filters
import com.choicky.core.social.Gender
import com.choicky.core.social.Geo
import com.choicky.core.social.LookingFor
import com.choicky.core.social.MatchSummary
import com.choicky.core.social.Me
import com.choicky.core.social.Message
import com.choicky.core.social.NewPlanMessages
import com.choicky.core.social.PairFacts
import com.choicky.core.social.Passport
import com.choicky.core.social.Person
import com.choicky.core.social.ProfileInput
import com.choicky.core.social.PublicProfile
import com.choicky.core.social.Religion
import com.choicky.core.social.ReportInput
import com.choicky.core.social.ReportKind
import com.choicky.core.social.SocialLimits
import com.choicky.core.social.Stamp
import com.choicky.core.social.SwipeInput
import com.choicky.core.social.SwipeReply
import com.choicky.core.social.Tie
import com.choicky.core.social.ageOn
import com.choicky.core.social.problems
import com.choicky.core.social.readyForDiscover
import com.choicky.core.social.startingAt
import java.sql.ResultSet
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** A block in either direction hides two people from each other everywhere. */
private const val NOT_BLOCKED = """NOT EXISTS (SELECT 1 FROM blocks b
    WHERE (b.blocker = ? AND b.blocked = p.user_id) OR (b.blocker = p.user_id AND b.blocked = ?))"""

private const val PROFILE_COLUMNS = "p.*, u.last_active, u.created_at AS joined_at, u.filters AS user_filters"

/** A message with the plan it invites to, if any. */
private const val MESSAGE_SELECT = """SELECT msg.id, msg.sender, msg.body, msg.created_at, msg.plan_id,
    pl.hobby AS plan_hobby, pl.title AS plan_title, pl.starts_at AS plan_starts, pl.area AS plan_area, pl.cancelled AS plan_cancelled
    FROM messages msg LEFT JOIN plans pl ON pl.id = msg.plan_id"""

private val answersJson = ListSerializer(Answer.serializer())

/**
 * A stored profile. Gender is null only on accounts from before photos and swiping (they set up
 * again). Looking-for is null until someone sets up Discover; a profile without it can use Plans.
 */
private data class Row(
    val id: UUID,
    val name: String,
    val birthDate: LocalDate,
    val gender: Gender?,
    val lookingFor: LookingFor?,
    val religion: Religion?,
    val city: String,
    val lat: Double?,
    val lng: Double?,
    /** Areas they're usually around, by id. */
    val haunts: List<String>,
    val hobbies: List<String>,
    val answers: List<Answer>,
    val filters: Filters?,
    val lastActive: Instant,
    val joined: Instant,
) {
    val complete: Boolean get() = gender != null

    /** Where to measure from: where the phone was, else the first area they said they're around. */
    val at: Pair<Double, Double>? get() = if (lat != null && lng != null) lat to lng else haunts.firstNotNullOfOrNull { Worlds.area(it) }?.let { it.lat to it.lng }
}

/** Everywhere [user] is usually around, to say how far a plan is: their areas, and where their phone was. */
internal fun Tx.whereabouts(user: UUID): List<Pair<Double, Double>> = one("SELECT lat, lng, haunts FROM profiles WHERE user_id = ?", user) { r ->
    val lat = r.getDouble("lat").takeUnless { r.wasNull() }
    val lng = r.getDouble("lng").takeUnless { r.wasNull() }
    r.strings("haunts").mapNotNull { Worlds.area(it) }.map { it.lat to it.lng } + if (lat != null && lng != null) listOf(lat to lng) else emptyList()
}.orEmpty()

/** The shortest way from any of these to a place, in km; null when either end isn't known. */
internal fun List<Pair<Double, Double>>.nearest(lat: Double?, lng: Double?): Double? =
    if (lat == null || lng == null) null else minOfOrNull { (a, b) -> Geo.km(a, b, lat, lng) }

class SocialStore(
    private val db: Db,
    private val clock: Clock,
    private val zone: ZoneId,
    private val json: Json,
    /** Whether the server can send email; without it nobody can be asked to confirm an address. */
    private val mail: Boolean = false,
    /** Cities taking new people. */
    private val openCities: Set<String> = Cities.open.map { it.id }.toSet(),
) {
    private fun now(): Instant = Instant.now(clock)
    private fun today(): LocalDate = LocalDate.now(clock.withZone(zone))
    private fun startOfToday(): Instant = today().atStartOfDay(zone).toInstant()

    // ---- me, profile, filters, location ----

    fun me(user: UUID): Me = db.tx {
        val (email, storedFilters, verified) = one("SELECT email, filters, email_verified_at FROM users WHERE id = ?", user) {
            Triple(it.getString("email") ?: "", it.getString("filters"), it.getObject("email_verified_at") != null)
        } ?: throw notFound()
        val p = profileRow(user)?.takeIf { it.complete }
        val filters = storedFilters?.let { json.decodeFromString(Filters.serializer(), it) }
            ?: p?.let { defaultFilters(it) } ?: Filters()
        val photos = ids(user)
        Me(
            userId = user.toString(),
            email = email,
            profile = p?.let { publicOf(it, viewer = null, photos) },
            input = p?.let { inputOf(it) },
            photos = photos,
            filters = filters,
            located = p?.lat != null,
            likesLeft = likesLeft(user),
            openCities = Cities.all.map { it.id }.filter { it in openCities },
            waitingFor = one("SELECT city FROM waitlist WHERE user_id = ?", user) { it.getString(1) },
            emailVerified = verified || !mail,
        )
    }

    /** What [user] has done off the phone: only plans that others who were there confirmed. */
    fun passport(user: UUID): Passport = db.tx {
        val stamps = query(
            """SELECT pl.hobby, count(*) AS n, max(pl.starts_at) AS last FROM plan_attendance a JOIN plans pl ON pl.id = a.plan_id
               WHERE a.user_id = ? AND pl.kind = 'PLAN' GROUP BY pl.hobby ORDER BY max(pl.starts_at) DESC""",
            user,
        ) { Stamp(it.getString("hobby"), it.getInt("n"), it.instant("last").atZone(zone).toLocalDate().toString()) }
        Passport(
            plans = stamps.sumOf { it.times },
            hosted = one("SELECT count(*) FROM plan_attendance a JOIN plans pl ON pl.id = a.plan_id WHERE a.user_id = ? AND pl.host_id = ? AND pl.kind = 'PLAN'", user, user) { it.getInt(1) } ?: 0,
            chores = one("SELECT count(*) FROM plan_attendance a JOIN plans pl ON pl.id = a.plan_id WHERE a.user_id = ? AND pl.kind = 'CHORE'", user) { it.getInt(1) } ?: 0,
            people = one(
                "SELECT count(DISTINCT b.user_id) FROM plan_attendance a JOIN plan_attendance b ON b.plan_id = a.plan_id AND b.user_id <> a.user_id WHERE a.user_id = ?", user,
            ) { it.getInt(1) } ?: 0,
            stamps = stamps,
        )
    }

    fun saveProfile(user: UUID, raw: ProfileInput): Me {
        val input = raw.copy(
            name = raw.name.trim(),
            hobbies = raw.hobbies.distinct(),
            answers = raw.answers.map { it.copy(text = it.text.trim()) },
        )
        input.problems(today()).firstOrNull()?.let { throw badRequest(it, "invalid_profile") }
        db.tx {
            // Photos are only needed for Discover, which checks them itself; a profile for Plans needs none.
            // Setting up Discover (choosing what you're looking for) does need them, so the deck never shows a gap.
            val photos = one("SELECT count(*) FROM photos WHERE user_id = ?", user) { it.getInt(1) } ?: 0
            if (input.lookingFor != null && photos < SocialLimits.PHOTOS_MIN) {
                throw badRequest("Add at least ${SocialLimits.PHOTOS_MIN} photos.", "too_few_photos")
            }
            // Given once. Changing it would be a way round the age rule, and round everyone's age filters.
            val born = one("SELECT birth_date FROM profiles WHERE user_id = ?", user) { it.getObject(1, LocalDate::class.java) }
            if (born != null && born != LocalDate.parse(input.birthDate)) throw badRequest("Your birthday can't be changed.", "birthday_fixed")
            // People already in a city that isn't open stay; nobody new arrives to an empty one.
            val cityBefore = one("SELECT city FROM profiles WHERE user_id = ?", user) { it.getString(1) }
            if (input.city !in openCities && input.city != cityBefore) throw conflict("Choicky isn't in ${Cities[input.city]?.name} yet. We can tell you when it is.", "city_closed")
            // An app that doesn't know about areas leaves them alone, unless they belong to the last city.
            val haunts = input.haunts?.distinct() ?: one("SELECT haunts FROM profiles WHERE user_id = ?", user) { it.strings("haunts") }.orEmpty().filter { Worlds[input.city]?.area(it) != null }
            val genderBefore = one("SELECT gender FROM profiles WHERE user_id = ?", user) { it.getString(1) }
            update(
                """INSERT INTO profiles (user_id, name, birth_date, city, gender, looking_for, religion, hobbies, answers, haunts, updated_at)
                   VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?)
                   ON CONFLICT (user_id) DO UPDATE SET name = excluded.name, birth_date = excluded.birth_date,
                     city = excluded.city, gender = excluded.gender, looking_for = excluded.looking_for,
                     religion = excluded.religion, hobbies = excluded.hobbies, answers = excluded.answers, haunts = excluded.haunts,
                     updated_at = excluded.updated_at""",
                user, input.name, LocalDate.parse(input.birthDate), input.city, input.gender, input.lookingFor,
                input.religion, input.hobbies, json.encodeToString(answersJson, input.answers), haunts, now(),
            )
            update("DELETE FROM waitlist WHERE user_id = ?", user)
            val age = ageOn(LocalDate.parse(input.birthDate), today())
            update(
                "UPDATE users SET filters = ?::jsonb WHERE id = ? AND filters IS NULL",
                json.encodeToString(Filters.serializer(), Filters.startingAt(age, Gender.entries.toList())), user,
            )
            if (genderBefore != null && genderBefore != input.gender.name) genderChanged(user, wasWoman = genderBefore == Gender.WOMAN.name)
        }
        return me(user)
    }

    fun saveFilters(user: UUID, filters: Filters): Me {
        val f = filters.copy(
            genders = filters.genders.distinct(),
            lookingFor = filters.lookingFor.distinct(),
            religions = filters.religions.distinct(),
        )
        f.problems().firstOrNull()?.let { throw badRequest(it, "invalid_filters") }
        db.tx { update("UPDATE users SET filters = ?::jsonb WHERE id = ?", json.encodeToString(Filters.serializer(), f), user) }
        return me(user)
    }

    /**
     * Starts the wait before women-only plans open up again. Someone who is no
     * longer a woman leaves the women-only plans they joined, and the ones they
     * host are cancelled, without any credit penalty: nothing was done wrong.
     */
    private fun Tx.genderChanged(user: UUID, wasWoman: Boolean) {
        update("UPDATE profiles SET gender_changed_at = ? WHERE user_id = ?", now(), user)
        if (!wasWoman) return
        update(
            """DELETE FROM plan_members m USING plans pl
               WHERE pl.id = m.plan_id AND m.user_id = ? AND pl.host_id <> ? AND pl.audience = 'WOMEN' AND pl.starts_at > ?""",
            user, user, now(),
        )
        update("UPDATE plans SET cancelled = true, cancelled_at = ? WHERE host_id = ? AND audience = 'WOMEN' AND starts_at > ? AND NOT cancelled", now(), user, now())
    }

    /** Snapped to about a kilometre before it's stored. */
    /** Asks to be told when [city] opens. */
    fun waitFor(user: UUID, city: String): Me {
        if (Cities[city] == null) throw badRequest("Pick a city.")
        if (city in openCities) throw conflict("Choicky is open there already.", "city_open")
        db.tx { update("INSERT INTO waitlist (user_id, city, created_at) VALUES (?, ?, ?) ON CONFLICT (user_id) DO UPDATE SET city = excluded.city, created_at = excluded.created_at, told_at = NULL", user, city, now()) }
        return me(user)
    }

    /**
     * The one email promised to people waiting for a city, once it's open (OPEN_CITIES). Marked
     * before it's sent, so nobody can get two, whatever happens in between. Returns how many.
     */
    fun tellWaiting(mail: Mailer): Int {
        val told = db.tx {
            val due = query(
                """SELECT w.user_id, w.city, u.email FROM waitlist w JOIN users u ON u.id = w.user_id
                   WHERE w.told_at IS NULL AND w.city = ANY(?) AND u.suspended_at IS NULL AND u.email IS NOT NULL ORDER BY w.created_at LIMIT 100 FOR UPDATE OF w SKIP LOCKED""",
                openCities.toList(),
            ) { Triple(it.uuid("user_id"), it.getString("city"), it.getString("email")) }
            due.forEach { (id) -> update("UPDATE waitlist SET told_at = ? WHERE user_id = ?", now(), id) }
            due
        }
        told.forEach { (_, city, email) ->
            val name = Cities[city]?.name ?: city
            mail.send(email, "Choicky is open in $name", "You asked us to tell you when Choicky opened in $name. It's open.\n\nSign in with this address and pick up where you left off.\n\nThis is the only email you'll get about it.")
        }
        return told.size
    }

    /** Roughly how many people are around each area of [viewer]'s city lately, in fives and never under five. */
    fun around(viewer: UUID): Pair<String, Map<String, Int>> = db.tx {
        val city = one("SELECT city FROM profiles WHERE user_id = ?", viewer) { it.getString(1) } ?: throw profileRequired()
        city to query(
            """SELECT h, count(*) AS n FROM profiles p JOIN users u ON u.id = p.user_id, unnest(p.haunts) AS h
               WHERE p.city = ? AND u.suspended_at IS NULL AND u.last_active > ? GROUP BY h""",
            city, now().minus(java.time.Duration.ofDays(30)),
        ) { it.getString("h") to it.getInt("n") / 5 * 5 }.toMap()
    }

    fun setLocation(user: UUID, lat: Double, lng: Double) = db.tx {
        if (lat !in -90.0..90.0 || lng !in -180.0..180.0 || lat.isNaN() || lng.isNaN()) throw badRequest("That location isn't valid.")
        val n = update("UPDATE profiles SET lat = ?, lng = ? WHERE user_id = ?", Geo.coarse(lat), Geo.coarse(lng), user)
        if (n == 0) throw profileRequired()
    }

    fun profile(viewer: UUID, id: UUID): PublicProfile = db.tx {
        val me = completeRow(viewer)
        val p = visibleRow(viewer, id)?.takeIf { it.complete } ?: throw notFound()
        publicOf(p, me, ids(id))
    }

    // ---- discovery ----

    /**
     * The next cards: everyone in your city who fits your filters and whose
     * filters you fit, minus anyone you've swiped, matched or blocked, ranked
     * by [Discovery.rank] and dealt by [Discovery.deal]. The whole city pool
     * counts toward how rare each hobby is, including people you've already seen.
     *
     * A pass lasts [SocialLimits.PASS_DAYS]: in a young city, passing for ever would
     * empty the deck for good. Someone who passed on you lately isn't shown either,
     * since a like for them would go nowhere.
     */
    fun discover(viewer: UUID): Deck = db.tx {
        val me = completeRow(viewer) ?: throw profileRequired()
        if (!readyForDiscover(me)) throw discoverSetup()
        // The same rule as [readyForDiscover], in SQL: you only see people who'd be let in themselves.
        val pool = query(
            """SELECT $PROFILE_COLUMNS FROM profiles p JOIN users u ON u.id = p.user_id
               WHERE p.city = ? AND p.user_id <> ? AND p.looking_for IS NOT NULL AND p.gender IS NOT NULL
                 AND jsonb_array_length(p.answers) >= ?
                 AND (SELECT count(*) FROM photos ph WHERE ph.user_id = p.user_id) >= ?
                 AND u.suspended_at IS NULL AND u.held_at IS NULL
                 AND $NOT_BLOCKED
               ORDER BY u.last_active DESC
               LIMIT 2000""",
            me.city, viewer, SocialLimits.PROMPTS, SocialLimits.PHOTOS_MIN, viewer, viewer,
        ) { rowOf(it) }
        val passes = now().minus(java.time.Duration.ofDays(SocialLimits.PASS_DAYS))
        val seen = query("SELECT to_id FROM swipes WHERE from_id = ? AND (liked OR closed OR created_at > ?)", viewer, passes) { it.uuid("to_id") }.toSet() +
            query("SELECT from_id FROM swipes WHERE to_id = ? AND NOT liked AND (closed OR created_at > ?)", viewer, passes) { it.uuid("from_id") } +
            query("SELECT CASE WHEN a = ? THEN b ELSE a END AS other FROM matches WHERE a = ? OR b = ?", viewer, viewer, viewer) { it.uuid("other") }
        val likedMe = query("SELECT from_id FROM swipes WHERE to_id = ? AND liked", viewer) { it.uuid("from_id") }.toSet()
        val ties = planTies(viewer, now())
        val credit = credits(pool.map { it.id } + viewer, now())
        val byId = pool.associateBy { it.id.toString() }
        val people = pool.map { personOf(it, credit[it.id]) }
        val ranked = Discovery.rank(personOf(me, credit[viewer]), people, now().toEpochMilli()) { p ->
            val id = UUID.fromString(p.id)
            PairFacts(likedViewer = id in likedMe, tie = ties[id]?.tie ?: Tie.NONE)
        }
            .filter { UUID.fromString(it.person.id) !in seen }
            .let { Discovery.deal(it, SocialLimits.DECK_SIZE) }
        val photos = photosFor(ranked.map { UUID.fromString(it.person.id) })
        val cards = ranked.map { r ->
            val row = byId.getValue(r.person.id)
            publicOf(row, me, photos[row.id].orEmpty(), km = r.km, ties = ties).copy(sharedHobbies = r.shared, why = r.why)
        }
        Deck(cards, likesLeft(viewer))
    }

    fun swipe(viewer: UUID, input: SwipeInput): SwipeReply = db.tx {
        val to = parseId(input.to)
        if (to == viewer) throw badRequest("That's you.")
        // Two people liking each other at the same moment must still match. Without
        // this, each transaction inserts its like, then looks for the other's, and
        // neither can see the other's uncommitted row. The lock is per pair, so it
        // only ever makes those two wait for each other, and is released at commit.
        val (lo, hi) = if (viewer.toString() < to.toString()) viewer to to else to to viewer
        one("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "swipe:$lo:$hi") { 1 }
        val me = completeRow(viewer) ?: throw profileRequired()
        if (!readyForDiscover(me)) throw discoverSetup()
        val them = visibleRow(viewer, to)?.takeIf { it.complete && readyForDiscover(it) } ?: throw notFound()
        // A retry of a swipe that already landed answers the same way instead of failing.
        // One they passed long enough ago has come round again, so it's a new decision.
        val earlier = one(
            "SELECT liked FROM swipes WHERE from_id = ? AND to_id = ? AND (liked OR closed OR created_at > ?)",
            viewer, to, now().minus(java.time.Duration.ofDays(SocialLimits.PASS_DAYS)),
        ) { it.getBoolean(1) }
        if (earlier != null) return@tx SwipeReply(matchWith(viewer, to)?.let { summaryOf(it, viewer, me) }, likesLeft(viewer))
        if (exists("SELECT 1 FROM users WHERE id = ? AND held_at IS NOT NULL", to)) throw notFound()
        if (!Discovery.mutual(personOf(me), personOf(them))) throw forbidden("This profile isn't available to you.", "not_eligible")
        if (input.like) {
            if (likesLeft(viewer) <= 0) throw tooMany("That's today's ${SocialLimits.DAILY_LIKES} likes. More tomorrow.", "daily_limit")
        }
        update(
            """INSERT INTO swipes (from_id, to_id, liked, created_at) VALUES (?, ?, ?, ?)
               ON CONFLICT (from_id, to_id) DO UPDATE SET liked = excluded.liked, created_at = excluded.created_at""",
            viewer, to, input.like, now(),
        )
        val match = if (input.like && exists("SELECT 1 FROM swipes WHERE from_id = ? AND to_id = ? AND liked", to, viewer)) {
            tell(to)
            summaryOf(makeMatch(viewer, to, now()), viewer, me)
        } else {
            null
        }
        SwipeReply(match, likesLeft(viewer))
    }

    /**
     * Takes back the last swipe, if it was a pass in the last [SocialLimits.REWIND_MINUTES]
     * minutes, and returns the card. Likes stay: the other person may already have been told.
     */
    fun rewind(viewer: UUID): PublicProfile = db.tx {
        val me = completeRow(viewer) ?: throw profileRequired()
        val nothing = conflict("There's nothing to take back.", "nothing_to_rewind")
        val (to, liked) = one(
            "SELECT to_id, liked OR closed AS keep FROM swipes WHERE from_id = ? AND created_at > ? ORDER BY created_at DESC LIMIT 1 FOR UPDATE",
            viewer, now().minus(java.time.Duration.ofMinutes(SocialLimits.REWIND_MINUTES)),
        ) { it.uuid("to_id") to it.getBoolean("keep") } ?: throw nothing
        if (liked) throw nothing
        val p = visibleRow(viewer, to)?.takeIf { it.complete } ?: throw nothing
        update("DELETE FROM swipes WHERE from_id = ? AND to_id = ?", viewer, to)
        publicOf(p, me, ids(to))
    }

    /** The match [viewer] has with [other], as the app shows it, or null. */
    fun matchWith(viewer: UUID, other: UUID): MatchSummary? = db.tx {
        val me = completeRow(viewer) ?: return@tx null
        matchWith(viewer, other)?.let { id -> summaryOf(id, viewer, me) }
    }

    private fun Tx.matchWith(x: UUID, y: UUID): UUID? =
        one("SELECT id FROM matches WHERE (a = ? AND b = ?) OR (a = ? AND b = ?)", x, y, y, x) { it.uuid("id") }

    private fun Tx.summaryOf(matchId: UUID, viewer: UUID, me: Row, ties: Map<UUID, PlanTie>? = null): MatchSummary? {
        val (other, created) = one(
            "SELECT CASE WHEN a = ? THEN b ELSE a END AS other, created_at FROM matches WHERE id = ?", viewer, matchId,
        ) { it.uuid("other") to it.instant("created_at") } ?: return null
        val p = visibleRow(viewer, other)?.takeIf { it.complete } ?: return null
        val last = one("$MESSAGE_SELECT WHERE msg.match_id = ? ORDER BY msg.id DESC LIMIT 1", matchId) { messageOf(it) }
        return MatchSummary(matchId.toString(), publicOf(p, me, ids(other), ties = ties), last, created.toString())
    }

    // ---- matches and messages ----

    fun matches(viewer: UUID): List<MatchSummary> = db.tx {
        val me = completeRow(viewer) ?: throw profileRequired()
        val ties = planTies(viewer, now())
        query(
            """SELECT m.id FROM matches m WHERE m.a = ? OR m.b = ?
               ORDER BY coalesce((SELECT max(created_at) FROM messages x WHERE x.match_id = m.id), m.created_at) DESC""",
            viewer, viewer,
        ) { it.uuid("id") }.mapNotNull { summaryOf(it, viewer, me, ties) }
    }

    /** Unmatching also records a pass that never lapses, so neither comes back in the other's deck. */
    fun unmatch(viewer: UUID, matchId: UUID) = db.tx {
        val other = matchOther(viewer, matchId)
        update("DELETE FROM matches WHERE id = ?", matchId)
        update(
            """INSERT INTO swipes (from_id, to_id, liked, created_at, closed) VALUES (?, ?, false, ?, true)
               ON CONFLICT (from_id, to_id) DO UPDATE SET liked = false, closed = true""",
            viewer, other, now(),
        )
    }

    fun messages(viewer: UUID, matchId: UUID, after: Long): List<Message> = db.tx {
        val other = matchOther(viewer, matchId)
        if (blockedEitherWay(viewer, other)) throw notFound()
        query("$MESSAGE_SELECT WHERE msg.match_id = ? AND msg.id > ? ORDER BY msg.id LIMIT 200", matchId, after) { messageOf(it) }
    }

    /**
     * A message, or with [planId] an invitation to a plan. Only a plan you host or joined, open to
     * everyone, that hasn't started or been cancelled: a chat can't pass on a women-only plan, or
     * one you couldn't get into yourself. A blank invitation gets a line of its own.
     */
    fun send(viewer: UUID, matchId: UUID, raw: String, planId: String? = null): Message = db.tx {
        val other = matchOther(viewer, matchId)
        if (blockedEitherWay(viewer, other)) throw notFound()
        val plan = planId?.let { pid ->
            val id = parseId(pid)
            one(
                """SELECT pl.title FROM plans pl
                   WHERE pl.id = ? AND pl.kind = 'PLAN' AND NOT pl.cancelled AND pl.starts_at > ? AND pl.audience = 'EVERYONE'
                     AND (pl.host_id = ? OR EXISTS (SELECT 1 FROM plan_members m WHERE m.plan_id = pl.id AND m.user_id = ?))""",
                id, now(), viewer, viewer,
            ) { id to it.getString("title") } ?: throw badRequest("You can invite people to plans you're going to that are open to everyone.", "invalid_invite")
        }
        val body = raw.trim().ifEmpty { plan?.let { "Want to come to ${it.second}?" }.orEmpty() }
        if (body.isEmpty()) throw badRequest("Write something first.")
        if (body.length > SocialLimits.MESSAGE_MAX) throw badRequest("Keep messages under ${SocialLimits.MESSAGE_MAX} characters.")
        val id = one(
            "INSERT INTO messages (match_id, sender, body, created_at, plan_id) VALUES (?, ?, ?, ?, ?) RETURNING id",
            matchId, viewer, body, now(), plan?.first,
        ) { it.getLong(1) }!!
        tell(other)
        one("$MESSAGE_SELECT WHERE msg.id = ?", id) { messageOf(it) }!!
    }

    // ---- safety ----

    fun block(viewer: UUID, other: UUID) = db.tx { block(viewer, other) }

    /**
     * Hides two people from each other, ends their match, and takes each off plans the other is
     * hosting, at no cost to either. On someone else's plan both stay, and whoever blocked is
     * told in the plan (see [com.choicky.core.social.PlanDetail.blockedGoing]).
     */
    private fun Tx.block(viewer: UUID, other: UUID) {
        if (other == viewer) throw badRequest("You can't block yourself.")
        if (!exists("SELECT 1 FROM users WHERE id = ?", other)) throw notFound()
        update("INSERT INTO blocks (blocker, blocked) VALUES (?, ?) ON CONFLICT DO NOTHING", viewer, other)
        update("DELETE FROM matches WHERE (a = ? AND b = ?) OR (a = ? AND b = ?)", viewer, other, other, viewer)
        for ((host, member) in listOf(viewer to other, other to viewer)) {
            val left = query(
                """DELETE FROM plan_members m USING plans pl
                   WHERE pl.id = m.plan_id AND pl.host_id = ? AND m.user_id = ? AND pl.starts_at > ? RETURNING pl.id AS id""",
                host, member, now(),
            ) { it.uuid("id") }
            // The one who was blocked hears "you're no longer on it", as when any host removes someone.
            update("DELETE FROM plan_requests r USING plans pl WHERE pl.id = r.plan_id AND pl.host_id = ? AND r.user_id = ? AND pl.starts_at > ?", host, member, now())
            if (member == other) left.forEach {
                update("INSERT INTO plan_removals (plan_id, user_id, removed_at) VALUES (?, ?, ?) ON CONFLICT DO NOTHING", it, member, now())
            }
        }
    }

    /**
     * Reporting always blocks too, so the reporter never has to see them again while the report
     * waits for someone to decide it ([ModerationStore]). It costs the reported person nothing
     * until it's upheld, but enough separate reports take them out of Discover meanwhile.
     * Blocking ends the match and deletes its messages, so with [ReportInput.shareChat] the
     * latest are kept with the report first; without it, nobody ever reads them.
     */
    fun report(viewer: UUID, other: UUID, input: ReportInput) {
        val r = input.reason.trim()
        // A kind says enough by itself; "something else" needs a word on what.
        if (r.length > SocialLimits.REPORT_MAX || (r.isEmpty() && input.kind == ReportKind.OTHER)) {
            throw badRequest("Say briefly what happened (up to ${SocialLimits.REPORT_MAX} characters).")
        }
        db.tx {
            val match = matchWith(viewer, other)
            val met = match != null || exists(
                "SELECT 1 FROM plan_members a JOIN plan_members b ON b.plan_id = a.plan_id WHERE a.user_id = ? AND b.user_id = ?",
                viewer, other,
            )
            val chat = if (match == null || !input.shareChat) null else query(
                """SELECT p.name, msg.body, msg.created_at FROM messages msg JOIN profiles p ON p.user_id = msg.sender
                   WHERE msg.match_id = ? ORDER BY msg.id DESC LIMIT $REPORTED_LINES""",
                match,
            ) { ReportedLine(it.getString("name"), it.getString("body"), it.instant("created_at").toString()) }.reversed().ifEmpty { null }
            block(viewer, other)
            update(
                "INSERT INTO reports (reporter, reported, reason, kind, met, chat, created_at) VALUES (?, ?, ?, ?, ?, ?::jsonb, ?)",
                viewer, other, r.ifEmpty { input.kind.label }, input.kind, met, chat?.let { json.encodeToString(reportedLines, it) }, now(),
            )
            holdIfNeeded(other, now())
        }
    }

    /**
     * Deletes the user and, by cascade, their sessions, profile, photos, swipes, matches, messages and
     * hosted plans. Only the registration record (email and dates) is kept, for [REGISTRATION_KEPT].
     */
    fun deleteAccount(viewer: UUID) = db.tx {
        keepBan(viewer, now())
        update(
            """INSERT INTO deleted_accounts (user_id, email, signed_up_at, deleted_at)
               SELECT id, email, created_at, ? FROM users WHERE id = ? ON CONFLICT (user_id) DO NOTHING""",
            now(), viewer,
        )
        update("DELETE FROM users WHERE id = ?", viewer)
    }

    /** Forgets deleted accounts' registration records once the law no longer asks for them. */
    fun purgeDeletedAccounts(): Int = db.tx {
        update("DELETE FROM deleted_accounts WHERE deleted_at < ?", now().minus(REGISTRATION_KEPT))
    }

    // ---- updates ----

    /**
     * What happened for [viewer] after [since], for the app to tell them while it's closed: new
     * matches, messages from each match and in the chats of their plans, plans of theirs
     * cancelled or that they were removed from, sparks that became a group or a plan, and a
     * count of likes. Blocked people never appear. [since] is held to the last week,
     * so an app that wakes after months doesn't get a flood.
     */
    fun updates(viewer: UUID, since: Instant): Updates = db.tx {
        val now = now()
        val from = since.coerceIn(now.minus(java.time.Duration.ofDays(7)), now)
        val other = "CASE WHEN m.a = ? THEN m.b ELSE m.a END"
        val notBlocked = """NOT EXISTS (SELECT 1 FROM blocks bl
            WHERE (bl.blocker = ? AND bl.blocked = $other) OR (bl.blocker = $other AND bl.blocked = ?))"""
        val matches = query(
            """SELECT m.id, p.name FROM matches m JOIN profiles p ON p.user_id = $other
               WHERE (m.a = ? OR m.b = ?) AND m.created_at > ? AND $notBlocked
               ORDER BY m.created_at""",
            viewer, viewer, viewer, from, viewer, viewer, viewer, viewer,
        ) { NewMatch(it.uuid("id").toString(), it.getString("name")) }
        val messages = query(
            """SELECT m.id, p.name, count(*) AS n, (array_agg(msg.body ORDER BY msg.id DESC))[1] AS last
               FROM messages msg JOIN matches m ON m.id = msg.match_id JOIN profiles p ON p.user_id = $other
               WHERE (m.a = ? OR m.b = ?) AND msg.sender <> ? AND msg.created_at > ? AND $notBlocked
               GROUP BY m.id, p.name ORDER BY max(msg.id)""",
            viewer, viewer, viewer, viewer, from, viewer, viewer, viewer, viewer,
        ) { NewMessages(it.uuid("id").toString(), it.getString("name"), it.getInt("n"), it.getString("last")) }
        val cancelled = query(
            """SELECT pl.id, pl.title FROM plans pl JOIN plan_members pm ON pm.plan_id = pl.id AND pm.user_id = ?
               WHERE pl.kind = 'PLAN' AND pl.cancelled AND pl.cancelled_at > ? AND pl.host_id <> ?""",
            viewer, from, viewer,
        ) { PlanChange(it.uuid("id").toString(), it.getString("title"), PlanChangeKind.CANCELLED) }
        val removed = query(
            """SELECT pl.id, pl.title FROM plan_removals r JOIN plans pl ON pl.id = r.plan_id
               WHERE pl.kind = 'PLAN' AND r.user_id = ? AND r.removed_at > ?""",
            viewer, from,
        ) { PlanChange(it.uuid("id").toString(), it.getString("title"), PlanChangeKind.REMOVED) }
        val likes = one(
            """SELECT count(*) FROM swipes s WHERE s.to_id = ? AND s.liked AND s.created_at > ?
                 AND NOT EXISTS (SELECT 1 FROM blocks bl WHERE (bl.blocker = ? AND bl.blocked = s.from_id) OR (bl.blocker = s.from_id AND bl.blocked = ?))""",
            viewer, from, viewer, viewer,
        ) { it.getInt(1) } ?: 0
        val chats = query(
            """SELECT pl.id, pl.title, pl.kind, count(*) AS n, (array_agg(p.name ORDER BY pm.id DESC))[1] AS who, (array_agg(pm.body ORDER BY pm.id DESC))[1] AS last
               FROM plan_messages pm JOIN plans pl ON pl.id = pm.plan_id JOIN profiles p ON p.user_id = pm.sender
               JOIN plan_members me ON me.plan_id = pl.id AND me.user_id = ?
               WHERE pm.sender <> ? AND pm.created_at > ? AND $NOT_BLOCKED
               GROUP BY pl.id, pl.title, pl.kind ORDER BY max(pm.id)""",
            viewer, viewer, from, viewer, viewer,
        ) { NewPlanMessages(it.uuid("id").toString(), it.getString("title"), it.getInt("n"), it.getString("who"), it.getString("last"), chore = it.getString("kind") == "CHORE") }
        Updates(now.toString(), matches, messages, cancelled + removed, likes, chats, sparkedSince(viewer, from, now), readySince(viewer, from, now), choreNews(viewer, from, now), commuteNews(viewer, from, now))
    }

    // ---- helpers ----

    private fun profileRequired() = conflict("Finish your profile first.", "profile_required")

    private fun discoverSetup() = conflict("Finish your profile to use Discover.", "discover_setup")

    /** Whether they can browse Discover and be seen there: [com.choicky.core.social.discoverMissing] on the stored profile. */
    private fun Tx.readyForDiscover(r: Row): Boolean =
        inputOf(r).readyForDiscover(one("SELECT count(*) FROM photos WHERE user_id = ?", r.id) { it.getInt(1) } ?: 0)

    companion object {
        /** IT Rules 2021, rule 3(1)(h): registration details stay 180 days after an account is deleted. */
        val REGISTRATION_KEPT: java.time.Duration = java.time.Duration.ofDays(180)

        /** How many of the latest messages go with a report, when the reporter shares them. */
        private const val REPORTED_LINES = 50
    }

    private fun parseId(s: String): UUID = runCatching { UUID.fromString(s) }.getOrElse { throw notFound() }

    private fun Tx.likesLeft(user: UUID): Int {
        val used = one("SELECT count(*) FROM swipes WHERE from_id = ? AND liked AND created_at >= ?", user, startOfToday()) { it.getInt(1) } ?: 0
        return (SocialLimits.DAILY_LIKES - used).coerceAtLeast(0)
    }

    private fun Tx.profileRow(user: UUID): Row? = one(
        "SELECT $PROFILE_COLUMNS FROM profiles p JOIN users u ON u.id = p.user_id WHERE p.user_id = ?", user,
    ) { rowOf(it) }

    private fun Tx.completeRow(user: UUID): Row? = profileRow(user)?.takeIf { it.complete }

    /** Their profile, unless either of you blocked the other or they have none. */
    private fun Tx.visibleRow(viewer: UUID, id: UUID): Row? = one(
        "SELECT $PROFILE_COLUMNS FROM profiles p JOIN users u ON u.id = p.user_id WHERE p.user_id = ? AND u.suspended_at IS NULL AND $NOT_BLOCKED",
        id, viewer, viewer,
    ) { rowOf(it) }

    private fun Tx.blockedEitherWay(x: UUID, y: UUID): Boolean =
        exists("SELECT 1 FROM blocks WHERE (blocker = ? AND blocked = ?) OR (blocker = ? AND blocked = ?)", x, y, y, x)

    private fun Tx.matchOther(viewer: UUID, matchId: UUID): UUID = one(
        "SELECT CASE WHEN a = ? THEN b ELSE a END AS other FROM matches WHERE id = ? AND (a = ? OR b = ?)",
        viewer, matchId, viewer, viewer,
    ) { it.uuid("other") } ?: throw notFound()

    private fun age(r: Row) = ageOn(r.birthDate, today())

    private fun defaultFilters(r: Row) = Filters.startingAt(age(r), Gender.entries.toList())

    private fun personOf(r: Row, credit: Double? = null): Person {
        val centre = Cities[r.city]
        return Person(
            id = r.id.toString(),
            age = age(r),
            gender = r.gender!!,
            // Only people set up for Discover are ever matched on this; for anyone else it's a placeholder.
            lookingFor = r.lookingFor ?: LookingFor.NOT_SURE,
            religion = r.religion,
            city = r.city,
            lat = r.at?.first ?: centre?.lat ?: 0.0,
            lng = r.at?.second ?: centre?.lng ?: 0.0,
            hobbies = r.hobbies,
            answers = r.answers,
            filters = r.filters ?: defaultFilters(r),
            lastActiveMillis = r.lastActive.toEpochMilli(),
            credit = credit ?: Credit.NEUTRAL,
            joinedMillis = r.joined.toEpochMilli(),
        )
    }

    /** [ties] is the viewer's [planTies], when the caller already has them. */
    private fun Tx.publicOf(r: Row, viewer: Row?, photos: List<String>, km: Double? = null, ties: Map<UUID, PlanTie>? = null): PublicProfile {
        // Only when both said where they are, or are usually around. Otherwise one end is a city centre,
        // and "Under 1 km away" between two people who just live in Pune would be
        // made up. Filtering by distance still uses the centre as a fallback.
        val distance = if (viewer?.at == null || r.at == null) null else km ?: Discovery.distance(personOf(viewer), personOf(r))
        val tie = viewer?.let { v -> (ties ?: planTies(v.id, now()))[r.id] }
        return PublicProfile(
            id = r.id.toString(),
            name = r.name,
            age = age(r),
            city = r.city,
            gender = r.gender!!,
            lookingFor = r.lookingFor,
            religion = r.religion,
            hobbies = r.hobbies,
            answers = r.answers,
            photos = photos,
            distanceKm = distance?.roundToInt(),
            sharedHobbies = viewer?.let { v -> r.hobbies.filter { it in v.hobbies } } ?: emptyList(),
            metAt = tie?.takeIf { it.tie >= Tie.JOINED }?.title,
            goingTo = tie?.takeIf { it.tie == Tie.GOING }?.title,
        )
    }

    private fun inputOf(r: Row) = ProfileInput(
        name = r.name,
        birthDate = r.birthDate.toString(),
        gender = r.gender!!,
        lookingFor = r.lookingFor,
        religion = r.religion,
        city = r.city,
        hobbies = r.hobbies,
        answers = r.answers,
        haunts = r.haunts,
    )

    private fun rowOf(rs: ResultSet) = Row(
        id = rs.uuid("user_id"),
        name = rs.getString("name"),
        birthDate = rs.getObject("birth_date", LocalDate::class.java),
        gender = rs.getString("gender")?.let { Gender.valueOf(it) },
        lookingFor = rs.getString("looking_for")?.let { LookingFor.valueOf(it) },
        religion = rs.getString("religion")?.let { Religion.valueOf(it) },
        city = rs.getString("city"),
        lat = rs.getDouble("lat").takeUnless { rs.wasNull() },
        lng = rs.getDouble("lng").takeUnless { rs.wasNull() },
        haunts = rs.strings("haunts"),
        hobbies = rs.strings("hobbies"),
        answers = json.decodeFromString(answersJson, rs.getString("answers")),
        filters = rs.getString("user_filters")?.let { json.decodeFromString(Filters.serializer(), it) },
        lastActive = rs.instant("last_active"),
        joined = rs.instant("joined_at"),
    )

    private fun messageOf(rs: ResultSet) = Message(
        id = rs.getLong("id"),
        from = rs.uuid("sender").toString(),
        body = rs.getString("body"),
        at = rs.instant("created_at").toString(),
        plan = rs.getString("plan_id")?.let { pid ->
            PlanInvite(
                id = pid,
                hobby = rs.getString("plan_hobby"),
                title = rs.getString("plan_title"),
                startsAt = rs.instant("plan_starts").toString(),
                area = rs.getString("plan_area"),
                cancelled = rs.getBoolean("plan_cancelled"),
            )
        },
    )
}
