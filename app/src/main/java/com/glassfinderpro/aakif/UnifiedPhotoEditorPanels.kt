package com.glassfinderpro.aakif

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.BorderOuter
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.CropRotate
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoFilter
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import kotlin.math.roundToInt

private fun editorText(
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
 * Persistent 8-category PicsArt-style bottom navigation dock.
 */
@Composable
fun EditorCategoryDock(
    selected: EditorCategory,
    onSelect: (EditorCategory) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.card,
        border = BorderStroke(1.dp, colors.divider)
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(EditorCategory.entries, key = { it.name }) { category ->
                val isSelected = category == selected
                val icon = when (category) {
                    EditorCategory.AI_TOOLS -> Icons.Default.AutoAwesome
                    EditorCategory.ID_SHOP -> Icons.Default.Badge
                    EditorCategory.CROP_FIT -> Icons.Default.Crop
                    EditorCategory.ADJUST -> Icons.Default.Tune
                    EditorCategory.FILTERS -> Icons.Default.PhotoFilter
                    EditorCategory.RETOUCH -> Icons.Default.FaceRetouchingNatural
                    EditorCategory.TEXT_DRAW -> Icons.Default.TextFields
                    EditorCategory.LAYERS_BG -> Icons.Default.Layers
                }
                Surface(
                    onClick = { onSelect(category) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) colors.accentContainer else Color.Transparent,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 64.dp, minHeight = 52.dp)
                        .testTag("editor_dock_${category.name.lowercase()}")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = category.label,
                            tint = if (isSelected) colors.accent else colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = category.label,
                            style = editorText(
                                11f,
                                if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                if (isSelected) colors.accent else colors.textSecondary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Inline confirmation strip shown above the dock tray (`× Cancel | Tool Name | ✓ Apply`).
 */
@Composable
fun SubToolConfirmBar(
    title: String,
    isBusy: Boolean = false,
    onCancel: () -> Unit,
    onApply: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.secondaryCard)
            .padding(horizontal = 6.dp, vertical = 2.dp),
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
                contentDescription = "Cancel $title",
                tint = colors.textSecondary,
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            text = title,
            style = editorText(13f, FontWeight.SemiBold, colors.textPrimary),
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
                contentDescription = "Apply $title",
                tint = if (isBusy) colors.textSecondary else colors.accent,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/**
 * Compact pill chip used across sub-tool trays (enforces >= 48dp touch height).
 */
@Composable
fun EditorActionChip(
    label: String,
    selected: Boolean = false,
    icon: ImageVector? = null,
    badge: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) colors.accentContainer else colors.secondaryCard,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) colors.accent else colors.border
        ),
        modifier = modifier.defaultMinSize(minHeight = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) colors.accent else colors.textPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                style = editorText(
                    12f,
                    if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    if (selected) colors.accent else colors.textPrimary
                ),
                maxLines = 1
            )
            if (badge != null) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = colors.card
                ) {
                    Text(
                        text = badge,
                        style = editorText(10f, FontWeight.SemiBold, colors.textSecondary),
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 1. ADJUST TRAY
// ---------------------------------------------------------------------------------------------
@Composable
fun AdjustTrayContent(
    params: AdjustParams,
    activeControl: AdjustControl,
    onSelectControl: (AdjustControl) -> Unit,
    onChangeParams: (AdjustParams) -> Unit,
    onAutoEnhance: () -> Unit,
    onReset: () -> Unit
) {
    val colors = NeoTheme.colors
    val currentVal = remember(params, activeControl) {
        when (activeControl) {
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
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${activeControl.label}: ${(currentVal * 100).roundToInt()}",
                style = editorText(12f, FontWeight.SemiBold, colors.textPrimary)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onAutoEnhance) {
                    Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Auto Fix", style = editorText(12f, FontWeight.SemiBold))
                }
                TextButton(onClick = onReset) {
                    Text("Reset", style = editorText(12f, FontWeight.Medium, colors.textSecondary))
                }
            }
        }

        Slider(
            value = currentVal,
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
            valueRange = activeControl.min..activeControl.max,
            colors = SliderDefaults.colors(
                thumbColor = colors.accent,
                activeTrackColor = colors.accent
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("adjust_slider_${activeControl.name.lowercase()}")
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(AdjustControl.entries, key = { it.name }) { ctrl ->
                EditorActionChip(
                    label = ctrl.label,
                    selected = ctrl == activeControl,
                    onClick = { onSelectControl(ctrl) }
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 2. FILTERS TRAY (live ColorMatrix thumbnail previews)
// ---------------------------------------------------------------------------------------------
@Composable
fun FiltersTrayContent(
    previewThumb: Bitmap?,
    selectedFilter: FilterPreset,
    onSelectFilter: (FilterPreset) -> Unit
) {
    val colors = NeoTheme.colors
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(FilterPreset.entries, key = { it.name }) { preset ->
            val isSelected = preset == selectedFilter
            val matrix = remember(preset) {
                val cm = PhotoProcessingUtils.buildAdjustColorMatrix(AdjustParams.IDENTITY, preset)
                androidx.compose.ui.graphics.ColorMatrix(cm.array)
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelectFilter(preset) }
                    .padding(2.dp)
                    .testTag("filter_preset_${preset.name.lowercase()}")
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.secondaryCard)
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) colors.accent else colors.border,
                            shape = RoundedCornerShape(10.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (previewThumb != null && !previewThumb.isRecycled) {
                        Image(
                            bitmap = previewThumb.asImageBitmap(),
                            contentDescription = preset.label,
                            contentScale = ContentScale.Crop,
                            colorFilter = ColorFilter.colorMatrix(matrix),
                            modifier = Modifier.size(64.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.FilterVintage,
                            contentDescription = preset.label,
                            tint = colors.textSecondary
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = preset.label,
                    style = editorText(
                        11f,
                        if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        if (isSelected) colors.accent else colors.textSecondary
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 3. CROP & FIT TRAY
// ---------------------------------------------------------------------------------------------
@Composable
fun CropFitTrayContent(
    crop: CropFitParams,
    onUpdateCrop: (CropFitParams) -> Unit,
    onPickFitColor: () -> Unit
) {
    val colors = NeoTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Quick rotate / flip / straighten bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EditorActionChip(
                label = "Rotate 90°",
                icon = Icons.Default.RotateRight,
                onClick = { onUpdateCrop(crop.copy(rotation90Steps = (crop.rotation90Steps + 1) % 4)) }
            )
            EditorActionChip(
                label = "Flip H",
                selected = crop.flipH,
                icon = Icons.Default.Flip,
                onClick = { onUpdateCrop(crop.copy(flipH = !crop.flipH)) }
            )
            EditorActionChip(
                label = "Flip V",
                selected = crop.flipV,
                icon = Icons.Default.CropRotate,
                onClick = { onUpdateCrop(crop.copy(flipV = !crop.flipV)) }
            )
        }

        // Aspect ratios
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(CropAspectRatio.entries, key = { it.name }) { ratio ->
                EditorActionChip(
                    label = ratio.label,
                    selected = crop.aspectRatio == ratio,
                    onClick = { onUpdateCrop(crop.copy(aspectRatio = ratio)) }
                )
            }
        }

        // Straighten slider
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Tilt ${crop.straightenDeg.roundToInt()}°",
                style = editorText(12f, FontWeight.Medium, colors.textSecondary),
                modifier = Modifier.width(64.dp)
            )
            Slider(
                value = crop.straightenDeg,
                onValueChange = { onUpdateCrop(crop.copy(straightenDeg = it)) },
                valueRange = -45f..45f,
                colors = SliderDefaults.colors(
                    thumbColor = colors.accent,
                    activeTrackColor = colors.accent
                ),
                modifier = Modifier.weight(1f)
            )
        }

        // Square Fit padding modes
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SquareFitMode.entries, key = { it.name }) { mode ->
                EditorActionChip(
                    label = "Fit: ${mode.label}",
                    selected = crop.squareFitMode == mode,
                    onClick = { onUpdateCrop(crop.copy(squareFitMode = mode)) }
                )
            }
            if (crop.squareFitMode == SquareFitMode.COLOR || crop.squareFitMode == SquareFitMode.GRADIENT) {
                item {
                    EditorActionChip(
                        label = "Fit Color",
                        icon = Icons.Default.Palette,
                        onClick = onPickFitColor
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 4. RETOUCH TRAY
// ---------------------------------------------------------------------------------------------
@Composable
fun RetouchTrayContent(
    mode: RetouchBrushMode,
    smoothStrength: Float,
    brushRadiusNorm: Float,
    onSelectMode: (RetouchBrushMode) -> Unit,
    onSmoothChange: (Float) -> Unit,
    onRadiusChange: (Float) -> Unit,
    onApplyFullSmooth: () -> Unit
) {
    val colors = NeoTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(RetouchBrushMode.entries, key = { it.name }) { m ->
                EditorActionChip(
                    label = m.label,
                    selected = m == mode,
                    onClick = { onSelectMode(m) }
                )
            }
        }

        if (mode == RetouchBrushMode.SKIN_SMOOTH) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Smooth ${(smoothStrength * 100).roundToInt()}%",
                    style = editorText(12f, FontWeight.Medium, colors.textSecondary),
                    modifier = Modifier.width(88.dp)
                )
                Slider(
                    value = smoothStrength,
                    onValueChange = onSmoothChange,
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.accent,
                        activeTrackColor = colors.accent
                    ),
                    modifier = Modifier.weight(1f)
                )
                EditorActionChip(
                    label = "Apply",
                    selected = true,
                    onClick = onApplyFullSmooth
                )
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Brush ${(brushRadiusNorm * 1000).roundToInt()}",
                    style = editorText(12f, FontWeight.Medium, colors.textSecondary),
                    modifier = Modifier.width(88.dp)
                )
                Slider(
                    value = brushRadiusNorm,
                    onValueChange = onRadiusChange,
                    valueRange = 0.02f..0.10f,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.accent,
                        activeTrackColor = colors.accent
                    ),
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = "Tap or brush directly on the photo to ${mode.label.lowercase()}.",
                style = editorText(11f, FontWeight.Normal, colors.textSecondary)
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 5. TEXT & DRAW TRAY
// ---------------------------------------------------------------------------------------------
@Composable
fun TextDrawTrayContent(
    isDrawActive: Boolean,
    drawBrush: DrawBrushType,
    drawColorArgb: Int,
    drawWidthNorm: Float,
    strokeCount: Int,
    onAddTextClick: () -> Unit,
    onAddWatermarkClick: () -> Unit,
    onOpenStickersClick: () -> Unit,
    onToggleDrawMode: (Boolean) -> Unit,
    onSelectBrush: (DrawBrushType) -> Unit,
    onSelectDrawColor: (Int) -> Unit,
    onOpenCustomDrawColor: () -> Unit,
    onDrawWidthChange: (Float) -> Unit,
    onUndoStroke: () -> Unit,
    onClearStrokes: () -> Unit
) {
    val colors = NeoTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                EditorActionChip(
                    label = "Add Text",
                    icon = Icons.Default.TextFields,
                    onClick = onAddTextClick
                )
            }
            item {
                EditorActionChip(
                    label = "Watermark",
                    icon = Icons.Default.Badge,
                    onClick = onAddWatermarkClick
                )
            }
            item {
                EditorActionChip(
                    label = "Stickers",
                    icon = Icons.Default.AutoAwesome,
                    onClick = onOpenStickersClick
                )
            }
            item {
                EditorActionChip(
                    label = if (isDrawActive) "Drawing ON" else "Draw & Shapes",
                    selected = isDrawActive,
                    icon = Icons.Default.Brush,
                    onClick = { onToggleDrawMode(!isDrawActive) }
                )
            }
        }

        if (isDrawActive) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(DrawBrushType.entries, key = { it.name }) { b ->
                    EditorActionChip(
                        label = b.label,
                        selected = b == drawBrush,
                        onClick = { onSelectBrush(b) }
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(EditorColorSwatches.drawAndTextPresets, key = { it }) { swatch ->
                        val selected = swatch == drawColorArgb
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(swatch))
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) colors.accent else colors.border,
                                    shape = CircleShape
                                )
                                .clickable { onSelectDrawColor(swatch) }
                        )
                    }
                    item {
                        Surface(
                            onClick = onOpenCustomDrawColor,
                            shape = CircleShape,
                            color = colors.secondaryCard,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Palette, contentDescription = "Custom brush color", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
                if (strokeCount > 0) {
                    TextButton(onClick = onUndoStroke) { Text("Undo", style = editorText(11f, FontWeight.SemiBold)) }
                    TextButton(onClick = onClearStrokes) { Text("Clear", style = editorText(11f, FontWeight.Medium, colors.error)) }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Size ${(drawWidthNorm * 1000).roundToInt()}",
                    style = editorText(12f, FontWeight.Medium, colors.textSecondary),
                    modifier = Modifier.width(64.dp)
                )
                Slider(
                    value = drawWidthNorm,
                    onValueChange = onDrawWidthChange,
                    valueRange = 0.004f..0.045f,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.accent,
                        activeTrackColor = colors.accent
                    ),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 6. LAYERS, BACKGROUND, BORDERS & COLLAGE TRAY
// ---------------------------------------------------------------------------------------------
@Composable
fun LayersBackgroundTrayContent(
    layers: List<EditorLayer>,
    selectedLayerId: String?,
    bgConfig: BackgroundLayerConfig,
    borderConfig: BorderFrameConfig,
    onUpdateBg: (BackgroundLayerConfig) -> Unit,
    onOpenCustomBgColor: () -> Unit,
    onApplyBackgroundCutout: () -> Unit,
    onUpdateBorder: (BorderFrameConfig) -> Unit,
    onOpenCustomBorderColor: () -> Unit,
    onAddPipPhoto: () -> Unit,
    onOpenCollagePicker: () -> Unit,
    onSelectLayer: (String) -> Unit,
    onToggleVisible: (String) -> Unit,
    onToggleLock: (String) -> Unit,
    onDuplicateLayer: (String) -> Unit,
    onMoveLayer: (String, Int) -> Unit,
    onDeleteLayer: (String) -> Unit,
    onLayerOpacityChange: (String, Float) -> Unit
) {
    val colors = NeoTheme.colors
    var subTab by remember { mutableStateOf("bg") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                EditorActionChip(
                    label = "Background",
                    selected = subTab == "bg",
                    icon = Icons.Default.Palette,
                    onClick = { subTab = "bg" }
                )
            }
            item {
                EditorActionChip(
                    label = "Layers (${layers.size})",
                    selected = subTab == "layers",
                    icon = Icons.Default.Layers,
                    onClick = { subTab = "layers" }
                )
            }
            item {
                EditorActionChip(
                    label = "Borders",
                    selected = subTab == "borders",
                    icon = Icons.Default.BorderOuter,
                    onClick = { subTab = "borders" }
                )
            }
            item {
                EditorActionChip(
                    label = "Add PIP",
                    icon = Icons.Default.Add,
                    onClick = onAddPipPhoto
                )
            }
            item {
                EditorActionChip(
                    label = "Collage",
                    icon = Icons.Default.GridView,
                    onClick = onOpenCollagePicker
                )
            }
        }

        when (subTab) {
            "bg" -> {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(BackgroundMode.entries, key = { it.name }) { mode ->
                        EditorActionChip(
                            label = mode.label,
                            selected = bgConfig.mode == mode,
                            onClick = { onUpdateBg(bgConfig.copy(mode = mode)) }
                        )
                    }
                    item {
                        EditorActionChip(
                            label = "Apply Cutout",
                            selected = true,
                            icon = Icons.Default.AutoAwesome,
                            onClick = onApplyBackgroundCutout
                        )
                    }
                }
                if (bgConfig.mode == BackgroundMode.SOLID || bgConfig.mode == BackgroundMode.GRADIENT) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(EditorColorSwatches.backgroundPresets, key = { it.first }) { (name, argb) ->
                            val selected = bgConfig.solidArgb == argb
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) colors.accent else colors.border,
                                        shape = CircleShape
                                    )
                                    .clickable { onUpdateBg(bgConfig.copy(solidArgb = argb)) }
                                    .testTag("editor_bg_swatch_${name.lowercase().replace(' ', '_')}")
                            )
                        }
                        item {
                            EditorActionChip(
                                label = "Custom",
                                icon = Icons.Default.Palette,
                                onClick = onOpenCustomBgColor,
                                modifier = Modifier.testTag("editor_bg_custom_color")
                            )
                        }
                    }
                }
            }

            "borders" -> {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(BorderStyle.entries, key = { it.name }) { style ->
                        EditorActionChip(
                            label = style.label,
                            selected = borderConfig.style == style,
                            onClick = { onUpdateBorder(borderConfig.copy(style = style)) }
                        )
                    }
                    item {
                        EditorActionChip(
                            label = "Frame Color",
                            icon = Icons.Default.Palette,
                            onClick = onOpenCustomBorderColor
                        )
                    }
                }
                if (borderConfig.style != BorderStyle.NONE) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Width ${borderConfig.widthPx}px",
                            style = editorText(12f, FontWeight.Medium, colors.textSecondary),
                            modifier = Modifier.width(80.dp)
                        )
                        Slider(
                            value = borderConfig.widthPx.toFloat(),
                            onValueChange = { onUpdateBorder(borderConfig.copy(widthPx = it.roundToInt())) },
                            valueRange = 6f..96f,
                            colors = SliderDefaults.colors(
                                thumbColor = colors.accent,
                                activeTrackColor = colors.accent
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            else -> {
                if (layers.isEmpty()) {
                    Text(
                        text = "No overlay layers yet. Add Text, Stickers, Suit, or a PIP photo.",
                        style = editorText(12f, FontWeight.Normal, colors.textSecondary),
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(layers.asReversed(), key = { it.id }) { layer ->
                            val isSelected = layer.id == selectedLayerId
                            Surface(
                                onClick = { onSelectLayer(layer.id) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) colors.accentContainer else colors.secondaryCard,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) colors.accent else colors.border
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = layer.label,
                                            style = editorText(12f, FontWeight.SemiBold, colors.textPrimary),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Row {
                                            IconButton(onClick = { onMoveLayer(layer.id, 1) }) {
                                                Icon(Icons.Default.ArrowUpward, contentDescription = "Bring forward", modifier = Modifier.size(16.dp))
                                            }
                                            IconButton(onClick = { onMoveLayer(layer.id, -1) }) {
                                                Icon(Icons.Default.ArrowDownward, contentDescription = "Send backward", modifier = Modifier.size(16.dp))
                                            }
                                            IconButton(onClick = { onToggleVisible(layer.id) }) {
                                                Icon(
                                                    if (layer.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                                    contentDescription = "Toggle visibility",
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            IconButton(onClick = { onToggleLock(layer.id) }) {
                                                Icon(
                                                    if (layer.locked) Icons.Default.Lock else Icons.Default.LockOpen,
                                                    contentDescription = "Toggle lock",
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            IconButton(onClick = { onDuplicateLayer(layer.id) }) {
                                                Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate layer", modifier = Modifier.size(16.dp))
                                            }
                                            IconButton(onClick = { onDeleteLayer(layer.id) }) {
                                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete layer", tint = colors.error, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                    if (isSelected) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                "Opacity ${(layer.opacity * 100).roundToInt()}%",
                                                style = editorText(10f, FontWeight.Medium, colors.textSecondary),
                                                modifier = Modifier.width(78.dp)
                                            )
                                            Slider(
                                                value = layer.opacity,
                                                onValueChange = { onLayerOpacityChange(layer.id, it) },
                                                valueRange = 0.05f..1f,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 7. AI TOOLS TRAY (wired to existing engines + AI Models Folder hints)
// ---------------------------------------------------------------------------------------------
@Composable
fun AiToolsTrayContent(
    registryState: ModelRegistryState,
    onRunRemoveBg: (BlurSubjectMode) -> Unit,
    onRunUpscale2x: () -> Unit,
    onRunExtend: (ExtenderAspectPreset) -> Unit,
    onOpenModelsFolder: () -> Unit,
    onOpenLegacyTool: (String) -> Unit
) {
    val colors = NeoTheme.colors
    val hasModnet = registryState.isReady(OfflineModelId.MODNET_CUTOUT) ||
        registryState.isReady(OfflineModelId.MODNET_Q8)
    val hasU2net = registryState.isReady(OfflineModelId.U2NETP_OBJECT)
    val hasUpscaler = registryState.isReady(OfflineModelId.REALESR_X4V3)
    val hasInpaint = registryState.isReady(OfflineModelId.LAMA_INT8) ||
        registryState.isReady(OfflineModelId.LAMA_FP32) ||
        registryState.isReady(OfflineModelId.MIGAN_512)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                EditorActionChip(
                    label = "BG Cutout (Portrait)",
                    icon = Icons.Default.AutoAwesome,
                    badge = if (hasModnet) "AI Ready" else "ML Kit",
                    onClick = { onRunRemoveBg(BlurSubjectMode.PERSON) }
                )
            }
            item {
                EditorActionChip(
                    label = "Object Cutout",
                    icon = Icons.Default.Layers,
                    badge = if (hasU2net) "U²-Netp" else "Get Model",
                    onClick = {
                        if (hasU2net) onRunRemoveBg(BlurSubjectMode.PRODUCT) else onOpenModelsFolder()
                    }
                )
            }
            item {
                EditorActionChip(
                    label = "Upscale 2×",
                    icon = Icons.Default.HighQuality,
                    badge = if (hasUpscaler) "ESRGAN" else "HD Free",
                    onClick = onRunUpscale2x
                )
            }
            item {
                EditorActionChip(
                    label = "Extend 1:1",
                    icon = Icons.Default.OpenInFull,
                    badge = if (hasInpaint) "AI Fill" else "Smart",
                    onClick = { onRunExtend(ExtenderAspectPreset.RATIO_1_1) }
                )
            }
            item {
                EditorActionChip(
                    label = "Extend 9:16",
                    icon = Icons.Default.OpenInFull,
                    badge = if (hasInpaint) "AI Fill" else "Smart",
                    onClick = { onRunExtend(ExtenderAspectPreset.RATIO_9_16) }
                )
            }
            item {
                EditorActionChip(
                    label = "Magic Eraser",
                    icon = Icons.Default.AutoFixHigh,
                    onClick = { onOpenLegacyTool("eraser") }
                )
            }
            item {
                EditorActionChip(
                    label = "Lens Bokeh",
                    icon = Icons.Default.BlurOn,
                    onClick = { onOpenLegacyTool("blur") }
                )
            }
            item {
                EditorActionChip(
                    label = "AI Models (${registryState.readyCount})",
                    icon = Icons.Default.FolderOpen,
                    selected = registryState.downloadingCount > 0,
                    onClick = onOpenModelsFolder
                )
            }
        }
        Text(
            text = "100% offline. Tap AI Models (${registryState.readyCount}/${OfflineModelId.entries.size} ready) to download or manage models.",
            style = editorText(11f, FontWeight.Normal, colors.textSecondary),
            maxLines = 2
        )
    }
}

// ---------------------------------------------------------------------------------------------
// 8. ID & SHOP TRAY (Passport presets, Suit overlays, Print Sheet)
// ---------------------------------------------------------------------------------------------
@Composable
fun IdShopTrayContent(
    selectedPresetId: String?,
    onApplyPreset: (PassportPreset) -> Unit,
    onAddSuitOverlay: (FormalSuitStyle) -> Unit,
    onOpenPassportStudio: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(PassportPresetsCatalog.presets.take(8), key = { it.id }) { preset ->
                EditorActionChip(
                    label = preset.name,
                    badge = preset.badge,
                    selected = preset.id == selectedPresetId,
                    onClick = { onApplyPreset(preset) }
                )
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(FormalSuitStyle.entries.filter { it != FormalSuitStyle.NONE }, key = { it.name }) { suit ->
                EditorActionChip(
                    label = suit.label,
                    icon = Icons.Default.Badge,
                    onClick = { onAddSuitOverlay(suit) }
                )
            }
            item {
                EditorActionChip(
                    label = "Print Sheet & PDF",
                    selected = true,
                    icon = Icons.Default.Print,
                    onClick = { onOpenPassportStudio("print_sheet") }
                )
            }
            item {
                EditorActionChip(
                    label = "Signature & KB",
                    icon = Icons.Default.Download,
                    onClick = { onOpenPassportStudio("signature_kb") }
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// REUSABLE DIALOGS (RGB Color Picker initialized to ACTIVE color, Text Input, Sticker Picker)
// ---------------------------------------------------------------------------------------------

/**
 * Custom RGB color picker initialized strictly to [initialArgb].
 * Pressing Cancel dismisses without modifying the active color (never resets to white).
 */
@Composable
fun EditorColorPickerDialog(
    title: String,
    initialArgb: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val colors = NeoTheme.colors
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
        containerColor = colors.card,
        title = { Text(title, style = editorText(17f, FontWeight.Bold, colors.textPrimary)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(previewColor)
                            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                    )
                    Text(hex, style = editorText(15f, FontWeight.SemiBold, colors.textPrimary))
                }
                Text("Red: ${r.roundToInt()}", style = editorText(12f, FontWeight.Medium, colors.textSecondary))
                Slider(value = r, onValueChange = { r = it }, valueRange = 0f..255f)
                Text("Green: ${g.roundToInt()}", style = editorText(12f, FontWeight.Medium, colors.textSecondary))
                Slider(value = g, onValueChange = { g = it }, valueRange = 0f..255f)
                Text("Blue: ${b.roundToInt()}", style = editorText(12f, FontWeight.Medium, colors.textSecondary))
                Slider(value = b, onValueChange = { b = it }, valueRange = 0f..255f)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("color_picker_cancel")
            ) {
                Text("Cancel", style = editorText(13f, FontWeight.Medium, colors.textSecondary))
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(previewColor.toArgb()) },
                modifier = Modifier.testTag("color_picker_apply")
            ) {
                Text("Apply", style = editorText(13f, FontWeight.SemiBold, colors.accent))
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
    val colors = NeoTheme.colors
    var text by remember { mutableStateOf(initialText.ifBlank { if (isWatermark) "Glass Finder Studio" else "" }) }
    var chosenColor by remember { mutableStateOf(AndroidColor.WHITE) }
    var usePillBg by remember { mutableStateOf(isWatermark) }
    var isBold by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        title = {
            Text(
                if (isWatermark) "Add Watermark" else "Add Text Layer",
                style = editorText(17f, FontWeight.Bold, colors.textPrimary)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text("Text", style = editorText(12f)) },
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
                                    if (selected) colors.accent else colors.border,
                                    CircleShape
                                )
                                .clickable { chosenColor = argb }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EditorActionChip(
                        label = "Bold",
                        selected = isBold,
                        onClick = { isBold = !isBold }
                    )
                    EditorActionChip(
                        label = "Pill BG",
                        selected = usePillBg,
                        onClick = { usePillBg = !usePillBg }
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", style = editorText(13f, FontWeight.Medium, colors.textSecondary))
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = text.trim()
                    if (trimmed.isNotEmpty()) {
                        onAdd(
                            trimmed,
                            chosenColor,
                            if (usePillBg) AndroidColor.argb(170, 15, 23, 42) else null,
                            isBold
                        )
                    }
                }
            ) {
                Text("Add", style = editorText(13f, FontWeight.SemiBold, colors.accent))
            }
        }
    )
}

@Composable
fun StickerPickerDialog(
    onDismiss: () -> Unit,
    onPick: (StickerGlyph) -> Unit
) {
    val colors = NeoTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        title = { Text("Add Sticker", style = editorText(17f, FontWeight.Bold, colors.textPrimary)) },
        text = {
            LazyColumn(
                modifier = Modifier.height(260.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(StickerGlyph.entries, key = { it.name }) { sticker ->
                    Surface(
                        onClick = { onPick(sticker) },
                        shape = RoundedCornerShape(12.dp),
                        color = colors.secondaryCard,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(sticker.accentArgb)
                            ) {
                                Text(
                                    text = sticker.badgeText,
                                    style = editorText(11f, FontWeight.Bold, Color.White),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = sticker.label,
                                style = editorText(14f, FontWeight.Medium, colors.textPrimary)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", style = editorText(13f, FontWeight.Medium, colors.textSecondary))
            }
        }
    )
}
