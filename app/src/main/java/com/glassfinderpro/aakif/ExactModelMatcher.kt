package com.glassfinderpro.aakif

import java.util.Locale

/**
 * Single shared exact model parser & matcher used everywhere:
 * - Compatible Models
 * - Meibo catalog
 * - NE-Minute catalog
 * - Result chip highlighting
 *
 * Built directly from the real Meibo (`define_getGoods`) and NE-Minute (`princeshop.cn`) formats:
 * 1. Never split on "+" or "/" ("1+" = OnePlus so "1+ N6" is ONE model; "4G/5G" and "(in/pk)"
 *    stay intact). Split only on commas, semicolons, and newlines outside brackets.
 * 2. Re-join adjacent Meibo `mobiles` elements that Meibo's own backend broke across brackets
 *    (e.g. "vivo v80 lite(in" + "pk)" -> "vivo v80 lite(in/pk)"), and drop standalone fragments
 *    ("5G", "4G", "1", "pk", "pk)") and glass codes ("P-OP21", "AG-OP21", "F-Vi11", "V-Vi06").
 * 3. Never treat Meibo `product.title` (always a glass code like `P-OP21`, `AG-OP21`, `F-Vi11`)
 *    as a phone model; use it strictly as the glass code for provenance logging.
 * 4. Normalize each model into a [ModelKey]: lowercase, remove bracket text, remove 4G/5G,
 *    collapse spaces, separate brand from model name (including server shorthands:
 *    `1+` / `ONE PLUS` -> `oneplus`, `OP` -> `oppo`, `VI` -> `vivo`, `SAM` -> `samsung`,
 *    `MT` -> `motorola`, `NARZO` -> `realme` keeping `narzo`, `VIVO IQOO` -> `iqoo`).
 * 5. Preserve brand when a server writes an unbranded model under a brand list (e.g.
 *    `OP A6X(INDIA)`, `A6 PRO(INDIA)`, `A6T PRO 4G`, `A6T 4G`, `A6 4G`, `A6S 4G` -> all `OPPO`),
 *    without mis-branding unrelated series (e.g. `T5X` after `REALME C85` stays unbranded so it
 *    merges cleanly with `VIVO T5X 5G`).
 * 6. Exact match strictly by `candidate.model == query.model`, and equal brands when both are known.
 *    ZERO contains, startsWith, regex partial match, or similarity score.
 */
object ExactModelMatcher {

    data class ModelKey(
        val brand: String?,
        val model: String
    ) {
        val isValid: Boolean
            get() = model.isNotEmpty()
    }

    data class ParsedModel(
        val displayName: String,
        val key: ModelKey
    )

    private val CHINESE_BRAND_REPLACEMENTS: List<Pair<String, String>> = listOf(
        "摩托罗拉" to " motorola ",
        "诺基亚" to " nokia ",
        "努比亚" to " nubia ",
        "荣耀" to " honor ",
        "小米" to " xiaomi ",
        "红米" to " redmi ",
        "华为" to " huawei ",
        "一加" to " oneplus ",
        "真我" to " realme ",
        "三星" to " samsung ",
        "苹果" to " iphone ",
        "魅族" to " meizu ",
        "中兴" to " zte ",
        "联想" to " lenovo ",
        "传音" to " tecno ",
        "欧珀" to " oppo ",
        "维沃" to " vivo "
    )

    private val KNOWN_SINGLE_BRANDS: Set<String> = setOf(
        "vivo", "oppo", "realme", "xiaomi", "redmi", "poco", "iqoo",
        "samsung", "oneplus", "honor", "huawei", "nothing", "cmf",
        "motorola", "nokia", "hmd", "tecno", "infinix", "itel",
        "lava", "asus", "sony", "lenovo", "zte", "nubia", "meizu",
        "htc", "tcl", "lg", "sharp", "alcatel", "micromax", "karbonn",
        "intex", "gionee", "blackberry", "microsoft", "apple", "google",
        "galaxy", "moto", "mt", "mi", "iphone", "ipad", "pixel",
        "op", "vi", "sam", "1+", "narzo"
    )

    private val COMPOUND_BRAND_PAIRS: Map<Pair<String, String>, Pair<String, Boolean>> = mapOf(
        // (first, second) -> (canonicalBrand, keepSecondTokenInModel)
        ("one" to "plus") to ("oneplus" to false),
        ("nothing" to "cmf") to ("cmf" to false),
        ("xiaomi" to "redmi") to ("redmi" to false),
        ("xiaomi" to "poco") to ("poco" to false),
        ("vivo" to "iqoo") to ("iqoo" to false),
        ("oppo" to "realme") to ("realme" to false),
        ("realme" to "narzo") to ("realme" to true),
        ("huawei" to "honor") to ("honor" to false),
        ("samsung" to "galaxy") to ("samsung" to false),
        ("motorola" to "moto") to ("motorola" to false),
        ("hmd" to "global") to ("hmd" to false),
        ("sony" to "ericsson") to ("sony" to false),
        ("apple" to "iphone") to ("apple" to true),
        ("apple" to "ipad") to ("apple" to true),
        ("google" to "pixel") to ("google" to true)
    )

