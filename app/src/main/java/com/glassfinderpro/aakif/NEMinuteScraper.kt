package com.glassfinderpro.aakif

import android.content.Context
import android.util.Log
import android.util.LruCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.Request
import org.jsoup.Jsoup
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale

class NEMinuteScraper(private val appContext: Context? = null) {
    companion object {
        private val WHITESPACE_REGEX = Regex("\\s+")
    }

    private val cache = object : LruCache<String, List<NEMinuteItem>>(64) {}

    fun getCached(keyword: String): List<NEMinuteItem>? {
        return cache.get(keyword.trim().lowercase(Locale.ROOT))
    }

    fun clearCache() {
        cache.evictAll()
    }

    fun scrapeProductModels(keyword: String, bypassCache: Boolean = false): List<NEMinuteItem> {
        val cacheKey = keyword.trim().lowercase(Locale.ROOT)
        if (!bypassCache) {
            cache.get(cacheKey)?.let {
                Log.d("NEMinuteScraper", "Returning cached result for: $cacheKey")
                return it
            }
        }

        val encodedKeyword = URLEncoder.encode(keyword, "UTF-8")
        val url = "https://www.princeshop.cn/search?keyword=$encodedKeyword&article_id=&type=model"

        Log.d("NEMinuteScraper", "Fetching URL: $url")
        val request = Request.Builder()
            .url(url)
            .addHeader("User-Agent", "Mozilla/5.0 (Linux; Android 13; SM-T837A) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/116.0.0.0 Safari/537.36")
            .addHeader("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8")
            .addHeader("Accept-Language", "en-IN,en-US;q=0.9,en;q=0.8")
            .addHeader("Cookie", "lang=zh-cn")
            .build()

        var lastException: Exception? = null
        for (attempt in 1..3) {
            try {
                return executeScrape(request, cacheKey)
            } catch (e: Exception) {
                lastException = e
                Log.w("NEMinuteScraper", "Attempt $attempt failed: ${e.message}")
                if (attempt < 3) {
                    try { Thread.sleep(300L * attempt) } catch (_: Exception) {}
                }
            }
        }
        throw lastException ?: IOException("Failed to connect to NE-Minute server")
    }

    private fun executeScrape(request: Request, cacheKey: String): List<NEMinuteItem> {
        NetworkHelper.sharedClient(appContext).newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Unexpected HTTP code: ${response.code}")
            }
            val html = response.body?.string() ?: ""
            if (html.isEmpty()) {
                return emptyList()
            }

            val document = Jsoup.parse(html)
            val productBlocks = document.select("div.Jieguo_list")
            Log.d("NEMinuteScraper", "Found ${productBlocks.size} product blocks")

            val results = mutableListOf<NEMinuteItem>()

