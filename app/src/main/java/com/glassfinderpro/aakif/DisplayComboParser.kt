package com.glassfinderpro.aakif

import java.util.Locale

/**
 * Pure Kotlin parser that extracts clean, deduplicated cross-compatible phone model lists
 * from real Google Search AI Mode (`udm=50`) DOM bullets (`<li>`) and text.
 *
 * Strips leading bullet markers, trailing bare domain suffixes (e.g. `universaldisplay.in`),
 * echoed prompt instructions, and search chrome while preserving legitimate parenthetical tags
 * such as `(India)`, `(V2338)`, and `(4G / 5G)` as well as exact model casing.
 */
object DisplayComboParser {

    private val NON_ALNUM_SPACE = Regex("[^A-Za-z0-9+()\\-/ ]+")
    private val MULTI_SPACE = Regex("\\s+")
    private val LEADING_BULLET_REGEX = Regex("""^(?:[•\-*▪▸→·]\s*|\d{1,2}[.)]\s+)+""")
    private val TRAILING_DOMAIN_REGEX = Regex("""\s+[a-z0-9.-]+\.(?:in|com|net|org|co\.in)\s*$""", RegexOption.IGNORE_CASE)
    private val BARE_DOMAIN_REGEX = Regex("""^[a-z0-9.-]+\.(?:in|com|net|org|co\.in)$""", RegexOption.IGNORE_CASE)

    // Prompt sentences echoed back inside Google AI Mode's query header
    private val PROMPT_ECHO_MARKERS = listOf(
        "act as a mobile spare-parts",
        "mobile spare-parts compatibility expert",
        "indian repair technicians",
        "when i send a phone model name",
        "aftermarket lcd/oled display combo",
        "internal mobile battery",
        "same capacity, dimensions",
        "charging connector sub-board",
        "middle frame / housing",
        "sim card tray / holder",
        "ringer module / loudspeaker",
        "ear speaker / earpiece",
        "back panel / rear battery",
        "rear camera lens glass",
        "power on-off & volume",
        "infinix, tecno, itel",
        "output only a clean bulleted list",
        "output only",
        "zero introductory",
        "zero explanations",
        "zero extra messages",
        "ai mode reply for",
        "ask anything",
        "all mode"
    )

    // Known phone brands for recognizing legitimate cross-compatible models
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
        "copyright", "google search", "flipkart", "amazon", "youtube", "reddit",
        "gsmarena", "indiamart", "cookie", "before you continue", "accept all",
        "reject all", "settings", "try again", "no results", "disclaimer",
        "sponsored", "web results", "copy link", "share", "helpful", "not helpful",
        "thinking", "searching the web", "generating", "quick answers",
        "can make mistakes", "learn about ai", "view more", "show less",
        "search labs", "new chat", "delete", "history", "dark theme", "safe search",
        "send feedback", "help", "about", "advertising", "business", "how search works"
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
            .filter { it.length in 3..140 && !isPromptEcho(it) && !isUiNoiseLine(it) }
        if (cleanBullets.any { PHONE_BRAND_REGEX.containsMatchIn(it) }) return true

        val nonEchoLines = rawText
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .lineSequence()
            .map { it.trim() }
            .filter { it.length >= 6 && !isPromptEcho(it) && !isUiNoiseLine(it) }
            .toList()

        if (nonEchoLines.isEmpty()) return false
        val joined = nonEchoLines.joinToString("\n")
        return joined.length >= 30 && PHONE_BRAND_REGEX.containsMatchIn(joined)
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
     * Extracts structured panel info, cross-compatible phone models, and notes from
     * real DOM `<li>` bullets and/or plain text scraped from Google AI Mode.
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

        // Filter out echoed prompt sentences & Google chrome from raw text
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

        val seenKeys = mutableSetOf<String>()
        val compatible = mutableListOf<CompatibleComboModel>()
        val noteLines = mutableListOf<String>()

