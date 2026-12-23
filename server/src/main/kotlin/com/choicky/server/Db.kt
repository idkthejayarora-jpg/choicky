package com.choicky.server

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import java.net.URI
import java.net.URLDecoder
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.Types
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID
import javax.sql.DataSource

/** JDBC settings from a Railway-style `postgresql://user:pass@host:port/db` URL, or a plain JDBC URL. */
data class DbUrl(val jdbc: String, val user: String?, val password: String?) {
    companion object {
        fun parse(raw: String): DbUrl {
            if (raw.startsWith("jdbc:")) return DbUrl(raw, null, null)
            val uri = runCatching { URI(raw.trim().replaceFirst(Regex("^postgres(ql)?://"), "http://")) }.getOrNull()
            require(uri?.host != null) { "DATABASE_URL isn't a postgresql:// URL. On Railway, set it to \${{Postgres.DATABASE_URL}}." }
            val (user, pass) = (uri.rawUserInfo ?: "").split(":", limit = 2).map { URLDecoder.decode(it, Charsets.UTF_8) }
                .let { it.getOrNull(0) to it.getOrNull(1) }
            val port = if (uri.port > 0) uri.port else 5432
            val query = uri.rawQuery?.let { "?$it" } ?: ""
            return DbUrl("jdbc:postgresql://${uri.host}:$port${uri.rawPath}$query", user?.ifEmpty { null }, pass)
        }
    }
}

class Db(private val ds: DataSource) : AutoCloseable {
    /** Called after a transaction commits, with everyone it [Tx.tell]s: they have news. Must return at once. */
    @Volatile var onNews: ((Set<UUID>) -> Unit)? = null

    override fun close() {
        (ds as? AutoCloseable)?.close()
    }

    fun <T> tx(block: Tx.() -> T): T {
        val told: Set<UUID>
        val result = ds.connection.use { c ->
            c.autoCommit = false
            try {
                val tx = Tx(c)
                tx.block().also {
                    c.commit()
                    told = tx.told
                }
            } catch (e: Throwable) {
                c.rollback()
                throw e
            }
        }
        // Only now: news of something that was rolled back would be news of nothing.
        if (told.isNotEmpty()) onNews?.invoke(told)
        return result
    }

    fun migrate() = tx {
        update("CREATE TABLE IF NOT EXISTS schema_version (version int PRIMARY KEY, applied_at timestamptz NOT NULL DEFAULT now())")
        // One migrator at a time, even with several server instances starting together.
        update("LOCK TABLE schema_version IN EXCLUSIVE MODE")
        val current = one("SELECT coalesce(max(version), 0) FROM schema_version") { it.getInt(1) } ?: 0
        MIGRATIONS.drop(current).forEachIndexed { i, sql ->
            sql.split(";").map { it.trim() }.filter { it.isNotEmpty() }.forEach { update(it) }
            update("INSERT INTO schema_version (version) VALUES (?)", current + i + 1)
        }
    }

    companion object {
        /**
         * Connects and migrates, trying again until [patience] runs out. On Railway a new Postgres can
         * still be starting when this service boots; failing at once would crash-loop the deploy until
         * Railway gives up on it. Stays inside Railway's 120-second health check.
         */
        fun connectWhenReady(
            raw: String,
            patience: java.time.Duration = java.time.Duration.ofSeconds(95),
            pause: java.time.Duration = java.time.Duration.ofSeconds(5),
            log: (String) -> Unit = {},
        ): Db {
            val url = DbUrl.parse(raw)
            val where = url.jdbc.substringBefore('?').removePrefix("jdbc:postgresql://")
            val deadline = System.nanoTime() + patience.toNanos()
            var attempt = 0
            while (true) {
                attempt++
                try {
                    val db = connect(url)
                    try {
                        db.migrate()
                        if (attempt > 1) log("database ready at $where after $attempt attempts")
                        return db
                    } catch (e: Exception) {
                        db.close()
                        throw e
                    }
                } catch (e: Exception) {
                    if (System.nanoTime() + pause.toNanos() > deadline) {
                        throw IllegalStateException("Couldn't reach the database at $where after $attempt attempts: ${e.message}", e)
                    }
                    log("database at $where not ready yet (attempt $attempt): ${e.message}")
                    Thread.sleep(pause.toMillis())
                }
            }
        }

        fun connect(url: DbUrl, poolSize: Int = 8): Db {
            val cfg = HikariConfig().apply {
                jdbcUrl = url.jdbc
                url.user?.let { username = it }
                url.password?.let { password = it }
                maximumPoolSize = poolSize
                connectionTimeout = 10_000
                poolName = "choicky"
            }
            return Db(HikariDataSource(cfg))
        }
    }
}

