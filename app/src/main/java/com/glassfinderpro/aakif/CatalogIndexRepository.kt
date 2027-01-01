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
    fun search(
        rawQuery: String,
        meiboCategoryId: String = "",
        requireExplicitNetworkMatch: Boolean = false
    ): CatalogSearchOutcome {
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

        val isDual = queryKey.compactModel in dualNetworkModels || CatalogCorrections.isDualNetworkModel(queryKey)
        val groupLogs = ArrayList<String>()

        val matchedMeiboMolds = ArrayList<IndexedMeiboMold>()
        for (mold in meiboByModelKey[queryKey.compactModel].orEmpty()) {
            val matchingEntries = mold.entries.filter {
                ExactModelMatcher.isExactMatch(
                    candidate = it.key,
                    query = queryKey,
                    modelHasBoth4GAnd5G = isDual,
                    requireExplicitNetworkMatch = requireExplicitNetworkMatch
                )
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
        for (mold in neMinuteByModelKey[queryKey.compactModel].orEmpty()) {
            val matchingEntries = mold.entries.filter {
                ExactModelMatcher.isExactMatch(
                    candidate = it.key,
                    query = queryKey,
                    modelHasBoth4GAnd5G = isDual,
                    requireExplicitNetworkMatch = requireExplicitNetworkMatch
                )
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
            // Single shared blocklist applied strictly BEFORE indexing, matching, merging,
            // counting, suggestions, voice catalog snapshots, Copy, WhatsApp, and Share.
            val allowedMeibo = BlockedGlassTypeFilter.filterAllowedMeiboProducts(meiboProducts)
            val allowedNeMinute = BlockedGlassTypeFilter.filterAllowedNeMinuteItems(neMinuteItems)

            val mByModel = HashMap<String, MutableList<IndexedMeiboMold>>(2048)
            val nByModel = HashMap<String, MutableList<IndexedNeMinuteMold>>(4096)
            val allLabels = LinkedHashSet<String>(4096)
            val allKeys = ArrayList<ExactModelMatcher.ModelKey>(8192)

            for (product in allowedMeibo) {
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
                        if (addedModels.add(entry.key.compactModel)) {
                            mByModel.getOrPut(entry.key.compactModel) { ArrayList(2) }.add(mold)
                        }
                    }
                }
            }

            allowedNeMinute.forEachIndexed { itemIndex, item ->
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
                            if (addedModels.add(entry.key.compactModel)) {
                                nByModel.getOrPut(entry.key.compactModel) { ArrayList(2) }.add(mold)
                            }
                        }
                    }
                }
            }

            val dualModels = ExactModelMatcher.detectDualNetworkModels(allKeys.asSequence())

            return CatalogSearchIndex(
                meiboProducts = allowedMeibo,
                neMinuteItems = allowedNeMinute,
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
            val isDual = key.compactModel in dualNetworkModels || CatalogCorrections.isDualNetworkModel(key)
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
            queryIsDual: Boolean = queryKey.compactModel in dualNetworkModels || CatalogCorrections.isDualNetworkModel(queryKey)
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
                val bucket = key.compactModel to networkBucketFor(key, dualNetworkModels)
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
 * Persists BOTH full API catalogs (Meibo + NE-Minute) permanently in Room (`CatalogDao`),
 * searches the saved Room copy first (instant online or offline), supports HTTP ETag
 * (`If-None-Match`) and `Last-Modified` (`If-Modified-Since`) conditional syncs, replaces saved
 * data atomically ONLY after a complete valid download, and skips background catalog checks when
 * already checked within the last 1 hour.
 */
class CatalogIndexRepository internal constructor(
    context: Context,
    private val catalogDao: CatalogDao,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val meiboFetcher: ((etag: String?, lastModified: String?) -> ConditionalCatalogResult<ProductItem>)? = null,
    private val neMinuteFetcher: ((etag: String?, lastModified: String?) -> ConditionalCatalogResult<NEMinuteItem>)? = null,
    private val categoriesFetcher: ((etag: String?, lastModified: String?) -> ConditionalCatalogResult<CategoryItem>)? = null,
    private val enableLegacyFileImport: Boolean = true,
    private val enforceParserVersionRebuild: Boolean = true
) {

    private val appContext = context.applicationContext
    private val indexMetaPrefs by lazy {
        appContext.getSharedPreferences(INDEX_PREFS_NAME, Context.MODE_PRIVATE)
    }

    init {
        CatalogCorrections.init(appContext)
    }

    private val meiboRepository by lazy { WeilitelRepository() }
    private val neMinuteScraper by lazy { NEMinuteScraper(appContext) }

    // Legacy filesDir paths (one-time transparent migration into Room if present)
    private val legacyMeiboFile: File by lazy { File(appContext.filesDir, "meibo_full_catalog_v1.json") }
    private val legacyNeMinuteFile: File by lazy { File(appContext.filesDir, "neminute_full_catalog_v1.json") }
    private val legacyCategoriesFile: File by lazy { File(appContext.filesDir, "meibo_categories_full_v1.json") }

    @Volatile
    private var currentIndex: CatalogSearchIndex = CatalogSearchIndex.EMPTY

    private val loadMutex = Mutex()
    private val refreshMutex = Mutex()

    private val _indexVersion = MutableStateFlow(0L)
    val indexVersion: StateFlow<Long> = _indexVersion.asStateFlow()

    private val _meiboCategories = MutableStateFlow<List<CategoryItem>>(emptyList())
    val meiboCategories: StateFlow<List<CategoryItem>> = _meiboCategories.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    internal fun getCurrentIndex(): CatalogSearchIndex = currentIndex

    /**
     * Loads saved catalogs from Room (importing legacy filesDir JSON once if Room is empty)
     * and builds [CatalogSearchIndex] ONCE off the main thread ([Dispatchers.Default]).
     */
    internal suspend fun ensureLocalIndexLoaded(): CatalogSearchIndex {
        if (!currentIndex.isEmpty) return currentIndex
        return loadMutex.withLock {
            if (!currentIndex.isEmpty) return@withLock currentIndex

            val (meiboList, neMinuteList, catsList) = withContext(Dispatchers.IO) {
                var cats = catalogDao.getAllMeiboCategories().map(CatalogEntityMapper::toDomain)
                var meibo = catalogDao.getAllMeiboProducts().map(CatalogEntityMapper::toDomain)
                var neMinute = catalogDao.getAllNeMinuteItems().map(CatalogEntityMapper::toDomain)

                if (enableLegacyFileImport && meibo.isEmpty()) {
                    val legacyMeibo = loadLegacyMeiboFromFile().ifEmpty {
                        meiboRepository.loadProductsSnapshotFromDisk(appContext)
                    }
                    if (legacyMeibo.isNotEmpty()) {
                        val entities = legacyMeibo.mapIndexed { idx, p ->
                            CatalogEntityMapper.toMeiboEntity(p, idx)
                        }
                        catalogDao.replaceMeiboCatalogAtomically(
                            products = entities,
                            meta = CatalogSyncMetaEntity(
                                sourceKey = CatalogSyncMetaEntity.SOURCE_MEIBO,
                                lastCheckedAtMs = 0L,
                                lastUpdatedAtMs = clock(),
                                itemCount = entities.size
                            )
                        )
                        meibo = legacyMeibo
                    }
                }

                if (enableLegacyFileImport && neMinute.isEmpty()) {
                    val legacyNeMinute = loadLegacyNeMinuteFromFile()
                    if (legacyNeMinute.isNotEmpty()) {
                        val entities = legacyNeMinute.mapIndexed { idx, item ->
                            CatalogEntityMapper.toNeMinuteEntity(item, idx)
                        }
                        catalogDao.replaceNeMinuteCatalogAtomically(
                            items = entities,
                            meta = CatalogSyncMetaEntity(
                                sourceKey = CatalogSyncMetaEntity.SOURCE_NEMINUTE,
                                lastCheckedAtMs = 0L,
                                lastUpdatedAtMs = clock(),
                                itemCount = entities.size
                            )
                        )
                        neMinute = legacyNeMinute
                    }
                }

                if (enableLegacyFileImport && cats.isEmpty()) {
                    val legacyCats = loadLegacyCategoriesFromFile().ifEmpty {
                        meiboRepository.loadCategoriesFromDisk(appContext)
                    }
                    if (legacyCats.isNotEmpty()) {
                        val entities = legacyCats.mapIndexed { idx, c ->
                            CatalogEntityMapper.toCategoryEntity(c, idx)
                        }
                        catalogDao.replaceMeiboCategoriesAtomically(
                            categories = entities,
                            meta = CatalogSyncMetaEntity(
                                sourceKey = CatalogSyncMetaEntity.SOURCE_MEIBO_CATEGORIES,
                                lastCheckedAtMs = 0L,
                                lastUpdatedAtMs = clock(),
                                itemCount = entities.size
                            )
                        )
                        cats = legacyCats
                    }
                }

                Triple(
                    BlockedGlassTypeFilter.filterAllowedMeiboProducts(meibo),
                    BlockedGlassTypeFilter.filterAllowedNeMinuteItems(neMinute),
                    BlockedGlassTypeFilter.filterAllowedMeiboCategories(cats)
                )
            }

            if (catsList.isNotEmpty()) {
                _meiboCategories.value = catsList
            }

            if (meiboList.isNotEmpty() || neMinuteList.isNotEmpty()) {
                val built = withContext(Dispatchers.Default) {
                    CatalogSearchIndex.build(meiboList, neMinuteList)
                }
                currentIndex = built
                _indexVersion.value += 1L
                safeLogIndex(
                    "Loaded Room catalog index | meibo=${built.meiboProducts.size} neMinute=${built.neMinuteItems.size}"
                )
            }
            currentIndex
        }
    }

    /**
     * Rebuilds the in-memory search index cleanly from saved Room catalogs (re-applying all
     * shared glass-type filters without requiring network access).
     */
    internal suspend fun rebuildLocalIndexFromSavedCatalogs(): CatalogSearchIndex {
        return loadMutex.withLock {
            val (meiboList, neMinuteList, catsList) = withContext(Dispatchers.IO) {
                Triple(
                    BlockedGlassTypeFilter.filterAllowedMeiboProducts(
                        catalogDao.getAllMeiboProducts().map(CatalogEntityMapper::toDomain)
                    ),
                    BlockedGlassTypeFilter.filterAllowedNeMinuteItems(
                        catalogDao.getAllNeMinuteItems().map(CatalogEntityMapper::toDomain)
                    ),
                    BlockedGlassTypeFilter.filterAllowedMeiboCategories(
                        catalogDao.getAllMeiboCategories().map(CatalogEntityMapper::toDomain)
                    )
                )
            }
            _meiboCategories.value = catsList
            val rebuilt = withContext(Dispatchers.Default) {
                CatalogSearchIndex.build(meiboList, neMinuteList)
            }
            currentIndex = rebuilt
            _indexVersion.value += 1L
            rebuilt
        }
    }

    /**
     * First-launch download ONLY: ensures both Meibo and NE-Minute catalogs exist in Room.
     * On app version upgrades that update catalog parsing/indexing (e.g. per-<ul> NE-Minute
     * grouping and blocked glass types), performs a one-time clean rebuild and refresh so old
     * cached Room data is automatically upgraded.
     */
    internal suspend fun downloadInitialCatalogsIfEmpty(): CatalogSearchIndex {
        val loaded = ensureLocalIndexLoaded()
        val (meiboCount, neMinuteCount) = withContext(Dispatchers.IO) {
            catalogDao.getMeiboCount() to catalogDao.getNeMinuteCount()
        }
        val needsParserUpgrade = enforceParserVersionRebuild &&
            indexMetaPrefs.getInt(KEY_INDEX_PARSER_VERSION, 0) < CURRENT_INDEX_PARSER_VERSION

        if (meiboCount > 0 && neMinuteCount > 0 && !needsParserUpgrade) {
            return loaded
        }

        if (needsParserUpgrade) {
            // Reset ETag/Last-Modified metadata once so the upgraded parser fetches a fresh copy
            // and replaces any previously merged NE-Minute groups in Room, while keeping saved
            // data intact if offline.
            withContext(Dispatchers.IO) {
                val oldNeMeta = catalogDao.getSyncMeta(CatalogSyncMetaEntity.SOURCE_NEMINUTE)
                if (oldNeMeta != null) {
                    catalogDao.upsertSyncMeta(
                        oldNeMeta.copy(etag = null, lastModified = null, lastCheckedAtMs = 0L)
                    )
                }
            }
            val refreshed = refreshBothCatalogsInParallel(
                force = true,
                minCheckIntervalMs = 0L
            )
            // Always record current parser version once rebuilt locally (or refreshed from network)
            indexMetaPrefs.edit()
                .putInt(KEY_INDEX_PARSER_VERSION, CURRENT_INDEX_PARSER_VERSION)
                .apply()
            return refreshed
        }

        // Only download whichever catalog is missing in Room
        val result = refreshBothCatalogsInParallel(
            force = false,
            minCheckIntervalMs = Long.MAX_VALUE
        )
        if (enforceParserVersionRebuild && !result.isEmpty) {
            indexMetaPrefs.edit()
                .putInt(KEY_INDEX_PARSER_VERSION, CURRENT_INDEX_PARSER_VERSION)
                .apply()
        }
        return result
    }

    /**
     * Always searches the saved Room copy first so results appear instantly online or offline.
     * Downloads from network ONLY on manual Refresh (`forceRefresh = true`) or on first launch
     * when Room has no saved catalog yet.
     */
    internal suspend fun searchLocalInstantOrFetch(
        query: String,
        meiboCategoryId: String = "",
        forceRefresh: Boolean = false,
        requireExplicitNetworkMatch: Boolean = false
    ): CatalogSearchOutcome {
        val index = ensureLocalIndexLoaded()
        if (forceRefresh) {
            val refreshed = refreshBothCatalogsInParallel(force = true)
            if (!refreshed.isEmpty) {
                return withContext(Dispatchers.Default) {
                    refreshed.search(
                        rawQuery = query,
                        meiboCategoryId = meiboCategoryId,
                        requireExplicitNetworkMatch = requireExplicitNetworkMatch
                    )
                }
            }
        } else if (index.isEmpty) {
            val initial = downloadInitialCatalogsIfEmpty()
            if (!initial.isEmpty) {
                return withContext(Dispatchers.Default) {
                    initial.search(
                        rawQuery = query,
                        meiboCategoryId = meiboCategoryId,
                        requireExplicitNetworkMatch = requireExplicitNetworkMatch
                    )
                }
            }
        }
        return withContext(Dispatchers.Default) {
            currentIndex.search(
                rawQuery = query,
                meiboCategoryId = meiboCategoryId,
                requireExplicitNetworkMatch = requireExplicitNetworkMatch
            )
        }
    }

    /**
     * Refreshes Meibo and NE-Minute catalogs in parallel using conditional HTTP requests
     * (`If-None-Match` / `If-Modified-Since`), 3-retry fresh-connection execution, and atomic
     * Room replacement ONLY after a complete, valid download.
     *
     * When [force] is false, any catalog already saved in Room and checked within
     * [minCheckIntervalMs] (default 1 hour) is skipped without making any network call.
     */
    internal suspend fun refreshBothCatalogsInParallel(
        force: Boolean = false,
        minCheckIntervalMs: Long = ONE_HOUR_MS
    ): CatalogSearchIndex {
        return refreshMutex.withLock {
            val existingSnapshot = ensureLocalIndexLoaded()
            val now = clock()

            val (meiboMeta, neMinuteMeta, catsMeta) = withContext(Dispatchers.IO) {
                Triple(
                    catalogDao.getSyncMeta(CatalogSyncMetaEntity.SOURCE_MEIBO),
                    catalogDao.getSyncMeta(CatalogSyncMetaEntity.SOURCE_NEMINUTE),
                    catalogDao.getSyncMeta(CatalogSyncMetaEntity.SOURCE_MEIBO_CATEGORIES)
                )
            }

            val hasSavedMeibo = existingSnapshot.meiboProducts.isNotEmpty()
            val hasSavedNeMinute = existingSnapshot.neMinuteItems.isNotEmpty()
            val hasSavedCats = _meiboCategories.value.isNotEmpty()

            val meiboDue = force || !hasSavedMeibo || isCheckDue(meiboMeta, now, minCheckIntervalMs)
            val neMinuteDue = force || !hasSavedNeMinute || isCheckDue(neMinuteMeta, now, minCheckIntervalMs)
            val catsDue = force || !hasSavedCats || isCheckDue(catsMeta, now, minCheckIntervalMs)

            if (!meiboDue && !neMinuteDue && !catsDue) {
                safeLogIndex("Skipping catalog check (already checked within last ${minCheckIntervalMs / 60_000L}m)")
                return@withLock existingSnapshot
            }

            _isRefreshing.value = true
            try {
                val fetchResult = withContext(Dispatchers.IO) {
                    coroutineScope {
                        val meiboDeferred: Deferred<ConditionalCatalogResult<ProductItem>?> = async {
                            if (!meiboDue) return@async null
                            try {
                                val reqEtag = if (hasSavedMeibo) meiboMeta?.etag else null
                                val reqLastMod = if (hasSavedMeibo) meiboMeta?.lastModified else null
                                invokeMeiboFetcher(reqEtag, reqLastMod)
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (t: Throwable) {
                                safeLogWarn("Parallel Meibo full fetch failed (keeping saved Room copy): ${t.message}")
                                null
                            }
                        }

                        val neMinuteDeferred: Deferred<ConditionalCatalogResult<NEMinuteItem>?> = async {
                            if (!neMinuteDue) return@async null
                            try {
                                val reqEtag = if (hasSavedNeMinute) neMinuteMeta?.etag else null
                                val reqLastMod = if (hasSavedNeMinute) neMinuteMeta?.lastModified else null
                                invokeNeMinuteFetcher(reqEtag, reqLastMod)
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (t: Throwable) {
                                safeLogWarn("Parallel NE-Minute full fetch failed (keeping saved Room copy): ${t.message}")
                                null
                            }
                        }

                        val catsDeferred: Deferred<ConditionalCatalogResult<CategoryItem>?> = async {
                            if (!catsDue) return@async null
                            try {
                                val reqEtag = if (hasSavedCats) catsMeta?.etag else null
                                val reqLastMod = if (hasSavedCats) catsMeta?.lastModified else null
                                invokeCategoriesFetcher(reqEtag, reqLastMod)
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (t: Throwable) {
                                safeLogWarn("Category refresh failed (keeping saved Room copy): ${t.message}")
                                null
                            }
                        }

                        val meiboRes = meiboDeferred.await()
                        val neMinuteRes = neMinuteDeferred.await()
                        val catsRes = catsDeferred.await()

                        val completedAt = clock()
                        var updatedMeibo: List<ProductItem>? = null
                        var updatedNeMinute: List<NEMinuteItem>? = null
                        var updatedCats: List<CategoryItem>? = null

                        when (meiboRes) {
                            is ConditionalCatalogResult.Updated -> {
                                if (meiboRes.items.isNotEmpty()) {
                                    val entities = meiboRes.items.mapIndexed { idx, p ->
                                        CatalogEntityMapper.toMeiboEntity(p, idx)
                                    }
                                    catalogDao.replaceMeiboCatalogAtomically(
                                        products = entities,
                                        meta = CatalogSyncMetaEntity(
                                            sourceKey = CatalogSyncMetaEntity.SOURCE_MEIBO,
                                            etag = meiboRes.etag,
                                            lastModified = meiboRes.lastModified,
                                            lastCheckedAtMs = completedAt,
                                            lastUpdatedAtMs = completedAt,
                                            itemCount = entities.size
                                        )
                                    )
                                    updatedMeibo = meiboRes.items
                                }
                            }
                            is ConditionalCatalogResult.NotModified -> {
                                catalogDao.upsertSyncMeta(
                                    CatalogSyncMetaEntity(
                                        sourceKey = CatalogSyncMetaEntity.SOURCE_MEIBO,
                                        etag = meiboRes.etag ?: meiboMeta?.etag,
                                        lastModified = meiboRes.lastModified ?: meiboMeta?.lastModified,
                                        lastCheckedAtMs = completedAt,
                                        lastUpdatedAtMs = meiboMeta?.lastUpdatedAtMs ?: completedAt,
                                        itemCount = existingSnapshot.meiboProducts.size
                                    )
                                )
                                safeLogIndex("Meibo catalog 304 Not Modified — kept existing Room copy")
                            }
                            null -> Unit
                        }

                        when (neMinuteRes) {
                            is ConditionalCatalogResult.Updated -> {
                                if (neMinuteRes.items.isNotEmpty()) {
                                    val entities = neMinuteRes.items.mapIndexed { idx, item ->
                                        CatalogEntityMapper.toNeMinuteEntity(item, idx)
                                    }
                                    catalogDao.replaceNeMinuteCatalogAtomically(
                                        items = entities,
                                        meta = CatalogSyncMetaEntity(
                                            sourceKey = CatalogSyncMetaEntity.SOURCE_NEMINUTE,
                                            etag = neMinuteRes.etag,
                                            lastModified = neMinuteRes.lastModified,
                                            lastCheckedAtMs = completedAt,
                                            lastUpdatedAtMs = completedAt,
                                            itemCount = entities.size
                                        )
                                    )
                                    updatedNeMinute = neMinuteRes.items
                                }
                            }
                            is ConditionalCatalogResult.NotModified -> {
                                catalogDao.upsertSyncMeta(
                                    CatalogSyncMetaEntity(
                                        sourceKey = CatalogSyncMetaEntity.SOURCE_NEMINUTE,
                                        etag = neMinuteRes.etag ?: neMinuteMeta?.etag,
                                        lastModified = neMinuteRes.lastModified ?: neMinuteMeta?.lastModified,
                                        lastCheckedAtMs = completedAt,
                                        lastUpdatedAtMs = neMinuteMeta?.lastUpdatedAtMs ?: completedAt,
                                        itemCount = existingSnapshot.neMinuteItems.size
                                    )
                                )
                                safeLogIndex("NE-Minute catalog 304 Not Modified — kept existing Room copy")
                            }
                            null -> Unit
                        }

                        when (catsRes) {
                            is ConditionalCatalogResult.Updated -> {
                                if (catsRes.items.isNotEmpty()) {
                                    val entities = catsRes.items.mapIndexed { idx, c ->
                                        CatalogEntityMapper.toCategoryEntity(c, idx)
                                    }
                                    catalogDao.replaceMeiboCategoriesAtomically(
                                        categories = entities,
                                        meta = CatalogSyncMetaEntity(
                                            sourceKey = CatalogSyncMetaEntity.SOURCE_MEIBO_CATEGORIES,
                                            etag = catsRes.etag,
                                            lastModified = catsRes.lastModified,
                                            lastCheckedAtMs = completedAt,
                                            lastUpdatedAtMs = completedAt,
                                            itemCount = entities.size
                                        )
                                    )
                                    updatedCats = catsRes.items
                                }
                            }
                            is ConditionalCatalogResult.NotModified -> {
                                catalogDao.upsertSyncMeta(
                                    CatalogSyncMetaEntity(
                                        sourceKey = CatalogSyncMetaEntity.SOURCE_MEIBO_CATEGORIES,
                                        etag = catsRes.etag ?: catsMeta?.etag,
                                        lastModified = catsRes.lastModified ?: catsMeta?.lastModified,
                                        lastCheckedAtMs = completedAt,
                                        lastUpdatedAtMs = catsMeta?.lastUpdatedAtMs ?: completedAt,
                                        itemCount = _meiboCategories.value.size
                                    )
                                )
                            }
                            null -> Unit
                        }

                        Triple(updatedMeibo, updatedNeMinute, updatedCats)
                    }
                }

                val (freshMeibo, freshNeMinute, freshCats) = fetchResult
                val allowedFreshCats = freshCats?.let(BlockedGlassTypeFilter::filterAllowedMeiboCategories)
                if (!allowedFreshCats.isNullOrEmpty()) {
                    _meiboCategories.value = allowedFreshCats
                }

                val allowedFreshMeibo = freshMeibo?.let(BlockedGlassTypeFilter::filterAllowedMeiboProducts)
                val allowedFreshNeMinute = freshNeMinute?.let(BlockedGlassTypeFilter::filterAllowedNeMinuteItems)

                val nextMeibo = allowedFreshMeibo?.takeIf { it.isNotEmpty() } ?: existingSnapshot.meiboProducts
                val nextNeMinute = allowedFreshNeMinute?.takeIf { it.isNotEmpty() } ?: existingSnapshot.neMinuteItems

                if (freshMeibo != null || freshNeMinute != null) {
                    val rebuilt = withContext(Dispatchers.Default) {
                        CatalogSearchIndex.build(nextMeibo, nextNeMinute)
                    }
                    currentIndex = rebuilt
                    _indexVersion.value += 1L
                    safeLogIndex(
                        "Room catalog sync updated | meibo=${rebuilt.meiboProducts.size} neMinute=${rebuilt.neMinuteItems.size}"
                    )
                }
                currentIndex
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    private fun isCheckDue(
        meta: CatalogSyncMetaEntity?,
        nowMs: Long,
        minCheckIntervalMs: Long
    ): Boolean {
        if (minCheckIntervalMs == Long.MAX_VALUE) return false
        if (meta == null || meta.lastCheckedAtMs <= 0L) return true
        return (nowMs - meta.lastCheckedAtMs) >= minCheckIntervalMs
    }

    private fun invokeMeiboFetcher(
        etag: String?,
        lastModified: String?
    ): ConditionalCatalogResult<ProductItem> {
        val custom = meiboFetcher
        if (custom != null) return custom(etag, lastModified)
        return meiboRepository.fetchFullCatalogConditional(
            etag = etag,
            lastModified = lastModified,
            context = appContext
        )
    }

    private fun invokeNeMinuteFetcher(
        etag: String?,
        lastModified: String?
    ): ConditionalCatalogResult<NEMinuteItem> {
        val custom = neMinuteFetcher
        if (custom != null) return custom(etag, lastModified)
        return neMinuteScraper.fetchFullCatalogConditional(
            etag = etag,
            lastModified = lastModified
        )
    }

    private fun invokeCategoriesFetcher(
        etag: String?,
        lastModified: String?
    ): ConditionalCatalogResult<CategoryItem> {
        val custom = categoriesFetcher
        if (custom != null) return custom(etag, lastModified)
        return meiboRepository.fetchCategoriesConditional(
            etag = etag,
            lastModified = lastModified,
            context = appContext
        )
    }

    private fun loadLegacyMeiboFromFile(): List<ProductItem> {
        return try {
            if (!legacyMeiboFile.exists() || legacyMeiboFile.length() == 0L) return emptyList()
            val arr = JSONArray(legacyMeiboFile.readText(Charsets.UTF_8))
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
            safeLogWarn("Failed loading legacy Meibo catalog: ${t.message}")
            emptyList()
        }
    }

    private fun loadLegacyNeMinuteFromFile(): List<NEMinuteItem> {
        return try {
            if (!legacyNeMinuteFile.exists() || legacyNeMinuteFile.length() == 0L) return emptyList()
            val arr = JSONArray(legacyNeMinuteFile.readText(Charsets.UTF_8))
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
            safeLogWarn("Failed loading legacy NE-Minute catalog: ${t.message}")
            emptyList()
        }
    }

    private fun loadLegacyCategoriesFromFile(): List<CategoryItem> {
        return try {
            if (!legacyCategoriesFile.exists() || legacyCategoriesFile.length() == 0L) return emptyList()
            val arr = JSONArray(legacyCategoriesFile.readText(Charsets.UTF_8))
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

    private fun safeLogIndex(message: String) {
        try {
            Log.i(CATALOG_INDEX_TAG, message)
        } catch (_: Throwable) {
        }
    }

    private fun safeLogWarn(message: String) {
        try {
            Log.w(CATALOG_INDEX_TAG, message)
        } catch (_: Throwable) {
        }
    }

    companion object {
        const val ONE_HOUR_MS = 60L * 60L * 1000L
        private const val INDEX_PREFS_NAME = "catalog_index_meta_prefs"
        private const val KEY_INDEX_PARSER_VERSION = "catalog_index_parser_version"
        const val CURRENT_INDEX_PARSER_VERSION = 2

        @Volatile
        private var instance: CatalogIndexRepository? = null

        fun getInstance(context: Context): CatalogIndexRepository {
            return instance ?: synchronized(this) {
                val appCtx = context.applicationContext
                instance ?: CatalogIndexRepository(
                    context = appCtx,
                    catalogDao = AppDatabase.getDatabase(appCtx).catalogDao()
                ).also { instance = it }
            }
        }

        internal fun createForTesting(
            context: Context,
            catalogDao: CatalogDao,
            clock: () -> Long,
            meiboFetcher: (etag: String?, lastModified: String?) -> ConditionalCatalogResult<ProductItem>,
            neMinuteFetcher: (etag: String?, lastModified: String?) -> ConditionalCatalogResult<NEMinuteItem>,
            categoriesFetcher: (etag: String?, lastModified: String?) -> ConditionalCatalogResult<CategoryItem> =
                { _, _ -> ConditionalCatalogResult.NotModified() }
        ): CatalogIndexRepository {
            return CatalogIndexRepository(
                context = context,
                catalogDao = catalogDao,
                clock = clock,
                meiboFetcher = meiboFetcher,
                neMinuteFetcher = neMinuteFetcher,
                categoriesFetcher = categoriesFetcher,
                enableLegacyFileImport = false,
                enforceParserVersionRebuild = false
            )
        }
    }
}
