package com.glassfinderpro.aakif

import java.util.Locale

/**
 * Single shared glass-type blocklist applied right after loading catalog data (both live
 * network responses and saved offline Room / disk caches), strictly BEFORE indexing, matching,
 * merging, counting, autocomplete suggestions, voice catalog snapshots, Copy, WhatsApp, and Share.
 *
 * Blocks all spellings of **Matte UV** and **Privacy UV** (ignoring case, spaces, hyphens, and
 * underscores) while preserving normal **UV**, **UV 3 in 1**, **Privacy Glass**, **Arc Privacy**,
 * **3D Full Glue**, **AG**, **HD**, **300C BDL**, and all other valid glass types.
 */
object BlockedGlassTypeFilter {

    private val SEPARATOR_REGEX = Regex("""[\s\-_\u00A0/]+""")
    private val TOKEN_SPLIT_REGEX = Regex("""[^a-z0-9]+""")

    private val BLOCKED_COMPACT_SUBSTRINGS = listOf(
        "matteuv",
        "uvmatte",
        "matuv",
        "uvmat",
        "privacyuv",
        "uvprivacy",
        "priyacyuv",
        "uvpriyacy",
        "antispyuv",
        "uvantispy",
        "peepuv",
        "uvpeep"
    )

    private val MATTE_OR_PRIVACY_TOKENS = setOf(
        "matte", "mat", "privacy", "priyacy", "antispy", "peep"
    )

    /**
     * Returns true if [rawGlassType] refers to any spelling of Matte UV or Privacy UV
     * (e.g., `"ONE MINUTE MATTE UV GLASS"`, `"ONE MINUTE PRIVACY UV GLASS"`, `"Matte-UV"`,
     * `"UV Matte"`, `"Privacy-UV"`, `"UV Privacy"`, `"Matte 3D UV"`).
     *
     * Returns false for normal `"UV GLASS"`, `"ONE MINUTE UV GLASS"`, `"PRINCE GLASS UV GLASS"`,
     * `"ONE MINUTE UV 3 IN 1"`, `"PRIVACY GLASS"`, `"PRIVACY BDL"`, `"3D FULL GLUE PRIVACY"`,
     * `"360°PRIYACY"`, `"ONE MINUTE ARC PRIVACY GLASS"`, etc.
     */
    fun isBlockedGlassType(rawGlassType: String?): Boolean {
        if (rawGlassType.isNullOrBlank()) return false
        val lower = rawGlassType.lowercase(Locale.ROOT)
        val compact = SEPARATOR_REGEX.replace(lower, "")
        if (BLOCKED_COMPACT_SUBSTRINGS.any { compact.contains(it) }) {
            return true
        }
        val tokens = TOKEN_SPLIT_REGEX.split(lower).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return false
        val hasUv = tokens.any { it == "uv" }
        if (!hasUv) return false
        return tokens.any { it in MATTE_OR_PRIVACY_TOKENS }
    }

    fun isBlockedMeiboProduct(product: ProductItem): Boolean {
        return isBlockedGlassType(product.categoryTitle) ||
            isBlockedGlassType(product.title) ||
            isBlockedGlassType(product.description) ||
            isBlockedGlassType("${product.categoryTitle} ${product.title}")
    }

    fun isBlockedMeiboCategory(category: CategoryItem): Boolean {
        return isBlockedGlassType(category.title) ||
            isBlockedGlassType(category.parentTitle) ||
            isBlockedGlassType("${category.parentTitle.orEmpty()} ${category.title}")
    }

    fun isBlockedNeMinuteItem(item: NEMinuteItem): Boolean {
        return isBlockedGlassType(item.title) ||
            isBlockedGlassType(item.type) ||
            isBlockedGlassType("${item.title} ${item.type}")
    }

    fun filterAllowedMeiboProducts(products: List<ProductItem>): List<ProductItem> {
        if (products.isEmpty()) return emptyList()
        return products.filterNot(::isBlockedMeiboProduct)
    }

    fun filterAllowedMeiboCategories(categories: List<CategoryItem>): List<CategoryItem> {
        if (categories.isEmpty()) return emptyList()
        return categories.filterNot(::isBlockedMeiboCategory)
    }

    fun filterAllowedNeMinuteItems(items: List<NEMinuteItem>): List<NEMinuteItem> {
        if (items.isEmpty()) return emptyList()
        return items.filterNot(::isBlockedNeMinuteItem)
    }
}
