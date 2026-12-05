package com.choicky.core.social

import com.choicky.core.Stat
import java.time.LocalDate
import java.time.Period
import kotlinx.serialization.Serializable

/**
 * The social layer's fixed vocabulary, shared by the app and the server so the
 * two can never disagree about a hobby id, a prompt or a limit. See SOCIAL.md.
 */
data class Hobby(val id: String, val name: String, val stat: Stat)

object Hobbies {
    val all: List<Hobby> = listOf(
        // Focus 集
        Hobby("chess", "Chess", Stat.FOCUS),
        Hobby("coding", "Coding", Stat.FOCUS),
        Hobby("writing", "Writing", Stat.FOCUS),
        Hobby("board_games", "Board games", Stat.FOCUS),
        Hobby("puzzles", "Puzzles", Stat.FOCUS),
        Hobby("speedcubing", "Speedcubing", Stat.FOCUS),
        Hobby("calligraphy", "Calligraphy", Stat.FOCUS),
        Hobby("coworking", "Co-working sessions", Stat.FOCUS),
        // Intellect 知
        Hobby("books", "Books", Stat.INTELLECT),
        Hobby("languages", "Languages", Stat.INTELLECT),
        Hobby("history", "History", Stat.INTELLECT),
        Hobby("science", "Science", Stat.INTELLECT),
        Hobby("philosophy", "Philosophy", Stat.INTELLECT),
        Hobby("quizzing", "Quizzing", Stat.INTELLECT),
        Hobby("debate", "Debate", Stat.INTELLECT),
        Hobby("museums", "Museums", Stat.INTELLECT),
        // Vitality 体
        Hobby("running", "Running", Stat.VITALITY),
        Hobby("bouldering", "Bouldering", Stat.VITALITY),
        Hobby("gym", "Gym", Stat.VITALITY),
        Hobby("cycling", "Cycling", Stat.VITALITY),
        Hobby("football", "Football", Stat.VITALITY),
        Hobby("badminton", "Badminton", Stat.VITALITY),
        Hobby("yoga", "Yoga", Stat.VITALITY),
        Hobby("trekking", "Trekking", Stat.VITALITY),
        // Spirit 心
        Hobby("meditation", "Meditation", Stat.SPIRIT),
        Hobby("journaling", "Journaling", Stat.SPIRIT),
        Hobby("volunteering", "Volunteering", Stat.SPIRIT),
        Hobby("nature_walks", "Nature walks", Stat.SPIRIT),
        Hobby("birdwatching", "Birdwatching", Stat.SPIRIT),
        Hobby("stargazing", "Stargazing", Stat.SPIRIT),
        Hobby("gardening", "Gardening", Stat.SPIRIT),
        Hobby("breathwork", "Breathwork", Stat.SPIRIT),
        // Craft 創
        Hobby("photography", "Photography", Stat.CRAFT),
        Hobby("pottery", "Pottery", Stat.CRAFT),
        Hobby("cooking", "Cooking", Stat.CRAFT),
        Hobby("baking", "Baking", Stat.CRAFT),
        Hobby("sketching", "Sketching", Stat.CRAFT),
        Hobby("guitar", "Guitar", Stat.CRAFT),
        Hobby("dance", "Dance", Stat.CRAFT),
        Hobby("film_making", "Film-making", Stat.CRAFT),
        // Bond 絆
        Hobby("live_music", "Live music", Stat.BOND),
        Hobby("stand_up", "Stand-up comedy", Stat.BOND),
        Hobby("theatre", "Theatre", Stat.BOND),
        Hobby("food_walks", "Food walks", Stat.BOND),
        Hobby("cafe_hopping", "Café hopping", Stat.BOND),
        Hobby("karaoke", "Karaoke", Stat.BOND),
        Hobby("road_trips", "Road trips", Stat.BOND),
        Hobby("dinner_parties", "Dinner parties", Stat.BOND),
    )
    private val byId = all.associateBy { it.id }
    operator fun get(id: String): Hobby? = byId[id]
    fun of(stat: Stat): List<Hobby> = all.filter { it.stat == stat }
}

