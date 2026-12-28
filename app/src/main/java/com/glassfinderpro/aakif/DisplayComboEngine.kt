package com.glassfinderpro.aakif

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayInputStream
import java.net.URLEncoder
import java.util.Calendar
import java.util.Locale

/**
 * Legacy-compatible part enum retained for existing Room/test callers.
 * New Spare Parts Compatibility Finder UI operates directly on [SparePartType].
 */
enum class ComboPartType(
    val id: String,
    val label: String,
    val shortLabel: String
) {
    DISPLAY_COMBO(
        id = "DISPLAY_COMBO",
        label = "LCD / OLED Combo",
        shortLabel = "Display Combo"
    ),
    TOUCH_GLASS(
        id = "TOUCH_GLASS",
        label = "Touch / Folder",
        shortLabel = "Touch / Folder"
    ),
    BATTERY(
        id = "BATTERY",
        label = "Battery",
        shortLabel = "Battery"
    ),
    CHARGING_BOARD(
        id = "CHARGING_BOARD",
        label = "Sub-Board / CC",
        shortLabel = "Charging Board"
    );

    fun toSparePartType(): SparePartType = when (this) {
        DISPLAY_COMBO, TOUCH_GLASS -> SparePartType.DISPLAY
        BATTERY -> SparePartType.BATTERY
        CHARGING_BOARD -> SparePartType.CC_BOARD
    }

    companion object {
        fun fromId(raw: String?): ComboPartType {
            val clean = raw?.trim()?.uppercase(Locale.US).orEmpty()
            entries.firstOrNull { it.id == clean }?.let { return it }
            return when (clean) {
                "DISPLAY" -> DISPLAY_COMBO
                "CC_BOARD" -> CHARGING_BOARD
                else -> DISPLAY_COMBO
            }
        }

        fun fromSparePart(part: SparePartType): ComboPartType = when (part) {
            SparePartType.DISPLAY -> DISPLAY_COMBO
            SparePartType.BATTERY -> BATTERY
            SparePartType.CC_BOARD -> CHARGING_BOARD
            else -> DISPLAY_COMBO
        }
    }
}

enum class ComboConfidence(val label: String) {
    SAME_CODE("Same Code"),
    DIRECT_FIT("Direct Fit"),
    SAME_FRAME("Same Frame"),
    VERIFY_FLEX("Verify Flex")
}

enum class ResultFilterMode(val id: String, val label: String) {
    ALL("ALL", "All"),
    VERIFIED_2X("VERIFIED_2X", "2× Verified"),
    DIRECT("DIRECT", "Direct"),
    VERIFY("VERIFY", "Verify"),
    NET_5G("5G", "5G"),
    NET_4G("4G", "4G")
}

enum class ResultSortMode(val id: String, val label: String) {
    BEST("BEST", "Best"),
    HITS("HITS", "Hits"),
    NAME("NAME", "A–Z");

    fun next(): ResultSortMode {
        val list = entries
        return list[(ordinal + 1) % list.size]
    }
}

enum class SweepMode(val id: String, val label: String, val shortLabel: String) {
    DEEP("DEEP", "Max Recall (8–10 prompts)", "Max Recall"),
    QUICK("QUICK", "Quick (1 prompt)", "Quick");

    companion object {
        fun fromId(raw: String?): SweepMode = when (raw?.trim()?.uppercase(Locale.US)) {
            "QUICK" -> QUICK
            else -> DEEP
        }
    }
}

enum class SweepRoundStatus {
    PENDING,
    RUNNING,
    DONE_WITH_MODELS,
    DONE_EMPTY,
    PAUSED_BLOCKED
}

@Immutable
data class SweepRoundSpec(
    val index: Int,
    val label: String,
    val prompt: String,
    val defaultTierTag: String? = null,
    val isSiteFallback: Boolean = false,
    val isCodePivot: Boolean = false,
    val pivotCode: String? = null,
    val isVerification: Boolean = false,
    val verificationPass: Int = 0
)

@Immutable
enum class CrossBrandRelation(val label: String) {
    SAME_BRAND("Same Brand"),
    SIBLING_BRAND("Sibling"),
    CROSS_BRAND("Cross-Brand");

    companion object {
        fun fromStored(raw: String?): CrossBrandRelation? =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
    }
}

@Immutable
data class CompatibleComboModel(
    val name: String,
    val confidence: ComboConfidence = ComboConfidence.VERIFY_FLEX,
    val note: String = "",
    val marketTag: String? = null,
    val fitTag: String? = null,
    val variantNote: String? = null,
    val tierTag: String? = null,
    val hitCount: Int = 1,
    val canonicalBrand: String = "",
    val crossBrandRelation: CrossBrandRelation = CrossBrandRelation.SAME_BRAND
)

@Immutable
data class ExtractedBulletItem(
    val text: String,
    val sectionHeading: String = ""
)

@Immutable
data class DisplayComboResult(
    val modelKey: String,
    val displayModel: String,
    val partType: ComboPartType,
    val panelSummary: String = "",
    val compatibleModels: List<CompatibleComboModel> = emptyList(),
    val partCodes: List<String> = emptyList(),
    val notes: String = "",
    val rawExcerpt: String = "",
    val sourceUrl: String = "",
    val updatedAtMs: Long = System.currentTimeMillis(),
    val fromCache: Boolean = false,
    val sparePart: SparePartType = partType.toSparePartType(),
    val sweepMode: SweepMode = SweepMode.DEEP,
    val promptsCompleted: Int = 1,
    val promptsTotal: Int = 1
)

/**
 * Decoded read-only snapshot from the in-app Google Search AI Mode (`udm=50`) WebView.
 */
@Immutable
data class AiModeExtractionPayload(
    val status: String,
    val text: String,
    val bullets: List<String> = emptyList(),
    val sources: List<String> = emptyList(),
    val hasFeedbackBar: Boolean = false,
    val noDataMessage: Boolean = false,
    val bodySignature: String = "",
    val blocked: Boolean = false,
    val blockReason: String = "",
    val debugCount: Int = 0,
    val isStreaming: Boolean = false,
    val bulletItems: List<ExtractedBulletItem> = emptyList()
)

@Immutable
data class AiModeProbePayload(
    val len: Int = 0,
    val hasBar: Boolean = false,
    val blocked: Boolean = false,
    val blockReason: String = "",
    val noData: Boolean = false,
    val href: String = "",
    val ready: Boolean = false,
    val sig: String = ""
)

/**
 * Builds concise, high-recall Google Search AI Mode (`udm=50`) URLs (including 2-step OEM part
 * code lookups), runs a fast two-phase DOM probe + extractor that preserves dotted-underline
 * entity nodes across ALL conversation turns, tracks section headings, and handles Room JSON
 * serialization (including `tierTag`, `hitCount`, `marketTag`, `fitTag`, and `partCodes`).
 */
object DisplayComboEngine {

    private val MULTI_SPACE = Regex("\\s+")
    // Block ONLY heavy video streams & analytics trackers during normal hidden sweeps
    // (never block CSS, fonts, images, or Google/reCAPTCHA JS).
    private val BLOCKED_ASSET_EXT_REGEX = Regex(
        """\.(?:mp4|webm|m4a|mp3|ogg)(?:\?|#|$)""",
        RegexOption.IGNORE_CASE
    )
    private val BLOCKED_TRACKER_TOKENS = listOf(
        "play.google.com/log",
        "/log?",
        "gen_204",
        "client_204",
        "csc/204",
        "adservice",
        "googlesyndication",
        "doubleclick",
        "googletagmanager",
        "google-analytics",
        "pagead"
    )

    const val PROBE_INTERVAL_MS = 150L
    const val POLL_INTERVAL_MS = 150L
    const val HARD_TIMEOUT_MS = 9_200L
    const val PER_PROMPT_TIMEOUT_MS = 9_200L
    const val LANE_STAGGER_DELAY_MS = 220L
    const val SAME_LANE_HANDOFF_DELAY_MS = 240L
    const val MIN_JITTERED_PACING_MS = 160L
    const val MAX_JITTERED_PACING_MS = 320L
    const val POST_CAPTCHA_HANDOFF_DELAY_MS = 900L
    const val SWEEP_PACING_DELAY_MS = 240L
    const val LOW_RECALL_SITE_FALLBACK_THRESHOLD = 8
    const val MAX_DYNAMIC_CODE_PIVOTS = 2
    const val STALE_CACHE_TTL_MS = 24L * 60L * 60L * 1000L // 24 hours

    fun isCacheStale(updatedAtMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean {
        return updatedAtMs <= 0L || (nowMs - updatedAtMs) > STALE_CACHE_TTL_MS
    }

    /**
     * Derives a concise, non-fabricated source/evidence label for a compatible device card
     * from its match hit count, verified spec presence, or first real extracted web source.
     */
    fun formatCardSourceBadge(
        item: CompatibleComboModel,
        spec: DeviceSpecEntity?,
        sources: List<String>
    ): String? {
        if (item.hitCount >= 2) return "${item.hitCount}× hit"
        if (item.confidence == ComboConfidence.SAME_CODE) return "OEM code"
        val cleanDomain = sources.firstNotNullOfOrNull { raw ->
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || DisplayComboParser.containsScriptOrCssNoise(trimmed)) return@firstNotNullOfOrNull null
            val host = trimmed
                .removePrefix("https://")
                .removePrefix("http://")
                .removePrefix("www.")
                .substringBefore("/")
                .substringBefore("?")
                .trim()
            when {
                host.contains("gsmarena", ignoreCase = true) -> "GSMArena"
                host.contains("smartprix", ignoreCase = true) -> "Smartprix"
                host.contains("maxbhi", ignoreCase = true) -> "Maxbhi"
                host.contains("universaldisplay", ignoreCase = true) -> "UniversalDisplay"
                host.contains("combodekho", ignoreCase = true) -> "ComboDekho"
                host.contains("sparesindia", ignoreCase = true) -> "SparesIndia"
                host.contains("kimovil", ignoreCase = true) -> "Kimovil"
                host.contains("devicespecifications", ignoreCase = true) -> "DeviceSpecs"
                host.contains("flipkart", ignoreCase = true) -> "Flipkart"
                host.contains("amazon", ignoreCase = true) -> "Amazon"
                host.contains("meesho", ignoreCase = true) -> "Meesho"
                host.contains("mobilesentrix", ignoreCase = true) -> "MobileSentrix"
                host.contains("sunsky", ignoreCase = true) -> "Sunsky"
                host.length in 3..16 && host.contains('.') -> host.substringBefore('.').replaceFirstChar { it.uppercase() }
                trimmed.length in 3..14 && !trimmed.contains(' ') -> trimmed
                else -> null
            }
        }
        if (cleanDomain != null) return cleanDomain
        if (spec != null && (!spec.imageUrl.isNullOrBlank() || spec.displayInches > 0.0)) return "GSMArena"
        return null
    }

    private val NETWORK_5G_TOKEN = Regex("""(?i)(?:^|[\s/(\-])5G(?:$|[\s/)\-])""")
    private val NETWORK_4G_TOKEN = Regex("""(?i)(?:^|[\s/(\-])(?:4G|LTE)(?:$|[\s/)\-])""")

    private fun isDirectFitMatch(item: CompatibleComboModel): Boolean {
        if (item.confidence == ComboConfidence.SAME_CODE || item.confidence == ComboConfidence.DIRECT_FIT) return true
        val rawTier = item.tierTag?.trim().orEmpty()
        return rawTier.contains("direct", ignoreCase = true) || rawTier.contains("same code", ignoreCase = true)
    }

    private fun isVerifyFitMatch(item: CompatibleComboModel): Boolean {
        if (isDirectFitMatch(item)) return false
        val rawTier = item.tierTag?.trim().orEmpty()
        if (rawTier.contains("universal", ignoreCase = true) || item.confidence == ComboConfidence.SAME_FRAME) return false
        return item.confidence == ComboConfidence.VERIFY_FLEX || rawTier.contains("verify", ignoreCase = true) || rawTier.isBlank()
    }

    private fun matchesNetworkFilter(
        item: CompatibleComboModel,
        spec: DeviceSpecEntity?,
        want5G: Boolean
    ): Boolean {
        val textBlob = listOfNotNull(item.name, item.variantNote, item.note).joinToString(" ")
        val hasName5G = NETWORK_5G_TOKEN.containsMatchIn(textBlob)
        val hasName4G = NETWORK_4G_TOKEN.containsMatchIn(textBlob)
        val specNet = spec?.networkSupport.orEmpty()
        val hasSpec5G = specNet.contains("5G", ignoreCase = true)
        val hasSpec4G = specNet.contains("LTE", ignoreCase = true) || specNet.contains("4G", ignoreCase = true)
        return if (want5G) {
            hasName5G || (!hasName4G && hasSpec5G)
        } else {
            hasName4G || (!hasName5G && hasSpec4G && !hasSpec5G)
        }
    }

    fun matchesFilter(
        item: CompatibleComboModel,
        spec: DeviceSpecEntity?,
        filter: ResultFilterMode
    ): Boolean = when (filter) {
        ResultFilterMode.ALL -> true
        ResultFilterMode.VERIFIED_2X -> item.tierTag?.contains("2× verified", ignoreCase = true) == true
        ResultFilterMode.DIRECT -> isDirectFitMatch(item)
        ResultFilterMode.VERIFY -> isVerifyFitMatch(item)
        ResultFilterMode.NET_5G -> matchesNetworkFilter(item, spec, want5G = true)
        ResultFilterMode.NET_4G -> matchesNetworkFilter(item, spec, want5G = false)
    }

    /**
     * Compact real-spec panel chip label (e.g. `"Curved AMOLED"`, `"Flat LCD"`, `"Curved"`,
     * `"Flat"`, `"AMOLED"`, `"LCD"`). Strictly uses verified fields (`verifiedIsCurved` or
     * explicit `isCurved == true`, plus `displayPanel`); returns `null` when unknown so the
     * app never guesses `"Flat"` from an unverified default `false`.
     */
    fun formatPanelBadge(spec: DeviceSpecEntity?, partType: SparePartType): String? {
        if (spec == null) return null
        val curvature = when {
            spec.verifiedIsCurved == true || spec.isCurved -> "Curved"
            spec.verifiedIsCurved == false -> "Flat"
            else -> null
        }
        if (partType.isCover) return curvature
        if (partType != SparePartType.DISPLAY) return null
        val panel = normalizePanelFamily(spec.displayPanel)?.let {
            if (it == "OLED") "AMOLED" else "LCD"
        }
        return listOfNotNull(curvature, panel).joinToString(" ").takeIf { it.isNotBlank() }
    }

    fun countByFilter(
        models: List<CompatibleComboModel>,
        deviceSpecs: Map<String, DeviceSpecEntity?>
    ): Map<ResultFilterMode, Int> {
        val counts = linkedMapOf<ResultFilterMode, Int>()
        ResultFilterMode.entries.forEach { mode ->
            counts[mode] = if (mode == ResultFilterMode.ALL) {
                models.size
            } else {
                models.count { item ->
                    val spec = deviceSpecs[normalizeModelKey(item.name)]
                    matchesFilter(item, spec, mode)
                }
            }
        }
        return counts
    }

