package com.glassfinderpro.aakif

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

@Immutable
data class AppReleaseInfo(
    val versionName: String,
    val tagName: String,
    val releaseName: String,
    val changelog: String,
    val publishedAt: String,
    val downloadUrl: String,
    val apkSizeBytes: Long,
    val htmlUrl: String
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(val release: AppReleaseInfo) : UpdateCheckResult()
    data class UpToDate(
        val currentVersion: String,
        val latestRelease: AppReleaseInfo? = null
    ) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
    data object Skipped : UpdateCheckResult()
}

sealed class UpdateDownloadState {
    data object Idle : UpdateDownloadState()
    data class Downloading(
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : UpdateDownloadState()
    data class ReadyToInstall(val apkFile: File) : UpdateDownloadState()
    data class Error(val message: String) : UpdateDownloadState()
}

/**
 * Unrestricted in-app GitHub Releases self-updater for Glass Finder by AAKIF.
 *
 * - No multi-hour cooldown or permanent skip-version blocking.
 * - Uses conditional ETag / If-Modified-Since headers so GitHub 304 Not Modified responses
 *   consume zero unauthenticated API quota across unlimited app launches.
 * - Guards only against simultaneous duplicate in-flight network checks via [isCheckInFlight].
 */
object AppUpdateManager {
    const val GITHUB_OWNER = "princemdaakif"
    const val GITHUB_REPO = "GLASS-FINDER-PRO"

    private const val LATEST_RELEASE_API_URL =
        "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"

    private val NON_DIGIT_SPLIT_REGEX = Regex("""[^0-9]+""")
    private val VERSION_CLEAN_REGEX = Regex("""^[vV]+""")
    private val isCheckInFlight = AtomicBoolean(false)

    val BUNDLED_V3_6_RELEASE_NOTES = """
        ## What's New in Glass Finder v${BuildConfig.VERSION_NAME}

        ### Zero-Bloat Smart Tools
        - **Model Code OCR Scanner (0 MB • ML Kit)**: Point your camera at printed hardware codes (e.g., **V2321**, **SM-A556E**, **2312DRA50I**, **CPH2591**, **RMX3890**, **A3106**) or pick a screenshot to resolve and search instantly.
        - **Rambler Natural Voice Search**: Speak naturally in English or Hinglish — even self-correct mid-sentence — with live extracted model preview and N-best model matching.
        - **AI Magic Object Eraser (0 MB extra)**: Paint over dust, stickers, or unwanted objects offline using the existing **MI-GAN v2** model with Hold-to-Compare and seamless blending.

        ### Smart Multi-Fallback Search & Performance
        - **Progressive 7-Step Fallback & Twin Aliases**: Cross-matches identical screen sizes across Vivo/iQOO, Redmi/POCO, and Narzo/Realme with zero API keys.
        - **Professional Material 3 Theme System**: 7 curated themes, 10 accent palettes, and ultra-fast cold-start hydration.

        ### Unrestricted Auto Self-Updater
        - **Live GitHub Release Checks**: Automatic update detection on every launch using ETag-cached conditional requests, full scrollable changelog log, and 1-tap APK install.
    """.trimIndent()

    fun isNetworkConnected(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }

