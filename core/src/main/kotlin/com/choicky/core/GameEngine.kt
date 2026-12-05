package com.choicky.core

/**
 * Every rule of the game as pure state transitions: (state, input, clock) -> Outcome.
 * The Android layer only persists state and renders events.
 */
object GameEngine {

    private class Acc(var state: GameState) {
        val events = mutableListOf<GameEvent>()

        fun note(text: String) {
            events += GameEvent.Note(text)
        }

        fun unlockTitle(title: String) {
            if (title !in state.titles) {
                state = state.copy(titles = state.titles + title)
                events += GameEvent.TitleUnlocked(title)
            }
        }

        fun grant(title: String, xp: Long, ki: Int, stat: Stat?, statXp: Long = xp) {
            val before = state
            val stats = if (stat != null && statXp > 0) {
                before.statXp + (stat to ((before.statXp[stat] ?: 0L) + statXp))
            } else {
                before.statXp
            }
            state = before.copy(
                xp = before.xp + xp,
                ki = before.ki + ki,
                statXp = stats,
                today = before.today.copy(
                    xpEarned = before.today.xpEarned + xp,
                    kiEarned = before.today.kiEarned + ki,
                ),
            )
            events += GameEvent.Gain(title, xp, ki, stat)
            if (state.level > before.level) {
                val rankChanged = state.rank != before.rank
                events += GameEvent.LevelUp(state.level, state.rank, rankChanged)
                if (rankChanged) unlockTitle("${state.rank.letter}-Rank ${state.rank.title}")
            }
            if (stat != null && state.statLevel(stat) > before.statLevel(stat)) {
                events += GameEvent.StatLevelUp(stat, state.statLevel(stat))
            }
        }

        fun outcome() = Outcome(state, events.toList())
    }

    // ---------------------------------------------------------------- setup

    fun completeOnboarding(
        state: GameState,
        heroName: String,
        focusStats: Set<Stat>,
        hollowApps: Set<String>,
        hollowBudgetMinutes: Int,
        screenGoalMinutes: Int,
        baselineScreenMinutes: Int?,
        baselineHollowMinutes: Int?,
        clock: Clock,
    ): GameState = state.copy(
        onboarded = true,
        heroName = heroName.trim().ifEmpty { "Wanderer" },
        focusStats = focusStats.ifEmpty { setOf(Stat.FOCUS) },
        hollowApps = hollowApps,
        settings = state.settings.copy(
            hollowBudgetMinutes = hollowBudgetMinutes,
            screenGoalMinutes = screenGoalMinutes,
        ),
        baselineScreenMinutes = baselineScreenMinutes,
        baselineHollowMinutes = baselineHollowMinutes,
        today = DayLog(clock.iso),
        week = WeekLog(clock.weekStartIso),
    )

    // ------------------------------------------------------------- calendar

    /**
     * Closes out the previous day (streak, clean-day reward, history) and starts
     * fresh logs. [measuredPrev] is an exact re-measurement of the day being closed.
     */
    fun rollover(state: GameState, clock: Clock, measuredPrev: UsageSnapshot? = null): Outcome {
        val acc = Acc(state)
        val todayIso = clock.iso
        val prev = state.today
        if (prev.date.isEmpty()) {
            acc.state = acc.state.copy(today = DayLog(todayIso))
        } else if (prev.date != todayIso) {
            val closed = if (measuredPrev != null) {
                prev.copy(
                    screenMinutes = measuredPrev.screenMinutes,
                    hollowMinutes = measuredPrev.hollowMinutes,
                    pickups = measuredPrev.pickups,
                )
            } else {
                prev
            }
            val clean = closed.hollowMinutes <= state.settings.hollowBudgetMinutes
            val summary = DaySummary(
                date = closed.date,
                screenMinutes = closed.screenMinutes,
                hollowMinutes = closed.hollowMinutes,
                focusMinutes = closed.focusMinutes,
                resists = closed.resists,
                gateEncounters = closed.gateEncounters,
                pickups = closed.pickups,
                clean = clean,
                xpEarned = closed.xpEarned,
            )
            var streak = state.streak
            acc.state = acc.state.copy(
                history = (state.history.filter { it.date != summary.date } + summary).takeLast(120),
                today = DayLog(todayIso),
                allowances = emptyMap(),
            )
            if (clean) {
                val current = streak.current + 1
                var shields = streak.shields
                if (current % Balance.SHIELD_EVERY_DAYS == 0 && shields < Balance.MAX_SHIELDS) {
                    shields++
                    acc.note("$current-day streak! You earned a Shield.")
                }
                streak = streak.copy(current = current, best = maxOf(streak.best, current), shields = shields)
                acc.state = acc.state.copy(streak = streak)
                acc.grant("Clean day: ${closed.hollowMinutes} Hollow min", Balance.CLEAN_DAY_XP, Balance.CLEAN_DAY_KI, Stat.SPIRIT)
                if (current == 7) acc.unlockTitle("Seven Lanterns")
                if (current == 30) acc.unlockTitle("Moon Cycle Unbroken")
            } else if (streak.shields > 0 && streak.current > 0) {
                streak = streak.copy(shields = streak.shields - 1)
                acc.state = acc.state.copy(streak = streak)
                acc.note("A Shield absorbed yesterday's fog. Your ${streak.current}-day streak holds.")
            } else {
                if (streak.current > 0) acc.note("Streak reset. Today is a fresh page.")
                acc.state = acc.state.copy(streak = streak.copy(current = 0))
            }
        }
        if (acc.state.week.weekStart != clock.weekStartIso) {
            acc.state = acc.state.copy(week = WeekLog(clock.weekStartIso))
        }
        return acc.outcome()
    }

