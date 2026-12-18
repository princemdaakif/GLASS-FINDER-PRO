package com.glassfinderpro.aakif

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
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
    DIRECT_FIT("Direct Fit"),
    SAME_FRAME("Same Frame"),
    VERIFY_FLEX("Verify Flex")
}

@Immutable
data class CompatibleComboModel(
    val name: String,
    val confidence: ComboConfidence = ComboConfidence.VERIFY_FLEX,
    val note: String = ""
)

@Immutable
data class DisplayComboResult(
    val modelKey: String,
    val displayModel: String,
    val partType: ComboPartType,
    val panelSummary: String = "",
    val compatibleModels: List<CompatibleComboModel> = emptyList(),
    val notes: String = "",
    val rawExcerpt: String = "",
    val sourceUrl: String = "",
    val updatedAtMs: Long = System.currentTimeMillis(),
    val fromCache: Boolean = false,
    val sparePart: SparePartType = partType.toSparePartType()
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
    val blocked: Boolean = false,
    val blockReason: String = "",
    val debugCount: Int = 0,
    val isStreaming: Boolean = false
)

/**
 * Builds the dynamic part-aware Google Search AI Mode (`udm=50`) URL, runs a hardened
 * read-only DOM extraction script (zero `@JavascriptInterface` bridges, per-node echo filter,
 * inline citation stripping, feedback-bar completion detection), and handles Room entity
 * serialization using `"${partType.name}::${normalizedQuery}"` cache keys.
 */
object DisplayComboEngine {

    private val MULTI_SPACE = Regex("\\s+")

    const val POLL_INTERVAL_MS = 600L
    const val HARD_TIMEOUT_MS = 25_000L

    fun normalizeModelKey(raw: String): String = DisplayComboParser.normalizeModelKey(raw)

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
     * Exact dynamic part-aware prompt sent to Google Search AI Mode (`udm=50`).
     */
    fun buildPartPrompt(rawModel: String, partType: SparePartType): String {
        val model = rawModel.trim().replace(MULTI_SPACE, " ").uppercase(Locale.US)
        return "Act as a mobile spare-parts compatibility expert for Indian repair technicians. When I send a phone model name, list ONLY the cross-compatible matching models for its ${partType.promptPhrase} (including shared models across Vivo, iQOO, Oppo, Realme, OnePlus, Redmi, Poco, Infinix, Tecno, itel, Samsung, Motorola, etc.). Output ONLY a clean bulleted list of the matching phone models with zero introductory text, zero explanations, and zero extra messages.\nModel: $model"
    }

    fun buildPrompt(rawModel: String, partType: ComboPartType = ComboPartType.DISPLAY_COMBO): String =
        buildPartPrompt(rawModel, partType.toSparePartType())

    /**
     * Safely URL-encodes the dynamic prompt into Google Search AI Mode (`udm=50`).
     */
    fun buildPartAiModeUrl(rawModel: String, partType: SparePartType): String {
        val fullPrompt = buildPartPrompt(rawModel, partType)
        val encoded = URLEncoder.encode(fullPrompt, "UTF-8")
        return "https://www.google.com/search?q=$encoded&udm=50&hl=en&gl=in"
    }

