package com.pepperwood.sitesurvey.data.env

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.pepperwood.sitesurvey.domain.session.EnvironmentSnapshot
import com.pepperwood.sitesurvey.domain.session.SurveyEnvironment

class AndroidSurveyEnvironment(context: Context) : SurveyEnvironment {
    private val app = context.applicationContext

    override fun snapshot(): EnvironmentSnapshot {
        val wifi = app.getSystemService(WifiManager::class.java)
        val throttle = wifi?.let { manager ->
            runCatching { manager.isScanThrottleEnabled }.getOrNull()
        }
        val locationOn = app.getSystemService(LocationManager::class.java)?.isLocationEnabled == true
        return EnvironmentSnapshot(
            throttleEnabled = throttle,
            locationServicesOn = locationOn,
            missingPermissions = missingSurveyPermissions(app),
        )
    }
}

fun missingSurveyPermissions(context: Context): List<String> {
    val missing = mutableListOf<String>()
    if (!granted(context, Manifest.permission.ACCESS_FINE_LOCATION)) {
        missing += Manifest.permission.ACCESS_FINE_LOCATION
    }
    if (Build.VERSION.SDK_INT >= 33 && !granted(context, Manifest.permission.NEARBY_WIFI_DEVICES)) {
        missing += Manifest.permission.NEARBY_WIFI_DEVICES
    }
    return missing
}

fun granted(context: Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
