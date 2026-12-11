package com.choicky.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlin.concurrent.thread

/** Runs the nudge check when its alarm fires, and puts it and the plan reminders back after a reboot or an update. */
class NudgeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        when (intent.action) {
            Nudger.ACTION_CHECK -> {
                // Reading usage events takes a moment; keep it off the main thread.
                val pending = goAsync()
                thread(name = "nudge-check") {
                    try {
                        Nudger.check(app)
                    } finally {
                        pending.finish()
                    }
                }
            }
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                Nudger.schedule(app)
                PlanAlarms.restore(app)
            }
        }
    }
}
