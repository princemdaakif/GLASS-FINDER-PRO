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

enum class EraserFillMode(val id: String, val label: String) {
    AI_INPAINT("ai", "AI Erase"),
    TEXTURE_MATCH("texture", "Texture Match"),
    SMART_PATCH("patch", "Smart Patch")
}

/**
 * Offline AI Magic Object Eraser engine powered by MI-GAN v2 ONNX + instant Smart Color Patch
 * (local-ring median fill that works 100% offline even without MI-GAN downloaded).
 */
object MagicEraserEngine {

    private const val MIGAN_INPUT_SIZE = 512
    private const val MAX_WORKING_DIMENSION = 4096

    /**
     * Erases user-painted mask regions from [sourceBitmap] using either [EraserFillMode.AI_INPAINT]
     * (ROI crop + dilated mask + MI-GAN v2 + cosine feathering) or [EraserFillMode.SMART_PATCH]
     * (instant local-ring trimmed-median interpolation for dust, labels, and solid backdrops).
     */
    suspend fun eraseObjects(
        context: Context,
        sourceBitmap: Bitmap,
        strokes: List<EraserBrushStroke>,
        mode: EraserFillMode = EraserFillMode.AI_INPAINT
    ): Bitmap {
        return InpaintingEngine.eraseObjectsWithRouter(
            context = context,
            sourceBitmap = sourceBitmap,
            strokes = strokes,
            mode = mode
        ).first
    }

    internal suspend fun eraseObjectsLegacy(
        context: Context,
        sourceBitmap: Bitmap,
        strokes: List<EraserBrushStroke>,
        mode: EraserFillMode = EraserFillMode.AI_INPAINT
    ): Bitmap = withContext(Dispatchers.Default) {
        require(!sourceBitmap.isRecycled) { "Source photo is no longer available." }
        require(strokes.isNotEmpty()) { "Paint over an object before erasing." }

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

            // 1. Rasterize binary paint mask (white = erase, black = keep) at working resolution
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

            // 3. Compute smart padded ROI crop around mask bbox (+35%..135% padding for sharp local context)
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

            cropRgbBitmap = Bitmap.createBitmap(workingBitmap, cropRect.left, cropRect.top, cropW, cropH)
            cropMaskBitmap = Bitmap.createBitmap(fullMaskBitmap, cropRect.left, cropRect.top, cropW, cropH)

            val resultBitmap = workingBitmap.copy(Bitmap.Config.ARGB_8888, true)

            if (mode == EraserFillMode.SMART_PATCH) {
                val patchedCrop = applySmartColorPatch(cropRgbBitmap, cropMaskBitmap)
                featherBlendPatch(
                    destination = resultBitmap,
                    inpaintedPatch = patchedCrop,
                    cropMask = cropMaskBitmap,
                    cropRect = cropRect
                )
                patchedCrop.recycle()
                return@withContext resultBitmap
            }

            // 4. Dilate mask slightly (3-5 px) for cleaner halo-free MI-GAN inpainting
            val dilatePx = max(2, min(cropW, cropH) / 140).coerceAtMost(6)
            val dilatedCropMask = dilateMaskBitmap(cropMaskBitmap, dilatePx)

            modelRgb512 = if (cropW == MIGAN_INPUT_SIZE && cropH == MIGAN_INPUT_SIZE) {
                cropRgbBitmap
            } else {
                Bitmap.createScaledBitmap(cropRgbBitmap, MIGAN_INPUT_SIZE, MIGAN_INPUT_SIZE, true)
            }
            modelMask512 = if (cropW == MIGAN_INPUT_SIZE && cropH == MIGAN_INPUT_SIZE) {
                dilatedCropMask
            } else {
                Bitmap.createScaledBitmap(dilatedCropMask, MIGAN_INPUT_SIZE, MIGAN_INPUT_SIZE, true)
            }
            if (dilatedCropMask !== modelMask512 && !dilatedCropMask.isRecycled) {
                dilatedCropMask.recycle()
            }

            coroutineContext.ensureActive()

            // 5. Run MI-GAN v2 ONNX inference on 512x512 ROI patch via shared contract
            inpainted512 = runMiganInpainting512(context, modelRgb512, modelMask512)

            coroutineContext.ensureActive()

            // 6. Scale inpainted patch back to exact crop dimensions
            inpaintedCrop = if (cropW == MIGAN_INPUT_SIZE && cropH == MIGAN_INPUT_SIZE) {
                inpainted512
            } else {
                Bitmap.createScaledBitmap(inpainted512, cropW, cropH, true)
            }

            // 7. Cosine feather-blend inpainted patch back onto full-resolution copy (unmasked pixels untouched)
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

    /**
     * Local-ring trimmed-median color patch fill for instant offline dust/label/surface cleanup.
     */
    fun applySmartColorPatch(cropRgb: Bitmap, cropMask: Bitmap): Bitmap {
        val w = cropRgb.width
        val h = cropRgb.height
        val count = w * h
        val pixels = IntArray(count)
        val maskPx = IntArray(count)
        cropRgb.getPixels(pixels, 0, w, 0, 0, w, h)
        cropMask.getPixels(maskPx, 0, w, 0, 0, w, h)

        val isErase = BooleanArray(count) { (maskPx[it] and 0xFF) > 100 }
        val ringColors = ArrayList<Int>(256)

        // Collect clean unmasked pixels in a 3..10 px ring immediately surrounding the mask
        val ringRadius = max(4, min(w, h) / 24).coerceAtMost(14)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                if (isErase[row + x]) continue
                // Check if within ringRadius of an erased pixel
                var nearErase = false
                val minY = max(0, y - ringRadius)
                val maxY = min(h - 1, y + ringRadius)
                val minX = max(0, x - ringRadius)
                val maxX = min(w - 1, x + ringRadius)
                val step = max(1, ringRadius / 3)
                var yy = minY
                while (yy <= maxY && !nearErase) {
                    var xx = minX
                    while (xx <= maxX) {
                        if (isErase[yy * w + xx]) {
                            nearErase = true
                            break
                        }
                        xx += step
                    }
                    yy += step
                }
                if (nearErase) {
                    ringColors.add(pixels[row + x])
                }
            }
        }

