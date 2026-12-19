package com.glassfinderpro.aakif

import java.util.Locale

/**
 * Pure Kotlin parser that extracts clean, deduplicated cross-compatible phone model lists,
 * real section metadata (`marketTag`, `fitTag`), standalone OEM/aftermarket part codes, and
 * concise technical fitment notes from Google Search AI Mode (`udm=50`) DOM bullets and text.
 *
 * - Splits slash-separated model pairs outside parentheses (`Vivo V27 5G / Vivo V27 Pro 5G`)
 *   while preserving parentheticals (`Vivo Y29 (4G / 5G)`, `Vivo T2 Pro 5G (V2321)`).
 * - Deduplicates variants smartly without collapsing distinct `4G` vs `5G` or `Pro`/`Lite`/`SE`/`Plus` models.
 * - Rejects conversational/question filler in `Fitment Notes` as well as shopping/price/carousel spam.
 */
object DisplayComboParser {

    private val NON_ALNUM_SPACE = Regex("[^A-Za-z0-9+()\\-/ ]+")
    private val MULTI_SPACE = Regex("\\s+")
    private val LEADING_BULLET_REGEX = Regex("""^(?:[•\-*▪▸→·]\s*|\d{1,2}[.)]\s+)+""")
    private val TRAILING_DOMAIN_REGEX = Regex("""\s+[a-z0-9.-]+\.(?:in|com|net|org|co\.in)(?:\s*\+\d+)?\s*$""", RegexOption.IGNORE_CASE)
    private val BARE_DOMAIN_REGEX = Regex("""^[a-z0-9.-]+\.(?:in|com|net|org|co\.in)$""", RegexOption.IGNORE_CASE)
    private val BARE_NUMBER_REGEX = Regex("""^\d{2,5}$""")
    private val RATING_PAREN_REGEX = Regex("""\(\d+\.\d+\)""")
    private val MAH_VALUE_REGEX = Regex("""\b\d{3,5}\s*mah\b""", RegexOption.IGNORE_CASE)
    private val MM_VALUE_REGEX = Regex("""\b\d+(?:\.\d+)?\s*mm\b""", RegexOption.IGNORE_CASE)
    private val TRAILING_PAREN_REGEX = Regex("""\s*\(([^()]{1,40})\)\s*$""")
    private val TRAILING_NET_REGEX = Regex("""\b(4G|5G)\b\s*$""", RegexOption.IGNORE_CASE)

    // Standalone OEM/aftermarket part codes (BB50, BB49, BLP923, BM5T, BN57, EB-BA546ABY, BP4K, BA957)
    private val PART_CODE_REGEX = Regex("""\b([A-Z]{2,3}-?[A-Z0-9]{2,11})\b""")
    private val PHONE_MODEL_NUMBER_CODE = Regex("""^(?:CPH\d{4}|RMX\d{4}|SM-[A-Z0-9]{4,8}|M\d{4}[A-Z0-9]{2,5}|V2\d{3}[A-Z]?|2\d{3}[A-Z0-9]{4,6})$""")

    private val EXCLUDED_PART_CODES = setOf(
        "4G", "5G", "3G", "2G", "LTE", "NFC", "USB", "LCD", "TFT", "IPS", "OLED", "AMOLED",
        "FHD", "UHD", "HDR", "PCB", "LED", "SIM", "PIN", "OEM", "ODM", "CPU", "GPU", "RAM", "ROM",
        "MAH", "HZ", "MHZ", "GHZ", "FHD+", "HD+", "CC", "IC", "FE", "GT", "SE", "PRO", "MAX", "LITE",
        "A14", "A15", "A16", "A54", "A55", "A59", "A3X", "A6X", "A6S", "A6T", "A6", "A3",
        "T2", "T3X", "T4X", "T5", "T3", "T4", "Y28", "Y29", "Y56", "Y78", "Y200", "Y300",
        "S16", "S17E", "V27", "V29", "V29E", "V30", "V30E", "V40", "V50", "V70", "Z7",
        "C55", "C63", "C65", "C85", "F25", "F27", "G84", "G85", "S23", "S24", "S25", "Z9", "Z9X",
        "12R", "13R", "15X", "90X", "2023", "2024", "2025", "2026", "2027", "2028",
        "60HZ", "90HZ", "120HZ", "144HZ", "165HZ", "18W", "33W", "44W", "45W", "65W", "67W", "80W", "100W", "120W"
    )

    // Prompt echo markers (current high-recall + legacy prompts)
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
        if (!Regex("""^[A-Z]{2,3}-?[A-Z0-9]{2,11}$""").matches(clean)) return false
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

