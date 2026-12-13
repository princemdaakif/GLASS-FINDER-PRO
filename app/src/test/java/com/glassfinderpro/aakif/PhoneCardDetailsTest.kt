package com.glassfinderpro.aakif

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.glassfinderpro.aakif.ui.theme.MyApplicationTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi")
class PhoneCardDetailsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun liveFetch_vivoX500Pro_extractsExtendedDetails_andPersistsInRoomCache() = runBlocking {
        val repo = GsmArenaRepository.getInstance(context)
        val liveEntity = repo.getOrFetchDeviceSpec(
            query = "Vivo X500 Pro",
            forceRefresh = true
        )
        assertNotNull("Expected live Vivo X500 Pro details to be found", liveEntity)
        val entity = liveEntity!!
        val spec = entity.toBasicDeviceSpec()

        val report = buildString {
            appendLine("MODEL=${spec.model}")
            appendLine("BRAND=${spec.brand}")
            appendLine("SCREEN=${spec.formattedScreenSizeAndType().orEmpty()}")
            appendLine("DIMENSIONS=${spec.formattedDimensionsPill().orEmpty()}")
            appendLine("CUTOUT=${spec.formattedCutoutLabel().orEmpty()}")
            appendLine("FLAT_OR_CURVED=${spec.formattedEdgeLabel() ?: "<hidden / not explicitly stated>"}")
            appendLine("RESOLUTION=${spec.resolution.orEmpty()}")
            appendLine("REFRESH_RATE=${spec.refreshRate.orEmpty()}")
            appendLine("PROTECTION_GLASS=${spec.protectionGlass.orEmpty()}")
            appendLine("PROCESSOR=${spec.processor.orEmpty()}")
            appendLine("RAM_STORAGE=${spec.ramStorage.orEmpty()}")
            appendLine("REAR_CAMERA=${spec.rearCamera.orEmpty()}")
            appendLine("FRONT_CAMERA=${spec.frontCamera.orEmpty()}")
            appendLine("BATTERY_CHARGING=${spec.batteryCharging.orEmpty()}")
            appendLine("NETWORK_4G_5G=${spec.networkSupport.orEmpty()}")
            appendLine("WEIGHT=${spec.weight.orEmpty()}")
            appendLine("COLOURS=${spec.colours.orEmpty()}")
            appendLine("LAUNCH_DATE=${spec.launchDate.orEmpty()}")
            appendLine("INDIA_PRICE=${spec.indiaPrice.orEmpty()}")
            appendLine("IMAGE_URL=${spec.imageUrl.orEmpty()}")
            appendLine("SOURCE_URL=${spec.gsmArenaUrl.orEmpty()}")
        }
        val outFile = File("build/vivo_x500_pro_live_details.txt")
        outFile.parentFile?.mkdirs()
        outFile.writeText(report)

        assertTrue("Expected non-blank model", spec.model.contains("X500 Pro", ignoreCase = true))
        assertTrue("Expected screen size & type", !spec.formattedScreenSizeAndType().isNullOrBlank())
        assertTrue("Expected More details fields for Vivo X500 Pro", spec.hasMoreDetails())

        // Verify Room persistence & instant cached lookup
        val daoRow = AppDatabase.getDatabase(context).deviceSpecDao().getByKey(entity.modelKey)
        assertNotNull("Expected Vivo X500 Pro saved in Room database", daoRow)
        assertEquals(entity.processor, daoRow!!.processor)
        assertEquals(entity.batteryCharging, daoRow.batteryCharging)
        assertEquals(entity.indiaPrice, daoRow.indiaPrice)

