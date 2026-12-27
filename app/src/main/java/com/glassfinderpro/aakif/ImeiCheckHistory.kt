package com.glassfinderpro.aakif

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

@Entity(
    tableName = "imei_check_history",
    indices = [
        Index(value = ["createdAtMs"]),
        Index(value = ["imei"])
    ]
)
data class ImeiCheckEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val imei: String,
    val modelName: String,
    val notes: String,
    val screenshotPath: String?,
    val createdAtMs: Long
)

@Dao
interface ImeiCheckDao {
    @Query("SELECT * FROM imei_check_history ORDER BY createdAtMs DESC, id DESC")
    fun observeAll(): Flow<List<ImeiCheckEntity>>

    @Query("SELECT * FROM imei_check_history ORDER BY createdAtMs DESC, id DESC")
    suspend fun getAllSnapshot(): List<ImeiCheckEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ImeiCheckEntity): Long

    @Query("DELETE FROM imei_check_history WHERE id = :id")
    suspend fun deleteById(id: Long)
}

/**
 * Enforces HTTPS-only navigation inside the in-app imei.info WebView.
 */
object ImeiUrlPolicy {
    const val IMEI_INFO_HOME_URL = "https://www.imei.info/"
    private const val FALLBACK_CHROME_MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    fun isAllowedHttpsUrl(rawUrl: String?): Boolean {
        val candidate = rawUrl?.trim().orEmpty()
        if (candidate.isEmpty()) return false
        return try {
            val uri = URI(candidate)
            val scheme = uri.scheme?.lowercase(Locale.US)
            val host = uri.host?.lowercase(Locale.US).orEmpty()
            scheme == "https" && host.isNotBlank()
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Removes Android embedded WebView markers (`; wv` and `Version/4.0`) while keeping
     * the device's real Android & Chromium tokens so standard sites do not flag WebView.
     */
    fun sanitizeChromeMobileUserAgent(defaultUserAgent: String?): String {
        val raw = defaultUserAgent?.trim().orEmpty()
        if (raw.isBlank()) return FALLBACK_CHROME_MOBILE_UA
        val cleaned = raw
            .replace(Regex(""";\s*wv(?=\))"""), "")
            .replace(Regex("""\bVersion/\d+(?:\.\d+)*\s*"""), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
        return if (cleaned.contains("AppleWebKit", ignoreCase = true)) {
            cleaned
        } else {
            FALLBACK_CHROME_MOBILE_UA
        }
    }

    /**
     * Identifies Cloudflare's explicit "Sorry, you have been blocked" page title without
     * treating solvable JS/Turnstile challenges ("Just a moment...") as blocked.
     */
    fun isCloudflareBlockTitle(pageTitle: String?): Boolean {
        val title = pageTitle?.trim()?.lowercase(Locale.US).orEmpty()
        if (title.isEmpty()) return false
        return title.contains("attention required") ||
            title.contains("you have been blocked") ||
            title.contains("access denied")
    }
}

/**
 * Pure Kotlin helper extracting valid 15-digit Luhn IMEI numbers from scanned barcodes
 * or OCR text lines printed on boxes, SIM trays, or phone screens.
 */
object ImeiCandidateExtractor {
    private val GROUPED_15_REGEX = Regex("""(?<!\d)(?:\d[\s\-/]*){15}(?!\d)""")
    private val CONTIGUOUS_DIGITS_REGEX = Regex("""\d{15,}""")

    fun sanitizeInput(raw: String): String = raw.filter { it.isDigit() }.take(15)

    fun extractFirstValidImei(rawText: String?): String? {
        if (rawText.isNullOrBlank()) return null

        // 1. Prefer exact 15-digit runs (contiguous or separated by spaces/hyphens/slashes)
        for (match in GROUPED_15_REGEX.findAll(rawText)) {
            val digits = match.value.filter { it.isDigit() }
            if (digits.length == 15 && isValidImei(digits)) {
                return digits
            }
        }

        // 2. Fallback: scan sliding 15-digit windows inside longer digit streams (e.g. GS1 labels)
        for (match in CONTIGUOUS_DIGITS_REGEX.findAll(rawText)) {
            val run = match.value
            if (run.length == 15) {
                if (isValidImei(run)) return run
            } else if (run.length in 16..30) {
                for (start in 0..(run.length - 15)) {
                    val window = run.substring(start, start + 15)
                    if (isValidImei(window)) return window
                }
            }
        }
        return null
    }

    fun filterHistory(
        items: List<ImeiCheckEntity>,
        query: String
    ): List<ImeiCheckEntity> {
        val needle = query.trim().lowercase(Locale.US)
        if (needle.isEmpty()) return items
        val needleDigits = needle.filter { it.isDigit() }
        return items.filter { entry ->
            entry.modelName.lowercase(Locale.US).contains(needle) ||
                entry.notes.lowercase(Locale.US).contains(needle) ||
                entry.imei.contains(needle) ||
                (needleDigits.length >= 2 && entry.imei.contains(needleDigits))
        }
    }
}

/**
 * Zero-permission internal storage manager for user-attached IMEI result screenshots
 * picked via Android Photo Picker (`ActivityResultContracts.PickVisualMedia`).
 */
object ImeiScreenshotStorage {
    private const val DIR_NAME = "imei_screenshots"
    private const val MAX_DIM_PX = 1600

    suspend fun saveFromPickedUri(
        context: Context,
        sourceUri: Uri
    ): String? = withContext(Dispatchers.IO) {
        try {
            val appCtx = context.applicationContext
            val outDir = File(appCtx.filesDir, DIR_NAME).apply { mkdirs() }
            val outFile = File(outDir, "imei_${System.currentTimeMillis()}.jpg")

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            appCtx.contentResolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, boundsOpts)
            }

            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW <= 0 || srcH <= 0) {
                // Fallback direct stream copy if header probe could not decode dimensions
                appCtx.contentResolver.openInputStream(sourceUri)?.use { input ->
                    FileOutputStream(outFile).use { output ->
                        input.copyTo(output)
                    }
                }
                return@withContext if (outFile.exists() && outFile.length() > 0L) {
                    outFile.absolutePath
                } else {
                    outFile.delete()
                    null
                }
            }

            val maxDim = max(srcW, srcH)
            var sampleSize = 1
            while (maxDim / sampleSize > MAX_DIM_PX * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = appCtx.contentResolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, decodeOpts)
            } ?: return@withContext null

            val finalBitmap = if (max(decoded.width, decoded.height) > MAX_DIM_PX) {
                val scale = MAX_DIM_PX.toFloat() / max(decoded.width, decoded.height).toFloat()
                val targetW = (decoded.width * scale).roundToInt().coerceAtLeast(1)
                val targetH = (decoded.height * scale).roundToInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }

            FileOutputStream(outFile).use { out ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            if (!finalBitmap.isRecycled) finalBitmap.recycle()

            if (outFile.exists() && outFile.length() > 0L) outFile.absolutePath else null
        } catch (_: Throwable) {
            null
        }
    }

    fun deleteFileIfPresent(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val f = File(path)
            if (f.exists()) f.delete()
        }
    }
}
