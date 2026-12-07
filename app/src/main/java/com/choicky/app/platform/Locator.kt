package com.choicky.app.platform

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import com.choicky.core.social.Geo
import com.choicky.core.social.LocationInput

/**
 * Approximate location from the phone's own location service: no Play
 * services, coarse permission only. Every result is snapped to the ~1 km grid
 * before anything else sees it.
 */
object Locator {
    private const val FRESH_MS = 30 * 60 * 1000L
    private const val TIMEOUT_MS = 12_000L

    fun granted(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** A recent last-known fix if there is one, otherwise one fresh network fix. Calls back on the main thread. */
    @SuppressLint("MissingPermission")
    fun locate(context: Context, onResult: (LocationInput?) -> Unit) {
        if (!granted(context)) return onResult(null)
        val lm = context.getSystemService(LocationManager::class.java) ?: return onResult(null)
        val last = lm.getProviders(true)
            .mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
            .maxByOrNull { it.time }
        if (last != null && System.currentTimeMillis() - last.time < FRESH_MS) return onResult(last.coarse())
        val provider = LocationManager.NETWORK_PROVIDER.takeIf { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
            ?: return onResult(last?.coarse())

        val main = Handler(Looper.getMainLooper())
        var done = false
        fun finish(loc: Location?) {
            if (done) return
            done = true
            onResult((loc ?: last)?.coarse())
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val cancel = CancellationSignal()
            runCatching { lm.getCurrentLocation(provider, cancel, context.mainExecutor) { finish(it) } }
                .onFailure { finish(null) }
            main.postDelayed({ cancel.cancel(); finish(null) }, TIMEOUT_MS)
        } else {
            // Every method spelled out: before Android 11 these weren't default methods.
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    lm.removeUpdates(this)
                    finish(location)
                }

                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                override fun onProviderEnabled(provider: String) = Unit
                override fun onProviderDisabled(provider: String) = Unit
            }
            @Suppress("DEPRECATION")
            runCatching { lm.requestSingleUpdate(provider, listener, Looper.getMainLooper()) }
                .onFailure { finish(null) }
            main.postDelayed({ lm.removeUpdates(listener); finish(null) }, TIMEOUT_MS)
        }
    }

    private fun Location.coarse() = LocationInput(Geo.coarse(latitude), Geo.coarse(longitude))
}
