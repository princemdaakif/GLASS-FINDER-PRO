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
}
