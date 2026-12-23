package com.choicky.app.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.choicky.app.BuildConfig
import com.choicky.app.MainActivity
import com.choicky.app.R
import com.choicky.app.net.SocialApi
import com.choicky.app.net.SocialException
import com.choicky.app.platform.AndroidSocialPrefs
import com.choicky.core.social.ChoreNewsKind
import com.choicky.core.social.Commutes
import com.choicky.core.social.Hobbies
import com.choicky.core.social.PlanChangeKind
import com.choicky.core.social.Updates
import com.choicky.core.social.Worlds
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Whether Choicky is on screen: nothing is posted then, because you can see it there. */
object AppVisibility {
    @Volatile var foreground: Boolean = false
}

/**
 * Tells you what happened while Choicky was closed: a new match, messages, a plan of yours
 * cancelled or that you were removed from. A check every 15 minutes or so while there's a
 * network (Android spaces it out further to save battery). Likes are saved up for one note a day
 * at most, so nobody is pulled back for each one; everything that does notify is about meeting
 * someone. When Google knocks ([PushService]) the same check runs at once.
 */
class UpdatesWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (AppVisibility.foreground) return Result.success()
        val prefs = AndroidSocialPrefs(applicationContext)
        val token = prefs.token ?: return Result.success()
        val url = (prefs.serverUrl ?: BuildConfig.SOCIAL_API_URL).trim().trimEnd('/')
        if (url.isEmpty()) return Result.success()
        val seen = AlertPrefs(applicationContext)
        val since = seen.since ?: Instant.now().minus(Duration.ofMinutes(15)).toString()
        val updates = try {
            withContext(Dispatchers.IO) { SocialApi(url, token).updates(since) }
        } catch (e: SocialException) {
            // Signed out elsewhere, or the account is gone: nothing to tell. Anything else: try later.
            return if (e.status == 401 || e.status == 404) Result.success() else Result.retry()
        } catch (e: Exception) {
            Log.w("UpdatesWorker", "check failed", e)
            return Result.retry()
        }
        // Opened while asking: it's all on screen now.
        if (AppVisibility.foreground) return Result.success()
        Alerts.post(applicationContext, updates, seen)
        seen.since = updates.now
        return Result.success()
    }

    companion object {
        private const val WORK = "updates"

        private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun schedule(context: Context) {
            val work = PeriodicWorkRequestBuilder<UpdatesWorker>(15, TimeUnit.MINUTES).setConstraints(online).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, work)
        }

        fun stop(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK)
            AlertPrefs(context).clear()
        }

        /**
         * Now: there's news. Expedited on Android 12 and later, so a sleeping phone does it too; if
         * that's used up, soon. Before 12, expedited work has to show a notification of its own
         * while it runs, and the knock has already woken the phone, so ordinary work does.
         */
        fun now(context: Context) {
            val work = OneTimeWorkRequestBuilder<UpdatesWorker>().setConstraints(online)
                .apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST) }
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("$WORK-push", ExistingWorkPolicy.APPEND_OR_REPLACE, work)
        }

        /** Debug builds: one check [delaySeconds] from now, for the emulator test. */
        fun runSoon(context: Context, delaySeconds: Long) {
            val work = OneTimeWorkRequestBuilder<UpdatesWorker>().setInitialDelay(delaySeconds, TimeUnit.SECONDS).setConstraints(online).build()
            WorkManager.getInstance(context).enqueueUniqueWork("$WORK-now", ExistingWorkPolicy.REPLACE, work)
        }
    }
}

/** What's been told: up to when, and likes saved up for the daily note. */
class AlertPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("alerts", Context.MODE_PRIVATE)

    /** Everything up to this instant has been told, or was seen in the app. */
    var since: String?
        get() = prefs.getString("since", null)
        set(v) = prefs.edit().putString("since", v).apply()

    var likes: Int
        get() = prefs.getInt("likes", 0)
        set(v) = prefs.edit().putInt("likes", v).apply()

    var likesToldAt: Long
        get() = prefs.getLong("likes_told", 0L)
        set(v) = prefs.edit().putLong("likes_told", v).apply()

    fun clear() = prefs.edit().clear().apply()
}

object Alerts {
    private const val TAG = "Alerts"
    const val MATCHES = "matches"
    const val MESSAGES = "messages"
    const val PLANS = "plans"
    const val LIKES = "likes"
    const val CHORES = "chores"