    private val NON_MODEL_LABELS: Set<String> = setOf(
        "general", "universal", "notch", "universal notch",
        "glass", "tempered glass", "special glue", "model code", "for",
        "pk", "in", "india", "global", "china", "cn", "eu", "us", "uk", "ru",
        "pro", "lite", "plus", "max", "ultra", "mini", "fe", "se", "gt", "neo",
        "turbo", "play", "prime", "power", "active", "youth", "edition",
        "4g", "5g", "4g/5g", "5g/4g", "lte", "nfc", "wifi", "wi-fi"
    )

    private val UPPERCASE_MODEL_WORDS: Set<String> = setOf(
        "se", "fe", "gt", "xl", "xr", "xs", "ce", "ai", "hd", "tv", "uv", "og", "esd"
    )

    private val TITLE_CASE_MODEL_WORDS: Map<String, String> = mapOf(
        "pro" to "Pro",
        "lite" to "Lite",
        "plus" to "Plus",
        "max" to "Max",
        "ultra" to "Ultra",
        "mini" to "Mini",
        "note" to "Note",
        "phone" to "Phone",
        "narzo" to "Narzo",
        "hot" to "Hot",
        "smart" to "Smart",
        "spark" to "Spark",
        "camon" to "Camon",
        "pova" to "Pova",
        "phantom" to "Phantom",
        "edge" to "Edge",
        "razr" to "Razr",
        "power" to "Power",
        "play" to "Play",
        "prime" to "Prime",
        "turbo" to "Turbo",
        "neo" to "Neo",
        "ace" to "Ace",
        "nord" to "Nord",
        "find" to "Find",
        "reno" to "Reno",
        "magic" to "Magic",
        "nova" to "Nova",
        "mate" to "Mate",
        "pura" to "Pura",
        "fold" to "Fold",
        "flip" to "Flip",
        "tab" to "Tab",
        "pad" to "Pad",
        "iphone" to "iPhone",
        "ipad" to "iPad",
        "pixel" to "Pixel",
        "zero" to "Zero",
        "core" to "Core",
        "zoom" to "Zoom",
        "youth" to "Youth",
        "active" to "Active",
        "style" to "Style",
        "pure" to "Pure",
        "fusion" to "Fusion",
        "stylus" to "Stylus",
        "vision" to "Vision",
        "pop" to "Pop"
    )

    private val MODEL_CODE_HEADER_REGEX = Regex(
        """(?i)(?:\s*[(\[（【]\s*model\s*code\s*[)\]）】]|\bmodel\s*code\s*[:：]?\s*)"""
    )

    private val GLASS_MOLD_CODE_REGEX = Regex(
        """^[A-Za-z]{1,4}-[A-Za-z]{1,4}\d{1,4}[A-Za-z]?$"""
    )

    private val MULTI_SEGMENT_SKU_REGEX = Regex(
        """^[A-Za-z]{1,4}(?:-[A-Za-z0-9]{1,8}){2,3}$"""
    )

    private val VARIANT_MULTI_WORD_SUFFIXES: Set<String> = setOf(
        "pro", "plus", "max", "lite", "fe", "ultra", "neo", "turbo", "+"
    )

    private val VARIANT_SINGLE_LETTER_SUFFIXES: Set<Char> = setOf(
        'x', 's', 't', 'i', 'e'
    )

    private val VARIANT_ATTACHED_WORD_SUFFIXES: List<String> = listOf(
        "ultra", "turbo", "plus", "lite", "pro", "max", "neo", "fe"
    )

    private fun isOpenBracket(c: Char): Boolean =
        c == '(' || c == '[' || c == '{' || c == '（' || c == '【'

    private fun isCloseBracket(c: Char): Boolean =
        c == ')' || c == ']' || c == '}' || c == '）' || c == '】'

    /**
     * Re-joins adjacent raw lines when a server (notably Meibo's `mobiles` array) broke a
     * parenthetical tag across two list items (e.g. `["vivo v80 lite(in", "pk)"]` ->
     * `["vivo v80 lite(in/pk)"]`).
     */
    fun repairBrokenBracketLines(rawLines: List<String>): List<String> {
        if (rawLines.isEmpty()) return emptyList()
        val out = ArrayList<String>(rawLines.size)
        var i = 0
        while (i < rawLines.size) {
            val current = rawLines[i].trim()
            if (current.isEmpty()) {
                i++
                continue
            }
            var depth = bracketBalance(current)
            if (depth > 0 && i + 1 < rawLines.size) {
                val merged = StringBuilder(current)
                var j = i + 1
                var joinedCount = 0
                while (depth > 0 && j < rawLines.size && joinedCount < 3) {
                    val next = rawLines[j].trim()
                    if (next.isNotEmpty()) {
                        merged.append('/').append(next)
                        depth += bracketBalance(next)
                    }
                    j++
                    joinedCount++
                }
                out.add(merged.toString())
                i = j
            } else {
                out.add(current)
                i++
            }
        }
        return out
    }

    private fun bracketBalance(text: String): Int {
        var balance = 0
        for (ch in text) {
            if (isOpenBracket(ch)) balance++
            else if (isCloseBracket(ch)) balance--
        }
        return balance
    }

