package com.pepperwood.sitesurvey.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        RunEntity::class,
        ScanEntity::class,
        ScanResultEntity::class,
        CalibrationPointEntity::class,
        ApRegistryEntity::class,
        RttMeasurementEntity::class,
        RttModelEntity::class,
        RttCaptureEntity::class,
        MapLayerEntity::class,
        GeoAnchorEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class SurveyDatabase : RoomDatabase() {
    abstract fun runs(): RunDao
    abstract fun scans(): ScanDao
    abstract fun aps(): ApDao
    abstract fun rtt(): RttDao
    abstract fun models(): RttModelDao
    abstract fun captures(): RttCaptureDao
    abstract fun maps(): MapDao
    abstract fun calibration(): CalibrationDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ap_registry ADD COLUMN image_x REAL")
                db.execSQL("ALTER TABLE ap_registry ADD COLUMN image_y REAL")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS map_layers (
                      id TEXT NOT NULL PRIMARY KEY,
                      metres_per_pixel REAL,
                      scale_ax REAL,
                      scale_ay REAL,
                      scale_bx REAL,
                      scale_by REAL,
                      scale_distance_m REAL,
                      image_width INTEGER NOT NULL,
                      image_height INTEGER NOT NULL,
                      import_path TEXT
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS geo_anchors (
                      id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                      layer_id TEXT NOT NULL,
                      image_x REAL NOT NULL,
                      image_y REAL NOT NULL,
                      lat REAL NOT NULL,
                      lon REAL NOT NULL,
                      label TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_geo_anchors_layer_id ON geo_anchors(layer_id)")
            }
        }

        fun build(context: Context): SurveyDatabase =
            Room.databaseBuilder(context, SurveyDatabase::class.java, "pepperwood-survey.db")
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
