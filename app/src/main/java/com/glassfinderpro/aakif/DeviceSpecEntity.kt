package com.glassfinderpro.aakif

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import org.json.JSONArray
import java.util.Locale

/**
 * Room-cached GSMArena & Offline Device Specification entity.
 * Stores exact body dimensions, display metrics, product photo URL, verified rebrand aliases,
 * technician fit feedback votes, and user-excluded sibling models.
 */
@Immutable
@Entity(
    tableName = "device_specs",
    indices = [
        Index(value = ["brand"]),
        Index(value = ["model"]),
        Index(value = ["heightMm", "widthMm"])
    ]
)
data class DeviceSpecEntity(
    @PrimaryKey
    val modelKey: String,
    val model: String,
    val brand: String,
    val heightMm: Double = 0.0,
    val widthMm: Double = 0.0,
    val screenAreaCm2: Double = 0.0,
    val bodyToScreenPct: Double = 0.0,
    val displayInches: Double = 0.0,
    val isCurved: Boolean = false,
    val cutoutType: String = "punch",
    val knownAsJson: String = "[]",
    val imageUrl: String = "",
    val gsmArenaUrl: String = "",
    val lastUpdated: Long = System.currentTimeMillis(),
    val fitYesCount: Int = 0,
    val fitNoCount: Int = 0,
    val excludedModelsJson: String = "[]",
    val isOfflineSeed: Boolean = false
) {
    fun knownAsList(): List<String> = parseStringListJson(knownAsJson)

    fun excludedModelKeys(): Set<String> = parseStringListJson(excludedModelsJson)
        .map { SmartQueryEngine.normalizeModelKeyForMatch(it) }
        .filter { it.isNotEmpty() }
        .toSet()

    fun hasValidDimensions(): Boolean = heightMm in 110.0..200.0 && widthMm in 50.0..100.0

    fun formattedDimensionsBadge(): String {
        val parts = ArrayList<String>(2)
        if (displayInches > 4.0) {
            parts.add(String.format(Locale.US, "%.2f\"", displayInches).replace(".00\"", "\""))
        }
        if (hasValidDimensions()) {
            parts.add(String.format(Locale.US, "%.1f×%.1fmm", heightMm, widthMm))
        }
        return parts.joinToString(" • ")
    }

    fun formattedCutoutLabel(): String = when (cutoutType.lowercase(Locale.ROOT)) {
        "waterdrop" -> "Waterdrop"
        "pill" -> "Pill / Island"
        "notch" -> "Notch"
        else -> "Punch-Hole"
    }

    companion object {
        fun encodeStringListJson(items: Collection<String>): String {
            val arr = JSONArray()
            items.distinct().forEach { if (it.isNotBlank()) arr.put(it.trim()) }
            return arr.toString()
        }

        fun parseStringListJson(raw: String?): List<String> {
            if (raw.isNullOrBlank() || raw == "[]") return emptyList()
            return try {
                val arr = JSONArray(raw)
                val out = ArrayList<String>(arr.length())
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i, "").trim()
                    if (v.isNotEmpty()) out.add(v)
                }
                out
            } catch (_: Throwable) {
                emptyList()
            }
        }
    }
}
