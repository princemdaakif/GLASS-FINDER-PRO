package com.glassfinderpro.aakif

import java.util.Locale

/**
 * Pure Kotlin 6-stage universal parser that extracts clean, deduplicated cross-compatible phone
 * model lists, real section metadata (`marketTag`, `fitTag`, `variantNote`), standalone OEM /
 * chassis / battery / board codes (`partCodes`), and concise technical fitment notes from Google
 * Search AI Mode (`udm=50`) DOM bullets and text across ALL smartphone brands.
 *
 * Pipeline stages:
 * 1. Separate code-list bullets into `partCodes` BEFORE prose/keyword filtering.
 * 2. Strip trailing explanatory prose parentheticals into `variantNote` FIRST (preserving only
 *    short hardware/region/network/code tags like `(4G / 5G)`, `(India)`, `(V2321)`).
 * 3. Split outside-parenthesis multi-model bullets on `/`, `|`, and `,`.
 * 4. Inherit brand and series prefixes generically across all brands (plus master-model fallback).
 * 5. Reject noise strictly on cleaned chunks and deduplicate variants safely (`Pro+` ↔ `Pro Plus`,
 *    bare ↔ `5G`, while keeping `V50` ≠ `V50e`, `A3` ≠ `A3x` ≠ `A3s`, `4G` ≠ `5G` separate).
 */
object DisplayComboParser {

    // --- All Regex instances compiled ONCE at top level ---
    private val NON_ALNUM_SPACE = Regex("[^A-Za-z0-9+()\\-/ ]+")
    private val MULTI_SPACE = Regex("\\s+")
    private val LEADING_BULLET_REGEX = Regex("""^(?:[•\-*▪▸→·]\s*|\d{1,2}[.)]\s+)+""")
    private val TEXT_BULLET_PREFIX_REGEX = Regex("""^(?:[•\-*▪▸→·]|\d{1,2}[.)])\s+""")
    private val BOLD_WRAP_REGEX = Regex("""^\*\*(.*?)\*\*$""")
    private val TRAILING_DOMAIN_REGEX = Regex("""\s+[a-z0-9.-]+\.(?:in|com|net|org|co\.in)(?:\s*\+\d+)?\s*$""", RegexOption.IGNORE_CASE)
    private val BARE_DOMAIN_REGEX = Regex("""^[a-z0-9.-]+\.(?:in|com|net|org|co\.in)$""", RegexOption.IGNORE_CASE)
    private val BARE_NUMBER_REGEX = Regex("""^\d{2,5}$""")
    private val RATING_PAREN_REGEX = Regex("""\(\d+\.\d+\)""")
    private val MAH_VALUE_REGEX = Regex("""\b\d{3,5}\s*mah\b""", RegexOption.IGNORE_CASE)
    private val MM_VALUE_REGEX = Regex("""\b\d+(?:\.\d+)?\s*mm\b""", RegexOption.IGNORE_CASE)
    private val TRAILING_PAREN_REGEX = Regex("""\s*\(([^()]+)\)\s*$""")
    private val INLINE_PAREN_REGEX = Regex("""\([^()]*\)""")
    private val TRAILING_NET_REGEX = Regex("""\b(4G|5G)\b\s*$""", RegexOption.IGNORE_CASE)
    private val PRO_PLUS_NORM_REGEX = Regex("""\bPRO\s+PLUS\b""", RegexOption.IGNORE_CASE)
    private val HARDWARE_CODE_PAREN_REGEX = Regex("""^[A-Za-z]{1,4}-?\d{3,5}[A-Za-z0-9]*$""")
    private val NETWORK_SLASH_PAREN_REGEX = Regex("""^(?:4G|5G|LTE)(?:\s*/\s*(?:4G|5G|LTE))+$""", RegexOption.IGNORE_CASE)
    private val RELEASED_YEAR_REGEX = Regex("""\b(?:released|announced)\s+20\d{2}\b""", RegexOption.IGNORE_CASE)
    private val YEAR_PAREN_REGEX = Regex("""^(?:19|20)\d{2}$""")
    private val OEM_WORD_REGEX = Regex("""\b(oem|original)\b""", RegexOption.IGNORE_CASE)
    private val NON_ALPHA_REGEX = Regex("[^A-Za-z]")
    private val BARE_SERIES_NUM_START_REGEX = Regex("""^\d{1,3}[A-Za-z+]?(?:\s|$)""")
    private val SHORTHAND_MODEL_TOKEN_REGEX = Regex("""^[A-Za-z]{1,3}\d{1,4}[A-Za-z+]{0,3}(?:\s|$)""")
    private val ALPHANUM_CODE_SHAPE_REGEX = Regex("""^[A-Z]{2,3}-?[A-Z0-9]{2,11}$""")
    private val INNER_PROSE_WORDS_REGEX = Regex(
        """(?:\s+(?:uses|has|have|is|are|was|were|can|could|will|would|should|shares|features|comes|fits|works|listed|means|differs|requires)\s+|\b(?:database|databases|reference|references)\b)""",
        RegexOption.IGNORE_CASE
    )
    private val LEADING_PROSE_WORDS = setOf(
        "the", "a", "an", "this", "these", "that", "it", "in", "for", "with", "on",
        "if", "when", "while", "most", "some", "many", "yes", "no", "based", "here",
        "also", "note", "check", "verify", "always", "however", "although", "full",
        "reference", "please", "sorry"
    )
    private val REFERENCE_DB_MARKERS = listOf(
        "full reference database",
        "reference databases",
        "universal display and combodekho",
        "combodekho and universal display"
    )

    // Stage 1: Hardware / chassis / battery / board / OEM codes
    private val HARDWARE_PART_CODE_REGEX = Regex(
        """\b(V\d{4}[A-Z]?|CPH\d{4}|RMX\d{4}|SM-[A-Z]\d{3}[A-Z0-9]*|M\d{4}[A-Z0-9]+|2\d{3}[A-Z0-9]{4,6}|BB\d{2,3}|BLP\d{3}|BM\d[A-Z0-9]{1,3}|BN\d{2,3}|BP\d[A-Z0-9]{1,3}|EB-B[A-Z0-9]+)\b"""
    )
    private val PART_CODE_REGEX = Regex("""\b([A-Z]{2,3}-?[A-Z0-9]{2,11})\b""")
    private val PHONE_MODEL_NUMBER_CODE = Regex("""^(?:CPH\d{4}|RMX\d{4}|SM-[A-Z0-9]{4,8}|M\d{4}[A-Z0-9]{2,5}|V\d{4}[A-Z]?|2\d{3}[A-Z0-9]{4,6})$""")

    private val CODE_LIST_KEYWORDS = listOf(
        "chassis", "internal", "code", "codes", "aggregator", "aggregators",
        "cited", "sku", "oem", "model number", "model numbers", "part code",
        "part codes", "board code", "battery code", "model code"
    )

