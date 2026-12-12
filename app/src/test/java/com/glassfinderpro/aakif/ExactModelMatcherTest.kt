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
    fun onePlusShorthand_neverSplitsOnPlusOrSlash() {
        assertEquals(listOf("1+ N6"), ExactModelMatcher.splitEntry("1+ N6"))
        assertEquals(listOf("Oppo A6 4G/5G"), ExactModelMatcher.splitEntry("Oppo A6 4G/5G"))
        assertEquals(listOf("Vivo V80 Lite (in/pk)"), ExactModelMatcher.splitEntry("Vivo V80 Lite (in/pk)"))
        assertEquals(
            listOf("OPPO A6 (GLOBAL)", "1+ N6", "Samsung S24+ 5G"),
            ExactModelMatcher.splitEntry("OPPO A6 (GLOBAL), 1+ N6, Samsung S24+ 5G")
        )

        val onePlusKey = ExactModelMatcher.parseKey("1+ N6")
        val onePlusSpelledKey = ExactModelMatcher.parseKey("ONE PLUS N6")
        assertEquals(ExactModelMatcher.ModelKey("oneplus", "n6"), onePlusKey)
        assertEquals(onePlusKey, onePlusSpelledKey)
        assertEquals("OnePlus N6", ExactModelMatcher.formatModelDisplay(onePlusKey))
    }

    @Test
    fun glassCodesAndFragments_areRejected() {
        val junk = listOf("P-OP21", "AG-OP21", "F-Vi11", "V-Vi06", "H-OP04", "W-Vi13", "1", "pk", "pk)", "5G", "4G")
        for (item in junk) {
            assertFalse("Expected '$item' to be rejected", ExactModelMatcher.parseKey(item).isValid)
        }
    }

    @Test
    fun siblingVariantDetection_coversAllSuffixesAndPreservesOtherBrands() {
        // Same brand & base with all variant suffixes: x, s, T, i, e, Pro, Plus, Max, Lite, FE, Ultra, Neo, Turbo
        assertTrue(ExactModelMatcher.isSiblingVariantOfQuery("Vivo T5x", "Vivo T5"))
        assertTrue(ExactModelMatcher.isSiblingVariantOfQuery("Vivo T5", "Vivo T5x"))
        assertTrue(ExactModelMatcher.isSiblingVariantOfQuery("Vivo T5 Pro", "Vivo T5"))
        assertTrue(ExactModelMatcher.isSiblingVariantOfQuery("Vivo T5 Lite", "Vivo T5"))
        assertTrue(ExactModelMatcher.isSiblingVariantOfQuery("Vivo T5e", "Vivo T5"))
        assertTrue(ExactModelMatcher.isSiblingVariantOfQuery("OPPO A6s", "OPPO A6"))
        assertTrue(ExactModelMatcher.isSiblingVariantOfQuery("OPPO A6x", "OPPO A6"))
        assertTrue(ExactModelMatcher.isSiblingVariantOfQuery("OPPO A6T", "OPPO A6"))
        assertTrue(ExactModelMatcher.isSiblingVariantOfQuery("OPPO A6T Pro", "OPPO A6"))
        assertTrue(ExactModelMatcher.isSiblingVariantOfQuery("OPPO A6 Pro", "OPPO A6"))
        assertTrue(ExactModelMatcher.isSiblingVariantOfQuery("Vivo Y500i", "Vivo Y500s"))
        assertTrue(ExactModelMatcher.isSiblingVariantOfQuery("Samsung S24 Plus", "Samsung S24"))
        assertTrue(ExactModelMatcher.isSiblingVariantOfQuery("Samsung S24+", "Samsung S24"))
        assertTrue(ExactModelMatcher.isSiblingVariantOfQuery("Samsung S24 Ultra", "Samsung S24"))
        assertTrue(ExactModelMatcher.isSiblingVariantOfQuery("Samsung S24 FE", "Samsung S24"))
        assertTrue(ExactModelMatcher.isSiblingVariantOfQuery("iPhone 15 Pro Max", "iPhone 15"))
        assertTrue(ExactModelMatcher.isSiblingVariantOfQuery("Moto Edge 50 Neo", "Moto Edge 50"))
        assertTrue(ExactModelMatcher.isSiblingVariantOfQuery("Vivo Y600 Turbo", "Vivo Y600"))

        // Exact searched model is NEVER hidden
        assertFalse(ExactModelMatcher.isSiblingVariantOfQuery("Vivo T5 5G", "Vivo T5"))
        assertFalse(ExactModelMatcher.isSiblingVariantOfQuery("Vivo T5x 5G", "Vivo T5x"))

        // Other brands or other base models are NEVER hidden
        assertFalse(ExactModelMatcher.isSiblingVariantOfQuery("OPPO A6", "Vivo T5"))
        assertFalse(ExactModelMatcher.isSiblingVariantOfQuery("OPPO A6s", "Vivo T5"))
        assertFalse(ExactModelMatcher.isSiblingVariantOfQuery("OPPO A6x", "Vivo T5"))
        assertFalse(ExactModelMatcher.isSiblingVariantOfQuery("Samsung Galaxy Note 10 Pro", "Redmi Note 10"))
    }

    @Test
    fun oppoSeriesList_preservesOppoBrandWithoutMisbrandingUnrelatedSeries() {
        val meiboA6List = listOf(
            "VIVO T5",
            "OP A6X(INDIA)",
            "A6 PRO(INDIA)",
            "A6T PRO 4G",
            "A6T 4G",
            "5G",
            "A6 4G",
            "5G",
            "A6S 4G",
            "5G",
            "REALME 15X",
            "NARZO 90X",
            "REALME C85",
            "T5X"
        )
        val parsed = ExactModelMatcher.parseEntryModels(meiboA6List)
        val byModel = parsed.associate { it.key.model to it.key.brand }

        assertEquals("oppo", byModel["a6x"])
        assertEquals("oppo", byModel["a6 pro"])
        assertEquals("oppo", byModel["a6t pro"])
        assertEquals("oppo", byModel["a6t"])
        assertEquals("oppo", byModel["a6"])
        assertEquals("oppo", byModel["a6s"])
        assertEquals("realme", byModel["15x"])
        assertEquals("realme", byModel["narzo 90x"])
        assertEquals("realme", byModel["c85"])
        assertEquals(null, byModel["t5x"])
        assertFalse(parsed.any { it.displayName.equals("5G", ignoreCase = true) })
    }

    @Test
    fun realLiveServerPayloads_hideSiblingVariantsForVivoT5_and_VivoT5x_withoutModifyingSavedData() {
        val sharedMeiboA6Mobiles = listOf(
            "VIVO T5", "OP A6X(INDIA)", "A6 PRO(INDIA)", "A6T PRO 4G", "A6T 4G", "5G",
            "A6 4G", "5G", "A6S 4G", "5G", "REALME 15X", "NARZO 90X", "REALME C85",
            "T5X", "IQOO Z11X", "Y51 PRO", "K14", "K14X", "C100 4G", "Y500S", "Y6",
            "REALME 16T", "Y31T", "Y500i", "OPPO K15X"
        )
        val meiboWOp21Mobiles = listOf(
            "T5X", "OP A6X(INDIA)", "A6 PRO(INDIA)", "A6T PRO 4G", "A6T 4G", "5G",
            "A6 4G", "5G", "A6S 4G", "5G", "REALME 15X", "NARZO 90X", "REALME C85",
            "IQOO Z11X", "Y51 PRO", "K14", "K14X", "C100 4G", "Y500S", "Y6",
            "REALME 16T", "Y31D", "INFINIX HOT 70", "Y31T", "Y500i", "1+N6", "OPPO K15X"
        )
        val meiboHOp21Mobiles = listOf(
            "T5X", "OP A6X(INDIA)", "A6 PRO(INDIA)", "A6T PRO 4G", "A6T 4G", "5G",
            "A6 4G", "5G", "A6S 4G", "5G", "REALME 15X", "NARZO 90X", "REALME C85",
            "IQOO Z11X", "Y51 PRO", "K14", "K14X", "C100 4G", "Y500S", "Y6",
            "REALME 16T", "Y31D", "INFINIX HOT 70", "T5", "1+N6", "Y31T", "Y500i", "OPPO K15X"
        )

        val liveMeiboProducts = listOf(
            ProductItem(
                id = "146174", title = "W-OP21", goodsNo = "A6X", description = "",
                categoryId = "7", categoryTitle = "300C BDL", imageUrl = "",
                mobiles = meiboWOp21Mobiles, stock = 10, price = 0.0
            ),
            ProductItem(
                id = "145654", title = "AG-OP21", goodsNo = "A6X", description = "",
                categoryId = "1", categoryTitle = "AG  GLASS", imageUrl = "",
                mobiles = sharedMeiboA6Mobiles, stock = 10, price = 0.0
            ),
            ProductItem(
                id = "145501", title = "P-OP21", goodsNo = "A6X", description = "",
                categoryId = "2", categoryTitle = "PRIVACY GLASS", imageUrl = "",
                mobiles = sharedMeiboA6Mobiles, stock = 10, price = 0.0
            ),
            ProductItem(
                id = "145284", title = "H-OP21", goodsNo = "A6X", description = "",
                categoryId = "6", categoryTitle = "HD  GLASS", imageUrl = "",
                mobiles = meiboHOp21Mobiles, stock = 10, price = 0.0
            ),
            ProductItem(
                id = "146726", title = "F-Vi11", goodsNo = "vivo s2", description = "",
                categoryId = "3", categoryTitle = "3D FULL GLUE", imageUrl = "",
                mobiles = listOf("vivo t5", "vivo s2", "iqoo z11(india)", "vivo v80 lite(in", "pk)"),
                stock = 10, price = 0.0
            ),
            ProductItem(
                id = "146718", title = "V-Vi06", goodsNo = "vivo s2", description = "",
                categoryId = "4", categoryTitle = "UV GLASS", imageUrl = "",
                mobiles = listOf("vivo t5", "vivo s2", "iqoo z11(india)", "v80 lite(in", "pk)"),
                stock = 10, price = 0.0
            ),
            ProductItem(
                id = "146720", title = "W-Vi13", goodsNo = "V70FE", description = "",
                categoryId = "5", categoryTitle = "ESD", imageUrl = "",
                mobiles = listOf("VI V70FE", "VIVO T5 PRO", "IQOO Z11S"),
                stock = 10, price = 0.0
            ),
            ProductItem(
                id = "146603", title = "H-OP04", goodsNo = "T5 LITE", description = "",
                categoryId = "6", categoryTitle = "HD GLASS", imageUrl = "",
                mobiles = listOf("VIVO T5 LITE 5G", "VIVO T5E"),
                stock = 10, price = 0.0
            )
        )

        val liveNeMinuteItems = listOf(
            NEMinuteItem(
                title = "ONE MINUTE ARC GLASS",
                type = "ARC GLASS",
                imageUrl = "",
                compatibleDevices = emptyList(),
                deviceGroups = listOf(
                    DeviceGroup(
                        groupName = "F501（MODEL CODE）",
                        devices = listOf("VIVO V70 FE", "VIVO T5 PRO 5G(INDIA)", "VIVO IQOO Z11S")
                    ),
                    DeviceGroup(
                        groupName = "F467 （MODEL CODE）",
                        devices = listOf(
                            "REALME 15X (INDIA)", "REALME 16X", "REALME 16T 5G",
                            "REALME P4R 5G", "REALME C85", "REALME C100 4G",
                            "REALME NARZO 90X", "REALME NARZO 100X",
                            "OPPO K14 5G", "OPPO K14X 5G", "OPPO K15X 5G",
                            "OPPO A6 (GLOBAL)", "OPPO A6X", "OPPO A6S", "OPPO A6T",
                            "OPPO A6T PRO 4G", "OPPO A6C 4G", "OPPO A6 PRO (INDIA)", "OPPO A6K",
                            "VIVO T5 4G", "VIVO T5X 5G", "VIVO Y6 5G", "VIVO Y31D 4G",
                            "VIVO Y51 PRO 5G", "VIVO Y500I 5G", "VIVO Y500S 5G",
                            "VIVO IQOO Z11X 5G", "VIVO Y31T 5G", "VIVO IQOO Z11XA 5G",
                            "ONE PLUS N6", "1+ N6", "INFINIX HOT 70 PRO 5G"
                        )
                    ),
                    DeviceGroup(
                        groupName = "F313（MODEL CODE）",
                        devices = listOf("VIVO T5 LITE 5G", "VIVO T5E")
                    )
                )
            ),
            NEMinuteItem(
                title = "ONE MINUTE ARC PRIVACY GLASS",
                type = "ARC GLASS",
                imageUrl = "",
                compatibleDevices = emptyList(),
                deviceGroups = listOf(
                    DeviceGroup("K775(MODEL CODE)", listOf("VIVO T5 LITE 5G")),
                    DeviceGroup(
                        groupName = "K746 (MODEL CODE)",
                        devices = listOf(
                            "REALME 15X (INDIA)", "REALME C85 4G", "REALME C85 5G",
                            "REALME C100 4G", "REALME NARZO 90X",
                            "OPPO K14 5G", "OPPO K14X 5G",
                            "OPPO A6 4G", "OPPO A6 5G", "OPPO A6X 4G", "OPPO A6X 5G", "OPPO A6X (INDIA)",
                            "OPPO A6S 4G", "OPPO A6S 5G", "OPPO A6S (INDIA)",
                            "OPPO A6T 4G", "OPPO A6T 5G", "OPPO A6T PRO 4G", "OPPO A6C 4G",
                            "OPPO A6 PRO (INDIA)",
                            "VIVO T5X 5G", "VIVO Y31D 4G", "VIVO Y51 PRO 5G", "VIVO Y500I 5G",
                            "INFINIX HOT 70 PRO 5G"
                        )
                    ),
                    DeviceGroup("K748 (MODEL CODE)", listOf("VIVO V70 FE 5G", "VIVO T5 PRO（Y）"))
                )
            )
        )

        val index = CatalogSearchIndex.build(liveMeiboProducts, liveNeMinuteItems)

        // ========== TEST 1: SEARCH "Vivo T5" ==========
        val t5Outcome = index.search("Vivo T5")
        assertEquals(listOf("AG-OP21", "P-OP21", "H-OP21", "F-Vi11", "V-Vi06"), t5Outcome.meiboProducts.map { it.title })
        assertEquals(1, t5Outcome.neMinuteItems.size)
        assertEquals(listOf("F467 （MODEL CODE）"), t5Outcome.neMinuteItems[0].deviceGroups.map { it.groupName })

        // T5x MUST be hidden from Compatible Models, Meibo cards, and NE-Minute cards
        assertTrue(t5Outcome.matchedModels.contains("Vivo T5"))
        assertFalse(t5Outcome.matchedModels.any { it.contains("T5X", ignoreCase = true) })
        assertTrue(t5Outcome.meiboProducts.all { p -> p.mobiles.none { it.contains("T5X", ignoreCase = true) } })
        assertTrue(t5Outcome.neMinuteItems.all { item ->
            item.compatibleDevices.none { it.contains("T5X", ignoreCase = true) } &&
                item.deviceGroups.all { g -> g.devices.none { it.contains("T5X", ignoreCase = true) } }
        })

        // Other brands' models (OPPO A6, A6s, A6x, A6 Pro) MUST remain visible
        assertTrue(t5Outcome.matchedModels.contains("OPPO A6"))
        assertTrue(t5Outcome.matchedModels.contains("OPPO A6S"))
        assertTrue(t5Outcome.matchedModels.contains("OPPO A6X"))
        assertTrue(t5Outcome.matchedModels.contains("OPPO A6 Pro"))

        // Copy/WhatsApp/Share payload for Meibo & NE-Minute cards must also hide T5x
        val t5MeiboShare = formatSingleCardText(
            productName = t5Outcome.meiboProducts.first().title,
            modelCode = t5Outcome.meiboProducts.first().title,
            category = t5Outcome.meiboProducts.first().categoryTitle,
            compatibleModels = t5Outcome.meiboProducts.first().mobiles,
            includeDetails = true
        )
        assertFalse(t5MeiboShare.contains("T5X", ignoreCase = true))

        println("=== TEST RESULT: VIVO T5 (${t5Outcome.matchedModelProvenance.size} models) ===")
        t5Outcome.matchedModelProvenance.forEachIndexed { idx, p ->
            println("T5[${idx + 1}] ${p.modelName} <- ${p.sources.joinToString(", ")}")
        }

        // ========== TEST 2: SEARCH "Vivo T5x" ==========
        val t5xOutcome = index.search("Vivo T5x")
        assertEquals(listOf("W-OP21", "AG-OP21", "P-OP21", "H-OP21"), t5xOutcome.meiboProducts.map { it.title })
        assertEquals(2, t5xOutcome.neMinuteItems.size)
        assertEquals(
            listOf("F467 （MODEL CODE）", "K746 (MODEL CODE)"),
            t5xOutcome.neMinuteItems.flatMap { it.deviceGroups }.map { it.groupName }
        )

        // Vivo T5 MUST be hidden from Compatible Models, Meibo cards, and NE-Minute cards
        assertTrue(t5xOutcome.matchedModels.contains("Vivo T5X"))
        assertFalse(t5xOutcome.matchedModels.any { ExactModelMatcher.isExactMatch(it, "Vivo T5") })
        assertTrue(t5xOutcome.meiboProducts.all { p ->
            p.mobiles.none { ExactModelMatcher.isExactMatch(it, "Vivo T5") }
        })
        assertTrue(t5xOutcome.neMinuteItems.all { item ->
            item.compatibleDevices.none { ExactModelMatcher.isExactMatch(it, "Vivo T5") } &&
                item.deviceGroups.all { g -> g.devices.none { ExactModelMatcher.isExactMatch(it, "Vivo T5") } }
        })

        // Other brands' models (OPPO A6, A6s, A6x, A6 Pro) MUST remain visible
        assertTrue(t5xOutcome.matchedModels.contains("OPPO A6"))
        assertTrue(t5xOutcome.matchedModels.contains("OPPO A6S"))
        assertTrue(t5xOutcome.matchedModels.contains("OPPO A6X"))
        assertTrue(t5xOutcome.matchedModels.contains("OPPO A6 Pro"))

        println("=== TEST RESULT: VIVO T5X (${t5xOutcome.matchedModelProvenance.size} models) ===")
        t5xOutcome.matchedModelProvenance.forEachIndexed { idx, p ->
            println("T5X[${idx + 1}] ${p.modelName} <- ${p.sources.joinToString(", ")}")
        }

        // ========== TEST 3: SAVED SERVER DATA IS 100% UNTOUCHED ==========
        val rawAgOp21 = index.meiboProducts.first { it.title == "AG-OP21" }
        assertTrue(rawAgOp21.mobiles.contains("VIVO T5"))
        assertTrue(rawAgOp21.mobiles.contains("T5X"))
        val rawF467 = index.neMinuteItems.first().deviceGroups.first { it.groupName.startsWith("F467") }
        assertTrue(rawF467.devices.contains("VIVO T5 4G"))
        assertTrue(rawF467.devices.contains("VIVO T5X 5G"))
    }

    @Test
    fun sharedMatcher_appliesIdenticallyAcrossCompatibleModels_Meibo_and_NEMinute() {
        val meiboProducts = listOf(
            ProductItem(
                id = "t5x_only",
                title = "P-VI01",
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
                title = "P-VI02",
                goodsNo = "G-102",
                description = "",
                categoryId = "c1",
                categoryTitle = "Vivo",
                imageUrl = "",
                mobiles = listOf("Vivo T5 5G", "Vivo T5x 5G", "iQOO Z9"),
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
                    DeviceGroup("Model code: V-T5", listOf("Vivo T5 (in/pk)", "Vivo T5x 5G", "Realme C75"))
                )
            )
        )

        val index = CatalogSearchIndex.build(meiboProducts, neMinuteItems)
        val t5Outcome = index.search("vivo t5")
        assertEquals(listOf("t5_exact"), t5Outcome.meiboProducts.map { it.id })
        assertEquals(1, t5Outcome.neMinuteItems.size)
        assertEquals(listOf("Model code: V-T5"), t5Outcome.neMinuteItems[0].deviceGroups.map { it.groupName })
        assertTrue(t5Outcome.matchedModels.none { it.contains("T5x", ignoreCase = true) })
        assertTrue(t5Outcome.meiboProducts[0].mobiles.none { it.contains("T5x", ignoreCase = true) })
        assertTrue(t5Outcome.neMinuteItems[0].compatibleDevices.none { it.contains("T5x", ignoreCase = true) })
        assertTrue(t5Outcome.matchedModels.any { ExactModelMatcher.isExactMatch(it, "Vivo T5") })

        val meiboFiltered = WeilitelRepository().filterAndRankProducts(meiboProducts, "vivo t5")
        assertEquals(listOf("t5_exact"), meiboFiltered.map { it.id })
        assertTrue(meiboFiltered[0].mobiles.none { it.contains("T5x", ignoreCase = true) })

        val neMinuteFiltered = NEMinuteScraper().filterAndRankItems(neMinuteItems, "vivo t5")
        assertEquals(1, neMinuteFiltered.size)
        assertEquals(listOf("Model code: V-T5"), neMinuteFiltered[0].deviceGroups.map { it.groupName })
        assertTrue(neMinuteFiltered[0].compatibleDevices.none { it.contains("T5x", ignoreCase = true) })

        val noMatchIndex = index.search("Vivo T5 Pro")
        assertTrue(noMatchIndex.matchedModels.isEmpty())
        assertTrue(noMatchIndex.meiboProducts.isEmpty())
        assertTrue(noMatchIndex.neMinuteItems.isEmpty())
    }
}
