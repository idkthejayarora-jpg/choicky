package com.choicky.app.platform

import android.content.Context
import com.choicky.core.Nudge
import com.choicky.core.NudgeLog

/** The screen-time nudge's settings and today's count, in app-private preferences. */
class NudgePrefs(context: Context) {
    private val prefs = context.getSharedPreferences("nudge", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean("enabled", false)
        set(value) = prefs.edit().putBoolean("enabled", value).apply()

    var limit: Int
        get() = prefs.getInt("limit", Nudge.DEFAULT_LIMIT)
        set(value) = prefs.edit().putInt("limit", value).apply()

    /** Catalogue apps the person chose not to count. */
    var excluded: Set<String>
        get() = prefs.getStringSet("excluded", emptySet())!!.toSet()
        set(value) = prefs.edit().putStringSet("excluded", value).apply()

    var log: NudgeLog
        get() = NudgeLog(prefs.getString("log_date", "")!!, prefs.getInt("log_sent", 0))
        set(value) = prefs.edit().putString("log_date", value.date).putInt("log_sent", value.sent).apply()

    /** Whether the notification permission has been asked for once, so a second tap goes to Settings. */
    var askedNotifications: Boolean
        get() = prefs.getBoolean("asked_notifications", false)
        set(value) = prefs.edit().putBoolean("asked_notifications", value).apply()

    /**
     * The next plan the person hosts or joined, as (title, ISO start), so the
     * nudge can name it without a network call. Written by the app while it runs.
     */
    var nextPlan: Pair<String, String>?
        get() {
            val title = prefs.getString("plan_title", null) ?: return null
            val at = prefs.getString("plan_at", null) ?: return null
            return title to at
        }
        set(value) {
            prefs.edit().apply {
                if (value == null) remove("plan_title").remove("plan_at") else putString("plan_title", value.first).putString("plan_at", value.second)
            }.apply()
        }
}
