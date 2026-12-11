package com.glassfinderpro.aakif

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Result of matching N-best spoken hypotheses against catalog, alias, and hardware-code dictionaries.
 */
sealed class VoiceMatchResult {
    data class StrongMatch(
        val matchedModel: String,
        val cleanedQuery: String = matchedModel,
        val alternatives: List<String> = emptyList()
    ) : VoiceMatchResult()

    data class CloseMatches(
        val bestModel: String,
        val suggestions: List<String>,
        val cleanedQuery: String = bestModel
    ) : VoiceMatchResult()

    data class NoMatch(
        val cleanedQuery: String,
        val alternatives: List<String> = emptyList()
    ) : VoiceMatchResult()
}

/**
 * Rambler-style natural voice search engine for Glass Finder by AAKIF.
 *
 * Supports:
 * - Natural casual speech & Hinglish phrasing ("bhai redmi note thirteen pro ka glass dikhao")
 * - Mid-sentence self-correction pivots ("uh vivo t2 pro wait no sorry vivo x80 pro 5g")
 * - Indian-accent phonetic brand correction & spoken-number expansion ("eye queue z seven" -> "IQOO Z7")
 * - Multi-hypothesis N-best scoring against live Meibo/NE-Minute catalogs, model_aliases.json, and model_codes.json
 */
object VoiceSearchHelper {

    private val WHITESPACE_REGEX = Regex("""\s+""")
    private val PUNCTUATION_CLEAN_REGEX = Regex("""[,.;:!?'"()\[\]{}/\\|]""")
    private val NON_ALPHANUM_REGEX = Regex("""[^a-zA-Z0-9]""")
    private val HAS_DIGIT_REGEX = Regex("""\d""")

    // Mid-sentence self-correction pivots (ordered longest-first to avoid partial splitting)
    private val CORRECTION_PIVOT_REGEX = Regex(
        """(?i)\b(?:wait\s+no\s+sorry|wait\s+no|no\s+sorry|sorry\s+no|actually\s+no|nahi\s+nahi|cancel\s+that|not\s+that|change\s+it\s+to|change\s+to|i\s+mean|actually|instead|sorry|wait|nahi|no)\b"""
    )

    // Indian-accent & common speech-to-text brand / series mishearings
    private val PHONETIC_CORRECTIONS: List<Pair<Regex, String>> = listOf(
        Regex("""(?i)\b(?:eye\s*queue|i\s*queue|eye\s*cool|i\s*cool|i\s*q\s*o\s*o|i\s*q|iq|iku|ikoo|aiku)\b""") to "IQOO",
        Regex("""(?i)\b(?:vee\s*vo|veevo|bebo|bibo|wivo|vibo)\b""") to "VIVO",
        Regex("""(?i)\b(?:poko|pocco|poku|boco|po\s*co)\b""") to "POCO",
        Regex("""(?i)\b(?:red\s*me|red\s*mee|read\s*me|redmi)\b""") to "REDMI",
        Regex("""(?i)\b(?:real\s*me|reel\s*me|real\s*mee|realme)\b""") to "REALME",
        Regex("""(?i)\b(?:one\s*plus|1\s*plus|oneplus)\b""") to "ONEPLUS",
        Regex("""(?i)\b(?:o\s*po|oh\s*po|oh\s*pa|opo|oppo)\b""") to "OPPO",
        Regex("""(?i)\b(?:sam\s*sung|samsang|sumsung|samsung)\b""") to "SAMSUNG",
        Regex("""(?i)\b(?:in\s*phoenix|in\s*finix|infenix|infinix)\b""") to "INFINIX",
        Regex("""(?i)\b(?:techno|tekno|tecno)\b""") to "TECNO",
        Regex("""(?i)\b(?:eye\s*tell|i\s*tell|aitel|itel)\b""") to "ITEL",
        Regex("""(?i)\b(?:eye\s*phone|i\s*phone|iphone)\b""") to "IPHONE",
        Regex("""(?i)\b(?:shao\s*mi|shaw\s*mi|xiomi|shaomi|xiaomi)\b""") to "XIAOMI",
        Regex("""(?i)\b(?:motor\s*ola|motrola|motorola)\b""") to "MOTO",
        Regex("""(?i)\b(?:nathing|nothing\s+phone|nothing)\b""") to "NOTHING",
        Regex("""(?i)\b(?:narso|narzoo|nars\s*o|narzo)\b""") to "NARZO",
        Regex("""(?i)\b(?:renault|reno)\b""") to "RENO",
        Regex("""(?i)\b(?:galexy|galaxy)\b""") to "GALAXY",
        Regex("""(?i)\b(?:five\s+g|5\s+g)\b""") to "5G",
        Regex("""(?i)\b(?:four\s+g|4\s+g)\b""") to "4G",
        Regex("""(?i)\b(?:pro\s+plus|pro\s*\+)\b""") to "PRO+"
    )

