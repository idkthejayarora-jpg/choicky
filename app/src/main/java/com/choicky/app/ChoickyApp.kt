package com.choicky.app

import android.app.Application
import android.content.Context
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.choicky.app.data.GameStore
import com.choicky.app.platform.AppCatalog
import com.choicky.app.platform.Permissions
import com.choicky.app.platform.UsageReader
import com.choicky.core.Clock
import com.choicky.core.GameEngine
import com.choicky.core.Outcome
import java.time.LocalDate

class ChoickyApp : Application() {
    lateinit var store: GameStore
        private set
    lateinit var reader: UsageReader
        private set
    val excluded: Set<String> by lazy { AppCatalog.launchers(this) }

    override fun onCreate() {
        super.onCreate()
        store = GameStore(this)
        reader = UsageReader(this)
    }

    /**
     * Closes out any finished day (re-measured exactly from usage events),
     * then refreshes today's numbers. Called every 30 s by the service and on
     * every app resume, so it works even if the service was killed.
     */
    suspend fun sync(now: Long = System.currentTimeMillis()) {
        val clock = Clock(now)
        val state = store.current()
        val canRead = Permissions.hasUsageAccess(this)
        if (state.onboarded && state.today.date.isNotEmpty() && state.today.date != clock.iso && canRead) {
            val prev = runCatching { LocalDate.parse(state.today.date) }.getOrNull()
            val measured = prev?.let { reader.snapshot(clock.startOfDay(it), clock.endOfDay(it), state.hollowApps, excluded) }
            store.commit { GameEngine.rollover(it, clock, measured) }
        } else {
            store.commit { GameEngine.rollover(it, clock) }
        }
        if (canRead) {
            val snap = reader.snapshot(clock.startOfDay(), now, store.current().hollowApps, excluded)
            store.usage.value = snap
            store.commit { Outcome(GameEngine.updateMeasured(it, snap)) }
        }
    }

    companion object {
        val displayFont = FontFamily(
            Font(R.font.rajdhani_bold, FontWeight.Bold),
            Font(R.font.rajdhani_semibold, FontWeight.SemiBold),
        )
    }
}

val Context.choicky: ChoickyApp get() = applicationContext as ChoickyApp
