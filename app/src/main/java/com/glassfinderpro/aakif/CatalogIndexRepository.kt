package com.glassfinderpro.aakif

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

private const val CATALOG_INDEX_TAG = "CatalogIndexRepo"
private const val MODEL_PROVENANCE_LOG_TAG = "GlassFinderMatch"

internal data class ModelSourceProvenance(
    val server: String,
    val glassCode: String
) {
    override fun toString(): String = "$server:$glassCode"
}

internal data class MatchedModelProvenance(
    val modelName: String,
    val key: ExactModelMatcher.ModelKey,
    val sources: List<ModelSourceProvenance>
)

internal data class IndexedMeiboMold(
    val product: ProductItem,
    val glassCode: String,
    val entries: List<ExactModelMatcher.ParsedModel>
)

internal data class IndexedNeMinuteMold(
    val itemIndex: Int,
    val item: NEMinuteItem,
    val group: DeviceGroup,
    val glassCode: String,
    val entries: List<ExactModelMatcher.ParsedModel>
)

internal data class CatalogSearchOutcome(
    val query: String,
    val matchedModels: List<String>,
    val meiboProducts: List<ProductItem>,
    val neMinuteItems: List<NEMinuteItem>,
    val fromMeiboCount: Int,
    val fromNeMinuteCount: Int,
    val latencyMs: Long,
    val hasCatalogData: Boolean,
    val matchedModelProvenance: List<MatchedModelProvenance> = emptyList(),
    val matchedGroupLogs: List<String> = emptyList()
)

private fun safeLogProvenance(message: String) {
    try {
        Log.i(MODEL_PROVENANCE_LOG_TAG, message)
    } catch (_: Throwable) {
        // Plain JVM unit test environment where android.util.Log is unmocked
    }
}

/**
 * Immutable pre-normalized index of BOTH full catalogs (Meibo + NE-Minute) backed
 * strictly by [ExactModelMatcher] and [CatalogCorrections]. Built ONCE off the main thread
 * on [Dispatchers.Default] so every search resolves via exact key equality in O(1) with
 * zero partial/fuzzy matching.
 */
