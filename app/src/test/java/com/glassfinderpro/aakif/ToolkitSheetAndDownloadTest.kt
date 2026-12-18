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
    fun cleanedToolkitLayout_smallScreen320x640_showsHubCardShortcutsAndSettingsCleanly() {
        val triggered = mutableListOf<ToolAction>()
        composeRule.setContent {
            MyApplicationTheme(themeMode = AppThemeMode.PRO_DARK.key) {
                Box(
                    modifier = Modifier
                        .size(320.dp, 640.dp)
                        .background(NeoTheme.colors.background)
                ) {
                    ToolkitSheetContent(
                        onActionSelected = { triggered.add(it) },
                        onCloseClick = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Title "Toolkit" + Close button only
        composeRule.onNodeWithText("Toolkit").assertIsDisplayed()
        composeRule.onNodeWithTag("tools_sheet_close_button").assertIsDisplayed()

        // Cluttered 6-row Photo list must be replaced with Hub card + 2 shortcut chips
        composeRule.onNodeWithTag("tool_item_ai_magic_eraser").assertDoesNotExist()
        composeRule.onNodeWithTag("tool_item_blur_background").assertDoesNotExist()
        composeRule.onNodeWithTag("tool_item_image_upscaler").assertDoesNotExist()
        composeRule.onNodeWithTag("tool_download_button_ai_photo_extender").assertDoesNotExist()

        composeRule.onNodeWithText("Photo").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_item_photo_studio_hub").assertIsDisplayed()
        composeRule.onNodeWithText("AI Photo Shop Tools").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_shortcut_passport_maker").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_shortcut_ai_photo_extender").assertIsDisplayed()

        composeRule.onNodeWithTag("tool_item_settings").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("App").assertIsDisplayed()
        val settingsBounds = composeRule.onNodeWithTag("tool_item_settings").getUnclippedBoundsInRoot()
        assertTrue("Settings row right (${settingsBounds.right}) exceeds 320dp", settingsBounds.right <= 321.dp)

        // Verify navigation actions
        composeRule.onNodeWithTag("tool_item_photo_studio_hub").performClick()
        composeRule.onNodeWithTag("tool_shortcut_passport_maker").performClick()
        composeRule.onNodeWithTag("tool_shortcut_ai_photo_extender").performClick()
        composeRule.onNodeWithTag("tool_item_settings").performClick()

        assertEquals(
            listOf(
                ToolAction.OpenToolScreen(AppToolId.PHOTO_STUDIO_HUB),
                ToolAction.OpenToolScreen(AppToolId.PASSPORT_PHOTO_STUDIO, PassportStudioLaunchMode.PASSPORT.id),
                ToolAction.OpenToolScreen(AppToolId.AI_PHOTO_EXTENDER),
                ToolAction.OpenSettings
            ),
            triggered
        )
    }

    @Test
    fun cleanedToolkitLayout_normalAndTallScreen_fitsCleanlyWithZeroOverflow() {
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
        composeRule.onNodeWithText("Photo").assertIsDisplayed()
        composeRule.onNodeWithText("App").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_item_photo_studio_hub").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_shortcut_passport_maker").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_shortcut_ai_photo_extender").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_item_settings").assertIsDisplayed()

        val hubBounds = composeRule.onNodeWithTag("tool_item_photo_studio_hub").getUnclippedBoundsInRoot()
        assertTrue("Hub card exceeds width", hubBounds.right <= 413.dp)
    }

    @Test
    fun sharedModelDownload_updatesMiganAndSurvivesColdReopenOffline() {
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

        val result = runBlocking {
            OnDeviceAiModelManager.ensureModelDownloaded(context, OnDeviceAiModel.MIGAN_EXTENDER)
        }
        assertTrue("Download should succeed: ${result.exceptionOrNull()}", result.isSuccess)
        val savedFile: File = OnDeviceAiModelManager.getModelFile(context, OnDeviceAiModel.MIGAN_EXTENDER)
        assertTrue("Saved model file must exist", savedFile.exists())
        assertArrayEquals(payload, savedFile.readBytes())

        assertTrue(OnDeviceAiModelManager.isModelReadyCached(OnDeviceAiModel.MIGAN_EXTENDER))
        assertTrue(MiganModelManager.isModelReadyCached())
        assertEquals(1, requestCount.get())

        OnDeviceAiModelManager.resetInMemoryStateForTesting()
        httpServer.stop(0)
        server = null

        runBlocking {
            OnDeviceAiModelManager.refreshAllStatusesAsync(context)
        }
        assertTrue(OnDeviceAiModelManager.isModelReadyCached(OnDeviceAiModel.MIGAN_EXTENDER))
    }

    @Test
    fun failedDownload_preservesPartFile_andResumesWithHttp206RangeHeader() {
        val fullPayload = ByteArray(20_000) { ((it * 7) % 253).toByte() }
        val splitPoint = 8_000
        val attemptCounter = AtomicInteger(0)
        val capturedRangeHeader = AtomicReference<String?>(null)

        val httpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/models/") { exchange ->
                val attempt = attemptCounter.incrementAndGet()
                if (attempt == 1) {
                    exchange.sendResponseHeaders(200, fullPayload.size.toLong())
                    exchange.responseBody.use { out ->
                        out.write(fullPayload, 0, splitPoint)
                        out.flush()
                    }
                } else {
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

        val firstResult = runBlocking {
            OnDeviceAiModelManager.ensureModelDownloaded(context, OnDeviceAiModel.MODNET_PERSON)
        }
        assertTrue("First truncated download must fail", firstResult.isFailure)
        val partFile = OnDeviceAiModelManager.getTempFile(context, OnDeviceAiModel.MODNET_PERSON)
        assertTrue("Partial .part file must be preserved for resume", partFile.exists())
        assertEquals(splitPoint.toLong(), partFile.length())

        OnDeviceAiModelManager.resetInMemoryStateForTesting()
        runBlocking {
            OnDeviceAiModelManager.refreshAllStatusesAsync(context)
        }
        assertTrue(OnDeviceAiModelManager.observeState(OnDeviceAiModel.MODNET_PERSON).value is OnDeviceModelState.Error)

        val secondResult = runBlocking {
            OnDeviceAiModelManager.ensureModelDownloaded(context, OnDeviceAiModel.MODNET_PERSON)
        }
        assertTrue("Resumed download must succeed: ${secondResult.exceptionOrNull()}", secondResult.isSuccess)
        assertEquals("bytes=$splitPoint-", capturedRangeHeader.get())

        val finalFile = OnDeviceAiModelManager.getModelFile(context, OnDeviceAiModel.MODNET_PERSON)
        assertArrayEquals(fullPayload, finalFile.readBytes())
        assertTrue(OnDeviceAiModelManager.observeState(OnDeviceAiModel.MODNET_PERSON).value is OnDeviceModelState.Ready)
    }

    @Test
    fun backgroundDownload_enqueuesWorkManagerUniqueJob_whenTriggered() {
        OnDeviceAiModelManager.startBackgroundDownload(context, OnDeviceAiModel.MIGAN_EXTENDER)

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
