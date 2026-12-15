package com.glassfinderpro.aakif

import android.content.Context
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
import androidx.compose.ui.unit.height
import androidx.test.core.app.ApplicationProvider
import com.glassfinderpro.aakif.ui.theme.MyApplicationTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w480dp-h1040dp-xhdpi")
class BestPhonesByPriceTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun liveFetch_under10k_20k_60k_enforcesPriceCeilingOrderDeduplication_andDetailsFlow() = runBlocking {
        val repo = BestPhonesByPriceRepository(
            context = context,
            prefsName = "test_best_price_live_${System.nanoTime()}"
        )
        val detailsRepo = DealDetailsRepository(
            context = context,
            prefsName = "test_best_price_details_live_${System.nanoTime()}"
        )

        val report = StringBuilder()
        val testedBrackets = listOf(
            PriceBracketOption.UNDER_10K,
            PriceBracketOption.UNDER_20K,
            PriceBracketOption.UNDER_60K
        )

        var first20kPhone: BestPricePhone? = null

        for (bracket in testedBrackets) {
            val res = repo.loadBracketIfStale(bracket, force = true)
            assertTrue(
                "Expected live Beebom fetch to succeed for ${bracket.fullTitle}, got $res",
                res is BestPhonesByPriceFetchResult.Success
            )
            val phones = (res as BestPhonesByPriceFetchResult.Success).snapshot.phones
            assertTrue("Expected at least 1 phone for ${bracket.fullTitle}", phones.isNotEmpty())

            // Every phone must strictly be priced within bracket limit & unique by model
            val keys = HashSet<String>()
            phones.forEach { phone ->
                assertTrue("Model name blank for ${bracket.fullTitle}", phone.modelName.isNotBlank())
                assertTrue(
                    "Phone '${phone.modelName}' (${phone.priceInr}) exceeds ${bracket.maxPriceInr}",
                    phone.priceInr in 1..bracket.maxPriceInr
                )
                assertTrue(
                    "Invalid Beebom URL for ${phone.modelName}: ${phone.beebomUrl}",
                    phone.beebomUrl.startsWith("https://gadgets.beebom.com/")
                )
                assertFalse(
                    "Phone '${phone.modelName}' should be stripped of RAM/storage variant parentheses",
                    phone.modelName.contains(Regex("""\(\s*\d+\s*(?:GB|TB)""", RegexOption.IGNORE_CASE))
                )
                assertTrue(
                    "Duplicate model detected in ${bracket.fullTitle}: ${phone.modelName}",
                    keys.add(LatestLaunchesRepository.canonicalModelKey(phone.modelName))
                )
            }

            if (bracket == PriceBracketOption.UNDER_20K) {
                first20kPhone = phones.firstOrNull()
            }

            report.appendLine("=== ${bracket.fullTitle} (${phones.size} phones) ===")
            phones.forEachIndexed { idx, p ->
                report.appendLine("${idx + 1}. ${p.modelName} | ${p.priceDisplay} | url=${p.beebomUrl}")
            }
            report.appendLine()
        }

        // Verify unselected brackets (e.g. 15K, 25K, 30K, 40K, 50K) were NOT prefetched
        val loadedSnapshots = repo.snapshots.value.keys
        assertEquals(testedBrackets.toSet(), loadedSnapshots)

        // End-to-end detail page load on top live under-20K phone
        val sampleTarget = first20kPhone!!.toDealPhone()
        val detailRes = detailsRepo.getOrFetchDetails(sampleTarget, force = true)
        assertTrue(
            "Expected Beebom details fetch to succeed for ${sampleTarget.modelName}, got $detailRes",
            detailRes is DealDetailsFetchResult.Success
        )
        val details = (detailRes as DealDetailsFetchResult.Success).details
        assertTrue("Expected non-empty spec sections for ${sampleTarget.modelName}", details.sections.isNotEmpty())
        val buyTarget = DealDetailsRepository.resolveBuyTarget(sampleTarget, details)
        report.appendLine("=== LIVE DETAILS CHECK: ${sampleTarget.modelName} ===")
        report.appendLine("BUY_CTA=${buyTarget.buttonLabel} | DIRECT=${buyTarget.isDirectStoreLink} | URL=${buyTarget.url}")
        report.appendLine("SECTIONS=${details.sections.joinToString { it.title }}")