    fun updateMeasured(state: GameState, snapshot: UsageSnapshot): GameState = state.copy(
        today = state.today.copy(
            screenMinutes = snapshot.screenMinutes,
            hollowMinutes = snapshot.hollowMinutes,
            pickups = snapshot.pickups,
        ),
    )

    // ---------------------------------------------------------------- focus

    fun startFocus(state: GameState, minutes: Int, clock: Clock): GameState {
        if (state.focus != null) return state
        val foes = Content.focusFoes
        val boss = if (minutes >= Balance.RAID_MINUTES) {
            "Raid: " + Quests.weeklyBossName(clock)
        } else {
            foes[Math.floorMod(clock.nowMillis / 1000, foes.size.toLong()).toInt()]
        }
        return state.copy(focus = FocusSession(clock.nowMillis, minutes.coerceIn(1, 240), boss))
    }

    /** Ends the active session. Abandoning still credits half XP for 5+ minutes done. */
    fun finishFocus(state: GameState, clock: Clock, abandoned: Boolean): Outcome {
        val session = state.focus ?: return Outcome(state)
        val acc = Acc(state.copy(focus = null))
        val completed = !abandoned && clock.nowMillis >= session.endsAt - 1_000L
        val elapsed = ((minOf(clock.nowMillis, session.endsAt) - session.startedAt) / 60_000L).toInt()
            .coerceIn(0, session.plannedMinutes)
        val credited = if (completed) session.plannedMinutes else elapsed
        if (!completed && credited < Balance.MIN_CREDITED_FOCUS) {
            acc.note("Too short to count. ${session.bossName} slipped away.")
            return acc.outcome()
        }
        val stageBefore = state.stage
        val s = acc.state
        acc.state = s.copy(
            totalFocusMinutes = s.totalFocusMinutes + credited,
            today = s.today.copy(
                focusMinutes = s.today.focusMinutes + credited,
                focusSessions = s.today.focusSessions + if (completed) 1 else 0,
            ),
            week = s.week.copy(focusMinutes = s.week.focusMinutes + credited),
        )
        val title = if (completed) "Defeated ${session.bossName}" else "Retreated after $credited min"
        acc.grant(title, Balance.focusXp(credited, completed), Balance.focusKi(credited, completed), Stat.FOCUS)
        if (completed) {
            acc.events += GameEvent.BossDefeated(session.bossName)
            if (session.isRaid) acc.grant("Raid bonus", Balance.RAID_BONUS_XP, 10, Stat.FOCUS)
        }
        if (acc.state.stage != stageBefore) acc.events += GameEvent.Evolution(acc.state.stage)
        val week = acc.state.week
        if (!week.bossDefeated && week.focusMinutes >= Balance.WEEKLY_BOSS_HP) {
            val boss = Quests.weeklyBossName(clock)
            acc.state = acc.state.copy(week = week.copy(bossDefeated = true))
            acc.events += GameEvent.BossDefeated(boss)
            acc.grant("Weekly boss down: $boss", Balance.WEEKLY_BOSS_XP, Balance.WEEKLY_BOSS_KI, Stat.FOCUS)
            acc.unlockTitle("Bane of ${boss.removePrefix("The ")}")
        }
        if (acc.state.totalFocusMinutes >= 600 && stageBefore.ordinal < CompanionStage.LANTERN.ordinal) {
            acc.unlockTitle("Ten-Hour Flame")
        }
        return acc.outcome()
    }