    fun filterAndSortModels(
        models: List<CompatibleComboModel>,
        deviceSpecs: Map<String, DeviceSpecEntity?>,
        filter: ResultFilterMode,
        sort: ResultSortMode
    ): List<CompatibleComboModel> {
        val filtered = if (filter == ResultFilterMode.ALL) {
            models
        } else {
            models.filter { item ->
                val spec = deviceSpecs[normalizeModelKey(item.name)]
                matchesFilter(item, spec, filter)
            }
        }
        return when (sort) {
            ResultSortMode.BEST -> filtered.sortedWith(
                compareByDescending<CompatibleComboModel> { confidenceRank(it) }
                    .thenByDescending { DisplayComboParser.tierPriority(it.tierTag) }
                    .thenByDescending { it.hitCount }
                    .thenBy { it.name.lowercase(Locale.US) }
            )
            ResultSortMode.HITS -> filtered.sortedWith(
                compareByDescending<CompatibleComboModel> { it.hitCount }
                    .thenByDescending { confidenceRank(it) }
                    .thenBy { it.name.lowercase(Locale.US) }
            )
            ResultSortMode.NAME -> filtered.sortedBy { it.name.lowercase(Locale.US) }
        }
    }

    private fun confidenceRank(item: CompatibleComboModel): Int = when {
        item.confidence == ComboConfidence.SAME_CODE -> 5
        item.tierTag?.contains("2× verified", ignoreCase = true) == true -> 4
        item.confidence == ComboConfidence.DIRECT_FIT -> 3
        item.tierTag?.contains("direct", ignoreCase = true) == true -> 3
        item.confidence == ComboConfidence.SAME_FRAME -> 2
        item.tierTag?.contains("universal", ignoreCase = true) == true -> 2
        else -> 1
    }

    /**
     * Formats a clean, WhatsApp-ready compatibility summary using `*bold*` headers
     * so shopkeepers can paste directly into customer or supplier chats.
     */
    fun formatWhatsAppCompatibilityText(
        result: DisplayComboResult,
        visibleModels: List<CompatibleComboModel> = result.compatibleModels,
        masterSpec: DeviceSpecEntity? = null,
        activeFilter: ResultFilterMode = ResultFilterMode.ALL
    ): String = buildString {
        appendLine("*${result.displayModel}* — ${result.sparePart.groupTitle}")
        val specSummary = buildList {
            if (masterSpec != null) {
                val inches = masterSpec.verifiedInches?.toDouble()?.takeIf { it > 3.5 }
                    ?: masterSpec.displayInches.takeIf { it > 3.5 }
                if (inches != null) add(String.format(Locale.US, "%.2f\"", inches).replace(".00\"", "\""))
                if (result.sparePart.isCover) {
                    masterSpec.extractBodyDimensionsMm()?.let { dims -> add(dims.formatShort()) }
                }
            }
        }.joinToString(" • ")
        if (specSummary.isNotBlank()) appendLine(specSummary)

        val cleanCodes = result.partCodes
            .map { it.trim() }
            .filter {
                it.isNotEmpty() &&
                    !DisplayComboParser.isIpRating(it) &&
                    (!result.sparePart.isCover || DisplayComboParser.isRealHardwareOrModelSku(it))
            }
            .distinctBy { it.uppercase(Locale.US) }
        if (cleanCodes.isNotEmpty()) {
            appendLine("Codes: ${cleanCodes.joinToString(", ")}")
        }

        if (visibleModels.isNotEmpty()) {
            val filterSuffix = if (activeFilter != ResultFilterMode.ALL) " (${activeFilter.label})" else ""
            appendLine()
            appendLine("*Compatible Models (${visibleModels.size})$filterSuffix:*")
            visibleModels.forEachIndexed { idx, m ->
                val badge = when {
                    m.confidence == ComboConfidence.SAME_CODE -> "Same Code"
                    m.tierTag?.contains("universal", ignoreCase = true) == true -> "Universal"
                    isDirectFitMatch(m) -> "Direct"
                    result.sparePart.isCover -> "Verify Fit"
                    else -> "Verify IC"
                }
                val hits = if (m.hitCount >= 2) " • ${m.hitCount}×" else ""
                appendLine("${idx + 1}. ${m.name} _[$badge$hits]_")
            }
        }

        val validNotes = result.notes.lineSequence()
            .map { it.trim().trimStart('•', '-', '*').trim() }
            .filter { DisplayComboParser.isGenuineTechnicianNote(it, isCoverPart = result.sparePart.isCover) }
            .distinct()
            .take(2)
            .toList()
        if (validNotes.isNotEmpty()) {
            appendLine()
            appendLine("*Notes:*")
            validNotes.forEach { appendLine("• $it") }
        }
        appendLine()
        append("_Glass Finder • Developed by Mohammed Aakif_")
    }.trimEnd()

    /**
     * Formats a clean plain-text compatibility list suitable for any Android Share target
     * (SMS, Email, Notes, WhatsApp, Telegram) without raw markdown syntax (`*`/`_`).
     */
    fun formatShareCompatibilityText(
        result: DisplayComboResult,
        visibleModels: List<CompatibleComboModel> = result.compatibleModels,
        masterSpec: DeviceSpecEntity? = null,
        activeFilter: ResultFilterMode = ResultFilterMode.ALL,
        shopNote: String = ""
    ): String = buildString {
        appendLine("${result.displayModel} — ${result.sparePart.groupTitle}")
        val specSummary = buildList {
            if (masterSpec != null) {
                val inches = masterSpec.verifiedInches?.toDouble()?.takeIf { it > 3.5 }
                    ?: masterSpec.displayInches.takeIf { it > 3.5 }
                if (inches != null) add(String.format(Locale.US, "%.2f\"", inches).replace(".00\"", "\""))
                masterSpec.displayPanel?.takeIf { it.isNotBlank() }?.let { add(it) }
                masterSpec.verifiedIsCurved?.let { curved -> add(if (curved) "Curved" else "Flat") }
                if (result.sparePart.isCover) {
                    masterSpec.extractBodyDimensionsMm()?.let { dims -> add(dims.formatShort()) }
                }
            }
        }.distinct().joinToString(" • ")
        if (specSummary.isNotBlank()) appendLine(specSummary)

        val cleanCodes = result.partCodes
            .map { it.trim() }
            .filter {
                it.isNotEmpty() &&
                    !DisplayComboParser.isIpRating(it) &&
                    (!result.sparePart.isCover || DisplayComboParser.isRealHardwareOrModelSku(it))
            }
            .distinctBy { it.uppercase(Locale.US) }
        if (cleanCodes.isNotEmpty()) {
            appendLine("Codes: ${cleanCodes.joinToString(", ")}")
        }

        val cleanShopNote = shopNote.trim()
        if (cleanShopNote.isNotEmpty()) {
            appendLine("Shop Note: $cleanShopNote")
        }

        if (visibleModels.isNotEmpty()) {
            val filterSuffix = if (activeFilter != ResultFilterMode.ALL) " (${activeFilter.label})" else ""
            appendLine()
            appendLine("Compatible Models (${visibleModels.size})$filterSuffix:")
            visibleModels.forEachIndexed { idx, m ->
                val badge = when {
                    m.confidence == ComboConfidence.SAME_CODE -> "Same Code"
                    m.tierTag?.contains("universal", ignoreCase = true) == true -> "Universal"
                    isDirectFitMatch(m) -> "Direct"
                    result.sparePart.isCover -> "Verify Fit"
                    else -> "Verify IC"
                }
                val hits = if (m.hitCount >= 2) " • ${m.hitCount}×" else ""
                appendLine("${idx + 1}. ${m.name} [$badge$hits]")
            }
        } else {
            appendLine()
            appendLine("No matching models listed yet.")
        }

        val validNotes = result.notes.lineSequence()
            .map { it.trim().trimStart('•', '-', '*').trim() }
            .filter { DisplayComboParser.isGenuineTechnicianNote(it, isCoverPart = result.sparePart.isCover) }
            .distinct()
            .take(2)
            .toList()
        if (validNotes.isNotEmpty()) {
            appendLine()
            appendLine("Notes:")
            validNotes.forEach { appendLine("• $it") }
        }
        appendLine()
        append("— Glass Finder by AAKIF")
    }.trimEnd()

    fun nextJitteredPacingDelayMs(): Long =
        MIN_JITTERED_PACING_MS + kotlin.random.Random.nextLong(
            until = (MAX_JITTERED_PACING_MS - MIN_JITTERED_PACING_MS) + 1L
        )

    fun normalizeModelKey(raw: String): String = DisplayComboParser.normalizeModelKey(raw)

