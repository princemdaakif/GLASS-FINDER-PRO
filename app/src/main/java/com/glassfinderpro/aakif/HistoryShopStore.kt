package com.glassfinderpro.aakif

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lightweight local persistence for History favorites (pinned lookups) and short shop notes
 * (e.g. shelf bin, wholesale price, supplier). Uses SharedPreferences so upgrading existing
 * installs never requires a destructive Room schema migration.
 */
object HistoryShopStore {
    private const val PREFS_NAME = "glass_finder_history_shop"
    private const val KEY_PINNED = "pinned_cache_keys"
    private const val KEY_NOTES = "shop_notes_json"
    const val MAX_NOTE_LENGTH = 80

    fun loadPinnedKeys(context: Context): Set<String> {
        val raw = prefs(context).getString(KEY_PINNED, null) ?: return emptySet()
        return parseStringSet(raw)
    }

    fun savePinnedKeys(context: Context, keys: Set<String>) {
        val arr = JSONArray()
        keys.sorted().forEach { arr.put(it) }
        prefs(context).edit().putString(KEY_PINNED, arr.toString()).apply()
    }

    fun togglePin(current: Set<String>, cacheKey: String): Set<String> =
        if (cacheKey in current) current - cacheKey else current + cacheKey

    fun loadNotes(context: Context): Map<String, String> {
        val raw = prefs(context).getString(KEY_NOTES, null) ?: return emptyMap()
        return parseNotesMap(raw)
    }

    fun saveNotes(context: Context, notes: Map<String, String>) {
        val obj = JSONObject()
        notes.forEach { (k, v) ->
            val trimmed = v.trim().take(MAX_NOTE_LENGTH)
            if (trimmed.isNotEmpty()) obj.put(k, trimmed)
        }
        prefs(context).edit().putString(KEY_NOTES, obj.toString()).apply()
    }

    fun withUpdatedNote(current: Map<String, String>, cacheKey: String, rawNote: String): Map<String, String> {
        val cleaned = rawNote.trim().replace(Regex("\\s+"), " ").take(MAX_NOTE_LENGTH)
        return if (cleaned.isEmpty()) current - cacheKey else current + (cacheKey to cleaned)
    }

    fun sortPinnedFirst(
        entities: List<DisplayComboEntity>,
        pinnedKeys: Set<String>
    ): List<DisplayComboEntity> = entities.sortedWith(
        compareByDescending<DisplayComboEntity> { it.cacheKey in pinnedKeys }
            .thenByDescending { it.updatedAtMs }
    )

    internal fun parseStringSet(raw: String): Set<String> = runCatching {
        val arr = JSONArray(raw)
        buildSet {
            for (i in 0 until arr.length()) {
                val value = arr.optString(i).trim()
                if (value.isNotEmpty()) add(value)
            }
        }
    }.getOrDefault(emptySet())

    internal fun parseNotesMap(raw: String): Map<String, String> = runCatching {
        val obj = JSONObject(raw)
        buildMap {
            val iter = obj.keys()
            while (iter.hasNext()) {
                val key = iter.next()
                val value = obj.optString(key).trim().take(MAX_NOTE_LENGTH)
                if (key.isNotBlank() && value.isNotEmpty()) put(key, value)
            }
        }
    }.getOrDefault(emptyMap())

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
