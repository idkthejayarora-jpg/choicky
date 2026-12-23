package com.choicky.app.platform

import android.app.Activity
import android.content.Context
import com.choicky.app.ui.UpdateState

/**
 * Google Play updates the copies it installs, and doesn't allow an app to update itself any
 * other way. So this build has no updater, and none of its code or permissions: only the same
 * shape as the website copy's (src/site), doing nothing.
 */
@Suppress("UNUSED_PARAMETER")
class Updater(context: Context, repo: String, private val currentBuild: Int, private val versionName: String, getPage: String) {
    val state: UpdateState = UpdateState.None
    val version: String get() = "$versionName (build $currentBuild)"

    fun check(manual: Boolean) = Unit
    fun dismiss() = Unit
    fun start(activity: Activity) = Unit
    fun resume(activity: Activity) = Unit
}
