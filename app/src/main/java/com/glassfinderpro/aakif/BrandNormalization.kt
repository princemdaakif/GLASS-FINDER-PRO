package com.glassfinderpro.aakif

import java.util.Locale

/**
 * Shared brand-prefix, compound sub-brand, and exact model normalization utilities
 * used by both the pre-built catalog search index and GSMArena model matcher.
 *
 * Key guarantees:
 * - Treats "CMF Phone 2 Pro" and "Nothing CMF Phone 2 Pro" as the exact same device.
 * - Treats "Redmi Note 13" and "Xiaomi Redmi Note 13", "POCO X6" and "Xiaomi POCO X6",
 *   "iQOO Z7" and "vivo iQOO Z7", "Galaxy S24" and "Samsung Galaxy S24",
 *   "Moto G54" and "Motorola Moto G54" consistently.
 * - Keeps distinct variants (e.g. V80, V80 FE, V80 Lite, Y04, Y04S, Y104) strictly separate.
 * - Keeps conflicting explicit brands separate (e.g. Samsung A55 != vivo A55, Xiaomi 13 != Redmi 13).
 */
internal object BrandNormalization {

    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    private val COMPOUND_PARENT_SUBBRANDS: Map<String, Set<String>> = mapOf(
        "nothing" to setOf("cmf"),
        "xiaomi" to setOf("redmi", "poco"),
        "vivo" to setOf("iqoo"),
        "samsung" to setOf("galaxy"),
        "motorola" to setOf("moto"),
        "apple" to setOf("iphone", "ipad"),
        "google" to setOf("pixel"),
        "oppo" to setOf("realme"),
        "huawei" to setOf("honor")
    )

    private val SUBBRAND_DEFAULT_PARENT: Map<String, String> = mapOf(
        "cmf" to "nothing",
        "redmi" to "xiaomi",
        "poco" to "xiaomi",
        "iqoo" to "vivo",
        "galaxy" to "samsung",
        "moto" to "motorola",
        "mt" to "motorola",
        "iphone" to "apple",
        "ipad" to "apple",
        "pixel" to "google"
    )

    private val ALL_LEADING_BRANDS: List<String> = listOf(
        "hmd global",
        "sony ericsson",
        "one plus",
        "motorola",
        "microsoft",
        "blackberry",
        "samsung",
        "oneplus",
        "infinix",
        "nothing",
        "micromax",
        "alcatel",
        "karbonn",
        "lenovo",
        "xiaomi",
        "realme",
        "google",
        "huawei",
        "gionee",
        "apple",
        "honor",
        "nokia",
        "tecno",
        "meizu",
        "sharp",
        "intex",
        "redmi",
        "vivo",
        "oppo",
        "iqoo",
        "poco",
        "asus",
        "sony",
        "itel",
        "lava",
        "moto",
        "hmd",
        "zte",
        "htc",
        "tcl",
        "cmf",
        "galaxy",
        "pixel",
        "iphone",
        "ipad",
        "1+",
        "mt",
        "mi",
        "lg"
    )

    private val UNSPACED_LEADING_BRANDS: List<String> = listOf(
        "motorola",
        "microsoft",
        "blackberry",
        "samsung",
        "oneplus",
        "infinix",
        "nothing",
        "micromax",
        "alcatel",
        "karbonn",
        "lenovo",
        "xiaomi",
        "realme",
        "google",
        "huawei",
        "gionee",
        "apple",
        "honor",
        "nokia",
        "tecno",
        "meizu",
        "sharp",
        "intex",
        "redmi",
        "vivo",
        "oppo",
        "iqoo",
        "poco",
        "asus",
        "sony",
        "itel",
        "lava",
        "moto",
        "hmd",
        "zte",
        "htc",
        "tcl",
        "cmf",
        "galaxy",
        "pixel",
        "iphone",
        "ipad",
        "1+"
    )

