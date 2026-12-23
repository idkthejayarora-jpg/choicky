package com.choicky.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import com.choicky.core.Nudge
import com.choicky.core.social.LocationInput

/** A social app from the nudge's catalogue that is installed on this phone. */
data class TrackedApp(
    val pkg: String,
    val name: String,
    val icon: ImageBitmap?,
    /** Whether its time counts toward the daily limit. */
    val counted: Boolean,
    val minutesToday: Int,
)

/** The screen-time nudge as the screens see it: settings, permissions and today's numbers. */
data class ScreenTime(
    val usageAccess: Boolean = false,
    val notifications: Boolean = false,
    val enabled: Boolean = false,
    val limitMinutes: Int = Nudge.DEFAULT_LIMIT,
    val apps: List<TrackedApp> = emptyList(),
) {
    val countedMinutes: Int get() = apps.filter { it.counted }.sumOf { it.minutesToday }

    /** On, and able to work: it can read usage and post a notification. */
    val active: Boolean get() = enabled && usageAccess && notifications
}

/** Everything the screen-time screens can ask the platform for. */
interface ScreenTimeActions {
    fun setEnabled(enabled: Boolean)
    fun setLimit(minutes: Int)
    fun setCounted(pkg: String, counted: Boolean)
    fun openUsageAccess()
    fun requestNotifications()
}

object NoScreenTime : ScreenTimeActions {
    override fun setEnabled(enabled: Boolean) = Unit
    override fun setLimit(minutes: Int) = Unit
    override fun setCounted(pkg: String, counted: Boolean) = Unit
    override fun openUsageAccess() = Unit
    override fun requestNotifications() = Unit
}

/** What only the phone can do: pick photos and find roughly where it is. */
interface Device {
    /** Opens the system photo picker for up to [max] photos. The platform scales and uploads each one. */
    fun pickPhotos(max: Int)
    /** Asks for approximate location and reports it rounded to about a kilometre, or null if refused or unknown. */
    fun locate(onResult: (LocationInput?) -> Unit)

    /** Whether this copy updates itself: the website's does, Google Play's mustn't. */
    val selfUpdates: Boolean get() = false
    /** In-app updates, for an app installed from the website rather than a store. Observable state. */
    val update: UpdateState get() = UpdateState.None
    /** The installed app's version, as "0.5.0 (build 50)". */
    val version: String get() = ""
    /** Looks for a newer release. [manual] reports "up to date" too, for a tap on Check for updates. */
    fun checkForUpdate(manual: Boolean) = Unit
    /** Downloads the newer release in the app, checks it, and hands it to Android's installer. */
    fun startUpdate() = Unit
    /** Puts the update card away until the next launch. */
    fun dismissUpdate() = Unit

    /** Opens a maps app searching for [query] (a venue, its area and city), or maps in the browser. */
    fun openMaps(query: String) = Unit
    /** Opens the calendar app with a new event filled in, to save or not; needs no calendar permission. */
    fun addToCalendar(event: CalendarEvent) = Unit
    /** The share sheet, with [text] ready to send. */
    fun share(text: String) = Unit
}

/** A plan as a calendar event. Times are epoch milliseconds. */
data class CalendarEvent(val title: String, val startMillis: Long, val endMillis: Long, val location: String, val notes: String)

/** Where an in-app update is up to. */
sealed interface UpdateState {
    /** Nothing to show: not checked yet, or up to date after an automatic check. */
    data object None : UpdateState
    data object Checking : UpdateState
    /** Up to date, after a check someone asked for. */
    data object UpToDate : UpdateState
    data class Available(val version: String, val sizeMb: Float, val notes: String) : UpdateState
    data class Downloading(val version: String, val progress: Float) : UpdateState
    /** Android needs "Install unknown apps" allowed for Choicky; the settings screen is open. */
    data class NeedsPermission(val version: String) : UpdateState
    /** Handed to Android's installer, which asks to confirm. */
    data class Installing(val version: String) : UpdateState
    /** [reinstall] is where to get the app by hand, when the update can't go over this copy. */
    data class Failed(val message: String, val reinstall: String? = null) : UpdateState
}

object NoDevice : Device {
    override fun pickPhotos(max: Int) = Unit
    override fun locate(onResult: (LocationInput?) -> Unit) = onResult(null)
}

/** Platform back-button hook: Android supplies BackHandler, previews supply a no-op. */
typealias BackSlot = @Composable (enabled: Boolean, onBack: () -> Unit) -> Unit
