package com.glassfinderpro.aakif

import java.util.Locale

/**
 * Pure Kotlin parser that extracts clean, deduplicated cross-compatible phone model lists
 * AND standalone OEM spare-part codes (e.g. `BB50`, `BLP923`, `EB-BA546ABY`) from real
 * Google Search AI Mode (`udm=50`) DOM bullets and text.
 *
 * Strictly rejects shopping prices, ratings, GSMArena release snippets, carousel junk,
 * dangling stop words, bare numbers, and echoed prompts. Preserves legitimate parenthetical
 * tags such as `(V2558)`, `(V2338)`, `(India)`, and `(4G / 5G)` and never fabricates
 * fake `Direct Fit` confidence tags.
 */
object DisplayComboParser {

    private val NON_ALNUM_SPACE = Regex("[^A-Za-z0-9+()\\-/ ]+")
    private val MULTI_SPACE = Regex("\\s+")
    private val LEADING_BULLET_REGEX = Regex("""^(?:[•\-*▪▸→·]\s*|\d{1,2}[.)]\s+)+""")
    private val TRAILING_DOMAIN_REGEX = Regex("""\s+[a-z0-9.-]+\.(?:in|com|net|org|co\.in)\s*$""", RegexOption.IGNORE_CASE)
    private val BARE_DOMAIN_REGEX = Regex("""^[a-z0-9.-]+\.(?:in|com|net|org|co\.in)$""", RegexOption.IGNORE_CASE)
    private val BARE_NUMBER_REGEX = Regex("""^\d{2,5}$""")
    private val RATING_PAREN_REGEX = Regex("""\(\d+\.\d+\)""")
    private val MAH_VALUE_REGEX = Regex("""\b\d{3,5}\s*mah\b""", RegexOption.IGNORE_CASE)
    private val MM_VALUE_REGEX = Regex("""\b\d+(?:\.\d+)?\s*mm\b""", RegexOption.IGNORE_CASE)

    // Standalone OEM part codes (BB50, BB49, BLP923, BM5T, BN57, EB-BA546ABY, BP4K, BA957)
    private val PART_CODE_REGEX = Regex("""\b([A-Z]{2,3}-?[A-Z0-9]{2,11})\b""")
    private val PHONE_MODEL_NUMBER_CODE = Regex("""^(?:CPH\d{4}|RMX\d{4}|SM-[A-Z0-9]{4,8}|M\d{4}[A-Z0-9]{2,5}|V2\d{3}[A-Z]?|2\d{3}[A-Z0-9]{4,6})$""")

    private val EXCLUDED_PART_CODES = setOf(
        "4G", "5G", "3G", "2G", "LTE", "NFC", "USB", "LCD", "TFT", "IPS", "OLED", "AMOLED",
        "FHD", "UHD", "HDR", "PCB", "LED", "SIM", "PIN", "OEM", "ODM", "CPU", "GPU", "RAM", "ROM",
        "MAH", "HZ", "MHZ", "GHZ", "FHD+", "HD+", "CC", "IC", "FE", "GT", "SE", "PRO", "MAX", "LITE",
        "A14", "A15", "A16", "A54", "A55", "A59", "A3X", "A6X", "A6S", "A6T", "A6", "A3",
        "T3X", "T4X", "T5", "T3", "T4", "Y28", "Y29", "Y56", "Y200", "V29", "V30", "V40", "V50", "V70",
        "C55", "C63", "C65", "C85", "F25", "F27", "G84", "G85", "S23", "S24", "S25", "Z9", "Z9X",
        "12R", "13R", "15X", "90X", "2023", "2024", "2025", "2026", "2027", "2028",
        "60HZ", "90HZ", "120HZ", "144HZ", "165HZ", "18W", "33W", "44W", "45W", "65W", "67W", "80W", "100W", "120W"
    )

