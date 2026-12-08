package com.choicky.server

import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Starting up against a database that isn't there (yet), or a DATABASE_URL that's wrong. No database needed. */
class DbStartupTest {
    @Test
    fun a_bad_database_url_says_what_to_set() {
        for (raw in listOf("\${{Postgres.DATABASE_URL}}", "", "not a url")) {
            val e = assertFailsWith<IllegalArgumentException> { Db.connectWhenReady(raw) }
            assertContains(e.message.orEmpty(), "Postgres.DATABASE_URL")
        }
    }

    @Test
    fun an_unreachable_database_is_retried_until_patience_runs_out() {
        val tries = mutableListOf<String>()
        val started = System.nanoTime()
        val e = assertFailsWith<IllegalStateException> {
            // Port 1 refuses at once, so every attempt fails fast.
            Db.connectWhenReady("postgresql://u:secret@127.0.0.1:1/choicky", patience = Duration.ofSeconds(3), pause = Duration.ofMillis(200)) { tries += it }
        }
        // Every failed attempt but the last is logged; the last one is the error.
        val attempts = Regex("after (\\d+) attempts").find(e.message.orEmpty())?.groupValues?.get(1)?.toInt() ?: 0
        assertTrue(attempts >= 2 && tries.size == attempts - 1, "it tried more than once: $attempts attempts, logged $tries")
        assertContains(e.message.orEmpty(), "127.0.0.1:1/choicky")
        assertTrue("secret" !in e.message.orEmpty() && tries.none { "secret" in it }, "the password never reaches the log")
        assertTrue(System.nanoTime() - started < Duration.ofSeconds(10).toNanos())
    }
}
