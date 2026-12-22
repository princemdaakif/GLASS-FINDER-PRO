package com.glassfinderpro.aakif

import java.util.Locale

/**
 * Pure Kotlin 6-stage universal parser that extracts clean, deduplicated cross-compatible phone
 * model lists, real section metadata (`marketTag`, `fitTag`, `variantNote`), standalone OEM /
 * chassis / battery / board codes (`partCodes`), and concise technical fitment notes from Google
 * Search AI Mode (`udm=50`) DOM bullets and text across ALL smartphone brands.
 *
 * Pipeline stages:
 * 1. Separate code-list bullets into `partCodes` BEFORE prose/keyword filtering.
 * 2. Strip trailing explanatory prose parentheticals into `variantNote` FIRST (preserving only
 *    short hardware/region/network/code tags like `(4G / 5G)`, `(India)`, `(V2321)`).
 * 3. Split outside-parenthesis multi-model bullets on `/`, `|`, and `,`.
 * 4. Inherit brand and series prefixes generically across all brands (plus master-model fallback).
 * 5. Reject noise strictly on cleaned chunks and deduplicate variants safely (`Pro+` ↔ `Pro Plus`,
 *    bare ↔ `5G`, while keeping `V50` ≠ `V50e`, `A3` ≠ `A3x` ≠ `A3s`, `4G` ≠ `5G` separate).
 */
@androidx.compose.runtime.Immutable
enum class FitmentTier(val rank: Int, val label: String) {
    DIRECT(3, "Direct"),
    UNIVERSAL(2, "Universal"),
    VERIFY(1, "Verify IC");

    companion object {
        fun fromTierTag(raw: String?, isCoverPart: Boolean = false): FitmentTier {
            val lower = raw?.trim()?.lowercase(Locale.US).orEmpty()
            return when {
                lower.contains("direct") -> DIRECT
                lower.contains("universal") -> UNIVERSAL
                lower.contains("verify") -> VERIFY
                isCoverPart -> VERIFY
                else -> VERIFY
            }
        }
    }
}

@androidx.compose.runtime.Immutable
data class NormalizedDeviceMatch(
    val displayModel: String,
    val lookupSlug: String,
    val dedupKey: String,
    val brand: String,
    val canonicalBrand: String,
    val crossBrandRelation: CrossBrandRelation,
    val tier: FitmentTier,
    val hitCount: Int = 1,
    val sources: List<String> = emptyList()
) {
    fun toCompatibleComboModel(isCoverPart: Boolean = false): CompatibleComboModel =
        CompatibleComboModel(
            name = displayModel,
            confidence = if (tier == FitmentTier.DIRECT) ComboConfidence.SAME_CODE else ComboConfidence.VERIFY_FLEX,
            tierTag = when (tier) {
                FitmentTier.DIRECT -> "Direct"
                FitmentTier.UNIVERSAL -> "Universal"
                FitmentTier.VERIFY -> if (isCoverPart) "Verify Cutout" else "Verify IC"
            },
            hitCount = hitCount,
            canonicalBrand = canonicalBrand,
            crossBrandRelation = crossBrandRelation
        )
}

@androidx.compose.runtime.Immutable
data class NormalizedPartSchema(
    val masterModel: String,
    val models: List<NormalizedDeviceMatch> = emptyList(),
    val partCodes: List<String> = emptyList(),
    val sources: List<String> = emptyList(),
    val notes: List<String> = emptyList()
)

object DisplayComboParser {

    // --- All Regex instances compiled ONCE at top level ---
    private val NON_ALNUM_SPACE = Regex("[^A-Za-z0-9+()\\-/ ]+")
    private val MULTI_SPACE = Regex("\\s+")
    private val LEADING_BULLET_REGEX = Regex("""^(?:[•\-*▪▸→·]\s*|\d{1,2}[.)]\s+)+""")
    private val TEXT_BULLET_PREFIX_REGEX = Regex("""^(?:[•\-*▪▸→·]|\d{1,2}[.)])\s+""")
    private val LEADING_COMPAT_PHRASE_REGEX = Regex(
        """(?i)^(?:compatible\s+with|also\s+fits|fits|same\s+as|shares\s+with|matches|works\s+with|direct\s+fit\s+for)\s+"""
    )
    private val BOLD_WRAP_REGEX = Regex("""^\*\*(.*?)\*\*$""")
    private val TRAILING_DOMAIN_REGEX = Regex("""\s+[a-z0-9.-]+\.(?:in|com|net|org|co\.in)(?:\s*\+\d+)?\s*$""", RegexOption.IGNORE_CASE)
    private val BARE_DOMAIN_REGEX = Regex("""^[a-z0-9.-]+\.(?:in|com|net|org|co\.in)$""", RegexOption.IGNORE_CASE)
    private val BARE_NUMBER_REGEX = Regex("""^\d{2,5}$""")
    private val RATING_PAREN_REGEX = Regex("""\(\d+\.\d+\)""")
    private val MAH_VALUE_REGEX = Regex("""\b\d{3,5}\s*mah\b""", RegexOption.IGNORE_CASE)
    private val MM_VALUE_REGEX = Regex("""\b\d+(?:\.\d+)?\s*mm\b""", RegexOption.IGNORE_CASE)
    private val TRAILING_PAREN_REGEX = Regex("""\s*\(([^()]+)\)\s*$""")
    private val TRAILING_BRACKET_REGEX = Regex("""\s*(\[[A-Za-z0-9/\- ]{1,12}])\s*$""")
    private val INLINE_PAREN_REGEX = Regex("""\([^()]*\)""")
    private val TRAILING_NET_REGEX = Regex("""\b(4G|5G)\b\s*$""", RegexOption.IGNORE_CASE)
    private val PRO_PLUS_NORM_REGEX = Regex("""\bPRO\s+PLUS\b""", RegexOption.IGNORE_CASE)
    private val HARDWARE_CODE_PAREN_REGEX = Regex("""^[A-Za-z]{1,4}-?\d{3,5}[A-Za-z0-9]*$""")
    private val REGION_OR_CODE_PAREN_REGEX = Regex(
        """^(?:(?:india|indian|global|china|cn|in|eu|us|intl|international|asia)\s+)?(?:[A-Za-z]{1,4}-?\d{3,5}[A-Za-z0-9]*|(?:19|20)\d{2}|4G|5G|LTE)(?:\s*[/,&]\s*(?:[A-Za-z]{1,4}-?\d{3,5}[A-Za-z0-9]*|(?:19|20)\d{2}|4G|5G|LTE|India|Global|China|CN|IN))*$""",
        RegexOption.IGNORE_CASE
    )
    private val NETWORK_SLASH_PAREN_REGEX = Regex("""^(?:4G|5G|LTE)(?:\s*/\s*(?:4G|5G|LTE))+$""", RegexOption.IGNORE_CASE)
    private val REGION_VARIANT_PAREN_REGEX = Regex(
        """^(?:india|indian|global|china|cn|in|gl|eu|us|intl|international|asia|japan|japanese|jp)(?:\s+(?:variant|version|edition|model|region|rom|unit))?(?:\s*[/,&]\s*(?:india|indian|global|china|cn|in|gl|eu|us|intl|international|asia|4g|5g|lte))?$""",
        RegexOption.IGNORE_CASE
    )
    private val RELEASED_YEAR_REGEX = Regex("""\b(?:released|announced)\s+20\d{2}\b""", RegexOption.IGNORE_CASE)
    private val YEAR_PAREN_REGEX = Regex("""^(?:19|20)\d{2}$""")
    private val OEM_WORD_REGEX = Regex("""\b(oem|original)\b""", RegexOption.IGNORE_CASE)
    private val NON_ALPHA_REGEX = Regex("[^A-Za-z]")
    private val BARE_SERIES_NUM_START_REGEX = Regex("""^\d{1,3}[A-Za-z+]?(?:\s|$)""")
    private val SHORTHAND_MODEL_TOKEN_REGEX = Regex("""^[A-Za-z]{1,3}\d{1,4}[A-Za-z+]{0,3}(?:\s|$)""")
    private val ALPHANUM_CODE_SHAPE_REGEX = Regex("""^(?:B-[A-Z0-9]{2,4}|[A-Z]{2,4}-?[A-Z0-9]{2,11})$""")
    private val INNER_PROSE_WORDS_REGEX = Regex(
        """(?:\s+(?:uses|has|have|is|are|was|were|can|could|will|would|should|shares|features|comes|fits|works|listed|means|differs|requires|vs|vs\.)\s+|\b(?:database|databases|reference|references|service-center|service center)\b)""",
        RegexOption.IGNORE_CASE
    )
    private val LEADING_PROSE_WORDS = setOf(
        "the", "a", "an", "this", "these", "that", "those", "it", "in", "for", "with", "without",
        "on", "if", "when", "while", "most", "some", "many", "yes", "no", "not", "based", "here",
        "also", "note", "check", "verify", "always", "never", "however", "although", "full",
        "reference", "please", "sorry", "got", "do", "don't", "avoid", "ensure", "remember",
        "every", "each", "all", "both", "same", "other", "only", "using", "used", "since",
        "before", "after", "because", "though", "such", "just", "still", "even", "tier",
        "preference", "let"
    )
    private val COLON_PROSE_PREFIX_KEYWORDS = listOf(
        "with-frame", "without-frame", "without frame", "with frame", "important",
        "fitment", "check", "verify", "note", "warning", "rule", "tip", "flex code",
        "ic driver", "resolution", "full reference", "database", "sources", "chassis",
        "internal codes", "internal/chassis", "tier breakdown", "listed", "example",
        "if you", "why", "part code", "model code", "oem code", "aggregator"
    )
    private val REFERENCE_DB_MARKERS = listOf(
        "full reference database",
        "reference databases",
        "universal display and combodekho",
        "combodekho and universal display",
        "tier breakdown"
    )

    // Stage 1: Hardware / chassis / battery / CC board / OEM codes (100% universal, all brands)
    private val KNOWN_OEM_BATTERY_PART_CODE_REGEX = Regex(
        """\b(B-[A-Z0-9]{2,4}|BLPA\d{2,3}|BLPB\d{2,3}|BLP\d{3,4}[A-Z]?|BLP-\d{3}|BLT\d{3}|BL-\d{2}[A-Z]{2}|EB-B[A-Z0-9]{4,8}|HB\d{2}[A-Z0-9]{4,8}|HQ-\d{2,4}[A-Z]?|BM\d[A-Z0-9]{1,3}|BN\d{2,3}|BP\d[A-Z0-9]{1,3}|SB18[A-Z0-9]+|BA\d{3,4}|BB\d{2,3}|LIP\d{4}[A-Z]{0,4}|HE\d{3}|WT\d{3})\b"""
    )
    private val KNOWN_OEM_CC_BOARD_PART_CODE_REGEX = Regex(
        """\b(GH96-\d{5}[A-Z]?|GH82-\d{5}[A-Z]?|GH59-\d{5}[A-Z]?|SUB-?[A-Z0-9]{2,6}|FPC-?[A-Z0-9]{3,10}|PCB-?[A-Z0-9]{3,8}|CHG-?[A-Z0-9]{3,8}|SPB-?[A-Z0-9]{3,8}|CC-[A-Z0-9]{2,8}|USB-[A-Z0-9]{2,6}|[A-Z0-9]{3,8}-SUB)\b"""
    )
    private val MOTO_LENOVO_BATTERY_CODE_REGEX = Regex("""\b([A-Z]{2}\d{2})\b""")
    private val MOTO_LENOVO_BATTERY_CODE_EXACT = Regex("""^(?:JK|KZ|MC|NC|NE|NH|NT|PC|PG|QB|QS|LC|HG|GA|KE|KG|KS|PM)\d{2}$""")
    private val HARDWARE_PART_CODE_REGEX = Regex(
        """\b(B-[A-Z0-9]{2,4}|BLPA\d{2,3}|BLPB\d{2,3}|BLP\d{3,4}[A-Z]?|BLP-\d{3}|BLT\d{3}|BL-\d{2}[A-Z]{2}|EB-B[A-Z0-9]{4,8}|HB\d{2}[A-Z0-9]{4,8}|HQ-\d{2,4}[A-Z]?|BM\d[A-Z0-9]{1,3}|BN\d{2,3}|BP\d[A-Z0-9]{1,3}|SB18[A-Z0-9]+|BA\d{3,4}|BB\d{2,3}|LIP\d{4}[A-Z]{0,4}|HE\d{3}|WT\d{3}|GH96-\d{5}[A-Z]?|GH82-\d{5}[A-Z]?|GH59-\d{5}[A-Z]?|SUB-?[A-Z0-9]{2,6}|FPC-?[A-Z0-9]{3,10}|PCB-?[A-Z0-9]{3,8}|CHG-?[A-Z0-9]{3,8}|SPB-?[A-Z0-9]{3,8}|CC-[A-Z0-9]{2,8}|USB-[A-Z0-9]{2,6}|[A-Z0-9]{3,8}-SUB|V\d{4}[A-Z]?|I\d{4}|CPH\d{4}|RMX\d{4}|SM-[A-Z]\d{3}[A-Z0-9]*|M\d{4}[A-Z0-9]+|2\d{3}[A-Z0-9]{4,6})\b"""
    )
    private val PART_CODE_REGEX = Regex("""\b(B-[A-Z0-9]{2,4}|[A-Z]{2,4}-?[A-Z0-9]{2,11})\b""")
    private val PHONE_MODEL_NUMBER_CODE = Regex("""^(?:CPH\d{4}|RMX\d{4}|SM-[A-Z]\d{3}[A-Z0-9]*|M\d{4}[A-Z0-9]{2,5}|V\d{4}[A-Z]?|I\d{4}|2\d{3}[A-Z0-9]{4,6})$""")

    private val CODE_LIST_KEYWORDS = listOf(
        "chassis", "internal", "code", "codes", "aggregator", "aggregators",
        "cited", "sku", "oem", "model number", "model numbers", "part code",
        "part codes", "board code", "battery code", "model code", "part number",
        "cell code", "sub-board", "sub board", "charging board", "fpc", "pcb"
    )
    private val BATTERY_CODE_LINE_KEYWORDS = listOf(
        "battery", "battery code", "battery model", "cell code", "oem battery",
        "model code", "part code", "part number", "oem code", "replacement battery"
    )
    private val EXPLICIT_CODE_LABEL_REGEX = Regex(
        """(?i)\b(?:model\s*(?:code|number|no\.?)|battery\s*(?:code|model|number|no\.?)|part\s*(?:code|number|no\.?)|oem\s*(?:code|number)|chassis\s*(?:code|number)|cell\s*code|board\s*(?:code|number)|sub[\s-]?board\s*(?:code|number)|fpc\s*code)\s*[:\-–]"""
    )

