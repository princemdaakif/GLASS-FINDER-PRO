package com.glassfinderpro.aakif

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import org.json.JSONArray
import java.util.Locale

/**
 * Verified UI presentation model for the Top Basic Device Spec Card.
 * All specification fields are strictly nullable so unverified properties (e.g., unknown Flat vs
 * Curved edge or unknown cutout type) are never guessed or hallucinated in the UI.
 */
@Immutable
data class DeviceSpec(
    val modelKey: String = "",
    val model: String = "",
    val brand: String = "",
    val deviceType: String = DeviceSpecEntity.DEVICE_TYPE_PHONE,
    val displayInches: Float? = null,
    val isCurved: Boolean? = null,
    val displayPanel: String? = null,
    val cutoutType: String? = null,
    val heightMm: Float? = null,
    val widthMm: Float? = null,
    val imageUrl: String? = null,
    val gsmArenaUrl: String? = null,
    val knownAs: List<String> = emptyList()
) {
    fun isTablet(): Boolean =
        deviceType.equals(DeviceSpecEntity.DEVICE_TYPE_TABLET, ignoreCase = true) ||
            (displayInches ?: 0f) >= 7.8f ||
            DeviceSpecEntity.inferDeviceType(model, (displayInches ?: 0f).toDouble()) == DeviceSpecEntity.DEVICE_TYPE_TABLET

    fun formattedDeviceTypeLabel(): String =
        if (isTablet()) DeviceSpecEntity.DEVICE_TYPE_TABLET else DeviceSpecEntity.DEVICE_TYPE_PHONE

    fun hasValidDimensions(): Boolean {
        val h = heightMm ?: return false
        val w = widthMm ?: return false
        return if (isTablet()) {
            h in 180f..360f && w in 110f..260f
        } else {
            h in 110f..205f && w in 50f..105f
        }
    }

    fun formattedDisplayPill(): String {
        val inches = displayInches?.takeIf { it > 4.0f }
        if (inches != null) {
            val inchStr = String.format(Locale.US, "%.2f\"", inches).replace(".00\"", "\"")
            return when (isCurved) {
                true -> "$inchStr Curved"
                false -> "$inchStr Flat"
                null -> if (!displayPanel.isNullOrBlank()) "$inchStr $displayPanel" else inchStr
            }
        }
        if (!displayPanel.isNullOrBlank()) return displayPanel
        return when (isCurved) {
            true -> "Curved Display"
            false -> "Flat Display"
            null -> if (isTablet()) "Tablet" else "Smartphone"
        }
    }

    fun formattedDimensionsPill(): String? {
        val h = heightMm
        val w = widthMm
        return if (h != null && w != null && hasValidDimensions()) {
            String.format(Locale.US, "%.1f × %.1f mm", h, w)
        } else {
            null
        }
    }

    fun formattedCutoutLabel(): String? = when (cutoutType?.trim()?.lowercase(Locale.ROOT)) {
        "waterdrop" -> "Waterdrop"
        "pill" -> "Pill / Island"
        "notch" -> "Notch"
        "punch", "punch-hole" -> "Punch-Hole"
        "bezel", "none" -> "Bezel"
        else -> null
    }
}

/**
 * Room-cached Device Specification entity supporting BOTH Phones and Tablets.
 * Keeps Room/AI compatibility columns (`heightMm`, `widthMm`, `displayInches`, `isCurved`, `cutoutType`)
 * alongside strictly nullable verified fields (`verified*`, `displayPanel`) so unverified
 * attributes are never assumed or shown inaccurately on the Top Device Card.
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
    val cutoutType: String = "",
    val knownAsJson: String = "[]",
    val imageUrl: String = "",
    val gsmArenaUrl: String = "",
    val lastUpdated: Long = System.currentTimeMillis(),
    val fitYesCount: Int = 0,
    val fitNoCount: Int = 0,
    val excludedModelsJson: String = "[]",
    val isOfflineSeed: Boolean = false,
    val verifiedInches: Float? = null,
    val verifiedIsCurved: Boolean? = null,
    val displayPanel: String? = null,
    val verifiedCutoutType: String? = null,
    val verifiedHeightMm: Float? = null,
    val verifiedWidthMm: Float? = null
) {
    fun isTablet(): Boolean =
        deviceType.equals(DEVICE_TYPE_TABLET, ignoreCase = true) ||
            (verifiedInches ?: displayInches.toFloat()) >= 7.8f ||
            inferDeviceType(model, displayInches) == DEVICE_TYPE_TABLET

    fun formattedDeviceTypeLabel(): String = if (isTablet()) DEVICE_TYPE_TABLET else DEVICE_TYPE_PHONE

    fun knownAsList(): List<String> = parseStringListJson(knownAsJson)

    fun excludedModelKeys(): Set<String> = parseStringListJson(excludedModelsJson)
        .map { SmartQueryEngine.normalizeModelKeyForMatch(it) }
        .filter { it.isNotEmpty() }
        .toSet()

    fun hasValidDimensions(): Boolean {
        val h = verifiedHeightMm?.toDouble() ?: heightMm
        val w = verifiedWidthMm?.toDouble() ?: widthMm
        return if (isTablet()) {
            h in 180.0..360.0 && w in 110.0..260.0
        } else {
            h in 110.0..205.0 && w in 50.0..105.0
        }
    }

    fun formattedDimensionsBadge(): String {
        val parts = ArrayList<String>(2)
        val inches = verifiedInches?.toDouble() ?: displayInches
        if (inches > 4.0) {
            parts.add(String.format(Locale.US, "%.2f\"", inches).replace(".00\"", "\""))
        }
        if (hasValidDimensions()) {
            val h = verifiedHeightMm?.toDouble() ?: heightMm
            val w = verifiedWidthMm?.toDouble() ?: widthMm
            parts.add(String.format(Locale.US, "%.1f×%.1fmm", h, w))
        }
        return parts.joinToString(" • ")
    }

    fun formattedCutoutLabel(): String = when ((verifiedCutoutType ?: cutoutType).lowercase(Locale.ROOT)) {
        "waterdrop" -> "Waterdrop"
        "pill" -> "Pill / Island"
        "notch" -> "Notch"
        "punch", "punch-hole" -> "Punch-Hole"
        "bezel", "none" -> "Bezel"
        else -> ""
    }

    fun toBasicDeviceSpec(): DeviceSpec {
        val safeInches = verifiedInches?.takeIf { it > 4.0f }
            ?: displayInches.takeIf { it > 4.0 }?.toFloat()
        val safeHeight = verifiedHeightMm ?: heightMm.takeIf { hasValidDimensions() }?.toFloat()
        val safeWidth = verifiedWidthMm ?: widthMm.takeIf { hasValidDimensions() }?.toFloat()
        val safeCurved = verifiedIsCurved ?: (if (isCurved) true else null)
        val safeCutout = verifiedCutoutType?.takeIf { it.isNotBlank() }
        val safeImage = imageUrl.takeIf { GsmArenaRepository.isTrustedDeviceImageUrl(it) }
        return DeviceSpec(
            modelKey = modelKey,
            model = model,
            brand = brand,
            deviceType = formattedDeviceTypeLabel(),
            displayInches = safeInches,
            isCurved = safeCurved,
            displayPanel = displayPanel?.takeIf { it.isNotBlank() },
            cutoutType = safeCutout,
            heightMm = safeHeight,
            widthMm = safeWidth,
            imageUrl = safeImage,
            gsmArenaUrl = gsmArenaUrl.takeIf { it.isNotBlank() },
            knownAs = knownAsList()
        )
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
