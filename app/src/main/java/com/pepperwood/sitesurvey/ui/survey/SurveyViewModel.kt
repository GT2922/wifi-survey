package com.pepperwood.sitesurvey.ui.survey

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pepperwood.sitesurvey.BuildConfig
import com.pepperwood.sitesurvey.SurveyApplication
import com.pepperwood.sitesurvey.data.env.AndroidSurveyEnvironment
import com.pepperwood.sitesurvey.data.repo.SurveyRepository
import com.pepperwood.sitesurvey.data.repo.toKnown
import com.pepperwood.sitesurvey.domain.format.defaultRunName
import com.pepperwood.sitesurvey.domain.format.formatFix
import com.pepperwood.sitesurvey.domain.model.DisplayGroup
import com.pepperwood.sitesurvey.domain.model.LatestScan
import com.pepperwood.sitesurvey.domain.model.groupReadings
import com.pepperwood.sitesurvey.domain.model.KnownAp
import com.pepperwood.sitesurvey.domain.session.EnvironmentSnapshot
import com.pepperwood.sitesurvey.domain.session.SurveyEnvironment
import com.pepperwood.sitesurvey.domain.session.SurveySession
import com.pepperwood.sitesurvey.domain.session.SurveySessionState
import com.pepperwood.sitesurvey.domain.wifi.ScanPacing
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId

data class SurveyUi(
    val draftName: String,
    val running: Boolean,
    val runId: Long?,
    val throttleEnabled: Boolean?,
    val locationServicesOn: Boolean,
    val missingPermissions: List<String>,
    val lastError: String?,
    val lastScanAtEpochMs: Long?,
    val scanCount: Int,
    val paceMs: Long,
    val groups: List<DisplayGroup>,
    val heardNothing: Boolean,
    val fixLabel: String?,
    val ssids: List<String>,
    val connectedButMissing: String?,
)

class SurveyViewModel(
    private val repository: SurveyRepository,
    private val session: SurveySession,
    private val environment: SurveyEnvironment,
) : ViewModel() {
    private val env = MutableStateFlow(environment.snapshot())
    val draftName = MutableStateFlow(defaultRunName(System.currentTimeMillis(), ZoneId.systemDefault()))
    private val ssids = MutableStateFlow<List<String>>(emptyList())
    private val _rssiHistory = MutableStateFlow<Map<String, List<Int>>>(emptyMap())
    val rssiHistory: StateFlow<Map<String, List<Int>>> = _rssiHistory
    private var lastHistoryStamp: Long? = null
    private val _startRequests = MutableSharedFlow<Long>(extraBufferCapacity = 1)
    val startRequests = _startRequests
    private val _openRun = MutableSharedFlow<Long>(extraBufferCapacity = 1)
    val openRun = _openRun

    @OptIn(ExperimentalCoroutinesApi::class)
    val ui: StateFlow<SurveyUi> = session.state.flatMapLatest { state ->
        val live = if (state.runId == null) flowOf(LatestScan.empty()) else repository.observeLatest(state.runId)
        val count = if (state.runId == null) flowOf(0) else repository.observeScanCount(state.runId)
        val context = combine(env, draftName, ssids) { environment, name, names ->
            Triple(environment, name, names)
        }
        combine(live, count, repository.observeAps(), context) { latest, scanCount, aps, extra ->
            buildSurveyUi(state, latest, scanCount, aps.map { it.toKnown() }, extra.first, extra.second, extra.third)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial())

    init {
        viewModelScope.launch { ssids.value = repository.expectedSsids() }
        viewModelScope.launch {
            @OptIn(ExperimentalCoroutinesApi::class)
            session.state.flatMapLatest { state ->
                if (state.runId == null) flowOf(LatestScan.empty()) else repository.observeLatest(state.runId)
            }.collect { latest ->
                val stamp = latest.timestampEpochMs ?: return@collect
                if (stamp == lastHistoryStamp) return@collect
                lastHistoryStamp = stamp
                val next = _rssiHistory.value.toMutableMap()
                latest.readings.forEach { row ->
                    next[row.bssid] = (next[row.bssid].orEmpty() + row.rssiDbm).takeLast(16)
                }
                _rssiHistory.value = next
            }
        }
    }

    fun refreshEnvironment() {
        env.value = environment.snapshot()
    }

    fun setDraftName(value: String) {
        draftName.value = value.take(80)
    }

    fun beginRun() {
        if (session.state.value.running) return
        viewModelScope.launch {
            val name = draftName.value.trim().ifBlank {
                defaultRunName(System.currentTimeMillis(), ZoneId.systemDefault())
            }
            val id = repository.createRun(name, System.currentTimeMillis())
            session.update { it.copy(running = true, runId = id, lastError = null) }
            _startRequests.emit(id)
        }
    }

    fun insertSample() {
        if (!BuildConfig.DEBUG) return
        viewModelScope.launch {
            _openRun.emit(repository.insertSampleRun())
        }
    }

    private fun initial(): SurveyUi = buildSurveyUi(
        session = SurveySessionState(),
        latest = LatestScan.empty(),
        scanCount = 0,
        aps = emptyList(),
        env = environment.snapshot(),
        draftName = draftName.value,
        ssids = emptyList(),
    )

    companion object {
        fun factory(app: SurveyApplication): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    SurveyViewModel(app.container.repository, app.container.session, AndroidSurveyEnvironment(app)) as T
            }
    }
}

private fun buildSurveyUi(
    session: SurveySessionState,
    latest: LatestScan,
    scanCount: Int,
    aps: List<KnownAp>,
    env: EnvironmentSnapshot,
    draftName: String,
    ssids: List<String>,
): SurveyUi {
    val throttle = session.throttleEnabled ?: env.throttleEnabled
    val locationOn = if (session.running) session.locationServicesEnabled else env.locationServicesOn
    val missing = latest.connectedBssid?.takeIf { bssid -> latest.readings.none { it.bssid == bssid } }
    return SurveyUi(
        draftName = draftName,
        running = session.running,
        runId = session.runId,
        throttleEnabled = throttle,
        locationServicesOn = locationOn,
        missingPermissions = env.missingPermissions,
        lastError = session.lastError,
        lastScanAtEpochMs = latest.timestampEpochMs ?: session.lastScanAtEpochMs,
        scanCount = scanCount,
        paceMs = if (session.running) session.paceMs else ScanPacing.intervalMs(throttle),
        groups = groupReadings(latest.readings, aps),
        heardNothing = scanCount > 0 && latest.readings.isEmpty(),
        fixLabel = formatFix(latest.lat, latest.lon, latest.posSigmaM, latest.posSource),
        ssids = ssids,
        connectedButMissing = missing,
    )
}
