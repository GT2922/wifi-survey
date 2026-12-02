package com.pepperwood.sitesurvey.data.repo

import android.content.Context
import com.pepperwood.sitesurvey.BuildConfig
import com.pepperwood.sitesurvey.data.db.ApRegistryEntity
import com.pepperwood.sitesurvey.data.db.GeoAnchorEntity
import com.pepperwood.sitesurvey.data.db.MapLayerEntity
import com.pepperwood.sitesurvey.data.db.RttMeasurementEntity
import com.pepperwood.sitesurvey.data.db.RunEntity
import com.pepperwood.sitesurvey.data.db.RunSummary
import com.pepperwood.sitesurvey.data.db.ScanEntity
import com.pepperwood.sitesurvey.data.db.ScanResultEntity
import com.pepperwood.sitesurvey.data.db.SurveyDatabase
import com.pepperwood.sitesurvey.data.rtt.RttAttempt
import com.pepperwood.sitesurvey.domain.export.CsvExporter
import com.pepperwood.sitesurvey.domain.export.CsvResult
import com.pepperwood.sitesurvey.domain.export.CsvScanPosition
import com.pepperwood.sitesurvey.domain.export.assembleRows
import com.pepperwood.sitesurvey.domain.model.KnownAp
import com.pepperwood.sitesurvey.domain.model.LatestScan
import com.pepperwood.sitesurvey.domain.model.ScanBundle
import com.pepperwood.sitesurvey.domain.model.SurveyReading
import com.pepperwood.sitesurvey.domain.model.parseReadings
import com.pepperwood.sitesurvey.domain.registry.ApRegistryDocument
import com.pepperwood.sitesurvey.domain.registry.ApRegistryParser
import com.pepperwood.sitesurvey.domain.registry.ApWrite
import com.pepperwood.sitesurvey.domain.registry.SeededAp
import com.pepperwood.sitesurvey.data.db.RttCaptureEntity
import com.pepperwood.sitesurvey.data.db.RttModelEntity
import com.pepperwood.sitesurvey.domain.position.RangeAffine
import com.pepperwood.sitesurvey.domain.position.RttCalibration
import com.pepperwood.sitesurvey.domain.position.RttCapture
import com.pepperwood.sitesurvey.domain.sample.SampleSurvey
import com.pepperwood.sitesurvey.domain.wifi.normalizeBssid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class SurveyRepository(
    private val appContext: Context,
    private val database: SurveyDatabase,
) {
    private val runs = database.runs()
    private val scans = database.scans()
    private val aps = database.aps()
    private val rtt = database.rtt()
    private val models = database.models()
    private val captures = database.captures()
    private val maps = database.maps()

    @Volatile
    private var cachedDocument: ApRegistryDocument? = null

    suspend fun seedIfEmpty() = withContext(Dispatchers.IO) {
        if (aps.count() == 0) {
            aps.insertAll(document().accessPoints.map { it.toEntity() })
        }
        ensureFloorplanFrame()
    }

    suspend fun ensureFloorplanFrame() = withContext(Dispatchers.IO) {
        if (maps.layer(FLOORPLAN_LAYER) != null) return@withContext
        maps.upsertLayer(
            MapLayerEntity(
                id = FLOORPLAN_LAYER,
                metresPerPixel = 5.0 / 162.0,
                scaleAx = 29.0,
                scaleAy = 833.0,
                scaleBx = 191.0,
                scaleBy = 833.0,
                scaleDistanceM = 5.0,
                imageWidth = 1434,
                imageHeight = 1014,
            ),
        )
    }

    fun observeLayers(): Flow<List<MapLayerEntity>> = maps.observeLayers()

    fun observeAnchors(layerId: String): Flow<List<GeoAnchorEntity>> = maps.observeAnchors(layerId)

    suspend fun saveScale(layerId: String, ax: Double, ay: Double, bx: Double, by: Double, distanceM: Double, width: Int, height: Int) =
        withContext(Dispatchers.IO) {
            val existing = maps.layer(layerId)
            val metres = com.pepperwood.sitesurvey.domain.map.metresPerPixel(
                com.pepperwood.sitesurvey.domain.map.ImagePoint(ax, ay),
                com.pepperwood.sitesurvey.domain.map.ImagePoint(bx, by),
                distanceM,
            )
            maps.upsertLayer(
                MapLayerEntity(
                    id = layerId,
                    metresPerPixel = metres,
                    scaleAx = ax,
                    scaleAy = ay,
                    scaleBx = bx,
                    scaleBy = by,
                    scaleDistanceM = distanceM,
                    imageWidth = width,
                    imageHeight = height,
                    importPath = existing?.importPath,
                ),
            )
            if (layerId == FLOORPLAN_LAYER) {
                aps.list().forEach { ap ->
                    val ix = ap.imageX ?: return@forEach
                    val iy = ap.imageY ?: return@forEach
                    aps.updatePosition(
                        id = ap.id,
                        xM = ix * metres,
                        yM = (height - iy) * metres,
                        imageX = ix,
                        imageY = iy,
                        approximate = false,
                    )
                }
            }
        }

    suspend fun addAnchor(layerId: String, imageX: Double, imageY: Double, lat: Double, lon: Double) =
        withContext(Dispatchers.IO) {
            maps.insertAnchor(
                GeoAnchorEntity(layerId = layerId, imageX = imageX, imageY = imageY, lat = lat, lon = lon),
            )
        }

    suspend fun deleteAnchor(id: Long) = withContext(Dispatchers.IO) { maps.deleteAnchor(id) }

    suspend fun moveAp(id: Long, imageX: Double, imageY: Double, width: Int, height: Int, metresPerPixel: Double?) =
        withContext(Dispatchers.IO) {
            val xM = metresPerPixel?.let { imageX * it }
            val yM = metresPerPixel?.let { (height - imageY) * it }
            aps.updatePosition(id, xM, yM, imageX, imageY, approximate = metresPerPixel == null)
        }

    suspend fun setImport(path: String, width: Int, height: Int) = withContext(Dispatchers.IO) {
        val existing = maps.layer(IMPORT_LAYER)
        maps.upsertLayer(
            (existing ?: MapLayerEntity(id = IMPORT_LAYER)).copy(
                importPath = path,
                imageWidth = width,
                imageHeight = height,
            ),
        )
    }

    fun observeRecentRtt(): Flow<List<RttMeasurementEntity>> = rtt.observeRecentAccepted(16)

    companion object {
        const val FLOORPLAN_LAYER = "floorplan"
        const val IMPORT_LAYER = "import"
    }

    suspend fun restoreMissingSeed() = withContext(Dispatchers.IO) {
        val existing = aps.list().map { it.name }.toSet()
        val missing = document().accessPoints.filter { it.name !in existing }
        if (missing.isNotEmpty()) aps.insertAll(missing.map { it.toEntity() })
    }

    suspend fun expectedSsids(): List<String> = withContext(Dispatchers.IO) { document().ssids }

    suspend fun fieldNotes(): String = withContext(Dispatchers.IO) { document().fieldNotes }

    fun observeAps(): Flow<List<ApRegistryEntity>> = aps.observe()

    suspend fun knownAps(): List<KnownAp> = withContext(Dispatchers.IO) {
        aps.list().map { it.toKnown() }
    }

    suspend fun saveAp(write: ApWrite) = withContext(Dispatchers.IO) {
        val entity = write.toEntity()
        if (write.id == 0L) aps.insert(entity) else aps.update(entity)
    }

    suspend fun deleteAp(id: Long) = withContext(Dispatchers.IO) { aps.delete(id) }

    fun observeRuns(): Flow<List<RunSummary>> = runs.observeSummaries()

    fun observeRun(id: Long): Flow<RunEntity?> = runs.observe(id)

    suspend fun createRun(name: String, nowEpochMs: Long): Long = withContext(Dispatchers.IO) {
        runs.finishOpen(nowEpochMs)
        runs.insert(
            RunEntity(
                name = name,
                createdAtEpochMs = nowEpochMs,
                deadZoneThresholdDbm = -75,
            ),
        )
    }

    suspend fun finishRun(id: Long, nowEpochMs: Long) = withContext(Dispatchers.IO) {
        runs.finish(id, nowEpochMs)
    }

    suspend fun updateRun(id: Long, name: String, notes: String, deadZoneDbm: Int) =
        withContext(Dispatchers.IO) {
            runs.updateMeta(id, name.trim(), notes.trim(), deadZoneDbm)
        }

    suspend fun deleteRun(id: Long) = withContext(Dispatchers.IO) { runs.delete(id) }

    suspend fun insertBundle(bundle: ScanBundle) = withContext(Dispatchers.IO) {
        val scan = ScanEntity(
            runId = bundle.runId,
            timestampEpochMs = bundle.timestampEpochMs,
            lat = bundle.fix?.lat,
            lon = bundle.fix?.lon,
            xM = null,
            yM = null,
            posSigmaM = bundle.fix?.posSigmaM,
            posSource = bundle.fix?.posSource,
            connectedBssid = bundle.connectedBssid,
            linkMbps = bundle.linkMbps,
            rxLinkMbps = bundle.rxLinkMbps,
            txLinkMbps = bundle.txLinkMbps,
            connectedSsid = bundle.connectedSsid,
            connectedFreqMhz = bundle.connectedFreqMhz,
        )
        val rows = bundle.readings.map { it.toEntity(bundle.runId, bundle.timestampEpochMs) }
        scans.insertScanWithResults(scan, rows)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeLatest(runId: Long): Flow<LatestScan> =
        scans.observeLatestScan(runId).flatMapLatest { scan ->
            if (scan == null) {
                flowOf(LatestScan.empty())
            } else {
                scans.observeResults(scan.id).map { rows ->
                    LatestScan(
                        timestampEpochMs = scan.timestampEpochMs,
                        connectedBssid = scan.connectedBssid,
                        linkMbps = scan.linkMbps,
                        connectedSsid = scan.connectedSsid,
                        lat = scan.lat,
                        lon = scan.lon,
                        posSigmaM = scan.posSigmaM,
                        posSource = scan.posSource,
                        readings = rows.map { it.toReading() },
                    )
                }
            }
        }

    fun observeScanCount(runId: Long): Flow<Int> = scans.observeScanCount(runId)

    suspend fun csvForRun(runId: Long): String = withContext(Dispatchers.IO) {
        val positions = scans.scansForRun(runId).map { it.toCsvPosition() }
        val results = scans.resultsForRun(runId).map { it.toCsvResult() }
        CsvExporter.format(assembleRows(positions, results))
    }

    suspend fun insertRtt(runId: Long?, labSession: String, attempts: List<RttAttempt>) =
        withContext(Dispatchers.IO) {
            if (attempts.isEmpty()) return@withContext
            val now = System.currentTimeMillis()
            val modelByBssid = models.list().associate { it.bssid to it.toAffine() }
            rtt.insertAll(
                attempts.map { attempt ->
                    val model = modelByBssid[attempt.bssid] ?: RttCalibration.prior()
                    val meanM = attempt.distanceMm?.div(1000.0)
                    val stdDevM = attempt.distanceStdDevMm?.div(1000.0)
                    val accepted = attempt.success &&
                        attempt.supports80211mc &&
                        !attempt.oneSided &&
                        meanM != null &&
                        RttCalibration.burstAccepted(attempt.numSuccessful, stdDevM)
                    val correctedMm = meanM?.takeIf { accepted }?.let { (model.apply(it) * 1000.0).toInt() }
                    val sigmaMm = stdDevM?.takeIf { accepted }?.let { (RttCalibration.sigmaM(it, model) * 1000.0).toInt() }
                    RttMeasurementEntity(
                        runId = runId,
                        bssid = attempt.bssid,
                        apName = attempt.apName,
                        timestampEpochMs = now,
                        success = attempt.success,
                        distanceMm = attempt.distanceMm,
                        distanceStdDevMm = attempt.distanceStdDevMm,
                        rssiDbm = attempt.rssiDbm,
                        numAttempted = attempt.numAttempted,
                        numSuccessful = attempt.numSuccessful,
                        oneSided = attempt.oneSided,
                        status = attempt.status,
                        supports80211mc = attempt.supports80211mc,
                        labSession = labSession,
                        modelA = model.a,
                        modelBM = model.bM,
                        correctedDistanceMm = correctedMm,
                        sigmaMm = sigmaMm,
                        filterAccepted = accepted,
                    )
                },
            )
        }

    fun observeModels(): Flow<List<RttModelEntity>> = models.observe()

    /**
     * A calibration tap. [trueSlantM] is the 3D distance from the phone to the AP
     * (plan position plus phone height, or horizontal distance plus heights).
     * Bursts that fail the gate are not stored. Two stored captures refit a and b.
     */
    suspend fun recordRttCapture(
        bssid: String,
        apName: String?,
        measuredM: Double,
        trueSlantM: Double,
        stdDevM: Double,
        successes: Int,
        phoneHeightM: Double,
    ): RangeAffine? = withContext(Dispatchers.IO) {
        if (!RttCalibration.burstAccepted(successes, stdDevM)) return@withContext null
        captures.insert(
            RttCaptureEntity(
                bssid = bssid,
                apName = apName,
                measuredM = measuredM,
                trueSlantM = trueSlantM,
                stdDevM = stdDevM,
                successes = successes,
                phoneHeightM = phoneHeightM,
                createdAtEpochMs = System.currentTimeMillis(),
            ),
        )
        val fitted = RttCalibration.fit(
            captures.forBssid(bssid).map {
                RttCapture(it.measuredM, it.trueSlantM, it.stdDevM, it.successes)
            },
        )
        models.upsert(
            RttModelEntity(
                bssid = bssid,
                apName = apName,
                a = fitted.a,
                bM = fitted.bM,
                captureCount = fitted.captureCount,
                fromPrior = fitted.fromPrior,
                updatedAtEpochMs = System.currentTimeMillis(),
            ),
        )
        fitted
    }

    fun observeRttSession(labSession: String): Flow<List<RttMeasurementEntity>> =
        rtt.observeSession(labSession)

    suspend fun insertSampleRun(): Long = withContext(Dispatchers.IO) {
        check(BuildConfig.DEBUG) { "Sample scans are debug-only." }
        val now = System.currentTimeMillis()
        val id = runs.insert(
            RunEntity(
                name = "Sample (debug)",
                createdAtEpochMs = now,
                endedAtEpochMs = now,
                notes = "Synthetic scan inserted from a debug build. Not a measurement.",
            ),
        )
        val readings = parseReadings(SampleSurvey.rawReadings(), aps.list().map { it.toKnown() }, SampleSurvey.link())
        val link = SampleSurvey.link()
        insertBundle(
            ScanBundle(
                runId = id,
                timestampEpochMs = now,
                fix = null,
                connectedBssid = normalizeBssid(link.bssid),
                linkMbps = link.negotiatedMbps(),
                rxLinkMbps = link.rxMbps,
                txLinkMbps = link.txMbps,
                connectedSsid = link.ssid,
                connectedFreqMhz = link.frequencyMhz,
                readings = readings,
            ),
        )
        id
    }

    private fun document(): ApRegistryDocument {
        cachedDocument?.let { return it }
        val json = appContext.assets.open("ap_registry.json").bufferedReader().use { it.readText() }
        return ApRegistryParser.parse(json).also { cachedDocument = it }
    }
}

private fun SeededAp.toEntity() = ApRegistryEntity(
    name = name,
    model = model,
    bssid1 = bssids.getOrNull(0),
    bssid2 = bssids.getOrNull(1),
    bssid3 = bssids.getOrNull(2),
    aliasBssids = aliasBssids.joinToString(","),
    zM = zM,
    xM = xM,
    yM = yM,
    imageX = imageX,
    imageY = imageY,
    lat = lat,
    lon = lon,
    mount = mount,
    positionConfirmed = positionConfirmed,
    xyApproximate = xyApproximate,
    notes = notes,
    active = active,
    sortOrder = sortOrder,
)

private fun ApWrite.toEntity() = ApRegistryEntity(
    id = id,
    name = name,
    model = model,
    bssid1 = bssid1,
    bssid2 = bssid2,
    bssid3 = bssid3,
    aliasBssids = aliasBssids.joinToString(","),
    zM = zM,
    xM = xM,
    yM = yM,
    mount = mount,
    positionConfirmed = positionConfirmed,
    xyApproximate = xyApproximate,
    notes = notes,
    active = active,
    sortOrder = sortOrder,
)

internal fun ApRegistryEntity.toKnown(): KnownAp {
    val radios = listOfNotNull(bssid1, bssid2, bssid3).mapNotNull { normalizeBssid(it) }.toSet()
    val aliases = aliasBssids.split(',', ' ', '\n').mapNotNull { normalizeBssid(it) }.toSet()
    return KnownAp(
        name = name,
        bssids = radios + aliases,
        aliasBssids = aliases,
        active = active,
        sortOrder = sortOrder,
        zM = zM,
        mount = mount,
    )
}

private fun RttModelEntity.toAffine() = RangeAffine(
    a = a,
    bM = bM,
    captureCount = captureCount,
    fromPrior = fromPrior,
)

private fun SurveyReading.toEntity(runId: Long, timestampEpochMs: Long) = ScanResultEntity(
    scanId = 0,
    runId = runId,
    timestampEpochMs = timestampEpochMs,
    bssid = bssid,
    apName = apName,
    ssid = ssid,
    band = band,
    freqMhz = freqMhz,
    channel = channel,
    widthMhz = widthMhz,
    rssiDbm = rssiDbm,
    noiseDbm = noiseDbm,
    linkMbps = linkMbps,
    connected = connected,
    rttMm = rttMm,
    rttSigmaMm = rttSigmaMm,
    tputMbps = tputMbps,
    pingMs = pingMs,
    is80211mcResponder = is80211mcResponder,
    is80211azNtbResponder = is80211azNtbResponder,
    capabilities = capabilities,
    centerFreq0Mhz = centerFreq0Mhz,
    centerFreq1Mhz = centerFreq1Mhz,
    radioTimestampUs = radioTimestampUs,
    viaAlias = viaAlias,
)

private fun ScanResultEntity.toReading() = SurveyReading(
    bssid = bssid,
    apName = apName,
    ssid = ssid,
    band = band,
    freqMhz = freqMhz,
    channel = channel,
    widthMhz = widthMhz,
    rssiDbm = rssiDbm,
    noiseDbm = noiseDbm,
    linkMbps = linkMbps,
    connected = connected,
    is80211mcResponder = is80211mcResponder,
    is80211azNtbResponder = is80211azNtbResponder,
    capabilities = capabilities,
    centerFreq0Mhz = centerFreq0Mhz,
    centerFreq1Mhz = centerFreq1Mhz,
    radioTimestampUs = radioTimestampUs,
    inRegistry = apName != null,
    viaAlias = viaAlias,
    rttMm = rttMm,
    rttSigmaMm = rttSigmaMm,
    tputMbps = tputMbps,
    pingMs = pingMs,
)

private fun ScanEntity.toCsvPosition() = CsvScanPosition(
    id = id,
    lat = lat,
    lon = lon,
    xM = xM,
    yM = yM,
    posSigmaM = posSigmaM,
    posSource = posSource,
)

private fun ScanResultEntity.toCsvResult() = CsvResult(
    runId = runId,
    scanId = scanId,
    timestampEpochMs = timestampEpochMs,
    bssid = bssid,
    apName = apName,
    ssid = ssid,
    band = band,
    freqMhz = freqMhz,
    channel = channel,
    widthMhz = widthMhz,
    rssiDbm = rssiDbm,
    noiseDbm = noiseDbm,
    linkMbps = linkMbps,
    connected = connected,
    rttMm = rttMm,
    rttSigmaMm = rttSigmaMm,
    tputMbps = tputMbps,
    pingMs = pingMs,
)