    // Multi-word conversational English + Hinglish phrases to strip safely
    private val MULTI_WORD_FILLERS_REGEX = Regex(
        """(?i)\b(?:give\s+me|show\s+me|tell\s+me|find\s+me|check\s+for|search\s+for|looking\s+for|i\s+need|i\s+want|do\s+you\s+have|tempered\s+glass|screen\s+guard|screen\s+protector|back\s+cover|mobile\s+cover|phone\s+cover|ka\s+glass|ke\s+glass|ki\s+glass|ka\s+temper|ka\s+model|de\s+do|bata\s+do|dikha\s+do|chahiye\s+tha)\b"""
    )

    // Spoken single-letter + number ("x 80" -> "X80", "a 55" -> "A55", "z 7" -> "Z7", "t 2" -> "T2")
    private val SINGLE_LETTER_NUM_REGEX = Regex("""(?i)\b([a-z])\s+(\d+)\b""")

    // Model number + single-letter suffix ("29 e" -> "29E", "12 r" -> "12R", "2 a" -> "2A", "7 x" -> "7X")
    private val NUM_TRAILING_VARIANT_REGEX = Regex("""(?i)\b([a-z]*\d+)\s+([erxsacitu])\b""")

    // "Pro +" -> "PRO+"
    private val PRO_PLUS_FINAL_REGEX = Regex("""(?i)\bpro\s*\+\b|\bpro\s+plus\b""")

    private val WORD_TO_NUMBER: Map<String, Int> = mapOf(
        "zero" to 0, "oh" to 0,
        "one" to 1, "two" to 2, "to" to 2, "too" to 2, "three" to 3, "four" to 4,
        "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9,
        "ten" to 10, "eleven" to 11, "twelve" to 12, "thirteen" to 13,
        "fourteen" to 14, "fifteen" to 15, "sixteen" to 16, "seventeen" to 17,
        "eighteen" to 18, "nineteen" to 19, "twenty" to 20, "thirty" to 30,
        "forty" to 40, "fourty" to 40, "fifty" to 50, "sixty" to 60,
        "seventy" to 70, "eighty" to 80, "ninety" to 90, "hundred" to 100
    )

    // Single-word conversational English + Indian Hinglish filler tokens
    private val FILLER_WORDS: Set<String> = setOf(
        "uh", "um", "umm", "hmm", "erm", "ah", "like", "okay", "ok", "hey", "hi", "hello",
        "please", "pls", "check", "search", "find", "show", "give", "me", "i", "need", "want",
        "for", "the", "this", "that", "of", "in", "on", "with", "is", "are", "have", "has",
        "bro", "bhai", "bhaiya", "sir", "boss", "yaar", "ji", "ek", "mera", "mere",
        "ka", "ke", "ki", "ko", "mein", "chahiye", "dikhao", "batao", "dikhana", "batana",
        "tempered", "temper", "glass", "screen", "guard", "protector", "mobile", "phone",
        "model", "cover", "case", "back", "front", "uv", "matte", "clear", "privacy"
    )

    private val KNOWN_BRANDS: Set<String> = setOf(
        "VIVO", "IQOO", "REDMI", "XIAOMI", "POCO", "REALME", "ONEPLUS", "OPPO",
        "SAMSUNG", "GALAXY", "MOTO", "MOTOROLA", "INFINIX", "TECNO", "LAVA",
        "NOTHING", "CMF", "IPHONE", "APPLE", "PIXEL", "GOOGLE", "ITEL", "HONOR", "NOKIA"
    )

