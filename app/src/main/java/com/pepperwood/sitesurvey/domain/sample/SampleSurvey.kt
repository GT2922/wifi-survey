package com.pepperwood.sitesurvey.domain.sample

import com.pepperwood.sitesurvey.domain.model.LinkSnapshot
import com.pepperwood.sitesurvey.domain.model.RawScanReading
import com.pepperwood.sitesurvey.domain.wifi.ChannelWidth

/**
 * Illustrative scan used by debug builds so the grouped list and CSV path can be
 * checked away from the house. Frequencies here are not a claim about which
 * physical radio on each AP is 2.4 GHz or 5 GHz.
 */
object SampleSurvey {
    fun rawReadings(): List<RawScanReading> = listOf(
        raw("60:32:b1:37:0f:ba", "Pepperwood 2.4G", 2437, ChannelWidth.MHZ_20, -68, mc = false),
        raw("60:32:b1:37:0f:bb", "Pepperwood 5G", 5180, ChannelWidth.MHZ_80, -71, mc = true),
        raw("60:32:b1:37:0f:a6", "Pepperwood 2.4G", 2412, ChannelWidth.MHZ_20, -74, mc = false),
        raw("60:32:b1:37:0f:a7", "Pepperwood 5G", 5745, ChannelWidth.MHZ_80, -80, mc = true),
        raw("60:32:b1:37:0f:ce", "Pepperwood 2.4G", 2462, ChannelWidth.MHZ_20, -54, mc = false),
        raw("60:32:b1:37:0f:cf", "Pepperwood 5G", 5220, ChannelWidth.MHZ_80, -61, mc = true),
        raw("66:32:b1:37:0f:cf", null, 5180, ChannelWidth.MHZ_80, -63, mc = false),
        raw("f6:a7:31:50:17:b6", "Pepperwood 2.4G", 2472, ChannelWidth.MHZ_20, -88, mc = true),
        raw("f6:a7:31:50:17:b7", "Pepperwood 5G", 5765, ChannelWidth.MHZ_80, -91, mc = false),
        raw("12:34:56:78:9a:bc", "Neighbour", 2437, ChannelWidth.MHZ_20, -84, mc = false),
    )

    fun link(): LinkSnapshot = LinkSnapshot(
        bssid = "60:32:b1:37:0f:cf",
        ssid = "Pepperwood 5G",
        rxMbps = 390,
        txMbps = 240,
        frequencyMhz = 5220,
    )

    private fun raw(
        bssid: String,
        ssid: String?,
        freq: Int,
        width: ChannelWidth,
        rssi: Int,
        mc: Boolean,
    ) = RawScanReading(
        bssid = bssid,
        ssid = ssid,
        frequencyMhz = freq,
        channelWidth = width,
        rssiDbm = rssi,
        capabilities = null,
        radioTimestampUs = 0L,
        is80211mcResponder = mc,
        is80211azNtbResponder = false,
        centerFreq0Mhz = null,
        centerFreq1Mhz = null,
    )
}
