package com.choicky.app.service

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.choicky.app.MainActivity
import com.choicky.app.R
import com.choicky.core.social.Chore
import com.choicky.core.social.PlanReminders
import com.choicky.core.social.PlanSummary
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * Reminders for the plans you're going to, as alarms on the phone: the evening before and two
 * hours before (see [PlanReminders] for exactly when). They're kept in step with your plans
 * each time those load (joining sets them, leaving or a cancellation clears them), remembered
 * so they can be put back after a reboot or a force stop, and they need no server to go off.
 */
object PlanAlarms {
    const val ACTION_REMIND = "com.choicky.app.action.PLAN_REMINDER"
    private const val PREFS = "plan_alarms"
    private const val KEY = "plans"
    private const val CHANNEL = Alerts.PLANS
    private const val TAG = "PlanAlarms"
    /** Alarms are inexact; how late "All good?" may still be asked. */
    private const val LATE_MS = 6 * 60 * 60 * 1000L

    /** [minutes] when it's a chore, which is over soon after it starts and reminded about differently. */
    private data class Planned(val id: String, val title: String, val startMillis: Long, val place: String, val minutes: Int = 0) {
        val chore: Boolean get() = minutes > 0

        /** After this there's nothing left to say about it. */
        val doneMillis: Long get() = if (chore) startMillis + minutes * 60_000L + PlanReminders.CHORE_ASK.toMillis() else startMillis
    }

    /** Sets reminders for [plans] and [chores] (yours: hosting or going) and clears them for any that's gone. */
    fun sync(context: Context, plans: List<PlanSummary>, chores: List<Chore>) {
        val now = System.currentTimeMillis()
        val keep = plans.filter { !it.cancelled && (it.joined || it.isHost) }.mapNotNull { p ->
            val start = runCatching { Instant.parse(p.startsAt).toEpochMilli() }.getOrNull() ?: return@mapNotNull null
            if (start <= now) null else Planned(p.id, p.title, start, p.venue ?: p.area)
        } + chores.filter { !it.cancelled && it.going > 1 && !it.answered && it.venue != null }.mapNotNull { c ->
            val start = runCatching { Instant.parse(c.startsAt).toEpochMilli() }.getOrNull() ?: return@mapNotNull null
            Planned(c.id, c.kind.label, start, c.venue ?: c.area, c.minutes).takeIf { it.doneMillis > now }
        }
        val gone = load(context).map { it.id }.toSet() - keep.map { it.id }.toSet()
        gone.forEach { cancel(context, it) }
        keep.forEach { schedule(context, it, now) }
        save(context, keep)
    }

    /** After a reboot or a force stop, which clear every alarm: sets them again from what was saved. */
    fun restore(context: Context) {
        val now = System.currentTimeMillis()
        val keep = load(context).filter { it.doneMillis > now }
        keep.forEach { schedule(context, it, now) }
        save(context, keep)
    }

    private fun schedule(context: Context, p: Planned, now: Long) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val start = Instant.ofEpochMilli(p.startMillis)
        val due = if (p.chore) PlanReminders.forChore(start, p.minutes, Instant.ofEpochMilli(now)) else PlanReminders.at(start, Instant.ofEpochMilli(now), ZoneId.systemDefault())
        for (kind in PlanReminders.Kind.entries) {
            val at = due.firstOrNull { it.kind == kind }?.at
            if (at == null) {
                pending(context, p.id, kind, null, PendingIntent.FLAG_NO_CREATE)?.let { alarms.cancel(it); it.cancel() }
                continue
            }
            val intent = pending(context, p.id, kind, p, PendingIntent.FLAG_UPDATE_CURRENT) ?: continue
            // Inexact is fine for a reminder, and needs no exact-alarm permission.
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), intent)
        }
    }

    private fun cancel(context: Context, id: String) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        for (kind in PlanReminders.Kind.entries) {
            pending(context, id, kind, null, PendingIntent.FLAG_NO_CREATE)?.let { alarms.cancel(it); it.cancel() }
        }
    }

    /** One per plan and kind: the data URI makes each distinct. */
    private fun pending(context: Context, id: String, kind: PlanReminders.Kind, p: Planned?, flags: Int): PendingIntent? {
        val intent = Intent(context, PlanReminderReceiver::class.java)
            .setAction(ACTION_REMIND)
            .setData(Uri.parse("choicky://reminder/$id/${kind.name}"))
        if (p != null) {
            intent.putExtra("id", p.id).putExtra("title", p.title).putExtra("start", p.startMillis)
                .putExtra("place", p.place).putExtra("kind", kind.name)
        }
        return PendingIntent.getBroadcast(context, 0, intent, flags or PendingIntent.FLAG_IMMUTABLE)
    }

    internal fun post(context: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        val title = intent.getStringExtra("title") ?: return
        val place = intent.getStringExtra("place").orEmpty()
        val start = intent.getLongExtra("start", 0L).takeIf { it > 0 } ?: return
        val kind = runCatching { PlanReminders.Kind.valueOf(intent.getStringExtra("kind").orEmpty()) }.getOrNull() ?: return
        // Left or cancelled since it was set, or already over: nothing to say.
        val p = load(context).firstOrNull { it.id == id } ?: return
        if ((if (kind == PlanReminders.Kind.CHORE_AFTER) p.doneMillis + LATE_MS else start) <= System.currentTimeMillis()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        channel(context)
        val time = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH).format(Instant.ofEpochMilli(start).atZone(ZoneId.systemDefault()))
            .replace("AM", "am").replace("PM", "pm")
        val (heading, body) = when (kind) {
            PlanReminders.Kind.EVENING_BEFORE -> "Tomorrow: $title" to "$time at $place. Tap for directions and who's going."
            PlanReminders.Kind.SOON -> "$title in 2 hours" to "$time at $place."
            PlanReminders.Kind.CHORE_SOON -> "$title in 15 minutes" to "$time at $place."
            PlanReminders.Kind.CHORE_AFTER -> "All good?" to "Say how it went. If anything felt off, tell us and we'll look at it."
        }
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(Intent.ACTION_VIEW, Uri.parse(if (p.chore) "choicky://chore/$id" else "choicky://plan/$id"), context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_choicky)
            .setContentTitle(heading)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify("plan:$id", kind.ordinal, notification)
        } catch (e: SecurityException) {
            Log.w(TAG, "notify refused", e)
        }
    }

    /** The same "Plans" channel as a plan being cancelled (see [Alerts.channels]). */
    private fun channel(context: Context) = Alerts.channels(context)

    private fun load(context: Context): List<Planned> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return emptyList()
        return runCatching {
            val a = JSONArray(raw)
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                Planned(o.getString("id"), o.getString("title"), o.getLong("start"), o.optString("place"), o.optInt("minutes"))
            }
        }.getOrDefault(emptyList())
    }

    private fun save(context: Context, plans: List<Planned>) {
        val a = JSONArray()
        plans.forEach { a.put(JSONObject().put("id", it.id).put("title", it.title).put("start", it.startMillis).put("place", it.place).put("minutes", it.minutes)) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, a.toString()).apply()
    }
}

/** A plan reminder going off. */
class PlanReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == PlanAlarms.ACTION_REMIND) PlanAlarms.post(context.applicationContext, intent)
    }
}
