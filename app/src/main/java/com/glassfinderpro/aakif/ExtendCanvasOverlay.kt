package com.glassfinderpro.aakif

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Anchor direction presets controlling **where** the original photo sits inside the extended canvas.
 */
enum class ExtendAnchorDirection(val label: String) {
    FREE("Free"),
    CENTER("Center"),
    TOP("Top"),            // Photo at top -> extend bottom
    BOTTOM("Bottom"),      // Photo at bottom -> extend top
    LEFT("Left"),          // Photo at left -> extend right
    RIGHT("Right"),        // Photo at right -> extend left
    BOTH_SIDES("Sides"),   // Extend Left + Right only
    TOP_BOTTOM("Top & Btm")// Extend Top + Bottom only
}

/**
 * Exact normalized expansion paddings expressed as fractions of the source photo's width/height.
 * Every side is independently controllable via the 8 drag handles or the Direction presets.
 */
@Immutable
data class ExtendPadState(
    val leftFrac: Float = 0f,
    val topFrac: Float = 0f,
    val rightFrac: Float = 0f,
    val bottomFrac: Float = 0f
) {
    fun hasExpansion(): Boolean =
        leftFrac > 0.005f || topFrac > 0.005f || rightFrac > 0.005f || bottomFrac > 0.005f

    fun activeSideLabel(): String {
        val sides = buildList {
            if (topFrac > 0.01f) add("Top")
            if (bottomFrac > 0.01f) add("Bottom")
            if (leftFrac > 0.01f) add("Left")
            if (rightFrac > 0.01f) add("Right")
        }
        return when {
            sides.isEmpty() -> "No pad"
            sides.size == 4 -> "All Sides"
            sides.size == 2 && leftFrac > 0.01f && rightFrac > 0.01f -> "Both Sides"
            sides.size == 2 && topFrac > 0.01f && bottomFrac > 0.01f -> "Top & Btm"
            else -> sides.joinToString(" + ")
        }
    }

    /**
     * Exact output pixel dimensions (before clamping long side to 2400px).
     */
    fun pixelBreakdown(srcW: Int, srcH: Int): ExtendPixelBreakdown {
        val addL = (srcW * leftFrac.coerceIn(0f, 1.5f)).roundToInt()
        val addT = (srcH * topFrac.coerceIn(0f, 1.5f)).roundToInt()
        val addR = (srcW * rightFrac.coerceIn(0f, 1.5f)).roundToInt()
        val addB = (srcH * bottomFrac.coerceIn(0f, 1.5f)).roundToInt()
        val outW = (srcW + addL + addR).coerceAtLeast(srcW)
        val outH = (srcH + addT + addB).coerceAtLeast(srcH)
        return ExtendPixelBreakdown(srcW, srcH, addL, addT, addR, addB, outW, outH)
    }

    /**
     * Converts exact side paddings algebraically into [ExtenderConfig] so
     * `InpaintingEngine.extendPhotoWithRoute(...)` generates **strictly** on the exact sides
     * the user dragged or selected (zero guesswork).
     */
    fun toExactExtenderConfig(
        srcW: Int,
        srcH: Int,
        fillMode: ExtenderFillMode,
        aspectPreset: ExtenderAspectPreset
    ): ExtenderConfig {
        val px = pixelBreakdown(srcW, srcH)
        val rawOutW = px.outW.toFloat().coerceAtLeast(64f)
        val rawOutH = px.outH.toFloat().coerceAtLeast(64f)

        val maxSide = max(rawOutW, rawOutH).roundToInt().coerceIn(256, 2400)
        val scaleToCanvas = maxSide.toFloat() / max(rawOutW, rawOutH)
        val canvasW = max(64f, rawOutW * scaleToCanvas)
        val canvasH = max(64f, rawOutH * scaleToCanvas)

        val drawnW = srcW.toFloat() * scaleToCanvas
        val drawnH = srcH.toFloat() * scaleToCanvas
        val baseFitScale = min(canvasW / srcW.toFloat(), canvasH / srcH.toFloat()).coerceAtLeast(0.01f)
        val targetScale = (drawnW / srcW.toFloat()).coerceAtLeast(0.01f)

        // Invert MiganPhotoExtenderEngine.computePhotoRect:
        // targetScale = (baseFitScale / roomDivisor) * userZoom
        val ratioNeeded = (baseFitScale / targetScale).coerceIn(0.4f, 4.0f)
        val roomDivisor = ratioNeeded.coerceIn(1.0f, 2.0f)
        val extraRoom = (roomDivisor - 1.0f).coerceIn(0f, 1f)
        val userZoom = (roomDivisor / ratioNeeded).coerceIn(0.35f, 2.5f)

        val centerX = (px.addL + srcW * 0.5f) * scaleToCanvas
        val centerY = (px.addT + srcH * 0.5f) * scaleToCanvas
        val offsetXFraction = ((centerX - canvasW * 0.5f) / canvasW).coerceIn(-0.49f, 0.49f)
        val offsetYFraction = ((centerY - canvasH * 0.5f) / canvasH).coerceIn(-0.49f, 0.49f)

        return ExtenderConfig(
            aspectPreset = ExtenderAspectPreset.CUSTOM,
            customW = rawOutW,
            customH = rawOutH,
            fillMode = fillMode,
            maxLongSidePx = maxSide,
            placement = ExtenderPlacement(
                extraRoom = extraRoom,
                userZoom = userZoom,
                offsetXFraction = offsetXFraction,
                offsetYFraction = offsetYFraction
            )
        )
    }

    companion object {
        /**
         * Computes exact side paddings for a target ratio + anchor direction + room slider (`0..1`).
         */
        fun fromPresetAndDirection(
            srcW: Int,
            srcH: Int,
            preset: ExtenderAspectPreset,
            direction: ExtendAnchorDirection,
            room: Float
        ): ExtendPadState {
            if (srcW <= 0 || srcH <= 0) return ExtendPadState()
            val r = room.coerceIn(0.08f, 1.0f)
            val srcRatio = srcW.toFloat() / srcH.toFloat()

            // Base extra width/height fractions relative to source dimensions
            val targetRatio = if (preset == ExtenderAspectPreset.CUSTOM) srcRatio else (preset.ratioW / preset.ratioH)
            var extraWFrac = 0f
            var extraHFrac = 0f

            if (direction == ExtendAnchorDirection.BOTH_SIDES) {
                extraWFrac = r * 0.9f
            } else if (direction == ExtendAnchorDirection.TOP_BOTTOM) {
                extraHFrac = r * 0.9f
            } else {
                if (targetRatio > srcRatio + 0.01f) {
                    extraWFrac = ((targetRatio / srcRatio) - 1f).coerceIn(0f, 1.6f)
                    // Allow room slider to scale total expansion gracefully
                    val boost = (r - 0.25f).coerceAtLeast(0f) * 0.4f
                    extraWFrac += boost
                    extraHFrac += boost * (srcRatio / targetRatio)
                } else if (targetRatio < srcRatio - 0.01f) {
                    extraHFrac = ((srcRatio / targetRatio) - 1f).coerceIn(0f, 1.6f)
                    val boost = (r - 0.25f).coerceAtLeast(0f) * 0.4f
                    extraHFrac += boost
                    extraWFrac += boost * (targetRatio / srcRatio)
                } else {
                    extraWFrac = r * 0.65f
                    extraHFrac = r * 0.65f
                }
            }

            return when (direction) {
                ExtendAnchorDirection.FREE, ExtendAnchorDirection.CENTER -> ExtendPadState(
                    leftFrac = extraWFrac * 0.5f,
                    rightFrac = extraWFrac * 0.5f,
                    topFrac = extraHFrac * 0.5f,
                    bottomFrac = extraHFrac * 0.5f
                )
                ExtendAnchorDirection.TOP -> ExtendPadState(
                    leftFrac = extraWFrac * 0.5f,
                    rightFrac = extraWFrac * 0.5f,
                    topFrac = 0f,
                    bottomFrac = extraHFrac.coerceAtLeast(r * 0.45f)
                )
                ExtendAnchorDirection.BOTTOM -> ExtendPadState(
                    leftFrac = extraWFrac * 0.5f,
                    rightFrac = extraWFrac * 0.5f,
                    topFrac = extraHFrac.coerceAtLeast(r * 0.45f),
                    bottomFrac = 0f
                )
                ExtendAnchorDirection.LEFT -> ExtendPadState(
                    leftFrac = 0f,
                    rightFrac = extraWFrac.coerceAtLeast(r * 0.45f),
                    topFrac = extraHFrac * 0.5f,
                    bottomFrac = extraHFrac * 0.5f
                )
                ExtendAnchorDirection.RIGHT -> ExtendPadState(
                    leftFrac = extraWFrac.coerceAtLeast(r * 0.45f),
                    rightFrac = 0f,
                    topFrac = extraHFrac * 0.5f,
                    bottomFrac = extraHFrac * 0.5f
                )
                ExtendAnchorDirection.BOTH_SIDES -> ExtendPadState(
                    leftFrac = extraWFrac * 0.5f,
                    rightFrac = extraWFrac * 0.5f,
                    topFrac = 0f,
                    bottomFrac = 0f
                )
                ExtendAnchorDirection.TOP_BOTTOM -> ExtendPadState(
                    leftFrac = 0f,
                    rightFrac = 0f,
                    topFrac = extraHFrac * 0.5f,
                    bottomFrac = extraHFrac * 0.5f
                )
            }
        }
    }
}

