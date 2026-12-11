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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.glassfinderpro.aakif.ui.NeoActionButton
import com.glassfinderpro.aakif.ui.NeoSecondaryButton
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

enum class SmartScannerMode(val label: String) {
    AUTO("Auto"),
    IMEI("IMEI"),
    MODEL_CODE("Model Code"),
    GOOGLE_LENS("Lens")
}

@Immutable
private data class ZoomPreset(val label: String, val linearZoom: Float)

private val SCANNER_ZOOM_PRESETS = listOf(
    ZoomPreset("1.0x", 0f),
    ZoomPreset("1.5x", 0.25f),
    ZoomPreset("2.0x", 0.50f)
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

private val ScannerGlassBg = Color(0xB80E1117)
private val ScannerGlassBorder = Color(0x3DFFFFFF)
private val ScannerScrimColor = Color(0x9E07090D)

/**
 * Unified Full-Screen Smart Scanner Studio for Glass Finder by AAKIF.
 * Supports:
 * - Auto (All-in-One IMEI Barcode/OCR + Hardware Model Code OCR)
 * - IMEI / Barcode (15-digit Luhn-validated + live Phonecheck model lookup)
 * - Model Code OCR (Offline hardware code mapping via assets/model_codes.json)
 * - Google Lens (1-tap photo capture into Google Lens + clipboard auto-search on return)
 * - Zero-permission Gallery Pick (Android Photo Picker)
 * - Tap-to-Focus with animated focus ring, Quick Zoom pills, Manual Entry, & Recent Scans strip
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

    var detection by remember { mutableStateOf<SmartScanDetection?>(null) }
    var detectedDigitsProgress by remember { mutableIntStateOf(0) }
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

    // Clear transient status banner automatically
    LaunchedEffect(statusBannerText) {
        if (statusBannerText != null) {
            delay(2400L)
            statusBannerText = null
        }
    }

    // Lazily allocated ML Kit & single-thread CameraX analyzer executor
    val barcodeScanner = remember { BarcodeScanning.getClient() }
    val textRecognizer = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val lastFrameAnalyzedMs = remember { AtomicLong(0L) }
    val isFrameInFlight = remember { AtomicBoolean(false) }
    val isScanLocked = remember { AtomicBoolean(false) }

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
        isScanLocked.set(false)
    }

    fun handleImeiDetected(validImei: String) {
        isScanLocked.set(true)
        detectedDigitsProgress = 15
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

                // Run Barcode scan first when in AUTO or IMEI mode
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
                                // Fallback to Text Recognition on the picked image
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF07090D))
                .testTag("smart_scanner_screen")
        ) {
            // 1. Live CameraX Preview + Tap-to-Focus + Throttled ML Kit Pipeline
            if (hasCameraPermission) {
                key(isFrontCamera) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            val previewView = PreviewView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                scaleType = PreviewView.ScaleType.FILL_CENTER
                            }

                            @SuppressLint("ClickableViewAccessibility")
                            previewView.setOnTouchListener { v, event ->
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

                            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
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
                                        val now = System.currentTimeMillis()
                                        if (mode == SmartScannerMode.GOOGLE_LENS ||
                                            isScanLocked.get() ||
                                            now - lastFrameAnalyzedMs.get() < 300L ||
                                            !isFrameInFlight.compareAndSet(false, true)
                                        ) {
                                            imageProxy.close()
                                            return@setAnalyzer
                                        }
                                        lastFrameAnalyzedMs.set(now)

                                        val mediaImage = imageProxy.image
                                        if (mediaImage == null) {
                                            isFrameInFlight.set(false)
                                            imageProxy.close()
                                            return@setAnalyzer
                                        }

                                        val inputImage = InputImage.fromMediaImage(
                                            mediaImage,
                                            imageProxy.imageInfo.rotationDegrees
                                        )

                                        fun finishFrame() {
                                            isFrameInFlight.set(false)
                                            try {
                                                imageProxy.close()
                                            } catch (_: Throwable) {}
                                        }

                                        fun runTextRecognitionOnFrame() {
                                            textRecognizer.process(inputImage)
                                                .addOnSuccessListener { visionText ->
                                                    if (isScanLocked.get()) return@addOnSuccessListener
                                                    val fullText = visionText.text
                                                    if (fullText.isBlank()) return@addOnSuccessListener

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
                                                            return@addOnSuccessListener
                                                        }
                                                    }

                                                    // Check Hardware Model Code if AUTO or MODEL_CODE
                                                    if (mode == SmartScannerMode.AUTO || mode == SmartScannerMode.MODEL_CODE) {
                                                        scope.launch(Dispatchers.Default + safeHandler) {
                                                            val match = ModelCodeMapper.extractBestMatchFromOcr(ctx, fullText)
                                                            // In Auto mode prioritize known DB codes to avoid false triggers; in Model Code mode accept all plausible codes
                                                            if (match != null && (mode == SmartScannerMode.MODEL_CODE || match.isKnownCode) && !isScanLocked.get()) {
                                                                withContext(Dispatchers.Main) {
                                                                    if (!isScanLocked.get()) {
                                                                        onModelCodeFoundState(match)
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                                .addOnCompleteListener {
                                                    finishFrame()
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

                                                    for (barcode in barcodes) {
                                                        val raw = barcode.rawValue ?: continue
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

                                    val selector = if (isFrontCamera) {
                                        CameraSelector.DEFAULT_FRONT_CAMERA
                                    } else {
                                        CameraSelector.DEFAULT_BACK_CAMERA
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
                                } catch (_: Throwable) {}
                            }, ContextCompat.getMainExecutor(ctx))

                            previewView
                        }
                    )
                }

                // 2. Modern Viewfinder HUD (drawWithCache + graphicsLayer, zero per-frame allocations)
                SmartScannerViewfinderOverlay(
                    activeMode = activeMode,
                    isDetected = detection != null,
                    reduceAnimations = uiConfig.animationsDisabled,
                    accentColor = colors.accent,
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
                // Camera permission prompt fallback
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colors.accent.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.4f)),
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.QrCodeScanner,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = if (permissionDenied) "Camera Access Needed" else "Enable Camera to Scan",
                        style = NeoTextStyles.CardTitle.copy(fontSize = 18.sp),
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Scan IMEI barcodes, hardware model codes, or pick a photo from your gallery.",
                        style = NeoTextStyles.Body.copy(fontSize = 13.5.sp),
                        color = Color(0xFFB6C0CF),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NeoActionButton(
                            text = "Grant Camera",
                            onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                            modifier = Modifier.testTag("scanner_grant_camera_button")
                        )
                        NeoSecondaryButton(
                            text = "Manual Entry",
                            onClick = { showManualDialog = true },
                            modifier = Modifier.testTag("scanner_perm_manual_button")
                        )
                    }
                }
            }

            // 4. Top Floating Translucent Dark Glass Header + Segmented Pill Mode Switcher
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ScannerGlassIconButton(
                            icon = Icons.Default.Close,
                            contentDescription = "Close scanner",
                            onClick = onDismiss,
                            modifier = Modifier.testTag("scanner_close_button")
                        )
                        Column {
                            Text(
                                text = "Smart Scanner",
                                style = NeoTextStyles.ScreenTitle.copy(
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color.White,
                                maxLines = 1
                            )
                            Text(
                                text = when (activeMode) {
                                    SmartScannerMode.AUTO -> "IMEI + Model Code Auto"
                                    SmartScannerMode.IMEI -> "15-Digit IMEI & Barcode"
                                    SmartScannerMode.MODEL_CODE -> "Offline Hardware Code OCR"
                                    SmartScannerMode.GOOGLE_LENS -> "Visual Search via Lens"
                                },
                                style = NeoTextStyles.MonoSmall.copy(fontSize = 11.sp),
                                color = Color(0xFFD0D8E4),
                                maxLines = 1
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!isFrontCamera && hasCameraPermission) {
                            ScannerGlassIconButton(
                                icon = if (isTorchOn) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                contentDescription = if (isTorchOn) "Turn flashlight off" else "Turn flashlight on",
                                isActive = isTorchOn,
                                activeColor = colors.accent,
                                onClick = { isTorchOn = !isTorchOn },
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
                            modifier = Modifier.testTag("scanner_gallery_button")
                        )
                    }
                }

                // Segmented Pill Mode Switcher
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = ScannerGlassBg,
                    border = BorderStroke(1.dp, ScannerGlassBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SmartScannerMode.entries.forEach { mode ->
                            val selected = activeMode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) colors.accent else Color.Transparent)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        if (activeMode != mode) {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                                            activeMode = mode
                                            detectedDigitsProgress = 0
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
                                        fontSize = 11.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) colors.onAccent else Color(0xFFD7DEE9),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Transient feedback pill or live IMEI digit counter
                val bannerText = when {
                    isGalleryProcessing -> "Analyzing selected photo..."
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
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isGalleryProcessing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(13.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.accent
                                )
                            }
                            Text(
                                text = bannerText.orEmpty(),
                                style = NeoTextStyles.MonoSmall.copy(fontSize = 11.5.sp),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 5. Bottom Dock: Quick Zoom Pills + Manual Entry Pill + Detection/Lens Card + Recent Scans Strip
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Zoom Pills + Manual Entry Pill (shown while actively scanning)
                if (detection == null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        if (hasCameraPermission && !isFrontCamera && activeMode != SmartScannerMode.GOOGLE_LENS) {
                            Surface(
                                shape = CircleShape,
                                color = ScannerGlassBg,
                                border = BorderStroke(1.dp, ScannerGlassBorder)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SCANNER_ZOOM_PRESETS.forEach { preset ->
                                        val isSelected = selectedZoomPreset == preset
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(if (isSelected) colors.accent else Color.Transparent)
                                                .clickable {
                                                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                                                    selectedZoomPreset = preset
                                                }
                                                .padding(horizontal = 11.dp, vertical = 6.dp)
                                                .testTag("scanner_zoom_${preset.label}"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = preset.label,
                                                style = NeoTextStyles.MonoSmall.copy(
                                                    fontSize = 11.sp,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                ),
                                                color = if (isSelected) colors.onAccent else Color.White
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.width(1.dp))
                        }

                        // Manual Entry Pill (*#06# / Code)
                        Surface(
                            onClick = {
                                performConfiguredHaptic(view, uiConfig.hapticStrength)
                                showManualDialog = true
                            },
                            shape = CircleShape,
                            color = ScannerGlassBg,
                            border = BorderStroke(1.dp, ScannerGlassBorder),
                            modifier = Modifier.testTag("scanner_manual_entry_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Keyboard,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "*#06# / Code",
                                    style = NeoTextStyles.MonoSmall.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                // Interactive Floating Material 3 Detection Card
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
                            onScanNext = {
                                resumeLiveScanning()
                            }
                        )
                    }
                }

                // Google Lens Mode 1-Tap Action Card
                AnimatedVisibility(
                    visible = detection == null && activeMode == SmartScannerMode.GOOGLE_LENS,
                    enter = fadeIn(tween(160)),
                    exit = fadeOut(tween(120))
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = colors.card,
                        border = BorderStroke(1.dp, colors.border)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                GoogleGLogo(modifier = Modifier.size(22.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Google Lens Visual Search",
                                        style = NeoTextStyles.CardTitle.copy(fontSize = 15.sp),
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "Take a photo to identify any phone back, box, or screen. Copy the model name in Lens to auto-search on return.",
                                        style = NeoTextStyles.Body.copy(fontSize = 12.sp),
                                        color = colors.textSecondary
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                NeoActionButton(
                                    text = "Capture with Lens",
                                    leadingIcon = Icons.Default.Search,
                                    onClick = {
                                        onLaunchGoogleLens()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("scanner_launch_lens_button")
                                )
                                NeoSecondaryButton(
                                    text = "Gallery",
                                    leadingIcon = Icons.Default.PhotoLibrary,
                                    onClick = {
                                        galleryPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier.testTag("scanner_lens_gallery_button")
                                )
                            }
                        }
                    }
                }

                // Compact Horizontal Recent Scans Chip Strip (1-tap recall)
                if (detection == null && recentScans.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                tint = Color(0xFFB6C0CF),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "RECENT SCANS",
                                style = NeoTextStyles.MonoSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.6.sp
                                ),
                                color = Color(0xFFB6C0CF)
                            )
                        }
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("scanner_recent_scans_row"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp)
                        ) {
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
                                    border = BorderStroke(1.dp, ScannerGlassBorder)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = displayLabel,
                                            style = NeoTextStyles.MonoSmall.copy(
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 6. Unified Manual Entry Dialog (supports BOTH 15-digit IMEI & Hardware Model Codes)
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
    isActive: Boolean = false,
    activeColor: Color = NeoTheme.colors.accent
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (isActive) activeColor else ScannerGlassBg,
        border = BorderStroke(1.dp, if (isActive) activeColor else ScannerGlassBorder),
        modifier = modifier.size(44.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (isActive) NeoTheme.colors.onAccent else Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Hardware-accelerated Viewfinder HUD drawn via Modifier.drawWithCache + Modifier.graphicsLayer.
 * Zero per-frame Path, Brush, or Rect allocations.
 */
@Composable
private fun SmartScannerViewfinderOverlay(
    activeMode: SmartScannerMode,
    isDetected: Boolean,
    reduceAnimations: Boolean,
    accentColor: Color,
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
                animation = tween(durationMillis = 1900, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "LaserYFraction"
        )
    }

    BoxWithConstraints(modifier = modifier) {
        val frameWidthDp = when (activeMode) {
            SmartScannerMode.IMEI -> (maxWidth * 0.86f).coerceIn(240.dp, 360.dp)
            SmartScannerMode.MODEL_CODE -> (maxWidth * 0.82f).coerceIn(240.dp, 340.dp)
            else -> (maxWidth * 0.84f).coerceIn(240.dp, 350.dp)
        }
        val frameHeightDp = when (activeMode) {
            SmartScannerMode.IMEI -> 150.dp
            SmartScannerMode.MODEL_CODE -> 170.dp
            SmartScannerMode.GOOGLE_LENS -> 250.dp
            SmartScannerMode.AUTO -> 200.dp
        }

        val frameWidthPx = with(density) { frameWidthDp.toPx() }
        val frameHeightPx = with(density) { frameHeightDp.toPx() }

        // Scrim + cutout + corner brackets cached per size/color change
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithCache {
                    val left = (size.width - frameWidthPx) / 2f
                    val top = (size.height - frameHeightPx) * 0.44f
                    val cornerRadiusPx = 18.dp.toPx()
                    val bracketLen = 28.dp.toPx()
                    val strokePx = 3.2.dp.toPx()
                    val stroke = Stroke(width = strokePx, cap = StrokeCap.Round)

                    onDrawBehind {
                        drawRect(color = ScannerScrimColor)
                        drawRoundRect(
                            color = Color.Transparent,
                            topLeft = Offset(left, top),
                            size = Size(frameWidthPx, frameHeightPx),
                            cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
                            blendMode = BlendMode.Clear
                        )
                        // Subtle inner hairline frame
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.22f),
                            topLeft = Offset(left, top),
                            size = Size(frameWidthPx, frameHeightPx),
                            cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
                            style = Stroke(width = 1.dp.toPx())
                        )

                        val right = left + frameWidthPx
                        val bottom = top + frameHeightPx

                        // Top-left bracket
                        drawLine(bracketColor, Offset(left, top + bracketLen), Offset(left, top + cornerRadiusPx * 0.4f), strokePx, StrokeCap.Round)
                        drawLine(bracketColor, Offset(left + cornerRadiusPx * 0.4f, top), Offset(left + bracketLen, top), strokePx, StrokeCap.Round)

                        // Top-right bracket
                        drawLine(bracketColor, Offset(right - bracketLen, top), Offset(right - cornerRadiusPx * 0.4f, top), strokePx, StrokeCap.Round)
                        drawLine(bracketColor, Offset(right, top + cornerRadiusPx * 0.4f), Offset(right, top + bracketLen), strokePx, StrokeCap.Round)

                        // Bottom-left bracket
                        drawLine(bracketColor, Offset(left, bottom - bracketLen), Offset(left, bottom - cornerRadiusPx * 0.4f), strokePx, StrokeCap.Round)
                        drawLine(bracketColor, Offset(left + cornerRadiusPx * 0.4f, bottom), Offset(left + bracketLen, bottom), strokePx, StrokeCap.Round)

                        // Bottom-right bracket
                        drawLine(bracketColor, Offset(right - bracketLen, bottom), Offset(right - cornerRadiusPx * 0.4f, bottom), strokePx, StrokeCap.Round)
                        drawLine(bracketColor, Offset(right, bottom - cornerRadiusPx * 0.4f), Offset(right, bottom - bracketLen), strokePx, StrokeCap.Round)
                    }
                }
        )

        // Smooth laser line animated strictly via graphicsLayer translationY
        if (!isDetected && activeMode != SmartScannerMode.GOOGLE_LENS) {
            val containerHeightPx = with(density) { maxHeight.toPx() }
            val topPx = (containerHeightPx - frameHeightPx) * 0.44f
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .width(frameWidthDp - 24.dp)
                    .height(3.dp)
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
 * Interactive floating Material 3 detection card with Space Mono badge, resolved model name,
 * primary "Search Glass Now" button, and secondary Copy + Scan Next actions.
 */
@Composable
private fun SmartDetectionResultCard(
    detection: SmartScanDetection,
    onSearchNow: (String) -> Unit,
    onCopy: (String) -> Unit,
    onScanNext: () -> Unit
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val cardRadius = uiConfig.cornerRadiusDp.coerceIn(12, 22).dp

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("scanner_detection_card"),
        shape = RoundedCornerShape(cardRadius),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
        shadowElevation = if (colors.isAmoled) 0.dp else 8.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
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
                            color = colors.textSecondary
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
                                color = colors.accent
                            )
                            Text(
                                text = "Resolving smartphone model from IMEI...",
                                style = NeoTextStyles.Body.copy(fontSize = 13.5.sp),
                                color = colors.textPrimary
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
                                color = colors.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Ready to search compatible tempered glass",
                                style = NeoTextStyles.Body.copy(fontSize = 12.sp),
                                color = colors.textSecondary
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "IMEI Captured",
                                style = NeoTextStyles.CardTitle.copy(fontSize = 16.sp),
                                color = colors.textPrimary
                            )
                            Text(
                                text = detection.error ?: "Model lookup unavailable offline. Copy IMEI or try Model Code mode.",
                                style = NeoTextStyles.Body.copy(fontSize = 12.sp),
                                color = colors.textSecondary
                            )
                        }
                    }

                    if (!detection.isLookingUp) {
                        val searchQuery = resolvedTitle.ifBlank { detection.imei }
                        NeoActionButton(
                            text = if (resolvedTitle.isNotBlank()) "Search Glass Now" else "Search with IMEI",
                            leadingIcon = Icons.Default.Search,
                            onClick = { onSearchNow(searchQuery) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("scanner_search_now_button")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            NeoSecondaryButton(
                                text = "Copy",
                                leadingIcon = Icons.Default.ContentCopy,
                                onClick = { onCopy(if (resolvedTitle.isNotBlank()) resolvedTitle else detection.imei) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("scanner_copy_button")
                            )
                            NeoSecondaryButton(
                                text = "Scan Next",
                                leadingIcon = Icons.Default.Refresh,
                                onClick = onScanNext,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("scanner_scan_next_button")
                            )
                        }
                    }
                }

                is SmartScanDetection.ModelCodeResult -> {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = colors.accentContainer,
                        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "HARDWARE CODE: ${detection.detectedCode}",
                            style = NeoTextStyles.MonoSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.onAccentContainer,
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
                            color = colors.textPrimary,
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
                            color = colors.textSecondary
                        )
                    }

                    NeoActionButton(
                        text = "Search Glass Now",
                        leadingIcon = Icons.Default.Search,
                        onClick = { onSearchNow(detection.marketingName) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scanner_search_now_button")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NeoSecondaryButton(
                            text = "Copy",
                            leadingIcon = Icons.Default.ContentCopy,
                            onClick = { onCopy(detection.marketingName) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("scanner_copy_button")
                        )
                        NeoSecondaryButton(
                            text = "Scan Next",
                            leadingIcon = Icons.Default.Refresh,
                            onClick = onScanNext,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("scanner_scan_next_button")
                        )
                    }
                }
            }
        }
    }
}

