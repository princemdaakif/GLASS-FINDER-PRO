package com.glassfinderpro.aakif

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkManager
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
import org.robolectric.annotation.Config
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w480dp-h1040dp-xhdpi")
class BestDealsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        if (!WorkManager.isInitialized()) {
            WorkManager.initialize(
                context,
                Configuration.Builder()
                    .setExecutor(Executors.newSingleThreadExecutor())
                    .build()
            )
        }
    }

    @Test
    fun liveFetch_beebom_returnsTop10Discounts_sortedDesc_deduplicated_andWritesReport() = runBlocking {
        val prefsName = "test_beebom_deals_live_${System.nanoTime()}"
        val repo = BestDealsRepository(
            context = context,
            prefsName = prefsName
        )

        val result = repo.refreshIfStale(force = true)
        assertTrue(
            "Expected live Beebom deals fetch to succeed, got: $result",
            result is BestDealsFetchResult.Success
        )

        val snapshot = (result as BestDealsFetchResult.Success).snapshot
        assertTrue("Expected non-empty deals up to 10", snapshot.deals.size in 1..10)

        for (i in snapshot.deals.indices) {
            val deal = snapshot.deals[i]
            assertTrue("Deal model must not be blank", deal.modelName.isNotBlank())
            assertTrue("Deal price must not be blank for ${deal.modelName}", deal.priceDisplay.isNotBlank())
            assertTrue("Deal discount must be > 0 for ${deal.modelName}", deal.discountPercent > 0)
            assertTrue("Deal store must not be blank for ${deal.modelName}", deal.storeName.isNotBlank())
            assertTrue(
                "Deal link must point to Beebom for ${deal.modelName}, got ${deal.beebomDealUrl}",
                deal.beebomDealUrl.startsWith("https://gadgets.beebom.com/")
            )
            assertFalse(
                "Deal photo for '${deal.modelName}' must never use a /stores/ logo",
                deal.imageUrl.contains("/stores/", ignoreCase = true)
            )
            assertFalse(
                "Deal model '${deal.modelName}' must not retain RAM/storage variant parentheses",
                deal.modelName.contains(Regex("""\(\s*\d+\s*(?:GB|TB)""", RegexOption.IGNORE_CASE))
            )
            if (i > 0) {
                assertTrue(
                    "Deals must be sorted by discount descending: ${snapshot.deals[i - 1]} before $deal",
                    snapshot.deals[i - 1].discountPercent >= deal.discountPercent
                )
            }
        }

        // Deduplicated: one entry per phone model
        val modelKeys = snapshot.deals.map { LatestLaunchesRepository.canonicalModelKey(it.modelName) }
        assertEquals(modelKeys.size, modelKeys.distinct().size)

        val istFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.ENGLISH).apply {
            timeZone = TimeZone.getTimeZone("Asia/Kolkata")
        }
        val utcFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.ENGLISH).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val fetchedDate = Date(snapshot.fetchedAtMs)
        val report = buildString {
            appendLine("SOURCE=${BestDealsRepository.SOURCE_URL}")
            appendLine("FETCHED_AT_IST=${istFmt.format(fetchedDate)}")
            appendLine("FETCHED_AT_UTC=${utcFmt.format(fetchedDate)}")
            appendLine("PRICES_AS_OF=${BestDealsRepository.formatPricesAsOf(snapshot.fetchedAtMs)}")
            snapshot.deals.forEachIndexed { idx, d ->
                appendLine(
                    "${idx + 1}. ${d.modelName} | ${d.priceDisplay} | ${d.discountPercent}% off | ${d.storeName} | url=${d.beebomDealUrl} | img=${d.imageUrl.ifBlank { "<none>" }}"
                )
            }
        }
        val reportFile = File("build/best_deals_live_result.txt")
        reportFile.parentFile?.mkdirs()
        reportFile.writeText(report)
    }

    @Test
    fun parser_beebom_excludesMissedDealsAndPopularPhones_deduplicatesVariantsKeepingHighestDiscount_andDetectsLayoutChanges() {
        // Astro island main deals + Popular Phones island + DOM Missed Smartphone Deals
        val dealsPropsJson = """
            {"initialDeals":[0,{"mobiles":[1,[
              [0,{"name":[0,"Moto G45 5G (4GB + 128GB)"],"slug":[0,"/mobile/moto-g45-5g"],"skuType":[0,"mobile"],"price":[0,"₹9,999"],"pricePercentDropFromEMA":[0,33],"primaryGTS":[0,{"displayName":[0,"Flipkart"]}],"image":[0,{"url":[0,"https://assets.gadgets360cdn.com/moto g45.png"]}]}],
              [0,{"name":[0,"Moto G45 5G (8GB + 128GB)"],"slug":[0,"/mobile/moto-g45-5g-8gb"],"skuType":[0,"mobile"],"price":[0,"₹11,999"],"pricePercentDropFromEMA":[0,20],"primaryGTS":[0,{"displayName":[0,"Amazon"]}],"image":[0,{"url":[0,"https://assets.gadgets360cdn.com/moto-8gb.png"]}]}],
              [0,{"name":[0,"Samsung Galaxy S23 FE"],"slug":[0,"/mobile/samsung-galaxy-s23-fe"],"skuType":[0,"mobile"],"price":[0,"₹34,999"],"pricePercentDropFromEMA":[0,42],"primaryGTS":[0,{"displayName":[0,"Flipkart"]}],"image":[0,{"url":[0,"/wp-content/uploads/stores/flipkart.png"]}]}],
              [0,{"name":[0,"Oppo Pad Air"],"slug":[0,"/tablet/oppo-pad-air"],"skuType":[0,"tablet"],"price":[0,"₹14,999"],"pricePercentDropFromEMA":[0,50],"primaryGTS":[0,{"displayName":[0,"Amazon"]}]}],
              [0,{"name":[0,"Upcoming Mystery 5G"],"slug":[0,"/mobile/upcoming-mystery"],"skuType":[0,"mobile"],"price":[0,"₹22,999"],"pricePercentDropFromEMA":[0,55]}],
              [0,{"name":[0,"Realme C75 5G"],"slug":[0,"/mobile/realme-c75-5g"],"skuType":[0,"mobile"],"price":[0,"₹10,999"],"pricePercentDropFromEMA":[0,33],"primaryGTS":[0,{"displayName":[0,"Amazon"]}],"images":[1,[[0,{"url":[0,"https://images.beebom.com/c75.png"]}]]]}]
            ]]}]}
        """.trimIndent().replace("\"", "&quot;")

        val popularPropsJson = """
            {"popularMobiles":[1,[[0,{"name":[0,"Popular Ignored Phone"],"slug":[0,"/mobile/popular-ignored"],"price":[0,"₹49,999"],"pricePercentDropFromEMA":[0,75]}]]]}
        """.trimIndent().replace("\"", "&quot;")

        val sampleHtml = """
            <html><body>
              <astro-island props="$dealsPropsJson"></astro-island>
              <astro-island props="$popularPropsJson"></astro-island>
              <section id="missed-deals">
                <h2>Missed Smartphone Deals</h2>
                <div class="_card_abc">
                  <h3><a href="/mobile/iphone-17-pro">iPhone 17 Pro</a></h3>
                  <span>65% OFF</span><span>₹99,999</span>
                </div>
              </section>
            </body></html>
        """.trimIndent()

        val outcome = BestDealsRepository.parseBestDealsFromHtml(sampleHtml)
        assertTrue(outcome is BestDealsRepository.ParseOutcome.Success)
        val deals = (outcome as BestDealsRepository.ParseOutcome.Success).deals

        // Excluded: Oppo Pad Air (tablet), Upcoming Mystery 5G, Popular Ignored Phone, iPhone 17 Pro (Missed Deals)
        // Deduplicated: Moto G45 5G keeps 33% variant (not 20%); sorted descending: 42% -> 33% -> 33%
        assertEquals(listOf("Samsung Galaxy S23 FE", "Moto G45 5G", "Realme C75 5G"), deals.map { it.modelName })
        assertEquals(listOf(42, 33, 33), deals.map { it.discountPercent })
        assertEquals("", deals[0].imageUrl) // /stores/ logo rejected
        assertEquals("https://assets.gadgets360cdn.com/moto%20g45.png", deals[1].imageUrl) // spaces percent-encoded
        assertEquals("https://gadgets.beebom.com/mobile/samsung-galaxy-s23-fe", deals[0].beebomDealUrl)
        assertEquals("Flipkart", deals[0].storeName)

        // DOM-only fallback also skips Missed Smartphone Deals & Popular Phones sections
        val domOnlyHtml = """
            <html><body>
              <div class="_mainDeals_xyz">
                <div class="_card_1">
                  <h3><a href="/mobile/alpha-deal-5g">Alpha Deal 5G (8GB + 256GB)</a></h3>
                  <span>28% off</span><span>₹18,999</span>
                  <img src="/wp-content/uploads/stores/amazon.png" alt="Amazon" />
                  <img src="https://images.beebom.com/alpha-deal.png" />
                </div>
              </div>
              <div class="missedDealsContainer">
                <h2>Missed Smartphone Deals</h2>
                <div class="_card_2">
                  <h3><a href="/mobile/missed-phone">Missed Phone</a></h3>
                  <span>70% off</span><span>₹5,999</span>
                </div>
              </div>
              <div class="popularCarouselSection">
                <h2>Popular Phones</h2>
                <div class="_card_3">
                  <h3><a href="/mobile/popular-phone">Popular Phone</a></h3>
                  <span>60% off</span><span>₹8,999</span>
                </div>
              </div>
            </body></html>
        """.trimIndent()
        val domOutcome = BestDealsRepository.parseBestDealsFromHtml(domOnlyHtml)
        assertTrue(domOutcome is BestDealsRepository.ParseOutcome.Success)
        val domDeals = (domOutcome as BestDealsRepository.ParseOutcome.Success).deals
        assertEquals(listOf("Alpha Deal 5G"), domDeals.map { it.modelName })
        assertEquals(28, domDeals[0].discountPercent)
        assertEquals("Amazon", domDeals[0].storeName)

        // Changed page layout -> StructureChanged
        val changedHtml = """<html><body><div class="unrelated-markup">Nothing here</div></body></html>"""
        assertTrue(
            BestDealsRepository.parseBestDealsFromHtml(changedHtml)
                is BestDealsRepository.ParseOutcome.StructureChanged
        )
    }

    @Test
    fun persistence_sixHourRefresh_dailyWorkManager_andBlockedOrChangedKeepsSavedDeals() = runBlocking {
        val prefsName = "test_beebom_deals_persist_${System.nanoTime()}"
        val now = AtomicLong(1_797_150_000_000L)
        val fetchCount = AtomicInteger(0)

        val validProps = """
            {"initialDeals":[0,{"mobiles":[1,[
              [0,{"name":[0,"Saved Deal One"],"slug":[0,"/mobile/saved-deal-one"],"skuType":[0,"mobile"],"price":[0,"₹19,999"],"pricePercentDropFromEMA":[0,35],"primaryGTS":[0,{"displayName":[0,"Amazon"]}],"image":[0,{"url":[0,"https://images.beebom.com/one.png"]}]}],
              [0,{"name":[0,"Saved Deal Two"],"slug":[0,"/mobile/saved-deal-two"],"skuType":[0,"mobile"],"price":[0,"₹12,999"],"pricePercentDropFromEMA":[0,25],"primaryGTS":[0,{"displayName":[0,"Flipkart"]}],"image":[0,{"url":[0,"https://images.beebom.com/two.png"]}]}]
            ]]}]}
        """.trimIndent().replace("\"", "&quot;")
        val validHtml = """<html><body><astro-island props="$validProps"></astro-island></body></html>"""

        var nextOutcome: () -> BestDealsRepository.HtmlFetchOutcome = {
            BestDealsRepository.HtmlFetchOutcome.Ok(200, validHtml)
        }

        val repo = BestDealsRepository.createForTesting(
            context = context,
            prefsName = prefsName,
            clock = { now.get() },
            htmlFetcher = {
                fetchCount.incrementAndGet()
                nextOutcome()
            }
        )

        // Empty initially (no hardcoded deals)
        assertTrue(repo.snapshot.value.deals.isEmpty())

        // First fetch persists deals on device
        val first = repo.refreshIfStale(force = false, maxAgeMs = BestDealsRepository.SIX_HOURS_MS)
        assertTrue(first is BestDealsFetchResult.Success)
        assertEquals(listOf("Saved Deal One", "Saved Deal Two"), repo.snapshot.value.deals.map { it.modelName })

        // Cold restart loads saved snapshot immediately offline within 6h without hitting network
        val reloaded = BestDealsRepository.createForTesting(
            context = context,
            prefsName = prefsName,
            clock = { now.get() },
            htmlFetcher = { throw AssertionError("Must load saved Best Deals offline inside 6 hours") }
        )
        assertEquals(listOf("Saved Deal One", "Saved Deal Two"), reloaded.snapshot.value.deals.map { it.modelName })

        // 5 hours later (< 6h) -> skipped
        now.addAndGet(5L * 60L * 60L * 1000L)
        repo.refreshIfStale(force = false, maxAgeMs = BestDealsRepository.SIX_HOURS_MS)
        assertEquals(1, fetchCount.get())

        // 7 hours total (> 6h) -> blocked (HTTP 429) triggers warning & preserves saved deals (no bypass)
        now.addAndGet(2L * 60L * 60L * 1000L)
        nextOutcome = { BestDealsRepository.HtmlFetchOutcome.Blocked(429, "HTTP 429 from Beebom") }
        val blocked = repo.refreshIfStale(force = false, maxAgeMs = BestDealsRepository.SIX_HOURS_MS)
        assertTrue(blocked is BestDealsFetchResult.Blocked)
        assertEquals(2, fetchCount.get())
        assertTrue(repo.statusWarning.value?.contains("blocked", ignoreCase = true) == true)
        assertEquals(listOf("Saved Deal One", "Saved Deal Two"), repo.snapshot.value.deals.map { it.modelName })

        // Changed page layout -> warning + keeps saved deals
        nextOutcome = { BestDealsRepository.HtmlFetchOutcome.Ok(200, "<html><body><p>Redesigned page</p></body></html>") }
        val changed = repo.refreshIfStale(force = true)
        assertTrue(changed is BestDealsFetchResult.StructureChanged)
        assertTrue(repo.statusWarning.value?.contains("changed", ignoreCase = true) == true)
        assertEquals(listOf("Saved Deal One", "Saved Deal Two"), repo.snapshot.value.deals.map { it.modelName })

        // Daily WorkManager job scheduled with NetworkType.CONNECTED
        BestDealsScheduler.scheduleDailyRefresh(context)
        val workInfos = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(BestDealsScheduler.UNIQUE_DAILY_WORK_NAME)
            .get(5, TimeUnit.SECONDS)
        assertTrue(workInfos.isNotEmpty())
        assertEquals(NetworkType.CONNECTED, workInfos.first().constraints.requiredNetworkType)
    }

    @Test
    fun homeUi_andViewAll_bestDeals_showFixedSkeletons_4CardsOnHome_10InViewAll_andCompactCards() {
        var openedDealDetails: BestDealPhone? = null
        var showViewAll by mutableStateOf(false)
        var dealsState by mutableStateOf<List<BestDealPhone>>(emptyList())
        var isLoadingState by mutableStateOf(true)
        var fetchedAtState by mutableStateOf(0L)

        val deals11 = (1..11).map { idx ->
            BestDealPhone(
                modelName = "Deal Phone $idx",
                priceDisplay = "₹${20 - idx},999",
                discountPercent = 50 - idx,
                storeName = if (idx % 2 == 1) "Amazon" else "Flipkart",
                imageUrl = "",
                beebomDealUrl = "https://gadgets.beebom.com/mobile/deal-phone-$idx"
            )
        }

        composeRule.setContent {
            MyApplicationTheme {
                Box(modifier = Modifier.size(360.dp, 800.dp)) {
                    if (showViewAll) {
                        BestDealsViewAllScreen(
                            deals = dealsState,
                            fetchedAtMs = fetchedAtState,
                            onDealClick = { openedDealDetails = it },
                            onBackClick = { showViewAll = false }
                        )
                    } else {
                        HomeLookupSearchScreen(
                            query = "",
                            onQueryChange = {},
                            onSearch = {},
                            showPhoneUpdatesSection = true,
                            selectedPhoneUpdatesTab = PhoneUpdatesTab.DEALS,
                            bestDeals = dealsState,
                            bestDealsFetchedAtMs = fetchedAtState,
                            isBestDealsLoading = isLoadingState,
                            onBestDealClick = { openedDealDetails = it },
                            onViewAllPhoneUpdates = { showViewAll = true }
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        // Loading state shows fixed-size 56dp skeleton cards inside Phone updates card
        composeRule.onNodeWithTag("phone_updates_skeleton_grid").assertIsDisplayed()
        val skeletonHeight = composeRule.onNodeWithTag("phone_updates_skeleton_0")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
            .height
        assertTrue(
            "Expected skeleton height ~${PHONE_UPDATE_COMPACT_CARD_HEIGHT}, got $skeletonHeight",
            abs(skeletonHeight.value - PHONE_UPDATE_COMPACT_CARD_HEIGHT.value) <= 1.5f
        )

        // Transition to loaded state -> 4 compact 56dp deals on Home + "Prices as of" + NO Buy link
        dealsState = deals11
        fetchedAtState = 1_797_150_000_000L
        isLoadingState = false
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Phone updates").assertIsDisplayed()
        composeRule.onNodeWithTag("phone_updates_view_all").assertIsDisplayed()
        val card0Bounds = composeRule.onNodeWithTag("best_deal_card_0")
            .assertIsDisplayed()
            .assertTextContains("Deal Phone 1")
            .assertTextContains("49% off")
            .assertTextContains("₹19,999")
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Expected compact deal card height ~${PHONE_UPDATE_COMPACT_CARD_HEIGHT}, got ${card0Bounds.height}",
            abs(card0Bounds.height.value - PHONE_UPDATE_COMPACT_CARD_HEIGHT.value) <= 1.5f
        )
        composeRule.onNodeWithTag("best_deal_buy_link_0").assertDoesNotExist()
        composeRule.onNodeWithTag("best_deal_card_3").assertIsDisplayed()
        composeRule.onNodeWithTag("best_deal_card_4").assertDoesNotExist()
        composeRule.onNodeWithTag("home_lookup_list")
            .performScrollToNode(hasTestTag("best_deals_updated_at"))
        composeRule.onNodeWithTag("best_deals_updated_at").assertIsDisplayed()

        composeRule.onNodeWithTag("home_lookup_list")
            .performScrollToNode(hasTestTag("best_deal_card_0"))
        composeRule.waitForIdle()

        // Tapping deal card opens Deal Details page (with its Buy button)
        composeRule.onNodeWithTag("best_deal_card_0").performClick()
        assertEquals("Deal Phone 1", openedDealDetails?.modelName)

        // Tapping "View all" opens full screen with 10 compact deals (11th excluded)
        composeRule.onNodeWithTag("phone_updates_view_all").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("best_deals_view_all_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("view_all_best_deals_updated_at").assertIsDisplayed()
        val viewAllCard0Height = composeRule.onNodeWithTag("view_all_best_deal_card_0")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
            .height
        assertTrue(
            "Expected view-all deal card height ~${LATEST_LAUNCH_CARD_HEIGHT}, got $viewAllCard0Height",
            abs(viewAllCard0Height.value - LATEST_LAUNCH_CARD_HEIGHT.value) <= 1.5f
        )
        composeRule.onNodeWithTag("view_all_best_deal_buy_link_0").assertDoesNotExist()
        composeRule.onNodeWithTag("best_deals_view_all_list")
            .performScrollToNode(hasTestTag("view_all_best_deal_card_9"))
        composeRule.onNodeWithTag("view_all_best_deal_card_9").assertIsDisplayed()
        composeRule.onNodeWithTag("view_all_best_deal_card_10").assertDoesNotExist()

        composeRule.onNodeWithTag("best_deals_view_all_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_lookup_screen").assertIsDisplayed()
    }

    @Test
    fun duplicateScannerEntriesRemovedFromSettings_onlyVoiceSearchRemains() {
        val themePrefs = ThemePreferences(context)

        composeRule.setContent {
            MyApplicationTheme {
                Box(modifier = Modifier.size(360.dp, 800.dp)) {
                    SettingsScreen(
                        themePreferences = themePrefs,
                        showSnackbar = {},
                        onBackClick = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Duplicate scanner entries removed from Settings; Voice Search remains
        composeRule.onNodeWithText("Scanner and Voice").assertDoesNotExist()
        composeRule.onNodeWithText("Model Code OCR").assertDoesNotExist()
        composeRule.onNodeWithText("Smart Scanner").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_card_voice_search").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("VOICE SEARCH").assertIsDisplayed()
        composeRule.onNodeWithText("IMEI SCANNER").assertDoesNotExist()
        composeRule.onNodeWithText("Auto Search After Scan").assertDoesNotExist()
    }

    @Test
    fun homeTopBarScanButton_opensSmartScanner_andReadsImeiAndModelCodes() = runBlocking {
        ModelCodeMapper.ensureLoaded(context)
        var homeScanOpened by mutableStateOf(false)

        composeRule.setContent {
            MyApplicationTheme {
                Box(modifier = Modifier.size(360.dp, 800.dp)) {
                    if (homeScanOpened) {
                        SmartScannerHudOverlay(
                            hasCameraPermission = true,
                            permissionDenied = false,
                            isFrontCamera = false,
                            isTorchOn = false,
                            activeMode = SmartScannerMode.AUTO,
                            selectedZoomLabel = "1x",
                            isCapturingFrame = false,
                            isProcessingBanner = false,
                            bannerText = null,
                            liveTickerText = null,
                            instructionText = "Align IMEI barcode or printed model code",
                            isDetected = false,
                            reduceAnimations = true,
                            safeDrawingInsets = WindowInsets(0, 0, 0, 0),
                            onDismiss = { homeScanOpened = false },
                            onToggleTorch = {},
                            onSwitchCamera = {},
                            onOpenGallery = {},
                            onSelectMode = {},
                            onSelectZoomLabel = {},
                            onCaptureClick = {},
                            onRightActionClick = {},
                            onRequestCameraPermission = {},
                            cameraContent = { Box(modifier = Modifier.fillMaxSize()) }
                        )
                    } else {
                        OptInTopBar(
                            applyStatusBarPadding = false,
                            onToolsClick = {},
                            onTitleClick = {},
                            onScanClick = { homeScanOpened = true },
                            onRefreshClick = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("top_bar_scan_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue("Home top bar Scan button must open SmartScanner", homeScanOpened)
        composeRule.onNodeWithTag("scanner_mode_auto").assertIsDisplayed()
        composeRule.onNodeWithTag("scanner_mode_imei").assertIsDisplayed()
        composeRule.onNodeWithTag("scanner_mode_model_code").assertIsDisplayed()
        composeRule.onNodeWithTag("scanner_capture_button").assertIsDisplayed()
        composeRule.onNodeWithTag("scanner_manual_entry_button").assertIsDisplayed()

        // Verify real IMEI Luhn check & ModelCodeMapper OCR/direct code resolution work identically
        assertTrue("Valid 15-digit IMEI must pass", isValidImei("490154203237518"))
        assertFalse("Invalid checksum IMEI must fail", isValidImei("490154203237519"))

        val samsungCode = ModelCodeMapper.resolve(context, "SM-A556E")
        assertNotNull(samsungCode)
        assertTrue(samsungCode!!.isKnownCode)
        assertTrue(samsungCode.marketingName.contains("A55", ignoreCase = true))

        val ocrVivo = ModelCodeMapper.extractBestMatchFromOcr(context, "Model: V2321  Made in India")
        assertNotNull(ocrVivo)
        assertEquals("V2321", ocrVivo!!.detectedCode)
        assertTrue(ocrVivo.marketingName.contains("Vivo", ignoreCase = true))
    }
}
