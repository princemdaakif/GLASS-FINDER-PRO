package com.glassfinderpro.aakif

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.unit.Density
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
        LatestLaunchPhone("Vivo X500", "26 Nov, 2026", 20783L)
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
        BestPricePhone("Realme P4s Lite", "₹13,999", 13_999, "Amazon", "", "https://gadgets.beebom.com/mobile/realme-p4s-lite"),
        BestPricePhone("Oppo K14 Lite", "₹14,499", 14_499, "Flipkart", "", "https://gadgets.beebom.com/mobile/oppo-k14-lite"),
        BestPricePhone("Lava Bold N4 Pro 5G", "₹14,999", 14_999, "Amazon", "", "https://gadgets.beebom.com/mobile/lava-bold-n4-pro"),
        BestPricePhone("Vivo T5e", "₹13,999", 13_999, "Flipkart", "", "https://gadgets.beebom.com/mobile/vivo-t5e"),
        BestPricePhone("Fifth Price Phone Hidden", "₹12,999", 12_999, "Amazon", "", "https://gadgets.beebom.com/mobile/fifth-price")
    )

    private val sampleRecents = listOf(
        RecentSearch("Samsung Galaxy A54", 6000L),
        RecentSearch("Vivo T5", 5000L),
        RecentSearch("Motorola G34", 4000L),
        RecentSearch("Redmi Note 13 Pro", 3000L),
        RecentSearch("Fifth Hidden Model", 2000L),
        RecentSearch("Sixth Hidden Model", 1000L)
    )

    private fun verifyHomeScreenOnViewport(
        label: String,
        widthDp: Int,
        heightDp: Int,
        statusBarTopDp: Int,
        navBarBottomDp: Int,
        fontScale: Float = 1.0f
    ) {
        var searchedQuery: String? = null
        var clearedAll = false
        var tappedRecent: String? = null
        var tappedLatest: String? = null
        var tappedDealDetails: BestDealPhone? = null
        var tappedPricePhone: BestPricePhone? = null
        var selectedBracket: PriceBracketOption? = null
        var viewAllTabClicked: PhoneUpdatesTab? = null
        val openedTabs = mutableListOf<PhoneUpdatesTab>()

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = fontScale)
            ) {
                MyApplicationTheme(themeMode = AppThemeMode.PRO_DARK.key) {
                    var query by remember { mutableStateOf("Samsung A54") }
                    var activeTab by remember { mutableStateOf(PhoneUpdatesTab.LAUNCHES) }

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
                                showPhoneUpdatesSection = true,
                                selectedPhoneUpdatesTab = activeTab,
                                onSelectPhoneUpdatesTab = { tab ->
                                    activeTab = tab
                                    openedTabs.add(tab)
                                },
                                latestLaunches = sampleLaunches,
                                onLatestLaunchClick = { tappedLatest = it },
                                bestDeals = sampleDeals,
                                bestDealsFetchedAtMs = 1_797_150_000_000L,
                                onBestDealClick = { tappedDealDetails = it },
                                selectedPriceBracket = PriceBracketOption.DEFAULT,
                                bestPhonesByPrice = samplePricePhones,
                                bestPhonesByPriceFetchedAtMs = 1_797_150_000_000L,
                                onSelectPriceBracket = { selectedBracket = it },
                                onBestPricePhoneClick = { tappedPricePhone = it },
                                onViewAllPhoneUpdates = { viewAllTabClicked = it },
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

        // 2. Main Search Hero: "Find tempered glass" + ~58dp search box + larger mic & clear + ~56dp "Find glass" + clear space above/below
        composeRule.onNodeWithText("Find tempered glass").assertIsDisplayed()
        composeRule.onNodeWithText("Find glass").assertIsDisplayed()

        val headingBounds = composeRule.onNodeWithTag("home_search_heading").assertIsDisplayed().getUnclippedBoundsInRoot()
        val inputBounds = composeRule.onNodeWithTag("home_search_input_card").assertIsDisplayed().getUnclippedBoundsInRoot()
        val searchBtnBounds = composeRule.onNodeWithTag("search_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val micBounds = composeRule.onNodeWithTag("voice_search_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val clearBounds = composeRule.onNodeWithTag("clear_search_query").assertIsDisplayed().getUnclippedBoundsInRoot()

        assertTrue("$label clear space above heading required (>=20dp)", (headingBounds.top - topBar.bottom) >= 20.dp)
        assertTrue("$label mic touch target must be >=48dp", micBounds.height >= 48.dp && micBounds.width >= 48.dp)
        assertTrue("$label clear touch target must be >=48dp", clearBounds.height >= 48.dp && clearBounds.width >= 48.dp)
        if (fontScale <= 1.05f) {
            assertTrue("$label input height expected ~58dp, got ${inputBounds.height}", inputBounds.height >= 56.dp && inputBounds.height <= 64.dp)
            assertTrue("$label Find glass height expected ~56dp, got ${searchBtnBounds.height}", abs(searchBtnBounds.height.value - 56f) <= 2f)
        } else {
            assertTrue("$label input must expand or stay >=58dp at large fontScale, got ${inputBounds.height}", inputBounds.height >= 58.dp)
            assertTrue("$label Find glass must expand or stay >=56dp at large fontScale, got ${searchBtnBounds.height}", searchBtnBounds.height >= 56.dp)
        }
        assertTrue(
            "$label Find glass button width (${searchBtnBounds.width}) should match input card width (${inputBounds.width})",
            abs(searchBtnBounds.width.value - inputBounds.width.value) <= 1.5f
        )
        assertTrue("$label heading above input", headingBounds.bottom <= inputBounds.top + eps)
        assertTrue("$label input above Find glass", inputBounds.bottom <= searchBtnBounds.top + eps)
        assertTrue("$label heading overflows width", headingBounds.right <= widthDp.dp + eps)

        // 3. Last 4 searches as quick chips below Search hero (5th/6th hidden)
        composeRule.onNodeWithTag("home_lookup_list")
            .performScrollToNode(hasTestTag("recent_searches_section"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("recent_search_chip_0").assertIsDisplayed().assertTextContains("Samsung Galaxy A54")
        composeRule.onNodeWithTag("recent_search_chip_3").assertIsDisplayed().assertTextContains("Redmi Note 13 Pro")
        composeRule.onNodeWithTag("recent_search_chip_4").assertDoesNotExist()

        // 4. Compact "Phone updates" section below Search hero
        composeRule.onNodeWithTag("home_lookup_list")
            .performScrollToNode(hasTestTag("phone_updates_section"))
        composeRule.waitForIdle()
        val searchHeroBounds = composeRule.onNodeWithTag("home_search_hero").getUnclippedBoundsInRoot()
        val updatesSectionBounds = composeRule.onNodeWithTag("phone_updates_section").getUnclippedBoundsInRoot()
        assertTrue(
            "$label phone updates should sit below search hero (gap=${updatesSectionBounds.top - searchHeroBounds.bottom})",
            updatesSectionBounds.top >= searchHeroBounds.bottom - eps
        )

        composeRule.onNodeWithText("Phone updates").assertIsDisplayed()
        composeRule.onNodeWithTag("phone_updates_view_all").assertIsDisplayed()
        composeRule.onNodeWithTag("phone_updates_tab_launches").assertIsDisplayed()
        composeRule.onNodeWithTag("phone_updates_tab_deals").assertIsDisplayed()
        composeRule.onNodeWithTag("phone_updates_tab_by_price").assertIsDisplayed()
        composeRule.onNodeWithTag("best_price_chips_row").assertDoesNotExist()

        // Tab 1: Launches shows 4 compact rows (~68dp height at 1.0x, 40dp photo, single column)
        composeRule.onNodeWithTag("home_lookup_list")
            .performScrollToNode(hasTestTag("latest_launch_chip_3"))
        composeRule.waitForIdle()
        val launch0 = composeRule.onNodeWithTag("latest_launch_chip_0").assertIsDisplayed().getUnclippedBoundsInRoot()
        val launch1 = composeRule.onNodeWithTag("latest_launch_chip_1").assertIsDisplayed().getUnclippedBoundsInRoot()
        val photo0 = composeRule.onNodeWithTag("latest_launch_photo_0", useUnmergedTree = true).assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("$label launches must stack cleanly without overlap", launch0.bottom <= launch1.top + eps)
        assertTrue("$label thumbnail expected ~40dp, got ${photo0.width}", abs(photo0.width.value - 40f) <= 2f)
        if (fontScale <= 1.05f) {
            assertTrue("$label compact item expected ~66-76dp, got ${launch0.height}", launch0.height >= 66.dp && launch0.height <= 80.dp)
        } else {
            assertTrue("$label compact item must remain readable >=66dp at large fontScale", launch0.height >= 66.dp)
        }
        composeRule.onNodeWithTag("latest_launch_chip_4").assertDoesNotExist()
        composeRule.onNodeWithTag("phone_updates_view_all").performClick()
        assertEquals(PhoneUpdatesTab.LAUNCHES, viewAllTabClicked)

        composeRule.onNodeWithTag("latest_launch_chip_0").performClick()
        assertEquals("Lava Bold N4 Pro", tappedLatest)

        // Tab 2: Deals (no price chips shown, 4 items, tapping opens details)
        composeRule.onNodeWithTag("home_lookup_list")
            .performScrollToNode(hasTestTag("phone_updates_tabs_row"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("phone_updates_tab_deals").performClick()
        composeRule.waitForIdle()
        assertTrue(openedTabs.contains(PhoneUpdatesTab.DEALS))
        composeRule.onNodeWithTag("best_price_chips_row").assertDoesNotExist()
        composeRule.onNodeWithTag("home_lookup_list")
            .performScrollToNode(hasTestTag("best_deal_card_3"))
        composeRule.waitForIdle()
        val deal0 = composeRule.onNodeWithTag("best_deal_card_0")
            .assertIsDisplayed()
            .assertTextContains("Samsung Galaxy S23 FE")
            .assertTextContains("42% off")
            .getUnclippedBoundsInRoot()
        if (fontScale <= 1.05f) {
            assertTrue("$label deal compact item expected ~66-80dp, got ${deal0.height}", deal0.height >= 66.dp && deal0.height <= 80.dp)
        }
        composeRule.onNodeWithTag("best_deal_card_4").assertDoesNotExist()
        composeRule.onNodeWithTag("best_deal_card_0").performClick()
        assertEquals("Samsung Galaxy S23 FE", tappedDealDetails?.modelName)
        composeRule.onNodeWithTag("phone_updates_view_all").performClick()
        assertEquals(PhoneUpdatesTab.DEALS, viewAllTabClicked)

        // Tab 3: By price (smaller price chips appear ONLY here)
        composeRule.onNodeWithTag("home_lookup_list")
            .performScrollToNode(hasTestTag("phone_updates_tabs_row"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("phone_updates_tab_by_price").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("best_price_chips_row").assertIsDisplayed()
        composeRule.onNodeWithTag("price_bracket_chip_10000").assertIsDisplayed().performClick()
        assertEquals(PriceBracketOption.UNDER_10K, selectedBracket)
        composeRule.onNodeWithTag("home_lookup_list")
            .performScrollToNode(hasTestTag("best_price_card_3"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("best_price_card_0").assertIsDisplayed().performClick()
        assertEquals("Realme P4s Lite", tappedPricePhone?.modelName)
        composeRule.onNodeWithTag("best_price_card_4").assertDoesNotExist()
        composeRule.onNodeWithTag("phone_updates_view_all").performClick()
        assertEquals(PhoneUpdatesTab.BY_PRICE, viewAllTabClicked)

        // Ensure bottom scrollable above navigation bar insets
        composeRule.onNodeWithTag("home_lookup_list").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        val lastCardBounds = composeRule.onNodeWithTag("best_price_updated_at").assertIsDisplayed().getUnclippedBoundsInRoot()
        val safeBottom = (heightDp - navBarBottomDp).dp
        assertTrue(
            "$label bottom content (${lastCardBounds.bottom}) must clear nav bar ($safeBottom)",
            lastCardBounds.bottom <= safeBottom + 2.dp
        )

        // Verify Search CTA & Recent actions
        composeRule.onNodeWithTag("home_lookup_list")
            .performScrollToNode(hasTestTag("home_search_heading"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("search_button").performClick()
        assertEquals("Samsung A54", searchedQuery)
        composeRule.onNodeWithTag("recent_search_chip_0").assertIsDisplayed().performClick()
        assertEquals("Samsung Galaxy A54", tappedRecent)
        composeRule.onNodeWithTag("clear_recent_searches_button").performClick()
        assertTrue("$label Clear action not triggered", clearedAll)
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
    fun largeFontScale_smallScreen_320x640_staysReadable() {
        verifyHomeScreenOnViewport("small_320x640_largeFont", 320, 640, statusBarTopDp = 28, navBarBottomDp = 48, fontScale = 1.45f)
    }

    @Test
    fun largeFontScale_normalScreen_360x800_staysReadable() {
        verifyHomeScreenOnViewport("normal_360x800_largeFont", 360, 800, statusBarTopDp = 32, navBarBottomDp = 24, fontScale = 1.45f)
    }

    @Test
    fun largeFontScale_tallScreen_412x915_staysReadable() {
        verifyHomeScreenOnViewport("tall_412x915_largeFont", 412, 915, statusBarTopDp = 36, navBarBottomDp = 48, fontScale = 1.45f)
    }

    @Test
    fun emptyRecentSearches_andSkeletonLoadingState_behaveCleanly() {
        composeRule.setContent {
            MyApplicationTheme(themeMode = AppThemeMode.PRO_DARK.key) {
                Box(modifier = Modifier.size(360.dp, 800.dp)) {
                    HomeLookupSearchScreen(
                        query = "",
                        onQueryChange = {},
                        onSearch = {},
                        isLatestLaunchesLoading = true,
                        latestLaunches = emptyList(),
                        bestDeals = emptyList(),
                        recentSearches = emptyList()
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Find tempered glass").assertIsDisplayed()
        composeRule.onNodeWithText("Find glass").assertIsDisplayed()
        composeRule.onNodeWithTag("home_search_input_card").assertIsDisplayed()
        composeRule.onNodeWithTag("search_button").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_search_button").assertIsDisplayed()
        composeRule.onNodeWithTag("clear_search_query").assertDoesNotExist()
        composeRule.onNodeWithTag("recent_searches_section").assertDoesNotExist()
        composeRule.onNodeWithTag("phone_updates_section").assertIsDisplayed()
        composeRule.onNodeWithTag("phone_updates_skeleton_grid").assertIsDisplayed()
        composeRule.onNodeWithTag("phone_updates_view_all").assertDoesNotExist()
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
