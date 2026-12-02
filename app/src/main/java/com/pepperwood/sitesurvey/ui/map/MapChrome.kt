package com.pepperwood.sitesurvey.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.pepperwood.sitesurvey.domain.map.ImagePoint
import com.pepperwood.sitesurvey.ui.theme.Band24
import com.pepperwood.sitesurvey.ui.theme.Band5
import com.pepperwood.sitesurvey.ui.theme.YouAreHere

@Composable
fun MapChrome(
    caption: String,
    shown: String,
    mode: MapMode,
    calibrating: Boolean,
    onLayer: (String) -> Unit,
    onMode: (MapMode) -> Unit,
    onImport: () -> Unit,
    onHere: () -> Unit,
    modifier: Modifier = Modifier,
    map: @Composable BoxScope.() -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Column(modifier.background(MaterialTheme.colorScheme.background)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            map()
            if (caption.isNotBlank()) {
                Surface(
                    Modifier.align(Alignment.TopCenter).padding(12.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    tonalElevation = 3.dp,
                ) {
                    Text(
                        caption,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 2,
                    )
                }
            }
            MapLegend(Modifier.align(Alignment.BottomStart).padding(12.dp))
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MapMode.entries.forEach { entry ->
                    FilterChip(
                        selected = mode == entry,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onMode(entry)
                        },
                        label = { Text(entry.name.lowercase()) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
                TextButton(onClick = onImport, modifier = Modifier.heightIn(min = 48.dp)) { Text("Import") }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                layers.forEach { layer ->
                    FilterChip(
                        selected = shown == layer.id,
                        onClick = { onLayer(layer.id) },
                        label = { Text(layer.title) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onHere()
                },
                enabled = !calibrating,
                modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).testTag("im-here"),
                shape = MaterialTheme.shapes.extraLarge,
            ) {
                Text(if (calibrating) "Hold still" else "I'm here")
            }
        }
    }
}

@Composable
fun MapLegend(modifier: Modifier = Modifier) {
    Surface(
        modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
        tonalElevation = 4.dp,
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            LegendRow(Band24, "2.4 GHz")
            LegendRow(Band5, "5 GHz")
            LegendRow(YouAreHere, "You are here")
        }
    }
}

@Composable
private fun LegendRow(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(12.dp).clip(RoundedCornerShape(50)).background(color))
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

fun DrawScope.drawSurveyMapContent(
    bitmap: ImageBitmap?,
    pins: List<Pin>,
    here: Here?,
    scaleMarks: List<ImagePoint>,
    pulse: Float,
) {
    val image = bitmap ?: return
    drawImage(image)
    here?.let { mark ->
        val center = Offset(mark.x, mark.y)
        val halo = mark.radiusPx.coerceAtLeast(28f) * (0.75f + 0.35f * pulse)
        drawCircle(YouAreHere.copy(alpha = 0.18f), radius = halo, center = center)
        drawCircle(YouAreHere.copy(alpha = 0.35f), radius = halo * 0.55f, center = center)
        drawCircle(YouAreHere, radius = 11f * (0.85f + 0.15f * pulse), center = center)
        drawCircle(Color.White, radius = 11f, center = center, style = Stroke(width = 3f))
    }
    pins.forEach { pin -> drawAccessPin(pin) }
    scaleMarks.forEach { mark ->
        drawCircle(Color(0xFF2E7D32), radius = 8f, center = Offset(mark.x.toFloat(), mark.y.toFloat()))
    }
}

private fun DrawScope.drawAccessPin(pin: Pin) {
    val center = Offset(pin.x, pin.y)
    val radius = 18f
    drawCircle(Band5, radius = radius, center = center)
    drawArc(
        color = Band24,
        startAngle = 90f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset(center.x - radius, center.y - radius),
        size = Size(radius * 2, radius * 2),
    )
    drawCircle(Color.White, radius = radius, center = center, style = Stroke(width = 3f))
    if (pin.name.isNotBlank()) {
        val paint = android.graphics.Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = 36f
            textAlign = android.graphics.Paint.Align.CENTER
            isAntiAlias = true
            isFakeBoldText = true
            setShadowLayer(6f, 0f, 0f, android.graphics.Color.BLACK)
        }
        drawContext.canvas.nativeCanvas.drawText(pin.name, center.x, center.y - 26f, paint)
    }
}
