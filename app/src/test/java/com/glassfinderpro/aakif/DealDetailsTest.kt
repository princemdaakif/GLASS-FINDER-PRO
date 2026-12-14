package com.glassfinderpro.aakif

import android.content.Context
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.glassfinderpro.aakif.ui.theme.AppThemeMode
import com.glassfinderpro.aakif.ui.theme.MyApplicationTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w480dp-h1040dp-xhdpi")
class DealDetailsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun liveFetch_threeRealDeals_extractsSpecsAndUnalteredStoreBuyUrls_andWritesReport() = runBlocking {
        val dealsRepo = BestDealsRepository(
            context = context,
            prefsName = "test_deals_for_details_${System.nanoTime()}"
        )
        val dealsResult = dealsRepo.refreshIfStale(force = true)
        assertTrue("Expected live deals to load, got $dealsResult", dealsResult is BestDealsFetchResult.Success)
        val topDeals = (dealsResult as BestDealsFetchResult.Success).snapshot.deals
        assertTrue("Expected at least 3 live deals, got ${topDeals.size}", topDeals.size >= 3)

        val threeDeals = topDeals.take(3)
        val detailsRepo = DealDetailsRepository(
            context = context,
            prefsName = "test_deal_details_live_${System.nanoTime()}"
        )

        val reportLines = StringBuilder()
        reportLines.appendLine("LIVE_3_DEALS_TEST_TIMESTAMP_MS=${System.currentTimeMillis()}")

        threeDeals.forEachIndexed { idx, deal ->
            val fetchRes = detailsRepo.getOrFetchDetails(deal, force = true)
            assertTrue(
                "Expected details fetch to succeed for ${deal.modelName}, got $fetchRes",
                fetchRes is DealDetailsFetchResult.Success
            )
            val details = (fetchRes as DealDetailsFetchResult.Success).details
            assertTrue("Specs sections should not be empty for ${deal.modelName}", details.sections.isNotEmpty())

            val allowedCategories = DealSpecCategory.entries.toSet()
            for (sec in details.sections) {
                assertTrue("Unexpected spec category: ${sec.category}", sec.category in allowedCategories)
                assertTrue("Section ${sec.title} must have non-empty rows", sec.rows.isNotEmpty())
                for (row in sec.rows) {
                    assertTrue("Blank label in ${sec.title}", row.label.isNotBlank())
                    assertTrue("Blank value in ${sec.title}/${row.label}", row.value.isNotBlank())
                    assertFalse("Guess/placeholder 'N/A' not allowed", row.value.equals("N/A", ignoreCase = true))
                    assertFalse("Guess/placeholder 'null' not allowed", row.value.equals("null", ignoreCase = true))
                }
            }

            // Confirm cached persistence returns identically on revisit
            val cached = detailsRepo.getCachedDetails(deal.beebomDealUrl)
            assertNotNull("Expected ${deal.modelName} details to be cached", cached)

            val buyTarget = DealDetailsRepository.resolveBuyTarget(deal, details)
            assertTrue("Button label must start with Buy on or Search on",
                buyTarget.buttonLabel.startsWith("Buy on ") || buyTarget.buttonLabel.startsWith("Search on ")
            )
            assertTrue("Buy URL must be https://, got ${buyTarget.url}", buyTarget.url.startsWith("https://"))
            if (buyTarget.isDirectStoreLink) {
                assertEquals(details.buyUrl, buyTarget.url)
                assertFalse(
                    "Direct store link must not point back to gadgets.beebom.com",
                    buyTarget.url.contains("gadgets.beebom.com", ignoreCase = true)
                )
            }

            reportLines.appendLine("=== DEAL ${idx + 1}: ${deal.modelName} ===")
            reportLines.appendLine("PRICE=${deal.priceDisplay} | DISCOUNT=${deal.discountPercent}% | STORE=${deal.storeName}")
            reportLines.appendLine("BEEBOM_PAGE=${deal.beebomDealUrl}")
            reportLines.appendLine("BUY_BUTTON_LABEL=${buyTarget.buttonLabel}")
            reportLines.appendLine("DIRECT_STORE_LINK=${buyTarget.isDirectStoreLink}")
            reportLines.appendLine("OPENED_URL=${buyTarget.url}")
            reportLines.appendLine("SPEC_SECTIONS=${details.sections.joinToString { "${it.title}(${it.rows.size})" }}")
            details.sections.forEach { sec ->
                reportLines.appendLine("  [${sec.title}] " + sec.rows.joinToString(" ; ") { "${it.label}: ${it.value}" })
            }
        }

