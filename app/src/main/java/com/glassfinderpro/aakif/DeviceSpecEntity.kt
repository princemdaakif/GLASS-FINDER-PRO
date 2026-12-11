package com.glassfinderpro.aakif

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import org.json.JSONArray
import java.util.Locale

/**
 * Room-cached GSMArena & Offline Device Specification entity supporting BOTH Phones and Tablets.
 * Stores exact body dimensions, display metrics, product photo URL, deviceType ("PHONE" / "TABLET"),
 * verified rebrand aliases, technician fit feedback votes, and user-excluded sibling models.
 */
@Immutable
@Entity(
    tableName = "device_specs",
    indices = [
        Index(value = ["brand"]),
        Index(value = ["model"]),
        Index(value = ["deviceType"]),
        Index(value = ["heightMm", "widthMm"])
    ]
)
data class DeviceSpecEntity(
    @PrimaryKey
    val modelKey: String,
    val model: String,
    val brand: String,
    val deviceType: String = DEVICE_TYPE_PHONE,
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
    fun isTablet(): Boolean =
        deviceType.equals(DEVICE_TYPE_TABLET, ignoreCase = true) ||
            displayInches >= 7.8 ||
            inferDeviceType(model, displayInches) == DEVICE_TYPE_TABLET

    fun formattedDeviceTypeLabel(): String = if (isTablet()) DEVICE_TYPE_TABLET else DEVICE_TYPE_PHONE

    fun knownAsList(): List<String> = parseStringListJson(knownAsJson)

    fun excludedModelKeys(): Set<String> = parseStringListJson(excludedModelsJson)
        .map { SmartQueryEngine.normalizeModelKeyForMatch(it) }
        .filter { it.isNotEmpty() }
        .toSet()

    fun hasValidDimensions(): Boolean = if (isTablet()) {
        heightMm in 180.0..360.0 && widthMm in 110.0..260.0
    } else {
        heightMm in 110.0..205.0 && widthMm in 50.0..105.0
    }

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
        "bezel", "none" -> "Bezel"
        else -> if (isTablet()) "Bezel" else "Punch-Hole"
    }

    companion object {
        const val DEVICE_TYPE_PHONE = "PHONE"
        const val DEVICE_TYPE_TABLET = "TABLET"

        private val TABLET_NAME_REGEX = Regex(
            """(?i)\b(ipad|tablet|matepad|mediapad|surface|pad\s+[a-z0-9]|pad$|tab\s+[a-z0-9]|tab$|yoga\s+tab|galaxy\s+tab|redmi\s+pad|xiaomi\s+pad|poco\s+pad|oneplus\s+pad|oppo\s+pad|realme\s+pad|vivo\s+pad|honor\s+pad|lenovo\s+tab)\b"""
        )

        fun inferDeviceType(model: String, displayInches: Double = 0.0, explicitType: String? = null): String {
            if (!explicitType.isNullOrBlank()) {
                return if (explicitType.trim().equals(DEVICE_TYPE_TABLET, ignoreCase = true)) {
                    DEVICE_TYPE_TABLET
                } else {
                    DEVICE_TYPE_PHONE
                }
            }
            if (displayInches >= 7.8) return DEVICE_TYPE_TABLET
            if (TABLET_NAME_REGEX.containsMatchIn(model)) return DEVICE_TYPE_TABLET
            return DEVICE_TYPE_PHONE
        }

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
