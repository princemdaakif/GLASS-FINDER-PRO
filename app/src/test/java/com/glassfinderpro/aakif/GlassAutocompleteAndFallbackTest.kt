package com.glassfinderpro.aakif

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.glassfinderpro.aakif.ui.theme.MyApplicationTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi")
class GlassAutocompleteAndFallbackTest {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun tearDown() {
        GlassAiFallbackEngine.clearSessionCache()
    }

    @Test
    fun toCompactSearchKey_andMatchesTypedQuery_preserveSeriesParens_like4c() {
        assertEquals("nothingphone4c", ExactModelMatcher.toCompactSearchKey("Nothing Phone (4c)"))
        assertEquals("nothingphone3a", ExactModelMatcher.toCompactSearchKey("Nothing Phone (3a)"))
        assertEquals("vivov80lite", ExactModelMatcher.toCompactSearchKey("Vivo V80 Lite (in/pk)"))
        assertEquals("vivov80", ExactModelMatcher.toCompactSearchKey("Vivo V80 (India)"))

        assertTrue(GlassGroupMerger.matchesTypedQuery("Nothing Phone (4c)", "Nothing", "Nothing Phone 4"))
        assertTrue(GlassGroupMerger.matchesTypedQuery("Nothing Phone 4c", "Nothing", "Nothing Phone 4"))
        assertTrue(GlassGroupMerger.matchesTypedQuery("Nothing Phone (4c)", "Nothing", "4c"))
        assertFalse(GlassGroupMerger.matchesTypedQuery("Nothing Phone (3a)", "Nothing", "Nothing Phone 4"))
    }

    @Test
    fun shouldTriggerFallback_handlesEmptyAndNoOtherSharedModels() {
        assertTrue(GlassAiFallbackEngine.shouldTriggerFallback(emptyList()))

        val dedicatedOnly = listOf(
            MergedGlassGroup(
                id = "g1",
                glassLabels = listOf("HD"),
                models = emptyList()
            )
        )
        assertTrue(GlassAiFallbackEngine.shouldTriggerFallback(dedicatedOnly))

        val sharedGroup = listOf(
            MergedGlassGroup(
                id = "g2",
                glassLabels = listOf("HD"),
                models = listOf("Nothing Phone 4a")
            )
        )
        assertFalse(GlassAiFallbackEngine.shouldTriggerFallback(sharedGroup))
    }

    @Test
    fun buildGlassFallbackRounds_returns6TemperedGlassPrompts_withSpecHint() {
        val rounds = GlassAiFallbackEngine.buildGlassFallbackRounds(
            model = "Nothing Phone (4c)",
            specHint = "6.77 inch, Flat"
        )
        assertEquals(6, rounds.size)
        assertTrue(rounds.all { it.prompt.contains("tempered glass", ignoreCase = true) || it.prompt.contains("screen protector", ignoreCase = true) })
        assertTrue(rounds.last().prompt.contains("6.77 inch, Flat"))
    }

    @Test
    fun parseAndMergeGlassRoundModels_dedupsExcludesSelfAndCountsConsensus() {
        val round1Payload = AiModeExtractionPayload(
            status = "ok",
            text = "• Nothing Phone (4c)\n• Nothing Phone 4a\n• CMF Phone 2 Pro",
            bullets = listOf("Nothing Phone (4c)", "Nothing Phone 4a", "CMF Phone 2 Pro")
        )
        val round2Payload = AiModeExtractionPayload(
            status = "ok",
            text = "• Nothing Phone 4a\n• Nothing Phone 4b",
            bullets = listOf("Nothing Phone 4a", "Nothing Phone 4b")
        )

        val parsed1 = GlassAiFallbackEngine.parseGlassRoundModels(
            payload = round1Payload,
            queryModel = "Nothing Phone (4c)",
            sourceUrl = "https://www.google.com/search?q=test",
            defaultTierTag = "Direct"
        )
        val merged1 = GlassAiFallbackEngine.mergeGlassRoundModels(emptyList(), parsed1, "Nothing Phone (4c)")
        assertTrue(merged1.none { ExactModelMatcher.toCompactSearchKey(it.name) == "nothingphone4c" })
        assertTrue(merged1.any { it.name.contains("4a", ignoreCase = true) })

        val parsed2 = GlassAiFallbackEngine.parseGlassRoundModels(
            payload = round2Payload,
            queryModel = "Nothing Phone (4c)",
            sourceUrl = "https://www.google.com/search?q=test2",
            defaultTierTag = "Direct"
        )
        val merged2 = GlassAiFallbackEngine.mergeGlassRoundModels(merged1, parsed2, "Nothing Phone (4c)")
        val topModel = merged2.first()
        assertTrue(topModel.name.contains("4a", ignoreCase = true))
        assertEquals(2, topModel.hitCount)
    }