internal class CatalogSearchIndex private constructor(
    val meiboProducts: List<ProductItem>,
    val neMinuteItems: List<NEMinuteItem>,
    val allCleanLabels: Set<String>,
    val dualNetworkModels: Set<String>,
    private val meiboByModelKey: Map<String, List<IndexedMeiboMold>>,
    private val neMinuteByModelKey: Map<String, List<IndexedNeMinuteMold>>
) {
    val isEmpty: Boolean
        get() = meiboProducts.isEmpty() && neMinuteItems.isEmpty()

    fun filterMeiboByCategory(categoryId: String): List<ProductItem> {
        if (categoryId.isBlank()) return meiboProducts
        return meiboProducts.filter { it.categoryId == categoryId }
    }

    /**
     * Exact-only catalog search using [ExactModelMatcher] + [CatalogCorrections].
     * A glass group is returned ONLY if it is not blocked for the query AND at least one of its
     * parsed keys is an exact match for the searched model key (respecting 4G vs 5G separation
     * whenever both versions exist). Logs the exact raw catalog text that matched each group.
     */
    fun search(rawQuery: String, meiboCategoryId: String = ""): CatalogSearchOutcome {
        val startNs = System.nanoTime()
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) {
            val catItems = if (meiboCategoryId.isNotEmpty()) {
                filterMeiboByCategory(meiboCategoryId)
            } else {
                emptyList()
            }
            return CatalogSearchOutcome(
                query = "",
                matchedModels = emptyList(),
                meiboProducts = catItems,
                neMinuteItems = emptyList(),
                fromMeiboCount = catItems.size,
                fromNeMinuteCount = 0,
                latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L),
                hasCatalogData = !isEmpty
            )
        }

        val queryKey = ExactModelMatcher.parseKey(trimmed)
        if (!queryKey.isValid) {
            return CatalogSearchOutcome(
                query = trimmed,
                matchedModels = emptyList(),
                meiboProducts = emptyList(),
                neMinuteItems = emptyList(),
                fromMeiboCount = 0,
                fromNeMinuteCount = 0,
                latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L),
                hasCatalogData = !isEmpty
            )
        }

        val isDual = queryKey.model in dualNetworkModels || CatalogCorrections.isDualNetworkModel(queryKey)
        val groupLogs = ArrayList<String>()

        val matchedMeiboMolds = ArrayList<IndexedMeiboMold>()
        for (mold in meiboByModelKey[queryKey.model].orEmpty()) {
            val matchingEntries = mold.entries.filter {
                ExactModelMatcher.isExactMatch(it.key, queryKey, modelHasBoth4GAnd5G = isDual)
            }
            if (matchingEntries.isEmpty()) continue
            val rawMatchedText = matchingEntries.joinToString(", ") { "\"${it.rawText}\"" }
            if (CatalogCorrections.isGroupBlockedForQuery(queryKey, mold.glassCode)) {
                val blockedLog = "[query=$trimmed] BLOCKED Meibo:${mold.glassCode} " +
                    "(${ExactModelMatcher.formatMeiboGlassType(mold.product)}) by catalog_corrections.json " +
                    "| raw matched: $rawMatchedText"
                groupLogs.add(blockedLog)
                safeLogProvenance(blockedLog)
                continue
            }
            matchedMeiboMolds.add(mold)
            val matchLog = "[query=$trimmed] MATCHED Meibo:${mold.glassCode} " +
                "(${ExactModelMatcher.formatMeiboGlassType(mold.product)}) <- raw: $rawMatchedText"
            groupLogs.add(matchLog)
            safeLogProvenance(matchLog)
        }

        val matchedNeMinuteMolds = ArrayList<IndexedNeMinuteMold>()
        for (mold in neMinuteByModelKey[queryKey.model].orEmpty()) {
            val matchingEntries = mold.entries.filter {
                ExactModelMatcher.isExactMatch(it.key, queryKey, modelHasBoth4GAnd5G = isDual)
            }
            if (matchingEntries.isEmpty()) continue
            val rawMatchedText = matchingEntries.joinToString(", ") { "\"${it.rawText}\"" }
            if (CatalogCorrections.isGroupBlockedForQuery(queryKey, mold.glassCode)) {
                val blockedLog = "[query=$trimmed] BLOCKED NE-Minute:${mold.glassCode} " +
                    "(${ExactModelMatcher.formatNeMinuteDisplayTitle(mold.item)}) by catalog_corrections.json " +
                    "| raw matched: $rawMatchedText"
                groupLogs.add(blockedLog)
                safeLogProvenance(blockedLog)
                continue
            }
            matchedNeMinuteMolds.add(mold)
            val matchLog = "[query=$trimmed] MATCHED NE-Minute:${mold.glassCode} " +
                "(${ExactModelMatcher.formatNeMinuteDisplayTitle(mold.item)}) <- raw: $rawMatchedText"
            groupLogs.add(matchLog)
            safeLogProvenance(matchLog)
        }

        val mergedProvenance = mergeAndDeduplicateModelsWithProvenance(
            queryKey = queryKey,
            meiboMolds = matchedMeiboMolds,
            neMinuteMolds = matchedNeMinuteMolds,
            dualNetworkModels = dualNetworkModels,
            queryIsDual = isDual
        )
        val mergedModels = mergedProvenance.map { it.modelName }

        // Log summary + every compatible model with its exact server(s) and glass code(s)
        safeLogProvenance(
            "[query=$trimmed] matched_models=${mergedProvenance.size} | " +
                "Meibo=${matchedMeiboMolds.map { it.glassCode }} | " +
                "NE-Minute=${matchedNeMinuteMolds.map { it.glassCode }}"
        )
        for (entry in mergedProvenance) {
            safeLogProvenance(
                "[query=$trimmed] model=\"${entry.modelName}\" <- ${entry.sources.joinToString(", ")}"
            )
        }

        val meiboTabProducts = matchedMeiboMolds
            .filter { meiboCategoryId.isBlank() || it.product.categoryId == meiboCategoryId }
            .map { mold ->
                val visibleModels = mold.entries
                    .filterNot { ExactModelMatcher.isSiblingVariantOfQuery(it.key, queryKey, modelHasBoth4GAnd5G = isDual) }
                    .map { it.displayName }
                    .distinct()
                mold.product.copy(mobiles = visibleModels)
            }

        val neMinuteTabItems = buildMatchedNeMinuteItems(matchedNeMinuteMolds, queryKey, isDual)
        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)

        return CatalogSearchOutcome(
            query = trimmed,
            matchedModels = mergedModels,
            meiboProducts = meiboTabProducts,
            neMinuteItems = neMinuteTabItems,
            fromMeiboCount = matchedMeiboMolds.size,
            fromNeMinuteCount = matchedNeMinuteMolds.size,
            latencyMs = elapsedMs,
            hasCatalogData = !isEmpty,
            matchedModelProvenance = mergedProvenance,
            matchedGroupLogs = groupLogs
        )
    }

    private fun buildMatchedNeMinuteItems(
        molds: List<IndexedNeMinuteMold>,
        queryKey: ExactModelMatcher.ModelKey,
        queryIsDual: Boolean
    ): List<NEMinuteItem> {
        if (molds.isEmpty()) return emptyList()
        val groupedByItem = LinkedHashMap<Int, Pair<NEMinuteItem, MutableList<DeviceGroup>>>()
        val seenRawGroups = HashMap<Int, MutableList<DeviceGroup>>()
        for (mold in molds) {
            val pair = groupedByItem.getOrPut(mold.itemIndex) {
                mold.item to ArrayList()
            }
            val rawSeen = seenRawGroups.getOrPut(mold.itemIndex) { ArrayList() }
            if (rawSeen.none { it === mold.group }) {
                rawSeen.add(mold.group)
                val visibleModels = mold.entries
                    .filterNot { ExactModelMatcher.isSiblingVariantOfQuery(it.key, queryKey, modelHasBoth4GAnd5G = queryIsDual) }
                    .map { it.displayName }
                    .distinct()
                pair.second.add(mold.group.copy(devices = visibleModels))
            }
        }
        return groupedByItem.values.map { (item, matchedGroups) ->
            item.copy(
                deviceGroups = matchedGroups,
                compatibleDevices = matchedGroups.flatMap { it.devices }.distinct()
            )
        }
    }

    companion object {
        val EMPTY = CatalogSearchIndex(
            meiboProducts = emptyList(),
            neMinuteItems = emptyList(),
            allCleanLabels = emptySet(),
            dualNetworkModels = emptySet(),
            meiboByModelKey = emptyMap(),
            neMinuteByModelKey = emptyMap()
        )

        /**
         * Builds the normalized exact-key search index ONCE off the main thread.
         */
        fun build(
            meiboProducts: List<ProductItem>,
            neMinuteItems: List<NEMinuteItem>
        ): CatalogSearchIndex {
            val mByModel = HashMap<String, MutableList<IndexedMeiboMold>>(2048)
            val nByModel = HashMap<String, MutableList<IndexedNeMinuteMold>>(4096)
            val allLabels = LinkedHashSet<String>(4096)
            val allKeys = ArrayList<ExactModelMatcher.ModelKey>(8192)

            for (product in meiboProducts) {
                val entries = ExactModelMatcher.extractMeiboGroupModels(product)
                if (entries.isEmpty()) continue
                val mold = IndexedMeiboMold(
                    product = product,
                    glassCode = ExactModelMatcher.extractMeiboGlassCode(product),
                    entries = entries
                )
                val addedModels = HashSet<String>()
                for (entry in entries) {
                    if (entry.displayName.isNotEmpty()) {
                        allLabels.add(entry.displayName)
                    }
                    if (entry.key.isValid) {
                        allKeys.add(entry.key)
                        if (addedModels.add(entry.key.model)) {
                            mByModel.getOrPut(entry.key.model) { ArrayList(2) }.add(mold)
                        }
                    }
                }
            }

            neMinuteItems.forEachIndexed { itemIndex, item ->
                val groups = if (item.deviceGroups.isNotEmpty()) {
                    item.deviceGroups
                } else if (item.compatibleDevices.isNotEmpty()) {
                    listOf(DeviceGroup(groupName = "General", devices = item.compatibleDevices))
                } else {
                    emptyList()
                }
                for (group in groups) {
                    val entries = ExactModelMatcher.extractNeMinuteGroupModels(group)
                    if (entries.isEmpty()) continue
                    val mold = IndexedNeMinuteMold(
                        itemIndex = itemIndex,
                        item = item,
                        group = group,
                        glassCode = ExactModelMatcher.extractNeMinuteGlassCode(group),
                        entries = entries
                    )
                    val addedModels = HashSet<String>()
                    for (entry in entries) {
                        if (entry.displayName.isNotEmpty()) {
                            allLabels.add(entry.displayName)
                        }
                        if (entry.key.isValid) {
                            allKeys.add(entry.key)
                            if (addedModels.add(entry.key.model)) {
                                nByModel.getOrPut(entry.key.model) { ArrayList(2) }.add(mold)
                            }
                        }
                    }
                }
            }

            val dualModels = ExactModelMatcher.detectDualNetworkModels(allKeys.asSequence())

            return CatalogSearchIndex(
                meiboProducts = meiboProducts,
                neMinuteItems = neMinuteItems,
                allCleanLabels = allLabels,
                dualNetworkModels = dualModels,
                meiboByModelKey = mByModel,
                neMinuteByModelKey = nByModel
            )
        }

        internal fun networkBucketFor(
            key: ExactModelMatcher.ModelKey,
            dualNetworkModels: Set<String>
        ): String {
            val isDual = key.model in dualNetworkModels || CatalogCorrections.isDualNetworkModel(key)
            if (!isDual) return "ANY"
            val defaultNet = CatalogCorrections.defaultNetworkFor(key) ?: ExactModelMatcher.NetworkGen.G5
            return when (key.network) {
                ExactModelMatcher.NetworkGen.G4 -> "4G"
                ExactModelMatcher.NetworkGen.G5 -> "5G"
                ExactModelMatcher.NetworkGen.BOTH_4G_5G -> "5G"
                ExactModelMatcher.NetworkGen.UNSPECIFIED ->
                    if (defaultNet == ExactModelMatcher.NetworkGen.G4) "4G" else "5G"
            }
        }

        /**
         * Merges compatible models strictly from matched Meibo + NE-Minute glass groups,
         * deduplicates by exact [ExactModelMatcher.ModelKey] (preserving 4G vs 5G distinction
         * when both versions exist), and preserves every `(server, glassCode)` provenance record.
         */
        internal fun mergeAndDeduplicateModelsWithProvenance(
            queryKey: ExactModelMatcher.ModelKey,
            meiboMolds: List<IndexedMeiboMold>,
            neMinuteMolds: List<IndexedNeMinuteMold>,
            dualNetworkModels: Set<String> = emptySet(),
            queryIsDual: Boolean = queryKey.model in dualNetworkModels || CatalogCorrections.isDualNetworkModel(queryKey)
        ): List<MatchedModelProvenance> {
            if (meiboMolds.isEmpty() && neMinuteMolds.isEmpty()) return emptyList()

            data class CandidateSlot(
                val label: String,
                val key: ExactModelMatcher.ModelKey,
                val sourcesMask: Int,
                val count: Int,
                val order: Int,
                val provenance: LinkedHashSet<ModelSourceProvenance>
            )

            var seq = 0
            val byModelBucket = LinkedHashMap<Pair<String, String>, MutableMap<String?, CandidateSlot>>()

            fun record(
                entry: ExactModelMatcher.ParsedModel,
                sourceBit: Int,
                origin: ModelSourceProvenance
            ) {
                val key = entry.key
                if (!key.isValid) return
                if (ExactModelMatcher.isSiblingVariantOfQuery(key, queryKey, modelHasBoth4GAnd5G = queryIsDual)) return
                val bucket = key.model to networkBucketFor(key, dualNetworkModels)
                val brandMap = byModelBucket.getOrPut(bucket) { LinkedHashMap() }
                val existing = brandMap[key.brand]
                if (existing == null) {
                    val origins = LinkedHashSet<ModelSourceProvenance>()
                    origins.add(origin)
                    brandMap[key.brand] = CandidateSlot(
                        label = entry.displayName,
                        key = key,
                        sourcesMask = sourceBit,
                        count = 1,
                        order = seq++,
                        provenance = origins
                    )
                } else {
                    val origins = LinkedHashSet(existing.provenance)
                    origins.add(origin)
                    brandMap[key.brand] = existing.copy(
                        label = choosePreferredLabel(existing.label, entry.displayName),
                        sourcesMask = existing.sourcesMask or sourceBit,
                        count = existing.count + 1,
                        provenance = origins
                    )
                }
            }

            for (mold in meiboMolds) {
                val origin = ModelSourceProvenance(server = "Meibo", glassCode = mold.glassCode)
                for (entry in mold.entries) {
                    record(entry, sourceBit = 1, origin = origin)
                }
            }
            for (mold in neMinuteMolds) {
                val origin = ModelSourceProvenance(server = "NE-Minute", glassCode = mold.glassCode)
                for (entry in mold.entries) {
                    record(entry, sourceBit = 2, origin = origin)
                }
            }

            val mergedSlots = ArrayList<CandidateSlot>(byModelBucket.size)
            for (brandMap in byModelBucket.values) {
                val unbranded = brandMap[null]
                val brandedEntries = brandMap.entries.filter { it.key != null }
                if (unbranded != null && brandedEntries.size == 1) {
                    val onlyBranded = brandedEntries.first().value
                    val combinedProvenance = LinkedHashSet(onlyBranded.provenance).apply {
                        addAll(unbranded.provenance)
                    }
                    mergedSlots.add(
                        onlyBranded.copy(
                            sourcesMask = onlyBranded.sourcesMask or unbranded.sourcesMask,
                            count = onlyBranded.count + unbranded.count,
                            order = minOf(onlyBranded.order, unbranded.order),
                            provenance = combinedProvenance
                        )
                    )
                } else if (unbranded != null && brandedEntries.size > 1 && queryKey.brand != null) {
                    val targetSlot = brandMap[queryKey.brand]
                    if (targetSlot != null) {
                        for ((bKey, slot) in brandMap) {
                            if (bKey == null) continue
                            if (bKey == queryKey.brand) {
                                val combinedProvenance = LinkedHashSet(slot.provenance).apply {
                                    addAll(unbranded.provenance)
                                }
                                mergedSlots.add(
                                    slot.copy(
                                        sourcesMask = slot.sourcesMask or unbranded.sourcesMask,
                                        count = slot.count + unbranded.count,
                                        provenance = combinedProvenance
                                    )
                                )
                            } else {
                                mergedSlots.add(slot)
                            }
                        }
                    } else {
                        mergedSlots.addAll(brandMap.values)
                    }
                } else {
                    mergedSlots.addAll(brandMap.values)
                }
            }

            return mergedSlots
                .filterNot { ExactModelMatcher.isSiblingVariantOfQuery(it.key, queryKey, modelHasBoth4GAnd5G = queryIsDual) }
                .sortedWith(
                    compareByDescending<CandidateSlot> {
                        if (ExactModelMatcher.isExactMatch(it.key, queryKey, modelHasBoth4GAnd5G = queryIsDual)) 1 else 0
                    }
                        .thenByDescending { if (it.sourcesMask == 3) 1 else 0 }
                        .thenByDescending { it.count }
                        .thenBy { it.order }
                )
                .map { slot ->
                    MatchedModelProvenance(
                        modelName = slot.label,
                        key = slot.key,
                        sources = slot.provenance.toList()
                    )
                }
        }

        private fun choosePreferredLabel(existing: String, candidate: String): String {
            val exHasBrand = ExactModelMatcher.parseKey(existing).brand != null
            val candHasBrand = ExactModelMatcher.parseKey(candidate).brand != null
            if (candHasBrand && !exHasBrand) return candidate
            if (exHasBrand && !candHasBrand) return existing
            return if (candidate.length in 3 until existing.length) candidate else existing
        }
    }
}

