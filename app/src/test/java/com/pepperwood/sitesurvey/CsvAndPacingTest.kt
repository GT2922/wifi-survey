package com.pepperwood.sitesurvey

import com.pepperwood.sitesurvey.domain.export.CsvExporter
import com.pepperwood.sitesurvey.domain.export.CsvResult
import com.pepperwood.sitesurvey.domain.export.CsvRow
import com.pepperwood.sitesurvey.domain.export.CsvScanPosition
import com.pepperwood.sitesurvey.domain.export.assembleRows
import com.pepperwood.sitesurvey.domain.registry.validateApDraft
import com.pepperwood.sitesurvey.domain.registry.ApDraft
import com.pepperwood.sitesurvey.domain.wifi.ScanPacing
import com.pepperwood.sitesurvey.domain.wifi.SignalBand
import com.pepperwood.sitesurvey.domain.wifi.SignalScale
import com.pepperwood.sitesurvey.domain.wifi.normalizeBssid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvAndPacingTest {
    @Test
    fun csv_headerAndNulls() {
        assertEquals(
            "run_id,ts_iso,lat,lon,x_m,y_m,pos_sigma_m,pos_source,bssid,ap_name,ssid,band,freq_mhz,channel,width_mhz,rssi_dbm,noise_dbm,link_mbps,connected,rtt_mm,rtt_sigma_mm,tput_mbps,ping_ms",
            CsvExporter.HEADER,
        )
        val row = CsvRow(
            runId = 7,
            timestampEpochMs = 1_700_000_000_000L,
            lat = null,
            lon = null,
            xM = null,
            yM = null,
            posSigmaM = null,
            posSource = null,
            bssid = "60:32:b1:37:0f:bb",
            apName = "MDRAP1",
            ssid = "Pepperwood, 5G",
            band = "5",
            freqMhz = 5180,
            channel = 36,
            widthMhz = 40,
            rssiDbm = -62,
            noiseDbm = null,
            linkMbps = null,
            connected = false,
            rttMm = null,
            rttSigmaMm = null,
            tputMbps = null,
            pingMs = null,
        )
        val text = CsvExporter.format(listOf(row))
        val line = text.lines()[1]
        assertTrue(line.startsWith("7,2023-11-14T22:13:20Z,"))
        assertTrue(line.contains("\"Pepperwood, 5G\""))
        assertTrue(line.contains(",5,5180,36,40,-62,,,"))
        assertTrue(line.endsWith(",false,,,,") || line.contains(",false,,,"))
    }

    @Test
    fun assemble_usesScanPositionAndSorts() {
        val rows = assembleRows(
            scans = listOf(CsvScanPosition(3, -33.6, 151.0, null, null, 8.0, "gps")),
            results = listOf(
                result(scanId = 3, bssid = "bb:00:00:00:00:02", ts = 20),
                result(scanId = 3, bssid = "aa:00:00:00:00:01", ts = 20),
                result(scanId = 9, bssid = "cc:00:00:00:00:03", ts = 10),
            ),
        )
        assertEquals(listOf("cc:00:00:00:00:03", "aa:00:00:00:00:01", "bb:00:00:00:00:02"), rows.map { it.bssid })
        assertEquals(-33.6, rows[1].lat!!, 0.0)
        assertNull(rows[0].lat)
    }

    @Test
    fun pacing_andSignalBands() {
        assertEquals(8_000L, ScanPacing.intervalMs(false))
        assertEquals(30_000L, ScanPacing.intervalMs(true))
        assertEquals(30_000L, ScanPacing.intervalMs(null))
        assertEquals(SignalBand.STRONG, SignalScale.bandOf(-60))
        assertEquals(SignalBand.FAIR, SignalScale.bandOf(-75))
        assertEquals(SignalBand.DEAD, SignalScale.bandOf(-76))
    }

    @Test
    fun locallyAdministeredOutdoorBssid_isKept() {
        assertEquals("f6:a7:31:50:17:b6", normalizeBssid("F6:A7:31:50:17:B6"))
        assertNull(normalizeBssid("02:00:00:00:00:00"))
    }

    @Test
    fun heightValidation_acceptsSeededValues() {
        val draft = draft(z = "1.7")
        assertTrue(validateApDraft(draft, emptySet()).isEmpty())
        assertTrue(validateApDraft(draft.copy(zM = "2.4"), emptySet()).isEmpty())
        assertTrue(validateApDraft(draft.copy(zM = "-1"), emptySet()).any { it.contains("Height") })
    }

    private fun draft(z: String) = ApDraft(
        id = 0,
        name = "MDROAP1",
        model = "EAP610-Outdoor",
        bssid1 = "f6:a7:31:50:17:b6",
        bssid2 = "f6:a7:31:50:17:b7",
        bssid3 = "",
        aliasBssids = "",
        zM = z,
        xM = "",
        yM = "",
        mount = "wall",
        positionConfirmed = true,
        xyApproximate = true,
        notes = "",
        active = true,
        sortOrder = 4,
    )

    private fun result(scanId: Long, bssid: String, ts: Long) = CsvResult(
        runId = 1,
        scanId = scanId,
        timestampEpochMs = ts,
        bssid = bssid,
        apName = null,
        ssid = null,
        band = "5",
        freqMhz = 5180,
        channel = 36,
        widthMhz = 80,
        rssiDbm = -70,
        noiseDbm = null,
        linkMbps = null,
        connected = false,
        rttMm = null,
        rttSigmaMm = null,
        tputMbps = null,
        pingMs = null,
    )
}