    private val EXCLUDED_PART_CODES = setOf(
        "4G", "5G", "3G", "2G", "LTE", "NFC", "USB", "LCD", "TFT", "IPS", "OLED", "AMOLED",
        "FHD", "UHD", "HDR", "PCB", "LED", "SIM", "PIN", "OEM", "ODM", "CPU", "GPU", "RAM", "ROM",
        "MAH", "HZ", "MHZ", "GHZ", "FHD+", "HD+", "CC", "IC", "FE", "GT", "SE", "PRO", "MAX", "LITE",
        "A14", "A15", "A16", "A54", "A55", "A59", "A3X", "A6X", "A6S", "A6T", "A6", "A3", "A3S",
        "T2", "T3X", "T4X", "T5", "T3", "T4", "Y28", "Y29", "Y56", "Y78", "Y200", "Y300",
        "S16", "S17E", "V27", "V29", "V29E", "V30", "V30E", "V40", "V50", "V50E", "V70", "Z7", "Z10",
        "C55", "C63", "C65", "C85", "F14", "F25", "F27", "G84", "G85", "S23", "S24", "S25", "Z9", "Z9X",
        "12R", "13R", "15X", "90X", "2023", "2024", "2025", "2026", "2027", "2028",
        "60HZ", "90HZ", "120HZ", "144HZ", "165HZ", "18W", "33W", "44W", "45W", "65W", "67W", "80W", "100W", "120W"
    )

    // Generic brand canonicalization table
    private val BRAND_CANONICAL_MAP = linkedMapOf(
        "oneplus" to "OnePlus",
        "one plus" to "OnePlus",
        "samsung" to "Samsung",
        "motorola" to "Motorola",
        "infinix" to "Infinix",
        "nothing" to "Nothing",
        "xiaomi" to "Xiaomi",
        "realme" to "Realme",
        "google" to "Google",
        "iphone" to "iPhone",
        "apple" to "Apple",
        "honor" to "Honor",
        "tecno" to "Tecno",
        "redmi" to "Redmi",
        "nokia" to "Nokia",
        "iqoo" to "iQOO",
        "oppo" to "OPPO",
        "vivo" to "Vivo",
        "poco" to "POCO",
        "itel" to "itel",
        "lava" to "Lava",
        "asus" to "Asus",
        "sony" to "Sony",
        "cmf" to "CMF",
        "pixel" to "Pixel",
        "huawei" to "Huawei",
        "moto" to "Moto",
        "zte" to "ZTE",
        "nubia" to "Nubia",
        "lenovo" to "Lenovo",
        "meizu" to "Meizu",
        "tcl" to "TCL",
        "alcatel" to "Alcatel"
    )

    // Sub-series -> parent brand implication when brand is omitted
    private val SUBSERIES_TO_BRAND = linkedMapOf(
        "narzo" to "Realme",
        "galaxy" to "Samsung",
        "nord" to "OnePlus",
        "reno" to "OPPO",
        "find" to "OPPO",
        "spark" to "Tecno",
        "pova" to "Tecno",
        "camon" to "Tecno",
        "pixel" to "Google",
        "edge" to "Motorola",
        "razr" to "Motorola",
        "hot" to "Infinix",
        "smart" to "Infinix"
    )

    // Multi-word series tokens inherited when a sibling shorthand starts with a bare number (e.g. "13 Pro")
    private val SERIES_KEYWORDS = setOf(
        "note", "galaxy", "narzo", "nord", "reno", "find", "pixel",
        "edge", "razr", "spark", "pova", "camon", "hot", "smart", "gt", "pad", "tab"
    )

    private val PRESERVED_REGION_OR_TAG_TOKENS = setOf(
        "india", "indian", "global", "china", "cn", "in", "eu", "us",
        "4g", "5g", "4g / 5g", "4g/5g", "5g / 4g",
        "nfc", "lte", "lcd", "amoled", "oled", "ips lcd", "dual sim",
        "pro", "plus", "lite", "neo", "se"
    )

    private val PROSE_PAREN_KEYWORDS = listOf(
        "listed", "aggregator", "aggregators", "verify", "base", "india model",
        "parts-compatibility", "curve", "frame", "cutout", "difference", "differences",
        "check", "sold", "shared", "note", "warning", "confirm", "without",
        "with-frame", "loose", "connector", "compatible", "compatibility", "cited"
    )

    private val PROMPT_ECHO_MARKERS = listOf(
        "universal compatible display combo",
        "battery model code and compatible",
        "charging board cc board",
        "middle frame housing chassis",
        "sim tray holder compatible",
        "ringer loudspeaker buzzer box",
        "ear speaker earpiece receiver",
        "back panel rear glass door",
        "camera lens glass frame compatible",
        "power volume button flex strip",
        "include oem, aftermarket",
        "include oem and aftermarket",
        "india and global shared models",
        "compatible oem and aftermarket phone models",
        "compatible phone models list india",
        "only bullet list model names",
        "bullet list no extra text",
        "act as a mobile spare-parts",
        "mobile spare-parts compatibility expert",
        "indian repair technicians",
        "when i send a phone model name",
        "output only a clean bulleted list",
        "output only",
        "zero introductory",
        "zero explanations",
        "zero extra messages",
        "ai mode reply for",
        "ask anything",
        "all mode"
    )

    private val SKIPPED_HEADING_MARKERS = listOf(
        "why it might not match",
        "might not match",
        "let me know",
        "if you are",
        "if you need",
        "if you want",
        "tell me",
        "share your",
        "follow-up",
        "sources",
        "related searches",
        "people also ask"
    )

    private val CONVERSATIONAL_NOTE_REJECTIONS = listOf(
        "whether you",
        "let me know",
        "if you are",
        "if you want",
        "if you need",
        "if you share",
        "share your",
        "tell me",
        "budget",
        "can help",
        "i can share",
        "uv tempered",
        "specific listing",
        "specific device",
        "double-check",
        "unavailable",
        "released"
    )

    private val JUNK_SUBSTRINGS = listOf(
        "₹", "$", "€", "%", "★",
        "released", "and touchscreen", "100% original", "add to cart", "buy now",
        "mah", "thickness", "resolution", "data unavailable",
        "cross-matching", "verified", "order stock", "workshop",
        "photo of", "if you share", "model code",
        "amazon", "flipkart", "gsmarena", "touchlcdbaba", "combodekho",
        "universaldisplay", "indiamart", "in stock", "out of stock",
        "couldn't find", "cannot find", "no confirmed", "no compatible"
    )

    private val DANGLING_STOP_WORDS = setOf(
        "a", "an", "the", "is", "are", "of", "in", "on", "to", "for", "with",
        "and", "or", "by", "as", "at", "from", "into", "uses", "has", "via", "vs",
        "lcd", "display", "combo", "battery", "board", "original"
    )

    private val PHONE_BRAND_REGEX = Regex(
        """\b(OPPO|VIVO|REALME|REDMI|XIAOMI|MI|POCO|SAMSUNG|GALAXY|ONEPLUS|ONE\s+PLUS|IQOO|MOTOROLA|MOTO|INFINIX|TECNO|ITEL|HONOR|HUAWEI|NOKIA|NOTHING|CMF|LAVA|GOOGLE|PIXEL|ASUS|ZTE|NUBIA|LENOVO|SONY|MEIZU|MICROMAX|KARBONN|ALCATEL|TCL|APPLE|IPHONE|NARZO|NORD|RENO|FIND|SPARK|POVA|CAMON)\b""",
        RegexOption.IGNORE_CASE
    )

    private val MODEL_CODE_REGEX = Regex("""\b([A-Z]{2,5}\d{3,5}[A-Z0-9]*)\b""")

