package com.glassfinderpro.aakif

import androidx.compose.runtime.Immutable

/**
 * Spare-part categories supported by **Parts & Display Combo** in Glass Finder by AAKIF.
 * Provides high-recall Google Search AI Mode prompts that surface OEM, aftermarket, and
 * universal cross-compatible models across India and Global markets, plus 2-step code lookups.
 */
@Immutable
enum class SparePartType(
    val label: String,
    val shortLabel: String,
    val groupTitle: String,
    val partTerms: String,
    val promptPhrase: String,
    val exampleHint: String
) {
    DISPLAY(
        label = "Display",
        shortLabel = "display combo",
        groupTitle = "Combo / Display Group",
        partTerms = "LCD/OLED display combo folder",
        promptPhrase = "universal compatible display combo folder models list — include OEM, aftermarket, loose/without-frame, India and global shared models",
        exampleHint = "Vivo T2 Pro"
    ),
    BATTERY(
        label = "Battery",
        shortLabel = "battery",
        groupTitle = "Battery Group",
        partTerms = "internal battery cell & code",
        promptPhrase = "battery model code and compatible phone models list — include OEM and aftermarket universal replacement batteries (India and global)",
        exampleHint = "Vivo T3x"
    ),
    CC_BOARD(
        label = "CC Board",
        shortLabel = "charging board",
        groupTitle = "CC / Charging Board Group",
        partTerms = "charging connector CC sub-board PCB",
        promptPhrase = "charging board CC board sub-PCB compatible phone models list — include OEM and aftermarket universal matching models (India and global)",
        exampleHint = "Redmi Note 13"
    ),
    MIDDLE_FRAME(
        label = "Middle Frame",
        shortLabel = "middle frame",
        groupTitle = "Middle Frame Group",
        partTerms = "middle frame housing chassis",
        promptPhrase = "middle frame housing chassis compatible phone models list — include OEM and aftermarket fitting models (India and global)",
        exampleHint = "Realme C55"
    ),
    SIM_TRAY(
        label = "SIM Tray",
        shortLabel = "SIM tray",
        groupTitle = "SIM Tray Group",
        partTerms = "SIM card tray holder",
        promptPhrase = "SIM tray holder compatible phone models list — include OEM and aftermarket matching models (India and global)",
        exampleHint = "Samsung A14 5G"
    ),
    RINGER(
        label = "Ringer",
        shortLabel = "ringer",
        groupTitle = "Ringer / Buzzer Group",
        partTerms = "ringer loudspeaker buzzer box",
        promptPhrase = "ringer loudspeaker buzzer box compatible phone models list — include OEM and aftermarket matching models (India and global)",
        exampleHint = "Vivo Y28"
    ),
    SPEAKER(
        label = "Speaker",
        shortLabel = "ear speaker",
        groupTitle = "Ear Speaker Group",
        partTerms = "ear speaker earpiece receiver",
        promptPhrase = "ear speaker earpiece receiver compatible phone models list — include OEM and aftermarket matching models (India and global)",
        exampleHint = "OPPO A59"
    ),
    BACK_PANEL(
        label = "Back Panel",
        shortLabel = "back panel",
        groupTitle = "Back Glass / Panel Group",
        partTerms = "back panel rear glass cover",
        promptPhrase = "back panel rear glass door compatible phone models list — include OEM and aftermarket matching models (India and global)",
        exampleHint = "OnePlus Nord CE 3 Lite"
    ),
    CAMERA_GLASS(
        label = "Cam Glass",
        shortLabel = "camera lens glass",
        groupTitle = "Camera Glass Group",
        partTerms = "rear camera lens glass frame",
        promptPhrase = "camera lens glass frame compatible phone models list — include OEM and aftermarket matching models (India and global)",
        exampleHint = "Redmi 12 5G"
    ),
    POWER_FLEX(
        label = "Flex",
        shortLabel = "power volume flex",
        groupTitle = "Power / Vol Flex Group",
        partTerms = "power volume button flex strip",
        promptPhrase = "power volume button flex strip compatible phone models list — include OEM and aftermarket matching models (India and global)",
        exampleHint = "Realme Narzo 60"
    );

    fun placeholderText(): String = "Search $label for $exampleHint"

    fun buildQueryPrompt(model: String): String = "\"$model\" $promptPhrase"

    fun buildCodeLookupPrompt(code: String): String =
        "\"$code\" $label compatible OEM and aftermarket phone models list India and global"

    fun buildCodePivotPrompt(code: String): String =
        "\"$code\" $shortLabel compatible OEM and aftermarket phone models complete list India and global"

    fun buildSearchPrompts(model: String): List<String> = buildSearchPrompts(model, this)

    companion object {
        fun buildSearchPrompts(model: String, part: SparePartType): List<String> {
            val clean = model.trim()
            return listOf(
                "\"$clean\" exact OEM and service-pack compatible ${part.partTerms} models list India and global — group by Direct Drop-In Matches as Brand Series: Model1, Model2",
                "\"$clean\" universal aftermarket loose ${part.partTerms} compatibility chart models list used in India wholesale (Universal Display, ComboDekho, aftermarket catalogs) — list ALL matching models",
                "\"$clean\" shared cross-brand compatible ${part.partTerms} phone models across Vivo, iQOO, OPPO, Realme, OnePlus, Redmi, POCO, Xiaomi, Samsung, Motorola, Infinix, Tecno, itel",
                "\"$clean\" ${part.partTerms} OEM part code, chassis code, China/global rebrand names, and release-year variants sharing the exact same ${part.shortLabel}",
                "\"$clean\" complete master list of ALL remaining ${part.partTerms} compatible models not to miss — include every sub-variant (s, e, t, i, a, g, c, x, Pro, Plus, 4G, 5G) grouped as 1. Direct Drop-In 2. Universal Aftermarket 3. Extended Verify IC"
            )
        }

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
