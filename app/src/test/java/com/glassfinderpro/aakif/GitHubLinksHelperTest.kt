package com.glassfinderpro.aakif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

class GitHubLinksHelperTest {

    @Test
    fun baseUrls_useSameOwnerAndRepoAsUpdater() {
        val expectedBase = "https://github.com/${AppUpdateManager.GITHUB_OWNER}/${AppUpdateManager.GITHUB_REPO}"
        assertEquals(expectedBase, GitHubLinksHelper.repoUrl)
        assertEquals("$expectedBase#readme", GitHubLinksHelper.readmeUrl)
        assertEquals("$expectedBase/releases/latest", GitHubLinksHelper.latestReleaseUrl)
        assertEquals("$expectedBase/releases/tag/v3.6", GitHubLinksHelper.releaseTagUrl("3.6"))
        assertEquals("$expectedBase/releases/tag/v3.6.41", GitHubLinksHelper.releaseTagUrl("v3.6.41"))
    }

    @Test
    fun reportIssueUrl_encodesTitleAndBodyWithRequiredFieldsAndNoPersonalData() {
        val url = GitHubLinksHelper.buildReportIssueUrl(
            appVersion = "3.6",
            androidVersion = "Android 15 (API 35)",
            phoneModel = "Vivo V2312",
            lastSearchedModel = "Vivo T5 5G"
        )

        assertTrue(url.startsWith("${GitHubLinksHelper.repoUrl}/issues/new?title="))
        assertFalse("Query must be URL-encoded (no raw spaces)", url.contains(" "))
        assertFalse("Query must be URL-encoded (no raw newlines)", url.contains("\n"))

        val query = url.substringAfter("?")
        val params = query.split("&").associate { pair ->
            val k = pair.substringBefore("=")
            val v = URLDecoder.decode(pair.substringAfter("="), "UTF-8")
            k to v
        }

        assertEquals("Problem with Vivo T5 5G (v3.6)", params["title"])
        val body = params["body"].orEmpty()
        assertTrue(body.contains("App version: v3.6"))
        assertTrue(body.contains("Android version: Android 15 (API 35)"))
        assertTrue(body.contains("Phone model: Vivo V2312"))
        assertTrue(body.contains("Last searched model: Vivo T5 5G"))
        assertTrue(body.contains("Problem:"))
        assertFalse(body.contains("@"))
        assertFalse(body.contains("IMEI", ignoreCase = true))
    }

    @Test
    fun formatDeviceModel_deduplicatesManufacturerPrefix() {
        assertEquals("Samsung SM-S918B", GitHubLinksHelper.formatDeviceModel("Samsung", "SM-S918B"))
        assertEquals("Google Pixel 8", GitHubLinksHelper.formatDeviceModel("Google", "Google Pixel 8"))
        assertEquals("Unknown", GitHubLinksHelper.formatDeviceModel("", ""))
    }

    @Test
    fun shareAppMessage_containsLatestReleaseLinkAndShortDescription() {
        val msg = GitHubLinksHelper.buildShareAppMessage()
        assertTrue(msg.contains("Glass Finder"))
        assertTrue(msg.contains(GitHubLinksHelper.latestReleaseUrl))
        assertTrue(msg.length < 260)
    }
}
