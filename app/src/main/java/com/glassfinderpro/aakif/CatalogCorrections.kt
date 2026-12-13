package com.glassfinderpro.aakif

import android.content.Context
import android.util.Log
import java.io.File
import java.util.Locale

private const val CORRECTIONS_TAG = "CatalogCorrections"
private const val CORRECTIONS_ASSET_NAME = "catalog_corrections.json"

/**
 * Small editable correction registry loaded from `assets/catalog_corrections.json`.
 *
 * Works for any brand/model:
 * - `model`: exact model name (e.g. `"Vivo T5"`, `"Samsung A15"`, `"Redmi Note 13"`).
 * - `defaultNetwork`: optional `"5G"` or `"4G"` when both 4G and 5G versions exist and the
 *   unqualified model name refers to that network version (e.g. `"Vivo T5"` -> `"5G"`).
 * - `blockGroups`: list of internal glass group codes (e.g. `["AG-OP21", "P-OP21", "H-OP21", "F467"]`)
 *   to block strictly for this model while keeping those groups active for all other models they fit.
 */
object CatalogCorrections {

    data class ModelCorrectionRule(
        val rawModel: String,
        val modelKey: ExactModelMatcher.ModelKey,
        val defaultNetwork: ExactModelMatcher.NetworkGen?,
        val blockedGroupCodes: Set<String>,
        val reason: String = ""
    )

    private val DEFAULT_JSON = """
        {
          "models": [
            {
              "model": "Vivo T5",
              "defaultNetwork": "5G",
              "blockGroups": [
                "AG-OP21",
                "P-OP21",
                "H-OP21",
                "F467"
              ],
              "reason": "Meibo AG-OP21, P-OP21, and H-OP21 list bare T5/VIVO T5 inside the OPPO A6X / Vivo T5 4G / T5x mold; NE-Minute F467 is Vivo T5 4G. Verified Vivo T5 (5G) groups are F-Vi11 and V-Vi06."
            }
          ]
        }
    """.trimIndent()

    @Volatile
    private var initializedFromAssets = false

    @Volatile
    private var rules: List<ModelCorrectionRule> = loadInitialRules()

    private fun loadInitialRules(): List<ModelCorrectionRule> {
        // In JVM unit tests, read the live asset file on disk if present so edits to
        // app/src/main/assets/catalog_corrections.json take effect immediately.
        val candidatePaths = listOf(
            "app/src/main/assets/$CORRECTIONS_ASSET_NAME",
            "src/main/assets/$CORRECTIONS_ASSET_NAME"
        )
        for (path in candidatePaths) {
            try {
                val file = File(path)
                if (file.isFile && file.canRead()) {
                    val parsed = parseRulesJson(file.readText(Charsets.UTF_8))
                    if (parsed.isNotEmpty()) return parsed
                }
            } catch (_: Throwable) {
            }
        }
        return parseRulesJson(DEFAULT_JSON)
    }

    /**
     * Loads `assets/catalog_corrections.json` from Android assets once on app startup.
     */
    fun init(context: Context) {
        if (initializedFromAssets) return
        synchronized(this) {
            if (initializedFromAssets) return
            try {
                val json = context.applicationContext.assets
                    .open(CORRECTIONS_ASSET_NAME)
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
                val parsed = parseRulesJson(json)
                if (parsed.isNotEmpty()) {
                    rules = parsed
                }
                initializedFromAssets = true
            } catch (t: Throwable) {
                try {
                    Log.w(CORRECTIONS_TAG, "Falling back to built-in corrections: ${t.message}")
                } catch (_: Throwable) {
                }
            }
        }
    }

    fun getRules(): List<ModelCorrectionRule> = rules

    /**
     * Replaces active rules from any JSON string matching `catalog_corrections.json` format.
     * Useful for testing or loading user-edited correction files for any model.
     */
    fun loadFromJson(json: String) {
        rules = parseRulesJson(json)
        initializedFromAssets = true
    }

    fun resetToDefault() {
        initializedFromAssets = false
        rules = loadInitialRules()
    }

