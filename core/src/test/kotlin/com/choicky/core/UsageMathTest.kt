package com.choicky.core

import kotlin.test.Test
import kotlin.test.assertEquals

class UsageMathTest {
    private val a = "com.a"
    private val b = "com.b"

    @Test
    fun pairsResumePauseAndClipsToWindow() {
        val events = listOf(
            UEvent(a, UsageMath.ACTIVITY_RESUMED, 0),
            UEvent(a, UsageMath.ACTIVITY_PAUSED, 10_000),
            UEvent(b, UsageMath.ACTIVITY_RESUMED, 10_500),
            UEvent(b, UsageMath.ACTIVITY_PAUSED, 70_500),
        )
        val d = UsageMath.foregroundDurations(events, 5_000, 100_000)
        assertEquals(5_000L, d[a])
        assertEquals(60_000L, d[b])
    }

    @Test
    fun screenOffClosesAndOpenSessionRunsToWindowEnd() {
        val events = listOf(
            UEvent(a, UsageMath.ACTIVITY_RESUMED, 0),
            UEvent("android", UsageMath.SCREEN_NON_INTERACTIVE, 30_000),
            UEvent(b, UsageMath.ACTIVITY_RESUMED, 40_000),
        )
        val d = UsageMath.foregroundDurations(events, 0, 100_000)
        assertEquals(30_000L, d[a])
        assertEquals(60_000L, d[b])
    }

    @Test
    fun multiActivityAppIsNotDoubleCounted() {
        val events = listOf(
            UEvent(a, UsageMath.ACTIVITY_RESUMED, 0),
            UEvent(a, UsageMath.ACTIVITY_RESUMED, 5_000),
            UEvent(a, UsageMath.ACTIVITY_PAUSED, 20_000),
        )
        assertEquals(20_000L, UsageMath.foregroundDurations(events, 0, 100_000)[a])
    }

    @Test
    fun screenChangeInsideAnAppKeepsCounting() {
        // What Android sends when an app opens its next screen: A paused, B resumed, A stopped.
        val events = listOf(
            UEvent(a, UsageMath.ACTIVITY_RESUMED, 0, "Home"),
            UEvent(a, UsageMath.ACTIVITY_PAUSED, 10_000, "Home"),
            UEvent(a, UsageMath.ACTIVITY_RESUMED, 10_100, "Player"),
            UEvent(a, UsageMath.ACTIVITY_STOPPED, 10_600, "Home"),
            UEvent(a, UsageMath.ACTIVITY_PAUSED, 70_000, "Player"),
            UEvent(a, UsageMath.ACTIVITY_STOPPED, 70_400, "Player"),
        )
        assertEquals(69_900L, UsageMath.foregroundDurations(events, 0, 100_000)[a])
    }

    @Test
    fun aLostPauseIsClosedByTheNextApp() {
        val events = listOf(
            UEvent(a, UsageMath.ACTIVITY_RESUMED, 0, "Home"),
            UEvent(b, UsageMath.ACTIVITY_RESUMED, 30_000, "Main"),
            UEvent(b, UsageMath.ACTIVITY_PAUSED, 50_000, "Main"),
            UEvent(a, UsageMath.ACTIVITY_PAUSED, 60_000, "Home"),
        )
        val d = UsageMath.foregroundDurations(events, 0, 100_000)
        assertEquals(30_000L, d[a])
        assertEquals(20_000L, d[b])
    }

    @Test
    fun stopWithoutPauseStillCloses() {
        val events = listOf(
            UEvent(a, UsageMath.ACTIVITY_RESUMED, 0, "Home"),
            UEvent(a, UsageMath.ACTIVITY_STOPPED, 10_000, "Home"),
        )
        assertEquals(10_000L, UsageMath.foregroundDurations(events, 0, 100_000)[a])
    }
}
