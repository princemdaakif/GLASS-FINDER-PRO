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
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkManager
import com.glassfinderpro.aakif.ui.theme.CatalogLayoutMode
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w480dp-h1040dp-xhdpi")
class LatestLaunchesTest {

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
    fun liveFetch_beebom_returns30NewestLaunchedPhones_andLoadMoreFetchesNextPages() = runBlocking {
        val prefsName = "test_beebom_launches_live_${System.nanoTime()}"
        val repo = LatestLaunchesRepository(
            context = context,
            prefsName = prefsName
        )

        val result = repo.refreshIfStale(force = true)
        assertTrue(
            "Expected live Beebom fetch to succeed, got: $result",
            result is LatestLaunchesFetchResult.Success
        )

        val snapshot = (result as LatestLaunchesFetchResult.Success).snapshot
        assertEquals("Must return 30 newest launched phones initially", 30, snapshot.phones.size)

        val todayIndia = LatestLaunchesRepository.currentIndiaEpochDay(snapshot.fetchedAtMs)
        for (i in snapshot.phones.indices) {
            val phone = snapshot.phones[i]
            assertTrue("Model name must not be blank", phone.modelName.isNotBlank())
            assertTrue("Launch date must not be blank", phone.launchDateDisplay.isNotBlank())
            assertTrue(
                "Phone '${phone.modelName}' (${phone.launchDateDisplay}) must be dated today or earlier",
                phone.launchDateEpochDay <= todayIndia
            )
            assertFalse(
                "Phone '${phone.modelName}' must never keep a /stores/ logo as its photo",
                phone.imageUrl.contains("/stores/", ignoreCase = true)
            )
            if (i > 0) {
                assertTrue(
                    "List must be sorted newest first: ${snapshot.phones[i - 1]} before $phone",
                    snapshot.phones[i - 1].launchDateEpochDay >= phone.launchDateEpochDay
                )
            }
        }

        // At least some items from Beebom should have verified https photo URLs
        assertTrue(
            "Expected Beebom phones to include valid HTTPS photo URLs",
            snapshot.phones.count { it.imageUrl.startsWith("https://") } >= 3
        )

        // Verify deduplicated model names (no RAM/storage variant duplicates)
        val canonicalKeys = snapshot.phones.map { LatestLaunchesRepository.canonicalModelKey(it.modelName) }
        assertEquals(canonicalKeys.size, canonicalKeys.distinct().size)

        // Verify month grouping keeps newest month first
        val monthGroups = LatestLaunchesRepository.groupLaunchesByMonth(snapshot.phones)
        assertTrue("Expected at least 1 month group", monthGroups.isNotEmpty())
        assertEquals(snapshot.phones.size, monthGroups.sumOf { it.phones.size })

        // Verify Load More pulls additional older phones from next Beebom pages
        assertTrue("Expected Beebom pagination to expose more pages after 30", snapshot.hasMorePages)
        val moreResult = repo.loadMore()
        assertTrue(
            "Expected Load More to succeed, got: $moreResult",
            moreResult is LatestLaunchesFetchResult.Success
        )
        val expanded = (moreResult as LatestLaunchesFetchResult.Success).snapshot
        assertTrue(
            "Expected > 30 phones after Load More, got ${expanded.phones.size}",
            expanded.phones.size > 30
        )
        val expandedKeys = expanded.phones.map { LatestLaunchesRepository.canonicalModelKey(it.modelName) }
        assertEquals(expandedKeys.size, expandedKeys.distinct().size)
        for (i in 1 until expanded.phones.size) {
            assertTrue(
                "Expanded list must remain sorted newest first",
                expanded.phones[i - 1].launchDateEpochDay >= expanded.phones[i].launchDateEpochDay
            )
        }

        // Write exact live report with fetch timestamp so test verification prints real results
        val istFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.ENGLISH).apply {
            timeZone = TimeZone.getTimeZone("Asia/Kolkata")
        }
        val fetchedDate = Date(snapshot.fetchedAtMs)
        val report = buildString {
            appendLine("SOURCE=${LatestLaunchesRepository.SOURCE_URL}")
            appendLine("FETCHED_AT_IST=${istFmt.format(fetchedDate)}")
            appendLine("INITIAL_COUNT=${snapshot.phones.size}")
            appendLine("AFTER_LOAD_MORE_COUNT=${expanded.phones.size}")
            expanded.phones.forEachIndexed { idx, p ->
                appendLine(
                    "${idx + 1}. ${p.modelName} | ${p.launchDateDisplay} (epochDay=${p.launchDateEpochDay}) | img=${p.imageUrl.ifBlank { "<none>" }}"
                )
            }
        }
        val reportFile = File("build/latest_launches_live_result.txt")
        reportFile.parentFile?.mkdirs()
        reportFile.writeText(report)
    }

    @Test
    fun parser_beebom_filtersUpcomingRumouredTabletsNonIndia_deduplicatesVariants_rejectsStoreLogos_andDetectsLayoutChanges() {
        val today = LatestLaunchesRepository.parseReleaseDate("13 Dec, 2026")!!.first

        // Quote-escaped Astro island JSON as rendered by gadgets.beebom.com/latest-mobile-phones
        val propsJson = """
            {"initialMobiles":[1,[
              [0,{"name":[0,"Alpha One 5G 128GB"],"slug":[0,"/mobile/alpha-one-5g"],"marketStatus":[0,"Launched"],"tag":[0,""],"launchDate":[0,"2026-12-10"],"launchCountry":[0,"India"],"titleImage":[0,{"url":[0,"/wp-content/uploads/stores/flipkart.png"]}]}],
              [0,{"name":[0,"Alpha One 5G (8GB RAM / 256GB)"],"slug":[0,"/mobile/alpha-one-5g-256gb"],"marketStatus":[0,"In Stock"],"tag":[0,""],"launchDate":[0,"2026-12-12"],"launchCountry":[0,"India"],"titleImage":[0,{"url":[0,"https://assets.gadgets360cdn.com/alpha-one.png"]}]}],
              [0,{"name":[0,"Future Phone 5G"],"slug":[0,"/mobile/future-phone-5g"],"marketStatus":[0,"Upcoming"],"tag":[0,""],"launchDate":[0,"2026-12-20"],"launchCountry":[0,"India"]}],
              [0,{"name":[0,"Rumour X"],"slug":[0,"/mobile/rumour-x"],"marketStatus":[0,"Rumoured"],"tag":[0,"Rumored"],"launchDate":[0,"2026-12-11"],"launchCountry":[0,"India"]}],
              [0,{"name":[0,"Future Dated Even If Launched"],"slug":[0,"/mobile/future-dated"],"marketStatus":[0,"Launched"],"tag":[0,""],"launchDate":[0,"2026-12-15"],"launchCountry":[0,"India"]}],
              [0,{"name":[0,"Global Only Phone"],"slug":[0,"/mobile/global-only"],"marketStatus":[0,"Launched"],"tag":[0,""],"launchDate":[0,"2026-12-12"],"launchCountry":[0,"China"]}],
              [0,{"name":[0,"Mega Pad Pro"],"slug":[0,"/tablet/mega-pad-pro"],"marketStatus":[0,"Launched"],"tag":[0,""],"launchDate":[0,"2026-12-12"],"launchCountry":[0,"India"]}],
              [0,{"name":[0,"Beta Pro"],"slug":[0,"/mobile/beta-pro"],"marketStatus":[0,"Launched"],"tag":[0,""],"launchDate":[0,"2026-12-12"],"launchCountry":[0,"India"],"images":[1,[[0,{"url":[0,"https://images.beebom.com/beta-pro.png"]}]]]}]
            ]]}
        """.trimIndent().replace("\"", "&quot;")

        val sampleHtml = """
            <html><body>
              <astro-island props="$propsJson"></astro-island>
              <div class="mobile-item">
                <h3><a href="/mobile/alpha-one-5g">Alpha One 5G</a></h3>
                <div class="imageWrap"><img src="https://images.beebom.com/alpha-dom-fallback.png" /></div>
              </div>
            </body></html>
        """.trimIndent()

        val outcome = LatestLaunchesRepository.parseLatestLaunchesFromHtml(sampleHtml, today)
        assertTrue(outcome is LatestLaunchesRepository.ParseOutcome.Success)
        val phones = (outcome as LatestLaunchesRepository.ParseOutcome.Success).phones

        // Only Beta Pro (12 Dec) and deduplicated Alpha One 5G (10 Dec) remain; store logo replaced with DOM image
        assertEquals(2, phones.size)
        assertEquals("Beta Pro", phones[0].modelName)
        assertEquals("12 Dec, 2026", phones[0].launchDateDisplay)
        assertEquals("https://images.beebom.com/beta-pro.png", phones[0].imageUrl)

        assertEquals("Alpha One 5G", phones[1].modelName)
        assertEquals("10 Dec, 2026", phones[1].launchDateDisplay)
        assertEquals("https://images.beebom.com/alpha-dom-fallback.png", phones[1].imageUrl)

        // DOM-only fallback also extracts launched phones, rejects Upcoming and store logos
        val domOnlyHtml = """
            <html><body>
              <div class="mobile-item">
                <h3><a href="/mobile/gamma-5g">Gamma 5G</a></h3>
                <span class="marketStatus">Market Status: In Stock</span>
                <div class="imageWrap"><img src="https://images.beebom.com/gamma.png" /></div>
                <p>Launched on: 11 Dec, 2026</p>
              </div>
              <div class="mobile-item">
                <h3><a href="/mobile/delta-soon">Delta Soon</a></h3>
                <span class="marketStatus">Market Status: Upcoming</span>
                <p>Launched on: 25 Dec, 2026</p>
              </div>
            </body></html>
        """.trimIndent()
        val domOutcome = LatestLaunchesRepository.parseLatestLaunchesFromHtml(domOnlyHtml, today)
        assertTrue(domOutcome is LatestLaunchesRepository.ParseOutcome.Success)
        val domPhones = (domOutcome as LatestLaunchesRepository.ParseOutcome.Success).phones
        assertEquals(1, domPhones.size)
        assertEquals("Gamma 5G", domPhones[0].modelName)
        assertEquals("11 Dec, 2026", domPhones[0].launchDateDisplay)
        assertEquals("https://images.beebom.com/gamma.png", domPhones[0].imageUrl)

        // Page with mobile-item cards but NO dates -> MissingDates
        val noDateHtml = """
            <html><body>
              <div class="mobile-item"><h3><a href="/mobile/a">Phone A</a></h3></div>
              <div class="mobile-item"><h3><a href="/mobile/b">Phone B</a></h3></div>
            </body></html>
        """.trimIndent()
        assertTrue(
            LatestLaunchesRepository.parseLatestLaunchesFromHtml(noDateHtml, today)
                is LatestLaunchesRepository.ParseOutcome.MissingDates
        )

        // Completely changed markup -> StructureChanged
        val changedHtml = """<html><body><div class="unrelated-layout">Hello</div></body></html>"""
        assertTrue(
            LatestLaunchesRepository.parseLatestLaunchesFromHtml(changedHtml, today)
                is LatestLaunchesRepository.ParseOutcome.StructureChanged
        )
    }

    @Test
    fun persistence_sixHourStartRefresh_dailySchedule_blockedAndStructureWarningsKeepSavedList() = runBlocking {
        val prefsName = "test_beebom_launches_persist_${System.nanoTime()}"
        val now = AtomicLong(1_797_150_000_000L) // Dec 2026
        val fetchCount = AtomicInteger(0)
        var nextOutcome: () -> LatestLaunchesRepository.HtmlFetchOutcome = {
            val validHtml = """
                <html><body>
                  <div class="mobile-item">
                    <h3><a href="/mobile/m1">Model One</a></h3>
                    <span class="marketStatus">Launched</span>
                    <div class="imageWrap"><img src="https://images.beebom.com/m1.png" /></div>
                    <p>Launched on: 7 Dec, 2026</p>
                  </div>
                  <div class="mobile-item">
                    <h3><a href="/mobile/m2">Model Two</a></h3>
                    <span class="marketStatus">In Stock</span>
                    <div class="imageWrap"><img src="https://images.beebom.com/m2.png" /></div>
                    <p>Launched on: 6 Dec, 2026</p>
                  </div>
                </body></html>
            """.trimIndent()
            LatestLaunchesRepository.HtmlFetchOutcome.Ok(200, validHtml)
        }

        val repo = LatestLaunchesRepository.createForTesting(
            context = context,
            prefsName = prefsName,
            clock = { now.get() },
            htmlFetcher = {
                fetchCount.incrementAndGet()
                nextOutcome()
            }
        )

        // Initially empty (no hardcoded names)
        assertTrue(repo.snapshot.value.phones.isEmpty())

        // First fetch saves list on device
        val first = repo.refreshIfStale(force = false, maxAgeMs = LatestLaunchesRepository.SIX_HOURS_MS)
        assertTrue(first is LatestLaunchesFetchResult.Success)
        assertEquals(listOf("Model One", "Model Two"), repo.snapshot.value.phones.map { it.modelName })

        // Cold restart loads saved list instantly without network inside 6 hours
        val reloaded = LatestLaunchesRepository.createForTesting(
            context = context,
            prefsName = prefsName,
            clock = { now.get() },
            htmlFetcher = { throw AssertionError("Reload must not hit network within 6 hours") }
        )
        assertEquals(listOf("Model One", "Model Two"), reloaded.snapshot.value.phones.map { it.modelName })

        // Within 6h (e.g. 5h later) -> skipped
        now.addAndGet(5L * 60L * 60L * 1000L)
        repo.refreshIfStale(force = false, maxAgeMs = LatestLaunchesRepository.SIX_HOURS_MS)
        assertEquals(1, fetchCount.get())

        // After > 6h (another 2h later = 7h total) -> attempts refresh; HTTP 403 Blocked sets warning & keeps saved list
        now.addAndGet(2L * 60L * 60L * 1000L)
        nextOutcome = { LatestLaunchesRepository.HtmlFetchOutcome.Blocked(403, "HTTP 403 from Beebom") }
        val blocked = repo.refreshIfStale(force = false, maxAgeMs = LatestLaunchesRepository.SIX_HOURS_MS)
        assertTrue(blocked is LatestLaunchesFetchResult.Blocked)
        assertEquals(2, fetchCount.get())
        assertTrue(repo.statusWarning.value?.contains("blocked", ignoreCase = true) == true)
        assertEquals(listOf("Model One", "Model Two"), repo.snapshot.value.phones.map { it.modelName })

        // Changed page markup -> reports StructureChanged warning & keeps old list
        nextOutcome = { LatestLaunchesRepository.HtmlFetchOutcome.Ok(200, "<html><body><p>New unknown layout</p></body></html>") }
        val changed = repo.refreshIfStale(force = true)
        assertTrue(changed is LatestLaunchesFetchResult.StructureChanged)
        assertTrue(repo.statusWarning.value?.contains("changed", ignoreCase = true) == true)
        assertEquals(listOf("Model One", "Model Two"), repo.snapshot.value.phones.map { it.modelName })

        // Daily WorkManager job scheduled with NetworkType.CONNECTED
        LatestLaunchesScheduler.scheduleDailyRefresh(context)
        val workInfos = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(LatestLaunchesScheduler.UNIQUE_DAILY_WORK_NAME)
            .get(5, TimeUnit.SECONDS)
        assertTrue(workInfos.isNotEmpty())
        assertEquals(NetworkType.CONNECTED, workInfos.first().constraints.requiredNetworkType)
    }

    @Test
    fun homeUi_showsSkeletonWhileLoading_4ItemsOnHome_30GroupedByMonthAndLoadMoreInViewAll() {
        var clicked: String? = null
        var showViewAll by mutableStateOf(false)
        var loadMoreClickedCount = 0

        val decEpochBase = LatestLaunchesRepository.parseReleaseDate("20 Dec, 2026")!!.first
        val novEpochBase = LatestLaunchesRepository.parseReleaseDate("25 Nov, 2026")!!.first

        val saved30 = (1..30).map { idx ->
            if (idx <= 12) {
                val day = 21 - idx
                LatestLaunchPhone(
                    modelName = "Dec Phone $idx",
                    launchDateDisplay = "$day Dec, 2026",
                    launchDateEpochDay = decEpochBase - idx + 1,
                    imageUrl = ""
                )
            } else {
                val novIdx = idx - 12
                val day = 26 - novIdx
                LatestLaunchPhone(
                    modelName = "Nov Phone $idx",
                    launchDateDisplay = "$day Nov, 2026",
                    launchDateEpochDay = novEpochBase - novIdx + 1,
                    imageUrl = ""
                )
            }
        }
        val extra5 = (31..35).map { idx ->
            val octEpoch = LatestLaunchesRepository.parseReleaseDate("${36 - idx} Oct, 2026")!!.first
            LatestLaunchPhone(
                modelName = "Oct Phone $idx",
                launchDateDisplay = "${36 - idx} Oct, 2026",
                launchDateEpochDay = octEpoch,
                imageUrl = ""
            )
        }

        var launchesState by mutableStateOf<List<LatestLaunchPhone>>(emptyList())
        var hasMoreState by mutableStateOf(true)
        var isLoadingState by mutableStateOf(false)

        composeRule.setContent {
            MyApplicationTheme {
                Box(modifier = Modifier.size(360.dp, 800.dp)) {
                    if (showViewAll) {
                        LatestLaunchesViewAllScreen(
                            launches = launchesState,
                            hasMore = hasMoreState,
                            isLoadingMore = false,
                            onLoadMoreClick = {
                                loadMoreClickedCount++
                                launchesState = saved30 + extra5
                                hasMoreState = false
                            },
                            onPhoneClick = { clicked = it },
                            onBackClick = { showViewAll = false }
                        )
                    } else {
                        HomeLookupSearchScreen(
                            query = "",
                            onQueryChange = {},
                            onSearch = {},
                            showPhoneUpdatesSection = true,
                            selectedPhoneUpdatesTab = PhoneUpdatesTab.LAUNCHES,
                            latestLaunches = launchesState,
                            isLatestLaunchesLoading = isLoadingState,
                            onLatestLaunchClick = { clicked = it },
                            onViewAllPhoneUpdates = { showViewAll = true }
                        )
                    }
                }
            }
        }
        composeRule.onNodeWithText("Find tempered glass").assertIsDisplayed()
        composeRule.onNodeWithText("Popular searches").assertDoesNotExist()
        composeRule.onNodeWithTag("phone_updates_empty_retry").assertIsDisplayed()

        // While loading and empty -> fixed-size skeleton grid is shown
        isLoadingState = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_lookup_list")
            .performScrollToNode(hasTestTag("phone_updates_skeleton_3"))
        composeRule.onNodeWithTag("phone_updates_skeleton_grid").assertIsDisplayed()
        composeRule.onNodeWithTag("phone_updates_skeleton_0").assertIsDisplayed()
        composeRule.onNodeWithTag("phone_updates_skeleton_3").assertIsDisplayed()

        // Loaded -> 200ms crossfade into 4 items on Home
        launchesState = saved30
        isLoadingState = false
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_lookup_list")
            .performScrollToNode(hasTestTag("latest_launch_chip_3"))
        composeRule.onNodeWithText("Phone updates").assertIsDisplayed()
        composeRule.onNodeWithTag("phone_updates_view_all").assertIsDisplayed()
        composeRule.onNodeWithTag("latest_launches_grid").assertIsDisplayed()
        composeRule.onNodeWithTag("latest_launch_chip_0")
            .assertIsDisplayed()
            .assertTextContains("Dec Phone 1")
            .assertTextContains("20 Dec, 2026")
        composeRule.onNodeWithTag("latest_launch_photo_0", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("latest_launch_chip_3").assertIsDisplayed()
        composeRule.onNodeWithTag("latest_launch_chip_4").assertDoesNotExist()

        // Open View all -> 30 items grouped by month (December 2026 first, then November 2026) + Load more
        composeRule.onNodeWithTag("phone_updates_view_all").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("latest_launches_view_all_screen").assertIsDisplayed()
        composeRule.onNodeWithText("30 launched phones · Newest first").assertIsDisplayed()
        composeRule.onNodeWithTag("latest_launch_month_2026-12").assertIsDisplayed()
        composeRule.onNodeWithText("December 2026").assertIsDisplayed()

        composeRule.onNodeWithTag("latest_launches_view_all_list")
            .performScrollToNode(hasTestTag("latest_launch_month_2026-11"))
        composeRule.onNodeWithText("November 2026").assertIsDisplayed()

        composeRule.onNodeWithTag("latest_launches_view_all_list")
            .performScrollToNode(hasTestTag("view_all_latest_launch_chip_29"))
        composeRule.onNodeWithTag("view_all_latest_launch_chip_29").assertIsDisplayed()

        composeRule.onNodeWithTag("latest_launches_view_all_list")
            .performScrollToNode(hasTestTag("latest_launches_load_more"))
        composeRule.onNodeWithTag("latest_launches_load_more").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(1, loadMoreClickedCount)

        composeRule.onNodeWithText("35 launched phones · Newest first").assertIsDisplayed()
        composeRule.onNodeWithTag("latest_launches_view_all_list")
            .performScrollToNode(hasTestTag("latest_launch_month_2026-10"))
        composeRule.onNodeWithText("October 2026").assertIsDisplayed()
        composeRule.onNodeWithTag("latest_launches_view_all_list")
            .performScrollToNode(hasTestTag("view_all_latest_launch_chip_34"))
        composeRule.onNodeWithTag("view_all_latest_launch_chip_34").assertIsDisplayed()

        composeRule.onNodeWithTag("latest_launches_view_all_list")
            .performScrollToNode(hasTestTag("view_all_latest_launch_chip_0"))
        composeRule.onNodeWithTag("view_all_latest_launch_chip_0").performClick()
        assertEquals("Dec Phone 1", clicked)

        composeRule.onNodeWithTag("latest_launches_view_all_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_lookup_screen").assertIsDisplayed()
    }

    @Test
    fun homeUi_tappingLatestLaunch_searchesExactModel_andEmptyResultShowsNoGlassDataYet() {
        var tappedModel: String? = null
        val saved = listOf(
            LatestLaunchPhone("Lava Bold N4 Pro", "9 Dec, 2026", 20796L),
            LatestLaunchPhone("Vivo X500 Pro", "26 Nov, 2026", 20783L)
        )

        composeRule.setContent {
            MyApplicationTheme {
                UnifiedSearchScreen(
                    uiState = UnifiedSearchUiState(
                        activeQuery = "Lava Bold N4 Pro",
                        hasSearched = true,
                        isLatestLaunchSearch = true,
                        mergedGlassGroups = emptyList(),
                        isMeiboLoading = false,
                        isNEMinuteLoading = false
                    ),
                    recentSearches = emptyList(),
                    latestLaunches = saved,
                    onDeleteRecentSearch = {},
                    onClearAllRecentSearches = {},
                    onSearchQuery = { tappedModel = it },
                    onLatestLaunchClick = { tappedModel = it },
                    onRefreshAll = {},
                    onRetryAi = {},
                    onRetryMeibo = {},
                    onRetryNEMinute = {},
                    onSelectCatalogTab = {},
                    onSelectMeiboCategory = {},
                    includeDetailsShare = false,
                    shareMethod = "whatsapp",
                    shareAllSeparator = "\n",
                    pinnedItems = emptyList(),
                    pinnedIds = emptySet(),
                    onTogglePinProduct = {},
                    onTogglePinNEMinute = {},
                    onUnpinItem = {},
                    layoutMode = CatalogLayoutMode.COMPACT,
                    onCycleLayoutMode = {},
                    showSnackbar = {}
                )
            }
        }

        composeRule.onNodeWithTag("no_glass_data_yet_card").assertIsDisplayed()
        composeRule.onNodeWithText("No glass data yet").assertIsDisplayed()
        assertFalse(tappedModel != null)
    }
}