data class Prompt(val id: String, val text: String)

object Prompts {
    val all: List<Prompt> = listOf(
        Prompt("host", "A plan I'd host this weekend"),
        Prompt("swap", "I'll teach you this if you teach me that"),
        Prompt("offline", "My best phone-free hour looks like"),
        Prompt("worst", "The hobby I'm worst at and still love"),
        Prompt("made", "The last thing I made with my hands"),
        Prompt("spot", "The best spot in this city for"),
        Prompt("hoping", "I'm hoping to meet people who"),
        Prompt("win", "A small win from this week"),
        Prompt("learning", "Currently learning"),
        Prompt("opinion", "A hobby opinion I'll defend"),
    )
    private val byId = all.associateBy { it.id }
    operator fun get(id: String): Prompt? = byId[id]
}

data class City(val id: String, val name: String)

/** Launch cities. Matching and plans are per city, so density stays in one place. */
object Cities {
    val all: List<City> = listOf(
        City("bengaluru", "Bengaluru"),
        City("mumbai", "Mumbai"),
        City("delhi_ncr", "Delhi NCR"),
        City("hyderabad", "Hyderabad"),
        City("pune", "Pune"),
        City("chennai", "Chennai"),
        City("kolkata", "Kolkata"),
        City("ahmedabad", "Ahmedabad"),
        City("jaipur", "Jaipur"),
        City("chandigarh", "Chandigarh"),
        City("kochi", "Kochi"),
        City("goa", "Goa"),
        City("indore", "Indore"),
        City("lucknow", "Lucknow"),
    )
    private val byId = all.associateBy { it.id }
    operator fun get(id: String): City? = byId[id]
}

@Serializable
enum class Intent(val label: String) {
    FRIENDS("Friends"),
    DATING("Dating"),
    BOTH("Both"),
    ;

    val dating: Boolean get() = this != FRIENDS
}

@Serializable
enum class Gender(val label: String) {
    WOMAN("Woman"),
    MAN("Man"),
    NONBINARY("Non-binary"),
}

/** Every social limit in one place. SOCIAL.md quotes these numbers. */
object SocialLimits {
    const val MIN_AGE = 18
    const val MAX_AGE = 100
    const val NAME_MAX = 40
    const val HOBBIES_MIN = 3
    const val HOBBIES_MAX = 8
    const val ANSWERS_MAX = 3
    const val ANSWER_MAX = 200
    const val DAILY_PICKS = 6
    const val DAILY_LIKES = 8
    const val COMMENT_MAX = 140
    const val MESSAGE_MAX = 1000
    const val PLAN_TITLE_MIN = 3
    const val PLAN_TITLE_MAX = 60
    const val PLAN_PLACE_MAX = 80
    const val PLAN_NOTE_MAX = 300
    const val PLAN_CAPACITY_MIN = 2
    const val PLAN_CAPACITY_MAX = 20
    const val PLAN_DAYS_AHEAD = 60
    const val REPORT_MAX = 500
}

/** The fields that decide who may see whom. */
data class Seeker(val intent: Intent, val gender: Gender?, val interestedIn: Set<Gender>)

object Matching {
    /**
     * Whether two people may appear to each other. Symmetric by construction:
     * friends meet friends and the open-to-both; dating needs both sides'
     * preferences to fit; two "both" profiles that don't fit romantically can
     * still meet as friends.
     */
    fun compatible(a: Seeker, b: Seeker): Boolean {
        val romantic = a.intent.dating && b.intent.dating && mutual(a, b)
        val friendly = a.intent != Intent.DATING && b.intent != Intent.DATING
        return romantic || friendly
    }

    private fun mutual(a: Seeker, b: Seeker): Boolean =
        a.gender != null && b.gender != null && b.gender in a.interestedIn && a.gender in b.interestedIn

