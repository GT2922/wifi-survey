package com.pepperwood.sitesurvey.ui.survey

import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pepperwood.sitesurvey.BuildConfig
import com.pepperwood.sitesurvey.SurveyApplication
import com.pepperwood.sitesurvey.service.SurveyForegroundService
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
    val history by vm.rssiHistory.collectAsStateWithLifecycle()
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

    LiveBoard(
        ui = ui,
        now = now,
        history = history,
        onDraft = vm::setDraftName,
        onStart = {
            when {
                ui.throttleEnabled == true -> throttleDialog = true
                !ui.locationServicesOn -> locationDialog = true
                else -> vm.beginRun()
            }
        },
        onStop = { context.startService(SurveyForegroundService.stopIntent(context)) },
        onPermissions = onOpenPermissions,
        onThrottleFix = { openDeveloperOptions(context) },
        onLocationFix = { openLocationSettings(context) },
        onSample = if (BuildConfig.DEBUG) vm::insertSample else null,
        modifier = Modifier.padding(contentPadding),
    )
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