class Tx(val c: Connection) {
    internal val told = LinkedHashSet<UUID>()

    /** [user] has news from this transaction, once it commits. */
    fun tell(user: UUID) {
        told += user
    }

    fun update(sql: String, vararg args: Any?): Int = prepare(sql, args).use { it.executeUpdate() }

    fun <T> query(sql: String, vararg args: Any?, map: (ResultSet) -> T): List<T> = prepare(sql, args).use { st ->
        st.executeQuery().use { rs -> buildList { while (rs.next()) add(map(rs)) } }
    }

    fun <T> one(sql: String, vararg args: Any?, map: (ResultSet) -> T): T? = query(sql, *args, map = map).firstOrNull()

    fun exists(sql: String, vararg args: Any?): Boolean = one("SELECT EXISTS ($sql)", *args) { it.getBoolean(1) } ?: false

    private fun prepare(sql: String, args: Array<out Any?>): PreparedStatement {
        val st = c.prepareStatement(sql)
        args.forEachIndexed { i, a ->
            val n = i + 1
            when (a) {
                null -> st.setNull(n, Types.NULL)
                is Instant -> st.setObject(n, OffsetDateTime.ofInstant(a, ZoneOffset.UTC))
                is LocalDate -> st.setObject(n, a)
                is UUID -> st.setObject(n, a)
                is ByteArray -> st.setBytes(n, a)
                is Collection<*> -> st.setArray(n, c.createArrayOf("text", a.map { it.toString() }.toTypedArray()))
                is Enum<*> -> st.setString(n, a.name)
                else -> st.setObject(n, a)
            }
        }
        return st
    }
}

fun ResultSet.uuid(col: String): UUID = getObject(col, UUID::class.java)
fun ResultSet.instant(col: String): Instant = getObject(col, OffsetDateTime::class.java).toInstant()
fun ResultSet.strings(col: String): List<String> = (getArray(col)?.array as? Array<*>)?.map { it.toString() } ?: emptyList()

