package com.glassfinderpro.aakif

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File

object GoogleLensHelper {

    private val WHITESPACE_REGEX = Regex("\\s+")

    /**
     * Creates a temporary image file Uri for Camera capture via FileProvider.
     */
    fun createCaptureImageUri(context: Context): Uri {
        val imagesFolder = File(context.cacheDir, "lens_photos")
        if (!imagesFolder.exists()) {
            imagesFolder.mkdirs()
        }
        val file = File(imagesFolder, "lens_capture_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.provider",
            file
        )
    }

    /**
     * Cleans scanned text from Google Lens / OCR according to rules:
     * - Trim and remove line breaks
     * - Keep only letters, numbers, spaces, hyphen (-), and plus (+)
     * - Collapse multiple spaces into a single space
     * - Limit to maximum 30 characters
     */
    fun cleanLensText(raw: String): String {
        val noLineBreaks = raw.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ')
        val filtered = noLineBreaks.filter { ch ->
            ch.isLetterOrDigit() || ch == ' ' || ch == '-' || ch == '+'
        }
        val collapsed = filtered.replace(WHITESPACE_REGEX, " ").trim()
        return if (collapsed.length > 30) collapsed.substring(0, 30).trim() else collapsed
    }

    /**
     * Retrieves primary clip text from system clipboard if available.
     */
    fun getClipboardText(context: Context): String {
        return try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            if (clipboard != null && clipboard.hasPrimaryClip()) {
                val clipData = clipboard.primaryClip
                if (clipData != null && clipData.itemCount > 0) {
                    clipData.getItemAt(0).coerceToText(context)?.toString() ?: ""
                } else ""
            } else ""
        } catch (_: Exception) {
            ""
        }
    }

    /**
     * Auto-redirects the captured photo directly into Google Lens ("Search image")
     * without showing the ambiguous "Share: Save / Search image" sheet.
     */
    fun redirectPhotoWithGoogleLens(
        context: Context,
        imageUri: Uri,
        onFailure: (String) -> Unit
    ) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, imageUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        try {
            val pm = context.packageManager
            val matches = pm.queryIntentActivities(sendIntent, 0)

            // Prioritize the exact "Search image" or "Lens" activity to bypass the share chooser
            val targetMatch = matches.firstOrNull { info ->
                info.activityInfo.packageName == "com.google.ar.lens"
            } ?: matches.firstOrNull { info ->
                val pkg = info.activityInfo.packageName
                val cls = info.activityInfo.name
                val label = info.loadLabel(pm).toString()
                pkg == "com.google.android.googlequicksearchbox" &&
                    (label.contains("Search image", ignoreCase = true) ||
                     label.contains("Lens", ignoreCase = true) ||
                     label.contains("Search", ignoreCase = true) ||
                     cls.contains("Lens", ignoreCase = true))
            } ?: matches.firstOrNull { info ->
                val pkg = info.activityInfo.packageName
                val label = info.loadLabel(pm).toString()
                pkg == "com.google.android.googlequicksearchbox" && !label.equals("Save", ignoreCase = true)
            } ?: matches.firstOrNull { info ->
                info.activityInfo.packageName == "com.google.android.googlequicksearchbox"
            }

            if (targetMatch != null) {
                val pkg = targetMatch.activityInfo.packageName
                try {
                    context.grantUriPermission(pkg, imageUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: Exception) {}

                val directIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/jpeg"
                    clipData = ClipData.newUri(context.contentResolver, "Lens Image", imageUri)
                    putExtra(Intent.EXTRA_STREAM, imageUri)
                    component = ComponentName(pkg, targetMatch.activityInfo.name)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(directIntent)
                return
            }

            // Fallback: send directly to Google package
            try {
                context.grantUriPermission("com.google.android.googlequicksearchbox", imageUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {}
            sendIntent.clipData = ClipData.newUri(context.contentResolver, "Lens Image", imageUri)
            sendIntent.setPackage("com.google.android.googlequicksearchbox")
            context.startActivity(sendIntent)
        } catch (e: Exception) {
            try {
                val chooser = Intent.createChooser(sendIntent, "Search with Google Lens").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
            } catch (ex: Exception) {
                onFailure("Could not open Google Lens: ${ex.message}")
            }
        }
    }

    /**
     * Direct launch fallback if camera is unavailable or permission is denied:
     * a. Android intent: package "com.google.android.googlequicksearchbox", action "com.google.android.apps.search.lens.LENS_ACTIVITY"
     * b. Uri "googleapp://lens"
     * c. External browser: "https://lens.google.com"
     * d. If all fail, calls onFailure("Google Lens not available")
     */
    fun openGoogleLensDirectly(context: Context, onFailure: (String) -> Unit) {
        try {
            val intent = Intent("com.google.android.apps.search.lens.LENS_ACTIVITY").apply {
                setPackage("com.google.android.googlequicksearchbox")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return
        } catch (_: Exception) {}

        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("googleapp://lens")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return
        } catch (_: Exception) {}

        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://lens.google.com")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return
        } catch (_: Exception) {}

        onFailure("Google Lens not available")
    }

    /**
     * Local ML Kit OCR analysis directly on the captured photo to extract model text.
     */
    fun extractTextFromPhoto(
        context: Context,
        imageUri: Uri,
        onResult: (String) -> Unit
    ) {
        try {
            val image = InputImage.fromFilePath(context, imageUri)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    val lines = visionText.textBlocks.flatMap { it.lines }
                    // Look for best model-like string (with numbers or alphanumeric code)
                    val candidate = lines.map { it.text.trim() }
                        .filter { it.length in 3..25 }
                        .firstOrNull { line ->
                            line.any { it.isDigit() } && line.any { it.isLetter() }
                        } ?: visionText.text ?: ""
                    onResult(candidate)
                }
                .addOnFailureListener {
                    onResult("")
                }
                .addOnCompleteListener {
                    try {
                        recognizer.close()
                    } catch (_: Throwable) {}
                }
        } catch (_: Exception) {
            onResult("")
        }
    }
}