    /**
     * Blocks only heavy video and analytics requests while the WebView is hidden.
     * Deliberately keeps CSS, fonts, images, and ALL Google/reCAPTCHA scripts intact.
     */
    fun isBlockedAssetUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.trim().lowercase(Locale.US)
        if (lower.contains("recaptcha") || lower.contains("gstatic.com/recaptcha") || lower.contains("/sorry/")) {
            return false
        }
        if (BLOCKED_TRACKER_TOKENS.any { lower.contains(it) }) return true
        return BLOCKED_ASSET_EXT_REGEX.containsMatchIn(lower)
    }

    /**
     * Short, high-recall 8-prompt core ladder (Prompts 1–7 always run; Prompt 8 runs
     * automatically when merged models `< 8`; dynamic Prompts 9–10 append at runtime
     * via [buildCodePivotRoundSpec] when unique hardware/OEM codes are extracted).
     */
    fun buildMaxRecallSweepPlan(
        model: String,
        partType: SparePartType
    ): List<SweepRoundSpec> {
        val clean = model.trim().replace(MULTI_SPACE, " ").uppercase(Locale.US)
        if (DisplayComboParser.looksLikePartCode(clean)) {
            return listOf(buildCodePivotRoundSpec(clean, partType, index = 0))
        }
        return SparePartType.buildMaxRecallPrompts(clean, partType).map { step ->
            SweepRoundSpec(
                index = step.index,
                label = step.label,
                prompt = step.prompt,
                defaultTierTag = step.defaultTierTag,
                isSiteFallback = step.isSiteFallback,
                isCodePivot = step.isCodePivot,
                pivotCode = step.pivotCode
            )
        }
    }

    fun buildCodePivotRoundSpec(
        code: String,
        partType: SparePartType,
        index: Int
    ): SweepRoundSpec {
        val step = SparePartType.buildCodePivotStep(code, partType, index)
        return SweepRoundSpec(
            index = step.index,
            label = step.label,
            prompt = step.prompt,
            defaultTierTag = step.defaultTierTag,
            isSiteFallback = step.isSiteFallback,
            isCodePivot = step.isCodePivot,
            pivotCode = step.pivotCode,
            isVerification = step.isVerification
        )
    }

    fun buildVerificationRoundSpec(
        masterModel: String,
        partType: SparePartType,
        rawCandidates: List<String>,
        index: Int,
        verificationPass: Int = 1,
        masterSpecHint: String = ""
    ): SweepRoundSpec {
        val step = SparePartType.buildVerificationStep(
            masterModel = masterModel,
            part = partType,
            rawCandidates = rawCandidates,
            index = index,
            pass = verificationPass,
            specHint = masterSpecHint
        )
        return SweepRoundSpec(
            index = step.index,
            label = step.label,
            prompt = step.prompt,
            defaultTierTag = step.defaultTierTag,
            isSiteFallback = false,
            isCodePivot = false,
            pivotCode = null,
            isVerification = true,
            verificationPass = verificationPass
        )
    }

    /**
     * Formats real verified master device specs (e.g. `6.77" Curved AMOLED` or
     * `163.3×76.7×7.4 mm • 6.77"`) for injection into the 2-pass AI cross-check prompts.
     * Returns empty string if no real specs are loaded yet — never guesses.
     */
    fun formatMasterSpecHint(partType: SparePartType, masterSpec: DeviceSpecEntity?): String {
        if (masterSpec == null) return ""
        val inches = masterSpec.verifiedInches?.toDouble()?.takeIf { it > 3.5 }
            ?: masterSpec.displayInches.takeIf { it > 3.5 }
        val inchLabel = inches?.let { String.format(Locale.US, "%.2f\"", it).replace(".00\"", "\"") }
        val panel = masterSpec.displayPanel?.trim()?.takeIf { it.isNotBlank() }
        val curvature = when (masterSpec.verifiedIsCurved ?: (if (masterSpec.isCurved) true else null)) {
            true -> "Curved"
            false -> "Flat"
            null -> null
        }
        if (partType == SparePartType.DISPLAY) {
            return listOfNotNull(inchLabel, curvature, panel).joinToString(" ").trim()
        }
        if (partType.isCover) {
            val h = masterSpec.verifiedHeightMm?.toDouble()?.takeIf { it in 100.0..360.0 }
                ?: masterSpec.heightMm.takeIf { it in 100.0..360.0 }
            val w = masterSpec.verifiedWidthMm?.toDouble()?.takeIf { it in 45.0..260.0 }
                ?: masterSpec.widthMm.takeIf { it in 45.0..260.0 }
            val t = masterSpec.thicknessMm?.toDouble()?.takeIf { it in 4.0..20.0 }
            val dims = if (h != null && w != null) {
                if (t != null) String.format(Locale.US, "%.1f×%.1f×%.1f mm", h, w, t)
                else String.format(Locale.US, "%.1f×%.1f mm", h, w)
            } else null
            return listOfNotNull(dims, inchLabel, curvature).joinToString(" • ").trim()
        }
        return listOfNotNull(inchLabel, panel).joinToString(" ").trim()
    }

    /**
     * Reconciles TWO independent AI cross-check passes against accumulated discovery candidates:
     * - **2/2 consensus** (`inPass1 && inPass2`): ranked first, `hitCount + 2`, tagged `"2× Verified"`
     *   (preserving `"Same Code"` when OEM-code matched).
     * - **1/2 consensus** (`inPass1 || inPass2`): kept right below 2/2 (`hitCount + 1`) so a single
     *   conservative AI reply never drops genuine sibling/cross-brand fits (e.g. `V50e`, `T4R`, `Z10R`).
     * - **0/2 AI votes** (`!inPass1 && !inPass2`): **removed** (eliminates unrelated catalog leaks
     *   such as flat LCD `Y21`/`Y21s`/`Y36` on a curved AMOLED master), unless both passes failed
     *   completely (`pass1.isEmpty() && pass2.isEmpty()`), in which case [accumulated] is preserved.
     * - Newly rescued valid models from either pass are appended with brand relation metadata.
     */
    fun reconcileDoubleVerifiedModels(
        accumulated: List<CompatibleComboModel>,
        pass1Models: List<CompatibleComboModel>,
        pass2Models: List<CompatibleComboModel>,
        masterModel: String
    ): List<CompatibleComboModel> {
        fun sanitize(list: List<CompatibleComboModel>): List<CompatibleComboModel> = list
            .mapNotNull { item ->
                val cleanName = DisplayComboParser.cleanModelSuffixesAndDupes(item.name)
                if (!DisplayComboParser.isValidDeviceModelName(cleanName)) return@mapNotNull null
                item.copy(name = cleanName)
            }
            .distinctBy { DisplayComboParser.dedupComparisonKey(it.name) }

        val cleanPass1 = sanitize(pass1Models)
        val cleanPass2 = sanitize(pass2Models)
        if (cleanPass1.isEmpty() && cleanPass2.isEmpty()) return accumulated
        if (cleanPass1.isEmpty()) {
            return reconcileVerifiedModels(accumulated, cleanPass2, masterModel)
        }
        if (cleanPass2.isEmpty()) {
            return reconcileVerifiedModels(accumulated, cleanPass1, masterModel)
        }

        val accByKey = accumulated.associateBy { DisplayComboParser.dedupComparisonKey(it.name) }
        val pass1ByKey = cleanPass1.associateBy { DisplayComboParser.dedupComparisonKey(it.name) }
        val pass2ByKey = cleanPass2.associateBy { DisplayComboParser.dedupComparisonKey(it.name) }
        val orderedKeys = (cleanPass1 + cleanPass2)
            .map { DisplayComboParser.dedupComparisonKey(it.name) }
            .distinct()

        val bothConfirmed = ArrayList<CompatibleComboModel>()
        val singleConfirmed = ArrayList<CompatibleComboModel>()

        for (key in orderedKeys) {
            val in1 = key in pass1ByKey
            val in2 = key in pass2ByKey
            val cleanItem = pass1ByKey[key] ?: pass2ByKey[key] ?: continue
            val prev = accByKey[key]
            val resolved = if (prev != null) {
                val updatedTier = when {
                    prev.confidence == ComboConfidence.SAME_CODE -> prev.tierTag
                    in1 && in2 -> "2× Verified"
                    else -> prev.tierTag
                }
                prev.copy(
                    name = cleanItem.name,
                    hitCount = prev.hitCount + if (in1 && in2) 2 else 1,
                    tierTag = updatedTier
                )
            } else {
                cleanItem.copy(
                    hitCount = if (in1 && in2) 2 else 1,
                    tierTag = if (in1 && in2) "2× Verified" else cleanItem.tierTag,
                    canonicalBrand = cleanItem.canonicalBrand.ifBlank { DisplayComboParser.canonicalBrandKey(cleanItem.name) },
                    crossBrandRelation = DisplayComboParser.resolveCrossBrandRelation(masterModel, cleanItem.name)
                )
            }
            if (in1 && in2) bothConfirmed.add(resolved) else singleConfirmed.add(resolved)
        }

        val combined = bothConfirmed + singleConfirmed
        return combined.ifEmpty { accumulated }
    }

    /**
     * Reconciles the silent final AI cross-check output with the accumulated raw candidates.
     * - Cleans names & promotes confirmed models to the top (boosting `hitCount` by `+1`).
     * - Appends any genuine *new* matching models discovered during the cross-check pass.
     * - Non-destructive safety guard: when `>= 3` valid models were discovered across multiple
     *   prompts, NEVER let a partial/conservative cross-check reply (e.g. `2/5` or `3/5` models,
     *   or omitting corroborated `hitCount >= 2` models) wipe out valid discovered twins —
     *   confirmed models move first, followed by newly rescued models, followed by the
     *   remaining valid accumulated models.
     * - Targeted trimming (`>= 75%` retention and no corroborated `hitCount >= 2` model dropped,
     *   or small `< 3` candidate sets) still removes isolated wrong-part/junk outliers.
     * - Empty/timed-out cross-check falls back cleanly to [accumulated].
     */
    fun reconcileVerifiedModels(
        accumulated: List<CompatibleComboModel>,
        verifiedPayloadModels: List<CompatibleComboModel>,
        masterModel: String
    ): List<CompatibleComboModel> {
        val cleanVerified = verifiedPayloadModels
            .mapNotNull { item ->
                val cleanName = DisplayComboParser.cleanModelSuffixesAndDupes(item.name)
                if (!DisplayComboParser.isValidDeviceModelName(cleanName)) return@mapNotNull null
                item.copy(name = cleanName)
            }
            .distinctBy { DisplayComboParser.dedupComparisonKey(it.name) }
        if (cleanVerified.isEmpty()) return accumulated

        val accumulatedByKey = accumulated.associateBy { DisplayComboParser.dedupComparisonKey(it.name) }
        val verifiedKeys = cleanVerified.map { DisplayComboParser.dedupComparisonKey(it.name) }.toSet()

        val dropsCorroboratedModel = accumulated.any { prev ->
            prev.hitCount >= 2 && DisplayComboParser.dedupComparisonKey(prev.name) !in verifiedKeys
        }
        val matchedExistingCount = accumulated.count { prev ->
            DisplayComboParser.dedupComparisonKey(prev.name) in verifiedKeys
        }
        val isPartialOrConservativeReply = accumulated.size >= 3 && (
            cleanVerified.size <= 2 ||
                matchedExistingCount * 4 < accumulated.size * 3 ||
                dropsCorroboratedModel
            )

        if (isPartialOrConservativeReply) {
            val promotedAndAdded = cleanVerified.map { verified ->
                val key = DisplayComboParser.dedupComparisonKey(verified.name)
                val prev = accumulatedByKey[key]
                if (prev != null) {
                    prev.copy(name = verified.name, hitCount = prev.hitCount + 1)
                } else {
                    verified.copy(
                        canonicalBrand = verified.canonicalBrand.ifBlank { DisplayComboParser.canonicalBrandKey(verified.name) },
                        crossBrandRelation = DisplayComboParser.resolveCrossBrandRelation(masterModel, verified.name)
                    )
                }
            }
            val remainingValid = accumulated.filter { prev ->
                DisplayComboParser.dedupComparisonKey(prev.name) !in verifiedKeys &&
                    DisplayComboParser.isValidDeviceModelName(prev.name)
            }
            return promotedAndAdded + remainingValid
        }

        return cleanVerified.map { verified ->
            val key = DisplayComboParser.dedupComparisonKey(verified.name)
            val prev = accumulatedByKey[key]
            if (prev != null) {
                prev.copy(name = verified.name)
            } else {
                verified.copy(
                    canonicalBrand = verified.canonicalBrand.ifBlank { DisplayComboParser.canonicalBrandKey(verified.name) },
                    crossBrandRelation = DisplayComboParser.resolveCrossBrandRelation(masterModel, verified.name)
                )
            }
        }
    }

    /**
     * Always-on short 8–10 prompt max-recall ladder (or 1 focused code-pivot round if input is an OEM code).
     */
    fun buildAlwaysOnSweepPlan(
        model: String,
        partType: SparePartType
    ): List<SweepRoundSpec> = buildMaxRecallSweepPlan(model, partType)

    /**
     * Phase A ultra-light O(1) DOM probe run every `220ms` with ZERO `cloneNode` allocation.
     * Includes `href`, `ready`, and lightweight `sig` so sequential sweeps never extract a
     * stale DOM left over from the previous prompt before the new query URL commits.
     */
    fun buildLightProbeJs(): String = """
        (function() {
            try {
                var href = (window.location.href || '').toLowerCase();
                var ready = document.readyState !== 'loading';
                var body = document.body;
                if (!body) return JSON.stringify({len:0,hasBar:false,blocked:false,blockReason:'',noData:false,href:href,ready:ready,sig:''});
                var raw = body.innerText || '';
                var len = raw.length;
                var sig = len + ':' + raw.slice(0, 28) + '|' + raw.slice(Math.max(0, len - 28));
                var lower = raw.toLowerCase();
                var blocked = false;
                var blockReason = '';
                if (href.indexOf('/sorry/') !== -1 ||
                    lower.indexOf('unusual traffic') !== -1 ||
                    lower.indexOf("i'm not a robot") !== -1 ||
                    lower.indexOf("verify you're human") !== -1 ||
                    !!document.querySelector('form#captcha-form, iframe[src*="recaptcha"]')) {
                    blocked = true;
                    blockReason = 'captcha';
                } else if (lower.indexOf('before you continue to google') !== -1) {
                    blocked = true;
                    blockReason = 'consent';
                }
                if (blocked) return JSON.stringify({len:len,hasBar:false,blocked:true,blockReason:blockReason,noData:false,href:href,ready:ready,sig:sig});
                var hasBar = !!document.querySelector(
                    'button[aria-label*="Good response" i], button[aria-label*="Bad response" i], ' +
                    'button[aria-label*="Thumbs up" i], button[aria-label*="Thumbs down" i], ' +
                    '[role="button"][aria-label*="Good response" i], [role="button"][aria-label*="Thumbs up" i]'
                );
                var noData = lower.indexOf('no verified cross-matching') !== -1 ||
                    lower.indexOf('no compatible models found') !== -1 ||
                    lower.indexOf("couldn't find compatible") !== -1 ||
                    lower.indexOf('no verified compatible') !== -1;
                return JSON.stringify({len:len,hasBar:hasBar,blocked:false,blockReason:'',noData:noData,href:href,ready:ready,sig:sig});
            } catch (e) {
                return JSON.stringify({len:0,hasBar:false,blocked:false,blockReason:'',noData:false,href:'',ready:false,sig:''});
            }
        })();
    """.trimIndent()

    fun parseProbePayload(evalResult: String?): AiModeProbePayload {
        if (evalResult.isNullOrBlank() || evalResult == "null" || evalResult == "undefined") {
            return AiModeProbePayload()
        }
        return try {
            val decoded = JSONTokener(evalResult.trim()).nextValue()
            val jsonString = when (decoded) {
                is String -> decoded
                is JSONObject -> decoded.toString()
                else -> return AiModeProbePayload()
            }
            val obj = JSONObject(jsonString)
            AiModeProbePayload(
                len = obj.optInt("len", 0),
                hasBar = obj.optBoolean("hasBar", false),
                blocked = obj.optBoolean("blocked", false),
                blockReason = obj.optString("blockReason", ""),
                noData = obj.optBoolean("noData", false),
                href = obj.optString("href", ""),
                ready = obj.optBoolean("ready", false),
                sig = obj.optString("sig", "")
            )
        } catch (_: Exception) {
            AiModeProbePayload()
        }
    }

    fun buildCacheKey(modelKey: String, partType: ComboPartType): String {
        return "${normalizeModelKey(modelKey)}::${partType.id}"
    }

    /**
     * Exact cache key format for Spare Parts Compatibility Finder:
     * `"${partType.name}::${normalizedQuery}"`
     */
    fun buildPartCacheKey(rawModel: String, partType: SparePartType): String {
        return "${partType.name}::${normalizeModelKey(rawModel)}"
    }

    /**
     * High-recall prompt sent to Google Search AI Mode (`udm=50`).
     * Automatically switches to code-lookup format when the query itself is a part code.
     */
    fun buildPartPrompt(rawModel: String, partType: SparePartType): String {
        val clean = rawModel.trim().replace(MULTI_SPACE, " ").uppercase(Locale.US)
        return if (DisplayComboParser.looksLikePartCode(clean)) {
            partType.buildCodeLookupPrompt(clean)
        } else {
            partType.buildQueryPrompt(clean)
        }
    }

    fun buildCodePrompt(rawCode: String, partType: SparePartType): String {
        val code = rawCode.trim().replace(MULTI_SPACE, " ").uppercase(Locale.US)
        return partType.buildCodeLookupPrompt(code)
    }

    fun buildPrompt(rawModel: String, partType: ComboPartType = ComboPartType.DISPLAY_COMBO): String =
        buildPartPrompt(rawModel, partType.toSparePartType())

    /**
     * Safely URL-encodes any prompt string into Google Search AI Mode (`udm=50`).
     */
    fun buildSearchPromptUrl(prompt: String): String {
        val encoded = URLEncoder.encode(prompt.trim(), "UTF-8")
        return "https://www.google.com/search?q=$encoded&udm=50&hl=en&gl=in"
    }

    /**
     * Safely URL-encodes the prompt into Google Search AI Mode (`udm=50`).
     */
    fun buildPartAiModeUrl(rawModel: String, partType: SparePartType): String =
        buildSearchPromptUrl(buildPartPrompt(rawModel, partType))

    fun buildCodeAiModeUrl(rawCode: String, partType: SparePartType): String =
        buildSearchPromptUrl(buildCodePrompt(rawCode, partType))

    fun buildAiModeUrl(rawModel: String, partType: ComboPartType = ComboPartType.DISPLAY_COMBO): String =
        buildPartAiModeUrl(rawModel, partType.toSparePartType())

    /**
     * Builds the ordered sequential sweep queue for a model + spare part.
     * - If the query is already an OEM/part code, runs 1 focused code-lookup round.
     * - In [SweepMode.QUICK], runs 1 high-recall round.
     * - In [SweepMode.DEEP], runs 5 structured prompts (with an optional 6th code-pivot round
     *   appended dynamically when top OEM codes are discovered).
     */
    fun buildSweepPlan(
        model: String,
        partType: SparePartType,
        mode: SweepMode
    ): List<SweepRoundSpec> {
        val clean = model.trim().replace(MULTI_SPACE, " ").uppercase(Locale.US)
        if (DisplayComboParser.looksLikePartCode(clean)) {
            return listOf(
                SweepRoundSpec(
                    index = 0,
                    label = "Code Lookup",
                    prompt = partType.buildCodeLookupPrompt(clean),
                    defaultTierTag = "Direct",
                    isCodePivot = true,
                    pivotCode = clean
                )
            )
        }
        if (mode == SweepMode.QUICK) {
            return listOf(
                SweepRoundSpec(
                    index = 0,
                    label = "Quick Search",
                    prompt = partType.buildQueryPrompt(clean),
                    defaultTierTag = null
                )
            )
        }
        val prompts = SparePartType.buildSearchPrompts(clean, partType)
        val meta = if (partType.isCover) {
            listOf(
                "Exact Body" to "Direct",
                "Cross-Brand Cases" to "Universal",
                "All-Brand Twins" to "Universal",
                "Rebrands" to "Verify Cutout",
                "Master Sweep" to null
            )
        } else {
            listOf(
                "Direct OEM" to "Direct",
                "Universal Charts" to "Universal",
                "Cross-Brand Twins" to "Universal",
                "Codes & Rebrands" to "Verify IC",
                "Master Sweep" to null
            )
        }
        return prompts.mapIndexed { idx, prompt ->
            val (label, tier) = meta.getOrElse(idx) { "Sweep ${idx + 1}" to null }
            SweepRoundSpec(
                index = idx,
                label = label,
                prompt = prompt,
                defaultTierTag = tier
            )
        }
    }

    /**
     * Selects the strongest un-pivoted OEM/part code to append as a dynamic pivot prompt.
     * - Always rejects ingress-protection ratings (`IP65`, `IP68`, `IP69`, etc.).
     * - Skips code-pivot rounds on covers (`BACK_COVER` / `FLIP_COVER`) unless an actual
     *   hardware/model SKU is present.
     */
    fun selectTopCodePivot(
        codes: List<String>,
        alreadyPivoted: Set<String>,
        queryModel: String,
        partType: SparePartType? = null
    ): String? = DisplayComboParser.prioritizePivotCodes(
        codes = codes,
        limit = 1,
        isCoverPart = partType?.isCover == true,
        queryModel = queryModel,
        alreadyPivoted = alreadyPivoted,
        partType = partType
    ).firstOrNull()

    private fun normalizePanelFamily(rawPanel: String?): String? {
        val p = rawPanel?.trim()?.uppercase(Locale.US).orEmpty()
        if (p.isEmpty()) return null
        return when {
            p.contains("AMOLED") || p.contains("OLED") || p.contains("POLED") || p.contains("P-OLED") || p.contains("LTPO") -> "OLED"
            p.contains("IPS") || p.contains("LCD") || p.contains("TFT") || p.contains("PLS") || p.contains("LTPS") -> "LCD"
            else -> null
        }
    }

    /**
     * Hard physical compatibility gate applied once [masterSpec] and [candidateSpec] are loaded:
     * - For Covers (`BACK_COVER` / `FLIP_COVER`): rejects `|Δinches| > 0.08`, `|ΔH| > 1.2mm`,
     *   `|ΔW| > 1.2mm`, or `|ΔT| > 1.0mm`.
     * - For `DISPLAY`: rejects tablet mismatch, **Flat vs Curved** mismatch, **OLED/AMOLED vs LCD/IPS**
     *   mismatch, or `|Δinches| > 0.08`.
     * Un-fetched specs (null or missing fields) pass until verified.
     */
    fun passesHardwareCompatibilityGate(
        partType: SparePartType,
        masterSpec: DeviceSpecEntity?,
        candidateSpec: DeviceSpecEntity?
    ): Boolean {
        if (masterSpec == null || candidateSpec == null) return true
        val mIn = masterSpec.verifiedInches?.toDouble()?.takeIf { it > 3.5 }
            ?: masterSpec.displayInches.takeIf { it > 3.5 }
        val cIn = candidateSpec.verifiedInches?.toDouble()?.takeIf { it > 3.5 }
            ?: candidateSpec.displayInches.takeIf { it > 3.5 }

        if (partType.isCover) {
            if (mIn != null && cIn != null && kotlin.math.abs(cIn - mIn) > 0.08) {
                return false
            }
            val mH = masterSpec.verifiedHeightMm?.toDouble()?.takeIf { it in 100.0..360.0 }
                ?: masterSpec.heightMm.takeIf { it in 100.0..360.0 }
            val mW = masterSpec.verifiedWidthMm?.toDouble()?.takeIf { it in 45.0..260.0 }
                ?: masterSpec.widthMm.takeIf { it in 45.0..260.0 }
            val cH = candidateSpec.verifiedHeightMm?.toDouble()?.takeIf { it in 100.0..360.0 }
                ?: candidateSpec.heightMm.takeIf { it in 100.0..360.0 }
            val cW = candidateSpec.verifiedWidthMm?.toDouble()?.takeIf { it in 45.0..260.0 }
                ?: candidateSpec.widthMm.takeIf { it in 45.0..260.0 }
            if (mH != null && cH != null && kotlin.math.abs(cH - mH) > 1.2) {
                return false
            }
            if (mW != null && cW != null && kotlin.math.abs(cW - mW) > 1.2) {
                return false
            }
            val mT = masterSpec.thicknessMm?.toDouble()?.takeIf { it in 4.0..20.0 }
            val cT = candidateSpec.thicknessMm?.toDouble()?.takeIf { it in 4.0..20.0 }
            if (mT != null && cT != null && kotlin.math.abs(cT - mT) > 1.0) {
                return false
            }
            return true
        }

        if (partType == SparePartType.DISPLAY) {
            if (masterSpec.isTablet() != candidateSpec.isTablet()) {
                return false
            }
            // Reject Flat vs Curved mismatch — a curved display never fits a flat chassis and vice versa.
            val mCurved = masterSpec.verifiedIsCurved ?: (if (masterSpec.isCurved) true else null)
            val cCurved = candidateSpec.verifiedIsCurved ?: (if (candidateSpec.isCurved) true else null)
            if (mCurved != null && cCurved != null && mCurved != cCurved) {
                return false
            }
            // Reject AMOLED/OLED vs IPS/LCD/TFT mismatch.
            val mTech = normalizePanelFamily(masterSpec.displayPanel)
            val cTech = normalizePanelFamily(candidateSpec.displayPanel)
            if (mTech != null && cTech != null && mTech != cTech) {
                return false
            }
            // Tight screen-size tolerance (±0.08").
            if (mIn != null && cIn != null && kotlin.math.abs(cIn - mIn) > 0.08) {
                return false
            }
            return true
        }

        // Soft/contextual gate for the 9 non-display mechanical/electrical spare parts:
        // exclude obvious phone-vs-tablet or extreme off-generation outliers while preserving
        // verified sibling & cross-brand matches that naturally differ slightly in outer size.
        if (masterSpec.isTablet() != candidateSpec.isTablet()) {
            return false
        }
        if (mIn != null && cIn != null && kotlin.math.abs(cIn - mIn) > 1.2) {
            return false
        }
        val mH = masterSpec.verifiedHeightMm?.toDouble()?.takeIf { it in 100.0..360.0 }
            ?: masterSpec.heightMm.takeIf { it in 100.0..360.0 }
        val mW = masterSpec.verifiedWidthMm?.toDouble()?.takeIf { it in 45.0..260.0 }
            ?: masterSpec.widthMm.takeIf { it in 45.0..260.0 }
        val cH = candidateSpec.verifiedHeightMm?.toDouble()?.takeIf { it in 100.0..360.0 }
            ?: candidateSpec.heightMm.takeIf { it in 100.0..360.0 }
        val cW = candidateSpec.verifiedWidthMm?.toDouble()?.takeIf { it in 45.0..260.0 }
            ?: candidateSpec.widthMm.takeIf { it in 45.0..260.0 }
        if (mH != null && cH != null && kotlin.math.abs(cH - mH) > 18.0) {
            return false
        }
        if (mW != null && cW != null && kotlin.math.abs(cW - mW) > 12.0) {
            return false
        }
        return true
    }

    /**
     * Feeds a single AI Mode sweep step through [DisplayComboParser.parseAndNormalize] and
     * cumulatively merges it into [existing] without ever overwriting earlier hits when a
     * later step returns empty or stalls.
     */
    fun parseAndMergeNormalizedStep(
        existing: NormalizedPartSchema?,
        masterModel: String,
        payload: AiModeExtractionPayload,
        roundSpec: SweepRoundSpec?,
        isCoverPart: Boolean
    ): NormalizedPartSchema {
        val base = existing ?: NormalizedPartSchema(
            masterModel = DisplayComboParser.normalizeModelKey(masterModel).ifBlank { masterModel.trim().uppercase(Locale.US) }
        )
        val rawLines = buildList {
            if (payload.bulletItems.isNotEmpty()) {
                payload.bulletItems.forEach { add(it.text) }
            } else {
                addAll(payload.bullets)
            }
            if (payload.text.isNotBlank()) {
                addAll(payload.text.replace("\r\n", "\n").replace('\r', '\n').lines())
            }
        }
        val defaultTier = FitmentTier.fromTierTag(roundSpec?.defaultTierTag, isCoverPart = isCoverPart)
        val incoming = DisplayComboParser.parseAndNormalize(
            masterModel = base.masterModel,
            rawLines = rawLines,
            rawSources = payload.sources,
            defaultTier = defaultTier,
            isCoverPart = isCoverPart
        )
        if (incoming.models.isEmpty() && incoming.partCodes.isEmpty() && incoming.sources.isEmpty() && incoming.notes.isEmpty()) {
            return base
        }
        return DisplayComboParser.mergeNormalizedSchemas(base, incoming)
    }

    /**
     * Smart cross-round merge reusing [DisplayComboParser]'s variant-safe matching:
     * - Highest tier wins (`Direct` > `Universal` > `Verify IC`).
     * - Richest model label wins (`V20 (V2029)` over bare `V20`).
     * - Increments [CompatibleComboModel.hitCount] at most once per incoming round.
     * - Sorts by tier priority desc, consensus hitCount desc, and name asc.
     */
    fun mergeCompatibleModelLists(
        existing: List<CompatibleComboModel>,
        incoming: List<CompatibleComboModel>,
        incrementHitForSameRound: Boolean = true
    ): List<CompatibleComboModel> {
        val resultsByKey = linkedMapOf<String, CompatibleComboModel>()
        val baseIndexMap = mutableMapOf<String, MutableList<String>>()
        val bumpedKeysThisRound = mutableSetOf<String>()

        fun putNew(key: String, baseKey: String, model: CompatibleComboModel) {
            resultsByKey[key] = model
            baseIndexMap.getOrPut(baseKey) { mutableListOf() }.add(key)
        }

        fun replaceKey(oldKey: String, newKey: String, baseKey: String, merged: CompatibleComboModel) {
            if (oldKey == newKey) {
                resultsByKey[oldKey] = merged
            } else {
                val rebuilt = linkedMapOf<String, CompatibleComboModel>()
                resultsByKey.forEach { (k, v) ->
                    if (k == oldKey) rebuilt[newKey] = merged else rebuilt[k] = v
                }
                resultsByKey.clear()
                resultsByKey.putAll(rebuilt)
                val list = baseIndexMap.getOrPut(baseKey) { mutableListOf() }
                val idx = list.indexOf(oldKey)
                if (idx >= 0) list[idx] = newKey else list.add(newKey)
            }
        }

        for (item in existing) {
            val candKey = DisplayComboParser.dedupComparisonKey(item.name)
            val baseKey = DisplayComboParser.baseModelComparisonKey(item.name)
            val ex = resultsByKey[candKey]
            if (ex != null) {
                resultsByKey[candKey] = DisplayComboParser.mergeCompatiblePair(ex, item, incrementHit = false)
                continue
            }
            var mergedIntoExisting = false
            for (existingKey in baseIndexMap[baseKey].orEmpty()) {
                val existingEntry = resultsByKey[existingKey] ?: continue
                if (!DisplayComboParser.canMergeVariants(existingEntry.name, item.name)) continue
                val merged = DisplayComboParser.mergeCompatiblePair(existingEntry, item, incrementHit = false)
                replaceKey(existingKey, DisplayComboParser.dedupComparisonKey(merged.name), baseKey, merged)
                mergedIntoExisting = true
                break
            }
            if (!mergedIntoExisting) {
                putNew(candKey, baseKey, item)
            }
        }

        for (item in incoming) {
            val candKey = DisplayComboParser.dedupComparisonKey(item.name)
            val baseKey = DisplayComboParser.baseModelComparisonKey(item.name)
            val ex = resultsByKey[candKey]
            if (ex != null) {
                val shouldBump = incrementHitForSameRound && candKey !in bumpedKeysThisRound
                val merged = DisplayComboParser.mergeCompatiblePair(ex, item, incrementHit = shouldBump)
                resultsByKey[candKey] = merged
                if (shouldBump) bumpedKeysThisRound.add(candKey)
                continue
            }
            var mergedIntoExisting = false
            for (existingKey in baseIndexMap[baseKey].orEmpty().toList()) {
                val existingEntry = resultsByKey[existingKey] ?: continue
                if (!DisplayComboParser.canMergeVariants(existingEntry.name, item.name)) continue
                val shouldBump = incrementHitForSameRound && existingKey !in bumpedKeysThisRound
                val merged = DisplayComboParser.mergeCompatiblePair(existingEntry, item, incrementHit = shouldBump)
                val newKey = DisplayComboParser.dedupComparisonKey(merged.name)
                replaceKey(existingKey, newKey, baseKey, merged)
                if (shouldBump) {
                    bumpedKeysThisRound.add(existingKey)
                    bumpedKeysThisRound.add(newKey)
                }
                mergedIntoExisting = true
                break
            }
            if (!mergedIntoExisting) {
                if (resultsByKey.size < 250) {
                    putNew(candKey, baseKey, item)
                    bumpedKeysThisRound.add(candKey)
                }
            }
        }

        return resultsByKey.values.sortedWith(
            compareByDescending<CompatibleComboModel> { DisplayComboParser.tierPriority(it.tierTag) }
                .thenByDescending { it.hitCount }
                .thenBy { it.name.lowercase(Locale.US) }
        )
    }

    /**
     * Keeps automated WebView navigation strictly on HTTPS Google hosts.
     */
    fun isAllowedAutoNavigationUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.trim().lowercase(Locale.US)
        if (!lower.startsWith("https://")) return false
        val afterScheme = lower.removePrefix("https://")
        val host = afterScheme.substringBefore('/').substringBefore('?').substringBefore(':')
        return host == "google.com" ||
            host.endsWith(".google.com") ||
            host.endsWith(".google.co.in") ||
            host == "google.co.in" ||
            host == "gstatic.com" ||
            host.endsWith(".gstatic.com") ||
            host.endsWith(".googleapis.com") ||
            host == "recaptcha.net" ||
            host.endsWith(".recaptcha.net")
    }

    /**
     * Read-only DOM extraction JS (zero `@JavascriptInterface` bridges):
     * - Detects genuine CAPTCHA/sorry/consent blocks ONLY (never pauses on normal "Sign in").
     * - Walks ALL `ul li, ol li, [role="listitem"]` across ALL turns in the AI Mode answer
     *   container (including follow-up replies inside `Live Page`).
     * - PRESERVES inline dotted-underline entity nodes (`<a>`, `<button>`, `<mark>`, `<span>`!)
     *   inside `<li>`; removes ONLY genuine trailing citation/source badges (`sup`, `svg`,
     *   domain/`+N` chips, source/citation/learn-more/view-source buttons, or image-only site badges).
     * - Tracks section headings (`h2, h3, h4, strong, p`) above each list and emits
     *   `{ text, sectionHeading }` per bullet, skipping conversational/question headings.
     */
    fun buildExtractionJs(): String = """
        (function() {
            try {
                var href = (window.location.href || '').toLowerCase();
                var body = document.body;
                if (!body) {
                    return JSON.stringify({
                        items: [],
                        sources: [],
                        hasFeedbackBar: false,
                        noDataMessage: false,
                        bodySignature: '',
                        blocked: false,
                        blockReason: '',
                        debugCount: 0,
                        text: ''
                    });
                }

                var rawBody = (body.innerText || '');
                var lowerBody = rawBody.toLowerCase();

                var blocked = false;
                var blockReason = '';
                if (href.indexOf('/sorry/') !== -1 ||
                    lowerBody.indexOf('unusual traffic') !== -1 ||
                    lowerBody.indexOf("i'm not a robot") !== -1 ||
                    lowerBody.indexOf("verify you're human") !== -1 ||
                    !!document.querySelector('form#captcha-form, iframe[src*="recaptcha"]')) {
                    blocked = true;
                    blockReason = 'captcha';
                } else if (lowerBody.indexOf('before you continue to google') !== -1) {
                    blocked = true;
                    blockReason = 'consent';
                }

                if (blocked) {
                    return JSON.stringify({
                        items: [],
                        sources: [],
                        hasFeedbackBar: false,
                        noDataMessage: false,
                        bodySignature: '',
                        blocked: true,
                        blockReason: blockReason,
                        debugCount: 0,
                        text: ''
                    });
                }

                var echoMarkers = [
                    'universal compatible display combo',
                    'battery model code and compatible',
                    'matching charging board cc board list',
                    'middle frame housing chassis',
                    'sim tray holder compatible',
                    'ringer loudspeaker buzzer box',
                    'ear speaker earpiece receiver',
                    'back panel rear glass door',
                    'camera lens glass frame compatible',
                    'power volume button flex strip',
                    'back cover tpu silicone matte hard case pouch',
                    'flip cover wallet book magnetic flap case',
                    'exact same body dimensions, camera cutout and button placement',
                    'used by indian wholesalers and online listings',
                    'fits-also models',
                    'shared cross-brand rebranded phones using the same',
                    'global and china rebrand names, year variants',
                    'grouped as 1. direct body fit 2. universal case listing 3. verify cutout',
                    'include oem, aftermarket',
                    'include oem and aftermarket',
                    'india and global shared models',
                    'compatible oem and aftermarket phone models',
                    'compatible phone models list india',
                    'only bullet list model names',
                    'bullet list no extra text',
                    'act as a mobile spare-parts',
                    'indian repair technicians',
                    'output only',
                    'zero introductory',
                    'exact oem and service-pack compatible',
                    'group by direct drop-in matches as brand series',
                    'universal aftermarket loose',
                    'compatibility chart models list used in india wholesale',
                    'list all matching models',
                    'shared cross-brand compatible',
                    'oem part code, chassis code, china/global rebrand names',
                    'complete master list of all remaining',
                    'not to miss — include every sub-variant',
                    'grouped as 1. direct drop-in',
                    'grouped as 1. direct 2. universal',
                    'direct oem service-pack compatible',
                    'universal aftermarket loose',
                    'shared cross-brand',
                    'all remaining',
                    'sub-variants (s/e/t/i/a/g/c/x/pro/plus/4g/5g)',
                    'china/global rebrands and release-year variants',
                    'including unrelated oems',
                    'all brands including unrelated oems',
                    'unrelated cross-brand rebranded',
                    'shared sibling and unrelated cross-brand',
                    'same screen/body/part across different brands',
                    'lenovo, moto, motorola, zte, nubia, hmd, tcl',
                    'flipkart/amazon/meesho fits-also models',
                    'without extra message',
                    'cross brand compatible',
                    'other brands list',
                    'combodekho mobilepartsfinder proglide',
                    'universaldisplay combodekho mobilepartsfinder',
                    'site:universaldisplay.in',
                    'site:combodekho.com',
                    'site:mobilepartsfinder.com',
                    'site:proglide.in',
                    '4g 5g pro plus s e t i a',
                    'model code part number compatible models',
                    'model codes oem part code chassis code',
                    'matching phone models list without extra message',
                    'ai mode reply for',
                    'ask anything',
                    'all mode',
                    'matching models without extra message send only list',
                    'same size fitting models india list',
                    'universal replacement twin models list',
                    'flipkart amazon meesho fits also compatible models list',
                    'keep genuine sibling, edition, 4g/5g, and cross-brand twin models',
                    'also include any other genuine matching',
                    'second independent accuracy check',
                    'strictly reject any flat-vs-curved',
                    'exact same screen size panel type',
                    'from this list:',
                    'which ones are real phone or tablet models',
                    'reply only with clean phone model names',
                    'no codes, no specs, no amoled/lcd suffixes'
                ];

                var noDataPhrases = [
                    'no verified cross-matching',
                    'no verified compatible',
                    'compatibility data unavailable',
                    'no confirmed',
                    'no compatible models found',
                    'cannot find compatible',
                    'if you share the oem',
                    "i couldn't find",
                    "couldn't find compatible",
                    'unavailable for this'
                ];

                var skippedHeadingMarkers = [
                    'important fitment rules',
                    'important fitment',
                    'fitment rules',
                    'tier breakdown',
                    'full reference',
                    'reference database',
                    'why it might not match',
                    'might not match',
                    'let me know',
                    'if you are',
                    'if you need',
                    'if you want',
                    'tell me',
                    'share your',
                    'follow-up',
                    'sources & citations',
                    'web sources',
                    'related searches',
                    'people also ask',
                    'other models from',
                    'more from this brand',
                    'more models from',
                    'similar phones',
                    'popular phones',
                    'you may also like',
                    'explore more',
                    'also consider',
                    'latest phones',
                    'upcoming phones',
                    'recommended phones',
                    'other devices',
                    'compare with'
                ];

                var shoppingCardRegex = /(?:[₹$€]\s?\d|★|\(\d+\.\d\)|\b100%\s*original\b|\badd to cart\b|\bbuy now\b)/i;
                var citationBadgeTextRegex = /^[a-z0-9.-]+\.(?:in|com|net|org|co\.in|io|tech|info|me|app)(?:\s*\+\d+)?$/i;
                var countBadgeRegex = /^\+\d+$/;
                var trailingDomainRegex = /\s+[a-z0-9.-]+\.(?:in|com|net|org|co\.in)(?:\s*\+\d+)?\s*$/i;
                var leadingBulletRegex = /^(?:[•\-*▪▸→·]|\d{1,2}[.)])\s*/;
                var phoneBrandHint = /\b(oppo|vivo|realme|redmi|xiaomi|mi|poco|samsung|galaxy|oneplus|iqoo|motorola|moto|infinix|tecno|itel|honor|huawei|nokia|nothing|cmf|lava|pixel|asus|rog|zte|nubia|lenovo|sony|xperia|meizu|ipad|iphone|apple|hmd|micromax|tcl|alcatel|lg|htc|sharp|narzo|nord|reno|find|spark|pova|camon|benco|wiko|gionee|coolpad|fairphone)\b/i;
                var proseVerbRegex = /(?:\s+(?:uses|has|have|is|are|was|were|can|could|will|would|should|shares|features|comes|fits|works|listed|means|differs|requires)\s+|\b(?:database|databases|reference|references)\b)/i;
                var referenceDbRegex = /(?:full reference database|reference databases|universal display and combodekho|combodekho and universal display)/i;
                var inlineDomainRegex = /\b([a-z0-9.-]+\.(?:in|com|net|org|co\.in))\b/gi;
                var cssHardTokenRegex = /(?:[{}]|rgba\s*\(|-webkit-|-moz-|font-size|font-weight|background-color|border-radius|margin-|padding-|line-height|#[0-9a-f]{3,8}\b)/i;
                var cssUnitRegex = /\b\d+(?:\.\d+)?(?:px|rem|em)\b/i;
                var cssStrictPropRegex = /(?:^|[\s;])(?:color|font|font-size|font-weight|margin|padding|border|display|position|align-items|justify-content|flex-direction|flex-wrap|grid-template|width|height|background|opacity|z-index|overflow|text-align|visibility)\s*:\s*/i;
                var cssTagSet = { style: 1, script: 1, noscript: 1, template: 1, svg: 1, meta: 1, link: 1 };

                function isCssLine(s) {
                    if (!s) return false;
                    if (cssHardTokenRegex.test(s)) return true;
                    if (cssUnitRegex.test(s)) return true;
                    if (s.indexOf(';') !== -1 && (s.indexOf(':') !== -1 || /color|font|margin|padding|border|display|position|width|height/i.test(s))) {
                        return true;
                    }
                    if (s.indexOf('#') !== -1) return true;
                    if (cssStrictPropRegex.test(s)) return true;
                    return false;
                }

                function isEcho(s) {
                    var l = (s || '').toLowerCase();
                    for (var k = 0; k < echoMarkers.length; k++) {
                        if (l.indexOf(echoMarkers[k]) !== -1) return true;
                    }
                    return false;
                }

                function isSkippedHeading(h) {
                    var l = (h || '').replace(/\s+/g, ' ').trim().toLowerCase();
                    if (!l) return false;
                    if (l === 'sources' || l === 'sources:' || l.indexOf('sources:') === 0) return true;
                    for (var k = 0; k < skippedHeadingMarkers.length; k++) {
                        if (l.indexOf(skippedHeadingMarkers[k]) !== -1) return true;
                    }
                    return false;
                }

                function isInsideExcludedContainer(el) {
                    var cur = el;
                    var isInTable = false;
                    var checkTable = el;
                    while (checkTable && checkTable.nodeType === 1) {
                        var ct = (checkTable.tagName || '').toLowerCase();
                        if (ct === 'table' || ct === 'tr' || ct === 'td' || ct === 'th') {
                            isInTable = true;
                            break;
                        }
                        checkTable = checkTable.parentNode;
                    }
                    while (cur) {
                        if (cur.nodeType === 1) {
                            var tag = (cur.tagName || '').toLowerCase();
                            if (cssTagSet[tag] || tag === 'header' || tag === 'nav' || tag === 'footer' ||
                                tag === 'form' || tag === 'input' || tag === 'textarea') {
                                return true;
                            }
                            if (cur.hasAttribute && cur.hasAttribute('hidden')) {
                                return true;
                            }
                            var role = (cur.getAttribute('role') || '').toLowerCase();
                            if (role === 'search' || role === 'navigation' || role === 'complementary' || role === 'banner') {
                                return true;
                            }
                            try {
                                var cs = window.getComputedStyle(cur);
                                if (cs) {
                                    if (cs.display === 'none' || cs.visibility === 'hidden') {
                                        return true;
                                    }
                                    var isHorizontalCarousel = !isInTable && tag !== 'body' && tag !== 'html' && tag !== 'main' &&
                                        (cs.overflowX === 'auto' || cs.overflowX === 'scroll') &&
                                        cs.display === 'flex' && cs.flexDirection === 'row' &&
                                        !(cur.querySelector && cur.querySelector('ul, ol'));
                                    if (isHorizontalCarousel) {
                                        return true;
                                    }
                                }
                            } catch (_csErr) {}
                        }
                        if (cur.parentNode) {
                            cur = cur.parentNode;
                        } else if (cur.host) {
                            cur = cur.host;
                        } else {
                            cur = null;
                        }
                    }
                    return false;
                }

                function isShoppingOrMediaCard(el) {
                    if (!el) return true;
                    var raw = (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();
                    if (shoppingCardRegex.test(raw)) return true;
                    try {
                        var imgs = el.querySelectorAll('img');
                        if (imgs.length > 0) {
                            var textWithoutCite = raw.replace(trailingDomainRegex, '').trim();
                            // Skip genuine media product cards, NOT text bullets with a tiny favicon inside a citation pill
                            var hasProductImg = false;
                            for (var ii = 0; ii < imgs.length; ii++) {
                                var rect = imgs[ii].getBoundingClientRect();
                                if (rect && rect.width >= 48 && rect.height >= 48) {
                                    hasProductImg = true;
                                    break;
                                }
                            }
                            if (hasProductImg && textWithoutCite.length > 20) return true;
                        }
                    } catch (_imgErr) {}
                    return false;
                }

                function collectAcrossShadows(root, selector, out, seenNodes) {
                    if (!root || !root.querySelectorAll) return;
                    var matched = root.querySelectorAll(selector);
                    for (var i = 0; i < matched.length; i++) {
                        var node = matched[i];
                        if (seenNodes.indexOf(node) === -1) {
                            seenNodes.push(node);
                            out.push(node);
                        }
                    }
                    var all = root.querySelectorAll('*');
                    for (var j = 0; j < all.length; j++) {
                        var sr = all[j].shadowRoot;
                        if (sr) {
                            collectAcrossShadows(sr, selector, out, seenNodes);
                        }
                    }
                }

                var items = [];
                var seenItems = {};
                var sources = [];
                var seenSources = {};

                function pushSource(raw) {
                    var clean = (raw || '').replace(/\s+/g, ' ').replace(/\s*\+\d+\s*$/, '').trim().replace(/^www\./i, '');
                    if (!clean || clean.length < 4 || clean.length > 80) return;
                    var key = clean.toLowerCase();
                    if (!seenSources[key] && sources.length < 30) {
                        seenSources[key] = true;
                        sources.push(clean);
                    }
                }

                function harvestReferenceSources(line, nodeEl) {
                    if (!line) return;
                    var match;
                    inlineDomainRegex.lastIndex = 0;
                    while ((match = inlineDomainRegex.exec(line)) !== null) {
                        if (match[1]) pushSource(match[1]);
                    }
                    var lower = line.toLowerCase();
                    if (lower.indexOf('universal display') !== -1) pushSource('universaldisplay.in');
                    if (lower.indexOf('combodekho') !== -1) pushSource('combodekho.com');
                    if (nodeEl && nodeEl.querySelectorAll) {
                        var anchors = nodeEl.querySelectorAll('a[href]');
                        for (var ah = 0; ah < anchors.length; ah++) {
                            try {
                                var hrefAttr = anchors[ah].getAttribute('href') || '';
                                if (hrefAttr.indexOf('http') === 0) {
                                    var parsedUrl = new URL(hrefAttr);
                                    if (parsedUrl.hostname) pushSource(parsedUrl.hostname);
                                }
                            } catch (_rh) {}
                        }
                    }
                }

                function isStrictSectionHeading(txt) {
                    if (!txt || txt.length < 3 || txt.length > 76) return false;
                    if (txt.charAt(txt.length - 1) === '.') return false;
                    if (isEcho(txt) || referenceDbRegex.test(txt) || proseVerbRegex.test(txt)) return false;
                    // Colon-prefix data bullets with models after ":" are NOT headings
                    if (txt.indexOf(':') !== -1 && txt.charAt(txt.length - 1) !== ':') {
                        return false;
                    }
                    if (txt.charAt(txt.length - 1) === ':') return true;
                    return /\b(sold in india|global models|imported models|international models|direct|drop[- ]in|body fit|same body|case listing|service[- ]pack|catalog group|extended|verify ic|verify cutout|camera cutout|multi[- ]model|important fitment|tier breakdown|why it might not match)\b/i.test(txt);
                }

                function isDomainOrCountBadge(text) {
                    var t = (text || '').replace(/\s+/g, ' ').trim();
                    if (!t) return false;
                    if (countBadgeRegex.test(t)) return true;
                    if (phoneBrandHint.test(t) && t.indexOf('.') === -1) return false;
                    return citationBadgeTextRegex.test(t);
                }

                function isCitationAriaLabel(label) {
                    var l = (label || '').toLowerCase();
                    return l.indexOf('source') !== -1 ||
                        l.indexOf('citation') !== -1 ||
                        l.indexOf('learn more') !== -1 ||
                        l.indexOf('view source') !== -1;
                }

                // Walks previous siblings (and ancestor previous siblings) to find the section heading above a list
                function findSectionHeadingForListItem(li) {
                    var listEl = li;
                    var cur = li.parentNode;
                    while (cur && cur.nodeType === 1) {
                        var cTag = (cur.tagName || '').toLowerCase();
                        if (cTag === 'ul' || cTag === 'ol' || (cur.getAttribute('role') || '').toLowerCase() === 'list') {
                            listEl = cur;
                            break;
                        }
                        cur = cur.parentNode;
                    }

                    function inspectHeadingCandidate(node) {
                        if (!node || node.nodeType !== 1) return '';
                        var tag = (node.tagName || '').toLowerCase();
                        if (tag === 'ul' || tag === 'ol' || tag === 'nav' || tag === 'header' || tag === 'footer') return '';
                        if (tag === 'h1' || tag === 'h2' || tag === 'h3' || tag === 'h4') {
                            var ht = (node.textContent || '').replace(/[\u00A0\s]+/g, ' ').trim();
                            if (ht.length >= 3 && ht.length <= 100 && !isEcho(ht)) return ht;
                        }
                        var directHead = node.querySelector && node.querySelector(':scope > h1, :scope > h2, :scope > h3, :scope > h4, :scope > p > strong, :scope > strong, :scope > b, :scope > p');
                        if (directHead) {
                            var dht = (directHead.textContent || '').replace(/[\u00A0\s]+/g, ' ').trim();
                            if (dht.length >= 3 && dht.length <= 100 && !isEcho(dht)) return dht;
                        }
                        var txt = (node.textContent || '').replace(/[\u00A0\s]+/g, ' ').trim();
                        if (isStrictSectionHeading(txt)) {
                            if (tag === 'strong' || tag === 'b' || tag === 'p' || tag === 'div') {
                                var endsColon = txt.charAt(txt.length - 1) === ':';
                                var hasRegionWord = /\b(india|indian|global|imported|international|aftermarket|universal|oem|direct|drop[- ]in|body fit|same body|case listing|service[- ]pack|catalog group|extended|verify ic|verify cutout|camera cutout|thickness|multi[- ]model|without[- ]frame|loose|important fitment|tier breakdown|why it might|follow[- ]up)\b/i.test(txt);
                                var isBold = false;
                                try {
                                    var cs = window.getComputedStyle(node);
                                    isBold = cs && parseInt(cs.fontWeight || '400', 10) >= 600;
                                } catch (_bw) {}
                                if (endsColon || hasRegionWord || isBold) {
                                    return txt;
                                }
                            }
                        }
                        return '';
                    }

                    var probe = listEl;
                    var stepsUp = 0;
                    while (probe && probe.nodeType === 1 && stepsUp < 4) {
                        var pTag = (probe.tagName || '').toLowerCase();
                        if (pTag === 'main' || pTag === 'body' || pTag === 'html') break;
                        var prev = probe.previousElementSibling;
                        var backCount = 0;
                        while (prev && backCount < 5) {
                            var found = inspectHeadingCandidate(prev);
                            if (found) return found;
                            // If a previous container holds headings inside it (e.g. wrapped <h3> or <p><strong>), grab the last heading inside it
                            if (prev.querySelectorAll) {
                                var innerHeads = prev.querySelectorAll('h1, h2, h3, h4, p > strong, strong, p');
                                if (innerHeads.length > 0 && innerHeads.length <= 6) {
                                    var lastText = (innerHeads[innerHeads.length - 1].textContent || '').replace(/[\u00A0\s]+/g, ' ').trim();
                                    if (isStrictSectionHeading(lastText)) {
                                        return lastText;
                                    }
                                }
                            }
                            prev = prev.previousElementSibling;
                            backCount++;
                        }
                        probe = probe.parentElement;
                        stepsUp++;
                    }
                    return '';
                }

                function cleanCandidateText(li) {
                    var clone = li.cloneNode(true);

                    // 1. Remove style/script/noscript/template/svg/meta/link tags, superscripts, and hidden nodes
                    var alwaysNoise = clone.querySelectorAll('style, script, noscript, template, svg, meta, link, sup');
                    for (var n = alwaysNoise.length - 1; n >= 0; n--) {
                        var ne = alwaysNoise[n];
                        var neTag = (ne.tagName || '').toLowerCase();
                        if (neTag === 'sup') {
                            var neText = (ne.textContent || '').trim();
                            if (isDomainOrCountBadge(neText)) pushSource(neText);
                        }
                        if (ne.parentNode) ne.parentNode.removeChild(ne);
                    }
                    var hiddenInline = clone.querySelectorAll('[hidden], [style*="display:none"], [style*="display: none"], [style*="visibility:hidden"], [style*="visibility: hidden"]');
                    for (var h = hiddenInline.length - 1; h >= 0; h--) {
                        if (hiddenInline[h].parentNode) hiddenInline[h].parentNode.removeChild(hiddenInline[h]);
                    }

                    // 2. Remove source-badge elements that wrap <img> AND contain only site name / +N / empty text
                    var imgWrappers = clone.querySelectorAll('a, button, span');
                    for (var w = imgWrappers.length - 1; w >= 0; w--) {
                        var el = imgWrappers[w];
                        if (!el.parentNode) continue;
                        if (el.querySelector && el.querySelector('img')) {
                            var wText = (el.textContent || '').replace(/[\u00A0\s]+/g, ' ').trim();
                            var wAria = el.getAttribute('aria-label') || '';
                            var isOnlyBadge = !wText ||
                                isDomainOrCountBadge(wText) ||
                                isCitationAriaLabel(wAria) ||
                                (!phoneBrandHint.test(wText) && /\+\d+/.test(wText) && wText.length <= 36);
                            if (isOnlyBadge) {
                                if (isDomainOrCountBadge(wText)) pushSource(wText);
                                el.parentNode.removeChild(el);
                            }
                        }
                    }

                    // Remove any stray bare <img> without deleting sibling entity text nodes
                    var imgs = clone.querySelectorAll('img');
                    for (var im = imgs.length - 1; im >= 0; im--) {
                        if (imgs[im].parentNode) imgs[im].parentNode.removeChild(imgs[im]);
                    }

                    // 3. Remove ONLY genuine citation/source buttons & links.
                    // CRITICAL: DO NOT remove dotted-underline inline entity <a>/<button>/<span>/<mark> nodes containing phone model names
                    // even if their aria-label starts with "Learn more about <Phone>"!
                    var interactiveNodes = clone.querySelectorAll('a, button');
                    for (var a = interactiveNodes.length - 1; a >= 0; a--) {
                        var node = interactiveNodes[a];
                        if (!node.parentNode) continue;
                        var nText = (node.textContent || '').replace(/[\u00A0\s]+/g, ' ').trim();
                        var nAria = node.getAttribute('aria-label') || '';
                        var isBrandEntity = phoneBrandHint.test(nText) && !citationBadgeTextRegex.test(nText);
                        var isPureSourceOnly = isDomainOrCountBadge(nText) ||
                            /^(?:source|sources|citation|citations|view source|learn more)$/i.test(nAria.trim());
                        if (isBrandEntity && !isPureSourceOnly) {
                            // Keep dotted-underline entity node intact!
                            continue;
                        }
                        var isCitation = !nText ||
                            isDomainOrCountBadge(nText) ||
                            (!isBrandEntity && isCitationAriaLabel(nAria));
                        if (isCitation) {
                            if (isDomainOrCountBadge(nText) && !countBadgeRegex.test(nText)) {
                                pushSource(nText);
                            } else if (node.tagName && node.tagName.toLowerCase() === 'a') {
                                try {
                                    var hrefAttr = node.getAttribute('href') || '';
                                    if (hrefAttr.indexOf('http') === 0) {
                                        var parsedUrl = new URL(hrefAttr);
                                        if (parsedUrl.hostname) pushSource(parsedUrl.hostname);
                                    }
                                } catch (_u) {}
                            }
                            node.parentNode.removeChild(node);
                        }
                    }

                    // 4. Normalize text preserving ALL inline entity nodes (<span>, <mark>, dotted-underline <a>/<button>)
                    var raw = (clone.textContent || '').replace(/[\u00A0\s]+/g, ' ').trim();
                    raw = raw.replace(leadingBulletRegex, '').trim();
                    var mDom = raw.match(trailingDomainRegex);
                    if (mDom && mDom[0]) {
                        pushSource(mDom[0].trim());
                        raw = raw.replace(trailingDomainRegex, '').trim();
                    }
                    // Strip trailing standalone "+2" citation count if left behind
                    raw = raw.replace(/\s+\+\d+\s*$/, '').trim();
                    return raw;
                }

                // Walk ALL turns across the entire AI Mode answer container (including follow-ups inside Live Page!)
                var answerRoots = document.querySelectorAll(
                    '[data-subtree="aimc"], [data-subtree="mfc"], [data-attrid="SGE"], [data-scope-id="turn"], [data-container-id="main-col"], main, #rso'
                );
                var listNodes = [];
                var seenListNodes = [];
                if (answerRoots.length > 0) {
                    for (var r = 0; r < answerRoots.length; r++) {
                        collectAcrossShadows(answerRoots[r], 'ul li, ol li, [role="listitem"]', listNodes, seenListNodes);
                    }
                } else {
                    collectAcrossShadows(document, 'ul li, ol li, [role="listitem"]', listNodes, seenListNodes);
                }

                var seenItemTexts = {};
                var debugCount = listNodes.length;
                for (var i = 0; i < listNodes.length; i++) {
                    var li = listNodes[i];
                    if (isInsideExcludedContainer(li)) continue;
                    var rawLiText = (li.innerText || li.textContent || '').replace(/[\u00A0\s]+/g, ' ').trim();
                    if (referenceDbRegex.test(rawLiText)) {
                        harvestReferenceSources(rawLiText, li);
                        continue;
                    }
                    if (isShoppingOrMediaCard(li)) continue;
                    var heading = findSectionHeadingForListItem(li);
                    if (isSkippedHeading(heading)) continue;
                    var text = cleanCandidateText(li);
                    if (text.length < 3 || text.length > 600) continue;
                    if (isCssLine(text)) continue;
                    if (referenceDbRegex.test(text)) {
                        harvestReferenceSources(text, li);
                        continue;
                    }
                    if (isEcho(text) || shoppingCardRegex.test(text)) continue;
                    var normTextKey = text.toLowerCase();
                    var itemKey = (heading.toLowerCase() + '||' + normTextKey);
                    if (!seenItems[itemKey]) {
                        seenItems[itemKey] = true;
                        seenItemTexts[normTextKey] = true;
                        items.push({ text: text, sectionHeading: heading });
                    }
                    if (items.length >= 240) break;
                }

                // Multi-format pass 2: HTML <table> rows joined with " | "
                var tableRows = [];
                var seenTableRows = [];
                if (answerRoots.length > 0) {
                    for (var trRoot = 0; trRoot < answerRoots.length; trRoot++) {
                        collectAcrossShadows(answerRoots[trRoot], 'table tr', tableRows, seenTableRows);
                    }
                } else {
                    collectAcrossShadows(document, 'table tr', tableRows, seenTableRows);
                }
                for (var tIdx = 0; tIdx < tableRows.length && items.length < 260; tIdx++) {
                    var row = tableRows[tIdx];
                    if (isInsideExcludedContainer(row)) continue;
                    var cells = row.querySelectorAll('th, td');
                    if (!cells || cells.length === 0) continue;
                    var rowParts = [];
                    for (var cIdx = 0; cIdx < cells.length; cIdx++) {
                        var cellText = cleanCandidateText(cells[cIdx]);
                        if (cellText && !isEcho(cellText) && !isCssLine(cellText) && !shoppingCardRegex.test(cellText)) {
                            rowParts.push(cellText);
                        }
                    }
                    var rowJoined = rowParts.join(' | ').trim();
                    if (rowJoined.length >= 4 && rowJoined.length <= 600 && !isEcho(rowJoined) && phoneBrandHint.test(rowJoined)) {
                        var rowHeading = findSectionHeadingForListItem(row);
                        if (!isSkippedHeading(rowHeading)) {
                            var rowKey = rowHeading.toLowerCase() + '||' + rowJoined.toLowerCase();
                            if (!seenItems[rowKey] && !seenItemTexts[rowJoined.toLowerCase()]) {
                                seenItems[rowKey] = true;
                                seenItemTexts[rowJoined.toLowerCase()] = true;
                                items.push({ text: rowJoined, sectionHeading: rowHeading });
                            }
                        }
                    }
                }

                // Multi-format pass 3: <p> and leaf <div> blocks containing bullets, colon-prefix series,
                // or slash-separated multi-model runs (preserving inline dotted-underline entities!)
                var blockNodes = [];
                var seenBlockNodes = [];
                if (answerRoots.length > 0) {
                    for (var br = 0; br < answerRoots.length; br++) {
                        collectAcrossShadows(answerRoots[br], 'p, div', blockNodes, seenBlockNodes);
                    }
                } else {
                    collectAcrossShadows(document, 'p, div', blockNodes, seenBlockNodes);
                }
                for (var bIdx = 0; bIdx < blockNodes.length && items.length < 280; bIdx++) {
                    var blk = blockNodes[bIdx];
                    if (isInsideExcludedContainer(blk) || isShoppingOrMediaCard(blk)) continue;
                    // Skip container divs wrapping lists/tables/paragraphs to avoid duplicate mega-blocks
                    if (blk.querySelector && blk.querySelector('li, table, ul, ol, p')) continue;
                    var blkRaw = (blk.innerText || blk.textContent || '').replace(/[\u00A0\s]+/g, ' ').trim();
                    if (blkRaw.length < 4 || blkRaw.length > 600 || isEcho(blkRaw) || shoppingCardRegex.test(blkRaw)) continue;
                    var blkLower = blkRaw.toLowerCase();
                    if (blkLower.indexOf('let me know') !== -1 || blkLower.indexOf('ask anything') !== -1 || blkLower.indexOf('if you need') !== -1) continue;
                    var isBulletBlock = /^(?:[•\-*▪▸→·]|\d{1,2}[.)])\s+/.test(blkRaw);
                    var isColonSeriesBlock = /^[A-Za-z0-9 +,&()\/-]{2,68}:\s+\S+/.test(blkRaw) && phoneBrandHint.test(blkRaw);
                    var isSlashModelRun = blkRaw.indexOf('/') !== -1 && phoneBrandHint.test(blkRaw);
                    var isCommaModelRun = blkRaw.indexOf(',') !== -1 && phoneBrandHint.test(blkRaw) && !proseVerbRegex.test(blkRaw);
                    // Strictly exclude stray single-model divs/paragraphs (e.g. "other models from this brand" chips)
                    if (!isBulletBlock && !isColonSeriesBlock && !isSlashModelRun && !isCommaModelRun) continue;
                    var blkClean = cleanCandidateText(blk);
                    if (blkClean.length < 4 || blkClean.length > 600 || isEcho(blkClean) || isCssLine(blkClean) || referenceDbRegex.test(blkClean)) continue;
                    var blkHeading = findSectionHeadingForListItem(blk);
                    if (isSkippedHeading(blkHeading)) continue;
                    var bkKey = blkHeading.toLowerCase() + '||' + blkClean.toLowerCase();
                    if (!seenItems[bkKey] && !seenItemTexts[blkClean.toLowerCase()]) {
                        seenItems[bkKey] = true;
                        seenItemTexts[blkClean.toLowerCase()] = true;
                        items.push({ text: blkClean, sectionHeading: blkHeading });
                    }
                }

                // Read cleaned non-echo answer text across ALL turn containers (for part codes, follow-ups & noDataMessage)
                var allTextBlocks = [];
                if (answerRoots.length > 0) {
                    for (var tr = 0; tr < answerRoots.length; tr++) {
                        var rootText = answerRoots[tr].innerText || '';
                        if (rootText) allTextBlocks.push(rootText);
                    }
                }
                var mainText = allTextBlocks.length > 0 ? allTextBlocks.join('\n') : rawBody;
                var mainLines = mainText.split(/\r?\n/);
                var keptLines = [];
                var activeTextHeading = '';
                for (var l = 0; l < mainLines.length; l++) {
                    var ln = (mainLines[l] || '').replace(/[\u00A0\s]+/g, ' ').trim();
                    if (ln.length < 3 || isEcho(ln) || isCssLine(ln) || shoppingCardRegex.test(ln)) continue;
                    if (referenceDbRegex.test(ln)) {
                        harvestReferenceSources(ln, null);
                        continue;
                    }
                    if (isStrictSectionHeading(ln)) {
                        activeTextHeading = ln;
                    }
                    if (keptLines.length < 500) keptLines.push(ln);
                    if (/^(?:[•\-*▪▸→·]|\d{1,2}[.)])\s+/.test(ln) && !isSkippedHeading(activeTextHeading) && items.length < 260) {
                        var candidate = ln.replace(leadingBulletRegex, '').trim();
                        var md = candidate.match(trailingDomainRegex);
                        if (md && md[0]) {
                            pushSource(md[0].trim());
                            candidate = candidate.replace(trailingDomainRegex, '').trim();
                        }
                        candidate = candidate.replace(/\s+\+\d+\s*$/, '').trim();
                        var normCandKey = candidate.toLowerCase();
                        if (candidate.length >= 3 && candidate.length <= 600 && !isEcho(candidate) && !isCssLine(candidate) && !shoppingCardRegex.test(candidate) && !referenceDbRegex.test(candidate)) {
                            var ck = (activeTextHeading.toLowerCase() + '||' + normCandKey);
                            if (!seenItems[ck] && !seenItemTexts[normCandKey]) {
                                seenItems[ck] = true;
                                seenItemTexts[normCandKey] = true;
                                items.push({ text: candidate, sectionHeading: activeTextHeading });
                            }
                        }
                    }
                }

                var lowerMain = keptLines.join('\n').toLowerCase();
                var noDataMessage = false;
                for (var nd = 0; nd < noDataPhrases.length; nd++) {
                    if (lowerMain.indexOf(noDataPhrases[nd]) !== -1) {
                        noDataMessage = true;
                        break;
                    }
                }

                // Completion feedback toolbar detection
                var hasFeedbackBar = false;
                var actionNodes = [];
                var seenActionNodes = [];
                collectAcrossShadows(document, 'button, [role="button"], a[role="button"]', actionNodes, seenActionNodes);
                for (var f = 0; f < actionNodes.length; f++) {
                    var ctrl = actionNodes[f];
                    if (isInsideExcludedContainer(ctrl)) continue;
                    var label = ((ctrl.getAttribute('aria-label') || '') + ' ' + (ctrl.getAttribute('title') || '')).toLowerCase();
                    if (label.indexOf('good response') !== -1 ||
                        label.indexOf('bad response') !== -1 ||
                        label.indexOf('thumbs up') !== -1 ||
                        label.indexOf('thumbs down') !== -1 ||
                        label.indexOf('copy') !== -1 ||
                        label.indexOf('share') !== -1) {
                        hasFeedbackBar = true;
                        break;
                    }
                }

                var excerpt = keptLines.join('\n').slice(0, 16000);
                var bodySignature = items.length + ':' + excerpt.length + ':' + excerpt.slice(0, 64) + '|' + excerpt.slice(-64);
                return JSON.stringify({
                    items: items,
                    sources: sources,
                    hasFeedbackBar: hasFeedbackBar,
                    noDataMessage: noDataMessage,
                    bodySignature: bodySignature,
                    blocked: false,
                    blockReason: '',
                    debugCount: debugCount,
                    text: excerpt
                });
            } catch (e) {
                return JSON.stringify({
                    items: [],
                    sources: [],
                    hasFeedbackBar: false,
                    noDataMessage: false,
                    bodySignature: '',
                    blocked: false,
                    blockReason: '',
                    debugCount: 0,
                    text: ''
                });
            }
        })();
    """.trimIndent()

    /**
     * Decodes the double-encoded JSON string returned by `WebView.evaluateJavascript(...)`
     * safely using [JSONTokener] before parsing with [JSONObject].
     * Supports both structured `{ text, sectionHeading }` items and plain string items.
     */
    fun parseJsPayloadDetailed(evalResult: String?): AiModeExtractionPayload {
        if (evalResult.isNullOrBlank() || evalResult == "null" || evalResult == "undefined") {
            return AiModeExtractionPayload(status = "loading", text = "", bullets = emptyList(), isStreaming = true)
        }
        return try {
            val decoded = JSONTokener(evalResult.trim()).nextValue()
            val jsonString = when (decoded) {
                is String -> decoded
                is JSONObject -> decoded.toString()
                else -> return AiModeExtractionPayload(
                    status = "loading",
                    text = "",
                    bullets = emptyList(),
                    isStreaming = true
                )
            }
            val obj = JSONObject(jsonString)

            val blocked = obj.optBoolean("blocked", false)
            val blockReason = obj.optString("blockReason", "")
            val hasFeedbackBar = obj.optBoolean("hasFeedbackBar", false)
            val noDataMessage = obj.optBoolean("noDataMessage", false)
            val bodySignature = obj.optString("bodySignature", "")
            val debugCount = obj.optInt("debugCount", 0)
            val text = obj.optString("text", "")

            val itemsArr = obj.optJSONArray("items") ?: obj.optJSONArray("bullets")
            val items = mutableListOf<String>()
            val structuredItems = mutableListOf<ExtractedBulletItem>()
            if (itemsArr != null) {
                for (i in 0 until itemsArr.length()) {
                    val elem = itemsArr.opt(i)
                    when (elem) {
                        is JSONObject -> {
                            val itemText = elem.optString("text").trim()
                            val heading = elem.optString("sectionHeading").trim()
                            if (itemText.isNotEmpty()) {
                                items.add(itemText)
                                structuredItems.add(ExtractedBulletItem(text = itemText, sectionHeading = heading))
                            }
                        }
                        is String -> {
                            val itemText = elem.trim()
                            if (itemText.isNotEmpty()) {
                                items.add(itemText)
                                structuredItems.add(ExtractedBulletItem(text = itemText, sectionHeading = ""))
                            }
                        }
                    }
                }
            }

            val sourcesArr = obj.optJSONArray("sources")
            val sources = mutableListOf<String>()
            if (sourcesArr != null) {
                for (i in 0 until sourcesArr.length()) {
                    val src = sourcesArr.optString(i).trim()
                    if (src.isNotEmpty()) sources.add(src)
                }
            }

            val status = when {
                blocked && blockReason == "consent" -> "consent"
                blocked -> "captcha"
                items.isNotEmpty() || noDataMessage || hasFeedbackBar || text.length >= 40 -> "ready"
                else -> obj.optString("status", "loading")
            }

            AiModeExtractionPayload(
                status = status,
                text = text,
                bullets = items,
                sources = sources,
                hasFeedbackBar = hasFeedbackBar,
                noDataMessage = noDataMessage,
                bodySignature = bodySignature,
                blocked = blocked,
                blockReason = blockReason,
                debugCount = debugCount,
                isStreaming = !blocked && !hasFeedbackBar && items.isEmpty() && !noDataMessage,
                bulletItems = structuredItems
            )
        } catch (_: Exception) {
            AiModeExtractionPayload(status = "loading", text = "", bullets = emptyList(), isStreaming = true)
        }
    }

    fun parseJsPayload(evalResult: String?): Pair<String, String> {
        val payload = parseJsPayloadDetailed(evalResult)
        return payload.status to payload.text
    }

    fun extractComboResultFromText(
        rawText: String,
        queryModel: String,
        partType: ComboPartType,
        sourceUrl: String,
        bullets: List<String> = emptyList(),
        timestampMs: Long = System.currentTimeMillis()
    ): DisplayComboResult = DisplayComboParser.extractComboResult(
        rawText = rawText,
        queryModel = queryModel,
        partType = partType,
        sourceUrl = sourceUrl,
        bullets = bullets,
        timestampMs = timestampMs
    )

    fun formatRelativeTime(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        val diffSec = ((nowMs - timestampMs).coerceAtLeast(0L)) / 1000L
        return when {
            diffSec < 60L -> "Just now"
            diffSec < 3600L -> "${diffSec / 60L}m ago"
            diffSec < 86_400L -> "${diffSec / 3600L}h ago"
            diffSec < 86_400L * 30L -> "${diffSec / 86_400L}d ago"
            else -> "${diffSec / (86_400L * 30L)}mo ago"
        }
    }

    fun formatHistoryTimestamp(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        val diffSec = ((nowMs - timestampMs).coerceAtLeast(0L)) / 1000L
        if (diffSec < 60L) return "Just now"
        if (diffSec < 3600L) return "${diffSec / 60L}m ago"

        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val tsCal = Calendar.getInstance().apply { timeInMillis = timestampMs }
        val sameYear = nowCal.get(Calendar.YEAR) == tsCal.get(Calendar.YEAR)
        val sameDay = sameYear && nowCal.get(Calendar.DAY_OF_YEAR) == tsCal.get(Calendar.DAY_OF_YEAR)
        if (sameDay) return "Today"

        val yesterdayCal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            add(Calendar.DAY_OF_YEAR, -1)
        }
        val isYesterday = yesterdayCal.get(Calendar.YEAR) == tsCal.get(Calendar.YEAR) &&
            yesterdayCal.get(Calendar.DAY_OF_YEAR) == tsCal.get(Calendar.DAY_OF_YEAR)
        if (isYesterday) return "Yesterday"

        return when {
            diffSec < 86_400L * 30L -> "${(diffSec / 86_400L).coerceAtLeast(2L)}d ago"
            else -> "${diffSec / (86_400L * 30L)}mo ago"
        }
    }

    private fun serializeCompatibleModels(models: List<CompatibleComboModel>): String {
        val arr = JSONArray()
        models.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("name", item.name)
                    put("confidence", item.confidence.name)
                    put("note", item.note)
                    if (!item.marketTag.isNullOrBlank()) put("marketTag", item.marketTag)
                    if (!item.fitTag.isNullOrBlank()) put("fitTag", item.fitTag)
                    if (!item.variantNote.isNullOrBlank()) put("variantNote", item.variantNote)
                    if (!item.tierTag.isNullOrBlank()) put("tierTag", item.tierTag)
                    if (item.hitCount > 1) put("hitCount", item.hitCount)
                    if (item.canonicalBrand.isNotBlank()) put("canonicalBrand", item.canonicalBrand)
                    if (item.crossBrandRelation != CrossBrandRelation.SAME_BRAND) {
                        put("crossBrandRelation", item.crossBrandRelation.name)
                    }
                }
            )
        }
        return arr.toString()
    }

    fun resultToEntity(result: DisplayComboResult): DisplayComboEntity {
        val codesArr = JSONArray().apply {
            result.partCodes.forEach { put(it) }
        }
        return DisplayComboEntity(
            cacheKey = buildCacheKey(result.modelKey, result.partType),
            modelKey = result.modelKey,
            displayModel = result.displayModel,
            partType = result.partType.id,
            panelSummary = result.panelSummary,
            compatibleModelsJson = serializeCompatibleModels(result.compatibleModels),
            notes = result.notes,
            rawExcerpt = result.rawExcerpt,
            sourceUrl = result.sourceUrl,
            updatedAtMs = result.updatedAtMs,
            partCodesJson = codesArr.toString(),
            sweepMode = result.sweepMode.id,
            promptsCompleted = result.promptsCompleted.coerceAtLeast(1),
            promptsTotal = result.promptsTotal.coerceAtLeast(1)
        )
    }

    /**
     * Serializes a [DisplayComboResult] using the exact Spare Parts Finder cache key:
     * `"${result.sparePart.name}::${normalizedQuery}"`.
     */
    fun resultToPartEntity(result: DisplayComboResult): DisplayComboEntity {
        val cleanCodes = result.partCodes
            .map { it.trim() }
            .filter { code ->
                code.isNotEmpty() &&
                    !DisplayComboParser.isIpRating(code) &&
                    (!result.sparePart.isCover || DisplayComboParser.isRealHardwareOrModelSku(code))
            }
            .distinctBy { it.uppercase(Locale.US) }
        val cleanNotes = result.notes.lineSequence()
            .map { it.trim() }
            .filter { DisplayComboParser.isGenuineTechnicianNote(it, isCoverPart = result.sparePart.isCover) }
            .distinct()
            .take(2)
            .joinToString("\n")
        val codesArr = JSONArray().apply {
            cleanCodes.forEach { put(it) }
        }
        return DisplayComboEntity(
            cacheKey = buildPartCacheKey(result.modelKey, result.sparePart),
            modelKey = result.modelKey,
            displayModel = result.displayModel,
            partType = result.sparePart.name,
            panelSummary = result.panelSummary,
            compatibleModelsJson = serializeCompatibleModels(result.compatibleModels),
            notes = cleanNotes,
            rawExcerpt = result.rawExcerpt,
            sourceUrl = result.sourceUrl,
            updatedAtMs = result.updatedAtMs,
            partCodesJson = codesArr.toString(),
            sweepMode = result.sweepMode.id,
            promptsCompleted = result.promptsCompleted.coerceAtLeast(1),
            promptsTotal = result.promptsTotal.coerceAtLeast(1)
        )
    }

    fun entityToResult(entity: DisplayComboEntity, fromCache: Boolean): DisplayComboResult {
        val models = mutableListOf<CompatibleComboModel>()
        try {
            val arr = JSONArray(entity.compatibleModelsJson)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name").trim()
                if (name.isEmpty() || !DisplayComboParser.isValidDeviceModelName(name)) continue
                val confName = o.optString("confidence")
                val conf = ComboConfidence.entries.firstOrNull { it.name == confName } ?: ComboConfidence.VERIFY_FLEX
                val marketTag = o.optString("marketTag").trim().takeIf { it.isNotEmpty() }
                val fitTag = o.optString("fitTag").trim().takeIf { it.isNotEmpty() }
                val variantNote = o.optString("variantNote").trim().takeIf { it.isNotEmpty() }
                val tierTag = o.optString("tierTag").trim().takeIf { it.isNotEmpty() }
                val hitCount = o.optInt("hitCount", 1).coerceAtLeast(1)
                val storedBrand = o.optString("canonicalBrand").trim()
                val resolvedBrand = storedBrand.ifBlank { DisplayComboParser.canonicalBrandKey(name) }
                val storedRel = CrossBrandRelation.fromStored(o.optString("crossBrandRelation"))
                val resolvedRel = storedRel ?: DisplayComboParser.resolveCrossBrandRelation(entity.displayModel, name)
                models.add(
                    CompatibleComboModel(
                        name = name,
                        confidence = conf,
                        note = o.optString("note"),
                        marketTag = marketTag,
                        fitTag = fitTag,
                        variantNote = variantNote,
                        tierTag = tierTag,
                        hitCount = hitCount,
                        canonicalBrand = resolvedBrand,
                        crossBrandRelation = resolvedRel
                    )
                )
            }
        } catch (_: Exception) {
        }
        val sparePart = SparePartType.fromStoredKey(entity.partType)
        val codes = mutableListOf<String>()
        try {
            val cArr = JSONArray(entity.partCodesJson)
            for (i in 0 until cArr.length()) {
                val code = cArr.optString(i).trim()
                if (code.isNotEmpty() &&
                    !DisplayComboParser.isIpRating(code) &&
                    (!sparePart.isCover || DisplayComboParser.isRealHardwareOrModelSku(code))
                ) {
                    codes.add(code)
                }
            }
        } catch (_: Exception) {
        }
        val cleanNotes = entity.notes.lineSequence()
            .map { it.trim() }
            .filter { DisplayComboParser.isGenuineTechnicianNote(it, isCoverPart = sparePart.isCover) }
            .distinct()
            .take(2)
            .joinToString("\n")
        return DisplayComboResult(
            modelKey = entity.modelKey,
            displayModel = entity.displayModel,
            partType = ComboPartType.fromId(entity.partType),
            panelSummary = entity.panelSummary,
            compatibleModels = models,
            partCodes = codes.distinctBy { it.uppercase(Locale.US) },
            notes = cleanNotes,
            rawExcerpt = entity.rawExcerpt,
            sourceUrl = entity.sourceUrl,
            updatedAtMs = entity.updatedAtMs,
            fromCache = fromCache,
            sparePart = sparePart,
            sweepMode = SweepMode.fromId(entity.sweepMode),
            promptsCompleted = entity.promptsCompleted.coerceAtLeast(1),
            promptsTotal = entity.promptsTotal.coerceAtLeast(1)
        )
    }

    /**
     * Produces crisp, never-truncated pill labels for all 1..10 steps in the live sweep row
     * and appends `+N` (discovery) or `· N` (cross-check confirmed) counts on completed steps.
     */
    fun formatCompactStepPillLabel(
        spec: SweepRoundSpec?,
        index: Int,
        status: SweepRoundStatus,
        gainedCount: Int = 0
    ): String {
        val stepNum = index + 1
        val baseLabel = when {
            spec == null -> "Step $stepNum"
            spec.isVerification && spec.verificationPass >= 2 -> "CC 2/2"
            spec.isVerification -> "CC 1/2"
            spec.isCodePivot -> spec.pivotCode?.trim()?.uppercase(Locale.US)?.take(6)?.ifBlank { "OEM" } ?: "OEM"
            spec.label.equals("Matching List", ignoreCase = true) -> "$stepNum Match"
            spec.label.equals("Clean List", ignoreCase = true) -> "$stepNum List"
            spec.label.equals("Same Size", ignoreCase = true) -> "$stepNum Size"
            spec.label.equals("Cross-Brand", ignoreCase = true) -> "$stepNum Brand"
            spec.label.equals("Universal Twins", ignoreCase = true) -> "$stepNum Twins"
            spec.label.equals("OEM Part Codes", ignoreCase = true) -> "$stepNum OEM"
            spec.label.equals("Body Fit", ignoreCase = true) -> "$stepNum Body"
            spec.label.equals("Exact Spec Match", ignoreCase = true) -> "$stepNum Spec"
            spec.label.equals("Online Fits-Also", ignoreCase = true) -> "$stepNum Store"
            else -> "$stepNum ${spec.label.substringBefore(' ').trimEnd('-').take(5)}"
        }
        if (status == SweepRoundStatus.DONE_WITH_MODELS && gainedCount > 0) {
            return if (spec?.isVerification == true) {
                "$baseLabel · $gainedCount"
            } else {
                "$baseLabel +$gainedCount"
            }
        }
        return baseLabel
    }

    /**
     * Computes monotonic 0f..1f progress across the dynamic 8..10 step sweep so appending dynamic
     * Code-Pivot or Cross-Check rounds never causes the linear bar to jump backwards.
     */
    fun computeSmoothSweepProgress(
        completedRounds: Int,
        totalRounds: Int,
        activeLaneProgress: Int,
        previousProgress: Float
    ): Float {
        val safeTotal = totalRounds.coerceAtLeast(1)
        val clampedCompleted = completedRounds.coerceIn(0, safeTotal)
        val inFlightFraction = if (clampedCompleted < safeTotal) {
            (activeLaneProgress.coerceIn(8, 96) / 100f) * 0.72f
        } else {
            0f
        }
        val raw = ((clampedCompleted.toFloat() + inFlightFraction) / safeTotal.toFloat()).coerceIn(0.06f, 1f)
        return maxOf(previousProgress.coerceIn(0f, 1f), raw)
    }
}

