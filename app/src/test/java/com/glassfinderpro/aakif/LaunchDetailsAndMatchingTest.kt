package com.glassfinderpro.aakif

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.glassfinderpro.aakif.ui.theme.MyApplicationTheme
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi")
class LaunchDetailsAndMatchingTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun latestLaunchesParser_extractsBeebomUrls_fromAstroAndDom_andBumpsSchema() {
        assertTrue(LATEST_LAUNCHES_SCHEMA_VERSION >= 3)

        val today = LatestLaunchesRepository.parseReleaseDate("30 Dec, 2026")!!.first
        val propsJson = """
            {"initialMobiles":[1,[
              [0,{"name":[0,"Nothing Phone (4c)"],"slug":[0,"/mobile/nothing-phone-4c"],"marketStatus":[0,"Launched"],"tag":[0,""],"launchDate":[0,"2026-12-28"],"launchCountry":[0,"India"],"titleImage":[0,{"url":[0,"https://images.beebom.com/nothing-4c.png"]}]}],
              [0,{"name":[0,"Vivo Y32 5G"],"slug":[0,"vivo-y32-5g"],"marketStatus":[0,"Launched"],"tag":[0,""],"launchDate":[0,"2026-12-17"],"launchCountry":[0,"India"],"titleImage":[0,{"url":[0,"https://images.beebom.com/vivo-y32-5g.png"]}]}]
            ]]}
        """.trimIndent().replace("\"", "&quot;")
        val astroHtml = """<html><body><astro-island props="$propsJson"></astro-island></body></html>"""

        val outcome = LatestLaunchesRepository.parseLatestLaunchesFromHtml(astroHtml, today)
        assertTrue(outcome is LatestLaunchesRepository.ParseOutcome.Success)
        val phones = (outcome as LatestLaunchesRepository.ParseOutcome.Success).phones
        assertEquals(2, phones.size)

        assertEquals("Nothing Phone (4c)", phones[0].modelName)
        assertEquals("https://gadgets.beebom.com/mobile/nothing-phone-4c", phones[0].beebomUrl)
        assertEquals("https://gadgets.beebom.com/mobile/nothing-phone-4c", phones[0].toDealPhone().beebomDealUrl)

        assertEquals("Vivo Y32 5G", phones[1].modelName)
        assertEquals("https://gadgets.beebom.com/mobile/vivo-y32-5g", phones[1].beebomUrl)

