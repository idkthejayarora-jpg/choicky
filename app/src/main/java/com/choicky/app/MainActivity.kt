package com.choicky.app

import dev.chrisbanes.haze.HazeState
import com.choicky.app.ui.components.LocalGlassBackdrop
import com.choicky.app.platform.HazeGlass
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.choicky.app.platform.AppCatalog
import com.choicky.app.platform.Permissions
import com.choicky.app.service.GuardianService
import com.choicky.app.ui.AppInfo
import com.choicky.app.ui.ChoickyActions
import com.choicky.app.ui.PermissionState
import com.choicky.app.ui.UiEnv
import com.choicky.app.ui.screens.ChoickyRoot
import com.choicky.app.ui.theme.ChoickyTheme
import com.choicky.core.Clock
import com.choicky.core.GameEngine
import com.choicky.core.Outcome
import com.choicky.core.Settings
import com.choicky.core.Stat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val permissions = mutableStateOf(PermissionState(usageAccess = false, overlay = false, notifications = false))
    private val apps = mutableStateOf<List<AppInfo>>(emptyList())
    private val baselineScreen = mutableStateOf<Int?>(null)
    private val baselinePerApp = mutableStateOf<Map<String, Int>>(emptyMap())
    private var baselineLoaded = false

    private val notificationLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        refreshPermissions()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Always dark UI: pin light status and navigation icons, whatever the system theme.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        refreshPermissions()
        val store = choicky.store
        setContent {
            val haze = remember { HazeGlass(HazeState()) }
            ChoickyTheme(fonts = ChoickyApp.fonts) {
                CompositionLocalProvider(LocalGlassBackdrop provides haze) {
                    val state by store.state.collectAsState()
                    val events by store.events.collectAsState()
                    val usage by store.usage.collectAsState()
                    val social by choicky.social.state.collectAsState()
                    val now by produceState(System.currentTimeMillis()) {
                        while (true) {
                            delay(if (store.current().focus != null) 1_000L else 15_000L)
                            value = System.currentTimeMillis()
                        }
                    }
                    val env = UiEnv(
                        apps = apps.value,
                        usage = usage,
                        permissions = permissions.value,
                        baselineScreenMinutes = baselineScreen.value,
                        baselinePerAppMinutes = baselinePerApp.value,
                        suggestedHollow = AppCatalog.SUGGESTED,
                    )
                    ChoickyRoot(
                        state = state,
                        clock = Clock(now),
                        env = env,
                        events = events,
                        actions = actions,
                        contentModifier = Modifier.safeDrawingPadding(),
                        back = { enabled, onBack -> BackHandler(enabled, onBack) },
                        social = social,
                        socialActions = choicky.social,
                    )
                }
            }
        }
        lifecycleScope.launch {
            apps.value = withContext(Dispatchers.IO) { AppCatalog.launchable(this@MainActivity) }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
        val app = choicky
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { app.sync() }
            if (!baselineLoaded && permissions.value.usageAccess) {
                baselineLoaded = true
                val (screen, perApp) = withContext(Dispatchers.IO) { app.reader.baseline(Clock.now(), app.excluded) }
                baselineScreen.value = screen
                baselinePerApp.value = perApp
            }
        }
        if (app.store.current().onboarded) GuardianService.start(this)
        app.social.refresh()
    }

    private fun refreshPermissions() {
        permissions.value = Permissions.state(this)
    }

    private fun launchSafely(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            runCatching { startActivity(Permissions.appDetailsIntent(this)) }
        }
    }

    private val actions = object : ChoickyActions {
        private val store get() = choicky.store

        override fun startFocus(minutes: Int) {
            store.dispatchState { GameEngine.startFocus(it, minutes, Clock.now()) }
            GuardianService.start(this@MainActivity)
        }

        override fun abandonFocus() {
            store.dispatch { GameEngine.finishFocus(it, Clock.now(), abandoned = true) }
            GuardianService.start(this@MainActivity)
        }

        override fun finishFocusIfDue() {
            store.dispatch { s ->
                val f = s.focus
                if (f != null && System.currentTimeMillis() >= f.endsAt) GameEngine.finishFocus(s, Clock.now(), abandoned = false) else Outcome(s)
            }
        }

        override fun claimQuest(id: String) = store.dispatch { GameEngine.claimQuest(it, id, Clock.now()) }
        override fun claimChest() = store.dispatch { GameEngine.claimTrialChest(it, Clock.now()) }
        override fun logAction(id: String) = store.dispatch { GameEngine.logAction(it, id) }
        override fun completeMicro(id: String) = store.dispatch { GameEngine.completeMicro(it, id) }
        override fun startPath(id: String) = store.dispatchState { GameEngine.startPath(it, id, Clock.now()) }
        override fun abandonPath() = store.dispatchState { GameEngine.abandonPath(it) }
        override fun checkInPath() = store.dispatch { GameEngine.checkInPath(it, Clock.now()) }
        override fun equipTitle(title: String) = store.dispatchState { if (title in it.titles) it.copy(equippedTitle = title) else it }
        override fun markChapterSeen(id: String) = store.dispatchState { GameEngine.markChapterSeen(it, id) }
        override fun updateSettings(transform: (Settings) -> Settings) = store.dispatchState { it.copy(settings = transform(it.settings)) }
        override fun setHollowApps(pkgs: Set<String>) = store.dispatchState { it.copy(hollowApps = pkgs) }
        override fun rename(hero: String, companion: String) = store.dispatchState {
            it.copy(heroName = hero.trim().ifEmpty { it.heroName }, companionName = companion.trim().ifEmpty { it.companionName })
        }

        override fun completeOnboarding(heroName: String, focusStats: Set<Stat>, hollowApps: Set<String>, hollowBudget: Int, screenGoal: Int) {
            val baseline = baselineScreen.value
            val hollowBaseline = if (baseline == null) null else baselinePerApp.value.filterKeys { it in hollowApps }.values.sum()
            val app = choicky
            lifecycleScope.launch {
                app.store.commit {
                    Outcome(GameEngine.completeOnboarding(it, heroName, focusStats, hollowApps, hollowBudget, screenGoal, baseline, hollowBaseline, Clock.now()))
                }
                withContext(Dispatchers.IO) { app.sync() }
                GuardianService.start(this@MainActivity)
            }
        }

        override fun openUsageAccess() = launchSafely(Permissions.usageAccessIntent())
        override fun openOverlaySettings() = launchSafely(Permissions.overlayIntent(this@MainActivity))
        override fun openBatterySettings() = launchSafely(Permissions.batteryIntent())

        override fun requestNotifications() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                launchSafely(Permissions.appDetailsIntent(this@MainActivity))
            }
        }

        override fun refreshUsage() {
            val app = choicky
            lifecycleScope.launch(Dispatchers.IO) { app.sync() }
        }

        override fun consumeEvent() = store.consumeEvent()

        override fun resetAll() {
            val app = choicky
            lifecycleScope.launch { app.store.reset() }
        }
    }
}
