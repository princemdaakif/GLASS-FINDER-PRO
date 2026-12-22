package com.glassfinderpro.aakif

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.TabletAndroid
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.glassfinderpro.aakif.ui.theme.InterFontFamily
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

private val SheetObsidianBg = Color(0xFF0C1322)
private val SheetMatteCardBg = Color(0xFF131C30)
private val SheetBorderColor = Color(0xFF1C2740)
private val SheetRoyalBlue = Color(0xFF2563EB)
private val SheetAmber = Color(0xFFF59E0B)
private val SheetEmerald = Color(0xFF22C55E)
private val SheetPurple = Color(0xFFA855F7)

private fun sheetTextStyle(
    sizeSp: Float,
    weight: FontWeight = FontWeight.Normal,
    color: Color = Color.Unspecified,
    tabular: Boolean = false,
    letterSpacingSp: Float = 0f
) = TextStyle(
    fontFamily = InterFontFamily,
    fontSize = sizeSp.sp,
    fontWeight = weight,
    color = color,
    letterSpacing = letterSpacingSp.sp,
    fontFeatureSettings = if (tabular) "tnum" else null
)

private fun DeviceSpecEntity.needsSheetHydration(): Boolean {
    val missingDisplay = displayInches <= 0.0 && (verifiedInches ?: 0f) <= 0f
    val missingDims = !hasValidDimensions()
    val missingBattery = batteryMah.isNullOrBlank() && batteryCharging.isNullOrBlank()
    val missingProcessor = processor.isNullOrBlank()
    return missingDisplay || missingDims || missingBattery || missingProcessor
}

private fun formatSheetDisplaySummary(spec: DeviceSpecEntity?): Pair<String, String?> {
    if (spec == null) return "—" to null
    val inches = spec.verifiedInches?.toDouble()?.takeIf { it > 3.5 }
        ?: spec.displayInches.takeIf { it > 3.5 }
    val inchLabel = inches?.let { String.format(Locale.US, "%.2f\"", it).replace(".00\"", "\"") }
    val panel = spec.displayPanel?.trim()?.takeIf { it.isNotBlank() }?.let { raw ->
        when {
            raw.contains("LTPO AMOLED", ignoreCase = true) -> "LTPO AMOLED"
            raw.contains("Super AMOLED", ignoreCase = true) -> "Super AMOLED"
            raw.contains("Dynamic AMOLED", ignoreCase = true) -> "AMOLED"
            raw.contains("AMOLED", ignoreCase = true) -> "AMOLED"
            raw.contains("P-OLED", ignoreCase = true) || raw.contains("POLED", ignoreCase = true) -> "P-OLED"
            raw.contains("OLED", ignoreCase = true) -> "OLED"
            raw.contains("IPS LCD", ignoreCase = true) -> "IPS LCD"
            raw.contains("LCD", ignoreCase = true) -> "LCD"
            raw.contains("TFT", ignoreCase = true) -> "TFT"
            else -> raw.take(18)
        }
    }
    val primary = listOfNotNull(inchLabel, panel).joinToString(" ").ifBlank { "—" }
    val subParts = buildList {
        spec.resolution?.trim()?.takeIf { it.isNotBlank() }?.let { res ->
            val compactRes = Regex("""\d{3,4}\s*[x×]\s*\d{3,4}""").find(res)?.value
                ?.replace(" ", "")?.replace("x", "×") ?: res.take(16)
            add(compactRes)
        }
        spec.refreshRate?.trim()?.takeIf { it.isNotBlank() }?.let { hz ->
            val compactHz = Regex("""\d{2,3}\s*Hz""", RegexOption.IGNORE_CASE).find(hz)?.value
                ?.replace(" ", "") ?: hz.take(10)
            add(compactHz)
        }
    }
    return primary to subParts.takeIf { it.isNotEmpty() }?.joinToString(" • ")
}

private fun formatSheetBatteryChipsetSummary(spec: DeviceSpecEntity?): Pair<String, String?> {
    if (spec == null) return "—" to null
    val batteryRaw = spec.batteryMah?.trim()?.takeIf { it.isNotBlank() }
        ?: spec.batteryCharging?.trim()?.takeIf { it.isNotBlank() }
    val battery = batteryRaw?.let { raw ->
        Regex("""\d{3,5}\s*mAh""", RegexOption.IGNORE_CASE).find(raw)?.value
            ?.replace(Regex("""\s+"""), " ")
            ?: raw.take(18)
    }
    val chipset = spec.processor?.trim()?.takeIf { it.isNotBlank() }?.let { raw ->
        raw.substringBefore("(").trim().take(24)
    }
    return if (battery != null) {
        battery to chipset
    } else if (chipset != null) {
        chipset to null
    } else {
        "—" to null
    }
}

