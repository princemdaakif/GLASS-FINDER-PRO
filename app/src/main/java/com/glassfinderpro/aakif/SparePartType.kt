package com.glassfinderpro.aakif

import androidx.compose.runtime.Immutable

/**
 * Logical grouping separating workshop **Spare Parts** from protective **Covers**
 * so both share the exact same 5× pooled AI Mode engine with isolated caches and History tabs.
 */
@Immutable
enum class PartGroup {
    SPARE_PART,
    COVER
}

/**
 * Spare-part & protective-cover categories supported by **Glass Finder** (*Developed by Mohammed Aakif*).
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
    val exampleHint: String,
    val group: PartGroup = PartGroup.SPARE_PART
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
    ),
    BACK_COVER(
        label = "Back Cover",
        shortLabel = "back cover",
        groupTitle = "Back Cover Group",
        partTerms = "back cover TPU silicone matte hard case pouch",
        promptPhrase = "universal compatible back cover TPU silicone matte hard case pouch phone models list — include exact body fits and online wholesaler cross-matches",
        exampleHint = "Vivo T2 Pro",
        group = PartGroup.COVER
    ),
    FLIP_COVER(
        label = "Flip Cover",
        shortLabel = "flip cover",
        groupTitle = "Flip Cover Group",
        partTerms = "flip cover wallet book magnetic flap case",
        promptPhrase = "universal compatible flip cover wallet book magnetic flap case phone models list — include exact body fits and online wholesaler cross-matches",
        exampleHint = "Vivo T2 Pro",
        group = PartGroup.COVER
    );

    val isCover: Boolean
        get() = group == PartGroup.COVER

    fun placeholderText(): String = "Search $label for $exampleHint"

    fun actionButtonText(): String = "Find Compatible $label"

    fun buildQueryPrompt(model: String): String = "\"$model\" $promptPhrase"

    fun buildCodeLookupPrompt(code: String): String =
        "\"$code\" $label compatible OEM and aftermarket phone models list India and global"

    fun buildCodePivotPrompt(code: String): String =
        "\"$code\" $shortLabel compatible OEM and aftermarket phone models list India and global"

    fun buildSearchPrompts(model: String): List<String> = buildSearchPrompts(model, this)

    companion object {
        val sparePartEntries: List<SparePartType>
            get() = entries.filter { it.group == PartGroup.SPARE_PART }

        val coverEntries: List<SparePartType>
            get() = entries.filter { it.group == PartGroup.COVER }

        fun buildSearchPrompts(model: String, part: SparePartType): List<String> {
            val clean = model.trim()
            if (part.group == PartGroup.COVER) {
                return listOf(
                    "\"$clean\" exact same body dimensions, camera cutout and button placement compatible ${part.partTerms} phone models list (cross-check GSMArena, Smartprix, Kimovil, DeviceSpecifications) across ALL brands including unrelated OEMs — group as Brand Series: Model1, Model2",
                    "\"$clean\" universal ${part.partTerms} compatibility chart used by Indian wholesalers and Flipkart, Amazon, Meesho, Snapdeal, ShopClues fits-also listings — include ALL same-brand and cross-brand matches",
                    "\"$clean\" unrelated cross-brand rebranded and twin phones sharing the same ${part.partTerms} across Vivo, iQOO, OPPO, Realme, OnePlus, Redmi, POCO, Xiaomi, Samsung, Motorola, Moto, Lenovo, Infinix, Tecno, itel, Nokia, HMD, ZTE, Nubia, TCL",
                    "\"$clean\" global and China rebrand names, carrier editions, year variants, and 4G vs 5G body twins (including Lenovo, Moto, Motorola, ZTE, Nubia, HMD, TCL) sharing identical outer dimensions (mm) for ${part.partTerms}",
                    "\"$clean\" complete master list of ALL remaining ${part.partTerms} compatible models not to miss (include every s, e, t, i, a, g, c, x, Standard, [G], Pro, Plus, 4G, 5G sub-variant across all brands) grouped as 1. Direct Body Fit 2. Universal Case Listing 3. Verify Cutout"
                )
            }
            return listOf(
                "\"$clean\" direct OEM service-pack compatible ${part.partTerms} models India and global (cross-check Maxbhi, UniversalDisplay, ComboDekho, SparesIndia, GSMArena, Smartprix) across ALL brands including unrelated OEMs as Brand Series: Model1, Model2",
                "\"$clean\" universal aftermarket loose ${part.partTerms} compatibility chart models India wholesale (check MobileSentrix, Sunsky, AliExpress, repair forums, wholesaler sheets — same screen/body/part across different brands)",
                "\"$clean\" shared sibling and unrelated cross-brand ${part.partTerms} twin models across Vivo, iQOO, OPPO, Realme, OnePlus, Redmi, POCO, Xiaomi, Samsung, Motorola, Moto, Lenovo, Infinix, Tecno, itel, Nokia, HMD, ZTE, Nubia, TCL",
                "\"$clean\" ${part.partTerms} OEM part code, chassis code, China/global rebrands and release-year variants (including Lenovo, Moto, Motorola, ZTE, Nubia, HMD, TCL — cite aggregator/teardown databases)",
                "\"$clean\" all remaining ${part.partTerms} sub-variants (s/e/t/i/a/g/c/x/Standard/[G]/Pro/Plus/4G/5G) across all brands grouped as 1. Direct 2. Universal 3. Verify IC"
            )
        }

        fun fromStoredKey(raw: String?): SparePartType {
            val clean = raw?.trim()?.uppercase().orEmpty()
            entries.firstOrNull { it.name == clean }?.let { return it }
            return when (clean) {
                "DISPLAY_COMBO", "TOUCH_GLASS" -> DISPLAY
                "CHARGING_BOARD" -> CC_BOARD
                "CASE", "PHONE_CASE", "TPU_COVER" -> BACK_COVER
                "WALLET_COVER", "BOOK_COVER" -> FLIP_COVER
                else -> DISPLAY
            }
        }
    }
}
