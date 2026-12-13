package com.glassfinderpro.aakif

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkInfo
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.glassfinderpro.aakif.ui.theme.MyApplicationTheme
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.robolectric.shadows.ShadowNetworkInfo
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NetworkAndOfflineCatalogTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var connectivityManager: ConnectivityManager
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        NetworkMonitor.stopAndResetForTesting()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        if (!WorkManager.isInitialized()) {
            WorkManager.initialize(
                context,
                Configuration.Builder()
                    .setExecutor(Executors.newSingleThreadExecutor())
                    .build()
            )
        }
    }

    @After
    fun tearDown() {
        NetworkMonitor.stopAndResetForTesting()
        db.close()
    }

    @Suppress("DEPRECATION")
    private fun setActiveValidatedNetwork(transport: Int, netId: Int, validated: Boolean = true): Network {
        val legacyType = if (transport == NetworkCapabilities.TRANSPORT_WIFI) {
            ConnectivityManager.TYPE_WIFI
        } else {
            ConnectivityManager.TYPE_MOBILE
        }
        // In Robolectric ShadowConnectivityManager, getActiveNetwork() looks up by legacyType netId
        val network = ShadowNetwork.newInstance(legacyType)
        val caps = ShadowNetworkCapabilities.newInstance()
        val shadowCaps = shadowOf(caps)
        shadowCaps.addTransportType(transport)
        shadowCaps.addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        if (validated) {
            shadowCaps.addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }
        val netInfo = ShadowNetworkInfo.newInstance(
            NetworkInfo.DetailedState.CONNECTED,
            legacyType,
            0,
            true,
            NetworkInfo.State.CONNECTED
        )
        val shadowCm = shadowOf(connectivityManager)
        shadowCm.clearAllNetworks()
        shadowCm.addNetwork(network, netInfo)
        shadowCm.setNetworkCapabilities(network, caps)
        shadowCm.setActiveNetworkInfo(netInfo)
        shadowCm.setDefaultNetworkActive(true)
        return network
    }

    @Suppress("DEPRECATION")
    private fun setAirplaneModeOffline() {
        val shadowCm = shadowOf(connectivityManager)
        shadowCm.clearAllNetworks()
        shadowCm.setActiveNetworkInfo(null)
        shadowCm.setDefaultNetworkActive(false)
    }

    @Test
    fun pressHome_waitFiveMinutes_returnOnWifiAndMobileData_noFalseOffline_andBackgroundWorkScheduled() {
        // 1. Start online on validated Wi-Fi
        setActiveValidatedNetwork(NetworkCapabilities.TRANSPORT_WIFI, netId = 101, validated = true)
        NetworkMonitor.start(context)
        assertTrue("Initial validated Wi-Fi should be online", NetworkMonitor.isOnline.value)

        // 2. Press Home -> app moves to background -> schedules BackgroundSyncWorker requiring NetworkType.CONNECTED
        AppUpdateManager.setAppInForeground(false)
        BackgroundSyncScheduler.enqueueOnAppBackground(context)

        val workInfos = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(BackgroundSyncScheduler.UNIQUE_BG_SYNC_WORK_NAME)
            .get(5, TimeUnit.SECONDS)
        assertTrue("Background sync job must be scheduled on Home/background", workInfos.isNotEmpty())
        assertTrue(
            "Background sync job must be enqueued/running/succeeded",
            workInfos.any {
                it.state in setOf(WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.SUCCEEDED)
            }
        )
        assertEquals(
            NetworkType.CONNECTED,
            workInfos.first().constraints.requiredNetworkType
        )

        // 3. Simulate 5 minutes passing while device switches from Wi-Fi to Mobile Data
        setActiveValidatedNetwork(NetworkCapabilities.TRANSPORT_CELLULAR, netId = 202, validated = true)

        // 4. Return to app (ON_RESUME re-checks active default network and evicts stale sockets)
        AppUpdateManager.setAppInForeground(true)
        val onlineOnMobile = NetworkMonitor.refreshNow(context, evictStaleConnections = true)
        assertTrue("Returning after 5m on Mobile Data must NOT show false Offline", onlineOnMobile)
        assertTrue(NetworkMonitor.isOnline.value)

        // 5. Repeat: leave app again, wait 5 minutes, switch back to Wi-Fi, and return
        AppUpdateManager.setAppInForeground(false)
        setActiveValidatedNetwork(NetworkCapabilities.TRANSPORT_WIFI, netId = 303, validated = true)
        AppUpdateManager.setAppInForeground(true)
        val onlineOnWifi = NetworkMonitor.refreshNow(context, evictStaleConnections = true)
        assertTrue("Returning after 5m on Wi-Fi must NOT show false Offline", onlineOnWifi)
        assertTrue(NetworkMonitor.isOnline.value)

        // 6. Verify unvalidated captive portal (INTERNET without VALIDATED) is detected as offline
        setActiveValidatedNetwork(NetworkCapabilities.TRANSPORT_WIFI, netId = 404, validated = false)
        assertFalse(
            "Unvalidated network without NET_CAPABILITY_VALIDATED must not count as online",
            NetworkMonitor.refreshNow(context, evictStaleConnections = false)
        )
        assertFalse(NetworkMonitor.isOnline.value)

        // 7. As soon as validation succeeds, online state recovers immediately
        setActiveValidatedNetwork(NetworkCapabilities.TRANSPORT_WIFI, netId = 404, validated = true)
        assertTrue(NetworkMonitor.refreshNow(context, evictStaleConnections = false))
        assertTrue(NetworkMonitor.isOnline.value)
    }

    @Test
    fun failedAndTimedOutRequests_doNotMarkOffline_andRetryThreeTimesWithIncreasingDelayAndFreshConnection() {
        setActiveValidatedNetwork(NetworkCapabilities.TRANSPORT_WIFI, netId = 505, validated = true)
        NetworkMonitor.start(context)
        assertTrue(NetworkMonitor.isOnline.value)

        val attempts = AtomicInteger(0)
        val connectionHeaders = mutableListOf<String?>()
        val recordedDelays = mutableListOf<Long>()

        val flakyInterceptor = Interceptor { chain ->
            val req = chain.request()
            val attemptNum = attempts.incrementAndGet()
            connectionHeaders.add(req.header("Connection"))
            when (attemptNum) {
                1 -> throw SocketTimeoutException("Simulated initial timeout")
                2 -> throw IOException("Simulated stale socket reset")
                3 -> Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(503)
                    .message("Service Unavailable")
                    .body("temporary error".toResponseBody("text/plain".toMediaType()))
                    .build()
                else -> Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("SUCCESS_PAYLOAD".toResponseBody("text/plain".toMediaType()))
                    .build()
            }
        }

        val testClient = OkHttpClient.Builder()
            .addInterceptor(flakyInterceptor)
            .build()

        val result = NetworkHelper.executeWithRetry(
            client = testClient,
            request = Request.Builder().url("https://example.com/catalog").build(),
            retryDelaysMs = longArrayOf(10L, 25L, 60L),
            sleepFn = { delayMs -> recordedDelays.add(delayMs) }
        ) { resp ->
            resp.body?.string().orEmpty()
        }

        assertEquals("SUCCESS_PAYLOAD", result)
        assertEquals("Expected 1 initial attempt + 3 retries", 4, attempts.get())
        assertEquals(listOf(10L, 25L, 60L), recordedDelays)
        assertTrue(
            "Retry delays must strictly increase",
            recordedDelays[0] < recordedDelays[1] && recordedDelays[1] < recordedDelays[2]
        )
        // Retries (attempts 2, 3, 4) must force fresh connections ("Connection: close")
        assertEquals("close", connectionHeaders[1])
        assertEquals("close", connectionHeaders[2])
        assertEquals("close", connectionHeaders[3])
        // One (or three) failed/timed-out requests must NEVER flip NetworkMonitor to Offline
        assertTrue("Failed requests must not mark app Offline", NetworkMonitor.isOnline.value)
    }

    @Test
    fun airplaneMode_searchesSavedRoomCatalogInstantly_andBannerHidesImmediatelyOnReconnect() = runBlocking {
        val now = AtomicLong(1_700_000_000_000L)
        val meiboInitial = listOf(
            ProductItem(
                id = "f_vi11",
                title = "F-Vi11",
                goodsNo = "F-Vi11",
                description = "",
                categoryId = "cat_3d",
                categoryTitle = "3D FULL GLUE",
                imageUrl = "",
                mobiles = listOf("Vivo T5 5G", "Vivo S2", "iQOO Z11", "V80 Lite"),
                stock = 10,
                price = 0.0
            ),
            ProductItem(
                id = "v_vi06",
                title = "V-Vi06",
                goodsNo = "V-Vi06",
                description = "",
                categoryId = "cat_uv",
                categoryTitle = "UV GLASS",
                imageUrl = "",
                mobiles = listOf("Vivo T5 5G", "Vivo S2", "iQOO Z11", "Vivo V80 Lite"),
                stock = 10,
                price = 0.0
            )
        )
        val neMinuteInitial = listOf(
            NEMinuteItem(
                title = "ONE MINUTE ARC GLASS",
                type = "ARC",
                imageUrl = "",
                compatibleDevices = listOf("SAMSUNG A54 5G", "SAMSUNG S23FE"),
                deviceGroups = listOf(
                    DeviceGroup("F901(MODEL CODE)", listOf("SAMSUNG A54 5G", "SAMSUNG S23FE"))
                )
            )
        )

        // 1. First launch online -> downloads and saves full Meibo & NE-Minute catalogs into Room
        setActiveValidatedNetwork(NetworkCapabilities.TRANSPORT_WIFI, netId = 606, validated = true)
        NetworkMonitor.start(context)

        val onlineRepo = CatalogIndexRepository.createForTesting(
            context = context,
            catalogDao = db.catalogDao(),
            clock = { now.get() },
            meiboFetcher = { _, _ -> ConditionalCatalogResult.Updated(meiboInitial, etag = "\"meibo-v1\"") },
            neMinuteFetcher = { _, _ -> ConditionalCatalogResult.Updated(neMinuteInitial, etag = "\"nm-v1\"") }
        )
        onlineRepo.downloadInitialCatalogsIfEmpty()
        assertEquals(2, db.catalogDao().getMeiboCount())
        assertEquals(1, db.catalogDao().getNeMinuteCount())

        // 2. Turn on Airplane Mode -> NetworkMonitor goes offline
        setAirplaneModeOffline()
        assertFalse(NetworkMonitor.refreshNow(context, evictStaleConnections = false))
        assertFalse(NetworkMonitor.isOnline.value)

        // 3. Fresh repository instance pointing to the same Room DB with network fetchers forbidden
        val airplaneRepo = CatalogIndexRepository.createForTesting(
            context = context,
            catalogDao = db.catalogDao(),
            clock = { now.get() },
            meiboFetcher = { _, _ -> throw AssertionError("Offline search must never call Meibo network") },
            neMinuteFetcher = { _, _ -> throw AssertionError("Offline search must never call NE-Minute network") }
        )

        val outcome = airplaneRepo.searchLocalInstantOrFetch("Vivo T5")
        assertTrue(outcome.hasCatalogData)
        assertEquals(2, outcome.meiboProducts.size)

        val merged = GlassGroupMerger.mergeGroups(
            query = "Vivo T5",
            meiboProducts = outcome.meiboProducts,
            neMinuteItems = outcome.neMinuteItems,
            dualNetworkModels = airplaneRepo.getCurrentIndex().dualNetworkModels
        )
        assertEquals(1, merged.size)
        assertEquals(listOf("3D Full Glue", "UV"), merged[0].glassLabels)
        assertEquals(listOf("Vivo S2", "iQOO Z11", "Vivo V80 Lite"), merged[0].models)

        // 4. Disable Airplane Mode (validated Wi-Fi returns) -> banner state hides immediately
        setActiveValidatedNetwork(NetworkCapabilities.TRANSPORT_WIFI, netId = 607, validated = true)
        assertTrue(NetworkMonitor.refreshNow(context, evictStaleConnections = true))
        assertTrue("Offline banner must hide immediately when connection returns", NetworkMonitor.isOnline.value)
    }

    @Test
    fun roomCatalogSync_respectsOneHourThrottle_usesEtag304_andNeverOverwritesOnFailedDownload() = runBlocking {
        val now = AtomicLong(1_700_000_000_000L)
        val meiboFetchCalls = AtomicInteger(0)
        val neMinuteFetchCalls = AtomicInteger(0)
        var capturedMeiboEtag: String? = null
        var capturedMeiboLastMod: String? = null
        var meiboMode = "INITIAL"
        var neMinuteMode = "INITIAL"

        val meiboV1 = listOf(
            ProductItem(
                id = "p1",
                title = "W-SAM14",
                goodsNo = "W-SAM14",
                description = "",
                categoryId = "cat1",
                categoryTitle = "300C BDL",
                imageUrl = "",
                mobiles = listOf("SAMSUNG A54 5G", "SAMSUNG S23FE"),
                stock = 5,
                price = 0.0
            )
        )
        val neMinuteV1 = listOf(
            NEMinuteItem(
                title = "HD GLASS",
                type = "HD",
                imageUrl = "",
                compatibleDevices = listOf("SAMSUNG A54 5G", "SAMSUNG S23FE"),
                deviceGroups = listOf(DeviceGroup("F100(MODEL CODE)", listOf("SAMSUNG A54 5G", "SAMSUNG S23FE")))
            )
        )

        val repo = CatalogIndexRepository.createForTesting(
            context = context,
            catalogDao = db.catalogDao(),
            clock = { now.get() },
            meiboFetcher = { etag, lastMod ->
                meiboFetchCalls.incrementAndGet()
                capturedMeiboEtag = etag
                capturedMeiboLastMod = lastMod
                when (meiboMode) {
                    "INITIAL" -> ConditionalCatalogResult.Updated(
                        items = meiboV1,
                        etag = "\"meibo-etag-1\"",
                        lastModified = "Wed, 21 Oct 2025 07:28:00 GMT"
                    )
                    "NOT_MODIFIED" -> ConditionalCatalogResult.NotModified(
                        etag = etag,
                        lastModified = lastMod
                    )
                    else -> throw IOException("Simulated interrupted download")
                }
            },
            neMinuteFetcher = { etag, lastMod ->
                neMinuteFetchCalls.incrementAndGet()
                when (neMinuteMode) {
                    "INITIAL" -> ConditionalCatalogResult.Updated(
                        items = neMinuteV1,
                        etag = "\"nm-etag-1\"",
                        lastModified = "Wed, 21 Oct 2025 07:28:00 GMT"
                    )
                    "NOT_MODIFIED" -> ConditionalCatalogResult.NotModified(etag, lastMod)
                    else -> ConditionalCatalogResult.Updated(emptyList()) // Empty/invalid payload must NOT wipe Room
                }
            },
            categoriesFetcher = { _, _ ->
                ConditionalCatalogResult.Updated(listOf(CategoryItem("cat1", "300C BDL")))
            }
        )

        // 1. First launch download populates Room & saves ETag/Last-Modified
        repo.downloadInitialCatalogsIfEmpty()
        assertEquals(1, meiboFetchCalls.get())
        assertEquals(1, neMinuteFetchCalls.get())
        assertEquals(1, db.catalogDao().getMeiboCount())
        assertEquals(1, db.catalogDao().getNeMinuteCount())

        // 2. Within 1 hour (30 minutes later): background sync MUST skip network check completely
        now.addAndGet(30L * 60L * 1000L)
        repo.refreshBothCatalogsInParallel(force = false, minCheckIntervalMs = CatalogIndexRepository.ONE_HOUR_MS)
        assertEquals("Meibo must be skipped within 1 hour", 1, meiboFetchCalls.get())
        assertEquals("NE-Minute must be skipped within 1 hour", 1, neMinuteFetchCalls.get())

        // 3. After >1 hour: sends ETag + Last-Modified and handles 304 Not Modified without rewriting data
        now.addAndGet(35L * 60L * 1000L)
        meiboMode = "NOT_MODIFIED"
        neMinuteMode = "NOT_MODIFIED"
        repo.refreshBothCatalogsInParallel(force = false, minCheckIntervalMs = CatalogIndexRepository.ONE_HOUR_MS)
        assertEquals(2, meiboFetchCalls.get())
        assertEquals("\"meibo-etag-1\"", capturedMeiboEtag)
        assertEquals("Wed, 21 Oct 2025 07:28:00 GMT", capturedMeiboLastMod)
        assertEquals(1, db.catalogDao().getMeiboCount())
        assertEquals(1, db.catalogDao().getNeMinuteCount())

        // 4. After another >1 hour: failed Meibo download + empty NE-Minute response must NOT overwrite Room
        now.addAndGet(65L * 60L * 1000L)
        meiboMode = "FAIL"
        neMinuteMode = "EMPTY"
        repo.refreshBothCatalogsInParallel(force = false, minCheckIntervalMs = CatalogIndexRepository.ONE_HOUR_MS)
        assertEquals("Saved Meibo Room catalog must survive failed download", 1, db.catalogDao().getMeiboCount())
        assertEquals("Saved NE-Minute Room catalog must survive empty download", 1, db.catalogDao().getNeMinuteCount())
        val searchAfterFailure = repo.searchLocalInstantOrFetch("Samsung A54")
        assertEquals(1, searchAfterFailure.meiboProducts.size)
        assertEquals(1, searchAfterFailure.neMinuteItems.size)
    }

    @Test
    fun offlineBanner_andTopBar_haveNoExtraStatusBarGap() {
        composeRule.setContent {
            MyApplicationTheme {
                Column {
                    OfflineBanner(visible = true)
                    OptInTopBar(
                        applyStatusBarPadding = false,
                        onToolsClick = {},
                        onTitleClick = {},
                        onScanClick = {},
                        onRefreshClick = {}
                    )
                }
            }
        }

        val bannerBounds = composeRule.onNodeWithTag("offline_banner")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val topBarBounds = composeRule.onNodeWithTag("opt_in_top_bar")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()

        val gapDp = abs(topBarBounds.top.value - bannerBounds.bottom.value)
        assertTrue("Expected zero gap between OfflineBanner and OptInTopBar, got ${gapDp}dp", gapDp <= 1f)
    }
}
