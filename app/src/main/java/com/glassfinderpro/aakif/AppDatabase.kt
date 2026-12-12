package com.glassfinderpro.aakif

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [RecentSearch::class, DeviceSpecEntity::class],
    version = 4,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun searchDao(): SearchDao
    abstract fun deviceSpecDao(): DeviceSpecDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE device_specs ADD COLUMN deviceType TEXT NOT NULL DEFAULT 'PHONE'"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_device_specs_deviceType ON device_specs(deviceType)"
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE device_specs ADD COLUMN verifiedInches REAL")
                db.execSQL("ALTER TABLE device_specs ADD COLUMN verifiedIsCurved INTEGER")
                db.execSQL("ALTER TABLE device_specs ADD COLUMN displayPanel TEXT")
                db.execSQL("ALTER TABLE device_specs ADD COLUMN verifiedCutoutType TEXT")
                db.execSQL("ALTER TABLE device_specs ADD COLUMN verifiedHeightMm REAL")
                db.execSQL("ALTER TABLE device_specs ADD COLUMN verifiedWidthMm REAL")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "a2z_finder_database"
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
