package com.pepperwood.sitesurvey.domain.wifi

enum class Band(val wire: String) {
    GHZ_2_4("2.4"),
    GHZ_5("5"),
    GHZ_6("6"),
    UNKNOWN("unknown"),
}

enum class ChannelWidth {
    MHZ_20,
    MHZ_40,
    MHZ_80,
    MHZ_160,
    MHZ_80_PLUS_80,
    MHZ_320,
    UNKNOWN,
}

val ChannelWidth.mhz: Int
    get() = when (this) {
        ChannelWidth.MHZ_20 -> 20
        ChannelWidth.MHZ_40 -> 40
        ChannelWidth.MHZ_80 -> 80
        ChannelWidth.MHZ_160 -> 160
        // 80+80 occupies two 80 MHz segments. Record the total as 160.
        ChannelWidth.MHZ_80_PLUS_80 -> 160
        ChannelWidth.MHZ_320 -> 320
        ChannelWidth.UNKNOWN -> 0
    }

fun bandOfMhz(freqMhz: Int): Band = when (freqMhz) {
    in 2400..2500 -> Band.GHZ_2_4
    in 4900..5899 -> Band.GHZ_5
    in 5925..7125 -> Band.GHZ_6
    else -> Band.UNKNOWN
}

fun bandLabel(band: String): String = when (band) {
    "2.4" -> "2.4 GHz"
    "5" -> "5 GHz"
    "6" -> "6 GHz"
    else -> "Unknown band"
}

/**
 * IEEE channel number for a center frequency, or null when the frequency is not
 * on a standard 2.4 / 5 / 6 GHz raster.
 */
fun channelOfMhz(freqMhz: Int): Int? = when {
    freqMhz == 2484 -> 14
    freqMhz in 2412..2472 && (freqMhz - 2412) % 5 == 0 -> (freqMhz - 2407) / 5
    freqMhz in 5160..5885 && (freqMhz - 5000) % 5 == 0 -> (freqMhz - 5000) / 5
    freqMhz in 5955..7115 && (freqMhz - 5950) % 5 == 0 -> (freqMhz - 5950) / 5
    else -> null
}

private val BSSID = Regex("^[0-9a-f]{2}(:[0-9a-f]{2}){5}$")

fun isBssid(value: String): Boolean = BSSID.matches(value.lowercase())

/** Lower-case MAC, or null when the platform redacted it or the text is not a MAC. */
fun normalizeBssid(raw: String?): String? {
    val value = raw?.trim()?.lowercase() ?: return null
    if (!BSSID.matches(value)) return null
    if (value == "02:00:00:00:00:00" || value == "00:00:00:00:00:00") return null
    return value
}

fun cleanSsid(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    var value = raw.trim()
    if (value.length >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
        value = value.substring(1, value.length - 1)
    }
    if (value.isBlank()) return null
    if (value.equals("<unknown ssid>", ignoreCase = true)) return null
    if (value == "<hidden>" || value == "0x") return null
    return value
}

/**
 * Foreground apps are limited to about four scans every two minutes while
 * Developer options > Wi-Fi scan throttling is on. Thirty seconds stays inside
 * that quota. With throttling off, eight seconds is a walking pace.
 * A null reading means the platform would not say, so pace slowly.
 */
object ScanPacing {
    const val THROTTLED_INTERVAL_MS = 30_000L
    const val UNTHROTTLED_INTERVAL_MS = 8_000L
    const val RESULT_TIMEOUT_MS = 12_000L

    fun intervalMs(throttleEnabled: Boolean?): Long =
        if (throttleEnabled == false) UNTHROTTLED_INTERVAL_MS else THROTTLED_INTERVAL_MS
}

enum class SignalBand { STRONG, FAIR, DEAD }

object SignalScale {
    const val STRONG_DBM = -60
    const val DEFAULT_DEAD_ZONE_DBM = -75

    /** Readings below [deadZoneDbm] are the dead zone. The threshold itself is still fair. */
    fun bandOf(rssiDbm: Int, deadZoneDbm: Int = DEFAULT_DEAD_ZONE_DBM): SignalBand = when {
        rssiDbm >= STRONG_DBM -> SignalBand.STRONG
        rssiDbm >= deadZoneDbm -> SignalBand.FAIR
        else -> SignalBand.DEAD
    }
}