    // Short high-recall + legacy prompt echo markers
    private val PROMPT_ECHO_MARKERS = listOf(
        "universal compatible display combo",
        "battery model code and compatible",
        "charging board cc board compatible",
        "middle frame housing compatible",
        "sim tray compatible models list",
        "ringer loudspeaker compatible",
        "ear speaker earpiece compatible",
        "back panel rear cover compatible",
        "camera lens glass compatible",
        "power volume button flex compatible",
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

    private val JUNK_SUBSTRINGS = listOf(
        "₹", "$", "€", "%", "★",
        "released", "and touchscreen", "original", "replacement", "compatible",
        "mah", "thickness", "fingerprint", "resolution", "data unavailable",
        "cross-matching", "verified", "double-check", "order stock", "workshop",
        "photo of", "if you share", "model code", "add to cart", "buy now",
        "amazon", "flipkart", "gsmarena", "touchlcdbaba", "combodekho",
        "universaldisplay", "indiamart", "in stock", "out of stock",
        "couldn't find", "cannot find", "no confirmed", "no compatible"
    )

    private val DANGLING_STOP_WORDS = setOf(
        "and", "with", "for", "the", "or", "in", "to", "from",
        "lcd", "display", "combo", "battery", "board", "original"
    )

    private val PHONE_BRAND_REGEX = Regex(
        """\b(OPPO|VIVO|REALME|REDMI|XIAOMI|MI|POCO|SAMSUNG|GALAXY|ONEPLUS|ONE\s+PLUS|IQOO|MOTOROLA|MOTO|INFINIX|TECNO|ITEL|HONOR|HUAWEI|NOKIA|NOTHING|CMF|LAVA|GOOGLE|PIXEL|ASUS|ZTE|NUBIA|LENOVO|SONY|MEIZU|MICROMAX|KARBONN|ALCATEL|TCL)\b""",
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

    fun normalizeModelKey(raw: String): String {
        return raw.trim()
            .replace(NON_ALNUM_SPACE, " ")
            .replace(MULTI_SPACE, " ")
            .trim()
            .uppercase(Locale.US)
    }

    /**
     * Returns true if the user's input itself is a standalone OEM spare-part code
     * (e.g. `BB50`, `BLP923`, `BM5T`, `EB-BA546ABY`).
     */
    fun looksLikePartCode(raw: String): Boolean {
        val clean = raw.trim().uppercase(Locale.US)
        if (clean.contains(' ') || clean.length !in 4..14) return false
        if (!clean.any { it.isLetter() } || !clean.any { it.isDigit() }) return false
        if (clean in EXCLUDED_PART_CODES) return false
        if (PHONE_MODEL_NUMBER_CODE.matches(clean)) return false
        if (PHONE_BRAND_REGEX.containsMatchIn(clean)) return false
        if (!Regex("""^[A-Z]{2,3}-?[A-Z0-9]{2,11}$""").matches(clean)) return false
        // Exclude wattages / battery capacities / refresh rates
        if (clean.endsWith("MAH") || clean.endsWith("HZ") || clean.endsWith("MM") || clean.endsWith("GB")) return false
        return true
    }

    /**
     * Returns true when a line or block is merely an echo of our own prompt or a stub phrase.
     */
    fun isPromptEcho(raw: String): Boolean {
        val lower = raw.trim().lowercase(Locale.US)
        if (lower.isEmpty()) return false
        return PROMPT_ECHO_MARKERS.any { lower.contains(it) }
    }

    /**
     * True only when we extracted genuine AI Mode content (never empty, never just prompt echo).
     */
    fun isMeaningfulAnswer(rawText: String, bullets: List<String> = emptyList()): Boolean {
        val cleanBullets = bullets
            .map { stripTrailingDomain(cleanBulletPrefix(it)) }
            .filter { it.length in 3..140 && !isPromptEcho(it) && !isUiNoiseLine(it) && !containsJunk(it) }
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
        timestampMs: Long = System.currentTimeMillis()
    ): DisplayComboResult = extractComboResult(
        rawText = rawText,
        queryModel = queryModel,
        partType = ComboPartType.fromSparePart(sparePart),
        sourceUrl = sourceUrl,
        bullets = bullets,
        timestampMs = timestampMs
    ).copy(sparePart = sparePart)

    /**
     * Extracts structured panel info, standalone OEM part codes, deduplicated compatible phone
     * models (strictly cleaned of shopping/price/carousel junk), and concise genuine notes.
     */
    fun extractComboResult(
        rawText: String,
        queryModel: String,
        partType: ComboPartType,
        sourceUrl: String,
        bullets: List<String> = emptyList(),
        timestampMs: Long = System.currentTimeMillis()
    ): DisplayComboResult {
        val modelKey = normalizeModelKey(queryModel)
        val displayModel = modelKey.ifBlank { queryModel.trim().uppercase(Locale.US) }
        val targetCompact = modelKey.replace(" ", "")
        val queryIsCode = looksLikePartCode(modelKey)

        val cleanedLines = rawText
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .lineSequence()
            .map { stripTrailingDomain(it.trim().replace(MULTI_SPACE, " ")) }
            .filter { line ->
                line.length in 3..260 &&
                    !isPromptEcho(line) &&
                    !isUiNoiseLine(line) &&
                    !BARE_DOMAIN_REGEX.matches(line) &&
                    !line.startsWith("Model:", ignoreCase = true)
            }
            .toList()

        val cleanedBullets = bullets
            .map { stripTrailingDomain(it.trim().replace(MULTI_SPACE, " ")) }
            .filter { b ->
                b.length in 3..180 &&
                    !isPromptEcho(b) &&
                    !isUiNoiseLine(b) &&
                    !BARE_DOMAIN_REGEX.matches(b) &&
                    !b.startsWith("Model:", ignoreCase = true)
            }

        // Extract standalone OEM part codes separately (BB50, BB49, BLP923, BM5T, BN57, EB-BA546ABY, etc.)
        val extractedCodes = extractPartCodes(cleanedBullets + cleanedLines)
            .filter { !queryIsCode || !it.equals(modelKey, ignoreCase = true) }

        // Detect optional panel metadata if present in the AI reply
        val joinedForPanel = (cleanedBullets + cleanedLines).joinToString(" ")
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

        // Deduplicate with richer-entry preference:
        // If both `Vivo V70 FE 5G` and `Vivo V70 FE 5G (V2558)` appear, keep the richer entry.
        val resultsByKey = linkedMapOf<String, CompatibleComboModel>()
        val baseIndexMap = mutableMapOf<String, String>() // baseKey -> current key in resultsByKey
        val noteLines = mutableListOf<String>()

        fun upsertCandidate(cand: String, contextLine: String, rawChunk: String) {
            val candKey = normalizeModelKey(cand)
            val candCompact = candKey.replace(" ", "")
            if (candCompact.length < 4 || (!queryIsCode && candCompact == targetCompact)) return

            val baseName = cand.replace(Regex("""\s*\([^()]*\)\s*$"""), "").trim()
            val baseKey = normalizeModelKey(baseName)
            val baseCompact = baseKey.replace(" ", "")
            if (!queryIsCode && baseCompact == targetCompact && cand == baseName) return

            val confidence = inferConfidence(contextLine, extractedCodes, queryIsCode, modelKey)
            val note = extractShortNote(contextLine, rawChunk, cand)
            val model = CompatibleComboModel(cand, confidence, note)

            val hasParen = cand.contains('(') && cand.contains(')')
            val existingExact = resultsByKey[candKey]
            if (existingExact != null) {
                if (existingExact.confidence != ComboConfidence.SAME_CODE && confidence == ComboConfidence.SAME_CODE) {
                    resultsByKey[candKey] = model
                }
                return
            }

            val existingForBaseKey = baseIndexMap[baseKey]
            if (existingForBaseKey != null) {
                val existingEntry = resultsByKey[existingForBaseKey]
                val existingHasParen = existingEntry?.name?.contains('(') == true
                if (hasParen && !existingHasParen) {
                    // Upgrade plain entry to richer parenthetical version
                    resultsByKey.remove(existingForBaseKey)
                    resultsByKey[candKey] = model
                    baseIndexMap[baseKey] = candKey
                    return
                }
                if (!hasParen && existingHasParen) {
                    // Keep existing richer parenthetical entry
                    return
                }
            }

            if (resultsByKey.size >= 40) return
            resultsByKey[candKey] = model
            baseIndexMap.putIfAbsent(baseKey, candKey)
        }

        fun consumeCandidateLine(line: String, fromDomBullet: Boolean) {
            if (isGenuineTechnicianNote(line) && noteLines.size < 3) {
                noteLines.add(cleanBulletPrefix(line))
            }
            if (containsJunk(line)) return
            if (line.endsWith('.')) return

            val stripped = stripTrailingDomain(cleanBulletPrefix(line))
            if (stripped.length < 3 || BARE_NUMBER_REGEX.matches(stripped)) return
            if (looksLikePartCode(stripped)) return

            val isTextBullet = line.startsWith("•") || line.startsWith("-") || line.startsWith("*") ||
                line.startsWith("▪") || line.startsWith("▸") ||
                Regex("""^\d{1,2}[.)]\s+""").containsMatchIn(line)

            val candidateChunks = mutableListOf<String>()
            when {
                hasSlashOutsideParens(stripped) && PHONE_BRAND_REGEX.containsMatchIn(stripped) -> {
                    candidateChunks.addAll(splitOutsideParens(stripped, " / "))
                }
                stripped.contains(",") && (fromDomBullet || isTextBullet) && PHONE_BRAND_REGEX.containsMatchIn(stripped) -> {
                    candidateChunks.addAll(stripped.split(","))
                }
                (fromDomBullet || isTextBullet) && PHONE_BRAND_REGEX.containsMatchIn(stripped) -> {
                    candidateChunks.add(stripped)
                }
                stripped.length <= 42 && PHONE_BRAND_REGEX.containsMatchIn(stripped) -> {
                    candidateChunks.add(stripped)
                }
                else -> {
                    // Only extract inline brand mentions from crisp short lines, never prose paragraphs
                    return
                }
            }

            for (rawChunk in candidateChunks) {
                val cand = normalizeCandidateModel(rawChunk) ?: continue
                upsertCandidate(cand, line, rawChunk)
                if (resultsByKey.size >= 40) return
            }
        }

        // Priority 1: real DOM <li> bullets from Google AI Mode answer container
        for (bullet in cleanedBullets) {
            consumeCandidateLine(bullet, fromDomBullet = true)
            if (resultsByKey.size >= 40) break
        }
        // Priority 2: fallback lines from cleaned non-echo answer container
        if (resultsByKey.size < 40) {
            for (line in cleanedLines) {
                consumeCandidateLine(line, fromDomBullet = false)
                if (resultsByKey.size >= 40) break
            }
        }

        val excerptSource = if (cleanedBullets.isNotEmpty()) {
            cleanedBullets.take(30).joinToString("\n") { "• ${cleanBulletPrefix(it)}" }
        } else {
            cleanedLines.filter { it.length >= 6 && !containsJunk(it) }.take(20).joinToString("\n")
        }.take(2400)

        return DisplayComboResult(
            modelKey = modelKey,
            displayModel = displayModel,
            partType = partType,
            panelSummary = panelSummary,
            compatibleModels = resultsByKey.values.toList(),
            partCodes = extractedCodes,
            notes = noteLines.distinct().joinToString("\n"),
            rawExcerpt = excerptSource,
            sourceUrl = sourceUrl,
            updatedAtMs = timestampMs,
            fromCache = false
        )
    }

    /**
     * Extracts standalone uppercase OEM part codes (`BB50`, `BB49`, `BLP923`, `BM5T`, `BN57`,
     * `EB-BA546ABY`, `BP4K`, `BA957`) without mixing in phone model names or capacities.
     */
    fun extractPartCodes(lines: List<String>): List<String> {
        val found = linkedSetOf<String>()
        for (rawLine in lines) {
            val line = stripTrailingDomain(cleanBulletPrefix(rawLine))
            if (line.isBlank() || isPromptEcho(line) || isUiNoiseLine(line)) continue
            if (line.contains('₹') || line.contains('$') || line.contains('€')) continue
            if (line.contains("released", ignoreCase = true)) continue

            PART_CODE_REGEX.findAll(line).forEach { match ->
                val token = match.groupValues[1].uppercase(Locale.US)
                if (!looksLikePartCode(token)) return@forEach

                // Skip tokens immediately preceded by a phone brand (e.g. "OPPO A6X", "Vivo T5", "Realme C85")
                val before = line.substring(0, match.range.first).trimEnd()
                val prevWord = before.substringAfterLast(' ').replace(Regex("[^A-Za-z]"), "")
                val after = line.substring(match.range.last + 1)
                val insideModelParens = before.endsWith("(") && after.startsWith(")") &&
                    PHONE_BRAND_REGEX.containsMatchIn(before)
                if (insideModelParens) return@forEach
                if (prevWord.isNotEmpty() && PHONE_BRAND_REGEX.matches(prevWord)) return@forEach

                // Also skip tokens inside phone model phrases like "Vivo V70 FE 5G" or "OPPO A6t Pro"
                val rawToken = match.value
                if (rawToken.any { it.isLowerCase() }) return@forEach // Part codes are uppercase (BB50, BLP923), not "A6x"

                found.add(token)
                if (found.size >= 8) return found.toList()
            }
        }
        return found.toList()
    }

    private fun containsJunk(raw: String): Boolean {
        val lower = raw.lowercase(Locale.US)
        if (RATING_PAREN_REGEX.containsMatchIn(raw)) return true
        if (MAH_VALUE_REGEX.containsMatchIn(raw)) return true
        if (MM_VALUE_REGEX.containsMatchIn(raw)) return true
        return JUNK_SUBSTRINGS.any { lower.contains(it) }
    }

    private fun isGenuineTechnicianNote(line: String): Boolean {
        if (line.length !in 18..120) return false
        val lower = line.lowercase(Locale.US)
        if (containsJunk(line) || isPromptEcho(line) || isUiNoiseLine(line)) return false
        if (lower.contains("released") || lower.contains("if you share") || lower.contains("unavailable")) return false
        return lower.contains("flex") ||
            lower.contains("connector") ||
            lower.contains("bezel") ||
            lower.contains("pin ") ||
            lower.contains("ic ") ||
            lower.contains("frame")
    }

    private fun hasSlashOutsideParens(s: String): Boolean {
        var depth = 0
        var i = 0
        while (i < s.length) {
            when (s[i]) {
                '(' -> depth++
                ')' -> if (depth > 0) depth--
                '/' -> if (depth == 0 && i > 0 && i + 1 < s.length && s[i - 1] == ' ' && s[i + 1] == ' ') {
                    return true
                }
            }
            i++
        }
        return false
    }

    private fun splitOutsideParens(s: String, delimiter: String): List<String> {
        val out = mutableListOf<String>()
        var depth = 0
        var start = 0
        var i = 0
        while (i <= s.length - delimiter.length) {
            when (s[i]) {
                '(' -> depth++
                ')' -> if (depth > 0) depth--
            }
            if (depth == 0 && s.startsWith(delimiter, i)) {
                out.add(s.substring(start, i))
                i += delimiter.length
                start = i
                continue
            }
            i++
        }
        out.add(s.substring(start))
        return out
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
            .replace(Regex("""^\*\*(.*?)\*\*"""), "$1")
            .replace(LEADING_BULLET_REGEX, "")
            .replace(Regex("""^\*\*(.*?)\*\*"""), "$1")
            .trim()
    }

    /**
     * Preserves valid parenthetical region/model/network tags such as `(India)`, `(V2558)`,
     * `(V2338)`, and `(4G / 5G)` while dropping descriptive note parentheticals.
     */
    private fun isPreservedParenTag(inner: String): Boolean {
        val trimmed = inner.trim()
        if (trimmed.isEmpty() || trimmed.length > 18) return false
        val lower = trimmed.lowercase(Locale.US)
        val regionOrVariantTokens = setOf(
            "india", "indian", "global", "china", "cn", "in", "eu", "us", "4g", "5g",
            "4g / 5g", "4g/5g", "5g / 4g", "nfc", "lte", "dual sim", "pro", "plus", "lite", "neo", "se"
        )
        if (lower in regionOrVariantTokens) return true
        if (Regex("""^[A-Za-z]{1,4}-?\d{3,5}[A-Za-z0-9]*$""").matches(trimmed)) return true
        if (Regex("""^(?:4G|5G|LTE)(?:\s*/\s*(?:4G|5G|LTE))+$""", RegexOption.IGNORE_CASE).matches(trimmed)) return true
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

        if (working.length > 42 || working.endsWith('.')) return null
        if (containsJunk(working)) return null

        // Extract trailing parenthetical tag if present and preserve only region/code/network tags
        val preservedTag = Regex("""\s*\(([^()]{1,40})\)\s*$""").find(working)?.let { match ->
            val inner = match.groupValues[1].trim()
            working = working.removeRange(match.range).trim()
            if (isPreservedParenTag(inner)) "($inner)" else null
        }

        // Remove any remaining inline descriptive parentheticals
        working = working.replace(Regex("""\([^()]*\)"""), " ")

        working = working
            .replace(MULTI_SPACE, " ")
            .trim(' ', ',', '.', ';', '-', '/', '*', '•')

        working = stripTrailingDomain(working)

        if (working.length !in 4..42) return null
        if (BARE_NUMBER_REGEX.matches(working)) return null
        if (!PHONE_BRAND_REGEX.containsMatchIn(working)) return null
        if (containsJunk(working)) return null

        val words = working.split(' ').filter { it.isNotBlank() }
        if (words.isEmpty() || words.size > 6) return null

        // Reject strings ending with dangling stop words ("Vivo V70 FE 5G And", "OPPO A3 Combo", etc.)
        if (words.last().lowercase(Locale.US) in DANGLING_STOP_WORDS) return null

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

        // Reject generic brand-only prose fragments like "Vivo iQOO Oppo Realme"
        val brandWordCount = words.count { PHONE_BRAND_REGEX.matches(it) }
        if (brandWordCount >= 2 && words.size >= 3) return null

        val formattedWords = words.joinToString(" ") { w ->
            val upper = w.uppercase(Locale.US)
            when {
                upper in setOf("OPPO", "VIVO", "IQOO", "CMF", "ZTE", "LG", "SE", "FE", "GT", "4G", "5G", "HD", "FHD", "NFC") ->
                    if (w == "iQOO") "iQOO" else if (w == "Vivo") "Vivo" else upper
                w.any { it.isLowerCase() } && w.any { it.isUpperCase() || it.isDigit() } -> w
                w.any { it.isDigit() } && w.length <= 5 -> w
                w.all { it.isLowerCase() } -> w.replaceFirstChar { it.titlecase(Locale.US) }
                else -> w
            }
        }

        val finalCandidate = if (preservedTag != null) "$formattedWords $preservedTag" else formattedWords
        if (finalCandidate.length > 42 || finalCandidate.endsWith('.')) return null
        return finalCandidate
    }

    /**
     * Honest confidence classification: ONLY marks [ComboConfidence.SAME_CODE] when a line or
     * lookup explicitly shares a confirmed OEM part code. Never fabricates `Direct Fit`.
     */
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
            !containsJunk(paren)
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