@Immutable
data class ExtendPixelBreakdown(
    val srcW: Int,
    val srcH: Int,
    val addL: Int,
    val addT: Int,
    val addR: Int,
    val addB: Int,
    val outW: Int,
    val outH: Int
) {
    fun summaryPill(): String {
        val dw = addL + addR
        val dh = addT + addB
        val delta = buildList {
            if (dw > 0) add("+${dw}W")
            if (dh > 0) add("+${dh}H")
        }.joinToString(" ")
        return if (delta.isEmpty()) "${srcW}×${srcH}" else "${srcW}×${srcH} → ${outW}×${outH} ($delta)"
    }
}

/**
 * Interactive 8-handle GPU-composited **Where to Extend** canvas overlay:
 * - Translucent subtle grid on outer expanded area + `1.dp` dashed primary border
 * - Live pixel badges (`+260 px`, `TOP +180 px`, etc.)
 * - Original photo is draggable inside the target canvas with light haptic snap-to-center
 * - 4 edge pill grips (`36.dp × 6.dp`) + 4 corner L-brackets with `44.dp` invisible touch targets
 */
@Composable
fun ExtendInteractiveCanvasOverlay(
    previewBitmap: Bitmap,
    fullSrcW: Int,
    fullSrcH: Int,
    padState: ExtendPadState,
    palette: StudioPalette,
    colorFilter: ColorFilter?,
    onPadStateChange: (ExtendPadState) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val latestPad by rememberUpdatedState(padState)
    val latestCallback by rememberUpdatedState(onPadStateChange)

    val pxInfo = padState.pixelBreakdown(fullSrcW, fullSrcH)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        val availW = constraints.maxWidth.toFloat().coerceAtLeast(100f)
        val availH = constraints.maxHeight.toFloat().coerceAtLeast(100f)

        // Compute scale so full expanded frame fits comfortably in viewport
        val totalWUnits = 1f + padState.leftFrac + padState.rightFrac
        val totalHUnits = 1f + padState.topFrac + padState.bottomFrac
        val srcAspect = (fullSrcW.toFloat() / fullSrcH.toFloat().coerceAtLeast(1f)).coerceIn(0.25f, 4f)

        val unitW = min(availW / totalWUnits, (availH / totalHUnits) * srcAspect)
        val unitH = unitW / srcAspect

        val frameW = unitW * totalWUnits
        val frameH = unitH * totalHUnits
        val frameLeft = (availW - frameW) * 0.5f
        val frameTop = (availH - frameH) * 0.5f
        val photoLeft = frameLeft + unitW * padState.leftFrac
        val photoTop = frameTop + unitH * padState.topFrac

        val accentColor = palette.accent
        val handleSizePx = with(density) { 44.dp.toPx() }

        // 1. Subtle checkerboard + grid + dashed outer border (strictly drawn on Canvas)
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Outer expanded canvas fill
            drawRect(
                color = accentColor.copy(alpha = 0.08f),
                topLeft = Offset(frameLeft, frameTop),
                size = Size(frameW, frameH)
            )
            // Subtle darkroom grid lines across expanded region
            val step = with(density) { 16.dp.toPx() }
            var gx = frameLeft + step
            while (gx < frameLeft + frameW) {
                drawLine(Color.White.copy(alpha = 0.06f), Offset(gx, frameTop), Offset(gx, frameTop + frameH), 1f)
                gx += step
            }
            var gy = frameTop + step
            while (gy < frameTop + frameH) {
                drawLine(Color.White.copy(alpha = 0.06f), Offset(frameLeft, gy), Offset(frameLeft + frameW, gy), 1f)
                gy += step
            }

            // 1.dp dashed primary border around target expanded canvas
            val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 9f), 0f)
            drawRect(
                color = accentColor.copy(alpha = 0.9f),
                topLeft = Offset(frameLeft, frameTop),
                size = Size(frameW, frameH),
                style = Stroke(width = with(density) { 1.2.dp.toPx() }, pathEffect = dash)
            )

            // 4 Edge Pill Grips (36dp x 6dp)
            val pillW = with(density) { 36.dp.toPx() }
            val pillH = with(density) { 5.dp.toPx() }
            val pillR = CornerRadius(pillH / 2f, pillH / 2f)
            // Top
            drawRoundRect(accentColor, Offset(frameLeft + frameW / 2f - pillW / 2f, frameTop - pillH / 2f), Size(pillW, pillH), pillR)
            // Bottom
            drawRoundRect(accentColor, Offset(frameLeft + frameW / 2f - pillW / 2f, frameTop + frameH - pillH / 2f), Size(pillW, pillH), pillR)
            // Left
            drawRoundRect(accentColor, Offset(frameLeft - pillH / 2f, frameTop + frameH / 2f - pillW / 2f), Size(pillH, pillW), pillR)
            // Right
            drawRoundRect(accentColor, Offset(frameLeft + frameW - pillH / 2f, frameTop + frameH / 2f - pillW / 2f), Size(pillH, pillW), pillR)

            // 4 Corner L-brackets
            val cLen = with(density) { 16.dp.toPx() }
            val cStroke = Stroke(width = with(density) { 2.8.dp.toPx() }, cap = StrokeCap.Round)
            val fx = frameLeft
            val fy = frameTop
            val fr = frameLeft + frameW
            val fb = frameTop + frameH
            drawPath(Path().apply { moveTo(fx, fy + cLen); lineTo(fx, fy); lineTo(fx + cLen, fy) }, Color.White, style = cStroke)
            drawPath(Path().apply { moveTo(fr - cLen, fy); lineTo(fr, fy); lineTo(fr, fy + cLen) }, Color.White, style = cStroke)
            drawPath(Path().apply { moveTo(fx, fb - cLen); lineTo(fx, fb); lineTo(fx + cLen, fb) }, Color.White, style = cStroke)
            drawPath(Path().apply { moveTo(fr - cLen, fb); lineTo(fr, fb); lineTo(fr, fb - cLen) }, Color.White, style = cStroke)
        }

        // 2. Draggable original photo inside the frame (sliding UP adds room on BOTTOM, etc.)
        val photoWdp = with(density) { unitW.toDp() }
        val photoHdp = with(density) { unitH.toDp() }
        val offsetXPx = (photoLeft + unitW * 0.5f) - availW * 0.5f
        val offsetYPx = (photoTop + unitH * 0.5f) - availH * 0.5f

        Box(
            modifier = Modifier
                .offset { IntOffset(offsetXPx.roundToInt(), offsetYPx.roundToInt()) }
                .size(photoWdp, photoHdp)
                .pointerInput(unitW, unitH) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        val p = latestPad
                        val totalX = p.leftFrac + p.rightFrac
                        val totalY = p.topFrac + p.bottomFrac
                        val dxFrac = drag.x / unitW.coerceAtLeast(1f)
                        val dyFrac = drag.y / unitH.coerceAtLeast(1f)

                        var newL = (p.leftFrac + dxFrac).coerceIn(0f, totalX)
                        var newR = totalX - newL
                        var newT = (p.topFrac + dyFrac).coerceIn(0f, totalY)
                        var newB = totalY - newT

                        // Light snap to center when near halfway
                        if (totalX > 0.04f && abs(newL - newR) < 0.025f) {
                            if (abs(p.leftFrac - p.rightFrac) >= 0.025f) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            newL = totalX * 0.5f
                            newR = totalX * 0.5f
                        }
                        if (totalY > 0.04f && abs(newT - newB) < 0.025f) {
                            if (abs(p.topFrac - p.bottomFrac) >= 0.025f) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            newT = totalY * 0.5f
                            newB = totalY * 0.5f
                        }
                        latestCallback(ExtendPadState(newL, newT, newR, newB))
                    }
                }
                .testTag("extend_photo_drag_area")
        ) {
            Image(
                bitmap = previewBitmap.asImageBitmap(),
                contentDescription = "Original photo inside extend frame",
                contentScale = ContentScale.FillBounds,
                colorFilter = colorFilter,
                modifier = Modifier.fillMaxSize()
            )
        }

        // 3. Invisible 44.dp touch targets for all 8 handle grips (4 edges + 4 corners)
        @Composable
        fun DragGrip(
            cx: Float,
            cy: Float,
            tag: String,
            onDragDelta: (dxFrac: Float, dyFrac: Float) -> Unit
        ) {
            val ox = cx - availW * 0.5f
            val oy = cy - availH * 0.5f
            val latestOnDrag by rememberUpdatedState(onDragDelta)
            Box(
                modifier = Modifier
                    .offset { IntOffset(ox.roundToInt(), oy.roundToInt()) }
                    .size(with(density) { handleSizePx.toDp() })
                    .pointerInput(unitW, unitH) {
                        detectDragGestures { change, drag ->
                            change.consume()
                            latestOnDrag(drag.x / unitW.coerceAtLeast(1f), drag.y / unitH.coerceAtLeast(1f))
                        }
                    }
                    .testTag(tag)
            )
        }

        // Edges
        DragGrip(frameLeft + frameW / 2f, frameTop, "extend_grip_top") { _, dy ->
            val p = latestPad
            latestCallback(p.copy(topFrac = (p.topFrac - dy).coerceIn(0f, 1.2f)))
        }
        DragGrip(frameLeft + frameW / 2f, frameTop + frameH, "extend_grip_bottom") { _, dy ->
            val p = latestPad
            latestCallback(p.copy(bottomFrac = (p.bottomFrac + dy).coerceIn(0f, 1.2f)))
        }
        DragGrip(frameLeft, frameTop + frameH / 2f, "extend_grip_left") { dx, _ ->
            val p = latestPad
            latestCallback(p.copy(leftFrac = (p.leftFrac - dx).coerceIn(0f, 1.2f)))
        }
        DragGrip(frameLeft + frameW, frameTop + frameH / 2f, "extend_grip_right") { dx, _ ->
            val p = latestPad
            latestCallback(p.copy(rightFrac = (p.rightFrac + dx).coerceIn(0f, 1.2f)))
        }
        // Corners
        DragGrip(frameLeft, frameTop, "extend_grip_tl") { dx, dy ->
            val p = latestPad
            latestCallback(p.copy(leftFrac = (p.leftFrac - dx).coerceIn(0f, 1.2f), topFrac = (p.topFrac - dy).coerceIn(0f, 1.2f)))
        }
        DragGrip(frameLeft + frameW, frameTop, "extend_grip_tr") { dx, dy ->
            val p = latestPad
            latestCallback(p.copy(rightFrac = (p.rightFrac + dx).coerceIn(0f, 1.2f), topFrac = (p.topFrac - dy).coerceIn(0f, 1.2f)))
        }
        DragGrip(frameLeft, frameTop + frameH, "extend_grip_bl") { dx, dy ->
            val p = latestPad
            latestCallback(p.copy(leftFrac = (p.leftFrac - dx).coerceIn(0f, 1.2f), bottomFrac = (p.bottomFrac + dy).coerceIn(0f, 1.2f)))
        }
        DragGrip(frameLeft + frameW, frameTop + frameH, "extend_grip_br") { dx, dy ->
            val p = latestPad
            latestCallback(p.copy(rightFrac = (p.rightFrac + dx).coerceIn(0f, 1.2f), bottomFrac = (p.bottomFrac + dy).coerceIn(0f, 1.2f)))
        }

        // 4. Micro-badges on active expanded sides
        @Composable
        fun SidePxBadge(label: String, cx: Float, cy: Float) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.72f),
                border = BorderStroke(0.5.dp, accentColor.copy(alpha = 0.6f)),
                modifier = Modifier.offset {
                    IntOffset((cx - availW * 0.5f).roundToInt(), (cy - availH * 0.5f).roundToInt())
                }
            ) {
                Text(
                    text = label,
                    style = studioText(9.5f, FontWeight.SemiBold, Color.White, tabular = true),
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }

        if (pxInfo.addT >= 16) {
            SidePxBadge("TOP +${pxInfo.addT}px", frameLeft + frameW / 2f, frameTop + (photoTop - frameTop) / 2f)
        }
        if (pxInfo.addB >= 16) {
            SidePxBadge("BTM +${pxInfo.addB}px", frameLeft + frameW / 2f, (photoTop + unitH) + (frameTop + frameH - (photoTop + unitH)) / 2f)
        }
        if (pxInfo.addL >= 16) {
            SidePxBadge("+${pxInfo.addL}px", frameLeft + (photoLeft - frameLeft) / 2f, photoTop + unitH / 2f)
        }
        if (pxInfo.addR >= 16) {
            SidePxBadge("+${pxInfo.addR}px", (photoLeft + unitW) + (frameLeft + frameW - (photoLeft + unitW)) / 2f, photoTop + unitH / 2f)
        }
    }
}
