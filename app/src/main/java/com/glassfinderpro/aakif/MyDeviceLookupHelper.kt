package com.glassfinderpro.aakif

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@Immutable
data class MyDeviceInfo(
    val displayModel: String,
    val rawModel: String,
    val manufacturer: String,
    val resolvedFromCode: Boolean
)

/**
 * Zero-bloat, instant 1-tap lookup for the phone currently running Glass Finder.
 * Resolves hardware Build.MODEL codes (e.g. V2321, SM-A556E, CPH2613) via ModelCodeMapper
 * and cleans human-readable models without duplicating brand prefixes.
 */
object MyDeviceLookupHelper {

    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    suspend fun detectCurrentDevice(context: Context): MyDeviceInfo = withContext(Dispatchers.IO) {
        val rawModel = (Build.MODEL ?: "").trim()
        val rawManufacturer = (Build.MANUFACTURER ?: "").trim()
        val rawBrand = (Build.BRAND ?: "").trim()
        val rawDevice = (Build.DEVICE ?: "").trim()

        // 1. Try exact/variant hardware model code lookup on Build.MODEL first
        val fromModel = ModelCodeMapper.resolve(context, rawModel)
        if (fromModel != null && fromModel.isKnownCode) {
            return@withContext MyDeviceInfo(
                displayModel = fromModel.marketingName,
                rawModel = rawModel.ifEmpty { fromModel.detectedCode },
                manufacturer = normalizeBrandLabel(rawManufacturer.ifEmpty { rawBrand }),
                resolvedFromCode = true
            )
        }

        // 2. Secondary check on Build.DEVICE in case device codename matches
        val fromDevice = if (rawDevice.isNotBlank() && !rawDevice.equals(rawModel, ignoreCase = true)) {
            ModelCodeMapper.resolve(context, rawDevice)
        } else {
            null
        }
        if (fromDevice != null && fromDevice.isKnownCode) {
            return@withContext MyDeviceInfo(
                displayModel = fromDevice.marketingName,
                rawModel = rawModel.ifEmpty { rawDevice },
                manufacturer = normalizeBrandLabel(rawManufacturer.ifEmpty { rawBrand }),
                resolvedFromCode = true
            )
        }

        // 3. Clean readable Build.MODEL + brand without duplicating prefix (e.g. avoid "Vivo vivo T2 Pro")
        val preferredBrand = normalizeBrandLabel(
            when {
                rawBrand.equals("redmi", ignoreCase = true) -> "Redmi"
                rawBrand.equals("poco", ignoreCase = true) -> "POCO"
                rawBrand.equals("iqoo", ignoreCase = true) -> "iQOO"
                rawBrand.equals("realme", ignoreCase = true) -> "Realme"
                rawBrand.equals("oneplus", ignoreCase = true) -> "OnePlus"
                rawBrand.equals("motorola", ignoreCase = true) -> "Moto"
                rawManufacturer.isNotBlank() -> rawManufacturer
                else -> rawBrand
            }
        )

        val cleanedModel = cleanReadableModel(preferredBrand, rawModel)
        val normalizedQuery = SmartQueryEngine.normalizeBasic(cleanedModel)
            .ifBlank { cleanedModel }
            .ifBlank { rawModel }
            .ifBlank { "Android Device" }

        MyDeviceInfo(
            displayModel = formatDisplayModel(normalizedQuery),
            rawModel = rawModel.ifEmpty { rawDevice.ifEmpty { "Unknown" } },
            manufacturer = preferredBrand,
            resolvedFromCode = false
        )
    }

    private fun cleanReadableModel(brand: String, rawModel: String): String {
        val model = rawModel.replace(MULTI_SPACE_REGEX, " ").trim()
        if (model.isEmpty()) return brand
        if (brand.isEmpty()) return model

        val modelLower = model.lowercase(Locale.US)
        val brandLower = brand.lowercase(Locale.US)

        val alreadyHasBrand = modelLower.startsWith(brandLower) ||
            (brandLower == "motorola" && modelLower.startsWith("moto")) ||
            (brandLower == "moto" && modelLower.startsWith("motorola")) ||
            (brandLower == "xiaomi" && (modelLower.startsWith("redmi") || modelLower.startsWith("poco"))) ||
            (brandLower == "vivo" && modelLower.startsWith("iqoo"))

        return if (alreadyHasBrand) model else "$brand $model"
    }

    private fun normalizeBrandLabel(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return when (trimmed.lowercase(Locale.US)) {
            "samsung" -> "Samsung"
            "vivo" -> "Vivo"
            "iqoo" -> "iQOO"
            "oppo" -> "OPPO"
            "oneplus" -> "OnePlus"
            "realme" -> "Realme"
            "xiaomi" -> "Xiaomi"
            "redmi" -> "Redmi"
            "poco" -> "POCO"
            "motorola", "moto" -> "Moto"
            "nothing" -> "Nothing"
            "google" -> "Google"
            "apple" -> "Apple"
            else -> trimmed.replaceFirstChar { it.titlecase(Locale.US) }
        }
    }

    private fun formatDisplayModel(query: String): String {
        return query.split(MULTI_SPACE_REGEX)
            .filter { it.isNotBlank() }
            .joinToString(" ") { token ->
                when (token.lowercase(Locale.US)) {
                    "iqoo" -> "iQOO"
                    "poco" -> "POCO"
                    "oppo" -> "OPPO"
                    "oneplus" -> "OnePlus"
                    "iphone" -> "iPhone"
                    "cmf" -> "CMF"
                    "gt", "se", "fe", "ce", "5g", "4g", "xl" -> token.uppercase(Locale.US)
                    else -> token.replaceFirstChar { it.titlecase(Locale.US) }
                }
            }
    }
}