private fun resolveSheetFitStatus(
    model: CompatibleComboModel,
    sparePart: SparePartType,
    dimsMismatch: Boolean
): Pair<String, Color> {
    if (dimsMismatch && sparePart.isCover) {
        return "Verify Cutout" to SheetAmber
    }
    val rawTier = model.tierTag?.trim().orEmpty()
    if (model.confidence == ComboConfidence.SAME_CODE) {
        return "Same Code" to SheetEmerald
    }
    return when {
        rawTier.contains("universal", ignoreCase = true) -> "Universal" to Color(0xFF60A5FA)
        rawTier.contains("verify", ignoreCase = true) && sparePart.isCover -> "Verify Cutout" to SheetAmber
        rawTier.contains("verify", ignoreCase = true) -> "Verify IC" to SheetAmber
        rawTier.contains("direct", ignoreCase = true) -> "Direct Match" to SheetEmerald
        model.confidence == ComboConfidence.DIRECT_FIT -> "Direct Match" to SheetEmerald
        model.confidence == ComboConfidence.SAME_FRAME -> "Same Frame" to Color(0xFF60A5FA)
        sparePart.isCover -> "Verify Cutout" to SheetAmber
        else -> "Verify IC" to SheetAmber
    }
}

private fun hasSheetMasterDimensionMismatch(
    masterSpec: DeviceSpecEntity?,
    candidateSpec: DeviceSpecEntity?
): Boolean {
    if (masterSpec == null || candidateSpec == null) return false
    val mIn = masterSpec.verifiedInches?.toDouble()?.takeIf { it > 3.5 }
        ?: masterSpec.displayInches.takeIf { it > 3.5 }
    val cIn = candidateSpec.verifiedInches?.toDouble()?.takeIf { it > 3.5 }
        ?: candidateSpec.displayInches.takeIf { it > 3.5 }
    if (mIn != null && cIn != null && abs(cIn - mIn) > 0.08) {
        return true
    }
    val masterDims = masterSpec.extractBodyDimensionsMm() ?: return false
    val candDims = candidateSpec.extractBodyDimensionsMm() ?: return false
    val hDiff = abs(candDims.heightMm - masterDims.heightMm)
    val wDiff = abs(candDims.widthMm - masterDims.widthMm)
    val tDiff = if (masterDims.thicknessMm != null && candDims.thicknessMm != null) {
        abs(candDims.thicknessMm - masterDims.thicknessMm)
    } else {
        0.0
    }
    return hDiff >= 0.8 || wDiff >= 0.8 || tDiff >= 0.5
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceSpecActionSheet(
    model: CompatibleComboModel,
    masterModel: String,
    masterSpec: DeviceSpecEntity?,
    initialSpec: DeviceSpecEntity?,
    sparePart: SparePartType,
    gsmRepo: GsmArenaRepository,
    onSpecHydrated: (String, DeviceSpecEntity) -> Unit,
    onCopyName: (String) -> Unit,
    onFindTemperedGlass: (String) -> Unit,
    onFindSpareParts: (String) -> Unit,
    onFindCover: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = NeoTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val modelKey = remember(model.name) { DisplayComboEngine.normalizeModelKey(model.name) }

    var hydratedSpec by remember(modelKey, initialSpec) { mutableStateOf(initialSpec) }
    var isHydrating by remember(modelKey) {
        mutableStateOf(initialSpec == null || initialSpec.needsSheetHydration())
    }
    var isComparing by remember(modelKey, masterModel) { mutableStateOf(false) }

    val canCompare = remember(masterModel, model.name) {
        masterModel.isNotBlank() &&
            !DisplayComboEngine.normalizeModelKey(masterModel)
                .equals(DisplayComboEngine.normalizeModelKey(model.name), ignoreCase = true)
    }

    LaunchedEffect(modelKey) {
        var current = hydratedSpec
        if (current == null) {
            val local = runCatching {
                withContext(Dispatchers.IO) { gsmRepo.findBestLocalSpec(model.name) }
            }.getOrNull()
            if (local != null) {
                current = local
                hydratedSpec = local
                onSpecHydrated(modelKey, local)
            }
        }
        val shouldFetchRemote = current == null || current.needsSheetHydration()
        if (!shouldFetchRemote) {
            isHydrating = false
            return@LaunchedEffect
        }
        isHydrating = true
        val lookupSlug = DisplayComboParser.buildLookupSlug(model.name).ifBlank { model.name }
        val enforceStrictSizeMatch = sparePart == SparePartType.DISPLAY || sparePart.isCover
        val masterInches = masterSpec?.let { ms ->
            ms.verifiedInches?.toDouble()?.takeIf { it > 3.5 } ?: ms.displayInches.takeIf { it > 3.5 }
        }
        val fetched = try {
            withContext(Dispatchers.IO) {
                runCatching {
                    gsmRepo.getOrFetchDeviceSpec(
                        lookupSlug,
                        masterDisplayInches = masterInches,
                        strictSizeReject = enforceStrictSizeMatch
                    )
                }.getOrNull()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            null
        }
        if (fetched != null) {
            hydratedSpec = fetched
            onSpecHydrated(modelKey, fetched)
        }
        isHydrating = false
    }

    val relation = remember(model, masterModel) {
        model.crossBrandRelation.takeIf {
            it != CrossBrandRelation.SAME_BRAND || model.canonicalBrand.isNotBlank()
        } ?: DisplayComboParser.resolveCrossBrandRelation(masterModel, model.name)
    }

    val (relationLabel, relationColor) = when (relation) {
        CrossBrandRelation.SIBLING_BRAND -> "Sibling" to Color(0xFF60A5FA)
        CrossBrandRelation.CROSS_BRAND -> "Cross-Brand" to Color(0xFFC084FC)
        CrossBrandRelation.SAME_BRAND -> "Same Brand" to SheetEmerald
    }
    val relationBorderColor = when (relation) {
        CrossBrandRelation.SIBLING_BRAND -> Color(0xFF3B82F6).copy(alpha = 0.45f)
        CrossBrandRelation.CROSS_BRAND -> SheetPurple.copy(alpha = 0.45f)
        CrossBrandRelation.SAME_BRAND -> SheetEmerald.copy(alpha = 0.40f)
    }

    val displaySummary = remember(hydratedSpec) { formatSheetDisplaySummary(hydratedSpec) }
    val bodyDims = remember(hydratedSpec) {
        hydratedSpec?.extractBodyDimensionsMm() ?: parseDimensionsMm(hydratedSpec?.dimensionsMm)
    }
    val dimsText = remember(bodyDims) {
        bodyDims?.let { dims ->
            if (dims.thicknessMm != null && dims.thicknessMm > 0.0) {
                String.format(Locale.US, "%.1f × %.1f × %.1f mm", dims.heightMm, dims.widthMm, dims.thicknessMm)
            } else {
                String.format(Locale.US, "%.1f × %.1f mm", dims.heightMm, dims.widthMm)
            }
        } ?: "—"
    }
    val dimsMismatch = remember(masterSpec, hydratedSpec) {
        hasSheetMasterDimensionMismatch(masterSpec, hydratedSpec)
    }
    val batteryChipsetSummary = remember(hydratedSpec) { formatSheetBatteryChipsetSummary(hydratedSpec) }
    val (fitLabel, fitColor) = remember(model, sparePart, dimsMismatch) {
        resolveSheetFitStatus(model, sparePart, dimsMismatch)
    }

    val sheetBg = if (colors.isDark) SheetObsidianBg else colors.card
    val sheetBorder = if (colors.isDark) SheetBorderColor else colors.border
    val cardBg = if (colors.isDark) SheetMatteCardBg else colors.secondaryCard
    val titleColor = if (colors.isDark) Color(0xFFF1F5F9) else colors.textPrimary
    val mutedColor = if (colors.isDark) Color(0xFF94A3B8) else colors.textSecondary

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetBg,
        contentColor = titleColor,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(if (colors.isDark) Color(0xFF334155) else colors.border)
            )
        },
        modifier = Modifier
            .testTag("device_spec_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = sheetBorder.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                )
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (isComparing) {
                BackHandler { isComparing = false }
            }
            AnimatedContent(
                targetState = isComparing,
                transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                label = "sheet_compare_toggle"
            ) { comparing ->
                if (comparing) {
                    SideBySideSpecCompareSection(
                        masterModel = masterModel,
                        masterSpec = masterSpec,
                        candidateModel = model.name,
                        candidateSpec = hydratedSpec,
                        sparePart = sparePart,
                        fitLabel = fitLabel,
                        fitColor = fitColor,
                        cardBg = cardBg,
                        borderColor = sheetBorder,
                        titleColor = titleColor,
                        mutedColor = mutedColor,
                        onBack = { isComparing = false }
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // Header: White-framed high-res device image + model title/badge + Copy icon
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                SheetWhiteFramedImage(
                    imageUrl = hydratedSpec?.imageUrl,
                    contentDescription = model.name,
                    isTablet = hydratedSpec?.isTablet() == true,
                    fallbackPart = sparePart
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = model.name,
                        style = sheetTextStyle(19f, FontWeight.Bold, titleColor),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = relationColor.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, relationBorderColor)
                        ) {
                            Text(
                                text = relationLabel,
                                style = sheetTextStyle(11f, FontWeight.SemiBold, relationColor),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }

                        if (!hydratedSpec?.brand.isNullOrBlank()) {
                            Text(
                                text = hydratedSpec?.brand.orEmpty(),
                                style = sheetTextStyle(11.5f, FontWeight.Medium, mutedColor),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (!model.note.isBlank() && model.note.length <= 68) {
                        Text(
                            text = model.note,
                            style = sheetTextStyle(11.5f, FontWeight.Normal, mutedColor),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = { onCopyName(model.name) },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("sheet_copy_btn")
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(cardBg)
                            .border(1.dp, sheetBorder, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copy ${model.name}",
                            tint = titleColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Subtle inline shimmer while specs load asynchronously
            AnimatedVisibility(
                visible = isHydrating,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(200))
            ) {
                SheetInlineShimmerBar()
            }

            // 2×2 Compact Matte Spec Grid (tabular numerals)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SheetSpecCell(
                        icon = Icons.Default.PhoneAndroid,
                        label = "Display",
                        value = displaySummary.first,
                        subline = displaySummary.second,
                        isLoading = isHydrating && displaySummary.first == "—",
                        cardBg = cardBg,
                        borderColor = sheetBorder,
                        titleColor = titleColor,
                        mutedColor = mutedColor,
                        modifier = Modifier.weight(1f)
                    )
                    SheetSpecCell(
                        icon = Icons.Default.Straighten,
                        label = "Dimensions",
                        value = dimsText,
                        subline = if (dimsMismatch) "≠ Master size" else null,
                        sublineColor = if (dimsMismatch) SheetAmber else mutedColor,
                        sublineIcon = if (dimsMismatch) Icons.Default.WarningAmber else null,
                        isLoading = isHydrating && dimsText == "—",
                        cardBg = cardBg,
                        borderColor = if (dimsMismatch) SheetAmber.copy(alpha = 0.45f) else sheetBorder,
                        titleColor = titleColor,
                        mutedColor = mutedColor,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SheetSpecCell(
                        icon = if (hydratedSpec?.batteryMah.isNullOrBlank() && hydratedSpec?.batteryCharging.isNullOrBlank()) {
                            Icons.Default.Memory
                        } else {
                            Icons.Default.BatteryChargingFull
                        },
                        label = "Battery / Chipset",
                        value = batteryChipsetSummary.first,
                        subline = batteryChipsetSummary.second,
                        isLoading = isHydrating && batteryChipsetSummary.first == "—",
                        cardBg = cardBg,
                        borderColor = sheetBorder,
                        titleColor = titleColor,
                        mutedColor = mutedColor,
                        modifier = Modifier.weight(1f)
                    )
                    SheetSpecCell(
                        icon = Icons.Default.Verified,
                        label = "Fit Status",
                        value = fitLabel,
                        valueColor = fitColor,
                        subline = sparePart.label,
                        isLoading = false,
                        cardBg = cardBg,
                        borderColor = fitColor.copy(alpha = 0.30f),
                        titleColor = titleColor,
                        mutedColor = mutedColor,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // One-tap cross-section action buttons (2-row grid)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        onDismiss()
                        onFindTemperedGlass(model.name)
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SheetRoyalBlue,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("sheet_find_glass_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Find Tempered Glass",
                        style = sheetTextStyle(15f, FontWeight.SemiBold, Color.White),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onFindSpareParts(model.name)
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, sheetBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = cardBg,
                            contentColor = titleColor
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("sheet_find_parts_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Build,
                            contentDescription = null,
                            tint = Color(0xFF93C5FD),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Find Spare Parts",
                            style = sheetTextStyle(13f, FontWeight.SemiBold, titleColor),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onFindCover(model.name)
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, sheetBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = cardBg,
                            contentColor = titleColor
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("sheet_find_cover_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = Color(0xFF93C5FD),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Find Cover",
                            style = sheetTextStyle(13f, FontWeight.SemiBold, titleColor),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (canCompare) {
                    OutlinedButton(
                        onClick = { isComparing = true },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, SheetRoyalBlue.copy(alpha = 0.45f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = SheetRoyalBlue.copy(alpha = if (colors.isDark) 0.14f else 0.08f),
                            contentColor = if (colors.isDark) Color(0xFF93C5FD) else SheetRoyalBlue
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("sheet_compare_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Compare with $masterModel",
                            style = sheetTextStyle(
                                13.5f,
                                FontWeight.SemiBold,
                                if (colors.isDark) Color(0xFF93C5FD) else SheetRoyalBlue
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SideBySideSpecCompareSection(
    masterModel: String,
    masterSpec: DeviceSpecEntity?,
    candidateModel: String,
    candidateSpec: DeviceSpecEntity?,
    sparePart: SparePartType,
    fitLabel: String,
    fitColor: Color,
    cardBg: Color,
    borderColor: Color,
    titleColor: Color,
    mutedColor: Color,
    onBack: () -> Unit
) {
    val colors = NeoTheme.colors
    val emeraldFg = if (colors.isDark) Color(0xFF4ADE80) else Color(0xFF15803D)
    val amberFg = if (colors.isDark) Color(0xFFFBBF24) else Color(0xFFB45309)

    val masterDisplay = remember(masterSpec) { formatSheetDisplaySummary(masterSpec) }
    val candDisplay = remember(candidateSpec) { formatSheetDisplaySummary(candidateSpec) }
    val masterDims = remember(masterSpec) {
        masterSpec?.extractBodyDimensionsMm() ?: parseDimensionsMm(masterSpec?.dimensionsMm)
    }
    val candDims = remember(candidateSpec) {
        candidateSpec?.extractBodyDimensionsMm() ?: parseDimensionsMm(candidateSpec?.dimensionsMm)
    }
    val dimsDelta = remember(masterDims, candDims) {
        if (masterDims == null || candDims == null) return@remember null
        val dh = abs(candDims.heightMm - masterDims.heightMm)
        val dw = abs(candDims.widthMm - masterDims.widthMm)
        val dt = if (masterDims.thicknessMm != null && candDims.thicknessMm != null) {
            abs(candDims.thicknessMm - masterDims.thicknessMm)
        } else {
            null
        }
        val parts = buildList {
            add(String.format(Locale.US, "ΔH %.1f", dh))
            add(String.format(Locale.US, "ΔW %.1f", dw))
            if (dt != null) add(String.format(Locale.US, "ΔT %.1f mm", dt)) else add("mm")
        }
        val exactMatch = dh < 0.8 && dw < 0.8 && (dt == null || dt < 0.5)
        parts.joinToString(" • ") to exactMatch
    }
    val masterBat = remember(masterSpec) { formatSheetBatteryChipsetSummary(masterSpec) }
    val candBat = remember(candidateSpec) { formatSheetBatteryChipsetSummary(candidateSpec) }

    val compareRows = remember(masterSpec, candidateSpec, masterDisplay, candDisplay, masterDims, candDims, masterBat, candBat) {
        buildList {
            add(Triple("Display", masterDisplay.first, candDisplay.first))
            if (masterDisplay.second != null || candDisplay.second != null) {
                add(Triple("Res / Hz", masterDisplay.second ?: "—", candDisplay.second ?: "—"))
            }
            if (masterDims != null || candDims != null) {
                add(
                    Triple(
                        "Dimensions",
                        masterDims?.formatShort() ?: "—",
                        candDims?.formatShort() ?: "—"
                    )
                )
            }
            val mNet = masterSpec?.networkSupport?.takeIf { it.isNotBlank() }?.let { raw ->
                if (raw.contains("5G", true)) "5G" else if (raw.contains("LTE", true) || raw.contains("4G", true)) "4G" else raw.take(12)
            }
            val cNet = candidateSpec?.networkSupport?.takeIf { it.isNotBlank() }?.let { raw ->
                if (raw.contains("5G", true)) "5G" else if (raw.contains("LTE", true) || raw.contains("4G", true)) "4G" else raw.take(12)
            }
            if (mNet != null || cNet != null) {
                add(Triple("Network", mNet ?: "—", cNet ?: "—"))
            }
            if (masterBat.first != "—" || candBat.first != "—") {
                add(Triple("Battery / SoC", masterBat.first, candBat.first))
            }
            val mCutout = masterSpec?.formattedCutoutLabel()?.takeIf { it.isNotBlank() }
            val cCutout = candidateSpec?.formattedCutoutLabel()?.takeIf { it.isNotBlank() }
            if (mCutout != null || cCutout != null) {
                add(Triple("Cutout", mCutout ?: "—", cCutout ?: "—"))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sheet_compare_view"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("sheet_compare_back_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to specs",
                    tint = titleColor
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Spec Comparison",
                    style = sheetTextStyle(17f, FontWeight.Bold, titleColor)
                )
                Text(
                    text = "${sparePart.label} • $fitLabel",
                    style = sheetTextStyle(11.5f, FontWeight.SemiBold, fitColor)
                )
            }
        }

        // Side-by-side device headers
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(cardBg)
                    .border(1.dp, borderColor, RoundedCornerShape(14.dp))
                    .padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SheetWhiteFramedImage(
                    imageUrl = masterSpec?.imageUrl,
                    contentDescription = masterModel,
                    isTablet = masterSpec?.isTablet() == true,
                    fallbackPart = sparePart
                )
                Text(
                    text = masterModel,
                    style = sheetTextStyle(12f, FontWeight.Bold, titleColor),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Target",
                    style = sheetTextStyle(10f, FontWeight.SemiBold, mutedColor)
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(cardBg)
                    .border(1.dp, SheetRoyalBlue.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SheetWhiteFramedImage(
                    imageUrl = candidateSpec?.imageUrl,
                    contentDescription = candidateModel,
                    isTablet = candidateSpec?.isTablet() == true,
                    fallbackPart = sparePart
                )
                Text(
                    text = candidateModel,
                    style = sheetTextStyle(12f, FontWeight.Bold, titleColor),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Match",
                    style = sheetTextStyle(10f, FontWeight.SemiBold, if (colors.isDark) Color(0xFF93C5FD) else SheetRoyalBlue)
                )
            }
        }

        if (dimsDelta != null) {
            val deltaColor = if (dimsDelta.second) emeraldFg else amberFg
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = deltaColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, deltaColor.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (dimsDelta.second) "Close body match • ${dimsDelta.first}" else "Size difference • ${dimsDelta.first}",
                    style = sheetTextStyle(11.5f, FontWeight.SemiBold, deltaColor, tabular = true),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(cardBg)
                .border(1.dp, borderColor, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            compareRows.forEachIndexed { idx, (label, left, right) ->
                val same = left != "—" && left.equals(right, ignoreCase = true)
                val diff = left != "—" && right != "—" && !same
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = label,
                        style = sheetTextStyle(10.5f, FontWeight.SemiBold, mutedColor)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = left,
                            style = sheetTextStyle(12f, FontWeight.SemiBold, titleColor, tabular = true),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = right,
                            style = sheetTextStyle(
                                12f,
                                FontWeight.SemiBold,
                                when {
                                    same -> emeraldFg
                                    diff -> amberFg
                                    else -> titleColor
                                },
                                tabular = true
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (idx < compareRows.lastIndex) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                                .height(0.8.dp)
                                .background(borderColor.copy(alpha = 0.6f))
                        )
                    }
                }
            }
        }

        OutlinedButton(
            onClick = onBack,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text(
                text = "Done Comparing",
                style = sheetTextStyle(13.5f, FontWeight.SemiBold, titleColor)
            )
        }
    }
}

@Composable
private fun SheetWhiteFramedImage(
    imageUrl: String?,
    contentDescription: String,
    isTablet: Boolean,
    fallbackPart: SparePartType
) {
    val context = LocalContext.current
    val safeUrl = imageUrl?.trim()?.takeIf { GsmArenaRepository.isTrustedDeviceImageUrl(it) }
    val shape = RoundedCornerShape(14.dp)
    val coverFallbackRes = when (fallbackPart) {
        SparePartType.FLIP_COVER -> R.drawable.img_flip_cover
        SparePartType.BACK_COVER -> R.drawable.img_back_cover
        else -> null
    }

    Box(
        modifier = Modifier
            .size(width = 84.dp, height = 108.dp)
            .clip(shape)
            .background(Color.White)
            .border(1.dp, Color(0xFFE2E8F0), shape)
            .padding(6.dp),
        contentAlignment = Alignment.Center
    ) {
        if (safeUrl != null) {
            val request = remember(safeUrl) {
                ImageRequest.Builder(context)
                    .data(safeUrl)
                    .size(240, 320)
                    .addHeader("User-Agent", GsmArenaRepository.userAgentForImageUrl(safeUrl))
                    .addHeader("Referer", GsmArenaRepository.refererForImageUrl(safeUrl))
                    .crossfade(160)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build()
            }
            SubcomposeAsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
                loading = {
                    val transition = rememberInfiniteTransition(label = "sheet_img_shimmer")
                    val shift by transition.animateFloat(
                        initialValue = 0f,
                        targetValue = 400f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(1000, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "sheet_img_shift"
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(Color(0xFFF1F5F9), Color(0xFFE2E8F0), Color(0xFFF1F5F9)),
                                    start = Offset(shift - 120f, 0f),
                                    end = Offset(shift + 120f, 120f)
                                )
                            )
                    )
                },
                error = {
                    SheetFallbackImage(coverFallbackRes, contentDescription, isTablet)
                }
            )
        } else {
            SheetFallbackImage(coverFallbackRes, contentDescription, isTablet)
        }
    }
}

@Composable
private fun SheetFallbackImage(
    coverFallbackRes: Int?,
    contentDescription: String,
    isTablet: Boolean
) {
    if (coverFallbackRes != null) {
        Image(
            painter = painterResource(id = coverFallbackRes),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
    } else {
        Icon(
            imageVector = if (isTablet) Icons.Default.TabletAndroid else Icons.Default.Smartphone,
            contentDescription = contentDescription,
            tint = Color(0xFF475569),
            modifier = Modifier.size(38.dp)
        )
    }
}

@Composable
private fun SheetInlineShimmerBar() {
    val transition = rememberInfiniteTransition(label = "sheet_inline_shimmer")
    val shift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sheet_inline_shift"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(3.dp)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF1E293B), Color(0xFF3B82F6), Color(0xFF1E293B)),
                    start = Offset(shift - 250f, 0f),
                    end = Offset(shift + 250f, 0f)
                )
            )
    )
}

@Composable
private fun SheetSpecCell(
    icon: ImageVector,
    label: String,
    value: String,
    subline: String? = null,
    sublineColor: Color? = null,
    sublineIcon: ImageVector? = null,
    valueColor: Color? = null,
    isLoading: Boolean = false,
    cardBg: Color,
    borderColor: Color,
    titleColor: Color,
    mutedColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = mutedColor,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = sheetTextStyle(11f, FontWeight.Medium, mutedColor),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isLoading) {
            val transition = rememberInfiniteTransition(label = "spec_cell_shimmer")
            val shift by transition.animateFloat(
                initialValue = 0f,
                targetValue = 300f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "spec_cell_shift"
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.75f)
                    .height(15.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF1A2540), Color(0xFF28385C), Color(0xFF1A2540)),
                            start = Offset(shift - 120f, 0f),
                            end = Offset(shift + 120f, 0f)
                        )
                    )
            )
        } else {
            Text(
                text = value,
                style = sheetTextStyle(13.5f, FontWeight.SemiBold, valueColor ?: titleColor, tabular = true),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (!subline.isNullOrBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (sublineIcon != null) {
                    Icon(
                        imageVector = sublineIcon,
                        contentDescription = null,
                        tint = sublineColor ?: mutedColor,
                        modifier = Modifier.size(11.dp)
                    )
                }
                Text(
                    text = subline,
                    style = sheetTextStyle(10.5f, FontWeight.Medium, sublineColor ?: mutedColor, tabular = true),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
