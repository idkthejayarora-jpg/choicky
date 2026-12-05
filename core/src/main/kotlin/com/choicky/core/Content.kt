package com.choicky.core

/** Original cast. No borrowed IP: every name, look and line here is Choicky's own. */
enum class Mentor(val displayName: String, val role: String, val district: String, val stat: Stat) {
    RIN("Rin Kagari", "Dojo Master", "The Dojo", Stat.FOCUS),
    AO("Professor Ao", "Archivist", "Library of Echoes", Stat.INTELLECT),
    HANA("Captain Hana", "Warden", "Iron Garden", Stat.VITALITY),
    SORA("Elder Sora", "Tea Sage", "Moon Teahouse", Stat.SPIRIT),
    TETSU("Tetsu", "Forgesmith", "The Forge", Stat.CRAFT),
    MEI("Mei", "Guildkeeper", "Guild Hall", Stat.BOND),
}

/** A real-world action the user logs after doing it off-screen. */
data class TrainingAction(
    val id: String,
    val title: String,
    val stat: Stat,
    val xp: Long,
    val dailyCap: Int,
) {
    val ki: Int get() = (xp / 5).toInt()
}

data class MicroQuest(val id: String, val text: String, val stat: Stat, val seconds: Int)

data class SkillPath(
    val id: String,
    val title: String,
    val kanji: String,
    val stat: Stat,
    val mentor: Mentor,
    val pitch: String,
    /** Daily task for days 1-7, 8-14 and 15-21: difficulty ramps each week. */
    val phases: List<String>,
    val reward: String,
) {
    fun taskForDay(dayIndex: Int): String = phases[(dayIndex / 7).coerceIn(0, phases.lastIndex)]
}

enum class QuestMetric { FOCUS_MINUTES, FOCUS_SESSIONS, GATES_HELD, ACTIONS, PATH_CHECKIN, MICRO_QUESTS, HOLLOW_UNDER, NO_OVERRIDE }

enum class QuestKind { FOCUS, REAL_WORLD, RESTRAINT }

data class QuestDef(
    val id: String,
    val title: String,
    val detail: String,
    val metric: QuestMetric,
    val target: Int,
    val stat: Stat,
    val kind: QuestKind,
)

data class StoryLine(val speaker: String, val text: String)

data class Chapter(val id: String, val title: String, val unlockLevel: Int, val lines: List<StoryLine>)

object Content {

    val actions: List<TrainingAction> = listOf(
        TrainingAction("read", "Read 10 pages (book or e-reader)", Stat.INTELLECT, 25, 3),
        TrainingAction("study", "Study a lesson or course module", Stat.INTELLECT, 30, 2),
        TrainingAction("workout", "Work out for 15 minutes", Stat.VITALITY, 30, 2),
        TrainingAction("walk", "Walk outside for 20 minutes", Stat.VITALITY, 25, 2),
        TrainingAction("sleep", "Slept 7+ hours", Stat.VITALITY, 20, 1),
        TrainingAction("cook", "Cook a meal or tidy for 15 minutes", Stat.VITALITY, 15, 2),
        TrainingAction("meditate", "Meditate for 5 minutes", Stat.SPIRIT, 20, 2),
        TrainingAction("journal", "Journal one page", Stat.SPIRIT, 20, 1),
        TrainingAction("practice", "Deliberate practice, 20 minutes", Stat.CRAFT, 30, 3),
        TrainingAction("create", "Make something (draw, write, build)", Stat.CRAFT, 30, 2),
        TrainingAction("talk", "Real conversation (call or meet)", Stat.BOND, 25, 2),
        TrainingAction("help", "Help someone with something", Stat.BOND, 25, 1),
    )

