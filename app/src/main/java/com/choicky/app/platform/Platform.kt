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
import com.choicky.app.ui.AppInfo
import com.choicky.app.ui.PermissionState
import com.choicky.core.Clock
import com.choicky.core.UEvent
import com.choicky.core.UsageMath
import com.choicky.core.UsageSnapshot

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

    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun hasNotifications(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }

    fun state(context: Context) = PermissionState(hasUsageAccess(context), canDrawOverlays(context), hasNotifications(context))

    fun usageAccessIntent(): Intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)

    fun overlayIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))

    fun appDetailsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))

    fun batteryIntent(): Intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
}

object AppCatalog {
    /** Packages that are commonly time sinks. Only used to pre-tick boxes; the user decides. */
    val SUGGESTED = setOf(
        "com.instagram.android", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.google.android.youtube",
        "com.facebook.katana", "com.twitter.android", "com.reddit.frontpage", "com.snapchat.android",
        "com.pinterest", "tv.twitch.android.app", "com.netflix.mediaclient", "com.tumblr",
        "com.facebook.lite", "com.instagram.barcelona", "com.vanced.android.youtube", "app.revanced.android.youtube",
        "com.linkedin.android", "com.ninegag.android.app", "com.bereal.ft", "com.discord",
    )

    @Suppress("DEPRECATION")
    fun launchable(context: Context, withIcons: Boolean = true): List<AppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val infos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            pm.queryIntentActivities(intent, 0)
        }
        return infos
            .distinctBy { it.activityInfo.packageName }
            .filter { it.activityInfo.packageName != context.packageName }
            .map { ri ->
                val icon: ImageBitmap? = if (withIcons) {
                    runCatching { ri.loadIcon(pm).toBitmap(96, 96).asImageBitmap() }.getOrNull()
                } else {
                    null
                }
                AppInfo(ri.activityInfo.packageName, ri.loadLabel(pm).toString(), icon)
            }
            .sortedBy { it.label.lowercase() }
    }

    @Suppress("DEPRECATION")
    fun app(context: Context, pkg: String): AppInfo? = runCatching {
        val pm = context.packageManager
        val ai = pm.getApplicationInfo(pkg, 0)
        AppInfo(pkg, pm.getApplicationLabel(ai).toString(), pm.getApplicationIcon(ai).toBitmap(96, 96).asImageBitmap())
    }.getOrNull()

    /** Home-screen apps: their time isn't "use", so it's excluded from totals. */
    @Suppress("DEPRECATION")
    fun launchers(context: Context): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return context.packageManager.queryIntentActivities(intent, 0).map { it.activityInfo.packageName }.toSet() +
            setOf("com.android.systemui")
    }
}

/** Reads raw UsageEvents and hands them to the pure maths in :core. */
class UsageReader(context: Context) {
    private val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

    fun events(from: Long, to: Long): List<UEvent> {
        val list = ArrayList<UEvent>()
        val stream = runCatching { usm.queryEvents(from, to) }.getOrNull() ?: return list
        val e = UsageEvents.Event()
        while (stream.hasNextEvent()) {
            stream.getNextEvent(e)
            val type = e.eventType
            if (type in RELEVANT) list.add(UEvent(e.packageName ?: "", type, e.timeStamp))
        }
        return list
    }

    fun snapshot(start: Long, end: Long, hollow: Set<String>, excluded: Set<String>): UsageSnapshot =
        UsageMath.snapshot(events(start - LOOKBACK_MS, end), start, end, hollow, excluded)

    /**
     * Average daily screen minutes and per-app minutes over the last [days] full
     * days that have data. Android keeps only about a week of event history.
     */
    fun baseline(clock: Clock, excluded: Set<String>, days: Int = 7): Pair<Int?, Map<String, Int>> {
        var counted = 0
        var screen = 0L
        val perApp = HashMap<String, Long>()
        for (i in 1..days) {
            val day = clock.date.minusDays(i.toLong())
            val snap = snapshot(clock.startOfDay(day), clock.endOfDay(day), emptySet(), excluded)
            if (snap.screenMinutes <= 0) continue
            counted++
            screen += snap.screenMinutes
            snap.perApp.forEach { (pkg, ms) -> perApp[pkg] = (perApp[pkg] ?: 0L) + ms }
        }
        if (counted == 0) return null to emptyMap()
        return (screen / counted).toInt() to perApp.mapValues { (it.value / counted / 60_000L).toInt() }.filterValues { it > 0 }
    }

    private companion object {
        const val LOOKBACK_MS = 3 * 60 * 60 * 1000L
        val RELEVANT = setOf(
            UsageMath.ACTIVITY_RESUMED, UsageMath.ACTIVITY_PAUSED, UsageMath.ACTIVITY_STOPPED,
            UsageMath.SCREEN_INTERACTIVE, UsageMath.SCREEN_NON_INTERACTIVE, UsageMath.KEYGUARD_HIDDEN,
            UsageMath.DEVICE_SHUTDOWN,
        )
    }
}
