package com.glassfinderpro.aakif

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Result of fuzzy matching spoken queries against existing models.
 */
sealed class VoiceMatchResult {
    data class StrongMatch(val matchedModel: String) : VoiceMatchResult()
    data class CloseMatches(val bestModel: String, val suggestions: List<String>) : VoiceMatchResult()
    data class NoMatch(val cleanedQuery: String) : VoiceMatchResult()
}

object VoiceSearchHelper {

    private val wordToNumber = mapOf(
        "zero" to 0, "one" to 1, "two" to 2, "three" to 3, "four" to 4,
        "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9,
        "ten" to 10, "eleven" to 11, "twelve" to 12, "thirteen" to 13,
        "fourteen" to 14, "fifteen" to 15, "sixteen" to 16, "seventeen" to 17,
        "eighteen" to 18, "nineteen" to 19, "twenty" to 20, "thirty" to 30,
        "forty" to 40, "fifty" to 50, "sixty" to 60, "seventy" to 70,
        "eighty" to 80, "ninety" to 90, "hundred" to 100
    )

    private val brandMishearings = listOf(
        Regex("""(?i)\b(i\s*queue|i\s*q|iku|ikoo)\b""") to "IQOO",
        Regex("""(?i)\b(vee\s*vo|veevo)\b""") to "VIVO",
        Regex("""(?i)\b(poko)\b""") to "POCO",
        Regex("""(?i)\b(real\s*me)\b""") to "REALME",
        Regex("""(?i)\b(one\s*plus)\b""") to "ONEPLUS",
        Regex("""(?i)\b(red\s*me)\b""") to "REDMI",
        Regex("""(?i)\b(sam\s*sung)\b""") to "SAMSUNG",
        Regex("""(?i)\b(oh\s*pa|o\s*po)\b""") to "OPPO"
    )

    private val fillerWords = setOf(
        "model", "search", "find", "show", "for", "glass", "tempered",
        "screen", "guard", "please", "mobile", "phone", "give", "me"
    )

    /**
     * Converts spoken word numbers into digit strings, e.g. "seventy" -> "70", "twenty five" -> "25".
     */
    private fun convertWordsToNumbers(text: String): String {
        val words = text.lowercase(Locale.ROOT).split(Regex("""\s+""")).filter { it.isNotBlank() }
        val outputWords = mutableListOf<String>()

        var i = 0
        while (i < words.size) {
            val w = words[i].lowercase(Locale.ROOT)
            val num = wordToNumber[w]

            if (num != null) {
                // Check if next word is also a single digit to make composite (e.g. "twenty" "five" -> 25)
                if (num in 20..90 && num % 10 == 0 && i + 1 < words.size) {
                    val nextNum = wordToNumber[words[i + 1].lowercase(Locale.ROOT)]
                    if (nextNum != null && nextNum in 1..9) {
                        outputWords.add((num + nextNum).toString())
                        i += 2
                        continue
                    }
                }
                outputWords.add(num.toString())
                i++
            } else {
                outputWords.add(words[i])
                i++
            }
        }
        return outputWords.joinToString(" ")
    }

    /**
     * Clean speech text according to requirements:
     * - Spoken numbers to digits ("v seventy" -> "V70", "reno fifteen pro" -> "reno 15 pro", "s two fe" -> "S2 FE")
     * - Brand mishearings
     * - Remove filler words
     * - Trim spaces
     */
    fun cleanQuery(rawText: String): String {
        if (rawText.isBlank()) return ""

        var text = rawText.trim()

        // 1. Fix common brand mishearings
        for ((pattern, replacement) in brandMishearings) {
            text = pattern.replace(text, replacement)
        }

        // 2. Convert spoken numbers to digits
        text = convertWordsToNumbers(text)

        // 3. Compact single letter series followed by number: "v 70" -> "V70", "s 2" -> "S2", "s 24" -> "S24"
        text = Regex("""(?i)\b([a-z])\s+(\d+)\b""").replace(text) { match ->
            "${match.groupValues[1].uppercase(Locale.ROOT)}${match.groupValues[2]}"
        }

        // 4. Handle "pro plus" -> "pro+"
        text = Regex("""(?i)\bpro\s+plus\b""").replace(text, "Pro+")

        // 5. Remove filler words
        val tokens = text.split(Regex("""\s+""")).filter { token ->
            val cleanToken = token.lowercase(Locale.ROOT).trim()
            cleanToken.isNotEmpty() && !fillerWords.contains(cleanToken)
        }

        val cleaned = tokens.joinToString(" ").trim()
        return if (cleaned.isNotEmpty()) cleaned else rawText.trim()
    }

