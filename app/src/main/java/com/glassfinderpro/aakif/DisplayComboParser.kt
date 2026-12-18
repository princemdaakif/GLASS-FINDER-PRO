package com.glassfinderpro.aakif

import java.util.Locale

/**
 * Pure Kotlin parser that extracts clean, deduplicated cross-compatible phone model lists
 * from real Google Search AI Mode (`udm=50`) DOM bullets (`<li>`) and text.
 *
 * Explicitly strips echoed prompt instructions, search chrome, and any placeholder text so
 * callers never mistake the user's own prompt for an AI response.
 */
object DisplayComboParser {

    private val NON_ALNUM_SPACE = Regex("[^A-Za-z0-9+()\\-/ ]+")
    private val MULTI_SPACE = Regex("\\s+")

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
        "zero introductory text",
        "zero explanations",
        "zero extra messages",
        "ai mode reply for"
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
        val cleanBullets = bullets.map { it.trim() }.filter { it.length in 3..140 && !isPromptEcho(it) && !isUiNoiseLine(it) }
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
            .map { it.trim().replace(MULTI_SPACE, " ") }
            .filter { line ->
                line.length in 3..260 &&
                    !isPromptEcho(line) &&
                    !isUiNoiseLine(line) &&
                    !line.startsWith("Model:", ignoreCase = true)
            }
            .toList()

        val cleanedBullets = bullets
            .map { it.trim().replace(MULTI_SPACE, " ") }
            .filter { b ->
                b.length in 3..180 &&
                    !isPromptEcho(b) &&
                    !isUiNoiseLine(b) &&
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

            val stripped = cleanBulletPrefix(line)
            val isTextBullet = line.startsWith("•") || line.startsWith("-") || line.startsWith("*") ||
                line.startsWith("▪") || line.startsWith("▸") ||
                Regex("""^\d{1,2}[.)]\s+""").containsMatchIn(line)

            val candidateChunks = mutableListOf<String>()
            when {
                stripped.contains(" / ") && PHONE_BRAND_REGEX.containsMatchIn(stripped) -> {
                    candidateChunks.addAll(stripped.split(" / "))
                }
                stripped.contains(",") && (fromDomBullet || isTextBullet) && PHONE_BRAND_REGEX.containsMatchIn(stripped) -> {
                    candidateChunks.addAll(stripped.split(","))
                }
                (fromDomBullet || isTextBullet) && PHONE_BRAND_REGEX.containsMatchIn(stripped) -> {
                    candidateChunks.add(stripped)
                }
                stripped.length <= 68 && PHONE_BRAND_REGEX.containsMatchIn(stripped) -> {
                    candidateChunks.add(stripped)
                }
                else -> {
                    val inlineRegex = Regex(
                        """\b((?:OPPO|VIVO|REALME|REDMI|XIAOMI|POCO|SAMSUNG\s+GALAXY|GALAXY|ONEPLUS|IQOO|MOTOROLA|MOTO|INFINIX|TECNO|ITEL|HONOR|NOKIA|NOTHING|CMF|LAVA|GOOGLE\s+PIXEL|PIXEL)\s+[A-Z0-9][A-Za-z0-9+ ]{0,26}?)(?=\s*(?:[,.;:()/\n]|and\b|or\b|is\b|are\b|has\b|with\b|also\b|share|same|combo|folder|display|lcd|oled|screen|touch|battery|charging|$))""",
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
                if (compatible.size >= 30) return
            }
        }

        // Priority 1: real DOM <li> bullets from Google AI Mode
        for (bullet in cleanedBullets) {
            consumeCandidateLine(bullet, fromDomBullet = true)
            if (compatible.size >= 30) break
        }
        // Priority 2: fallback / additional lines from non-echo main content
        if (compatible.size < 30) {
            for (line in cleanedLines) {
                consumeCandidateLine(line, fromDomBullet = false)
                if (compatible.size >= 30) break
            }
        }

        val excerptSource = if (cleanedBullets.isNotEmpty() && compatible.isNotEmpty()) {
            cleanedBullets.take(24).joinToString("\n") { "• $it" }
        } else {
            cleanedLines.filter { it.length >= 10 }.take(20).joinToString("\n")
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
            .replace(Regex("""^[•\-*▪▸→·]\s*"""), "")
            .replace(Regex("""^\*\*(.*?)\*\*"""), "$1")
            .replace(Regex("""^\d{1,2}[.)]\s+"""), "")
            .trim()
    }

    private fun normalizeCandidateModel(chunk: String): String? {
        val s = chunk.trim()
            .replace("**", "")
            .substringBefore(':')
            .substringBefore('–')
            .substringBefore(" — ")
            .substringBefore(" - ")
            .substringBefore('(')
            .trim()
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

        if (s.length !in 4..36) return null
        if (!PHONE_BRAND_REGEX.containsMatchIn(s)) return null
        if (s.count { it.isDigit() } == 0 &&
            !s.contains("Lite", ignoreCase = true) &&
            !s.contains("Pro", ignoreCase = true) &&
            !s.contains("Note", ignoreCase = true) &&
            !s.contains("Plus", ignoreCase = true) &&
            !s.contains("Ultra", ignoreCase = true) &&
            !s.contains("Max", ignoreCase = true)
        ) {
            return null
        }
        val words = s.split(' ')
        if (words.size > 6) return null
        // Reject generic brand-only prose fragments like "Vivo iQOO Oppo Realme"
        val brandWordCount = words.count { PHONE_BRAND_REGEX.matches(it) }
        if (brandWordCount >= 2 && words.size >= 3) return null

        return words.joinToString(" ") { w ->
            when {
                w.uppercase(Locale.US) in setOf("OPPO", "VIVO", "IQOO", "CMF", "ZTE", "LG", "SE", "FE", "GT", "4G", "5G", "HD", "FHD", "NFC") ->
                    w.uppercase(Locale.US)
                w.any { it.isDigit() } && w.length <= 5 -> w.uppercase(Locale.US)
                else -> w.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
            }
        }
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
        if (paren.length in 3..48 && !paren.equals(modelName, ignoreCase = true)) {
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
        if (after.length in 3..72 && !after.equals(modelName, ignoreCase = true) && !isPromptEcho(after)) {
            return after
        }
        return ""
    }
}
