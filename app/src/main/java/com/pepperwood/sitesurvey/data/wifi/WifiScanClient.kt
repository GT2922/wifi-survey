package com.pepperwood.sitesurvey.data.wifi

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.pepperwood.sitesurvey.domain.model.RawScanReading
import com.pepperwood.sitesurvey.domain.wifi.ChannelWidth
import com.pepperwood.sitesurvey.domain.wifi.ScanPacing
import com.pepperwood.sitesurvey.domain.wifi.cleanSsid
import com.pepperwood.sitesurvey.domain.wifi.normalizeBssid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.Closeable
import java.util.concurrent.Executors

sealed interface ScanCycle {
    data class Fresh(val readings: List<CapturedReading>) : ScanCycle
    data object Rejected : ScanCycle
    data object Timeout : ScanCycle
}

data class CapturedReading(
    val raw: RawScanReading,
    val platform: ScanResult,
)

class WifiScanClient(context: Context) : Closeable {
    private val app = context.applicationContext
    private val wifi = app.getSystemService(WifiManager::class.java)
    private val signals = Channel<Unit>(capacity = Channel.CONFLATED)
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "wifi-scan-callback").apply { isDaemon = true }
    }
    private val callback = object : WifiManager.ScanResultsCallback() {
        override fun onScanResultsAvailable() {
            signals.trySend(Unit)
        }
    }
    private var registered = false

    fun throttleEnabled(): Boolean? {
        val manager = wifi ?: return null
        return try {
            manager.isScanThrottleEnabled
        } catch (_: RuntimeException) {
            null
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun scan(): ScanCycle = withContext(Dispatchers.Main) {
        val manager = wifi ?: return@withContext ScanCycle.Rejected
        if (!hasScanPermission()) return@withContext ScanCycle.Rejected
        ensureRegistered(manager)
        while (signals.tryReceive().isSuccess) {
            // Drop a callback that belongs to an earlier scan.
        }
        val afterBootUs = SystemClock.elapsedRealtime() * 1_000L
        val accepted = try {
            // startScan is the supported active-scan call for a foreground survey.
            @Suppress("DEPRECATION")
            manager.startScan()
        } catch (_: SecurityException) {
            false
        }
        if (!accepted) return@withContext ScanCycle.Rejected
        val fresh = awaitFresh(manager, afterBootUs, ScanPacing.RESULT_TIMEOUT_MS)
            ?: return@withContext ScanCycle.Timeout
        ScanCycle.Fresh(fresh)
    }

    private suspend fun awaitFresh(
        manager: WifiManager,
        afterBootUs: Long,
        timeoutMs: Long,
    ): List<CapturedReading>? {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (true) {
            val remaining = deadline - SystemClock.elapsedRealtime()
            if (remaining <= 0) return null
            if (withTimeoutOrNull(remaining) { signals.receive() } == null) return null
            val captured = readResults(manager)
            val fresh = captured.filter { it.raw.radioTimestampUs >= afterBootUs - 3_000_000L }
            if (fresh.isNotEmpty()) return fresh
            if (captured.isEmpty()) return emptyList()
        }
    }

    @SuppressLint("MissingPermission")
    private fun readResults(manager: WifiManager): List<CapturedReading> {
        if (!hasScanPermission()) return emptyList()
        val results = try {
            manager.scanResults
        } catch (_: SecurityException) {
            return emptyList()
        }
        return results.mapNotNull { scan ->
            val raw = mapScan(scan) ?: return@mapNotNull null
            CapturedReading(raw, scan)
        }
    }

    private fun ensureRegistered(manager: WifiManager) {
        if (registered) return
        manager.registerScanResultsCallback(executor, callback)
        registered = true
    }

    private fun hasScanPermission(): Boolean {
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
        val manager = wifi
        if (registered && manager != null) {
            runCatching { manager.unregisterScanResultsCallback(callback) }
            registered = false
        }
        executor.shutdownNow()
        signals.close()
    }
}

fun mapScan(scan: ScanResult): RawScanReading? {
    val bssid = normalizeBssid(scan.BSSID) ?: return null
    val ssid = if (Build.VERSION.SDK_INT >= 33) {
        cleanSsid(scan.wifiSsid?.toString())
    } else {
        @Suppress("DEPRECATION")
        cleanSsid(scan.SSID)
    }
    return RawScanReading(
        bssid = bssid,
        ssid = ssid,
        frequencyMhz = scan.frequency,
        channelWidth = widthOf(scan.channelWidth),
        rssiDbm = scan.level,
        capabilities = scan.capabilities,
        radioTimestampUs = scan.timestamp,
        is80211mcResponder = scan.is80211mcResponder,
        is80211azNtbResponder = if (Build.VERSION.SDK_INT >= 35) scan.is80211azNtbResponder else false,
        centerFreq0Mhz = scan.centerFreq0.takeIf { it > 0 },
        centerFreq1Mhz = scan.centerFreq1.takeIf { it > 0 },
    )
}

private fun widthOf(value: Int): ChannelWidth = when (value) {
    ScanResult.CHANNEL_WIDTH_20MHZ -> ChannelWidth.MHZ_20
    ScanResult.CHANNEL_WIDTH_40MHZ -> ChannelWidth.MHZ_40
    ScanResult.CHANNEL_WIDTH_80MHZ -> ChannelWidth.MHZ_80
    ScanResult.CHANNEL_WIDTH_160MHZ -> ChannelWidth.MHZ_160
    ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> ChannelWidth.MHZ_80_PLUS_80
    // CHANNEL_WIDTH_320MHZ is 5. Compare the literal so older devices never
    // look up a field that their framework jar does not have.
    5 -> ChannelWidth.MHZ_320
    else -> ChannelWidth.UNKNOWN
}
