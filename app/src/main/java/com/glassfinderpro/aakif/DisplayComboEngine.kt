package com.glassfinderpro.aakif

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

/**
 * Supported spare-part compatibility lookup modes inside **AI Display Combo**.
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

    companion object {
        fun fromId(raw: String?): ComboPartType =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: DISPLAY_COMBO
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
    val fromCache: Boolean = false
)

/**
 * Decoded read-only snapshot from the in-app Google Search AI Mode (`udm=50`) WebView.
 */
@Immutable
data class AiModeExtractionPayload(
    val status: String,
    val text: String,
    val bullets: List<String> = emptyList(),
    val isStreaming: Boolean = false
)

/**
 * Builds the exact Google Search AI Mode (`udm=50`) URL, runs a hardened read-only
 * DOM extraction script (zero `@JavascriptInterface` bridges, strips echoed prompt text),
 * and handles Room entity serialization.
 */
object DisplayComboEngine {

    private val MULTI_SPACE = Regex("\\s+")

    fun normalizeModelKey(raw: String): String = DisplayComboParser.normalizeModelKey(raw)

    fun buildCacheKey(modelKey: String, partType: ComboPartType): String {
        return "${normalizeModelKey(modelKey)}::${partType.id}"
    }

    /**
     * Exact clean prompt sent to Google Search AI Mode (`udm=50`).
     * Zero extra panel/size/connector prose for Display Combo.
     */
    fun buildPrompt(rawModel: String, partType: ComboPartType = ComboPartType.DISPLAY_COMBO): String {
        val model = rawModel.trim().replace(MULTI_SPACE, " ").uppercase(Locale.US)
        return when (partType) {
            ComboPartType.DISPLAY_COMBO ->
                "Act as a mobile spare-parts compatibility expert for Indian repair technicians. When I send a phone model name, list ONLY the cross-compatible matching models for its aftermarket LCD/OLED display combo (including shared models across Vivo, iQOO, Oppo, Realme, OnePlus, Redmi, Poco, etc.). Output ONLY a clean bulleted list of the matching phone models with zero introductory text, zero explanations, and zero extra messages.\nModel: $model"
            ComboPartType.TOUCH_GLASS ->
                "Act as a mobile spare-parts compatibility expert for Indian repair technicians. When I send a phone model name, list ONLY the cross-compatible matching models for its touch glass / digitizer folder (including shared models across Vivo, iQOO, Oppo, Realme, OnePlus, Redmi, Poco, etc.). Output ONLY a clean bulleted list of the matching phone models with zero introductory text, zero explanations, and zero extra messages.\nModel: $model"
            ComboPartType.BATTERY ->
                "Act as a mobile spare-parts compatibility expert for Indian repair technicians. When I send a phone model name, list ONLY the exact battery model code and cross-compatible matching phone models. Output ONLY a clean bulleted list with zero introductory text, zero explanations, and zero extra messages.\nModel: $model"
            ComboPartType.CHARGING_BOARD ->
                "Act as a mobile spare-parts compatibility expert for Indian repair technicians. When I send a phone model name, list ONLY the cross-compatible matching phone models for its charging sub-board / CC flex. Output ONLY a clean bulleted list of the matching phone models with zero introductory text, zero explanations, and zero extra messages.\nModel: $model"
        }
    }

    /**
     * Safely URL-encodes the exact prompt into Google Search AI Mode (`udm=50`).
     */
    fun buildAiModeUrl(rawModel: String, partType: ComboPartType = ComboPartType.DISPLAY_COMBO): String {
        val fullPrompt = buildPrompt(rawModel, partType)
        val encoded = URLEncoder.encode(fullPrompt, "UTF-8")
        return "https://www.google.com/search?q=$encoded&udm=50&hl=en&gl=in"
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
            host.endsWith(".gstatic.com") ||
            host.endsWith(".googleapis.com")
    }

