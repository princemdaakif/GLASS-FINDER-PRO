package com.glassfinderpro.aakif

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.glassfinderpro.aakif.ui.theme.AccentEmerald
import com.glassfinderpro.aakif.ui.theme.NeoTextStyles
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import com.glassfinderpro.aakif.ui.theme.performConfiguredHaptic
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

private val SMART_IMEI_15_REGEX = Regex("""\b\d{15}\b""")
private val SMART_DIGITS_REGEX = Regex("""\d+""")
private val LIVE_CANDIDATE_TOKEN_REGEX = Regex("""(?i)\b(?:[A-Z]{1,4}[- ]?\d{2,5}[A-Z0-9]{0,5}|\d{6,15})\b""")
private val LIVE_WHITESPACE_REGEX = Regex("""\s+""")

enum class SmartScannerMode(val label: String, val shortLabel: String) {
    AUTO("Auto", "Auto"),
    IMEI("IMEI", "IMEI"),
    MODEL_CODE("Model Code", "Code"),
    GOOGLE_LENS("Lens", "Lens")
}

@Immutable
private data class ZoomPreset(val label: String, val linearZoom: Float)

private val SCANNER_ZOOM_PRESETS = listOf(
    ZoomPreset("1x", 0f),
    ZoomPreset("1.5x", 0.25f),
    ZoomPreset("2x", 0.50f)
)

@Immutable
private sealed class SmartScanDetection {
    data class ImeiResult(
        val imei: String,
        val isLookingUp: Boolean,
        val make: String? = null,
        val model: String? = null,
        val error: String? = null
    ) : SmartScanDetection()

    data class ModelCodeResult(
        val detectedCode: String,
        val marketingName: String,
        val isExactMatch: Boolean,
        val isKnownCode: Boolean
    ) : SmartScanDetection()
}

private val ScannerGlassBg = Color(0xCC0D1118)
private val ScannerGlassBorder = Color(0x40FFFFFF)
private val ScannerScrimColor = Color.Black.copy(alpha = 0.52f)

private fun extractLiveTickerPreview(fullText: String, mode: SmartScannerMode): String? {
    if (fullText.isBlank()) return null
    val tokens = LIVE_CANDIDATE_TOKEN_REGEX.findAll(fullText)
        .map { LIVE_WHITESPACE_REGEX.replace(it.value.trim(), "") }
        .filter { tok ->
            when (mode) {
                SmartScannerMode.IMEI -> tok.all { it.isDigit() } && tok.length >= 6
                SmartScannerMode.MODEL_CODE -> tok.any { it.isLetter() } && tok.any { it.isDigit() } && tok.length >= 4
                else -> tok.length >= 4
            }
        }
        .distinct()
        .take(2)
        .toList()
    if (tokens.isNotEmpty()) {
        return tokens.joinToString(" • ").take(32)
    }
    val compactLine = fullText.lineSequence()
        .map { LIVE_WHITESPACE_REGEX.replace(it.trim(), " ") }
        .firstOrNull { it.length in 4..28 && it.any { ch -> ch.isDigit() } }
    return compactLine?.take(28)
}

/**
 * Compact Single-Screen Smart Scanner Studio for Glass Finder by AAKIF.
 * Features:
 * - Live CameraX PreviewView (ImplementationMode.COMPATIBLE + ScaleType.FILL_CENTER) over transparent root/HUD layers
 * - Compact 44dp header + 36dp 4-mode bar + animated viewfinder frame (Auto/Lens 175dp, IMEI 120dp, Model Code 96dp)
 * - Compact 48dp shutter button between 34dp Zoom (1x/1.5x/2x) & *#06# / Code controls + 30dp Recent Scans strip
 * - Theme-aware Material 3 Manual Entry dialog & Detection Result card matching all Dark, AMOLED, and Light themes
 */
