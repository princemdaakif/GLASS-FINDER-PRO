package com.glassfinderpro.aakif

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import ai.onnxruntime.TensorInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.FloatBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Random
import java.util.zip.CRC32
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Shared offline photo-processing utilities used across AI Photo Extender, AI Magic Eraser,
 * Blur Background, Image Upscaler, and Passport Size Photo Studio.
 */
object PhotoProcessingUtils {

    val STUDIO_GALLERY_REL_PATH: String = "${Environment.DIRECTORY_PICTURES}/GlassFinderStudio"
    val STUDIO_DOCS_REL_PATH: String = "${Environment.DIRECTORY_DOCUMENTS}/GlassFinderStudio"

    data class EdgeBorderStats(
        val topColor: Int,
        val bottomColor: Int,
        val leftColor: Int,
        val rightColor: Int,
        val overallColor: Int,
        val topStdDev: Double,
        val bottomStdDev: Double,
        val leftStdDev: Double,
        val rightStdDev: Double,
        val maxStdDev: Double,
        val meanStdDev: Double,
        val topStartColor: Int,
        val topEndColor: Int,
        val bottomStartColor: Int,
        val bottomEndColor: Int,
        val leftStartColor: Int,
        val leftEndColor: Int,
        val rightStartColor: Int,
        val rightEndColor: Int
    ) {
        fun isUniformOrGradient(stdDevThreshold: Double = 18.0): Boolean = maxStdDev < stdDevThreshold
    }

    data class EncodedPhotoResult(
        val bytes: ByteArray,
        val qualityUsed: Int,
        val width: Int,
        val height: Int
    ) {
        val sizeKb: Double get() = bytes.size / 1024.0
    }

    /**
     * Computes trimmed-median colors, directional gradient endpoints, and color standard deviation
     * for each of the 4 outer edges of [bitmap].
     */
    fun analyzeEdgeBorders(bitmap: Bitmap, stripDepthPx: Int = 8): EdgeBorderStats {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) {
            val gray = 0xFF808080.toInt()
            return EdgeBorderStats(
                gray, gray, gray, gray, gray,
                0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
                gray, gray, gray, gray, gray, gray, gray, gray
            )
        }

        val px = IntArray(w * h)
        bitmap.getPixels(px, 0, w, 0, 0, w, h)
        val depthX = stripDepthPx.coerceIn(1, max(1, w / 6))
        val depthY = stripDepthPx.coerceIn(1, max(1, h / 6))

        val topSamples = ArrayList<Int>(w * 2)
        val topLeftHalf = ArrayList<Int>(w)
        val topRightHalf = ArrayList<Int>(w)
        val bottomSamples = ArrayList<Int>(w * 2)
        val bottomLeftHalf = ArrayList<Int>(w)
        val bottomRightHalf = ArrayList<Int>(w)
        val leftSamples = ArrayList<Int>(h * 2)
        val leftTopHalf = ArrayList<Int>(h)
        val leftBottomHalf = ArrayList<Int>(h)
        val rightSamples = ArrayList<Int>(h * 2)
        val rightTopHalf = ArrayList<Int>(h)
        val rightBottomHalf = ArrayList<Int>(h)

        val stepX = max(1, w / 64)
        val stepY = max(1, h / 64)

        var y = 0
        while (y < depthY) {
            var x = 0
            while (x < w) {
                val cTop = px[y * w + x]
                topSamples.add(cTop)
                if (x < w / 3) topLeftHalf.add(cTop) else if (x > (w * 2) / 3) topRightHalf.add(cTop)

                val by = (h - 1 - y).coerceIn(0, h - 1)
                val cBot = px[by * w + x]
                bottomSamples.add(cBot)
                if (x < w / 3) bottomLeftHalf.add(cBot) else if (x > (w * 2) / 3) bottomRightHalf.add(cBot)
                x += stepX
            }
            y++
        }

        var x = 0
        while (x < depthX) {
            var sy = 0
            while (sy < h) {
                val cLeft = px[sy * w + x]
                leftSamples.add(cLeft)
                if (sy < h / 3) leftTopHalf.add(cLeft) else if (sy > (h * 2) / 3) leftBottomHalf.add(cLeft)

                val rx = (w - 1 - x).coerceIn(0, w - 1)
                val cRight = px[sy * w + rx]
                rightSamples.add(cRight)
                if (sy < h / 3) rightTopHalf.add(cRight) else if (sy > (h * 2) / 3) rightBottomHalf.add(cRight)
                sy += stepY
            }
            x++
        }

        val (topMed, topStd) = computeTrimmedMedianAndStdDev(topSamples)
        val (botMed, botStd) = computeTrimmedMedianAndStdDev(bottomSamples)
        val (leftMed, leftStd) = computeTrimmedMedianAndStdDev(leftSamples)
        val (rightMed, rightStd) = computeTrimmedMedianAndStdDev(rightSamples)

        val allSamples = ArrayList<Int>(
            topSamples.size + bottomSamples.size + leftSamples.size + rightSamples.size
        ).apply {
            addAll(topSamples)
            addAll(bottomSamples)
            addAll(leftSamples)
            addAll(rightSamples)
        }
        val (overallMed, _) = computeTrimmedMedianAndStdDev(allSamples)

