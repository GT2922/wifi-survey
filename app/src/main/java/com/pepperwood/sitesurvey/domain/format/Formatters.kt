package com.pepperwood.sitesurvey.domain.format

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

fun defaultRunName(nowEpochMs: Long, zone: ZoneId): String {
    val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(zone)
    return "Survey " + formatter.format(Instant.ofEpochMilli(nowEpochMs))
}

fun formatFix(lat: Double?, lon: Double?, sigmaM: Double?, source: String?): String? {
    if (lat == null || lon == null) return null
    val coords = String.format(Locale.US, "%.5f, %.5f", lat, lon)
    val accuracy = sigmaM?.let { " ± " + String.format(Locale.US, "%.0f m", it) }.orEmpty()
    val provider = source?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
    return coords + accuracy + provider
}

fun formatAge(nowEpochMs: Long, thenEpochMs: Long): String {
    val seconds = ((nowEpochMs - thenEpochMs) / 1000).coerceAtLeast(0)
    return when {
        seconds < 5 -> "just now"
        seconds < 60 -> "${seconds}s ago"
        seconds < 3600 -> "${seconds / 60}m ago"
        else -> "${seconds / 3600}h ago"
    }
}

fun formatMetresFromMm(mm: Int): String = String.format(Locale.US, "%.2f m", mm / 1000.0)
