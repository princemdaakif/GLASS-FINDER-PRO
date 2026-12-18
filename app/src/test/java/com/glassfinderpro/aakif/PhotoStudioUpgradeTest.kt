package com.glassfinderpro.aakif

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.glassfinderpro.aakif.ui.theme.AppThemeMode
import com.glassfinderpro.aakif.ui.theme.MyApplicationTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.nio.charset.StandardCharsets
import kotlin.math.abs
import kotlin.math.max

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xhdpi")
class PhotoStudioUpgradeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun edgeBorderAnalyzer_distinguishesUniformStudioFromNoisyBackground() {
        val uniformBmp = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888).apply {
            eraseColor(0xFF1E3A8A.toInt())
        }
        val uniformStats = PhotoProcessingUtils.analyzeEdgeBorders(uniformBmp)
        assertTrue("Uniform background must detect stdDev < 18", uniformStats.isUniformOrGradient(18.0))
        assertEquals(0xFF1E3A8A.toInt(), uniformStats.overallColor)

        val noisyBmp = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
        for (y in 0 until 120) {
            for (x in 0 until 120) {
                noisyBmp.setPixel(x, y, if (((x / 4) + (y / 4)) % 2 == 0) Color.BLACK else Color.WHITE)
            }
        }
        val noisyStats = PhotoProcessingUtils.analyzeEdgeBorders(noisyBmp)
        assertFalse("High-contrast checkerboard must require AI scene", noisyStats.isUniformOrGradient(18.0))
    }

    @Test
    fun jpegAndPngDpiWriters_andTargetKbCompressor_meetExactSpecs() {
        val textured = Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888)
        val c = Canvas(textured)
        val p = Paint()
        for (i in 0 until 120) {
            p.color = Color.rgb((i * 19) % 255, (i * 43) % 255, (i * 71) % 255)
            c.drawRect((i * 5f) % 580f, (i * 7f) % 780f, ((i * 5f) % 580f) + 32f, ((i * 7f) % 780f) + 32f, p)
        }

        // JFIF 300 DPI check
        val jpg300 = PhotoProcessingUtils.encodeJpegWithDpi(textured, quality = 92, dpi = 300)
        assertEquals(0x01.toByte(), jpg300[13]) // units = DPI
        val xDpi = ((jpg300[14].toInt() and 0xFF) shl 8) or (jpg300[15].toInt() and 0xFF)
        val yDpi = ((jpg300[16].toInt() and 0xFF) shl 8) or (jpg300[17].toInt() and 0xFF)
        assertEquals(300, xDpi)
        assertEquals(300, yDpi)

        // PNG pHYs 300 DPI check (300 / 0.0254 = 11811 ppm)
        val png300 = PhotoProcessingUtils.encodePngWithDpi(textured, dpi = 300)
        val pngHeaderStr = String(png300, 37, 4, StandardCharsets.US_ASCII)
        assertEquals("pHYs", pngHeaderStr)

        // Target <= 50 KB compressor check at 200 DPI
        val compressed = PhotoProcessingUtils.compressJpegToTargetKb(textured, targetKb = 50, dpi = 200)
        assertTrue(
            "Compressed size ${compressed.bytes.size} bytes must be <= 50 KB",
            compressed.bytes.size <= 50 * 1024
        )
        val panDpi = ((compressed.bytes[14].toInt() and 0xFF) shl 8) or (compressed.bytes[15].toInt() and 0xFF)
        assertEquals(200, panDpi)
    }

    @Test
    fun photoExtender_autoSkipsMiganOnPlainEdges_andBlurEdgeRendersCleanlyOffline() = runBlocking {
        val studioPhoto = Bitmap.createBitmap(160, 200, Bitmap.Config.ARGB_8888).apply {
            eraseColor(0xFF0EA5E9.toInt())
        }
        val autoCfg = ExtenderConfig(
            aspectPreset = ExtenderAspectPreset.RATIO_16_9,
            fillMode = ExtenderFillMode.AUTO,
            maxLongSidePx = 640
        )
        assertFalse(
            "Uniform border in AUTO mode must NOT require downloading/running MI-GAN",
            MiganPhotoExtenderEngine.requiresMiganModel(studioPhoto, autoCfg)
        )
        val extendedAuto = MiganPhotoExtenderEngine.extendPhoto(context, studioPhoto, autoCfg)
        assertTrue(extendedAuto.width > studioPhoto.width)
        val sampleLeftPx = extendedAuto.getPixel(4, extendedAuto.height / 2)
        assertTrue(
            "Extended left border should match cyan edge",
            abs(Color.blue(sampleLeftPx) - Color.blue(0xFF0EA5E9.toInt())) < 8
        )

        val blurEdgeCfg = autoCfg.copy(fillMode = ExtenderFillMode.BLUR_EDGE)
        assertFalse(MiganPhotoExtenderEngine.requiresMiganModel(studioPhoto, blurEdgeCfg))
        val extendedBlur = MiganPhotoExtenderEngine.extendPhoto(context, studioPhoto, blurEdgeCfg)
        assertEquals(extendedAuto.width, extendedBlur.width)
        assertEquals(extendedAuto.height, extendedBlur.height)
    }

    @Test
    fun magicEraser_smartColorPatchRemovesLabelOfflineWithoutModel() = runBlocking {
        val w = 120
        val h = 120
        val src = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            eraseColor(0xFFF3F4F6.toInt())
        }
        // Paint a dark red sticker at center (50..70, 50..70)
        for (y in 50 until 70) {
            for (x in 50 until 70) {
                src.setPixel(x, y, Color.RED)
            }
        }
        val stroke = EraserBrushStroke(
            points = listOf(0.44f to 0.5f, 0.56f to 0.5f),
            normalizedRadius = 0.14f
        )

        val cleaned = MagicEraserEngine.eraseObjects(
            context = context,
            sourceBitmap = src,
            strokes = listOf(stroke),
            mode = EraserFillMode.SMART_PATCH
        )

        val centerPx = cleaned.getPixel(60, 60)
        assertTrue(
            "Patched center pixel should adopt light grey background, not red",
            Color.green(centerPx) > 200 && Color.blue(centerPx) > 200
        )
        // Corner remains untouched
        assertEquals(0xFFF3F4F6.toInt(), cleaned.getPixel(5, 5))
    }

    @Test
    fun imageUpscaler_capsLongestOutputSideAt4096Px() {
        val target4x = ImageUpscalerEngine.computeTargetDimensions(
            srcW = 1600,
            srcH = 1200,
            scale = UpscaleFactor.X4,
            fastModeFor2x = false
        )
        assertTrue(target4x.wasCappedToMaxSide)
        assertTrue(
            "Max dimension ${max(target4x.outputW, target4x.outputH)} must not exceed 4096",
            max(target4x.outputW, target4x.outputH) <= ImageUpscalerEngine.MAX_OUTPUT_SIDE
        )

        val smallTarget2x = ImageUpscalerEngine.computeTargetDimensions(
            srcW = 400,
            srcH = 300,
            scale = UpscaleFactor.X2,
            fastModeFor2x = true
        )
        assertFalse(smallTarget2x.wasCappedToMaxSide)
        assertEquals(800, smallTarget2x.outputW)
        assertEquals(600, smallTarget2x.outputH)
    }

    @Test
    fun passportPresets_singleRenderWithSuitAndStrip_andMultiCustomerPrintSheetPdf() = runBlocking {
        val catalog = PassportPresetsCatalog.presets.associateBy { it.id }

        assertEquals(413 to 531, catalog.getValue("indian_passport").let { it.pixelWidth() to it.pixelHeight() })
        assertEquals(600 to 600, catalog.getValue("square_2x2").let { it.pixelWidth() to it.pixelHeight() })
        assertEquals(197 to 276, catalog.getValue("pan_nsdl").let { it.pixelWidth() to it.pixelHeight() })
        assertEquals(200, catalog.getValue("pan_nsdl").dpi)
        assertEquals(508 to 650, catalog.getValue("uae_visa").let { it.pixelWidth() to it.pixelHeight() })
        assertEquals(531 to 236, catalog.getValue("signature_kb").let { it.pixelWidth() to it.pixelHeight() })

        val personPhoto = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply {
            eraseColor(0xFFFDE68A.toInt())
        }
        val cfg = PassportEditConfig(
            preset = catalog.getValue("indian_passport"),
            bgSwatch = PassportBgSwatch.ORIGINAL,
            suitStyle = FormalSuitStyle.DARK_BLAZER_TIE,
            includeNameDateStrip = true,
            personNameText = "Aakif Khan",
            photoDateText = "18-12-2026",
            drawCutBorder = true
        )
        val renderedPassport = PassportSheetRenderer.renderSinglePassportPhoto(personPhoto, null, cfg)
        assertEquals(413, renderedPassport.width)
        assertEquals(531, renderedPassport.height)

        // Bottom strip should be pure white band with black text rendered inside
        assertEquals(Color.WHITE, renderedPassport.getPixel(8, 520))

        // Multi-customer 4x6 print sheet @ 300 DPI (1200x1800)
        val customer2Photo = Bitmap.createBitmap(413, 531, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.CYAN)
        }
        val sheetRes = PassportSheetRenderer.renderPrintSheet(
            customers = listOf(
                PassportCustomerSlot("c1", "Customer 1", renderedPassport, copies = 4, widthMm = 35f, heightMm = 45f),
                PassportCustomerSlot("c2", "Customer 2", customer2Photo, copies = 4, widthMm = 35f, heightMm = 45f)
            ),
            sheetConfig = PrintSheetConfig(paperPreset = PrintPaperPreset.PAPER_4X6, drawCutGuides = true)
        )
        assertEquals(1200, sheetRes.bitmap.width)
        assertEquals(1800, sheetRes.bitmap.height)
        assertEquals(8, sheetRes.placedCount)

        // Export PDF bytes via PdfDocument
        val pdfBytes = PassportSheetRenderer.exportPrintSheetPdfBytes(sheetRes.bitmap, 4f, 6f)
        val pdfHeader = String(pdfBytes, 0, minOf(5, pdfBytes.size), StandardCharsets.US_ASCII)
        assertEquals("%PDF-", pdfHeader)
    }

    @Test
    fun photoStudioHub_rendersHeroAndAllFourCategories_andLaunchesCorrectTool() {
        val launchedTargets = mutableListOf<HubToolLaunchTarget>()
        composeRule.setContent {
            MyApplicationTheme(themeMode = AppThemeMode.PRO_DARK.key) {
                PhotoStudioHubScreen(
                    onOpenTool = { launchedTargets.add(it) },
                    onBackClick = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("passport_hero_card").assertIsDisplayed()
        composeRule.onNodeWithTag("hub_category_passport_id").assertIsDisplayed()
        composeRule.onNodeWithTag("hub_tool_passport_maker").performClick()

        composeRule.onNodeWithTag("photo_studio_hub_list")
            .performScrollToNode(hasTestTag("hub_category_extend_cleanup"))
        composeRule.onNodeWithTag("hub_category_extend_cleanup").assertIsDisplayed()
        composeRule.onNodeWithTag("photo_studio_hub_list")
            .performScrollToNode(hasTestTag("hub_tool_ai_photo_extender"))
        composeRule.onNodeWithTag("hub_tool_ai_photo_extender").performClick()

        composeRule.onNodeWithTag("photo_studio_hub_list")
            .performScrollToNode(hasTestTag("hub_tool_bg_color_changer"))
        composeRule.onNodeWithTag("hub_tool_bg_color_changer").performClick()

        assertEquals(3, launchedTargets.size)
        assertEquals(AppToolId.PASSPORT_PHOTO_STUDIO, launchedTargets[0].toolId)
        assertEquals(PassportStudioLaunchMode.PASSPORT.id, launchedTargets[0].launchArg)
        assertEquals(AppToolId.AI_PHOTO_EXTENDER, launchedTargets[1].toolId)
        assertEquals(AppToolId.BLUR_BACKGROUND, launchedTargets[2].toolId)
        assertEquals("color", launchedTargets[2].launchArg)
    }

    @Test
    fun passportStudioScreen_rendersTabsPresetsAndActionsCleanly_andA4QuickPillWorks() {
        composeRule.setContent {
            MyApplicationTheme(themeMode = AppThemeMode.PRO_DARK.key) {
                PassportPhotoStudioScreen(
                    initialMode = PassportStudioLaunchMode.PASSPORT,
                    showSnackbar = {},
                    onBackClick = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("PASSPORT, STAMP & VISA STUDIO").assertIsDisplayed()
        composeRule.onNodeWithTag("passport_tab_crop_size").assertIsDisplayed()
        composeRule.onNodeWithTag("passport_tab_bg_suit").assertIsDisplayed()
        composeRule.onNodeWithTag("passport_tab_retouch").assertIsDisplayed()
        composeRule.onNodeWithTag("passport_quick_a4_sheet_pill").assertIsDisplayed()

        // Tap "A4 Sheet" quick pill under SIZE & ALIGN -> jumps straight to PRINT SHEET with A4 selected
        composeRule.onNodeWithTag("passport_quick_a4_sheet_pill").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("passport_paper_paper_4x6").assertIsDisplayed()
        composeRule.onNodeWithTag("passport_paper_paper_5x7").assertIsDisplayed()
        composeRule.onNodeWithTag("passport_paper_paper_a4").assertIsDisplayed()
        composeRule.onNodeWithTag("passport_paper_custom_grid").assertIsDisplayed()
        composeRule.onNodeWithText("2480×3508 px · Fits 30").assertIsDisplayed()
        composeRule.onNodeWithTag("passport_sheet_gap_slider").assertIsDisplayed()
        composeRule.onNodeWithTag("passport_add_customer_button").assertIsDisplayed()
        composeRule.onNodeWithTag("passport_export_pdf_button").assertIsDisplayed()
        composeRule.onNodeWithTag("passport_print_button").assertIsDisplayed()
    }

    @Test
    fun passportStudioScreen_customColorCancelPreservesPreviousBlueColor() {
        composeRule.setContent {
            MyApplicationTheme(themeMode = AppThemeMode.PRO_DARK.key) {
                PassportPhotoStudioScreen(
                    initialMode = PassportStudioLaunchMode.PASSPORT,
                    showSnackbar = {},
                    onBackClick = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Switch to BG & Suit tab and select Blue (#93C5FD)
        composeRule.onNodeWithTag("passport_tab_bg_suit").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("passport_bg_passport_blue").performClick()
        composeRule.waitForIdle()

        // Open Custom Pick Colour dialog -> must initialize to active Blue (#93C5FD), NOT #FFFFFF
        composeRule.onNodeWithTag("passport_bg_swatch_row")
            .performScrollToNode(hasTestTag("passport_bg_custom"))
        composeRule.onNodeWithTag("passport_bg_custom").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Pick Colour").assertIsDisplayed()
        composeRule.onNodeWithText("#93C5FD").assertIsDisplayed()

        // Tap Cancel -> must dismiss without resetting to White
        composeRule.onNodeWithTag("passport_color_picker_cancel").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Pick Colour").assertDoesNotExist()

        // Reopen Custom -> still initialized to Blue (#93C5FD), proving Cancel left Blue untouched!
        composeRule.onNodeWithTag("passport_bg_swatch_row")
            .performScrollToNode(hasTestTag("passport_bg_custom"))
        composeRule.onNodeWithTag("passport_bg_custom").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("#93C5FD").assertIsDisplayed()
    }

    @Test
    fun passportSheetRenderer_a4And5x7PrintSheetsFitExpected300DpiCounts() = runBlocking {
        val samplePhoto = Bitmap.createBitmap(413, 531, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.CYAN)
        }
        val a4Res = PassportSheetRenderer.renderPrintSheet(
            customers = listOf(PassportCustomerSlot("c1", "Customer 1", samplePhoto, copies = 35)),
            sheetConfig = PrintSheetConfig(paperPreset = PrintPaperPreset.PAPER_A4, drawCutGuides = true)
        )
        assertEquals(2480, a4Res.bitmap.width)
        assertEquals(3508, a4Res.bitmap.height)
        assertEquals(30, a4Res.placedCount)

        val fiveBySevenRes = PassportSheetRenderer.renderPrintSheet(
            customers = listOf(PassportCustomerSlot("c1", "Customer 1", samplePhoto, copies = 12)),
            sheetConfig = PrintSheetConfig(paperPreset = PrintPaperPreset.PAPER_5X7, drawCutGuides = true)
        )
        assertEquals(1500, fiveBySevenRes.bitmap.width)
        assertEquals(2100, fiveBySevenRes.bitmap.height)
        assertEquals(9, fiveBySevenRes.placedCount)
    }

    @Test
    fun inpaintingEngine_smoothDarkCornerVignetteRoutesToStudioGradient_andExtendsCleanly() = runBlocking {
        // Dark-blue studio backdrop with gentle vignette corners (should NEVER trigger MI-GAN hallucinations)
        val w = 160
        val h = 200
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val nx = (x - w * 0.5f) / (w * 0.5f)
                val ny = (y - h * 0.5f) / (h * 0.5f)
                val vig = (1f - 0.16f * (nx * nx + ny * ny)).coerceIn(0.65f, 1f)
                val r = (36 * vig).toInt().coerceIn(0, 255)
                val g = (82 * vig).toInt().coerceIn(0, 255)
                val b = (168 * vig).toInt().coerceIn(0, 255)
                bmp.setPixel(x, y, Color.rgb(r, g, b))
            }
        }

        val cfg = ExtenderConfig(
            aspectPreset = ExtenderAspectPreset.RATIO_16_9,
            fillMode = ExtenderFillMode.AUTO,
            maxLongSidePx = 640
        )
        val summary = InpaintingEngine.inspectExtenderRoute(bmp, cfg, ModelRegistryState())
        assertEquals("AUTO -> Studio Gradient", summary.routeBadge)
        assertEquals(null, summary.usesOnnxModel)

        val result = InpaintingEngine.extendPhotoWithRoute(context, bmp, cfg)
        assertEquals("AUTO -> Studio Gradient", result.routeBadge)
        assertTrue(result.bitmap.width > bmp.width)
        val leftEdgePx = result.bitmap.getPixel(6, result.bitmap.height / 2)
        // Extended edge stays blue-toned, never neutral grey or magenta
        assertTrue(
            "Expected blue channel > red channel on extended edge, got R=${Color.red(leftEdgePx)} B=${Color.blue(leftEdgePx)}",
            Color.blue(leftEdgePx) > Color.red(leftEdgePx) + 40
        )
    }

    @Test
    fun inpaintingEngine_texturedPatternRoutesToTextureMatchOffline_whenZeroModelsDownloaded() = runBlocking {
        val w = 160
        val h = 160
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val c = if (((x / 4) + (y / 4)) % 2 == 0) Color.rgb(210, 180, 140) else Color.rgb(120, 90, 60)
                bmp.setPixel(x, y, c)
            }
        }

        val cfg = ExtenderConfig(
            aspectPreset = ExtenderAspectPreset.RATIO_16_9,
            fillMode = ExtenderFillMode.AUTO,
            maxLongSidePx = 480
        )
        val summary = InpaintingEngine.inspectExtenderRoute(bmp, cfg, ModelRegistryState())
        assertEquals("AUTO -> Texture Match", summary.routeBadge)
        assertEquals(null, summary.usesOnnxModel)

        val res = InpaintingEngine.extendPhotoWithRoute(context, bmp, cfg)
        assertEquals("AUTO -> Texture Match", res.routeBadge)
        assertEquals(480, res.bitmap.width)
    }

    @Test
    fun upscalerEngine_upscaleSmartWorksOfflineWithoutModels_andAutoAlignIsSafe() = runBlocking {
        val small = Bitmap.createBitmap(120, 90, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(small)
        canvas.drawColor(Color.rgb(30, 64, 175))
        val paint = Paint().apply { color = Color.WHITE; strokeWidth = 4f }
        canvas.drawLine(10f, 10f, 110f, 80f, paint)

        val upscaled2x = UpscalerEngine.upscaleSmart(
            context = context,
            sourceBitmap = small,
            scale = UpscaleFactor.X2,
            fastModeFor2x = true,
            enableSharpness = true,
            enableDenoise = false,
            cancelFlag = java.util.concurrent.atomic.AtomicBoolean(false),
            onProgress = {}
        )
        assertEquals(240, upscaled2x.width)
        assertEquals(180, upscaled2x.height)

        val alignResult = PassportSheetRenderer.autoAlignFace(small, 35f / 45f)
        assertTrue(alignResult.statusMessage.isNotBlank())
    }

    @Test
    fun photoStudioHub_displaysTitleAndOpensOfflineModelManagerSheet() {
        composeRule.setContent {
            MyApplicationTheme(themeMode = AppThemeMode.PRO_DARK.key) {
                PhotoStudioHubScreen(
                    onOpenTool = {},
                    onBackClick = {},
                    showSnackbar = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("AI PHOTO SHOP TOOLS").assertIsDisplayed()
        composeRule.onNodeWithTag("hub_model_manager_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("offline_model_manager_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("offline_model_row_${OfflineModelId.LAMA_INT8.id}").assertIsDisplayed()
    }
}
