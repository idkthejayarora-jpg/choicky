package com.choicky.core.social

import com.choicky.core.Stat
import java.time.LocalDate
import java.time.Period
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.serialization.Serializable

/**
 * The social layer's fixed vocabulary and rules, shared by the app and the
 * server so the two can never disagree about a hobby id, a limit or who may
 * see whom. See SOCIAL.md.
 */
data class Hobby(val id: String, val name: String, val stat: Stat)

object Hobbies {
    val all: List<Hobby> = listOf(
        // Focus
        Hobby("chess", "Chess", Stat.FOCUS),
        Hobby("coding", "Coding", Stat.FOCUS),
        Hobby("writing", "Writing", Stat.FOCUS),
        Hobby("board_games", "Board games", Stat.FOCUS),
        Hobby("puzzles", "Puzzles", Stat.FOCUS),
        Hobby("speedcubing", "Speedcubing", Stat.FOCUS),
        Hobby("calligraphy", "Calligraphy", Stat.FOCUS),
        Hobby("coworking", "Co-working sessions", Stat.FOCUS),
        // Intellect
        Hobby("books", "Books", Stat.INTELLECT),
        Hobby("languages", "Languages", Stat.INTELLECT),
        Hobby("history", "History", Stat.INTELLECT),
        Hobby("science", "Science", Stat.INTELLECT),
        Hobby("philosophy", "Philosophy", Stat.INTELLECT),
        Hobby("quizzing", "Quizzing", Stat.INTELLECT),
        Hobby("debate", "Debate", Stat.INTELLECT),
        Hobby("museums", "Museums", Stat.INTELLECT),
        // Vitality
        Hobby("running", "Running", Stat.VITALITY),
        Hobby("bouldering", "Bouldering", Stat.VITALITY),
        Hobby("gym", "Gym", Stat.VITALITY),
        Hobby("cycling", "Cycling", Stat.VITALITY),
        Hobby("football", "Football", Stat.VITALITY),
        Hobby("badminton", "Badminton", Stat.VITALITY),
        Hobby("yoga", "Yoga", Stat.VITALITY),
        Hobby("trekking", "Trekking", Stat.VITALITY),
        Hobby("cricket", "Cricket", Stat.VITALITY),
        Hobby("pickleball", "Pickleball", Stat.VITALITY),
        // Spirit
        Hobby("meditation", "Meditation", Stat.SPIRIT),
        Hobby("journaling", "Journaling", Stat.SPIRIT),
        Hobby("volunteering", "Volunteering", Stat.SPIRIT),
        Hobby("nature_walks", "Nature walks", Stat.SPIRIT),
        Hobby("birdwatching", "Birdwatching", Stat.SPIRIT),
        Hobby("stargazing", "Stargazing", Stat.SPIRIT),
        Hobby("gardening", "Gardening", Stat.SPIRIT),
        Hobby("breathwork", "Breathwork", Stat.SPIRIT),
        // Craft
        Hobby("photography", "Photography", Stat.CRAFT),
        Hobby("pottery", "Pottery", Stat.CRAFT),
        Hobby("cooking", "Cooking", Stat.CRAFT),
        Hobby("baking", "Baking", Stat.CRAFT),
        Hobby("sketching", "Sketching", Stat.CRAFT),
        Hobby("guitar", "Guitar", Stat.CRAFT),
        Hobby("dance", "Dance", Stat.CRAFT),
        Hobby("film_making", "Film-making", Stat.CRAFT),
        Hobby("poetry", "Poetry", Stat.CRAFT),
        // Bond
        Hobby("live_music", "Live music", Stat.BOND),
        Hobby("stand_up", "Stand-up comedy", Stat.BOND),
        Hobby("theatre", "Theatre", Stat.BOND),
        Hobby("food_walks", "Food walks", Stat.BOND),
        Hobby("cafe_hopping", "Café hopping", Stat.BOND),
        Hobby("karaoke", "Karaoke", Stat.BOND),
        Hobby("road_trips", "Road trips", Stat.BOND),
        Hobby("dinner_parties", "Dinner parties", Stat.BOND),
        Hobby("films", "Films", Stat.BOND),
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
        Prompt("hoping", "I'm hoping to meet someone who"),
        Prompt("win", "A small win from this week"),
        Prompt("learning", "Currently learning"),
        Prompt("opinion", "A hobby opinion I'll defend"),
        Prompt("first_date", "A first date I'd actually enjoy"),
        Prompt("green_flag", "A green flag I look for"),
    )
    private val byId = all.associateBy { it.id }
    operator fun get(id: String): Prompt? = byId[id]
}

