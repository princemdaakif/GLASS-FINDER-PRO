package com.glassfinderpro.aakif

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassfinderpro.aakif.ui.*
import com.glassfinderpro.aakif.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class BlurDockTab(val label: String) {
    SUBJECT("SUBJECT"),
    BACKGROUND("BG"),
    REFINE("REFINE"),
    SHADOW("SHADOW")
}

private val PresetBgColors = listOf(
    0xFFFF5E4D.toInt(), // Coral
    0xFF1A1613.toInt(), // Ink Black
    0xFFF4EFE6.toInt(), // Warm Cream
    0xFF3B82F6.toInt(), // Cobalt Blue
    0xFF10B981.toInt(), // Emerald
    0xFFF59E0B.toInt(), // Amber
    0xFFA855F7.toInt(), // Violet
    0xFFEC4899.toInt(), // Hot Pink
    0xFF06B6D4.toInt(), // Cyan
    0xFF84CC16.toInt(), // Lime
    0xFFE5E7EB.toInt(), // Studio Gray
    0xFF1E293B.toInt()  // Slate Navy
)

/**
 * Full-screen, non-scrolling Neo-Brutalist Blur Background (Portrait Mode) tool.
 *
 * Non-blocking architecture:
 * - Person <-> Product switches run on background thread keeping the old preview visible
 *   with a compact "Updating..." chip + stage + Cancel button (no blocking dialog).
 * - Rapid subject switches cancel the previous run immediately.
 * - Masks are cached per subject per photo; segmented on <= 1024px copy then resized up.
 * - Sliders & background/shadow options debounce 150ms and only post-process the cached mask.
 * - 20s slow-phone alert, 30s timeout with revert to previous subject, and real error + Retry dialog.
 */
