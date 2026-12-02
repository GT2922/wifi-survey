package com.pepperwood.sitesurvey.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.pepperwood.sitesurvey.SurveyApplication
import com.pepperwood.sitesurvey.ui.theme.ThemeMode

@Composable
fun SettingsScreen(contentPadding: androidx.compose.foundation.layout.PaddingValues) {
    val context = LocalContext.current
    val app = context.applicationContext as SurveyApplication
    val settings = app.container.settings
    val prefs by settings.state.collectAsState()
    val theme by app.container.themeStore.mode.collectAsState()
    var height by remember(prefs.phoneHeightM) { mutableStateOf(formatMetres(prefs.phoneHeightM)) }
    var seconds by remember(prefs.handsFreeSeconds) { mutableStateOf(prefs.handsFreeSeconds.toString()) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(contentPadding).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            height,
            onValueChange = { value ->
                height = value
                value.toDoubleOrNull()?.let { settings.setPhoneHeight(it) }
            },
            label = { Text("Phone height (m)") },
            supportingText = { Text("Seated default is 0.8 m. Used for the RTT slant.") },
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
        )
        LargeSwitch(
            label = "Mobility: wheelchair",
            checked = prefs.wheelchair,
            onChange = settings::setWheelchair,
        )
        Text(
            "On by default. Distance does not use a step detector. Motion is moving or still from the accelerometer, heading from the rotation vector, and a speed of about 0.5–1.2 m/s learned from fixes.",
            style = MaterialTheme.typography.bodyMedium,
        )
        LargeSwitch(
            label = "Hands-free capture",
            checked = prefs.handsFree,
            onChange = settings::setHandsFree,
        )
        OutlinedTextField(
            seconds,
            onValueChange = { value ->
                seconds = value
                value.toIntOrNull()?.let { settings.setHandsFreeSeconds(it) }
            },
            label = { Text("Hold still (seconds)") },
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
        )
        Text("Theme", style = MaterialTheme.typography.titleMedium)
        ThemeMode.entries.forEach { mode ->
            Button(
                onClick = { app.container.themeStore.set(mode) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) {
                Text(if (theme == mode) "${mode.name.lowercase()} · on" else mode.name.lowercase())
            }
        }
    }
}

@Composable
private fun LargeSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

private fun formatMetres(value: Double): String =
    if (value == value.toInt().toDouble()) value.toInt().toString() else String.format(java.util.Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
