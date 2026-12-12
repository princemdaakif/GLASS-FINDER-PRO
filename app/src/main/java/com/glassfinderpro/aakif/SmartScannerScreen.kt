package com.glassfinderpro.aakif

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.net.Uri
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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material.icons.filled.History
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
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

enum class SmartScannerMode(val label: String) {
    AUTO("Auto"),
    IMEI("IMEI"),
    MODEL_CODE("Model Code"),
    GOOGLE_LENS("Lens")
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

    // Compact animated viewfinder height per mode
    val targetFrameHeight = when (activeMode) {
        SmartScannerMode.IMEI -> 120.dp
        SmartScannerMode.MODEL_CODE -> 96.dp
        SmartScannerMode.AUTO, SmartScannerMode.GOOGLE_LENS -> 175.dp
    }
    val animatedFrameHeight by animateDpAsState(
        targetValue = targetFrameHeight,
        animationSpec = tween(durationMillis = if (uiConfig.animationsDisabled) 0 else 200, easing = FastOutSlowInEasing),
        label = "ViewfinderFrameHeight"
    )

    val modeInstructionText = when (activeMode) {
        SmartScannerMode.AUTO -> "Align IMEI barcode or printed model code"
        SmartScannerMode.IMEI -> "Align 15-digit IMEI barcode inside frame"
        SmartScannerMode.MODEL_CODE -> "Focus on printed code (V2321, SM-*, CPH*)"
        SmartScannerMode.GOOGLE_LENS -> "Tap shutter below to search via Google Lens"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        // Ensure full edge-to-edge transparent window dispatch for live CameraX TextureView visibility
        val dialogView = LocalView.current
        SideEffect {
            val window = (dialogView.parent as? DialogWindowProvider)?.window
            if (window != null) {
                WindowCompat.setDecorFitsSystemWindows(window, false)
                window.setDimAmount(0f)
                window.setBackgroundDrawableResource(android.R.color.transparent)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Transparent)
                .testTag("smart_scanner_screen")
        ) {
            // 1. Live CameraX Preview + Tap-to-Focus + Transparent Scrim Viewfinder HUD
            if (hasCameraPermission) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Transparent),
                    factory = { previewView }
                )

                // 2. Compact Viewfinder HUD with Offscreen Clear Cutout & Single-Line Tip
                SmartScannerViewfinderOverlay(
                    activeMode = activeMode,
                    frameHeightDp = animatedFrameHeight,
                    isDetected = detection != null,
                    reduceAnimations = uiConfig.animationsDisabled,
                    accentColor = colors.accent,
                    liveTickerText = if (detection == null) liveDetectedText else null,
                    instructionText = if (detection == null) modeInstructionText else null,
                    modifier = Modifier.fillMaxSize()
                )

