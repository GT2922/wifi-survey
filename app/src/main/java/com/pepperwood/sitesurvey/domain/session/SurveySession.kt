package com.pepperwood.sitesurvey.domain.session

import com.pepperwood.sitesurvey.domain.wifi.ScanPacing
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class SurveySessionState(
    val running: Boolean = false,
    val runId: Long? = null,
    val throttleEnabled: Boolean? = null,
    val locationServicesEnabled: Boolean = true,
    val lastScanAtEpochMs: Long? = null,
    val lastError: String? = null,
    val paceMs: Long = ScanPacing.UNTHROTTLED_INTERVAL_MS,
)

class SurveySession {
    private val _state = MutableStateFlow(SurveySessionState())
    val state: StateFlow<SurveySessionState> = _state.asStateFlow()

    fun update(block: (SurveySessionState) -> SurveySessionState) {
        _state.update(block)
    }
}

data class EnvironmentSnapshot(
    val throttleEnabled: Boolean?,
    val locationServicesOn: Boolean,
    val missingPermissions: List<String>,
)

interface SurveyEnvironment {
    fun snapshot(): EnvironmentSnapshot
}