        fun consumeCandidateLine(line: String, fromDomBullet: Boolean) {
            val lower = line.lowercase(Locale.US)
            if (isNoteLine(lower) && noteLines.size < 4 && line.length in 22..220) {
                noteLines.add(cleanBulletPrefix(line))
            }

            val stripped = stripTrailingDomain(cleanBulletPrefix(line))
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
                stripped.length <= 72 && PHONE_BRAND_REGEX.containsMatchIn(stripped) -> {
                    candidateChunks.add(stripped)
                }
                else -> {
                    val inlineRegex = Regex(
                        """\b((?:OPPO|VIVO|REALME|REDMI|XIAOMI|POCO|SAMSUNG\s+GALAXY|GALAXY|ONEPLUS|IQOO|MOTOROLA|MOTO|INFINIX|TECNO|ITEL|HONOR|NOKIA|NOTHING|CMF|LAVA|GOOGLE\s+PIXEL|PIXEL)\s+[A-Z0-9][A-Za-z0-9+ ]{0,26}(?:\s*\([^)]{1,24}\))?)(?=\s*(?:[,.;:/\n]|and\b|or\b|is\b|are\b|has\b|with\b|also\b|share|same|combo|folder|display|lcd|oled|screen|touch|battery|charging|$))""",
                        RegexOption.IGNORE_CASE
                    )
                    inlineRegex.findAll(stripped).forEach { m ->
                        candidateChunks.add(m.groupValues[1])
                    }
                }
            }

