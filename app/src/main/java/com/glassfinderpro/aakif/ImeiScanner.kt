package com.glassfinderpro.aakif

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.glassfinderpro.aakif.ui.*
import com.glassfinderpro.aakif.ui.theme.*
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Validates 15-digit IMEI with standard Luhn mod-10 algorithm.
 */
fun isValidImei(imei: String): Boolean {
    val clean = imei.trim().filter { it.isDigit() }
    if (clean.length != 15) return false
    var sum = 0
    for (i in clean.indices) {
        val digit = clean[i] - '0'
        if (i % 2 == 1) {
            val doubled = digit * 2
            sum += if (doubled >= 10) (doubled - 9) else doubled
        } else {
            sum += digit
        }
    }
    return sum % 10 == 0
}

data class PhonecheckResult(
    val imei: String,
    val make: String?,
    val model: String?,
    val error: String? = null
)

private val IMEI_SCAN_DIGITS_REGEX = Regex("""\d+""")
private val IMEI_SCAN_15_REGEX = Regex("""\b\d{15}\b""")

/**
 * Fetches phone make & model from Phonecheck API using the shared lazy OkHttpClient.
 */
suspend fun fetchPhonecheckReport(imei: String): PhonecheckResult = withContext(Dispatchers.IO) {
    val client = NetworkHelper.sharedClient()
    try {
        val json = JSONObject().apply { put("imei", imei) }.toString()
        val mediaType = "application/json; charset=utf-8".toMediaType()
        val body = json.toRequestBody(mediaType)
        val request = Request.Builder()
            .url("https://api.phonecheck.com/v2/report/intent")
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "application/json")
            .post(body)
            .build()

        client.newCall(request).execute().use { response ->
            val respBody = response.body?.string() ?: ""
            if (response.isSuccessful && respBody.isNotBlank()) {
                val jsonObj = JSONObject(respBody)
                val make = if (jsonObj.has("make") && !jsonObj.isNull("make")) jsonObj.getString("make") else null
                val model = if (jsonObj.has("model") && !jsonObj.isNull("model")) jsonObj.getString("model") else null
                PhonecheckResult(
                    imei = imei,
                    make = make,
                    model = model,
                    error = if (make.isNullOrBlank() && model.isNullOrBlank()) "No model information found in database" else null
                )
            } else {
                PhonecheckResult(
                    imei = imei,
                    make = null,
                    model = null,
                    error = "Phonecheck responded with status ${response.code}"
                )
            }
        }
    } catch (e: Exception) {
        PhonecheckResult(
            imei = imei,
            make = null,
            model = null,
            error = e.localizedMessage ?: "Network connection failed"
        )
    }
}

/**
 * Trigger vibration feedback.
 */
fun triggerScanVibration(context: Context) {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vibratorManager?.defaultVibrator?.vibrate(
                VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        } else {
            @Suppress("DEPRECATION")
            val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            @Suppress("DEPRECATION")
            vibrator?.vibrate(120)
        }
    } catch (_: Exception) {}
}

/**
 * Multi-colored Google "G" logo drawn via Compose Canvas.
 */
@Composable
fun GoogleGLogo(modifier: Modifier = Modifier.size(18.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeW = w * 0.22f
        val radius = (w - strokeW) / 2f
        val center = Offset(w / 2f, h / 2f)

        val arcRect = androidx.compose.ui.geometry.Rect(
            center.x - radius, center.y - radius,
            center.x + radius, center.y + radius
        )

        drawArc(
            color = Color(0xFFEA4335),
            startAngle = 215f,
            sweepAngle = 105f,
            useCenter = false,
            topLeft = arcRect.topLeft,
            size = arcRect.size,
            style = Stroke(width = strokeW, cap = StrokeCap.Butt)
        )
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 125f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = arcRect.topLeft,
            size = arcRect.size,
            style = Stroke(width = strokeW, cap = StrokeCap.Butt)
        )
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 35f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = arcRect.topLeft,
            size = arcRect.size,
            style = Stroke(width = strokeW, cap = StrokeCap.Butt)
        )
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = -45f,
            sweepAngle = 80f,
            useCenter = false,
            topLeft = arcRect.topLeft,
            size = arcRect.size,
            style = Stroke(width = strokeW, cap = StrokeCap.Butt)
        )
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(center.x - strokeW * 0.1f, center.y),
            end = Offset(center.x + radius + strokeW / 2f, center.y),
            strokeWidth = strokeW,
            cap = StrokeCap.Square
        )
    }
}