                // 3. Tap-to-Focus animated focus ring
                SmartFocusRingOverlay(
                    tapOffset = focusTapOffset,
                    tapTrigger = focusTapTrigger,
                    accentColor = colors.accent,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                // Compact Centered "Enable Camera" Card (Gallery & Manual stay usable)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF0A0D13))
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 330.dp)
                            .testTag("scanner_permission_card"),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                                modifier = Modifier.size(50.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.QrCodeScanner,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Enable Camera",
                                style = NeoTextStyles.CardTitle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = if (permissionDenied) {
                                    "Allow camera to scan IMEI or model codes, or use Gallery / Manual below."
                                } else {
                                    "Grant camera access for live IMEI and model code scanning."
                                },
                                style = NeoTextStyles.Body.copy(fontSize = 12.5.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 44.dp)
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
                                    style = NeoTextStyles.Button
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        galleryPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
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
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                OutlinedButton(
                                    onClick = { showManualDialog = true },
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
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Compact Top Header (44.dp) + Compact 4-Mode Bar (36.dp) with 8.dp gap
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ScannerGlassIconButton(
                            icon = Icons.Default.Close,
                            contentDescription = "Close scanner",
                            onClick = onDismiss,
                            size = 36.dp,
                            iconSize = 18.dp,
                            modifier = Modifier.testTag("scanner_close_button")
                        )
                        Text(
                            text = "Smart Scanner",
                            style = NeoTextStyles.ScreenTitle.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!isFrontCamera && hasCameraPermission) {
                            ScannerGlassIconButton(
                                icon = if (isTorchOn) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                contentDescription = if (isTorchOn) "Turn flashlight off" else "Turn flashlight on",
                                isActive = isTorchOn,
                                activeColor = colors.accent,
                                onClick = { isTorchOn = !isTorchOn },
                                size = 36.dp,
                                iconSize = 18.dp,
                                modifier = Modifier.testTag("scanner_torch_button")
                            )
                        }
                        if (hasCameraPermission) {
                            ScannerGlassIconButton(
                                icon = Icons.Default.Cameraswitch,
                                contentDescription = "Switch camera",
                                isActive = isFrontCamera,
                                activeColor = colors.accent,
                                onClick = {
                                    isFrontCamera = !isFrontCamera
                                    if (isFrontCamera) isTorchOn = false
                                },
                                size = 36.dp,
                                iconSize = 18.dp,
                                modifier = Modifier.testTag("scanner_flip_button")
                            )
                        }
                        ScannerGlassIconButton(
                            icon = Icons.Default.PhotoLibrary,
                            contentDescription = "Pick photo from gallery",
                            onClick = {
                                galleryPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            size = 36.dp,
                            iconSize = 18.dp,
                            modifier = Modifier.testTag("scanner_gallery_button")
                        )
                    }
                }

                // Compact Mode Bar (36.dp height, 4 equal-weight pills, 12.sp)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = ScannerGlassBg,
                    border = BorderStroke(1.dp, ScannerGlassBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SmartScannerMode.entries.forEach { mode ->
                            val selected = activeMode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (selected) colors.accent else Color.Transparent)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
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
                                    }
                                    .testTag("scanner_mode_${mode.name.lowercase(Locale.US)}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.label,
                                    style = NeoTextStyles.MonoSmall.copy(
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) colors.onAccent else Color(0xFFD7DEE9),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Transient feedback pill or live IMEI digit progress
                val bannerText = when {
                    isGalleryProcessing -> "Analyzing selected photo..."
                    isCapturingFrame -> "Scanning frame..."
                    statusBannerText != null -> statusBannerText
                    detection == null && (activeMode == SmartScannerMode.IMEI || activeMode == SmartScannerMode.AUTO) && detectedDigitsProgress in 6..14 ->
                        "Detecting IMEI: $detectedDigitsProgress / 15 digits"
                    else -> null
                }

                AnimatedVisibility(
                    visible = bannerText != null,
                    enter = fadeIn(tween(150)),
                    exit = fadeOut(tween(150))
                ) {
                    Surface(
                        shape = CircleShape,
                        color = ScannerGlassBg,
                        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.55f)),
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isGalleryProcessing || isCapturingFrame) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(12.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.accent
                                )
                            }
                            Text(
                                text = bannerText.orEmpty(),
                                style = NeoTextStyles.MonoSmall.copy(fontSize = 11.sp),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 5. Compact Bottom Control Dock (navigationBarsPadding + 10.dp bottom padding — Zero Clipping)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xB805070B), Color(0xE005070B))
                        )
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Row 1: Compact Zoom Pill (34.dp) + Centered 48.dp Capture Shutter + Compact Manual Button (34.dp)
                    if (detection == null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Left: Compact Zoom Pill (1x | 1.5x | 2x, 11.sp Space Mono, 34.dp height)
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (hasCameraPermission && !isFrontCamera && activeMode != SmartScannerMode.GOOGLE_LENS) {
                                    Surface(
                                        shape = CircleShape,
                                        color = ScannerGlassBg,
                                        border = BorderStroke(1.dp, ScannerGlassBorder),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .padding(horizontal = 3.dp, vertical = 3.dp),
                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            SCANNER_ZOOM_PRESETS.forEach { preset ->
                                                val isSelected = selectedZoomPreset == preset
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxHeight()
                                                        .clip(CircleShape)
                                                        .background(if (isSelected) colors.accent else Color.Transparent)
                                                        .clickable {
                                                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                                                            selectedZoomPreset = preset
                                                        }
                                                        .padding(horizontal = 8.dp)
                                                        .testTag("scanner_zoom_${preset.label}"),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = preset.label,
                                                        style = NeoTextStyles.MonoSmall.copy(
                                                            fontSize = 11.sp,
                                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                        ),
                                                        color = if (isSelected) colors.onAccent else Color.White,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Center: Compact 48.dp Primary Circular Capture / Scan Now Button
                            Box(
                                modifier = Modifier.padding(horizontal = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    onClick = {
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
                                    shape = CircleShape,
                                    color = ScannerGlassBg,
                                    border = BorderStroke(2.dp, Color.White),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("scanner_capture_button")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(4.dp)
                                            .clip(CircleShape)
                                            .background(colors.accent),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isCapturingFrame) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = colors.onAccent
                                            )
                                        } else if (activeMode == SmartScannerMode.GOOGLE_LENS) {
                                            Icon(
                                                imageVector = Icons.Default.Search,
                                                contentDescription = "Capture with Google Lens",
                                                tint = colors.onAccent,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.CameraAlt,
                                                contentDescription = "Capture and scan now",
                                                tint = colors.onAccent,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // Right: Compact Manual Entry Button (*#06# / Code, 11.sp, 34.dp height)
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Surface(
                                    onClick = {
                                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                                        showManualDialog = true
                                    },
                                    shape = CircleShape,
                                    color = ScannerGlassBg,
                                    border = BorderStroke(1.dp, ScannerGlassBorder),
                                    modifier = Modifier
                                        .height(34.dp)
                                        .testTag("scanner_manual_entry_button")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Keyboard,
                                            contentDescription = null,
                                            tint = colors.accent,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "*#06# / Code",
                                            style = NeoTextStyles.MonoSmall.copy(
                                                fontSize = 11.sp,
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
                        }
                    }

                    // Interactive Floating Theme-Aware Detection Card
                    AnimatedVisibility(
                        visible = detection != null,
                        enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(tween(180)),
                        exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(tween(140))
                    ) {
                        val currentDetection = detection
                        if (currentDetection != null) {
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

                    // Row 2: Compact Horizontal Recent Scans Strip (30.dp height, 13.dp History icon + 28.dp chips)
                    if (detection == null && recentScans.isNotEmpty()) {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(30.dp)
                                .testTag("scanner_recent_scans_row"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp)
                        ) {
                            item(key = "scanner_recent_icon", contentType = "recent_icon") {
                                Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = "Recent scans",
                                    tint = Color(0xFFD0D8E4),
                                    modifier = Modifier
                                        .padding(end = 2.dp)
                                        .size(13.dp)
                                )
                            }

                            items(
                                items = recentScans.take(10),
                                key = { "${it.imei}_${it.timestamp}" },
                                contentType = { "recent_scan_chip" }
                            ) { record ->
                                val displayLabel = remember(record) {
                                    when {
                                        !record.model.isNullOrBlank() -> record.model
                                        else -> record.imei
                                    }
                                }
                                val searchTarget = remember(record) {
                                    buildString {
                                        if (!record.make.isNullOrBlank() &&
                                            !record.make.equals("CODE", ignoreCase = true) &&
                                            !record.model.isNullOrBlank() &&
                                            !record.model.startsWith(record.make, ignoreCase = true)
                                        ) {
                                            append(record.make.trim())
                                            append(" ")
                                        }
                                        if (!record.model.isNullOrBlank()) {
                                            append(record.model.trim())
                                        } else {
                                            append(record.imei)
                                        }
                                    }.trim()
                                }
                                Surface(
                                    onClick = {
                                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                                        onSearchModel(searchTarget)
                                    },
                                    shape = CircleShape,
                                    color = ScannerGlassBg,
                                    border = BorderStroke(1.dp, ScannerGlassBorder),
                                    modifier = Modifier.height(28.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .padding(horizontal = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = displayLabel,
                                            style = NeoTextStyles.MonoSmall.copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            color = Color.White,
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
            }

            // 6. Theme-Aware Material 3 Manual Entry Dialog (supports BOTH 15-digit IMEI & Hardware Model Codes)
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
}

@Composable
private fun ScannerGlassIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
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
 * Hardware-accelerated compact Viewfinder HUD with:
 * - Animated frame height (IMEI 120dp, Model Code 96dp, Auto/Lens 175dp, width 0.84f)
 * - Live Detected Text Ticker directly above the frame
 * - Compact single-line 11.sp Instructional Pill 10.dp below the frame
 */
@Composable
private fun SmartScannerViewfinderOverlay(
    activeMode: SmartScannerMode,
    frameHeightDp: Dp,
    isDetected: Boolean,
    reduceAnimations: Boolean,
    accentColor: Color,
    liveTickerText: String?,
    instructionText: String?,
    modifier: Modifier = Modifier
) {
    val bracketColor = if (isDetected) AccentEmerald else accentColor
    val density = LocalDensity.current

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

    BoxWithConstraints(
        modifier = modifier.background(Color.Transparent)
    ) {
        val frameWidthDp = maxWidth * 0.84f
        val frameWidthPx = with(density) { frameWidthDp.toPx() }
        val frameHeightPx = with(density) { frameHeightDp.toPx() }
        val containerHeightPx = with(density) { maxHeight.toPx() }
        val minTopPx = with(density) { 126.dp.toPx() }
        val bottomDockReservedPx = with(density) { 132.dp.toPx() }
        val middleAvailable = (containerHeightPx - minTopPx - bottomDockReservedPx - frameHeightPx).coerceAtLeast(0f)
        val topPx = minTopPx + middleAvailable * 0.44f
        val topDp = with(density) { topPx.toDp() }

        // Transparent Canvas with semi-transparent scrim & Offscreen BlendMode.Clear cutout
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Transparent)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithCache {
                    val left = (size.width - frameWidthPx) / 2f
                    val cornerRadiusPx = 16.dp.toPx()
                    val bracketLen = 24.dp.toPx()
                    val strokePx = 3.dp.toPx()

                    onDrawBehind {
                        drawRect(color = ScannerScrimColor)
                        drawRoundRect(
                            color = Color.Transparent,
                            topLeft = Offset(left, topPx),
                            size = Size(frameWidthPx, frameHeightPx),
                            cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
                            blendMode = BlendMode.Clear
                        )
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.25f),
                            topLeft = Offset(left, topPx),
                            size = Size(frameWidthPx, frameHeightPx),
                            cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
                            style = Stroke(width = 1.dp.toPx())
                        )

                        val right = left + frameWidthPx
                        val bottom = topPx + frameHeightPx

                        // Top-left bracket
                        drawLine(bracketColor, Offset(left, topPx + bracketLen), Offset(left, topPx + cornerRadiusPx * 0.4f), strokePx, StrokeCap.Round)
                        drawLine(bracketColor, Offset(left + cornerRadiusPx * 0.4f, topPx), Offset(left + bracketLen, topPx), strokePx, StrokeCap.Round)

                        // Top-right bracket
                        drawLine(bracketColor, Offset(right - bracketLen, topPx), Offset(right - cornerRadiusPx * 0.4f, topPx), strokePx, StrokeCap.Round)
                        drawLine(bracketColor, Offset(right, topPx + cornerRadiusPx * 0.4f), Offset(right, topPx + bracketLen), strokePx, StrokeCap.Round)

                        // Bottom-left bracket
                        drawLine(bracketColor, Offset(left, bottom - bracketLen), Offset(left, bottom - cornerRadiusPx * 0.4f), strokePx, StrokeCap.Round)
                        drawLine(bracketColor, Offset(left + cornerRadiusPx * 0.4f, bottom), Offset(left + bracketLen, bottom), strokePx, StrokeCap.Round)

                        // Bottom-right bracket
                        drawLine(bracketColor, Offset(right - bracketLen, bottom), Offset(right - cornerRadiusPx * 0.4f, bottom), strokePx, StrokeCap.Round)
                        drawLine(bracketColor, Offset(right, bottom - cornerRadiusPx * 0.4f), Offset(right, bottom - bracketLen), strokePx, StrokeCap.Round)
                    }
                }
        )

        // Subtle Live Detected Text Ticker Pill directly ABOVE viewfinder
        AnimatedVisibility(
            visible = !liveTickerText.isNullOrBlank(),
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(220)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (topDp - 34.dp).coerceAtLeast(108.dp))
                .padding(horizontal = 20.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = ScannerGlassBg,
                border = BorderStroke(1.dp, AccentEmerald.copy(alpha = 0.55f)),
                modifier = Modifier.testTag("scanner_live_text_ticker")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(AccentEmerald)
                    )
                    Text(
                        text = "Seeing: ${liveTickerText.orEmpty()}",
                        style = NeoTextStyles.MonoSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Smooth laser line animated strictly via graphicsLayer translationY
        if (!isDetected && activeMode != SmartScannerMode.GOOGLE_LENS) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .width(frameWidthDp - 24.dp)
                    .height(2.5.dp)
                    .graphicsLayer {
                        translationY = topPx + frameHeightPx * laserFraction
                    }
                    .drawWithCache {
                        val laserBrush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                bracketColor.copy(alpha = 0.92f),
                                Color.White.copy(alpha = 0.95f),
                                bracketColor.copy(alpha = 0.92f),
                                Color.Transparent
                            )
                        )
                        onDrawBehind {
                            drawRoundRect(
                                brush = laserBrush,
                                cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                            )
                        }
                    }
            )
        }

        // Single-line compact instructional pill 10.dp directly below viewfinder frame
        AnimatedVisibility(
            visible = !instructionText.isNullOrBlank(),
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = topDp + frameHeightDp + 10.dp)
                .padding(horizontal = 18.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = ScannerGlassBg,
                border = BorderStroke(1.dp, ScannerGlassBorder),
                modifier = Modifier.testTag("scanner_instruction_pill")
            ) {
                Text(
                    text = instructionText.orEmpty(),
                    style = NeoTextStyles.Body.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = Color(0xFFE6ECF5),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }
    }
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