    fun defaultNetworkFor(key: ExactModelMatcher.ModelKey): ExactModelMatcher.NetworkGen? {
        if (!key.isValid) return null
        return rules.firstOrNull { rule ->
            rule.defaultNetwork != null &&
                rule.modelKey.compactModel == key.compactModel &&
                (rule.modelKey.brand == null || key.brand == null || rule.modelKey.brand == key.brand)
        }?.defaultNetwork
    }

    fun isDualNetworkModel(key: ExactModelMatcher.ModelKey): Boolean {
        return defaultNetworkFor(key) != null
    }

    /**
     * Returns true when [glassCode] is explicitly blocked for [queryKey] by a correction rule.
     *
     * Example: rule `{ "model": "Vivo T5", "defaultNetwork": "5G", "blockGroups": ["AG-OP21", ...] }`
     * blocks `AG-OP21` when searching `"Vivo T5"`, `"Vivo T5 5G"`, or `"T5"`, while NEVER blocking
     * `AG-OP21` for `"Vivo T5 4G"`, `"Vivo T5x"`, `"OPPO A6"`, or `"OPPO A6X"`.
     */
    fun isGroupBlockedForQuery(
        queryKey: ExactModelMatcher.ModelKey,
        glassCode: String
    ): Boolean {
        if (!queryKey.isValid) return false
        val normalizedCode = normalizeGroupCode(glassCode)
        if (normalizedCode.isEmpty()) return false

        for (rule in rules) {
            if (normalizedCode !in rule.blockedGroupCodes) continue
            if (rule.modelKey.compactModel != queryKey.compactModel) continue
            if (rule.modelKey.brand != null && queryKey.brand != null && rule.modelKey.brand != queryKey.brand) {
                continue
            }

            val ruleNetwork = rule.modelKey.network.takeIf { it != ExactModelMatcher.NetworkGen.UNSPECIFIED }
                ?: rule.defaultNetwork

            val networkMatches = when (ruleNetwork) {
                null -> true
                ExactModelMatcher.NetworkGen.G5 ->
                    queryKey.network == ExactModelMatcher.NetworkGen.G5 ||
                        queryKey.network == ExactModelMatcher.NetworkGen.UNSPECIFIED
                ExactModelMatcher.NetworkGen.G4 ->
                    if (rule.modelKey.network == ExactModelMatcher.NetworkGen.G4) {
                        queryKey.network == ExactModelMatcher.NetworkGen.G4
                    } else {
                        queryKey.network == ExactModelMatcher.NetworkGen.G4 ||
                            queryKey.network == ExactModelMatcher.NetworkGen.UNSPECIFIED
                    }
                ExactModelMatcher.NetworkGen.BOTH_4G_5G -> true
                ExactModelMatcher.NetworkGen.UNSPECIFIED -> true
            }
            if (networkMatches) return true
        }
        return false
    }