    // ----------------------------------------------------------------- gate

    fun isBedtime(settings: Settings, hour: Int): Boolean {
        if (!settings.bedtimeEnabled) return false
        val start = settings.bedtimeStartHour
        val end = settings.bedtimeEndHour
        return if (start > end) hour >= start || hour < end else hour in start until end
    }

    fun isAllowed(state: GameState, pkg: String, nowMillis: Long): Boolean =
        state.focus == null && (state.allowances[pkg] ?: 0L) > nowMillis

    /** Records that the Gate was shown. Returns the state and how many earlier visits there were today. */
    fun gateEncounter(state: GameState, pkg: String): Pair<GameState, Int> {
        val before = state.today.opensByApp[pkg] ?: 0
        val next = state.copy(
            today = state.today.copy(
                gateEncounters = state.today.gateEncounters + 1,
                opensByApp = state.today.opensByApp + (pkg to before + 1),
            ),
        )
        return next to before
    }

    fun resist(state: GameState): Outcome {
        val n = state.today.resists
        val acc = Acc(
            state.copy(
                totalResists = state.totalResists + 1,
                today = state.today.copy(resists = n + 1),
                week = state.week.copy(resists = state.week.resists + 1),
            ),
        )
        val xp = Balance.resistXp(n)
        val ki = Balance.resistKi(n)
        if (xp > 0 || ki > 0) {
            acc.grant("Turned back at the Gate", xp, ki, Stat.SPIRIT)
        } else {
            acc.note("Resist logged. Daily resist rewards are maxed, but the win is real.")
        }
        if (acc.state.totalResists == 50L) acc.unlockTitle("Gatekeeper")
        return acc.outcome()
    }

    fun allowanceCost(state: GameState, minutes: Int, clock: Clock): Int = Balance.allowanceCost(
        minutes = minutes,
        unlocksToday = state.today.unlocks,
        overBudget = state.today.hollowMinutes >= state.settings.hollowBudgetMinutes,
        bedtime = isBedtime(state.settings, clock.hour),
    )

    /** Spend Ki to open a Hollow app for a while. Null if broke or mid-focus. */
    fun buyAllowance(state: GameState, pkg: String, minutes: Int, clock: Clock): Outcome? {
        if (state.focus != null) return null
        val cost = allowanceCost(state, minutes, clock)
        if (state.ki < cost) return null
        val next = state.copy(
            ki = state.ki - cost,
            allowances = state.allowances + (pkg to clock.nowMillis + minutes * 60_000L),
            today = state.today.copy(
                unlocks = state.today.unlocks + 1,
                unlockMinutes = state.today.unlockMinutes + minutes,
            ),
        )
        return Outcome(next, listOf(GameEvent.Note("Gate open for $minutes min (-$cost Ki).")))
    }

    /**
     * The escape hatch. Hard blocks with no way out get uninstalled; this keeps
     * autonomy intact but costs a long wait and breaks the Unbroken Seal quest.
     */
    fun override(state: GameState, pkg: String, clock: Clock): Outcome {
        val next = state.copy(
            allowances = state.allowances + (pkg to clock.nowMillis + Balance.OVERRIDE_MINUTES * 60_000L),
            today = state.today.copy(overrides = state.today.overrides + 1),
        )
        return Outcome(next, listOf(GameEvent.Note("Seal broken for ${Balance.OVERRIDE_MINUTES} min. No judgement - just data.")))
    }

    fun completeMicro(state: GameState, microId: String): Outcome {
        val micro = Content.micro(microId) ?: return Outcome(state)
        val done = state.today.microQuests
        val acc = Acc(state.copy(today = state.today.copy(microQuests = done + 1)))
        if (done < Balance.MICRO_DAILY_CAP) {
            acc.grant("Micro-quest done", Balance.MICRO_XP, Balance.MICRO_KI, micro.stat)
        } else {
            acc.note("Micro-quest done. (Daily rewards maxed.)")
        }
        return acc.outcome()
    }

    // ------------------------------------------------------- real-world log