    fun isWifiConnected(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Semantic version comparison supporting 2-part and 3-part tags
     * (e.g. v3.6.12 > v3.6.2 > v3.6 > 3.5).
     */
    fun isNewerVersion(latestRaw: String, currentRaw: String): Boolean {
        val latest = parseVersionParts(latestRaw)
        val current = parseVersionParts(currentRaw)
        val maxLen = maxOf(latest.size, current.size)
        for (i in 0 until maxLen) {
            val l = latest.getOrElse(i) { 0 }
            val c = current.getOrElse(i) { 0 }
            if (l != c) return l > c
        }
        return false
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val cleaned = VERSION_CLEAN_REGEX.replace(raw.trim(), "")
            .substringBefore('-')
            .substringBefore('+')
        if (cleaned.isEmpty()) return listOf(0)
        return cleaned.split(NON_DIGIT_SPLIT_REGEX)
            .mapNotNull { it.toIntOrNull() }
            .ifEmpty { listOf(0) }
    }

    fun normalizeVersionLabel(raw: String): String {
        return VERSION_CLEAN_REGEX.replace(raw.trim(), "")
    }

    /**
     * Checks GitHub Releases for the latest version without any cooldown or skipped-version block.
     * Uses ETag / Last-Modified conditional requests so 304 Not Modified responses do not consume
     * GitHub's unauthenticated API rate limit.
     */
    suspend fun checkForUpdate(
        context: Context,
        themePreferences: ThemePreferences,
        force: Boolean = false
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        if (!isCheckInFlight.compareAndSet(false, true)) {
            return@withContext UpdateCheckResult.Skipped
        }
        try {
            val appCtx = context.applicationContext
            val cachedMeta = try {
                themePreferences.getCachedReleaseHttpMeta()
            } catch (_: Exception) {
                CachedReleaseHttpMeta()
            }

            if (!isNetworkConnected(appCtx)) {
                val cachedRelease = parseReleaseJson(cachedMeta.rawJson)
                if (cachedRelease != null &&
                    cachedRelease.downloadUrl.isNotBlank() &&
                    isNewerVersion(cachedRelease.versionName, BuildConfig.VERSION_NAME)
                ) {
                    return@withContext UpdateCheckResult.UpdateAvailable(cachedRelease)
                }
                return@withContext if (force) {
                    UpdateCheckResult.Error("No internet connection. Connect and try again.")
                } else {
                    UpdateCheckResult.Skipped
                }
            }

            val reqBuilder = Request.Builder()
                .url(LATEST_RELEASE_API_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "GlassFinder-Android/${BuildConfig.VERSION_NAME}")

            if (cachedMeta.rawJson.isNotBlank()) {
                if (cachedMeta.etag.isNotBlank()) {
                    reqBuilder.header("If-None-Match", cachedMeta.etag)
                }
                if (cachedMeta.lastModified.isNotBlank()) {
                    reqBuilder.header("If-Modified-Since", cachedMeta.lastModified)
                }
            }

            NetworkHelper.sharedClient(appCtx).newCall(reqBuilder.build()).execute().use { response ->
                when (response.code) {
                    304 -> {
                        val cachedRelease = parseReleaseJson(cachedMeta.rawJson)
                            ?: return@withContext if (force) {
                                UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME, null)
                            } else {
                                UpdateCheckResult.Skipped
                            }
                        return@withContext evaluateRelease(cachedRelease, force)
                    }

                    404 -> {
                        return@withContext if (force) {
                            UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME, null)
                        } else {
                            UpdateCheckResult.Skipped
                        }
                    }

                    200 -> {
                        val bodyStr = response.body?.string().orEmpty()
                        if (bodyStr.isBlank()) {
                            return@withContext fallbackFromCacheOrError(
                                cachedRawJson = cachedMeta.rawJson,
                                force = force,
                                errorMsg = "Empty response from update server"
                            )
                        }
                        val release = parseReleaseJson(bodyStr)
                            ?: return@withContext UpdateCheckResult.Error("Invalid release version metadata")

                        val newEtag = response.header("ETag").orEmpty()
                        val newLastMod = response.header("Last-Modified").orEmpty()
                        try {
                            themePreferences.setCachedReleaseHttpMeta(
                                etag = newEtag,
                                lastModified = newLastMod,
                                rawJson = bodyStr,
                                version = release.versionName,
                                notes = release.changelog
                            )
                        } catch (_: Exception) {}

                        return@withContext evaluateRelease(release, force)
                    }

                    else -> {
                        // Rate limit (403/429) or transient HTTP error: fall back cleanly to cached release
                        val errMsg = if (response.code == 403 || response.code == 429) {
                            "GitHub API rate limit reached. Please retry in a few minutes."
                        } else {
                            "Update server returned HTTP ${response.code}"
                        }
                        return@withContext fallbackFromCacheOrError(
                            cachedRawJson = cachedMeta.rawJson,
                            force = force,
                            errorMsg = errMsg
                        )
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val cachedMeta = try {
                themePreferences.getCachedReleaseHttpMeta()
            } catch (_: Exception) {
                CachedReleaseHttpMeta()
            }
            fallbackFromCacheOrError(
                cachedRawJson = cachedMeta.rawJson,
                force = force,
                errorMsg = e.localizedMessage ?: "Failed to check for updates"
            )
        } finally {
            isCheckInFlight.set(false)
        }
    }

    private fun evaluateRelease(release: AppReleaseInfo, force: Boolean): UpdateCheckResult {
        return if (isNewerVersion(release.versionName, BuildConfig.VERSION_NAME)) {
            if (release.downloadUrl.isBlank()) {
                if (force) {
                    UpdateCheckResult.Error("Release v${release.versionName} has no APK file attached yet.")
                } else {
                    UpdateCheckResult.Skipped
                }
            } else {
                UpdateCheckResult.UpdateAvailable(release)
            }
        } else {
            UpdateCheckResult.UpToDate(
                currentVersion = BuildConfig.VERSION_NAME,
                latestRelease = release
            )
        }
    }

    private fun fallbackFromCacheOrError(
        cachedRawJson: String,
        force: Boolean,
        errorMsg: String
    ): UpdateCheckResult {
        val cachedRelease = parseReleaseJson(cachedRawJson)
        if (cachedRelease != null &&
            cachedRelease.downloadUrl.isNotBlank() &&
            isNewerVersion(cachedRelease.versionName, BuildConfig.VERSION_NAME)
        ) {
            return UpdateCheckResult.UpdateAvailable(cachedRelease)
        }
        return if (force) {
            UpdateCheckResult.Error(errorMsg)
        } else {
            UpdateCheckResult.Skipped
        }
    }

    private fun parseReleaseJson(bodyStr: String): AppReleaseInfo? {
        if (bodyStr.isBlank()) return null
        return try {
            val json = JSONObject(bodyStr)
            val tagName = json.optString("tag_name", "").trim()
            val versionName = normalizeVersionLabel(tagName).ifEmpty {
                normalizeVersionLabel(json.optString("name", ""))
            }
            if (versionName.isEmpty()) return null

            val releaseName = json.optString("name", "v$versionName").trim()
            val changelog = json.optString("body", "").trim()
            val publishedAt = json.optString("published_at", "").trim()
            val htmlUrl = json.optString("html_url", "").trim()

            var apkUrl = ""
            var apkSize = 0L
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val assetName = asset.optString("name", "")
                    if (assetName.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url", "").trim()
                        apkSize = asset.optLong("size", 0L)
                        break
                    }
                }
            }

            AppReleaseInfo(
                versionName = versionName,
                tagName = tagName.ifEmpty { "v$versionName" },
                releaseName = releaseName,
                changelog = changelog.ifBlank { "Bug fixes, stability improvements, and performance upgrades." },
                publishedAt = publishedAt,
                downloadUrl = apkUrl,
                apkSizeBytes = apkSize,
                htmlUrl = htmlUrl
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun downloadApk(
        context: Context,
        release: AppReleaseInfo,
        onProgress: (UpdateDownloadState) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val updatesDir = getUpdatesDirectory(context)
        if (!updatesDir.exists()) {
            updatesDir.mkdirs()
        }
        val finalFile = File(updatesDir, "Glass-Finder-v${release.versionName}.apk")
        val partFile = File(updatesDir, "Glass-Finder-v${release.versionName}.apk.part")

        try {
            if (finalFile.exists() && release.apkSizeBytes > 0L && finalFile.length() == release.apkSizeBytes) {
                onProgress(UpdateDownloadState.ReadyToInstall(finalFile))
                return@withContext Result.success(finalFile)
            }
            if (partFile.exists()) partFile.delete()
            if (finalFile.exists()) finalFile.delete()

            val request = Request.Builder()
                .url(release.downloadUrl)
                .header("Accept", "application/octet-stream")
                .header("User-Agent", "GlassFinder-Android/${BuildConfig.VERSION_NAME}")
                .build()

            NetworkHelper.sharedClient(context).newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Download failed (HTTP ${response.code})")
                }
                val body = response.body ?: throw IOException("Empty APK download stream")
                val totalBytes = body.contentLength().let { if (it > 0L) it else release.apkSizeBytes }

                onProgress(UpdateDownloadState.Downloading(0f, 0L, totalBytes))

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var downloaded = 0L
                        var lastUiEmit = 0L
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read

                            val now = System.currentTimeMillis()
                            if (now - lastUiEmit >= 80L || downloaded == totalBytes) {
                                lastUiEmit = now
                                val progress = if (totalBytes > 0L) {
                                    (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                                onProgress(UpdateDownloadState.Downloading(progress, downloaded, totalBytes))
                            }
                        }
                        output.flush()
                    }
                }
            }

            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            onProgress(UpdateDownloadState.ReadyToInstall(finalFile))
            Result.success(finalFile)
        } catch (ce: CancellationException) {
            try { partFile.delete() } catch (_: Exception) {}
            onProgress(UpdateDownloadState.Idle)
            throw ce
        } catch (e: Exception) {
            try { partFile.delete() } catch (_: Exception) {}
            val msg = e.localizedMessage ?: "Download failed"
            onProgress(UpdateDownloadState.Error(msg))
            Result.failure(e)
        }
    }