    private val KNOWN_SERIES_TIERS: Set<String> = setOf(
        "PRO", "PRO+", "ULTRA", "LITE", "NEO", "PLUS", "MAX", "NARZO", "NOTE",
        "EDGE", "NORD", "RENO", "PRIME", "TURBO", "PLAY", "POWER", "ACE", "GT", "FE", "SE", "ELITE"
    )

    /**
     * Biased vocabulary passed to Android 13+ SpeechRecognizer (EXTRA_BIASING_STRINGS)
     * to strongly favor Indian smartphone brands and model suffixes.
     */
    val BIASING_STRINGS: ArrayList<String> = arrayListOf(
        "Vivo", "iQOO", "Redmi", "Xiaomi", "POCO", "Realme", "OnePlus", "OPPO",
        "Samsung", "Galaxy", "Motorola", "Moto", "Infinix", "Tecno", "Lava",
        "Nothing", "CMF", "iPhone", "Pixel", "Itel", "Honor",
        "Pro", "Pro Plus", "Ultra", "Lite", "Neo", "Plus", "Max",
        "Narzo", "Note", "Nord", "Reno", "Edge", "Turbo", "Elite", "5G", "4G"
    )

    /**
     * Discards earlier abandoned phrases when the speaker self-corrects mid-sentence.
     * Example: "uh vivo t2 pro wait no sorry vivo x80 pro 5g" -> "vivo x80 pro 5g"
     */
    fun extractFinalCorrectedClause(rawText: String): String {
        val cleanedPunct = PUNCTUATION_CLEAN_REGEX.replace(rawText.trim(), " ")
        val normalized = WHITESPACE_REGEX.replace(cleanedPunct, " ").trim()
        if (normalized.isEmpty()) return ""

        val matches = CORRECTION_PIVOT_REGEX.findAll(normalized).toList()
        if (matches.isEmpty()) return normalized

        // Walk backward from the latest pivot; take the trailing clause if it has real tokens
        for (i in matches.indices.reversed()) {
            val pivot = matches[i]
            val afterPivot = normalized.substring(pivot.range.last + 1).trim()
            val afterTokens = afterPivot.split(WHITESPACE_REGEX).filter {
                it.isNotBlank() && !FILLER_WORDS.contains(it.lowercase(Locale.ROOT))
            }
            if (afterTokens.isNotEmpty()) {
                return afterPivot
            }
        }

        // If user paused right after saying "wait"/"sorry" with nothing after it yet, keep pre-pivot phrase
        val firstBefore = normalized.substring(0, matches.first().range.first).trim()
        return firstBefore.ifEmpty { normalized }
    }

    /**
     * Converts spoken English numbers and compound numbers into digits while preserving
     * non-number words and preventing accidental conversion of "to" when not numeric context.
     */
    private fun convertWordsToNumbers(text: String): String {
        val words = text.split(WHITESPACE_REGEX).filter { it.isNotBlank() }
        if (words.isEmpty()) return ""

        val output = mutableListOf<String>()
        var i = 0
        while (i < words.size) {
            val rawWord = words[i]
            val lower = rawWord.lowercase(Locale.ROOT)

            // Guard "to"/"too"/"oh" so they only convert in clear model-number context
            // (e.g., "t two" or "t to pro" after single model letter / brand)
            if (lower == "to" || lower == "too" || lower == "oh") {
                val prev = output.lastOrNull().orEmpty()
                val next = words.getOrNull(i + 1)?.lowercase(Locale.ROOT).orEmpty()
                val isModelContext = (prev.length == 1 && prev[0].isLetter()) ||
                    prev.uppercase(Locale.ROOT) in KNOWN_BRANDS ||
                    next in setOf("pro", "pro+", "plus", "max", "lite", "ultra", "x", "e", "r", "a", "5g")
                if (!isModelContext) {
                    output.add(rawWord)
                    i++
                    continue
                }
            }

            val num = WORD_TO_NUMBER[lower]
            if (num != null) {
                // Handle "two hundred" -> 200, "three hundred" -> 300
                if (num in 1..9 && i + 1 < words.size && words[i + 1].equals("hundred", ignoreCase = true)) {
                    val baseHundred = num * 100
                    val afterHundred = words.getOrNull(i + 2)?.lowercase(Locale.ROOT)?.let { WORD_TO_NUMBER[it] }
                    if (afterHundred != null && afterHundred in 1..99) {
                        output.add((baseHundred + afterHundred).toString())
                        i += 3
                    } else {
                        output.add(baseHundred.toString())
                        i += 2
                    }
                    continue
                }

                // Handle tens + ones: "fifty five" -> 55, "twenty nine" -> 29
                if (num in 20..90 && num % 10 == 0 && i + 1 < words.size) {
                    val nextLower = words[i + 1].lowercase(Locale.ROOT)
                    val nextNum = if (nextLower == "to" || nextLower == "too") null else WORD_TO_NUMBER[nextLower]
                    if (nextNum != null && nextNum in 1..9) {
                        output.add((num + nextNum).toString())
                        i += 2
                        continue
                    }
                }

                output.add(num.toString())
                i++
            } else {
                output.add(rawWord)
                i++
            }
        }
        return output.joinToString(" ")
    }

