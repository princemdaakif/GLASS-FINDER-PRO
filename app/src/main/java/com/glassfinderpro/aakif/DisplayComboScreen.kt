package com.glassfinderpro.aakif

import android.content.Intent
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.glassfinderpro.aakif.ui.NeoDivider
import com.glassfinderpro.aakif.ui.PremiumGradientCard
import com.glassfinderpro.aakif.ui.PremiumPrimaryButton
import com.glassfinderpro.aakif.ui.theme.InterFontFamily
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import com.glassfinderpro.aakif.ui.theme.PremiumCardBorder
import com.glassfinderpro.aakif.ui.theme.PremiumTileBottom
import com.glassfinderpro.aakif.ui.theme.PremiumTileTop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

private val PRIMARY_SPARE_PARTS = listOf(
    SparePartType.DISPLAY,
    SparePartType.BATTERY,
    SparePartType.CC_BOARD,
    SparePartType.MIDDLE_FRAME,
    SparePartType.SIM_TRAY,
    SparePartType.RINGER
)

private val EXTRA_SPARE_PARTS = listOf(
    SparePartType.SPEAKER,
    SparePartType.BACK_PANEL,
    SparePartType.CAMERA_GLASS,
    SparePartType.POWER_FLEX
)

private val COVER_PARTS = listOf(
    SparePartType.BACK_COVER,
    SparePartType.FLIP_COVER
)

@Immutable
private enum class DisplayComboTab {
    SEARCH,
    HISTORY
}

@Immutable
private enum class HistoryPartFilter(
    val id: String,
    val label: String,
    val group: PartGroup? = null
) {
    ALL("ALL", "All", null),
    DISPLAY("DISPLAY", "Display", PartGroup.SPARE_PART),
    TOUCH_FOLDER("TOUCH_GLASS", "Touch / Folder", PartGroup.SPARE_PART),
    BATTERY("BATTERY", "Battery", PartGroup.SPARE_PART),
    CC_BOARD("CC_BOARD", "CC Board", PartGroup.SPARE_PART),
    MIDDLE_FRAME("MIDDLE_FRAME", "Middle Frame", PartGroup.SPARE_PART),
    SIM_TRAY("SIM_TRAY", "SIM Tray", PartGroup.SPARE_PART),
    RINGER("RINGER", "Ringer", PartGroup.SPARE_PART),
    SPEAKER("SPEAKER", "Speaker", PartGroup.SPARE_PART),
    BACK_PANEL("BACK_PANEL", "Back Panel", PartGroup.SPARE_PART),
    CAMERA_GLASS("CAMERA_GLASS", "Cam Glass", PartGroup.SPARE_PART),
    POWER_FLEX("POWER_FLEX", "Flex", PartGroup.SPARE_PART),
    BACK_COVER("BACK_COVER", "Back Cover", PartGroup.COVER),
    FLIP_COVER("FLIP_COVER", "Flip Cover", PartGroup.COVER);

    fun matches(entity: DisplayComboEntity): Boolean {
        val raw = entity.partType.trim().uppercase(Locale.US)
        return when (this) {
            ALL -> true
            DISPLAY -> raw == "DISPLAY" || raw == "DISPLAY_COMBO"
            TOUCH_FOLDER -> raw == "TOUCH_GLASS"
            CC_BOARD -> raw == "CC_BOARD" || raw == "CHARGING_BOARD"
            else -> raw == id
        }
    }

    companion object {
        fun filtersForGroup(partGroup: PartGroup): List<HistoryPartFilter> =
            entries.filter { it.group == null || it.group == partGroup }
    }
}

@Immutable
private enum class ResultsViewMode(val label: String, val icon: ImageVector) {
    COMPARE("Compare", Icons.Default.CompareArrows),
    GRID("Grid", Icons.Default.GridView),
    IMAGE("Image", Icons.Default.Image),
    TABLE("Table", Icons.Default.TableChart)
}

@Immutable
private enum class CompatibleModelFilter(val label: String) {
    ALL("All"),
    SAME_BRAND("Same Brand"),
    SIBLING("Sibling"),
    CROSS_BRAND("Cross-Brand"),
    DIRECT("Direct"),
    UNIVERSAL("Universal"),
    VERIFY_IC("Verify IC"),
    VERIFY_CUTOUT("Verify Cutout"),
    MATCHING_SPECS("Exact Specs"),
    EXACT_BODY("Exact Body"),
    SIZE_MISMATCH("Size Mismatch"),
    INDIA("India"),
    GLOBAL("Global")
}

@Immutable
internal data class BodyDimensionsMm(
    val heightMm: Double,
    val widthMm: Double,
    val thicknessMm: Double? = null
) {
    fun formatShort(): String = if (thicknessMm != null && thicknessMm > 0.0) {
        String.format(Locale.US, "%.1f×%.1f×%.1f mm", heightMm, widthMm, thicknessMm)
    } else {
        String.format(Locale.US, "%.1f×%.1f mm", heightMm, widthMm)
    }

    fun formatCompactNoUnit(): String = if (thicknessMm != null && thicknessMm > 0.0) {
        String.format(Locale.US, "%.1f×%.1f×%.1f", heightMm, widthMm, thicknessMm)
    } else {
        String.format(Locale.US, "%.1f×%.1f", heightMm, widthMm)
    }
}

private val DIMENSIONS_3D_REGEX = Regex("""(\d{2,3}(?:\.\d+)?)\s*[x×]\s*(\d{2,3}(?:\.\d+)?)\s*[x×]\s*(\d{1,2}(?:\.\d+)?)""")
private val DIMENSIONS_2D_REGEX = Regex("""(\d{2,3}(?:\.\d+)?)\s*[x×]\s*(\d{2,3}(?:\.\d+)?)""")

internal fun parseDimensionsMm(raw: String?): BodyDimensionsMm? {
    val clean = raw?.trim().orEmpty()
    if (clean.isEmpty()) return null
    DIMENSIONS_3D_REGEX.find(clean)?.let { m ->
        val h = m.groupValues[1].toDoubleOrNull() ?: return@let
        val w = m.groupValues[2].toDoubleOrNull() ?: return@let
        val t = m.groupValues[3].toDoubleOrNull()
        if (h in 100.0..360.0 && w in 45.0..260.0) {
            return BodyDimensionsMm(h, w, t?.takeIf { it in 4.0..20.0 })
        }
    }
    DIMENSIONS_2D_REGEX.find(clean)?.let { m ->
        val h = m.groupValues[1].toDoubleOrNull() ?: return@let
        val w = m.groupValues[2].toDoubleOrNull() ?: return@let
        if (h in 100.0..360.0 && w in 45.0..260.0) {
            return BodyDimensionsMm(h, w, null)
        }
    }
    return null
}

private fun DeviceSpecEntity.extractBodyDimensionsMm(): BodyDimensionsMm? {
    val h = verifiedHeightMm?.toDouble() ?: heightMm
    val w = verifiedWidthMm?.toDouble() ?: widthMm
    if (h !in 100.0..360.0 || w !in 45.0..260.0) return null
    val t = thicknessMm?.toDouble()?.takeIf { it in 4.0..20.0 }
    return BodyDimensionsMm(heightMm = h, widthMm = w, thicknessMm = t)
}

internal fun hasCoverDimensionMismatch(
    part: SparePartType,
    master: BodyDimensionsMm?,
    candidate: BodyDimensionsMm?
): Boolean {
    if (!part.isCover || master == null || candidate == null) return false
    val hDiff = kotlin.math.abs(candidate.heightMm - master.heightMm)
    val wDiff = kotlin.math.abs(candidate.widthMm - master.widthMm)
    val tDiff = if (master.thicknessMm != null && candidate.thicknessMm != null) {
        kotlin.math.abs(candidate.thicknessMm - master.thicknessMm)
    } else 0.0
    return if (part == SparePartType.FLIP_COVER) {
        hDiff >= 1.2 || wDiff >= 1.0 || tDiff >= 1.2
    } else {
        hDiff >= 0.8 || wDiff >= 0.6 || tDiff >= 0.7
    }
}

/**
 * Flags extreme physical size outliers (e.g. a 4.50" / 133 mm device vs a 6.77" / 163 mm master)
 * when GSMArena specs are available for both devices so unrelated phones move into the
 * dedicated `Size Mismatch` filter instead of polluting `All` / `Cross-Brand` cover grids.
 */
internal fun isExtremeCoverSizeOutlier(
    part: SparePartType,
    masterSpec: DeviceSpecEntity?,
    candidateSpec: DeviceSpecEntity?
): Boolean {
    if (!part.isCover || masterSpec == null || candidateSpec == null) return false
    val masterDims = masterSpec.extractBodyDimensionsMm()
    val candDims = candidateSpec.extractBodyDimensionsMm()
    if (masterDims != null && candDims != null) {
        val hDiff = kotlin.math.abs(candDims.heightMm - masterDims.heightMm)
        val wDiff = kotlin.math.abs(candDims.widthMm - masterDims.widthMm)
        val tDiff = if (masterDims.thicknessMm != null && candDims.thicknessMm != null) {
            kotlin.math.abs(candDims.thicknessMm - masterDims.thicknessMm)
        } else 0.0
        if (hDiff >= 5.0 || wDiff >= 3.5 || tDiff >= 2.5) return true
    }
    val mIn = masterSpec.displayInches
    val cIn = candidateSpec.displayInches
    if (mIn >= 4.0 && cIn >= 3.5 && kotlin.math.abs(cIn - mIn) >= 0.45) {
        return true
    }
    return false
}

private fun normalizeDisplayTech(panel: String?): String? {
    val p = panel?.trim()?.uppercase(Locale.US).orEmpty()
    if (p.isEmpty()) return null
    return when {
        p.contains("AMOLED") || p.contains("OLED") || p.contains("POLED") || p.contains("P-OLED") || p.contains("LTPO") -> "AMOLED"
        p.contains("IPS") || p.contains("LCD") || p.contains("TFT") || p.contains("PLS") || p.contains("LTPS") -> "LCD"
        else -> null
    }
}

private fun hasDisplaySpecMismatch(
    sparePart: SparePartType,
    masterTech: String?,
    masterInches: Double,
    itemTech: String?,
    itemInches: Double
): Boolean {
    if (sparePart != SparePartType.DISPLAY) return false
    val panelMismatch = masterTech != null && itemTech != null && masterTech != itemTech
    val sizeMismatch = masterInches > 0.0 && itemInches > 0.0 && kotlin.math.abs(itemInches - masterInches) >= 0.08
    return panelMismatch || sizeMismatch
}

private fun historyPartBadgeLabel(entity: DisplayComboEntity): String {
    val raw = entity.partType.trim().uppercase(Locale.US)
    if (raw == "TOUCH_GLASS") return "Touch / Folder"
    return SparePartType.fromStoredKey(raw).label
}

private fun partsTextStyle(
    sizeSp: Float,
    weight: FontWeight = FontWeight.Normal,
    color: Color = Color.Unspecified,
    tabular: Boolean = false,
    letterSpacingSp: Float = 0f
) = TextStyle(
    fontFamily = InterFontFamily,
    fontSize = sizeSp.sp,
    fontWeight = weight,
    letterSpacing = letterSpacingSp.sp,
    color = color,
    fontFeatureSettings = if (tabular) "tnum" else null
)

