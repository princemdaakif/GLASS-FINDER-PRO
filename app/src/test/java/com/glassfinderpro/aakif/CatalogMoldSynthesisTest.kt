package com.glassfinderpro.aakif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogMoldSynthesisTest {

    @Test
    fun `brand stripped matching matches bare Y04 against VIVO Y04 while rejecting Y04S and Y104`() {
        val targetKeys = setOf("y04")
        val noBrandKey = SmartQueryEngine.normalizeModelKeyForMatch(SmartQueryEngine.stripBrand("Y04"))

        assertTrue(
            SmartQueryEngine.matchesExactModelOrBrandStripped(
                candidate = "VIVO Y04",
                targetKeys = targetKeys,
                searchedNoBrandKey = noBrandKey
            )
        )
        assertTrue(
            SmartQueryEngine.matchesExactModelOrBrandStripped(
                candidate = "Vivo Y04 4G",
                targetKeys = targetKeys,
                searchedNoBrandKey = noBrandKey
            )
        )
        assertFalse(
            SmartQueryEngine.matchesExactModelOrBrandStripped(
                candidate = "VIVO Y04S",
                targetKeys = targetKeys,
                searchedNoBrandKey = noBrandKey
            )
        )
        assertFalse(
            SmartQueryEngine.matchesExactModelOrBrandStripped(
                candidate = "VIVO Y104",
                targetKeys = targetKeys,
                searchedNoBrandKey = noBrandKey
            )
        )
    }

    @Test
    fun `chinese notch and brand labels normalize to clean English display strings`() {
        val cleanedNotch = SmartQueryEngine.normalizeCanonicalChipLabel("荣耀X7(开槽通用款)")
        assertEquals("Honor X7 (Universal Notch)", cleanedNotch)
        assertEquals("honorx7", SmartQueryEngine.normalizeModelKeyForMatch(cleanedNotch))

        val cleanedXiaomi = SmartQueryEngine.normalizeCanonicalChipLabel("小米14/红米Note13")
        assertTrue(cleanedXiaomi.contains("Xiaomi", ignoreCase = true))
    }

    @Test
    fun `brand extraction returns empty for digit model codes like Y04 and Vivo for VIVO Y04`() {
        assertEquals("", GsmArenaRepository.extractBrandFromModel("Y04"))
        assertEquals("Vivo", GsmArenaRepository.extractBrandFromModel("VIVO Y04"))
        assertEquals("Realme", GsmArenaRepository.extractBrandFromModel("Realme C53"))
    }

    @Test
    fun `CatalogSearchIndex merges Meibo and NE-Minute deduplicates across case spaces brand while separating variants`() {
        val meibo = listOf(
            ProductItem(
                id = "m1",
                title = "VIVO Y04 / Y19s",
                goodsNo = "G-1",
                description = "",
                categoryId = "c1",
                categoryTitle = "Vivo",
                imageUrl = "",
                mobiles = listOf("VIVO Y04", "vivo y19s", "Realme C75"),
                stock = 10,
                price = 0.0
            ),
            ProductItem(
                id = "m2",
                title = "Vivo V80 FE",
                goodsNo = "G-2",
                description = "",
                categoryId = "c1",
                categoryTitle = "Vivo",
                imageUrl = "",
                mobiles = listOf("Vivo V80 FE", "Vivo V80 Lite"),
                stock = 5,
                price = 0.0
            ),
            ProductItem(
                id = "m3",
                title = "Samsung A55",
                goodsNo = "G-3",
                description = "",
                categoryId = "c2",
                categoryTitle = "Samsung",
                imageUrl = "",
                mobiles = listOf("Samsung A55"),
                stock = 3,
                price = 0.0
            )
        )
        val neMinute = listOf(
            NEMinuteItem(
                title = "NE-M-01",
                type = "HD",
                imageUrl = "",
                compatibleDevices = listOf("vivo y04 5G", "Y04", "Poco C71"),
                deviceGroups = listOf(
                    DeviceGroup(groupName = "Group 1", devices = listOf("vivo y04 5G", "Y04", "Poco C71"))
                )
            ),
            NEMinuteItem(
                title = "NE-M-02",
                type = "HD",
                imageUrl = "",
                compatibleDevices = listOf("Nothing CMF Phone 2 Pro", "CMF Phone 2 Pro"),
                deviceGroups = emptyList()
            ),
            NEMinuteItem(
                title = "NE-M-03",
                type = "HD",
                imageUrl = "",
                compatibleDevices = listOf("vivo A55"),
                deviceGroups = emptyList()
            )
        )

        val index = CatalogSearchIndex.build(meibo, neMinute)

        // Merges Meibo + NE-Minute and collapses VIVO Y04 / vivo y 04 / Y04 duplicates
        val y04Outcome = index.search("Y04")
        assertEquals(1, y04Outcome.fromMeiboCount)
        assertEquals(1, y04Outcome.fromNeMinuteCount)
        assertEquals(1, y04Outcome.matchedModels.count { it.contains("y04", ignoreCase = true) || it.replace(" ", "").equals("y04", ignoreCase = true) })
        assertTrue(y04Outcome.matchedModels.any { it.equals("Realme C75", ignoreCase = true) })
        assertTrue(y04Outcome.matchedModels.any { it.contains("C71", ignoreCase = true) })

        // Keeps V80, V80 FE, V80 Lite strictly separate (searching V80 must NOT match V80 FE / V80 Lite)
        val v80Outcome = index.search("V80")
        assertTrue(v80Outcome.matchedModels.isEmpty())

        val v80FeOutcome = index.search("V80 FE")
        assertEquals(1, v80FeOutcome.fromMeiboCount)
        assertTrue(v80FeOutcome.matchedModels.any { it.equals("Vivo V80 FE", ignoreCase = true) })
        // Sibling variant of the searched model (V80 Lite vs V80 FE) is hidden from results
        assertFalse(v80FeOutcome.matchedModels.any { it.equals("Vivo V80 Lite", ignoreCase = true) })

        // Compound brand prefix Nothing CMF Phone 2 Pro == CMF Phone 2 Pro collapses to 1 item
        val cmfOutcome = index.search("CMF Phone 2 Pro")
        assertEquals(1, cmfOutcome.fromNeMinuteCount)
        assertEquals(1, cmfOutcome.matchedModels.size)

        // Keeps conflicting brands (Samsung A55 vs vivo A55) strictly separate
        val samsungA55 = index.search("Samsung A55")
        assertEquals(1, samsungA55.fromMeiboCount)
        assertEquals(0, samsungA55.fromNeMinuteCount)
        assertEquals(listOf("Samsung A55"), samsungA55.matchedModels)

        // Never adds or guesses unmatched models
        val miss = index.search("Unknown Pixel 99 Pro")
        assertTrue(miss.matchedModels.isEmpty())
        assertEquals(0, miss.fromMeiboCount)
        assertEquals(0, miss.fromNeMinuteCount)
    }
}