    internal fun normalizeGroupCode(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("""(?i)[(\[（【]\s*model\s*code\s*[)\]）】]"""), "")
            .replace(Regex("""(?i)\bmodel\s*code\s*[:：]?\s*"""), "")
            .trim(' ', ':', '：', '-', '(', ')', '（', '）')
        return cleaned.uppercase(Locale.ROOT)
    }

    /**
     * Pure-Kotlin JSON parser (zero Android `org.json` dependency so JVM unit tests run cleanly).
     */
    internal fun parseRulesJson(json: String): List<ModelCorrectionRule> {
        val trimmed = json.trim()
        if (trimmed.isEmpty()) return emptyList()

        val modelsIdx = trimmed.indexOf("\"models\"")
        if (modelsIdx < 0) return emptyList()
        val arrayStart = trimmed.indexOf('[', modelsIdx)
        if (arrayStart < 0) return emptyList()
        val arrayEnd = findMatchingDelimiter(trimmed, arrayStart, '[', ']')
        if (arrayEnd <= arrayStart) return emptyList()

        val arrayBody = trimmed.substring(arrayStart + 1, arrayEnd)
        val objectBlocks = extractTopLevelObjects(arrayBody)
        val parsed = ArrayList<ModelCorrectionRule>(objectBlocks.size)

        for (block in objectBlocks) {
            val rawModel = extractJsonStringField(block, "model")?.trim().orEmpty()
            if (rawModel.isEmpty()) continue
            val parsedKey = ExactModelMatcher.parseKey(rawModel)
            if (!parsedKey.isValid) continue

            val defaultNetStr = extractJsonStringField(block, "defaultNetwork")?.trim()?.uppercase(Locale.ROOT)
            val defaultNetwork = when (defaultNetStr) {
                "5G" -> ExactModelMatcher.NetworkGen.G5
                "4G" -> ExactModelMatcher.NetworkGen.G4
                "4G/5G", "5G/4G" -> ExactModelMatcher.NetworkGen.BOTH_4G_5G
                else -> null
            }

            val blockedCodes = extractJsonStringArrayField(block, "blockGroups")
                .map(::normalizeGroupCode)
                .filter { it.isNotEmpty() }
                .toSet()

            val reason = extractJsonStringField(block, "reason").orEmpty()

            parsed.add(
                ModelCorrectionRule(
                    rawModel = rawModel,
                    modelKey = parsedKey,
                    defaultNetwork = defaultNetwork,
                    blockedGroupCodes = blockedCodes,
                    reason = reason
                )
            )
        }
        return parsed
    }

    private fun extractTopLevelObjects(arrayBody: String): List<String> {
        val out = ArrayList<String>()
        var i = 0
        while (i < arrayBody.length) {
            val ch = arrayBody[i]
            if (ch == '{') {
                val end = findMatchingDelimiter(arrayBody, i, '{', '}')
                if (end > i) {
                    out.add(arrayBody.substring(i, end + 1))
                    i = end + 1
                    continue
                }
            }
            i++
        }
        return out
    }

    private fun findMatchingDelimiter(text: String, openIndex: Int, openCh: Char, closeCh: Char): Int {
        var depth = 0
        var inString = false
        var escaped = false
        for (i in openIndex until text.length) {
            val ch = text[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inString = false
                }
            } else {
                when (ch) {
                    '"' -> inString = true
                    openCh -> depth++
                    closeCh -> {
                        depth--
                        if (depth == 0) return i
                    }
                }
            }
        }
        return -1
    }

    private fun extractJsonStringField(obj: String, fieldName: String): String? {
        val keyPattern = "\"$fieldName\""
        val keyIdx = obj.indexOf(keyPattern)
        if (keyIdx < 0) return null
        val colonIdx = obj.indexOf(':', keyIdx + keyPattern.length)
        if (colonIdx < 0) return null
        var i = colonIdx + 1
        while (i < obj.length && obj[i].isWhitespace()) i++
        if (i >= obj.length || obj[i] != '"') return null
        return readJsonString(obj, i)?.first
    }

    private fun extractJsonStringArrayField(obj: String, fieldName: String): List<String> {
        val keyPattern = "\"$fieldName\""
        val keyIdx = obj.indexOf(keyPattern)
        if (keyIdx < 0) return emptyList()
        val colonIdx = obj.indexOf(':', keyIdx + keyPattern.length)
        if (colonIdx < 0) return emptyList()
        val arrStart = obj.indexOf('[', colonIdx + 1)
        if (arrStart < 0) return emptyList()
        val arrEnd = findMatchingDelimiter(obj, arrStart, '[', ']')
        if (arrEnd <= arrStart) return emptyList()

        val out = ArrayList<String>()
        var i = arrStart + 1
        while (i < arrEnd) {
            if (obj[i] == '"') {
                val pair = readJsonString(obj, i) ?: break
                out.add(pair.first)
                i = pair.second
            } else {
                i++
            }
        }
        return out
    }

    private fun readJsonString(text: String, openQuoteIdx: Int): Pair<String, Int>? {
        val sb = StringBuilder()
        var i = openQuoteIdx + 1
        var escaped = false
        while (i < text.length) {
            val ch = text[i]
            if (escaped) {
                when (ch) {
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    '"', '\\', '/' -> sb.append(ch)
                    else -> sb.append(ch)
                }
                escaped = false
            } else if (ch == '\\') {
                escaped = true
            } else if (ch == '"') {
                return sb.toString() to (i + 1)
            } else {
                sb.append(ch)
            }
            i++
        }
        return null
    }
}