/**
 * A city and its centre, used for distance when someone hasn't said where they're around.
 * [open] ones take new people; the rest have a waiting list, and anyone already there stays.
 * [also] is what else people type for it.
 */
data class City(val id: String, val name: String, val lat: Double, val lng: Double, val open: Boolean = false, val also: List<String> = emptyList())

/**
 * Cities. Discovery and plans stay inside one, so density stays in one place. Delhi and Mumbai
 * open first, and each has a map of its own ([Worlds]). The server can open others without an
 * update to the app (OPEN_CITIES).
 *
 * It's Mumbai everywhere in the app. The old name is a live political argument there, and it's
 * understood if someone types it.
 */
object Cities {
    val all: List<City> = listOf(
        City("bengaluru", "Bengaluru", 12.972, 77.594),
        City("mumbai", "Mumbai", 19.076, 72.878, open = true, also = listOf("Bombay", "Bambai", "Thane", "Navi Mumbai")),
        City("delhi_ncr", "Delhi NCR", 28.614, 77.209, open = true, also = listOf("Delhi", "New Delhi", "Dilli", "NCR")),
        City("hyderabad", "Hyderabad", 17.385, 78.487),
        City("pune", "Pune", 18.520, 73.857),
        City("chennai", "Chennai", 13.083, 80.271),
        City("kolkata", "Kolkata", 22.573, 88.364),
        City("ahmedabad", "Ahmedabad", 23.023, 72.571),
        City("jaipur", "Jaipur", 26.912, 75.787),
        City("chandigarh", "Chandigarh", 30.733, 76.779),
        City("kochi", "Kochi", 9.931, 76.267),
        City("goa", "Goa", 15.491, 73.828),
        City("indore", "Indore", 22.720, 75.858),
        City("lucknow", "Lucknow", 26.847, 80.947),
    )
    private val byId = all.associateBy { it.id }
    operator fun get(id: String): City? = byId[id]
    val open: List<City> = all.filter { it.open }
}

@Serializable
enum class Gender(val label: String, val plural: String) {
    WOMAN("Woman", "Women"),
    MAN("Man", "Men"),
    NONBINARY("Non-binary", "Non-binary people"),
}

/** What someone is here for. Shown on their card and used both as a filter and for who-sees-whom. */
@Serializable
enum class LookingFor(val label: String, val short: String) {
    RELATIONSHIP("A relationship", "Relationship"),
    CASUAL("Something casual", "Casual"),
    FRIENDS("New friends", "Friends"),
    NOT_SURE("Still figuring it out", "Open"),
    ;

    val dating: Boolean get() = this == RELATIONSHIP || this == CASUAL
}

/** Optional on a profile. Shown only if someone chooses to answer. */
@Serializable
enum class Religion(val label: String) {
    HINDU("Hindu"),
    MUSLIM("Muslim"),
    CHRISTIAN("Christian"),
    SIKH("Sikh"),
    JAIN("Jain"),
    BUDDHIST("Buddhist"),
    PARSI("Parsi"),
    JEWISH("Jewish"),
    SPIRITUAL("Spiritual"),
    AGNOSTIC("Agnostic"),
    ATHEIST("Atheist"),
    OTHER("Other"),
}

