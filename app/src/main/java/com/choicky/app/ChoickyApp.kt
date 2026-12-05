package com.choicky.app

import android.app.Application
import android.content.Context
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.choicky.app.ui.theme.ChoickyFonts
import com.choicky.app.data.GameStore
import com.choicky.app.net.SocialController
import com.choicky.app.platform.AndroidSocialPrefs
import com.choicky.app.platform.AppCatalog
import com.choicky.app.platform.Permissions
import com.choicky.app.platform.UsageReader
import com.choicky.app.ui.screens.ringValues
import com.choicky.app.widget.RingsWidget
import com.choicky.core.Clock
import com.choicky.core.GameEngine
import com.choicky.core.Outcome
import java.time.LocalDate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class ChoickyApp : Application() {
    lateinit var store: GameStore
        private set
    lateinit var reader: UsageReader
        private set
    lateinit var social: SocialController
        private set
    val excluded: Set<String> by lazy { AppCatalog.launchers(this) }

    override fun onCreate() {
        super.onCreate()
        store = GameStore(this)
        reader = UsageReader(this)
        social = SocialController(BuildConfig.SOCIAL_API_URL, AndroidSocialPrefs(this), store.scope)
        // Keep the home-screen widget in step with the game, but only redraw when
        // something it shows has changed (the service syncs every 30 s).
        store.scope.launch {
            store.state
                .map { s -> Triple(ringValues(s, Clock.now()), s.today.hollowMinutes, s.settings.hollowBudgetMinutes) }
                .distinctUntilChanged()
                .collect { runCatching { RingsWidget.refresh(this@ChoickyApp, store.current()) } }
        }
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
        /** Inter, Text cut for body sizes and Display cut for large titles and numerals. */
        val fonts = ChoickyFonts(
            text = FontFamily(
                Font(R.font.inter_regular, FontWeight.Normal),
                Font(R.font.inter_medium, FontWeight.Medium),
                Font(R.font.inter_semibold, FontWeight.SemiBold),
                Font(R.font.inter_bold, FontWeight.Bold),
            ),
            display = FontFamily(
                Font(R.font.inter_display_semibold, FontWeight.SemiBold),
                Font(R.font.inter_display_bold, FontWeight.Bold),
            ),
        )
    }
}

val Context.choicky: ChoickyApp get() = applicationContext as ChoickyApp
