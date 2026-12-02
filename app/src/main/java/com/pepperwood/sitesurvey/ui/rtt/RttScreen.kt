package com.pepperwood.sitesurvey.ui.rtt

import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.net.wifi.ScanResult
import android.net.wifi.rtt.WifiRttManager
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pepperwood.sitesurvey.SurveyApplication
import com.pepperwood.sitesurvey.data.db.RttMeasurementEntity
import com.pepperwood.sitesurvey.data.rtt.RttAttempt
import com.pepperwood.sitesurvey.data.rtt.RttRanger
import com.pepperwood.sitesurvey.data.wifi.ScanCycle
import com.pepperwood.sitesurvey.data.wifi.WifiScanClient
import com.pepperwood.sitesurvey.domain.position.RttCalibration
import com.pepperwood.sitesurvey.domain.rtt.RttSample
import com.pepperwood.sitesurvey.domain.rtt.summarizeRtt
import com.pepperwood.sitesurvey.domain.wifi.normalizeBssid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

data class Peer(
    val bssid: String,
    val ssid: String?,
    val apName: String?,
    val rssi: Int,
    val mc: Boolean,
    val scan: ScanResult,
    val apZ: Double?,
)

@Composable
fun RttScreen(contentPadding: PaddingValues) {
    val context = LocalContext.current
    val app = context.applicationContext as SurveyApplication
    val vm: RttViewModel = viewModel(factory = RttViewModel.factory(app))
    val peers by vm.peers.collectAsState()
    val rows by vm.rows.collectAsState()
    val busy by vm.busy.collectAsState()
    val status by vm.status.collectAsState()
    var repeats by remember { mutableIntStateOf(8) }
    var phoneHeight by remember {
        mutableStateOf(String.format(java.util.Locale.US, "%.1f", app.container.settings.phoneHeightM))
    }
    var horizontal by remember { mutableStateOf("0") }
    val hardware = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_RTT) }
    val available = remember {
        runCatching { context.getSystemService(WifiRttManager::class.java)?.isAvailable == true }.getOrDefault(false)
    }
    val stats = summarizeRtt(rows.map { it.toSample() })

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(contentPadding).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("RTT lab", style = MaterialTheme.typography.titleLarge)
        Text(if (hardware) "Wi-Fi RTT hardware is present." else "This phone reports no Wi-Fi RTT hardware.")
        Text(if (available) "Ranging is available now." else "Ranging is not available. Wi-Fi may be off.")
        Text("Prior is range_true = 1.0 × measured − 2.4 m. Two gated captures at different distances refit a and b. Truth is the 3D slant (AP z and phone height, default 0.8 m seated). Bursts with fewer than 4 successes or SD above 1 m are dropped.")
        status?.let { Text(it) }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = vm::scanAndSelect, enabled = !busy) { Text("Scan") }
            Button(onClick = { vm.range(repeats, oneSided = false) }, enabled = !busy) { Text("Range 802.11mc") }
        }
        if (Build.VERSION.SDK_INT >= 31) {
            Button(onClick = { vm.range(repeats, oneSided = true) }, enabled = !busy) { Text("One-sided range") }
        }
        Text("Repeats: $repeats. One-sided RTT does not remove the AP turnaround, so the distance can read hundreds of metres high.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { if (repeats > 1) repeats -= 1 }) { Text("−") }
            Button(onClick = { if (repeats < 30) repeats += 1 }) { Text("+") }
        }
        Text("${peers.count { it.mc }} of ${peers.size} BSSIDs advertise 802.11mc and are ranged.")
        peers.forEach { peer ->
            Text(
                "${peer.apName ?: peer.ssid ?: "hidden"}  ${peer.bssid}  ${peer.rssi} dBm" +
                    if (peer.mc) "  802.11mc" else "  no 802.11mc",
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        stats.forEach { stat ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stat.bssid, fontFamily = FontFamily.Monospace)
                    Text("${stat.successes}/${stat.attempts} succeeded (${(stat.successRate * 100).toInt()}%)")
                    stat.meanDistanceMm?.let { Text("Mean ${String.format(Locale.US, "%.2f m", it / 1000.0)}") }
                    stat.sampleStdDevMm?.let { Text("SD ${String.format(Locale.US, "%.2f m", it / 1000.0)}") }
                    stat.lastRssiDbm?.let { Text("RSSI $it dBm") }
                    Text("Last ${stat.lastStatus}")
                }
            }
        }
        OutlinedTextField(
            phoneHeight,
            {
                phoneHeight = it
                it.toDoubleOrNull()?.let { metres -> app.container.settings.setPhoneHeight(metres) }
            },
            label = { Text("Phone height (m)") },
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
        )
        OutlinedTextField(horizontal, { horizontal = it }, label = { Text("Horizontal distance to AP (m)") }, modifier = Modifier.fillMaxWidth())
        Button(
            onClick = {
                vm.saveCapture(
                    phoneHeight.toDoubleOrNull() ?: RttCalibration.DEFAULT_PHONE_HEIGHT_M,
                    horizontal.toDoubleOrNull() ?: 0.0,
                )
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Save calibration capture") }
    }
}