        val cachedHit = repo.getOrFetchDeviceSpec(
            query = "Vivo X500 Pro",
            forceRefresh = false
        )
        assertNotNull(cachedHit)
        assertEquals(entity.model, cachedHit!!.model)
        assertEquals(entity.processor, cachedHit.processor)
    }

    @Test
    fun phoneCard_showsAlwaysVisibleInfo_skeletonOnLoad_expandsGroupedDetails_hidesMissingFields_andOpensZoomLightbox() {
        var isLoadingState by mutableStateOf(true)
        var cardState by mutableStateOf(
            GsmArenaModelCardState(
                query = "Vivo X500 Pro",
                displayModelName = "Vivo X500 Pro",
                displayBrand = "Vivo",
                isLoading = true
            )
        )
        var deviceSpecState by mutableStateOf<DeviceSpec?>(null)
        var lightboxUrl by mutableStateOf<String?>(null)

        composeRule.setContent {
            MyApplicationTheme {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                ) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        CompactDeviceSpecHeaderCard(
                            cardState = cardState,
                            deviceSpec = deviceSpecState,
                            fallbackTitle = "Vivo X500 Pro",
                            cardRadius = 14.dp,
                            onPhotoClick = { url, _, _ -> lightboxUrl = url },
                            onViewPhotoClick = {},
                            isDetailsLoading = isLoadingState
                        )
                    }

                    if (lightboxUrl != null) {
                        ImageLightboxDialog(
                            imageUrl = lightboxUrl!!,
                            title = "Vivo X500 Pro",
                            subtitle = "VIVO • 6.36\" LTPO AMOLED • 151.8 × 71.9 mm",
                            onDismiss = { lightboxUrl = null }
                        )
                    }
                }
            }
        }

        // 1. Loading state renders fixed-size skeleton placeholders
        composeRule.onNodeWithTag("spec_header_skeleton").assertIsDisplayed()
        composeRule.onNodeWithTag("more_details_skeleton_button").assertIsDisplayed()
        composeRule.onNodeWithTag("more_details_container").assertDoesNotExist()

        // 2. Loaded Vivo X500 Pro spec (isCurved = null so Flat / curved is hidden)
        val localPhotoFile = File(context.cacheDir, "vivo_x500_pro_test.png")
        android.graphics.Bitmap.createBitmap(4, 4, android.graphics.Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.CYAN)
            localPhotoFile.outputStream().use { out ->
                compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
            }
        }
        val localPhotoUri = localPhotoFile.toURI().toString()

        val loadedSpec = DeviceSpec(
            modelKey = "vivox500pro",
            model = "Vivo X500 Pro",
            brand = "Vivo",
            displayInches = 6.36f,
            isCurved = null,
            displayPanel = "LTPO AMOLED",
            cutoutType = "punch",
            heightMm = 151.8f,
            widthMm = 71.9f,
            imageUrl = localPhotoUri,
            resolution = "1216 x 2660 px",
            refreshRate = "144 Hz",
            protectionGlass = "Scratch/drop-resistant glass",
            processor = "Mediatek Dimensity 9600 Pro",
            ramStorage = "12 GB RAM, 256 GB",
            rearCamera = "50 MP (Wide) + 64 MP (Telephoto) + 50 MP (Ultra Wide)",
            frontCamera = "50 MP (Wide)",
            batteryCharging = "6510 mAh, 90W Wired, 40W Wireless FlashCharge",
            networkSupport = "4G, 5G",
            weight = "192 g",
            colours = "Eternal Black, Apex Orange",
            launchDate = "November 26, 2026",
            indiaPrice = "₹1,49,999"
        )
        isLoadingState = false
        deviceSpecState = loadedSpec
        cardState = cardState.copy(
            isLoading = false,
            photoUri = loadedSpec.imageUrl,
            specs = GsmArenaModelCardSpecs(
                deviceUrl = "https://www.smartprix.com/mobiles/vivo-x500-pro",
                modelName = "Vivo X500 Pro",
                brand = "Vivo",
                screenSize = "6.36 inches, LTPO AMOLED",
                dimensions = "151.8 x 71.9 mm"
            )
        )
        composeRule.waitForIdle()

        // Top card always visible: Name, Brand, Screen size & type, Dimensions, Cutout, More details button
        composeRule.onNodeWithTag("spec_header_skeleton").assertDoesNotExist()
        composeRule.onNodeWithText("Vivo X500 Pro").assertIsDisplayed()
        composeRule.onNodeWithTag("spec_header_brand_pill").assertIsDisplayed()
        composeRule.onNodeWithText("VIVO").assertIsDisplayed()
        composeRule.onNodeWithTag("spec_header_display_pill").assertIsDisplayed()
        composeRule.onNodeWithText("6.36\" LTPO AMOLED").assertIsDisplayed()
        composeRule.onNodeWithTag("spec_header_dimensions_pill").assertIsDisplayed()
        composeRule.onNodeWithText("151.8 × 71.9 mm").assertIsDisplayed()
        composeRule.onNodeWithTag("spec_header_cutout_pill").assertIsDisplayed()
        composeRule.onNodeWithText("Punch-Hole").assertIsDisplayed()

        // Initially collapsed
        composeRule.onNodeWithTag("toggle_more_details_button").assertIsDisplayed().assertTextContains("More details")
        composeRule.onNodeWithTag("more_details_container").assertDoesNotExist()

        // 3. Expand "More details" inside same card & verify sections + hidden missing "Flat / curved"
        composeRule.onNodeWithTag("toggle_more_details_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_details_container").assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_more_details_button").assertTextContains("Hide details")
        composeRule.onNodeWithText("DISPLAY").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("1216 x 2660 px").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("PERFORMANCE").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Mediatek Dimensity 9600 Pro").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("CAMERA").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("BATTERY AND CHARGING").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("OTHER").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("₹1,49,999").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Flat / curved").assertDoesNotExist()

        // 4. Tap photo -> opens zoomable full-screen Lightbox dialog -> Close dismisses it
        composeRule.onNodeWithTag("spec_header_photo").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("image_lightbox_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("image_lightbox_close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("image_lightbox_dialog").assertDoesNotExist()
    }
}
