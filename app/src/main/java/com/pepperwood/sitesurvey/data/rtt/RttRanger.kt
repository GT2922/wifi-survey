package com.pepperwood.sitesurvey.data.rtt

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.ScanResult
import android.net.wifi.rtt.RangingRequest
import android.net.wifi.rtt.RangingResult
import android.net.wifi.rtt.RangingResultCallback
import android.net.wifi.rtt.WifiRttManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.pepperwood.sitesurvey.domain.wifi.normalizeBssid
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.Closeable
import java.util.concurrent.Executors
import kotlin.coroutines.resume

class RttRanger(context: Context) : Closeable {
    private val app = context.applicationContext
    private val rtt = app.getSystemService(WifiRttManager::class.java)
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "wifi-rtt").apply { isDaemon = true }
    }

    fun hardwarePresent(): Boolean =
        app.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_RTT)

    fun managerPresent(): Boolean = rtt != null

    fun available(): Boolean = try {
        rtt?.isAvailable == true
    } catch (_: RuntimeException) {
        false
    }

    @SuppressLint("MissingPermission")
    suspend fun range(scans: List<ScanResult>, oneSided: Boolean): List<RttAttempt> {
        if (scans.isEmpty()) return emptyList()
        val manager = rtt ?: return scans.map { failed(it, "RTT_UNSUPPORTED", oneSided) }
        if (!canRange()) return scans.map { failed(it, "PERMISSION_MISSING", oneSided) }
        if (oneSided && Build.VERSION.SDK_INT < 31) {
            return scans.map { failed(it, "ONE_SIDED_UNSUPPORTED", oneSided) }
        }
        val maxPeers = RangingRequest.getMaxPeers().coerceAtLeast(1)
        val out = mutableListOf<RttAttempt>()
        for (chunk in scans.chunked(maxPeers)) {
            val once = withTimeoutOrNull(20_000) { rangeChunk(manager, chunk, oneSided) }
            out += once ?: chunk.map { failed(it, "TIMEOUT", oneSided) }
        }
        return out
    }

    @SuppressLint("MissingPermission")
    private suspend fun rangeChunk(
        manager: WifiRttManager,
        scans: List<ScanResult>,
        oneSided: Boolean,
    ): List<RttAttempt> {
        val builder = RangingRequest.Builder()
        val accepted = mutableListOf<ScanResult>()
        val rejected = mutableListOf<RttAttempt>()
        for (scan in scans) {
            try {
                if (oneSided) {
                    if (Build.VERSION.SDK_INT >= 31) {
                        builder.addNon80211mcCapableAccessPoint(scan)
                    } else {
                        rejected += failed(scan, "ONE_SIDED_UNSUPPORTED", true)
                        continue
                    }
                } else {
                    builder.addAccessPoint(scan)
                }
                accepted += scan
            } catch (_: IllegalArgumentException) {
                rejected += failed(scan, "BUILDER_REJECTED", oneSided)
            }
        }
        if (accepted.isEmpty()) return rejected
        val request = try {
            builder.build()
        } catch (_: IllegalArgumentException) {
            return rejected + accepted.map { failed(it, "BUILDER_REJECTED", oneSided) }
        }
        val ranged = suspendCancellableCoroutine { continuation ->
            val callback = object : RangingResultCallback() {
                override fun onRangingFailure(code: Int) {
                    if (!continuation.isActive) return
                    continuation.resume(accepted.map { failed(it, "RANGING_FAILURE_$code", oneSided) })
                }

                override fun onRangingResults(results: MutableList<RangingResult>) {
                    if (!continuation.isActive) return
                    continuation.resume(mapResults(accepted, results, oneSided))
                }
            }
            try {
                manager.startRanging(request, executor, callback)
            } catch (_: SecurityException) {
                if (continuation.isActive) {
                    continuation.resume(accepted.map { failed(it, "PERMISSION_MISSING", oneSided) })
                }
            }
        }
        return rejected + ranged
    }

    private fun mapResults(
        requested: List<ScanResult>,
        results: List<RangingResult>,
        oneSided: Boolean,
    ): List<RttAttempt> {
        val byBssid = results.associateBy { result ->
            normalizeBssid(result.macAddress?.toString()) ?: result.macAddress?.toString()?.lowercase().orEmpty()
        }
        return requested.map { scan ->
            val bssid = normalizeBssid(scan.BSSID) ?: scan.BSSID?.lowercase().orEmpty()
            val result = byBssid[bssid]
            if (result == null) {
                failed(scan, "MISSING_RESULT", oneSided)
            } else {
                val success = result.status == RangingResult.STATUS_SUCCESS
                RttAttempt(
                    bssid = bssid,
                    success = success,
                    distanceMm = if (success) runCatching { result.distanceMm }.getOrNull() else null,
                    distanceStdDevMm = if (success) runCatching { result.distanceStdDevMm }.getOrNull() else null,
                    rssiDbm = if (success) runCatching { result.rssi }.getOrNull() else null,
                    numAttempted = runCatching { result.numAttemptedMeasurements }.getOrDefault(0),
                    numSuccessful = runCatching { result.numSuccessfulMeasurements }.getOrDefault(0),
                    oneSided = oneSided,
                    status = statusLabel(result.status),
                    supports80211mc = scan.is80211mcResponder,
                    apName = null,
                )
            }
        }
    }

    private fun failed(scan: ScanResult, status: String, oneSided: Boolean) = RttAttempt(
        bssid = normalizeBssid(scan.BSSID) ?: scan.BSSID?.lowercase().orEmpty(),
        success = false,
        distanceMm = null,
        distanceStdDevMm = null,
        rssiDbm = null,
        numAttempted = 0,
        numSuccessful = 0,
        oneSided = oneSided,
        status = status,
        supports80211mc = scan.is80211mcResponder,
        apName = null,
    )

    private fun statusLabel(status: Int): String = when (status) {
        RangingResult.STATUS_SUCCESS -> "SUCCESS"
        RangingResult.STATUS_FAIL -> "FAIL"
        RangingResult.STATUS_RESPONDER_DOES_NOT_SUPPORT_IEEE80211MC -> "NO_80211MC"
        else -> "STATUS_$status"
    }

    private fun canRange(): Boolean {
        val fine = ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!fine) return false
        if (Build.VERSION.SDK_INT >= 33) {
            val nearby = ContextCompat.checkSelfPermission(app, Manifest.permission.NEARBY_WIFI_DEVICES) ==
                PackageManager.PERMISSION_GRANTED
            if (!nearby) return false
        }
        return true
    }

    override fun close() {
        executor.shutdownNow()
    }
}
