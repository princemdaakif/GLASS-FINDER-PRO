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
 * Exact-only result of matching N-best spoken hypotheses (up to 5) against the live catalog.
 *
 * Strictly zero fuzzy guessing:
 * - [ExactMatch]: exactly 1 distinct catalog model matched -> auto-search immediately.
 * - [MultipleMatches]: 2+ distinct catalog models matched across N-best alternatives -> show tappable choices.
 * - [NoMatch]: 0 exact matches -> keep the cleaned text in the search box for editing.
 */
sealed class VoiceMatchResult {
    data class ExactMatch(
        val matchedModel: String,
        val cleanedQuery: String = matchedModel
    ) : VoiceMatchResult()

    data class MultipleMatches(
        val choices: List<String>,
        val cleanedQuery: String
    ) : VoiceMatchResult()

    data class NoMatch(
        val cleanedQuery: String
    ) : VoiceMatchResult()
}

/**
 * Smart multilingual (English + Tamil + Hindi mixed speech) voice search engine for Glass Finder.
 *
 * Pure deterministic cleaning & exact catalog matching (no AI, no API key, no fuzzy suffix guessing):
 * - Strips elongated hesitation fillers (`aaah`, `umm`, `uhh`, `ohh`), stutters, and repeated words
 * - Strips English, Tamil/Tanglish (`glass venum`, `irukka`, `kudunga`), and Hindi/Hinglish (`ka glass`, `chahiye`, `dikhao`) phrasing
 * - Uses the last self-correction clause while carrying over the spoken brand when the correction only changes the model
 *   (e.g. `"Vivo T5, no, T5x"` -> `"Vivo T5X"`, `"Samsung A54, no, A55"` -> `"Samsung A55"`)
 * - Converts spoken English numbers & compound numbers (`"thirty four"` -> `"34"`, `"thirteen"` -> `"13"`, `"pro plus"` -> `"Pro+"`)
 * - Normalizes brand names (`"Moto"` -> `"Motorola"`, `"One Plus"` -> `"OnePlus"`, `"i Phone"` -> `"iPhone"`, `"Real Me"` -> `"Realme"`)
 * - Checks all N-best alternatives strictly against the catalog via [ExactModelMatcher] without ever mutating or guessing suffixes.
 */
object VoiceSearchHelper {

    private val WHITESPACE_REGEX = Regex("""\s+""")
    private val PUNCTUATION_CLEAN_REGEX = Regex("""[,.;:!?'"()\[\]{}/\\|]""")
    private val ELONGATED_FILLER_REGEX = Regex(
        """(?i)\b(?:a+h+|u+m+|u+h+|o+h+|e+r+m*|h+m+|m+m+|e+h+)\b"""
    )
    // Hyphenated stutters like "g-g 34", "t-t 5", "v-v 27", "moto-moto"
    private val HYPHEN_STUTTER_REGEX = Regex("""(?i)\b([a-z]{1,8})(?:-\1)+\b""")

    // Mid-sentence self-correction pivots across English, Tamil/Tanglish, and Hindi/Hinglish (longest-first)
    private val CORRECTION_PIVOT_REGEX = Regex(
        """(?i)\b(?:wait\s+no\s+sorry|wait\s+no|no\s+sorry|sorry\s+no|actually\s+no|nahi\s+nahi|illa\s+illa|illai\s+illai|cancel\s+that|not\s+that|change\s+it\s+to|change\s+to|i\s+mean|actually|instead|sorry|wait|nahi|illai|illa|no)\b"""
    )

    // Multi-word conversational English + Tamil/Tanglish + Hindi/Hinglish phrases to strip safely
    private val MULTI_WORD_FILLERS_REGEX = Regex(
        """(?i)\b(?:i\s+want\s+tempered\s+glass\s+for|i\s+need\s+tempered\s+glass\s+for|i\s+want\s+glass\s+for|i\s+need\s+glass\s+for|tempered\s+glass\s+for|glass\s+for|give\s+me|show\s+me|tell\s+me|find\s+me|check\s+for|search\s+for|looking\s+for|i\s+need|i\s+want|do\s+you\s+have|tempered\s+glass\s+venum|tempered\s+glass\s+vendum|glass\s+venum|glass\s+vendum|glass\s+irukka|glass\s+iruka|glass\s+podanum|glass\s+kudunga|glass\s+kodunga|glass\s+kaatu|glass\s+kaatunga|glass\s+kedaikuma|ku\s+glass|kku\s+glass|oda\s+glass|tempered\s+glass|screen\s+guard|screen\s+protector|back\s+cover|mobile\s+cover|phone\s+cover|ka\s+glass|ke\s+glass|ki\s+glass|ka\s+temper|ka\s+tempered|ka\s+model|glass\s+chahiye|glass\s+dikhao|glass\s+dikha\s+do|glass\s+batao|glass\s+de\s+do|de\s+do|bata\s+do|dikha\s+do|chahiye\s+tha)\b"""
    )