/**
 * Clean unified Manual Entry dialog supporting BOTH 15-digit Luhn-valid IMEI numbers
 * and smartphone hardware model codes (V2321, SM-A556E, CPH2591, 2312DRA50I, etc.).
 */
@Composable
private fun SmartManualEntryDialog(
    onDismiss: () -> Unit,
    onSubmitImei: (String) -> Unit,
    onSubmitModelCode: (ModelCodeMatch) -> Unit
) {
    val context = LocalContext.current
    val colors = NeoTheme.colors
    var inputText by remember { mutableStateOf("") }
    var liveCodePreview by remember { mutableStateOf<ModelCodeMatch?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val digitsOnly = remember(inputText) { inputText.filter { it.isDigit() } }
    val isPureNumeric = remember(inputText) {
        val trimmed = inputText.trim()
        trimmed.isNotEmpty() && trimmed.all { it.isDigit() || it == ' ' || it == '-' }
    }
    val isValid15Imei = remember(digitsOnly) { digitsOnly.length == 15 && isValidImei(digitsOnly) }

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
                    "Invalid IMEI checksum — please check digits"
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
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = colors.card,
            border = BorderStroke(1.dp, colors.border)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Manual IMEI or Model Code",
                    style = NeoTextStyles.CardTitle.copy(fontSize = 17.sp),
                    color = colors.textPrimary
                )
                Text(
                    text = "Dial *#06# for a 15-digit IMEI, or enter a printed code like V2321, SM-A556E, or CPH2591.",
                    style = NeoTextStyles.Body.copy(fontSize = 12.5.sp),
                    color = colors.textSecondary
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.secondaryCard,
                    border = BorderStroke(
                        1.dp,
                        when {
                            errorMsg != null -> colors.error
                            isValid15Imei || liveCodePreview != null -> AccentEmerald
                            else -> colors.border
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 13.dp)
                    ) {
                        if (inputText.isEmpty()) {
                            Text(
                                text = "e.g. 358240051111110 or V2321",
                                style = NeoTextStyles.MonoSmall.copy(fontSize = 14.sp),
                                color = colors.textSecondary.copy(alpha = 0.7f)
                            )
                        }
                        BasicTextField(
                            value = inputText,
                            onValueChange = { if (it.length <= 24) inputText = it },
                            singleLine = true,
                            textStyle = NeoTextStyles.MonoSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            ),
                            cursorBrush = SolidColor(colors.accent),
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

                // Live status indicator
                when {
                    errorMsg != null -> {
                        Text(
                            text = errorMsg.orEmpty(),
                            style = NeoTextStyles.MonoSmall.copy(fontSize = 11.5.sp),
                            color = colors.error
                        )
                    }
                    isValid15Imei -> {
                        Text(
                            text = "IMEI VALID • LUHN OK (15/15)",
                            style = NeoTextStyles.MonoSmall.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                            color = AccentEmerald
                        )
                    }
                    isPureNumeric -> {
                        Text(
                            text = "IMEI digits: ${digitsOnly.length} / 15",
                            style = NeoTextStyles.MonoSmall.copy(fontSize = 11.5.sp),
                            color = colors.textSecondary
                        )
                    }
                    liveCodePreview != null -> {
                        Text(
                            text = "Matched: ${liveCodePreview!!.marketingName}",
                            style = NeoTextStyles.MonoSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                            color = AccentEmerald
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    NeoSecondaryButton(
                        text = "Cancel",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    )
                    NeoActionButton(
                        text = if (isPureNumeric) "Lookup IMEI" else "Continue",
                        onClick = { submit() },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("scanner_manual_submit_button")
                    )
                }
            }
        }
    }
}
