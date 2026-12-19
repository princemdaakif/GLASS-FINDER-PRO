package com.glassfinderpro.aakif

import androidx.compose.runtime.Immutable

/**
 * Spare-part categories supported by **Parts & Display Combo** in Glass Finder by AAKIF.
 * Provides short, high-recall Google Search AI Mode prompts plus part-code lookup phrases.
 */
@Immutable
enum class SparePartType(
    val label: String,
    val shortLabel: String,
    val groupTitle: String,
    val promptPhrase: String,
    val exampleHint: String
) {
    DISPLAY(
        label = "Display",
        shortLabel = "display combo",
        groupTitle = "Combo / Display Group",
        promptPhrase = "universal compatible display combo folder models list India only bullet list model names no extra text",
        exampleHint = "OPPO A3X"
    ),
    BATTERY(
        label = "Battery",
        shortLabel = "battery",
        groupTitle = "Battery Group",
        promptPhrase = "battery model code and compatible phone models list India bullet list no extra text",
        exampleHint = "Vivo T3x"
    ),
    CC_BOARD(
        label = "CC Board",
        shortLabel = "charging board",
        groupTitle = "CC / Charging Board Group",
        promptPhrase = "charging board CC board compatible models list India bullet list no extra text",
        exampleHint = "Redmi Note 13"
    ),
    MIDDLE_FRAME(
        label = "Middle Frame",
        shortLabel = "middle frame",
        groupTitle = "Middle Frame Group",
        promptPhrase = "middle frame housing compatible models list India bullet list no extra text",
        exampleHint = "Realme C55"
    ),
    SIM_TRAY(
        label = "SIM Tray",
        shortLabel = "SIM tray",
        groupTitle = "SIM Tray Group",
        promptPhrase = "SIM tray compatible models list India bullet list no extra text",
        exampleHint = "Samsung A14 5G"
    ),
    RINGER(
        label = "Ringer",
        shortLabel = "ringer",
        groupTitle = "Ringer / Buzzer Group",
        promptPhrase = "ringer loudspeaker compatible models list India bullet list no extra text",
        exampleHint = "Vivo Y28"
    ),
    SPEAKER(
        label = "Speaker",
        shortLabel = "ear speaker",
        groupTitle = "Ear Speaker Group",
        promptPhrase = "ear speaker earpiece compatible models list India bullet list no extra text",
        exampleHint = "OPPO A59"
    ),
    BACK_PANEL(
        label = "Back Panel",
        shortLabel = "back panel",
        groupTitle = "Back Glass / Panel Group",
        promptPhrase = "back panel rear cover compatible models list India bullet list no extra text",
        exampleHint = "OnePlus Nord CE 3 Lite"
    ),
    CAMERA_GLASS(
        label = "Cam Glass",
        shortLabel = "camera lens glass",
        groupTitle = "Camera Glass Group",
        promptPhrase = "camera lens glass compatible models list India bullet list no extra text",
        exampleHint = "Redmi 12 5G"
    ),
    POWER_FLEX(
        label = "Flex",
        shortLabel = "power volume flex",
        groupTitle = "Power / Vol Flex Group",
        promptPhrase = "power volume button flex compatible models list India bullet list no extra text",
        exampleHint = "Realme Narzo 60"
    );

    fun placeholderText(): String = "Search $label for $exampleHint"

    fun buildQueryPrompt(model: String): String = "\"$model\" $promptPhrase"

    fun buildCodeLookupPrompt(code: String): String =
        "\"$code\" $shortLabel compatible phone models list India bullet list no extra text"

    companion object {
        fun fromStoredKey(raw: String?): SparePartType {
            val clean = raw?.trim()?.uppercase().orEmpty()
            entries.firstOrNull { it.name == clean }?.let { return it }
            return when (clean) {
                "DISPLAY_COMBO", "TOUCH_GLASS" -> DISPLAY
                "CHARGING_BOARD" -> CC_BOARD
                else -> DISPLAY
            }
        }
    }
}
