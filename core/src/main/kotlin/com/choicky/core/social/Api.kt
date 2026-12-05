package com.choicky.core.social

import kotlinx.serialization.Serializable

/*
 * Wire types for the social API, compiled into both the app and the server.
 * Times are ISO-8601 strings: instants as "2026-12-05T18:30:00Z", dates as
 * "1998-04-12".
 */

@Serializable
data class AuthStart(val phone: String)

/** [devCode] is present only when the server runs in dev mode (no SMS provider). */
@Serializable
data class AuthStartReply(val resendInSeconds: Int, val devCode: String? = null)

@Serializable
data class AuthVerify(val phone: String, val code: String)

@Serializable
data class AuthVerifyReply(val token: String, val userId: String, val hasProfile: Boolean)

@Serializable
data class Answer(val prompt: String, val text: String)

@Serializable
data class ProfileInput(
    val name: String,
    val birthDate: String,
    val city: String,
    val intent: Intent,
    val gender: Gender? = null,
    val interestedIn: List<Gender> = emptyList(),
    val hobbies: List<String>,
    val answers: List<Answer> = emptyList(),
    /** From the Choicky game on the phone; shown as "from Choicky", never as verified. */
    val rank: String? = null,
    val paths: List<String> = emptyList(),
)

@Serializable
data class PublicProfile(
    val id: String,
    val name: String,
    val age: Int,
    val city: String,
    val intent: Intent,
    val gender: Gender? = null,
    val hobbies: List<String>,
    val answers: List<Answer>,
    val rank: String? = null,
    val paths: List<String> = emptyList(),
    /** Filled in relative to the viewer. */
    val sharedHobbies: List<String> = emptyList(),
    val metAt: String? = null,
)

@Serializable
data class Me(
    val userId: String,
    val phone: String,
    val profile: PublicProfile? = null,
    val input: ProfileInput? = null,
    val likesLeft: Int = SocialLimits.DAILY_LIKES,
)

@Serializable
data class Picks(val picks: List<PublicProfile>, val likesLeft: Int)

/** [target] is "hobby:<hobbyId>" or "answer:<promptId>": the part of the profile being liked. */
@Serializable
data class LikeInput(val to: String, val target: String, val comment: String? = null)

@Serializable
data class LikeReply(val matchId: String? = null, val likesLeft: Int)

@Serializable
data class IncomingLike(val from: PublicProfile, val target: String, val comment: String? = null, val at: String)

@Serializable
data class Message(val id: Long, val from: String, val body: String, val at: String)

@Serializable
data class MessageInput(val body: String)

@Serializable
data class MatchSummary(val id: String, val other: PublicProfile, val lastMessage: Message? = null, val createdAt: String)

@Serializable
data class PersonRef(val id: String, val name: String)

@Serializable
data class PlanInput(
    val hobby: String,
    val title: String,
    val startsAt: String,
    val area: String,
    val venue: String,
    val capacity: Int,
    val note: String = "",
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
)

@Serializable
data class PlanDetail(val plan: PlanSummary, val attendees: List<PersonRef> = emptyList())

@Serializable
data class UserRef(val user: String)

@Serializable
data class ReportInput(val user: String, val reason: String)

@Serializable
data class ApiError(val error: String, val message: String)

/** Helpers for the [LikeInput.target] format. */
object LikeTarget {
    fun hobby(id: String) = "hobby:$id"
    fun answer(promptId: String) = "answer:$promptId"

    /** Whether [target] names something actually on [profile]. */
    fun valid(target: String, profile: PublicProfile): Boolean {
        val kind = target.substringBefore(':')
        val id = target.substringAfter(':', "")
        return when (kind) {
            "hobby" -> id in profile.hobbies
            "answer" -> profile.answers.any { it.prompt == id }
            else -> false
        }
    }

    /** Human label, e.g. "Bouldering" or "A plan I'd host this weekend". */
    fun label(target: String): String {
        val id = target.substringAfter(':', "")
        return when (target.substringBefore(':')) {
            "hobby" -> Hobbies[id]?.name ?: id
            "answer" -> Prompts[id]?.text ?: id
            else -> target
        }
    }
}
