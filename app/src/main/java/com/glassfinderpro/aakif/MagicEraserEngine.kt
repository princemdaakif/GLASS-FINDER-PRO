package com.glassfinderpro.aakif

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.Immutable
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A single user-painted brush stroke stored in normalized image coordinates (0f..1f)
 * so strokes map identically between preview canvas and full-resolution inference.
 */
@Immutable
data class EraserBrushStroke(
    val points: List<Pair<Float, Float>>,
    val normalizedRadius: Float
)

/**
 * Offline AI Magic Object Eraser engine powered by the existing MI-GAN v2 ONNX model
 * (0 MB extra model download; shares cached session with AI Photo Extender).
 */
object MagicEraserEngine {

    private const val MIGAN_INPUT_SIZE = 512
    private const val MAX_WORKING_DIMENSION = 4096

    /**
     * Erases user-painted mask regions from [sourceBitmap] using MI-GAN v2 inpainting.
     * Computes a smart padded square crop around the painted bounding box so erasing small
     * objects, dust, or price labels keeps maximum sharpness on high-resolution photos,
     * then feather-blends the inpainted patch back onto the full-resolution image.
     */
    suspend fun eraseObjects(
        context: Context,
        sourceBitmap: Bitmap,
        strokes: List<EraserBrushStroke>
    ): Bitmap = withContext(Dispatchers.Default) {
        require(!sourceBitmap.isRecycled) { "Source photo is no longer available." }
        require(strokes.isNotEmpty()) { "Paint over an object before erasing." }

        // Guard against ultra-large images (>4096px) to avoid OOM
        val longestSide = max(sourceBitmap.width, sourceBitmap.height)
        val workingBitmap: Bitmap
        val ownsWorkingBitmap: Boolean
        if (longestSide > MAX_WORKING_DIMENSION) {
            val scale = MAX_WORKING_DIMENSION.toFloat() / longestSide.toFloat()
            workingBitmap = Bitmap.createScaledBitmap(
                sourceBitmap,
                max(1, (sourceBitmap.width * scale).roundToInt()),
                max(1, (sourceBitmap.height * scale).roundToInt()),
                true
            )
            ownsWorkingBitmap = true
        } else {
            workingBitmap = sourceBitmap
            ownsWorkingBitmap = false
        }

        val imgW = workingBitmap.width
        val imgH = workingBitmap.height

        var fullMaskBitmap: Bitmap? = null
        var cropRgbBitmap: Bitmap? = null
        var cropMaskBitmap: Bitmap? = null
        var modelRgb512: Bitmap? = null
        var modelMask512: Bitmap? = null
        var inpainted512: Bitmap? = null
        var inpaintedCrop: Bitmap? = null

        try {
            coroutineContext.ensureActive()

            // 1. Rasterize binary paint mask (white = erase, black = keep) at full working resolution
            fullMaskBitmap = Bitmap.createBitmap(imgW, imgH, Bitmap.Config.ARGB_8888)
            val maskCanvas = Canvas(fullMaskBitmap)
            maskCanvas.drawColor(Color.BLACK)

            val minDim = min(imgW, imgH).toFloat()
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.FILL
            }

            for (stroke in strokes) {
                if (stroke.points.isEmpty()) continue
                val radiusPx = (stroke.normalizedRadius * minDim).coerceAtLeast(4f)
                strokePaint.strokeWidth = radiusPx * 2f

                if (stroke.points.size == 1) {
                    val (nx, ny) = stroke.points[0]
                    maskCanvas.drawCircle(nx * imgW, ny * imgH, radiusPx, dotPaint)
                } else {
                    val path = Path()
                    val first = stroke.points[0]
                    path.moveTo(first.first * imgW, first.second * imgH)
                    for (i in 1 until stroke.points.size) {
                        val pt = stroke.points[i]
                        path.lineTo(pt.first * imgW, pt.second * imgH)
                    }
                    maskCanvas.drawPath(path, strokePaint)
                }
            }

            // 2. Compute tight bounding box of painted mask pixels
            val bbox = computeMaskBoundingBox(fullMaskBitmap)
                ?: return@withContext workingBitmap.copy(Bitmap.Config.ARGB_8888, false)

            coroutineContext.ensureActive()

            // 3. Compute smart padded square crop around mask bbox for maximum local sharpness
            val bboxW = bbox.width()
            val bboxH = bbox.height()
            val maxSpan = max(bboxW, bboxH)
            val desiredSide = max((maxSpan * 2.35f).roundToInt(), 320)

            val cropRect = computePaddedCropRect(
                imgW = imgW,
                imgH = imgH,
                bbox = bbox,
                desiredSide = desiredSide
            )
            val cropW = cropRect.width().coerceAtLeast(1)
            val cropH = cropRect.height().coerceAtLeast(1)

            // 4. Extract crop RGB + crop mask and scale to MI-GAN 512x512
            cropRgbBitmap = Bitmap.createBitmap(workingBitmap, cropRect.left, cropRect.top, cropW, cropH)
            cropMaskBitmap = Bitmap.createBitmap(fullMaskBitmap, cropRect.left, cropRect.top, cropW, cropH)

            modelRgb512 = if (cropW == MIGAN_INPUT_SIZE && cropH == MIGAN_INPUT_SIZE) {
                cropRgbBitmap
            } else {
                Bitmap.createScaledBitmap(cropRgbBitmap, MIGAN_INPUT_SIZE, MIGAN_INPUT_SIZE, true)
            }
            modelMask512 = if (cropW == MIGAN_INPUT_SIZE && cropH == MIGAN_INPUT_SIZE) {
                cropMaskBitmap
            } else {
                Bitmap.createScaledBitmap(cropMaskBitmap, MIGAN_INPUT_SIZE, MIGAN_INPUT_SIZE, true)
            }

            coroutineContext.ensureActive()

            // 5. Run MI-GAN v2 ONNX inference on 512x512 patch
            inpainted512 = runMiganInpainting512(context, modelRgb512, modelMask512)

            coroutineContext.ensureActive()

            // 6. Scale inpainted patch back to exact crop dimensions
            inpaintedCrop = if (cropW == MIGAN_INPUT_SIZE && cropH == MIGAN_INPUT_SIZE) {
                inpainted512
            } else {
                Bitmap.createScaledBitmap(inpainted512, cropW, cropH, true)
            }

            // 7. Feather-blend inpainted patch back onto full-resolution copy (unmasked pixels untouched)
            val resultBitmap = workingBitmap.copy(Bitmap.Config.ARGB_8888, true)
            featherBlendPatch(
                destination = resultBitmap,
                inpaintedPatch = inpaintedCrop,
                cropMask = cropMaskBitmap,
                cropRect = cropRect
            )

            resultBitmap
        } finally {
            if (inpaintedCrop != null && inpaintedCrop !== inpainted512 && !inpaintedCrop.isRecycled) {
                inpaintedCrop.recycle()
            }
            if (inpainted512 != null && !inpainted512.isRecycled) {
                inpainted512.recycle()
            }
            if (modelMask512 != null && modelMask512 !== cropMaskBitmap && !modelMask512.isRecycled) {
                modelMask512.recycle()
            }
            if (modelRgb512 != null && modelRgb512 !== cropRgbBitmap && !modelRgb512.isRecycled) {
                modelRgb512.recycle()
            }
            if (cropMaskBitmap != null && !cropMaskBitmap.isRecycled) {
                cropMaskBitmap.recycle()
            }
            if (cropRgbBitmap != null && !cropRgbBitmap.isRecycled) {
                cropRgbBitmap.recycle()
            }
            if (fullMaskBitmap != null && !fullMaskBitmap.isRecycled) {
                fullMaskBitmap.recycle()
            }
            if (ownsWorkingBitmap && !workingBitmap.isRecycled) {
                workingBitmap.recycle()
            }
        }
    }

    private fun computeMaskBoundingBox(maskBitmap: Bitmap): Rect? {
        val w = maskBitmap.width
        val h = maskBitmap.height
        val row = IntArray(w)
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1

        for (y in 0 until h) {
            maskBitmap.getPixels(row, 0, w, 0, y, w, 1)
            for (x in 0 until w) {
                if ((row[x] and 0xFF) > 127) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }

        return if (maxX >= minX && maxY >= minY) {
            Rect(minX, minY, maxX + 1, maxY + 1)
        } else {
            null
        }
    }

    private fun computePaddedCropRect(
        imgW: Int,
        imgH: Int,
        bbox: Rect,
        desiredSide: Int
    ): Rect {
        val minImgSide = min(imgW, imgH)
        // If mask fits inside a square bounded by the image's shorter side, use a clean square crop
        if (bbox.width() <= minImgSide && bbox.height() <= minImgSide) {
            val side = desiredSide.coerceIn(max(bbox.width(), bbox.height()), minImgSide)
            val centerX = (bbox.left + bbox.right) / 2
            val centerY = (bbox.top + bbox.bottom) / 2
            val left = (centerX - side / 2).coerceIn(0, (imgW - side).coerceAtLeast(0))
            val top = (centerY - side / 2).coerceIn(0, (imgH - side).coerceAtLeast(0))
            return Rect(left, top, (left + side).coerceAtMost(imgW), (top + side).coerceAtMost(imgH))
        }

        // Otherwise expand proportionally within full image bounds
        val padX = max(bbox.width() / 3, 48)
        val padY = max(bbox.height() / 3, 48)
        return Rect(
            (bbox.left - padX).coerceAtLeast(0),
            (bbox.top - padY).coerceAtLeast(0),
            (bbox.right + padX).coerceAtMost(imgW),
            (bbox.bottom + padY).coerceAtMost(imgH)
        )
    }

    private suspend fun runMiganInpainting512(
        context: Context,
        rgb512: Bitmap,
        mask512: Bitmap
    ): Bitmap {
        val w = MIGAN_INPUT_SIZE
        val h = MIGAN_INPUT_SIZE
        val planeSize = w * h

        val rgbPixels = IntArray(planeSize)
        val maskPixels = IntArray(planeSize)
        rgb512.getPixels(rgbPixels, 0, w, 0, 0, w, h)
        mask512.getPixels(maskPixels, 0, w, 0, 0, w, h)

        val imageBuf = ByteBuffer.allocateDirect(3 * planeSize)
        val maskBuf = ByteBuffer.allocateDirect(planeSize)

        val rOffset = 0
        val gOffset = planeSize
        val bOffset = 2 * planeSize

        for (i in 0 until planeSize) {
            val px = rgbPixels[i]
            imageBuf.put(rOffset + i, ((px ushr 16) and 0xFF).toByte())
            imageBuf.put(gOffset + i, ((px ushr 8) and 0xFF).toByte())
            imageBuf.put(bOffset + i, (px and 0xFF).toByte())

            // MI-GAN contract: 255 = keep photo pixel, 0 = erase & AI inpaint
            val isErase = (maskPixels[i] and 0xFF) > 100
            maskBuf.put(i, if (isErase) 0x00.toByte() else 0xFF.toByte())
        }
        imageBuf.rewind()
        maskBuf.rewind()

        val (env, session) = MiganModelManager.getOrCreateSession(context)
        val inputNames = session.inputNames.toList()
        val imageInputName = inputNames.firstOrNull { it.equals("image", ignoreCase = true) }
            ?: inputNames.getOrElse(0) { "image" }
        val maskInputName = inputNames.firstOrNull { it.equals("mask", ignoreCase = true) }
            ?: inputNames.getOrElse(1) { "mask" }

        val imageShape = longArrayOf(1L, 3L, h.toLong(), w.toLong())
        val maskShape = longArrayOf(1L, 1L, h.toLong(), w.toLong())

        return OnnxTensor.createTensor(env, imageBuf, imageShape, OnnxJavaType.UINT8).use { imgTensor ->
            OnnxTensor.createTensor(env, maskBuf, maskShape, OnnxJavaType.UINT8).use { mskTensor ->
                session.run(mapOf(imageInputName to imgTensor, maskInputName to mskTensor)).use { results ->
                    val outputTensor = results[0] as OnnxTensor
                    val outPixels = IntArray(planeSize)

                    val outBuf = outputTensor.byteBuffer
                    if (outBuf != null && outBuf.remaining() >= 3 * planeSize) {
                        val basePos = outBuf.position()
                        for (i in 0 until planeSize) {
                            val r = outBuf.get(basePos + i).toInt() and 0xFF
                            val g = outBuf.get(basePos + planeSize + i).toInt() and 0xFF
                            val b = outBuf.get(basePos + 2 * planeSize + i).toInt() and 0xFF
                            outPixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                        }
                    } else {
                        @Suppress("UNCHECKED_CAST")
                        val nested = outputTensor.value as Array<Array<Array<ByteArray>>>
                        val rCh = nested[0][0]
                        val gCh = nested[0][1]
                        val bCh = nested[0][2]
                        for (y in 0 until h) {
                            val rowBase = y * w
                            for (x in 0 until w) {
                                val r = rCh[y][x].toInt() and 0xFF
                                val g = gCh[y][x].toInt() and 0xFF
                                val b = bCh[y][x].toInt() and 0xFF
                                outPixels[rowBase + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                            }
                        }
                    }

                    Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                        setPixels(outPixels, 0, w, 0, 0, w, h)
                    }
                }
            }
        }
    }

    /**
     * Smoothly feathers the painted mask boundary with a fast separable box blur so
     * transitions between inpainted and untouched original pixels are seamless.
     */
    private fun featherBlendPatch(
        destination: Bitmap,
        inpaintedPatch: Bitmap,
        cropMask: Bitmap,
        cropRect: Rect
    ) {
        val cw = cropRect.width()
        val ch = cropRect.height()
        val count = cw * ch

        val origPixels = IntArray(count)
        val patchPixels = IntArray(count)
        val maskPixels = IntArray(count)

        destination.getPixels(origPixels, 0, cw, cropRect.left, cropRect.top, cw, ch)
        inpaintedPatch.getPixels(patchPixels, 0, cw, 0, 0, cw, ch)
        cropMask.getPixels(maskPixels, 0, cw, 0, 0, cw, ch)

        // Build 0..255 alpha buffer from painted mask and apply subtle feathering
        val alpha = IntArray(count) { idx ->
            if ((maskPixels[idx] and 0xFF) > 100) 255 else 0
        }
        val featherRadius = (min(cw, ch) / 90).coerceIn(2, 8)
        val feathered = boxBlurAlpha(alpha, cw, ch, featherRadius)

        val blended = IntArray(count)
        for (i in 0 until count) {
            val a = feathered[i]
            if (a <= 0) {
                blended[i] = origPixels[i]
            } else if (a >= 255) {
                blended[i] = patchPixels[i]
            } else {
                val invA = 255 - a
                val o = origPixels[i]
                val p = patchPixels[i]
                val r = (((p ushr 16) and 0xFF) * a + ((o ushr 16) and 0xFF) * invA) / 255
                val g = (((p ushr 8) and 0xFF) * a + ((o ushr 8) and 0xFF) * invA) / 255
                val b = ((p and 0xFF) * a + (o and 0xFF) * invA) / 255
                blended[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }

        destination.setPixels(blended, 0, cw, cropRect.left, cropRect.top, cw, ch)
    }

    private fun boxBlurAlpha(src: IntArray, w: Int, h: Int, radius: Int): IntArray {
        val temp = IntArray(w * h)
        val dst = IntArray(w * h)
        val window = radius * 2 + 1

        // Horizontal pass
        for (y in 0 until h) {
            val row = y * w
            var sum = 0
            for (k in -radius..radius) {
                sum += src[row + k.coerceIn(0, w - 1)]
            }
            for (x in 0 until w) {
                temp[row + x] = (sum / window).coerceIn(0, 255)
                val removeX = (x - radius).coerceIn(0, w - 1)
                val addX = (x + radius + 1).coerceIn(0, w - 1)
                sum += src[row + addX] - src[row + removeX]
            }
        }

        // Vertical pass
        for (x in 0 until w) {
            var sum = 0
            for (k in -radius..radius) {
                sum += temp[k.coerceIn(0, h - 1) * w + x]
            }
            for (y in 0 until h) {
                // Keep core painted pixels strongly opaque while softening outer transition
                val blurred = (sum / window).coerceIn(0, 255)
                val idx = y * w + x
                dst[idx] = max(src[idx], blurred)
                val removeY = (y - radius).coerceIn(0, h - 1)
                val addY = (y + radius + 1).coerceIn(0, h - 1)
                sum += temp[addY * w + x] - temp[removeY * w + x]
            }
        }
        return dst
    }

    suspend fun saveErasedToGallery(
        context: Context,
        bitmap: Bitmap
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "GlassFinder_Erased_${timestamp}.png"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Glass Finder")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext Result.failure(IllegalStateException("Unable to create gallery entry."))

            resolver.openOutputStream(uri)?.use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    throw IllegalStateException("Failed to encode PNG image.")
                }
            } ?: return@withContext Result.failure(IllegalStateException("Unable to open gallery stream."))

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            Result.success(fileName)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun shareErasedBitmap(
        context: Context,
        bitmap: Bitmap
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.cacheDir, "eraser_shares").apply { mkdirs() }
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val shareFile = File(dir, "GlassFinder_Erased_${timestamp}.png")

            FileOutputStream(shareFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.provider",
                shareFile
            )

            withContext(Dispatchers.Main) {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, "Share Cleaned Photo"))
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