    private fun hasUnmatchedClosingBracket(text: String): Boolean {
        var depth = 0
        for (ch in text) {
            if (isOpenBracket(ch)) depth++
            else if (isCloseBracket(ch)) {
                if (depth == 0) return true
                depth--
            }
        }
        return false
    }

    /**
     * Splits a raw catalog line into individual model strings ONLY on commas, semicolons,
     * and newlines outside brackets.
     *
     * NEVER splits on "+" (so "1+ N6", "S24+", "Note 13 Pro+" remain intact) and
     * NEVER splits on "/" (so "4G/5G" and "(in/pk)" remain intact).
     */
    fun splitEntry(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        val input = translateChineseBrands(raw)
        val out = ArrayList<String>(4)
        val current = StringBuilder(input.length)
        var bracketDepth = 0

        for (i in input.indices) {
            val ch = input[i]
            if (isOpenBracket(ch)) {
                bracketDepth++
                current.append(ch)
                continue
            }
            if (isCloseBracket(ch)) {
                if (bracketDepth > 0) bracketDepth--
                current.append(ch)
                continue
            }

            if (bracketDepth > 0) {
                current.append(ch)
                continue
            }

            when (ch) {
                ',', '、', '，', ';', '\n', '\r' -> flushPart(current, out)
                else -> current.append(ch)
            }
        }
        flushPart(current, out)
        return out
    }

    private fun flushPart(sb: StringBuilder, out: MutableList<String>) {
        val part = sb.toString().trim()
        sb.setLength(0)
        if (part.isNotEmpty()) {
            out.add(part)
        }
    }

    /**
     * Builds a normalized [ModelKey] from any single model name or search query:
     * lowercase, remove bracket text, remove 4G/5G, collapse spaces, separate brand from model name.
     */
    fun parseKey(raw: String, inheritedBrand: String? = null): ModelKey {
        val trimmedRaw = raw.trim()
        if (trimmedRaw.isEmpty()) return ModelKey(brand = null, model = "")
        if (hasUnmatchedClosingBracket(trimmedRaw)) return ModelKey(brand = null, model = "")
        if (isGlassCodeOrNonModel(trimmedRaw)) return ModelKey(brand = null, model = "")

        val noBrackets = stripBracketText(translateChineseBrands(trimmedRaw))
        val cleaned = normalizeLowerCollapseAndRemoveNetwork(noBrackets)
        if (cleaned.isEmpty()) return ModelKey(brand = null, model = "")

        val tokens = cleaned.split(' ').filter { it.isNotEmpty() }.toMutableList()
        // Drop a leading "for" if present (e.g. "for Vivo T5")
        if (tokens.size >= 2 && tokens[0] == "for") {
            tokens.removeAt(0)
        }
        if (tokens.isEmpty()) return ModelKey(brand = null, model = "")

        // Split compact "1+n6" -> ["1+", "n6"]
        val firstToken = tokens[0]
        if (firstToken.startsWith("1+") && firstToken.length > 2) {
            tokens[0] = "1+"
            tokens.add(1, firstToken.substring(2))
        } else {
            // Handle hyphen-joined leading brand (e.g. "vivo-t5" -> ["vivo", "t5"])
            val hyphenIdx = firstToken.indexOf('-')
            if (hyphenIdx > 0 && hyphenIdx < firstToken.length - 1) {
                val leftPart = firstToken.substring(0, hyphenIdx)
                val rightPart = firstToken.substring(hyphenIdx + 1)
                if (leftPart in KNOWN_SINGLE_BRANDS && rightPart.isNotEmpty() && !isGlassCodeOrNonModel(firstToken)) {
                    tokens[0] = leftPart
                    tokens.add(1, rightPart)
                }
            }
        }

        val (detectedBrand, modelTokens) = separateBrandAndModel(tokens)
        val model = modelTokens.joinToString(" ").trim()
        if (!isValidModelName(model, detectedBrand ?: inheritedBrand)) {
            return ModelKey(brand = null, model = "")
        }

        val finalBrand = detectedBrand ?: inheritedBrand?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
        return ModelKey(brand = finalBrand, model = model)
    }

