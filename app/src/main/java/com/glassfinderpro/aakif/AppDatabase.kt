package com.glassfinderpro.aakif

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        RecentSearch::class,
        DeviceSpecEntity::class,
        GsmArenaModelCardEntity::class,
        MeiboProductEntity::class,
        MeiboCategoryEntity::class,
        NeMinuteCatalogEntity::class,
        CatalogSyncMetaEntity::class,
        DisplayComboEntity::class
    ],
    version = 17,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun searchDao(): SearchDao
    abstract fun deviceSpecDao(): DeviceSpecDao
    abstract fun gsmArenaModelCardDao(): GsmArenaModelCardDao
    abstract fun catalogDao(): CatalogDao
    abstract fun displayComboDao(): DisplayComboDao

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

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `meibo_catalog_products` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `goodsNo` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `categoryId` TEXT NOT NULL,
                        `categoryTitle` TEXT NOT NULL,
                        `imageUrl` TEXT NOT NULL,
                        `mobilesJson` TEXT NOT NULL,
                        `stock` INTEGER NOT NULL,
                        `price` REAL NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `meibo_catalog_categories` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `parentTitle` TEXT,
                        `sortOrder` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `neminute_catalog_items` (
                        `itemKey` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `imageUrl` TEXT NOT NULL,
                        `compatibleDevicesJson` TEXT NOT NULL,
                        `deviceGroupsJson` TEXT NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        PRIMARY KEY(`itemKey`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `catalog_sync_meta` (
                        `sourceKey` TEXT NOT NULL,
                        `etag` TEXT,
                        `lastModified` TEXT,
                        `lastCheckedAtMs` INTEGER NOT NULL,
                        `lastUpdatedAtMs` INTEGER NOT NULL,
                        `itemCount` INTEGER NOT NULL,
                        PRIMARY KEY(`sourceKey`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "device_specs", "resolution", "TEXT")
                addColumnIfMissing(db, "device_specs", "refreshRate", "TEXT")
                addColumnIfMissing(db, "device_specs", "protectionGlass", "TEXT")
                addColumnIfMissing(db, "device_specs", "processor", "TEXT")
                addColumnIfMissing(db, "device_specs", "ramStorage", "TEXT")
                addColumnIfMissing(db, "device_specs", "rearCamera", "TEXT")
                addColumnIfMissing(db, "device_specs", "frontCamera", "TEXT")
                addColumnIfMissing(db, "device_specs", "batteryCharging", "TEXT")
                addColumnIfMissing(db, "device_specs", "networkSupport", "TEXT")
                addColumnIfMissing(db, "device_specs", "weight", "TEXT")
                addColumnIfMissing(db, "device_specs", "colours", "TEXT")
                addColumnIfMissing(db, "device_specs", "launchDate", "TEXT")
                addColumnIfMissing(db, "device_specs", "indiaPrice", "TEXT")
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `display_combo_cache` (
                        `cacheKey` TEXT NOT NULL,
                        `modelKey` TEXT NOT NULL,
                        `displayModel` TEXT NOT NULL,
                        `partType` TEXT NOT NULL,
                        `panelSummary` TEXT NOT NULL,
                        `compatibleModelsJson` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `rawExcerpt` TEXT NOT NULL,
                        `sourceUrl` TEXT NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`cacheKey`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_display_combo_cache_modelKey` ON `display_combo_cache` (`modelKey`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_display_combo_cache_updatedAtMs` ON `display_combo_cache` (`updatedAtMs`)"
                )
            }
        }

        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `display_combo_cache` ADD COLUMN `partCodesJson` TEXT NOT NULL DEFAULT '[]'"
                )
            }
        }

        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "display_combo_cache", "sweepMode", "TEXT NOT NULL DEFAULT 'QUICK'")
                addColumnIfMissing(db, "display_combo_cache", "promptsCompleted", "INTEGER NOT NULL DEFAULT 1")
                addColumnIfMissing(db, "display_combo_cache", "promptsTotal", "INTEGER NOT NULL DEFAULT 1")
            }
        }

        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "device_specs", "dimensionsMm", "TEXT")
                addColumnIfMissing(db, "device_specs", "thicknessMm", "REAL")
                addColumnIfMissing(db, "device_specs", "screenToBodyPct", "TEXT")
                addColumnIfMissing(db, "device_specs", "batteryMah", "TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `part_feedback` (
                        `masterKey` TEXT NOT NULL,
                        `partType` TEXT NOT NULL,
                        `candidateKey` TEXT NOT NULL,
                        `thumbsUp` INTEGER NOT NULL DEFAULT 0,
                        `thumbsDown` INTEGER NOT NULL DEFAULT 0,
                        `userVote` INTEGER NOT NULL DEFAULT 0,
                        `isHidden` INTEGER NOT NULL DEFAULT 0,
                        `updatedAtMs` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`masterKey`, `partType`, `candidateKey`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_part_feedback_masterKey_partType` ON `part_feedback` (`masterKey`, `partType`)"
                )
            }
        }

        private val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `part_feedback`")
            }
        }

        internal val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `imei_check_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `imei` TEXT NOT NULL,
                        `modelName` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `screenshotPath` TEXT,
                        `createdAtMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_imei_check_history_createdAtMs` ON `imei_check_history` (`createdAtMs`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_imei_check_history_imei` ON `imei_check_history` (`imei`)"
                )
            }
        }

        internal val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `imei_check_history`")
                db.execSQL("DELETE FROM `recent_searches`")
                db.execSQL("DELETE FROM `display_combo_cache`")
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
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11,
                        MIGRATION_11_12,
                        MIGRATION_12_13,
                        MIGRATION_13_14,
                        MIGRATION_14_15,
                        MIGRATION_15_16,
                        MIGRATION_16_17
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
