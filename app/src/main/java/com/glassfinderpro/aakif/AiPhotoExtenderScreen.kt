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
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AlignHorizontalLeft
import androidx.compose.material.icons.automirrored.filled.AlignHorizontalRight
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min
import kotlin.math.roundToInt

private data class ExtenderHistorySnapshot(
    val sourceBitmap: Bitmap,
    val config: ExtenderConfig
)

/**
 * Full-screen, non-scrolling Neo-Brutalist AI Photo Extender tool powered by offline MI-GAN ONNX.
 */
@Composable
fun AiPhotoExtenderScreen(
    showSnackbar: (String) -> Unit,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val colors = NeoTheme.colors

    val modelState by MiganModelManager.state.collectAsState()
    val registryState by OfflineModelManager.registryState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        OnDeviceAiModelManager.initStatusOnceAsync(context)
        OfflineModelManager.initOnceAsync(context)
        MiganModelManager.warmupSessionInBackground(context)
    }

    var sourceUri by remember { mutableStateOf<Uri?>(null) }
    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var resultBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var resultRouteBadge by remember { mutableStateOf("") }
    var isResultMode by remember { mutableStateOf(false) }
    var undoStack by remember { mutableStateOf<List<ExtenderHistorySnapshot>>(emptyList()) }

    var config by remember { mutableStateOf(ExtenderConfig()) }
    var isProcessing by remember { mutableStateOf(false) }
    var processingLabel by remember { mutableStateOf("") }
    var activeExtendJob by remember { mutableStateOf<Job?>(null) }
    var activeCancelFlag by remember { mutableStateOf<AtomicBoolean?>(null) }
    var showOutputOptionsDialog by remember { mutableStateOf(false) }
    var showCustomRatioDialog by remember { mutableStateOf(false) }
    var isComparingOriginal by remember { mutableStateOf(false) }
    var isEyedropperActive by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val liveRouteSummary = remember(sourceBitmap, config, registryState) {
        InpaintingEngine.inspectExtenderRoute(sourceBitmap, config, registryState)
    }

    fun cancelActiveExtension(showNotice: Boolean = true) {
        activeCancelFlag?.set(true)
        activeCancelFlag = null
        activeExtendJob?.cancel()
        activeExtendJob = null
        OfflineModelManager.cancelDownload(context, OfflineModelId.LAMA_INT8)
        OfflineModelManager.cancelDownload(context, OfflineModelId.LAMA_FP32)
        OfflineModelManager.cancelDownload(context, OfflineModelId.MIGAN_512)
        MiganModelManager.cancelDownload()
        isProcessing = false
        if (showNotice) {
            showSnackbar("Extension cancelled")
        }
    }

    val sourceImageBitmap: ImageBitmap? = remember(sourceBitmap) {
        sourceBitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }
    val resultImageBitmap: ImageBitmap? = remember(resultBitmap) {
        resultBitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

    fun safeRecycleBitmaps(vararg bitmaps: Bitmap?, keep: Set<Bitmap?> = emptySet()) {
        val recycled = HashSet<Bitmap>()
        bitmaps.forEach { bmp ->
            if (bmp != null && bmp !in keep && !bmp.isRecycled && recycled.add(bmp)) {
                bmp.recycle()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val all = buildList {
                sourceBitmap?.let { add(it) }
                resultBitmap?.let { add(it) }
                undoStack.forEach { add(it.sourceBitmap) }
            }
            all.distinct().forEach { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
    }

    fun loadPickedUri(uri: Uri) {
        cancelActiveExtension(showNotice = false)
        scope.launch {
            isProcessing = true
            processingLabel = "LOADING PHOTO..."
            // Load downsampled 1080px photo for smooth interactive preview
            val decoded = PhotoExtenderStorageHelper.decodeBitmapFromUri(context, uri, maxDimension = 1080)
            isProcessing = false
            if (decoded != null) {
                val oldSource = sourceBitmap
                val oldResult = resultBitmap
                val oldUndo = undoStack
                sourceUri = uri
                sourceBitmap = decoded
                resultBitmap = null
                isResultMode = false
                undoStack = emptyList()
                config = config.copy(placement = ExtenderPlacement())
                safeRecycleBitmaps(
                    oldSource,
                    oldResult,
                    *oldUndo.map { it.sourceBitmap }.toTypedArray(),
                    keep = setOf(decoded)
                )
            } else {
                showSnackbar("Could not open selected photo.")
            }
        }
    }

    // Zero-permission Android Photo Picker
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            loadPickedUri(uri)
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            loadPickedUri(uri)
        }
    }

    fun launchCameraCapture() {
        try {
            val uri = PhotoExtenderStorageHelper.createTempCameraUri(context)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        } catch (_: Exception) {
            showSnackbar("Could not open camera.")
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            showSnackbar("Camera permission is required to take a photo.")
        }
    }

    fun requestCameraPhoto() {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            launchCameraCapture()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun requestGalleryPhoto() {
        galleryLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    fun runAiExtension() {
        val src = sourceBitmap ?: return
        if (isProcessing) return
        isEyedropperActive = false
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)

        val flag = AtomicBoolean(false)
        activeCancelFlag = flag
        isProcessing = true
        processingLabel = liveRouteSummary.routeBadge.uppercase()

        activeExtendJob = scope.launch {
            var fullResTemp: Bitmap? = null
            try {
                // Decode full-size source only for final AI output when target maxLongSidePx > preview (1080px)
                val uriForFull = sourceUri
                val inputForAi = if (uriForFull != null && config.maxLongSidePx > 1080) {
                    PhotoExtenderStorageHelper.decodeBitmapFromUri(
                        context = context,
                        uri = uriForFull,
                        maxDimension = config.maxLongSidePx
                    )?.also { fullResTemp = it } ?: src
                } else {
                    src
                }

                val extResult = InpaintingEngine.extendPhotoWithRoute(
                    context = context,
                    sourceBitmap = inputForAi,
                    config = config,
                    cancelFlag = flag,
                    onStageUpdate = { stage ->
                        if (!flag.get()) processingLabel = stage
                    }
                )
                if (flag.get()) {
                    if (!extResult.bitmap.isRecycled) extResult.bitmap.recycle()
                    return@launch
                }
                val extended = extResult.bitmap
                val previousResult = resultBitmap
                undoStack = undoStack + ExtenderHistorySnapshot(sourceBitmap = src, config = config)
                resultBitmap = extended
                resultRouteBadge = extResult.routeBadge
                isResultMode = true
                isComparingOriginal = false
                if (previousResult != null && previousResult !== src && previousResult !== extended &&
                    undoStack.none { it.sourceBitmap === previousResult } && !previousResult.isRecycled
                ) {
                    previousResult.recycle()
                }
            } catch (_: CancellationException) {
                // Cancelled cleanly by user
            } catch (e: Exception) {
                if (!flag.get()) {
                    showSnackbar("Extension failed: ${e.localizedMessage ?: "Unknown error"}")
                }
            } finally {
                if (fullResTemp != null && fullResTemp !== src && !fullResTemp!!.isRecycled) {
                    fullResTemp!!.recycle()
                }
                if (activeCancelFlag === flag) {
                    isProcessing = false
                    activeExtendJob = null
                    activeCancelFlag = null
                }
            }
        }
    }

    val activeOfflineDlEntry = remember(registryState) {
        listOf(OfflineModelId.LAMA_FP32, OfflineModelId.LAMA_INT8, OfflineModelId.MIGAN_512)
            .firstNotNullOfOrNull { id ->
                (registryState.statusOf(id) as? OfflineModelStatus.Downloading)?.let { id to it }
            }
    }

    BackHandler {
        when {
            isProcessing || modelState is MiganModelState.Downloading || activeOfflineDlEntry != null -> {
                cancelActiveExtension(showNotice = true)
            }
            isResultMode -> isResultMode = false
            else -> onBackClick()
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
            // HEADER BAR (Compact, fixed, zero scroll)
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
                        if (isResultMode) {
                            isResultMode = false
                        } else {
                            onBackClick()
                        }
                    },
                    size = 40.dp,
                    iconSize = 19.dp,
                    modifier = Modifier.testTag("extender_back_button")
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (isResultMode) "AI RESULT" else "AI PHOTO EXTENDER",
                        style = NeoTextStyles.ScreenTitle.copy(fontSize = 16.5.sp),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitleText = when {
                        activeOfflineDlEntry != null -> {
                            val pct = (activeOfflineDlEntry.second.progress * 100f).roundToInt().coerceIn(0, 100)
                            "DOWNLOADING ${activeOfflineDlEntry.first.displayName.uppercase()} $pct%"
                        }
                        modelState is MiganModelState.Downloading -> {
                            "DOWNLOADING ${((modelState as MiganModelState.Downloading).progress * 100).roundToInt()}%"
                        }
                        sourceBitmap != null -> liveRouteSummary.routeBadge.uppercase()
                        OfflineModelManager.bestReadyInpaintModelCached() != null ->
                            "OFFLINE ${OfflineModelManager.bestReadyInpaintModelCached()!!.displayName.uppercase()}"
                        else -> "SMART OFFLINE ROUTER · 100% ON-DEVICE"
                    }
                    Text(
                        text = subtitleText,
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
                            modifier = Modifier.testTag("extender_swap_gallery_button")
                        )
                        NeoIconButton(
                            icon = Icons.Default.CameraAlt,
                            contentDescription = "Take photo with camera",
                            onClick = { requestCameraPhoto() },
                            size = 40.dp,
                            iconSize = 18.dp,
                            modifier = Modifier.testTag("extender_swap_camera_button")
                        )
                    } else {
                        NeoIconButton(
                            icon = Icons.Default.Tune,
                            contentDescription = "Output options",
                            onClick = { showOutputOptionsDialog = true },
                            size = 40.dp,
                            iconSize = 18.dp,
                            modifier = Modifier.testTag("extender_options_top_button")
                        )
                    }
                }
            }

            // =================================================================
            // MAIN VIEWPORT (Result Mode vs Editor Mode) — NO SCROLL
            // =================================================================
            if (isResultMode && resultImageBitmap != null && resultBitmap != null) {
                val resBmp = resultBitmap!!
                val displayImg = if (isComparingOriginal && sourceImageBitmap != null) {
                    sourceImageBitmap
                } else {
                    resultImageBitmap
                }

                // Result Canvas Card taking all remaining space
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
                                .background(colors.background)
                                .border(2.dp, colors.border, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = displayImg,
                                contentDescription = if (isComparingOriginal) "Original photo" else "Extended AI photo",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )

                            // Top-left dimensions badge
                            NeoStickerLabel(
                                text = if (isComparingOriginal) "ORIGINAL" else "${resBmp.width}×${resBmp.height} · ${config.outputFormat.label}",
                                rotationDegrees = -1.5f,
                                backgroundColor = if (isComparingOriginal) colors.card else colors.accent,
                                textColor = if (isComparingOriginal) colors.textPrimary else colors.onAccent,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(10.dp)
                            )

                            if (!isComparingOriginal && resultRouteBadge.isNotBlank()) {
                                NeoStickerLabel(
                                    text = resultRouteBadge.uppercase(),
                                    rotationDegrees = 1.2f,
                                    backgroundColor = colors.card,
                                    textColor = colors.textPrimary,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(10.dp)
                                )
                            }

                            // Bottom-right toggle compare button
                            NeoChip(
                                label = if (isComparingOriginal) "SHOW AI" else "COMPARE",
                                selected = isComparingOriginal,
                                onClick = { isComparingOriginal = !isComparingOriginal },
                                leadingIcon = Icons.Default.Compare,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                                    .testTag("extender_compare_button")
                            )
                        }
                    }
                }

                // Result Action Dock (2x2 Neo-Brutalist buttons)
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
                                        jpgQuality = config.jpgQuality
                                    )
                                    saved.onSuccess { name ->
                                        showSnackbar("Saved to Gallery: $name")
                                    }.onFailure { err ->
                                        showSnackbar("Save failed: ${err.localizedMessage ?: "Error"}")
                                    }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("extender_save_button")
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
                                        jpgQuality = config.jpgQuality
                                    )
                                    shared.onFailure { err ->
                                        showSnackbar("Share failed: ${err.localizedMessage ?: "Error"}")
                                    }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("extender_share_button")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NeoSecondaryButton(
                            text = "Edit Again",
                            leadingIcon = Icons.Default.Edit,
                            onClick = {
                                // Use the extended result as the new working photo so user can refine/extend further
                                sourceUri = null
                                sourceBitmap = resBmp
                                config = config.copy(placement = ExtenderPlacement(extraRoom = 0.2f))
                                isResultMode = false
                            },
                            backgroundColor = colors.secondaryCard,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("extender_edit_again_button")
                        )

                        NeoSecondaryButton(
                            text = "Undo",
                            leadingIcon = Icons.AutoMirrored.Filled.Undo,
                            enabled = undoStack.isNotEmpty(),
                            onClick = {
                                if (undoStack.isNotEmpty()) {
                                    val previous = undoStack.last()
                                    undoStack = undoStack.dropLast(1)
                                    sourceBitmap = previous.sourceBitmap
                                    config = previous.config
                                    resultBitmap = null
                                    isResultMode = false
                                    showSnackbar("Reverted to previous step")
                                }
                            },
                            backgroundColor = colors.secondaryCard,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("extender_undo_button")
                        )
                    }
                }
            } else {
                // =============================================================
                // EDITOR MODE (Live Preview + Compact Fixed Control Dock)
                // =============================================================
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    if (sourceImageBitmap == null || sourceBitmap == null) {
                        // Empty State Card: Pick photo from Gallery or Camera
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
                                    text = "100% ON-DEVICE AI",
                                    rotationDegrees = -2f,
                                    backgroundColor = colors.accent,
                                    textColor = colors.onAccent
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                NeoLeadingIconSquare(
                                    icon = Icons.Default.AutoFixHigh,
                                    contentDescription = "AI Photo Extender",
                                    size = 64.dp,
                                    iconSize = 32.dp,
                                    tintColor = colors.secondaryCard,
                                    iconColor = colors.textPrimary
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = "PICK A PHOTO TO EXTEND",
                                    style = NeoTextStyles.CardTitle.copy(fontSize = 18.sp),
                                    color = colors.textPrimary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Drag, pinch to zoom, add extra room up to 2x, and expand borders offline with MI-GAN.",
                                    style = NeoTextStyles.Subtitle,
                                    color = colors.textSecondary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp)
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
                                            .testTag("extender_pick_gallery_button")
                                    )
                                    NeoSecondaryButton(
                                        text = "Camera",
                                        leadingIcon = Icons.Default.CameraAlt,
                                        onClick = { requestCameraPhoto() },
                                        backgroundColor = colors.secondaryCard,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("extender_pick_camera_button")
                                    )
                                }
                            }
                        }
                    } else {
                        // Interactive Live Preview Canvas
                        LiveExtenderPreviewCanvas(
                            imageBitmap = sourceImageBitmap,
                            photoBitmap = sourceBitmap!!,
                            photoW = sourceBitmap!!.width,
                            photoH = sourceBitmap!!.height,
                            config = config,
                            isEyedropperActive = isEyedropperActive,
                            onEyedropperToggle = { isEyedropperActive = !isEyedropperActive },
                            onColorPicked = { pickedArgb ->
                                isEyedropperActive = false
                                config = config.copy(
                                    fillMode = ExtenderFillMode.SAME_COLOR,
                                    customPickedColorArgb = pickedArgb
                                )
                            },
                            onClearPickedColor = {
                                config = config.copy(customPickedColorArgb = null)
                            },
                            onPlacementChange = { updated ->
                                config = config.copy(placement = updated)
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                // =============================================================
                // COMPACT CONTROL DOCK (No scroll — strictly sized rows)
                // =============================================================
                NeoCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 18.dp,
                    backgroundColor = colors.card,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    // 1. Shape Chips Strip (16:9, 9:16, 1:1, 4:5, 3:1, 4:3, 3:4, 21:9, Custom W:H)
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(
                            items = ExtenderAspectPreset.entries,
                            key = { it.id },
                            contentType = { "aspect_preset_chip" }
                        ) { preset ->
                            val isSelected = config.aspectPreset == preset
                            val chipLabel = if (preset == ExtenderAspectPreset.CUSTOM) {
                                val cw = formatRatioNum(config.customW)
                                val ch = formatRatioNum(config.customH)
                                if (isSelected) "CUSTOM $cw:$ch" else "CUSTOM W:H"
                            } else {
                                preset.label
                            }

                            CompactNeoPill(
                                label = chipLabel,
                                selected = isSelected,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (preset == ExtenderAspectPreset.CUSTOM) {
                                        showCustomRatioDialog = true
                                    } else {
                                        config = config.copy(
                                            aspectPreset = preset,
                                            placement = config.placement.copy(
                                                offsetXFraction = 0f,
                                                offsetYFraction = 0f
                                            )
                                        )
                                    }
                                },
                                modifier = Modifier.testTag("shape_chip_${preset.id}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // 2. Quick Align Row: Left, Center, Right, Top, Bottom
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val alignItems = listOf(
                            Triple(QuickAlignMode.LEFT, "LEFT", Icons.AutoMirrored.Filled.AlignHorizontalLeft),
                            Triple(QuickAlignMode.CENTER, "CENTER", Icons.Default.FilterCenterFocus),
                            Triple(QuickAlignMode.RIGHT, "RIGHT", Icons.AutoMirrored.Filled.AlignHorizontalRight),
                            Triple(QuickAlignMode.TOP, "TOP", Icons.Default.AlignVerticalTop),
                            Triple(QuickAlignMode.BOTTOM, "BOTTOM", Icons.Default.AlignVerticalBottom)
                        )
                        alignItems.forEach { (mode, label, icon) ->
                            CompactAlignButton(
                                label = label,
                                icon = icon,
                                enabled = sourceBitmap != null,
                                onClick = {
                                    val bmp = sourceBitmap ?: return@CompactAlignButton
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val aligned = MiganPhotoExtenderEngine.applyQuickAlign(
                                        mode = mode,
                                        targetRatio = config.targetAspectRatio,
                                        photoW = bmp.width,
                                        photoH = bmp.height,
                                        current = config.placement
                                    )
                                    config = config.copy(placement = aligned)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("align_${label.lowercase()}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // 3. Extra Room Slider (0 - 100%)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "EXTRA ROOM",
                            style = NeoTextStyles.MonoSmall.copy(fontSize = 10.sp),
                            color = colors.textSecondary
                        )
                        NeoFlatSlider(
                            value = config.placement.extraRoom,
                            onValueChange = { newVal ->
                                config = config.copy(
                                    placement = config.placement.copy(extraRoom = newVal.coerceIn(0f, 1f))
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("extra_room_slider")
                        )
                        Text(
                            text = "${(config.placement.extraRoom * 100).roundToInt()}%",
                            style = NeoTextStyles.MonoSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.textPrimary,
                            modifier = Modifier.width(38.dp),
                            textAlign = TextAlign.End
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // 4. Fill Mode Pills: Auto, Same Color, Texture, Blur Edge, LaMa HD, MI-GAN
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(
                            items = ExtenderFillMode.entries,
                            key = { it.id },
                            contentType = { "fill_mode_pill" }
                        ) { mode ->
                            val selected = config.fillMode == mode
                            val pillLabel = when (mode) {
                                ExtenderFillMode.LAMA_HD -> {
                                    if (registryState.isReady(OfflineModelId.LAMA_INT8) || registryState.isReady(OfflineModelId.LAMA_FP32)) {
                                        "LAMA HD"
                                    } else {
                                        "LAMA HD · 62MB"
                                    }
                                }
                                ExtenderFillMode.MI_GAN -> {
                                    if (registryState.isReady(OfflineModelId.MIGAN_512) || MiganModelManager.isModelReadyCached()) {
                                        "MI-GAN"
                                    } else {
                                        "MI-GAN · 27MB"
                                    }
                                }
                                else -> mode.label.uppercase()
                            }
                            CompactNeoPill(
                                label = pillLabel,
                                selected = selected,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (mode != ExtenderFillMode.SAME_COLOR) {
                                        isEyedropperActive = false
                                    }
                                    config = config.copy(fillMode = mode)
                                },
                                modifier = Modifier.testTag("extender_fill_mode_${mode.id}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // 5. Bottom Action Row: Output Options + Primary "Extend with AI" Button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val formatSummary = if (config.outputFormat == ExtenderOutputFormat.JPG) {
                            "JPG ${config.jpgQuality}%\n${config.maxLongSidePx}PX"
                        } else {
                            "PNG\n${config.maxLongSidePx}PX"
                        }

                        CompactOutputSummaryButton(
                            summary = formatSummary,
                            onClick = { showOutputOptionsDialog = true },
                            modifier = Modifier.testTag("extender_output_options_button")
                        )

                        NeoPrimaryButton(
                            text = "Extend with AI",
                            leadingIcon = Icons.Default.AutoFixHigh,
                            enabled = sourceBitmap != null && !isProcessing,
                            onClick = { runAiExtension() },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("extender_run_ai_button")
                        )
                    }
                }
            }
        }

        // =====================================================================
        // DOWNLOAD / INFERENCE PROGRESS OVERLAY
        // =====================================================================
        val activeDownload = modelState as? MiganModelState.Downloading
        if (activeOfflineDlEntry != null || activeDownload != null || isProcessing) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.62f))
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
                        .padding(horizontal = 24.dp),
                    cornerRadius = 22.dp,
                    backgroundColor = colors.card,
                    contentPadding = PaddingValues(20.dp)
                ) {
                    if (activeOfflineDlEntry != null) {
                        val (dlModel, dlStatus) = activeOfflineDlEntry
                        val pct = (dlStatus.progress * 100f).roundToInt().coerceIn(0, 100)
                        NeoStickerLabel(
                            text = "ONE-TIME DOWNLOAD",
                            rotationDegrees = -2f,
                            backgroundColor = colors.accent,
                            textColor = colors.onAccent
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Downloading ${dlModel.displayName}",
                            style = NeoTextStyles.CardTitle.copy(fontSize = 17.sp),
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${OfflineModelManager.formatSizeMb(dlStatus.downloadedBytes)} / ${OfflineModelManager.formatSizeMb(dlStatus.totalBytes)} ($pct%)",
                            style = NeoTextStyles.MonoSmall,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        NeoProgressSegments(
                            totalSegments = 10,
                            filledSegments = ((dlStatus.progress * 10f).roundToInt()).coerceIn(0, 10)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        NeoSecondaryButton(
                            text = "Cancel",
                            onClick = { cancelActiveExtension(showNotice = true) },
                            backgroundColor = colors.secondaryCard,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("extender_cancel_processing_button")
                        )
                    } else if (activeDownload != null) {
                        val pct = (activeDownload.progress * 100f).roundToInt().coerceIn(0, 100)
                        NeoStickerLabel(
                            text = "ONE-TIME DOWNLOAD",
                            rotationDegrees = -2f,
                            backgroundColor = colors.accent,
                            textColor = colors.onAccent
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Downloading MI-GAN AI Model",
                            style = NeoTextStyles.CardTitle.copy(fontSize = 17.sp),
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${MiganModelManager.formatMegabytes(activeDownload.downloadedBytes)} / ${MiganModelManager.formatMegabytes(activeDownload.totalBytes)} ($pct%)",
                            style = NeoTextStyles.MonoSmall,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        NeoProgressSegments(
                            totalSegments = 10,
                            filledSegments = ((activeDownload.progress * 10f).roundToInt()).coerceIn(0, 10)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        NeoSecondaryButton(
                            text = "Cancel",
                            onClick = { cancelActiveExtension(showNotice = true) },
                            backgroundColor = colors.secondaryCard,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("extender_cancel_processing_button")
                        )
                    } else {
                        NeoStickerLabel(
                            text = "ON-DEVICE ENGINE",
                            rotationDegrees = 2f,
                            backgroundColor = colors.accent,
                            textColor = colors.onAccent
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = processingLabel.ifBlank { "PROCESSING..." },
                            style = NeoTextStyles.CardTitle.copy(fontSize = 17.sp),
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        val (tw, th) = config.targetCanvasSize()
                        Text(
                            text = "TARGET ${tw}×${th} PX · SEAM-BLENDED",
                            style = NeoTextStyles.MonoSmall,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        NeoProgressSegments(totalSegments = 8, filledSegments = 6)
                        Spacer(modifier = Modifier.height(14.dp))
                        NeoSecondaryButton(
                            text = "Cancel",
                            onClick = { cancelActiveExtension(showNotice = true) },
                            backgroundColor = colors.secondaryCard,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("extender_cancel_processing_button")
                        )
                    }
                }
            }
        }
    }

    // =========================================================================
    // CUSTOM W:H DIALOG
    // =========================================================================
    if (showCustomRatioDialog) {
        CustomAspectRatioDialog(
            initialW = config.customW,
            initialH = config.customH,
            onDismiss = { showCustomRatioDialog = false },
            onApply = { w, h ->
                config = config.copy(
                    aspectPreset = ExtenderAspectPreset.CUSTOM,
                    customW = w,
                    customH = h,
                    placement = config.placement.copy(offsetXFraction = 0f, offsetYFraction = 0f)
                )
                showCustomRatioDialog = false
            }
        )
    }

    // =========================================================================
    // OUTPUT OPTIONS DIALOG (PNG/JPG + Quality + Max Size 1200 / 1800 / 2400)
    // =========================================================================
    if (showOutputOptionsDialog) {
        OutputOptionsDialog(
            config = config,
            onDismiss = { showOutputOptionsDialog = false },
            onApply = { updated ->
                config = updated
                showOutputOptionsDialog = false
            }
        )
    }
}

/**
 * Interactive Live Preview viewport displaying the target aspect ratio frame,
 * diagonal AI-fill hatch zones, and draggable / pinch-zoomable photo.
 */
@Composable
private fun LiveExtenderPreviewCanvas(
    imageBitmap: ImageBitmap,
    photoBitmap: Bitmap,
    photoW: Int,
    photoH: Int,
    config: ExtenderConfig,
    isEyedropperActive: Boolean,
    onEyedropperToggle: () -> Unit,
    onColorPicked: (Int) -> Unit,
    onClearPickedColor: () -> Unit,
    onPlacementChange: (ExtenderPlacement) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val density = LocalDensity.current
    val currentConfig by rememberUpdatedState(config)
    val currentOnChange by rememberUpdatedState(onPlacementChange)
    val currentEyedropper by rememberUpdatedState(isEyedropperActive)
    val currentOnColorPicked by rememberUpdatedState(onColorPicked)

    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(colors.secondaryCard)
            .border(NeoDimens.BorderWidth, colors.border, RoundedCornerShape(20.dp))
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        val availW = with(density) { maxWidth.toPx() }
        val availH = with(density) { maxHeight.toPx() }
        val ratio = config.targetAspectRatio

        val frameW: Float
        val frameH: Float
        if (availW / availH.coerceAtLeast(1f) > ratio) {
            frameH = availH
            frameW = availH * ratio
        } else {
            frameW = availW
            frameH = availW / ratio
        }

        val frameWDp = with(density) { frameW.toDp() }
        val frameHDp = with(density) { frameH.toDp() }
        val (outW, outH) = config.targetCanvasSize()

        val canvasBgColor = if (config.fillMode == ExtenderFillMode.SAME_COLOR && config.customPickedColorArgb != null) {
            Color(config.customPickedColorArgb)
        } else {
            colors.background
        }

        Box(
            modifier = Modifier
                .size(width = frameWDp, height = frameHDp)
                .neoHardShadow(
                    cornerRadius = 12.dp,
                    shadowColor = colors.shadow,
                    offsetX = 3.dp,
                    offsetY = 4.dp
                )
                .clip(RoundedCornerShape(12.dp))
                .background(canvasBgColor)
                .border(NeoDimens.BorderWidth, colors.border, RoundedCornerShape(12.dp))
                .pointerInput(photoW, photoH, frameW, frameH) {
                    detectTapGestures { tap ->
                        if (currentEyedropper) {
                            val rect = MiganPhotoExtenderEngine.computePhotoRect(
                                canvasW = frameW,
                                canvasH = frameH,
                                photoW = photoW.toFloat(),
                                photoH = photoH.toFloat(),
                                placement = currentConfig.placement
                            )
                            val nx = ((tap.x - rect.left) / rect.width().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            val ny = ((tap.y - rect.top) / rect.height().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            val picked = PhotoProcessingUtils.sampleColorAtNormalizedPoint(photoBitmap, nx, ny)
                            currentOnColorPicked(picked)
                        }
                    }
                }
                .pointerInput(photoW, photoH, frameW, frameH) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        if (currentEyedropper) return@detectTransformGestures
                        val prev = currentConfig.placement
                        val next = ExtenderPlacement(
                            extraRoom = prev.extraRoom,
                            userZoom = (prev.userZoom * zoom).coerceIn(0.35f, 2.5f),
                            offsetXFraction = prev.offsetXFraction + (pan.x / frameW.coerceAtLeast(1f)),
                            offsetYFraction = prev.offsetYFraction + (pan.y / frameH.coerceAtLeast(1f))
                        )
                        val clamped = MiganPhotoExtenderEngine.clampPlacement(
                            canvasW = frameW,
                            canvasH = frameH,
                            photoW = photoW.toFloat(),
                            photoH = photoH.toFloat(),
                            placement = next
                        )
                        currentOnChange(clamped)
                    }
                }
                .testTag("extender_live_preview_canvas")
        ) {
            val hatchColor = colors.border.copy(alpha = 0.22f)
            val accentBorder = colors.accent

            Canvas(modifier = Modifier.fillMaxSize()) {
                val cw = size.width
                val ch = size.height

                // Diagonal hatch pattern indicating fill area unless solid custom color picked
                if (config.fillMode != ExtenderFillMode.SAME_COLOR || config.customPickedColorArgb == null) {
                    val spacing = 16.dp.toPx()
                    val stroke = 1.2.dp.toPx()
                    var d = -ch
                    while (d < cw + ch) {
                        drawLine(
                            color = hatchColor,
                            start = Offset(d, 0f),
                            end = Offset(d + ch, ch),
                            strokeWidth = stroke
                        )
                        d += spacing
                    }
                }

                // Exact WYSIWYG photo rect matching MiganPhotoExtenderEngine
                val rect = MiganPhotoExtenderEngine.computePhotoRect(
                    canvasW = cw,
                    canvasH = ch,
                    photoW = photoW.toFloat(),
                    photoH = photoH.toFloat(),
                    placement = config.placement
                )

                clipRect {
                    drawImage(
                        image = imageBitmap,
                        dstOffset = IntOffset(rect.left.roundToInt(), rect.top.roundToInt()),
                        dstSize = IntSize(
                            rect.width().roundToInt().coerceAtLeast(1),
                            rect.height().roundToInt().coerceAtLeast(1)
                        )
                    )
                }

                drawRect(
                    color = accentBorder,
                    topLeft = Offset(rect.left, rect.top),
                    size = Size(rect.width(), rect.height()),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                )
            }

            // Corner mono indicator showing target pixel size & mode
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.card.copy(alpha = 0.92f))
                    .border(1.5.dp, colors.border, RoundedCornerShape(8.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "${outW}×${outH} · ${config.fillMode.label.uppercase()}",
                    style = NeoTextStyles.MonoSmall.copy(fontSize = 8.5.sp),
                    color = colors.textPrimary
                )
            }

            // Interactive Eyedropper pill when Same Color is active
            if (config.fillMode == ExtenderFillMode.SAME_COLOR) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (config.customPickedColorArgb != null) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(config.customPickedColorArgb))
                                .border(2.dp, colors.border, CircleShape)
                                .clickable { onClearPickedColor() }
                                .testTag("extender_clear_picked_color")
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isEyedropperActive) colors.accent else colors.card.copy(alpha = 0.92f))
                            .border(1.5.dp, colors.border, RoundedCornerShape(8.dp))
                            .clickable { onEyedropperToggle() }
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                            .testTag("extender_eyedropper_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Colorize,
                                contentDescription = "Pick edge color",
                                tint = if (isEyedropperActive) colors.onAccent else colors.textPrimary,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = if (isEyedropperActive) "TAP PHOTO" else "PICK",
                                style = NeoTextStyles.MonoSmall.copy(fontSize = 8.5.sp),
                                color = if (isEyedropperActive) colors.onAccent else colors.textPrimary
                            )
                        }
                    }
                }
            }

            // Zoom reset badge when pinched
            if (config.placement.userZoom !in 0.98f..1.02f ||
                config.placement.offsetXFraction !in -0.01f..0.01f ||
                config.placement.offsetYFraction !in -0.01f..0.01f
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.selectedChipBg)
                        .border(1.5.dp, colors.border, RoundedCornerShape(8.dp))
                        .clickable {
                            onPlacementChange(
                                config.placement.copy(
                                    userZoom = 1f,
                                    offsetXFraction = 0f,
                                    offsetYFraction = 0f
                                )
                            )
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "RESET ${(config.placement.userZoom * 100).roundToInt()}%",
                        style = NeoTextStyles.MonoSmall.copy(fontSize = 8.5.sp),
                        color = colors.selectedChipText
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactNeoPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val shape = RoundedCornerShape(11.dp)
    val bg = if (selected) colors.selectedChipBg else colors.secondaryCard
    val fg = if (selected) colors.selectedChipText else colors.textPrimary

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(34.dp)
            .padding(end = 2.dp, bottom = 2.5.dp)
            .neoHardShadow(
                cornerRadius = 11.dp,
                shadowColor = colors.shadow,
                offsetX = 2.dp,
                offsetY = 2.5.dp,
                visible = !selected
            )
            .clip(shape)
            .background(bg)
            .border(2.dp, colors.border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = NeoTextStyles.MonoSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
private fun CompactAlignButton(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val shape = RoundedCornerShape(10.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    Box(
        modifier = modifier
            .height(36.dp)
            .padding(end = 2.dp, bottom = 2.5.dp)
            .neoHardShadow(
                cornerRadius = 10.dp,
                shadowColor = colors.shadow,
                offsetX = 2.dp,
                offsetY = 2.5.dp,
                visible = enabled && !pressed
            )
            .graphicsLayer {
                if (enabled && pressed) {
                    translationX = 2.dp.toPx()
                    translationY = 2.5.dp.toPx()
                }
            }
            .clip(shape)
            .background(if (enabled) colors.secondaryCard else colors.switchOffTrack)
            .border(2.dp, colors.border, shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (enabled) colors.textPrimary else colors.textSecondary,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = NeoTextStyles.MonoSmall.copy(fontSize = 8.5.sp, letterSpacing = 0.2.sp),
                color = if (enabled) colors.textPrimary else colors.textSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CompactOutputSummaryButton(
    summary: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val shape = RoundedCornerShape(14.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 84.dp, minHeight = 48.dp)
            .padding(end = NeoDimens.ShadowOffsetX, bottom = NeoDimens.ShadowOffsetY)
            .neoHardShadow(
                cornerRadius = 14.dp,
                shadowColor = colors.shadow,
                visible = !pressed
            )
            .graphicsLayer {
                if (pressed) {
                    translationX = NeoDimens.ShadowOffsetX.toPx()
                    translationY = NeoDimens.ShadowOffsetY.toPx()
                }
            }
            .clip(shape)
            .background(colors.secondaryCard)
            .border(NeoDimens.BorderWidth, colors.border, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Tune,
                contentDescription = "Output options",
                tint = colors.textPrimary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = summary,
                style = NeoTextStyles.MonoSmall.copy(fontSize = 9.sp, lineHeight = 11.sp),
                color = colors.textPrimary,
                textAlign = TextAlign.Start
            )
        }
    }
}

/**
 * Custom Neo-Brutalist flat slider with thick borders, accent fill bar, and bordered knob.
 */
@Composable
fun NeoFlatSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    var trackWidthPx by remember { mutableStateOf(1f) }
    val clamped = value.coerceIn(0f, 1f)
    val currentOnChange by rememberUpdatedState(onValueChange)

    Box(
        modifier = modifier
            .height(34.dp)
            .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    currentOnChange((offset.x / trackWidthPx).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    currentOnChange((change.position.x / trackWidthPx).coerceIn(0f, 1f))
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        // Track
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(CircleShape)
                .background(colors.switchOffTrack)
                .border(2.dp, colors.border, CircleShape)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(clamped)
                    .background(colors.accent)
            )
        }

        // Thumb
        val thumbSize = 22.dp
        Box(
            modifier = Modifier
                .offset {
                    val usablePx = (trackWidthPx - thumbSize.toPx()).coerceAtLeast(0f)
                    androidx.compose.ui.unit.IntOffset((usablePx * clamped).roundToInt(), 0)
                }
                .size(thumbSize)
                .clip(RoundedCornerShape(7.dp))
                .background(colors.card)
                .border(2.5.dp, colors.border, RoundedCornerShape(7.dp))
        )
    }
}

@Composable
private fun CustomAspectRatioDialog(
    initialW: Float,
    initialH: Float,
    onDismiss: () -> Unit,
    onApply: (Float, Float) -> Unit
) {
    val colors = NeoTheme.colors
    var wText by remember { mutableStateOf(formatRatioNum(initialW)) }
    var hText by remember { mutableStateOf(formatRatioNum(initialH)) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    NeoDialogContainer(
        onDismissRequest = onDismiss,
        title = "Custom Aspect Ratio",
        badgeText = "W : H",
        icon = Icons.Default.AspectRatio
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NeoTextField(
                value = wText,
                onValueChange = {
                    wText = it.filter { ch -> ch.isDigit() || ch == '.' }.take(6)
                    errorMsg = null
                },
                label = "WIDTH",
                placeholder = "e.g. 5",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )
            Text(
                text = ":",
                style = NeoTextStyles.ScreenTitle,
                color = colors.textPrimary,
                modifier = Modifier.padding(top = 18.dp)
            )
            NeoTextField(
                value = hText,
                onValueChange = {
                    hText = it.filter { ch -> ch.isDigit() || ch == '.' }.take(6)
                    errorMsg = null
                },
                label = "HEIGHT",
                placeholder = "e.g. 4",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )
        }

        if (errorMsg != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = errorMsg!!,
                style = NeoTextStyles.MonoSmall,
                color = colors.error
            )
        }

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
                text = "Apply",
                onClick = {
                    val w = wText.toFloatOrNull()
                    val h = hText.toFloatOrNull()
                    if (w == null || h == null || w <= 0f || h <= 0f) {
                        errorMsg = "ENTER VALID POSITIVE NUMBERS"
                    } else if (w / h < 0.2f || w / h > 5f) {
                        errorMsg = "RATIO MUST BE BETWEEN 1:5 AND 5:1"
                    } else {
                        onApply(w, h)
                    }
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun OutputOptionsDialog(
    config: ExtenderConfig,
    onDismiss: () -> Unit,
    onApply: (ExtenderConfig) -> Unit
) {
    val colors = NeoTheme.colors
    var format by remember { mutableStateOf(config.outputFormat) }
    var quality by remember { mutableStateOf(config.jpgQuality) }
    var maxSize by remember { mutableStateOf(config.maxLongSidePx) }

    NeoDialogContainer(
        onDismissRequest = onDismiss,
        title = "Output Options",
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
                onValueChange = { v ->
                    quality = (50 + (v * 50f).roundToInt()).coerceIn(50, 100)
                },
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        NeoDivider()
        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "MAX LONG SIDE",
            style = NeoTextStyles.MonoSmall,
            color = colors.textSecondary,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(1200, 1800, 2400).forEach { px ->
                NeoChip(
                    label = "${px}PX",
                    selected = maxSize == px,
                    onClick = { maxSize = px },
                    modifier = Modifier.weight(1f)
                )
            }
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
                text = "Save Options",
                onClick = {
                    onApply(
                        config.copy(
                            outputFormat = format,
                            jpgQuality = quality,
                            maxLongSidePx = maxSize
                        )
                    )
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

private fun formatRatioNum(value: Float): String {
    val asInt = value.roundToInt()
    return if (kotlin.math.abs(value - asInt) < 0.01f) {
        asInt.toString()
    } else {
        String.format(java.util.Locale.US, "%.1f", value)
    }
}
