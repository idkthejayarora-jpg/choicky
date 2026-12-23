package com.choicky.app.service

import android.content.Context
import android.util.Log
import com.choicky.app.BuildConfig
import com.choicky.app.choicky
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * Push, so news arrives when it happens: a fifteen-minute wait is over before a fifteen-minute
 * check notices it. What Google carries is a knock with nothing in it. The phone then asks
 * Choicky's server what happened ([UpdatesWorker]) and words it itself.
 *
 * On in builds given a Firebase project (FCM_* at build time). Without one, or on a phone with
 * no Google services, everything still arrives by the check.
 */
object Push {
    private const val TAG = "Push"
    private val configured = listOf(BuildConfig.FCM_PROJECT_ID, BuildConfig.FCM_APP_ID, BuildConfig.FCM_API_KEY, BuildConfig.FCM_SENDER_ID).all { it.isNotEmpty() }

    /** Sets Firebase up from the build's values: no google-services.json in a public repository. */
    fun start(context: Context) {
        if (!configured) return
        try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(
                    context,
                    FirebaseOptions.Builder()
                        .setProjectId(BuildConfig.FCM_PROJECT_ID)
                        .setApplicationId(BuildConfig.FCM_APP_ID)
                        .setApiKey(BuildConfig.FCM_API_KEY)
                        .setGcmSenderId(BuildConfig.FCM_SENDER_ID)
                        .build(),
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "push is off", e)
        }
    }

    /** Tells the server where to knock, once someone is signed in. */
    fun register(context: Context) {
        if (!configured || FirebaseApp.getApps(context).isEmpty()) return
        FirebaseMessaging.getInstance().token
            .addOnSuccessListener { context.choicky.social.pushAddress(it) }
            .addOnFailureListener { Log.w(TAG, "no push address", it) }
    }
}

class PushService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        // On screen, it's shown there; otherwise the check runs now and posts what it finds.
        if (AppVisibility.foreground) choicky.social.refresh() else UpdatesWorker.now(applicationContext)
    }

    override fun onNewToken(token: String) {
        // Only while the app is running: otherwise the next launch registers it.
        if (AppVisibility.foreground) choicky.social.pushAddress(token)
    }
}
