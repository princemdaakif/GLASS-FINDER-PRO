package com.glassfinderpro.aakif

import androidx.compose.runtime.Immutable

/**
 * Spare-part categories supported by **Parts & Display Combo** in Glass Finder by AAKIF.
 * Ordered with the primary technician lookup parts first.
 */
@Immutable
enum class SparePartType(
    val label: String,
    val groupTitle: String,
    val promptPhrase: String,
    val exampleHint: String
) {
    DISPLAY(
        label = "Display",
        groupTitle = "Combo / Display Group",
        promptPhrase = "aftermarket LCD/OLED display combo (folder)",
        exampleHint = "OPPO A3X"
    ),
    BATTERY(
        label = "Battery",
        groupTitle = "Battery Group",
        promptPhrase = "internal mobile battery (same capacity, dimensions & flex connector)",
        exampleHint = "Vivo T3x"
    ),
    CC_BOARD(
        label = "CC Board",
        groupTitle = "CC / Charging Board Group",
        promptPhrase = "charging connector sub-board (CC board / charging PCB)",
        exampleHint = "Redmi Note 13"
    ),
    MIDDLE_FRAME(
        label = "Middle Frame",
        groupTitle = "Middle Frame Group",
        promptPhrase = "middle frame / housing chassis ring",
        exampleHint = "Realme C55"
    ),
    SIM_TRAY(
        label = "SIM Tray",
        groupTitle = "SIM Tray Group",
        promptPhrase = "SIM card tray / holder",
        exampleHint = "Samsung A14 5G"
    ),
    RINGER(
        label = "Ringer",
        groupTitle = "Ringer / Buzzer Group",
        promptPhrase = "ringer module / loudspeaker buzzer box",
        exampleHint = "Vivo Y28"
    ),
    SPEAKER(
        label = "Speaker",
        groupTitle = "Ear Speaker Group",
        promptPhrase = "ear speaker / earpiece receiver",
        exampleHint = "OPPO A59"
    ),
    BACK_PANEL(
        label = "Back Panel",
        groupTitle = "Back Glass / Panel Group",
        promptPhrase = "back panel / rear battery door cover",
        exampleHint = "OnePlus Nord CE 3 Lite"
    ),
    CAMERA_GLASS(
        label = "Cam Glass",
        groupTitle = "Camera Glass Group",
        promptPhrase = "rear camera lens glass frame",
        exampleHint = "Redmi 12 5G"
    ),
    POWER_FLEX(
        label = "Flex",
        groupTitle = "Power / Vol Flex Group",
        promptPhrase = "power on-off & volume side button flex strip",
        exampleHint = "Realme Narzo 60"
    );

    fun placeholderText(): String = "Search $label for $exampleHint"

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
