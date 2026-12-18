package com.glassfinderpro.aakif

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import kotlin.math.roundToInt

enum class PassportStudioLaunchMode(val id: String) {
    PASSPORT("passport"),
    STAMP("stamp"),
    VISA("visa"),
    SIGNATURE_KB("signature_kb"),
    RETOUCH("retouch"),
    PRINT_SHEET("print_sheet");

    companion object {
        fun fromArg(arg: String?): PassportStudioLaunchMode =
            entries.firstOrNull { it.id.equals(arg, ignoreCase = true) } ?: PASSPORT
    }
}

enum class PassportUnit(val label: String) {
    MM("mm"),
    CM("cm"),
    IN("in"),
    PX("px")
}

enum class PassportPresetCategory(val label: String) {
    INDIA_OFFICIAL("India Official"),
    STAMPS("Stamp Sizes"),
    GLOBAL_VISAS("Visas"),
    FORMS_AND_CUSTOM("Signature & Custom")
}

data class PassportPreset(
    val id: String,
    val name: String,
    val badge: String,
    val category: PassportPresetCategory,
    val widthMm: Float,
    val heightMm: Float,
    val dpi: Int = 300,
    val defaultTargetKb: Int? = null,
    val isSignatureMode: Boolean = false,
    val recommendedBgArgb: Int = AndroidColor.WHITE,
    val subtitle: String = ""
) {
    fun pixelWidth(customPxW: Int? = null): Int =
        customPxW?.coerceIn(64, 4096) ?: ((widthMm / 25.4f) * dpi).roundToInt().coerceIn(64, 4096)

    fun pixelHeight(customPxH: Int? = null): Int =
        customPxH?.coerceIn(64, 4096) ?: ((heightMm / 25.4f) * dpi).roundToInt().coerceIn(64, 4096)
}

object PassportPresetsCatalog {
    val presets: List<PassportPreset> = listOf(
        PassportPreset(
            id = "indian_passport",
            name = "Indian Passport",
            badge = "35×45 mm",
            category = PassportPresetCategory.INDIA_OFFICIAL,
            widthMm = 35f,
            heightMm = 45f,
            dpi = 300,
            subtitle = "413×531 px · 300 DPI · White BG"
        ),
        PassportPreset(
            id = "square_2x2",
            name = "Square (2×2 in)",
            badge = "51×51 mm",
            category = PassportPresetCategory.INDIA_OFFICIAL,
            widthMm = 50.8f,
            heightMm = 50.8f,
            dpi = 300,
            subtitle = "600×600 px · 300 DPI · OCI / ID"
        ),
        PassportPreset(
            id = "pan_nsdl",
            name = "PAN NSDL",
            badge = "25×35 mm",
            category = PassportPresetCategory.INDIA_OFFICIAL,
            widthMm = 25f,
            heightMm = 35f,
            dpi = 200,
            defaultTargetKb = 50,
            subtitle = "197×276 px · 200 DPI · ≤ 50 KB JPG"
        ),
        PassportPreset(
            id = "stamp_20x25",
            name = "Stamp 20×25",
            badge = "20×25 mm",
            category = PassportPresetCategory.STAMPS,
            widthMm = 20f,
            heightMm = 25f,
            dpi = 300,
            subtitle = "236×295 px · 300 DPI · Mini Stamp"
        ),
        PassportPreset(
            id = "stamp_25x35",
            name = "Stamp 25×35",
            badge = "25×35 mm",
            category = PassportPresetCategory.STAMPS,
            widthMm = 25f,
            heightMm = 35f,
            dpi = 300,
            subtitle = "295×413 px · 300 DPI · Standard Stamp"
        ),
        PassportPreset(
            id = "us_visa",
            name = "US Visa",
            badge = "51×51 mm",
            category = PassportPresetCategory.GLOBAL_VISAS,
            widthMm = 50.8f,
            heightMm = 50.8f,
            dpi = 300,
            subtitle = "600×600 px · 300 DPI · DS-160 Ready"
        ),
        PassportPreset(
            id = "schengen_visa",
            name = "Schengen Visa",
            badge = "35×45 mm",
            category = PassportPresetCategory.GLOBAL_VISAS,
            widthMm = 35f,
            heightMm = 45f,
            dpi = 300,
            recommendedBgArgb = 0xFFE5E7EB.toInt(),
            subtitle = "413×531 px · 300 DPI · Light Grey/White"
        ),
        PassportPreset(
            id = "uk_visa",
            name = "UK Visa",
            badge = "35×45 mm",
            category = PassportPresetCategory.GLOBAL_VISAS,
            widthMm = 35f,
            heightMm = 45f,
            dpi = 300,
            recommendedBgArgb = 0xFFE5E7EB.toInt(),
            subtitle = "413×531 px · 300 DPI · Gov.uk Spec"
        ),
        PassportPreset(
            id = "uae_visa",
            name = "UAE Visa",
            badge = "43×55 mm",
            category = PassportPresetCategory.GLOBAL_VISAS,
            widthMm = 43f,
            heightMm = 55f,
            dpi = 300,
            subtitle = "508×650 px · 300 DPI · White BG"
        ),
        PassportPreset(
            id = "signature_kb",
            name = "Signature & Form KB",
            badge = "4.5×2 cm",
            category = PassportPresetCategory.FORMS_AND_CUSTOM,
            widthMm = 45f,
            heightMm = 20f,
            dpi = 300,
            defaultTargetKb = 50,
            isSignatureMode = true,
            subtitle = "531×236 px · B&W Ink · ≤ 50 KB"
        ),
        PassportPreset(
            id = "custom_size",
            name = "Custom Size",
            badge = "Custom",
            category = PassportPresetCategory.FORMS_AND_CUSTOM,
            widthMm = 35f,
            heightMm = 45f,
            dpi = 300,
            subtitle = "Any mm / cm / in / px + DPI"
        )
    )

