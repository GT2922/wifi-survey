package com.pepperwood.sitesurvey

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.pepperwood.sitesurvey.domain.model.KnownAp
import com.pepperwood.sitesurvey.domain.model.groupReadings
import com.pepperwood.sitesurvey.domain.model.parseReadings
import com.pepperwood.sitesurvey.domain.rtt.RttStat
import com.pepperwood.sitesurvey.domain.sample.SampleSurvey
import com.pepperwood.sitesurvey.ui.components.ReadingCard
import com.pepperwood.sitesurvey.ui.map.Here
import com.pepperwood.sitesurvey.ui.map.MapChrome
import com.pepperwood.sitesurvey.ui.map.MapMode
import com.pepperwood.sitesurvey.ui.map.Pin
import com.pepperwood.sitesurvey.ui.map.drawSurveyMapContent
import com.pepperwood.sitesurvey.ui.rtt.RttStatCard
import com.pepperwood.sitesurvey.ui.runs.RunSummaryCard
import com.pepperwood.sitesurvey.ui.settings.SettingsBoard
import com.pepperwood.sitesurvey.ui.survey.LiveBoard
import com.pepperwood.sitesurvey.ui.survey.SurveyUi
import com.pepperwood.sitesurvey.ui.theme.PepperwoodTheme
import com.pepperwood.sitesurvey.ui.theme.ThemeMode
import com.pepperwood.sitesurvey.data.settings.SurveyPreferences
import org.junit.Rule
import org.junit.Test

class UiScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6.copy(softButtons = false))

    @Test
    fun live() {
        val groups = sampleGroups()
        paparazzi.snapshot {
            PepperwoodTheme(ThemeMode.DARK) {
                LiveBoard(
                    ui = SurveyUi(
                        draftName = "Survey 2026-12-02 18:40",
                        running = false,
                        runId = null,
                        throttleEnabled = false,
                        locationServicesOn = true,
                        missingPermissions = emptyList(),
                        lastError = null,
                        lastScanAtEpochMs = 1_700_000_000_000,
                        scanCount = 6,
                        paceMs = 8_000,
                        groups = groups,
                        heardNothing = false,
                        fixLabel = null,
                        ssids = listOf("Pepperwood 2.4G", "Pepperwood 5G"),
                        connectedButMissing = null,
                    ),
                    now = 1_700_000_000_000,
                    history = groups.flatMap { it.rows }.associate { row ->
                        row.bssid to listOf(row.rssiDbm - 6, row.rssiDbm - 3, row.rssiDbm - 1, row.rssiDbm)
                    },
                    onDraft = {},
                    onStart = {},
                    onStop = {},
                    onPermissions = {},
                    onThrottleFix = {},
                    onLocationFix = {},
                    onSample = null,
                )
            }
        }
    }

    @Test
    fun readingDetails() {
        val row = sampleGroups().first { it.title == "MDRAP1" }.rows.first { it.band == "5" }
        paparazzi.snapshot {
            PepperwoodTheme(ThemeMode.DARK) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.padding(16.dp)) {
                        ReadingCard(row, listOf(-78, -74, -71, -69), startOpen = true)
                    }
                }
            }
        }
    }

    @Test
    fun map() {
        val bytes = paparazzi.context.assets.open("maps/floorplan_marked.png").readBytes()
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size).asImageBitmap()
        val pins = listOf(
            Pin(1, 301f, 545f, "MDRAP1"),
            Pin(2, 608f, 304f, "MDRAP2"),
            Pin(3, 233f, 291f, "MDRAP3"),
            Pin(4, 877f, 265f, "MDROAP1"),
        )
        paparazzi.snapshot {
            PepperwoodTheme(ThemeMode.DARK) {
                MapChrome(
                    caption = "You are here",
                    shown = "floorplan",
                    mode = MapMode.MOVE,
                    calibrating = false,
                    onLayer = {},
                    onMode = {},
                    onImport = {},
                    onHere = {},
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Canvas(Modifier.matchParentSize()) {
                        val fit = minOf(size.width / bitmap.width, size.height / bitmap.height)
                        val pan = Offset((size.width - bitmap.width * fit) / 2f, (size.height - bitmap.height * fit) / 2f)
                        drawContext.canvas.save()
                        drawContext.canvas.translate(pan.x, pan.y)
                        drawContext.canvas.scale(fit, fit)
                        drawSurveyMapContent(bitmap, pins, Here(470f, 430f, 70f), emptyList(), pulse = 0.85f)
                        drawContext.canvas.restore()
                    }
                }
            }
        }
    }

    @Test
    fun rtt() {
        paparazzi.snapshot {
            PepperwoodTheme(ThemeMode.DARK) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("RTT", style = MaterialTheme.typography.headlineMedium)
                    RttStatCard(
                        RttStat(
                            bssid = "60:32:b1:37:0f:bb",
                            attempts = 8,
                            successes = 8,
                            failures = 0,
                            oneSidedAttempts = 0,
                            lastDistanceMm = 3810,
                            lastStdDevMm = 100,
                            meanDistanceMm = 3810.0,
                            sampleStdDevMm = 100.0,
                            lastStatus = "SUCCESS",
                            successRate = 1.0,
                            lastRssiDbm = -61,
                        ),
                    )
                }
                }
            }
        }
    }

    @Test
    fun runs() {
        paparazzi.snapshot {
            PepperwoodTheme(ThemeMode.DARK) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Runs", style = MaterialTheme.typography.headlineMedium)
                    RunSummaryCard("Hall and yard", "2026-12-02 18:40", 42, 336, open = false, onOpen = {})
                    RunSummaryCard("Evening check", "2026-12-02 21:05", 8, 64, open = true, onOpen = {})
                }
                }
            }
        }
    }

    @Test
    fun settings() {
        paparazzi.snapshot {
            PepperwoodTheme(ThemeMode.DARK) {
                SettingsBoard(
                    prefs = SurveyPreferences(0.8, wheelchair = true, handsFree = true, handsFreeSeconds = 10),
                    theme = ThemeMode.DARK,
                    dynamic = false,
                    onHeight = {},
                    onWheelchair = {},
                    onHandsFree = {},
                    onSeconds = {},
                    onTheme = {},
                    onDynamic = {},
                    onOpenAccessPoints = {},
                    onOpenPermissions = {},
                )
            }
        }
    }

    @Test
    fun liveLight() {
        val groups = sampleGroups()
        paparazzi.snapshot {
            PepperwoodTheme(ThemeMode.LIGHT) {
                LiveBoard(
                    ui = SurveyUi(
                        draftName = "Survey 2026-12-02 18:40",
                        running = true,
                        runId = 1,
                        throttleEnabled = true,
                        locationServicesOn = false,
                        missingPermissions = emptyList(),
                        lastError = null,
                        lastScanAtEpochMs = 1_700_000_000_000,
                        scanCount = 2,
                        paceMs = 30_000,
                        groups = groups,
                        heardNothing = false,
                        fixLabel = null,
                        ssids = listOf("Pepperwood 5G"),
                        connectedButMissing = null,
                    ),
                    now = 1_700_000_000_000,
                    history = emptyMap(),
                    onDraft = {},
                    onStart = {},
                    onStop = {},
                    onPermissions = {},
                    onThrottleFix = {},
                    onLocationFix = {},
                    onSample = null,
                )
            }
        }
    }
}