    /**
     * Full Rambler natural-speech cleaning pipeline:
     * 1. Mid-sentence self-correction pivot extraction
     * 2. Multi-word conversational/Hinglish filler removal
     * 3. Indian-accent phonetic brand & series correction
     * 4. Spoken-number & compound-number expansion
     * 5. Single-letter + digit & trailing variant joining ("v 29 e" -> "V29E", "one plus 12 r" -> "ONEPLUS 12R")
     * 6. Single-word filler stripping & clean uppercase formatting
     */
    fun cleanQuery(rawText: String): String {
        if (rawText.isBlank()) return ""

        // Step 1: Discard abandoned clauses before self-correction pivots
        var text = extractFinalCorrectedClause(rawText)
        if (text.isBlank()) return ""

        // Step 2: Strip multi-word conversational & Hinglish phrases first (e.g. "show me", "give me", "tempered glass")
        text = MULTI_WORD_FILLERS_REGEX.replace(text, " ")

        // Step 3: Indian phonetic brand/series correction BEFORE number conversion so "one plus" -> "ONEPLUS"
        for ((pattern, replacement) in PHONETIC_CORRECTIONS) {
            text = pattern.replace(text, replacement)
        }

        // Step 4: Convert spoken numbers ("a fifty five" -> "a 55", "note thirteen" -> "note 13")
        text = convertWordsToNumbers(text)

        // Step 5: Merge single-letter series + number ("x 80" -> "X80", "v 29" -> "V29", "a 55" -> "A55")
        text = SINGLE_LETTER_NUM_REGEX.replace(text) { m ->
            "${m.groupValues[1].uppercase(Locale.ROOT)}${m.groupValues[2]}"
        }

        // Merge model number + single trailing variant letter ("V29 e" -> "V29E", "12 r" -> "12R", "2 a" -> "2A")
        text = NUM_TRAILING_VARIANT_REGEX.replace(text) { m ->
            "${m.groupValues[1].uppercase(Locale.ROOT)}${m.groupValues[2].uppercase(Locale.ROOT)}"
        }

        // Normalize "pro plus" -> "PRO+"
        text = PRO_PLUS_FINAL_REGEX.replace(text, "PRO+")

        // Step 6: Strip remaining single-word English & Hinglish fillers (now safe since "a 55" -> "A55")
        val keptTokens = text.split(WHITESPACE_REGEX).mapNotNull { token ->
            val trimmed = token.trim()
            val lower = trimmed.lowercase(Locale.ROOT)
            when {
                trimmed.isEmpty() -> null
                lower == "a" -> null // standalone article after "a 55" was already merged to "A55"
                FILLER_WORDS.contains(lower) -> null
                else -> trimmed.uppercase(Locale.ROOT)
            }
        }

        val cleaned = keptTokens.joinToString(" ").trim()
        return if (cleaned.isNotEmpty()) {
            WHITESPACE_REGEX.replace(cleaned, " ")
        } else {
            // Fallback: return basic trimmed clause without losing user input
            WHITESPACE_REGEX.replace(extractFinalCorrectedClause(rawText), " ").trim().uppercase(Locale.ROOT)
        }
    }