    // Unicode Tamil & Hindi common filler words if recognizer outputs native script
    private val INDIC_FILLERS_REGEX = Regex(
        """(?:टेम्पर्ड|ग्लास|चाहिए|दिखाओ|बताओ|का|के|की|கிளாஸ்|வேணும்|வேண்டும்|இருக்கா|காட்டு|கொடுங்க|போடணும்)"""
    )

    // Indian-accent & spoken brand / series corrections (applied BEFORE number conversion so "one plus" -> "OnePlus")
    private val PHONETIC_CORRECTIONS: List<Pair<Regex, String>> = listOf(
        Regex("""(?i)\b(?:one\s*plus|1\s*plus|oneplus)\b""") to "OnePlus",
        Regex("""(?i)\b(?:eye\s*phone|i\s*phone|iphone)\b""") to "iPhone",
        Regex("""(?i)\b(?:real\s*me|reel\s*me|real\s*mee|realme)\b""") to "Realme",
        Regex("""(?i)\b(?:motor\s*ola|motrola|motorola|moto)\b""") to "Motorola",
        Regex("""(?i)\b(?:eye\s*queue|i\s*queue|eye\s*cool|i\s*cool|i\s*q\s*o\s*o|i\s*q|iq|iku|ikoo|aiku|iqoo)\b""") to "iQOO",
        Regex("""(?i)\b(?:vee\s*vo|veevo|bebo|bibo|wivo|vibo|vivo)\b""") to "Vivo",
        Regex("""(?i)\b(?:poko|pocco|poku|boco|po\s*co|poco)\b""") to "POCO",
        Regex("""(?i)\b(?:red\s*me|red\s*mee|read\s*me|redmi)\b""") to "Redmi",
        Regex("""(?i)\b(?:o\s*po|oh\s*po|oh\s*pa|opo|oppo)\b""") to "OPPO",
        Regex("""(?i)\b(?:sam\s*sung|samsang|sumsung|samsung)\b""") to "Samsung",
        Regex("""(?i)\b(?:in\s*phoenix|in\s*finix|infenix|infinix)\b""") to "Infinix",
        Regex("""(?i)\b(?:techno|tekno|tecno)\b""") to "Tecno",
        Regex("""(?i)\b(?:eye\s*tell|i\s*tell|aitel|itel)\b""") to "Itel",
        Regex("""(?i)\b(?:shao\s*mi|shaw\s*mi|xiomi|shaomi|xiaomi)\b""") to "Xiaomi",
        Regex("""(?i)\b(?:nathing|nothing)\b""") to "Nothing",
        Regex("""(?i)\b(?:narso|narzoo|nars\s*o|narzo)\b""") to "Narzo",
        Regex("""(?i)\b(?:renault|reno)\b""") to "Reno",
        Regex("""(?i)\b(?:galexy|galaxy)\b""") to "Galaxy",
        Regex("""(?i)\b(?:five\s+g|5\s+g)\b""") to "5G",
        Regex("""(?i)\b(?:four\s+g|4\s+g)\b""") to "4G",
        Regex("""(?i)\b(?:pro\s+plus|pro\s*\+)""") to "Pro+"
    )

    // Spoken single-letter + number ("g 34" -> "G34", "a 55" -> "A55", "t 5" -> "T5", "x 80" -> "X80")
    private val SINGLE_LETTER_NUM_REGEX = Regex("""(?i)\b([a-z])\s+(\d+)\b""")

    // Model number + single trailing variant letter ("29 e" -> "29E", "12 r" -> "12R", "t5 x" -> "T5X", "2 a" -> "2A")
    private val NUM_TRAILING_VARIANT_REGEX = Regex("""(?i)\b([a-z]*\d+)\s+([erxsacitu])\b""")

