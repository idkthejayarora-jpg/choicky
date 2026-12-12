package com.choicky.app.net

import com.choicky.core.Stat
import com.choicky.core.social.Filters
import com.choicky.core.social.Gender
import com.choicky.core.social.LocationInput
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Where the session token lives (SharedPreferences on Android). */
interface SocialPrefs {
    var token: String?
    /** A server address that replaces the built-in one. Only debug builds ever set it, for testing. */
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

    /** Ids swiped this session, so a deck reloaded before a swipe lands never shows them again. */
    private val swiped = mutableSetOf<String>()
    private var deckJob: Job? = null
    /** Photo changes run one at a time, so replies can't land out of order (and uploads don't fight for bandwidth). */
    private val photoLock = Mutex()

    /** The server this build talks to. */
    val serverUrl: String? get() = (prefs.serverUrl ?: buildUrl).trim().ifEmpty { null }

    init {
        connect()
    }

    /** Debug builds only: point the app at another server, or back at the built-in one with null. Signs out. */
    fun overrideServer(url: String?) {
        val clean = url?.trim()?.trimEnd('/')?.ifEmpty { null }
        if (clean == prefs.serverUrl) return
        prefs.serverUrl = clean
        prefs.token = null
        stopThreads()
        connect()
    }

    override fun reconnect() {
        if (_state.value.phase is SocialPhase.Offline) connect()
    }

    private fun fresh(phase: SocialPhase, notice: Notice? = null): SocialState {
        synchronized(swiped) { swiped.clear() }
        return SocialState(phase = phase, notice = notice)
    }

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
            e.status == 401 && prefs.token != null -> {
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
        loadDeck(api)
        val matches = api.matches()
        val plans = api.plans(_state.value.planFilter)
        val mine = api.plans(null, mine = true)
        set { it.copy(matches = matches, plans = plans, myPlans = mine, plansLoaded = true) }
    }

    /** Reloads the deck, plans and chats, e.g. when the app comes back to the front. */
    fun refresh() {
        if (_state.value.ready) run(busy = false) { api -> loadAll(api) }
    }

    /** Shows a short notice, for things the platform layer finds out (a photo it couldn't read, location off). */
    fun tell(text: String) = say(text)

    /** A photo's JPEG bytes. Blocking: call it off the main thread. */
    fun photo(id: String): ByteArray {
        val url = serverUrl ?: throw SocialException(0, "unavailable", "No server in this build.")
        return SocialApi(url, prefs.token).photo(id)
    }

    // ---- account ----

    private fun signedIn(token: String) {
        prefs.token = token
        val api = SocialApi(serverUrl!!, token)
        afterMe(api, api.me())
    }

    override fun signUp(email: String, password: String) {
        run { api -> signedIn(api.signUp(email, password).token) }
    }

    override fun signIn(email: String, password: String) {
        run { api -> signedIn(api.signIn(email, password).token) }
    }

    // ---- photos and profile ----

    private fun photosChanged(ids: List<String>) = set { s -> s.copy(me = s.me?.copy(photos = ids)) }

    private fun photoOp(block: (SocialApi) -> List<String>): Job = scope.launch {
        photoLock.withLock { run(busy = false) { api -> photosChanged(block(api)) }.join() }
    }

    override fun uploadPhoto(jpeg: ByteArray) {
        set { it.copy(uploading = it.uploading + 1) }
        val job = photoOp { api -> api.uploadPhoto(jpeg).ids }
        job.invokeOnCompletion { set { it.copy(uploading = (it.uploading - 1).coerceAtLeast(0)) } }
    }

    override fun deletePhoto(id: String) {
        photoOp { api -> api.deletePhoto(id).ids }
    }

    override fun reorderPhotos(ids: List<String>) {
        photosChanged(ids)
        photoOp { api -> api.reorderPhotos(ids).ids }
    }

    override fun finishProfile(input: ProfileInput, showMe: List<Gender>?, location: LocationInput?) {
        run { api ->
            val saved = api.saveProfile(input)
            if (showMe != null) api.saveFilters(saved.filters.copy(genders = showMe))
            // Best effort: without it, distance falls back to the city centre.
            if (location != null) runCatching { api.setLocation(location) }
            afterMe(api, api.me())
        }
    }

    override fun saveProfile(input: ProfileInput) {
        run { api ->
            val wasReady = _state.value.discoverReady
            val me = api.saveProfile(input)
            set { it.copy(me = me) }
            if (!wasReady && _state.value.discoverReady) loadDeck(api)
            say("Profile saved.")
        }
    }

    override fun saveFilters(filters: Filters) {
        run(busy = false) { api ->
            val me = api.saveFilters(filters)
            set { it.copy(me = me, deck = emptyList(), deckLoaded = false) }
            loadDeck(api)
        }
    }

    override fun setLocation(location: LocationInput) {
        run(busy = false) { api ->
            api.setLocation(location)
            set { s -> s.copy(me = s.me?.copy(located = true)) }
        }
    }