    // Generic shape filters replacing any hardcoded phone-model list
    private val KNOWN_BATTERY_CODE_PREFIX_REGEX = Regex(
        """^(?:B-[A-Z0-9]{2,4}|BLPA\d{2,3}|BLPB\d{2,3}|BLP\d{3,4}[A-Z]?|BLP-\d{3}|BLT\d{3}|BL-\d{2}[A-Z]{2}|EB-B[A-Z0-9]{4,8}|HB\d{2}[A-Z0-9]{4,8}|HQ-\d{2,4}[A-Z]?|BM\d[A-Z0-9]{1,3}|BN\d{2,3}|BP\d[A-Z0-9]{1,3}|SB18[A-Z0-9]+|BA\d{3,4}|BB\d{2,3}|LIP\d{4}[A-Z]{0,4}|HE\d{3}|WT\d{3})$"""
    )
    private val KNOWN_CC_BOARD_CODE_PREFIX_REGEX = Regex(
        """^(?:GH96-\d{5}[A-Z]?|GH82-\d{5}[A-Z]?|GH59-\d{5}[A-Z]?|SUB-?[A-Z0-9]{2,6}|FPC-?[A-Z0-9]{3,10}|PCB-?[A-Z0-9]{3,8}|CHG-?[A-Z0-9]{3,8}|SPB-?[A-Z0-9]{3,8}|CC-[A-Z0-9]{2,8}|USB-[A-Z0-9]{2,6}|[A-Z0-9]{3,8}-SUB)$"""
    )
    private val KNOWN_PART_CODE_PREFIX_REGEX = Regex(
        """^(?:B-[A-Z0-9]{2,4}|BLPA\d{2,3}|BLPB\d{2,3}|BLP\d{3,4}[A-Z]?|BLP-\d{3}|BLT\d{3}|BL-\d{2}[A-Z]{2}|EB-B[A-Z0-9]{4,8}|HB\d{2}[A-Z0-9]{4,8}|HQ-\d{2,4}[A-Z]?|BM\d[A-Z0-9]{1,3}|BN\d{2,3}|BP\d[A-Z0-9]{1,3}|SB18[A-Z0-9]+|BA\d{3,4}|BB\d{2,3}|LIP\d{4}[A-Z]{0,4}|HE\d{3}|WT\d{3}|GH96-\d{5}[A-Z]?|GH82-\d{5}[A-Z]?|GH59-\d{5}[A-Z]?|SUB-?[A-Z0-9]{2,6}|FPC-?[A-Z0-9]{3,10}|PCB-?[A-Z0-9]{3,8}|CHG-?[A-Z0-9]{3,8}|SPB-?[A-Z0-9]{3,8}|CC-[A-Z0-9]{2,8}|USB-[A-Z0-9]{2,6}|[A-Z0-9]{3,8}-SUB)$"""
    )
    private val GENERIC_MODEL_SHORTHAND_CODE_REGEX = Regex("""^(?:[A-Z]\d{1,3}[A-Z]?|\d{1,3}[RX]|20\d{2}|\d{2,4}(?:HZ|W|GB|MB|TB|MAH|MM))$""")
    private val IP_RATING_REGEX = Regex("""^IP\d{1,2}[A-Z]?$|^IP(?:X\d|\dX)[A-Z]?$""")
    private val SPEC_TOKEN_CODE_REGEX = Regex("""^(?:BT\d{1,2}|UFS\d{1,2}|LPDDR\dX?|DDR\dX?|LP\dX?|PD\d{2,3}W?|QC\d{1,2}|USB\d{1,2}|WIFI\d{1,2}|OS\d{1,2}|MIUI\d{1,2}|FHD\d*|HD\d*|MIL\d+[A-Z]?|STD\d+[A-Z]?|\d{2,5}MAH|\d{1,3}W|\d{2,3}HZ)$""")
    private val STRICT_MODEL_OR_HW_SKU_REGEX = Regex(
        """^(?:B-[A-Z0-9]{2,4}|BLPA\d{2,3}|BLPB\d{2,3}|BLP\d{3,4}[A-Z]?|BLP-\d{3}|BLT\d{3}|BL-\d{2}[A-Z]{2}|EB-B[A-Z0-9]{4,8}|HB\d{2}[A-Z0-9]{4,8}|HQ-\d{2,4}[A-Z]?|BM\d[A-Z0-9]{1,3}|BN\d{2,3}|BP\d[A-Z0-9]{1,3}|SB18[A-Z0-9]+|BA\d{3,4}|BB\d{2,3}|LIP\d{4}[A-Z]{0,4}|HE\d{3}|WT\d{3}|GH96-\d{5}[A-Z]?|GH82-\d{5}[A-Z]?|GH59-\d{5}[A-Z]?|SUB-?[A-Z0-9]{2,6}|FPC-?[A-Z0-9]{3,10}|PCB-?[A-Z0-9]{3,8}|CHG-?[A-Z0-9]{3,8}|SPB-?[A-Z0-9]{3,8}|CC-[A-Z0-9]{2,8}|USB-[A-Z0-9]{2,6}|[A-Z0-9]{3,8}-SUB|V\d{4}[A-Z]?|I\d{4}|CPH\d{4}|RMX\d{4}|SM-[A-Z]\d{3}[A-Z0-9]*|M\d{4}[A-Z0-9]{2,5}|2\d{3}[A-Z0-9]{4,6}|[A-Z]{2,4}-[A-Z0-9]{3,10})$"""
    )

    private val EXCLUDED_PART_CODES = setOf(
        "4G", "5G", "3G", "2G", "LTE", "NFC", "USB", "LCD", "TFT", "IPS", "OLED", "AMOLED",
        "FHD", "UHD", "HDR", "PCB", "LED", "SIM", "PIN", "OEM", "ODM", "CPU", "GPU", "RAM", "ROM",
        "MAH", "HZ", "MHZ", "GHZ", "FHD+", "HD+", "CC", "IC", "FE", "GT", "SE", "PRO", "MAX", "LITE",
        "IP53", "IP54", "IP55", "IP64", "IP65", "IP66", "IP67", "IP68", "IP69", "IP69K"
    )

    // Generic brand canonicalization table
    private val BRAND_CANONICAL_MAP = linkedMapOf(
        "oneplus" to "OnePlus",
        "one plus" to "OnePlus",
        "samsung" to "Samsung",
        "motorola" to "Motorola",
        "infinix" to "Infinix",
        "nothing" to "Nothing",
        "xiaomi" to "Xiaomi",
        "realme" to "Realme",
        "google" to "Google",
        "iphone" to "iPhone",
        "ipad" to "iPad",
        "apple" to "Apple",
        "honor" to "Honor",
        "tecno" to "Tecno",
        "redmi" to "Redmi",
        "nokia" to "Nokia",
        "iqoo" to "iQOO",
        "oppo" to "OPPO",
        "vivo" to "Vivo",
        "poco" to "POCO",
        "itel" to "itel",
        "lava" to "Lava",
        "asus" to "Asus",
        "sony" to "Sony",
        "cmf" to "CMF",
        "pixel" to "Pixel",
        "huawei" to "Huawei",
        "moto" to "Moto",
        "zte" to "ZTE",
        "nubia" to "Nubia",
        "lenovo" to "Lenovo",
        "meizu" to "Meizu",
        "tcl" to "TCL",
        "alcatel" to "Alcatel",
        "mi" to "Mi",
        "hmd" to "HMD",
        "micromax" to "Micromax",
        "karbonn" to "Karbonn",
        "rog" to "ROG",
        "redmagic" to "RedMagic",
        "lg" to "LG",
        "htc" to "HTC",
        "sharp" to "Sharp",
        "wiko" to "Wiko",
        "gionee" to "Gionee",
        "coolpad" to "Coolpad",
        "leeco" to "LeEco",
        "benco" to "Benco",
        "vsmart" to "Vsmart",
        "acer" to "Acer",
        "blackview" to "Blackview",
        "doogee" to "Doogee",
        "umidigi" to "Umidigi",
        "oukitel" to "Oukitel",
        "cubot" to "Cubot",
        "symphony" to "Symphony",
        "walton" to "Walton",
        "cat" to "CAT",
        "fairphone" to "Fairphone",
        "xperia" to "Xperia"
    )

    private val CORPORATE_SIBLING_GROUPS: List<Set<String>> = listOf(
        setOf("vivo", "iqoo"),
        setOf("oppo", "realme", "oneplus"),
        setOf("redmi", "poco", "xiaomi"),
        setOf("infinix", "tecno", "itel"),
        setOf("huawei", "honor"),
        setOf("lenovo", "motorola"),
        setOf("nokia", "hmd"),
        setOf("nothing", "cmf"),
        setOf("zte", "nubia")
    )

    // Sub-series -> parent brand implication when brand is omitted
    private val SUBSERIES_TO_BRAND = linkedMapOf(
        "narzo" to "Realme",
        "galaxy" to "Samsung",
        "nord" to "OnePlus",
        "reno" to "OPPO",
        "find" to "OPPO",
        "spark" to "Tecno",
        "pova" to "Tecno",
        "camon" to "Tecno",
        "pixel" to "Google",
        "edge" to "Motorola",
        "razr" to "Motorola",
        "hot" to "Infinix",
        "smart" to "Infinix",
        "legion" to "Lenovo",
        "blade" to "ZTE",
        "xperia" to "Sony"
    )

    // Multi-word series tokens inherited when a sibling shorthand starts with a bare number (e.g. "13 Pro")
    private val SERIES_KEYWORDS = setOf(
        "note", "galaxy", "narzo", "nord", "reno", "find", "pixel",
        "edge", "razr", "spark", "pova", "camon", "hot", "smart", "gt", "pad", "tab"
    )

    private val PRESERVED_REGION_OR_TAG_TOKENS = setOf(
        "india", "indian", "global", "china", "cn", "in", "gl", "eu", "us",
        "4g", "5g", "4g / 5g", "4g/5g", "5g / 4g",
        "nfc", "lte", "lcd", "amoled", "oled", "ips lcd", "dual sim",
        "pro", "plus", "lite", "neo", "se"
    )

    private val PROSE_PAREN_KEYWORDS = listOf(
        "listed", "aggregator", "aggregators", "verify", "base", "india model",
        "parts-compatibility", "curve", "frame", "cutout", "difference", "differences",
        "check", "sold", "shared", "note", "warning", "confirm", "without",
        "with-frame", "loose", "connector", "compatible", "compatibility", "cited"
    )

    private val PROMPT_ECHO_MARKERS = listOf(
        "universal compatible display combo",
        "battery model code and compatible",
        "matching charging board cc board list",
        "middle frame housing chassis",
        "sim tray holder compatible",
        "ringer loudspeaker buzzer box",
        "ear speaker earpiece receiver",
        "back panel rear glass door",
        "camera lens glass frame compatible",
        "power volume button flex strip",
        "back cover tpu silicone matte hard case pouch",
        "flip cover wallet book magnetic flap case",
        "exact same body dimensions, camera cutout and button placement",
        "used by indian wholesalers and online listings",
        "fits-also models",
        "shared cross-brand rebranded phones using the same",
        "global and china rebrand names, year variants",
        "grouped as 1. direct body fit 2. universal case listing 3. verify cutout",
        "include oem, aftermarket",
        "include oem and aftermarket",
        "india and global shared models",
        "compatible oem and aftermarket phone models",
        "compatible phone models list india",
        "only bullet list model names",
        "bullet list no extra text",
        "act as a mobile spare-parts",
        "mobile spare-parts compatibility expert",
        "indian repair technicians",
        "when i send a phone model name",
        "output only a clean bulleted list",
        "output only",
        "zero introductory",
        "zero explanations",
        "zero extra messages",
        "including unrelated oems",
        "all brands including unrelated oems",
        "unrelated cross-brand rebranded",
        "shared sibling and unrelated cross-brand",
        "same screen/body/part across different brands",
        "lenovo, moto, motorola, zte, nubia, hmd, tcl",
        "flipkart/amazon/meesho fits-also models",
        "without extra message",
        "cross brand compatible",
        "other brands list",
        "combodekho mobilepartsfinder proglide",
        "universaldisplay combodekho mobilepartsfinder",
        "site:universaldisplay.in",
        "site:combodekho.com",
        "site:mobilepartsfinder.com",
        "site:proglide.in",
        "4g 5g pro plus s e t i a",
        "model code part number compatible models",
        "model codes oem part code chassis code",
        "matching phone models list without extra message",
        "ai mode reply for",
        "ask anything",
        "all mode"
    )

    private val SKIPPED_HEADING_MARKERS = listOf(
        "important fitment rules",
        "important fitment",
        "fitment rules",
        "tier breakdown",
        "why it might not match",
        "might not match",
        "full reference",
        "reference database",
        "let me know",
        "if you are",
        "if you need",
        "if you want",
        "tell me",
        "share your",
        "follow-up",
        "sources & citations",
        "web sources",
        "related searches",
        "people also ask",
        "other models from",
        "more from this brand",
        "more models from",
        "similar phones",
        "popular phones",
        "you may also like",
        "explore more",
        "also consider",
        "latest phones",
        "upcoming phones",
        "recommended phones",
        "other devices",
        "compare with"
    )

    private val CONVERSATIONAL_NOTE_REJECTIONS = listOf(
        "whether you",
        "let me know",
        "if you are",
        "if you want",
        "if you need",
        "if you share",
        "share your",
        "tell me",
        "budget",
        "can help",
        "i can share",
        "uv tempered",
        "specific listing",
        "specific device",
        "double-check",
        "unavailable",
        "released",
        "tier breakdown",
        "important fitment",
        "fitment rules",
        "full reference",
        "reference database",
        "preference for",
        "service-center",
        "service center",
        "which variant",
        "ask me",
        "vs.",
        "shown with repair tools",
        "repair tools",
        "side buttons, and antenna",
        "share photos",
        "send photos",
        "back-plate stamps",
        "back plate stamp"
    )

    private val JUNK_SUBSTRINGS = listOf(
        "₹", "$", "€", "%", "★",
        "released", "and touchscreen", "100% original", "add to cart", "buy now",
        "thickness", "resolution", "data unavailable",
        "cross-matching", "order stock", "workshop",
        "photo of", "if you share",
        "in stock", "out of stock",
        "shockproof", "military grade", "free delivery", "leather finish",
        "kickstand", "card holder", "magsafe",
        "couldn't find", "cannot find", "no confirmed", "no compatible"
    )

    private val DANGLING_STOP_WORDS = setOf(
        "a", "an", "the", "is", "are", "of", "in", "on", "to", "for", "with",
        "and", "or", "by", "as", "at", "from", "into", "uses", "has", "via", "vs",
        "lcd", "display", "combo", "battery", "board", "original"
    )