    // Normalize "pro plus" / "pro +" -> "Pro+"
    private val PRO_PLUS_FINAL_REGEX = Regex("""(?i)\bpro\s*\+|\bpro\s+plus\b""")

    private val WORD_TO_NUMBER: Map<String, Int> = mapOf(
        "zero" to 0,
        "one" to 1, "two" to 2, "to" to 2, "too" to 2, "three" to 3, "four" to 4,
        "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9,
        "ten" to 10, "eleven" to 11, "twelve" to 12, "thirteen" to 13,
        "fourteen" to 14, "fifteen" to 15, "sixteen" to 16, "seventeen" to 17,
        "eighteen" to 18, "nineteen" to 19, "twenty" to 20, "thirty" to 30,
        "forty" to 40, "fourty" to 40, "fifty" to 50, "sixty" to 60,
        "seventy" to 70, "eighty" to 80, "ninety" to 90, "hundred" to 100
    )

    // Single-word conversational English + Tamil/Tanglish + Hindi/Hinglish filler tokens
    private val FILLER_WORDS: Set<String> = setOf(
        // English fillers & request words
        "uh", "um", "umm", "hmm", "erm", "ah", "oh", "eh", "like", "okay", "ok", "hey", "hi", "hello",
        "please", "pls", "check", "search", "find", "show", "give", "me", "i", "need", "want",
        "for", "the", "this", "that", "of", "in", "on", "with", "is", "are", "have", "has",
        "bro", "sir", "boss",
        "tempered", "temper", "glass", "screen", "guard", "protector", "mobile",
        "model", "cover", "case", "back", "front", "uv", "matte", "clear", "privacy",
        // Hindi / Hinglish
        "bhai", "bhaiya", "yaar", "ji", "ek", "mera", "mere",
        "ka", "ke", "ki", "ko", "mein", "chahiye", "dikhao", "batao", "dikhana", "batana",
        "hai", "kya", "wala", "wali", "wale", "dena", "do",
        // Tamil / Tanglish
        "venum", "vendum", "irukka", "iruka", "irukaa", "podanum", "kudunga", "kodunga",
        "kaatu", "kaatunga", "kedaikuma", "anna", "machan", "machi", "thambi",
        "ku", "kku", "oda", "la", "oru", "entha", "intha", "antha", "enga",
        "paaru", "parunga", "sollu", "sollunga"
    )

    private val KNOWN_BRANDS_LOWER: Set<String> = setOf(
        "vivo", "iqoo", "redmi", "xiaomi", "poco", "realme", "oneplus", "oppo",
        "samsung", "galaxy", "moto", "motorola", "infinix", "tecno", "lava",
        "nothing", "cmf", "iphone", "apple", "pixel", "google", "itel", "honor",
        "nokia", "huawei", "asus", "sony", "lenovo", "zte", "nubia", "hmd"
    )

    /**
     * Core brand & model vocabulary always included in Android 13+ biasing alongside
     * real catalog model names.
     */
    val BIASING_STRINGS: ArrayList<String> = arrayListOf(
        "Vivo", "iQOO", "Redmi", "Xiaomi", "POCO", "Realme", "OnePlus", "OPPO",
        "Samsung", "Galaxy", "Motorola", "Moto", "Infinix", "Tecno", "Lava",
        "Nothing", "CMF", "iPhone", "Pixel", "Itel", "Honor",
        "Pro", "Pro Plus", "Ultra", "Lite", "Neo", "Plus", "Max",
        "Narzo", "Note", "Nord", "Reno", "Edge", "Turbo", "Power", "Elite", "5G", "4G"
    )

