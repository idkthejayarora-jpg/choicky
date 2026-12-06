package com.choicky.app.service

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.choicky.app.MainActivity
import com.choicky.app.R
import com.choicky.app.platform.NudgePrefs
import com.choicky.app.platform.Permissions
import com.choicky.app.platform.UsageReader
import com.choicky.app.ui.screens.planTime
import com.choicky.core.Clock
import com.choicky.core.Nudge
import com.choicky.core.SocialApps
import java.time.Instant

/**
 * The screen-time nudge. An inexact alarm wakes [NudgeReceiver] about every
 * 15 minutes; each wake reads today's usage on the phone and, when the
 * counted social apps are past the limit, posts one notification. No
 * foreground service and no network: when the phone is idle the alarm
 * waits, which is fine because nobody is scrolling then.
 */
object Nudger {
    const val ACTION_CHECK = "com.choicky.app.action.NUDGE_CHECK"
    /** Extra on the notification's tap intent: open the Plans tab. */
    const val EXTRA_OPEN_PLANS = "com.choicky.app.extra.OPEN_PLANS"
    private const val CHANNEL = "nudge"
    private const val NOTIFICATION_ID = 7
    private const val TAG = "ChoickyNudge"

    private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, NudgeReceiver::class.java).setAction(ACTION_CHECK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Starts or stops the repeating check to match the setting. Safe to call often. */
    fun schedule(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = alarmIntent(context)
        if (NudgePrefs(context).enabled) {
            alarms.setInexactRepeating(
                AlarmManager.ELAPSED_REALTIME,
                SystemClock.elapsedRealtime() + AlarmManager.INTERVAL_FIFTEEN_MINUTES,
                AlarmManager.INTERVAL_FIFTEEN_MINUTES,
                pending,
            )
        } else {
            alarms.cancel(pending)
        }
    }

    /** One check: reads today's usage and posts the nudge if it's due. Runs off the main thread. */
    fun check(context: Context, nowMillis: Long = System.currentTimeMillis()) {
        val prefs = NudgePrefs(context)
        val skip = when {
            !prefs.enabled -> "off"
            !Permissions.hasUsageAccess(context) -> "no Usage Access"
            !Permissions.hasNotifications(context) -> "notifications not allowed"
            else -> null
        }
        if (skip != null) {
            Log.i(TAG, "check skipped: $skip")
            return
        }
        val clock = Clock(nowMillis)
        val counted = SocialApps.all.map { it.pkg }.toSet() - prefs.excluded
        val usage = Nudge.usage(UsageReader(context).today(clock), counted)
        val (log, due) = Nudge.check(clock.iso, usage.totalMinutes, prefs.limit, prefs.log)
        prefs.log = log
        // Stays on the device: logcat is readable only over adb or by the system.
        Log.i(TAG, "check: ${usage.totalMinutes} of ${prefs.limit} min, sent today ${log.sent}, due $due ${usage.byApp}")
        if (due) post(context, Nudge.text(usage, prefs.limit, nextPlanLine(prefs, nowMillis)))
    }

    /** "Thursday bouldering, Thu 10 Dec · 7:00 pm", or null when there's no upcoming plan. */
    private fun nextPlanLine(prefs: NudgePrefs, nowMillis: Long): String? {
        val (title, at) = prefs.nextPlan ?: return null
        val start = runCatching { Instant.parse(at) }.getOrNull() ?: return null
        if (start.toEpochMilli() <= nowMillis) return null
        return "$title, ${planTime(at)}"
    }

    private fun post(context: Context, text: Nudge.Text) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL, "Screen-time nudge", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "When social apps pass the daily limit you set"
            }
            context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_OPEN_PLANS, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_choicky)
            .setContentTitle(text.title)
            .setContentText(text.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text.body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            // The permission was revoked between the check above and now.
            Log.w(TAG, "notify refused", e)
        }
    }
}
