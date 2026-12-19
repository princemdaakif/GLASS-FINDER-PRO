package com.glassfinderpro.aakif

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val MAX_PREVIEW_SIDE = 800
private const val MAX_FULL_RES_SIDE = 2400

/**
 * Pro PicsArt / Lightroom-style **Unified Single-Canvas Photo Editor** for **Glass Finder by AAKIF**.
 *
 * - **State A (`activeBitmap == null`):** Sleek, airy Upload-First Start Screen (`Photo Studio` header,
 *   green-dot `AI • {count}` pill, elevated `Open a photo to edit` stage with `Choose Photo` + `Camera`,
 *   3 equal-width pills: `Print Sheet`, `Blank`, `Collage`, horizontal `Recent` strip, subtle footer).
 * - **State B (`activeBitmap != null`):** Edge-to-edge deep-obsidian darkroom workspace with `50.dp`
 *   top bar, `graphicsLayer` pinch-zoom/pan + double-tap reset (`1× ↔ 2.5×`), live `ColorMatrix`
 *   preview, transparent checkerboard, Magic Eraser / Draw / Retouch brush overlays, Passport oval
 *   guide, Crop rule-of-thirds frame, floating micro-pill status badge, `40.dp` hairline Confirm Strip,
 *   contextual slide-up tray, and persistent `64.dp` 10-category icon rail (`AI`, `ID`, `Crop`,
 *   `Adjust`, `Filters`, `Retouch`, `BG`, `Text`, `Draw`, `Frames`).
 */
