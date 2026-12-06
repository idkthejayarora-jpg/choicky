package com.choicky.app

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.lifecycleScope
import com.choicky.app.platform.HazeGlass
import com.choicky.app.platform.InstalledApp
import com.choicky.app.platform.InstalledSocialApps
import com.choicky.app.platform.NudgePrefs
import com.choicky.app.platform.Permissions
import com.choicky.app.platform.UsageReader
import com.choicky.app.service.Nudger
import com.choicky.app.ui.ScreenTime
import com.choicky.app.ui.ScreenTimeActions
import com.choicky.app.ui.TrackedApp
import com.choicky.app.ui.components.LocalGlassBackdrop
import com.choicky.app.ui.screens.ChoickyRoot
import com.choicky.app.ui.theme.ChoickyTheme
import com.choicky.core.Clock
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val screenTime = mutableStateOf(ScreenTime())
    /** Goes up when the nudge notification asks for the Plans tab. */
    private val homeRequest = mutableIntStateOf(0)
    private val nudge by lazy { NudgePrefs(this) }
    /** Installed catalogue apps with their icons, loaded once per activity. */
    private var installed: List<InstalledApp>? = null

    private val notificationLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        refreshScreenTime()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Always dark UI: pin light status and navigation icons, whatever the system theme.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val social = choicky.social
        setContent {
            val haze = remember { HazeGlass(HazeState()) }
            ChoickyTheme(fonts = ChoickyApp.fonts) {
                CompositionLocalProvider(LocalGlassBackdrop provides haze) {
                    val state by social.state.collectAsState()
                    val now by produceState(System.currentTimeMillis()) {
                        while (true) {
                            delay(15_000L)
                            value = System.currentTimeMillis()
                        }
                    }
                    ChoickyRoot(
                        social = state,
                        socialActions = social,
                        clock = Clock(now),
                        contentModifier = Modifier.safeDrawingPadding(),
                        back = { enabled, onBack -> BackHandler(enabled, onBack) },
                        screenTime = screenTime.value,
                        screenTimeActions = screenTimeActions,
                        homeRequest = homeRequest.intValue,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(Nudger.EXTRA_OPEN_PLANS, false)) homeRequest.intValue++
    }

    override fun onResume() {
        super.onResume()
        refreshScreenTime()
        choicky.social.refresh()
        // Puts the alarm back if the system dropped it (force stop clears alarms).
        Nudger.schedule(this)
    }

    /** Reads settings, permissions and today's usage of the installed social apps. */
    private fun refreshScreenTime() {
        lifecycleScope.launch {
            screenTime.value = withContext(Dispatchers.IO) { loadScreenTime() }
        }
    }

    private fun loadScreenTime(): ScreenTime {
        val usageAccess = Permissions.hasUsageAccess(this)
        val apps = installed ?: InstalledSocialApps.list(this).also { installed = it }
        val durations = if (usageAccess) UsageReader(this).today() else emptyMap()
        val excluded = nudge.excluded
        val tracked = apps
            .map { a -> TrackedApp(a.app.pkg, a.label, a.icon as ImageBitmap?, a.app.pkg !in excluded, ((durations[a.app.pkg] ?: 0L) / 60_000L).toInt()) }
            .sortedWith(compareByDescending<TrackedApp> { it.minutesToday }.thenBy { it.name.lowercase() })
        return ScreenTime(
            usageAccess = usageAccess,
            notifications = Permissions.hasNotifications(this),
            enabled = nudge.enabled,
            limitMinutes = nudge.limit,
            apps = tracked,
        )
    }

    private fun launchSafely(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            runCatching { startActivity(Permissions.appDetailsIntent(this)) }
        }
    }

    private val screenTimeActions = object : ScreenTimeActions {
        override fun setEnabled(enabled: Boolean) {
            nudge.enabled = enabled
            screenTime.value = screenTime.value.copy(enabled = enabled)
            Nudger.schedule(this@MainActivity)
            if (enabled && !Permissions.hasNotifications(this@MainActivity)) requestNotifications()
            refreshScreenTime()
        }

        override fun setLimit(minutes: Int) {
            nudge.limit = minutes
            screenTime.value = screenTime.value.copy(limitMinutes = minutes)
        }

        override fun setCounted(pkg: String, counted: Boolean) {
            nudge.excluded = if (counted) nudge.excluded - pkg else nudge.excluded + pkg
            screenTime.value = screenTime.value.copy(apps = screenTime.value.apps.map { if (it.pkg == pkg) it.copy(counted = counted) else it })
        }

        override fun openUsageAccess() = launchSafely(Permissions.usageAccessIntent())

        /**
         * The system dialog on Android 13+ the first time; after that (or if the
         * person turned notifications off by hand) the app's notification settings.
         */
        override fun requestNotifications() {
            val canAsk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                (!nudge.askedNotifications || shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))
            if (canAsk) {
                nudge.askedNotifications = true
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                launchSafely(Permissions.notificationSettingsIntent(this@MainActivity))
            }
        }
    }
}
