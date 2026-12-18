package com.glassfinderpro.aakif

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.graphics.RectF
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
}
