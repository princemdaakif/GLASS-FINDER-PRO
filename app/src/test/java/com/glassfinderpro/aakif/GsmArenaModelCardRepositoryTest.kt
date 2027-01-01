package com.glassfinderpro.aakif

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GsmArenaModelCardRepositoryTest {

    @Test
    fun buildSearchPageUrl_usesResPhp3SSearchEndpoint() {
        assertEquals(
            "https://www.gsmarena.com/res.php3?sSearch=Vivo+T5",
            GsmArenaModelCardRepository.buildSearchPageUrl("Vivo T5")
        )
    }

    @Test
    fun exactMatch_ignoresCaseSpacesBrandPrefixAnd4g5g_butSeparatesVariants() {
        assertTrue(GsmArenaModelCardRepository.isExactModelMatch("Vivo T5", "vivo T5"))
        assertTrue(GsmArenaModelCardRepository.isExactModelMatch("Vivo T5", "vivo T5 5G"))
        assertTrue(GsmArenaModelCardRepository.isExactModelMatch("T5", "vivo T5 5G"))
        assertTrue(GsmArenaModelCardRepository.isExactModelMatch("Vivo T5 5G", "vivo T5"))
        assertTrue(GsmArenaModelCardRepository.isExactModelMatch("V80", "vivo V80"))
        assertTrue(GsmArenaModelCardRepository.isExactModelMatch("vivo v 80", "vivo V80"))
        assertTrue(GsmArenaModelCardRepository.isExactModelMatch("Galaxy S24", "Samsung Galaxy S24 5G"))
        assertTrue(GsmArenaModelCardRepository.isExactModelMatch("redmi note 13", "Xiaomi Redmi Note 13 4G"))

        assertFalse(GsmArenaModelCardRepository.isExactModelMatch("Vivo T5", "vivo T5x"))
        assertFalse(GsmArenaModelCardRepository.isExactModelMatch("Vivo T5", "vivo T5x 5G"))
        assertFalse(GsmArenaModelCardRepository.isExactModelMatch("Vivo T5x", "vivo T5 5G"))
        assertFalse(GsmArenaModelCardRepository.isExactModelMatch("V80", "vivo V80 FE"))
        assertFalse(GsmArenaModelCardRepository.isExactModelMatch("V80", "vivo V80 Lite"))
        assertFalse(GsmArenaModelCardRepository.isExactModelMatch("V80 FE", "vivo V80 Lite"))
        assertFalse(GsmArenaModelCardRepository.isExactModelMatch("Galaxy S24", "Samsung Galaxy S24 Ultra"))
        assertFalse(GsmArenaModelCardRepository.isExactModelMatch("Samsung A55", "vivo A55"))
    }

    @Test
    fun exactMatch_handlesCompoundBrandPrefixes_suchAsNothingCmfXiaomiPocoVivoIqoo() {
        assertTrue(GsmArenaModelCardRepository.isExactModelMatch("CMF Phone 2 Pro", "Nothing CMF Phone 2 Pro"))
        assertTrue(GsmArenaModelCardRepository.isExactModelMatch("Nothing CMF Phone 2 Pro", "CMF Phone 2 Pro"))
        assertTrue(GsmArenaModelCardRepository.isExactModelMatch("POCO X6", "Xiaomi POCO X6 5G"))
        assertTrue(GsmArenaModelCardRepository.isExactModelMatch("iQOO Z7", "vivo iQOO Z7 5G"))
        assertTrue(GsmArenaModelCardRepository.isExactModelMatch("Moto G54", "Motorola Moto G54"))

        assertFalse(GsmArenaModelCardRepository.isExactModelMatch("Xiaomi 13", "Xiaomi Redmi 13"))
        assertFalse(GsmArenaModelCardRepository.isExactModelMatch("Redmi 13", "Xiaomi 13"))
        assertFalse(GsmArenaModelCardRepository.isExactModelMatch("CMF Phone 2 Pro", "Nothing Phone (2)"))
    }

    @Test
    fun searchResultsSelector_readsDivMakersUlLiA_neverTakesFirstNonExactResult() {
        val searchHtml = """
            <html><body>
              <div class="makers">
                <ul>
                  <li>
                    <a href="vivo_t5x-13999.php">
                      <img src="https://fdn2.gsmarena.com/vv/bigpic/vivo-t5x.jpg">
                      <strong><span>vivo<br>T5x 5G</span></strong>
                    </a>
                  </li>
                  <li>
                    <a href="vivo_t5-13998.php">
                      <img src="https://fdn2.gsmarena.com/vv/bigpic/vivo-t5.jpg">
                      <strong><span>vivo<br>T5 5G</span></strong>
                    </a>
                  </li>
                </ul>
              </div>
            </body></html>
        """.trimIndent()

        val doc = Jsoup.parse(searchHtml, "https://www.gsmarena.com/")
        assertFalse(GsmArenaModelCardRepository.isPhoneSpecPageDocument(doc))

        val t5Match = GsmArenaModelCardRepository.selectExactLinkFromSearchDoc("Vivo T5", doc)
        assertNotNull(t5Match)
        assertEquals("https://www.gsmarena.com/vivo_t5-13998.php", t5Match?.first)
        assertEquals("vivo T5 5G", t5Match?.second)

        val t5xMatch = GsmArenaModelCardRepository.selectExactLinkFromSearchDoc("Vivo T5x", doc)
        assertNotNull(t5xMatch)
        assertEquals("https://www.gsmarena.com/vivo_t5x-13999.php", t5xMatch?.first)

        val onlyT5xHtml = """
            <html><body>
              <div class="makers">
                <ul>
                  <li>
                    <a href="vivo_t5x-13999.php">
                      <strong><span>vivo<br>T5x</span></strong>
                    </a>
                  </li>
                </ul>
              </div>
            </body></html>
        """.trimIndent()
        val onlyT5xDoc = Jsoup.parse(onlyT5xHtml, "https://www.gsmarena.com/")
        assertNull(GsmArenaModelCardRepository.selectExactLinkFromSearchDoc("Vivo T5", onlyT5xDoc))
    }

    @Test
    fun devicePageSelectors_parseH1PhotoAndEverySpecsListTable() {
        val deviceHtml = """
            <html><head><title>Samsung Galaxy S24 - Full phone specifications</title></head><body>
              <h1 class="specs-phone-name-title" data-spec="modelname">Samsung Galaxy S24</h1>
              <div class="specs-photo-main">
                <a href="samsung_galaxy_s24-pictures-12773.php">
                  <img alt="Samsung Galaxy S24" src="https://fdn2.gsmarena.com/vv/bigpic/samsung-galaxy-s24-5g-sm-s921.jpg">
                </a>
              </div>
              <div id="specs-list">
                <table>
                  <tr><th rowspan="2">Launch</th><td class="ttl">Announced</td><td class="nfo">2024, January 17</td></tr>
                  <tr><td class="ttl">Status</td><td class="nfo">Available. Released 2024, January 24</td></tr>
                </table>
                <table>
                  <tr><th rowspan="2">Body</th><td class="ttl">Dimensions</td><td class="nfo">147 x 70.6 x 7.6 mm (5.79 x 2.78 x 0.30 in)</td></tr>
                  <tr><td class="ttl">Weight</td><td class="nfo">167 g</td></tr>
                </table>
                <table>
                  <tr><th rowspan="3">Display</th><td class="ttl">Type</td><td class="nfo">Dynamic LTPO AMOLED 2X, 120Hz, HDR10+</td></tr>
                  <tr><td class="ttl">Size</td><td class="nfo">6.2 inches, 94.4 cm2 (~90.9% screen-to-body ratio)</td></tr>
                  <tr><td class="ttl">Resolution</td><td class="nfo">1080 x 2340 pixels, 19.5:9 ratio (~416 ppi density)</td></tr>
                </table>
                <table>
                  <tr><th rowspan="2">Platform</th><td class="ttl">OS</td><td class="nfo">Android 14</td></tr>
                  <tr><td class="ttl">Chipset</td><td class="nfo">Qualcomm SM8650-AC Snapdragon 8 Gen 3 (4 nm)</td></tr>
                </table>
                <table>
                  <tr><th rowspan="2">Memory</th><td class="ttl">Card slot</td><td class="nfo">No</td></tr>
                  <tr><td class="ttl">Internal</td><td class="nfo">128GB 8GB RAM, 256GB 8GB RAM</td></tr>
                </table>
                <table>
                  <tr><th rowspan="2">Battery</th><td class="ttl">Type</td><td class="nfo">Li-Ion 4000 mAh, non-removable</td></tr>
                  <tr><td class="ttl">Charging</td><td class="nfo">25W wired</td></tr>
                </table>
              </div>
            </body></html>
        """.trimIndent()

        val doc = Jsoup.parse(deviceHtml, "https://www.gsmarena.com/samsung_galaxy_s24-12773.php")
        assertTrue(GsmArenaModelCardRepository.isPhoneSpecPageDocument(doc))

        val parsed = GsmArenaModelCardRepository.parseDevicePageDocument(
            doc = doc,
            deviceUrl = "https://www.gsmarena.com/samsung_galaxy_s24-12773.php"
        )
        assertNotNull(parsed)
        assertEquals("Samsung Galaxy S24", parsed?.modelName)
        assertEquals("Samsung", parsed?.brand)
        assertEquals("Smartphone", parsed?.deviceType)
        assertEquals("https://fdn2.gsmarena.com/vv/bigpic/samsung-galaxy-s24-5g-sm-s921.jpg", parsed?.photoUrl)

        val specs = parsed!!.specs
        assertEquals("6.2 inches", specs.screenSize)
        assertEquals("147 x 70.6 x 7.6 mm", specs.dimensions)
        assertEquals("1080 x 2340 pixels, 19.5:9 ratio (~416 ppi density)", specs.resolution)
        assertEquals("Dynamic LTPO AMOLED 2X, 120Hz, HDR10+", specs.displayType)
        assertEquals("2024, January 24", specs.launchDate)
        assertEquals("Qualcomm SM8650-AC Snapdragon 8 Gen 3 (4 nm)", specs.chipset)
        assertEquals("128GB 8GB RAM, 256GB 8GB RAM", specs.memory)
        assertEquals("Li-Ion 4000 mAh, non-removable", specs.battery)
        assertEquals(6, specs.fullSpecs.size)
        assertEquals("Launch", specs.fullSpecs[0].category)
        assertEquals("Weight", specs.fullSpecs[1].rows[1].name)
        assertEquals("167 g", specs.fullSpecs[1].rows[1].value)

        // Verify JSON serialization round-trip for Room device caching
        val json = GsmArenaModelCardRepository.serializeSpecSections(specs.fullSpecs)
        val decoded = GsmArenaModelCardRepository.deserializeSpecSections(json)
        assertEquals(specs.fullSpecs, decoded)
    }

    @Test
    fun devicePageParser_extractsDataSrcPhotoWhenSrcMissing() {
        val html = """
            <html><body>
              <h1 class="specs-phone-name-title">Nothing CMF Phone 2 Pro</h1>
              <div class="specs-photo-main">
                <a href="nothing_cmf_phone_2_pro-pictures-13800.php">
                  <img alt="CMF Phone 2 Pro" data-src="https://fdn2.gsmarena.com/vv/bigpic/nothing-cmf-phone-2-pro.jpg">
                </a>
              </div>
              <div id="specs-list">
                <table>
                  <tr><th>Display</th><td class="ttl">Size</td><td class="nfo">6.77 inches, 110.2 cm2</td></tr>
                </table>
              </div>
            </body></html>
        """.trimIndent()
        val doc = Jsoup.parse(html, "https://www.gsmarena.com/nothing_cmf_phone_2_pro-13800.php")
        val parsed = GsmArenaModelCardRepository.parseDevicePageDocument(
            doc = doc,
            deviceUrl = "https://www.gsmarena.com/nothing_cmf_phone_2_pro-13800.php"
        )
        assertNotNull(parsed)
        assertEquals("https://fdn2.gsmarena.com/vv/bigpic/nothing-cmf-phone-2-pro.jpg", parsed?.photoUrl)
    }

    @Test
    fun turnstileHtmlDetection_identifiesCloudflareBlocks() {
        val turnstileHtml = "<!doctype html><html><head><title>GSMArena Turnstile check</title></head><body></body></html>"
        assertTrue(GsmArenaModelCardRepository.isBlockedOrTurnstileHtml(turnstileHtml))
        assertFalse(GsmArenaModelCardRepository.isBlockedOrTurnstileHtml("<html><title>Samsung Galaxy S24</title></html>"))
    }

    @Test
    fun liveLookup_vivoT5_diagnosticCheck() {
        val report = GsmArenaModelCardRepository.runLiveLookup("Vivo T5")
        println("=== GSMARENA LIVE LOOKUP: Vivo T5 ===")
        println("Search Request URL : ${report.searchSnapshot.requestUrl}")
        println("Search Final URL   : ${report.searchSnapshot.finalUrl}")
        println("Search HTTP Status : ${report.searchSnapshot.httpStatus}")
        println("Search Page Title  : ${report.searchSnapshot.pageTitle}")
        println("Search Body Bytes  : ${report.searchSnapshot.bodyLength}")
        println("Blocked/Verify Page: ${report.searchSnapshot.isBlockedOrVerification}")
        println("Search Error       : ${report.searchSnapshot.error}")
        println("Direct Redirect    : ${report.wasDirectRedirect}")
        println("Makers Count       : ${report.makerResults.size}")
        report.makerResults.take(15).forEachIndexed { idx, (url, name) ->
            println("  Maker[$idx]: $name -> $url")
        }
        println("Exact Matched Link : ${report.matchedLink}")
        report.deviceSnapshot?.let { ds ->
            println("Device HTTP Status : ${ds.httpStatus}")
            println("Device Final URL   : ${ds.finalUrl}")
            println("Device Page Title  : ${ds.pageTitle}")
            println("Device Blocked     : ${ds.isBlockedOrVerification}")
            println("Device Error       : ${ds.error}")
        }
        report.parsedPage?.let { p ->
            println("Parsed H1 Title    : ${p.modelName}")
            println("Parsed Photo URL   : ${p.photoUrl}")
            println("Display Size       : ${p.specs.screenSize}")
            println("Resolution         : ${p.specs.resolution}")
            println("Dimensions         : ${p.specs.dimensions}")
            println("Chipset            : ${p.specs.chipset}")
            println("Memory             : ${p.specs.memory}")
            println("Battery            : ${p.specs.battery}")
            println("Launch Date        : ${p.specs.launchDate}")
            println("Full Spec Tables   : ${p.specs.fullSpecs.size}")
        }
        // Always assert the report executed cleanly without uncaught exceptions
        assertEquals("https://www.gsmarena.com/res.php3?sSearch=Vivo+T5", report.searchSnapshot.requestUrl)
    }
}