    fun convertToMm(value: Float, unit: PassportUnit, dpi: Int): Float {
        val v = value.coerceAtLeast(1f)
        return when (unit) {
            PassportUnit.MM -> v
            PassportUnit.CM -> v * 10f
            PassportUnit.IN -> v * 25.4f
            PassportUnit.PX -> (v / dpi.coerceIn(72, 600).toFloat()) * 25.4f
        }
    }

    fun convertFromMm(mm: Float, unit: PassportUnit, dpi: Int): Float {
        return when (unit) {
            PassportUnit.MM -> mm
            PassportUnit.CM -> mm / 10f
            PassportUnit.IN -> mm / 25.4f
            PassportUnit.PX -> (mm / 25.4f) * dpi.coerceIn(72, 600).toFloat()
        }
    }

    fun presetForLaunchMode(mode: PassportStudioLaunchMode): PassportPreset {
        return when (mode) {
            PassportStudioLaunchMode.PASSPORT, PassportStudioLaunchMode.RETOUCH, PassportStudioLaunchMode.PRINT_SHEET ->
                presets.first { it.id == "indian_passport" }
            PassportStudioLaunchMode.STAMP ->
                presets.first { it.id == "stamp_25x35" }
            PassportStudioLaunchMode.VISA ->
                presets.first { it.id == "us_visa" }
            PassportStudioLaunchMode.SIGNATURE_KB ->
                presets.first { it.id == "signature_kb" }
        }
    }
}

enum class PassportBgSwatch(val label: String, val argb: Int?) {
    ORIGINAL("Original", null),
    WHITE("White", AndroidColor.WHITE),
    LIGHT_BLUE("Light Blue", 0xFFE0F2FE.toInt()),
    PASSPORT_BLUE("Blue", 0xFF93C5FD.toInt()),
    GREY("Grey", 0xFFE5E7EB.toInt()),
    RED("Red", 0xFFDC2626.toInt()),
    CUSTOM("Custom", 0xFFDBEAFE.toInt())
}

