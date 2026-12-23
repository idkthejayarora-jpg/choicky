package com.choicky.app.net

import com.choicky.core.Stat
import com.choicky.core.social.ChoreBoard
import com.choicky.core.social.ChoreDetail
import com.choicky.core.social.ChoreInput
import com.choicky.core.social.CityPulse
import com.choicky.core.social.Commute
import com.choicky.core.social.CommuteInput
import com.choicky.core.social.Filters
import com.choicky.core.social.Gender
import com.choicky.core.social.LocationInput
import com.choicky.core.social.MatchSummary
import com.choicky.core.social.Me
import com.choicky.core.social.Message
import com.choicky.core.social.Passport
import com.choicky.core.social.PlanDetail
import com.choicky.core.social.PlanInput
import com.choicky.core.social.PlanMessage
import com.choicky.core.social.PlanSummary
import com.choicky.core.social.ProfileInput
import com.choicky.core.social.PublicProfile
import com.choicky.core.social.ReportKind
import com.choicky.core.social.SocialLimits
import com.choicky.core.social.Spark
import com.choicky.core.social.readyForDiscover

/*
 * The social layer's state and intents, as plain data. This package has no
 * Android imports, so the server's tests compile it and drive it against a
 * real server, and the desktop preview harness renders the screens from it.
 */

sealed interface SocialPhase {
    /** This build has no server address (CHOICKY_API_URL was empty when it was built). */
    data object Unavailable : SocialPhase
    data object Loading : SocialPhase
    /** Signed in, but the server couldn't be reached at start-up. */
    data class Offline(val message: String) : SocialPhase
    data object SignedOut : SocialPhase
    /** Signed in without a profile yet: sign-up's essentials (name, birthday, gender, city, hobbies) still to do. */
    data object NeedsProfile : SocialPhase
    data object Ready : SocialPhase
}

data class SocialState(
    val phase: SocialPhase = SocialPhase.Unavailable,
    val me: Me? = null,
    /** Discover's cards, top card first. */
    val deck: List<PublicProfile> = emptyList(),
    val deckLoaded: Boolean = false,
    val likesLeft: Int = SocialLimits.DAILY_LIKES,
    /** A match that just happened, shown as a celebration until dismissed. */
    val newMatch: MatchSummary? = null,
    val matches: List<MatchSummary> = emptyList(),
    /** [matches] has come from the server at least once, so empty means none, not not-yet. */
    val matchesLoaded: Boolean = false,
    val plans: List<PlanSummary> = emptyList(),
    val myPlans: List<PlanSummary> = emptyList(),
    /** [myPlans] has come from the server at least once since signing in (so empty means none, not not-yet). */
    val plansLoaded: Boolean = false,
    val planFilter: Stat? = null,
    val openPlan: PlanDetail? = null,
    /** Hobbies people here share that nobody is hosting. */
    val sparks: List<Spark> = emptyList(),
    /** Group chats by plan id, oldest line first. */
    val planChats: Map<String, List<PlanMessage>> = emptyMap(),
    val passport: Passport? = null,
    /** What's on in your city, by area. */
    val pulse: CityPulse? = null,
    /** Trains you take, and busy ones you might. */
    val commutes: List<Commute> = emptyList(),
    val chores: ChoreBoard = ChoreBoard(),
    val choresLoaded: Boolean = false,
    val openChore: ChoreDetail? = null,
    /** A chore that was opened and isn't there any more: taken down, or not for you. */
    val choreGone: String? = null,
    /** The one you've just put up, until the screen has gone to it. */
    val chorePosted: String? = null,
    /** The introduction to Chores has been watched on this phone. */
    val choresSeen: Boolean = true,
    /** The card just passed, while it can still be taken back. */
    val passed: PublicProfile? = null,
    /** Someone from a plan's guest list, opened to see who they are. */
    val person: PublicProfile? = null,
    /** Messages by match id, oldest first. */
    val threads: Map<String, List<Message>> = emptyMap(),
    /** What you've written that the server hasn't got yet, by match or plan id. */
    val outbox: Map<String, List<Outgoing>> = emptyMap(),
    /** The address a new-password code was sent to, while it's being entered. */
    val resetFor: String? = null,
    /** Asked for by hosting a plan: the email needs confirming first. */
    val askVerify: Boolean = false,
    /** Photo uploads still in flight. */
    val uploading: Int = 0,
    val busy: Boolean = false,
    /** A short message for the person, shown once and then cleared. */
    val notice: Notice? = null,
) {
    val ready: Boolean get() = phase == SocialPhase.Ready
    val photos: List<String> get() = me?.photos.orEmpty()
    val filters: Filters get() = me?.filters ?: Filters()

    /** Set up for Discover (photos, prompts, what you're looking for), so the deck can be shown. */
    val discoverReady: Boolean get() = me?.input?.readyForDiscover(photos.size) == true

    /** The next plan you host or joined that hasn't started. */
    val nextPlan: PlanSummary? get() = myPlans.filter { !it.cancelled && !it.checkInOpen }.minByOrNull { it.startsAt }

    /** Matches nobody has written in yet, newest first: the row of faces above the conversations. */
    val newMatches: List<MatchSummary> get() = matches.filter { it.lastMessage == null }.sortedByDescending { it.createdAt }
    val conversations: List<MatchSummary> get() = matches.filter { it.lastMessage != null }.sortedByDescending { it.lastMessage!!.at }
}

