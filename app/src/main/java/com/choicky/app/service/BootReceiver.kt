package com.choicky.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.choicky.app.choicky

/** Brings the Guardian back after a reboot or an app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                if (context.choicky.store.current().onboarded) GuardianService.start(context)
            }
        }
    }
}