/**
 * Reusable 2-`WebView` staggered parallel pool for **Glass Finder • Spare Parts**.
 *
 * - Shares one `CookieManager` session across both lanes.
 * - Pre-warmed lazily on the first idle frame inside `DisplayComboScreen` (never on cold app start).
 * - Blocks heavy images, fonts, media, and analytics requests via `shouldInterceptRequest`
 *   whenever a lane is hidden (keeping CSS intact for `getComputedStyle` layout checks).
 * - Drops cleanly to 1 lane on any CAPTCHA/consent challenge while preserving extracted results.
 * - Releases idle lanes on memory trim and stops loading immediately on cancel/leave.
 */
object AiModeWebViewPool {

    private const val CAPTCHA_COOLDOWN_MS = 30L * 60L * 1000L

    private val mainHandler = Handler(Looper.getMainLooper())
    private val lanes = arrayOfNulls<WebView>(2)
    private val interactiveFlags = booleanArrayOf(false, false)
    private val progressCallbacks = arrayOf<(Int) -> Unit>({}, {})
    private val pageStartedCallbacks = arrayOf<(String) -> Unit>({}, {})
    private val pageFinishedCallbacks = arrayOf<(String) -> Unit>({}, {})

    @Volatile
    private var rootHostContainer: FrameLayout? = null

