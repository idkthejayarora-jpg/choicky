package com.choicky.core

/** A social media app the screen-time nudge can count. */
data class SocialApp(val pkg: String, val name: String)

/**
 * The apps the nudge knows about. A fixed list keeps the permission story
 * simple: Android lets Choicky see exactly these packages (declared in the
 * manifest's <queries>) and nothing else on the phone.
 */
object SocialApps {
    val all: List<SocialApp> = listOf(
        SocialApp("com.instagram.android", "Instagram"),
        SocialApp("com.google.android.youtube", "YouTube"),
        SocialApp("com.facebook.katana", "Facebook"),
        SocialApp("com.facebook.lite", "Facebook Lite"),
        SocialApp("com.snapchat.android", "Snapchat"),
        SocialApp("com.twitter.android", "X"),
        SocialApp("com.instagram.barcelona", "Threads"),
        SocialApp("com.zhiliaoapp.musically", "TikTok"),
        SocialApp("com.ss.android.ugc.trill", "TikTok"),
        SocialApp("com.reddit.frontpage", "Reddit"),
        SocialApp("com.pinterest", "Pinterest"),
        SocialApp("com.linkedin.android", "LinkedIn"),
        SocialApp("in.mohalla.sharechat", "ShareChat"),
        SocialApp("in.mohalla.video", "Moj"),
        SocialApp("com.eterno.shortvideos", "Josh"),
        SocialApp("tv.twitch.android.app", "Twitch"),
        SocialApp("com.discord", "Discord"),
        SocialApp("com.tumblr", "Tumblr"),
        SocialApp("com.bereal.ft", "BeReal"),
        SocialApp("com.ninegag.android.app", "9GAG"),
    )
    private val byPkg = all.associateBy { it.pkg }
    operator fun get(pkg: String): SocialApp? = byPkg[pkg]
}

/** Today's time on the counted apps: minutes per app name (largest first) and the total. */
data class SocialUsage(val byApp: List<Pair<String, Int>>, val totalMinutes: Int)

/** Which nudges have gone out today, so each one is sent once. */
data class NudgeLog(val date: String = "", val sent: Int = 0)

/**
 * A notification when social media passes a daily limit: one at the limit,
 * then one for every further half hour, at most three a day. Nothing is
 * blocked and nothing leaves the phone.
 */
object Nudge {
    const val DEFAULT_LIMIT = 60
    const val REPEAT_EVERY = 30
    const val MAX_PER_DAY = 3
    val LIMITS = listOf(30, 45, 60, 90, 120, 180)

    fun usage(durations: Map<String, Long>, counted: Set<String>): SocialUsage {
        val mine = durations.filterKeys { it in counted && SocialApps[it] != null }
        val byApp = mine.entries
            .groupBy({ SocialApps[it.key]!!.name }, { it.value })
            .map { (name, ms) -> name to (ms.sum() / 60_000L).toInt() }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
        return SocialUsage(byApp, (mine.values.sum() / 60_000L).toInt())
    }

    /** How many nudges [minutes] has earned against [limit]. */
    fun earned(minutes: Int, limit: Int): Int =
        if (limit <= 0 || minutes < limit) 0 else minOf(MAX_PER_DAY, 1 + (minutes - limit) / REPEAT_EVERY)

    /**
     * The log to store, and whether to notify now. A check sends at most one
     * notification even if it jumped past several thresholds, and a new day
     * starts the count again.
     */
    fun check(today: String, minutes: Int, limit: Int, log: NudgeLog): Pair<NudgeLog, Boolean> {
        val sent = if (log.date == today) log.sent else 0
        val due = earned(minutes, limit)
        return if (due > sent) NudgeLog(today, due) to true else NudgeLog(today, sent) to false
    }

    data class Text(val title: String, val body: String)

    /** The notification's words. [nextPlan] is already formatted, like "Thursday bouldering, Thu 10 Dec · 7:00 pm". */
    fun text(usage: SocialUsage, limit: Int, nextPlan: String?): Text {
        val over = usage.totalMinutes - limit
        val lead = if (over < REPEAT_EVERY) "You've reached your ${duration(limit)} limit" else "That's ${duration(over)} past your ${duration(limit)} limit"
        val apps = usage.byApp.take(3).joinToString { "${it.first} ${duration(it.second)}" }
        val plan = if (nextPlan != null) "Your next plan: $nextPlan." else "See what's on near you this week."
        return Text("${duration(usage.totalMinutes)} on social media today", if (apps.isEmpty()) "$lead. $plan" else "$lead: $apps. $plan")
    }

    fun duration(minutes: Int): String = when {
        minutes < 60 -> "${minutes}m"
        minutes % 60 == 0 -> "${minutes / 60}h"
        else -> "${minutes / 60}h ${minutes % 60}m"
    }
}