private enum class PhotoQuickTool(
    val label: String,
    val icon: ImageVector
) {
    PASSPORT("Passport", Icons.Default.Badge),
    A4_PRINT("A4 Print", Icons.Default.Print),
    AI_EXTEND("AI Extend", Icons.Default.OpenInFull),
    ERASER("Eraser", Icons.Default.CleaningServices),
    CUTOUT("Cutout", Icons.Default.ContentCut),
    UPSCALE("Upscale", Icons.Default.Hd),
    RETOUCH("Retouch", Icons.Default.FaceRetouchingNatural),
    SIGNATURE("Signature", Icons.Default.Draw)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnifiedPhotoEditorScreen(
    onBack: () -> Unit,
    onOpenPassportStudio: (mode: String) -> Unit,
    onOpenLegacyPhotoTool: (toolKey: String) -> Unit,
    showSnackbar: (String) -> Unit,
    embeddedInShell: Boolean = false,
    openModelsFolderNonce: Int = 0,
    onActivePhotoStateChanged: (Boolean) -> Unit = {},
    onReadyModelCountChanged: (Int) -> Unit = {}
) {
    val context = LocalContext.current
    val palette = rememberStudioPalette()
    val scope = rememberCoroutineScope()

    val registryState by OfflineModelManager.registryState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        OfflineModelManager.refreshAsync(context)
    }
    LaunchedEffect(registryState.readyCount) {
        onReadyModelCountChanged(registryState.readyCount)
    }

    // Core image buffers: original (for Compare), working full-res, fast <= 800px preview
    var originalBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var workingBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var cutoutMask by remember { mutableStateOf<PortraitMaskBuffer?>(null) }
    var hasUnsavedChanges by remember { mutableStateOf(false) }
    var engineBadge by remember { mutableStateOf("Ready") }

    // Bounded 10-step disk-backed undo/redo stack (zero OOM risk)
    val history = remember { EditorHistoryStack(context, maxSteps = 10) }
    var canUndo by remember { mutableStateOf(false) }
    var canRedo by remember { mutableStateOf(false) }

    // Navigation & modal state
    var selectedCategory by remember { mutableStateOf(EditorCategory.ADJUST) }
    var aiSubMode by remember { mutableStateOf(AiSubMode.EXTEND) }
    var isComparingOriginal by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }
    var processingLabel by remember { mutableStateOf("") }
    var showModelsSheet by remember { mutableStateOf(false) }
    var lastHandledModelsNonce by remember { mutableIntStateOf(0) }
    LaunchedEffect(openModelsFolderNonce) {
        if (openModelsFolderNonce > 0 && openModelsFolderNonce != lastHandledModelsNonce) {
            lastHandledModelsNonce = openModelsFolderNonce
            showModelsSheet = true
        }
    }
    var pendingQuickTool by remember { mutableStateOf<PhotoQuickTool?>(null) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showExitConfirm by remember { mutableStateOf(false) }
    var showBlankCanvasDialog by remember { mutableStateOf(false) }
    var showAddTextDialog by remember { mutableStateOf(false) }
    var addTextAsWatermark by remember { mutableStateOf(false) }
    var showStickerDialog by remember { mutableStateOf(false) }
    var showNameDateDialog by remember { mutableStateOf(false) }
    var activeColorPickerTarget by remember { mutableStateOf<String?>(null) }

    // Adjust / Filter / Crop / BG / Frames state
    var adjustParams by remember { mutableStateOf(AdjustParams.IDENTITY) }
    var activeAdjustControl by remember { mutableStateOf(AdjustControl.BRIGHTNESS) }
    var selectedFilter by remember { mutableStateOf(FilterPreset.ORIGINAL) }
    var cropParams by remember { mutableStateOf(CropFitParams()) }
    var bgConfig by remember { mutableStateOf(BackgroundLayerConfig()) }
    var borderConfig by remember { mutableStateOf(BorderFrameConfig()) }

    val haptic = LocalHapticFeedback.current

    // AI Extend, Eraser & Bokeh state
    var extenderFillMode by remember { mutableStateOf(ExtenderFillMode.AUTO) }
    var extenderRatio by remember { mutableStateOf(ExtenderAspectPreset.RATIO_1_1) }
    var extendDirection by remember { mutableStateOf(ExtendAnchorDirection.CENTER) }
    var extenderRoom by remember { mutableFloatStateOf(0.25f) }
    var extendPadState by remember { mutableStateOf(ExtendPadState()) }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    var activeCancelFlag by remember { mutableStateOf(AtomicBoolean(false)) }
    var commitFlashTrigger by remember { mutableIntStateOf(0) }
    var commitFlashActive by remember { mutableStateOf(false) }
    var transientEngineBadge by remember { mutableStateOf<String?>(null) }
    var eraserFillMode by remember { mutableStateOf(EraserFillMode.AI_INPAINT) }
    var eraserRadiusNorm by remember { mutableFloatStateOf(0.04f) }
    var eraserStrokes by remember { mutableStateOf<List<EraserBrushStroke>>(emptyList()) }
    var liveEraserPoints by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    var bokehStrength by remember { mutableFloatStateOf(0.55f) }

    LaunchedEffect(commitFlashTrigger) {
        if (commitFlashTrigger > 0) {
            commitFlashActive = true
            delay(220L)
            commitFlashActive = false
        }
    }

    LaunchedEffect(transientEngineBadge) {
        if (transientEngineBadge != null) {
            delay(3600L)
            transientEngineBadge = null
        }
    }

    // ID / Passport / Print Sheet state
    var selectedPresetId by remember { mutableStateOf<String?>(null) }
    var showOvalGuide by remember { mutableStateOf(false) }
    var signatureScanMode by remember { mutableStateOf(false) }
    var nameStamp by remember { mutableStateOf("") }
    var dateStamp by remember { mutableStateOf("") }
    var selectedPaper by remember { mutableStateOf(PrintPaperPreset.PAPER_4X6) }
    var copiesPerSheet by remember { mutableIntStateOf(6) }

    // Retouch, Draw & Layers state
    var retouchMode by remember { mutableStateOf(RetouchBrushMode.SKIN_SMOOTH) }
    var smoothStrength by remember { mutableFloatStateOf(0.45f) }
    var retouchRadius by remember { mutableFloatStateOf(0.045f) }
    var drawBrush by remember { mutableStateOf(DrawBrushType.SOLID) }
    var drawColorArgb by remember { mutableStateOf(AndroidColor.parseColor("#2563EB")) }
    var drawWidthNorm by remember { mutableFloatStateOf(0.012f) }
    var drawStrokes by remember { mutableStateOf<List<DrawStroke>>(emptyList()) }
    var liveDrawStroke by remember { mutableStateOf<DrawStroke?>(null) }
    var layers by remember { mutableStateOf<List<EditorLayer>>(emptyList()) }
    var selectedLayerId by remember { mutableStateOf<String?>(null) }

    // Canvas GPU transform (strictly read inside graphicsLayer)
    var canvasScale by remember { mutableFloatStateOf(1f) }
    var canvasOffsetX by remember { mutableFloatStateOf(0f) }
    var canvasOffsetY by remember { mutableFloatStateOf(0f) }

    // Notify shell header to auto-hide while a photo is actively loaded
    LaunchedEffect(workingBitmap != null) {
        onActivePhotoStateChanged(workingBitmap != null)
    }

    // Recent edits (loaded off main thread)
    var recentEdits by remember { mutableStateOf<List<RecentEditItem>>(emptyList()) }
    LaunchedEffect(workingBitmap == null) {
        if (workingBitmap == null) {
            recentEdits = PhotoProcessingUtils.loadRecentEditThumbnails(context)
        }
    }

    // Export config & debounced size estimate
    var exportConfig by remember { mutableStateOf(ExportConfig()) }
    var estimatedExportKb by remember { mutableStateOf<Int?>(null) }

    suspend fun rebuildPreview(source: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val longest = max(source.width, source.height).coerceAtLeast(1)
        if (longest <= MAX_PREVIEW_SIDE) {
            source.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            val scale = MAX_PREVIEW_SIDE.toFloat() / longest.toFloat()
            Bitmap.createScaledBitmap(
                source,
                max(32, (source.width * scale).roundToInt()),
                max(32, (source.height * scale).roundToInt()),
                true
            )
        }
    }

    fun syncHistoryFlags() {
        canUndo = history.canUndo
        canRedo = history.canRedo
    }

    fun recomputeExtendPad(
        preset: ExtenderAspectPreset = extenderRatio,
        dir: ExtendAnchorDirection = extendDirection,
        room: Float = extenderRoom,
        bmp: Bitmap? = workingBitmap
    ) {
        if (bmp != null && !bmp.isRecycled) {
            extendPadState = ExtendPadState.fromPresetAndDirection(bmp.width, bmp.height, preset, dir, room)
        }
    }

    fun cancelActiveProcessing(showToast: Boolean = true) {
        activeCancelFlag.set(true)
        activeJob?.cancel()
        activeJob = null
        isProcessing = false
        if (showToast) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            showSnackbar("Cancelled")
        }
    }

    fun startCancelableTask(
        initialLabel: String,
        block: suspend (AtomicBoolean) -> Unit
    ) {
        activeCancelFlag.set(true)
        activeJob?.cancel()
        val flag = AtomicBoolean(false)
        activeCancelFlag = flag
        isProcessing = true
        processingLabel = initialLabel
        activeJob = scope.launch {
            try {
                block(flag)
            } catch (_: CancellationException) {
                // Silent clean cancel
            } finally {
                if (activeCancelFlag === flag) {
                    isProcessing = false
                    activeJob = null
                }
            }
        }
    }

    fun loadNewWorkspaceBitmap(bmp: Bitmap, resetOriginal: Boolean, badge: String = "Loaded") {
        scope.launch {
            isProcessing = true
            processingLabel = "Opening canvas..."
            try {
                val safe = if (bmp.config != Bitmap.Config.ARGB_8888) {
                    bmp.copy(Bitmap.Config.ARGB_8888, true)
                } else {
                    bmp
                }
                val prev = rebuildPreview(safe)
                if (resetOriginal) {
                    originalBitmap = safe.copy(Bitmap.Config.ARGB_8888, false)
                    history.clear()
                    cutoutMask = null
                    layers = emptyList()
                    drawStrokes = emptyList()
                    eraserStrokes = emptyList()
                    adjustParams = AdjustParams.IDENTITY
                    selectedFilter = FilterPreset.ORIGINAL
                    cropParams = CropFitParams()
                    bgConfig = BackgroundLayerConfig()
                    borderConfig = BorderFrameConfig()
                    canvasScale = 1f
                    canvasOffsetX = 0f
                    canvasOffsetY = 0f
                    hasUnsavedChanges = false
                    showOvalGuide = false
                    signatureScanMode = false
                    extendDirection = ExtendAnchorDirection.CENTER
                    transientEngineBadge = null
                }
                extendPadState = ExtendPadState.fromPresetAndDirection(
                    safe.width, safe.height, extenderRatio, extendDirection, extenderRoom
                )
                history.pushBitmap(safe)
                syncHistoryFlags()
                workingBitmap = safe
                previewBitmap = prev
                engineBadge = badge
            } finally {
                isProcessing = false
            }
        }
    }

    fun commitBitmapStep(
        newBmp: Bitmap,
        message: String? = null,
        badge: String? = null,
        triggerRevealFlash: Boolean = false
    ) {
        scope.launch {
            val prev = rebuildPreview(newBmp)
            history.pushBitmap(newBmp)
            syncHistoryFlags()
            workingBitmap = newBmp
            previewBitmap = prev
            hasUnsavedChanges = true
            if (badge != null) engineBadge = badge
            if (triggerRevealFlash) commitFlashTrigger++
            extendPadState = ExtendPadState.fromPresetAndDirection(
                newBmp.width, newBmp.height, extenderRatio, ExtendAnchorDirection.CENTER, extenderRoom
            )
            extendDirection = ExtendAnchorDirection.CENTER
            if (message != null) showSnackbar(message)
        }
    }

    // Live debounced KB estimate inside Export Sheet (500ms idle on Dispatchers.Default)
    LaunchedEffect(showExportSheet, exportConfig, workingBitmap) {
        if (!showExportSheet) return@LaunchedEffect
        estimatedExportKb = null
        delay(500L)
        val bmp = workingBitmap ?: return@LaunchedEffect
        estimatedExportKb = withContext(Dispatchers.Default) {
            if (exportConfig.targetKb != null && exportConfig.format == ExportImageFormat.JPG) {
                exportConfig.targetKb
            } else {
                val bytes = if (exportConfig.format == ExportImageFormat.JPG) {
                    PhotoProcessingUtils.encodeJpegWithDpi(bmp, exportConfig.quality, exportConfig.dpi)
                } else {
                    PhotoProcessingUtils.encodePngWithDpi(bmp, exportConfig.dpi)
                }
                (bytes.size / 1024f).roundToInt().coerceAtLeast(1)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { previewBitmap = null }
    }

    // Pickers
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val galleryPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val targetTool = pendingQuickTool
        pendingQuickTool = null
        if (uri != null) {
            scope.launch {
                isProcessing = true
                processingLabel = "Decoding photo..."
                val decoded = PhotoExtenderStorageHelper.decodeBitmapFromUri(context, uri, MAX_FULL_RES_SIDE)
                isProcessing = false
                if (decoded != null) {
                    loadNewWorkspaceBitmap(decoded, true, targetTool?.label ?: "Gallery")
                    when (targetTool) {
                        PhotoQuickTool.PASSPORT -> {
                            selectedCategory = EditorCategory.ID
                            showOvalGuide = true
                            signatureScanMode = false
                        }
                        PhotoQuickTool.AI_EXTEND -> {
                            selectedCategory = EditorCategory.AI
                            aiSubMode = AiSubMode.EXTEND
                        }
                        PhotoQuickTool.ERASER -> {
                            selectedCategory = EditorCategory.AI
                            aiSubMode = AiSubMode.ERASER
                        }
                        PhotoQuickTool.CUTOUT -> {
                            selectedCategory = EditorCategory.AI
                            aiSubMode = AiSubMode.REMOVE_BG
                        }
                        PhotoQuickTool.UPSCALE -> {
                            selectedCategory = EditorCategory.AI
                            aiSubMode = AiSubMode.UPSCALE
                        }
                        PhotoQuickTool.RETOUCH -> {
                            selectedCategory = EditorCategory.RETOUCH
                        }
                        PhotoQuickTool.SIGNATURE -> {
                            selectedCategory = EditorCategory.ID
                            signatureScanMode = true
                            showOvalGuide = false
                        }
                        PhotoQuickTool.A4_PRINT, null -> Unit
                    }
                } else {
                    showSnackbar("Unable to open image.")
                }
            }
        }
    }

    val pipPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val decoded = PhotoExtenderStorageHelper.decodeBitmapFromUri(context, uri, 900)
                if (decoded != null) {
                    val savedPath = withContext(Dispatchers.IO) {
                        val dir = File(context.cacheDir, "editor_pip").apply { mkdirs() }
                        val f = File(dir, "pip_${System.currentTimeMillis()}.png")
                        FileOutputStream(f).use { decoded.compress(Bitmap.CompressFormat.PNG, 100, it) }
                        f.absolutePath
                    }
                    decoded.recycle()
                    val pip = EditorLayer.PipImageLayer(imagePath = savedPath)
                    layers = layers + pip
                    selectedLayerId = pip.id
                    hasUnsavedChanges = true
                    showSnackbar("Photo overlay added")
                }
            }
        }
    }

    val collagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 6)
    ) { uris ->
        if (uris.size >= 2) {
            scope.launch {
                isProcessing = true
                processingLabel = "Building collage..."
                try {
                    val bitmaps = uris.mapNotNull { PhotoExtenderStorageHelper.decodeBitmapFromUri(context, it, 900) }
                    val layout = when (bitmaps.size) {
                        2 -> CollageLayout.TWO_VERT
                        3 -> CollageLayout.THREE_GRID
                        4 -> CollageLayout.FOUR_GRID
                        5 -> CollageLayout.FIVE_MIX
                        else -> CollageLayout.SIX_GRID
                    }
                    val collage = PhotoProcessingUtils.renderCollageBitmap(bitmaps, layout)
                    bitmaps.forEach { if (!it.isRecycled) it.recycle() }
                    loadNewWorkspaceBitmap(collage, true, "Collage")
                } finally {
                    isProcessing = false
                }
            }
        } else if (uris.size == 1) {
            showSnackbar("Pick 2–6 photos for a collage grid.")
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { ok ->
        val uri = pendingCameraUri
        if (ok && uri != null) {
            scope.launch {
                isProcessing = true
                processingLabel = "Loading capture..."
                val decoded = PhotoExtenderStorageHelper.decodeBitmapFromUri(context, uri, MAX_FULL_RES_SIDE)
                isProcessing = false
                if (decoded != null) loadNewWorkspaceBitmap(decoded, true, "Camera")
                else showSnackbar("Unable to read camera photo.")
            }
        }
    }

    fun launchCameraCapture() {
        try {
            val uri = PhotoExtenderStorageHelper.createTempCameraUri(context)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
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
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchCameraCapture()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun requestClose() {
        if (workingBitmap != null && hasUnsavedChanges) {
            showExitConfirm = true
        } else if (workingBitmap != null) {
            workingBitmap = null
            previewBitmap = null
            originalBitmap = null
            hasUnsavedChanges = false
        } else {
            onBack()
        }
    }

    BackHandler(enabled = !embeddedInShell || workingBitmap != null) { requestClose() }

    val extendReadyToApply = selectedCategory == EditorCategory.AI &&
        aiSubMode == AiSubMode.EXTEND &&
        extendPadState.hasExpansion()

    val hasPendingDraft = !adjustParams.isIdentity() ||
        selectedFilter != FilterPreset.ORIGINAL ||
        !cropParams.isIdentity() ||
        borderConfig.style != BorderStyle.NONE ||
        extendReadyToApply ||
        (selectedCategory == EditorCategory.AI && aiSubMode == AiSubMode.ERASER && eraserStrokes.isNotEmpty())

    val confirmBarTitle = when {
        extendReadyToApply -> {
            val rLabel = if (extenderRatio == ExtenderAspectPreset.CUSTOM) "Free" else extenderRatio.label
            "AI Extend • $rLabel • ${extendPadState.activeSideLabel()}"
        }
        selectedCategory == EditorCategory.AI && aiSubMode == AiSubMode.ERASER && eraserStrokes.isNotEmpty() -> {
            "Magic Eraser • ${eraserStrokes.size} stroke${if (eraserStrokes.size == 1) "" else "s"}"
        }
        !cropParams.isIdentity() -> "Crop & Fit • ${cropParams.aspectRatio.label}"
        selectedFilter != FilterPreset.ORIGINAL -> "Filter • ${selectedFilter.label}"
        borderConfig.style != BorderStyle.NONE -> "Frame • ${borderConfig.style.label}"
        else -> selectedCategory.label
    }

    // Live 60fps GPU ColorMatrix
    val liveColorFilter = remember(adjustParams, selectedFilter, isComparingOriginal) {
        if (isComparingOriginal || (adjustParams.isIdentity() && selectedFilter == FilterPreset.ORIGINAL)) {
            null
        } else {
            val cm = PhotoProcessingUtils.buildAdjustColorMatrix(adjustParams, selectedFilter)
            ColorFilter.colorMatrix(ColorMatrix(cm.array))
        }
    }

    // Core action helpers
    suspend fun buildFinalExportBitmap(): Bitmap? {
        val base = workingBitmap ?: return null
        var work = base
        if (!adjustParams.isIdentity() || selectedFilter != FilterPreset.ORIGINAL) {
            work = PhotoProcessingUtils.applyAdjustAndFilterToBitmap(work, adjustParams, selectedFilter)
        }
        if (borderConfig.style != BorderStyle.NONE) {
            work = PhotoProcessingUtils.applyBorderFrame(work, borderConfig)
        }
        if (layers.isNotEmpty() || drawStrokes.isNotEmpty()) {
            work = PhotoProcessingUtils.compositeEditorLayers(work, layers, drawStrokes, context)
        }
        return work
    }

    fun runExtendPhoto() {
        val src = workingBitmap ?: return
        if (!extendPadState.hasExpansion()) {
            showSnackbar("Drag an edge or pick a ratio to extend.")
            return
        }
        val exactCfg = extendPadState.toExactExtenderConfig(src.width, src.height, extenderFillMode, extenderRatio)
        startCancelableTask("Extending canvas...") { flag ->
            val t0 = System.currentTimeMillis()
            try {
                val res = InpaintingEngine.extendPhotoWithRoute(
                    context = context,
                    sourceBitmap = src,
                    config = exactCfg,
                    cancelFlag = flag,
                    onStageUpdate = { stage -> processingLabel = stage }
                )
                if (flag.get()) return@startCancelableTask
                val elapsedSec = (System.currentTimeMillis() - t0) / 1000f
                val timedBadge = "${res.routeBadge} • ${String.format(Locale.US, "%.1fs", elapsedSec)}"
                transientEngineBadge = timedBadge
                commitBitmapStep(res.bitmap, "Extended (${res.routeBadge})", res.routeBadge, triggerRevealFlash = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!flag.get()) showSnackbar(e.message ?: "Extend failed.")
            }
        }
    }

    fun runCutoutOrBgReplace(subjectMode: BlurSubjectMode, replaceBg: Boolean) {
        val src = workingBitmap ?: return
        startCancelableTask("Segmenting subject...") { flag ->
            val t0 = System.currentTimeMillis()
            try {
                val mask = CutoutEngine.generateSubjectMask(
                    context = context,
                    sourceBitmap = src,
                    subjectMode = subjectMode,
                    cancelFlag = flag,
                    onProgress = { prog -> processingLabel = prog.stageName }
                )
                if (flag.get()) return@startCancelableTask
                cutoutMask = mask
                val out = withContext(Dispatchers.Default) {
                    val w = src.width
                    val h = src.height
                    val result = try {
                        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    } catch (_: OutOfMemoryError) {
                        return@withContext null
                    }
                    val px = try { IntArray(w * h) } catch (_: OutOfMemoryError) { result.recycle(); return@withContext null }
                    src.getPixels(px, 0, w, 0, 0, w, h)
                    val alpha = mask.baseAlpha
                    val outPx = try { IntArray(w * h) } catch (_: OutOfMemoryError) { result.recycle(); return@withContext null }

                    val blurredBg: IntArray? = if (replaceBg && bgConfig.mode == BackgroundMode.BLUR) {
                        px.copyOf().also {
                            val r = (min(w, h) * 0.02f * bgConfig.blurStrength).roundToInt().coerceIn(3, 22)
                            PhotoProcessingUtils.boxBlurArgbInPlace(it, w, h, r)
                        }
                    } else null

                    for (i in 0 until w * h) {
                        val aF = alpha[i].coerceIn(0f, 1f)
                        val fg = px[i]
                        val fgR = (fg ushr 16) and 0xFF
                        val fgG = (fg ushr 8) and 0xFF
                        val fgB = fg and 0xFF
                        if (!replaceBg || bgConfig.mode == BackgroundMode.TRANSPARENT) {
                            val aOut = (aF * 255f).roundToInt().coerceIn(0, 255)
                            outPx[i] = (aOut shl 24) or (fgR shl 16) or (fgG shl 8) or fgB
                        } else {
                            val bgArgb = when (bgConfig.mode) {
                                BackgroundMode.SOLID -> bgConfig.solidArgb
                                BackgroundMode.GRADIENT -> {
                                    val t = (i / w).toFloat() / h.coerceAtLeast(1)
                                    PhotoProcessingUtils.lerpRgb(bgConfig.solidArgb, bgConfig.gradientEndArgb, t)
                                }
                                BackgroundMode.BLUR -> blurredBg?.get(i) ?: fg
                                else -> bgConfig.solidArgb
                            }
                            val rr = (fgR * aF + ((bgArgb ushr 16) and 0xFF) * (1f - aF)).roundToInt().coerceIn(0, 255)
                            val gg = (fgG * aF + ((bgArgb ushr 8) and 0xFF) * (1f - aF)).roundToInt().coerceIn(0, 255)
                            val bb = (fgB * aF + (bgArgb and 0xFF) * (1f - aF)).roundToInt().coerceIn(0, 255)
                            outPx[i] = (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
                        }
                    }
                    result.setPixels(outPx, 0, w, 0, 0, w, h)
                    result
                }
                if (out == null) {
                    if (!flag.get()) showSnackbar("Low memory while processing image. Try a smaller photo.")
                    return@startCancelableTask
                }
                if (flag.get()) return@startCancelableTask
                val label = when (subjectMode) {
                    BlurSubjectMode.PERSON -> "ML Kit Cutout"
                    BlurSubjectMode.HD_HAIR -> "MODNet Hair"
                    BlurSubjectMode.PRODUCT -> "U²-Netp Object"
                }
                val elapsedSec = (System.currentTimeMillis() - t0) / 1000f
                transientEngineBadge = "$label • ${String.format(Locale.US, "%.1fs", elapsedSec)}"
                commitBitmapStep(out, if (replaceBg) "Background updated" else "$label applied", label, triggerRevealFlash = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!flag.get()) showSnackbar(e.message ?: "Cutout failed. Check AI Models folder.")
            }
        }
    }

    fun runMagicEraser() {
        val src = workingBitmap ?: return
        if (eraserStrokes.isEmpty()) return
        val strokesSnapshot = eraserStrokes
        startCancelableTask("Erasing objects...") { flag ->
            val t0 = System.currentTimeMillis()
            try {
                val (erased, badge) = InpaintingEngine.eraseObjectsWithRouter(
                    context = context,
                    sourceBitmap = src,
                    strokes = strokesSnapshot,
                    mode = eraserFillMode,
                    cancelFlag = flag
                )
                if (flag.get()) return@startCancelableTask
                eraserStrokes = emptyList()
                val elapsedSec = (System.currentTimeMillis() - t0) / 1000f
                transientEngineBadge = "$badge • ${String.format(Locale.US, "%.1fs", elapsedSec)}"
                commitBitmapStep(erased, "Erased ($badge)", badge, triggerRevealFlash = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!flag.get()) showSnackbar(e.message ?: "Erase failed.")
            }
        }
    }

    fun commitDraft() {
        val current = workingBitmap ?: return
        if (selectedCategory == EditorCategory.AI && aiSubMode == AiSubMode.EXTEND) {
            runExtendPhoto()
            return
        }
        if (selectedCategory == EditorCategory.AI && aiSubMode == AiSubMode.ERASER && eraserStrokes.isNotEmpty()) {
            runMagicEraser()
            return
        }
        startCancelableTask("Applying...") {
            val t0 = System.currentTimeMillis()
            var out = current
            var appliedAny = false
            if (!adjustParams.isIdentity() || selectedFilter != FilterPreset.ORIGINAL) {
                out = PhotoProcessingUtils.applyAdjustAndFilterToBitmap(out, adjustParams, selectedFilter)
                adjustParams = AdjustParams.IDENTITY
                selectedFilter = FilterPreset.ORIGINAL
                appliedAny = true
            }
            if (!cropParams.isIdentity()) {
                out = PhotoProcessingUtils.applyCropAndFit(out, cropParams)
                cropParams = CropFitParams()
                canvasScale = 1f
                canvasOffsetX = 0f
                canvasOffsetY = 0f
                appliedAny = true
            }
            if (borderConfig.style != BorderStyle.NONE) {
                out = PhotoProcessingUtils.applyBorderFrame(out, borderConfig)
                borderConfig = BorderFrameConfig()
                appliedAny = true
            }
            if (appliedAny) {
                val elapsedSec = (System.currentTimeMillis() - t0) / 1000f
                transientEngineBadge = "Applied • ${String.format(Locale.US, "%.1fs", elapsedSec)}"
                commitBitmapStep(out, "Applied", triggerRevealFlash = true)
            }
        }
    }

    fun discardDraft() {
        adjustParams = AdjustParams.IDENTITY
        selectedFilter = FilterPreset.ORIGINAL
        cropParams = CropFitParams()
        borderConfig = BorderFrameConfig()
        eraserStrokes = emptyList()
        liveEraserPoints = emptyList()
        if (selectedCategory == EditorCategory.AI && aiSubMode == AiSubMode.EXTEND) {
            extendDirection = ExtendAnchorDirection.FREE
            extendPadState = ExtendPadState()
        }
    }

    fun runPrintSheetAction(mode: String) {
        scope.launch {
            isProcessing = true
            processingLabel = "Rendering ${selectedPaper.label} sheet..."
            try {
                val base = buildFinalExportBitmap() ?: return@launch
                val preset = PassportPresetsCatalog.presets.firstOrNull { it.id == selectedPresetId }
                    ?: PassportPresetsCatalog.presets.first()
                val slot = PassportCustomerSlot(
                    id = "main",
                    label = preset.name,
                    photoBitmap = base,
                    copies = copiesPerSheet,
                    widthMm = preset.widthMm,
                    heightMm = preset.heightMm
                )
                val sheetCfg = PrintSheetConfig(paperPreset = selectedPaper)
                val rendered = PassportSheetRenderer.renderPrintSheet(listOf(slot), sheetCfg)
                when (mode) {
                    "jpg" -> {
                        val bytes = PhotoProcessingUtils.encodeJpegWithDpi(rendered.bitmap, 94, 300)
                        val res = PhotoProcessingUtils.saveImageBytesToGallery(
                            context, bytes, "GlassFinder_Sheet_${selectedPaper.name}", ExtenderOutputFormat.JPG
                        )
                        res.onSuccess { showSnackbar("Saved $it (${rendered.placedCount} photos)") }
                            .onFailure { showSnackbar(it.message ?: "Save failed.") }
                    }
                    "pdf" -> {
                        val pdfBytes = PassportSheetRenderer.exportPrintSheetPdfBytes(
                            rendered.bitmap, selectedPaper.widthIn, selectedPaper.heightIn
                        )
                        val res = PhotoProcessingUtils.savePdfBytesToDocuments(
                            context, pdfBytes, "GlassFinder_Sheet_${selectedPaper.name}"
                        )
                        res.onSuccess { showSnackbar("Exported PDF: $it") }
                            .onFailure { showSnackbar(it.message ?: "PDF export failed.") }
                    }
                    "print" -> {
                        val res = PassportSheetRenderer.printSheetViaSystemSpooler(
                            context, rendered.bitmap, selectedPaper
                        )
                        res.onFailure { showSnackbar(it.message ?: "Print failed.") }
                    }
                }
            } finally {
                isProcessing = false
            }
        }
    }

    // Animated transition between State A (Upload-First) and State B (Pro Darkroom Editor)
    AnimatedContent(
        targetState = workingBitmap != null,
        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(150)) },
        label = "studio_state_switch",
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvasBg)
            .then(if (embeddedInShell && workingBitmap == null) Modifier else Modifier.statusBarsPadding())
            .navigationBarsPadding()
    ) { hasPhoto ->
        if (!hasPhoto) {
            // =========================================================================
            // STATE A: PRO UPLOAD-FIRST START SCREEN (AIRY, NO WALL OF TOOL CARDS!)
            // =========================================================================
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.canvasBg)
            ) {
                if (!embeddedInShell) {
                    // Standalone 56.dp Top Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("editor_home_back")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = palette.textPrimary
                            )
                        }
                        Text(
                            text = "Photo Studio",
                            style = studioText(17f, FontWeight.SemiBold, palette.textPrimary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            onClick = { showModelsSheet = true },
                            shape = CircleShape,
                            color = palette.pillBg,
                            border = BorderStroke(0.5.dp, palette.hairline),
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .defaultMinSize(minHeight = 36.dp)
                                .testTag("editor_home_models_folder")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (registryState.readyCount > 0) palette.statusGreen else palette.textSecondary)
                                )
                                Text(
                                    text = "AI • ${registryState.readyCount}",
                                    style = studioText(12f, FontWeight.SemiBold, palette.textPrimary, tabular = true)
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(Modifier.weight(0.6f).height(24.dp))

                    // Elevated Studio Upload Stage
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = palette.trayBg,
                        border = BorderStroke(1.dp, palette.hairline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 480.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(palette.accentSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AddPhotoAlternate,
                                    contentDescription = "Open photo",
                                    tint = palette.accent,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Open a photo to edit",
                                style = studioText(20f, FontWeight.SemiBold, palette.textPrimary),
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Passport, AI Extend, Eraser, Retouch & A4 Print in one canvas",
                                style = studioText(13f, FontWeight.Normal, palette.textSecondary),
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    onClick = {
                                        galleryPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    shape = CircleShape,
                                    color = palette.accent,
                                    modifier = Modifier
                                        .weight(1.3f)
                                        .defaultMinSize(minHeight = 50.dp)
                                        .testTag("editor_upload_gallery")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                    ) {
                                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = palette.onAccent, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Choose Photo", style = studioText(14f, FontWeight.SemiBold, palette.onAccent))
                                    }
                                }
                                Surface(
                                    onClick = ::requestCameraPhoto,
                                    shape = CircleShape,
                                    color = palette.pillBg,
                                    border = BorderStroke(0.5.dp, palette.hairline),
                                    modifier = Modifier
                                        .weight(0.9f)
                                        .defaultMinSize(minHeight = 50.dp)
                                        .testTag("editor_upload_camera")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                    ) {
                                        Icon(Icons.Default.CameraAlt, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Camera", style = studioText(13.5f, FontWeight.Medium, palette.textPrimary))
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // 3 Equal-Width Compact Quick-Start Icon Pills
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 480.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuickStartPill(
                            icon = Icons.Default.Print,
                            label = "Print Sheet",
                            palette = palette,
                            onClick = { onOpenPassportStudio(PassportStudioLaunchMode.PRINT_SHEET.id) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("editor_quick_print_sheet")
                        )
                        QuickStartPill(
                            icon = Icons.Default.CropSquare,
                            label = "Blank",
                            palette = palette,
                            onClick = { showBlankCanvasDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("editor_quick_blank")
                        )
                        QuickStartPill(
                            icon = Icons.Default.GridView,
                            label = "Collage",
                            palette = palette,
                            onClick = {
                                collagePicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("editor_quick_collage")
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    // Compact Horizontal Quick-Tool Icon Strip (opens picker directly into that editor tab)
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 480.dp)
                            .testTag("editor_quick_tools_strip")
                    ) {
                        items(PhotoQuickTool.entries, key = { it.name }) { quickTool ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .widthIn(min = 62.dp)
                                    .defaultMinSize(minHeight = 68.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (quickTool == PhotoQuickTool.A4_PRINT) {
                                            onOpenPassportStudio(PassportStudioLaunchMode.PRINT_SHEET.id)
                                        } else {
                                            pendingQuickTool = quickTool
                                            galleryPicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        }
                                    }
                                    .padding(horizontal = 6.dp, vertical = 6.dp)
                                    .testTag("editor_quick_tool_${quickTool.name}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(13.dp))
                                        .background(palette.pillBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = quickTool.icon,
                                        contentDescription = quickTool.label,
                                        tint = palette.accent,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                                Text(
                                    text = quickTool.label,
                                    style = studioText(11f, FontWeight.Medium, palette.textSecondary),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    // Bottom Recent Horizontal Thumbnail Strip (hidden cleanly if empty)
                    if (recentEdits.isNotEmpty()) {
                        Spacer(Modifier.height(28.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 480.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Recent",
                                style = studioText(12.5f, FontWeight.SemiBold, palette.textSecondary),
                                modifier = Modifier.padding(horizontal = 2.dp)
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(recentEdits, key = { it.id }) { item ->
                                    RecentThumbTile(
                                        item = item,
                                        palette = palette,
                                        onClick = {
                                            scope.launch {
                                                val bmp = withContext(Dispatchers.IO) {
                                                    runCatching { BitmapFactory.decodeFile(item.filePath) }.getOrNull()
                                                }
                                                if (bmp != null) loadNewWorkspaceBitmap(bmp, true, "Recent")
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.weight(1f).height(24.dp))

                    Text(
                        text = "Offline AI Studio • Glass Finder by AAKIF",
                        style = studioText(11f, FontWeight.Normal, palette.textSecondary.copy(alpha = 0.7f)),
                        modifier = Modifier.padding(bottom = 18.dp)
                    )
                }
            }
        } else {
            // =========================================================================
            // STATE B: PICSART / LIGHTROOM-STYLE EDGE-TO-EDGE DARKROOM EDITOR
            // =========================================================================
            val drawActive = selectedCategory == EditorCategory.DRAW
            val eraserActive = selectedCategory == EditorCategory.AI && aiSubMode == AiSubMode.ERASER
            val retouchBrushActive = selectedCategory == EditorCategory.RETOUCH && retouchMode != RetouchBrushMode.SKIN_SMOOTH

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.canvasBg)
            ) {
                // A. Compact Top Studio Bar (`50.dp`)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .background(palette.chromeBg)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = ::requestClose, modifier = Modifier.testTag("editor_top_back")) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = palette.textPrimary, modifier = Modifier.size(21.dp))
                    }
                    IconButton(
                        onClick = {
                            scope.launch {
                                history.undo()?.let { restored ->
                                    val prev = rebuildPreview(restored)
                                    workingBitmap = restored
                                    previewBitmap = prev
                                    extendDirection = ExtendAnchorDirection.CENTER
                                    recomputeExtendPad(extenderRatio, ExtendAnchorDirection.CENTER, extenderRoom, restored)
                                    syncHistoryFlags()
                                }
                            }
                        },
                        enabled = canUndo && !isProcessing,
                        modifier = Modifier.testTag("editor_undo_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Undo,
                            contentDescription = "Undo",
                            tint = if (canUndo) palette.textPrimary else palette.textSecondary.copy(alpha = 0.35f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            scope.launch {
                                history.redo()?.let { restored ->
                                    val prev = rebuildPreview(restored)
                                    workingBitmap = restored
                                    previewBitmap = prev
                                    extendDirection = ExtendAnchorDirection.CENTER
                                    recomputeExtendPad(extenderRatio, ExtendAnchorDirection.CENTER, extenderRoom, restored)
                                    syncHistoryFlags()
                                }
                            }
                        },
                        enabled = canRedo && !isProcessing,
                        modifier = Modifier.testTag("editor_redo_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Redo,
                            contentDescription = "Redo",
                            tint = if (canRedo) palette.textPrimary else palette.textSecondary.copy(alpha = 0.35f),
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(Modifier.weight(1f))

                    // Hold-to-Compare Before/After
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onPress = {
                                        isComparingOriginal = true
                                        tryAwaitRelease()
                                        isComparingOriginal = false
                                    }
                                )
                            }
                            .testTag("editor_compare_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Compare,
                            contentDescription = "Hold to compare original",
                            tint = if (isComparingOriginal) palette.accent else palette.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Mini AI Models pill (opens Offline AI Models Folder mid-edit)
                    Surface(
                        onClick = { showModelsSheet = true },
                        shape = CircleShape,
                        color = palette.pillBg,
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .defaultMinSize(minHeight = 32.dp)
                            .testTag("editor_top_models_folder")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (registryState.readyCount > 0) palette.statusGreen else palette.textSecondary)
                            )
                            Text("AI", style = studioText(11f, FontWeight.SemiBold, palette.textPrimary))
                        }
                    }

                    // High-contrast rounded pill Export button
                    Surface(
                        onClick = { showExportSheet = true },
                        shape = CircleShape,
                        color = palette.accent,
                        modifier = Modifier
                            .padding(start = 4.dp, end = 6.dp)
                            .defaultMinSize(minHeight = 34.dp)
                            .testTag("editor_save_button")
                    ) {
                        Text(
                            text = "Export",
                            style = studioText(12.5f, FontWeight.SemiBold, palette.onAccent),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(palette.hairline)
                )

                // B. Full Edge-to-Edge Live Preview Canvas
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(palette.canvasBg),
                    contentAlignment = Alignment.Center
                ) {
                    val activeBmp = if (isComparingOriginal) originalBitmap ?: previewBitmap else previewBitmap
                    val aspect = if (activeBmp != null && activeBmp.height > 0) {
                        (activeBmp.width.toFloat() / activeBmp.height.toFloat()).coerceIn(0.3f, 3.3f)
                    } else 1f
                    val extendInteractiveActive = selectedCategory == EditorCategory.AI &&
                        aiSubMode == AiSubMode.EXTEND &&
                        !isComparingOriginal
                    val commitBorderAlpha by animateFloatAsState(
                        targetValue = if (commitFlashActive) 0.9f else 0f,
                        animationSpec = tween(durationMillis = 220),
                        label = "commit_border_flash"
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(drawActive, eraserActive, retouchBrushActive, extendInteractiveActive) {
                                if (!drawActive && !eraserActive && !retouchBrushActive && !extendInteractiveActive) {
                                    detectTapGestures(
                                        onDoubleTap = {
                                            if (canvasScale > 1.25f) {
                                                canvasScale = 1f
                                                canvasOffsetX = 0f
                                                canvasOffsetY = 0f
                                            } else {
                                                canvasScale = 2.5f
                                            }
                                        }
                                    )
                                }
                            }
                            .pointerInput(drawActive, eraserActive, retouchBrushActive, extendInteractiveActive) {
                                if (!drawActive && !eraserActive && !retouchBrushActive && !extendInteractiveActive) {
                                    detectTransformGestures { _, pan, zoom, _ ->
                                        canvasScale = (canvasScale * zoom).coerceIn(0.7f, 4.5f)
                                        canvasOffsetX += pan.x
                                        canvasOffsetY += pan.y
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val wbRef = workingBitmap
                        if (extendInteractiveActive && activeBmp != null && !activeBmp.isRecycled && wbRef != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(
                                        if (commitBorderAlpha > 0.01f) {
                                            Modifier.border(2.dp, palette.accent.copy(alpha = commitBorderAlpha))
                                        } else Modifier
                                    )
                            ) {
                                ExtendInteractiveCanvasOverlay(
                                    previewBitmap = activeBmp,
                                    fullSrcW = wbRef.width,
                                    fullSrcH = wbRef.height,
                                    padState = extendPadState,
                                    palette = palette,
                                    colorFilter = liveColorFilter,
                                    onPadStateChange = { updated ->
                                        extendDirection = ExtendAnchorDirection.FREE
                                        extendPadState = updated
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        } else if (activeBmp != null && !activeBmp.isRecycled) {
                            Box(
                                modifier = Modifier
                                    .padding(12.dp)
                                    .aspectRatio(aspect)
                                    .graphicsLayer {
                                        scaleX = canvasScale * (if (cropParams.flipH) -1f else 1f)
                                        scaleY = canvasScale * (if (cropParams.flipV) -1f else 1f)
                                        translationX = canvasOffsetX
                                        translationY = canvasOffsetY
                                        rotationZ = (cropParams.rotation90Steps % 4) * 90f + cropParams.straightenDeg
                                    }
                                    .clip(RoundedCornerShape(if (borderConfig.style == BorderStyle.ROUNDED) 18.dp else 2.dp))
                                    .then(
                                        when {
                                            commitBorderAlpha > 0.01f -> Modifier.border(
                                                width = 2.dp,
                                                color = palette.accent.copy(alpha = commitBorderAlpha),
                                                shape = RoundedCornerShape(if (borderConfig.style == BorderStyle.ROUNDED) 18.dp else 2.dp)
                                            )
                                            borderConfig.style != BorderStyle.NONE -> Modifier.border(
                                                width = (borderConfig.widthPx / 6f).coerceIn(1.5f, 12f).dp,
                                                color = Color(borderConfig.colorArgb)
                                            )
                                            else -> Modifier
                                        }
                                    )
                            ) {
                                CheckerboardCanvas(modifier = Modifier.fillMaxSize())

                                Crossfade(
                                    targetState = activeBmp,
                                    animationSpec = tween(durationMillis = 220),
                                    label = "preview_crossfade"
                                ) { bmp ->
                                    if (!bmp.isRecycled) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "Canvas preview",
                                            contentScale = ContentScale.Fit,
                                            colorFilter = liveColorFilter,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }

                                // Crop rule-of-thirds overlay
                                if (selectedCategory == EditorCategory.CROP && !isComparingOriginal) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val gridColor = Color.White.copy(alpha = 0.55f)
                                        drawLine(gridColor, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), 1f)
                                        drawLine(gridColor, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), 1f)
                                        drawLine(gridColor, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), 1f)
                                        drawLine(gridColor, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), 1f)
                                        drawRect(Color.White.copy(alpha = 0.85f), style = Stroke(2f))
                                    }
                                }

                                // Passport oval chin-to-crown guide
                                if (showOvalGuide && !isComparingOriginal) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val ow = size.width * 0.56f
                                        val oh = size.height * 0.62f
                                        drawOval(
                                            color = palette.accent.copy(alpha = 0.85f),
                                            topLeft = Offset((size.width - ow) / 2f, size.height * 0.14f),
                                            size = Size(ow, oh),
                                            style = Stroke(width = 2.5f)
                                        )
                                    }
                                }

                                // Magic Eraser brush preview strokes
                                if (eraserStrokes.isNotEmpty() || liveEraserPoints.isNotEmpty()) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val minDim = min(size.width, size.height)
                                        val drawPts: (List<Pair<Float, Float>>, Float) -> Unit = { pts, nr ->
                                            if (pts.size >= 2) {
                                                val p = Path().apply {
                                                    moveTo(pts[0].first * size.width, pts[0].second * size.height)
                                                    for (i in 1 until pts.size) {
                                                        lineTo(pts[i].first * size.width, pts[i].second * size.height)
                                                    }
                                                }
                                                drawPath(
                                                    p,
                                                    color = Color(0xFFEF4444).copy(alpha = 0.55f),
                                                    style = Stroke(width = (nr * 2f * minDim).coerceAtLeast(10f), cap = StrokeCap.Round)
                                                )
                                            }
                                        }
                                        eraserStrokes.forEach { drawPts(it.points, it.normalizedRadius) }
                                        drawPts(liveEraserPoints, eraserRadiusNorm)
                                    }
                                }

                                // Vector Draw overlay
                                if (drawStrokes.isNotEmpty() || liveDrawStroke != null) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val all = if (liveDrawStroke != null) drawStrokes + liveDrawStroke!! else drawStrokes
                                        val minDim = min(size.width, size.height)
                                        all.forEach { st ->
                                            if (st.points.size >= 2) {
                                                val wPx = (st.widthNorm * minDim).coerceAtLeast(2f)
                                                val p0 = st.points.first()
                                                val p1 = st.points.last()
                                                val c = Color(st.colorArgb)
                                                when (st.brush) {
                                                    DrawBrushType.LINE, DrawBrushType.ARROW ->
                                                        drawLine(c, Offset(p0.x * size.width, p0.y * size.height), Offset(p1.x * size.width, p1.y * size.height), wPx, StrokeCap.Round)
                                                    DrawBrushType.RECT ->
                                                        drawRect(c, Offset(min(p0.x, p1.x) * size.width, min(p0.y, p1.y) * size.height), Size(abs(p1.x - p0.x) * size.width, abs(p1.y - p0.y) * size.height), style = Stroke(wPx))
                                                    DrawBrushType.CIRCLE ->
                                                        drawOval(c, Offset(min(p0.x, p1.x) * size.width, min(p0.y, p1.y) * size.height), Size(abs(p1.x - p0.x) * size.width, abs(p1.y - p0.y) * size.height), style = Stroke(wPx))
                                                    else -> {
                                                        val path = Path().apply {
                                                            moveTo(p0.x * size.width, p0.y * size.height)
                                                            for (i in 1 until st.points.size) {
                                                                lineTo(st.points[i].x * size.width, st.points[i].y * size.height)
                                                            }
                                                        }
                                                        drawPath(path, c.copy(alpha = if (st.brush == DrawBrushType.SOFT) 0.45f else 1f), style = Stroke(wPx, cap = StrokeCap.Round))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Non-destructive interactive layers (Text, Sticker, Suit, PIP)
                                if (!isComparingOriginal) {
                                    layers.filter { it.visible }.forEach { layer ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .graphicsLayer {
                                                    translationX = (layer.xNorm - 0.5f) * size.width
                                                    translationY = (layer.yNorm - 0.5f) * size.height
                                                    scaleX = layer.scale
                                                    scaleY = layer.scale
                                                    rotationZ = layer.rotationDeg
                                                    alpha = layer.opacity
                                                }
                                                .pointerInput(layer.id, layer.locked) {
                                                    if (!layer.locked) {
                                                        detectTransformGestures { _, pan, zoom, rot ->
                                                            selectedLayerId = layer.id
                                                            val nx = (layer.xNorm + pan.x / size.width.coerceAtLeast(1)).coerceIn(0.05f, 0.95f)
                                                            val ny = (layer.yNorm + pan.y / size.height.coerceAtLeast(1)).coerceIn(0.05f, 0.95f)
                                                            val ns = (layer.scale * zoom).coerceIn(0.3f, 3.5f)
                                                            layers = layers.map {
                                                                if (it.id == layer.id) it.copyBase(nx, ny, ns, it.rotationDeg + rot) else it
                                                            }
                                                            hasUnsavedChanges = true
                                                        }
                                                    }
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            when (layer) {
                                                is EditorLayer.TextLayer -> {
                                                    Text(
                                                        text = layer.text,
                                                        style = studioText(layer.textSizeSp, if (layer.isBold) FontWeight.Bold else FontWeight.Medium, Color(layer.colorArgb)),
                                                        modifier = if (layer.bgColorArgb != null) {
                                                            Modifier
                                                                .clip(RoundedCornerShape(8.dp))
                                                                .background(Color(layer.bgColorArgb))
                                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                                        } else Modifier
                                                    )
                                                }
                                                is EditorLayer.StickerLayer -> {
                                                    Surface(shape = CircleShape, color = Color(layer.tintArgb), border = BorderStroke(1.5.dp, Color.White)) {
                                                        Text(layer.sticker.badgeText, style = studioText(13f, FontWeight.Bold, Color.White), modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp))
                                                    }
                                                }
                                                is EditorLayer.SuitOverlayLayer -> {
                                                    Surface(shape = RoundedCornerShape(8.dp), color = palette.trayBg.copy(alpha = 0.85f), border = BorderStroke(1.dp, palette.accent)) {
                                                        Text("Suit: ${layer.suitStyle.label}", style = studioText(11f, FontWeight.SemiBold, palette.textPrimary), modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                                                    }
                                                }
                                                is EditorLayer.PipImageLayer -> {
                                                    val pipBmp = remember(layer.imagePath) { runCatching { BitmapFactory.decodeFile(layer.imagePath) }.getOrNull() }
                                                    if (pipBmp != null) {
                                                        Image(
                                                            bitmap = pipBmp.asImageBitmap(),
                                                            contentDescription = layer.label,
                                                            modifier = Modifier
                                                                .size(116.dp)
                                                                .clip(RoundedCornerShape(10.dp))
                                                                .border(if (layer.id == selectedLayerId) 1.5.dp else 0.dp, palette.accent, RoundedCornerShape(10.dp))
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Touch capture for Draw, Magic Eraser, or Retouch Spot Brush
                                if (drawActive) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .pointerInput(drawBrush, drawColorArgb, drawWidthNorm) {
                                                detectDragGestures(
                                                    onDragStart = { start ->
                                                        val p = NormPoint((start.x / size.width).coerceIn(0f, 1f), (start.y / size.height).coerceIn(0f, 1f))
                                                        liveDrawStroke = DrawStroke(brush = drawBrush, colorArgb = drawColorArgb, widthNorm = drawWidthNorm, points = listOf(p, p))
                                                    },
                                                    onDrag = { ch, _ ->
                                                        ch.consume()
                                                        val p = NormPoint((ch.position.x / size.width).coerceIn(0f, 1f), (ch.position.y / size.height).coerceIn(0f, 1f))
                                                        liveDrawStroke = liveDrawStroke?.let { it.copy(points = it.points + p) }
                                                    },
                                                    onDragEnd = {
                                                        liveDrawStroke?.let {
                                                            drawStrokes = drawStrokes + it
                                                            hasUnsavedChanges = true
                                                        }
                                                        liveDrawStroke = null
                                                    },
                                                    onDragCancel = { liveDrawStroke = null }
                                                )
                                            }
                                    )
                                } else if (eraserActive) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .pointerInput(eraserRadiusNorm) {
                                                detectDragGestures(
                                                    onDragStart = { start ->
                                                        liveEraserPoints = listOf((start.x / size.width).coerceIn(0f, 1f) to (start.y / size.height).coerceIn(0f, 1f))
                                                    },
                                                    onDrag = { ch, _ ->
                                                        ch.consume()
                                                        liveEraserPoints = liveEraserPoints + ((ch.position.x / size.width).coerceIn(0f, 1f) to (ch.position.y / size.height).coerceIn(0f, 1f))
                                                    },
                                                    onDragEnd = {
                                                        if (liveEraserPoints.isNotEmpty()) {
                                                            eraserStrokes = eraserStrokes + EraserBrushStroke(liveEraserPoints, eraserRadiusNorm)
                                                        }
                                                        liveEraserPoints = emptyList()
                                                    },
                                                    onDragCancel = { liveEraserPoints = emptyList() }
                                                )
                                            }
                                    )
                                } else if (retouchBrushActive) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .pointerInput(retouchMode, retouchRadius) {
                                                detectTapGestures { offset ->
                                                    val src = workingBitmap ?: return@detectTapGestures
                                                    val xn = (offset.x / size.width).coerceIn(0f, 1f)
                                                    val yn = (offset.y / size.height).coerceIn(0f, 1f)
                                                    scope.launch {
                                                        val updated = when (retouchMode) {
                                                            RetouchBrushMode.BLEMISH_HEAL -> PhotoProcessingUtils.applyBlemishHealAtPoint(src, xn, yn, retouchRadius)
                                                            RetouchBrushMode.BRIGHTEN, RetouchBrushMode.DODGE -> PhotoProcessingUtils.applyDodgeBurnAtPoint(src, xn, yn, retouchRadius, lighten = true)
                                                            RetouchBrushMode.BURN -> PhotoProcessingUtils.applyDodgeBurnAtPoint(src, xn, yn, retouchRadius, lighten = false)
                                                            else -> src
                                                        }
                                                        if (updated !== src) commitBitmapStep(updated)
                                                    }
                                                }
                                            }
                                    )
                                }
                            }
                        }

                        // Floating micro-pill at bottom-left (`engine • W×H` or live Extend dimensions)
                        workingBitmap?.let { wb ->
                            val pillLabel = if (extendInteractiveActive) {
                                extendPadState.pixelBreakdown(wb.width, wb.height).summaryPill()
                            } else {
                                transientEngineBadge ?: "$engineBadge • ${wb.width}×${wb.height}"
                            }
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.62f),
                                border = BorderStroke(
                                    0.5.dp,
                                    if (extendInteractiveActive && extendPadState.hasExpansion()) palette.accent.copy(alpha = 0.65f)
                                    else Color.White.copy(alpha = 0.14f)
                                ),
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(10.dp)
                                    .testTag("editor_dimensions_pill")
                            ) {
                                Text(
                                    text = pillLabel,
                                    style = studioText(10f, FontWeight.SemiBold, Color.White.copy(alpha = 0.94f), tabular = true),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }

                        if (isComparingOriginal) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 10.dp)
                            ) {
                                Text("Original", style = studioText(11f, FontWeight.SemiBold, Color.White), modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                            }
                        }

                        if (isProcessing) {
                            StudioLoadingOverlay(
                                statusMessage = processingLabel,
                                accentColor = palette.accent,
                                onCancel = { cancelActiveProcessing(showToast = true) }
                            )
                        }
                    }
                }

                // C. Pinned Non-Scrolling Confirm Strip (`42.dp`, shown whenever a tool draft is active)
                if (hasPendingDraft) {
                    SubToolConfirmBar(
                        title = confirmBarTitle,
                        palette = palette,
                        isBusy = isProcessing,
                        onCancel = ::discardDraft,
                        onApply = ::commitDraft
                    )
                }

                // D. Contextual Slide-Up Tool Tray (`12.dp` top corners, flat tonal darkroom surface)
                Surface(
                    color = palette.trayBg,
                    shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AnimatedContent(
                        targetState = selectedCategory,
                        transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(100)) },
                        label = "studio_tray_switch"
                    ) { cat ->
                        when (cat) {
                            EditorCategory.AI -> StudioAiTray(
                                palette = palette,
                                aiMode = aiSubMode,
                                registryState = registryState,
                                extenderFillMode = extenderFillMode,
                                extenderRatio = extenderRatio,
                                extendDirection = extendDirection,
                                extenderRoom = extenderRoom,
                                eraserFillMode = eraserFillMode,
                                eraserRadiusNorm = eraserRadiusNorm,
                                eraserStrokeCount = eraserStrokes.size,
                                bokehStrength = bokehStrength,
                                onSelectAiMode = { mode ->
                                    aiSubMode = mode
                                    if (mode == AiSubMode.EXTEND && !extendPadState.hasExpansion()) {
                                        extendDirection = ExtendAnchorDirection.CENTER
                                        recomputeExtendPad(extenderRatio, ExtendAnchorDirection.CENTER, extenderRoom)
                                    }
                                },
                                onExtenderFillModeChange = { extenderFillMode = it },
                                onExtenderRatioChange = { ratio ->
                                    extenderRatio = ratio
                                    val nextDir = if (extendDirection == ExtendAnchorDirection.FREE) ExtendAnchorDirection.CENTER else extendDirection
                                    extendDirection = nextDir
                                    recomputeExtendPad(ratio, nextDir, extenderRoom)
                                },
                                onExtendDirectionChange = { dir ->
                                    extendDirection = dir
                                    recomputeExtendPad(extenderRatio, dir, extenderRoom)
                                },
                                onExtenderRoomChange = { rm ->
                                    extenderRoom = rm
                                    val nextDir = if (extendDirection == ExtendAnchorDirection.FREE) ExtendAnchorDirection.CENTER else extendDirection
                                    extendDirection = nextDir
                                    recomputeExtendPad(extenderRatio, nextDir, rm)
                                },
                                onResetExtendFrame = {
                                    extendDirection = ExtendAnchorDirection.CENTER
                                    extenderRoom = 0.25f
                                    recomputeExtendPad(extenderRatio, ExtendAnchorDirection.CENTER, 0.25f)
                                },
                                onEraserModeChange = { eraserFillMode = it },
                                onEraserRadiusChange = { eraserRadiusNorm = it },
                                onEraserUndo = { if (eraserStrokes.isNotEmpty()) eraserStrokes = eraserStrokes.dropLast(1) },
                                onEraserClear = { eraserStrokes = emptyList() },
                                onRunCutout = { mode -> runCutoutOrBgReplace(mode, replaceBg = false) },
                                onBokehStrengthChange = { bokehStrength = it },
                                onRunBokeh = {
                                    val prev = bgConfig
                                    bgConfig = bgConfig.copy(mode = BackgroundMode.BLUR, blurStrength = bokehStrength)
                                    runCutoutOrBgReplace(BlurSubjectMode.PERSON, replaceBg = true)
                                    bgConfig = prev
                                },
                                onRunUpscale = { factor ->
                                    val src = workingBitmap ?: return@StudioAiTray
                                    startCancelableTask("Upscaling ${factor.name}...") { flag ->
                                        val t0 = System.currentTimeMillis()
                                        try {
                                            val up = UpscalerEngine.upscaleSmart(
                                                context = context,
                                                sourceBitmap = src,
                                                scale = factor,
                                                fastModeFor2x = true,
                                                enableSharpness = true,
                                                enableDenoise = false,
                                                cancelFlag = flag,
                                                onProgress = { processingLabel = it.stageName }
                                            )
                                            if (flag.get()) return@startCancelableTask
                                            val elapsedSec = (System.currentTimeMillis() - t0) / 1000f
                                            transientEngineBadge = "Upscale • ${String.format(Locale.US, "%.1fs", elapsedSec)}"
                                            commitBitmapStep(up, "Upscaled ${up.width}×${up.height}", "Upscale", triggerRevealFlash = true)
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: Exception) {
                                            if (!flag.get()) showSnackbar(e.message ?: "Upscale failed.")
                                        }
                                    }
                                },
                                onRunAutoEnhance = {
                                    val src = workingBitmap ?: return@StudioAiTray
                                    startCancelableTask("Auto enhancing...") { flag ->
                                        val t0 = System.currentTimeMillis()
                                        val enhanced = PhotoProcessingUtils.applyAutoEnhance(src)
                                        if (flag.get()) return@startCancelableTask
                                        val elapsedSec = (System.currentTimeMillis() - t0) / 1000f
                                        transientEngineBadge = "Auto Enhance • ${String.format(Locale.US, "%.1fs", elapsedSec)}"
                                        commitBitmapStep(enhanced, "Auto Enhanced", "Auto Enhance", triggerRevealFlash = true)
                                    }
                                },
                                onOpenModelsFolder = { showModelsSheet = true }
                            )

                            EditorCategory.ID -> StudioIdTray(
                                palette = palette,
                                selectedPresetId = selectedPresetId,
                                showOvalGuide = showOvalGuide,
                                signatureMode = signatureScanMode,
                                nameStamp = nameStamp,
                                dateStamp = dateStamp,
                                selectedPaper = selectedPaper,
                                copiesPerSheet = copiesPerSheet,
                                onApplyPreset = { preset ->
                                    selectedPresetId = preset.id
                                    val src = workingBitmap ?: return@StudioIdTray
                                    scope.launch {
                                        isProcessing = true
                                        processingLabel = "Formatting ${preset.name}..."
                                        try {
                                            val rendered = PassportSheetRenderer.renderSinglePassportPhoto(
                                                sourceBitmap = src,
                                                maskBuffer = cutoutMask,
                                                config = PassportEditConfig(
                                                    preset = preset,
                                                    bwSignatureInk = signatureScanMode,
                                                    includeNameDateStrip = nameStamp.isNotBlank() || dateStamp.isNotBlank(),
                                                    personNameText = nameStamp,
                                                    photoDateText = dateStamp
                                                )
                                            )
                                            commitBitmapStep(rendered, "${preset.name} ready", preset.badge)
                                        } catch (e: Exception) {
                                            showSnackbar(e.message ?: "ID render failed.")
                                        } finally {
                                            isProcessing = false
                                        }
                                    }
                                },
                                onAutoAlignFace = {
                                    val src = workingBitmap ?: return@StudioIdTray
                                    scope.launch {
                                        isProcessing = true
                                        processingLabel = "Detecting face..."
                                        try {
                                            val res = PassportSheetRenderer.autoAlignFace(src, 35f / 45f)
                                            showOvalGuide = true
                                            showSnackbar(res.statusMessage)
                                        } finally {
                                            isProcessing = false
                                        }
                                    }
                                },
                                onToggleOvalGuide = { showOvalGuide = !showOvalGuide },
                                onAddSuit = { suit ->
                                    val layer = EditorLayer.SuitOverlayLayer(suitStyle = suit)
                                    layers = layers + layer
                                    selectedLayerId = layer.id
                                    hasUnsavedChanges = true
                                },
                                onToggleSignatureScan = { signatureScanMode = !signatureScanMode },
                                onEditNameDateClick = { showNameDateDialog = true },
                                onSelectPaper = { selectedPaper = it },
                                onCopiesChange = { copiesPerSheet = it },
                                onSavePrintSheetJpg = { runPrintSheetAction("jpg") },
                                onExportPrintSheetPdf = { runPrintSheetAction("pdf") },
                                onPrintViaSpooler = { runPrintSheetAction("print") }
                            )

                            EditorCategory.CROP -> StudioCropTray(
                                palette = palette,
                                crop = cropParams,
                                onUpdateCrop = { cropParams = it },
                                onPickFitColor = { activeColorPickerTarget = "fit_bg" }
                            )

                            EditorCategory.ADJUST -> StudioAdjustTray(
                                palette = palette,
                                params = adjustParams,
                                activeControl = activeAdjustControl,
                                onSelectControl = { activeAdjustControl = it },
                                onChangeParams = { adjustParams = it },
                                onAutoFix = {
                                    val src = workingBitmap ?: return@StudioAdjustTray
                                    scope.launch {
                                        isProcessing = true
                                        processingLabel = "Auto fixing..."
                                        try {
                                            val enhanced = PhotoProcessingUtils.applyAutoEnhance(src)
                                            commitBitmapStep(enhanced, "Auto Fix applied", "Auto Fix")
                                        } finally {
                                            isProcessing = false
                                        }
                                    }
                                },
                                onReset = {
                                    adjustParams = AdjustParams.IDENTITY
                                    selectedFilter = FilterPreset.ORIGINAL
                                }
                            )

                            EditorCategory.FILTERS -> StudioFiltersTray(
                                palette = palette,
                                previewThumb = previewBitmap,
                                selectedFilter = selectedFilter,
                                onSelectFilter = { selectedFilter = it }
                            )

                            EditorCategory.RETOUCH -> StudioRetouchTray(
                                palette = palette,
                                mode = retouchMode,
                                smoothStrength = smoothStrength,
                                brushRadiusNorm = retouchRadius,
                                onSelectMode = { retouchMode = it },
                                onSmoothChange = { smoothStrength = it },
                                onRadiusChange = { retouchRadius = it },
                                onApplyFullSmooth = {
                                    val src = workingBitmap ?: return@StudioRetouchTray
                                    scope.launch {
                                        isProcessing = true
                                        processingLabel = "Smoothing..."
                                        try {
                                            val out = PhotoProcessingUtils.applySkinSmooth(src, smoothStrength)
                                            commitBitmapStep(out, "Smooth applied", "Retouch")
                                        } finally {
                                            isProcessing = false
                                        }
                                    }
                                },
                                onToneEven = {
                                    val src = workingBitmap ?: return@StudioRetouchTray
                                    scope.launch {
                                        isProcessing = true
                                        processingLabel = "Evening tone..."
                                        try {
                                            val out = PhotoProcessingUtils.applyAutoEnhance(src)
                                            commitBitmapStep(out, "Tone balanced", "Tone Even")
                                        } finally {
                                            isProcessing = false
                                        }
                                    }
                                }
                            )

                            EditorCategory.BG -> StudioBgTray(
                                palette = palette,
                                bgConfig = bgConfig,
                                onUpdateBg = { bgConfig = it },
                                onOpenCustomBgColor = { activeColorPickerTarget = "bg" },
                                onApplyBgSwap = { runCutoutOrBgReplace(BlurSubjectMode.PERSON, replaceBg = true) }
                            )

                            EditorCategory.TEXT -> StudioTextTray(
                                palette = palette,
                                layerCount = layers.count { it is EditorLayer.TextLayer },
                                onAddText = { addTextAsWatermark = false; showAddTextDialog = true },
                                onAddWatermark = { addTextAsWatermark = true; showAddTextDialog = true },
                                onAddDateStamp = {
                                    val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date())
                                    val layer = EditorLayer.TextLayer(
                                        text = dateStr,
                                        colorArgb = AndroidColor.WHITE,
                                        bgColorArgb = AndroidColor.argb(170, 10, 10, 13),
                                        textSizeSp = 15f,
                                        yNorm = 0.9f
                                    )
                                    layers = layers + layer
                                    selectedLayerId = layer.id
                                    hasUnsavedChanges = true
                                },
                                onClearTextLayers = {
                                    layers = layers.filterNot { it is EditorLayer.TextLayer }
                                }
                            )

                            EditorCategory.DRAW -> StudioDrawTray(
                                palette = palette,
                                drawBrush = drawBrush,
                                drawColorArgb = drawColorArgb,
                                drawWidthNorm = drawWidthNorm,
                                strokeCount = drawStrokes.size,
                                onSelectBrush = { drawBrush = it },
                                onSelectDrawColor = { drawColorArgb = it },
                                onOpenCustomDrawColor = { activeColorPickerTarget = "draw" },
                                onDrawWidthChange = { drawWidthNorm = it },
                                onUndoStroke = { if (drawStrokes.isNotEmpty()) drawStrokes = drawStrokes.dropLast(1) },
                                onClearStrokes = { drawStrokes = emptyList() }
                            )

                            EditorCategory.FRAMES -> StudioFramesTray(
                                palette = palette,
                                borderConfig = borderConfig,
                                onUpdateBorder = { borderConfig = it },
                                onOpenCustomBorderColor = { activeColorPickerTarget = "border" },
                                onAddPip = {
                                    pipPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                onOpenCollage = {
                                    collagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                onOpenStickers = { showStickerDialog = true }
                            )
                        }
                    }
                }

                // E. Persistent 64.dp 10-Category Bottom Icon Rail
                StudioBottomIconRail(
                    selected = selectedCategory,
                    palette = palette,
                    onSelect = { cat ->
                        selectedCategory = cat
                        if (cat == EditorCategory.AI && aiSubMode == AiSubMode.EXTEND && !extendPadState.hasExpansion()) {
                            extendDirection = ExtendAnchorDirection.CENTER
                            recomputeExtendPad(extenderRatio, ExtendAnchorDirection.CENTER, extenderRoom)
                        }
                    }
                )
            }
        }
    }

    // -----------------------------------------------------------------------------------------
    // MODALS & SHEETS
    // -----------------------------------------------------------------------------------------
    if (showModelsSheet) {
        AiModelsFolderSheet(onDismiss = { showModelsSheet = false }, showSnackbar = showSnackbar)
    }

    if (showExitConfirm) {
        AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            containerColor = palette.trayBg,
            title = { Text("Discard unsaved edits?", style = studioText(17f, FontWeight.SemiBold, palette.textPrimary)) },
            text = { Text("Unsaved changes on this photo will be lost.", style = studioText(13f, FontWeight.Normal, palette.textSecondary)) },
            dismissButton = {
                TextButton(onClick = { showExitConfirm = false }) {
                    Text("Keep Editing", style = studioText(13f, FontWeight.SemiBold, palette.accent))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showExitConfirm = false
                    workingBitmap = null
                    previewBitmap = null
                    originalBitmap = null
                    hasUnsavedChanges = false
                }) {
                    Text("Discard", style = studioText(13f, FontWeight.SemiBold, palette.error))
                }
            }
        )
    }

    if (showBlankCanvasDialog) {
        StudioBlankCanvasDialog(
            palette = palette,
            onDismiss = { showBlankCanvasDialog = false },
            onCreate = { w, h, argb ->
                showBlankCanvasDialog = false
                loadNewWorkspaceBitmap(PhotoProcessingUtils.createBlankCanvasBitmap(w, h, argb), true, "Blank")
            }
        )
    }

    if (showAddTextDialog) {
        AddTextLayerDialog(
            isWatermark = addTextAsWatermark,
            onDismiss = { showAddTextDialog = false },
            onAdd = { txt, col, bg, bold ->
                showAddTextDialog = false
                val layer = EditorLayer.TextLayer(
                    text = txt,
                    colorArgb = col,
                    bgColorArgb = bg,
                    isBold = bold,
                    isWatermark = addTextAsWatermark,
                    opacity = if (addTextAsWatermark) 0.72f else 1f,
                    yNorm = if (addTextAsWatermark) 0.88f else 0.5f
                )
                layers = layers + layer
                selectedLayerId = layer.id
                hasUnsavedChanges = true
            }
        )
    }

    if (showStickerDialog) {
        StickerPickerDialog(
            onDismiss = { showStickerDialog = false },
            onPick = { glyph ->
                showStickerDialog = false
                val st = EditorLayer.StickerLayer(sticker = glyph)
                layers = layers + st
                selectedLayerId = st.id
                hasUnsavedChanges = true
            }
        )
    }

    if (showNameDateDialog) {
        var n by remember { mutableStateOf(nameStamp) }
        var d by remember { mutableStateOf(dateStamp) }
        AlertDialog(
            onDismissRequest = { showNameDateDialog = false },
            containerColor = palette.trayBg,
            title = { Text("Name & Date Strip", style = studioText(17f, FontWeight.SemiBold, palette.textPrimary)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = n, onValueChange = { n = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = d, onValueChange = { d = it }, label = { Text("Date (e.g. 18-12-2026)") }, singleLine = true)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNameDateDialog = false }) { Text("Cancel", style = studioText(13f, color = palette.textSecondary)) }
            },
            confirmButton = {
                TextButton(onClick = { nameStamp = n.trim(); dateStamp = d.trim(); showNameDateDialog = false }) {
                    Text("Apply", style = studioText(13f, FontWeight.SemiBold, palette.accent))
                }
            }
        )
    }

    activeColorPickerTarget?.let { target ->
        val initial = when (target) {
            "bg" -> bgConfig.solidArgb
            "border" -> borderConfig.colorArgb
            "fit_bg" -> cropParams.fitBgArgb
            else -> drawColorArgb
        }
        DraftColorPickerDialog(
            title = when (target) {
                "bg" -> "Pick Background Color"
                "border" -> "Pick Frame Color"
                "fit_bg" -> "Pick Fit Color"
                else -> "Pick Brush Color"
            },
            initialArgb = initial,
            onDismiss = { activeColorPickerTarget = null },
            onConfirm = { picked ->
                when (target) {
                    "bg" -> bgConfig = bgConfig.copy(solidArgb = picked)
                    "border" -> borderConfig = borderConfig.copy(colorArgb = picked)
                    "fit_bg" -> cropParams = cropParams.copy(fitBgArgb = picked)
                    else -> drawColorArgb = picked
                }
                activeColorPickerTarget = null
            }
        )
    }

    if (showExportSheet) {
        ModalBottomSheet(
            onDismissRequest = { showExportSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = palette.trayBg,
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
            dragHandle = { BottomSheetDefaults.DragHandle(color = palette.hairline) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Export & Print", style = studioText(18f, FontWeight.SemiBold, palette.textPrimary))
                    Text(
                        text = estimatedExportKb?.let { "~$it KB" } ?: "...",
                        style = studioText(12.5f, FontWeight.SemiBold, palette.accent, tabular = true)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExportImageFormat.entries.forEach { fmt ->
                        StudioPillOption(fmt.label, exportConfig.format == fmt, palette, onClick = { exportConfig = exportConfig.copy(format = fmt) })
                    }
                    listOf(200, 300).forEach { dpi ->
                        StudioPillOption("$dpi DPI", exportConfig.dpi == dpi, palette, onClick = { exportConfig = exportConfig.copy(dpi = dpi) })
                    }
                }

                if (exportConfig.format == ExportImageFormat.JPG) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf<Int?>(null, 20, 30, 50, 100, 200)) { kb ->
                            StudioPillOption(
                                label = if (kb == null) "Auto HQ" else "≤ $kb KB",
                                selected = exportConfig.targetKb == kb,
                                palette = palette,
                                onClick = { exportConfig = exportConfig.copy(targetKb = kb) }
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        onClick = {
                            scope.launch {
                                showExportSheet = false
                                isProcessing = true
                                processingLabel = "Saving..."
                                try {
                                    val finalBmp = buildFinalExportBitmap() ?: return@launch
                                    val bytes = if (exportConfig.format == ExportImageFormat.PNG) {
                                        PhotoProcessingUtils.encodePngWithDpi(finalBmp, exportConfig.dpi)
                                    } else if (exportConfig.targetKb != null) {
                                        PhotoProcessingUtils.compressJpegToTargetKb(finalBmp, exportConfig.targetKb!!, exportConfig.dpi).bytes
                                    } else {
                                        PhotoProcessingUtils.encodeJpegWithDpi(finalBmp, exportConfig.quality, exportConfig.dpi)
                                    }
                                    val extFmt = if (exportConfig.format == ExportImageFormat.PNG) ExtenderOutputFormat.PNG else ExtenderOutputFormat.JPG
                                    val res = PhotoProcessingUtils.saveImageBytesToGallery(context, bytes, "GlassFinder_Edit", extFmt)
                                    PhotoProcessingUtils.saveRecentEditThumbnail(context, finalBmp, "Studio Edit")
                                    res.onSuccess { name ->
                                        hasUnsavedChanges = false
                                        showSnackbar("Saved $name (${bytes.size / 1024} KB)")
                                    }.onFailure { showSnackbar(it.message ?: "Save failed.") }
                                } finally {
                                    isProcessing = false
                                }
                            }
                        },
                        shape = CircleShape,
                        color = palette.accent,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 46.dp)
                            .testTag("export_save_gallery")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.padding(12.dp)) {
                            Icon(Icons.Default.Save, contentDescription = null, tint = palette.onAccent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save", style = studioText(13.5f, FontWeight.SemiBold, palette.onAccent))
                        }
                    }

                    Surface(
                        onClick = {
                            scope.launch {
                                showExportSheet = false
                                isProcessing = true
                                processingLabel = "Preparing share..."
                                try {
                                    val finalBmp = buildFinalExportBitmap() ?: return@launch
                                    val bytes = if (exportConfig.format == ExportImageFormat.PNG) {
                                        PhotoProcessingUtils.encodePngWithDpi(finalBmp, exportConfig.dpi)
                                    } else {
                                        PhotoProcessingUtils.encodeJpegWithDpi(finalBmp, exportConfig.quality, exportConfig.dpi)
                                    }
                                    PhotoProcessingUtils.shareBytes(
                                        context, bytes, "GlassFinder_Studio",
                                        exportConfig.format.extension, exportConfig.format.mimeType, "Share Photo"
                                    )
                                } finally {
                                    isProcessing = false
                                }
                            }
                        },
                        shape = CircleShape,
                        color = palette.pillBg,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 96.dp, minHeight = 46.dp)
                            .testTag("export_share")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.padding(12.dp)) {
                            Icon(Icons.Default.Share, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share", style = studioText(13.5f, FontWeight.Medium, palette.textPrimary))
                        }
                    }
                }

                // Quick Print Sheet / PDF / Android Print row
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { StudioPillOption("4×6 Sheet", palette = palette, icon = Icons.Default.Print, onClick = { selectedPaper = PrintPaperPreset.PAPER_4X6; showExportSheet = false; runPrintSheetAction("print") }) }
                    item { StudioPillOption("5×7 Sheet", palette = palette, icon = Icons.Default.Print, onClick = { selectedPaper = PrintPaperPreset.PAPER_5X7; showExportSheet = false; runPrintSheetAction("print") }) }
                    item { StudioPillOption("A4 PDF", palette = palette, icon = Icons.Default.PictureAsPdf, onClick = { selectedPaper = PrintPaperPreset.PAPER_A4; showExportSheet = false; runPrintSheetAction("pdf") }) }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun QuickStartPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    palette: StudioPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = palette.trayBg,
        border = BorderStroke(0.5.dp, palette.hairline),
        modifier = modifier.defaultMinSize(minHeight = 52.dp)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = label, tint = palette.accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.height(4.dp))
            Text(label, style = studioText(11.5f, FontWeight.Medium, palette.textPrimary), maxLines = 1)
        }
    }
}

@Composable
private fun RecentThumbTile(
    item: RecentEditItem,
    palette: StudioPalette,
    onClick: () -> Unit
) {
    val thumb = remember(item.filePath) { runCatching { BitmapFactory.decodeFile(item.filePath) }.getOrNull() }
    Box(
        modifier = Modifier
            .size(64.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(palette.pillBg)
            .border(0.5.dp, palette.hairline, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (thumb != null) {
            Image(
                bitmap = thumb.asImageBitmap(),
                contentDescription = item.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun StudioBlankCanvasDialog(
    palette: StudioPalette,
    onDismiss: () -> Unit,
    onCreate: (widthPx: Int, heightPx: Int, bgArgb: Int) -> Unit
) {
    var widthStr by remember { mutableStateOf("1080") }
    var heightStr by remember { mutableStateOf("1080") }
    var bgArgb by remember { mutableStateOf(AndroidColor.WHITE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.trayBg,
        title = { Text("Blank Canvas", style = studioText(17f, FontWeight.SemiBold, palette.textPrimary)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = widthStr,
                        onValueChange = { widthStr = it.filter(Char::isDigit).take(4) },
                        label = { Text("Width px") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = heightStr,
                        onValueChange = { heightStr = it.filter(Char::isDigit).take(4) },
                        label = { Text("Height px") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(EditorColorSwatches.backgroundPresets.take(6), key = { it.first }) { (_, argb) ->
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(if (bgArgb == argb) 2.5.dp else 1.dp, if (bgArgb == argb) palette.accent else palette.hairline, CircleShape)
                                .clickable { bgArgb = argb }
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", style = studioText(13f, color = palette.textSecondary)) }
        },
        confirmButton = {
            TextButton(onClick = {
                onCreate(widthStr.toIntOrNull()?.coerceIn(256, 3000) ?: 1080, heightStr.toIntOrNull()?.coerceIn(256, 3000) ?: 1080, bgArgb)
            }) {
                Text("Create", style = studioText(13f, FontWeight.SemiBold, palette.accent))
            }
        }
    )
}
