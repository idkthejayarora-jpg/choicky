package com.choicky.core.social

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.Period

fun ageOn(birthDate: LocalDate, today: LocalDate): Int = Period.between(birthDate, today).years

/**
 * Validation shared by the profile builder and the server. Returns human-readable problems;
 * empty means valid. A valid profile can use Plans; Discover also needs [readyForDiscover].
 */
fun ProfileInput.problems(today: LocalDate): List<String> = buildList {
    if (name.isBlank()) add("Add your first name.")
    if (name.trim().length > SocialLimits.NAME_MAX) add("Keep your name under ${SocialLimits.NAME_MAX} characters.")
    val born = runCatching { LocalDate.parse(birthDate) }.getOrNull()
    when {
        born == null -> add("Add your date of birth.")
        ageOn(born, today) < SocialLimits.MIN_AGE -> add("Choicky is for people ${SocialLimits.MIN_AGE} and over.")
        ageOn(born, today) > SocialLimits.MAX_AGE -> add("Check your date of birth.")
    }
    if (Cities[city] == null) add("Pick your city.")
    if (haunts != null && haunts.distinct().size > SocialLimits.HAUNTS_MAX) add("Pick at most ${SocialLimits.HAUNTS_MAX} areas.")
    if (haunts.orEmpty().any { Worlds[city]?.area(it) == null }) add("Pick areas in your city.")
    val known = hobbies.distinct().filter { Hobbies[it] != null }
    if (known.size != hobbies.size) add("Some hobbies aren't recognised.")
    if (known.size < SocialLimits.HOBBIES_MIN) add("Pick at least ${SocialLimits.HOBBIES_MIN} hobbies.")
    if (known.size > SocialLimits.HOBBIES_MAX) add("Pick at most ${SocialLimits.HOBBIES_MAX} hobbies.")
    if (answers.size > SocialLimits.PROMPTS) add("Answer at most ${SocialLimits.PROMPTS} prompts.")
    if (answers.map { it.prompt }.distinct().size != answers.size) add("Each prompt can be answered once.")
    answers.forEach { a ->
        if (Prompts[a.prompt] == null) add("One of the prompts isn't recognised.")
        if (a.text.isBlank()) add("Fill in every answer.")
        if (a.text.length > SocialLimits.ANSWER_MAX) add("Keep answers under ${SocialLimits.ANSWER_MAX} characters.")
    }
}

/**
 * What a profile still needs before it can browse Discover and be seen there: what you're
 * looking for, every prompt answered, and enough photos. Empty when it's ready. The same rule
 * decides who the server lets into the deck.
 */
fun ProfileInput.discoverMissing(photos: Int): List<String> = buildList {
    if (lookingFor == null) add("Say what you're looking for.")
    if (answers.size < SocialLimits.PROMPTS) add("Answer ${SocialLimits.PROMPTS} prompts.")
    if (photos < SocialLimits.PHOTOS_MIN) add("Add at least ${SocialLimits.PHOTOS_MIN} photos.")
}

fun ProfileInput.readyForDiscover(photos: Int): Boolean = discoverMissing(photos).isEmpty()

fun Filters.problems(): List<String> = buildList {
    if (genders.isEmpty()) add("Choose who you'd like to see.")
    if (ageMin < SocialLimits.MIN_AGE || ageMax > SocialLimits.MAX_AGE || ageMin > ageMax) add("Check the age range.")
    if (maxKm != null && maxKm !in SocialLimits.DISTANCES) add("Pick one of the distance options.")
}

/** Sensible first filters: everyone you said you'd like to see, from a few years younger to a few older. */
fun Filters.Companion.startingAt(age: Int, genders: List<Gender>): Filters = Filters(
    genders = genders.ifEmpty { Gender.entries.toList() },
    ageMin = maxOf(SocialLimits.MIN_AGE, age - 6),
    ageMax = minOf(SocialLimits.MAX_AGE, age + 8),
)

fun PlanInput.problems(now: Instant): List<String> = buildList {
    val t = title.trim()
    if (t.length < SocialLimits.PLAN_TITLE_MIN || t.length > SocialLimits.PLAN_TITLE_MAX) {
        add("Give the plan a title of ${SocialLimits.PLAN_TITLE_MIN}–${SocialLimits.PLAN_TITLE_MAX} characters.")
    }
    if (Hobbies[hobby] == null) add("Pick the plan's hobby.")
    val start = runCatching { Instant.parse(startsAt) }.getOrNull()
    when {
        start == null -> add("Pick a start time.")
        start.isBefore(now) -> add("The start time has passed.")
        start.isAfter(now.plus(Duration.ofDays(SocialLimits.PLAN_DAYS_AHEAD.toLong()))) ->
            add("Plans can be up to ${SocialLimits.PLAN_DAYS_AHEAD} days ahead.")
    }
    if (area.isBlank() || area.length > SocialLimits.PLAN_PLACE_MAX) add("Add the area, like a neighbourhood.")
    if (venue.isBlank() || venue.length > SocialLimits.PLAN_PLACE_MAX) add("Add the venue (shown only to people who join).")
    if (capacity !in SocialLimits.PLAN_CAPACITY_MIN..SocialLimits.PLAN_CAPACITY_MAX) {
        add("Capacity must be ${SocialLimits.PLAN_CAPACITY_MIN}–${SocialLimits.PLAN_CAPACITY_MAX}.")
    }
    if (note.length > SocialLimits.PLAN_NOTE_MAX) add("Keep the note under ${SocialLimits.PLAN_NOTE_MAX} characters.")
    if (audience !in Audience.forPlans) add("Plans are open to everyone, or to women only.")
}