    val microQuests: List<MicroQuest> = listOf(
        MicroQuest("breathe", "Take 6 slow breaths. In for 4, out for 6.", Stat.SPIRIT, 60),
        MicroQuest("water", "Get up and drink a full glass of water.", Stat.VITALITY, 45),
        MicroQuest("squats", "Do 10 slow squats.", Stat.VITALITY, 45),
        MicroQuest("stretch", "Roll your neck and shoulders, 5 times each way.", Stat.VITALITY, 40),
        MicroQuest("farsight", "Look at something 20 feet away for 20 seconds.", Stat.VITALITY, 20),
        MicroQuest("intent", "Say out loud what you actually want right now.", Stat.SPIRIT, 30),
        MicroQuest("tidy", "Put away one thing within arm's reach.", Stat.SPIRIT, 30),
        MicroQuest("recall", "Recall 3 things you learned this week.", Stat.INTELLECT, 45),
        MicroQuest("window", "Walk to a window and name 3 things you see.", Stat.SPIRIT, 40),
    )

    val paths: List<SkillPath> = listOf(
        SkillPath(
            "reader", "The Reader's Path", "読", Stat.INTELLECT, Mentor.AO,
            "Rebuild long-form attention, the skill feeds are designed to erode.",
            listOf(
                "Read 5 pages of a paper book or e-reader. Not your phone.",
                "Read 10 pages, then write one sentence about what stuck.",
                "Read 15 pages without checking anything in between.",
            ),
            "Title: Archivist's Apprentice",
        ),
        SkillPath(
            "iron", "Iron Body", "鉄", Stat.VITALITY, Mentor.HANA,
            "Daily movement is the most proven mood and focus upgrade there is.",
            listOf(
                "10 minutes of movement: push-ups, squats, a brisk walk.",
                "20 minutes: a run, a class, or a bodyweight circuit.",
                "30 minutes, and push one set past comfortable.",
            ),
            "Title: Iron Garden Cadet",
        ),
        SkillPath(
            "stillwater", "Still Water", "静", Stat.SPIRIT, Mentor.SORA,
            "Train the pause between urge and action. That pause is the whole game.",
            listOf(
                "3 minutes of breath meditation, with the phone in another room.",
                "5 minutes. When the mind drifts, notice it and come back.",
                "10 minutes, then note one urge you watched pass.",
            ),
            "Title: Moon Teahouse Regular",
        ),
        SkillPath(
            "polyglot", "Polyglot's Path", "言", Stat.INTELLECT, Mentor.AO,
            "A language in small, daily, spoken doses.",
            listOf(
                "Learn 3 new words and say each in a sentence out loud.",
                "Learn 5 words and review yesterday's, from paper cards.",
                "Learn 8 words and describe your day using some of them.",
            ),
            "Title: Echo Speaker",
        ),
        SkillPath(
            "forge", "The Maker's Forge", "創", Stat.CRAFT, Mentor.TETSU,
            "Deliberate practice on one craft: drawing, code, music, writing.",
            listOf(
                "15 minutes on one craft. Pick the hardest small part.",
                "20 minutes. Copy a master's work, then try it your way.",
                "30 minutes. Finish one small piece and keep it.",
            ),
            "Title: Forge Apprentice",
        ),
        SkillPath(
            "dawn", "Dawn Protocol", "暁", Stat.SPIRIT, Mentor.RIN,
            "Win the first hour. Whoever owns your morning owns your day.",
            listOf(
                "No phone for the first 15 minutes after waking.",
                "No phone for 30 minutes. Light, water, movement first.",
                "No phone for 45 minutes. Plan the day on paper.",
            ),
            "Title: Herald of Dawn",
        ),
        SkillPath(
            "bonds", "Bonds of Kairos", "絆", Stat.BOND, Mentor.MEI,
            "Swap feeds for faces. Real connection is the antidote to the scroll.",
            listOf(
                "Call or voice-chat someone for at least 5 minutes.",
                "Meet someone in person, or have a phone-free meal together.",
                "Ask someone a real question and listen to the whole answer.",
            ),
            "Title: Guild Friend",
        ),
    )