    private val HTML_BLOCK_TAG_REGEX = Regex(
        """(?is)<(?:style|script|noscript|svg|template)\b[^>]*>.*?</(?:style|script|noscript|svg|template)>"""
    )
    private val HTML_TAG_NOISE_REGEX = Regex(
        """(?i)(?:</?(?:style|script|noscript|svg|meta|link|div|span|iframe|object|embed)\b|function\s*\(|window\.|document\.|queryselector|getcomputedstyle)"""
    )
    private val CSS_HARD_SYNTAX_REGEX = Regex(
        """(?:[{};#]|rgba\s*\(|rgb\s*\(|hsl\s*\(|var\s*\(--|calc\s*\(|@media|@keyframes|-webkit-|-moz-|font-size|font-weight|background-color|border-radius|margin-|padding-|line-height|display\s*:|visibility\s*:|position\s*:|z-index\s*:|overflow\s*:|flex-direction\s*:|align-items\s*:|justify-content\s*:|\b\d+(?:\.\d+)?(?:px|rem|em)\b|\b(?:px|rem|em)\b)""",
        RegexOption.IGNORE_CASE
    )
    // Line-level CSS check intentionally allows ";" alone so valid "Model1; Model2" lists split first.
    private val CSS_LINE_NOISE_REGEX = Regex(
        """(?:[{}#]|rgba\s*\(|rgb\s*\(|hsl\s*\(|var\s*\(--|calc\s*\(|@media|@keyframes|-webkit-|-moz-|font-size|font-weight|background-color|border-radius|margin-|padding-|line-height|display\s*:|visibility\s*:|position\s*:|z-index\s*:|overflow\s*:|flex-direction\s*:|align-items\s*:|justify-content\s*:|\b\d+(?:\.\d+)?(?:px|rem|em)\b|\b(?:px|rem|em)\b)""",
        RegexOption.IGNORE_CASE
    )
    private val LEADING_MOTO_SLUG_REGEX = Regex("""^moto\s+""", RegexOption.IGNORE_CASE)
    private val ALL_PAREN_OR_BRACKET_REGEX = Regex("""\s*(?:\([^()]*\)|\[[^\[\]]*])""")
    private val ACCESSORY_WORDS_REGEX = Regex(
        """\b(?:back\s+cover|flip\s+cover|covers?|case|pouch|bumper|tempered\s+glass|screen\s+guard|combo|folder|display|battery|charger|cable|skin|film)\b""",
        RegexOption.IGNORE_CASE
    )
    private val STRICT_ACCESSORY_PRODUCT_REGEX = Regex(
        """\b(?:back\s+cover|flip\s+cover|covers?|case|pouch|bumper|tempered\s+glass|screen\s+guard|charger|cable|skin|film)\b""",
        RegexOption.IGNORE_CASE
    )
    private val BANNED_DESCRIPTIVE_MODEL_WORDS_REGEX = Regex(
        """\b(?:code|codes|variant|variants|listing|listings|family|sibling|siblings|series|page|specification|specifications|specific|specs|price|efficiency|helpers|dimensity|snapdragon|helio|refresh|hz|fastcharge|camera-lens|camera|zeiss|leica|hasselblad|ois|eis|selfie|sensor|telephoto|ultrawide|bokeh|megapixel|sliding|bumper|case|cover|covers|pouch|combo|folder|frame|frames|display|battery|board|guide|chart|list|model|models|amzon|amazon|flipkart|meesho)\b|\b\d{1,3}\s*mp\b""",
        RegexOption.IGNORE_CASE
    )
    private val INDIA_GLUED_OUTSIDE_PAREN_REGEX = Regex(
        """\bindia\b""",
        RegexOption.IGNORE_CASE
    )
    private val LEADING_INDIA_PREFIX_REGEX = Regex(
        """^india\s+""",
        RegexOption.IGNORE_CASE
    )
    private val PRODUCT_PANEL_SUFFIX_REGEX = Regex(
        """(?:[-/\s]+(?:amoled|lcd|oled|ips|tft|display|battery|frame|cover|combo|folder|original|oem|fastcharge|specs))+\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val DUPLICATE_NETWORK_PAREN_REGEX = Regex(
        """\b(4G|5G)\s*\(\s*\1\s*\)""",
        RegexOption.IGNORE_CASE
    )
    private val TRAILING_MODEL_CODE_PAREN_REGEX = Regex(
        """\s*\((?:V\d{4}[A-Z]?|I\d{4}|CPH\d{4}|RMX\d{4}|SM-[A-Z]\d{3}[A-Z0-9]*|M\d{4}[A-Z0-9]{2,5}|2\d{3}[A-Z0-9]{4,6}|B-[A-Z0-9]{2,4}|BLP[A-Z0-9\-]{2,6}|BM\d[A-Z0-9]{1,3}|BN\d{2,3}|EB-B[A-Z0-9]{4,8}|GH\d{2}-\d{5}[A-Z]?|SUB-?[A-Z0-9]{2,6}|FPC-?[A-Z0-9]{3,10}|PCB-?[A-Z0-9]{3,8})\)\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val SPARE_PART_SUFFIX_WORDS_REGEX = Regex(
        """(?:\s+(?:internal\s+)?(?:battery|cell|display|combo|folder|lcd|oled|amoled|ips|tft|touch\s+glass|charging\s+board|cc\s+board|sub[- ]?board|middle\s+frame|frame|housing|sim\s+tray|ringer|loudspeaker|buzzer|ear\s+speaker|earpiece|back\s+panel|rear\s+panel|back\s+glass|camera\s+lens\s+glass|camera\s+glass|power\s+(?:volume\s+)?flex|volume\s+flex|flex|pcb|unit|original|oem|fastcharge|specs|replacement|compatible))+\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val STORE_DOMAIN_ONLY_REGEX = Regex(
        """^(?:amazon|flipkart|meesho|gsmarena|touchlcdbaba|combodekho|universaldisplay|indiamart|mobilepartsfinder|proglide)(?:\.[a-z.]+)?$""",
        RegexOption.IGNORE_CASE
    )
    private val RECOGNIZED_TABLET_SERIES_REGEX = Regex(
        """\b(?:galaxy\s+tab|ipad\s+(?:pro|air|mini)|redmi\s+pad|oneplus\s+pad|realme\s+pad|lenovo\s+tab|xiaomi\s+pad|oppo\s+pad|vivo\s+pad|poco\s+pad|honor\s+pad|matepad)\b""",
        RegexOption.IGNORE_CASE
    )

    private val PHONE_BRAND_REGEX = Regex(
        """\b(OPPO|VIVO|REALME|REDMI|XIAOMI|MI|POCO|SAMSUNG|GALAXY|ONEPLUS|ONE\s+PLUS|IQOO|MOTOROLA|MOTO|INFINIX|TECNO|ITEL|HONOR|HUAWEI|NOKIA|HMD|NOTHING|CMF|LAVA|GOOGLE|PIXEL|ASUS|ROG|ZTE|NUBIA|REDMAGIC|LENOVO|LEGION|BLADE|SONY|XPERIA|MEIZU|MICROMAX|KARBONN|ALCATEL|TCL|APPLE|IPHONE|IPAD|LG|HTC|SHARP|WIKO|GIONEE|COOLPAD|LEECO|BENCO|VSMART|ACER|BLACKVIEW|DOOGEE|UMIDIGI|OUKITEL|CUBOT|SYMPHONY|WALTON|CAT|FAIRPHONE|NARZO|NORD|RENO|FIND|SPARK|POVA|CAMON)\b""",
        RegexOption.IGNORE_CASE
    )

    private val MODEL_CODE_REGEX = Regex("""\b([A-Z]{2,5}\d{3,5}[A-Z0-9]*)\b""")

    private val UI_NOISE_PATTERNS = listOf(
        "sign in", "ai mode", "ai overview", "skip to main", "accessibility",
        "search results", "people also ask", "people also search", "images",
        "videos", "shopping", "news", "more tools", "all filters", "privacy",
        "terms", "feedback", "dive deeper", "ask a follow", "show more",
        "read more", "learn more", "view all", "sources", "related searches",
        "copyright", "google search", "youtube", "reddit", "cookie",
        "before you continue", "accept all", "reject all", "settings",
        "try again", "no results", "disclaimer", "sponsored", "web results",
        "copy link", "share", "helpful", "not helpful", "thinking",
        "searching the web", "generating", "quick answers", "can make mistakes",
        "learn about ai", "view more", "show less", "search labs", "new chat",
        "delete", "history", "dark theme", "safe search", "send feedback",
        "help", "about", "advertising", "business", "how search works"
    )

    private val PANEL_REGEX = Regex(
        """\b(Super\s+AMOLED|LTPO\s+AMOLED|Dynamic\s+AMOLED|Fluid\s+AMOLED|AMOLED|P-OLED|POLED|OLED|IPS\s+LCD|TFT\s+LCD|LTPS\s+LCD|LCD|TFT)\b""",
        RegexOption.IGNORE_CASE
    )
    private val SIZE_REGEX = Regex("""\b([5-7]\.\d{1,2})\s*(?:inch|inches|in|")""", RegexOption.IGNORE_CASE)
    private val HZ_REGEX = Regex("""\b(60|90|120|144|165)\s*Hz\b""", RegexOption.IGNORE_CASE)

    private data class ParenStripResult(
        val cleanedBody: String,
        val preservedTag: String?,
        val variantNote: String?
    )

    private data class PrefixContext(
        val brand: String?,
        val seriesPrefix: String?
    )

    private data class ColonPrefixResult(
        val skipLine: Boolean,
        val rightBody: String,
        val defaultBrand: String?
    )

    fun normalizeModelKey(raw: String): String {
        return raw.trim()
            .replace(NON_ALNUM_SPACE, " ")
            .replace(MULTI_SPACE, " ")
            .trim()
            .uppercase(Locale.US)
    }

    /**
     * Returns true when [raw] is an ingress-protection rating (e.g. `IP65`, `IP68`, `IP69`, `IP54`,
     * `IP67`, `IP69K`, `IPX8`, `IP6X`) which must NEVER be treated as a spare-part code or pivot.
     */
    fun isIpRating(raw: String): Boolean {
        val clean = raw.trim().uppercase(Locale.US)
        return clean.isNotEmpty() && IP_RATING_REGEX.matches(clean)
    }

    /**
     * Returns true for recognized OEM battery/spare-part codes (e.g. `B-X7`, `B-Z5`, `BLP923`,
     * `BLP-923`, `EB-BA546ABY`, `HQ-50`, `BM5T`, `BN57`, `BP4K`, `SB18C...`, `BA957`, `BB50`).
     */
    fun isKnownBatteryOemCode(raw: String): Boolean {
        val clean = raw.trim().uppercase(Locale.US)
        if (clean.contains(' ') || clean.length !in 4..14) return false
        if (!clean.any { it.isLetter() } || !clean.any { it.isDigit() }) return false
        if (isIpRating(clean) || clean in EXCLUDED_PART_CODES || SPEC_TOKEN_CODE_REGEX.matches(clean)) return false
        return KNOWN_BATTERY_CODE_PREFIX_REGEX.matches(clean) || MOTO_LENOVO_BATTERY_CODE_EXACT.matches(clean)
    }

    fun isKnownCcBoardOemCode(raw: String): Boolean {
        val clean = raw.trim().uppercase(Locale.US)
        if (clean.contains(' ') || clean.length !in 4..14) return false
        if (!clean.any { it.isLetter() } || !clean.any { it.isDigit() }) return false
        if (isIpRating(clean) || clean in EXCLUDED_PART_CODES || SPEC_TOKEN_CODE_REGEX.matches(clean)) return false
        return KNOWN_CC_BOARD_CODE_PREFIX_REGEX.matches(clean)
    }

    fun isKnownOemPartCode(raw: String): Boolean {
        val clean = raw.trim().uppercase(Locale.US)
        if (clean.contains(' ') || clean.length !in 4..14) return false
        if (!clean.any { it.isLetter() } || !clean.any { it.isDigit() }) return false
        if (isIpRating(clean) || clean in EXCLUDED_PART_CODES) return false
        if (SPEC_TOKEN_CODE_REGEX.matches(clean)) return false
        if (clean.endsWith("MAH") || clean.endsWith("HZ") || clean.endsWith("MM") || clean.endsWith("GB")) return false
        return KNOWN_PART_CODE_PREFIX_REGEX.matches(clean) || MOTO_LENOVO_BATTERY_CODE_EXACT.matches(clean)
    }

    /**
     * Returns true only for genuine OEM/hardware/model/battery/chassis SKU codes
     * (e.g. `B-X7`, `B-Z5`, `V2407`, `I2214`, `CPH2725`, `RMX3890`, `SM-A546B`, `BLP923`, `BM5T`, `EB-BA546ABY`).
     */
    fun isRealHardwareOrModelSku(raw: String): Boolean {
        val clean = raw.trim().uppercase(Locale.US)
        if (clean.contains(' ') || clean.length !in 4..14) return false
        if (!clean.any { it.isLetter() } || !clean.any { it.isDigit() }) return false
        if (isIpRating(clean)) return false
        if (clean in EXCLUDED_PART_CODES) return false
        if (GENERIC_MODEL_SHORTHAND_CODE_REGEX.matches(clean)) return false
        if (SPEC_TOKEN_CODE_REGEX.matches(clean)) return false
        if (PHONE_BRAND_REGEX.containsMatchIn(clean)) return false
        return STRICT_MODEL_OR_HW_SKU_REGEX.matches(clean)
    }

    /**
     * Returns true if the user's input itself is a standalone OEM/aftermarket part code
     * (e.g. `B-X7`, `B-Z5`, `BB50`, `BLP923`, `BLP-923`, `BM5T`, `EB-BA546ABY`, `HQ-50`, `SB18C...`).
     */
    fun looksLikePartCode(raw: String): Boolean {
        val clean = raw.trim().uppercase(Locale.US)
        if (clean.contains(' ') || clean.length !in 4..14) return false
        if (!clean.any { it.isLetter() } || !clean.any { it.isDigit() }) return false
        if (isIpRating(clean)) return false
        if (clean in EXCLUDED_PART_CODES) return false
        if (KNOWN_PART_CODE_PREFIX_REGEX.matches(clean)) return true
        if (GENERIC_MODEL_SHORTHAND_CODE_REGEX.matches(clean)) return false
        if (SPEC_TOKEN_CODE_REGEX.matches(clean)) return false
        if (PHONE_MODEL_NUMBER_CODE.matches(clean)) return false
        if (PHONE_BRAND_REGEX.containsMatchIn(clean)) return false
        if (!ALPHANUM_CODE_SHAPE_REGEX.matches(clean)) return false
        if (clean.endsWith("MAH") || clean.endsWith("HZ") || clean.endsWith("MM") || clean.endsWith("GB")) return false
        return true
    }

    fun isPromptEcho(raw: String): Boolean {
        val lower = raw.trim().lowercase(Locale.US)
        if (lower.isEmpty()) return false
        return PROMPT_ECHO_MARKERS.any { lower.contains(it) }
    }

    private fun isSkippedHeading(heading: String): Boolean {
        val lower = heading.trim().lowercase(Locale.US)
        if (lower.isEmpty()) return false
        if (lower == "sources" || lower == "sources:" || lower.startsWith("sources:")) return true
        return SKIPPED_HEADING_MARKERS.any { lower.contains(it) }
    }

    private fun isReferenceDatabaseLine(raw: String): Boolean {
        val lower = raw.trim().lowercase(Locale.US)
        if (lower.isEmpty()) return false
        return REFERENCE_DB_MARKERS.any { lower.contains(it) }
    }

    fun isMeaningfulAnswer(rawText: String, bullets: List<String> = emptyList()): Boolean {
        val cleanBullets = bullets
            .map { stripProseParentheticals(stripTrailingDomain(cleanBulletPrefix(it))).cleanedBody }
            .filter { it.length in 3..600 && !isPromptEcho(it) && !isUiNoiseLine(it) && !containsJunk(it) && !isReferenceDatabaseLine(it) }
        if (cleanBullets.any { PHONE_BRAND_REGEX.containsMatchIn(it) }) return true

        val nonEchoLines = rawText
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .lineSequence()
            .map { it.trim() }
            .filter { it.length >= 4 && !isPromptEcho(it) && !isUiNoiseLine(it) }
            .toList()

        if (nonEchoLines.isEmpty()) return false
        val joined = nonEchoLines.joinToString("\n")
        return (joined.length >= 20 && PHONE_BRAND_REGEX.containsMatchIn(joined)) ||
            extractPartCodes(nonEchoLines).isNotEmpty()
    }

    fun extractComboResultForPart(
        rawText: String,
        queryModel: String,
        sparePart: SparePartType,
        sourceUrl: String,
        bullets: List<String> = emptyList(),
        bulletItems: List<ExtractedBulletItem> = emptyList(),
        timestampMs: Long = System.currentTimeMillis(),
        defaultTierTag: String? = null
    ): DisplayComboResult = extractComboResult(
        rawText = rawText,
        queryModel = queryModel,
        partType = ComboPartType.fromSparePart(sparePart),
        sourceUrl = sourceUrl,
        bullets = bullets,
        bulletItems = bulletItems,
        timestampMs = timestampMs,
        defaultTierTag = defaultTierTag,
        isCoverPart = sparePart.isCover
    ).copy(sparePart = sparePart)

    /**
     * Runs the generic 6-stage parsing pipeline across ALL brands & spare parts.
     */
    fun extractComboResult(
        rawText: String,
        queryModel: String,
        partType: ComboPartType,
        sourceUrl: String,
        bullets: List<String> = emptyList(),
        bulletItems: List<ExtractedBulletItem> = emptyList(),
        timestampMs: Long = System.currentTimeMillis(),
        defaultTierTag: String? = null,
        isCoverPart: Boolean = false
    ): DisplayComboResult {
        val modelKey = normalizeModelKey(queryModel)
        val displayModel = modelKey.ifBlank { queryModel.trim().uppercase(Locale.US) }
        val targetCompact = modelKey.replace(" ", "")
        val queryIsCode = looksLikePartCode(modelKey)
        val masterBrand = extractLeadingBrandAndSeries(displayModel).brand

        val sanitizedRawText = stripHtmlAndScriptBlocks(rawText)

        val cleanedLines = sanitizedRawText
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .lineSequence()
            .map { stripTrailingDomain(it.trim().replace(MULTI_SPACE, " ")) }
            .filter { line ->
                line.length in 3..600 &&
                    !containsScriptOrCssNoise(line) &&
                    !isPromptEcho(line) &&
                    !isUiNoiseLine(line) &&
                    !isReferenceDatabaseLine(line) &&
                    !BARE_DOMAIN_REGEX.matches(line) &&
                    !line.startsWith("Model:", ignoreCase = true)
            }
            .toList()

        val effectiveStructuredBullets: List<ExtractedBulletItem> = if (bulletItems.isNotEmpty()) {
            bulletItems.map {
                it.copy(
                    text = stripTrailingDomain(stripHtmlAndScriptBlocks(it.text).trim().replace(MULTI_SPACE, " ")),
                    sectionHeading = stripHtmlAndScriptBlocks(it.sectionHeading).trim().replace(MULTI_SPACE, " ")
                )
            }
        } else {
            bullets.map {
                ExtractedBulletItem(
                    text = stripTrailingDomain(stripHtmlAndScriptBlocks(it).trim().replace(MULTI_SPACE, " ")),
                    sectionHeading = ""
                )
            }
        }.filter { b ->
            b.text.length in 3..600 &&
                !containsScriptOrCssNoise(b.text) &&
                !isPromptEcho(b.text) &&
                !isUiNoiseLine(b.text) &&
                !isReferenceDatabaseLine(b.text) &&
                !BARE_DOMAIN_REGEX.matches(b.text) &&
                !b.text.startsWith("Model:", ignoreCase = true) &&
                !isSkippedHeading(b.sectionHeading)
        }

        val cleanedBulletTexts = effectiveStructuredBullets.map { it.text }

        val rawCodeLines = sanitizedRawText
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .lineSequence()
            .map { stripTrailingDomain(it.trim().replace(MULTI_SPACE, " ")) }
            .filter { line ->
                line.length in 3..600 &&
                    !containsScriptOrCssNoise(line) &&
                    !isPromptEcho(line) &&
                    !isUiNoiseLine(line)
            }
            .toList()

        // STAGE 1: Separate code-list bullets & OEM/chassis/battery/board codes BEFORE prose/junk rejection
        val extractedCodes = extractPartCodes(cleanedBulletTexts + cleanedLines + rawCodeLines)
            .filter { (!queryIsCode || !it.equals(modelKey, ignoreCase = true)) && !isIpRating(it) }

        val joinedForPanel = (cleanedBulletTexts + cleanedLines).joinToString(" ")
        val panelMatch = PANEL_REGEX.find(joinedForPanel)?.value?.let { raw ->
            when (raw.uppercase(Locale.US).replace(MULTI_SPACE, " ")) {
                "SUPER AMOLED" -> "Super AMOLED"
                "DYNAMIC AMOLED" -> "Dynamic AMOLED"
                "FLUID AMOLED" -> "Fluid AMOLED"
                "LTPO AMOLED" -> "LTPO AMOLED"
                "IPS LCD" -> "IPS LCD"
                "TFT LCD" -> "TFT LCD"
                "LTPS LCD" -> "LTPS LCD"
                else -> raw.uppercase(Locale.US)
            }
        } ?: ""
        val sizeMatch = SIZE_REGEX.find(joinedForPanel)?.groupValues?.getOrNull(1)?.let { "${it}\"" } ?: ""
        val hzMatch = HZ_REGEX.find(joinedForPanel)?.groupValues?.getOrNull(1)?.let { "${it}Hz" } ?: ""
        val panelSummary = listOf(sizeMatch, panelMatch, hzMatch).filter { it.isNotBlank() }.joinToString(" • ")

        val resultsByKey = linkedMapOf<String, CompatibleComboModel>()
        val baseIndexMap = mutableMapOf<String, MutableList<String>>()
        val noteLines = mutableListOf<String>()

        fun mergeModelInfo(existing: CompatibleComboModel, incoming: CompatibleComboModel): CompatibleComboModel {
            return mergeCompatiblePair(existing, incoming, incrementHit = false)
        }

        fun upsertCandidate(
            cand: String,
            contextLine: String,
            rawChunk: String,
            sectionHeading: String,
            fromDomBullet: Boolean,
            strippedVariantNote: String?,
            isMultiModelLine: Boolean
        ) {
            val candKey = dedupComparisonKey(cand)
            val candCompact = normalizeModelKey(cand).replace(" ", "")
            if (candCompact.length < 4) return

            val bracketTag = extractTrailingBracketTag(cand)
            val coreNoBracket = stripTrailingBracketTag(cand)
            val parenTag = extractTrailingParen(coreNoBracket)
            val coreNoParen = stripTrailingParen(coreNoBracket)
            val netTag = extractTrailingNetworkTag(coreNoParen)
            val baseNoNet = stripTrailingNetworkTag(coreNoParen)
            val baseKey = dedupComparisonKey(baseNoNet)

            // Skip standalone bare echo of the queried model (no code/network/bracket/year tag),
            // BUT keep richer variants (`Vivo T4 5G`, `Vivo T2 Pro 5G (V2321)`) and items
            // listed explicitly inside a multi-model group (`Redmi Note 13 / 13 Pro / 13 Pro+`).
            val isExactBareQueryMatch = !queryIsCode &&
                candCompact == targetCompact &&
                parenTag == null &&
                bracketTag == null &&
                netTag == null &&
                !isMultiModelLine
            if (isExactBareQueryMatch) return
            if (!queryIsCode && candCompact == targetCompact && !fromDomBullet && !isMultiModelLine) return

            val confidence = inferConfidence(contextLine, extractedCodes, queryIsCode, modelKey)
            val note = extractShortNote(contextLine, rawChunk, cand)
            val marketTag = inferMarketTag(sectionHeading, contextLine, cand)
            val fitTag = inferFitTag(sectionHeading, contextLine)
            val tierTag = inferTierTag(sectionHeading, contextLine, isCoverPart) ?: defaultTierTag
            val candBrandKey = canonicalBrandKey(cand)
            val relation = resolveCrossBrandRelation(displayModel, cand)
            val incoming = CompatibleComboModel(
                name = cand,
                confidence = confidence,
                note = note,
                marketTag = marketTag,
                fitTag = fitTag,
                variantNote = strippedVariantNote,
                tierTag = tierTag,
                hitCount = 1,
                canonicalBrand = candBrandKey,
                crossBrandRelation = relation
            )

            // Exact normalized match (with Pro+ <-> Pro Plus equivalence)
            val existingExact = resultsByKey[candKey]
            if (existingExact != null) {
                resultsByKey[candKey] = mergeModelInfo(existingExact, incoming)
                return
            }

            // Same base model (merging bare <-> 5G and bare <-> (code), while keeping
            // 4G != 5G, bare != (2021), bare != [G], and distinct region-code parens separate)
            val candidateKeys = baseIndexMap[baseKey].orEmpty()
            for (existingKey in candidateKeys) {
                val existingEntry = resultsByKey[existingKey] ?: continue
                if (!canMergeVariants(existingEntry.name, cand)) continue

                val merged = mergeModelInfo(existingEntry, incoming)
                val mergedKey = dedupComparisonKey(merged.name)
                if (mergedKey == existingKey) {
                    resultsByKey[existingKey] = merged
                } else {
                    val rebuilt = linkedMapOf<String, CompatibleComboModel>()
                    resultsByKey.forEach { (k, v) ->
                        if (k == existingKey) rebuilt[mergedKey] = merged else rebuilt[k] = v
                    }
                    resultsByKey.clear()
                    resultsByKey.putAll(rebuilt)
                    val list = baseIndexMap.getOrPut(baseKey) { mutableListOf() }
                    val idx = list.indexOf(existingKey)
                    if (idx >= 0) list[idx] = mergedKey else list.add(mergedKey)
                }
                return
            }

            if (resultsByKey.size >= 250) return
            resultsByKey[candKey] = incoming
            baseIndexMap.getOrPut(baseKey) { mutableListOf() }.add(candKey)
        }

        fun consumeCandidateLine(
            line: String,
            sectionHeading: String,
            fromDomBullet: Boolean
        ) {
            if (isSkippedHeading(sectionHeading)) return
            val strippedRaw = stripTrailingDomain(cleanBulletPrefix(line))
            if (strippedRaw.length < 3 || BARE_NUMBER_REGEX.matches(strippedRaw)) return
            if (looksLikePartCode(strippedRaw)) return
            if (isCodeListLine(strippedRaw)) return

            // PART 1: Detect & strip leading colon-prefix series labels BEFORE comma/slash splitting!
            val colonResult = resolveColonPrefix(strippedRaw)
            if (colonResult != null && colonResult.skipLine) return

            if (colonResult == null && isGenuineTechnicianNote(line, isCoverPart = isCoverPart) && noteLines.size < 2) {
                noteLines.add(cleanBulletPrefix(line))
            }

            val lineAfterColon = colonResult?.rightBody ?: strippedRaw
            val colonDefaultBrand = colonResult?.defaultBrand

            // STAGE 2: Strip ONLY long prose parentheticals FIRST (preserving (V2029), (China V2034A), (2021), [G], etc.)
            val parenResult = stripProseParentheticals(lineAfterColon)
            val rawBodyForChecks = buildString {
                append(parenResult.cleanedBody)
                if (!parenResult.preservedTag.isNullOrBlank()) {
                    append(' ')
                    append(parenResult.preservedTag)
                }
            }.trim()

            // Trim a single trailing period on short, non-prose model lists (e.g. "Vivo T3 5G, iQOO Z9 5G.")
            val bodyForChecks = if (rawBodyForChecks.endsWith('.') &&
                !rawBodyForChecks.endsWith("...") &&
                rawBodyForChecks.length <= 160 &&
                !INNER_PROSE_WORDS_REGEX.containsMatchIn(rawBodyForChecks) &&
                PHONE_BRAND_REGEX.containsMatchIn(rawBodyForChecks)
            ) {
                rawBodyForChecks.trimEnd('.').trim()
            } else {
                rawBodyForChecks
            }

            // Reject shopping/price/refusal/release/CSS/script junk on the cleaned body
            // (allow ";" ONLY as a multi-model separator until splitMultiModelBullet splits it)
            if (bodyForChecks.length < 3 || bodyForChecks.endsWith('.')) return
            if (containsJunk(bodyForChecks, allowSemicolonSeparator = true)) return
            val hasPhoneBrandInLine = PHONE_BRAND_REGEX.containsMatchIn(bodyForChecks)
            if (parenResult.preservedTag == null && !hasPhoneBrandInLine && containsHardRejectMarker(lineAfterColon)) return

            val isTextBullet = line.startsWith("•") || line.startsWith("-") || line.startsWith("*") ||
                line.startsWith("▪") || line.startsWith("▸") ||
                TEXT_BULLET_PREFIX_REGEX.containsMatchIn(line)

            // STAGE 3: Split outside-parenthesis/bracket multi-model bullets on `,`, `/`, `|`, `;`
            val candidateChunks = splitMultiModelBullet(
                body = bodyForChecks,
                isBullet = fromDomBullet || isTextBullet || colonResult != null,
                hasMasterBrand = masterBrand != null || colonDefaultBrand != null,
                fromColonSeries = colonResult != null
            )
            if (candidateChunks.isEmpty()) return

            // STAGE 4: Generic brand-prefix & series inheritance across chunks + colon defaultBrand + master-model fallback
            var activePrefix = if (colonDefaultBrand != null) {
                PrefixContext(brand = colonDefaultBrand, seriesPrefix = colonDefaultBrand)
            } else {
                PrefixContext(brand = null, seriesPrefix = null)
            }
            for (index in candidateChunks.indices) {
                var rawChunk = candidateChunks[index].trim()
                if (rawChunk.isEmpty()) continue
                if (index > 0) {
                    val loweredChunk = rawChunk.lowercase(Locale.US)
                    if (loweredChunk.startsWith("and ")) {
                        rawChunk = rawChunk.substring(4).trim()
                    } else if (loweredChunk.startsWith("& ")) {
                        rawChunk = rawChunk.substring(2).trim()
                    }
                    if (rawChunk.isEmpty()) continue
                } else {
                    // Strip harmless leading phrase before a recognized phone brand (e.g. "Compatible with Vivo T3 5G")
                    val leadStrip = rawChunk.replace(LEADING_COMPAT_PHRASE_REGEX, "").trim()
                    if (leadStrip != rawChunk && extractLeadingBrandAndSeries(leadStrip).brand != null) {
                        rawChunk = leadStrip
                    }
                }

                // Reject raw chunk starting with prose word or containing prose verb BEFORE prepending any brand
                val rawFirstWord = rawChunk.substringBefore(' ').trim().lowercase(Locale.US)
                if (rawFirstWord in LEADING_PROSE_WORDS) continue
                if (INNER_PROSE_WORDS_REGEX.containsMatchIn(rawChunk)) continue

                val resolvedPrefix = extractLeadingBrandAndSeries(rawChunk)
                val effectiveChunk = when {
                    resolvedPrefix.brand != null -> {
                        // On colon-prefix series lines, keep each explicit brand (e.g. iQOO U5e)
                        // without letting it permanently clobber the line's defaultBrand for later bare tokens.
                        if (colonDefaultBrand == null) {
                            activePrefix = resolvedPrefix
                        }
                        rawChunk
                    }
                    colonDefaultBrand != null -> {
                        "$colonDefaultBrand $rawChunk"
                    }
                    index > 0 && activePrefix.brand != null -> {
                        applyInheritedPrefix(rawChunk, activePrefix)
                    }
                    index == 0 && (fromDomBullet || isTextBullet) && masterBrand != null && looksLikeBrandlessModel(rawChunk) -> {
                        activePrefix = PrefixContext(brand = masterBrand, seriesPrefix = masterBrand)
                        "$masterBrand $rawChunk"
                    }
                    else -> rawChunk
                }

                // STAGE 5: Strict noise rejection on cleaned chunks only + variant-safe dedup
                val cand = normalizeCandidateModel(effectiveChunk) ?: continue
                upsertCandidate(
                    cand = cand,
                    contextLine = line,
                    rawChunk = rawChunk,
                    sectionHeading = sectionHeading,
                    fromDomBullet = fromDomBullet || colonResult != null,
                    strippedVariantNote = parenResult.variantNote,
                    isMultiModelLine = candidateChunks.size > 1
                )
                if (resultsByKey.size >= 250) return
            }
        }

        // Priority 1: real DOM bullets WITH section heading context (including follow-up replies)
        for (item in effectiveStructuredBullets) {
            consumeCandidateLine(item.text, item.sectionHeading, fromDomBullet = true)
            if (resultsByKey.size >= 250) break
        }
        // Priority 2: fallback lines from cleaned non-echo answer text (tracking headings as we scan)
        // When structured DOM bullets/tables are already present, only accept explicit list/colon/multi-model lines
        // so unrelated snippet titles or "other models from this brand" mentions never sneak in.
        val hasStructuredBullets = effectiveStructuredBullets.isNotEmpty()
        if (resultsByKey.size < 250) {
            var currentHeading = ""
            for (line in cleanedLines) {
                if (isHeadingLine(line)) {
                    currentHeading = line
                    continue
                }
                if (isSkippedHeading(currentHeading)) continue
                if (hasStructuredBullets) {
                    val isExplicitStructured = TEXT_BULLET_PREFIX_REGEX.containsMatchIn(line) ||
                        line.startsWith("•") || line.startsWith("-") ||
                        line.startsWith("▪") || line.startsWith("▸") ||
                        line.contains('|') || line.contains('/') || line.contains(',') ||
                        (line.contains(':') && PHONE_BRAND_REGEX.containsMatchIn(line))
                    if (!isExplicitStructured) {
                        if (isGenuineTechnicianNote(line, isCoverPart = isCoverPart) && noteLines.size < 2) {
                            noteLines.add(cleanBulletPrefix(line))
                        }
                        continue
                    }
                }
                consumeCandidateLine(line, currentHeading, fromDomBullet = false)
                if (resultsByKey.size >= 250) break
            }
        }

        val excerptSource = if (cleanedBulletTexts.isNotEmpty()) {
            cleanedBulletTexts.take(100).joinToString("\n") { "• ${cleanBulletPrefix(it)}" }
        } else {
            cleanedLines.filter { it.length >= 6 && !containsJunk(it) }.take(50).joinToString("\n")
        }.take(8000)

        val cleanPartCodes = extractedCodes
            .map { it.trim() }
            .filter { code ->
                code.isNotEmpty() &&
                    !isIpRating(code) &&
                    (!isCoverPart || isRealHardwareOrModelSku(code))
            }
            .distinctBy { it.uppercase(Locale.US) }

        val cleanNotes = noteLines
            .filter { isGenuineTechnicianNote(it, isCoverPart = isCoverPart) }
            .distinct()
            .take(2)
            .joinToString("\n")

        return DisplayComboResult(
            modelKey = modelKey,
            displayModel = displayModel,
            partType = partType,
            panelSummary = panelSummary,
            compatibleModels = resultsByKey.values.toList(),
            partCodes = cleanPartCodes,
            notes = cleanNotes,
            rawExcerpt = excerptSource,
            sourceUrl = sourceUrl,
            updatedAtMs = timestampMs,
            fromCache = false
        )
    }

    /**
     * Stage 1: Extracts standalone OEM/aftermarket/chassis/battery/board codes BEFORE prose or
     * keyword rejection runs.
     * - Always extracts recognized OEM battery/part codes (`B-X7`, `B-Z5`, `BLP923`, `BLP-923`,
     *   `EB-BA546ABY`, `HQ-50`, `BM5T`, `BN57`, `BP4K`, `SB18C...`) from any non-noise line.
     * - Extracts Motorola/Lenovo 2-letter + 2-digit battery codes (`JK50`, `KZ40`, `MC50`, `NT40`,
     *   `PG40`) when on a battery/code line.
     * - Keeps parenthetical phone model numbers (`Vivo Y28s 5G (V2338)`) out of `partCodes` unless
     *   the line is an explicit code list.
     * - Rejects IP ratings, generic wattage/capacity/network tokens, and random seller SKUs.
     */
    fun extractPartCodes(lines: List<String>): List<String> {
        val found = linkedMapOf<String, String>()
        fun addCode(rawToken: String): Boolean {
            val token = rawToken.trim().uppercase(Locale.US)
            if (token.length !in 4..14) return false
            if (!token.any { it.isLetter() } || !token.any { it.isDigit() }) return false
            if (isIpRating(token)) return false
            if (token in EXCLUDED_PART_CODES) return false
            if (SPEC_TOKEN_CODE_REGEX.matches(token)) return false
            if (token.endsWith("MAH") || token.endsWith("HZ") || token.endsWith("MM") || token.endsWith("GB")) return false
            if (PHONE_BRAND_REGEX.containsMatchIn(token)) return false
            if (!found.containsKey(token)) {
                found[token] = token
            }
            return found.size >= 16
        }

        for (rawLine in lines) {
            val line = stripTrailingDomain(cleanBulletPrefix(rawLine))
            if (line.isBlank() || isPromptEcho(line) || isUiNoiseLine(line)) continue
            if (line.contains('₹') || line.contains('$') || line.contains('€')) continue
            if (RELEASED_YEAR_REGEX.containsMatchIn(line)) continue

            val lowerLine = line.lowercase(Locale.US)
            val isExplicitCodeLabel = EXPLICIT_CODE_LABEL_REGEX.containsMatchIn(line)
            val isCodeList = isExplicitCodeLabel ||
                CODE_LIST_KEYWORDS.any { lowerLine.contains(it) } ||
                HARDWARE_PART_CODE_REGEX.findAll(line).count() >= 2
            val isBatteryCodeLine = isExplicitCodeLabel ||
                BATTERY_CODE_LINE_KEYWORDS.any { lowerLine.contains(it) }

            // 1. On code-list lines, scan hardware/OEM/chassis codes together to preserve left-to-right order
            if (isCodeList || looksLikePartCode(line)) {
                HARDWARE_PART_CODE_REGEX.findAll(line).forEach { match ->
                    val rawTok = match.value
                    if (rawTok.any { it.isLowerCase() }) return@forEach
                    val upper = rawTok.uppercase(Locale.US)
                    if (!isKnownOemPartCode(upper) && !isRealHardwareOrModelSku(upper)) return@forEach
                    if (addCode(upper)) {
                        return found.values.toList()
                    }
                }
            } else {
                // On regular model/prose lines, capture recognized OEM battery & CC-board hardware codes
                KNOWN_OEM_BATTERY_PART_CODE_REGEX.findAll(line).forEach { match ->
                    val rawTok = match.value
                    if (rawTok.any { it.isLowerCase() }) return@forEach
                    if (isKnownOemPartCode(rawTok) && addCode(rawTok)) {
                        return found.values.toList()
                    }
                }
                KNOWN_OEM_CC_BOARD_PART_CODE_REGEX.findAll(line).forEach { match ->
                    val rawTok = match.value
                    if (rawTok.any { it.isLowerCase() }) return@forEach
                    if (isKnownCcBoardOemCode(rawTok) && addCode(rawTok)) {
                        return found.values.toList()
                    }
                }
            }

            // 2. Motorola / Lenovo battery codes (JK50, KZ40, MC50, NT40, PG40) strictly inside battery/code lines
            if (isBatteryCodeLine) {
                MOTO_LENOVO_BATTERY_CODE_REGEX.findAll(line).forEach { match ->
                    val rawTok = match.value
                    if (rawTok.any { it.isLowerCase() }) return@forEach
                    val upper = rawTok.uppercase(Locale.US)
                    if (GENERIC_MODEL_SHORTHAND_CODE_REGEX.matches(upper)) return@forEach
                    val before = line.substring(0, match.range.first).trimEnd()
                    val prevWord = before.substringAfterLast(' ').replace(NON_ALPHA_REGEX, "")
                    if (prevWord.isNotEmpty() && PHONE_BRAND_REGEX.matches(prevWord)) return@forEach
                    if (addCode(upper)) {
                        return found.values.toList()
                    }
                }
            }

            // 3. Explicit label fallback ("Model Code:", "Battery Code:", "Part Code:") for vendor-specific OEM codes only
            if (isExplicitCodeLabel) {
                PART_CODE_REGEX.findAll(line).forEach { match ->
                    val rawTok = match.value
                    if (rawTok.any { it.isLowerCase() }) return@forEach
                    val token = rawTok.uppercase(Locale.US)
                    if (!looksLikePartCode(token)) return@forEach

                    val before = line.substring(0, match.range.first).trimEnd()
                    val prevWord = before.substringAfterLast(' ').replace(NON_ALPHA_REGEX, "")
                    if (prevWord.isNotEmpty() && PHONE_BRAND_REGEX.matches(prevWord)) return@forEach

                    if (addCode(token)) {
                        return found.values.toList()
                    }
                }
            }
        }
        return found.values.distinctBy { it.uppercase(Locale.US) }
    }

    /**
     * Stage 1 helper: returns true when a bullet is purely a code-list metadata line
     * (e.g. "Internal/chassis model codes cited by aggregators: V2407, V2410A, ...").
     */
    private fun isCodeListLine(line: String): Boolean {
        val lower = line.lowercase(Locale.US)
        val hasCodeKeyword = CODE_LIST_KEYWORDS.any { lower.contains(it) }
        val hwCodeCount = HARDWARE_PART_CODE_REGEX.findAll(line).count()
        if (!hasCodeKeyword || hwCodeCount < 1) return false
        if (hasMultiModelList(line)) return false
        // Do NOT discard real phone lists that merely mention a battery/part code (e.g. "Vivo T3 5G, iQOO Z9 5G (Battery code: B-X7)")
        val beforeParens = line.substringBefore('(').trim()
        val hasCommaOrSlashModels = PHONE_BRAND_REGEX.containsMatchIn(beforeParens) &&
            (beforeParens.contains(',') || beforeParens.contains('/') || beforeParens.contains('|'))
        if (hasCommaOrSlashModels) return false
        val brandAtStart = extractLeadingBrandAndSeries(beforeParens).brand != null
        val nonCodeDigitPresent = HARDWARE_PART_CODE_REGEX.replace(beforeParens, "").any { it.isDigit() }
        if (brandAtStart && nonCodeDigitPresent) return false
        return true
    }

    private fun hasMultiModelList(line: String): Boolean {
        val afterColon = line.substringBefore(':')
        return PHONE_BRAND_REGEX.containsMatchIn(afterColon) &&
            (afterColon.contains('/') || afterColon.contains('|') || afterColon.contains(','))
    }

    /**
     * Stage 2: Strips trailing explanatory prose parentheticals FIRST while preserving short
     * hardware/region/network/code tags.
     */
    private fun stripProseParentheticals(input: String): ParenStripResult {
        var working = input.trim()
        var preservedTag: String? = null
        var variantNote: String? = null

        // Strip trailing parentheticals from right to left (handles stacked parens cleanly)
        while (true) {
            val match = TRAILING_PAREN_REGEX.find(working) ?: break
            val inner = match.groupValues[1].trim()
            if (isPreservedParenTag(inner)) {
                preservedTag = "($inner)"
                working = working.removeRange(match.range).trim()
            } else if (isProseParenthetical(inner)) {
                variantNote = extractConciseVariantNote(inner)
                working = working.removeRange(match.range).trim()
            } else {
                // Unknown short non-tag paren (e.g. "100% Original", "9020 mAh...") -> strip without losing check
                working = working.removeRange(match.range).trim()
            }
        }

        return ParenStripResult(
            cleanedBody = working.replace(MULTI_SPACE, " ").trim(),
            preservedTag = preservedTag,
            variantNote = variantNote
        )
    }

    private fun isProseParenthetical(inner: String): Boolean {
        val trimmed = inner.trim()
        if (REGION_OR_CODE_PAREN_REGEX.matches(trimmed)) return false
        if (REGION_VARIANT_PAREN_REGEX.matches(trimmed)) return false
        val lower = trimmed.lowercase(Locale.US)
        if (lower.contains(';')) return true
        if (PROSE_PAREN_KEYWORDS.any { lower.contains(it) }) return true
        return trimmed.length > 22 && trimmed.contains(' ')
    }

    private fun extractConciseVariantNote(rawInner: String): String? {
        val clean = rawInner.replace(MULTI_SPACE, " ").trim().trimEnd('.')
        if (clean.isBlank()) return null
        if (clean.contains("100% original", ignoreCase = true) || MAH_VALUE_REGEX.containsMatchIn(clean)) return null
        val segments = clean.split(';').map { it.trim() }.filter { it.isNotBlank() }
        val actionable = segments.firstOrNull { seg ->
            val l = seg.lowercase(Locale.US)
            l.contains("verify") || l.contains("check") || l.contains("confirm") || l.contains("difference")
        }
        return (actionable ?: clean).take(84)
    }

    private fun containsHardRejectMarker(raw: String): Boolean {
        val lower = raw.lowercase(Locale.US)
        return lower.contains("100% original") ||
            lower.contains("add to cart") ||
            lower.contains("buy now") ||
            MAH_VALUE_REGEX.containsMatchIn(raw) ||
            RATING_PAREN_REGEX.containsMatchIn(raw) ||
            raw.contains('₹') || raw.contains('$') || raw.contains('€')
    }

    /**
     * PART 1: Detects leading colon-prefix series labels (e.g.
     * `"Vivo Y20 Series (India & Global): Y20 (V2029), Y20A, ..."`).
     * Returns null when there is no top-level colon in the line.
     */
    private fun resolveColonPrefix(line: String): ColonPrefixResult? {
        var parenDepth = 0
        var bracketDepth = 0
        var colonIdx = -1
        for (i in line.indices) {
            when (line[i]) {
                '(' -> parenDepth++
                ')' -> if (parenDepth > 0) parenDepth--
                '[' -> bracketDepth++
                ']' -> if (bracketDepth > 0) bracketDepth--
                ':' -> if (parenDepth == 0 && bracketDepth == 0) {
                    colonIdx = i
                    break
                }
            }
        }
        if (colonIdx <= 0 || colonIdx >= line.lastIndex) return null
        val left = line.substring(0, colonIdx).trim()
        val right = line.substring(colonIdx + 1).trim()
        if (left.isEmpty() || right.isEmpty()) return null

        val leftLower = left.lowercase(Locale.US)
        if (COLON_PROSE_PREFIX_KEYWORDS.any { leftLower.contains(it) }) {
            return ColonPrefixResult(skipLine = true, rightBody = "", defaultBrand = null)
        }

        val firstBrand = extractFirstRecognizedBrand(left)
        val rightHasBrandModel = PHONE_BRAND_REGEX.containsMatchIn(right) &&
            !INNER_PROSE_WORDS_REGEX.containsMatchIn(right) &&
            !right.endsWith('.')
        // Preserve phone model(s) on the LEFT of ":" when the right side describes part/code specs
        // (e.g. "Vivo T3 5G: Uses B-X7 / B-Z5 battery" or "iQOO Z9 5G: Same cell").
        if (firstBrand != null && !rightHasBrandModel && !leftLower.contains("series")) {
            val leftWithoutCodes = HARDWARE_PART_CODE_REGEX.replace(left, "")
            val leftHasModelDigit = leftWithoutCodes.any { it.isDigit() }
            if (leftHasModelDigit) {
                return ColonPrefixResult(skipLine = false, rightBody = left, defaultBrand = null)
            }
        }
        val isSeriesLabel = firstBrand != null || leftLower.contains("series")
        if (isSeriesLabel) {
            return ColonPrefixResult(skipLine = false, rightBody = right, defaultBrand = firstBrand)
        }

        // Allow clean category prefixes (e.g. "Direct OEM:", "Sibling Brand:", "Unrelated Cross-Brand:", "Other Brands:")
        // when the right side is a clean phone-model list without prose verbs.
        if (rightHasBrandModel && left.length <= 42 && !left.contains('?')) {
            return ColonPrefixResult(skipLine = false, rightBody = right, defaultBrand = null)
        }

        // Unknown non-brand colon prefix (e.g. prose/rule line) -> skip cleanly
        return ColonPrefixResult(skipLine = true, rightBody = "", defaultBrand = null)
    }

    private fun extractFirstRecognizedBrand(text: String): String? {
        val cleaned = text.replace(Regex("[^A-Za-z0-9 ]+"), " ").replace(MULTI_SPACE, " ").trim()
        if (cleaned.isEmpty()) return null
        val tokens = cleaned.split(' ').filter { it.isNotBlank() }
        for (i in tokens.indices) {
            val one = tokens[i].lowercase(Locale.US)
            val two = if (i + 1 < tokens.size) "$one ${tokens[i + 1].lowercase(Locale.US)}" else ""
            BRAND_CANONICAL_MAP[two]?.let { return it }
            BRAND_CANONICAL_MAP[one]?.let { return it }
            SUBSERIES_TO_BRAND[one]?.let { return it }
        }
        return null
    }

    /**
     * Stage 3: Splits outside-parenthesis/bracket multi-model bullets on `,`, `/`, `|`, and `;`
     * while keeping `(4G / 5G)`, `(China V2034A)`, and `[G]` intact.
     */
    private fun splitMultiModelBullet(
        body: String,
        isBullet: Boolean,
        hasMasterBrand: Boolean,
        fromColonSeries: Boolean = false
    ): List<String> {
        // Trim descriptive suffix after "—" / " - " only when the left side contains a brand
        val leftFocus = if (fromColonSeries) {
            body
        } else {
            body.substringBefore('–')
                .substringBefore(" — ")
                .substringBefore(" - ")
                .trim()
        }
        val working = if (!fromColonSeries && leftFocus.length >= 4 && PHONE_BRAND_REGEX.containsMatchIn(leftFocus)) {
            leftFocus
        } else {
            body
        }

        val multiDelims = setOf(',', '/', '|', ';')
        val hasMultiDelim = hasDelimiterOutsideParens(working, multiDelims)
        val hasBrandOrColon = fromColonSeries || PHONE_BRAND_REGEX.containsMatchIn(working)
        val isCleanCommaList = hasDelimiterOutsideParens(working, setOf(',')) && !INNER_PROSE_WORDS_REGEX.containsMatchIn(working)

        return when {
            hasMultiDelim && (fromColonSeries || isBullet || isCleanCommaList || hasDelimiterOutsideParens(working, setOf('/', '|'))) && hasBrandOrColon -> {
                splitOutsideParens(working, multiDelims)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
            }
            isBullet && hasBrandOrColon -> listOf(working)
            isBullet && hasMasterBrand && looksLikeBrandlessModel(working) && working.length <= 28 -> listOf(working)
            working.length <= 48 && PHONE_BRAND_REGEX.containsMatchIn(working) -> listOf(working)
            else -> emptyList()
        }
    }

    private fun hasDelimiterOutsideParens(s: String, delimiters: Set<Char>): Boolean {
        var parenDepth = 0
        var bracketDepth = 0
        for (i in s.indices) {
            when (s[i]) {
                '(' -> parenDepth++
                ')' -> if (parenDepth > 0) parenDepth--
                '[' -> bracketDepth++
                ']' -> if (bracketDepth > 0) bracketDepth--
                in delimiters -> if (parenDepth == 0 && bracketDepth == 0) {
                    val left = s.substring(0, i).trim()
                    val right = s.substring(i + 1).trim()
                    if (left.length >= 2 && right.length >= 2) return true
                }
            }
        }
        return false
    }

    private fun splitOutsideParens(s: String, delimiters: Set<Char>): List<String> {
        val out = mutableListOf<String>()
        var parenDepth = 0
        var bracketDepth = 0
        var start = 0
        for (i in s.indices) {
            when (s[i]) {
                '(' -> parenDepth++
                ')' -> if (parenDepth > 0) parenDepth--
                '[' -> bracketDepth++
                ']' -> if (bracketDepth > 0) bracketDepth--
                in delimiters -> if (parenDepth == 0 && bracketDepth == 0) {
                    val part = s.substring(start, i).trim()
                    if (part.isNotEmpty()) out.add(part)
                    start = i + 1
                }
            }
        }
        val tail = s.substring(start).trim()
        if (tail.isNotEmpty()) out.add(tail)
        return out
    }

    /**
     * Stage 4: Extracts canonical leading brand (including sub-series implication) and optional
     * multi-word series prefix (e.g. `"Redmi Note"`, `"Samsung Galaxy"`).
     */
    private fun extractLeadingBrandAndSeries(raw: String): PrefixContext {
        val clean = raw.replace(MULTI_SPACE, " ").trim()
        val words = clean.split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return PrefixContext(null, null)

        val firstLower = words[0].lowercase(Locale.US)
        val twoWordLower = if (words.size >= 2) "$firstLower ${words[1].lowercase(Locale.US)}" else ""

        val brand = BRAND_CANONICAL_MAP[twoWordLower]
            ?: BRAND_CANONICAL_MAP[firstLower]
            ?: SUBSERIES_TO_BRAND[firstLower]

        if (brand == null) return PrefixContext(null, null)

        val brandWordCount = if (BRAND_CANONICAL_MAP.containsKey(twoWordLower)) 2 else 1
        val nextWord = words.getOrNull(brandWordCount)?.lowercase(Locale.US)
        val seriesPrefix = if (nextWord != null && nextWord in SERIES_KEYWORDS) {
            val formattedSeries = nextWord.replaceFirstChar { it.titlecase(Locale.US) }
            "$brand $formattedSeries"
        } else {
            brand
        }
        return PrefixContext(brand = brand, seriesPrefix = seriesPrefix)
    }

    /**
     * Resolves a canonical lowercase brand key for grouping and cross-brand comparison,
     * unifying aliases (`moto` <-> `motorola`, `mi` <-> `xiaomi`, `rog` <-> `asus`,
     * `redmagic` <-> `nubia`, `xperia` <-> `sony`, `iphone` <-> `apple`, `pixel` <-> `google`,
     * `galaxy` <-> `samsung`, `legion` <-> `lenovo`, `blade` <-> `zte`) while preserving
     * readable display labels like `"Moto G10 Power"`.
     */
    fun canonicalBrandKey(rawNameOrBrand: String): String {
        val clean = rawNameOrBrand.replace(MULTI_SPACE, " ").trim()
        if (clean.isEmpty()) return ""
        val firstWord = clean.substringBefore(' ').lowercase(Locale.US)
        val twoWords = clean.split(' ').take(2).joinToString(" ").lowercase(Locale.US)
        val detected = BRAND_CANONICAL_MAP[twoWords]
            ?: BRAND_CANONICAL_MAP[firstWord]
            ?: SUBSERIES_TO_BRAND[firstWord]
            ?: return ""
        return when (detected.lowercase(Locale.US)) {
            "moto", "motorola" -> "motorola"
            "mi", "xiaomi" -> "xiaomi"
            "rog", "asus" -> "asus"
            "redmagic", "nubia" -> "nubia"
            "xperia", "sony" -> "sony"
            "iphone", "ipad", "apple" -> "apple"
            "pixel", "google" -> "google"
            "galaxy", "samsung" -> "samsung"
            "narzo", "realme" -> "realme"
            "nord", "oneplus", "one plus" -> "oneplus"
            "reno", "find", "oppo" -> "oppo"
            "spark", "pova", "camon", "tecno" -> "tecno"
            "hot", "smart", "infinix" -> "infinix"
            "legion", "lenovo" -> "lenovo"
            "blade", "zte" -> "zte"
            else -> detected.lowercase(Locale.US)
        }
    }

    /**
     * Classifies whether a compatible candidate model belongs to the same brand, a corporate
     * sibling brand (e.g. `Vivo <-> iQOO`, `Lenovo <-> Moto`), or an unrelated cross-brand
     * OEM (e.g. `Vivo <-> Lenovo / Moto`, `Vivo <-> ZTE`).
     */
    fun resolveCrossBrandRelation(
        masterModelOrBrand: String,
        candidateModelOrBrand: String
    ): CrossBrandRelation {
        val masterKey = canonicalBrandKey(masterModelOrBrand)
        val candKey = canonicalBrandKey(candidateModelOrBrand)
        if (masterKey.isBlank() || candKey.isBlank()) return CrossBrandRelation.SAME_BRAND
        if (masterKey == candKey) return CrossBrandRelation.SAME_BRAND
        val sameCorporateGroup = CORPORATE_SIBLING_GROUPS.any { group ->
            masterKey in group && candKey in group
        }
        return if (sameCorporateGroup) CrossBrandRelation.SIBLING_BRAND else CrossBrandRelation.CROSS_BRAND
    }

    private fun applyInheritedPrefix(rawChunk: String, prefix: PrefixContext): String {
        val trimmed = rawChunk.trim()
        val brand = prefix.brand ?: return trimmed
        val series = prefix.seriesPrefix ?: brand

        // Bare number shorthand like "13 Pro" or "13 Pro+" after "Redmi Note 13"
        if (BARE_SERIES_NUM_START_REGEX.containsMatchIn(trimmed)) {
            return "$series $trimmed"
        }
        // Keep sub-series like "Galaxy" when inheriting onto "F14" after "Samsung Galaxy A14"
        if (series.equals("Samsung Galaxy", ignoreCase = true) ||
            series.equals("OnePlus Nord", ignoreCase = true) ||
            series.equals("Realme Narzo", ignoreCase = true)
        ) {
            return "$series $trimmed"
        }
        return "$brand $trimmed"
    }

    private fun looksLikeBrandlessModel(chunk: String): Boolean {
        val trimmed = chunk.trim()
        if (looksLikePartCode(trimmed) || PHONE_MODEL_NUMBER_CODE.matches(trimmed.uppercase(Locale.US))) return false
        return SHORTHAND_MODEL_TOKEN_REGEX.containsMatchIn(trimmed) && !PHONE_BRAND_REGEX.containsMatchIn(trimmed)
    }

    /**
     * Variant-safe dedup comparison key: normalizes `Pro Plus` ↔ `Pro+` and keeps
     * bracket tags (`[G]`, `[IN]`), release years (`(2020)`, `(2021)`), and region codes
     * (`(China V2034A)`) strictly distinct!
     */
    fun dedupComparisonKey(name: String): String {
        val bracketTag = extractTrailingBracketTag(name)
        val base = normalizeModelKey(stripTrailingBracketTag(name)).replace(PRO_PLUS_NORM_REGEX, "PRO+")
        return if (bracketTag != null) "$base $bracketTag".uppercase(Locale.US) else base
    }

    fun baseModelComparisonKey(name: String): String {
        val noBracket = stripTrailingBracketTag(name)
        val noParen = stripTrailingParen(noBracket)
        val noNet = stripTrailingNetworkTag(noParen)
        return dedupComparisonKey(noNet)
    }

    fun tierPriority(tierTag: String?): Int = when (tierTag?.trim()?.lowercase(Locale.US)) {
        "direct" -> 3
        "universal" -> 2
        "verify ic", "verify cutout" -> 1
        else -> 0
    }

    internal fun canMergeVariants(existingName: String, incomingName: String): Boolean {
        val existingBracket = extractTrailingBracketTag(existingName)
        val incomingBracket = extractTrailingBracketTag(incomingName)
        // Keep bracket variants like Vivo Y20s vs Vivo Y20s [G] strictly separate!
        if (!existingBracket.equals(incomingBracket, ignoreCase = true)) return false

        val existingCoreNoBracket = stripTrailingBracketTag(existingName)
        val incomingCoreNoBracket = stripTrailingBracketTag(incomingName)
        val existingParen = extractTrailingParen(existingCoreNoBracket)
        val incomingParen = extractTrailingParen(incomingCoreNoBracket)
        val existingCore = stripTrailingParen(existingCoreNoBracket)
        val incomingCore = stripTrailingParen(incomingCoreNoBracket)
        val existingNet = extractTrailingNetworkTag(existingCore)
        val incomingNet = extractTrailingNetworkTag(incomingCore)

        if (existingNet != null && incomingNet != null && !existingNet.equals(incomingNet, ignoreCase = true)) {
            return false
        }
        val existingIsYear = existingParen != null && isYearParen(existingParen)
        val incomingIsYear = incomingParen != null && isYearParen(incomingParen)
        if (existingIsYear != incomingIsYear) return false

        // Keep multi-word region+code parens like (China V2034A) and explicit region tags like (China variant)/(China)/(India)/(Global) separate from bare models
        val existingInner = existingParen?.removeSurrounding("(", ")")?.trim()?.lowercase(Locale.US)
        val incomingInner = incomingParen?.removeSurrounding("(", ")")?.trim()?.lowercase(Locale.US)
        val regionTags = setOf("china", "cn", "india", "indian", "in", "global", "eu", "us", "intl", "international")
        val existingIsRegion = existingInner != null && (existingInner in regionTags || REGION_VARIANT_PAREN_REGEX.matches(existingInner))
        val incomingIsRegion = incomingInner != null && (incomingInner in regionTags || REGION_VARIANT_PAREN_REGEX.matches(incomingInner))
        if (existingIsRegion != incomingIsRegion) return false

        val existingIsRegionCode = existingParen != null && existingParen.contains(' ') &&
            !NETWORK_SLASH_PAREN_REGEX.matches(existingInner.orEmpty()) &&
            !REGION_VARIANT_PAREN_REGEX.matches(existingInner.orEmpty())
        val incomingIsRegionCode = incomingParen != null && incomingParen.contains(' ') &&
            !NETWORK_SLASH_PAREN_REGEX.matches(incomingInner.orEmpty()) &&
            !REGION_VARIANT_PAREN_REGEX.matches(incomingInner.orEmpty())
        if (existingIsRegionCode != incomingIsRegionCode) return false

        if (existingParen != null && incomingParen != null && !existingParen.equals(incomingParen, ignoreCase = true)) {
            return false
        }
        return true
    }

    internal fun mergeCompatiblePair(
        existing: CompatibleComboModel,
        incoming: CompatibleComboModel,
        incrementHit: Boolean
    ): CompatibleComboModel {
        val existingBracket = extractTrailingBracketTag(existing.name)
        val incomingBracket = extractTrailingBracketTag(incoming.name)
        val mergedBracket = existingBracket ?: incomingBracket

        val existingNoBracket = stripTrailingBracketTag(existing.name)
        val incomingNoBracket = stripTrailingBracketTag(incoming.name)
        val existingParen = extractTrailingParen(existingNoBracket)
        val incomingParen = extractTrailingParen(incomingNoBracket)
        val mergedParen = when {
            existingParen != null && incomingParen != null -> {
                if (existingParen.length >= incomingParen.length) existingParen else incomingParen
            }
            existingParen != null -> existingParen
            else -> incomingParen
        }
        val existingCore = stripTrailingParen(existingNoBracket)
        val incomingCore = stripTrailingParen(incomingNoBracket)
        val existingNet = extractTrailingNetworkTag(existingCore)
        val incomingNet = extractTrailingNetworkTag(incomingCore)
        val existingCoreNoNet = stripTrailingNetworkTag(existingCore)
        val incomingCoreNoNet = stripTrailingNetworkTag(incomingCore)

        // Prefer compact "Pro+" display form over "Pro Plus" when both exist
        val preferredCore = when {
            existingCoreNoNet.contains("Pro+", ignoreCase = true) -> existingCoreNoNet
            incomingCoreNoNet.contains("Pro+", ignoreCase = true) -> incomingCoreNoNet
            existingCoreNoNet.length >= incomingCoreNoNet.length -> existingCoreNoNet
            else -> incomingCoreNoNet
        }
        val mergedNet = existingNet ?: incomingNet
        val rebuiltName = buildString {
            append(preferredCore)
            if (!mergedNet.isNullOrBlank()) {
                append(' ')
                append(mergedNet.uppercase(Locale.US))
            }
            if (!mergedParen.isNullOrBlank()) {
                append(' ')
                append(mergedParen)
            }
            if (!mergedBracket.isNullOrBlank()) {
                append(' ')
                append(mergedBracket)
            }
        }.trim()

        val bestTier = when {
            tierPriority(incoming.tierTag) > tierPriority(existing.tierTag) -> incoming.tierTag
            else -> existing.tierTag ?: incoming.tierTag
        }
        val mergedVariantNote = existing.variantNote?.takeIf { it.isNotBlank() }
            ?: incoming.variantNote?.takeIf { it.isNotBlank() }

        val mergedBrand = existing.canonicalBrand.ifBlank { incoming.canonicalBrand }.ifBlank { canonicalBrandKey(rebuiltName) }
        val mergedRelation = when {
            existing.crossBrandRelation != CrossBrandRelation.SAME_BRAND -> existing.crossBrandRelation
            else -> incoming.crossBrandRelation
        }

        return CompatibleComboModel(
            name = rebuiltName,
            confidence = if (existing.confidence == ComboConfidence.SAME_CODE || incoming.confidence == ComboConfidence.SAME_CODE) {
                ComboConfidence.SAME_CODE
            } else {
                ComboConfidence.VERIFY_FLEX
            },
            note = existing.note.ifBlank { incoming.note },
            marketTag = existing.marketTag ?: incoming.marketTag,
            fitTag = existing.fitTag ?: incoming.fitTag,
            variantNote = mergedVariantNote,
            tierTag = bestTier,
            hitCount = if (incrementHit) existing.hitCount + 1 else maxOf(existing.hitCount, incoming.hitCount),
            canonicalBrand = mergedBrand,
            crossBrandRelation = mergedRelation
        )
    }

    private fun isHeadingLine(line: String): Boolean {
        val trimmed = line.trim()
        if (trimmed.length !in 4..72) return false
        if (trimmed.endsWith('.')) return false
        if (isReferenceDatabaseLine(trimmed)) return false
        if (INNER_PROSE_WORDS_REGEX.containsMatchIn(trimmed)) return false
        // Colon-prefix series lines with models after ":" are data bullets, NOT headings
        if (trimmed.contains(':') && !trimmed.endsWith(':')) {
            val cr = resolveColonPrefix(trimmed)
            if (cr != null && !cr.skipLine && cr.rightBody.isNotBlank()) return false
        }
        val lower = trimmed.lowercase(Locale.US)
        if (trimmed.endsWith(':')) return true
        return lower.contains("sold in india") ||
            lower.contains("global models") ||
            lower.contains("imported models") ||
            lower.contains("international models") ||
            lower.contains("direct drop-in") ||
            lower.contains("direct body fit") ||
            lower.contains("direct oem") ||
            lower.contains("exact same body") ||
            lower.contains("universal aftermarket") ||
            lower.contains("universal case") ||
            lower.contains("extended verify ic") ||
            lower.contains("verify ic") ||
            lower.contains("verify cutout") ||
            lower.contains("check camera") ||
            lower.contains("why it might not match") ||
            lower.contains("important fitment") ||
            lower.contains("tier breakdown")
    }

    private fun inferTierTag(
        sectionHeading: String,
        contextLine: String,
        isCoverPart: Boolean = false
    ): String? {
        val verifyLabel = if (isCoverPart) "Verify Cutout" else "Verify IC"
        val h = sectionHeading.lowercase(Locale.US)
        val headingTier = when {
            h.contains("direct") || h.contains("drop-in") || h.contains("drop in") ||
                h.contains("exact") || h.contains("same body") || h.contains("body fit") ||
                h.contains("oem") || h.contains("service-pack") ||
                h.contains("service pack") -> "Direct"
            h.contains("universal") || h.contains("aftermarket") || h.contains("loose") ||
                h.contains("without-frame") || h.contains("without frame") ||
                h.contains("case listing") || h.contains("catalog group") -> "Universal"
            h.contains("extended") || h.contains("verify ic") || h.contains("verify cutout") ||
                h.contains("check camera") || h.contains("camera cutout") ||
                h.contains("thickness") || h.contains("resolution") ||
                h.contains("multi-model") || h.contains("multi model") -> verifyLabel
            else -> null
        }
        if (headingTier != null) return headingTier

        val c = contextLine.lowercase(Locale.US)
        if (c.length > 180) return null
        return when {
            c.contains("direct drop-in") || c.contains("direct body fit") ||
                c.contains("same body") || c.contains("service-pack") ||
                (OEM_WORD_REGEX.containsMatchIn(c) && !c.contains("aftermarket") && !c.contains("100% original")) -> "Direct"
            c.contains("universal") || c.contains("aftermarket") || c.contains("without-frame") ||
                c.contains("loose") || c.contains("case listing") -> "Universal"
            c.contains("verify ic") || c.contains("verify cutout") || c.contains("check camera") ||
                c.contains("camera cutout") || c.contains("extended match") -> verifyLabel
            else -> null
        }
    }

    private fun inferMarketTag(sectionHeading: String, contextLine: String, modelName: String): String? {
        val h = sectionHeading.lowercase(Locale.US)
        val c = contextLine.lowercase(Locale.US)
        val m = modelName.lowercase(Locale.US)

        val headingHasIndia = h.contains("sold in india") || h.contains("india") || h.contains("indian")
        val headingHasGlobal = h.contains("global") || h.contains("international") || h.contains("imported") || h.contains("china")

        return when {
            headingHasIndia && !headingHasGlobal -> "India"
            headingHasGlobal && !headingHasIndia -> "Global"
            m.contains("(india") || c.contains("(india)") || c.contains("india variant") -> "India"
            m.contains("(global") || m.contains("(china") || c.contains("(global)") || c.contains("(china)") ||
                c.contains("global variant") || c.contains("china variant") || c.contains("imported") -> "Global"
            else -> null
        }
    }

    private fun inferFitTag(sectionHeading: String, contextLine: String): String? {
        val headingTag = if (sectionHeading.isNotBlank() && isHeadingLine(sectionHeading)) {
            val h = sectionHeading.lowercase(Locale.US)
            when {
                h.contains("without-frame") || h.contains("without frame") || h.contains("loose") -> "Without-Frame"
                h.contains("aftermarket") || h.contains("universal") -> "Aftermarket / Universal"
                OEM_WORD_REGEX.containsMatchIn(h) && !h.contains("100% original") -> "OEM"
                else -> null
            }
        } else null
        if (headingTag != null) return headingTag

        val c = contextLine.lowercase(Locale.US)
        // Avoid bleeding tags from prose sentences; only match explicit bullet-level markers
        if (c.length > 140 || INNER_PROSE_WORDS_REGEX.containsMatchIn(c)) return null
        return when {
            c.contains("without-frame") || c.contains("without frame") || c.contains("loose") -> "Without-Frame"
            c.contains("aftermarket") || c.contains("universal") -> "Aftermarket / Universal"
            OEM_WORD_REGEX.containsMatchIn(c) && !c.contains("100% original") -> "OEM"
            else -> null
        }
    }

    fun stripHtmlAndScriptBlocks(raw: String): String {
        if (raw.isEmpty() || !raw.contains('<')) return raw
        return raw.replace(HTML_BLOCK_TAG_REGEX, " ")
    }

    fun containsScriptOrCssNoise(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        return HTML_TAG_NOISE_REGEX.containsMatchIn(trimmed) ||
            CSS_LINE_NOISE_REGEX.containsMatchIn(trimmed)
    }

    private fun containsCssSyntax(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        return HTML_TAG_NOISE_REGEX.containsMatchIn(trimmed) ||
            CSS_HARD_SYNTAX_REGEX.containsMatchIn(trimmed)
    }

    private fun containsJunk(raw: String, allowSemicolonSeparator: Boolean = false): Boolean {
        val lower = raw.lowercase(Locale.US)
        val hasCssOrScript = if (allowSemicolonSeparator) {
            containsScriptOrCssNoise(raw)
        } else {
            containsCssSyntax(raw)
        }
        if (hasCssOrScript) return true
        if (RELEASED_YEAR_REGEX.containsMatchIn(raw)) return true
        if (RATING_PAREN_REGEX.containsMatchIn(raw)) return true
        if (MM_VALUE_REGEX.containsMatchIn(raw)) return true
        if (isReferenceDatabaseLine(raw)) return true
        return JUNK_SUBSTRINGS.any { lower.contains(it) }
    }

    fun isValidDeviceModelName(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.startsWith('-') || trimmed.startsWith('.')) return false
        if (trimmed.contains(':')) return false
        if (containsCssSyntax(trimmed)) return false
        if (ACCESSORY_WORDS_REGEX.containsMatchIn(trimmed)) return false
        if (BANNED_DESCRIPTIVE_MODEL_WORDS_REGEX.containsMatchIn(trimmed)) return false
        if (LEADING_INDIA_PREFIX_REGEX.containsMatchIn(trimmed)) return false
        if (isIpRating(trimmed)) return false
        if (isKnownOemPartCode(trimmed) || isRealHardwareOrModelSku(trimmed) || looksLikePartCode(trimmed)) return false
        return normalizeCandidateModel(trimmed) != null
    }

    fun isGenuineTechnicianNote(line: String, isCoverPart: Boolean = false): Boolean {
        val trimmed = line.trim()
        if (trimmed.length !in 16..140) return false
        val lower = trimmed.lowercase(Locale.US)
        if (trimmed.contains('?')) return false
        if (CONVERSATIONAL_NOTE_REJECTIONS.any { lower.contains(it) }) return false
        if (MARKETING_BOILERPLATE_MARKERS.any { lower.contains(it) }) return false
        if (containsJunk(trimmed) || isPromptEcho(trimmed) || isUiNoiseLine(trimmed) || isReferenceDatabaseLine(trimmed)) return false

        // Reject lines with unmatched parentheses or quotes (truncated scraper fragments)
        val openParens = trimmed.count { it == '(' }
        val closeParens = trimmed.count { it == ')' }
        if (openParens != closeParens) return false
        if (trimmed.count { it == '"' } % 2 != 0) return false

        // Reject conversational openings
        val firstWord = lower.substringBefore(' ').trimEnd(',', ':', ';')
        if (firstWord in NOTE_BANNED_OPENERS) return false

        // Reject fragments ending on dangling prepositions/articles/auxiliaries/conjunctions
        val cleanedEnd = lower.trimEnd('.', ',', ';', ':', '-', ' ', '—', '–')
        val lastWord = cleanedEnd.substringAfterLast(' ')
        if (lastWord in NOTE_DANGLING_ENDINGS) return false
        if (trimmed.endsWith("...") || trimmed.endsWith("…") || trimmed.endsWith(":") || trimmed.endsWith(",")) return false

        if (isCoverPart) {
            if (DISPLAY_ONLY_NOTE_MARKERS.any { lower.contains(it) }) return false
            return COVER_CONCRETE_FITMENT_MARKERS.any { lower.contains(it) }
        }

        return lower.contains("without-frame") ||
            lower.contains("without frame") ||
            lower.contains("with-frame") ||
            lower.contains("with frame") ||
            lower.contains("loose") ||
            lower.contains("amoled") ||
            lower.contains("incell") ||
            lower.contains("tft") ||
            lower.contains("fingerprint") ||
            lower.contains("flex") ||
            lower.contains("connector") ||
            lower.contains("bezel") ||
            lower.contains("ic ") ||
            lower.contains("pasting") ||
            lower.contains("paste")
    }

    private val DISPLAY_ONLY_NOTE_MARKERS = listOf(
        "without-frame", "without frame", "with-frame", "with frame",
        "loose) folder", "folder only", "amoled", "incell", "tft", "display flex",
        "ic revision", "pasting", "paste"
    )

    private val MARKETING_BOILERPLATE_MARKERS = listOf(
        "waterproof", "dustproof", "splash-proof", "splash proof",
        "ip54", "ip64", "ip65", "ip66", "ip67", "ip68", "ip69",
        "military-grade", "drop protection", "scratch-resistant", "scratch resistant",
        "slim fit", "ultra-thin", "ultra thin", "soft tpu", "silicone matte",
        "matte finish", "crystal clear", "transparent back", "anti-yellow", "anti yellow",
        "stylish", "premium look", "best quality", "durable", "lightweight", "washable",
        "easy to install", "easy installation", "comfortable grip", "pocket-friendly",
        "pocket friendly", "everyday protection", "all-round protection", "360 protection",
        "bumper protection", "air cushion", "wallet style", "magnetic closure",
        "card slot", "lanyard", "available in", "multiple colors", "multiple colours",
        "wireless charging friendly", "gift for",
        "dimensity", "snapdragon", "helio", "refresh rate", "120hz", "90hz", "144hz",
        "specs & price", "efficiency helpers", "fastcharge", "fast charge",
        "raised or sliding", "sliding cover", "raised cover", "price in india", "₹"
    )

    private val COVER_CONCRETE_FITMENT_MARKERS = listOf(
        "cutout", "camera bump", "camera island", "camera ring", "camera lens", "camera module",
        "button placement", "volume button", "power button", "alert slider",
        "fingerprint cutout", "side fingerprint", "side-mounted", "ir blaster",
        "speaker cutout", "mic hole", "charging port", "usb-c", "3.5mm", "audio jack",
        "body dimension", "dimensions", "thickness", "height", "width",
        "raised lip", "raised edge", "curved edge", "flat edge",
        "hinge", "fold cutout", "flip cutout", "tight fit", "loose fit",
        "misaligned", "mismatch"
    )

    private val NOTE_DANGLING_ENDINGS = setOf(
        "are", "is", "was", "were", "be", "been", "being",
        "the", "a", "an", "for", "of", "to", "in", "on", "at", "by", "from",
        "and", "or", "but", "with", "without", "into", "than", "that", "which", "may", "can", "will"
    )

    private val NOTE_BANNED_OPENERS = setOf(
        "hi", "hello", "sure", "here", "below", "above", "note", "notes", "please", "sorry",
        "unfortunately", "yes", "no", "well", "actually", "based", "according"
    )

    private fun stripTrailingDomain(input: String): String {
        var cur = input.trim()
        while (TRAILING_DOMAIN_REGEX.containsMatchIn(cur)) {
            cur = cur.replace(TRAILING_DOMAIN_REGEX, "").trim()
        }
        return cur
    }

    private fun isUiNoiseLine(line: String): Boolean {
        val lower = line.lowercase(Locale.US)
        if (lower.startsWith("http://") || lower.startsWith("https://")) return true
        if (lower.length <= 2) return true
        return UI_NOISE_PATTERNS.any { lower == it || (lower.length < 44 && lower.contains(it)) }
    }

    private fun cleanBulletPrefix(line: String): String {
        return line
            .replace("**", "")
            .replace("__", "")
            .replace(BOLD_WRAP_REGEX, "$1")
            .replace(LEADING_BULLET_REGEX, "")
            .trim()
    }

    private fun extractTrailingBracketTag(name: String): String? =
        TRAILING_BRACKET_REGEX.find(name)?.groupValues?.getOrNull(1)?.trim()

    private fun stripTrailingBracketTag(name: String): String =
        name.replace(TRAILING_BRACKET_REGEX, "").trim()

    private fun extractTrailingParen(name: String): String? =
        TRAILING_PAREN_REGEX.find(name)?.groupValues?.getOrNull(1)?.trim()?.let { "($it)" }

    private fun stripTrailingParen(name: String): String =
        name.replace(TRAILING_PAREN_REGEX, "").trim()

    private fun extractTrailingNetworkTag(coreName: String): String? =
        TRAILING_NET_REGEX.find(coreName)?.groupValues?.getOrNull(1)?.uppercase(Locale.US)

    private fun stripTrailingNetworkTag(coreName: String): String =
        coreName.replace(TRAILING_NET_REGEX, "").trim()

    private fun isYearParen(parenWithBounds: String): Boolean {
        val inner = parenWithBounds.trim().removePrefix("(").removeSuffix(")").trim()
        return YEAR_PAREN_REGEX.matches(inner)
    }

    private fun isPreservedParenTag(inner: String): Boolean {
        val trimmed = inner.trim()
        if (trimmed.isEmpty() || trimmed.length > 24) return false
        val lower = trimmed.lowercase(Locale.US)
        if (lower in PRESERVED_REGION_OR_TAG_TOKENS) return true
        if (YEAR_PAREN_REGEX.matches(trimmed)) return true
        if (HARDWARE_CODE_PAREN_REGEX.matches(trimmed)) return true
        if (REGION_OR_CODE_PAREN_REGEX.matches(trimmed)) return true
        if (REGION_VARIANT_PAREN_REGEX.matches(trimmed)) return true
        if (NETWORK_SLASH_PAREN_REGEX.matches(trimmed)) return true
        return false
    }

    private fun normalizeCandidateModel(chunk: String): String? {
        val rawTrimmed = chunk.trim()
        if (rawTrimmed.isEmpty() || rawTrimmed.endsWith('.')) return null
        if (rawTrimmed.startsWith('-') || rawTrimmed.startsWith('.')) return null
        if (rawTrimmed.contains(':')) return null
        if (containsJunk(rawTrimmed)) return null
        if (STRICT_ACCESSORY_PRODUCT_REGEX.containsMatchIn(rawTrimmed)) return null
        if (STORE_DOMAIN_ONLY_REGEX.matches(rawTrimmed)) return null
        if (BARE_NUMBER_REGEX.matches(rawTrimmed)) return null

        var working = cleanModelSuffixesAndDupes(
            stripTrailingDomain(rawTrimmed.replace("**", ""))
                .substringBefore('–')
                .substringBefore(" — ")
                .substringBefore(" - ")
                .trim()
        )

        if (working.length > 60 || working.endsWith('.')) return null
        if (working.startsWith('-') || working.startsWith('.') || working.contains(':')) return null
        if (containsJunk(working)) return null
        if (STRICT_ACCESSORY_PRODUCT_REGEX.containsMatchIn(working)) return null

        // Reject prose sentences on the cleaned chunk before stripping tags
        if (INNER_PROSE_WORDS_REGEX.containsMatchIn(working)) return null

        // Peel trailing bracket tag (`[G]`, `[IN]`) and trailing paren tag (`(2021)`, `(China)`, `(India)`, `(Global)`).
        // Standalone hardware/model-code parens (`(V2321)`, `(I2301)`, `(CPH2725)`) are stripped from displayed names.
        var preservedBracket: String? = null
        var preservedParen: String? = null
        repeat(2) {
            val bMatch = TRAILING_BRACKET_REGEX.find(working)
            if (bMatch != null && preservedBracket == null) {
                preservedBracket = bMatch.groupValues[1].trim()
                working = working.removeRange(bMatch.range).trim()
                return@repeat
            }
            val pMatch = TRAILING_PAREN_REGEX.find(working)
            if (pMatch != null && preservedParen == null) {
                val inner = pMatch.groupValues[1].trim()
                working = working.removeRange(pMatch.range).trim()
                val isStandaloneModelCode = isKnownOemPartCode(inner.uppercase(Locale.US)) ||
                    isRealHardwareOrModelSku(inner.uppercase(Locale.US)) ||
                    PHONE_MODEL_NUMBER_CODE.matches(inner.uppercase(Locale.US))
                val isRedundantNetTag = (inner.equals("5G", ignoreCase = true) && working.endsWith("5G", ignoreCase = true)) ||
                    (inner.equals("4G", ignoreCase = true) && working.endsWith("4G", ignoreCase = true))
                if (!isStandaloneModelCode && !isRedundantNetTag && isPreservedParenTag(inner) && !isIpRating(inner)) {
                    preservedParen = "($inner)"
                }
            }
        }

        working = working.replace(INLINE_PAREN_REGEX, " ")
            .replace(MULTI_SPACE, " ")
            .trim(' ', ',', '.', ';', '-', '/', '*', '•')

        working = stripTrailingDomain(working)
        working = cleanModelSuffixesAndDupes(working)
        // Strip trailing spare-part label attached after a real model (e.g. "Vivo Y200 5G battery" -> "Vivo Y200 5G")
        val strippedPartSuffix = working.replace(SPARE_PART_SUFFIX_WORDS_REGEX, "").trim()
        if (strippedPartSuffix.length >= 3 && strippedPartSuffix != working) {
            working = strippedPartSuffix
        }

        if (working.length !in 3..42) return null
        if (working.startsWith('-') || working.startsWith('.') || working.contains(':')) return null
        if (BARE_NUMBER_REGEX.matches(working)) return null
        if (MAH_VALUE_REGEX.containsMatchIn(working)) return null
        if (containsJunk(working)) return null
        if (ACCESSORY_WORDS_REGEX.containsMatchIn(working)) return null
        if (BANNED_DESCRIPTIVE_MODEL_WORDS_REGEX.containsMatchIn(working)) return null
        if (LEADING_INDIA_PREFIX_REGEX.containsMatchIn(working)) return null
        if (INDIA_GLUED_OUTSIDE_PAREN_REGEX.containsMatchIn(working)) return null
        if (STORE_DOMAIN_ONLY_REGEX.matches(working)) return null
        if (INNER_PROSE_WORDS_REGEX.containsMatchIn(working)) return null

        val words = working.split(' ').filter { it.isNotBlank() }
        if (words.isEmpty() || words.size > 6) return null

        val firstLower = words[0].lowercase(Locale.US)
        if (firstLower in LEADING_PROSE_WORDS) return null
        if (words.last().lowercase(Locale.US) in DANGLING_STOP_WORDS) return null

        // Require every final parsed model to start with a recognized phone/tablet brand name
        // (promoting known sub-series like "Narzo" / "Galaxy" only if needed).
        val twoWordLower = if (words.size >= 2) "$firstLower ${words[1].lowercase(Locale.US)}" else ""
        val brandTwoWord = BRAND_CANONICAL_MAP[twoWordLower]
        val brandOneWord = BRAND_CANONICAL_MAP[firstLower]
        val impliedParentBrand = if (brandTwoWord == null && brandOneWord == null) SUBSERIES_TO_BRAND[firstLower] else null

        val canonicalBrand = brandTwoWord ?: brandOneWord ?: impliedParentBrand ?: return null

        val normalizedWords = when {
            brandTwoWord != null -> listOf(canonicalBrand) + words.drop(2)
            brandOneWord != null -> listOf(canonicalBrand) + words.drop(1)
            else -> listOf(canonicalBrand) + words
        }
        if (normalizedWords.size < 2 || normalizedWords.size > 6) return null

        // Reject standalone IP ratings or hardware/OEM/SKU codes disguised as "Brand <SKU>" (e.g. "Vivo V2502", "OPPO CPH2725", "Vivo B-X7")
        val modelTokens = normalizedWords.drop(1)
        if (modelTokens.any { isIpRating(it) }) return null
        if (modelTokens.size == 1) {
            val soleToken = modelTokens[0].uppercase(Locale.US)
            if (isKnownOemPartCode(soleToken) ||
                isRealHardwareOrModelSku(soleToken) ||
                looksLikePartCode(soleToken) ||
                PHONE_MODEL_NUMBER_CODE.matches(soleToken)
            ) {
                return null
            }
        }
        if (modelTokens.any { tok ->
                val upper = tok.uppercase(Locale.US)
                isKnownBatteryOemCode(upper) || isKnownCcBoardOemCode(upper) || PHONE_MODEL_NUMBER_CODE.matches(upper)
            }
        ) {
            return null
        }

        // Require at least one alphanumeric model identifier (letter+digit/digit) OR recognized tablet series
        val coreJoined = normalizedWords.joinToString(" ")
        val hasDigit = coreJoined.any { it.isDigit() }
        val isRecognizedTabletSeries = RECOGNIZED_TABLET_SERIES_REGEX.containsMatchIn(coreJoined)
        if (!hasDigit && !isRecognizedTabletSeries) {
            return null
        }

        // Reject two unrelated brands glued together (allow Brand + Sub-series like "Samsung Galaxy", "Realme Narzo", "Google Pixel")
        val leadingBrandWordCount = normalizedWords.count { word ->
            BRAND_CANONICAL_MAP.containsKey(word.lowercase(Locale.US))
        }
        if (leadingBrandWordCount >= 2 && normalizedWords.size >= 3) return null

        // NEVER title-case model suffixes (preserve Y20A, Y20i, Y20G, Y20s, Y20T, U1x, V50e, etc. verbatim!)
        val finalCandidate = buildString {
            append(coreJoined)
            if (!preservedParen.isNullOrBlank()) {
                append(' ')
                append(preservedParen)
            }
            if (!preservedBracket.isNullOrBlank()) {
                append(' ')
                append(preservedBracket)
            }
        }.trim()
        if (finalCandidate.length > 64 || finalCandidate.endsWith('.') || finalCandidate.contains(':')) return null
        if (BANNED_DESCRIPTIVE_MODEL_WORDS_REGEX.containsMatchIn(finalCandidate)) return null
        if (isKnownOemPartCode(finalCandidate) || isRealHardwareOrModelSku(finalCandidate) || looksLikePartCode(finalCandidate)) return null
        return finalCandidate
    }

    private fun inferConfidence(
        contextLine: String,
        extractedPartCodes: List<String>,
        queryIsCode: Boolean,
        normalizedQuery: String
    ): ComboConfidence {
        val upper = contextLine.uppercase(Locale.US)
        if (queryIsCode && looksLikePartCode(normalizedQuery)) {
            return ComboConfidence.SAME_CODE
        }
        if (extractedPartCodes.any { code -> upper.contains(code) }) {
            return ComboConfidence.SAME_CODE
        }
        return ComboConfidence.VERIFY_FLEX
    }

    private fun extractShortNote(line: String, rawChunk: String, modelName: String): String {
        val paren = if (rawChunk.contains('(') && rawChunk.contains(')')) {
            rawChunk.substringAfter('(').substringBefore(')').trim()
        } else if (line.contains('(') && line.contains(')')) {
            line.substringAfter('(').substringBefore(')').trim()
        } else ""
        if (paren.length in 3..36 &&
            !paren.equals(modelName, ignoreCase = true) &&
            !isPreservedParenTag(paren) &&
            !modelName.contains("($paren)", ignoreCase = true) &&
            !containsJunk(paren) &&
            !CONVERSATIONAL_NOTE_REJECTIONS.any { paren.lowercase(Locale.US).contains(it) }
        ) {
            return paren
        }
        val modelCode = MODEL_CODE_REGEX.find(line)?.groupValues?.getOrNull(1).orEmpty()
        if (modelCode.isNotBlank() &&
            !modelName.contains(modelCode, ignoreCase = true) &&
            !looksLikePartCode(modelCode) &&
            !containsJunk(modelCode)
        ) {
            return modelCode
        }
        return ""
    }

    /**
     * Strips product/panel/duplicate suffixes (`-AMOLED`, `-LCD`, `-OLED`, `-IPS`, `-TFT`,
     * `-Display`, `-Battery`, `-Frame`, `-Cover`, `-Combo`, `-Folder`, `-Original`, `-OEM`,
     * `-FastCharge`, `-Specs`), redundant `(5G)`/`(4G)` duplicates, and trailing standalone
     * model-code parentheticals like `(V2321)` / `(I2301)` / `(CPH2725)`.
     */
    fun cleanModelSuffixesAndDupes(raw: String): String {
        var cur = raw.trim()
        if (cur.isEmpty()) return ""
        cur = cur.replace(DUPLICATE_NETWORK_PAREN_REGEX, "$1")
        while (TRAILING_MODEL_CODE_PAREN_REGEX.containsMatchIn(cur)) {
            cur = cur.replace(TRAILING_MODEL_CODE_PAREN_REGEX, "").trim()
        }
        cur = cur.replace(DUPLICATE_NETWORK_PAREN_REGEX, "$1")
        var prev: String
        do {
            prev = cur
            // Preserve genuine core names: strip only when suffix is attached after a model identifier
            val candidate = cur.replace(PRODUCT_PANEL_SUFFIX_REGEX, "").trim()
            if (candidate.length >= 4 && candidate.any { it.isDigit() }) {
                cur = candidate
            }
        } while (cur != prev)
        return cur.replace(MULTI_SPACE, " ").trim()
    }

    /**
     * Produces a clean GSMArena / Smartprix lookup slug for photo & spec hydration while
     * stripping panel/part suffixes, duplicate `(5G)` tags, trailing model codes, expanding
     * `Moto ` -> `Motorola Moto `, and `+` -> ` Plus `.
     */
    fun buildLookupSlug(model: String): String {
        val stripped = cleanModelSuffixesAndDupes(model)
            .replace(ALL_PAREN_OR_BRACKET_REGEX, " ")
            .replace(MULTI_SPACE, " ")
            .trim()
        if (stripped.isEmpty()) return ""
        val expandedMoto = if (LEADING_MOTO_SLUG_REGEX.containsMatchIn(stripped)) {
            "Motorola Moto " + stripped.replaceFirst(LEADING_MOTO_SLUG_REGEX, "")
        } else {
            stripped
        }
        return expandedMoto
            .replace("+", " Plus ")
            .replace(MULTI_SPACE, " ")
            .trim()
    }

    /**
     * Ranks extracted OEM hardware codes so genuine battery/board codes (`B-`, `BLP`, `EB-B`,
     * `HQ-`, `BM`, `BN`, `BP`, `SB18`, `BA`, `BB`) ALWAYS precede chassis/phone SKUs
     * (`V2407`, `I2214`, `CPH2725`, `RMX3890`, `SM-A546B`), while rejecting IP ratings.
     * For Covers, NEVER pivot on bare phone model numbers like `V2321` / `I2301` / `CPH2725`.
     */
    fun prioritizePivotCodes(
        codes: List<String>,
        limit: Int = 2,
        isCoverPart: Boolean = false,
        queryModel: String = "",
        alreadyPivoted: Set<String> = emptySet(),
        partType: SparePartType? = null
    ): List<String> {
        if (limit <= 0) return emptyList()
        val normQuery = if (queryModel.isNotBlank()) normalizeModelKey(queryModel) else ""
        val pivotedUpper = alreadyPivoted.map { it.trim().uppercase(Locale.US) }.toSet()
        val filtered = codes
            .map { it.trim().uppercase(Locale.US) }
            .filter { code ->
                code.length >= 4 &&
                    code !in pivotedUpper &&
                    (normQuery.isEmpty() || !code.equals(normQuery, ignoreCase = true)) &&
                    !isIpRating(code) &&
                    code !in EXCLUDED_PART_CODES
            }
            .distinct()

        if (isCoverPart || partType?.isCover == true) {
            return filtered
                .filter { isKnownOemPartCode(it) && !PHONE_MODEL_NUMBER_CODE.matches(it) }
                .take(limit)
        }

        return filtered
            .filter { isKnownOemPartCode(it) || isRealHardwareOrModelSku(it) || looksLikePartCode(it) }
            .sortedBy { code ->
                when (partType) {
                    SparePartType.BATTERY -> when {
                        isKnownBatteryOemCode(code) -> 0
                        isKnownOemPartCode(code) -> 1
                        isRealHardwareOrModelSku(code) && looksLikePartCode(code) -> 2
                        looksLikePartCode(code) -> 3
                        else -> 4
                    }
                    SparePartType.CC_BOARD -> when {
                        isKnownCcBoardOemCode(code) -> 0
                        isKnownOemPartCode(code) -> 1
                        isRealHardwareOrModelSku(code) && looksLikePartCode(code) -> 2
                        looksLikePartCode(code) -> 3
                        else -> 4
                    }
                    else -> when {
                        isKnownOemPartCode(code) -> 0
                        isRealHardwareOrModelSku(code) && looksLikePartCode(code) -> 1
                        looksLikePartCode(code) -> 2
                        else -> 3
                    }
                }
            }
            .take(limit)
    }

    /**
     * Strict schema-normalizing entry point that strips CSS/script/tag/prose noise, preserves
     * `(China)`, `(India)`, `(Global)`, `(20xx)`, and `[G]` tags in `dedupKey`, maps `Moto` ↔
     * `Motorola` canonically, classifies cross-brand relations, builds `lookupSlug` values, and
     * sorts by `hitCount DESC`, `tier.rank DESC`, `crossBrandRelation.ordinal ASC`, `displayModel ASC`.
     */
    fun parseAndNormalize(
        masterModel: String,
        rawLines: List<String>,
        rawSources: List<String> = emptyList(),
        defaultTier: FitmentTier = FitmentTier.VERIFY,
        isCoverPart: Boolean = false
    ): NormalizedPartSchema {
        val cleanMaster = normalizeModelKey(masterModel)
        val displayMaster = cleanMaster.ifBlank { masterModel.trim().uppercase(Locale.US) }
        val sanitizedLines = rawLines
            .map { stripHtmlAndScriptBlocks(it).trim() }
            .filter { it.isNotEmpty() && !containsScriptOrCssNoise(it) }
        val cleanSources = rawSources
            .map { it.trim() }
            .filter { it.isNotEmpty() && !containsScriptOrCssNoise(it) }
            .distinct()

        val extracted = extractComboResult(
            rawText = sanitizedLines.joinToString("\n"),
            queryModel = displayMaster,
            partType = ComboPartType.DISPLAY_COMBO,
            sourceUrl = "",
            bullets = sanitizedLines,
            defaultTierTag = when (defaultTier) {
                FitmentTier.DIRECT -> "Direct"
                FitmentTier.UNIVERSAL -> "Universal"
                FitmentTier.VERIFY -> if (isCoverPart) "Verify Cutout" else "Verify IC"
            },
            isCoverPart = isCoverPart
        )

        val normalizedModels = extracted.compatibleModels
            .map { item ->
                val canonBrand = item.canonicalBrand.ifBlank { canonicalBrandKey(item.name) }
                val readableBrand = extractLeadingBrandAndSeries(item.name).brand
                    ?: BRAND_CANONICAL_MAP[canonBrand]
                    ?: canonBrand.replaceFirstChar { it.titlecase(Locale.US) }
                val tier = if (item.tierTag.isNullOrBlank()) {
                    defaultTier
                } else {
                    FitmentTier.fromTierTag(item.tierTag, isCoverPart = isCoverPart)
                }
                val relation = resolveCrossBrandRelation(displayMaster, item.name)
                NormalizedDeviceMatch(
                    displayModel = item.name,
                    lookupSlug = buildLookupSlug(item.name),
                    dedupKey = dedupComparisonKey(item.name),
                    brand = readableBrand,
                    canonicalBrand = canonBrand,
                    crossBrandRelation = relation,
                    tier = tier,
                    hitCount = item.hitCount.coerceAtLeast(1),
                    sources = cleanSources
                )
            }

        val fresh = NormalizedPartSchema(
            masterModel = displayMaster,
            models = normalizedModels,
            partCodes = extracted.partCodes.filter { !isIpRating(it) }.distinctBy { it.uppercase(Locale.US) },
            sources = cleanSources,
            notes = extracted.notes.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !containsScriptOrCssNoise(it) }
                .distinct()
                .take(4)
                .toList()
        )
        return mergeNormalizedSchemas(NormalizedPartSchema(masterModel = displayMaster), fresh)
    }

