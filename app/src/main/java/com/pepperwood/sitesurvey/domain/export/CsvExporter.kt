package com.pepperwood.sitesurvey.domain.export

import java.time.Instant
import java.util.Locale

data class CsvScanPosition(
    val id: Long,
    val lat: Double?,
    val lon: Double?,
    val xM: Double?,
    val yM: Double?,
    val posSigmaM: Double?,
    val posSource: String?,
)

data class CsvResult(
    val runId: Long,
    val scanId: Long,
    val timestampEpochMs: Long,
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
    val rttMm: Int?,
    val rttSigmaMm: Int?,
    val tputMbps: Double?,
    val pingMs: Double?,
)

data class CsvRow(
    val runId: Long,
    val timestampEpochMs: Long,
    val lat: Double?,
    val lon: Double?,
    val xM: Double?,
    val yM: Double?,
    val posSigmaM: Double?,
    val posSource: String?,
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
    val rttMm: Int?,
    val rttSigmaMm: Int?,
    val tputMbps: Double?,
    val pingMs: Double?,
)

object CsvExporter {
    const val HEADER =
        "run_id,ts_iso,lat,lon,x_m,y_m,pos_sigma_m,pos_source,bssid,ap_name,ssid,band,freq_mhz,channel,width_mhz,rssi_dbm,noise_dbm,link_mbps,connected,rtt_mm,rtt_sigma_mm,tput_mbps,ping_ms"

    fun format(rows: List<CsvRow>): String {
        val body = rows.joinToString("\n") { encode(it) }
        return if (body.isEmpty()) {
            HEADER + "\n"
        } else {
            HEADER + "\n" + body + "\n"
        }
    }

    private fun encode(row: CsvRow): String = listOf(
        row.runId.toString(),
        isoTimestamp(row.timestampEpochMs),
        decimal(row.lat),
        decimal(row.lon),
        decimal(row.xM),
        decimal(row.yM),
        decimal(row.posSigmaM),
        row.posSource,
        row.bssid,
        row.apName,
        row.ssid,
        row.band,
        row.freqMhz.toString(),
        row.channel?.toString(),
        row.widthMhz?.toString(),
        row.rssiDbm.toString(),
        row.noiseDbm?.toString(),
        row.linkMbps?.toString(),
        if (row.connected) "true" else "false",
        row.rttMm?.toString(),
        row.rttSigmaMm?.toString(),
        decimal(row.tputMbps),
        decimal(row.pingMs),
    ).joinToString(",") { cell(it) }
}

fun assembleRows(scans: List<CsvScanPosition>, results: List<CsvResult>): List<CsvRow> {
    val byId = scans.associateBy { it.id }
    return results.map { result ->
        val scan = byId[result.scanId]
        CsvRow(
            runId = result.runId,
            timestampEpochMs = result.timestampEpochMs,
            lat = scan?.lat,
            lon = scan?.lon,
            xM = scan?.xM,
            yM = scan?.yM,
            posSigmaM = scan?.posSigmaM,
            posSource = scan?.posSource,
            bssid = result.bssid,
            apName = result.apName,
            ssid = result.ssid,
            band = result.band,
            freqMhz = result.freqMhz,
            channel = result.channel,
            widthMhz = result.widthMhz,
            rssiDbm = result.rssiDbm,
            noiseDbm = result.noiseDbm,
            linkMbps = result.linkMbps,
            connected = result.connected,
            rttMm = result.rttMm,
            rttSigmaMm = result.rttSigmaMm,
            tputMbps = result.tputMbps,
            pingMs = result.pingMs,
        )
    }.sortedWith(compareBy({ it.timestampEpochMs }, { it.bssid }))
}

fun isoTimestamp(epochMs: Long): String = Instant.ofEpochMilli(epochMs).toString()

fun decimal(value: Double?): String {
    if (value == null || !value.isFinite()) return ""
    return String.format(Locale.US, "%.6f", value).trimEnd('0').trimEnd('.')
}

fun cell(value: String?): String {
    if (value.isNullOrEmpty()) return ""
    val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
    if (!needsQuotes) return value
    return "\"" + value.replace("\"", "\"\"") + "\""
}