    /** Pick ranking: shared hobbies weigh most, a shared plan next, recent activity breaks ties. */
    fun score(sharedHobbies: Int, sharedPlan: Boolean, activeThisWeek: Boolean): Int =
        sharedHobbies * 3 + (if (sharedPlan) 4 else 0) + (if (activeThisWeek) 1 else 0)
}

fun ageOn(birthDate: LocalDate, today: LocalDate): Int = Period.between(birthDate, today).years

/** Validation shared by the profile form and the server. Returns human-readable problems; empty means valid. */
fun ProfileInput.problems(today: LocalDate): List<String> = buildList {
    if (name.isBlank()) add("Add your first name.")
    if (name.trim().length > SocialLimits.NAME_MAX) add("Keep your name under ${SocialLimits.NAME_MAX} characters.")
    val born = runCatching { LocalDate.parse(birthDate) }.getOrNull()
    when {
        born == null -> add("Add your date of birth.")
        ageOn(born, today) < SocialLimits.MIN_AGE -> add("Choicky Social is for people ${SocialLimits.MIN_AGE} and over.")
        ageOn(born, today) > SocialLimits.MAX_AGE -> add("Check your date of birth.")
    }
    if (Cities[city] == null) add("Pick your city.")
    if (intent.dating) {
        if (gender == null) add("Add your gender, so dating matches fit both ways.")
        if (interestedIn.isEmpty()) add("Choose who you'd like to date.")
    }
    val known = hobbies.distinct().filter { Hobbies[it] != null }
    if (known.size != hobbies.size) add("Some hobbies aren't recognised.")
    if (known.size < SocialLimits.HOBBIES_MIN) add("Pick at least ${SocialLimits.HOBBIES_MIN} hobbies.")
    if (known.size > SocialLimits.HOBBIES_MAX) add("Pick at most ${SocialLimits.HOBBIES_MAX} hobbies.")
    if (answers.size > SocialLimits.ANSWERS_MAX) add("Answer at most ${SocialLimits.ANSWERS_MAX} prompts.")
    if (answers.map { it.prompt }.distinct().size != answers.size) add("Each prompt can be answered once.")
    answers.forEach { a ->
        if (Prompts[a.prompt] == null) add("One of the prompts isn't recognised.")
        if (a.text.isBlank()) add("Fill in or remove empty answers.")
        if (a.text.length > SocialLimits.ANSWER_MAX) add("Keep answers under ${SocialLimits.ANSWER_MAX} characters.")
    }
}

fun PlanInput.problems(now: java.time.Instant): List<String> = buildList {
    val t = title.trim()
    if (t.length < SocialLimits.PLAN_TITLE_MIN || t.length > SocialLimits.PLAN_TITLE_MAX) {
        add("Give the plan a title of ${SocialLimits.PLAN_TITLE_MIN}–${SocialLimits.PLAN_TITLE_MAX} characters.")
    }
    if (Hobbies[hobby] == null) add("Pick the plan's hobby.")
    val start = runCatching { java.time.Instant.parse(startsAt) }.getOrNull()
    when {
        start == null -> add("Pick a start time.")
        start.isBefore(now) -> add("The start time has passed.")
        start.isAfter(now.plus(java.time.Duration.ofDays(SocialLimits.PLAN_DAYS_AHEAD.toLong()))) ->
            add("Plans can be up to ${SocialLimits.PLAN_DAYS_AHEAD} days ahead.")
    }
    if (area.isBlank() || area.length > SocialLimits.PLAN_PLACE_MAX) add("Add the area, like a neighbourhood.")
    if (venue.isBlank() || venue.length > SocialLimits.PLAN_PLACE_MAX) add("Add the venue (shown only to people who join).")
    if (capacity !in SocialLimits.PLAN_CAPACITY_MIN..SocialLimits.PLAN_CAPACITY_MAX) {
        add("Capacity must be ${SocialLimits.PLAN_CAPACITY_MIN}–${SocialLimits.PLAN_CAPACITY_MAX}.")
    }
    if (note.length > SocialLimits.PLAN_NOTE_MAX) add("Keep the note under ${SocialLimits.PLAN_NOTE_MAX} characters.")
}
