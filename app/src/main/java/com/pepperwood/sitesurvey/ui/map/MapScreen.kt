package com.pepperwood.sitesurvey.ui.map

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pepperwood.sitesurvey.SurveyApplication
import com.pepperwood.sitesurvey.data.db.ApRegistryEntity
import com.pepperwood.sitesurvey.data.db.GeoAnchorEntity
import com.pepperwood.sitesurvey.data.db.MapLayerEntity
import com.pepperwood.sitesurvey.data.db.RttMeasurementEntity
import com.pepperwood.sitesurvey.data.location.LocationReader
import com.pepperwood.sitesurvey.data.rtt.RttRanger
import com.pepperwood.sitesurvey.data.wifi.ScanCycle
import com.pepperwood.sitesurvey.data.wifi.WifiScanClient
import com.pepperwood.sitesurvey.data.repo.SurveyRepository
import com.pepperwood.sitesurvey.domain.map.GeoAnchor
import com.pepperwood.sitesurvey.domain.map.ImageAnchor
import com.pepperwood.sitesurvey.domain.map.ImagePoint
import com.pepperwood.sitesurvey.domain.map.LatLon
import com.pepperwood.sitesurvey.domain.map.PlanPoint
import com.pepperwood.sitesurvey.domain.map.PlanScale
import com.pepperwood.sitesurvey.domain.map.fitGeoFrame
import com.pepperwood.sitesurvey.domain.map.fitImageGeoFrame
import com.pepperwood.sitesurvey.domain.position.ApAnchor
import com.pepperwood.sitesurvey.domain.position.RttCalibration
import com.pepperwood.sitesurvey.domain.position.FilterMeasurement
import com.pepperwood.sitesurvey.domain.position.Particle
import com.pepperwood.sitesurvey.domain.position.ParticleFilter
import com.pepperwood.sitesurvey.domain.wifi.normalizeBssid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.hypot

enum class MapMode { MOVE, SCALE, ANCHOR, PINS }

private data class ShownLayer(val id: String, val asset: String?, val title: String)

private val layers = listOf(
    ShownLayer("floorplan", "maps/floorplan_marked.png", "Floor plan"),
    ShownLayer("floorplan_site", "maps/floorplan_site.png", "Site plan"),
    ShownLayer("satellite_close", "maps/satellite_close.jpg", "Yard"),
    ShownLayer("satellite_wide", "maps/satellite_wide.jpg", "Paddock"),
    ShownLayer(SurveyRepository.IMPORT_LAYER, null, "Imported"),
)