    /**
     * Extracts the base model name by stripping trailing variant suffixes:
     * `x`, `s`, `T`, `i`, `e`, `Pro`, `Plus`, `Max`, `Lite`, `FE`, `Ultra`, `Neo`, `Turbo` (and `+`).
     * Single-letter attached or spaced suffixes (`x`, `s`, `t`, `i`, `e`) are stripped only when
     * immediately preceded by a digit so plain words like `"edge"`, `"mate"`, `"hot"`, or `"iphone x"`
     * are never corrupted.
     */
    fun extractBaseModel(normalizedModel: String): String {
        val tokens = normalizedModel.trim()
            .lowercase(Locale.ROOT)
            .split(' ')
            .filter { it.isNotEmpty() }
            .toMutableList()
        if (tokens.isEmpty()) return ""

        var changed = true
        while (changed && tokens.isNotEmpty()) {
            changed = false

            if (tokens.size >= 2) {
                val lastRaw = tokens.last()
                val lastNoPlus = lastRaw.trimEnd('+')
                if (lastRaw in VARIANT_MULTI_WORD_SUFFIXES ||
                    (lastNoPlus.isNotEmpty() && lastNoPlus in VARIANT_MULTI_WORD_SUFFIXES)
                ) {
                    tokens.removeAt(tokens.lastIndex)
                    changed = true
                    continue
                }
                if (lastRaw.length == 1 &&
                    lastRaw[0] in VARIANT_SINGLE_LETTER_SUFFIXES &&
                    tokens[tokens.lastIndex - 1].any { it.isDigit() }
                ) {
                    tokens.removeAt(tokens.lastIndex)
                    changed = true
                    continue
                }
            }

            val last = tokens.last()
            if (last.length >= 2 && last.endsWith('+') && last[last.length - 2].isDigit()) {
                tokens[tokens.lastIndex] = last.dropLast(1)
                changed = true
                continue
            }

            var strippedWord = false
            for (suffix in VARIANT_ATTACHED_WORD_SUFFIXES) {
                if (last.length > suffix.length + 1 &&
                    last.endsWith(suffix) &&
                    last[last.length - suffix.length - 1].isDigit()
                ) {
                    tokens[tokens.lastIndex] = last.substring(0, last.length - suffix.length)
                    strippedWord = true
                    break
                }
            }
            if (strippedWord) {
                changed = true
                continue
            }

            if (last.length >= 2 &&
                last.last() in VARIANT_SINGLE_LETTER_SUFFIXES &&
                last[last.length - 2].isDigit()
            ) {
                tokens[tokens.lastIndex] = last.dropLast(1)
                changed = true
            }
        }

        return tokens.joinToString(" ").trim()
    }

    /**
     * Returns true when [candidate] is a DIFFERENT variant of the same brand and base model
     * as [query] (e.g. searching Vivo T5 hides Vivo T5x / T5 Pro / T5 Lite; searching Vivo T5x
     * hides Vivo T5; searching Vivo T5 never hides OPPO A6 / A6s / A6x).
     * Never returns true for the exact searched model itself.
     */
    fun isSiblingVariantOfQuery(candidate: ModelKey, query: ModelKey): Boolean {
        if (!candidate.isValid || !query.isValid) return false
        if (isExactMatch(candidate, query)) return false
        if (candidate.brand != null && query.brand != null && candidate.brand != query.brand) {
            return false
        }
        val candBase = extractBaseModel(candidate.model)
        val queryBase = extractBaseModel(query.model)
        if (candBase.isEmpty() || queryBase.isEmpty()) return false
        return candBase == queryBase
    }

    /**
     * Returns true when [candidateRaw] is a sibling variant of [queryRaw] that should be hidden
     * from search results.
     */
    fun isSiblingVariantOfQuery(
        candidateRaw: String,
        queryRaw: String,
        candidateInheritedBrand: String? = null
    ): Boolean {
        val qKey = parseKey(queryRaw)
        if (!qKey.isValid) return false
        val cKey = parseKey(candidateRaw, inheritedBrand = candidateInheritedBrand)
        return isSiblingVariantOfQuery(cKey, qKey)
    }

    /**
     * Returns a view-only copy of [product] with clean display names and sibling variants of
     * [queryKey] hidden. Never mutates saved server data.
     */
    fun toFilteredMeiboProductView(product: ProductItem, queryKey: ModelKey): ProductItem {
        val visibleModels = extractMeiboGroupModels(product)
            .filterNot { isSiblingVariantOfQuery(it.key, queryKey) }
            .map { it.displayName }
        return product.copy(mobiles = visibleModels)
    }

    /**
     * Returns a view-only copy of [group] with clean display names and sibling variants of
     * [queryKey] hidden. Never mutates saved server data.
     */
    fun toFilteredNeMinuteGroupView(group: DeviceGroup, queryKey: ModelKey): DeviceGroup {
        val visibleModels = extractNeMinuteGroupModels(group)
            .filterNot { isSiblingVariantOfQuery(it.key, queryKey) }
            .map { it.displayName }
        return group.copy(devices = visibleModels)
    }

    /**
     * Exact match check:
     * Model keys MUST be strictly equal, and brands MUST be equal when both are known.
     */
    fun isExactMatch(candidate: ModelKey, query: ModelKey): Boolean {
        if (!candidate.isValid || !query.isValid) return false
        if (candidate.model != query.model) return false
        if (candidate.brand != null && query.brand != null && candidate.brand != query.brand) {
            return false
        }
        return true
    }

    /**
     * Shared exact match helper for two raw model strings (used by UI chips & tests).
     */
    fun isExactMatch(
        candidateRaw: String,
        queryRaw: String,
        candidateInheritedBrand: String? = null
    ): Boolean {
        val qKey = parseKey(queryRaw)
        if (!qKey.isValid) return false
        val cKey = parseKey(candidateRaw, inheritedBrand = candidateInheritedBrand)
        return isExactMatch(cKey, qKey)
    }

    /**
     * Checks whether a single raw catalog line contains at least one exact match for [queryRaw].
     */
    fun doesEntryLineMatchQuery(
        entryLine: String,
        queryRaw: String,
        clearEntryBrand: String? = null
    ): Boolean {
        val qKey = parseKey(queryRaw)
        if (!qKey.isValid) return false
        val parsed = parseEntryModels(
            rawLines = listOf(entryLine),
            explicitClearBrand = clearEntryBrand
        )
        return parsed.any { isExactMatch(it.key, qKey) }
    }