@Composable
fun SmartScannerScreen(
    initialMode: SmartScannerMode = SmartScannerMode.AUTO,
    defaultFlashlight: Boolean = false,
    hapticFeedbackEnabled: Boolean = true,
    autoSearchAfterScan: Boolean = false,
    saveScanHistory: Boolean = true,
    recentScans: List<ScanHistoryRecord> = emptyList(),
    onSaveScanRecord: (ScanHistoryRecord) -> Unit,
    onSearchModel: (String) -> Unit,
    onLaunchGoogleLens: () -> Unit,
    showSnackbar: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val clipboardManager = LocalClipboardManager.current
    val view = LocalView.current
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val scope = rememberCoroutineScope()
    val safeHandler = remember { CoroutineExceptionHandler { _, _ -> } }

    BackHandler { onDismiss() }

    var activeMode by remember(initialMode) { mutableStateOf(initialMode) }
    var isFrontCamera by remember { mutableStateOf(false) }
    var isTorchOn by remember { mutableStateOf(defaultFlashlight) }
    var selectedZoomPreset by remember { mutableStateOf(SCANNER_ZOOM_PRESETS[0]) }
    var showManualDialog by remember { mutableStateOf(false) }
    var isGalleryProcessing by remember { mutableStateOf(false) }
    var isCapturingFrame by remember { mutableStateOf(false) }

    var detection by remember { mutableStateOf<SmartScanDetection?>(null) }
    var detectedDigitsProgress by remember { mutableIntStateOf(0) }
    var liveDetectedText by remember { mutableStateOf<String?>(null) }
    var statusBannerText by remember { mutableStateOf<String?>(null) }

    // CameraX & Tap-to-Focus state
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var cameraProviderRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var focusTapOffset by remember { mutableStateOf<Offset?>(null) }
    var focusTapTrigger by remember { mutableIntStateOf(0) }

    // Permission state
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDenied by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        permissionDenied = !granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
        launch(Dispatchers.IO + safeHandler) {
            ModelCodeMapper.ensureLoaded(context)
        }
    }

    // Auto-clear transient status banner
    LaunchedEffect(statusBannerText) {
        if (statusBannerText != null) {
            delay(2500L)
            statusBannerText = null
        }
    }

    // Auto-clear live detected text ticker after brief silence
    LaunchedEffect(liveDetectedText) {
        if (liveDetectedText != null) {
            delay(1800L)
            liveDetectedText = null
        }
    }

    // Lazily allocated ML Kit & single-thread CameraX analyzer executor
    val barcodeScanner = remember { BarcodeScanning.getClient() }
    val textRecognizer = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val lastFrameAnalyzedMs = remember { AtomicLong(0L) }
    val isFrameInFlight = remember { AtomicBoolean(false) }
    val isScanLocked = remember { AtomicBoolean(false) }
    val manualCaptureRequested = remember { AtomicBoolean(false) }

    // Always release CameraX, ML Kit, and executor immediately on dispose
    DisposableEffect(Unit) {
        onDispose {
            try {
                cameraProviderRef?.unbindAll()
            } catch (_: Throwable) {}
            try {
                barcodeScanner.close()
            } catch (_: Throwable) {}
            try {
                textRecognizer.close()
            } catch (_: Throwable) {}
            try {
                cameraExecutor.shutdown()
            } catch (_: Throwable) {}
        }
    }

    // Sync torch & zoom whenever toggled
    LaunchedEffect(isTorchOn, isFrontCamera, cameraRef) {
        try {
            if (!isFrontCamera) {
                cameraRef?.cameraControl?.enableTorch(isTorchOn)
            }
        } catch (_: Throwable) {}
    }

    LaunchedEffect(selectedZoomPreset, isFrontCamera, cameraRef) {
        try {
            if (!isFrontCamera) {
                cameraRef?.cameraControl?.setLinearZoom(selectedZoomPreset.linearZoom)
            }
        } catch (_: Throwable) {}
    }

    fun triggerFeedbackHaptic() {
        if (hapticFeedbackEnabled) {
            performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
            triggerScanVibration(context)
        }
    }

    fun resumeLiveScanning() {
        detection = null
        detectedDigitsProgress = 0
        liveDetectedText = null
        isCapturingFrame = false
        manualCaptureRequested.set(false)
        isScanLocked.set(false)
    }

    fun handleImeiDetected(validImei: String) {
        isScanLocked.set(true)
        isCapturingFrame = false
        manualCaptureRequested.set(false)
        detectedDigitsProgress = 15
        liveDetectedText = null
        triggerFeedbackHaptic()
        detection = SmartScanDetection.ImeiResult(
            imei = validImei,
            isLookingUp = true
        )

        scope.launch(Dispatchers.IO + safeHandler) {
            val report = fetchPhonecheckReport(validImei)
            withContext(Dispatchers.Main) {
                if (saveScanHistory) {
                    onSaveScanRecord(
                        ScanHistoryRecord(
                            imei = validImei,
                            make = report.make,
                            model = report.model,
                            timestamp = System.currentTimeMillis()
                        )
                    )
                }

                val resolvedModel = buildString {
                    if (!report.make.isNullOrBlank() &&
                        !report.model.isNullOrBlank() &&
                        !report.model.startsWith(report.make, ignoreCase = true)
                    ) {
                        append(report.make.trim())
                        append(" ")
                    }
                    if (!report.model.isNullOrBlank()) {
                        append(report.model.trim())
                    }
                }.trim()

                if (autoSearchAfterScan && resolvedModel.isNotBlank()) {
                    onSearchModel(resolvedModel)
                } else {
                    detection = SmartScanDetection.ImeiResult(
                        imei = validImei,
                        isLookingUp = false,
                        make = report.make,
                        model = report.model,
                        error = report.error
                    )
                }
            }
        }
    }

    fun handleModelCodeDetected(match: ModelCodeMatch) {
        isScanLocked.set(true)
        isCapturingFrame = false
        manualCaptureRequested.set(false)
        liveDetectedText = null
        triggerFeedbackHaptic()
        if (saveScanHistory) {
            onSaveScanRecord(
                ScanHistoryRecord(
                    imei = match.detectedCode,
                    make = "CODE",
                    model = match.marketingName,
                    timestamp = System.currentTimeMillis()
                )
            )
        }

        if (autoSearchAfterScan && match.isKnownCode) {
            onSearchModel(match.marketingName)
        } else {
            detection = SmartScanDetection.ModelCodeResult(
                detectedCode = match.detectedCode,
                marketingName = match.marketingName,
                isExactMatch = match.isExactMatch,
                isKnownCode = match.isKnownCode
            )
        }
    }

    // Keep latest callbacks accessible inside CameraX analyzer closure
    val currentModeState by rememberUpdatedState(activeMode)
    val onImeiFoundState by rememberUpdatedState(::handleImeiDetected)
    val onModelCodeFoundState by rememberUpdatedState(::handleModelCodeDetected)

    // Stable PreviewView with COMPATIBLE TextureView mode + FILL_CENTER so live camera never turns black
    val previewView = remember(context) {
        PreviewView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    // Attach tap-to-focus once on the stable PreviewView
    DisposableEffect(previewView) {
        @SuppressLint("ClickableViewAccessibility")
        val listener = android.view.View.OnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> true
                MotionEvent.ACTION_UP -> {
                    try {
                        val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                        val action = FocusMeteringAction.Builder(
                            point,
                            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                        )
                            .setAutoCancelDuration(3, TimeUnit.SECONDS)
                            .build()
                        cameraRef?.cameraControl?.startFocusAndMetering(action)
                        focusTapOffset = Offset(event.x, event.y)
                        focusTapTrigger++
                    } catch (_: Throwable) {}
                    v.performClick()
                    true
                }
                else -> false
            }
        }
        previewView.setOnTouchListener(listener)
        onDispose {
            previewView.setOnTouchListener(null)
        }
    }

    // Smooth lifecycle-aware CameraX binding & Rear/Front camera rebinding
    LaunchedEffect(hasCameraPermission, isFrontCamera, lifecycleOwner) {
        if (!hasCameraPermission) {
            try {
                cameraProviderRef?.unbindAll()
            } catch (_: Throwable) {}
            cameraRef = null
            return@LaunchedEffect
        }

        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()
                cameraProviderRef = cameraProvider

                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }

                val imageAnalysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                    val mode = currentModeState
                    val isManualShot = manualCaptureRequested.getAndSet(false)
                    val now = System.currentTimeMillis()
                    if ((!isManualShot && mode == SmartScannerMode.GOOGLE_LENS) ||
                        isScanLocked.get() ||
                        (!isManualShot && now - lastFrameAnalyzedMs.get() < 280L) ||
                        !isFrameInFlight.compareAndSet(false, true)
                    ) {
                        if (isManualShot) {
                            scope.launch(Dispatchers.Main) { isCapturingFrame = false }
                        }
                        imageProxy.close()
                        return@setAnalyzer
                    }
                    lastFrameAnalyzedMs.set(now)

                    val mediaImage = imageProxy.image
                    if (mediaImage == null) {
                        isFrameInFlight.set(false)
                        if (isManualShot) {
                            scope.launch(Dispatchers.Main) { isCapturingFrame = false }
                        }
                        imageProxy.close()
                        return@setAnalyzer
                    }

                    val inputImage = InputImage.fromMediaImage(
                        mediaImage,
                        imageProxy.imageInfo.rotationDegrees
                    )

                    fun finishFrame(manualNothingFound: Boolean = false) {
                        isFrameInFlight.set(false)
                        try {
                            imageProxy.close()
                        } catch (_: Throwable) {}
                        if (isManualShot) {
                            scope.launch(Dispatchers.Main) {
                                isCapturingFrame = false
                                if (manualNothingFound && !isScanLocked.get()) {
                                    statusBannerText = when (mode) {
                                        SmartScannerMode.IMEI -> "No valid 15-digit IMEI seen — align closer & retry"
                                        SmartScannerMode.MODEL_CODE -> "No model code seen — focus on printed code"
                                        else -> "Nothing matched yet — center IMEI or model code"
                                    }
                                }
                            }
                        }
                    }

                    fun runTextRecognitionOnFrame() {
                        textRecognizer.process(inputImage)
                            .addOnSuccessListener { visionText ->
                                if (isScanLocked.get()) {
                                    finishFrame()
                                    return@addOnSuccessListener
                                }
                                val fullText = visionText.text
                                if (fullText.isBlank()) {
                                    finishFrame(manualNothingFound = true)
                                    return@addOnSuccessListener
                                }

                                // Update live detected text ticker for instant aiming feedback
                                val tickerSample = extractLiveTickerPreview(fullText, mode)
                                if (tickerSample != null) {
                                    scope.launch(Dispatchers.Main) {
                                        if (!isScanLocked.get()) {
                                            liveDetectedText = tickerSample
                                        }
                                    }
                                }

                                // Check IMEI in text if AUTO or IMEI
                                if (mode == SmartScannerMode.AUTO || mode == SmartScannerMode.IMEI) {
                                    val maxDigits = SMART_DIGITS_REGEX.findAll(fullText)
                                        .map { it.value.length }
                                        .maxOrNull() ?: 0
                                    if (maxDigits >= 6) {
                                        scope.launch(Dispatchers.Main) {
                                            if (!isScanLocked.get()) {
                                                detectedDigitsProgress = maxDigits.coerceAtMost(15)
                                            }
                                        }
                                    }

                                    val validImei = SMART_IMEI_15_REGEX.findAll(fullText)
                                        .map { it.value }
                                        .firstOrNull { isValidImei(it) }
                                    if (validImei != null && !isScanLocked.get()) {
                                        scope.launch(Dispatchers.Main) {
                                            if (!isScanLocked.get()) {
                                                onImeiFoundState(validImei)
                                            }
                                        }
                                        finishFrame()
                                        return@addOnSuccessListener
                                    }
                                }

                                // Check Hardware Model Code if AUTO or MODEL_CODE
                                if (mode == SmartScannerMode.AUTO || mode == SmartScannerMode.MODEL_CODE) {
                                    scope.launch(Dispatchers.Default + safeHandler) {
                                        val match = ModelCodeMapper.extractBestMatchFromOcr(context, fullText)
                                        if (match != null &&
                                            (mode == SmartScannerMode.MODEL_CODE || match.isKnownCode || isManualShot) &&
                                            !isScanLocked.get()
                                        ) {
                                            withContext(Dispatchers.Main) {
                                                if (!isScanLocked.get()) {
                                                    onModelCodeFoundState(match)
                                                }
                                            }
                                            finishFrame()
                                        } else {
                                            finishFrame(manualNothingFound = true)
                                        }
                                    }
                                } else {
                                    finishFrame(manualNothingFound = true)
                                }
                            }
                            .addOnFailureListener {
                                finishFrame(manualNothingFound = true)
                            }
                    }

                    if (mode == SmartScannerMode.AUTO || mode == SmartScannerMode.IMEI) {
                        barcodeScanner.process(inputImage)
                            .addOnSuccessListener { barcodes ->
                                if (isScanLocked.get()) {
                                    finishFrame()
                                    return@addOnSuccessListener
                                }
                                var foundValidImei: String? = null
                                var foundInvalidImei = false
                                var maxBarcodeDigits = 0
                                var rawBarcodeSample: String? = null

                                for (barcode in barcodes) {
                                    val raw = barcode.rawValue ?: continue
                                    if (rawBarcodeSample == null && raw.length >= 5) {
                                        rawBarcodeSample = raw.take(24)
                                    }
                                    val digitsLen = SMART_DIGITS_REGEX.findAll(raw)
                                        .map { it.value.length }
                                        .maxOrNull() ?: 0
                                    if (digitsLen > maxBarcodeDigits) {
                                        maxBarcodeDigits = digitsLen
                                    }
                                    val match15 = SMART_IMEI_15_REGEX.find(raw)?.value
                                    if (match15 != null) {
                                        if (isValidImei(match15)) {
                                            foundValidImei = match15
                                            break
                                        } else {
                                            foundInvalidImei = true
                                        }
                                    }
                                }

                                if (rawBarcodeSample != null) {
                                    val sample = rawBarcodeSample
                                    scope.launch(Dispatchers.Main) {
                                        if (!isScanLocked.get()) {
                                            liveDetectedText = sample
                                        }
                                    }
                                }

                                if (maxBarcodeDigits >= 6) {
                                    scope.launch(Dispatchers.Main) {
                                        if (!isScanLocked.get()) {
                                            detectedDigitsProgress = maxBarcodeDigits.coerceAtMost(15)
                                        }
                                    }
                                }

                                if (foundValidImei != null) {
                                    val imeiVal = foundValidImei
                                    scope.launch(Dispatchers.Main) {
                                        if (!isScanLocked.get()) {
                                            onImeiFoundState(imeiVal)
                                        }
                                    }
                                    finishFrame()
                                } else {
                                    if (foundInvalidImei) {
                                        scope.launch(Dispatchers.Main) {
                                            statusBannerText = "Checksum mismatch — align full 15-digit IMEI"
                                        }
                                    }
                                    runTextRecognitionOnFrame()
                                }
                            }
                            .addOnFailureListener {
                                runTextRecognitionOnFrame()
                            }
                    } else {
                        runTextRecognitionOnFrame()
                    }
                }

                val preferredSelector = if (isFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                val selector = when {
                    cameraProvider.hasCamera(preferredSelector) -> preferredSelector
                    cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                    cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                    else -> preferredSelector
                }

                cameraProvider.unbindAll()
                val camera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    imageAnalysis
                )
                cameraRef = camera
                if (!isFrontCamera) {
                    camera.cameraControl.enableTorch(isTorchOn)
                    camera.cameraControl.setLinearZoom(selectedZoomPreset.linearZoom)
                }
            } catch (_: Throwable) {
                statusBannerText = "Camera preview unavailable — use Gallery or Manual Entry"
            }
        }, ContextCompat.getMainExecutor(context))
    }

    // Zero-permission Android Photo Picker for Gallery scanning (IMEI + Model Code OCR)
    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isGalleryProcessing = true
        scope.launch(Dispatchers.IO + safeHandler) {
            try {
                ModelCodeMapper.ensureLoaded(context)
                val inputImage = InputImage.fromFilePath(context, uri)

                val runBarcodeFirst = currentModeState == SmartScannerMode.AUTO || currentModeState == SmartScannerMode.IMEI
                if (runBarcodeFirst) {
                    barcodeScanner.process(inputImage)
                        .addOnSuccessListener { barcodes ->
                            val foundImei = barcodes.firstNotNullOfOrNull { bc ->
                                val raw = bc.rawValue ?: return@firstNotNullOfOrNull null
                                SMART_IMEI_15_REGEX.find(raw)?.value?.takeIf { isValidImei(it) }
                            }
                            if (foundImei != null) {
                                isGalleryProcessing = false
                                onImeiFoundState(foundImei)
                            } else {
                                textRecognizer.process(inputImage)
                                    .addOnSuccessListener { visionText ->
                                        val fullText = visionText.text
                                        val imeiInText = SMART_IMEI_15_REGEX.findAll(fullText)
                                            .map { it.value }
                                            .firstOrNull { isValidImei(it) }
                                        if (imeiInText != null) {
                                            isGalleryProcessing = false
                                            onImeiFoundState(imeiInText)
                                        } else if (currentModeState != SmartScannerMode.IMEI) {
                                            scope.launch(Dispatchers.Default + safeHandler) {
                                                val codeMatch = ModelCodeMapper.extractBestMatchFromOcr(context, fullText)
                                                withContext(Dispatchers.Main) {
                                                    isGalleryProcessing = false
                                                    if (codeMatch != null) {
                                                        onModelCodeFoundState(codeMatch)
                                                    } else {
                                                        statusBannerText = "No valid IMEI or model code found in photo"
                                                    }
                                                }
                                            }
                                        } else {
                                            isGalleryProcessing = false
                                            statusBannerText = "No valid 15-digit IMEI found in photo"
                                        }
                                    }
                                    .addOnFailureListener {
                                        isGalleryProcessing = false
                                        statusBannerText = "Could not scan selected photo"
                                    }
                            }
                        }
                        .addOnFailureListener {
                            isGalleryProcessing = false
                            statusBannerText = "Could not scan selected photo"
                        }
                } else {
                    textRecognizer.process(inputImage)
                        .addOnSuccessListener { visionText ->
                            scope.launch(Dispatchers.Default + safeHandler) {
                                val codeMatch = ModelCodeMapper.extractBestMatchFromOcr(context, visionText.text)
                                withContext(Dispatchers.Main) {
                                    isGalleryProcessing = false
                                    if (codeMatch != null) {
                                        onModelCodeFoundState(codeMatch)
                                    } else {
                                        statusBannerText = "No hardware model code found in photo"
                                    }
                                }
                            }
                        }
                        .addOnFailureListener {
                            isGalleryProcessing = false
                            statusBannerText = "Could not read text from photo"
                        }
                }
            } catch (_: Throwable) {
                withContext(Dispatchers.Main) {
                    isGalleryProcessing = false
                    statusBannerText = "Unable to open selected photo"
                }
            }
        }
    }

    val modeInstructionText = when (activeMode) {
        SmartScannerMode.AUTO -> "Align IMEI barcode or printed model code"
        SmartScannerMode.IMEI -> "Align 15-digit IMEI barcode inside frame"
        SmartScannerMode.MODEL_CODE -> "Focus on printed code (V2321, SM-*, CPH*)"
        SmartScannerMode.GOOGLE_LENS -> "Tap shutter below to search via Google Lens"
    }

    val bannerText = when {
        isGalleryProcessing -> "Analyzing selected photo..."
        isCapturingFrame -> "Scanning frame..."
        statusBannerText != null -> statusBannerText
        detection == null && (activeMode == SmartScannerMode.IMEI || activeMode == SmartScannerMode.AUTO) && detectedDigitsProgress in 6..14 ->
            "Detecting IMEI: $detectedDigitsProgress / 15 digits"
        else -> null
    }

    // Keep system status & navigation bar icons light over the dark camera preview while active,
    // and restore the active app theme's icon brightness on exit.
    val restoreLightSystemBars = !colors.isDark
    DisposableEffect(view, restoreLightSystemBars) {
        val window = (view.context as? Activity)?.window
        val controller = if (window != null && !view.isInEditMode) {
            WindowCompat.getInsetsController(window, view)
        } else {
            null
        }
        controller?.apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        onDispose {
            controller?.apply {
                isAppearanceLightStatusBars = restoreLightSystemBars
                isAppearanceLightNavigationBars = restoreLightSystemBars
            }
        }
    }

    // Normal full-screen edge-to-edge destination inside Activity's Window (no Dialog/BottomSheet)
    Box(modifier = Modifier.fillMaxSize()) {
        SmartScannerHudOverlay(
            hasCameraPermission = hasCameraPermission,
            permissionDenied = permissionDenied,
            isFrontCamera = isFrontCamera,
            isTorchOn = isTorchOn,
            activeMode = activeMode,
            selectedZoomLabel = selectedZoomPreset.label,
            isCapturingFrame = isCapturingFrame,
            isProcessingBanner = isGalleryProcessing || isCapturingFrame,
            bannerText = bannerText,
            liveTickerText = if (detection == null) liveDetectedText else null,
            instructionText = if (detection == null) modeInstructionText else null,
            isDetected = detection != null,
            reduceAnimations = uiConfig.animationsDisabled,
            safeDrawingInsets = WindowInsets.safeDrawing,
            onDismiss = onDismiss,
            onToggleTorch = { isTorchOn = !isTorchOn },
            onSwitchCamera = {
                isFrontCamera = !isFrontCamera
                if (isFrontCamera) isTorchOn = false
            },
            onOpenGallery = {
                galleryPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onSelectMode = { mode ->
                if (activeMode != mode) {
                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                    activeMode = mode
                    detectedDigitsProgress = 0
                    liveDetectedText = null
                    if (mode == SmartScannerMode.GOOGLE_LENS) {
                        detection = null
                        isScanLocked.set(false)
                    }
                }
            },
            onSelectZoomLabel = { label ->
                val preset = SCANNER_ZOOM_PRESETS.firstOrNull { it.label == label }
                if (preset != null) {
                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                    selectedZoomPreset = preset
                }
            },
            onCaptureClick = {
                performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                if (activeMode == SmartScannerMode.GOOGLE_LENS) {
                    onLaunchGoogleLens()
                } else if (!hasCameraPermission) {
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                } else {
                    isCapturingFrame = true
                    manualCaptureRequested.set(true)
                }
            },
            onRightActionClick = {
                performConfiguredHaptic(view, uiConfig.hapticStrength)
                showManualDialog = true
            },
            onRequestCameraPermission = {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            },
            cameraContent = {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Transparent),
                    factory = { previewView }
                )
                SmartFocusRingOverlay(
                    tapOffset = focusTapOffset,
                    tapTrigger = focusTapTrigger,
                    accentColor = colors.accent,
                    modifier = Modifier.fillMaxSize()
                )
            },
            detectionContent = detection?.let { currentDetection ->
                {
                    SmartDetectionResultCard(
                        detection = currentDetection,
                        onSearchNow = { resolvedQuery ->
                            onSearchModel(resolvedQuery)
                        },
                        onCopy = { valueToCopy ->
                            clipboardManager.setText(AnnotatedString(valueToCopy))
                            showSnackbar("Copied: $valueToCopy")
                        },
                        onScanAgain = {
                            resumeLiveScanning()
                        }
                    )
                }
            }
        )

        // Theme-Aware Material 3 Manual Entry Dialog (supports BOTH 15-digit IMEI & Hardware Model Codes)
        if (showManualDialog) {
            SmartManualEntryDialog(
                onDismiss = { showManualDialog = false },
                onSubmitImei = { validImei ->
                    showManualDialog = false
                    handleImeiDetected(validImei)
                },
                onSubmitModelCode = { match ->
                    showManualDialog = false
                    handleModelCodeDetected(match)
                }
            )
        }
    }
}

