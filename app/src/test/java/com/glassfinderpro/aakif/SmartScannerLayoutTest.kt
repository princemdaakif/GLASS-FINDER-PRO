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
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w1040dp-h1040dp-xhdpi")
class SmartScannerLayoutTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private data class ViewportSpec(
        val label: String,
        val widthDp: Int,
        val heightDp: Int,
        val leftInsetDp: Int = 0,
        val topInsetDp: Int,
        val rightInsetDp: Int = 0,
        val bottomInsetDp: Int,
        val fontScale: Float = 1.0f,
        val minFrameHeightDp: Dp = 24.dp
    )

    private fun fmt(dp: Dp): String = String.format(Locale.US, "%.1f", dp.value)

    private fun verifyLayout(
        spec: ViewportSpec,
        mode: SmartScannerMode = SmartScannerMode.AUTO,
        hasCameraPermission: Boolean = true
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
                            hasCameraPermission = hasCameraPermission,
                            permissionDenied = !hasCameraPermission,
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
                                left = spec.leftInsetDp.dp,
                                top = spec.topInsetDp.dp,
                                right = spec.rightInsetDp.dp,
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
        val safeLeft = spec.leftInsetDp.dp
        val safeTop = spec.topInsetDp.dp
        val safeRight = (spec.widthDp - spec.rightInsetDp).dp
        val safeBottom = (spec.heightDp - spec.bottomInsetDp).dp

        fun boundsOf(tag: String): DpRect {
            val node = composeTestRule.onNodeWithTag(tag, useUnmergedTree = true)
            node.assertIsDisplayed()
            return node.getUnclippedBoundsInRoot()
        }

        fun assertInsideSafeViewport(name: String, rect: DpRect) {
            assertTrue(
                "${spec.label} [$mode] $name left=${rect.left} < safeLeft=$safeLeft",
                rect.left >= safeLeft - eps
            )
            assertTrue(
                "${spec.label} [$mode] $name right=${rect.right} > safeRight=$safeRight",
                rect.right <= safeRight + eps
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
        val gallery = boundsOf("scanner_gallery_button")

        assertInsideSafeViewport("topBar", topBar)
        assertInsideSafeViewport("close", close)
        assertInsideSafeViewport("title", title)
        assertInsideSafeViewport("gallery", gallery)

        listOf("close" to close, "gallery" to gallery).forEach { (name, rect) ->
            assertMinTouchTarget(name, rect, minW = 40.dp, minH = 40.dp)
            assertTrue("${spec.label} $name width=${rect.width} > 44dp", rect.width <= 44.dp + eps)
            assertTrue("${spec.label} $name height=${rect.height} > 44dp", rect.height <= 44.dp + eps)
        }
        assertTrue("${spec.label} close overlaps title", close.right <= title.left + eps)

        if (hasCameraPermission) {
            val torch = boundsOf("scanner_torch_button")
            val flip = boundsOf("scanner_flip_button")
            listOf("torch" to torch, "flip" to flip).forEach { (name, rect) ->
                assertInsideSafeViewport(name, rect)
                assertMinTouchTarget(name, rect, minW = 40.dp, minH = 40.dp)
                assertTrue("${spec.label} $name width=${rect.width} > 44dp", rect.width <= 44.dp + eps)
                assertTrue("${spec.label} $name height=${rect.height} > 44dp", rect.height <= 44.dp + eps)
            }
            assertTrue("${spec.label} title overlaps torch", title.right <= torch.left + eps)
            assertTrue("${spec.label} torch overlaps flip", torch.right <= flip.left + eps)
            assertTrue("${spec.label} flip overlaps gallery", flip.right <= gallery.left + eps)
        } else {
            assertTrue("${spec.label} title overlaps gallery", title.right <= gallery.left + eps)
        }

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

        // 3. Middle scan area (weight 1f) shrinks first on short screens
        val middleArea = boundsOf("scanner_middle_area")
        assertInsideSafeViewport("middleArea", middleArea)
        assertTrue("${spec.label} modeBar overlaps middleArea", modeBar.bottom <= middleArea.top + eps)

        val frameHeightStr = if (hasCameraPermission) {
            val frame = boundsOf("scanner_viewfinder_frame")
            assertInsideSafeViewport("viewfinderFrame", frame)
            assertTrue("${spec.label} frame width=${frame.width} too small", frame.width >= 96.dp)
            assertTrue(
                "${spec.label} frame height=${frame.height} < ${spec.minFrameHeightDp}",
                frame.height >= spec.minFrameHeightDp - eps
            )
            assertTrue("${spec.label} modeBar overlaps frame", modeBar.bottom <= frame.top + eps)
            fmt(frame.height)
        } else {
            "perm_card"
        }

        // 4. Bottom bar pinned above nav bar: Zoom (1x/1.5x/2x), Capture (64dp), Right button
        val bottomBar = boundsOf("scanner_bottom_bar")
        val capture = boundsOf("scanner_capture_button")
        val rightBtn = boundsOf("scanner_manual_entry_button")

        assertInsideSafeViewport("bottomBar", bottomBar)
        assertInsideSafeViewport("capture", capture)
        assertInsideSafeViewport("rightBtn", rightBtn)

        assertTrue("${spec.label} middleArea overlaps bottomBar", middleArea.bottom <= bottomBar.top + eps)
        assertMinTouchTarget("capture", capture, minW = 64.dp, minH = 64.dp)
        assertMinTouchTarget("rightBtn", rightBtn, minW = 40.dp, minH = 40.dp)
        assertTrue("${spec.label} capture overlaps rightBtn", capture.right <= rightBtn.left + eps)

        var zoomLog = "n/a"
        if (hasCameraPermission && mode != SmartScannerMode.GOOGLE_LENS) {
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
            zoomLog = "${fmt(z1.top)}..${fmt(z1.bottom)}dp"
        }

        val fullyVisible = bottomBar.top >= safeTop - eps &&
            bottomBar.bottom <= safeBottom + eps &&
            capture.bottom <= safeBottom + eps &&
            rightBtn.bottom <= safeBottom + eps

        println(
            "[SmartScannerLayout] ${spec.label} (${spec.widthDp}x${spec.heightDp}dp, navBottom=${spec.bottomInsetDp}dp): " +
                "windowHeight=${spec.heightDp}dp, safeBottom=${fmt(safeBottom)}dp, " +
                "bottomRow=${fmt(bottomBar.top)}..${fmt(bottomBar.bottom)}dp, " +
                "capture=${fmt(capture.top)}..${fmt(capture.bottom)}dp, " +
                "zoom=$zoomLog, rightBtn=${fmt(rightBtn.top)}..${fmt(rightBtn.bottom)}dp, " +
                "frameH=${frameHeightStr}dp, fullyVisible=$fullyVisible"
        )
        assertTrue("${spec.label} bottom row not fully visible inside safeBottom=$safeBottom", fullyVisible)
    }

    // --- 320x640 (small phone) ---

    @Test
    fun portrait_320x640_gestureNav() {
        verifyLayout(ViewportSpec("320x640_gesture", 320, 640, topInsetDp = 28, bottomInsetDp = 24))
    }

    @Test
    fun portrait_320x640_threeButtonNav() {
        verifyLayout(ViewportSpec("320x640_3button", 320, 640, topInsetDp = 36, bottomInsetDp = 48))
    }

    @Test
    fun portrait_320x640_threeButtonNav_largestFont() {
        verifyLayout(ViewportSpec("320x640_3button_font2x", 320, 640, topInsetDp = 44, bottomInsetDp = 48, fontScale = 2.0f))
    }

    // --- 360x800 (standard phone) ---

    @Test
    fun portrait_360x800_gestureNav() {
        verifyLayout(ViewportSpec("360x800_gesture", 360, 800, topInsetDp = 32, bottomInsetDp = 24))
    }

    @Test
    fun portrait_360x800_threeButtonNav() {
        verifyLayout(ViewportSpec("360x800_3button", 360, 800, topInsetDp = 36, bottomInsetDp = 48))
    }

    // --- 412x915 (modern tall phone) ---

    @Test
    fun portrait_412x915_gestureNav() {
        verifyLayout(ViewportSpec("412x915_gesture", 412, 915, topInsetDp = 36, bottomInsetDp = 24))
    }

    @Test
    fun portrait_412x915_threeButtonNav() {
        verifyLayout(ViewportSpec("412x915_3button", 412, 915, topInsetDp = 44, bottomInsetDp = 48))
    }

    // --- Landscape viewports (gesture & 3-button, including display cutout) ---

    @Test
    fun landscape_640x320_gestureNav() {
        verifyLayout(
            ViewportSpec(
                label = "landscape_640x320_gesture",
                widthDp = 640,
                heightDp = 320,
                leftInsetDp = 28,
                topInsetDp = 24,
                rightInsetDp = 0,
                bottomInsetDp = 24,
                minFrameHeightDp = 40.dp
            )
        )
    }

    @Test
    fun landscape_640x320_threeButtonNav() {
        verifyLayout(
            ViewportSpec(
                label = "landscape_640x320_3button",
                widthDp = 640,
                heightDp = 320,
                leftInsetDp = 28,
                topInsetDp = 24,
                rightInsetDp = 48,
                bottomInsetDp = 48,
                minFrameHeightDp = 24.dp
            )
        )
    }

    @Test
    fun landscape_800x360_gestureNav() {
        verifyLayout(
            ViewportSpec(
                label = "landscape_800x360_gesture",
                widthDp = 800,
                heightDp = 360,
                leftInsetDp = 36,
                topInsetDp = 24,
                bottomInsetDp = 24,
                minFrameHeightDp = 48.dp
            )
        )
    }

    @Test
    fun landscape_800x360_threeButtonNav() {
        verifyLayout(
            ViewportSpec(
                label = "landscape_800x360_3button",
                widthDp = 800,
                heightDp = 360,
                leftInsetDp = 36,
                topInsetDp = 24,
                rightInsetDp = 48,
                bottomInsetDp = 48,
                minFrameHeightDp = 40.dp
            )
        )
    }

    @Test
    fun landscape_915x412_gestureNav() {
        verifyLayout(
            ViewportSpec(
                label = "landscape_915x412_gesture",
                widthDp = 915,
                heightDp = 412,
                leftInsetDp = 36,
                topInsetDp = 24,
                bottomInsetDp = 24,
                minFrameHeightDp = 64.dp
            )
        )
    }

    @Test
    fun landscape_915x412_threeButtonNav() {
        verifyLayout(
            ViewportSpec(
                label = "landscape_915x412_3button",
                widthDp = 915,
                heightDp = 412,
                leftInsetDp = 36,
                topInsetDp = 24,
                rightInsetDp = 48,
                bottomInsetDp = 48,
                minFrameHeightDp = 64.dp
            )
        )
    }

    // --- Split screen viewports (gesture & 3-button) ---

    @Test
    fun splitScreen_360x380_gestureNav() {
        verifyLayout(
            ViewportSpec(
                label = "split_360x380_gesture",
                widthDp = 360,
                heightDp = 380,
                topInsetDp = 16,
                bottomInsetDp = 24,
                minFrameHeightDp = 48.dp
            )
        )
    }

    @Test
    fun splitScreen_360x380_threeButtonNav() {
        verifyLayout(
            ViewportSpec(
                label = "split_360x380_3button",
                widthDp = 360,
                heightDp = 380,
                topInsetDp = 16,
                bottomInsetDp = 48,
                minFrameHeightDp = 48.dp
            )
        )
    }

    @Test
    fun splitScreen_412x440_threeButtonNav() {
        verifyLayout(
            ViewportSpec(
                label = "split_412x440_3button",
                widthDp = 412,
                heightDp = 440,
                topInsetDp = 16,
                bottomInsetDp = 48,
                minFrameHeightDp = 64.dp
            )
        )
    }

    @Test
    fun splitScreen_320x320_threeButtonNav() {
        verifyLayout(
            ViewportSpec(
                label = "split_320x320_3button",
                widthDp = 320,
                heightDp = 320,
                topInsetDp = 12,
                bottomInsetDp = 48,
                minFrameHeightDp = 24.dp
            )
        )
    }

    // --- Mode & permission variations ---

    @Test
    fun portrait_320x640_threeButtonNav_imeiMode() {
        verifyLayout(
            spec = ViewportSpec("320x640_3button_imei", 320, 640, topInsetDp = 44, bottomInsetDp = 48, fontScale = 2.0f),
            mode = SmartScannerMode.IMEI
        )
    }

    @Test
    fun portrait_320x640_threeButtonNav_modelCodeMode() {
        verifyLayout(
            spec = ViewportSpec("320x640_3button_code", 320, 640, topInsetDp = 44, bottomInsetDp = 48, fontScale = 2.0f),
            mode = SmartScannerMode.MODEL_CODE
        )
    }

    @Test
    fun portrait_320x640_threeButtonNav_lensMode() {
        verifyLayout(
            spec = ViewportSpec("320x640_3button_lens", 320, 640, topInsetDp = 44, bottomInsetDp = 48, fontScale = 2.0f),
            mode = SmartScannerMode.GOOGLE_LENS
        )
    }

    @Test
    fun landscape_800x360_threeButtonNav_permissionDenied() {
        verifyLayout(
            spec = ViewportSpec(
                label = "landscape_800x360_3button_no_perm",
                widthDp = 800,
                heightDp = 360,
                leftInsetDp = 36,
                topInsetDp = 24,
                rightInsetDp = 48,
                bottomInsetDp = 48
            ),
            hasCameraPermission = false
        )
    }
}
