package com.glassfinderpro.aakif

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DisplayComboEngineTest {

    @Test
    fun buildAiModeUrl_usesUdm50AndShortHighRecallPrompts() {
        val url = DisplayComboEngine.buildAiModeUrl("oppo a3x", ComboPartType.DISPLAY_COMBO)
        assertTrue(url.startsWith("https://www.google.com/search?q="))
        assertTrue(url.endsWith("&udm=50&hl=en&gl=in"))
        assertTrue(url.contains("OPPO+A3X"))
        assertFalse(url.contains(" "))

        assertEquals(
            "\"VIVO T5 PRO\" battery model code and compatible phone models list — include OEM and aftermarket universal replacement batteries (India and global)",
            DisplayComboEngine.buildPartPrompt("vivo t5 pro", SparePartType.BATTERY)
        )
        assertEquals(
            "BB50 battery compatible phone models list only",
            DisplayComboEngine.buildCodePrompt("bb50", SparePartType.BATTERY)
        )
        assertEquals(
            "BB50 battery compatible phone models list only",
            DisplayComboEngine.buildPartPrompt("BB50", SparePartType.BATTERY)
        )
    }

    @Test
    fun isAllowedAutoNavigationUrl_blocksUnsafeSchemesAndNonGoogleHosts() {
        assertTrue(DisplayComboEngine.isAllowedAutoNavigationUrl("https://www.google.com/search?q=test&udm=50"))
        assertTrue(DisplayComboEngine.isAllowedAutoNavigationUrl("https://consent.google.com/m"))
        assertFalse(DisplayComboEngine.isAllowedAutoNavigationUrl("http://www.google.com/search?q=test"))
        assertFalse(DisplayComboEngine.isAllowedAutoNavigationUrl("javascript:alert(1)"))
        assertFalse(DisplayComboEngine.isAllowedAutoNavigationUrl("intent://example.com"))
        assertFalse(DisplayComboEngine.isAllowedAutoNavigationUrl("https://evil.example.com/phish"))
    }

    @Test
    fun parseJsPayloadDetailed_decodesDoubleEncodedStringNoDataAndBodySig() {
        val inner = JSONObject().apply {
            put("items", JSONArray(listOf("No verified cross-matching models found")))
            put("sources", JSONArray(listOf("universaldisplay.in")))
            put("hasFeedbackBar", true)
            put("noDataMessage", true)
            put("bodySignature", "42:No verified|models found")
            put("blocked", false)
            put("blockReason", "")
            put("debugCount", 1)
        }.toString()
        val doubleEncoded = JSONObject.quote(inner)

        val payload = DisplayComboEngine.parseJsPayloadDetailed(doubleEncoded)
        assertEquals("ready", payload.status)
        assertEquals(listOf("No verified cross-matching models found"), payload.bullets)
        assertEquals(listOf("universaldisplay.in"), payload.sources)
        assertTrue(payload.hasFeedbackBar)
        assertTrue(payload.noDataMessage)
        assertEquals("42:No verified|models found", payload.bodySignature)
        assertFalse(payload.blocked)
        assertEquals(1, payload.debugCount)
    }

    @Test
    fun parseJsPayloadDetailed_detectsBlockedOnlyWhenFlagged() {
        val consentInner = JSONObject().apply {
            put("items", JSONArray())
            put("sources", JSONArray())
            put("hasFeedbackBar", false)
            put("noDataMessage", false)
            put("blocked", true)
            put("blockReason", "consent")
            put("debugCount", 0)
        }.toString()
        val consentPayload = DisplayComboEngine.parseJsPayloadDetailed(JSONObject.quote(consentInner))
        assertTrue(consentPayload.blocked)
        assertEquals("consent", consentPayload.status)

        val normalSignInPage = JSONObject().apply {
            put("items", JSONArray(listOf("OPPO A6x 4G")))
            put("sources", JSONArray())
            put("hasFeedbackBar", false)
            put("noDataMessage", false)
            put("blocked", false)
            put("blockReason", "")
            put("debugCount", 1)
            put("text", "Sign in\nOPPO A6x 4G")
        }.toString()
        val signInPayload = DisplayComboEngine.parseJsPayloadDetailed(JSONObject.quote(normalSignInPage))
        assertFalse(signInPayload.blocked)
        assertEquals("ready", signInPayload.status)
    }

    @Test
    fun extractComboResult_rejectsShoppingPricesCarouselJunkAndExtractsPartCodes() {
        val dirtyBullets = listOf(
            "Vivo V70 FE 5G₹37",
            "952",
            "Vivo V70 FE Released 2026",
            "Vivo V70 FE 5G And Touchscreen (100% Original)",
            "Vivo V70 FE 5G And",
            "No verified cross-matching models found (9020 mAh battery compatibility data unavailable)",
            "If you share the OEM battery photo of your device I can double-check",
            "BB50",
            "BB49",
            "BLP923",
            "BM5T",
            "BN57",
            "EB-BA546ABY",
            "BP4K",
            "BA957",
            "Vivo V70 FE 5G",
            "Vivo V70 FE 5G (V2558)",
            "Vivo Y29 (4G / 5G) - BB50"
        )

        val result = DisplayComboParser.extractComboResultForPart(
            rawText = dirtyBullets.joinToString("\n"),
            queryModel = "VIVO T5 PRO",
            sparePart = SparePartType.BATTERY,
            sourceUrl = "https://www.google.com/search?q=test&udm=50",
            bullets = dirtyBullets
        )

        val modelNames = result.compatibleModels.map { it.name }
        assertEquals(
            listOf("Vivo V70 FE 5G", "Vivo Y29 (4G / 5G)"),
            modelNames
        )
        assertEquals(
            listOf("BB50", "BB49", "BLP923", "BM5T", "BN57", "EB-BA546ABY", "BP4K", "BA957"),
            result.partCodes
        )
        // Honest badges: only Vivo Y29 references confirmed code BB50
        assertEquals(ComboConfidence.VERIFY_FLEX, result.compatibleModels[0].confidence)
        assertEquals(ComboConfidence.SAME_CODE, result.compatibleModels[1].confidence)
        // No refusal/GSMArena junk inside Fitment Notes
        assertFalse(result.notes.contains("If you share", ignoreCase = true))
        assertFalse(result.notes.contains("Released", ignoreCase = true))
    }

    @Test
    fun extractComboResult_preservesAll14OppoA6xModelsAndStripsDomains() {
        val bullets = listOf(
            "• OPPO A6x 4G universaldisplay.in",
            "OPPO A6x 5G",
            "- OPPO A6 4G mobilecombo.co.in",
            "* OPPO A6 5G",
            "1. OPPO A6s 4G",
            "2. OPPO A6s 5G sparesindia.com",
            "OPPO A6t 4G",
            "OPPO A6t 5G",
            "OPPO A6t Pro 4G",
            "OPPO A6 Pro 5G (India) gsmarena.com",
            "Realme 15x 5G",
            "Realme Narzo 90x 5G",
            "Realme C85 4G",
            "Realme C85 5G example.net",
            "OPPO A6x 4G",
            "\"OPPO A6X\" universal compatible display combo folder models list India only bullet list model names no extra text"
        )

        val result = DisplayComboParser.extractComboResultForPart(
            rawText = "Sign in\nAsk anything\nAll Mode\n" + bullets.joinToString("\n"),
            queryModel = "OPPO A6X",
            sparePart = SparePartType.DISPLAY,
            sourceUrl = "https://www.google.com/search?q=test&udm=50",
            bullets = bullets
        )

        val expected = listOf(
            "OPPO A6x 4G",
            "OPPO A6x 5G",
            "OPPO A6 4G",
            "OPPO A6 5G",
            "OPPO A6s 4G",
            "OPPO A6s 5G",
            "OPPO A6t 4G",
            "OPPO A6t 5G",
            "OPPO A6t Pro 4G",
            "OPPO A6 Pro 5G (India)",
            "Realme 15x 5G",
            "Realme Narzo 90x 5G",
            "Realme C85 4G",
            "Realme C85 5G"
        )

        assertEquals(expected, result.compatibleModels.map { it.name })
        // Never fake Direct Fit badges
        assertTrue(result.compatibleModels.all { it.confidence == ComboConfidence.VERIFY_FLEX })
    }

    @Test
    fun extractComboResult_preservesParentheticalCodesAndNetworkTags() {
        val bullets = listOf(
            "Vivo Y28s 5G (V2338)",
            "OPPO A3 (4G / 5G)",
            "Redmi Note 13 (India) universaldisplay.in"
        )
        val result = DisplayComboParser.extractComboResultForPart(
            rawText = bullets.joinToString("\n"),
            queryModel = "VIVO T3X",
            sparePart = SparePartType.DISPLAY,
            sourceUrl = "https://www.google.com/search?q=test&udm=50",
            bullets = bullets
        )

        val names = result.compatibleModels.map { it.name }
        assertEquals(
            listOf("Vivo Y28s 5G", "OPPO A3 (4G / 5G)", "Redmi Note 13 (India)"),
            names
        )
        assertTrue("Phone model numbers inside parens must not leak into partCodes", result.partCodes.isEmpty())
    }

    @Test
    fun roundTripEntitySerialization_preservesModelsPartCodesAndMetadata() {
        val original = DisplayComboResult(
            modelKey = "VIVO T5",
            displayModel = "VIVO T5",
            partType = ComboPartType.BATTERY,
            panelSummary = "6.72\" • AMOLED • 120Hz",
            compatibleModels = listOf(
                CompatibleComboModel("IQOO Z9", ComboConfidence.SAME_CODE, "Same flex"),
                CompatibleComboModel("VIVO Y200", ComboConfidence.VERIFY_FLEX, "Check frame")
            ),
            partCodes = listOf("BB50", "BB49"),
            notes = "Check IC revision",
            rawExcerpt = "Sample excerpt",
            sourceUrl = "https://www.google.com/search?q=test&udm=50",
            updatedAtMs = 1_700_000_000_000L
        )
        val entity = DisplayComboEngine.resultToEntity(original)
        val restored = DisplayComboEngine.entityToResult(entity, fromCache = true)
        assertEquals(original.modelKey, restored.modelKey)
        assertEquals(original.partType, restored.partType)
        assertEquals(original.panelSummary, restored.panelSummary)
        assertEquals(2, restored.compatibleModels.size)
        assertEquals("IQOO Z9", restored.compatibleModels[0].name)
        assertEquals(ComboConfidence.SAME_CODE, restored.compatibleModels[0].confidence)
        assertEquals(listOf("BB50", "BB49"), restored.partCodes)
        assertTrue(restored.fromCache)
    }

    @Test
    fun parseJsPayloadDetailed_decodesStructuredHeadingItems() {
        val itemsArr = JSONArray().apply {
            put(JSONObject().apply {
                put("text", "Vivo V27 5G / Vivo V27 Pro 5G")
                put("sectionHeading", "Sold in India:")
            })
            put(JSONObject().apply {
                put("text", "Vivo S16 Pro")
                put("sectionHeading", "Global / Imported Models:")
            })
        }
        val inner = JSONObject().apply {
            put("items", itemsArr)
            put("sources", JSONArray(listOf("combodekho.in")))
            put("hasFeedbackBar", true)
            put("noDataMessage", false)
            put("bodySignature", "2:50:Vivo|Pro")
            put("blocked", false)
            put("blockReason", "")
            put("debugCount", 2)
            put("text", "Sold in India:\nVivo V27 5G / Vivo V27 Pro 5G\nGlobal / Imported Models:\nVivo S16 Pro")
        }.toString()

        val payload = DisplayComboEngine.parseJsPayloadDetailed(JSONObject.quote(inner))
        assertEquals(2, payload.bulletItems.size)
        assertEquals("Sold in India:", payload.bulletItems[0].sectionHeading)
        assertEquals("Vivo V27 5G / Vivo V27 Pro 5G", payload.bulletItems[0].text)
        assertEquals("Global / Imported Models:", payload.bulletItems[1].sectionHeading)
        assertEquals("Vivo S16 Pro", payload.bulletItems[1].text)
    }

    @Test
    fun extractComboResult_vivoT2Pro_extractsAll15UniqueModelsSplitsSlashesAndFiltersGarbageNotes() {
        val structured = listOf(
            ExtractedBulletItem("Vivo T2 Pro (V2321)", "Sold in India (Aftermarket / Universal):"),
            ExtractedBulletItem("Vivo T2 Pro 5G", "Sold in India:"),
            ExtractedBulletItem("iQOO Z7 Pro", "Sold in India:"),
            ExtractedBulletItem("iQOO Z7 Pro 5G", "Sold in India:"),
            ExtractedBulletItem("Vivo V27 5G / Vivo V27 Pro 5G", "Sold in India:"),
            ExtractedBulletItem("Vivo V29e", "Sold in India:"),
            ExtractedBulletItem("Vivo V30e 5G", "Sold in India:"),
            ExtractedBulletItem("Vivo Y200 Pro 5G", "Sold in India:"),
            ExtractedBulletItem("Vivo Y300 Plus 5G", "Sold in India:"),
            ExtractedBulletItem("Vivo S16", "Global / Imported:"),
            ExtractedBulletItem("Vivo S16 Pro", "Global / Imported:"),
            ExtractedBulletItem("Vivo S17e", "Global / Imported:"),
            ExtractedBulletItem("Vivo V29 Lite 5G", "Global / Imported:"),
            ExtractedBulletItem("Vivo V29 SE 5G", "Global / Imported:"),
            ExtractedBulletItem("Vivo Y78 5G", "Global / Imported:"),
            ExtractedBulletItem("Vivo Y78 Plus", "Global / Imported:"),
            ExtractedBulletItem("Vivo V99 Fake", "Why it might not match:")
        )
        val rawText = buildString {
            appendLine("Without-frame (loose) folder only — with-frame cutouts differ")
            appendLine("Let me know whether you need UV tempered glass or a specific listing for your budget")
            appendLine("If you are looking for a specific device I can share more details")
            appendLine("Check AMOLED in-display fingerprint vs Incell/TFT")
        }

        val result = DisplayComboParser.extractComboResultForPart(
            rawText = rawText,
            queryModel = "VIVO T2 PRO",
            sparePart = SparePartType.DISPLAY,
            sourceUrl = "https://www.google.com/search?q=test&udm=50",
            bulletItems = structured
        )

        val names = result.compatibleModels.map { it.name }
        assertEquals("Expected all 15 unique Vivo T2 Pro cross-compatible models, got: $names", 15, names.size)
        assertTrue(names.contains("Vivo T2 Pro 5G"))
        assertTrue(names.contains("iQOO Z7 Pro 5G"))
        assertTrue(names.contains("Vivo V27 5G"))
        assertTrue(names.contains("Vivo V27 Pro 5G"))
        assertTrue(names.contains("Vivo V29e"))
        assertTrue(names.contains("Vivo V30e 5G"))
        assertTrue(names.contains("Vivo Y200 Pro 5G"))
        assertTrue(names.contains("Vivo Y300 Plus 5G"))
        assertTrue(names.contains("Vivo S16"))
        assertTrue(names.contains("Vivo S16 Pro"))
        assertTrue(names.contains("Vivo S17e"))
        assertTrue(names.contains("Vivo V29 Lite 5G"))
        assertTrue(names.contains("Vivo V29 SE 5G"))
        assertTrue(names.contains("Vivo Y78 5G"))
        assertTrue(names.contains("Vivo Y78 Plus"))
        assertFalse(names.any { it.contains("V99") })

        val t2Entry = result.compatibleModels.first { it.name == "Vivo T2 Pro 5G" }
        assertEquals("India", t2Entry.marketTag)
        val v27Entry = result.compatibleModels.first { it.name == "Vivo V27 5G" }
        assertEquals("India", v27Entry.marketTag)

        val s16Entry = result.compatibleModels.first { it.name == "Vivo S16" }
        assertEquals("Global", s16Entry.marketTag)

        assertTrue(result.notes.contains("Without-frame", ignoreCase = true))
        assertTrue(result.notes.contains("AMOLED", ignoreCase = true))
        assertFalse(result.notes.contains("whether you", ignoreCase = true))
        assertFalse(result.notes.contains("let me know", ignoreCase = true))
        assertFalse(result.notes.contains("uv tempered", ignoreCase = true))
    }

    @Test
    fun extractComboResult_vivoT4_extractsAll5ModelsAnd5ChassisCodesAndVariantNotes() {
        val bullets = listOf(
            "Vivo T4 / T4 5G (base India model)",
            "iQOO Z10 5G (listed on parts-compatibility aggregators)",
            "Vivo V50 / V50 5G / V50e (listed on parts-compatibility aggregators; verify curve/frame/camera-cutout differences)",
            "Vivo Y300 Pro+ / Y300 Pro Plus 5G",
            "Internal/chassis model codes cited by aggregators: V2407, V2410A, V2427, V2428, V2456A"
        )

        val result = DisplayComboParser.extractComboResultForPart(
            rawText = bullets.joinToString("\n"),
            queryModel = "Vivo T4",
            sparePart = SparePartType.DISPLAY,
            sourceUrl = "https://www.google.com/search?q=test&udm=50",
            bullets = bullets
        )

        val names = result.compatibleModels.map { it.name }
        assertEquals(
            listOf("Vivo T4 5G", "iQOO Z10 5G", "Vivo V50 5G", "Vivo V50e", "Vivo Y300 Pro+ 5G"),
            names
        )
        assertEquals(
            listOf("V2407", "V2410A", "V2427", "V2428", "V2456A"),
            result.partCodes
        )

        val v50Entry = result.compatibleModels.first { it.name == "Vivo V50 5G" }
        assertTrue(
            "Expected variantNote about curve/frame/camera-cutout, got: ${v50Entry.variantNote}",
            v50Entry.variantNote?.contains("verify curve/frame/camera-cutout differences", ignoreCase = true) == true
        )

        // Verify variantNote round-trips through Room JSON serialization
        val restored = DisplayComboEngine.entityToResult(
            DisplayComboEngine.resultToPartEntity(result),
            fromCache = true
        )
        assertEquals(
            v50Entry.variantNote,
            restored.compatibleModels.first { it.name == "Vivo V50 5G" }.variantNote
        )
    }

    @Test
    fun extractComboResult_multiBrandSeriesAndBrandInheritance_worksGenerically() {
        val redmi = DisplayComboParser.extractComboResultForPart(
            rawText = "",
            queryModel = "Redmi Note 13",
            sparePart = SparePartType.DISPLAY,
            sourceUrl = "https://www.google.com/search?q=test&udm=50",
            bullets = listOf("Redmi Note 13 / 13 Pro / 13 Pro+ (check frame differences)")
        )
        assertEquals(
            listOf("Redmi Note 13", "Redmi Note 13 Pro", "Redmi Note 13 Pro+"),
            redmi.compatibleModels.map { it.name }
        )

        val oppo = DisplayComboParser.extractComboResultForPart(
            rawText = "",
            queryModel = "OPPO A3",
            sparePart = SparePartType.DISPLAY,
            sourceUrl = "https://www.google.com/search?q=test&udm=50",
            bullets = listOf("OPPO A3x / A3 / A3s (listed on aggregators)")
        )
        assertEquals(
            listOf("OPPO A3x", "OPPO A3", "OPPO A3s"),
            oppo.compatibleModels.map { it.name }
        )

        val samsung = DisplayComboParser.extractComboResultForPart(
            rawText = "",
            queryModel = "Samsung A14",
            sparePart = SparePartType.DISPLAY,
            sourceUrl = "https://www.google.com/search?q=test&udm=50",
            bullets = listOf("Samsung Galaxy A14 / A14 5G / F14 (verify connector)")
        )
        assertEquals(
            listOf("Samsung Galaxy A14 5G", "Samsung Galaxy F14"),
            samsung.compatibleModels.map { it.name }
        )

        // Master-model brand fallback on standalone brandless bullet
        val standalone = DisplayComboParser.extractComboResultForPart(
            rawText = "",
            queryModel = "Vivo T4",
            sparePart = SparePartType.DISPLAY,
            sourceUrl = "https://www.google.com/search?q=test&udm=50",
            bullets = listOf("V50e")
        )
        assertEquals(listOf("Vivo V50e"), standalone.compatibleModels.map { it.name })
    }

    @Test
    fun buildPhotoSearchCandidates_expandsPlusAndStripsParensAndNetworkTags() {
        val plusCandidates = GsmArenaRepository.buildPhotoSearchCandidates("Vivo Y300 Pro+ 5G (India)")
        assertEquals("Vivo Y300 Pro Plus 5G", plusCandidates.first())
        assertTrue(plusCandidates.contains("Vivo Y300 Pro Plus"))
        assertTrue(plusCandidates.contains("Vivo Y300 Pro+ 5G"))

        val regularCandidates = GsmArenaRepository.buildPhotoSearchCandidates("Vivo T2 Pro 5G (V2321)")
        assertEquals(listOf("Vivo T2 Pro 5G", "Vivo T2 Pro"), regularCandidates)
    }

    @Test
    fun extractComboResult_colonPrefixSeriesBullets_extractsAllVariantsPreservesCasingAndSkipsProse() {
        val structured = listOf(
            ExtractedBulletItem(
                "Vivo Y20 Series (India & Global): Y20 (V2029), Y20A, Y20i, Y20G, Y20s, Y20s [G], Y20T, Y20 (2021), Y20 (China V2034A), iQOO U5e",
                "1. Direct Drop-In Matches:"
            ),
            ExtractedBulletItem(
                "Tier Breakdown: Direct matches share identical flex and IC driver.",
                "Tier Breakdown:"
            ),
            ExtractedBulletItem(
                "With-frame: cutouts vary across batches, always test before pasting.",
                "Important Fitment Rules:"
            ),
            ExtractedBulletItem(
                "Check IC driver: compare revision printed on flex ribbon.",
                "Important Fitment Rules:"
            ),
            ExtractedBulletItem(
                "OPPO A Series: A16, A16s, A16K, Realme C25s",
                "2. Universal Aftermarket:"
            )
        )

        val result = DisplayComboParser.extractComboResultForPart(
            rawText = "Full reference database: Universal Display and ComboDekho.",
            queryModel = "VIVO Y20",
            sparePart = SparePartType.DISPLAY,
            sourceUrl = "https://www.google.com/search?q=test&udm=50",
            bulletItems = structured
        )

        val names = result.compatibleModels.map { it.name }
        assertTrue("Expected Vivo Y20 (stripped standalone code), got $names", names.contains("Vivo Y20"))
        assertTrue("Expected exact casing Vivo Y20A, got $names", names.contains("Vivo Y20A"))
        assertTrue("Expected exact casing Vivo Y20i, got $names", names.contains("Vivo Y20i"))
        assertTrue("Expected exact casing Vivo Y20G, got $names", names.contains("Vivo Y20G"))
        assertTrue("Expected exact casing Vivo Y20s, got $names", names.contains("Vivo Y20s"))
        assertTrue("Expected bracket tag Vivo Y20s [G], got $names", names.contains("Vivo Y20s [G]"))
        assertTrue("Expected exact casing Vivo Y20T, got $names", names.contains("Vivo Y20T"))
        assertTrue("Expected year tag Vivo Y20 (2021), got $names", names.contains("Vivo Y20 (2021)"))
        assertTrue("Expected region+code tag Vivo Y20 (China V2034A), got $names", names.contains("Vivo Y20 (China V2034A)"))
        assertTrue("Expected explicit brand iQOO U5e, got $names", names.contains("iQOO U5e"))
        assertTrue("Expected OPPO A16s, got $names", names.contains("OPPO A16s"))
        assertTrue("Expected OPPO A16K, got $names", names.contains("OPPO A16K"))
        assertTrue("Expected Realme C25s, got $names", names.contains("Realme C25s"))

        assertEquals("Direct", result.compatibleModels.first { it.name == "Vivo Y20" }.tierTag)
        assertEquals("Universal", result.compatibleModels.first { it.name == "OPPO A16s" }.tierTag)
        assertFalse("Tier Breakdown must not leak into Fitment Notes", result.notes.contains("Tier Breakdown", ignoreCase = true))
        assertFalse("Important Fitment prose must not leak into Fitment Notes", result.notes.contains("With-frame", ignoreCase = true))
    }

    @Test
    fun sweepPlan_codePivot_consensusMerge_andRoomRoundTrip_workEndToEnd() {
        val deepPlan = DisplayComboEngine.buildSweepPlan("Vivo Y20", SparePartType.DISPLAY, SweepMode.DEEP)
        assertEquals(5, deepPlan.size)
        assertEquals("Direct", deepPlan[0].defaultTierTag)
        assertEquals("Universal", deepPlan[1].defaultTierTag)
        assertEquals("Verify IC", deepPlan[3].defaultTierTag)

        val quickPlan = DisplayComboEngine.buildSweepPlan("Vivo Y20", SparePartType.BATTERY, SweepMode.QUICK)
        assertEquals(1, quickPlan.size)

        val codePlan = DisplayComboEngine.buildSweepPlan("BLP923", SparePartType.BATTERY, SweepMode.DEEP)
        assertEquals(1, codePlan.size)
        assertTrue(codePlan[0].isCodePivot)

        val pivot = DisplayComboEngine.selectTopCodePivot(
            codes = listOf("V2029", "BLP923", "BM5T"),
            alreadyPivoted = setOf("BLP923"),
            queryModel = "VIVO Y20"
        )
        assertEquals("BM5T", pivot)

        val round1 = listOf(
            CompatibleComboModel("Vivo Y20", tierTag = "Verify IC", hitCount = 1),
            CompatibleComboModel("Vivo Y20s", tierTag = "Universal", hitCount = 1)
        )
        val round2 = listOf(
            CompatibleComboModel("Vivo Y20 (V2029)", tierTag = "Direct", hitCount = 1),
            CompatibleComboModel("Vivo Y20 (V2029)", tierTag = "Direct", hitCount = 1), // duplicate inside same round must NOT double-bump
            CompatibleComboModel("Vivo Y20G", tierTag = "Universal", hitCount = 1)
        )
        val merged = DisplayComboEngine.mergeCompatibleModelLists(round1, round2, incrementHitForSameRound = true)
        assertEquals("Vivo Y20 (V2029)", merged[0].name)
        assertEquals("Direct", merged[0].tierTag)
        assertEquals(2, merged[0].hitCount)

        val result = DisplayComboResult(
            modelKey = "VIVO Y20",
            displayModel = "VIVO Y20",
            partType = ComboPartType.DISPLAY_COMBO,
            compatibleModels = merged,
            partCodes = listOf("BLP923"),
            sparePart = SparePartType.DISPLAY,
            sweepMode = SweepMode.DEEP,
            promptsCompleted = 5,
            promptsTotal = 6
        )
        val restored = DisplayComboEngine.entityToResult(
            DisplayComboEngine.resultToPartEntity(result),
            fromCache = true
        )
        assertEquals(SweepMode.DEEP, restored.sweepMode)
        assertEquals(5, restored.promptsCompleted)
        assertEquals(6, restored.promptsTotal)
        assertEquals("Direct", restored.compatibleModels[0].tierTag)
        assertEquals(2, restored.compatibleModels[0].hitCount)
    }

    @Test
    fun crossBrandParser_recognizesSiblingAndUnrelatedOemsWithPreservedSuffixes() {
        val bullets = listOf(
            "Direct OEM & Same Body: vivo Y20T, vivo Y20s, vivo Y20s [G], vivo Y20g, vivo Y30g",
            "Sibling Brand: iQOO U1x, iQOO U3x Standard, vivo Y30 Standard",
            "Unrelated Cross-Brand: Lenovo K13 Note, Moto E7 Plus, Moto G10 Power, Lenovo K12 (China), Moto G20",
            "All brands including unrelated OEMs (including Lenovo, Moto, Motorola, ZTE, Nubia, HMD, TCL)"
        )
        val result = DisplayComboParser.extractComboResultForPart(
            rawText = bullets.joinToString("\n"),
            queryModel = "vivo Y11s",
            sparePart = SparePartType.DISPLAY,
            sourceUrl = "https://www.google.com/search?q=test&udm=50",
            bullets = bullets
        )
        val byName = result.compatibleModels.associateBy { it.name }

        val expectedNames = listOf(
            "Vivo Y20T",
            "Vivo Y20s",
            "Vivo Y20s [G]",
            "Vivo Y20g",
            "Vivo Y30g",
            "iQOO U1x",
            "iQOO U3x Standard",
            "Vivo Y30 Standard",
            "Lenovo K13 Note",
            "Moto E7 Plus",
            "Moto G10 Power",
            "Lenovo K12 (China)",
            "Moto G20"
        )
        for (expected in expectedNames) {
            assertTrue("Expected $expected in ${byName.keys}", byName.containsKey(expected))
        }

        // Verify canonicalBrand & crossBrandRelation relative to master = vivo Y11s
        assertEquals(CrossBrandRelation.SAME_BRAND, byName["Vivo Y20T"]?.crossBrandRelation)
        assertEquals(CrossBrandRelation.SAME_BRAND, byName["Vivo Y20s [G]"]?.crossBrandRelation)
        assertEquals(CrossBrandRelation.SIBLING_BRAND, byName["iQOO U1x"]?.crossBrandRelation)
        assertEquals(CrossBrandRelation.SIBLING_BRAND, byName["iQOO U3x Standard"]?.crossBrandRelation)
        assertEquals(CrossBrandRelation.CROSS_BRAND, byName["Lenovo K13 Note"]?.crossBrandRelation)
        assertEquals(CrossBrandRelation.CROSS_BRAND, byName["Moto E7 Plus"]?.crossBrandRelation)
        assertEquals(CrossBrandRelation.CROSS_BRAND, byName["Moto G10 Power"]?.crossBrandRelation)
        assertEquals(CrossBrandRelation.CROSS_BRAND, byName["Lenovo K12 (China)"]?.crossBrandRelation)
        assertEquals(CrossBrandRelation.CROSS_BRAND, byName["Moto G20"]?.crossBrandRelation)

        assertEquals("motorola", byName["Moto G10 Power"]?.canonicalBrand)
        assertEquals("motorola", DisplayComboParser.canonicalBrandKey("Motorola Moto G10 Power"))
        assertEquals("lenovo", byName["Lenovo K13 Note"]?.canonicalBrand)
        assertEquals(CrossBrandRelation.SIBLING_BRAND, DisplayComboParser.resolveCrossBrandRelation("Lenovo K12", "Moto G20"))
        assertEquals(CrossBrandRelation.SIBLING_BRAND, DisplayComboParser.resolveCrossBrandRelation("Nokia G21", "HMD Pulse"))
        assertEquals(CrossBrandRelation.SIBLING_BRAND, DisplayComboParser.resolveCrossBrandRelation("ZTE Blade V40", "Nubia Neo"))

        // Slug normalization checks for GSMArena/Smartprix lookup (display name stays untouched)
        val motoCandidates = GsmArenaRepository.buildPhotoSearchCandidates("Moto G10 Power")
        assertTrue("Expected Motorola-expanded slug in $motoCandidates", motoCandidates.contains("Motorola Moto G10 Power"))
        val stdCandidates = GsmArenaRepository.buildPhotoSearchCandidates("iQOO U3x Standard [G]")
        assertTrue("Expected Standard/[G] stripped in $stdCandidates", stdCandidates.contains("iQOO U3x"))

        // Prompt upgrade check: all 10 spare parts + both covers explicitly ask for unrelated cross-brand OEMs
        for (part in SparePartType.entries) {
            val prompts = SparePartType.buildSearchPrompts("vivo Y11s", part)
            assertEquals(5, prompts.size)
            val joined = prompts.joinToString(" ")
            assertTrue("Expected Lenovo/Moto/ZTE in prompts for ${part.name}", joined.contains("Lenovo") && joined.contains("Moto") && joined.contains("ZTE"))
        }

        // Room JSON round-trip preserves canonicalBrand and crossBrandRelation
        val restored = DisplayComboEngine.entityToResult(
            DisplayComboEngine.resultToPartEntity(result),
            fromCache = true
        )
        val restoredByName = restored.compatibleModels.associateBy { it.name }
        assertEquals(CrossBrandRelation.CROSS_BRAND, restoredByName["Moto G10 Power"]?.crossBrandRelation)
        assertEquals("motorola", restoredByName["Moto G10 Power"]?.canonicalBrand)
        assertEquals(CrossBrandRelation.SIBLING_BRAND, restoredByName["iQOO U1x"]?.crossBrandRelation)
    }

    @Test
    fun parser_deduplicatesPartCodesAndRejectsTruncatedFitmentNotes() {
        val bullets = listOf(
            "Internal codes: CPH2725, cph2725, CPH2725, BLP923",
            "Without-frame (loose) folder only with different bezel",
            "Display flex connector and frame are",
            "Note: check connector before pasting",
            "Original AMOLED panel (unmatched paren",
            "Check IC revision for"
        )
        val result = DisplayComboParser.extractComboResultForPart(
            rawText = bullets.joinToString("\n"),
            queryModel = "OPPO A5 Pro",
            sparePart = SparePartType.DISPLAY,
            sourceUrl = "https://www.google.com/search?q=test&udm=50",
            bullets = bullets
        )

        assertEquals(listOf("CPH2725", "BLP923"), result.partCodes)
        assertTrue(DisplayComboParser.isGenuineTechnicianNote("Without-frame (loose) folder only with different bezel"))
        assertFalse(DisplayComboParser.isGenuineTechnicianNote("Display flex connector and frame are"))
        assertFalse(DisplayComboParser.isGenuineTechnicianNote("Note: check connector before pasting"))
        assertFalse(DisplayComboParser.isGenuineTechnicianNote("Original AMOLED panel (unmatched paren"))
        assertFalse(DisplayComboParser.isGenuineTechnicianNote("Check IC revision for"))
        assertTrue(result.notes.contains("Without-frame", ignoreCase = true))
        assertFalse(result.notes.contains("are", ignoreCase = false) && result.notes.endsWith("are"))
    }

    @Test
    fun coverFixes_rejectIpRatings_skipCoverPivotWithoutSku_preserveChinaVariant_andFilterBoilerplateNotes() {
        val ipTokens = listOf("IP65", "IP68", "IP69", "IP54", "IP67", "IP69K", "IPX8", "IP6X")
        for (ip in ipTokens) {
            assertTrue("Expected isIpRating($ip) == true", DisplayComboParser.isIpRating(ip))
            assertFalse("IP rating $ip must not look like a part code", DisplayComboParser.looksLikePartCode(ip))
            assertFalse("IP rating $ip must not be accepted as a hardware SKU", DisplayComboParser.isRealHardwareOrModelSku(ip))
        }
        assertTrue(DisplayComboParser.isRealHardwareOrModelSku("V2407"))
        assertTrue(DisplayComboParser.isRealHardwareOrModelSku("CPH2725"))
        assertTrue(DisplayComboParser.isRealHardwareOrModelSku("BLP923"))
        assertTrue(DisplayComboParser.isRealHardwareOrModelSku("EB-BA546ABY"))

        // Code pivot must NEVER pick IP ratings and must skip covers when no real SKU exists
        assertNull(
            DisplayComboEngine.selectTopCodePivot(
                codes = listOf("IP65", "IP68", "IP69"),
                alreadyPivoted = emptySet(),
                queryModel = "VIVO Y300 PRO+ 5G",
                partType = SparePartType.BACK_COVER
            )
        )
        assertNull(
            DisplayComboEngine.selectTopCodePivot(
                codes = listOf("IP68", "BT54", "UFS22"),
                alreadyPivoted = emptySet(),
                queryModel = "VIVO Y300 PRO+ 5G",
                partType = SparePartType.FLIP_COVER
            )
        )
        assertEquals(
            null,
            DisplayComboEngine.selectTopCodePivot(
                codes = listOf("IP68", "V2456A", "V2321", "CPH2725"),
                alreadyPivoted = emptySet(),
                queryModel = "VIVO Y300 PRO+ 5G",
                partType = SparePartType.BACK_COVER
            )
        )

        val bullets = listOf(
            "Internal codes: IP65, IP68, IP69, IP54, IP67, V2456A",
            "Vivo Y300 Pro+ 5G (China variant)",
            "Vivo Y300 Pro+ 5G",
            "Vivo Y300 Pro+ 5G (India)",
            "Vivo Y29 (4G / 5G)",
            "Slim fit soft TPU matte finish with waterproof IP68 drop protection",
            "Check camera island cutout alignment before installation"
        )
        val result = DisplayComboParser.extractComboResultForPart(
            rawText = bullets.joinToString("\n"),
            queryModel = "Vivo Y300 Pro 5G",
            sparePart = SparePartType.BACK_COVER,
            sourceUrl = "https://www.google.com/search?q=test&udm=50",
            bullets = bullets
        )
        assertEquals(listOf("V2456A"), result.partCodes)

        val names = result.compatibleModels.map { it.name }
        assertFalse("Expected 'variant' junk string dropped from $names", names.contains("Vivo Y300 Pro+ 5G (China variant)"))
        assertTrue("Expected Vivo Y300 Pro+ 5G (India) preserved verbatim, got $names", names.contains("Vivo Y300 Pro+ 5G (India)"))
        assertTrue("Expected Vivo Y29 (4G / 5G) preserved verbatim, got $names", names.contains("Vivo Y29 (4G / 5G)"))

        // Cover Fitment Notes must drop marketing/IP boilerplate and keep concrete cutout notes
        assertFalse(DisplayComboParser.isGenuineTechnicianNote("Slim fit soft TPU matte finish with waterproof IP68 drop protection", isCoverPart = true))
        assertFalse(DisplayComboParser.isGenuineTechnicianNote("Without-frame (loose) folder only with different bezel", isCoverPart = true))
        assertTrue(DisplayComboParser.isGenuineTechnicianNote("Check camera island cutout alignment before installation", isCoverPart = true))
        assertFalse(result.notes.contains("soft TPU", ignoreCase = true))
        assertTrue(result.notes.contains("cutout", ignoreCase = true))

        // Extreme size outlier detection (e.g. 4.50" / 133 mm vs 6.77" / 163 mm)
        val master = DeviceSpecEntity(
            modelKey = "VIVO MASTER",
            model = "Vivo Master",
            brand = "Vivo",
            displayInches = 6.77,
            heightMm = 163.0,
            widthMm = 76.0,
            thicknessMm = 7.9f,
            lastUpdated = 0L
        )
        val tinyOutlier = DeviceSpecEntity(
            modelKey = "TINY PHONE",
            model = "Tiny Phone",
            brand = "Other",
            displayInches = 4.50,
            heightMm = 133.0,
            widthMm = 65.0,
            thicknessMm = 9.0f,
            lastUpdated = 0L
        )
        val closeMatch = DeviceSpecEntity(
            modelKey = "CLOSE TWIN",
            model = "Close Twin",
            brand = "Other",
            displayInches = 6.77,
            heightMm = 163.4,
            widthMm = 76.2,
            thicknessMm = 8.0f,
            lastUpdated = 0L
        )
        assertTrue(isExtremeCoverSizeOutlier(SparePartType.BACK_COVER, master, tinyOutlier))
        assertFalse(isExtremeCoverSizeOutlier(SparePartType.BACK_COVER, master, closeMatch))
        assertFalse(isExtremeCoverSizeOutlier(SparePartType.DISPLAY, master, tinyOutlier))
    }

    @Test
    fun batteryAndNonDisplayParts_extractFullOemCodes_keepCleanModels_andUseShortLadder() {
        val bullets = listOf(
            "Model: B-X7 / B-Z5",
            "Battery code: B-X7, B-Z5, BLP923, BLP-923, EB-BA546ABY, HQ-50, BM5T, BN57, BP4K, JK50, SB18C86452, IP68, 66W, 4600MAH, 5G, 4G, 120HZ",
            "Vivo T3 5G, iQOO Z9 5G, and Vivo Y200 5G (Battery code: B-X7)",
            "**Vivo V30e**: Uses B-X7 / B-Z5 battery (5000mAh)",
            "Vivo T3 Pro 5G — 5500mAh battery (B-Z5)",
            "Vivo Y200e 5G battery",
            "iQOO Z9s 5G (verified direct fit)",
            "Compatible with **Vivo Y58 5G**, **Y58s**, and **Vivo T3 Lite 5G**.",
            "Back cover for Vivo T3 5G",
            "Vivo V2502"
        )
        val result = DisplayComboParser.extractComboResultForPart(
            rawText = bullets.joinToString("\n"),
            queryModel = "Vivo T3x",
            sparePart = SparePartType.BATTERY,
            sourceUrl = "https://www.google.com/search?q=test&udm=50",
            bullets = bullets
        )

        val expectedCodes = listOf(
            "B-X7", "B-Z5", "BLP923", "BLP-923", "EB-BA546ABY",
            "HQ-50", "BM5T", "BN57", "BP4K", "SB18C86452", "JK50"
        )
        assertEquals(expectedCodes, result.partCodes)

        val names = result.compatibleModels.map { it.name }
        assertTrue("Expected Vivo T3 5G in $names", names.any { it.contains("Vivo T3 5G") })
        assertTrue("Expected iQOO Z9 5G in $names", names.any { it.contains("iQOO Z9 5G") })
        assertTrue("Expected Vivo Y200 5G in $names", names.any { it.contains("Vivo Y200 5G") })
        assertTrue("Expected Vivo V30e in $names", names.any { it.contains("Vivo V30e") })
        assertTrue("Expected Vivo T3 Pro 5G in $names", names.any { it.contains("Vivo T3 Pro 5G") })
        assertTrue("Expected Vivo Y200e 5G in $names", names.any { it.contains("Vivo Y200e 5G") })
        assertTrue("Expected iQOO Z9s 5G in $names", names.any { it.contains("iQOO Z9s 5G") })
        assertTrue("Expected Vivo Y58 5G in $names", names.any { it.contains("Vivo Y58 5G") })
        assertTrue("Expected Vivo Y58s in $names", names.any { it.contains("Vivo Y58s") })
        assertTrue("Expected Vivo T3 Lite 5G in $names", names.any { it.contains("Vivo T3 Lite 5G") })
        assertFalse("Accessory line must be excluded: $names", names.any { it.contains("Back cover", ignoreCase = true) })
        assertFalse("Standalone SKU must be excluded: $names", names.any { it.equals("Vivo V2502", ignoreCase = true) })

        // Dynamic pivot must prioritize OEM battery codes (B-X7, B-Z5) over chassis codes (V2407)
        val firstPivot = DisplayComboEngine.selectTopCodePivot(
            codes = listOf("V2407", "B-X7", "B-Z5"),
            alreadyPivoted = emptySet(),
            queryModel = "Vivo T3x",
            partType = SparePartType.BATTERY
        )
        assertEquals("B-X7", firstPivot)

        // All 12 types use the exact clean 7-step high-recall prompt ladder + dynamic OEM code-pivot
        for (part in SparePartType.entries) {
            val plan = DisplayComboEngine.buildMaxRecallSweepPlan("Vivo T3x", part)
            assertEquals("Expected 7 core steps for ${part.name}", 7, plan.size)
            assertEquals("VIVO T3X ${part.shortQueryTerm} MATCHING MODELS without extra message send only list", plan[0].prompt)
            assertEquals("VIVO T3X compatible ${part.shortQueryTerm} phone models list only without extra message", plan[1].prompt)
            assertEquals("VIVO T3X ${part.shortQueryTerm} same size fitting models India list", plan[2].prompt)
            assertEquals("VIVO T3X cross brand compatible ${part.shortQueryTerm} models list", plan[3].prompt)
            assertEquals("VIVO T3X ${part.shortQueryTerm} universal replacement twin models list", plan[4].prompt)
            if (part.isCover) {
                assertEquals("VIVO T3X ${part.shortQueryTerm} exact body fit compatible models list without extra message", plan[5].prompt)
                assertEquals("VIVO T3X ${part.shortQueryTerm} Flipkart Amazon Meesho fits also compatible models list", plan[6].prompt)
            } else if (part == SparePartType.DISPLAY) {
                assertEquals("VIVO T3X ${part.shortQueryTerm} OEM code compatible models list without extra message", plan[5].prompt)
                assertEquals("VIVO T3X exact same screen size panel type ${part.shortQueryTerm} compatible models list without extra message", plan[6].prompt)
            } else {
                assertEquals("VIVO T3X ${part.shortQueryTerm} OEM code compatible models list without extra message", plan[5].prompt)
                assertEquals("VIVO T3X exact ${part.shortQueryTerm} compatible models list without extra message", plan[6].prompt)
            }
            val pivot = DisplayComboEngine.buildCodePivotRoundSpec("B-X7", part, 7)
            assertEquals("B-X7 ${part.shortQueryTerm} compatible phone models list only", pivot.prompt)
            assertEquals("B-X7 ${part.shortQueryTerm} compatible phone models list only", part.buildCodeLookupPrompt("B-X7"))
        }

        // Heading mentioning "sources" as context must NOT wipe out real model lists
        val sourcedHeadingResult = DisplayComboParser.extractComboResultForPart(
            rawText = "Compatible Models from Repair Sources:\n• Vivo T3 5G\n• iQOO Z9 5G",
            queryModel = "Vivo T3x",
            sparePart = SparePartType.BATTERY,
            sourceUrl = "https://www.google.com/search?q=test&udm=50",
            bulletItems = listOf(
                ExtractedBulletItem("Vivo T3 5G", "Compatible Models from Repair Sources:"),
                ExtractedBulletItem("iQOO Z9 5G", "Compatible Models from Repair Sources:")
            )
        )
        assertEquals(2, sourcedHeadingResult.compatibleModels.size)

        // Verify CC_BOARD real answer is NOT dropped as prompt echo
        val ccResult = DisplayComboParser.extractComboResultForPart(
            rawText = "OPPO A58 5G, Realme C55, and OPPO A78 5G charging board CC board compatible",
            queryModel = "OPPO A58 4G",
            sparePart = SparePartType.CC_BOARD,
            sourceUrl = "https://www.google.com/search?q=test&udm=50"
        )
        val ccNames = ccResult.compatibleModels.map { it.name }
        assertTrue("Expected OPPO A58 5G in $ccNames", ccNames.any { it.contains("OPPO A58 5G") })
        assertTrue("Expected Realme C55 in $ccNames", ccNames.any { it.contains("Realme C55") })
        assertTrue("Expected OPPO A78 5G in $ccNames", ccNames.any { it.contains("OPPO A78 5G") })
    }

    @Test
    fun schemaNormalization_stripsCssAndScript_preservesVariants_prioritizesPivots_andMergesCumulatively() {
        val round1 = DisplayComboParser.parseAndNormalize(
            masterModel = "Vivo T3 5G",
            rawLines = listOf(
                "<style>.foo { background-color: #fff; font-size: 14px; border-radius: 8rem; -webkit-box-sizing: border-box; }</style>",
                "<script>window.foo = function() { return document.querySelector('div'); };</script>",
                "color: rgba(0, 0, 0, 0.5); padding-left: 12px; -moz-user-select: none;",
                "Battery codes: IP68, V2407, B-X7, BLP923, CPH2725, EB-BA546ABY",
                "Vivo Series: Vivo Y58 5G (India), Vivo Y58 5G (China), Vivo Y58 5G (2024), Vivo Y58 5G [G]",
                "Moto G54 5G; Lenovo K12 (China); Vivo Y300 Pro Plus 5G",
                "Back cover for Vivo T3 5G",
                "Charging cable for Moto G54 5G"
            ),
            rawSources = listOf("universaldisplay.in"),
            defaultTier = FitmentTier.DIRECT,
            isCoverPart = false
        )

        // Strict OEM battery/board pivot ranking ahead of chassis SKUs & IP ratings rejected
        assertEquals(listOf("B-X7", "BLP923"), DisplayComboParser.prioritizePivotCodes(round1.partCodes, limit = 2))
        assertFalse(round1.partCodes.any { it.equals("IP68", ignoreCase = true) })

        val displayNames = round1.models.map { it.displayModel }
        assertTrue("Missing India variant in $displayNames", displayNames.contains("Vivo Y58 5G (India)"))
        assertTrue("Missing China variant in $displayNames", displayNames.contains("Vivo Y58 5G (China)"))
        assertTrue("Missing year variant in $displayNames", displayNames.contains("Vivo Y58 5G (2024)"))
        assertTrue("Missing bracket variant in $displayNames", displayNames.contains("Vivo Y58 5G [G]"))
        assertTrue("Missing semicolon-split Moto G54 5G in $displayNames", displayNames.contains("Moto G54 5G"))
        assertTrue("Missing Lenovo K12 (China) in $displayNames", displayNames.contains("Lenovo K12 (China)"))
        assertFalse("CSS/script leaked into $displayNames", displayNames.any { it.contains("px") || it.contains("script") || it.contains("style") || it.contains("{") })
        assertFalse("Accessory leaked into $displayNames", displayNames.any { it.contains("cover", ignoreCase = true) || it.contains("cable", ignoreCase = true) })

        // Moto -> Motorola canonicalization & lookupSlug
        val motoMatch = round1.models.first { it.displayModel == "Moto G54 5G" }
        assertEquals("motorola", motoMatch.canonicalBrand)
        assertEquals("Motorola Moto G54 5G", motoMatch.lookupSlug)
        assertEquals(CrossBrandRelation.CROSS_BRAND, motoMatch.crossBrandRelation)
        assertEquals("Vivo Y300 Pro Plus 5G", DisplayComboParser.buildLookupSlug("Vivo Y300 Pro+ 5G (India)"))

        // Cumulative merge: Pro+ merges with Pro Plus, hitCount sums, empty step NEVER clobbers
        val round2 = DisplayComboParser.parseAndNormalize(
            masterModel = "Vivo T3 5G",
            rawLines = listOf("Vivo Y300 Pro+ 5G", "iQOO Z9 5G"),
            rawSources = listOf("combodekho.com"),
            defaultTier = FitmentTier.UNIVERSAL,
            isCoverPart = false
        )
        val emptyStep = DisplayComboParser.parseAndNormalize(
            masterModel = "Vivo T3 5G",
            rawLines = listOf("<style>.x{margin-top:2em;}</style>"),
            rawSources = emptyList(),
            defaultTier = FitmentTier.VERIFY,
            isCoverPart = false
        )
        val merged = DisplayComboParser.mergeNormalizedSchemas(
            DisplayComboParser.mergeNormalizedSchemas(round1, round2),
            emptyStep
        )
        val proPlus = merged.models.first { it.displayModel.contains("Y300 Pro+") }
        assertEquals(2, proPlus.hitCount)
        assertEquals(FitmentTier.DIRECT, proPlus.tier)
        assertEquals(listOf("universaldisplay.in", "combodekho.com"), proPlus.sources)
        assertEquals(proPlus.displayModel, merged.models.first().displayModel) // hitCount DESC first
        assertTrue(merged.models.any { it.displayModel == "iQOO Z9 5G" && it.crossBrandRelation == CrossBrandRelation.SIBLING_BRAND })
        assertTrue(merged.models.size >= round1.models.size + 1)
    }

    @Test
    fun oemCodePivots_prioritizeRealBatteryAndCcBoardCodesOverChassisSkus() {
        // Battery lookup: real OEM battery codes (including Transsion BL-49FX, Huawei HB*, Oppo BLPA*, Moto JK50)
        // must outrank chassis SKUs (V2407, CPH2725, SM-A546B) and CC-board codes (GH96-14215A).
        val batteryPivot = DisplayComboEngine.selectTopCodePivot(
            codes = listOf("V2407", "CPH2725", "GH96-14215A", "BL-49FX", "IP68"),
            alreadyPivoted = emptySet(),
            queryModel = "Tecno Spark",
            partType = SparePartType.BATTERY
        )
        assertEquals("BL-49FX", batteryPivot)

        val motoBatteryPivot = DisplayComboEngine.selectTopCodePivot(
            codes = listOf("SM-A546B", "FPC-1234", "JK50"),
            alreadyPivoted = emptySet(),
            queryModel = "Moto G",
            partType = SparePartType.BATTERY
        )
        assertEquals("JK50", motoBatteryPivot)

        val huaweiBatteryExtracted = DisplayComboParser.extractPartCodes(
            lines = listOf("OEM battery model: HB406689ECW and BLPA09 dual cell")
        )
        assertTrue(huaweiBatteryExtracted.contains("HB406689ECW"))
        assertTrue(huaweiBatteryExtracted.contains("BLPA09"))

        // CC Board lookup: real charging sub-board / FPC / service-pack codes must outrank chassis SKUs & battery codes.
        val ccPivot = DisplayComboEngine.selectTopCodePivot(
            codes = listOf("SM-A546B", "B-X7", "GH96-14215A", "IP67"),
            alreadyPivoted = emptySet(),
            queryModel = "Samsung A54",
            partType = SparePartType.CC_BOARD
        )
        assertEquals("GH96-14215A", ccPivot)

        val ccExtracted = DisplayComboParser.extractPartCodes(
            lines = listOf("Charging board uses FPC-A5401 or SUB-V240 sub-board")
        )
        assertTrue(ccExtracted.contains("FPC-A5401"))
        assertTrue(ccExtracted.contains("SUB-V240"))
    }

    @Test
    fun cleanModelNames_dropDescriptiveJunkAndStandaloneCodes_keepTrailingIndiaRegion() {
        val bullets = listOf(
            "Vivo Y58 5G (India)",
            "India Vivo T2x",
            "Vivo T2x code",
            "Vivo T2x variant",
            "Vivo T2x listing",
            "Vivo T2x listings",
            "Vivo T2x family",
            "Vivo T2x sibling",
            "Vivo T2x series",
            "Vivo T2x page",
            "Vivo T2x specification",
            "Vivo T2x specific",
            "Vivo T2x guide",
            "Vivo T2x chart",
            "Vivo T2x list",
            "Vivo T2x model",
            "Vivo T2x models",
            "B-X7",
            "V2407",
            "Vivo B-X7",
            "OPPO CPH2725"
        )
        val result = DisplayComboParser.extractComboResultForPart(
            rawText = bullets.joinToString("\n"),
            queryModel = "Vivo Y56 5G",
            sparePart = SparePartType.BATTERY,
            sourceUrl = "https://www.google.com/search?q=test&udm=50",
            bullets = bullets
        )
        val names = result.compatibleModels.map { it.name }
        assertEquals(listOf("Vivo Y58 5G (India)"), names)
        assertTrue(result.partCodes.contains("B-X7"))
        assertFalse(DisplayComboParser.isValidDeviceModelName("Vivo T2x display frame"))
        assertFalse(DisplayComboParser.isValidDeviceModelName("Vivo T2x battery"))
        assertFalse(DisplayComboParser.isValidDeviceModelName("Vivo T2x charging board"))
        assertFalse(DisplayComboParser.isValidDeviceModelName("Vivo T2x cover"))
        assertFalse(DisplayComboParser.isValidDeviceModelName("IP68"))
        assertFalse(DisplayComboParser.isValidDeviceModelName("Vivo T2x 12px"))
    }

    @Test
    fun hardwareCompatibilityGate_enforcesStrictCoverAndDisplayDeltas() {
        val master = DeviceSpecEntity(
            modelKey = "MASTER",
            model = "Master Phone",
            brand = "Vivo",
            displayInches = 6.58,
            heightMm = 164.0,
            widthMm = 76.0,
            thicknessMm = 8.0f,
            lastUpdated = 0L
        )
        val exactCover = master.copy(modelKey = "EXACT", displayInches = 6.52, heightMm = 164.8, widthMm = 76.8, thicknessMm = 8.9f)
        val badInchCover = master.copy(modelKey = "BAD_IN", displayInches = 6.49, heightMm = 164.0, widthMm = 76.0, thicknessMm = 8.0f)
        val badHeightCover = master.copy(modelKey = "BAD_H", displayInches = 6.58, heightMm = 165.5, widthMm = 76.0, thicknessMm = 8.0f)
        val badWidthCover = master.copy(modelKey = "BAD_W", displayInches = 6.58, heightMm = 164.0, widthMm = 77.5, thicknessMm = 8.0f)
        val badThickCover = master.copy(modelKey = "BAD_T", displayInches = 6.58, heightMm = 164.0, widthMm = 76.0, thicknessMm = 9.2f)

        assertTrue(DisplayComboEngine.passesHardwareCompatibilityGate(SparePartType.BACK_COVER, master, null))
        assertTrue(DisplayComboEngine.passesHardwareCompatibilityGate(SparePartType.BACK_COVER, master, exactCover))
        assertFalse(DisplayComboEngine.passesHardwareCompatibilityGate(SparePartType.BACK_COVER, master, badInchCover))
        assertFalse(DisplayComboEngine.passesHardwareCompatibilityGate(SparePartType.FLIP_COVER, master, badHeightCover))
        assertFalse(DisplayComboEngine.passesHardwareCompatibilityGate(SparePartType.BACK_COVER, master, badWidthCover))
        assertFalse(DisplayComboEngine.passesHardwareCompatibilityGate(SparePartType.BACK_COVER, master, badThickCover))

        val okDisplay = master.copy(modelKey = "OK_DISP", displayInches = 6.64)
        val badDisplay = master.copy(modelKey = "BAD_DISP", displayInches = 6.70)
        assertTrue(DisplayComboEngine.passesHardwareCompatibilityGate(SparePartType.DISPLAY, master, okDisplay))
        assertFalse(DisplayComboEngine.passesHardwareCompatibilityGate(SparePartType.DISPLAY, master, badDisplay))

        // Soft/contextual gate for the 9 remaining spare parts: preserves sibling size delta (~0.2-0.6")
        // while rejecting phone-vs-tablet or extreme off-generation outliers (>1.2" / >18mm H / >12mm W).
        val siblingDeltaPhone = master.copy(modelKey = "SIBLING", displayInches = 6.20, heightMm = 158.0, widthMm = 72.0)
        val tabletOutlier = master.copy(
            modelKey = "TAB",
            model = "Pad Air",
            displayInches = 11.0,
            heightMm = 250.0,
            widthMm = 160.0,
            deviceType = DeviceSpecEntity.DEVICE_TYPE_TABLET
        )
        val hugeOffGenOutlier = master.copy(modelKey = "OLD_MINI", displayInches = 4.50, heightMm = 132.0, widthMm = 64.0)
        val nonDisplayParts = SparePartType.sparePartEntries.filter { it != SparePartType.DISPLAY }
        assertEquals(9, nonDisplayParts.size)
        for (part in nonDisplayParts) {
            assertTrue("Expected sibling allowed for $part", DisplayComboEngine.passesHardwareCompatibilityGate(part, master, siblingDeltaPhone))
            assertFalse("Expected tablet outlier rejected for $part", DisplayComboEngine.passesHardwareCompatibilityGate(part, master, tabletOutlier))
            assertFalse("Expected extreme off-gen outlier rejected for $part", DisplayComboEngine.passesHardwareCompatibilityGate(part, master, hugeOffGenOutlier))
        }
    }

    @Test
    fun gsmArenaReleaseSelection_prefersRequestedYearOrNewestMatchingSizeAndSeparatesCacheKeys() {
        val old2015 = GsmArenaRepository.GsmSearchResultLink(
            title = "Vivo Y21",
            url = "https://www.gsmarena.com/vivo_y21-7905.php",
            thumbnailUrl = "https://fdn2.gsmarena.com/vv/bigpic/old.jpg",
            year = 2015,
            displayInches = 4.50
        )
        val newer2021 = GsmArenaRepository.GsmSearchResultLink(
            title = "Vivo Y21",
            url = "https://www.gsmarena.com/vivo_y21-11063.php",
            thumbnailUrl = "https://fdn2.gsmarena.com/vv/bigpic/new.jpg",
            year = 2021,
            displayInches = 6.51
        )
        // Explicit year matches 2021 even when 2015 is listed first
        val pickedByYear = GsmArenaRepository.pickExactVariantSearchLink(
            query = "Vivo Y21 (2021)",
            links = listOf(old2015, newer2021)
        )
        assertEquals(newer2021.url, pickedByYear?.url)

        // Without explicit year, prefers closest displayInches to master + newest release ID
        val pickedBySize = GsmArenaRepository.pickExactVariantSearchLink(
            query = "Vivo Y21",
            links = listOf(old2015, newer2021),
            masterDisplayInches = 6.52
        )
        assertEquals(newer2021.url, pickedBySize?.url)

        // Generation/region cache keys stay distinct
        val baseKey = GsmArenaRepository.buildGenerationCacheKey("Vivo Y21")
        val yearKey = GsmArenaRepository.buildGenerationCacheKey("Vivo Y21 (2021)")
        val indiaKey = GsmArenaRepository.buildGenerationCacheKey("Vivo Y21 (India)")
        val chinaKey = GsmArenaRepository.buildGenerationCacheKey("Vivo Y21 (China)")
        assertEquals(4, setOf(baseKey, yearKey, indiaKey, chinaKey).size)
    }

    @Test
    fun permanentCleanup_stripsPanelAndDuplicateSuffixes_blocksNoisyNotes_andReconcilesStep7Verification() {
        // Suffixes, duplicate (5G), and trailing model codes cleaned identically for UI + GSMArena
        assertEquals("Vivo T3 5G", DisplayComboParser.cleanModelSuffixesAndDupes("Vivo T3 5G-AMOLED"))
        assertEquals("Vivo T3 5G", DisplayComboParser.cleanModelSuffixesAndDupes("Vivo T3 5G-LCD"))
        assertEquals("Vivo T3 5G", DisplayComboParser.cleanModelSuffixesAndDupes("Vivo T3 5G (5G)"))
        assertEquals("Vivo T2 Pro 5G", DisplayComboParser.cleanModelSuffixesAndDupes("Vivo T2 Pro 5G (V2321)"))
        assertEquals("Vivo Y58 5G (India)", DisplayComboParser.cleanModelSuffixesAndDupes("Vivo Y58 5G (India)"))
        assertEquals("Vivo Y21 (2021)", DisplayComboParser.cleanModelSuffixesAndDupes("Vivo Y21 (2021)"))
        assertEquals("Motorola Moto G54 5G", DisplayComboParser.buildLookupSlug("Moto G54 5G-AMOLED (V2321)"))

        // Noisy Fitment Notes rejected cleanly
        assertFalse(DisplayComboParser.isGenuineTechnicianNote("Powered by Dimensity 7200 chipset with 120Hz display"))
        assertFalse(DisplayComboParser.isGenuineTechnicianNote("Snapdragon 695 5G specs & price ₹19,999 in India"))
        assertFalse(DisplayComboParser.isGenuineTechnicianNote("Efficiency helpers and FastCharge support built in"))
        assertFalse(DisplayComboParser.isGenuineTechnicianNote("Raised or sliding cover protects rear camera lens", isCoverPart = true))

        // Step 7 verification prompt + reconciliation & safe fallback
        val verifySpec = DisplayComboEngine.buildVerificationRoundSpec(
            masterModel = "Vivo T3 5G",
            partType = SparePartType.DISPLAY,
            rawCandidates = listOf("Vivo T3 5G-AMOLED", "iQOO Z9 5G", "V2321", "Specs & Price"),
            index = 5
        )
        assertTrue(verifySpec.isVerification)
        assertTrue(verifySpec.prompt.contains("From this list:"))
        assertTrue(verifySpec.prompt.contains("compatible display with Vivo T3 5G?"))
        assertTrue(verifySpec.prompt.contains("No codes, no specs, no AMOLED/LCD suffixes"))

        val rawAccumulated = listOf(
            CompatibleComboModel("iQOO Z9 5G", ComboConfidence.DIRECT_FIT, hitCount = 3, tierTag = "Direct", canonicalBrand = "vivo", crossBrandRelation = CrossBrandRelation.SIBLING_BRAND),
            CompatibleComboModel("Vivo V29e 5G", ComboConfidence.VERIFY_FLEX, hitCount = 1, tierTag = "Universal")
        )
        // Valid Step 7 output cleans names & keeps accumulated metadata
        val reconciled = DisplayComboEngine.reconcileVerifiedModels(
            accumulated = rawAccumulated,
            verifiedPayloadModels = listOf(
                CompatibleComboModel("iQOO Z9 5G-AMOLED"),
                CompatibleComboModel("V2321")
            ),
            masterModel = "Vivo T3 5G"
        )
        assertEquals(listOf("iQOO Z9 5G"), reconciled.map { it.name })
        assertEquals(3, reconciled.first().hitCount)
        assertEquals(CrossBrandRelation.SIBLING_BRAND, reconciled.first().crossBrandRelation)

        // Empty / timed-out Step 7 falls back cleanly to rawAccumulated
        val fallback = DisplayComboEngine.reconcileVerifiedModels(
            accumulated = rawAccumulated,
            verifiedPayloadModels = emptyList(),
            masterModel = "Vivo T3 5G"
        )
        assertEquals(rawAccumulated, fallback)
    }

    @Test
    fun formatCardSourceBadge_returnsOnlyRealEvidenceAndRejectsNoise() {
        val multiHit = CompatibleComboModel("Vivo Y200 5G", ComboConfidence.VERIFY_FLEX, hitCount = 3)
        assertEquals(
            "3× hit",
            DisplayComboEngine.formatCardSourceBadge(multiHit, null, listOf("gsmarena.com"))
        )

        val sameCode = CompatibleComboModel("Redmi Note 13", ComboConfidence.SAME_CODE, hitCount = 1)
        assertEquals(
            "OEM code",
            DisplayComboEngine.formatCardSourceBadge(sameCode, null, emptyList())
        )

        val single = CompatibleComboModel("Samsung A54 5G", ComboConfidence.DIRECT_FIT, hitCount = 1)
        assertEquals(
            "UniversalDisplay",
            DisplayComboEngine.formatCardSourceBadge(single, null, listOf("https://www.universaldisplay.in/a54"))
        )
        assertEquals(
            "Maxbhi",
            DisplayComboEngine.formatCardSourceBadge(single, null, listOf("maxbhi.com/lcd"))
        )

        val specOnly = DeviceSpecEntity(
            modelKey = "SAMSUNG A54 5G",
            model = "Samsung A54 5G",
            brand = "Samsung",
            imageUrl = "https://fdn2.gsmarena.com/vv/bigpic/samsung-a54.jpg",
            displayInches = 6.4
        )
        assertEquals(
            "GSMArena",
            DisplayComboEngine.formatCardSourceBadge(single, specOnly, emptyList())
        )
        assertNull(
            DisplayComboEngine.formatCardSourceBadge(single, null, listOf(".foo{color:red}"))
        )
    }

    @Test
    fun isCacheStale_respects24HourTtlAndInvalidTimestamps() {
        val now = 1_750_000_000_000L
        assertTrue(DisplayComboEngine.isCacheStale(0L, nowMs = now))
        assertTrue(DisplayComboEngine.isCacheStale(-10L, nowMs = now))
        assertFalse(DisplayComboEngine.isCacheStale(now - DisplayComboEngine.STALE_CACHE_TTL_MS, nowMs = now))
        assertTrue(DisplayComboEngine.isCacheStale(now - DisplayComboEngine.STALE_CACHE_TTL_MS - 1L, nowMs = now))
        assertFalse(DisplayComboEngine.isCacheStale(now - 60_000L, nowMs = now))
    }

    @Test
    fun filterAndSortModels_filtersConfidenceAndNetworkAccurately_andSortsProperly() {
        val models = listOf(
            CompatibleComboModel("Zebra Phone 5G", ComboConfidence.VERIFY_FLEX, hitCount = 4, tierTag = "Verify IC"),
            CompatibleComboModel("Alpha Phone 4G", ComboConfidence.DIRECT_FIT, hitCount = 1, tierTag = "Direct"),
            CompatibleComboModel("Beta Dual (4G / 5G)", ComboConfidence.SAME_CODE, hitCount = 2, tierTag = "Direct"),
            CompatibleComboModel("Gamma Universal", ComboConfidence.SAME_FRAME, hitCount = 1, tierTag = "Universal")
        )
        val specs = mapOf(
            DisplayComboEngine.normalizeModelKey("Gamma Universal") to DeviceSpecEntity(
                modelKey = "GAMMA UNIVERSAL",
                model = "Gamma Universal",
                brand = "Gamma",
                networkSupport = "GSM / HSPA / LTE / 5G"
            )
        )

        val counts = DisplayComboEngine.countByFilter(models, specs)
        assertEquals(4, counts[ResultFilterMode.ALL])
        assertEquals(2, counts[ResultFilterMode.DIRECT])
        assertEquals(1, counts[ResultFilterMode.VERIFY])
        assertEquals(3, counts[ResultFilterMode.NET_5G])
        assertEquals(2, counts[ResultFilterMode.NET_4G])

        assertEquals(
            listOf("Beta Dual (4G / 5G)", "Alpha Phone 4G"),
            DisplayComboEngine.filterAndSortModels(models, specs, ResultFilterMode.DIRECT, ResultSortMode.BEST).map { it.name }
        )
        assertEquals(
            listOf("Zebra Phone 5G", "Beta Dual (4G / 5G)", "Alpha Phone 4G", "Gamma Universal"),
            DisplayComboEngine.filterAndSortModels(models, specs, ResultFilterMode.ALL, ResultSortMode.HITS).map { it.name }
        )
        assertEquals(
            listOf("Alpha Phone 4G", "Beta Dual (4G / 5G)", "Gamma Universal", "Zebra Phone 5G"),
            DisplayComboEngine.filterAndSortModels(models, specs, ResultFilterMode.ALL, ResultSortMode.NAME).map { it.name }
        )
    }

    @Test
    fun formatWhatsAppCompatibilityText_formatsFilteredListWithCodesAndBrandFooter() {
        val result = DisplayComboResult(
            modelKey = "VIVO T3 5G",
            displayModel = "Vivo T3 5G",
            partType = ComboPartType.DISPLAY_COMBO,
            sparePart = SparePartType.DISPLAY,
            compatibleModels = listOf(
                CompatibleComboModel("iQOO Z9 5G", ComboConfidence.DIRECT_FIT, hitCount = 3, tierTag = "Direct"),
                CompatibleComboModel("Vivo V29e 5G", ComboConfidence.VERIFY_FLEX, hitCount = 1, tierTag = "Verify IC")
            ),
            partCodes = listOf("V2334", "IP54"),
            notes = "Check flex connector revision before pasting"
        )
        val filtered = listOf(result.compatibleModels.first())
        val text = DisplayComboEngine.formatWhatsAppCompatibilityText(
            result = result,
            visibleModels = filtered,
            activeFilter = ResultFilterMode.DIRECT
        )
        assertTrue(text.contains("*Vivo T3 5G* — Combo / Display Group"))
        assertTrue(text.contains("Codes: V2334"))
        assertFalse(text.contains("IP54"))
        assertTrue(text.contains("*Compatible Models (1) (Direct):*"))
        assertTrue(text.contains("1. iQOO Z9 5G _[Direct • 3×]_"))
        assertFalse(text.contains("Vivo V29e 5G"))
        assertTrue(text.contains("_Glass Finder • Developed by Mohammed Aakif_"))
    }

    @Test
    fun formatShareCompatibilityText_outputsCleanPlainTextWithShopNote() {
        val result = DisplayComboResult(
            modelKey = "VIVO T5",
            displayModel = "Vivo T5",
            partType = ComboPartType.DISPLAY_COMBO,
            sparePart = SparePartType.DISPLAY,
            compatibleModels = listOf(
                CompatibleComboModel("Vivo T5 Pro", ComboConfidence.DIRECT_FIT, hitCount = 2, tierTag = "Direct")
            ),
            partCodes = listOf("V2499", "IP68"),
            notes = "Match flex revision before installation"
        )
        val text = DisplayComboEngine.formatShareCompatibilityText(
            result = result,
            visibleModels = result.compatibleModels,
            shopNote = "Shelf B2 • ₹2200"
        )
        assertTrue(text.contains("Vivo T5 — Combo / Display Group"))
        assertTrue(text.contains("Codes: V2499"))
        assertFalse(text.contains("IP68"))
        assertTrue(text.contains("Shop Note: Shelf B2 • ₹2200"))
        assertTrue(text.contains("1. Vivo T5 Pro [Direct • 2×]"))
        assertFalse(text.contains("*Vivo T5*"))
        assertFalse(text.contains("_Glass Finder"))
        assertTrue(text.contains("— Glass Finder by AAKIF"))
    }

    @Test
    fun screenshot2_extractionAndAntiCollapseCrossCheck_preservesAll5Models() {
        val bullets = listOf(
            "Vivo V50 5G",
            "Vivo V50 Elite Edition",
            "Vivo V50e 5G",
            "Vivo T4R 5G",
            "iQOO Z10R 5G Amazon.in +3"
        )
        val result = DisplayComboParser.extractComboResultForPart(
            rawText = bullets.joinToString("\n"),
            queryModel = "VIVO V50",
            sparePart = SparePartType.BACK_COVER,
            sourceUrl = "https://www.google.com/search?q=test&udm=50",
            bullets = bullets
        )
        val names = result.compatibleModels.map { it.name }
        assertEquals(
            listOf(
                "Vivo V50 5G",
                "Vivo V50 Elite Edition",
                "Vivo V50e 5G",
                "Vivo T4R 5G",
                "iQOO Z10R 5G"
            ),
            names
        )

        val plan = DisplayComboEngine.buildMaxRecallSweepPlan("VIVO V50", SparePartType.BACK_COVER)
        assertEquals(7, plan.size)
        assertTrue(plan.first().prompt.contains("MATCHING MODELS without extra message send only list"))

        // If AI cross-check collapses 5 discovered models down to just 1 target model, keep all 5 (promoting confirmed first)
        val collapsed1 = DisplayComboEngine.reconcileVerifiedModels(
            accumulated = result.compatibleModels,
            verifiedPayloadModels = listOf(CompatibleComboModel("Vivo V50 5G")),
            masterModel = "VIVO V50"
        )
        assertEquals(5, collapsed1.size)
        assertEquals("Vivo V50 5G", collapsed1.first().name)
        assertEquals(2, collapsed1.first().hitCount)

        // Exact Screenshot 3 regression: conservative 2/5 reply (V50 5G + V50 Elite Edition) must NOT wipe out V50e, T4R, or Z10R
        val collapsed2 = DisplayComboEngine.reconcileVerifiedModels(
            accumulated = result.compatibleModels,
            verifiedPayloadModels = listOf(
                CompatibleComboModel("Vivo V50 5G"),
                CompatibleComboModel("Vivo V50 Elite Edition")
            ),
            masterModel = "VIVO V50"
        )
        assertEquals(
            listOf("Vivo V50 5G", "Vivo V50 Elite Edition", "Vivo V50e 5G", "Vivo T4R 5G", "iQOO Z10R 5G"),
            collapsed2.map { it.name }
        )
        assertEquals(2, collapsed2.first().hitCount)

        // Partial 3/5 reply + 1 newly rescued model keeps all 5 and appends the rescued model
        val partial3 = DisplayComboEngine.reconcileVerifiedModels(
            accumulated = result.compatibleModels,
            verifiedPayloadModels = listOf(
                CompatibleComboModel("Vivo V50 5G"),
                CompatibleComboModel("Vivo V50e 5G"),
                CompatibleComboModel("iQOO Z10R 5G"),
                CompatibleComboModel("Vivo T4 Pro 5G")
            ),
            masterModel = "VIVO V50"
        )
        assertEquals(
            listOf("Vivo V50 5G", "Vivo V50e 5G", "iQOO Z10R 5G", "Vivo T4 Pro 5G", "Vivo V50 Elite Edition", "Vivo T4R 5G"),
            partial3.map { it.name }
        )

        // Targeted 4/5 trim (when omitted item is single-hit, >= 75% retained) removes only the isolated outlier
        val targetedTrim = DisplayComboEngine.reconcileVerifiedModels(
            accumulated = result.compatibleModels,
            verifiedPayloadModels = listOf(
                CompatibleComboModel("Vivo V50 5G"),
                CompatibleComboModel("Vivo V50 Elite Edition"),
                CompatibleComboModel("Vivo V50e 5G"),
                CompatibleComboModel("iQOO Z10R 5G")
            ),
            masterModel = "VIVO V50"
        )
        assertEquals(
            listOf("Vivo V50 5G", "Vivo V50 Elite Edition", "Vivo V50e 5G", "iQOO Z10R 5G"),
            targetedTrim.map { it.name }
        )
    }

    @Test
    fun parseProbePayload_decodesHrefReadyAndSig() {
        val inner = JSONObject().apply {
            put("len", 420)
            put("hasBar", true)
            put("blocked", false)
            put("blockReason", "")
            put("noData", false)
            put("href", "https://www.google.com/search?q=vivo+v50&udm=50")
            put("ready", true)
            put("sig", "420:Vivo V50|check responses")
        }.toString()
        val parsed = DisplayComboEngine.parseProbePayload(JSONObject.quote(inner))
        assertEquals(420, parsed.len)
        assertTrue(parsed.hasBar)
        assertTrue(parsed.ready)
        assertEquals("https://www.google.com/search?q=vivo+v50&udm=50", parsed.href)
        assertEquals("420:Vivo V50|check responses", parsed.sig)
    }

    @Test
    fun screenshot4_displayAccuracyAndDoubleCrossCheck_filtersWrongPanelsAndJunk() {
        // 1. Strict DISPLAY hardware gate: Curved AMOLED must reject Flat AMOLED, Curved IPS LCD, and wrong sizes
        val v50Master = DeviceSpecEntity(
            modelKey = "VIVO V50",
            model = "Vivo V50 5G",
            brand = "vivo",
            displayInches = 6.77,
            verifiedInches = 6.77f,
            isCurved = true,
            verifiedIsCurved = true,
            displayPanel = "AMOLED",
            heightMm = 163.3,
            widthMm = 76.7,
            thicknessMm = 7.4f,
            lastUpdated = 0L
        )
        val sameCurvedAmoled = v50Master.copy(modelKey = "IQOO Z10", model = "iQOO Z10 5G")
        val flatSameSizeAmoled = v50Master.copy(modelKey = "FLAT_677", isCurved = false, verifiedIsCurved = false, displayPanel = "AMOLED")
        val curvedSameSizeLcd = v50Master.copy(modelKey = "LCD_677", displayPanel = "IPS LCD")
        val y21FlatLcd = v50Master.copy(modelKey = "VIVO Y21", model = "Vivo Y21", displayInches = 6.51, verifiedInches = 6.51f, isCurved = false, verifiedIsCurved = false, displayPanel = "IPS LCD")
        val y36FlatLcd = v50Master.copy(modelKey = "VIVO Y36", model = "Vivo Y36", displayInches = 6.64, verifiedInches = 6.64f, isCurved = false, verifiedIsCurved = false, displayPanel = "IPS LCD")

        assertTrue(DisplayComboEngine.passesHardwareCompatibilityGate(SparePartType.DISPLAY, v50Master, sameCurvedAmoled))
        assertFalse(DisplayComboEngine.passesHardwareCompatibilityGate(SparePartType.DISPLAY, v50Master, flatSameSizeAmoled))
        assertFalse(DisplayComboEngine.passesHardwareCompatibilityGate(SparePartType.DISPLAY, v50Master, curvedSameSizeLcd))
        assertFalse(DisplayComboEngine.passesHardwareCompatibilityGate(SparePartType.DISPLAY, v50Master, y21FlatLcd))
        assertFalse(DisplayComboEngine.passesHardwareCompatibilityGate(SparePartType.DISPLAY, v50Master, y36FlatLcd))
        assertEquals("6.77\" Curved AMOLED", DisplayComboEngine.formatMasterSpecHint(SparePartType.DISPLAY, v50Master))

        // 2. Camera/marketing junk rejected as model names; shopping alt-text & prompt-back prose rejected as fitment notes
        assertFalse(DisplayComboParser.isValidDeviceModelName("Vivo V50-50MP ZEISS Camera"))
        assertFalse(DisplayComboParser.isValidDeviceModelName("Xiaomi 15 Leica 50MP"))
        assertFalse(
            DisplayComboParser.isGenuineTechnicianNote(
                "vivo Y300 Pro V2410A original LCD screen with black bezels, side buttons, and antenna, shown with repair tools."
            )
        )
        assertFalse(
            DisplayComboParser.isGenuineTechnicianNote(
                "Share photos of the flex cable connectors or back-plate stamps"
            )
        )

        // 3. 2-Pass AI cross-check consensus: 2/2 -> top "2× Verified", 1/2 -> kept, 0/2 -> dropped (removes Y21/Y21s/Y36!)
        val accumulated = listOf(
            CompatibleComboModel("Vivo V50 5G", ComboConfidence.SAME_CODE, hitCount = 7, tierTag = "Same Code"),
            CompatibleComboModel("iQOO Z10 5G", ComboConfidence.DIRECT_FIT, hitCount = 6, tierTag = "Direct"),
            CompatibleComboModel("Vivo T4 5G", ComboConfidence.DIRECT_FIT, hitCount = 6, tierTag = "Direct"),
            CompatibleComboModel("Vivo V50e", ComboConfidence.DIRECT_FIT, hitCount = 6, tierTag = "Direct"),
            CompatibleComboModel("Vivo Y21", ComboConfidence.DIRECT_FIT, hitCount = 1, tierTag = "Direct"),
            CompatibleComboModel("Vivo Y21s", ComboConfidence.DIRECT_FIT, hitCount = 1, tierTag = "Direct"),
            CompatibleComboModel("Vivo Y36", ComboConfidence.DIRECT_FIT, hitCount = 1, tierTag = "Direct")
        )
        val pass1 = listOf(
            CompatibleComboModel("Vivo V50 5G"),
            CompatibleComboModel("iQOO Z10 5G"),
            CompatibleComboModel("Vivo T4 5G"),
            CompatibleComboModel("Vivo V50-50MP ZEISS Camera") // invalid junk must be dropped
        )
        val pass2 = listOf(
            CompatibleComboModel("Vivo V50 5G"),
            CompatibleComboModel("iQOO Z10 5G"),
            CompatibleComboModel("Vivo V50e"),
            CompatibleComboModel("Vivo Y300 Pro+ 5G") // rescued valid sibling
        )
        val reconciled = DisplayComboEngine.reconcileDoubleVerifiedModels(
            accumulated = accumulated,
            pass1Models = pass1,
            pass2Models = pass2,
            masterModel = "VIVO V50"
        )
        assertEquals(
            listOf("Vivo V50 5G", "iQOO Z10 5G", "Vivo T4 5G", "Vivo V50e", "Vivo Y300 Pro+ 5G"),
            reconciled.map { it.name }
        )
        assertEquals("Same Code", reconciled[0].tierTag)
        assertEquals(9, reconciled[0].hitCount)
        assertEquals("2× Verified", reconciled[1].tierTag)
        assertEquals(8, reconciled[1].hitCount)
        assertFalse(reconciled.any { it.name in setOf("Vivo Y21", "Vivo Y21s", "Vivo Y36") })

        // Verify 2-pass prompts embed real master spec hint
        val spec1 = DisplayComboEngine.buildVerificationRoundSpec(
            masterModel = "VIVO V50",
            partType = SparePartType.DISPLAY,
            rawCandidates = accumulated.map { it.name },
            index = 7,
            verificationPass = 1,
            masterSpecHint = "6.77\" Curved AMOLED"
        )
        val spec2 = DisplayComboEngine.buildVerificationRoundSpec(
            masterModel = "VIVO V50",
            partType = SparePartType.DISPLAY,
            rawCandidates = pass1.map { it.name },
            index = 8,
            verificationPass = 2,
            masterSpecHint = "6.77\" Curved AMOLED"
        )
        assertEquals("Cross-Check 1/2", spec1.label)
        assertEquals("Cross-Check 2/2", spec2.label)
        assertTrue(spec1.prompt.contains("(6.77\" Curved AMOLED)"))
        assertTrue(spec2.prompt.contains("Second independent accuracy check"))
    }

    @Test
    fun panelBadge_verified2xFilter_and_historyShopStore_workAccurately() {
        // 1. Panel badge respects verified specs & never guesses "Flat" when unverified
        val unverifiedSpec = DeviceSpecEntity(
            modelKey = "UNVERIFIED",
            model = "Test Phone",
            brand = "vivo",
            isCurved = false,
            verifiedIsCurved = null,
            displayPanel = null
        )
        assertEquals(null, DisplayComboEngine.formatPanelBadge(unverifiedSpec, SparePartType.DISPLAY))

        val curvedAmoled = unverifiedSpec.copy(
            verifiedIsCurved = true,
            isCurved = true,
            displayPanel = "AMOLED"
        )
        val flatLcd = unverifiedSpec.copy(
            verifiedIsCurved = false,
            isCurved = false,
            displayPanel = "IPS LCD"
        )
        assertEquals("Curved AMOLED", DisplayComboEngine.formatPanelBadge(curvedAmoled, SparePartType.DISPLAY))
        assertEquals("Flat LCD", DisplayComboEngine.formatPanelBadge(flatLcd, SparePartType.DISPLAY))
        assertEquals("Curved", DisplayComboEngine.formatPanelBadge(curvedAmoled, SparePartType.BACK_COVER))
        assertEquals(null, DisplayComboEngine.formatPanelBadge(curvedAmoled, SparePartType.BATTERY))

        // 2. 2× Verified filter chip counts & ranks 2× Verified items accurately
        val verifiedItem = CompatibleComboModel("iQOO Z10 5G", ComboConfidence.DIRECT_FIT, hitCount = 4, tierTag = "2× Verified")
        val regularItem = CompatibleComboModel("Vivo V50e 5G", ComboConfidence.DIRECT_FIT, hitCount = 8, tierTag = "Direct")
        val verifyItem = CompatibleComboModel("Vivo Y300 Pro", ComboConfidence.VERIFY_FLEX, hitCount = 1, tierTag = "Verify IC")
        val specsMap = mapOf(
            DisplayComboEngine.normalizeModelKey(verifiedItem.name) to curvedAmoled,
            DisplayComboEngine.normalizeModelKey(regularItem.name) to flatLcd
        )
        val models = listOf(regularItem, verifyItem, verifiedItem)
        val counts = DisplayComboEngine.countByFilter(models, specsMap)
        assertEquals(3, counts[ResultFilterMode.ALL])
        assertEquals(1, counts[ResultFilterMode.VERIFIED_2X])
        assertEquals(listOf("iQOO Z10 5G"), DisplayComboEngine.filterAndSortModels(models, specsMap, ResultFilterMode.VERIFIED_2X, ResultSortMode.BEST).map { it.name })
        // In Best sort, 2× Verified outranks plain Direct even with lower hitCount
        assertEquals(listOf("iQOO Z10 5G", "Vivo V50e 5G", "Vivo Y300 Pro"), DisplayComboEngine.filterAndSortModels(models, specsMap, ResultFilterMode.ALL, ResultSortMode.BEST).map { it.name })

        // 3. HistoryShopStore pins sort to top and clean shop notes round-trip safely
        val oldPinned = DisplayComboEntity("DISPLAY::VIVO V50", "VIVO V50", "Vivo V50", "DISPLAY", "", "[]", "", "", "", updatedAtMs = 100L)
        val newUnpinned = DisplayComboEntity("DISPLAY::OPPO A3X", "OPPO A3X", "OPPO A3X", "DISPLAY", "", "[]", "", "", "", updatedAtMs = 900L)
        val pins = HistoryShopStore.togglePin(emptySet(), oldPinned.cacheKey)
        assertEquals(listOf("Vivo V50", "OPPO A3X"), HistoryShopStore.sortPinnedFirst(listOf(newUnpinned, oldPinned), pins).map { it.displayModel })
        assertEquals(emptySet<String>(), HistoryShopStore.togglePin(pins, oldPinned.cacheKey))

        val notes1 = HistoryShopStore.withUpdatedNote(emptyMap(), oldPinned.cacheKey, "  Shelf   B3  ₹220  ")
        assertEquals("Shelf B3 ₹220", notes1[oldPinned.cacheKey])
        assertEquals(notes1, HistoryShopStore.parseNotesMap("""{"DISPLAY::VIVO V50":"Shelf B3 ₹220"}"""))
        assertEquals(emptyMap<String, String>(), HistoryShopStore.withUpdatedNote(notes1, oldPinned.cacheKey, "   "))
    }

    @Test
    fun offlinePartsEngine_resolvesAliasesReverseTwinsAndFastBar() {
        // 1. Variant-safe matching: Vivo V50 <-> Vivo V50 5G is safe, but Vivo V50 vs Vivo V50e / V50 Pro must NOT match
        assertTrue(OfflinePartsEngine.isVariantSafeModelMatch("Vivo V50", "Vivo V50 5G"))
        assertFalse(OfflinePartsEngine.isVariantSafeModelMatch("Vivo V50", "Vivo V50e"))
        assertFalse(OfflinePartsEngine.isVariantSafeModelMatch("Vivo V50", "Vivo V50 Pro"))

        // 2. Alias cache lookup hits exact or 5G variant cleanly for the requested SparePartType
        val t2ProJson = JSONArray().apply {
            put(
                JSONObject().apply {
                    put("name", "iQOO Z7 Pro 5G")
                    put("confidence", "DIRECT_FIT")
                    put("tierTag", "2× Verified")
                    put("hitCount", 6)
                }
            )
            put(
                JSONObject().apply {
                    put("name", "Vivo S17e")
                    put("confidence", "DIRECT_FIT")
                    put("tierTag", "Direct")
                    put("hitCount", 4)
                }
            )
            put(
                JSONObject().apply {
                    put("name", "Vivo Y21")
                    put("confidence", "DIRECT_FIT")
                    put("tierTag", "Direct")
                    put("hitCount", 3)
                }
            )
        }.toString()

        val savedEntities = listOf(
            DisplayComboEntity(
                cacheKey = DisplayComboEngine.buildPartCacheKey("Vivo T2 Pro", SparePartType.DISPLAY),
                modelKey = "VIVO T2 PRO",
                displayModel = "Vivo T2 Pro",
                partType = SparePartType.DISPLAY.name,
                panelSummary = "6.78\" Curved AMOLED",
                compatibleModelsJson = t2ProJson,
                notes = "Same curved AMOLED flex and frame",
                rawExcerpt = "",
                sourceUrl = "https://www.google.com/search?q=vivo+t2+pro",
                updatedAtMs = 5_000L,
                partCodesJson = """["V2285","PD2285"]"""
            )
        )

        val aliasHit = OfflinePartsEngine.findBestCachedEntity(
            candidateQueries = listOf("Vivo T2 Pro 5G"),
            targetPart = SparePartType.DISPLAY,
            savedEntities = savedEntities
        )
        assertEquals("VIVO T2 PRO", aliasHit?.modelKey)
        assertNull(
            OfflinePartsEngine.findBestCachedEntity(
                candidateQueries = listOf("Vivo T2 Pro 5G"),
                targetPart = SparePartType.BATTERY,
                savedEntities = savedEntities
            )
        )

        // 3. Reverse twin offline lookup recovers Vivo T2 Pro + Vivo S17e when searching iQOO Z7 Pro 5G,
        //    and respects hardware compatibility gate (rejects flat LCD Vivo Y21)
        val curvedAmoled = DeviceSpecEntity(
            modelKey = "IQOO Z7 PRO 5G",
            model = "iQOO Z7 Pro 5G",
            brand = "iqoo",
            displayInches = 6.78,
            verifiedInches = 6.78f,
            isCurved = true,
            verifiedIsCurved = true,
            displayPanel = "AMOLED"
        )
        val flatLcd = DeviceSpecEntity(
            modelKey = "VIVO Y21",
            model = "Vivo Y21",
            brand = "vivo",
            displayInches = 6.51,
            verifiedInches = 6.51f,
            isCurved = false,
            verifiedIsCurved = false,
            displayPanel = "IPS LCD"
        )
        val specsMap = mapOf(
            "IQOO Z7 PRO 5G" to curvedAmoled,
            "VIVO T2 PRO" to curvedAmoled.copy(modelKey = "VIVO T2 PRO", model = "Vivo T2 Pro", brand = "vivo"),
            "VIVO Y21" to flatLcd
        )

        val reverse = OfflinePartsEngine.buildReverseTwinOfflineResult(
            queryModel = "iQOO Z7 Pro 5G",
            candidateAliases = emptyList(),
            targetPart = SparePartType.DISPLAY,
            savedEntities = savedEntities,
            deviceSpecs = specsMap
        )
        assertTrue(reverse != null)
        val names = reverse!!.compatibleModels.map { it.name }
        assertTrue(names.contains("Vivo T2 Pro"))
        assertTrue(names.contains("Vivo S17e"))
        assertFalse(names.contains("iQOO Z7 Pro 5G"))
        assertFalse(names.contains("Vivo Y21"))
        assertEquals(listOf("V2285", "PD2285"), reverse.partCodes)

        // 4. Feedback bar fast-finish helper settles promptly only when bar & real text are ready
        assertFalse(OfflinePartsEngine.shouldFinishFromFeedbackBar(hasBar = false, ready = true, len = 120, lenStableTicks = 3, barStableTicks = 3))
        assertFalse(OfflinePartsEngine.shouldFinishFromFeedbackBar(hasBar = true, ready = true, len = 25, lenStableTicks = 3, barStableTicks = 3))
        assertFalse(OfflinePartsEngine.shouldFinishFromFeedbackBar(hasBar = true, ready = true, len = 120, lenStableTicks = 1, barStableTicks = 1))
        assertTrue(OfflinePartsEngine.shouldFinishFromFeedbackBar(hasBar = true, ready = true, len = 120, lenStableTicks = 2, barStableTicks = 1))
        assertTrue(OfflinePartsEngine.shouldFinishFromFeedbackBar(hasBar = true, ready = true, len = 120, lenStableTicks = 0, barStableTicks = 2))
    }

    @Test
    fun unifiedHistoryIndex_mergesGlassPartsCoversAndFiltersCleanly() {
        val displayEntity = DisplayComboEntity(
            cacheKey = DisplayComboEngine.buildPartCacheKey("Vivo V50", SparePartType.DISPLAY),
            modelKey = "VIVO V50",
            displayModel = "Vivo V50",
            partType = SparePartType.DISPLAY.name,
            panelSummary = "6.77\" Curved AMOLED",
            compatibleModelsJson = "[]",
            notes = "",
            rawExcerpt = "",
            sourceUrl = "",
            updatedAtMs = 1_000L,
            partCodesJson = """["V2427"]"""
        )
        val coverEntity = DisplayComboEntity(
            cacheKey = DisplayComboEngine.buildPartCacheKey("Oppo Reno 12", SparePartType.BACK_COVER),
            modelKey = "OPPO RENO 12",
            displayModel = "Oppo Reno 12",
            partType = SparePartType.BACK_COVER.name,
            panelSummary = "",
            compatibleModelsJson = "[]",
            notes = "",
            rawExcerpt = "",
            sourceUrl = "",
            updatedAtMs = 3_000L,
            partCodesJson = """["CPH2625"]"""
        )
        val glassRecent = RecentSearch(query = "Realme P1", timestamp = 2_000L)
        val glassPinDuplicate = RecentSearch(query = "Samsung A55", timestamp = 1_500L)
        val glassPin = PinnedGlassItem(
            id = "meibo_a55",
            source = "meibo",
            title = "6D Edge A55 Glass",
            subtitle = "Meibo",
            category = "Tempered Glass",
            imageUrl = "",
            models = listOf("Samsung A55", "Samsung A35"),
            searchQuery = "Samsung A55",
            pinnedAt = 500L
        )

        val entries = UnifiedHistoryIndex.buildEntries(
            comboEntities = listOf(displayEntity, coverEntity),
            glassRecentSearches = listOf(glassRecent, glassPinDuplicate),
            pinnedGlassItems = listOf(glassPin),
            pinnedHistoryKeys = setOf(displayEntity.cacheKey),
            shopNotes = mapOf(displayEntity.cacheKey to "Shelf R4 ₹1850")
        )

        // Pinned items (displayEntity pinned + glassPin) come before unpinned (coverEntity, glassRecent),
        // and glassPinDuplicate is deduplicated against glassPin
        assertEquals(4, entries.size)
        assertTrue(entries[0] is UnifiedHistoryEntry.PartLookup)
        assertEquals("Vivo V50", entries[0].title)
        assertTrue(entries[1] is UnifiedHistoryEntry.GlassPin)
        assertEquals("Oppo Reno 12", entries[2].title)
        assertEquals("Realme P1", entries[3].title)

        val counts = UnifiedHistoryIndex.countByCategory(entries)
        assertEquals(4, counts[UnifiedHistoryCategory.ALL])
        assertEquals(1, counts[UnifiedHistoryCategory.SPARE_PARTS])
        assertEquals(1, counts[UnifiedHistoryCategory.COVERS])
        assertEquals(2, counts[UnifiedHistoryCategory.GLASS])

        // Multi-token search matches shop note, OEM code, and glass compatible model list
        assertEquals(
            listOf("Vivo V50"),
            UnifiedHistoryIndex.filterEntries(entries, "shelf v2427", UnifiedHistoryCategory.ALL).map { it.title }
        )
        assertEquals(
            listOf("Oppo Reno 12"),
            UnifiedHistoryIndex.filterEntries(entries, "cph2625", UnifiedHistoryCategory.COVERS).map { it.title }
        )
        assertEquals(
            listOf("6D Edge A55 Glass"),
            UnifiedHistoryIndex.filterEntries(entries, "a35", UnifiedHistoryCategory.GLASS).map { it.title }
        )
    }
}
