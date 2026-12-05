package com.choicky.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import com.choicky.core.Settings
import com.choicky.core.Stat
import com.choicky.core.UsageSnapshot

/** A launchable app on the device. Icon is optional so previews work without a PackageManager. */
data class AppInfo(val pkg: String, val label: String, val icon: ImageBitmap?)

data class PermissionState(
    val usageAccess: Boolean,
    val overlay: Boolean,
    val notifications: Boolean,
) {
    val guardianReady: Boolean get() = usageAccess && overlay
}

/** Everything the UI needs from the platform, as plain data. */
data class UiEnv(
    val apps: List<AppInfo>,
    val usage: UsageSnapshot?,
    val permissions: PermissionState,
    val baselineScreenMinutes: Int?,
    /** Average minutes per day for each app over the days Android still has history for. */
    val baselinePerAppMinutes: Map<String, Int>,
    val suggestedHollow: Set<String>,
) {
    fun baselineHollow(hollow: Set<String>): Int? =
        if (baselineScreenMinutes == null) null else baselinePerAppMinutes.filterKeys { it in hollow }.values.sum()
}

/** All user intents. The Android layer implements this against GameStore and system settings. */
interface ChoickyActions {
    fun startFocus(minutes: Int)
    fun abandonFocus()
    fun finishFocusIfDue()
    fun claimQuest(id: String)
    fun claimChest()
    fun logAction(id: String)
    fun completeMicro(id: String)
    fun startPath(id: String)
    fun abandonPath()
    fun checkInPath()
    fun equipTitle(title: String)
    fun markChapterSeen(id: String)
    fun updateSettings(transform: (Settings) -> Settings)
    fun setHollowApps(pkgs: Set<String>)
    fun rename(hero: String, companion: String)
    fun completeOnboarding(heroName: String, focusStats: Set<Stat>, hollowApps: Set<String>, hollowBudget: Int, screenGoal: Int)
    fun openUsageAccess()
    fun openOverlaySettings()
    fun requestNotifications()
    fun openBatterySettings()
    fun refreshUsage()
    fun consumeEvent()
    fun resetAll()
}

/** Platform back-button hook: Android supplies BackHandler, previews supply a no-op. */
typealias BackSlot = @Composable (enabled: Boolean, onBack: () -> Unit) -> Unit