    val questPool: List<QuestDef> = listOf(
        QuestDef("focus25", "Dojo Training", "Focus for 25 minutes", QuestMetric.FOCUS_MINUTES, 25, Stat.FOCUS, QuestKind.FOCUS),
        QuestDef("focus50", "Deep Dive", "Focus for 50 minutes", QuestMetric.FOCUS_MINUTES, 50, Stat.FOCUS, QuestKind.FOCUS),
        QuestDef("sessions2", "Two Rounds", "Finish 2 focus sessions", QuestMetric.FOCUS_SESSIONS, 2, Stat.FOCUS, QuestKind.FOCUS),
        QuestDef("actions2", "Real-World Training", "Log 2 training actions", QuestMetric.ACTIONS, 2, Stat.VITALITY, QuestKind.REAL_WORLD),
        QuestDef("actions3", "Well-Rounded", "Log 3 training actions", QuestMetric.ACTIONS, 3, Stat.CRAFT, QuestKind.REAL_WORLD),
        QuestDef("micro2", "Small Wins", "Complete 2 micro-quests", QuestMetric.MICRO_QUESTS, 2, Stat.SPIRIT, QuestKind.REAL_WORLD),
        QuestDef("path", "Walk the Path", "Check in on your Skill Path", QuestMetric.PATH_CHECKIN, 1, Stat.INTELLECT, QuestKind.REAL_WORLD),
        QuestDef("holdAll", "Hold the Gate", "Buy no time and break no seal today (claim after 8 PM)", QuestMetric.GATES_HELD, 0, Stat.SPIRIT, QuestKind.RESTRAINT),
        QuestDef("budget", "Fog Ward", "Stay within your Hollow budget (claim after 8 PM)", QuestMetric.HOLLOW_UNDER, 0, Stat.SPIRIT, QuestKind.RESTRAINT),
        QuestDef("noOverride", "Unbroken Seal", "Use no emergency overrides (claim after 8 PM)", QuestMetric.NO_OVERRIDE, 0, Stat.SPIRIT, QuestKind.RESTRAINT),
    )

    val weeklyBosses: List<String> = listOf(
        "The Scrollwraith", "Autoplay Oni", "The Notification Hydra", "The Endless Feed",
        "Doom Lantern", "The Like Leech", "Shortform Swarm", "The Midnight Glare",
    )

    val focusFoes: List<String> = listOf(
        "Drift Imp", "Ping Sprite", "Feed Phantom", "Tab Goblin", "Echo Wisp", "Glare Moth",
    )

    val chapters: List<Chapter> = listOf(
        Chapter(
            "prologue", "Prologue: The Last Lantern", 1, listOf(
                StoryLine("Yori", "Oh! You can see me? Then you're not lost in the Drift yet."),
                StoryLine("Yori", "This is Kairos, the city of the right moment. It used to glow all night."),
                StoryLine("Yori", "Then the Drift rolled in: a fog of feeds that never end. People stopped looking up."),
                StoryLine("Yori", "I'm the last lantern spirit. Every minute you spend with real focus gives me light."),
                StoryLine("Yori", "Help me relight the six districts? We'll start small. One choice at a time."),
            ),
        ),
        Chapter(
            "dojo", "Chapter 1: The Dojo Doors", 3, listOf(
                StoryLine("Rin Kagari", "So the spirit found someone. Hm. Your eyes still flick to the glass, I see."),
                StoryLine("Rin Kagari", "Focus is not a gift. It is a muscle, and the Drift feeds on weak ones."),
                StoryLine("Rin Kagari", "Train here daily. Twenty-five minutes. No glancing. Then rest without guilt."),
                StoryLine("Yori", "She's strict, but the Dojo lanterns just flickered on. I felt it!"),
            ),
        ),
        Chapter(
            "library", "Chapter 2: Library of Echoes", 5, listOf(
                StoryLine("Professor Ao", "Ah, a visitor who can sit still for a page. How rare these days."),
                StoryLine("Professor Ao", "The Drift trades depth for novelty. Ten thousand headlines, zero understanding."),
                StoryLine("Professor Ao", "Read slowly. Write one line about it. Knowledge you can't recall is just noise."),
            ),
        ),
        Chapter(
            "garden", "Chapter 3: The Iron Garden", 10, listOf(
                StoryLine("Captain Hana", "You've been sitting for a long time, recruit. The body keeps score."),
                StoryLine("Captain Hana", "Every urge to scroll is energy looking for a job. Give it one. Ten squats."),
                StoryLine("Yori", "Lantern Bearer! I can light a whole street now!"),
            ),
        ),
        Chapter(
            "teahouse", "Chapter 4: Moon Teahouse", 15, listOf(
                StoryLine("Elder Sora", "Sit. The tea is hot, so you must wait. Waiting is the lesson."),
                StoryLine("Elder Sora", "Between the urge and the tap there is a gap. Small at first. You are widening it."),
                StoryLine("Elder Sora", "One day the gap will be wide enough to live in. That is freedom."),
            ),
        ),
        Chapter(
            "forge", "Chapter 5: Sparks at the Forge", 20, listOf(
                StoryLine("Tetsu", "Consumers stare at screens. Makers put things into the world. Which are you?"),
                StoryLine("Tetsu", "Pick one craft. Practice the part you're worst at. Repeat until it's boring, then harder."),
                StoryLine("Yori", "Guardian rank... the fog is thinning over half the city!"),
            ),
        ),
        Chapter(
            "guild", "Chapter 6: The Guild Hall", 30, listOf(
                StoryLine("Mei", "Welcome home. We kept a seat for you, even when you were lost in the fog."),
                StoryLine("Mei", "The Drift isolates. Every real conversation is a lantern it can't put out."),
                StoryLine("Yori", "Master of the Moment. You don't need me to choose anymore. But I'm staying anyway!"),
            ),
        ),
    )