/** Append-only. Never edit a migration that has shipped; add a new one. */
private val MIGRATIONS = listOf(
    """
    CREATE TABLE users (
        id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
        phone text NOT NULL UNIQUE,
        created_at timestamptz NOT NULL DEFAULT now(),
        last_active timestamptz NOT NULL DEFAULT now()
    );
    CREATE TABLE sessions (
        token_hash text PRIMARY KEY,
        user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        created_at timestamptz NOT NULL DEFAULT now()
    );
    CREATE INDEX sessions_user ON sessions(user_id);
    CREATE TABLE otps (
        phone text PRIMARY KEY,
        code_hash text NOT NULL,
        expires_at timestamptz NOT NULL,
        attempts int NOT NULL DEFAULT 0,
        last_sent timestamptz NOT NULL,
        window_start timestamptz NOT NULL,
        sends_in_window int NOT NULL
    );
    CREATE TABLE profiles (
        user_id uuid PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
        name text NOT NULL,
        birth_date date NOT NULL,
        city text NOT NULL,
        intent text NOT NULL,
        gender text,
        interested_in text[] NOT NULL DEFAULT '{}',
        hobbies text[] NOT NULL,
        answers jsonb NOT NULL DEFAULT '[]',
        rank text,
        paths text[] NOT NULL DEFAULT '{}',
        updated_at timestamptz NOT NULL DEFAULT now()
    );
    CREATE INDEX profiles_city ON profiles(city);
    CREATE TABLE picks (
        user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        day date NOT NULL,
        pick_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        position int NOT NULL,
        PRIMARY KEY (user_id, day, pick_id)
    );
    CREATE TABLE passes (
        from_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        to_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        created_at timestamptz NOT NULL DEFAULT now(),
        PRIMARY KEY (from_id, to_id)
    );
    CREATE TABLE likes (
        from_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        to_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        target text NOT NULL,
        comment text,
        created_at timestamptz NOT NULL,
        PRIMARY KEY (from_id, to_id)
    );
    CREATE INDEX likes_to ON likes(to_id);
    CREATE TABLE matches (
        id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
        a uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        b uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        created_at timestamptz NOT NULL,
        UNIQUE (a, b),
        CHECK (a < b)
    );
    CREATE TABLE messages (
        id bigserial PRIMARY KEY,
        match_id uuid NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
        sender uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        body text NOT NULL,
        created_at timestamptz NOT NULL
    );
    CREATE INDEX messages_match ON messages(match_id, id);
    CREATE TABLE plans (
        id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
        host_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        hobby text NOT NULL,
        title text NOT NULL,
        starts_at timestamptz NOT NULL,
        city text NOT NULL,
        area text NOT NULL,
        venue text NOT NULL,
        capacity int NOT NULL,
        note text NOT NULL DEFAULT '',
        cancelled boolean NOT NULL DEFAULT false,
        created_at timestamptz NOT NULL DEFAULT now()
    );
    CREATE INDEX plans_city_time ON plans(city, starts_at);
    CREATE TABLE plan_members (
        plan_id uuid NOT NULL REFERENCES plans(id) ON DELETE CASCADE,
        user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        joined_at timestamptz NOT NULL DEFAULT now(),
        PRIMARY KEY (plan_id, user_id)
    );
    CREATE INDEX plan_members_user ON plan_members(user_id);
    CREATE TABLE blocks (
        blocker uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        blocked uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        created_at timestamptz NOT NULL DEFAULT now(),
        PRIMARY KEY (blocker, blocked)
    );
    CREATE TABLE reports (
        id bigserial PRIMARY KEY,
        reporter uuid REFERENCES users(id) ON DELETE SET NULL,
        reported uuid REFERENCES users(id) ON DELETE SET NULL,
        reason text NOT NULL,
        created_at timestamptz NOT NULL DEFAULT now()
    )
    """.trimIndent(),
    // 2: the screen-time game left the app, so profiles no longer carry its rank and Skill Paths.
    "ALTER TABLE profiles DROP COLUMN rank, DROP COLUMN paths",
    // 3: email and password accounts, photos, filters, location and swiping. Phone sign-in is gone,
    // so phone-only accounts can no longer sign in; their rows are kept but never shown in discovery
    // (they have no photos). Likes and passes become swipes. Old columns stay, unused, rather than
    // dropping data in a deployed database.
    """
    ALTER TABLE users ALTER COLUMN phone DROP NOT NULL;
    ALTER TABLE users ADD COLUMN email text UNIQUE;
    ALTER TABLE users ADD COLUMN password_hash text;
    ALTER TABLE users ADD COLUMN failed_logins int NOT NULL DEFAULT 0;
    ALTER TABLE users ADD COLUMN locked_until timestamptz;
    ALTER TABLE users ADD COLUMN filters jsonb;
    ALTER TABLE profiles ALTER COLUMN intent DROP NOT NULL;
    ALTER TABLE profiles ADD COLUMN looking_for text;
    ALTER TABLE profiles ADD COLUMN religion text;
    ALTER TABLE profiles ADD COLUMN lat double precision;
    ALTER TABLE profiles ADD COLUMN lng double precision;
    CREATE TABLE photos (
        id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
        user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        position int NOT NULL,
        data bytea NOT NULL,
        width int NOT NULL,
        height int NOT NULL,
        created_at timestamptz NOT NULL DEFAULT now()
    );
    CREATE INDEX photos_user ON photos(user_id, position);
    CREATE TABLE swipes (
        from_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        to_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        liked boolean NOT NULL,
        created_at timestamptz NOT NULL DEFAULT now(),
        PRIMARY KEY (from_id, to_id)
    );
    CREATE INDEX swipes_to_liked ON swipes(to_id) WHERE liked;
    INSERT INTO swipes (from_id, to_id, liked, created_at) SELECT from_id, to_id, true, created_at FROM likes ON CONFLICT DO NOTHING;
    INSERT INTO swipes (from_id, to_id, liked, created_at) SELECT from_id, to_id, false, created_at FROM passes ON CONFLICT DO NOTHING;
    DROP TABLE likes;
    DROP TABLE passes;
    DROP TABLE picks;
    DROP TABLE otps
    """.trimIndent(),
    // 4: women-only plans, saying who came to a plan, and the hidden credit ledger.
    """
    ALTER TABLE plans ADD COLUMN audience text NOT NULL DEFAULT 'EVERYONE';
    ALTER TABLE plans ADD COLUMN settled_at timestamptz;
    CREATE INDEX plans_unsettled ON plans(starts_at) WHERE settled_at IS NULL;
    ALTER TABLE profiles ADD COLUMN gender_changed_at timestamptz;
    CREATE TABLE plan_vouches (
        plan_id uuid NOT NULL REFERENCES plans(id) ON DELETE CASCADE,
        voter uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        subject uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        created_at timestamptz NOT NULL DEFAULT now(),
        PRIMARY KEY (plan_id, voter, subject)
    );
    CREATE TABLE plan_attendance (
        plan_id uuid NOT NULL REFERENCES plans(id) ON DELETE CASCADE,
        user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        PRIMARY KEY (plan_id, user_id)
    );
    CREATE INDEX plan_attendance_user ON plan_attendance(user_id);
    CREATE TABLE credit_events (
        id bigserial PRIMARY KEY,
        user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        kind text NOT NULL,
        points double precision NOT NULL,
        ref text NOT NULL,
        at timestamptz NOT NULL,
        UNIQUE (user_id, kind, ref)
    );
    CREATE INDEX credit_events_user ON credit_events(user_id, at)
    """.trimIndent(),
    // 5: the IT Rules 2021, rule 3(1)(h), ask an intermediary to keep a user's registration details for
    // 180 days after they leave. A deleted account keeps only this row (no profile, photos or messages),
    // and SocialStore.purgeDeletedAccounts removes it after 180 days.
    """
    CREATE TABLE deleted_accounts (
        user_id uuid PRIMARY KEY,
        email text,
        signed_up_at timestamptz NOT NULL,
        deleted_at timestamptz NOT NULL
    );
    CREATE INDEX deleted_accounts_at ON deleted_accounts(deleted_at)
    """.trimIndent(),
    // 6: what changed and when, so the app can tell people while it's closed (SocialStore.updates):
    // when a plan was cancelled, and who a host removed from a plan.
    """
    ALTER TABLE plans ADD COLUMN cancelled_at timestamptz;
    CREATE TABLE plan_removals (
        plan_id uuid NOT NULL REFERENCES plans(id) ON DELETE CASCADE,
        user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        removed_at timestamptz NOT NULL,
        PRIMARY KEY (plan_id, user_id)
    );
    CREATE INDEX plan_removals_user ON plan_removals(user_id, removed_at);
    CREATE INDEX messages_time ON messages(created_at);
    CREATE INDEX matches_a_time ON matches(a, created_at);
    CREATE INDEX matches_b_time ON matches(b, created_at)
    """.trimIndent(),
    // 7: a message can invite the other person to a plan (SocialStore.send); it stays readable if
    // the plan is later deleted along with its host's account.
    """
    ALTER TABLE messages ADD COLUMN plan_id uuid REFERENCES plans(id) ON DELETE SET NULL
    """.trimIndent(),
    // 8: moderation. An account can be suspended (out, everywhere) or held (out of Discover until
    // someone looks), and reports carry what they're about and what was decided. An email that was
    // suspended and then deleted stays out, kept only as a hash.
    """
    ALTER TABLE users ADD COLUMN suspended_at timestamptz;
    ALTER TABLE users ADD COLUMN suspended_for text;
    ALTER TABLE users ADD COLUMN held_at timestamptz;
    ALTER TABLE reports ADD COLUMN kind text NOT NULL DEFAULT 'OTHER';
    ALTER TABLE reports ADD COLUMN met boolean NOT NULL DEFAULT false;
    ALTER TABLE reports ADD COLUMN chat jsonb;
    ALTER TABLE reports ADD COLUMN status text NOT NULL DEFAULT 'OPEN';
    ALTER TABLE reports ADD COLUMN resolved_at timestamptz;
    ALTER TABLE reports ADD COLUMN note text;
    CREATE INDEX reports_open ON reports(reported) WHERE status = 'OPEN';
    CREATE TABLE banned_emails (
        email_hash text PRIMARY KEY,
        at timestamptz NOT NULL
    )
    """.trimIndent(),
    // 9: codes sent by email, to confirm an address or set a new password.
    """
    ALTER TABLE users ADD COLUMN email_verified_at timestamptz;
    CREATE TABLE email_codes (
        user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        purpose text NOT NULL,
        code_hash text NOT NULL,
        expires_at timestamptz NOT NULL,
        attempts int NOT NULL DEFAULT 0,
        sent_at timestamptz NOT NULL,
        window_start timestamptz NOT NULL,
        sends int NOT NULL,
        PRIMARY KEY (user_id, purpose)
    )
    """.trimIndent(),
    // 10: a pass comes round again after a while; an unmatch never does ([closed]). Passes on someone
    // who had liked back are indistinguishable from old unmatches, so those stay closed too.
    // Plus sparks ("I'm in" for a hobby nobody is hosting) and each plan's group chat.
    """
    ALTER TABLE swipes ADD COLUMN closed boolean NOT NULL DEFAULT false;
    UPDATE swipes s SET closed = true WHERE NOT s.liked
        AND EXISTS (SELECT 1 FROM swipes o WHERE o.from_id = s.to_id AND o.to_id = s.from_id AND o.liked);
    CREATE INDEX swipes_from_time ON swipes(from_id, created_at);
    CREATE TABLE sparks (
        user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        hobby text NOT NULL,
        created_at timestamptz NOT NULL,
        answered_at timestamptz,
        answered_by uuid REFERENCES plans(id) ON DELETE SET NULL,
        PRIMARY KEY (user_id, hobby)
    );
    CREATE INDEX sparks_hobby ON sparks(hobby, created_at);
    CREATE TABLE plan_messages (
        id bigserial PRIMARY KEY,
        plan_id uuid NOT NULL REFERENCES plans(id) ON DELETE CASCADE,
        sender uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        body text NOT NULL,
        created_at timestamptz NOT NULL
    );
    CREATE INDEX plan_messages_plan ON plan_messages(plan_id, id)
    """.trimIndent(),
    // 11: what the launch gates count (AdminStore.gates): whether someone joined a plan that was
    // picked out for them (null when nothing was), and each time a spark reached a group.
    """
    ALTER TABLE plan_members ADD COLUMN picked boolean;
    CREATE TABLE spark_groups (
        id bigserial PRIMARY KEY,
        city text NOT NULL,
        hobby text NOT NULL,
        ready_at timestamptz NOT NULL,
        answered_at timestamptz,
        plan_id uuid REFERENCES plans(id) ON DELETE SET NULL
    );
    CREATE INDEX spark_groups_open ON spark_groups(city, hobby) WHERE answered_at IS NULL
    """.trimIndent(),
    // 12: chores, as small short plans people are let into (ChoreStore), and where phones can be
    // told there's news (PushStore), hung off the session so signing out forgets it.
    """
    ALTER TABLE plans ADD COLUMN kind text NOT NULL DEFAULT 'PLAN';
    ALTER TABLE plans ADD COLUMN minutes int;
    ALTER TABLE plans ADD COLUMN chore text;
    ALTER TABLE plans ADD COLUMN lat double precision;
    ALTER TABLE plans ADD COLUMN lng double precision;
    CREATE INDEX plans_chores ON plans(city, starts_at) WHERE kind = 'CHORE';
    CREATE TABLE plan_requests (
        plan_id uuid NOT NULL REFERENCES plans(id) ON DELETE CASCADE,
        user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        note text NOT NULL DEFAULT '',
        status text NOT NULL DEFAULT 'ASKED',
        created_at timestamptz NOT NULL,
        answered_at timestamptz,
        PRIMARY KEY (plan_id, user_id)
    );
    CREATE INDEX plan_requests_user ON plan_requests(user_id, status);
    CREATE TABLE chore_after (
        plan_id uuid NOT NULL REFERENCES plans(id) ON DELETE CASCADE,
        user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        other_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        came boolean NOT NULL,
        again boolean NOT NULL,
        at timestamptz NOT NULL,
        PRIMARY KEY (plan_id, user_id, other_id)
    );
    CREATE TABLE stood_up (
        plan_id uuid NOT NULL REFERENCES plans(id) ON DELETE CASCADE,
        user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        by_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        at timestamptz NOT NULL,
        PRIMARY KEY (plan_id, user_id, by_id)
    );
    CREATE INDEX stood_up_user ON stood_up(user_id, at);
    CREATE TABLE push_tokens (
        token text PRIMARY KEY,
        session_hash text NOT NULL REFERENCES sessions(token_hash) ON DELETE CASCADE,
        user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        at timestamptz NOT NULL
    );
    CREATE INDEX push_tokens_user ON push_tokens(user_id)
    """.trimIndent(),
    // 13: Delhi and Mumbai. Where people are usually around and where plans are, as areas of a
    // city (World in core); who's waiting for a city that isn't open; and who takes the same train.
    """
    ALTER TABLE profiles ADD COLUMN haunts text[] NOT NULL DEFAULT '{}';
    ALTER TABLE plans ADD COLUMN place text;
    CREATE TABLE waitlist (
        user_id uuid PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
        city text NOT NULL,
        created_at timestamptz NOT NULL,
        told_at timestamptz
    );
    CREATE TABLE commutes (
        user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        line text NOT NULL,
        towards int NOT NULL,
        slot int NOT NULL,
        created_at timestamptz NOT NULL,
        PRIMARY KEY (user_id, line, towards, slot)
    );
    CREATE INDEX commutes_train ON commutes(line, towards, slot)
    """.trimIndent(),
)