    /**
     * Parses a list of raw catalog lines belonging to ONE glass group into individual
     * [ParsedModel] items.
     *
     * Brand inheritance rules (strictly grounded in real Meibo & NE-Minute catalog lists):
     * 1. Within a comma-separated line (e.g. `"OPPO A6, A6 Pro"`), a short unbranded model
     *    inherits the preceding brand on that line.
     * 2. Across adjacent lines in the same glass group (e.g. Meibo's `"OP A6X(INDIA)"`,
     *    `"A6 PRO(INDIA)"`, `"A6T PRO 4G"`, `"A6T 4G"`, `"A6 4G"`, `"A6S 4G"`), an unbranded
     *    model inherits the immediately preceding branded series' brand when it shares the
     *    same model family stem (e.g. `a6` for `A6X` / `A6 Pro` / `A6T` / `A6` / `A6S`).
     *    Unrelated series (e.g. `"T5X"` after `"REALME C85"`) do NOT inherit the wrong brand.
     * 3. If all explicitly branded models in the glass group share ONE unambiguous brand,
     *    short unbranded models in that group inherit that single brand.
     */
    fun parseEntryModels(
        rawLines: List<String>,
        explicitClearBrand: String? = null
    ): List<ParsedModel> {
        if (rawLines.isEmpty()) return emptyList()

        val repairedLines = repairBrokenBracketLines(rawLines)

        data class Draft(
            val key: ModelKey,
            val hadInheritedOrExplicitBrand: Boolean
        )

        val drafts = ArrayList<Draft>(repairedLines.size + 4)
        val distinctEntryBrands = HashSet<String>()

        var lastSeriesBrand: String? = null
        var lastSeriesFamily: String? = null

        for (rawLine in repairedLines) {
            val segments = splitEntry(rawLine)
            var activeLineBrand: String? = null

            for (seg in segments) {
                if (hasUnmatchedClosingBracket(seg) || isGlassCodeOrNonModel(seg)) continue
                val directKey = parseKey(seg)
                if (!directKey.isValid) continue

                val familyStem = extractModelFamilyStem(directKey.model)

                if (directKey.brand != null) {
                    activeLineBrand = directKey.brand
                    distinctEntryBrands.add(directKey.brand)
                    lastSeriesBrand = directKey.brand
                    lastSeriesFamily = familyStem
                    drafts.add(Draft(key = directKey, hadInheritedOrExplicitBrand = true))
                } else if (activeLineBrand != null && isShortUnbrandedModel(directKey.model)) {
                    val inheritedKey = directKey.copy(brand = activeLineBrand)
                    lastSeriesBrand = activeLineBrand
                    if (familyStem != null) lastSeriesFamily = familyStem
                    drafts.add(Draft(key = inheritedKey, hadInheritedOrExplicitBrand = true))
                } else if (
                    lastSeriesBrand != null &&
                    lastSeriesFamily != null &&
                    familyStem != null &&
                    familyStem == lastSeriesFamily &&
                    isShortUnbrandedModel(directKey.model)
                ) {
                    val inheritedKey = directKey.copy(brand = lastSeriesBrand)
                    drafts.add(Draft(key = inheritedKey, hadInheritedOrExplicitBrand = true))
                } else {
                    // Break series carry-over when an unrelated unbranded model appears
                    lastSeriesBrand = null
                    lastSeriesFamily = null
                    drafts.add(Draft(key = directKey, hadInheritedOrExplicitBrand = false))
                }
            }
        }

        val normalizedExplicitBrand = explicitClearBrand?.let { extractStandaloneBrand(it) }
        val singleClearBrand: String? = when {
            distinctEntryBrands.size == 1 -> {
                val found = distinctEntryBrands.first()
                if (normalizedExplicitBrand == null || normalizedExplicitBrand == found) found else null
            }
            distinctEntryBrands.isEmpty() -> normalizedExplicitBrand
            else -> null
        }

        val result = ArrayList<ParsedModel>(drafts.size)
        val seenKeys = HashSet<ModelKey>()
        for (draft in drafts) {
            val finalKey = if (
                !draft.hadInheritedOrExplicitBrand &&
                singleClearBrand != null &&
                isShortUnbrandedModel(draft.key.model)
            ) {
                draft.key.copy(brand = singleClearBrand)
            } else {
                draft.key
            }

            if (finalKey.isValid && seenKeys.add(finalKey)) {
                result.add(
                    ParsedModel(
                        displayName = formatModelDisplay(finalKey),
                        key = finalKey
                    )
                )
            }
        }
        return result
    }

    /**
     * Infers a single unambiguous brand across a list of raw device lines, or returns null
     * if zero or multiple brands are present.
     */
    fun inferClearSingleBrand(rawLines: List<String>, fallbackTitle: String? = null): String? {
        val brands = HashSet<String>()
        for (line in repairBrokenBracketLines(rawLines)) {
            for (seg in splitEntry(line)) {
                val k = parseKey(seg)
                if (k.brand != null) brands.add(k.brand)
            }
        }
        if (brands.size == 1) return brands.first()
        if (brands.size > 1) return null
        return fallbackTitle?.let { extractStandaloneBrand(it) }
    }