    @Volatile
    private var isDestroyed: Boolean = false

    @Volatile
    private var maxActiveLanes: Int = 1

    @Volatile
    private var lastCaptchaTriggeredAtMs: Long = 0L

    @Volatile
    private var activeOwnerTag: String? = null

    private var activeOwnerCancelCallback: (() -> Unit)? = null
    private var renderCrashCallback: ((Int) -> Unit)? = null

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runCatching(block)
        } else {
            mainHandler.post { runCatching(block) }
        }
    }

    fun setRenderCrashListener(listener: ((Int) -> Unit)?) {
        renderCrashCallback = listener
    }

    /**
     * Binds the single permanent full-viewport hidden container (`fillMaxSize`, `alpha = 0f`,
     * touch pass-through enabled) owned by `MainActivity`. Keeping pooled `WebView`s at real
     * phone viewport dimensions avoids zoomed/clipped reCAPTCHA layouts and bot-like `1×1` sizing.
     */
    fun bindRootHost(container: FrameLayout?) {
        rootHostContainer = container
        if (container != null) {
            isDestroyed = false
            runOnMain {
                for (i in 0..1) {
                    val wv = lanes[i] ?: continue
                    if (!interactiveFlags[i]) {
                        attachToRootHostLocked(wv)
                    }
                }
            }
        }
    }

    fun unbindRootHost(container: FrameLayout?) {
        if (container != null && rootHostContainer === container) {
            rootHostContainer = null
        }
    }

    private fun attachToRootHostLocked(view: WebView) {
        val host = rootHostContainer ?: return
        runCatching {
            if (view.parent === host) return
            (view.parent as? ViewGroup)?.removeView(view)
            view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            host.addView(
                view,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }
    }

    fun flushCookies() {
        runCatching { CookieManager.getInstance().flush() }
    }

    fun markCaptchaTriggered() {
        lastCaptchaTriggeredAtMs = System.currentTimeMillis()
        maxActiveLanes = 1
    }

    fun markCaptchaSolved() {
        flushCookies()
        maxActiveLanes = 1
    }

    fun hasRecentCaptchaCooldown(nowMs: Long = System.currentTimeMillis()): Boolean {
        val last = lastCaptchaTriggeredAtMs
        return last > 0L && (nowMs - last) in 0L..CAPTCHA_COOLDOWN_MS
    }

    /**
     * Moves a lane back to the permanent hidden root host after a modal sheet closes.
     */
    fun returnLaneToRootHost(laneIndex: Int) {
        val idx = laneIndex.coerceIn(0, 1)
        flushCookies()
        setLaneInteractive(idx, false)
        runOnMain {
            val wv = lanes[idx] ?: return@runOnMain
            attachToRootHostLocked(wv)
        }
    }

    /**
     * Ensures only one tab (`SPARE_PARTS` or `COVERS`) drives the shared `WebView` pool
     * at a time. If a sweep is running in the other tab, cancels it cleanly before reuse.
     */
    fun claimSweep(ownerTag: String, onCancelled: () -> Unit) {
        val previousTag = activeOwnerTag
        val previousCancel = activeOwnerCancelCallback
        if (previousTag != null && previousTag != ownerTag) {
            activeOwnerTag = null
            activeOwnerCancelCallback = null
            stopAll()
            runCatching { previousCancel?.invoke() }
        }
        activeOwnerTag = ownerTag
        activeOwnerCancelCallback = onCancelled
    }

    fun releaseSweep(ownerTag: String) {
        if (activeOwnerTag == ownerTag) {
            activeOwnerTag = null
            activeOwnerCancelCallback = null
        }
    }

    fun isOwnedBy(ownerTag: String): Boolean = activeOwnerTag == ownerTag

    // Gentle single-lane default dramatically cuts Google AI Mode CAPTCHA triggers.
    fun currentMaxLanes(): Int = maxActiveLanes.coerceIn(1, 2)

    fun resetConcurrency() {
        maxActiveLanes = 1
    }

    fun dropToSingleLane() {
        maxActiveLanes = 1
    }

    fun isLaneInteractive(laneIndex: Int): Boolean =
        laneIndex in interactiveFlags.indices && interactiveFlags[laneIndex]

    fun updateLaneCallbacks(
        laneIndex: Int,
        onProgressChanged: (Int) -> Unit = {},
        onPageStarted: (String) -> Unit = {},
        onPageFinished: (String) -> Unit = {}
    ) {
        if (laneIndex !in 0..1) return
        progressCallbacks[laneIndex] = onProgressChanged
        pageStartedCallbacks[laneIndex] = onPageStarted
        pageFinishedCallbacks[laneIndex] = onPageFinished
    }

    fun setLaneInteractive(laneIndex: Int, interactive: Boolean) {
        if (laneIndex !in 0..1) return
        interactiveFlags[laneIndex] = interactive
        runOnMain {
            val wv = lanes[laneIndex] ?: return@runOnMain
            runCatching {
                CookieManager.getInstance().apply {
                    setAcceptCookie(true)
                    setAcceptThirdPartyCookies(wv, true)
                }
                wv.settings.apply {
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    textZoom = 100
                    setSupportZoom(true)
                    builtInZoomControls = true
                    displayZoomControls = false
                    loadsImagesAutomatically = true
                    blockNetworkImage = false
                }
                if (interactive) {
                    wv.setInitialScale(0)
                }
                wv.importantForAccessibility = if (interactive) {
                    View.IMPORTANT_FOR_ACCESSIBILITY_YES
                } else {
                    View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                }
            }
        }
    }

    fun isPoolDestroyed(): Boolean = isDestroyed

    fun getLane(laneIndex: Int): WebView? = if (isDestroyed) null else lanes.getOrNull(laneIndex)

    fun getLaneUrlSafe(laneIndex: Int): String? {
        if (isDestroyed || Looper.myLooper() != Looper.getMainLooper()) return null
        return runCatching { lanes.getOrNull(laneIndex)?.url }.getOrNull()
    }

    /**
     * Safely attaches a lane to an external container (e.g. the full-width CAPTCHA verification
     * dialog), always detaching it from any previous parent first.
     */
    fun attachLaneSafely(context: Context, laneIndex: Int, targetParent: ViewGroup): WebView? {
        if (isDestroyed || Looper.myLooper() != Looper.getMainLooper()) return null
        val wv = acquireOrCreate(context, laneIndex) ?: return null
        runCatching {
            if (wv.parent !== targetParent) {
                (wv.parent as? ViewGroup)?.removeView(wv)
                targetParent.addView(
                    wv,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
            }
            wv.setInitialScale(0)
            wv.requestLayout()
        }
        return wv
    }

    /**
     * Silently pre-warms the primary pooled `WebView` + `CookieManager` (`about:blank`)
     * on the first idle frame inside Spare Parts/Covers so search skips cold Chromium init.
     */
    fun preWarm(context: Context) {
        val appCtx = context.applicationContext
        runOnMain {
            if (isDestroyed && rootHostContainer == null) return@runOnMain
            runCatching { CookieManager.getInstance().setAcceptCookie(true) }
            acquireOrCreate(appCtx, 0)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun acquireOrCreate(context: Context, laneIndex: Int): WebView? {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            return if (isDestroyed) null else lanes.getOrNull(laneIndex.coerceIn(0, 1))
        }
        if (isDestroyed) return null
        val idx = laneIndex.coerceIn(0, 1)
        lanes[idx]?.let { existing ->
            if (!interactiveFlags[idx]) {
                attachToRootHostLocked(existing)
            }
            return existing
        }

        val created = runCatching {
            TouchGatedAiModeWebView(context.applicationContext) {
                isLaneInteractive(idx)
            }.apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    @Suppress("DEPRECATION")
                    databaseEnabled = true
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    textZoom = 100
                    setSupportZoom(true)
                    builtInZoomControls = true
                    displayZoomControls = false
                    allowFileAccess = false
                    allowContentAccess = false
                    javaScriptCanOpenWindowsAutomatically = false
                    setSupportMultipleWindows(false)
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    // Keep CSS, fonts, and images intact during normal sweeps & verification
                    // (only heavy video + analytics are filtered via isBlockedAssetUrl).
                    loadsImagesAutomatically = true
                    blockNetworkImage = false
                    mediaPlaybackRequiresUserGesture = true
                    cacheMode = WebSettings.LOAD_DEFAULT
                    // Keep genuine default Android System WebView User-Agent (no spoofed UA strings).
                }
                setInitialScale(0)
                val createdWebView = this
                runCatching {
                    CookieManager.getInstance().apply {
                        setAcceptCookie(true)
                        setAcceptThirdPartyCookies(createdWebView, true)
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        runCatching { progressCallbacks[idx](newProgress) }
                    }
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        return !DisplayComboEngine.isAllowedAutoNavigationUrl(request?.url?.toString())
                    }

                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        if (!isLaneInteractive(idx) && DisplayComboEngine.isBlockedAssetUrl(request?.url?.toString())) {
                            return WebResourceResponse(
                                "text/plain",
                                "utf-8",
                                ByteArrayInputStream(ByteArray(0))
                            )
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                        if (url != null) runCatching { pageStartedCallbacks[idx](url) }
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (url != null) runCatching { pageFinishedCallbacks[idx](url) }
                    }

                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: RenderProcessGoneDetail?
                    ): Boolean {
                        // Recover gracefully without crashing the host app process
                        runOnMain {
                            runCatching {
                                (view?.parent as? ViewGroup)?.removeView(view)
                            }
                            if (lanes[idx] === view) {
                                lanes[idx] = null
                                interactiveFlags[idx] = false
                            }
                            runCatching { view?.destroy() }
                            runCatching { renderCrashCallback?.invoke(idx) }
                        }
                        return true
                    }
                }
            }
        }.getOrNull() ?: return null

        lanes[idx] = created
        if (!interactiveFlags[idx]) {
            attachToRootHostLocked(created)
        }
        return created
    }

    fun detachFromParent(view: WebView?) {
        if (view == null) return
        runOnMain {
            runCatching {
                (view.parent as? ViewGroup)?.removeView(view)
            }
        }
    }

    /**
     * Immediately halts pooled lanes and clears active DOM content on Cancel or leaving Spare Parts.
     */
    fun stopAll() {
        for (i in 0..1) {
            interactiveFlags[i] = false
        }
        runOnMain {
            for (i in 0..1) {
                val wv = lanes[i] ?: continue
                runCatching {
                    wv.stopLoading()
                    wv.settings.loadsImagesAutomatically = true
                    wv.settings.blockNetworkImage = false
                    wv.loadUrl("about:blank")
                    attachToRootHostLocked(wv)
                }
            }
        }
    }

    /**
     * Releases pooled WebView memory when the app enters background under memory pressure.
     */
    fun releaseOnTrimMemory(aggressive: Boolean = false) {
        runOnMain {
            val startIdx = if (aggressive) 0 else 1
            for (i in startIdx..1) {
                if (interactiveFlags[i]) continue
                destroyLaneLocked(i)
            }
        }
    }

    fun destroyAll() {
        isDestroyed = true
        runOnMain {
            for (i in 0..1) {
                destroyLaneLocked(i)
            }
        }
    }

    private fun destroyLaneLocked(index: Int) {
        val wv = lanes[index] ?: return
        lanes[index] = null
        interactiveFlags[index] = false
        runCatching {
            wv.stopLoading()
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.loadUrl("about:blank")
            wv.clearHistory()
            wv.removeAllViews()
            wv.destroy()
        }
    }
}