/**
 * Persists BOTH full API catalogs (Meibo + NE-Minute) permanently in `filesDir`,
 * refreshes both in the background in parallel, and builds [CatalogSearchIndex] once
 * on [Dispatchers.Default] for instantaneous 0-network local searches.
 */
class CatalogIndexRepository private constructor(context: Context) {

    private val appContext = context.applicationContext

    init {
        CatalogCorrections.init(appContext)
    }

    private val meiboRepository by lazy { WeilitelRepository() }
    private val neMinuteScraper by lazy { NEMinuteScraper(appContext) }

    private val meiboFile: File by lazy { File(appContext.filesDir, "meibo_full_catalog_v1.json") }
    private val neMinuteFile: File by lazy { File(appContext.filesDir, "neminute_full_catalog_v1.json") }
    private val categoriesFile: File by lazy { File(appContext.filesDir, "meibo_categories_full_v1.json") }

    @Volatile
    private var currentIndex: CatalogSearchIndex = CatalogSearchIndex.EMPTY

    private val loadMutex = Mutex()
    private val refreshMutex = Mutex()

    @Volatile
    private var lastRefreshCompletedMs: Long = 0L

    private val _indexVersion = MutableStateFlow(0L)
    val indexVersion: StateFlow<Long> = _indexVersion.asStateFlow()

