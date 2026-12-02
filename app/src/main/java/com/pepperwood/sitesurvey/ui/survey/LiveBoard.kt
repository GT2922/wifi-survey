package com.pepperwood.sitesurvey.ui.survey

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.pepperwood.sitesurvey.domain.format.formatAge
import com.pepperwood.sitesurvey.domain.model.SurveyReading
import com.pepperwood.sitesurvey.ui.components.AlertCard
import com.pepperwood.sitesurvey.ui.components.ApGroupCard
import com.pepperwood.sitesurvey.ui.components.RssiGauge
import com.pepperwood.sitesurvey.ui.components.StatusPill

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveBoard(
    ui: SurveyUi,
    now: Long,
    history: Map<String, List<Int>>,
    onDraft: (String) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onPermissions: () -> Unit,
    onThrottleFix: () -> Unit,
    onLocationFix: () -> Unit,
    onSample: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    var about by rememberSaveable { mutableStateOf(false) }
    val best = ui.groups.flatMap { it.rows }.maxByOrNull { it.rssiDbm }
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text("Live", style = MaterialTheme.typography.headlineMedium)
                Text("41 Mid Dural Rd", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item { StatusRow(ui, now, best) }
            if (ui.throttleEnabled == true) {
                item {
                    AlertCard(
                        title = "Scan throttling is on",
                        action = "Fix",
                        onAction = onThrottleFix,
                    )
                }
            } else if (ui.throttleEnabled == null) {
                item {
                    AlertCard(
                        title = "Throttle unknown. Scans stay slow.",
                        action = "Fix",
                        onAction = onThrottleFix,
                        tone = MaterialTheme.colorScheme.secondary,
                        onTone = MaterialTheme.colorScheme.onSecondary,
                    )
                }
            }
            if (!ui.locationServicesOn) {
                item {
                    AlertCard(
                        title = "Location is off",
                        action = "Fix",
                        onAction = onLocationFix,
                    )
                }
            }
            if (ui.missingPermissions.isNotEmpty()) {
                item {
                    AlertCard(
                        title = "Permissions needed",
                        action = "Review",
                        onAction = onPermissions,
                        tone = MaterialTheme.colorScheme.secondary,
                        onTone = MaterialTheme.colorScheme.onSecondary,
                    )
                }
            }
            ui.lastError?.let { message ->
                item {
                    AlertCard(title = message, action = "OK", onAction = {})
                }
            }
            ui.connectedButMissing?.let {
                item {
                    AlertCard(
                        title = "Link $it missing from the scan",
                        action = "OK",
                        onAction = {},
                        tone = MaterialTheme.colorScheme.secondary,
                        onTone = MaterialTheme.colorScheme.onSecondary,
                    )
                }
            }
            if (ui.heardNothing) {
                item {
                    AlertCard(
                        title = "Last scan heard nothing",
                        action = "OK",
                        onAction = {},
                    )
                }
            }
            item {
                OutlinedTextField(
                    value = ui.draftName,
                    onValueChange = onDraft,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                    label = { Text("Run name") },
                    enabled = !ui.running,
                    singleLine = true,
                )
            }
            item {
                HeroSignal(best)
            }
            if (ui.groups.isEmpty() && ui.scanCount == 0) {
                item {
                    Text(
                        "Walk the house after you start. Other BSSIDs are logged and are not Pepperwood APs.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(ui.groups, key = { it.title }) { group ->
                ApGroupCard(group, history)
            }
            item {
                OutlinedButton(
                    onClick = { about = !about },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(if (about) "Hide notes" else "Notes") }
                if (about) {
                    Text(
                        "Noise floor is not exposed by Android, so noise is stored and shown as n/a. " +
                            "A throttled phone logs about four scans every two minutes; this app then uses a 30 second pace. " +
                            "Location services must be on for scan results and for the paddock track. " +
                            ui.ssids.joinToString(" · ").let { if (it.isBlank()) "" else "Expected SSIDs: $it." },
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
            if (onSample != null) {
                item {
                    OutlinedButton(onClick = onSample, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text("Insert sample scan")
                    }
                    Text(
                        "Debug only. Not a measurement.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Button(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                when {
                    ui.running -> onStop()
                    ui.missingPermissions.isNotEmpty() -> onPermissions()
                    else -> onStart()
                }
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .heightIn(min = 64.dp)
                .testTag("hero-survey"),
            shape = MaterialTheme.shapes.extraLarge,
            colors = if (ui.running) {
                ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                )
            } else {
                ButtonDefaults.buttonColors()
            },
        ) {
            Crossfade(targetState = heroLabel(ui), label = "hero") { label ->
                Text(label, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatusRow(ui: SurveyUi, now: Long, best: SurveyReading?) {
    val scheme = MaterialTheme.colorScheme
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val throttle = when (ui.throttleEnabled) {
            true -> "Throttled"
            false -> "Unthrottled"
            null -> "Throttle ?"
        }
        StatusPill(throttle, if (ui.throttleEnabled == true) scheme.errorContainer else scheme.primaryContainer, if (ui.throttleEnabled == true) scheme.onErrorContainer else scheme.onPrimaryContainer)
        StatusPill(
            if (ui.locationServicesOn) "Location on" else "Location off",
            if (ui.locationServicesOn) scheme.tertiaryContainer else scheme.errorContainer,
            if (ui.locationServicesOn) scheme.onTertiaryContainer else scheme.onErrorContainer,
        )
        val rtt = best?.let { if (ui.groups.any { group -> group.rows.any { row -> row.is80211mcResponder } }) "RTT heard" else "No RTT" } ?: "No RTT"
        StatusPill(rtt, scheme.secondaryContainer, scheme.onSecondaryContainer)
        val pace = if (ui.paceMs >= 30_000) "30s pace" else "${ui.paceMs / 1000}s pace"
        StatusPill(pace, scheme.surfaceContainerHigh, scheme.onSurface)
        val age = ui.lastScanAtEpochMs?.let { formatAge(now, it) } ?: "no scan"
        StatusPill("${ui.scanCount} scans · $age", scheme.surfaceContainerHigh, scheme.onSurface)
        ui.fixLabel?.let { StatusPill(it, scheme.surfaceContainerHigh, scheme.onSurface) }
    }
}

@Composable
private fun HeroSignal(best: SurveyReading?) {
    androidx.compose.material3.Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 3.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        androidx.compose.foundation.layout.Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text("Strongest", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(best?.apName ?: best?.ssid ?: "Waiting for a scan", style = MaterialTheme.typography.headlineSmall)
                Text(
                    best?.let { "${it.band} GHz" } ?: "Pepperwood 2.4G · Pepperwood 5G",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (best != null) RssiGauge(best.rssiDbm, label = best.apName ?: "Strongest")
        }
    }
}

private fun heroLabel(ui: SurveyUi): String = when {
    ui.running -> "Stop survey"
    ui.missingPermissions.isNotEmpty() -> "Grant permissions"
    else -> "Start survey"
}
