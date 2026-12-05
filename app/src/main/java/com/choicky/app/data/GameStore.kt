package com.choicky.app.data

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import com.choicky.app.ui.components.isBig
import com.choicky.core.GameEvent
import com.choicky.core.GameState
import com.choicky.core.Outcome
import com.choicky.core.UsageSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Single source of truth, shared by the UI, the Gate and the Guardian service
 * (all in one process). Every change goes through [apply] under a mutex and is
 * written atomically to a local JSON file. Nothing leaves the device.
 */
class GameStore(context: Context) {
    private val file = AtomicFile(File(context.filesDir, "choicky_state.json"))
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val mutex = Mutex()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(load())
    val state: StateFlow<GameState> = _state.asStateFlow()

    /** Queue of things to celebrate. The UI shows the head and calls [consumeEvent]. */
    private val _events = MutableStateFlow<List<GameEvent>>(emptyList())
    val events: StateFlow<List<GameEvent>> = _events.asStateFlow()

    /** Latest per-app usage for today, refreshed by the service and the UI. */
    val usage = MutableStateFlow<UsageSnapshot?>(null)

    fun current(): GameState = _state.value

    /**
     * Commits a pure game transition. With [celebrateSmall] false (used by the
     * Gate), small XP toasts are dropped and only big moments are queued.
     */
    suspend fun commit(celebrateSmall: Boolean = true, transform: (GameState) -> Outcome): Outcome = mutex.withLock {
        val before = _state.value
        val outcome = transform(before)
        if (outcome.state != before) {
            _state.value = outcome.state
            persist(outcome.state)
        }
        val queued = if (celebrateSmall) outcome.events else outcome.events.filter { it.isBig() }
        if (queued.isNotEmpty()) _events.update { it + queued }
        outcome
    }

    fun dispatch(celebrateSmall: Boolean = true, transform: (GameState) -> Outcome) {
        scope.launch { commit(celebrateSmall, transform) }
    }

    fun dispatchState(transform: (GameState) -> GameState) = dispatch { Outcome(transform(it)) }

    fun consumeEvent() = _events.update { it.drop(1) }

    suspend fun reset() = mutex.withLock {
        val fresh = GameState()
        _state.value = fresh
        _events.value = emptyList()
        persist(fresh)
    }

    private fun load(): GameState = try {
        if (file.baseFile.exists()) json.decodeFromString(GameState.serializer(), String(file.readFully(), Charsets.UTF_8)) else GameState()
    } catch (t: Throwable) {
        Log.e(TAG, "State unreadable, starting fresh", t)
        GameState()
    }

    private fun persist(state: GameState) {
        val out = try {
            file.startWrite()
        } catch (t: Throwable) {
            Log.e(TAG, "Cannot open state file", t)
            return
        }
        try {
            out.write(json.encodeToString(GameState.serializer(), state).toByteArray(Charsets.UTF_8))
            file.finishWrite(out)
        } catch (t: Throwable) {
            file.failWrite(out)
            Log.e(TAG, "Failed to save state", t)
        }
    }

    private companion object {
        const val TAG = "GameStore"
    }
}
