package com.choicky.core

import kotlinx.serialization.Serializable

/** The six life stats. Every real-world action levels one of them. */
@Serializable
enum class Stat(val kanji: String, val title: String, val blurb: String) {
    FOCUS("集", "Focus", "Deep work and attention"),
    INTELLECT("知", "Intellect", "Reading and learning"),
    VITALITY("体", "Vitality", "Body, movement, sleep"),
    SPIRIT("心", "Spirit", "Calm, reflection, willpower"),
    CRAFT("創", "Craft", "Skills you build by practice"),
    BOND("絆", "Bond", "Real-world connection"),
}

enum class Rank(val letter: String, val title: String, val minLevel: Int) {
    E("E", "Drifter", 1),
    D("D", "Initiate", 5),
    C("C", "Lantern Bearer", 10),
    B("B", "Fog Breaker", 15),
    A("A", "Kairos Guardian", 20),
    S("S", "Master of the Moment", 30);

    companion object {
        fun forLevel(level: Int): Rank = entries.last { level >= it.minLevel }
    }
}

/** Yori's evolution line. Driven only by real focus minutes, never by taps. */
enum class CompanionStage(val title: String, val minFocusMinutes: Long, val blurb: String) {
    SPARK("Spark", 0, "A flicker of light that barely remembers its name."),
    EMBER("Ember", 120, "Warm and curious. The fog keeps its distance."),
    LANTERN("Lantern", 600, "A steady glow. Small districts relight around you."),
    AURORA("Aurora", 1800, "Ribbons of light. The Drift fears this form."),
    KAIROS("Kairos", 4800, "The spirit of the right moment, fully awake.");

    companion object {
        fun forMinutes(m: Long): CompanionStage = entries.last { m >= it.minFocusMinutes }
    }
}

enum class Mood { RADIANT, HAPPY, CALM, WORRIED, DRAINED, SLEEPY, FIRED_UP }

@Serializable
data class Settings(
    /** Daily minutes allowed on Hollow (distracting) apps before the fog thickens. */
    val hollowBudgetMinutes: Int = 60,
    /** Total daily screen-time goal across every app. */
    val screenGoalMinutes: Int = 180,
    /** Seconds the Gate's breathing ring takes before any choice unlocks. */
    val gateBaseDelaySec: Int = 6,
    val defaultFocusMinutes: Int = 25,
    /** Moon Shrine: during these hours, unlocking a Hollow app costs double. */
    val bedtimeEnabled: Boolean = true,
    val bedtimeStartHour: Int = 23,
    val bedtimeEndHour: Int = 6,
)

@Serializable
data class DayLog(
    val date: String,
    val focusMinutes: Int = 0,
    val focusSessions: Int = 0,
    val resists: Int = 0,
    val gateEncounters: Int = 0,
    val unlocks: Int = 0,
    val unlockMinutes: Int = 0,
    val microQuests: Int = 0,
    val overrides: Int = 0,
    val actionsLogged: Map<String, Int> = emptyMap(),
    val pathCheckedIn: Boolean = false,
    val questsClaimed: Set<String> = emptySet(),
    val trialChestClaimed: Boolean = false,
    val opensByApp: Map<String, Int> = emptyMap(),
    val xpEarned: Long = 0,
    val kiEarned: Int = 0,
    // Measured from the OS and refreshed by the Guardian service.
    val screenMinutes: Int = 0,
    val hollowMinutes: Int = 0,
    val pickups: Int = 0,
) {
    val totalActions: Int get() = actionsLogged.values.sum()
}

@Serializable
data class DaySummary(
    val date: String,
    val screenMinutes: Int,
    val hollowMinutes: Int,
    val focusMinutes: Int,
    val resists: Int,
    val gateEncounters: Int,
    val pickups: Int,
    val clean: Boolean,
    val xpEarned: Long,
)

@Serializable
data class Streak(
    val current: Int = 0,
    val best: Int = 0,
    /** Shields absorb one missed day. Earned every 7 clean days, max 3. */
    val shields: Int = 1,
)

@Serializable
data class FocusSession(
    val startedAt: Long,
    val plannedMinutes: Int,
    val bossName: String,
) {
    val endsAt: Long get() = startedAt + plannedMinutes * 60_000L
    val isRaid: Boolean get() = plannedMinutes >= Balance.RAID_MINUTES
}

@Serializable
data class ActivePath(
    val pathId: String,
    val startedDate: String,
    val checkIns: List<String> = emptyList(),
)

@Serializable
data class WeekLog(
    val weekStart: String,
    val focusMinutes: Int = 0,
    val resists: Int = 0,
    val bossDefeated: Boolean = false,
)

@Serializable
data class GameState(
    val version: Int = 1,
    val onboarded: Boolean = false,
    val heroName: String = "Wanderer",
    val companionName: String = "Yori",
    val xp: Long = 0,
    val ki: Int = 40,
    val statXp: Map<Stat, Long> = Stat.entries.associateWith { 0L },
    val focusStats: Set<Stat> = setOf(Stat.FOCUS, Stat.INTELLECT, Stat.VITALITY),
    val settings: Settings = Settings(),
    val hollowApps: Set<String> = emptySet(),
    val today: DayLog = DayLog(date = ""),
    val history: List<DaySummary> = emptyList(),
    val streak: Streak = Streak(),
    val totalFocusMinutes: Long = 0,
    val totalResists: Long = 0,
    val activePath: ActivePath? = null,
    val completedPaths: List<String> = emptyList(),
    val focus: FocusSession? = null,
    /** package name -> epoch millis until which the Gate stays open. */
    val allowances: Map<String, Long> = emptyMap(),
    val week: WeekLog = WeekLog(weekStart = ""),
    val titles: List<String> = listOf("Wanderer"),
    val equippedTitle: String = "Wanderer",
    val seenChapters: Set<String> = emptySet(),
    /** Average daily screen minutes measured before the user started. */
    val baselineScreenMinutes: Int? = null,
    val baselineHollowMinutes: Int? = null,
) {
    val level: Int get() = Balance.levelForXp(xp)
    val rank: Rank get() = Rank.forLevel(level)
    val stage: CompanionStage get() = CompanionStage.forMinutes(totalFocusMinutes)
    fun statLevel(stat: Stat): Int = Balance.statLevelForXp(statXp[stat] ?: 0L)
}

/** Things the UI should celebrate after an action. */
sealed interface GameEvent {
    data class Gain(val title: String, val xp: Long, val ki: Int, val stat: Stat?) : GameEvent
    data class LevelUp(val level: Int, val rank: Rank, val rankChanged: Boolean) : GameEvent
    data class StatLevelUp(val stat: Stat, val level: Int) : GameEvent
    data class Evolution(val stage: CompanionStage) : GameEvent
    data class TitleUnlocked(val title: String) : GameEvent
    data class BossDefeated(val bossName: String) : GameEvent
    data class Note(val text: String) : GameEvent
}

data class Outcome(val state: GameState, val events: List<GameEvent> = emptyList())
