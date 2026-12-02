package com.pepperwood.sitesurvey.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class RunSummary(
    val id: Long,
    val name: String,
    @ColumnInfo(name = "created_at_epoch_ms") val createdAtEpochMs: Long,
    @ColumnInfo(name = "ended_at_epoch_ms") val endedAtEpochMs: Long?,
    @ColumnInfo(name = "dead_zone_threshold_dbm") val deadZoneThresholdDbm: Int,
    @ColumnInfo(name = "scan_count") val scanCount: Int,
    @ColumnInfo(name = "result_count") val resultCount: Int,
)

@Dao
interface RunDao {
    @Insert
    suspend fun insert(run: RunEntity): Long

    @Query(
        """
        SELECT r.id AS id, r.name AS name,
               r.created_at_epoch_ms AS created_at_epoch_ms,
               r.ended_at_epoch_ms AS ended_at_epoch_ms,
               r.dead_zone_threshold_dbm AS dead_zone_threshold_dbm,
               (SELECT COUNT(*) FROM scans s WHERE s.run_id = r.id) AS scan_count,
               (SELECT COUNT(*) FROM scan_results sr WHERE sr.run_id = r.id) AS result_count
        FROM runs r
        ORDER BY r.created_at_epoch_ms DESC
        """,
    )
    fun observeSummaries(): Flow<List<RunSummary>>

    @Query("SELECT * FROM runs WHERE id = :id")
    fun observe(id: Long): Flow<RunEntity?>

    @Query("SELECT * FROM runs WHERE id = :id")
    suspend fun get(id: Long): RunEntity?

    @Query("UPDATE runs SET ended_at_epoch_ms = :now WHERE ended_at_epoch_ms IS NULL")
    suspend fun finishOpen(now: Long)

    @Query("UPDATE runs SET ended_at_epoch_ms = :now WHERE id = :id AND ended_at_epoch_ms IS NULL")
    suspend fun finish(id: Long, now: Long)

    @Query(
        """
        UPDATE runs
        SET name = :name, notes = :notes, dead_zone_threshold_dbm = :threshold
        WHERE id = :id
        """,
    )
    suspend fun updateMeta(id: Long, name: String, notes: String, threshold: Int)

    @Query("DELETE FROM runs WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
abstract class ScanDao {
    @Insert
    abstract suspend fun insertScan(scan: ScanEntity): Long

    @Insert
    abstract suspend fun insertResults(rows: List<ScanResultEntity>)

    @Transaction
    open suspend fun insertScanWithResults(scan: ScanEntity, results: List<ScanResultEntity>) {
        val id = insertScan(scan)
        if (results.isNotEmpty()) {
            insertResults(results.map { it.copy(scanId = id) })
        }
    }

    @Query("SELECT * FROM scans WHERE run_id = :runId ORDER BY timestamp_epoch_ms ASC, id ASC")
    abstract suspend fun scansForRun(runId: Long): List<ScanEntity>

    @Query("SELECT * FROM scan_results WHERE run_id = :runId")
    abstract suspend fun resultsForRun(runId: Long): List<ScanResultEntity>

    @Query(
        """
        SELECT * FROM scans
        WHERE run_id = :runId
        ORDER BY timestamp_epoch_ms DESC, id DESC
        LIMIT 1
        """,
    )
    abstract fun observeLatestScan(runId: Long): Flow<ScanEntity?>

    @Query("SELECT * FROM scan_results WHERE scan_id = :scanId")
    abstract fun observeResults(scanId: Long): Flow<List<ScanResultEntity>>

    @Query("SELECT COUNT(*) FROM scans WHERE run_id = :runId")
    abstract fun observeScanCount(runId: Long): Flow<Int>
}

@Dao
interface ApDao {
    @Query("SELECT COUNT(*) FROM ap_registry")
    suspend fun count(): Int

    @Query("SELECT * FROM ap_registry ORDER BY sort_order ASC, name COLLATE NOCASE ASC")
    fun observe(): Flow<List<ApRegistryEntity>>

    @Query("SELECT * FROM ap_registry ORDER BY sort_order ASC, name COLLATE NOCASE ASC")
    suspend fun list(): List<ApRegistryEntity>

    @Insert
    suspend fun insertAll(rows: List<ApRegistryEntity>)

    @Insert
    suspend fun insert(row: ApRegistryEntity): Long

    @Update
    suspend fun update(row: ApRegistryEntity)

    @Query("DELETE FROM ap_registry WHERE id = :id")
    suspend fun delete(id: Long)

    @Query(
        """
        UPDATE ap_registry
        SET x_m = :xM, y_m = :yM, image_x = :imageX, image_y = :imageY, xy_approximate = :approximate
        WHERE id = :id
        """,
    )
    suspend fun updatePosition(id: Long, xM: Double?, yM: Double?, imageX: Double?, imageY: Double?, approximate: Boolean)
}

@Dao
interface MapDao {
    @Query("SELECT * FROM map_layers")
    fun observeLayers(): Flow<List<MapLayerEntity>>

    @Query("SELECT * FROM map_layers WHERE id = :id")
    suspend fun layer(id: String): MapLayerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLayer(layer: MapLayerEntity)

    @Query("SELECT * FROM geo_anchors WHERE layer_id = :layerId ORDER BY id ASC")
    fun observeAnchors(layerId: String): Flow<List<GeoAnchorEntity>>

    @Query("SELECT * FROM geo_anchors WHERE layer_id = :layerId ORDER BY id ASC")
    suspend fun anchors(layerId: String): List<GeoAnchorEntity>

    @Insert
    suspend fun insertAnchor(anchor: GeoAnchorEntity): Long

    @Query("DELETE FROM geo_anchors WHERE id = :id")
    suspend fun deleteAnchor(id: Long)

    @Query("DELETE FROM geo_anchors WHERE layer_id = :layerId")
    suspend fun clearAnchors(layerId: String)
}

@Dao
interface RttDao {
    @Insert
    suspend fun insertAll(rows: List<RttMeasurementEntity>)

    @Query(
        """
        SELECT * FROM rtt_measurements
        WHERE lab_session = :labSession
        ORDER BY timestamp_epoch_ms ASC, id ASC
        """,
    )
    fun observeSession(labSession: String): Flow<List<RttMeasurementEntity>>

    @Query(
        """
        SELECT * FROM rtt_measurements
        WHERE filter_accepted = 1
        ORDER BY timestamp_epoch_ms DESC
        LIMIT :limit
        """,
    )
    fun observeRecentAccepted(limit: Int): Flow<List<RttMeasurementEntity>>
}

@Dao
interface RttModelDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: RttModelEntity)

    @Query("SELECT * FROM rtt_models")
    fun observe(): Flow<List<RttModelEntity>>

    @Query("SELECT * FROM rtt_models")
    suspend fun list(): List<RttModelEntity>
}

@Dao
interface RttCaptureDao {
    @Insert
    suspend fun insert(row: RttCaptureEntity): Long

    @Query("SELECT * FROM rtt_captures WHERE bssid = :bssid ORDER BY created_at_epoch_ms ASC")
    suspend fun forBssid(bssid: String): List<RttCaptureEntity>
}

@Dao
interface CalibrationDao {
    @Insert
    suspend fun insert(point: CalibrationPointEntity): Long

    @Query("SELECT * FROM calibration_points ORDER BY created_at_epoch_ms ASC")
    fun observeAll(): Flow<List<CalibrationPointEntity>>
}
