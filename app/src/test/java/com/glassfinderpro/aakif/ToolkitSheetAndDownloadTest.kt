package com.glassfinderpro.aakif

import android.content.Context
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.glassfinderpro.aakif.ui.theme.AppThemeMode
import com.glassfinderpro.aakif.ui.theme.MyApplicationTheme
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w480dp-h1040dp-xhdpi")
class ToolkitSheetAndDownloadTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private var server: HttpServer? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        if (!WorkManager.isInitialized()) {
            val config = Configuration.Builder()
                .setMinimumLoggingLevel(Log.DEBUG)
                .setExecutor(Executors.newSingleThreadExecutor())
                .build()
            WorkManager.initialize(context, config)
        }

        OnDeviceAiModelManager.resetInMemoryStateForTesting()
        OnDeviceAiModelManager.testMinValidBytesOverride = null
        OnDeviceAiModelManager.testUrlOverride = null
        NetworkMonitor.testIsOnMobileDataOverride = false
        OnDeviceAiModel.entries.forEach { model ->
            ModelDownloadWorker.cancel(context, model)
            OnDeviceAiModelManager.getModelFile(context, model).delete()
            OnDeviceAiModelManager.getTempFile(context, model).delete()
        }
    }

    @After
    fun tearDown() {
        OnDeviceAiModelManager.resetInMemoryStateForTesting()
        OnDeviceAiModelManager.testMinValidBytesOverride = null
        OnDeviceAiModelManager.testUrlOverride = null
        NetworkMonitor.testIsOnMobileDataOverride = null
        OnDeviceAiModel.entries.forEach { model ->
            ModelDownloadWorker.cancel(context, model)
            OnDeviceAiModelManager.getModelFile(context, model).delete()
            OnDeviceAiModelManager.getTempFile(context, model).delete()
        }
        try {
            server?.stop(0)
        } catch (_: Throwable) {
        }
        server = null
    }

    @Test
    fun simplifiedLayout_smallScreen320x640_hasCleanHeaderCategoriesRowsAndScrolling() {
        composeRule.setContent {
            MyApplicationTheme(themeMode = AppThemeMode.PRO_DARK.key) {
                Box(
                    modifier = Modifier
                        .size(320.dp, 640.dp)
                        .background(NeoTheme.colors.background)
                ) {
                    ToolkitSheetContent(
                        onActionSelected = {},
                        onCloseClick = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Title "Toolkit" + Close button only
        composeRule.onNodeWithText("Toolkit").assertIsDisplayed()
        composeRule.onNodeWithTag("tools_sheet_close_button").assertIsDisplayed()

        // Removed elements must NOT exist
        composeRule.onNodeWithText("Toolkit & Photo Lab").assertDoesNotExist()
        composeRule.onNodeWithText("ALL-IN-ONE").assertDoesNotExist()
        composeRule.onNodeWithText("0 MB • ML KIT").assertDoesNotExist()
        composeRule.onNodeWithText("USES MI-GAN").assertDoesNotExist()
        composeRule.onNodeWithText("PRO").assertDoesNotExist()
        composeRule.onNodeWithText("READY").assertDoesNotExist()
        composeRule.onNodeWithTag("tools_sheet_footer").assertDoesNotExist()

        // Duplicate Scan category & scanner tools removed from Toolkit; Photo and App remain
        composeRule.onNodeWithText("Scan").assertDoesNotExist()
        composeRule.onNodeWithText("Smart Scanner").assertDoesNotExist()
        composeRule.onNodeWithText("Model Code OCR").assertDoesNotExist()
        composeRule.onNodeWithTag("tool_item_scan_model_name").assertDoesNotExist()
        composeRule.onNodeWithTag("tool_item_model_code_ocr").assertDoesNotExist()

        composeRule.onNodeWithText("Photo").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_item_ai_photo_extender").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_download_button_ai_photo_extender").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_download_button_ai_magic_eraser").assertIsDisplayed()

        // Scroll to bottom App section on small screen
        composeRule.onNodeWithTag("tool_item_settings").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("App").assertIsDisplayed()
        val settingsBounds = composeRule.onNodeWithTag("tool_item_settings").getUnclippedBoundsInRoot()
        assertTrue("Settings row right (${settingsBounds.right}) exceeds 320dp", settingsBounds.right <= 321.dp)
    }

    @Test
    fun simplifiedLayout_normalAndTallScreen_fitsCleanlyWithZeroOverflow() {
        composeRule.setContent {
            MyApplicationTheme(themeMode = AppThemeMode.PRO_DARK.key) {
                Box(
                    modifier = Modifier
                        .size(412.dp, 915.dp)
                        .background(NeoTheme.colors.background)
                ) {
                    ToolkitSheetContent(
                        onActionSelected = {},
                        onCloseClick = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Toolkit").assertIsDisplayed()
        composeRule.onNodeWithText("Scan").assertDoesNotExist()
        composeRule.onNodeWithText("Photo").assertIsDisplayed()
        composeRule.onNodeWithText("App").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_item_settings").assertIsDisplayed()
        val upscalerBtn = composeRule.onNodeWithTag("tool_download_button_image_upscaler")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        assertTrue("Upscaler download button exceeds width", upscalerBtn.right <= 413.dp)
    }

    @Test
    fun sharedModelDownload_updatesBothMiganTools_survivesAppCloseReopen_andWorksOffline() {
        val payload = ByteArray(16 * 1024) { (it % 251).toByte() }
        val requestCount = AtomicInteger(0)

        val httpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/models/") { exchange ->
                requestCount.incrementAndGet()
                exchange.sendResponseHeaders(200, payload.size.toLong())
                exchange.responseBody.use { out ->
                    out.write(payload)
                }
            }
            executor = Executors.newCachedThreadPool()
            start()
        }
        server = httpServer
        val port = httpServer.address.port

        OnDeviceAiModelManager.testMinValidBytesOverride = mapOf(
            OnDeviceAiModel.MIGAN_EXTENDER to payload.size.toLong()
        )
        OnDeviceAiModelManager.testUrlOverride = { model ->
            "http://127.0.0.1:$port/models/${model.fileName}"
        }

        // 1. Download MI-GAN once (same path used by ModelDownloadWorker)
        val result = runBlocking {
            OnDeviceAiModelManager.ensureModelDownloaded(context, OnDeviceAiModel.MIGAN_EXTENDER)
        }
        assertTrue("Download should succeed: ${result.exceptionOrNull()}", result.isSuccess)
        val savedFile: File = OnDeviceAiModelManager.getModelFile(context, OnDeviceAiModel.MIGAN_EXTENDER)
        assertTrue("Saved model file must exist", savedFile.exists())
        assertArrayEquals(payload, savedFile.readBytes())

        // Both OnDeviceAiModelManager AND MiganModelManager must now be Ready after ONE download
        assertTrue(OnDeviceAiModelManager.isModelReadyCached(OnDeviceAiModel.MIGAN_EXTENDER))
        assertTrue(MiganModelManager.isModelReadyCached())
        assertEquals(1, requestCount.get())

        // 2. Simulate closing the app (wipe all in-memory state) AND going completely OFFLINE
        OnDeviceAiModelManager.resetInMemoryStateForTesting()
        httpServer.stop(0)
        server = null

        assertTrue(
            "In-memory state must be cleared to simulate cold reopen",
            !OnDeviceAiModelManager.isModelReadyCached(OnDeviceAiModel.MIGAN_EXTENDER)
        )

        // 3. Reopen Toolkit sheet while offline -> re-verifies saved disk files automatically
        val openedActions = mutableListOf<ToolAction>()
        composeRule.setContent {
            MyApplicationTheme(themeMode = AppThemeMode.PRO_DARK.key) {
                Box(
                    modifier = Modifier
                        .size(360.dp, 800.dp)
                        .background(NeoTheme.colors.background)
                ) {
                    ToolkitSheetContent(
                        onActionSelected = { openedActions.add(it) },
                        onCloseClick = {}
                    )
                }
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            OnDeviceAiModelManager.isModelReadyCached(OnDeviceAiModel.MIGAN_EXTENDER)
        }
        composeRule.waitForIdle()

        // Download buttons must be automatically gone on BOTH AI Photo Extender AND AI Magic Eraser
        composeRule.onNodeWithTag("tool_download_button_ai_photo_extender").assertDoesNotExist()
        composeRule.onNodeWithTag("tool_download_button_ai_magic_eraser").assertDoesNotExist()

        // Tapping either row opens the tool directly offline
        composeRule.onNodeWithTag("tool_item_ai_photo_extender").performClick()
        composeRule.onNodeWithTag("tool_item_ai_magic_eraser").performClick()

        assertEquals(
            listOf(
                ToolAction.OpenToolScreen(AppToolId.AI_PHOTO_EXTENDER),
                ToolAction.OpenToolScreen(AppToolId.MAGIC_ERASER)
            ),
            openedActions
        )
    }

    @Test
    fun failedDownload_showsRetry_andResumesWithHttp206RangeHeader() {
        val fullPayload = ByteArray(20_000) { ((it * 7) % 253).toByte() }
        val splitPoint = 8_000
        val attemptCounter = AtomicInteger(0)
        val capturedRangeHeader = AtomicReference<String?>(null)

        val httpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/models/") { exchange ->
                val attempt = attemptCounter.incrementAndGet()
                if (attempt == 1) {
                    // First attempt: promise 20_000 bytes, drop connection after 8_000 bytes
                    exchange.sendResponseHeaders(200, fullPayload.size.toLong())
                    exchange.responseBody.use { out ->
                        out.write(fullPayload, 0, splitPoint)
                        out.flush()
                    }
                } else {
                    // Second attempt: verify Range resume header and return 206 Partial Content
                    capturedRangeHeader.set(exchange.requestHeaders.getFirst("Range"))
                    val remaining = fullPayload.copyOfRange(splitPoint, fullPayload.size)
                    exchange.responseHeaders.add(
                        "Content-Range",
                        "bytes $splitPoint-${fullPayload.size - 1}/${fullPayload.size}"
                    )
                    exchange.sendResponseHeaders(206, remaining.size.toLong())
                    exchange.responseBody.use { out ->
                        out.write(remaining)
                    }
                }
            }
            executor = Executors.newCachedThreadPool()
            start()
        }
        server = httpServer
        val port = httpServer.address.port

        OnDeviceAiModelManager.testMinValidBytesOverride = mapOf(
            OnDeviceAiModel.MODNET_PERSON to fullPayload.size.toLong()
        )
        OnDeviceAiModelManager.testUrlOverride = { model ->
            "http://127.0.0.1:$port/models/${model.fileName}"
        }

        // First attempt fails mid-stream -> keeps .part bytes & emits Error -> UI shows "Retry"
        val firstResult = runBlocking {
            OnDeviceAiModelManager.ensureModelDownloaded(context, OnDeviceAiModel.MODNET_PERSON)
        }
        assertTrue("First truncated download must fail", firstResult.isFailure)
        val partFile = OnDeviceAiModelManager.getTempFile(context, OnDeviceAiModel.MODNET_PERSON)
        assertTrue("Partial .part file must be preserved for resume", partFile.exists())
        assertEquals(splitPoint.toLong(), partFile.length())

        // Simulate app closing & reopening after partial download failure -> still detects .part on disk and shows "Retry"
        OnDeviceAiModelManager.resetInMemoryStateForTesting()

        composeRule.setContent {
            MyApplicationTheme(themeMode = AppThemeMode.PRO_DARK.key) {
                Box(modifier = Modifier.size(360.dp, 800.dp)) {
                    ToolkitSheetContent(
                        onActionSelected = {},
                        onCloseClick = {}
                    )
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 3_000L) {
            OnDeviceAiModelManager.observeState(OnDeviceAiModel.MODNET_PERSON).value is OnDeviceModelState.Error
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tool_download_retry_blur_background").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").assertIsDisplayed()

        // Resume via second attempt -> sends Range: bytes=8000- and verifies exact full file
        val secondResult = runBlocking {
            OnDeviceAiModelManager.ensureModelDownloaded(context, OnDeviceAiModel.MODNET_PERSON)
        }
        assertTrue("Resumed download must succeed: ${secondResult.exceptionOrNull()}", secondResult.isSuccess)
        assertEquals("bytes=$splitPoint-", capturedRangeHeader.get())

        val finalFile = OnDeviceAiModelManager.getModelFile(context, OnDeviceAiModel.MODNET_PERSON)
        assertArrayEquals(fullPayload, finalFile.readBytes())

        composeRule.waitForIdle()
        // Retry & download buttons are now removed automatically
        composeRule.onNodeWithTag("tool_download_retry_blur_background").assertDoesNotExist()
        composeRule.onNodeWithTag("tool_download_button_blur_background").assertDoesNotExist()
    }

    @Test
    fun backgroundDownload_enqueuesWorkManagerUniqueJob_andMobileDataWarnsOnlyOver50Mb() {
        // On mobile data: 28 MB starts immediately with NO dialog; 67 MB shows warning dialog
        NetworkMonitor.testIsOnMobileDataOverride = true

        composeRule.setContent {
            MyApplicationTheme(themeMode = AppThemeMode.PRO_DARK.key) {
                Box(modifier = Modifier.size(360.dp, 800.dp)) {
                    ToolkitSheetContent(
                        onActionSelected = {},
                        onCloseClick = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // 1. Tap Image Upscaler (67 MB > 50 MB) on mobile data -> shows warning dialog
        composeRule.onNodeWithTag("tool_download_button_image_upscaler").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("mobile_data_warning_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Download on mobile data?").assertIsDisplayed()

        // Dismiss warning without starting download
        composeRule.onNodeWithTag("mobile_data_warning_cancel").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("mobile_data_warning_dialog").assertDoesNotExist()
        assertTrue(
            "Upscaler should remain NotDownloaded after cancelling mobile data warning",
            OnDeviceAiModelManager.observeState(OnDeviceAiModel.REALESRGAN_X4).value is OnDeviceModelState.NotDownloaded
        )

        // 2. Tap AI Photo Extender (28 MB <= 50 MB) on mobile data -> NO warning dialog, starts immediately
        composeRule.onNodeWithTag("tool_download_button_ai_photo_extender").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("mobile_data_warning_dialog").assertDoesNotExist()

        // WorkManager unique job is enqueued so download continues even if sheet or app closes
        composeRule.waitUntil(timeoutMillis = 3_000L) {
            val infos = WorkManager.getInstance(context)
                .getWorkInfosForUniqueWork(ModelDownloadWorker.uniqueWorkName(OnDeviceAiModel.MIGAN_EXTENDER))
                .get(2, TimeUnit.SECONDS)
            infos.isNotEmpty()
        }
        val workInfos = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(ModelDownloadWorker.uniqueWorkName(OnDeviceAiModel.MIGAN_EXTENDER))
            .get(2, TimeUnit.SECONDS)
        assertTrue(
            "WorkManager job must be enqueued for background survival",
            workInfos.any {
                it.state == WorkInfo.State.ENQUEUED ||
                    it.state == WorkInfo.State.RUNNING ||
                    it.state == WorkInfo.State.FAILED ||
                    it.state == WorkInfo.State.SUCCEEDED
            }
        )
    }
}
