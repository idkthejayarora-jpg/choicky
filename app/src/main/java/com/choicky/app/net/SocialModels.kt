package com.choicky.app.net

import com.choicky.core.Stat
import com.choicky.core.social.IncomingLike
import com.choicky.core.social.MatchSummary
import com.choicky.core.social.Me
import com.choicky.core.social.Message
import com.choicky.core.social.PlanDetail
import com.choicky.core.social.PlanInput
import com.choicky.core.social.PlanSummary
import com.choicky.core.social.ProfileInput
import com.choicky.core.social.PublicProfile

/*
 * The social layer's state and intents, as plain data. This package has no
 * Android imports, so the server's tests compile it and drive it against a
 * real server, and the desktop preview harness renders the screens from it.
 */

sealed interface SocialPhase {
    /** No server address is configured in this build. */
    data object Unavailable : SocialPhase
    data object Loading : SocialPhase
    /** Signed in, but the server couldn't be reached at start-up. */
    data class Offline(val message: String) : SocialPhase
    data object SignedOut : SocialPhase
    data class CodeSent(val phone: String, val devCode: String?) : SocialPhase
    data object NeedsProfile : SocialPhase
    data object Ready : SocialPhase
}

data class SocialState(
    val phase: SocialPhase = SocialPhase.Unavailable,
    /** The server this app talks to, or null when none is set. */
    val server: String? = null,
    val me: Me? = null,
    val picks: List<PublicProfile> = emptyList(),
    val likesLeft: Int = 0,
    val incoming: List<IncomingLike> = emptyList(),
    val matches: List<MatchSummary> = emptyList(),
    val plans: List<PlanSummary> = emptyList(),
    val myPlans: List<PlanSummary> = emptyList(),
    val planFilter: Stat? = null,
    val openPlan: PlanDetail? = null,
    /** Messages by match id, oldest first. */
    val threads: Map<String, List<Message>> = emptyMap(),
    val busy: Boolean = false,
    /** A short message for the person, shown once and then cleared. */
    val notice: Notice? = null,
) {
    val ready: Boolean get() = phase == SocialPhase.Ready

    /** The next plan you host or joined. */
    val nextPlan: PlanSummary? get() = myPlans.filter { !it.cancelled }.minByOrNull { it.startsAt }
}

data class Notice(val text: String, val error: Boolean = false, val id: Long = System.nanoTime())

/** Everything the social screens can ask for. The controller runs each one in the background. */
interface SocialActions {
    /** Points the app at another server, or back at the built-in one with null. Signs out. */
    fun setServer(url: String?)
    /** Tries the server again after [SocialPhase.Offline]. */
    fun reconnect()
    fun startSignIn(phone: String)
    fun verifyCode(code: String)
    fun cancelSignIn()
    fun saveProfile(input: ProfileInput)
    fun refreshPeople()
    fun like(to: String, target: String, comment: String?)
    fun pass(id: String)
    fun refreshPlans(filter: Stat? = null)
    fun openPlan(id: String)
    fun closePlan()
    fun hostPlan(input: PlanInput)
    fun joinPlan(id: String)
    fun leavePlan(id: String)
    fun cancelPlan(id: String)
    fun removeFromPlan(planId: String, userId: String)
    fun refreshChats()
    fun openThread(matchId: String)
    fun closeThread(matchId: String)
    fun send(matchId: String, body: String)
    fun unmatch(matchId: String)
    fun block(userId: String)
    fun report(userId: String, reason: String)
    fun signOut()
    fun deleteAccount()
    fun dismissNotice()
}

/** Does nothing; for previews and for builds without a server. */
object NoSocial : SocialActions {
    override fun setServer(url: String?) = Unit
    override fun reconnect() = Unit
    override fun startSignIn(phone: String) = Unit
    override fun verifyCode(code: String) = Unit
    override fun cancelSignIn() = Unit
    override fun saveProfile(input: ProfileInput) = Unit
    override fun refreshPeople() = Unit
    override fun like(to: String, target: String, comment: String?) = Unit
    override fun pass(id: String) = Unit
    override fun refreshPlans(filter: Stat?) = Unit
    override fun openPlan(id: String) = Unit
    override fun closePlan() = Unit
    override fun hostPlan(input: PlanInput) = Unit
    override fun joinPlan(id: String) = Unit
    override fun leavePlan(id: String) = Unit
    override fun cancelPlan(id: String) = Unit
    override fun removeFromPlan(planId: String, userId: String) = Unit
    override fun refreshChats() = Unit
    override fun openThread(matchId: String) = Unit
    override fun closeThread(matchId: String) = Unit
    override fun send(matchId: String, body: String) = Unit
    override fun unmatch(matchId: String) = Unit
    override fun block(userId: String) = Unit
    override fun report(userId: String, reason: String) = Unit
    override fun signOut() = Unit
    override fun deleteAccount() = Unit
    override fun dismissNotice() = Unit
}