    private val _meiboCategories = MutableStateFlow<List<CategoryItem>>(emptyList())
    val meiboCategories: StateFlow<List<CategoryItem>> = _meiboCategories.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    internal fun getCurrentIndex(): CatalogSearchIndex = currentIndex

    /**
     * Loads saved local catalogs from `filesDir` and builds [CatalogSearchIndex] ONCE
     * off the main thread ([Dispatchers.Default]). Safe to call repeatedly.
     */
    internal suspend fun ensureLocalIndexLoaded(): CatalogSearchIndex {
        if (!currentIndex.isEmpty) return currentIndex
        return loadMutex.withLock {
            if (!currentIndex.isEmpty) return@withLock currentIndex

            val (meiboList, neMinuteList, catsList) = withContext(Dispatchers.IO) {
                val cats = loadCategoriesFromFile().ifEmpty {
                    meiboRepository.loadCategoriesFromDisk(appContext)
                }
                val meibo = loadMeiboCatalogFromFile().ifEmpty {
                    meiboRepository.loadProductsSnapshotFromDisk(appContext)
                }
                val neMinute = loadNeMinuteCatalogFromFile()
                Triple(meibo, neMinute, cats)
            }

            if (catsList.isNotEmpty() && _meiboCategories.value.isEmpty()) {
                _meiboCategories.value = catsList
            }

            if (meiboList.isNotEmpty() || neMinuteList.isNotEmpty()) {
                val built = withContext(Dispatchers.Default) {
                    CatalogSearchIndex.build(meiboList, neMinuteList)
                }
                currentIndex = built
                _indexVersion.value += 1L
                Log.i(
                    CATALOG_INDEX_TAG,
                    "Loaded local catalog index | meibo=${meiboList.size} neMinute=${neMinuteList.size}"
                )
            }
            currentIndex
        }
    }