private fun sampleGroups() = groupReadings(
    parseReadings(
        SampleSurvey.rawReadings(),
        listOf(
            KnownAp("MDRAP1", setOf("60:32:b1:37:0f:ba", "60:32:b1:37:0f:bb"), emptySet(), true, 1, 2.4, "ceiling"),
            KnownAp("MDRAP2", setOf("60:32:b1:37:0f:a6", "60:32:b1:37:0f:a7"), emptySet(), true, 2, 2.4, "ceiling"),
            KnownAp("MDRAP3", setOf("60:32:b1:37:0f:ce", "60:32:b1:37:0f:cf", "66:32:b1:37:0f:cf"), setOf("66:32:b1:37:0f:cf"), true, 3, 2.4, "wall"),
            KnownAp("MDROAP1", setOf("f6:a7:31:50:17:b6", "f6:a7:31:50:17:b7"), emptySet(), true, 4, 1.7, "wall"),
        ),
        SampleSurvey.link(),
    ),
    listOf(
        KnownAp("MDRAP1", setOf("60:32:b1:37:0f:ba", "60:32:b1:37:0f:bb"), emptySet(), true, 1, 2.4, "ceiling"),
        KnownAp("MDRAP2", setOf("60:32:b1:37:0f:a6", "60:32:b1:37:0f:a7"), emptySet(), true, 2, 2.4, "ceiling"),
        KnownAp("MDRAP3", setOf("60:32:b1:37:0f:ce", "60:32:b1:37:0f:cf", "66:32:b1:37:0f:cf"), setOf("66:32:b1:37:0f:cf"), true, 3, 2.4, "wall"),
        KnownAp("MDROAP1", setOf("f6:a7:31:50:17:b6", "f6:a7:31:50:17:b7"), emptySet(), true, 4, 1.7, "wall"),
    ),
)
