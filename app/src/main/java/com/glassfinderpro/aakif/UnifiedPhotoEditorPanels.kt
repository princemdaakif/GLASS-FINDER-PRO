package com.glassfinderpro.aakif

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.BorderOuter
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.CropRotate
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoFilter
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import kotlin.math.roundToInt

/**
 * Adaptive darkroom studio color palette that defaults to deep obsidian (`#0A0A0D` canvas,
 * `#121318` tonal trays, `0.5.dp` hairlines) on dark themes and clean neutral light grey on
 * light themes — while preserving all 10 Glass Finder accent colors.
 */
@Immutable
data class StudioPalette(
    val isDark: Boolean,
    val canvasBg: Color,
    val chromeBg: Color,
    val trayBg: Color,
    val pillBg: Color,
    val hairline: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val error: Color,
    val statusGreen: Color = Color(0xFF22C55E)
)

@Composable
fun rememberStudioPalette(): StudioPalette {
    val c = NeoTheme.colors
    return remember(c) {
        if (c.isDark) {
            StudioPalette(
                isDark = true,
                canvasBg = Color(0xFF0A0A0D),
                chromeBg = Color(0xFF0F1014),
                trayBg = Color(0xFF121318),
                pillBg = Color(0xFF1C1E26),
                hairline = Color.White.copy(alpha = 0.09f),
                textPrimary = Color(0xFFF3F4F6),
                textSecondary = Color(0xFF9CA3AF),
                accent = c.accent,
                onAccent = c.onAccent,
                accentSoft = c.accent.copy(alpha = 0.18f),
                error = c.error
            )
        } else {
            StudioPalette(
                isDark = false,
                canvasBg = Color(0xFFF1F3F6),
                chromeBg = Color(0xFFFFFFFF),
                trayBg = Color(0xFFFAFBFD),
                pillBg = Color(0xFFECEFF4),
                hairline = Color.Black.copy(alpha = 0.08f),
                textPrimary = c.textPrimary,
                textSecondary = c.textSecondary,
                accent = c.accent,
                onAccent = c.onAccent,
                accentSoft = c.accent.copy(alpha = 0.12f),
                error = c.error
            )
        }
    }
}

fun studioText(
    sizeSp: Float,
    weight: FontWeight = FontWeight.Normal,
    color: Color = Color.Unspecified,
    tabular: Boolean = false
) = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontSize = sizeSp.sp,
    fontWeight = weight,
    letterSpacing = 0.sp,
    color = color,
    fontFeatureSettings = if (tabular) "tnum" else null
)

/**
 * Minimalist sleek `2.dp` hairline slider with center-zero dot for bipolar adjustments
 * and right-aligned tabular numeric readout (`fontFeatureSettings = "tnum"`).
 */
@Composable
fun StudioHairlineSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    displayValue: String,
    onValueChange: (Float) -> Unit,
    palette: StudioPalette,
    bipolar: Boolean = false,
    modifier: Modifier = Modifier
) {
    var trackWidthPx by remember { mutableStateOf(1f) }
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestRange by rememberUpdatedState(valueRange)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = label,
            style = studioText(11.5f, FontWeight.Medium, palette.textSecondary),
            maxLines = 1,
            modifier = Modifier.width(68.dp)
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .height(34.dp)
                .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val f = (offset.x / trackWidthPx).coerceIn(0f, 1f)
                        latestOnChange(latestRange.start + f * (latestRange.endInclusive - latestRange.start))
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val f = (change.position.x / trackWidthPx).coerceIn(0f, 1f)
                        latestOnChange(latestRange.start + f * (latestRange.endInclusive - latestRange.start))
                    }
                },
            contentAlignment = Alignment.CenterStart
        ) {
            // 2.dp hairline base track
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .clip(CircleShape)
                    .background(palette.hairline)
            )
            // Active fill segment
            if (bipolar) {
                val center = 0.5f
                val startFrac = minOf(center, fraction)
                val endFrac = maxOf(center, fraction)
                Row(modifier = Modifier.fillMaxWidth()) {
                    if (startFrac > 0f) Spacer(Modifier.weight(startFrac))
                    Box(
                        modifier = Modifier
                            .weight((endFrac - startFrac).coerceAtLeast(0.001f))
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(palette.accent)
                    )
                    if (endFrac < 1f) Spacer(Modifier.weight(1f - endFrac))
                }
                // Center zero dot
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(palette.textSecondary.copy(alpha = 0.65f))
                )
            } else {
                Row(modifier = Modifier.fillMaxWidth()) {
                    if (fraction > 0f) {
                        Box(
                            modifier = Modifier
                                .weight(fraction.coerceAtLeast(0.001f))
                                .height(2.dp)
                                .clip(CircleShape)
                                .background(palette.accent)
                        )
                    }
                    if (fraction < 1f) Spacer(Modifier.weight((1f - fraction).coerceAtLeast(0.001f)))
                }
            }

            // Thumb
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (fraction > 0.01f) Spacer(Modifier.weight(fraction))
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(palette.textPrimary)
                        .border(2.dp, palette.accent, CircleShape)
                )
                if (fraction < 0.99f) Spacer(Modifier.weight((1f - fraction).coerceAtLeast(0.01f)))
            }
        }

        Text(
            text = displayValue,
            style = studioText(11.5f, FontWeight.SemiBold, palette.textPrimary, tabular = true),
            maxLines = 1,
            modifier = Modifier.width(42.dp)
        )
    }
}

