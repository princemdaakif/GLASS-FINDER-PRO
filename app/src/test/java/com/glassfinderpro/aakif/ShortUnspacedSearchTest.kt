package com.glassfinderpro.aakif

import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.glassfinderpro.aakif.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ShortUnspacedSearchTest {

    @get:Rule
    val composeRule = createComposeRule()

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

    private fun makeNeMinute(
        title: String,
        type: String,
        groupName: String,
        devices: List<String>
    ): NEMinuteItem = NEMinuteItem(
        title = title,
        type = type,
        imageUrl = "",
        compatibleDevices = devices,
        deviceGroups = listOf(
            DeviceGroup(groupName = groupName, devices = devices)
        )
    )

    private fun buildSampleCatalogIndex(): CatalogSearchIndex {
        val meiboProducts = listOf(
            makeProduct("m_g34", "H-MT34", "HD GLASS", listOf("Motorola G34", "Motorola G24", "Motorola G04")),
            makeProduct("m_g34_power", "H-MT34P", "HD GLASS", listOf("Motorola G34 Power", "Motorola G54 Power")),
            makeProduct("m_g3", "H-MT03", "HD GLASS", listOf("Motorola G3", "Motorola G2")),
            makeProduct("m_g340", "H-MT340", "HD GLASS", listOf("Motorola G340", "Motorola G350")),
            makeProduct("m_rn13pro", "AG-XM13", "AG GLASS", listOf("Redmi Note 13 Pro", "POCO X6", "Redmi Note 13 Pro 5G")),
            makeProduct("m_rn13pro_plus", "UV-XM13P", "UV GLASS", listOf("Redmi Note 13 Pro+", "Redmi Note 14 Pro+")),
            makeProduct("m_op12r", "F-OP12R", "3D FULL GLUE", listOf("OnePlus 12R", "OnePlus Ace 3")),
            makeProduct("m_vivot5_valid", "F-Vi11", "3D FULL GLUE", listOf("Vivo T5 5G", "Vivo S2", "iQOO Z11", "Vivo V80 Lite")),
            makeProduct("m_vivot5_blocked", "AG-OP21", "AG GLASS", listOf("OPPO A6X", "Vivo T5 4G", "Vivo T5x")),
            makeProduct("m_sama54", "P-SM54", "PRIVACY GLASS", listOf("Samsung Galaxy A54", "Samsung A34", "Samsung F54"))
        )

        val neMinuteItems = listOf(
            makeNeMinute(
                title = "300C BDL",
                type = "HD",
                groupName = "F901 (MODEL CODE)",
                devices = listOf("Motorola Moto G34", "Motorola G24", "Motorola G04")
            ),
            makeNeMinute(
                title = "HD GLASS",
                type = "HD",
                groupName = "F467 (MODEL CODE)",
                devices = listOf("Vivo T5 4G", "OPPO A6X")
            )
        )

        return CatalogSearchIndex.build(meiboProducts, neMinuteItems)
    }

    @Test
    fun motorolaShortHyphenUnspacedQueriesGiveIdenticalResultsAndProperName() {
        val index = buildSampleCatalogIndex()

        val variants = listOf("Motog34", "moto g34", "MOTO-G34", "Motorola G34")
        val baselineOutcome = index.search("Motorola G34")
        val baselineMerged = GlassGroupMerger.mergeGroups(
            query = "Motorola G34",
            meiboProducts = baselineOutcome.meiboProducts,
            neMinuteItems = baselineOutcome.neMinuteItems,
            dualNetworkModels = index.dualNetworkModels
        )

        assertEquals(1, baselineMerged.size)
        assertEquals(listOf("Motorola G24", "Motorola G04"), baselineMerged.first().models)

        for (query in variants) {
            assertEquals("Motorola G34", ExactModelMatcher.formatProperDisplayName(query))
            val outcome = index.search(query)
            val merged = GlassGroupMerger.mergeGroups(
                query = query,
                meiboProducts = outcome.meiboProducts,
                neMinuteItems = outcome.neMinuteItems,
                dualNetworkModels = index.dualNetworkModels
            )
            assertEquals("Failed for query '$query'", baselineOutcome.matchedModels, outcome.matchedModels)
            assertEquals("Merged models mismatch for '$query'", baselineMerged.first().models, merged.first().models)
            assertEquals("Merged labels mismatch for '$query'", baselineMerged.first().glassLabels, merged.first().glassLabels)
            // Must never pull in G34 Power, G3, or G340
            assertFalse(outcome.matchedModels.any { it.contains("Power", ignoreCase = true) })
            assertFalse(outcome.matchedModels.any { it.contains("G340", ignoreCase = true) })
            assertFalse(outcome.matchedModels.any { it.endsWith("G3", ignoreCase = true) })
        }
    }

    @Test
    fun allSixRequiredShortAndUnspacedInputsMatchExactlyAndFormatProperly() {
        CatalogCorrections.resetToDefault()
        val index = buildSampleCatalogIndex()

        // 1 & 2. Motog34 & moto g34
        assertEquals("Motorola G34", ExactModelMatcher.formatProperDisplayName("Motog34"))
        assertEquals("Motorola G34", ExactModelMatcher.formatProperDisplayName("moto g34"))
        assertEquals(index.search("Motog34").matchedModels, index.search("moto g34").matchedModels)

        // 3. redminote13pro
        assertEquals("Redmi Note 13 Pro", ExactModelMatcher.formatProperDisplayName("redminote13pro"))
        val rn13 = index.search("redminote13pro")
        assertTrue(rn13.matchedModels.contains("POCO X6"))
        assertFalse(rn13.matchedModels.any { it.contains("+") })

        // 4. 1+12r (plus one plus 12r & OnePlus 12R)
        assertEquals("OnePlus 12R", ExactModelMatcher.formatProperDisplayName("1+12r"))
        assertEquals("OnePlus 12R", ExactModelMatcher.formatProperDisplayName("one plus 12r"))
        val op12rShort = index.search("1+12r")
        val op12rSpaced = index.search("one plus 12r")
        val op12rFull = index.search("OnePlus 12R")
        assertEquals(op12rFull.matchedModels, op12rShort.matchedModels)
        assertEquals(op12rFull.matchedModels, op12rSpaced.matchedModels)
        assertTrue(op12rShort.matchedModels.contains("OnePlus Ace 3"))

        // 5. vivot5 (respects 4G/5G rule and Vivo T5 catalog corrections)
        assertEquals("Vivo T5", ExactModelMatcher.formatProperDisplayName("vivot5"))
        val vivoT5Short = index.search("vivot5")
        val vivoT5Full = index.search("Vivo T5")
        assertEquals(vivoT5Full.matchedModels, vivoT5Short.matchedModels)
        val mergedVivo = GlassGroupMerger.mergeGroups(
            query = "vivot5",
            meiboProducts = vivoT5Short.meiboProducts,
            neMinuteItems = vivoT5Short.neMinuteItems,
            dualNetworkModels = index.dualNetworkModels
        )
        assertEquals(1, mergedVivo.size)
        assertEquals(setOf("Vivo S2", "iQOO Z11", "Vivo V80 Lite"), mergedVivo.first().models.toSet())
        assertFalse(vivoT5Short.matchedModels.any { it.contains("A6X", ignoreCase = true) })
        assertFalse(vivoT5Short.matchedModels.any { it.contains("T5X", ignoreCase = true) })
        assertFalse(vivoT5Short.matchedModels.any { it.contains("4G", ignoreCase = true) })

        // 6. samsunga54 == Samsung A54 == Samsung Galaxy A54
        assertEquals("Samsung A54", ExactModelMatcher.formatProperDisplayName("samsunga54"))
        val samCompact = index.search("samsunga54")
        val samNoGalaxy = index.search("Samsung A54")
        val samGalaxy = index.search("Samsung Galaxy A54")
        assertEquals(samGalaxy.matchedModels, samCompact.matchedModels)
        assertEquals(samGalaxy.matchedModels, samNoGalaxy.matchedModels)
        assertTrue(samCompact.matchedModels.contains("Samsung A34"))
        assertTrue(samCompact.matchedModels.contains("Samsung F54"))
    }

    @Test
    fun finalMatchingRemainsStrictlyExactWithPlusAnd4G5GPreserved() {
        // G34, G34 Power, G3, G340 must all be different
        assertFalse(ExactModelMatcher.isExactMatch("Motorola G34 Power", "Motog34"))
        assertFalse(ExactModelMatcher.isExactMatch("Motorola G3", "Motog34"))
        assertFalse(ExactModelMatcher.isExactMatch("Motorola G340", "Motog34"))
        assertTrue(ExactModelMatcher.isExactMatch("Motorola Moto G34", "Motog34"))
        assertTrue(ExactModelMatcher.isExactMatch("Motorola G34", "MOTO-G34"))

        // T5 vs T5x and 4G vs 5G
        assertFalse(ExactModelMatcher.isExactMatch("Vivo T5x", "vivot5"))
        assertFalse(ExactModelMatcher.isExactMatch("Vivo T5 4G", "vivot5", modelHasBoth4GAnd5G = true))
        assertTrue(ExactModelMatcher.isExactMatch("Vivo T5 5G", "vivot5", modelHasBoth4GAnd5G = true))
        assertTrue(ExactModelMatcher.isExactMatch("Vivo T5 4G", "vivot5 4g", modelHasBoth4GAnd5G = true))

        // '+' preserved
        assertFalse(ExactModelMatcher.isExactMatch("Redmi Note 13 Pro+", "redminote13pro"))
        assertTrue(ExactModelMatcher.isExactMatch("Redmi Note 13 Pro+", "redminote13pro+"))
        assertFalse(ExactModelMatcher.isExactMatch("Samsung Galaxy S24+", "samsungs24"))
        assertTrue(ExactModelMatcher.isExactMatch("Samsung Galaxy S24+", "samsungs24+"))

        // GSMArena exact match compatibility for Motorola G34 / Samsung A54 / OnePlus 12R
        assertTrue(GsmArenaModelCardRepository.isExactModelMatch("Motorola G34", "Motorola Moto G34"))
        assertFalse(GsmArenaModelCardRepository.isExactModelMatch("Motorola G34", "Motorola Moto G34 Power"))
        assertTrue(GsmArenaModelCardRepository.isExactModelMatch("Samsung A54", "Samsung Galaxy A54"))
        assertTrue(GsmArenaModelCardRepository.isExactModelMatch("1+12r", "OnePlus 12R"))
    }

    @Test
    fun suggestionsWorkWhileTypingShortOrUnspacedQueries() {
        assertTrue(GlassGroupMerger.matchesTypedQuery("Motorola G34", "Motorola", "motog3"))
        assertTrue(GlassGroupMerger.matchesTypedQuery("Motorola Moto G34", "Motorola", "motog3"))
        assertFalse(GlassGroupMerger.matchesTypedQuery("Motorola G54", "Motorola", "motog3"))
        assertFalse(GlassGroupMerger.matchesTypedQuery("Samsung Galaxy A54", "Samsung", "motog3"))

        assertTrue(GlassGroupMerger.matchesTypedQuery("OnePlus 12R", "OnePlus", "1+12"))
        assertTrue(GlassGroupMerger.matchesTypedQuery("OnePlus 12R", "OnePlus", "one plus 12"))
        assertTrue(GlassGroupMerger.matchesTypedQuery("Samsung Galaxy A54", "Samsung", "samsunga5"))
        assertTrue(GlassGroupMerger.matchesTypedQuery("Redmi Note 13 Pro", "Redmi", "redminote13"))
        assertTrue(GlassGroupMerger.matchesTypedQuery("Vivo T5", "Vivo", "vivot5"))

        assertEquals("Motorola G3", ExactModelMatcher.expandQueryForAutocomplete("motog3"))
        assertEquals("OnePlus 12", ExactModelMatcher.expandQueryForAutocomplete("1+12"))
        assertEquals("Samsung A5", ExactModelMatcher.expandQueryForAutocomplete("samsunga5"))
    }

    @Test
    fun photoBoxStopsSpinningAfter10SecondsAndShowsViewPhotoButton() {
        var clickedModel: String? = null
        val loadingState = GsmArenaModelCardState(
            query = "Motorola G34",
            displayModelName = "Motorola G34",
            displayBrand = "Motorola",
            photoUri = null,
            isLoading = true
        )

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MyApplicationTheme {
                CompactDeviceSpecHeaderCard(
                    cardState = loadingState,
                    deviceSpec = null,
                    fallbackTitle = "Motorola G34",
                    cardRadius = 12.dp,
                    onPhotoClick = { _, _, _ -> },
                    onViewPhotoClick = { model -> clickedModel = model },
                    photoTimeoutMs = 10_000L
                )
            }
        }

        // Initially spinning while loading
        composeRule.mainClock.advanceTimeBy(1_000L)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1_000L))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo_loading_spinner", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("view_photo_fallback_button", useUnmergedTree = true).assertDoesNotExist()

        // After 10 seconds, spinner stops and "View photo" button appears
        composeRule.mainClock.advanceTimeBy(9_500L)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(9_500L))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo_loading_spinner", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("view_photo_fallback_button", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("spec_header_photo")
            .assertIsDisplayed()
            .assertTextContains("View photo")
            .performClick()
        composeRule.waitForIdle()
        assertEquals("Motorola G34", clickedModel)
    }
}
