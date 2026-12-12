package com.glassfinderpro.aakif

import java.util.Locale

/**
 * Single shared exact model parser & matcher used everywhere:
 * - Compatible Models
 * - Meibo catalog
 * - NE-Minute catalog
 * - Result chip highlighting
 *
 * Rules:
 * 1. Split each catalog entry into individual models using commas, "/", or "+" ONLY outside brackets.
 *    Never split "4G/5G" (or "5G/4G") or bracketed regions like "(in/pk)".
 * 2. Build a normalized [ModelKey] for each model:
 *    - lowercase
 *    - remove bracket text
 *    - remove 4G/5G tokens
 *    - collapse spaces
 *    - separate brand from model name
 *    - inherit brand for short brandless names (e.g. "A6x" in "Oppo A6 / A6x") ONLY when
 *      that catalog entry clearly specifies an unambiguous brand.
 * 3. Build the exact same [ModelKey] from the user's searched model.
 * 4. Match strictly by exact equality: candidate.model == query.model, and brands must be equal
 *    whenever both are known. ZERO contains, startsWith, regex partial matching, or similarity score.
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
        "galaxy", "moto", "mt", "mi", "iphone", "ipad", "pixel"
    )

    private val COMPOUND_BRAND_PAIRS: Map<Pair<String, String>, Pair<String, Boolean>> = mapOf(
        // (first, second) -> (canonicalBrand, keepSecondTokenInModel)
        ("nothing" to "cmf") to ("cmf" to false),
        ("xiaomi" to "redmi") to ("redmi" to false),
        ("xiaomi" to "poco") to ("poco" to false),
        ("vivo" to "iqoo") to ("iqoo" to false),
        ("oppo" to "realme") to ("realme" to false),
        ("huawei" to "honor") to ("honor" to false),
        ("samsung" to "galaxy") to ("samsung" to false),
        ("motorola" to "moto") to ("motorola" to false),
        ("hmd" to "global") to ("hmd" to false),
        ("sony" to "ericsson") to ("sony" to false),
        ("apple" to "iphone") to ("apple" to true),
        ("apple" to "ipad") to ("apple" to true),
        ("google" to "pixel") to ("google" to true)
    )

    private val GLASS_TITLE_NOISE_WORDS: Set<String> = setOf(
        "tempered", "glass", "screen", "protector", "guard", "film",
        "hydrogel", "privacy", "matte", "clear", "hd", "uv", "esd",
        "og", "super", "superd", "borderless", "ceramic", "nano",
        "glue", "full", "curved", "flat", "original", "premium",
        "2.5d", "3d", "5d", "6d", "9d", "11d", "21d", "for", "fits",
        "compatible", "with", "prince", "bdl", "300c"
    )

    private val NON_MODEL_LABELS: Set<String> = setOf(
        "general", "universal", "notch", "universal notch",
        "glass", "tempered glass", "special glue", "model code", "for"
    )

    private fun isOpenBracket(c: Char): Boolean =
        c == '(' || c == '[' || c == '{' || c == '（' || c == '【'

    private fun isCloseBracket(c: Char): Boolean =
        c == ')' || c == ']' || c == '}' || c == '）' || c == '】'

    /**
     * Step 1: Splits a raw catalog entry into individual model strings using commas, "/", or "+"
     * ONLY outside brackets. Never splits "4G/5G" (or "5G/4G") or bracketed regions like "(in/pk)".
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
                ',', '、', '，', ';', '\n', '\r' -> {
                    flushPart(current, out)
                }
                '/', '／' -> {
                    if (isNetworkBandSlash(input, i)) {
                        current.append(ch)
                    } else {
                        flushPart(current, out)
                    }
                }
                '+' -> {
                    if (isModelNamePlusSuffix(input, i)) {
                        current.append(ch)
                    } else {
                        flushPart(current, out)
                    }
                }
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
     * Returns true when '/' at [index] joins 4G and 5G (e.g. "4G/5G", "5G/4G", "4G / 5G").
     */
    private fun isNetworkBandSlash(text: String, index: Int): Boolean {
        var leftEnd = index - 1
        while (leftEnd >= 0 && text[leftEnd].isWhitespace()) leftEnd--
        var leftStart = leftEnd
        while (leftStart >= 0 && text[leftStart].isLetterOrDigit()) leftStart--
        val leftWord = if (leftEnd > leftStart) {
            text.substring(leftStart + 1, leftEnd + 1).lowercase(Locale.ROOT)
        } else {
            ""
        }

        var rightStart = index + 1
        while (rightStart < text.length && text[rightStart].isWhitespace()) rightStart++
        var rightEnd = rightStart
        while (rightEnd < text.length && text[rightEnd].isLetterOrDigit()) rightEnd++
        val rightWord = if (rightEnd > rightStart) {
            text.substring(rightStart, rightEnd).lowercase(Locale.ROOT)
        } else {
            ""
        }

        return (leftWord == "4g" && rightWord == "5g") ||
            (leftWord == "5g" && rightWord == "4g")
    }

    /**
     * Returns true when '+' at [index] is part of a model name (e.g. "S24+", "Note 13 Pro+",
     * "S24+ 5G", "S24+ (Global)", "S24+, S23+", "S24+ + S23+"), rather than a separator between
     * two models (e.g. "Vivo T5 + T5x", "Oppo A6+A6x").
     */
    private fun isModelNamePlusSuffix(text: String, index: Int): Boolean {
        val hasSpaceBefore = index == 0 || text[index - 1].isWhitespace()

        var nextIdx = index + 1
        while (nextIdx < text.length && text[nextIdx].isWhitespace()) nextIdx++

        // '+' at the very end is always a model suffix (e.g. "Galaxy S24+")
        if (nextIdx >= text.length) return true

        val nextNonSpace = text[nextIdx]
        // Followed by another delimiter or bracket -> model suffix (e.g. "S24+, S25+", "S24+ / S25", "S24+ + S23+", "S24+ (5G)")
        if (nextNonSpace == ',' || nextNonSpace == '、' || nextNonSpace == '，' ||
            nextNonSpace == ';' || nextNonSpace == '/' || nextNonSpace == '／' ||
            nextNonSpace == '+' || isOpenBracket(nextNonSpace) || isCloseBracket(nextNonSpace)
        ) {
            return true
        }

        // If preceded by space ("A6 + A6x"), it's a separator between two models
        if (hasSpaceBefore) return false

        // No space before '+': check if next token is a network suffix like "5G" or "4G/5G" (e.g. "S24+ 5G")
        var wordEnd = nextIdx
        while (wordEnd < text.length && (text[wordEnd].isLetterOrDigit() || text[wordEnd] == '/')) {
            wordEnd++
        }
        val nextWord = text.substring(nextIdx, wordEnd).lowercase(Locale.ROOT)
        return nextWord == "4g" || nextWord == "5g" || nextWord == "4g/5g" || nextWord == "5g/4g"
    }

    /**
     * Step 2 & 3: Builds a normalized [ModelKey] from any single model name or search query:
     * lowercase, remove bracket text, remove 4G/5G, collapse spaces, separate brand from model name.
     */
    fun parseKey(raw: String, inheritedBrand: String? = null): ModelKey {
        val noBrackets = stripBracketText(translateChineseBrands(raw))
        val cleaned = normalizeLowerCollapseAndRemoveNetwork(noBrackets)
        if (cleaned.isEmpty()) return ModelKey(brand = null, model = "")

        val tokens = cleaned.split(' ').filter { it.isNotEmpty() }.toMutableList()
        // Drop a leading "for" if present (e.g. "for Vivo T5")
        if (tokens.size >= 2 && tokens[0] == "for") {
            tokens.removeAt(0)
        }
        if (tokens.isEmpty()) return ModelKey(brand = null, model = "")

        // Handle hyphen-joined leading brand (e.g. "vivo-t5" -> ["vivo", "t5"])
        val firstToken = tokens[0]
        val hyphenIdx = firstToken.indexOf('-')
        if (hyphenIdx > 0 && hyphenIdx < firstToken.length - 1) {
            val leftPart = firstToken.substring(0, hyphenIdx)
            val rightPart = firstToken.substring(hyphenIdx + 1)
            if (leftPart in KNOWN_SINGLE_BRANDS && rightPart.isNotEmpty()) {
                tokens[0] = leftPart
                tokens.add(1, rightPart)
            }
        }

        val (detectedBrand, modelTokens) = separateBrandAndModel(tokens)
        val model = modelTokens.joinToString(" ").trim()
        if (model.isEmpty() || model in NON_MODEL_LABELS) {
            return ModelKey(brand = null, model = "")
        }

        val finalBrand = detectedBrand ?: inheritedBrand?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
        return ModelKey(brand = finalBrand, model = model)
    }

    /**
     * Step 4: Exact match check.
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
     * Checks whether a single raw catalog line (which may contain multiple models separated by
     * commas, "/", or "+" outside brackets) contains at least one exact match for [queryRaw].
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
     * Parses a list of raw catalog lines belonging to ONE glass group / card into individual
     * [ParsedModel] items.
     *
     * Brand inheritance rule:
     * - Within a slash/comma/plus-separated entry (e.g. "Oppo A6 / A6x"), a short brandless name
     *   takes the brand of the preceding model in that same entry ("oppo").
     * - Across lines of the same glass group (e.g. ["Oppo A6", "A6x"]), a brandless name inherits
     *   the brand ONLY when all branded entries in that group (plus [explicitClearBrand] if given)
     *   agree on ONE single unambiguous brand.
     */
    fun parseEntryModels(
        rawLines: List<String>,
        explicitClearBrand: String? = null
    ): List<ParsedModel> {
        if (rawLines.isEmpty()) return emptyList()

        data class Draft(
            val displayName: String,
            val key: ModelKey,
            val hadExplicitOrLineBrand: Boolean
        )

        val drafts = ArrayList<Draft>(rawLines.size + 4)
        val distinctEntryBrands = HashSet<String>()

        for (rawLine in rawLines) {
            val segments = splitEntry(rawLine)
            var activeLineBrand: String? = null
            for (seg in segments) {
                if (isInternalMoldSkuCode(seg)) continue
                val directKey = parseKey(seg)
                if (!directKey.isValid) continue

                if (directKey.brand != null) {
                    activeLineBrand = directKey.brand
                    distinctEntryBrands.add(directKey.brand)
                    drafts.add(
                        Draft(
                            displayName = cleanDisplayLabel(seg, brandPrefix = null),
                            key = directKey,
                            hadExplicitOrLineBrand = true
                        )
                    )
                } else if (activeLineBrand != null && isShortUnbrandedModel(directKey.model)) {
                    val inheritedKey = directKey.copy(brand = activeLineBrand)
                    drafts.add(
                        Draft(
                            displayName = cleanDisplayLabel(seg, brandPrefix = activeLineBrand),
                            key = inheritedKey,
                            hadExplicitOrLineBrand = true
                        )
                    )
                } else {
                    drafts.add(
                        Draft(
                            displayName = cleanDisplayLabel(seg, brandPrefix = null),
                            key = directKey,
                            hadExplicitOrLineBrand = false
                        )
                    )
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
            val finalKey = if (!draft.hadExplicitOrLineBrand &&
                singleClearBrand != null &&
                isShortUnbrandedModel(draft.key.model)
            ) {
                draft.key.copy(brand = singleClearBrand)
            } else {
                draft.key
            }

            val finalDisplay = if (!draft.hadExplicitOrLineBrand &&
                finalKey.brand != null &&
                draft.key.brand == null
            ) {
                cleanDisplayLabel(draft.displayName, brandPrefix = finalKey.brand)
            } else {
                draft.displayName
            }

            if (finalKey.isValid && seenKeys.add(finalKey)) {
                result.add(ParsedModel(displayName = finalDisplay, key = finalKey))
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
        for (line in rawLines) {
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
     * Extracts all normalized models belonging to one Meibo glass group ([ProductItem]).
     */
    fun extractMeiboGroupModels(product: ProductItem): List<ParsedModel> {
        val categoryBrand = extractStandaloneBrand(product.categoryTitle)
        val cleanedTitle = stripLeadingSkuAndGlassNoise(product.title)
        val titleBrand = if (cleanedTitle.isNotEmpty()) {
            inferClearSingleBrand(listOf(cleanedTitle))
        } else {
            null
        }
        val clearBrand = when {
            titleBrand != null && categoryBrand != null && titleBrand != categoryBrand -> null
            else -> titleBrand ?: categoryBrand
        }

        val lines = ArrayList<String>(product.mobiles.size + 1)
        lines.addAll(product.mobiles)
        if (cleanedTitle.isNotEmpty()) {
            lines.add(cleanedTitle)
        }
        return parseEntryModels(rawLines = lines, explicitClearBrand = clearBrand)
    }

    /**
     * Extracts all normalized models belonging to one NE-Minute glass group ([DeviceGroup]).
     * Never pulls in unrelated titles from sibling groups.
     */
    fun extractNeMinuteGroupModels(group: DeviceGroup): List<ParsedModel> {
        return parseEntryModels(rawLines = group.devices, explicitClearBrand = null)
    }

    /**
     * Shared Meibo catalog filter: shows a Meibo glass group ONLY if at least one of its
     * normalized model keys is an exact match for [query].
     */
    fun filterMeiboProducts(products: List<ProductItem>, query: String): List<ProductItem> {
        val qKey = parseKey(query)
        if (!qKey.isValid) return emptyList()
        return products.filter { product ->
            extractMeiboGroupModels(product).any { isExactMatch(it.key, qKey) }
        }
    }

    /**
     * Shared NE-Minute catalog filter: keeps ONLY glass groups ([DeviceGroup]) where at least
     * one model key is an exact match for [query], and returns ONLY items with >= 1 matched group.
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

            val matchedGroups = groups.filter { group ->
                extractNeMinuteGroupModels(group).any { isExactMatch(it.key, qKey) }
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
     * Builds the clean search keyword to send to remote Meibo / NE-Minute API endpoints
     * (removes brackets and 4G/5G so the server returns candidates, which are then strictly
     * filtered locally using [isExactMatch]).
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
                "galaxy" -> return "samsung" to tokens.drop(1)
                "moto", "mt" -> return "motorola" to tokens.drop(1)
                "mi" -> return "xiaomi" to tokens.drop(1)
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
            "galaxy" -> "samsung"
            "moto", "mt" -> "motorola"
            "mi" -> "xiaomi"
            "iphone", "ipad" -> "apple"
            "pixel" -> "google"
            in KNOWN_SINGLE_BRANDS -> first
            else -> null
        }
    }

    private fun isShortUnbrandedModel(model: String): Boolean {
        if (model.isEmpty() || model.length > 24) return false
        val tokens = model.split(' ')
        if (tokens.size > 3) return false
        return model.any { it.isDigit() }
    }

    private val KNOWN_SKU_PREFIXES: Set<String> = setOf(
        "ym", "ne", "bdl", "cla", "sku", "hd", "uv", "ag", "esd", "og", "fg", "mb"
    )

    private fun isInternalMoldSkuCode(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return true
        val parts = trimmed.split('-')
        if (parts.size in 2..4) {
            val prefix = parts[0]
            val prefixLower = prefix.lowercase(Locale.ROOT)
            val isKnownSkuPrefix = prefixLower in KNOWN_SKU_PREFIXES
            val isMultiSegmentSku = parts.size >= 3 && prefix.length in 2..4
            if ((isKnownSkuPrefix || isMultiSegmentSku) &&
                prefix.all { it.isLetter() } &&
                prefixLower !in KNOWN_SINGLE_BRANDS &&
                parts.drop(1).all { seg -> seg.length in 1..8 && seg.all { it.isLetterOrDigit() } } &&
                parts.drop(1).any { seg -> seg.any { it.isDigit() } }
            ) {
                return true
            }
        }
        return false
    }

    private fun stripLeadingSkuAndGlassNoise(title: String): String {
        val trimmed = translateChineseBrands(title).trim()
        if (trimmed.isEmpty()) return ""
        val parts = trimmed.split(' ').filter { it.isNotEmpty() }.toMutableList()
        while (parts.isNotEmpty() && isInternalMoldSkuCode(parts[0])) {
            parts.removeAt(0)
        }
        val filtered = parts.filterNot { word ->
            word.lowercase(Locale.ROOT).trim('(', ')', '[', ']', ',', '.', ':') in GLASS_TITLE_NOISE_WORDS
        }
        val joined = filtered.joinToString(" ").trim()
        return if (joined.any { it.isDigit() }) joined else ""
    }

    private fun cleanDisplayLabel(rawSegment: String, brandPrefix: String?): String {
        val noBrackets = stripBracketText(translateChineseBrands(rawSegment))
        val collapsed = noBrackets.trim().split(' ', '\t', '\n', '\r')
            .filter { it.isNotEmpty() }
            .joinToString(" ")
        if (collapsed.isEmpty()) return ""
        val prefixed = if (!brandPrefix.isNullOrBlank()) {
            "${formatBrandDisplay(brandPrefix)} $collapsed"
        } else {
            collapsed
        }
        return prefixed.trim()
    }
}
