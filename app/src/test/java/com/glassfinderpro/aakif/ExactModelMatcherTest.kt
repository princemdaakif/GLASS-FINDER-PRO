package com.glassfinderpro.aakif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExactModelMatcherTest {

    @Test
    fun t5_doesNotMatch_t5x() {
        assertFalse(ExactModelMatcher.isExactMatch("T5x", "T5"))
        assertFalse(ExactModelMatcher.isExactMatch("T5", "T5x"))
        assertFalse(ExactModelMatcher.isExactMatch("Vivo T5x", "Vivo T5"))
        assertFalse(ExactModelMatcher.isExactMatch("Vivo T5x 5G", "Vivo T5"))
        assertFalse(ExactModelMatcher.isExactMatch("Vivo T5 5G", "Vivo T5x"))
    }

    @Test
    fun a6_a6x_a6Pro_areStrictlyDistinct() {
        assertFalse(ExactModelMatcher.isExactMatch("A6x", "A6"))
        assertFalse(ExactModelMatcher.isExactMatch("A6", "A6x"))
        assertFalse(ExactModelMatcher.isExactMatch("A6 Pro", "A6"))
        assertFalse(ExactModelMatcher.isExactMatch("A6", "A6 Pro"))
        assertFalse(ExactModelMatcher.isExactMatch("A6 Pro", "A6x"))
        assertFalse(ExactModelMatcher.isExactMatch("A6x", "A6 Pro"))

        assertFalse(ExactModelMatcher.isExactMatch("Oppo A6x", "Oppo A6"))
        assertFalse(ExactModelMatcher.isExactMatch("Oppo A6 Pro", "Oppo A6"))
        assertFalse(ExactModelMatcher.isExactMatch("Oppo A6 Pro", "Oppo A6x"))
    }

    @Test
    fun v80_doesNotMatch_v80Lite() {
        assertFalse(ExactModelMatcher.isExactMatch("V80 Lite", "V80"))
        assertFalse(ExactModelMatcher.isExactMatch("V80", "V80 Lite"))
        assertFalse(ExactModelMatcher.isExactMatch("Vivo V80 Lite 5G", "Vivo V80"))
        assertFalse(ExactModelMatcher.isExactMatch("Vivo V80 FE", "Vivo V80"))
    }

    @Test
    fun note10_doesNotMatch_note10Pro() {
        assertFalse(ExactModelMatcher.isExactMatch("Note 10 Pro", "Note 10"))
        assertFalse(ExactModelMatcher.isExactMatch("Note 10", "Note 10 Pro"))
        assertFalse(ExactModelMatcher.isExactMatch("Redmi Note 10 Pro", "Redmi Note 10"))
        assertFalse(ExactModelMatcher.isExactMatch("Xiaomi Redmi Note 10 Pro 5G", "Redmi Note 10"))
        // Conflicting brands must also stay separate when both are known
        assertFalse(ExactModelMatcher.isExactMatch("Samsung Galaxy Note 10", "Redmi Note 10"))
    }

    @Test
    fun vivoT5_matches_vivoT5_5G_andBracketedOr4G5GVariants() {
        assertTrue(ExactModelMatcher.isExactMatch("Vivo T5 5G", "vivo t5"))
        assertTrue(ExactModelMatcher.isExactMatch("vivo t5", "Vivo T5 5G"))
        assertTrue(ExactModelMatcher.isExactMatch("Vivo T5 4G/5G", "vivo t5"))
        assertTrue(ExactModelMatcher.isExactMatch("Vivo T5 (in/pk)", "vivo t5"))
        assertTrue(ExactModelMatcher.isExactMatch("VIVO  T5  (in/pk)  4G/5G", "vivo t5"))
        assertTrue(ExactModelMatcher.isExactMatch("Vivo T5 5G", "T5"))
    }

    @Test
    fun splitEntry_splitsOnlyOutsideBrackets_andNeverSplits4G5GOrRegionBrackets() {
        val parts = ExactModelMatcher.splitEntry("Oppo A6 4G/5G / A6x (in/pk), Vivo T5 + Vivo T5x (4G/5G)")
        assertEquals(
            listOf("Oppo A6 4G/5G", "A6x (in/pk)", "Vivo T5", "Vivo T5x (4G/5G)"),
            parts
        )

        val plusSuffixParts = ExactModelMatcher.splitEntry("Samsung S24+ 5G / Redmi Note 13 Pro+, S23+")
        assertEquals(
            listOf("Samsung S24+ 5G", "Redmi Note 13 Pro+", "S23+"),
            plusSuffixParts
        )
    }

    @Test
    fun brandInheritance_appliesOnlyWhenCatalogEntryClearlyGivesBrand() {
        // Clear intra-line inheritance: "A6x" follows "Oppo A6" in the same entry
        val clearLine = ExactModelMatcher.parseEntryModels(listOf("Oppo A6 / A6x"))
        assertEquals(
            listOf(
                ExactModelMatcher.ModelKey("oppo", "a6"),
                ExactModelMatcher.ModelKey("oppo", "a6x")
            ),
            clearLine.map { it.key }
        )
        assertTrue(ExactModelMatcher.doesEntryLineMatchQuery("Oppo A6 / A6x", "Oppo A6x"))
        assertFalse(ExactModelMatcher.doesEntryLineMatchQuery("Oppo A6 / A6x", "Vivo A6x"))

        // Mixed-brand separate lines: brandless "A6x" must NOT guess a brand
        val ambiguousLines = ExactModelMatcher.parseEntryModels(listOf("Oppo A6", "Vivo Y29", "A6x"))
        val a6xKey = ambiguousLines.first { it.key.model == "a6x" }.key
        assertEquals(null, a6xKey.brand)
    }

    @Test
    fun sharedMatcher_appliesIdenticallyAcrossCompatibleModels_Meibo_and_NEMinute() {
        val meiboProducts = listOf(
            ProductItem(
                id = "t5x_only",
                title = "VIVO T5x 5G",
                goodsNo = "G-101",
                description = "",
                categoryId = "c1",
                categoryTitle = "Vivo",
                imageUrl = "",
                mobiles = listOf("Vivo T5x (in/pk) 4G/5G", "Vivo Y29"),
                stock = 10,
                price = 0.0
            ),
            ProductItem(
                id = "t5_exact",
                title = "VIVO T5 5G",
                goodsNo = "G-102",
                description = "",
                categoryId = "c1",
                categoryTitle = "Vivo",
                imageUrl = "",
                mobiles = listOf("Vivo T5 5G", "iQOO Z9"),
                stock = 10,
                price = 0.0
            )
        )

        val neMinuteItems = listOf(
            NEMinuteItem(
                title = "VIVO T5 / T5x",
                type = "HD",
                imageUrl = "",
                compatibleDevices = listOf("Vivo T5x 5G", "Vivo Y19s", "Vivo T5 (in/pk)", "Realme C75"),
                deviceGroups = listOf(
                    DeviceGroup("Model code: V-T5X", listOf("Vivo T5x 5G", "Vivo Y19s")),
                    DeviceGroup("Model code: V-T5", listOf("Vivo T5 (in/pk)", "Realme C75"))
                )
            )
        )

        // 1. Compatible Models + CatalogSearchIndex
        val index = CatalogSearchIndex.build(meiboProducts, neMinuteItems)
        val t5Outcome = index.search("vivo t5")
        assertEquals(listOf("t5_exact"), t5Outcome.meiboProducts.map { it.id })
        assertEquals(1, t5Outcome.neMinuteItems.size)
        assertEquals(listOf("Model code: V-T5"), t5Outcome.neMinuteItems[0].deviceGroups.map { it.groupName })
        assertTrue(t5Outcome.matchedModels.none { it.contains("T5x", ignoreCase = true) })
        assertTrue(t5Outcome.matchedModels.any { ExactModelMatcher.isExactMatch(it, "Vivo T5") })

        // 2. Meibo repository filter uses the exact same shared function
        val meiboFiltered = WeilitelRepository().filterAndRankProducts(meiboProducts, "vivo t5")
        assertEquals(listOf("t5_exact"), meiboFiltered.map { it.id })

        // 3. NE-Minute scraper filter uses the exact same shared function
        val neMinuteFiltered = NEMinuteScraper().filterAndRankItems(neMinuteItems, "vivo t5")
        assertEquals(1, neMinuteFiltered.size)
        assertEquals(listOf("Model code: V-T5"), neMinuteFiltered[0].deviceGroups.map { it.groupName })

        // 4. Searching a model with no exact match returns empty everywhere (never nearby model)
        val noMatchIndex = index.search("Vivo T5 Pro")
        assertTrue(noMatchIndex.matchedModels.isEmpty())
        assertTrue(noMatchIndex.meiboProducts.isEmpty())
        assertTrue(noMatchIndex.neMinuteItems.isEmpty())
        assertTrue(WeilitelRepository().filterAndRankProducts(meiboProducts, "Vivo T5 Pro").isEmpty())
        assertTrue(NEMinuteScraper().filterAndRankItems(neMinuteItems, "Vivo T5 Pro").isEmpty())
    }
}