    private val UI_NOISE_PATTERNS = listOf(
        "sign in", "ai mode", "ai overview", "skip to main", "accessibility",
        "search results", "people also ask", "people also search", "images",
        "videos", "shopping", "news", "more tools", "all filters", "privacy",
        "terms", "feedback", "dive deeper", "ask a follow", "show more",
        "read more", "learn more", "view all", "sources", "related searches",
        "copyright", "google search", "youtube", "reddit", "cookie",
        "before you continue", "accept all", "reject all", "settings",
        "try again", "no results", "disclaimer", "sponsored", "web results",
        "copy link", "share", "helpful", "not helpful", "thinking",
        "searching the web", "generating", "quick answers", "can make mistakes",
        "learn about ai", "view more", "show less", "search labs", "new chat",
        "delete", "history", "dark theme", "safe search", "send feedback",
        "help", "about", "advertising", "business", "how search works"
    )

    private val PANEL_REGEX = Regex(
        """\b(Super\s+AMOLED|LTPO\s+AMOLED|Dynamic\s+AMOLED|Fluid\s+AMOLED|AMOLED|P-OLED|POLED|OLED|IPS\s+LCD|TFT\s+LCD|LTPS\s+LCD|LCD|TFT)\b""",
        RegexOption.IGNORE_CASE
    )
    private val SIZE_REGEX = Regex("""\b([5-7]\.\d{1,2})\s*(?:inch|inches|in|")""", RegexOption.IGNORE_CASE)
    private val HZ_REGEX = Regex("""\b(60|90|120|144|165)\s*Hz\b""", RegexOption.IGNORE_CASE)

    private data class ParenStripResult(
        val cleanedBody: String,
        val preservedTag: String?,
        val variantNote: String?
    )

    private data class PrefixContext(
        val brand: String?,
        val seriesPrefix: String?
    )

    fun normalizeModelKey(raw: String): String {
        return raw.trim()
            .replace(NON_ALNUM_SPACE, " ")
            .replace(MULTI_SPACE, " ")
            .trim()
            .uppercase(Locale.US)
    }

    /**
     * Returns true if the user's input itself is a standalone OEM/aftermarket part code
     * (e.g. `BB50`, `BLP923`, `BM5T`, `EB-BA546ABY`).
     */
    fun looksLikePartCode(raw: String): Boolean {
        val clean = raw.trim().uppercase(Locale.US)
        if (clean.contains(' ') || clean.length !in 4..14) return false
        if (!clean.any { it.isLetter() } || !clean.any { it.isDigit() }) return false
        if (clean in EXCLUDED_PART_CODES) return false
        if (PHONE_MODEL_NUMBER_CODE.matches(clean)) return false
        if (PHONE_BRAND_REGEX.containsMatchIn(clean)) return false
        if (!ALPHANUM_CODE_SHAPE_REGEX.matches(clean)) return false
        if (clean.endsWith("MAH") || clean.endsWith("HZ") || clean.endsWith("MM") || clean.endsWith("GB")) return false
        return true
    }

    fun isPromptEcho(raw: String): Boolean {
        val lower = raw.trim().lowercase(Locale.US)
        if (lower.isEmpty()) return false
        return PROMPT_ECHO_MARKERS.any { lower.contains(it) }
    }

    private fun isSkippedHeading(heading: String): Boolean {
        val lower = heading.trim().lowercase(Locale.US)
        if (lower.isEmpty()) return false
        return SKIPPED_HEADING_MARKERS.any { lower.contains(it) }
    }

    private fun isReferenceDatabaseLine(raw: String): Boolean {
        val lower = raw.trim().lowercase(Locale.US)
        if (lower.isEmpty()) return false
        return REFERENCE_DB_MARKERS.any { lower.contains(it) }
    }

    fun isMeaningfulAnswer(rawText: String, bullets: List<String> = emptyList()): Boolean {
        val cleanBullets = bullets
            .map { stripProseParentheticals(stripTrailingDomain(cleanBulletPrefix(it))).cleanedBody }
            .filter { it.length in 3..420 && !isPromptEcho(it) && !isUiNoiseLine(it) && !containsJunk(it) && !isReferenceDatabaseLine(it) }
        if (cleanBullets.any { PHONE_BRAND_REGEX.containsMatchIn(it) }) return true

        val nonEchoLines = rawText
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .lineSequence()
            .map { it.trim() }
            .filter { it.length >= 4 && !isPromptEcho(it) && !isUiNoiseLine(it) }
            .toList()

        if (nonEchoLines.isEmpty()) return false
        val joined = nonEchoLines.joinToString("\n")
        return (joined.length >= 20 && PHONE_BRAND_REGEX.containsMatchIn(joined)) ||
            extractPartCodes(nonEchoLines).isNotEmpty()
    }

    fun extractComboResultForPart(
        rawText: String,
        queryModel: String,
        sparePart: SparePartType,
        sourceUrl: String,
        bullets: List<String> = emptyList(),
        bulletItems: List<ExtractedBulletItem> = emptyList(),
        timestampMs: Long = System.currentTimeMillis()
    ): DisplayComboResult = extractComboResult(
        rawText = rawText,
        queryModel = queryModel,
        partType = ComboPartType.fromSparePart(sparePart),
        sourceUrl = sourceUrl,
        bullets = bullets,
        bulletItems = bulletItems,
        timestampMs = timestampMs
    ).copy(sparePart = sparePart)