    fun post(context: Context, u: Updates, seen: AlertPrefs) {
        if (!allowed(context)) return
        channels(context)
        u.matches.forEach { m ->
            notify(context, "match:${m.matchId}", MATCHES, "It's a match with ${m.name}", "Say hi, or ask them to a plan.", "choicky://chat/${m.matchId}")
        }
        u.messages.forEach { m ->
            val title = if (m.count > 1) "${m.name} · ${m.count} messages" else m.name
            notify(context, "chat:${m.matchId}", MESSAGES, title, m.last, "choicky://chat/${m.matchId}")
        }
        u.plans.forEach { p ->
            val (title, body) = when (p.kind) {
                PlanChangeKind.CANCELLED -> "${p.title} is cancelled" to "The host called it off. There are more plans this week."
                PlanChangeKind.REMOVED -> "You're no longer on ${p.title}" to "The host changed the group. There are more plans this week."
            }
            // Removed from it, there's nothing to open: the plan isn't there for them any more.
            notify(context, "plan:${p.planId}:change", PLANS, title, body, if (p.kind == PlanChangeKind.REMOVED) null else "choicky://plan/${p.planId}")
        }
        u.planMessages.forEach { m ->
            val body = if (m.count > 1) "${m.from}: ${m.last} (${m.count} new)" else "${m.from}: ${m.last}"
            val title = if (m.chore) m.title.substringAfter(' ').replaceFirstChar { it.uppercase() } else m.title
            notify(context, "group:${m.planId}", MESSAGES, title, body, if (m.chore) "choicky://chorechat/${m.planId}" else "choicky://group/${m.planId}")
        }
        // The two moments a spark is for: someone has posted the plan, or there are enough of you to.
        u.sparked.forEach { s ->
            val hobby = Hobbies[s.hobby]?.name?.lowercase() ?: "a plan"
            notify(context, "spark:${s.hobby}", PLANS, "Someone's hosting $hobby", "${s.title}. You said you're in: there's a place for you.", "choicky://plan/${s.planId}")
        }
        u.ready.forEach { h ->
            val hobby = Hobbies[h]?.name ?: return@forEach
            notify(context, "spark:$h", PLANS, "$hobby has enough people", "You're one of them. Pick a time and place, and it's a plan.", null, plans = true)
        }
        u.chores.forEach { c ->
            val what = c.kind.label.lowercase()
            val (title, body) = when (c.what) {
                ChoreNewsKind.ASKED -> "${c.who} wants to come along" to "To your $what. See who they are, then say yes or no."
                ChoreNewsKind.ACCEPTED -> "${c.who} said yes" to "You're in. The place is on the slip."
                ChoreNewsKind.CANCELLED -> "${c.who}'s $what is off" to "They took it down. See what else is up."
                ChoreNewsKind.LEFT -> "${c.who} can't make it" to "Your $what has a place again."
            }
            notify(context, "chore:${c.id}:${c.what}:${c.who}", CHORES, title, body, if (c.what == ChoreNewsKind.CANCELLED) "choicky://chores/board" else "choicky://chore/${c.id}")
        }
        u.commutes.forEach { c ->
            val line = Worlds.line(c.line) ?: return@forEach
            val at = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH).format(Commutes.time(c.slot)).lowercase()
            notify(context, "train:${c.line}:${c.towards}:${c.slot}", CHORES, "Three of you take the same train", "${line.name}, about $at. Someone could suggest riding it together.", "choicky://chores/trains")
        }
        // Likes: one note a day at most, in the daytime, however many came in.
        seen.likes += u.likes
        val now = System.currentTimeMillis()
        val hour = LocalTime.now().hour
        if (seen.likes > 0 && now - seen.likesToldAt > Duration.ofHours(20).toMillis() && hour in 10..21) {
            val n = seen.likes
            val title = if (n == 1) "Someone liked you" else "$n people liked you"
            notify(context, "likes", LIKES, title, "They're near the top of Discover for you.", null)
            seen.likes = 0
            seen.likesToldAt = now
        }
    }

    private fun allowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun notify(context: Context, tag: String, channel: String, title: String, body: String, link: String?, plans: Boolean = false) {
        val target = if (link != null) {
            Intent(Intent.ACTION_VIEW, Uri.parse(link), context, MainActivity::class.java)
        } else {
            Intent(context, MainActivity::class.java).putExtra(Nudger.EXTRA_OPEN_PLANS, plans)
        }
        val intent = target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val open = PendingIntent.getActivity(context, tag.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_choicky)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(if (channel == MESSAGES) NotificationCompat.CATEGORY_MESSAGE else NotificationCompat.CATEGORY_SOCIAL)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(tag, 0, n)
        } catch (e: SecurityException) {
            Log.w(TAG, "notify refused", e)
        }
    }

    /** The channels people can turn off one by one in system settings. */
    fun channels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        listOf(
            NotificationChannel(MATCHES, "New matches", NotificationManager.IMPORTANCE_HIGH).apply { description = "When someone you liked likes you back" },
            NotificationChannel(MESSAGES, "Messages", NotificationManager.IMPORTANCE_HIGH).apply { description = "From your matches, and the group chats of your plans" },
            NotificationChannel(PLANS, "Plans", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Reminders for plans you're going to, changes to them, and when something you're in for gets going" },
            NotificationChannel(CHORES, "Chores", NotificationManager.IMPORTANCE_HIGH).apply { description = "Someone asks to come along, says yes, or can't make it" },
            NotificationChannel(LIKES, "Likes, once a day", NotificationManager.IMPORTANCE_LOW).apply { description = "How many people liked you, at most once a day" },
        ).forEach(nm::createNotificationChannel)
    }
}