/**
 * Barcode graphic icon with stylized vertical lines.
 */
@Composable
fun BarcodeGraphicIcon(
    color: Color = NeoTheme.colors.accent,
    modifier: Modifier = Modifier.size(36.dp, 26.dp)
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val bars = listOf(
            0.05f to 0.08f,
            0.18f to 0.14f,
            0.37f to 0.06f,
            0.48f to 0.16f,
            0.70f to 0.10f,
            0.86f to 0.09f
        )
        for ((startFraction, widthFraction) in bars) {
            drawRoundRect(
                color = color,
                topLeft = Offset(startFraction * w, 0f),
                size = Size(widthFraction * w, h),
                cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
            )
        }
    }
}

/**
 * Neo-Brutalist Camera IMEI Scanner & Google Lens launcher dialog.
 */
@Composable
fun ImeiCameraScanner(
    initialTorchOn: Boolean,
    vibrateOnScan: Boolean,
    onValidImeiScanned: (String) -> Unit,
    onDismiss: () -> Unit,
    onOpenManualEntry: () -> Unit,
    onGoogleScanClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val colors = NeoTheme.colors

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDeniedMessage by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) {
            permissionDeniedMessage = true
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var isFrontCamera by remember { mutableStateOf(false) }
    var isTorchEnabled by remember { mutableStateOf(initialTorchOn) }
    var cameraControlRef by remember { mutableStateOf<CameraControl?>(null) }
    var invalidImeiError by remember { mutableStateOf<String?>(null) }
    var isProcessingImei by remember { mutableStateOf(false) }
    var isSuccessState by remember { mutableStateOf(false) }
    var detectedDigitsCount by remember { mutableStateOf(0) }
    var viewfinderRect by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }

    val shakeOffsetX = remember { Animatable(0f) }
    val clipboardManager = LocalClipboardManager.current
    val barcodeScanner = remember { BarcodeScanning.getClient() }
    val textRecognizer = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }

    LaunchedEffect(invalidImeiError) {
        if (invalidImeiError != null) {
            shakeOffsetX.animateTo(-16f, tween(50))
            shakeOffsetX.animateTo(16f, tween(50))
            shakeOffsetX.animateTo(-10f, tween(50))
            shakeOffsetX.animateTo(10f, tween(50))
            shakeOffsetX.animateTo(0f, tween(50))
            delay(2500)
            invalidImeiError = null
        }
    }

    var cameraProviderRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            try {
                cameraProviderRef?.unbindAll()
                barcodeScanner.close()
                textRecognizer.close()
                cameraExecutor.shutdown()
            } catch (_: Exception) {}
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(NeoDarkBackground)
        ) {
            if (hasCameraPermission) {
                // 1. CameraX Preview & ImageAnalysis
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
                                        if (isProcessingImei) {
                                            imageProxy.close()
                                            return@setAnalyzer
                                        }

                                        val mediaImage = imageProxy.image
                                        if (mediaImage != null) {
                                            val inputImage = InputImage.fromMediaImage(
                                                mediaImage,
                                                imageProxy.imageInfo.rotationDegrees
                                            )

                                            barcodeScanner.process(inputImage)
                                                .addOnSuccessListener { barcodes ->
                                                    var candidateFound = false
                                                    for (barcode in barcodes) {
                                                        val raw = barcode.rawValue ?: continue
                                                        val digitMatch = IMEI_SCAN_DIGITS_REGEX.findAll(raw).map { it.value }.maxByOrNull { it.length }
                                                        if (digitMatch != null) {
                                                            scope.launch(Dispatchers.Main) {
                                                                detectedDigitsCount = digitMatch.length.coerceAtMost(15)
                                                            }
                                                        }
                                                        val match = IMEI_SCAN_15_REGEX.find(raw)
                                                        if (match != null) {
                                                            val imeiCandidate = match.value
                                                            candidateFound = true
                                                            if (isValidImei(imeiCandidate)) {
                                                                if (!isProcessingImei) {
                                                                    isProcessingImei = true
                                                                    isSuccessState = true
                                                                    scope.launch(Dispatchers.Main) {
                                                                        detectedDigitsCount = 15
                                                                        if (vibrateOnScan) triggerScanVibration(ctx)
                                                                        delay(400)
                                                                        onValidImeiScanned(imeiCandidate)
                                                                    }
                                                                }
                                                                return@addOnSuccessListener
                                                            } else {
                                                                scope.launch(Dispatchers.Main) {
                                                                    invalidImeiError = "Invalid IMEI, try again"
                                                                }
                                                            }
                                                        }
                                                    }

                                                    if (!candidateFound && !isProcessingImei) {
                                                        textRecognizer.process(inputImage)
                                                            .addOnSuccessListener { visionText ->
                                                                for (block in visionText.textBlocks) {
                                                                    val digitMatch = IMEI_SCAN_DIGITS_REGEX.findAll(block.text).map { it.value }.maxByOrNull { it.length }
                                                                    if (digitMatch != null) {
                                                                        scope.launch(Dispatchers.Main) {
                                                                            detectedDigitsCount = digitMatch.length.coerceAtMost(15)
                                                                        }
                                                                    }
                                                                    val match = IMEI_SCAN_15_REGEX.find(block.text)
                                                                    if (match != null) {
                                                                        val imeiCandidate = match.value
                                                                        if (isValidImei(imeiCandidate)) {
                                                                            if (!isProcessingImei) {
                                                                                isProcessingImei = true
                                                                                isSuccessState = true
                                                                                scope.launch(Dispatchers.Main) {
                                                                                    detectedDigitsCount = 15
                                                                                    if (vibrateOnScan) triggerScanVibration(ctx)
                                                                                    delay(400)
                                                                                    onValidImeiScanned(imeiCandidate)
                                                                                }
                                                                            }
                                                                            return@addOnSuccessListener
                                                                        } else {
                                                                            scope.launch(Dispatchers.Main) {
                                                                                invalidImeiError = "Invalid IMEI, try again"
                                                                            }
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                            .addOnCompleteListener {
                                                                imageProxy.close()
                                                            }
                                                    } else {
                                                        imageProxy.close()
                                                    }
                                                }
                                                .addOnFailureListener {
                                                    imageProxy.close()
                                                }
                                        } else {
                                            imageProxy.close()
                                        }
                                    }

                                    val preferredSelector = if (isFrontCamera) {
                                        CameraSelector.DEFAULT_FRONT_CAMERA
                                    } else {
                                        CameraSelector.DEFAULT_BACK_CAMERA
                                    }
                                    val cameraSelector = when {
                                        cameraProvider.hasCamera(preferredSelector) -> preferredSelector
                                        cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                                        cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                                        else -> preferredSelector
                                    }

                                    cameraProvider.unbindAll()
                                    val camera = cameraProvider.bindToLifecycle(
                                        lifecycleOwner,
                                        cameraSelector,
                                        preview,
                                        imageAnalysis
                                    )
                                    cameraControlRef = camera.cameraControl
                                    if (!isFrontCamera) {
                                        camera.cameraControl.enableTorch(isTorchEnabled)
                                    }
                                } catch (_: Exception) {}
                            }, ContextCompat.getMainExecutor(ctx))

                            previewView
                        }
                    )
                }

                // 2. Flat Dark Dim Scrim outside Viewfinder (NO gradients)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val rect = viewfinderRect
                    val dimColor = NeoDarkBackground.copy(alpha = 0.88f)

                    if (rect != null) {
                        if (rect.top > 0f) {
                            drawRect(dimColor, Offset(0f, 0f), Size(size.width, rect.top))
                        }
                        if (size.height > rect.bottom) {
                            drawRect(dimColor, Offset(0f, rect.bottom), Size(size.width, size.height - rect.bottom))
                        }
                        if (rect.left > 0f) {
                            drawRect(dimColor, Offset(0f, rect.top), Size(rect.left, rect.height))
                        }
                        if (size.width > rect.right) {
                            drawRect(dimColor, Offset(rect.right, rect.top), Size(size.width - rect.right, rect.height))
                        }
                    } else {
                        drawRect(dimColor)
                    }
                }

                // Solid scan bar animation
                val infiniteTransition = rememberInfiniteTransition(label = "LaserTransition")
                val scanLineY by infiniteTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(1600, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "LaserY"
                )

                // 3. Main Neo-Brutalist Overlay Controls
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = NeoDimens.ScreenPadding, vertical = 10.dp)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // TOP BAR: [Close] [IMEI | Google Switcher] [Flashlight]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        NeoIconButton(
                            icon = Icons.Default.Close,
                            contentDescription = "Close scanner",
                            onClick = onDismiss,
                            size = 42.dp,
                            backgroundColor = NeoDarkCard,
                            iconTint = NeoDarkTextPrimary
                        )

                        // Flat Neo-Brutalist Mode Switcher
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(NeoDarkCard)
                                .border(NeoDimens.BorderWidth, NeoDarkBorder, RoundedCornerShape(16.dp))
                                .padding(4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colors.accent)
                                        .border(2.dp, NeoInkDark, RoundedCornerShape(12.dp))
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CropFree,
                                            contentDescription = null,
                                            tint = NeoInkDark,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "IMEI",
                                            style = NeoTextStyles.MonoSmall,
                                            color = NeoInkDark
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onGoogleScanClick()
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    GoogleGLogo(modifier = Modifier.size(14.dp))
                                    Text(
                                        text = "LENS",
                                        style = NeoTextStyles.MonoSmall,
                                        color = NeoDarkTextPrimary
                                    )
                                }
                            }
                        }

                        NeoIconButton(
                            icon = if (isTorchEnabled && !isFrontCamera) Icons.Default.FlashOn else Icons.Default.FlashOff,
                            contentDescription = "Toggle flashlight",
                            enabled = !isFrontCamera,
                            onClick = {
                                if (!isFrontCamera) {
                                    isTorchEnabled = !isTorchEnabled
                                    cameraControlRef?.enableTorch(isTorchEnabled)
                                }
                            },
                            size = 42.dp,
                            backgroundColor = if (isTorchEnabled && !isFrontCamera) AccentAmber else NeoDarkCard,
                            iconTint = if (isTorchEnabled && !isFrontCamera) NeoInkDark else NeoDarkTextPrimary
                        )
                    }

                    // CENTER VIEWFINDER & CAMERA TILES
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer { translationX = shakeOffsetX.value },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AnimatedVisibility(
                            visible = invalidImeiError != null,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            NeoStickerLabel(
                                text = invalidImeiError ?: "INVALID IMEI",
                                rotationDegrees = -2f,
                                backgroundColor = NeoError,
                                textColor = NeoInkDark,
                                borderColor = NeoDarkBorder,
                                icon = Icons.Default.Warning
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.95f)
                                .widthIn(max = 340.dp)
                                .height(236.dp)
                                .onGloballyPositioned { coordinates ->
                                    viewfinderRect = coordinates.boundsInRoot()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val bracketColor = when {
                                    isSuccessState -> AccentGreen
                                    invalidImeiError != null -> NeoError
                                    else -> colors.accent
                                }
                                val strokeW = 4.dp.toPx()
                                val cr = 20.dp.toPx()
                                val bracketLen = 36.dp.toPx()
                                val w = size.width
                                val h = size.height

                                drawRoundRect(
                                    color = NeoDarkBorder.copy(alpha = 0.45f),
                                    size = size,
                                    cornerRadius = CornerRadius(cr, cr),
                                    style = Stroke(width = 2.dp.toPx())
                                )

                                // Top-Left
                                val pathTL = Path().apply {
                                    moveTo(0f, bracketLen)
                                    lineTo(0f, cr)
                                    arcTo(androidx.compose.ui.geometry.Rect(0f, 0f, cr * 2, cr * 2), 180f, 90f, false)
                                    lineTo(bracketLen, 0f)
                                }
                                drawPath(pathTL, bracketColor, style = Stroke(width = strokeW, cap = StrokeCap.Round))

                                // Top-Right
                                val pathTR = Path().apply {
                                    moveTo(w - bracketLen, 0f)
                                    lineTo(w - cr, 0f)
                                    arcTo(androidx.compose.ui.geometry.Rect(w - cr * 2, 0f, w, cr * 2), 270f, 90f, false)
                                    lineTo(w, bracketLen)
                                }
                                drawPath(pathTR, bracketColor, style = Stroke(width = strokeW, cap = StrokeCap.Round))

                                // Bottom-Left
                                val pathBL = Path().apply {
                                    moveTo(0f, h - bracketLen)
                                    lineTo(0f, h - cr)
                                    arcTo(androidx.compose.ui.geometry.Rect(0f, h - cr * 2, cr * 2, h), 90f, 90f, false)
                                    lineTo(bracketLen, h)
                                }
                                drawPath(pathBL, bracketColor, style = Stroke(width = strokeW, cap = StrokeCap.Round))

                                // Bottom-Right
                                val pathBR = Path().apply {
                                    moveTo(w, h - bracketLen)
                                    lineTo(w, h - cr)
                                    arcTo(androidx.compose.ui.geometry.Rect(w - cr * 2, h - cr * 2, w, h), 0f, 90f, false)
                                    lineTo(w - bracketLen, h)
                                }
                                drawPath(pathBR, bracketColor, style = Stroke(width = strokeW, cap = StrokeCap.Round))

                                // Flat solid laser line (NO gradient)
                                if (!isSuccessState) {
                                    val laserY = 18.dp.toPx() + (h - 36.dp.toPx()) * scanLineY
                                    drawLine(
                                        color = bracketColor,
                                        start = Offset(14.dp.toPx(), laserY),
                                        end = Offset(w - 14.dp.toPx(), laserY),
                                        strokeWidth = 3.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                BarcodeGraphicIcon(
                                    color = colors.accent,
                                    modifier = Modifier.size(34.dp, 22.dp)
                                )
                                Text(
                                    text = "SCAN IMEI",
                                    style = NeoTextStyles.CardTitle,
                                    color = NeoDarkTextPrimary
                                )
                            }

                            // Bottom viewfinder pill badge
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 14.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(NeoDarkCard)
                                    .border(2.dp, NeoDarkBorder, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = if (detectedDigitsCount == 15) "15 DIGITS FOUND"
                                           else if (detectedDigitsCount > 0) "$detectedDigitsCount / 15 DIGITS"
                                           else "ALIGN BARCODE IN FRAME",
                                    style = NeoTextStyles.MonoSmall,
                                    color = NeoDarkTextPrimary
                                )
                            }

                            if (isSuccessState) {
                                Box(
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(AccentGreen)
                                        .border(NeoDimens.BorderWidth, NeoInkDark, RoundedCornerShape(18.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Valid IMEI",
                                        tint = NeoInkDark,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                        }

                        // Segmented digit scan progress
                        NeoProgressSegments(
                            totalSegments = 5,
                            filledSegments = if (isSuccessState) 5 else (detectedDigitsCount / 3).coerceIn(0, 5),
                            segmentHeight = 10.dp,
                            modifier = Modifier
                                .fillMaxWidth(0.95f)
                                .widthIn(max = 340.dp)
                        )

                        // Rear / Front Camera Neo-Brutalist Tiles
                        Row(
                            modifier = Modifier
                                .fillMaxWidth(0.95f)
                                .widthIn(max = 340.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ScannerCameraTile(
                                label = "REAR CAM",
                                icon = Icons.Default.PhotoCamera,
                                selected = !isFrontCamera,
                                onClick = {
                                    if (isFrontCamera) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        isFrontCamera = false
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                            ScannerCameraTile(
                                label = "FRONT CAM",
                                icon = Icons.Default.CameraFront,
                                selected = isFrontCamera,
                                onClick = {
                                    if (!isFrontCamera) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        isFrontCamera = true
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // BOTTOM CONTROLS
                    Column(
                        modifier = Modifier
                            .fillMaxWidth(0.95f)
                            .widthIn(max = 340.dp)
                            .padding(top = 12.dp, bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        NeoCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 18.dp,
                            backgroundColor = NeoDarkCard,
                            borderColor = NeoDarkBorder,
                            shadowColor = NeoDarkShadow,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    NeoLeadingIconSquare(
                                        icon = Icons.Default.Dialpad,
                                        size = 34.dp,
                                        iconSize = 16.dp,
                                        tintColor = AccentAmber,
                                        iconColor = NeoInkDark
                                    )
                                    Text(
                                        text = "Dial *#06# to view IMEI",
                                        style = NeoTextStyles.Body.copy(fontSize = 12.5.sp),
                                        color = NeoDarkTextPrimary
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(AccentAmber)
                                        .border(2.dp, NeoInkDark, RoundedCornerShape(10.dp))
                                        .clickable {
                                            clipboardManager.setText(AnnotatedString("*#06#"))
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            android.widget.Toast.makeText(context, "Copied *#06#", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "COPY",
                                        style = NeoTextStyles.MonoSmall,
                                        color = NeoInkDark
                                    )
                                }
                            }
                        }

                        NeoPrimaryButton(
                            text = "Enter IMEI Manually",
                            leadingIcon = Icons.Default.Keyboard,
                            showChevron = true,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenManualEntry()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("manual_imei_entry_button")
                        )
                    }
                }
            } else {
                // Permission Denied View in Neo-Brutalism
                NeoGrainBackground {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(NeoDimens.ScreenPadding),
                        contentAlignment = Alignment.Center
                    ) {
                        NeoCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = NeoDimens.CardRadius,
                            contentPadding = PaddingValues(24.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                NeoStickerLabel(
                                    text = "PERMISSION",
                                    rotationDegrees = -2f,
                                    backgroundColor = colors.accent,
                                    textColor = colors.onAccent
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                NeoLeadingIconSquare(
                                    icon = Icons.Default.VideocamOff,
                                    size = 64.dp,
                                    iconSize = 32.dp,
                                    tintColor = colors.secondaryCard,
                                    iconColor = colors.textPrimary
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = "Camera Permission Required",
                                    style = NeoTextStyles.CardTitle,
                                    color = colors.textPrimary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Glass Finder needs camera access to scan phone IMEI barcodes. You can grant access or enter the IMEI manually.",
                                    style = NeoTextStyles.Body,
                                    color = colors.textSecondary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(20.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    NeoSecondaryButton(
                                        text = "Cancel",
                                        onClick = onDismiss,
                                        backgroundColor = colors.secondaryCard,
                                        modifier = Modifier.weight(1f)
                                    )
                                    NeoPrimaryButton(
                                        text = "Grant",
                                        onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                NeoSecondaryButton(
                                    text = "Enter IMEI Manually",
                                    leadingIcon = Icons.Default.Keyboard,
                                    onClick = onOpenManualEntry,
                                    modifier = Modifier.fillMaxWidth()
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
private fun ScannerCameraTile(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val shape = RoundedCornerShape(16.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val showShadow = !selected && !isPressed

    val bg = if (selected) NeoDarkSelectedChipBg else NeoDarkCard
    val fg = if (selected) NeoDarkSelectedChipText else NeoDarkTextPrimary

    Box(
        modifier = modifier
            .padding(end = NeoDimens.ShadowOffsetX, bottom = NeoDimens.ShadowOffsetY)
            .neoHardShadow(
                cornerRadius = 16.dp,
                shadowColor = NeoDarkShadow,
                visible = showShadow
            )
            .graphicsLayer {
                if (isPressed) {
                    translationX = NeoDimens.ShadowOffsetX.toPx()
                    translationY = NeoDimens.ShadowOffsetY.toPx()
                }
            }
            .clip(shape)
            .background(bg)
            .border(NeoDimens.BorderWidth, NeoDarkBorder, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 12.dp, horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) colors.accent else fg,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = NeoTextStyles.MonoSmall,
                color = fg
            )
        }
    }
}

/**
 * Theme-aware Material 3 Dialog for typing a 15-digit IMEI manually with live Luhn validation.
 */
@Composable
fun ManualImeiInputDialog(
    onDismiss: () -> Unit,
    onSubmitImei: (String) -> Unit
) {
    var imeiInput by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val isLuhnValid = remember(imeiInput) { imeiInput.length == 15 && isValidImei(imeiInput) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = scheme.surfaceContainerHigh,
            border = androidx.compose.foundation.BorderStroke(1.dp, scheme.outlineVariant),
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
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
                                imageVector = Icons.Default.Dialpad,
                                contentDescription = null,
                                tint = scheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Enter 15-Digit IMEI",
                            style = NeoTextStyles.CardTitle.copy(fontSize = 17.sp),
                            color = scheme.onSurface
                        )
                        Text(
                            text = "Dial *#06# or check the device box",
                            style = NeoTextStyles.Body.copy(fontSize = 12.sp),
                            color = scheme.onSurfaceVariant
                        )
                    }
                }

                NeoTextField(
                    value = imeiInput,
                    onValueChange = { newText ->
                        val digits = newText.filter { it.isDigit() }
                        if (digits.length <= 15) {
                            imeiInput = digits
                            errorMessage = null
                        }
                    },
                    label = "IMEI Number",
                    placeholder = "354021960432431",
                    isError = errorMessage != null || (imeiInput.length == 15 && !isLuhnValid),
                    supportingText = when {
                        errorMessage != null -> errorMessage
                        isLuhnValid -> "15 / 15 DIGITS • LUHN CHECK OK"
                        imeiInput.length == 15 -> "15 / 15 DIGITS • INVALID LUHN CHECKSUM"
                        else -> "${imeiInput.length} / 15 DIGITS"
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (isValidImei(imeiInput)) {
                                onSubmitImei(imeiInput)
                            } else {
                                errorMessage = "Invalid IMEI Luhn checksum, try again"
                            }
                        }
                    )
                )

                NeoProgressSegments(
                    totalSegments = 5,
                    filledSegments = (imeiInput.length / 3).coerceIn(0, 5),
                    segmentHeight = 8.dp
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, scheme.outlineVariant),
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
                        onClick = {
                            if (isValidImei(imeiInput)) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSubmitImei(imeiInput)
                            } else {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                errorMessage = "Invalid IMEI Luhn checksum, try again"
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = scheme.primary,
                            contentColor = scheme.onPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = "Verify",
                            style = NeoTextStyles.Button.copy(fontSize = 13.5.sp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Neo-Brutalist Result Bottom Sheet with IMEI, Brand, Model, and editable input box.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImeiResultPopupSheet(
    result: PhonecheckResult,
    onSearchModel: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var editableModel by remember { mutableStateOf(result.model ?: "") }
    val haptic = LocalHapticFeedback.current
    val colors = NeoTheme.colors

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        tonalElevation = 0.dp,
        dragHandle = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(NeoDimens.BorderWidth)
                        .background(colors.border)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .width(44.dp)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(colors.border)
                )
                Spacer(modifier = Modifier.height(10.dp))
            }
        },
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NeoDimens.ScreenPadding)
                .padding(bottom = 32.dp)
        ) {
            NeoStickerLabel(
                text = "PHONECHECK REPORT",
                rotationDegrees = 2f,
                backgroundColor = colors.accent,
                textColor = colors.onAccent
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                NeoLeadingIconSquare(
                    icon = Icons.Default.PhoneAndroid,
                    size = 44.dp,
                    iconSize = 22.dp
                )
                Column {
                    Text(
                        text = "IMEI Device Lookup",
                        style = NeoTextStyles.CardTitle,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "VERIFIED HARDWARE MATCH",
                        style = NeoTextStyles.MonoSmall,
                        color = colors.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Details Card
            NeoCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = NeoDimens.SecondaryCardRadius,
                backgroundColor = colors.secondaryCard,
                contentPadding = PaddingValues(14.dp)
            ) {
                ResultDetailRow(label = "IMEI", value = result.imei)
                Spacer(modifier = Modifier.height(10.dp))
                NeoDivider()
                Spacer(modifier = Modifier.height(10.dp))
                ResultDetailRow(label = "BRAND (MAKE)", value = result.make ?: "Not available")
                Spacer(modifier = Modifier.height(10.dp))
                NeoDivider()
                Spacer(modifier = Modifier.height(10.dp))
                ResultDetailRow(
                    label = "DETECTED MODEL",
                    value = result.model ?: "Not available",
                    highlight = result.model != null
                )
            }

            if (result.error != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Notice: ${result.error}. You can type the model manually below.",
                    style = NeoTextStyles.Subtitle,
                    color = colors.textSecondary
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            NeoTextField(
                value = editableModel,
                onValueChange = { editableModel = it },
                label = "Model to search",
                placeholder = "e.g. A05s, V70, X300",
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        if (editableModel.trim().isNotEmpty()) {
                            onSearchModel(editableModel.trim())
                            onDismiss()
                        }
                    }
                ),
                trailingContent = if (editableModel.isNotEmpty()) {
                    {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.card)
                                .border(1.5.dp, colors.border, RoundedCornerShape(8.dp))
                                .clickable { editableModel = "" },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Clear",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                } else null
            )

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NeoSecondaryButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    backgroundColor = colors.secondaryCard,
                    modifier = Modifier.weight(1f)
                )

                NeoPrimaryButton(
                    text = "Search",
                    leadingIcon = Icons.Default.Search,
                    showChevron = true,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val queryToRun = editableModel.trim()
                        if (queryToRun.isNotEmpty()) {
                            onSearchModel(queryToRun)
                        }
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ResultDetailRow(
    label: String,
    value: String,
    highlight: Boolean = false
) {
    val colors = NeoTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = NeoTextStyles.MonoSmall,
            color = colors.textSecondary
        )
        Text(
            text = value,
            style = NeoTextStyles.RowTitle.copy(fontSize = 13.5.sp),
            color = if (highlight) colors.accent else colors.textPrimary
        )
    }
}

/**
 * Neo-Brutalist Loading dialog with animated segmented progress blocks.
 */
@Composable
fun ImeiLoadingDialog(imei: String) {
    val colors = NeoTheme.colors
    var activeSegment by remember { mutableStateOf(1) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(250)
            activeSegment = (activeSegment % 5) + 1
        }
    }

    NeoDialogContainer(
        onDismissRequest = {},
        title = "Checking Phone Details",
        badgeText = "LOOKUP",
        icon = Icons.Default.Search,
        dismissOnBackPress = false,
        dismissOnClickOutside = false
    ) {
        Text(
            text = "QUERYING PHONECHECK FOR IMEI:\n$imei",
            style = NeoTextStyles.MonoCode,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(18.dp))
        NeoProgressSegments(
            totalSegments = 5,
            filledSegments = activeSegment,
            segmentHeight = 14.dp
        )
    }
}