    /**
     * Evaluates ALL N-best SpeechRecognizer hypotheses (up to 5) against:
     * - Live Meibo / NE-Minute catalog models
     * - model_aliases.json models
     * - model_codes.json marketing names
     * and picks the highest-confidence real phone model plus clean "Did you mean?" alternatives.
     */
    fun resolveBestHypothesis(
        hypotheses: List<String>,
        catalogModels: Collection<String>,
        aliasModels: Collection<String> = emptyList(),
        codeModels: Collection<String> = emptyList()
    ): VoiceMatchResult {
        val rawCandidates = hypotheses.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (rawCandidates.isEmpty()) return VoiceMatchResult.NoMatch("")

        // Build unified dictionary pool prioritizing live catalog models first
        val unifiedPool = LinkedHashSet<String>(catalogModels.size + aliasModels.size + codeModels.size)
        unifiedPool.addAll(catalogModels)
        unifiedPool.addAll(aliasModels)
        unifiedPool.addAll(codeModels)

        data class ScoredCandidate(
            val cleanedQuery: String,
            val matchedModel: String?,
            val similarity: Double,
            val compositeScore: Double,
            val topSuggestions: List<String>
        )

        val evaluated = rawCandidates.mapIndexed { rankIndex, raw ->
            val cleaned = cleanQuery(raw)
            val structureBonus = computeModelStructureBonus(cleaned)
            val rankBonus = (0.04 * (rawCandidates.size - rankIndex).toDouble() / rawCandidates.size.coerceAtLeast(1))

            if (cleaned.isBlank()) {
                ScoredCandidate("", null, 0.0, 0.0, emptyList())
            } else {
                val scoredModels = scoreAgainstDictionary(cleaned, unifiedPool)
                val best = scoredModels.firstOrNull()
                val sim = best?.second ?: 0.0
                val composite = sim + structureBonus + rankBonus
                ScoredCandidate(
                    cleanedQuery = cleaned,
                    matchedModel = best?.first,
                    similarity = sim,
                    compositeScore = composite,
                    topSuggestions = scoredModels.take(4).map { it.first }.distinct()
                )
            }
        }.filter { it.cleanedQuery.isNotBlank() }

        if (evaluated.isEmpty()) {
            return VoiceMatchResult.NoMatch(cleanQuery(rawCandidates.first()))
        }

        val winner = evaluated.maxByOrNull { it.compositeScore } ?: evaluated.first()

        // Collect clean alternative queries/models for "Did you mean?" chips
        val alternatives = LinkedHashSet<String>()
        winner.topSuggestions.forEach { alternatives.add(it) }
        evaluated.forEach { cand ->
            if (cand.cleanedQuery.isNotBlank()) alternatives.add(cand.cleanedQuery)
            cand.matchedModel?.let { alternatives.add(it) }
        }

        val bestModel = winner.matchedModel
        if (bestModel != null && (winner.similarity >= 0.84 || bestModel.equals(winner.cleanedQuery, ignoreCase = true))) {
            val extraAlts = alternatives
                .filterNot { it.equals(bestModel, ignoreCase = true) }
                .take(3)
            return VoiceMatchResult.StrongMatch(
                matchedModel = bestModel,
                cleanedQuery = winner.cleanedQuery,
                alternatives = extraAlts
            )
        }

        if (bestModel != null && winner.similarity >= 0.48) {
            val suggestionList = LinkedHashSet<String>().apply {
                add(bestModel)
                if (!winner.cleanedQuery.equals(bestModel, ignoreCase = true)) {
                    add(winner.cleanedQuery)
                }
                winner.topSuggestions.forEach { add(it) }
            }.take(4)

            return VoiceMatchResult.CloseMatches(
                bestModel = bestModel,
                suggestions = suggestionList,
                cleanedQuery = winner.cleanedQuery
            )
        }

        val fallbackAlts = evaluated
            .map { it.cleanedQuery }
            .distinct()
            .filterNot { it.equals(winner.cleanedQuery, ignoreCase = true) }
            .take(3)

        return VoiceMatchResult.NoMatch(
            cleanedQuery = winner.cleanedQuery,
            alternatives = fallbackAlts
        )
    }

