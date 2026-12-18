package com.glassfinderpro.aakif

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DisplayComboEngineTest {

    @Test
    fun buildAiModeUrl_usesUdm50AndEncodesPromptSafely() {
        val url = DisplayComboEngine.buildAiModeUrl("oppo a3x", ComboPartType.DISPLAY_COMBO)
        assertTrue(url.startsWith("https://www.google.com/search?q="))
        assertTrue(url.endsWith("&udm=50&hl=en&gl=in"))
        assertTrue(url.contains("OPPO+A3X"))
        assertFalse(url.contains(" "))
    }

    @Test
    fun isAllowedAutoNavigationUrl_blocksUnsafeSchemesAndNonGoogleHosts() {
        assertTrue(DisplayComboEngine.isAllowedAutoNavigationUrl("https://www.google.com/search?q=test&udm=50"))
        assertTrue(DisplayComboEngine.isAllowedAutoNavigationUrl("https://consent.google.com/m"))
        assertFalse(DisplayComboEngine.isAllowedAutoNavigationUrl("http://www.google.com/search?q=test"))
        assertFalse(DisplayComboEngine.isAllowedAutoNavigationUrl("javascript:alert(1)"))
        assertFalse(DisplayComboEngine.isAllowedAutoNavigationUrl("intent://example.com"))
        assertFalse(DisplayComboEngine.isAllowedAutoNavigationUrl("https://evil.example.com/phish"))
    }

    @Test
    fun parseJsPayloadDetailed_decodesDoubleEncodedStringAndFeedbackBar() {
        val inner = JSONObject().apply {
            put("items", JSONArray(listOf("OPPO A6x 4G", "Realme C85 5G")))
            put("sources", JSONArray(listOf("universaldisplay.in")))
            put("hasFeedbackBar", true)
            put("blocked", false)
            put("blockReason", "")
            put("debugCount", 14)
        }.toString()
        val doubleEncoded = JSONObject.quote(inner)

        val payload = DisplayComboEngine.parseJsPayloadDetailed(doubleEncoded)
        assertEquals("ready", payload.status)
        assertEquals(listOf("OPPO A6x 4G", "Realme C85 5G"), payload.bullets)
        assertEquals(listOf("universaldisplay.in"), payload.sources)
        assertTrue(payload.hasFeedbackBar)
        assertFalse(payload.blocked)
        assertEquals(14, payload.debugCount)
    }

    @Test
    fun parseJsPayloadDetailed_detectsBlockedOnlyWhenFlagged() {
        val consentInner = JSONObject().apply {
            put("items", JSONArray())
            put("sources", JSONArray())
            put("hasFeedbackBar", false)
            put("blocked", true)
            put("blockReason", "consent")
            put("debugCount", 0)
        }.toString()
        val consentPayload = DisplayComboEngine.parseJsPayloadDetailed(JSONObject.quote(consentInner))
        assertTrue(consentPayload.blocked)
        assertEquals("consent", consentPayload.status)

        val normalSignInPage = JSONObject().apply {
            put("items", JSONArray(listOf("OPPO A6x 4G")))
            put("sources", JSONArray())
            put("hasFeedbackBar", false)
            put("blocked", false)
            put("blockReason", "")
            put("debugCount", 1)
            put("text", "Sign in\nOPPO A6x 4G")
        }.toString()
        val signInPayload = DisplayComboEngine.parseJsPayloadDetailed(JSONObject.quote(normalSignInPage))
        assertFalse(signInPayload.blocked)
        assertEquals("ready", signInPayload.status)
    }

    @Test
    fun extractComboResult_preservesAll14OppoA6xModelsAndStripsDomains() {
        val bullets = listOf(
            "• OPPO A6x 4G universaldisplay.in",
            "OPPO A6x 5G",
            "- OPPO A6 4G mobilecombo.co.in",
            "* OPPO A6 5G",
            "1. OPPO A6s 4G",
            "2. OPPO A6s 5G sparesindia.com",
            "OPPO A6t 4G",
            "OPPO A6t 5G",
            "OPPO A6t Pro 4G",
            "OPPO A6 Pro 5G (India) gsmarena.com",
            "Realme 15x 5G",
            "Realme Narzo 90x 5G",
            "Realme C85 4G",
            "Realme C85 5G example.net",
            "OPPO A6x 4G", // duplicate should be deduped case-insensitively
            "Act as a mobile spare-parts compatibility expert for Indian repair technicians"
        )

        val result = DisplayComboParser.extractComboResultForPart(
            rawText = "Sign in\nAsk anything\nAll Mode\n" + bullets.joinToString("\n"),
            queryModel = "OPPO A6X",
            sparePart = SparePartType.DISPLAY,
            sourceUrl = "https://www.google.com/search?q=test&udm=50",
            bullets = bullets
        )

        val expected = listOf(
            "OPPO A6x 4G",
            "OPPO A6x 5G",
            "OPPO A6 4G",
            "OPPO A6 5G",
            "OPPO A6s 4G",
            "OPPO A6s 5G",
            "OPPO A6t 4G",
            "OPPO A6t 5G",
            "OPPO A6t Pro 4G",
            "OPPO A6 Pro 5G (India)",
            "Realme 15x 5G",
            "Realme Narzo 90x 5G",
            "Realme C85 4G",
            "Realme C85 5G"
        )

        assertEquals(expected, result.compatibleModels.map { it.name })
    }

    @Test
    fun extractComboResult_preservesParentheticalCodesAndNetworkTags() {
        val bullets = listOf(
            "Vivo Y28s 5G (V2338)",
            "OPPO A3 (4G / 5G)",
            "Redmi Note 13 (India) universaldisplay.in"
        )
        val result = DisplayComboParser.extractComboResultForPart(
            rawText = bullets.joinToString("\n"),
            queryModel = "VIVO T3X",
            sparePart = SparePartType.DISPLAY,
            sourceUrl = "https://www.google.com/search?q=test&udm=50",
            bullets = bullets
        )

        val names = result.compatibleModels.map { it.name }
        assertEquals(
            listOf("Vivo Y28s 5G (V2338)", "OPPO A3 (4G / 5G)", "Redmi Note 13 (India)"),
            names
        )
    }

    @Test
    fun extractComboResultFromText_parsesPanelSpecsAndCompatibleModels() {
        val sample = """
            AI Mode
            OPPO A3X features a 6.67 inch IPS LCD 120Hz display panel.
            Compatible display combo / folder models:
            • OPPO A3 5G - Exact same combo fits directly
            • OPPO A3 Pro 5G (same frame alignment)
            • Realme C63 5G - verify flex connector version
            • OPPO A3X
            Sign in
            Privacy
            Note: Always verify flex connector and backlight IC revision before pasting.
        """.trimIndent()

        val result = DisplayComboEngine.extractComboResultFromText(
            rawText = sample,
            queryModel = "OPPO A3X",
            partType = ComboPartType.DISPLAY_COMBO,
            sourceUrl = "https://www.google.com/search?q=test&udm=50"
        )

        assertEquals("OPPO A3X", result.displayModel)
        assertTrue(result.panelSummary.contains("6.67\""))
        assertTrue(result.panelSummary.contains("IPS LCD"))
        assertTrue(result.panelSummary.contains("120Hz"))
        val names = result.compatibleModels.map { it.name.uppercase() }
        assertTrue("Expected OPPO A3 5G in $names", names.any { it.contains("OPPO A3 5G") })
        assertTrue("Expected REALME C63 5G in $names", names.any { it.contains("REALME C63 5G") })
        assertFalse("Must exclude searched model itself", names.any { it == "OPPO A3X" })
        assertTrue(result.notes.isNotBlank())
    }

    @Test
    fun roundTripEntitySerialization_preservesModelsAndMetadata() {
        val original = DisplayComboResult(
            modelKey = "VIVO T5",
            displayModel = "VIVO T5",
            partType = ComboPartType.DISPLAY_COMBO,
            panelSummary = "6.72\" • AMOLED • 120Hz",
            compatibleModels = listOf(
                CompatibleComboModel("IQOO Z9", ComboConfidence.DIRECT_FIT, "Same flex"),
                CompatibleComboModel("VIVO Y200", ComboConfidence.VERIFY_FLEX, "Check frame")
            ),
            notes = "Check IC revision",
            rawExcerpt = "Sample excerpt",
            sourceUrl = "https://www.google.com/search?q=test&udm=50",
            updatedAtMs = 1_700_000_000_000L
        )
        val entity = DisplayComboEngine.resultToEntity(original)
        val restored = DisplayComboEngine.entityToResult(entity, fromCache = true)
        assertEquals(original.modelKey, restored.modelKey)
        assertEquals(original.partType, restored.partType)
        assertEquals(original.panelSummary, restored.panelSummary)
        assertEquals(2, restored.compatibleModels.size)
        assertEquals("IQOO Z9", restored.compatibleModels[0].name)
        assertEquals(ComboConfidence.DIRECT_FIT, restored.compatibleModels[0].confidence)
        assertTrue(restored.fromCache)
    }
}
