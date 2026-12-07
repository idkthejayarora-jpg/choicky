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
}

object NoDevice : Device {
    override fun pickPhotos(max: Int) = Unit
    override fun locate(onResult: (LocationInput?) -> Unit) = onResult(null)
}

/** Platform back-button hook: Android supplies BackHandler, previews supply a no-op. */
typealias BackSlot = @Composable (enabled: Boolean, onBack: () -> Unit) -> Unit
