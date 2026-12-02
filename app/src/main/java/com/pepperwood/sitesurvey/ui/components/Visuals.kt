package com.pepperwood.sitesurvey.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pepperwood.sitesurvey.domain.wifi.SignalBand
import com.pepperwood.sitesurvey.domain.wifi.SignalScale
import com.pepperwood.sitesurvey.ui.theme.Band24
import com.pepperwood.sitesurvey.ui.theme.Band5
import com.pepperwood.sitesurvey.ui.theme.Band6
import com.pepperwood.sitesurvey.ui.theme.OnBand24
import com.pepperwood.sitesurvey.ui.theme.OnBand5
import com.pepperwood.sitesurvey.ui.theme.OnBand6

fun rssiFraction(rssiDbm: Int): Float = ((rssiDbm + 100) / 70f).coerceIn(0f, 1f)

fun signalWord(rssiDbm: Int): String = when (SignalScale.bandOf(rssiDbm)) {
    SignalBand.STRONG -> "Strong"
    SignalBand.FAIR -> "Fair"
    SignalBand.DEAD -> "Weak"
}

fun initialsOf(name: String): String {
    val digit = name.takeLastWhile { it.isDigit() }
    val letters = name.filter { it.isLetter() }.take(2)
    val combined = (letters + digit).ifBlank { name.take(2) }
    return combined.take(3).uppercase()
}

@Composable
fun rssiColor(rssi: Int): Color = when (SignalScale.bandOf(rssi)) {
    SignalBand.STRONG -> MaterialTheme.colorScheme.primary
    SignalBand.FAIR -> MaterialTheme.colorScheme.secondary
    SignalBand.DEAD -> MaterialTheme.colorScheme.error
}

@Composable
fun RssiGauge(rssi: Int, modifier: Modifier = Modifier, label: String = "$rssi dBm") {
    val fraction = rssiFraction(rssi)
    val sweep = remember { Animatable(fraction) }
    LaunchedEffect(fraction) { sweep.animateTo(fraction, tween(450)) }
    val color = rssiColor(rssi)
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val description = "$label, ${signalWord(rssi)}"
    Box(
        modifier.size(72.dp).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = 8.dp.toPx()
            val arc = Size(size.minDimension - stroke, size.minDimension - stroke)
            val topLeft = Offset(stroke / 2f, stroke / 2f)
            drawArc(track, 140f, 260f, false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Round))
            drawArc(color, 140f, 260f * sweep.value, false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "$rssi",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = color,
            )
            Text("dBm", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SignalBars(rssi: Int, modifier: Modifier = Modifier) {
    val lit = (rssiFraction(rssi) * 4f).toInt().coerceIn(0, 4).let { if (rssi > -100 && it == 0) 1 else it }
    val color = rssiColor(rssi)
    val off = MaterialTheme.colorScheme.surfaceContainerHighest
    Row(
        modifier.height(28.dp).semantics { contentDescription = "Signal bars, ${signalWord(rssi)}" },
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        repeat(4) { index ->
            Box(
                Modifier
                    .width(6.dp)
                    .height((10 + index * 5).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (index < lit) color else off),
            )
        }
    }
}

@Composable
fun Sparkline(values: List<Int>, modifier: Modifier = Modifier) {
    if (values.size < 2) return
    val color = rssiColor(values.last())
    Canvas(
        modifier
            .height(28.dp)
            .fillMaxWidth()
            .semantics { contentDescription = "Recent signal, ${values.last()} dBm" },
    ) {
        val minV = (values.min() - 2).toFloat()
        val maxV = (values.max() + 2).toFloat()
        val span = (maxV - minV).coerceAtLeast(1f)
        val step = size.width / (values.size - 1).coerceAtLeast(1)
        val points = values.mapIndexed { index, value ->
            Offset(index * step, size.height - ((value - minV) / span) * size.height)
        }
        for (i in 0 until points.lastIndex) {
            drawLine(color, points[i], points[i + 1], strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
        }
        drawCircle(color, radius = 3.5.dp.toPx(), center = points.last())
    }
}

@Composable
fun BandChip(band: String, modifier: Modifier = Modifier) {
    val (bg, fg, label) = when (band) {
        "2.4" -> Triple(Band24, OnBand24, "2.4G")
        "5" -> Triple(Band5, OnBand5, "5G")
        "6" -> Triple(Band6, OnBand6, "6G")
        else -> Triple(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface, "Other")
    }
    Surface(
        modifier = modifier.heightIn(min = 32.dp),
        color = bg,
        contentColor = fg,
        shape = RoundedCornerShape(50),
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
fun StatusPill(
    text: String,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
) {
    Surface(modifier.heightIn(min = 32.dp), color = container, contentColor = content, shape = RoundedCornerShape(50)) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ApAvatar(name: String, modifier: Modifier = Modifier) {
    val palette = listOf(
        MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer,
        MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer,
        MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer,
    )
    val (bg, fg) = palette[name.hashCode().mod(palette.size).let { if (it < 0) it + palette.size else it }]
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(bg)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        Text(initialsOf(name), style = MaterialTheme.typography.titleSmall, color = fg, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun AlertCard(
    title: String,
    action: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    tone: Color = MaterialTheme.colorScheme.error,
    onTone: Color = MaterialTheme.colorScheme.onError,
) {
    Surface(
        modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 2.dp,
        shadowElevation = 1.dp,
    ) {
        Row(
            Modifier.heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(tone))
            Spacer(Modifier.width(12.dp))
            Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 2)
            Surface(
                onClick = onAction,
                shape = RoundedCornerShape(50),
                color = tone,
                contentColor = onTone,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(action, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun surveyCardColors(connected: Boolean) = CardDefaults.cardColors(
    containerColor = if (connected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    },
    contentColor = if (connected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    },
)
