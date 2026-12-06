package com.choicky.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NudgeTest {
    private val insta = "com.instagram.android"
    private val yt = "com.google.android.youtube"
    private val min = 60_000L

    @Test
    fun countsOnlyChosenKnownAppsAndMergesSameName() {
        val durations = mapOf(
            insta to 42 * min, yt to 23 * min + 30_000, "com.whatsapp" to 90 * min,
            "com.zhiliaoapp.musically" to 5 * min, "com.ss.android.ugc.trill" to 6 * min,
        )
        val counted = setOf(insta, yt, "com.whatsapp", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill")
        val u = Nudge.usage(durations, counted)
        assertEquals(listOf("Instagram" to 42, "YouTube" to 23, "TikTok" to 11), u.byApp)
        assertEquals(76, u.totalMinutes, "WhatsApp isn't in the catalogue, so it never counts")
        assertEquals(42, Nudge.usage(durations, setOf(insta)).totalMinutes)
    }

    @Test
    fun nudgesAtTheLimitThenEveryHalfHourUpToThree() {
        var log = NudgeLog()
        fun at(m: Int): Boolean = Nudge.check("2026-12-06", m, 60, log).also { log = it.first }.second
        assertFalse(at(59))
        assertTrue(at(60))
        assertFalse(at(75), "one per threshold")
        assertTrue(at(90))
        assertTrue(at(125))
        assertFalse(at(400), "capped at three a day")
        assertEquals(3, log.sent)
    }

    @Test
    fun aJumpPastSeveralThresholdsSendsOneAndANewDayStartsAgain() {
        val (log, send) = Nudge.check("2026-12-06", 150, 60, NudgeLog())
        assertTrue(send)
        assertEquals(NudgeLog("2026-12-06", 3), log)
        assertFalse(Nudge.check("2026-12-06", 151, 60, log).second)
        val (next, again) = Nudge.check("2026-12-07", 61, 60, log)
        assertTrue(again)
        assertEquals(NudgeLog("2026-12-07", 1), next)
    }

    @Test
    fun textNamesTheAppsAndTheNextPlan() {
        val u = SocialUsage(listOf("Instagram" to 42, "YouTube" to 23, "Reddit" to 2, "X" to 1), 68)
        val t = Nudge.text(u, 60, "Thursday bouldering, Thu 7:00 pm")
        assertEquals("1h 8m on social media today", t.title)
        assertEquals("You've reached your 1h limit: Instagram 42m, YouTube 23m, Reddit 2m. Your next plan: Thursday bouldering, Thu 7:00 pm.", t.body)
        val later = Nudge.text(SocialUsage(listOf("Instagram" to 95), 95), 60, null)
        assertEquals("That's 35m past your 1h limit: Instagram 1h 35m. See what's on near you this week.", later.body)
        assertEquals("1h 35m", Nudge.duration(95))
        assertEquals("2h", Nudge.duration(120))
    }

    /** Android only lets the app see packages listed in the manifest's <queries>, so the two lists must match. */
    @Test
    fun manifestCanSeeEveryCatalogueApp() {
        // Runs from core/ or server/; both sit next to app/.
        val manifest = File("../app/src/main/AndroidManifest.xml").readText()
        val visible = Regex("""<package android:name="([^"]+)"""").findAll(manifest).map { it.groupValues[1] }.toSet()
        assertEquals(SocialApps.all.map { it.pkg }.toSet(), visible)
    }
}
