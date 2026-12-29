package com.glassfinderpro.aakif

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glassfinderpro.aakif.ui.theme.MyApplicationTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class NoHistoryAndCleanupTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun gsmArenaSpecSections_roundTripWithoutMoshi() {
        val input = listOf(
            GsmArenaSpecSection(
                category = "Display",
                rows = listOf(
                    GsmArenaSpecRow("Type", "AMOLED, 120Hz"),
                    GsmArenaSpecRow("Size", "6.67 inches")
                )
            ),
            GsmArenaSpecSection(
                category = "Platform",
                rows = listOf(GsmArenaSpecRow("Chipset", "Snapdragon 7 Gen 3"))
            )
        )

        val json = GsmArenaModelCardRepository.serializeSpecSections(input)
        val decoded = GsmArenaModelCardRepository.deserializeSpecSections(json)

        assertEquals(input, decoded)
        assertTrue(GsmArenaModelCardRepository.deserializeSpecSections("invalid").isEmpty())
    }

    @Test
    fun migration16To17_dropsImeiTableAndClearsHistoryTables() {
        val dbName = "test_mig_16_17_${System.nanoTime()}.db"
        val callback = object : SupportSQLiteOpenHelper.Callback(16) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `recent_searches` (`query` TEXT NOT NULL PRIMARY KEY, `timestamp` INTEGER NOT NULL)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `display_combo_cache` (
                        `cacheKey` TEXT NOT NULL PRIMARY KEY,
                        `modelKey` TEXT NOT NULL,
                        `displayModel` TEXT NOT NULL,
                        `partType` TEXT NOT NULL,
                        `panelSummary` TEXT NOT NULL,
                        `compatibleModelsJson` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `rawExcerpt` TEXT NOT NULL,
                        `sourceUrl` TEXT NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        `partCodesJson` TEXT NOT NULL DEFAULT '[]',
                        `sweepMode` TEXT NOT NULL DEFAULT 'QUICK',
                        `promptsCompleted` INTEGER NOT NULL DEFAULT 1,
                        `promptsTotal` INTEGER NOT NULL DEFAULT 1
                    )
                    """.trimIndent()
                )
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
                db.execSQL("INSERT INTO `recent_searches` VALUES ('Vivo V50', 1000)")
                db.execSQL(
                    "INSERT INTO `display_combo_cache` VALUES ('DISPLAY::VIVO V50','VIVO V50','Vivo V50','DISPLAY','','[]','','','',1000,'[]','QUICK',1,1)"
                )
                db.execSQL("INSERT INTO `imei_check_history` VALUES (1, '490154203237518', 'Vivo V50', '', NULL, 1000)")
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(callback)
                .build()
        )
        val sqlite = helper.writableDatabase
        AppDatabase.MIGRATION_16_17.migrate(sqlite)

        sqlite.query("SELECT name FROM sqlite_master WHERE type='table' AND name='imei_check_history'").use { cursor ->
            assertFalse("imei_check_history must be dropped", cursor.moveToFirst())
        }
        sqlite.query("SELECT COUNT(*) FROM `recent_searches`").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
        }
        sqlite.query("SELECT COUNT(*) FROM `display_combo_cache`").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
        }
        helper.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun appModeHeader_hidesImeiButtonAndShowsThreeSectionPills() {
        composeRule.setContent {
            MyApplicationTheme {
                AppModeHeader(
                    activeSection = AppSection.GLASS_FINDER,
                    visible = true,
                    applyStatusBarPadding = false,
                    onSelectSection = {},
                    onTitleClick = {},
                    onOpenSettings = {},
                    onOpenPhotoTools = {}
                )
            }
        }

        composeRule.onNodeWithTag("app_mode_imei_button").assertDoesNotExist()
        composeRule.onNodeWithTag("mode_tile_glass_finder").assertIsDisplayed()
        composeRule.onNodeWithTag("mode_tile_spare_parts").assertIsDisplayed()
        composeRule.onNodeWithTag("mode_tile_covers").assertIsDisplayed()
        composeRule.onNodeWithText("IMEI check").assertDoesNotExist()
    }

    @Test
    fun searchAll_doesNotPersistSearchHistory() = runBlocking {
        val db = AppDatabase.getDatabase(context)
        db.searchDao().clearAll()

        val vm = UnifiedSearchViewModel(context.applicationContext as Application)
        vm.searchAll(query = "Samsung Galaxy A54", saveHistory = true)

        assertTrue(vm.recentSearches.value.isEmpty())
        assertTrue(db.searchDao().getRecentSearchesSnapshot().isEmpty())
    }
}
