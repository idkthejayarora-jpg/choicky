package com.choicky.core.social

import kotlinx.serialization.Serializable

/*
 * Wire types for the social API, compiled into both the app and the server.
 * Times are ISO-8601 strings: instants as "2026-12-05T18:30:00Z", dates as
 * "1998-04-12". Photos are referenced by id and fetched from /api/photos/{id}.
 */

@Serializable
data class SignUp(val email: String, val password: String)

@Serializable
data class SignIn(val email: String, val password: String)

@Serializable
data class AuthReply(val token: String, val userId: String, val hasProfile: Boolean)

@Serializable
data class Answer(val prompt: String, val text: String)

/**
 * A profile. Sign-up asks for the essentials (name, birthday, gender, city, hobbies), which is
 * enough for Plans; [lookingFor], the prompt answers and photos come later, when someone opens
 * Discover (see [readyForDiscover]).
 */
@Serializable
data class ProfileInput(
    val name: String,
    val birthDate: String,
    val gender: Gender,
    val lookingFor: LookingFor? = null,
    val religion: Religion? = null,
    val city: String,
    val hobbies: List<String>,
    val answers: List<Answer>,
)

/**
 * Who someone wants to see. Every filter works both ways: two people appear
 * to each other only if each fits the other's filters, so no swipe is spent on
 * someone who could never see you back. Empty lists mean "anyone".
 */
@Serializable
data class Filters(
    val genders: List<Gender> = Gender.entries.toList(),
    val ageMin: Int = SocialLimits.MIN_AGE,
    val ageMax: Int = 60,
    /** Null: anywhere in the city. */
    val maxKm: Int? = null,
    val lookingFor: List<LookingFor> = emptyList(),
    val religions: List<Religion> = emptyList(),
)

/** Rounded to about a kilometre on the phone before it is sent, and again on the server. */
@Serializable
data class LocationInput(val lat: Double, val lng: Double)

@Serializable
data class PublicProfile(
    val id: String,
    val name: String,
    val age: Int,
    val city: String,
    val gender: Gender,
    /** Null until they've set up Discover. */
    val lookingFor: LookingFor? = null,
    val religion: Religion? = null,
    val hobbies: List<String>,
    val answers: List<Answer>,
    val photos: List<String>,
    /** Whole kilometres from the viewer; null on your own profile. */
    val distanceKm: Int? = null,
    /** Filled in relative to the viewer. */
    val sharedHobbies: List<String> = emptyList(),
    /** A plan you were both on, once it has happened (and, if anyone said who came, you were both there). */
    val metAt: String? = null,
    /** A plan you're both going to that hasn't started. */
    val goingTo: String? = null,
)

@Serializable
data class Me(
    val userId: String,
    val email: String,
    val profile: PublicProfile? = null,
    val input: ProfileInput? = null,
    /** Uploaded photos in order, including before the profile is complete. */
    val photos: List<String> = emptyList(),
    val filters: Filters = Filters(),
    val located: Boolean = false,
    val likesLeft: Int = SocialLimits.DAILY_LIKES,
)

@Serializable
data class Deck(val cards: List<PublicProfile>, val likesLeft: Int)

@Serializable
data class SwipeInput(val to: String, val like: Boolean)

/** [match] is set when the like was mutual, so the app can celebrate at once. */
@Serializable
data class SwipeReply(val match: MatchSummary? = null, val likesLeft: Int)

@Serializable
data class PhotoOrder(val ids: List<String>)

@Serializable
data class PhotoList(val ids: List<String>)

@Serializable
data class Message(val id: Long, val from: String, val body: String, val at: String, val plan: PlanInvite? = null)

/** A message, or with [planId] an invitation to a plan you host or joined ([body] may then be blank). */
@Serializable
data class MessageInput(val body: String, val planId: String? = null)

/** The plan a message invites someone to: enough for its card in the chat. */
@Serializable
data class PlanInvite(val id: String, val hobby: String, val title: String, val startsAt: String, val area: String, val cancelled: Boolean = false)

@Serializable
data class MatchSummary(val id: String, val other: PublicProfile, val lastMessage: Message? = null, val createdAt: String)

@Serializable
data class PersonRef(val id: String, val name: String)

/** Who a plan is open to. Women-only plans are hosted by women and only women can see or join them. */
@Serializable
enum class Audience(val label: String) {
    EVERYONE("Everyone"),
    WOMEN("Women only"),
}

@Serializable
data class PlanInput(
    val hobby: String,
    val title: String,
    val startsAt: String,
    val area: String,
    val venue: String,
    val capacity: Int,
    val note: String = "",
    val audience: Audience = Audience.EVERYONE,
)

@Serializable
data class PlanSummary(
    val id: String,
    val hobby: String,
    val title: String,
    val startsAt: String,
    val city: String,
    val area: String,
    val capacity: Int,
    val going: Int,
    val joined: Boolean,
    val isHost: Boolean,
    val host: PersonRef,
    /** Only for the host and people who joined. */
    val venue: String? = null,
    val note: String = "",
    val cancelled: Boolean = false,
    val audience: Audience = Audience.EVERYONE,
    /** The plan has started and you can say who came, until [Credit.CHECK_IN_HOURS] hours after the start. */
    val checkInOpen: Boolean = false,
)

/**
 * What happened since a moment, so the app can tell someone while it's closed. The app sends
 * [now] back as the next `since`, so nothing is told twice. Likes are only counted, never named:
 * they go into one digest a day at most, so nobody is pulled back to the app for each one.
 */
@Serializable
data class Updates(
    val now: String,
    val matches: List<NewMatch> = emptyList(),
    val messages: List<NewMessages> = emptyList(),
    val plans: List<PlanChange> = emptyList(),
    val likes: Int = 0,
)

@Serializable
data class NewMatch(val matchId: String, val name: String)

/** Messages from [name] since then: how many, and the latest. */
@Serializable
data class NewMessages(val matchId: String, val name: String, val count: Int, val last: String)

@Serializable
data class PlanChange(val planId: String, val title: String, val kind: PlanChangeKind)

@Serializable
enum class PlanChangeKind { CANCELLED, REMOVED }

/** [marked] is who you said came, while check-in is open. */
@Serializable
data class PlanDetail(val plan: PlanSummary, val attendees: List<PersonRef> = emptyList(), val marked: List<String> = emptyList())

/** Everyone you saw at the plan. Sending it again replaces your earlier answer. */
@Serializable
data class AttendanceInput(val present: List<String>)

@Serializable
data class UserRef(val user: String)

@Serializable
data class ReportInput(val user: String, val reason: String)

@Serializable
data class ApiError(val error: String, val message: String)
