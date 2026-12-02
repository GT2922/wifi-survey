package com.pepperwood.sitesurvey.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.pepperwood.sitesurvey.domain.model.ScanFix

class LocationReader(context: Context) {
    private val app = context.applicationContext
    private val manager = app.getSystemService(LocationManager::class.java)
    @Volatile
    private var latest: Location? = null
    private var listening = false
    private val listener = LocationListener { location -> latest = location }

    fun servicesEnabled(): Boolean = manager?.isLocationEnabled == true

    @SuppressLint("MissingPermission")
    fun start() {
        val lm = manager ?: return
        if (listening) return
        if (!hasFine()) return
        val providers = buildList {
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
        }
        for (provider in providers) {
            val enabled = runCatching { lm.isProviderEnabled(provider) }.getOrDefault(false)
            if (!enabled) continue
            runCatching {
                lm.requestLocationUpdates(provider, 2_000L, 0f, listener, Looper.getMainLooper())
            }
        }
        latest = providers.mapNotNull { provider ->
            runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        }.maxByOrNull { it.time }
        listening = true
    }

    fun stop() {
        val lm = manager ?: return
        runCatching { lm.removeUpdates(listener) }
        listening = false
    }

    fun fix(nowElapsedMs: Long = SystemClock.elapsedRealtime()): ScanFix? {
        val location = latest ?: return null
        val fixElapsedMs = if (Build.VERSION.SDK_INT >= 33) {
            location.elapsedRealtimeMillis
        } else {
            location.elapsedRealtimeNanos / 1_000_000L
        }
        val ageMs = nowElapsedMs - fixElapsedMs
        if (ageMs > MAX_AGE_MS) return null
        return ScanFix(
            lat = location.latitude,
            lon = location.longitude,
            posSigmaM = if (location.hasAccuracy()) location.accuracy.toDouble() else null,
            posSource = location.provider?.lowercase() ?: "gps",
        )
    }

    private fun hasFine(): Boolean =
        ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private companion object {
        const val MAX_AGE_MS = 120_000L
    }
}