    /**
     * Runs the generic 6-stage parsing pipeline across ALL brands & spare parts.
     */
    fun extractComboResult(
        rawText: String,
        queryModel: String,
        partType: ComboPartType,
        sourceUrl: String,
        bullets: List<String> = emptyList(),
        bulletItems: List<ExtractedBulletItem> = emptyList(),
        timestampMs: Long = System.currentTimeMillis()
    ): DisplayComboResult {
        val modelKey = normalizeModelKey(queryModel)
        val displayModel = modelKey.ifBlank { queryModel.trim().uppercase(Locale.US) }
        val targetCompact = modelKey.replace(" ", "")
        val queryIsCode = looksLikePartCode(modelKey)
        val masterBrand = extractLeadingBrandAndSeries(displayModel).brand

        val cleanedLines = rawText
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .lineSequence()
            .map { stripTrailingDomain(it.trim().replace(MULTI_SPACE, " ")) }
            .filter { line ->
                line.length in 3..420 &&
                    !isPromptEcho(line) &&
                    !isUiNoiseLine(line) &&
                    !isReferenceDatabaseLine(line) &&
                    !BARE_DOMAIN_REGEX.matches(line) &&
                    !line.startsWith("Model:", ignoreCase = true)
            }
            .toList()

        val effectiveStructuredBullets: List<ExtractedBulletItem> = if (bulletItems.isNotEmpty()) {
            bulletItems.map {
                it.copy(
                    text = stripTrailingDomain(it.text.trim().replace(MULTI_SPACE, " ")),
                    sectionHeading = it.sectionHeading.trim().replace(MULTI_SPACE, " ")
                )
            }
        } else {
            bullets.map {
                ExtractedBulletItem(
                    text = stripTrailingDomain(it.trim().replace(MULTI_SPACE, " ")),
                    sectionHeading = ""
                )
            }
        }.filter { b ->
            b.text.length in 3..420 &&
                !isPromptEcho(b.text) &&
                !isUiNoiseLine(b.text) &&
                !isReferenceDatabaseLine(b.text) &&
                !BARE_DOMAIN_REGEX.matches(b.text) &&
                !b.text.startsWith("Model:", ignoreCase = true) &&
                !isSkippedHeading(b.sectionHeading)
        }

        val cleanedBulletTexts = effectiveStructuredBullets.map { it.text }

        // STAGE 1: Separate code-list bullets & OEM/chassis/battery/board codes BEFORE prose/junk rejection
        val extractedCodes = extractPartCodes(cleanedBulletTexts + cleanedLines)
            .filter { !queryIsCode || !it.equals(modelKey, ignoreCase = true) }

        val joinedForPanel = (cleanedBulletTexts + cleanedLines).joinToString(" ")
        val panelMatch = PANEL_REGEX.find(joinedForPanel)?.value?.let { raw ->
            when (raw.uppercase(Locale.US).replace(MULTI_SPACE, " ")) {
                "SUPER AMOLED" -> "Super AMOLED"
                "DYNAMIC AMOLED" -> "Dynamic AMOLED"
                "FLUID AMOLED" -> "Fluid AMOLED"
                "LTPO AMOLED" -> "LTPO AMOLED"
                "IPS LCD" -> "IPS LCD"
                "TFT LCD" -> "TFT LCD"
                "LTPS LCD" -> "LTPS LCD"
                else -> raw.uppercase(Locale.US)
            }
        } ?: ""
        val sizeMatch = SIZE_REGEX.find(joinedForPanel)?.groupValues?.getOrNull(1)?.let { "${it}\"" } ?: ""
        val hzMatch = HZ_REGEX.find(joinedForPanel)?.groupValues?.getOrNull(1)?.let { "${it}Hz" } ?: ""
        val panelSummary = listOf(sizeMatch, panelMatch, hzMatch).filter { it.isNotBlank() }.joinToString(" • ")

        val resultsByKey = linkedMapOf<String, CompatibleComboModel>()
        val baseIndexMap = mutableMapOf<String, MutableList<String>>()
        val noteLines = mutableListOf<String>()

        fun mergeModelInfo(existing: CompatibleComboModel, incoming: CompatibleComboModel): CompatibleComboModel {
            val existingParen = extractTrailingParen(existing.name)
            val incomingParen = extractTrailingParen(incoming.name)
            val mergedParen = when {
                existingParen != null && incomingParen != null -> {
                    if (existingParen.length >= incomingParen.length) existingParen else incomingParen
                }
                existingParen != null -> existingParen
                else -> incomingParen
            }
            val existingCore = stripTrailingParen(existing.name)
            val incomingCore = stripTrailingParen(incoming.name)
            val existingNet = extractTrailingNetworkTag(existingCore)
            val incomingNet = extractTrailingNetworkTag(incomingCore)
            val existingCoreNoNet = stripTrailingNetworkTag(existingCore)
            val incomingCoreNoNet = stripTrailingNetworkTag(incomingCore)

            // Prefer compact "Pro+" display form over "Pro Plus" when both exist
            val preferredCore = when {
                existingCoreNoNet.contains("Pro+", ignoreCase = true) -> existingCoreNoNet
                incomingCoreNoNet.contains("Pro+", ignoreCase = true) -> incomingCoreNoNet
                existingCoreNoNet.length >= incomingCoreNoNet.length -> existingCoreNoNet
                else -> incomingCoreNoNet
            }
            val mergedNet = existingNet ?: incomingNet
            val rebuiltName = buildString {
                append(preferredCore)
                if (!mergedNet.isNullOrBlank()) {
                    append(' ')
                    append(mergedNet.uppercase(Locale.US))
                }
                if (!mergedParen.isNullOrBlank()) {
                    append(' ')
                    append(mergedParen)
                }
            }.trim()

            val mergedVariantNote = existing.variantNote?.takeIf { it.isNotBlank() }
                ?: incoming.variantNote?.takeIf { it.isNotBlank() }

            return CompatibleComboModel(
                name = rebuiltName,
                confidence = if (existing.confidence == ComboConfidence.SAME_CODE || incoming.confidence == ComboConfidence.SAME_CODE) {
                    ComboConfidence.SAME_CODE
                } else {
                    ComboConfidence.VERIFY_FLEX
                },
                note = existing.note.ifBlank { incoming.note },
                marketTag = existing.marketTag ?: incoming.marketTag,
                fitTag = existing.fitTag ?: incoming.fitTag,
                variantNote = mergedVariantNote
            )
        }

        fun upsertCandidate(
            cand: String,
            contextLine: String,
            rawChunk: String,
            sectionHeading: String,
            fromDomBullet: Boolean,
            strippedVariantNote: String?,
            isMultiModelLine: Boolean
        ) {
            val candKey = dedupComparisonKey(cand)
            val candCompact = normalizeModelKey(cand).replace(" ", "")
            if (candCompact.length < 4) return

            val parenTag = extractTrailingParen(cand)
            val coreNoParen = stripTrailingParen(cand)
            val netTag = extractTrailingNetworkTag(coreNoParen)
            val baseNoNet = stripTrailingNetworkTag(coreNoParen)
            val baseKey = dedupComparisonKey(baseNoNet)

            // Skip standalone bare echo of the queried model (no code/network tag),
            // BUT keep richer variants (`Vivo T4 5G`, `Vivo T2 Pro 5G (V2321)`) and items
            // listed explicitly inside a multi-model group (`Redmi Note 13 / 13 Pro / 13 Pro+`).
            val isExactBareQueryMatch = !queryIsCode &&
                candCompact == targetCompact &&
                parenTag == null &&
                netTag == null &&
                !isMultiModelLine
            if (isExactBareQueryMatch) return
            if (!queryIsCode && candCompact == targetCompact && !fromDomBullet && !isMultiModelLine) return

            val confidence = inferConfidence(contextLine, extractedCodes, queryIsCode, modelKey)
            val note = extractShortNote(contextLine, rawChunk, cand)
            val marketTag = inferMarketTag(sectionHeading, contextLine, cand)
            val fitTag = inferFitTag(sectionHeading, contextLine)
            val incoming = CompatibleComboModel(
                name = cand,
                confidence = confidence,
                note = note,
                marketTag = marketTag,
                fitTag = fitTag,
                variantNote = strippedVariantNote
            )

            // Exact normalized match (with Pro+ <-> Pro Plus equivalence)
            val existingExact = resultsByKey[candKey]
            if (existingExact != null) {
                resultsByKey[candKey] = mergeModelInfo(existingExact, incoming)
                return
            }

            // Same base model (merging bare <-> 5G and bare <-> (code), while keeping 4G != 5G separate)
            val candidateKeys = baseIndexMap[baseKey].orEmpty()
            for (existingKey in candidateKeys) {
                val existingEntry = resultsByKey[existingKey] ?: continue
                val existingCore = stripTrailingParen(existingEntry.name)
                val existingNet = extractTrailingNetworkTag(existingCore)
                val existingParen = extractTrailingParen(existingEntry.name)
                val conflictingNet = existingNet != null && netTag != null && !existingNet.equals(netTag, ignoreCase = true)
                if (conflictingNet) continue
                val existingIsYear = existingParen != null && isYearParen(existingParen)
                val incomingIsYear = parenTag != null && isYearParen(parenTag)
                // Keep release-year variants (e.g. Vivo Y20 vs Vivo Y20 (2021)) separate!
                if (existingIsYear != incomingIsYear) continue
                val conflictingParen = existingParen != null && parenTag != null && !existingParen.equals(parenTag, ignoreCase = true)
                if (conflictingParen) continue

                val merged = mergeModelInfo(existingEntry, incoming)
                val mergedKey = dedupComparisonKey(merged.name)
                if (mergedKey == existingKey) {
                    resultsByKey[existingKey] = merged
                } else {
                    val rebuilt = linkedMapOf<String, CompatibleComboModel>()
                    resultsByKey.forEach { (k, v) ->
                        if (k == existingKey) rebuilt[mergedKey] = merged else rebuilt[k] = v
                    }
                    resultsByKey.clear()
                    resultsByKey.putAll(rebuilt)
                    val list = baseIndexMap.getOrPut(baseKey) { mutableListOf() }
                    val idx = list.indexOf(existingKey)
                    if (idx >= 0) list[idx] = mergedKey else list.add(mergedKey)
                }
                return
            }

            if (resultsByKey.size >= 120) return
            resultsByKey[candKey] = incoming
            baseIndexMap.getOrPut(baseKey) { mutableListOf() }.add(candKey)
        }

        fun consumeCandidateLine(
            line: String,
            sectionHeading: String,
            fromDomBullet: Boolean
        ) {
            if (isSkippedHeading(sectionHeading)) return
            if (isGenuineTechnicianNote(line) && noteLines.size < 2) {
                noteLines.add(cleanBulletPrefix(line))
            }

            val strippedRaw = stripTrailingDomain(cleanBulletPrefix(line))
            if (strippedRaw.length < 3 || BARE_NUMBER_REGEX.matches(strippedRaw)) return
            if (looksLikePartCode(strippedRaw)) return
            if (isCodeListLine(strippedRaw)) return

            // STAGE 2: Strip trailing prose parentheticals FIRST (before length/keyword/junk checks)
            val parenResult = stripProseParentheticals(strippedRaw)
            val bodyForChecks = buildString {
                append(parenResult.cleanedBody)
                if (!parenResult.preservedTag.isNullOrBlank()) {
                    append(' ')
                    append(parenResult.preservedTag)
                }
            }.trim()

            // Reject shopping/price/refusal/release junk on the cleaned body (preserving valid models whose prose paren was stripped!)
            if (bodyForChecks.length < 3 || bodyForChecks.endsWith('.')) return
            if (containsJunk(bodyForChecks)) return
            if (parenResult.preservedTag == null && containsHardRejectMarker(strippedRaw)) return

            val isTextBullet = line.startsWith("•") || line.startsWith("-") || line.startsWith("*") ||
                line.startsWith("▪") || line.startsWith("▸") ||
                TEXT_BULLET_PREFIX_REGEX.containsMatchIn(line)

            // STAGE 3: Split outside-parenthesis multi-model bullets on `/`, `|`, `,`
            val candidateChunks = splitMultiModelBullet(
                body = bodyForChecks,
                isBullet = fromDomBullet || isTextBullet,
                hasMasterBrand = masterBrand != null
            )
            if (candidateChunks.isEmpty()) return

            // STAGE 4: Generic brand-prefix & series inheritance across chunks + master-model fallback
            var activePrefix = PrefixContext(brand = null, seriesPrefix = null)
            for (index in candidateChunks.indices) {
                val rawChunk = candidateChunks[index].trim()
                if (rawChunk.isEmpty()) continue

                val resolvedPrefix = extractLeadingBrandAndSeries(rawChunk)
                val effectiveChunk = when {
                    resolvedPrefix.brand != null -> {
                        activePrefix = resolvedPrefix
                        rawChunk
                    }
                    index > 0 && activePrefix.brand != null -> {
                        applyInheritedPrefix(rawChunk, activePrefix)
                    }
                    index == 0 && (fromDomBullet || isTextBullet) && masterBrand != null && looksLikeBrandlessModel(rawChunk) -> {
                        activePrefix = PrefixContext(brand = masterBrand, seriesPrefix = masterBrand)
                        "$masterBrand $rawChunk"
                    }
                    else -> rawChunk
                }

                // STAGE 5: Strict noise rejection on cleaned chunks only + variant-safe dedup
                val cand = normalizeCandidateModel(effectiveChunk) ?: continue
                upsertCandidate(
                    cand = cand,
                    contextLine = line,
                    rawChunk = rawChunk,
                    sectionHeading = sectionHeading,
                    fromDomBullet = fromDomBullet,
                    strippedVariantNote = parenResult.variantNote,
                    isMultiModelLine = candidateChunks.size > 1
                )
                if (resultsByKey.size >= 120) return
            }
        }

        // Priority 1: real DOM bullets WITH section heading context (including follow-up replies)
        for (item in effectiveStructuredBullets) {
            consumeCandidateLine(item.text, item.sectionHeading, fromDomBullet = true)
            if (resultsByKey.size >= 120) break
        }
        // Priority 2: fallback lines from cleaned non-echo answer text (tracking headings as we scan)
        if (resultsByKey.size < 120) {
            var currentHeading = ""
            for (line in cleanedLines) {
                if (isHeadingLine(line)) {
                    currentHeading = line
                    continue
                }
                consumeCandidateLine(line, currentHeading, fromDomBullet = false)
                if (resultsByKey.size >= 120) break
            }
        }

        val excerptSource = if (cleanedBulletTexts.isNotEmpty()) {
            cleanedBulletTexts.take(80).joinToString("\n") { "• ${cleanBulletPrefix(it)}" }
        } else {
            cleanedLines.filter { it.length >= 6 && !containsJunk(it) }.take(40).joinToString("\n")
        }.take(6000)

        return DisplayComboResult(
            modelKey = modelKey,
            displayModel = displayModel,
            partType = partType,
            panelSummary = panelSummary,
            compatibleModels = resultsByKey.values.toList(),
            partCodes = extractedCodes,
            notes = noteLines.distinct().take(2).joinToString("\n"),
            rawExcerpt = excerptSource,
            sourceUrl = sourceUrl,
            updatedAtMs = timestampMs,
            fromCache = false
        )
    }

