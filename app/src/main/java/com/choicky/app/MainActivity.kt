package com.choicky.app

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CalendarContract
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.max
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.choicky.app.net.SocialPhase
import com.choicky.app.platform.AndroidPhotos
import com.choicky.app.platform.HazeGlass
import com.choicky.app.platform.InstalledApp
import com.choicky.app.platform.InstalledSocialApps
import com.choicky.app.platform.Locator
import com.choicky.app.platform.NudgePrefs
import com.choicky.app.platform.Permissions
import com.choicky.app.platform.PhotoPrep
import com.choicky.app.platform.Updater
import com.choicky.app.platform.UsageReader
import com.choicky.app.service.AlertPrefs
import com.choicky.app.service.AppVisibility
import com.choicky.app.service.Nudger
import com.choicky.app.service.PlanAlarms
import com.choicky.app.service.Push
import com.choicky.app.service.UpdatesWorker
import com.choicky.app.ui.CalendarEvent
import com.choicky.app.ui.Device
import com.choicky.app.ui.ScreenTime
import com.choicky.app.ui.ScreenTimeActions
import com.choicky.app.ui.TrackedApp
import com.choicky.app.ui.UpdateState
import com.choicky.app.ui.components.Insets
import com.choicky.app.ui.components.Intro
import com.choicky.app.ui.components.LocalGlassBackdrop
import com.choicky.app.ui.components.LocalInsets
import com.choicky.app.ui.components.LocalIntro
import com.choicky.app.ui.components.LocalPhotos
import com.choicky.app.ui.components.LocalSite
import com.choicky.app.ui.components.rememberIntro
import com.choicky.app.ui.screens.ChoickyRoot
import com.choicky.app.ui.screens.ChoreLink
import com.choicky.app.ui.theme.ChoickyTheme
import com.choicky.core.Clock
import com.choicky.core.social.LocationInput
import com.choicky.core.social.SocialLimits
import dev.chrisbanes.haze.HazeState
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val screenTime = mutableStateOf(ScreenTime())
    /** Goes up when the nudge notification asks for the Plans tab. */
    private val homeRequest = mutableIntStateOf(0)
    /** A plan to open, from a shared link or a reminder (choicky://plan/{id}). */
    private val planRequest = mutableStateOf<String?>(null)
    /** A chat to open, from a match or message notification (choicky://chat/{matchId}). */
    private val chatRequest = mutableStateOf<String?>(null)
    /** A plan's group chat to open, from its notification (choicky://group/{planId}). */
    private val groupRequest = mutableStateOf<String?>(null)
    /** Something in Chores to open, from a notification or a reminder (choicky://chore/{id} and friends). */
    private val choreRequest = mutableStateOf<ChoreLink?>(null)
    private val nudge by lazy { NudgePrefs(this) }
    /** Installed catalogue apps with their icons, loaded once per activity. */
    private var installed: List<InstalledApp>? = null

    private val notificationLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        refreshScreenTime()
    }

    /**
     * Picked photos are scaled and re-encoded off the main thread, then uploaded.
     * Free slots are counted when the result arrives, not when the picker opened,
     * so a picker that outlives the activity still can't overfill the profile.
     */
    private val photoPicker = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(SocialLimits.PHOTOS_MAX)) { uris ->
        val social = choicky.social
        val s = social.state.value
        val free = SocialLimits.PHOTOS_MAX - s.photos.size - s.uploading
        val picked = uris.take(free.coerceAtLeast(0))
        if (picked.isEmpty()) return@registerForActivityResult
        val resolver = applicationContext.contentResolver
        choicky.scope.launch {
            var small = 0
            var unreadable = 0
            for (uri in picked) {
                when (val r = withContext(Dispatchers.IO) { PhotoPrep.prepare(resolver, uri) }) {
                    is PhotoPrep.Result.Ok -> social.uploadPhoto(r.jpeg)
                    PhotoPrep.Result.TooSmall -> small++
                    PhotoPrep.Result.Unreadable -> unreadable++
                }
            }
            when {
                small > 0 -> social.tell("Photos need to be at least ${SocialLimits.PHOTO_EDGE_MIN} pixels on each side.")
                unreadable > 0 -> social.tell("That photo couldn't be opened. Try another one.")
            }
        }
    }

    private var pendingLocate: ((LocationInput?) -> Unit)? = null

    private val locationLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val callback = pendingLocate ?: return@registerForActivityResult
        pendingLocate = null
        if (granted) {
            locateNow(callback)
        } else {
            choicky.social.tell("Location is off for Choicky, so distances use your city centre.")
            callback(null)
        }
    }

    private fun locateNow(callback: (LocationInput?) -> Unit) {
        Locator.locate(this) { loc ->
            if (loc == null) choicky.social.tell("Couldn't find your location. Check that location is on.")
            callback(loc)
        }
    }

    /** In-app updates from this repository's GitHub releases. */
    private val updater by lazy {
        Updater(
            context = applicationContext,
            repo = BuildConfig.UPDATE_REPO,
            currentBuild = BuildConfig.VERSION_CODE,
            versionName = BuildConfig.VERSION_NAME,
            getPage = BuildConfig.SOCIAL_API_URL.trimEnd('/').let { site ->
                if (site.isNotEmpty()) "$site/get.html" else "https://github.com/${BuildConfig.UPDATE_REPO}/releases/latest"
            },
        )
    }

    private val device = object : Device {
        override fun pickPhotos(max: Int) {
            if (max <= 0) return
            try {
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            } catch (_: ActivityNotFoundException) {
                choicky.social.tell("No photo picker on this phone.")
            }
        }

        override fun locate(onResult: (LocationInput?) -> Unit) {
            if (Locator.granted(this@MainActivity)) {
                locateNow(onResult)
            } else {
                pendingLocate = onResult
                locationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
        }

        override val selfUpdates: Boolean get() = BuildConfig.SELF_UPDATES
        override val update: UpdateState get() = updater.state
        override val version: String get() = updater.version
        override fun checkForUpdate(manual: Boolean) = updater.check(manual)
        override fun startUpdate() = updater.start(this@MainActivity)
        override fun dismissUpdate() = updater.dismiss()

        override fun openMaps(query: String) {
            val q = Uri.encode(query)
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$q")))
            } catch (_: ActivityNotFoundException) {
                // No maps app: maps in the browser.
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=$q")))
                } catch (_: ActivityNotFoundException) {
                    choicky.social.tell("No maps app on this phone.")
                }
            }
        }

        override fun addToCalendar(event: CalendarEvent) {
            val intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.startMillis)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.endMillis)
                .putExtra(CalendarContract.Events.TITLE, event.title)
                .putExtra(CalendarContract.Events.EVENT_LOCATION, event.location)
                .putExtra(CalendarContract.Events.DESCRIPTION, event.notes)
            try {
                startActivity(intent)
            } catch (_: ActivityNotFoundException) {
                choicky.social.tell("No calendar app on this phone.")
            }
        }

        override fun share(text: String) {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            try {
                startActivity(Intent.createChooser(send, null))
            } catch (_: ActivityNotFoundException) {
                choicky.social.tell("Nothing on this phone can share that.")
            }
        }
    }

    private val photos by lazy {
        AndroidPhotos(File(cacheDir, "photos")) { id -> choicky.social.photo(id) }.also { p ->
            lifecycleScope.launch(Dispatchers.IO) { p.trim() }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Always dark UI: pin light status and navigation icons, whatever the system theme.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val social = choicky.social
        if (savedInstanceState == null) {
            debugServer(intent)
            planLink(intent)
            plansRequested(intent)
        }
        // Plan reminders follow your plans: set when you join or host, cleared when you leave,
        // when a plan is cancelled, or when you sign out.
        lifecycleScope.launch {
            social.state.map { listOf(it.phase, it.plansLoaded && it.choresLoaded, it.myPlans, it.chores.mine) }.distinctUntilChanged().collect {
                val s = social.state.value
                when {
                    s.ready && s.plansLoaded && s.choresLoaded -> withContext(Dispatchers.IO) { PlanAlarms.sync(applicationContext, s.myPlans, s.chores.mine) }
                    s.phase == SocialPhase.SignedOut -> withContext(Dispatchers.IO) { PlanAlarms.sync(applicationContext, emptyList(), emptyList()) }
                }
            }
        }
        // Android 13+ asks before an app may notify. Ask once, when there's something worth being
        // told about (a plan you're going to, or a match), rather than at first launch or only
        // from the screen-time settings, which most people never open.
        lifecycleScope.launch {
            social.state.map { it.phase == SocialPhase.Ready && (it.myPlans.any { p -> !p.cancelled } || it.chores.mine.isNotEmpty() || it.matches.isNotEmpty()) }
                .distinctUntilChanged()
                .collect { worth -> if (worth) askNotificationsOnce() }
        }
        // The background check for matches and messages runs while you're signed in, and stops when you sign out.
        lifecycleScope.launch {
            social.state.map { it.phase }.distinctUntilChanged().collect { phase ->
                when (phase) {
                    SocialPhase.Ready -> {
                        UpdatesWorker.schedule(applicationContext)
                        Push.register(applicationContext)
                    }
                    SocialPhase.SignedOut -> UpdatesWorker.stop(applicationContext)
                    else -> Unit
                }
            }
        }
        // A copy built by CI with a run number checks for a newer release once per launch.
        // Local builds (version 1) and the emulator test's debug builds don't.
        if (savedInstanceState == null && BuildConfig.SELF_UPDATES && !BuildConfig.DEBUG && BuildConfig.VERSION_CODE > 1) updater.check(manual = false)
        setContent {
            val haze = remember { HazeGlass(HazeState()) }
            // Screens lay themselves out edge to edge and pad by these; bars draw under the system bars.
            val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
            val keyboard = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
            val insets = Insets(
                top = bars.calculateTopPadding(),
                bottom = bars.calculateBottomPadding(),
                ime = max(bars.calculateBottomPadding(), keyboard),
            )
            val intro = rememberIntro()
            ChoickyTheme(fonts = ChoickyApp.fonts) {
                CompositionLocalProvider(
                    LocalIntro provides intro,
                    LocalGlassBackdrop provides haze,
                    LocalInsets provides insets,
                    LocalSite provides BuildConfig.SOCIAL_API_URL.trimEnd('/'),
                    LocalPhotos provides photos,
                ) {
                    val state by social.state.collectAsState()
                    val now by produceState(System.currentTimeMillis()) {
                        while (true) {
                            delay(15_000L)
                            value = System.currentTimeMillis()
                        }
                    }
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))) {
                            ChoickyRoot(
                                social = state,
                                actions = social,
                                device = device,
                                clock = Clock(now),
                                back = { enabled, onBack -> BackHandler(enabled, onBack) },
                                screenTime = screenTime.value,
                                screenTimeActions = screenTimeActions,
                                openPlans = homeRequest.intValue,
                                openPlan = planRequest.value,
                                onPlanOpened = { planRequest.value = null },
                                openChat = chatRequest.value,
                                onChatOpened = { chatRequest.value = null },
                                openPlanChat = groupRequest.value,
                                onPlanChatOpened = { groupRequest.value = null },
                                openChore = choreRequest.value,
                                onChoreOpened = { choreRequest.value = null },
                            )
                        }
                        // The opening animation, once per launch, over whatever comes first
                        Intro(intro)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        plansRequested(intent)
        debugServer(intent)
        planLink(intent)
    }

    /** From the nudge, or a spark that became a group: open on Plans, whether the app was running or not. */
    private fun plansRequested(intent: Intent?) {
        if (intent?.getBooleanExtra(Nudger.EXTRA_OPEN_PLANS, false) == true) homeRequest.intValue++
    }

    /** The system's notification question, once; the screen-time settings can ask again later. */
    private fun askNotificationsOnce() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        if (nudge.askedNotifications) return
        nudge.askedNotifications = true
        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    /**
     * choicky://plan/{id}, from a shared plan's page or a reminder, opens that plan (after
     * sign-up, for someone new), and so does its web address, https://<site>/p/{id};
     * choicky://chat/{matchId} and choicky://group/{planId}, from notifications, open a chat;
     * choicky://chore/{id} a chore, choicky://chorechat/{id} its chat, and choicky://chores/board the board.
     * Debug builds also take --ei check_updates <seconds> to run the background check soon.
     */
    private fun planLink(intent: Intent?) {
        if (BuildConfig.DEBUG && intent?.hasExtra(EXTRA_CHECK_UPDATES) == true) {
            UpdatesWorker.runSoon(applicationContext, intent.getIntExtra(EXTRA_CHECK_UPDATES, 5).toLong())
        }
        val data = intent?.data ?: return
        if (data.scheme != "choicky" && data.scheme != "https") return
        if (data.host == "chores") {
            choreRequest.value = ChoreLink(null, trains = data.lastPathSegment == "trains")
            return
        }
        val id = data.lastPathSegment?.takeIf { it.matches(Regex("[0-9a-fA-F-]{36}")) } ?: return
        when {
            data.scheme == "https" || data.host == "plan" -> planRequest.value = id
            data.host == "chat" -> chatRequest.value = id
            data.host == "group" -> groupRequest.value = id
            data.host == "chore" -> choreRequest.value = ChoreLink(id)
            data.host == "chorechat" -> choreRequest.value = ChoreLink(id, chat = true)
        }
    }

    override fun onStart() {
        super.onStart()
        AppVisibility.foreground = true
    }

    override fun onStop() {
        super.onStop()
        AppVisibility.foreground = false
        // Whatever arrived while the app was open has been seen: the background check starts from here.
        AlertPrefs(applicationContext).since = java.time.Instant.now().toString()
    }

    /**
     * Debug builds only: `am start ... --es server http://10.0.2.2:8080` points the
     * app at another server (an empty value goes back to the built-in one). The
     * emulator test uses it; release builds ignore the extra.
     */
    private fun debugServer(intent: Intent?) {
        if (!BuildConfig.DEBUG || intent?.hasExtra(EXTRA_SERVER) != true) return
        choicky.social.overrideServer(intent.getStringExtra(EXTRA_SERVER))
    }

    override fun onResume() {
        super.onResume()
        refreshScreenTime()
        choicky.social.refresh()
        // Puts the alarms back if the system dropped them (force stop clears alarms).
        Nudger.schedule(this)
        lifecycleScope.launch(Dispatchers.IO) { PlanAlarms.restore(applicationContext) }
        // Back from "Install unknown apps": carry on with the update if it's allowed now.
        updater.resume(this)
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

    private companion object {
        const val EXTRA_SERVER = "server"
        const val EXTRA_CHECK_UPDATES = "check_updates"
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