/**
 * Minimalist icon-over-label tab button inside contextual tool trays (zero heavy card borders).
 */
@Composable
fun StudioToolTabItem(
    icon: ImageVector,
    label: String,
    selected: Boolean = false,
    palette: StudioPalette,
    badge: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .defaultMinSize(minWidth = 58.dp, minHeight = 52.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) palette.accentSoft else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) palette.accent else palette.textPrimary.copy(alpha = 0.86f),
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = if (badge != null) "$label" else label,
            style = studioText(
                10.5f,
                if (selected) FontWeight.SemiBold else FontWeight.Medium,
                if (selected) palette.accent else palette.textSecondary
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Compact pill chip used for ratios, presets, and secondary options.
 */
@Composable
fun StudioPillOption(
    label: String,
    selected: Boolean = false,
    palette: StudioPalette,
    icon: ImageVector? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) palette.accentSoft else palette.pillBg,
        border = if (selected) BorderStroke(1.dp, palette.accent.copy(alpha = 0.7f)) else null,
        modifier = modifier.defaultMinSize(minHeight = 36.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) palette.accent else palette.textPrimary,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = label,
                style = studioText(
                    11.5f,
                    if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    if (selected) palette.accent else palette.textPrimary
                ),
                maxLines = 1
            )
        }
    }
}

/**
 * `40.dp` hairline-bordered Contextual Confirm Strip sitting right above the tool tray.
 */