        val domHtml = """
            <html><body>
              <div class="mobile-item">
                <h3><a href="/mobile/lava-bold-n4-pro">Lava Bold N4 Pro</a></h3>
                <span class="marketStatus">Market Status: Launched</span>
                <div class="imageWrap"><img src="https://images.beebom.com/lava-n4.png" /></div>
                <p>Launched on: 9 Dec, 2026</p>
              </div>
            </body></html>
        """.trimIndent()
        val domOutcome = LatestLaunchesRepository.parseLatestLaunchesFromHtml(domHtml, today)
        assertTrue(domOutcome is LatestLaunchesRepository.ParseOutcome.Success)
        val domPhones = (domOutcome as LatestLaunchesRepository.ParseOutcome.Success).phones
        assertEquals(1, domPhones.size)
        assertEquals("https://gadgets.beebom.com/mobile/lava-bold-n4-pro", domPhones[0].beebomUrl)
    }

    @Test
    fun formatProperDisplayName_preservesModelSeriesParens_andStripsRegionTags() {
        assertEquals("Nothing Phone (4c)", ExactModelMatcher.formatProperDisplayName("Nothing Phone (4c)"))
        assertEquals("Nothing Phone (3a)", ExactModelMatcher.formatProperDisplayName("Nothing Phone (3a)"))
        assertEquals("Vivo Y32 5G", ExactModelMatcher.formatProperDisplayName("Vivo Y32 5G"))
        assertEquals("Vivo V80 Lite", ExactModelMatcher.formatProperDisplayName("Vivo V80 Lite (in/pk)"))
        assertEquals("Vivo V80", ExactModelMatcher.formatProperDisplayName("Vivo V80 (India)"))
        assertEquals("Motorola G34", ExactModelMatcher.formatProperDisplayName("Motog34"))
    }

    @Test
    fun gsmArenaSelection_prefers5GMatchAndRejectsOldGeneration_andTrustsBeebomImages() {
        val searchHtml = """
            <html><body>
              <div class="makers">
                <ul>
                  <li>
                    <a href="vivo_y32-11234.php">
                      <strong><span>vivo<br>Y32</span></strong>
                    </a>
                  </li>
                  <li>
                    <a href="vivo_y32_5g-14999.php">
                      <strong><span>vivo<br>Y32 5G</span></strong>
                    </a>
                  </li>
                </ul>
              </div>
            </body></html>
        """.trimIndent()

        val doc = Jsoup.parse(searchHtml, "https://www.gsmarena.com/")
        val match = GsmArenaModelCardRepository.selectExactLinkFromSearchDoc("Vivo Y32 5G", doc)
        assertNotNull(match)
        assertEquals("https://www.gsmarena.com/vivo_y32_5g-14999.php", match?.first)
        assertEquals("vivo Y32 5G", match?.second)

        assertFalse(GsmArenaModelCardRepository.isCompatibleLaunchYear(2026, "2021, December 06", "vivo Y32"))
        assertTrue(GsmArenaModelCardRepository.isCompatibleLaunchYear(2026, "2026, December 17", "vivo Y32 5G"))
        assertTrue(GsmArenaModelCardRepository.isCompatibleLaunchYear(2026, "2025, November 20", "vivo Y32 5G"))

        assertTrue(GsmArenaRepository.isTrustedDeviceImageUrl("https://images.beebom.com/vivo-y32-5g.png"))
        assertTrue(GsmArenaRepository.isTrustedDeviceImageUrl("https://gadgets.beebom.com/wp-content/uploads/phone.webp"))
        assertFalse(GsmArenaRepository.isTrustedDeviceImageUrl("https://gadgets.beebom.com/wp-content/uploads/stores/amazon.png"))
    }

    @Test
    fun formatShareDealText_handlesLaunchPhoneCleanlyWithoutPriceOrDiscount() {
        val phone = LatestLaunchPhone(
            modelName = "Vivo Y32 5G",
            launchDateDisplay = "17 Dec, 2026",
            launchDateEpochDay = 20804L,
            imageUrl = "https://images.beebom.com/vivo-y32-5g.png",
            beebomUrl = "https://gadgets.beebom.com/mobile/vivo-y32-5g"
        )
        val shareText = DealDetailsRepository.formatShareDealText(
            deal = phone.toDealPhone(),
            details = null,
            buyTarget = null,
            launchDateLabel = phone.launchDateDisplay
        )
        assertTrue(shareText.contains("Vivo Y32 5G"))
        assertTrue(shareText.contains("Launched 17 Dec, 2026"))
        assertFalse(shareText.contains("% off"))
        assertFalse(shareText.contains("on Amazon"))
    }

    @Test
    fun dealDetailsScreen_launchMode_rendersSpecsAndAllOperationButtons() {
        val phone = LatestLaunchPhone(
            modelName = "Vivo Y32 5G",
            launchDateDisplay = "17 Dec, 2026",
            launchDateEpochDay = 20804L,
            imageUrl = "https://images.beebom.com/vivo-y32-5g.png",
            beebomUrl = "https://gadgets.beebom.com/mobile/vivo-y32-5g"
        )
        val details = BeebomDealDetails(
            dealUrl = phone.beebomUrl,
            modelName = phone.modelName,
            imageUrl = phone.imageUrl,
            priceDisplay = "",
            storeName = "",
            buyUrl = null,
            buyStoreName = "",
            sections = listOf(
                DealSpecSection(
                    category = DealSpecCategory.DISPLAY,
                    rows = listOf(DealSpecRow("Size", "6.67 inches"))
                )
            ),
            fetchedAtMs = 1_700_000_000_000L
        )

        var glassClicked: String? = null
        var partsClicked: String? = null
        var coversClicked: String? = null
        var shareClicked: String? = null

        composeRule.setContent {
            MyApplicationTheme {
                Box(modifier = Modifier.size(412.dp, 915.dp)) {
                    DealDetailsScreen(
                        deal = phone.toDealPhone(),
                        dealsFetchedAtMs = 1_700_000_000_000L,
                        details = details,
                        isLoading = false,
                        errorMessage = null,
                        isLaunchDetail = true,
                        launchDateLabel = phone.launchDateDisplay,
                        onRetryClick = {},
                        onBuyClick = {},
                        onFindTemperedGlassClick = { glassClicked = it },
                        onFindSparePartsClick = { partsClicked = it },
                        onFindCoverClick = { coversClicked = it },
                        onShareDealClick = { shareClicked = it },
                        onBackClick = {}
                    )
                }
            }
        }

        composeRule.onNodeWithText("Launch details").assertIsDisplayed()
        composeRule.onNodeWithTag("deal_details_model_name").assertIsDisplayed()
        composeRule.onNodeWithTag("deal_details_launch_date").assertIsDisplayed()
        composeRule.onNodeWithTag("deal_details_price").assertDoesNotExist()
        composeRule.onNodeWithTag("deal_details_price_as_of").assertDoesNotExist()
        composeRule.onNodeWithText("6.67 inches").assertIsDisplayed()

        composeRule.onNodeWithTag("deal_details_share_button").performClick()
        assertNotNull(shareClicked)
        assertTrue(shareClicked!!.contains("Launched 17 Dec, 2026"))

        composeRule.onNodeWithTag("deal_details_find_glass_button").performClick()
        assertEquals("Vivo Y32 5G", glassClicked)

        composeRule.onNodeWithTag("deal_details_find_parts_button").performClick()
        assertEquals("Vivo Y32 5G", partsClicked)

        composeRule.onNodeWithTag("deal_details_find_covers_button").performClick()
        assertEquals("Vivo Y32 5G", coversClicked)
    }
}
