package com.choicky.core

import kotlin.math.ceil

/**
 * Every tunable number in one place. Pacing target: a solid day earns ~500 XP,
 * which puts S-rank (level 30) at roughly two months - about the median time
 * Lally et al. (2010) measured for a behaviour to become automatic.
 */
object Balance {
    const val RAID_MINUTES = 50
    const val MIN_CREDITED_FOCUS = 5

    // Focus
    const val FOCUS_XP_PER_MIN = 2
    const val FOCUS_COMPLETE_BONUS_PCT = 25
    const val FOCUS_MIN_PER_KI = 5
    const val RAID_BONUS_XP = 60L

    // Gate
    const val GATE_DELAY_STEP_SEC = 4
    const val GATE_DELAY_MAX_SEC = 30
    const val OVERRIDE_WAIT_SEC = 45
    const val OVERRIDE_MINUTES = 5

    // Quests & chests
    const val QUEST_XP = 50L
    const val QUEST_KI = 10
    const val QUEST_STAT_XP = 20L
    const val TRIAL_CHEST_XP = 60L
    const val TRIAL_CHEST_KI = 15
    const val QUEST_EVENING_HOUR = 20

    // Days & weeks
    const val CLEAN_DAY_XP = 100L
    const val CLEAN_DAY_KI = 20
    const val SHIELD_EVERY_DAYS = 7
    const val MAX_SHIELDS = 3
    const val WEEKLY_BOSS_HP = 300
    const val WEEKLY_BOSS_XP = 300L
    const val WEEKLY_BOSS_KI = 50

    // Paths
    const val PATH_DAYS = 21
    const val PATH_CHECKIN_XP = 40L
    const val PATH_CHECKIN_KI = 8
    const val PATH_COMPLETE_XP = 300L
    const val PATH_COMPLETE_KI = 60

    // Micro-quests
    const val MICRO_XP = 10L
    const val MICRO_KI = 2
    const val MICRO_DAILY_CAP = 6

    /** XP needed to go from [level] to level + 1. */
    fun xpStep(level: Int): Long = 100L + 60L * (level - 1)

    fun xpForLevel(level: Int): Long {
        var total = 0L
        for (l in 1 until level) total += xpStep(l)
        return total
    }

    fun levelForXp(xp: Long): Int {
        var level = 1
        var remaining = xp
        while (remaining >= xpStep(level)) {
            remaining -= xpStep(level)
            level++
        }
        return level
    }

    /** 0..1 progress inside the current level. */
    fun levelProgress(xp: Long): Float {
        val level = levelForXp(xp)
        val into = xp - xpForLevel(level)
        return (into.toFloat() / xpStep(level)).coerceIn(0f, 1f)
    }

    fun statStep(level: Int): Long = 60L + 30L * (level - 1)

    fun statLevelForXp(xp: Long): Int {
        var level = 1
        var remaining = xp
        while (remaining >= statStep(level)) {
            remaining -= statStep(level)
            level++
        }
        return level
    }

    fun statProgress(xp: Long): Float {
        var level = 1
        var remaining = xp
        while (remaining >= statStep(level)) {
            remaining -= statStep(level)
            level++
        }
        return (remaining.toFloat() / statStep(level)).coerceIn(0f, 1f)
    }

    /**
     * Resisting the Gate pays well at first, then tapers so that opening a
     * Hollow app just to farm "resist" XP stops being worth it.
     */
    fun resistXp(resistsToday: Int): Long = when {
        resistsToday < 5 -> 15L
        resistsToday < 10 -> 7L
        else -> 0L
    }

    fun resistKi(resistsToday: Int): Int = if (resistsToday < 5) 3 else 0

    /** Breathing delay grows with each Gate encounter for the same app today. */
    fun gateDelaySec(baseSec: Int, opensToday: Int): Int =
        (baseSec + GATE_DELAY_STEP_SEC * opensToday).coerceAtMost(GATE_DELAY_MAX_SEC)

    /**
     * Ki cost of opening a Hollow app for [minutes]. Each unlock today makes the
     * next one pricier; going over budget or into Moon Shrine hours doubles it.
     */
    fun allowanceCost(minutes: Int, unlocksToday: Int, overBudget: Boolean, bedtime: Boolean): Int {
        var cost = minutes * 1.6 * (1.0 + 0.5 * unlocksToday)
        if (overBudget) cost *= 2
        if (bedtime) cost *= 2
        return ceil(cost).toInt()
    }

    fun focusXp(minutes: Int, completed: Boolean): Long {
        val base = minutes.toLong() * FOCUS_XP_PER_MIN
        return if (completed) base + base * FOCUS_COMPLETE_BONUS_PCT / 100 else base / 2
    }

    fun focusKi(minutes: Int, completed: Boolean): Int = if (completed) minutes / FOCUS_MIN_PER_KI else 0
}
