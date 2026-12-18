package com.glassfinderpro.aakif

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val MAX_PREVIEW_LONG_SIDE = 800
private const val MAX_FULL_RES_SIDE = 2400

private fun uText(
    sizeSp: Float,
    weight: FontWeight = FontWeight.Normal,
    color: Color = Color.Unspecified
) = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontSize = sizeSp.sp,
    fontWeight = weight,
    letterSpacing = 0.sp,
    color = color
)

/**
 * Unified PicsArt-style single-canvas Photo Editor for **Glass Finder Studio**.
 *
 * - **Upload-First Start Screen:** Gallery (`PickVisualMedia`), Camera, Blank Canvas,
 *   Collage Grid (2–6 photos), Multi-Photo Print Sheet shortcut, Recent Edits strip,
 *   and quick access to the Offline AI Models Folder.
 * - **Live Editor Workspace:** Persistent top bar (Back, Undo/Redo, Hold-to-Compare,
 *   AI Models Folder badge, Save/Export sheet), GPU-accelerated center canvas (`graphicsLayer`
 *   pan/pinch/rotate on fast `<= 800px` preview), live `ColorMatrix` adjustments & filters,
 *   non-destructive overlay layers (Text, Stickers, Suit, PIP), freehand Draw/Shapes,
 *   localized Retouch brush, and 8-category bottom dock.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnifiedPhotoEditorScreen(
    onBack: () -> Unit,
    onOpenPassportStudio: (mode: String) -> Unit,
    onOpenLegacyPhotoTool: (toolKey: String) -> Unit,
    showSnackbar: (String) -> Unit
) {
    val context = LocalContext.current
    val colors = NeoTheme.colors
    val scope = rememberCoroutineScope()

    val registryState by OfflineModelManager.registryState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        OfflineModelManager.refreshAsync(context)
    }

    // Core image state: full-res working bitmap + fast <= 800px GPU preview + original for Compare
    var originalBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var workingBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var cutoutMask by remember { mutableStateOf<PortraitMaskBuffer?>(null) }
    var hasUnsavedChanges by remember { mutableStateOf(false) }

    // Disk-backed bounded 12-step undo/redo history
    val history = remember { EditorHistoryStack(context, maxSteps = 12) }
    var canUndo by remember { mutableStateOf(false) }
    var canRedo by remember { mutableStateOf(false) }

    // Editor navigation & UI state
    var selectedCategory by remember { mutableStateOf(EditorCategory.ADJUST) }
    var activeSubTool by remember { mutableStateOf<EditorSubTool?>(null) }
    var isComparingOriginal by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }
    var processingLabel by remember { mutableStateOf("") }
    var showModelsSheet by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showExitConfirm by remember { mutableStateOf(false) }
    var showBlankCanvasDialog by remember { mutableStateOf(false) }
    var showAddTextDialog by remember { mutableStateOf(false) }
    var addTextAsWatermark by remember { mutableStateOf(false) }
    var showStickerDialog by remember { mutableStateOf(false) }
    var activeColorPickerTarget by remember { mutableStateOf<String?>(null) }

    // Live non-destructive controls
    var adjustParams by remember { mutableStateOf(AdjustParams.IDENTITY) }
    var activeAdjustControl by remember { mutableStateOf(AdjustControl.BRIGHTNESS) }
    var selectedFilter by remember { mutableStateOf(FilterPreset.ORIGINAL) }
    var cropParams by remember { mutableStateOf(CropFitParams()) }
    var bgConfig by remember { mutableStateOf(BackgroundLayerConfig()) }
    var borderConfig by remember { mutableStateOf(BorderFrameConfig()) }
    var selectedPresetId by remember { mutableStateOf<String?>(null) }

    // Retouch & Draw state
    var retouchMode by remember { mutableStateOf(RetouchBrushMode.SKIN_SMOOTH) }
    var smoothStrength by remember { mutableFloatStateOf(0.45f) }
    var retouchBrushRadius by remember { mutableFloatStateOf(0.045f) }
    var isDrawMode by remember { mutableStateOf(false) }
    var drawBrush by remember { mutableStateOf(DrawBrushType.SOLID) }
    var drawColorArgb by remember { mutableStateOf(AndroidColor.parseColor("#2563EB")) }
    var drawWidthNorm by remember { mutableFloatStateOf(0.012f) }
    var drawStrokes by remember { mutableStateOf<List<DrawStroke>>(emptyList()) }
    var liveStroke by remember { mutableStateOf<DrawStroke?>(null) }

    // Layers stack
    var layers by remember { mutableStateOf<List<EditorLayer>>(emptyList()) }
    var selectedLayerId by remember { mutableStateOf<String?>(null) }

    // Canvas GPU transform (graphicsLayer only — zero bitmap rebuild during drag/pinch!)
    var canvasScale by remember { mutableFloatStateOf(1f) }
    var canvasOffsetX by remember { mutableFloatStateOf(0f) }
    var canvasOffsetY by remember { mutableFloatStateOf(0f) }

    // Recent edits loaded strictly on Dispatchers.IO
    var recentEdits by remember { mutableStateOf<List<RecentEditItem>>(emptyList()) }
    LaunchedEffect(workingBitmap == null) {
        if (workingBitmap == null) {
            recentEdits = PhotoProcessingUtils.loadRecentEditThumbnails(context)
        }
    }

    // Export config & debounced size estimate
    var exportConfig by remember { mutableStateOf(ExportConfig()) }
    var estimatedExportKb by remember { mutableStateOf<Int?>(null) }

    // Helper: generate fast <= 800px preview bitmap without blocking UI thread
    suspend fun rebuildPreview(source: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val longest = max(source.width, source.height).coerceAtLeast(1)
        if (longest <= MAX_PREVIEW_LONG_SIDE) {
            source.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            val scale = MAX_PREVIEW_LONG_SIDE.toFloat() / longest.toFloat()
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

    fun loadNewWorkspaceBitmap(bmp: Bitmap, resetOriginal: Boolean) {
        scope.launch {
            isProcessing = true
            processingLabel = "Loading canvas..."
            try {
                val safeBmp = if (bmp.config != Bitmap.Config.ARGB_8888) {
                    bmp.copy(Bitmap.Config.ARGB_8888, true)
                } else {
                    bmp
                }
                val prev = rebuildPreview(safeBmp)
                if (resetOriginal) {
                    originalBitmap = safeBmp.copy(Bitmap.Config.ARGB_8888, false)
                    history.clear()
                    cutoutMask = null
                    layers = emptyList()
                    drawStrokes = emptyList()
                    adjustParams = AdjustParams.IDENTITY
                    selectedFilter = FilterPreset.ORIGINAL
                    cropParams = CropFitParams()
                    bgConfig = BackgroundLayerConfig()
                    borderConfig = BorderFrameConfig()
                    canvasScale = 1f
                    canvasOffsetX = 0f
                    canvasOffsetY = 0f
                    hasUnsavedChanges = false
                }
                history.pushBitmap(safeBmp)
                syncHistoryFlags()
                workingBitmap = safeBmp
                previewBitmap = prev
            } finally {
                isProcessing = false
            }
        }
    }

    fun commitBitmapStep(newBmp: Bitmap, message: String? = null) {
        scope.launch {
            val prev = rebuildPreview(newBmp)
            history.pushBitmap(newBmp)
            syncHistoryFlags()
            workingBitmap = newBmp
            previewBitmap = prev
            hasUnsavedChanges = true
            if (message != null) showSnackbar(message)
        }
    }

    // Live debounced estimate for Export sheet (only when open & 500ms idle)
    LaunchedEffect(showExportSheet, exportConfig, workingBitmap) {
        if (!showExportSheet) return@LaunchedEffect
        estimatedExportKb = null
        delay(500L)
        val bmp = workingBitmap ?: return@LaunchedEffect
        val kb = withContext(Dispatchers.Default) {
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
        estimatedExportKb = kb
    }

    // Clear large temp bitmaps when leaving screen
    DisposableEffect(Unit) {
        onDispose {
            // Recycle only preview copy; working/original cleared for GC
            previewBitmap = null
        }
    }

    // Camera capture URI holder
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isProcessing = true
                processingLabel = "Opening photo..."
                val decoded = PhotoExtenderStorageHelper.decodeBitmapFromUri(context, uri, MAX_FULL_RES_SIDE)
                isProcessing = false
                if (decoded != null) {
                    loadNewWorkspaceBitmap(decoded, resetOriginal = true)
                } else {
                    showSnackbar("Unable to open selected image.")
                }
            }
        }
    }

    val pipPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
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
                    showSnackbar("Photo overlay added.")
                }
            }
        }
    }

    val collagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 6)
    ) { uris ->
        if (uris.size >= 2) {
            scope.launch {
                isProcessing = true
                processingLabel = "Building collage..."
                try {
                    val bitmaps = uris.mapNotNull {
                        PhotoExtenderStorageHelper.decodeBitmapFromUri(context, it, 900)
                    }
                    val layout = when (bitmaps.size) {
                        2 -> CollageLayout.TWO_VERT
                        3 -> CollageLayout.THREE_GRID
                        4 -> CollageLayout.FOUR_GRID
                        5 -> CollageLayout.FIVE_MIX
                        else -> CollageLayout.SIX_GRID
                    }
                    val collage = PhotoProcessingUtils.renderCollageBitmap(bitmaps, layout)
                    bitmaps.forEach { if (!it.isRecycled) it.recycle() }
                    loadNewWorkspaceBitmap(collage, resetOriginal = true)
                } finally {
                    isProcessing = false
                }
            }
        } else if (uris.size == 1) {
            showSnackbar("Pick 2 to 6 photos for a collage grid.")
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { ok ->
        val uri = pendingCameraUri
        if (ok && uri != null) {
            scope.launch {
                isProcessing = true
                processingLabel = "Loading camera photo..."
                val decoded = PhotoExtenderStorageHelper.decodeBitmapFromUri(context, uri, MAX_FULL_RES_SIDE)
                isProcessing = false
                if (decoded != null) {
                    loadNewWorkspaceBitmap(decoded, resetOriginal = true)
                } else {
                    showSnackbar("Unable to read captured photo.")
                }
            }
        }
    }

    fun requestBack() {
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

    BackHandler(enabled = true) { requestBack() }

    // Live GPU ColorMatrix for instant 60fps Adjust & Filter preview
    val liveColorFilter = remember(adjustParams, selectedFilter, isComparingOriginal) {
        if (isComparingOriginal || (adjustParams.isIdentity() && selectedFilter == FilterPreset.ORIGINAL)) {
            null
        } else {
            val cm = PhotoProcessingUtils.buildAdjustColorMatrix(adjustParams, selectedFilter)
            ColorFilter.colorMatrix(ColorMatrix(cm.array))
        }
    }

    // Apply current pending sub-tool changes into the disk-backed history stack
    fun applyActiveSubTool() {
        val current = workingBitmap ?: return
        scope.launch {
            isProcessing = true
            processingLabel = "Applying changes..."
            try {
                when (selectedCategory) {
                    EditorCategory.ADJUST, EditorCategory.FILTERS -> {
                        if (!adjustParams.isIdentity() || selectedFilter != FilterPreset.ORIGINAL) {
                            val committed = PhotoProcessingUtils.applyAdjustAndFilterToBitmap(
                                source = current,
                                params = adjustParams,
                                filter = selectedFilter
                            )
                            adjustParams = AdjustParams.IDENTITY
                            selectedFilter = FilterPreset.ORIGINAL
                            commitBitmapStep(committed, "Adjustments applied")
                        }
                    }
                    EditorCategory.CROP_FIT -> {
                        if (!cropParams.isIdentity()) {
                            val committed = PhotoProcessingUtils.applyCropAndFit(current, cropParams)
                            cropParams = CropFitParams()
                            canvasScale = 1f
                            canvasOffsetX = 0f
                            canvasOffsetY = 0f
                            commitBitmapStep(committed, "Crop & Fit applied")
                        }
                    }
                    EditorCategory.LAYERS_BG -> {
                        if (borderConfig.style != BorderStyle.NONE) {
                            val bordered = PhotoProcessingUtils.applyBorderFrame(current, borderConfig)
                            borderConfig = BorderFrameConfig()
                            commitBitmapStep(bordered, "Border applied")
                        }
                    }
                    else -> Unit
                }
                activeSubTool = null
                isDrawMode = false
            } finally {
                isProcessing = false
            }
        }
    }

    fun cancelActiveSubTool() {
        adjustParams = AdjustParams.IDENTITY
        selectedFilter = FilterPreset.ORIGINAL
        cropParams = CropFitParams()
        borderConfig = BorderFrameConfig()
        isDrawMode = false
        activeSubTool = null
    }

    // Build final export bitmap (commits pending adjust/filter, borders, layers & strokes)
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

    // Run real offline background cutout + replacement
    fun runBackgroundCutout(subjectMode: BlurSubjectMode, applyBgReplace: Boolean) {
        val src = workingBitmap ?: return
        scope.launch {
            isProcessing = true
            processingLabel = "Cutting out subject..."
            try {
                val mask = CutoutEngine.generateSubjectMask(
                    context = context,
                    sourceBitmap = src,
                    subjectMode = subjectMode,
                    cancelFlag = AtomicBoolean(false),
                    onProgress = { prog -> processingLabel = prog.stageName }
                )
                cutoutMask = mask
                val out = withContext(Dispatchers.Default) {
                    val w = src.width
                    val h = src.height
                    val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    val px = IntArray(w * h)
                    src.getPixels(px, 0, w, 0, 0, w, h)
                    val alpha = mask.baseAlpha
                    val outPx = IntArray(w * h)

                    val blurredBg: IntArray? = if (applyBgReplace && bgConfig.mode == BackgroundMode.BLUR) {
                        px.copyOf().also {
                            val r = (min(w, h) * 0.018f * bgConfig.blurStrength).roundToInt().coerceIn(3, 20)
                            PhotoProcessingUtils.boxBlurArgbInPlace(it, w, h, r)
                        }
                    } else null

                    for (i in 0 until w * h) {
                        val aF = alpha[i].coerceIn(0f, 1f)
                        val fg = px[i]
                        val fgR = (fg ushr 16) and 0xFF
                        val fgG = (fg ushr 8) and 0xFF
                        val fgB = fg and 0xFF

                        if (!applyBgReplace || bgConfig.mode == BackgroundMode.TRANSPARENT) {
                            val aOut = (aF * 255f).roundToInt().coerceIn(0, 255)
                            outPx[i] = (aOut shl 24) or (fgR shl 16) or (fgG shl 8) or fgB
                        } else {
                            val bgColor = when (bgConfig.mode) {
                                BackgroundMode.SOLID -> bgConfig.solidArgb
                                BackgroundMode.GRADIENT -> {
                                    val y = i / w
                                    val t = y.toFloat() / h.coerceAtLeast(1)
                                    PhotoProcessingUtils.lerpRgb(bgConfig.solidArgb, bgConfig.gradientEndArgb, t)
                                }
                                BackgroundMode.BLUR -> blurredBg?.get(i) ?: fg
                                else -> bgConfig.solidArgb
                            }
                            val bgR = (bgColor ushr 16) and 0xFF
                            val bgG = (bgColor ushr 8) and 0xFF
                            val bgB = bgColor and 0xFF
                            val rr = (fgR * aF + bgR * (1f - aF)).roundToInt().coerceIn(0, 255)
                            val gg = (fgG * aF + bgG * (1f - aF)).roundToInt().coerceIn(0, 255)
                            val bb = (fgB * aF + bgB * (1f - aF)).roundToInt().coerceIn(0, 255)
                            outPx[i] = (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
                        }
                    }
                    result.setPixels(outPx, 0, w, 0, 0, w, h)
                    result
                }
                commitBitmapStep(out, "Background cutout applied")
            } catch (e: Exception) {
                showSnackbar(e.message ?: "Cutout failed. Try installing a model.")
            } finally {
                isProcessing = false
            }
        }
    }

    // Main UI shell
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        if (workingBitmap == null) {
            // =========================================================================
            // UPLOAD-FIRST START SCREEN
            // =========================================================================
            UploadFirstHeader(
                readyCount = registryState.readyCount,
                downloadingCount = registryState.downloadingCount,
                onBack = onBack,
                onOpenModelsFolder = { showModelsSheet = true }
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(colors.accentContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddPhotoAlternate,
                                contentDescription = "Upload photo",
                                tint = colors.accent,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Text(
                            text = "Upload a photo to edit",
                            style = uText(20f, FontWeight.Bold, colors.textPrimary),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "All Passport, ID, Retouch, Filter, Collage & Offline AI tools open in one smooth canvas.",
                            style = uText(13f, FontWeight.Normal, colors.textSecondary),
                            textAlign = TextAlign.Center
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                onClick = {
                                    galleryPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = colors.accent,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 52.dp)
                                    .testTag("editor_upload_gallery")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                                ) {
                                    Icon(
                                        Icons.Default.PhotoLibrary,
                                        contentDescription = null,
                                        tint = colors.onAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "Gallery",
                                        style = uText(14f, FontWeight.SemiBold, colors.onAccent)
                                    )
                                }
                            }

                            Surface(
                                onClick = {
                                    val uri = PhotoExtenderStorageHelper.createTempCameraUri(context)
                                    pendingCameraUri = uri
                                    cameraLauncher.launch(uri)
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = colors.secondaryCard,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 52.dp)
                                    .testTag("editor_upload_camera")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                                ) {
                                    Icon(
                                        Icons.Default.CameraAlt,
                                        contentDescription = null,
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "Camera",
                                        style = uText(14f, FontWeight.SemiBold, colors.textPrimary)
                                    )
                                }
                            }
                        }

                        // Secondary quick-start pills
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(top = 4.dp)
                        ) {
                            item {
                                EditorActionChip(
                                    label = "Blank Canvas",
                                    icon = Icons.Default.Palette,
                                    onClick = { showBlankCanvasDialog = true },
                                    modifier = Modifier.testTag("editor_quick_blank")
                                )
                            }
                            item {
                                EditorActionChip(
                                    label = "Collage Grid",
                                    icon = Icons.Default.GridView,
                                    onClick = {
                                        collagePicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier.testTag("editor_quick_collage")
                                )
                            }
                            item {
                                EditorActionChip(
                                    label = "Print Sheet",
                                    icon = Icons.Default.Print,
                                    onClick = { onOpenPassportStudio("print_sheet") },
                                    modifier = Modifier.testTag("editor_quick_print_sheet")
                                )
                            }
                        }
                    }
                }

                // Recent Edits strip (loaded asynchronously on Dispatchers.IO)
                if (recentEdits.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 560.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Recent Edits",
                            style = uText(14f, FontWeight.SemiBold, colors.textPrimary)
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(recentEdits, key = { it.id }) { item ->
                                RecentEditThumbCard(
                                    item = item,
                                    onClick = {
                                        scope.launch {
                                            val bmp = withContext(Dispatchers.IO) {
                                                BitmapFactory.decodeFile(item.filePath)
                                            }
                                            if (bmp != null) {
                                                loadNewWorkspaceBitmap(bmp, resetOriginal = true)
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                // Offline AI Models Folder summary card
                Surface(
                    onClick = { showModelsSheet = true },
                    shape = RoundedCornerShape(18.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                        .testTag("editor_models_folder_card")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.accentContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderOpen,
                                contentDescription = "AI Models Folder",
                                tint = colors.accent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Offline AI Models Folder",
                                style = uText(14f, FontWeight.SemiBold, colors.textPrimary)
                            )
                            Text(
                                text = "${registryState.readyCount}/${OfflineModelId.entries.size} ready • Manage & Download All",
                                style = uText(12f, FontWeight.Normal, colors.textSecondary)
                            )
                        }
                        if (registryState.downloadingCount > 0) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = colors.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        } else {
            // =========================================================================
            // LIVE PICSART-STYLE SINGLE-CANVAS EDITOR WORKSPACE
            // =========================================================================
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.card)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = ::requestBack,
                    modifier = Modifier.testTag("editor_top_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.textPrimary
                    )
                }
                IconButton(
                    onClick = {
                        scope.launch {
                            history.undo()?.let { restored ->
                                val prev = rebuildPreview(restored)
                                workingBitmap = restored
                                previewBitmap = prev
                                syncHistoryFlags()
                            }
                        }
                    },
                    enabled = canUndo && !isProcessing,
                    modifier = Modifier.testTag("editor_undo_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = "Undo",
                        tint = if (canUndo) colors.textPrimary else colors.textSecondary.copy(alpha = 0.4f)
                    )
                }
                IconButton(
                    onClick = {
                        scope.launch {
                            history.redo()?.let { restored ->
                                val prev = rebuildPreview(restored)
                                workingBitmap = restored
                                previewBitmap = prev
                                syncHistoryFlags()
                            }
                        }
                    },
                    enabled = canRedo && !isProcessing,
                    modifier = Modifier.testTag("editor_redo_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Redo,
                        contentDescription = "Redo",
                        tint = if (canRedo) colors.textPrimary else colors.textSecondary.copy(alpha = 0.4f)
                    )
                }

                Spacer(Modifier.weight(1f))

                // Hold-to-Compare Before/After
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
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
                        imageVector = Icons.Default.Compare,
                        contentDescription = "Hold to compare original",
                        tint = if (isComparingOriginal) colors.accent else colors.textPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // AI Models Folder icon with downloaded count badge
                Box(contentAlignment = Alignment.TopEnd) {
                    IconButton(
                        onClick = { showModelsSheet = true },
                        modifier = Modifier.testTag("editor_top_models_folder")
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = "AI Models Folder",
                            tint = colors.textPrimary
                        )
                    }
                    if (registryState.readyCount > 0) {
                        Box(
                            modifier = Modifier
                                .padding(top = 6.dp, end = 6.dp)
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(colors.accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${registryState.readyCount}",
                                style = uText(9f, FontWeight.Bold, colors.onAccent)
                            )
                        }
                    }
                }

                Surface(
                    onClick = { showExportSheet = true },
                    shape = RoundedCornerShape(10.dp),
                    color = colors.accent,
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .defaultMinSize(minHeight = 36.dp)
                        .testTag("editor_save_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Save,
                            contentDescription = "Save or Export",
                            tint = colors.onAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text("Save", style = uText(13f, FontWeight.SemiBold, colors.onAccent))
                    }
                }
            }

            // Center GPU Canvas Stage
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(colors.background)
                    .padding(10.dp),
                contentAlignment = Alignment.Center
            ) {
                val activeBmp = if (isComparingOriginal) originalBitmap ?: previewBitmap else previewBitmap
                val aspect = if (activeBmp != null && activeBmp.height > 0) {
                    activeBmp.width.toFloat() / activeBmp.height.toFloat()
                } else {
                    1f
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(isDrawMode, selectedCategory) {
                            if (!isDrawMode && selectedCategory != EditorCategory.RETOUCH) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    canvasScale = (canvasScale * zoom).coerceIn(0.6f, 4.5f)
                                    canvasOffsetX += pan.x
                                    canvasOffsetY += pan.y
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (activeBmp != null && !activeBmp.isRecycled) {
                        Box(
                            modifier = Modifier
                                .aspectRatio(aspect.coerceIn(0.3f, 3.3f))
                                .graphicsLayer {
                                    scaleX = canvasScale * (if (cropParams.flipH) -1f else 1f)
                                    scaleY = canvasScale * (if (cropParams.flipV) -1f else 1f)
                                    translationX = canvasOffsetX
                                    translationY = canvasOffsetY
                                    rotationZ = (cropParams.rotation90Steps % 4) * 90f + cropParams.straightenDeg
                                }
                                .clip(RoundedCornerShape(if (borderConfig.style == BorderStyle.ROUNDED) 18.dp else 4.dp))
                                .then(
                                    if (borderConfig.style != BorderStyle.NONE) {
                                        Modifier.border(
                                            width = (borderConfig.widthPx / 6f).coerceIn(2f, 12f).dp,
                                            color = Color(borderConfig.colorArgb)
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                        ) {
                            // Transparency checkerboard underneath
                            CheckerboardCanvas(modifier = Modifier.fillMaxSize())

                            Image(
                                bitmap = activeBmp.asImageBitmap(),
                                contentDescription = "Editing canvas",
                                contentScale = ContentScale.Fit,
                                colorFilter = liveColorFilter,
                                modifier = Modifier.fillMaxSize()
                            )

                            // Vector Draw overlay (live stroke + committed strokes)
                            if (drawStrokes.isNotEmpty() || liveStroke != null) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val all = if (liveStroke != null) drawStrokes + liveStroke!! else drawStrokes
                                    val minDim = min(size.width, size.height)
                                    all.forEach { st ->
                                        if (st.points.size >= 2) {
                                            val wPx = (st.widthNorm * minDim).coerceAtLeast(2f)
                                            val p0 = st.points.first()
                                            val p1 = st.points.last()
                                            val c = Color(st.colorArgb)
                                            when (st.brush) {
                                                DrawBrushType.LINE, DrawBrushType.ARROW -> {
                                                    drawLine(
                                                        color = c,
                                                        start = Offset(p0.x * size.width, p0.y * size.height),
                                                        end = Offset(p1.x * size.width, p1.y * size.height),
                                                        strokeWidth = wPx,
                                                        cap = StrokeCap.Round
                                                    )
                                                }
                                                DrawBrushType.RECT -> {
                                                    drawRect(
                                                        color = c,
                                                        topLeft = Offset(
                                                            min(p0.x, p1.x) * size.width,
                                                            min(p0.y, p1.y) * size.height
                                                        ),
                                                        size = androidx.compose.ui.geometry.Size(
                                                            kotlin.math.abs(p1.x - p0.x) * size.width,
                                                            kotlin.math.abs(p1.y - p0.y) * size.height
                                                        ),
                                                        style = Stroke(width = wPx)
                                                    )
                                                }
                                                DrawBrushType.CIRCLE -> {
                                                    drawOval(
                                                        color = c,
                                                        topLeft = Offset(
                                                            min(p0.x, p1.x) * size.width,
                                                            min(p0.y, p1.y) * size.height
                                                        ),
                                                        size = androidx.compose.ui.geometry.Size(
                                                            kotlin.math.abs(p1.x - p0.x) * size.width,
                                                            kotlin.math.abs(p1.y - p0.y) * size.height
                                                        ),
                                                        style = Stroke(width = wPx)
                                                    )
                                                }
                                                else -> {
                                                    val path = androidx.compose.ui.graphics.Path().apply {
                                                        moveTo(p0.x * size.width, p0.y * size.height)
                                                        for (i in 1 until st.points.size) {
                                                            val pt = st.points[i]
                                                            lineTo(pt.x * size.width, pt.y * size.height)
                                                        }
                                                    }
                                                    drawPath(
                                                        path = path,
                                                        color = c.copy(alpha = if (st.brush == DrawBrushType.SOFT) 0.45f else 1f),
                                                        style = Stroke(width = wPx, cap = StrokeCap.Round)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Non-destructive interactive layer previews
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
                                                            if (it.id == layer.id) {
                                                                it.copyBase(xNorm = nx, yNorm = ny, scale = ns, rotationDeg = it.rotationDeg + rot)
                                                            } else it
                                                        }
                                                        hasUnsavedChanges = true
                                                    }
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        when (layer) {
                                            is EditorLayer.TextLayer -> {
                                                val textMod = if (layer.bgColorArgb != null) {
                                                    Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(Color(layer.bgColorArgb))
                                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                                } else Modifier
                                                Text(
                                                    text = layer.text,
                                                    style = uText(
                                                        layer.textSizeSp,
                                                        if (layer.isBold) FontWeight.Bold else FontWeight.Medium,
                                                        Color(layer.colorArgb)
                                                    ),
                                                    modifier = textMod
                                                )
                                            }
                                            is EditorLayer.StickerLayer -> {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = Color(layer.tintArgb),
                                                    border = BorderStroke(2.dp, Color.White)
                                                ) {
                                                    Text(
                                                        text = layer.sticker.badgeText,
                                                        style = uText(14f, FontWeight.Bold, Color.White),
                                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                                    )
                                                }
                                            }
                                            is EditorLayer.SuitOverlayLayer -> {
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = colors.card.copy(alpha = 0.85f),
                                                    border = BorderStroke(1.dp, colors.accent)
                                                ) {
                                                    Text(
                                                        text = "Suit: ${layer.suitStyle.label}",
                                                        style = uText(11f, FontWeight.SemiBold, colors.textPrimary),
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                            is EditorLayer.PipImageLayer -> {
                                                val pipPreview = remember(layer.imagePath) {
                                                    runCatching { BitmapFactory.decodeFile(layer.imagePath) }.getOrNull()
                                                }
                                                if (pipPreview != null) {
                                                    Image(
                                                        bitmap = pipPreview.asImageBitmap(),
                                                        contentDescription = layer.label,
                                                        modifier = Modifier
                                                            .size(120.dp)
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .border(
                                                                1.5.dp,
                                                                if (layer.id == selectedLayerId) colors.accent else Color.Transparent,
                                                                RoundedCornerShape(10.dp)
                                                            )
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Active touch capture layer for Draw & Retouch Brush
                            if (isDrawMode) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(drawBrush, drawColorArgb, drawWidthNorm) {
                                            detectDragGestures(
                                                onDragStart = { start ->
                                                    val p = NormPoint(
                                                        (start.x / size.width).coerceIn(0f, 1f),
                                                        (start.y / size.height).coerceIn(0f, 1f)
                                                    )
                                                    liveStroke = DrawStroke(
                                                        brush = drawBrush,
                                                        colorArgb = drawColorArgb,
                                                        widthNorm = drawWidthNorm,
                                                        points = listOf(p, p)
                                                    )
                                                },
                                                onDrag = { change, _ ->
                                                    change.consume()
                                                    val p = NormPoint(
                                                        (change.position.x / size.width).coerceIn(0f, 1f),
                                                        (change.position.y / size.height).coerceIn(0f, 1f)
                                                    )
                                                    liveStroke = liveStroke?.let { it.copy(points = it.points + p) }
                                                },
                                                onDragEnd = {
                                                    liveStroke?.let {
                                                        drawStrokes = drawStrokes + it
                                                        hasUnsavedChanges = true
                                                    }
                                                    liveStroke = null
                                                },
                                                onDragCancel = { liveStroke = null }
                                            )
                                        }
                                )
                            } else if (selectedCategory == EditorCategory.RETOUCH && retouchMode != RetouchBrushMode.SKIN_SMOOTH) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(retouchMode, retouchBrushRadius) {
                                            detectTapGestures { offset ->
                                                val src = workingBitmap ?: return@detectTapGestures
                                                val xN = (offset.x / size.width).coerceIn(0f, 1f)
                                                val yN = (offset.y / size.height).coerceIn(0f, 1f)
                                                scope.launch {
                                                    val updated = when (retouchMode) {
                                                        RetouchBrushMode.BLEMISH_HEAL ->
                                                            PhotoProcessingUtils.applyBlemishHealAtPoint(src, xN, yN, retouchBrushRadius)
                                                        RetouchBrushMode.BRIGHTEN, RetouchBrushMode.DODGE ->
                                                            PhotoProcessingUtils.applyDodgeBurnAtPoint(src, xN, yN, retouchBrushRadius, lighten = true)
                                                        RetouchBrushMode.BURN ->
                                                            PhotoProcessingUtils.applyDodgeBurnAtPoint(src, xN, yN, retouchBrushRadius, lighten = false)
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

                    if (isComparingOriginal) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colors.card.copy(alpha = 0.88f),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 8.dp)
                        ) {
                            Text(
                                text = "Original",
                                style = uText(11f, FontWeight.SemiBold, colors.textPrimary),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (isProcessing) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(colors.background.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = colors.card,
                                border = BorderStroke(1.dp, colors.border)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.5.dp,
                                        color = colors.accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = processingLabel.ifBlank { "Processing..." },
                                        style = uText(13f, FontWeight.SemiBold, colors.textPrimary)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Inline confirmation strip for active sub-tool
            if (activeSubTool != null || !adjustParams.isIdentity() || selectedFilter != FilterPreset.ORIGINAL || !cropParams.isIdentity() || borderConfig.style != BorderStyle.NONE) {
                SubToolConfirmBar(
                    title = activeSubTool?.title ?: selectedCategory.label,
                    isBusy = isProcessing,
                    onCancel = ::cancelActiveSubTool,
                    onApply = ::applyActiveSubTool
                )
            }

            // Expandable Bottom Sub-Tool Tray
            Surface(
                color = colors.card,
                border = BorderStroke(1.dp, colors.divider),
                modifier = Modifier.fillMaxWidth()
            ) {
                AnimatedContent(
                    targetState = selectedCategory,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "editor_tray_transition"
                ) { cat ->
                    when (cat) {
                        EditorCategory.ADJUST -> AdjustTrayContent(
                            params = adjustParams,
                            activeControl = activeAdjustControl,
                            onSelectControl = { activeAdjustControl = it },
                            onChangeParams = {
                                adjustParams = it
                                activeSubTool = EditorSubTool.Adjust
                            },
                            onAutoEnhance = {
                                val src = workingBitmap ?: return@AdjustTrayContent
                                scope.launch {
                                    isProcessing = true
                                    processingLabel = "Auto enhancing..."
                                    try {
                                        val enhanced = PhotoProcessingUtils.applyAutoEnhance(src)
                                        commitBitmapStep(enhanced, "Auto Enhance applied")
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

                        EditorCategory.FILTERS -> FiltersTrayContent(
                            previewThumb = previewBitmap,
                            selectedFilter = selectedFilter,
                            onSelectFilter = {
                                selectedFilter = it
                                activeSubTool = if (it == FilterPreset.ORIGINAL) null else EditorSubTool.Filters
                            }
                        )

                        EditorCategory.CROP_FIT -> CropFitTrayContent(
                            crop = cropParams,
                            onUpdateCrop = {
                                cropParams = it
                                activeSubTool = EditorSubTool.CropFit
                            },
                            onPickFitColor = { activeColorPickerTarget = "fit_bg" }
                        )

                        EditorCategory.RETOUCH -> RetouchTrayContent(
                            mode = retouchMode,
                            smoothStrength = smoothStrength,
                            brushRadiusNorm = retouchBrushRadius,
                            onSelectMode = { retouchMode = it },
                            onSmoothChange = { smoothStrength = it },
                            onRadiusChange = { retouchBrushRadius = it },
                            onApplyFullSmooth = {
                                val src = workingBitmap ?: return@RetouchTrayContent
                                scope.launch {
                                    isProcessing = true
                                    processingLabel = "Smoothing skin..."
                                    try {
                                        val smoothed = PhotoProcessingUtils.applySkinSmooth(src, smoothStrength)
                                        commitBitmapStep(smoothed, "Skin smoothing applied")
                                    } finally {
                                        isProcessing = false
                                    }
                                }
                            }
                        )

                        EditorCategory.TEXT_DRAW -> TextDrawTrayContent(
                            isDrawActive = isDrawMode,
                            drawBrush = drawBrush,
                            drawColorArgb = drawColorArgb,
                            drawWidthNorm = drawWidthNorm,
                            strokeCount = drawStrokes.size,
                            onAddTextClick = {
                                addTextAsWatermark = false
                                showAddTextDialog = true
                            },
                            onAddWatermarkClick = {
                                addTextAsWatermark = true
                                showAddTextDialog = true
                            },
                            onOpenStickersClick = { showStickerDialog = true },
                            onToggleDrawMode = { isDrawMode = it },
                            onSelectBrush = { drawBrush = it },
                            onSelectDrawColor = { drawColorArgb = it },
                            onOpenCustomDrawColor = { activeColorPickerTarget = "draw" },
                            onDrawWidthChange = { drawWidthNorm = it },
                            onUndoStroke = {
                                if (drawStrokes.isNotEmpty()) drawStrokes = drawStrokes.dropLast(1)
                            },
                            onClearStrokes = { drawStrokes = emptyList() }
                        )

                        EditorCategory.LAYERS_BG -> LayersBackgroundTrayContent(
                            layers = layers,
                            selectedLayerId = selectedLayerId,
                            bgConfig = bgConfig,
                            borderConfig = borderConfig,
                            onUpdateBg = { bgConfig = it },
                            onOpenCustomBgColor = { activeColorPickerTarget = "bg" },
                            onApplyBackgroundCutout = { runBackgroundCutout(BlurSubjectMode.PERSON, applyBgReplace = true) },
                            onUpdateBorder = {
                                borderConfig = it
                                activeSubTool = if (it.style == BorderStyle.NONE) null else EditorSubTool.BorderFrame
                            },
                            onOpenCustomBorderColor = { activeColorPickerTarget = "border" },
                            onAddPipPhoto = {
                                pipPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onOpenCollagePicker = {
                                collagePicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onSelectLayer = { selectedLayerId = it },
                            onToggleVisible = { id ->
                                layers = layers.map { if (it.id == id) it.copyBase(visible = !it.visible) else it }
                            },
                            onToggleLock = { id ->
                                layers = layers.map { if (it.id == id) it.copyBase(locked = !it.locked) else it }
                            },
                            onDuplicateLayer = { id ->
                                val target = layers.firstOrNull { it.id == id }
                                if (target != null) {
                                    val dup = target.duplicate()
                                    layers = layers + dup
                                    selectedLayerId = dup.id
                                }
                            },
                            onMoveLayer = { id, delta ->
                                val idx = layers.indexOfFirst { it.id == id }
                                if (idx != -1) {
                                    val targetIdx = (idx + delta).coerceIn(0, layers.lastIndex)
                                    if (targetIdx != idx) {
                                        val mutable = layers.toMutableList()
                                        val item = mutable.removeAt(idx)
                                        mutable.add(targetIdx, item)
                                        layers = mutable
                                    }
                                }
                            },
                            onDeleteLayer = { id ->
                                layers = layers.filterNot { it.id == id }
                                if (selectedLayerId == id) selectedLayerId = null
                            },
                            onLayerOpacityChange = { id, alpha ->
                                layers = layers.map { if (it.id == id) it.copyBase(opacity = alpha) else it }
                            }
                        )

                        EditorCategory.AI_TOOLS -> AiToolsTrayContent(
                            registryState = registryState,
                            onRunRemoveBg = { mode -> runBackgroundCutout(mode, applyBgReplace = false) },
                            onRunUpscale2x = {
                                val src = workingBitmap ?: return@AiToolsTrayContent
                                scope.launch {
                                    isProcessing = true
                                    processingLabel = "Upscaling 2×..."
                                    try {
                                        val up = UpscalerEngine.upscaleSmart(
                                            context = context,
                                            sourceBitmap = src,
                                            scale = UpscaleFactor.X2,
                                            fastModeFor2x = true,
                                            enableSharpness = true,
                                            enableDenoise = false,
                                            cancelFlag = AtomicBoolean(false),
                                            onProgress = { p -> processingLabel = p.stageName }
                                        )
                                        commitBitmapStep(up, "Upscaled to ${up.width}×${up.height}")
                                    } catch (e: Exception) {
                                        showSnackbar(e.message ?: "Upscale failed.")
                                    } finally {
                                        isProcessing = false
                                    }
                                }
                            },
                            onRunExtend = { ratio: ExtenderAspectPreset ->
                                val src = workingBitmap ?: return@AiToolsTrayContent
                                scope.launch {
                                    isProcessing = true
                                    processingLabel = "Extending canvas..."
                                    try {
                                        val res = InpaintingEngine.extendPhotoWithRoute(
                                            context = context,
                                            sourceBitmap = src,
                                            config = ExtenderConfig(aspectPreset = ratio),
                                            cancelFlag = AtomicBoolean(false),
                                            onStageUpdate = { stage -> processingLabel = stage }
                                        )
                                        commitBitmapStep(res.bitmap, "Extended (${res.routeBadge})")
                                    } catch (e: Exception) {
                                        showSnackbar(e.message ?: "Extend failed.")
                                    } finally {
                                        isProcessing = false
                                    }
                                }
                            },
                            onOpenModelsFolder = { showModelsSheet = true },
                            onOpenLegacyTool = onOpenLegacyPhotoTool
                        )

                        EditorCategory.ID_SHOP -> IdShopTrayContent(
                            selectedPresetId = selectedPresetId,
                            onApplyPreset = { preset ->
                                selectedPresetId = preset.id
                                val src = workingBitmap ?: return@IdShopTrayContent
                                scope.launch {
                                    isProcessing = true
                                    processingLabel = "Preparing ${preset.name}..."
                                    try {
                                        val rendered = PassportSheetRenderer.renderSinglePassportPhoto(
                                            sourceBitmap = src,
                                            maskBuffer = cutoutMask,
                                            config = PassportEditConfig(preset = preset)
                                        )
                                        commitBitmapStep(rendered, "${preset.name} applied")
                                    } catch (e: Exception) {
                                        showSnackbar(e.message ?: "Preset failed.")
                                    } finally {
                                        isProcessing = false
                                    }
                                }
                            },
                            onAddSuitOverlay = { suit ->
                                val suitLayer = EditorLayer.SuitOverlayLayer(suitStyle = suit)
                                layers = layers + suitLayer
                                selectedLayerId = suitLayer.id
                                hasUnsavedChanges = true
                                showSnackbar("Added ${suit.label} overlay")
                            },
                            onOpenPassportStudio = onOpenPassportStudio
                        )
                    }
                }
            }

            // Persistent 8-Category Bottom Dock
            EditorCategoryDock(
                selected = selectedCategory,
                onSelect = { cat ->
                    if (cat != selectedCategory) {
                        selectedCategory = cat
                        if (cat != EditorCategory.TEXT_DRAW) isDrawMode = false
                    }
                }
            )
        }
    }

    // -----------------------------------------------------------------------------------------
    // MODALS & SHEETS
    // -----------------------------------------------------------------------------------------
    if (showModelsSheet) {
        AiModelsFolderSheet(
            onDismiss = { showModelsSheet = false },
            showSnackbar = showSnackbar
        )
    }

    if (showExitConfirm) {
        AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            containerColor = colors.card,
            title = { Text("Discard unsaved edits?", style = uText(17f, FontWeight.Bold, colors.textPrimary)) },
            text = { Text("You have changes that haven't been saved to your gallery yet.", style = uText(13f, FontWeight.Normal, colors.textSecondary)) },
            dismissButton = {
                TextButton(onClick = { showExitConfirm = false }) {
                    Text("Keep Editing", style = uText(13f, FontWeight.SemiBold, colors.accent))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showExitConfirm = false
                        workingBitmap = null
                        previewBitmap = null
                        originalBitmap = null
                        hasUnsavedChanges = false
                    }
                ) {
                    Text("Discard", style = uText(13f, FontWeight.SemiBold, colors.error))
                }
            }
        )
    }

    if (showBlankCanvasDialog) {
        BlankCanvasDialog(
            onDismiss = { showBlankCanvasDialog = false },
            onCreate = { w, h, argb ->
                showBlankCanvasDialog = false
                val blank = PhotoProcessingUtils.createBlankCanvasBitmap(w, h, argb)
                loadNewWorkspaceBitmap(blank, resetOriginal = true)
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
                    opacity = if (addTextAsWatermark) 0.65f else 1f,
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

    activeColorPickerTarget?.let { target ->
        val initial = when (target) {
            "bg" -> bgConfig.solidArgb
            "border" -> borderConfig.colorArgb
            "fit_bg" -> cropParams.fitBgArgb
            else -> drawColorArgb
        }
        EditorColorPickerDialog(
            title = when (target) {
                "bg" -> "Pick Background Color"
                "border" -> "Pick Frame Color"
                "fit_bg" -> "Pick Fit Canvas Color"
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
            containerColor = colors.card,
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
            dragHandle = { BottomSheetDefaults.DragHandle(color = colors.border) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Save & Export", style = uText(18f, FontWeight.Bold, colors.textPrimary))
                    Text(
                        text = estimatedExportKb?.let { "~$it KB" } ?: "Calculating...",
                        style = uText(12f, FontWeight.SemiBold, colors.accent)
                    )
                }

                // Format chips
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExportImageFormat.entries.forEach { fmt ->
                        EditorActionChip(
                            label = fmt.label,
                            selected = exportConfig.format == fmt,
                            onClick = { exportConfig = exportConfig.copy(format = fmt) }
                        )
                    }
                }

                // Target KB (for JPG)
                if (exportConfig.format == ExportImageFormat.JPG) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val targets = listOf<Int?>(null, 20, 30, 50, 100, 200)
                        items(targets) { kb ->
                            EditorActionChip(
                                label = if (kb == null) "Auto HQ" else "≤ $kb KB",
                                selected = exportConfig.targetKb == kb,
                                onClick = { exportConfig = exportConfig.copy(targetKb = kb) }
                            )
                        }
                    }
                }

                // DPI selector
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(200, 300).forEach { dpi ->
                        EditorActionChip(
                            label = "$dpi DPI",
                            selected = exportConfig.dpi == dpi,
                            onClick = { exportConfig = exportConfig.copy(dpi = dpi) }
                        )
                    }
                }

                // Save / Share / Print Sheet buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        onClick = {
                            scope.launch {
                                showExportSheet = false
                                isProcessing = true
                                processingLabel = "Saving image..."
                                try {
                                    val finalBmp = buildFinalExportBitmap() ?: return@launch
                                    val bytes = if (exportConfig.format == ExportImageFormat.PNG) {
                                        PhotoProcessingUtils.encodePngWithDpi(finalBmp, exportConfig.dpi)
                                    } else if (exportConfig.targetKb != null) {
                                        PhotoProcessingUtils.compressJpegToTargetKb(
                                            finalBmp,
                                            exportConfig.targetKb!!,
                                            exportConfig.dpi
                                        ).bytes
                                    } else {
                                        PhotoProcessingUtils.encodeJpegWithDpi(
                                            finalBmp,
                                            exportConfig.quality,
                                            exportConfig.dpi
                                        )
                                    }
                                    val extFormat = if (exportConfig.format == ExportImageFormat.PNG) {
                                        ExtenderOutputFormat.PNG
                                    } else {
                                        ExtenderOutputFormat.JPG
                                    }
                                    val res = PhotoProcessingUtils.saveImageBytesToGallery(
                                        context, bytes, "GlassFinder_Edit", extFormat
                                    )
                                    PhotoProcessingUtils.saveRecentEditThumbnail(context, finalBmp, "Studio Edit")
                                    res.onSuccess { name ->
                                        hasUnsavedChanges = false
                                        showSnackbar("Saved $name (${bytes.size / 1024} KB)")
                                    }.onFailure { err ->
                                        showSnackbar(err.message ?: "Save failed.")
                                    }
                                } finally {
                                    isProcessing = false
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = colors.accent,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("export_save_gallery")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save to Gallery", style = uText(13f, FontWeight.SemiBold, colors.onAccent))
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
                                        context = context,
                                        bytes = bytes,
                                        fileNamePrefix = "GlassFinder_Studio",
                                        extension = exportConfig.format.extension,
                                        mimeType = exportConfig.format.mimeType,
                                        chooserTitle = "Share Photo"
                                    )
                                } finally {
                                    isProcessing = false
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = colors.secondaryCard,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .defaultMinSize(minWidth = 96.dp, minHeight = 48.dp)
                            .testTag("export_share")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share", style = uText(13f, FontWeight.SemiBold, colors.textPrimary))
                        }
                    }
                }

                EditorActionChip(
                    label = "Open Multi-Photo Print Sheet / PDF",
                    icon = Icons.Default.Print,
                    onClick = {
                        showExportSheet = false
                        onOpenPassportStudio("print_sheet")
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun UploadFirstHeader(
    readyCount: Int,
    downloadingCount: Int,
    onBack: () -> Unit,
    onOpenModelsFolder: () -> Unit
) {
    val colors = NeoTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.card)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("editor_home_back")) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = colors.textPrimary
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "AI Photo Shop Tools",
                style = uText(17f, FontWeight.Bold, colors.textPrimary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "100% Offline • Glass Finder Studio",
                style = uText(11f, FontWeight.Normal, colors.textSecondary)
            )
        }
        Box(contentAlignment = Alignment.TopEnd) {
            IconButton(
                onClick = onOpenModelsFolder,
                modifier = Modifier.testTag("editor_home_models_folder")
            ) {
                Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = "AI Models Folder",
                    tint = colors.accent
                )
            }
            if (readyCount > 0 || downloadingCount > 0) {
                Box(
                    modifier = Modifier
                        .padding(top = 6.dp, end = 6.dp)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(colors.accent),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$readyCount",
                        style = uText(9f, FontWeight.Bold, colors.onAccent)
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentEditThumbCard(
    item: RecentEditItem,
    onClick: () -> Unit
) {
    val colors = NeoTheme.colors
    val thumb = remember(item.filePath) {
        runCatching { BitmapFactory.decodeFile(item.filePath) }.getOrNull()
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(76.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.secondaryCard)
                .border(1.dp, colors.border, RoundedCornerShape(12.dp)),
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
        Spacer(Modifier.height(4.dp))
        Text(
            text = item.displayName,
            style = uText(11f, FontWeight.Medium, colors.textSecondary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BlankCanvasDialog(
    onDismiss: () -> Unit,
    onCreate: (widthPx: Int, heightPx: Int, bgArgb: Int) -> Unit
) {
    val colors = NeoTheme.colors
    var widthStr by remember { mutableStateOf("1080") }
    var heightStr by remember { mutableStateOf("1080") }
    var bgArgb by remember { mutableStateOf(AndroidColor.WHITE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        title = { Text("New Blank Canvas", style = uText(17f, FontWeight.Bold, colors.textPrimary)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = widthStr,
                        onValueChange = { widthStr = it.filter(Char::isDigit).take(4) },
                        label = { Text("Width px", style = uText(12f)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = heightStr,
                        onValueChange = { heightStr = it.filter(Char::isDigit).take(4) },
                        label = { Text("Height px", style = uText(12f)) },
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
                                .border(
                                    if (bgArgb == argb) 2.5.dp else 1.dp,
                                    if (bgArgb == argb) colors.accent else colors.border,
                                    CircleShape
                                )
                                .clickable { bgArgb = argb }
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", style = uText(13f, FontWeight.Medium, colors.textSecondary))
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val w = widthStr.toIntOrNull()?.coerceIn(256, 3000) ?: 1080
                    val h = heightStr.toIntOrNull()?.coerceIn(256, 3000) ?: 1080
                    onCreate(w, h, bgArgb)
                }
            ) {
                Text("Create", style = uText(13f, FontWeight.SemiBold, colors.accent))
            }
        }
    )
}
