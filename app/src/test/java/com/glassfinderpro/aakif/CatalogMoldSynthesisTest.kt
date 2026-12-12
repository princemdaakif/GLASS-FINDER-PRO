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
}
