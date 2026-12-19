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
    val knownAs: List<String> = emptyList(),
    // Extended "More details" fields — strictly nullable; hide missing fields, never guess
    val resolution: String? = null,
    val refreshRate: String? = null,
    val protectionGlass: String? = null,
    val processor: String? = null,
    val ramStorage: String? = null,
    val rearCamera: String? = null,
    val frontCamera: String? = null,
    val batteryCharging: String? = null,
    val networkSupport: String? = null,
    val weight: String? = null,
    val colours: String? = null,
    val launchDate: String? = null,
    val indiaPrice: String? = null,
    val dimensionsMm: String? = null,
    val thicknessMm: Float? = null,
    val screenToBodyPct: String? = null,
    val batteryMah: String? = null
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

    fun formattedScreenSizeAndType(): String? {
        val inches = displayInches?.takeIf { it > 4.0f }
        val inchStr = inches?.let { String.format(Locale.US, "%.2f\"", it).replace(".00\"", "\"") }
        val panel = displayPanel?.trim()?.takeIf { it.isNotBlank() }
        return when {
            inchStr != null && panel != null -> "$inchStr $panel"
            inchStr != null -> inchStr
            panel != null -> panel
            else -> null
        }
    }

    fun formattedEdgeLabel(): String? = when (isCurved) {
        true -> "Curved"
        false -> "Flat"
        null -> null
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

    fun hasMoreDetails(): Boolean {
        return isCurved != null ||
            !resolution.isNullOrBlank() ||
            !refreshRate.isNullOrBlank() ||
            !protectionGlass.isNullOrBlank() ||
            !processor.isNullOrBlank() ||
            !ramStorage.isNullOrBlank() ||
            !rearCamera.isNullOrBlank() ||
            !frontCamera.isNullOrBlank() ||
            !batteryCharging.isNullOrBlank() ||
            !networkSupport.isNullOrBlank() ||
            !weight.isNullOrBlank() ||
            !colours.isNullOrBlank() ||
            !launchDate.isNullOrBlank() ||
            !indiaPrice.isNullOrBlank()
    }
}

/**
 * Room-cached Device Specification entity supporting BOTH Phones and Tablets.
 * Keeps Room/AI compatibility columns (`heightMm`, `widthMm`, `displayInches`, `isCurved`, `cutoutType`)
 * alongside strictly nullable verified fields (`verified*`, `displayPanel`, extended specs) so unverified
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
    val verifiedWidthMm: Float? = null,
    val resolution: String? = null,
    val refreshRate: String? = null,
    val protectionGlass: String? = null,
    val processor: String? = null,
    val ramStorage: String? = null,
    val rearCamera: String? = null,
    val frontCamera: String? = null,
    val batteryCharging: String? = null,
    val networkSupport: String? = null,
    val weight: String? = null,
    val colours: String? = null,
    val launchDate: String? = null,
    val indiaPrice: String? = null,
    val dimensionsMm: String? = null,
    val thicknessMm: Float? = null,
    val screenToBodyPct: String? = null,
    val batteryMah: String? = null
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
            knownAs = knownAsList(),
            resolution = resolution?.takeIf { it.isNotBlank() },
            refreshRate = refreshRate?.takeIf { it.isNotBlank() },
            protectionGlass = protectionGlass?.takeIf { it.isNotBlank() },
            processor = processor?.takeIf { it.isNotBlank() },
            ramStorage = ramStorage?.takeIf { it.isNotBlank() },
            rearCamera = rearCamera?.takeIf { it.isNotBlank() },
            frontCamera = frontCamera?.takeIf { it.isNotBlank() },
            batteryCharging = batteryCharging?.takeIf { it.isNotBlank() },
            networkSupport = networkSupport?.takeIf { it.isNotBlank() },
            weight = weight?.takeIf { it.isNotBlank() },
            colours = colours?.takeIf { it.isNotBlank() },
            launchDate = launchDate?.takeIf { it.isNotBlank() },
            indiaPrice = indiaPrice?.takeIf { it.isNotBlank() },
            dimensionsMm = dimensionsMm?.takeIf { it.isNotBlank() },
            thicknessMm = thicknessMm?.takeIf { it in 4f..20f },
            screenToBodyPct = screenToBodyPct?.takeIf { it.isNotBlank() }
                ?: bodyToScreenPct.takeIf { it > 0.0 }?.let { String.format(Locale.US, "%.1f%%", it) },
            batteryMah = batteryMah?.takeIf { it.isNotBlank() }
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
            val cleaned = items.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            if (cleaned.isEmpty()) return "[]"
            return buildString {
                append('[')
                cleaned.forEachIndexed { idx, value ->
                    if (idx > 0) append(',')
                    append('"')
                    for (ch in value) {
                        when (ch) {
                            '\\' -> append("\\\\")
                            '"' -> append("\\\"")
                            '\n' -> append("\\n")
                            '\r' -> append("\\r")
                            '\t' -> append("\\t")
                            else -> append(ch)
                        }
                    }
                    append('"')
                }
                append(']')
            }
        }

        fun parseStringListJson(raw: String?): List<String> {
            val s = raw?.trim().orEmpty()
            if (s.isEmpty() || s == "[]" || !s.startsWith("[") || !s.endsWith("]")) return emptyList()
            val out = ArrayList<String>()
            var i = 1
            val end = s.length - 1
            while (i < end) {
                while (i < end && (s[i] == ' ' || s[i] == ',' || s[i] == '\n' || s[i] == '\r' || s[i] == '\t')) {
                    i++
                }
                if (i >= end) break
                if (s[i] == '"') {
                    i++
                    val sb = StringBuilder()
                    while (i < end) {
                        val ch = s[i]
                        if (ch == '\\' && i + 1 < end) {
                            i++
                            when (val esc = s[i]) {
                                'n' -> sb.append('\n')
                                'r' -> sb.append('\r')
                                't' -> sb.append('\t')
                                '"', '\\', '/' -> sb.append(esc)
                                else -> sb.append(esc)
                            }
                            i++
                        } else if (ch == '"') {
                            i++
                            break
                        } else {
                            sb.append(ch)
                            i++
                        }
                    }
                    val v = sb.toString().trim()
                    if (v.isNotEmpty()) out.add(v)
                } else {
                    while (i < end && s[i] != ',') i++
                }
            }
            return out
        }
    }
}
