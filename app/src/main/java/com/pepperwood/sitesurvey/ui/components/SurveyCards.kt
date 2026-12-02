package com.pepperwood.sitesurvey.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pepperwood.sitesurvey.domain.model.DisplayGroup
import com.pepperwood.sitesurvey.domain.model.SurveyReading
import com.pepperwood.sitesurvey.domain.model.mountLabel
import com.pepperwood.sitesurvey.domain.model.readingSubtitle
import com.pepperwood.sitesurvey.domain.wifi.SignalBand
import com.pepperwood.sitesurvey.domain.wifi.SignalScale

@Composable
fun BlockingBanner(
    title: String,
    body: String,
    action: String,
    onAction: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium)
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) { Text(action) }
        }
    }
}

@Composable
fun ReadingGroups(groups: List<DisplayGroup>) {
    groups.forEach { group ->
        GroupCard(group)
    }
}

@Composable
private fun GroupCard(group: DisplayGroup) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(group.title, style = MaterialTheme.typography.titleMedium)
            val detail = buildList {
                if (!group.active) add("Inactive")
                val mount = mountLabel(group.mount)
                if (mount.isNotEmpty() && group.zM != null) add("$mount · ${formatMetres(group.zM)} m")
                if (group.rows.isEmpty()) add("Not heard")
            }.joinToString(" · ")
            if (detail.isNotEmpty()) {
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            group.rows.forEach { row -> ReadingRow(row) }
        }
    }
}

@Composable
private fun ReadingRow(row: SurveyReading) {
    val scheme = MaterialTheme.colorScheme
    val container = if (row.connected) scheme.primaryContainer else scheme.surfaceContainerHigh
    val content = if (row.connected) scheme.onPrimaryContainer else scheme.onSurface
    Card(
        colors = CardDefaults.cardColors(containerColor = container, contentColor = content),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "${row.rssiDbm}",
                style = MaterialTheme.typography.titleLarge,
                color = rssiColor(row.rssiDbm),
                fontWeight = FontWeight.SemiBold,
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(readingSubtitle(row))
                Text(row.bssid, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                val tags = buildList {
                    row.ssid?.let { add(it) }
                    if (row.viaAlias) add("Alias")
                    if (row.connected) add("Connected${row.linkMbps?.let { " · $it Mbps" } ?: ""}")
                    if (row.is80211mcResponder) add("802.11mc")
                }
                if (tags.isNotEmpty()) Text(tags.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun rssiColor(rssi: Int): Color = when (SignalScale.bandOf(rssi)) {
    SignalBand.STRONG -> MaterialTheme.colorScheme.primary
    SignalBand.FAIR -> MaterialTheme.colorScheme.secondary
    SignalBand.DEAD -> MaterialTheme.colorScheme.error
}

private fun formatMetres(value: Double): String =
    if (value == value.toInt().toDouble()) value.toInt().toString() else String.format(java.util.Locale.US, "%.1f", value)
