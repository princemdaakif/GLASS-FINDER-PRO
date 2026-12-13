package com.glassfinderpro.aakif

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

@Immutable
data class PinnedGlassItem(
    val id: String,
    val source: String, // "meibo" or "ne_minute"
    val title: String,
    val subtitle: String,
    val category: String,
    val imageUrl: String,
    val models: List<String>,
    val searchQuery: String = "",
    val pinnedAt: Long = System.currentTimeMillis()
)

/**
 * Persists frequently used / favorite tempered glasses locally in DataStore
 * for instant 1-tap offline recall on the Home empty state.
 */
class PinnedGlassStorage(private val context: Context) {

    companion object {
        private val PINNED_GLASSES_KEY = stringPreferencesKey("pinned_glasses_v1")
        private const val MAX_PINNED = 24
    }

    val pinnedItems: Flow<List<PinnedGlassItem>> = context.dataStore.data.map { prefs ->
        parsePinnedJson(prefs[PINNED_GLASSES_KEY] ?: "[]")
    }

    val pinnedIds: Flow<Set<String>> = pinnedItems.map { list ->
        list.map { it.id }.toSet()
    }

    suspend fun togglePinProduct(product: ProductItem, searchQuery: String = ""): Boolean {
        val pinId = "meibo_${product.id}"
        val glassType = ExactModelMatcher.formatMeiboGlassType(product)
        val item = PinnedGlassItem(
            id = pinId,
            source = "meibo",
            title = glassType,
            subtitle = "Meibo",
            category = glassType,
            imageUrl = product.imageUrl,
            models = product.mobiles.take(24),
            searchQuery = searchQuery.trim().ifBlank { product.mobiles.firstOrNull() ?: glassType }
        )
        return toggleItem(item)
    }

    suspend fun togglePinNEMinute(item: NEMinuteItem, searchQuery: String = ""): Boolean {
        val pinId = "neminute_${item.title}_${item.type}"
        val models = if (item.deviceGroups.isNotEmpty()) {
            item.deviceGroups.flatMap { it.devices }.distinct().take(24)
        } else {
            item.compatibleDevices.take(24)
        }
        val displayTitle = ExactModelMatcher.formatNeMinuteDisplayTitle(item)
        val pinned = PinnedGlassItem(
            id = pinId,
            source = "ne_minute",
            title = displayTitle,
            subtitle = item.type.ifBlank { "Tempered Glass" },
            category = "NE-Minute",
            imageUrl = item.imageUrl,
            models = models,
            searchQuery = searchQuery.trim().ifBlank { models.firstOrNull() ?: displayTitle }
        )
        return toggleItem(pinned)
    }

    suspend fun removePin(id: String) {
        context.dataStore.edit { prefs ->
            val current = parsePinnedJson(prefs[PINNED_GLASSES_KEY] ?: "[]")
            val updated = current.filterNot { it.id == id }
            prefs[PINNED_GLASSES_KEY] = serializePinnedJson(updated)
        }
    }

    suspend fun clearAll() {
        context.dataStore.edit { prefs ->
            prefs[PINNED_GLASSES_KEY] = "[]"
        }
    }

    private suspend fun toggleItem(newItem: PinnedGlassItem): Boolean {
        var nowPinned = false
        context.dataStore.edit { prefs ->
            val current = parsePinnedJson(prefs[PINNED_GLASSES_KEY] ?: "[]")
            val exists = current.any { it.id == newItem.id }
            val updated = if (exists) {
                nowPinned = false
                current.filterNot { it.id == newItem.id }
            } else {
                nowPinned = true
                (listOf(newItem) + current).take(MAX_PINNED)
            }
            prefs[PINNED_GLASSES_KEY] = serializePinnedJson(updated)
        }
        return nowPinned
    }

    private fun parsePinnedJson(raw: String): List<PinnedGlassItem> {
        if (raw.isBlank() || raw == "[]") return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = ArrayList<PinnedGlassItem>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "")
                val title = obj.optString("title", "")
                if (id.isEmpty() || title.isEmpty()) continue
                val modelsArr = obj.optJSONArray("models")
                val models = if (modelsArr != null) {
                    ArrayList<String>(modelsArr.length()).apply {
                        for (j in 0 until modelsArr.length()) {
                            val m = modelsArr.optString(j, "")
                            if (m.isNotEmpty()) add(m)
                        }
                    }
                } else emptyList()

                list.add(
                    PinnedGlassItem(
                        id = id,
                        source = obj.optString("source", "meibo"),
                        title = title,
                        subtitle = obj.optString("subtitle", ""),
                        category = obj.optString("category", ""),
                        imageUrl = obj.optString("imageUrl", ""),
                        models = models,
                        searchQuery = obj.optString("searchQuery", ""),
                        pinnedAt = obj.optLong("pinnedAt", System.currentTimeMillis())
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun serializePinnedJson(list: List<PinnedGlassItem>): String {
        val arr = JSONArray()
        list.forEach { item ->
            val modArr = JSONArray()
            item.models.forEach { modArr.put(it) }
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("source", item.source)
                    put("title", item.title)
                    put("subtitle", item.subtitle)
                    put("category", item.category)
                    put("imageUrl", item.imageUrl)
                    put("models", modArr)
                    put("searchQuery", item.searchQuery)
                    put("pinnedAt", item.pinnedAt)
                }
            )
        }
        return arr.toString()
    }
}