    /**
     * Convenience single-query fuzzy match helper (backwards-compatible).
     */
    fun fuzzyMatchModel(query: String, availableModels: Collection<String>): VoiceMatchResult {
        return resolveBestHypothesis(
            hypotheses = listOf(query),
            catalogModels = availableModels
        )
    }

    private fun computeModelStructureBonus(cleaned: String): Double {
        if (cleaned.isBlank()) return 0.0
        val tokens = cleaned.split(WHITESPACE_REGEX)
        var bonus = 0.0
        if (tokens.any { it.uppercase(Locale.ROOT) in KNOWN_BRANDS }) bonus += 0.14
        if (HAS_DIGIT_REGEX.containsMatchIn(cleaned)) bonus += 0.12
        if (tokens.any { it.uppercase(Locale.ROOT) in KNOWN_SERIES_TIERS }) bonus += 0.05
        if (tokens.size in 1..4) bonus += 0.03
        return bonus
    }

    private fun scoreAgainstDictionary(
        cleanQuery: String,
        dictionary: Collection<String>
    ): List<Pair<String, Double>> {
        if (cleanQuery.isBlank() || dictionary.isEmpty()) return emptyList()

        val normQuery = NON_ALPHANUM_REGEX.replace(cleanQuery, "").lowercase(Locale.ROOT)
        val strippedQuery = SmartQueryEngine.normalizeAlphanumeric(
            SmartQueryEngine.stripNetworkAndEditionSuffixes(cleanQuery)
        )
        val brandlessQuery = SmartQueryEngine.normalizeAlphanumeric(
            SmartQueryEngine.dropLeadingBrand(SmartQueryEngine.stripNetworkAndEditionSuffixes(cleanQuery))
        )
        if (normQuery.isBlank()) return emptyList()

        val queryTokens = cleanQuery.lowercase(Locale.ROOT).split(WHITESPACE_REGEX).filter { it.isNotBlank() }.toSet()
        val scored = ArrayList<Pair<String, Double>>()

        for (model in dictionary) {
            val normModel = NON_ALPHANUM_REGEX.replace(model, "").lowercase(Locale.ROOT)
            if (normModel.isBlank()) continue

            val s1 = calculateSimilarity(normQuery, normModel, cleanQuery, model, queryTokens)
            val s2 = if (strippedQuery.isNotEmpty() && strippedQuery != normQuery) {
                calculateSimilarity(strippedQuery, normModel, cleanQuery, model, queryTokens)
            } else 0.0
            val s3 = if (brandlessQuery.length >= 2 && brandlessQuery != strippedQuery) {
                val modelBrandless = SmartQueryEngine.normalizeAlphanumeric(SmartQueryEngine.dropLeadingBrand(model))
                if (modelBrandless == brandlessQuery) 0.90
                else if (modelBrandless.isNotEmpty()) calculateSimilarity(brandlessQuery, modelBrandless, cleanQuery, model, queryTokens) * 0.92
                else 0.0
            } else 0.0

            val bestScore = maxOf(s1, s2, s3)
            if (bestScore >= 0.42) {
                scored.add(model to bestScore)
            }
        }

        scored.sortByDescending { it.second }
        return scored
    }

    private fun calculateSimilarity(
        normQuery: String,
        normModel: String,
        rawQuery: String,
        rawModel: String,
        queryTokens: Set<String>
    ): Double {
        if (normQuery == normModel) return 1.0
        if (rawQuery.equals(rawModel, ignoreCase = true)) return 1.0

        val minLen = minOf(normQuery.length, normModel.length).toDouble()
        val maxLen = maxOf(normQuery.length, normModel.length).toDouble()
        val lenRatio = if (maxLen > 0) minLen / maxLen else 0.0

        // Token Jaccard overlap for multi-word model names ("vivo x80 pro" vs "vivo x80 pro 5g")
        val modelTokens = rawModel.lowercase(Locale.ROOT).split(WHITESPACE_REGEX).filter { it.isNotBlank() }.toSet()
        val intersection = queryTokens.intersect(modelTokens).size
        val union = queryTokens.union(modelTokens).size
        val tokenScore = if (union > 0) intersection.toDouble() / union.toDouble() else 0.0

        val prefixScore = if (normModel.startsWith(normQuery) || normQuery.startsWith(normModel)) {
            0.90 * lenRatio + 0.08 * tokenScore
        } else 0.0

        val containsScore = if (normModel.contains(normQuery) || normQuery.contains(normModel)) {
            0.84 * lenRatio + 0.10 * tokenScore
        } else 0.0

        // Fast skip Levenshtein if lengths diverge hugely
        val levScore = if (kotlin.math.abs(normQuery.length - normModel.length) <= 6) {
            val dist = levenshteinDistance(normQuery, normModel)
            if (maxLen > 0) 1.0 - (dist.toDouble() / maxLen) else 1.0
        } else 0.0

        return maxOf(prefixScore, containsScore, levScore, tokenScore * 0.92)
    }

