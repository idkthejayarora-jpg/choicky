package com.choicky.app.platform

import android.content.Context
import com.choicky.app.net.SocialPrefs

/**
 * The social session token and server override, in app-private preferences.
 * The file is excluded from cloud backup and device transfer (see
 * res/xml/backup_rules.xml), so a restored phone signs in again.
 */
class AndroidSocialPrefs(context: Context) : SocialPrefs {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    override var token: String?
        get() = prefs.getString("token", null)
        set(value) = put("token", value)

    override var serverUrl: String?
        get() = prefs.getString("server", null)
        set(value) = put("server", value)

    override var choresSeen: Boolean
        get() = prefs.getBoolean("chores_seen", false)
        set(value) = prefs.edit().putBoolean("chores_seen", value).apply()

    private fun put(key: String, value: String?) {
        prefs.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
    }

    companion object {
        const val FILE = "social"
    }
}
