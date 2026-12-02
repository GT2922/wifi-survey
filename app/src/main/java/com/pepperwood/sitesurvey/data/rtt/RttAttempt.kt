package com.pepperwood.sitesurvey.data.rtt

data class RttAttempt(
    val bssid: String,
    val success: Boolean,
    val distanceMm: Int?,
    val distanceStdDevMm: Int?,
    val rssiDbm: Int?,
    val numAttempted: Int,
    val numSuccessful: Int,
    val oneSided: Boolean,
    val status: String,
    val supports80211mc: Boolean,
    val apName: String?,
)
