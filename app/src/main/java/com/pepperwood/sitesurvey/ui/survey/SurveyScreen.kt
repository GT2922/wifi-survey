package com.pepperwood.sitesurvey.ui.survey

import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pepperwood.sitesurvey.BuildConfig
import com.pepperwood.sitesurvey.SurveyApplication
import com.pepperwood.sitesurvey.service.SurveyForegroundService
import com.pepperwood.sitesurvey.ui.components.BlockingBanner
import com.pepperwood.sitesurvey.ui.components.ReadingGroups
import com.pepperwood.sitesurvey.domain.format.formatAge
import kotlinx.coroutines.delay

@Composable
fun SurveyScreen(
    contentPadding: PaddingValues,
    onOpenPermissions: () -> Unit,
    onOpenRun: (Long) -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as SurveyApplication
    val vm: SurveyViewModel = viewModel(factory = SurveyViewModel.factory(app))
    val ui by vm.ui.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var throttleDialog by remember { mutableStateOf(false) }
    var locationDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        vm.startRequests.collect { id ->
            ContextCompat.startForegroundService(context, SurveyForegroundService.startIntent(context, id))
        }
    }
    LaunchedEffect(Unit) {
        vm.openRun.collect { onOpenRun(it) }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            now = System.currentTimeMillis()
        }
    }
    DisposableEffect(ui.running) {
        val window = (context as? ComponentActivity)?.window
        if (ui.running) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    if (throttleDialog) {
        AlertDialog(
            onDismissRequest = { throttleDialog = false },
            title = { Text("Scan throttling is on") },
            text = {
                Text(
                    "Android will only allow about four scans every two minutes. " +
                        "Turn it off under Developer options > Wi-Fi scan throttling. " +
                        "Until you do, this survey logs one scan every 30 seconds.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    throttleDialog = false
                    openDeveloperOptions(context)
                }) { Text("Open developer options") }
            },
            dismissButton = {
                TextButton(onClick = {
                    throttleDialog = false
                    vm.beginRun()
                }) { Text("Continue at reduced pace") }
            },
        )
    }
    if (locationDialog) {
        AlertDialog(
            onDismissRequest = { locationDialog = false },
            title = { Text("Location services are off") },
            text = {
                Text("Android hides Wi-Fi scan results while location services are off, and the paddock track needs GPS.")
            },
            confirmButton = {
                TextButton(onClick = {
                    locationDialog = false
                    openLocationSettings(context)
                }) { Text("Open location settings") }
            },
            dismissButton = {
                TextButton(onClick = {
                    locationDialog = false
                    vm.beginRun()
                }) { Text("Start anyway") }
            },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("41 Mid Dural Rd", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (ui.ssids.isNotEmpty()) {
                Text(ui.ssids.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            }
        }
        if (ui.throttleEnabled == true) {
            item {
                BlockingBanner(
                    title = "Wi-Fi scan throttling is on",
                    body = "Scanning is limited to about four scans every two minutes, which is too slow for a walk survey. " +
                        "Turn it off under Developer options > Wi-Fi scan throttling. The survey keeps a 30 second pace until you do.",
                    action = "Open developer options",
                    onAction = { openDeveloperOptions(context) },
                )
            }
        } else if (ui.throttleEnabled == null) {
            item {
                Text(
                    "Couldn't read Wi-Fi scan throttling. Scans are paced slowly until the phone answers.",
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }
        if (!ui.locationServicesOn) {
            item {
                BlockingBanner(
                    title = "Location services are off",
                    body = "Android hides Wi-Fi scan results while location services are off. GPS for the paddock needs them on too.",
                    action = "Open location settings",
                    onAction = { openLocationSettings(context) },
                )
            }
        }
        if (ui.missingPermissions.isNotEmpty()) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Permissions needed", style = MaterialTheme.typography.titleMedium)
                        Text("Precise location and nearby Wi-Fi access stay on this phone. Nothing is uploaded.")
                        Button(onClick = onOpenPermissions) { Text("Review permissions") }
                    }
                }
            }
        }
        item {
            OutlinedTextField(
                value = ui.draftName,
                onValueChange = vm::setDraftName,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Run name") },
                enabled = !ui.running,
                singleLine = true,
            )
        }
        item {
            if (ui.running) {
                Button(
                    onClick = { context.startService(SurveyForegroundService.stopIntent(context)) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Stop survey") }
            } else if (ui.missingPermissions.isNotEmpty()) {
                Button(onClick = onOpenPermissions, modifier = Modifier.fillMaxWidth()) { Text("Grant permissions") }
            } else {
                Button(
                    onClick = {
                        when {
                            ui.throttleEnabled == true -> throttleDialog = true
                            !ui.locationServicesOn -> locationDialog = true
                            else -> vm.beginRun()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Start survey") }
            }
        }
        item {
            val pace = if (ui.paceMs >= 30_000) "30 s pace" else "${ui.paceMs / 1000} s pace"
            val age = ui.lastScanAtEpochMs?.let { formatAge(now, it) } ?: "no scan yet"
            Text("$pace · $age · ${ui.scanCount} scans")
            ui.fixLabel?.let { Text("Position $it", style = MaterialTheme.typography.bodySmall) }
            ui.lastError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            ui.connectedButMissing?.let {
                Text("Linked to $it, but that BSSID was not in the latest scan.")
            }
            Text(
                "Noise floor isn't exposed by Android, so noise is stored and shown as n/a.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (ui.heardNothing) {
            item { Text("The last scan heard no networks. Check that Wi-Fi and location services are on.") }
        }
        if (ui.groups.isEmpty() && ui.scanCount == 0) {
            item { Text("Start a survey and walk the house. Results group by access point and band. Other BSSIDs are logged, not treated as Pepperwood APs.") }
        }
        item { ReadingGroups(ui.groups) }
        if (BuildConfig.DEBUG) {
            item {
                OutlinedButton(onClick = vm::insertSample, modifier = Modifier.fillMaxWidth()) {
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
}

private fun openDeveloperOptions(context: android.content.Context) {
    val intent = android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }.onFailure {
        context.startActivity(
            android.content.Intent(android.provider.Settings.ACTION_SETTINGS)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

private fun openLocationSettings(context: android.content.Context) {
    context.startActivity(
        android.content.Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}