    /**
     * Stage 1: Extracts standalone OEM/aftermarket/chassis/battery/board codes BEFORE prose or
     * keyword rejection runs. Keeps parenthetical model numbers on regular model bullets
     * (like `"Vivo Y28s 5G (V2338)"`) out of `partCodes` unless the line is a code list.
     */
    fun extractPartCodes(lines: List<String>): List<String> {
        val found = linkedSetOf<String>()
        for (rawLine in lines) {
            val line = stripTrailingDomain(cleanBulletPrefix(rawLine))
            if (line.isBlank() || isPromptEcho(line) || isUiNoiseLine(line)) continue
            if (line.contains('₹') || line.contains('$') || line.contains('€')) continue
            if (RELEASED_YEAR_REGEX.containsMatchIn(line)) continue

            val lowerLine = line.lowercase(Locale.US)
            val isCodeList = CODE_LIST_KEYWORDS.any { lowerLine.contains(it) } ||
                HARDWARE_PART_CODE_REGEX.findAll(line).count() >= 2

            // Explicit hardware/chassis/battery/board regex first (captures V2407, V2410A, V2427, V2428, V2456A, CPH####, RMX####, etc.)
            if (isCodeList || looksLikePartCode(line)) {
                HARDWARE_PART_CODE_REGEX.findAll(line).forEach { match ->
                    val token = match.groupValues[1].uppercase(Locale.US)
                    if (token in EXCLUDED_PART_CODES) return@forEach
                    if (PHONE_BRAND_REGEX.containsMatchIn(token)) return@forEach
                    val rawTok = match.value
                    if (rawTok.any { it.isLowerCase() }) return@forEach
                    found.add(token)
                    if (found.size >= 12) return found.toList()
                }
            }

            // General OEM/aftermarket part-code extractor (BB50, BLP923, BM5T, BN57, EB-BA546ABY, BP4K, BA957)
            PART_CODE_REGEX.findAll(line).forEach { match ->
                val token = match.groupValues[1].uppercase(Locale.US)
                if (!looksLikePartCode(token)) return@forEach

                val before = line.substring(0, match.range.first).trimEnd()
                val prevWord = before.substringAfterLast(' ').replace(NON_ALPHA_REGEX, "")
                val after = line.substring(match.range.last + 1)
                val insideModelParens = before.endsWith("(") && after.startsWith(")") &&
                    PHONE_BRAND_REGEX.containsMatchIn(before) && !isCodeList
                if (insideModelParens) return@forEach
                if (prevWord.isNotEmpty() && PHONE_BRAND_REGEX.matches(prevWord)) return@forEach
                if (match.value.any { it.isLowerCase() }) return@forEach

                found.add(token)
                if (found.size >= 12) return found.toList()
            }
        }
        return found.toList()
    }

