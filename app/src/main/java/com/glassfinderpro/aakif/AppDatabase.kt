package com.glassfinderpro.aakif

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [RecentSearch::class, DeviceSpecEntity::class, GsmArenaModelCardEntity::class],
    version = 7,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun searchDao(): SearchDao
    abstract fun deviceSpecDao(): DeviceSpecDao
    abstract fun gsmArenaModelCardDao(): GsmArenaModelCardDao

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

        private val MIGRATION_4_6 = object : Migration(4, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                createGsmArenaModelCardsTable(db)
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `mobile_api_devices`")
                createGsmArenaModelCardsTable(db)
            }
        }

        private fun createGsmArenaModelCardsTable(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `gsmarena_model_cards` (
                    `queryKey` TEXT NOT NULL,
                    `canonicalModelKey` TEXT NOT NULL,
                    `deviceUrl` TEXT NOT NULL,
                    `modelName` TEXT NOT NULL,
                    `brand` TEXT NOT NULL,
                    `deviceType` TEXT NOT NULL,
                    `screenSize` TEXT,
                    `dimensions` TEXT,
                    `resolution` TEXT,
                    `displayType` TEXT,
                    `launchDate` TEXT,
                    `chipset` TEXT,
                    `memory` TEXT,
                    `battery` TEXT,
                    `photoUrl` TEXT,
                    `localImagePath` TEXT,
                    `fetchedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`queryKey`)
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_gsmarena_model_cards_canonicalModelKey` ON `gsmarena_model_cards` (`canonicalModelKey`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_gsmarena_model_cards_deviceUrl` ON `gsmarena_model_cards` (`deviceUrl`)"
            )
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `gsmarena_model_cards` ADD COLUMN `photoUrl` TEXT")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "a2z_finder_database"
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_6, MIGRATION_5_6, MIGRATION_6_7)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