/**
 * Hidden `FrameLayout` that never intercepts or consumes touch events so the Compose UI
 * layered above receives 100% of gestures cleanly while pooled `WebView`s lay out at full
 * phone viewport size behind it.
 */
private class PassThroughHostFrameLayout(context: Context) : FrameLayout(context) {
    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean = false
    override fun onInterceptTouchEvent(ev: MotionEvent?): Boolean = false
    override fun onTouchEvent(event: MotionEvent?): Boolean = false
}

/**
 * Single permanent full-viewport hidden host (`fillMaxSize`, `alpha = 0f`, zero touch
 * interception) mounted once at the root `MainActivity` shell (outside `AnimatedContent`).
 * Keeps pooled `WebView` instances laid out at real phone dimensions across tab switches.
 */
@Composable
fun AiModeWebViewHost() {
    val hostFrameRef = remember { arrayOfNulls<FrameLayout>(1) }
    Box(modifier = Modifier.fillMaxSize().alpha(0f)) {
        AndroidView(
            factory = { ctx ->
                PassThroughHostFrameLayout(ctx).apply {
                    isClickable = false
                    isFocusable = false
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                }.also { frame ->
                    hostFrameRef[0] = frame
                    AiModeWebViewPool.bindRootHost(frame)
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
    DisposableEffect(Unit) {
        onDispose {
            AiModeWebViewPool.unbindRootHost(hostFrameRef[0])
            hostFrameRef[0] = null
        }
    }
}