    fun logAction(state: GameState, actionId: String): Outcome {
        val action = Content.action(actionId) ?: return Outcome(state)
        val count = state.today.actionsLogged[actionId] ?: 0
        if (count >= action.dailyCap) {
            return Outcome(state, listOf(GameEvent.Note("Daily cap reached for this one. Rest counts as training too.")))
        }
        val acc = Acc(state.copy(today = state.today.copy(actionsLogged = state.today.actionsLogged + (actionId to count + 1))))
        acc.grant(action.title, action.xp, action.ki, action.stat)
        return acc.outcome()
    }

    // ---------------------------------------------------------------- paths

    fun startPath(state: GameState, pathId: String, clock: Clock): GameState {
        if (Content.path(pathId) == null) return state
        return state.copy(activePath = ActivePath(pathId, clock.iso))
    }

    fun abandonPath(state: GameState): GameState = state.copy(activePath = null)

    /** 21 check-ins complete a path. They need not be consecutive: missing a day is not failing. */
    fun checkInPath(state: GameState, clock: Clock): Outcome {
        val active = state.activePath ?: return Outcome(state)
        val path = Content.path(active.pathId) ?: return Outcome(state)
        if (clock.iso in active.checkIns) return Outcome(state)
        val updated = active.copy(checkIns = active.checkIns + clock.iso)
        val acc = Acc(state.copy(activePath = updated, today = state.today.copy(pathCheckedIn = true)))
        acc.grant("${path.title}: day ${updated.checkIns.size}", Balance.PATH_CHECKIN_XP, Balance.PATH_CHECKIN_KI, path.stat)
        if (updated.checkIns.size >= Balance.PATH_DAYS) {
            acc.state = acc.state.copy(activePath = null, completedPaths = acc.state.completedPaths + path.id)
            acc.grant("Path complete: ${path.title}", Balance.PATH_COMPLETE_XP, Balance.PATH_COMPLETE_KI, path.stat)
            acc.unlockTitle(path.reward.removePrefix("Title: "))
        }
        return acc.outcome()
    }

    // --------------------------------------------------------------- quests

    fun claimQuest(state: GameState, questId: String, clock: Clock): Outcome {
        val quest = Quests.dailyFor(state, clock).firstOrNull { it.id == questId } ?: return Outcome(state)
        val progress = Quests.progress(quest, state, clock)
        if (!progress.complete || progress.claimed) return Outcome(state)
        val acc = Acc(state.copy(today = state.today.copy(questsClaimed = state.today.questsClaimed + questId)))
        acc.grant("Quest: ${quest.title}", Balance.QUEST_XP, Balance.QUEST_KI, quest.stat, Balance.QUEST_STAT_XP)
        return acc.outcome()
    }

    fun claimTrialChest(state: GameState, clock: Clock): Outcome {
        if (!Quests.trialChestReady(state, clock)) return Outcome(state)
        val acc = Acc(state.copy(today = state.today.copy(trialChestClaimed = true)))
        acc.grant("Daily Trial chest", Balance.TRIAL_CHEST_XP, Balance.TRIAL_CHEST_KI, null)
        return acc.outcome()
    }

    // ---------------------------------------------------------------- story

    fun unlockedChapters(state: GameState): List<Chapter> = Content.chapters.filter { state.level >= it.unlockLevel }

    fun nextUnseenChapter(state: GameState): Chapter? = unlockedChapters(state).firstOrNull { it.id !in state.seenChapters }

    fun markChapterSeen(state: GameState, chapterId: String): GameState = state.copy(seenChapters = state.seenChapters + chapterId)

    // ---------------------------------------------------------------- mood

    fun mood(state: GameState, clock: Clock): Mood {
        if (state.focus != null) return Mood.FIRED_UP
        if (isBedtime(state.settings, clock.hour)) return Mood.SLEEPY
        val t = state.today
        val ratio = t.hollowMinutes / state.settings.hollowBudgetMinutes.coerceAtLeast(1).toFloat()
        return when {
            ratio >= 1.5f -> Mood.DRAINED
            ratio >= 1f -> Mood.WORRIED
            t.focusMinutes >= 25 || t.totalActions >= 2 -> Mood.RADIANT
            t.focusMinutes > 0 || t.resists > 0 || t.totalActions > 0 -> Mood.HAPPY
            else -> Mood.CALM
        }
    }
}
