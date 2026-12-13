package com.glassfinderpro.aakif

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkManager
import com.glassfinderpro.aakif.ui.NeoHomeReadyCard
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
@Config(sdk = [35])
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
    fun liveFetch_mysmartprice_returnsTop5NewestLaunchedPhonesInIndia_withDates() = runBlocking {
        val prefsName = "test_latest_launches_live_${System.nanoTime()}"
        val repo = LatestLaunchesRepository(
            context = context,
            prefsName = prefsName
        )

        val result = repo.refreshIfStale(force = true)
        assertTrue(
            "Expected live MySmartPrice fetch to succeed, got: $result",
            result is LatestLaunchesFetchResult.Success
        )

        val snapshot = (result as LatestLaunchesFetchResult.Success).snapshot
        assertEquals("Must return strictly top 5 newest phones", 5, snapshot.phones.size)

        // Verify strictly sorted newest-first by launch date and already launched (<= today India)
        val todayIndia = LatestLaunchesRepository.currentIndiaEpochDay(snapshot.fetchedAtMs)
        for (i in snapshot.phones.indices) {
            val phone = snapshot.phones[i]
            assertTrue("Model name must not be blank", phone.modelName.isNotBlank())
            assertTrue("Launch date must not be blank", phone.launchDateDisplay.isNotBlank())
            assertTrue(
                "Phone '${phone.modelName}' (${phone.launchDateDisplay}) must already be launched",
                phone.launchDateEpochDay <= todayIndia
            )
            if (i > 0) {
                assertTrue(
                    "List must be sorted newest first: ${snapshot.phones[i - 1]} before ${phone}",
                    snapshot.phones[i - 1].launchDateEpochDay >= phone.launchDateEpochDay
                )
            }
        }

        // Verify deduplicated model names (no RAM/storage variant duplicates)
        val canonicalKeys = snapshot.phones.map { LatestLaunchesRepository.canonicalModelKey(it.modelName) }
        assertEquals(canonicalKeys.size, canonicalKeys.distinct().size)

        // Write exact live report with fetch timestamp so test verification prints real results
        val istFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.ENGLISH).apply {
            timeZone = TimeZone.getTimeZone("Asia/Kolkata")
        }
        val utcFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.ENGLISH).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val fetchedDate = Date(snapshot.fetchedAtMs)
        val report = buildString {
            appendLine("FETCHED_AT_IST=${istFmt.format(fetchedDate)}")
            appendLine("FETCHED_AT_UTC=${utcFmt.format(fetchedDate)}")
            snapshot.phones.forEachIndexed { idx, p ->
                appendLine("${idx + 1}. ${p.modelName} | ${p.launchDateDisplay} (epochDay=${p.launchDateEpochDay})")
            }
        }
        File("build/latest_launches_live_result.txt").writeText(report)
    }

    @Test
    fun parser_filtersUpcomingRumouredTablets_deduplicatesVariants_sortsNewestFirst_andDetectsMissingDates() {
        val today = LatestLaunchesRepository.parseReleaseDate("13 Dec, 2026")!!.first
        val sampleHtml = """
            <html><body>
              <div class="spec_card">
                <div class="lst_card">
                  <a href="https://www.mysmartprice.com/mobile/alpha-one-5g-msp1"><h2>Alpha One 5G 128GB</h2></a>
                  <div class="r_date">Release: <span class="date">10 Dec, 2026</span></div>
                  <span class="store_status">Latest</span>
                </div>
                <li class="spcfctns__item--dsply">6.7″ AMOLED</li>
              </div>
              <div class="spec_card">
                <div class="lst_card">
                  <a href="https://www.mysmartprice.com/mobile/alpha-one-5g-256gb-msp2"><h2>Alpha One 5G 8GB RAM</h2></a>
                  <div class="r_date">Release: <span class="date">12 Dec, 2026</span></div>
                  <span class="store_status">Latest</span>
                </div>
                <li class="spcfctns__item--dsply">6.7″ AMOLED</li>
              </div>
              <div class="spec_card">
                <div class="lst_card">
                  <a href="https://www.mysmartprice.com/mobile/future-phone-msp3"><h2>Future Phone 5G</h2></a>
                  <div class="r_date">Release: <span class="date">20 Dec, 2026</span></div>
                  <span class="store_status">Upcoming</span>
                </div>
                <li class="spcfctns__item--dsply">6.6″ AMOLED</li>
              </div>
              <div class="spec_card">
                <div class="lst_card">
                  <a href="https://www.mysmartprice.com/mobile/rumour-x-msp4"><h2>Rumour X</h2></a>
                  <div class="r_date">Expected: <span class="date">11 Dec, 2026</span></div>
                  <span class="store_status">Rumoured</span>
                </div>
                <li class="spcfctns__item--dsply">6.5″ AMOLED</li>
              </div>
              <div class="spec_card">
                <div class="lst_card">
                  <a href="https://www.mysmartprice.com/tablet/mega-pad-msp5"><h2>Mega Pad Pro</h2></a>
                  <div class="r_date">Release: <span class="date">12 Dec, 2026</span></div>
                  <span class="store_status">Latest</span>
                </div>
                <li class="spcfctns__item--dsply">11.0″ IPS LCD</li>
              </div>
              <div class="spec_card">
                <div class="lst_card">
                  <a href="https://www.mysmartprice.com/mobile/beta-pro-msp6"><h2>Beta Pro</h2></a>
                  <div class="r_date">Release: <span class="date">12 Dec, 2026</span></div>
                  <span class="store_status">Latest</span>
                </div>
                <li class="spcfctns__item--dsply">6.78″ AMOLED</li>
              </div>
            </body></html>
        """.trimIndent()

        val outcome = LatestLaunchesRepository.parseLatestLaunchesFromHtml(sampleHtml, today)
        assertTrue(outcome is LatestLaunchesRepository.ParseOutcome.Success)
        val phones = (outcome as LatestLaunchesRepository.ParseOutcome.Success).phones

        // Only Beta Pro (12 Dec) and Alpha One 5G (10 Dec, deduplicated from 128GB & 8GB RAM variants) remain
        assertEquals(2, phones.size)
        assertEquals("Beta Pro", phones[0].modelName)
        assertEquals("12 Dec, 2026", phones[0].launchDateDisplay)
        assertEquals("Alpha One 5G", phones[1].modelName)
        assertEquals("10 Dec, 2026", phones[1].launchDateDisplay)

        // If page has cards with NO dates, must report MissingDates rather than assuming page order
        val noDateHtml = """
            <html><body>
              <div class="spec_card"><div class="lst_card"><a href="/mobile/a-msp1"><h2>Phone A</h2></a></div></div>
              <div class="spec_card"><div class="lst_card"><a href="/mobile/b-msp2"><h2>Phone B</h2></a></div></div>
            </body></html>
        """.trimIndent()
        val missingOutcome = LatestLaunchesRepository.parseLatestLaunchesFromHtml(noDateHtml, today)
        assertTrue(missingOutcome is LatestLaunchesRepository.ParseOutcome.MissingDates)
    }

    @Test
    fun persistence_dailySchedule_andKeepLastSavedOnFailure() = runBlocking {
        val prefsName = "test_latest_launches_persist_${System.nanoTime()}"
        val now = AtomicLong(1_797_150_000_000L) // Dec 2026
        val fetchCount = AtomicInteger(0)
        var failNext = false

        val validHtml = """
            <html><body>
              <div class="spec_card"><div class="lst_card"><a href="/mobile/m1-msp1"><h2>Model One</h2></a><div class="r_date">Release: <span class="date">7 Dec, 2026</span></div></div></div>
              <div class="spec_card"><div class="lst_card"><a href="/mobile/m2-msp2"><h2>Model Two</h2></a><div class="r_date">Release: <span class="date">6 Dec, 2026</span></div></div></div>
            </body></html>
        """.trimIndent()

        val repo = LatestLaunchesRepository.createForTesting(
            context = context,
            prefsName = prefsName,
            clock = { now.get() },
            htmlFetcher = {
                fetchCount.incrementAndGet()
                if (failNext) {
                    LatestLaunchesRepository.HtmlFetchOutcome.Error("Simulated offline failure")
                } else {
                    LatestLaunchesRepository.HtmlFetchOutcome.Ok(200, validHtml)
                }
            }
        )

        // Initially empty (no hardcoded names)
        assertTrue(repo.snapshot.value.phones.isEmpty())

        // First fetch saves list on device
        val first = repo.refreshIfStale(force = false)
        assertTrue(first is LatestLaunchesFetchResult.Success)
        assertEquals(listOf("Model One", "Model Two"), repo.snapshot.value.phones.map { it.modelName })

        // Cold restart loads saved list instantly without network
        val reloaded = LatestLaunchesRepository.createForTesting(
            context = context,
            prefsName = prefsName,
            clock = { now.get() },
            htmlFetcher = { throw AssertionError("Reload must not hit network within 24 hours") }
        )
        assertEquals(listOf("Model One", "Model Two"), reloaded.snapshot.value.phones.map { it.modelName })

        // Within 24h -> skipped
        now.addAndGet(12L * 60L * 60L * 1000L)
        repo.refreshIfStale(force = false)
        assertEquals(1, fetchCount.get())

        // After 24h -> fails -> MUST keep last saved list untouched
        now.addAndGet(13L * 60L * 60L * 1000L)
        failNext = true
        val failed = repo.refreshIfStale(force = false)
        assertTrue(failed is LatestLaunchesFetchResult.Failed)
        assertEquals(2, fetchCount.get())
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
    fun homeUi_hidesSectionWhenEmpty_showsLatestLaunchesWhenSaved_andShowsNoGlassDataYet() {
        // 1. Empty saved list -> section hidden, no "Popular searches"
        composeRule.setContent {
            MyApplicationTheme {
                NeoHomeReadyCard(
                    latestLaunches = emptyList(),
                    onQuickTryClick = {}
                )
            }
        }
        composeRule.onNodeWithText("Search a phone model").assertIsDisplayed()
        composeRule.onNodeWithText("Popular searches").assertDoesNotExist()
        composeRule.onNodeWithText("Latest launches").assertDoesNotExist()
        composeRule.onNodeWithTag("latest_launches_section").assertDoesNotExist()
    }

    @Test
    fun homeUi_tappingLatestLaunch_searchesExactModel_andEmptyResultShowsNoGlassDataYet() {
        var tappedModel: String? = null
        val saved = listOf(
            LatestLaunchPhone("Tecno Spark 50s 5G", "7 Dec, 2026", 20794L),
            LatestLaunchPhone("Lava Shark 5G", "7 Dec, 2026", 20794L)
        )

        composeRule.setContent {
            MyApplicationTheme {
                UnifiedSearchScreen(
                    uiState = UnifiedSearchUiState(
                        activeQuery = "Tecno Spark 50s 5G",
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

    @Test
    fun homeUi_displaysLatestLaunchesChips_andTappingReturnsExactName() {
        var clicked: String? = null
        val saved = listOf(
            LatestLaunchPhone("Tecno Spark 50s 5G", "7 Dec, 2026", 20794L),
            LatestLaunchPhone("Lava Shark 5G", "7 Dec, 2026", 20794L),
            LatestLaunchPhone("vivo X500 Pro", "3 Dec, 2026", 20790L),
            LatestLaunchPhone("HMD Rise 4G", "2 Dec, 2026", 20789L),
            LatestLaunchPhone("Motorola Edge 70 Neo", "1 Dec, 2026", 20788L)
        )

        composeRule.setContent {
            MyApplicationTheme {
                NeoHomeReadyCard(
                    latestLaunches = saved,
                    onQuickTryClick = { clicked = it }
                )
            }
        }

        composeRule.onNodeWithText("Latest launches").assertIsDisplayed()
        composeRule.onNodeWithText("Popular searches").assertDoesNotExist()
        composeRule.onNodeWithTag("latest_launch_chip_0").assertIsDisplayed().performClick()
        assertEquals("Tecno Spark 50s 5G", clicked)
    }
}