@Composable
fun MapScreen(contentPadding: androidx.compose.foundation.layout.PaddingValues) {
    val context = LocalContext.current
    val app = context.applicationContext as SurveyApplication
    val vm: MapViewModel = viewModel(factory = MapViewModel.factory(app))
    val ui by vm.ui.collectAsState()
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var distanceText by remember { mutableStateOf("5") }
    var askDistance by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) vm.import(context, uri)
    }
    if (askDistance) {
        AlertDialog(
            onDismissRequest = { askDistance = false },
            title = { Text("Distance between the taps") },
            text = {
                OutlinedTextField(distanceText, { distanceText = it }, label = { Text("Metres") })
            },
            confirmButton = {
                TextButton(onClick = {
                    distanceText.toDoubleOrNull()?.let { vm.commitScale(it) }
                    askDistance = false
                }) { Text("Set scale") }
            },
            dismissButton = { TextButton(onClick = { askDistance = false }) { Text("Cancel") } },
        )
    }
    Column(Modifier.fillMaxSize().padding(contentPadding)) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            layers.forEach { layer ->
                FilterChip(
                    selected = ui.shown == layer.id || (layer.id == "floorplan_site" && ui.shown == "floorplan_site"),
                    onClick = { vm.show(layer.id) },
                    label = { Text(layer.title) },
                )
            }
        }
        Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MapMode.entries.forEach { mode ->
                FilterChip(selected = ui.mode == mode, onClick = { vm.setMode(mode) }, label = { Text(mode.name.lowercase()) })
            }
            TextButton(onClick = { picker.launch("image/*") }) { Text("Import") }
        }
        Text(
            ui.caption,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
        Canvas(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(ui.mode, ui.bitmap) {
                    if (ui.mode == MapMode.MOVE) {
                        detectTransformGestures { _, panChange, zoomChange, _ ->
                            zoom = (zoom * zoomChange).coerceIn(0.4f, 6f)
                            pan += panChange
                        }
                    }
                }
                .pointerInput(ui.mode, ui.waitingForSpot, ui.bitmap, zoom, pan) {
                    if (ui.waitingForSpot) {
                        detectTapGestures { offset ->
                            val image = toImage(offset, pan, zoom) ?: return@detectTapGestures
                            vm.tapHere(image.x, image.y, context)
                        }
                    } else if (ui.mode == MapMode.SCALE || ui.mode == MapMode.ANCHOR) {
                        detectTapGestures { offset ->
                            val image = toImage(offset, pan, zoom) ?: return@detectTapGestures
                            if (ui.mode == MapMode.SCALE) vm.tapScale(image.x, image.y) { askDistance = true }
                            else vm.tapAnchor(image.x, image.y)
                        }
                    } else if (ui.mode == MapMode.PINS) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                val image = toImage(offset, pan, zoom) ?: return@detectDragGestures
                                vm.beginPinDrag(image.x, image.y)
                            },
                            onDrag = { change, drag ->
                                change.consume()
                                vm.dragPin((drag.x / zoom).toDouble(), (drag.y / zoom).toDouble())
                            },
                            onDragEnd = { vm.endPinDrag() },
                        )
                    }
                },
        ) {
            val bitmap = ui.bitmap ?: return@Canvas
            drawContext.canvas.save()
            drawContext.canvas.translate(pan.x, pan.y)
            drawContext.canvas.scale(zoom, zoom)
            drawImage(bitmap)
            ui.here?.let { here ->
                drawCircle(Color(0x553498DB), radius = here.radiusPx, center = Offset(here.x, here.y))
                drawCircle(Color(0xFF1565C0), radius = 8f, center = Offset(here.x, here.y))
            }
            ui.pins.forEach { pin ->
                drawCircle(Color(0xFFC62828), radius = 7f, center = Offset(pin.x, pin.y))
                drawCircle(Color.White, radius = 7f, center = Offset(pin.x, pin.y), style = Stroke(width = 2f))
            }
            ui.scaleMarks.forEach { mark ->
                drawCircle(Color(0xFF2E7D32), radius = 6f, center = Offset(mark.x.toFloat(), mark.y.toFloat()))
            }
            drawContext.canvas.restore()
        }
        Button(
            onClick = vm::armHere,
            enabled = !ui.calibrating,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(12.dp),
        ) {
            Text(if (ui.calibrating) "Hold still" else "I'm here")
        }
    }
}