    private fun levenshteinDistance(s1: String, s2: String): Int {
        val m = s1.length
        val n = s2.length
        var prev = IntArray(n + 1) { it }
        var curr = IntArray(n + 1)

        for (i in 1..m) {
            curr[0] = i
            val c1 = s1[i - 1]
            for (j in 1..n) {
                val cost = if (c1 == s2[j - 1]) 0 else 1
                curr[j] = minOf(
                    prev[j] + 1,
                    curr[j - 1] + 1,
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[n]
    }
}

/**
 * State and controller for native Android SpeechRecognizer with Rambler-style
 * live preview, N-best hypothesis capture, natural silence timeouts, and Android 13+ biasing.
 */
class VoiceSearchState(
    private val context: Context,
    private val onFinalHypotheses: (List<String>) -> Unit,
    private val onError: (String) -> Unit
) {
    var isOverlayVisible by mutableStateOf(false)
        private set
    var isListening by mutableStateOf(false)
        private set
    var rawTranscript by mutableStateOf("")
        private set
    var extractedPreview by mutableStateOf("")
        private set
    var rmsLevel by mutableFloatStateOf(0f)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set
    var hasDetectedSpeech by mutableStateOf(false)
        private set

    // Retained for compatibility with existing call sites
    val partialText: String
        get() = extractedPreview.ifBlank { rawTranscript }

    private var speechRecognizer: SpeechRecognizer? = null
    private var safetyTimeoutJob: Job? = null
    private var latestHypotheses: List<String> = emptyList()
    private var fallbackLocaleUsed: Boolean = false
    private var activeScope: CoroutineScope? = null

    val isAvailable: Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(scope: CoroutineScope, useFallbackLocale: Boolean = false) {
        activeScope = scope
        if (!isAvailable) {
            isOverlayVisible = false
            onError("Voice search not supported on this device")
            return
        }

        releaseRecognizerOnly()
        fallbackLocaleUsed = useFallbackLocale
        isOverlayVisible = true
        errorMessage = null
        rawTranscript = ""
        extractedPreview = ""
        latestHypotheses = emptyList()
        hasDetectedSpeech = false
        rmsLevel = 0f

        try {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
            speechRecognizer = recognizer

            val localeTag = if (useFallbackLocale) Locale.getDefault().toLanguageTag() else "en-IN"
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                // Generous natural pause timeouts so users can ramble & self-correct without cutoffs
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1500L)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    putStringArrayListExtra(
                        RecognizerIntent.EXTRA_BIASING_STRINGS,
                        ArrayList(VoiceSearchHelper.BIASING_STRINGS)
                    )
                }
            }

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isListening = true
                    errorMessage = null
                    resetSafetyTimer(scope)
                }

                override fun onBeginningOfSpeech() {
                    hasDetectedSpeech = true
                    resetSafetyTimer(scope)
                }

                override fun onRmsChanged(rmsdB: Float) {
                    // Normalize typical Android speech rmsdB range (-2f..10f) into smooth 0f..1f
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    rmsLevel = normalized
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    isListening = false
                    rmsLevel = 0f
                }

                override fun onError(error: Int) {
                    isListening = false
                    rmsLevel = 0f
                    safetyTimeoutJob?.cancel()

                    // Automatic safe locale fallback if en-IN is unavailable on an offline recognizer
                    if (!fallbackLocaleUsed && (
                            error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                            error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
                        )
                    ) {
                        startListening(scope, useFallbackLocale = true)
                        return
                    }

                    // If we already captured a valid partial preview before timeout, let user tap Done or retry
                    if (extractedPreview.isNotBlank() &&
                        (error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT || error == SpeechRecognizer.ERROR_NO_MATCH)
                    ) {
                        errorMessage = "Tap 'Done & Search' to search \"$extractedPreview\", or Retry"
                        return
                    }

                    val message = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch a phone model. Tap Retry and speak naturally."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected. Tap Retry to speak again."
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network unavailable for speech recognition. Check connection or try Retry."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required"
                        SpeechRecognizer.ERROR_AUDIO -> "Audio capture error. Tap Retry."
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Voice recognizer busy. Tap Retry."
                        else -> "Couldn't finish listening. Tap Retry."
                    }
                    errorMessage = message
                    if (!isOverlayVisible) {
                        onError(message)
                    }
                }

