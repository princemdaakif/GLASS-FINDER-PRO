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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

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
    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
    object Skipped : UpdateCheckResult()
}

sealed class UpdateDownloadState {
    object Idle : UpdateDownloadState()
    data class Downloading(
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : UpdateDownloadState()
    data class ReadyToInstall(val apkFile: File) : UpdateDownloadState()
    data class Error(val message: String) : UpdateDownloadState()
}

object AppUpdateManager {
    // Update these two constants if you host releases under a different GitHub repository.
    const val GITHUB_OWNER = "princemdaakif"
    const val GITHUB_REPO = "GLASS-FINDER-PRO"

    private const val LATEST_RELEASE_API_URL =
        "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"

    private val AUTO_CHECK_COOLDOWN_MS = TimeUnit.HOURS.toMillis(6)
    private val NON_DIGIT_SPLIT_REGEX = Regex("""[^0-9]+""")
    private val VERSION_CLEAN_REGEX = Regex("""^[vV]+""")

    val BUNDLED_V3_6_RELEASE_NOTES = """
        ## What's New in v${BuildConfig.VERSION_NAME}

        ### Smart Multi-Fallback Search & Alias Engine
        - **Progressive 7-Step Fallback**: Automatically resolves queries like **"vivo t2 pro 5g"** -> **"vivo t2 pro"** -> **"t2pro"** -> **"t2 pro"** across Meibo and NE-Minute.
        - **Indian & Global Twin-Phone Aliases**: Cross-matches identical screen sizes (e.g., **Vivo T2 Pro <-> iQOO Z7 Pro**, **Redmi Note 13 <-> POCO X6 Neo**, **Narzo <-> Realme**) with zero API keys.
        - **Transparent Match Banner**: Displays an **AUTO-MATCHED** Neo-Brutalist banner and tappable twin model chips at the top of search results.

        ### Speed, Caching & Runtime Performance
        - **Zero-Lag Paper Grain UI**: Cached GPU shader texture replaces per-frame tile loops.
        - **Global Coil & OkHttp Caching**: 20 MB HTTP disk cache, 50 MB image disk cache, shared connection pool, and parallel startup cache hydration.
        - **Cancellable Bounded Search**: Instant stale-while-revalidate caching with automatic keystroke job cancellation.

        ### Automated Releases & In-App Self-Updater
        - **GitHub Actions CI/CD**: Automatic signed APK builds (`Glass-Finder-vX.Y.apk`) with SHA-256 verification.
        - **In-App Updater & Changelog Viewer**: Live segmented progress bar, Markdown changelog logs, skip-version support, and Android 8+ install flow.
    """.trimIndent()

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
     * Semantic version comparison supporting multi-digit components (e.g. 3.10 > 3.6 > 3.5).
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

    suspend fun checkForUpdate(
        context: Context,
        themePreferences: ThemePreferences,
        force: Boolean = false,
        respectWifiOnly: Boolean = true
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val appCtx = context.applicationContext

            if (!force) {
                if (respectWifiOnly) {
                    val wifiOnly = themePreferences.updateOnWifiOnly.first()
                    if (wifiOnly && !isWifiConnected(appCtx)) {
                        return@withContext UpdateCheckResult.Skipped
                    }
                }
                val lastCheck = themePreferences.lastUpdateCheckTime.first()
                if (System.currentTimeMillis() - lastCheck < AUTO_CHECK_COOLDOWN_MS) {
                    return@withContext UpdateCheckResult.Skipped
                }
            }

            val request = Request.Builder()
                .url(LATEST_RELEASE_API_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "GlassFinder-Android")
                .build()

            NetworkHelper.sharedClient(appCtx).newCall(request).execute().use { response ->
                themePreferences.setLastUpdateCheckTime(System.currentTimeMillis())

                if (response.code == 404) {
                    return@withContext if (force) {
                        UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
                    } else {
                        UpdateCheckResult.Skipped
                    }
                }
                if (!response.isSuccessful) {
                    return@withContext UpdateCheckResult.Error(
                        "Update server returned HTTP ${response.code}"
                    )
                }

                val bodyStr = response.body?.string().orEmpty()
                if (bodyStr.isBlank()) {
                    return@withContext UpdateCheckResult.Error("Empty response from update server")
                }

                val json = JSONObject(bodyStr)
                val tagName = json.optString("tag_name", "").trim()
                val versionName = normalizeVersionLabel(tagName).ifEmpty {
                    normalizeVersionLabel(json.optString("name", ""))
                }
                if (versionName.isEmpty()) {
                    return@withContext UpdateCheckResult.Error("Invalid release version metadata")
                }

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

                if (changelog.isNotBlank()) {
                    themePreferences.setCachedReleaseInfo(versionName, changelog)
                }

                if (!force) {
                    val skipped = normalizeVersionLabel(themePreferences.skippedVersion.first())
                    if (skipped.isNotEmpty() && skipped == versionName) {
                        return@withContext UpdateCheckResult.Skipped
                    }
                }

                if (isNewerVersion(versionName, BuildConfig.VERSION_NAME)) {
                    if (apkUrl.isBlank()) {
                        return@withContext if (force) {
                            UpdateCheckResult.Error("Release v$versionName has no APK file attached yet.")
                        } else {
                            UpdateCheckResult.Skipped
                        }
                    }
                    UpdateCheckResult.UpdateAvailable(
                        AppReleaseInfo(
                            versionName = versionName,
                            tagName = tagName.ifEmpty { "v$versionName" },
                            releaseName = releaseName,
                            changelog = changelog.ifBlank { "Bug fixes and performance improvements." },
                            publishedAt = publishedAt,
                            downloadUrl = apkUrl,
                            apkSizeBytes = apkSize,
                            htmlUrl = htmlUrl
                        )
                    )
                } else {
                    UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.localizedMessage ?: "Failed to check for updates")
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
                .header("User-Agent", "GlassFinder-Android")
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
                    // Remove any old APKs older than 12 hours or matching current/older versions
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
