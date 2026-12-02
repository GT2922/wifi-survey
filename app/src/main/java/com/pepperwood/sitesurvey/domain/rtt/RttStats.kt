package com.pepperwood.sitesurvey.domain.rtt

import kotlin.math.sqrt

data class RttSample(
    val bssid: String,
    val success: Boolean,
    val distanceMm: Int?,
    val stdDevMm: Int?,
    val rssiDbm: Int?,
    val oneSided: Boolean,
    val status: String,
)

data class RttStat(
    val bssid: String,
    val attempts: Int,
    val successes: Int,
    val failures: Int,
    val oneSidedAttempts: Int,
    val lastDistanceMm: Int?,
    val lastStdDevMm: Int?,
    val meanDistanceMm: Double?,
    val sampleStdDevMm: Double?,
    val lastStatus: String,
    val successRate: Double,
    val lastRssiDbm: Int?,
)

fun summarizeRtt(samples: List<RttSample>): List<RttStat> =
    samples.groupBy { it.bssid }.map { (bssid, rows) ->
        val successes = rows.filter { it.success && it.distanceMm != null }
        val distances = successes.map { it.distanceMm!!.toDouble() }
        val lastSuccess = successes.lastOrNull()
        RttStat(
            bssid = bssid,
            attempts = rows.size,
            successes = rows.count { it.success },
            failures = rows.count { !it.success },
            oneSidedAttempts = rows.count { it.oneSided },
            lastDistanceMm = lastSuccess?.distanceMm,
            lastStdDevMm = lastSuccess?.stdDevMm,
            meanDistanceMm = if (distances.isEmpty()) null else distances.average(),
            sampleStdDevMm = sampleStdDev(distances),
            lastStatus = rows.last().status,
            successRate = if (rows.isEmpty()) 0.0 else rows.count { it.success }.toDouble() / rows.size,
            lastRssiDbm = rows.lastOrNull { it.rssiDbm != null }?.rssiDbm,
        )
    }.sortedBy { it.bssid }

fun sampleStdDev(values: List<Double>): Double? {
    if (values.size < 2) return null
    val mean = values.average()
    val sumSq = values.sumOf { (it - mean) * (it - mean) }
    return sqrt(sumSq / (values.size - 1))
}