    fun isMeaningfulAnswer(rawText: String, bullets: List<String> = emptyList()): Boolean {
        val cleanBullets = bullets
            .map { stripTrailingDomain(cleanBulletPrefix(it)) }
            .filter { it.length in 3..180 && !isPromptEcho(it) && !isUiNoiseLine(it) && !containsJunk(it) }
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
     * Extracts structured panel info, standalone OEM/aftermarket part codes, smartly deduplicated
     * compatible phone models (preserving `(V2321)` / `(4G / 5G)` and splitting slash pairs outside
     * parens), real `marketTag` / `fitTag` metadata, and strictly filtered technical `Fitment Notes`.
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
            b.text.length in 3..220 &&
                !isPromptEcho(b.text) &&
                !isUiNoiseLine(b.text) &&
                !BARE_DOMAIN_REGEX.matches(b.text) &&
                !b.text.startsWith("Model:", ignoreCase = true) &&
                !isSkippedHeading(b.sectionHeading)
        }

        val cleanedBulletTexts = effectiveStructuredBullets.map { it.text }

        // Extract standalone OEM/aftermarket part codes separately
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

        // Smart deduplication merging e.g. `Vivo T2 Pro (V2321)` + `Vivo T2 Pro 5G` -> `Vivo T2 Pro 5G (V2321)`
        // while keeping `OPPO A6x 4G` vs `OPPO A6x 5G` and `V27 5G` vs `V27 Pro 5G` strictly separate!
        val resultsByKey = linkedMapOf<String, CompatibleComboModel>()
        val baseIndexMap = mutableMapOf<String, MutableList<String>>() // baseKey (no net/paren) -> list of keys in resultsByKey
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
            val coreNoNet = stripTrailingNetworkTag(
                if (existingCore.length >= incomingCore.length) existingCore else incomingCore
            )
            val mergedNet = existingNet ?: incomingNet
            val rebuiltName = buildString {
                append(coreNoNet)
                if (!mergedNet.isNullOrBlank()) {
                    append(' ')
                    append(mergedNet.uppercase(Locale.US))
                }
                if (!mergedParen.isNullOrBlank()) {
                    append(' ')
                    append(mergedParen)
                }
            }.trim()