private fun signalDone(context: android.content.Context) {
    val vibrator = if (android.os.Build.VERSION.SDK_INT >= 31) {
        context.getSystemService(android.os.VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(android.os.Vibrator::class.java)
    }
    vibrator?.vibrate(android.os.VibrationEffect.createOneShot(300, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
    android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION, 100).apply {
        startTone(android.media.ToneGenerator.TONE_PROP_ACK, 400)
    }
}

private fun toImage(offset: Offset, pan: Offset, zoom: Float): ImagePoint? {
    if (zoom == 0f) return null
    return ImagePoint(((offset.x - pan.x) / zoom).toDouble(), ((offset.y - pan.y) / zoom).toDouble())
}

data class Pin(val id: Long, val x: Float, val y: Float)
data class Here(val x: Float, val y: Float, val radiusPx: Float)

data class MapUi(
    val shown: String = "floorplan",
    val mode: MapMode = MapMode.MOVE,
    val bitmap: androidx.compose.ui.graphics.ImageBitmap? = null,
    val pins: List<Pin> = emptyList(),
    val here: Here? = null,
    val scaleMarks: List<ImagePoint> = emptyList(),
    val caption: String = "",
    val waitingForSpot: Boolean = false,
    val calibrating: Boolean = false,
)

class MapViewModel(private val app: SurveyApplication) : ViewModel() {
    private val repository = app.container.repository
    private val location = LocationReader(app)
    private val scanner = WifiScanClient(app)
    private val ranger = RttRanger(app)
    private val waitingForSpot = MutableStateFlow(false)
    private val calibrating = MutableStateFlow(false)
    private val shown = MutableStateFlow("floorplan")
    private val mode = MutableStateFlow(MapMode.MOVE)
    private val bitmap = MutableStateFlow<androidx.compose.ui.graphics.ImageBitmap?>(null)
    private val scaleTap = MutableStateFlow<ImagePoint?>(null)
    private var dragging: Long? = null
    private var dragX = 0.0
    private var dragY = 0.0
    val ui = MutableStateFlow(MapUi())

    init {
        location.start()
        viewModelScope.launch { reloadBitmap() }
        viewModelScope.launch {
            combine(
                shown,
                mode,
                repository.observeLayers(),
                repository.observeAps(),
                repository.observeRecentRtt(),
            ) { layer, mapMode, layers, aps, rtt ->
                FrameInputs(layer, mapMode, layers, aps, rtt)
            }.collect { inputs ->
                publish(inputs)
            }
        }
    }

    fun show(id: String) {
        shown.value = if (id == "floorplan_site") "floorplan_site" else id
        viewModelScope.launch { reloadBitmap() }
    }

    fun setMode(value: MapMode) {
        mode.value = value
        if (value != MapMode.SCALE) scaleTap.value = null
    }

    fun tapScale(x: Double, y: Double, askDistance: () -> Unit) {
        val first = scaleTap.value
        if (first == null) {
            scaleTap.value = ImagePoint(x, y)
            return
        }
        scaleTap.value = ImagePoint(x, y)
        pendingScale = first to ImagePoint(x, y)
        askDistance()
    }

    private var pendingScale: Pair<ImagePoint, ImagePoint>? = null

    fun commitScale(distanceM: Double) {
        val pair = pendingScale ?: return
        val layer = calibrationLayer()
        val image = bitmap.value ?: return
        viewModelScope.launch {
            repository.saveScale(layer, pair.first.x, pair.first.y, pair.second.x, pair.second.y, distanceM, image.width, image.height)
            scaleTap.value = null
            pendingScale = null
        }
    }

    fun armHere() {
        waitingForSpot.value = true
        ui.value = ui.value.copy(
            waitingForSpot = true,
            caption = "Stop. Tap your spot on the map. You do not need to be under an access point.",
        )
    }

    fun tapHere(x: Double, y: Double, context: android.content.Context) {
        if (!waitingForSpot.value || calibrating.value) return
        waitingForSpot.value = false
        ui.value = ui.value.copy(waitingForSpot = false)
        viewModelScope.launch { captureHere(x, y, context) }
    }

    private suspend fun captureHere(x: Double, y: Double, context: android.content.Context) {
        val settings = app.container.settings
        val floor = app.container.database.maps().layer(SurveyRepository.FLOORPLAN_LAYER)
        val metres = floor?.metresPerPixel
        val height = floor?.imageHeight ?: 0
        if (metres == null || height <= 0) {
            ui.value = ui.value.copy(caption = "Set the floor-plan scale before calibrating.")
            return
        }
        val scale = PlanScale(metres, floor.imageWidth.toDouble(), height.toDouble())
        val plan = scale.toPlan(ImagePoint(x, y))
        val phoneZ = settings.phoneHeightM
        val aps = app.container.database.aps().list()
        val targets = aps.filter { it.xM != null && it.yM != null }
        if (targets.isEmpty()) {
            ui.value = ui.value.copy(caption = "Access points need map positions before a slant can be computed.")
            return
        }
        calibrating.value = true
        ui.value = ui.value.copy(calibrating = true, caption = "Hold still.")
        val seconds = if (settings.handsFree) settings.handsFreeSeconds else 0
        val deadline = System.currentTimeMillis() + seconds * 1000L
        val samples = mutableMapOf<String, MutableList<Int>>()
        val names = mutableMapOf<String, String?>()
        do {
            val remaining = ((deadline - System.currentTimeMillis()) / 1000L).coerceAtLeast(0)
            ui.value = ui.value.copy(caption = if (seconds == 0) "Measuring." else "Hold still… ${remaining}s")
            val fresh = when (val cycle = scanner.scan()) {
                is ScanCycle.Fresh -> cycle.readings.filter { it.raw.is80211mcResponder }
                else -> emptyList()
            }
            if (fresh.isNotEmpty()) {
                val attempts = ranger.range(fresh.map { it.platform }, oneSided = false)
                attempts.forEach { attempt ->
                    if (attempt.success && !attempt.oneSided && attempt.distanceMm != null) {
                        samples.getOrPut(attempt.bssid) { mutableListOf() }.add(attempt.distanceMm)
                        names[attempt.bssid] = attempt.apName
                    }
                }
            }
        } while (settings.handsFree && System.currentTimeMillis() < deadline)
        var saved = 0
        samples.forEach { (bssid, distances) ->
            val mean = distances.average()
            val std = if (distances.size >= 2) {
                val variance = distances.sumOf { (it - mean) * (it - mean) } / (distances.size - 1)
                kotlin.math.sqrt(variance) / 1000.0
            } else {
                null
            }
            val ap = targets.firstOrNull { bssid in listOfNotNull(it.bssid1, it.bssid2, it.bssid3).map { raw -> raw.lowercase() } }
                ?: return@forEach
            val truth = RttCalibration.trueSlantFromPlan(plan.x, plan.y, phoneZ, ap.xM!!, ap.yM!!, ap.zM)
            val fitted = repository.recordRttCapture(
                bssid = bssid,
                apName = names[bssid] ?: ap.name,
                measuredM = mean / 1000.0,
                trueSlantM = truth,
                stdDevM = std ?: Double.MAX_VALUE,
                successes = distances.size,
                phoneHeightM = phoneZ,
            )
            if (fitted != null) saved += 1
        }
        signalDone(context)
        calibrating.value = false
        ui.value = ui.value.copy(
            calibrating = false,
            caption = "Done. Saved $saved capture${if (saved == 1) "" else "s"} from this spot.",
        )
    }

    fun tapAnchor(x: Double, y: Double) {
        val fix = location.fix() ?: return
        val lat = fix.lat ?: return
        val lon = fix.lon ?: return
        viewModelScope.launch { repository.addAnchor(calibrationLayer(), x, y, lat, lon) }
    }

    fun beginPinDrag(x: Double, y: Double) {
        val pin = ui.value.pins.minByOrNull { hypot((it.x - x).toDouble(), (it.y - y).toDouble()) } ?: return
        if (hypot((pin.x - x).toDouble(), (pin.y - y).toDouble()) > 40.0) return
        dragging = pin.id
        dragX = pin.x.toDouble()
        dragY = pin.y.toDouble()
    }

    fun dragPin(dx: Double, dy: Double) {
        if (dragging == null) return
        dragX += dx
        dragY += dy
    }

    fun endPinDrag() {
        val id = dragging ?: return
        dragging = null
        val image = bitmap.value ?: return
        val layer = repositoryLayer()
        viewModelScope.launch {
            val metres = uiScale()?.metresPerPixel
            repository.moveAp(id, dragX, dragY, image.width, image.height, if (layer == SurveyRepository.FLOORPLAN_LAYER) metres else null)
        }
    }

    fun import(context: android.content.Context, uri: Uri) {
        viewModelScope.launch {
            val dir = File(context.filesDir, "maps").apply { mkdirs() }
            val dest = File(dir, "import.jpg")
            context.contentResolver.openInputStream(uri)?.use { input -> dest.outputStream().use { input.copyTo(it) } }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(dest.path, bounds)
            repository.setImport(dest.path, bounds.outWidth, bounds.outHeight)
            shown.value = SurveyRepository.IMPORT_LAYER
            reloadBitmap()
        }
    }

    private suspend fun reloadBitmap() {
        val id = shown.value
        val layer = layers.firstOrNull { it.id == id }
        val bmp = when {
            id == SurveyRepository.IMPORT_LAYER -> {
                val path = repository.observeLayers().let { null }
                val stored = app.container.repository.let { repository }
                val entity = storedLayer(SurveyRepository.IMPORT_LAYER)
                entity?.importPath?.let { pathName ->
                    BitmapFactory.decodeFile(pathName)?.asImageBitmap()
                }
            }
            layer?.asset != null -> app.assets.open(layer.asset).use { BitmapFactory.decodeStream(it).asImageBitmap() }
            else -> null
        }
        bitmap.value = bmp
    }

    private suspend fun storedLayer(id: String): MapLayerEntity? = app.container.database.maps().layer(id)

    private fun calibrationLayer(): String = when (shown.value) {
        "floorplan", "floorplan_site" -> SurveyRepository.FLOORPLAN_LAYER
        else -> shown.value
    }

    private fun repositoryLayer(): String = calibrationLayer()

    private fun uiScale(): PlanScale? = null

    private suspend fun publish(inputs: FrameInputs) {
        val image = bitmap.value
        val floor = inputs.layers.firstOrNull { it.id == SurveyRepository.FLOORPLAN_LAYER }
        val scale = floor?.metresPerPixel?.let { PlanScale(it, floor.imageWidth.toDouble(), floor.imageHeight.toDouble()) }
        val floorAnchors = app.container.database.maps().anchors(SurveyRepository.FLOORPLAN_LAYER)
        val activeAnchors = app.container.database.maps().anchors(calibrationLayer())
        val floorGeo = if (scale != null && floorAnchors.size >= 2) {
            runCatching {
                fitGeoFrame(floorAnchors.map { anchor ->
                    GeoAnchor(scale.toPlan(ImagePoint(anchor.imageX, anchor.imageY)), LatLon(anchor.lat, anchor.lon))
                })
            }.getOrNull()
        } else {
            null
        }
        val imageGeo = if (calibrationLayer() != SurveyRepository.FLOORPLAN_LAYER && activeAnchors.size >= 2) {
            runCatching {
                fitImageGeoFrame(activeAnchors.map { ImageAnchor(ImagePoint(it.imageX, it.imageY), LatLon(it.lat, it.lon)) })
            }.getOrNull()
        } else {
            null
        }
        val pins = inputs.aps.mapNotNull { ap -> pinFor(ap, scale, floorGeo, imageGeo) }
        val here = hereDot(inputs, scale, floorGeo, imageGeo, inputs.aps)
        val marks = buildList {
            floor?.scaleAx?.let { ax -> floor.scaleAy?.let { ay -> add(ImagePoint(ax, ay)) } }
            scaleTap.value?.let { add(it) }
        }
        val caption = buildString {
            append(if (scale == null) "Scale not set. " else "Scale ${"%.3f".format(scale.metresPerPixel)} m/px. ")
            append("${activeAnchors.size} GPS anchors on this layer. ")
            if (floorGeo == null) append("Add two anchors on the floor plan to place GPS. ")
            here?.let { append("You are here, uncertainty drawn in blue.") }
        }
        ui.value = MapUi(
            inputs.shown,
            inputs.mode,
            image,
            pins,
            here,
            marks,
            caption,
            waitingForSpot.value,
            calibrating.value,
        )
    }

    private fun pinFor(
        ap: ApRegistryEntity,
        scale: PlanScale?,
        floorGeo: com.pepperwood.sitesurvey.domain.map.GeoFrame?,
        imageGeo: com.pepperwood.sitesurvey.domain.map.ImageGeoFrame?,
    ): Pin? {
        val onFloor = calibrationLayer() == SurveyRepository.FLOORPLAN_LAYER
        if (onFloor) {
            val x = ap.imageX
            val y = ap.imageY
            if (x != null && y != null) return Pin(ap.id, x.toFloat(), y.toFloat())
            if (scale != null && ap.xM != null && ap.yM != null) {
                val pixel = scale.toImage(PlanPoint(ap.xM, ap.yM))
                return Pin(ap.id, pixel.x.toFloat(), pixel.y.toFloat())
            }
            return null
        }
        if (scale == null || floorGeo == null || imageGeo == null || ap.xM == null || ap.yM == null) return null
        val pixel = imageGeo.toImage(floorGeo.toLatLon(PlanPoint(ap.xM, ap.yM)))
        return Pin(ap.id, pixel.x.toFloat(), pixel.y.toFloat())
    }

    private fun hereDot(
        inputs: FrameInputs,
        scale: PlanScale?,
        floorGeo: com.pepperwood.sitesurvey.domain.map.GeoFrame?,
        imageGeo: com.pepperwood.sitesurvey.domain.map.ImageGeoFrame?,
        aps: List<ApRegistryEntity>,
    ): Here? {
        if (scale == null) return null
        val phoneZ = app.container.settings.phoneHeightM
        val anchors = aps.flatMap { ap ->
            if (ap.xM == null || ap.yM == null) emptyList()
            else listOfNotNull(ap.bssid1, ap.bssid2, ap.bssid3).mapNotNull { raw ->
                normalizeBssid(raw)?.let { ApAnchor(ap.name, it, ap.xM, ap.yM, ap.zM) }
            }
        }.associateBy { it.bssid }
        val ranges = inputs.rtt.mapNotNull { row ->
            val mm = row.correctedDistanceMm ?: return@mapNotNull null
            val sigma = (row.sigmaMm ?: return@mapNotNull null) / 1000.0
            if (row.bssid !in anchors) return@mapNotNull null
            FilterMeasurement.Rtt(row.bssid, mm / 1000.0, sigma)
        }.distinctBy { it.bssid }
        val gpsPlan = location.fix()?.let { fix ->
            val lat = fix.lat ?: return@let null
            val lon = fix.lon ?: return@let null
            floorGeo?.toPlan(LatLon(lat, lon))?.let { plan ->
                FilterMeasurement.PlanGps(plan.x, plan.y, (fix.posSigmaM ?: 8.0).coerceAtLeast(1.0))
            }
        }
        val measurements = ranges + listOfNotNull(gpsPlan)
        if (measurements.isEmpty()) return null
        val seed = if (gpsPlan != null) {
            List(60) { i ->
                val angle = i * 0.45
                Particle(gpsPlan.x + kotlin.math.cos(angle) * (i % 5), gpsPlan.y + kotlin.math.sin(angle) * (i % 5), phoneZ, 1.0)
            }
        } else {
            val xs = anchors.values.map { it.x }
            val ys = anchors.values.map { it.y }
            if (xs.isEmpty()) return null
            List(80) { i ->
                Particle(
                    x = xs.min() + (xs.max() - xs.min() + 8) * ((i * 17) % 10) / 9.0 - 4,
                    y = ys.min() + (ys.max() - ys.min() + 8) * ((i * 13) % 10) / 9.0 - 4,
                    z = phoneZ,
                    weight = 1.0,
                )
            }
        }
        val estimate = ParticleFilter(seed).apply { update(measurements, anchors) }.estimate() ?: return null
        val pixel = if (calibrationLayer() == SurveyRepository.FLOORPLAN_LAYER) {
            scale.toImage(PlanPoint(estimate.x, estimate.y))
        } else {
            val geo = floorGeo ?: return null
            val sat = imageGeo ?: return null
            sat.toImage(geo.toLatLon(PlanPoint(estimate.x, estimate.y)))
        }
        val radius = (estimate.sigmaM / scale.metresPerPixel).toFloat().coerceIn(8f, 400f)
        return Here(pixel.x.toFloat(), pixel.y.toFloat(), radius)
    }

    override fun onCleared() {
        location.stop()
        scanner.close()
        ranger.close()
        super.onCleared()
    }

    companion object {
        fun factory(app: SurveyApplication) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = MapViewModel(app) as T
        }
    }
}

private data class FrameInputs(
    val shown: String,
    val mode: MapMode,
    val layers: List<MapLayerEntity>,
    val aps: List<ApRegistryEntity>,
    val rtt: List<RttMeasurementEntity>,
)
