package com.glassfinderpro.aakif

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.glassfinderpro.aakif.ui.*
import com.glassfinderpro.aakif.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.roundToInt

private enum class PassportStudioTab(val label: String) {
    CROP_SIZE("SIZE & ALIGN"),
    BG_SUIT("BG & SUIT"),
    RETOUCH("RETOUCH"),
    PRINT_SHEET("PRINT SHEET")
}

private val TargetKbOptions = listOf<Int?>(null, 20, 30, 50, 100, 200)

/**
 * 100% Offline Passport, Visa, PAN, Signature & Multi-Customer Print Sheet Studio.
 */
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
                outputFormat = if (initialPreset.defaultTargetKb != null) ExtenderOutputFormat.JPG else ExtenderOutputFormat.JPG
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

    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var personMask by remember { mutableStateOf<PortraitMaskBuffer?>(null) }
    var renderedSingleBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var liveEncodedBytesInfo by remember { mutableStateOf<PhotoProcessingUtils.EncodedPhotoResult?>(null) }
    var showOvalGuide by remember { mutableStateOf(true) }
    var dragSuitMode by remember { mutableStateOf(false) }

    var isBusy by remember { mutableStateOf(false) }
    var busyMessage by remember { mutableStateOf("PROCESSING...") }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var showBgColorPicker by remember { mutableStateOf(false) }
    var showCustomSizeDialog by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pickTargetForCustomerSlot by remember { mutableStateOf(false) }

    // Multi-customer print sheet state
    var extraCustomers by remember { mutableStateOf<List<PassportCustomerSlot>>(emptyList()) }
    var primaryCopies by remember { mutableStateOf(8) }
    var sheetConfig by remember { mutableStateOf(PrintSheetConfig()) }
    var renderedSheetResult by remember { mutableStateOf<PrintSheetRenderResult?>(null) }

    val singleImageBitmap: ImageBitmap? = remember(renderedSingleBitmap) {
        renderedSingleBitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }
    val sheetImageBitmap: ImageBitmap? = remember(renderedSheetResult) {
        renderedSheetResult?.bitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

    fun applyPrimaryPhoto(bmp: Bitmap) {
        val oldSrc = sourceBitmap
        sourceBitmap = bmp
        personMask = null
        dragSuitMode = false
        if (oldSrc != null && oldSrc !== bmp && !oldSrc.isRecycled) {
            oldSrc.recycle()
        }

        scope.launch {
            isBusy = true
            busyMessage = "ALIGNING & SEGMENTING..."
            try {
                val aspect = config.effectiveWidthMm() / config.effectiveHeightMm().coerceAtLeast(1f)
                if (!config.bwSignatureInk) {
                    val alignRes = PassportSheetRenderer.autoAlignFace(bmp, aspect)
                    config = config.copy(cropTransform = alignRes.transform)
                    statusBanner = alignRes.statusMessage
                }
                if (config.bgSwatch != PassportBgSwatch.ORIGINAL && !config.bwSignatureInk) {
                    val mask = PassportSheetRenderer.generatePersonCutoutMask(
                        context = context,
                        sourceBitmap = bmp,
                        cancelFlag = AtomicBoolean(false)
                    )
                    personMask = mask
                }
            } catch (_: Throwable) {
                statusBanner = "Photo ready; adjust framing manually"
            } finally {
                isBusy = false
            }
        }
    }

    // Re-generate ML Kit Selfie mask on demand if user turns BG swap ON after picking Original
    LaunchedEffect(config.bgSwatch, config.bwSignatureInk, sourceBitmap) {
        val bmp = sourceBitmap ?: return@LaunchedEffect
        if (config.bgSwatch != PassportBgSwatch.ORIGINAL && !config.bwSignatureInk && personMask == null) {
            isBusy = true
            busyMessage = "CUTTING OUT PERSON..."
            try {
                personMask = PassportSheetRenderer.generatePersonCutoutMask(
                    context = context,
                    sourceBitmap = bmp,
                    cancelFlag = AtomicBoolean(false)
                )
            } catch (_: Throwable) {
                statusBanner = "Person cutout failed; keeping original background"
            } finally {
                isBusy = false
            }
        }
    }

    // Debounced live single-photo render & live KB/DPI telemetry
    LaunchedEffect(sourceBitmap, personMask, config) {
        val bmp = sourceBitmap ?: return@LaunchedEffect
        delay(90L)
        val rendered = PassportSheetRenderer.renderSinglePassportPhoto(bmp, personMask, config)
        val encoded = PassportSheetRenderer.encodeSinglePhoto(rendered, config)
        val old = renderedSingleBitmap
        renderedSingleBitmap = rendered
        liveEncodedBytesInfo = encoded
        if (old != null && old !== rendered && !old.isRecycled) {
            old.recycle()
        }
    }

    // Rebuild 300 DPI multi-customer print sheet whenever customers/layout/single photo changes
    val allCustomerSlots = remember(renderedSingleBitmap, primaryCopies, extraCustomers, config) {
        val list = mutableListOf<PassportCustomerSlot>()
        val mainBmp = renderedSingleBitmap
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

    LaunchedEffect(activeTab, allCustomerSlots, sheetConfig) {
        if (activeTab != PassportStudioTab.PRINT_SHEET || allCustomerSlots.isEmpty()) return@LaunchedEffect
        delay(120L)
        val res = PassportSheetRenderer.renderPrintSheet(allCustomerSlots, sheetConfig)
        val oldBmp = renderedSheetResult?.bitmap
        renderedSheetResult = res
        if (oldBmp != null && oldBmp !== res.bitmap && !oldBmp.isRecycled) {
            oldBmp.recycle()
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val forExtra = pickTargetForCustomerSlot
            pickTargetForCustomerSlot = false
            scope.launch {
                val bmp = PhotoExtenderStorageHelper.decodeBitmapFromUri(context, uri, maxDimension = 2000)
                if (bmp != null) {
                    if (forExtra) {
                        val slot = PassportCustomerSlot(
                            id = UUID.randomUUID().toString(),
                            label = "Customer ${extraCustomers.size + 2}",
                            photoBitmap = bmp,
                            copies = 4,
                            widthMm = config.effectiveWidthMm(),
                            heightMm = config.effectiveHeightMm()
                        )
                        extraCustomers = extraCustomers + slot
                        showSnackbar("Added ${slot.label} to sheet")
                    } else {
                        applyPrimaryPhoto(bmp)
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
                val bmp = PhotoExtenderStorageHelper.decodeBitmapFromUri(context, uri, maxDimension = 2000)
                if (bmp != null) {
                    if (forExtra) {
                        val slot = PassportCustomerSlot(
                            id = UUID.randomUUID().toString(),
                            label = "Customer ${extraCustomers.size + 2}",
                            photoBitmap = bmp,
                            copies = 4,
                            widthMm = config.effectiveWidthMm(),
                            heightMm = config.effectiveHeightMm()
                        )
                        extraCustomers = extraCustomers + slot
                    } else {
                        applyPrimaryPhoto(bmp)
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

    BackHandler {
        when {
            showBgColorPicker -> showBgColorPicker = false
            showCustomSizeDialog -> showCustomSizeDialog = false
            else -> onBackClick()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val toRecycle = mutableListOf<Bitmap>()
            sourceBitmap?.let { toRecycle.add(it) }
            renderedSingleBitmap?.let { toRecycle.add(it) }
            renderedSheetResult?.bitmap?.let { toRecycle.add(it) }
            extraCustomers.forEach { toRecycle.add(it.photoBitmap) }
            toRecycle.distinct().forEach { if (!it.isRecycled) it.recycle() }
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
                        text = if (config.isSignatureModeActive()) "SIGNATURE & KB STUDIO" else "PASSPORT PHOTO STUDIO",
                        style = NeoTextStyles.ScreenTitle.copy(fontSize = 15.5.sp),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val (pxW, pxH) = config.targetPixelSize()
                    val kbReadout = liveEncodedBytesInfo?.let {
                        String.format(Locale.US, " · %.1f KB", it.sizeKb)
                    } ?: ""
                    Text(
                        text = "${config.preset.name.uppercase()} · ${pxW}×${pxH}PX · ${config.effectiveDpi()} DPI$kbReadout",
                        style = NeoTextStyles.MonoSmall.copy(fontSize = 9.sp),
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
                if (sourceBitmap == null && extraCustomers.isEmpty()) {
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
                            NeoStickerLabel(
                                text = "100% OFFLINE STUDIO",
                                rotationDegrees = -2f,
                                backgroundColor = colors.accent,
                                textColor = colors.onAccent
                            )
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
                                style = NeoTextStyles.CardTitle.copy(fontSize = 17.sp),
                                color = colors.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "ML Kit auto face align, instant BG swap, formal suit overlay, strict Target KB resizer, and 4×6 / A4 300 DPI print sheets.",
                                style = NeoTextStyles.Subtitle,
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
                            NeoStickerLabel(
                                text = "${sheetConfig.paperPreset.label.uppercase()} · ${sheetRes.placedCount} PHOTOS",
                                rotationDegrees = -1.2f,
                                backgroundColor = colors.accent,
                                textColor = colors.onAccent,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp)
                            )
                            NeoStickerLabel(
                                text = "${sheetRes.bitmap.width}×${sheetRes.bitmap.height} · 300 DPI",
                                rotationDegrees = 1.2f,
                                backgroundColor = colors.card,
                                textColor = colors.textPrimary,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                            )
                        }
                    }
                } else if (singleImageBitmap != null) {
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
                                .pointerInput(dragSuitMode) {
                                    detectTransformGestures { _, pan, zoom, rotation ->
                                        val w = size.width.toFloat().coerceAtLeast(1f)
                                        val h = size.height.toFloat().coerceAtLeast(1f)
                                        if (dragSuitMode && config.suitStyle != FormalSuitStyle.NONE) {
                                            config = config.copy(
                                                suitOffsetXNorm = (config.suitOffsetXNorm + pan.x / w).coerceIn(-0.35f, 0.35f),
                                                suitOffsetYNorm = (config.suitOffsetYNorm + pan.y / h).coerceIn(-0.02f, 0.48f),
                                                suitScale = (config.suitScale * zoom).coerceIn(0.6f, 1.5f)
                                            )
                                        } else {
                                            val tr = config.cropTransform
                                            config = config.copy(
                                                cropTransform = tr.copy(
                                                    zoom = (tr.zoom * zoom).coerceIn(0.5f, 3.8f),
                                                    panXNorm = (tr.panXNorm + pan.x / w).coerceIn(-0.6f, 0.6f),
                                                    panYNorm = (tr.panYNorm + pan.y / h).coerceIn(-0.6f, 0.6f),
                                                    rotationDeg = ((tr.rotationDeg + rotation) % 360f).coerceIn(-45f, 45f)
                                                )
                                            )
                                        }
                                    }
                                }
                                .testTag("passport_preview_canvas"),
                            contentAlignment = Alignment.Center
                        ) {
                            CheckerboardCanvas(modifier = Modifier.fillMaxSize())
                            Image(
                                bitmap = singleImageBitmap,
                                contentDescription = "Passport photo preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(12.dp)
                            )

                            // Translucent Oval Face Alignment Guide (never burned into saved image!)
                            if (showOvalGuide && !config.bwSignatureInk) {
                                val guideColor = colors.accent
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val bmpW = singleImageBitmap.width.toFloat().coerceAtLeast(1f)
                                    val bmpH = singleImageBitmap.height.toFloat().coerceAtLeast(1f)
                                    val pad = 12.dp.toPx()
                                    val availW = (size.width - pad * 2f).coerceAtLeast(1f)
                                    val availH = (size.height - pad * 2f).coerceAtLeast(1f)
                                    val scale = kotlin.math.min(availW / bmpW, availH / bmpH)
                                    val drawW = bmpW * scale
                                    val drawH = bmpH * scale
                                    val left = (size.width - drawW) * 0.5f
                                    val top = (size.height - drawH) * 0.5f

                                    val ovalW = drawW * 0.56f
                                    val ovalH = drawH * 0.60f
                                    val ovalLeft = left + (drawW - ovalW) * 0.5f
                                    val ovalTop = top + drawH * 0.14f
                                    drawOval(
                                        color = guideColor.copy(alpha = 0.78f),
                                        topLeft = Offset(ovalLeft, ovalTop),
                                        size = Size(ovalW, ovalH),
                                        style = Stroke(
                                            width = 2.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                                        )
                                    )
                                    // Eye level indicator line (~41% height)
                                    val eyeY = top + drawH * 0.41f
                                    drawLine(
                                        color = guideColor.copy(alpha = 0.45f),
                                        start = Offset(ovalLeft, eyeY),
                                        end = Offset(ovalLeft + ovalW, eyeY),
                                        strokeWidth = 1.dp.toPx()
                                    )
                                }
                            }

                            val infoText = liveEncodedBytesInfo?.let {
                                String.format(
                                    Locale.US,
                                    "%d×%dPX · %.1f KB",
                                    it.width,
                                    it.height,
                                    it.sizeKb
                                )
                            } ?: "${config.preset.badge}"
                            NeoStickerLabel(
                                text = infoText,
                                rotationDegrees = -1.2f,
                                backgroundColor = colors.card,
                                textColor = colors.textPrimary,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp)
                            )

                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (!config.bwSignatureInk) {
                                    Surface(
                                        onClick = { showOvalGuide = !showOvalGuide },
                                        shape = RoundedCornerShape(9.dp),
                                        color = if (showOvalGuide) colors.accent else colors.card,
                                        border = BorderStroke(1.5.dp, colors.border),
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Text(
                                            text = if (showOvalGuide) "GUIDE ON" else "GUIDE OFF",
                                            style = NeoTextStyles.MonoSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                            color = if (showOvalGuide) colors.onAccent else colors.textPrimary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                        )
                                    }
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
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = banner,
                                        style = NeoTextStyles.MonoSmall.copy(fontSize = 9.sp),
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
                            .border(2.dp, colors.accent, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = busyMessage,
                            style = NeoTextStyles.MonoSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                    }
                }
            }

            // TABBED COMPACT WORKBENCH DOCK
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
                            border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.border else colors.border.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 34.dp)
                                .testTag("passport_tab_${tab.name.lowercase()}")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
                                Text(
                                    text = tab.label,
                                    style = NeoTextStyles.MonoSmall.copy(
                                        fontSize = 9.sp,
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
                        .heightIn(max = 220.dp)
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
                                    NeoChip(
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

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                NeoSecondaryButton(
                                    text = "Auto Align Face",
                                    leadingIcon = Icons.Default.Face,
                                    enabled = sourceBitmap != null && !isBusy,
                                    onClick = {
                                        val bmp = sourceBitmap ?: return@NeoSecondaryButton
                                        scope.launch {
                                            isBusy = true
                                            busyMessage = "ALIGNING FACE..."
                                            val aspect = config.effectiveWidthMm() / config.effectiveHeightMm().coerceAtLeast(1f)
                                            val res = PassportSheetRenderer.autoAlignFace(bmp, aspect)
                                            config = config.copy(cropTransform = res.transform)
                                            statusBanner = res.statusMessage
                                            isBusy = false
                                        }
                                    },
                                    backgroundColor = colors.secondaryCard,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 9.dp),
                                    modifier = Modifier
                                        .weight(1.1f)
                                        .testTag("passport_auto_align_button")
                                )

                                NeoSecondaryButton(
                                    text = "Custom Size",
                                    leadingIcon = Icons.Default.Straighten,
                                    onClick = { showCustomSizeDialog = true },
                                    backgroundColor = colors.secondaryCard,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 9.dp),
                                    modifier = Modifier
                                        .weight(0.9f)
                                        .testTag("passport_custom_size_button")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "TILT",
                                    style = NeoTextStyles.MonoSmall.copy(fontSize = 9.5.sp),
                                    color = colors.textSecondary,
                                    modifier = Modifier.width(34.dp)
                                )
                                NeoFlatSlider(
                                    value = (config.cropTransform.rotationDeg + 20f) / 40f,
                                    onValueChange = { v ->
                                        val deg = (v * 40f - 20f).coerceIn(-20f, 20f)
                                        config = config.copy(
                                            cropTransform = config.cropTransform.copy(rotationDeg = deg)
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("passport_tilt_slider")
                                )
                                Text(
                                    text = String.format(Locale.US, "%.1f°", config.cropTransform.rotationDeg),
                                    style = NeoTextStyles.MonoSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary,
                                    modifier = Modifier.width(40.dp),
                                    textAlign = TextAlign.End
                                )
                            }
                        }

                        PassportStudioTab.BG_SUIT -> {
                            Text(
                                text = "BACKGROUND COLOR (ML KIT CUTOUT)",
                                style = NeoTextStyles.MonoSmall.copy(fontSize = 9.sp),
                                color = colors.textSecondary
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(PassportBgSwatch.entries, key = { it.name }) { sw ->
                                    val selected = config.bgSwatch == sw
                                    val chipColor = when (sw) {
                                        PassportBgSwatch.ORIGINAL -> colors.secondaryCard
                                        PassportBgSwatch.CUSTOM -> Color(config.customBgArgb)
                                        else -> Color(sw.argb ?: 0xFFFFFFFF.toInt())
                                    }
                                    Surface(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (sw == PassportBgSwatch.CUSTOM) {
                                                config = config.copy(bgSwatch = sw, bwSignatureInk = false)
                                                showBgColorPicker = true
                                            } else {
                                                config = config.copy(bgSwatch = sw, bwSignatureInk = false)
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) colors.accentContainer else colors.secondaryCard,
                                        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.accent else colors.border),
                                        modifier = Modifier.testTag("passport_bg_${sw.name.lowercase()}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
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
                                                style = NeoTextStyles.MonoSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                                                color = colors.textPrimary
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
                                        text = "EDGE",
                                        style = NeoTextStyles.MonoSmall.copy(fontSize = 9.5.sp),
                                        color = colors.textSecondary,
                                        modifier = Modifier.width(34.dp)
                                    )
                                    NeoFlatSlider(
                                        value = config.bgEdgeSoftness,
                                        onValueChange = { config = config.copy(bgEdgeSoftness = it) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${(config.bgEdgeSoftness * 100).roundToInt()}%",
                                        style = NeoTextStyles.MonoSmall.copy(fontSize = 10.sp),
                                        color = colors.textPrimary,
                                        modifier = Modifier.width(34.dp),
                                        textAlign = TextAlign.End
                                    )
                                }
                            }

                            Text(
                                text = "FORMAL SUIT & COLLAR OVERLAY",
                                style = NeoTextStyles.MonoSmall.copy(fontSize = 9.sp),
                                color = colors.textSecondary
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(FormalSuitStyle.entries, key = { it.name }) { style ->
                                    NeoChip(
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
                                    NeoChip(
                                        label = if (dragSuitMode) "DRAG: SUIT" else "DRAG: FACE",
                                        selected = dragSuitMode,
                                        onClick = { dragSuitMode = !dragSuitMode },
                                        modifier = Modifier.testTag("passport_suit_drag_toggle")
                                    )
                                    Text(
                                        text = "SIZE",
                                        style = NeoTextStyles.MonoSmall.copy(fontSize = 9.sp),
                                        color = colors.textSecondary
                                    )
                                    NeoFlatSlider(
                                        value = (config.suitScale - 0.6f) / 0.9f,
                                        onValueChange = { config = config.copy(suitScale = (0.6f + it * 0.9f).coerceIn(0.6f, 1.5f)) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        PassportStudioTab.RETOUCH -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                NeoChip(
                                    label = "B&W SIGNATURE",
                                    selected = config.bwSignatureInk,
                                    onClick = {
                                        config = config.copy(
                                            bwSignatureInk = !config.bwSignatureInk,
                                            targetKbLimit = if (!config.bwSignatureInk) 50 else config.targetKbLimit
                                        )
                                    },
                                    modifier = Modifier.testTag("passport_bw_toggle")
                                )
                                NeoChip(
                                    label = "CUT BORDER",
                                    selected = config.drawCutBorder,
                                    onClick = { config = config.copy(drawCutBorder = !config.drawCutBorder) },
                                    modifier = Modifier.testTag("passport_border_toggle")
                                )
                                NeoChip(
                                    label = "NAME+DATE",
                                    selected = config.includeNameDateStrip,
                                    onClick = { config = config.copy(includeNameDateStrip = !config.includeNameDateStrip) },
                                    modifier = Modifier.testTag("passport_namedate_toggle")
                                )
                            }

                            RetouchSliderRow("BRIGHT", (config.brightness + 0.4f) / 0.8f) {
                                config = config.copy(brightness = it * 0.8f - 0.4f)
                            }
                            RetouchSliderRow("CONTRAST", (config.contrast - 0.6f) / 0.9f) {
                                config = config.copy(contrast = 0.6f + it * 0.9f)
                            }
                            RetouchSliderRow("WARMTH", (config.warmth + 0.4f) / 0.8f) {
                                config = config.copy(warmth = it * 0.8f - 0.4f)
                            }
                            RetouchSliderRow("SHARP", config.sharpness) {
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
                                        placeholder = { Text("Name", fontSize = 12.sp) },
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
                                        placeholder = { Text("Date (DD-MM-YYYY)", fontSize = 12.sp) },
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
                            Text(
                                text = "PAPER SIZE (300 DPI)",
                                style = NeoTextStyles.MonoSmall.copy(fontSize = 9.sp),
                                color = colors.textSecondary
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(PrintPaperPreset.entries, key = { it.name }) { paper ->
                                    NeoChip(
                                        label = paper.label,
                                        selected = sheetConfig.paperPreset == paper,
                                        onClick = { sheetConfig = sheetConfig.copy(paperPreset = paper) },
                                        modifier = Modifier.testTag("passport_paper_${paper.name.lowercase()}")
                                    )
                                }
                                item {
                                    NeoChip(
                                        label = if (sheetConfig.drawCutGuides) "GUIDES ON" else "GUIDES OFF",
                                        selected = sheetConfig.drawCutGuides,
                                        onClick = { sheetConfig = sheetConfig.copy(drawCutGuides = !sheetConfig.drawCutGuides) }
                                    )
                                }
                            }

                            if (sheetConfig.paperPreset == PrintPaperPreset.CUSTOM_GRID) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("COLS: ${sheetConfig.customCols}", style = NeoTextStyles.MonoSmall, color = colors.textPrimary)
                                    NeoFlatSlider(
                                        value = (sheetConfig.customCols - 1) / 7f,
                                        onValueChange = { sheetConfig = sheetConfig.copy(customCols = (1 + it * 7f).roundToInt().coerceIn(1, 8)) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text("ROWS: ${sheetConfig.customRows}", style = NeoTextStyles.MonoSmall, color = colors.textPrimary)
                                    NeoFlatSlider(
                                        value = (sheetConfig.customRows - 1) / 9f,
                                        onValueChange = { sheetConfig = sheetConfig.copy(customRows = (1 + it * 9f).roundToInt().coerceIn(1, 10)) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            // Customer Slots + Add Customer button
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "CUSTOMERS & COPIES (${allCustomerSlots.sumOf { it.copies }} TOTAL)",
                                    style = NeoTextStyles.MonoSmall.copy(fontSize = 9.sp),
                                    color = colors.textSecondary
                                )
                                Surface(
                                    onClick = { pickGallery(forExtraCustomer = true) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = colors.accentContainer,
                                    border = BorderStroke(1.dp, colors.accent),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("passport_add_customer_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Default.PersonAdd, contentDescription = "Add another customer photo", tint = colors.onAccentContainer, modifier = Modifier.size(14.dp))
                                        Text("+ Customer", style = NeoTextStyles.MonoSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold), color = colors.onAccentContainer)
                                    }
                                }
                            }

                            if (renderedSingleBitmap != null) {
                                CustomerCopiesRow(
                                    label = config.personNameText.trim().ifEmpty { "Photo 1 (${config.preset.badge})" },
                                    copies = primaryCopies,
                                    onDecrement = { if (primaryCopies > 0) primaryCopies-- },
                                    onIncrement = { if (primaryCopies < 40) primaryCopies++ },
                                    onRemove = null
                                )
                            }

                            extraCustomers.forEachIndexed { idx, slot ->
                                CustomerCopiesRow(
                                    label = "${slot.label} (${slot.widthMm.roundToInt()}×${slot.heightMm.roundToInt()}mm)",
                                    copies = slot.copies,
                                    onDecrement = {
                                        extraCustomers = extraCustomers.mapIndexed { i, s ->
                                            if (i == idx) s.copy(copies = (s.copies - 1).coerceAtLeast(1)) else s
                                        }
                                    },
                                    onIncrement = {
                                        extraCustomers = extraCustomers.mapIndexed { i, s ->
                                            if (i == idx) s.copy(copies = (s.copies + 1).coerceAtMost(40)) else s
                                        }
                                    },
                                    onRemove = {
                                        extraCustomers = extraCustomers.filterIndexed { i, _ -> i != idx }
                                    }
                                )
                            }
                        }
                    }

                    // TARGET KB BAR (single photo tab)
                    if (activeTab != PassportStudioTab.PRINT_SHEET) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = "MAX KB",
                                style = NeoTextStyles.MonoSmall.copy(fontSize = 9.sp),
                                color = colors.textSecondary
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                items(TargetKbOptions, key = { it ?: -1 }) { kb ->
                                    NeoChip(
                                        label = if (kb == null) "AUTO" else "≤${kb}KB",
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
                    val sheetRes = renderedSheetResult
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        NeoPrimaryButton(
                            text = "Save JPG",
                            leadingIcon = Icons.Default.SaveAlt,
                            enabled = sheetRes != null,
                            onClick = {
                                val bmp = sheetRes?.bitmap ?: return@NeoPrimaryButton
                                scope.launch {
                                    val bytes = PhotoProcessingUtils.encodeJpegWithDpi(bmp, 96, 300)
                                    val saved = PhotoProcessingUtils.saveImageBytesToGallery(
                                        context = context,
                                        bytes = bytes,
                                        fileNamePrefix = "GlassFinder_PrintSheet",
                                        format = ExtenderOutputFormat.JPG
                                    )
                                    saved.onSuccess { showSnackbar("Sheet saved (300 DPI): $it") }
                                        .onFailure { showSnackbar("Save failed: ${it.localizedMessage ?: "Error"}") }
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
                            enabled = sheetRes != null,
                            onClick = {
                                val bmp = sheetRes?.bitmap ?: return@NeoSecondaryButton
                                scope.launch {
                                    val pdfBytes = PassportSheetRenderer.exportPrintSheetPdfBytes(
                                        sheetBitmap = bmp,
                                        paperWidthIn = sheetConfig.paperPreset.widthIn,
                                        paperHeightIn = sheetConfig.paperPreset.heightIn
                                    )
                                    val saved = PhotoProcessingUtils.savePdfBytesToDocuments(
                                        context = context,
                                        pdfBytes = pdfBytes,
                                        fileNamePrefix = "GlassFinder_PrintSheet"
                                    )
                                    saved.onSuccess { showSnackbar("PDF saved to Documents/GlassFinderStudio: $it") }
                                        .onFailure { showSnackbar("PDF failed: ${it.localizedMessage ?: "Error"}") }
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
                            enabled = sheetRes != null,
                            onClick = {
                                val bmp = sheetRes?.bitmap ?: return@NeoSecondaryButton
                                val res = PassportSheetRenderer.printSheetViaSystemSpooler(
                                    context = context,
                                    sheetBitmap = bmp,
                                    paperPreset = sheetConfig.paperPreset
                                )
                                res.onFailure { showSnackbar("Print error: ${it.localizedMessage ?: "Error"}") }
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
                            onClick = {
                                val bmp = sheetRes?.bitmap ?: return@NeoIconButton
                                scope.launch {
                                    val bytes = PhotoProcessingUtils.encodeJpegWithDpi(bmp, 96, 300)
                                    PhotoProcessingUtils.shareBytes(
                                        context = context,
                                        bytes = bytes,
                                        fileNamePrefix = "GlassFinder_PrintSheet",
                                        extension = "jpg",
                                        mimeType = "image/jpeg",
                                        chooserTitle = "Share 300 DPI Print Sheet"
                                    )
                                }
                            },
                            size = 44.dp,
                            iconSize = 18.dp,
                            modifier = Modifier.testTag("passport_share_sheet_button")
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NeoPrimaryButton(
                            text = liveEncodedBytesInfo?.let {
                                String.format(Locale.US, "Save (%.0f KB)", it.sizeKb)
                            } ?: "Save Photo",
                            leadingIcon = Icons.Default.SaveAlt,
                            enabled = renderedSingleBitmap != null,
                            onClick = {
                                val enc = liveEncodedBytesInfo ?: return@NeoPrimaryButton
                                scope.launch {
                                    val fmt = if (config.targetKbLimit != null) ExtenderOutputFormat.JPG else config.outputFormat
                                    val saved = PhotoProcessingUtils.saveImageBytesToGallery(
                                        context = context,
                                        bytes = enc.bytes,
                                        fileNamePrefix = "GlassFinder_${config.preset.id}",
                                        format = fmt
                                    )
                                    saved.onSuccess {
                                        showSnackbar("Saved ${enc.width}×${enc.height} (${String.format(Locale.US, "%.1f", enc.sizeKb)} KB): $it")
                                    }.onFailure {
                                        showSnackbar("Save failed: ${it.localizedMessage ?: "Error"}")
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
                            enabled = renderedSingleBitmap != null,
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
                            onClick = {
                                val enc = liveEncodedBytesInfo ?: return@NeoIconButton
                                scope.launch {
                                    val fmt = if (config.targetKbLimit != null) ExtenderOutputFormat.JPG else config.outputFormat
                                    PhotoProcessingUtils.shareBytes(
                                        context = context,
                                        bytes = enc.bytes,
                                        fileNamePrefix = "GlassFinder_${config.preset.id}",
                                        extension = fmt.extension,
                                        mimeType = fmt.mimeType,
                                        chooserTitle = "Share ID Photo"
                                    )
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
        NeoColorPickerDialog(
            initialColorArgb = config.customBgArgb,
            onDismiss = { showBgColorPicker = false },
            onApply = { argb ->
                config = config.copy(bgSwatch = PassportBgSwatch.CUSTOM, customBgArgb = argb)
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
            style = NeoTextStyles.MonoSmall.copy(fontSize = 9.sp),
            color = colors.textSecondary,
            modifier = Modifier.width(62.dp)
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
                style = NeoTextStyles.Subtitle.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Surface(
                onClick = onDecrement,
                shape = RoundedCornerShape(8.dp),
                color = colors.card,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
                    Text("-", fontWeight = FontWeight.Bold, color = colors.textPrimary)
                }
            }
            Text(
                text = "$copies",
                style = NeoTextStyles.MonoSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                modifier = Modifier.width(24.dp),
                textAlign = TextAlign.Center
            )
            Surface(
                onClick = onIncrement,
                shape = RoundedCornerShape(8.dp),
                color = colors.card,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
                    Text("+", fontWeight = FontWeight.Bold, color = colors.textPrimary)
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
                        contentDescription = "Remove customer",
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
    var dpi by remember { mutableStateOf(initialDpi) }

    NeoDialogContainer(
        onDismissRequest = onDismiss,
        title = "Custom ID Size",
        badgeText = "${dpi} DPI",
        icon = Icons.Default.Straighten
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PassportUnit.entries.forEach { u ->
                NeoChip(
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
                label = { Text("Width (${unit.label})") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = hText,
                onValueChange = { hText = it },
                label = { Text("Height (${unit.label})") },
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
                NeoChip(
                    label = "$candidate DPI",
                    selected = dpi == candidate,
                    onClick = { dpi = candidate },
                    modifier = Modifier.weight(1f)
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