    @Test
    fun glassAiFallbackCard_showsProgressStepsAndStreamingChips() {
        var clickedModel: String? = null
        var stopped = false
        val rounds = GlassAiFallbackEngine.buildGlassFallbackRounds("Nothing Phone 4c")
        val state = GlassAiFallbackState(
            query = "Nothing Phone 4c",
            isRunning = true,
            currentStepIndex = 2,
            completedSteps = 2,
            totalSteps = 6,
            roundSpecs = rounds,
            stepStatuses = listOf(
                SweepRoundStatus.DONE_WITH_MODELS,
                SweepRoundStatus.DONE_EMPTY,
                SweepRoundStatus.RUNNING,
                SweepRoundStatus.PENDING,
                SweepRoundStatus.PENDING,
                SweepRoundStatus.PENDING
            ),
            stepGains = mapOf(0 to 2),
            progress = 0.42f,
            statusText = "Step 3 of 6 • Same Size",
            models = listOf(
                CompatibleComboModel(name = "Nothing Phone 4a", hitCount = 2, tierTag = "Direct"),
                CompatibleComboModel(name = "Nothing Phone 4b", hitCount = 1, tierTag = "Universal")
            )
        )

        composeRule.setContent {
            MyApplicationTheme {
                GlassAiFallbackCard(
                    state = state,
                    query = "Nothing Phone 4c",
                    cardRadius = 14.dp,
                    animationsDisabled = true,
                    onModelClick = { clickedModel = it },
                    onStop = { stopped = true },
                    onRetry = {},
                    onOpenVerify = {},
                    onCopy = {},
                    onWhatsApp = {},
                    onShare = {}
                )
            }
        }

        composeRule.onNodeWithTag("glass_ai_fallback_card").assertIsDisplayed()
        composeRule.onNodeWithTag("glass_ai_fallback_progress").assertIsDisplayed()
        composeRule.onNodeWithTag("glass_ai_fallback_steps_row").assertIsDisplayed()
        composeRule.onNodeWithText("2×").assertIsDisplayed()
        composeRule.onNodeWithText("Nothing Phone 4a").performClick()
        assertEquals("Nothing Phone 4a", clickedModel)
        composeRule.onNodeWithTag("glass_ai_fallback_stop_button").performClick()
        assertTrue(stopped)
    }

    @Test
    fun vivoY32_5G_withRequireExplicitNetworkMatch_doesNotMatchLegacy2021Y32_Y31Group() {
        val legacyY32Product = ProductItem(
            id = "legacy_y32",
            goodsNo = "AG-Y20",
            title = "AG-Y20",
            description = "AG Privacy",
            imageUrl = "",
            stock = 10,
            price = 1.0,
            categoryId = "cat_vivo",
            categoryTitle = "Vivo",
            mobiles = listOf("Vivo Y20", "Vivo Y21", "Vivo Y31", "Vivo Y32")
        )
        val explicitY325GProduct = ProductItem(
            id = "new_y32_5g",
            goodsNo = "HD-Y32-5G",
            title = "HD-Y32-5G",
            description = "HD Clear",
            imageUrl = "",
            stock = 10,
            price = 1.0,
            categoryId = "cat_vivo",
            categoryTitle = "Vivo",
            mobiles = listOf("Vivo Y32 5G", "Vivo Y39 5G")
        )

        val indexWithLegacyOnly = CatalogSearchIndex.build(
            meiboProducts = listOf(legacyY32Product),
            neMinuteItems = emptyList()
        )
        val blockedOutcome = indexWithLegacyOnly.search(
            rawQuery = "Vivo Y32 5G",
            requireExplicitNetworkMatch = true
        )
        assertTrue(blockedOutcome.matchedModels.isEmpty())
        assertTrue(blockedOutcome.meiboProducts.isEmpty())

        // Legacy unqualified search still works when user intentionally looks up old 2021 Vivo Y32
        val legacyOutcome = indexWithLegacyOnly.search(
            rawQuery = "Vivo Y32",
            requireExplicitNetworkMatch = false
        )
        assertTrue(legacyOutcome.matchedModels.any { it.contains("Y31", ignoreCase = true) })

        // Explicit 5G catalog entry still matches under strict mode
        val indexWithExplicit5G = CatalogSearchIndex.build(
            meiboProducts = listOf(legacyY32Product, explicitY325GProduct),
            neMinuteItems = emptyList()
        )
        val matched5G = indexWithExplicit5G.search(
            rawQuery = "Vivo Y32 5G",
            requireExplicitNetworkMatch = true
        )
        assertEquals(1, matched5G.meiboProducts.size)
        assertEquals("new_y32_5g", matched5G.meiboProducts.single().id)
        assertTrue(matched5G.matchedModels.any { it.contains("Y39", ignoreCase = true) })
        assertTrue(matched5G.matchedModels.none { it.contains("Y31", ignoreCase = true) })
    }

    @Test
    fun buildGlassSpecHint_includesLaunchYear_andFirstPromptCarriesIt() {
        val spec = DeviceSpec(
            model = "Vivo Y32 5G",
            brand = "Vivo",
            displayInches = 6.87f
        )
        val hint = GlassAiFallbackEngine.buildGlassSpecHint(spec = spec, launchYear = 2026)
        assertTrue(hint.contains("6.87 inch"))
        assertTrue(hint.contains("2026 model"))

        val rounds = GlassAiFallbackEngine.buildGlassFallbackRounds("Vivo Y32 5G", hint)
        assertTrue(rounds.first().prompt.contains("6.87 inch, 2026 model"))
        assertTrue(rounds.last().prompt.contains("6.87 inch, 2026 model"))
    }
}