    /**
     * Fuzzy compares the cleaned query against available model strings.
     */
    fun fuzzyMatchModel(query: String, availableModels: Collection<String>): VoiceMatchResult {
        val cleanQuery = cleanQuery(query)
        if (cleanQuery.isBlank() || availableModels.isEmpty()) {
            return VoiceMatchResult.NoMatch(cleanQuery)
        }

        val normalizedQuery = cleanQuery.replace(Regex("""[^a-zA-Z0-9]"""), "").lowercase(Locale.ROOT)
        if (normalizedQuery.isBlank()) {
            return VoiceMatchResult.NoMatch(cleanQuery)
        }

        val scoredModels = mutableListOf<Pair<String, Double>>()

        for (model in availableModels) {
            val normalizedModel = model.replace(Regex("""[^a-zA-Z0-9]"""), "").lowercase(Locale.ROOT)
            if (normalizedModel.isBlank()) continue

            val score = calculateSimilarity(normalizedQuery, normalizedModel, cleanQuery, model)
            if (score > 0.35) {
                scoredModels.add(model to score)
            }
        }

        if (scoredModels.isEmpty()) {
            return VoiceMatchResult.NoMatch(cleanQuery)
        }

        // Sort descending by score
        scoredModels.sortByDescending { it.second }

        val best = scoredModels.first()

        // Strong match if similarity >= 0.82 or exact normalized match
        if (best.second >= 0.82 || best.first.equals(cleanQuery, ignoreCase = true)) {
            return VoiceMatchResult.StrongMatch(best.first)
        }

        // Multiple close matches: take top 3 distinct
        val topMatches = scoredModels.take(3).map { it.first }.distinct()
        return VoiceMatchResult.CloseMatches(
            bestModel = best.first,
            suggestions = topMatches
        )
    }

    private fun calculateSimilarity(
        normQuery: String,
        normModel: String,
        rawQuery: String,
        rawModel: String
    ): Double {
        if (normQuery == normModel) return 1.0
        if (rawQuery.equals(rawModel, ignoreCase = true)) return 1.0

        // Substring checks
        if (normModel.startsWith(normQuery) || normQuery.startsWith(normModel)) {
            return 0.88 * (minOf(normQuery.length, normModel.length).toDouble() / maxOf(normQuery.length, normModel.length))
        }
        if (normModel.contains(normQuery) || normQuery.contains(normModel)) {
            return 0.82 * (minOf(normQuery.length, normModel.length).toDouble() / maxOf(normQuery.length, normModel.length))
        }

        // Levenshtein distance
        val dist = levenshteinDistance(normQuery, normModel)
        val maxLen = maxOf(normQuery.length, normModel.length)
        if (maxLen == 0) return 1.0
        return 1.0 - (dist.toDouble() / maxLen)
    }

    private fun levenshteinDistance(s1: String, s2: String): Int {
        val dp = Array(s1.length + 1) { IntArray(s2.length + 1) }
        for (i in 0..s1.length) dp[i][0] = i
        for (j in 0..s2.length) dp[0][j] = j

        for (i in 1..s1.length) {
            for (j in 1..s2.length) {
                val cost = if (s1[i - 1] == s2[j - 1]) 0 else 1
                dp[i][j] = minOf(
                    dp[i - 1][j] + 1,      // deletion
                    dp[i][j - 1] + 1,      // insertion
                    dp[i - 1][j - 1] + cost // substitution
                )
            }
        }
        return dp[s1.length][s2.length]
    }
}

/**
 * State and controller for native Android SpeechRecognizer.
 */
class VoiceSearchState(
    private val context: Context,
    private val onFinalText: (String) -> Unit,
    private val onError: (String) -> Unit
) {
    var isListening by mutableStateOf(false)
        private set
    var partialText by mutableStateOf("")
        private set
    var rmsLevel by mutableFloatStateOf(0f)
        private set

    private var speechRecognizer: SpeechRecognizer? = null
    private var silenceTimeoutJob: Job? = null

    val isAvailable: Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(scope: kotlinx.coroutines.CoroutineScope) {
        if (!isAvailable) {
            onError("Voice search not supported on this device")
            return
        }

        stopListening()

        try {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer = recognizer

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-IN")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isListening = true
                    partialText = "Listening..."
                    resetSilenceTimer(scope)
                }

                override fun onBeginningOfSpeech() {
                    resetSilenceTimer(scope)
                }

                override fun onRmsChanged(rmsdB: Float) {
                    rmsLevel = rmsdB
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    isListening = false
                }

                override fun onError(error: Int) {
                    isListening = false
                    silenceTimeoutJob?.cancel()
                    val message = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that, try again"
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Didn't catch that, try again"
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "No internet connection"
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required"
                        else -> "Voice search error, try again"
                    }
                    onError(message)
                }

                override fun onResults(results: Bundle?) {
                    isListening = false
                    silenceTimeoutJob?.cancel()
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val recognized = matches?.firstOrNull()?.trim() ?: ""
                    if (recognized.isNotEmpty()) {
                        partialText = recognized
                        onFinalText(recognized)
                    } else {
                        onError("Didn't catch that, try again")
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = matches?.firstOrNull()?.trim()
                    if (!text.isNullOrEmpty()) {
                        partialText = text
                        resetSilenceTimer(scope)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            recognizer.startListening(intent)
            isListening = true
            partialText = "Listening..."
            resetSilenceTimer(scope)

        } catch (e: Exception) {
            isListening = false
            onError("Voice search not supported on this device")
        }
    }

    private fun resetSilenceTimer(scope: kotlinx.coroutines.CoroutineScope) {
        silenceTimeoutJob?.cancel()
        // Auto-stop listening after 8 seconds of silence
        silenceTimeoutJob = scope.launch {
            delay(8000)
            if (isListening) {
                stopListening()
                onError("Didn't catch that, try again")
            }
        }
    }

    fun stopListening() {
        silenceTimeoutJob?.cancel()
        isListening = false
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        } catch (_: Exception) {}
        speechRecognizer = null
    }

    fun destroy() {
        stopListening()
    }
}