            for (rawChunk in candidateChunks) {
                val cand = normalizeCandidateModel(rawChunk) ?: continue
                val candKey = normalizeModelKey(cand)
                val candCompact = candKey.replace(" ", "")
                if (candCompact.length < 4 || candCompact == targetCompact) continue
                if (!seenKeys.add(candKey)) continue

                val confidence = inferConfidence(line, fromDomBullet)
                val note = extractShortNote(line, rawChunk, cand)
                compatible.add(CompatibleComboModel(cand, confidence, note))
                if (compatible.size >= 40) return
            }
        }

        // Priority 1: real DOM <li> bullets from Google AI Mode
        for (bullet in cleanedBullets) {
            consumeCandidateLine(bullet, fromDomBullet = true)
            if (compatible.size >= 40) break
        }
        // Priority 2: fallback / additional lines from non-echo main content
        if (compatible.size < 40) {
            for (line in cleanedLines) {
                consumeCandidateLine(line, fromDomBullet = false)
                if (compatible.size >= 40) break
            }
        }

        val excerptSource = if (cleanedBullets.isNotEmpty() && compatible.isNotEmpty()) {
            cleanedBullets.take(30).joinToString("\n") { "• ${cleanBulletPrefix(it)}" }
        } else {
            cleanedLines.filter { it.length >= 10 }.take(24).joinToString("\n")
        }.take(2400)

        return DisplayComboResult(
            modelKey = modelKey,
            displayModel = displayModel,
            partType = partType,
            panelSummary = panelSummary,
            compatibleModels = compatible,
            notes = noteLines.distinct().joinToString("\n"),
            rawExcerpt = excerptSource,
            sourceUrl = sourceUrl,
            updatedAtMs = timestampMs,
            fromCache = false
        )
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

    private fun isNoteLine(lower: String): Boolean {
        return lower.contains("connector") ||
            lower.contains("flex") ||
            lower.contains("frame") ||
            lower.contains("fingerprint") ||
            lower.contains("bezel") ||
            lower.contains("resolution") ||
            lower.contains("ic ") ||
            lower.contains("brightness") ||
            lower.contains("not compatible") ||
            lower.contains("difference") ||
            lower.contains("verify")
    }

    private fun cleanBulletPrefix(line: String): String {
        return line
            .replace(Regex("""^\*\*(.*?)\*\*"""), "$1")
            .replace(LEADING_BULLET_REGEX, "")
            .replace(Regex("""^\*\*(.*?)\*\*"""), "$1")
            .trim()
    }

    /**
     * Preserves valid parenthetical region/model/network tags such as `(India)`, `(V2338)`,
     * and `(4G / 5G)` while stripping descriptive note parentheticals (e.g. `(same frame alignment)`).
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
        // Preserve compact model codes like (V2338), (CPH2603), (RMX3930), (SM-A146B)
        if (Regex("""^[A-Za-z]{1,4}-?\d{3,5}[A-Za-z0-9]*$""").matches(trimmed)) return true
        // Preserve compact slash network tags like (4G / 5G)
        if (Regex("""^(?:4G|5G|LTE)(?:\s*/\s*(?:4G|5G|LTE))+$""", RegexOption.IGNORE_CASE).matches(trimmed)) return true
        return false
    }

    private fun normalizeCandidateModel(chunk: String): String? {
        var working = stripTrailingDomain(chunk.trim().replace("**", ""))
            .substringBefore(':')
            .substringBefore('–')
            .substringBefore(" — ")
            .substringBefore(" - ")
            .trim()

        // Extract trailing parenthetical tag if present and preserve only region/code/network tags
        val preservedTag = Regex("""\s*\(([^()]{1,40})\)\s*$""").find(working)?.let { match ->
            val inner = match.groupValues[1].trim()
            working = working.removeRange(match.range).trim()
            if (isPreservedParenTag(inner)) "($inner)" else null
        }

        // Remove any remaining inline descriptive parentheticals (e.g. notes)
        working = working.replace(Regex("""\([^()]*\)"""), " ")

        working = working
            .replace(Regex("""\s+(?:4G|5G)\s+combo$""", RegexOption.IGNORE_CASE), "")
            .replace(
                Regex(
                    """\b(?:combo|folder|display|lcd|oled|screen|touch|battery|charging|board|models?|compatible|universal|original|same|exact|fits?|aftermarket|replacement|unit|assembly)\b""",
                    RegexOption.IGNORE_CASE
                ),
                ""
            )
            .replace(MULTI_SPACE, " ")
            .trim(' ', ',', '.', ';', '-', '/', '*', '•')

        working = stripTrailingDomain(working)

        if (working.length !in 4..42) return null
        if (!PHONE_BRAND_REGEX.containsMatchIn(working)) return null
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
        val words = working.split(' ').filter { it.isNotBlank() }
        if (words.size > 6) return null
        // Reject generic brand-only prose fragments like "Vivo iQOO Oppo Realme"
        val brandWordCount = words.count { PHONE_BRAND_REGEX.matches(it) }
        if (brandWordCount >= 2 && words.size >= 3) return null

        val formattedWords = words.joinToString(" ") { w ->
            val upper = w.uppercase(Locale.US)
            when {
                upper in setOf("OPPO", "VIVO", "IQOO", "CMF", "ZTE", "LG", "SE", "FE", "GT", "4G", "5G", "HD", "FHD", "NFC") ->
                    if (w == "iQOO") "iQOO" else if (w == "Vivo") "Vivo" else upper
                // Preserve intentional mixed model casing such as A6x, A6s, A6t, 15x, 90x, Narzo, Realme
                w.any { it.isLowerCase() } && w.any { it.isUpperCase() || it.isDigit() } -> w
                w.any { it.isDigit() } && w.length <= 5 -> w
                w.all { it.isLowerCase() } -> w.replaceFirstChar { it.titlecase(Locale.US) }
                else -> w
            }
        }

        return if (preservedTag != null) "$formattedWords $preservedTag" else formattedWords
    }

    private fun inferConfidence(contextLine: String, fromDomBullet: Boolean): ComboConfidence {
        val lower = contextLine.lowercase(Locale.US)
        return when {
            lower.contains("exact") || lower.contains("direct") || lower.contains("100%") ||
                lower.contains("same combo") || lower.contains("same lcd") || lower.contains("universal") ->
                ComboConfidence.DIRECT_FIT
            lower.contains("frame") || lower.contains("bezel") || lower.contains("housing") ->
                ComboConfidence.SAME_FRAME
            fromDomBullet -> ComboConfidence.DIRECT_FIT
            else -> ComboConfidence.VERIFY_FLEX
        }
    }

    private fun extractShortNote(line: String, rawChunk: String, modelName: String): String {
        val paren = if (rawChunk.contains('(') && rawChunk.contains(')')) {
            rawChunk.substringAfter('(').substringBefore(')').trim()
        } else if (line.contains('(') && line.contains(')')) {
            line.substringAfter('(').substringBefore(')').trim()
        } else ""
        if (paren.length in 3..48 &&
            !paren.equals(modelName, ignoreCase = true) &&
            !isPreservedParenTag(paren) &&
            !modelName.contains("($paren)", ignoreCase = true)
        ) {
            return paren
        }
        val modelCode = MODEL_CODE_REGEX.find(line)?.groupValues?.getOrNull(1).orEmpty()
        if (modelCode.isNotBlank() && !modelName.contains(modelCode, ignoreCase = true)) {
            return modelCode
        }
        val after = when {
            line.contains(':') -> line.substringAfter(':').trim()
            line.contains(" — ") -> line.substringAfter(" — ").trim()
            line.contains(" - ") -> line.substringAfter(" - ").trim()
            line.contains('–') -> line.substringAfter('–').trim()
            else -> ""
        }
        if (after.length in 3..72 &&
            !after.equals(modelName, ignoreCase = true) &&
            !isPromptEcho(after) &&
            !BARE_DOMAIN_REGEX.matches(after)
        ) {
            return stripTrailingDomain(after)
        }
        return ""
    }
}
