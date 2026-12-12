package com.glassfinderpro.aakif

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GsmArenaModelCardRepositoryTest {

    @Test
    fun exactMatch_ignoresCaseSpacesAndBrandPrefix_butSeparatesVariants() {
        assertTrue(GsmArenaModelCardRepository.isExactModelMatch("V80", "vivo V80"))
        assertTrue(GsmArenaModelCardRepository.isExactModelMatch("vivo v 80", "vivo V80"))
        assertTrue(GsmArenaModelCardRepository.isExactModelMatch("Galaxy S24", "Samsung Galaxy S24"))
        assertTrue(GsmArenaModelCardRepository.isExactModelMatch("redmi note 13", "Xiaomi Redmi Note 13"))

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
        assertTrue(GsmArenaModelCardRepository.isExactModelMatch("POCO X6", "Xiaomi POCO X6"))
        assertTrue(GsmArenaModelCardRepository.isExactModelMatch("iQOO Z7", "vivo iQOO Z7"))
        assertTrue(GsmArenaModelCardRepository.isExactModelMatch("Moto G54", "Motorola Moto G54"))

        // Subbrands with distinct lineups must stay separate from parent numbered line
        assertFalse(GsmArenaModelCardRepository.isExactModelMatch("Xiaomi 13", "Xiaomi Redmi 13"))
        assertFalse(GsmArenaModelCardRepository.isExactModelMatch("Redmi 13", "Xiaomi 13"))
        assertFalse(GsmArenaModelCardRepository.isExactModelMatch("CMF Phone 2 Pro", "Nothing Phone (2)"))
    }

    @Test
    fun searchResultsSelector_extractsExactMakersAnchorHandlingBrTags() {
        val searchHtml = """
            <html><body>
              <div class="makers">
                <ul>
                  <li>
                    <a href="samsung_galaxy_s24_ultra-12771.php">
                      <img src="https://fdn2.gsmarena.com/vv/bigpic/samsung-galaxy-s24-ultra-5g-sm-s928-stylus.jpg">
                      <strong><span>Samsung<br>Galaxy S24 Ultra</span></strong>
                    </a>
                  </li>
                  <li>
                    <a href="samsung_galaxy_s24-12773.php">
                      <img src="https://fdn2.gsmarena.com/vv/bigpic/samsung-galaxy-s24-5g-sm-s921.jpg">
                      <strong><span>Samsung<br>Galaxy S24</span></strong>
                    </a>
                  </li>
                </ul>
              </div>
            </body></html>
        """.trimIndent()

        val doc = Jsoup.parse(searchHtml, "https://www.gsmarena.com/")
        val match = GsmArenaModelCardRepository.selectExactLinkFromSearchDoc("Galaxy S24", doc)
        assertNotNull(match)
        assertEquals("https://www.gsmarena.com/samsung_galaxy_s24-12773.php", match?.first)
        assertEquals("Samsung Galaxy S24", match?.second)

        val noVariantMatch = GsmArenaModelCardRepository.selectExactLinkFromSearchDoc("Galaxy S24 FE", doc)
        assertNull(noVariantMatch)
    }

    @Test
    fun devicePageSelectors_parsePhotoAndDataSpecAttributesCleanly() {
        val deviceHtml = """
            <html><body>
              <h1 class="specs-phone-name-title" data-spec="modelname">Samsung Galaxy S24</h1>
              <div class="specs-photo-main">
                <a href="samsung_galaxy_s24-pictures-12773.php">
                  <img alt="Samsung Galaxy S24" src="https://fdn2.gsmarena.com/vv/bigpic/samsung-galaxy-s24-5g-sm-s921.jpg">
                </a>
              </div>
              <table>
                <tr><td class="nfo" data-spec="year">2024, January 17</td></tr>
                <tr><td class="nfo" data-spec="status">Available. Released 2024, January 24</td></tr>
                <tr><td class="nfo" data-spec="dimensions">147 x 70.6 x 7.6 mm (5.79 x 2.78 x 0.30 in)</td></tr>
                <tr><td class="nfo" data-spec="displaytype">Dynamic LTPO AMOLED 2X, 120Hz, HDR10+</td></tr>
                <tr><td class="nfo" data-spec="displaysize">6.2 inches, 94.4 cm2 (~90.9% screen-to-body ratio)</td></tr>
                <tr><td class="nfo" data-spec="displayresolution">1080 x 2340 pixels, 19.5:9 ratio (~416 ppi density)</td></tr>
                <tr><td class="nfo" data-spec="chipset">Qualcomm SM8650-AC Snapdragon 8 Gen 3 (4 nm)</td></tr>
                <tr><td class="nfo" data-spec="internalmemory">128GB 8GB RAM, 256GB 8GB RAM</td></tr>
                <tr><td class="nfo" data-spec="batdescription1">Li-Ion 4000 mAh, non-removable</td></tr>
              </table>
            </body></html>
        """.trimIndent()

        val doc = Jsoup.parse(deviceHtml, "https://www.gsmarena.com/samsung_galaxy_s24-12773.php")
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
        assertTrue(specs.hasAnySpecs())
    }

    @Test
    fun devicePageParser_extractsDataSrcPhotoWhenSrcMissing() {
        val html = """
            <html><body>
              <h1 class="specs-phone-name-title" data-spec="modelname">Nothing CMF Phone 2 Pro</h1>
              <div class="specs-photo-main">
                <a href="nothing_cmf_phone_2_pro-pictures-13800.php">
                  <img alt="CMF Phone 2 Pro" data-src="https://fdn2.gsmarena.com/vv/bigpic/nothing-cmf-phone-2-pro.jpg">
                </a>
              </div>
              <table>
                <tr><td class="nfo" data-spec="displaysize">6.77 inches, 110.2 cm2</td></tr>
              </table>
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
    fun devicePageParser_hidesMissingFieldsInsteadOfGuessing() {
        val minimalHtml = """
            <html><body>
              <h1 class="specs-phone-name-title">vivo V80</h1>
              <table>
                <tr><td class="nfo" data-spec="displaysize">6.78 inches, 111.0 cm2</td></tr>
                <tr><td class="nfo" data-spec="dimensions">-</td></tr>
              </table>
            </body></html>
        """.trimIndent()
        val doc = Jsoup.parse(minimalHtml, "https://www.gsmarena.com/vivo_v80-99999.php")
        val parsed = GsmArenaModelCardRepository.parseDevicePageDocument(
            doc = doc,
            deviceUrl = "https://www.gsmarena.com/vivo_v80-99999.php"
        )
        assertNotNull(parsed)
        assertEquals("6.78 inches", parsed!!.specs.screenSize)
        assertNull(parsed.specs.dimensions)
        assertNull(parsed.specs.chipset)
        assertNull(parsed.specs.battery)
    }

    @Test
    fun turnstileHtmlDetection_identifiesCloudflareBlocks() {
        val turnstileHtml = "<!doctype html><html><head><title>GSMArena Turnstile check</title></head><body></body></html>"
        assertTrue(GsmArenaModelCardRepository.isBlockedOrTurnstileHtml(turnstileHtml))
        assertFalse(GsmArenaModelCardRepository.isBlockedOrTurnstileHtml("<html><title>Samsung Galaxy S24</title></html>"))
    }
}
