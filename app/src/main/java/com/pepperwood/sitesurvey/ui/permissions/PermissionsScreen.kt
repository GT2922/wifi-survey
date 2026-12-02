package com.pepperwood.sitesurvey.ui.permissions

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.pepperwood.sitesurvey.data.env.granted

@Composable
fun PermissionsScreen(contentPadding: PaddingValues) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val refresh = { tick += 1 }
    val single = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }
    val location = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh() }
    val steps = buildList {
        add(Step(Manifest.permission.ACCESS_FINE_LOCATION, "Precise location", "Tags each scan with GPS for the paddock, and Android returns Wi-Fi scan results only when location is allowed. Fixes stay in the local database."))
        if (Build.VERSION.SDK_INT >= 33) {
            add(Step(Manifest.permission.NEARBY_WIFI_DEVICES, "Nearby Wi-Fi devices", "Reads signal, channel, and BSSID for the Pepperwood access points. This is not used to estimate location; GPS does that."))
        }
        add(Step(Manifest.permission.ACTIVITY_RECOGNITION, "Physical activity", "Optional. Walking mode can use a step counter later. Wheelchair mode does not. Nothing is uploaded."))
        if (Build.VERSION.SDK_INT >= 33) {
            add(Step(Manifest.permission.POST_NOTIFICATIONS, "Notifications", "The survey runs as a foreground service. The ongoing notification shows that logging is active and lets you stop it."))
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Permissions", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Stays on this phone. No analytics and no cloud account.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        steps.forEach { step ->
            val allowed = granted(context, step.permission).also { tick.let { } }
            Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(step.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Text(if (allowed) "Allowed" else "Needed", color = if (allowed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelLarge)
                    }
                    Text(step.body, style = MaterialTheme.typography.bodyMedium)
                    if (!allowed) {
                        Button(onClick = {
                            if (step.permission == Manifest.permission.ACCESS_FINE_LOCATION) {
                                location.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                            } else {
                                single.launch(step.permission)
                            }
                        }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Allow") }
                    }
                }
            }
        }
        Button(onClick = {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
            context.startActivity(intent)
        }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("App settings") }
        Button(onClick = {
            context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Location services") }
    }
}

private data class Step(val permission: String, val title: String, val body: String)