    // ---- discover ----

    private fun loadDeck(api: SocialApi) {
        // Until Discover is set up the server has no deck to give; Discover shows how to set it up instead.
        if (!_state.value.discoverReady) {
            set { it.copy(deck = emptyList(), deckLoaded = true) }
            return
        }
        val deck = api.deck()
        val gone = synchronized(swiped) { swiped.toSet() }
        set { s ->
            val keep = s.deck.map { it.id }.toSet()
            // Cards already on screen stay in place; fresh ones queue behind them.
            val more = deck.cards.filter { it.id !in keep && it.id !in gone }
            s.copy(deck = s.deck + more, deckLoaded = true, likesLeft = deck.likesLeft)
        }
    }

    override fun refreshDeck() {
        if (deckJob?.isActive == true) return
        deckJob = run(busy = false) { api -> loadDeck(api) }
    }

    override fun swipe(id: String, like: Boolean) {
        val s = _state.value
        val card = s.deck.firstOrNull { it.id == id } ?: return
        if (like && s.likesLeft <= 0) {
            say("That's all your likes for today. More tomorrow.")
            return
        }
        synchronized(swiped) { swiped += id }
        set { it.copy(deck = it.deck.filterNot { c -> c.id == id }, likesLeft = if (like) it.likesLeft - 1 else it.likesLeft) }
        scope.launch {
            val url = serverUrl ?: return@launch
            try {
                val reply = withContext(io) { SocialApi(url, prefs.token).swipe(id, like) }
                set { st ->
                    val match = reply.match
                    st.copy(
                        likesLeft = reply.likesLeft,
                        newMatch = match ?: st.newMatch,
                        matches = if (match == null) st.matches else listOf(match) + st.matches.filterNot { it.id == match.id },
                    )
                }
            } catch (e: SocialException) {
                if (e.code == "daily_limit" || e.status == 0) {
                    // Not recorded: put the card back on top.
                    synchronized(swiped) { swiped -= id }
                    set { it.copy(deck = listOf(card) + it.deck, likesLeft = if (e.code == "daily_limit") 0 else it.likesLeft + (if (like) 1 else 0)) }
                }
                fail(e)
            }
            if (_state.value.deck.size < 4) refreshDeck()
        }
    }

    override fun dismissMatch() = set { it.copy(newMatch = null) }

    // ---- plans ----

    override fun refreshPlans(filter: Stat?) {
        set { it.copy(planFilter = filter) }
        run(busy = false) { api ->
            val plans = api.plans(filter)
            val mine = api.plans(null, mine = true)
            set { it.copy(plans = plans, myPlans = mine, plansLoaded = true) }
        }
    }

    override fun openPlan(id: String) {
        run { api -> set { it.copy(openPlan = api.plan(id)) } }
    }

    override fun closePlan() = set { it.copy(openPlan = null) }

    private fun planChanged(api: SocialApi, detail: PlanDetail, message: String? = null) {
        val plans = api.plans(_state.value.planFilter)
        val mine = api.plans(null, mine = true)
        set { it.copy(openPlan = detail, plans = plans, myPlans = mine, plansLoaded = true) }
        message?.let { say(it) }
    }

    override fun hostPlan(input: PlanInput) {
        run { api -> planChanged(api, api.hostPlan(input), "Plan posted. People in your city can join now.") }
    }

    override fun joinPlan(id: String) {
        run { api -> planChanged(api, api.join(id), "You're in. The venue is on the plan.") }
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

    override fun markAttendance(planId: String, present: List<String>) {
        run { api -> planChanged(api, api.attendance(planId, present), "Saved. Thanks for saying who came.") }
    }

    // ---- matches and chat ----

    override fun refreshChats() {
        run(busy = false) { api ->
            val matches = api.matches()
            set { it.copy(matches = matches) }
        }
    }

    private fun merge(matchId: String, fresh: List<Message>) = set { s ->
        if (fresh.isEmpty()) return@set s
        val all = (s.threads[matchId].orEmpty() + fresh).distinctBy { it.id }.sortedBy { it.id }
        val last = all.last()
        s.copy(
            threads = s.threads + (matchId to all),
            matches = s.matches.map { if (it.id == matchId && it.lastMessage?.id != last.id) it.copy(lastMessage = last) else it },
        )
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
        run(busy = false) { api -> merge(matchId, listOf(api.send(matchId, body.trim()))) }
    }

    override fun invite(matchId: String, planId: String) {
        run(busy = false) { api -> merge(matchId, listOf(api.send(matchId, "", planId))) }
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
            deck = s.deck.filterNot { it.id == userId },
            matches = s.matches.filterNot { it.id in gone },
            threads = s.threads - gone,
            newMatch = s.newMatch?.takeIf { it.other.id != userId },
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
            _state.value = fresh(SocialPhase.SignedOut, Notice("Your account and everything in it has been deleted."))
        }
    }

    override fun dismissNotice() = set { it.copy(notice = null) }
}
