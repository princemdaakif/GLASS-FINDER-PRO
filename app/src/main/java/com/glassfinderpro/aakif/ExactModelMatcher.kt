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

    enum class NetworkGen {
        UNSPECIFIED,
        G4,
        G5,
        BOTH_4G_5G
    }

    data class ModelKey(
        val brand: String?,
        val model: String,
        val network: NetworkGen = NetworkGen.UNSPECIFIED
    ) {
        val compactModel: String = toCompactToken(model)
        val compactFullKey: String = "${brand.orEmpty()}$compactModel"
        val isValid: Boolean
            get() = compactModel.isNotEmpty()
    }

    data class ParsedModel(
        val displayName: String,
        val key: ModelKey,
        val rawText: String = ""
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
        "four sided curved", "four-sided curved", "unlock fingerprint", "unlock fingerprint glue",
        "curved", "flat",
        "one minute products", "prince glass products", "company profile",
        "our customers", "our brand", "the company's news", "enterprise honor",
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
        "pro", "plus", "max", "lite", "fe", "ultra", "neo", "turbo", "power", "+"
    )

    private val VARIANT_SINGLE_LETTER_SUFFIXES: Set<Char> = setOf(
        'x', 's', 't', 'i', 'e'
    )

    private val VARIANT_ATTACHED_WORD_SUFFIXES: List<String> = listOf(
        "ultra", "turbo", "power", "plus", "lite", "pro", "max", "neo", "fe"
    )

    // Longest-first unambiguous brand prefixes that can be joined directly to a model name
    // without a space (e.g. "motog34", "redminote13pro", "1+12r", "vivot5", "samsunga54",
    // "samsunggalaxya54", "oneplus12r").
    // Triple = (prefix, canonicalBrand, keepPrefixInModel)
    private val UNSPACED_LEADING_BRAND_PREFIXES: List<Triple<String, String, Boolean>> = listOf(
        Triple("samsunggalaxy", "samsung", false),
        Triple("motorolamoto", "motorola", false),
        Triple("xiaomiredmi", "redmi", false),
        Triple("xiaomipoco", "poco", false),
        Triple("vivoiqoo", "iqoo", false),
        Triple("opporealme", "realme", false),
        Triple("huaweihonor", "honor", false),
        Triple("nothingcmf", "cmf", false),
        Triple("realmenarzo", "realme", true),
        Triple("appleiphone", "apple", true),
        Triple("appleipad", "apple", true),
        Triple("googlepixel", "google", true),
        Triple("blackberry", "blackberry", false),
        Triple("microsoft", "microsoft", false),
        Triple("motorola", "motorola", false),
        Triple("micromax", "micromax", false),
        Triple("samsung", "samsung", false),
        Triple("oneplus", "oneplus", false),
        Triple("infinix", "infinix", false),
        Triple("nothing", "nothing", false),
        Triple("alcatel", "alcatel", false),
        Triple("karbonn", "karbonn", false),
        Triple("xiaomi", "xiaomi", false),
        Triple("realme", "realme", false),
        Triple("huawei", "huawei", false),
        Triple("lenovo", "lenovo", false),
        Triple("gionee", "gionee", false),
        Triple("google", "google", false),
        Triple("galaxy", "samsung", false),
        Triple("iphone", "apple", true),
        Triple("redmi", "redmi", false),
        Triple("honor", "honor", false),
        Triple("nokia", "nokia", false),
        Triple("tecno", "tecno", false),
        Triple("nubia", "nubia", false),
        Triple("meizu", "meizu", false),
        Triple("sharp", "sharp", false),
        Triple("intex", "intex", false),
        Triple("apple", "apple", false),
        Triple("pixel", "google", true),
        Triple("narzo", "realme", true),
        Triple("moto", "motorola", false),
        Triple("vivo", "vivo", false),
        Triple("oppo", "oppo", false),
        Triple("poco", "poco", false),
        Triple("iqoo", "iqoo", false),
        Triple("lava", "lava", false),
        Triple("asus", "asus", false),
        Triple("sony", "sony", false),
        Triple("itel", "itel", false),
        Triple("ipad", "apple", true),
        Triple("hmd", "hmd", false),
        Triple("cmf", "cmf", false),
        Triple("htc", "htc", false),
        Triple("zte", "zte", false),
        Triple("tcl", "tcl", false),
        Triple("1+", "oneplus", false)
    )

    // Longest-first known words inside unspaced model tokens for clean display formatting
    // (e.g. "note13pro" -> "Note 13 Pro", "g34power" -> "G34 Power", "nordce4lite" -> "Nord CE 4 Lite").
    private val COMPACT_DISPLAY_MODEL_WORDS: List<String> = listOf(
        "phantom", "iphone", "stylus", "fusion", "active", "vision",
        "ultra", "power", "prime", "turbo", "smart", "spark", "camon",
        "narzo", "phone", "pixel", "magic", "youth", "style",
        "note", "plus", "lite", "mini", "nord", "reno", "find", "edge",
        "razr", "pova", "nova", "mate", "pura", "fold", "flip", "ipad",
        "play", "zero", "core", "zoom", "pure",
        "pro+", "pro", "max", "neo", "ace", "hot", "tab", "pad", "pop",
        "ce", "fe", "se", "gt"
    )

    /**
     * Converts any model/query text to a single compact comparison key:
     * lowercase, spaces and hyphens removed, and `'+'` preserved.
     */
    fun toCompactToken(raw: String): String {
        if (raw.isEmpty()) return ""
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            if (ch.isLetterOrDigit() || ch == '+') {
                sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString()
    }

    /**
     * Converts a typed search string or candidate phone label into a unified compact search key
     * for live & local autocomplete suggestions:
     * - Lowercase, removes spaces and hyphens, keeps `'+'`
     * - Normalizes leading brand short forms (`moto` -> `motorola`, `1+` / `one plus` -> `oneplus`)
     * - Strips optional `"galaxy"` after `"samsung"` and optional `"moto"` after `"motorola"`
     *
     * Examples:
     * - `"motog3"` -> `"motorolag3"`, matching `"Motorola G34"` (`"motorolag34"`)
     * - `"1+12"` / `"one plus 12"` -> `"oneplus12"`, matching `"OnePlus 12R"` (`"oneplus12r"`)
     * - `"samsunga5"` -> `"samsunga5"`, matching `"Samsung Galaxy A54"` (`"samsunga54"`)
     * - `"redminote13"` -> `"redminote13"`, matching `"Redmi Note 13 Pro"` (`"redminote13pro"`)
     */
    fun toCompactSearchKey(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val translated = translateChineseBrands(trimmed)
        val seriesPreserved = unwrapModelSeriesParens(translated)
        val noBrackets = stripBracketText(seriesPreserved)
        var compact = toCompactToken(noBrackets)
        if (compact.isEmpty()) return ""

        compact = when {
            compact.startsWith("1+") -> "oneplus" + compact.substring(2)
            compact.startsWith("oneplus") -> compact
            compact.startsWith("motorolamoto") -> "motorola" + compact.substring("motorolamoto".length)
            compact.startsWith("motorola") -> compact
            compact.startsWith("moto") -> "motorola" + compact.substring(4)
            compact.startsWith("samsunggalaxy") -> "samsung" + compact.substring("samsunggalaxy".length)
            compact.startsWith("galaxy") -> "samsung" + compact.substring("galaxy".length)
            else -> compact
        }
        return compact
    }

    /**
     * Expands short/unspaced user input into a clean spaced query for Room/GSMArena autocomplete
     * while typing (e.g. `"motog3"` -> `"Motorola G3"`, `"1+12"` -> `"OnePlus 12"`,
     * `"redminote13"` -> `"Redmi Note 13"`, `"samsunga5"` -> `"Samsung A5"`).
     */
    fun expandQueryForAutocomplete(rawQuery: String): String {
        val trimmed = rawQuery.trim()
        if (trimmed.length < 2) return trimmed
        val parsed = parseKey(trimmed)
        if (parsed.isValid) {
            return formatModelDisplay(
                key = parsed,
                include5GTag = parsed.network == NetworkGen.G5,
                expandUnspacedWords = true
            )
        }
        // Partial brand prefix while typing (e.g. "moto" -> "Motorola", "1+" -> "OnePlus")
        val lower = trimmed.lowercase(Locale.ROOT).replace('-', ' ').trim()
        return when (lower) {
            "moto" -> "Motorola"
            "1+", "one plus" -> "OnePlus"
            else -> trimmed
        }
    }

    /**
     * Resolves the proper human-readable phone model name to display after searching and to pass
     * to GSMArena / fallback photo & spec fetchers:
     * - `"Motog34"`, `"moto g34"`, `"MOTO-G34"`, `"Motorola G34"` -> `"Motorola G34"`
     * - `"redminote13pro"` -> `"Redmi Note 13 Pro"`
     * - `"1+12r"` -> `"OnePlus 12R"`
     * - `"vivot5"` -> `"Vivo T5"`
     * - `"samsunga54"`, `"Samsung A54"`, `"Samsung Galaxy A54"` -> `"Samsung A54"`
     */
    private val MODEL_SERIES_PAREN_REGEX = Regex("""\(\s*([0-9][0-9a-zA-Z]{0,2}|[a-zA-Z][0-9]{1,2})\s*\)\s*$""")
    private val NON_MODEL_SERIES_PAREN_WORDS = setOf(
        "4g", "5g", "in", "pk", "cn", "eu", "us", "uk", "gb", "tb", "mb", "ram", "rom"
    )

    private fun unwrapModelSeriesParens(raw: String): String {
        val match = MODEL_SERIES_PAREN_REGEX.find(raw) ?: return raw
        val token = match.groupValues[1].trim()
        if (token.lowercase(Locale.ROOT) in NON_MODEL_SERIES_PAREN_WORDS) return raw
        return raw.replaceRange(match.range, " $token")
    }

    fun formatProperDisplayName(rawQuery: String): String {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) return ""
        val parsed = parseKey(trimmed)
        if (!parsed.isValid) return trimmed
        val baseDisplay = formatModelDisplay(
            key = parsed,
            include5GTag = parsed.network == NetworkGen.G5,
            expandUnspacedWords = true
        )
        val seriesMatch = MODEL_SERIES_PAREN_REGEX.find(trimmed)
        if (seriesMatch != null) {
            val token = seriesMatch.groupValues[1].trim()
            val lower = token.lowercase(Locale.ROOT)
            if (lower !in NON_MODEL_SERIES_PAREN_WORDS &&
                !baseDisplay.lowercase(Locale.ROOT).contains("($lower)")
            ) {
                return "$baseDisplay ($token)"
            }
        }
        return baseDisplay
    }

    private fun isOpenBracket(c: Char): Boolean =
        c == '(' || c == '[' || c == '{' || c == '（' || c == '【'

    private fun isCloseBracket(c: Char): Boolean =
        c == ')' || c == ']' || c == '}' || c == '）' || c == '】'

    /**
     * Re-joins adjacent raw lines when a server (notably Meibo's `mobiles` array) broke a
     * parenthetical tag across two list items (e.g. `["vivo v80 lite(in", "pk)"]` ->
     * `["vivo v80 lite(in/pk)"]`) OR split `"4G/5G"` across two adjacent items
     * (e.g. `["A6 4G", "5G"]` -> `["A6 4G/5G"]`).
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
            } else if (i + 1 < rawLines.size && isSplitNetworkContinuation(current, rawLines[i + 1].trim())) {
                out.add("$current/${rawLines[i + 1].trim()}")
                i += 2
            } else {
                out.add(current)
                i++
            }
        }
        return out
    }

    private fun isSplitNetworkContinuation(current: String, next: String): Boolean {
        val nextLower = next.lowercase(Locale.ROOT)
        val curLower = current.lowercase(Locale.ROOT)
        return (nextLower == "5g" && (curLower.endsWith(" 4g") || curLower.endsWith("-4g"))) ||
            (nextLower == "4g" && (curLower.endsWith(" 5g") || curLower.endsWith("-5g")))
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
     * lowercase, extract 4G / 5G / 4G-5G network generation, remove bracket text,
     * collapse spaces, and separate brand from model name.
     */
    fun parseKey(raw: String, inheritedBrand: String? = null): ModelKey {
        val trimmedRaw = raw.trim()
        if (trimmedRaw.isEmpty()) return ModelKey(brand = null, model = "")
        if (hasUnmatchedClosingBracket(trimmedRaw)) return ModelKey(brand = null, model = "")
        if (isGlassCodeOrNonModel(trimmedRaw)) return ModelKey(brand = null, model = "")

        val translated = translateChineseBrands(trimmedRaw)
        val bracketNetwork = extractNetworkFromBrackets(translated)
        val noBrackets = stripBracketText(translated)
        val (cleaned, outsideNetwork) = normalizeLowerCollapseAndExtractNetwork(noBrackets)
        if (cleaned.isEmpty()) return ModelKey(brand = null, model = "")

        val resolvedNetwork = when {
            outsideNetwork != NetworkGen.UNSPECIFIED -> outsideNetwork
            bracketNetwork != NetworkGen.UNSPECIFIED -> bracketNetwork
            else -> NetworkGen.UNSPECIFIED
        }

        val tokens = cleaned.split(' ').filter { it.isNotEmpty() }.toMutableList()
        // Drop a leading "for" if present (e.g. "for Vivo T5")
        if (tokens.size >= 2 && tokens[0] == "for") {
            tokens.removeAt(0)
        }
        if (tokens.isEmpty()) return ModelKey(brand = null, model = "")

        // Split compact "1+12r" -> ["1+", "12r"]
        val firstToken = tokens[0]
        if (firstToken.startsWith("1+") && firstToken.length > 2) {
            tokens[0] = "1+"
            tokens.add(1, firstToken.substring(2))
        }

        var (detectedBrand, modelTokens) = separateBrandAndModel(tokens)

        // If no spaced brand matched, check for unspaced leading brand + model across all brands
        // (e.g. "motog34", "redminote13pro", "vivot5", "samsunga54", "samsunggalaxya54", "oneplus12r").
        if (detectedBrand == null && modelTokens.isNotEmpty()) {
            val unspaced = splitUnspacedLeadingBrand(modelTokens[0])
            if (unspaced != null) {
                detectedBrand = unspaced.first
                val rest = ArrayList<String>(modelTokens.size)
                if (unspaced.second.isNotEmpty()) {
                    rest.add(unspaced.second)
                }
                if (modelTokens.size > 1) {
                    rest.addAll(modelTokens.subList(1, modelTokens.size))
                }
                modelTokens = rest
            }
        }

        // Handle optional "galaxy" attached to model after "samsung" (e.g. "samsung galaxya54")
        // and optional "moto" attached to model after "motorola" (e.g. "motorola motog34").
        if (modelTokens.isNotEmpty()) {
            val head = modelTokens[0]
            val mutableModelTokens = modelTokens.toMutableList()
            when {
                detectedBrand == "samsung" && head.startsWith("galaxy") && head.length > 6 -> {
                    mutableModelTokens[0] = head.substring(6)
                    modelTokens = mutableModelTokens
                }
                detectedBrand == "motorola" && head.startsWith("moto") && head.length > 4 -> {
                    mutableModelTokens[0] = head.substring(4)
                    modelTokens = mutableModelTokens
                }
                detectedBrand == "oneplus" && head.startsWith("oneplus") && head.length > 7 -> {
                    mutableModelTokens[0] = head.substring(7)
                    modelTokens = mutableModelTokens
                }
            }
        }

        val model = modelTokens.joinToString(" ").trim()
        if (!isValidModelName(model, detectedBrand ?: inheritedBrand)) {
            return ModelKey(brand = null, model = "")
        }

        val finalBrand = detectedBrand ?: inheritedBrand?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
        return ModelKey(brand = finalBrand, model = model, network = resolvedNetwork)
    }

    private fun splitUnspacedLeadingBrand(token: String): Pair<String, String>? {
        val lower = token.lowercase(Locale.ROOT)
        for ((prefix, canonicalBrand, keepPrefix) in UNSPACED_LEADING_BRAND_PREFIXES) {
            if (lower.startsWith(prefix) && lower.length > prefix.length) {
                var remainder = if (keepPrefix) {
                    when (prefix) {
                        "realmenarzo" -> lower.substring("realme".length)
                        "appleiphone", "appleipad" -> lower.substring("apple".length)
                        "googlepixel" -> lower.substring("google".length)
                        else -> lower
                    }
                } else {
                    lower.substring(prefix.length)
                }
                if (canonicalBrand == "samsung" && remainder.startsWith("galaxy") && remainder.length > 6) {
                    remainder = remainder.substring(6)
                } else if (canonicalBrand == "motorola" && remainder.startsWith("moto") && remainder.length > 4) {
                    remainder = remainder.substring(4)
                }
                if (remainder.isNotEmpty()) {
                    return canonicalBrand to remainder
                }
            }
        }
        return null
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
     * as [query] (e.g. searching Vivo T5 hides Vivo T5x / T5 4G / T5 Pro / T5 Lite; searching
     * Vivo T5x hides Vivo T5 / T5 4G; searching Vivo T5 never hides OPPO A6 / A6s / A6x).
     * Never returns true for the exact searched model itself.
     */
    fun isSiblingVariantOfQuery(
        candidate: ModelKey,
        query: ModelKey,
        modelHasBoth4GAnd5G: Boolean = false
    ): Boolean {
        if (!candidate.isValid || !query.isValid) return false
        if (isExactMatch(candidate, query, modelHasBoth4GAnd5G = modelHasBoth4GAnd5G)) return false
        if (candidate.brand != null && query.brand != null && candidate.brand != query.brand) {
            return false
        }
        val candBase = toCompactToken(extractBaseModel(candidate.model))
        val queryBase = toCompactToken(extractBaseModel(query.model))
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
        candidateInheritedBrand: String? = null,
        modelHasBoth4GAnd5G: Boolean = false
    ): Boolean {
        val qKey = parseKey(queryRaw)
        if (!qKey.isValid) return false
        val cKey = parseKey(candidateRaw, inheritedBrand = candidateInheritedBrand)
        return isSiblingVariantOfQuery(cKey, qKey, modelHasBoth4GAnd5G = modelHasBoth4GAnd5G)
    }

    /**
     * Returns a view-only copy of [product] with clean display names and sibling variants of
     * [queryKey] hidden. Never mutates saved server data.
     */
    fun toFilteredMeiboProductView(
        product: ProductItem,
        queryKey: ModelKey,
        modelHasBoth4GAnd5G: Boolean = false
    ): ProductItem {
        val visibleModels = extractMeiboGroupModels(product)
            .filterNot { isSiblingVariantOfQuery(it.key, queryKey, modelHasBoth4GAnd5G = modelHasBoth4GAnd5G) }
            .map { it.displayName }
        return product.copy(mobiles = visibleModels)
    }

    /**
     * Returns a view-only copy of [group] with clean display names and sibling variants of
     * [queryKey] hidden. Never mutates saved server data.
     */
    fun toFilteredNeMinuteGroupView(
        group: DeviceGroup,
        queryKey: ModelKey,
        modelHasBoth4GAnd5G: Boolean = false
    ): DeviceGroup {
        val visibleModels = extractNeMinuteGroupModels(group)
            .filterNot { isSiblingVariantOfQuery(it.key, queryKey, modelHasBoth4GAnd5G = modelHasBoth4GAnd5G) }
            .map { it.displayName }
        return group.copy(devices = visibleModels)
    }

    /**
     * Exact match check across ALL brands:
     * 1. Model keys MUST be strictly equal (`candidate.model == query.model`).
     * 2. Brands MUST be equal when both are known.
     * 3. 4G and 5G are distinct phones:
     *    - Explicit `4G` NEVER matches explicit `5G` (and vice versa).
     *    - When both 4G and 5G versions exist for the model (auto-detected from the catalog
     *      or configured in `catalog_corrections.json`, e.g. `"Vivo T5"` -> `"5G"`):
     *      - An unqualified query like `"Vivo T5"` means its default version (`5G`) and NEVER
     *        matches `"4G"`.
     *      - An explicit `"4G"` query (e.g. `"Vivo T5 4G"`) NEVER matches an unqualified entry
     *        (e.g. `"vivo t5"` which is 5G) or `"5G"`.
     *    - `"4G/5G"` fits both 4G and 5G.
     */
    fun isExactMatch(
        candidate: ModelKey,
        query: ModelKey,
        modelHasBoth4GAnd5G: Boolean = false,
        requireExplicitNetworkMatch: Boolean = false
    ): Boolean {
        if (!candidate.isValid || !query.isValid) return false
        if (candidate.compactModel != query.compactModel) return false
        if (candidate.brand != null && query.brand != null && candidate.brand != query.brand) {
            return false
        }

        if (candidate.network == NetworkGen.BOTH_4G_5G || query.network == NetworkGen.BOTH_4G_5G) {
            return true
        }

        val dual = modelHasBoth4GAnd5G ||
            CatalogCorrections.isDualNetworkModel(query) ||
            CatalogCorrections.isDualNetworkModel(candidate)
        val defaultNet = CatalogCorrections.defaultNetworkFor(query)
            ?: CatalogCorrections.defaultNetworkFor(candidate)
            ?: NetworkGen.G5

        val effectiveQueryNet = if (query.network == NetworkGen.UNSPECIFIED && dual) {
            defaultNet
        } else {
            query.network
        }

        return when (effectiveQueryNet) {
            NetworkGen.BOTH_4G_5G -> true
            NetworkGen.G4 -> when (candidate.network) {
                NetworkGen.G4 -> true
                NetworkGen.G5 -> false
                NetworkGen.UNSPECIFIED -> !requireExplicitNetworkMatch && (!dual || defaultNet == NetworkGen.G4)
                NetworkGen.BOTH_4G_5G -> true
            }
            NetworkGen.G5 -> when (candidate.network) {
                NetworkGen.G5 -> true
                NetworkGen.G4 -> false
                NetworkGen.UNSPECIFIED -> !requireExplicitNetworkMatch && (!dual || defaultNet == NetworkGen.G5)
                NetworkGen.BOTH_4G_5G -> true
            }
            NetworkGen.UNSPECIFIED -> true
        }
    }

    /**
     * Shared exact match helper for two raw model strings (used by UI chips & tests).
     */
    fun isExactMatch(
        candidateRaw: String,
        queryRaw: String,
        candidateInheritedBrand: String? = null,
        modelHasBoth4GAnd5G: Boolean = false
    ): Boolean {
        val qKey = parseKey(queryRaw)
        if (!qKey.isValid) return false
        val cKey = parseKey(candidateRaw, inheritedBrand = candidateInheritedBrand)
        return isExactMatch(cKey, qKey, modelHasBoth4GAnd5G = modelHasBoth4GAnd5G)
    }

    /**
     * Auto-detects model names across ALL brands for which BOTH an explicit `4G` entry and
     * an explicit `5G` entry exist in the given parsed catalog entries.
     */
    fun detectDualNetworkModels(allEntries: Sequence<ModelKey>): Set<String> {
        val flagsByModel = HashMap<String, Int>(1024)
        for (key in allEntries) {
            if (!key.isValid) continue
            val bit = when (key.network) {
                NetworkGen.G4 -> 1
                NetworkGen.G5 -> 2
                else -> 0
            }
            if (bit != 0) {
                flagsByModel[key.compactModel] = (flagsByModel[key.compactModel] ?: 0) or bit
            }
        }
        val dual = HashSet<String>()
        for ((model, mask) in flagsByModel) {
            if (mask == 3) dual.add(model)
        }
        return dual
    }

    /**
     * Checks whether a single raw catalog line contains at least one exact match for [queryRaw].
     */
    fun doesEntryLineMatchQuery(
        entryLine: String,
        queryRaw: String,
        clearEntryBrand: String? = null,
        modelHasBoth4GAnd5G: Boolean = false
    ): Boolean {
        val qKey = parseKey(queryRaw)
        if (!qKey.isValid) return false
        val parsed = parseEntryModels(
            rawLines = listOf(entryLine),
            explicitClearBrand = clearEntryBrand
        )
        return parsed.any { isExactMatch(it.key, qKey, modelHasBoth4GAnd5G = modelHasBoth4GAnd5G) }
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
            val rawText: String,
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
                    drafts.add(Draft(key = directKey, rawText = seg, hadInheritedOrExplicitBrand = true))
                } else if (activeLineBrand != null && isShortUnbrandedModel(directKey.model)) {
                    val inheritedKey = directKey.copy(brand = activeLineBrand)
                    lastSeriesBrand = activeLineBrand
                    if (familyStem != null) lastSeriesFamily = familyStem
                    drafts.add(Draft(key = inheritedKey, rawText = seg, hadInheritedOrExplicitBrand = true))
                } else if (
                    lastSeriesBrand != null &&
                    lastSeriesFamily != null &&
                    familyStem != null &&
                    familyStem == lastSeriesFamily &&
                    isShortUnbrandedModel(directKey.model)
                ) {
                    val inheritedKey = directKey.copy(brand = lastSeriesBrand)
                    drafts.add(Draft(key = inheritedKey, rawText = seg, hadInheritedOrExplicitBrand = true))
                } else {
                    // Break series carry-over when an unrelated unbranded model appears
                    lastSeriesBrand = null
                    lastSeriesFamily = null
                    drafts.add(Draft(key = directKey, rawText = seg, hadInheritedOrExplicitBrand = false))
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
                        key = finalKey,
                        rawText = draft.rawText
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
     * normalized model keys is an exact match for [query] (respecting 4G/5G separation and
     * [CatalogCorrections]), and removes the whole group otherwise.
     */
    fun filterMeiboProducts(products: List<ProductItem>, query: String): List<ProductItem> {
        val qKey = parseKey(query)
        if (!qKey.isValid) return emptyList()
        val allowedProducts = BlockedGlassTypeFilter.filterAllowedMeiboProducts(products)
        val parsedByProduct = allowedProducts.map { it to extractMeiboGroupModels(it) }
        val dualModels = detectDualNetworkModels(parsedByProduct.asSequence().flatMap { it.second.asSequence().map { e -> e.key } })
        val isDual = qKey.compactModel in dualModels || CatalogCorrections.isDualNetworkModel(qKey)

        return parsedByProduct.mapNotNull { (product, entries) ->
            val glassCode = extractMeiboGlassCode(product)
            if (CatalogCorrections.isGroupBlockedForQuery(qKey, glassCode)) return@mapNotNull null
            if (entries.any { isExactMatch(it.key, qKey, modelHasBoth4GAnd5G = isDual) }) {
                val visibleModels = entries
                    .filterNot { isSiblingVariantOfQuery(it.key, qKey, modelHasBoth4GAnd5G = isDual) }
                    .map { it.displayName }
                    .distinct()
                product.copy(mobiles = visibleModels)
            } else {
                null
            }
        }
    }

    /**
     * Shared NE-Minute catalog filter: keeps ONLY glass groups ([DeviceGroup]) where at least
     * one model key is an exact match for [query] (respecting 4G/5G separation and
     * [CatalogCorrections]), removing the whole non-matching or blocked group.
     */
    fun filterNeMinuteItems(items: List<NEMinuteItem>, query: String): List<NEMinuteItem> {
        val qKey = parseKey(query)
        if (!qKey.isValid) return emptyList()
        val allowedItems = BlockedGlassTypeFilter.filterAllowedNeMinuteItems(items)

        val parsedItems = allowedItems.map { item ->
            val groups = if (item.deviceGroups.isNotEmpty()) {
                item.deviceGroups
            } else if (item.compatibleDevices.isNotEmpty()) {
                listOf(DeviceGroup(groupName = "General", devices = item.compatibleDevices))
            } else {
                emptyList()
            }
            item to groups.map { it to extractNeMinuteGroupModels(it) }
        }
        val dualModels = detectDualNetworkModels(
            parsedItems.asSequence().flatMap { (_, gList) ->
                gList.asSequence().flatMap { (_, entries) -> entries.asSequence().map { it.key } }
            }
        )
        val isDual = qKey.compactModel in dualModels || CatalogCorrections.isDualNetworkModel(qKey)

        val matchedItems = ArrayList<NEMinuteItem>()
        for ((item, groupPairs) in parsedItems) {
            val matchedGroups = groupPairs.mapNotNull { (group, entries) ->
                val glassCode = extractNeMinuteGlassCode(group)
                if (CatalogCorrections.isGroupBlockedForQuery(qKey, glassCode)) return@mapNotNull null
                if (entries.any { isExactMatch(it.key, qKey, modelHasBoth4GAnd5G = isDual) }) {
                    val visibleModels = entries
                        .filterNot { isSiblingVariantOfQuery(it.key, qKey, modelHasBoth4GAnd5G = isDual) }
                        .map { it.displayName }
                        .distinct()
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

    /**
     * Returns ONLY the user-facing glass type for a Meibo card (e.g. `"AG Glass"`, `"Privacy Glass"`,
     * `"HD Glass"`, `"3D Full Glue"`, `"UV Glass"`), completely hiding internal model/mold codes
     * like `"AG-OP21"`, `"P-OP21"`, `"F-Vi11"`, `"V-Vi06"`, and `"A6X"`.
     */
    fun formatMeiboGlassType(product: ProductItem): String {
        val rawCat = product.categoryTitle.trim().replace(Regex("""\s+"""), " ")
        if (rawCat.isNotEmpty()) {
            return formatGlassTypeLabel(rawCat)
        }
        val codeUpper = product.title.trim().uppercase(Locale.ROOT)
        return when {
            codeUpper.startsWith("AG-") -> "AG Glass"
            codeUpper.startsWith("P-") -> "Privacy Glass"
            codeUpper.startsWith("H-") -> "HD Glass"
            codeUpper.startsWith("F-") -> "3D Full Glue"
            codeUpper.startsWith("V-") -> "UV Glass"
            else -> "Tempered Glass"
        }
    }

    /**
     * Returns a clean user-facing title for an NE-Minute card with any internal model codes stripped.
     */
    fun formatNeMinuteDisplayTitle(item: NEMinuteItem): String {
        val cleanedTitle = MODEL_CODE_HEADER_REGEX.replace(item.title, "").trim()
        if (cleanedTitle.isNotEmpty() && !isGlassCodeOrNonModel(cleanedTitle)) {
            return cleanedTitle
        }
        val rawType = item.type.trim().replace(Regex("""\s+"""), " ")
        if (rawType.isNotEmpty()) return formatGlassTypeLabel(rawType)
        return "Tempered Glass"
    }

    private val GLASS_ACRONYM_TOKENS = setOf("ag", "hd", "uv", "3d", "2.5d", "2d", "esd", "bdl", "ar", "og", "5d", "9d")

    internal fun formatGlassTypeLabel(raw: String): String {
        val collapsed = raw.trim().replace(Regex("""\s+"""), " ")
        if (collapsed.isEmpty()) return "Tempered Glass"
        return collapsed.split(' ').filter { it.isNotEmpty() }.joinToString(" ") { word ->
            val lower = word.lowercase(Locale.ROOT)
            when {
                lower in GLASS_ACRONYM_TOKENS -> lower.uppercase(Locale.ROOT)
                lower.any { it.isDigit() } -> lower.uppercase(Locale.ROOT)
                else -> lower.replaceFirstChar { it.uppercase(Locale.ROOT) }
            }
        }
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
     * `ModelKey("vivo", "t5", NetworkGen.G4)` -> `"Vivo T5 4G"`,
     * `ModelKey("oneplus", "n6")` -> `"OnePlus N6"`,
     * `ModelKey("iqoo", "z11x")` -> `"iQOO Z11X"`.
     */
    fun formatModelDisplay(
        key: ModelKey,
        include5GTag: Boolean = false,
        expandUnspacedWords: Boolean = false
    ): String {
        if (!key.isValid) return ""
        val rawTokens = key.model.split(' ').filter { it.isNotEmpty() }
        val expandedTokens = if (expandUnspacedWords) {
            rawTokens.flatMap { splitCompactModelWords(it) }
        } else {
            rawTokens
        }
        val formattedTokens = expandedTokens.map { token ->
            formatModelToken(token)
        }
        val modelPart = formattedTokens.joinToString(" ")
        val networkSuffix = when (key.network) {
            NetworkGen.G4 -> " 4G"
            NetworkGen.G5 -> if (include5GTag) " 5G" else ""
            else -> ""
        }
        val brand = key.brand
        if (brand.isNullOrBlank()) return "$modelPart$networkSuffix"

        val brandDisplay = formatBrandDisplay(brand)
        val firstLower = expandedTokens.firstOrNull()?.lowercase(Locale.ROOT).orEmpty()
        return when {
            brand == "apple" && (firstLower == "iphone" || firstLower == "ipad") -> "$modelPart$networkSuffix"
            else -> "$brandDisplay $modelPart$networkSuffix"
        }
    }

    /**
     * Splits an unspaced model token into readable words for display formatting ONLY
     * (never affects exact compact-key comparison):
     * - `"note13pro"` -> `["note", "13", "pro"]`
     * - `"g34power"` -> `["g34", "power"]`
     * - `"nordce4lite"` -> `["nord", "ce", "4", "lite"]`
     * - `"s23fe"` -> `["s23", "fe"]`
     * - `"g34"` -> `["g34"]`, `"12r"` -> `["12r"]`, `"t5x"` -> `["t5x"]`, `"a54"` -> `["a54"]`
     */
    private fun splitCompactModelWords(token: String): List<String> {
        val lower = token.lowercase(Locale.ROOT)
        if (lower.length <= 4) return listOf(lower)
        if (lower in TITLE_CASE_MODEL_WORDS || lower in UPPERCASE_MODEL_WORDS) return listOf(lower)

        val out = ArrayList<String>(4)
        var i = 0
        while (i < lower.length) {
            var matchedWord: String? = null
            for (word in COMPACT_DISPLAY_MODEL_WORDS) {
                if (!lower.startsWith(word, startIndex = i)) continue
                val end = i + word.length
                val prevOk = i == 0 || lower[i - 1].isDigit() || out.isNotEmpty()
                val nextOk = end == lower.length ||
                    lower[end].isDigit() ||
                    lower[end] == '+' ||
                    COMPACT_DISPLAY_MODEL_WORDS.any { lower.startsWith(it, startIndex = end) }
                // Avoid splitting a 2-letter uppercase word (ce/fe/se/gt) out of an ordinary word
                // unless bounded by start/digit/known-word on BOTH sides.
                val shortWordOk = word.length > 2 || (
                    (i == 0 || lower[i - 1].isDigit() || out.isNotEmpty()) &&
                        (end == lower.length || lower[end].isDigit() || COMPACT_DISPLAY_MODEL_WORDS.any { lower.startsWith(it, startIndex = end) })
                    )
                if (prevOk && nextOk && shortWordOk) {
                    matchedWord = word
                    break
                }
            }
            if (matchedWord != null) {
                out.add(matchedWord)
                i += matchedWord.length
            } else {
                // Consume an alphanumeric series chunk (e.g. "g34", "13", "12r", "s23", "2a", "s24+")
                val start = i
                // Consume leading letters only up to digits (or next known word)
                while (i < lower.length && lower[i].isLetter()) {
                    if (i > start && COMPACT_DISPLAY_MODEL_WORDS.any { w ->
                            w.length >= 3 && lower.startsWith(w, startIndex = i)
                        }
                    ) {
                        break
                    }
                    i++
                }
                while (i < lower.length && lower[i].isDigit()) {
                    i++
                }
                // Keep a single attached suffix letter or '+' (e.g. "12r", "t5x", "2a", "s24+")
                // unless a known word starts right after the digits (e.g. "13pro", "34power", "23fe").
                if (i < lower.length && lower[i] == '+') {
                    i++
                } else if (i < lower.length && lower[i].isLetter() && i > start && lower[i - 1].isDigit()) {
                    val startsKnownWord = COMPACT_DISPLAY_MODEL_WORDS.any { w ->
                        lower.startsWith(w, startIndex = i) && (
                            i + w.length == lower.length ||
                                lower[i + w.length].isDigit() ||
                                lower[i + w.length] == '+' ||
                                COMPACT_DISPLAY_MODEL_WORDS.any { lower.startsWith(it, startIndex = i + w.length) }
                            )
                    }
                    if (!startsKnownWord) {
                        i++
                        if (i < lower.length && lower[i] == '+') i++
                    }
                }
                if (i == start) i++
                out.add(lower.substring(start, i))
            }
        }
        return if (out.isEmpty()) listOf(lower) else out
    }

    private fun formatModelToken(token: String): String {
        val lower = token.lowercase(Locale.ROOT)
        if (lower.endsWith('+') && lower.length > 1) {
            val base = lower.dropLast(1)
            TITLE_CASE_MODEL_WORDS[base]?.let { return "${it}+" }
        }
        TITLE_CASE_MODEL_WORDS[lower]?.let { return it }
        if (lower in UPPERCASE_MODEL_WORDS) return lower.uppercase(Locale.ROOT)
        // Alphanumeric model codes like "t5", "t5x", "a6x", "y500s", "y500i", "z11xa", "p4r", "n6", "12r"
        if (lower.any { it.isDigit() }) {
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

    private fun extractNetworkFromBrackets(raw: String): NetworkGen {
        var depth = 0
        val inside = StringBuilder()
        for (ch in raw) {
            when {
                isOpenBracket(ch) -> {
                    if (depth == 0) inside.append(' ')
                    depth++
                }
                isCloseBracket(ch) -> {
                    if (depth > 0) depth--
                }
                depth > 0 -> inside.append(ch)
            }
        }
        if (inside.isEmpty()) return NetworkGen.UNSPECIFIED
        val lower = inside.toString().lowercase(Locale.ROOT).replace('／', '/')
        val tokens = lower.split(' ', ',', ';', '\t').map { it.trim('.', ':', '-', '_') }.filter { it.isNotEmpty() }
        var saw4G = false
        var saw5G = false
        for (tok in tokens) {
            when (tok) {
                "4g/5g", "5g/4g" -> return NetworkGen.BOTH_4G_5G
                "4g", "lte" -> saw4G = true
                "5g" -> saw5G = true
            }
        }
        return when {
            saw4G && saw5G -> NetworkGen.BOTH_4G_5G
            saw4G -> NetworkGen.G4
            saw5G -> NetworkGen.G5
            else -> NetworkGen.UNSPECIFIED
        }
    }

    private fun normalizeLowerCollapseAndExtractNetwork(raw: String): Pair<String, NetworkGen> {
        val lowered = raw.lowercase(Locale.ROOT)
            .replace('／', '/')
            .replace('-', ' ')
            .replace('–', ' ')
            .replace('—', ' ')
        val rawTokens = lowered.split(' ', '\t', '\n', '\r').filter { it.isNotEmpty() }
        if (rawTokens.isEmpty()) return "" to NetworkGen.UNSPECIFIED

        val out = ArrayList<String>(rawTokens.size)
        var saw4G = false
        var saw5G = false
        var i = 0
        while (i < rawTokens.size) {
            val tok = rawTokens[i].trim('.', ':', ';', '-', '_')
            if (tok.isEmpty()) {
                i++
                continue
            }

            // Capture spaced "4g / 5g" or "5g / 4g"
            if ((tok == "4g" || tok == "5g") &&
                i + 2 < rawTokens.size &&
                rawTokens[i + 1] == "/" &&
                (rawTokens[i + 2].trim('.', ':', ';', '-', '_') == "4g" ||
                    rawTokens[i + 2].trim('.', ':', ';', '-', '_') == "5g")
            ) {
                saw4G = true
                saw5G = true
                i += 3
                continue
            }

            // Capture standalone "4g", "5g", "4g/5g", "5g/4g", "lte"
            when (tok) {
                "4g/5g", "5g/4g" -> {
                    saw4G = true
                    saw5G = true
                    i++
                    continue
                }
                "4g", "lte" -> {
                    saw4G = true
                    i++
                    continue
                }
                "5g" -> {
                    saw5G = true
                    i++
                    continue
                }
            }

            // Strip hyphenated trailing network tag like "t5-5g", "t5-4g", or "t5-4g/5g"
            val (strippedHyphen, hyphenNet) = extractTrailingNetworkHyphen(tok)
            when (hyphenNet) {
                NetworkGen.BOTH_4G_5G -> {
                    saw4G = true
                    saw5G = true
                }
                NetworkGen.G4 -> saw4G = true
                NetworkGen.G5 -> saw5G = true
                NetworkGen.UNSPECIFIED -> Unit
            }
            if (strippedHyphen.isNotEmpty()) {
                out.add(strippedHyphen)
            }
            i++
        }
        val net = when {
            saw4G && saw5G -> NetworkGen.BOTH_4G_5G
            saw4G -> NetworkGen.G4
            saw5G -> NetworkGen.G5
            else -> NetworkGen.UNSPECIFIED
        }
        return out.joinToString(" ") to net
    }

    private fun extractTrailingNetworkHyphen(token: String): Pair<String, NetworkGen> {
        val suffixes = arrayOf(
            "-4g/5g" to NetworkGen.BOTH_4G_5G,
            "-5g/4g" to NetworkGen.BOTH_4G_5G,
            "-5g" to NetworkGen.G5,
            "-4g" to NetworkGen.G4
        )
        for ((suffix, net) in suffixes) {
            if (token.length > suffix.length && token.endsWith(suffix)) {
                return token.substring(0, token.length - suffix.length) to net
            }
        }
        return token to NetworkGen.UNSPECIFIED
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
        val (cleaned, _) = normalizeLowerCollapseAndExtractNetwork(stripBracketText(translateChineseBrands(raw)))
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
