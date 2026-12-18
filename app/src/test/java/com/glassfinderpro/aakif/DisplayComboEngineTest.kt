package com.glassfinderpro.aakif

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
