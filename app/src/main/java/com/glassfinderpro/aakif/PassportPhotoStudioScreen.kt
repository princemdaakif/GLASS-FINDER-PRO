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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.glassfinderpro.aakif.ui.*
import com.glassfinderpro.aakif.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class PassportStudioTab(val label: String) {
    CROP_SIZE("Size & Align"),
    BG_SUIT("BG & Suit"),
    RETOUCH("Retouch"),
    PRINT_SHEET("Print Sheet")
}

private val TargetKbOptions = listOf<Int?>(null, 20, 30, 50, 100, 200)

private object StudioSansStyles {
    val Title = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 15.5.sp,
        letterSpacing = 0.sp
    )
    val Subtitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.sp
    )
    val SectionLabel = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        letterSpacing = 0.sp
    )
    val Tab = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.5.sp,
        letterSpacing = 0.sp
    )
    val Chip = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 0.sp
    )
    val Badge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        letterSpacing = 0.sp
    )
    val SliderLabel = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        letterSpacing = 0.sp
    )
}

/**
 * 100% Offline Passport, Visa, PAN, Signature & Multi-Customer Print Sheet Studio.
 *
 * Interactive performance guarantees:
 * - Preview editing runs on a fast <= 700px bitmap; full resolution is decoded only on Save/Print Sheet.
 * - Photo pan/zoom/tilt and suit drag/scale are read inside `Modifier.graphicsLayer` only (0 bitmap rebuilds).
 * - EDGE & RETOUCH sliders are debounced 200ms on `Dispatchers.Default`.
 * - Estimated KB readout ("~45 KB") computes only after 500ms idle on `Dispatchers.Default`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PassportPhotoStudioScreen(
    initialMode: PassportStudioLaunchMode = PassportStudioLaunchMode.PASSPORT,
    showSnackbar: (String) -> Unit,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val colors = NeoTheme.colors

    val initialPreset = remember(initialMode) {
        PassportPresetsCatalog.presetForLaunchMode(initialMode)
    }

    var config by remember(initialMode) {
        mutableStateOf(
            PassportEditConfig(
                preset = initialPreset,
                bgSwatch = if (initialMode == PassportStudioLaunchMode.RETOUCH) PassportBgSwatch.ORIGINAL else PassportBgSwatch.WHITE,
                bwSignatureInk = initialPreset.isSignatureMode,
                targetKbLimit = initialPreset.defaultTargetKb,
                outputFormat = ExtenderOutputFormat.JPG
            )
        )
    }

    var activeTab by remember(initialMode) {
        mutableStateOf(
            when (initialMode) {
                PassportStudioLaunchMode.RETOUCH -> PassportStudioTab.RETOUCH
                PassportStudioLaunchMode.PRINT_SHEET -> PassportStudioTab.PRINT_SHEET
                else -> PassportStudioTab.CROP_SIZE
            }
        )
    }

    // URI + cached preview (<=700px) & on-demand full-res (<=2400px)
    var selectedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var previewSourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewMask by remember { mutableStateOf<PortraitMaskBuffer?>(null) }
    var previewDisplayBitmap by remember { mutableStateOf<Bitmap?>(null) }

    var fullResCachedUri by remember { mutableStateOf<Uri?>(null) }
    var fullResSourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var fullResMask by remember { mutableStateOf<PortraitMaskBuffer?>(null) }
    var sheetSinglePhotoBitmap by remember { mutableStateOf<Bitmap?>(null) }

    // GPU-only live transform states (never trigger bitmap rebuilds or JPEG encoding during gesture)
    var cropZoom by remember(initialMode) { mutableFloatStateOf(1.0f) }
    var cropPanXNorm by remember(initialMode) { mutableFloatStateOf(0f) }
    var cropPanYNorm by remember(initialMode) { mutableFloatStateOf(0f) }
    var cropRotationDeg by remember(initialMode) { mutableFloatStateOf(0f) }
    var suitOffsetXNorm by remember(initialMode) { mutableFloatStateOf(0f) }
    var suitOffsetYNorm by remember(initialMode) { mutableFloatStateOf(0.24f) }
    var suitScale by remember(initialMode) { mutableFloatStateOf(1.0f) }

    // Idle 500ms estimated KB
    var estimatedKb by remember { mutableStateOf<Double?>(null) }
    var showOvalGuide by remember { mutableStateOf(true) }
    var dragSuitMode by remember { mutableStateOf(false) }

    var isBusy by remember { mutableStateOf(false) }
    var busyMessage by remember { mutableStateOf("Processing...") }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    // Color picker draft state initialized from currently active BG color
    var showBgColorPicker by remember { mutableStateOf(false) }
    var colorPickerInitialArgb by remember { mutableIntStateOf(AndroidColor.WHITE) }

    var showCustomSizeDialog by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pickTargetForCustomerSlot by remember { mutableStateOf(false) }

    // Multi-customer print sheet state
    var extraCustomers by remember { mutableStateOf<List<PassportCustomerSlot>>(emptyList()) }
    var primaryCopies by remember { mutableIntStateOf(8) }
    var sheetConfig by remember { mutableStateOf(PrintSheetConfig()) }
    var renderedSheetResult by remember { mutableStateOf<PrintSheetRenderResult?>(null) }

    val previewImageBitmap: ImageBitmap? = remember(previewDisplayBitmap) {
        previewDisplayBitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }
    val sheetImageBitmap: ImageBitmap? = remember(renderedSheetResult) {
        renderedSheetResult?.bitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

    fun currentEffectiveConfig(): PassportEditConfig = config.copy(
        cropTransform = PassportCropTransform(
            zoom = cropZoom,
            panXNorm = cropPanXNorm,
            panYNorm = cropPanYNorm,
            rotationDeg = cropRotationDeg
        ),
        suitOffsetXNorm = suitOffsetXNorm,
        suitOffsetYNorm = suitOffsetYNorm,
        suitScale = suitScale
    )

    fun applyPrimaryPhoto(uri: Uri, previewBmp: Bitmap) {
        val oldFull = fullResSourceBitmap
        selectedPhotoUri = uri
        fullResCachedUri = null
        fullResSourceBitmap = null
        fullResMask = null
        if (oldFull != null && oldFull !== previewBmp && !oldFull.isRecycled) {
            oldFull.recycle()
        }

        previewSourceBitmap = previewBmp
        previewDisplayBitmap = previewBmp
        previewMask = null
        sheetSinglePhotoBitmap = null
        estimatedKb = null
        dragSuitMode = false
        suitOffsetXNorm = 0f
        suitOffsetYNorm = 0.24f
        suitScale = 1.0f

        scope.launch {
            isBusy = true
            busyMessage = "Aligning & cutting out..."
            try {
                val aspect = config.effectiveWidthMm() / config.effectiveHeightMm().coerceAtLeast(1f)
                if (!config.bwSignatureInk) {
                    val alignRes = PassportSheetRenderer.autoAlignFace(previewBmp, aspect)
                    cropZoom = alignRes.transform.zoom
                    cropPanXNorm = alignRes.transform.panXNorm
                    cropPanYNorm = alignRes.transform.panYNorm
                    cropRotationDeg = alignRes.transform.rotationDeg
                    statusBanner = alignRes.statusMessage
                } else {
                    cropZoom = 1.0f
                    cropPanXNorm = 0f
                    cropPanYNorm = 0f
                    cropRotationDeg = 0f
                }
                if (config.bgSwatch != PassportBgSwatch.ORIGINAL && !config.bwSignatureInk) {
                    previewMask = PassportSheetRenderer.generatePersonCutoutMask(
                        context = context,
                        sourceBitmap = previewBmp,
                        cancelFlag = AtomicBoolean(false)
                    )
                }
            } catch (_: CancellationException) {
            } catch (_: Throwable) {
                statusBanner = "Photo ready; adjust framing with pinch & drag"
            } finally {
                isBusy = false
            }
        }
    }

    // Ensure full-resolution single photo (<=2400px) is decoded & rendered only when needed (Save / Share / Print Sheet)
    suspend fun ensureFullResSingleRendered(): Bitmap? {
        val uri = selectedPhotoUri
        val fallbackPreview = previewSourceBitmap
        val effConfig = currentEffectiveConfig()

        val sourceForFinal: Bitmap = if (uri != null) {
            val cached = fullResSourceBitmap
            if (fullResCachedUri == uri && cached != null && !cached.isRecycled) {
                cached
            } else {
                val decoded = withContext(Dispatchers.IO) {
                    PhotoExtenderStorageHelper.decodeBitmapFromUri(context, uri, maxDimension = 2400)
                } ?: fallbackPreview ?: return null
                fullResCachedUri = uri
                fullResSourceBitmap = decoded
                fullResMask = null
                decoded
            }
        } else {
            fallbackPreview ?: return null
        }

        val needsMask = effConfig.bgSwatch != PassportBgSwatch.ORIGINAL && !effConfig.bwSignatureInk
        val maskForFinal: PortraitMaskBuffer? = if (needsMask) {
            val cachedMask = fullResMask
            if (cachedMask != null &&
                cachedMask.width == sourceForFinal.width &&
                cachedMask.height == sourceForFinal.height
            ) {
                cachedMask
            } else if (previewMask != null &&
                previewMask?.width == sourceForFinal.width &&
                previewMask?.height == sourceForFinal.height
            ) {
                previewMask
            } else {
                PassportSheetRenderer.generatePersonCutoutMask(
                    context = context,
                    sourceBitmap = sourceForFinal,
                    cancelFlag = AtomicBoolean(false)
                ).also { fullResMask = it }
            }
        } else {
            null
        }

        return PassportSheetRenderer.renderSinglePassportPhoto(
            sourceBitmap = sourceForFinal,
            maskBuffer = maskForFinal,
            config = effConfig
        )
    }

    // Generate ML Kit Selfie mask on <=700px preview on demand if user turns BG swap ON from Original
    LaunchedEffect(config.bgSwatch, config.bwSignatureInk, previewSourceBitmap) {
        val bmp = previewSourceBitmap ?: return@LaunchedEffect
        if (config.bgSwatch != PassportBgSwatch.ORIGINAL && !config.bwSignatureInk && previewMask == null) {
            isBusy = true
            busyMessage = "Cutting out person..."
            try {
                previewMask = PassportSheetRenderer.generatePersonCutoutMask(
                    context = context,
                    sourceBitmap = bmp,
                    cancelFlag = AtomicBoolean(false)
                )
            } catch (_: CancellationException) {
            } catch (_: Throwable) {
                statusBanner = "Person cutout failed; keeping original background"
            } finally {
                isBusy = false
            }
        }
    }

    // Debounced 200ms preview BG composite + Retouch update on Dispatchers.Default
    // Note: crop/tilt and suit drag/scale are intentionally NOT dependencies -> zero rebuild on drag/pinch/tilt!
    LaunchedEffect(
        previewSourceBitmap,
        previewMask,
        config.bgSwatch,
        config.customBgArgb,
        config.bgEdgeSoftness,
        config.brightness,
        config.contrast,
        config.warmth,
        config.sharpness,
        config.bwSignatureInk
    ) {
        val src = previewSourceBitmap ?: return@LaunchedEffect
        delay(200L)
        val updated = PassportSheetRenderer.renderPreviewSourceWithBgAndRetouch(
            previewSource = src,
            maskBuffer = previewMask,
            bgSwatch = config.bgSwatch,
            customBgArgb = config.customBgArgb,
            bgEdgeSoftness = config.bgEdgeSoftness,
            brightness = config.brightness,
            contrast = config.contrast,
            warmth = config.warmth,
            sharpness = config.sharpness,
            bwSignatureInk = config.bwSignatureInk
        )
        previewDisplayBitmap = updated
    }

    // Idle 500ms estimated KB computation on Dispatchers.Default (never runs per-frame during gestures/sliders)
    LaunchedEffect(
        previewSourceBitmap,
        previewMask,
        config,
        cropZoom,
        cropPanXNorm,
        cropPanYNorm,
        cropRotationDeg,
        suitOffsetXNorm,
        suitOffsetYNorm,
        suitScale
    ) {
        val src = previewSourceBitmap ?: return@LaunchedEffect
        delay(500L)
        val effConfig = currentEffectiveConfig()
        val estResult = withContext(Dispatchers.Default) {
            val fastRendered = PassportSheetRenderer.renderSinglePassportPhoto(src, previewMask, effConfig)
            try {
                PassportSheetRenderer.encodeSinglePhoto(fastRendered, effConfig)
            } finally {
                if (!fastRendered.isRecycled) fastRendered.recycle()
            }
        }
        estimatedKb = estResult.sizeKb
    }

    // When entering PRINT_SHEET tab, render full-res single passport bitmap cleanly for 300 DPI sheets
    LaunchedEffect(
        activeTab,
        previewSourceBitmap,
        selectedPhotoUri,
        config,
        cropZoom,
        cropPanXNorm,
        cropPanYNorm,
        cropRotationDeg,
        suitOffsetXNorm,
        suitOffsetYNorm,
        suitScale
    ) {
        if (activeTab != PassportStudioTab.PRINT_SHEET) return@LaunchedEffect
        if (previewSourceBitmap == null) return@LaunchedEffect
        isBusy = true
        busyMessage = "Preparing 300 DPI sheet..."
        try {
            sheetSinglePhotoBitmap = ensureFullResSingleRendered()
        } catch (_: CancellationException) {
        } catch (_: Throwable) {
            showSnackbar("Could not prepare high-res sheet photo.")
        } finally {
            isBusy = false
        }
    }

    val allCustomerSlots = remember(sheetSinglePhotoBitmap, primaryCopies, extraCustomers, config) {
        val list = mutableListOf<PassportCustomerSlot>()
        val mainBmp = sheetSinglePhotoBitmap
        if (mainBmp != null && !mainBmp.isRecycled && primaryCopies > 0) {
            list.add(
                PassportCustomerSlot(
                    id = "primary_customer",
                    label = config.personNameText.trim().ifEmpty { "Photo 1" },
                    photoBitmap = mainBmp,
                    copies = primaryCopies,
                    widthMm = config.effectiveWidthMm(),
                    heightMm = config.effectiveHeightMm()
                )
            )
        }
        list.addAll(extraCustomers)
        list
    }

    // Debounced live Print Sheet preview (uses 0.5x scale for A4 preview speed, full 1.0x on export)
    LaunchedEffect(activeTab, allCustomerSlots, sheetConfig) {
        if (activeTab != PassportStudioTab.PRINT_SHEET || allCustomerSlots.isEmpty()) return@LaunchedEffect
        delay(120L)
        val previewScale = if (sheetConfig.paperPreset == PrintPaperPreset.PAPER_A4) 0.5f else 1.0f
        renderedSheetResult = PassportSheetRenderer.renderPrintSheet(
            customers = allCustomerSlots,
            sheetConfig = sheetConfig,
            scaleFactor = previewScale
        )
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val forExtra = pickTargetForCustomerSlot
            pickTargetForCustomerSlot = false
            scope.launch {
                val maxDim = if (forExtra) 1200 else 700
                val bmp = PhotoExtenderStorageHelper.decodeBitmapFromUri(context, uri, maxDimension = maxDim)
                if (bmp != null) {
                    if (forExtra) {
                        val slot = PassportCustomerSlot(
                            id = UUID.randomUUID().toString(),
                            label = "Photo ${extraCustomers.size + 2}",
                            photoBitmap = bmp,
                            copies = 4,
                            widthMm = config.effectiveWidthMm(),
                            heightMm = config.effectiveHeightMm()
                        )
                        extraCustomers = extraCustomers + slot
                        showSnackbar("Added ${slot.label} to sheet")
                    } else {
                        applyPrimaryPhoto(uri, bmp)
                    }
                } else {
                    showSnackbar("Could not open selected image.")
                }
            }
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            val forExtra = pickTargetForCustomerSlot
            pickTargetForCustomerSlot = false
            scope.launch {
                val maxDim = if (forExtra) 1200 else 700
                val bmp = PhotoExtenderStorageHelper.decodeBitmapFromUri(context, uri, maxDimension = maxDim)
                if (bmp != null) {
                    if (forExtra) {
                        val slot = PassportCustomerSlot(
                            id = UUID.randomUUID().toString(),
                            label = "Photo ${extraCustomers.size + 2}",
                            photoBitmap = bmp,
                            copies = 4,
                            widthMm = config.effectiveWidthMm(),
                            heightMm = config.effectiveHeightMm()
                        )
                        extraCustomers = extraCustomers + slot
                    } else {
                        applyPrimaryPhoto(uri, bmp)
                    }
                }
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = PhotoExtenderStorageHelper.createTempCameraUri(context)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        } else {
            showSnackbar("Camera permission is required to capture a photo.")
        }
    }

    fun pickGallery(forExtraCustomer: Boolean = false) {
        pickTargetForCustomerSlot = forExtraCustomer
        galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    fun launchCamera(forExtraCustomer: Boolean = false) {
        pickTargetForCustomerSlot = forExtraCustomer
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            val uri = PhotoExtenderStorageHelper.createTempCameraUri(context)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun jumpToA4PrintSheet() {
        val a4Config = sheetConfig.copy(paperPreset = PrintPaperPreset.PAPER_A4)
        sheetConfig = a4Config
        val a4Capacity = PassportSheetRenderer.estimateSheetCapacity(
            sheetConfig = a4Config,
            photoWidthMm = config.effectiveWidthMm(),
            photoHeightMm = config.effectiveHeightMm()
        )
        if (primaryCopies <= 8) {
            primaryCopies = a4Capacity.coerceIn(1, 60)
        }
        activeTab = PassportStudioTab.PRINT_SHEET
    }

    BackHandler {
        when {
            showBgColorPicker -> showBgColorPicker = false
            showCustomSizeDialog -> showCustomSizeDialog = false
            else -> onBackClick()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            fullResSourceBitmap?.let { if (!it.isRecycled) it.recycle() }
            sheetSinglePhotoBitmap?.let { if (!it.isRecycled) it.recycle() }
            renderedSheetResult?.bitmap?.let { if (!it.isRecycled) it.recycle() }
            extraCustomers.forEach { if (!it.photoBitmap.isRecycled) it.photoBitmap.recycle() }
        }
    }

    val maxSheetCapacity = remember(sheetConfig, config.preset, config.customUnit, config.customWidthInput, config.customHeightInput) {
        PassportSheetRenderer.estimateSheetCapacity(
            sheetConfig = sheetConfig,
            photoWidthMm = config.effectiveWidthMm(),
            photoHeightMm = config.effectiveHeightMm()
        )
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
            // HEADER
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                NeoIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBackClick,
                    size = 40.dp,
                    iconSize = 19.dp,
                    modifier = Modifier.testTag("passport_back_button")
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (config.isSignatureModeActive()) "Signature & KB Studio" else "Passport Photo Studio",
                        style = StudioSansStyles.Title,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val (pxW, pxH) = config.targetPixelSize()
                    val kbReadout = estimatedKb?.let {
                        " · ~${it.roundToInt()} KB"
                    } ?: ""
                    Text(
                        text = "${config.preset.name} · ${pxW}×${pxH} px · ${config.effectiveDpi()} DPI$kbReadout",
                        style = StudioSansStyles.Subtitle,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NeoIconButton(
                        icon = Icons.Default.PhotoLibrary,
                        contentDescription = "Pick photo from gallery",
                        onClick = { pickGallery(forExtraCustomer = false) },
                        size = 40.dp,
                        iconSize = 18.dp,
                        modifier = Modifier.testTag("passport_top_gallery_button")
                    )
                    NeoIconButton(
                        icon = Icons.Default.CameraAlt,
                        contentDescription = "Take photo",
                        onClick = { launchCamera(forExtraCustomer = false) },
                        size = 40.dp,
                        iconSize = 18.dp,
                        modifier = Modifier.testTag("passport_top_camera_button")
                    )
                }
            }

            // PREVIEW CANVAS AREA
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (previewImageBitmap == null && extraCustomers.isEmpty()) {
                    NeoCard(
                        modifier = Modifier.fillMaxSize(),
                        cornerRadius = 22.dp,
                        backgroundColor = colors.card,
                        contentPadding = PaddingValues(18.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = colors.accent,
                                contentColor = colors.onAccent
                            ) {
                                Text(
                                    text = "100% OFFLINE STUDIO",
                                    style = StudioSansStyles.Badge.copy(fontSize = 11.sp),
                                    color = colors.onAccent,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            NeoLeadingIconSquare(
                                icon = if (config.isSignatureModeActive()) Icons.Default.Draw else Icons.Default.Badge,
                                contentDescription = "Passport Photo Generator",
                                size = 62.dp,
                                iconSize = 30.dp,
                                tintColor = colors.secondaryCard,
                                iconColor = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = if (config.isSignatureModeActive()) {
                                    "PICK SIGNATURE OR FORM PHOTO"
                                } else {
                                    "PASSPORT, STAMP & VISA STUDIO"
                                },
                                style = NeoTextStyles.CardTitle.copy(fontFamily = FontFamily.SansSerif, fontSize = 17.sp),
                                color = colors.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "ML Kit auto face align, instant BG swap, formal suit overlay, target KB resizer, and 4×6 / 5×7 / A4 300 DPI print sheets.",
                                style = NeoTextStyles.Subtitle.copy(fontFamily = FontFamily.SansSerif),
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                            Spacer(modifier = Modifier.height(18.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                NeoPrimaryButton(
                                    text = "Gallery",
                                    leadingIcon = Icons.Default.PhotoLibrary,
                                    onClick = { pickGallery(false) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("passport_pick_gallery_button")
                                )
                                NeoSecondaryButton(
                                    text = "Camera",
                                    leadingIcon = Icons.Default.CameraAlt,
                                    onClick = { launchCamera(false) },
                                    backgroundColor = colors.secondaryCard,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("passport_pick_camera_button")
                                )
                            }
                        }
                    }
                } else if (activeTab == PassportStudioTab.PRINT_SHEET && sheetImageBitmap != null) {
                    val sheetRes = renderedSheetResult!!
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
                                bitmap = sheetImageBitmap,
                                contentDescription = "300 DPI Print Sheet Preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(6.dp)
                            )
                            StudioBadgePill(
                                text = "${sheetConfig.paperPreset.label} · ${sheetRes.placedCount} photos",
                                containerColor = colors.accent,
                                contentColor = colors.onAccent,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp)
                            )
                            StudioBadgePill(
                                text = "${sheetConfig.paperPreset.widthPx}×${sheetConfig.paperPreset.heightPx} · 300 DPI",
                                containerColor = colors.card,
                                contentColor = colors.textPrimary,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                            )
                        }
                    }
                } else if (previewImageBitmap != null) {
                    val activePreviewBmp = previewImageBitmap
                    val density = LocalDensity.current
                    val targetPx = config.targetPixelSize()
                    val frameAspect = (targetPx.first.toFloat() / targetPx.second.toFloat().coerceAtLeast(1f))
                        .coerceIn(0.3f, 3.5f)
                    val frameBgColor = when {
                        config.bwSignatureInk -> Color.White
                        config.bgSwatch == PassportBgSwatch.ORIGINAL -> Color.White
                        config.bgSwatch == PassportBgSwatch.CUSTOM -> Color(config.customBgArgb or (0xFF shl 24))
                        else -> Color((config.bgSwatch.argb ?: AndroidColor.WHITE) or (0xFF shl 24))
                    }
                    val hasStrip = config.includeNameDateStrip &&
                        !config.bwSignatureInk &&
                        (config.personNameText.isNotBlank() || config.photoDateText.isNotBlank())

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
                                .border(2.dp, colors.border, RoundedCornerShape(12.dp))
                                .pointerInput(dragSuitMode, config.suitStyle) {
                                    detectTransformGestures { _, pan, zoom, rotation ->
                                        val w = size.width.toFloat().coerceAtLeast(1f)
                                        val h = size.height.toFloat().coerceAtLeast(1f)
                                        if (dragSuitMode && config.suitStyle != FormalSuitStyle.NONE) {
                                            suitOffsetXNorm = (suitOffsetXNorm + pan.x / w).coerceIn(-0.35f, 0.35f)
                                            suitOffsetYNorm = (suitOffsetYNorm + pan.y / h).coerceIn(-0.02f, 0.48f)
                                            suitScale = (suitScale * zoom).coerceIn(0.6f, 1.5f)
                                        } else {
                                            cropZoom = (cropZoom * zoom).coerceIn(0.5f, 3.8f)
                                            cropPanXNorm = (cropPanXNorm + pan.x / w).coerceIn(-0.6f, 0.6f)
                                            cropPanYNorm = (cropPanYNorm + pan.y / h).coerceIn(-0.6f, 0.6f)
                                            cropRotationDeg = ((cropRotationDeg + rotation) % 360f).coerceIn(-45f, 45f)
                                        }
                                    }
                                }
                                .testTag("passport_preview_canvas"),
                            contentAlignment = Alignment.Center
                        ) {
                            CheckerboardCanvas(modifier = Modifier.fillMaxSize())

                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                val maxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                                val maxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                                val frameW: Float
                                val frameH: Float
                                if (maxW / maxH > frameAspect) {
                                    frameH = maxH
                                    frameW = maxH * frameAspect
                                } else {
                                    frameW = maxW
                                    frameH = maxW / frameAspect
                                }
                                val stripHeightPx = if (hasStrip) (frameH * 0.135f).coerceAtLeast(22f) else 0f
                                val photoAreaH = (frameH - stripHeightPx).coerceAtLeast(16f)
                                val photoAreaW = frameW

                                val srcW = activePreviewBmp.width.toFloat().coerceAtLeast(1f)
                                val srcH = activePreviewBmp.height.toFloat().coerceAtLeast(1f)
                                val coverScale = if (config.bwSignatureInk) {
                                    min(photoAreaW / srcW, photoAreaH / srcH)
                                } else {
                                    max(photoAreaW / srcW, photoAreaH / srcH)
                                }
                                val baseImgW = with(density) { (srcW * coverScale).toDp() }
                                val baseImgH = with(density) { (srcH * coverScale).toDp() }

                                Box(
                                    modifier = Modifier
                                        .size(
                                            with(density) { frameW.toDp() },
                                            with(density) { frameH.toDp() }
                                        )
                                        .background(frameBgColor)
                                        .then(
                                            if (config.drawCutBorder) {
                                                Modifier.border(1.dp, Color(0xFF9CA3AF))
                                            } else {
                                                Modifier
                                            }
                                        )
                                ) {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f)
                                                .clipToBounds(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            // GPU-only interactive photo transform (0 bitmap rebuilds)
                                            Image(
                                                bitmap = activePreviewBmp,
                                                contentDescription = "Passport photo preview",
                                                contentScale = ContentScale.FillBounds,
                                                modifier = Modifier
                                                    .requiredSize(baseImgW, baseImgH)
                                                    .graphicsLayer {
                                                        scaleX = cropZoom
                                                        scaleY = cropZoom
                                                        rotationZ = cropRotationDeg
                                                        translationX = cropPanXNorm * photoAreaW
                                                        translationY = cropPanYNorm * photoAreaH
                                                    }
                                            )

                                            // GPU-only Formal Suit overlay transform
                                            if (config.suitStyle != FormalSuitStyle.NONE && !config.bwSignatureInk) {
                                                val suitStyle = config.suitStyle
                                                Canvas(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .graphicsLayer {
                                                            transformOrigin = TransformOrigin(0.5f, 0.68f)
                                                            scaleX = suitScale
                                                            scaleY = suitScale
                                                            translationX = suitOffsetXNorm * size.width
                                                            translationY = (suitOffsetYNorm - 0.24f) * size.height
                                                        }
                                                ) {
                                                    drawIntoCanvas { canvas ->
                                                        PassportSheetRenderer.drawFormalSuitOverlay(
                                                            canvas = canvas.nativeCanvas,
                                                            areaW = size.width,
                                                            areaH = size.height,
                                                            style = suitStyle,
                                                            offsetXNorm = 0f,
                                                            offsetYNorm = 0.24f,
                                                            suitScale = 1.0f
                                                        )
                                                    }
                                                }
                                            }

                                            // Translucent Oval Face Alignment Guide (never burned into saved image)
                                            if (showOvalGuide && !config.bwSignatureInk) {
                                                val guideColor = colors.accent
                                                Canvas(modifier = Modifier.fillMaxSize()) {
                                                    val ovalW = size.width * 0.56f
                                                    val ovalH = size.height * 0.60f
                                                    val ovalLeft = (size.width - ovalW) * 0.5f
                                                    val ovalTop = size.height * 0.14f
                                                    drawOval(
                                                        color = guideColor.copy(alpha = 0.78f),
                                                        topLeft = Offset(ovalLeft, ovalTop),
                                                        size = Size(ovalW, ovalH),
                                                        style = Stroke(
                                                            width = 2.dp.toPx(),
                                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                                                        )
                                                    )
                                                    val eyeY = size.height * 0.41f
                                                    drawLine(
                                                        color = guideColor.copy(alpha = 0.45f),
                                                        start = Offset(ovalLeft, eyeY),
                                                        end = Offset(ovalLeft + ovalW, eyeY),
                                                        strokeWidth = 1.dp.toPx()
                                                    )
                                                }
                                            }
                                        }

                                        if (hasStrip) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(with(density) { stripHeightPx.toDp() })
                                                    .background(Color.White)
                                                    .border(0.5.dp, Color(0xFFD1D5DB)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                val nameStr = config.personNameText.trim().uppercase()
                                                val dateStr = config.photoDateText.trim().uppercase()
                                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                    if (nameStr.isNotEmpty()) {
                                                        Text(
                                                            text = nameStr,
                                                            color = Color.Black,
                                                            fontSize = 9.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    if (dateStr.isNotEmpty()) {
                                                        Text(
                                                            text = "DOP: $dateStr",
                                                            color = Color.Black,
                                                            fontSize = 8.sp,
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

                            val infoText = estimatedKb?.let {
                                "${targetPx.first}×${targetPx.second} px · ~${it.roundToInt()} KB"
                            } ?: "${targetPx.first}×${targetPx.second} px · ${config.preset.badge}"
                            StudioBadgePill(
                                text = infoText,
                                containerColor = colors.card,
                                contentColor = colors.textPrimary,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp)
                            )

                            if (!config.bwSignatureInk) {
                                Surface(
                                    onClick = { showOvalGuide = !showOvalGuide },
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (showOvalGuide) colors.accent else colors.card,
                                    border = BorderStroke(1.dp, colors.border),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp)
                                        .minimumInteractiveComponentSize()
                                ) {
                                    Text(
                                        text = if (showOvalGuide) "Guide On" else "Guide Off",
                                        style = StudioSansStyles.Badge,
                                        color = if (showOvalGuide) colors.onAccent else colors.textPrimary,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                    )
                                }
                            }

                            statusBanner?.let { banner ->
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(8.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.card.copy(alpha = 0.92f))
                                        .border(1.dp, colors.border, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = banner,
                                        style = StudioSansStyles.Subtitle,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                if (isBusy) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.card)
                            .border(1.5.dp, colors.accent, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = busyMessage,
                            style = StudioSansStyles.Badge,
                            color = colors.textPrimary
                        )
                    }
                }
            }

            // TABBED WORKBENCH DOCK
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
                    PassportStudioTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                activeTab = tab
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) colors.accent else colors.secondaryCard,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) colors.accent else colors.border.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 38.dp)
                                .testTag("passport_tab_${tab.name.lowercase()}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = tab.label,
                                    style = StudioSansStyles.Tab.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                                    ),
                                    color = if (selected) colors.onAccent else colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (activeTab) {
                        PassportStudioTab.CROP_SIZE -> {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(PassportPresetsCatalog.presets, key = { it.id }) { preset ->
                                    val selected = config.preset.id == preset.id
                                    StudioChip(
                                        label = "${preset.name} (${preset.badge})",
                                        selected = selected,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (preset.id == "custom_size") {
                                                config = config.copy(preset = preset)
                                                showCustomSizeDialog = true
                                            } else {
                                                config = config.copy(
                                                    preset = preset,
                                                    bwSignatureInk = preset.isSignatureMode,
                                                    targetKbLimit = preset.defaultTargetKb ?: config.targetKbLimit
                                                )
                                            }
                                        },
                                        modifier = Modifier.testTag("passport_preset_${preset.id}")
                                    )
                                }
                            }

                            // Compact Quick Pills directly below presets: A4 Sheet + Auto Align + Custom Size
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                StudioChip(
                                    label = "A4 Sheet",
                                    leadingIcon = Icons.Default.GridView,
                                    selected = false,
                                    accentOutlined = true,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        jumpToA4PrintSheet()
                                    },
                                    modifier = Modifier.testTag("passport_quick_a4_sheet_pill")
                                )

                                StudioChip(
                                    label = "Auto Align",
                                    leadingIcon = Icons.Default.Face,
                                    selected = false,
                                    enabled = previewSourceBitmap != null && !isBusy,
                                    onClick = {
                                        val bmp = previewSourceBitmap ?: return@StudioChip
                                        scope.launch {
                                            isBusy = true
                                            busyMessage = "Aligning face..."
                                            val aspect = config.effectiveWidthMm() / config.effectiveHeightMm().coerceAtLeast(1f)
                                            val res = PassportSheetRenderer.autoAlignFace(bmp, aspect)
                                            cropZoom = res.transform.zoom
                                            cropPanXNorm = res.transform.panXNorm
                                            cropPanYNorm = res.transform.panYNorm
                                            cropRotationDeg = res.transform.rotationDeg
                                            statusBanner = res.statusMessage
                                            isBusy = false
                                        }
                                    },
                                    modifier = Modifier.testTag("passport_auto_align_button")
                                )

                                StudioChip(
                                    label = "Custom Size",
                                    leadingIcon = Icons.Default.Straighten,
                                    selected = config.preset.id == "custom_size",
                                    onClick = { showCustomSizeDialog = true },
                                    modifier = Modifier.testTag("passport_custom_size_button")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Tilt",
                                    style = StudioSansStyles.SliderLabel,
                                    color = colors.textSecondary,
                                    modifier = Modifier.width(34.dp)
                                )
                                NeoFlatSlider(
                                    value = (cropRotationDeg + 20f) / 40f,
                                    onValueChange = { v ->
                                        cropRotationDeg = (v * 40f - 20f).coerceIn(-20f, 20f)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("passport_tilt_slider")
                                )
                                Text(
                                    text = String.format(Locale.US, "%.1f°", cropRotationDeg),
                                    style = StudioSansStyles.SliderLabel.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary,
                                    modifier = Modifier.width(42.dp),
                                    textAlign = TextAlign.End
                                )
                            }
                        }

                        PassportStudioTab.BG_SUIT -> {
                            Text(
                                text = "Background Color (ML Kit Cutout)",
                                style = StudioSansStyles.SectionLabel,
                                color = colors.textSecondary
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("passport_bg_swatch_row")
                            ) {
                                items(PassportBgSwatch.entries, key = { it.name }) { sw ->
                                    val selected = config.bgSwatch == sw
                                    val chipColor = when (sw) {
                                        PassportBgSwatch.ORIGINAL -> colors.secondaryCard
                                        PassportBgSwatch.CUSTOM -> Color(config.customBgArgb)
                                        else -> Color(sw.argb ?: AndroidColor.WHITE)
                                    }
                                    Surface(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (sw == PassportBgSwatch.CUSTOM) {
                                                // Initialize RGB sliders to the currently active BG color,
                                                // WITHOUT mutating active bgSwatch until user confirms.
                                                val currentActiveArgb = when (config.bgSwatch) {
                                                    PassportBgSwatch.CUSTOM -> config.customBgArgb
                                                    PassportBgSwatch.ORIGINAL -> config.customBgArgb
                                                    else -> config.bgSwatch.argb ?: AndroidColor.WHITE
                                                }
                                                colorPickerInitialArgb = currentActiveArgb
                                                showBgColorPicker = true
                                            } else {
                                                config = config.copy(bgSwatch = sw, bwSignatureInk = false)
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) colors.accentContainer else colors.secondaryCard,
                                        border = BorderStroke(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) colors.accent else colors.border
                                        ),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("passport_bg_${sw.name.lowercase()}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(14.dp)
                                                    .clip(CircleShape)
                                                    .background(chipColor)
                                                    .border(1.dp, colors.border, CircleShape)
                                            )
                                            Text(
                                                text = sw.label,
                                                style = StudioSansStyles.Chip,
                                                color = if (selected) colors.onAccentContainer else colors.textPrimary
                                            )
                                        }
                                    }
                                }
                            }

                            if (config.bgSwatch != PassportBgSwatch.ORIGINAL) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Edge",
                                        style = StudioSansStyles.SliderLabel,
                                        color = colors.textSecondary,
                                        modifier = Modifier.width(38.dp)
                                    )
                                    NeoFlatSlider(
                                        value = config.bgEdgeSoftness,
                                        onValueChange = { config = config.copy(bgEdgeSoftness = it) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${(config.bgEdgeSoftness * 100).roundToInt()}%",
                                        style = StudioSansStyles.SliderLabel.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.textPrimary,
                                        modifier = Modifier.width(38.dp),
                                        textAlign = TextAlign.End
                                    )
                                }
                            }

                            Text(
                                text = "Formal Suit & Collar Overlay",
                                style = StudioSansStyles.SectionLabel,
                                color = colors.textSecondary
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(FormalSuitStyle.entries, key = { it.name }) { style ->
                                    StudioChip(
                                        label = style.label,
                                        selected = config.suitStyle == style,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            config = config.copy(suitStyle = style, bwSignatureInk = false)
                                            dragSuitMode = style != FormalSuitStyle.NONE
                                        },
                                        modifier = Modifier.testTag("passport_suit_${style.name.lowercase()}")
                                    )
                                }
                            }

                            if (config.suitStyle != FormalSuitStyle.NONE) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StudioChip(
                                        label = if (dragSuitMode) "Drag: Suit" else "Drag: Face",
                                        selected = dragSuitMode,
                                        onClick = { dragSuitMode = !dragSuitMode },
                                        modifier = Modifier.testTag("passport_suit_drag_toggle")
                                    )
                                    Text(
                                        text = "Size",
                                        style = StudioSansStyles.SliderLabel,
                                        color = colors.textSecondary
                                    )
                                    NeoFlatSlider(
                                        value = (suitScale - 0.6f) / 0.9f,
                                        onValueChange = { suitScale = (0.6f + it * 0.9f).coerceIn(0.6f, 1.5f) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        PassportStudioTab.RETOUCH -> {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                item {
                                    StudioChip(
                                        label = "B&W Signature",
                                        selected = config.bwSignatureInk,
                                        onClick = {
                                            config = config.copy(
                                                bwSignatureInk = !config.bwSignatureInk,
                                                targetKbLimit = if (!config.bwSignatureInk) 50 else config.targetKbLimit
                                            )
                                        },
                                        modifier = Modifier.testTag("passport_bw_toggle")
                                    )
                                }
                                item {
                                    StudioChip(
                                        label = "Cut Border",
                                        selected = config.drawCutBorder,
                                        onClick = { config = config.copy(drawCutBorder = !config.drawCutBorder) },
                                        modifier = Modifier.testTag("passport_border_toggle")
                                    )
                                }
                                item {
                                    StudioChip(
                                        label = "Name + Date",
                                        selected = config.includeNameDateStrip,
                                        onClick = { config = config.copy(includeNameDateStrip = !config.includeNameDateStrip) },
                                        modifier = Modifier.testTag("passport_namedate_toggle")
                                    )
                                }
                            }

                            RetouchSliderRow("Bright", (config.brightness + 0.4f) / 0.8f) {
                                config = config.copy(brightness = it * 0.8f - 0.4f)
                            }
                            RetouchSliderRow("Contrast", (config.contrast - 0.6f) / 0.9f) {
                                config = config.copy(contrast = 0.6f + it * 0.9f)
                            }
                            RetouchSliderRow("Warmth", (config.warmth + 0.4f) / 0.8f) {
                                config = config.copy(warmth = it * 0.8f - 0.4f)
                            }
                            RetouchSliderRow("Sharp", config.sharpness) {
                                config = config.copy(sharpness = it)
                            }

                            if (config.includeNameDateStrip) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedTextField(
                                        value = config.personNameText,
                                        onValueChange = { config = config.copy(personNameText = it.take(36)) },
                                        placeholder = { Text("Name", fontSize = 12.sp, fontFamily = FontFamily.SansSerif) },
                                        textStyle = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 13.sp, letterSpacing = 0.sp),
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = colors.accent,
                                            unfocusedBorderColor = colors.border,
                                            focusedTextColor = colors.textPrimary,
                                            unfocusedTextColor = colors.textPrimary
                                        ),
                                        modifier = Modifier
                                            .weight(1.2f)
                                            .testTag("passport_name_input")
                                    )
                                    OutlinedTextField(
                                        value = config.photoDateText,
                                        onValueChange = { config = config.copy(photoDateText = it.take(20)) },
                                        placeholder = { Text("Date (DD-MM-YYYY)", fontSize = 12.sp, fontFamily = FontFamily.SansSerif) },
                                        textStyle = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 13.sp, letterSpacing = 0.sp),
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = colors.accent,
                                            unfocusedBorderColor = colors.border,
                                            focusedTextColor = colors.textPrimary,
                                            unfocusedTextColor = colors.textPrimary
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("passport_date_input")
                                    )
                                }
                            }
                        }

                        PassportStudioTab.PRINT_SHEET -> {
                            // Immediately visible Paper Size selector (4×6 in, 5×7 in, A4, Custom Grid) with zero overflow
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                PrintPaperPreset.entries.forEach { paper ->
                                    StudioChip(
                                        label = paper.label,
                                        selected = sheetConfig.paperPreset == paper,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            sheetConfig = sheetConfig.copy(paperPreset = paper)
                                        },
                                        modifier = Modifier.testTag("passport_paper_${paper.name.lowercase()}")
                                    )
                                }
                            }

                            // Sheet Info + Cut Guides Toggle + Add Another Photo
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${sheetConfig.paperPreset.widthPx}×${sheetConfig.paperPreset.heightPx} px · Fits $maxSheetCapacity",
                                    style = StudioSansStyles.SectionLabel,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StudioChip(
                                        label = if (sheetConfig.drawCutGuides) "Guides On" else "Guides Off",
                                        selected = sheetConfig.drawCutGuides,
                                        onClick = { sheetConfig = sheetConfig.copy(drawCutGuides = !sheetConfig.drawCutGuides) },
                                        modifier = Modifier.testTag("passport_sheet_guides_toggle")
                                    )
                                    Surface(
                                        onClick = { pickGallery(forExtraCustomer = true) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = colors.accentContainer,
                                        border = BorderStroke(1.dp, colors.accent),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("passport_add_customer_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PersonAdd,
                                                contentDescription = "Add another photo",
                                                tint = colors.onAccentContainer,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "Add Another Photo",
                                                style = StudioSansStyles.Chip.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                                                color = colors.onAccentContainer,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            // Gap (mm) slider
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Gap",
                                    style = StudioSansStyles.SliderLabel,
                                    color = colors.textSecondary,
                                    modifier = Modifier.width(34.dp)
                                )
                                NeoFlatSlider(
                                    value = (sheetConfig.gapMm / 6f).coerceIn(0f, 1f),
                                    onValueChange = {
                                        val snapped = ((it * 6f) * 2f).roundToInt() / 2f
                                        sheetConfig = sheetConfig.copy(gapMm = snapped.coerceIn(0f, 6f))
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("passport_sheet_gap_slider")
                                )
                                Text(
                                    text = String.format(Locale.US, "%.1f mm", sheetConfig.gapMm),
                                    style = StudioSansStyles.SliderLabel.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary,
                                    modifier = Modifier.width(48.dp),
                                    textAlign = TextAlign.End
                                )
                            }

                            if (sheetConfig.paperPreset == PrintPaperPreset.CUSTOM_GRID) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Rows: ${sheetConfig.customRows}",
                                        style = StudioSansStyles.SliderLabel,
                                        color = colors.textPrimary
                                    )
                                    NeoFlatSlider(
                                        value = (sheetConfig.customRows - 1) / 9f,
                                        onValueChange = {
                                            sheetConfig = sheetConfig.copy(customRows = (1 + it * 9f).roundToInt().coerceIn(1, 10))
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "Cols: ${sheetConfig.customCols}",
                                        style = StudioSansStyles.SliderLabel,
                                        color = colors.textPrimary
                                    )
                                    NeoFlatSlider(
                                        value = (sheetConfig.customCols - 1) / 7f,
                                        onValueChange = {
                                            sheetConfig = sheetConfig.copy(customCols = (1 + it * 7f).roundToInt().coerceIn(1, 8))
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            if (sheetSinglePhotoBitmap != null || previewImageBitmap != null) {
                                CustomerCopiesRow(
                                    label = config.personNameText.trim().ifEmpty { "Photo 1 (${config.preset.badge})" },
                                    copies = primaryCopies,
                                    maxFillCount = maxSheetCapacity,
                                    onFillMax = { primaryCopies = maxSheetCapacity.coerceIn(1, 60) },
                                    onDecrement = { if (primaryCopies > 0) primaryCopies-- },
                                    onIncrement = { if (primaryCopies < 60) primaryCopies++ },
                                    onRemove = null
                                )
                            }

                            extraCustomers.forEachIndexed { idx, slot ->
                                CustomerCopiesRow(
                                    label = "${slot.label} (${slot.widthMm.roundToInt()}×${slot.heightMm.roundToInt()} mm)",
                                    copies = slot.copies,
                                    maxFillCount = null,
                                    onFillMax = null,
                                    onDecrement = {
                                        extraCustomers = extraCustomers.mapIndexed { i, s ->
                                            if (i == idx) s.copy(copies = (s.copies - 1).coerceAtLeast(1)) else s
                                        }
                                    },
                                    onIncrement = {
                                        extraCustomers = extraCustomers.mapIndexed { i, s ->
                                            if (i == idx) s.copy(copies = (s.copies + 1).coerceAtMost(60)) else s
                                        }
                                    },
                                    onRemove = {
                                        extraCustomers = extraCustomers.filterIndexed { i, _ -> i != idx }
                                    }
                                )
                            }
                        }
                    }

                    // TARGET KB BAR (single photo tabs)
                    if (activeTab != PassportStudioTab.PRINT_SHEET) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = "Max KB",
                                style = StudioSansStyles.SectionLabel,
                                color = colors.textSecondary
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                items(TargetKbOptions, key = { it ?: -1 }) { kb ->
                                    StudioChip(
                                        label = if (kb == null) "Auto" else "≤$kb KB",
                                        selected = config.targetKbLimit == kb,
                                        onClick = {
                                            config = config.copy(
                                                targetKbLimit = kb,
                                                outputFormat = if (kb != null) ExtenderOutputFormat.JPG else config.outputFormat
                                            )
                                        },
                                        modifier = Modifier.testTag("passport_kb_${kb ?: "auto"}")
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // BOTTOM EXPORT ACTIONS
                if (activeTab == PassportStudioTab.PRINT_SHEET) {
                    val hasSlots = allCustomerSlots.isNotEmpty()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        NeoPrimaryButton(
                            text = "Save JPG",
                            leadingIcon = Icons.Default.SaveAlt,
                            enabled = hasSlots && !isBusy,
                            onClick = {
                                scope.launch {
                                    isBusy = true
                                    busyMessage = "Saving 300 DPI JPG..."
                                    try {
                                        val fullSheet = PassportSheetRenderer.renderPrintSheet(
                                            customers = allCustomerSlots,
                                            sheetConfig = sheetConfig,
                                            scaleFactor = 1.0f
                                        )
                                        val bytes = PhotoProcessingUtils.encodeJpegWithDpi(fullSheet.bitmap, 96, 300)
                                        if (fullSheet.bitmap !== renderedSheetResult?.bitmap && !fullSheet.bitmap.isRecycled) {
                                            fullSheet.bitmap.recycle()
                                        }
                                        val saved = PhotoProcessingUtils.saveImageBytesToGallery(
                                            context = context,
                                            bytes = bytes,
                                            fileNamePrefix = "GlassFinder_PrintSheet_${sheetConfig.paperPreset.name}",
                                            format = ExtenderOutputFormat.JPG
                                        )
                                        saved.onSuccess { showSnackbar("Saved ${sheetConfig.paperPreset.label} @ 300 DPI: $it") }
                                            .onFailure { showSnackbar("Save failed: ${it.localizedMessage ?: "Error"}") }
                                    } finally {
                                        isBusy = false
                                    }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("passport_save_sheet_button")
                        )

                        NeoSecondaryButton(
                            text = "PDF",
                            leadingIcon = Icons.Default.PictureAsPdf,
                            enabled = hasSlots && !isBusy,
                            onClick = {
                                scope.launch {
                                    isBusy = true
                                    busyMessage = "Creating PDF..."
                                    try {
                                        val fullSheet = PassportSheetRenderer.renderPrintSheet(
                                            customers = allCustomerSlots,
                                            sheetConfig = sheetConfig,
                                            scaleFactor = 1.0f
                                        )
                                        val pdfBytes = PassportSheetRenderer.exportPrintSheetPdfBytes(
                                            sheetBitmap = fullSheet.bitmap,
                                            paperWidthIn = sheetConfig.paperPreset.widthIn,
                                            paperHeightIn = sheetConfig.paperPreset.heightIn
                                        )
                                        if (fullSheet.bitmap !== renderedSheetResult?.bitmap && !fullSheet.bitmap.isRecycled) {
                                            fullSheet.bitmap.recycle()
                                        }
                                        val saved = PhotoProcessingUtils.savePdfBytesToDocuments(
                                            context = context,
                                            pdfBytes = pdfBytes,
                                            fileNamePrefix = "GlassFinder_PrintSheet_${sheetConfig.paperPreset.name}"
                                        )
                                        saved.onSuccess { showSnackbar("PDF saved to Documents/GlassFinderStudio: $it") }
                                            .onFailure { showSnackbar("PDF failed: ${it.localizedMessage ?: "Error"}") }
                                    } finally {
                                        isBusy = false
                                    }
                                }
                            },
                            backgroundColor = colors.secondaryCard,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(0.75f)
                                .testTag("passport_export_pdf_button")
                        )

                        NeoSecondaryButton(
                            text = "Print",
                            leadingIcon = Icons.Default.Print,
                            enabled = hasSlots && !isBusy,
                            onClick = {
                                scope.launch {
                                    isBusy = true
                                    busyMessage = "Preparing printer..."
                                    try {
                                        val fullSheet = PassportSheetRenderer.renderPrintSheet(
                                            customers = allCustomerSlots,
                                            sheetConfig = sheetConfig,
                                            scaleFactor = 1.0f
                                        )
                                        val res = PassportSheetRenderer.printSheetViaSystemSpooler(
                                            context = context,
                                            sheetBitmap = fullSheet.bitmap,
                                            paperPreset = sheetConfig.paperPreset
                                        )
                                        if (fullSheet.bitmap !== renderedSheetResult?.bitmap && !fullSheet.bitmap.isRecycled) {
                                            fullSheet.bitmap.recycle()
                                        }
                                        res.onFailure { showSnackbar("Print error: ${it.localizedMessage ?: "Error"}") }
                                    } finally {
                                        isBusy = false
                                    }
                                }
                            },
                            backgroundColor = colors.secondaryCard,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(0.8f)
                                .testTag("passport_print_button")
                        )

                        NeoIconButton(
                            icon = Icons.Default.Share,
                            contentDescription = "Share print sheet",
                            enabled = hasSlots && !isBusy,
                            onClick = {
                                scope.launch {
                                    isBusy = true
                                    busyMessage = "Sharing sheet..."
                                    try {
                                        val fullSheet = PassportSheetRenderer.renderPrintSheet(
                                            customers = allCustomerSlots,
                                            sheetConfig = sheetConfig,
                                            scaleFactor = 1.0f
                                        )
                                        val bytes = PhotoProcessingUtils.encodeJpegWithDpi(fullSheet.bitmap, 96, 300)
                                        if (fullSheet.bitmap !== renderedSheetResult?.bitmap && !fullSheet.bitmap.isRecycled) {
                                            fullSheet.bitmap.recycle()
                                        }
                                        PhotoProcessingUtils.shareBytes(
                                            context = context,
                                            bytes = bytes,
                                            fileNamePrefix = "GlassFinder_PrintSheet",
                                            extension = "jpg",
                                            mimeType = "image/jpeg",
                                            chooserTitle = "Share 300 DPI Print Sheet"
                                        )
                                    } finally {
                                        isBusy = false
                                    }
                                }
                            },
                            size = 44.dp,
                            iconSize = 18.dp,
                            modifier = Modifier.testTag("passport_share_sheet_button")
                        )
                    }
                } else {
                    val hasPhoto = previewSourceBitmap != null
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NeoPrimaryButton(
                            text = estimatedKb?.let { "Save (~${it.roundToInt()} KB)" } ?: "Save Photo",
                            leadingIcon = Icons.Default.SaveAlt,
                            enabled = hasPhoto && !isBusy,
                            onClick = {
                                scope.launch {
                                    isBusy = true
                                    busyMessage = "Saving exact photo..."
                                    try {
                                        val effCfg = currentEffectiveConfig()
                                        val finalBmp = ensureFullResSingleRendered() ?: return@launch
                                        val enc = PassportSheetRenderer.encodeSinglePhoto(finalBmp, effCfg)
                                        if (!finalBmp.isRecycled) finalBmp.recycle()
                                        estimatedKb = enc.sizeKb
                                        val fmt = if (effCfg.targetKbLimit != null) ExtenderOutputFormat.JPG else effCfg.outputFormat
                                        val saved = PhotoProcessingUtils.saveImageBytesToGallery(
                                            context = context,
                                            bytes = enc.bytes,
                                            fileNamePrefix = "GlassFinder_${effCfg.preset.id}",
                                            format = fmt
                                        )
                                        saved.onSuccess {
                                            showSnackbar("Saved ${enc.width}×${enc.height} (${String.format(Locale.US, "%.1f", enc.sizeKb)} KB): $it")
                                        }.onFailure {
                                            showSnackbar("Save failed: ${it.localizedMessage ?: "Error"}")
                                        }
                                    } finally {
                                        isBusy = false
                                    }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 11.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .testTag("passport_save_single_button")
                        )

                        NeoSecondaryButton(
                            text = "Print Sheet",
                            leadingIcon = Icons.Default.GridView,
                            enabled = (hasPhoto || extraCustomers.isNotEmpty()) && !isBusy,
                            onClick = { activeTab = PassportStudioTab.PRINT_SHEET },
                            backgroundColor = colors.secondaryCard,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 11.dp),
                            modifier = Modifier
                                .weight(0.95f)
                                .testTag("passport_open_sheet_button")
                        )

                        NeoIconButton(
                            icon = Icons.Default.Share,
                            contentDescription = "Share passport photo",
                            enabled = hasPhoto && !isBusy,
                            onClick = {
                                scope.launch {
                                    isBusy = true
                                    busyMessage = "Preparing share..."
                                    try {
                                        val effCfg = currentEffectiveConfig()
                                        val finalBmp = ensureFullResSingleRendered() ?: return@launch
                                        val enc = PassportSheetRenderer.encodeSinglePhoto(finalBmp, effCfg)
                                        if (!finalBmp.isRecycled) finalBmp.recycle()
                                        estimatedKb = enc.sizeKb
                                        val fmt = if (effCfg.targetKbLimit != null) ExtenderOutputFormat.JPG else effCfg.outputFormat
                                        PhotoProcessingUtils.shareBytes(
                                            context = context,
                                            bytes = enc.bytes,
                                            fileNamePrefix = "GlassFinder_${effCfg.preset.id}",
                                            extension = fmt.extension,
                                            mimeType = fmt.mimeType,
                                            chooserTitle = "Share ID Photo"
                                        )
                                    } finally {
                                        isBusy = false
                                    }
                                }
                            },
                            size = 44.dp,
                            iconSize = 18.dp,
                            modifier = Modifier.testTag("passport_share_single_button")
                        )
                    }
                }
            }
        }
    }

    if (showBgColorPicker) {
        PassportColorPickerDialog(
            initialColorArgb = colorPickerInitialArgb,
            onDismiss = {
                // Cancel preserves active background color untouched
                showBgColorPicker = false
            },
            onApply = { draftArgb ->
                config = config.copy(
                    bgSwatch = PassportBgSwatch.CUSTOM,
                    customBgArgb = draftArgb,
                    bwSignatureInk = false
                )
                showBgColorPicker = false
            }
        )
    }

    if (showCustomSizeDialog) {
        PassportCustomSizeDialog(
            initialUnit = config.customUnit,
            initialWidth = config.customWidthInput,
            initialHeight = config.customHeightInput,
            initialDpi = config.customDpi,
            onDismiss = { showCustomSizeDialog = false },
            onApply = { unit, w, h, dpi ->
                val customPreset = PassportPresetsCatalog.presets.first { it.id == "custom_size" }
                config = config.copy(
                    preset = customPreset,
                    customUnit = unit,
                    customWidthInput = w,
                    customHeightInput = h,
                    customDpi = dpi
                )
                showCustomSizeDialog = false
            }
        )
    }
}

private fun PassportEditConfig.isSignatureModeActive(): Boolean =
    preset.isSignatureMode || bwSignatureInk

@Composable
private fun StudioBadgePill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(9.dp),
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(1.dp, NeoTheme.colors.border.copy(alpha = 0.65f))
    ) {
        Text(
            text = text,
            style = StudioSansStyles.Badge,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun StudioChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    accentOutlined: Boolean = false
) {
    val colors = NeoTheme.colors
    val bg = when {
        selected -> colors.accent
        accentOutlined -> colors.accentContainer
        else -> colors.secondaryCard
    }
    val fg = when {
        !enabled -> colors.textSecondary
        selected -> colors.onAccent
        accentOutlined -> colors.onAccentContainer
        else -> colors.textPrimary
    }
    val border = when {
        selected -> BorderStroke(1.5.dp, colors.accent)
        accentOutlined -> BorderStroke(1.dp, colors.accent.copy(alpha = 0.65f))
        else -> BorderStroke(1.dp, colors.border.copy(alpha = 0.7f))
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        color = bg,
        contentColor = fg,
        border = border,
        modifier = modifier.defaultMinSize(minHeight = 36.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                text = label,
                style = StudioSansStyles.Chip.copy(
                    fontWeight = if (selected || accentOutlined) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RetouchSliderRow(
    label: String,
    value01: Float,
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
            style = StudioSansStyles.SliderLabel,
            color = colors.textSecondary,
            modifier = Modifier.width(58.dp)
        )
        NeoFlatSlider(
            value = value01.coerceIn(0f, 1f),
            onValueChange = { onChange(it.coerceIn(0f, 1f)) },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun CustomerCopiesRow(
    label: String,
    copies: Int,
    maxFillCount: Int?,
    onFillMax: (() -> Unit)?,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    onRemove: (() -> Unit)?
) {
    val colors = NeoTheme.colors
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = colors.secondaryCard,
        border = BorderStroke(1.dp, colors.border.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                style = StudioSansStyles.Chip.copy(fontSize = 12.sp),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (maxFillCount != null && onFillMax != null && copies != maxFillCount) {
                Surface(
                    onClick = onFillMax,
                    shape = RoundedCornerShape(8.dp),
                    color = colors.accentContainer,
                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.55f)),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(
                        text = "Fill $maxFillCount",
                        style = StudioSansStyles.Badge,
                        color = colors.onAccentContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Surface(
                onClick = onDecrement,
                shape = RoundedCornerShape(8.dp),
                color = colors.card,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("passport_copies_minus")
            ) {
                Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
                    Text("-", fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                }
            }
            Text(
                text = "$copies",
                style = StudioSansStyles.Chip.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                modifier = Modifier.width(26.dp),
                textAlign = TextAlign.Center
            )
            Surface(
                onClick = onIncrement,
                shape = RoundedCornerShape(8.dp),
                color = colors.card,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("passport_copies_plus")
            ) {
                Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
                    Text("+", fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                }
            }
            if (onRemove != null) {
                Surface(
                    onClick = onRemove,
                    shape = RoundedCornerShape(8.dp),
                    color = colors.error.copy(alpha = 0.14f),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Remove photo",
                        tint = colors.error,
                        modifier = Modifier
                            .padding(6.dp)
                            .size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PassportColorPickerDialog(
    initialColorArgb: Int,
    onDismiss: () -> Unit,
    onApply: (Int) -> Unit
) {
    val colors = NeoTheme.colors
    var r by remember(initialColorArgb) { mutableFloatStateOf(((initialColorArgb ushr 16) and 0xFF) / 255f) }
    var g by remember(initialColorArgb) { mutableFloatStateOf(((initialColorArgb ushr 8) and 0xFF) / 255f) }
    var b by remember(initialColorArgb) { mutableFloatStateOf((initialColorArgb and 0xFF) / 255f) }

    val rInt = (r * 255f).roundToInt().coerceIn(0, 255)
    val gInt = (g * 255f).roundToInt().coerceIn(0, 255)
    val bInt = (b * 255f).roundToInt().coerceIn(0, 255)
    val draftColorArgb = AndroidColor.rgb(rInt, gInt, bInt)
    val hexString = String.format(Locale.US, "#%02X%02X%02X", rInt, gInt, bInt)

    NeoDialogContainer(
        onDismissRequest = onDismiss,
        title = "Pick Colour",
        badgeText = null,
        icon = Icons.Default.Palette
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Preview",
                style = StudioSansStyles.SectionLabel,
                color = colors.textSecondary
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = colors.accentContainer
            ) {
                Text(
                    text = hexString,
                    style = StudioSansStyles.Badge,
                    color = colors.onAccentContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(draftColorArgb))
                .border(NeoDimens.BorderWidth, colors.border, RoundedCornerShape(14.dp))
        )

        Spacer(modifier = Modifier.height(14.dp))

        ColorSliderRow("Red", rInt, r) { r = it }
        Spacer(modifier = Modifier.height(6.dp))
        ColorSliderRow("Green", gInt, g) { g = it }
        Spacer(modifier = Modifier.height(6.dp))
        ColorSliderRow("Blue", bInt, b) { b = it }

        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            NeoSecondaryButton(
                text = "Cancel",
                onClick = onDismiss,
                backgroundColor = colors.secondaryCard,
                modifier = Modifier
                    .weight(1f)
                    .testTag("passport_color_picker_cancel")
            )
            NeoPrimaryButton(
                text = "Use Colour",
                onClick = { onApply(draftColorArgb) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("passport_color_picker_apply")
            )
        }
    }
}

@Composable
private fun ColorSliderRow(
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
            style = StudioSansStyles.SliderLabel,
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
            style = StudioSansStyles.SliderLabel.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary,
            modifier = Modifier.width(32.dp),
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun PassportCustomSizeDialog(
    initialUnit: PassportUnit,
    initialWidth: Float,
    initialHeight: Float,
    initialDpi: Int,
    onDismiss: () -> Unit,
    onApply: (PassportUnit, Float, Float, Int) -> Unit
) {
    val colors = NeoTheme.colors
    var unit by remember { mutableStateOf(initialUnit) }
    var wText by remember { mutableStateOf(initialWidth.toInt().toString()) }
    var hText by remember { mutableStateOf(initialHeight.toInt().toString()) }
    var dpi by remember { mutableIntStateOf(initialDpi) }

    NeoDialogContainer(
        onDismissRequest = onDismiss,
        title = "Custom ID Size",
        badgeText = null,
        icon = Icons.Default.Straighten
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PassportUnit.entries.forEach { u ->
                StudioChip(
                    label = u.label.uppercase(),
                    selected = unit == u,
                    onClick = { unit = u },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = wText,
                onValueChange = { wText = it },
                label = {
                    Text(
                        text = "Width (${unit.label})",
                        style = StudioSansStyles.Subtitle
                    )
                },
                textStyle = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 14.sp,
                    letterSpacing = 0.sp
                ),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = hText,
                onValueChange = { hText = it },
                label = {
                    Text(
                        text = "Height (${unit.label})",
                        style = StudioSansStyles.Subtitle
                    )
                },
                textStyle = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 14.sp,
                    letterSpacing = 0.sp
                ),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(200, 300).forEach { candidate ->
                StudioChip(
                    label = "$candidate DPI",
                    selected = dpi == candidate,
                    onClick = { dpi = candidate },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("passport_dpi_$candidate")
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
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
                    val w = (wText.toFloatOrNull() ?: initialWidth).coerceAtLeast(1f)
                    val h = (hText.toFloatOrNull() ?: initialHeight).coerceAtLeast(1f)
                    onApply(unit, w, h, dpi)
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}
