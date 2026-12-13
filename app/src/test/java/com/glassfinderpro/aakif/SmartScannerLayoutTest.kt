package com.glassfinderpro.aakif

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.glassfinderpro.aakif.ui.theme.MyApplicationTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w480dp-h1040dp-xhdpi")
class SmartScannerLayoutTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private data class ViewportSpec(
        val label: String,
        val widthDp: Int,
        val heightDp: Int,
        val topInsetDp: Int,
        val bottomInsetDp: Int,
        val fontScale: Float
    )

    private fun verifyLayout(
        spec: ViewportSpec,
        mode: SmartScannerMode = SmartScannerMode.AUTO
    ) {
        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = baseDensity.density,
                    fontScale = spec.fontScale
                )
            ) {
                MyApplicationTheme {
                    Box(modifier = Modifier.size(spec.widthDp.dp, spec.heightDp.dp)) {
                        SmartScannerHudOverlay(
                            hasCameraPermission = true,
                            permissionDenied = false,
                            isFrontCamera = false,
                            isTorchOn = false,
                            activeMode = mode,
                            selectedZoomLabel = "1x",
                            isCapturingFrame = false,
                            isProcessingBanner = false,
                            bannerText = null,
                            liveTickerText = "V2321 • 35824005",
                            instructionText = "Align IMEI barcode or printed model code",
                            isDetected = false,
                            reduceAnimations = true,
                            safeDrawingInsets = WindowInsets(
                                left = 0.dp,
                                top = spec.topInsetDp.dp,
                                right = 0.dp,
                                bottom = spec.bottomInsetDp.dp
                            ),
                            onDismiss = {},
                            onToggleTorch = {},
                            onSwitchCamera = {},
                            onOpenGallery = {},
                            onSelectMode = {},
                            onSelectZoomLabel = {},
                            onCaptureClick = {},
                            onRightActionClick = {},
                            onRequestCameraPermission = {},
                            cameraContent = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color(0xFF10151E))
                                )
                            }
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()

        val eps = 0.75.dp
        val safeTop = spec.topInsetDp.dp
        val safeBottom = (spec.heightDp - spec.bottomInsetDp).dp
        val maxW = spec.widthDp.dp

        fun boundsOf(tag: String): DpRect {
            val node = composeTestRule.onNodeWithTag(tag, useUnmergedTree = true)
            node.assertIsDisplayed()
            return node.getUnclippedBoundsInRoot()
        }

        fun assertInsideSafeViewport(name: String, rect: DpRect) {
            assertTrue(
                "${spec.label} [$mode] $name left=${rect.left} < 0dp",
                rect.left >= -eps
            )
            assertTrue(
                "${spec.label} [$mode] $name right=${rect.right} > $maxW",
                rect.right <= maxW + eps
            )
            assertTrue(
                "${spec.label} [$mode] $name top=${rect.top} < safeTop=$safeTop",
                rect.top >= safeTop - eps
            )
            assertTrue(
                "${spec.label} [$mode] $name bottom=${rect.bottom} > safeBottom=$safeBottom",
                rect.bottom <= safeBottom + eps
            )
        }

        fun assertMinTouchTarget(name: String, rect: DpRect, minW: Dp = 40.dp, minH: Dp = 40.dp) {
            assertTrue(
                "${spec.label} [$mode] $name width=${rect.width} < $minW",
                rect.width >= minW - eps
            )
            assertTrue(
                "${spec.label} [$mode] $name height=${rect.height} < $minH",
                rect.height >= minH - eps
            )
        }

        // 1. Top row: Close, Title, Flash, Switch, Gallery (40-44dp buttons)
        val topBar = boundsOf("scanner_top_bar")
        val close = boundsOf("scanner_close_button")
        val title = boundsOf("scanner_title")
        val torch = boundsOf("scanner_torch_button")
        val flip = boundsOf("scanner_flip_button")
        val gallery = boundsOf("scanner_gallery_button")

        listOf(
            "topBar" to topBar,
            "close" to close,
            "title" to title,
            "torch" to torch,
            "flip" to flip,
            "gallery" to gallery
        ).forEach { (name, rect) -> assertInsideSafeViewport(name, rect) }

        listOf("close" to close, "torch" to torch, "flip" to flip, "gallery" to gallery)
            .forEach { (name, rect) ->
                assertMinTouchTarget(name, rect, minW = 40.dp, minH = 40.dp)
                assertTrue("${spec.label} $name width=${rect.width} > 44dp", rect.width <= 44.dp + eps)
                assertTrue("${spec.label} $name height=${rect.height} > 44dp", rect.height <= 44.dp + eps)
            }

        assertTrue("${spec.label} close overlaps title", close.right <= title.left + eps)
        assertTrue("${spec.label} title overlaps torch", title.right <= torch.left + eps)
        assertTrue("${spec.label} torch overlaps flip", torch.right <= flip.left + eps)
        assertTrue("${spec.label} flip overlaps gallery", flip.right <= gallery.left + eps)

        // 2. Slim mode selector (~40dp high, 4 segments with >=40dp touch targets)
        val modeBar = boundsOf("scanner_mode_bar")
        val modeAuto = boundsOf("scanner_mode_auto")
        val modeImei = boundsOf("scanner_mode_imei")
        val modeCode = boundsOf("scanner_mode_model_code")
        val modeLens = boundsOf("scanner_mode_google_lens")

        assertInsideSafeViewport("modeBar", modeBar)
        assertTrue("${spec.label} modeBar height=${modeBar.height} not ~40dp", modeBar.height in 38.dp..44.dp)
        assertTrue("${spec.label} topBar overlaps modeBar", topBar.bottom <= modeBar.top + eps)

        listOf(
            "modeAuto" to modeAuto,
            "modeImei" to modeImei,
            "modeCode" to modeCode,
            "modeLens" to modeLens
        ).forEach { (name, rect) ->
            assertInsideSafeViewport(name, rect)
            assertMinTouchTarget(name, rect, minW = 40.dp, minH = 40.dp)
        }
        assertTrue("${spec.label} modeAuto overlaps modeImei", modeAuto.right <= modeImei.left + eps)
        assertTrue("${spec.label} modeImei overlaps modeCode", modeImei.right <= modeCode.left + eps)
        assertTrue("${spec.label} modeCode overlaps modeLens", modeCode.right <= modeLens.left + eps)

        // 3. Middle scan frame sized proportionally inside remaining space
        val frame = boundsOf("scanner_viewfinder_frame")
        assertInsideSafeViewport("viewfinderFrame", frame)
        assertTrue("${spec.label} frame width=${frame.width} too small", frame.width >= 100.dp)
        assertTrue("${spec.label} frame height=${frame.height} too small", frame.height >= 44.dp)
        assertTrue("${spec.label} modeBar overlaps frame", modeBar.bottom <= frame.top + eps)

        // 4. Bottom bar pinned above nav bar: Zoom (1x/1.5x/2x), Capture (64dp), Right button
        val bottomBar = boundsOf("scanner_bottom_bar")
        val capture = boundsOf("scanner_capture_button")
        val rightBtn = boundsOf("scanner_manual_entry_button")

        assertInsideSafeViewport("bottomBar", bottomBar)
        assertInsideSafeViewport("capture", capture)
        assertInsideSafeViewport("rightBtn", rightBtn)

        assertTrue("${spec.label} frame overlaps bottomBar", frame.bottom <= bottomBar.top + eps)
        assertMinTouchTarget("capture", capture, minW = 64.dp, minH = 64.dp)
        assertMinTouchTarget("rightBtn", rightBtn, minW = 40.dp, minH = 40.dp)
        assertTrue("${spec.label} capture overlaps rightBtn", capture.right <= rightBtn.left + eps)

        if (mode != SmartScannerMode.GOOGLE_LENS) {
            val z1 = boundsOf("scanner_zoom_1x")
            val z15 = boundsOf("scanner_zoom_1.5x")
            val z2 = boundsOf("scanner_zoom_2x")

            listOf("zoom1x" to z1, "zoom1.5x" to z15, "zoom2x" to z2).forEach { (name, rect) ->
                assertInsideSafeViewport(name, rect)
                assertMinTouchTarget(name, rect, minW = 40.dp, minH = 40.dp)
            }
            assertTrue("${spec.label} zoom1x overlaps zoom1.5x", z1.right <= z15.left + eps)
            assertTrue("${spec.label} zoom1.5x overlaps zoom2x", z15.right <= z2.left + eps)
            assertTrue("${spec.label} zoom2x overlaps capture", z2.right <= capture.left + eps)
        }
    }

    @Test
    fun small_320x640_gestureNav_normalFont() {
        verifyLayout(ViewportSpec("small_320x640_gesture_1x", 320, 640, topInsetDp = 28, bottomInsetDp = 24, fontScale = 1.0f))
    }

    @Test
    fun small_320x640_gestureNav_largestFont() {
        verifyLayout(ViewportSpec("small_320x640_gesture_2x", 320, 640, topInsetDp = 28, bottomInsetDp = 24, fontScale = 2.0f))
    }

    @Test
    fun small_320x640_threeButtonNav_normalFont() {
        verifyLayout(ViewportSpec("small_320x640_3btn_1x", 320, 640, topInsetDp = 44, bottomInsetDp = 48, fontScale = 1.0f))
    }

    @Test
    fun small_320x640_threeButtonNav_largestFont() {
        verifyLayout(ViewportSpec("small_320x640_3btn_2x", 320, 640, topInsetDp = 44, bottomInsetDp = 48, fontScale = 2.0f))
    }

    @Test
    fun normal_390x844_gestureNav_largestFont() {
        verifyLayout(ViewportSpec("normal_390x844_gesture_2x", 390, 844, topInsetDp = 36, bottomInsetDp = 24, fontScale = 2.0f))
    }

    @Test
    fun normal_390x844_threeButtonNav_largestFont() {
        verifyLayout(ViewportSpec("normal_390x844_3btn_2x", 390, 844, topInsetDp = 44, bottomInsetDp = 48, fontScale = 2.0f))
    }

    @Test
    fun tall_412x960_gestureNav_largestFont() {
        verifyLayout(ViewportSpec("tall_412x960_gesture_2x", 412, 960, topInsetDp = 36, bottomInsetDp = 24, fontScale = 2.0f))
    }

    @Test
    fun tall_412x960_threeButtonNav_largestFont() {
        verifyLayout(ViewportSpec("tall_412x960_3btn_2x", 412, 960, topInsetDp = 48, bottomInsetDp = 48, fontScale = 2.0f))
    }

    @Test
    fun small_320x640_threeButtonNav_largestFont_imeiMode() {
        verifyLayout(
            spec = ViewportSpec("small_320x640_3btn_2x_imei", 320, 640, topInsetDp = 44, bottomInsetDp = 48, fontScale = 2.0f),
            mode = SmartScannerMode.IMEI
        )
    }

    @Test
    fun small_320x640_threeButtonNav_largestFont_modelCodeMode() {
        verifyLayout(
            spec = ViewportSpec("small_320x640_3btn_2x_code", 320, 640, topInsetDp = 44, bottomInsetDp = 48, fontScale = 2.0f),
            mode = SmartScannerMode.MODEL_CODE
        )
    }

    @Test
    fun small_320x640_threeButtonNav_largestFont_lensMode() {
        verifyLayout(
            spec = ViewportSpec("small_320x640_3btn_2x_lens", 320, 640, topInsetDp = 44, bottomInsetDp = 48, fontScale = 2.0f),
            mode = SmartScannerMode.GOOGLE_LENS
        )
    }
}
