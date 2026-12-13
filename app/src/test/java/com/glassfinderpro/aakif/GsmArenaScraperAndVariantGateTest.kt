package com.glassfinderpro.aakif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GsmArenaScraperAndVariantGateTest {

    @Test
    fun `canonicalVariantKey and matchesExactModelVariant isolate T5 from T5X T5 PRO T5 LITE`() {
        assertEquals("VIVO T5", SmartQueryEngine.canonicalVariantKey("vivo T5 5G (India)"))
        assertEquals("T5", SmartQueryEngine.canonicalVariantKeyNoBrand("VIVO T5"))
        assertEquals("T5 PRO", SmartQueryEngine.canonicalVariantKeyNoBrand("vivo T5 Pro 5G"))

        // Exact matches (with and without brand, network suffix, and parenthetical notes)
        assertTrue(SmartQueryEngine.matchesExactModelVariant("VIVO T5", "T5"))
        assertTrue(SmartQueryEngine.matchesExactModelVariant("vivo T5 5G", "VIVO T5"))
        assertTrue(SmartQueryEngine.matchesExactModelVariant("T5 (4G/5G)", "VIVO T5"))

        // Strict variant isolation: NEVER pull sibling variants
        assertFalse(SmartQueryEngine.matchesExactModelVariant("VIVO T5X", "T5"))
        assertFalse(SmartQueryEngine.matchesExactModelVariant("T5X", "T5"))
        assertFalse(SmartQueryEngine.matchesExactModelVariant("VIVO T5 PRO", "T5"))
        assertFalse(SmartQueryEngine.matchesExactModelVariant("T5 PRO", "VIVO T5"))
        assertFalse(SmartQueryEngine.matchesExactModelVariant("VIVO T5 LITE", "T5"))
        assertFalse(SmartQueryEngine.matchesExactModelVariant("vivo T5", "VIVO T5X"))

        // Brand conflict isolation
        assertFalse(SmartQueryEngine.matchesExactModelVariant("Samsung A55", "Vivo A55"))

        // Official Known As alias support
        assertTrue(
            SmartQueryEngine.matchesExactModelVariant(
                candidate = "V2321",
                targetModel = "VIVO T5",
                knownAliases = listOf("V2321")
            )
        )
    }

    @Test
    fun `isCatalogNoiseLabel filters glass grades and mold codes`() {
        assertTrue(SmartQueryEngine.isCatalogNoiseLabel("One Minute"))
        assertTrue(SmartQueryEngine.isCatalogNoiseLabel("300C"))
        assertTrue(SmartQueryEngine.isCatalogNoiseLabel("BDL"))
        assertTrue(SmartQueryEngine.isCatalogNoiseLabel("AG Glass"))
        assertTrue(SmartQueryEngine.isCatalogNoiseLabel("HD Glass"))
        assertTrue(SmartQueryEngine.isCatalogNoiseLabel("Privacy"))
        assertTrue(SmartQueryEngine.isCatalogNoiseLabel("F-vi04"))
        assertTrue(SmartQueryEngine.isCatalogNoiseLabel("W-V15"))
        assertTrue(SmartQueryEngine.isCatalogNoiseLabel("P-OP21"))

        assertFalse(SmartQueryEngine.isCatalogNoiseLabel("VIVO T5"))
        assertFalse(SmartQueryEngine.isCatalogNoiseLabel("OPPO A6"))
    }

    @Test
    fun `GSMArena res_php3 redirect detection and 3-selector exact variant link picker`() {
        assertTrue(GsmArenaRepository.isDirectGsmDeviceUrl("https://www.gsmarena.com/vivo_t5-13456.php"))
        assertTrue(GsmArenaRepository.isDirectGsmDeviceUrl("http://www.gsmarena.com/vivo_t5_5g-13456.php"))
        assertFalse(GsmArenaRepository.isDirectGsmDeviceUrl("https://www.gsmarena.com/res.php3?sSearch=vivo+t5"))

        val searchHtml = """
            <html><body>
              <div class="makers">
                <ul>
                  <li>
                    <a href="vivo_t5_pro-13499.php">
                      <img src="http://fdn2.gsmarena.com/vv/bigpic/vivo-t5-pro.jpg" />
                      <strong><span>vivo<br>T5 Pro</span></strong>
                    </a>
                  </li>
                  <li>
                    <a href="vivo_t5x-13488.php">
                      <img src="https://fdn2.gsmarena.com/vv/bigpic/vivo-t5x.jpg" />
                      <strong><span>vivo<br>T5x</span></strong>
                    </a>
                  </li>
                  <li>
                    <a href="vivo_t5-13456.php">
                      <img src="http://fdn2.gsmarena.com/vv/bigpic/vivo-t5.jpg" />
                      <strong><span>vivo<br>T5</span></strong>
                    </a>
                  </li>
                </ul>
              </div>
              <a class="lister-item" href="vivo_y04-13600.php">
                <img src="https://fdn2.gsmarena.com/vv/bigpic/vivo-y04.jpg" />
                <span>vivo Y04</span>
              </a>
              <a class="article-link" href="oppo_a6-13700.php">
                <span>Oppo A6</span>
              </a>
            </body></html>
        """.trimIndent()

        val links = GsmArenaRepository.extractSearchResultLinks(searchHtml)
        assertEquals(5, links.size)

        // Both "T5" and "vivo T5" must select "vivo T5" (never T5 Pro or T5x), forcing https on thumbnail
        val pickedBare = GsmArenaRepository.pickExactVariantSearchLink("T5", links)
        assertNotNull(pickedBare)
        assertEquals("vivo T5", pickedBare!!.title)
        assertEquals("https://www.gsmarena.com/vivo_t5-13456.php", pickedBare.url)
        assertEquals("https://fdn2.gsmarena.com/vv/bigpic/vivo-t5.jpg", pickedBare.thumbnailUrl)

        val pickedFull = GsmArenaRepository.pickExactVariantSearchLink("vivo T5", links)
        assertNotNull(pickedFull)
        assertEquals("vivo T5", pickedFull!!.title)

        // lister-item and article-link selectors also resolve cleanly
        val pickedY04 = GsmArenaRepository.pickExactVariantSearchLink("Y04", links)
        assertNotNull(pickedY04)
        assertEquals("vivo Y04", pickedY04!!.title)

        val pickedOppoA6 = GsmArenaRepository.pickExactVariantSearchLink("OPPO A6", links)
        assertNotNull(pickedOppoA6)
        assertEquals("Oppo A6", pickedOppoA6!!.title)

        // Unmatched variant must return null (never blindly take the first result)
        assertNull(GsmArenaRepository.pickExactVariantSearchLink("vivo T5 Lite", links))
    }

    @Test
    fun `GSMArena specs-list table parser extracts dimensions inches panel curvature and knownAs without faking Flat`() {
        val curvedDeviceHtml = """
            <html><body>
              <h1 class="specs-phone-name-title">vivo T5</h1>
              <div class="specs-photo-main">
                <img src="http://fdn2.gsmarena.com/vv/bigpic/vivo-t5-official.jpg" />
              </div>
              <div id="specs-list">
                <table>
                  <tr><th rowspan="3">Body</th><td class="ttl">Dimensions</td><td class="nfo">163.7 x 76.2 x 7.9 mm (6.44 x 3.00 x 0.31 in)</td></tr>
                </table>
                <table>
                  <tr><th rowspan="3">Display</th><td class="ttl">Type</td><td class="nfo">3D curved AMOLED, 1B colors, 120Hz</td></tr>
                  <tr><td class="ttl">Size</td><td class="nfo">6.78 inches, 111.0 cm2 (~90.1% screen-to-body ratio)</td></tr>
                </table>
                <table>
                  <tr><th rowspan="2">Misc</th><td class="ttl">Models</td><td class="nfo">V2321, V2321A</td></tr>
                </table>
              </div>
            </body></html>
        """.trimIndent()

        val curvedSpec = GsmArenaRepository.parseGsmDeviceSpecHtml(
            html = curvedDeviceHtml,
            detailUrl = "https://www.gsmarena.com/vivo_t5-13456.php"
        )
        assertNotNull(curvedSpec)
        assertEquals("vivo T5", curvedSpec!!.model)
        assertEquals("Vivo", curvedSpec.brand)
        assertEquals("https://fdn2.gsmarena.com/vv/bigpic/vivo-t5-official.jpg", curvedSpec.imageUrl)
        assertEquals(6.78f, curvedSpec.verifiedInches!!, 0.001f)
        assertEquals(163.7f, curvedSpec.verifiedHeightMm!!, 0.01f)
        assertEquals(76.2f, curvedSpec.verifiedWidthMm!!, 0.01f)
        assertEquals("AMOLED", curvedSpec.displayPanel)
        assertEquals(true, curvedSpec.verifiedIsCurved)
        assertTrue(curvedSpec.knownAsList().contains("V2321"))

        val basicCurved = curvedSpec.toBasicDeviceSpec()
        assertEquals("6.78\" Curved", basicCurved.formattedDisplayPill())
        assertEquals("163.7 × 76.2 mm", basicCurved.formattedDimensionsPill())

        // When Display -> Type does NOT explicitly state "flat" or "curved", verifiedIsCurved MUST be null (NEVER fake Flat!)
        val unknownEdgeHtml = """
            <html><body>
              <h1>vivo Y04</h1>
              <div id="specs-list">
                <table>
                  <tr><th>Body</th><td class="ttl">Dimensions</td><td class="nfo">167.3 x 76.9 x 8.2 mm</td></tr>
                </table>
                <table>
                  <tr><th>Display</th><td class="ttl">Type</td><td class="nfo">IPS LCD, 90Hz</td></tr>
                  <tr><td class="ttl">Size</td><td class="nfo">6.74 inches</td></tr>
                </table>
              </div>
            </body></html>
        """.trimIndent()

        val unknownEdgeSpec = GsmArenaRepository.parseGsmDeviceSpecHtml(
            html = unknownEdgeHtml,
            detailUrl = "https://www.gsmarena.com/vivo_y04-13600.php",
            backupThumbnailUrl = "https://fdn2.gsmarena.com/vv/bigpic/vivo-y04.jpg"
        )
        assertNotNull(unknownEdgeSpec)
        assertNull(unknownEdgeSpec!!.verifiedIsCurved)
        assertEquals("IPS LCD", unknownEdgeSpec.displayPanel)
        // Falls back to search thumbnail when specs-photo-main img is missing
        assertEquals("https://fdn2.gsmarena.com/vv/bigpic/vivo-y04.jpg", unknownEdgeSpec.imageUrl)
        assertEquals("6.74\" IPS LCD", unknownEdgeSpec.toBasicDeviceSpec().formattedDisplayPill())
    }

    @Test
    fun `AiResponseRepository card-level exact variant gate isolates T5 mold and rejects T5X T5 PRO T5 LITE cards`() {
        val meiboCards = listOf(
            // Exact T5 card — MUST be accepted; its noise & Chinese prefixes cleaned; searched T5 excluded from siblings
            ProductItem(
                id = "m-t5",
                title = "F-vi04",
                goodsNo = "F-vi04",
                description = "",
                categoryId = "vivo",
                categoryTitle = "Vivo",
                imageUrl = "",
                mobiles = listOf(
                    "VIVO T5",
                    "OPPO A6",
                    "荣耀X7",
                    "One Minute",
                    "300C",
                    "BDL",
                    "AG Glass",
                    "HD Glass",
                    "Privacy",
                    "F-vi04"
                ),
                stock = 10,
                price = 0.0
            ),
            // Sibling variant cards — MUST be completely rejected
            ProductItem(
                id = "m-t5x",
                title = "W-V15",
                goodsNo = "W-V15",
                description = "",
                categoryId = "vivo",
                categoryTitle = "Vivo",
                imageUrl = "",
                mobiles = listOf("VIVO T5X", "Realme 14x", "iQOO Z9x"),
                stock = 10,
                price = 0.0
            ),
            ProductItem(
                id = "m-t5-pro",
                title = "W-V16",
                goodsNo = "W-V16",
                description = "",
                categoryId = "vivo",
                categoryTitle = "Vivo",
                imageUrl = "",
                mobiles = listOf("VIVO T5 PRO", "Vivo V40 Pro"),
                stock = 10,
                price = 0.0
            ),
            ProductItem(
                id = "m-t5-lite",
                title = "W-V17",
                goodsNo = "W-V17",
                description = "",
                categoryId = "vivo",
                categoryTitle = "Vivo",
                imageUrl = "",
                mobiles = listOf("VIVO T5 LITE", "Redmi 13C"),
                stock = 10,
                price = 0.0
            )
        )

        val neMinuteCards = listOf(
            NEMinuteItem(
                title = "NE-01",
                type = "HD",
                imageUrl = "",
                compatibleDevices = emptyList(),
                deviceGroups = listOf(
                    DeviceGroup(
                        groupName = "T5 Mold",
                        devices = listOf("vivo t5 5G", "oppo a6", "小米14", "红米Note13", "W-V15")
                    ),
                    DeviceGroup(
                        groupName = "T5x Mold",
                        devices = listOf("VIVO T5X", "Poco M6 Pro")
                    )
                )
            )
        )

        val result = AiResponseRepository.extractExactMoldSiblings(
            targetModel = "T5",
            meiboProducts = meiboCards,
            neMinuteItems = neMinuteCards
        )

        assertEquals(1, result.acceptedMeiboCardCount)
        assertEquals(1, result.acceptedNeMinuteCardCount)

        // Siblings extracted ONLY from exact T5 mold, Chinese brands translated, deduplicated case-insensitively
        assertTrue(result.siblingModels.any { it.equals("OPPO A6", ignoreCase = true) })
        assertEquals(1, result.siblingModels.count { it.equals("OPPO A6", ignoreCase = true) })
        assertTrue(result.siblingModels.any { it.contains("Honor", ignoreCase = true) && it.contains("X7", ignoreCase = true) })
        assertTrue(result.siblingModels.any { it.contains("Xiaomi", ignoreCase = true) && it.contains("14") })
        assertTrue(result.siblingModels.any { it.contains("Redmi", ignoreCase = true) && it.contains("Note", ignoreCase = true) })

        // Searched model itself excluded from sibling chips
        assertFalse(result.siblingModels.any { SmartQueryEngine.matchesExactModelVariant(it, "T5") })

        // Sibling variant models & their mold mates strictly rejected
        assertFalse(result.siblingModels.any { it.contains("T5X", ignoreCase = true) })
        assertFalse(result.siblingModels.any { it.contains("Realme 14x", ignoreCase = true) })
        assertFalse(result.siblingModels.any { it.contains("Vivo V40 Pro", ignoreCase = true) })
        assertFalse(result.siblingModels.any { it.contains("Redmi 13C", ignoreCase = true) })
        assertFalse(result.siblingModels.any { it.contains("Poco M6 Pro", ignoreCase = true) })

        // Catalog noise & mold codes strictly filtered out
        assertFalse(result.siblingModels.any { it.equals("One Minute", ignoreCase = true) })
        assertFalse(result.siblingModels.any { it.equals("300C", ignoreCase = true) })
        assertFalse(result.siblingModels.any { it.equals("BDL", ignoreCase = true) })
        assertFalse(result.siblingModels.any { it.contains("AG Glass", ignoreCase = true) })
        assertFalse(result.siblingModels.any { it.contains("F-vi04", ignoreCase = true) })
        assertFalse(result.siblingModels.any { it.contains("W-V15", ignoreCase = true) })
    }

    @Test
    fun `Smartprix search parser isolates exact Vivo T5 variant and parses display inches and Punch Hole or Water Drop Notch`() {
        val searchHtml = """
            <html><body>
              <div class="sm-product">
                <img src="https://cdn1.smartprix.com/rx-it5pro-w280-h280/vivo-t5-pro.webp" />
                <a class="name" href="/mobiles/vivo-t5-pro-5g-ppd111111">Vivo T5 Pro 5G</a>
                <ul class="sm-feat specs">
                  <li>6.78 inches, 1260 x 2800 px, 120 Hz Display with Punch Hole</li>
                </ul>
              </div>
              <div class="sm-product">
                <img src="https://cdn1.smartprix.com/rx-it5x-w280-h280/vivo-t5x.webp" />
                <a class="name" href="/mobiles/vivo-t5x-5g-ppd222222">Vivo T5x 5G</a>
                <ul class="sm-feat specs">
                  <li>6.72 inches, 1080 x 2408 px, 120 Hz Display with Water Drop Notch</li>
                </ul>
              </div>
              <div class="sm-product">
                <img src="http://cdn1.smartprix.com/rx-it5-w280-h280/vivo-t5.webp" />
                <a class="name" href="/mobiles/vivo-t5-5g-ppd333333">Vivo T5 5G</a>
                <ul class="sm-feat specs">
                  <li>6.76 inches, 1080 x 2344 px, 120 Hz Display with Punch Hole</li>
                </ul>
              </div>
            </body></html>
        """.trimIndent()

        val cards = GsmArenaRepository.extractSmartprixSearchCards(searchHtml)
        assertEquals(3, cards.size)

        // Exact variant match selects Vivo T5 (never T5 Pro or T5x)
        val pickedT5 = GsmArenaRepository.pickExactSmartprixCard("Vivo T5", cards)
        assertNotNull(pickedT5)
        assertEquals("Vivo T5 5G", pickedT5!!.title)
        assertEquals("https://www.smartprix.com/mobiles/vivo-t5-5g-ppd333333", pickedT5.url)
        assertEquals("https://cdn1.smartprix.com/rx-it5-w280-h280/vivo-t5.webp", pickedT5.thumbnailUrl)

        val summarySpec = GsmArenaRepository.parseSmartprixCardSummary(pickedT5)
        assertNotNull(summarySpec)
        assertEquals("Vivo", summarySpec!!.brand)
        assertEquals(6.76f, summarySpec.verifiedInches!!, 0.001f)
        assertEquals("punch", summarySpec.verifiedCutoutType)
        assertEquals("Punch-Hole", summarySpec.toBasicDeviceSpec().formattedCutoutLabel())
        assertNull(summarySpec.verifiedIsCurved)

        // Exact T5x selects Water Drop Notch
        val pickedT5x = GsmArenaRepository.pickExactSmartprixCard("T5x", cards)
        assertNotNull(pickedT5x)
        val t5xSummary = GsmArenaRepository.parseSmartprixCardSummary(pickedT5x!!)
        assertNotNull(t5xSummary)
        assertEquals(6.72f, t5xSummary!!.verifiedInches!!, 0.001f)
        assertEquals("waterdrop", t5xSummary.verifiedCutoutType)
        assertEquals("Waterdrop", t5xSummary.toBasicDeviceSpec().formattedCutoutLabel())

        // Unmatched variant must return null
        assertNull(GsmArenaRepository.pickExactSmartprixCard("Vivo T5 Lite", cards))
    }

    @Test
    fun `Smartprix detail page Full Specs parser extracts Height x Width mm and Curved vs unstated edge`() {
        val card = GsmArenaRepository.Companion.SmartprixProductCard(
            title = "Vivo T5",
            url = "https://www.smartprix.com/mobiles/vivo-t5-5g-ppd333333",
            thumbnailUrl = "https://cdn1.smartprix.com/rx-it5-w280-h280/vivo-t5.webp",
            summaryText = "6.76 inches, 1080 x 2344 px, 120 Hz Display with Punch Hole"
        )
        val detailHtml = """
            <html>
              <head>
                <meta property="og:image" content="https://cdn1.smartprix.com/rx-it5-w420-h420/vivo-t5.webp" />
              </head>
              <body>
                <h1>Vivo T5 Price in India, Full Specs</h1>
                <table class="sm-specs">
                  <tr><td>Dimensions</td><td>163.7 x 76.2 x 7.9 mm</td></tr>
                  <tr><td>Display Type</td><td>3D Curved AMOLED, 120 Hz</td></tr>
                  <tr><td>Screen Size</td><td>6.76 inches</td></tr>
                  <tr><td>Notch</td><td>Yes, Punch Hole</td></tr>
                </table>
              </body>
            </html>
        """.trimIndent()

        val spec = GsmArenaRepository.parseSmartprixDetailHtml(detailHtml, card)
        assertNotNull(spec)
        assertEquals("Vivo T5", spec!!.model)
        assertEquals("Vivo", spec.brand)
        assertEquals("https://cdn1.smartprix.com/rx-it5-w420-h420/vivo-t5.webp", spec.imageUrl)
        assertEquals(6.76f, spec.verifiedInches!!, 0.001f)
        assertEquals(163.7f, spec.verifiedHeightMm!!, 0.01f)
        assertEquals(76.2f, spec.verifiedWidthMm!!, 0.01f)
        assertEquals(true, spec.verifiedIsCurved)
        assertEquals("AMOLED", spec.displayPanel)
        assertEquals("punch", spec.verifiedCutoutType)

        val basic = spec.toBasicDeviceSpec()
        assertEquals("6.76\" Curved", basic.formattedDisplayPill())
        assertEquals("163.7 × 76.2 mm", basic.formattedDimensionsPill())
        assertEquals("Punch-Hole", basic.formattedCutoutLabel())

        // Separate Height/Width rows without Flat/Curved mention must NOT fake Flat
        val noCurveHtml = """
            <html><body>
              <h1>Vivo Y04 Specifications</h1>
              <table>
                <tr><td>Height</td><td>167.3 mm</td></tr>
                <tr><td>Width</td><td>76.9 mm</td></tr>
                <tr><td>Type</td><td>IPS LCD</td></tr>
                <tr><td>Size</td><td>6.74 inches</td></tr>
              </table>
            </body></html>
        """.trimIndent()
        val y04Card = card.copy(title = "Vivo Y04", summaryText = "6.74 inches")
        val y04Spec = GsmArenaRepository.parseSmartprixDetailHtml(noCurveHtml, y04Card)
        assertNotNull(y04Spec)
        assertEquals(167.3f, y04Spec!!.verifiedHeightMm!!, 0.01f)
        assertEquals(76.9f, y04Spec.verifiedWidthMm!!, 0.01f)
        assertNull(y04Spec.verifiedIsCurved)
        assertEquals("6.74\" IPS LCD", y04Spec.toBasicDeviceSpec().formattedDisplayPill())
    }

    @Test
    fun `DeviceSpecifications detail parser extracts image Height x Width mm inches and 2_5D display info`() {
        val candidate = AutocompletePhoneItem(
            modelKey = "vivot5",
            model = "Vivo T5",
            brand = "Vivo",
            imageUrl = "https://www.devicespecifications.com/images/model/abcd1234/320/main.jpg",
            gsmArenaUrl = "https://www.devicespecifications.com/en/model/abcd1234"
        )
        val detailHtml = """
            <html><body>
              <h1>Vivo T5 - Specifications</h1>
              <div id="model-image"><img src="/images/model/abcd1234/320/main.jpg" /></div>
              <table class="model-information-table">
                <tr><td>Width</td><td>76.2 mm (3 in)</td></tr>
                <tr><td>Height</td><td>163.7 mm (6.44 in)</td></tr>
                <tr><td>Display type</td><td>AMOLED, 2.5D curved glass screen</td></tr>
                <tr><td>Diagonal size</td><td>6.76 in</td></tr>
              </table>
            </body></html>
        """.trimIndent()

        val spec = GsmArenaRepository.parseDeviceSpecificationsDetailHtml(detailHtml, candidate)
        assertNotNull(spec)
        assertEquals("Vivo T5", spec!!.model)
        assertEquals("Vivo", spec.brand)
        assertEquals("https://www.devicespecifications.com/images/model/abcd1234/320/main.jpg", spec.imageUrl)
        assertEquals(163.7f, spec.verifiedHeightMm!!, 0.01f)
        assertEquals(76.2f, spec.verifiedWidthMm!!, 0.01f)
        assertEquals(6.76f, spec.verifiedInches!!, 0.001f)
        assertEquals(true, spec.verifiedIsCurved) // 2.5D / curved display matched explicitly
        assertEquals("AMOLED", spec.displayPanel)
        assertEquals("6.76\" Curved", spec.toBasicDeviceSpec().formattedDisplayPill())
        assertEquals("163.7 × 76.2 mm", spec.toBasicDeviceSpec().formattedDimensionsPill())
    }

    @Test
    fun `cross-source spec merge combines Smartprix photo with DeviceSpecifications Height x Width mm and selects host headers`() {
        val smartprixPartial = DeviceSpecEntity(
            modelKey = "vivot5",
            model = "Vivo T5",
            brand = "Vivo",
            displayInches = 6.76,
            verifiedInches = 6.76f,
            verifiedCutoutType = "punch",
            cutoutType = "punch",
            imageUrl = "https://cdn1.smartprix.com/rx-it5-w280-h280/vivo-t5.webp"
        )
        val deviceSpecsPartial = DeviceSpecEntity(
            modelKey = "vivot5",
            model = "Vivo T5",
            brand = "Vivo",
            heightMm = 163.7,
            widthMm = 76.2,
            verifiedHeightMm = 163.7f,
            verifiedWidthMm = 76.2f,
            displayPanel = "AMOLED",
            imageUrl = "https://www.devicespecifications.com/images/model/abcd1234/320/main.jpg"
        )

        val merged = GsmArenaRepository.mergeDeviceSpecs(smartprixPartial, deviceSpecsPartial)
        assertNotNull(merged)
        // Keeps primary Smartprix photo while filling missing Height x Width mm and panel from DeviceSpecifications
        assertEquals("https://cdn1.smartprix.com/rx-it5-w280-h280/vivo-t5.webp", merged!!.imageUrl)
        assertEquals(6.76f, merged.verifiedInches!!, 0.001f)
        assertEquals(163.7f, merged.verifiedHeightMm!!, 0.01f)
        assertEquals(76.2f, merged.verifiedWidthMm!!, 0.01f)
        assertEquals("AMOLED", merged.displayPanel)
        assertEquals("punch", merged.verifiedCutoutType)

        // Trusted CDN validation & host-aware Referer headers
        assertTrue(GsmArenaRepository.isTrustedDeviceImageUrl("https://cdn1.smartprix.com/rx-it5-w280-h280/vivo-t5.webp"))
        assertTrue(GsmArenaRepository.isTrustedDeviceImageUrl("https://www.devicespecifications.com/images/model/abcd1234/320/main.jpg"))
        assertTrue(GsmArenaRepository.isTrustedDeviceImageUrl("https://fdn2.gsmarena.com/vv/bigpic/vivo-t5.jpg"))
        assertFalse(GsmArenaRepository.isTrustedDeviceImageUrl("https://example.com/random.jpg"))

        assertEquals(
            "https://www.smartprix.com/",
            GsmArenaRepository.refererForImageUrl("https://cdn1.smartprix.com/rx-it5-w280-h280/vivo-t5.webp")
        )
        assertEquals(
            "https://www.devicespecifications.com/",
            GsmArenaRepository.refererForImageUrl("https://www.devicespecifications.com/images/model/abcd1234/320/main.jpg")
        )
        assertEquals(
            "https://www.gsmarena.com/",
            GsmArenaRepository.refererForImageUrl("https://fdn2.gsmarena.com/vv/bigpic/vivo-t5.jpg")
        )
    }

    @Test
    fun `Smartprix detail parser extracts extended More details fields, avoids shared Size-Type leak, and hides missing curvature`() {
        val card = GsmArenaRepository.Companion.SmartprixProductCard(
            title = "Vivo X500 Pro",
            url = "https://www.smartprix.com/mobiles/vivo-x500-pro-ppd999999",
            thumbnailUrl = "https://cdn1.smartprix.com/rx-ix500pro-w280-h280/vivo-x500-pro.webp",
            summaryText = "6.36 inches, 1216 x 2660 px, 144 Hz Display with Punch Hole",
            price = "₹1,49,999"
        )
        val detailHtml = """
            <html>
              <head>
                <meta property="og:image" content="https://cdn1.smartprix.com/rx-ix500pro-w420-h420/vivo-x500-pro.webp" />
                <script type="application/ld+json">
                  {"@type":"Product","offers":{"price":"149999","priceCurrency":"INR"}}
                </script>
              </head>
              <body>
                <h1>Vivo X500 Pro Price in India, Full Specs</h1>
                <table class="sm-specs">
                  <tr><td>Dimensions</td><td>151.8 x 71.9 x 8.1 mm</td></tr>
                  <tr><td>Weight</td><td>192 g</td></tr>
                  <tr><td>Colors</td><td>Eternal Black, Apex Orange</td></tr>
                  <tr><td>Type</td><td>LTPO AMOLED Screen</td></tr>
                  <tr><td>Size</td><td>6.36 inches, 1216 x 2660 pixels (~460 PPI)</td></tr>
                  <tr><td>Refresh Rate</td><td>144 Hz</td></tr>
                  <tr><td>Notch</td><td>Yes, Punch Hole</td></tr>
                  <tr><td>Glass Type</td><td>Scratch/drop-resistant glass</td></tr>
                  <tr><td>Chipset</td><td>Mediatek Dimensity 9600 Pro</td></tr>
                  <tr><td>RAM</td><td>12 GB</td></tr>
                  <tr><td>Storage</td><td>256 GB</td></tr>
                  <tr><td>Rear Camera</td><td>50 MP (Wide) + 64 MP (Telephoto) + 50 MP (Ultra Wide)</td></tr>
                  <tr><td>Front Camera</td><td>50 MP (Wide)</td></tr>
                  <tr><td>5G</td><td>Yes</td></tr>
                  <tr><td>4G</td><td>Yes</td></tr>
                  <tr><td>Type</td><td>Non-Removable Battery</td></tr>
                  <tr><td>Size</td><td>6510 mAh</td></tr>
                  <tr><td>Fast Charging</td><td>Yes, 90W Wired</td></tr>
                  <tr><td>Wireless Charging</td><td>Yes, 40W Wireless FlashCharge</td></tr>
                  <tr><td>Launch Date</td><td>November 26, 2026</td></tr>
                </table>
              </body>
            </html>
        """.trimIndent()

        val spec = GsmArenaRepository.parseSmartprixDetailHtml(detailHtml, card)
        assertNotNull(spec)
        val basic = spec!!.toBasicDeviceSpec()
        assertEquals("Vivo X500 Pro", basic.model)
        assertEquals("Vivo", basic.brand)
        assertEquals("6.36\" LTPO AMOLED", basic.formattedScreenSizeAndType())
        assertEquals("151.8 × 71.9 mm", basic.formattedDimensionsPill())
        assertEquals("Punch-Hole", basic.formattedCutoutLabel())
        assertNull(basic.formattedEdgeLabel()) // Must NOT guess Flat or Curved!
        assertEquals("1216 × 2660 px", basic.resolution)
        assertEquals("144 Hz", basic.refreshRate)
        assertEquals("Scratch/drop-resistant glass", basic.protectionGlass)
        assertEquals("Mediatek Dimensity 9600 Pro", basic.processor)
        assertTrue(basic.ramStorage?.contains("12 GB") == true && basic.ramStorage?.contains("256 GB") == true)
        assertEquals("50 MP (Wide) + 64 MP (Telephoto) + 50 MP (Ultra Wide)", basic.rearCamera)
        assertEquals("50 MP (Wide)", basic.frontCamera)
        assertTrue(basic.batteryCharging?.contains("6510 mAh") == true && basic.batteryCharging?.contains("90W") == true)
        assertEquals("4G, 5G", basic.networkSupport)
        assertEquals("192 g", basic.weight)
        assertEquals("Eternal Black, Apex Orange", basic.colours)
        assertEquals("November 26, 2026", basic.launchDate)
        assertEquals("₹1,49,999", basic.indiaPrice)
    }
}
