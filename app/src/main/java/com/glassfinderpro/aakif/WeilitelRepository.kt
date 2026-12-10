package com.glassfinderpro.aakif

import android.content.Context
import android.util.Base64
import android.util.Log
import android.util.LruCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.FormBody
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.UUID

object WeilitelAuth {
    val clientId: String by lazy { UUID.randomUUID().toString().uppercase() }

    val base64TokenString: String by lazy {
        val json = "{\"ClientId\":\"$clientId\",\"FlashToken\":\"\",\"Com_Guid\":5,\"Ref_Guid\":\"\",\"AppType\":1,\"OpenId\":\"\"}"
        Base64.encodeToString(json.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    }

    val authHeaderValue: String by lazy {
        "basic $base64TokenString"
    }
}

class WeilitelRepository {
    companion object {
        private const val CATEGORIES_CACHE_FILE = "meibo_categories_cache_v1.json"
        private const val PRODUCTS_CACHE_FILE = "meibo_products_cache_v1.json"
        private val WHITESPACE_REGEX = Regex("\\s+")

        @Volatile
        private var categoryCache: List<CategoryItem>? = null

        private val productCache = object : LruCache<String, List<ProductItem>>(64) {}
    }

    private val apiUrl = "https://saasgwghmtwoapi.doking.net/api/TDMall/Public/PublicApiDefine"

    fun getCachedCategories(): List<CategoryItem>? = categoryCache

    fun getCachedProducts(categoryId: String, keyword: String): List<ProductItem>? {
        val key = "$categoryId|${keyword.trim().lowercase(Locale.ROOT)}"
        return productCache.get(key)
    }

    fun clearProductCache() {
        productCache.evictAll()
    }

