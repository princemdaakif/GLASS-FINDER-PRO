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

@Immutable
data class PromptStep(
    val index: Int,
    val label: String,
    val prompt: String,
    val defaultTierTag: String? = null,
    val isSiteFallback: Boolean = false,
    val isCodePivot: Boolean = false,
    val pivotCode: String? = null
)

/**
 * Spare-part & protective-cover categories supported by **Glass Finder** (*Developed by Mohammed Aakif*).
 * Provides concise, high-recall Google Search AI Mode prompts that surface OEM, aftermarket, and
 * universal cross-compatible models across India and Global markets, plus dynamic code-pivot lookups.
 */
@Immutable
enum class SparePartType(
    val label: String,
    val shortLabel: String,
    val shortQueryTerm: String,
    val groupTitle: String,
    val partTerms: String,
    val promptPhrase: String,
    val exampleHint: String,
    val group: PartGroup = PartGroup.SPARE_PART
) {
    DISPLAY(
        label = "Display",
        shortLabel = "display combo",
        shortQueryTerm = "display",
        groupTitle = "Combo / Display Group",
        partTerms = "LCD/OLED display combo folder",
        promptPhrase = "universal compatible display combo folder models list — include OEM, aftermarket, loose/without-frame, India and global shared models",
        exampleHint = "phone model"
    ),
    BATTERY(
        label = "Battery",
        shortLabel = "battery",
        shortQueryTerm = "battery",
        groupTitle = "Battery Group",
        partTerms = "internal battery cell & code",
        promptPhrase = "battery model code and compatible phone models list — include OEM and aftermarket universal replacement batteries (India and global)",
        exampleHint = "phone model"
    ),
    CC_BOARD(
        label = "CC Board",
        shortLabel = "charging board",
        shortQueryTerm = "charging board CC board",
        groupTitle = "CC / Charging Board Group",
        partTerms = "charging connector CC sub-board PCB",
        promptPhrase = "charging board CC board sub-PCB compatible phone models list — include OEM and aftermarket universal matching models (India and global)",
        exampleHint = "phone model"
    ),
    MIDDLE_FRAME(
        label = "Middle Frame",
        shortLabel = "middle frame",
        shortQueryTerm = "middle frame housing",
        groupTitle = "Middle Frame Group",
        partTerms = "middle frame housing chassis",
        promptPhrase = "middle frame housing chassis compatible phone models list — include OEM and aftermarket fitting models (India and global)",
        exampleHint = "phone model"
    ),
    SIM_TRAY(
        label = "SIM Tray",
        shortLabel = "SIM tray",
        shortQueryTerm = "SIM tray",
        groupTitle = "SIM Tray Group",
        partTerms = "SIM card tray holder",
        promptPhrase = "SIM tray holder compatible phone models list — include OEM and aftermarket matching models (India and global)",
        exampleHint = "phone model"
    ),
    RINGER(
        label = "Ringer",
        shortLabel = "ringer",
        shortQueryTerm = "ringer loudspeaker",
        groupTitle = "Ringer / Buzzer Group",
        partTerms = "ringer loudspeaker buzzer box",
        promptPhrase = "ringer loudspeaker buzzer box compatible phone models list — include OEM and aftermarket matching models (India and global)",
        exampleHint = "phone model"
    ),
    SPEAKER(
        label = "Speaker",
        shortLabel = "ear speaker",
        shortQueryTerm = "ear speaker",
        groupTitle = "Ear Speaker Group",
        partTerms = "ear speaker earpiece receiver",
        promptPhrase = "ear speaker earpiece receiver compatible phone models list — include OEM and aftermarket matching models (India and global)",
        exampleHint = "phone model"
    ),
    BACK_PANEL(
        label = "Back Panel",
        shortLabel = "back panel",
        shortQueryTerm = "back panel",
        groupTitle = "Back Glass / Panel Group",
        partTerms = "back panel rear glass cover",
        promptPhrase = "back panel rear glass door compatible phone models list — include OEM and aftermarket matching models (India and global)",
        exampleHint = "phone model"
    ),
    CAMERA_GLASS(
        label = "Cam Glass",
        shortLabel = "camera lens glass",
        shortQueryTerm = "camera lens glass",
        groupTitle = "Camera Glass Group",
        partTerms = "rear camera lens glass frame",
        promptPhrase = "camera lens glass frame compatible phone models list — include OEM and aftermarket matching models (India and global)",
        exampleHint = "phone model"
    ),
    POWER_FLEX(
        label = "Flex",
        shortLabel = "power volume flex",
        shortQueryTerm = "power volume flex",
        groupTitle = "Power / Vol Flex Group",
        partTerms = "power volume button flex strip",
        promptPhrase = "power volume button flex strip compatible phone models list — include OEM and aftermarket matching models (India and global)",
        exampleHint = "phone model"
    ),
    BACK_COVER(
        label = "Back Cover",
        shortLabel = "back cover",
        shortQueryTerm = "back cover",
        groupTitle = "Back Cover Group",
        partTerms = "back cover TPU silicone matte hard case pouch",
        promptPhrase = "universal compatible back cover TPU silicone matte hard case pouch phone models list — include exact body fits and online wholesaler cross-matches",
        exampleHint = "phone model",
        group = PartGroup.COVER
    ),
    FLIP_COVER(
        label = "Flip Cover",
        shortLabel = "flip cover",
        shortQueryTerm = "flip cover",
        groupTitle = "Flip Cover Group",
        partTerms = "flip cover wallet book magnetic flap case",
        promptPhrase = "universal compatible flip cover wallet book magnetic flap case phone models list — include exact body fits and online wholesaler cross-matches",
        exampleHint = "phone model",
        group = PartGroup.COVER
    );

    val isCover: Boolean
        get() = group == PartGroup.COVER

    fun placeholderText(): String = "Search $label for any $exampleHint"

    fun actionButtonText(): String = "Find Compatible $label"

    fun buildQueryPrompt(model: String): String = "\"$model\" $promptPhrase"

    fun buildCodeLookupPrompt(code: String): String =
        "\"$code\" $label compatible OEM and aftermarket phone models list India and global"

    fun buildCodePivotPrompt(code: String): String =
        "${code.trim()} $shortQueryTerm compatible phone models list"

    fun buildSearchPrompts(model: String): List<String> = buildSearchPrompts(model, this)

    companion object {
        val sparePartEntries: List<SparePartType>
            get() = entries.filter { it.group == PartGroup.SPARE_PART }

        val coverEntries: List<SparePartType>
            get() = entries.filter { it.group == PartGroup.COVER }

        /**
         * Universal short 8-prompt max-recall ladder (Steps 1–7 always run; Step 8 runs
         * automatically when merged models `< 8`). Up to 2 dynamic OEM code-pivot steps (9–10)
         * are appended at runtime via [buildCodePivotStep] whenever OEM/part codes are found.
         */
        fun buildMaxRecallPrompts(model: String, part: SparePartType): List<PromptStep> {
            val clean = model.trim()
            val term = part.shortQueryTerm
            val catalogPrompt = if (part.isCover) {
                "$clean $term compatible models mobilepartsfinder combodekho flipkart amazon meesho"
            } else {
                "$clean $term compatibility universaldisplay combodekho mobilepartsfinder proglide"
            }
            val siteFallbackPrompt = if (part.isCover) {
                "site:mobilepartsfinder.com OR site:combodekho.com OR site:proglide.in \"$clean\" $term"
            } else {
                "site:universaldisplay.in OR site:combodekho.com OR site:mobilepartsfinder.com OR site:proglide.in \"$clean\" $term"
            }
            return listOf(
                // Step 1 (PROVEN WINNER — shortest query, highest recall!)
                PromptStep(
                    index = 0,
                    label = "Quick Exact",
                    prompt = "$clean $term",
                    defaultTierTag = "Direct"
                ),
                // Step 2 (Clean bulleted list without prose)
                PromptStep(
                    index = 1,
                    label = "Clean List",
                    prompt = "$clean Matching $term list without extra message",
                    defaultTierTag = "Direct"
                ),
                // Step 3 (Exact OEM part code discovery)
                PromptStep(
                    index = 2,
                    label = "OEM Part Codes",
                    prompt = "$clean $term model code part number compatible models",
                    defaultTierTag = if (part.isCover) "Verify Cutout" else "Verify IC"
                ),
                // Step 4 (India wholesale / aftermarket compatibility charts)
                PromptStep(
                    index = 3,
                    label = "Universal / Aftermarket",
                    prompt = "$clean universal aftermarket $term compatible models list India",
                    defaultTierTag = "Universal"
                ),
                // Step 5 (All cross-brand sibling & unrelated brands)
                PromptStep(
                    index = 4,
                    label = "All Cross-Brand",
                    prompt = "$clean cross brand compatible $term models other brands list",
                    defaultTierTag = "Universal"
                ),
                // Step 6 (Spare parts catalog databases)
                PromptStep(
                    index = 5,
                    label = "Catalog Databases",
                    prompt = catalogPrompt,
                    defaultTierTag = null
                ),
                // Step 7 (All series, China/global rebrands & suffix variants)
                PromptStep(
                    index = 6,
                    label = "All Variants",
                    prompt = "$clean all matching $term models 4G 5G Pro Plus s e t i a China global",
                    defaultTierTag = null
                ),
                // Step 8 (Site search fallback when < 8 models found)
                PromptStep(
                    index = 7,
                    label = "Site Search",
                    prompt = siteFallbackPrompt,
                    defaultTierTag = null,
                    isSiteFallback = true
                )
            )
        }

        fun buildCodePivotStep(code: String, part: SparePartType, index: Int): PromptStep {
            val cleanCode = code.trim().uppercase()
            return PromptStep(
                index = index,
                label = "Code Pivot ($cleanCode)",
                prompt = part.buildCodePivotPrompt(cleanCode),
                defaultTierTag = "Direct",
                isCodePivot = true,
                pivotCode = cleanCode
            )
        }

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
