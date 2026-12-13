package com.glassfinderpro.aakif

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BlockedGlassAndVoiceSearchTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    // -------------------------------------------------------------------------
    // PART 1: MATTE UV & PRIVACY UV BLOCKING + NE-MINUTE <UL> GROUP SEPARATION
    // -------------------------------------------------------------------------

    @Test
    fun blocksAllSpellingsOfMatteUvAndPrivacyUvWhilePreservingAllowedTypes() {
        val blocked = listOf(
            "ONE MINUTE MATTE UV GLASS",
            "ONE MINUTE PRIVACY UV GLASS",
            "Matte UV",
            "Matte-UV",
            "matte   uv",
            "MATTEUV",
            "UV Matte",
            "UV-Matte",
            "Privacy UV",
            "Privacy-UV",
            "PRIVACY   UV",
            "privacyuv",
            "UV Privacy",
            "UV-Privacy",
            "3D Privacy UV Glass",
            "Matte 3D UV"
        )
        for (raw in blocked) {
            assertTrue("Expected blocked: $raw", BlockedGlassTypeFilter.isBlockedGlassType(raw))
        }

        val allowed = listOf(
            "0.18MM GLASS",
            "300C BDL",
            "360°PRIYACY",
            "3D FULL GLUE",
            "3D FULL GLUE PRIVACY",
            "AG  GLASS",
            "HD  GLASS",
            "PRIVACY BDL",
            "PRIVACY GLASS",
            "UV GLASS",
            "ONE MINUTE ARC GLASS",
            "ONE MINUTE ARC PRIVACY GLASS",
            "ONE MINUTE FULL GLUE GLASS",
            "ONE MINUTE UV 3 IN 1",
            "ONE MINUTE UV GLASS",
            "PRINCE GLASS FULL GLUE GLASS",
            "PRINCE GLASS UV GLASS"
        )
        for (raw in allowed) {
            assertFalse("Expected allowed: $raw", BlockedGlassTypeFilter.isBlockedGlassType(raw))
        }
    }

    @Test
    fun offlineRoomCatalogFiltersMatteUvAndPrivacyUvBeforeIndexingMatchingMergingAndSharing() = runBlocking {
        val dao = db.catalogDao()

        // Seed Room directly as if saved offline from an older app version containing Matte UV & Privacy UV
        val meiboProducts = listOf(
            ProductItem(
                id = "m_f_vi02",
                title = "F-VI02",
                goodsNo = "F-VI02",
                description = "",
                categoryId = "cat_3d",
                categoryTitle = "3D FULL GLUE",
                imageUrl = "",
                mobiles = listOf("VIVO V27 PRO", "VIVO T2 PRO 5G", "VIVO S16 PRO"),
                stock = 10,
                price = 1.0
            ),
            ProductItem(
                id = "m_v_vi01",
                title = "V-VI01",
                goodsNo = "V-VI01",
                description = "",
                categoryId = "cat_uv",
                categoryTitle = "UV GLASS",
                imageUrl = "",
                mobiles = listOf("VIVO V27 PRO", "VIVO T2 PRO 5G", "VIVO S16 PRO"),
                stock = 10,
                price = 1.0
            ),
            ProductItem(
                id = "m_blocked_matte_uv",
                title = "M-UV99",
                goodsNo = "M-UV99",
                description = "",
                categoryId = "cat_muv",
                categoryTitle = "Matte-UV Glass",
                imageUrl = "",
                mobiles = listOf("VIVO V27 PRO", "VIVO T2 PRO 5G", "ONLY IN MATTE UV MODEL 999"),
                stock = 10,
                price = 1.0
            )
        )

        val neMinuteItems = listOf(
            NEMinuteItem(
                title = "ONE MINUTE MATTE UV GLASS",
                type = "UV SERISE",
                imageUrl = "",
                compatibleDevices = listOf("VIVO V27 PRO", "VIVO T2 PRO", "MATTE ONLY PHONE Z9"),
                deviceGroups = listOf(
                    DeviceGroup("Group 1", listOf("VIVO V27 PRO", "VIVO T2 PRO", "MATTE ONLY PHONE Z9"))
                )
            ),
            NEMinuteItem(
                title = "ONE MINUTE PRIVACY UV GLASS",
                type = "UV SERISE",
                imageUrl = "",
                compatibleDevices = listOf("VIVO V27 PRO", "VIVO T2 PRO", "PRIVACY ONLY PHONE X9"),
                deviceGroups = listOf(
                    DeviceGroup("Group 1", listOf("VIVO V27 PRO", "VIVO T2 PRO", "PRIVACY ONLY PHONE X9"))
                )
            ),
            NEMinuteItem(
                title = "ONE MINUTE UV 3 IN 1",
                type = "UV SERISE",
                imageUrl = "",
                compatibleDevices = listOf("VIVO V27", "VIVO V27 PRO", "VIVO T2 PRO"),
                deviceGroups = listOf(
                    DeviceGroup("U-44(MODEL CODE)", listOf("VIVO V27", "VIVO V27 PRO", "VIVO T2 PRO"))
                )
            ),
            NEMinuteItem(
                title = "ONE MINUTE FULL GLUE GLASS",
                type = "FULL GLUE SERISE",
                imageUrl = "",
                compatibleDevices = listOf("VIVO V27", "VIVO V27 PRO", "VIVO T2 PRO"),
                deviceGroups = listOf(
                    DeviceGroup("DM093(MODEL CODE)", listOf("VIVO V27", "VIVO V27 PRO", "VIVO T2 PRO"))
                )
            ),
            NEMinuteItem(
                title = "ONE MINUTE UV GLASS",
                type = "UV SERISE",
                imageUrl = "",
                compatibleDevices = listOf("VIVO V27", "VIVO V27 PRO", "VIVO T2 PRO"),
                deviceGroups = listOf(
                    DeviceGroup("U-44(MODEL CODE)", listOf("VIVO V27", "VIVO V27 PRO", "VIVO T2 PRO"))
                )
            )
        )

        dao.replaceMeiboCatalogAtomically(
            products = meiboProducts.mapIndexed { i, p -> CatalogEntityMapper.toMeiboEntity(p, i) },
            meta = CatalogSyncMetaEntity(CatalogSyncMetaEntity.SOURCE_MEIBO, itemCount = meiboProducts.size)
        )
        dao.replaceNeMinuteCatalogAtomically(
            items = neMinuteItems.mapIndexed { i, n -> CatalogEntityMapper.toNeMinuteEntity(n, i) },
            meta = CatalogSyncMetaEntity(CatalogSyncMetaEntity.SOURCE_NEMINUTE, itemCount = neMinuteItems.size)
        )
        dao.replaceMeiboCategoriesAtomically(
            categories = listOf(
                CategoryItem("cat_3d", "3D FULL GLUE"),
                CategoryItem("cat_uv", "UV GLASS"),
                CategoryItem("cat_muv", "Matte-UV Glass"),
                CategoryItem("cat_puv", "Privacy UV")
            ).mapIndexed { i, c -> CatalogEntityMapper.toCategoryEntity(c, i) },
            meta = CatalogSyncMetaEntity(CatalogSyncMetaEntity.SOURCE_MEIBO_CATEGORIES, itemCount = 4)
        )

        val repo = CatalogIndexRepository.createForTesting(
            context = context,
            catalogDao = dao,
            clock = { 1_000L },
            meiboFetcher = { _, _ -> ConditionalCatalogResult.NotModified() },
            neMinuteFetcher = { _, _ -> ConditionalCatalogResult.NotModified() }
        )

        val index = repo.ensureLocalIndexLoaded()

        // 1. Blocked categories and models exclusive to blocked glass types must NOT enter index or suggestions
        assertEquals(listOf("3D FULL GLUE", "UV GLASS"), repo.meiboCategories.value.map { it.title })
        assertFalse(index.allCleanLabels.any { it.contains("Z9", ignoreCase = true) || it.contains("X9", ignoreCase = true) || it.contains("999") })

        // 2. Vivo V27 Pro and Vivo T2 Pro 5G must contain ONLY allowed glass types
        for (query in listOf("Vivo V27 Pro", "Vivo T2 Pro 5G")) {
            val outcome = index.search(query)
            val merged = GlassGroupMerger.mergeGroups(
                query = query,
                meiboProducts = outcome.meiboProducts,
                neMinuteItems = outcome.neMinuteItems,
                dualNetworkModels = index.dualNetworkModels
            )
            val allLabels = merged.flatMap { it.glassLabels }
            assertTrue("Expected allowed labels for $query, got $allLabels", allLabels.isNotEmpty())
            assertFalse("Matte UV leaked into $query: $allLabels", allLabels.any { BlockedGlassTypeFilter.isBlockedGlassType(it) })
            assertTrue("Expected 3D Full Glue in $allLabels", allLabels.any { it.equals("3D Full Glue", ignoreCase = true) })
            assertTrue("Expected UV in $allLabels", allLabels.any { it.equals("UV", ignoreCase = true) })
            assertTrue("Expected UV 3 in 1 in $allLabels", allLabels.any { it.equals("UV 3 in 1", ignoreCase = true) })
            assertTrue("Expected Full Glue in $allLabels", allLabels.any { it.equals("Full Glue", ignoreCase = true) })

            val copyText = GlassGroupMerger.formatCopyText(query, merged)
            val shareText = GlassGroupMerger.formatShareText(query, merged)
            assertFalse(copyText.contains("Matte UV", ignoreCase = true))
            assertFalse(copyText.contains("Privacy UV", ignoreCase = true))
            assertFalse(shareText.contains("Matte UV", ignoreCase = true))
            assertFalse(shareText.contains("Privacy UV", ignoreCase = true))
        }

        // 3. Model that existed ONLY in blocked glass types must return nothing ("No glass found")
        val blockedOnlyOutcome = index.search("MATTE ONLY PHONE Z9")
        val blockedOnlyMerged = GlassGroupMerger.mergeGroups(
            query = "MATTE ONLY PHONE Z9",
            meiboProducts = blockedOnlyOutcome.meiboProducts,
            neMinuteItems = blockedOnlyOutcome.neMinuteItems,
            dualNetworkModels = index.dualNetworkModels
        )
        assertTrue(blockedOnlyMerged.isEmpty())
        assertEquals("No glass found", GlassGroupMerger.formatCopyText("MATTE ONLY PHONE Z9", blockedOnlyMerged))
    }

    @Test
    fun neMinuteParserKeepsSeparateUlGroupsDistinctWithoutMerging() {
        val html = """
            <div class="Jieguo_list">
              <div class="Jieguo_list_left"><img src="/img/uv3in1.jpg" /></div>
              <div class="Jieguo_list_right">
                <div class="Jieguo_list_right_top">
                  <h2>ONE MINUTE UV 3 IN 1</h2>
                  <p>UV SERISE</p>
                </div>
                <ul>
                  <li>U-44(MODEL CODE)</li>
                  <li>VIVO V27</li>
                  <li>VIVO V27 PRO</li>
                  <li>VIVO T2 PRO</li>
                </ul>
                <ul>
                  <li>REDMI NOTE 15（5G）</li>
                  <li>REDMI NOTE 15（4G）</li>
                  <li>HONOR X50</li>
                  <li>HONOR X9B</li>
                </ul>
              </div>
            </div>
        """.trimIndent()

        val scraper = NEMinuteScraper(context)
        val parsed = scraper.parseHtml(html)
        assertEquals(1, parsed.size)
        assertEquals("Each <ul> must stay its own DeviceGroup", 2, parsed[0].deviceGroups.size)

        val index = CatalogSearchIndex.build(emptyList(), parsed)
        val v27Outcome = index.search("Vivo V27 Pro")
        val merged = GlassGroupMerger.mergeGroups(
            query = "Vivo V27 Pro",
            meiboProducts = v27Outcome.meiboProducts,
            neMinuteItems = v27Outcome.neMinuteItems,
            dualNetworkModels = index.dualNetworkModels
        )
        val models = merged.flatMap { it.models }
        assertTrue("Expected Vivo T2 Pro in group", models.any { it.equals("Vivo T2 Pro", ignoreCase = true) })
        assertFalse("Must NOT merge separate <ul> Redmi Note 15 into Vivo V27 Pro", models.any { it.contains("Redmi Note 15", ignoreCase = true) })
        assertFalse("Must NOT merge separate <ul> Honor X50 into Vivo V27 Pro", models.any { it.contains("Honor X50", ignoreCase = true) })
    }

    // -------------------------------------------------------------------------
    // PART 2: SMART MULTILINGUAL VOICE SEARCH
    // -------------------------------------------------------------------------

    @Test
    fun voiceCleanerHandlesRequiredMultilingualAndSelfCorrectionCases() {
        assertEquals("Motorola G34", VoiceSearchHelper.cleanQuery("umm moto g thirty four"))
        assertEquals("Vivo T5", VoiceSearchHelper.cleanQuery("Vivo vivo T5 glass venum"))
        assertEquals("Samsung A55", VoiceSearchHelper.cleanQuery("Samsung A54, no, A55"))
        assertEquals("Redmi Note 13 Pro+", VoiceSearchHelper.cleanQuery("redmi note thirteen pro plus"))

        // Additional edge cases: brand carry-over, brand change, elongated fillers, brand normalizations
        assertEquals("Vivo T5X", VoiceSearchHelper.cleanQuery("Vivo T5, no, T5x"))
        assertEquals("Samsung A55", VoiceSearchHelper.cleanQuery("Vivo T5, no, Samsung A55"))
        assertEquals("OnePlus 12R", VoiceSearchHelper.cleanQuery("aaah i want glass for one plus twelve r"))
        assertEquals("iPhone 15 Pro", VoiceSearchHelper.cleanQuery("uhhh show me i phone fifteen pro"))
        assertEquals("Realme Narzo 70 5G", VoiceSearchHelper.cleanQuery("ohh real me narzo seventy 5g ka glass chahiye"))
        assertEquals("Motorola G34 Power", VoiceSearchHelper.cleanQuery("moto g-g thirty four power"))
    }

    @Test
    fun voiceMatcherUsesStrictExactCatalogMatchingWithNoSuffixGuessing() {
        val catalog = listOf(
            "Motorola G34",
            "Motorola G34 Power",
            "Vivo T5",
            "Vivo T5x",
            "Samsung Galaxy A54",
            "Samsung Galaxy A55",
            "Redmi Note 13 Pro+",
            "OnePlus 12R"
        )

        // 1. Single exact match -> ExactMatch (auto-search)
        val motoMatch = VoiceSearchHelper.resolveBestHypothesis(
            hypotheses = listOf("umm moto g thirty four", "motorola g34"),
            catalogModels = catalog
        )
        assertTrue("Expected ExactMatch, got $motoMatch", motoMatch is VoiceMatchResult.ExactMatch)
        assertEquals("Motorola G34", (motoMatch as VoiceMatchResult.ExactMatch).matchedModel)

        val vivoT5Match = VoiceSearchHelper.resolveBestHypothesis(
            hypotheses = listOf("Vivo vivo T5 glass venum"),
            catalogModels = catalog
        )
        assertTrue(vivoT5Match is VoiceMatchResult.ExactMatch)
        assertEquals("Vivo T5", (vivoT5Match as VoiceMatchResult.ExactMatch).matchedModel)

        val samsungA55Match = VoiceSearchHelper.resolveBestHypothesis(
            hypotheses = listOf("Samsung A54, no, A55"),
            catalogModels = catalog
        )
        assertTrue(samsungA55Match is VoiceMatchResult.ExactMatch)
        assertEquals("Samsung A55", (samsungA55Match as VoiceMatchResult.ExactMatch).matchedModel)

        val redmiMatch = VoiceSearchHelper.resolveBestHypothesis(
            hypotheses = listOf("redmi note thirteen pro plus"),
            catalogModels = catalog
        )
        assertTrue(redmiMatch is VoiceMatchResult.ExactMatch)
        assertEquals("Redmi Note 13 Pro+", (redmiMatch as VoiceMatchResult.ExactMatch).matchedModel)

        // 2. Several exact matches across N-best hypotheses -> MultipleMatches (tappable choices)
        val multiMatch = VoiceSearchHelper.resolveBestHypothesis(
            hypotheses = listOf("Vivo T5", "Vivo T5x"),
            catalogModels = catalog
        )
        assertTrue("Expected MultipleMatches, got $multiMatch", multiMatch is VoiceMatchResult.MultipleMatches)
        val choices = (multiMatch as VoiceMatchResult.MultipleMatches).choices
        assertEquals(2, choices.size)
        assertTrue(choices.any { it.equals("Vivo T5", ignoreCase = true) })
        assertTrue(choices.any { it.equals("Vivo T5X", ignoreCase = true) })

        // 3. Zero exact matches -> NoMatch (NEVER fuzzy-guesses T5x when user said T5 Pro, or G34 when user said G340)
        val noSuffixGuess = VoiceSearchHelper.resolveBestHypothesis(
            hypotheses = listOf("Vivo T5 Pro"),
            catalogModels = catalog
        )
        assertTrue("Must NOT guess Vivo T5 or T5x for Vivo T5 Pro: $noSuffixGuess", noSuffixGuess is VoiceMatchResult.NoMatch)
        assertEquals("Vivo T5 Pro", (noSuffixGuess as VoiceMatchResult.NoMatch).cleanedQuery)

        val noNumberGuess = VoiceSearchHelper.resolveBestHypothesis(
            hypotheses = listOf("Motorola G340"),
            catalogModels = catalog
        )
        assertTrue("Must NOT guess Motorola G34 for Motorola G340: $noNumberGuess", noNumberGuess is VoiceMatchResult.NoMatch)
        assertEquals("Motorola G340", (noNumberGuess as VoiceMatchResult.NoMatch).cleanedQuery)

        // 4. Android 13+ biasing strings include real catalog models cleanly
        val biasing = VoiceSearchHelper.buildBiasingStrings(catalog, maxCount = 50)
        assertTrue(biasing.contains("Motorola G34"))
        assertTrue(biasing.contains("Redmi Note 13 Pro+"))
        assertTrue(biasing.size <= 50)
    }
}