    fun action(id: String): TrainingAction? = actions.firstOrNull { it.id == id }
    fun path(id: String): SkillPath? = paths.firstOrNull { it.id == id }
    fun micro(id: String): MicroQuest? = microQuests.firstOrNull { it.id == id }
    fun quest(id: String): QuestDef? = questPool.firstOrNull { it.id == id }

    fun companionLine(mood: Mood, seed: Int): String {
        val lines = when (mood) {
            Mood.RADIANT -> listOf(
                "I'm glowing! The fog can't even see us today.",
                "This is what Kairos felt like before the Drift.",
                "Look at you, choosing on purpose. I love it here.",
            )
            Mood.HAPPY -> listOf(
                "Good rhythm today. Want to train a little?",
                "The lanterns are steady. Keep it gentle and consistent.",
                "One focus round and I'll do a little spin. Promise.",
            )
            Mood.CALM -> listOf(
                "A quiet start. What's one thing that matters today?",
                "Morning, partner. The Drift is weakest before it's fed.",
                "Let's pick our first quest together.",
            )
            Mood.WORRIED -> listOf(
                "The fog's getting thick... maybe a walk?",
                "Past the Hollow budget. No drama: what's one thing you can do off-screen now?",
                "Try one micro-quest? Ten squats beats ten more reels.",
            )
            Mood.DRAINED -> listOf(
                "Heavy fog day. Everyone has them, and one day doesn't define the week.",
                "Tomorrow's a fresh page. Tonight, maybe put the phone on its charger across the room?",
                "It happens. What would make tomorrow 10% better?",
            )
            Mood.SLEEPY -> listOf(
                "Moon Shrine hours... screens off soon? *yawn*",
                "Sleep is training too. Captain Hana says so.",
                "Let's both rest. The city glows brighter after sleep.",
            )
            Mood.FIRED_UP -> listOf(
                "We're in the Dojo! I'm guarding the gate. Go!",
                "Focus mode! Nothing gets past me.",
                "Every minute here is light. Keep going!",
            )
        }
        return lines[Math.floorMod(seed, lines.size)]
    }

    fun gateLine(opensToday: Int, focusActive: Boolean, overBudget: Boolean): String = when {
        focusActive -> "We're mid-training! The Dojo doors are sealed until the timer ends."
        overBudget -> "The fog is thick today. You're past your Hollow budget."
        opensToday == 0 -> "First visit today. Is this a choice, or a reflex?"
        opensToday < 3 -> "Back again. What were you hoping to find?"
        else -> "Visit #${opensToday + 1}. The Drift is calling hard today. Breathe with me."
    }
}