@Composable
fun BlurBackgroundScreen(
    showSnackbar: (String) -> Unit,
    onBackClick: () -> Unit,
    initialBackgroundMode: BlurBackgroundMode = BlurBackgroundMode.BLUR_PHOTO,
    initialFocusBackgroundTab: Boolean = false
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val colors = NeoTheme.colors

    var config by remember { mutableStateOf(BlurBackgroundConfig(backgroundMode = initialBackgroundMode)) }
    var lastWorkingSubject by remember { mutableStateOf(BlurSubjectMode.PERSON) }
    var activeTab by remember { mutableStateOf(if (initialFocusBackgroundTab) BlurDockTab.BACKGROUND else BlurDockTab.SUBJECT) }
    var refineTool by remember { mutableStateOf(RefineBrushTool.ERASE) }
    var refinePrecision by remember { mutableStateOf(RefineBrushPrecision.SMART) }
    var brushSizeNorm by remember { mutableStateOf(0.32f) }

    var sourceUri by remember { mutableStateOf<Uri?>(null) }
    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var sourcePixels by remember { mutableStateOf<IntArray?>(null) }
    var activeMask by remember { mutableStateOf<PortraitMaskBuffer?>(null) }
    var maskCache by remember { mutableStateOf<Map<BlurSubjectMode, PortraitMaskBuffer>>(emptyMap()) }
    var brushUndoStack by remember { mutableStateOf<List<FloatArray>>(emptyList()) }
    var maskRevision by remember { mutableStateOf(0) }

    // Double-buffered reusable preview bitmaps to avoid per-frame allocations while editing
    var previewBufferA by remember { mutableStateOf<Bitmap?>(null) }
    var previewBufferB by remember { mutableStateOf<Bitmap?>(null) }
    var useBufferA by remember { mutableStateOf(true) }

    var renderedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isResultMode by remember { mutableStateOf(false) }
    var isComparingOriginal by remember { mutableStateOf(false) }

    var previewZoom by remember { mutableStateOf(1f) }
    var previewPanX by remember { mutableStateOf(0f) }
    var previewPanY by remember { mutableStateOf(0f) }

    // Non-blocking background segmentation state
    var isUpdatingSubject by remember { mutableStateOf(false) }
    var updatingTargetSubject by remember { mutableStateOf<BlurSubjectMode?>(null) }
    var segmentProgress by remember {
        mutableStateOf(BlurSegmentProgress("UPDATING...", "CPU", 0f))
    }
    var segmentStartedAtMs by remember { mutableStateOf(0L) }
    var segmentElapsedSec by remember { mutableStateOf(0L) }
    var isSlowPhoneWarning by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var failedSubjectForRetry by remember { mutableStateOf<BlurSubjectMode?>(null) }

    var activeSegmentJob by remember { mutableStateOf<Job?>(null) }
    var activeSegmentCancelFlag by remember { mutableStateOf<AtomicBoolean?>(null) }

    var showOutputOptionsDialog by remember { mutableStateOf(false) }
    var showColorPickerDialog by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val observedSubject = updatingTargetSubject ?: config.subjectMode
    val observedModel = observedSubject.model
    val modelState by OnDeviceAiModelManager.observeState(observedModel).collectAsState()
    val registryState by OfflineModelManager.registryState.collectAsStateWithLifecycle()

    LaunchedEffect(observedSubject, observedModel) {
        OfflineModelManager.initOnceAsync(context)
        if (!observedSubject.usesBundledMlKit) {
            OnDeviceAiModelManager.initStatusOnceAsync(context)
            OnDeviceAiModelManager.warmupSessionInBackground(context, observedModel)
        }
    }

    // Live elapsed timer + 20s slow-phone alert while segmenting in background
    LaunchedEffect(isUpdatingSubject, segmentStartedAtMs) {
        if (!isUpdatingSubject) {
            segmentElapsedSec = 0L
            isSlowPhoneWarning = false
            return@LaunchedEffect
        }
        while (isUpdatingSubject) {
            val now = System.currentTimeMillis()
            val sec = ((now - segmentStartedAtMs) / 1000L).coerceAtLeast(0L)
            segmentElapsedSec = sec
            if (sec >= 20L && modelState !is OnDeviceModelState.Downloading) {
                isSlowPhoneWarning = true
            }
            delay(500L)
        }
    }

    val sourceImageBitmap: ImageBitmap? = remember(sourceBitmap) {
        sourceBitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }
    val renderedImageBitmap: ImageBitmap? = remember(renderedBitmap) {
        renderedBitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

    fun cancelActiveSegmentation(revertSubject: Boolean, showNotice: Boolean = false) {
        val targetModel = updatingTargetSubject?.model ?: config.subjectMode.model
        activeSegmentCancelFlag?.set(true)
        activeSegmentCancelFlag = null
        activeSegmentJob?.cancel()
        activeSegmentJob = null
        OnDeviceAiModelManager.cancelDownload(targetModel)

        isUpdatingSubject = false
        updatingTargetSubject = null
        isSlowPhoneWarning = false
        segmentElapsedSec = 0L
        if (revertSubject && config.subjectMode != lastWorkingSubject) {
            config = config.copy(subjectMode = lastWorkingSubject)
        }
        if (showNotice) {
            showSnackbar("Cancelled")
        }
    }

    fun runSegmentationInBackground(
        bmp: Bitmap,
        targetMode: BlurSubjectMode,
        previousMode: BlurSubjectMode
    ) {
        // 1. Check per-photo mask cache first -> instant switch with zero AI wait!
        val cached = maskCache[targetMode]
        if (cached != null && cached.width == bmp.width && cached.height == bmp.height) {
            cancelActiveSegmentation(revertSubject = false, showNotice = false)
            config = config.copy(subjectMode = targetMode)
            lastWorkingSubject = targetMode
            activeMask = cached
            brushUndoStack = emptyList()
            maskRevision++
            return
        }

        // 2. Cancel any previous in-flight segmentation cleanly before starting new one
        cancelActiveSegmentation(revertSubject = false, showNotice = false)

        config = config.copy(subjectMode = targetMode)
        errorMessage = null
        failedSubjectForRetry = null

        val flag = AtomicBoolean(false)
        activeSegmentCancelFlag = flag
        updatingTargetSubject = targetMode
        val startNow = System.currentTimeMillis()
        segmentStartedAtMs = startNow
        segmentElapsedSec = 0L
        isSlowPhoneWarning = false
        segmentProgress = BlurSegmentProgress(
            stageName = when {
                targetMode.usesBundledMlKit -> "ML KIT SELFIE READY"
                OnDeviceAiModelManager.isModelReadyCached(targetMode.model) -> "LOADING ${targetMode.model.displayName.uppercase()}"
                else -> "DOWNLOADING ${targetMode.model.displayName.uppercase()}"
            },
            backendLabel = if (targetMode.usesBundledMlKit) "ML KIT OFFLINE" else "CPU (${OnDeviceAiModelManager.optimalCpuThreads()}T)",
            fraction = 0.05f
        )
        isUpdatingSubject = true

        activeSegmentJob = scope.launch {
            try {
                val targetModel = targetMode.model
                if (!targetMode.usesBundledMlKit && !OnDeviceAiModelManager.isModelReadyCached(targetModel)) {
                    val dl = OnDeviceAiModelManager.ensureModelDownloaded(context, targetModel)
                    if (flag.get()) return@launch
                    if (dl.isFailure) {
                        val msg = dl.exceptionOrNull()?.localizedMessage
                            ?: "Failed to download ${targetModel.displayName}."
                        isUpdatingSubject = false
                        updatingTargetSubject = null
                        config = config.copy(subjectMode = previousMode)
                        failedSubjectForRetry = targetMode
                        errorMessage = msg
                        return@launch
                    }
                    // Reset 30s inference timeout clock after download finishes
                    segmentStartedAtMs = System.currentTimeMillis()
                    isSlowPhoneWarning = false
                }

                if (flag.get()) return@launch

                // Run segmentation with 30s timeout on background thread (<= 1024px copy)
                val mask = withTimeout(30_000L) {
                    BlurBackgroundEngine.generateSubjectMask(
                        context = context,
                        sourceBitmap = bmp,
                        subjectMode = targetMode,
                        cancelFlag = flag,
                        onProgress = { prog ->
                            if (!flag.get()) {
                                segmentProgress = prog
                            }
                        }
                    )
                }

                if (flag.get()) return@launch

                maskCache = maskCache + (targetMode to mask)
                activeMask = mask
                lastWorkingSubject = targetMode
                brushUndoStack = emptyList()
                isUpdatingSubject = false
                updatingTargetSubject = null
                isSlowPhoneWarning = false
                maskRevision++
            } catch (_: CancellationException) {
                if (activeSegmentCancelFlag === flag) {
                    isUpdatingSubject = false
                    updatingTargetSubject = null
                }
            } catch (_: TimeoutCancellationException) {
                if (!flag.get()) {
                    flag.set(true)
                    isUpdatingSubject = false
                    updatingTargetSubject = null
                    isSlowPhoneWarning = false
                    config = config.copy(subjectMode = previousMode)
                    failedSubjectForRetry = targetMode
                    errorMessage = "${targetMode.model.displayName} timed out after 30 seconds. Reverted to ${previousMode.label}."
                }
            } catch (e: Throwable) {
                if (!flag.get()) {
                    isUpdatingSubject = false
                    updatingTargetSubject = null
                    isSlowPhoneWarning = false
                    config = config.copy(subjectMode = previousMode)
                    failedSubjectForRetry = targetMode
                    errorMessage = e.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "Failed to segment ${targetMode.label.lowercase()}."
                }
            } finally {
                if (activeSegmentCancelFlag === flag) {
                    activeSegmentJob = null
                    activeSegmentCancelFlag = null
                }
            }
        }
    }

    // Immediate post-process when mask or brush stroke updates (never re-runs AI!)
    LaunchedEffect(sourceBitmap, sourcePixels, activeMask, maskRevision) {
        val bmp = sourceBitmap ?: return@LaunchedEffect
        val px = sourcePixels ?: return@LaunchedEffect
        val mask = activeMask ?: return@LaunchedEffect
        renderedBitmap = BlurBackgroundEngine.renderComposite(bmp, px, mask, config)
    }

    // 150ms debounced post-process when sliders or background/shadow options change (never re-runs AI!)
    LaunchedEffect(
        config.edgeDetail,
        config.backgroundMode,
        config.backgroundColorArgb,
        config.blurStrength,
        config.shadowMode
    ) {
        val bmp = sourceBitmap ?: return@LaunchedEffect
        val px = sourcePixels ?: return@LaunchedEffect
        val mask = activeMask ?: return@LaunchedEffect
        delay(150L)
        val reusable = if (useBufferA) previewBufferA else previewBufferB
        val out = BlurBackgroundEngine.renderComposite(
            sourceBitmap = bmp,
            sourcePixels = px,
            maskBuffer = mask,
            config = config,
            reusableOutput = reusable
        )
        if (useBufferA) {
            if (previewBufferA != null && previewBufferA !== out && !previewBufferA!!.isRecycled) {
                previewBufferA!!.recycle()
            }
            previewBufferA = out
        } else {
            if (previewBufferB != null && previewBufferB !== out && !previewBufferB!!.isRecycled) {
                previewBufferB!!.recycle()
            }
            previewBufferB = out
        }
        useBufferA = !useBufferA
        renderedBitmap = out
    }

    suspend fun renderFullSizeExportBitmap(fallbackPreview: Bitmap): Pair<Bitmap, Boolean> {
        val uri = sourceUri ?: return fallbackPreview to false
        val mask = activeMask ?: return fallbackPreview to false
        val fullBmp = PhotoExtenderStorageHelper.decodeBitmapFromUri(context, uri, maxDimension = 2400)
            ?: return fallbackPreview to false
        if (fullBmp.width == fallbackPreview.width && fullBmp.height == fallbackPreview.height) {
            fullBmp.recycle()
            return fallbackPreview to false
        }
        return try {
            val fullPx = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                IntArray(fullBmp.width * fullBmp.height).also { arr ->
                    fullBmp.getPixels(arr, 0, fullBmp.width, 0, 0, fullBmp.width, fullBmp.height)
                }
            }
            val fullMask = BlurBackgroundEngine.scaleMaskBuffer(mask, fullBmp.width, fullBmp.height)
            val fullComposite = BlurBackgroundEngine.renderComposite(fullBmp, fullPx, fullMask, config)
            fullComposite to true
        } finally {
            if (!fullBmp.isRecycled) fullBmp.recycle()
        }
    }

    fun loadPickedUri(uri: Uri) {
        cancelActiveSegmentation(revertSubject = false, showNotice = false)
        scope.launch {
            // Downsample to 1080px for smooth interactive preview & brush editing
            val decoded = PhotoExtenderStorageHelper.decodeBitmapFromUri(context, uri, maxDimension = 1080)
            if (decoded != null) {
                val px = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    IntArray(decoded.width * decoded.height).also { arr ->
                        decoded.getPixels(arr, 0, decoded.width, 0, 0, decoded.width, decoded.height)
                    }
                }
                val oldSource = sourceBitmap
                val oldBufA = previewBufferA
                val oldBufB = previewBufferB
                sourceUri = uri
                sourceBitmap = decoded
                sourcePixels = px
                maskCache = emptyMap()
                activeMask = null
                renderedBitmap = null
                previewBufferA = null
                previewBufferB = null
                brushUndoStack = emptyList()
                isResultMode = false
                isComparingOriginal = false
                errorMessage = null
                previewZoom = 1f
                previewPanX = 0f
                previewPanY = 0f
                lastWorkingSubject = config.subjectMode
                if (oldSource != null && oldSource !== decoded && !oldSource.isRecycled) oldSource.recycle()
                if (oldBufA != null && !oldBufA.isRecycled) oldBufA.recycle()
                if (oldBufB != null && !oldBufB.isRecycled) oldBufB.recycle()
                runSegmentationInBackground(decoded, config.subjectMode, config.subjectMode)
            } else {
                errorMessage = "Could not open the selected photo."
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

    // Back button cancels active segmentation/download first
    BackHandler {
        when {
            isUpdatingSubject || modelState is OnDeviceModelState.Downloading -> {
                cancelActiveSegmentation(revertSubject = true, showNotice = true)
            }
            errorMessage != null -> errorMessage = null
            isResultMode -> isResultMode = false
            else -> onBackClick()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activeSegmentCancelFlag?.set(true)
            activeSegmentJob?.cancel()
            val toRecycle = listOfNotNull(sourceBitmap, renderedBitmap, previewBufferA, previewBufferB).distinct()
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
                            isUpdatingSubject -> cancelActiveSegmentation(revertSubject = true, showNotice = true)
                            isResultMode -> isResultMode = false
                            else -> onBackClick()
                        }
                    },
                    size = 40.dp,
                    iconSize = 19.dp,
                    modifier = Modifier.testTag("blur_bg_back_button")
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (isResultMode) "PORTRAIT RESULT" else "BLUR BACKGROUND",
                        style = NeoTextStyles.ScreenTitle.copy(fontSize = 16.5.sp),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = if (observedSubject.usesBundledMlKit) {
                        "ML KIT SELFIE · INSTANT OFFLINE"
                    } else {
                        when (val st = modelState) {
                            is OnDeviceModelState.Downloading -> "DOWNLOADING ${(st.progress * 100).roundToInt()}%"
                            is OnDeviceModelState.Ready -> "${observedModel.displayName.uppercase()} · OFFLINE"
                            is OnDeviceModelState.Error -> "MODEL DOWNLOAD NEEDED"
                            OnDeviceModelState.NotDownloaded -> "${observedModel.displayName.uppercase()} · ON-DEVICE"
                        }
                    }
                    Text(
                        text = subtitle,
                        style = NeoTextStyles.MonoSmall.copy(fontSize = 9.sp, letterSpacing = 1.0.sp),
                        color = colors.textSecondary,
                        maxLines = 1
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
                            modifier = Modifier.testTag("blur_swap_gallery_button")
                        )
                        NeoIconButton(
                            icon = Icons.Default.CameraAlt,
                            contentDescription = "Take photo",
                            onClick = { requestCameraPhoto() },
                            size = 40.dp,
                            iconSize = 18.dp,
                            modifier = Modifier.testTag("blur_swap_camera_button")
                        )
                    } else {
                        NeoIconButton(
                            icon = Icons.Default.Tune,
                            contentDescription = "Output options",
                            onClick = { showOutputOptionsDialog = true },
                            size = 40.dp,
                            iconSize = 18.dp,
                            modifier = Modifier.testTag("blur_options_top_button")
                        )
                    }
                }
            }

            // =================================================================
            // RESULT SCREEN vs EDITOR SCREEN (ZERO SCROLL)
            // =================================================================
            if (isResultMode && renderedBitmap != null && renderedImageBitmap != null) {
                val finalBmp = renderedBitmap!!
                val shownImg = if (isComparingOriginal && sourceImageBitmap != null) {
                    sourceImageBitmap
                } else {
                    renderedImageBitmap
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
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
                                .border(2.dp, colors.border, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            CheckerboardCanvas(modifier = Modifier.fillMaxSize())
                            Image(
                                bitmap = shownImg,
                                contentDescription = if (isComparingOriginal) "Original photo" else "Edited portrait photo",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )

                            NeoStickerLabel(
                                text = if (isComparingOriginal) "ORIGINAL" else "${finalBmp.width}×${finalBmp.height} · ${config.outputFormat.label}",
                                rotationDegrees = -1.5f,
                                backgroundColor = if (isComparingOriginal) colors.card else colors.accent,
                                textColor = if (isComparingOriginal) colors.textPrimary else colors.onAccent,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(10.dp)
                            )

                            NeoChip(
                                label = if (isComparingOriginal) "SHOW AFTER" else "COMPARE",
                                selected = isComparingOriginal,
                                onClick = { isComparingOriginal = !isComparingOriginal },
                                leadingIcon = Icons.Default.Compare,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                                    .testTag("blur_result_compare_button")
                            )
                        }
                    }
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
                                    val (exportBmp, shouldRecycle) = renderFullSizeExportBitmap(finalBmp)
                                    try {
                                        val saved = PhotoExtenderStorageHelper.saveBitmapToGallery(
                                            context = context,
                                            bitmap = exportBmp,
                                            format = config.outputFormat,
                                            jpgQuality = config.jpgQuality,
                                            fileNamePrefix = "GlassFinder_Cutout"
                                        )
                                        saved.onSuccess { showSnackbar("Saved to Gallery: $it") }
                                            .onFailure { errorMessage = "Save failed: ${it.localizedMessage ?: "Error"}" }
                                    } finally {
                                        if (shouldRecycle && !exportBmp.isRecycled) exportBmp.recycle()
                                    }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("blur_save_button")
                        )

                        NeoSecondaryButton(
                            text = "Share",
                            leadingIcon = Icons.Default.Share,
                            onClick = {
                                scope.launch {
                                    val (exportBmp, shouldRecycle) = renderFullSizeExportBitmap(finalBmp)
                                    try {
                                        val shared = PhotoExtenderStorageHelper.shareBitmap(
                                            context = context,
                                            bitmap = exportBmp,
                                            format = config.outputFormat,
                                            jpgQuality = config.jpgQuality,
                                            fileNamePrefix = "GlassFinder_Cutout"
                                        )
                                        shared.onFailure { errorMessage = "Share failed: ${it.localizedMessage ?: "Error"}" }
                                    } finally {
                                        if (shouldRecycle && !exportBmp.isRecycled) exportBmp.recycle()
                                    }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("blur_share_button")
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
                                .testTag("blur_result_format_button")
                        )

                        NeoSecondaryButton(
                            text = "Edit Again",
                            leadingIcon = Icons.Default.Edit,
                            onClick = {
                                isComparingOriginal = false
                                isResultMode = false
                            },
                            backgroundColor = colors.secondaryCard,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .testTag("blur_edit_again_button")
                        )
                    }
                }
            } else {
                // =============================================================
                // EDITOR VIEWPORT (keeps old preview visible while updating!)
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
                                    text = "PORTRAIT & CUTOUT AI",
                                    rotationDegrees = -2f,
                                    backgroundColor = colors.accent,
                                    textColor = colors.onAccent
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                NeoLeadingIconSquare(
                                    icon = Icons.Default.BlurOn,
                                    contentDescription = "Blur Background",
                                    size = 64.dp,
                                    iconSize = 32.dp,
                                    tintColor = colors.secondaryCard,
                                    iconColor = colors.textPrimary
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = "PICK A PHOTO FOR PORTRAIT MODE",
                                    style = NeoTextStyles.CardTitle.copy(fontSize = 17.sp),
                                    color = colors.textPrimary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Person (ML Kit instant offline) & Product (U-2-Net) cutouts with bokeh blur, colors, drop shadows & smart edge brushes.",
                                    style = NeoTextStyles.Subtitle,
                                    color = colors.textSecondary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 8.dp)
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
                                            .testTag("blur_pick_gallery_button")
                                    )
                                    NeoSecondaryButton(
                                        text = "Camera",
                                        leadingIcon = Icons.Default.CameraAlt,
                                        onClick = { requestCameraPhoto() },
                                        backgroundColor = colors.secondaryCard,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("blur_pick_camera_button")
                                    )
                                }
                            }
                        }
                    } else {
                        val previewImg = if (isComparingOriginal) {
                            sourceImageBitmap
                        } else {
                            renderedImageBitmap ?: sourceImageBitmap
                        }

                        BlurInteractivePreviewCanvas(
                            imageBitmap = previewImg,
                            imageWidth = sourceBitmap!!.width,
                            imageHeight = sourceBitmap!!.height,
                            zoom = previewZoom,
                            panX = previewPanX,
                            panY = previewPanY,
                            isBrushActive = activeTab == BlurDockTab.REFINE &&
                                refineTool != RefineBrushTool.NONE &&
                                !isComparingOriginal &&
                                activeMask != null,
                            brushRadiusImagePx = (14f + brushSizeNorm * 90f) *
                                (max(sourceBitmap!!.width, sourceBitmap!!.height) / 1000f).coerceIn(0.6f, 2.2f),
                            isRestoreBrush = refineTool == RefineBrushTool.RESTORE,
                            onTransform = { newZoom, newPanX, newPanY ->
                                previewZoom = newZoom
                                previewPanX = newPanX
                                previewPanY = newPanY
                            },
                            onStrokeStart = {
                                val mask = activeMask ?: return@BlurInteractivePreviewCanvas
                                brushUndoStack = (brushUndoStack + mask.manualOverride.copyOf()).takeLast(12)
                            },
                            onBrushPoint = { imgX, imgY, imgRadius ->
                                val mask = activeMask ?: return@BlurInteractivePreviewCanvas
                                val px = sourcePixels ?: return@BlurInteractivePreviewCanvas
                                BlurBackgroundEngine.applyBrushStroke(
                                    sourcePixels = px,
                                    width = mask.width,
                                    height = mask.height,
                                    maskBuffer = mask,
                                    centerX = imgX,
                                    centerY = imgY,
                                    radiusPx = imgRadius,
                                    isRestore = refineTool == RefineBrushTool.RESTORE,
                                    precision = refinePrecision,
                                    edgeDetail = config.edgeDetail
                                )
                                maskRevision++
                            },
                            onResetZoom = {
                                previewZoom = 1f
                                previewPanX = 0f
                                previewPanY = 0f
                            },
                            isComparingOriginal = isComparingOriginal,
                            onToggleCompare = { isComparingOriginal = !isComparingOriginal },
                            modifier = Modifier.fillMaxSize()
                        )

                        // Non-blocking "Updating..." floating chip over the live preview (no blocking dialog!)
                        val activeDl = modelState as? OnDeviceModelState.Downloading
                        if (isUpdatingSubject || activeDl != null) {
                            BlurNonBlockingStatusChip(
                                downloadingState = activeDl,
                                segmentProgress = segmentProgress,
                                elapsedSeconds = segmentElapsedSec,
                                showSlowPhoneWarning = isSlowPhoneWarning && activeDl == null,
                                onCancel = { cancelActiveSegmentation(revertSubject = true, showNotice = true) },
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 14.dp, start = 14.dp, end = 14.dp)
                            )
                        }
                    }
                }

                // =============================================================
                // COMPACT TABBED CONTROL DOCK (ZERO SCROLL)
                // =============================================================
                NeoCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 18.dp,
                    backgroundColor = colors.card,
                    contentPadding = PaddingValues(horizontal = 11.dp, vertical = 9.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        BlurDockTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            BlurCompactTabPill(
                                label = tab.label,
                                selected = selected,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    activeTab = tab
                                    if (tab != BlurDockTab.REFINE) {
                                        isComparingOriginal = false
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("blur_tab_${tab.name.lowercase()}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 86.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        when (activeTab) {
                            BlurDockTab.SUBJECT -> {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        BlurSubjectMode.entries.forEach { mode ->
                                            val isCached = maskCache.containsKey(mode)
                                            val isModelReady = when (mode) {
                                                BlurSubjectMode.PERSON -> true
                                                BlurSubjectMode.HD_HAIR -> registryState.isReady(OfflineModelId.MODNET_CUTOUT) ||
                                                    OnDeviceAiModelManager.isModelReadyCached(OnDeviceAiModel.MODNET_PERSON)
                                                BlurSubjectMode.PRODUCT -> registryState.isReady(OfflineModelId.U2NETP_OBJECT) ||
                                                    OnDeviceAiModelManager.isModelReadyCached(OnDeviceAiModel.U2NETP_PRODUCT)
                                            }
                                            val chipText = when {
                                                isCached -> "${mode.label} ✓"
                                                mode == BlurSubjectMode.HD_HAIR && !isModelReady -> "HD Hair · 25MB"
                                                mode == BlurSubjectMode.PRODUCT && !isModelReady -> "Object · 4.6MB"
                                                else -> mode.label
                                            }
                                            BlurCompactChoiceChip(
                                                label = chipText,
                                                selected = config.subjectMode == mode,
                                                onClick = {
                                                    if (config.subjectMode != mode) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        val prev = lastWorkingSubject
                                                        val bmp = sourceBitmap
                                                        if (bmp != null) {
                                                            runSegmentationInBackground(bmp, mode, prev)
                                                        } else {
                                                            config = config.copy(subjectMode = mode)
                                                            lastWorkingSubject = mode
                                                        }
                                                    }
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("blur_subject_${mode.name.lowercase()}")
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "EDGE DETAIL",
                                            style = NeoTextStyles.MonoSmall.copy(fontSize = 9.5.sp),
                                            color = colors.textSecondary
                                        )
                                        NeoFlatSlider(
                                            value = config.edgeDetail / 100f,
                                            onValueChange = { v ->
                                                config = config.copy(edgeDetail = (v * 100f).roundToInt().coerceIn(0, 100))
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("blur_edge_detail_slider")
                                        )
                                        Text(
                                            text = "${config.edgeDetail}",
                                            style = NeoTextStyles.MonoSmall.copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = colors.textPrimary,
                                            modifier = Modifier.width(30.dp),
                                            textAlign = TextAlign.End
                                        )
                                    }
                                }
                            }

                            BlurDockTab.BACKGROUND -> {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        BlurBackgroundMode.entries.forEach { bgMode ->
                                            BlurCompactChoiceChip(
                                                label = bgMode.label,
                                                selected = config.backgroundMode == bgMode,
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    config = config.copy(backgroundMode = bgMode)
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("blur_bg_${bgMode.name.lowercase()}")
                                            )
                                        }
                                    }

                                    when (config.backgroundMode) {
                                        BlurBackgroundMode.BLUR_PHOTO -> {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = "BLUR",
                                                    style = NeoTextStyles.MonoSmall.copy(fontSize = 9.5.sp),
                                                    color = colors.textSecondary
                                                )
                                                NeoFlatSlider(
                                                    value = config.blurStrength,
                                                    onValueChange = { v ->
                                                        config = config.copy(blurStrength = v.coerceIn(0f, 1f))
                                                    },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("blur_strength_slider")
                                                )
                                                Text(
                                                    text = "${(config.blurStrength * 100).roundToInt()}%",
                                                    style = NeoTextStyles.MonoSmall.copy(
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold
                                                    ),
                                                    color = colors.textPrimary,
                                                    modifier = Modifier.width(36.dp),
                                                    textAlign = TextAlign.End
                                                )
                                            }
                                        }

                                        BlurBackgroundMode.COLOUR -> {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                LazyRow(
                                                    modifier = Modifier.weight(1f),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    items(
                                                        items = PresetBgColors,
                                                        key = { it },
                                                        contentType = { "bg_color_swatch" }
                                                    ) { argb ->
                                                        val isSelected = config.backgroundColorArgb == argb
                                                        Box(
                                                            modifier = Modifier
                                                                .size(30.dp)
                                                                .clip(CircleShape)
                                                                .background(Color(argb))
                                                                .border(
                                                                    width = if (isSelected) 3.dp else 2.dp,
                                                                    color = if (isSelected) colors.accent else colors.border,
                                                                    shape = CircleShape
                                                                )
                                                                .clickable {
                                                                    config = config.copy(backgroundColorArgb = argb)
                                                                },
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            if (isSelected) {
                                                                Icon(
                                                                    imageVector = Icons.Default.Check,
                                                                    contentDescription = "Selected color",
                                                                    tint = if (argb == 0xFFF4EFE6.toInt() || argb == 0xFFE5E7EB.toInt()) NeoInkDark else Color.White,
                                                                    modifier = Modifier.size(14.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }

                                                BlurCompactChoiceChip(
                                                    label = "PICK",
                                                    selected = false,
                                                    onClick = { showColorPickerDialog = true },
                                                    modifier = Modifier.testTag("blur_custom_color_button")
                                                )
                                            }
                                        }

                                        BlurBackgroundMode.NONE -> {
                                            Text(
                                                text = "TRANSPARENT CUTOUT · BEST SAVED AS PNG",
                                                style = NeoTextStyles.MonoSmall.copy(fontSize = 9.5.sp),
                                                color = colors.textSecondary,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }

                                        BlurBackgroundMode.WHITE -> {
                                            Text(
                                                text = "PURE STUDIO WHITE BACKGROUND (#FFFFFF)",
                                                style = NeoTextStyles.MonoSmall.copy(fontSize = 9.5.sp),
                                                color = colors.textSecondary,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                            }

                            BlurDockTab.REFINE -> {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        BlurCompactChoiceChip(
                                            label = "ERASE",
                                            selected = refineTool == RefineBrushTool.ERASE,
                                            onClick = { refineTool = RefineBrushTool.ERASE },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("blur_brush_erase")
                                        )
                                        BlurCompactChoiceChip(
                                            label = "RESTORE",
                                            selected = refineTool == RefineBrushTool.RESTORE,
                                            onClick = { refineTool = RefineBrushTool.RESTORE },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("blur_brush_restore")
                                        )
                                        BlurCompactChoiceChip(
                                            label = if (refinePrecision == RefineBrushPrecision.SMART) "SMART" else "EXACT",
                                            selected = refinePrecision == RefineBrushPrecision.SMART,
                                            onClick = {
                                                refinePrecision = if (refinePrecision == RefineBrushPrecision.SMART) {
                                                    RefineBrushPrecision.EXACT
                                                } else {
                                                    RefineBrushPrecision.SMART
                                                }
                                            },
                                            modifier = Modifier
                                                .weight(0.95f)
                                                .testTag("blur_brush_mode_toggle")
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (brushUndoStack.isNotEmpty()) colors.secondaryCard else colors.switchOffTrack)
                                                .border(2.dp, colors.border, RoundedCornerShape(10.dp))
                                                .clickable(enabled = brushUndoStack.isNotEmpty()) {
                                                    val mask = activeMask ?: return@clickable
                                                    val prev = brushUndoStack.last()
                                                    brushUndoStack = brushUndoStack.dropLast(1)
                                                    System.arraycopy(prev, 0, mask.manualOverride, 0, prev.size)
                                                    maskRevision++
                                                }
                                                .testTag("blur_brush_undo"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Undo,
                                                contentDescription = "Undo brush stroke",
                                                tint = if (brushUndoStack.isNotEmpty()) colors.textPrimary else colors.textSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "BRUSH",
                                            style = NeoTextStyles.MonoSmall.copy(fontSize = 9.5.sp),
                                            color = colors.textSecondary
                                        )
                                        NeoFlatSlider(
                                            value = brushSizeNorm,
                                            onValueChange = { brushSizeNorm = it.coerceIn(0f, 1f) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("blur_brush_size_slider")
                                        )
                                        Text(
                                            text = "${(10 + brushSizeNorm * 90).roundToInt()}%",
                                            style = NeoTextStyles.MonoSmall.copy(
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = colors.textPrimary,
                                            modifier = Modifier.width(34.dp),
                                            textAlign = TextAlign.End
                                        )
                                    }
                                }
                            }

                            BlurDockTab.SHADOW -> {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "SUBJECT DROP SHADOW",
                                        style = NeoTextStyles.MonoSmall.copy(fontSize = 9.5.sp),
                                        color = colors.textSecondary
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        BlurShadowMode.entries.forEach { shMode ->
                                            BlurCompactChoiceChip(
                                                label = shMode.label,
                                                selected = config.shadowMode == shMode,
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    config = config.copy(shadowMode = shMode)
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("blur_shadow_${shMode.name.lowercase()}")
                                            )
                                        }
                                    }
                                }
                            }
                        }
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
                                .testTag("blur_output_options_button")
                        )

                        NeoPrimaryButton(
                            text = "Done & Export",
                            leadingIcon = Icons.Default.CheckCircle,
                            enabled = renderedBitmap != null && !isUpdatingSubject,
                            onClick = {
                                isComparingOriginal = false
                                isResultMode = true
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("blur_done_button")
                        )
                    }
                }
            }
        }
    }

    // Real Error Dialog with Retry (never silent)
    errorMessage?.let { msg ->
        AiErrorRetryDialog(
            title = "Blur Background Error",
            message = msg,
            onDismiss = {
                errorMessage = null
                failedSubjectForRetry = null
            },
            onRetry = {
                val retryMode = failedSubjectForRetry ?: config.subjectMode
                val bmp = sourceBitmap
                errorMessage = null
                failedSubjectForRetry = null
                if (bmp != null) {
                    runSegmentationInBackground(bmp, retryMode, lastWorkingSubject)
                }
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

    if (showColorPickerDialog) {
        NeoColorPickerDialog(
            initialColorArgb = config.backgroundColorArgb,
            onDismiss = { showColorPickerDialog = false },
            onApply = { newArgb ->
                config = config.copy(
                    backgroundMode = BlurBackgroundMode.COLOUR,
                    backgroundColorArgb = newArgb
                )
                showColorPickerDialog = false
            }
        )
    }
}

/**
 * Non-blocking compact Neo-Brutalist "Updating..." chip overlay shown over the existing preview
 * while switching Person <-> Product or downloading a subject model. Includes live stage,
 * progress segments, 20s slow-phone alert, and an instant Cancel button.
 */
@Composable
private fun BlurNonBlockingStatusChip(
    downloadingState: OnDeviceModelState.Downloading?,
    segmentProgress: BlurSegmentProgress,
    elapsedSeconds: Long,
    showSlowPhoneWarning: Boolean,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .neoHardShadow(
                cornerRadius = 14.dp,
                shadowColor = colors.shadow,
                offsetX = 2.5.dp,
                offsetY = 3.dp
            )
            .clip(shape)
            .background(colors.card.copy(alpha = 0.96f))
            .border(NeoDimens.BorderWidth, colors.border, shape)
            .padding(horizontal = 12.dp, vertical = 9.dp)
            .testTag("blur_updating_chip")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val headline = if (downloadingState != null) {
                        val pct = (downloadingState.progress * 100f).roundToInt().coerceIn(0, 100)
                        "UPDATING… DOWNLOADING $pct%"
                    } else if (showSlowPhoneWarning) {
                        "STILL WORKING, SLOW PHONE (${formatDurationSec(elapsedSeconds)})"
                    } else {
                        "UPDATING… ${segmentProgress.stageName}"
                    }
                    Text(
                        text = headline,
                        style = NeoTextStyles.MonoSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        color = if (showSlowPhoneWarning) colors.accent else colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    val subline = if (downloadingState != null) {
                        "${OnDeviceAiModelManager.formatMegabytes(downloadingState.downloadedBytes)} / ${OnDeviceAiModelManager.formatMegabytes(downloadingState.totalBytes)}"
                    } else {
                        "${segmentProgress.backendLabel} · ${formatDurationSec(elapsedSeconds)}"
                    }
                    Text(
                        text = subline,
                        style = NeoTextStyles.MonoSmall.copy(fontSize = 8.5.sp),
                        color = colors.textSecondary,
                        maxLines = 1
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.secondaryCard)
                        .border(2.dp, colors.border, RoundedCornerShape(8.dp))
                        .clickable(onClick = onCancel)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                        .testTag("blur_cancel_update_button")
                ) {
                    Text(
                        text = "CANCEL",
                        style = NeoTextStyles.MonoSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                }
            }

            val frac = downloadingState?.progress ?: segmentProgress.fraction
            NeoProgressSegments(
                totalSegments = 10,
                filledSegments = (frac * 10f).roundToInt().coerceIn(1, 10),
                segmentHeight = 7.dp,
                spacing = 4.dp
            )
        }
    }
}

@Composable
private fun BlurInteractivePreviewCanvas(
    imageBitmap: ImageBitmap,
    imageWidth: Int,
    imageHeight: Int,
    zoom: Float,
    panX: Float,
    panY: Float,
    isBrushActive: Boolean,
    brushRadiusImagePx: Float,
    isRestoreBrush: Boolean,
    onTransform: (Float, Float, Float) -> Unit,
    onStrokeStart: () -> Unit,
    onBrushPoint: (Float, Float, Float) -> Unit,
    onResetZoom: () -> Unit,
    isComparingOriginal: Boolean,
    onToggleCompare: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val curZoom by rememberUpdatedState(zoom)
    val curPanX by rememberUpdatedState(panX)
    val curPanY by rememberUpdatedState(panY)
    val curBrushActive by rememberUpdatedState(isBrushActive)
    val curBrushRadius by rememberUpdatedState(brushRadiusImagePx)
    val curOnTransform by rememberUpdatedState(onTransform)
    val curOnStrokeStart by rememberUpdatedState(onStrokeStart)
    val curOnBrushPoint by rememberUpdatedState(onBrushPoint)

    var activeTouchScreenPos by remember { mutableStateOf<Offset?>(null) }

    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(colors.secondaryCard)
            .border(NeoDimens.BorderWidth, colors.border, RoundedCornerShape(20.dp))
            .padding(8.dp)
    ) {
        val viewportW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val viewportH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val baseFitScale = min(viewportW / imageWidth.toFloat().coerceAtLeast(1f), viewportH / imageHeight.toFloat().coerceAtLeast(1f))

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(12.dp))
                .border(2.dp, colors.border, RoundedCornerShape(12.dp))
                .pointerInput(imageWidth, imageHeight, viewportW, viewportH) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        var strokeStarted = false
                        var multiTouchSeen = false

                        fun mapScreenToImage(pt: Offset): Pair<Float, Float> {
                            val totalScale = baseFitScale * curZoom
                            val drawnW = imageWidth * totalScale
                            val drawnH = imageHeight * totalScale
                            val left = (viewportW - drawnW) * 0.5f + curPanX
                            val top = (viewportH - drawnH) * 0.5f + curPanY
                            val imgX = (pt.x - left) / totalScale
                            val imgY = (pt.y - top) / totalScale
                            return imgX to imgY
                        }

                        if (curBrushActive) {
                            curOnStrokeStart()
                            strokeStarted = true
                            activeTouchScreenPos = firstDown.position
                            val (ix, iy) = mapScreenToImage(firstDown.position)
                            if (ix in 0f..imageWidth.toFloat() && iy in 0f..imageHeight.toFloat()) {
                                curOnBrushPoint(ix, iy, curBrushRadius)
                            }
                        }

                        while (true) {
                            val event = awaitPointerEvent()
                            val activePointers = event.changes.filter { it.pressed }
                            if (activePointers.isEmpty()) break

                            if (activePointers.size >= 2 || !curBrushActive) {
                                if (activePointers.size >= 2) {
                                    multiTouchSeen = true
                                    activeTouchScreenPos = null
                                }
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                if (zoomChange != 1f || panChange != Offset.Zero) {
                                    val nextZoom = (curZoom * zoomChange).coerceIn(1f, 5f)
                                    val maxPanX = (viewportW * (nextZoom - 1f) * 0.65f)
                                    val maxPanY = (viewportH * (nextZoom - 1f) * 0.65f)
                                    val nextPanX = if (nextZoom <= 1.01f) 0f else (curPanX + panChange.x).coerceIn(-maxPanX, maxPanX)
                                    val nextPanY = if (nextZoom <= 1.01f) 0f else (curPanY + panChange.y).coerceIn(-maxPanY, maxPanY)
                                    curOnTransform(nextZoom, nextPanX, nextPanY)
                                    event.changes.forEach { it.consume() }
                                }
                            } else if (curBrushActive && !multiTouchSeen) {
                                val change = activePointers.first()
                                activeTouchScreenPos = change.position
                                if (!strokeStarted) {
                                    curOnStrokeStart()
                                    strokeStarted = true
                                }
                                val (ix, iy) = mapScreenToImage(change.position)
                                if (ix in 0f..imageWidth.toFloat() && iy in 0f..imageHeight.toFloat()) {
                                    curOnBrushPoint(ix, iy, curBrushRadius)
                                }
                                change.consume()
                            }
                        }
                        activeTouchScreenPos = null
                    }
                }
                .testTag("blur_preview_canvas")
        ) {
            CheckerboardCanvas(modifier = Modifier.fillMaxSize())

            Image(
                bitmap = imageBitmap,
                contentDescription = if (isComparingOriginal) "Original photo" else "Portrait preview",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .graphicsLayer {
                        translationX = panX
                        translationY = panY
                        scaleX = zoom
                        scaleY = zoom
                    }
            )

            val brushAccent = if (isRestoreBrush) AccentGreen else colors.accent
            Canvas(modifier = Modifier.fillMaxSize()) {
                val totalScale = baseFitScale * zoom
                clipRect {
                    activeTouchScreenPos?.let { pos ->
                        val screenRadius = (brushRadiusImagePx * totalScale).coerceAtLeast(6f)
                        drawCircle(
                            color = brushAccent.copy(alpha = 0.25f),
                            radius = screenRadius,
                            center = pos
                        )
                        drawCircle(
                            color = brushAccent,
                            radius = screenRadius,
                            center = pos,
                            style = Stroke(width = 2.5.dp.toPx())
                        )
                    }
                }
            }

            if (zoom > 1.03f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.selectedChipBg)
                        .border(1.5.dp, colors.border, RoundedCornerShape(8.dp))
                        .clickable { onResetZoom() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "RESET ${(zoom * 100).roundToInt()}%",
                        style = NeoTextStyles.MonoSmall.copy(fontSize = 8.5.sp),
                        color = colors.selectedChipText
                    )
                }
            } else if (isBrushActive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.card.copy(alpha = 0.92f))
                        .border(1.5.dp, colors.border, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "1-FINGER PAINT · 2-FINGER ZOOM",
                        style = NeoTextStyles.MonoSmall.copy(fontSize = 8.sp),
                        color = colors.textPrimary
                    )
                }
            }

            NeoChip(
                label = if (isComparingOriginal) "BEFORE" else "COMPARE",
                selected = isComparingOriginal,
                onClick = onToggleCompare,
                leadingIcon = Icons.Default.Compare,
                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .testTag("blur_editor_compare_button")
            )
        }
    }
}