/**
 * Compact, inset-safe Smart Scanner HUD layout.
 * - Camera preview fills 100% of the screen behind controls.
 * - WindowInsets.safeDrawing protects top bar, display cutout, and bottom navigation bar (gesture & 3-button).
 * - Top row: Close, title, flash, camera switch, gallery (40-44dp touch targets).
 * - Mode bar: ~40dp high (Auto, IMEI, Model Code, Lens), single-line auto-shrinking/shortening labels.
 * - Middle: weight(1f) proportional scan frame dynamically sized from available width & height (no fixed offsets, no scroll).
 * - Bottom: single row pinned above the navigation bar with zoom presets (>=40dp), 64dp capture shutter, and right button (>=40dp).
 */
@Composable
internal fun SmartScannerHudOverlay(
    hasCameraPermission: Boolean,
    permissionDenied: Boolean,
    isFrontCamera: Boolean,
    isTorchOn: Boolean,
    activeMode: SmartScannerMode,
    selectedZoomLabel: String,
    isCapturingFrame: Boolean,
    isProcessingBanner: Boolean,
    bannerText: String?,
    liveTickerText: String?,
    instructionText: String?,
    isDetected: Boolean,
    reduceAnimations: Boolean,
    safeDrawingInsets: WindowInsets = WindowInsets.safeDrawing,
    onDismiss: () -> Unit,
    onToggleTorch: () -> Unit,
    onSwitchCamera: () -> Unit,
    onOpenGallery: () -> Unit,
    onSelectMode: (SmartScannerMode) -> Unit,
    onSelectZoomLabel: (String) -> Unit,
    onCaptureClick: () -> Unit,
    onRightActionClick: () -> Unit,
    onRequestCameraPermission: () -> Unit,
    cameraContent: @Composable () -> Unit,
    detectionContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val density = LocalDensity.current
    var rootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var rootHeightPx by remember { mutableIntStateOf(0) }
    var bottomBarRect by remember { mutableStateOf<Rect?>(null) }
    var cutoutRect by remember { mutableStateOf<Rect?>(null) }

    val safeTopPx = safeDrawingInsets.getTop(density)
    val safeBottomPx = safeDrawingInsets.getBottom(density)
    LaunchedEffect(rootHeightPx, bottomBarRect, safeTopPx, safeBottomPx) {
        val bar = bottomBarRect
        if (rootHeightPx > 0 && bar != null) {
            val winHdp = with(density) { rootHeightPx.toDp().value }
            val safeBottomDp = with(density) { (rootHeightPx - safeBottomPx).toDp().value }
            val barTopDp = with(density) { bar.top.toDp().value }
            val barBottomDp = with(density) { bar.bottom.toDp().value }
            val fullyVisible = bar.top >= safeTopPx - 1f && bar.bottom <= (rootHeightPx - safeBottomPx) + 1f
            try {
                Log.i(
                    "SmartScannerLayout",
                    String.format(
                        Locale.US,
                        "windowHeight=%.1fdp (%dpx) safeBottom=%.1fdp bottomRow=[%.1fdp..%.1fdp] fullyVisible=%s",
                        winHdp,
                        rootHeightPx,
                        safeBottomDp,
                        barTopDp,
                        barBottomDp,
                        fullyVisible
                    )
                )
            } catch (_: Throwable) {
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (hasCameraPermission) Color.Transparent else Color(0xFF0A0D13))
            .onGloballyPositioned { coords ->
                rootCoords = coords
                rootHeightPx = coords.size.height
            }
            .testTag("smart_scanner_screen")
    ) {
        // 1. Full-bleed live CameraX preview (with tap-to-focus ring) + edge-to-edge scrim & bottom contrast fade
        if (hasCameraPermission) {
            cameraContent()

            SmartScannerViewfinderBackdrop(
                activeMode = activeMode,
                cutoutRect = cutoutRect,
                isDetected = isDetected,
                reduceAnimations = reduceAnimations,
                accentColor = colors.accent,
                modifier = Modifier.fillMaxSize()
            )
        }

        // 2. Single HUD Column with fillMaxSize + windowInsetsPadding(WindowInsets.safeDrawing) applied ONCE.
        // Order: top bar -> mode tabs -> scan area (weight 1f) -> bottom controls (natural height).
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(safeDrawingInsets)
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .testTag("scanner_hud_column"),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // ZONE 1: Single compact top row — Close, Title, Flash, Camera Switch, Gallery (40-44dp buttons)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .wrapContentHeight()
            ) {
                val isCompactWidth = maxWidth < 344.dp
                val topButtonSize = if (isCompactWidth) 40.dp else 44.dp
                val topIconSize = if (isCompactWidth) 18.dp else 20.dp

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(topButtonSize)
                        .testTag("scanner_top_bar"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isCompactWidth) 4.dp else 6.dp)
                ) {
                    ScannerGlassIconButton(
                        icon = Icons.Default.Close,
                        contentDescription = "Close scanner",
                        onClick = onDismiss,
                        size = topButtonSize,
                        iconSize = topIconSize,
                        modifier = Modifier.testTag("scanner_close_button")
                    )

                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(horizontal = 2.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        val titleDensity = LocalDensity.current
                        ScannerFitSingleLineText(
                            text = "Smart Scanner",
                            shortText = "Scanner",
                            style = NeoTextStyles.ScreenTitle.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White,
                            maxWidthPx = with(titleDensity) { maxWidth.roundToPx() },
                            maxHeightPx = with(titleDensity) { (maxHeight - 4.dp).coerceAtLeast(16.dp).roundToPx() },
                            minFontSizeSp = 10f,
                            textAlign = TextAlign.Start,
                            modifier = Modifier.testTag("scanner_title")
                        )
                    }

                    if (!isFrontCamera && hasCameraPermission) {
                        ScannerGlassIconButton(
                            icon = if (isTorchOn) Icons.Default.FlashOn else Icons.Default.FlashOff,
                            contentDescription = if (isTorchOn) "Turn flashlight off" else "Turn flashlight on",
                            isActive = isTorchOn,
                            activeColor = colors.accent,
                            onClick = onToggleTorch,
                            size = topButtonSize,
                            iconSize = topIconSize,
                            modifier = Modifier.testTag("scanner_torch_button")
                        )
                    }
                    if (hasCameraPermission) {
                        ScannerGlassIconButton(
                            icon = Icons.Default.Cameraswitch,
                            contentDescription = "Switch camera",
                            isActive = isFrontCamera,
                            activeColor = colors.accent,
                            onClick = onSwitchCamera,
                            size = topButtonSize,
                            iconSize = topIconSize,
                            modifier = Modifier.testTag("scanner_flip_button")
                        )
                    }
                    ScannerGlassIconButton(
                        icon = Icons.Default.PhotoLibrary,
                        contentDescription = "Pick photo from gallery",
                        onClick = onOpenGallery,
                        size = topButtonSize,
                        iconSize = topIconSize,
                        modifier = Modifier.testTag("scanner_gallery_button")
                    )
                }
            }

            // ZONE 2: Slim 4-mode selector (~40dp high, >=40dp touch target height per segment)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .height(40.dp)
                    .testTag("scanner_mode_bar"),
                shape = RoundedCornerShape(12.dp),
                color = ScannerGlassBg,
                border = BorderStroke(1.dp, ScannerGlassBorder)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SmartScannerMode.entries.forEach { mode ->
                        val selected = activeMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { onSelectMode(mode) }
                                )
                                .testTag("scanner_mode_${mode.name.lowercase(Locale.US)}"),
                            contentAlignment = Alignment.Center
                        ) {
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(2.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (selected) colors.accent else Color.Transparent)
                                    .padding(horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                val modeDensity = LocalDensity.current
                                ScannerFitSingleLineText(
                                    text = mode.label,
                                    shortText = mode.shortLabel,
                                    style = NeoTextStyles.MonoSmall.copy(
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) colors.onAccent else Color(0xFFD7DEE9),
                                    maxWidthPx = with(modeDensity) { maxWidth.roundToPx() },
                                    maxHeightPx = with(modeDensity) { (maxHeight - 2.dp).coerceAtLeast(14.dp).roundToPx() },
                                    minFontSizeSp = 8.5f
                                )
                            }
                        }
                    }
                }
            }

            // ZONE 3: Middle scan area — strictly consumes ONLY remaining space (weight 1f).
            // Shrinks first on small, landscape, and split-screen viewports so bottom controls never leave the screen.
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("scanner_middle_area"),
                contentAlignment = Alignment.Center
            ) {
                val middleWidth = maxWidth
                val middleHeight = maxHeight

                if (hasCameraPermission) {
                    val topStatusText = bannerText ?: liveTickerText?.let { "Seeing: $it" }
                    val showTopStatus = !topStatusText.isNullOrBlank() && middleHeight >= 136.dp
                    val showInstruction = !isDetected && !instructionText.isNullOrBlank() && middleHeight >= 104.dp

                    val reservedTop = if (showTopStatus) 32.dp else 2.dp
                    val reservedBottom = if (showInstruction) 32.dp else 2.dp
                    val usableWidth = (middleWidth - 16.dp).coerceAtLeast(0.dp)
                    val usableHeight = (middleHeight - reservedTop - reservedBottom - 4.dp).coerceAtLeast(0.dp)

                    val targetFrameWidth = (usableWidth * 0.90f)
                        .coerceAtMost(420.dp)
                        .coerceAtMost(usableWidth)

                    val desiredFrameHeight = when (activeMode) {
                        SmartScannerMode.IMEI -> minOf(targetFrameWidth * 0.42f, usableHeight * 0.65f)
                        SmartScannerMode.MODEL_CODE -> minOf(targetFrameWidth * 0.34f, usableHeight * 0.58f)
                        SmartScannerMode.AUTO, SmartScannerMode.GOOGLE_LENS ->
                            minOf(targetFrameWidth * 0.66f, usableHeight * 0.84f)
                    }
                    val targetFrameHeight = desiredFrameHeight.coerceIn(0.dp, usableHeight)

                    val animatedFrameWidth by animateDpAsState(
                        targetValue = targetFrameWidth,
                        animationSpec = tween(
                            durationMillis = if (reduceAnimations) 0 else 180,
                            easing = FastOutSlowInEasing
                        ),
                        label = "ScannerFrameWidth"
                    )
                    val animatedFrameHeight by animateDpAsState(
                        targetValue = targetFrameHeight,
                        animationSpec = tween(
                            durationMillis = if (reduceAnimations) 0 else 180,
                            easing = FastOutSlowInEasing
                        ),
                        label = "ScannerFrameHeight"
                    )

                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        if (showTopStatus) {
                            val isTicker = bannerText == null && !liveTickerText.isNullOrBlank()
                            Surface(
                                shape = CircleShape,
                                color = ScannerGlassBg,
                                border = BorderStroke(
                                    1.dp,
                                    if (isTicker) AccentEmerald.copy(alpha = 0.55f) else colors.accent.copy(alpha = 0.55f)
                                ),
                                modifier = Modifier
                                    .padding(bottom = 4.dp)
                                    .heightIn(max = 26.dp)
                                    .testTag(if (isTicker) "scanner_live_text_ticker" else "scanner_status_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isProcessingBanner && bannerText != null) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(12.dp),
                                            strokeWidth = 2.dp,
                                            color = colors.accent
                                        )
                                    } else if (isTicker) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(AccentEmerald)
                                        )
                                    }
                                    Text(
                                        text = topStatusText.orEmpty(),
                                        style = NeoTextStyles.MonoSmall.copy(
                                            fontSize = 10.5.sp,
                                            lineHeight = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = Color.White,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Proportional scan frame aperture — drives the clear cutout coordinates
                        Box(
                            modifier = Modifier
                                .width(animatedFrameWidth)
                                .height(animatedFrameHeight)
                                .onGloballyPositioned { coords ->
                                    val root = rootCoords
                                    if (root != null && root.isAttached && coords.isAttached) {
                                        cutoutRect = root.localBoundingBoxOf(coords, clipBounds = false)
                                    }
                                }
                                .testTag("scanner_viewfinder_frame")
                        )

                        if (showInstruction) {
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp, start = 8.dp, end = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                val pillMaxWidth = maxWidth
                                val pillDensity = LocalDensity.current
                                Surface(
                                    shape = CircleShape,
                                    color = ScannerGlassBg,
                                    border = BorderStroke(1.dp, ScannerGlassBorder),
                                    modifier = Modifier
                                        .heightIn(max = 26.dp)
                                        .testTag("scanner_instruction_pill")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        ScannerFitSingleLineText(
                                            text = instructionText.orEmpty(),
                                            style = NeoTextStyles.Body.copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            color = Color(0xFFE6ECF5),
                                            maxWidthPx = with(pillDensity) { (pillMaxWidth - 20.dp).coerceAtLeast(80.dp).roundToPx() },
                                            maxHeightPx = with(pillDensity) { 20.dp.roundToPx() },
                                            minFontSizeSp = 8.5f
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Compact Centered "Enable Camera" Card bounded inside remaining middle space
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 330.dp)
                            .padding(horizontal = 8.dp)
                            .testTag("scanner_permission_card"),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.QrCodeScanner,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Enable Camera",
                                style = NeoTextStyles.CardTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (permissionDenied) {
                                    "Allow camera to scan IMEI or model codes, or use Gallery / Manual."
                                } else {
                                    "Grant camera access for live IMEI and model code scanning."
                                },
                                style = NeoTextStyles.Body.copy(fontSize = 12.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Button(
                                onClick = onRequestCameraPermission,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 40.dp)
                                    .testTag("scanner_grant_camera_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CameraAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Allow",
                                    style = NeoTextStyles.Button,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onOpenGallery,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 40.dp)
                                        .testTag("scanner_perm_gallery_button")
                                ) {
                                    Text(
                                        text = "Gallery",
                                        style = NeoTextStyles.MonoSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                OutlinedButton(
                                    onClick = onRightActionClick,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 40.dp)
                                        .testTag("scanner_perm_manual_button")
                                ) {
                                    Text(
                                        text = "Manual",
                                        style = NeoTextStyles.MonoSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ZONE 4: Bottom controls with natural height pinned strictly above safeDrawing bottom inset
            if (detectionContent != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .wrapContentHeight()
                ) {
                    detectionContent()
                }
            } else {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .wrapContentHeight()
                        .onGloballyPositioned { coords ->
                            bottomBarRect = coords.boundsInRoot()
                        }
                        .testTag("scanner_bottom_bar")
                ) {
                    val innerRowWidth = maxWidth
                    val isCompactWidth = innerRowWidth < 344.dp
                    val showZoomControls = hasCameraPermission && !isFrontCamera && activeMode != SmartScannerMode.GOOGLE_LENS
                    val zoomItemWidth = if (innerRowWidth >= 360.dp) 44.dp else 40.dp
                    val zoomGroupWidth = zoomItemWidth * SCANNER_ZOOM_PRESETS.size + 4.dp
                    val captureSize = 64.dp
                    val canCenterCaptureSymmetrically = innerRowWidth >= (zoomGroupWidth * 2 + captureSize + 16.dp)
                    val rightButtonMaxWidth = if (canCenterCaptureSymmetrically) {
                        ((innerRowWidth - captureSize - 16.dp) / 2f).coerceAtLeast(48.dp)
                    } else {
                        (innerRowWidth - zoomGroupWidth - captureSize - 12.dp).coerceAtLeast(48.dp)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .wrapContentHeight(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Left: Zoom presets (1x | 1.5x | 2x), each touch target >= 40dp x 40dp
                        val leftModifier = if (canCenterCaptureSymmetrically) {
                            Modifier.weight(1f)
                        } else {
                            Modifier.width(if (showZoomControls) zoomGroupWidth else rightButtonMaxWidth.coerceAtMost(72.dp))
                        }
                        Box(
                            modifier = leftModifier,
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (showZoomControls) {
                                Surface(
                                    shape = CircleShape,
                                    color = ScannerGlassBg,
                                    border = BorderStroke(1.dp, ScannerGlassBorder),
                                    modifier = Modifier
                                        .width(zoomGroupWidth)
                                        .height(42.dp)
                                        .testTag("scanner_zoom_group")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        SCANNER_ZOOM_PRESETS.forEach { preset ->
                                            val isSelected = selectedZoomLabel == preset.label
                                            Box(
                                                modifier = Modifier
                                                    .width(zoomItemWidth)
                                                    .height(40.dp)
                                                    .clickable { onSelectZoomLabel(preset.label) }
                                                    .testTag("scanner_zoom_${preset.label}"),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                BoxWithConstraints(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .padding(2.dp)
                                                        .clip(CircleShape)
                                                        .background(if (isSelected) colors.accent else Color.Transparent)
                                                        .padding(horizontal = 2.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    val zoomDensity = LocalDensity.current
                                                    ScannerFitSingleLineText(
                                                        text = preset.label,
                                                        style = NeoTextStyles.MonoSmall.copy(
                                                            fontSize = 11.sp,
                                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                        ),
                                                        color = if (isSelected) colors.onAccent else Color.White,
                                                        maxWidthPx = with(zoomDensity) { maxWidth.roundToPx() },
                                                        maxHeightPx = with(zoomDensity) { (maxHeight - 2.dp).coerceAtLeast(14.dp).roundToPx() },
                                                        minFontSizeSp = 7.5f
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Center: 64dp Primary Capture / Shutter Button (sets natural height of bottom row)
                        Box(
                            modifier = Modifier.padding(horizontal = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                onClick = onCaptureClick,
                                shape = CircleShape,
                                color = ScannerGlassBg,
                                border = BorderStroke(2.5.dp, Color.White),
                                modifier = Modifier
                                    .size(captureSize)
                                    .testTag("scanner_capture_button")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(5.dp)
                                        .clip(CircleShape)
                                        .background(colors.accent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isCapturingFrame) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(22.dp),
                                            strokeWidth = 2.5.dp,
                                            color = colors.onAccent
                                        )
                                    } else if (activeMode == SmartScannerMode.GOOGLE_LENS) {
                                        Icon(
                                            imageVector = Icons.Default.Search,
                                            contentDescription = "Capture with Google Lens",
                                            tint = colors.onAccent,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.CameraAlt,
                                            contentDescription = "Capture and scan now",
                                            tint = colors.onAccent,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Right: Manual Entry / Code button (>= 40dp touch target, shrinks/shortens label instead of wrapping)
                        val rightModifier = if (canCenterCaptureSymmetrically) {
                            Modifier.weight(1f)
                        } else {
                            Modifier.widthIn(min = 48.dp, max = rightButtonMaxWidth)
                        }
                        Box(
                            modifier = rightModifier,
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            Surface(
                                onClick = onRightActionClick,
                                shape = CircleShape,
                                color = ScannerGlassBg,
                                border = BorderStroke(1.dp, ScannerGlassBorder),
                                modifier = Modifier
                                    .height(42.dp)
                                    .widthIn(min = 48.dp, max = rightButtonMaxWidth)
                                    .testTag("scanner_manual_entry_button")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .padding(horizontal = if (isCompactWidth) 8.dp else 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Keyboard,
                                        contentDescription = "Manual IMEI or model code",
                                        tint = colors.accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    val textAvailDp = (rightButtonMaxWidth - (if (isCompactWidth) 36.dp else 40.dp))
                                        .coerceAtLeast(24.dp)
                                    val btnDensity = LocalDensity.current
                                    ScannerFitSingleLineText(
                                        text = "*#06# / Code",
                                        shortText = "*#06#",
                                        style = NeoTextStyles.MonoSmall.copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = Color.White,
                                        maxWidthPx = with(btnDensity) { textAvailDp.roundToPx() },
                                        maxHeightPx = with(btnDensity) { 28.dp.roundToPx() },
                                        minFontSizeSp = 7.5f,
                                        textAlign = TextAlign.Start
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScannerFitSingleLineText(
    text: String,
    shortText: String = text,
    style: TextStyle,
    color: Color,
    maxWidthPx: Int,
    maxHeightPx: Int,
    minFontSizeSp: Float = 8.5f,
    textAlign: TextAlign = TextAlign.Center,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val baseSp = if (style.fontSize.value.isFinite() && style.fontSize.value > 0f) {
        style.fontSize.value
    } else {
        12f
    }

    val (resolvedText, resolvedFontSp) = remember(
        text,
        shortText,
        style,
        maxWidthPx,
        maxHeightPx,
        minFontSizeSp,
        density.density,
        density.fontScale
    ) {
        val safeW = maxWidthPx.coerceAtLeast(1)
        val safeH = maxHeightPx.coerceAtLeast(1)
        val maxSpForHeight = ((safeH / density.density) / (density.fontScale.coerceAtLeast(1f) * 1.25f))
            .coerceAtLeast(6.5f)
        val startSp = minOf(baseSp, maxSpForHeight)
        val effectiveMinSp = minOf(minFontSizeSp, startSp)

        fun tryFit(candidate: String, floorSp: Float): Float? {
            val steps = listOf(1.0f, 0.92f, 0.84f, 0.76f, 0.68f)
                .map { (startSp * it).coerceAtLeast(floorSp) }
                .distinct()
            for (spVal in steps) {
                val measured = textMeasurer.measure(
                    text = AnnotatedString(candidate),
                    style = style.copy(
                        fontSize = spVal.sp,
                        lineHeight = (spVal * 1.12f).sp
                    ),
                    maxLines = 1,
                    softWrap = false
                )
                if (measured.size.width <= safeW && measured.size.height <= safeH) {
                    return spVal
                }
            }
            return null
        }

        val fullFit = tryFit(text, effectiveMinSp)
        if (fullFit != null) {
            text to fullFit
        } else if (shortText != text) {
            val shortFloor = minOf(effectiveMinSp, 7.0f)
            val shortFit = tryFit(shortText, shortFloor)
            if (shortFit != null) {
                shortText to shortFit
            } else {
                shortText to shortFloor
            }
        } else {
            text to minOf(effectiveMinSp, 7.0f)
        }
    }

    Text(
        text = resolvedText,
        style = style.copy(
            fontSize = resolvedFontSp.sp,
            lineHeight = (resolvedFontSp * 1.12f).sp
        ),
        color = color,
        textAlign = textAlign,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

@Composable
private fun ScannerGlassIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 18.dp,
    isActive: Boolean = false,
    activeColor: Color = NeoTheme.colors.accent
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (isActive) activeColor else ScannerGlassBg,
        border = BorderStroke(1.dp, if (isActive) activeColor else ScannerGlassBorder),
        modifier = modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (isActive) NeoTheme.colors.onAccent else Color.White,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/**
 * Full-bleed darkened scrim with an offscreen BlendMode.Clear cutout, corner brackets,
 * and laser line aligned strictly to the measured middle viewfinder frame rect.
 */
@Composable
private fun SmartScannerViewfinderBackdrop(
    activeMode: SmartScannerMode,
    cutoutRect: Rect?,
    isDetected: Boolean,
    reduceAnimations: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val bracketColor = if (isDetected) AccentEmerald else accentColor

    val laserFraction by if (reduceAnimations || isDetected || activeMode == SmartScannerMode.GOOGLE_LENS) {
        remember { mutableFloatStateOf(0.5f) }
    } else {
        val transition = rememberInfiniteTransition(label = "SmartScannerLaser")
        transition.animateFloat(
            initialValue = 0.08f,
            targetValue = 0.92f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1850, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "LaserYFraction"
        )
    }

    Box(
        modifier = modifier
            .background(Color.Transparent)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                val cornerRadiusPx = 16.dp.toPx()
                val strokePx = 3.dp.toPx()
                val borderStrokePx = 1.dp.toPx()
                val laserHeightPx = 2.5.dp.toPx()
                val laserInsetPx = 12.dp.toPx()

                onDrawBehind {
                    drawRect(color = ScannerScrimColor)

                    // Proportional bottom contrast fade directly inside full-bleed canvas (no fixed Box height)
                    val fadeHeight = minOf(size.height * 0.24f, 136.dp.toPx())
                    if (fadeHeight > 1f) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color(0xA605070B), Color(0xDD05070B)),
                                startY = size.height - fadeHeight,
                                endY = size.height
                            ),
                            topLeft = Offset(0f, size.height - fadeHeight),
                            size = Size(size.width, fadeHeight)
                        )
                    }

                    val rect = cutoutRect
                    if (rect != null && rect.width > 4f && rect.height > 4f) {
                        val left = rect.left
                        val top = rect.top
                        val right = rect.right
                        val bottom = rect.bottom
                        val frameW = rect.width
                        val frameH = rect.height
                        val bracketLen = minOf(24.dp.toPx(), frameW * 0.25f, frameH * 0.35f)
                        val effectiveRadius = minOf(cornerRadiusPx, frameW * 0.2f, frameH * 0.25f)

                        drawRoundRect(
                            color = Color.Transparent,
                            topLeft = Offset(left, top),
                            size = Size(frameW, frameH),
                            cornerRadius = CornerRadius(effectiveRadius, effectiveRadius),
                            blendMode = BlendMode.Clear
                        )
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.25f),
                            topLeft = Offset(left, top),
                            size = Size(frameW, frameH),
                            cornerRadius = CornerRadius(effectiveRadius, effectiveRadius),
                            style = Stroke(width = borderStrokePx)
                        )

                        // Top-left bracket
                        drawLine(bracketColor, Offset(left, top + bracketLen), Offset(left, top + effectiveRadius * 0.4f), strokePx, StrokeCap.Round)
                        drawLine(bracketColor, Offset(left + effectiveRadius * 0.4f, top), Offset(left + bracketLen, top), strokePx, StrokeCap.Round)

                        // Top-right bracket
                        drawLine(bracketColor, Offset(right - bracketLen, top), Offset(right - effectiveRadius * 0.4f, top), strokePx, StrokeCap.Round)
                        drawLine(bracketColor, Offset(right, top + effectiveRadius * 0.4f), Offset(right, top + bracketLen), strokePx, StrokeCap.Round)

                        // Bottom-left bracket
                        drawLine(bracketColor, Offset(left, bottom - bracketLen), Offset(left, bottom - effectiveRadius * 0.4f), strokePx, StrokeCap.Round)
                        drawLine(bracketColor, Offset(left + effectiveRadius * 0.4f, bottom), Offset(left + bracketLen, bottom), strokePx, StrokeCap.Round)

                        // Bottom-right bracket
                        drawLine(bracketColor, Offset(right - bracketLen, bottom), Offset(right - effectiveRadius * 0.4f, bottom), strokePx, StrokeCap.Round)
                        drawLine(bracketColor, Offset(right, bottom - effectiveRadius * 0.4f), Offset(right, bottom - bracketLen), strokePx, StrokeCap.Round)

                        // Animated laser scan bar strictly inside the cutout
                        if (!isDetected && activeMode != SmartScannerMode.GOOGLE_LENS && frameW > laserInsetPx * 2f + 8f) {
                            val laserLeft = left + laserInsetPx
                            val laserWidth = frameW - laserInsetPx * 2f
                            val laserY = top + frameH * laserFraction
                            val laserBrush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    bracketColor.copy(alpha = 0.92f),
                                    Color.White.copy(alpha = 0.95f),
                                    bracketColor.copy(alpha = 0.92f),
                                    Color.Transparent
                                ),
                                startX = laserLeft,
                                endX = laserLeft + laserWidth
                            )
                            drawRoundRect(
                                brush = laserBrush,
                                topLeft = Offset(laserLeft, laserY - laserHeightPx / 2f),
                                size = Size(laserWidth, laserHeightPx),
                                cornerRadius = CornerRadius(laserHeightPx / 2f, laserHeightPx / 2f)
                            )
                        }
                    }
                }
            }
    )
}

/**
 * Animated Tap-to-Focus reticle rendered via Modifier.drawWithCache + Modifier.graphicsLayer.
 */
@Composable
private fun SmartFocusRingOverlay(
    tapOffset: Offset?,
    tapTrigger: Int,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val scaleAnim = remember { Animatable(1.35f) }
    val alphaAnim = remember { Animatable(0f) }

    LaunchedEffect(tapTrigger) {
        if (tapOffset != null && tapTrigger > 0) {
            scaleAnim.snapTo(1.35f)
            alphaAnim.snapTo(1f)
            launch {
                scaleAnim.animateTo(1f, tween(200, easing = FastOutSlowInEasing))
            }
            delay(550L)
            alphaAnim.animateTo(0f, tween(240))
        }
    }

    if (tapOffset != null && tapTrigger > 0) {
        Box(
            modifier = modifier
                .graphicsLayer {
                    alpha = alphaAnim.value
                }
                .drawWithCache {
                    val baseRadius = 30.dp.toPx()
                    val strokeW = 2.dp.toPx()
                    onDrawBehind {
                        val r = baseRadius * scaleAnim.value
                        drawCircle(
                            color = accentColor,
                            radius = r,
                            center = tapOffset,
                            style = Stroke(width = strokeW)
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.85f),
                            radius = 3.dp.toPx(),
                            center = tapOffset
                        )
                    }
                }
        )
    }
}

/**
 * High-contrast Theme-Aware Material 3 Detection Card with Space Mono badge,
 * resolved smartphone name, and Search Glass Now, Copy, and Scan Again actions.
 */
@Composable
private fun SmartDetectionResultCard(
    detection: SmartScanDetection,
    onSearchNow: (String) -> Unit,
    onCopy: (String) -> Unit,
    onScanAgain: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val cardRadius = uiConfig.cornerRadiusDp.coerceIn(14, 24).dp

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("scanner_detection_card"),
        shape = RoundedCornerShape(cardRadius),
        color = scheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, scheme.outlineVariant),
        shadowElevation = if (colors.isAmoled) 0.dp else 8.dp
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (detection) {
                is SmartScanDetection.ImeiResult -> {
                    val resolvedTitle = buildString {
                        if (!detection.make.isNullOrBlank() &&
                            !detection.model.isNullOrBlank() &&
                            !detection.model.startsWith(detection.make, ignoreCase = true)
                        ) {
                            append(detection.make.trim())
                            append(" ")
                        }
                        if (!detection.model.isNullOrBlank()) {
                            append(detection.model.trim())
                        }
                    }.trim()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = AccentEmerald.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, AccentEmerald.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = AccentEmerald,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "IMEI VALID • LUHN OK",
                                    style = NeoTextStyles.MonoSmall.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = AccentEmerald
                                )
                            }
                        }

                        Text(
                            text = detection.imei,
                            style = NeoTextStyles.MonoSmall.copy(fontSize = 11.sp),
                            color = scheme.onSurfaceVariant
                        )
                    }

                    if (detection.isLookingUp) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = scheme.primary
                            )
                            Text(
                                text = "Resolving smartphone model from IMEI...",
                                style = NeoTextStyles.Body.copy(fontSize = 13.5.sp),
                                color = scheme.onSurface
                            )
                        }
                    } else if (resolvedTitle.isNotBlank()) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = resolvedTitle,
                                style = NeoTextStyles.ScreenTitle.copy(
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = scheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Ready to search compatible tempered glass",
                                style = NeoTextStyles.Body.copy(fontSize = 12.sp),
                                color = scheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "IMEI Captured",
                                style = NeoTextStyles.CardTitle.copy(fontSize = 16.sp),
                                color = scheme.onSurface
                            )
                            Text(
                                text = detection.error ?: "Model lookup unavailable offline. Copy IMEI or try Model Code mode.",
                                style = NeoTextStyles.Body.copy(fontSize = 12.sp),
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }

                    if (!detection.isLookingUp) {
                        val searchQuery = resolvedTitle.ifBlank { detection.imei }
                        Button(
                            onClick = { onSearchNow(searchQuery) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = scheme.primary,
                                contentColor = scheme.onPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("scanner_search_now_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (resolvedTitle.isNotBlank()) "Search Glass Now" else "Search with IMEI",
                                style = NeoTextStyles.Button
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onCopy(if (resolvedTitle.isNotBlank()) resolvedTitle else detection.imei) },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, scheme.outlineVariant),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 46.dp)
                                    .testTag("scanner_copy_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = null,
                                    tint = scheme.onSurface,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Copy",
                                    style = NeoTextStyles.Button.copy(fontSize = 13.sp),
                                    color = scheme.onSurface
                                )
                            }
                            OutlinedButton(
                                onClick = onScanAgain,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, scheme.outlineVariant),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 46.dp)
                                    .testTag("scanner_scan_next_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = scheme.onSurface,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Scan Again",
                                    style = NeoTextStyles.Button.copy(fontSize = 13.sp),
                                    color = scheme.onSurface
                                )
                            }
                        }
                    }
                }

                is SmartScanDetection.ModelCodeResult -> {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = scheme.primaryContainer,
                        border = BorderStroke(1.dp, scheme.primary.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "HARDWARE CODE: ${detection.detectedCode}",
                            style = NeoTextStyles.MonoSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = scheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = detection.marketingName,
                            style = NeoTextStyles.ScreenTitle.copy(
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = scheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                detection.isExactMatch -> "Exact offline hardware code match"
                                detection.isKnownCode -> "Matched regional hardware variant"
                                else -> "Detected raw model code — ready to search"
                            },
                            style = NeoTextStyles.Body.copy(fontSize = 12.sp),
                            color = scheme.onSurfaceVariant
                        )
                    }

                    Button(
                        onClick = { onSearchNow(detection.marketingName) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = scheme.primary,
                            contentColor = scheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("scanner_search_now_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Search Glass Now",
                            style = NeoTextStyles.Button
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onCopy(detection.marketingName) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, scheme.outlineVariant),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 46.dp)
                                .testTag("scanner_copy_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = null,
                                tint = scheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Copy",
                                style = NeoTextStyles.Button.copy(fontSize = 13.sp),
                                color = scheme.onSurface
                            )
                        }
                        OutlinedButton(
                            onClick = onScanAgain,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, scheme.outlineVariant),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 46.dp)
                                .testTag("scanner_scan_next_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = scheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Scan Again",
                                style = NeoTextStyles.Button.copy(fontSize = 13.sp),
                                color = scheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Theme-Aware Material 3 Manual Entry Dialog matching Dark, AMOLED, Midnight Navy, Forest & Light themes.
 * Uses MaterialTheme.colorScheme.surfaceContainerHigh, onSurface, onSurfaceVariant, primary & outlineVariant,
 * with inline format validation hints for BOTH 15-digit IMEI (Luhn check) and Hardware Model Codes.
 */
@Composable
private fun SmartManualEntryDialog(
    onDismiss: () -> Unit,
    onSubmitImei: (String) -> Unit,
    onSubmitModelCode: (ModelCodeMatch) -> Unit
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var inputText by remember { mutableStateOf("") }
    var liveCodePreview by remember { mutableStateOf<ModelCodeMatch?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val digitsOnly = remember(inputText) { inputText.filter { it.isDigit() } }
    val isPureNumeric = remember(inputText) {
        val trimmed = inputText.trim()
        trimmed.isNotEmpty() && trimmed.all { it.isDigit() || it == ' ' || it == '-' }
    }
    val isValid15Imei = remember(digitsOnly) { digitsOnly.length == 15 && isValidImei(digitsOnly) }
    val isInvalid15Checksum = remember(digitsOnly, isPureNumeric) {
        isPureNumeric && digitsOnly.length == 15 && !isValidImei(digitsOnly)
    }

    LaunchedEffect(inputText) {
        errorMsg = null
        val trimmed = inputText.trim()
        if (!isPureNumeric && trimmed.length >= 4) {
            liveCodePreview = ModelCodeMapper.resolve(context, trimmed)
        } else {
            liveCodePreview = null
        }
    }

    fun submit() {
        val trimmed = inputText.trim()
        if (trimmed.isEmpty()) {
            errorMsg = "Enter a 15-digit IMEI or hardware model code"
            return
        }
        if (isPureNumeric) {
            if (isValid15Imei) {
                onSubmitImei(digitsOnly)
            } else {
                errorMsg = if (digitsOnly.length != 15) {
                    "IMEI must be 15 digits (${digitsOnly.length}/15 entered)"
                } else {
                    "Invalid IMEI Luhn checksum — verify the 15 digits"
                }
            }
        } else {
            val match = liveCodePreview ?: ModelCodeMatch(
                detectedCode = ModelCodeMapper.normalizeCode(trimmed),
                marketingName = trimmed,
                isExactMatch = false,
                isKnownCode = false
            )
            onSubmitModelCode(match)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("scanner_manual_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = scheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, scheme.outlineVariant),
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = scheme.primaryContainer,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Keyboard,
                                contentDescription = null,
                                tint = scheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Manual IMEI or Model Code",
                            style = NeoTextStyles.CardTitle.copy(fontSize = 17.sp),
                            color = scheme.onSurface
                        )
                        Text(
                            text = "Dial *#06# or read code from phone back/box",
                            style = NeoTextStyles.Body.copy(fontSize = 12.sp),
                            color = scheme.onSurfaceVariant
                        )
                    }
                }

                // Input Field
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = scheme.surfaceVariant,
                    border = BorderStroke(
                        width = if (isValid15Imei || liveCodePreview != null || errorMsg != null || isInvalid15Checksum) 1.5.dp else 1.dp,
                        color = when {
                            errorMsg != null || isInvalid15Checksum -> scheme.error
                            isValid15Imei || liveCodePreview != null -> AccentEmerald
                            else -> scheme.outlineVariant
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp)
                    ) {
                        if (inputText.isEmpty()) {
                            Text(
                                text = "358240051111110 or V2321 / SM-A556E",
                                style = NeoTextStyles.MonoSmall.copy(fontSize = 13.5.sp),
                                color = scheme.onSurfaceVariant.copy(alpha = 0.72f)
                            )
                        }
                        BasicTextField(
                            value = inputText,
                            onValueChange = { if (it.length <= 24) inputText = it },
                            singleLine = true,
                            textStyle = NeoTextStyles.MonoSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface
                            ),
                            cursorBrush = SolidColor(scheme.primary),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Characters,
                                imeAction = ImeAction.Search
                            ),
                            keyboardActions = KeyboardActions(onSearch = { submit() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("scanner_manual_input")
                        )
                    }
                }

                // Inline Format Validation Hint Card (15-digit IMEI Luhn check OR Hardware Model Code)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = scheme.surfaceVariant.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, scheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        when {
                            errorMsg != null -> {
                                Text(
                                    text = errorMsg.orEmpty(),
                                    style = NeoTextStyles.MonoSmall.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                                    color = scheme.error
                                )
                            }
                            isValid15Imei -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = AccentEmerald,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "15-digit IMEI • Luhn Check Passed (15/15)",
                                        style = NeoTextStyles.MonoSmall.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                                        color = AccentEmerald
                                    )
                                }
                            }
                            isInvalid15Checksum -> {
                                Text(
                                    text = "15 digits entered • Luhn Check Failed (verify digits)",
                                    style = NeoTextStyles.MonoSmall.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                                    color = scheme.error
                                )
                            }
                            isPureNumeric -> {
                                Text(
                                    text = "15-digit IMEI (Luhn checked): ${digitsOnly.length} / 15 digits",
                                    style = NeoTextStyles.MonoSmall.copy(fontSize = 11.5.sp),
                                    color = scheme.primary
                                )
                            }
                            liveCodePreview != null -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = AccentEmerald,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "Model Code Match: ${liveCodePreview!!.marketingName}",
                                        style = NeoTextStyles.MonoSmall.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                                        color = AccentEmerald
                                    )
                                }
                            }
                            else -> {
                                Text(
                                    text = "• 15-digit IMEI — auto Luhn checksum validation",
                                    style = NeoTextStyles.MonoSmall.copy(fontSize = 11.sp),
                                    color = scheme.onSurfaceVariant
                                )
                                Text(
                                    text = "• Hardware Code — e.g. V2321, SM-A556E, CPH2591",
                                    style = NeoTextStyles.MonoSmall.copy(fontSize = 11.sp),
                                    color = scheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, scheme.outlineVariant),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = "Cancel",
                            style = NeoTextStyles.Button.copy(fontSize = 13.5.sp),
                            color = scheme.onSurface
                        )
                    }
                    Button(
                        onClick = { submit() },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = scheme.primary,
                            contentColor = scheme.onPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("scanner_manual_submit_button")
                    ) {
                        Text(
                            text = if (isPureNumeric) "Lookup IMEI" else "Continue",
                            style = NeoTextStyles.Button.copy(fontSize = 13.5.sp)
                        )
                    }
                }
            }
        }
    }
}