    /**
     * Cumulatively unions two [NormalizedPartSchema] snapshots by `dedupKey`, summing `hitCount`,
     * keeping the highest [FitmentTier], preserving the richer `displayModel`, unioning `sources`,
     * `partCodes`, and `notes`, and sorting strictly by `hitCount DESC`, `tier.rank DESC`,
     * `crossBrandRelation.ordinal ASC`, `displayModel ASC`.
     */
    fun mergeNormalizedSchemas(
        existing: NormalizedPartSchema,
        incoming: NormalizedPartSchema
    ): NormalizedPartSchema {
        val byKey = linkedMapOf<String, NormalizedDeviceMatch>()

        fun absorb(item: NormalizedDeviceMatch, sumHits: Boolean) {
            val key = item.dedupKey.ifBlank { dedupComparisonKey(item.displayModel) }
            val prev = byKey[key]
            if (prev == null) {
                byKey[key] = item.copy(dedupKey = key, sources = item.sources.distinct())
            } else {
                val bestDisplay = when {
                    prev.displayModel.contains("Pro+", ignoreCase = true) -> prev.displayModel
                    item.displayModel.contains("Pro+", ignoreCase = true) -> item.displayModel
                    item.displayModel.length > prev.displayModel.length -> item.displayModel
                    else -> prev.displayModel
                }
                val bestTier = if (item.tier.rank > prev.tier.rank) item.tier else prev.tier
                val bestRelation = if (prev.crossBrandRelation.ordinal <= item.crossBrandRelation.ordinal) {
                    prev.crossBrandRelation
                } else {
                    item.crossBrandRelation
                }
                byKey[key] = prev.copy(
                    displayModel = bestDisplay,
                    lookupSlug = buildLookupSlug(bestDisplay).ifBlank { prev.lookupSlug },
                    brand = prev.brand.ifBlank { item.brand },
                    canonicalBrand = prev.canonicalBrand.ifBlank { item.canonicalBrand },
                    crossBrandRelation = bestRelation,
                    tier = bestTier,
                    hitCount = if (sumHits) prev.hitCount + item.hitCount.coerceAtLeast(1) else maxOf(prev.hitCount, item.hitCount),
                    sources = (prev.sources + item.sources).distinct()
                )
            }
        }

        existing.models.forEach { absorb(it, sumHits = false) }
        val seenIncomingKeys = mutableSetOf<String>()
        incoming.models.forEach { item ->
            val key = item.dedupKey.ifBlank { dedupComparisonKey(item.displayModel) }
            val shouldSum = seenIncomingKeys.add(key)
            absorb(item, sumHits = shouldSum)
        }

        val sortedModels = byKey.values.sortedWith(
            compareByDescending<NormalizedDeviceMatch> { it.hitCount }
                .thenByDescending { it.tier.rank }
                .thenBy { it.crossBrandRelation.ordinal }
                .thenBy { it.displayModel.lowercase(Locale.US) }
        )

        return NormalizedPartSchema(
            masterModel = existing.masterModel.ifBlank { incoming.masterModel },
            models = sortedModels,
            partCodes = (existing.partCodes + incoming.partCodes)
                .map { it.trim() }
                .filter { it.isNotEmpty() && !isIpRating(it) }
                .distinctBy { it.uppercase(Locale.US) },
            sources = (existing.sources + incoming.sources).distinct(),
            notes = (existing.notes + incoming.notes).distinct().take(4)
        )
    }
}
