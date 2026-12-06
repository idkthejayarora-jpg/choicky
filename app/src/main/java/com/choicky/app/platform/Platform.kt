package com.choicky.app.platform

import android.Manifest
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.choicky.core.Clock
import com.choicky.core.SocialApp
import com.choicky.core.SocialApps
import com.choicky.core.UEvent
import com.choicky.core.UsageMath

object Permissions {
    @Suppress("DEPRECATION")
    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return if (mode == AppOpsManager.MODE_DEFAULT) {
            context.checkCallingOrSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
        } else {
            mode == AppOpsManager.MODE_ALLOWED
        }
    }

    /** Whether a notification would actually show: the runtime permission on 13+, and the app switch everywhere. */
    fun hasNotifications(context: Context): Boolean {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun usageAccessIntent(): Intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)

    fun notificationSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

    fun appDetailsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
}

/** A social app from the catalogue that is installed here, with its launcher label and icon. */
data class InstalledApp(val app: SocialApp, val label: String, val icon: ImageBitmap?)

object InstalledSocialApps {
    /**
     * The catalogue's apps that are installed. Package visibility on Android 11+
     * comes from the matching <queries> list in AndroidManifest.xml.
     */
    @Suppress("DEPRECATION")
    fun list(context: Context, withIcons: Boolean = true): List<InstalledApp> {
        val pm = context.packageManager
        return SocialApps.all.mapNotNull { app ->
            val info = runCatching { pm.getApplicationInfo(app.pkg, 0) }.getOrNull() ?: return@mapNotNull null
            val icon = if (withIcons) runCatching { pm.getApplicationIcon(info).toBitmap(96, 96).asImageBitmap() }.getOrNull() else null
            InstalledApp(app, pm.getApplicationLabel(info).toString().ifBlank { app.name }, icon)
        }
    }
}

/** Reads raw usage events and hands them to the pure maths in :core. */
class UsageReader(context: Context) {
    private val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

    private fun events(from: Long, to: Long): List<UEvent> {
        val list = ArrayList<UEvent>()
        val stream = runCatching { usm.queryEvents(from, to) }.getOrNull() ?: return list
        val e = UsageEvents.Event()
        while (stream.hasNextEvent()) {
            stream.getNextEvent(e)
            if (e.eventType in UsageMath.RELEVANT) list.add(UEvent(e.packageName ?: "", e.eventType, e.timeStamp, e.className ?: ""))
        }
        return list
    }

    /**
     * Foreground milliseconds per app since midnight. Reads from a little before
     * midnight so an app already open at midnight is counted from 00:00.
     */
    fun today(clock: Clock = Clock.now()): Map<String, Long> {
        val start = clock.startOfDay()
        return UsageMath.foregroundDurations(events(start - LOOKBACK_MS, clock.nowMillis), start, clock.nowMillis)
    }

    private companion object {
        const val LOOKBACK_MS = 3 * 60 * 60 * 1000L
    }
}