@Composable
fun SubToolConfirmBar(
    title: String,
    palette: StudioPalette,
    isBusy: Boolean = false,
    onCancel: () -> Unit,
    onApply: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(palette.hairline)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .background(palette.trayBg)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onCancel,
                enabled = !isBusy,
                modifier = Modifier.testTag("subtool_cancel_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Discard $title",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(19.dp)
                )
            }
            Text(
                text = title,
                style = studioText(13f, FontWeight.Medium, palette.textPrimary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            IconButton(
                onClick = onApply,
                enabled = !isBusy,
                modifier = Modifier.testTag("subtool_apply_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Commit $title",
                    tint = if (isBusy) palette.textSecondary else palette.accent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * Persistent `64.dp` PicsArt-style 10-category Bottom Icon Rail.
 * Zero heavy card borders — crisp `22.dp` icon over `10.5.sp` 1-word label + accent pill dot.
 */
@Composable
fun StudioBottomIconRail(
    selected: EditorCategory,
    palette: StudioPalette,
    onSelect: (EditorCategory) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.chromeBg)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(palette.hairline)
        )
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
            contentPadding = PaddingValues(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            items(EditorCategory.entries, key = { it.name }) { category ->
                val isSelected = category == selected
                val icon = when (category) {
                    EditorCategory.AI -> Icons.Default.AutoAwesome
                    EditorCategory.ID -> Icons.Default.Badge
                    EditorCategory.CROP -> Icons.Default.Crop
                    EditorCategory.ADJUST -> Icons.Default.Tune
                    EditorCategory.FILTERS -> Icons.Default.PhotoFilter
                    EditorCategory.RETOUCH -> Icons.Default.FaceRetouchingNatural
                    EditorCategory.BG -> Icons.Default.Wallpaper
                    EditorCategory.TEXT -> Icons.Default.TextFields
                    EditorCategory.DRAW -> Icons.Default.Brush
                    EditorCategory.FRAMES -> Icons.Default.BorderOuter
                }
                Column(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 54.dp, minHeight = 56.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelect(category) }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("studio_rail_${category.name.lowercase()}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = category.label,
                        tint = if (isSelected) palette.accent else palette.textPrimary.copy(alpha = 0.78f),
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = category.label,
                        style = studioText(
                            10.5f,
                            if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            if (isSelected) palette.accent else palette.textSecondary
                        ),
                        maxLines = 1
                    )
                    Spacer(Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .width(18.dp)
                            .height(2.5.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) palette.accent else Color.Transparent)
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 1. AI TRAY (Extend, Magic Eraser, Cutout, Bokeh, Upscale, Auto, GFPGAN, DDColor)
// ---------------------------------------------------------------------------------------------
@Composable
fun StudioAiTray(
    palette: StudioPalette,
    aiMode: AiSubMode,
    registryState: ModelRegistryState,
    extenderFillMode: ExtenderFillMode,
    extenderRatio: ExtenderAspectPreset,
    extenderRoom: Float,
    eraserFillMode: EraserFillMode,
    eraserRadiusNorm: Float,
    eraserStrokeCount: Int,
    bokehStrength: Float,
    onSelectAiMode: (AiSubMode) -> Unit,
    onExtenderFillModeChange: (ExtenderFillMode) -> Unit,
    onExtenderRatioChange: (ExtenderAspectPreset) -> Unit,
    onExtenderRoomChange: (Float) -> Unit,
    onRunExtend: () -> Unit,
    onEraserModeChange: (EraserFillMode) -> Unit,
    onEraserRadiusChange: (Float) -> Unit,
    onEraserUndo: () -> Unit,
    onEraserClear: () -> Unit,
    onRunErase: () -> Unit,
    onRunCutout: (BlurSubjectMode) -> Unit,
    onBokehStrengthChange: (Float) -> Unit,
    onRunBokeh: () -> Unit,
    onRunUpscale: (UpscaleFactor) -> Unit,
    onRunAutoEnhance: () -> Unit,
    onOpenModelsFolder: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            items(AiSubMode.entries, key = { it.name }) { mode ->
                val icon = when (mode) {
                    AiSubMode.EXTEND -> Icons.Default.OpenInFull
                    AiSubMode.ERASER -> Icons.Default.AutoFixHigh
                    AiSubMode.REMOVE_BG -> Icons.Default.ContentCut
                    AiSubMode.BOKEH -> Icons.Default.BlurOn
                    AiSubMode.UPSCALE -> Icons.Default.HighQuality
                    AiSubMode.AUTO_ENHANCE -> Icons.Default.AutoAwesome
                    AiSubMode.FACE_RESTORE -> Icons.Default.FaceRetouchingNatural
                    AiSubMode.COLORIZE -> Icons.Default.Palette
                }
                StudioToolTabItem(
                    icon = icon,
                    label = mode.label,
                    selected = mode == aiMode,
                    palette = palette,
                    onClick = { onSelectAiMode(mode) }
                )
            }
        }

        when (aiMode) {
            AiSubMode.EXTEND -> {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ExtenderFillMode.entries, key = { it.name }) { fm ->
                        StudioPillOption(
                            label = fm.label,
                            selected = fm == extenderFillMode,
                            palette = palette,
                            onClick = { onExtenderFillModeChange(fm) }
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val ratios = listOf(
                        ExtenderAspectPreset.RATIO_16_9,
                        ExtenderAspectPreset.RATIO_9_16,
                        ExtenderAspectPreset.RATIO_1_1,
                        ExtenderAspectPreset.RATIO_4_5,
                        ExtenderAspectPreset.RATIO_3_4,
                        ExtenderAspectPreset.RATIO_4_3,
                        ExtenderAspectPreset.RATIO_21_9
                    )
                    items(ratios, key = { it.name }) { r ->
                        StudioPillOption(
                            label = r.label,
                            selected = r == extenderRatio,
                            palette = palette,
                            onClick = { onExtenderRatioChange(r) }
                        )
                    }
                    item {
                        StudioPillOption(
                            label = "Apply Extend",
                            selected = true,
                            palette = palette,
                            icon = Icons.Default.Check,
                            onClick = onRunExtend
                        )
                    }
                }
                StudioHairlineSlider(
                    label = "Room",
                    value = extenderRoom,
                    valueRange = 0f..1f,
                    displayValue = "${(extenderRoom * 100).roundToInt()}%",
                    onValueChange = onExtenderRoomChange,
                    palette = palette
                )
            }

            AiSubMode.ERASER -> {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(EraserFillMode.entries, key = { it.name }) { m ->
                        StudioPillOption(
                            label = m.label,
                            selected = m == eraserFillMode,
                            palette = palette,
                            onClick = { onEraserModeChange(m) }
                        )
                    }
                    if (eraserStrokeCount > 0) {
                        item { StudioPillOption("Undo", palette = palette, onClick = onEraserUndo) }
                        item { StudioPillOption("Clear", palette = palette, onClick = onEraserClear) }
                        item {
                            StudioPillOption(
                                label = "Erase ($eraserStrokeCount)",
                                selected = true,
                                palette = palette,
                                icon = Icons.Default.AutoFixHigh,
                                onClick = onRunErase
                            )
                        }
                    }
                }
                StudioHairlineSlider(
                    label = "Brush",
                    value = eraserRadiusNorm,
                    valueRange = 0.018f..0.095f,
                    displayValue = "${(eraserRadiusNorm * 1000).roundToInt()}",
                    onValueChange = onEraserRadiusChange,
                    palette = palette
                )
            }

            AiSubMode.REMOVE_BG -> {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { StudioPillOption("ML Kit Portrait", palette = palette, onClick = { onRunCutout(BlurSubjectMode.PERSON) }) }
                    item { StudioPillOption("MODNet Hair", palette = palette, onClick = { onRunCutout(BlurSubjectMode.HD_HAIR) }) }
                    item { StudioPillOption("U²-Netp Object", palette = palette, onClick = { onRunCutout(BlurSubjectMode.PRODUCT) }) }
                    item { StudioPillOption("AI Models", palette = palette, icon = Icons.Default.FolderOpen, onClick = onOpenModelsFolder) }
                }
            }

            AiSubMode.BOKEH -> {
                StudioHairlineSlider(
                    label = "Aperture",
                    value = bokehStrength,
                    valueRange = 0.1f..1f,
                    displayValue = "f/${(1.4f + (1f - bokehStrength) * 6.6f).let { String.format("%.1f", it) }}",
                    onValueChange = onBokehStrengthChange,
                    palette = palette
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StudioPillOption("Apply Lens Bokeh", selected = true, palette = palette, icon = Icons.Default.BlurOn, onClick = onRunBokeh)
                    StudioPillOption("Depth Model", palette = palette, icon = Icons.Default.FolderOpen, onClick = onOpenModelsFolder)
                }
            }

            AiSubMode.UPSCALE -> {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { StudioPillOption("Upscale 2×", selected = true, palette = palette, icon = Icons.Default.HighQuality, onClick = { onRunUpscale(UpscaleFactor.X2) }) }
                    item { StudioPillOption("Upscale 4×", palette = palette, icon = Icons.Default.HighQuality, onClick = { onRunUpscale(UpscaleFactor.X4) }) }
                    item {
                        val ready = registryState.isReady(OfflineModelId.REALESR_X4V3)
                        StudioPillOption(
                            label = if (ready) "Real-ESRGAN Ready" else "Get Real-ESRGAN",
                            palette = palette,
                            icon = Icons.Default.FolderOpen,
                            onClick = onOpenModelsFolder
                        )
                    }
                }
            }

            AiSubMode.AUTO_ENHANCE -> {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StudioPillOption("Auto Enhance", selected = true, palette = palette, icon = Icons.Default.AutoAwesome, onClick = onRunAutoEnhance)
                }
            }

            AiSubMode.FACE_RESTORE -> {
                val ready = registryState.isReady(OfflineModelId.GFPGAN_V1_4_INT8)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StudioPillOption(
                        label = if (ready) "GFPGAN Ready • Open Models" else "Download GFPGAN v1.4",
                        selected = ready,
                        palette = palette,
                        icon = Icons.Default.FolderOpen,
                        onClick = onOpenModelsFolder
                    )
                }
            }

            AiSubMode.COLORIZE -> {
                val ready = registryState.isReady(OfflineModelId.DDCOLOR_TINY_INT8)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StudioPillOption(
                        label = if (ready) "DDColor Ready • Open Models" else "Download DDColor B&W",
                        selected = ready,
                        palette = palette,
                        icon = Icons.Default.FolderOpen,
                        onClick = onOpenModelsFolder
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 2. ID & PASSPORT TRAY (Inline Passport/Stamp/Visa/Auto-Align/Suit/Signature/Print Sheet)
// ---------------------------------------------------------------------------------------------
@Composable
fun StudioIdTray(
    palette: StudioPalette,
    selectedPresetId: String?,
    showOvalGuide: Boolean,
    signatureMode: Boolean,
    nameStamp: String,
    dateStamp: String,
    selectedPaper: PrintPaperPreset,
    copiesPerSheet: Int,
    onApplyPreset: (PassportPreset) -> Unit,
    onAutoAlignFace: () -> Unit,
    onToggleOvalGuide: () -> Unit,
    onAddSuit: (FormalSuitStyle) -> Unit,
    onToggleSignatureScan: () -> Unit,
    onEditNameDateClick: () -> Unit,
    onSelectPaper: (PrintPaperPreset) -> Unit,
    onCopiesChange: (Int) -> Unit,
    onSavePrintSheetJpg: () -> Unit,
    onExportPrintSheetPdf: () -> Unit,
    onPrintViaSpooler: () -> Unit
) {
    var subTab by remember { mutableStateOf("size") }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            item { StudioToolTabItem(Icons.Default.Badge, "Sizes", subTab == "size", palette, onClick = { subTab = "size" }) }
            item { StudioToolTabItem(Icons.Default.CenterFocusStrong, "Align", false, palette, onClick = onAutoAlignFace) }
            item { StudioToolTabItem(Icons.Default.Layers, "Suit", subTab == "suit", palette, onClick = { subTab = "suit" }) }
            item { StudioToolTabItem(Icons.Default.TextFields, "DOP", subTab == "dop", palette, onClick = { subTab = "dop" }) }
            item { StudioToolTabItem(Icons.Default.AutoFixHigh, "Sign B&W", signatureMode, palette, onClick = onToggleSignatureScan) }
            item { StudioToolTabItem(Icons.Default.Print, "Print", subTab == "print", palette, onClick = { subTab = "print" }) }
        }

        when (subTab) {
            "size" -> {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        StudioPillOption(
                            label = if (showOvalGuide) "Oval Guide ON" else "Oval Guide",
                            selected = showOvalGuide,
                            palette = palette,
                            onClick = onToggleOvalGuide
                        )
                    }
                    items(PassportPresetsCatalog.presets, key = { it.id }) { preset ->
                        StudioPillOption(
                            label = "${preset.name} · ${preset.badge}",
                            selected = preset.id == selectedPresetId,
                            palette = palette,
                            onClick = { onApplyPreset(preset) }
                        )
                    }
                }
            }
            "suit" -> {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(FormalSuitStyle.entries.filter { it != FormalSuitStyle.NONE }, key = { it.name }) { s ->
                        StudioPillOption(label = s.label, palette = palette, onClick = { onAddSuit(s) })
                    }
                }
            }
            "dop" -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    StudioPillOption(
                        label = if (nameStamp.isBlank() && dateStamp.isBlank()) "Add Name & Date Strip" else "Edit: ${nameStamp.ifBlank { dateStamp }}",
                        selected = nameStamp.isNotBlank() || dateStamp.isNotBlank(),
                        palette = palette,
                        onClick = onEditNameDateClick
                    )
                }
            }
            "print" -> {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(PrintPaperPreset.entries, key = { it.name }) { paper ->
                        StudioPillOption(
                            label = paper.label,
                            selected = paper == selectedPaper,
                            palette = palette,
                            onClick = { onSelectPaper(paper) }
                        )
                    }
                }
                StudioHairlineSlider(
                    label = "Copies",
                    value = copiesPerSheet.toFloat(),
                    valueRange = 1f..32f,
                    displayValue = "$copiesPerSheet×",
                    onValueChange = { onCopiesChange(it.roundToInt().coerceIn(1, 32)) },
                    palette = palette
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { StudioPillOption("Save Sheet JPG", selected = true, palette = palette, icon = Icons.Default.GridView, onClick = onSavePrintSheetJpg) }
                    item { StudioPillOption("Export PDF", palette = palette, icon = Icons.Default.PictureAsPdf, onClick = onExportPrintSheetPdf) }
                    item { StudioPillOption("Print Now", palette = palette, icon = Icons.Default.Print, onClick = onPrintViaSpooler) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 3. CROP TRAY
// ---------------------------------------------------------------------------------------------
@Composable
fun StudioCropTray(
    palette: StudioPalette,
    crop: CropFitParams,
    onUpdateCrop: (CropFitParams) -> Unit,
    onPickFitColor: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item { StudioPillOption("Rotate 90°", palette = palette, icon = Icons.Default.RotateRight, onClick = { onUpdateCrop(crop.copy(rotation90Steps = (crop.rotation90Steps + 1) % 4)) }) }
            item { StudioPillOption("Flip H", selected = crop.flipH, palette = palette, icon = Icons.Default.Flip, onClick = { onUpdateCrop(crop.copy(flipH = !crop.flipH)) }) }
            item { StudioPillOption("Flip V", selected = crop.flipV, palette = palette, icon = Icons.Default.CropRotate, onClick = { onUpdateCrop(crop.copy(flipV = !crop.flipV)) }) }
            items(CropAspectRatio.entries, key = { it.name }) { ratio ->
                StudioPillOption(ratio.label, selected = crop.aspectRatio == ratio, palette = palette, onClick = { onUpdateCrop(crop.copy(aspectRatio = ratio)) })
            }
        }
        StudioHairlineSlider(
            label = "Tilt",
            value = crop.straightenDeg,
            valueRange = -45f..45f,
            displayValue = "${crop.straightenDeg.roundToInt()}°",
            onValueChange = { onUpdateCrop(crop.copy(straightenDeg = it)) },
            palette = palette,
            bipolar = true
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(SquareFitMode.entries, key = { it.name }) { mode ->
                StudioPillOption("Fit: ${mode.label}", selected = crop.squareFitMode == mode, palette = palette, onClick = { onUpdateCrop(crop.copy(squareFitMode = mode)) })
            }
            if (crop.squareFitMode == SquareFitMode.COLOR || crop.squareFitMode == SquareFitMode.GRADIENT) {
                item { StudioPillOption("Fit Color", palette = palette, icon = Icons.Default.Palette, onClick = onPickFitColor) }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 4. ADJUST TRAY (Live 60fps ColorMatrix + Auto Fix + Hairline Bipolar Slider)
// ---------------------------------------------------------------------------------------------
@Composable
fun StudioAdjustTray(
    palette: StudioPalette,
    params: AdjustParams,
    activeControl: AdjustControl,
    onSelectControl: (AdjustControl) -> Unit,
    onChangeParams: (AdjustParams) -> Unit,
    onAutoFix: () -> Unit,
    onReset: () -> Unit
) {
    val currentVal = when (activeControl) {
        AdjustControl.BRIGHTNESS -> params.brightness
        AdjustControl.CONTRAST -> params.contrast
        AdjustControl.EXPOSURE -> params.exposure
        AdjustControl.HIGHLIGHTS -> params.highlights
        AdjustControl.SHADOWS -> params.shadows
        AdjustControl.SATURATION -> params.saturation
        AdjustControl.VIBRANCE -> params.vibrance
        AdjustControl.WARMTH -> params.warmth
        AdjustControl.TINT -> params.tint
        AdjustControl.CLARITY -> params.clarity
        AdjustControl.SHARPNESS -> params.sharpness
        AdjustControl.VIGNETTE -> params.vignette
        AdjustControl.FADE -> params.fade
        AdjustControl.GRAIN -> params.grain
        AdjustControl.BALANCE_R -> params.colorBalanceR
        AdjustControl.BALANCE_G -> params.colorBalanceG
        AdjustControl.BALANCE_B -> params.colorBalanceB
    }
    val display = (if (currentVal > 0f && activeControl.min < 0f) "+" else "") + "${(currentVal * 100).roundToInt()}"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        StudioHairlineSlider(
            label = activeControl.label,
            value = currentVal,
            valueRange = activeControl.min..activeControl.max,
            displayValue = display,
            onValueChange = { v ->
                val updated = when (activeControl) {
                    AdjustControl.BRIGHTNESS -> params.copy(brightness = v)
                    AdjustControl.CONTRAST -> params.copy(contrast = v)
                    AdjustControl.EXPOSURE -> params.copy(exposure = v)
                    AdjustControl.HIGHLIGHTS -> params.copy(highlights = v)
                    AdjustControl.SHADOWS -> params.copy(shadows = v)
                    AdjustControl.SATURATION -> params.copy(saturation = v)
                    AdjustControl.VIBRANCE -> params.copy(vibrance = v)
                    AdjustControl.WARMTH -> params.copy(warmth = v)
                    AdjustControl.TINT -> params.copy(tint = v)
                    AdjustControl.CLARITY -> params.copy(clarity = v)
                    AdjustControl.SHARPNESS -> params.copy(sharpness = v)
                    AdjustControl.VIGNETTE -> params.copy(vignette = v)
                    AdjustControl.FADE -> params.copy(fade = v)
                    AdjustControl.GRAIN -> params.copy(grain = v)
                    AdjustControl.BALANCE_R -> params.copy(colorBalanceR = v)
                    AdjustControl.BALANCE_G -> params.copy(colorBalanceG = v)
                    AdjustControl.BALANCE_B -> params.copy(colorBalanceB = v)
                }
                onChangeParams(updated)
            },
            palette = palette,
            bipolar = activeControl.min < 0f,
            modifier = Modifier.testTag("adjust_slider_${activeControl.name.lowercase()}")
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item { StudioPillOption("Auto Fix", palette = palette, icon = Icons.Default.AutoFixHigh, onClick = onAutoFix) }
            items(AdjustControl.entries, key = { it.name }) { ctrl ->
                StudioPillOption(
                    label = ctrl.label,
                    selected = ctrl == activeControl,
                    palette = palette,
                    onClick = { onSelectControl(ctrl) }
                )
            }
            item { StudioPillOption("Reset", palette = palette, onClick = onReset) }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 5. FILTERS TRAY (`48.dp × 56.dp` actual mini photo preview thumbnails, rounded `8.dp`)
// ---------------------------------------------------------------------------------------------
@Composable
fun StudioFiltersTray(
    palette: StudioPalette,
    previewThumb: Bitmap?,
    selectedFilter: FilterPreset,
    onSelectFilter: (FilterPreset) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(FilterPreset.entries, key = { it.name }) { preset ->
            val isSelected = preset == selectedFilter
            val matrix = remember(preset) {
                val cm = PhotoProcessingUtils.buildAdjustColorMatrix(AdjustParams.IDENTITY, preset)
                ColorMatrix(cm.array)
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onSelectFilter(preset) }
                    .padding(2.dp)
                    .testTag("filter_preset_${preset.name.lowercase()}")
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 48.dp, height = 56.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.pillBg)
                        .border(
                            width = if (isSelected) 2.dp else 0.5.dp,
                            color = if (isSelected) palette.accent else palette.hairline,
                            shape = RoundedCornerShape(8.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (previewThumb != null && !previewThumb.isRecycled) {
                        Image(
                            bitmap = previewThumb.asImageBitmap(),
                            contentDescription = preset.label,
                            contentScale = ContentScale.Crop,
                            colorFilter = ColorFilter.colorMatrix(matrix),
                            modifier = Modifier.size(width = 48.dp, height = 56.dp)
                        )
                    } else {
                        Icon(Icons.Default.FilterVintage, contentDescription = preset.label, tint = palette.textSecondary)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = preset.label,
                    style = studioText(
                        10.5f,
                        if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        if (isSelected) palette.accent else palette.textSecondary
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 6. RETOUCH TRAY
// ---------------------------------------------------------------------------------------------
@Composable
fun StudioRetouchTray(
    palette: StudioPalette,
    mode: RetouchBrushMode,
    smoothStrength: Float,
    brushRadiusNorm: Float,
    onSelectMode: (RetouchBrushMode) -> Unit,
    onSmoothChange: (Float) -> Unit,
    onRadiusChange: (Float) -> Unit,
    onApplyFullSmooth: () -> Unit,
    onToneEven: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(RetouchBrushMode.entries, key = { it.name }) { m ->
                StudioPillOption(m.label, selected = m == mode, palette = palette, onClick = { onSelectMode(m) })
            }
            item { StudioPillOption("Tone Even", palette = palette, onClick = onToneEven) }
        }
        if (mode == RetouchBrushMode.SKIN_SMOOTH) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(modifier = Modifier.weight(1f)) {
                    StudioHairlineSlider(
                        label = "Smooth",
                        value = smoothStrength,
                        valueRange = 0f..1f,
                        displayValue = "${(smoothStrength * 100).roundToInt()}%",
                        onValueChange = onSmoothChange,
                        palette = palette
                    )
                }
                StudioPillOption("Apply", selected = true, palette = palette, onClick = onApplyFullSmooth)
            }
        } else {
            StudioHairlineSlider(
                label = "Brush",
                value = brushRadiusNorm,
                valueRange = 0.02f..0.10f,
                displayValue = "${(brushRadiusNorm * 1000).roundToInt()}",
                onValueChange = onRadiusChange,
                palette = palette
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 7. BG TRAY (Original, Transparent, Solid presets, Gradient, Blur, Custom RGB cancel-safe)
// ---------------------------------------------------------------------------------------------
@Composable
fun StudioBgTray(
    palette: StudioPalette,
    bgConfig: BackgroundLayerConfig,
    onUpdateBg: (BackgroundLayerConfig) -> Unit,
    onOpenCustomBgColor: () -> Unit,
    onApplyBgSwap: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(BackgroundMode.entries, key = { it.name }) { mode ->
                StudioPillOption(
                    label = mode.label,
                    selected = bgConfig.mode == mode,
                    palette = palette,
                    onClick = { onUpdateBg(bgConfig.copy(mode = mode)) }
                )
            }
            item {
                StudioPillOption(
                    label = "Apply BG",
                    selected = true,
                    palette = palette,
                    icon = Icons.Default.AutoAwesome,
                    onClick = onApplyBgSwap
                )
            }
        }
        if (bgConfig.mode == BackgroundMode.SOLID || bgConfig.mode == BackgroundMode.GRADIENT) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                items(EditorColorSwatches.backgroundPresets, key = { it.first }) { (name, argb) ->
                    val selected = bgConfig.solidArgb == argb
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .border(
                                if (selected) 2.5.dp else 1.dp,
                                if (selected) palette.accent else palette.hairline,
                                CircleShape
                            )
                            .clickable { onUpdateBg(bgConfig.copy(solidArgb = argb)) }
                            .testTag("editor_bg_swatch_${name.lowercase().replace(' ', '_')}")
                    )
                }
                item {
                    StudioPillOption(
                        label = "Custom",
                        palette = palette,
                        icon = Icons.Default.Palette,
                        onClick = onOpenCustomBgColor,
                        modifier = Modifier.testTag("editor_bg_custom_color")
                    )
                }
            }
        } else if (bgConfig.mode == BackgroundMode.BLUR) {
            StudioHairlineSlider(
                label = "Blur",
                value = bgConfig.blurStrength,
                valueRange = 0.1f..1f,
                displayValue = "${(bgConfig.blurStrength * 100).roundToInt()}%",
                onValueChange = { onUpdateBg(bgConfig.copy(blurStrength = it)) },
                palette = palette
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 8. TEXT TRAY
// ---------------------------------------------------------------------------------------------
@Composable
fun StudioTextTray(
    palette: StudioPalette,
    layerCount: Int,
    onAddText: () -> Unit,
    onAddWatermark: () -> Unit,
    onAddDateStamp: () -> Unit,
    onClearTextLayers: () -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item { StudioPillOption("Add Text", selected = true, palette = palette, icon = Icons.Default.TextFields, onClick = onAddText) }
        item { StudioPillOption("Watermark", palette = palette, icon = Icons.Default.Badge, onClick = onAddWatermark) }
        item { StudioPillOption("Date Stamp", palette = palette, icon = Icons.Default.Add, onClick = onAddDateStamp) }
        if (layerCount > 0) {
            item { StudioPillOption("Clear ($layerCount)", palette = palette, onClick = onClearTextLayers) }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 9. DRAW TRAY
// ---------------------------------------------------------------------------------------------
@Composable
fun StudioDrawTray(
    palette: StudioPalette,
    drawBrush: DrawBrushType,
    drawColorArgb: Int,
    drawWidthNorm: Float,
    strokeCount: Int,
    onSelectBrush: (DrawBrushType) -> Unit,
    onSelectDrawColor: (Int) -> Unit,
    onOpenCustomDrawColor: () -> Unit,
    onDrawWidthChange: (Float) -> Unit,
    onUndoStroke: () -> Unit,
    onClearStrokes: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(DrawBrushType.entries, key = { it.name }) { b ->
                StudioPillOption(b.label, selected = b == drawBrush, palette = palette, onClick = { onSelectBrush(b) })
            }
            if (strokeCount > 0) {
                item { StudioPillOption("Undo", palette = palette, onClick = onUndoStroke) }
                item { StudioPillOption("Clear", palette = palette, onClick = onClearStrokes) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                items(EditorColorSwatches.drawAndTextPresets, key = { it }) { sw ->
                    val sel = sw == drawColorArgb
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(sw))
                            .border(if (sel) 2.5.dp else 1.dp, if (sel) palette.accent else palette.hairline, CircleShape)
                            .clickable { onSelectDrawColor(sw) }
                    )
                }
                item {
                    StudioPillOption("Custom", palette = palette, icon = Icons.Default.Palette, onClick = onOpenCustomDrawColor)
                }
            }
        }
        StudioHairlineSlider(
            label = "Size",
            value = drawWidthNorm,
            valueRange = 0.004f..0.045f,
            displayValue = "${(drawWidthNorm * 1000).roundToInt()}",
            onValueChange = onDrawWidthChange,
            palette = palette
        )
    }
}

// ---------------------------------------------------------------------------------------------
// 10. FRAMES TRAY (Borders, Rounded, Polaroid, PIP, Collage, Stickers)
// ---------------------------------------------------------------------------------------------
@Composable
fun StudioFramesTray(
    palette: StudioPalette,
    borderConfig: BorderFrameConfig,
    onUpdateBorder: (BorderFrameConfig) -> Unit,
    onOpenCustomBorderColor: () -> Unit,
    onAddPip: () -> Unit,
    onOpenCollage: () -> Unit,
    onOpenStickers: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(BorderStyle.entries, key = { it.name }) { style ->
                StudioPillOption(style.label, selected = borderConfig.style == style, palette = palette, onClick = { onUpdateBorder(borderConfig.copy(style = style)) })
            }
            item { StudioPillOption("Color", palette = palette, icon = Icons.Default.Palette, onClick = onOpenCustomBorderColor) }
            item { StudioPillOption("Add PIP", palette = palette, icon = Icons.Default.Add, onClick = onAddPip) }
            item { StudioPillOption("Collage", palette = palette, icon = Icons.Default.GridView, onClick = onOpenCollage) }
            item { StudioPillOption("Stickers", palette = palette, icon = Icons.Default.AutoAwesome, onClick = onOpenStickers) }
        }
        if (borderConfig.style != BorderStyle.NONE) {
            StudioHairlineSlider(
                label = "Width",
                value = borderConfig.widthPx.toFloat(),
                valueRange = 2f..96f,
                displayValue = "${borderConfig.widthPx}px",
                onValueChange = { onUpdateBorder(borderConfig.copy(widthPx = it.roundToInt())) },
                palette = palette
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// CANCEL-SAFE RGB COLOR PICKER (`DraftColorPickerDialog`, initialized strictly to ACTIVE color!)
// ---------------------------------------------------------------------------------------------
@Composable
fun DraftColorPickerDialog(
    title: String,
    initialArgb: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val palette = rememberStudioPalette()
    var r by remember(initialArgb) { mutableFloatStateOf(AndroidColor.red(initialArgb).toFloat()) }
    var g by remember(initialArgb) { mutableFloatStateOf(AndroidColor.green(initialArgb).toFloat()) }
    var b by remember(initialArgb) { mutableFloatStateOf(AndroidColor.blue(initialArgb).toFloat()) }
    val previewColor = Color(
        red = (r / 255f).coerceIn(0f, 1f),
        green = (g / 255f).coerceIn(0f, 1f),
        blue = (b / 255f).coerceIn(0f, 1f)
    )
    val hex = remember(r, g, b) {
        String.format("#%02X%02X%02X", r.roundToInt(), g.roundToInt(), b.roundToInt())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.trayBg,
        title = { Text(title, style = studioText(17f, FontWeight.SemiBold, palette.textPrimary)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(previewColor)
                            .border(1.dp, palette.hairline, RoundedCornerShape(12.dp))
                    )
                    Text(hex, style = studioText(15f, FontWeight.SemiBold, palette.textPrimary, tabular = true))
                }
                StudioHairlineSlider("Red", r, 0f..255f, "${r.roundToInt()}", { r = it }, palette)
                StudioHairlineSlider("Green", g, 0f..255f, "${g.roundToInt()}", { g = it }, palette)
                StudioHairlineSlider("Blue", b, 0f..255f, "${b.roundToInt()}", { b = it }, palette)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("color_picker_cancel")) {
                Text("Cancel", style = studioText(13f, FontWeight.Medium, palette.textSecondary))
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(previewColor.toArgb()) }, modifier = Modifier.testTag("color_picker_apply")) {
                Text("Apply", style = studioText(13f, FontWeight.SemiBold, palette.accent))
            }
        }
    )
}

@Composable
fun AddTextLayerDialog(
    isWatermark: Boolean,
    initialText: String = "",
    onDismiss: () -> Unit,
    onAdd: (text: String, colorArgb: Int, bgArgb: Int?, isBold: Boolean) -> Unit
) {
    val palette = rememberStudioPalette()
    var text by remember { mutableStateOf(initialText.ifBlank { if (isWatermark) "Glass Finder Studio" else "" }) }
    var chosenColor by remember { mutableStateOf(AndroidColor.WHITE) }
    var usePillBg by remember { mutableStateOf(isWatermark) }
    var isBold by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.trayBg,
        title = {
            Text(
                if (isWatermark) "Add Watermark" else "Add Text",
                style = studioText(17f, FontWeight.SemiBold, palette.textPrimary)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text("Text", style = studioText(12f)) },
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(EditorColorSwatches.drawAndTextPresets, key = { it }) { argb ->
                        val selected = argb == chosenColor
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(
                                    if (selected) 2.5.dp else 1.dp,
                                    if (selected) palette.accent else palette.hairline,
                                    CircleShape
                                )
                                .clickable { chosenColor = argb }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioPillOption("Bold", selected = isBold, palette = palette, onClick = { isBold = !isBold })
                    StudioPillOption("Pill BG", selected = usePillBg, palette = palette, onClick = { usePillBg = !usePillBg })
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", style = studioText(13f, FontWeight.Medium, palette.textSecondary))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val trimmed = text.trim()
                if (trimmed.isNotEmpty()) {
                    onAdd(trimmed, chosenColor, if (usePillBg) AndroidColor.argb(175, 10, 10, 13) else null, isBold)
                }
            }) {
                Text("Add", style = studioText(13f, FontWeight.SemiBold, palette.accent))
            }
        }
    )
}

@Composable
fun StickerPickerDialog(
    onDismiss: () -> Unit,
    onPick: (StickerGlyph) -> Unit
) {
    val palette = rememberStudioPalette()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.trayBg,
        title = { Text("Stickers", style = studioText(17f, FontWeight.SemiBold, palette.textPrimary)) },
        text = {
            LazyColumn(
                modifier = Modifier.height(260.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(StickerGlyph.entries, key = { it.name }) { sticker ->
                    Surface(
                        onClick = { onPick(sticker) },
                        shape = RoundedCornerShape(10.dp),
                        color = palette.pillBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(shape = CircleShape, color = Color(sticker.accentArgb)) {
                                Text(
                                    sticker.badgeText,
                                    style = studioText(11f, FontWeight.Bold, Color.White),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Text(sticker.label, style = studioText(13.5f, FontWeight.Medium, palette.textPrimary))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", style = studioText(13f, FontWeight.Medium, palette.textSecondary))
            }
        }
    )
}
