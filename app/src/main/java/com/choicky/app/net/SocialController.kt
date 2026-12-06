package com.choicky.app.net

import com.choicky.core.Stat
import com.choicky.core.social.LikeInput
import com.choicky.core.social.Me
import com.choicky.core.social.Message
import com.choicky.core.social.PlanDetail
import com.choicky.core.social.PlanInput
import com.choicky.core.social.ProfileInput
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where the session token and an optional server override live (SharedPreferences on Android). */
interface SocialPrefs {
    var token: String?
    var serverUrl: String?
}

class MemoryPrefs(override var token: String? = null, override var serverUrl: String? = null) : SocialPrefs

/**
 * Runs the social layer: one [state] for the screens, and every action as a
 * background call. A 401 signs out cleanly. Chat polls only while a thread is
 * open, and stops when it closes.
 */
class SocialController(
    private val buildUrl: String,
    private val prefs: SocialPrefs,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val pollMillis: Long = 4_000,
) : SocialActions {
    private val _state = MutableStateFlow(SocialState())
    val state: StateFlow<SocialState> = _state.asStateFlow()
    private val threadJobs = mutableMapOf<String, Job>()

    /** The server this build talks to: a saved override, else the address baked in at build time. */
    val serverUrl: String? get() = (prefs.serverUrl ?: buildUrl).trim().ifEmpty { null }

    init {
        connect()
    }

    /** Point the app at another server (Settings → Social server). Signs out of the old one. */
    override fun setServer(url: String?) {
        prefs.serverUrl = url?.trim()?.trimEnd('/')?.ifEmpty { null }
        prefs.token = null
        stopThreads()
        connect()
    }

    override fun reconnect() {
        if (_state.value.phase is SocialPhase.Offline) connect()
    }

    /** A clean state for [phase], keeping only the server address. */
    private fun fresh(phase: SocialPhase, notice: Notice? = null) = SocialState(phase = phase, server = serverUrl, notice = notice)

    private fun connect() {
        when {
            serverUrl == null -> _state.value = fresh(SocialPhase.Unavailable)
            prefs.token == null -> _state.value = fresh(SocialPhase.SignedOut)
            else -> {
                _state.value = fresh(SocialPhase.Loading)
                run { api -> afterMe(api, api.me()) }
            }
        }
    }

    private fun set(f: (SocialState) -> SocialState) = _state.update(f)

    private fun say(text: String, error: Boolean = false) = set { it.copy(notice = Notice(text, error)) }

    /** Runs [block] on the IO dispatcher with a client for the current server and token. */
    private fun run(busy: Boolean = true, block: (SocialApi) -> Unit): Job = scope.launch {
        val url = serverUrl ?: return@launch
        if (busy) set { it.copy(busy = true) }
        try {
            withContext(io) { block(SocialApi(url, prefs.token)) }
        } catch (e: SocialException) {
            fail(e)
        } finally {
            if (busy) set { it.copy(busy = false) }
        }
    }

    private fun fail(e: SocialException) {
        when {
            e.status == 401 -> {
                prefs.token = null
                stopThreads()
                _state.value = fresh(SocialPhase.SignedOut, Notice("You were signed out. Sign in again.", error = true))
            }
            e.code == "profile_required" -> set { it.copy(phase = SocialPhase.NeedsProfile) }
            // The first load failed: there is nothing to show, so say so and offer a retry.
            _state.value.phase == SocialPhase.Loading -> set { it.copy(phase = SocialPhase.Offline(e.message ?: "Couldn't reach the server.")) }
            else -> say(e.message ?: "Something went wrong.", error = true)
        }
    }

    private fun afterMe(api: SocialApi, me: Me) {
        val ready = me.profile != null
        set { it.copy(me = me, likesLeft = me.likesLeft, phase = if (ready) SocialPhase.Ready else SocialPhase.NeedsProfile) }
        if (ready) loadAll(api)
    }

    private fun loadAll(api: SocialApi) {
        val filter = _state.value.planFilter
        val plans = api.plans(filter)
        val mine = api.plans(null, mine = true)
        val picks = api.picks()
        val incoming = api.incoming()
        val matches = api.matches()
        set {
            it.copy(plans = plans, myPlans = mine, picks = picks.picks, likesLeft = picks.likesLeft, incoming = incoming, matches = matches)
        }
    }

    /** Reloads plans, picks, likes and chats, e.g. when the app comes back to the front. */
    fun refresh() {
        if (_state.value.ready) run(busy = false) { api -> loadAll(api) }
    }

    // ---- sign-in and profile ----

    override fun startSignIn(phone: String) {
        run { api ->
            val reply = api.authStart(phone)
            set { it.copy(phase = SocialPhase.CodeSent(phone, reply.devCode)) }
        }
    }

    override fun verifyCode(code: String) {
        val phase = _state.value.phase as? SocialPhase.CodeSent ?: return
        run { api ->
            val v = api.authVerify(phase.phone, code)
            prefs.token = v.token
            val authed = SocialApi(serverUrl!!, v.token)
            afterMe(authed, authed.me())
        }
    }

    override fun cancelSignIn() = set { it.copy(phase = SocialPhase.SignedOut) }

    override fun saveProfile(input: ProfileInput) {
        run { api ->
            afterMe(api, api.saveProfile(input))
            say("Profile saved.")
        }
    }

    // ---- people ----

    override fun refreshPeople() {
        run(busy = false) { api ->
            val picks = api.picks()
            val incoming = api.incoming()
            set { it.copy(picks = picks.picks, likesLeft = picks.likesLeft, incoming = incoming) }
        }
    }

    override fun like(to: String, target: String, comment: String?) {
        run { api ->
            val reply = api.like(LikeInput(to, target, comment))
            set { s -> s.copy(likesLeft = reply.likesLeft, picks = s.picks.filterNot { it.id == to }, incoming = s.incoming.filterNot { it.from.id == to }) }
            if (reply.matchId != null) {
                val matches = api.matches()
                set { it.copy(matches = matches) }
                say("It's a match. Say hi in Chats.")
            } else {
                say("Like sent.")
            }
        }
    }

    override fun pass(id: String) {
        set { s -> s.copy(picks = s.picks.filterNot { it.id == id }, incoming = s.incoming.filterNot { it.from.id == id }) }
        run(busy = false) { api -> api.pass(id) }
    }

    // ---- plans ----

    override fun refreshPlans(filter: Stat?) {
        set { it.copy(planFilter = filter) }
        run(busy = false) { api ->
            val plans = api.plans(filter)
            val mine = api.plans(null, mine = true)
            set { it.copy(plans = plans, myPlans = mine) }
        }
    }

    override fun openPlan(id: String) {
        run { api -> set { it.copy(openPlan = api.plan(id)) } }
    }

    override fun closePlan() = set { it.copy(openPlan = null) }

    private fun planChanged(api: SocialApi, detail: PlanDetail, message: String? = null) {
        val plans = api.plans(_state.value.planFilter)
        val mine = api.plans(null, mine = true)
        set { it.copy(openPlan = detail, plans = plans, myPlans = mine) }
        message?.let { say(it) }
    }

    override fun hostPlan(input: PlanInput) {
        run { api -> planChanged(api, api.hostPlan(input), "Plan posted. People in your city can join now.") }
    }

    override fun joinPlan(id: String) {
        run { api -> planChanged(api, api.join(id), "You're in. The venue is shown on the plan.") }
    }

    override fun leavePlan(id: String) {
        run { api -> planChanged(api, api.leave(id), "You left the plan.") }
    }

    override fun cancelPlan(id: String) {
        run { api -> planChanged(api, api.cancel(id), "Plan cancelled. Everyone who joined will see it.") }
    }

    override fun removeFromPlan(planId: String, userId: String) {
        run { api -> planChanged(api, api.remove(planId, userId)) }
    }

    // ---- chats ----

    override fun refreshChats() {
        run(busy = false) { api ->
            val matches = api.matches()
            val incoming = api.incoming()
            set { it.copy(matches = matches, incoming = incoming) }
        }
    }

    private fun merge(matchId: String, fresh: List<Message>) = set { s ->
        if (fresh.isEmpty()) return@set s
        val all = (s.threads[matchId].orEmpty() + fresh).distinctBy { it.id }.sortedBy { it.id }
        s.copy(threads = s.threads + (matchId to all))
    }

    override fun openThread(matchId: String) {
        synchronized(threadJobs) {
            threadJobs.remove(matchId)?.cancel()
            threadJobs[matchId] = scope.launch {
                while (isActive) {
                    val url = serverUrl ?: break
                    try {
                        val after = _state.value.threads[matchId]?.lastOrNull()?.id ?: 0L
                        val fresh = withContext(io) { SocialApi(url, prefs.token).messages(matchId, after) }
                        merge(matchId, fresh)
                    } catch (e: SocialException) {
                        if (e.status != 0) {
                            fail(e)
                            break
                        }
                    }
                    delay(pollMillis)
                }
            }
        }
    }

    override fun closeThread(matchId: String) {
        synchronized(threadJobs) { threadJobs.remove(matchId)?.cancel() }
    }

    private fun stopThreads() = synchronized(threadJobs) {
        threadJobs.values.forEach { it.cancel() }
        threadJobs.clear()
    }

    override fun send(matchId: String, body: String) {
        if (body.isBlank()) return
        run(busy = false) { api -> merge(matchId, listOf(api.send(matchId, body))) }
    }

    override fun unmatch(matchId: String) {
        closeThread(matchId)
        run { api ->
            api.unmatch(matchId)
            set { s -> s.copy(matches = s.matches.filterNot { it.id == matchId }, threads = s.threads - matchId) }
        }
    }

    // ---- safety and account ----

    private fun forget(userId: String) = set { s ->
        val gone = s.matches.filter { it.other.id == userId }.map { it.id }.toSet()
        s.copy(
            picks = s.picks.filterNot { it.id == userId },
            incoming = s.incoming.filterNot { it.from.id == userId },
            matches = s.matches.filterNot { it.id in gone },
            threads = s.threads - gone,
        )
    }

    override fun block(userId: String) {
        run { api ->
            api.block(userId)
            forget(userId)
            say("Blocked. You won't see each other again.")
        }
    }

    override fun report(userId: String, reason: String) {
        run { api ->
            api.report(userId, reason)
            forget(userId)
            say("Reported and blocked. Thank you for telling us.")
        }
    }

    override fun signOut() {
        val url = serverUrl
        val token = prefs.token
        prefs.token = null
        stopThreads()
        _state.value = fresh(if (url == null) SocialPhase.Unavailable else SocialPhase.SignedOut)
        if (url != null && token != null) {
            scope.launch { runCatching { withContext(io) { SocialApi(url, token).logout() } } }
        }
    }

    override fun deleteAccount() {
        run { api ->
            api.deleteAccount()
            prefs.token = null
            stopThreads()
            _state.value = fresh(SocialPhase.SignedOut, Notice("Your social account and everything in it has been deleted."))
        }
    }

    override fun dismissNotice() = set { it.copy(notice = null) }
}