        return EdgeBorderStats(
            topColor = topMed,
            bottomColor = botMed,
            leftColor = leftMed,
            rightColor = rightMed,
            overallColor = overallMed,
            topStdDev = topStd,
            bottomStdDev = botStd,
            leftStdDev = leftStd,
            rightStdDev = rightStd,
            maxStdDev = max(max(topStd, botStd), max(leftStd, rightStd)),
            meanStdDev = (topStd + botStd + leftStd + rightStd) / 4.0,
            topStartColor = computeTrimmedMedianAndStdDev(topLeftHalf.ifEmpty { topSamples }).first,
            topEndColor = computeTrimmedMedianAndStdDev(topRightHalf.ifEmpty { topSamples }).first,
            bottomStartColor = computeTrimmedMedianAndStdDev(bottomLeftHalf.ifEmpty { bottomSamples }).first,
            bottomEndColor = computeTrimmedMedianAndStdDev(bottomRightHalf.ifEmpty { bottomSamples }).first,
            leftStartColor = computeTrimmedMedianAndStdDev(leftTopHalf.ifEmpty { leftSamples }).first,
            leftEndColor = computeTrimmedMedianAndStdDev(leftBottomHalf.ifEmpty { leftSamples }).first,
            rightStartColor = computeTrimmedMedianAndStdDev(rightTopHalf.ifEmpty { rightSamples }).first,
            rightEndColor = computeTrimmedMedianAndStdDev(rightBottomHalf.ifEmpty { rightSamples }).first
        )
    }

    /**
     * Computes trimmed median RGB (discarding extreme 15% luminance tails) and RMS stdDev.
     */
    fun computeTrimmedMedianAndStdDev(colors: List<Int>): Pair<Int, Double> {
        if (colors.isEmpty()) return 0xFF808080.toInt() to 0.0
        val sorted = colors.sortedBy { c ->
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            0.299 * r + 0.587 * g + 0.114 * b
        }
        val trim = (sorted.size * 0.15).roundToInt().coerceAtMost((sorted.size - 1) / 2)
        val sliced = sorted.subList(trim, sorted.size - trim)
        val count = sliced.size.coerceAtLeast(1)

        var rSum = 0.0
        var gSum = 0.0
        var bSum = 0.0
        for (c in sliced) {
            rSum += (c ushr 16) and 0xFF
            gSum += (c ushr 8) and 0xFF
            bSum += c and 0xFF
        }
        val meanR = rSum / count
        val meanG = gSum / count
        val meanB = bSum / count

        var varSum = 0.0
        for (c in sliced) {
            val dr = ((c ushr 16) and 0xFF) - meanR
            val dg = ((c ushr 8) and 0xFF) - meanG
            val db = (c and 0xFF) - meanB
            varSum += (dr * dr + dg * dg + db * db) / 3.0
        }
        val stdDev = sqrt(varSum / count)
        val medColor = sliced[count / 2] or (0xFF shl 24)
        return medColor to stdDev
    }

    /**
     * Samples a trimmed color around a normalized coordinate (nx, ny) on [bitmap] for eyedropper use.
     */
    fun sampleColorAtNormalizedPoint(bitmap: Bitmap, nx: Float, ny: Float, radiusPx: Int = 4): Int {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return Color.WHITE
        val cx = (nx.coerceIn(0f, 1f) * (bitmap.width - 1)).roundToInt()
        val cy = (ny.coerceIn(0f, 1f) * (bitmap.height - 1)).roundToInt()
        val samples = ArrayList<Int>()
        for (dy in -radiusPx..radiusPx) {
            val sy = (cy + dy).coerceIn(0, bitmap.height - 1)
            for (dx in -radiusPx..radiusPx) {
                val sx = (cx + dx).coerceIn(0, bitmap.width - 1)
                samples.add(bitmap.getPixel(sx, sy))
            }
        }
        return computeTrimmedMedianAndStdDev(samples).first
    }

    /**
     * Renders [sourceBitmap] at [photoRect] inside an `(outW, outH)` canvas where empty margins
     * are seamlessly extended using either exact trimmed edge gradient matching or optional custom color,
     * with smooth cosine seam feathering over the border edge.
     */
    fun renderEdgeColorOrGradientCanvas(
        sourceBitmap: Bitmap,
        outW: Int,
        outH: Int,
        photoRect: RectF,
        overrideColor: Int? = null
    ): Bitmap {
        val scaledSrc = scaleBitmapExact(
            sourceBitmap,
            max(1, photoRect.width().roundToInt()),
            max(1, photoRect.height().roundToInt())
        )
        val srcW = scaledSrc.width
        val srcH = scaledSrc.height
        val srcPixels = IntArray(srcW * srcH)
        scaledSrc.getPixels(srcPixels, 0, srcW, 0, 0, srcW, srcH)

        val left = photoRect.left.roundToInt()
        val top = photoRect.top.roundToInt()
        val right = left + srcW
        val bottom = top + srcH

        val stats = if (overrideColor == null) analyzeEdgeBorders(scaledSrc, stripDepthPx = 10) else null
        if (scaledSrc !== sourceBitmap && !scaledSrc.isRecycled) {
            scaledSrc.recycle()
        }

        // Precompute clean per-row & per-column edge samples (using median-smoothed neighbors)
        val outPixels = IntArray(outW * outH)
        val seamFeatherPx = 8

        for (y in 0 until outH) {
            val syRaw = y - top
            val sy = syRaw.coerceIn(0, srcH - 1)
            val ty = (y.toFloat() / max(1, outH - 1).toFloat()).coerceIn(0f, 1f)
            val rowBase = y * outW

            for (x in 0 until outW) {
                val sxRaw = x - left
                val sx = sxRaw.coerceIn(0, srcW - 1)
                val tx = (x.toFloat() / max(1, outW - 1).toFloat()).coerceIn(0f, 1f)

                val insideX = sxRaw in 0 until srcW
                val insideY = syRaw in 0 until srcH

                if (insideX && insideY) {
                    val srcPx = srcPixels[sy * srcW + sx]
                    if (overrideColor != null) {
                        outPixels[rowBase + x] = srcPx
                    } else {
                        // Feather only within seamFeatherPx of an actually extended edge
                        val distL = if (left > 0) sxRaw else Int.MAX_VALUE
                        val distR = if (right < outW) (srcW - 1 - sxRaw) else Int.MAX_VALUE
                        val distT = if (top > 0) syRaw else Int.MAX_VALUE
                        val distB = if (bottom < outH) (srcH - 1 - syRaw) else Int.MAX_VALUE
                        val minDist = min(min(distL, distR), min(distT, distB))
                        if (minDist < seamFeatherPx) {
                            val extColor = computeExtendedEdgePixel(
                                x = sxRaw,
                                y = syRaw,
                                srcW = srcW,
                                srcH = srcH,
                                srcPixels = srcPixels,
                                stats = stats!!,
                                tx = tx,
                                ty = ty
                            )
                            val w = cosineFeather((minDist + 1f) / seamFeatherPx.toFloat())
                            outPixels[rowBase + x] = lerpRgb(extColor, srcPx, w)
                        } else {
                            outPixels[rowBase + x] = srcPx
                        }
                    }
                } else {
                    outPixels[rowBase + x] = if (overrideColor != null) {
                        overrideColor or (0xFF shl 24)
                    } else {
                        computeExtendedEdgePixel(
                            x = sxRaw,
                            y = syRaw,
                            srcW = srcW,
                            srcH = srcH,
                            srcPixels = srcPixels,
                            stats = stats!!,
                            tx = tx,
                            ty = ty
                        )
                    }
                }
            }
        }

        return Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).apply {
            setPixels(outPixels, 0, outW, 0, 0, outW, outH)
        }
    }

    private fun computeExtendedEdgePixel(
        x: Int,
        y: Int,
        srcW: Int,
        srcH: Int,
        srcPixels: IntArray,
        stats: EdgeBorderStats,
        tx: Float,
        ty: Float
    ): Int {
        val sx = x.coerceIn(0, srcW - 1)
        val sy = y.coerceIn(0, srcH - 1)
        // Average 5-pixel span along nearest border so grain doesn't streak
        val nearestEdgePx = when {
            x < 0 && y < 0 -> srcPixels[0]
            x >= srcW && y < 0 -> srcPixels[srcW - 1]
            x < 0 && y >= srcH -> srcPixels[(srcH - 1) * srcW]
            x >= srcW && y >= srcH -> srcPixels[(srcH - 1) * srcW + (srcW - 1)]
            y < 0 -> sampleHorizBorderBand(srcPixels, srcW, srcH, sx, 0)
            y >= srcH -> sampleHorizBorderBand(srcPixels, srcW, srcH, sx, srcH - 1)
            x < 0 -> sampleVertBorderBand(srcPixels, srcW, srcH, 0, sy)
            else -> sampleVertBorderBand(srcPixels, srcW, srcH, srcW - 1, sy)
        }
        val gradColor = when {
            y < 0 -> lerpRgb(stats.topStartColor, stats.topEndColor, tx)
            y >= srcH -> lerpRgb(stats.bottomStartColor, stats.bottomEndColor, tx)
            x < 0 -> lerpRgb(stats.leftStartColor, stats.leftEndColor, ty)
            else -> lerpRgb(stats.rightStartColor, stats.rightEndColor, ty)
        }
        val dist = max(
            max(if (x < 0) -x else 0, if (x >= srcW) x - srcW + 1 else 0),
            max(if (y < 0) -y else 0, if (y >= srcH) y - srcH + 1 else 0)
        )
        // Close to edge: follow exact local border color; farther out: smoothly converge to border gradient
        val tGrad = (dist / 48f).coerceIn(0.15f, 0.85f)
        return lerpRgb(nearestEdgePx, gradColor, tGrad)
    }

    private fun sampleHorizBorderBand(pixels: IntArray, w: Int, h: Int, cx: Int, borderY: Int): Int {
        var r = 0
        var g = 0
        var b = 0
        var count = 0
        val yStart = (borderY - 1).coerceAtLeast(0)
        val yEnd = (borderY + 1).coerceAtMost(h - 1)
        val xStart = (cx - 2).coerceAtLeast(0)
        val xEnd = (cx + 2).coerceAtMost(w - 1)
        for (yy in yStart..yEnd) {
            for (xx in xStart..xEnd) {
                val p = pixels[yy * w + xx]
                r += (p ushr 16) and 0xFF
                g += (p ushr 8) and 0xFF
                b += p and 0xFF
                count++
            }
        }
        if (count == 0) return pixels[borderY * w + cx]
        return (0xFF shl 24) or ((r / count) shl 16) or ((g / count) shl 8) or (b / count)
    }

    private fun sampleVertBorderBand(pixels: IntArray, w: Int, h: Int, borderX: Int, cy: Int): Int {
        var r = 0
        var g = 0
        var b = 0
        var count = 0
        val xStart = (borderX - 1).coerceAtLeast(0)
        val xEnd = (borderX + 1).coerceAtMost(w - 1)
        val yStart = (cy - 2).coerceAtLeast(0)
        val yEnd = (cy + 2).coerceAtMost(h - 1)
        for (yy in yStart..yEnd) {
            for (xx in xStart..xEnd) {
                val p = pixels[yy * w + xx]
                r += (p ushr 16) and 0xFF
                g += (p ushr 8) and 0xFF
                b += p and 0xFF
                count++
            }
        }
        if (count == 0) return pixels[cy * w + borderX]
        return (0xFF shl 24) or ((r / count) shl 16) or ((g / count) shl 8) or (b / count)
    }

    /**
     * Reflects/mirrors [sourceBitmap] pixels outward across extended borders into an `(outW, outH)`
     * pixel array, avoiding harsh flat-color step artifacts prior to MI-GAN inpainting or Blur Edge.
     */
    fun buildMirrorPaddedPixels(
        sourceBitmap: Bitmap,
        outW: Int,
        outH: Int,
        photoRect: RectF
    ): Pair<IntArray, Rect> {
        val targetW = max(1, photoRect.width().roundToInt())
        val targetH = max(1, photoRect.height().roundToInt())
        val scaled = scaleBitmapExact(sourceBitmap, targetW, targetH)
        val srcPixels = IntArray(targetW * targetH)
        scaled.getPixels(srcPixels, 0, targetW, 0, 0, targetW, targetH)
        if (scaled !== sourceBitmap && !scaled.isRecycled) {
            scaled.recycle()
        }

        val left = photoRect.left.roundToInt()
        val top = photoRect.top.roundToInt()
        val outPixels = IntArray(outW * outH)

        for (y in 0 until outH) {
            val sy = reflectIndex(y - top, targetH)
            val srcRow = sy * targetW
            val outRow = y * outW
            for (x in 0 until outW) {
                val sx = reflectIndex(x - left, targetW)
                outPixels[outRow + x] = srcPixels[srcRow + sx]
            }
        }
        val visRect = Rect(
            left.coerceIn(0, outW),
            top.coerceIn(0, outH),
            (left + targetW).coerceIn(0, outW),
            (top + targetH).coerceIn(0, outH)
        )
        return outPixels to visRect
    }

    /**
     * Renders [sourceBitmap] at [photoRect] with softly blurred mirrored edges for extended zones
     * and cosine feathering across the boundary.
     */
    fun renderBlurEdgeCanvas(
        sourceBitmap: Bitmap,
        outW: Int,
        outH: Int,
        photoRect: RectF,
        blurRadiusPx: Int = 22
    ): Bitmap {
        val (mirrored, visRect) = buildMirrorPaddedPixels(sourceBitmap, outW, outH, photoRect)
        val blurredBg = mirrored.copyOf()
        boxBlurArgbInPlace(blurredBg, outW, outH, blurRadiusPx.coerceIn(6, 48))

        val seamPx = 12
        val extendLeft = visRect.left > 0
        val extendTop = visRect.top > 0
        val extendRight = visRect.right < outW
        val extendBottom = visRect.bottom < outH

        for (y in 0 until outH) {
            val row = y * outW
            for (x in 0 until outW) {
                val inside = x in visRect.left until visRect.right && y in visRect.top until visRect.bottom
                if (inside) {
                    val dL = if (extendLeft) x - visRect.left else Int.MAX_VALUE
                    val dT = if (extendTop) y - visRect.top else Int.MAX_VALUE
                    val dR = if (extendRight) visRect.right - 1 - x else Int.MAX_VALUE
                    val dB = if (extendBottom) visRect.bottom - 1 - y else Int.MAX_VALUE
                    val minD = min(min(dL, dR), min(dT, dB))
                    if (minD < seamPx) {
                        val w = cosineFeather((minD + 1f) / seamPx.toFloat())
                        blurredBg[row + x] = lerpRgb(blurredBg[row + x], mirrored[row + x], w)
                    } else {
                        blurredBg[row + x] = mirrored[row + x]
                    }
                }
            }
        }

        return Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).apply {
            setPixels(blurredBg, 0, outW, 0, 0, outW, outH)
        }
    }

    /**
     * Triangle-wave reflection index in `0 until size`.
     */
    fun reflectIndex(idx: Int, size: Int): Int {
        if (size <= 1) return 0
        var i = idx
        while (i < 0 || i >= size) {
            i = if (i < 0) -i else 2 * size - 2 - i
        }
        return i.coerceIn(0, size - 1)
    }

    /**
     * Shared MI-GAN ONNX contract:
     * - Inputs: `image` uint8 [1, 3, H, W] RGB NCHW, `mask` uint8 [1, 1, H, W] (`255` = keep original, `0` = fill)
     * - Output: composites ONLY filled pixels (`mask == 0` or `keepAlpha < 1`) back over untouched originals.
     */
    fun runMiganInpainting(
        env: OrtEnvironment,
        session: OrtSession,
        rgbPixels: IntArray,
        maskKeep255Fill0: ByteArray,
        w: Int,
        h: Int,
        preserveKeepPixels: Boolean = true
    ): IntArray {
        val planeSize = w * h
        require(rgbPixels.size == planeSize && maskKeep255Fill0.size == planeSize) {
            "MI-GAN buffer mismatch: expected $planeSize pixels."
        }

        val imageBuf = ByteBuffer.allocateDirect(3 * planeSize)
        val maskBuf = ByteBuffer.allocateDirect(planeSize)

        val gOffset = planeSize
        val bOffset = 2 * planeSize

        for (i in 0 until planeSize) {
            val px = rgbPixels[i]
            imageBuf.put(i, ((px ushr 16) and 0xFF).toByte())
            imageBuf.put(gOffset + i, ((px ushr 8) and 0xFF).toByte())
            imageBuf.put(bOffset + i, (px and 0xFF).toByte())
            maskBuf.put(i, maskKeep255Fill0[i])
        }
        imageBuf.rewind()
        maskBuf.rewind()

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
                            if (preserveKeepPixels && (maskKeep255Fill0[i].toInt() and 0xFF) == 255) {
                                outPixels[i] = rgbPixels[i]
                            } else {
                                val r = outBuf.get(basePos + i).toInt() and 0xFF
                                val g = outBuf.get(basePos + planeSize + i).toInt() and 0xFF
                                val b = outBuf.get(basePos + 2 * planeSize + i).toInt() and 0xFF
                                outPixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                            }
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
                                val idx = rowBase + x
                                if (preserveKeepPixels && (maskKeep255Fill0[idx].toInt() and 0xFF) == 255) {
                                    outPixels[idx] = rgbPixels[idx]
                                } else {
                                    val r = rCh[y][x].toInt() and 0xFF
                                    val g = gCh[y][x].toInt() and 0xFF
                                    val b = bCh[y][x].toInt() and 0xFF
                                    outPixels[idx] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                                }
                            }
                        }
                    }
                    outPixels
                }
            }
        }
    }

    enum class BorderSide { TOP, BOTTOM, LEFT, RIGHT }

    enum class BorderSceneRoute {
        STUDIO_GRADIENT,
        TEXTURE_PATCHMATCH,
        AI_INPAINT
    }

    data class SideEdgeAnalysis(
        val side: BorderSide,
        val localGradEnergy: Float,
        val p90Grad: Float,
        val rowUniformity: Float,
        val stripStdDev: Float,
        val colProfile: IntArray, // Gaussian-smoothed RGB profile along the strip length
        val medianColor: Int,
        val recommendedRoute: BorderSceneRoute
    )

    data class EdgeSidesReport(
        val top: SideEdgeAnalysis,
        val bottom: SideEdgeAnalysis,
        val left: SideEdgeAnalysis,
        val right: SideEdgeAnalysis
    ) {
        fun forSide(side: BorderSide): SideEdgeAnalysis = when (side) {
            BorderSide.TOP -> top
            BorderSide.BOTTOM -> bottom
            BorderSide.LEFT -> left
            BorderSide.RIGHT -> right
        }

        fun worstRoute(): BorderSceneRoute {
            val all = listOf(top.recommendedRoute, bottom.recommendedRoute, left.recommendedRoute, right.recommendedRoute)
            return when {
                BorderSceneRoute.AI_INPAINT in all -> BorderSceneRoute.AI_INPAINT
                BorderSceneRoute.TEXTURE_PATCHMATCH in all -> BorderSceneRoute.TEXTURE_PATCHMATCH
                else -> BorderSceneRoute.STUDIO_GRADIENT
            }
        }
    }

    /**
     * Per-side independent border analyzer (16–24px strip, foreground-mask aware).
     * Uses 1px adjacent local gradient energy (`|L(x+1,y)-L(x,y)|`) instead of global stdDev
     * so smooth studio backdrops & dark-corner vignettes are routed to `STUDIO_GRADIENT`
     * instead of hallucinating blobs in MI-GAN.
     */
    fun analyzeAllSides(
        bitmap: Bitmap,
        stripDepthPx: Int = 20,
        foregroundMask: FloatArray? = null
    ): EdgeSidesReport {
        val w = bitmap.width
        val h = bitmap.height
        val px = IntArray(max(1, w * h))
        if (w > 0 && h > 0) {
            bitmap.getPixels(px, 0, w, 0, 0, w, h)
        }
        return EdgeSidesReport(
            top = analyzeSideBorder(px, w, h, BorderSide.TOP, stripDepthPx, foregroundMask),
            bottom = analyzeSideBorder(px, w, h, BorderSide.BOTTOM, stripDepthPx, foregroundMask),
            left = analyzeSideBorder(px, w, h, BorderSide.LEFT, stripDepthPx, foregroundMask),
            right = analyzeSideBorder(px, w, h, BorderSide.RIGHT, stripDepthPx, foregroundMask)
        )
    }

    fun analyzeSideBorder(
        pixels: IntArray,
        w: Int,
        h: Int,
        side: BorderSide,
        stripDepthPx: Int = 20,
        foregroundMask: FloatArray? = null
    ): SideEdgeAnalysis {
        if (w <= 2 || h <= 2 || pixels.size < w * h) {
            val g = 0xFF808080.toInt()
            return SideEdgeAnalysis(
                side = side,
                localGradEnergy = 0f,
                p90Grad = 0f,
                rowUniformity = 1f,
                stripStdDev = 0f,
                colProfile = IntArray(1) { g },
                medianColor = g,
                recommendedRoute = BorderSceneRoute.STUDIO_GRADIENT
            )
        }

        val isHoriz = (side == BorderSide.TOP || side == BorderSide.BOTTOM)
        val span = if (isHoriz) w else h
        val depth = stripDepthPx.coerceIn(6, max(6, (if (isHoriz) h else w) / 5))
        val colProfileRaw = IntArray(span)
        val stripColors = ArrayList<Int>(span * 2)
        val gradList = ArrayList<Float>(span * depth)

        fun luminance(rgb: Int): Float {
            val r = (rgb ushr 16) and 0xFF
            val g = (rgb ushr 8) and 0xFF
            val b = rgb and 0xFF
            return 0.299f * r + 0.587f * g + 0.114f * b
        }

        fun getPxAt(along: Int, d: Int): Pair<Int, Boolean> {
            val x: Int
            val y: Int
            when (side) {
                BorderSide.TOP -> {
                    x = along; y = d
                }
                BorderSide.BOTTOM -> {
                    x = along; y = h - 1 - d
                }
                BorderSide.LEFT -> {
                    x = d; y = along
                }
                BorderSide.RIGHT -> {
                    x = w - 1 - d; y = along
                }
            }
            val idx = y * w + x
            val fg = foregroundMask != null && idx < foregroundMask.size && foregroundMask[idx] > 0.55f
            return pixels[idx] to fg
        }

        val rBins = IntArray(depth)
        val gBins = IntArray(depth)
        val bBins = IntArray(depth)

        for (i in 0 until span) {
            var count = 0
            for (d in 0 until depth) {
                val (c, isFg) = getPxAt(i, d)
                if (isFg && count > 0) continue
                rBins[count] = (c ushr 16) and 0xFF
                gBins[count] = (c ushr 8) and 0xFF
                bBins[count] = c and 0xFF
                count++
                if (i % 4 == 0 && d % 2 == 0) stripColors.add(c)
            }
            if (count == 0) {
                colProfileRaw[i] = getPxAt(i, 0).first
            } else {
                rBins.sort(0, count)
                gBins.sort(0, count)
                bBins.sort(0, count)
                val mid = count / 2
                colProfileRaw[i] = (0xFF shl 24) or (rBins[mid] shl 16) or (gBins[mid] shl 8) or bBins[mid]
            }
        }

        // Compute 1px adjacent gradient magnitudes across the strip (skipping fg pixels if provided)
        val rowDiffs = ArrayList<Float>(depth)
        for (d in 0 until depth) {
            var rowGradSum = 0f
            var rowGradCnt = 0
            var prevL = luminance(getPxAt(0, d).first)
            for (i in 1 until span) {
                val (c, isFg) = getPxAt(i, d)
                val curL = luminance(c)
                if (!isFg) {
                    val gAlong = abs(curL - prevL)
                    val gPerp = if (d + 1 < depth) abs(curL - luminance(getPxAt(i, d + 1).first)) else 0f
                    val mag = max(gAlong, gPerp * 0.85f)
                    gradList.add(mag)
                    rowGradSum += mag
                    rowGradCnt++
                }
                prevL = curL
            }
            if (rowGradCnt > 0) {
                rowDiffs.add(rowGradSum / rowGradCnt)
            }
        }

        val localGradEnergy: Float
        val p90Grad: Float
        if (gradList.isEmpty()) {
            localGradEnergy = 0f
            p90Grad = 0f
        } else {
            var sum = 0.0
            for (v in gradList) sum += v
            localGradEnergy = (sum / gradList.size).toFloat()
            gradList.sort()
            p90Grad = gradList[((gradList.size - 1) * 0.90f).roundToInt().coerceIn(0, gradList.lastIndex)]
        }

        val rowUniformity = if (rowDiffs.size >= 2) {
            val meanR = rowDiffs.average().toFloat()
            var maxDev = 0f
            for (rd in rowDiffs) maxDev = max(maxDev, abs(rd - meanR))
            (1f - (maxDev / 25f)).coerceIn(0f, 1f)
        } else {
            1f
        }

        // Gaussian-smooth the per-column RGB profile (sigma ~2.5px, radius 5px) so grain never streaks
        val smoothedProfile = gaussianSmoothRgbProfile(colProfileRaw, radius = 5)
        val (medColor, stripStdDev) = computeTrimmedMedianAndStdDev(
            stripColors.ifEmpty { listOf(colProfileRaw[span / 2]) }
        )

        val route = when {
            localGradEnergy < 4.5f && p90Grad < 12f -> BorderSceneRoute.STUDIO_GRADIENT
            localGradEnergy < 10.0f && p90Grad < 25f -> BorderSceneRoute.TEXTURE_PATCHMATCH
            else -> BorderSceneRoute.AI_INPAINT
        }

        return SideEdgeAnalysis(
            side = side,
            localGradEnergy = localGradEnergy,
            p90Grad = p90Grad,
            rowUniformity = rowUniformity,
            stripStdDev = stripStdDev.toFloat(),
            colProfile = smoothedProfile,
            medianColor = medColor,
            recommendedRoute = route
        )
    }

    private fun gaussianSmoothRgbProfile(profile: IntArray, radius: Int): IntArray {
        val n = profile.size
        if (n <= 2 || radius <= 0) return profile.copyOf()
        val out = IntArray(n)
        val weights = FloatArray(radius * 2 + 1)
        val sigma = max(1f, radius * 0.55f)
        var wTotal = 0f
        for (k in -radius..radius) {
            val w = kotlin.math.exp(-(k * k) / (2f * sigma * sigma))
            weights[k + radius] = w
            wTotal += w
        }
        for (i in 0 until n) {
            var r = 0f
            var g = 0f
            var b = 0f
            for (k in -radius..radius) {
                val p = profile[(i + k).coerceIn(0, n - 1)]
                val wt = weights[k + radius]
                r += ((p ushr 16) and 0xFF) * wt
                g += ((p ushr 8) and 0xFF) * wt
                b += (p and 0xFF) * wt
            }
            val ir = (r / wTotal).roundToInt().coerceIn(0, 255)
            val ig = (g / wTotal).roundToInt().coerceIn(0, 255)
            val ib = (b / wTotal).roundToInt().coerceIn(0, 255)
            out[i] = (0xFF shl 24) or (ir shl 16) or (ig shl 8) or ib
        }
        return out
    }

    /**
     * Gaussian-smoothed per-column studio vignette & gradient continuation renderer
     * with ±0.5 subtle spatial dithering (eliminates 8-bit color banding) and 14–22px
     * cosine seam feathering. Preserves all interior original photo pixels 100% crisp.
     */
    fun renderStudioGradientCanvas(
        sourceBitmap: Bitmap,
        outW: Int,
        outH: Int,
        photoRect: RectF,
        report: EdgeSidesReport? = null,
        overrideColor: Int? = null
    ): Bitmap {
        val scaledSrc = scaleBitmapExact(
            sourceBitmap,
            max(1, photoRect.width().roundToInt()),
            max(1, photoRect.height().roundToInt())
        )
        val srcW = scaledSrc.width
        val srcH = scaledSrc.height
        val srcPixels = IntArray(srcW * srcH)
        scaledSrc.getPixels(srcPixels, 0, srcW, 0, 0, srcW, srcH)

        val effectiveReport = if (overrideColor == null) {
            report ?: analyzeAllSides(scaledSrc, stripDepthPx = 20)
        } else {
            null
        }
        if (scaledSrc !== sourceBitmap && !scaledSrc.isRecycled) {
            scaledSrc.recycle()
        }

        val left = photoRect.left.roundToInt()
        val top = photoRect.top.roundToInt()
        val right = left + srcW
        val bottom = top + srcH
        val seamFeatherPx = 18

        val outPixels = IntArray(outW * outH)
        val solidColor = (overrideColor ?: 0) or (0xFF shl 24)

        fun sampleProfile(profile: IntArray, frac: Float): Int {
            if (profile.isEmpty()) return 0xFF808080.toInt()
            if (profile.size == 1) return profile[0]
            val f = frac.coerceIn(0f, 1f) * (profile.size - 1)
            val i0 = f.toInt().coerceIn(0, profile.lastIndex)
            val i1 = min(i0 + 1, profile.lastIndex)
            return lerpRgb(profile[i0], profile[i1], f - i0)
        }

        fun studioPixel(sxRaw: Int, syRaw: Int, canvasX: Int, canvasY: Int): Int {
            if (overrideColor != null) return solidColor
            val rep = effectiveReport!!
            val tx = (sxRaw.toFloat() / max(1, srcW - 1).toFloat()).coerceIn(0f, 1f)
            val ty = (syRaw.toFloat() / max(1, srcH - 1).toFloat()).coerceIn(0f, 1f)

            val dxOut = when {
                sxRaw < 0 -> -sxRaw
                sxRaw >= srcW -> sxRaw - srcW + 1
                else -> 0
            }
            val dyOut = when {
                syRaw < 0 -> -syRaw
                syRaw >= srcH -> syRaw - srcH + 1
                else -> 0
            }

            val baseColor = when {
                dxOut > 0 && dyOut > 0 -> {
                    val hColor = if (syRaw < 0) sampleProfile(rep.top.colProfile, tx) else sampleProfile(rep.bottom.colProfile, tx)
                    val vColor = if (sxRaw < 0) sampleProfile(rep.left.colProfile, ty) else sampleProfile(rep.right.colProfile, ty)
                    val blendW = dyOut.toFloat() / (dxOut + dyOut).toFloat().coerceAtLeast(1f)
                    lerpRgb(vColor, hColor, blendW)
                }
                syRaw < 0 -> sampleProfile(rep.top.colProfile, tx)
                syRaw >= srcH -> sampleProfile(rep.bottom.colProfile, tx)
                sxRaw < 0 -> sampleProfile(rep.left.colProfile, ty)
                else -> sampleProfile(rep.right.colProfile, ty)
            }

            // Very subtle outward falloff toward side median + ±0.5 ordered dither prevents gradient banding
            val dist = max(dxOut, dyOut)
            val targetMed = when {
                syRaw < 0 -> rep.top.medianColor
                syRaw >= srcH -> rep.bottom.medianColor
                sxRaw < 0 -> rep.left.medianColor
                else -> rep.right.medianColor
            }
            val mixMed = lerpRgb(baseColor, targetMed, (dist / 240f).coerceIn(0f, 0.28f))
            val bayer = (((canvasX and 1) shl 1) or (canvasY and 1)) - 1 // -1..2
            val dither = if (bayer >= 1) 1 else if (bayer == 0) 0 else -1
            val r = (((mixMed ushr 16) and 0xFF) + dither).coerceIn(0, 255)
            val g = (((mixMed ushr 8) and 0xFF) + dither).coerceIn(0, 255)
            val b = ((mixMed and 0xFF) + dither).coerceIn(0, 255)
            return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }

        for (y in 0 until outH) {
            val syRaw = y - top
            val sy = syRaw.coerceIn(0, srcH - 1)
            val rowBase = y * outW

            for (x in 0 until outW) {
                val sxRaw = x - left
                val sx = sxRaw.coerceIn(0, srcW - 1)
                val inside = sxRaw in 0 until srcW && syRaw in 0 until srcH
                if (inside) {
                    val orig = srcPixels[sy * srcW + sx]
                    if (overrideColor != null) {
                        outPixels[rowBase + x] = orig
                    } else {
                        val dL = if (left > 0) sxRaw else Int.MAX_VALUE
                        val dR = if (right < outW) (srcW - 1 - sxRaw) else Int.MAX_VALUE
                        val dT = if (top > 0) syRaw else Int.MAX_VALUE
                        val dB = if (bottom < outH) (srcH - 1 - syRaw) else Int.MAX_VALUE
                        val minD = min(min(dL, dR), min(dT, dB))
                        if (minD < seamFeatherPx) {
                            val ext = studioPixel(sxRaw, syRaw, x, y)
                            val w = cosineFeather((minD + 1f) / seamFeatherPx.toFloat())
                            outPixels[rowBase + x] = lerpRgb(ext, orig, w)
                        } else {
                            outPixels[rowBase + x] = orig
                        }
                    }
                } else {
                    outPixels[rowBase + x] = studioPixel(sxRaw, syRaw, x, y)
                }
            }
        }

        return Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).apply {
            setPixels(outPixels, 0, outW, 0, 0, outW, outH)
        }
    }

    /**
     * Multi-scale pure-Kotlin PatchMatch texture synthesis / inpainting (`5x5` patches).
     * Operates strictly on unmasked source regions (`isHole[i] == false`), ideal for stone, grass,
     * fabric, foliage, sky, and wooden tables without blurry smearing or ONNX hallucinations.
     */
    fun runPatchMatchInpaint(
        pixels: IntArray,
        isHole: BooleanArray,
        w: Int,
        h: Int,
        iterations: Int = 4
    ): IntArray {
        val count = w * h
        if (count == 0 || isHole.none { it }) return pixels.copyOf()

        // Scale down to <= 320px for fast multi-scale PatchMatch NNF, then refine/reconstruct at working resolution
        val maxDim = max(w, h)
        val scale = if (maxDim > 320) 320f / maxDim.toFloat() else 1f
        val sw = max(24, (w * scale).roundToInt())
        val sh = max(24, (h * scale).roundToInt())

        val sPixels = IntArray(sw * sh)
        val sHole = BooleanArray(sw * sh)
        for (y in 0 until sh) {
            val oy = ((y.toFloat() / sh) * h).toInt().coerceIn(0, h - 1)
            for (x in 0 until sw) {
                val ox = ((x.toFloat() / sw) * w).toInt().coerceIn(0, w - 1)
                sPixels[y * sw + x] = pixels[oy * w + ox]
                sHole[y * sw + x] = isHole[oy * w + ox]
            }
        }

        val validCoords = ArrayList<Int>(sw * sh)
        for (i in 0 until sw * sh) {
            if (!sHole[i]) validCoords.add(i)
        }
        if (validCoords.isEmpty()) return pixels.copyOf()

        val rng = Random(42L)
        val nnfX = IntArray(sw * sh)
        val nnfY = IntArray(sw * sh)
        val patchRadius = 2 // 5x5 patch

        // Initialize hole pixels with nearest valid coordinates / random valid samples
        val work = sPixels.copyOf()
        for (y in 0 until sh) {
            for (x in 0 until sw) {
                val idx = y * sw + x
                if (!sHole[idx]) {
                    nnfX[idx] = x
                    nnfY[idx] = y
                } else {
                    val sampleIdx = validCoords[rng.nextInt(validCoords.size)]
                    nnfX[idx] = sampleIdx % sw
                    nnfY[idx] = sampleIdx / sw
                    work[idx] = sPixels[sampleIdx]
                }
            }
        }

        fun patchCost(ax: Int, ay: Int, bx: Int, by: Int): Long {
            var cost = 0L
            for (dy in -patchRadius..patchRadius) {
                val ayC = (ay + dy).coerceIn(0, sh - 1)
                val byC = (by + dy).coerceIn(0, sh - 1)
                if (sHole[byC * sw + bx]) return 999_999_999L
                for (dx in -patchRadius..patchRadius) {
                    val axC = (ax + dx).coerceIn(0, sw - 1)
                    val bxC = (bx + dx).coerceIn(0, sw - 1)
                    val bIdx = byC * sw + bxC
                    if (sHole[bIdx]) {
                        cost += 25_000L
                    } else {
                        val pa = work[ayC * sw + axC]
                        val pb = sPixels[bIdx]
                        val dr = ((pa ushr 16) and 0xFF) - ((pb ushr 16) and 0xFF)
                        val dg = ((pa ushr 8) and 0xFF) - ((pb ushr 8) and 0xFF)
                        val db = (pa and 0xFF) - (pb and 0xFF)
                        cost += (dr * dr + dg * dg + db * db).toLong()
                    }
                }
            }
            return cost
        }

        val maxRadius = max(sw, sh) / 2
        for (iter in 0 until iterations) {
            val forward = (iter % 2 == 0)
            val yRange = if (forward) 0 until sh else (sh - 1) downTo 0
            val xRange = if (forward) 0 until sw else (sw - 1) downTo 0
            val step = if (forward) -1 else 1

            for (y in yRange) {
                for (x in xRange) {
                    val idx = y * sw + x
                    if (!sHole[idx]) continue

                    var bestX = nnfX[idx]
                    var bestY = nnfY[idx]
                    var bestCost = patchCost(x, y, bestX, bestY)

                    // Spatial propagation
                    val nx = x + step
                    if (nx in 0 until sw) {
                        val candX = (nnfX[y * sw + nx] - step).coerceIn(0, sw - 1)
                        val candY = nnfY[y * sw + nx]
                        if (!sHole[candY * sw + candX]) {
                            val c = patchCost(x, y, candX, candY)
                            if (c < bestCost) {
                                bestCost = c; bestX = candX; bestY = candY
                            }
                        }
                    }
                    val ny = y + step
                    if (ny in 0 until sh) {
                        val candX = nnfX[ny * sw + x]
                        val candY = (nnfY[ny * sw + x] - step).coerceIn(0, sh - 1)
                        if (!sHole[candY * sw + candX]) {
                            val c = patchCost(x, y, candX, candY)
                            if (c < bestCost) {
                                bestCost = c; bestX = candX; bestY = candY
                            }
                        }
                    }

                    // Decreasing-radius random search
                    var r = maxRadius
                    while (r >= 2) {
                        val rx = (bestX + rng.nextInt(r * 2 + 1) - r).coerceIn(0, sw - 1)
                        val ry = (bestY + rng.nextInt(r * 2 + 1) - r).coerceIn(0, sh - 1)
                        if (!sHole[ry * sw + rx]) {
                            val c = patchCost(x, y, rx, ry)
                            if (c < bestCost) {
                                bestCost = c; bestX = rx; bestY = ry
                            }
                        }
                        r /= 2
                    }

                    nnfX[idx] = bestX
                    nnfY[idx] = bestY
                    work[idx] = sPixels[bestY * sw + bestX]
                }
            }
        }

        // Bilinearly lift synthesized hole regions back to full resolution with crisp preservation of keep pixels
        val out = pixels.copyOf()
        for (y in 0 until h) {
            val fy = ((y.toFloat() / h) * (sh - 1)).coerceIn(0f, (sh - 1).toFloat())
            val y0 = fy.toInt()
            val y1 = min(y0 + 1, sh - 1)
            val wy = fy - y0
            val row = y * w
            for (x in 0 until w) {
                val idx = row + x
                if (!isHole[idx]) continue
                val fx = ((x.toFloat() / w) * (sw - 1)).coerceIn(0f, (sw - 1).toFloat())
                val x0 = fx.toInt()
                val x1 = min(x0 + 1, sw - 1)
                val wx = fx - x0
                val top = lerpRgb(work[y0 * sw + x0], work[y0 * sw + x1], wx)
                val bot = lerpRgb(work[y1 * sw + x0], work[y1 * sw + x1], wx)
                out[idx] = lerpRgb(top, bot, wy)
            }
        }
        return out
    }

    /**
     * Executes LaMa 512x512 ONNX inpainting (both `lama_512_int8.onnx` 4-channel concatenated
     * `[1, 4, 512, 512]` and `lama_fp32.onnx` separate `image` `[1,3,512,512]` + `mask` `[1,1,512,512]`
     * inspected dynamically from [InspectedOrtSession]).
     *
     * Mask contract: `maskFill1Keep0[i] == 1f` means fill/extend/erase; `0f` means keep original.
     */
    fun runLamaInpainting(
        inspected: InspectedOrtSession,
        rgbPixels: IntArray,
        maskFill1Keep0: FloatArray,
        w: Int = 512,
        h: Int = 512
    ): IntArray {
        val planeSize = w * h
        require(rgbPixels.size == planeSize && maskFill1Keep0.size == planeSize)

        val session = inspected.session
        val env = inspected.env
        val inputNames = session.inputNames.toList()
        val inputs = mutableMapOf<String, OnnxTensor>()

        try {
            if (inputNames.size == 1) {
                // Single 4-channel tensor [1, 4, H, W]: ch 0..2 zeroed-in-hole RGB [0..1], ch 3 binary mask (1=fill)
                val inName = inputNames[0]
                val data = FloatArray(4 * planeSize)
                val gOff = planeSize
                val bOff = 2 * planeSize
                val mOff = 3 * planeSize
                for (i in 0 until planeSize) {
                    val m = if (maskFill1Keep0[i] > 0.5f) 1f else 0f
                    val keep = 1f - m
                    val px = rgbPixels[i]
                    data[i] = (((px ushr 16) and 0xFF) / 255f) * keep
                    data[gOff + i] = (((px ushr 8) and 0xFF) / 255f) * keep
                    data[bOff + i] = ((px and 0xFF) / 255f) * keep
                    data[mOff + i] = m
                }
                val shape = longArrayOf(1L, 4L, h.toLong(), w.toLong())
                inputs[inName] = OnnxTensor.createTensor(env, FloatBuffer.wrap(data), shape)
            } else {
                // Dual input (`image` [1,3,H,W] + `mask` [1,1,H,W])
                val imageName = inputNames.firstOrNull {
                    it.contains("img", ignoreCase = true) || it.contains("image", ignoreCase = true)
                } ?: inputNames[0]
                val maskName = inputNames.firstOrNull {
                    it.contains("mask", ignoreCase = true)
                } ?: inputNames[1]

                val imgData = FloatArray(3 * planeSize)
                val mskData = FloatArray(planeSize)
                val gOff = planeSize
                val bOff = 2 * planeSize
                for (i in 0 until planeSize) {
                    val m = if (maskFill1Keep0[i] > 0.5f) 1f else 0f
                    val px = rgbPixels[i]
                    imgData[i] = ((px ushr 16) and 0xFF) / 255f
                    imgData[gOff + i] = ((px ushr 8) and 0xFF) / 255f
                    imgData[bOff + i] = (px and 0xFF) / 255f
                    mskData[i] = m
                }
                inputs[imageName] = OnnxTensor.createTensor(
                    env, FloatBuffer.wrap(imgData), longArrayOf(1L, 3L, h.toLong(), w.toLong())
                )
                inputs[maskName] = OnnxTensor.createTensor(
                    env, FloatBuffer.wrap(mskData), longArrayOf(1L, 1L, h.toLong(), w.toLong())
                )
            }

            session.run(inputs).use { results ->
                val outTensor = results[0] as OnnxTensor
                val fb = outTensor.floatBuffer
                val flat = FloatArray(3 * planeSize)
                if (fb != null && fb.remaining() >= 3 * planeSize) {
                    fb.get(flat, 0, 3 * planeSize)
                } else {
                    @Suppress("UNCHECKED_CAST")
                    val nested = outTensor.value as Array<Array<Array<FloatArray>>>
                    var idx = 0
                    for (c in 0 until 3) {
                        for (y in 0 until h) {
                            System.arraycopy(nested[0][c][y], 0, flat, idx, w)
                            idx += w
                        }
                    }
                }

                // Detect [0..1] vs [0..255] dynamic output range
                var maxSample = 0f
                val step = max(1, flat.size / 128)
                var k = 0
                while (k < flat.size) {
                    if (flat[k] > maxSample) maxSample = flat[k]
                    k += step
                }
                val mult = if (maxSample > 2.0f) 1f else 255f

                val outPixels = IntArray(planeSize)
                val gOff = planeSize
                val bOff = 2 * planeSize
                for (i in 0 until planeSize) {
                    val r = (flat[i] * mult).roundToInt().coerceIn(0, 255)
                    val g = (flat[gOff + i] * mult).roundToInt().coerceIn(0, 255)
                    val b = (flat[bOff + i] * mult).roundToInt().coerceIn(0, 255)
                    outPixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
                return outPixels
            }
        } finally {
            inputs.values.forEach { tensor ->
                try {
                    tensor.close()
                } catch (_: Throwable) {
                }
            }
        }
    }

    /**
     * Post-AI Anti-Hallucination & Vignette Guard:
     * When AI extends an image that has a smooth border strip, detects sudden unnatural
     * floating high-contrast artifacts far from the photo edge and blends those regions cleanly
     * back to the smooth studio gradient baseline.
     */
    fun applyPostAiVignetteGuard(
        aiPixels: IntArray,
        gradientBaselinePixels: IntArray,
        visRect: Rect,
        outW: Int,
        outH: Int,
        sideReport: EdgeSidesReport
    ): IntArray {
        val out = aiPixels.copyOf()
        for (y in 0 until outH) {
            val row = y * outW
            for (x in 0 until outW) {
                if (x in visRect.left until visRect.right && y in visRect.top until visRect.bottom) continue
                val idx = row + x
                val side = when {
                    y < visRect.top -> BorderSide.TOP
                    y >= visRect.bottom -> BorderSide.BOTTOM
                    x < visRect.left -> BorderSide.LEFT
                    else -> BorderSide.RIGHT
                }
                val info = sideReport.forSide(side)
                if (info.stripStdDev < 22f) {
                    val aiP = out[idx]
                    val baseP = gradientBaselinePixels[idx]
                    val dr = abs(((aiP ushr 16) and 0xFF) - ((baseP ushr 16) and 0xFF))
                    val dg = abs(((aiP ushr 8) and 0xFF) - ((baseP ushr 8) and 0xFF))
                    val db = abs((aiP and 0xFF) - (baseP and 0xFF))
                    val diff = (dr + dg + db) / 3f
                    if (diff > 24f) {
                        val t = ((diff - 24f) / 32f).coerceIn(0f, 1f)
                        out[idx] = lerpRgb(aiP, baseP, t)
                    }
                }
            }
        }
        return out
    }

    /**
     * Smooth cosine curve `0.5 * (1 - cos(pi * t))` for seamless transitions.
     */
    fun cosineFeather(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return (0.5 * (1.0 - cos(PI * c))).toFloat()
    }

    fun lerpRgb(a: Int, b: Int, t: Float): Int {
        val clamped = t.coerceIn(0f, 1f)
        val inv = 1f - clamped
        val r = (((a ushr 16) and 0xFF) * inv + ((b ushr 16) and 0xFF) * clamped).roundToInt().coerceIn(0, 255)
        val g = (((a ushr 8) and 0xFF) * inv + ((b ushr 8) and 0xFF) * clamped).roundToInt().coerceIn(0, 255)
        val bl = ((a and 0xFF) * inv + (b and 0xFF) * clamped).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
    }

    private fun scaleBitmapExact(bmp: Bitmap, targetW: Int, targetH: Int): Bitmap {
        return if (bmp.width == targetW && bmp.height == targetH) {
            bmp
        } else {
            Bitmap.createScaledBitmap(bmp, targetW, targetH, true)
        }
    }

    /**
     * Fast separable box blur (3 passes approximate Gaussian) on an ARGB IntArray.
     */
    fun boxBlurArgbInPlace(pixels: IntArray, w: Int, h: Int, radius: Int) {
        if (radius <= 0 || w <= 1 || h <= 1) return
        val size = w * h
        val temp = IntArray(size)
        val r = radius.coerceIn(1, 64)
        val window = r * 2 + 1

        repeat(2) {
            // Horizontal
            for (y in 0 until h) {
                val row = y * w
                var rSum = 0
                var gSum = 0
                var bSum = 0
                for (k in -r..r) {
                    val p = pixels[row + k.coerceIn(0, w - 1)]
                    rSum += (p ushr 16) and 0xFF
                    gSum += (p ushr 8) and 0xFF
                    bSum += p and 0xFF
                }
                for (x in 0 until w) {
                    temp[row + x] = (0xFF shl 24) or ((rSum / window) shl 16) or ((gSum / window) shl 8) or (bSum / window)
                    val add = pixels[row + (x + r + 1).coerceIn(0, w - 1)]
                    val rem = pixels[row + (x - r).coerceIn(0, w - 1)]
                    rSum += ((add ushr 16) and 0xFF) - ((rem ushr 16) and 0xFF)
                    gSum += ((add ushr 8) and 0xFF) - ((rem ushr 8) and 0xFF)
                    bSum += (add and 0xFF) - (rem and 0xFF)
                }
            }
            // Vertical
            for (x in 0 until w) {
                var rSum = 0
                var gSum = 0
                var bSum = 0
                for (k in -r..r) {
                    val p = temp[k.coerceIn(0, h - 1) * w + x]
                    rSum += (p ushr 16) and 0xFF
                    gSum += (p ushr 8) and 0xFF
                    bSum += p and 0xFF
                }
                for (y in 0 until h) {
                    pixels[y * w + x] = (0xFF shl 24) or ((rSum / window) shl 16) or ((gSum / window) shl 8) or (bSum / window)
                    val add = temp[(y + r + 1).coerceIn(0, h - 1) * w + x]
                    val rem = temp[(y - r).coerceIn(0, h - 1) * w + x]
                    rSum += ((add ushr 16) and 0xFF) - ((rem ushr 16) and 0xFF)
                    gSum += ((add ushr 8) and 0xFF) - ((rem ushr 8) and 0xFF)
                    bSum += (add and 0xFF) - (rem and 0xFF)
                }
            }
        }
    }

    /**
     * Edge-preserving 3x3 bilateral denoise filter that removes noise/grain while keeping sharp lines.
     */
    fun applyEdgePreservingDenoise(source: Bitmap, strength: Float = 0.55f): Bitmap {
        val w = source.width
        val h = source.height
        val s = strength.coerceIn(0f, 1f)
        if (w < 3 || h < 3 || s <= 0.01f) return source.copy(Bitmap.Config.ARGB_8888, false)

        val src = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)
        val dst = src.copyOf()

        val colorThreshold = (18f + s * 42f)
        val threshSq = colorThreshold * colorThreshold

        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val center = src[row + x]
                val a = (center ushr 24) and 0xFF
                val cR = (center ushr 16) and 0xFF
                val cG = (center ushr 8) and 0xFF
                val cB = center and 0xFF

                var sumR = cR * 2.0
                var sumG = cG * 2.0
                var sumB = cB * 2.0
                var wSum = 2.0

                for (dy in -1..1) {
                    val nRow = (y + dy) * w
                    for (dx in -1..1) {
                        if (dx == 0 && dy == 0) continue
                        val n = src[nRow + x + dx]
                        val nR = (n ushr 16) and 0xFF
                        val nG = (n ushr 8) and 0xFF
                        val nB = n and 0xFF
                        val dr = nR - cR
                        val dg = nG - cG
                        val db = nB - cB
                        val distSq = (dr * dr + dg * dg + db * db) / 3.0
                        if (distSq < threshSq) {
                            val wt = (1.0 - distSq / threshSq) * s
                            sumR += nR * wt
                            sumG += nG * wt
                            sumB += nB * wt
                            wSum += wt
                        }
                    }
                }

                val oR = (sumR / wSum).roundToInt().coerceIn(0, 255)
                val oG = (sumG / wSum).roundToInt().coerceIn(0, 255)
                val oB = (sumB / wSum).roundToInt().coerceIn(0, 255)
                dst[row + x] = (a shl 24) or (oR shl 16) or (oG shl 8) or oB
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(dst, 0, w, 0, 0, w, h)
        }
    }

    /**
     * Unsharp mask sharpening filter preserving alpha.
     */
    fun applyUnsharpMask(source: Bitmap, amount: Float = 0.45f): Bitmap {
        val w = source.width
        val h = source.height
        val amt = amount.coerceIn(0f, 1.5f)
        if (w < 3 || h < 3 || amt <= 0.01f) return source.copy(Bitmap.Config.ARGB_8888, false)

        val src = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)
        val blurred = src.copyOf()
        boxBlurArgbInPlace(blurred, w, h, radius = 1)

        for (i in src.indices) {
            val orig = src[i]
            val blur = blurred[i]
            val a = (orig ushr 24) and 0xFF
            val oR = (orig ushr 16) and 0xFF
            val oG = (orig ushr 8) and 0xFF
            val oB = orig and 0xFF
            val bR = (blur ushr 16) and 0xFF
            val bG = (blur ushr 8) and 0xFF
            val bB = blur and 0xFF

            val r = (oR + (oR - bR) * amt).roundToInt().coerceIn(0, 255)
            val g = (oG + (oG - bG) * amt).roundToInt().coerceIn(0, 255)
            val b = (oB + (oB - bB) * amt).roundToInt().coerceIn(0, 255)
            blurred[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }

        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(blurred, 0, w, 0, 0, w, h)
        }
    }

    /**
     * Applies Brightness (-0.5..0.5), Contrast (0.5..1.6), Warmth (-0.5..0.5),
     * Optional Sharpness (0..1f), and Optional High-Contrast B&W Signature threshold mode.
     */
    fun applyRetouchInPlace(
        pixels: IntArray,
        w: Int,
        h: Int,
        brightness: Float = 0f,
        contrast: Float = 1f,
        warmth: Float = 0f,
        sharpness: Float = 0f,
        bwSignatureMode: Boolean = false
    ) {
        val brightShift = brightness * 110f
        val contrastMul = contrast.coerceIn(0.4f, 2.0f)
        val warmR = warmth * 42f
        val warmB = -warmth * 42f

        for (i in pixels.indices) {
            val px = pixels[i]
            val a = (px ushr 24) and 0xFF
            var r = (((px ushr 16) and 0xFF) - 128f) * contrastMul + 128f + brightShift + warmR
            var g = (((px ushr 8) and 0xFF) - 128f) * contrastMul + 128f + brightShift
            var b = ((px and 0xFF) - 128f) * contrastMul + 128f + brightShift + warmB

            if (bwSignatureMode) {
                val lum = (0.299f * r + 0.587f * g + 0.114f * b).coerceIn(0f, 255f)
                // Clean white paper + crisp dark ink for scanned signatures/documents
                val cleanLum = when {
                    lum > 185f -> 255
                    lum < 115f -> 15
                    else -> ((lum - 115f) / 70f * 240f + 15f).roundToInt().coerceIn(0, 255)
                }
                pixels[i] = (a shl 24) or (cleanLum shl 16) or (cleanLum shl 8) or cleanLum
            } else {
                val ir = r.roundToInt().coerceIn(0, 255)
                val ig = g.roundToInt().coerceIn(0, 255)
                val ib = b.roundToInt().coerceIn(0, 255)
                pixels[i] = (a shl 24) or (ir shl 16) or (ig shl 8) or ib
            }
        }

        if (sharpness > 0.02f && w >= 3 && h >= 3) {
            val amt = (sharpness * 0.9f).coerceIn(0f, 1.2f)
            val blurred = pixels.copyOf()
            boxBlurArgbInPlace(blurred, w, h, radius = 1)
            for (i in pixels.indices) {
                val orig = pixels[i]
                val blur = blurred[i]
                val a = (orig ushr 24) and 0xFF
                val oR = (orig ushr 16) and 0xFF
                val oG = (orig ushr 8) and 0xFF
                val oB = orig and 0xFF
                val bR = (blur ushr 16) and 0xFF
                val bG = (blur ushr 8) and 0xFF
                val bB = blur and 0xFF
                val nr = (oR + (oR - bR) * amt).roundToInt().coerceIn(0, 255)
                val ng = (oG + (oG - bG) * amt).roundToInt().coerceIn(0, 255)
                val nb = (oB + (oB - bB) * amt).roundToInt().coerceIn(0, 255)
                pixels[i] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
            }
        }
    }

    /**
     * Encodes [bitmap] to JPEG and writes exact JFIF APP0 DPI density (`200` or `300` DPI).
     */
    fun encodeJpegWithDpi(bitmap: Bitmap, quality: Int, dpi: Int): ByteArray {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(1, 100), baos)
        val raw = baos.toByteArray()
        return patchJpegJfifDpi(raw, dpi)
    }

    /**
     * Patches or inserts a JFIF APP0 header (`units = 1` DPI, `Xdensity = dpi`, `Ydensity = dpi`)
     * into valid JPEG bytes.
     */
    fun patchJpegJfifDpi(jpegBytes: ByteArray, dpi: Int): ByteArray {
        if (jpegBytes.size < 20) return jpegBytes
        if (jpegBytes[0] != 0xFF.toByte() || jpegBytes[1] != 0xD8.toByte()) return jpegBytes
        val safeDpi = dpi.coerceIn(72, 1200)
        val dpiHi = ((safeDpi ushr 8) and 0xFF).toByte()
        val dpiLo = (safeDpi and 0xFF).toByte()

        // Standard Android JPEG starts with FF D8 FF E0 <lenHi> <lenLo> 'J' 'F' 'I' 'F' 0x00 ...
        if (jpegBytes[2] == 0xFF.toByte() &&
            jpegBytes[3] == 0xE0.toByte() &&
            jpegBytes[6] == 'J'.code.toByte() &&
            jpegBytes[7] == 'F'.code.toByte() &&
            jpegBytes[8] == 'I'.code.toByte() &&
            jpegBytes[9] == 'F'.code.toByte() &&
            jpegBytes[10] == 0x00.toByte()
        ) {
            val out = jpegBytes.copyOf()
            out[13] = 0x01.toByte() // Units: dots per inch
            out[14] = dpiHi
            out[15] = dpiLo
            out[16] = dpiHi
            out[17] = dpiLo
            return out
        }

        // Insert a 18-byte JFIF APP0 segment immediately after SOI (FF D8)
        val app0 = byteArrayOf(
            0xFF.toByte(), 0xE0.toByte(),
            0x00, 0x10,
            'J'.code.toByte(), 'F'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 0x00,
            0x01, 0x01,
            0x01, // DPI units
            dpiHi, dpiLo,
            dpiHi, dpiLo,
            0x00, 0x00
        )
        return ByteArray(2 + app0.size + (jpegBytes.size - 2)).apply {
            this[0] = jpegBytes[0]
            this[1] = jpegBytes[1]
            System.arraycopy(app0, 0, this, 2, app0.size)
            System.arraycopy(jpegBytes, 2, this, 2 + app0.size, jpegBytes.size - 2)
        }
    }

    /**
     * Encodes [bitmap] to PNG with an accurate `pHYs` chunk specifying [dpi] (dots per inch).
     */
    fun encodePngWithDpi(bitmap: Bitmap, dpi: Int): ByteArray {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
        return injectPngPhysChunk(baos.toByteArray(), dpi)
    }

    fun injectPngPhysChunk(pngBytes: ByteArray, dpi: Int): ByteArray {
        // PNG signature (8 bytes) + IHDR chunk (4 len + 4 'IHDR' + 13 data + 4 crc = 25 bytes) = offset 33
        if (pngBytes.size < 33) return pngBytes
        val ppm = ((dpi.coerceIn(72, 1200) / 0.0254)).roundToInt()

        val chunkData = ByteArray(13)
        chunkData[0] = 'p'.code.toByte()
        chunkData[1] = 'H'.code.toByte()
        chunkData[2] = 'Y'.code.toByte()
        chunkData[3] = 's'.code.toByte()
        // X pixels per unit (4 bytes big endian)
        chunkData[4] = ((ppm ushr 24) and 0xFF).toByte()
        chunkData[5] = ((ppm ushr 16) and 0xFF).toByte()
        chunkData[6] = ((ppm ushr 8) and 0xFF).toByte()
        chunkData[7] = (ppm and 0xFF).toByte()
        // Y pixels per unit (4 bytes big endian)
        chunkData[8] = chunkData[4]
        chunkData[9] = chunkData[5]
        chunkData[10] = chunkData[6]
        chunkData[11] = chunkData[7]
        // Unit specifier: 1 = meter
        chunkData[12] = 0x01

        val crc = CRC32().apply { update(chunkData) }.value
        val physChunk = ByteArray(4 + 13 + 4).apply {
            this[0] = 0
            this[1] = 0
            this[2] = 0
            this[3] = 9
            System.arraycopy(chunkData, 0, this, 4, chunkData.size)
            this[17] = ((crc ushr 24) and 0xFF).toByte()
            this[18] = ((crc ushr 16) and 0xFF).toByte()
            this[19] = ((crc ushr 8) and 0xFF).toByte()
            this[20] = (crc and 0xFF).toByte()
        }

        return ByteArray(pngBytes.size + physChunk.size).apply {
            System.arraycopy(pngBytes, 0, this, 0, 33)
            System.arraycopy(physChunk, 0, this, 33, physChunk.size)
            System.arraycopy(pngBytes, 33, this, 33 + physChunk.size, pngBytes.size - 33)
        }
    }

    /**
     * Binary searches JPEG quality (and steps dimensions down only if minimum quality still exceeds
     * [targetKb]) so the resulting JFIF-tagged JPEG is <= `targetKb * 1024` bytes.
     */
    fun compressJpegToTargetKb(
        bitmap: Bitmap,
        targetKb: Int,
        dpi: Int = 300
    ): EncodedPhotoResult {
        val maxBytes = max(4, targetKb) * 1024
        var workBmp = bitmap
        var ownsWork = false

        try {
            for (scaleAttempt in 0..4) {
                var low = 12
                var high = 98
                var bestBytes: ByteArray? = null
                var bestQuality = low

                val highAttempt = encodeJpegWithDpi(workBmp, high, dpi)
                if (highAttempt.size <= maxBytes) {
                    return EncodedPhotoResult(
                        bytes = highAttempt,
                        qualityUsed = high,
                        width = workBmp.width,
                        height = workBmp.height
                    )
                }

                while (low <= high) {
                    val mid = (low + high) / 2
                    val encoded = encodeJpegWithDpi(workBmp, mid, dpi)
                    if (encoded.size <= maxBytes) {
                        bestBytes = encoded
                        bestQuality = mid
                        low = mid + 1
                    } else {
                        high = mid - 1
                    }
                }

                if (bestBytes != null) {
                    return EncodedPhotoResult(
                        bytes = bestBytes,
                        qualityUsed = bestQuality,
                        width = workBmp.width,
                        height = workBmp.height
                    )
                }

                // Even q=12 exceeded maxBytes: scale dimensions down ~82% and retry
                val nextW = max(64, (workBmp.width * 0.82f).roundToInt())
                val nextH = max(64, (workBmp.height * 0.82f).roundToInt())
                if (nextW == workBmp.width && nextH == workBmp.height) break
                val scaled = Bitmap.createScaledBitmap(workBmp, nextW, nextH, true)
                if (ownsWork && !workBmp.isRecycled) workBmp.recycle()
                workBmp = scaled
                ownsWork = true
            }

            val fallback = encodeJpegWithDpi(workBmp, 12, dpi)
            return EncodedPhotoResult(
                bytes = fallback,
                qualityUsed = 12,
                width = workBmp.width,
                height = workBmp.height
            )
        } finally {
            if (ownsWork && workBmp !== bitmap && !workBmp.isRecycled) {
                workBmp.recycle()
            }
        }
    }

    /**
     * Saves encoded image bytes (JPG/PNG with DPI/EXIF metadata preserved) into
     * `Pictures/GlassFinderStudio` via MediaStore with zero broad storage permissions.
     */
    suspend fun saveImageBytesToGallery(
        context: Context,
        bytes: ByteArray,
        fileNamePrefix: String,
        format: ExtenderOutputFormat
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "${fileNamePrefix}_${timestamp}.${format.extension}"

            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, STUDIO_GALLERY_REL_PATH)
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext Result.failure(IllegalStateException("Unable to create gallery entry."))

            resolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
                out.flush()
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

    /**
     * Saves a generated PDF file via MediaStore (`Documents/GlassFinderStudio` on Android 10+)
     * and returns the saved display name.
     */
    suspend fun savePdfBytesToDocuments(
        context: Context,
        pdfBytes: ByteArray,
        fileNamePrefix: String = "GlassFinder_PrintSheet"
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "${fileNamePrefix}_${timestamp}.pdf"

            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Files.getContentUri("external")
            }

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, STUDIO_DOCS_REL_PATH)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(collection, values)
                ?: return@withContext Result.failure(IllegalStateException("Unable to create PDF document entry."))

            resolver.openOutputStream(uri)?.use { out ->
                out.write(pdfBytes)
                out.flush()
            } ?: return@withContext Result.failure(IllegalStateException("Unable to write PDF stream."))

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            Result.success(fileName)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Writes raw file bytes to app cache and opens Android's Share sheet via FileProvider.
     */
    suspend fun shareBytes(
        context: Context,
        bytes: ByteArray,
        fileNamePrefix: String,
        extension: String,
        mimeType: String,
        chooserTitle: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.cacheDir, "studio_shares").apply { mkdirs() }
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val shareFile = File(dir, "${fileNamePrefix}_${timestamp}.${extension}")
            FileOutputStream(shareFile).use { out ->
                out.write(bytes)
                out.flush()
            }

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.provider",
                shareFile
            )

            withContext(Dispatchers.Main) {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = mimeType
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(shareIntent, chooserTitle))
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // -----------------------------------------------------------------------------------------
    // UNIFIED PICSART-STYLE PHOTO EDITOR HELPERS
    // -----------------------------------------------------------------------------------------

    /**
     * Builds an Android [ColorMatrix] combining linear [AdjustParams] controls (brightness,
     * contrast, exposure, saturation, warmth, tint, color balance) with the linear tone curve
     * of the chosen [FilterPreset]. Used for instant 60fps GPU-composited previews via
     * `ColorFilter.colorMatrix(...)` and for fast pixel commits.
     */
    fun buildAdjustColorMatrix(params: AdjustParams, filter: FilterPreset): ColorMatrix {
        val result = ColorMatrix()

        // Exposure acts as multiplicative EV stop gain
        val exposureMul = Math.pow(2.0, (params.exposure * 1.15f).toDouble()).toFloat()
        val contrastScale = (1f + params.contrast * 0.72f).coerceIn(0.25f, 2.2f)
        val combinedGain = exposureMul * contrastScale
        val contrastTranslate = (-0.5f * contrastScale + 0.5f) * 255f
        val brightnessShift = params.brightness * 92f

        val warm = params.warmth * 28f
        val tintShift = params.tint * 22f
        val rGain = (1f + params.colorBalanceR * 0.7f).coerceIn(0.4f, 1.8f)
        val gGain = (1f + params.colorBalanceG * 0.7f).coerceIn(0.4f, 1.8f)
        val bGain = (1f + params.colorBalanceB * 0.7f).coerceIn(0.4f, 1.8f)

        val tone = ColorMatrix(
            floatArrayOf(
                combinedGain * rGain, 0f, 0f, 0f, contrastTranslate + brightnessShift + warm + tintShift * 0.35f,
                0f, combinedGain * gGain, 0f, 0f, contrastTranslate + brightnessShift - tintShift * 0.45f,
                0f, 0f, combinedGain * bGain, 0f, contrastTranslate + brightnessShift - warm + tintShift * 0.35f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        result.postConcat(tone)

        // Saturation
        val sat = (1f + params.saturation).coerceIn(0f, 2.5f)
        if (abs(sat - 1f) > 0.004f) {
            val satMatrix = ColorMatrix().apply { setSaturation(sat) }
            result.postConcat(satMatrix)
        }

        // Preset linear matrix
        val presetMatrix = buildFilterPresetMatrix(filter)
        if (presetMatrix != null) {
            result.postConcat(presetMatrix)
        }

        return result
    }

    private fun buildFilterPresetMatrix(filter: FilterPreset): ColorMatrix? {
        return when (filter) {
            FilterPreset.ORIGINAL,
            FilterPreset.POSTERIZE,
            FilterPreset.GAUSSIAN_BLUR,
            FilterPreset.COLOR_SPLASH -> null

            FilterPreset.CRISP_PRINT -> ColorMatrix(
                floatArrayOf(
                    1.10f, 0f, 0f, 0f, -8f,
                    0f, 1.10f, 0f, 0f, -8f,
                    0f, 0f, 1.12f, 0f, -8f,
                    0f, 0f, 0f, 1f, 0f
                )
            )

            FilterPreset.STUDIO_BRIGHT -> ColorMatrix(
                floatArrayOf(
                    1.06f, 0f, 0f, 0f, 14f,
                    0f, 1.06f, 0f, 0f, 14f,
                    0f, 0f, 1.08f, 0f, 18f,
                    0f, 0f, 0f, 1f, 0f
                )
            )

            FilterPreset.COOL_STUDIO -> ColorMatrix(
                floatArrayOf(
                    0.94f, 0f, 0f, 0f, -4f,
                    0f, 1.00f, 0f, 0f, 2f,
                    0f, 0f, 1.14f, 0f, 16f,
                    0f, 0f, 0f, 1f, 0f
                )
            )

            FilterPreset.WARM_STUDIO -> ColorMatrix(
                floatArrayOf(
                    1.12f, 0f, 0f, 0f, 14f,
                    0f, 1.03f, 0f, 0f, 4f,
                    0f, 0f, 0.90f, 0f, -10f,
                    0f, 0f, 0f, 1f, 0f
                )
            )

            FilterPreset.BW -> ColorMatrix().apply { setSaturation(0f) }

            FilterPreset.HIGH_CONTRAST_INK -> ColorMatrix().apply {
                setSaturation(0f)
                postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            1.55f, 0f, 0f, 0f, -72f,
                            0f, 1.55f, 0f, 0f, -72f,
                            0f, 0f, 1.55f, 0f, -72f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }

            FilterPreset.VINTAGE -> ColorMatrix(
                floatArrayOf(
                    0.88f, 0.24f, 0.08f, 0f, 14f,
                    0.12f, 0.82f, 0.08f, 0f, 8f,
                    0.06f, 0.14f, 0.66f, 0f, 16f,
                    0f, 0f, 0f, 1f, 0f
                )
            )

            FilterPreset.SEPIA -> ColorMatrix(
                floatArrayOf(
                    0.393f, 0.769f, 0.189f, 0f, 0f,
                    0.349f, 0.686f, 0.168f, 0f, 0f,
                    0.272f, 0.534f, 0.131f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )

            FilterPreset.MATTE_FADE -> ColorMatrix(
                floatArrayOf(
                    0.84f, 0f, 0f, 0f, 28f,
                    0f, 0.84f, 0f, 0f, 26f,
                    0f, 0f, 0.82f, 0f, 32f,
                    0f, 0f, 0f, 1f, 0f
                )
            )

            FilterPreset.HDR_POP -> ColorMatrix().apply {
                setSaturation(1.38f)
                postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            1.18f, 0f, 0f, 0f, -20f,
                            0f, 1.18f, 0f, 0f, -20f,
                            0f, 0f, 1.18f, 0f, -20f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }

            FilterPreset.DRAMATIC -> ColorMatrix().apply {
                setSaturation(0.72f)
                postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            1.34f, 0f, 0f, 0f, -44f,
                            0f, 1.32f, 0f, 0f, -44f,
                            0f, 0f, 1.30f, 0f, -40f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }

            FilterPreset.PASTEL -> ColorMatrix().apply {
                setSaturation(0.78f)
                postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            0.94f, 0f, 0f, 0f, 26f,
                            0f, 0.92f, 0f, 0f, 24f,
                            0f, 0f, 0.96f, 0f, 30f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }

            FilterPreset.RETRO -> ColorMatrix(
                floatArrayOf(
                    1.06f, 0.08f, -0.04f, 0f, 10f,
                    0.04f, 0.98f, 0.06f, 0f, 4f,
                    -0.05f, 0.10f, 0.86f, 0f, 22f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        }
    }

    /**
     * Commits [AdjustParams] + [FilterPreset] into a new ARGB_8888 bitmap off the UI thread.
     * Applies linear matrix first, then non-linear passes (highlights, shadows, vibrance,
     * clarity, fade, vignette, grain, sharpness, posterize, blur, or color splash).
     */
    suspend fun applyAdjustAndFilterToBitmap(
        source: Bitmap,
        params: AdjustParams,
        filter: FilterPreset,
        splashColorArgb: Int = Color.parseColor("#2563EB")
    ): Bitmap = withContext(Dispatchers.Default) {
        if (source.isRecycled) return@withContext source
        if (params.isIdentity() && filter == FilterPreset.ORIGINAL) {
            return@withContext source.copy(Bitmap.Config.ARGB_8888, true)
        }

        val w = source.width
        val h = source.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(buildAdjustColorMatrix(params, filter))
        }
        canvas.drawBitmap(source, 0f, 0f, paint)

        val needsSpecialFilter = filter.requiresPixelPass
        val needsExtraAdjust = params.needsPixelCommitOnly()

        if (needsExtraAdjust || needsSpecialFilter) {
            val pixels = IntArray(w * h)
            out.getPixels(pixels, 0, w, 0, 0, w, h)

            // Non-linear tone controls: highlights, shadows, vibrance, fade, grain, vignette
            if (needsExtraAdjust) {
                val hl = params.highlights
                val sh = params.shadows
                val vib = params.vibrance
                val fadeAmt = params.fade.coerceIn(0f, 1f)
                val grainAmt = params.grain.coerceIn(0f, 1f) * 32f
                val vigAmt = params.vignette.coerceIn(0f, 1f)
                val cx = w * 0.5f
                val cy = h * 0.5f
                val maxR2 = (cx * cx + cy * cy).coerceAtLeast(1f)
                val rng = Random(42L)

                for (y in 0 until h) {
                    val dy = y - cy
                    val dy2 = dy * dy
                    val rowOff = y * w
                    for (x in 0 until w) {
                        val idx = rowOff + x
                        val px = pixels[idx]
                        val a = px ushr 24
                        if (a == 0) continue
                        var r = ((px ushr 16) and 0xFF).toFloat()
                        var g = ((px ushr 8) and 0xFF).toFloat()
                        var b = (px and 0xFF).toFloat()

                        val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                        if (abs(hl) > 0.004f && lum > 0.45f) {
                            val weight = ((lum - 0.45f) / 0.55f).coerceIn(0f, 1f)
                            val delta = hl * weight * 70f
                            r += delta; g += delta; b += delta
                        }
                        if (abs(sh) > 0.004f && lum < 0.55f) {
                            val weight = ((0.55f - lum) / 0.55f).coerceIn(0f, 1f)
                            val delta = sh * weight * 70f
                            r += delta; g += delta; b += delta
                        }
                        if (abs(vib) > 0.004f) {
                            val maxC = max(r, max(g, b))
                            val minC = min(r, min(g, b))
                            val sat = if (maxC > 1f) (maxC - minC) / maxC else 0f
                            val boost = vib * (1f - sat) * 0.65f
                            val avg = (r + g + b) / 3f
                            r += (r - avg) * boost
                            g += (g - avg) * boost
                            b += (b - avg) * boost
                        }
                        if (fadeAmt > 0.004f) {
                            val lift = fadeAmt * 38f
                            val scale = 1f - fadeAmt * 0.16f
                            r = r * scale + lift
                            g = g * scale + lift
                            b = b * scale + lift
                        }
                        if (vigAmt > 0.004f) {
                            val dx = x - cx
                            val dNorm = ((dx * dx + dy2) / maxR2).coerceIn(0f, 1f)
                            val falloff = (1f - vigAmt * 0.72f * dNorm * dNorm).coerceIn(0.15f, 1f)
                            r *= falloff; g *= falloff; b *= falloff
                        }
                        if (grainAmt > 0.4f) {
                            val n = (rng.nextFloat() - 0.5f) * 2f * grainAmt
                            r += n; g += n; b += n
                        }
                        pixels[idx] = (a shl 24) or
                            (r.roundToInt().coerceIn(0, 255) shl 16) or
                            (g.roundToInt().coerceIn(0, 255) shl 8) or
                            b.roundToInt().coerceIn(0, 255)
                    }
                }
            }

            when (filter) {
                FilterPreset.POSTERIZE -> {
                    val levels = 5
                    val step = 255f / (levels - 1)
                    for (i in pixels.indices) {
                        val px = pixels[i]
                        val a = px ushr 24
                        val r = (((px ushr 16) and 0xFF) / step).roundToInt() * step
                        val g = (((px ushr 8) and 0xFF) / step).roundToInt() * step
                        val b = ((px and 0xFF) / step).roundToInt() * step
                        pixels[i] = (a shl 24) or
                            (r.roundToInt().coerceIn(0, 255) shl 16) or
                            (g.roundToInt().coerceIn(0, 255) shl 8) or
                            b.roundToInt().coerceIn(0, 255)
                    }
                }
                FilterPreset.GAUSSIAN_BLUR -> {
                    val radius = (min(w, h) * 0.012f).roundToInt().coerceIn(2, 16)
                    boxBlurArgbInPlace(pixels, w, h, radius)
                }
                FilterPreset.COLOR_SPLASH -> {
                    val targetHsv = FloatArray(3)
                    Color.colorToHSV(splashColorArgb, targetHsv)
                    val pxHsv = FloatArray(3)
                    for (i in pixels.indices) {
                        val px = pixels[i]
                        val a = px ushr 24
                        Color.colorToHSV(px, pxHsv)
                        val rawDiff = abs(pxHsv[0] - targetHsv[0])
                        val hueDiff = min(rawDiff, 360f - rawDiff)
                        if (hueDiff > 34f || pxHsv[1] < 0.14f) {
                            val r = (px ushr 16) and 0xFF
                            val g = (px ushr 8) and 0xFF
                            val b = px and 0xFF
                            val lum = (0.299f * r + 0.587f * g + 0.114f * b).roundToInt().coerceIn(0, 255)
                            pixels[i] = (a shl 24) or (lum shl 16) or (lum shl 8) or lum
                        }
                    }
                }
                else -> Unit
            }

            out.setPixels(pixels, 0, w, 0, 0, w, h)
        }

        val sharpAmount = (params.sharpness + params.clarity * 0.55f).coerceIn(0f, 1.2f)
        if (sharpAmount > 0.02f) {
            val sharpened = applyUnsharpMask(out, amount = sharpAmount * 0.85f)
            if (sharpened !== out) out.recycle()
            return@withContext sharpened
        }
        out
    }

    /**
     * One-tap offline Auto Enhance using 1%–99% luminance histogram stretch plus subtle
     * vibrancy and crisp unsharp detail lift.
     */
    suspend fun applyAutoEnhance(source: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        if (source.isRecycled) return@withContext source
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val hist = IntArray(256)
        val total = w * h
        for (px in pixels) {
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            val lum = ((r * 77 + g * 150 + b * 29) ushr 8).coerceIn(0, 255)
            hist[lum]++
        }
        val lowTarget = (total * 0.01f).roundToInt()
        val highTarget = (total * 0.99f).roundToInt()
        var acc = 0
        var low = 0
        var high = 255
        for (i in 0..255) {
            acc += hist[i]
            if (acc >= lowTarget) { low = i; break }
        }
        acc = 0
        for (i in 0..255) {
            acc += hist[i]
            if (acc >= highTarget) { high = i; break }
        }
        val span = (high - low).coerceAtLeast(32)
        val scale = (255f / span).coerceIn(1f, 1.85f)

        for (i in pixels.indices) {
            val px = pixels[i]
            val a = px ushr 24
            val r = (((px ushr 16) and 0xFF) - low) * scale
            val g = (((px ushr 8) and 0xFF) - low) * scale
            val b = ((px and 0xFF) - low) * scale
            // Mild vibrance nudge
            val avg = (r + g + b) / 3f
            val rr = (avg + (r - avg) * 1.12f).roundToInt().coerceIn(0, 255)
            val gg = (avg + (g - avg) * 1.12f).roundToInt().coerceIn(0, 255)
            val bb = (avg + (b - avg) * 1.12f).roundToInt().coerceIn(0, 255)
            pixels[i] = (a shl 24) or (rr shl 16) or (gg shl 8) or bb
        }

        val stretched = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        stretched.setPixels(pixels, 0, w, 0, 0, w, h)
        val sharpened = applyUnsharpMask(stretched, amount = 0.35f)
        if (sharpened !== stretched) stretched.recycle()
        sharpened
    }

    /**
     * Soft edge-preserving skin smoothing pass using blurred blending on low-contrast areas.
     */
    suspend fun applySkinSmooth(source: Bitmap, strength: Float): Bitmap =
        withContext(Dispatchers.Default) {
            val s = strength.coerceIn(0f, 1f)
            if (source.isRecycled || s < 0.02f) {
                return@withContext source.copy(Bitmap.Config.ARGB_8888, true)
            }
            val w = source.width
            val h = source.height
            val orig = IntArray(w * h)
            source.getPixels(orig, 0, w, 0, 0, w, h)
            val blurred = orig.copyOf()
            val radius = (min(w, h) * 0.01f).roundToInt().coerceIn(2, 8)
            boxBlurArgbInPlace(blurred, w, h, radius)

            val out = IntArray(w * h)
            for (i in orig.indices) {
                val p0 = orig[i]
                val p1 = blurred[i]
                val a = p0 ushr 24
                val r0 = (p0 ushr 16) and 0xFF
                val g0 = (p0 ushr 8) and 0xFF
                val b0 = p0 and 0xFF
                val r1 = (p1 ushr 16) and 0xFF
                val g1 = (p1 ushr 8) and 0xFF
                val b1 = p1 and 0xFF
                val diff = (abs(r0 - r1) + abs(g0 - g1) + abs(b0 - b1)) / 3f
                // Preserve crisp edges (eyes, hair, eyebrows, lips)
                val edgeKeep = (1f - (diff / 34f)).coerceIn(0f, 1f)
                val mix = s * edgeKeep * 0.85f
                val rr = (r0 + (r1 - r0) * mix).roundToInt().coerceIn(0, 255)
                val gg = (g0 + (g1 - g0) * mix).roundToInt().coerceIn(0, 255)
                val bb = (b0 + (b1 - b0) * mix).roundToInt().coerceIn(0, 255)
                out[i] = (a shl 24) or (rr shl 16) or (gg shl 8) or bb
            }
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                setPixels(out, 0, w, 0, 0, w, h)
            }
        }

    /**
     * Spot-healing brush at normalized `(xNorm, yNorm)` using feathered surrounding ring median.
     */
    suspend fun applyBlemishHealAtPoint(
        source: Bitmap,
        xNorm: Float,
        yNorm: Float,
        radiusNorm: Float = 0.035f
    ): Bitmap = withContext(Dispatchers.Default) {
        if (source.isRecycled) return@withContext source
        val w = source.width
        val h = source.height
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val cx = (xNorm.coerceIn(0f, 1f) * w).roundToInt()
        val cy = (yNorm.coerceIn(0f, 1f) * h).roundToInt()
        val rPx = (radiusNorm * min(w, h)).roundToInt().coerceIn(6, 96)
        val outerR = (rPx * 1.6f).roundToInt()

        val x0 = (cx - outerR).coerceAtLeast(0)
        val y0 = (cy - outerR).coerceAtLeast(0)
        val x1 = (cx + outerR).coerceAtMost(w - 1)
        val y1 = (cy + outerR).coerceAtMost(h - 1)

        val rs = ArrayList<Int>()
        val gs = ArrayList<Int>()
        val bs = ArrayList<Int>()
        val rMin2 = rPx * rPx
        val rMax2 = outerR * outerR

        for (y in y0..y1) {
            val dy = y - cy
            for (x in x0..x1) {
                val dx = x - cx
                val d2 = dx * dx + dy * dy
                if (d2 in rMin2..rMax2) {
                    val p = out.getPixel(x, y)
                    rs.add((p ushr 16) and 0xFF)
                    gs.add((p ushr 8) and 0xFF)
                    bs.add(p and 0xFF)
                }
            }
        }
        if (rs.isEmpty()) return@withContext out
        rs.sort(); gs.sort(); bs.sort()
        val medR = rs[rs.size / 2]
        val medG = gs[gs.size / 2]
        val medB = bs[bs.size / 2]

        for (y in (cy - rPx).coerceAtLeast(0)..(cy + rPx).coerceAtMost(h - 1)) {
            val dy = y - cy
            for (x in (cx - rPx).coerceAtLeast(0)..(cx + rPx).coerceAtMost(w - 1)) {
                val dx = x - cx
                val dist = sqrt((dx * dx + dy * dy).toFloat())
                if (dist <= rPx) {
                    val t = cosineFeather(1f - dist / rPx.toFloat()) * 0.85f
                    val orig = out.getPixel(x, y)
                    val a = orig ushr 24
                    val rr = (((orig ushr 16) and 0xFF) * (1f - t) + medR * t).roundToInt().coerceIn(0, 255)
                    val gg = (((orig ushr 8) and 0xFF) * (1f - t) + medG * t).roundToInt().coerceIn(0, 255)
                    val bb = ((orig and 0xFF) * (1f - t) + medB * t).roundToInt().coerceIn(0, 255)
                    out.setPixel(x, y, (a shl 24) or (rr shl 16) or (gg shl 8) or bb)
                }
            }
        }
        out
    }

    /**
     * Localized Dodge (lighten/brighten eyes & teeth) or Burn (darken) brush at `(xNorm, yNorm)`.
     */
    suspend fun applyDodgeBurnAtPoint(
        source: Bitmap,
        xNorm: Float,
        yNorm: Float,
        radiusNorm: Float = 0.055f,
        lighten: Boolean = true,
        strength: Float = 0.28f
    ): Bitmap = withContext(Dispatchers.Default) {
        if (source.isRecycled) return@withContext source
        val w = source.width
        val h = source.height
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val cx = (xNorm.coerceIn(0f, 1f) * w).roundToInt()
        val cy = (yNorm.coerceIn(0f, 1f) * h).roundToInt()
        val rPx = (radiusNorm * min(w, h)).roundToInt().coerceIn(8, 128)
        val sign = if (lighten) 1f else -1f

        for (y in (cy - rPx).coerceAtLeast(0)..(cy + rPx).coerceAtMost(h - 1)) {
            val dy = y - cy
            for (x in (cx - rPx).coerceAtLeast(0)..(cx + rPx).coerceAtMost(w - 1)) {
                val dx = x - cx
                val dist = sqrt((dx * dx + dy * dy).toFloat())
                if (dist <= rPx) {
                    val weight = cosineFeather(1f - dist / rPx.toFloat()) * strength.coerceIn(0.05f, 0.8f)
                    val factor = 1f + sign * weight * 0.55f
                    val px = out.getPixel(x, y)
                    val a = px ushr 24
                    val rr = (((px ushr 16) and 0xFF) * factor).roundToInt().coerceIn(0, 255)
                    val gg = (((px ushr 8) and 0xFF) * factor).roundToInt().coerceIn(0, 255)
                    val bb = ((px and 0xFF) * factor).roundToInt().coerceIn(0, 255)
                    out.setPixel(x, y, (a shl 24) or (rr shl 16) or (gg shl 8) or bb)
                }
            }
        }
        out
    }

    /**
     * Applies 90° rotation, flips, straighten angle, target aspect ratio crop, optional
     * square-fit padding (Solid/Gradient/Blur), and optional resize to a new bitmap.
     */
    suspend fun applyCropAndFit(
        source: Bitmap,
        crop: CropFitParams
    ): Bitmap = withContext(Dispatchers.Default) {
        if (source.isRecycled) return@withContext source
        if (crop.isIdentity()) return@withContext source.copy(Bitmap.Config.ARGB_8888, true)

        // 1. Rotate / flip / straighten
        val matrix = Matrix().apply {
            val sx = if (crop.flipH) -1f else 1f
            val sy = if (crop.flipV) -1f else 1f
            postScale(sx, sy, source.width * 0.5f, source.height * 0.5f)
            val totalAngle = (crop.rotation90Steps % 4) * 90f + crop.straightenDeg
            if (abs(totalAngle) > 0.05f) {
                postRotate(totalAngle, source.width * 0.5f, source.height * 0.5f)
            }
        }
        val transformed = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)

        // 2. Crop to ratio when squareFitMode == NONE
        var result: Bitmap = transformed
        val targetRatio = crop.aspectRatio.ratio
        if (targetRatio != null && crop.squareFitMode == SquareFitMode.NONE) {
            val srcRatio = transformed.width.toFloat() / transformed.height.toFloat().coerceAtLeast(1f)
            val cropW: Int
            val cropH: Int
            if (srcRatio > targetRatio) {
                cropH = transformed.height
                cropW = (cropH * targetRatio).roundToInt().coerceIn(16, transformed.width)
            } else {
                cropW = transformed.width
                cropH = (cropW / targetRatio).roundToInt().coerceIn(16, transformed.height)
            }
            val startX = ((transformed.width - cropW) / 2).coerceAtLeast(0)
            val startY = ((transformed.height - cropH) / 2).coerceAtLeast(0)
            result = Bitmap.createBitmap(transformed, startX, startY, cropW, cropH)
            if (transformed !== source && transformed !== result) transformed.recycle()
        } else if (crop.squareFitMode != SquareFitMode.NONE) {
            // 3. Square / Ratio Fit canvas without cropping off the subject
            val fitRatio = targetRatio ?: 1f
            val baseSide = max(transformed.width, transformed.height).coerceIn(128, 2400)
            val canvasW = if (fitRatio >= 1f) baseSide else (baseSide * fitRatio).roundToInt().coerceAtLeast(64)
            val canvasH = if (fitRatio >= 1f) (baseSide / fitRatio).roundToInt().coerceAtLeast(64) else baseSide
            val fitted = Bitmap.createBitmap(canvasW, canvasH, Bitmap.Config.ARGB_8888)
            val c = Canvas(fitted)

            when (crop.squareFitMode) {
                SquareFitMode.COLOR -> c.drawColor(crop.fitBgArgb)
                SquareFitMode.GRADIENT -> {
                    val p = Paint().apply {
                        shader = LinearGradient(
                            0f, 0f, 0f, canvasH.toFloat(),
                            crop.fitBgArgb,
                            darkenRgb(crop.fitBgArgb, 0.80f),
                            Shader.TileMode.CLAMP
                        )
                    }
                    c.drawRect(0f, 0f, canvasW.toFloat(), canvasH.toFloat(), p)
                }
                SquareFitMode.BLUR -> {
                    val bgScale = max(
                        canvasW.toFloat() / transformed.width,
                        canvasH.toFloat() / transformed.height
                    )
                    val bw = max(32, (canvasW * 0.25f).roundToInt())
                    val bh = max(32, (canvasH * 0.25f).roundToInt())
                    val tiny = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
                    val tc = Canvas(tiny)
                    val drawW = transformed.width * bgScale * 0.25f
                    val drawH = transformed.height * bgScale * 0.25f
                    tc.drawBitmap(
                        transformed,
                        null,
                        RectF((bw - drawW) / 2f, (bh - drawH) / 2f, (bw + drawW) / 2f, (bh + drawH) / 2f),
                        Paint(Paint.FILTER_BITMAP_FLAG)
                    )
                    val px = IntArray(bw * bh)
                    tiny.getPixels(px, 0, bw, 0, 0, bw, bh)
                    boxBlurArgbInPlace(px, bw, bh, 8)
                    tiny.setPixels(px, 0, bw, 0, 0, bw, bh)
                    c.drawBitmap(tiny, null, Rect(0, 0, canvasW, canvasH), Paint(Paint.FILTER_BITMAP_FLAG))
                    tiny.recycle()
                }
                SquareFitMode.NONE -> Unit
            }
            val fgScale = min(
                canvasW.toFloat() / transformed.width,
                canvasH.toFloat() / transformed.height
            )
            val fw = transformed.width * fgScale
            val fh = transformed.height * fgScale
            c.drawBitmap(
                transformed,
                null,
                RectF((canvasW - fw) / 2f, (canvasH - fh) / 2f, (canvasW + fw) / 2f, (canvasH + fh) / 2f),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            )
            if (transformed !== source) transformed.recycle()
            result = fitted
        }

        // 4. Optional explicit resize
        val rw = crop.targetResizeW
        val rh = crop.targetResizeH
        if (rw != null && rh != null && rw in 64..4096 && rh in 64..4096 &&
            (rw != result.width || rh != result.height)
        ) {
            val scaled = Bitmap.createScaledBitmap(result, rw, rh, true)
            if (result !== source && result !== scaled) result.recycle()
            result = scaled
        }
        result
    }

    private fun darkenRgb(argb: Int, factor: Float): Int {
        val r = (((argb ushr 16) and 0xFF) * factor).roundToInt().coerceIn(0, 255)
        val g = (((argb ushr 8) and 0xFF) * factor).roundToInt().coerceIn(0, 255)
        val b = ((argb and 0xFF) * factor).roundToInt().coerceIn(0, 255)
        return Color.argb(255, r, g, b)
    }

    /**
     * Renders print-shop borders & frames around a bitmap (`Cut Line`, `Double`, `Rounded`,
     * `Polaroid`, `Studio`).
     */
    suspend fun applyBorderFrame(
        source: Bitmap,
        border: BorderFrameConfig
    ): Bitmap = withContext(Dispatchers.Default) {
        if (source.isRecycled || border.style == BorderStyle.NONE) {
            return@withContext source.copy(Bitmap.Config.ARGB_8888, true)
        }
        val b = border.widthPx.coerceIn(4, 140)
        val sw = source.width
        val sh = source.height

        when (border.style) {
            BorderStyle.NONE -> source.copy(Bitmap.Config.ARGB_8888, true)

            BorderStyle.CUT_BORDER -> {
                val out = Bitmap.createBitmap(sw + b * 2, sh + b * 2, Bitmap.Config.ARGB_8888)
                val c = Canvas(out)
                c.drawColor(Color.WHITE)
                c.drawBitmap(source, b.toFloat(), b.toFloat(), null)
                val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    color = border.colorArgb
                    strokeWidth = (b * 0.25f).coerceIn(2f, 6f)
                    pathEffect = DashPathEffect(floatArrayOf(18f, 12f), 0f)
                }
                c.drawRect(b * 0.5f, b * 0.5f, out.width - b * 0.5f, out.height - b * 0.5f, dash)
                out
            }

            BorderStyle.INNER_OUTER -> {
                val out = Bitmap.createBitmap(sw + b * 2, sh + b * 2, Bitmap.Config.ARGB_8888)
                val c = Canvas(out)
                c.drawColor(border.colorArgb)
                c.drawBitmap(source, b.toFloat(), b.toFloat(), null)
                val innerStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    color = darkenRgb(border.colorArgb, 0.35f)
                    strokeWidth = (b * 0.16f).coerceIn(2f, 5f)
                }
                c.drawRect(
                    b.toFloat() - 2f,
                    b.toFloat() - 2f,
                    b + sw.toFloat() + 2f,
                    b + sh.toFloat() + 2f,
                    innerStroke
                )
                out
            }

            BorderStyle.ROUNDED -> {
                val out = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888)
                val c = Canvas(out)
                val r = (border.cornerRadiusDp * (min(sw, sh) / 360f)).coerceIn(8f, min(sw, sh) * 0.3f)
                val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
                c.drawRoundRect(0f, 0f, sw.toFloat(), sh.toFloat(), r, r, maskPaint)
                val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
                }
                c.drawBitmap(source, 0f, 0f, imgPaint)
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    color = border.colorArgb
                    strokeWidth = b.toFloat()
                }
                c.drawRoundRect(b / 2f, b / 2f, sw - b / 2f, sh - b / 2f, r, r, strokePaint)
                out
            }

            BorderStyle.POLAROID -> {
                val bottomPad = (b * 4.2f).roundToInt()
                val out = Bitmap.createBitmap(sw + b * 2, sh + b + bottomPad, Bitmap.Config.ARGB_8888)
                val c = Canvas(out)
                c.drawColor(Color.WHITE)
                c.drawBitmap(source, b.toFloat(), b.toFloat(), null)
                val hairline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    color = Color.argb(40, 0, 0, 0)
                    strokeWidth = 2f
                }
                c.drawRect(b.toFloat(), b.toFloat(), (b + sw).toFloat(), (b + sh).toFloat(), hairline)
                out
            }

            BorderStyle.STUDIO_FRAME -> {
                val out = Bitmap.createBitmap(sw + b * 2, sh + b * 2, Bitmap.Config.ARGB_8888)
                val c = Canvas(out)
                c.drawColor(border.colorArgb)
                val inset = (b * 0.35f)
                val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    color = Color.argb(140, 255, 255, 255)
                    strokeWidth = 3f
                }
                c.drawBitmap(source, b.toFloat(), b.toFloat(), null)
                c.drawRect(inset, inset, out.width - inset, out.height - inset, accent)
                out
            }
        }
    }

    /**
     * Builds a clean multi-photo collage canvas (2 to 6 images) with adjustable gap, corner radius,
     * and background color.
     */
    suspend fun renderCollageBitmap(
        bitmaps: List<Bitmap>,
        layout: CollageLayout,
        gapPx: Int = 14,
        cornerRadiusPx: Float = 20f,
        bgArgb: Int = Color.WHITE,
        outputSizePx: Int = 1440
    ): Bitmap = withContext(Dispatchers.Default) {
        val valid = bitmaps.filter { !it.isRecycled }
        val w = outputSizePx.coerceIn(512, 2400)
        val h = outputSizePx.coerceIn(512, 2400)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(bgArgb)
        if (valid.isEmpty()) return@withContext out

        val g = gapPx.toFloat().coerceIn(0f, 64f)
        val slots: List<RectF> = when (layout) {
            CollageLayout.TWO_VERT -> listOf(
                RectF(g, g, w / 2f - g / 2f, h - g),
                RectF(w / 2f + g / 2f, g, w - g, h - g)
            )
            CollageLayout.TWO_HORIZ -> listOf(
                RectF(g, g, w - g, h / 2f - g / 2f),
                RectF(g, h / 2f + g / 2f, w - g, h - g)
            )
            CollageLayout.THREE_GRID -> listOf(
                RectF(g, g, w / 2f - g / 2f, h - g),
                RectF(w / 2f + g / 2f, g, w - g, h / 2f - g / 2f),
                RectF(w / 2f + g / 2f, h / 2f + g / 2f, w - g, h - g)
            )
            CollageLayout.FOUR_GRID -> listOf(
                RectF(g, g, w / 2f - g / 2f, h / 2f - g / 2f),
                RectF(w / 2f + g / 2f, g, w - g, h / 2f - g / 2f),
                RectF(g, h / 2f + g / 2f, w / 2f - g / 2f, h - g),
                RectF(w / 2f + g / 2f, h / 2f + g / 2f, w - g, h - g)
            )
            CollageLayout.FIVE_MIX -> listOf(
                RectF(g, g, w / 2f - g / 2f, h * 0.56f - g / 2f),
                RectF(w / 2f + g / 2f, g, w - g, h * 0.56f - g / 2f),
                RectF(g, h * 0.56f + g / 2f, w / 3f - g * 0.66f, h - g),
                RectF(w / 3f + g * 0.33f, h * 0.56f + g / 2f, w * 2f / 3f - g * 0.33f, h - g),
                RectF(w * 2f / 3f + g * 0.66f, h * 0.56f + g / 2f, w - g, h - g)
            )
            CollageLayout.SIX_GRID -> {
                val cw = (w - g * 4f) / 3f
                val ch = (h - g * 3f) / 2f
                listOf(
                    RectF(g, g, g + cw, g + ch),
                    RectF(g * 2 + cw, g, g * 2 + cw * 2, g + ch),
                    RectF(g * 3 + cw * 2, g, g * 3 + cw * 3, g + ch),
                    RectF(g, g * 2 + ch, g + cw, g * 2 + ch * 2),
                    RectF(g * 2 + cw, g * 2 + ch, g * 2 + cw * 2, g * 2 + ch * 2),
                    RectF(g * 3 + cw * 2, g * 2 + ch, g * 3 + cw * 3, g * 2 + ch * 2)
                )
            }
        }

        val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        slots.forEachIndexed { idx, rect ->
            val bmp = valid[idx % valid.size]
            val clipPath = Path().apply {
                addRoundRect(rect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)
            }
            c.save()
            c.clipPath(clipPath)
            val srcRatio = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)
            val dstRatio = rect.width() / rect.height().coerceAtLeast(1f)
            val srcRect = if (srcRatio > dstRatio) {
                val cw = (bmp.height * dstRatio).roundToInt()
                val sx = (bmp.width - cw) / 2
                Rect(sx, 0, sx + cw, bmp.height)
            } else {
                val ch = (bmp.width / dstRatio).roundToInt()
                val sy = (bmp.height - ch) / 2
                Rect(0, sy, bmp.width, sy + ch)
            }
            c.drawBitmap(bmp, srcRect, rect, imgPaint)
            c.restore()
        }
        out
    }

    /**
     * Creates a blank canvas bitmap filled with [bgArgb] (or transparent when alpha == 0).
     */
    fun createBlankCanvasBitmap(
        widthPx: Int,
        heightPx: Int,
        bgArgb: Int
    ): Bitmap {
        val w = widthPx.coerceIn(128, 3000)
        val h = heightPx.coerceIn(128, 3000)
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            Canvas(this).drawColor(bgArgb)
        }
    }

    /**
     * Renders freehand / vector [DrawStroke] items onto an Android [Canvas] at exact pixel size.
     */
    fun renderDrawStrokesOntoCanvas(
        canvas: Canvas,
        width: Float,
        height: Float,
        strokes: List<DrawStroke>
    ) {
        val minDim = min(width, height).coerceAtLeast(1f)
        for (stroke in strokes) {
            if (stroke.points.isEmpty()) continue
            val strokePx = (stroke.widthNorm * minDim).coerceAtLeast(2f)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                strokeWidth = strokePx
                color = stroke.colorArgb
                alpha = (stroke.opacity.coerceIn(0.05f, 1f) * 255f).roundToInt()
                when (stroke.brush) {
                    DrawBrushType.DASHED -> pathEffect = DashPathEffect(floatArrayOf(strokePx * 2.2f, strokePx * 1.4f), 0f)
                    DrawBrushType.SOFT -> alpha = (alpha * 0.45f).roundToInt()
                    DrawBrushType.ERASER -> xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                    else -> Unit
                }
            }

            if (stroke.brush == DrawBrushType.NEON) {
                val glow = Paint(paint).apply {
                    strokeWidth = strokePx * 2.2f
                    alpha = 95
                }
                drawStrokeGeometry(canvas, width, height, stroke, glow)
            }
            drawStrokeGeometry(canvas, width, height, stroke, paint)
        }
    }

    private fun drawStrokeGeometry(
        canvas: Canvas,
        w: Float,
        h: Float,
        stroke: DrawStroke,
        paint: Paint
    ) {
        val first = stroke.points.first()
        val last = stroke.points.last()
        val x0 = first.x * w
        val y0 = first.y * h
        val x1 = last.x * w
        val y1 = last.y * h
        when (stroke.brush) {
            DrawBrushType.LINE -> canvas.drawLine(x0, y0, x1, y1, paint)
            DrawBrushType.RECT -> canvas.drawRect(min(x0, x1), min(y0, y1), max(x0, x1), max(y0, y1), paint)
            DrawBrushType.CIRCLE -> canvas.drawOval(min(x0, x1), min(y0, y1), max(x0, x1), max(y0, y1), paint)
            DrawBrushType.ARROW -> {
                canvas.drawLine(x0, y0, x1, y1, paint)
                val angle = kotlin.math.atan2((y1 - y0).toDouble(), (x1 - x0).toDouble())
                val headLen = (paint.strokeWidth * 3.8f).coerceAtLeast(18f)
                val ax1 = x1 - (headLen * cos(angle - 0.52)).toFloat()
                val ay1 = y1 - (headLen * kotlin.math.sin(angle - 0.52)).toFloat()
                val ax2 = x1 - (headLen * cos(angle + 0.52)).toFloat()
                val ay2 = y1 - (headLen * kotlin.math.sin(angle + 0.52)).toFloat()
                canvas.drawLine(x1, y1, ax1, ay1, paint)
                canvas.drawLine(x1, y1, ax2, ay2, paint)
            }
            else -> {
                if (stroke.points.size == 1) {
                    canvas.drawPoint(x0, y0, paint)
                } else {
                    val path = Path().apply {
                        moveTo(x0, y0)
                        for (i in 1 until stroke.points.size) {
                            val pt = stroke.points[i]
                            lineTo(pt.x * w, pt.y * h)
                        }
                    }
                    canvas.drawPath(path, paint)
                }
            }
        }
    }

    /**
     * Composites visible [EditorLayer] overlays and [DrawStroke] vector strokes onto a copy
     * of [base] at full export resolution so exported images match the live canvas 1:1.
     */
    suspend fun compositeEditorLayers(
        base: Bitmap,
        layers: List<EditorLayer>,
        strokes: List<DrawStroke>,
        context: Context? = null
    ): Bitmap = withContext(Dispatchers.Default) {
        if (base.isRecycled) return@withContext base
        val out = base.copy(Bitmap.Config.ARGB_8888, true)
        val c = Canvas(out)
        val w = out.width.toFloat()
        val h = out.height.toFloat()

        if (strokes.isNotEmpty()) {
            val saved = c.saveLayer(0f, 0f, w, h, null)
            renderDrawStrokesOntoCanvas(c, w, h, strokes)
            c.restoreToCount(saved)
        }

        val minDim = min(w, h)
        for (layer in layers) {
            if (!layer.visible) continue
            c.save()
            val cx = layer.xNorm * w
            val cy = layer.yNorm * h
            c.translate(cx, cy)
            c.rotate(layer.rotationDeg)
            c.scale(layer.scale, layer.scale)

            val alphaInt = (layer.opacity.coerceIn(0f, 1f) * 255f).roundToInt()
            when (layer) {
                is EditorLayer.TextLayer -> {
                    val textPx = (layer.textSizeSp / 360f) * minDim * 1.15f
                    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        textSize = textPx.coerceAtLeast(14f)
                        textAlign = Paint.Align.CENTER
                        color = layer.colorArgb
                        alpha = alphaInt
                        isFakeBoldText = layer.isBold
                        if (layer.isShadow) {
                            setShadowLayer(textPx * 0.14f, 0f, textPx * 0.08f, Color.argb(140, 0, 0, 0))
                        }
                    }
                    val fm = textPaint.fontMetrics
                    val baseline = -(fm.ascent + fm.descent) / 2f
                    if (layer.bgColorArgb != null) {
                        val tw = textPaint.measureText(layer.text)
                        val padX = textPx * 0.45f
                        val padY = textPx * 0.25f
                        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = layer.bgColorArgb
                            alpha = alphaInt
                        }
                        c.drawRoundRect(
                            -tw / 2f - padX,
                            fm.ascent + baseline - padY,
                            tw / 2f + padX,
                            fm.descent + baseline + padY,
                            textPx * 0.28f,
                            textPx * 0.28f,
                            bgPaint
                        )
                    }
                    if (layer.strokeColorArgb != null && layer.bgColorArgb == null) {
                        val outline = Paint(textPaint).apply {
                            style = Paint.Style.STROKE
                            strokeWidth = (textPx * 0.12f).coerceAtLeast(2f)
                            color = layer.strokeColorArgb
                            alpha = alphaInt
                            clearShadowLayer()
                        }
                        c.drawText(layer.text, 0f, baseline, outline)
                    }
                    c.drawText(layer.text, 0f, baseline, textPaint)
                }

                is EditorLayer.StickerLayer -> {
                    val badgeW = minDim * 0.24f
                    val badgeH = badgeW * 0.56f
                    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = layer.tintArgb
                        alpha = alphaInt
                    }
                    val rect = RectF(-badgeW / 2f, -badgeH / 2f, badgeW / 2f, badgeH / 2f)
                    c.drawRoundRect(rect, badgeH / 2f, badgeH / 2f, bgPaint)
                    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = (badgeH * 0.08f).coerceAtLeast(2f)
                        color = Color.WHITE
                        alpha = alphaInt
                    }
                    c.drawRoundRect(rect, badgeH / 2f, badgeH / 2f, border)
                    val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.WHITE
                        alpha = alphaInt
                        textAlign = Paint.Align.CENTER
                        isFakeBoldText = true
                        textSize = badgeH * 0.42f
                    }
                    val fm = tp.fontMetrics
                    c.drawText(layer.sticker.badgeText, 0f, -(fm.ascent + fm.descent) / 2f, tp)
                }

                is EditorLayer.PipImageLayer -> {
                    val pipBmp = runCatching { BitmapFactory.decodeFile(layer.imagePath) }.getOrNull()
                    if (pipBmp != null) {
                        val targetW = minDim * 0.65f
                        val aspect = pipBmp.width.toFloat() / pipBmp.height.toFloat().coerceAtLeast(1f)
                        val targetH = targetW / aspect
                        val rect = RectF(-targetW / 2f, -targetH / 2f, targetW / 2f, targetH / 2f)
                        val r = min(targetW, targetH) * layer.cornerRadiusNorm
                        val clip = Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) }
                        c.clipPath(clip)
                        val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                            alpha = alphaInt
                        }
                        c.drawBitmap(pipBmp, null, rect, imgPaint)
                        pipBmp.recycle()
                    }
                }

                is EditorLayer.SuitOverlayLayer -> {
                    c.restore()
                    c.save()
                    PassportSheetRenderer.drawFormalSuitOverlay(
                        canvas = c,
                        areaW = w,
                        areaH = h,
                        style = layer.suitStyle,
                        offsetXNorm = layer.xNorm - 0.5f,
                        offsetYNorm = layer.yNorm - 0.86f,
                        suitScale = layer.scale
                    )
                }
            }
            c.restore()
        }
        out
    }

    /**
     * Saves a compact thumbnail into `filesDir/recent_edits/` for the Upload-First screen strip.
     */
    suspend fun saveRecentEditThumbnail(
        context: Context,
        bitmap: Bitmap,
        label: String
    ) = withContext(Dispatchers.IO) {
        if (bitmap.isRecycled) return@withContext
        runCatching {
            val dir = File(context.filesDir, "recent_edits").apply { mkdirs() }
            val maxDim = 320
            val longest = max(bitmap.width, bitmap.height).coerceAtLeast(1)
            val scale = if (longest > maxDim) maxDim.toFloat() / longest else 1f
            val thumb = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    bitmap,
                    max(24, (bitmap.width * scale).roundToInt()),
                    max(24, (bitmap.height * scale).roundToInt()),
                    true
                )
            } else {
                bitmap
            }
            val safeName = label.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24).ifBlank { "Edit" }
            val file = File(dir, "${System.currentTimeMillis()}_${safeName}.jpg")
            FileOutputStream(file).use { out ->
                thumb.compress(Bitmap.CompressFormat.JPEG, 82, out)
                out.flush()
            }
            if (thumb !== bitmap && !thumb.isRecycled) thumb.recycle()

            // Keep only latest 16 thumbnails
            val sorted = dir.listFiles()?.sortedByDescending { it.lastModified() }.orEmpty()
            sorted.drop(16).forEach { runCatching { it.delete() } }
        }
    }

    /**
     * Reads recent edited thumbnails on `Dispatchers.IO` (never touches main thread).
     */
    suspend fun loadRecentEditThumbnails(
        context: Context,
        limit: Int = 10
    ): List<RecentEditItem> = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "recent_edits")
        if (!dir.exists()) return@withContext emptyList()
        dir.listFiles()
            ?.filter { it.isFile && it.length() > 0L }
            ?.sortedByDescending { it.lastModified() }
            ?.take(limit)
            ?.map { file ->
                val rawLabel = file.nameWithoutExtension.substringAfter('_', file.nameWithoutExtension)
                RecentEditItem(
                    id = file.name,
                    filePath = file.absolutePath,
                    displayName = rawLabel.replace('_', ' ').ifBlank { "Edit" },
                    timestampMs = file.lastModified()
                )
            }
            .orEmpty()
    }
}