    // Sub-brands that are distinct product lines within a parent OEM (do not collapse Xiaomi 13 with Redmi 13,
    // or vivo Y04 with iQOO Y04), whereas Samsung/Galaxy and Motorola/Moto share one unified line.
    private val COLLAPSIBLE_TO_PARENT = setOf("galaxy", "moto", "mt")
    private val KEEP_LINE_IN_COMPACT = setOf("pixel", "iphone", "ipad")

    data class ModelIdentity(
        val originalTrimmed: String,
        val fullCompact: String,
        val brand: String?,
        val parentBrand: String?,
        val subBrand: String?,
        val subBrandCompact: String,
        val strippedCompact: String
    )

    fun compactAlnum(value: String): String {
        if (value.isBlank()) return ""
        val sb = StringBuilder(value.length)
        for (ch in value) {
            if (ch.isLetterOrDigit() || ch == '+') {
                sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString()
    }

    fun compactIgnoreSpaces(value: String): String =
        value.trim().lowercase(Locale.ROOT).replace(MULTI_SPACE_REGEX, "")

    private fun extractSingleLeadingPrefix(text: String): Pair<String?, String> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null to ""
        val lower = trimmed.lowercase(Locale.ROOT)
        for (prefix in ALL_LEADING_BRANDS) {
            if (lower == prefix) {
                return prefix to ""
            }
            if (lower.startsWith("$prefix ") || lower.startsWith("$prefix-")) {
                val rest = trimmed.substring(prefix.length).trimStart(' ', '-')
                if (rest.isNotBlank()) {
                    return prefix to rest
                }
            }
        }
        for (prefix in UNSPACED_LEADING_BRANDS) {
            if (lower.startsWith(prefix) && lower.length > prefix.length) {
                val rest = trimmed.substring(prefix.length).trimStart(' ', '-')
                if (rest.isNotBlank()) {
                    return prefix to rest
                }
            }
        }
        return null to trimmed
    }

    fun parseIdentity(raw: String, explicitBrand: String? = null): ModelIdentity {
        val trimmed = MULTI_SPACE_REGEX.replace(raw.trim(), " ")
        if (trimmed.isEmpty()) {
            return ModelIdentity("", "", null, null, null, "", "")
        }

        val fullCompact = compactAlnum(trimmed)
        var (firstPrefix, remAfterFirst) = extractSingleLeadingPrefix(trimmed)

        if (firstPrefix == null && !explicitBrand.isNullOrBlank()) {
            val expLower = explicitBrand.trim().lowercase(Locale.ROOT)
            val expRest = trimmed
            firstPrefix = normalizePrimaryBrandToken(expLower)
            remAfterFirst = expRest
        }

        if (firstPrefix == null) {
            return ModelIdentity(
                originalTrimmed = trimmed,
                fullCompact = fullCompact,
                brand = null,
                parentBrand = null,
                subBrand = null,
                subBrandCompact = fullCompact,
                strippedCompact = fullCompact
            )
        }

        val normFirst = normalizePrimaryBrandToken(firstPrefix)
        val (secondPrefix, remAfterSecond) = extractSingleLeadingPrefix(remAfterFirst)
        val allowedSubs = COMPOUND_PARENT_SUBBRANDS[normFirst].orEmpty()

        val effectiveParent: String?
        val effectiveBrand: String
        val effectiveSubBrand: String?
        val strippedRemainder: String
        val displayWithoutParentWrapper: String

        if (secondPrefix != null && secondPrefix in allowedSubs) {
            effectiveParent = normFirst
            effectiveSubBrand = secondPrefix
            effectiveBrand = when {
                secondPrefix in COLLAPSIBLE_TO_PARENT -> normFirst
                else -> secondPrefix
            }
            strippedRemainder = if (secondPrefix in KEEP_LINE_IN_COMPACT) {
                remAfterFirst
            } else {
                remAfterSecond
            }
            displayWithoutParentWrapper = remAfterFirst
        } else {
            effectiveParent = SUBBRAND_DEFAULT_PARENT[normFirst]
            effectiveSubBrand = if (normFirst in SUBBRAND_DEFAULT_PARENT) normFirst else null
            effectiveBrand = when {
                normFirst in COLLAPSIBLE_TO_PARENT && effectiveParent != null -> effectiveParent
                normFirst in KEEP_LINE_IN_COMPACT && effectiveParent != null -> effectiveParent
                else -> normFirst
            }
            strippedRemainder = if (normFirst in KEEP_LINE_IN_COMPACT) {
                trimmed
            } else {
                remAfterFirst
            }
            displayWithoutParentWrapper = trimmed
        }

        val strippedCompact = compactAlnum(strippedRemainder).ifBlank { fullCompact }
        val subCompact = if (effectiveBrand != effectiveParent && effectiveSubBrand != null) {
            compactAlnum(displayWithoutParentWrapper)
        } else {
            strippedCompact
        }

        return ModelIdentity(
            originalTrimmed = trimmed,
            fullCompact = fullCompact,
            brand = effectiveBrand,
            parentBrand = effectiveParent ?: effectiveBrand,
            subBrand = effectiveSubBrand,
            subBrandCompact = subCompact.ifBlank { strippedCompact },
            strippedCompact = strippedCompact
        )
    }

    private fun normalizePrimaryBrandToken(raw: String): String = when (raw.lowercase(Locale.ROOT).trim()) {
        "mt", "moto" -> "motorola"
        "1+", "one plus" -> "oneplus"
        "galaxy" -> "samsung"
        "hmd global" -> "hmd"
        "mi" -> "xiaomi"
        else -> raw.lowercase(Locale.ROOT).trim()
    }

    fun brandsCompatible(a: ModelIdentity, b: ModelIdentity): Boolean {
        val brandA = a.brand ?: return true
        val brandB = b.brand ?: return true
        if (brandA == brandB) return true
        // Treat Samsung <-> Samsung Galaxy and Motorola <-> Moto as same brand;
        // Treat parent OEM + explicit subbrand only if one actually didn't add a conflicting subbrand
        // (e.g., Xiaomi Redmi Note 13 vs Redmi Note 13 ALREADY both have brand="redmi";
        // CMF Phone 2 Pro vs Nothing CMF Phone 2 Pro ALREADY both have brand="cmf").
        return false
    }

    /**
     * Exact match between two models ignoring case, spaces, and brand/compound brand prefixes,
     * while strictly separating variants (V80 != V80 FE != V80 Lite) and conflicting brands
     * (Samsung A55 != vivo A55, Xiaomi 13 != Redmi 13).
     */
    fun isExactMatch(a: ModelIdentity, b: ModelIdentity): Boolean {
        if (a.fullCompact.isEmpty() || b.fullCompact.isEmpty()) return false
        if (a.fullCompact == b.fullCompact) return true
        if (!brandsCompatible(a, b)) return false
        if (a.subBrandCompact.isNotEmpty() && a.subBrandCompact == b.subBrandCompact) return true
        if (a.strippedCompact.length >= 2 && a.strippedCompact == b.strippedCompact) {
            // Ensure e.g. "Nothing Phone 2a" doesn't collide across unrelated brands when both have brands,
            // already guaranteed by brandsCompatible(a, b) above!
            return true
        }
        return false
    }

    fun formatBrandDisplay(identity: ModelIdentity): String {
        val raw = identity.subBrand?.takeIf { identity.brand == identity.subBrand }
            ?: identity.brand
            ?: return ""
        return when (raw.lowercase(Locale.ROOT)) {
            "oppo" -> "OPPO"
            "poco" -> "POCO"
            "iqoo" -> "iQOO"
            "htc" -> "HTC"
            "zte" -> "ZTE"
            "tcl" -> "TCL"
            "hmd" -> "HMD"
            "cmf" -> "CMF"
            "lg" -> "LG"
            "oneplus" -> "OnePlus"
            "" -> ""
            else -> raw.replaceFirstChar { it.uppercase(Locale.ROOT) }
        }
    }
}
