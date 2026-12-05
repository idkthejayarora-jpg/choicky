package com.choicky.core

import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GameEngineTest {
    private val zone = ZoneId.of("UTC")

    private fun clock(y: Int, mo: Int, d: Int, h: Int = 12, mi: Int = 0) =
        Clock(LocalDateTime.of(y, mo, d, h, mi).atZone(zone).toInstant().toEpochMilli(), zone)

    private fun fresh(c: Clock = clock(2026, 12, 7)): GameState =
        GameEngine.completeOnboarding(
            GameState(), "Kai", setOf(Stat.FOCUS), setOf("com.feed.app"), 60, 180, 300, 120, c,
        )

    @Test
    fun levelCurveIsMonotonicAndInvertible() {
        for (level in 1..40) {
            val xp = Balance.xpForLevel(level)
            assertEquals(level, Balance.levelForXp(xp))
            if (level > 1) assertEquals(level - 1, Balance.levelForXp(xp - 1))
        }
        assertTrue(Balance.xpForLevel(30) in 20_000L..35_000L, "S-rank should take roughly two months")
        assertEquals(Rank.S, Rank.forLevel(30))
        assertEquals(Rank.E, Rank.forLevel(1))
    }

    @Test
    fun resistRewardsTaperToStopFarming() {
        var s = fresh()
        repeat(15) { s = GameEngine.resist(s).state }
        assertEquals(15, s.today.resists)
        assertEquals(5 * 15L + 5 * 7L, s.xp)
    }

    @Test
    fun allowanceGetsPricierAndRequiresKi() {
        val c = clock(2026, 12, 7, 14)
        var s = fresh(c).copy(ki = 100)
        val first = GameEngine.allowanceCost(s, 5, c)
        s = GameEngine.buyAllowance(s, "com.feed.app", 5, c)!!.state
        val second = GameEngine.allowanceCost(s, 5, c)
        assertTrue(second > first)
        assertTrue(GameEngine.isAllowed(s, "com.feed.app", c.nowMillis + 60_000))
        assertFalse(GameEngine.isAllowed(s, "com.feed.app", c.nowMillis + 6 * 60_000))
        assertNull(GameEngine.buyAllowance(s.copy(ki = 0), "com.feed.app", 5, c))
    }

    @Test
    fun bedtimeWrapsMidnightAndDoublesCost() {
        val st = Settings(bedtimeEnabled = true, bedtimeStartHour = 23, bedtimeEndHour = 6)
        assertTrue(GameEngine.isBedtime(st, 23))
        assertTrue(GameEngine.isBedtime(st, 2))
        assertFalse(GameEngine.isBedtime(st, 6))
        assertFalse(GameEngine.isBedtime(st, 12))
        assertEquals(Balance.allowanceCost(5, 0, false, false) * 2, Balance.allowanceCost(5, 0, false, true))
    }

    @Test
    fun completedFocusPaysBonusAndAbandonedPaysHalf() {
        val start = clock(2026, 12, 7, 10)
        var s = GameEngine.startFocus(fresh(start), 25, start)
        val done = GameEngine.finishFocus(s, clock(2026, 12, 7, 10, 25), abandoned = false)
        assertEquals(25, done.state.today.focusMinutes)
        assertEquals(1, done.state.today.focusSessions)
        assertEquals(Balance.focusXp(25, true), done.state.xp)
        assertTrue(done.events.any { it is GameEvent.BossDefeated })

        s = GameEngine.startFocus(fresh(start), 25, start)
        val quit = GameEngine.finishFocus(s, clock(2026, 12, 7, 10, 10), abandoned = true)
        assertEquals(10, quit.state.today.focusMinutes)
        assertEquals(0, quit.state.today.focusSessions)
        assertEquals(Balance.focusXp(10, false), quit.state.xp)

        s = GameEngine.startFocus(fresh(start), 25, start)
        val tooShort = GameEngine.finishFocus(s, clock(2026, 12, 7, 10, 3), abandoned = true)
        assertEquals(0L, tooShort.state.xp)
        assertNull(tooShort.state.focus)
    }

    @Test
    fun focusBlocksAllowances() {
        val c = clock(2026, 12, 7, 10)
        val s = GameEngine.startFocus(fresh(c).copy(ki = 500), 25, c)
        assertNull(GameEngine.buyAllowance(s, "com.feed.app", 5, c))
        val overridden = GameEngine.override(s, "com.feed.app", c).state
        assertFalse(GameEngine.isAllowed(overridden, "com.feed.app", c.nowMillis + 1000), "focus outranks allowances")
    }

    @Test
    fun weeklyBossFallsAtThreeHundredMinutes() {
        var s = fresh(clock(2026, 12, 7, 8))
        var defeated = false
        for (i in 0 until 6) {
            val c = clock(2026, 12, 7, 8 + i)
            s = GameEngine.startFocus(s, 50, c)
            val o = GameEngine.finishFocus(s, Clock(c.nowMillis + 50 * 60_000L, zone), false)
            s = o.state
            if (o.events.any { it is GameEvent.BossDefeated && !it.bossName.startsWith("Raid") }) defeated = true
        }
        assertTrue(defeated)
        assertTrue(s.week.bossDefeated)
        assertTrue(s.titles.any { it.startsWith("Bane of") })
    }

    @Test
    fun rolloverBuildsStreakAndShieldsAbsorbMisses() {
        var s = fresh(clock(2026, 12, 1))
        for (day in 2..8) {
            s = GameEngine.updateMeasured(s, UsageSnapshot(emptyMap(), 100, 30, 20))
            s = GameEngine.rollover(s, clock(2026, 12, day)).state
        }
        assertEquals(7, s.streak.current)
        assertEquals(2, s.streak.shields, "started with 1, earned 1 at day 7")
        assertEquals(7, s.history.size)

        s = GameEngine.updateMeasured(s, UsageSnapshot(emptyMap(), 300, 200, 50))
        s = GameEngine.rollover(s, clock(2026, 12, 9)).state
        assertEquals(7, s.streak.current, "shield absorbed the miss")
        assertEquals(1, s.streak.shields)

        s = GameEngine.rollover(s, clock(2026, 12, 9)).state
        assertEquals(7, s.streak.current, "same-day rollover is a no-op")
    }

    @Test
    fun rolloverPrefersExactRemeasurement() {
        var s = fresh(clock(2026, 12, 1))
        s = GameEngine.updateMeasured(s, UsageSnapshot(emptyMap(), 100, 10, 5))
        s = GameEngine.rollover(s, clock(2026, 12, 2), UsageSnapshot(emptyMap(), 400, 250, 80)).state
        assertFalse(s.history.last().clean)
        assertEquals(250, s.history.last().hollowMinutes)
        assertEquals("2026-12-02", s.today.date)
    }

    @Test
    fun pathCompletesAfterTwentyOneCheckInsNotNecessarilyConsecutive() {
        var s = GameEngine.startPath(fresh(clock(2026, 1, 1)), "reader", clock(2026, 1, 1))
        var day = 1
        repeat(21) {
            val c = clock(2026, 1, day)
            s = GameEngine.rollover(s, c).state
            s = GameEngine.checkInPath(s, c).state
            s = GameEngine.checkInPath(s, c).state // double check-in is ignored
            day += if (it % 5 == 4) 2 else 1 // skip some days
        }
        assertNull(s.activePath)
        assertTrue("reader" in s.completedPaths)
        assertTrue("Archivist's Apprentice" in s.titles)
    }

    @Test
    fun questsAreOnePerKindAndClaimOnlyWhenComplete() {
        val c = clock(2026, 12, 7, 21)
        var s = fresh(c)
        val quests = Quests.dailyFor(s, c)
        assertEquals(listOf(QuestKind.FOCUS, QuestKind.REAL_WORLD, QuestKind.RESTRAINT), quests.map { it.kind })
        assertTrue(quests.none { it.metric == QuestMetric.PATH_CHECKIN }, "no path quest without an active path")

        val focusQuest = quests[0]
        assertEquals(s, GameEngine.claimQuest(s, focusQuest.id, c).state)
        s = s.copy(today = s.today.copy(focusMinutes = 60, focusSessions = 3, actionsLogged = mapOf("read" to 3), microQuests = 3, resists = 5))
        for (q in quests) s = GameEngine.claimQuest(s, q.id, c).state
        assertEquals(quests.map { it.id }.toSet(), s.today.questsClaimed)
        assertTrue(Quests.trialChestReady(s, c))
        s = GameEngine.claimTrialChest(s, c).state
        assertFalse(Quests.trialChestReady(s, c))
    }

    @Test
    fun holdTheGateNeverRequiresOpeningAHollowApp() {
        val quest = Content.questPool.first { it.metric == QuestMetric.GATES_HELD }
        val evening = clock(2026, 12, 7, 21)
        val s = fresh(evening)
        assertTrue(Quests.progress(quest, s, evening).complete, "a day with no Gate encounters holds the Gate")
        assertFalse(Quests.progress(quest, s, clock(2026, 12, 7, 15)).complete, "claimable only in the evening")
        val bought = s.copy(today = s.today.copy(gateEncounters = 2, resists = 1, unlocks = 1))
        assertFalse(Quests.progress(quest, bought, evening).complete)
        assertTrue(Content.questPool.none { it.metric == QuestMetric.GATES_HELD && it.target > 0 })
    }

    @Test
    fun actionCapsAndLevelUpsEmitEvents() {
        var s = fresh()
        val events = mutableListOf<GameEvent>()
        repeat(4) {
            val o = GameEngine.logAction(s, "read")
            s = o.state
            events += o.events
        }
        assertEquals(3, s.today.actionsLogged["read"])
        assertTrue(events.any { it is GameEvent.Note })
        assertTrue(events.any { it is GameEvent.StatLevelUp && it.stat == Stat.INTELLECT })
    }

    @Test
    fun moodFollowsTheDay() {
        val noon = clock(2026, 12, 7, 12)
        val s = fresh(noon)
        assertEquals(Mood.CALM, GameEngine.mood(s, noon))
        assertEquals(Mood.DRAINED, GameEngine.mood(s.copy(today = s.today.copy(hollowMinutes = 100)), noon))
        assertEquals(Mood.SLEEPY, GameEngine.mood(s, clock(2026, 12, 7, 23, 30)))
        assertEquals(Mood.FIRED_UP, GameEngine.mood(GameEngine.startFocus(s, 25, noon), noon))
    }
}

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
        assertEquals(b, UsageMath.currentForeground(events))
        assertNull(UsageMath.currentForeground(events + UEvent(b, UsageMath.ACTIVITY_PAUSED, 50_000)))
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
    fun snapshotSplitsHollowAndCountsUnlocks() {
        val events = listOf(
            UEvent("android", UsageMath.KEYGUARD_HIDDEN, 1),
            UEvent(a, UsageMath.ACTIVITY_RESUMED, 0),
            UEvent(a, UsageMath.ACTIVITY_PAUSED, 120_000),
            UEvent("launcher", UsageMath.ACTIVITY_RESUMED, 120_000),
            UEvent("launcher", UsageMath.ACTIVITY_PAUSED, 600_000),
            UEvent(b, UsageMath.ACTIVITY_RESUMED, 600_000),
            UEvent(b, UsageMath.ACTIVITY_PAUSED, 780_000),
            UEvent("android", UsageMath.KEYGUARD_HIDDEN, 700_000),
        )
        val snap = UsageMath.snapshot(events, 0, 1_000_000, hollow = setOf(a), excluded = setOf("launcher"))
        assertEquals(5, snap.screenMinutes)
        assertEquals(2, snap.hollowMinutes)
        assertEquals(2, snap.pickups)
        assertNotNull(snap.perApp[b])
    }
}