    fun canInstallUnknownApps(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                context.packageManager.canRequestPackageInstalls()
            } catch (_: Exception) {
                false
            }
        } else {
            true
        }
    }

    fun createUnknownAppSourcesIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
    }

    fun installApk(context: Context, apkFile: File): Boolean {
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.provider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun cleanupOldApksAsync(context: Context) = withContext(Dispatchers.IO) {
        try {
            val dir = getUpdatesDirectory(context)
            dir.listFiles()?.forEach { file ->
                if (file.isFile && (file.name.endsWith(".apk", true) || file.name.endsWith(".apk.part", true))) {
                    val currentApkName = "Glass-Finder-v${BuildConfig.VERSION_NAME}.apk"
                    val legacyApkName = "A2Z-GlassFinder-Pro-v${BuildConfig.VERSION_NAME}.apk"
                    val ageMs = System.currentTimeMillis() - file.lastModified()
                    if (file.name == currentApkName || file.name == legacyApkName || file.name.endsWith(".part") || ageMs > TimeUnit.HOURS.toMillis(12)) {
                        file.delete()
                    }
                }
            }
        } catch (_: Exception) {}
    }

    private fun getUpdatesDirectory(context: Context): File {
        return context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(context.cacheDir, "updates")
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "Unknown size"
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }

    fun formatReleaseDate(isoDate: String): String {
        if (isoDate.isBlank()) return "Latest Release"
        return isoDate.substringBefore('T')
    }
}