private suspend fun evaluateJsSuspended(webView: WebView, script: String): String? =
    withContext(Dispatchers.Main.immediate) {
        withTimeoutOrNull(900L) {
            suspendCancellableCoroutine { cont ->
                try {
                    webView.evaluateJavascript(script) { raw ->
                        if (cont.isActive) cont.resume(raw)
                    }
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

/**
 * **Spare Parts** — complete always-on 5-prompt Compatibility Finder for **Glass Finder**
 * (*Developed by Mohammed Aakif*).
 *
 * - Clean vertical hierarchy: Tab + Eye Row -> Elevated `SEARCH SPARE PART` card with 3×2
 *   visual part grid + collapsed `More parts` row -> Amber `Before fitting` notice -> Footer.
 * - Zero `Deep 5×` toggle button and zero `Popular Models` clutter on the idle Search tab.
 * - Reusable 2-`WebView` staggered parallel pool (`AiModeWebViewPool`) pre-warmed lazily on the
 *   first idle frame inside Spare Parts, with heavy-asset blocking, two-phase O(1) `350ms` probe +
 *   on-demand extractor, automatic fallback to 1 lane on verification checks, and live streaming
 *   results appearing immediately after Prompt 1 finishes.
 */
@Composable
fun DisplayComboScreen(
    showSnackbar: (String) -> Unit,
    onBackClick: () -> Unit = {},
    embeddedInShell: Boolean = false,
    initialQuery: String? = null,
    initialPart: SparePartType = SparePartType.DISPLAY,
    initialLookupNonce: Int = 0,
    partGroup: PartGroup = PartGroup.SPARE_PART
) {
    val isCoverMode = partGroup == PartGroup.COVER
    val ownerTag = partGroup.name
    val context = LocalContext.current
    val colors = NeoTheme.colors
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    val comboVm: DisplayComboViewModel = viewModel()
    val savedSession = remember(partGroup) {
        if (isCoverMode) comboVm.coversSessionState.value else comboVm.sessionState.value
    }

    val db = remember { AppDatabase.getDatabase(context) }
    val repository = remember { DisplayComboRepository(db.displayComboDao()) }
    val gsmRepo = remember { GsmArenaRepository.getInstance(context) }
    val allHistoryEntities by repository.observeRecent(500).collectAsStateWithLifecycle(initialValue = emptyList())
    val savedHistoryEntities = remember(allHistoryEntities, partGroup) {
        allHistoryEntities.filter { entity ->
            val sp = SparePartType.fromStoredKey(entity.partType)
            sp.group == partGroup
        }
    }

    var activeTab by remember(partGroup) { mutableStateOf(DisplayComboTab.SEARCH) }
    var queryText by remember(partGroup) { mutableStateOf(savedSession.queryText) }
    var isInputFocused by remember(partGroup) { mutableStateOf(false) }
    var selectedPart by remember(partGroup) {
        mutableStateOf(
            if (savedSession.selectedPart.group == partGroup) savedSession.selectedPart
            else if (isCoverMode) SparePartType.BACK_COVER else SparePartType.DISPLAY
        )
    }
    var showMoreParts by remember(partGroup) { mutableStateOf(!isCoverMode && selectedPart in EXTRA_SPARE_PARTS) }
    var activeResult by remember(partGroup) { mutableStateOf(savedSession.activeResult) }
    var activeSources by remember(partGroup) { mutableStateOf(savedSession.activeSources) }
    var activeLookupUrl by remember(partGroup) { mutableStateOf(savedSession.activeLookupUrl) }
    var activeLookupModel by remember(partGroup) { mutableStateOf(savedSession.activeLookupModel) }
    var activeLookupPart by remember(partGroup) {
        mutableStateOf(
            if (savedSession.activeLookupPart.group == partGroup) savedSession.activeLookupPart
            else if (isCoverMode) SparePartType.BACK_COVER else SparePartType.DISPLAY
        )
    }

    // Keep ViewModel session synced for instant tab switches (isolated per Spare Parts vs Covers)
    LaunchedEffect(partGroup, queryText, selectedPart, activeResult, activeSources, activeLookupUrl, activeLookupModel, activeLookupPart) {
        val updateFn: ((DisplayComboSessionSnapshot) -> DisplayComboSessionSnapshot) -> Unit =
            if (isCoverMode) comboVm::updateCoversSession else comboVm::updateSession
        updateFn {
            it.copy(
                queryText = queryText,
                selectedPart = selectedPart,
                activeResult = activeResult,
                activeSources = activeSources,
                activeLookupUrl = activeLookupUrl,
                activeLookupModel = activeLookupModel,
                activeLookupPart = activeLookupPart
            )
        }
    }

    // History tab state
    var historyQuery by remember { mutableStateOf("") }
    var historyFilter by remember { mutableStateOf(HistoryPartFilter.ALL) }
    var showClearAllDialog by remember { mutableStateOf(false) }

    // Real device specs & photos pre-seeded from ViewModel cache
    val deviceSpecs = remember {
        mutableStateMapOf<String, DeviceSpecEntity?>().apply {
            putAll(comboVm.cachedDeviceSpecs)
            comboVm.cachedMissingSpecKeys.forEach { missingKey ->
                putIfAbsent(missingKey, null)
            }
        }
    }
    val fetchingSpecs = remember { mutableStateMapOf<String, Boolean>() }

    // Always-on 5-prompt parallel sweep state
    var sweepJob by remember { mutableStateOf<Job?>(null) }
    var sweepGeneration by remember { mutableIntStateOf(0) }
    var sweepQueue by remember { mutableStateOf<List<SweepRoundSpec>>(emptyList()) }
    var sweepStatuses by remember { mutableStateOf<List<SweepRoundStatus>>(emptyList()) }
    var sweepCompletedRounds by remember { mutableIntStateOf(0) }
    var sweepPausedAtIndex by remember { mutableIntStateOf(-1) }
    var isSweepPaused by remember { mutableStateOf(false) }
    var accumulatedModels by remember { mutableStateOf<List<CompatibleComboModel>>(emptyList()) }
    var accumulatedCodes by remember { mutableStateOf<List<String>>(emptyList()) }
    var accumulatedSources by remember { mutableStateOf<List<String>>(emptyList()) }
    var accumulatedNotes by remember { mutableStateOf<List<String>>(emptyList()) }
    var accumulatedPanelSummary by remember { mutableStateOf("") }
    var accumulatedExcerpt by remember { mutableStateOf("") }

    var isSearching by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Step 1/5 • Finding models…") }
    var needsUserAction by remember { mutableStateOf(false) }
    var userActionBanner by remember { mutableStateOf("") }
    var showCaptchaSheet by remember { mutableStateOf(false) }
    var captchaLaneIndex by remember { mutableIntStateOf(0) }
    var lane0Progress by remember { mutableIntStateOf(0) }
    var lane1Progress by remember { mutableIntStateOf(0) }
    var lookupStartedAtMs by remember { mutableLongStateOf(0L) }
    var lookupElapsedSec by remember { mutableIntStateOf(0) }
    var errorBanner by remember { mutableStateOf<String?>(null) }

    // Idle WebView pre-warm into the root MainActivity hidden host (never on app cold start)
    LaunchedEffect(Unit) {
        delay(180L)
        AiModeWebViewPool.preWarm(context)
    }

    // Wire lane callbacks safely; pooled WebViews stay permanently owned by root AiModeWebViewHost
    DisposableEffect(ownerTag) {
        for (lane in 0..1) {
            AiModeWebViewPool.updateLaneCallbacks(
                laneIndex = lane,
                onProgressChanged = { p ->
                    if (lane == 0) lane0Progress = p else lane1Progress = p
                },
                onPageStarted = { _ -> },
                onPageFinished = { _ -> }
            )
        }
        AiModeWebViewPool.setRenderCrashListener { crashedLane ->
            if (isSearching && AiModeWebViewPool.isOwnedBy(ownerTag)) {
                showSnackbar("Browser lane ${crashedLane + 1} restarted safely.")
            }
        }
        onDispose {
            sweepJob?.cancel()
            sweepJob = null
            if (showCaptchaSheet) {
                AiModeWebViewPool.returnLaneToRootHost(captchaLaneIndex)
                showCaptchaSheet = false
            }
            if (AiModeWebViewPool.isOwnedBy(ownerTag)) {
                AiModeWebViewPool.releaseSweep(ownerTag)
                AiModeWebViewPool.stopAll()
            }
            AiModeWebViewPool.setRenderCrashListener(null)
        }
    }

    // Smooth 1s elapsed timer while sweep runs
    LaunchedEffect(isSearching, isSweepPaused, lookupStartedAtMs) {
        if (!isSearching) return@LaunchedEffect
        while (isSearching) {
            if (!isSweepPaused && lookupStartedAtMs > 0L) {
                lookupElapsedSec = ((System.currentTimeMillis() - lookupStartedAtMs).coerceAtLeast(0L) / 1000L).toInt()
            }
            delay(1_000L)
        }
    }

    // Batch Room hydration (1 SQLite query for all cards) -> bounded Semaphore(4) live fetches
    // Runs progressively as models stream in after Prompt 1!
    LaunchedEffect(activeResult?.modelKey, activeResult?.compatibleModels?.size) {
        val res = activeResult ?: return@LaunchedEffect
        if (res.compatibleModels.isEmpty() && res.displayModel.isBlank()) return@LaunchedEffect
        val targets = buildList {
            add(res.displayModel)
            res.compatibleModels.forEach { add(it.name) }
        }.distinctBy { DisplayComboEngine.normalizeModelKey(it) }

        val uncachedTargets = targets.filter { modelName ->
            val key = DisplayComboEngine.normalizeModelKey(modelName)
            key.length >= 2 && !deviceSpecs.containsKey(key)
        }
        if (uncachedTargets.isEmpty()) return@LaunchedEffect

        val batchLocal = runCatching { gsmRepo.getLocalSpecsBatch(uncachedTargets) }.getOrDefault(emptyMap())
        if (batchLocal.isNotEmpty()) {
            batchLocal.forEach { (k, spec) ->
                deviceSpecs[k] = spec
                comboVm.cachedDeviceSpecs[k] = spec
            }
        }

        val stillMissing = uncachedTargets.filter { modelName ->
            val key = DisplayComboEngine.normalizeModelKey(modelName)
            key.length >= 2 && !deviceSpecs.containsKey(key) && fetchingSpecs[key] != true
        }
        if (stillMissing.isEmpty()) return@LaunchedEffect

        val semaphore = Semaphore(4)
        stillMissing.forEach { modelName ->
            val key = DisplayComboEngine.normalizeModelKey(modelName)
            fetchingSpecs[key] = true
            launch(Dispatchers.IO) {
                semaphore.withPermit {
                    try {
                        val spec = try {
                            runCatching { gsmRepo.getOrFetchDeviceSpec(modelName) }.getOrNull()
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (_: Exception) {
                            null
                        }
                        if (spec != null) {
                            comboVm.cachedDeviceSpecs[key] = spec
                            comboVm.cachedMissingSpecKeys.remove(key)
                        } else {
                            comboVm.cachedMissingSpecKeys.add(key)
                        }
                        withContext(Dispatchers.Main.immediate) {
                            deviceSpecs[key] = spec
                        }
                    } finally {
                        withContext(NonCancellable + Dispatchers.Main.immediate) {
                            fetchingSpecs.remove(key)
                        }
                    }
                }
            }
        }
    }

    fun stopActiveLookup(message: String? = null) {
        sweepGeneration++
        sweepJob?.cancel()
        sweepJob = null
        isSearching = false
        isSweepPaused = false
        needsUserAction = false
        userActionBanner = ""
        lane0Progress = 0
        lane1Progress = 0
        sweepQueue = emptyList()
        sweepStatuses = emptyList()
        sweepCompletedRounds = 0
        sweepPausedAtIndex = -1
        if (showCaptchaSheet) {
            AiModeWebViewPool.returnLaneToRootHost(captchaLaneIndex)
            showCaptchaSheet = false
        }
        if (AiModeWebViewPool.isOwnedBy(ownerTag)) {
            AiModeWebViewPool.releaseSweep(ownerTag)
            AiModeWebViewPool.stopAll()
        }
        if (message != null) showSnackbar(message)
    }

    val hasInternalBackStack = showCaptchaSheet || activeTab == DisplayComboTab.HISTORY || activeResult != null
    BackHandler(enabled = !embeddedInShell || hasInternalBackStack) {
        when {
            showCaptchaSheet -> {
                AiModeWebViewPool.returnLaneToRootHost(captchaLaneIndex)
                showCaptchaSheet = false
            }
            activeTab == DisplayComboTab.HISTORY -> activeTab = DisplayComboTab.SEARCH
            embeddedInShell && activeResult != null -> {
                stopActiveLookup()
                activeResult = null
                activeSources = emptyList()
                errorBanner = null
            }
            else -> onBackClick()
        }
    }

    fun buildLiveResultSnapshot(
        model: String,
        targetPart: SparePartType,
        completed: Int,
        total: Int,
        sourceUrl: String
    ): DisplayComboResult = DisplayComboResult(
        modelKey = model,
        displayModel = model,
        partType = ComboPartType.fromSparePart(targetPart),
        panelSummary = accumulatedPanelSummary,
        compatibleModels = accumulatedModels,
        partCodes = accumulatedCodes,
        notes = accumulatedNotes.distinct().take(2).joinToString("\n"),
        rawExcerpt = accumulatedExcerpt.take(8000),
        sourceUrl = sourceUrl,
        updatedAtMs = System.currentTimeMillis(),
        fromCache = false,
        sparePart = targetPart,
        sweepMode = SweepMode.DEEP,
        promptsCompleted = completed.coerceAtLeast(1),
        promptsTotal = total.coerceAtLeast(1)
    )

    fun mergeExtractedResultIntoAccumulator(
        parsed: DisplayComboResult,
        payloadSources: List<String>,
        roundSpec: SweepRoundSpec?
    ): Pair<Int, Int> {
        if (parsed.compatibleModels.isNotEmpty()) {
            accumulatedModels = DisplayComboEngine.mergeCompatibleModelLists(
                existing = accumulatedModels,
                incoming = parsed.compatibleModels,
                incrementHitForSameRound = true
            )
        }
        if (parsed.partCodes.isNotEmpty()) {
            accumulatedCodes = (accumulatedCodes + parsed.partCodes)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinctBy { it.uppercase(Locale.US) }
                .take(16)
        }
        if (payloadSources.isNotEmpty()) {
            accumulatedSources = (accumulatedSources + payloadSources).distinct().take(30)
        }
        if (parsed.notes.isNotBlank()) {
            val newNotes = parsed.notes.lineSequence()
                .map { it.trim() }
                .filter { DisplayComboParser.isGenuineTechnicianNote(it, isCoverPart = activeLookupPart.isCover) }
                .toList()
            if (newNotes.isNotEmpty()) {
                accumulatedNotes = (accumulatedNotes + newNotes).distinct().take(2)
            }
        }
        if (accumulatedPanelSummary.isBlank() && parsed.panelSummary.isNotBlank()) {
            accumulatedPanelSummary = parsed.panelSummary
        }
        if (parsed.rawExcerpt.isNotBlank()) {
            val sectionHeader = roundSpec?.let { "[${it.label}]" }.orEmpty()
            val combined = buildString {
                if (accumulatedExcerpt.isNotBlank()) {
                    append(accumulatedExcerpt)
                    append("\n\n")
                }
                if (sectionHeader.isNotBlank()) appendLine(sectionHeader)
                append(parsed.rawExcerpt)
            }
            accumulatedExcerpt = combined.take(8000)
        }
        return parsed.compatibleModels.size to parsed.partCodes.size
    }

    suspend fun mergeParsedRoundIntoAccumulator(
        payload: AiModeExtractionPayload,
        roundSpec: SweepRoundSpec?,
        targetModel: String,
        targetPart: SparePartType,
        currentUrl: String,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<Int, Int> {
        val parsed = withContext(Dispatchers.Default) {
            DisplayComboParser.extractComboResultForPart(
                rawText = payload.text,
                queryModel = targetModel,
                sparePart = targetPart,
                sourceUrl = currentUrl,
                bullets = payload.bullets,
                bulletItems = payload.bulletItems,
                timestampMs = nowMs,
                defaultTierTag = roundSpec?.defaultTierTag
            )
        }
        return mergeExtractedResultIntoAccumulator(
            parsed = parsed,
            payloadSources = payload.sources,
            roundSpec = roundSpec
        )
    }

    fun mergeRoundIntoAccumulator(
        payload: AiModeExtractionPayload,
        roundSpec: SweepRoundSpec?,
        targetModel: String,
        targetPart: SparePartType,
        currentUrl: String,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<Int, Int> {
        val parsed = DisplayComboParser.extractComboResultForPart(
            rawText = payload.text,
            queryModel = targetModel,
            sparePart = targetPart,
            sourceUrl = currentUrl,
            bullets = payload.bullets,
            bulletItems = payload.bulletItems,
            timestampMs = nowMs,
            defaultTierTag = roundSpec?.defaultTierTag
        )
        return mergeExtractedResultIntoAccumulator(
            parsed = parsed,
            payloadSources = payload.sources,
            roundSpec = roundSpec
        )
    }

    fun commitSweepResults(
        isPartialStop: Boolean,
        customToast: String? = null
    ) {
        val model = activeLookupModel.ifBlank { DisplayComboEngine.normalizeModelKey(queryText) }
        val targetPart = activeLookupPart
        val completed = sweepCompletedRounds.coerceAtLeast(
            if (accumulatedModels.isNotEmpty() || accumulatedCodes.isNotEmpty()) 1 else 0
        )
        val total = sweepQueue.size.coerceAtLeast(1)
        val finalResult = buildLiveResultSnapshot(
            model = model,
            targetPart = targetPart,
            completed = completed,
            total = total,
            sourceUrl = AiModeWebViewPool.getLane(captchaLaneIndex)?.url ?: activeLookupUrl.orEmpty()
        )

        sweepGeneration++
        sweepJob?.cancel()
        sweepJob = null
        if (showCaptchaSheet) {
            AiModeWebViewPool.returnLaneToRootHost(captchaLaneIndex)
            showCaptchaSheet = false
        }
        AiModeWebViewPool.releaseSweep(ownerTag)
        AiModeWebViewPool.stopAll()
        isSearching = false
        isSweepPaused = false
        needsUserAction = false
        userActionBanner = ""
        activeTab = DisplayComboTab.SEARCH
        errorBanner = null
        activeResult = finalResult
        activeSources = accumulatedSources
        focusManager.clearFocus()
        keyboard?.hide()

        val hasRealModels = finalResult.compatibleModels.isNotEmpty()
        val hasPartCodes = finalResult.partCodes.isNotEmpty()
        if (hasRealModels || hasPartCodes) {
            scope.launch {
                // Never overwrite a good cached model list with a 0-model result
                if (hasRealModels) {
                    repository.savePartResult(finalResult)
                } else {
                    val existing = repository.getCachedForPart(model, targetPart)
                    if (existing == null || existing.compatibleModels.isEmpty()) {
                        repository.savePartResult(finalResult)
                    }
                }
            }
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }

        val toastMsg = customToast ?: when {
            isPartialStop && hasRealModels ->
                "Showing ${finalResult.compatibleModels.size} models ($completed/$total steps)"
            hasRealModels && hasPartCodes ->
                "Found ${finalResult.compatibleModels.size} models • ${finalResult.partCodes.size} ${if (finalResult.partCodes.size == 1) "code" else "codes"}"
            hasRealModels ->
                "Found ${finalResult.compatibleModels.size} matching ${targetPart.label.lowercase(Locale.US)} models"
            hasPartCodes ->
                "Found OEM code ${finalResult.partCodes.first()} — tap to search matches"
            else ->
                "No verified cross-compatible ${targetPart.label.lowercase(Locale.US)} models found yet"
        }
        showSnackbar(toastMsg)
    }

    /**
     * Launches the single persistent pooled `WebView` sequential **8–10 prompt max-recall ladder**
     * starting from [startIndices]:
     * - Always runs Prompts 1–7.
     * - Runs Prompt 8 (`Site Search` fallback) automatically when merged models `< 10`.
     * - Dynamically appends up to 2 `Code-Pivot` rounds (Prompts 9–10) when unique hardware codes are found.
     * - Flushes cookies after every successful prompt and paces with jittered `850..1450 ms` delays.
     */
    fun launchSweepFromQueue(
        gen: Int,
        plan: List<SweepRoundSpec>,
        startIndices: List<Int>,
        model: String,
        targetPart: SparePartType,
        reuseCurrentPageFirstForRound: Int? = null
    ) {
        val dynamicPlan = plan.toMutableList()
        val pendingQueue = ArrayDeque(startIndices)
        val pivotedCodes = dynamicPlan.mapNotNull { it.pivotCode?.uppercase(Locale.US) }.toMutableSet()
        var dynamicPivotsAdded = dynamicPlan.count { it.isCodePivot && it.index >= 8 }
        var completedCount = sweepCompletedRounds
        val isSingleCodeOnlyPlan = dynamicPlan.size == 1 && dynamicPlan.first().isCodePivot

        sweepJob?.cancel()
        sweepJob = scope.launch {
            try {
                var handledCount = 0
                val laneIdx = 0
                while (isActive && sweepGeneration == gen && pendingQueue.isNotEmpty()) {
                    val roundIdx = pendingQueue.removeFirst()
                    if (roundIdx !in dynamicPlan.indices) continue
                    val roundSpec = dynamicPlan[roundIdx]

                    // Prompt 8 (Site Search Fallback): auto-run ONLY when merged models < 10
                    if (roundSpec.isSiteFallback &&
                        accumulatedModels.size >= DisplayComboEngine.LOW_RECALL_SITE_FALLBACK_THRESHOLD
                    ) {
                        completedCount++
                        sweepCompletedRounds = completedCount
                        sweepStatuses = sweepStatuses.mapIndexed { i, st ->
                            if (i == roundIdx) SweepRoundStatus.DONE_EMPTY else st
                        }
                        continue
                    }

                    val wv = withContext(Dispatchers.Main.immediate) {
                        AiModeWebViewPool.acquireOrCreate(context, laneIdx)
                    } ?: break

                    val shouldReuseCurrentPage = reuseCurrentPageFirstForRound == roundIdx && handledCount == 0
                    if (handledCount > 0) {
                        val jitterDelay = DisplayComboEngine.nextJitteredPacingDelayMs()
                        delay(jitterDelay)
                        if (!isActive || sweepGeneration != gen) break
                    }
                    handledCount++

                    val url = DisplayComboEngine.buildSearchPromptUrl(roundSpec.prompt)
                    sweepStatuses = sweepStatuses.mapIndexed { i, st ->
                        if (i == roundIdx) SweepRoundStatus.RUNNING else st
                    }
                    activeLookupUrl = url
                    statusText = if (dynamicPlan.size > 1) {
                        "Step ${(completedCount + 1).coerceAtMost(dynamicPlan.size)}/${dynamicPlan.size} • ${roundSpec.label}"
                    } else {
                        roundSpec.label
                    }
                    lane0Progress = 12

                    // If user just solved CAPTCHA on this WebView, check whether Google already
                    // redirected to the AI Mode results page before reloading.
                    var needsLoadUrl = true
                    if (shouldReuseCurrentPage) {
                        val rawReuse = evaluateJsSuspended(wv, DisplayComboEngine.buildLightProbeJs())
                        val reuseProbe = withContext(Dispatchers.Default) {
                            DisplayComboEngine.parseProbePayload(rawReuse)
                        }
                        val currentHref = withContext(Dispatchers.Main.immediate) {
                            wv.url.orEmpty().lowercase(Locale.US)
                        }
                        if (!reuseProbe.blocked && currentHref.contains("/search?") && !currentHref.contains("/sorry/")) {
                            needsLoadUrl = false
                        }
                    }
                    if (needsLoadUrl) {
                        withContext(Dispatchers.Main.immediate) {
                            try {
                                wv.loadUrl(url)
                            } catch (_: Exception) {
                            }
                        }
                    }

                    val roundStart = System.currentTimeMillis()
                    var lastLen = -1
                    var lenStableTicks = 0
                    var barStableTicks = 0
                    var lastPayload: AiModeExtractionPayload? = null
                    var hitBlock = false
                    var blockReason = ""

                    delay(DisplayComboEngine.PROBE_INTERVAL_MS)
                    while (isActive && sweepGeneration == gen) {
                        val elapsed = (System.currentTimeMillis() - roundStart).coerceAtLeast(0L)
                        lane0Progress = (12 + ((elapsed * 82L) / DisplayComboEngine.PER_PROMPT_TIMEOUT_MS).toInt()).coerceIn(12, 95)
                        if (elapsed >= DisplayComboEngine.PER_PROMPT_TIMEOUT_MS) break

                        // Phase A: lightweight 400ms probe
                        val rawProbe = evaluateJsSuspended(wv, DisplayComboEngine.buildLightProbeJs())
                        if (!isActive || sweepGeneration != gen) break
                        val probe = withContext(Dispatchers.Default) {
                            DisplayComboEngine.parseProbePayload(rawProbe)
                        }

                        if (probe.blocked) {
                            hitBlock = true
                            blockReason = probe.blockReason
                            break
                        }

                        if (probe.len > 0 && probe.len == lastLen) {
                            lenStableTicks++
                        } else {
                            lastLen = probe.len
                            lenStableTicks = if (probe.len > 0) 1 else 0
                        }
                        if (probe.hasBar) barStableTicks++ else barStableTicks = 0

                        val shouldExtractNow = probe.hasBar || probe.noData || (probe.len > 40 && lenStableTicks >= 2)
                        if (shouldExtractNow) {
                            // Phase B: full multi-format DOM parse on Dispatchers.Default
                            val rawExtract = evaluateJsSuspended(wv, DisplayComboEngine.buildExtractionJs())
                            if (!isActive || sweepGeneration != gen) break
                            val payload = withContext(Dispatchers.Default) {
                                DisplayComboEngine.parseJsPayloadDetailed(rawExtract)
                            }
                            if (payload.blocked) {
                                hitBlock = true
                                blockReason = payload.blockReason
                                break
                            }
                            if (payload.bullets.isNotEmpty() || payload.noDataMessage || payload.hasFeedbackBar || payload.text.length >= 40) {
                                lastPayload = payload
                            }
                            if ((probe.hasBar && barStableTicks >= 1) || payload.noDataMessage) {
                                break
                            }
                        }

                        delay(DisplayComboEngine.PROBE_INTERVAL_MS)
                    }

                    if (hitBlock) {
                        AiModeWebViewPool.markCaptchaTriggered()
                        sweepPausedAtIndex = roundIdx
                        isSweepPaused = true
                        needsUserAction = true
                        captchaLaneIndex = laneIdx
                        showCaptchaSheet = true
                        userActionBanner = if (blockReason == "consent") {
                            "Accept consent below to continue automatically."
                        } else {
                            "Verify below — remaining steps resume automatically once done."
                        }
                        statusText = if (blockReason == "consent") "Paused for consent" else "Paused for verification"
                        sweepStatuses = sweepStatuses.mapIndexed { i, st ->
                            if (i == roundIdx) SweepRoundStatus.PAUSED_BLOCKED else st
                        }
                        return@launch
                    }

                    if (!isActive || sweepGeneration != gen) return@launch

                    // Final extraction safety pass if probe timed out before Phase B completed
                    if (lastPayload == null) {
                        val finalRaw = evaluateJsSuspended(wv, DisplayComboEngine.buildExtractionJs())
                        val finalPayload = withContext(Dispatchers.Default) {
                            DisplayComboEngine.parseJsPayloadDetailed(finalRaw)
                        }
                        if (finalPayload.bullets.isNotEmpty() || finalPayload.text.length >= 20) {
                            lastPayload = finalPayload
                        }
                    }

                    // Persist session cookies after every successful prompt
                    AiModeWebViewPool.flushCookies()

                    val currentUrl = withContext(Dispatchers.Main.immediate) { wv.url ?: url }
                    var gainedInRound = false
                    val prevModels = accumulatedModels.size
                    val roundPayload = lastPayload
                    if (roundPayload != null) {
                        val (rm, rc) = mergeParsedRoundIntoAccumulator(
                            payload = roundPayload,
                            roundSpec = roundSpec,
                            targetModel = model,
                            targetPart = targetPart,
                            currentUrl = currentUrl
                        )
                        gainedInRound = (accumulatedModels.size > prevModels) || (rm > 0 || rc > 0)
                    }

                    // Dynamic Code-Pivot #1 & #2 (Prompts 9–10 max) when unique hardware codes are found
                    if (!isSingleCodeOnlyPlan && dynamicPivotsAdded < DisplayComboEngine.MAX_DYNAMIC_CODE_PIVOTS && dynamicPlan.size < 10) {
                        val nextCode = DisplayComboEngine.selectTopCodePivot(
                            codes = accumulatedCodes,
                            alreadyPivoted = pivotedCodes,
                            queryModel = model,
                            partType = targetPart
                        )
                        if (nextCode != null) {
                            pivotedCodes.add(nextCode.uppercase(Locale.US))
                            val newSpec = DisplayComboEngine.buildCodePivotRoundSpec(
                                code = nextCode,
                                partType = targetPart,
                                index = dynamicPlan.size
                            )
                            dynamicPlan.add(newSpec)
                            pendingQueue.addLast(newSpec.index)
                            sweepQueue = dynamicPlan.toList()
                            sweepStatuses = sweepStatuses + SweepRoundStatus.PENDING
                            dynamicPivotsAdded++
                        }
                    }

                    completedCount++
                    sweepCompletedRounds = completedCount
                    sweepStatuses = sweepStatuses.mapIndexed { i, st ->
                        if (i == roundIdx) {
                            if (gainedInRound) SweepRoundStatus.DONE_WITH_MODELS else SweepRoundStatus.DONE_EMPTY
                        } else st
                    }
                    // Stream results live immediately after Prompt 1 finishes!
                    if (accumulatedModels.isNotEmpty() || accumulatedCodes.isNotEmpty()) {
                        activeResult = buildLiveResultSnapshot(
                            model = model,
                            targetPart = targetPart,
                            completed = completedCount,
                            total = dynamicPlan.size,
                            sourceUrl = currentUrl
                        )
                        activeSources = accumulatedSources
                    }
                    statusText = if (pendingQueue.isNotEmpty()) {
                        val nextSpec = dynamicPlan.getOrNull(pendingQueue.first())
                        "Step ${(completedCount + 1).coerceAtMost(dynamicPlan.size)}/${dynamicPlan.size} • ${nextSpec?.label ?: "Finding models…"}"
                    } else {
                        "Finalizing ${accumulatedModels.size} models…"
                    }
                }

                if (sweepGeneration == gen && isActive && !isSweepPaused) {
                    commitSweepResults(isPartialStop = false)
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun triggerLiveLookup(
        rawModel: String,
        partType: SparePartType,
        isCodeLookup: Boolean = false
    ) {
        val normalized = DisplayComboEngine.normalizeModelKey(rawModel)
        if (normalized.length < 2) return
        val effectiveIsCode = isCodeLookup || DisplayComboParser.looksLikePartCode(normalized)
        val plan = if (effectiveIsCode) {
            DisplayComboEngine.buildSweepPlan(normalized, partType, SweepMode.QUICK)
        } else {
            DisplayComboEngine.buildAlwaysOnSweepPlan(normalized, partType)
        }
        if (plan.isEmpty()) return

        sweepGeneration++
        val myGen = sweepGeneration
        sweepJob?.cancel()
        sweepJob = null
        AiModeWebViewPool.claimSweep(ownerTag) {
            sweepGeneration++
            sweepJob?.cancel()
            sweepJob = null
            isSearching = false
            isSweepPaused = false
            needsUserAction = false
            userActionBanner = ""
            lane0Progress = 0
            lane1Progress = 0
        }
        AiModeWebViewPool.resetConcurrency()

        val nowMs = System.currentTimeMillis()
        activeTab = DisplayComboTab.SEARCH
        activeResult = null
        activeSources = emptyList()
        if (showCaptchaSheet) {
            AiModeWebViewPool.returnLaneToRootHost(captchaLaneIndex)
            showCaptchaSheet = false
        }
        captchaLaneIndex = 0
        focusManager.clearFocus()
        keyboard?.hide()

        accumulatedModels = emptyList()
        accumulatedCodes = emptyList()
        accumulatedSources = emptyList()
        accumulatedNotes = emptyList()
        accumulatedPanelSummary = ""
        accumulatedExcerpt = ""

        sweepQueue = plan
        sweepCompletedRounds = 0
        sweepPausedAtIndex = -1
        sweepStatuses = plan.indices.map { SweepRoundStatus.PENDING }
        isSweepPaused = false

        activeLookupModel = normalized
        activeLookupPart = partType
        activeLookupUrl = DisplayComboEngine.buildSearchPromptUrl(plan.first().prompt)
        errorBanner = null
        needsUserAction = false
        userActionBanner = ""
        isSearching = true
        statusText = if (plan.size > 1) {
            "Step 1/${plan.size} • Finding models…"
        } else {
            "Searching matches for code $normalized…"
        }
        lookupStartedAtMs = nowMs
        lookupElapsedSec = 0
        lane0Progress = 10
        lane1Progress = 0

        launchSweepFromQueue(
            gen = myGen,
            plan = plan,
            startIndices = plan.indices.toList(),
            model = normalized,
            targetPart = partType
        )
    }

    fun resumeSweepAfterPause() {
        val plan = sweepQueue
        if (plan.isEmpty()) return
        val pausedRound = sweepPausedAtIndex.takeIf { it in plan.indices }
        val remaining = buildList {
            if (pausedRound != null) add(pausedRound)
            sweepStatuses.forEachIndexed { idx, st ->
                if (st == SweepRoundStatus.PENDING && idx != pausedRound) add(idx)
            }
        }
        AiModeWebViewPool.markCaptchaSolved()
        if (remaining.isEmpty()) {
            commitSweepResults(isPartialStop = false)
            return
        }
        isSweepPaused = false
        needsUserAction = false
        userActionBanner = ""
        if (showCaptchaSheet) {
            AiModeWebViewPool.returnLaneToRootHost(captchaLaneIndex)
            showCaptchaSheet = false
        }
        sweepGeneration++
        val myGen = sweepGeneration
        statusText = "Step ${(sweepCompletedRounds + 1).coerceAtMost(plan.size)}/${plan.size} • Resuming…"
        launchSweepFromQueue(
            gen = myGen,
            plan = plan,
            startIndices = remaining,
            model = activeLookupModel,
            targetPart = activeLookupPart,
            reuseCurrentPageFirstForRound = pausedRound
        )
    }

    fun submitCodeLookup(code: String, partType: SparePartType, mergeIntoCurrent: Boolean = true) {
        val cleanCode = DisplayComboEngine.normalizeModelKey(code)
        if (cleanCode.length < 3 || DisplayComboParser.isIpRating(cleanCode)) return
        if (partType.isCover && !DisplayComboParser.isRealHardwareOrModelSku(cleanCode)) return
        focusManager.clearFocus()
        keyboard?.hide()
        errorBanner = null
        activeTab = DisplayComboTab.SEARCH

        val existing = activeResult
        if (mergeIntoCurrent && existing != null && existing.sparePart == partType) {
            // Merge new code-lookup matches into the existing result list without wiping it
            sweepGeneration++
            val myGen = sweepGeneration
            sweepJob?.cancel()
            sweepJob = null
            AiModeWebViewPool.claimSweep(ownerTag) {
                sweepGeneration++
                sweepJob?.cancel()
                sweepJob = null
                isSearching = false
                isSweepPaused = false
                needsUserAction = false
                userActionBanner = ""
            }
            accumulatedModels = existing.compatibleModels
            accumulatedCodes = existing.partCodes
            accumulatedSources = activeSources
            accumulatedNotes = existing.notes.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList()
            accumulatedPanelSummary = existing.panelSummary
            accumulatedExcerpt = existing.rawExcerpt
            activeLookupModel = existing.displayModel
            activeLookupPart = partType

            val codePlan = listOf(DisplayComboEngine.buildCodePivotRoundSpec(cleanCode, partType, index = 0))
            sweepQueue = codePlan
            sweepCompletedRounds = 0
            sweepPausedAtIndex = -1
            sweepStatuses = listOf(SweepRoundStatus.PENDING)
            isSweepPaused = false
            isSearching = true
            lookupStartedAtMs = System.currentTimeMillis()
            lookupElapsedSec = 0
            statusText = "Checking code $cleanCode…"
            launchSweepFromQueue(
                gen = myGen,
                plan = codePlan,
                startIndices = listOf(0),
                model = existing.displayModel,
                targetPart = partType
            )
            return
        }

        queryText = cleanCode
        selectedPart = partType
        if (partType in EXTRA_SPARE_PARTS) showMoreParts = true
        triggerLiveLookup(cleanCode, partType, isCodeLookup = true)
    }

    fun searchAllPartCodes(codes: List<String>, partType: SparePartType) {
        val unique = codes.map { DisplayComboEngine.normalizeModelKey(it) }
            .filter { code ->
                code.length >= 3 &&
                    !DisplayComboParser.isIpRating(code) &&
                    (!partType.isCover || DisplayComboParser.isRealHardwareOrModelSku(code))
            }
            .distinct()
            .take(4)
        if (unique.isEmpty()) return
        val existing = activeResult ?: return
        focusManager.clearFocus()
        keyboard?.hide()
        errorBanner = null
        activeTab = DisplayComboTab.SEARCH

        sweepGeneration++
        val myGen = sweepGeneration
        sweepJob?.cancel()
        sweepJob = null
        AiModeWebViewPool.claimSweep(ownerTag) {
            sweepGeneration++
            sweepJob?.cancel()
            sweepJob = null
            isSearching = false
            isSweepPaused = false
            needsUserAction = false
            userActionBanner = ""
        }

        accumulatedModels = existing.compatibleModels
        accumulatedCodes = existing.partCodes
        accumulatedSources = activeSources
        accumulatedNotes = existing.notes.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList()
        accumulatedPanelSummary = existing.panelSummary
        accumulatedExcerpt = existing.rawExcerpt
        activeLookupModel = existing.displayModel
        activeLookupPart = partType

        val plan = unique.mapIndexed { idx, c -> DisplayComboEngine.buildCodePivotRoundSpec(c, partType, idx) }
        sweepQueue = plan
        sweepCompletedRounds = 0
        sweepPausedAtIndex = -1
        sweepStatuses = plan.indices.map { SweepRoundStatus.PENDING }
        isSweepPaused = false
        isSearching = true
        lookupStartedAtMs = System.currentTimeMillis()
        lookupElapsedSec = 0
        statusText = "Step 1/${plan.size} • Code Pivot (${unique.first()})"
        launchSweepFromQueue(
            gen = myGen,
            plan = plan,
            startIndices = plan.indices.toList(),
            model = existing.displayModel,
            targetPart = partType
        )
    }

    fun submitSearch(rawModel: String, partOverride: SparePartType = selectedPart, forceLive: Boolean = false) {
        val normalized = DisplayComboEngine.normalizeModelKey(rawModel)
        if (normalized.length < 2) {
            showSnackbar("Enter a phone model (e.g. ${partOverride.exampleHint}).")
            return
        }
        queryText = normalized
        selectedPart = partOverride
        if (partOverride in EXTRA_SPARE_PARTS) showMoreParts = true
        focusManager.clearFocus()
        keyboard?.hide()
        errorBanner = null
        activeTab = DisplayComboTab.SEARCH

        scope.launch {
            if (!forceLive) {
                val cached = repository.getCachedForPart(normalized, partOverride)
                if (cached != null) {
                    stopActiveLookup()
                    activeResult = cached
                    activeSources = emptyList()
                    activeLookupUrl = cached.sourceUrl.ifBlank {
                        DisplayComboEngine.buildPartAiModeUrl(normalized, partOverride)
                    }
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    return@launch
                }
            }
            triggerLiveLookup(normalized, partOverride)
        }
    }

    var lastHandledDeepLinkNonce by remember(partGroup) { mutableIntStateOf(savedSession.lastHandledDeepLinkNonce) }
    LaunchedEffect(initialLookupNonce, initialQuery, initialPart, partGroup) {
        val target = initialQuery?.trim().orEmpty()
        if (initialLookupNonce > 0 && initialLookupNonce != lastHandledDeepLinkNonce && target.length >= 2) {
            lastHandledDeepLinkNonce = initialLookupNonce
            val updateFn: ((DisplayComboSessionSnapshot) -> DisplayComboSessionSnapshot) -> Unit =
                if (isCoverMode) comboVm::updateCoversSession else comboVm::updateSession
            updateFn { it.copy(lastHandledDeepLinkNonce = initialLookupNonce) }
            submitSearch(target, partOverride = initialPart, forceLive = false)
        }
    }

    fun extractManuallyNow() {
        val wv = AiModeWebViewPool.getLane(captchaLaneIndex) ?: AiModeWebViewPool.getLane(0) ?: return
        val model = activeLookupModel.ifBlank { DisplayComboEngine.normalizeModelKey(queryText) }
        if (model.isBlank()) return
        val targetPart = activeLookupPart
        val liveUrl = wv.url ?: activeLookupUrl.orEmpty()
        wv.evaluateJavascript(DisplayComboEngine.buildExtractionJs()) { evalResult ->
            val payload = DisplayComboEngine.parseJsPayloadDetailed(evalResult)
            val nowMs = System.currentTimeMillis()
            val (roundModels, _) = mergeRoundIntoAccumulator(
                payload = payload,
                roundSpec = sweepQueue.firstOrNull(),
                targetModel = model,
                targetPart = targetPart,
                currentUrl = liveUrl,
                nowMs = nowMs
            )

            if (accumulatedModels.isNotEmpty() || accumulatedCodes.isNotEmpty()) {
                if (roundModels > 0 || accumulatedCodes.isNotEmpty()) {
                    sweepCompletedRounds = maxOf(sweepCompletedRounds, 1)
                }
                val isPartial = sweepQueue.size > 1 && sweepCompletedRounds < sweepQueue.size
                activeLookupUrl = liveUrl
                val msg = if (accumulatedModels.isNotEmpty()) {
                    "Extracted ${accumulatedModels.size} matching models"
                } else {
                    "Extracted ${accumulatedCodes.size} OEM codes"
                }
                commitSweepResults(isPartialStop = isPartial, customToast = msg)
            } else {
                showSnackbar("No valid model bullets found on screen yet")
            }
        }
    }

    // Theme-aware tokens matching Obsidian Navy default (#060B16 / #0F172A / #1E293B / #2563EB / #94A3B8)
    val accentStart = colors.accent
    val accentEnd = lerp(colors.accent, Color.White, if (colors.isDark) 0.16f else 0.10f)
    val primaryGradient = remember(accentStart, accentEnd) {
        Brush.horizontalGradient(listOf(accentStart, accentEnd))
    }
    val cardBorderColor = if (colors.isDark && !colors.isAmoled) PremiumCardBorder else colors.border
    val searchFieldBg = if (colors.isDark) Color(0xFF0A101E) else colors.background
    val searchFieldBorder = if (colors.isDark) Color(0xFF222E48) else colors.border
    val inactiveTileBg = if (colors.isDark) Color(0xFF0C1322) else colors.secondaryCard
    val microLabelColor = colors.textSecondary
    val masterSpec = activeResult?.let { deviceSpecs[DisplayComboEngine.normalizeModelKey(it.displayModel)] }
    val normalizedInput = remember(queryText) { DisplayComboEngine.normalizeModelKey(queryText) }
    // Stream results live onto screen as soon as Prompt 1 finishes (even while Prompts 2–5 continue!)
    val showResultCard = !isInputFocused && activeResult != null &&
        normalizedInput == activeResult?.modelKey && selectedPart == activeResult?.sparePart &&
        (!isSearching || (activeResult?.compatibleModels?.isNotEmpty() == true) || (activeResult?.partCodes?.isNotEmpty() == true))

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (embeddedInShell && colors.isDark && !colors.isAmoled) Color.Transparent else colors.background)
            .then(if (embeddedInShell) Modifier else Modifier.statusBarsPadding())
            .navigationBarsPadding()
            .imePadding()
            .testTag("display_combo_screen")
    ) {
        // 1. Standalone Header (only when opened outside AppModeShell)
        if (!embeddedInShell) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.app_logo),
                    contentDescription = "Glass Finder logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = "Glass Finder",
                        style = partsTextStyle(16f, FontWeight.Bold, colors.textPrimary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isCoverMode) "BACK & FLIP COVER" else "SPARE PARTS",
                        style = partsTextStyle(10f, FontWeight.SemiBold, colors.accent, letterSpacingSp = 0.8f),
                        maxLines = 1
                    )
                }
                IconButton(
                    onClick = {
                        when {
                            showCaptchaSheet -> {
                                AiModeWebViewPool.returnLaneToRootHost(captchaLaneIndex)
                                showCaptchaSheet = false
                            }
                            activeTab == DisplayComboTab.HISTORY -> activeTab = DisplayComboTab.SEARCH
                            else -> onBackClick()
                        }
                    },
                    modifier = Modifier.testTag("display_combo_back")
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(colors.secondaryCard),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            NeoDivider()
        }

        // 2. Compact Left-Aligned Search / History Switch (~34.dp pill height, >=48.dp touch target)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically
        ) {
            DisplayComboSegmentedTabs(
                activeTab = activeTab,
                savedCount = savedHistoryEntities.size,
                borderColor = cardBorderColor,
                onSelectTab = { tab ->
                    if (tab == DisplayComboTab.HISTORY) {
                        focusManager.clearFocus()
                        keyboard?.hide()
                    }
                    activeTab = tab
                }
            )
        }

        // Main Area: Pure Compose UI (pooled WebViews live permanently in root MainActivity AiModeWebViewHost)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(160)) },
                label = "display_combo_tab_content"
            ) { tab ->
                when (tab) {
                        DisplayComboTab.SEARCH -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                // 3. Premium Gradient Main Card (radius 26.dp, 1.dp #1C2740 border, soft shadow)
                                item(key = "search_card") {
                                    PremiumGradientCard(
                                        cornerRadius = 26.dp,
                                        contentPadding = PaddingValues(18.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .widthIn(max = 600.dp)
                                            .testTag("spare_part_search_card")
                                    ) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(16.dp)
                                        ) {
                                            Text(
                                                text = if (isCoverMode) "Search cover" else "Search spare part",
                                                style = partsTextStyle(
                                                    sizeSp = 13f,
                                                    weight = FontWeight.SemiBold,
                                                    color = microLabelColor,
                                                    letterSpacingSp = 0f
                                                )
                                            )

                                            // Search Input Box (56.dp height, radius 16.dp)
                                            OutlinedTextField(
                                                value = queryText,
                                                onValueChange = { next ->
                                                    val upper = next.uppercase(Locale.US)
                                                    queryText = upper
                                                    val nextNorm = DisplayComboEngine.normalizeModelKey(upper)
                                                    if (activeResult != null && nextNorm != activeResult?.modelKey) {
                                                        activeResult = null
                                                        activeSources = emptyList()
                                                    }
                                                    errorBanner = null
                                                },
                                                placeholder = {
                                                    Text(
                                                        text = if (isCoverMode) {
                                                            "Search any phone model"
                                                        } else {
                                                            "Search ${selectedPart.label.lowercase(Locale.US)} by phone model"
                                                        },
                                                        style = partsTextStyle(14.5f, color = colors.textSecondary.copy(alpha = 0.8f)),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Default.Search,
                                                        contentDescription = null,
                                                        tint = microLabelColor,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                },
                                                trailingIcon = {
                                                    if (queryText.isNotEmpty() && !isSearching) {
                                                        IconButton(
                                                            onClick = {
                                                                queryText = ""
                                                                activeResult = null
                                                                activeSources = emptyList()
                                                                errorBanner = null
                                                            }
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.Close,
                                                                contentDescription = "Clear",
                                                                tint = colors.textSecondary,
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                        }
                                                    }
                                                },
                                                singleLine = true,
                                                enabled = !isSearching,
                                                textStyle = partsTextStyle(14.5f, FontWeight.SemiBold, colors.textPrimary),
                                                keyboardOptions = KeyboardOptions(
                                                    capitalization = KeyboardCapitalization.Characters,
                                                    imeAction = ImeAction.Search
                                                ),
                                                keyboardActions = KeyboardActions(
                                                    onSearch = { submitSearch(queryText, selectedPart, forceLive = false) }
                                                ),
                                                shape = RoundedCornerShape(16.dp),
                                                colors = OutlinedTextFieldDefaults.colors(
                                                    focusedBorderColor = colors.accent,
                                                    unfocusedBorderColor = searchFieldBorder,
                                                    focusedContainerColor = searchFieldBg,
                                                    unfocusedContainerColor = searchFieldBg,
                                                    disabledContainerColor = searchFieldBg.copy(alpha = 0.7f),
                                                    disabledBorderColor = searchFieldBorder.copy(alpha = 0.55f)
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 56.dp)
                                                    .onFocusChanged { focusState ->
                                                        val gainedFocus = focusState.isFocused
                                                        isInputFocused = gainedFocus
                                                        if (gainedFocus && activeResult != null) {
                                                            activeResult = null
                                                            activeSources = emptyList()
                                                            errorBanner = null
                                                        }
                                                    }
                                                    .testTag("display_combo_input")
                                            )

                                            if (isCoverMode) {
                                                // Two equal-width large Hero Cover Cards (Back Cover | Flip Cover) with ~150.dp illustration
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .alpha(if (isSearching) 0.58f else 1f)
                                                        .testTag("cover_category_grid"),
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                ) {
                                                    COVER_PARTS.forEach { part ->
                                                        CoverHeroOptionCard(
                                                            part = part,
                                                            selected = part == selectedPart,
                                                            enabled = !isSearching,
                                                            inactiveBorder = cardBorderColor,
                                                            onClick = {
                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                selectedPart = part
                                                                if (activeResult != null && activeResult?.sparePart != part) {
                                                                    activeResult = null
                                                                    activeSources = emptyList()
                                                                    errorBanner = null
                                                                    if (normalizedInput.length >= 2) {
                                                                        submitSearch(normalizedInput, partOverride = part, forceLive = false)
                                                                    }
                                                                }
                                                            },
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                }
                                            } else {
                                                // 3-column grid: Display, Battery, CC Board, Middle Frame, SIM Tray, Ringer
                                                Column(
                                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .alpha(if (isSearching) 0.58f else 1f)
                                                        .testTag("spare_part_category_grid")
                                                ) {
                                                    PRIMARY_SPARE_PARTS.chunked(3).forEach { rowParts ->
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                        ) {
                                                            rowParts.forEach { part ->
                                                                SparePartGridTile(
                                                                    part = part,
                                                                    selected = part == selectedPart,
                                                                    enabled = !isSearching,
                                                                    inactiveBg = inactiveTileBg,
                                                                    inactiveBorder = cardBorderColor,
                                                                    tileHeight = 104.dp,
                                                                    artworkSize = 50.dp,
                                                                    onClick = {
                                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                        selectedPart = part
                                                                        if (activeResult != null && activeResult?.sparePart != part) {
                                                                            activeResult = null
                                                                            activeSources = emptyList()
                                                                            errorBanner = null
                                                                            if (normalizedInput.length >= 2) {
                                                                                submitSearch(normalizedInput, partOverride = part, forceLive = false)
                                                                            }
                                                                        }
                                                                    },
                                                                    modifier = Modifier.weight(1f)
                                                                )
                                                            }
                                                        }
                                                    }

                                                    // Centered small pill button: "Fewer parts / More parts" with chevron
                                                    Box(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Surface(
                                                            onClick = {
                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                showMoreParts = !showMoreParts
                                                            },
                                                            shape = CircleShape,
                                                            color = if (colors.isDark) Color(0xFF151E33) else colors.secondaryCard,
                                                            border = BorderStroke(1.dp, cardBorderColor),
                                                            modifier = Modifier
                                                                .minimumInteractiveComponentSize()
                                                                .testTag("spare_part_more_toggle")
                                                        ) {
                                                            Row(
                                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                            ) {
                                                                Text(
                                                                    text = if (showMoreParts) "Fewer parts" else "More parts",
                                                                    style = partsTextStyle(12f, FontWeight.SemiBold, colors.textSecondary)
                                                                )
                                                                Icon(
                                                                    imageVector = if (showMoreParts) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                                                    contentDescription = null,
                                                                    tint = colors.textSecondary,
                                                                    modifier = Modifier.size(16.dp)
                                                                )
                                                            }
                                                        }
                                                    }

                                                    // 4-column grid below: Speaker, Back Panel, Cam Glass, Flex (42.dp icons)
                                                    AnimatedVisibility(
                                                        visible = showMoreParts,
                                                        enter = fadeIn(tween(200)) + expandVertically(tween(200)),
                                                        exit = fadeOut(tween(150)) + shrinkVertically(tween(180))
                                                    ) {
                                                        Row(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .padding(top = 2.dp),
                                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                        ) {
                                                            EXTRA_SPARE_PARTS.forEach { part ->
                                                                SparePartGridTile(
                                                                    part = part,
                                                                    selected = part == selectedPart,
                                                                    enabled = !isSearching,
                                                                    inactiveBg = inactiveTileBg,
                                                                    inactiveBorder = cardBorderColor,
                                                                    compact = true,
                                                                    tileHeight = 88.dp,
                                                                    artworkSize = 42.dp,
                                                                    onClick = {
                                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                        selectedPart = part
                                                                        if (activeResult != null && activeResult?.sparePart != part) {
                                                                            activeResult = null
                                                                            activeSources = emptyList()
                                                                            errorBanner = null
                                                                            if (normalizedInput.length >= 2) {
                                                                                submitSearch(normalizedInput, partOverride = part, forceLive = false)
                                                                            }
                                                                        }
                                                                    },
                                                                    modifier = Modifier.weight(1f)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }

                                            // Full-Width Primary Gradient Action Button (56.dp, soft blue glow)
                                            val buttonEnabled = normalizedInput.length >= 2 && !isSearching
                                            val activeLabel = (if (isSearching) activeLookupPart else selectedPart).label.lowercase(Locale.US)
                                            PremiumPrimaryButton(
                                                text = "Find compatible $activeLabel",
                                                leadingIcon = Icons.Default.Search,
                                                enabled = buttonEnabled,
                                                height = 56.dp,
                                                cornerRadius = 16.dp,
                                                onClick = { submitSearch(queryText, selectedPart, forceLive = false) },
                                                modifier = Modifier.testTag("display_combo_search_btn")
                                            )
                                        }
                                    }
                                }

                                // 7. Compact 5-Step Progress Card (shown while always-on 5-prompt engine runs)
                                item(key = "progress_card") {
                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = isSearching,
                                        enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                                        exit = fadeOut(tween(140)) + shrinkVertically(tween(160))
                                    ) {
                                        val totalRounds = sweepQueue.size.coerceAtLeast(1)
                                        val maxLaneProgress = maxOf(lane0Progress, lane1Progress).coerceIn(10, 95) / 100f
                                        val overallProgress = ((sweepCompletedRounds.toFloat() + if (sweepCompletedRounds < totalRounds) maxLaneProgress * 0.65f else 0f) / totalRounds.toFloat())
                                            .coerceIn(0.08f, 1f)
                                        Surface(
                                            shape = RoundedCornerShape(18.dp),
                                            color = colors.card,
                                            border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.45f)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("display_combo_loading")
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    CircularProgressIndicator(strokeWidth = 2.2.dp, color = colors.accent, modifier = Modifier.size(20.dp))
                                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                        Text(
                                                            text = statusText,
                                                            style = partsTextStyle(13.5f, FontWeight.Bold, colors.textPrimary, tabular = true),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "${activeLookupPart.groupTitle} • ${lookupElapsedSec}s",
                                                            style = partsTextStyle(11.5f, color = colors.textSecondary, tabular = true)
                                                        )
                                                    }
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = if (accumulatedModels.isNotEmpty()) {
                                                            Color(0xFF22C55E).copy(alpha = 0.14f)
                                                        } else {
                                                            colors.secondaryCard
                                                        }
                                                    ) {
                                                        Text(
                                                            text = "${accumulatedModels.size} found",
                                                            style = partsTextStyle(
                                                                11f,
                                                                FontWeight.Bold,
                                                                if (accumulatedModels.isNotEmpty()) Color(0xFF22C55E) else colors.textSecondary,
                                                                tabular = true
                                                            ),
                                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                }

                                                // 5 tiny segment bars
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    sweepStatuses.forEachIndexed { idx, st ->
                                                        val segColor = when (st) {
                                                            SweepRoundStatus.DONE_WITH_MODELS -> Color(0xFF22C55E)
                                                            SweepRoundStatus.DONE_EMPTY, SweepRoundStatus.PAUSED_BLOCKED -> Color(0xFFF59E0B)
                                                            SweepRoundStatus.RUNNING -> colors.accent
                                                            SweepRoundStatus.PENDING -> inactiveTileBg
                                                        }
                                                        Box(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .height(5.dp)
                                                                .clip(CircleShape)
                                                                .background(segColor)
                                                                .testTag("sweep_segment_$idx")
                                                        )
                                                    }
                                                }

                                                LinearProgressIndicator(
                                                    progress = { overallProgress },
                                                    color = colors.accent,
                                                    trackColor = inactiveTileBg,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(4.dp)
                                                        .clip(CircleShape)
                                                )

                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Button(
                                                        onClick = { commitSweepResults(isPartialStop = true) },
                                                        shape = RoundedCornerShape(10.dp),
                                                        colors = ButtonDefaults.buttonColors(
                                                            containerColor = colors.accent,
                                                            contentColor = colors.onAccent
                                                        ),
                                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                                        modifier = Modifier
                                                            .weight(1.3f)
                                                            .defaultMinSize(minHeight = 48.dp)
                                                            .testTag("sweep_stop_and_show_btn")
                                                    ) {
                                                        Text(
                                                            "Stop & Show (${accumulatedModels.size})",
                                                            style = partsTextStyle(12f, FontWeight.Bold, colors.onAccent, tabular = true),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    if (needsUserAction && isSweepPaused) {
                                                        OutlinedButton(
                                                            onClick = { showCaptchaSheet = true },
                                                            shape = RoundedCornerShape(10.dp),
                                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .defaultMinSize(minHeight = 48.dp)
                                                        ) {
                                                            Text("Verify", style = partsTextStyle(12f, FontWeight.SemiBold), maxLines = 1)
                                                        }
                                                    }
                                                    TextButton(
                                                        onClick = { stopActiveLookup("Lookup cancelled") },
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                                    ) {
                                                        Text("Cancel", style = partsTextStyle(12f, FontWeight.SemiBold, colors.error), maxLines = 1)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Error notice (if any)
                                if (!errorBanner.isNullOrBlank() && !isSearching) {
                                    item(key = "error_banner") {
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = colors.error.copy(alpha = 0.1f),
                                            border = BorderStroke(1.dp, colors.error.copy(alpha = 0.35f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Text(errorBanner!!, style = partsTextStyle(12.5f, FontWeight.Medium, colors.textPrimary))
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    OutlinedButton(
                                                        onClick = { submitSearch(queryText, selectedPart, forceLive = true) },
                                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                                    ) {
                                                        Text("Retry", style = partsTextStyle(12f, FontWeight.SemiBold))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Live Streamed Results Card (appears right after Prompt 1 finishes!)
                                item(key = "master_result") {
                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = showResultCard,
                                        enter = fadeIn(tween(220)),
                                        exit = fadeOut(tween(140))
                                    ) {
                                        activeResult?.let { res ->
                                            val shareWhatsApp: () -> Unit = {
                                                val text = buildShareText(res)
                                                val waIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    setPackage("com.whatsapp")
                                                    putExtra(Intent.EXTRA_TEXT, text)
                                                }
                                                val fallbackIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, text)
                                                }
                                                runCatching {
                                                    context.startActivity(waIntent)
                                                }.onFailure {
                                                    runCatching {
                                                        context.startActivity(
                                                            Intent.createChooser(fallbackIntent, "Share ${res.displayModel} ${res.sparePart.label}")
                                                        )
                                                    }.onFailure {
                                                        showSnackbar("App not available")
                                                    }
                                                }
                                            }

                                            MasterCompatibilityCard(
                                                result = res,
                                                sources = activeSources,
                                                masterSpec = masterSpec,
                                                deviceSpecs = deviceSpecs,
                                                isStreaming = isSearching,
                                                onCopyAll = {
                                                    clipboard.setText(AnnotatedString(buildShareText(res)))
                                                    showSnackbar("Copied matching list")
                                                },
                                                onCopySingle = { name ->
                                                    clipboard.setText(AnnotatedString(name))
                                                    showSnackbar("Copied: $name")
                                                },
                                                onShare = {
                                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                                        type = "text/plain"
                                                        putExtra(Intent.EXTRA_TEXT, buildShareText(res))
                                                    }
                                                    runCatching {
                                                        context.startActivity(
                                                            Intent.createChooser(intent, "Share ${res.displayModel} ${res.sparePart.label}")
                                                        )
                                                    }.onFailure {
                                                        showSnackbar("App not available")
                                                    }
                                                },
                                                onShareWhatsApp = shareWhatsApp,
                                                onRecheckLive = { submitSearch(res.displayModel, res.sparePart, forceLive = true) },
                                                onSearchCode = { code -> submitCodeLookup(code, res.sparePart, mergeIntoCurrent = true) },
                                                onSearchAllCodes = { codes -> searchAllPartCodes(codes, res.sparePart) },
                                                onSearchModel = { modelName -> submitSearch(modelName, res.sparePart) }
                                            )
                                        }
                                    }
                                }

                                // 6. Subtle Centered Footer
                                item(key = "footer_brand") {
                                    Text(
                                        text = "Glass Finder • Developed by Mohammed Aakif",
                                        style = partsTextStyle(11f, FontWeight.Medium, colors.textSecondary.copy(alpha = 0.72f)),
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 12.dp)
                                            .testTag("spare_parts_footer")
                                    )
                                }
                            }
                        }

                        DisplayComboTab.HISTORY -> {
                            DisplayComboHistoryTab(
                                entities = savedHistoryEntities,
                                filterOptions = remember(partGroup) { HistoryPartFilter.filtersForGroup(partGroup) },
                                filterQuery = historyQuery,
                                onFilterQueryChange = { historyQuery = it },
                                activeFilter = historyFilter,
                                onSelectFilter = { historyFilter = it },
                                onOpenHistoryItem = { entity ->
                                    val parsed = DisplayComboEngine.entityToResult(entity, fromCache = true)
                                    stopActiveLookup()
                                    queryText = parsed.displayModel
                                    selectedPart = parsed.sparePart
                                    if (!isCoverMode && parsed.sparePart in EXTRA_SPARE_PARTS) showMoreParts = true
                                    activeResult = parsed
                                    activeSources = emptyList()
                                    activeLookupUrl = parsed.sourceUrl.ifBlank {
                                        DisplayComboEngine.buildPartAiModeUrl(parsed.displayModel, parsed.sparePart)
                                    }
                                    errorBanner = null
                                    focusManager.clearFocus()
                                    isInputFocused = false
                                    activeTab = DisplayComboTab.SEARCH
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                },
                                onDeleteEntity = { entity ->
                                    scope.launch {
                                        repository.deleteByCacheKey(entity.cacheKey)
                                    }
                                },
                                onRequestClearAll = { showClearAllDialog = true }
                            )
                        }
                    }
                }
            }
        }

    // Dark CAPTCHA / consent verification bottom sheet (ONLY opens when Google blocks background lane)
    if (showCaptchaSheet) {
        CaptchaVerificationSheet(
            laneIndex = captchaLaneIndex,
            bannerText = userActionBanner.ifBlank { "Complete verification below, then tap Continue." },
            extractedCount = accumulatedModels.size,
            onContinue = { resumeSweepAfterPause() },
            onSkipAndShow = { commitSweepResults(isPartialStop = true) },
            onDismiss = {
                AiModeWebViewPool.returnLaneToRootHost(captchaLaneIndex)
                showCaptchaSheet = false
            }
        )
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            containerColor = colors.card,
            title = {
                Text(
                    text = "Clear all history?",
                    style = partsTextStyle(17f, FontWeight.Bold, colors.textPrimary)
                )
            },
            text = {
                Text(
                    text = "Remove all ${savedHistoryEntities.size} saved ${if (isCoverMode) "cover" else "spare-part"} lookups from offline history.",
                    style = partsTextStyle(13.5f, color = colors.textSecondary, tabular = true)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearAllDialog = false
                        val targets = savedHistoryEntities.map { it.cacheKey }
                        scope.launch {
                            targets.forEach { repository.deleteByCacheKey(it) }
                            showSnackbar("Cleared saved ${if (isCoverMode) "cover" else "spare-part"} history")
                        }
                    },
                    modifier = Modifier.testTag("history_clear_confirm")
                ) {
                    Text("Clear All", style = partsTextStyle(13.5f, FontWeight.Bold, colors.error))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) {
                    Text("Cancel", style = partsTextStyle(13.5f, FontWeight.SemiBold, colors.textSecondary))
                }
            }
        )
    }
}

@Composable
private fun CoverHeroOptionCard(
    part: SparePartType,
    selected: Boolean,
    enabled: Boolean,
    inactiveBorder: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val shape = RoundedCornerShape(20.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && isPressed && !uiConfig.animationsDisabled) 0.97f else 1f,
        animationSpec = tween(durationMillis = if (uiConfig.animationsDisabled) 0 else 200),
        label = "cover_hero_scale"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) colors.accent else inactiveBorder,
        animationSpec = tween(200),
        label = "cover_hero_border"
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) colors.textPrimary else colors.textSecondary,
        animationSpec = tween(200),
        label = "cover_hero_label"
    )
    val cardBg = when {
        selected && colors.isDark -> Brush.radialGradient(
            colors = listOf(colors.accent.copy(alpha = 0.24f), Color(0xFF0E182D), Color(0xFF0A1120))
        )
        selected -> Brush.verticalGradient(
            colors = listOf(colors.accent.copy(alpha = 0.14f), colors.card)
        )
        colors.isDark -> Brush.verticalGradient(
            colors = listOf(PremiumTileTop, PremiumTileBottom)
        )
        else -> Brush.verticalGradient(
            colors = listOf(colors.secondaryCard, colors.secondaryCard)
        )
    }
    val glowModifier = if (selected && colors.isDark) {
        Modifier.shadow(
            elevation = 16.dp,
            shape = shape,
            clip = false,
            ambientColor = colors.accent.copy(alpha = 0.30f),
            spotColor = colors.accent.copy(alpha = 0.35f)
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(glowModifier)
            .clip(shape)
            .background(cardBg)
            .border(if (selected) 1.5.dp else 1.dp, borderColor, shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = colors.accent.copy(alpha = 0.2f)),
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 14.dp)
            .testTag("spare_part_card_${part.name}")
    ) {
        // Check badge top-right when selected
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(colors.accent)
                    .border(1.5.dp, Color(0xFF0F1626), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Selected",
                    tint = Color.White,
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SparePartArtwork(
                partType = part,
                size = 150.dp,
                innerPaddingFraction = 0.02f
            )
            Text(
                text = part.label,
                style = partsTextStyle(
                    sizeSp = 14f,
                    weight = FontWeight.SemiBold,
                    color = labelColor
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun SparePartGridTile(
    part: SparePartType,
    selected: Boolean,
    enabled: Boolean,
    inactiveBg: Color,
    inactiveBorder: Color,
    compact: Boolean = false,
    tileHeight: Dp = if (compact) 88.dp else 104.dp,
    artworkSize: Dp = if (compact) 42.dp else 50.dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val shape = RoundedCornerShape(18.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && isPressed && !uiConfig.animationsDisabled) 0.97f else 1f,
        animationSpec = tween(durationMillis = if (uiConfig.animationsDisabled) 0 else 200),
        label = "part_tile_scale"
    )
    val border by animateColorAsState(
        targetValue = if (selected) colors.accent else inactiveBorder,
        animationSpec = tween(200),
        label = "part_tile_border"
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) (if (colors.isDark) Color(0xFFF1F5FB) else colors.accent) else colors.textSecondary,
        animationSpec = tween(200),
        label = "part_tile_fg"
    )
    val tileBrush = when {
        selected && colors.isDark -> Brush.radialGradient(
            colors = listOf(colors.accent.copy(alpha = 0.24f), Color(0xFF101C36), Color(0xFF0C1426))
        )
        selected -> Brush.verticalGradient(
            colors = listOf(colors.accent.copy(alpha = 0.14f), colors.card)
        )
        colors.isDark -> Brush.radialGradient(
            colors = listOf(Color(0xFF17223B), inactiveBg)
        )
        else -> Brush.verticalGradient(listOf(inactiveBg, inactiveBg))
    }
    val glowModifier = if (selected && colors.isDark) {
        Modifier.shadow(
            elevation = 12.dp,
            shape = shape,
            clip = false,
            ambientColor = colors.accent.copy(alpha = 0.30f),
            spotColor = colors.accent.copy(alpha = 0.35f)
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .height(tileHeight)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(glowModifier)
            .clip(shape)
            .background(tileBrush)
            .border(if (selected) 1.5.dp else 1.dp, border, shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = colors.accent.copy(alpha = 0.2f)),
                onClick = onClick
            )
            .testTag("spare_part_card_${part.name}")
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(if (compact) 16.dp else 19.dp)
                    .clip(CircleShape)
                    .background(colors.accent),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Selected",
                    tint = Color.White,
                    modifier = Modifier.size(if (compact) 10.dp else 12.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp, Alignment.CenterVertically)
        ) {
            SparePartArtwork(
                partType = part,
                size = artworkSize
            )
            Text(
                text = part.label,
                style = partsTextStyle(
                    sizeSp = if (compact) 10.5f else 12f,
                    weight = FontWeight.SemiBold,
                    color = labelColor
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun DisplayComboSegmentedTabs(
    activeTab: DisplayComboTab,
    savedCount: Int,
    borderColor: Color,
    onSelectTab: (DisplayComboTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .background(if (colors.isDark) Color(0xFF0F1626) else colors.secondaryCard)
            .border(1.dp, borderColor, RoundedCornerShape(11.dp))
            .padding(3.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SegmentedTabPill(
                label = "Search",
                countBadge = null,
                selected = activeTab == DisplayComboTab.SEARCH,
                onClick = { onSelectTab(DisplayComboTab.SEARCH) },
                modifier = Modifier.testTag("display_combo_tab_search")
            )
            SegmentedTabPill(
                label = "History",
                countBadge = savedCount,
                selected = activeTab == DisplayComboTab.HISTORY,
                onClick = { onSelectTab(DisplayComboTab.HISTORY) },
                modifier = Modifier.testTag("display_combo_tab_history")
            )
        }
    }
}

@Composable
private fun SegmentedTabPill(
    label: String,
    countBadge: Int?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val bg by animateColorAsState(
        targetValue = if (selected) colors.accent else Color.Transparent,
        animationSpec = tween(200),
        label = "tab_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) Color.White else colors.textSecondary,
        animationSpec = tween(200),
        label = "tab_fg"
    )
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = partsTextStyle(
                    sizeSp = 12.5f,
                    weight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = fg
                ),
                maxLines = 1,
                softWrap = false
            )
            if (countBadge != null) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (selected) Color.White.copy(alpha = 0.24f)
                            else colors.border.copy(alpha = 0.7f)
                        )
                        .padding(horizontal = 5.5.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = countBadge.toString(),
                        style = partsTextStyle(
                            sizeSp = 10f,
                            weight = FontWeight.Bold,
                            color = if (selected) Color.White else colors.textSecondary,
                            tabular = true
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun DisplayComboHistoryTab(
    entities: List<DisplayComboEntity>,
    filterOptions: List<HistoryPartFilter>,
    filterQuery: String,
    onFilterQueryChange: (String) -> Unit,
    activeFilter: HistoryPartFilter,
    onSelectFilter: (HistoryPartFilter) -> Unit,
    onOpenHistoryItem: (DisplayComboEntity) -> Unit,
    onDeleteEntity: (DisplayComboEntity) -> Unit,
    onRequestClearAll: () -> Unit
) {
    val colors = NeoTheme.colors
    val filteredEntities = remember(entities, filterQuery, activeFilter) {
        val q = filterQuery.trim().lowercase(Locale.US)
        entities.filter { entity ->
            if (!activeFilter.matches(entity)) return@filter false
            if (q.isEmpty()) return@filter true
            val partLabel = historyPartBadgeLabel(entity).lowercase(Locale.US)
            entity.displayModel.lowercase(Locale.US).contains(q) ||
                entity.modelKey.lowercase(Locale.US).contains(q) ||
                partLabel.contains(q)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("display_combo_history_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "history_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.History, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Saved Lookups (${entities.size})",
                        style = partsTextStyle(14f, FontWeight.Bold, colors.textPrimary, tabular = true)
                    )
                }
                if (entities.isNotEmpty()) {
                    TextButton(
                        onClick = onRequestClearAll,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("history_clear_all_btn")
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = colors.error, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear All", style = partsTextStyle(12.5f, FontWeight.SemiBold, colors.error))
                    }
                }
            }
        }

        if (entities.isNotEmpty()) {
            item(key = "history_search_and_chips") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = filterQuery,
                        onValueChange = onFilterQueryChange,
                        placeholder = {
                            Text(
                                text = "Filter history...",
                                style = partsTextStyle(13.5f, color = colors.textSecondary)
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                        },
                        trailingIcon = {
                            if (filterQuery.isNotEmpty()) {
                                IconButton(onClick = { onFilterQueryChange("") }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear filter", tint = colors.textSecondary)
                                }
                            }
                        },
                        singleLine = true,
                        textStyle = partsTextStyle(14f, FontWeight.Medium, colors.textPrimary),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.border,
                            focusedContainerColor = colors.card,
                            unfocusedContainerColor = colors.card
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("history_filter_input")
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filterOptions, key = { it.id }, contentType = { "history_filter_chip" }) { filter ->
                            val selected = filter == activeFilter
                            Surface(
                                onClick = { onSelectFilter(filter) },
                                shape = CircleShape,
                                color = if (selected) colors.accent.copy(alpha = 0.16f) else colors.secondaryCard,
                                border = BorderStroke(
                                    width = if (selected) 1.dp else 0.5.dp,
                                    color = if (selected) colors.accent else colors.border
                                ),
                                modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = filter.label,
                                        style = partsTextStyle(
                                            sizeSp = 12f,
                                            weight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) colors.accent else colors.textPrimary
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (filteredEntities.isEmpty()) {
            item(key = "history_empty") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = colors.textSecondary.copy(alpha = 0.6f),
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = if (entities.isEmpty()) "No saved history yet" else "No matching history entries",
                            style = partsTextStyle(14.5f, FontWeight.Bold, colors.textPrimary)
                        )
                        Text(
                            text = if (entities.isEmpty()) {
                                "Lookups you complete in Search are saved offline automatically."
                            } else {
                                "Try clearing the filter text or picking All parts."
                            },
                            style = partsTextStyle(12.5f, color = colors.textSecondary),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(filteredEntities, key = { it.cacheKey }, contentType = { "history_row" }) { entity ->
                val parsed = remember(entity) { DisplayComboEngine.entityToResult(entity, fromCache = true) }
                val badgeLabel = remember(entity.partType) { historyPartBadgeLabel(entity) }
                val timeLabel = remember(entity.updatedAtMs) {
                    DisplayComboEngine.formatHistoryTimestamp(entity.updatedAtMs)
                }
                val matchCount = parsed.compatibleModels.size

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenHistoryItem(entity) }
                        .testTag("history_row_${entity.cacheKey}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, top = 10.dp, bottom = 10.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SparePartArtwork(
                            partType = parsed.sparePart,
                            size = 42.dp,
                            backingColor = if (colors.isDark) Color(0xFFF1F5F9) else Color(0xFFF4F6FB),
                            cornerRadius = 11.dp
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = parsed.displayModel,
                                style = partsTextStyle(14.5f, FontWeight.Bold, colors.textPrimary),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = colors.accent.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = badgeLabel,
                                        style = partsTextStyle(10.5f, FontWeight.SemiBold, colors.accent),
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                        maxLines = 1
                                    )
                                }
                                val countText = when {
                                    matchCount > 0 -> "$matchCount ${if (matchCount == 1) "model" else "models"}"
                                    parsed.partCodes.isNotEmpty() -> "${parsed.partCodes.size} ${if (parsed.partCodes.size == 1) "code" else "codes"}"
                                    else -> "0 models"
                                }
                                val sweepSuffix = if (parsed.promptsCompleted >= 2) " • ${parsed.promptsCompleted}/${parsed.promptsTotal}" else ""
                                Text(
                                    text = "$countText$sweepSuffix • $timeLabel",
                                    style = partsTextStyle(11.5f, color = colors.textSecondary, tabular = true),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = { onDeleteEntity(entity) },
                            modifier = Modifier.testTag("history_delete_${entity.cacheKey}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Delete saved lookup",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MasterCompatibilityCard(
    result: DisplayComboResult,
    sources: List<String>,
    masterSpec: DeviceSpecEntity?,
    deviceSpecs: Map<String, DeviceSpecEntity?>,
    isStreaming: Boolean,
    onCopyAll: () -> Unit,
    onCopySingle: (String) -> Unit,
    onShare: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onRecheckLive: () -> Unit,
    onSearchCode: (String) -> Unit,
    onSearchAllCodes: (List<String>) -> Unit,
    onSearchModel: (String) -> Unit
) {
    val colors = NeoTheme.colors
    val hasLiveModels = !result.fromCache && result.compatibleModels.isNotEmpty()
    val statusLabel = when {
        isStreaming -> "Streaming • ${result.promptsCompleted}/${result.promptsTotal}"
        result.fromCache -> "Cached • ${DisplayComboEngine.formatHistoryTimestamp(result.updatedAtMs)}"
        hasLiveModels -> "Complete • ${result.promptsCompleted}/${result.promptsTotal} steps"
        result.partCodes.isNotEmpty() -> "Code Found"
        else -> "No Verified Matches"
    }
    val statusTint = when {
        isStreaming || hasLiveModels || result.partCodes.isNotEmpty() -> colors.accent
        result.fromCache -> colors.textSecondary
        else -> Color(0xFFF59E0B)
    }

    val realSpecLine = remember(masterSpec, result.sparePart, result.panelSummary) {
        val parts = buildList {
            if (masterSpec != null) {
                if (result.sparePart.isCover) {
                    masterSpec.extractBodyDimensionsMm()?.let { dims ->
                        add(dims.formatShort())
                    }
                }
                if (masterSpec.displayInches > 0.0) {
                    add(String.format(Locale.US, "%.2f\"", masterSpec.displayInches))
                }
                if (!result.sparePart.isCover) {
                    val panel = masterSpec.displayPanel?.trim().orEmpty()
                    if (panel.isNotBlank()) add(panel.take(24))
                }
                if (result.sparePart == SparePartType.BATTERY) {
                    val bat = masterSpec.batteryCharging?.trim().orEmpty()
                    if (bat.isNotBlank()) add(bat.take(28))
                }
            }
            if (isEmpty() && result.panelSummary.isNotBlank()) {
                add(result.panelSummary)
            }
        }
        parts.joinToString(" • ")
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(tween(200))
            .testTag("display_combo_result_card")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DevicePhotoThumbnail(
                    imageUrl = masterSpec?.imageUrl,
                    contentDescription = result.displayModel,
                    fallbackPart = result.sparePart,
                    width = 70.dp,
                    height = 90.dp
                )

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = result.displayModel,
                        style = partsTextStyle(19f, FontWeight.Bold, colors.textPrimary),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = result.sparePart.groupTitle,
                        style = partsTextStyle(12f, FontWeight.SemiBold, colors.accent)
                    )
                    if (realSpecLine.isNotBlank()) {
                        Text(
                            text = realSpecLine,
                            style = partsTextStyle(11.5f, color = colors.textSecondary, tabular = true),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = statusTint.copy(alpha = 0.14f),
                        border = BorderStroke(0.5.dp, statusTint.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = statusLabel,
                            style = partsTextStyle(10.5f, FontWeight.SemiBold, statusTint, tabular = true),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }

                SparePartArtwork(
                    partType = result.sparePart,
                    size = 42.dp
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ComboActionPill(Icons.Default.ContentCopy, "Copy List", colors.textPrimary, onCopyAll, Modifier.weight(1f))
                ComboActionPill(
                    Icons.Default.Refresh,
                    "Re-Check",
                    colors.accent,
                    onRecheckLive,
                    Modifier.weight(1f).testTag("display_combo_recheck_live")
                )
                ComboActionPill(Icons.Default.Share, "Share", colors.textPrimary, onShare, Modifier.weight(1f))
            }

            NeoDivider()

            // Compact single-line OEM Part Code Chips (deduplicated case-insensitively, excluding IP ratings)
            val uniqueCodes = remember(result.partCodes, result.sparePart) {
                result.partCodes
                    .map { it.trim() }
                    .filter { code ->
                        code.isNotEmpty() &&
                            !DisplayComboParser.isIpRating(code) &&
                            (!result.sparePart.isCover || DisplayComboParser.isRealHardwareOrModelSku(code))
                    }
                    .distinctBy { it.uppercase(Locale.US) }
            }
            if (uniqueCodes.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Part Codes (${uniqueCodes.size})",
                            style = partsTextStyle(12.5f, FontWeight.Bold, colors.textPrimary, tabular = true)
                        )
                        if (result.compatibleModels.isEmpty() && !isStreaming) {
                            TextButton(
                                onClick = { onSearchAllCodes(uniqueCodes) },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 40.dp)
                                    .testTag("search_all_part_codes_btn")
                            ) {
                                Text(
                                    text = "Search All Part Codes",
                                    style = partsTextStyle(12f, FontWeight.Bold, colors.accent)
                                )
                            }
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(
                            items = uniqueCodes,
                            key = { index, code -> "${index}_${code.uppercase(Locale.US)}" },
                            contentType = { _, _ -> "part_code_chip" }
                        ) { _, code ->
                            Surface(
                                onClick = { onSearchCode(code) },
                                shape = CircleShape,
                                color = colors.accent.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("part_code_chip_$code")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.Code, contentDescription = null, tint = colors.accent, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = code,
                                        style = partsTextStyle(12f, FontWeight.Bold, colors.accent, tabular = true),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (result.compatibleModels.isNotEmpty()) {
                val masterDims = remember(masterSpec) { masterSpec?.extractBodyDimensionsMm() }
                val masterInches = masterSpec?.displayInches ?: 0.0
                val masterTech = remember(masterSpec?.displayPanel) {
                    normalizeDisplayTech(masterSpec?.displayPanel)
                }
                val amberWarningColor = Color(0xFFF59E0B)
                val visibleModels = result.compatibleModels
                val outlierKeys by remember(visibleModels, result.sparePart, masterSpec, deviceSpecs) {
                    derivedStateOf {
                        if (!result.sparePart.isCover || masterSpec == null) {
                            emptySet()
                        } else {
                            visibleModels
                                .asSequence()
                                .map { it.name }
                                .filter { name ->
                                    val candSpec = deviceSpecs[DisplayComboEngine.normalizeModelKey(name)]
                                    isExtremeCoverSizeOutlier(result.sparePart, masterSpec, candSpec)
                                }
                                .map { DisplayComboEngine.normalizeModelKey(it) }
                                .toSet()
                        }
                    }
                }
                val primaryModels by remember(visibleModels, outlierKeys) {
                    derivedStateOf {
                        if (outlierKeys.isEmpty()) visibleModels
                        else visibleModels.filter { DisplayComboEngine.normalizeModelKey(it.name) !in outlierKeys }
                    }
                }
                val sizeMismatchModels by remember(visibleModels, outlierKeys) {
                    derivedStateOf {
                        if (outlierKeys.isEmpty()) emptyList()
                        else visibleModels.filter { DisplayComboEngine.normalizeModelKey(it.name) in outlierKeys }
                    }
                }

                val filterCounts by remember(primaryModels, sizeMismatchModels, result.sparePart, deviceSpecs, masterTech, masterInches, masterDims, result.displayModel) {
                    derivedStateOf {
                        val sameBrandCount = primaryModels.count { item ->
                            val rel = item.crossBrandRelation.takeIf { it != CrossBrandRelation.SAME_BRAND || item.canonicalBrand.isNotBlank() }
                                ?: DisplayComboParser.resolveCrossBrandRelation(result.displayModel, item.name)
                            rel == CrossBrandRelation.SAME_BRAND
                        }
                        val siblingCount = primaryModels.count { item ->
                            val rel = item.crossBrandRelation.takeIf { it != CrossBrandRelation.SAME_BRAND || item.canonicalBrand.isNotBlank() }
                                ?: DisplayComboParser.resolveCrossBrandRelation(result.displayModel, item.name)
                            rel == CrossBrandRelation.SIBLING_BRAND
                        }
                        val crossBrandCount = primaryModels.count { item ->
                            val rel = item.crossBrandRelation.takeIf { it != CrossBrandRelation.SAME_BRAND || item.canonicalBrand.isNotBlank() }
                                ?: DisplayComboParser.resolveCrossBrandRelation(result.displayModel, item.name)
                            rel == CrossBrandRelation.CROSS_BRAND
                        }
                        val matchingSpecsCount = if (result.sparePart == SparePartType.DISPLAY) {
                            primaryModels.count { item ->
                                val spec = deviceSpecs[DisplayComboEngine.normalizeModelKey(item.name)]
                                val itemTech = normalizeDisplayTech(spec?.displayPanel)
                                val itemInches = spec?.displayInches ?: 0.0
                                !hasDisplaySpecMismatch(result.sparePart, masterTech, masterInches, itemTech, itemInches)
                            }
                        } else {
                            primaryModels.size
                        }
                        val exactBodyCount = if (result.sparePart.isCover) {
                            primaryModels.count { item ->
                                val spec = deviceSpecs[DisplayComboEngine.normalizeModelKey(item.name)]
                                !hasCoverDimensionMismatch(result.sparePart, masterDims, spec?.extractBodyDimensionsMm())
                            }
                        } else {
                            primaryModels.size
                        }
                        val bodyMismatchCount = primaryModels.size - exactBodyCount
                        val mismatchCount = primaryModels.size - matchingSpecsCount
                        val directCount = primaryModels.count { it.tierTag.equals("Direct", ignoreCase = true) }
                        val universalCount = primaryModels.count { it.tierTag.equals("Universal", ignoreCase = true) }
                        val verifyIcCount = primaryModels.count { it.tierTag.equals("Verify IC", ignoreCase = true) }
                        val verifyCutoutCount = primaryModels.count { it.tierTag.equals("Verify Cutout", ignoreCase = true) }
                        val india = primaryModels.count { it.marketTag.equals("India", ignoreCase = true) }
                        val global = primaryModels.count { it.marketTag.equals("Global", ignoreCase = true) }
                        buildList {
                            add(Triple(CompatibleModelFilter.ALL, "All (${primaryModels.size})", true))
                            if (sameBrandCount > 0 && (siblingCount > 0 || crossBrandCount > 0)) {
                                add(Triple(CompatibleModelFilter.SAME_BRAND, "Same Brand ($sameBrandCount)", true))
                            }
                            if (siblingCount > 0) add(Triple(CompatibleModelFilter.SIBLING, "Sibling ($siblingCount)", true))
                            if (crossBrandCount > 0) add(Triple(CompatibleModelFilter.CROSS_BRAND, "Cross-Brand ($crossBrandCount)", true))
                            if (directCount > 0) add(Triple(CompatibleModelFilter.DIRECT, "Direct ($directCount)", true))
                            if (universalCount > 0) add(Triple(CompatibleModelFilter.UNIVERSAL, "Universal ($universalCount)", true))
                            if (result.sparePart.isCover) {
                                if (verifyCutoutCount > 0) add(Triple(CompatibleModelFilter.VERIFY_CUTOUT, "Verify ($verifyCutoutCount)", true))
                                if (bodyMismatchCount > 0) add(Triple(CompatibleModelFilter.EXACT_BODY, "Exact Body ($exactBodyCount)", true))
                                if (sizeMismatchModels.isNotEmpty()) {
                                    add(Triple(CompatibleModelFilter.SIZE_MISMATCH, "Size Mismatch (${sizeMismatchModels.size})", true))
                                }
                            } else {
                                if (verifyIcCount > 0) add(Triple(CompatibleModelFilter.VERIFY_IC, "Verify ($verifyIcCount)", true))
                                if (result.sparePart == SparePartType.DISPLAY && mismatchCount > 0) {
                                    add(Triple(CompatibleModelFilter.MATCHING_SPECS, "Exact Specs ($matchingSpecsCount)", true))
                                }
                            }
                            if (india > 0) add(Triple(CompatibleModelFilter.INDIA, "India ($india)", true))
                            if (global > 0) add(Triple(CompatibleModelFilter.GLOBAL, "Global ($global)", true))
                        }
                    }
                }

                var activeFilter by remember(result.modelKey, result.sparePart) {
                    mutableStateOf(CompatibleModelFilter.ALL)
                }
                var activeViewMode by remember(result.modelKey, result.sparePart) {
                    mutableStateOf(ResultsViewMode.GRID)
                }
                var activeVariantNoteItem by remember { mutableStateOf<CompatibleComboModel?>(null) }

                val filteredModels by remember(primaryModels, sizeMismatchModels, activeFilter, result.sparePart, deviceSpecs, masterTech, masterInches, masterDims, result.displayModel) {
                    derivedStateOf {
                        when (activeFilter) {
                            CompatibleModelFilter.ALL -> primaryModels
                            CompatibleModelFilter.SIZE_MISMATCH -> sizeMismatchModels
                            CompatibleModelFilter.SAME_BRAND -> primaryModels.filter { item ->
                                val rel = item.crossBrandRelation.takeIf { it != CrossBrandRelation.SAME_BRAND || item.canonicalBrand.isNotBlank() }
                                    ?: DisplayComboParser.resolveCrossBrandRelation(result.displayModel, item.name)
                                rel == CrossBrandRelation.SAME_BRAND
                            }
                            CompatibleModelFilter.SIBLING -> primaryModels.filter { item ->
                                val rel = item.crossBrandRelation.takeIf { it != CrossBrandRelation.SAME_BRAND || item.canonicalBrand.isNotBlank() }
                                    ?: DisplayComboParser.resolveCrossBrandRelation(result.displayModel, item.name)
                                rel == CrossBrandRelation.SIBLING_BRAND
                            }
                            CompatibleModelFilter.CROSS_BRAND -> primaryModels.filter { item ->
                                val rel = item.crossBrandRelation.takeIf { it != CrossBrandRelation.SAME_BRAND || item.canonicalBrand.isNotBlank() }
                                    ?: DisplayComboParser.resolveCrossBrandRelation(result.displayModel, item.name)
                                rel == CrossBrandRelation.CROSS_BRAND
                            }
                            CompatibleModelFilter.DIRECT -> primaryModels.filter { it.tierTag.equals("Direct", ignoreCase = true) }
                            CompatibleModelFilter.UNIVERSAL -> primaryModels.filter { it.tierTag.equals("Universal", ignoreCase = true) }
                            CompatibleModelFilter.VERIFY_IC -> primaryModels.filter { it.tierTag.equals("Verify IC", ignoreCase = true) }
                            CompatibleModelFilter.VERIFY_CUTOUT -> primaryModels.filter { it.tierTag.equals("Verify Cutout", ignoreCase = true) }
                            CompatibleModelFilter.MATCHING_SPECS -> primaryModels.filter { item ->
                                val spec = deviceSpecs[DisplayComboEngine.normalizeModelKey(item.name)]
                                val itemTech = normalizeDisplayTech(spec?.displayPanel)
                                val itemInches = spec?.displayInches ?: 0.0
                                !hasDisplaySpecMismatch(result.sparePart, masterTech, masterInches, itemTech, itemInches)
                            }
                            CompatibleModelFilter.EXACT_BODY -> primaryModels.filter { item ->
                                val spec = deviceSpecs[DisplayComboEngine.normalizeModelKey(item.name)]
                                !hasCoverDimensionMismatch(result.sparePart, masterDims, spec?.extractBodyDimensionsMm())
                            }
                            CompatibleModelFilter.INDIA -> primaryModels.filter { it.marketTag.equals("India", ignoreCase = true) }
                            CompatibleModelFilter.GLOBAL -> primaryModels.filter { it.marketTag.equals("Global", ignoreCase = true) }
                        }
                    }
                }

                // Toolbar row: Compatible Devices ({count}) + Compare | Grid | Image | Table segmented control
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = when {
                                activeFilter == CompatibleModelFilter.SIZE_MISMATCH ->
                                    "Size Mismatch (${sizeMismatchModels.size}/${visibleModels.size})"
                                activeFilter == CompatibleModelFilter.ALL && sizeMismatchModels.isNotEmpty() ->
                                    "Compatible Devices (${primaryModels.size}) • ${sizeMismatchModels.size} size outlier${if (sizeMismatchModels.size == 1) "" else "s"}"
                                activeFilter == CompatibleModelFilter.ALL ->
                                    "Compatible Devices (${primaryModels.size})"
                                else ->
                                    "Compatible (${filteredModels.size}/${primaryModels.size})"
                            },
                            style = partsTextStyle(13f, FontWeight.Bold, colors.textPrimary, tabular = true),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.secondaryCard,
                        border = BorderStroke(0.5.dp, colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("results_view_mode_switcher")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            ResultsViewMode.entries.forEach { mode ->
                                val selected = activeViewMode == mode
                                Surface(
                                    onClick = { activeViewMode = mode },
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (selected) colors.accent else Color.Transparent,
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 36.dp)
                                        .testTag("view_mode_${mode.name.lowercase(Locale.US)}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
                                    ) {
                                        Icon(
                                            imageVector = mode.icon,
                                            contentDescription = mode.label,
                                            tint = if (selected) Color.White else colors.textSecondary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = mode.label,
                                            style = partsTextStyle(
                                                10.5f,
                                                if (selected) FontWeight.Bold else FontWeight.Medium,
                                                if (selected) Color.White else colors.textSecondary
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

                if (filterCounts.size > 1) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("compatible_models_filter_chips")
                    ) {
                        items(filterCounts, key = { it.first.name }, contentType = { "model_filter_chip" }) { (filter, chipLabel, _) ->
                            val isSelected = activeFilter == filter
                            val isMismatchChip = filter == CompatibleModelFilter.SIZE_MISMATCH
                            val chipTint = if (isMismatchChip) amberWarningColor else colors.accent
                            Surface(
                                onClick = { activeFilter = filter },
                                shape = CircleShape,
                                color = when {
                                    isSelected -> chipTint.copy(alpha = 0.18f)
                                    isMismatchChip -> amberWarningColor.copy(alpha = 0.08f)
                                    else -> colors.secondaryCard
                                },
                                border = BorderStroke(
                                    width = if (isSelected) 1.dp else 0.5.dp,
                                    color = when {
                                        isSelected -> chipTint
                                        isMismatchChip -> amberWarningColor.copy(alpha = 0.45f)
                                        else -> colors.border
                                    }
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("model_filter_chip_${filter.name}")
                            ) {
                                Text(
                                    text = chipLabel,
                                    style = partsTextStyle(
                                        11f,
                                        if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        when {
                                            isSelected -> chipTint
                                            isMismatchChip -> amberWarningColor
                                            else -> colors.textSecondary
                                        },
                                        tabular = true
                                    ),
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                AnimatedContent(
                    targetState = activeViewMode,
                    transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                    label = "results_view_mode_transition"
                ) { viewMode ->
                    when (viewMode) {
                        ResultsViewMode.TABLE -> {
                            val masterDimsObj = masterSpec?.extractBodyDimensionsMm()
                            val masterRow = remember(result.displayModel, result.modelKey, masterSpec) {
                                PartsTableRow(
                                    modelKey = result.modelKey,
                                    name = result.displayModel,
                                    isMaster = true,
                                    canonicalBrand = DisplayComboParser.canonicalBrandKey(result.displayModel),
                                    crossBrandRelation = CrossBrandRelation.SAME_BRAND,
                                    displayInches = masterSpec?.displayInches ?: 0.0,
                                    heightMm = masterDimsObj?.heightMm ?: 0.0,
                                    widthMm = masterDimsObj?.widthMm ?: 0.0,
                                    thicknessMm = masterSpec?.thicknessMm,
                                    screenToBodyPct = masterSpec?.screenToBodyPct
                                        ?: masterSpec?.bodyToScreenPct?.takeIf { it > 0.0 }?.let { String.format(Locale.US, "%.1f%%", it) },
                                    screenAreaCm2 = masterSpec?.screenAreaCm2 ?: 0.0,
                                    batteryMah = masterSpec?.batteryMah,
                                    displayPanel = masterSpec?.displayPanel,
                                    imageUrl = masterSpec?.imageUrl,
                                    gsmArenaUrl = masterSpec?.gsmArenaUrl,
                                    specFetched = masterSpec != null,
                                    spec = masterSpec
                                )
                            }
                            val candidateRows = remember(filteredModels, deviceSpecs, masterTech, masterInches, masterDimsObj, result.sparePart, result.displayModel) {
                                filteredModels.map { item ->
                                    val key = DisplayComboEngine.normalizeModelKey(item.name)
                                    val spec = deviceSpecs[key]
                                    val dims = spec?.extractBodyDimensionsMm()
                                    val itemInches = spec?.displayInches ?: 0.0
                                    val itemTech = normalizeDisplayTech(spec?.displayPanel)
                                    val rel = item.crossBrandRelation.takeIf { it != CrossBrandRelation.SAME_BRAND || item.canonicalBrand.isNotBlank() }
                                        ?: DisplayComboParser.resolveCrossBrandRelation(result.displayModel, item.name)
                                    PartsTableRow(
                                        modelKey = key,
                                        name = item.name,
                                        isMaster = false,
                                        canonicalBrand = item.canonicalBrand.ifBlank { DisplayComboParser.canonicalBrandKey(item.name) },
                                        crossBrandRelation = rel,
                                        tierTag = item.tierTag,
                                        marketTag = item.marketTag,
                                        variantNote = item.variantNote,
                                        hitCount = item.hitCount,
                                        displayInches = itemInches,
                                        heightMm = dims?.heightMm ?: 0.0,
                                        widthMm = dims?.widthMm ?: 0.0,
                                        thicknessMm = spec?.thicknessMm,
                                        screenToBodyPct = spec?.screenToBodyPct
                                            ?: spec?.bodyToScreenPct?.takeIf { it > 0.0 }?.let { String.format(Locale.US, "%.1f%%", it) },
                                        screenAreaCm2 = spec?.screenAreaCm2 ?: 0.0,
                                        batteryMah = spec?.batteryMah,
                                        displayPanel = spec?.displayPanel,
                                        imageUrl = spec?.imageUrl,
                                        gsmArenaUrl = spec?.gsmArenaUrl,
                                        specFetched = spec != null,
                                        isSizeMismatch = (result.sparePart == SparePartType.DISPLAY &&
                                            masterInches > 0.0 && itemInches > 0.0 &&
                                            kotlin.math.abs(itemInches - masterInches) >= 0.08) || (key in outlierKeys),
                                        isBodyMismatch = hasCoverDimensionMismatch(result.sparePart, masterDimsObj, dims) || (key in outlierKeys),
                                        isPanelMismatch = result.sparePart == SparePartType.DISPLAY &&
                                            masterTech != null && itemTech != null && masterTech != itemTech,
                                        spec = spec
                                    )
                                }
                            }

                            PartsTableView(
                                masterRow = masterRow,
                                candidateRows = candidateRows,
                                sparePart = result.sparePart,
                                onCopySingle = onCopySingle,
                                onCopyList = onCopyAll,
                                onShareWhatsApp = onShareWhatsApp,
                                onRecheckLive = onRecheckLive,
                                onSearchModel = onSearchModel
                            )
                        }

                    ResultsViewMode.IMAGE -> {
                        val imageRows = remember(filteredModels) { filteredModels.chunked(2) }
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.testTag("compatible_models_2col_image")
                        ) {
                            imageRows.forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowItems.forEach { item ->
                                        val key = DisplayComboEngine.normalizeModelKey(item.name)
                                        val spec = deviceSpecs[key]
                                        val itemDims = spec?.extractBodyDimensionsMm()
                                        val isOutlier = key in outlierKeys
                                        val rel = item.crossBrandRelation.takeIf { it != CrossBrandRelation.SAME_BRAND || item.canonicalBrand.isNotBlank() }
                                            ?: DisplayComboParser.resolveCrossBrandRelation(result.displayModel, item.name)
                                        Surface(
                                            onClick = { onCopySingle(item.name) },
                                            shape = RoundedCornerShape(16.dp),
                                            color = colors.secondaryCard,
                                            border = BorderStroke(if (isOutlier) 1.dp else 0.5.dp, if (isOutlier) amberWarningColor.copy(alpha = 0.65f) else colors.border),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Column(
                                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                DevicePhotoThumbnail(
                                                    imageUrl = spec?.imageUrl,
                                                    contentDescription = item.name,
                                                    fallbackPart = result.sparePart,
                                                    width = 96.dp,
                                                    height = 118.dp
                                                )
                                                Text(
                                                    text = item.name,
                                                    style = partsTextStyle(12f, FontWeight.Bold, colors.textPrimary),
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    textAlign = TextAlign.Center
                                                )
                                                val specMeta = buildList {
                                                    if ((spec?.displayInches ?: 0.0) > 3.5) {
                                                        add(String.format(Locale.US, "%.2f\"", spec?.displayInches ?: 0.0))
                                                    }
                                                    itemDims?.let { add(it.formatCompactNoUnit() + " mm") }
                                                }.joinToString(" • ")
                                                if (specMeta.isNotBlank()) {
                                                    Text(
                                                        text = specMeta,
                                                        style = partsTextStyle(
                                                            10f,
                                                            if (isOutlier) FontWeight.Bold else FontWeight.Medium,
                                                            if (isOutlier) amberWarningColor else colors.textSecondary,
                                                            tabular = true
                                                        ),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                if (isOutlier) {
                                                    Surface(shape = CircleShape, color = amberWarningColor.copy(alpha = 0.16f)) {
                                                        Text(
                                                            text = "Size Mismatch",
                                                            style = partsTextStyle(9f, FontWeight.Bold, amberWarningColor),
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                } else if (rel != CrossBrandRelation.SAME_BRAND) {
                                                    val relTint = if (rel == CrossBrandRelation.CROSS_BRAND) Color(0xFFA855F7) else Color(0xFF38BDF8)
                                                    Surface(shape = CircleShape, color = relTint.copy(alpha = 0.16f)) {
                                                        Text(
                                                            text = rel.label,
                                                            style = partsTextStyle(9.5f, FontWeight.Bold, relTint),
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    ResultsViewMode.COMPARE -> {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.testTag("compatible_models_compare_list")
                        ) {
                            filteredModels.forEach { item ->
                                val key = DisplayComboEngine.normalizeModelKey(item.name)
                                val spec = deviceSpecs[key]
                                val itemDims = spec?.extractBodyDimensionsMm()
                                val itemInches = spec?.displayInches ?: 0.0
                                val itemTech = normalizeDisplayTech(spec?.displayPanel)
                                val isOutlier = key in outlierKeys
                                val dimMismatch = hasCoverDimensionMismatch(result.sparePart, masterDims, itemDims) || isOutlier
                                val panelMismatch = result.sparePart == SparePartType.DISPLAY &&
                                    masterTech != null && itemTech != null && masterTech != itemTech
                                val sizeMismatch = (result.sparePart == SparePartType.DISPLAY &&
                                    masterInches > 0.0 && itemInches > 0.0 &&
                                    kotlin.math.abs(itemInches - masterInches) >= 0.08) || isOutlier
                                val rel = item.crossBrandRelation.takeIf { it != CrossBrandRelation.SAME_BRAND || item.canonicalBrand.isNotBlank() }
                                    ?: DisplayComboParser.resolveCrossBrandRelation(result.displayModel, item.name)
                                val hasWarn = dimMismatch || panelMismatch || sizeMismatch
                                Surface(
                                    onClick = { onCopySingle(item.name) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = colors.secondaryCard,
                                    border = BorderStroke(if (hasWarn) 1.dp else 0.5.dp, if (hasWarn) amberWarningColor.copy(alpha = 0.65f) else colors.border),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        DevicePhotoThumbnail(
                                            imageUrl = spec?.imageUrl,
                                            contentDescription = item.name,
                                            fallbackPart = result.sparePart,
                                            width = 46.dp,
                                            height = 58.dp
                                        )
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(
                                                    text = item.name,
                                                    style = partsTextStyle(12.5f, FontWeight.Bold, colors.textPrimary),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (rel != CrossBrandRelation.SAME_BRAND) {
                                                    val relTint = if (rel == CrossBrandRelation.CROSS_BRAND) Color(0xFFA855F7) else Color(0xFF38BDF8)
                                                    Surface(shape = CircleShape, color = relTint.copy(alpha = 0.16f)) {
                                                        Text(
                                                            text = rel.label,
                                                            style = partsTextStyle(9f, FontWeight.Bold, relTint),
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            val dispDelta = when {
                                                masterInches > 0.0 && itemInches > 0.0 ->
                                                    String.format(Locale.US, "Screen: %.2f\" vs %.2f\"", itemInches, masterInches)
                                                itemInches > 0.0 -> String.format(Locale.US, "Screen: %.2f\"", itemInches)
                                                else -> "Screen: pending"
                                            }
                                            val bodyDelta = when {
                                                masterDims != null && itemDims != null ->
                                                    "Body: ${itemDims.formatCompactNoUnit()} vs ${masterDims.formatCompactNoUnit()} mm"
                                                itemDims != null -> "Body: ${itemDims.formatShort()}"
                                                else -> "Body: pending"
                                            }
                                            Text(
                                                text = dispDelta,
                                                style = partsTextStyle(10.5f, if (sizeMismatch) FontWeight.Bold else FontWeight.Medium, if (sizeMismatch) amberWarningColor else colors.textSecondary, tabular = true),
                                                maxLines = 1
                                            )
                                            Text(
                                                text = bodyDelta,
                                                style = partsTextStyle(10.5f, if (dimMismatch) FontWeight.Bold else FontWeight.Medium, if (dimMismatch) amberWarningColor else colors.textSecondary, tabular = true),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    ResultsViewMode.GRID -> {
                        val rows = remember(filteredModels) { filteredModels.chunked(3) }

                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.testTag("compatible_models_3col_grid")
                        ) {
                            rows.forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowItems.forEach { item ->
                                        val key = DisplayComboEngine.normalizeModelKey(item.name)
                                        val spec = deviceSpecs[key]
                                        val isConfirmedSameCode = item.confidence == ComboConfidence.SAME_CODE
                                        val itemInches = spec?.displayInches ?: 0.0
                                        val itemTech = normalizeDisplayTech(spec?.displayPanel)
                                        val itemDims = spec?.extractBodyDimensionsMm()
                                        val isOutlier = key in outlierKeys
                                        val rel = item.crossBrandRelation.takeIf { it != CrossBrandRelation.SAME_BRAND || item.canonicalBrand.isNotBlank() }
                                            ?: DisplayComboParser.resolveCrossBrandRelation(result.displayModel, item.name)
                                        val hasCoverDimMismatch = hasCoverDimensionMismatch(result.sparePart, masterDims, itemDims)
                                        val hasDisplayPanelMismatch = result.sparePart == SparePartType.DISPLAY &&
                                            masterTech != null && itemTech != null && masterTech != itemTech
                                        val hasDisplaySizeMismatch = result.sparePart == SparePartType.DISPLAY &&
                                            masterInches > 0.0 && itemInches > 0.0 &&
                                            kotlin.math.abs(itemInches - masterInches) >= 0.08
                                        val hasAnySpecMismatch = hasDisplayPanelMismatch || hasDisplaySizeMismatch || hasCoverDimMismatch || isOutlier
                                        val panelMismatchLabel = if (hasDisplayPanelMismatch) "$itemTech ≠ $masterTech" else null
                                        val dimMismatchLabel = when {
                                            hasCoverDimMismatch && itemDims != null && masterDims != null ->
                                                "${itemDims.formatCompactNoUnit()} ≠ ${masterDims.formatCompactNoUnit()} mm"
                                            isOutlier && itemInches > 0.0 && masterInches > 0.0 ->
                                                String.format(Locale.US, "%.2f\" ≠ %.2f\"", itemInches, masterInches)
                                            isOutlier -> "Size Mismatch"
                                            else -> null
                                        }
                                        val sizeLabel = remember(spec, hasDisplaySizeMismatch, masterInches, result.sparePart, itemDims, hasCoverDimMismatch, isOutlier) {
                                            if (result.sparePart.isCover && itemDims != null && !hasCoverDimMismatch && !isOutlier) {
                                                itemDims.formatShort()
                                            } else if (itemInches > 0.0 && (!result.sparePart.isCover || isOutlier)) {
                                                if (hasDisplaySizeMismatch || isOutlier) String.format(Locale.US, "%.2f\" ≠ %.2f\"", itemInches, masterInches)
                                                else String.format(Locale.US, "%.2f\"", itemInches)
                                            } else null
                                        }
                                        val borderColor = when {
                                            hasAnySpecMismatch -> amberWarningColor.copy(alpha = 0.65f)
                                            isConfirmedSameCode -> Color(0xFF22C55E).copy(alpha = 0.45f)
                                            rel == CrossBrandRelation.CROSS_BRAND -> Color(0xFFA855F7).copy(alpha = 0.45f)
                                            else -> colors.border
                                        }

                                        Surface(
                                            onClick = { onCopySingle(item.name) },
                                            shape = RoundedCornerShape(14.dp),
                                            color = colors.secondaryCard,
                                            border = BorderStroke(if (hasAnySpecMismatch || isConfirmedSameCode || rel == CrossBrandRelation.CROSS_BRAND) 1.dp else 0.5.dp, borderColor),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                DevicePhotoThumbnail(
                                                    imageUrl = spec?.imageUrl,
                                                    contentDescription = item.name,
                                                    fallbackPart = result.sparePart,
                                                    width = 52.dp,
                                                    height = 66.dp
                                                )
                                                Text(
                                                    text = item.name,
                                                    style = partsTextStyle(11f, FontWeight.SemiBold, colors.textPrimary),
                                                    maxLines = 2,
                                                    minLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    textAlign = TextAlign.Center
                                                )
                                                if (rel != CrossBrandRelation.SAME_BRAND) {
                                                    val relTint = if (rel == CrossBrandRelation.CROSS_BRAND) Color(0xFFA855F7) else Color(0xFF38BDF8)
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = relTint.copy(alpha = 0.16f),
                                                        modifier = Modifier.testTag("cross_brand_badge_${DisplayComboEngine.normalizeModelKey(item.name)}")
                                                    ) {
                                                        Text(
                                                            text = rel.label,
                                                            style = partsTextStyle(8.5f, FontWeight.Bold, relTint),
                                                            maxLines = 1,
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                                        )
                                                    }
                                                }
                                                if (dimMismatchLabel != null) {
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = amberWarningColor.copy(alpha = 0.16f),
                                                        modifier = Modifier.testTag("dim_mismatch_badge_${DisplayComboEngine.normalizeModelKey(item.name)}")
                                                    ) {
                                                        Text(
                                                            text = dimMismatchLabel,
                                                            style = partsTextStyle(8.5f, FontWeight.Bold, amberWarningColor, tabular = true),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                                if (panelMismatchLabel != null) {
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = amberWarningColor.copy(alpha = 0.16f),
                                                        modifier = Modifier.testTag("panel_mismatch_badge_${DisplayComboEngine.normalizeModelKey(item.name)}")
                                                    ) {
                                                        Text(
                                                            text = panelMismatchLabel,
                                                            style = partsTextStyle(9f, FontWeight.Bold, amberWarningColor),
                                                            maxLines = 1,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                                if (sizeLabel != null) {
                                                    Text(
                                                        text = sizeLabel,
                                                        style = partsTextStyle(
                                                            9.5f,
                                                            if (hasDisplaySizeMismatch) FontWeight.Bold else FontWeight.Medium,
                                                            if (hasDisplaySizeMismatch) amberWarningColor else colors.textSecondary,
                                                            tabular = true
                                                        ),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                if (!item.marketTag.isNullOrBlank()) {
                                                    val marketTint = if (item.marketTag.equals("India", ignoreCase = true)) colors.accent else colors.textSecondary
                                                    Surface(shape = CircleShape, color = marketTint.copy(alpha = 0.14f)) {
                                                        Text(
                                                            text = item.marketTag,
                                                            style = partsTextStyle(9f, FontWeight.Bold, marketTint),
                                                            maxLines = 1,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                                val tierLabel = item.tierTag?.trim()?.takeIf { it.isNotEmpty() }
                                                val badgeLabel = tierLabel ?: if (isConfirmedSameCode) "Same Code" else if (result.sparePart.isCover) "Verify Cutout" else "Verify Flex"
                                                val badgeColor = when (tierLabel?.lowercase(Locale.US)) {
                                                    "direct" -> Color(0xFF22C55E)
                                                    "universal" -> Color(0xFF3B82F6)
                                                    "verify ic", "verify cutout" -> Color(0xFFF59E0B)
                                                    else -> if (isConfirmedSameCode) Color(0xFF22C55E) else colors.textSecondary
                                                }
                                                val showConsensus = item.hitCount >= 2
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = badgeColor.copy(alpha = if (tierLabel != null || isConfirmedSameCode) 0.14f else 0.10f)
                                                    ) {
                                                        Text(
                                                            text = badgeLabel,
                                                            style = partsTextStyle(9f, FontWeight.Bold, badgeColor),
                                                            maxLines = 1,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.5.dp)
                                                        )
                                                    }
                                                    if (showConsensus) {
                                                        Surface(shape = CircleShape, color = colors.accent.copy(alpha = 0.14f)) {
                                                            Text(
                                                                text = "${item.hitCount}x",
                                                                style = partsTextStyle(9f, FontWeight.Bold, colors.accent, tabular = true),
                                                                maxLines = 1,
                                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.5.dp)
                                                            )
                                                        }
                                                    }
                                                    if (!item.variantNote.isNullOrBlank()) {
                                                        Surface(
                                                            onClick = { activeVariantNoteItem = item },
                                                            shape = CircleShape,
                                                            color = amberWarningColor.copy(alpha = 0.16f),
                                                            modifier = Modifier
                                                                .minimumInteractiveComponentSize()
                                                                .testTag("variant_note_btn_${DisplayComboEngine.normalizeModelKey(item.name)}")
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.Info,
                                                                contentDescription = "Variant note: ${item.variantNote}",
                                                                tint = amberWarningColor,
                                                                modifier = Modifier.padding(3.dp).size(12.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    repeat(3 - rowItems.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
                }

                activeVariantNoteItem?.let { noteItem ->
                    AlertDialog(
                        onDismissRequest = { activeVariantNoteItem = null },
                        containerColor = colors.card,
                        title = { Text(noteItem.name, style = partsTextStyle(15f, FontWeight.Bold, colors.textPrimary)) },
                        text = { Text(noteItem.variantNote.orEmpty(), style = partsTextStyle(13f, color = colors.textSecondary)) },
                        confirmButton = {
                            TextButton(onClick = { activeVariantNoteItem = null }) {
                                Text("Got it", style = partsTextStyle(13f, FontWeight.SemiBold, colors.accent))
                            }
                        }
                    )
                }
            } else if (!isStreaming) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.secondaryCard,
                    border = BorderStroke(0.5.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (uniqueCodes.isNotEmpty()) {
                                "Found ${uniqueCodes.size} hardware ${if (uniqueCodes.size == 1) "code" else "codes"} — search them to discover matching models"
                            } else {
                                "No verified cross-compatible ${result.sparePart.label.lowercase(Locale.US)} models found yet"
                            },
                            style = partsTextStyle(13f, FontWeight.SemiBold, colors.textPrimary)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (uniqueCodes.isNotEmpty()) {
                                Button(
                                    onClick = { onSearchAllCodes(uniqueCodes) },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Text("Search All Part Codes", style = partsTextStyle(12f, FontWeight.Bold, colors.onAccent), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            OutlinedButton(
                                onClick = onRecheckLive,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Re-Check Live", style = partsTextStyle(12f, FontWeight.SemiBold), maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Hide Fitment Notes completely if blank or fails fragment/boilerplate validation
            val validNotes = remember(result.notes, result.sparePart) {
                result.notes.lineSequence()
                    .map { it.trim() }
                    .filter { DisplayComboParser.isGenuineTechnicianNote(it, isCoverPart = result.sparePart.isCover) }
                    .distinct()
                    .take(2)
                    .joinToString("\n")
            }
            if (validNotes.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.accent.copy(alpha = 0.08f),
                    border = BorderStroke(0.5.dp, colors.accent.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Fitment Notes", style = partsTextStyle(12f, FontWeight.Bold, colors.accent))
                        Text(validNotes, style = partsTextStyle(12f, color = colors.textPrimary))
                    }
                }
            }

            // Clean single-line Source domain caption at bottom
            if (sources.isNotEmpty()) {
                Text(
                    text = "Source: ${sources.take(4).joinToString(" • ")}",
                    style = partsTextStyle(11f, color = colors.textSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CaptchaVerificationSheet(
    laneIndex: Int,
    bannerText: String,
    extractedCount: Int,
    onContinue: () -> Unit,
    onSkipAndShow: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = NeoTheme.colors
    var isPageReady by remember { mutableStateOf(false) }

    DisposableEffect(laneIndex) {
        AiModeWebViewPool.setLaneInteractive(laneIndex, true)
        onDispose {
            AiModeWebViewPool.returnLaneToRootHost(laneIndex)
        }
    }

    // Auto-flush cookies & auto-resume remaining prompts as soon as URL leaves /sorry/ and isn't blocked
    LaunchedEffect(laneIndex) {
        var sawChallenge = true
        while (isActive) {
            delay(1_200L)
            val wv = AiModeWebViewPool.getLane(laneIndex) ?: continue
            val currentUrl = withContext(Dispatchers.Main.immediate) { wv.url.orEmpty().lowercase(Locale.US) }
            if (currentUrl.contains("/sorry/")) {
                sawChallenge = true
                continue
            }
            if (sawChallenge && currentUrl.contains("/search?")) {
                val rawProbe = evaluateJsSuspended(wv, DisplayComboEngine.buildLightProbeJs())
                val probe = withContext(Dispatchers.Default) {
                    DisplayComboEngine.parseProbePayload(rawProbe)
                }
                if (!probe.blocked) {
                    AiModeWebViewPool.flushCookies()
                    onContinue()
                    break
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.card,
            border = BorderStroke(1.dp, colors.border),
            tonalElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 16.dp)
                .testTag("captcha_verification_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Verify you're human",
                            style = partsTextStyle(15f, FontWeight.Bold, colors.textPrimary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = bannerText,
                            style = partsTextStyle(12f, FontWeight.Medium, colors.textSecondary),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = {
                            AiModeWebViewPool.getLane(laneIndex)?.let { wv ->
                                wv.post { runCatching { wv.reload() } }
                            }
                        },
                        modifier = Modifier.testTag("captcha_reload_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Reload verification page",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("captcha_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close verification dialog",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 500.dp, max = 640.dp)
                        .height(540.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.background),
                    contentAlignment = Alignment.Center
                ) {
                    if (!isPageReady) {
                        CircularProgressIndicator(
                            color = colors.accent,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    AndroidView(
                        factory = { ctx ->
                            FrameLayout(ctx).apply {
                                layoutParams = FrameLayout.LayoutParams(
                                    FrameLayout.LayoutParams.MATCH_PARENT,
                                    FrameLayout.LayoutParams.MATCH_PARENT
                                )
                            }.also { frame ->
                                AiModeWebViewPool.attachLaneSafely(ctx, laneIndex, frame)
                                isPageReady = true
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            AiModeWebViewPool.flushCookies()
                            onContinue()
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("captcha_continue_button")
                    ) {
                        Text("Continue", style = partsTextStyle(13f, FontWeight.Bold, colors.onAccent))
                    }
                    OutlinedButton(
                        onClick = onSkipAndShow,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("captcha_skip_button")
                    ) {
                        Text(
                            text = "Skip & Show ($extractedCount)",
                            style = partsTextStyle(12f, FontWeight.SemiBold, tabular = true),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DevicePhotoThumbnail(
    imageUrl: String?,
    contentDescription: String,
    fallbackPart: SparePartType,
    width: Dp,
    height: Dp
) {
    val context = LocalContext.current
    val colors = NeoTheme.colors
    val safeUrl = imageUrl?.trim()?.takeIf { GsmArenaRepository.isTrustedDeviceImageUrl(it) }

    Box(
        modifier = Modifier
            .size(width = width, height = height)
            .clip(RoundedCornerShape(11.dp))
            .background(if (colors.isDark) Color(0xFFF3F5FA) else Color(0xFFF4F6FB)),
        contentAlignment = Alignment.Center
    ) {
        if (safeUrl != null) {
            val request = remember(safeUrl) {
                ImageRequest.Builder(context)
                    .data(safeUrl)
                    .size(160, 200)
                    .addHeader("User-Agent", GsmArenaRepository.userAgentForImageUrl(safeUrl))
                    .addHeader("Referer", GsmArenaRepository.refererForImageUrl(safeUrl))
                    .crossfade(120)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build()
            }
            SubcomposeAsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                loading = {
                    Icon(
                        imageVector = Icons.Default.Smartphone,
                        contentDescription = null,
                        tint = Color(0xFF94A3B8),
                        modifier = Modifier.size(width * 0.45f)
                    )
                },
                error = {
                    SparePartArtwork(partType = fallbackPart, size = minOf(width, height) * 0.85f)
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(3.dp)
            )
        } else {
            SparePartArtwork(partType = fallbackPart, size = minOf(width, height) * 0.85f)
        }
    }
}

@Composable
private fun ComboActionPill(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = colors.secondaryCard,
        border = BorderStroke(0.5.dp, colors.border),
        modifier = modifier.defaultMinSize(minHeight = 48.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            Text(
                text = label,
                style = partsTextStyle(10.5f, FontWeight.SemiBold, tint),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun buildShareText(result: DisplayComboResult): String {
    return buildString {
        appendLine("${result.displayModel} — ${result.sparePart.groupTitle}")
        if (result.compatibleModels.isNotEmpty()) {
            appendLine()
            appendLine("Matching Models:")
            result.compatibleModels.forEachIndexed { i, m ->
                val extra = if (m.note.isNotBlank()) " (${m.note})" else ""
                appendLine("${i + 1}. ${m.name}$extra")
            }
        }
        if (result.notes.isNotBlank()) {
            appendLine()
            appendLine("Notes:")
            appendLine(result.notes)
        }
        appendLine()
        append("Glass Finder • Developed by Mohammed Aakif")
    }
}