        val outFile = File("build/best_phones_by_price_live_report.txt")
        outFile.parentFile?.mkdirs()
        outFile.writeText(report.toString())
    }

    @Test
    fun parser_preservesSiteOrder_filtersOverBudgetAndVariants_andDetectsChangedLayout() {
        val sampleHtml = """
            <html><body>
              <div id="listicle-mobiles-wrapper">
                <div class="_mobileCard_x" id="listicle-card-first-1">
                  <h3><a href="/mobile/first-budget-5g">First Budget 5G (6GB + 128GB)</a></h3>
                  <astro-island component-url="https://cdn.beebom.com/_astro/CompareButton.123.js"
                    props="{&quot;mobile&quot;:[0,{&quot;name&quot;:[0,&quot;First Budget 5G (6GB + 128GB)&quot;],&quot;slug&quot;:[0,&quot;first-budget-5g&quot;],&quot;skuType&quot;:[0,&quot;mobile&quot;],&quot;marketStatus&quot;:[0,&quot;In Stock&quot;],&quot;price&quot;:[0,&quot;₹14,999&quot;],&quot;titleImage&quot;:[0,{&quot;url&quot;:[0,&quot;https://cdn.beebom.com/mobile/first budget.png&quot;]}]}]}"></astro-island>
                  <astro-island component-url="https://cdn.beebom.com/_astro/MyLink.123.js"
                    props="{&quot;className&quot;:[0,&quot;_gtsBuyNowBtn_x&quot;],&quot;gtmParams&quot;:[0,{&quot;store_name&quot;:[0,&quot;amazon-india&quot;]}]}"></astro-island>
                </div>
                <div class="_mobileCard_x" id="listicle-card-dup-2">
                  <h3><a href="/mobile/first-budget-5g-8gb">First Budget 5G (8GB + 256GB)</a></h3>
                  <astro-island component-url="https://cdn.beebom.com/_astro/CompareButton.123.js"
                    props="{&quot;mobile&quot;:[0,{&quot;name&quot;:[0,&quot;First Budget 5G (8GB + 256GB)&quot;],&quot;slug&quot;:[0,&quot;first-budget-5g-8gb&quot;],&quot;skuType&quot;:[0,&quot;mobile&quot;],&quot;marketStatus&quot;:[0,&quot;In Stock&quot;],&quot;price&quot;:[0,&quot;₹16,999&quot;],&quot;titleImage&quot;:[0,{&quot;url&quot;:[0,&quot;https://cdn.beebom.com/mobile/first-8gb.png&quot;]}]}]}"></astro-island>
                </div>
                <div class="_mobileCard_x" id="listicle-card-over-3">
                  <h3><a href="/mobile/over-limit-5g">Over Limit 5G</a></h3>
                  <astro-island component-url="https://cdn.beebom.com/_astro/CompareButton.123.js"
                    props="{&quot;mobile&quot;:[0,{&quot;name&quot;:[0,&quot;Over Limit 5G&quot;],&quot;slug&quot;:[0,&quot;over-limit-5g&quot;],&quot;skuType&quot;:[0,&quot;mobile&quot;],&quot;marketStatus&quot;:[0,&quot;In Stock&quot;],&quot;price&quot;:[0,&quot;₹22,499&quot;]}]}"></astro-island>
                </div>
                <div class="_mobileCard_x" id="listicle-card-upcoming-4">
                  <h3><a href="/mobile/upcoming-5g">Upcoming 5G</a></h3>
                  <astro-island component-url="https://cdn.beebom.com/_astro/CompareButton.123.js"
                    props="{&quot;mobile&quot;:[0,{&quot;name&quot;:[0,&quot;Upcoming 5G&quot;],&quot;slug&quot;:[0,&quot;upcoming-5g&quot;],&quot;skuType&quot;:[0,&quot;mobile&quot;],&quot;marketStatus&quot;:[0,&quot;Upcoming&quot;],&quot;price&quot;:[0,&quot;₹18,999&quot;]}]}"></astro-island>
                </div>
                <div class="_mobileCard_x" id="listicle-card-tablet-5">
                  <h3><a href="/tablet/some-pad">Some Pad</a></h3>
                  <astro-island component-url="https://cdn.beebom.com/_astro/CompareButton.123.js"
                    props="{&quot;mobile&quot;:[0,{&quot;name&quot;:[0,&quot;Some Pad&quot;],&quot;slug&quot;:[0,&quot;some-pad&quot;],&quot;skuType&quot;:[0,&quot;tablet&quot;],&quot;marketStatus&quot;:[0,&quot;In Stock&quot;],&quot;price&quot;:[0,&quot;₹17,999&quot;]}]}"></astro-island>
                </div>
                <div class="_mobileCard_x" id="listicle-card-second-6">
                  <h3><a href="/mobile/second-pick">Second Pick</a></h3>
                  <astro-island component-url="https://cdn.beebom.com/_astro/CompareButton.123.js"
                    props="{&quot;mobile&quot;:[0,{&quot;name&quot;:[0,&quot;Second Pick&quot;],&quot;slug&quot;:[0,&quot;second-pick&quot;],&quot;skuType&quot;:[0,&quot;mobile&quot;],&quot;marketStatus&quot;:[0,&quot;In Stock&quot;],&quot;price&quot;:[0,&quot;₹19,999&quot;],&quot;titleImage&quot;:[0,{&quot;url&quot;:[0,&quot;https://cdn.beebom.com/mobile/second.png&quot;]}]}]}"></astro-island>
                </div>
              </div>
            </body></html>
        """.trimIndent()

        val outcome = BestPhonesByPriceRepository.parsePhonesFromHtml(sampleHtml, maxPriceInr = 20_000)
        assertTrue(outcome is BestPhonesByPriceRepository.ParseOutcome.Success)
        val phones = (outcome as BestPhonesByPriceRepository.ParseOutcome.Success).phones
        assertEquals(listOf("First Budget 5G", "Second Pick"), phones.map { it.modelName })
        assertEquals(listOf(14_999, 19_999), phones.map { it.priceInr })
        assertEquals("Amazon", phones[0].storeName)
        assertEquals("https://cdn.beebom.com/mobile/first%20budget.png", phones[0].imageUrl)

        val brokenOutcome = BestPhonesByPriceRepository.parsePhonesFromHtml(
            "<html><body><div>Changed page</div></body></html>",
            maxPriceInr = 20_000
        )
        assertTrue(brokenOutcome is BestPhonesByPriceRepository.ParseOutcome.StructureChanged)
    }

    @Test
    fun lazyPerChipLoading_12HourCache_andBlockedPreservesSavedList() = runBlocking {
        val prefsName = "test_best_price_cache_${System.nanoTime()}"
        val now = AtomicLong(1_800_000_000_000L)
        val fetchedUrls = mutableListOf<String>()

        fun makeHtml(name: String, slug: String, price: String): String {
            return """
                <html><body><div id="listicle-mobiles-wrapper">
                  <div class="_mobileCard_x" id="listicle-card-$slug">
                    <h3><a href="/mobile/$slug">$name</a></h3>
                    <astro-island component-url="https://cdn.beebom.com/_astro/CompareButton.123.js"
                      props="{&quot;mobile&quot;:[0,{&quot;name&quot;:[0,&quot;$name&quot;],&quot;slug&quot;:[0,&quot;$slug&quot;],&quot;skuType&quot;:[0,&quot;mobile&quot;],&quot;marketStatus&quot;:[0,&quot;In Stock&quot;],&quot;price&quot;:[0,&quot;$price&quot;]}]}"></astro-island>
                  </div>
                </div></body></html>
            """.trimIndent()
        }

        var nextMode = "OK"
        val repo = BestPhonesByPriceRepository.createForTesting(
            context = context,
            prefsName = prefsName,
            clock = { now.get() },
            htmlFetcher = { url ->
                fetchedUrls.add(url)
                when (nextMode) {
                    "BLOCKED" -> BestPhonesByPriceRepository.HtmlFetchOutcome.Blocked(403, "Forbidden")
                    else -> {
                        val html = if (url.endsWith("15000")) {
                            makeHtml("Phone 15K", "phone-15k", "₹14,499")
                        } else {
                            makeHtml("Phone 10K", "phone-10k", "₹9,499")
                        }
                        BestPhonesByPriceRepository.HtmlFetchOutcome.Ok(200, html)
                    }
                }
            }
        )

        // Default bracket is 15K and nothing was eagerly fetched before calling loadBracketIfStale
        assertEquals(PriceBracketOption.UNDER_15K, repo.selectedBracket.value)
        assertTrue(fetchedUrls.isEmpty())

        // Load only 15K
        repo.loadBracketIfStale(PriceBracketOption.UNDER_15K)
        assertEquals(listOf("https://gadgets.beebom.com/best-phones-under-15000"), fetchedUrls)
        assertEquals(listOf("Phone 15K"), repo.snapshots.value[PriceBracketOption.UNDER_15K]?.phones?.map { it.modelName })

        // Cold restart loads 15K offline within 12 hours without network hit
        val reloaded = BestPhonesByPriceRepository.createForTesting(
            context = context,
            prefsName = prefsName,
            clock = { now.get() + 11L * 60L * 60L * 1000L },
            htmlFetcher = { throw AssertionError("Must not re-fetch inside 12h cache window") }
        )
        val cachedRes = reloaded.loadBracketIfStale(PriceBracketOption.UNDER_15K)
        assertTrue(cachedRes is BestPhonesByPriceFetchResult.SkippedFresh)
        assertEquals(listOf("Phone 15K"), reloaded.snapshots.value[PriceBracketOption.UNDER_15K]?.phones?.map { it.modelName })

        // Past 12h -> blocked triggers statusWarning and preserves saved list
        now.addAndGet(13L * 60L * 60L * 1000L)
        nextMode = "BLOCKED"
        val blocked = repo.loadBracketIfStale(PriceBracketOption.UNDER_15K)
        assertTrue(blocked is BestPhonesByPriceFetchResult.Blocked)
        assertTrue(repo.statusWarning.value?.contains("blocked", ignoreCase = true) == true)
        assertEquals(listOf("Phone 15K"), repo.snapshots.value[PriceBracketOption.UNDER_15K]?.phones?.map { it.modelName })
    }

    @Test
    fun uiFlow_chips_skeleton_viewAll_andPhoneDetailsWithoutZeroDiscount() {
        var selectedBracket by mutableStateOf(PriceBracketOption.UNDER_15K)
        var loadingSet by mutableStateOf(emptySet<PriceBracketOption>())
        val phonesByBracket = mutableStateOf(
            mapOf(
                PriceBracketOption.UNDER_15K to listOf(
                    BestPricePhone("Default 15K Phone", "₹13,999", 13_999, "Amazon", "", "https://gadgets.beebom.com/mobile/default-15k")
                ),
                PriceBracketOption.UNDER_20K to (1..6).map { idx ->
                    BestPricePhone("Phone 20K #$idx", "₹${14 + idx},999", (14 + idx) * 1000 + 999, "Flipkart", "", "https://gadgets.beebom.com/mobile/phone-20k-$idx")
                }
            )
        )
        var showViewAll by mutableStateOf(false)
        var openedPhone by mutableStateOf<BestDealPhone?>(null)
        var foundGlassModel: String? = null
        var buyTargetClicked: ResolvedBuyTarget? = null

        composeRule.setContent {
            MyApplicationTheme {
                Box(modifier = Modifier.size(360.dp, 800.dp)) {
                    val activePhone = openedPhone
                    when {
                        activePhone != null -> {
                            DealDetailsScreen(
                                deal = activePhone,
                                dealsFetchedAtMs = 1_800_000_000_000L,
                                details = BeebomDealDetails(
                                    dealUrl = activePhone.beebomDealUrl,
                                    modelName = activePhone.modelName,
                                    priceDisplay = activePhone.priceDisplay,
                                    storeName = activePhone.storeName,
                                    buyUrl = "https://www.flipkart.com/sample-item",
                                    buyStoreName = "Flipkart",
                                    sections = listOf(
                                        DealSpecSection(
                                            DealSpecCategory.DISPLAY,
                                            listOf(DealSpecRow("Size", "6.78 inches"))
                                        )
                                    ),
                                    fetchedAtMs = 1_800_000_000_000L
                                ),
                                isLoading = false,
                                errorMessage = null,
                                onRetryClick = {},
                                onBuyClick = { buyTargetClicked = it },
                                onFindTemperedGlassClick = { foundGlassModel = it },
                                onBackClick = { openedPhone = null }
                            )
                        }
                        showViewAll -> {
                            BestPhonesByPriceViewAllScreen(
                                bracket = selectedBracket,
                                phones = phonesByBracket.value[selectedBracket].orEmpty(),
                                fetchedAtMs = 1_800_000_000_000L,
                                onPhoneClick = { openedPhone = it.toDealPhone() },
                                onBackClick = { showViewAll = false }
                            )
                        }
                        else -> {
                            HomeLookupSearchScreen(
                                query = "",
                                onQueryChange = {},
                                onSearch = {},
                                showPhoneUpdatesSection = true,
                                selectedPhoneUpdatesTab = PhoneUpdatesTab.BY_PRICE,
                                selectedPriceBracket = selectedBracket,
                                bestPhonesByPrice = phonesByBracket.value[selectedBracket].orEmpty(),
                                bestPhonesByPriceFetchedAtMs = 1_800_000_000_000L,
                                isBestPhonesByPriceLoading = selectedBracket in loadingSet,
                                onSelectPriceBracket = { bracket ->
                                    selectedBracket = bracket
                                },
                                onBestPricePhoneClick = { openedPhone = it.toDealPhone() },
                                onViewAllPhoneUpdates = { showViewAll = true }
                            )
                        }
                    }
                }
            }
        }

        composeRule.waitForIdle()
        // Default 15K phone shown with compact 56dp card height
        val cardBounds = composeRule.onNodeWithTag("best_price_card_0")
            .assertIsDisplayed()
            .assertTextContains("Default 15K Phone")
            .assertTextContains("₹13,999")
            .getUnclippedBoundsInRoot()
        assertTrue(abs(cardBounds.height.value - PHONE_UPDATE_COMPACT_CARD_HEIGHT.value) <= 1.5f)

        // Switching to 30K while loading shows fixed 56dp skeleton grid
        selectedBracket = PriceBracketOption.UNDER_30K
        loadingSet = setOf(PriceBracketOption.UNDER_30K)
        composeRule.waitForIdle()
        val skelHeight = composeRule.onNodeWithTag("phone_updates_skeleton_0")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
            .height
        assertTrue(abs(skelHeight.value - PHONE_UPDATE_COMPACT_CARD_HEIGHT.value) <= 1.5f)

        // Switch to 20K chip -> shows 4 cards on Home, then View All shows all 6
        loadingSet = emptySet()
        composeRule.onNodeWithTag("price_bracket_chip_20000").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("best_price_card_3").assertIsDisplayed()
        composeRule.onNodeWithTag("best_price_card_4").assertDoesNotExist()

        composeRule.onNodeWithTag("phone_updates_view_all").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("best_price_view_all_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Best phones under ₹20,000").assertIsDisplayed()
        composeRule.onNodeWithTag("best_price_view_all_list")
            .performScrollToNode(hasTestTag("view_all_best_price_card_5"))
        composeRule.onNodeWithTag("view_all_best_price_card_5").performClick()
        composeRule.waitForIdle()

        // Opens Phone details page (hides 0% off badge, shows specs + Buy button + Find tempered glass)
        composeRule.onNodeWithTag("deal_details_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Phone details").assertIsDisplayed()
        composeRule.onNodeWithTag("deal_details_discount").assertDoesNotExist()
        composeRule.onNodeWithText("6.78 inches").assertIsDisplayed()
        composeRule.onNodeWithTag("deal_details_buy_button")
            .assertIsDisplayed()
            .assertTextContains("Buy on Flipkart")
            .performClick()
        assertEquals("https://www.flipkart.com/sample-item", buyTargetClicked?.url)

        composeRule.onNodeWithTag("deal_details_find_glass_button")
            .assertIsDisplayed()
            .performClick()
        assertEquals("Phone 20K #6", foundGlassModel)
    }
}
