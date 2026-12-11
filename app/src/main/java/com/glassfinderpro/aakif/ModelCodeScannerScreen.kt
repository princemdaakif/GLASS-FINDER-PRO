package com.glassfinderpro.aakif

import android.Manifest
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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.glassfinderpro.aakif.ui.*
import com.glassfinderpro.aakif.ui.theme.AccentEmerald
import com.glassfinderpro.aakif.ui.theme.NeoTextStyles
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Full-screen live CameraX + ML Kit OCR scanner for printed smartphone hardware model codes
 * (phone back panels, SIM trays, About Phone screens, or retail boxes).
 * Zero extra model download; works 100% offline.
 */
@Composable
fun ModelCodeScannerScreen(
    defaultFlashlight: Boolean = false,
    hapticFeedbackEnabled: Boolean = true,
    onSearchModel: (String) -> Unit,
    showSnackbar: (String) -> Unit,
    onBackClick: () -> Unit
) {
    BackHandler { onBackClick() }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val colors = NeoTheme.colors
    val safeHandler = remember { CoroutineExceptionHandler { _, _ -> } }

    // Pre-warm offline JSON map on Dispatchers.IO immediately when scanner opens
    LaunchedEffect(Unit) {
        launch(Dispatchers.IO + safeHandler) {
            ModelCodeMapper.ensureLoaded(context)
        }
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var isFlashOn by remember { mutableStateOf(defaultFlashlight) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var detectedMatch by remember { mutableStateOf<ModelCodeMatch?>(null) }
    var isAnalyzingPhoto by remember { mutableStateOf(false) }
    var showManualInput by remember { mutableStateOf(false) }
    var manualCodeText by remember { mutableStateOf("") }
    var statusHint by remember { mutableStateOf("Point at phone back, box label, or About Phone code") }

    val isPausedRef = remember { AtomicBoolean(false) }
    val lastOcrTimestamp = remember { AtomicLong(0L) }
    val isFrameProcessing = remember { AtomicBoolean(false) }

    LaunchedEffect(detectedMatch, showManualInput, isAnalyzingPhoto) {
        isPausedRef.set(detectedMatch != null || showManualInput || isAnalyzingPhoto)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) {
            showSnackbar("Camera permission denied. You can still pick a photo or type a code.")
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun onCodeMatched(match: ModelCodeMatch) {
        if (hapticFeedbackEnabled) {
            triggerScanVibration(context)
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        detectedMatch = match
        statusHint = "Matched ${match.detectedCode} → ${match.marketingName}"
    }

    fun resolveManualInput() {
        val raw = manualCodeText.trim()
        if (raw.length < 3) {
            showSnackbar("Enter a hardware model code (e.g. V2321, SM-A556E, CPH2591)")
            return
        }
        scope.launch(safeHandler) {
            val resolved = ModelCodeMapper.resolve(context, raw)
            showManualInput = false
            if (resolved != null) {
                onCodeMatched(resolved)
            } else {
                val norm = ModelCodeMapper.normalizeCode(raw)
                onCodeMatched(
                    ModelCodeMatch(
                        detectedCode = norm,
                        marketingName = norm,
                        isExactMatch = false,
                        isKnownCode = false
                    )
                )
            }
        }
    }

    fun scanGalleryImageUri(uri: Uri) {
        scope.launch(safeHandler) {
            isAnalyzingPhoto = true
            statusHint = "Scanning photo for hardware model code..."
            try {
                val inputImage = withContext(Dispatchers.IO) {
                    InputImage.fromFilePath(context, uri)
                }
                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                recognizer.process(inputImage)
                    .addOnSuccessListener { visionText ->
                        scope.launch(safeHandler) {
                            val match = ModelCodeMapper.extractBestMatchFromOcr(context, visionText.text)
                            isAnalyzingPhoto = false
                            if (match != null) {
                                onCodeMatched(match)
                            } else {
                                statusHint = "No hardware model code found in that image"
                                showSnackbar("No model code detected in photo. Try zooming in or manual entry.")
                            }
                            try { recognizer.close() } catch (_: Exception) {}
                        }
                    }
                    .addOnFailureListener {
                        isAnalyzingPhoto = false
                        statusHint = "Could not read text from selected photo"
                        showSnackbar("OCR failed on selected image.")
                        try { recognizer.close() } catch (_: Exception) {}
                    }
            } catch (_: Exception) {
                isAnalyzingPhoto = false
                showSnackbar("Could not open selected image.")
            }
        }
    }

    // Zero-permission Android Photo Picker for gallery / screenshot OCR
    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scanGalleryImageUri(uri)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0D14))
            .testTag("model_code_scanner_screen")
    ) {
        // 1. Live CameraX Preview or Permission Fallback
        if (hasCameraPermission) {
            ModelCodeCameraPreview(
                lifecycleOwner = lifecycleOwner,
                isFlashOn = isFlashOn,
                isPausedRef = isPausedRef,
                lastOcrTimestamp = lastOcrTimestamp,
                isFrameProcessing = isFrameProcessing,
                onCameraReady = { cam ->
                    cameraRef = cam
                    try {
                        cam.cameraControl.enableTorch(isFlashOn)
                    } catch (_: Exception) {}
                },
                onOcrTextCaptured = { text ->
                    scope.launch(Dispatchers.Default + safeHandler) {
                        val match = ModelCodeMapper.extractBestMatchFromOcr(context, text)
                        if (match != null && !isPausedRef.get()) {
                            withContext(Dispatchers.Main) {
                                if (detectedMatch == null) {
                                    onCodeMatched(match)
                                }
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Crisp horizontal focus viewfinder overlay
            ModelCodeViewfinderOverlay(
                accentColor = colors.accent,
                isMatched = detectedMatch != null,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Permission not granted: clean fallback state
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                NeoLeadingIconSquare(
                    icon = Icons.Default.CenterFocusStrong,
                    contentDescription = "Model Code OCR",
                    size = 64.dp,
                    iconSize = 32.dp,
                    tintColor = colors.accentContainer,
                    iconColor = colors.onAccentContainer
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Camera Access Needed",
                    style = NeoTextStyles.ScreenTitle,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Allow camera access to scan printed model codes live, or pick an About Phone screenshot from your gallery.",
                    style = NeoTextStyles.Subtitle,
                    color = Color.White.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(18.dp))
                NeoPrimaryButton(
                    text = "Grant Camera Permission",
                    onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                    modifier = Modifier.testTag("grant_ocr_camera_button")
                )
            }
        }

        // 2. Top Bar Overlay (Status Bar Safe)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            NeoIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                onClick = onBackClick,
                size = 44.dp,
                backgroundColor = Color(0xCC111622),
                iconTint = Color.White,
                cornerRadius = 13.dp,
                modifier = Modifier.testTag("model_ocr_back_button")
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Model Code OCR",
                    style = NeoTextStyles.ScreenTitle.copy(fontSize = 18.sp),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "0 MB • Offline ML Kit",
                    style = NeoTextStyles.MonoSmall.copy(fontSize = 11.sp),
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1
                )
            }

            if (hasCameraPermission) {
                NeoIconButton(
                    icon = if (isFlashOn) Icons.Default.FlashOn else Icons.Default.FlashOff,
                    contentDescription = if (isFlashOn) "Turn off flashlight" else "Turn on flashlight",
                    onClick = {
                        isFlashOn = !isFlashOn
                        try {
                            cameraRef?.cameraControl?.enableTorch(isFlashOn)
                        } catch (_: Exception) {}
                    },
                    size = 44.dp,
                    backgroundColor = if (isFlashOn) colors.accent else Color(0xCC111622),
                    iconTint = if (isFlashOn) colors.onAccent else Color.White,
                    cornerRadius = 13.dp,
                    modifier = Modifier.testTag("model_ocr_flash_button")
                )
            }
        }

        // 3. Loading Overlay when analyzing a picked gallery photo
        if (isAnalyzingPhoto) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = colors.accent
                        )
                        Text(
                            text = "Reading model code...",
                            style = NeoTextStyles.RowTitle,
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }

        // 4. Bottom Controls / Manual Entry / Match Confirmation Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Live hint pill
            if (detectedMatch == null && !showManualInput) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xCC111622),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text(
                        text = statusHint,
                        style = NeoTextStyles.Subtitle.copy(fontSize = 12.sp),
                        color = Color.White.copy(alpha = 0.92f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }

                // Quick action row: Gallery Photo OCR + Manual Code Entry
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    NeoSecondaryButton(
                        text = "Gallery Photo",
                        leadingIcon = Icons.Default.PhotoLibrary,
                        backgroundColor = colors.card,
                        textColor = colors.textPrimary,
                        onClick = {
                            galleryPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("model_ocr_gallery_button")
                    )
                    NeoPrimaryButton(
                        text = "Type Code",
                        leadingIcon = Icons.Default.Keyboard,
                        onClick = { showManualInput = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("model_ocr_manual_button")
                    )
                }
            }

            // Quick Manual Code Input Bar
            AnimatedVisibility(
                visible = showManualInput && detectedMatch == null,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 }
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.border),
                    shadowElevation = 6.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Enter Hardware Code",
                                style = NeoTextStyles.CardTitle.copy(fontSize = 16.sp),
                                color = colors.textPrimary
                            )
                            Text(
                                text = "e.g. V2321, SM-A556E",
                                style = NeoTextStyles.MonoSmall,
                                color = colors.textSecondary
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.secondaryCard)
                                .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            if (manualCodeText.isEmpty()) {
                                Text(
                                    text = "Type code (V2321, CPH2591, 2312DRA50I...)",
                                    style = NeoTextStyles.Body,
                                    color = colors.textSecondary
                                )
                            }
                            BasicTextField(
                                value = manualCodeText,
                                onValueChange = { manualCodeText = it.uppercase() },
                                singleLine = true,
                                textStyle = NeoTextStyles.MonoSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = colors.textPrimary
                                ),
                                cursorBrush = SolidColor(colors.accent),
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Characters,
                                    imeAction = ImeAction.Search
                                ),
                                keyboardActions = KeyboardActions(
                                    onSearch = { resolveManualInput() }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("manual_model_code_input")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            NeoSecondaryButton(
                                text = "Cancel",
                                onClick = { showManualInput = false },
                                backgroundColor = colors.secondaryCard,
                                modifier = Modifier.weight(1f)
                            )
                            NeoPrimaryButton(
                                text = "Resolve Code",
                                leadingIcon = Icons.Default.Search,
                                onClick = { resolveManualInput() },
                                modifier = Modifier
                                    .weight(1.4f)
                                    .testTag("resolve_manual_code_button")
                            )
                        }
                    }
                }
            }

            // Detected Model Code Confirmation Card
            AnimatedVisibility(
                visible = detectedMatch != null,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 }
            ) {
                detectedMatch?.let { match ->
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = colors.card,
                        border = BorderStroke(1.dp, colors.border),
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("model_ocr_result_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Code detected",
                                        tint = AccentEmerald,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = when {
                                            match.isExactMatch -> "EXACT CODE MATCH"
                                            match.isKnownCode -> "REGIONAL VARIANT"
                                            else -> "RAW MODEL CODE"
                                        },
                                        style = NeoTextStyles.MonoSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            letterSpacing = 0.5.sp
                                        ),
                                        color = if (match.isKnownCode) AccentEmerald else colors.accent
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = colors.accentContainer
                                ) {
                                    Text(
                                        text = match.detectedCode,
                                        style = NeoTextStyles.MonoSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        ),
                                        color = colors.onAccentContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = match.marketingName,
                                    style = NeoTextStyles.ScreenTitle.copy(fontSize = 21.sp),
                                    color = colors.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (match.isKnownCode) {
                                        "Resolved offline from Glass Finder hardware directory"
                                    } else {
                                        "Not in local table — will search hardware code directly"
                                    },
                                    style = NeoTextStyles.Subtitle.copy(fontSize = 12.sp),
                                    color = colors.textSecondary
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                NeoSecondaryButton(
                                    text = "Scan Again",
                                    leadingIcon = Icons.Default.Refresh,
                                    backgroundColor = colors.secondaryCard,
                                    onClick = {
                                        detectedMatch = null
                                        statusHint = "Point at phone back, box label, or About Phone code"
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("model_ocr_scan_again_button")
                                )
                                NeoPrimaryButton(
                                    text = "Search Glass Now",
                                    leadingIcon = Icons.Default.Search,
                                    onClick = { onSearchModel(match.marketingName) },
                                    modifier = Modifier
                                        .weight(1.45f)
                                        .testTag("model_ocr_search_now_button")
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelCodeCameraPreview(
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    isFlashOn: Boolean,
    isPausedRef: AtomicBoolean,
    lastOcrTimestamp: AtomicLong,
    isFrameProcessing: AtomicBoolean,
    onCameraReady: (Camera) -> Unit,
    onOcrTextCaptured: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val textRecognizer = remember {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    var boundCamera by remember { mutableStateOf<Camera?>(null) }

    LaunchedEffect(isFlashOn, boundCamera) {
        try {
            boundCamera?.cameraControl?.enableTorch(isFlashOn)
        } catch (_: Exception) {}
    }

    DisposableEffect(Unit) {
        onDispose {
            try { textRecognizer.close() } catch (_: Exception) {}
            try { cameraExecutor.shutdown() } catch (_: Exception) {}
        }
    }

    AndroidView(
        factory = { ctx ->
            val previewView = PreviewView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }

            // Tap-to-focus support
            previewView.setOnTouchListener { view, event ->
                if (event.action == MotionEvent.ACTION_UP) {
                    val cam = boundCamera
                    if (cam != null) {
                        try {
                            val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                            val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
                                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                .build()
                            cam.cameraControl.startFocusAndMetering(action)
                        } catch (_: Exception) {}
                    }
                    view.performClick()
                }
                true
            }

            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
            cameraProviderFuture.addListener({
                try {
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }

                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()

                    analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                        val now = System.currentTimeMillis()
                        if (isPausedRef.get() ||
                            now - lastOcrTimestamp.get() < 350L ||
                            !isFrameProcessing.compareAndSet(false, true)
                        ) {
                            imageProxy.close()
                            return@setAnalyzer
                        }

                        @androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
                        val mediaImage = imageProxy.image
                        if (mediaImage == null) {
                            isFrameProcessing.set(false)
                            imageProxy.close()
                            return@setAnalyzer
                        }

                        lastOcrTimestamp.set(now)
                        val inputImage = InputImage.fromMediaImage(
                            mediaImage,
                            imageProxy.imageInfo.rotationDegrees
                        )
                        textRecognizer.process(inputImage)
                            .addOnSuccessListener { visionText ->
                                val raw = visionText.text
                                if (raw.isNotBlank()) {
                                    onOcrTextCaptured(raw)
                                }
                            }
                            .addOnCompleteListener {
                                isFrameProcessing.set(false)
                                imageProxy.close()
                            }
                    }

                    cameraProvider.unbindAll()
                    val camera = cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis
                    )
                    boundCamera = camera
                    onCameraReady(camera)
                } catch (_: Exception) {}
            }, ContextCompat.getMainExecutor(ctx))

            previewView
        },
        modifier = modifier
    )
}

@Composable
private fun ModelCodeViewfinderOverlay(
    accentColor: Color,
    isMatched: Boolean,
    modifier: Modifier = Modifier
) {
    val frameColor = if (isMatched) AccentEmerald else accentColor

    Canvas(
        modifier = modifier.graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
        }
    ) {
        val boxW = (size.width * 0.84f).coerceAtMost(900f)
        val boxH = (boxW * 0.36f).coerceIn(180f, 340f)
        val left = (size.width - boxW) / 2f
        val top = (size.height - boxH) * 0.42f
        val cornerPx = 20.dp.toPx()

        // Dimmed surround
        drawRect(color = Color.Black.copy(alpha = 0.54f))

        // Clear horizontal focus cutout
        drawRoundRect(
            color = Color.Transparent,
            topLeft = Offset(left, top),
            size = Size(boxW, boxH),
            cornerRadius = CornerRadius(cornerPx, cornerPx),
            blendMode = BlendMode.Clear
        )

        // Subtle outer border
        drawRoundRect(
            color = frameColor.copy(alpha = 0.85f),
            topLeft = Offset(left, top),
            size = Size(boxW, boxH),
            cornerRadius = CornerRadius(cornerPx, cornerPx),
            style = Stroke(width = 2.dp.toPx())
        )

        // Center alignment reticle line
        drawLine(
            color = frameColor.copy(alpha = 0.45f),
            start = Offset(left + 20.dp.toPx(), top + boxH / 2f),
            end = Offset(left + boxW - 20.dp.toPx(), top + boxH / 2f),
            strokeWidth = 1.5.dp.toPx()
        )
    }
}
