package com.glassfinderpro.aakif

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassfinderpro.aakif.ui.*
import com.glassfinderpro.aakif.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Full-screen, non-scrolling Neo-Brutalist Image Upscaler powered offline by Real-ESRGAN x4.
 * Features:
 * - Always tiled (128px tiles, 16px feathered overlap) on background thread
 * - Live per-tile progress: percent, tile count, elapsed, ETA, CPU/GPU, stage name
 * - Instant cancel (button + Back button), 20s slow-phone warning with Fast mode & Cancel
 * - Real error dialog with Retry, never silent
 * - Fast mode (default for 2x): halve photo -> run x4; 4x stays full quality (4096px max side)
 */
@Composable
fun ImageUpscalerScreen(
    showSnackbar: (String) -> Unit,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val colors = NeoTheme.colors

    val modelState by OnDeviceAiModelManager.observeState(OnDeviceAiModel.REALESRGAN_X4).collectAsState()
    val registryState by OfflineModelManager.registryState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        OnDeviceAiModelManager.initStatusOnceAsync(context)
        OfflineModelManager.initOnceAsync(context)
        OnDeviceAiModelManager.warmupSessionInBackground(context, OnDeviceAiModel.REALESRGAN_X4)
    }

    var config by remember { mutableStateOf(UpscalerConfig()) }
    var sourceUri by remember { mutableStateOf<Uri?>(null) }
    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var upscaledBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isResultMode by remember { mutableStateOf(false) }

    var isUpscaling by remember { mutableStateOf(false) }
    var upscaleStartedAtMs by remember { mutableStateOf(0L) }
    var elapsedSeconds by remember { mutableStateOf(0L) }
    var isSlowPhoneWarning by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var upscaleProgress by remember {
        mutableStateOf(
            UpscaleProgress(
                stageName = "PREPARING",
                completedTiles = 0,
                totalTiles = 0,
                fraction = 0f,
                backendLabel = "CPU",
                lastTileCompletedAtMs = 0L,
                etaSeconds = null
            )
        )
    }

    var activeUpscaleJob by remember { mutableStateOf<Job?>(null) }
    var activeCancelFlag by remember { mutableStateOf<AtomicBoolean?>(null) }

    var compareSplit by remember { mutableStateOf(0.5f) }
    var showOutputOptionsDialog by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val sourceImageBitmap: ImageBitmap? = remember(sourceBitmap) {
        sourceBitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }
    val upscaledImageBitmap: ImageBitmap? = remember(upscaledBitmap) {
        upscaledBitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

    // Live 1-second timer + 20s no-tile-finished watchdog while upscaling
    LaunchedEffect(isUpscaling, upscaleStartedAtMs) {
        if (!isUpscaling) {
            elapsedSeconds = 0L
            isSlowPhoneWarning = false
            return@LaunchedEffect
        }
        while (isUpscaling) {
            val now = System.currentTimeMillis()
            elapsedSeconds = ((now - upscaleStartedAtMs) / 1000L).coerceAtLeast(0L)
            val lastBeat = if (upscaleProgress.lastTileCompletedAtMs > 0L) {
                upscaleProgress.lastTileCompletedAtMs
            } else {
                upscaleStartedAtMs
            }
            val stuckForMs = now - lastBeat
            if (stuckForMs >= 20_000L && upscaleProgress.fraction < 1f) {
                isSlowPhoneWarning = true
            }
            delay(500L)
        }
    }

    fun cancelActiveUpscaleImmediately(showNotice: Boolean = true) {
        activeCancelFlag?.set(true)
        activeCancelFlag = null
        activeUpscaleJob?.cancel()
        activeUpscaleJob = null
        OnDeviceAiModelManager.cancelDownload(OnDeviceAiModel.REALESRGAN_X4)
        // Close dialog immediately on UI thread without waiting for native call to finish
        isUpscaling = false
        isSlowPhoneWarning = false
        elapsedSeconds = 0L
        if (showNotice) {
            showSnackbar("Upscaling cancelled")
        }
    }

    fun startUpscale(overrideConfig: UpscalerConfig = config) {
        val src = sourceBitmap ?: return
        // Cancel any previous in-flight run first
        cancelActiveUpscaleImmediately(showNotice = false)

        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        errorMessage = null

        val targetInfo = ImageUpscalerEngine.computeTargetDimensions(
            srcW = src.width,
            srcH = src.height,
            scale = overrideConfig.scale,
            fastModeFor2x = overrideConfig.fastModeFor2x
        )

        val aiModelReady = registryState.isReady(OfflineModelId.REALESR_X4V3) ||
            OnDeviceAiModelManager.isModelReadyCached(OnDeviceAiModel.REALESRGAN_X4)
        val flag = AtomicBoolean(false)
        activeCancelFlag = flag
        val now = System.currentTimeMillis()
        upscaleStartedAtMs = now
        elapsedSeconds = 0L
        isSlowPhoneWarning = false
        upscaleProgress = UpscaleProgress(
            stageName = if (aiModelReady) "LOADING AI MODEL" else "BICUBIC HD UPSCALE",
            completedTiles = 0,
            totalTiles = if (aiModelReady) targetInfo.estimatedTiles else 2,
            fraction = 0f,
            backendLabel = if (aiModelReady) "CPU (${OnDeviceAiModelManager.optimalCpuThreads()}T)" else "OFFLINE HD FALLBACK",
            lastTileCompletedAtMs = now,
            etaSeconds = null
        )
        isUpscaling = true

        activeUpscaleJob = scope.launch {
            var fullResTemp: Bitmap? = null
            try {
                if (flag.get()) return@launch

                // Decode full-size source on background thread for final output quality
                val inputForUpscale = sourceUri?.let { uri ->
                    PhotoExtenderStorageHelper.decodeBitmapFromUri(context, uri, maxDimension = 2400)
                        ?.also { fullResTemp = it }
                } ?: src

                val result = UpscalerEngine.upscaleSmart(
                    context = context,
                    sourceBitmap = inputForUpscale,
                    scale = overrideConfig.scale,
                    fastModeFor2x = overrideConfig.fastModeFor2x,
                    enableSharpness = overrideConfig.enableSharpness,
                    enableDenoise = overrideConfig.enableDenoise,
                    cancelFlag = flag,
                    onProgress = { progress ->
                        if (!flag.get()) {
                            upscaleProgress = progress
                            // Reset slow-phone alert as soon as a tile completes
                            if (progress.completedTiles > 0) {
                                isSlowPhoneWarning = false
                            }
                        }
                    }
                )

                if (flag.get()) {
                    result.recycle()
                    return@launch
                }

                val oldUpscaled = upscaledBitmap
                upscaledBitmap = result
                compareSplit = 0.5f
                isUpscaling = false
                isSlowPhoneWarning = false
                isResultMode = true
                if (oldUpscaled != null && oldUpscaled !== result && !oldUpscaled.isRecycled) {
                    oldUpscaled.recycle()
                }
            } catch (_: CancellationException) {
                if (activeCancelFlag === flag) {
                    isUpscaling = false
                }
            } catch (e: Throwable) {
                if (!flag.get()) {
                    isUpscaling = false
                    isSlowPhoneWarning = false
                    errorMessage = e.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: e.javaClass.simpleName
                }
            } finally {
                if (fullResTemp != null && fullResTemp !== src && !fullResTemp!!.isRecycled) {
                    fullResTemp!!.recycle()
                }
                if (activeCancelFlag === flag) {
                    activeUpscaleJob = null
                    activeCancelFlag = null
                }
            }
        }
    }

    fun loadPickedUri(uri: Uri) {
        cancelActiveUpscaleImmediately(showNotice = false)
        scope.launch {
            // Downsample to 1080px for snappy preview
            val decoded = PhotoExtenderStorageHelper.decodeBitmapFromUri(context, uri, maxDimension = 1080)
            if (decoded != null) {
                val oldSource = sourceBitmap
                val oldUpscaled = upscaledBitmap
                sourceUri = uri
                sourceBitmap = decoded
                upscaledBitmap = null
                isResultMode = false
                errorMessage = null
                compareSplit = 0.5f
                if (oldSource != null && oldSource !== decoded && !oldSource.isRecycled) oldSource.recycle()
                if (oldUpscaled != null && !oldUpscaled.isRecycled) oldUpscaled.recycle()
            } else {
                errorMessage = "Could not decode the selected photo."
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) loadPickedUri(uri) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) loadPickedUri(uri)
    }

    fun launchCameraCapture() {
        try {
            val uri = PhotoExtenderStorageHelper.createTempCameraUri(context)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        } catch (e: Exception) {
            errorMessage = "Could not open camera: ${e.localizedMessage ?: "Unknown error"}"
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchCameraCapture()
        else showSnackbar("Camera permission is required to take a photo.")
    }

    fun requestCameraPhoto() {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) launchCameraCapture()
        else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    fun requestGalleryPhoto() {
        galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    // Back button cancels active upscale/download immediately!
    BackHandler {
        when {
            isUpscaling || modelState is OnDeviceModelState.Downloading -> {
                cancelActiveUpscaleImmediately(showNotice = true)
            }
            errorMessage != null -> errorMessage = null
            isResultMode -> isResultMode = false
            else -> onBackClick()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activeCancelFlag?.set(true)
            activeUpscaleJob?.cancel()
            val toRecycle = listOfNotNull(sourceBitmap, upscaledBitmap).distinct()
            toRecycle.forEach { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
    }

    NeoGrainBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // =================================================================
            // HEADER
            // =================================================================
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                NeoIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    onClick = {
                        when {
                            isUpscaling || modelState is OnDeviceModelState.Downloading ->
                                cancelActiveUpscaleImmediately(showNotice = true)
                            isResultMode -> isResultMode = false
                            else -> onBackClick()
                        }
                    },
                    size = 40.dp,
                    iconSize = 19.dp,
                    modifier = Modifier.testTag("upscaler_back_button")
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (isResultMode) "UPSCALED RESULT" else "IMAGE UPSCALER",
                        style = NeoTextStyles.ScreenTitle.copy(fontSize = 16.5.sp),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val x4v3Status = registryState.statusOf(OfflineModelId.REALESR_X4V3)
                    val subtitle = when {
                        x4v3Status is OfflineModelStatus.Ready -> "REAL-ESRGAN X4V3 · OFFLINE AI READY"
                        x4v3Status is OfflineModelStatus.Downloading -> "DOWNLOADING AI ${(x4v3Status.progress * 100).roundToInt()}%"
                        modelState is OnDeviceModelState.Ready -> "REAL-ESRGAN X4 · OFFLINE READY"
                        modelState is OnDeviceModelState.Downloading -> "DOWNLOADING ${((modelState as OnDeviceModelState.Downloading).progress * 100).roundToInt()}%"
                        else -> "OFFLINE HD READY · OPTIONAL 4.9 MB AI"
                    }
                    Text(
                        text = subtitle,
                        style = NeoTextStyles.MonoSmall.copy(fontSize = 9.sp, letterSpacing = 0.8.sp),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (sourceBitmap != null && !isResultMode) {
                        NeoIconButton(
                            icon = Icons.Default.PhotoLibrary,
                            contentDescription = "Pick from gallery",
                            onClick = { requestGalleryPhoto() },
                            size = 40.dp,
                            iconSize = 18.dp,
                            modifier = Modifier.testTag("upscaler_swap_gallery_button")
                        )
                        NeoIconButton(
                            icon = Icons.Default.CameraAlt,
                            contentDescription = "Take photo",
                            onClick = { requestCameraPhoto() },
                            size = 40.dp,
                            iconSize = 18.dp,
                            modifier = Modifier.testTag("upscaler_swap_camera_button")
                        )
                    } else {
                        NeoIconButton(
                            icon = Icons.Default.Tune,
                            contentDescription = "Output options",
                            onClick = { showOutputOptionsDialog = true },
                            size = 40.dp,
                            iconSize = 18.dp,
                            modifier = Modifier.testTag("upscaler_options_top_button")
                        )
                    }
                }
            }

            // =================================================================
            // RESULT SCREEN (BEFORE/AFTER SPLIT SLIDER) vs EDITOR SCREEN
            // =================================================================
            if (isResultMode && sourceImageBitmap != null && upscaledImageBitmap != null && upscaledBitmap != null) {
                val resBmp = upscaledBitmap!!
                val mp = (resBmp.width.toLong() * resBmp.height.toLong()) / 1_000_000.0

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    BeforeAfterCompareCard(
                        beforeBitmap = sourceImageBitmap,
                        afterBitmap = upscaledImageBitmap,
                        splitFraction = compareSplit,
                        onSplitChange = { compareSplit = it },
                        resolutionBadge = String.format(
                            Locale.US,
                            "%d×%d (%.1f MP) · %s",
                            resBmp.width,
                            resBmp.height,
                            mp,
                            config.outputFormat.label
                        ),
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NeoPrimaryButton(
                            text = "Save Gallery",
                            leadingIcon = Icons.Default.SaveAlt,
                            onClick = {
                                scope.launch {
                                    val saved = PhotoExtenderStorageHelper.saveBitmapToGallery(
                                        context = context,
                                        bitmap = resBmp,
                                        format = config.outputFormat,
                                        jpgQuality = config.jpgQuality,
                                        dpi = if (config.export300Dpi) 300 else null,
                                        fileNamePrefix = "GlassFinder_Upscaled"
                                    )
                                    saved.onSuccess { showSnackbar("Saved to Gallery: $it") }
                                        .onFailure { errorMessage = "Save failed: ${it.localizedMessage ?: "Error"}" }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("upscaler_save_button")
                        )

                        NeoSecondaryButton(
                            text = "Share",
                            leadingIcon = Icons.Default.Share,
                            onClick = {
                                scope.launch {
                                    val shared = PhotoExtenderStorageHelper.shareBitmap(
                                        context = context,
                                        bitmap = resBmp,
                                        format = config.outputFormat,
                                        jpgQuality = config.jpgQuality,
                                        dpi = if (config.export300Dpi) 300 else null,
                                        fileNamePrefix = "GlassFinder_Upscaled"
                                    )
                                    shared.onFailure { errorMessage = "Share failed: ${it.localizedMessage ?: "Error"}" }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("upscaler_share_button")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NeoSecondaryButton(
                            text = if (config.outputFormat == ExtenderOutputFormat.JPG) "JPG ${config.jpgQuality}%" else "PNG",
                            leadingIcon = Icons.Default.Tune,
                            onClick = { showOutputOptionsDialog = true },
                            backgroundColor = colors.secondaryCard,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(0.9f)
                                .testTag("upscaler_result_format_button")
                        )

                        NeoSecondaryButton(
                            text = "Edit Again",
                            leadingIcon = Icons.Default.Edit,
                            onClick = { isResultMode = false },
                            backgroundColor = colors.secondaryCard,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .testTag("upscaler_edit_again_button")
                        )
                    }
                }
            } else {
                // =============================================================
                // EDITOR VIEWPORT
                // =============================================================
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    if (sourceBitmap == null || sourceImageBitmap == null) {
                        NeoCard(
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = 22.dp,
                            backgroundColor = colors.card,
                            contentPadding = PaddingValues(20.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                NeoStickerLabel(
                                    text = "REAL-ESRGAN X4",
                                    rotationDegrees = -2f,
                                    backgroundColor = colors.accent,
                                    textColor = colors.onAccent
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                NeoLeadingIconSquare(
                                    icon = Icons.Default.HighQuality,
                                    contentDescription = "Image Upscaler",
                                    size = 64.dp,
                                    iconSize = 32.dp,
                                    tintColor = colors.secondaryCard,
                                    iconColor = colors.textPrimary
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = "PICK A PHOTO TO UPSCALE",
                                    style = NeoTextStyles.CardTitle.copy(fontSize = 17.sp),
                                    color = colors.textPrimary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Sharpen & enlarge photos 2x or 4x offline in 128px feathered tiles (up to 4096px max side).",
                                    style = NeoTextStyles.Subtitle,
                                    color = colors.textSecondary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 10.dp)
                                )
                                Spacer(modifier = Modifier.height(20.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    NeoPrimaryButton(
                                        text = "Gallery",
                                        leadingIcon = Icons.Default.PhotoLibrary,
                                        onClick = { requestGalleryPhoto() },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("upscaler_pick_gallery_button")
                                    )
                                    NeoSecondaryButton(
                                        text = "Camera",
                                        leadingIcon = Icons.Default.CameraAlt,
                                        onClick = { requestCameraPhoto() },
                                        backgroundColor = colors.secondaryCard,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("upscaler_pick_camera_button")
                                    )
                                }
                            }
                        }
                    } else {
                        val src = sourceBitmap!!
                        val targetInfo = remember(src.width, src.height, config.scale, config.fastModeFor2x) {
                            ImageUpscalerEngine.computeTargetDimensions(
                                srcW = src.width,
                                srcH = src.height,
                                scale = config.scale,
                                fastModeFor2x = config.fastModeFor2x
                            )
                        }
                        val outMp = (targetInfo.outputW.toLong() * targetInfo.outputH.toLong()) / 1_000_000.0

                        NeoCard(
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = 20.dp,
                            backgroundColor = colors.secondaryCard,
                            contentPadding = PaddingValues(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.background)
                                    .border(2.dp, colors.border, RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    bitmap = sourceImageBitmap,
                                    contentDescription = "Source photo to upscale",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )

                                NeoStickerLabel(
                                    text = "${src.width}×${src.height} → ${targetInfo.outputW}×${targetInfo.outputH}",
                                    rotationDegrees = -1.5f,
                                    backgroundColor = colors.card,
                                    textColor = colors.textPrimary,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(10.dp)
                                )

                                NeoStickerLabel(
                                    text = String.format(
                                        Locale.US,
                                        if (targetInfo.wasCappedToMaxSide) "%.1f MP · %d TILES (4096PX CAP)" else "%.1f MP · %d TILES",
                                        outMp,
                                        targetInfo.estimatedTiles
                                    ),
                                    rotationDegrees = 1.5f,
                                    backgroundColor = colors.accent,
                                    textColor = colors.onAccent,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp)
                                )
                            }
                        }
                    }
                }

                // =============================================================
                // COMPACT CONTROL DOCK (ZERO SCROLL)
                // =============================================================
                NeoCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 18.dp,
                    backgroundColor = colors.card,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    val x4v3State = registryState.statusOf(OfflineModelId.REALESR_X4V3)
                    val hasAnyAiModel = x4v3State is OfflineModelStatus.Ready || modelState is OnDeviceModelState.Ready
                    if (!hasAnyAiModel) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when (x4v3State) {
                                    is OfflineModelStatus.Downloading -> "Downloading AI x4v3 (${(x4v3State.progress * 100).roundToInt()}%)"
                                    is OfflineModelStatus.Error -> "Bicubic HD ready · AI download paused"
                                    else -> "Bicubic HD active · AI optional"
                                },
                                style = NeoTextStyles.MonoSmall.copy(fontSize = 9.5.sp),
                                color = colors.textSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            if (x4v3State is OfflineModelStatus.Downloading) {
                                Surface(
                                    onClick = { OfflineModelManager.cancelDownload(context, OfflineModelId.REALESR_X4V3) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = colors.secondaryCard,
                                    border = BorderStroke(1.dp, colors.border),
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text(
                                        text = "Cancel",
                                        style = NeoTextStyles.MonoSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                                        color = colors.textPrimary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            } else {
                                Surface(
                                    onClick = { OfflineModelManager.startDownloadInBackground(context, OfflineModelId.REALESR_X4V3) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = colors.accentContainer,
                                    border = BorderStroke(1.dp, colors.accent),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("upscaler_download_ai_button")
                                ) {
                                    Text(
                                        text = if (x4v3State is OfflineModelStatus.Error) "Retry 4.9 MB" else "Get AI 4.9 MB",
                                        style = NeoTextStyles.MonoSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                                        color = colors.onAccentContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "UPSCALE FACTOR",
                            style = NeoTextStyles.MonoSmall.copy(fontSize = 10.sp),
                            color = colors.textSecondary
                        )
                        Text(
                            text = when {
                                !hasAnyAiModel -> "${config.scale.label} BICUBIC + UNSHARP HD"
                                config.scale == UpscaleFactor.X4 -> "4X FULL QUALITY · 128PX TILES"
                                config.fastModeFor2x -> "FAST 2X (½ IN → X4 · 4× FASTER)"
                                else -> "HQ 2X (FULL X4 → ½ OUT)"
                            },
                            style = NeoTextStyles.MonoSmall.copy(fontSize = 8.5.sp),
                            color = colors.textSecondary
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        NeoChip(
                            label = "2X",
                            selected = config.scale == UpscaleFactor.X2,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                config = config.copy(scale = UpscaleFactor.X2)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("upscaler_scale_2x")
                        )
                        NeoChip(
                            label = "4X",
                            selected = config.scale == UpscaleFactor.X4,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                config = config.copy(scale = UpscaleFactor.X4)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("upscaler_scale_4x")
                        )
                        if (config.scale == UpscaleFactor.X2) {
                            NeoChip(
                                label = if (config.fastModeFor2x) "FAST ON" else "FAST OFF",
                                selected = config.fastModeFor2x,
                                leadingIcon = Icons.Default.Bolt,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    config = config.copy(fastModeFor2x = !config.fastModeFor2x)
                                },
                                modifier = Modifier
                                    .weight(1.25f)
                                    .testTag("upscaler_fast_mode_toggle")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(7.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        NeoChip(
                            label = "SHARPNESS",
                            selected = config.enableSharpness,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                config = config.copy(enableSharpness = !config.enableSharpness)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("upscaler_sharpness_toggle")
                        )
                        NeoChip(
                            label = "DENOISE",
                            selected = config.enableDenoise,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                config = config.copy(enableDenoise = !config.enableDenoise)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("upscaler_denoise_toggle")
                        )
                        NeoChip(
                            label = "300 DPI",
                            selected = config.export300Dpi,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                config = config.copy(export300Dpi = !config.export300Dpi)
                            },
                            modifier = Modifier
                                .weight(0.95f)
                                .testTag("upscaler_dpi_toggle")
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val fmtText = if (config.outputFormat == ExtenderOutputFormat.JPG) {
                            "JPG ${config.jpgQuality}%"
                        } else {
                            "PNG"
                        }
                        NeoSecondaryButton(
                            text = fmtText,
                            leadingIcon = Icons.Default.Tune,
                            onClick = { showOutputOptionsDialog = true },
                            backgroundColor = colors.secondaryCard,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                            modifier = Modifier
                                .width(116.dp)
                                .testTag("upscaler_output_options_button")
                        )

                        NeoPrimaryButton(
                            text = "Upscale ${config.scale.label}",
                            leadingIcon = Icons.Default.HighQuality,
                            enabled = sourceBitmap != null && !isUpscaling,
                            onClick = { startUpscale() },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("upscaler_run_button")
                        )
                    }
                }
            }
        }

        // =====================================================================
        // LIVE PER-TILE PROGRESS / DOWNLOAD / SLOW-PHONE OVERLAY
        // =====================================================================
        val activeDownload = modelState as? OnDeviceModelState.Downloading
        if (activeDownload != null || isUpscaling) {
            UpscalerLiveProgressOverlay(
                downloadingState = activeDownload,
                progress = upscaleProgress,
                elapsedSeconds = elapsedSeconds,
                showSlowPhoneWarning = isSlowPhoneWarning && activeDownload == null,
                canSwitchToFastMode = !(config.scale == UpscaleFactor.X2 && config.fastModeFor2x),
                onSwitchToFastMode = {
                    val fastCfg = config.copy(scale = UpscaleFactor.X2, fastModeFor2x = true)
                    config = fastCfg
                    startUpscale(overrideConfig = fastCfg)
                },
                onCancel = { cancelActiveUpscaleImmediately(showNotice = true) }
            )
        }
    }

    // Real Error Dialog with Retry (never silent)
    errorMessage?.let { msg ->
        AiErrorRetryDialog(
            title = "Upscale Error",
            message = msg,
            onDismiss = { errorMessage = null },
            onRetry = {
                errorMessage = null
                startUpscale()
            }
        )
    }

    if (showOutputOptionsDialog) {
        SimpleFormatOptionsDialog(
            initialFormat = config.outputFormat,
            initialQuality = config.jpgQuality,
            onDismiss = { showOutputOptionsDialog = false },
            onApply = { fmt, qual ->
                config = config.copy(outputFormat = fmt, jpgQuality = qual)
                showOutputOptionsDialog = false
            }
        )
    }
}

@Composable
private fun UpscalerLiveProgressOverlay(
    downloadingState: OnDeviceModelState.Downloading?,
    progress: UpscaleProgress,
    elapsedSeconds: Long,
    showSlowPhoneWarning: Boolean,
    canSwitchToFastMode: Boolean,
    onSwitchToFastMode: () -> Unit,
    onCancel: () -> Unit
) {
    val colors = NeoTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            ),
        contentAlignment = Alignment.Center
    ) {
        NeoCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            cornerRadius = 22.dp,
            backgroundColor = colors.card,
            contentPadding = PaddingValues(18.dp)
        ) {
            if (downloadingState != null) {
                val pct = (downloadingState.progress * 100f).roundToInt().coerceIn(0, 100)
                NeoStickerLabel(
                    text = "ONE-TIME DOWNLOAD",
                    rotationDegrees = -2f,
                    backgroundColor = colors.accent,
                    textColor = colors.onAccent
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Downloading Real-ESRGAN x4 ($pct%)",
                    style = NeoTextStyles.CardTitle.copy(fontSize = 16.5.sp),
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${OnDeviceAiModelManager.formatMegabytes(downloadingState.downloadedBytes)} / ${OnDeviceAiModelManager.formatMegabytes(downloadingState.totalBytes)}",
                    style = NeoTextStyles.MonoSmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))
                NeoProgressSegments(
                    totalSegments = 10,
                    filledSegments = (downloadingState.progress * 10f).roundToInt().coerceIn(0, 10)
                )
                Spacer(modifier = Modifier.height(14.dp))
                NeoSecondaryButton(
                    text = "Cancel",
                    leadingIcon = Icons.Default.Close,
                    onClick = onCancel,
                    backgroundColor = colors.secondaryCard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("upscaler_cancel_download_button")
                )
            } else {
                val pct = (progress.fraction * 100f).roundToInt().coerceIn(0, 100)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NeoStickerLabel(
                        text = progress.stageName,
                        rotationDegrees = -1.5f,
                        backgroundColor = colors.accent,
                        textColor = colors.onAccent
                    )
                    NeoStickerLabel(
                        text = progress.backendLabel,
                        rotationDegrees = 1.5f,
                        backgroundColor = colors.secondaryCard,
                        textColor = colors.textPrimary
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        text = "$pct%",
                        style = NeoTextStyles.ScreenTitle.copy(fontSize = 26.sp),
                        color = colors.textPrimary
                    )
                    Text(
                        text = "TILE ${progress.completedTiles} / ${progress.totalTiles.coerceAtLeast(1)}",
                        style = NeoTextStyles.MonoSmall.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                NeoProgressSegments(
                    totalSegments = 10,
                    filledSegments = (progress.fraction * 10f).roundToInt().coerceIn(0, 10)
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "ELAPSED ${formatDurationSec(elapsedSeconds)}",
                        style = NeoTextStyles.MonoSmall.copy(fontSize = 10.sp),
                        color = colors.textSecondary
                    )
                    val etaLabel = progress.etaSeconds?.let { "ETA ~${formatDurationSec(it)}" } ?: "ETA --:--"
                    Text(
                        text = etaLabel,
                        style = NeoTextStyles.MonoSmall.copy(fontSize = 10.sp),
                        color = colors.textSecondary
                    )
                }

                // 20-second slow-phone watchdog banner
                if (showSlowPhoneWarning) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.secondaryCard)
                            .border(2.dp, colors.accent, RoundedCornerShape(12.dp))
                            .padding(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Still working, slow phone",
                                style = NeoTextStyles.RowTitle.copy(fontSize = 13.5.sp),
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Heavy tiles can take longer on mobile CPUs. Switch to Fast mode (2x) or cancel anytime.",
                                style = NeoTextStyles.Subtitle.copy(fontSize = 11.5.sp),
                                color = colors.textSecondary
                            )
                            if (canSwitchToFastMode) {
                                NeoPrimaryButton(
                                    text = "Fast Mode (2x)",
                                    leadingIcon = Icons.Default.Bolt,
                                    onClick = onSwitchToFastMode,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("upscaler_slow_fast_mode_button")
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                NeoSecondaryButton(
                    text = "Cancel",
                    leadingIcon = Icons.Default.Close,
                    onClick = onCancel,
                    backgroundColor = colors.secondaryCard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("upscaler_cancel_button")
                )
            }
        }
    }
}

/**
 * Shared Neo-Brutalist Error Dialog with real error text and Retry action.
 */
@Composable
fun AiErrorRetryDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onRetry: () -> Unit
) {
    val colors = NeoTheme.colors
    NeoDialogContainer(
        onDismissRequest = onDismiss,
        title = title,
        badgeText = "ERROR",
        icon = Icons.Default.ErrorOutline
    ) {
        Text(
            text = message,
            style = NeoTextStyles.Body,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            NeoSecondaryButton(
                text = "Close",
                onClick = onDismiss,
                backgroundColor = colors.secondaryCard,
                modifier = Modifier.weight(1f)
            )
            NeoPrimaryButton(
                text = "Retry",
                leadingIcon = Icons.Default.Refresh,
                onClick = onRetry,
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_error_retry_button")
            )
        }
    }
}

fun formatDurationSec(totalSec: Long): String {
    val s = totalSec.coerceAtLeast(0L)
    val mins = s / 60L
    val rem = s % 60L
    return String.format(Locale.US, "%02d:%02d", mins, rem)
}

/**
 * Interactive Neo-Brutalist Before / After split compare slider for the Image Upscaler result screen.
 */
@Composable
private fun BeforeAfterCompareCard(
    beforeBitmap: ImageBitmap,
    afterBitmap: ImageBitmap,
    splitFraction: Float,
    onSplitChange: (Float) -> Unit,
    resolutionBadge: String,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val density = LocalDensity.current
    val curOnSplit by rememberUpdatedState(onSplitChange)

    NeoCard(
        modifier = modifier,
        cornerRadius = 20.dp,
        backgroundColor = colors.secondaryCard,
        contentPadding = PaddingValues(10.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.background)
                .border(2.dp, colors.border, RoundedCornerShape(12.dp))
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        curOnSplit((offset.x / w).coerceIn(0.02f, 0.98f))
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        curOnSplit((change.position.x / w).coerceIn(0.02f, 0.98f))
                    }
                }
                .testTag("upscaler_compare_slider")
        ) {
            val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val splitX = boxW * splitFraction.coerceIn(0.02f, 0.98f)
            val dividerColor = colors.border
            val accentColor = colors.accent

            Canvas(modifier = Modifier.fillMaxSize()) {
                val imgW = afterBitmap.width.toFloat().coerceAtLeast(1f)
                val imgH = afterBitmap.height.toFloat().coerceAtLeast(1f)
                val fitScale = min(size.width / imgW, size.height / imgH)
                val drawnW = (imgW * fitScale).roundToInt().coerceAtLeast(1)
                val drawnH = (imgH * fitScale).roundToInt().coerceAtLeast(1)
                val dstLeft = ((size.width - drawnW) * 0.5f).roundToInt()
                val dstTop = ((size.height - drawnH) * 0.5f).roundToInt()
                val dstOff = IntOffset(dstLeft, dstTop)
                val dstSize = IntSize(drawnW, drawnH)

                clipRect(left = splitX, top = 0f, right = size.width, bottom = size.height) {
                    drawImage(
                        image = afterBitmap,
                        dstOffset = dstOff,
                        dstSize = dstSize
                    )
                }

                clipRect(left = 0f, top = 0f, right = splitX, bottom = size.height) {
                    drawImage(
                        image = beforeBitmap,
                        dstOffset = dstOff,
                        dstSize = dstSize
                    )
                }

                drawLine(
                    color = dividerColor,
                    start = Offset(splitX, 0f),
                    end = Offset(splitX, size.height),
                    strokeWidth = 3.dp.toPx()
                )
                drawLine(
                    color = accentColor,
                    start = Offset(splitX, 0f),
                    end = Offset(splitX, size.height),
                    strokeWidth = 1.2.dp.toPx()
                )
            }

            val handleWidth = 38.dp
            val handleX = with(density) {
                (splitX - handleWidth.toPx() * 0.5f).coerceIn(4f, boxW - handleWidth.toPx() - 4f).toDp()
            }
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = handleX)
                    .size(width = handleWidth, height = 38.dp)
                    .neoHardShadow(
                        cornerRadius = 11.dp,
                        shadowColor = colors.shadow,
                        offsetX = 2.dp,
                        offsetY = 3.dp
                    )
                    .clip(RoundedCornerShape(11.dp))
                    .background(colors.accent)
                    .border(NeoDimens.BorderWidth, colors.border, RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                    contentDescription = "Drag to compare before and after",
                    tint = colors.onAccent,
                    modifier = Modifier.size(20.dp)
                )
            }

            NeoStickerLabel(
                text = "BEFORE",
                rotationDegrees = -1.5f,
                backgroundColor = colors.card,
                textColor = colors.textPrimary,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
            )

            NeoStickerLabel(
                text = "AFTER",
                rotationDegrees = 1.5f,
                backgroundColor = colors.accent,
                textColor = colors.onAccent,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
            )

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.card.copy(alpha = 0.94f))
                    .border(2.dp, colors.border, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = resolutionBadge,
                    style = NeoTextStyles.MonoSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
            }
        }
    }
}
