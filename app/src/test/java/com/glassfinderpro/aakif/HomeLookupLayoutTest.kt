package com.glassfinderpro.aakif

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.glassfinderpro.aakif.ui.theme.AppThemeMode
import com.glassfinderpro.aakif.ui.theme.MyApplicationTheme
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w480dp-h1040dp-xhdpi")
class HomeLookupLayoutTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleLaunches = listOf(
        LatestLaunchPhone("Lava Bold N4 Pro", "9 Dec, 2026", 20796L),
        LatestLaunchPhone("Motorola Signature 27", "9 Dec, 2026", 20796L),
        LatestLaunchPhone("Lava Bold N4 5G", "9 Dec, 2026", 20796L),
        LatestLaunchPhone("HMD Rise", "3 Dec, 2026", 20790L),
        LatestLaunchPhone("Vivo X500", "26 Nov, 2026", 20783L),
        LatestLaunchPhone("Vivo X500 Pro", "26 Nov, 2026", 20783L),
        LatestLaunchPhone("Vivo X500 Pro Max", "26 Nov, 2026", 20783L),
        LatestLaunchPhone("Motorola Edge 70 Neo", "20 Nov, 2026", 20777L),
        LatestLaunchPhone("Samsung Galaxy A08", "18 Nov, 2026", 20775L),
        LatestLaunchPhone("Infinix GT 50 Pro 5G", "15 Nov, 2026", 20772L),
        LatestLaunchPhone("Extra 11th Should Hide", "10 Nov, 2026", 20767L)
    )

    private val sampleDeals = listOf(
        BestDealPhone(
            modelName = "Samsung Galaxy S23 FE",
            priceDisplay = "₹34,999",
            discountPercent = 42,
            storeName = "Flipkart",
            imageUrl = "https://images.beebom.com/s23fe.png",
            beebomDealUrl = "https://gadgets.beebom.com/mobile/samsung-galaxy-s23-fe"
        ),
        BestDealPhone(
            modelName = "Moto G45 5G",
            priceDisplay = "₹9,999",
            discountPercent = 33,
            storeName = "Flipkart",
            imageUrl = "https://images.beebom.com/g45.png",
            beebomDealUrl = "https://gadgets.beebom.com/mobile/moto-g45-5g"
        ),
        BestDealPhone(
            modelName = "Realme C75 5G",
            priceDisplay = "₹10,999",
            discountPercent = 33,
            storeName = "Amazon",
            imageUrl = "https://images.beebom.com/c75.png",
            beebomDealUrl = "https://gadgets.beebom.com/mobile/realme-c75-5g"
        ),
        BestDealPhone(
            modelName = "Oppo Reno12 5G",
            priceDisplay = "₹27,999",
            discountPercent = 30,
            storeName = "Amazon",
            imageUrl = "https://images.beebom.com/reno12.png",
            beebomDealUrl = "https://gadgets.beebom.com/mobile/oppo-reno12-5g"
        ),
        BestDealPhone(
            modelName = "Fifth Hidden Deal",
            priceDisplay = "₹14,999",
            discountPercent = 25,
            storeName = "Amazon",
            beebomDealUrl = "https://gadgets.beebom.com/mobile/fifth"
        )
    )

    private val samplePricePhones = listOf(
        BestPricePhone(
            modelName = "Realme P4s Lite",
            priceDisplay = "₹13,999",
            priceInr = 13_999,
            storeName = "Amazon",
            imageUrl = "",
            beebomUrl = "https://gadgets.beebom.com/mobile/realme-p4s-lite"
        ),
        BestPricePhone(
            modelName = "Oppo K14 Lite",
            priceDisplay = "₹14,499",
            priceInr = 14_499,
            storeName = "Flipkart",
            imageUrl = "",
            beebomUrl = "https://gadgets.beebom.com/mobile/oppo-k14-lite"
        ),
        BestPricePhone(
            modelName = "Lava Bold N4 Pro 5G",
            priceDisplay = "₹14,999",
            priceInr = 14_999,
            storeName = "Amazon",
            imageUrl = "",
            beebomUrl = "https://gadgets.beebom.com/mobile/lava-bold-n4-pro"
        ),
        BestPricePhone(
            modelName = "Vivo T5e",
            priceDisplay = "₹13,999",
            priceInr = 13_999,
            storeName = "Flipkart",
            imageUrl = "",
            beebomUrl = "https://gadgets.beebom.com/mobile/vivo-t5e"
        ),
        BestPricePhone(
            modelName = "Fifth Price Phone Hidden",
            priceDisplay = "₹12,999",
            priceInr = 12_999,
            storeName = "Amazon",
            imageUrl = "",
            beebomUrl = "https://gadgets.beebom.com/mobile/fifth-price"
        )
    )

    private val sampleRecents = listOf(
        RecentSearch("Samsung Galaxy A54", 8000L),
        RecentSearch("Vivo T5", 7000L),
        RecentSearch("Motorola G34", 6000L),
        RecentSearch("Redmi Note 13 Pro", 5000L),
        RecentSearch("OnePlus 12R", 4000L),
        RecentSearch("iPhone 15 Pro", 3000L),
        RecentSearch("Seventh Hidden Model", 2000L),
        RecentSearch("Eighth Hidden Model", 1000L)
    )

    private fun verifyHomeScreenOnViewport(
        label: String,
        widthDp: Int,
        heightDp: Int,
        statusBarTopDp: Int,
        navBarBottomDp: Int
    ) {
        var searchedQuery: String? = null
        var clearedAll = false
        var tappedRecent: String? = null
        var tappedLatest: String? = null
        var tappedDealDetails: BestDealPhone? = null
        var tappedPricePhone: BestPricePhone? = null
        var selectedBracket: PriceBracketOption? = null
        var viewAllLatestClicked = false
        var viewAllDealsClicked = false
        var viewAllPriceClicked = false

        composeRule.setContent {
            MyApplicationTheme(themeMode = AppThemeMode.PRO_DARK.key) {
                var query by remember { mutableStateOf("Samsung A54") }
                Box(
                    modifier = Modifier
                        .size(widthDp.dp, heightDp.dp)
                        .background(NeoTheme.colors.background)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = statusBarTopDp.dp)
                    ) {
                        OptInTopBar(
                            applyStatusBarPadding = false,
                            onToolsClick = {},
                            onTitleClick = {},
                            onScanClick = {},
                            onRefreshClick = {}
                        )
                        HomeLookupSearchScreen(
                            query = query,
                            onQueryChange = { query = it },
                            onSearch = { searchedQuery = query },
                            latestLaunches = sampleLaunches,
                            onLatestLaunchClick = { tappedLatest = it },
                            onViewAllLatestLaunches = { viewAllLatestClicked = true },
                            bestDeals = sampleDeals,
                            bestDealsFetchedAtMs = 1_797_150_000_000L,
                            onBestDealClick = { tappedDealDetails = it },
                            onViewAllBestDeals = { viewAllDealsClicked = true },
                            showBestPhonesByPriceSection = true,
                            selectedPriceBracket = PriceBracketOption.DEFAULT,
                            bestPhonesByPrice = samplePricePhones,
                            bestPhonesByPriceFetchedAtMs = 1_797_150_000_000L,
                            onSelectPriceBracket = { selectedBracket = it },
                            onBestPricePhoneClick = { tappedPricePhone = it },
                            onViewAllBestPhonesByPrice = { viewAllPriceClicked = true },
                            recentSearches = sampleRecents,
                            onRecentSearchClick = { tappedRecent = it },
                            onDeleteRecentSearch = {},
                            onClearAllRecentSearches = { clearedAll = true },
                            bottomSafePaddingOverride = navBarBottomDp.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        val eps = 1.dp

        // 1. Header order & compactness: Logo -> Title -> Scan -> Menu
        val topBar = composeRule.onNodeWithTag("opt_in_top_bar").assertIsDisplayed().getUnclippedBoundsInRoot()
        val logo = composeRule.onNodeWithTag("top_bar_logo", useUnmergedTree = true).assertIsDisplayed().getUnclippedBoundsInRoot()
        val title = composeRule.onNodeWithTag("top_bar_title", useUnmergedTree = true).assertIsDisplayed().getUnclippedBoundsInRoot()
        val scan = composeRule.onNodeWithTag("top_bar_scan_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val menu = composeRule.onNodeWithTag("tools_menu_button").assertIsDisplayed().getUnclippedBoundsInRoot()

        assertTrue("$label header too tall: ${topBar.height}", topBar.height <= 64.dp)
        assertTrue("$label logo left out of bounds", logo.left >= 0.dp - eps)
        assertTrue("$label title overlaps scan", title.right <= scan.left + eps)
        assertTrue("$label scan overlaps menu", scan.right <= menu.left + eps)
        assertTrue("$label menu exceeds screen width", menu.right <= widthDp.dp + eps)

        // 2. Label + 56dp Input card (mic + clear, no Go button) + 52dp full-width Search button
        composeRule.onNodeWithText("Enter the phone model").assertIsDisplayed()
        composeRule.onNodeWithText("Go").assertDoesNotExist()

        val labelBounds = composeRule.onNodeWithTag("home_search_label_row").assertIsDisplayed().getUnclippedBoundsInRoot()
        val inputBounds = composeRule.onNodeWithTag("home_search_input_card").assertIsDisplayed().getUnclippedBoundsInRoot()
        val searchBtnBounds = composeRule.onNodeWithTag("search_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        composeRule.onNodeWithTag("voice_search_button").assertIsDisplayed()
        composeRule.onNodeWithTag("clear_search_query").assertIsDisplayed()

        assertTrue("$label input height expected ~56dp, got ${inputBounds.height}", abs(inputBounds.height.value - 56f) <= 1.5f)
        assertTrue("$label search button height expected ~52dp, got ${searchBtnBounds.height}", abs(searchBtnBounds.height.value - 52f) <= 1.5f)
        assertTrue(
            "$label search button width (${searchBtnBounds.width}) should match input card width (${inputBounds.width})",
            abs(searchBtnBounds.width.value - inputBounds.width.value) <= 1.5f
        )
        assertTrue("$label label should be above input", labelBounds.bottom <= inputBounds.top + eps)
        assertTrue("$label input should be above Search button", inputBounds.bottom <= searchBtnBounds.top + eps)

        // 3. Latest launches box: rounded card, "View all", 4 items in 2-col grid (5th+ only on View all)
        composeRule.onNodeWithTag("home_lookup_list")
            .performScrollToNode(hasTestTag("latest_launches_section"))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Latest launches").assertIsDisplayed()
        composeRule.onNodeWithTag("latest_launches_view_all").assertIsDisplayed()
        composeRule.onNodeWithTag("latest_launches_grid").assertIsDisplayed()
        composeRule.onNodeWithTag("latest_launch_chip_0")
            .assertIsDisplayed()
            .assertTextContains("Lava Bold N4 Pro")
            .assertTextContains("9 Dec, 2026")
        composeRule.onNodeWithTag("latest_launch_photo_0", useUnmergedTree = true).assertIsDisplayed()
        val card0 = composeRule.onNodeWithTag("latest_launch_chip_0").getUnclippedBoundsInRoot()
        val card1 = composeRule.onNodeWithTag("latest_launch_chip_1").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("$label card 0 and 1 should sit side-by-side in 2 columns", card0.right <= card1.left + eps)

        composeRule.onNodeWithTag("home_lookup_list")
            .performScrollToNode(hasTestTag("latest_launch_chip_3"))
        composeRule.onNodeWithTag("latest_launch_chip_3").assertIsDisplayed()
        composeRule.onNodeWithTag("latest_launch_chip_4").assertDoesNotExist()

        // 4. Best deals box: 16dp gap below Latest launches, "View all", 4 compact 70dp cards (NO Buy link), "Prices as of"
        composeRule.onNodeWithTag("home_lookup_list")
            .performScrollToNode(hasTestTag("best_deals_section"))
        composeRule.waitForIdle()
        val latestBoxBounds = composeRule.onNodeWithTag("latest_launches_section").getUnclippedBoundsInRoot()
        val dealsBoxBounds = composeRule.onNodeWithTag("best_deals_section").getUnclippedBoundsInRoot()
        val gapBetweenCards = (dealsBoxBounds.top - latestBoxBounds.bottom).value
        assertTrue(
            "$label expected 16dp gap between Latest launches and Best deals, got ${gapBetweenCards}dp",
            abs(gapBetweenCards - 16f) <= 1.5f
        )

        composeRule.onNodeWithText("Best deals").assertIsDisplayed()
        composeRule.onNodeWithTag("best_deals_view_all").assertIsDisplayed()
        composeRule.onNodeWithTag("best_deals_grid").assertIsDisplayed()
        val dealCard0Bounds = composeRule.onNodeWithTag("best_deal_card_0")
            .assertIsDisplayed()
            .assertTextContains("Samsung Galaxy S23 FE")
            .assertTextContains("42% off")
            .assertTextContains("₹34,999")
            .getUnclippedBoundsInRoot()
        assertTrue(
            "$label Best deal card height (${dealCard0Bounds.height}) must match Latest launch (${card0.height})",
            abs(dealCard0Bounds.height.value - card0.height.value) <= 1.5f
        )
        composeRule.onNodeWithTag("best_deal_photo_0", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("best_deal_buy_link_0").assertDoesNotExist()
        composeRule.onNodeWithTag("home_lookup_list")
            .performScrollToNode(hasTestTag("best_deals_updated_at"))
        composeRule.onNodeWithTag("best_deals_updated_at").assertIsDisplayed()
        composeRule.onNodeWithTag("best_deal_card_3").assertIsDisplayed()
        composeRule.onNodeWithTag("best_deal_card_4").assertDoesNotExist()

        // 5. Best phones by price box: 16dp gap below Best deals, chips (default 15K), 4 compact 70dp cards, "View all"
        composeRule.onNodeWithTag("home_lookup_list")
            .performScrollToNode(hasTestTag("best_phones_price_section"))
        composeRule.waitForIdle()
        val dealsBottomForGap = composeRule.onNodeWithTag("best_deals_section").getUnclippedBoundsInRoot()
        val priceBoxBounds = composeRule.onNodeWithTag("best_phones_price_section").getUnclippedBoundsInRoot()
        val gapDealsToPrice = (priceBoxBounds.top - dealsBottomForGap.bottom).value
        assertTrue(
            "$label expected 16dp gap between Best deals and Best phones by price, got ${gapDealsToPrice}dp",
            abs(gapDealsToPrice - 16f) <= 1.5f
        )
        composeRule.onNodeWithText("Best phones by price").assertIsDisplayed()
        composeRule.onNodeWithTag("best_price_view_all").assertIsDisplayed()
        composeRule.onNodeWithTag("price_bracket_chip_10000").assertIsDisplayed()
        composeRule.onNodeWithTag("price_bracket_chip_15000").assertIsDisplayed()
        composeRule.onNodeWithTag("home_lookup_list")
            .performScrollToNode(hasTestTag("best_price_card_3"))
        composeRule.waitForIdle()
        val priceCard0Bounds = composeRule.onNodeWithTag("best_price_card_0")
            .assertIsDisplayed()
            .assertTextContains("Realme P4s Lite")
            .assertTextContains("₹13,999")
            .getUnclippedBoundsInRoot()
        assertTrue(
            "$label Best price card height (${priceCard0Bounds.height}) must match Latest launch (${card0.height})",
            abs(priceCard0Bounds.height.value - card0.height.value) <= 1.5f
        )
        composeRule.onNodeWithTag("best_price_card_3").assertIsDisplayed()
        composeRule.onNodeWithTag("best_price_card_4").assertDoesNotExist()

        // 6. Recent searches: last 6 rows (7th/8th excluded), scrollable fully above nav bar
        composeRule.onNodeWithTag("home_lookup_list")
            .performScrollToNode(hasTestTag("recent_searches_section"))
        composeRule.onNodeWithTag("home_lookup_list").performTouchInput { swipeUp() }
        composeRule.onNodeWithTag("home_lookup_list")
            .performScrollToNode(hasTestTag("recent_search_row_5"))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Recent searches").assertIsDisplayed()
        composeRule.onNodeWithTag("clear_recent_searches_button").assertIsDisplayed()
        composeRule.onNodeWithTag("recent_search_row_0").assertIsDisplayed()
        composeRule.onNodeWithTag("recent_search_row_5").assertIsDisplayed()
        composeRule.onNodeWithTag("recent_search_row_6").assertDoesNotExist()

        val lastRowBounds = composeRule.onNodeWithTag("recent_search_row_5").getUnclippedBoundsInRoot()
        val safeBottom = (heightDp - navBarBottomDp).dp
        assertTrue(
            "$label last recent search row bottom (${lastRowBounds.bottom}) must stay above safeBottom ($safeBottom)",
            lastRowBounds.bottom <= safeBottom + 1.dp
        )

        // 7. Actions work across Search, Latest launches, Best deals, Best phones by price & View all
        composeRule.onNodeWithTag("recent_search_row_0").performClick()
        assertEquals("Samsung Galaxy A54", tappedRecent)
        composeRule.onNodeWithTag("clear_recent_searches_button").performClick()
        assertTrue("$label Clear action not triggered", clearedAll)

        composeRule.onNodeWithTag("home_lookup_list")
            .performScrollToNode(hasTestTag("home_search_label_row"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("search_button").performClick()
        assertEquals("Samsung A54", searchedQuery)

        composeRule.onNodeWithTag("home_lookup_list")
            .performScrollToNode(hasTestTag("latest_launch_chip_0"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("latest_launch_chip_0").performClick()
        assertEquals("Lava Bold N4 Pro", tappedLatest)

        composeRule.onNodeWithTag("latest_launches_view_all").performClick()
        assertTrue("$label Latest launches View all not triggered", viewAllLatestClicked)

        composeRule.onNodeWithTag("home_lookup_list")
            .performScrollToNode(hasTestTag("best_deal_card_0"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("best_deal_card_0").performClick()
        assertEquals("Samsung Galaxy S23 FE", tappedDealDetails?.modelName)

        composeRule.onNodeWithTag("best_deals_view_all").performClick()
        assertTrue("$label Best deals View all not triggered", viewAllDealsClicked)

        composeRule.onNodeWithTag("home_lookup_list")
            .performScrollToNode(hasTestTag("best_phones_price_section"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("price_bracket_chip_10000").performClick()
        assertEquals(PriceBracketOption.UNDER_10K, selectedBracket)
        composeRule.onNodeWithTag("home_lookup_list")
            .performScrollToNode(hasTestTag("best_price_card_0"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("best_price_card_0").performClick()
        assertEquals("Realme P4s Lite", tappedPricePhone?.modelName)
        composeRule.onNodeWithTag("best_price_view_all").performClick()
        assertTrue("$label Best phones by price View all not triggered", viewAllPriceClicked)
    }

    @Test
    fun smallScreen_320x640_threeButtonNav_scrollsAndRespectsInsets() {
        verifyHomeScreenOnViewport("small_320x640_3btn", 320, 640, statusBarTopDp = 28, navBarBottomDp = 48)
    }

    @Test
    fun normalScreen_360x800_gestureNav() {
        verifyHomeScreenOnViewport("normal_360x800_gesture", 360, 800, statusBarTopDp = 32, navBarBottomDp = 24)
    }

    @Test
    fun tallScreen_412x915_threeButtonNav() {
        verifyHomeScreenOnViewport("tall_412x915_3btn", 412, 915, statusBarTopDp = 36, navBarBottomDp = 48)
    }

    @Test
    fun emptyRecentSearches_emptyLaunches_andEmptyDeals_areHidden() {
        composeRule.setContent {
            MyApplicationTheme(themeMode = AppThemeMode.PRO_DARK.key) {
                HomeLookupSearchScreen(
                    query = "",
                    onQueryChange = {},
                    onSearch = {},
                    latestLaunches = emptyList(),
                    bestDeals = emptyList(),
                    recentSearches = emptyList()
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Enter the phone model").assertIsDisplayed()
        composeRule.onNodeWithTag("home_search_input_card").assertIsDisplayed()
        composeRule.onNodeWithTag("search_button").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_search_button").assertIsDisplayed()
        composeRule.onNodeWithTag("clear_search_query").assertDoesNotExist()
        composeRule.onNodeWithTag("latest_launches_section").assertDoesNotExist()
        composeRule.onNodeWithTag("best_deals_section").assertDoesNotExist()
        composeRule.onNodeWithTag("recent_searches_section").assertDoesNotExist()
    }

    @Test
    fun autocompleteDropdown_worksInsideHomeLookupScreen() {
        var selectedModel: String? = null
        val suggestions = listOf(
            AutocompletePhoneItem(
                modelKey = "motorolag34",
                model = "Motorola G34",
                brand = "Motorola",
                imageUrl = ""
            ),
            AutocompletePhoneItem(
                modelKey = "motorolag34power",
                model = "Motorola G34 Power",
                brand = "Motorola",
                imageUrl = ""
            )
        )

        composeRule.setContent {
            MyApplicationTheme(themeMode = AppThemeMode.PRO_DARK.key) {
                Box(modifier = Modifier.size(360.dp, 800.dp)) {
                    HomeLookupSearchScreen(
                        query = "motog3",
                        onQueryChange = {},
                        onSearch = {},
                        showAutocompleteDropdown = true,
                        autocompleteSuggestions = suggestions,
                        onAutocompleteSelect = { selectedModel = it.model },
                        latestLaunches = sampleLaunches,
                        recentSearches = sampleRecents
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("autocomplete_dropdown_card").assertIsDisplayed()
        composeRule.onNodeWithTag("autocomplete_item_0").assertIsDisplayed().performClick()
        assertEquals("Motorola G34", selectedModel)
    }
}
