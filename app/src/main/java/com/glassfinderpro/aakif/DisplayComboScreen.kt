package com.glassfinderpro.aakif

import android.content.Intent
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.PushPin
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
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.semantics.semantics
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
import com.glassfinderpro.aakif.ui.theme.LocalAppUiConfig
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import com.glassfinderpro.aakif.ui.theme.PremiumCardBorder
import com.glassfinderpro.aakif.ui.theme.PremiumTileBottom
import com.glassfinderpro.aakif.ui.theme.PremiumTileTop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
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
import java.util.concurrent.atomic.AtomicBoolean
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
    GRID("Grid", Icons.Default.GridView),
    IMAGE("Image", Icons.Default.Image)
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

internal fun DeviceSpecEntity.extractBodyDimensionsMm(): BodyDimensionsMm? {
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

private fun formatCardDisplayName(rawName: String): String =
    DisplayComboParser.cleanModelSuffixesAndDupes(rawName).ifBlank { rawName.trim() }

private fun shouldSuppressMismatchedImage(
    part: SparePartType,
    masterSpec: DeviceSpecEntity?,
    candidateSpec: DeviceSpecEntity?
): Boolean {
    if (masterSpec == null || candidateSpec == null) return false
    if (masterSpec.isTablet() != candidateSpec.isTablet()) return true
    val mIn = masterSpec.verifiedInches?.toDouble()?.takeIf { it > 3.5 }
        ?: masterSpec.displayInches.takeIf { it > 3.5 } ?: return false
    val cIn = candidateSpec.verifiedInches?.toDouble()?.takeIf { it > 3.5 }
        ?: candidateSpec.displayInches.takeIf { it > 3.5 } ?: return false
    val delta = kotlin.math.abs(cIn - mIn)
    return if (part == SparePartType.DISPLAY || part.isCover) {
        delta >= 0.45
    } else {
        delta >= 1.2
    }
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
        if (AiModeWebViewPool.isPoolDestroyed()) return@withContext null
        withTimeoutOrNull(900L) {
            suspendCancellableCoroutine { cont ->
                try {
                    webView.evaluateJavascript(script) { raw ->
                        if (cont.isActive) runCatching { cont.resume(raw) }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    if (cont.isActive) runCatching { cont.resume(null) }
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
    partGroup: PartGroup = PartGroup.SPARE_PART,
    glassRecentSearches: List<RecentSearch>? = null,
    pinnedGlassItems: List<PinnedGlassItem>? = null,
    onDeleteGlassRecentSearch: ((String) -> Unit)? = null,
    onRemovePinnedGlass: ((String) -> Unit)? = null,
    onFindTemperedGlass: (String) -> Unit = {},
    onFindSpareParts: (String, SparePartType) -> Unit = { _, _ -> },
    onFindCover: (String, SparePartType) -> Unit = { _, _ -> }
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
    val pinnedStorage = remember { PinnedGlassStorage(context.applicationContext) }
    val allHistoryEntities by repository.observeRecent(500).collectAsStateWithLifecycle(initialValue = emptyList())
    val fallbackGlassRecents by remember(glassRecentSearches == null) {
        if (glassRecentSearches == null) db.searchDao().getRecentSearches() else flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val fallbackPinnedGlass by remember(pinnedGlassItems == null) {
        if (pinnedGlassItems == null) pinnedStorage.pinnedItems else flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val effectiveGlassRecents = glassRecentSearches ?: fallbackGlassRecents
    val effectivePinnedGlass = pinnedGlassItems ?: fallbackPinnedGlass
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

    // History tab state (unified across Glass, Spare Parts, and Covers)
    var historyQuery by remember { mutableStateOf("") }
    var historyScope by remember { mutableStateOf(UnifiedHistoryCategory.ALL) }
    var historyFilter by remember { mutableStateOf(HistoryPartFilter.ALL) }
    var showClearAllDialog by remember { mutableStateOf(false) }
    var pendingDeleteHistoryEntry by remember { mutableStateOf<UnifiedHistoryEntry?>(null) }
    var pinnedHistoryKeys by remember { mutableStateOf(HistoryShopStore.loadPinnedKeys(context)) }
    var historyShopNotes by remember { mutableStateOf(HistoryShopStore.loadNotes(context)) }
    var editingNoteEntity by remember { mutableStateOf<DisplayComboEntity?>(null) }
    var noteDraftText by remember { mutableStateOf("") }
    val unifiedHistoryEntries = remember(
        allHistoryEntities,
        effectiveGlassRecents,
        effectivePinnedGlass,
        pinnedHistoryKeys,
        historyShopNotes
    ) {
        UnifiedHistoryIndex.buildEntries(
            comboEntities = allHistoryEntities,
            glassRecentSearches = effectiveGlassRecents,
            pinnedGlassItems = effectivePinnedGlass,
            pinnedHistoryKeys = pinnedHistoryKeys,
            shopNotes = historyShopNotes
        )
    }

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
    var selectedModelForSheet by remember(partGroup) { mutableStateOf<CompatibleComboModel?>(null) }

    // Always-on 5-prompt parallel sweep state
    var sweepJob by remember { mutableStateOf<Job?>(null) }
    var sweepGeneration by remember { mutableIntStateOf(0) }
    var sweepQueue by remember { mutableStateOf<List<SweepRoundSpec>>(emptyList()) }
    var sweepStatuses by remember { mutableStateOf<List<SweepRoundStatus>>(emptyList()) }
    var sweepRoundGains by remember { mutableStateOf<Map<Int, Int>>(emptyMap()) }
    var sweepHighWaterProgress by remember { mutableFloatStateOf(0f) }
    var sweepCompletedRounds by remember { mutableIntStateOf(0) }
    var sweepPausedAtIndex by remember { mutableIntStateOf(-1) }
    var isSweepPaused by remember { mutableStateOf(false) }
    var accumulatedModels by remember { mutableStateOf<List<CompatibleComboModel>>(emptyList()) }
    var accumulatedCodes by remember { mutableStateOf<List<String>>(emptyList()) }
    var accumulatedSources by remember { mutableStateOf<List<String>>(emptyList()) }
    var accumulatedNotes by remember { mutableStateOf<List<String>>(emptyList()) }
    var accumulatedPanelSummary by remember { mutableStateOf("") }
    var accumulatedExcerpt by remember { mutableStateOf("") }
    var accumulatedSchema by remember(partGroup) { mutableStateOf<NormalizedPartSchema?>(null) }

    var isSearching by remember { mutableStateOf(false) }
    var isBackgroundRefreshing by remember { mutableStateOf(false) }
    var backgroundRefreshBaseCount by remember { mutableIntStateOf(0) }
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

    val isDisposed = remember { AtomicBoolean(false) }
    val sweepExceptionHandler = remember { CoroutineExceptionHandler { _, _ -> } }

    // Idle WebView pre-warm into the root MainActivity hidden host (never on app cold start)
    LaunchedEffect(Unit) {
        delay(180L)
        if (isActive && !isDisposed.get()) {
            runCatching { AiModeWebViewPool.preWarm(context) }
        }
    }

    // Wire lane callbacks safely; pooled WebViews stay permanently owned by root AiModeWebViewHost
    DisposableEffect(ownerTag) {
        isDisposed.set(false)
        for (lane in 0..1) {
            AiModeWebViewPool.updateLaneCallbacks(
                laneIndex = lane,
                onProgressChanged = { p ->
                    if (!isDisposed.get()) {
                        if (lane == 0) lane0Progress = p else lane1Progress = p
                    }
                },
                onPageStarted = { _ -> },
                onPageFinished = { _ -> }
            )
        }
        AiModeWebViewPool.setRenderCrashListener { crashedLane ->
            if (!isDisposed.get() && isSearching && AiModeWebViewPool.isOwnedBy(ownerTag)) {
                runCatching { showSnackbar("Browser lane ${crashedLane + 1} restarted safely.") }
            }
        }
        onDispose {
            isDisposed.set(true)
            sweepGeneration++
            sweepJob?.cancel()
            sweepJob = null
            if (showCaptchaSheet) {
                runCatching { AiModeWebViewPool.returnLaneToRootHost(captchaLaneIndex) }
                showCaptchaSheet = false
            }
            if (AiModeWebViewPool.isOwnedBy(ownerTag)) {
                runCatching { AiModeWebViewPool.releaseSweep(ownerTag) }
                runCatching { AiModeWebViewPool.stopAll() }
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
    // Always hydrate masterSpec first so candidates can be validated against master display size.
    LaunchedEffect(activeResult?.modelKey, activeResult?.compatibleModels?.size) {
        val res = activeResult ?: return@LaunchedEffect
        if (res.compatibleModels.isEmpty() && res.displayModel.isBlank()) return@LaunchedEffect
        val enforceSizeMatch = res.sparePart == SparePartType.DISPLAY || res.sparePart.isCover
        val masterKey = DisplayComboEngine.normalizeModelKey(res.displayModel)
        val targets = buildList {
            add(res.displayModel)
            res.compatibleModels.forEach { add(it.name) }
        }.distinctBy { DisplayComboEngine.normalizeModelKey(it) }

        val uncachedTargets = targets.filter { modelName ->
            val key = DisplayComboEngine.normalizeModelKey(modelName)
            key.length >= 2 && !deviceSpecs.containsKey(key)
        }
        if (uncachedTargets.isNotEmpty()) {
            val batchLocal = try {
                withContext(Dispatchers.IO) { gsmRepo.getLocalSpecsBatch(uncachedTargets) }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                emptyMap()
            }
            if (!isActive || isDisposed.get()) return@LaunchedEffect
            if (batchLocal.isNotEmpty()) {
                batchLocal.forEach { (k, spec) ->
                    deviceSpecs[k] = spec
                    comboVm.cachedDeviceSpecs[k] = spec
                }
            }
        }

        // Hydrate master device first if still missing so masterDisplayInches is available
        if (masterKey.length >= 2 && !deviceSpecs.containsKey(masterKey) && fetchingSpecs[masterKey] != true) {
            fetchingSpecs[masterKey] = true
            try {
                val masterSlug = DisplayComboParser.buildLookupSlug(res.displayModel).ifBlank { res.displayModel }
                val fetchedMaster = try {
                    withContext(Dispatchers.IO) { gsmRepo.getOrFetchDeviceSpec(masterSlug) }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    null
                }
                if (isActive && !isDisposed.get()) {
                    if (fetchedMaster != null) {
                        comboVm.cachedDeviceSpecs[masterKey] = fetchedMaster
                        comboVm.cachedMissingSpecKeys.remove(masterKey)
                    } else {
                        comboVm.cachedMissingSpecKeys.add(masterKey)
                    }
                    deviceSpecs[masterKey] = fetchedMaster
                }
            } finally {
                withContext(NonCancellable + Dispatchers.Main.immediate) {
                    if (!isDisposed.get()) {
                        fetchingSpecs.remove(masterKey)
                    }
                }
            }
        }

        val masterInches = deviceSpecs[masterKey]?.let { ms ->
            ms.verifiedInches?.toDouble()?.takeIf { it > 3.5 } ?: ms.displayInches.takeIf { it > 3.5 }
        }

        val stillMissing = targets.filter { modelName ->
            val key = DisplayComboEngine.normalizeModelKey(modelName)
            if (key.length < 2 || key == masterKey || fetchingSpecs[key] == true) return@filter false
            val existing = deviceSpecs[key]
            if (existing == null) return@filter !deviceSpecs.containsKey(key)
            // Re-verify pre-cached conflicting specs when master display size is known
            enforceSizeMatch && masterInches != null &&
                shouldSuppressMismatchedImage(res.sparePart, deviceSpecs[masterKey], existing)
        }
        if (stillMissing.isEmpty()) return@LaunchedEffect

        val semaphore = Semaphore(4)
        stillMissing.forEach { modelName ->
            val key = DisplayComboEngine.normalizeModelKey(modelName)
            fetchingSpecs[key] = true
            launch(Dispatchers.IO + sweepExceptionHandler) {
                semaphore.withPermit {
                    try {
                        if (!isActive || isDisposed.get()) return@withPermit
                        val lookupSlug = DisplayComboParser.buildLookupSlug(modelName).ifBlank { modelName }
                        val spec = try {
                            gsmRepo.getOrFetchDeviceSpec(
                                lookupSlug,
                                masterDisplayInches = masterInches,
                                strictSizeReject = enforceSizeMatch
                            )
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (_: Throwable) {
                            null
                        }
                        if (!isActive || isDisposed.get()) return@withPermit
                        if (spec != null) {
                            comboVm.cachedDeviceSpecs[key] = spec
                            comboVm.cachedMissingSpecKeys.remove(key)
                        } else {
                            comboVm.cachedMissingSpecKeys.add(key)
                        }
                        withContext(Dispatchers.Main.immediate) {
                            if (isActive && !isDisposed.get()) {
                                deviceSpecs[key] = spec
                            }
                        }
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                        // Never let background hydration crash after sweep completion
                    } finally {
                        withContext(NonCancellable + Dispatchers.Main.immediate) {
                            if (!isDisposed.get()) {
                                fetchingSpecs.remove(key)
                            }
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
        isBackgroundRefreshing = false
        isSweepPaused = false
        needsUserAction = false
        userActionBanner = ""
        lane0Progress = 0
        lane1Progress = 0
        sweepQueue = emptyList()
        sweepStatuses = emptyList()
        sweepRoundGains = emptyMap()
        sweepHighWaterProgress = 0f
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
    ): DisplayComboResult {
        val masterSpec = deviceSpecs[DisplayComboEngine.normalizeModelKey(model)]
        val gatedModels = accumulatedModels.filter { item ->
            val candSpec = deviceSpecs[DisplayComboEngine.normalizeModelKey(item.name)]
            DisplayComboEngine.passesHardwareCompatibilityGate(targetPart, masterSpec, candSpec)
        }
        return DisplayComboResult(
            modelKey = model,
            displayModel = model,
            partType = ComboPartType.fromSparePart(targetPart),
            panelSummary = accumulatedPanelSummary,
            compatibleModels = gatedModels,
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
    }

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
            val cleanSources = payloadSources.filter { !DisplayComboParser.containsScriptOrCssNoise(it) }
            if (cleanSources.isNotEmpty()) {
                accumulatedSources = (accumulatedSources + cleanSources).distinct().take(30)
            }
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
        val mergedSchema = withContext(Dispatchers.Default) {
            DisplayComboEngine.parseAndMergeNormalizedStep(
                existing = accumulatedSchema,
                masterModel = targetModel,
                payload = payload,
                roundSpec = roundSpec,
                isCoverPart = targetPart.isCover
            )
        }
        accumulatedSchema = mergedSchema
        return mergeExtractedResultIntoAccumulator(
            parsed = parsed,
            payloadSources = mergedSchema.sources.ifEmpty { payload.sources },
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
        if (isDisposed.get()) return
        val model = activeLookupModel.ifBlank { DisplayComboEngine.normalizeModelKey(queryText) }
        val targetPart = activeLookupPart
        val completed = sweepCompletedRounds.coerceAtLeast(
            if (accumulatedModels.isNotEmpty() || accumulatedCodes.isNotEmpty()) 1 else 0
        )
        val total = sweepQueue.size.coerceAtLeast(1)
        val safeUrl = AiModeWebViewPool.getLaneUrlSafe(captchaLaneIndex) ?: activeLookupUrl.orEmpty()
        val finalResult = buildLiveResultSnapshot(
            model = model,
            targetPart = targetPart,
            completed = completed,
            total = total,
            sourceUrl = safeUrl
        )

        sweepGeneration++
        sweepJob?.cancel()
        sweepJob = null
        if (showCaptchaSheet) {
            runCatching { AiModeWebViewPool.returnLaneToRootHost(captchaLaneIndex) }
            showCaptchaSheet = false
        }
        runCatching { AiModeWebViewPool.releaseSweep(ownerTag) }
        runCatching { AiModeWebViewPool.stopAll() }
        val wasSilentRefresh = isBackgroundRefreshing
        val prevBaseCount = backgroundRefreshBaseCount
        isSearching = false
        isBackgroundRefreshing = false
        isSweepPaused = false
        needsUserAction = false
        userActionBanner = ""
        activeTab = DisplayComboTab.SEARCH
        errorBanner = null
        if (finalResult.compatibleModels.isNotEmpty() || finalResult.partCodes.isNotEmpty() || activeResult == null) {
            if (!wasSilentRefresh || finalResult.compatibleModels.size >= prevBaseCount) {
                activeResult = finalResult
                activeSources = accumulatedSources
            }
        }
        runCatching { focusManager.clearFocus() }
        runCatching { keyboard?.hide() }

        val hasRealModels = finalResult.compatibleModels.isNotEmpty()
        val hasPartCodes = finalResult.partCodes.isNotEmpty()
        if (hasRealModels) {
            scope.launch(sweepExceptionHandler) {
                try {
                    withContext(Dispatchers.IO) {
                        val existing = repository.getCachedForPart(model, targetPart)
                        val shouldSave = when {
                            isPartialStop && existing != null && existing.compatibleModels.size > finalResult.compatibleModels.size -> false
                            else -> true
                        }
                        if (shouldSave) {
                            repository.savePartResult(finalResult)
                        }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    // Protect post-sweep Room persistence from crashing UI
                }
            }
            runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        }

        val toastMsg = customToast ?: when {
            wasSilentRefresh && hasRealModels && finalResult.compatibleModels.size > prevBaseCount ->
                "Refreshed: ${finalResult.compatibleModels.size} models (+${finalResult.compatibleModels.size - prevBaseCount})"
            wasSilentRefresh -> null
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
        if (!isDisposed.get() && toastMsg != null) {
            runCatching { showSnackbar(toastMsg) }
        }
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
        var dynamicPivotsAdded = dynamicPlan.count { it.isCodePivot && it.index >= 5 }
        var verificationPass1Queued = dynamicPlan.any { it.isVerification && it.verificationPass <= 1 }
        var verificationPass2Queued = dynamicPlan.any { it.isVerification && it.verificationPass >= 2 }
        var pass1VerifiedModels: List<CompatibleComboModel> = emptyList()
        var pass2VerifiedModels: List<CompatibleComboModel> = emptyList()
        var completedCount = sweepCompletedRounds
        val isSingleCodeOnlyPlan = dynamicPlan.size == 1 && dynamicPlan.first().isCodePivot

        sweepJob?.cancel()
        sweepJob = scope.launch(sweepExceptionHandler) {
            try {
                var handledCount = 0
                val laneIdx = 0
                var lastCompletedHref = ""
                var lastCompletedSig = ""
                while (isActive && !isDisposed.get() && sweepGeneration == gen && pendingQueue.isNotEmpty()) {
                    val roundIdx = pendingQueue.removeFirst()
                    if (roundIdx !in dynamicPlan.indices) continue
                    val roundSpec = dynamicPlan[roundIdx]

                    // Prompt 8 (Site Search Fallback): auto-run ONLY when merged models < 8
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
                        if (isDisposed.get() || AiModeWebViewPool.isPoolDestroyed()) null
                        else runCatching { AiModeWebViewPool.acquireOrCreate(context, laneIdx) }.getOrNull()
                    } ?: break

                    val shouldReuseCurrentPage = reuseCurrentPageFirstForRound == roundIdx && handledCount == 0
                    if (handledCount > 0) {
                        val jitterDelay = DisplayComboEngine.nextJitteredPacingDelayMs()
                        delay(jitterDelay)
                        if (!isActive || isDisposed.get() || sweepGeneration != gen) break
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
                            runCatching { wv.url.orEmpty().lowercase(Locale.US) }.getOrDefault("")
                        }
                        if (!reuseProbe.blocked && currentHref.contains("/search?") && !currentHref.contains("/sorry/")) {
                            needsLoadUrl = false
                        }
                    }
                    val shouldSkipInitialProbe = handledCount == 1 && lastCompletedHref.isBlank()
                    val prevHrefSnapshot = if (needsLoadUrl && !shouldSkipInitialProbe) {
                        val rawBefore = evaluateJsSuspended(wv, DisplayComboEngine.buildLightProbeJs())
                        val beforeProbe = withContext(Dispatchers.Default) {
                            DisplayComboEngine.parseProbePayload(rawBefore)
                        }
                        if (beforeProbe.href.isNotBlank()) lastCompletedHref = beforeProbe.href
                        if (beforeProbe.sig.isNotBlank()) lastCompletedSig = beforeProbe.sig
                        lastCompletedHref
                    } else {
                        ""
                    }
                    val prevSigSnapshot = if (needsLoadUrl) lastCompletedSig else ""

                    if (needsLoadUrl) {
                        withContext(Dispatchers.Main.immediate) {
                            if (!isDisposed.get() && !AiModeWebViewPool.isPoolDestroyed()) {
                                runCatching { wv.loadUrl(url) }
                            }
                        }
                    }

                    val roundStart = System.currentTimeMillis()
                    var lastLen = -1
                    var lenStableTicks = 0
                    var barStableTicks = 0
                    var sawNavigationCommit = !needsLoadUrl || prevHrefSnapshot.isBlank()
                    var lastExtractSig = ""
                    var lastPayload: AiModeExtractionPayload? = null
                    var hitBlock = false
                    var blockReason = ""

                    delay(DisplayComboEngine.PROBE_INTERVAL_MS)
                    while (isActive && !isDisposed.get() && sweepGeneration == gen) {
                        val elapsed = (System.currentTimeMillis() - roundStart).coerceAtLeast(0L)
                        lane0Progress = (12 + ((elapsed * 82L) / DisplayComboEngine.PER_PROMPT_TIMEOUT_MS).toInt()).coerceIn(12, 95)
                        if (elapsed >= DisplayComboEngine.PER_PROMPT_TIMEOUT_MS) break

                        // Phase A: lightweight 220ms probe
                        val rawProbe = evaluateJsSuspended(wv, DisplayComboEngine.buildLightProbeJs())
                        if (!isActive || isDisposed.get() || sweepGeneration != gen) break
                        val probe = withContext(Dispatchers.Default) {
                            DisplayComboEngine.parseProbePayload(rawProbe)
                        }

                        if (probe.blocked) {
                            hitBlock = true
                            blockReason = probe.blockReason
                            break
                        }

                        // Critical guard: never extract a stale DOM left over from the previous prompt!
                        if (!sawNavigationCommit) {
                            val hrefChanged = probe.href.isNotBlank() && probe.href != prevHrefSnapshot
                            val sigChanged = probe.sig.isNotBlank() && prevSigSnapshot.isNotBlank() && probe.sig != prevSigSnapshot
                            if ((probe.ready && (hrefChanged || sigChanged)) || elapsed >= 3_200L) {
                                sawNavigationCommit = true
                            } else {
                                delay(DisplayComboEngine.PROBE_INTERVAL_MS)
                                continue
                            }
                        }

                        if (probe.ready && probe.len > 0 && probe.len == lastLen) {
                            lenStableTicks++
                        } else {
                            lastLen = probe.len
                            lenStableTicks = if (probe.ready && probe.len > 0) 1 else 0
                        }
                        if (probe.hasBar) barStableTicks++ else barStableTicks = 0

                        val shouldExtractNow = probe.hasBar || probe.noData || (probe.ready && probe.len > 40 && lenStableTicks >= 2)
                        if (shouldExtractNow) {
                            // Phase B: full multi-format DOM parse on Dispatchers.Default
                            val rawExtract = evaluateJsSuspended(wv, DisplayComboEngine.buildExtractionJs())
                            if (!isActive || isDisposed.get() || sweepGeneration != gen) break
                            val payload = withContext(Dispatchers.Default) {
                                DisplayComboEngine.parseJsPayloadDetailed(rawExtract)
                            }
                            if (payload.blocked) {
                                hitBlock = true
                                blockReason = payload.blockReason
                                break
                            }
                            val prevPayload = lastPayload
                            val hasUsefulContent = payload.bullets.isNotEmpty() || payload.noDataMessage || payload.hasFeedbackBar || payload.text.length >= 40
                            val isStrictlyWeaker = prevPayload != null &&
                                prevPayload.bullets.isNotEmpty() &&
                                payload.bullets.isEmpty() &&
                                payload.text.length < prevPayload.text.length
                            if (hasUsefulContent && !isStrictlyWeaker) {
                                lastPayload = payload
                            }
                            val barFinished = OfflinePartsEngine.shouldFinishFromFeedbackBar(
                                hasBar = probe.hasBar,
                                ready = probe.ready,
                                len = probe.len,
                                lenStableTicks = lenStableTicks,
                                barStableTicks = barStableTicks
                            )
                            val stableWithoutBar = elapsed >= 1_350L &&
                                lenStableTicks >= 3 &&
                                payload.bodySignature.isNotBlank() &&
                                payload.bodySignature == lastExtractSig &&
                                (payload.bullets.isNotEmpty() || (elapsed >= 3_000L && payload.text.length >= 80))
                            if (barFinished || payload.noDataMessage || stableWithoutBar) {
                                if (probe.href.isNotBlank()) lastCompletedHref = probe.href
                                if (probe.sig.isNotBlank()) lastCompletedSig = probe.sig
                                break
                            }
                            lastExtractSig = payload.bodySignature
                        }

                        delay(DisplayComboEngine.PROBE_INTERVAL_MS)
                    }

                    if (hitBlock) {
                        if (isDisposed.get() || !isActive || sweepGeneration != gen) return@launch
                        // Safety fallback: if the optional final verification pass hits a block,
                        // keep the strictly-sanitized local results from Steps 1–6 instead of stalling.
                        if (roundSpec.isVerification && accumulatedModels.isNotEmpty()) {
                            completedCount++
                            sweepCompletedRounds = completedCount
                            sweepStatuses = sweepStatuses.mapIndexed { i, st ->
                                if (i == roundIdx) SweepRoundStatus.DONE_EMPTY else st
                            }
                            continue
                        }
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

                    if (!isActive || isDisposed.get() || sweepGeneration != gen) return@launch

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
                    runCatching { AiModeWebViewPool.flushCookies() }

                    val currentUrl = withContext(Dispatchers.Main.immediate) {
                        runCatching { wv.url ?: url }.getOrDefault(url)
                    }
                    var gainedInRound = false
                    var roundGainCount = 0
                    val prevModels = accumulatedModels.size
                    val roundPayload = lastPayload
                    if (roundSpec.isVerification) {
                        val parsedVerified = if (roundPayload != null) {
                            withContext(Dispatchers.Default) {
                                DisplayComboParser.extractComboResultForPart(
                                    rawText = roundPayload.text,
                                    queryModel = model,
                                    sparePart = targetPart,
                                    sourceUrl = currentUrl,
                                    bullets = roundPayload.bullets,
                                    bulletItems = roundPayload.bulletItems,
                                    defaultTierTag = if (roundSpec.verificationPass >= 2) "2× Verified" else "Direct"
                                ).compatibleModels
                            }
                        } else emptyList()

                        if (roundSpec.verificationPass <= 1) {
                            pass1VerifiedModels = parsedVerified
                            if (parsedVerified.isNotEmpty()) {
                                accumulatedModels = withContext(Dispatchers.Default) {
                                    DisplayComboEngine.reconcileVerifiedModels(
                                        accumulated = accumulatedModels,
                                        verifiedPayloadModels = parsedVerified,
                                        masterModel = model
                                    )
                                }
                                gainedInRound = true
                                roundGainCount = parsedVerified.size
                            }
                            // Enqueue independent Cross-Check 2/2 immediately!
                            if (!verificationPass2Queued && accumulatedModels.isNotEmpty()) {
                                verificationPass2Queued = true
                                val masterSpecForHint = deviceSpecs[DisplayComboEngine.normalizeModelKey(model)]
                                val specHint = DisplayComboEngine.formatMasterSpecHint(targetPart, masterSpecForHint)
                                val pass2Candidates = (parsedVerified.map { it.name } + accumulatedModels.map { it.name }).distinct()
                                val verifySpec2 = DisplayComboEngine.buildVerificationRoundSpec(
                                    masterModel = model,
                                    partType = targetPart,
                                    rawCandidates = pass2Candidates,
                                    index = dynamicPlan.size,
                                    verificationPass = 2,
                                    masterSpecHint = specHint
                                )
                                dynamicPlan.add(verifySpec2)
                                pendingQueue.addLast(verifySpec2.index)
                                sweepQueue = dynamicPlan.toList()
                                sweepStatuses = sweepStatuses + SweepRoundStatus.PENDING
                            }
                        } else {
                            pass2VerifiedModels = parsedVerified
                            accumulatedModels = withContext(Dispatchers.Default) {
                                DisplayComboEngine.reconcileDoubleVerifiedModels(
                                    accumulated = accumulatedModels,
                                    pass1Models = pass1VerifiedModels,
                                    pass2Models = pass2VerifiedModels,
                                    masterModel = model
                                )
                            }
                            gainedInRound = accumulatedModels.isNotEmpty()
                            roundGainCount = accumulatedModels.size
                        }
                    } else if (roundPayload != null) {
                        val (rm, rc) = mergeParsedRoundIntoAccumulator(
                            payload = roundPayload,
                            roundSpec = roundSpec,
                            targetModel = model,
                            targetPart = targetPart,
                            currentUrl = currentUrl
                        )
                        val newlyAdded = (accumulatedModels.size - prevModels).coerceAtLeast(0)
                        gainedInRound = (newlyAdded > 0) || (rm > 0 || rc > 0)
                        roundGainCount = if (newlyAdded > 0) newlyAdded else rm
                    }

                    // Trigger dynamic OEM/battery/board Code-Pivot #1 & #2 IMMEDIATELY once extracted (never on verification step)
                    if (!roundSpec.isVerification && !isSingleCodeOnlyPlan && dynamicPivotsAdded < DisplayComboEngine.MAX_DYNAMIC_CODE_PIVOTS && dynamicPlan.size < 10) {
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
                            pendingQueue.addFirst(newSpec.index)
                            sweepQueue = dynamicPlan.toList()
                            sweepStatuses = sweepStatuses + SweepRoundStatus.PENDING
                            dynamicPivotsAdded++
                        }
                    }

                    // Enqueue Cross-Check 1/2 once all discovery & code-pivot steps finish
                    if (!roundSpec.isVerification && !verificationPass1Queued && pendingQueue.isEmpty() && accumulatedModels.isNotEmpty()) {
                        verificationPass1Queued = true
                        val masterSpecForHint = deviceSpecs[DisplayComboEngine.normalizeModelKey(model)]
                        val specHint = DisplayComboEngine.formatMasterSpecHint(targetPart, masterSpecForHint)
                        val verifySpec1 = DisplayComboEngine.buildVerificationRoundSpec(
                            masterModel = model,
                            partType = targetPart,
                            rawCandidates = accumulatedModels.map { it.name },
                            index = dynamicPlan.size,
                            verificationPass = 1,
                            masterSpecHint = specHint
                        )
                        dynamicPlan.add(verifySpec1)
                        pendingQueue.addLast(verifySpec1.index)
                        sweepQueue = dynamicPlan.toList()
                        sweepStatuses = sweepStatuses + SweepRoundStatus.PENDING
                    }

                    completedCount++
                    sweepCompletedRounds = completedCount
                    if (gainedInRound && roundGainCount > 0) {
                        sweepRoundGains = sweepRoundGains + (roundIdx to roundGainCount)
                    }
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
                        if (nextSpec?.isVerification == true) {
                            if (nextSpec.verificationPass >= 2) {
                                "Cross-check 2/2 • Final audit…"
                            } else {
                                "Cross-check 1/2 • Verifying specs…"
                            }
                        } else {
                            "Step ${(completedCount + 1).coerceAtMost(dynamicPlan.size)}/${dynamicPlan.size} • ${nextSpec?.label ?: "Finding models…"}"
                        }
                    } else {
                        "Finalizing ${accumulatedModels.size} models…"
                    }
                }

                if (sweepGeneration == gen && isActive && !isDisposed.get() && !isSweepPaused) {
                    withContext(Dispatchers.Main.immediate) {
                        if (sweepGeneration == gen && isActive && !isDisposed.get() && !isSweepPaused) {
                            runCatching { commitSweepResults(isPartialStop = false) }
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                if (sweepGeneration == gen && isActive && !isDisposed.get()) {
                    withContext(Dispatchers.Main.immediate) {
                        if (accumulatedModels.isNotEmpty() || accumulatedCodes.isNotEmpty()) {
                            runCatching { commitSweepResults(isPartialStop = true) }
                        } else {
                            isSearching = false
                            isSweepPaused = false
                            runCatching { AiModeWebViewPool.releaseSweep(ownerTag) }
                            runCatching { showSnackbar("Lookup interrupted — tap Re-check to retry.") }
                        }
                    }
                }
            }
        }
    }

    fun triggerLiveLookup(
        rawModel: String,
        partType: SparePartType,
        isCodeLookup: Boolean = false,
        silentRefresh: Boolean = false,
        seedCachedResult: DisplayComboResult? = null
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
            isBackgroundRefreshing = false
            isSweepPaused = false
            needsUserAction = false
            userActionBanner = ""
            lane0Progress = 0
            lane1Progress = 0
        }
        AiModeWebViewPool.resetConcurrency()

        val nowMs = System.currentTimeMillis()
        activeTab = DisplayComboTab.SEARCH
        if (!silentRefresh) {
            activeResult = null
            activeSources = emptyList()
        }
        if (showCaptchaSheet) {
            AiModeWebViewPool.returnLaneToRootHost(captchaLaneIndex)
            showCaptchaSheet = false
        }
        captchaLaneIndex = 0
        focusManager.clearFocus()
        keyboard?.hide()

        accumulatedModels = if (silentRefresh && seedCachedResult != null) seedCachedResult.compatibleModels else emptyList()
        accumulatedCodes = if (silentRefresh && seedCachedResult != null) seedCachedResult.partCodes else emptyList()
        accumulatedSources = emptyList()
        accumulatedNotes = emptyList()
        accumulatedPanelSummary = if (silentRefresh && seedCachedResult != null) seedCachedResult.panelSummary else ""
        accumulatedExcerpt = ""
        accumulatedSchema = null

        sweepQueue = plan
        sweepCompletedRounds = 0
        sweepPausedAtIndex = -1
        sweepStatuses = plan.indices.map { SweepRoundStatus.PENDING }
        sweepRoundGains = emptyMap()
        sweepHighWaterProgress = 0f
        isSweepPaused = false

        activeLookupModel = normalized
        activeLookupPart = partType
        activeLookupUrl = DisplayComboEngine.buildSearchPromptUrl(plan.first().prompt)
        errorBanner = null
        needsUserAction = false
        userActionBanner = ""
        isBackgroundRefreshing = silentRefresh
        backgroundRefreshBaseCount = if (silentRefresh) seedCachedResult?.compatibleModels?.size ?: 0 else 0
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

        // Pre-hydrate master device specs in parallel with Step 1 so hardware gating and
        // Cross-Check spec hints are ready immediately when AI verification steps run.
        if (!effectiveIsCode && !deviceSpecs.containsKey(normalized) && fetchingSpecs[normalized] != true) {
            fetchingSpecs[normalized] = true
            scope.launch(Dispatchers.IO + sweepExceptionHandler) {
                try {
                    val masterSlug = DisplayComboParser.buildLookupSlug(normalized).ifBlank { normalized }
                    val fetchedMaster = runCatching { gsmRepo.getOrFetchDeviceSpec(masterSlug) }.getOrNull()
                    if (!isDisposed.get()) {
                        withContext(Dispatchers.Main.immediate) {
                            if (!isDisposed.get()) {
                                if (fetchedMaster != null) {
                                    comboVm.cachedDeviceSpecs[normalized] = fetchedMaster
                                    comboVm.cachedMissingSpecKeys.remove(normalized)
                                } else {
                                    comboVm.cachedMissingSpecKeys.add(normalized)
                                }
                                deviceSpecs[normalized] = fetchedMaster
                            }
                        }
                    }
                } finally {
                    withContext(NonCancellable + Dispatchers.Main.immediate) {
                        if (!isDisposed.get()) {
                            fetchingSpecs.remove(normalized)
                        }
                    }
                }
            }
        }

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
            sweepRoundGains = emptyMap()
            sweepHighWaterProgress = 0f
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
        sweepRoundGains = emptyMap()
        sweepHighWaterProgress = 0f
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

        scope.launch(sweepExceptionHandler) {
            val codeMatch = if (DisplayComboParser.looksLikePartCode(normalized)) {
                runCatching { ModelCodeMapper.resolve(context, normalized) }.getOrNull()
            } else {
                null
            }
            val candidateAliases = listOfNotNull(
                normalized,
                codeMatch?.takeIf { it.isKnownCode }?.marketingName
            ).distinct()
            val lookupModel = codeMatch?.takeIf { it.isKnownCode }?.marketingName
                ?.let { DisplayComboEngine.normalizeModelKey(it) }
                ?.takeIf { it.length >= 2 }
                ?: normalized

            if (!forceLive) {
                val cached = try {
                    withContext(Dispatchers.IO) {
                        repository.getCachedForPart(normalized, partOverride)
                            ?: repository.getRecentSnapshot(350).let { snapshot ->
                                OfflinePartsEngine.findBestCachedEntity(candidateAliases, partOverride, snapshot)
                                    ?.let { DisplayComboEngine.entityToResult(it, fromCache = true) }
                            }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    null
                }
                if (!isActive || isDisposed.get()) return@launch
                if (cached != null) {
                    stopActiveLookup()
                    activeResult = cached
                    activeSources = emptyList()
                    activeLookupUrl = cached.sourceUrl.ifBlank {
                        DisplayComboEngine.buildPartAiModeUrl(lookupModel, partOverride)
                    }
                    runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                    val isStale = DisplayComboEngine.isCacheStale(cached.updatedAtMs)
                    val online = runCatching { NetworkMonitor.isValidatedInternetAvailable(context) }.getOrDefault(false)
                    if (isStale && online) {
                        triggerLiveLookup(
                            rawModel = lookupModel,
                            partType = partOverride,
                            silentRefresh = true,
                            seedCachedResult = cached
                        )
                    }
                    return@launch
                }

                // Offline reverse-twin graph lookup from verified shop history
                val reverseTwinHit = try {
                    withContext(Dispatchers.IO) {
                        val snapshot = repository.getRecentSnapshot(350)
                        val specTargets = (candidateAliases + snapshot.flatMap { entity ->
                            DisplayComboEngine.entityToResult(entity, fromCache = true).compatibleModels.map { it.name } + entity.displayModel
                        }).distinct()
                        val localSpecs = gsmRepo.getLocalSpecsBatch(specTargets)
                        OfflinePartsEngine.buildReverseTwinOfflineResult(
                            queryModel = lookupModel,
                            candidateAliases = candidateAliases,
                            targetPart = partOverride,
                            savedEntities = snapshot,
                            deviceSpecs = localSpecs
                        )
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    null
                }
                if (!isActive || isDisposed.get()) return@launch

                val online = runCatching { NetworkMonitor.isValidatedInternetAvailable(context) }.getOrDefault(false)
                if (!online) {
                    stopActiveLookup()
                    if (reverseTwinHit != null) {
                        activeResult = reverseTwinHit
                        activeSources = emptyList()
                        activeLookupUrl = reverseTwinHit.sourceUrl.ifBlank {
                            DisplayComboEngine.buildPartAiModeUrl(lookupModel, partOverride)
                        }
                        runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                        showSnackbar("Offline verified match (${reverseTwinHit.compatibleModels.size} models)")
                    } else {
                        errorBanner = "You are offline and $lookupModel has no saved ${partOverride.label.lowercase(Locale.US)} lookup yet."
                    }
                    return@launch
                }

                if (reverseTwinHit != null) {
                    activeResult = reverseTwinHit
                    activeSources = emptyList()
                }
            }

            if (isActive && !isDisposed.get()) {
                triggerLiveLookup(lookupModel, partOverride)
            }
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
    val searchFieldBg = if (colors.isDark && !colors.isAmoled) Color(0xFF1F2A42) else colors.secondaryCard
    val searchFieldBorder = if (colors.isDark && !colors.isAmoled) Color(0xFF283755) else Color.Transparent
    val inactiveTileBg = if (colors.isDark && !colors.isAmoled) Color(0xFF1D2740) else colors.secondaryCard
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
                savedCount = unifiedHistoryEntries.size,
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
                                            // Search Input Box (54.dp height, radius 16.dp, tonal fill)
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
                                                        style = partsTextStyle(14.5f, color = colors.textSecondary.copy(alpha = 0.90f)),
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
                                                            },
                                                            modifier = Modifier.testTag("display_combo_clear_btn")
                                                        ) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(28.dp)
                                                                    .clip(CircleShape)
                                                                    .background(if (colors.isDark) Color(0xFF1A253D) else colors.secondaryCard)
                                                                    .border(1.dp, searchFieldBorder, CircleShape),
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Default.Close,
                                                                    contentDescription = "Clear",
                                                                    tint = colors.textSecondary,
                                                                    modifier = Modifier.size(14.dp)
                                                                )
                                                            }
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
                                                shape = RoundedCornerShape(14.dp),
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
                                                    .heightIn(min = 54.dp)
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
                                                                    style = partsTextStyle(
                                                                        12f,
                                                                        FontWeight.SemiBold,
                                                                        if (colors.isDark) Color(0xFFC7D3E8) else colors.textSecondary
                                                                    )
                                                                )
                                                                Icon(
                                                                    imageVector = if (showMoreParts) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                                                    contentDescription = null,
                                                                    tint = if (colors.isDark) Color(0xFFC7D3E8) else colors.textSecondary,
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

                                            // Full-Width Primary Gradient Action Pill (54.dp, full pill radius)
                                            val activeLabel = (if (isSearching) activeLookupPart else selectedPart).label.lowercase(Locale.US)
                                            PremiumPrimaryButton(
                                                text = "Find compatible $activeLabel",
                                                leadingIcon = Icons.Default.Search,
                                                enabled = !isSearching,
                                                height = 54.dp,
                                                cornerRadius = 28.dp,
                                                onClick = { submitSearch(queryText, selectedPart, forceLive = false) },
                                                modifier = Modifier.testTag("display_combo_search_btn")
                                            )
                                        }
                                    }
                                }

                                // 7. Compact 5-Step Progress Card (shown while always-on 5-prompt engine runs)
                                item(key = "progress_card") {
                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = isSearching && !isBackgroundRefreshing,
                                        enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                                        exit = fadeOut(tween(140)) + shrinkVertically(tween(160))
                                    ) {
                                        val reduceMotion = LocalAppUiConfig.current.animationsDisabled
                                        val totalRounds = sweepQueue.size.coerceAtLeast(1)
                                        val maxLaneProgress = maxOf(lane0Progress, lane1Progress)
                                        val targetProgress = remember(
                                            sweepCompletedRounds,
                                            totalRounds,
                                            maxLaneProgress,
                                            sweepGeneration
                                        ) {
                                            DisplayComboEngine.computeSmoothSweepProgress(
                                                completedRounds = sweepCompletedRounds,
                                                totalRounds = totalRounds,
                                                activeLaneProgress = maxLaneProgress,
                                                previousProgress = sweepHighWaterProgress
                                            ).also { sweepHighWaterProgress = it }
                                        }
                                        val animatedProgress by animateFloatAsState(
                                            targetValue = targetProgress,
                                            animationSpec = tween(durationMillis = if (reduceMotion) 0 else 220),
                                            label = "sweep_overall_progress"
                                        )
                                        val activeStepDisplay = (sweepStatuses.indexOfFirst { it == SweepRoundStatus.RUNNING }
                                            .takeIf { it >= 0 }?.plus(1)
                                            ?: (sweepCompletedRounds + 1)).coerceIn(1, totalRounds)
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
                                                            text = "${activeLookupPart.groupTitle} • Step $activeStepDisplay/$totalRounds • ${lookupElapsedSec}s",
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

                                                CompactLiveStepPillsRow(
                                                    sweepQueue = sweepQueue,
                                                    sweepStatuses = sweepStatuses,
                                                    sweepRoundGains = sweepRoundGains,
                                                    inactiveTileBg = inactiveTileBg,
                                                    reduceMotion = reduceMotion
                                                )

                                                LinearProgressIndicator(
                                                    progress = { animatedProgress },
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
                                                normalizedSchema = accumulatedSchema,
                                                masterSpec = masterSpec,
                                                deviceSpecs = deviceSpecs,
                                                isStreaming = isSearching && !isBackgroundRefreshing,
                                                isBackgroundRefreshing = isBackgroundRefreshing,
                                                onCopyAll = { filtered, filterMode ->
                                                    val text = DisplayComboEngine.formatWhatsAppCompatibilityText(
                                                        result = res,
                                                        visibleModels = filtered,
                                                        masterSpec = masterSpec,
                                                        activeFilter = filterMode
                                                    )
                                                    clipboard.setText(AnnotatedString(text))
                                                    showSnackbar("Copied matching list")
                                                },
                                                onCopyWhatsApp = { filtered, filterMode ->
                                                    val text = DisplayComboEngine.formatWhatsAppCompatibilityText(
                                                        result = res,
                                                        visibleModels = filtered,
                                                        masterSpec = masterSpec,
                                                        activeFilter = filterMode
                                                    )
                                                    clipboard.setText(AnnotatedString(text))
                                                    showSnackbar("WhatsApp list copied")
                                                },
                                                onCopySingle = { name ->
                                                    clipboard.setText(AnnotatedString(name))
                                                    showSnackbar("Copied: $name")
                                                },
                                                onShare = { filtered, filterMode ->
                                                    val note = historyShopNotes[
                                                        DisplayComboEngine.buildCacheKey(res.modelKey, res.partType)
                                                    ].orEmpty()
                                                    val text = DisplayComboEngine.formatShareCompatibilityText(
                                                        result = res,
                                                        visibleModels = filtered,
                                                        masterSpec = masterSpec,
                                                        activeFilter = filterMode,
                                                        shopNote = note
                                                    )
                                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                                        type = "text/plain"
                                                        putExtra(Intent.EXTRA_TEXT, text)
                                                    }
                                                    runCatching {
                                                        context.startActivity(
                                                            Intent.createChooser(intent, "Share ${res.displayModel} ${res.sparePart.label}")
                                                        )
                                                    }.onFailure {
                                                        clipboard.setText(AnnotatedString(text))
                                                        showSnackbar("Copied formatted list to clipboard")
                                                    }
                                                },
                                                onShareWhatsApp = shareWhatsApp,
                                                onRecheckLive = { submitSearch(res.displayModel, res.sparePart, forceLive = true) },
                                                onSearchCode = { code -> submitCodeLookup(code, res.sparePart, mergeIntoCurrent = true) },
                                                onSearchAllCodes = { codes -> searchAllPartCodes(codes, res.sparePart) },
                                                onSearchModel = { modelName -> submitSearch(modelName, res.sparePart) },
                                                onSelectModel = { model -> selectedModelForSheet = model }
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
                                unifiedEntries = unifiedHistoryEntries,
                                activeScope = historyScope,
                                onSelectScope = { historyScope = it },
                                currentPartGroup = partGroup,
                                filterOptions = remember(partGroup, historyScope) {
                                    when (historyScope) {
                                        UnifiedHistoryCategory.SPARE_PARTS -> HistoryPartFilter.filtersForGroup(PartGroup.SPARE_PART)
                                        UnifiedHistoryCategory.COVERS -> HistoryPartFilter.filtersForGroup(PartGroup.COVER)
                                        UnifiedHistoryCategory.ALL -> HistoryPartFilter.filtersForGroup(partGroup)
                                        UnifiedHistoryCategory.GLASS -> emptyList()
                                    }
                                },
                                filterQuery = historyQuery,
                                onFilterQueryChange = { historyQuery = it },
                                activeFilter = historyFilter,
                                onSelectFilter = { historyFilter = it },
                                onTogglePin = { entity ->
                                    val updated = HistoryShopStore.togglePin(pinnedHistoryKeys, entity.cacheKey)
                                    pinnedHistoryKeys = updated
                                    HistoryShopStore.savePinnedKeys(context, updated)
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                },
                                onEditNote = { entity ->
                                    editingNoteEntity = entity
                                    noteDraftText = historyShopNotes[entity.cacheKey].orEmpty()
                                },
                                onOpenHistoryEntry = { entry ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    when (entry) {
                                        is UnifiedHistoryEntry.GlassSearch -> {
                                            onFindTemperedGlass(entry.recent.query)
                                        }
                                        is UnifiedHistoryEntry.GlassPin -> {
                                            onFindTemperedGlass(entry.item.searchQuery.ifBlank { entry.item.title })
                                        }
                                        is UnifiedHistoryEntry.PartLookup -> {
                                            val parsed = DisplayComboEngine.entityToResult(entry.entity, fromCache = true)
                                            if (entry.sparePart.group != partGroup) {
                                                if (entry.sparePart.group == PartGroup.COVER) {
                                                    onFindCover(parsed.displayModel, parsed.sparePart)
                                                } else {
                                                    onFindSpareParts(parsed.displayModel, parsed.sparePart)
                                                }
                                            } else {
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
                                            }
                                        }
                                    }
                                },
                                onDeleteHistoryEntry = { entry ->
                                    pendingDeleteHistoryEntry = entry
                                },
                                onShareHistoryEntry = { entry ->
                                    val (shareText, shareTitle) = when (entry) {
                                        is UnifiedHistoryEntry.PartLookup -> {
                                            val parsed = DisplayComboEngine.entityToResult(entry.entity, fromCache = true)
                                            val text = DisplayComboEngine.formatShareCompatibilityText(
                                                result = parsed,
                                                visibleModels = parsed.compatibleModels,
                                                shopNote = entry.noteText
                                            )
                                            text to "Share ${parsed.displayModel} ${parsed.sparePart.label}"
                                        }
                                        is UnifiedHistoryEntry.GlassPin -> {
                                            val group = MergedGlassGroup(
                                                id = entry.item.id,
                                                glassLabels = listOf(entry.item.subtitle.ifBlank { "Tempered Glass" }),
                                                models = entry.item.models
                                            )
                                            GlassGroupMerger.formatShareText(entry.item.title, listOf(group)) to
                                                "Share compatible glass models"
                                        }
                                        is UnifiedHistoryEntry.GlassSearch -> return@DisplayComboHistoryTab
                                    }
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, shareText)
                                    }
                                    runCatching {
                                        context.startActivity(Intent.createChooser(intent, shareTitle))
                                    }.onFailure {
                                        clipboard.setText(AnnotatedString(shareText))
                                        showSnackbar("Copied formatted list to clipboard")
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

    pendingDeleteHistoryEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDeleteHistoryEntry = null },
            containerColor = colors.card,
            title = {
                Text(
                    text = "Delete saved entry?",
                    style = partsTextStyle(17f, FontWeight.Bold, colors.textPrimary)
                )
            },
            text = {
                Text(
                    text = "Remove \"${entry.title}\" (${entry.badgeLabel}) from your saved history?",
                    style = partsTextStyle(13.5f, color = colors.textSecondary)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteHistoryEntry = null
                        when (entry) {
                            is UnifiedHistoryEntry.PartLookup -> {
                                val key = entry.entity.cacheKey
                                val updatedPins = pinnedHistoryKeys - key
                                val updatedNotes = historyShopNotes - key
                                pinnedHistoryKeys = updatedPins
                                historyShopNotes = updatedNotes
                                HistoryShopStore.savePinnedKeys(context, updatedPins)
                                HistoryShopStore.saveNotes(context, updatedNotes)
                                scope.launch {
                                    repository.deleteByCacheKey(key)
                                    showSnackbar("Removed ${entry.title}")
                                }
                            }
                            is UnifiedHistoryEntry.GlassSearch -> {
                                val q = entry.recent.query
                                if (onDeleteGlassRecentSearch != null) {
                                    onDeleteGlassRecentSearch(q)
                                } else {
                                    scope.launch { db.searchDao().deleteSearch(q) }
                                }
                                showSnackbar("Removed $q")
                            }
                            is UnifiedHistoryEntry.GlassPin -> {
                                val id = entry.item.id
                                if (onRemovePinnedGlass != null) {
                                    onRemovePinnedGlass(id)
                                } else {
                                    scope.launch { pinnedStorage.removePin(id) }
                                }
                                showSnackbar("Removed ${entry.title}")
                            }
                        }
                    },
                    modifier = Modifier.testTag("history_delete_single_confirm")
                ) {
                    Text("Delete", style = partsTextStyle(13.5f, FontWeight.Bold, colors.error))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteHistoryEntry = null }) {
                    Text("Cancel", style = partsTextStyle(13.5f, FontWeight.SemiBold, colors.textSecondary))
                }
            },
            modifier = Modifier.testTag("history_delete_single_dialog")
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
                        val updatedPins = pinnedHistoryKeys - targets.toSet()
                        val updatedNotes = historyShopNotes - targets.toSet()
                        pinnedHistoryKeys = updatedPins
                        historyShopNotes = updatedNotes
                        HistoryShopStore.savePinnedKeys(context, updatedPins)
                        HistoryShopStore.saveNotes(context, updatedNotes)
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

    val noteTarget = editingNoteEntity
    if (noteTarget != null) {
        AlertDialog(
            onDismissRequest = { editingNoteEntity = null },
            containerColor = colors.card,
            title = {
                Text(
                    text = "Shop note • ${noteTarget.displayModel}",
                    style = partsTextStyle(15f, FontWeight.Bold, colors.textPrimary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                OutlinedTextField(
                    value = noteDraftText,
                    onValueChange = { if (it.length <= HistoryShopStore.MAX_NOTE_LENGTH) noteDraftText = it },
                    placeholder = {
                        Text(
                            text = "e.g. Shelf B3 • ₹220 wholesale",
                            style = partsTextStyle(13f, color = colors.textSecondary)
                        )
                    },
                    singleLine = true,
                    textStyle = partsTextStyle(13.5f, FontWeight.Medium, colors.textPrimary),
                    supportingText = {
                        Text(
                            text = "${noteDraftText.length}/${HistoryShopStore.MAX_NOTE_LENGTH}",
                            style = partsTextStyle(11f, color = colors.textSecondary, tabular = true)
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("history_note_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val updated = HistoryShopStore.withUpdatedNote(historyShopNotes, noteTarget.cacheKey, noteDraftText)
                        historyShopNotes = updated
                        HistoryShopStore.saveNotes(context, updated)
                        editingNoteEntity = null
                    },
                    modifier = Modifier.testTag("history_note_save_btn")
                ) {
                    Text("Save", style = partsTextStyle(13.5f, FontWeight.Bold, colors.accent))
                }
            },
            dismissButton = {
                TextButton(onClick = { editingNoteEntity = null }) {
                    Text("Cancel", style = partsTextStyle(13.5f, FontWeight.SemiBold, colors.textSecondary))
                }
            }
        )
    }

    val sheetModel = selectedModelForSheet
    if (sheetModel != null) {
        val currentResult = activeResult
        val masterName = currentResult?.displayModel?.takeIf { it.isNotBlank() } ?: queryText.trim()
        val masterKey = DisplayComboEngine.normalizeModelKey(masterName)
        val masterSpec = deviceSpecs[masterKey]
        val sheetKey = DisplayComboEngine.normalizeModelKey(sheetModel.name)
        val sheetPart = currentResult?.sparePart ?: selectedPart
        DeviceSpecActionSheet(
            model = sheetModel,
            masterModel = masterName,
            masterSpec = masterSpec,
            initialSpec = deviceSpecs[sheetKey],
            sparePart = sheetPart,
            gsmRepo = gsmRepo,
            onSpecHydrated = { key, spec ->
                deviceSpecs[key] = spec
                comboVm.cachedDeviceSpecs[key] = spec
                comboVm.cachedMissingSpecKeys.remove(key)
            },
            onCopyName = { name ->
                clipboard.setText(AnnotatedString(name))
                showSnackbar("Copied: $name")
            },
            onFindTemperedGlass = { name ->
                selectedModelForSheet = null
                onFindTemperedGlass(name)
            },
            onFindSpareParts = { name ->
                selectedModelForSheet = null
                if (!isCoverMode) {
                    submitSearch(name, partOverride = SparePartType.DISPLAY, forceLive = false)
                } else {
                    onFindSpareParts(name, SparePartType.DISPLAY)
                }
            },
            onFindCover = { name ->
                selectedModelForSheet = null
                if (isCoverMode) {
                    submitSearch(name, partOverride = selectedPart.takeIf { it.isCover } ?: SparePartType.BACK_COVER, forceLive = false)
                } else {
                    onFindCover(name, SparePartType.BACK_COVER)
                }
            },
            onDismiss = { selectedModelForSheet = null }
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
            colors = listOf(colors.accent.copy(alpha = 0.22f), Color(0xFF141D30), Color(0xFF11192B))
        )
        selected -> Brush.verticalGradient(
            colors = listOf(Color.White, Color.White)
        )
        colors.isDark -> Brush.verticalGradient(
            colors = listOf(Color(0xFF1D2740), Color(0xFF1A233A))
        )
        else -> Brush.verticalGradient(
            colors = listOf(colors.secondaryCard, colors.secondaryCard)
        )
    }
    val tileBorderWidth = if (selected) 1.6.dp else 0.8.dp
    val resolvedBorder = if (selected) colors.accent else if (colors.isDark) inactiveBorder else Color.Transparent
    val glowModifier = if (selected && colors.isDark) {
        Modifier.shadow(
            elevation = 14.dp,
            shape = shape,
            clip = false,
            ambientColor = colors.accent.copy(alpha = 0.28f),
            spotColor = colors.accent.copy(alpha = 0.34f)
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
            .then(
                if (resolvedBorder != Color.Transparent) {
                    Modifier.border(tileBorderWidth, if (selected) borderColor else resolvedBorder, shape)
                } else {
                    Modifier
                }
            )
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
                    .border(1.5.dp, colors.card, CircleShape),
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

        val coverResId = if (part == SparePartType.FLIP_COVER) {
            R.drawable.img_flip_cover
        } else {
            R.drawable.img_back_cover
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.radialGradient(
                            colors = if (selected && colors.isDark) {
                                listOf(colors.accent.copy(alpha = 0.20f), Color(0xFF10192D))
                            } else if (colors.isDark) {
                                listOf(Color(0xFF18223A), Color(0xFF121A2E))
                            } else {
                                listOf(Color(0xFFF3F6FC), Color(0xFFE7EEF9))
                            }
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = coverResId),
                    contentDescription = part.label,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(14.dp))
                )
            }
            Text(
                text = part.label,
                style = partsTextStyle(
                    sizeSp = 14f,
                    weight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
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
        targetValue = if (selected) colors.accent else if (colors.isDark) inactiveBorder else Color.Transparent,
        animationSpec = tween(200),
        label = "part_tile_border"
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) {
            if (colors.isDark) Color(0xFFF5F8FF) else colors.accent
        } else {
            colors.textPrimary.copy(alpha = 0.88f)
        },
        animationSpec = tween(200),
        label = "part_tile_fg"
    )
    val tileBrush = when {
        selected && colors.isDark -> Brush.radialGradient(
            colors = listOf(colors.accent.copy(alpha = 0.24f), Color(0xFF141D30), Color(0xFF11192B))
        )
        selected -> Brush.verticalGradient(
            colors = listOf(Color.White, Color.White)
        )
        colors.isDark -> Brush.verticalGradient(
            colors = listOf(Color(0xFF1E2942), inactiveBg)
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
            .then(
                if (selected || colors.isDark) {
                    Modifier.border(if (selected) 1.6.dp else 0.8.dp, border, shape)
                } else {
                    Modifier
                }
            )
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
                    weight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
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
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SegmentedTabPill(
            label = "Search",
            countBadge = null,
            selected = activeTab == DisplayComboTab.SEARCH,
            borderColor = borderColor,
            onClick = { onSelectTab(DisplayComboTab.SEARCH) },
            modifier = Modifier.testTag("display_combo_tab_search")
        )
        SegmentedTabPill(
            label = "History",
            countBadge = savedCount,
            selected = activeTab == DisplayComboTab.HISTORY,
            borderColor = borderColor,
            onClick = { onSelectTab(DisplayComboTab.HISTORY) },
            modifier = Modifier.testTag("display_combo_tab_history")
        )
    }
}

@Composable
private fun SegmentedTabPill(
    label: String,
    countBadge: Int?,
    selected: Boolean,
    borderColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val inactiveBg = if (colors.isDark && !colors.isAmoled) Color(0xFF19243B) else Color(0xFFE5ECFA)
    val bg by animateColorAsState(
        targetValue = if (selected) colors.accent else inactiveBg,
        animationSpec = tween(200),
        label = "tab_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) Color.White else colors.textPrimary,
        animationSpec = tween(200),
        label = "tab_fg"
    )
    val pillText = if (countBadge != null) "$label $countBadge" else label
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .height(38.dp)
                .clip(CircleShape)
                .background(bg)
                .then(
                    if (!selected && colors.isDark) {
                        Modifier.border(1.dp, borderColor.copy(alpha = 0.7f), CircleShape)
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = pillText,
                style = partsTextStyle(
                    sizeSp = 13f,
                    weight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = fg,
                    tabular = countBadge != null
                ),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun DisplayComboHistoryTab(
    unifiedEntries: List<UnifiedHistoryEntry>,
    activeScope: UnifiedHistoryCategory,
    onSelectScope: (UnifiedHistoryCategory) -> Unit,
    currentPartGroup: PartGroup,
    filterOptions: List<HistoryPartFilter>,
    filterQuery: String,
    onFilterQueryChange: (String) -> Unit,
    activeFilter: HistoryPartFilter,
    onSelectFilter: (HistoryPartFilter) -> Unit,
    onTogglePin: (DisplayComboEntity) -> Unit,
    onEditNote: (DisplayComboEntity) -> Unit,
    onOpenHistoryEntry: (UnifiedHistoryEntry) -> Unit,
    onDeleteHistoryEntry: (UnifiedHistoryEntry) -> Unit,
    onShareHistoryEntry: (UnifiedHistoryEntry) -> Unit = {},
    onRequestClearAll: () -> Unit
) {
    val colors = NeoTheme.colors
    val categoryCounts = remember(unifiedEntries) {
        UnifiedHistoryIndex.countByCategory(unifiedEntries)
    }
    val filteredEntries = remember(unifiedEntries, filterQuery, activeScope, activeFilter) {
        val byCategoryAndQuery = UnifiedHistoryIndex.filterEntries(
            entries = unifiedEntries,
            query = filterQuery,
            category = activeScope
        )
        if (activeFilter == HistoryPartFilter.ALL || activeScope == UnifiedHistoryCategory.GLASS) {
            byCategoryAndQuery
        } else {
            byCategoryAndQuery.filter { entry ->
                entry is UnifiedHistoryEntry.PartLookup && activeFilter.matches(entry.entity)
            }
        }
    }
    val hasPartLookupsInCurrentGroup = remember(unifiedEntries, currentPartGroup) {
        unifiedEntries.any { it is UnifiedHistoryEntry.PartLookup && it.sparePart.group == currentPartGroup }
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
                        text = "Shop History (${unifiedEntries.size})",
                        style = partsTextStyle(14f, FontWeight.Bold, colors.textPrimary, tabular = true)
                    )
                }
                if (hasPartLookupsInCurrentGroup) {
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

        if (unifiedEntries.isNotEmpty()) {
            item(key = "history_search_and_chips") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = filterQuery,
                        onValueChange = onFilterQueryChange,
                        placeholder = {
                            Text(
                                text = "Search Glass, Parts, Covers or notes…",
                                style = partsTextStyle(13f, color = colors.textSecondary)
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

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.testTag("history_scope_chips")
                    ) {
                        items(UnifiedHistoryCategory.entries, key = { it.id }, contentType = { "history_scope_chip" }) { scope ->
                            val selected = scope == activeScope
                            val count = categoryCounts[scope] ?: 0
                            Surface(
                                onClick = {
                                    onSelectScope(scope)
                                    if (scope == UnifiedHistoryCategory.GLASS) {
                                        onSelectFilter(HistoryPartFilter.ALL)
                                    }
                                },
                                shape = CircleShape,
                                color = if (selected) colors.accent else colors.secondaryCard,
                                border = BorderStroke(
                                    width = if (selected) 1.dp else 0.5.dp,
                                    color = if (selected) colors.accent else colors.border
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .defaultMinSize(minHeight = 40.dp)
                                    .testTag("history_scope_${scope.id.lowercase(Locale.US)}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "${scope.label} $count",
                                        style = partsTextStyle(
                                            sizeSp = 12f,
                                            weight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                            color = if (selected) Color.White else colors.textPrimary,
                                            tabular = true
                                        )
                                    )
                                }
                            }
                        }
                    }

                    if (filterOptions.size > 1 && activeScope != UnifiedHistoryCategory.GLASS) {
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
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .defaultMinSize(minHeight = 40.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    ) {
                                        Text(
                                            text = filter.label,
                                            style = partsTextStyle(
                                                sizeSp = 11.5f,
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
        }

        if (filteredEntries.isEmpty()) {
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
                            text = if (unifiedEntries.isEmpty()) "No saved history yet" else "No matching history entries",
                            style = partsTextStyle(14.5f, FontWeight.Bold, colors.textPrimary)
                        )
                        Text(
                            text = if (unifiedEntries.isEmpty()) {
                                "Glass searches, pins, Spare Parts, and Covers lookups appear here offline."
                            } else {
                                "Try clearing the search text or picking All Shop."
                            },
                            style = partsTextStyle(12.5f, color = colors.textSecondary),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(filteredEntries, key = { it.stableKey }, contentType = { "history_row" }) { entry ->
                val amberPin = if (colors.isDark) Color(0xFFFBBF24) else Color(0xFFB45309)
                val emeraldGlass = if (colors.isDark) Color(0xFF4ADE80) else Color(0xFF15803D)
                val timeLabel = remember(entry.timestampMs) {
                    DisplayComboEngine.formatHistoryTimestamp(entry.timestampMs)
                }

                when (entry) {
                    is UnifiedHistoryEntry.PartLookup -> {
                        val entity = entry.entity
                        val parsed = remember(entity) { DisplayComboEngine.entityToResult(entity, fromCache = true) }
                        val matchCount = entry.matchCount
                        val isPinned = entry.isPinned
                        val noteText = entry.noteText

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colors.card,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isPinned) amberPin.copy(alpha = 0.55f) else colors.border
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenHistoryEntry(entry) }
                                .testTag("history_row_${entity.cacheKey}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, top = 10.dp, bottom = 10.dp, end = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SparePartArtwork(
                                    partType = parsed.sparePart,
                                    size = 42.dp,
                                    backingColor = if (colors.isDark) Color(0xFFF1F5F9) else Color(0xFFF4F6FB),
                                    cornerRadius = 11.dp
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        if (isPinned) {
                                            Icon(
                                                imageVector = Icons.Default.PushPin,
                                                contentDescription = "Pinned",
                                                tint = amberPin,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                        Text(
                                            text = parsed.displayModel,
                                            style = partsTextStyle(14.5f, FontWeight.Bold, colors.textPrimary),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = colors.accent.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = entry.badgeLabel,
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
                                    if (noteText.isNotEmpty()) {
                                        Text(
                                            text = noteText,
                                            style = partsTextStyle(11f, FontWeight.Medium, amberPin),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.testTag("history_note_text_${entity.cacheKey}")
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { onShareHistoryEntry(entry) },
                                            modifier = Modifier.testTag("history_share_${entity.cacheKey}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Share,
                                                contentDescription = "Share compatibility list",
                                                tint = colors.accent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { onTogglePin(entity) },
                                            modifier = Modifier.testTag("history_pin_${entity.cacheKey}")
                                        ) {
                                            Icon(
                                                imageVector = if (isPinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                                                contentDescription = if (isPinned) "Unpin lookup" else "Pin lookup",
                                                tint = if (isPinned) amberPin else colors.textSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { onEditNote(entity) },
                                            modifier = Modifier.testTag("history_note_${entity.cacheKey}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.EditNote,
                                                contentDescription = "Edit shop note",
                                                tint = if (noteText.isNotEmpty()) colors.accent else colors.textSecondary,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDeleteHistoryEntry(entry) },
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

                    is UnifiedHistoryEntry.GlassPin,
                    is UnifiedHistoryEntry.GlassSearch -> {
                        val subSummary = when (entry) {
                            is UnifiedHistoryEntry.GlassPin -> {
                                val count = entry.item.models.size
                                if (count > 0) "${entry.item.subtitle} • $count models" else entry.item.subtitle
                            }
                            is UnifiedHistoryEntry.GlassSearch -> "Recent search • $timeLabel"
                            else -> timeLabel
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colors.card,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (entry.isPinned) amberPin.copy(alpha = 0.55f) else colors.border
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenHistoryEntry(entry) }
                                .testTag("history_row_${entry.stableKey}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, top = 10.dp, bottom = 10.dp, end = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(emeraldGlass.copy(alpha = if (colors.isDark) 0.16f else 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Smartphone,
                                        contentDescription = entry.badgeLabel,
                                        tint = emeraldGlass,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        if (entry.isPinned) {
                                            Icon(
                                                imageVector = Icons.Default.PushPin,
                                                contentDescription = "Pinned Glass",
                                                tint = amberPin,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                        Text(
                                            text = entry.title,
                                            style = partsTextStyle(14.5f, FontWeight.Bold, colors.textPrimary),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = emeraldGlass.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = entry.badgeLabel,
                                                style = partsTextStyle(10.5f, FontWeight.SemiBold, emeraldGlass),
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                maxLines = 1
                                            )
                                        }
                                        Text(
                                            text = subSummary,
                                            style = partsTextStyle(11.5f, color = colors.textSecondary, tabular = true),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (entry is UnifiedHistoryEntry.GlassPin) {
                                    IconButton(
                                        onClick = { onShareHistoryEntry(entry) },
                                        modifier = Modifier.testTag("history_share_${entry.stableKey}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Share,
                                            contentDescription = "Share compatibility list",
                                            tint = colors.accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onDeleteHistoryEntry(entry) },
                                    modifier = Modifier.testTag("history_delete_${entry.stableKey}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove from history",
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
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MasterCompatibilityCard(
    result: DisplayComboResult,
    sources: List<String>,
    normalizedSchema: NormalizedPartSchema? = null,
    masterSpec: DeviceSpecEntity?,
    deviceSpecs: Map<String, DeviceSpecEntity?>,
    isStreaming: Boolean,
    isBackgroundRefreshing: Boolean = false,
    onCopyAll: (List<CompatibleComboModel>, ResultFilterMode) -> Unit,
    onCopyWhatsApp: (List<CompatibleComboModel>, ResultFilterMode) -> Unit,
    onCopySingle: (String) -> Unit,
    onShare: (List<CompatibleComboModel>, ResultFilterMode) -> Unit,
    onShareWhatsApp: () -> Unit,
    onRecheckLive: () -> Unit,
    onSearchCode: (String) -> Unit,
    onSearchAllCodes: (List<String>) -> Unit,
    onSearchModel: (String) -> Unit,
    onSelectModel: (CompatibleComboModel) -> Unit
) {
    val colors = NeoTheme.colors
    val hasLiveModels = !result.fromCache && result.compatibleModels.isNotEmpty()
    val successGreen = Color(0xFF22C55E)
    val amberWarningColor = Color(0xFFF59E0B)
    val blueHighlight = if (colors.isDark) Color(0xFF93C5FD) else colors.accent
    val cardBorderColor = if (colors.isDark) PremiumCardBorder else colors.border
    val statusLabel = when {
        isBackgroundRefreshing -> "Updating cached list…"
        isStreaming -> "Streaming • ${result.promptsCompleted}/${result.promptsTotal}"
        result.fromCache && DisplayComboEngine.isCacheStale(result.updatedAtMs) ->
            "Cached • Stale • ${DisplayComboEngine.formatHistoryTimestamp(result.updatedAtMs)}"
        result.fromCache -> "Cached • ${DisplayComboEngine.formatHistoryTimestamp(result.updatedAtMs)}"
        hasLiveModels -> "Complete • ${result.promptsCompleted}/${result.promptsTotal} steps"
        result.partCodes.isNotEmpty() -> "Code Found"
        else -> "No Verified Matches"
    }
    val statusTint = when {
        isBackgroundRefreshing -> blueHighlight
        hasLiveModels -> successGreen
        isStreaming || result.partCodes.isNotEmpty() -> colors.accent
        result.fromCache && DisplayComboEngine.isCacheStale(result.updatedAtMs) -> amberWarningColor
        result.fromCache -> colors.textSecondary
        else -> amberWarningColor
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

    PremiumGradientCard(
        cornerRadius = 26.dp,
        contentPadding = PaddingValues(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .animateContentSize(tween(200))
            .testTag("display_combo_result_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // Header row: 74x86 phone tile + name/group/specs/status pill + 38x46 cover/part tile
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DevicePhotoThumbnail(
                    imageUrl = masterSpec?.imageUrl,
                    contentDescription = result.displayModel,
                    fallbackPart = result.sparePart,
                    width = 74.dp,
                    height = 86.dp,
                    cornerRadius = 16.dp
                )

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = result.displayModel,
                        style = partsTextStyle(20f, FontWeight.Bold, colors.textPrimary),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = result.sparePart.groupTitle,
                        style = partsTextStyle(12.5f, FontWeight.SemiBold, colors.accent)
                    )
                    if (realSpecLine.isNotBlank()) {
                        Text(
                            text = realSpecLine,
                            style = partsTextStyle(11.5f, FontWeight.Medium, colors.textSecondary, tabular = true),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Surface(
                        shape = CircleShape,
                        color = statusTint.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, statusTint.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (hasLiveModels) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = statusTint,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                            Text(
                                text = statusLabel,
                                style = partsTextStyle(11f, FontWeight.SemiBold, statusTint, tabular = true),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(width = 38.dp, height = 46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            Brush.radialGradient(
                                colors = if (colors.isDark) {
                                    listOf(Color(0xFF1A2642), Color(0xFF0C1322))
                                } else {
                                    listOf(Color(0xFFEEF2F8), Color(0xFFE2E8F0))
                                }
                            )
                        )
                        .border(1.dp, cardBorderColor, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (result.sparePart == SparePartType.BACK_COVER || result.sparePart == SparePartType.FLIP_COVER) {
                        Image(
                            painter = painterResource(
                                id = if (result.sparePart == SparePartType.FLIP_COVER) R.drawable.img_flip_cover
                                else R.drawable.img_back_cover
                            ),
                            contentDescription = result.sparePart.label,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(10.dp))
                        )
                    } else {
                        SparePartArtwork(
                            partType = result.sparePart,
                            size = 30.dp
                        )
                    }
                }
            }

            val baseVisibleModels = remember(result.compatibleModels, result.sparePart, masterSpec, deviceSpecs) {
                result.compatibleModels.filter { item ->
                    val candSpec = deviceSpecs[DisplayComboEngine.normalizeModelKey(item.name)]
                    DisplayComboEngine.passesHardwareCompatibilityGate(result.sparePart, masterSpec, candSpec)
                }
            }
            var activeFilter by remember(result.modelKey, result.sparePart) {
                mutableStateOf(ResultFilterMode.ALL)
            }
            var activeSort by remember(result.modelKey, result.sparePart) {
                mutableStateOf(ResultSortMode.BEST)
            }
            val filterCounts = remember(baseVisibleModels, deviceSpecs) {
                DisplayComboEngine.countByFilter(baseVisibleModels, deviceSpecs)
            }
            val visibleModels = remember(baseVisibleModels, deviceSpecs, activeFilter, activeSort) {
                DisplayComboEngine.filterAndSortModels(baseVisibleModels, deviceSpecs, activeFilter, activeSort)
            }
            val waGreen = if (colors.isDark) Color(0xFF4ADE80) else Color(0xFF15803D)

            // 4 compact equal action pills: Copy | WA Copy | Re-check | Share
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ComboActionPill(
                    icon = Icons.Default.ContentCopy,
                    label = "Copy",
                    tint = colors.textPrimary,
                    highlighted = false,
                    onClick = { onCopyAll(visibleModels, activeFilter) },
                    modifier = Modifier.weight(1f).testTag("display_combo_copy_list")
                )
                ComboActionPill(
                    icon = Icons.AutoMirrored.Filled.Chat,
                    label = "WA Copy",
                    tint = waGreen,
                    highlighted = false,
                    onClick = { onCopyWhatsApp(visibleModels, activeFilter) },
                    modifier = Modifier.weight(1f).testTag("display_combo_wa_copy")
                )
                ComboActionPill(
                    icon = Icons.Default.Refresh,
                    label = "Re-check",
                    tint = blueHighlight,
                    highlighted = true,
                    onClick = onRecheckLive,
                    modifier = Modifier.weight(1f).testTag("display_combo_recheck_live")
                )
                ComboActionPill(
                    icon = Icons.Default.Share,
                    label = "Share",
                    tint = colors.textPrimary,
                    highlighted = false,
                    onClick = { onShare(visibleModels, activeFilter) },
                    modifier = Modifier.weight(1f).testTag("display_combo_share")
                )
            }

            // Part codes section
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
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Part codes",
                                style = partsTextStyle(14f, FontWeight.Bold, colors.textPrimary)
                            )
                            Surface(
                                shape = CircleShape,
                                color = colors.accent.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = "${uniqueCodes.size}",
                                    style = partsTextStyle(11f, FontWeight.Bold, blueHighlight, tabular = true),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (result.compatibleModels.isEmpty() && !isStreaming) {
                            TextButton(
                                onClick = { onSearchAllCodes(uniqueCodes) },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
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
                                shape = RoundedCornerShape(14.dp),
                                color = colors.accent.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("part_code_chip_$code")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Code,
                                        contentDescription = null,
                                        tint = blueHighlight,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = code,
                                        style = partsTextStyle(13f, FontWeight.Bold, colors.textPrimary, tabular = true),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            NeoDivider()

            if (baseVisibleModels.isNotEmpty()) {
                // Default view is Image; only Grid and Image view modes
                var activeViewMode by remember(result.modelKey, result.sparePart) {
                    mutableStateOf(ResultsViewMode.IMAGE)
                }

                // Compact header row: "Compatible devices" + count pill on left, compact Grid | Image switch on right
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Text(
                            text = "Compatible devices",
                            style = partsTextStyle(13.5f, FontWeight.Bold, colors.textPrimary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = CircleShape,
                            color = colors.accent.copy(alpha = 0.18f)
                        ) {
                            Text(
                                text = if (activeFilter == ResultFilterMode.ALL) {
                                    "${visibleModels.size}"
                                } else {
                                    "${visibleModels.size}/${baseVisibleModels.size}"
                                },
                                style = partsTextStyle(11f, FontWeight.Bold, blueHighlight, tabular = true),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Spacer(Modifier.width(6.dp))

                    Surface(
                        shape = RoundedCornerShape(11.dp),
                        color = if (colors.isDark) Color(0xFF0A101E) else colors.secondaryCard,
                        border = BorderStroke(1.dp, cardBorderColor),
                        modifier = Modifier.testTag("results_view_mode_switcher")
                    ) {
                        Row(
                            modifier = Modifier.padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ResultsViewMode.entries.forEach { mode ->
                                val selected = activeViewMode == mode
                                val bgColor by animateColorAsState(
                                    targetValue = if (selected) colors.accent else Color.Transparent,
                                    animationSpec = tween(180),
                                    label = "view_mode_bg"
                                )
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = ripple(color = Color.White),
                                            onClick = { activeViewMode = mode }
                                        )
                                        .testTag("view_mode_${mode.name.lowercase(Locale.US)}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(bgColor)
                                            .padding(horizontal = 9.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = mode.icon,
                                            contentDescription = mode.label,
                                            tint = if (selected) Color.White else colors.textSecondary,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = mode.label,
                                            style = partsTextStyle(
                                                10.5f,
                                                if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                                if (selected) Color.White else colors.textSecondary
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Compact filter chips (All / Direct / Verify / 5G / 4G) + Sort cycle chip
                val visibleFilters = remember(filterCounts, activeFilter) {
                    ResultFilterMode.entries.filter { mode ->
                        mode == ResultFilterMode.ALL || mode == activeFilter || (filterCounts[mode] ?: 0) > 0
                    }
                }
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("results_filter_sort_row"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item(key = "sort_cycle_chip", contentType = "sort_chip") {
                        Surface(
                            onClick = { activeSort = activeSort.next() },
                            shape = RoundedCornerShape(10.dp),
                            color = if (colors.isDark) Color(0xFF152036) else colors.secondaryCard,
                            border = BorderStroke(1.dp, cardBorderColor),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("results_sort_chip")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Sort,
                                    contentDescription = "Sort models",
                                    tint = blueHighlight,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = activeSort.label,
                                    style = partsTextStyle(11f, FontWeight.Bold, blueHighlight),
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    items(visibleFilters, key = { it.id }, contentType = { "result_filter_chip" }) { mode ->
                        val selected = activeFilter == mode
                        val count = filterCounts[mode] ?: 0
                        Surface(
                            onClick = { activeFilter = mode },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) {
                                colors.accent
                            } else if (colors.isDark) {
                                Color(0xFF0E1626)
                            } else {
                                colors.background
                            },
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (selected) colors.accent else cardBorderColor
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("result_filter_chip_${mode.id.lowercase(Locale.US)}")
                        ) {
                            Text(
                                text = if (mode == ResultFilterMode.ALL) "All $count" else "${mode.label} $count",
                                style = partsTextStyle(
                                    11f,
                                    if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                    if (selected) Color.White else colors.textSecondary,
                                    tabular = true
                                ),
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                if (visibleModels.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.secondaryCard,
                        border = BorderStroke(1.dp, cardBorderColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "No ${activeFilter.label} models in this list",
                                style = partsTextStyle(12.5f, FontWeight.Medium, colors.textSecondary),
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { activeFilter = ResultFilterMode.ALL },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("results_filter_reset")
                            ) {
                                Text("Show All", style = partsTextStyle(12f, FontWeight.Bold, blueHighlight))
                            }
                        }
                    }
                } else {

                AnimatedContent(
                    targetState = activeViewMode,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                    label = "results_view_mode_transition"
                ) { viewMode ->
                    when (viewMode) {
                        ResultsViewMode.IMAGE -> {
                            val imageRows = remember(visibleModels) { visibleModels.chunked(2) }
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
                                            val cardDisplayName = remember(item.name) { formatCardDisplayName(item.name) }
                                            val safeImageUrl = if (shouldSuppressMismatchedImage(result.sparePart, masterSpec, spec)) {
                                                null
                                            } else {
                                                spec?.imageUrl
                                            }
                                            val cardShape = RoundedCornerShape(20.dp)
                                            val tileBg = if (colors.isDark) {
                                                Brush.verticalGradient(listOf(PremiumTileTop, PremiumTileBottom))
                                            } else {
                                                Brush.verticalGradient(listOf(colors.secondaryCard, colors.secondaryCard))
                                            }
                                            val interactionSource = remember { MutableInteractionSource() }
                                            val isPressed by interactionSource.collectIsPressedAsState()
                                            val cardScale by animateFloatAsState(
                                                targetValue = if (isPressed) 0.97f else 1f,
                                                animationSpec = tween(200),
                                                label = "device_card_scale"
                                            )

                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .graphicsLayer {
                                                        scaleX = cardScale
                                                        scaleY = cardScale
                                                    }
                                                    .clip(cardShape)
                                                    .background(tileBg)
                                                    .border(
                                                        width = 1.dp,
                                                        color = cardBorderColor,
                                                        shape = cardShape
                                                    )
                                                    .clickable(
                                                        interactionSource = interactionSource,
                                                        indication = ripple(color = colors.accent.copy(alpha = 0.2f)),
                                                        onClick = { onSelectModel(item) }
                                                    )
                                                    .padding(horizontal = 10.dp, vertical = 10.dp)
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(bottom = 2.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    DevicePhotoThumbnail(
                                                        imageUrl = safeImageUrl,
                                                        contentDescription = cardDisplayName,
                                                        fallbackPart = result.sparePart,
                                                        width = 124.dp,
                                                        height = 116.dp,
                                                        cornerRadius = 14.dp,
                                                        fillWidth = true
                                                    )
                                                    Text(
                                                        text = cardDisplayName,
                                                        style = partsTextStyle(13.5f, FontWeight.Bold, colors.textPrimary),
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                        textAlign = TextAlign.Center
                                                    )
                                                    DeviceConfidenceSourceRow(
                                                        item = item,
                                                        sparePart = result.sparePart,
                                                        spec = spec,
                                                        sources = sources,
                                                        centered = true
                                                    )
                                                }
                                            }
                                        }
                                        if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        ResultsViewMode.GRID -> {
                            val rows = remember(visibleModels) { visibleModels.chunked(2) }
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.testTag("compatible_models_grid")
                            ) {
                                rows.forEach { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        rowItems.forEach { item ->
                                            val key = DisplayComboEngine.normalizeModelKey(item.name)
                                            val spec = deviceSpecs[key]
                                            val cardDisplayName = remember(item.name) { formatCardDisplayName(item.name) }
                                            val safeImageUrl = if (shouldSuppressMismatchedImage(result.sparePart, masterSpec, spec)) {
                                                null
                                            } else {
                                                spec?.imageUrl
                                            }
                                            val cardShape = RoundedCornerShape(16.dp)
                                            val tileBg = if (colors.isDark) {
                                                Brush.verticalGradient(listOf(PremiumTileTop, PremiumTileBottom))
                                            } else {
                                                Brush.verticalGradient(listOf(colors.secondaryCard, colors.secondaryCard))
                                            }
                                            val interactionSource = remember { MutableInteractionSource() }
                                            val isPressed by interactionSource.collectIsPressedAsState()
                                            val cardScale by animateFloatAsState(
                                                targetValue = if (isPressed) 0.97f else 1f,
                                                animationSpec = tween(200),
                                                label = "grid_card_scale"
                                            )

                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .graphicsLayer {
                                                        scaleX = cardScale
                                                        scaleY = cardScale
                                                    }
                                                    .clip(cardShape)
                                                    .background(tileBg)
                                                    .border(
                                                        width = 1.dp,
                                                        color = cardBorderColor,
                                                        shape = cardShape
                                                    )
                                                    .clickable(
                                                        interactionSource = interactionSource,
                                                        indication = ripple(color = colors.accent.copy(alpha = 0.2f)),
                                                        onClick = { onSelectModel(item) }
                                                    )
                                                    .padding(horizontal = 10.dp, vertical = 10.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    DevicePhotoThumbnail(
                                                        imageUrl = safeImageUrl,
                                                        contentDescription = cardDisplayName,
                                                        fallbackPart = result.sparePart,
                                                        width = 48.dp,
                                                        height = 56.dp,
                                                        cornerRadius = 10.dp,
                                                        fillWidth = false
                                                    )
                                                    Column(
                                                        modifier = Modifier.weight(1f),
                                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Text(
                                                            text = cardDisplayName,
                                                            style = partsTextStyle(13f, FontWeight.Bold, colors.textPrimary),
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        DeviceConfidenceSourceRow(
                                                            item = item,
                                                            sparePart = result.sparePart,
                                                            spec = spec,
                                                            sources = sources,
                                                            centered = false
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
                }
            } else if (!isStreaming) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.secondaryCard,
                    border = BorderStroke(1.dp, cardBorderColor),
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
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Text("Search All Part Codes", style = partsTextStyle(12f, FontWeight.Bold, colors.onAccent), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            OutlinedButton(
                                onClick = onRecheckLive,
                                shape = RoundedCornerShape(12.dp),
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

            // Fitment notes card (blue-tinted bg, blue border, info icon + blue title, blue-dot bullets)
            val validNoteLines = remember(result.notes, result.sparePart) {
                result.notes.lineSequence()
                    .map { it.trim().trimStart('•', '-', '*').trim() }
                    .filter { DisplayComboParser.isGenuineTechnicianNote(it, isCoverPart = result.sparePart.isCover) }
                    .distinct()
                    .take(2)
                    .toList()
            }
            if (validNoteLines.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.accent.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.30f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = blueHighlight,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Fitment notes",
                                style = partsTextStyle(13f, FontWeight.Bold, blueHighlight)
                            )
                        }
                        validNoteLines.forEach { noteLine ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 6.dp)
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(colors.accent)
                                )
                                Text(
                                    text = noteLine,
                                    style = partsTextStyle(
                                        11.5f,
                                        FontWeight.Normal,
                                        colors.textSecondary.copy(alpha = 0.95f)
                                    ).copy(lineHeight = 18.sp),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // Source line with small link icon
            if (sources.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.Link,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Source: ${sources.take(4).joinToString(" • ")}",
                        style = partsTextStyle(11.5f, FontWeight.Medium, colors.textSecondary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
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
            if (AiModeWebViewPool.isPoolDestroyed()) break
            val wv = AiModeWebViewPool.getLane(laneIndex) ?: continue
            val currentUrl = withContext(Dispatchers.Main.immediate) {
                runCatching { wv.url.orEmpty().lowercase(Locale.US) }.getOrDefault("")
            }
            if (currentUrl.contains("/sorry/")) {
                sawChallenge = true
                continue
            }
            if (sawChallenge && currentUrl.contains("/search?")) {
                val rawProbe = evaluateJsSuspended(wv, DisplayComboEngine.buildLightProbeJs())
                val probe = withContext(Dispatchers.Default) {
                    DisplayComboEngine.parseProbePayload(rawProbe)
                }
                if (!probe.blocked && isActive) {
                    runCatching { AiModeWebViewPool.flushCookies() }
                    runCatching { onContinue() }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeviceConfidenceSourceRow(
    item: CompatibleComboModel,
    sparePart: SparePartType,
    spec: DeviceSpecEntity?,
    sources: List<String>,
    centered: Boolean
) {
    val colors = NeoTheme.colors
    val emeraldFg = if (colors.isDark) Color(0xFF4ADE80) else Color(0xFF15803D)
    val amberFg = if (colors.isDark) Color(0xFFFBBF24) else Color(0xFFB45309)
    val blueFg = if (colors.isDark) Color(0xFF93C5FD) else colors.accent

    val rawTier = item.tierTag?.trim().orEmpty()
    val (confLabel, confColor) = when {
        item.confidence == ComboConfidence.SAME_CODE -> "Same Code" to emeraldFg
        rawTier.contains("2× verified", ignoreCase = true) -> "2× Verified" to emeraldFg
        rawTier.contains("universal", ignoreCase = true) -> "Universal" to blueFg
        rawTier.contains("direct", ignoreCase = true) -> "Direct" to emeraldFg
        rawTier.contains("verify", ignoreCase = true) && sparePart.isCover -> "Verify Fit" to amberFg
        rawTier.contains("verify", ignoreCase = true) -> "Verify IC" to amberFg
        item.confidence == ComboConfidence.DIRECT_FIT -> "Direct" to emeraldFg
        item.confidence == ComboConfidence.SAME_FRAME -> "Same Frame" to blueFg
        sparePart.isCover -> "Verify Fit" to amberFg
        else -> "Verify IC" to amberFg
    }
    val sourceBadge = remember(item.hitCount, item.confidence, spec?.imageUrl, spec?.displayInches, sources) {
        DisplayComboEngine.formatCardSourceBadge(item = item, spec = spec, sources = sources)
    }
    val panelBadge = remember(spec?.verifiedIsCurved, spec?.isCurved, spec?.displayPanel, sparePart) {
        DisplayComboEngine.formatPanelBadge(spec = spec, partType = sparePart)
    }
    val curvedFg = if (colors.isDark) Color(0xFFC4B5FD) else Color(0xFF6D28D9)
    val panelFg = if (panelBadge?.startsWith("Curved") == true) curvedFg else blueFg

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp, if (centered) Alignment.CenterHorizontally else Alignment.Start),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("device_card_badges")
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = confColor.copy(alpha = if (colors.isDark) 0.16f else 0.12f),
            border = BorderStroke(0.6.dp, confColor.copy(alpha = 0.42f))
        ) {
            Text(
                text = confLabel,
                style = partsTextStyle(9.5f, FontWeight.Bold, confColor),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
        if (!panelBadge.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = panelFg.copy(alpha = if (colors.isDark) 0.15f else 0.10f),
                border = BorderStroke(0.6.dp, panelFg.copy(alpha = 0.40f))
            ) {
                Text(
                    text = panelBadge,
                    style = partsTextStyle(9.5f, FontWeight.Bold, panelFg),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        if (!sourceBadge.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (colors.isDark) Color(0xFF1A253B) else colors.background,
                border = BorderStroke(0.6.dp, colors.border)
            ) {
                Text(
                    text = sourceBadge,
                    style = partsTextStyle(9.5f, FontWeight.SemiBold, colors.textSecondary, tabular = true),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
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
    height: Dp,
    cornerRadius: Dp = 14.dp,
    fillWidth: Boolean = false
) {
    val context = LocalContext.current
    val colors = NeoTheme.colors
    val safeUrl = imageUrl?.trim()?.takeIf { GsmArenaRepository.isTrustedDeviceImageUrl(it) }
    val shape = RoundedCornerShape(cornerRadius)
    val coverFallbackRes = when (fallbackPart) {
        SparePartType.FLIP_COVER -> R.drawable.img_flip_cover
        SparePartType.BACK_COVER -> R.drawable.img_back_cover
        else -> null
    }
    val tileModifier = if (fillWidth) {
        Modifier
            .fillMaxWidth()
            .height(height)
    } else {
        Modifier.size(width = width, height = height)
    }

    Box(
        modifier = tileModifier
            .clip(shape)
            .background(
                Brush.radialGradient(
                    colors = if (colors.isDark) {
                        listOf(Color(0xFF1A2642), Color(0xFF0C1322))
                    } else {
                        listOf(Color(0xFFF3F6FB), Color(0xFFE6ECF5))
                    }
                )
            )
            .border(1.dp, if (colors.isDark) PremiumCardBorder else colors.border, shape),
        contentAlignment = Alignment.Center
    ) {
        if (safeUrl != null) {
            val request = remember(safeUrl) {
                ImageRequest.Builder(context)
                    .data(safeUrl)
                    .size(240, 280)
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
                loading = {
                    val shimmerTransition = rememberInfiniteTransition(label = "photo_shimmer")
                    val shift by shimmerTransition.animateFloat(
                        initialValue = 0f,
                        targetValue = 600f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 1100, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "photo_shimmer_shift"
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFF121B30),
                                        Color(0xFF1E2D4D),
                                        Color(0xFF121B30)
                                    ),
                                    start = Offset(shift - 200f, 0f),
                                    end = Offset(shift + 200f, 200f)
                                )
                            )
                    )
                },
                error = {
                    if (coverFallbackRes != null) {
                        Image(
                            painter = painterResource(id = coverFallbackRes),
                            contentDescription = contentDescription,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(6.dp)
                                .clip(RoundedCornerShape((cornerRadius - 4.dp).coerceAtLeast(6.dp)))
                        )
                    } else {
                        SparePartArtwork(partType = fallbackPart, size = minOf(width, height) * 0.78f)
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp)
                    .clip(RoundedCornerShape((cornerRadius - 4.dp).coerceAtLeast(6.dp)))
            )
        } else if (coverFallbackRes != null) {
            Image(
                painter = painterResource(id = coverFallbackRes),
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp)
                    .clip(RoundedCornerShape((cornerRadius - 4.dp).coerceAtLeast(6.dp)))
            )
        } else {
            SparePartArtwork(partType = fallbackPart, size = minOf(width, height) * 0.78f)
        }
    }
}

@Composable
private fun ComboActionPill(
    icon: ImageVector,
    label: String,
    tint: Color,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val shape = RoundedCornerShape(16.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = tween(200),
        label = "action_pill_scale"
    )
    val bgColor = if (highlighted) {
        colors.accent.copy(alpha = 0.16f)
    } else {
        if (colors.isDark) Color(0xFF131C30) else colors.secondaryCard
    }
    val borderColor = if (highlighted) {
        colors.accent.copy(alpha = 0.45f)
    } else {
        if (colors.isDark) PremiumCardBorder else colors.border
    }

    Box(
        modifier = modifier
            .heightIn(min = 58.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(bgColor)
            .border(1.dp, borderColor, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = tint.copy(alpha = 0.2f)),
                onClick = onClick
            )
            .padding(horizontal = 8.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                style = partsTextStyle(11.5f, FontWeight.SemiBold, tint),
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

/**
 * Auto-scrolling compact step pill bar shown during live 10-step Spare Parts & Covers lookups.
 * Smoothly animates color state transitions, pulses the currently executing step dot, and surfaces
 * per-step match additions (`+N`) or cross-check confirmation counts (`· N`) in real time.
 */
@Composable
internal fun CompactLiveStepPillsRow(
    sweepQueue: List<SweepRoundSpec>,
    sweepStatuses: List<SweepRoundStatus>,
    sweepRoundGains: Map<Int, Int>,
    inactiveTileBg: Color,
    reduceMotion: Boolean = false
) {
    val colors = NeoTheme.colors
    val listState = rememberLazyListState()
    val activeRunningIndex = remember(sweepStatuses) {
        val running = sweepStatuses.indexOfFirst { it == SweepRoundStatus.RUNNING }
        if (running >= 0) running else sweepStatuses.indexOfLast { it != SweepRoundStatus.PENDING }
    }

    LaunchedEffect(activeRunningIndex, sweepQueue.size) {
        if (activeRunningIndex >= 0 && sweepStatuses.isNotEmpty()) {
            val targetIdx = (activeRunningIndex - 1).coerceIn(0, (sweepStatuses.size - 1).coerceAtLeast(0))
            if (reduceMotion) {
                listState.scrollToItem(targetIdx)
            } else {
                listState.animateScrollToItem(targetIdx)
            }
        }
    }

    val pulseProgress = if (reduceMotion || activeRunningIndex < 0 || sweepStatuses.getOrNull(activeRunningIndex) != SweepRoundStatus.RUNNING) {
        1f
    } else {
        val transition = rememberInfiniteTransition(label = "sweep_running_dot_pulse")
        val value by transition.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 650, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "sweep_running_dot_alpha"
        )
        value
    }

    LazyRow(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sweep_live_step_pills"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        itemsIndexed(
            items = sweepStatuses,
            key = { idx, _ -> "step_pill_$idx" }
        ) { idx, st ->
            val spec = sweepQueue.getOrNull(idx)
            val gainedCount = sweepRoundGains[idx] ?: 0
            val pillLabel = remember(spec, idx, st, gainedCount) {
                DisplayComboEngine.formatCompactStepPillLabel(
                    spec = spec,
                    index = idx,
                    status = st,
                    gainedCount = gainedCount
                )
            }
            val targetTint = when (st) {
                SweepRoundStatus.DONE_WITH_MODELS -> Color(0xFF22C55E)
                SweepRoundStatus.DONE_EMPTY -> colors.textSecondary
                SweepRoundStatus.PAUSED_BLOCKED -> Color(0xFFF59E0B)
                SweepRoundStatus.RUNNING -> colors.accent
                SweepRoundStatus.PENDING -> inactiveTileBg
            }
            val targetBg = when (st) {
                SweepRoundStatus.RUNNING -> colors.accent
                SweepRoundStatus.DONE_WITH_MODELS -> Color(0xFF22C55E).copy(alpha = if (colors.isDark) 0.16f else 0.12f)
                SweepRoundStatus.PAUSED_BLOCKED -> Color(0xFFF59E0B).copy(alpha = 0.16f)
                SweepRoundStatus.DONE_EMPTY -> if (colors.isDark) Color(0xFF152036) else colors.secondaryCard
                SweepRoundStatus.PENDING -> Color.Transparent
            }
            val targetFg = when (st) {
                SweepRoundStatus.RUNNING -> colors.onAccent
                SweepRoundStatus.DONE_WITH_MODELS -> if (colors.isDark) Color(0xFF4ADE80) else Color(0xFF15803D)
                SweepRoundStatus.PAUSED_BLOCKED -> if (colors.isDark) Color(0xFFFBBF24) else Color(0xFFB45309)
                SweepRoundStatus.DONE_EMPTY -> colors.textSecondary
                SweepRoundStatus.PENDING -> colors.textSecondary.copy(alpha = 0.72f)
            }
            val targetBorder = if (st == SweepRoundStatus.PENDING) colors.border else targetTint.copy(alpha = 0.6f)

            val animDuration = if (reduceMotion) 0 else 220
            val animatedBg by animateColorAsState(targetValue = targetBg, animationSpec = tween(animDuration), label = "pill_bg_$idx")
            val animatedFg by animateColorAsState(targetValue = targetFg, animationSpec = tween(animDuration), label = "pill_fg_$idx")
            val animatedBorder by animateColorAsState(targetValue = targetBorder, animationSpec = tween(animDuration), label = "pill_border_$idx")

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = animatedBg,
                border = BorderStroke(
                    width = if (st == SweepRoundStatus.RUNNING) 1.dp else 0.8.dp,
                    color = animatedBorder
                ),
                modifier = Modifier
                    .semantics(mergeDescendants = true) {}
                    .animateContentSize(animationSpec = tween(animDuration))
                    .testTag("sweep_segment_$idx")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (st == SweepRoundStatus.DONE_WITH_MODELS) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = animatedFg,
                            modifier = Modifier.size(11.dp)
                        )
                    } else if (st == SweepRoundStatus.RUNNING) {
                        val dotScale = if (reduceMotion) 1f else 0.85f + (pulseProgress - 0.45f) * 0.6f
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .graphicsLayer {
                                    scaleX = dotScale
                                    scaleY = dotScale
                                    alpha = pulseProgress
                                }
                                .clip(CircleShape)
                                .background(colors.onAccent)
                        )
                    }
                    Text(
                        text = pillLabel,
                        style = partsTextStyle(
                            10.5f,
                            if (st == SweepRoundStatus.RUNNING || st == SweepRoundStatus.DONE_WITH_MODELS) FontWeight.Bold else FontWeight.Medium,
                            animatedFg,
                            tabular = true
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