    /**
     * Builds the Android 13+ (`EXTRA_BIASING_STRINGS`) list from actual catalog model names
     * plus core smartphone brand/series terms, deduplicated and capped to stay safely within
     * Android Binder IPC limits.
     */
    fun buildBiasingStrings(
        catalogModels: Collection<String>,
        maxCount: Int = 200
    ): ArrayList<String> {
        val result = ArrayList<String>(maxCount.coerceAtLeast(1))
        val seenLower = HashSet<String>(maxCount * 2)

        fun tryAdd(raw: String) {
            if (result.size >= maxCount) return
            val clean = raw.trim()
            if (clean.length !in 2..40) return
            if (seenLower.add(clean.lowercase(Locale.ROOT))) {
                result.add(clean)
            }
        }

        // Prioritize real catalog model names first (cleanest multi-token branded names first)
        val sortedCatalog = catalogModels
            .asSequence()
            .map { it.trim() }
            .filter { it.length in 3..40 }
            .sortedByDescending { name ->
                val hasBrand = ExactModelMatcher.parseKey(name).brand != null
                (if (hasBrand) 100 else 0) + (if (name.any { it.isDigit() }) 10 else 0)
            }
        for (model in sortedCatalog) {
            tryAdd(model)
            if (result.size >= maxCount - BIASING_STRINGS.size) break
        }
        for (core in BIASING_STRINGS) {
            tryAdd(core)
        }
        return result
    }

    /**
     * Extracts the final self-corrected clause from a spoken utterance, preserving the brand
     * from the pre-pivot clause whenever the speaker only corrects the model name.
     *
     * Examples:
     * - `"Samsung A54, no, A55"` -> `"Samsung A55"`
     * - `"Vivo T5, no, T5x"` -> `"Vivo T5x"`
     * - `"Vivo T5, no, Samsung A55"` -> `"Samsung A55"` (new brand spoken -> do NOT carry over Vivo)
     * - `"uh vivo t2 pro wait no sorry vivo x80 pro 5g"` -> `"vivo x80 pro 5g"`
     */
    fun extractFinalCorrectedClause(rawText: String): String {
        val withoutIndic = INDIC_FILLERS_REGEX.replace(rawText.trim(), " ")
        val cleanedPunct = PUNCTUATION_CLEAN_REGEX.replace(withoutIndic, " ")
        val normalized = WHITESPACE_REGEX.replace(cleanedPunct, " ").trim()
        if (normalized.isEmpty()) return ""

        val matches = CORRECTION_PIVOT_REGEX.findAll(normalized).toList()
        if (matches.isEmpty()) return normalized

        // Walk backward from the latest pivot; take the trailing clause if it has non-filler tokens
        for (i in matches.indices.reversed()) {
            val pivot = matches[i]
            val afterPivot = normalized.substring(pivot.range.last + 1).trim()
            val afterTokens = afterPivot.split(WHITESPACE_REGEX).filter { tok ->
                val lower = tok.lowercase(Locale.ROOT)
                tok.isNotBlank() &&
                    !FILLER_WORDS.contains(lower) &&
                    !ELONGATED_FILLER_REGEX.matches(tok)
            }
            if (afterTokens.isNotEmpty()) {
                val afterHasBrand = detectLastSpokenBrand(afterPivot) != null
                if (!afterHasBrand) {
                    val beforePivot = normalized.substring(0, pivot.range.first).trim()
                    val carriedBrand = detectLastSpokenBrand(beforePivot)
                    if (carriedBrand != null) {
                        return "$carriedBrand $afterPivot"
                    }
                }
                return afterPivot
            }
        }

        // If user paused right after saying "wait"/"sorry"/"no" with nothing after it yet, keep pre-pivot phrase
        val firstBefore = normalized.substring(0, matches.first().range.first).trim()
        return firstBefore.ifEmpty { normalized }
    }

    /**
     * Detects the most recently mentioned smartphone brand in a raw spoken clause
     * (after phonetic normalization so `"moto"`, `"one plus"`, `"real me"`, `"i phone"` are recognized).
     */
    private fun detectLastSpokenBrand(rawClause: String): String? {
        if (rawClause.isBlank()) return null
        var text = MULTI_WORD_FILLERS_REGEX.replace(rawClause, " ")
        for ((pattern, replacement) in PHONETIC_CORRECTIONS) {
            text = pattern.replace(text, replacement)
        }
        val tokens = text.split(WHITESPACE_REGEX).filter { it.isNotBlank() }
        var lastBrand: String? = null
        for (tok in tokens) {
            val lower = tok.lowercase(Locale.ROOT)
            if (lower in KNOWN_BRANDS_LOWER) {
                lastBrand = when (lower) {
                    "galaxy" -> "Samsung"
                    "moto" -> "Motorola"
                    "iphone", "apple" -> "iPhone"
                    else -> ExactModelMatcher.formatBrandDisplay(lower).ifEmpty { tok }
                }
            } else {
                val key = ExactModelMatcher.parseKey(tok)
                if (key.brand != null) {
                    lastBrand = if (key.brand == "apple") "iPhone" else ExactModelMatcher.formatBrandDisplay(key.brand)
                }
            }
        }
        return lastBrand
    }

