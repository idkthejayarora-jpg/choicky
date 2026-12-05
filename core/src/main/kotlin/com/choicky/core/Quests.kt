package com.choicky.core

data class QuestProgress(
    val quest: QuestDef,
    val current: Int,
    val target: Int,
    val complete: Boolean,
    val claimed: Boolean,
    val label: String,
) {
    val fraction: Float get() = if (target <= 0) (if (complete) 1f else 0f) else (current.toFloat() / target).coerceIn(0f, 1f)
}

/**
 * Three daily quests: one focus, one real-world, one restraint. The mix is
 * deliberate: every day asks you to build, to live, and to hold back.
 */
object Quests {

    fun dailyFor(state: GameState, clock: Clock): List<QuestDef> {
        val seed = clock.date.toEpochDay()
        fun pick(kind: QuestKind, salt: Long): QuestDef {
            val options = Content.questPool.filter {
                it.kind == kind && !(it.metric == QuestMetric.PATH_CHECKIN && state.activePath == null)
            }
            val index = Math.floorMod(seed * 31 + salt * 17 + seed / 3, options.size.toLong()).toInt()
            return options[index]
        }
        return listOf(pick(QuestKind.FOCUS, 1), pick(QuestKind.REAL_WORLD, 2), pick(QuestKind.RESTRAINT, 3))
    }

    fun progress(quest: QuestDef, state: GameState, clock: Clock): QuestProgress {
        val t = state.today
        val claimed = quest.id in t.questsClaimed
        val evening = clock.hour >= Balance.QUEST_EVENING_HOUR
        fun counter(current: Int) = QuestProgress(
            quest, current, quest.target, current >= quest.target, claimed,
            "${current.coerceAtMost(quest.target)}/${quest.target}",
        )
        return when (quest.metric) {
            QuestMetric.FOCUS_MINUTES -> counter(t.focusMinutes)
            QuestMetric.FOCUS_SESSIONS -> counter(t.focusSessions)
            // Deliberately not "resist N times": that would reward opening Hollow apps.
            // A day with no Gate encounters at all completes it too.
            QuestMetric.GATES_HELD -> {
                val held = t.unlocks == 0 && t.overrides == 0
                QuestProgress(
                    quest, if (held) 0 else t.unlocks + t.overrides, 0, evening && held, claimed,
                    if (!held) "Gate opened" else if (evening) "Held!" else "Holding (${t.resists} turned back)",
                )
            }
            QuestMetric.ACTIONS -> counter(t.totalActions)
            QuestMetric.MICRO_QUESTS -> counter(t.microQuests)
            QuestMetric.PATH_CHECKIN -> counter(if (t.pathCheckedIn) 1 else 0)
            QuestMetric.HOLLOW_UNDER -> {
                val budget = state.settings.hollowBudgetMinutes
                val under = t.hollowMinutes <= budget
                QuestProgress(
                    quest, t.hollowMinutes, budget, evening && under, claimed,
                    if (!under) "Over budget" else if (evening) "Held!" else "${t.hollowMinutes}/$budget min",
                )
            }
            QuestMetric.NO_OVERRIDE -> {
                val clean = t.overrides == 0
                QuestProgress(
                    quest, if (clean) 0 else t.overrides, 0, evening && clean, claimed,
                    if (!clean) "Seal broken" else if (evening) "Intact!" else "Intact so far",
                )
            }
        }
    }

    fun dailyProgress(state: GameState, clock: Clock): List<QuestProgress> =
        dailyFor(state, clock).map { progress(it, state, clock) }

    fun trialChestReady(state: GameState, clock: Clock): Boolean =
        !state.today.trialChestClaimed && dailyFor(state, clock).all { it.id in state.today.questsClaimed }

    fun weeklyBossName(clock: Clock): String {
        val weekIndex = clock.weekStart.toEpochDay() / 7
        return Content.weeklyBosses[Math.floorMod(weekIndex, Content.weeklyBosses.size.toLong()).toInt()]
    }
}