                override fun onResults(results: Bundle?) {
                    isListening = false
                    rmsLevel = 0f
                    safetyTimeoutJob?.cancel()

                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.map { it.trim() }
                        ?.filter { it.isNotEmpty() }
                        .orEmpty()

                    if (matches.isNotEmpty()) {
                        latestHypotheses = matches
                        rawTranscript = matches.first()
                        extractedPreview = VoiceSearchHelper.cleanQuery(matches.first())
                        isOverlayVisible = false
                        releaseRecognizerOnly()
                        onFinalHypotheses(matches)
                    } else if (extractedPreview.isNotBlank()) {
                        val fallback = listOf(rawTranscript.ifBlank { extractedPreview })
                        isOverlayVisible = false
                        releaseRecognizerOnly()
                        onFinalHypotheses(fallback)
                    } else {
                        errorMessage = "Didn't catch that. Tap Retry and speak naturally."
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.map { it.trim() }
                        ?.filter { it.isNotEmpty() }
                        .orEmpty()
                    val bestPartial = matches.firstOrNull()
                    if (!bestPartial.isNullOrEmpty()) {
                        hasDetectedSpeech = true
                        latestHypotheses = matches
                        rawTranscript = bestPartial
                        extractedPreview = VoiceSearchHelper.cleanQuery(bestPartial)
                        errorMessage = null
                        resetSafetyTimer(scope)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            recognizer.startListening(intent)
            isListening = true
            resetSafetyTimer(scope)
        } catch (_: Exception) {
            isListening = false
            isOverlayVisible = false
            releaseRecognizerOnly()
            onError("Voice search not supported on this device")
        }
    }

    /**
     * Immediately finishes capture and submits the best current hypotheses / extracted model.
     */
    fun submitCurrentPreview() {
        val candidateList = when {
            latestHypotheses.isNotEmpty() -> latestHypotheses
            rawTranscript.isNotBlank() -> listOf(rawTranscript)
            extractedPreview.isNotBlank() -> listOf(extractedPreview)
            else -> emptyList()
        }
        releaseRecognizerOnly()
        isOverlayVisible = false
        if (candidateList.isNotEmpty()) {
            onFinalHypotheses(candidateList)
        }
    }

    fun retryListening(scope: CoroutineScope) {
        startListening(scope, useFallbackLocale = false)
    }

    fun cancelAndClose() {
        releaseRecognizerOnly()
        isOverlayVisible = false
        errorMessage = null
        rawTranscript = ""
        extractedPreview = ""
        latestHypotheses = emptyList()
        hasDetectedSpeech = false
    }

    fun stopListening() {
        cancelAndClose()
    }

    private fun releaseRecognizerOnly() {
        safetyTimeoutJob?.cancel()
        safetyTimeoutJob = null
        isListening = false
        rmsLevel = 0f
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {}
        speechRecognizer = null
    }

    private fun resetSafetyTimer(scope: CoroutineScope) {
        safetyTimeoutJob?.cancel()
        safetyTimeoutJob = scope.launch {
            delay(14_000L)
            if (isListening) {
                if (extractedPreview.isNotBlank()) {
                    submitCurrentPreview()
                } else {
                    releaseRecognizerOnly()
                    errorMessage = "Timed out waiting for speech. Tap Retry to speak again."
                }
            }
        }
    }

    fun destroy() {
        cancelAndClose()
        activeScope = null
    }
}