            for (block in productBlocks) {
                val leftDiv = block.selectFirst("div.Jieguo_list_left")
                val img = leftDiv?.selectFirst("img")
                var imageUrl = img?.attr("src") ?: ""
                if (imageUrl.isNotEmpty() && !imageUrl.startsWith("http")) {
                    imageUrl = "https://www.princeshop.cn" + if (imageUrl.startsWith("/")) imageUrl else "/$imageUrl"
                }

                val rightTopDiv = block.selectFirst("div.Jieguo_list_right_top")
                val h2 = rightTopDiv?.selectFirst("h2")
                val title = h2?.text()?.trim() ?: ""

                val p = rightTopDiv?.selectFirst("p")
                val type = p?.text()?.trim() ?: ""

                val compatibleDevices = mutableListOf<String>()
                val deviceGroups = mutableListOf<DeviceGroup>()
                var currentGroupName = "General"
                var currentGroupDevices = mutableListOf<String>()

                val liElements = block.select("ul li")
                for (li in liElements) {
                    val liText = li.text().trim()
                    if (liText.isEmpty()) continue

                    val lowerText = liText.lowercase(Locale.ROOT)
                    if (lowerText.contains("special glue")) {
                        continue
                    }
                    if (lowerText.contains("model code")) {
                        if (currentGroupDevices.isNotEmpty()) {
                            deviceGroups.add(DeviceGroup(currentGroupName, currentGroupDevices))
                            currentGroupDevices = mutableListOf()
                        }
                        currentGroupName = liText
                        continue
                    }

                    compatibleDevices.add(liText)
                    currentGroupDevices.add(liText)
                }
                if (currentGroupDevices.isNotEmpty()) {
                    deviceGroups.add(DeviceGroup(currentGroupName, currentGroupDevices))
                }

                if (title.isNotEmpty()) {
                    results.add(
                        NEMinuteItem(
                            title = title,
                            type = type,
                            imageUrl = imageUrl,
                            compatibleDevices = compatibleDevices,
                            deviceGroups = deviceGroups
                        )
                    )
                }
            }
            cache.put(cacheKey, results)
            return results
        }
    }

    /**
     * Multi-way progressive fallback search for NE-Minute using SmartQueryEngine.
     */
    suspend fun scrapeWithSmartFallback(
        keyword: String,
        bypassCache: Boolean = false
    ): SearchResolutionResult<NEMinuteItem> {
        val trimmed = keyword.trim()
        if (trimmed.isEmpty()) {
            return SearchResolutionResult(
                items = emptyList(),
                originalQuery = "",
                matchedQuery = "",
                fallbackReason = null,
                triedQueries = emptyList(),
                aliasSuggestions = emptyList()
            )
        }

        return SmartQueryEngine.resolveSearch(
            scopeTag = "ne_minute",
            originalQuery = trimmed,
            bypassCache = bypassCache,
            fetcher = { candidate ->
                currentCoroutineContext().ensureActive()
                val raw = scrapeProductModels(candidate, bypassCache = bypassCache)
                filterAndRankItems(raw, candidate)
            },
            offlineFuzzyFallback = { cleanedQuery ->
                try {
                    val snapshot = cache.snapshot().values.flatten()
                        .distinctBy { "${it.title}|${it.type}|${it.imageUrl}" }
                    fuzzyMatchCachedItems(snapshot, cleanedQuery)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    emptyList()
                }
            }
        )
    }

    fun filterAndRankItems(items: List<NEMinuteItem>, query: String): List<NEMinuteItem> {
        val qTrimmed = query.trim()
        if (qTrimmed.isEmpty()) return emptyList()

        return items
            .filter { isNEMinuteItemMatch(it, qTrimmed) }
            .map { filterItemForQuery(it, qTrimmed) }
            .sortedByDescending { calculateRelevanceScore(it, qTrimmed) }
    }

    private fun fuzzyMatchCachedItems(snapshot: List<NEMinuteItem>, query: String): List<NEMinuteItem> {
        if (snapshot.isEmpty() || query.isBlank()) return emptyList()
        val direct = filterAndRankItems(snapshot, query)
        if (direct.isNotEmpty()) return direct

        val scored = snapshot.mapNotNull { item ->
            val allDevices = if (item.deviceGroups.isNotEmpty()) {
                item.deviceGroups.flatMap { it.devices }
            } else {
                item.compatibleDevices
            }
            val bestDevScore = allDevices.maxOfOrNull { SmartQueryEngine.fuzzyScore(query, it) } ?: 0.0
            val titleScore = SmartQueryEngine.fuzzyScore(query, item.title)
            val best = maxOf(bestDevScore, titleScore)
            if (best >= 0.68) item to best else null
        }
        return scored.sortedByDescending { it.second }.map { it.first }.take(20)
    }

    private fun filterItemForQuery(item: NEMinuteItem, query: String): NEMinuteItem {
        val qLower = query.trim().lowercase(Locale.ROOT)
        val qClean = SmartQueryEngine.normalizeAlphanumeric(qLower)
        val terms = qLower.split(WHITESPACE_REGEX).filter { it.length >= 2 }
        val cleanTerms = terms.map { SmartQueryEngine.normalizeAlphanumeric(it) }.filter { it.isNotEmpty() }

        fun deviceMatches(dev: String): Boolean {
            val devLower = dev.lowercase(Locale.ROOT)
            val devClean = SmartQueryEngine.normalizeAlphanumeric(devLower)
            if (devLower.contains(qLower) || (qClean.isNotEmpty() && devClean.contains(qClean))) return true
            if (terms.size > 1) {
                if (terms.all { devLower.contains(it) }) return true
                if (cleanTerms.isNotEmpty() && cleanTerms.all { devClean.contains(it) }) return true
            }
            return false
        }

        if (item.deviceGroups.isNotEmpty()) {
            val matchingGroups = item.deviceGroups.mapNotNull { group ->
                val hasMatchingDevice = group.devices.any { deviceMatches(it) }
                val groupNameMatches = group.groupName.lowercase(Locale.ROOT).contains(qLower) ||
                        (qClean.isNotEmpty() && SmartQueryEngine.normalizeAlphanumeric(group.groupName).contains(qClean))

                if (hasMatchingDevice || groupNameMatches) {
                    val sortedDevices = group.devices.sortedByDescending { deviceMatches(it) }
                    group.copy(devices = sortedDevices)
                } else {
                    null
                }
            }

            if (matchingGroups.isNotEmpty()) {
                return item.copy(
                    deviceGroups = matchingGroups,
                    compatibleDevices = matchingGroups.flatMap { it.devices }
                )
            }
        }

        val sortedDevices = item.compatibleDevices.sortedByDescending { deviceMatches(it) }
        return item.copy(compatibleDevices = sortedDevices)
    }

    private fun isNEMinuteItemMatch(item: NEMinuteItem, query: String): Boolean {
        val qTrimmed = query.trim()
        if (qTrimmed.isEmpty()) return false

        val qLower = qTrimmed.lowercase(Locale.ROOT)
        val qClean = SmartQueryEngine.normalizeAlphanumeric(qLower)

        if (item.title.lowercase(Locale.ROOT).contains(qLower)) return true
        if (qClean.isNotEmpty() && SmartQueryEngine.normalizeAlphanumeric(item.title).contains(qClean)) return true
        if (item.type.lowercase(Locale.ROOT).contains(qLower)) return true

        val terms = qLower.split(WHITESPACE_REGEX).filter { it.length >= 2 }
        val cleanTerms = terms.map { SmartQueryEngine.normalizeAlphanumeric(it) }.filter { it.isNotEmpty() }

        val allDevices = if (item.deviceGroups.isNotEmpty()) {
            item.deviceGroups.flatMap { it.devices }
        } else {
            item.compatibleDevices
        }

        for (device in allDevices) {
            val devLower = device.lowercase(Locale.ROOT)
            if (devLower.contains(qLower)) return true

            val devClean = SmartQueryEngine.normalizeAlphanumeric(devLower)
            if (qClean.isNotEmpty() && devClean.contains(qClean)) return true

            if (terms.size > 1) {
                if (terms.all { devLower.contains(it) }) return true
                if (cleanTerms.isNotEmpty() && cleanTerms.all { devClean.contains(it) }) return true

                val combined = "${item.title} $device".lowercase(Locale.ROOT)
                if (terms.all { combined.contains(it) }) return true
            }
        }

        if (terms.size > 1 && terms.all { item.title.lowercase(Locale.ROOT).contains(it) }) {
            return true
        }

        return false
    }

    private fun calculateRelevanceScore(item: NEMinuteItem, query: String): Int {
        val qLower = query.trim().lowercase(Locale.ROOT)
        val qClean = SmartQueryEngine.normalizeAlphanumeric(qLower)
        var score = 0

        val titleLower = item.title.lowercase(Locale.ROOT)
        val titleClean = SmartQueryEngine.normalizeAlphanumeric(titleLower)

        if (titleLower == qLower || (qClean.isNotEmpty() && titleClean == qClean)) {
            score += 500
        } else if (titleLower.startsWith(qLower) || (qClean.isNotEmpty() && titleClean.startsWith(qClean))) {
            score += 300
        } else if (titleLower.contains(qLower) || (qClean.isNotEmpty() && titleClean.contains(qClean))) {
            score += 150
        }

        val allDevices = if (item.deviceGroups.isNotEmpty()) {
            item.deviceGroups.flatMap { it.devices }
        } else {
            item.compatibleDevices
        }

        for (dev in allDevices) {
            val devLower = dev.lowercase(Locale.ROOT)
            val devClean = SmartQueryEngine.normalizeAlphanumeric(devLower)

            if (devLower == qLower || (qClean.isNotEmpty() && devClean == qClean)) {
                score += 400
                break
            } else if (devLower.startsWith(qLower) || (qClean.isNotEmpty() && devClean.startsWith(qClean))) {
                score += 250
            } else if (devLower.contains(qLower) || (qClean.isNotEmpty() && devClean.contains(qClean))) {
                score += 100
            }
        }

        val terms = qLower.split(WHITESPACE_REGEX).filter { it.length >= 2 }
        terms.forEach { term ->
            if (titleLower.contains(term)) score += 15
            if (allDevices.any { it.lowercase(Locale.ROOT).contains(term) }) score += 15
        }

        return score
    }
}