    /**
     * Stage 1 helper: returns true when a bullet is purely a code-list metadata line
     * (e.g. "Internal/chassis model codes cited by aggregators: V2407, V2410A, ...").
     */
    private fun isCodeListLine(line: String): Boolean {
        val lower = line.lowercase(Locale.US)
        val hasCodeKeyword = CODE_LIST_KEYWORDS.any { lower.contains(it) }
        val hwCodeCount = HARDWARE_PART_CODE_REGEX.findAll(line).count()
        return hasCodeKeyword && hwCodeCount >= 1 && !hasMultiModelList(line)
    }

    private fun hasMultiModelList(line: String): Boolean {
        val afterColon = line.substringBefore(':')
        return PHONE_BRAND_REGEX.containsMatchIn(afterColon) &&
            (afterColon.contains('/') || afterColon.contains('|'))
    }

    /**
     * Stage 2: Strips trailing explanatory prose parentheticals FIRST while preserving short
     * hardware/region/network/code tags.
     */
    private fun stripProseParentheticals(input: String): ParenStripResult {
        var working = input.trim()
        var preservedTag: String? = null
        var variantNote: String? = null

        // Strip trailing parentheticals from right to left (handles stacked parens cleanly)
        while (true) {
            val match = TRAILING_PAREN_REGEX.find(working) ?: break
            val inner = match.groupValues[1].trim()
            if (isPreservedParenTag(inner)) {
                preservedTag = "($inner)"
                working = working.removeRange(match.range).trim()
            } else if (isProseParenthetical(inner)) {
                variantNote = extractConciseVariantNote(inner)
                working = working.removeRange(match.range).trim()
            } else {
                // Unknown short non-tag paren (e.g. "100% Original", "9020 mAh...") -> strip without losing check
                working = working.removeRange(match.range).trim()
            }
        }

        return ParenStripResult(
            cleanedBody = working.replace(MULTI_SPACE, " ").trim(),
            preservedTag = preservedTag,
            variantNote = variantNote
        )
    }

    private fun isProseParenthetical(inner: String): Boolean {
        val lower = inner.lowercase(Locale.US)
        if (lower.contains(';')) return true
        if (PROSE_PAREN_KEYWORDS.any { lower.contains(it) }) return true
        return inner.length > 18 && inner.contains(' ')
    }

    private fun extractConciseVariantNote(rawInner: String): String? {
        val clean = rawInner.replace(MULTI_SPACE, " ").trim().trimEnd('.')
        if (clean.isBlank()) return null
        if (clean.contains("100% original", ignoreCase = true) || MAH_VALUE_REGEX.containsMatchIn(clean)) return null
        val segments = clean.split(';').map { it.trim() }.filter { it.isNotBlank() }
        val actionable = segments.firstOrNull { seg ->
            val l = seg.lowercase(Locale.US)
            l.contains("verify") || l.contains("check") || l.contains("confirm") || l.contains("difference")
        }
        return (actionable ?: clean).take(84)
    }

    private fun containsHardRejectMarker(raw: String): Boolean {
        val lower = raw.lowercase(Locale.US)
        return lower.contains("100% original") ||
            lower.contains("add to cart") ||
            lower.contains("buy now") ||
            MAH_VALUE_REGEX.containsMatchIn(raw) ||
            RATING_PAREN_REGEX.containsMatchIn(raw) ||
            raw.contains('₹') || raw.contains('$') || raw.contains('€')
    }

    /**
     * Stage 3: Splits outside-parenthesis multi-model bullets on `/`, `|`, and `,`
     * while keeping `(4G / 5G)` intact.
     */
    private fun splitMultiModelBullet(body: String, isBullet: Boolean, hasMasterBrand: Boolean): List<String> {
        // Trim descriptive suffix after ":" / "—" / " - " only when the left side contains a brand
        val leftFocus = body
            .substringBefore(':')
            .substringBefore('–')
            .substringBefore(" — ")
            .substringBefore(" - ")
            .trim()
        val working = if (leftFocus.length >= 4 && PHONE_BRAND_REGEX.containsMatchIn(leftFocus)) leftFocus else body

        val hasPipeOrSlash = hasDelimiterOutsideParens(working, setOf('/', '|'))
        val hasComma = hasDelimiterOutsideParens(working, setOf(','))

        return when {
            hasPipeOrSlash && PHONE_BRAND_REGEX.containsMatchIn(working) -> {
                splitOutsideParens(working, setOf('/', '|', ','))
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
            }
            hasComma && isBullet && PHONE_BRAND_REGEX.containsMatchIn(working) -> {
                splitOutsideParens(working, setOf(','))
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
            }
            isBullet && PHONE_BRAND_REGEX.containsMatchIn(working) -> listOf(working)
            isBullet && hasMasterBrand && looksLikeBrandlessModel(working) && working.length <= 28 -> listOf(working)
            working.length <= 48 && PHONE_BRAND_REGEX.containsMatchIn(working) -> listOf(working)
            else -> emptyList()
        }
    }

    private fun hasDelimiterOutsideParens(s: String, delimiters: Set<Char>): Boolean {
        var depth = 0
        for (i in s.indices) {
            when (s[i]) {
                '(' -> depth++
                ')' -> if (depth > 0) depth--
                in delimiters -> if (depth == 0) {
                    val left = s.substring(0, i).trim()
                    val right = s.substring(i + 1).trim()
                    if (left.length >= 2 && right.length >= 2) return true
                }
            }
        }
        return false
    }

    private fun splitOutsideParens(s: String, delimiters: Set<Char>): List<String> {
        val out = mutableListOf<String>()
        var depth = 0
        var start = 0
        for (i in s.indices) {
            when (s[i]) {
                '(' -> depth++
                ')' -> if (depth > 0) depth--
                in delimiters -> if (depth == 0) {
                    val part = s.substring(start, i).trim()
                    if (part.isNotEmpty()) out.add(part)
                    start = i + 1
                }
            }
        }
        val tail = s.substring(start).trim()
        if (tail.isNotEmpty()) out.add(tail)
        return out
    }