        val (globalRingMedian, _) = PhotoProcessingUtils.computeTrimmedMedianAndStdDev(
            ringColors.ifEmpty {
                pixels.filterIndexed { idx, _ -> !isErase[idx] }.take(256)
            }
        )

        // Compute directional fill per pixel from closest unmasked pixels (top/bottom/left/right)
        // blended with the clean local-ring trimmed median so lighting gradients match cleanly.
        val out = pixels.copyOf()
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val idx = row + x
                if (!isErase[idx]) continue

                var lx = x - 1
                while (lx >= 0 && isErase[row + lx]) lx--
                var rx = x + 1
                while (rx < w && isErase[row + rx]) rx++
                var ty = y - 1
                while (ty >= 0 && isErase[ty * w + x]) ty--
                var by = y + 1
                while (by < h && isErase[by * w + x]) by++

                var rSum = 0.0
                var gSum = 0.0
                var bSum = 0.0
                var wSum = 0.0

                fun addSample(px: Int, dist: Int) {
                    val weight = 1.0 / (dist.toDouble() + 1.0)
                    rSum += ((px ushr 16) and 0xFF) * weight
                    gSum += ((px ushr 8) and 0xFF) * weight
                    bSum += (px and 0xFF) * weight
                    wSum += weight
                }

                if (lx >= 0) addSample(pixels[row + lx], x - lx)
                if (rx < w) addSample(pixels[row + rx], rx - x)
                if (ty >= 0) addSample(pixels[ty * w + x], y - ty)
                if (by < h) addSample(pixels[by * w + x], by - y)

