package com.pepperwood.sitesurvey.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.pepperwood.sitesurvey.MainActivity
import com.pepperwood.sitesurvey.R
import com.pepperwood.sitesurvey.SurveyApplication
import com.pepperwood.sitesurvey.data.location.LocationReader
import com.pepperwood.sitesurvey.data.repo.SurveyRepository
import com.pepperwood.sitesurvey.data.wifi.LinkReader
import com.pepperwood.sitesurvey.data.wifi.ScanCycle
import com.pepperwood.sitesurvey.data.wifi.WifiScanClient
import com.pepperwood.sitesurvey.domain.model.ScanBundle
import com.pepperwood.sitesurvey.domain.model.parseReadings
import com.pepperwood.sitesurvey.domain.session.SurveySession
import com.pepperwood.sitesurvey.domain.wifi.ScanPacing
import com.pepperwood.sitesurvey.domain.wifi.normalizeBssid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class SurveyForegroundService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var repository: SurveyRepository
    private lateinit var session: SurveySession
    private lateinit var scanClient: WifiScanClient
    private lateinit var linkReader: LinkReader
    private lateinit var locationReader: LocationReader
    private var scanJob: Job? = null
    private var foreground = false

    override fun onCreate() {
        super.onCreate()
        val container = (application as SurveyApplication).container
        repository = container.repository
        session = container.session
        scanClient = WifiScanClient(this)
        linkReader = LinkReader(this)
        locationReader = LocationReader(this)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSurvey()
            return START_NOT_STICKY
        }
        val runId = intent?.getLongExtra(EXTRA_RUN_ID, -1L)?.takeIf { it > 0 }
            ?: prefs().getLong(KEY_RUN, -1L).takeIf { it > 0 }
        if (runId == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        val previous = session.state.value.runId
        if (previous != null && previous != runId) {
            runBlocking(Dispatchers.IO) { repository.finishRun(previous, System.currentTimeMillis()) }
        }
        prefs().edit().putLong(KEY_RUN, runId).apply()
        try {
            startForeground(
                NOTIFICATION_ID,
                notification("Starting survey"),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
            foreground = true
        } catch (_: SecurityException) {
            session.update {
                it.copy(
                    running = false,
                    runId = null,
                    lastError = "Couldn't start logging. Grant precise location and try again.",
                )
            }
            stopSelf()
            return START_NOT_STICKY
        }
        session.update {
            it.copy(running = true, runId = runId, lastError = null, lastScanAtEpochMs = null)
        }
        startLoop(runId)
        return START_STICKY
    }

    private fun startLoop(runId: Long) {
        scanJob?.cancel()
        locationReader.start()
        scanJob = scope.launch {
            while (isActive) {
                val cycleStart = android.os.SystemClock.elapsedRealtime()
                val throttle = scanClient.throttleEnabled()
                val pace = ScanPacing.intervalMs(throttle)
                session.update {
                    it.copy(
                        running = true,
                        runId = runId,
                        throttleEnabled = throttle,
                        paceMs = pace,
                        locationServicesEnabled = locationReader.servicesEnabled(),
                    )
                }
                when (val cycle = scanClient.scan()) {
                    is ScanCycle.Fresh -> persist(runId, cycle)
                    ScanCycle.Rejected -> session.update {
                        it.copy(lastError = "Scan was rejected. Check Wi-Fi, permissions, and location services.")
                    }
                    ScanCycle.Timeout -> session.update {
                        it.copy(lastError = "Scan timed out before fresh results arrived.")
                    }
                }
                val spent = android.os.SystemClock.elapsedRealtime() - cycleStart
                delay((pace - spent).coerceAtLeast(500L))
            }
        }
    }

    private suspend fun persist(runId: Long, cycle: ScanCycle.Fresh) {
        val raws = cycle.readings.map { it.raw }
        val known = repository.knownAps()
        val link = linkReader.snapshot()
        val parsed = parseReadings(raws, known, link)
        val now = System.currentTimeMillis()
        repository.insertBundle(
            ScanBundle(
                runId = runId,
                timestampEpochMs = now,
                fix = locationReader.fix(),
                connectedBssid = normalizeBssid(link.bssid),
                linkMbps = link.negotiatedMbps(),
                rxLinkMbps = link.rxMbps,
                txLinkMbps = link.txMbps,
                connectedSsid = link.ssid,
                connectedFreqMhz = link.frequencyMhz,
                readings = parsed,
            ),
        )
        session.update {
            it.copy(lastScanAtEpochMs = now, lastError = null, locationServicesEnabled = locationReader.servicesEnabled())
        }
        val text = if (parsed.isEmpty()) "Last scan heard no networks" else "Last scan heard ${parsed.size} networks"
        notify(text)
    }

    private fun stopSurvey() {
        val runId = session.state.value.runId ?: prefs().getLong(KEY_RUN, -1L).takeIf { it > 0 }
        scanJob?.cancel()
        scanJob = null
        if (::locationReader.isInitialized) locationReader.stop()
        if (runId != null && ::repository.isInitialized) {
            runBlocking(Dispatchers.IO) { repository.finishRun(runId, System.currentTimeMillis()) }
        }
        prefs().edit().remove(KEY_RUN).apply()
        if (::session.isInitialized) session.update { com.pepperwood.sitesurvey.domain.session.SurveySessionState() }
        if (foreground) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            foreground = false
        }
        stopSelf()
    }

    override fun onDestroy() {
        scanJob?.cancel()
        if (::locationReader.isInitialized) locationReader.stop()
        if (::scanClient.isInitialized) scanClient.close()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun prefs() = getSharedPreferences(PREFS, MODE_PRIVATE)

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(CHANNEL, "Survey logging", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Shown while a Wi-Fi survey is recording on this phone."
        }
        manager.createNotificationChannel(channel)
    }

    private fun notify(text: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(text))
    }

    private fun notification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, SurveyForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_survey)
            .setContentTitle("Pepperwood survey")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(0, "Stop", stop)
            .build()
    }

    companion object {
        const val ACTION_START = "com.pepperwood.sitesurvey.START"
        const val ACTION_STOP = "com.pepperwood.sitesurvey.STOP"
        const val EXTRA_RUN_ID = "run_id"
        private const val CHANNEL = "survey_logging"
        private const val NOTIFICATION_ID = 42
        private const val PREFS = "survey_service"
        private const val KEY_RUN = "run_id"

        fun startIntent(context: Context, runId: Long): Intent =
            Intent(context, SurveyForegroundService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_RUN_ID, runId)

        fun stopIntent(context: Context): Intent =
            Intent(context, SurveyForegroundService::class.java).setAction(ACTION_STOP)
    }
}
