package com.pepperwood.sitesurvey.domain.model

import com.pepperwood.sitesurvey.domain.wifi.ChannelWidth
import com.pepperwood.sitesurvey.domain.wifi.bandLabel
import com.pepperwood.sitesurvey.domain.wifi.bandOfMhz
import com.pepperwood.sitesurvey.domain.wifi.channelOfMhz
import com.pepperwood.sitesurvey.domain.wifi.cleanSsid
import com.pepperwood.sitesurvey.domain.wifi.mhz
import com.pepperwood.sitesurvey.domain.wifi.normalizeBssid

data class KnownAp(
    val name: String,
    val bssids: Set<String>,
    val aliasBssids: Set<String> = emptySet(),
    val active: Boolean,
    val sortOrder: Int,
    val zM: Double,
    val mount: String,
)

data class RawScanReading(
    val bssid: String,
    val ssid: String?,
    val frequencyMhz: Int,
    val channelWidth: ChannelWidth,
    val rssiDbm: Int,
    val capabilities: String?,
    val radioTimestampUs: Long,
    val is80211mcResponder: Boolean,
    val is80211azNtbResponder: Boolean,
    val centerFreq0Mhz: Int?,
    val centerFreq1Mhz: Int?,
)

data class LinkSnapshot(
    val bssid: String?,
    val ssid: String?,
    val rxMbps: Int?,
    val txMbps: Int?,
    val frequencyMhz: Int?,
) {
    fun negotiatedMbps(): Int? = listOfNotNull(rxMbps, txMbps).filter { it > 0 }.maxOrNull()

    companion object {
        val NONE = LinkSnapshot(null, null, null, null, null)
    }
}

data class SurveyReading(
    val bssid: String,
    val apName: String?,
    val ssid: String?,
    val band: String,
    val freqMhz: Int,
    val channel: Int?,
    val widthMhz: Int?,
    val rssiDbm: Int,
    val noiseDbm: Int?,
    val linkMbps: Int?,
    val connected: Boolean,
    val is80211mcResponder: Boolean,
    val is80211azNtbResponder: Boolean,
    val capabilities: String?,
    val centerFreq0Mhz: Int?,
    val centerFreq1Mhz: Int?,
    val radioTimestampUs: Long,
    val inRegistry: Boolean,
    val viaAlias: Boolean = false,
    val rttMm: Int? = null,
    val rttSigmaMm: Int? = null,
    val tputMbps: Double? = null,
    val pingMs: Double? = null,
)

data class ScanFix(
    val lat: Double?,
    val lon: Double?,
    val posSigmaM: Double?,
    val posSource: String?,
)

data class ScanBundle(
    val runId: Long,
    val timestampEpochMs: Long,
    val fix: ScanFix?,
    val connectedBssid: String?,
    val linkMbps: Int?,
    val rxLinkMbps: Int?,
    val txLinkMbps: Int?,
    val connectedSsid: String?,
    val connectedFreqMhz: Int?,
    val readings: List<SurveyReading>,
)

data class LatestScan(
    val timestampEpochMs: Long?,
    val connectedBssid: String?,
    val linkMbps: Int?,
    val connectedSsid: String?,
    val lat: Double?,
    val lon: Double?,
    val posSigmaM: Double?,
    val posSource: String?,
    val readings: List<SurveyReading>,
) {
    companion object {
        fun empty() = LatestScan(null, null, null, null, null, null, null, null, emptyList())
    }
}

data class DisplayGroup(
    val title: String,
    val apName: String?,
    val inRegistry: Boolean,
    val active: Boolean,
    val zM: Double?,
    val mount: String?,
    val rows: List<SurveyReading>,
)

fun parseReadings(
    raws: List<RawScanReading>,
    aps: List<KnownAp>,
    link: LinkSnapshot,
): List<SurveyReading> {
    val strongest = raws.mapNotNull { raw ->
        val bssid = normalizeBssid(raw.bssid) ?: return@mapNotNull null
        raw.copy(bssid = bssid, ssid = cleanSsid(raw.ssid))
    }.groupBy { it.bssid }.map { (_, group) ->
        group.maxWith(
            compareBy<RawScanReading> { it.rssiDbm }
                .thenBy { if (it.is80211mcResponder) 1 else 0 },
        )
    }
    val linked = normalizeBssid(link.bssid)
    val mbps = link.negotiatedMbps()
    return strongest.map { raw ->
        val ap = aps.firstOrNull { raw.bssid in it.bssids }
        val connected = linked != null && linked == raw.bssid
        val viaAlias = ap != null && raw.bssid in ap.aliasBssids
        val width = raw.channelWidth.mhz.takeIf { it > 0 }
        SurveyReading(
            bssid = raw.bssid,
            apName = ap?.name,
            ssid = raw.ssid,
            band = bandOfMhz(raw.frequencyMhz).wire,
            freqMhz = raw.frequencyMhz,
            channel = channelOfMhz(raw.frequencyMhz),
            widthMhz = width,
            rssiDbm = raw.rssiDbm,
            noiseDbm = null,
            linkMbps = if (connected) mbps else null,
            connected = connected,
            is80211mcResponder = raw.is80211mcResponder,
            is80211azNtbResponder = raw.is80211azNtbResponder,
            capabilities = raw.capabilities,
            centerFreq0Mhz = raw.centerFreq0Mhz,
            centerFreq1Mhz = raw.centerFreq1Mhz,
            radioTimestampUs = raw.radioTimestampUs,
            inRegistry = ap != null,
            viaAlias = viaAlias,
        )
    }
}

fun groupReadings(readings: List<SurveyReading>, registry: List<KnownAp>): List<DisplayGroup> {
    val order = registry.sortedBy { it.sortOrder }
    val knownNames = order.map { it.name }.toSet()
    val byName = readings.filter { it.apName != null }.groupBy { it.apName }
    val registered = order.map { ap ->
        DisplayGroup(
            title = ap.name,
            apName = ap.name,
            inRegistry = true,
            active = ap.active,
            zM = ap.zM,
            mount = ap.mount,
            rows = sortRows(byName[ap.name].orEmpty()),
        )
    }
    val stray = readings
        .filter { it.apName != null && it.apName !in knownNames }
        .groupBy { it.apName }
        .map { (name, rows) ->
            DisplayGroup(
                title = name!!,
                apName = name,
                inRegistry = true,
                active = true,
                zM = null,
                mount = null,
                rows = sortRows(rows),
            )
        }
        .sortedBy { it.title }
    val otherRows = sortRows(readings.filter { it.apName == null })
    val other = if (otherRows.isEmpty()) {
        emptyList()
    } else {
        listOf(
            DisplayGroup(
                title = "Other networks",
                apName = null,
                inRegistry = false,
                active = true,
                zM = null,
                mount = null,
                rows = otherRows,
            ),
        )
    }
    return registered + stray + other
}

private val bandRank = mapOf("2.4" to 0, "5" to 1, "6" to 2)

private fun sortRows(rows: List<SurveyReading>): List<SurveyReading> =
    rows.sortedWith(compareBy<SurveyReading> { bandRank[it.band] ?: 9 }.thenByDescending { it.rssiDbm })

fun mountLabel(mount: String?): String = when (mount?.lowercase()) {
    "ceiling" -> "Ceiling"
    "wall" -> "Wall"
    null, "" -> ""
    else -> mount.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
}

fun readingSubtitle(row: SurveyReading): String {
    val channel = row.channel?.let { "ch $it" } ?: "ch n/a"
    val width = row.widthMhz?.let { "$it MHz" } ?: "width n/a"
    return "${bandLabel(row.band)} · $channel · $width · Noise n/a"
}
