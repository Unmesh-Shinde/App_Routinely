package com.dailyroutine.app

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [DailyHealthMetricEntity::class, PlanRecordEntity::class],
    version = 5,
    exportSchema = false
)
abstract class RoutinelyDatabase : RoomDatabase() {
    abstract fun dailyHealthMetricDao(): DailyHealthMetricDao
    abstract fun planRecordDao(): PlanRecordDao

    companion object {
        private const val DATABASE_NAME = "routinely.db"

        /** Add provenance without discarding the 180-day history already stored in Room. */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val metrics = listOf("steps", "sleepHours", "activeCalories", "totalCalories", "distanceKm", "weightKg")
                metrics.forEach { property ->
                    db.execSQL("ALTER TABLE daily_health_metrics ADD COLUMN ${property}SyncStatus TEXT NOT NULL DEFAULT 'UNKNOWN'")
                    db.execSQL("ALTER TABLE daily_health_metrics ADD COLUMN ${property}Source TEXT")
                    db.execSQL(
                        "UPDATE daily_health_metrics SET ${property}SyncStatus = 'SYNCED', " +
                            "${property}Source = 'legacy_room' WHERE $property IS NOT NULL"
                    )
                }
            }
        }

        /** Add Room plan storage and retire the unused Heart Points data column. */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS plan_records (
                        recordKey TEXT NOT NULL PRIMARY KEY,
                        recordType TEXT NOT NULL,
                        recordDate TEXT,
                        sortOrder INTEGER NOT NULL,
                        payloadJson TEXT NOT NULL,
                        updatedAtMs INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_plan_records_recordType_recordDate ON plan_records (recordType, recordDate)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_plan_records_recordType_sortOrder ON plan_records (recordType, sortOrder)")
                db.execSQL("ALTER TABLE daily_health_metrics RENAME TO daily_health_metrics_v4")
                db.execSQL("""
                    CREATE TABLE daily_health_metrics (
                        date TEXT NOT NULL PRIMARY KEY,
                        steps INTEGER,
                        stepsSynced INTEGER NOT NULL,
                        stepsSyncStatus TEXT NOT NULL DEFAULT 'UNKNOWN',
                        stepsSource TEXT,
                        sleepHours REAL,
                        sleepHoursSyncStatus TEXT NOT NULL DEFAULT 'UNKNOWN',
                        sleepHoursSource TEXT,
                        activeCalories REAL,
                        activeCaloriesSyncStatus TEXT NOT NULL DEFAULT 'UNKNOWN',
                        activeCaloriesSource TEXT,
                        totalCalories REAL,
                        totalCaloriesSyncStatus TEXT NOT NULL DEFAULT 'UNKNOWN',
                        totalCaloriesSource TEXT,
                        distanceKm REAL,
                        distanceKmSyncStatus TEXT NOT NULL DEFAULT 'UNKNOWN',
                        distanceKmSource TEXT,
                        weightKg REAL,
                        weightKgSyncStatus TEXT NOT NULL DEFAULT 'UNKNOWN',
                        weightKgSource TEXT,
                        updatedAtMs INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("""
                    INSERT INTO daily_health_metrics (
                        date, steps, stepsSynced, stepsSyncStatus, stepsSource,
                        sleepHours, sleepHoursSyncStatus, sleepHoursSource,
                        activeCalories, activeCaloriesSyncStatus, activeCaloriesSource,
                        totalCalories, totalCaloriesSyncStatus, totalCaloriesSource,
                        distanceKm, distanceKmSyncStatus, distanceKmSource,
                        weightKg, weightKgSyncStatus, weightKgSource, updatedAtMs
                    ) SELECT
                        date, steps, stepsSynced, stepsSyncStatus, stepsSource,
                        sleepHours, sleepHoursSyncStatus, sleepHoursSource,
                        activeCalories, activeCaloriesSyncStatus, activeCaloriesSource,
                        totalCalories, totalCaloriesSyncStatus, totalCaloriesSource,
                        distanceKm, distanceKmSyncStatus, distanceKmSource,
                        weightKg, weightKgSyncStatus, weightKgSource, updatedAtMs
                    FROM daily_health_metrics_v4
                """.trimIndent())
                db.execSQL("DROP TABLE daily_health_metrics_v4")
            }
        }

        @Volatile
        private var INSTANCE: RoutinelyDatabase? = null

        fun getInstance(context: Context): RoutinelyDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RoutinelyDatabase::class.java,
                    DATABASE_NAME
                )
                .addMigrations(MIGRATION_3_4)
                .addMigrations(MIGRATION_4_5)
                .build().also { INSTANCE = it }
            }
        }
    }
}