    /**
     * Stage 4: Extracts canonical leading brand (including sub-series implication) and optional
     * multi-word series prefix (e.g. `"Redmi Note"`, `"Samsung Galaxy"`).
     */
    private fun extractLeadingBrandAndSeries(raw: String): PrefixContext {
        val clean = raw.replace(MULTI_SPACE, " ").trim()
        val words = clean.split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return PrefixContext(null, null)

        val firstLower = words[0].lowercase(Locale.US)
        val twoWordLower = if (words.size >= 2) "${firstLower} ${words[1].lowercase(Locale.US)}" else ""

        val brand = BRAND_CANONICAL_MAP[twoWordLower]
            ?: BRAND_CANONICAL_MAP[firstLower]
            ?: SUBSERIES_TO_BRAND[firstLower]

        if (brand == null) return PrefixContext(null, null)

        val brandWordCount = if (BRAND_CANONICAL_MAP.containsKey(twoWordLower)) 2 else 1
        val nextWord = words.getOrNull(brandWordCount)?.lowercase(Locale.US)
        val seriesPrefix = if (nextWord != null && nextWord in SERIES_KEYWORDS) {
            val formattedSeries = nextWord.replaceFirstChar { it.titlecase(Locale.US) }
            "$brand $formattedSeries"
        } else {
            brand
        }
        return PrefixContext(brand = brand, seriesPrefix = seriesPrefix)
    }

    private fun applyInheritedPrefix(rawChunk: String, prefix: PrefixContext): String {
        val trimmed = rawChunk.trim()
        val brand = prefix.brand ?: return trimmed
        val series = prefix.seriesPrefix ?: brand

        // Bare number shorthand like "13 Pro" or "13 Pro+" after "Redmi Note 13"
        if (BARE_SERIES_NUM_START_REGEX.containsMatchIn(trimmed)) {
            return "$series $trimmed"
        }
        // Keep sub-series like "Galaxy" when inheriting onto "F14" after "Samsung Galaxy A14"
        if (series.equals("Samsung Galaxy", ignoreCase = true) ||
            series.equals("OnePlus Nord", ignoreCase = true) ||
            series.equals("Realme Narzo", ignoreCase = true)
        ) {
            return "$series $trimmed"
        }
        return "$brand $trimmed"
    }

    private fun looksLikeBrandlessModel(chunk: String): Boolean {
        val trimmed = chunk.trim()
        if (looksLikePartCode(trimmed) || PHONE_MODEL_NUMBER_CODE.matches(trimmed.uppercase(Locale.US))) return false
        return SHORTHAND_MODEL_TOKEN_REGEX.containsMatchIn(trimmed) && !PHONE_BRAND_REGEX.containsMatchIn(trimmed)
    }

    /**
     * Variant-safe dedup comparison key: normalizes `Pro Plus` ↔ `Pro+` for matching ONLY
     * (never altering the displayed model name unless merging).
     */
    private fun dedupComparisonKey(name: String): String {
        return normalizeModelKey(name).replace(PRO_PLUS_NORM_REGEX, "PRO+")
    }

    private fun isHeadingLine(line: String): Boolean {
        val trimmed = line.trim()
        if (trimmed.length !in 4..65) return false
        if (trimmed.endsWith('.')) return false
        if (isReferenceDatabaseLine(trimmed)) return false
        if (INNER_PROSE_WORDS_REGEX.containsMatchIn(trimmed)) return false
        val lower = trimmed.lowercase(Locale.US)
        if (trimmed.endsWith(':')) return true
        return lower.contains("sold in india") ||
            lower.contains("global models") ||
            lower.contains("imported models") ||
            lower.contains("international models") ||
            lower.contains("why it might not match")
    }

    private fun inferMarketTag(sectionHeading: String, contextLine: String, modelName: String): String? {
        val h = sectionHeading.lowercase(Locale.US)
        val c = contextLine.lowercase(Locale.US)
        val m = modelName.lowercase(Locale.US)

        val headingHasIndia = h.contains("sold in india") || h.contains("india") || h.contains("indian")
        val headingHasGlobal = h.contains("global") || h.contains("international") || h.contains("imported") || h.contains("china")

        return when {
            headingHasIndia && !headingHasGlobal -> "India"
            headingHasGlobal && !headingHasIndia -> "Global"
            m.contains("(india)") || c.contains("(india)") || c.contains("india variant") -> "India"
            m.contains("(global)") || c.contains("(global)") || c.contains("global variant") || c.contains("imported") -> "Global"
            else -> null
        }
    }

    private fun inferFitTag(sectionHeading: String, contextLine: String): String? {
        val headingTag = if (sectionHeading.isNotBlank() && isHeadingLine(sectionHeading)) {
            val h = sectionHeading.lowercase(Locale.US)
            when {
                h.contains("without-frame") || h.contains("without frame") || h.contains("loose") -> "Without-Frame"
                h.contains("aftermarket") || h.contains("universal") -> "Aftermarket / Universal"
                OEM_WORD_REGEX.containsMatchIn(h) && !h.contains("100% original") -> "OEM"
                else -> null
            }
        } else null
        if (headingTag != null) return headingTag

        val c = contextLine.lowercase(Locale.US)
        // Avoid bleeding tags from prose sentences; only match explicit bullet-level markers
        if (c.length > 140 || INNER_PROSE_WORDS_REGEX.containsMatchIn(c)) return null
        return when {
            c.contains("without-frame") || c.contains("without frame") || c.contains("loose") -> "Without-Frame"
            c.contains("aftermarket") || c.contains("universal") -> "Aftermarket / Universal"
            OEM_WORD_REGEX.containsMatchIn(c) && !c.contains("100% original") -> "OEM"
            else -> null
        }
    }

    private fun containsJunk(raw: String): Boolean {
        val lower = raw.lowercase(Locale.US)
        if (RELEASED_YEAR_REGEX.containsMatchIn(raw)) return true
        if (RATING_PAREN_REGEX.containsMatchIn(raw)) return true
        if (MAH_VALUE_REGEX.containsMatchIn(raw)) return true
        if (MM_VALUE_REGEX.containsMatchIn(raw)) return true
        if (isReferenceDatabaseLine(raw)) return true
        return JUNK_SUBSTRINGS.any { lower.contains(it) }
    }

    private fun isGenuineTechnicianNote(line: String): Boolean {
        if (line.length !in 16..120) return false
        val lower = line.lowercase(Locale.US)
        if (line.contains('?')) return false
        if (CONVERSATIONAL_NOTE_REJECTIONS.any { lower.contains(it) }) return false
        if (containsJunk(line) || isPromptEcho(line) || isUiNoiseLine(line) || isReferenceDatabaseLine(line)) return false
        return lower.contains("without-frame") ||
            lower.contains("without frame") ||
            lower.contains("with-frame") ||
            lower.contains("with frame") ||
            lower.contains("loose") ||
            lower.contains("amoled") ||
            lower.contains("incell") ||
            lower.contains("tft") ||
            lower.contains("fingerprint") ||
            lower.contains("flex") ||
            lower.contains("connector") ||
            lower.contains("bezel") ||
            lower.contains("ic ") ||
            lower.contains("pasting") ||
            lower.contains("paste")
    }

    private fun stripTrailingDomain(input: String): String {
        var cur = input.trim()
        while (TRAILING_DOMAIN_REGEX.containsMatchIn(cur)) {
            cur = cur.replace(TRAILING_DOMAIN_REGEX, "").trim()
        }
        return cur
    }

    private fun isUiNoiseLine(line: String): Boolean {
        val lower = line.lowercase(Locale.US)
        if (lower.startsWith("http://") || lower.startsWith("https://")) return true
        if (lower.length <= 2) return true
        return UI_NOISE_PATTERNS.any { lower == it || (lower.length < 44 && lower.contains(it)) }
    }