    /**
     * Extracts the Meibo glass code (e.g. `AG-OP21`, `P-OP21`, `F-Vi11`, `V-Vi06`)
     * for provenance logging.
     */
    fun extractMeiboGlassCode(product: ProductItem): String {
        val titleCode = product.title.trim()
        if (titleCode.isNotEmpty()) return titleCode
        val goodsCode = product.goodsNo.trim()
        if (goodsCode.isNotEmpty()) return goodsCode
        return product.id.ifBlank { "UNKNOWN" }
    }

    /**
     * Extracts the NE-Minute glass code (e.g. `F467`, `K746`, `F501`) from a [DeviceGroup]
     * header such as `"F467 （MODEL CODE）"` or `"Model code: V-T5"`.
     */
    fun extractNeMinuteGlassCode(group: DeviceGroup): String {
        val cleaned = MODEL_CODE_HEADER_REGEX.replace(group.groupName, "")
            .trim()
            .trim(':', '：', '-', '(', ')', '（', '）')
            .trim()
        return cleaned.ifEmpty { group.groupName.trim().ifEmpty { "UNKNOWN" } }
    }

    /**
     * Extracts all normalized models belonging to one Meibo glass group ([ProductItem]).
     *
     * CRITICAL: Meibo `product.title` is ALWAYS a glass code (`AG-OP21`, `P-OP21`, `F-Vi11`,
     * `V-Vi06`), NEVER a phone model — so we parse ONLY `product.mobiles`.
     */
    fun extractMeiboGroupModels(product: ProductItem): List<ParsedModel> {
        if (product.mobiles.isEmpty()) return emptyList()
        val categoryBrand = extractStandaloneBrand(product.categoryTitle)
        return parseEntryModels(rawLines = product.mobiles, explicitClearBrand = categoryBrand)
    }

    /**
     * Extracts all normalized models belonging to one NE-Minute glass group ([DeviceGroup]).
     */
    fun extractNeMinuteGroupModels(group: DeviceGroup): List<ParsedModel> {
        return parseEntryModels(rawLines = group.devices, explicitClearBrand = null)
    }

    /**
     * Shared Meibo catalog filter: shows a Meibo glass group ONLY if at least one of its
     * normalized model keys is an exact match for [query], and hides sibling variants of
     * [query] in the returned view copy without touching saved server data.
     */
    fun filterMeiboProducts(products: List<ProductItem>, query: String): List<ProductItem> {
        val qKey = parseKey(query)
        if (!qKey.isValid) return emptyList()
        return products.mapNotNull { product ->
            val entries = extractMeiboGroupModels(product)
            if (entries.any { isExactMatch(it.key, qKey) }) {
                val visibleModels = entries
                    .filterNot { isSiblingVariantOfQuery(it.key, qKey) }
                    .map { it.displayName }
                product.copy(mobiles = visibleModels)
            } else {
                null
            }
        }
    }

    /**
     * Shared NE-Minute catalog filter: keeps ONLY glass groups ([DeviceGroup]) where at least
     * one model key is an exact match for [query], hides sibling variants of [query] in the
     * returned view copy without touching saved server data, and returns ONLY items with >= 1 matched group.
     */
    fun filterNeMinuteItems(items: List<NEMinuteItem>, query: String): List<NEMinuteItem> {
        val qKey = parseKey(query)
        if (!qKey.isValid) return emptyList()

        val matchedItems = ArrayList<NEMinuteItem>()
        for (item in items) {
            val groups = if (item.deviceGroups.isNotEmpty()) {
                item.deviceGroups
            } else if (item.compatibleDevices.isNotEmpty()) {
                listOf(DeviceGroup(groupName = "General", devices = item.compatibleDevices))
            } else {
                emptyList()
            }

            val matchedGroups = groups.mapNotNull { group ->
                val entries = extractNeMinuteGroupModels(group)
                if (entries.any { isExactMatch(it.key, qKey) }) {
                    val visibleModels = entries
                        .filterNot { isSiblingVariantOfQuery(it.key, qKey) }
                        .map { it.displayName }
                    group.copy(devices = visibleModels)
                } else {
                    null
                }
            }
            if (matchedGroups.isNotEmpty()) {
                matchedItems.add(
                    item.copy(
                        deviceGroups = matchedGroups,
                        compatibleDevices = matchedGroups.flatMap { it.devices }.distinct()
                    )
                )
            }
        }
        return matchedItems
    }

    /**
     * Builds the clean search keyword to send to remote Meibo / NE-Minute API endpoints.
     */
    fun buildApiKeyword(rawQuery: String): String {
        val key = parseKey(rawQuery)
        if (!key.isValid) return rawQuery.trim()
        return if (key.brand != null) "${key.brand} ${key.model}" else key.model
    }

    fun formatBrandDisplay(brand: String?): String = when (brand?.lowercase(Locale.ROOT)) {
        null, "" -> ""
        "oppo" -> "OPPO"
        "poco" -> "POCO"
        "iqoo" -> "iQOO"
        "htc" -> "HTC"
        "zte" -> "ZTE"
        "tcl" -> "TCL"
        "hmd" -> "HMD"
        "cmf" -> "CMF"
        "lg" -> "LG"
        "oneplus" -> "OnePlus"
        else -> brand.replaceFirstChar { it.uppercase(Locale.ROOT) }
    }