/** A message on its way. [failed] ones stay, to be sent again or thrown away: nothing you wrote is lost. */
data class Outgoing(val key: Long, val body: String, val failed: Boolean = false)

data class Notice(val text: String, val error: Boolean = false, val id: Long = System.nanoTime())

/** Everything the social screens can ask for. The controller runs each one in the background. */
interface SocialActions {
    /** Tries the server again after [SocialPhase.Offline]. */
    fun reconnect()
    fun signUp(email: String, password: String)
    fun signIn(email: String, password: String)
    /** Emails a code for a new password; [SocialState.resetFor] is then set. */
    fun forgotPassword(email: String)
    fun resetPassword(email: String, code: String, password: String)
    /** Back out of entering the code. */
    fun cancelReset()
    fun sendEmailCode()
    fun verifyEmail(code: String)
    fun dismissVerify()
    /** Adds a photo (JPEG bytes, already scaled on the phone). */
    fun uploadPhoto(jpeg: ByteArray)
    fun deletePhoto(id: String)
    fun reorderPhotos(ids: List<String>)
    /**
     * Saves the profile from sign-up or from setting up Discover, then reloads. [showMe] is
     * Discover's "who you'd like to see", null at sign-up, which doesn't ask it yet.
     */
    fun finishProfile(input: ProfileInput, showMe: List<Gender>?, location: LocationInput?)
    fun saveProfile(input: ProfileInput)
    fun saveFilters(filters: Filters)
    fun setLocation(location: LocationInput)
    fun refreshDeck()
    fun swipe(id: String, like: Boolean)
    /** Takes back the last pass. */
    fun rewind()
    fun dismissMatch()
    fun refreshPlans(filter: Stat? = null)
    fun openPlan(id: String)
    fun closePlan()
    fun hostPlan(input: PlanInput)
    fun joinPlan(id: String)
    fun leavePlan(id: String)
    fun cancelPlan(id: String)
    fun removeFromPlan(planId: String, userId: String)
    /** Who you saw at a plan that has started. Replaces your earlier answer. */
    fun markAttendance(planId: String, present: List<String>)
    fun refreshSparks()
    /** "I'm in" for a hobby nobody is hosting, or not any more. */
    fun setSpark(hobby: String, on: Boolean)
    fun openPlanChat(id: String)
    fun closePlanChat(id: String)
    fun sayInPlan(id: String, body: String)
    fun refreshCity()
    /** Asks to be told when a city that isn't open yet opens. */
    fun waitForCity(city: String)
    fun refreshCommutes()
    fun setCommute(input: CommuteInput)
    fun refreshChores()
    /** Shows a chore and keeps it current (someone asks, someone says yes) until [closeChore]. */
    fun openChore(id: String)
    fun closeChore(id: String)
    fun postChore(input: ChoreInput)
    fun choreShown()
    fun askChore(id: String, note: String)
    fun unaskChore(id: String)
    fun answerChore(id: String, user: PublicProfile, yes: Boolean)
    fun leaveChore(id: String)
    fun cancelChore(id: String)
    fun removeFromChore(id: String, userId: String)
    /** How it went: who came, and who you'd do it again with. */
    fun afterChore(id: String, came: List<String>, again: List<String>)
    fun sawChores()
    /** Someone on a plan with you, to see their profile. */
    fun openPerson(id: String)
    fun closePerson()
    fun refreshPassport()
    fun refreshChats()
    fun openThread(matchId: String)
    fun closeThread(matchId: String)
    fun send(matchId: String, body: String)
    /** Sends a message that failed again, or throws it away. [thread] is the match or plan it was for. */
    fun resend(thread: String, key: Long)
    fun discard(thread: String, key: Long)
    /** Asks the match to a plan you host or joined: a message with the plan's card. */
    fun invite(matchId: String, planId: String)
    fun unmatch(matchId: String)
    fun block(userId: String)
    /** [shareChat] sends the conversation with it, for the team to read. */
    fun report(userId: String, kind: ReportKind, reason: String, shareChat: Boolean)
    fun signOut()
    fun deleteAccount()
    fun dismissNotice()
}

