package com.pepperwood.sitesurvey.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Schema for the full survey, not only milestone 1.
 * runs, scans, scan_results, calibration_points, and ap_registry are the core.
 * rtt_measurements holds the lab (and later fused) ranges separately so a walk
 * scan can stay one row per heard BSSID.
 */
@Entity(tableName = "runs")
data class RunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "created_at_epoch_ms") val createdAtEpochMs: Long,
    @ColumnInfo(name = "ended_at_epoch_ms") val endedAtEpochMs: Long? = null,
    val notes: String = "",
    @ColumnInfo(name = "dead_zone_threshold_dbm") val deadZoneThresholdDbm: Int = -75,
)

@Entity(
    tableName = "scans",
    foreignKeys = [
        ForeignKey(
            entity = RunEntity::class,
            parentColumns = ["id"],
            childColumns = ["run_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("run_id"), Index("timestamp_epoch_ms")],
)
data class ScanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "run_id") val runId: Long,
    @ColumnInfo(name = "timestamp_epoch_ms") val timestampEpochMs: Long,
    val lat: Double? = null,
    val lon: Double? = null,
    @ColumnInfo(name = "x_m") val xM: Double? = null,
    @ColumnInfo(name = "y_m") val yM: Double? = null,
    @ColumnInfo(name = "pos_sigma_m") val posSigmaM: Double? = null,
    @ColumnInfo(name = "pos_source") val posSource: String? = null,
    @ColumnInfo(name = "connected_bssid") val connectedBssid: String? = null,
    @ColumnInfo(name = "link_mbps") val linkMbps: Int? = null,
    @ColumnInfo(name = "rx_link_mbps") val rxLinkMbps: Int? = null,
    @ColumnInfo(name = "tx_link_mbps") val txLinkMbps: Int? = null,
    @ColumnInfo(name = "connected_ssid") val connectedSsid: String? = null,
    @ColumnInfo(name = "connected_freq_mhz") val connectedFreqMhz: Int? = null,
    @ColumnInfo(name = "is_calibration") val isCalibration: Boolean = false,
    @ColumnInfo(name = "calibration_point_id") val calibrationPointId: Long? = null,
)

@Entity(
    tableName = "scan_results",
    foreignKeys = [
        ForeignKey(
            entity = ScanEntity::class,
            parentColumns = ["id"],
            childColumns = ["scan_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = RunEntity::class,
            parentColumns = ["id"],
            childColumns = ["run_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("scan_id"), Index("run_id"), Index("bssid")],
)
data class ScanResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "scan_id") val scanId: Long,
    @ColumnInfo(name = "run_id") val runId: Long,
    @ColumnInfo(name = "timestamp_epoch_ms") val timestampEpochMs: Long,
    val bssid: String,
    @ColumnInfo(name = "ap_name") val apName: String?,
    val ssid: String?,
    val band: String,
    @ColumnInfo(name = "freq_mhz") val freqMhz: Int,
    val channel: Int?,
    @ColumnInfo(name = "width_mhz") val widthMhz: Int?,
    @ColumnInfo(name = "rssi_dbm") val rssiDbm: Int,
    @ColumnInfo(name = "noise_dbm") val noiseDbm: Int?,
    @ColumnInfo(name = "link_mbps") val linkMbps: Int?,
    val connected: Boolean,
    @ColumnInfo(name = "rtt_mm") val rttMm: Int?,
    @ColumnInfo(name = "rtt_sigma_mm") val rttSigmaMm: Int?,
    @ColumnInfo(name = "tput_mbps") val tputMbps: Double?,
    @ColumnInfo(name = "ping_ms") val pingMs: Double?,
    @ColumnInfo(name = "is_80211mc_responder") val is80211mcResponder: Boolean,
    @ColumnInfo(name = "is_80211az_ntb_responder") val is80211azNtbResponder: Boolean,
    val capabilities: String?,
    @ColumnInfo(name = "center_freq0_mhz") val centerFreq0Mhz: Int?,
    @ColumnInfo(name = "center_freq1_mhz") val centerFreq1Mhz: Int?,
    @ColumnInfo(name = "radio_timestamp_us") val radioTimestampUs: Long,
    @ColumnInfo(name = "via_alias") val viaAlias: Boolean = false,
)

@Entity(
    tableName = "calibration_points",
    foreignKeys = [
        ForeignKey(
            entity = RunEntity::class,
            parentColumns = ["id"],
            childColumns = ["run_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("run_id")],
)
data class CalibrationPointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "run_id") val runId: Long? = null,
    val label: String,
    @ColumnInfo(name = "x_m") val xM: Double,
    @ColumnInfo(name = "y_m") val yM: Double,
    val lat: Double? = null,
    val lon: Double? = null,
    @ColumnInfo(name = "created_at_epoch_ms") val createdAtEpochMs: Long,
    val note: String = "",
)

@Entity(tableName = "ap_registry")
data class ApRegistryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val model: String,
    @ColumnInfo(name = "bssid_1") val bssid1: String?,
    @ColumnInfo(name = "bssid_2") val bssid2: String?,
    @ColumnInfo(name = "bssid_3") val bssid3: String?,
    @ColumnInfo(name = "z_m") val zM: Double,
    @ColumnInfo(name = "x_m") val xM: Double?,
    @ColumnInfo(name = "y_m") val yM: Double?,
    @ColumnInfo(name = "image_x") val imageX: Double? = null,
    @ColumnInfo(name = "image_y") val imageY: Double? = null,
    val lat: Double? = null,
    val lon: Double? = null,
    val mount: String,
    @ColumnInfo(name = "position_confirmed") val positionConfirmed: Boolean,
    @ColumnInfo(name = "xy_approximate") val xyApproximate: Boolean,
    val notes: String,
    val active: Boolean,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    @ColumnInfo(name = "alias_bssids") val aliasBssids: String = "",
)

@Entity(
    tableName = "rtt_measurements",
    foreignKeys = [
        ForeignKey(
            entity = RunEntity::class,
            parentColumns = ["id"],
            childColumns = ["run_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("run_id"), Index("bssid"), Index("lab_session")],
)
data class RttMeasurementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "run_id") val runId: Long?,
    val bssid: String,
    @ColumnInfo(name = "ap_name") val apName: String?,
    @ColumnInfo(name = "timestamp_epoch_ms") val timestampEpochMs: Long,
    val success: Boolean,
    @ColumnInfo(name = "distance_mm") val distanceMm: Int?,
    @ColumnInfo(name = "distance_std_dev_mm") val distanceStdDevMm: Int?,
    @ColumnInfo(name = "rssi_dbm") val rssiDbm: Int?,
    @ColumnInfo(name = "num_attempted") val numAttempted: Int,
    @ColumnInfo(name = "num_successful") val numSuccessful: Int,
    @ColumnInfo(name = "one_sided") val oneSided: Boolean,
    val status: String,
    @ColumnInfo(name = "supports_80211mc") val supports80211mc: Boolean,
    @ColumnInfo(name = "lab_session") val labSession: String,
    @ColumnInfo(name = "model_a") val modelA: Double? = null,
    @ColumnInfo(name = "model_b_m") val modelBM: Double? = null,
    @ColumnInfo(name = "corrected_distance_mm") val correctedDistanceMm: Int? = null,
    @ColumnInfo(name = "sigma_mm") val sigmaMm: Int? = null,
    @ColumnInfo(name = "filter_accepted") val filterAccepted: Boolean = false,
)

/** Fitted range_true = a * range_meas + b for one BSSID. Prior rows have from_prior set. */
@Entity(tableName = "rtt_models")
data class RttModelEntity(
    @PrimaryKey val bssid: String,
    @ColumnInfo(name = "ap_name") val apName: String?,
    val a: Double,
    @ColumnInfo(name = "b_m") val bM: Double,
    @ColumnInfo(name = "capture_count") val captureCount: Int,
    @ColumnInfo(name = "from_prior") val fromPrior: Boolean,
    @ColumnInfo(name = "updated_at_epoch_ms") val updatedAtEpochMs: Long,
)

@Entity(
    tableName = "rtt_captures",
    indices = [Index("bssid")],
)
data class RttCaptureEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bssid: String,
    @ColumnInfo(name = "ap_name") val apName: String?,
    @ColumnInfo(name = "measured_m") val measuredM: Double,
    @ColumnInfo(name = "true_slant_m") val trueSlantM: Double,
    @ColumnInfo(name = "std_dev_m") val stdDevM: Double,
    val successes: Int,
    @ColumnInfo(name = "phone_height_m") val phoneHeightM: Double,
    @ColumnInfo(name = "created_at_epoch_ms") val createdAtEpochMs: Long,
)

@Entity(tableName = "map_layers")
data class MapLayerEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "metres_per_pixel") val metresPerPixel: Double? = null,
    @ColumnInfo(name = "scale_ax") val scaleAx: Double? = null,
    @ColumnInfo(name = "scale_ay") val scaleAy: Double? = null,
    @ColumnInfo(name = "scale_bx") val scaleBx: Double? = null,
    @ColumnInfo(name = "scale_by") val scaleBy: Double? = null,
    @ColumnInfo(name = "scale_distance_m") val scaleDistanceM: Double? = null,
    @ColumnInfo(name = "image_width") val imageWidth: Int = 0,
    @ColumnInfo(name = "image_height") val imageHeight: Int = 0,
    @ColumnInfo(name = "import_path") val importPath: String? = null,
)

@Entity(
    tableName = "geo_anchors",
    indices = [Index("layer_id")],
)
data class GeoAnchorEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "layer_id") val layerId: String,
    @ColumnInfo(name = "image_x") val imageX: Double,
    @ColumnInfo(name = "image_y") val imageY: Double,
    val lat: Double,
    val lon: Double,
    val label: String = "",
)