    /**
     * Produces a clean, consistent human-readable model label from a normalized [ModelKey],
     * e.g. `ModelKey("oppo", "a6 pro")` -> `"OPPO A6 Pro"`,
     * `ModelKey("oneplus", "n6")` -> `"OnePlus N6"`,
     * `ModelKey("iqoo", "z11x")` -> `"iQOO Z11X"`.
     */
    fun formatModelDisplay(key: ModelKey): String {
        if (!key.isValid) return ""
        val formattedTokens = key.model.split(' ').filter { it.isNotEmpty() }.map { token ->
            formatModelToken(token)
        }
        val modelPart = formattedTokens.joinToString(" ")
        val brand = key.brand
        if (brand.isNullOrBlank()) return modelPart

        val brandDisplay = formatBrandDisplay(brand)
        val firstLower = key.model.substringBefore(' ').lowercase(Locale.ROOT)
        // Avoid duplicating "Apple iPhone" -> "iPhone" or "Google Pixel" -> "Pixel" only if desired;
        // keep "Realme Narzo 90X", "iPhone 15", "Google Pixel 9" natural and clean.
        return when {
            brand == "apple" && (firstLower == "iphone" || firstLower == "ipad") -> modelPart
            else -> "$brandDisplay $modelPart"
        }
    }

    private fun formatModelToken(token: String): String {
        val lower = token.lowercase(Locale.ROOT)
        TITLE_CASE_MODEL_WORDS[lower]?.let { return it }
        if (lower in UPPERCASE_MODEL_WORDS) return lower.uppercase(Locale.ROOT)
        // Alphanumeric model codes like "t5", "t5x", "a6x", "y500s", "y500i", "z11xa", "p4r", "n6"
        if (lower.any { it.isDigit() }) {
            // Preserve lowercase trailing 'i' in names like "Y500i" if digit precedes a single 'i'?
            // Standard uppercase model code (e.g. T5, T5X, A6X, Y500I, Z11X, N6) is crisp and uniform.
            return lower.uppercase(Locale.ROOT)
        }
        return if (lower.length <= 2) {
            lower.uppercase(Locale.ROOT)
        } else {
            lower.replaceFirstChar { it.uppercase(Locale.ROOT) }
        }
    }