                val localDirColor = if (wSum > 0.0) {
                    val r = (rSum / wSum).roundToInt().coerceIn(0, 255)
                    val g = (gSum / wSum).roundToInt().coerceIn(0, 255)
                    val b = (bSum / wSum).roundToInt().coerceIn(0, 255)
                    (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                } else {
                    globalRingMedian
                }

                // Mix directional boundary color with trimmed ring median to eliminate streak artifacts
                out[idx] = PhotoProcessingUtils.lerpRgb(globalRingMedian, localDirColor, 0.55f)
            }
        }

        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(out, 0, w, 0, 0, w, h)
        }
    }

    fun dilateMaskBitmapPublic(src: Bitmap, radius: Int): Bitmap = dilateMaskBitmap(src, radius)
    fun computeMaskBoundingBoxPublic(maskBitmap: Bitmap): Rect? = computeMaskBoundingBox(maskBitmap)
    fun computePaddedCropRectPublic(imgW: Int, imgH: Int, bbox: Rect, desiredSide: Int): Rect =
        computePaddedCropRect(imgW, imgH, bbox, desiredSide)
    fun featherBlendPatchPublic(destination: Bitmap, inpaintedPatch: Bitmap, cropMask: Bitmap, cropRect: Rect) =
        featherBlendPatch(destination, inpaintedPatch, cropMask, cropRect)

    private fun dilateMaskBitmap(src: Bitmap, radius: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (radius <= 0) return src.copy(Bitmap.Config.ARGB_8888, false)
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val temp = IntArray(w * h)
        val dst = IntArray(w * h)

        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var active = false
                for (k in -radius..radius) {
                    if ((px[row + (x + k).coerceIn(0, w - 1)] and 0xFF) > 100) {
                        active = true
                        break
                    }
                }
                temp[row + x] = if (active) Color.WHITE else Color.BLACK
            }
        }
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var active = false
                for (k in -radius..radius) {
                    if ((temp[(y + k).coerceIn(0, h - 1) * w + x] and 0xFF) > 100) {
                        active = true
                        break
                    }
                }
                dst[row + x] = if (active) Color.WHITE else Color.BLACK
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(dst, 0, w, 0, 0, w, h)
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
        if (bbox.width() <= minImgSide && bbox.height() <= minImgSide) {
            val side = desiredSide.coerceIn(max(bbox.width(), bbox.height()), minImgSide)
            val centerX = (bbox.left + bbox.right) / 2
            val centerY = (bbox.top + bbox.bottom) / 2
            val left = (centerX - side / 2).coerceIn(0, (imgW - side).coerceAtLeast(0))
            val top = (centerY - side / 2).coerceIn(0, (imgH - side).coerceAtLeast(0))
            return Rect(left, top, (left + side).coerceAtMost(imgW), (top + side).coerceAtMost(imgH))
        }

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

        val maskBytes = ByteArray(planeSize) { i ->
            // MI-GAN contract: 255 = keep photo pixel, 0 = erase & AI inpaint
            if ((maskPixels[i] and 0xFF) > 100) 0x00.toByte() else 0xFF.toByte()
        }

        val (env, session) = MiganModelManager.getOrCreateSession(context)
        val outPixels = PhotoProcessingUtils.runMiganInpainting(
            env = env,
            session = session,
            rgbPixels = rgbPixels,
            maskKeep255Fill0 = maskBytes,
            w = w,
            h = h,
            preserveKeepPixels = false
        )

        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(outPixels, 0, w, 0, 0, w, h)
        }
    }

    /**
     * Smoothly feathers the painted mask boundary with cosine interpolation so
     * transitions between inpainted/patched and untouched original pixels are seamless.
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

        val alpha = IntArray(count) { idx ->
            if ((maskPixels[idx] and 0xFF) > 100) 255 else 0
        }
        val featherRadius = (min(cw, ch) / 90).coerceIn(2, 8)
        val feathered = boxBlurAlpha(alpha, cw, ch, featherRadius)

        val blended = IntArray(count)
        for (i in 0 until count) {
            val rawA = feathered[i]
            if (rawA <= 0) {
                blended[i] = origPixels[i]
            } else if (rawA >= 255) {
                blended[i] = patchPixels[i]
            } else {
                val smoothT = PhotoProcessingUtils.cosineFeather(rawA / 255f)
                blended[i] = PhotoProcessingUtils.lerpRgb(origPixels[i], patchPixels[i], smoothT)
            }
        }

        destination.setPixels(blended, 0, cw, cropRect.left, cropRect.top, cw, ch)
    }

    private fun boxBlurAlpha(src: IntArray, w: Int, h: Int, radius: Int): IntArray {
        val temp = IntArray(w * h)
        val dst = IntArray(w * h)
        val window = radius * 2 + 1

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

        for (x in 0 until w) {
            var sum = 0
            for (k in -radius..radius) {
                sum += temp[k.coerceIn(0, h - 1) * w + x]
            }
            for (y in 0 until h) {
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
    ): Result<String> = PhotoExtenderStorageHelper.saveBitmapToGallery(
        context = context,
        bitmap = bitmap,
        format = ExtenderOutputFormat.PNG,
        jpgQuality = 100,
        fileNamePrefix = "GlassFinder_Erased"
    )

    suspend fun shareErasedBitmap(
        context: Context,
        bitmap: Bitmap
    ): Result<Unit> = PhotoExtenderStorageHelper.shareBitmap(
        context = context,
        bitmap = bitmap,
        format = ExtenderOutputFormat.PNG,
        jpgQuality = 100,
        fileNamePrefix = "GlassFinder_Erased",
        chooserTitle = "Share Cleaned Photo"
    )
}
