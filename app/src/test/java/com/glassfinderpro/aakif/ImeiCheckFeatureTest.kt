package com.glassfinderpro.aakif

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import java.io.File
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.glassfinderpro.aakif.ui.theme.AppThemeMode
import com.glassfinderpro.aakif.ui.theme.MyApplicationTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xhdpi")
class ImeiCheckFeatureTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun luhnValidation_acceptsValidAndRejectsInvalidImeis() {
        assertTrue(isValidImei("490154203237518"))
        assertTrue(isValidImei("352099001761481"))
        assertFalse(isValidImei("490154203237519")) // wrong check digit
        assertFalse(isValidImei("49015420323751"))  // too short
        assertFalse(isValidImei("4901542032375182")) // too long
    }

    @Test
    fun imeiCandidateExtractor_findsBarcodeAndMultiLineOcrImeis() {
        val label = "S/N: ABC1234\nIMEI1: 490154-2032-3751-8\nFCC ID: XYZ"
        assertEquals("490154203237518", ImeiCandidateExtractor.extractFirstValidImei(label))

        val gs1 = "88849015420323751899"
        assertEquals("490154203237518", ImeiCandidateExtractor.extractFirstValidImei(gs1))

        assertNull(ImeiCandidateExtractor.extractFirstValidImei("No valid 15 digits here 12345678901234"))
    }

    @Test
    fun imeiUrlPolicy_allowsOnlyHttpsUrls() {
        assertTrue(ImeiUrlPolicy.isAllowedHttpsUrl("https://www.imei.info/"))
        assertTrue(ImeiUrlPolicy.isAllowedHttpsUrl("https://imei.info/check/"))
        assertFalse(ImeiUrlPolicy.isAllowedHttpsUrl("http://www.imei.info/"))
        assertFalse(ImeiUrlPolicy.isAllowedHttpsUrl("javascript:alert(1)"))
        assertFalse(ImeiUrlPolicy.isAllowedHttpsUrl("file:///sdcard/test.html"))
        assertFalse(ImeiUrlPolicy.isAllowedHttpsUrl("intent://scan/#Intent;end"))
    }

    @Test
    fun roomMigration15To16_preservesRecentSearchesAndSupportsImeiHistory() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_imei_mig_${System.nanoTime()}.db"

        // Test MIGRATION_15_16 SQL preserves existing recent_searches and adds imei_check_history
        val preDb = FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(15) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `recent_searches` (`query` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`query`))")
                        db.execSQL("INSERT INTO `recent_searches` (`query`, `timestamp`) VALUES ('Vivo T5', 123456)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        val sqlite = preDb.writableDatabase
        AppDatabase.MIGRATION_15_16.migrate(sqlite)
        sqlite.query("SELECT `query` FROM `recent_searches`").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Vivo T5", c.getString(0))
        }
        sqlite.query("SELECT name FROM sqlite_master WHERE type='table' AND name='imei_check_history'").use { c ->
            assertTrue(c.moveToFirst())
        }
        sqlite.close()

        val roomDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        try {
            roomDb.searchDao().insertRaw(RecentSearch("Vivo T5", 123456L))
            val existingRecent = roomDb.searchDao().getRecentSearchesSnapshot(10)
            assertTrue(existingRecent.any { it.query == "Vivo T5" })

            val insertedId = roomDb.imeiCheckDao().insert(
                ImeiCheckEntity(
                    imei = "490154203237518",
                    modelName = "Vivo T5",
                    notes = "Warranty active",
                    screenshotPath = null,
                    createdAtMs = 999L
                )
            )
            assertTrue(insertedId > 0L)

            val all = roomDb.imeiCheckDao().getAllSnapshot()
            assertEquals(1, all.size)
            assertEquals("Vivo T5", all.first().modelName)

            val filtered = ImeiCandidateExtractor.filterHistory(all, "warranty")
            assertEquals(1, filtered.size)

            roomDb.imeiCheckDao().deleteById(insertedId)
            assertTrue(roomDb.imeiCheckDao().getAllSnapshot().isEmpty())
        } finally {
            roomDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun header_rendersImeiButtonBeforeOverflowMenu_andHidesPillsWhenActive() {
        var imeiClicked = false
        composeRule.setContent {
            MyApplicationTheme(themeMode = AppThemeMode.PURE_LIGHT.key) {
                AppModeHeader(
                    activeSection = AppSection.COVERS,
                    visible = true,
                    applyStatusBarPadding = false,
                    isImeiActive = false,
                    onSelectSection = {},
                    onOpenImeiCheck = { imeiClicked = true },
                    onTitleClick = {},
                    onOpenSettings = {},
                    onOpenPhotoTools = {}
                )
            }
        }
        composeRule.waitForIdle()
        val imeiBounds = composeRule.onNodeWithTag("app_mode_imei_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val menuBounds = composeRule.onNodeWithTag("app_mode_overflow_menu_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("IMEI button must sit before 3-dot overflow menu", imeiBounds.right <= menuBounds.left)
        composeRule.onNodeWithTag("mode_tile_glass_finder").assertIsDisplayed()
        composeRule.onNodeWithTag("mode_tile_spare_parts").assertIsDisplayed()
        composeRule.onNodeWithTag("mode_tile_covers").assertIsDisplayed()
        composeRule.onNodeWithTag("app_mode_imei_button").performClick()
        assertTrue(imeiClicked)
    }

    @Test
    fun header_whenImeiActive_showsImeiCheckSubtitle_andHidesModePills() {
        composeRule.setContent {
            MyApplicationTheme(themeMode = AppThemeMode.PRO_DARK.key) {
                AppModeHeader(
                    activeSection = AppSection.GLASS_FINDER,
                    visible = true,
                    applyStatusBarPadding = false,
                    isImeiActive = true,
                    onSelectSection = {},
                    onOpenImeiCheck = {},
                    onTitleClick = {},
                    onOpenSettings = {},
                    onOpenPhotoTools = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("IMEI check").assertIsDisplayed()
        composeRule.onNodeWithTag("app_mode_imei_button").assertIsDisplayed()
        composeRule.onNodeWithTag("mode_tile_glass_finder").assertDoesNotExist()
        composeRule.onNodeWithTag("mode_tile_spare_parts").assertDoesNotExist()
        composeRule.onNodeWithTag("mode_tile_covers").assertDoesNotExist()
    }

    @Test
    fun imeiScreen_validatesLuhn_copiesAndOpensCustomTabs_andOpensSaveResult() {
        val snackbars = mutableListOf<String>()
        var copiedImei: String? = null
        var launchedUrl: String? = null
        var onlineState by mutableStateOf(false)

        composeRule.setContent {
            val clip = LocalClipboardManager.current
            MyApplicationTheme(themeMode = AppThemeMode.PRO_DARK.key) {
                ImeiCheckScreen(
                    isOnline = onlineState,
                    showSnackbar = { msg ->
                        snackbars.add(msg)
                        copiedImei = clip.getText()?.text
                    },
                    onSearchModelInGlass = {},
                    onBack = {},
                    onLaunchExternalUrl = { _, url ->
                        launchedUrl = url
                        true
                    }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Enter or scan IMEI").assertIsDisplayed()
        composeRule.onNodeWithTag("imei_dial_tip").assertIsDisplayed()

        // Type invalid 15-digit IMEI
        composeRule.onNodeWithTag("imei_number_input").performTextInput("490154203237519")
        composeRule.onNodeWithText("Invalid 15-digit IMEI check digit").assertIsDisplayed()

        // Clear and type valid 15-digit IMEI
        composeRule.onNodeWithTag("imei_clear_input_btn").performClick()
        composeRule.onNodeWithTag("imei_number_input").performTextInput("490154203237518")
        composeRule.onNodeWithText("Valid 15-digit IMEI (Luhn verified)").assertIsDisplayed()

        // Offline Check free -> copies IMEI and shows Try again banner without launching browser
        composeRule.onNodeWithTag("imei_check_free_button").performClick()
        composeRule.waitForIdle()
        assertEquals("490154203237518", copiedImei)
        assertNull(launchedUrl)
        composeRule.onNodeWithTag("imei_retry_button").assertIsDisplayed()

        // Come back online and tap Try again -> opens https://www.imei.info/ in Custom Tabs with exact prompt
        onlineState = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("imei_retry_button").performClick()
        composeRule.waitForIdle()
        assertEquals("https://www.imei.info/", launchedUrl)
        assertEquals("IMEI copied. Paste it, then complete the check.", snackbars.last())
        composeRule.onNodeWithText("490154203237518").assertIsDisplayed()

        // Tap Save result -> opens modal with Model, Notes, Attach screenshot
        composeRule.onNodeWithTag("imei_save_result_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_imei_result_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("save_imei_model_input").assertIsDisplayed()
        composeRule.onNodeWithTag("save_imei_notes_input").assertIsDisplayed()
        composeRule.onNodeWithTag("save_imei_attach_screenshot_btn").assertIsDisplayed()
    }

    @Test
    fun savedImeiResult_connectsToGlassPartsAndCoversQuickSearch() {
        var glassModel: String? = null
        var partsModel: String? = null
        var coversModel: String? = null

        composeRule.setContent {
            MyApplicationTheme(themeMode = AppThemeMode.PURE_LIGHT.key) {
                ImeiCheckScreen(
                    isOnline = true,
                    showSnackbar = {},
                    onSearchModelInGlass = { glassModel = it },
                    onSearchModelInParts = { partsModel = it },
                    onSearchModelInCovers = { coversModel = it },
                    onBack = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("imei_save_result_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_imei_model_input").performTextInput("Vivo T5")
        composeRule.onNodeWithTag("save_imei_confirm_button").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            runCatching {
                composeRule.onNodeWithText("Vivo T5").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        composeRule.onNodeWithText("Glass").performClick()
        assertEquals("Vivo T5", glassModel)

        composeRule.onNodeWithText("Parts").performClick()
        assertEquals("Vivo T5", partsModel)

        composeRule.onNodeWithText("Covers").performClick()
        assertEquals("Vivo T5", coversModel)
    }

    @Test
    fun savedImeiResult_editUpdatesModelNotesAndRemovesScreenshot() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getDatabase(context)
        val shotFile = File(context.filesDir, "test_imei_shot_${System.nanoTime()}.jpg")
        shotFile.writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()))
        val insertedId = runBlocking {
            db.imeiCheckDao().insert(
                ImeiCheckEntity(
                    imei = "490154203237518",
                    modelName = "Moto G34",
                    notes = "Original note",
                    screenshotPath = shotFile.absolutePath,
                    createdAtMs = 1000L
                )
            )
        }
        val snackbars = mutableListOf<String>()

        try {
            composeRule.setContent {
                MyApplicationTheme(themeMode = AppThemeMode.PURE_LIGHT.key) {
                    ImeiCheckScreen(
                        isOnline = true,
                        showSnackbar = { snackbars.add(it) },
                        onSearchModelInGlass = {},
                        onBack = {}
                    )
                }
            }

            composeRule.waitUntil(timeoutMillis = 5_000L) {
                runCatching {
                    composeRule.onNodeWithText("Moto G34").assertIsDisplayed()
                    true
                }.getOrDefault(false)
            }

            composeRule.onNodeWithContentDescription("Edit IMEI result").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("save_imei_result_dialog").assertIsDisplayed()
            composeRule.onNodeWithText("Edit IMEI result").assertIsDisplayed()

            composeRule.onNodeWithTag("save_imei_model_input").performTextClearance()
            composeRule.onNodeWithTag("save_imei_model_input").performTextInput("Vivo T5x")
            composeRule.onNodeWithTag("save_imei_notes_input").performTextClearance()
            composeRule.onNodeWithTag("save_imei_notes_input").performTextInput("Screen replaced")

            composeRule.onNodeWithTag("save_imei_remove_screenshot_btn").assertIsDisplayed().performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithText("Update").performClick()

            composeRule.waitUntil(timeoutMillis = 5_000L) {
                runCatching {
                    composeRule.onNodeWithText("Vivo T5x").assertIsDisplayed()
                    true
                }.getOrDefault(false)
            }
            composeRule.onNodeWithText("Screen replaced").assertIsDisplayed()
            assertEquals("Updated IMEI result", snackbars.lastOrNull())

            val updated = runBlocking {
                db.imeiCheckDao().getAllSnapshot().firstOrNull { it.id == insertedId }
            }
            assertEquals("Vivo T5x", updated?.modelName)
            assertEquals("Screen replaced", updated?.notes)
            assertEquals(1000L, updated?.createdAtMs)
            assertNull(updated?.screenshotPath)
            assertFalse("Removed screenshot file should be deleted", shotFile.exists())
        } finally {
            shotFile.delete()
            runBlocking { db.imeiCheckDao().deleteById(insertedId) }
        }
    }

    @Test
    fun savedImeiResult_deleteRequiresConfirmation() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getDatabase(context)
        val shotFile = File(context.filesDir, "test_imei_del_${System.nanoTime()}.jpg")
        shotFile.writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()))
        val insertedId = runBlocking {
            db.imeiCheckDao().insert(
                ImeiCheckEntity(
                    imei = "352099001761481",
                    modelName = "Vivo T5",
                    notes = "Keep until confirmed",
                    screenshotPath = shotFile.absolutePath,
                    createdAtMs = 2000L
                )
            )
        }
        val snackbars = mutableListOf<String>()

        try {
            composeRule.setContent {
                MyApplicationTheme(themeMode = AppThemeMode.PRO_DARK.key) {
                    ImeiCheckScreen(
                        isOnline = true,
                        showSnackbar = { snackbars.add(it) },
                        onSearchModelInGlass = {},
                        onBack = {}
                    )
                }
            }

            composeRule.waitUntil(timeoutMillis = 5_000L) {
                runCatching {
                    composeRule.onNodeWithText("Vivo T5").assertIsDisplayed()
                    true
                }.getOrDefault(false)
            }

            // First click delete -> dialog appears, cancel keeps entry and file
            composeRule.onNodeWithContentDescription("Delete IMEI result").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("imei_delete_confirm_dialog").assertIsDisplayed()
            composeRule.onNodeWithTag("imei_delete_cancel_button").performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("imei_delete_confirm_dialog").assertDoesNotExist()
            composeRule.onNodeWithText("Vivo T5").assertIsDisplayed()
            assertTrue("Screenshot must remain after cancel", shotFile.exists())

            // Second click delete -> confirm removes entry and screenshot file
            composeRule.onNodeWithContentDescription("Delete IMEI result").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("imei_delete_confirm_button").performClick()

            composeRule.waitUntil(timeoutMillis = 5_000L) {
                runBlocking {
                    db.imeiCheckDao().getAllSnapshot().none { it.id == insertedId }
                }
            }
            composeRule.waitForIdle()
            assertEquals("Saved IMEI removed", snackbars.lastOrNull())
            assertFalse("Screenshot file should be deleted on confirm", shotFile.exists())
        } finally {
            shotFile.delete()
            runBlocking { db.imeiCheckDao().deleteById(insertedId) }
        }
    }
}