class RttViewModel(app: SurveyApplication) : ViewModel() {
    private val repository = app.container.repository
    private val session = app.container.session
    private val scanner = WifiScanClient(app)
    private val ranger = RttRanger(app)
    private val lab = UUID.randomUUID().toString()
    private val knownZ = MutableStateFlow<Map<String, Double>>(emptyMap())
    val peers = MutableStateFlow<List<Peer>>(emptyList())
    val busy = MutableStateFlow(false)
    val status = MutableStateFlow<String?>(null)
    val rows = repository.observeRttSession(lab).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            repository.observeAps().collect { aps ->
                val map = mutableMapOf<String, Double>()
                aps.forEach { ap ->
                    listOfNotNull(ap.bssid1, ap.bssid2, ap.bssid3).forEach { raw ->
                        normalizeBssid(raw)?.let { map[it] = ap.zM }
                    }
                }
                knownZ.value = map
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun scanAndSelect() {
        viewModelScope.launch {
            busy.value = true
            when (val cycle = scanner.scan()) {
                is ScanCycle.Fresh -> {
                    val aps = repository.knownAps()
                    peers.value = cycle.readings.map { captured ->
                        val raw = captured.raw
                        val ap = aps.firstOrNull { raw.bssid in it.bssids }
                        Peer(raw.bssid, raw.ssid, ap?.name, raw.rssiDbm, raw.is80211mcResponder, captured.platform, ap?.zM)
                    }.sortedByDescending { it.mc }
                    status.value = "Scan found ${peers.value.size} BSSIDs, ${peers.value.count { it.mc }} with 802.11mc."
                }
                ScanCycle.Rejected -> status.value = "Scan was rejected."
                ScanCycle.Timeout -> status.value = "Scan timed out."
            }
            busy.value = false
        }
    }

    fun range(repeats: Int, oneSided: Boolean) {
        viewModelScope.launch {
            val chosen = peers.value.filter { if (oneSided) true else it.mc }
            if (chosen.isEmpty()) {
                status.value = "Nothing to range. Scan first."
                return@launch
            }
            busy.value = true
            val names = chosen.associate { it.bssid to it.apName }
            val count = repeats.coerceIn(1, 30)
            repeat(count) { index ->
                status.value = "Pass ${index + 1} of $count"
                val fresh = when (val cycle = scanner.scan()) {
                    is ScanCycle.Fresh -> cycle.readings
                    else -> emptyList()
                }
                val wanted = chosen.map { it.bssid }.toSet()
                val scans = fresh.filter { it.raw.bssid in wanted }.map { it.platform }
                val present = scans.mapNotNull { normalizeBssid(it.BSSID) }.toSet()
                val attempts = buildList {
                    addAll((wanted - present).map { bssid ->
                        RttAttempt(bssid, false, null, null, null, 0, 0, oneSided, "NOT_IN_SCAN", false, names[bssid])
                    })
                    if (scans.isNotEmpty()) {
                        addAll(ranger.range(scans, oneSided).map { attempt -> attempt.copy(apName = names[attempt.bssid]) })
                    }
                }
                repository.insertRtt(session.state.value.runId, lab, attempts)
            }
            busy.value = false
            status.value = "Ranging finished."
        }
    }

    fun saveCapture(phoneHeightM: Double, horizontalM: Double) {
        viewModelScope.launch {
            val latest = rows.value.lastOrNull {
                it.success && it.supports80211mc && !it.oneSided && it.distanceMm != null
            }
            if (latest == null) {
                status.value = "No successful two-sided 802.11mc range to calibrate."
                return@launch
            }
            val z = knownZ.value[latest.bssid] ?: latest.apName?.let { 2.4 } ?: 2.4
            val truth = RttCalibration.trueSlantFromHorizontal(horizontalM, z, phoneHeightM)
            val sd = (latest.distanceStdDevMm ?: Int.MAX_VALUE) / 1000.0
            val fitted = repository.recordRttCapture(
                bssid = latest.bssid,
                apName = latest.apName,
                measuredM = latest.distanceMm!! / 1000.0,
                trueSlantM = truth,
                stdDevM = sd,
                successes = latest.numSuccessful,
                phoneHeightM = phoneHeightM,
            )
            status.value = if (fitted == null) {
                "Capture rejected: need at least 4 successes and SD ≤ 1 m. Slant would have been ${"%.2f".format(truth)} m."
            } else if (fitted.fromPrior) {
                "Stored against slant ${"%.2f".format(truth)} m. Still the prior a=1, b=-2.4. A second distance fits a and b."
            } else {
                "Fit range_true = ${"%.3f".format(fitted.a)} × measured + ${"%.2f".format(fitted.bM)} m."
            }
        }
    }

    override fun onCleared() {
        scanner.close()
        ranger.close()
        super.onCleared()
    }

    companion object {
        fun factory(app: SurveyApplication) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = RttViewModel(app) as T
        }
    }
}

private fun RttMeasurementEntity.toSample() = RttSample(
    bssid = bssid,
    success = success,
    distanceMm = distanceMm,
    stdDevMm = distanceStdDevMm,
    rssiDbm = rssiDbm,
    oneSided = oneSided,
    status = status,
)
