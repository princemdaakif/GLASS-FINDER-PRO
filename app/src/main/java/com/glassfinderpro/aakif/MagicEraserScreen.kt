package com.glassfinderpro.aakif

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassfinderpro.aakif.ui.*
import com.glassfinderpro.aakif.ui.theme.AccentEmerald
import com.glassfinderpro.aakif.ui.theme.NeoTextStyles
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Offline AI Magic Object Eraser editor (0 MB extra download — reuses MI-GAN v2 ONNX).
 * Supports touch-to-paint mask highlight, adjustable brush size, Undo/Redo/Clear mask,
 * Hold-to-Compare Before/After, iterative Erase More passes, MediaStore Save, and Share.
 */
@Composable
fun MagicEraserScreen(
    showSnackbar: (String) -> Unit,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val colors = NeoTheme.colors
    val safeHandler = remember { CoroutineExceptionHandler { _, _ -> } }

    val modelState by OnDeviceAiModelManager.observeState(OnDeviceAiModel.MIGAN_EXTENDER)
        .collectAsStateWithLifecycle()
    val registryState by OfflineModelManager.registryState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        OnDeviceAiModelManager.initStatusOnceAsync(context)
        OfflineModelManager.initOnceAsync(context)
        MiganModelManager.warmupSessionInBackground(context)
    }

    var originalBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var workingBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var resultBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var lastEngineBadge by remember { mutableStateOf("") }

    var strokes by remember { mutableStateOf<List<EraserBrushStroke>>(emptyList()) }
    var redoStack by remember { mutableStateOf<List<EraserBrushStroke>>(emptyList()) }
    var activeStrokePoints by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }

    // Normalized brush radius (fraction of image shorter side: 0.015f .. 0.095f)
    var brushNormalizedRadius by remember { mutableFloatStateOf(0.042f) }
    var isAdjustingBrush by remember { mutableStateOf(false) }
    var eraseMode by remember { mutableStateOf(EraserFillMode.AI_INPAINT) }

    var isProcessing by remember { mutableStateOf(false) }
    var processingLabel by remember { mutableStateOf("") }
    var isComparingOriginal by remember { mutableStateOf(false) }
    var activeEraseJob by remember { mutableStateOf<Job?>(null) }
    var activeEraseCancelFlag by remember { mutableStateOf<AtomicBoolean?>(null) }

    val isResultMode = resultBitmap != null

    fun cancelActiveErase(showNotice: Boolean = true) {
        activeEraseCancelFlag?.set(true)
        activeEraseCancelFlag = null
        activeEraseJob?.cancel()
        activeEraseJob = null
        isProcessing = false
        if (showNotice) showSnackbar("Erase cancelled")
    }

    BackHandler {
        when {
            isProcessing -> cancelActiveErase(showNotice = true)
            isResultMode -> resultBitmap = null
            else -> onBackClick()
        }
    }

    val displayBitmap: Bitmap? = remember(originalBitmap, workingBitmap, resultBitmap, isComparingOriginal) {
        when {
            isComparingOriginal && originalBitmap != null -> originalBitmap
            resultBitmap != null -> resultBitmap
            else -> workingBitmap
        }
    }

    val displayImageBitmap: ImageBitmap? = remember(displayBitmap) {
        displayBitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

    fun safeRecycleAll(vararg bitmaps: Bitmap?, keep: Set<Bitmap?> = emptySet()) {
        val recycled = HashSet<Bitmap>()
        bitmaps.forEach { bmp ->
            if (bmp != null && bmp !in keep && !bmp.isRecycled && recycled.add(bmp)) {
                bmp.recycle()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            safeRecycleAll(originalBitmap, workingBitmap, resultBitmap)
        }
    }

    fun loadPhotoUri(uri: Uri) {
        cancelActiveErase(showNotice = false)
        scope.launch(safeHandler) {
            isProcessing = true
            processingLabel = "Loading photo..."
            val decoded = PhotoExtenderStorageHelper.decodeBitmapFromUri(context, uri, maxDimension = 1080)
            isProcessing = false
            if (decoded != null) {
                val oldOrig = originalBitmap
                val oldWork = workingBitmap
                val oldRes = resultBitmap
                originalBitmap = decoded
                workingBitmap = decoded
                resultBitmap = null
                strokes = emptyList()
                redoStack = emptyList()
                activeStrokePoints = emptyList()
                isComparingOriginal = false
                safeRecycleAll(oldOrig, oldWork, oldRes, keep = setOf(decoded))
            } else {
                showSnackbar("Could not open selected photo.")
            }
        }
    }

    // Zero-permission Android Photo Picker
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            loadPhotoUri(uri)
        }
    }

    fun openPhotoPicker() {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    fun runMagicErase() {
        val src = workingBitmap ?: return
        if (strokes.isEmpty() || isProcessing) return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)

        val flag = AtomicBoolean(false)
        activeEraseCancelFlag = flag
        val readyNeural = OfflineModelManager.bestReadyInpaintModelCached()
        isProcessing = true
        processingLabel = when {
            eraseMode == EraserFillMode.SMART_PATCH -> "Applying Smart Color Patch..."
            eraseMode == EraserFillMode.TEXTURE_MATCH || readyNeural == null -> "Erasing with Texture Match (Offline)..."
            else -> "Erasing object with ${readyNeural.displayName}..."
        }

        activeEraseJob = scope.launch(safeHandler) {
            try {
                val (erased, engineUsed) = InpaintingEngine.eraseObjectsWithRouter(
                    context = context,
                    sourceBitmap = src,
                    strokes = strokes,
                    mode = eraseMode,
                    cancelFlag = flag
                )
                if (flag.get()) {
                    if (!erased.isRecycled) erased.recycle()
                    return@launch
                }
                val oldRes = resultBitmap
                resultBitmap = erased
                lastEngineBadge = engineUsed
                isComparingOriginal = false
                safeRecycleAll(oldRes, keep = setOf(originalBitmap, workingBitmap, erased))
            } catch (_: CancellationException) {
                // Cancelled cleanly
            } catch (e: Exception) {
                if (!flag.get()) {
                    showSnackbar("Erase failed: ${e.localizedMessage ?: "Unknown error"}")
                }
            } finally {
                if (activeEraseCancelFlag === flag) {
                    isProcessing = false
                    activeEraseJob = null
                    activeEraseCancelFlag = null
                }
            }
        }
    }

    fun continueErasingMore() {
        val res = resultBitmap ?: return
        val oldWork = workingBitmap
        workingBitmap = res
        resultBitmap = null
        strokes = emptyList()
        redoStack = emptyList()
        activeStrokePoints = emptyList()
        isComparingOriginal = false
        safeRecycleAll(oldWork, keep = setOf(originalBitmap, res))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("magic_eraser_screen")
    ) {
        // 1. Top Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            NeoIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                onClick = onBackClick,
                size = 42.dp,
                backgroundColor = colors.secondaryCard,
                cornerRadius = 12.dp,
                modifier = Modifier.testTag("magic_eraser_back_button")
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "AI Magic Eraser",
                    style = NeoTextStyles.ScreenTitle.copy(fontSize = 18.sp),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val bestModel = remember(registryState) {
                    OfflineModelManager.bestReadyInpaintModelCached()
                }
                val engineSubtitle = when {
                    bestModel == OfflineModelId.LAMA_FP32 -> "LaMa FP32 Ultra · Offline"
                    bestModel == OfflineModelId.LAMA_INT8 -> "LaMa 512 HD · Offline"
                    bestModel == OfflineModelId.MIGAN_512 || modelState is OnDeviceModelState.Ready -> "MI-GAN v2 · Offline"
                    else -> "PatchMatch Offline · Download LaMa HD optional"
                }
                Text(
                    text = engineSubtitle,
                    style = NeoTextStyles.MonoSmall.copy(fontSize = 11.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (workingBitmap != null) {
                NeoIconButton(
                    icon = Icons.Default.PhotoLibrary,
                    contentDescription = "Change photo",
                    onClick = { openPhotoPicker() },
                    size = 42.dp,
                    backgroundColor = colors.secondaryCard,
                    cornerRadius = 12.dp,
                    modifier = Modifier.testTag("magic_eraser_pick_another_button")
                )
            }
        }

        NeoDivider()

        // 2. Shared Neural Model Download Prompt Card (non-blocking: PatchMatch offline still works anytime)
        val hasNeuralInpaint = OfflineModelManager.bestReadyInpaintModelCached() != null || modelState is OnDeviceModelState.Ready
        if (eraseMode == EraserFillMode.AI_INPAINT && !hasNeuralInpaint) {
            MagicEraserModelBanner(
                state = modelState,
                onDownload = {
                    scope.launch(safeHandler) {
                        val res = MiganModelManager.ensureModelDownloaded(context)
                        if (res.isFailure) {
                            showSnackbar(res.exceptionOrNull()?.message ?: "Download failed.")
                        }
                    }
                },
                onCancel = { MiganModelManager.cancelDownload() },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }

        // 3. Interactive Canvas / Empty Photo Picker Area
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            if (displayImageBitmap == null || displayBitmap == null) {
                NeoCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp),
                    cornerRadius = 22.dp,
                    backgroundColor = colors.card,
                    contentPadding = PaddingValues(24.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        NeoLeadingIconSquare(
                            icon = Icons.Default.AutoFixNormal,
                            contentDescription = "Magic Eraser",
                            size = 60.dp,
                            iconSize = 30.dp,
                            tintColor = colors.accentContainer,
                            iconColor = colors.onAccentContainer
                        )
                        Text(
                            text = "Remove Objects Offline",
                            style = NeoTextStyles.ScreenTitle.copy(fontSize = 19.sp),
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Paint over dust, price stickers, watermarks, or unwanted objects. Reuses your existing MI-GAN v2 model with zero extra download.",
                            style = NeoTextStyles.Subtitle,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        NeoPrimaryButton(
                            text = "Pick Photo from Gallery",
                            leadingIcon = Icons.Default.PhotoLibrary,
                            onClick = { openPhotoPicker() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("magic_eraser_pick_photo_button")
                        )
                    }
                }
            } else {
                MagicEraserInteractiveCanvas(
                    imageBitmap = displayImageBitmap,
                    strokes = if (isResultMode) emptyList() else strokes,
                    activeStrokePoints = if (isResultMode) emptyList() else activeStrokePoints,
                    brushNormalizedRadius = brushNormalizedRadius,
                    isPaintingEnabled = !isResultMode && !isProcessing,
                    showBrushPreview = isAdjustingBrush && !isResultMode,
                    highlightColor = colors.accent,
                    onStrokeStart = { pt ->
                        activeStrokePoints = listOf(pt)
                    },
                    onStrokeAppend = { pt ->
                        activeStrokePoints = activeStrokePoints + pt
                    },
                    onStrokeEnd = {
                        if (activeStrokePoints.isNotEmpty()) {
                            strokes = strokes + EraserBrushStroke(
                                points = activeStrokePoints,
                                normalizedRadius = brushNormalizedRadius
                            )
                            redoStack = emptyList()
                            activeStrokePoints = emptyList()
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(18.dp))
                        .background(colors.secondaryCard)
                        .border(1.dp, colors.border, RoundedCornerShape(18.dp))
                )

                // Top-left status chip (Before / After indicator)
                if (isResultMode) {
                    Surface(
                        shape = CircleShape,
                        color = if (isComparingOriginal) colors.card else AccentEmerald,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                    ) {
                        val label = when {
                            isComparingOriginal -> "ORIGINAL"
                            lastEngineBadge.isNotBlank() -> "ERASED · ${lastEngineBadge.uppercase()}"
                            else -> "ERASED"
                        }
                        Text(
                            text = label,
                            style = NeoTextStyles.MonoSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (isComparingOriginal) colors.textPrimary else Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Processing Overlay
            if (isProcessing) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black.copy(alpha = 0.56f)),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.card,
                        border = BorderStroke(1.dp, colors.border)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.5.dp,
                                    color = colors.accent
                                )
                                Text(
                                    text = processingLabel.ifBlank { "Processing..." },
                                    style = NeoTextStyles.RowTitle,
                                    color = colors.textPrimary
                                )
                            }
                            NeoSecondaryButton(
                                text = "Cancel",
                                leadingIcon = Icons.Default.Close,
                                backgroundColor = colors.secondaryCard,
                                onClick = { cancelActiveErase(showNotice = true) },
                                modifier = Modifier.testTag("magic_eraser_cancel_processing_button")
                            )
                        }
                    }
                }
            }
        }

        // 4. Bottom Editor Dock
        if (workingBitmap != null) {
            Surface(
                color = colors.card,
                border = BorderStroke(1.dp, colors.border),
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!isResultMode) {
                        // Erase Mode Toggle: AI Erase | Texture Match | Smart Patch
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            EraserFillMode.entries.forEach { mode ->
                                NeoChip(
                                    label = mode.label,
                                    selected = eraseMode == mode,
                                    onClick = { eraseMode = mode },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("magic_eraser_mode_${mode.id}")
                                )
                            }
                        }

                        // Brush size slider + Undo / Redo / Clear controls
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Live brush size circle preview
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(colors.secondaryCard)
                                    .border(1.dp, colors.border, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                val dotSizeDp = (8f + ((brushNormalizedRadius - 0.015f) / 0.08f) * 18f)
                                    .coerceIn(8f, 26f).dp
                                Box(
                                    modifier = Modifier
                                        .size(dotSizeDp)
                                        .clip(CircleShape)
                                        .background(colors.accent.copy(alpha = 0.72f))
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Brush Size",
                                        style = NeoTextStyles.MonoSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "${(brushNormalizedRadius * 1000f).roundToInt()} px",
                                        style = NeoTextStyles.MonoSmall,
                                        color = colors.textSecondary
                                    )
                                }
                                Slider(
                                    value = brushNormalizedRadius,
                                    onValueChange = {
                                        isAdjustingBrush = true
                                        brushNormalizedRadius = it
                                    },
                                    onValueChangeFinished = { isAdjustingBrush = false },
                                    valueRange = 0.015f..0.095f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = colors.accent,
                                        activeTrackColor = colors.accent,
                                        inactiveTrackColor = colors.border
                                    ),
                                    modifier = Modifier
                                        .height(30.dp)
                                        .testTag("magic_eraser_brush_slider")
                                )
                            }
                        }

                        // Undo / Redo / Clear + Primary Erase Object button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            NeoIconButton(
                                icon = Icons.AutoMirrored.Filled.Undo,
                                contentDescription = "Undo brush stroke",
                                onClick = {
                                    if (strokes.isNotEmpty()) {
                                        val last = strokes.last()
                                        strokes = strokes.dropLast(1)
                                        redoStack = redoStack + last
                                    }
                                },
                                enabled = strokes.isNotEmpty() && !isProcessing,
                                size = 48.dp,
                                backgroundColor = colors.secondaryCard,
                                cornerRadius = 13.dp,
                                modifier = Modifier.testTag("magic_eraser_undo_button")
                            )

                            NeoIconButton(
                                icon = Icons.AutoMirrored.Filled.Redo,
                                contentDescription = "Redo brush stroke",
                                onClick = {
                                    if (redoStack.isNotEmpty()) {
                                        val restored = redoStack.last()
                                        redoStack = redoStack.dropLast(1)
                                        strokes = strokes + restored
                                    }
                                },
                                enabled = redoStack.isNotEmpty() && !isProcessing,
                                size = 48.dp,
                                backgroundColor = colors.secondaryCard,
                                cornerRadius = 13.dp,
                                modifier = Modifier.testTag("magic_eraser_redo_button")
                            )

                            NeoIconButton(
                                icon = Icons.Default.DeleteSweep,
                                contentDescription = "Clear painted mask",
                                onClick = {
                                    strokes = emptyList()
                                    redoStack = emptyList()
                                    activeStrokePoints = emptyList()
                                },
                                enabled = strokes.isNotEmpty() && !isProcessing,
                                size = 48.dp,
                                backgroundColor = colors.secondaryCard,
                                cornerRadius = 13.dp,
                                modifier = Modifier.testTag("magic_eraser_clear_mask_button")
                            )

                            NeoPrimaryButton(
                                text = "Erase Object",
                                leadingIcon = Icons.Default.AutoFixHigh,
                                enabled = strokes.isNotEmpty() && !isProcessing,
                                onClick = { runMagicErase() },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("magic_eraser_run_button")
                            )
                        }
                    } else {
                        // Result Action Bar: Hold-to-Compare + Erase More + Save + Share
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Hold-to-Compare Before/After button
                            Surface(
                                shape = RoundedCornerShape(13.dp),
                                color = if (isComparingOriginal) colors.accentContainer else colors.secondaryCard,
                                border = BorderStroke(1.dp, if (isComparingOriginal) colors.accent else colors.border),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .pointerInput(Unit) {
                                        detectTapGestures(
                                            onPress = {
                                                isComparingOriginal = true
                                                tryAwaitRelease()
                                                isComparingOriginal = false
                                            }
                                        )
                                    }
                                    .testTag("magic_eraser_compare_button")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Compare,
                                        contentDescription = "Hold to compare original",
                                        tint = if (isComparingOriginal) colors.onAccentContainer else colors.textPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Hold Compare",
                                        style = NeoTextStyles.Button.copy(fontSize = 13.sp),
                                        color = if (isComparingOriginal) colors.onAccentContainer else colors.textPrimary,
                                        maxLines = 1
                                    )
                                }
                            }

                            NeoSecondaryButton(
                                text = "Erase More",
                                leadingIcon = Icons.Default.Brush,
                                backgroundColor = colors.secondaryCard,
                                onClick = { continueErasingMore() },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("magic_eraser_more_button")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            NeoSecondaryButton(
                                text = "Share",
                                leadingIcon = Icons.Default.Share,
                                backgroundColor = colors.secondaryCard,
                                onClick = {
                                    val bmp = resultBitmap ?: return@NeoSecondaryButton
                                    scope.launch(safeHandler) {
                                        val res = MagicEraserEngine.shareErasedBitmap(context, bmp)
                                        if (res.isFailure) {
                                            showSnackbar("Could not share photo.")
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("magic_eraser_share_button")
                            )

                            NeoPrimaryButton(
                                text = "Save to Gallery",
                                leadingIcon = Icons.Default.SaveAlt,
                                onClick = {
                                    val bmp = resultBitmap ?: return@NeoPrimaryButton
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    scope.launch(safeHandler) {
                                        val res = MagicEraserEngine.saveErasedToGallery(context, bmp)
                                        res.onSuccess { fileName ->
                                            showSnackbar("Saved $fileName to Gallery")
                                        }.onFailure { err ->
                                            showSnackbar("Save failed: ${err.localizedMessage ?: "Unknown error"}")
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .weight(1.4f)
                                    .testTag("magic_eraser_save_button")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MagicEraserInteractiveCanvas(
    imageBitmap: ImageBitmap,
    strokes: List<EraserBrushStroke>,
    activeStrokePoints: List<Pair<Float, Float>>,
    brushNormalizedRadius: Float,
    isPaintingEnabled: Boolean,
    showBrushPreview: Boolean,
    highlightColor: Color,
    onStrokeStart: (Pair<Float, Float>) -> Unit,
    onStrokeAppend: (Pair<Float, Float>) -> Unit,
    onStrokeEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        val boxW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val boxH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val imgW = imageBitmap.width.toFloat().coerceAtLeast(1f)
        val imgH = imageBitmap.height.toFloat().coerceAtLeast(1f)

        val fitScale = min(boxW / imgW, boxH / imgH)
        val drawnW = imgW * fitScale
        val drawnH = imgH * fitScale
        val offsetX = (boxW - drawnW) * 0.5f
        val offsetY = (boxH - drawnH) * 0.5f
        val minDrawnSide = min(drawnW, drawnH)

        fun toNormalized(pos: Offset): Pair<Float, Float>? {
            if (pos.x < offsetX || pos.x > offsetX + drawnW || pos.y < offsetY || pos.y > offsetY + drawnH) {
                return null
            }
            val nx = ((pos.x - offsetX) / drawnW).coerceIn(0f, 1f)
            val ny = ((pos.y - offsetY) / drawnH).coerceIn(0f, 1f)
            return nx to ny
        }

        val currentOnStart by rememberUpdatedState(onStrokeStart)
        val currentOnAppend by rememberUpdatedState(onStrokeAppend)
        val currentOnEnd by rememberUpdatedState(onStrokeEnd)

        Image(
            bitmap = imageBitmap,
            contentDescription = "Photo to edit",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isPaintingEnabled, offsetX, offsetY, drawnW, drawnH) {
                    if (!isPaintingEnabled) return@pointerInput
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            toNormalized(startOffset)?.let { currentOnStart(it) }
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            toNormalized(change.position)?.let { currentOnAppend(it) }
                        },
                        onDragEnd = { currentOnEnd() },
                        onDragCancel = { currentOnEnd() }
                    )
                }
                .pointerInput(isPaintingEnabled, offsetX, offsetY, drawnW, drawnH) {
                    if (!isPaintingEnabled) return@pointerInput
                    detectTapGestures { tapOffset ->
                        toNormalized(tapOffset)?.let { pt ->
                            currentOnStart(pt)
                            currentOnEnd()
                        }
                    }
                }
        ) {
            val maskTint = highlightColor.copy(alpha = 0.52f)

            fun drawStrokeList(points: List<Pair<Float, Float>>, normRadius: Float) {
                if (points.isEmpty()) return
                val radiusPx = (normRadius * minDrawnSide).coerceAtLeast(4f)
                if (points.size == 1) {
                    val cx = offsetX + points[0].first * drawnW
                    val cy = offsetY + points[0].second * drawnH
                    drawCircle(color = maskTint, radius = radiusPx, center = Offset(cx, cy))
                } else {
                    val path = Path().apply {
                        moveTo(offsetX + points[0].first * drawnW, offsetY + points[0].second * drawnH)
                        for (i in 1 until points.size) {
                            lineTo(offsetX + points[i].first * drawnW, offsetY + points[i].second * drawnH)
                        }
                    }
                    drawPath(
                        path = path,
                        color = maskTint,
                        style = Stroke(
                            width = radiusPx * 2f,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }

            for (stroke in strokes) {
                drawStrokeList(stroke.points, stroke.normalizedRadius)
            }
            if (activeStrokePoints.isNotEmpty()) {
                drawStrokeList(activeStrokePoints, brushNormalizedRadius)
            }

            if (showBrushPreview) {
                val previewRadius = (brushNormalizedRadius * minDrawnSide).coerceAtLeast(6f)
                val center = Offset(offsetX + drawnW * 0.5f, offsetY + drawnH * 0.5f)
                drawCircle(
                    color = highlightColor.copy(alpha = 0.35f),
                    radius = previewRadius,
                    center = center
                )
                drawCircle(
                    color = Color.White,
                    radius = previewRadius,
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }
    }
}

@Composable
private fun MagicEraserModelBanner(
    state: OnDeviceModelState,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors

    NeoCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 16.dp,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(14.dp)
    ) {
        when (state) {
            is OnDeviceModelState.Downloading -> {
                val pct = (state.progress * 100f).roundToInt().coerceIn(0, 100)
                val filled = (state.progress * 10f).roundToInt().coerceIn(1, 10)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Downloading MI-GAN v2 · $pct%",
                        style = NeoTextStyles.RowTitle.copy(fontSize = 14.sp),
                        color = colors.textPrimary
                    )
                    Text(
                        text = "${OnDeviceAiModelManager.formatMegabytes(state.downloadedBytes)} / ${OnDeviceAiModelManager.formatMegabytes(state.totalBytes)}",
                        style = NeoTextStyles.MonoSmall,
                        color = colors.textSecondary
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                NeoProgressSegments(totalSegments = 10, filledSegments = filled, segmentHeight = 9.dp)
                Spacer(modifier = Modifier.height(10.dp))
                NeoSecondaryButton(
                    text = "Cancel Download",
                    leadingIcon = Icons.Default.Close,
                    onClick = onCancel,
                    backgroundColor = colors.secondaryCard,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            is OnDeviceModelState.Error -> {
                Text(
                    text = "MI-GAN v2 download failed: ${state.message}",
                    style = NeoTextStyles.Subtitle,
                    color = colors.error
                )
                Spacer(modifier = Modifier.height(8.dp))
                NeoPrimaryButton(
                    text = "Retry Download (~27 MB)",
                    leadingIcon = Icons.Default.Download,
                    onClick = onDownload,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            else -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Shared MI-GAN v2 Engine",
                            style = NeoTextStyles.RowTitle.copy(fontSize = 14.sp),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Download once (~27 MB) for both AI Photo Extender & Magic Eraser.",
                            style = NeoTextStyles.Subtitle.copy(fontSize = 12.sp),
                            color = colors.textSecondary
                        )
                    }
                    NeoPrimaryButton(
                        text = "Download",
                        leadingIcon = Icons.Default.Download,
                        onClick = onDownload,
                        modifier = Modifier.testTag("magic_eraser_download_model_button")
                    )
                }
            }
        }
    }
}