@Composable
fun CheckerboardCanvas(modifier: Modifier = Modifier) {
    val light = Color(0xFFE6E1D6)
    val dark = Color(0xFFC8C1B4)
    Canvas(modifier = modifier) {
        val cell = 12.dp.toPx()
        val cols = (size.width / cell).toInt() + 1
        val rows = (size.height / cell).toInt() + 1
        for (r in 0..rows) {
            for (c in 0..cols) {
                drawRect(
                    color = if ((r + c) % 2 == 0) light else dark,
                    topLeft = Offset(c * cell, r * cell),
                    size = Size(cell, cell)
                )
            }
        }
    }
}

@Composable
private fun BlurCompactTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(32.dp)
            .clip(shape)
            .background(if (selected) colors.accent else colors.secondaryCard)
            .border(2.dp, colors.border, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = NeoTextStyles.MonoSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
            color = if (selected) colors.onAccent else colors.textPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun BlurCompactChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(34.dp)
            .padding(end = 1.5.dp, bottom = 2.dp)
            .neoHardShadow(
                cornerRadius = 10.dp,
                shadowColor = colors.shadow,
                offsetX = 1.5.dp,
                offsetY = 2.dp,
                visible = !selected
            )
            .clip(shape)
            .background(if (selected) colors.selectedChipBg else colors.secondaryCard)
            .border(2.dp, colors.border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = NeoTextStyles.MonoSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
            color = if (selected) colors.selectedChipText else colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SimpleFormatOptionsDialog(
    initialFormat: ExtenderOutputFormat,
    initialQuality: Int,
    onDismiss: () -> Unit,
    onApply: (ExtenderOutputFormat, Int) -> Unit
) {
    val colors = NeoTheme.colors
    var format by remember { mutableStateOf(initialFormat) }
    var quality by remember { mutableStateOf(initialQuality) }

    NeoDialogContainer(
        onDismissRequest = onDismiss,
        title = "Output Format",
        badgeText = "EXPORT",
        icon = Icons.Default.Tune
    ) {
        Text(
            text = "FORMAT",
            style = NeoTextStyles.MonoSmall,
            color = colors.textSecondary,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ExtenderOutputFormat.entries.forEach { fmt ->
                NeoChip(
                    label = fmt.label,
                    selected = format == fmt,
                    onClick = { format = fmt },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (format == ExtenderOutputFormat.JPG) {
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "JPG QUALITY",
                    style = NeoTextStyles.MonoSmall,
                    color = colors.textSecondary
                )
                Text(
                    text = "$quality%",
                    style = NeoTextStyles.MonoSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            NeoFlatSlider(
                value = ((quality - 50) / 50f).coerceIn(0f, 1f),
                onValueChange = { v -> quality = (50 + (v * 50f).roundToInt()).coerceIn(50, 100) },
                modifier = Modifier.fillMaxWidth()
            )
        }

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
                text = "Apply",
                onClick = { onApply(format, quality) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
internal fun NeoColorPickerDialog(
    initialColorArgb: Int,
    onDismiss: () -> Unit,
    onApply: (Int) -> Unit
) {
    val colors = NeoTheme.colors
    var r by remember { mutableStateOf(((initialColorArgb ushr 16) and 0xFF) / 255f) }
    var g by remember { mutableStateOf(((initialColorArgb ushr 8) and 0xFF) / 255f) }
    var b by remember { mutableStateOf((initialColorArgb and 0xFF) / 255f) }

    val rInt = (r * 255f).roundToInt().coerceIn(0, 255)
    val gInt = (g * 255f).roundToInt().coerceIn(0, 255)
    val bInt = (b * 255f).roundToInt().coerceIn(0, 255)
    val currentArgb = AndroidColor.rgb(rInt, gInt, bInt)
    val hexString = String.format("#%02X%02X%02X", rInt, gInt, bInt)

    NeoDialogContainer(
        onDismissRequest = onDismiss,
        title = "Pick Colour",
        badgeText = hexString,
        icon = Icons.Default.Palette
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(currentArgb))
                .border(NeoDimens.BorderWidth, colors.border, RoundedCornerShape(14.dp))
        )

        Spacer(modifier = Modifier.height(14.dp))

        ColorChannelSliderRow("RED", rInt, r) { r = it }
        Spacer(modifier = Modifier.height(6.dp))
        ColorChannelSliderRow("GREEN", gInt, g) { g = it }
        Spacer(modifier = Modifier.height(6.dp))
        ColorChannelSliderRow("BLUE", bInt, b) { b = it }

        Spacer(modifier = Modifier.height(16.dp))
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
                text = "Use Colour",
                onClick = { onApply(currentArgb) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ColorChannelSliderRow(
    label: String,
    valueInt: Int,
    fraction: Float,
    onChange: (Float) -> Unit
) {
    val colors = NeoTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = NeoTextStyles.MonoSmall.copy(fontSize = 9.5.sp),
            color = colors.textSecondary,
            modifier = Modifier.width(46.dp)
        )
        NeoFlatSlider(
            value = fraction,
            onValueChange = onChange,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "$valueInt",
            style = NeoTextStyles.MonoSmall.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
            color = colors.textPrimary,
            modifier = Modifier.width(30.dp),
            textAlign = TextAlign.End
        )
    }
}