    private fun translateChineseBrands(raw: String): String {
        var hasCjk = false
        for (ch in raw) {
            if (ch in '\u4E00'..'\u9FFF' || ch in '\u3400'..'\u4DBF') {
                hasCjk = true
                break
            }
        }
        if (!hasCjk) return raw
        var text = raw
        for ((cn, en) in CHINESE_BRAND_REPLACEMENTS) {
            if (text.contains(cn)) {
                text = text.replace(cn, en)
            }
        }
        val sb = StringBuilder(text.length)
        for (ch in text) {
            if (ch in '\u4E00'..'\u9FFF' || ch in '\u3400'..'\u4DBF' || ch in '\u3000'..'\u303F') {
                sb.append(' ')
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun stripBracketText(raw: String): String {
        val sb = StringBuilder(raw.length)
        var depth = 0
        for (ch in raw) {
            when {
                isOpenBracket(ch) -> {
                    if (depth == 0) sb.append(' ')
                    depth++
                }
                isCloseBracket(ch) -> {
                    if (depth > 0) depth--
                }
                depth == 0 -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun normalizeLowerCollapseAndRemoveNetwork(raw: String): String {
        val lowered = raw.lowercase(Locale.ROOT).replace('／', '/')
        val rawTokens = lowered.split(' ', '\t', '\n', '\r').filter { it.isNotEmpty() }
        if (rawTokens.isEmpty()) return ""

        val out = ArrayList<String>(rawTokens.size)
        var i = 0
        while (i < rawTokens.size) {
            val tok = rawTokens[i].trim('.', ':', ';', '-', '_')
            if (tok.isEmpty()) {
                i++
                continue
            }

            // Drop spaced "4g / 5g" or "5g / 4g"
            if ((tok == "4g" || tok == "5g") &&
                i + 2 < rawTokens.size &&
                rawTokens[i + 1] == "/" &&
                (rawTokens[i + 2].trim('.', ':', ';', '-', '_') == "4g" ||
                    rawTokens[i + 2].trim('.', ':', ';', '-', '_') == "5g")
            ) {
                i += 3
                continue
            }

            // Drop standalone "4g", "5g", "4g/5g", "5g/4g"
            if (tok == "4g" || tok == "5g" || tok == "4g/5g" || tok == "5g/4g") {
                i++
                continue
            }

            // Strip hyphenated trailing network tag like "t5-5g" or "t5-4g/5g"
            val strippedHyphen = stripTrailingNetworkHyphen(tok)
            if (strippedHyphen.isNotEmpty()) {
                out.add(strippedHyphen)
            }
            i++
        }
        return out.joinToString(" ")
    }

    private fun stripTrailingNetworkHyphen(token: String): String {
        val suffixes = arrayOf("-4g/5g", "-5g/4g", "-5g", "-4g")
        for (suffix in suffixes) {
            if (token.length > suffix.length && token.endsWith(suffix)) {
                return token.substring(0, token.length - suffix.length)
            }
        }
        return token
    }

    private fun separateBrandAndModel(tokens: List<String>): Pair<String?, List<String>> {
        if (tokens.size >= 3) {
            val pair = tokens[0] to tokens[1]
            val compound = COMPOUND_BRAND_PAIRS[pair]
            if (compound != null) {
                val (brand, keepSecond) = compound
                val remainder = if (keepSecond) tokens.drop(1) else tokens.drop(2)
                return brand to remainder
            }
        }

        if (tokens.size >= 2) {
            val first = tokens[0]
            when (first) {
                "1+" -> return "oneplus" to tokens.drop(1)
                "op" -> return "oppo" to tokens.drop(1)
                "vi" -> return "vivo" to tokens.drop(1)
                "sam", "galaxy" -> return "samsung" to tokens.drop(1)
                "moto", "mt" -> return "motorola" to tokens.drop(1)
                "mi" -> return "xiaomi" to tokens.drop(1)
                "narzo" -> return "realme" to tokens
                "iphone", "ipad" -> return "apple" to tokens
                "pixel" -> return "google" to tokens
            }
            if (first in KNOWN_SINGLE_BRANDS) {
                return first to tokens.drop(1)
            }
        }

        return null to tokens
    }

    private fun extractStandaloneBrand(raw: String): String? {
        val cleaned = normalizeLowerCollapseAndRemoveNetwork(stripBracketText(translateChineseBrands(raw)))
        if (cleaned.isEmpty()) return null
        val tokens = cleaned.split(' ').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null
        if (tokens.size >= 2) {
            COMPOUND_BRAND_PAIRS[tokens[0] to tokens[1]]?.let { return it.first }
        }
        val first = tokens[0]
        return when (first) {
            "1+" -> "oneplus"
            "op" -> "oppo"
            "vi" -> "vivo"
            "sam", "galaxy" -> "samsung"
            "moto", "mt" -> "motorola"
            "mi" -> "xiaomi"
            "narzo" -> "realme"
            "iphone", "ipad" -> "apple"
            "pixel" -> "google"
            in KNOWN_SINGLE_BRANDS -> first
            else -> null
        }
    }

    /**
     * Extracts the leading series family stem from a normalized model name so related entries
     * listed directly beneath a branded model inherit its brand:
     * - `"a6x"` -> `"a6"`, `"a6 pro"` -> `"a6"`, `"a6t pro"` -> `"a6"`, `"a6s"` -> `"a6"`
     * - `"k14"` -> `"k14"`, `"k14x"` -> `"k14"`
     * - `"c85"` -> `"c85"`, `"t5x"` -> `"t5"` (different stems -> never mis-branded!)
     */
    private fun extractModelFamilyStem(normalizedModel: String): String? {
        val first = normalizedModel.substringBefore(' ').trim()
        if (first.isEmpty()) return null
        var idx = 0
        while (idx < first.length && first[idx].isLetter()) idx++
        val letterCount = idx
        while (idx < first.length && first[idx].isDigit()) idx++
        val digitCount = idx - letterCount
        if (letterCount in 1..4 && digitCount in 1..3) {
            return first.substring(0, idx)
        }
        return null
    }

    private fun isShortUnbrandedModel(model: String): Boolean {
        if (model.isEmpty() || model.length > 24) return false
        val tokens = model.split(' ')
        if (tokens.size > 3) return false
        return model.any { it.isDigit() }
    }

    private fun isValidModelName(model: String, resolvedBrand: String?): Boolean {
        if (model.isEmpty()) return false
        if (model in NON_MODEL_LABELS) return false
        // Reject pure single-character fragments ("1", "a", "+")
        if (model.length == 1 && resolvedBrand == null) return false
        // Reject bare numbers without a brand ("1", "15", "5")
        if (resolvedBrand == null && model.all { it.isDigit() }) return false
        // Reject standalone short alphabetic fragments without brand & without any digit ("pk", "in", "ag")
        if (resolvedBrand == null && model.length <= 3 && model.none { it.isDigit() }) return false
        return true
    }

    /**
     * Rejects glass mold codes (`P-OP21`, `AG-OP21`, `F-Vi11`, `V-Vi06`, `W-Vi13`, `H-OP04`),
     * NE-Minute group headers (`F467 (MODEL CODE)`, `Special Glue`), and standalone network/region
     * fragments (`5G`, `4G`, `1`, `pk`).
     */
    fun isGlassCodeOrNonModel(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return true
        val lower = trimmed.lowercase(Locale.ROOT)
        if (lower.contains("model code") || lower.contains("special glue")) return true

        val compact = trimmed.replace(" ", "")
        if (GLASS_MOLD_CODE_REGEX.matches(compact)) {
            val prefixLower = compact.substringBefore('-').lowercase(Locale.ROOT)
            if (prefixLower !in KNOWN_SINGLE_BRANDS) {
                return true
            }
        }
        if (MULTI_SEGMENT_SKU_REGEX.matches(compact)) {
            val prefixLower = compact.substringBefore('-').lowercase(Locale.ROOT)
            if (prefixLower !in KNOWN_SINGLE_BRANDS) {
                return true
            }
        }
        return false
    }
}