    /**
     * Read-only DOM extraction JS (zero `@JavascriptInterface` bridges):
     * - Detects CAPTCHA/sorry pages & cookie consent gates.
     * - Detects active AI Mode streaming/thinking indicators so we wait for real output.
     * - Strips prompt-echo headers, search bars, nav/footer chrome, scripts, and styles.
     * - Extracts real DOM `<li>` bullets alongside cleaned response text.
     */
    fun buildExtractionJs(): String = """
        (function() {
            try {
                var href = (window.location.href || '').toLowerCase();
                var body = document.body;
                if (!body) return JSON.stringify({ status: 'loading', text: '', bullets: [], streaming: true });

                var rawBody = (body.innerText || '').trim();
                var lowerBody = rawBody.toLowerCase();

                if (href.indexOf('/sorry/') !== -1 ||
                    lowerBody.indexOf('unusual traffic') !== -1 ||
                    lowerBody.indexOf('not a robot') !== -1 ||
                    document.querySelector('form#captcha-form, iframe[src*="recaptcha"]')) {
                    return JSON.stringify({ status: 'captcha', text: '', bullets: [], streaming: false });
                }

                if (href.indexOf('consent.google') !== -1 ||
                    lowerBody.indexOf('before you continue to google') !== -1) {
                    return JSON.stringify({ status: 'consent', text: '', bullets: [], streaming: false });
                }

                var echoMarkers = [
                    'act as a mobile spare-parts',
                    'indian repair technicians',
                    'when i send a phone model name',
                    'output only a clean bulleted list',
                    'zero introductory text',
                    'zero explanations',
                    'zero extra messages'
                ];
                function isEcho(s) {
                    var l = (s || '').toLowerCase();
                    for (var k = 0; k < echoMarkers.length; k++) {
                        if (l.indexOf(echoMarkers[k]) !== -1) return true;
                    }
                    return false;
                }

                // Detect Google AI Mode active streaming / thinking state
                var isStreaming = false;
                if (document.querySelector('[aria-busy="true"], [role="progressbar"]')) {
                    isStreaming = true;
                }
                var statusEls = document.querySelectorAll('[role="status"], .m3-progress, [data-loading="true"]');
                for (var s = 0; s < statusEls.length; s++) {
                    var st = (statusEls[s].innerText || '').toLowerCase();
                    if (st.indexOf('thinking') !== -1 || st.indexOf('searching') !== -1 || st.indexOf('generating') !== -1) {
                        isStreaming = true;
                    }
                }

                // Select primary AI Mode response containers (never raw search bar / header)
                var containers = document.querySelectorAll(
                    '[data-container-id="main-col"], [data-attrid="SGE"], [data-scope-id="turn"], [data-subtree="aimc"], [data-subtree="mfc"], main, #rso, #search'
                );

                var bullets = [];
                var seenBullets = {};
                function collectBullets(root) {
                    if (!root) return;
                    var items = root.querySelectorAll('ul li, ol li');
                    for (var i = 0; i < items.length; i++) {
                        var li = items[i];
                        if (li.closest('header, nav, footer, [role="navigation"], [role="search"]')) continue;
                        var t = (li.innerText || '').replace(/\s+/g, ' ').trim();
                        if (t.length < 3 || t.length > 180) continue;
                        if (isEcho(t)) continue;
                        var key = t.toLowerCase();
                        if (!seenBullets[key]) {
                            seenBullets[key] = true;
                            bullets.push(t);
                        }
                        if (bullets.length >= 40) return;
                    }
                }

                for (var c = 0; c < containers.length; c++) {
                    collectBullets(containers[c]);
                    if (bullets.length >= 25) break;
                }
                if (bullets.length === 0) {
                    collectBullets(body);
                }

                // Extract non-echo response lines from best container
                var bestText = '';
                for (var j = 0; j < containers.length; j++) {
                    var el = containers[j];
                    var txt = (el.innerText || '').trim();
                    if (txt.length === 0) continue;
                    var lines = txt.split('\n');
                    var kept = [];
                    for (var n = 0; n < lines.length; n++) {
                        var ln = lines[n].trim();
                        if (ln.length < 3 || isEcho(ln)) continue;
                        kept.push(ln);
                    }
                    var joined = kept.join('\n').trim();
                    if (joined.length > bestText.length) {
                        bestText = joined;
                    }
                }

                if (bestText.length < 40) {
                    var bodyLines = rawBody.split('\n');
                    var fallback = [];
                    for (var b = 0; b < bodyLines.length; b++) {
                        var bl = bodyLines[b].trim();
                        if (bl.length < 3 || isEcho(bl)) continue;
                        fallback.push(bl);
                    }
                    bestText = fallback.join('\n').trim();
                }

                var trimmed = bestText.slice(0, 12000);
                var hasUsefulBullets = bullets.length >= 1;
                var hasUsefulText = trimmed.length >= 45 && !isEcho(trimmed);
                var status = (hasUsefulBullets || hasUsefulText) ? 'ready' : 'loading';
                return JSON.stringify({
                    status: status,
                    text: trimmed,
                    bullets: bullets,
                    streaming: isStreaming
                });
            } catch (e) {
                return JSON.stringify({ status: 'loading', text: '', bullets: [], streaming: true });
            }
        })();
    """.trimIndent()

    /**
     * Decodes Chrome's JSON-encoded `evaluateJavascript(...)` result safely into [AiModeExtractionPayload].
     */
    fun parseJsPayloadDetailed(evalResult: String?): AiModeExtractionPayload {
        if (evalResult.isNullOrBlank() || evalResult == "null") {
            return AiModeExtractionPayload(status = "loading", text = "", bullets = emptyList(), isStreaming = true)
        }
        return try {
            val unwrapped = if (evalResult.startsWith("\"") && evalResult.endsWith("\"")) {
                JSONArray("[$evalResult]").getString(0)
            } else {
                evalResult
            }
            val obj = JSONObject(unwrapped)
            val status = obj.optString("status", "loading")
            val text = obj.optString("text", "")
            val streaming = obj.optBoolean("streaming", false)
            val bulletsArr = obj.optJSONArray("bullets")
            val bullets = mutableListOf<String>()
            if (bulletsArr != null) {
                for (i in 0 until bulletsArr.length()) {
                    val item = bulletsArr.optString(i).trim()
                    if (item.isNotEmpty()) bullets.add(item)
                }
            }
            AiModeExtractionPayload(status = status, text = text, bullets = bullets, isStreaming = streaming)
        } catch (_: Exception) {
            AiModeExtractionPayload(status = "loading", text = "", bullets = emptyList(), isStreaming = true)
        }
    }

    /**
     * Convenience wrapper kept for callers needing `(status, text)`.
     */
    fun parseJsPayload(evalResult: String?): Pair<String, String> {
        val payload = parseJsPayloadDetailed(evalResult)
        return payload.status to payload.text
    }

    /**
     * Delegates extraction to [DisplayComboParser].
     */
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
            fromCache = fromCache
        )
    }
}
