package com.glassfinderpro.aakif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassGroupMergerTest {

    private fun makeProduct(
        id: String,
        code: String,
        categoryTitle: String,
        mobiles: List<String>
    ): ProductItem = ProductItem(
        id = id,
        title = code,
        goodsNo = code,
        description = "",
        categoryId = "cat_$id",
        categoryTitle = categoryTitle,
        imageUrl = "",
        mobiles = mobiles,
        stock = 0,
        price = 0.0
    )

    @Test
    fun samsungA54_mergesIdenticalGlassGroupsIntoOneCard_andExcludesSearchedModel() {
        // Real Meibo catalog rows returned for Samsung A54:
        // W-SAM14 (300C BDL), AG-SAM14 (AG GLASS), P-SAM14 (PRIVACY GLASS), H-SAM14 (HD GLASS)
        // plus distractor OPPO A54 4G / 5G rows that must NOT match Samsung A54.
        val meiboCatalog = listOf(
            makeProduct("1", "W-SAM14", "300C BDL", listOf("SAMSUNG A54 5G", "SAMSUNG S23FE")),
            makeProduct("2", "AG-SAM14", "AG  GLASS", listOf("SAMSUNG A54 5G", "SAMSUNG S23FE")),
            makeProduct("3", "P-SAM14", "PRIVACY GLASS", listOf("SAMSUNG A54 5G", "SAMSUNG S23FE")),
            makeProduct("4", "H-SAM14", "HD  GLASS", listOf("SAMSUNG A54 5G", "SAMSUNG S23FE")),
            makeProduct("5", "H-OP06", "HD  GLASS", listOf("OPPO A54 4G", "OPPO A32 4G", "OPPO A55 4G")),
            makeProduct("6", "H-OP14", "HD  GLASS", listOf("OPPO A54 5G", "OPPO A74 5G", "REALME 8 5G"))
        )

        val index = CatalogSearchIndex.build(meiboCatalog, emptyList())
        val outcome = index.search("Samsung A54")

        val merged = GlassGroupMerger.mergeGroups(
            query = "Samsung A54",
            meiboProducts = outcome.meiboProducts,
            neMinuteItems = outcome.neMinuteItems,
            dualNetworkModels = index.dualNetworkModels
        )

        assertEquals(1, merged.size)
        assertEquals(listOf("300C BDL", "AG", "Privacy", "HD"), merged[0].glassLabels)
        assertEquals(listOf("Samsung S23FE"), merged[0].models)
        // Searched model is never repeated inside its own list
        assertFalse(merged[0].models.any { it.contains("A54", ignoreCase = true) })

        val copyText = GlassGroupMerger.formatCopyText("Samsung A54", merged)
        assertTrue(copyText.contains("300C BDL • AG • Privacy • HD"))
        assertTrue(copyText.contains("- Samsung S23FE"))
        assertFalse(copyText.contains("W-SAM14"))
        assertFalse(copyText.contains("AG-SAM14"))
        assertFalse(copyText.contains("★"))
    }

    @Test
    fun groupsWithDifferentModelLists_staySeparateCards() {
        val meiboProducts = listOf(
            makeProduct("1", "W-SAM14", "300C BDL", listOf("SAMSUNG A54 5G", "SAMSUNG S23FE")),
            makeProduct("2", "H-SAM14", "HD GLASS", listOf("SAMSUNG A54 5G", "SAMSUNG S23FE")),
            makeProduct("3", "V-SAM14", "UV GLASS", listOf("SAMSUNG A54 5G", "SAMSUNG S23FE", "SAMSUNG A34 5G"))
        )

        val neMinuteItems = listOf(
            NEMinuteItem(
                title = "ONE MINUTE ARC GLASS",
                type = "ARC GLASS",
                imageUrl = "",
                compatibleDevices = listOf("SAM A54 5G", "SAM S23FE"),
                deviceGroups = listOf(
                    DeviceGroup("F901(MODEL CODE)", listOf("SAM A54 5G", "SAM S23FE"))
                )
            )
        )

        val merged = GlassGroupMerger.mergeGroups(
            query = "Samsung A54",
            meiboProducts = meiboProducts,
            neMinuteItems = neMinuteItems
        )

        assertEquals(2, merged.size)
        // Group 1 merges Meibo (300C BDL, HD) + NE-Minute (Arc) because they have the exact same model list
        assertEquals(listOf("300C BDL", "HD", "Arc"), merged[0].glassLabels)
        assertEquals(listOf("Samsung S23FE"), merged[0].models)

        // Group 2 stays separate because its model list also includes Samsung A34
        assertEquals(listOf("UV"), merged[1].glassLabels)
        assertEquals(listOf("Samsung S23FE", "Samsung A34"), merged[1].models)
    }

    @Test
    fun typedSuggestionMatcher_onlyShowsModelsMatchingTypedText() {
        assertTrue(GlassGroupMerger.matchesTypedQuery("Samsung Galaxy A54", "Samsung", "samsung a54"))
        assertTrue(GlassGroupMerger.matchesTypedQuery("Samsung Galaxy A54 5G", "Samsung", "a54"))
        assertTrue(GlassGroupMerger.matchesTypedQuery("Samsung Galaxy S23 FE", "Samsung", "s23fe"))
        assertFalse(GlassGroupMerger.matchesTypedQuery("OPPO A54", "OPPO", "samsung a54"))
        assertFalse(GlassGroupMerger.matchesTypedQuery("Samsung Galaxy A34", "Samsung", "samsung a54"))
        assertFalse(GlassGroupMerger.matchesTypedQuery("iPad Air", "Apple", "samsung a54"))
    }

    @Test
    fun dualNetwork4GAnd5G_remainSeparateWithoutAutoMatching() {
        val meiboCatalog = listOf(
            makeProduct("1", "H-OP06", "HD GLASS", listOf("OPPO A54 4G", "OPPO A32 4G")),
            makeProduct("2", "H-OP14", "HD GLASS", listOf("OPPO A54 5G", "OPPO A74 5G"))
        )

        val index = CatalogSearchIndex.build(meiboCatalog, emptyList())
        val res4G = index.search("OPPO A54 4G")
        val merged4G = GlassGroupMerger.mergeGroups(
            query = "OPPO A54 4G",
            meiboProducts = res4G.meiboProducts,
            neMinuteItems = res4G.neMinuteItems,
            dualNetworkModels = index.dualNetworkModels
        )
        assertEquals(1, merged4G.size)
        assertEquals(listOf("OPPO A32 4G"), merged4G[0].models)

        val res5G = index.search("OPPO A54 5G")
        val merged5G = GlassGroupMerger.mergeGroups(
            query = "OPPO A54 5G",
            meiboProducts = res5G.meiboProducts,
            neMinuteItems = res5G.neMinuteItems,
            dualNetworkModels = index.dualNetworkModels
        )
        assertEquals(1, merged5G.size)
        assertEquals(listOf("OPPO A74"), merged5G[0].models)
    }

    @Test
    fun vivoT5_merges3DFullGlueAndUvCards_treatingV80LiteAndVivoV80LiteAsOneModel() {
        val meiboCatalog = listOf(
            makeProduct(
                id = "f_vi11",
                code = "F-Vi11",
                categoryTitle = "3D FULL GLUE",
                mobiles = listOf("Vivo T5 5G", "Vivo S2", "iQOO Z11", "V80 Lite")
            ),
            makeProduct(
                id = "v_vi06",
                code = "V-Vi06",
                categoryTitle = "UV GLASS",
                mobiles = listOf("Vivo T5 5G", "Vivo S2", "iQOO Z11", "Vivo V80 Lite")
            )
        )

        val index = CatalogSearchIndex.build(meiboCatalog, emptyList())
        val outcome = index.search("Vivo T5")

        val merged = GlassGroupMerger.mergeGroups(
            query = "Vivo T5",
            meiboProducts = outcome.meiboProducts,
            neMinuteItems = outcome.neMinuteItems,
            dualNetworkModels = index.dualNetworkModels
        )

        assertEquals(1, merged.size)
        assertEquals(listOf("3D Full Glue", "UV"), merged[0].glassLabels)
        assertEquals(listOf("Vivo S2", "iQOO Z11", "Vivo V80 Lite"), merged[0].models)
        assertFalse(merged[0].models.any { it.equals("V80 Lite", ignoreCase = true) })
        assertFalse(merged[0].models.any { it.contains("T5", ignoreCase = true) })
    }

    @Test
    fun differentBrandsWithSameShortModelCode_staySeparateCards() {
        val meiboProducts = listOf(
            makeProduct("1", "F-01", "3D FULL GLUE", listOf("Vivo T5", "OPPO A6")),
            makeProduct("2", "V-01", "UV GLASS", listOf("Vivo T5", "Samsung A6"))
        )

        val merged = GlassGroupMerger.mergeGroups(
            query = "Vivo T5",
            meiboProducts = meiboProducts,
            neMinuteItems = emptyList()
        )

        assertEquals(2, merged.size)
    }
}