        val reportFile = File("build/deal_details_live_3_test.txt")
        reportFile.parentFile?.mkdirs()
        reportFile.writeText(reportLines.toString())
    }

    @Test
    fun storeLinkResolution_preservesExactParams_usesAppWhenInstalled_andFallsBackToSearchWhenMissing() {
        val exactAmazonUrl = "https://www.amazon.in/dp/B09G9BL5CP?tag=beebom05-21&linkCode=ogi&th=1&psc=1"
        val exactFlipkartUrl = "https://www.flipkart.com/moto-g45-5g/p/itm123?pid=MOB123&affid=beebom"

        val displayIsland = """{"validSpecs":[1,[[0,{"name":[0,"Size"],"value":[0,"6.67 inches"]}],[0,{"name":[0,"Resolution"],"value":[0,"N/A"]}]]]}""".replace("\"", "&quot;")
        val perfIsland = """{"validSpecs":[1,[[0,{"name":[0,"Chipset"],"value":[0,"Snapdragon 7 Gen 3"]}]]]}""".replace("\"", "&quot;")
        val batteryIsland = """{"validSpecs":[1,[[0,{"name":[0,"Capacity"],"value":[0,"5500 mAh"]}]]]}""".replace("\"", "&quot;")

        val htmlWithAmazon = """
            <html><body>
              <a class="_gtsLink_abc" href="$exactAmazonUrl">Buy On Amazon</a>
              <astro-island props="$displayIsland"></astro-island>
              <astro-island props="$perfIsland"></astro-island>
            </body></html>
        """.trimIndent()

        val deal = BestDealPhone(
            modelName = "Test Phone Pro",
            priceDisplay = "₹24,999",
            discountPercent = 25,
            storeName = "Amazon",
            beebomDealUrl = "https://gadgets.beebom.com/mobile/test-phone-pro"
        )
        val parsed = DealDetailsRepository.parseDealDetailsFromHtml(htmlWithAmazon, deal, 1_797_150_000_000L)
        assertEquals("Buy URL must remain completely unaltered", exactAmazonUrl, parsed.buyUrl)
        // Only non-N/A rows remain
        val displayRows = parsed.sections.first { it.category == DealSpecCategory.DISPLAY }.rows
        assertEquals(1, displayRows.size)
        assertEquals("6.67 inches", displayRows[0].value)

        val directTarget = DealDetailsRepository.resolveBuyTarget(deal, parsed)
        assertEquals("Buy on Amazon", directTarget.buttonLabel)
        assertEquals(exactAmazonUrl, directTarget.url)
        assertTrue(directTarget.isDirectStoreLink)

        // When no Buy link exists on Beebom -> fallback to store search with "Search on ..."
        val htmlNoBuyLink = """
            <html><body>
              <astro-island props="$batteryIsland"></astro-island>
            </body></html>
        """.trimIndent()
        val parsedNoLink = DealDetailsRepository.parseDealDetailsFromHtml(htmlNoBuyLink, deal, 1_797_150_000_000L)
        assertNull(parsedNoLink.buyUrl)

        val fallbackAmazon = DealDetailsRepository.resolveBuyTarget(deal, parsedNoLink)
        assertEquals("Search on Amazon", fallbackAmazon.buttonLabel)
        assertEquals("https://www.amazon.in/s?k=Test%20Phone%20Pro", fallbackAmazon.url)
        assertFalse(fallbackAmazon.isDirectStoreLink)

        val flipkartDeal = deal.copy(storeName = "Flipkart")
        val fallbackFlipkart = DealDetailsRepository.resolveBuyTarget(flipkartDeal, parsedNoLink)
        assertEquals("Search on Flipkart", fallbackFlipkart.buttonLabel)
        assertEquals("https://www.flipkart.com/search?q=Test%20Phone%20Pro", fallbackFlipkart.url)

        // Without Amazon/Flipkart app installed -> resolveStoreAppIntent returns null (uses browser)
        assertNull(StoreAppOpener.resolveStoreAppIntent(context, directTarget))

        // Register Amazon & Flipkart packages in Robolectric ShadowPackageManager -> direct app intent!
        val shadowPm = Shadows.shadowOf(context.packageManager)
        val amazonComp = android.content.ComponentName("in.amazon.mShop.android.shopping", "com.amazon.mShop.HomeActivity")
        val amazonPkg = android.content.pm.PackageInfo().apply {
            packageName = "in.amazon.mShop.android.shopping"
            applicationInfo = ApplicationInfo().apply { packageName = "in.amazon.mShop.android.shopping" }
        }
        shadowPm.installPackage(amazonPkg)
        shadowPm.addActivityIfNotPresent(amazonComp)
        shadowPm.addIntentFilterForActivity(
            amazonComp,
            IntentFilter(android.content.Intent.ACTION_VIEW).apply {
                addCategory(android.content.Intent.CATEGORY_DEFAULT)
                addCategory(android.content.Intent.CATEGORY_BROWSABLE)
                addDataScheme("https")
                addDataAuthority("www.amazon.in", null)
            }
        )

        val amazonIntent = StoreAppOpener.resolveStoreAppIntent(context, directTarget)
        assertNotNull("Expected direct Amazon app Intent when installed", amazonIntent)
        assertEquals("in.amazon.mShop.android.shopping", amazonIntent?.`package`)
        assertEquals(exactAmazonUrl, amazonIntent?.dataString)

        val flipkartTarget = ResolvedBuyTarget(
            buttonLabel = "Buy on Flipkart",
            url = exactFlipkartUrl,
            storeName = "Flipkart",
            isDirectStoreLink = true
        )
        val flipkartComp = android.content.ComponentName("com.flipkart.android", "com.flipkart.android.SplashActivity")
        shadowPm.installPackage(android.content.pm.PackageInfo().apply {
            packageName = "com.flipkart.android"
            applicationInfo = ApplicationInfo().apply { packageName = "com.flipkart.android" }
        })
        shadowPm.addActivityIfNotPresent(flipkartComp)
        shadowPm.addIntentFilterForActivity(
            flipkartComp,
            IntentFilter(android.content.Intent.ACTION_VIEW).apply {
                addCategory(android.content.Intent.CATEGORY_DEFAULT)
                addCategory(android.content.Intent.CATEGORY_BROWSABLE)
                addDataScheme("https")
                addDataAuthority("www.flipkart.com", null)
            }
        )
        val flipkartIntent = StoreAppOpener.resolveStoreAppIntent(context, flipkartTarget)
        assertNotNull("Expected direct Flipkart app Intent when installed", flipkartIntent)
        assertEquals("com.flipkart.android", flipkartIntent?.`package`)
        assertEquals(exactFlipkartUrl, flipkartIntent?.dataString)
    }

    @Test
    fun dealDetailsUi_rendersCachedImmediately_skeletonWhileLoading_specsAndBottomButtonsAcrossViewports() {
        val viewports = listOf(
            Triple(320, 640, 48),
            Triple(360, 800, 24),
            Triple(412, 915, 48)
        )

        val sampleDeal = BestDealPhone(
            modelName = "Moto G45 5G",
            priceDisplay = "₹9,999",
            discountPercent = 33,
            storeName = "Flipkart",
            imageUrl = "https://images.beebom.com/g45.png",
            beebomDealUrl = "https://gadgets.beebom.com/mobile/moto-g45-5g"
        )
        val fullSections = listOf(
            DealSpecSection(DealSpecCategory.DISPLAY, listOf(DealSpecRow("Size", "6.5-inch HD+ IPS LCD 120Hz"))),
            DealSpecSection(DealSpecCategory.PERFORMANCE, listOf(DealSpecRow("Chipset", "Snapdragon 6s Gen 3"))),
            DealSpecSection(DealSpecCategory.BATTERY, listOf(DealSpecRow("Capacity", "5000 mAh, 18W charging")))
        )
        val cachedDetails = BeebomDealDetails(
            dealUrl = sampleDeal.beebomDealUrl,
            modelName = sampleDeal.modelName,
            imageUrl = sampleDeal.imageUrl,
            priceDisplay = sampleDeal.priceDisplay,
            storeName = sampleDeal.storeName,
            buyUrl = "https://www.flipkart.com/moto-g45-5g/p/itm123",
            buyStoreName = "Flipkart",
            sections = fullSections,
            fetchedAtMs = 1_797_150_000_000L
        )

        var viewportState by mutableStateOf(viewports.first())
        var detailsState by mutableStateOf<BeebomDealDetails?>(null)
        var loadingState by mutableStateOf(true)
        var buyTriggeredTarget by mutableStateOf<ResolvedBuyTarget?>(null)
        var glassSearchModel by mutableStateOf<String?>(null)

        composeRule.setContent {
            val (w, h, navBottom) = viewportState
            MyApplicationTheme(themeMode = AppThemeMode.PRO_DARK.key) {
                Box(modifier = Modifier.size(w.dp, h.dp)) {
                    DealDetailsScreen(
                        deal = sampleDeal,
                        dealsFetchedAtMs = 1_797_150_000_000L,
                        details = detailsState,
                        isLoading = loadingState,
                        errorMessage = null,
                        onRetryClick = {},
                        onBuyClick = { buyTriggeredTarget = it },
                        onFindTemperedGlassClick = { glassSearchModel = it },
                        onBackClick = {},
                        bottomSafePaddingOverride = navBottom.dp
                    )
                }
            }
        }

        for (vp in viewports) {
            val (w, h, navBottom) = vp
            viewportState = vp
            detailsState = null
            loadingState = true
            buyTriggeredTarget = null
            glassSearchModel = null

            composeRule.waitForIdle()
            // Hero metadata + skeleton shown initially when uncached
            composeRule.onNodeWithTag("deal_details_model_name").assertIsDisplayed().assertTextContains("Moto G45 5G")
            composeRule.onNodeWithTag("deal_details_price").assertIsDisplayed().assertTextContains("₹9,999")
            composeRule.onNodeWithTag("deal_details_discount").assertIsDisplayed()
            composeRule.onNodeWithText("33% off").assertIsDisplayed()
            composeRule.onNodeWithTag("deal_details_store").assertIsDisplayed()
            composeRule.onNode(
                androidx.compose.ui.test.hasText("Flipkart") and
                    androidx.compose.ui.test.hasAnyAncestor(hasTestTag("deal_details_store"))
            ).assertIsDisplayed()
            composeRule.onNodeWithTag("deal_details_price_as_of").assertIsDisplayed()
            composeRule.onNodeWithTag("deal_details_skeleton").assertIsDisplayed()

            // Verify bottom buttons never leave viewport or overlap navigation bar
            val safeBottom = (h - navBottom).dp
            val buyBounds = composeRule.onNodeWithTag("deal_details_buy_button").assertIsDisplayed().getUnclippedBoundsInRoot()
            val glassBounds = composeRule.onNodeWithTag("deal_details_find_glass_button").assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue("${w}x${h} Buy button must be above Find tempered glass button", buyBounds.bottom <= glassBounds.top + 1.dp)
            assertTrue("${w}x${h} Find glass bottom (${glassBounds.bottom}) clipped navBottom ($safeBottom)", glassBounds.bottom <= safeBottom + 1.dp)

            // Provide cached details -> skeleton disappears immediately and present sections render while missing ones stay hidden
            detailsState = cachedDetails
            loadingState = false
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("deal_details_skeleton").assertDoesNotExist()
            composeRule.onNodeWithTag("deal_details_buy_button")
                .assertTextContains("Buy on Flipkart")
                .performClick()
            assertEquals("https://www.flipkart.com/moto-g45-5g/p/itm123", buyTriggeredTarget?.url)

            composeRule.onNodeWithTag("deal_details_list")
                .performScrollToNode(hasTestTag("deal_spec_section_display"))
            composeRule.onNodeWithTag("deal_spec_section_display").assertIsDisplayed()
            composeRule.onNodeWithTag("deal_details_list")
                .performScrollToNode(hasTestTag("deal_spec_section_battery"))
            composeRule.onNodeWithTag("deal_spec_section_battery").assertIsDisplayed()
            // Missing sections must remain hidden
            composeRule.onNodeWithTag("deal_spec_section_camera").assertDoesNotExist()
            composeRule.onNodeWithTag("deal_spec_section_network").assertDoesNotExist()

            composeRule.onNodeWithTag("deal_details_find_glass_button").performClick()
            assertEquals("Moto G45 5G", glassSearchModel)
        }
    }
}
