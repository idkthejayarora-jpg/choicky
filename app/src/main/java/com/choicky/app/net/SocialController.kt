package com.choicky.app.net

import com.choicky.core.Stat
import com.choicky.core.social.ChoreAfter
import com.choicky.core.social.ChoreBoard
import com.choicky.core.social.ChoreDetail
import com.choicky.core.social.ChoreInput
import com.choicky.core.social.CommuteInput
import com.choicky.core.social.Filters
import com.choicky.core.social.Gender
import com.choicky.core.social.LocationInput
import com.choicky.core.social.Me
import com.choicky.core.social.Message
import com.choicky.core.social.PlanDetail
import com.choicky.core.social.PlanInput
import com.choicky.core.social.PlanMessage
import com.choicky.core.social.ProfileInput
import com.choicky.core.social.PublicProfile
import com.choicky.core.social.ReportInput
import com.choicky.core.social.ReportKind
import com.choicky.core.social.Spark
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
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
    /** The introduction to Chores has been watched on this phone. */
    var choresSeen: Boolean
}

class MemoryPrefs(override var token: String? = null, override var serverUrl: String? = null, override var choresSeen: Boolean = false) : SocialPrefs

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
    /** The chats being polled, by match or plan id. */
    private val threadJobs = mutableMapOf<String, Job>()
    /** How to send each message still in the outbox, and one lock a chat so they arrive in order. */
    private val unsent = ConcurrentHashMap<Long, (SocialApi) -> Unit>()
    private val sendLocks = mutableMapOf<String, Mutex>()

    /** Ids swiped this session, so a deck reloaded before a swipe lands never shows them again. */
    private val swiped = mutableSetOf<String>()
    private var deckJob: Job? = null
    /** The latest swipe or rewind on its way, so they reach the server in the order they were made. */
    private var lastSwipe: Job? = null
    /** Goes up when a spark is tapped and when its answer lands, so an older refresh can't undo a tap. */
    private val sparkEdits = AtomicInteger()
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
        return SocialState(phase = phase, notice = notice, choresSeen = prefs.choresSeen)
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

    /** A client for whoever is signed in now. What it hears once they aren't is dropped, so an old session can't touch the next. */
    private fun api(url: String): SocialApi = prefs.token.let { mine -> SocialApi(url, mine) { prefs.token == mine } }

    /** Runs [block] on the IO dispatcher with a client for the current server and token. */
    private fun run(busy: Boolean = true, block: (SocialApi) -> Unit): Job = scope.launch {
        val url = serverUrl ?: return@launch
        if (busy) set { it.copy(busy = true) }
        try {
            withContext(io) { block(api(url)) }
        } catch (e: SocialException) {
            fail(e)
        } finally {
            if (busy) set { it.copy(busy = false) }
        }
    }

    private fun fail(e: SocialException) {
        when {
            e.code == SocialException.ENDED -> Unit
            e.status == 401 && prefs.token != null -> {
                prefs.token = null
                stopThreads()
                _state.value = fresh(SocialPhase.SignedOut, Notice("You were signed out. Sign in again.", error = true))
            }
            e.code == "verify_email" -> set { it.copy(askVerify = true) }
            e.code == "profile_required" -> set { it.copy(phase = SocialPhase.NeedsProfile) }
            // The first load failed: there is nothing to show, so say so and offer a retry.
            _state.value.phase == SocialPhase.Loading -> set { it.copy(phase = SocialPhase.Offline(e.message ?: "Couldn't reach the server.")) }
            else -> say(e.message ?: "Something went wrong.", error = true)
        }
    }

    private fun afterMe(api: SocialApi, me: Me) {
        val ready = me.profile != null
        set { it.copy(me = me, likesLeft = me.likesLeft, phase = if (ready) SocialPhase.Ready else SocialPhase.NeedsProfile) }
        if (ready) {
            sendPush(api)
            loadAll(api)
        }
    }

    /** Where Google can knock on this phone, once the platform knows. Sent again with every sign-in. */
    @Volatile private var pushToken: String? = null

    fun pushAddress(token: String) {
        pushToken = token
        if (_state.value.ready) run(busy = false) { api -> sendPush(api) }
    }

    /** Best effort: without it, news waits for the 15-minute check. */
    private fun sendPush(api: SocialApi) {
        pushToken?.let { t -> runCatching { api.registerPush(t) } }
    }

    private fun loadAll(api: SocialApi) {
        loadDeck(api)
        val matches = api.matches()
        val plans = api.plans(_state.value.planFilter)
        val mine = api.plans(null, mine = true)
        val sparks = sparksNow(api)
        set { it.copy(matches = matches, matchesLoaded = true, plans = plans, myPlans = mine, plansLoaded = true, sparks = sparks) }
        loadChores(api)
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
        val api = api(serverUrl!!)
        afterMe(api, api.me())
    }

    override fun signUp(email: String, password: String) {
        run { api -> signedIn(api.signUp(email, password).token) }
    }

    override fun signIn(email: String, password: String) {
        run { api -> signedIn(api.signIn(email, password).token) }
    }

    override fun forgotPassword(email: String) {
        run { api ->
            api.forgotPassword(email)
            set { it.copy(resetFor = email) }
        }
    }

    override fun resetPassword(email: String, code: String, password: String) {
        run { api ->
            signedIn(api.resetPassword(email, code, password).token)
            set { it.copy(resetFor = null) }
        }
    }

    override fun cancelReset() = set { it.copy(resetFor = null) }

    override fun sendEmailCode() {
        run { api ->
            api.sendEmailCode()
            say("Sent. Check your inbox, and spam.")
        }
    }

    override fun verifyEmail(code: String) {
        run { api ->
            val me = api.verifyEmail(code)
            set { it.copy(me = me, askVerify = false) }
            say("Your email is confirmed.")
        }
    }

    override fun dismissVerify() = set { it.copy(askVerify = false) }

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
        // Only a pass can be taken back, and only the last one.
        set { it.copy(deck = it.deck.filterNot { c -> c.id == id }, likesLeft = if (like) it.likesLeft - 1 else it.likesLeft, passed = card.takeUnless { like }) }
        // In order: a pass has to reach the server before it can be taken back.
        val before = lastSwipe
        lastSwipe = scope.launch {
            before?.join()
            val url = serverUrl ?: return@launch
            try {
                val reply = withContext(io) { api(url).swipe(id, like) }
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
                    set { it.copy(passed = null, deck = listOf(card) + it.deck, likesLeft = if (e.code == "daily_limit") 0 else it.likesLeft + (if (like) 1 else 0)) }
                }
                fail(e)
            }
            if (_state.value.ready && _state.value.deck.size < 4) refreshDeck()
        }
    }

    override fun rewind() {
        val card = _state.value.passed ?: return
        set { it.copy(passed = null, deck = listOf(card) + it.deck.filterNot { c -> c.id == card.id }) }
        synchronized(swiped) { swiped -= card.id }
        val before = lastSwipe
        lastSwipe = scope.launch {
            before?.join()
            run(busy = false) { api ->
                try {
                    api.rewind()
                } catch (e: SocialException) {
                    // Too late, or it never landed. If the pass stands, the card goes again.
                    if (e.code == "nothing_to_rewind") {
                        synchronized(swiped) { swiped += card.id }
                        set { it.copy(deck = it.deck.filterNot { c -> c.id == card.id }) }
                    }
                    throw e
                }
            }.join()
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

    /** The sparks now, or what's on screen if someone tapped one while the answer was on its way. */
    private fun sparksNow(api: SocialApi): List<Spark> {
        val before = sparkEdits.get()
        val fresh = api.sparks()
        return if (sparkEdits.get() == before) fresh else _state.value.sparks
    }

    override fun refreshSparks() {
        run(busy = false) { api ->
            val sparks = sparksNow(api)
            set { it.copy(sparks = sparks) }
        }
    }

    override fun setSpark(hobby: String, on: Boolean) {
        sparkEdits.incrementAndGet()
        // Shown at once; the server's count settles it.
        set { s ->
            s.copy(sparks = s.sparks.map { if (it.hobby == hobby && it.mine != on) it.copy(mine = on, interested = (it.interested + if (on) 1 else -1).coerceAtLeast(0)) else it })
        }
        run(busy = false) { api ->
            val sparks = try {
                api.setSpark(hobby, on)
            } catch (e: SocialException) {
                runCatching { api.sparks() }.onSuccess { real -> set { it.copy(sparks = real) } }
                throw e
            } finally {
                // Once more at the end: a refresh that began meanwhile may have been answered first.
                sparkEdits.incrementAndGet()
            }
            set { it.copy(sparks = sparks) }
        }
    }

    // ---- the city ----

    override fun refreshCity() {
        run(busy = false) { api ->
            val pulse = api.city()
            set { it.copy(pulse = pulse) }
        }
    }

    override fun waitForCity(city: String) {
        run { api ->
            val me = api.waitFor(city)
            set { it.copy(me = me) }
        }
    }

    override fun refreshCommutes() {
        run(busy = false) { api ->
            val commutes = api.commutes()
            set { it.copy(commutes = commutes) }
        }
    }

    override fun setCommute(input: CommuteInput) {
        run { api ->
            val commutes = api.setCommute(input)
            set { it.copy(commutes = commutes) }
        }
    }

    // ---- chores ----

    private fun loadChores(api: SocialApi) {
        val board = api.chores()
        set { it.copy(chores = board, choresLoaded = true) }
    }

    private fun show(detail: ChoreDetail) = set { it.copy(openChore = detail, choreGone = null) }

    override fun refreshChores() {
        run(busy = false) { api -> loadChores(api) }
    }

    override fun openChore(id: String) = poll("chore:$id") { api ->
        try {
            show(api.chore(id))
        } catch (e: SocialException) {
            // Taken down, or it was never for them: the screen says so, and there's nothing to keep asking about.
            if (e.status == 404) set { it.copy(openChore = null, choreGone = id) }
            if (e.status != 404) throw e
        }
    }

    override fun closeChore(id: String) = stopPoll("chore:$id")

    override fun postChore(input: ChoreInput) {
        run { api ->
            val detail = api.postChore(input)
            show(detail)
            set { it.copy(chorePosted = detail.chore.id) }
            loadChores(api)
        }
    }

    override fun choreShown() = set { it.copy(chorePosted = null) }

    private fun choreOp(message: String?, block: (SocialApi) -> ChoreDetail) {
        run { api ->
            show(block(api))
            loadChores(api)
            message?.let { say(it) }
        }
    }

    override fun askChore(id: String, note: String) = choreOp("Asked. We'll tell you if it's a yes.") { it.askChore(id, note.trim()) }

    override fun unaskChore(id: String) = choreOp("Taken back.") { it.unaskChore(id) }

    override fun answerChore(id: String, user: PublicProfile, yes: Boolean) =
        choreOp(if (yes) "${user.name} is coming, and can see the place now." else null) { it.answerChore(id, user.id, yes) }

    override fun removeFromChore(id: String, userId: String) = choreOp(null) { it.removeFromChore(id, userId) }

    private fun choreOver(message: String, block: (SocialApi) -> ChoreBoard) {
        run { api ->
            val board = block(api)
            set { it.copy(chores = board, choresLoaded = true, openChore = null) }
            say(message)
        }
    }

    override fun leaveChore(id: String) = choreOver("You're off it. They've been told.") { it.leaveChore(id) }

    override fun cancelChore(id: String) = choreOver("Taken down. Everyone waiting on it has been told.") { it.cancelChore(id) }

    override fun afterChore(id: String, came: List<String>, again: List<String>) {
        run { api ->
            val made = api.afterChore(id, ChoreAfter(came, again)).matches
            set { s -> s.copy(newMatch = made.firstOrNull() ?: s.newMatch, matches = made + s.matches.filterNot { m -> made.any { it.id == m.id } }) }
            show(api.chore(id))
            loadChores(api)
            if (made.isEmpty()) say("Thanks. Nobody sees what you said.")
        }
    }

    override fun sawChores() {
        prefs.choresSeen = true
        set { it.copy(choresSeen = true) }
    }

    override fun openPerson(id: String) {
        run { api ->
            val p = api.person(id)
            set { it.copy(person = p) }
        }
    }

    override fun closePerson() = set { it.copy(person = null) }

    override fun refreshPassport() {
        run(busy = false) { api ->
            val p = api.passport()
            set { it.copy(passport = p) }
        }
    }

    override fun openPlan(id: String) {
        run { api -> set { it.copy(openPlan = api.plan(id)) } }
    }

    override fun closePlan() = set { it.copy(openPlan = null) }

    private fun planChanged(api: SocialApi, detail: PlanDetail, message: String? = null) {
        val plans = api.plans(_state.value.planFilter)
        val mine = api.plans(null, mine = true)
        val sparks = sparksNow(api)
        set { it.copy(openPlan = detail, plans = plans, myPlans = mine, plansLoaded = true, sparks = sparks) }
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
            set { it.copy(matches = matches, matchesLoaded = true) }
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

    /** Runs [fetch] every few seconds under [key] until it's closed or the server refuses. */
    private fun poll(key: String, fetch: (SocialApi) -> Unit) {
        synchronized(threadJobs) {
            threadJobs.remove(key)?.cancel()
            threadJobs[key] = scope.launch {
                while (isActive) {
                    val url = serverUrl ?: break
                    try {
                        withContext(io) { fetch(api(url)) }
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

    private fun stopPoll(key: String) {
        synchronized(threadJobs) { threadJobs.remove(key)?.cancel() }
    }

    override fun openThread(matchId: String) = poll(matchId) { api ->
        merge(matchId, api.messages(matchId, _state.value.threads[matchId]?.lastOrNull()?.id ?: 0L))
    }

    override fun closeThread(matchId: String) = stopPoll(matchId)

    private fun mergePlan(planId: String, fresh: List<PlanMessage>) = set { s ->
        if (fresh.isEmpty()) return@set s
        s.copy(planChats = s.planChats + (planId to (s.planChats[planId].orEmpty() + fresh).distinctBy { it.id }.sortedBy { it.id }))
    }

    override fun openPlanChat(id: String) = poll(id) { api -> mergePlan(id, api.planChat(id, _state.value.planChats[id]?.lastOrNull()?.id ?: 0L)) }

    override fun closePlanChat(id: String) = stopPoll(id)

    private fun stopThreads() = synchronized(threadJobs) {
        threadJobs.values.forEach { it.cancel() }
        threadJobs.clear()
    }

    private fun outbox(thread: String, f: (List<Outgoing>) -> List<Outgoing>) = set { s ->
        val next = f(s.outbox[thread].orEmpty())
        s.copy(outbox = if (next.isEmpty()) s.outbox - thread else s.outbox + (thread to next))
    }

    /**
     * Shows [text] in the chat at once and sends it. If it doesn't get there it stays, marked,
     * to send again or throw away. Messages in one chat go in the order they were written.
     */
    private fun post(thread: String, text: String, key: Long = System.nanoTime(), send: (SocialApi) -> Unit) {
        outbox(thread) { list -> if (list.any { it.key == key }) list.map { if (it.key == key) it.copy(failed = false) else it } else list + Outgoing(key, text) }
        unsent[key] = send
        val lock = synchronized(sendLocks) { sendLocks.getOrPut(thread) { Mutex() } }
        scope.launch {
            lock.withLock {
                val url = serverUrl ?: return@withLock
                try {
                    withContext(io) { send(api(url)) }
                    unsent.remove(key)
                    outbox(thread) { list -> list.filterNot { it.key == key } }
                } catch (e: SocialException) {
                    outbox(thread) { list -> list.map { if (it.key == key) it.copy(failed = true) else it } }
                    // Offline says so on the message itself; a refusal has a reason worth reading.
                    if (e.status != 0) fail(e)
                }
            }
        }
    }

    override fun send(matchId: String, body: String) {
        val text = body.trim()
        if (text.isEmpty()) return
        post(matchId, text) { api -> merge(matchId, listOf(api.send(matchId, text))) }
    }

    override fun sayInPlan(id: String, body: String) {
        val text = body.trim()
        if (text.isEmpty()) return
        post(id, text) { api -> mergePlan(id, listOf(api.sayInPlan(id, text))) }
    }

    override fun resend(thread: String, key: Long) {
        val send = unsent[key] ?: return
        post(thread, "", key, send)
    }

    override fun discard(thread: String, key: Long) {
        unsent.remove(key)
        outbox(thread) { list -> list.filterNot { it.key == key } }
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
            passed = s.passed?.takeIf { it.id != userId },
            person = null,
            outbox = s.outbox - gone,
            planChats = s.planChats.mapValues { (_, lines) -> lines.filterNot { it.from.id == userId } },
        )
    }

    override fun block(userId: String) {
        run { api ->
            api.block(userId)
            forget(userId)
            say("Blocked. You won't see each other again.")
            plansAfterBlock(api)
        }
    }

    /** A block takes each of you off the other's plans, so what's on screen may have changed. */
    private fun plansAfterBlock(api: SocialApi) {
        val open = _state.value.openPlan?.plan?.id?.let { id -> runCatching { api.plan(id) }.getOrNull() }
        val plans = api.plans(_state.value.planFilter)
        val mine = api.plans(null, mine = true)
        set { it.copy(openPlan = open, plans = plans, myPlans = mine) }
        _state.value.openChore?.chore?.id?.let { id -> runCatching { show(api.chore(id)) }.onFailure { set { it.copy(openChore = null, choreGone = id) } } }
        loadChores(api)
    }

    override fun report(userId: String, kind: ReportKind, reason: String, shareChat: Boolean) {
        run { api ->
            api.report(ReportInput(userId, reason, kind, shareChat))
            forget(userId)
            say("Reported and blocked. Our team will look at it.")
            plansAfterBlock(api)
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