            return CompatibleComboModel(
                name = rebuiltName,
                confidence = if (existing.confidence == ComboConfidence.SAME_CODE || incoming.confidence == ComboConfidence.SAME_CODE) {
                    ComboConfidence.SAME_CODE
                } else {
                    ComboConfidence.VERIFY_FLEX
                },
                note = existing.note.ifBlank { incoming.note },
                marketTag = existing.marketTag ?: incoming.marketTag,
                fitTag = existing.fitTag ?: incoming.fitTag
            )
        }

        fun upsertCandidate(
            cand: String,
            contextLine: String,
            rawChunk: String,
            sectionHeading: String,
            fromDomBullet: Boolean
        ) {
            val candKey = normalizeModelKey(cand)
            val candCompact = candKey.replace(" ", "")
            if (candCompact.length < 4) return

            val parenTag = extractTrailingParen(cand)
            val coreNoParen = stripTrailingParen(cand)
            val netTag = extractTrailingNetworkTag(coreNoParen)
            val baseNoNet = stripTrailingNetworkTag(coreNoParen)
            val baseKey = normalizeModelKey(baseNoNet)

            // Skip bare identical echo of the queried model (no code/variant info),
            // BUT keep richer variants such as `Vivo T2 Pro 5G (V2321)` or `OPPO A6x 4G`!
            val isExactBareQueryMatch = !queryIsCode &&
                candCompact == targetCompact &&
                parenTag == null &&
                netTag == null
            if (isExactBareQueryMatch) return
            if (!queryIsCode && candCompact == targetCompact && !fromDomBullet) return

            val confidence = inferConfidence(contextLine, extractedCodes, queryIsCode, modelKey)
            val note = extractShortNote(contextLine, rawChunk, cand)
            val marketTag = inferMarketTag(sectionHeading, contextLine, cand)
            val fitTag = inferFitTag(sectionHeading, contextLine)
            val incoming = CompatibleComboModel(
                name = cand,
                confidence = confidence,
                note = note,
                marketTag = marketTag,
                fitTag = fitTag
            )

            // Exact normalized match -> enrich metadata in place
            val existingExact = resultsByKey[candKey]
            if (existingExact != null) {
                resultsByKey[candKey] = mergeModelInfo(existingExact, incoming)
                return
            }

            // Check same base model (ignoring trailing 4G/5G and trailing parenthetical ONLY when networks don't conflict)
            val candidateKeys = baseIndexMap[baseKey].orEmpty()
            for (existingKey in candidateKeys) {
                val existingEntry = resultsByKey[existingKey] ?: continue
                val existingCore = stripTrailingParen(existingEntry.name)
                val existingNet = extractTrailingNetworkTag(existingCore)
                val existingParen = extractTrailingParen(existingEntry.name)
                // Keep distinct 4G vs 5G models strictly separate (e.g. OPPO A6x 4G vs OPPO A6x 5G)
                val conflictingNet = existingNet != null && netTag != null && !existingNet.equals(netTag, ignoreCase = true)
                if (conflictingNet) continue
                // Keep distinct region parens separate if both have different non-code parens
                val conflictingParen = existingParen != null && parenTag != null && !existingParen.equals(parenTag, ignoreCase = true)
                if (conflictingParen) continue

                val merged = mergeModelInfo(existingEntry, incoming)
                val mergedKey = normalizeModelKey(merged.name)
                if (mergedKey == existingKey) {
                    resultsByKey[existingKey] = merged
                } else {
                    // Replace key in-place preserving list order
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

            if (resultsByKey.size >= 50) return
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
                    candidateChunks.addAll(splitSlashOutsideParens(stripped))
                }
                stripped.contains(",") && (fromDomBullet || isTextBullet) && PHONE_BRAND_REGEX.containsMatchIn(stripped) -> {
                    candidateChunks.addAll(stripped.split(","))
                }
                (fromDomBullet || isTextBullet) && PHONE_BRAND_REGEX.containsMatchIn(stripped) -> {
                    candidateChunks.add(stripped)
                }
                stripped.length <= 48 && PHONE_BRAND_REGEX.containsMatchIn(stripped) -> {
                    candidateChunks.add(stripped)
                }
                else -> return
            }

            for (rawChunk in candidateChunks) {
                val cand = normalizeCandidateModel(rawChunk) ?: continue
                upsertCandidate(
                    cand = cand,
                    contextLine = line,
                    rawChunk = rawChunk,
                    sectionHeading = sectionHeading,
                    fromDomBullet = fromDomBullet
                )
                if (resultsByKey.size >= 50) return
            }
        }

        // Priority 1: real DOM bullets WITH section heading context (including follow-up replies)
        for (item in effectiveStructuredBullets) {
            consumeCandidateLine(item.text, item.sectionHeading, fromDomBullet = true)
            if (resultsByKey.size >= 50) break
        }
        // Priority 2: fallback lines from cleaned non-echo answer text (tracking headings as we scan)
        if (resultsByKey.size < 50) {
            var currentHeading = ""
            for (line in cleanedLines) {
                if (isHeadingLine(line)) {
                    currentHeading = line
                    continue
                }
                consumeCandidateLine(line, currentHeading, fromDomBullet = false)
                if (resultsByKey.size >= 50) break
            }
        }

        val excerptSource = if (cleanedBulletTexts.isNotEmpty()) {
            cleanedBulletTexts.take(40).joinToString("\n") { "• ${cleanBulletPrefix(it)}" }
        } else {
            cleanedLines.filter { it.length >= 6 && !containsJunk(it) }.take(24).joinToString("\n")
        }.take(2800)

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
     * Extracts standalone uppercase OEM/aftermarket part codes (`BB50`, `BB49`, `BLP923`, `BM5T`,
     * `BN57`, `EB-BA546ABY`, `BP4K`, `BA957`) without mixing in phone model names or capacities.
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

                val before = line.substring(0, match.range.first).trimEnd()
                val prevWord = before.substringAfterLast(' ').replace(Regex("[^A-Za-z]"), "")
                val after = line.substring(match.range.last + 1)
                val insideModelParens = before.endsWith("(") && after.startsWith(")") &&
                    PHONE_BRAND_REGEX.containsMatchIn(before)
                if (insideModelParens) return@forEach
                if (prevWord.isNotEmpty() && PHONE_BRAND_REGEX.matches(prevWord)) return@forEach

                val rawToken = match.value
                if (rawToken.any { it.isLowerCase() }) return@forEach

                found.add(token)
                if (found.size >= 8) return found.toList()
            }
        }
        return found.toList()
    }

    private fun isHeadingLine(line: String): Boolean {
        if (line.length !in 4..85) return false
        val lower = line.lowercase(Locale.US)
        if (line.endsWith(':')) return true
        return lower.contains("sold in india") ||
            lower.contains("global models") ||
            lower.contains("imported models") ||
            lower.contains("international models") ||
            lower.contains("aftermarket") ||
            lower.contains("why it might not match")
    }

    /**
     * Real market tag strictly inferred from actual AI Mode section heading or explicit line text.
     */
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

    /**
     * Real fitment tag strictly inferred from actual AI Mode section heading or line text.
     */
    private fun inferFitTag(sectionHeading: String, contextLine: String): String? {
        val combined = "$sectionHeading $contextLine".lowercase(Locale.US)
        return when {
            combined.contains("without-frame") || combined.contains("without frame") || combined.contains("loose") ->
                "Without-Frame"
            combined.contains("aftermarket") || combined.contains("universal") ->
                "Aftermarket / Universal"
            Regex("""\b(oem|original)\b""").containsMatchIn(combined) && !combined.contains("100% original") ->
                "OEM"
            else -> null
        }
    }

    private fun containsJunk(raw: String): Boolean {
        val lower = raw.lowercase(Locale.US)
        if (RATING_PAREN_REGEX.containsMatchIn(raw)) return true
        if (MAH_VALUE_REGEX.containsMatchIn(raw)) return true
        if (MM_VALUE_REGEX.containsMatchIn(raw)) return true
        return JUNK_SUBSTRINGS.any { lower.contains(it) }
    }

    /**
     * Keeps ONLY concise technical fitment warnings and rejects ALL conversational/question filler.
     */
    private fun isGenuineTechnicianNote(line: String): Boolean {
        if (line.length !in 16..120) return false
        val lower = line.lowercase(Locale.US)
        if (line.contains('?')) return false
        if (CONVERSATIONAL_NOTE_REJECTIONS.any { lower.contains(it) }) return false
        if (containsJunk(line) || isPromptEcho(line) || isUiNoiseLine(line)) return false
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

    private fun hasSlashOutsideParens(s: String): Boolean {
        var depth = 0
        var i = 0
        while (i < s.length) {
            when (s[i]) {
                '(' -> depth++
                ')' -> if (depth > 0) depth--
                '/' -> if (depth == 0) {
                    val left = s.substring(0, i).trim()
                    val right = s.substring(i + 1).trim()
                    if (left.length >= 3 && right.length >= 3 &&
                        (PHONE_BRAND_REGEX.containsMatchIn(left) || PHONE_BRAND_REGEX.containsMatchIn(right))
                    ) {
                        return true
                    }
                }
            }
            i++
        }
        return false
    }

    private fun splitSlashOutsideParens(s: String): List<String> {
        val out = mutableListOf<String>()
        var depth = 0
        var start = 0
        for (i in s.indices) {
            when (s[i]) {
                '(' -> depth++
                ')' -> if (depth > 0) depth--
                '/' -> if (depth == 0) {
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

    private fun extractTrailingParen(name: String): String? =
        TRAILING_PAREN_REGEX.find(name)?.groupValues?.getOrNull(1)?.trim()?.let { "($it)" }

    private fun stripTrailingParen(name: String): String =
        name.replace(TRAILING_PAREN_REGEX, "").trim()

    private fun extractTrailingNetworkTag(coreName: String): String? =
        TRAILING_NET_REGEX.find(coreName)?.groupValues?.getOrNull(1)?.uppercase(Locale.US)

    private fun stripTrailingNetworkTag(coreName: String): String =
        coreName.replace(TRAILING_NET_REGEX, "").trim()

    /**
     * Preserves valid parenthetical region/model/network tags such as `(India)`, `(V2321)`,
     * `(V2558)`, `(V2338)`, and `(4G / 5G)` while dropping descriptive note parentheticals.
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

        if (working.length > 46 || working.endsWith('.')) return null
        if (containsJunk(working)) return null

        // Extract trailing parenthetical tag if present and preserve only region/code/network tags
        val preservedTag = TRAILING_PAREN_REGEX.find(working)?.let { match ->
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

        if (working.length !in 4..44) return null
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

        val brandWordCount = words.count { PHONE_BRAND_REGEX.matches(it) }
        if (brandWordCount >= 2 && words.size >= 3) return null

        val formattedWords = words.joinToString(" ") { w ->
            val upper = w.uppercase(Locale.US)
            when {
                upper in setOf("OPPO", "VIVO", "IQOO", "CMF", "ZTE", "LG", "SE", "FE", "GT", "4G", "5G", "HD", "FHD", "NFC") ->
                    if (w.equals("iQOO", ignoreCase = true)) "iQOO" else if (w.equals("Vivo", ignoreCase = true)) "Vivo" else upper
                w.any { it.isLowerCase() } && w.any { it.isUpperCase() || it.isDigit() } -> w
                w.any { it.isDigit() } && w.length <= 5 -> w
                w.all { it.isLowerCase() } -> w.replaceFirstChar { it.titlecase(Locale.US) }
                else -> w
            }
        }

        val finalCandidate = if (preservedTag != null) "$formattedWords $preservedTag" else formattedWords
        if (finalCandidate.length > 46 || finalCandidate.endsWith('.')) return null
        return finalCandidate
    }

    /**
     * Honest confidence classification: ONLY marks [ComboConfidence.SAME_CODE] when a line or
     * lookup explicitly shares a confirmed OEM/aftermarket part code.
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
