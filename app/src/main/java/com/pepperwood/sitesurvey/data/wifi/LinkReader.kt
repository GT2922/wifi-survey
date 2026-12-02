package com.pepperwood.sitesurvey.data.wifi

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import androidx.core.content.ContextCompat
import com.pepperwood.sitesurvey.domain.model.LinkSnapshot
import com.pepperwood.sitesurvey.domain.wifi.cleanSsid

class LinkReader(context: Context) {
    private val app = context.applicationContext
    private val connectivity = app.getSystemService(ConnectivityManager::class.java)

    fun snapshot(): LinkSnapshot {
        val fine = ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!fine) return LinkSnapshot.NONE
        val network = connectivity.activeNetwork ?: return LinkSnapshot.NONE
        val caps = connectivity.getNetworkCapabilities(network) ?: return LinkSnapshot.NONE
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return LinkSnapshot.NONE
        val info = caps.transportInfo as? WifiInfo ?: return LinkSnapshot.NONE
        return LinkSnapshot(
            bssid = info.bssid,
            ssid = cleanSsid(info.ssid),
            rxMbps = info.rxLinkSpeedMbps.takeIf { it > 0 },
            txMbps = info.txLinkSpeedMbps.takeIf { it > 0 },
            frequencyMhz = info.frequency.takeIf { it > 0 },
        )
    }
}
