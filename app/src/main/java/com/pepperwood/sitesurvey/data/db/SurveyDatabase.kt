package com.pepperwood.sitesurvey.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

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
    ],
    version = 1,
    exportSchema = true,
)
abstract class SurveyDatabase : RoomDatabase() {
    abstract fun runs(): RunDao
    abstract fun scans(): ScanDao
    abstract fun aps(): ApDao
    abstract fun rtt(): RttDao
    abstract fun models(): RttModelDao
    abstract fun captures(): RttCaptureDao
    abstract fun calibration(): CalibrationDao

    companion object {
        fun build(context: Context): SurveyDatabase =
            Room.databaseBuilder(context, SurveyDatabase::class.java, "pepperwood-survey.db")
                .build()
    }
}