    /**
     * Loads previously persisted categories from app cache dir. Call ONLY on Dispatchers.IO.
     */
    fun loadCategoriesFromDisk(context: Context): List<CategoryItem> {
        categoryCache?.takeIf { it.isNotEmpty() }?.let { return it }
        return try {
            val file = File(context.applicationContext.cacheDir, CATEGORIES_CACHE_FILE)
            if (!file.exists() || file.length() == 0L) return emptyList()
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            val list = ArrayList<CategoryItem>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "")
                val title = obj.optString("title", "")
                val parent = obj.optString("parentTitle", "").takeIf { it.isNotEmpty() }
                if (id.isNotEmpty() && title.isNotEmpty()) {
                    list.add(CategoryItem(id, title, parent))
                }
            }
            if (list.isNotEmpty()) {
                categoryCache = list
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Saves categories to disk cache for instant cold start. Call ONLY on Dispatchers.IO.
     */
    fun saveCategoriesToDisk(context: Context, categories: List<CategoryItem>) {
        if (categories.isEmpty()) return
        try {
            val arr = JSONArray()
            categories.forEach { cat ->
                arr.put(
                    JSONObject().apply {
                        put("id", cat.id)
                        put("title", cat.title)
                        if (cat.parentTitle != null) put("parentTitle", cat.parentTitle)
                    }
                )
            }
            val file = File(context.applicationContext.cacheDir, CATEGORIES_CACHE_FILE)
            file.writeText(arr.toString(), Charsets.UTF_8)
        } catch (_: Exception) {
        }
    }

    /**
     * Loads the cached product list from app cache dir for instant cold-start display.
     * Call ONLY on Dispatchers.IO.
     */
    fun loadProductsSnapshotFromDisk(context: Context): List<ProductItem> {
        return try {
            val file = File(context.applicationContext.cacheDir, PRODUCTS_CACHE_FILE)
            if (!file.exists() || file.length() == 0L) return emptyList()
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            val list = ArrayList<ProductItem>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val mobilesArr = obj.optJSONArray("mobiles")
                val mobiles = if (mobilesArr != null) {
                    ArrayList<String>(mobilesArr.length()).apply {
                        for (j in 0 until mobilesArr.length()) {
                            val m = mobilesArr.optString(j, "")
                            if (m.isNotEmpty()) add(m)
                        }
                    }
                } else {
                    emptyList()
                }
                list.add(
                    ProductItem(
                        id = obj.optString("id", ""),
                        title = obj.optString("title", ""),
                        goodsNo = obj.optString("goodsNo", ""),
                        description = obj.optString("description", ""),
                        categoryId = obj.optString("categoryId", ""),
                        categoryTitle = obj.optString("categoryTitle", ""),
                        imageUrl = obj.optString("imageUrl", ""),
                        mobiles = mobiles,
                        stock = obj.optInt("stock", 0),
                        price = obj.optDouble("price", 0.0)
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Persists a compact snapshot of recent products (up to 120 items) for instant cold start & offline fuzzy fallback.
     * Call ONLY on Dispatchers.IO.
     */
    fun saveProductsSnapshotToDisk(context: Context, products: List<ProductItem>) {
        if (products.isEmpty()) return
        try {
            val existing = loadProductsSnapshotFromDisk(context)
            val merged = LinkedHashMap<String, ProductItem>(120)
            products.forEach { merged[it.id] = it }
            existing.forEach { if (merged.size < 120 && !merged.containsKey(it.id)) merged[it.id] = it }

            val arr = JSONArray()
            merged.values.take(120).forEach { p ->
                val mobArr = JSONArray()
                p.mobiles.forEach { mobArr.put(it) }
                arr.put(
                    JSONObject().apply {
                        put("id", p.id)
                        put("title", p.title)
                        put("goodsNo", p.goodsNo)
                        put("description", p.description)
                        put("categoryId", p.categoryId)
                        put("categoryTitle", p.categoryTitle)
                        put("imageUrl", p.imageUrl)
                        put("mobiles", mobArr)
                        put("stock", p.stock)
                        put("price", p.price)
                    }
                )
            }
            val file = File(context.applicationContext.cacheDir, PRODUCTS_CACHE_FILE)
            file.writeText(arr.toString(), Charsets.UTF_8)
        } catch (_: Exception) {
        }
    }

    fun fetchCategories(forceRefresh: Boolean = false, context: Context? = null): List<CategoryItem> {
        if (!forceRefresh) {
            categoryCache?.let { if (it.isNotEmpty()) return it }
        }

        val procin = JSONObject().apply {
            put("site_id", 9159)
        }

        val requestBody = FormBody.Builder()
            .add("DbApiAddr", "define_getGoodsCategory")
            .add("Procin", procin.toString())
            .add("Procout", "{\"code\":0,\"msg\":\"\"}")
            .build()

        val request = Request.Builder()
            .url(apiUrl)
            .addHeader("User-Agent", "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/116.0.0.0 Mobile Safari/537.36")
            .addHeader("Origin", "https://weilitel.meiboesd.com")
            .addHeader("Referer", "https://weilitel.meiboesd.com/")
            .addHeader("Accept", "*/*")
            .addHeader("Authorization", WeilitelAuth.authHeaderValue)
            .post(requestBody)
            .build()

        NetworkHelper.sharedClient(context).newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Unexpected HTTP code: ${response.code}")
            }
            val responseBody = response.body?.string() ?: throw IOException("Empty response body")

            val parsedCategories = mutableListOf<CategoryItem>()
            val jsonResponse = JSONObject(responseBody)
            val objArray = jsonResponse.optJSONArray("Obj")
            if (objArray != null) {
                for (i in 0 until objArray.length()) {
                    val catObj = objArray.optJSONObject(i) ?: continue
                    val id = catObj.optString("id", "")
                    val title = catObj.optString("title", "")

                    if (id.isNotEmpty() && title.isNotEmpty()) {
                        parsedCategories.add(CategoryItem(id, title))
                    }

                    val childrenStr = catObj.optString("children", "")
                    if (childrenStr.isNotEmpty() && childrenStr != "null") {
                        try {
                            val childrenArray = JSONArray(childrenStr)
                            for (j in 0 until childrenArray.length()) {
                                val childObj = childrenArray.optJSONObject(j) ?: continue
                                val childId = childObj.optString("id", "")
                                val childTitle = childObj.optString("title", "")
                                val parentTitle = catObj.optString("title", "")
                                if (childId.isNotEmpty() && childTitle.isNotEmpty()) {
                                    parsedCategories.add(CategoryItem(childId, childTitle, parentTitle))
                                }
                            }
                        } catch (e: Exception) {
                            Log.e("Weilitel", "Error parsing children", e)
                        }
                    }
                }
            }
            if (parsedCategories.isNotEmpty()) {
                categoryCache = parsedCategories
            }
            return parsedCategories
        }
    }

    fun fetchProducts(
        categoryId: String,
        keyword: String,
        pageIndex: Int,
        context: Context? = null,
        bypassCache: Boolean = false
    ): List<ProductItem> {
        val cacheKey = "$categoryId|${keyword.trim().lowercase(Locale.ROOT)}"
        if (!bypassCache) {
            productCache.get(cacheKey)?.let { return it }
        }

        val procin = JSONObject().apply {
            put("category_id", categoryId)
            put("keyword", keyword)
            put("mobile_name", "")
            put("pageIndex", pageIndex)
            put("pageSize", 2000)
            put("site_id", 9159)
        }

        val requestBody = FormBody.Builder()
            .add("DbApiAddr", "define_getGoods")
            .add("Procin", procin.toString())
            .add("Procout", "{\"code\":0,\"msg\":\"\"}")
            .build()

        val request = Request.Builder()
            .url(apiUrl)
            .addHeader("User-Agent", "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/116.0.0.0 Mobile Safari/537.36")
            .addHeader("Origin", "https://weilitel.meiboesd.com")
            .addHeader("Referer", "https://weilitel.meiboesd.com/")
            .addHeader("Accept", "*/*")
            .addHeader("Authorization", WeilitelAuth.authHeaderValue)
            .post(requestBody)
            .build()

        NetworkHelper.sharedClient(context).newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Unexpected HTTP code: ${response.code}")
            }
            val responseBody = response.body?.string() ?: throw IOException("Empty response body")

            val parsedProducts = mutableListOf<ProductItem>()
            val jsonResponse = JSONObject(responseBody)
            val objArray = jsonResponse.optJSONArray("Obj")
            if (objArray != null) {
                for (i in 0 until objArray.length()) {
                    val prodObj = objArray.optJSONObject(i) ?: continue
                    val id = prodObj.optString("id", "")
                    val title = prodObj.optString("title", "")
                    val goodsNo = prodObj.optString("goodsNo", "")
                    val zhaiyao = prodObj.optString("zhaiyao", "")
                    val catId = prodObj.optString("category_id", "")
                    val categoryTitle = prodObj.optString("category_title", "")
                    val imgUrl = prodObj.optString("imgUrl", "")
                    val stockQuantity = prodObj.optInt("stockQuantity", 0)
                    val sellPrice = prodObj.optDouble("sellPrice", 0.0)

                    val mobileModelList = mutableListOf<String>()
                    val mobilesStr = prodObj.optString("mobiles", "")
                    if (mobilesStr.isNotEmpty() && mobilesStr != "null") {
                        try {
                            val mobilesArray = JSONArray(mobilesStr)
                            for (j in 0 until mobilesArray.length()) {
                                val mobObj = mobilesArray.optJSONObject(j) ?: continue
                                val mobileName = mobObj.optString("mobile_name", "")
                                if (mobileName.isNotEmpty()) {
                                    mobileModelList.add(mobileName)
                                }
                            }
                        } catch (e: Exception) {
                            Log.e("Weilitel", "Error parsing mobiles", e)
                        }
                    }

                    parsedProducts.add(
                        ProductItem(
                            id = id,
                            title = title,
                            goodsNo = goodsNo,
                            description = zhaiyao,
                            categoryId = catId,
                            categoryTitle = categoryTitle,
                            imageUrl = imgUrl,
                            mobiles = mobileModelList,
                            stock = stockQuantity,
                            price = sellPrice
                        )
                    )
                }
            }
            productCache.put(cacheKey, parsedProducts)
            return parsedProducts
        }
    }

    /**
     * Multi-way progressive fallback search for Meibo using SmartQueryEngine.
     */
    suspend fun searchProductsSmart(
        context: Context,
        categoryId: String,
        keyword: String,
        bypassCache: Boolean = false
    ): SearchResolutionResult<ProductItem> {
        val trimmed = keyword.trim()
        if (trimmed.isEmpty()) {
            val items = fetchProducts(categoryId, "", 1, context = context, bypassCache = bypassCache)
            return SearchResolutionResult(
                items = items,
                originalQuery = "",
                matchedQuery = "",
                fallbackReason = null,
                triedQueries = emptyList(),
                aliasSuggestions = emptyList()
            )
        }

        return SmartQueryEngine.resolveSearch(
            scopeTag = "meibo_$categoryId",
            originalQuery = trimmed,
            bypassCache = bypassCache,
            fetcher = { candidate ->
                currentCoroutineContext().ensureActive()
                val rawProducts = fetchProducts(
                    categoryId = categoryId,
                    keyword = candidate,
                    pageIndex = 1,
                    context = context,
                    bypassCache = bypassCache
                )
                filterAndRankProducts(rawProducts, candidate)
            },
            offlineFuzzyFallback = { cleanedQuery ->
                try {
                    val snapshot = loadProductsSnapshotFromDisk(context)
                    fuzzyMatchCachedProducts(snapshot, cleanedQuery)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    emptyList()
                }
            }
        )
    }

    fun filterAndRankProducts(products: List<ProductItem>, query: String): List<ProductItem> {
        val q = query.trim()
        if (q.isEmpty()) return products

        val qLower = q.lowercase(Locale.ROOT)
        val qClean = SmartQueryEngine.normalizeAlphanumeric(qLower)
        val terms = qLower.split(WHITESPACE_REGEX).filter { it.length >= 2 }

        val matching = products.filter { product ->
            val titleLower = product.title.lowercase(Locale.ROOT)
            val titleClean = SmartQueryEngine.normalizeAlphanumeric(titleLower)
            val titleMatches = titleLower.contains(qLower) || (qClean.isNotEmpty() && titleClean.contains(qClean))

            val mobileMatches = product.mobiles.any { mob ->
                val mobLower = mob.lowercase(Locale.ROOT)
                val mobClean = SmartQueryEngine.normalizeAlphanumeric(mobLower)
                mobLower.contains(qLower) || (qClean.isNotEmpty() && mobClean.contains(qClean)) ||
                        (terms.isNotEmpty() && terms.all { mobLower.contains(it) })
            }

            val termsMatch = terms.isNotEmpty() && terms.all { term ->
                titleLower.contains(term) || product.mobiles.any { it.lowercase(Locale.ROOT).contains(term) }
            }

            titleMatches || mobileMatches || termsMatch
        }

        return matching.sortedByDescending { product ->
            var score = 0
            val titleLower = product.title.lowercase(Locale.ROOT)
            val titleClean = SmartQueryEngine.normalizeAlphanumeric(titleLower)

            if (titleLower == qLower || (qClean.isNotEmpty() && titleClean == qClean)) score += 100
            else if (titleLower.contains(qLower) || (qClean.isNotEmpty() && titleClean.contains(qClean))) score += 50

            val exactMobileMatch = product.mobiles.any {
                it.lowercase(Locale.ROOT) == qLower || (qClean.isNotEmpty() && SmartQueryEngine.normalizeAlphanumeric(it) == qClean)
            }
            if (exactMobileMatch) score += 80
            else if (product.mobiles.any { it.lowercase(Locale.ROOT).contains(qLower) }) score += 40

            terms.forEach { term ->
                if (titleLower.contains(term)) score += 5
                if (product.mobiles.any { it.lowercase(Locale.ROOT).contains(term) }) score += 5
            }
            score
        }
    }

    private fun fuzzyMatchCachedProducts(snapshot: List<ProductItem>, query: String): List<ProductItem> {
        if (snapshot.isEmpty() || query.isBlank()) return emptyList()
        val exactish = filterAndRankProducts(snapshot, query)
        if (exactish.isNotEmpty()) return exactish

        val scored = snapshot.mapNotNull { product ->
            val bestMobScore = product.mobiles.maxOfOrNull { SmartQueryEngine.fuzzyScore(query, it) } ?: 0.0
            val titleScore = SmartQueryEngine.fuzzyScore(query, product.title)
            val best = maxOf(bestMobScore, titleScore)
            if (best >= 0.68) product to best else null
        }
        return scored.sortedByDescending { it.second }.map { it.first }.take(20)
    }
}
