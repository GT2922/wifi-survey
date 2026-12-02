package com.pepperwood.sitesurvey.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pepperwood.sitesurvey.domain.model.DisplayGroup
import com.pepperwood.sitesurvey.domain.model.SurveyReading
import com.pepperwood.sitesurvey.domain.model.mountLabel
import com.pepperwood.sitesurvey.domain.wifi.bandLabel

@Composable
fun ReadingGroups(groups: List<DisplayGroup>, history: Map<String, List<Int>> = emptyMap()) {
    groups.forEach { group ->
        ApGroupCard(group, history)
    }
}

@Composable
fun ApGroupCard(group: DisplayGroup, history: Map<String, List<Int>> = emptyMap()) {
    Card(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ApAvatar(group.title)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(group.title, style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (!group.active) {
                            StatusPill("Inactive", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
                        }
                        val mount = mountLabel(group.mount)
                        if (mount.isNotEmpty() && group.zM != null) {
                            StatusPill(
                                "$mount ${formatMetres(group.zM)} m",
                                MaterialTheme.colorScheme.surfaceContainerHighest,
                                MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (group.rows.isEmpty()) {
                            StatusPill(
                                "Not heard",
                                MaterialTheme.colorScheme.surfaceContainerHighest,
                                MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            group.rows.forEach { row ->
                ReadingCard(row, history[row.bssid].orEmpty())
            }
        }
    }
}

@Composable
fun ReadingCard(row: SurveyReading, history: List<Int>, startOpen: Boolean = false) {
    var open by rememberSaveable(row.bssid) { mutableStateOf(startOpen) }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .testTag("reading-${row.bssid}")
            .clickable { open = !open },
        shape = MaterialTheme.shapes.medium,
        colors = surveyCardColors(row.connected),
        elevation = CardDefaults.cardElevation(defaultElevation = if (row.connected) 4.dp else 0.dp),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        BandChip(row.band)
                        if (row.connected) {
                            StatusPill(
                                "Linked",
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                        if (row.is80211mcResponder) {
                            StatusPill(
                                "RTT",
                                MaterialTheme.colorScheme.tertiaryContainer,
                                MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                    }
                    Text(signalWord(row.rssiDbm), style = MaterialTheme.typography.titleSmall)
                    row.linkMbps?.let {
                        Text("$it Mbps", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }
                    SignalBars(row.rssiDbm)
                    Sparkline(history)
                }
                RssiGauge(row.rssiDbm, label = "${row.apName ?: row.ssid ?: "Network"} ${bandLabel(row.band)}")
            }
            AnimatedVisibility(
                visible = open,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.semantics(mergeDescendants = true) {}) {
                    DetailLine("BSSID", row.bssid, mono = true)
                    DetailLine("Frequency", "${row.freqMhz} MHz")
                    DetailLine("Channel", row.channel?.toString() ?: "n/a")
                    DetailLine("Width", row.widthMhz?.let { "$it MHz" } ?: "n/a")
                    DetailLine("Noise", "n/a")
                    DetailLine("SSID", row.ssid ?: "hidden")
                    DetailLine("Link", row.linkMbps?.let { "$it Mbps" } ?: "n/a")
                    DetailLine("802.11mc", if (row.is80211mcResponder) "yes" else "no")
                    DetailLine("802.11az", if (row.is80211azNtbResponder) "yes" else "no")
                    if (row.viaAlias) DetailLine("Path", "alias BSSID")
                    row.centerFreq0Mhz?.let { DetailLine("Center 0", "$it MHz") }
                    row.centerFreq1Mhz?.let { DetailLine("Center 1", "$it MHz") }
                    row.capabilities?.let { DetailLine("Capabilities", it) }
                    Text(
                        if (open) "Hide details" else "Details",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!open) {
                Text(
                    "Details",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.heightIn(min = 24.dp),
                )
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String, mono: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
        )
    }
}

private fun formatMetres(value: Double): String =
    if (value == value.toInt().toDouble()) value.toInt().toString() else String.format(java.util.Locale.US, "%.1f", value)