/** Every social limit in one place. SOCIAL.md quotes these numbers. */
object SocialLimits {
    const val MIN_AGE = 18
    const val MAX_AGE = 100
    const val NAME_MAX = 40
    const val EMAIL_MAX = 254
    const val PASSWORD_MIN = 8
    const val PASSWORD_MAX = 128
    const val PHOTOS_MIN = 4
    const val PHOTOS_MAX = 6
    const val PHOTO_BYTES_MAX = 8 * 1024 * 1024
    const val PHOTO_EDGE_MIN = 320
    const val PHOTO_EDGE_MAX = 1440
    const val PROMPTS = 3
    const val ANSWER_MAX = 200
    const val HOBBIES_MIN = 3
    const val HOBBIES_MAX = 10
    /** Areas someone is usually around: home, work, wherever. */
    const val HAUNTS_MAX = 3
    const val DAILY_LIKES = 30
    const val DECK_SIZE = 20

    /** Someone you passed can come round again after this long, if they're still around. */
    const val PASS_DAYS = 45L

    /** How long the last pass can be taken back. */
    const val REWIND_MINUTES = 10L
    const val MESSAGE_MAX = 1000
    const val PLAN_TITLE_MIN = 3
    const val PLAN_TITLE_MAX = 60
    const val PLAN_PLACE_MAX = 80
    const val PLAN_NOTE_MAX = 300
    const val PLAN_CAPACITY_MIN = 2
    const val PLAN_CAPACITY_MAX = 20
    const val PLAN_DAYS_AHEAD = 60

    /** After changing gender on a profile, women-only plans open up again after this many days. */
    const val WOMEN_ONLY_WAIT_DAYS = 30
    const val REPORT_MAX = 500

    /** Distance filter choices in km; null in [Filters.maxKm] means anywhere in the city. */
    val DISTANCES = listOf(2, 5, 10, 25, 50)
}

object Accounts {
    private val EMAIL = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$")

    /** Trimmed and lower-cased, so one address is one account whatever its capitals. */
    fun normalizeEmail(raw: String): String = raw.trim().lowercase()

    fun emailProblem(raw: String): String? {
        val e = normalizeEmail(raw)
        return when {
            e.isEmpty() -> "Enter your email."
            e.length > SocialLimits.EMAIL_MAX || !EMAIL.matches(e) -> "That email doesn't look right."
            else -> null
        }
    }

    /** Length and the most-guessed passwords. Strength meters beyond this mostly annoy people. */
    fun passwordProblem(password: String, email: String = ""): String? = when {
        password.length < SocialLimits.PASSWORD_MIN -> "Use at least ${SocialLimits.PASSWORD_MIN} characters."
        password.length > SocialLimits.PASSWORD_MAX -> "Use at most ${SocialLimits.PASSWORD_MAX} characters."
        password.lowercase() in COMMON || password.toSet().size < 3 -> "That password is too easy to guess."
        email.isNotBlank() && password.equals(normalizeEmail(email), ignoreCase = true) -> "Don't use your email as your password."
        else -> null
    }

    private val COMMON = setOf(
        "password", "password1", "password123", "12345678", "123456789", "1234567890", "qwertyuiop", "qwerty123",
        "11111111", "iloveyou", "sunshine1", "princess1", "football1", "welcome1", "abc12345", "letmein1",
        "baseball1", "dragon123", "monkey123", "india123", "choicky1", "passw0rd", "admin123", "trustno1",
    )
}

/** Great-circle distance, and the rounding that keeps exact locations private. */
object Geo {
    fun km(aLat: Double, aLng: Double, bLat: Double, bLng: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(bLat - aLat)
        val dLng = Math.toRadians(bLng - aLng)
        val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(aLat)) * cos(Math.toRadians(bLat)) * sin(dLng / 2).pow(2)
        return 2 * r * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    /**
     * Stored locations are snapped to a grid of about a kilometre, and shown
     * distances are whole kilometres, so nobody can be pinpointed by moving
     * around and watching the number change.
     */
    fun coarse(v: Double): Double = (v * 100).roundToInt() / 100.0

    fun label(km: Double): String = if (km < 1.5) "Under 1 km away" else "${km.roundToInt()} km away"
}