    /**
     * Searches the on-device index instantly if already cached locally; if neither catalog
     * has ever been saved yet, waits for an initial parallel catalog fetch first.
     */
    internal suspend fun searchLocalInstantOrFetch(
        query: String,
        meiboCategoryId: String = "",
        forceRefresh: Boolean = false
    ): CatalogSearchOutcome {
        val index = ensureLocalIndexLoaded()
        if (forceRefresh || index.isEmpty) {
            val refreshed = refreshBothCatalogsInParallel(force = true)
            if (!refreshed.isEmpty) {
                return withContext(Dispatchers.Default) {
                    refreshed.search(rawQuery = query, meiboCategoryId = meiboCategoryId)
                }
            }
        }
        return withContext(Dispatchers.Default) {
            currentIndex.search(rawQuery = query, meiboCategoryId = meiboCategoryId)
        }
    }

    /**
     * Fetches BOTH full catalogs (Meibo + NE-Minute) strictly in parallel on [Dispatchers.IO],
     * persists them permanently in `filesDir`, and rebuilds [CatalogSearchIndex] ONCE on
     * [Dispatchers.Default].
     */
    internal suspend fun refreshBothCatalogsInParallel(force: Boolean = false): CatalogSearchIndex {
        return refreshMutex.withLock {
            val now = System.currentTimeMillis()
            if (!force && !currentIndex.isEmpty && (now - lastRefreshCompletedMs) < 120_000L) {
                return@withLock currentIndex
            }

            _isRefreshing.value = true
            try {
                // Ensure existing disk copy is loaded first if needed as fallback
                val existingSnapshot = ensureLocalIndexLoaded()

                val fetchResult = withContext(Dispatchers.IO) {
                    coroutineScope {
                        val meiboDeferred: Deferred<List<ProductItem>?> = async {
                            try {
                                fetchFullMeiboCatalog()
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (t: Throwable) {
                                Log.w(CATALOG_INDEX_TAG, "Parallel Meibo full fetch failed: ${t.message}")
                                null
                            }
                        }
                        val neMinuteDeferred: Deferred<List<NEMinuteItem>?> = async {
                            try {
                                fetchFullNeMinuteCatalog()
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (t: Throwable) {
                                Log.w(CATALOG_INDEX_TAG, "Parallel NE-Minute full fetch failed: ${t.message}")
                                null
                            }
                        }
                        val catsDeferred: Deferred<List<CategoryItem>?> = async {
                            try {
                                meiboRepository.fetchCategories(forceRefresh = true, context = appContext)
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (t: Throwable) {
                                Log.w(CATALOG_INDEX_TAG, "Category refresh failed: ${t.message}")
                                null
                            }
                        }

                        val freshMeibo = meiboDeferred.await()
                        val freshNeMinute = neMinuteDeferred.await()
                        val freshCats = catsDeferred.await()

                        if (!freshMeibo.isNullOrEmpty()) {
                            saveMeiboCatalogToFile(freshMeibo)
                        }
                        if (!freshNeMinute.isNullOrEmpty()) {
                            saveNeMinuteCatalogToFile(freshNeMinute)
                        }
                        if (!freshCats.isNullOrEmpty()) {
                            saveCategoriesToFile(freshCats)
                            meiboRepository.saveCategoriesToDisk(appContext, freshCats)
                        }

                        Triple(freshMeibo, freshNeMinute, freshCats)
                    }
                }

                val (freshMeibo, freshNeMinute, freshCats) = fetchResult
                if (!freshCats.isNullOrEmpty()) {
                    _meiboCategories.value = freshCats
                }

                val nextMeibo = freshMeibo?.takeIf { it.isNotEmpty() } ?: existingSnapshot.meiboProducts
                val nextNeMinute = freshNeMinute?.takeIf { it.isNotEmpty() } ?: existingSnapshot.neMinuteItems

                if (freshMeibo != null || freshNeMinute != null) {
                    val rebuilt = withContext(Dispatchers.Default) {
                        CatalogSearchIndex.build(nextMeibo, nextNeMinute)
                    }
                    currentIndex = rebuilt
                    lastRefreshCompletedMs = System.currentTimeMillis()
                    _indexVersion.value += 1L
                    Log.i(
                        CATALOG_INDEX_TAG,
                        "Parallel catalog refresh complete | meibo=${nextMeibo.size} neMinute=${nextNeMinute.size}"
                    )
                }
                currentIndex
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    private fun fetchFullMeiboCatalog(): List<ProductItem> {
        val all = ArrayList<ProductItem>(1024)
        val seenIds = HashSet<String>(1024)
        var pageIndex = 1
        while (pageIndex <= 10) {
            val page = meiboRepository.fetchProducts(
                categoryId = "",
                keyword = "",
                pageIndex = pageIndex,
                context = appContext,
                bypassCache = true
            )
            if (page.isEmpty()) break
            for (item in page) {
                if (seenIds.add(item.id)) {
                    all.add(item)
                }
            }
            if (page.size < 2000) break
            pageIndex++
        }
        return all
    }

    private fun fetchFullNeMinuteCatalog(): List<NEMinuteItem> {
        return neMinuteScraper.scrapeProductModels(keyword = "", bypassCache = true)
    }

    private fun saveMeiboCatalogToFile(products: List<ProductItem>) {
        if (products.isEmpty()) return
        try {
            val arr = JSONArray()
            for (p in products) {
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
            writeAtomicText(meiboFile, arr.toString())
        } catch (t: Throwable) {
            Log.w(CATALOG_INDEX_TAG, "Failed saving Meibo catalog: ${t.message}")
        }
    }

    private fun loadMeiboCatalogFromFile(): List<ProductItem> {
        return try {
            if (!meiboFile.exists() || meiboFile.length() == 0L) return emptyList()
            val arr = JSONArray(meiboFile.readText(Charsets.UTF_8))
            val out = ArrayList<ProductItem>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val mobsArr = obj.optJSONArray("mobiles")
                val mobs = if (mobsArr != null) {
                    ArrayList<String>(mobsArr.length()).apply {
                        for (j in 0 until mobsArr.length()) {
                            val s = mobsArr.optString(j, "")
                            if (s.isNotEmpty()) add(s)
                        }
                    }
                } else {
                    emptyList()
                }
                out.add(
                    ProductItem(
                        id = obj.optString("id", ""),
                        title = obj.optString("title", ""),
                        goodsNo = obj.optString("goodsNo", ""),
                        description = obj.optString("description", ""),
                        categoryId = obj.optString("categoryId", ""),
                        categoryTitle = obj.optString("categoryTitle", ""),
                        imageUrl = obj.optString("imageUrl", ""),
                        mobiles = mobs,
                        stock = obj.optInt("stock", 0),
                        price = obj.optDouble("price", 0.0)
                    )
                )
            }
            out
        } catch (t: Throwable) {
            Log.w(CATALOG_INDEX_TAG, "Failed loading Meibo catalog: ${t.message}")
            emptyList()
        }
    }

    private fun saveNeMinuteCatalogToFile(items: List<NEMinuteItem>) {
        if (items.isEmpty()) return
        try {
            val arr = JSONArray()
            for (item in items) {
                val devArr = JSONArray()
                item.compatibleDevices.forEach { devArr.put(it) }
                val groupArr = JSONArray()
                for (g in item.deviceGroups) {
                    val gDevs = JSONArray()
                    g.devices.forEach { gDevs.put(it) }
                    groupArr.put(
                        JSONObject().apply {
                            put("groupName", g.groupName)
                            put("devices", gDevs)
                        }
                    )
                }
                arr.put(
                    JSONObject().apply {
                        put("title", item.title)
                        put("type", item.type)
                        put("imageUrl", item.imageUrl)
                        put("compatibleDevices", devArr)
                        put("deviceGroups", groupArr)
                    }
                )
            }
            writeAtomicText(neMinuteFile, arr.toString())
        } catch (t: Throwable) {
            Log.w(CATALOG_INDEX_TAG, "Failed saving NE-Minute catalog: ${t.message}")
        }
    }

    private fun loadNeMinuteCatalogFromFile(): List<NEMinuteItem> {
        return try {
            if (!neMinuteFile.exists() || neMinuteFile.length() == 0L) return emptyList()
            val arr = JSONArray(neMinuteFile.readText(Charsets.UTF_8))
            val out = ArrayList<NEMinuteItem>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val devsArr = obj.optJSONArray("compatibleDevices")
                val devs = if (devsArr != null) {
                    ArrayList<String>(devsArr.length()).apply {
                        for (j in 0 until devsArr.length()) {
                            val d = devsArr.optString(j, "")
                            if (d.isNotEmpty()) add(d)
                        }
                    }
                } else {
                    emptyList()
                }

                val groupsArr = obj.optJSONArray("deviceGroups")
                val groups = if (groupsArr != null) {
                    ArrayList<DeviceGroup>(groupsArr.length()).apply {
                        for (j in 0 until groupsArr.length()) {
                            val gObj = groupsArr.optJSONObject(j) ?: continue
                            val gDevsArr = gObj.optJSONArray("devices")
                            val gDevs = if (gDevsArr != null) {
                                ArrayList<String>(gDevsArr.length()).apply {
                                    for (k in 0 until gDevsArr.length()) {
                                        val gd = gDevsArr.optString(k, "")
                                        if (gd.isNotEmpty()) add(gd)
                                    }
                                }
                            } else {
                                emptyList()
                            }
                            add(
                                DeviceGroup(
                                    groupName = gObj.optString("groupName", "General"),
                                    devices = gDevs
                                )
                            )
                        }
                    }
                } else {
                    emptyList()
                }

                out.add(
                    NEMinuteItem(
                        title = obj.optString("title", ""),
                        type = obj.optString("type", ""),
                        imageUrl = obj.optString("imageUrl", ""),
                        compatibleDevices = devs,
                        deviceGroups = groups
                    )
                )
            }
            out
        } catch (t: Throwable) {
            Log.w(CATALOG_INDEX_TAG, "Failed loading NE-Minute catalog: ${t.message}")
            emptyList()
        }
    }

    private fun saveCategoriesToFile(categories: List<CategoryItem>) {
        if (categories.isEmpty()) return
        try {
            val arr = JSONArray()
            for (c in categories) {
                arr.put(
                    JSONObject().apply {
                        put("id", c.id)
                        put("title", c.title)
                        if (c.parentTitle != null) put("parentTitle", c.parentTitle)
                    }
                )
            }
            writeAtomicText(categoriesFile, arr.toString())
        } catch (_: Throwable) {
        }
    }

    private fun loadCategoriesFromFile(): List<CategoryItem> {
        return try {
            if (!categoriesFile.exists() || categoriesFile.length() == 0L) return emptyList()
            val arr = JSONArray(categoriesFile.readText(Charsets.UTF_8))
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
            list
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun writeAtomicText(target: File, content: String) {
        val temp = File(target.parentFile, "${target.name}.tmp")
        temp.writeText(content, Charsets.UTF_8)
        if (target.exists()) target.delete()
        if (!temp.renameTo(target)) {
            target.writeText(content, Charsets.UTF_8)
            temp.delete()
        }
    }

    companion object {
        @Volatile
        private var instance: CatalogIndexRepository? = null

        fun getInstance(context: Context): CatalogIndexRepository {
            return instance ?: synchronized(this) {
                instance ?: CatalogIndexRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
