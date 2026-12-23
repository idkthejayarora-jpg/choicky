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
    /** Areas they're usually around, by [Area] id; only for distance, and never shown to anyone. Null leaves them as they were. */
    val haunts: List<String>? = null,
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

/** Asks for a code by email, to set a new password. The answer is the same whether or not there's an account. */
@Serializable
data class ForgotPassword(val email: String)

@Serializable
data class ResetPassword(val email: String, val code: String, val password: String)

/** The code from the email that proves an address is yours. */
@Serializable
data class VerifyEmail(val code: String)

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
    /** On Discover's cards: one true line about the two of you, like "You're two of 9 people here into pottery". */
    val why: String? = null,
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
    /** Cities taking new people. */
    val openCities: List<String> = Cities.open.map { it.id },
    /** The city they've asked to be told about. */
    val waitingFor: String? = null,
    /** False only when the server can send email and this address hasn't been confirmed. Hosting a plan asks for it. */
    val emailVerified: Boolean = true,
)

/** What you've done off the phone, from plans people confirmed you were at. Only you see it. */
@Serializable
data class Passport(
    val plans: Int = 0,
    val hosted: Int = 0,
    /** Different people you've been at a plan with. */
    val people: Int = 0,
    /** Chores someone else says you turned up for. */
    val chores: Int = 0,
    /** A stamp for each hobby you've turned up for, most recent first. */
    val stamps: List<Stamp> = emptyList(),
)

/** [last] is the date of the latest plan, like "2026-12-05". */
@Serializable
data class Stamp(val hobby: String, val times: Int, val last: String)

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

/** [photo] is their main photo, where the viewer may see who they are. */
@Serializable
data class PersonRef(val id: String, val name: String, val photo: String? = null)

/**
 * Who a plan or a chore is open to. Women-only ones are posted by women and only women can see
 * them. [KNOWN] is for chores: people whoever posted it has matched with or met.
 */
@Serializable
enum class Audience(val label: String) {
    EVERYONE("Everyone"),
    WOMEN("Women only"),
    KNOWN("People I know"),
    ;

    companion object {
        /** What a plan can be; a plan for people you know is a message to them. */
        val forPlans = listOf(EVERYONE, WOMEN)
    }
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
    /** The [Area] it's in, where the city has a map. */
    val place: String? = null,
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
    /** One of the few lifted above the list for you; see [PlanPicks]. */
    val pick: Boolean = false,
    /** Why it might suit you, like "Someone you've met is going". Never says who. */
    val why: String? = null,
    /** The [Area] it's in, where the city has a map. */
    val place: String? = null,
    /** Whole kilometres from where you're usually around to that area. */
    val km: Int? = null,
)

/**
 * A hobby people here share that nobody is hosting. [people] list it, [interested] have said
 * they're in ([mine]: you have), and [ready] means that's enough for a group; see [Sparks].
 */
@Serializable
data class Spark(val hobby: String, val people: Int, val interested: Int, val mine: Boolean, val ready: Boolean)

@Serializable
data class SparkInput(val on: Boolean)

/** A line in a plan's group chat, which only people on the plan can read. */
@Serializable
data class PlanMessage(val id: Long, val from: PersonRef, val body: String, val at: String)

@Serializable
data class PlanMessageInput(val body: String)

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
    /** New lines in the group chats of plans you're on. */
    val planMessages: List<NewPlanMessages> = emptyList(),
    /** Hobbies you said you're in for that now have a plan you can join. */
    val sparked: List<SparkedPlan> = emptyList(),
    /** Hobbies you said you're in for that just reached a group, and need someone to host. */
    val ready: List<String> = emptyList(),
    val chores: List<ChoreNews> = emptyList(),
    val commutes: List<CommuteNews> = emptyList(),
)

/** [from] wrote [last], the latest of [count] new lines. [chore] when it's a chore's chat, not a plan's. */
@Serializable
data class NewPlanMessages(val planId: String, val title: String, val count: Int, val from: String, val last: String, val chore: Boolean = false)

/** Something happened to a chore of yours, or one you're in. [who] did it. A no is never news. */
@Serializable
data class ChoreNews(val id: String, val kind: ChoreKind, val what: ChoreNewsKind, val who: String, val startsAt: String)

@Serializable
enum class ChoreNewsKind { ASKED, ACCEPTED, CANCELLED, LEFT }

/** Where Google can reach this phone, so news arrives when it happens. */
@Serializable
data class PushInput(val token: String)

@Serializable
data class SparkedPlan(val planId: String, val title: String, val hobby: String)

@Serializable
data class NewMatch(val matchId: String, val name: String)

/** Messages from [name] since then: how many, and the latest. */
@Serializable
data class NewMessages(val matchId: String, val name: String, val count: Int, val last: String)

@Serializable
data class PlanChange(val planId: String, val title: String, val kind: PlanChangeKind)

@Serializable
enum class PlanChangeKind { CANCELLED, REMOVED }

/**
 * [marked] is who you said came, while check-in is open. [blockedGoing] is true when someone you
 * blocked is on this plan too: they aren't in [attendees], but you should know before you go.
 */
@Serializable
data class PlanDetail(
    val plan: PlanSummary,
    val attendees: List<PersonRef> = emptyList(),
    val marked: List<String> = emptyList(),
    val blockedGoing: Boolean = false,
)

/** Everyone you saw at the plan. Sending it again replaces your earlier answer. */
@Serializable
data class AttendanceInput(val present: List<String>)

@Serializable
data class UserRef(val user: String)

/** What a report is about, so the serious ones are looked at first. */
@Serializable
enum class ReportKind(val label: String) {
    HARASSMENT("Harassment or threats"),
    UNSAFE("Felt unsafe meeting"),
    MONEY("Asked for money"),
    SEXUAL("Unwanted sexual content"),
    UNDERAGE("Might be under 18"),
    FAKE("Fake profile or scam"),
    SPAM("Selling or spam"),
    OTHER("Something else"),
}

/**
 * With [shareChat], the messages between the two of you go with the report for our team to read.
 * Without it they never see them: reporting ends the match, and its messages with it.
 */
@Serializable
data class ReportInput(val user: String, val reason: String, val kind: ReportKind = ReportKind.OTHER, val shareChat: Boolean = false)

@Serializable
data class ApiError(val error: String, val message: String)
