package com.glassfinderpro.aakif

import android.content.Context
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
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
    fun imeiUrlPolicy_sanitizesWebViewUserAgent_andDetectsCloudflareBlock() {
        val rawWvUa =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/AP2A; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/131.0.6778.200 Mobile Safari/537.36"
        val cleanUa = ImeiUrlPolicy.sanitizeChromeMobileUserAgent(rawWvUa)
        assertFalse(cleanUa.contains("; wv"))
        assertFalse(cleanUa.contains("Version/4.0"))
        assertTrue(cleanUa.contains("Chrome/131.0.6778.200"))

        assertTrue(ImeiUrlPolicy.isCloudflareBlockTitle("Attention Required! | Cloudflare"))
        assertTrue(ImeiUrlPolicy.isCloudflareBlockTitle("Sorry, you have been blocked"))
        assertFalse(ImeiUrlPolicy.isCloudflareBlockTitle("Just a moment..."))
        assertFalse(ImeiUrlPolicy.isCloudflareBlockTitle("IMEI.info: Check IMEI Number"))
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
    fun imeiScreen_validatesLuhn_copiesOnCheckFree_andHandlesOfflineRetry() {
        var snackbars = mutableListOf<String>()
        var copiedImei: String? = null

        composeRule.setContent {
            val clip = LocalClipboardManager.current
            MyApplicationTheme(themeMode = AppThemeMode.PRO_DARK.key) {
                ImeiCheckScreen(
                    isOnline = false,
                    showSnackbar = { msg ->
                        snackbars.add(msg)
                        copiedImei = clip.getText()?.text
                    },
                    onSearchModelInGlass = {},
                    onBack = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Enter or scan IMEI").assertIsDisplayed()
        composeRule.onNodeWithTag("imei_dial_tip").assertIsDisplayed()
        composeRule.onNodeWithTag("imei_wait_hint").assertIsDisplayed()
        composeRule.onNodeWithTag("imei_elapsed_timer").assertIsDisplayed()

        // Type invalid 15-digit IMEI
        composeRule.onNodeWithTag("imei_number_input").performTextInput("490154203237519")
        composeRule.onNodeWithText("Invalid 15-digit IMEI check digit").assertIsDisplayed()

        // Clear and type valid 15-digit IMEI
        composeRule.onNodeWithTag("imei_clear_input_btn").performClick()
        composeRule.onNodeWithTag("imei_number_input").performTextInput("490154203237518")
        composeRule.onNodeWithText("Valid 15-digit IMEI (Luhn verified)").assertIsDisplayed()

        // Tap Check free -> copies IMEI and shows offline Try again state cleanly
        composeRule.onNodeWithTag("imei_check_free_button").performClick()
        composeRule.waitForIdle()
        assertEquals("490154203237518", copiedImei)
        composeRule.onNodeWithTag("imei_retry_button").assertIsDisplayed()

        // Tap Cancel -> resets back to idle Website page view
        composeRule.onNodeWithTag("imei_cancel_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Website page\nSolve captcha here if asked").assertIsDisplayed()

        // Tap Save result -> opens modal with Model, Notes, Attach screenshot
        composeRule.onNodeWithTag("imei_save_result_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_imei_result_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("save_imei_attach_screenshot_btn").assertIsDisplayed()
    }
}