    private fun cleanBulletPrefix(line: String): String {
        return line
            .replace(BOLD_WRAP_REGEX, "$1")
            .replace(LEADING_BULLET_REGEX, "")
            .replace(BOLD_WRAP_REGEX, "$1")
            .trim()
    }

    private fun extractTrailingParen(name: String): String? =
        TRAILING_PAREN_REGEX.find(name)?.groupValues?.getOrNull(1)?.trim()?.let { "($it)" }

    private fun stripTrailingParen(name: String): String =
        name.replace(TRAILING_PAREN_REGEX, "").trim()

    private fun extractTrailingNetworkTag(coreName: String): String? =
        TRAILING_NET_REGEX.find(coreName)?.groupValues?.getOrNull(1)?.uppercase(Locale.US)

    private fun stripTrailingNetworkTag(coreName: String): String =
        coreName.replace(TRAILING_NET_REGEX, "").trim()

    private fun isYearParen(parenWithBounds: String): Boolean {
        val inner = parenWithBounds.trim().removePrefix("(").removeSuffix(")").trim()
        return YEAR_PAREN_REGEX.matches(inner)
    }

    private fun isPreservedParenTag(inner: String): Boolean {
        val trimmed = inner.trim()
        if (trimmed.isEmpty() || trimmed.length > 18) return false
        val lower = trimmed.lowercase(Locale.US)
        if (lower in PRESERVED_REGION_OR_TAG_TOKENS) return true
        if (YEAR_PAREN_REGEX.matches(trimmed)) return true
        if (HARDWARE_CODE_PAREN_REGEX.matches(trimmed)) return true
        if (NETWORK_SLASH_PAREN_REGEX.matches(trimmed)) return true
        return false
    }

    private fun normalizeCandidateModel(chunk: String): String? {
        val rawTrimmed = chunk.trim()
        if (rawTrimmed.isEmpty() || rawTrimmed.endsWith('.')) return null
        if (containsJunk(rawTrimmed)) return null
        if (BARE_NUMBER_REGEX.matches(rawTrimmed)) return null

        var working = stripTrailingDomain(rawTrimmed.replace("**", ""))
            .substringBefore(':')
            .substringBefore('–')
            .substringBefore(" — ")
            .substringBefore(" - ")
            .trim()

        if (working.length > 46 || working.endsWith('.')) return null
        if (containsJunk(working)) return null

        // Reject prose sentences on the cleaned chunk before stripping tags
        if (INNER_PROSE_WORDS_REGEX.containsMatchIn(working)) return null

        val preservedTag = TRAILING_PAREN_REGEX.find(working)?.let { match ->
            val inner = match.groupValues[1].trim()
            working = working.removeRange(match.range).trim()
            if (isPreservedParenTag(inner)) "($inner)" else null
        }

        working = working.replace(INLINE_PAREN_REGEX, " ")
            .replace(MULTI_SPACE, " ")
            .trim(' ', ',', '.', ';', '-', '/', '*', '•')

        working = stripTrailingDomain(working)

        if (working.length !in 3..42) return null
        if (BARE_NUMBER_REGEX.matches(working)) return null
        if (containsJunk(working)) return null
        if (INNER_PROSE_WORDS_REGEX.containsMatchIn(working)) return null

        val words = working.split(' ').filter { it.isNotBlank() }
        if (words.isEmpty() || words.size > 6) return null

        val firstLower = words[0].lowercase(Locale.US)
        if (firstLower in LEADING_PROSE_WORDS) return null
        if (words.last().lowercase(Locale.US) in DANGLING_STOP_WORDS) return null

        // Require every final parsed model to start with a recognized brand name
        // (promoting known sub-series like "Narzo" / "Galaxy" only if needed).
        val twoWordLower = if (words.size >= 2) "$firstLower ${words[1].lowercase(Locale.US)}" else ""
        val brandTwoWord = BRAND_CANONICAL_MAP[twoWordLower]
        val brandOneWord = BRAND_CANONICAL_MAP[firstLower]
        val impliedParentBrand = if (brandTwoWord == null && brandOneWord == null) SUBSERIES_TO_BRAND[firstLower] else null

        val canonicalBrand = brandTwoWord ?: brandOneWord ?: impliedParentBrand ?: return null

        val normalizedWords = when {
            brandTwoWord != null -> listOf(canonicalBrand) + words.drop(2)
            brandOneWord != null -> listOf(canonicalBrand) + words.drop(1)
            else -> listOf(canonicalBrand) + words
        }
        if (normalizedWords.size < 2 || normalizedWords.size > 6) return null

        if (working.count { it.isDigit() } == 0 &&
            !working.contains("Lite", ignoreCase = true) &&
            !working.contains("Pro", ignoreCase = true) &&
            !working.contains("Note", ignoreCase = true) &&
            !working.contains("Plus", ignoreCase = true) &&
            !working.contains("Ultra", ignoreCase = true) &&
            !working.contains("Max", ignoreCase = true)
        ) {
            return null
        }

        // Reject two unrelated brands glued together (allow Brand + Sub-series like "Samsung Galaxy", "Realme Narzo", "Google Pixel")
        val leadingBrandWordCount = normalizedWords.count { word ->
            BRAND_CANONICAL_MAP.containsKey(word.lowercase(Locale.US))
        }
        if (leadingBrandWordCount >= 2 && normalizedWords.size >= 3) return null

        // NEVER title-case model suffixes (preserve Y20A, Y20i, Y20G, Y20s, Y20T, U1x, V50e, etc. verbatim!)
        val formattedWords = normalizedWords.joinToString(" ")
        val finalCandidate = if (preservedTag != null) "$formattedWords $preservedTag" else formattedWords
        if (finalCandidate.length > 48 || finalCandidate.endsWith('.')) return null
        return finalCandidate
    }

    private fun inferConfidence(
        contextLine: String,
        extractedPartCodes: List<String>,
        queryIsCode: Boolean,
        normalizedQuery: String
    ): ComboConfidence {
        val upper = contextLine.uppercase(Locale.US)
        if (queryIsCode && looksLikePartCode(normalizedQuery)) {
            return ComboConfidence.SAME_CODE
        }
        if (extractedPartCodes.any { code -> upper.contains(code) }) {
            return ComboConfidence.SAME_CODE
        }
        return ComboConfidence.VERIFY_FLEX
    }

    private fun extractShortNote(line: String, rawChunk: String, modelName: String): String {
        val paren = if (rawChunk.contains('(') && rawChunk.contains(')')) {
            rawChunk.substringAfter('(').substringBefore(')').trim()
        } else if (line.contains('(') && line.contains(')')) {
            line.substringAfter('(').substringBefore(')').trim()
        } else ""
        if (paren.length in 3..36 &&
            !paren.equals(modelName, ignoreCase = true) &&
            !isPreservedParenTag(paren) &&
            !modelName.contains("($paren)", ignoreCase = true) &&
            !containsJunk(paren) &&
            !CONVERSATIONAL_NOTE_REJECTIONS.any { paren.lowercase(Locale.US).contains(it) }
        ) {
            return paren
        }
        val modelCode = MODEL_CODE_REGEX.find(line)?.groupValues?.getOrNull(1).orEmpty()
        if (modelCode.isNotBlank() &&
            !modelName.contains(modelCode, ignoreCase = true) &&
            !looksLikePartCode(modelCode) &&
            !containsJunk(modelCode)
        ) {
            return modelCode
        }
        return ""
    }
}
