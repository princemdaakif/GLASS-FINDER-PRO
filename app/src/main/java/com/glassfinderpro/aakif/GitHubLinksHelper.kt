package com.glassfinderpro.aakif

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.browser.customtabs.CustomTabsIntent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Centralized GitHub repository link builder and browser-tab launcher for Glass Finder Settings.
 * Always reuses [AppUpdateManager.GITHUB_OWNER] and [AppUpdateManager.GITHUB_REPO].
 */
object GitHubLinksHelper {

    val repoUrl: String
        get() = "https://github.com/${AppUpdateManager.GITHUB_OWNER}/${AppUpdateManager.GITHUB_REPO}"

    val readmeUrl: String
        get() = "$repoUrl#readme"

    val latestReleaseUrl: String
        get() = "$repoUrl/releases/latest"

    fun releaseTagUrl(versionName: String): String {
        val normalized = AppUpdateManager.normalizeVersionLabel(versionName)
        return "$repoUrl/releases/tag/v$normalized"
    }

    /**
     * Builds the pre-filled GitHub New Issue URL with strictly URL-encoded title & body
     * containing only non-personal diagnostic metadata.
     */
    fun buildReportIssueUrl(
        appVersion: String = BuildConfig.VERSION_NAME,
        androidVersion: String = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        phoneModel: String = formatDeviceModel(Build.MANUFACTURER, Build.MODEL),
        lastSearchedModel: String = ""
    ): String {
        val normalizedVer = AppUpdateManager.normalizeVersionLabel(appVersion)
        val cleanLastSearch = lastSearchedModel.trim().ifBlank { "None" }

        val title = if (cleanLastSearch != "None") {
            "Problem with $cleanLastSearch (v$normalizedVer)"
        } else {
            "Bug report (v$normalizedVer)"
        }

        val body = buildString {
            appendLine("App version: v$normalizedVer")
            appendLine("Android version: $androidVersion")
            appendLine("Phone model: $phoneModel")
            appendLine("Last searched model: $cleanLastSearch")
            appendLine()
            append("Problem: ")
        }

        return "$repoUrl/issues/new?title=${urlEncodeQueryParam(title)}&body=${urlEncodeQueryParam(body)}"
    }

    fun formatDeviceModel(manufacturer: String?, model: String?): String {
        val mfg = manufacturer.orEmpty().trim()
        val mdl = model.orEmpty().trim()
        return when {
            mfg.isEmpty() && mdl.isEmpty() -> "Unknown"
            mfg.isEmpty() -> mdl
            mdl.isEmpty() -> mfg
            mdl.startsWith(mfg, ignoreCase = true) -> mdl
            else -> "$mfg $mdl"
        }
    }

    fun buildShareAppMessage(): String {
        return "Check out Glass Finder by AAKIF — find compatible tempered glass for any phone model in seconds.\n\nDownload the latest release:\n$latestReleaseUrl"
    }

    fun urlEncodeQueryParam(value: String): String {
        return URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")
    }

    /**
     * Resolves the release page URL for the installed version tag, falling back to
     * `/releases/latest` if that tag returns 404 or is unavailable.
     */
    suspend fun resolveWhatsNewUrl(
        context: Context,
        installedVersion: String = BuildConfig.VERSION_NAME
    ): String = withContext(Dispatchers.IO) {
        val tagUrl = releaseTagUrl(installedVersion)
        try {
            val client = NetworkHelper.sharedClient(context.applicationContext)
                .newBuilder()
                .connectTimeout(4, TimeUnit.SECONDS)
                .readTimeout(4, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()

            val headReq = Request.Builder()
                .url(tagUrl)
                .head()
                .header("User-Agent", "GlassFinder-Android")
                .build()

            client.newCall(headReq).execute().use { response ->
                if (response.isSuccessful) {
                    return@withContext tagUrl
                }
            }
        } catch (_: Exception) {
            // Fall back to /releases/latest below
        }
        latestReleaseUrl
    }

    /**
     * Opens a GitHub URL in an in-app browser tab (Chrome Custom Tabs) with standard browser fallback.
     * Shows a clear user-facing message via [showSnackbar] if offline or if no browser is available.
     */
    fun openInBrowserTab(
        context: Context,
        url: String,
        showSnackbar: (String) -> Unit
    ): Boolean {
        if (!AppUpdateManager.isNetworkConnected(context)) {
            showSnackbar("You're offline. Connect to the internet to open this page.")
            return false
        }

        val uri = Uri.parse(url)
        val viewIntent = Intent(Intent.ACTION_VIEW, uri)
        val hasBrowser = try {
            viewIntent.resolveActivity(context.packageManager) != null
        } catch (_: Exception) {
            true
        }

        if (!hasBrowser) {
            showSnackbar("No browser app is available to open this link.")
            return false
        }

        return try {
            val customTabsIntent = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .setUrlBarHidingEnabled(true)
                .build()
            customTabsIntent.launchUrl(context, uri)
            true
        } catch (_: ActivityNotFoundException) {
            openWithFallbackBrowser(context, viewIntent, showSnackbar)
        } catch (_: Throwable) {
            openWithFallbackBrowser(context, viewIntent, showSnackbar)
        }
    }

    private fun openWithFallbackBrowser(
        context: Context,
        viewIntent: Intent,
        showSnackbar: (String) -> Unit
    ): Boolean {
        return try {
            context.startActivity(viewIntent)
            true
        } catch (_: ActivityNotFoundException) {
            showSnackbar("No browser app is available to open this link.")
            false
        } catch (_: Throwable) {
            showSnackbar("Could not open browser. Check your browser settings and try again.")
            false
        }
    }
}
