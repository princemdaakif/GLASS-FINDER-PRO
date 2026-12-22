package com.glassfinderpro.aakif

import androidx.compose.runtime.Immutable
import java.util.Locale

@Immutable
enum class UnifiedHistoryCategory(val id: String, val label: String) {
    ALL("ALL", "All Shop"),
    SPARE_PARTS("SPARE_PARTS", "Parts"),
    COVERS("COVERS", "Covers"),
    GLASS("GLASS", "Glass")
}

@Immutable
sealed interface UnifiedHistoryEntry {
    val stableKey: String
    val category: UnifiedHistoryCategory
    val title: String
    val badgeLabel: String
    val timestampMs: Long
    val isPinned: Boolean
    val noteText: String
    val searchableBlob: String

    @Immutable
    data class PartLookup(
        val entity: DisplayComboEntity,
        val sparePart: SparePartType,
        val matchCount: Int,
        val partCodes: List<String>,
        override val isPinned: Boolean,
        override val noteText: String
    ) : UnifiedHistoryEntry {
        override val stableKey: String = "part::${entity.cacheKey}"
        override val category: UnifiedHistoryCategory =
            if (sparePart.group == PartGroup.COVER) UnifiedHistoryCategory.COVERS else UnifiedHistoryCategory.SPARE_PARTS
        override val title: String = entity.displayModel.ifBlank { entity.modelKey }
        override val badgeLabel: String =
            if (entity.partType.equals("TOUCH_GLASS", ignoreCase = true)) "Touch / Folder" else sparePart.label
        override val timestampMs: Long = entity.updatedAtMs
        override val searchableBlob: String = buildString {
            append(title).append(' ')
            append(entity.modelKey).append(' ')
            append(badgeLabel).append(' ')
            if (partCodes.isNotEmpty()) append(partCodes.joinToString(" ")).append(' ')
            if (noteText.isNotBlank()) append(noteText)
        }.lowercase(Locale.US)
    }

    @Immutable
    data class GlassSearch(
        val recent: RecentSearch,
        override val noteText: String = ""
    ) : UnifiedHistoryEntry {
        override val stableKey: String = "glass_search::${recent.query.lowercase(Locale.US)}"
        override val category: UnifiedHistoryCategory = UnifiedHistoryCategory.GLASS
        override val title: String = recent.query
        override val badgeLabel: String = "Tempered Glass"
        override val timestampMs: Long = recent.timestamp
        override val isPinned: Boolean = false
        override val searchableBlob: String = "${recent.query} tempered glass".lowercase(Locale.US)
    }

    @Immutable
    data class GlassPin(
        val item: PinnedGlassItem,
        override val noteText: String = ""
    ) : UnifiedHistoryEntry {
        override val stableKey: String = "glass_pin::${item.id}"
        override val category: UnifiedHistoryCategory = UnifiedHistoryCategory.GLASS
        override val title: String = item.title
        override val badgeLabel: String = "Pinned Glass"
        override val timestampMs: Long = item.pinnedAt
        override val isPinned: Boolean = true
        override val searchableBlob: String = buildString {
            append(item.title).append(' ')
            append(item.subtitle).append(' ')
            append(item.searchQuery).append(' ')
            append(item.models.joinToString(" ")).append(" tempered glass")
        }.lowercase(Locale.US)
    }
}

/**
 * Combines **Glass Finder** (`RecentSearch` + `PinnedGlassItem`), **Spare Parts**, and **Covers**
 * saved history into a single searchable, sortable shop feed.
 */
object UnifiedHistoryIndex {

    fun buildEntries(
        comboEntities: List<DisplayComboEntity>,
        glassRecentSearches: List<RecentSearch>,
        pinnedGlassItems: List<PinnedGlassItem>,
        pinnedHistoryKeys: Set<String>,
        shopNotes: Map<String, String>
    ): List<UnifiedHistoryEntry> {
        val out = ArrayList<UnifiedHistoryEntry>(
            comboEntities.size + glassRecentSearches.size + pinnedGlassItems.size
        )

        comboEntities.distinctBy { it.cacheKey }.forEach { entity ->
            val sp = SparePartType.fromStoredKey(entity.partType)
            val parsed = DisplayComboEngine.entityToResult(entity, fromCache = true)
            out.add(
                UnifiedHistoryEntry.PartLookup(
                    entity = entity,
                    sparePart = sp,
                    matchCount = parsed.compatibleModels.size,
                    partCodes = parsed.partCodes,
                    isPinned = entity.cacheKey in pinnedHistoryKeys,
                    noteText = shopNotes[entity.cacheKey].orEmpty()
                )
            )
        }

        val pinnedSearchKeys = HashSet<String>(pinnedGlassItems.size * 2)
        pinnedGlassItems.distinctBy { it.id }.forEach { pin ->
            if (pin.searchQuery.isNotBlank()) pinnedSearchKeys.add(pin.searchQuery.trim().lowercase(Locale.US))
            pinnedSearchKeys.add(pin.title.trim().lowercase(Locale.US))
            out.add(UnifiedHistoryEntry.GlassPin(item = pin))
        }

        glassRecentSearches.distinctBy { it.query.trim().lowercase(Locale.US) }.forEach { recent ->
            val cleanLower = recent.query.trim().lowercase(Locale.US)
            if (cleanLower.isNotEmpty() && cleanLower !in pinnedSearchKeys) {
                out.add(UnifiedHistoryEntry.GlassSearch(recent = recent))
            }
        }

        return out.sortedWith(
            compareByDescending<UnifiedHistoryEntry> { it.isPinned }
                .thenByDescending { it.timestampMs }
                .thenBy { it.title.lowercase(Locale.US) }
        )
    }

    fun countByCategory(entries: List<UnifiedHistoryEntry>): Map<UnifiedHistoryCategory, Int> {
        val counts = linkedMapOf<UnifiedHistoryCategory, Int>()
        counts[UnifiedHistoryCategory.ALL] = entries.size
        counts[UnifiedHistoryCategory.SPARE_PARTS] = entries.count { it.category == UnifiedHistoryCategory.SPARE_PARTS }
        counts[UnifiedHistoryCategory.COVERS] = entries.count { it.category == UnifiedHistoryCategory.COVERS }
        counts[UnifiedHistoryCategory.GLASS] = entries.count { it.category == UnifiedHistoryCategory.GLASS }
        return counts
    }

    fun filterEntries(
        entries: List<UnifiedHistoryEntry>,
        query: String,
        category: UnifiedHistoryCategory
    ): List<UnifiedHistoryEntry> {
        val tokens = query.trim().lowercase(Locale.US)
            .split(Regex("""\s+"""))
            .filter { it.isNotEmpty() }

        return entries.filter { entry ->
            if (category != UnifiedHistoryCategory.ALL && entry.category != category) return@filter false
            if (tokens.isEmpty()) return@filter true
            tokens.all { token -> entry.searchableBlob.contains(token) }
        }
    }
}