    /**
     * Converts spoken English numbers and compound numbers into digits while preserving
     * non-number words and guarding `"to"`/`"too"` so they only convert in clear model-number context.
     */
    private fun convertWordsToNumbers(text: String): String {
        val words = text.split(WHITESPACE_REGEX).filter { it.isNotBlank() }
        if (words.isEmpty()) return ""

        val output = mutableListOf<String>()
        var i = 0
        while (i < words.size) {
            val rawWord = words[i]
            val lower = rawWord.lowercase(Locale.ROOT)

            if (lower == "to" || lower == "too") {
                val prev = output.lastOrNull().orEmpty()
                val next = words.getOrNull(i + 1)?.lowercase(Locale.ROOT).orEmpty()
                val isModelContext = (prev.length == 1 && prev[0].isLetter()) ||
                    prev.lowercase(Locale.ROOT) in KNOWN_BRANDS_LOWER ||
                    next in setOf("pro", "pro+", "plus", "max", "lite", "ultra", "x", "e", "r", "a", "5g", "4g")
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

                // Handle tens + ones: "thirty four" -> 34, "fifty five" -> 55, "twenty nine" -> 29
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

    private fun collapseConsecutiveRepeatedWords(text: String): String {
        val tokens = text.split(WHITESPACE_REGEX).filter { it.isNotBlank() }
        if (tokens.size <= 1) return text.trim()
        val deduped = ArrayList<String>(tokens.size)
        for (tok in tokens) {
            val prev = deduped.lastOrNull()
            if (prev == null || !prev.equals(tok, ignoreCase = true)) {
                deduped.add(tok)
            }
        }
        return deduped.joinToString(" ")
    }

    /**
     * Deterministic multilingual natural-speech cleaning pipeline:
     * 1. Self-correction clause extraction (preserving brand when only model changes)
     * 2. Elongated filler (`aaah`, `umm`, `uhh`, `ohh`), stutter (`g-g`), and phrase stripping
     *    (English + Tamil/Tanglish + Hindi/Hinglish)
     * 3. Phonetic brand & series normalization (`Moto` -> `Motorola`, `One Plus` -> `OnePlus`,
     *    `i Phone` -> `iPhone`, `Real Me` -> `Realme`)
     * 4. Repeated consecutive word collapse (`Vivo vivo T5` -> `Vivo T5`)
     * 5. Spoken number conversion (`thirty four` -> `34`, `thirteen` -> `13`, `pro plus` -> `Pro+`)
     * 6. Proper display name formatting via [ExactModelMatcher.formatProperDisplayName]
     */
    fun cleanQuery(rawText: String): String {
        if (rawText.isBlank()) return ""

        // Step 1: Discard abandoned clauses before self-correction pivots (carrying over brand if needed)
        var text = extractFinalCorrectedClause(rawText)
        if (text.isBlank()) return ""

        // Step 2: Collapse hyphenated stutters ("g-g 34" -> "g 34") and strip elongated fillers ("ummm", "aaaah", "uhhh", "ohhh")
        text = HYPHEN_STUTTER_REGEX.replace(text, "$1")
        text = ELONGATED_FILLER_REGEX.replace(text, " ")

        // Step 3: Strip multi-word conversational English, Tamil/Tanglish, and Hindi/Hinglish phrases
        text = MULTI_WORD_FILLERS_REGEX.replace(text, " ")
        text = INDIC_FILLERS_REGEX.replace(text, " ")

        // Step 4: Collapse consecutive repeated words BEFORE phonetics ("vivo vivo t5" -> "vivo t5")
        text = collapseConsecutiveRepeatedWords(text)

        // Step 5: Phonetic brand/series correction BEFORE number conversion so "one plus" -> "OnePlus"
        for ((pattern, replacement) in PHONETIC_CORRECTIONS) {
            text = pattern.replace(text, replacement)
        }

        // Collapse again AFTER phonetics (e.g. "motorola moto g34" -> "Motorola Motorola g34" -> "Motorola g34")
        text = collapseConsecutiveRepeatedWords(text)

        // Step 6: Convert spoken numbers ("thirty four" -> "34", "thirteen" -> "13")
        text = convertWordsToNumbers(text)

        // Step 7: Merge single-letter series + number ("g 34" -> "G34", "a 55" -> "A55", "t 5" -> "T5")
        text = SINGLE_LETTER_NUM_REGEX.replace(text) { m ->
            "${m.groupValues[1].uppercase(Locale.ROOT)}${m.groupValues[2]}"
        }

        // Merge model number + single trailing variant letter ("12 r" -> "12R", "T5 x" -> "T5X", "2 a" -> "2A")
        text = NUM_TRAILING_VARIANT_REGEX.replace(text) { m ->
            "${m.groupValues[1].uppercase(Locale.ROOT)}${m.groupValues[2].uppercase(Locale.ROOT)}"
        }

        // Normalize "pro plus" / "pro +" -> "Pro+"
        text = PRO_PLUS_FINAL_REGEX.replace(text, "Pro+")

        // Step 8: Strip remaining single-word fillers (preserve "phone" right after "Nothing")
        val rawTokens = text.split(WHITESPACE_REGEX).filter { it.isNotBlank() }
        val keptTokens = ArrayList<String>(rawTokens.size)
        for (tok in rawTokens) {
            val trimmed = tok.trim()
            val lower = trimmed.lowercase(Locale.ROOT)
            val prevLower = keptTokens.lastOrNull()?.lowercase(Locale.ROOT).orEmpty()
            val keepPhoneWord = lower == "phone" && prevLower == "nothing"
            when {
                trimmed.isEmpty() -> Unit
                lower == "a" -> Unit // standalone article after "a 55" was already merged to "A55"
                lower == "phone" && !keepPhoneWord -> Unit
                ELONGATED_FILLER_REGEX.matches(trimmed) -> Unit
                FILLER_WORDS.contains(lower) -> Unit
                else -> keptTokens.add(trimmed)
            }
        }

        val collapsed = collapseConsecutiveRepeatedWords(keptTokens.joinToString(" ")).trim()
        if (collapsed.isEmpty()) return ""

        val formatted = ExactModelMatcher.formatProperDisplayName(collapsed)
        return WHITESPACE_REGEX.replace(formatted.ifBlank { collapsed }, " ").trim()
    }

    /**
     * Checks ALL N-best SpeechRecognizer hypotheses (up to 5) strictly against the catalog
     * using [ExactModelMatcher] exact matching rules.
     *
     * - ZERO fuzzy/Levenshtein matching. Never changes or guesses a suffix (`T5`, `T5x`,
     *   `G34`, and `G34 Power` remain strictly distinct; 4G/5G rules are strictly respected).
     * - 1 distinct exact match -> [VoiceMatchResult.ExactMatch] (auto-search).
     * - 2+ distinct exact matches -> [VoiceMatchResult.MultipleMatches] (show tappable choices).
     * - 0 exact matches -> [VoiceMatchResult.NoMatch] (keep cleaned text in search box for editing).
     */
    fun resolveBestHypothesis(
        hypotheses: List<String>,
        catalogModels: Collection<String>,
        dualNetworkModels: Set<String> = emptySet()
    ): VoiceMatchResult {
        val rawCandidates = hypotheses.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(5)
            .toList()
        if (rawCandidates.isEmpty()) return VoiceMatchResult.NoMatch("")

        val cleanedHypotheses = rawCandidates.map { cleanQuery(it) }.filter { it.isNotBlank() }.distinct()
        val primaryCleaned = cleanedHypotheses.firstOrNull().orEmpty()
        if (primaryCleaned.isEmpty() || catalogModels.isEmpty()) {
            return VoiceMatchResult.NoMatch(primaryCleaned)
        }

        // Parse catalog models once using ExactModelMatcher
        data class ParsedCatalogEntry(
            val label: String,
            val key: ExactModelMatcher.ModelKey
        )

        val parsedCatalog = ArrayList<ParsedCatalogEntry>(catalogModels.size)
        for (rawModel in catalogModels) {
            val trimmed = rawModel.trim()
            if (trimmed.isEmpty()) continue
            val key = ExactModelMatcher.parseKey(trimmed)
            if (key.isValid) {
                parsedCatalog.add(ParsedCatalogEntry(label = trimmed, key = key))
            }
        }
        if (parsedCatalog.isEmpty()) {
            return VoiceMatchResult.NoMatch(primaryCleaned)
        }

        val resolvedDualModels = if (dualNetworkModels.isNotEmpty()) {
            dualNetworkModels
        } else {
            ExactModelMatcher.detectDualNetworkModels(parsedCatalog.asSequence().map { it.key })
        }

        // Collect all distinct exact catalog matches across all N-best hypotheses (preserving rank order)
        val exactBySignature = LinkedHashMap<String, Pair<String, ExactModelMatcher.ModelKey>>()

        for (cleaned in cleanedHypotheses) {
            val hKey = ExactModelMatcher.parseKey(cleaned)
            if (!hKey.isValid) continue
            val hIsDual = hKey.compactModel in resolvedDualModels || CatalogCorrections.isDualNetworkModel(hKey)

            for (entry in parsedCatalog) {
                if (!ExactModelMatcher.isExactMatch(entry.key, hKey, modelHasBoth4GAnd5G = hIsDual)) {
                    continue
                }
                val netBucket = CatalogSearchIndex.networkBucketFor(entry.key, resolvedDualModels)
                val sig = "${entry.key.brand.orEmpty()}|${entry.key.compactModel}|$netBucket"
                val displayLabel = ExactModelMatcher.formatProperDisplayName(entry.label).ifBlank { entry.label }
                val existing = exactBySignature[sig]
                if (existing == null || shouldPreferVoiceLabel(existing.first, displayLabel)) {
                    exactBySignature[sig] = displayLabel to entry.key
                }
            }
        }

        if (exactBySignature.isEmpty()) {
            return VoiceMatchResult.NoMatch(cleanedQuery = primaryCleaned)
        }

        // If the same (compactModel, networkBucket) has both a branded and unbranded entry, keep branded
        val collapsedByModelBucket = LinkedHashMap<String, MutableList<Pair<String, ExactModelMatcher.ModelKey>>>()
        for ((_, pair) in exactBySignature) {
            val netBucket = CatalogSearchIndex.networkBucketFor(pair.second, resolvedDualModels)
            val bucketKey = "${pair.second.compactModel}|$netBucket"
            collapsedByModelBucket.getOrPut(bucketKey) { ArrayList() }.add(pair)
        }

        val distinctMatches = ArrayList<String>(exactBySignature.size)
        for (entries in collapsedByModelBucket.values) {
            val branded = entries.filter { it.second.brand != null }
            val chosen = if (branded.isNotEmpty()) branded else entries
            for ((label, _) in chosen) {
                if (distinctMatches.none { it.equals(label, ignoreCase = true) }) {
                    distinctMatches.add(label)
                }
            }
        }

        return when {
            distinctMatches.size == 1 -> VoiceMatchResult.ExactMatch(
                matchedModel = distinctMatches.first(),
                cleanedQuery = primaryCleaned
            )
            distinctMatches.size > 1 -> VoiceMatchResult.MultipleMatches(
                choices = distinctMatches.take(6),
                cleanedQuery = primaryCleaned
            )
            else -> VoiceMatchResult.NoMatch(cleanedQuery = primaryCleaned)
        }
    }

    private fun shouldPreferVoiceLabel(existing: String, candidate: String): Boolean {
        val exBrand = ExactModelMatcher.parseKey(existing).brand != null
        val candBrand = ExactModelMatcher.parseKey(candidate).brand != null
        if (candBrand && !exBrand) return true
        if (exBrand && !candBrand) return false
        return candidate.length in 3 until existing.length
    }
}

/**
 * State and controller for native Android [SpeechRecognizer] with live partial results
 * streamed directly into the search box, natural pause timeouts, English/Tamil/Hindi mixed-speech
 * handling, 5 N-best alternatives, and Android 13+ catalog biasing (`EXTRA_BIASING_STRINGS`).
 */
class VoiceSearchState(
    private val context: Context,
    private val onPartialResult: (String) -> Unit = {},
    private val catalogBiasingProvider: () -> Collection<String> = { emptyList() },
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
                // Allow short natural pauses before stopping so users can speak & self-correct comfortably
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1500L)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val biasing = VoiceSearchHelper.buildBiasingStrings(
                        catalogModels = catalogBiasingProvider()
                    )
                    putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, biasing)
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
                        onPartialResult(extractedPreview.ifBlank { bestPartial })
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