    fun buildAiModeUrl(rawModel: String, partType: ComboPartType = ComboPartType.DISPLAY_COMBO): String =
        buildPartAiModeUrl(rawModel, partType.toSparePartType())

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
            host.endsWith(".gstatic.com") ||
            host.endsWith(".googleapis.com")
    }

    /**
     * Read-only DOM extraction JS (zero `@JavascriptInterface` bridges):
     * - Detects genuine CAPTCHA/sorry/consent blocks ONLY (never pauses on normal "Sign in" button).
     * - Recursively scans `ul li, ol li, [role="listitem"]` including open `shadowRoot` trees.
     * - Skips chrome containers (`header`, `nav`, `footer`, `form`, search/navigation/banner roles, inputs).
     * - Clones each candidate `<li>`, removes citation badge links/superscripts/source buttons while
     *   preserving dotted-underline inline model spans/links, and harvests domains into `sources[]`.
     * - Applies per-node prompt echo filtering (never rejects the whole page for an echoed prompt bubble).
     * - Falls back to main-content bulleted plain lines (`•`, `-`, `*`) if no DOM list items exist.
     * - Detects AI Mode completion feedback toolbar (`good response`, `bad response`, `thumbs up`,
     *   `thumbs down`, `copy`, `share`) so Kotlin stops polling immediately when rendering finishes.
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
                        blocked: true,
                        blockReason: blockReason,
                        debugCount: 0,
                        text: ''
                    });
                }

                var echoMarkers = [
                    'act as a mobile spare-parts',
                    'indian repair technicians',
                    'output only',
                    'zero introductory',
                    'ai mode reply for',
                    'ask anything',
                    'all mode',
                    'when i send a phone model',
                    'zero explanations',
                    'zero extra messages',
                    'infinix, tecno, itel',
                    'same capacity, dimensions',
                    'charging connector sub-board',
                    'middle frame / housing',
                    'ringer module / loudspeaker',
                    'ear speaker / earpiece',
                    'back panel / rear battery',
                    'rear camera lens glass',
                    'power on-off & volume'
                ];

                function isEcho(s) {
                    var l = (s || '').toLowerCase();
                    for (var k = 0; k < echoMarkers.length; k++) {
                        if (l.indexOf(echoMarkers[k]) !== -1) return true;
                    }
                    return false;
                }

                var domainRegex = /^(?:https?:\/\/)?(?:www\.)?[a-z0-9-]+(?:\.[a-z0-9-]+)*(?:\.(?:in|com|net|org|co\.in|io|tech|info|me|app))(?:\/\S*)?$/i;
                var trailingDomainRegex = /\s+[a-z0-9.-]+\.(?:in|com|net|org|co\.in)\s*$/i;
                var leadingBulletRegex = /^[•\-*▪▸→·]\s*/;
                var phoneBrandHint = /\b(oppo|vivo|realme|redmi|xiaomi|poco|samsung|galaxy|oneplus|iqoo|motorola|moto|infinix|tecno|itel|honor|huawei|nokia|nothing|cmf|lava|pixel|asus|zte|nubia|lenovo|sony|meizu)\b/i;

                function isInsideChrome(el) {
                    var cur = el;
                    while (cur) {
                        if (cur.nodeType === 1) {
                            var tag = (cur.tagName || '').toLowerCase();
                            if (tag === 'header' || tag === 'nav' || tag === 'footer' ||
                                tag === 'form' || tag === 'input' || tag === 'textarea') {
                                return true;
                            }
                            var role = (cur.getAttribute('role') || '').toLowerCase();
                            if (role === 'search' || role === 'navigation' || role === 'banner') {
                                return true;
                            }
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
                    var clean = (raw || '').replace(/\s+/g, ' ').trim();
                    if (!clean || clean.length < 4 || clean.length > 80) return;
                    var key = clean.toLowerCase();
                    if (!seenSources[key] && sources.length < 30) {
                        seenSources[key] = true;
                        sources.push(clean);
                    }
                }

                function isDomainLikeText(text) {
                    var t = (text || '').replace(/\s+/g, ' ').trim();
                    if (!t) return false;
                    if (phoneBrandHint.test(t) && t.indexOf('.') === -1) return false;
                    return domainRegex.test(t) || (/\.(?:in|com|net|org|co\.in)\b/i.test(t) && !/\s/.test(t));
                }

                function cleanCandidateText(li) {
                    var clone = li.cloneNode(true);

                    // Remove superscripts and explicit source/learn-more chrome
                    var noiseEls = clone.querySelectorAll('sup, [aria-label*="source" i], [aria-label*="Learn more" i]');
                    for (var n = noiseEls.length - 1; n >= 0; n--) {
                        var ne = noiseEls[n];
                        var neText = (ne.textContent || '').trim();
                        if (isDomainLikeText(neText)) pushSource(neText);
                        if (ne.parentNode) ne.parentNode.removeChild(ne);
                    }

                    // Remove trailing citation badge links while preserving dotted-underline inline model spans/links
                    var links = clone.querySelectorAll('a[href^="http"]');
                    for (var a = links.length - 1; a >= 0; a--) {
                        var anchor = links[a];
                        var aText = (anchor.textContent || '').replace(/\s+/g, ' ').trim();
                        var aLabel = (anchor.getAttribute('aria-label') || '').toLowerCase();
                        var looksLikeCitation = isDomainLikeText(aText) ||
                            aLabel.indexOf('source') !== -1 ||
                            aLabel.indexOf('learn more') !== -1 ||
                            (aText.length <= 2 && !phoneBrandHint.test(aText));
                        if (looksLikeCitation) {
                            if (isDomainLikeText(aText)) {
                                pushSource(aText);
                            } else {
                                try {
                                    var parsedUrl = new URL(anchor.getAttribute('href') || '');
                                    if (parsedUrl.hostname) pushSource(parsedUrl.hostname.replace(/^www\./i, ''));
                                } catch (_u) {}
                            }
                            if (anchor.parentNode) anchor.parentNode.removeChild(anchor);
                        }
                    }

                    // Remove source/icon buttons nested inside list items
                    var btns = clone.querySelectorAll('button');
                    for (var b = btns.length - 1; b >= 0; b--) {
                        var btn = btns[b];
                        var bText = (btn.textContent || '').replace(/\s+/g, ' ').trim();
                        var bLabel = (btn.getAttribute('aria-label') || '').toLowerCase();
                        if (!bText || bText.length <= 2 || isDomainLikeText(bText) ||
                            bLabel.indexOf('source') !== -1 || bLabel.indexOf('learn more') !== -1 ||
                            bLabel.indexOf('view') !== -1 || bLabel.indexOf('related') !== -1) {
                            if (isDomainLikeText(bText)) pushSource(bText);
                            if (btn.parentNode) btn.parentNode.removeChild(btn);
                        }
                    }

                    // Read text carefully without mashing adjacent block elements together
                    var raw = (clone.textContent || '').replace(/[\u00A0\s]+/g, ' ').trim();
                    raw = raw.replace(leadingBulletRegex, '').trim();
                    var mDom = raw.match(trailingDomainRegex);
                    if (mDom && mDom[0]) {
                        pushSource(mDom[0].trim());
                        raw = raw.replace(trailingDomainRegex, '').trim();
                    }
                    return raw;
                }

                var listNodes = [];
                var seenListNodes = [];
                collectAcrossShadows(document, 'ul li, ol li, [role="listitem"]', listNodes, seenListNodes);

                var debugCount = listNodes.length;
                for (var i = 0; i < listNodes.length; i++) {
                    var li = listNodes[i];
                    if (isInsideChrome(li)) continue;
                    var text = cleanCandidateText(li);
                    if (text.length < 3 || text.length > 180) continue;
                    if (isEcho(text)) continue;
                    var itemKey = text.toLowerCase();
                    if (!seenItems[itemKey]) {
                        seenItems[itemKey] = true;
                        items.push(text);
                    }
                    if (items.length >= 60) break;
                }

                // Fallback plain-line scan for div-based bullet lists
                var mainContainer = document.querySelector('main, [data-container-id="main-col"], [data-subtree="aimc"], [data-subtree="mfc"], #rso') || body;
                var mainLines = (mainContainer.innerText || rawBody).split(/\r?\n/);
                var keptLines = [];
                for (var l = 0; l < mainLines.length; l++) {
                    var ln = (mainLines[l] || '').replace(/\s+/g, ' ').trim();
                    if (ln.length < 3 || isEcho(ln)) continue;
                    if (keptLines.length < 180) keptLines.push(ln);
                    if (items.length === 0 && /^[•\-*▪▸]\s+/.test(ln)) {
                        var candidate = ln.replace(leadingBulletRegex, '').trim();
                        var md = candidate.match(trailingDomainRegex);
                        if (md && md[0]) {
                            pushSource(md[0].trim());
                            candidate = candidate.replace(trailingDomainRegex, '').trim();
                        }
                        if (candidate.length >= 3 && candidate.length <= 180 && !isEcho(candidate)) {
                            var ck = candidate.toLowerCase();
                            if (!seenItems[ck]) {
                                seenItems[ck] = true;
                                items.push(candidate);
                            }
                        }
                    }
                }

                // Completion feedback toolbar detection (below main response)
                var hasFeedbackBar = false;
                var actionNodes = [];
                var seenActionNodes = [];
                collectAcrossShadows(document, 'button, [role="button"], a[role="button"]', actionNodes, seenActionNodes);
                for (var f = 0; f < actionNodes.length; f++) {
                    var ctrl = actionNodes[f];
                    if (isInsideChrome(ctrl)) continue;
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

                var excerpt = keptLines.join('\n').slice(0, 8000);
                return JSON.stringify({
                    items: items,
                    sources: sources,
                    hasFeedbackBar: hasFeedbackBar,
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
            val debugCount = obj.optInt("debugCount", 0)
            val text = obj.optString("text", "")

            val itemsArr = obj.optJSONArray("items") ?: obj.optJSONArray("bullets")
            val items = mutableListOf<String>()
            if (itemsArr != null) {
                for (i in 0 until itemsArr.length()) {
                    val item = itemsArr.optString(i).trim()
                    if (item.isNotEmpty()) items.add(item)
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
                items.isNotEmpty() || text.length >= 40 -> "ready"
                else -> obj.optString("status", "loading")
            }

            AiModeExtractionPayload(
                status = status,
                text = text,
                bullets = items,
                sources = sources,
                hasFeedbackBar = hasFeedbackBar,
                blocked = blocked,
                blockReason = blockReason,
                debugCount = debugCount,
                isStreaming = !blocked && !hasFeedbackBar && items.isEmpty()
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

    fun resultToEntity(result: DisplayComboResult): DisplayComboEntity {
        val arr = JSONArray()
        result.compatibleModels.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("name", item.name)
                    put("confidence", item.confidence.name)
                    put("note", item.note)
                }
            )
        }
        return DisplayComboEntity(
            cacheKey = buildCacheKey(result.modelKey, result.partType),
            modelKey = result.modelKey,
            displayModel = result.displayModel,
            partType = result.partType.id,
            panelSummary = result.panelSummary,
            compatibleModelsJson = arr.toString(),
            notes = result.notes,
            rawExcerpt = result.rawExcerpt,
            sourceUrl = result.sourceUrl,
            updatedAtMs = result.updatedAtMs
        )
    }

    /**
     * Serializes a [DisplayComboResult] using the exact Spare Parts Finder cache key:
     * `"${result.sparePart.name}::${normalizedQuery}"`.
     */
    fun resultToPartEntity(result: DisplayComboResult): DisplayComboEntity {
        val arr = JSONArray()
        result.compatibleModels.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("name", item.name)
                    put("confidence", item.confidence.name)
                    put("note", item.note)
                }
            )
        }
        return DisplayComboEntity(
            cacheKey = buildPartCacheKey(result.modelKey, result.sparePart),
            modelKey = result.modelKey,
            displayModel = result.displayModel,
            partType = result.sparePart.name,
            panelSummary = result.panelSummary,
            compatibleModelsJson = arr.toString(),
            notes = result.notes,
            rawExcerpt = result.rawExcerpt,
            sourceUrl = result.sourceUrl,
            updatedAtMs = result.updatedAtMs
        )
    }

    fun entityToResult(entity: DisplayComboEntity, fromCache: Boolean): DisplayComboResult {
        val models = mutableListOf<CompatibleComboModel>()
        try {
            val arr = JSONArray(entity.compatibleModelsJson)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name").trim()
                if (name.isEmpty()) continue
                val confName = o.optString("confidence")
                val conf = ComboConfidence.entries.firstOrNull { it.name == confName } ?: ComboConfidence.VERIFY_FLEX
                models.add(CompatibleComboModel(name = name, confidence = conf, note = o.optString("note")))
            }
        } catch (_: Exception) {
        }
        val sparePart = SparePartType.fromStoredKey(entity.partType)
        return DisplayComboResult(
            modelKey = entity.modelKey,
            displayModel = entity.displayModel,
            partType = ComboPartType.fromId(entity.partType),
            panelSummary = entity.panelSummary,
            compatibleModels = models,
            notes = entity.notes,
            rawExcerpt = entity.rawExcerpt,
            sourceUrl = entity.sourceUrl,
            updatedAtMs = entity.updatedAtMs,
            fromCache = fromCache,
            sparePart = sparePart
        )
    }
}
