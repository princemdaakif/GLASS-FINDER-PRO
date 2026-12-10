package com.glassfinderpro.aakif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartQueryEngineTest {

    @Test
    fun `vivo t2 pro 5g builds expected progressive fallback chain`() {
        val candidates = SmartQueryEngine.buildFallbackCandidates("vivo t2 pro 5g")
        val queries = candidates.map { it.query.lowercase() }

        assertEquals("vivo t2 pro 5g", queries.first())
        assertTrue(queries.contains("vivo t2 pro"))
        assertTrue(queries.contains("vivo t2pro"))
        assertTrue(queries.contains("t2 pro"))
        assertTrue(queries.contains("t2pro"))
        // Should suggest twin screen phone iQOO Z7 Pro
        assertTrue(queries.contains("iqoo z7 pro"))
    }

    @Test
    fun `filler words and edition suffixes are stripped cleanly`() {
        val candidates = SmartQueryEngine.buildFallbackCandidates("Redmi Note 13 Pro 5G India Edition Tempered Glass")
        val queries = candidates.map { it.query.lowercase() }
        assertTrue(queries.contains("redmi note 13 pro"))
        assertTrue(queries.contains("note 13 pro"))
        assertTrue(queries.contains("poco x6"))
    }

    @Test
    fun `base model trim is marked as last resort`() {
        val candidates = SmartQueryEngine.buildFallbackCandidates("Samsung S24 Ultra 5G")
        val trimmed = candidates.firstOrNull { it.query.equals("Samsung S24", ignoreCase = true) }
        assertTrue(trimmed != null && trimmed.isLastResortTrim)
    }

    @Test
    fun `semantic version comparison handles multi digit versions correctly`() {
        assertTrue(AppUpdateManager.isNewerVersion("3.6", "3.5"))
        assertTrue(AppUpdateManager.isNewerVersion("v3.10", "3.6"))
        assertTrue(AppUpdateManager.isNewerVersion("3.6.1", "3.6"))
        assertFalse(AppUpdateManager.isNewerVersion("3.6", "3.6"))
        assertFalse(AppUpdateManager.isNewerVersion("3.5", "3.6"))
        assertFalse(AppUpdateManager.isNewerVersion("v3.6.0", "3.6"))
    }
}
