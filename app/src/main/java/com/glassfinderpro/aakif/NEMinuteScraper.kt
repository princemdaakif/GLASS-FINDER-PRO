package com.glassfinderpro.aakif

import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

import java.util.concurrent.ConcurrentHashMap

class NEMinuteScraper {
    companion object {
        private val sharedConnectionPool = okhttp3.ConnectionPool(5, 5, TimeUnit.MINUTES)
    }

    private val cache = ConcurrentHashMap<String, List<NEMinuteItem>>()

    fun getCached(keyword: String): List<NEMinuteItem>? {
        return cache[keyword.trim().lowercase()]
    }

    private val client = NetworkHelper.createResilientClient(sharedConnectionPool, timeoutSeconds = 18)

    fun scrapeProductModels(keyword: String): List<NEMinuteItem> {
        val cacheKey = keyword.trim().lowercase()
        if (cache.containsKey(cacheKey)) {
            Log.d("NEMinuteScraper", "Returning cached result for: $cacheKey")
            return cache[cacheKey]!!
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
                    try { Thread.sleep(350L * attempt) } catch (_: Exception) {}
                }
            }
        }
        throw lastException ?: IOException("Failed to connect to NE-Minute server")
    }

    private fun executeScrape(request: Request, cacheKey: String): List<NEMinuteItem> {
        client.newCall(request).execute().use { response ->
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
                // Image URL
                val leftDiv = block.selectFirst("div.Jieguo_list_left")
                val img = leftDiv?.selectFirst("img")
                var imageUrl = img?.attr("src") ?: ""
                if (imageUrl.isNotEmpty() && !imageUrl.startsWith("http")) {
                    imageUrl = "https://www.princeshop.cn" + if (imageUrl.startsWith("/")) imageUrl else "/$imageUrl"
                }

                // Title
                val rightTopDiv = block.selectFirst("div.Jieguo_list_right_top")
                val h2 = rightTopDiv?.selectFirst("h2")
                val title = h2?.text()?.trim() ?: ""

                // Type/subtitle
                val p = rightTopDiv?.selectFirst("p")
                val type = p?.text()?.trim() ?: ""

                // Compatible devices from nested ul/li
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
            cache[cacheKey] = results
            return results
        }
    }
}
