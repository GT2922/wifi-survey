package com.pepperwood.sitesurvey.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.pepperwood.sitesurvey.SurveyApplication
import com.pepperwood.sitesurvey.data.settings.SurveyPreferences
import com.pepperwood.sitesurvey.ui.theme.ThemeMode

@Composable
fun SettingsScreen(
    contentPadding: PaddingValues,
    onOpenAccessPoints: () -> Unit,
    onOpenPermissions: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as SurveyApplication
    val settings = app.container.settings
    val prefs by settings.state.collectAsState()
    val theme by app.container.themeStore.mode.collectAsState()
    val dynamic by app.container.themeStore.dynamicColor.collectAsState()
    SettingsBoard(
        prefs = prefs,
        theme = theme,
        dynamic = dynamic,
        onHeight = settings::setPhoneHeight,
        onWheelchair = settings::setWheelchair,
        onHandsFree = settings::setHandsFree,
        onSeconds = settings::setHandsFreeSeconds,
        onTheme = app.container.themeStore::set,
        onDynamic = app.container.themeStore::setDynamic,
        onOpenAccessPoints = onOpenAccessPoints,
        onOpenPermissions = onOpenPermissions,
        modifier = Modifier.padding(contentPadding),
    )
}

@Composable
fun SettingsBoard(
    prefs: SurveyPreferences,
    theme: ThemeMode,
    dynamic: Boolean,
    onHeight: (Double) -> Unit,
    onWheelchair: (Boolean) -> Unit,
    onHandsFree: (Boolean) -> Unit,
    onSeconds: (Int) -> Unit,
    onTheme: (ThemeMode) -> Unit,
    onDynamic: (Boolean) -> Unit,
    onOpenAccessPoints: () -> Unit,
    onOpenPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    var height by remember(prefs.phoneHeightM) { mutableStateOf(formatMetres(prefs.phoneHeightM)) }
    var seconds by remember(prefs.handsFreeSeconds) { mutableStateOf(prefs.handsFreeSeconds.toString()) }
    var notes by remember { mutableStateOf(false) }
    Column(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    height,
                    onValueChange = { value ->
                        height = value
                        value.toDoubleOrNull()?.let(onHeight)
                    },
                    label = { Text("Phone height (m)") },
                    supportingText = { Text("Seated default is 0.8 m.") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                )
                LargeSwitch("Mobility: wheelchair", prefs.wheelchair) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onWheelchair(it)
                }
                LargeSwitch("Hands-free capture", prefs.handsFree) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onHandsFree(it)
                }
                OutlinedTextField(
                    seconds,
                    onValueChange = { value ->
                        seconds = value
                        value.toIntOrNull()?.let(onSeconds)
                    },
                    label = { Text("Hold still (seconds)") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                )
                OutlinedButton(onClick = { notes = !notes }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(if (notes) "Hide motion notes" else "Motion notes")
                }
                if (notes) {
                    Text(
                        "Wheelchair is on by default. Distance does not use a step detector. Motion is moving or still from the accelerometer, heading from the rotation vector, and a speed of about 0.5–1.2 m/s learned from fixes.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        Text("Appearance", style = MaterialTheme.typography.titleMedium)
        ThemeMode.entries.forEach { mode ->
            Button(
                onClick = { onTheme(mode) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) {
                Text(if (theme == mode) "${mode.name.lowercase()} · on" else mode.name.lowercase())
            }
        }
        LargeSwitch("Dynamic colour", dynamic, onDynamic)
        Button(onClick = onOpenAccessPoints, modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)) {
            Text("Access points")
        }
        OutlinedButton(onClick = onOpenPermissions, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text("Permissions")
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
