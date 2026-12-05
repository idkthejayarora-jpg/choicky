package com.choicky.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.choicky.app.MainActivity
import com.choicky.app.R
import com.choicky.app.choicky
import com.choicky.app.gate.GateActivity
import com.choicky.app.platform.Permissions
import com.choicky.app.ui.components.formatMinutes
import com.choicky.core.Clock
import com.choicky.core.ForegroundTracker
import com.choicky.core.GameEngine
import com.choicky.core.GameEvent
import com.choicky.core.GameState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * The Guardian: a foreground service that polls UsageEvents about once a
 * second while the screen is on, raises the Gate over Hollow apps, keeps the
 * focus timer honest, and rolls days over. It sleeps while the screen is off.
 *
 * Deliberately not an AccessibilityService: Google Play restricts those to
 * genuine accessibility tools, and usage events are enough for this job.
 */
class GuardianService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val tracker = ForegroundTracker()
    @Volatile private var screenOn = true
    private var lastQuery = 0L
    private var lastSync = 0L
    private var lastGateAt = 0L
    private var lastGatePkg: String? = null
    private var lastNotificationKey = ""

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            screenOn = intent.action != Intent.ACTION_SCREEN_OFF
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannels()
        goForeground(buildStatus(choicky.store.current()))
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        screenOn = (getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive
        val now = System.currentTimeMillis()
        tracker.feed(choicky.reader.events(now - 60 * 60_000L, now))
        lastQuery = now
        scope.launch { loop() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastNotificationKey = ""
        updateStatus(choicky.store.current())
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        runCatching { unregisterReceiver(screenReceiver) }
        super.onDestroy()
    }

    private suspend fun loop() {
        while (scope.isActive) {
            try {
                tick()
            } catch (t: Throwable) {
                Log.w(TAG, "tick failed", t)
            }
            delay(if (screenOn) POLL_MS else IDLE_MS)
        }
    }

    private suspend fun tick() {
        val app = choicky
        val now = System.currentTimeMillis()
        if (!Permissions.hasUsageAccess(this)) {
            stopSelf()
            return
        }
        if (now - lastSync >= SYNC_MS) {
            lastSync = now
            app.sync(now)
            updateStatus(app.store.current())
        }

        val focus = app.store.current().focus
        if (focus != null && now >= focus.endsAt) {
            val outcome = app.store.commit { GameEngine.finishFocus(it, Clock(now), abandoned = false) }
            notifyVictory(outcome.events)
            updateStatus(app.store.current())
        }

        if (!screenOn) return
        tracker.feed(app.reader.events(lastQuery - OVERLAP_MS, now))
        lastQuery = now

        val state = app.store.current()
        val fg = tracker.current ?: return
        if (fg == packageName || fg !in state.hollowApps) return
        if (GameEngine.isAllowed(state, fg, now)) return
        if (GateActivity.isShowing) return
        if (fg == lastGatePkg && now - lastGateAt < REGATE_MS) return
        if (!Permissions.canDrawOverlays(this)) return
        lastGatePkg = fg
        lastGateAt = now
        GateActivity.launch(this, fg)
    }

    // ---------------------------------------------------------- notifications

    private fun goForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(STATUS_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(STATUS_ID, notification)
        }
    }

    private fun createChannels() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_STATUS, "Guardian status", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Focus timer and today's Hollow time"
                setShowBadge(false)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_VICTORY, "Victories", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "When a focus round ends"
            },
        )
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun buildStatus(state: GameState): Notification {
        val b = NotificationCompat.Builder(this, CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_stat_choicky)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openAppIntent())
            .setCategory(NotificationCompat.CATEGORY_STATUS)
        val focus = state.focus
        if (focus != null) {
            b.setContentTitle("Dojo · ${focus.bossName}")
                .setContentText("Hollow apps sealed. Put the phone down.")
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setWhen(focus.endsAt)
                .setShowWhen(true)
        } else {
            val t = state.today
            b.setContentTitle("Guardian on · Lv ${state.level} · ${state.ki} Ki")
                .setContentText("Hollow ${formatMinutes(t.hollowMinutes)} / ${formatMinutes(state.settings.hollowBudgetMinutes)} · Screen ${formatMinutes(t.screenMinutes)}")
                .setShowWhen(false)
        }
        return b.build()
    }

    private fun updateStatus(state: GameState) {
        val key = "${state.focus?.endsAt}|${state.level}|${state.ki}|${state.today.hollowMinutes}|${state.today.screenMinutes}"
        if (key == lastNotificationKey) return
        lastNotificationKey = key
        runCatching { getSystemService(NotificationManager::class.java).notify(STATUS_ID, buildStatus(state)) }
    }

    private fun notifyVictory(events: List<GameEvent>) {
        val boss = events.filterIsInstance<GameEvent.BossDefeated>().firstOrNull() ?: return
        val xp = events.filterIsInstance<GameEvent.Gain>().sumOf { it.xp }
        val n = NotificationCompat.Builder(this, CHANNEL_VICTORY)
            .setSmallIcon(R.drawable.ic_stat_choicky)
            .setContentTitle("Victory! ${boss.bossName} defeated")
            .setContentText("+$xp XP. Take a real break: stand up, water, look far away.")
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()
        runCatching { getSystemService(NotificationManager::class.java).notify(VICTORY_ID, n) }
    }

    companion object {
        private const val TAG = "Guardian"
        private const val CHANNEL_STATUS = "guardian_status"
        private const val CHANNEL_VICTORY = "victories"
        private const val STATUS_ID = 7
        private const val VICTORY_ID = 8
        private const val POLL_MS = 900L
        private const val IDLE_MS = 5_000L
        private const val SYNC_MS = 30_000L
        private const val OVERLAP_MS = 2_000L
        private const val REGATE_MS = 2_500L

        /** Starts (or pokes) the Guardian. Safe to call repeatedly; never throws. */
        fun start(context: Context) {
            if (!Permissions.hasUsageAccess(context)) return
            runCatching { ContextCompat.startForegroundService(context, Intent(context, GuardianService::class.java)) }
                .onFailure { Log.w(TAG, "Could not start Guardian", it) }
        }
    }
}