/** Does nothing; for previews. */
object NoSocial : SocialActions {
    override fun reconnect() = Unit
    override fun signUp(email: String, password: String) = Unit
    override fun signIn(email: String, password: String) = Unit
    override fun forgotPassword(email: String) = Unit
    override fun resetPassword(email: String, code: String, password: String) = Unit
    override fun cancelReset() = Unit
    override fun sendEmailCode() = Unit
    override fun verifyEmail(code: String) = Unit
    override fun dismissVerify() = Unit
    override fun uploadPhoto(jpeg: ByteArray) = Unit
    override fun deletePhoto(id: String) = Unit
    override fun reorderPhotos(ids: List<String>) = Unit
    override fun finishProfile(input: ProfileInput, showMe: List<Gender>?, location: LocationInput?) = Unit
    override fun saveProfile(input: ProfileInput) = Unit
    override fun saveFilters(filters: Filters) = Unit
    override fun setLocation(location: LocationInput) = Unit
    override fun refreshDeck() = Unit
    override fun swipe(id: String, like: Boolean) = Unit
    override fun rewind() = Unit
    override fun dismissMatch() = Unit
    override fun refreshPlans(filter: Stat?) = Unit
    override fun openPlan(id: String) = Unit
    override fun closePlan() = Unit
    override fun hostPlan(input: PlanInput) = Unit
    override fun joinPlan(id: String) = Unit
    override fun leavePlan(id: String) = Unit
    override fun cancelPlan(id: String) = Unit
    override fun removeFromPlan(planId: String, userId: String) = Unit
    override fun markAttendance(planId: String, present: List<String>) = Unit
    override fun refreshSparks() = Unit
    override fun setSpark(hobby: String, on: Boolean) = Unit
    override fun openPlanChat(id: String) = Unit
    override fun closePlanChat(id: String) = Unit
    override fun sayInPlan(id: String, body: String) = Unit
    override fun refreshCity() = Unit
    override fun waitForCity(city: String) = Unit
    override fun refreshCommutes() = Unit
    override fun setCommute(input: CommuteInput) = Unit
    override fun refreshChores() = Unit
    override fun openChore(id: String) = Unit
    override fun closeChore(id: String) = Unit
    override fun postChore(input: ChoreInput) = Unit
    override fun choreShown() = Unit
    override fun askChore(id: String, note: String) = Unit
    override fun unaskChore(id: String) = Unit
    override fun answerChore(id: String, user: PublicProfile, yes: Boolean) = Unit
    override fun leaveChore(id: String) = Unit
    override fun cancelChore(id: String) = Unit
    override fun removeFromChore(id: String, userId: String) = Unit
    override fun afterChore(id: String, came: List<String>, again: List<String>) = Unit
    override fun sawChores() = Unit
    override fun openPerson(id: String) = Unit
    override fun closePerson() = Unit
    override fun refreshPassport() = Unit
    override fun refreshChats() = Unit
    override fun openThread(matchId: String) = Unit
    override fun closeThread(matchId: String) = Unit
    override fun send(matchId: String, body: String) = Unit
    override fun resend(thread: String, key: Long) = Unit
    override fun discard(thread: String, key: Long) = Unit
    override fun invite(matchId: String, planId: String) = Unit
    override fun unmatch(matchId: String) = Unit
    override fun block(userId: String) = Unit
    override fun report(userId: String, kind: ReportKind, reason: String, shareChat: Boolean) = Unit
    override fun signOut() = Unit
    override fun deleteAccount() = Unit
    override fun dismissNotice() = Unit
}