enum class FormalSuitStyle(val label: String) {
    NONE("No Suit"),
    DARK_BLAZER_TIE("Black Suit + Tie"),
    NAVY_SUIT_SHIRT("Navy Coat"),
    WHITE_COLLAR("White Collar"),
    WOMENS_FORMAL("Women's Blazer")
}

enum class PrintPaperPreset(
    val label: String,
    val widthIn: Float,
    val heightIn: Float,
    val dpi: Int = 300
) {
    PAPER_4X6("4×6 in", 4.0f, 6.0f, 300),
    PAPER_5X7("5×7 in", 5.0f, 7.0f, 300),
    PAPER_A4("A4", 8.2677f, 11.6929f, 300),
    CUSTOM_GRID("Custom Grid", 4.0f, 6.0f, 300);

    val widthPx: Int get() = (widthIn * dpi).roundToInt()
    val heightPx: Int get() = (heightIn * dpi).roundToInt()
}

data class PassportCropTransform(
    val zoom: Float = 1.0f,
    val panXNorm: Float = 0f,
    val panYNorm: Float = 0f,
    val rotationDeg: Float = 0f
)

data class PassportEditConfig(
    val preset: PassportPreset = PassportPresetsCatalog.presets.first(),
    val customUnit: PassportUnit = PassportUnit.MM,
    val customWidthInput: Float = 35f,
    val customHeightInput: Float = 45f,
    val customDpi: Int = 300,
    val cropTransform: PassportCropTransform = PassportCropTransform(),
    val bgSwatch: PassportBgSwatch = PassportBgSwatch.WHITE,
    val customBgArgb: Int = AndroidColor.WHITE,
    val bgEdgeSoftness: Float = 0.35f,
    val suitStyle: FormalSuitStyle = FormalSuitStyle.NONE,
    val suitOffsetXNorm: Float = 0f,
    val suitOffsetYNorm: Float = 0.24f,
    val suitScale: Float = 1.0f,
    val brightness: Float = 0f,      // -0.4..0.4
    val contrast: Float = 1.0f,      // 0.6..1.5
    val warmth: Float = 0f,          // -0.4..0.4
    val sharpness: Float = 0.15f,    // 0..1
    val bwSignatureInk: Boolean = false,
    val includeNameDateStrip: Boolean = false,
    val personNameText: String = "",
    val photoDateText: String = "",
    val drawCutBorder: Boolean = true,
    val outputFormat: ExtenderOutputFormat = ExtenderOutputFormat.JPG,
    val jpgQuality: Int = 94,
    val targetKbLimit: Int? = null
) {
    fun effectiveDpi(): Int = if (preset.id == "custom_size") customDpi.coerceIn(72, 600) else preset.dpi

    fun effectiveWidthMm(): Float {
        if (preset.id != "custom_size") return preset.widthMm
        return PassportPresetsCatalog.convertToMm(customWidthInput, customUnit, effectiveDpi())
    }

    fun effectiveHeightMm(): Float {
        if (preset.id != "custom_size") return preset.heightMm
        return PassportPresetsCatalog.convertToMm(customHeightInput, customUnit, effectiveDpi())
    }

    fun targetPixelSize(): Pair<Int, Int> {
        val dpi = effectiveDpi()
        if (preset.id == "custom_size" && customUnit == PassportUnit.PX) {
            return customWidthInput.roundToInt().coerceIn(64, 4096) to
                customHeightInput.roundToInt().coerceIn(64, 4096)
        }
        val pxW = ((effectiveWidthMm() / 25.4f) * dpi).roundToInt().coerceIn(64, 4096)
        val pxH = ((effectiveHeightMm() / 25.4f) * dpi).roundToInt().coerceIn(64, 4096)
        return pxW to pxH
    }
}

data class PassportCustomerSlot(
    val id: String,
    val label: String,
    val photoBitmap: Bitmap,
    val copies: Int = 6,
    val widthMm: Float = 35f,
    val heightMm: Float = 45f
)
