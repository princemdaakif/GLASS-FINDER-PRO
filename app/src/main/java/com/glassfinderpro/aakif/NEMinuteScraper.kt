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
        return when (
            val result = fetchCatalogConditional(
                keyword = keyword,
                etag = null,
                lastModified = null,
                requireNonEmpty = false
            )
        ) {
            is ConditionalCatalogResult.Updated -> {
                cache.put(cacheKey, result.items)
                result.items
            }
            is ConditionalCatalogResult.NotModified -> cache.get(cacheKey).orEmpty()
        }
    }

    /**
     * Fetches the COMPLETE NE-Minute catalog using ETag (`If-None-Match`) and `Last-Modified`
     * (`If-Modified-Since`) conditional headers, with 3 retries using increasing delays and fresh
     * connections. Rejects empty/invalid HTML so existing saved Room data is never overwritten.
     */
    fun fetchFullCatalogConditional(
        etag: String?,
        lastModified: String?
    ): ConditionalCatalogResult<NEMinuteItem> {
        return fetchCatalogConditional(
            keyword = "",
            etag = etag,
            lastModified = lastModified,
            requireNonEmpty = true
        )
    }

    private fun fetchCatalogConditional(
        keyword: String,
        etag: String?,
        lastModified: String?,
        requireNonEmpty: Boolean
    ): ConditionalCatalogResult<NEMinuteItem> {
        val encodedKeyword = URLEncoder.encode(keyword, "UTF-8")
        val url = "https://www.princeshop.cn/search?keyword=$encodedKeyword&article_id=&type=model"

        Log.d("NEMinuteScraper", "Fetching URL: $url")
        val reqBuilder = Request.Builder()
            .url(url)
            .addHeader("User-Agent", "Mozilla/5.0 (Linux; Android 13; SM-T837A) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/116.0.0.0 Safari/537.36")
            .addHeader("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8")
            .addHeader("Accept-Language", "en-IN,en-US;q=0.9,en;q=0.8")
            .addHeader("Cookie", "lang=zh-cn")
        if (!etag.isNullOrBlank()) reqBuilder.addHeader("If-None-Match", etag)
        if (!lastModified.isNullOrBlank()) reqBuilder.addHeader("If-Modified-Since", lastModified)

        return NetworkHelper.executeWithRetry(
            client = NetworkHelper.sharedClient(appContext),
            request = reqBuilder.build()
        ) { response ->
            val respEtag = response.header("ETag") ?: etag
            val respLastMod = response.header("Last-Modified") ?: lastModified
            if (response.code == 304) {
                return@executeWithRetry ConditionalCatalogResult.NotModified(respEtag, respLastMod)
            }
            if (!response.isSuccessful) {
                throw IOException("Unexpected HTTP code: ${response.code}")
            }
            val html = response.body?.string().orEmpty()
            if (html.isBlank()) {
                if (requireNonEmpty) throw IOException("Empty NE-Minute HTML response")
                return@executeWithRetry ConditionalCatalogResult.Updated(emptyList(), respEtag, respLastMod)
            }

            val parsed = parseHtml(html)
            if (requireNonEmpty && parsed.isEmpty()) {
                throw IOException("Incomplete or unparseable NE-Minute catalog HTML")
            }
            ConditionalCatalogResult.Updated(
                items = parsed,
                etag = respEtag,
                lastModified = respLastMod
            )
        }
    }

    internal fun parseHtml(html: String): List<NEMinuteItem> {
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

            // Scope strictly to the product's right-pane <ul> elements (fallback to block <ul>)
            // and treat EVERY <ul> as its own independent glass group so server groups missing a
            // "(MODEL CODE)" header are NEVER merged into the preceding group.
            val ulElements = block.select("div.Jieguo_list_right ul").ifEmpty { block.select("ul") }
            ulElements.forEachIndexed { ulIndex, ul ->
                var currentGroupName = "Group ${ulIndex + 1}"
                var currentGroupDevices = mutableListOf<String>()

                for (li in ul.select("li")) {
                    val liText = li.text().trim()
                    if (liText.isEmpty()) continue

                    val lowerText = liText.lowercase(Locale.ROOT)
                    if (lowerText.contains("special glue") || lowerText.contains("unlock fingerprint")) {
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
        return results
    }

    /**
     * Exact-only NE-Minute search using the single shared [ExactModelMatcher].
     * Shows a glass group ONLY if at least one of its normalized model keys is an exact match.
     * Never uses contains, startsWith, regex partial match, similarity score, or nearby-model fallback.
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

        val apiKeyword = ExactModelMatcher.buildApiKeyword(trimmed)
        currentCoroutineContext().ensureActive()
        val matchedItems = try {
            val raw = scrapeProductModels(apiKeyword, bypassCache = bypassCache)
            filterAndRankItems(raw, trimmed)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val snapshot = cache.snapshot().values.flatten()
                .distinctBy { "${it.title}|${it.type}|${it.imageUrl}" }
            val localExact = filterAndRankItems(snapshot, trimmed)
            if (localExact.isNotEmpty()) {
                localExact
            } else {
                throw e
            }
        }

        return SearchResolutionResult(
            items = matchedItems,
            originalQuery = trimmed,
            matchedQuery = trimmed,
            fallbackReason = null,
            triedQueries = listOf(apiKeyword),
            aliasSuggestions = emptyList()
        )
    }

    fun filterAndRankItems(items: List<NEMinuteItem>, query: String): List<NEMinuteItem> {
        val qTrimmed = query.trim()
        if (qTrimmed.isEmpty()) return emptyList()
        return ExactModelMatcher.filterNeMinuteItems(items, qTrimmed)
    }
}
