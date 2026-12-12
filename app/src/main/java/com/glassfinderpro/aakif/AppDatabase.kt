package com.glassfinderpro.aakif

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [RecentSearch::class, DeviceSpecEntity::class, GsmArenaModelCardEntity::class],
    version = 8,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun searchDao(): SearchDao
    abstract fun deviceSpecDao(): DeviceSpecDao
    abstract fun gsmArenaModelCardDao(): GsmArenaModelCardDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `device_specs` (
                        `modelKey` TEXT NOT NULL,
                        `model` TEXT NOT NULL,
                        `brand` TEXT NOT NULL,
                        `heightMm` REAL NOT NULL,
                        `widthMm` REAL NOT NULL,
                        `screenAreaCm2` REAL NOT NULL,
                        `bodyToScreenPct` REAL NOT NULL,
                        `displayInches` REAL NOT NULL,
                        `isCurved` INTEGER NOT NULL,
                        `cutoutType` TEXT NOT NULL,
                        `knownAsJson` TEXT NOT NULL,
                        `imageUrl` TEXT NOT NULL,
                        `gsmArenaUrl` TEXT NOT NULL,
                        `lastUpdated` INTEGER NOT NULL,
                        `fitYesCount` INTEGER NOT NULL,
                        `fitNoCount` INTEGER NOT NULL,
                        `excludedModelsJson` TEXT NOT NULL,
                        `isOfflineSeed` INTEGER NOT NULL,
                        PRIMARY KEY(`modelKey`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_device_specs_brand` ON `device_specs` (`brand`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_device_specs_model` ON `device_specs` (`model`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_device_specs_heightMm_widthMm` ON `device_specs` (`heightMm`, `widthMm`)"
                )
            }
        }

        private fun hasColumn(
            db: SupportSQLiteDatabase,
            tableName: String,
            columnName: String
        ): Boolean {
            db.query("PRAGMA table_info(`$tableName`)").use { cursor ->
                val nameIndex = cursor.getColumnIndex("name")
                if (nameIndex < 0) return false
                while (cursor.moveToNext()) {
                    if (cursor.getString(nameIndex).equals(columnName, ignoreCase = true)) {
                        return true
                    }
                }
            }
            return false
        }

        private fun addColumnIfMissing(
            db: SupportSQLiteDatabase,
            tableName: String,
            columnName: String,
            columnDef: String
        ) {
            if (!hasColumn(db, tableName, columnName)) {
                db.execSQL("ALTER TABLE `$tableName` ADD COLUMN `$columnName` $columnDef")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "device_specs", "deviceType", "TEXT NOT NULL DEFAULT 'PHONE'")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_device_specs_deviceType ON device_specs(deviceType)"
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "device_specs", "verifiedInches", "REAL")
                addColumnIfMissing(db, "device_specs", "verifiedIsCurved", "INTEGER")
                addColumnIfMissing(db, "device_specs", "displayPanel", "TEXT")
                addColumnIfMissing(db, "device_specs", "verifiedCutoutType", "TEXT")
                addColumnIfMissing(db, "device_specs", "verifiedHeightMm", "REAL")
                addColumnIfMissing(db, "device_specs", "verifiedWidthMm", "REAL")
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
                createGsmArenaModelCardsTable(db)
                addColumnIfMissing(db, "gsmarena_model_cards", "photoUrl", "TEXT")
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                createGsmArenaModelCardsTable(db)
                addColumnIfMissing(db, "gsmarena_model_cards", "photoUrl", "TEXT")
                addColumnIfMissing(db, "gsmarena_model_cards", "fullSpecsJson", "TEXT")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "a2z_finder_database"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_6,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8
                    )
                    // Note: in Room 2.7.0, fallbackToDestructiveMigration(dropAllTables = true)
                    // covers BOTH upgrades and downgrades; calling fallbackToDestructiveMigrationOnDowngrade
                    // afterwards would reset requireMigration = true and break upgrade fallback.
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
