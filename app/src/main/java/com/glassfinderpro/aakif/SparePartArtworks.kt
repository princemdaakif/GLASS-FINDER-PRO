package com.glassfinderpro.aakif

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * High-detail, realistic layered Compose `Canvas` illustrations for every [SparePartType]
 * and cover product (`Back Cover` & `Flip Cover`).
 *
 * Uses transparent backing by default so metallic, gold, amber, PCB-green, matte silicone,
 * and stitched-leather gradients sit naturally on dark radial-glow surfaces with soft drop shadows.
 */
@Composable
fun SparePartArtwork(
    partType: SparePartType,
    size: Dp = 50.dp,
    backingColor: Color = Color.Transparent,
    cornerRadius: Dp = size * 0.25f,
    innerPaddingFraction: Float = 0.04f,
    modifier: Modifier = Modifier
) {
    val containerMod = if (backingColor.alpha > 0f) {
        modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(backingColor)
            .padding(size * innerPaddingFraction)
    } else {
        modifier
            .size(size)
            .padding(size * innerPaddingFraction)
    }
    Box(
        modifier = containerMod,
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            when (partType) {
                SparePartType.DISPLAY -> drawDisplayComboArt()
                SparePartType.BATTERY -> drawBatteryArt()
                SparePartType.CC_BOARD -> drawCcBoardArt()
                SparePartType.MIDDLE_FRAME -> drawMiddleFrameArt()
                SparePartType.SIM_TRAY -> drawSimTrayArt()
                SparePartType.RINGER -> drawRingerArt()
                SparePartType.SPEAKER -> drawEarSpeakerArt()
                SparePartType.BACK_PANEL -> drawBackPanelArt()
                SparePartType.CAMERA_GLASS -> drawCamGlassArt()
                SparePartType.POWER_FLEX -> drawPowerFlexArt()
                SparePartType.BACK_COVER -> drawBackCoverArt()
                SparePartType.FLIP_COVER -> drawFlipCoverArt()
            }
        }
    }
}

private fun DrawScope.drawDisplayComboArt() {
    val w = size.width
    val h = size.height

    // Soft ambient shadow underneath
    drawOval(
        color = Color.Black.copy(alpha = 0.42f),
        topLeft = Offset(w * 0.14f, h * 0.86f),
        size = Size(w * 0.72f, h * 0.11f)
    )

    // Gold/amber polyimide FPC flex cable ribbon curling out bottom
    val flexPath = Path().apply {
        moveTo(w * 0.42f, h * 0.69f)
        lineTo(w * 0.54f, h * 0.69f)
        lineTo(w * 0.55f, h * 0.83f)
        lineTo(w * 0.77f, h * 0.85f)
        lineTo(w * 0.77f, h * 0.94f)
        lineTo(w * 0.48f, h * 0.94f)
        lineTo(w * 0.42f, h * 0.87f)
        close()
    }
    drawPath(
        path = flexPath,
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFFF59E0B), Color(0xFFD97706), Color(0xFF92400E)),
            start = Offset(w * 0.42f, h * 0.69f),
            end = Offset(w * 0.77f, h * 0.94f)
        )
    )
    // Gold connector fingers & black stiffener bar
    drawRoundRect(
        color = Color(0xFF1E293B),
        topLeft = Offset(w * 0.52f, h * 0.86f),
        size = Size(w * 0.22f, h * 0.065f),
        cornerRadius = CornerRadius(w * 0.015f, w * 0.015f)
    )
    for (i in 0..4) {
        val px = w * (0.55f + i * 0.04f)
        drawLine(
            color = Color(0xFFFDE68A),
            start = Offset(px, h * 0.875f),
            end = Offset(px, h * 0.915f),
            strokeWidth = w * 0.018f,
            cap = StrokeCap.Round
        )
    }

    rotate(degrees = -11f, pivot = Offset(w * 0.48f, h * 0.44f)) {
        // Outer metallic bezel frame shadow
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.45f),
            topLeft = Offset(w * 0.24f, h * 0.09f),
            size = Size(w * 0.54f, h * 0.76f),
            cornerRadius = CornerRadius(w * 0.10f, w * 0.10f)
        )
        // Outer dark glass bezel
        drawRoundRect(
            brush = Brush.linearGradient(
                listOf(Color(0xFF475569), Color(0xFF0F172A), Color(0xFF1E293B))
            ),
            topLeft = Offset(w * 0.21f, h * 0.05f),
            size = Size(w * 0.54f, h * 0.76f),
            cornerRadius = CornerRadius(w * 0.095f, w * 0.095f)
        )
        // Rich OLED panel display glass
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF38BDF8), Color(0xFF2563EB), Color(0xFF4F46E5), Color(0xFF0F172A)),
                start = Offset(w * 0.24f, h * 0.08f),
                end = Offset(w * 0.72f, h * 0.78f)
            ),
            topLeft = Offset(w * 0.24f, h * 0.08f),
            size = Size(w * 0.48f, h * 0.70f),
            cornerRadius = CornerRadius(w * 0.072f, w * 0.072f)
        )
        // Fine glossy bezel highlight
        drawRoundRect(
            color = Color.White.copy(alpha = 0.25f),
            topLeft = Offset(w * 0.24f, h * 0.08f),
            size = Size(w * 0.48f, h * 0.70f),
            cornerRadius = CornerRadius(w * 0.072f, w * 0.072f),
            style = Stroke(width = w * 0.014f)
        )
        // Specular diagonal glass sheen
        val sheen = Path().apply {
            moveTo(w * 0.245f, h * 0.36f)
            lineTo(w * 0.56f, h * 0.08f)
            lineTo(w * 0.69f, h * 0.08f)
            lineTo(w * 0.245f, h * 0.50f)
            close()
        }
        drawPath(sheen, Color.White.copy(alpha = 0.26f))
        val sheenThin = Path().apply {
            moveTo(w * 0.34f, h * 0.78f)
            lineTo(w * 0.72f, h * 0.44f)
            lineTo(w * 0.72f, h * 0.50f)
            lineTo(w * 0.41f, h * 0.78f)
            close()
        }
        drawPath(sheenThin, Color.White.copy(alpha = 0.14f))
        // Punch-hole camera dot with lens ring
        drawCircle(Color(0xFF090D16), radius = w * 0.032f, center = Offset(w * 0.48f, h * 0.135f))
        drawCircle(Color(0xFF38BDF8).copy(alpha = 0.6f), radius = w * 0.013f, center = Offset(w * 0.474f, h * 0.128f))
    }
}

private fun DrawScope.drawBatteryArt() {
    val w = size.width
    val h = size.height

    // Soft ground shadow
    drawOval(
        color = Color.Black.copy(alpha = 0.42f),
        topLeft = Offset(w * 0.18f, h * 0.89f),
        size = Size(w * 0.64f, h * 0.09f)
    )

    // Top gold/amber battery FPC flex connector
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Color(0xFFF59E0B), Color(0xFFB45309))),
        topLeft = Offset(w * 0.33f, h * 0.04f),
        size = Size(w * 0.22f, h * 0.15f),
        cornerRadius = CornerRadius(w * 0.025f, w * 0.025f)
    )
    drawRect(
        color = Color(0xFF111827),
        topLeft = Offset(w * 0.355f, h * 0.055f),
        size = Size(w * 0.17f, h * 0.055f)
    )
    drawLine(Color(0xFFFDE047), Offset(w * 0.37f, h * 0.082f), Offset(w * 0.51f, h * 0.082f), strokeWidth = w * 0.02f)

    // Dark protection IC board strip
    drawRoundRect(
        brush = Brush.horizontalGradient(listOf(Color(0xFF0F172A), Color(0xFF1E293B), Color(0xFF0F172A))),
        topLeft = Offset(w * 0.24f, h * 0.14f),
        size = Size(w * 0.52f, h * 0.09f),
        cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
    )

    // Brushed metallic silver Li-ion pouch cell
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFFE2E8F0), Color(0xFF94A3B8), Color(0xFFCBD5E1), Color(0xFF64748B)),
            start = Offset(w * 0.20f, h * 0.19f),
            end = Offset(w * 0.80f, h * 0.92f)
        ),
        topLeft = Offset(w * 0.20f, h * 0.19f),
        size = Size(w * 0.60f, h * 0.73f),
        cornerRadius = CornerRadius(w * 0.085f, w * 0.085f)
    )
    // Glossy left highlight edge
    drawRoundRect(
        color = Color.White.copy(alpha = 0.52f),
        topLeft = Offset(w * 0.22f, h * 0.21f),
        size = Size(w * 0.56f, h * 0.69f),
        cornerRadius = CornerRadius(w * 0.07f, w * 0.07f),
        style = Stroke(width = w * 0.018f)
    )
    // Soft dark band label
    drawRoundRect(
        color = Color(0xFF0F172A).copy(alpha = 0.84f),
        topLeft = Offset(w * 0.25f, h * 0.28f),
        size = Size(w * 0.50f, h * 0.56f),
        cornerRadius = CornerRadius(w * 0.055f, w * 0.055f)
    )
    // Subtle gold lightning bolt emblem
    val bolt = Path().apply {
        moveTo(w * 0.545f, h * 0.34f)
        lineTo(w * 0.39f, h * 0.55f)
        lineTo(w * 0.49f, h * 0.55f)
        lineTo(w * 0.445f, h * 0.72f)
        lineTo(w * 0.61f, h * 0.49f)
        lineTo(w * 0.505f, h * 0.49f)
        close()
    }
    drawPath(bolt, Brush.verticalGradient(listOf(Color(0xFFFEF08A), Color(0xFFF59E0B), Color(0xFFD97706))))
    // Cell spec lines
    drawLine(Color.White.copy(alpha = 0.38f), Offset(w * 0.32f, h * 0.77f), Offset(w * 0.68f, h * 0.77f), strokeWidth = w * 0.022f, cap = StrokeCap.Round)
    drawLine(Color.White.copy(alpha = 0.22f), Offset(w * 0.37f, h * 0.81f), Offset(w * 0.63f, h * 0.81f), strokeWidth = w * 0.016f, cap = StrokeCap.Round)
}

private fun DrawScope.drawCcBoardArt() {
    val w = size.width
    val h = size.height

    // Shadow under PCB
    drawOval(
        color = Color.Black.copy(alpha = 0.38f),
        topLeft = Offset(w * 0.10f, h * 0.74f),
        size = Size(w * 0.80f, h * 0.15f)
    )

    // Green PCB substrate with top connector tab
    val pcb = Path().apply {
        moveTo(w * 0.07f, h * 0.30f)
        lineTo(w * 0.37f, h * 0.30f)
        lineTo(w * 0.41f, h * 0.16f)
        lineTo(w * 0.63f, h * 0.16f)
        lineTo(w * 0.67f, h * 0.30f)
        lineTo(w * 0.93f, h * 0.30f)
        lineTo(w * 0.93f, h * 0.74f)
        lineTo(w * 0.07f, h * 0.74f)
        close()
    }
    drawPath(
        path = pcb,
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF10B981), Color(0xFF047857), Color(0xFF064E3B)),
            start = Offset(w * 0.07f, h * 0.16f),
            end = Offset(w * 0.93f, h * 0.74f)
        )
    )
    drawPath(
        path = pcb,
        color = Color(0xFF6EE7B7).copy(alpha = 0.35f),
        style = Stroke(width = w * 0.015f, join = StrokeJoin.Round)
    )

    // Copper trace lines
    drawLine(Color(0xFF34D399).copy(alpha = 0.6f), Offset(w * 0.15f, h * 0.44f), Offset(w * 0.36f, h * 0.44f), strokeWidth = w * 0.02f)
    drawLine(Color(0xFF34D399).copy(alpha = 0.6f), Offset(w * 0.65f, h * 0.44f), Offset(w * 0.85f, h * 0.44f), strokeWidth = w * 0.02f)
    drawLine(Color(0xFF34D399).copy(alpha = 0.45f), Offset(w * 0.66f, h * 0.56f), Offset(w * 0.85f, h * 0.56f), strokeWidth = w * 0.018f)

    // Metallic silver USB-C receptacle shell
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Color(0xFFF8FAFC), Color(0xFF94A3B8), Color(0xFF475569))),
        topLeft = Offset(w * 0.36f, h * 0.54f),
        size = Size(w * 0.28f, h * 0.29f),
        cornerRadius = CornerRadius(w * 0.048f, w * 0.048f)
    )
    drawRoundRect(
        color = Color(0xFF0F172A),
        topLeft = Offset(w * 0.41f, h * 0.70f),
        size = Size(w * 0.18f, h * 0.07f),
        cornerRadius = CornerRadius(w * 0.032f, w * 0.032f)
    )
    drawLine(Color(0xFFFBBF24), Offset(w * 0.44f, h * 0.735f), Offset(w * 0.56f, h * 0.735f), strokeWidth = w * 0.016f)

    // IC chip + gold pads + RF coax jack + mic
    drawRoundRect(Color(0xFF0F172A), topLeft = Offset(w * 0.15f, h * 0.51f), size = Size(w * 0.14f, h * 0.14f), cornerRadius = CornerRadius(w * 0.02f, w * 0.02f))
    drawCircle(Color(0xFFFBBF24), radius = w * 0.042f, center = Offset(w * 0.22f, h * 0.39f))
    drawCircle(Color(0xFF92400E), radius = w * 0.018f, center = Offset(w * 0.22f, h * 0.39f))
    drawCircle(Color(0xFFFBBF24), radius = w * 0.040f, center = Offset(w * 0.80f, h * 0.40f))
    drawCircle(Color(0xFF92400E), radius = w * 0.016f, center = Offset(w * 0.80f, h * 0.40f))
    // Coaxial antenna socket
    drawCircle(Color(0xFFE2E8F0), radius = w * 0.056f, center = Offset(w * 0.77f, h * 0.61f))
    drawCircle(Color(0xFFFBBF24), radius = w * 0.028f, center = Offset(w * 0.77f, h * 0.61f))
    drawCircle(Color(0xFF0F172A), radius = w * 0.013f, center = Offset(w * 0.77f, h * 0.61f))
    // Top BTB connector
    drawRoundRect(Color(0xFF1E293B), topLeft = Offset(w * 0.44f, h * 0.20f), size = Size(w * 0.16f, h * 0.085f), cornerRadius = CornerRadius(w * 0.018f, w * 0.018f))
    drawLine(Color(0xFFFDE047), Offset(w * 0.46f, h * 0.242f), Offset(w * 0.58f, h * 0.242f), strokeWidth = w * 0.022f)
}

private fun DrawScope.drawMiddleFrameArt() {
    val w = size.width
    val h = size.height

    // Soft ambient shadow
    drawOval(
        color = Color.Black.copy(alpha = 0.40f),
        topLeft = Offset(w * 0.18f, h * 0.89f),
        size = Size(w * 0.64f, h * 0.09f)
    )

    // Brushed aluminum outer chassis
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFFF1F5F9), Color(0xFF94A3B8), Color(0xFF475569), Color(0xFFCBD5E1)),
            start = Offset(w * 0.19f, h * 0.05f),
            end = Offset(w * 0.81f, h * 0.93f)
        ),
        topLeft = Offset(w * 0.19f, h * 0.05f),
        size = Size(w * 0.62f, h * 0.87f),
        cornerRadius = CornerRadius(w * 0.125f, w * 0.125f)
    )
    // Specular aluminum rim highlight
    drawRoundRect(
        color = Color.White.copy(alpha = 0.55f),
        topLeft = Offset(w * 0.20f, h * 0.06f),
        size = Size(w * 0.60f, h * 0.85f),
        cornerRadius = CornerRadius(w * 0.115f, w * 0.115f),
        style = Stroke(width = w * 0.015f)
    )
    // Inner recessed chassis bay
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Color(0xFF0F172A), Color(0xFF1E293B))),
        topLeft = Offset(w * 0.26f, h * 0.12f),
        size = Size(w * 0.48f, h * 0.73f),
        cornerRadius = CornerRadius(w * 0.075f, w * 0.075f)
    )
    // Aluminum cross-rib structural plate
    drawRect(
        brush = Brush.horizontalGradient(listOf(Color(0xFF64748B), Color(0xFFCBD5E1), Color(0xFF64748B))),
        topLeft = Offset(w * 0.26f, h * 0.36f),
        size = Size(w * 0.48f, h * 0.055f)
    )
    // Lower mid brace
    drawRect(
        color = Color(0xFF475569),
        topLeft = Offset(w * 0.26f, h * 0.70f),
        size = Size(w * 0.48f, h * 0.03f)
    )
    // Top camera window cutout
    drawRoundRect(
        brush = Brush.linearGradient(listOf(Color(0xFFE2E8F0), Color(0xFF94A3B8))),
        topLeft = Offset(w * 0.305f, h * 0.16f),
        size = Size(w * 0.17f, h * 0.165f),
        cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
    )
    drawRoundRect(
        color = Color(0xFF0B1222),
        topLeft = Offset(w * 0.325f, h * 0.18f),
        size = Size(w * 0.13f, h * 0.125f),
        cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
    )
    // Screw bosses
    drawCircle(Color(0xFFE2E8F0), radius = w * 0.022f, center = Offset(w * 0.67f, h * 0.17f))
    drawCircle(Color(0xFFE2E8F0), radius = w * 0.022f, center = Offset(w * 0.31f, h * 0.79f))
    drawCircle(Color(0xFFE2E8F0), radius = w * 0.022f, center = Offset(w * 0.67f, h * 0.79f))
    // Side tactile button slots
    drawRect(Color(0xFF334155), topLeft = Offset(w * 0.80f, h * 0.27f), size = Size(w * 0.038f, h * 0.13f))
    drawRect(Color(0xFF334155), topLeft = Offset(w * 0.80f, h * 0.44f), size = Size(w * 0.038f, h * 0.09f))
}

private fun DrawScope.drawSimTrayArt() {
    val w = size.width
    val h = size.height

    drawOval(
        color = Color.Black.copy(alpha = 0.36f),
        topLeft = Offset(w * 0.14f, h * 0.72f),
        size = Size(w * 0.72f, h * 0.14f)
    )

    rotate(degrees = -16f, pivot = Offset(w * 0.5f, h * 0.49f)) {
        // Metallic brushed tray frame
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFE2E8F0), Color(0xFF94A3B8), Color(0xFF475569)),
                start = Offset(w * 0.12f, h * 0.26f),
                end = Offset(w * 0.88f, h * 0.72f)
            ),
            topLeft = Offset(w * 0.13f, h * 0.28f),
            size = Size(w * 0.75f, h * 0.44f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
        )
        // Left bevel outer seal bar + ejector pin hole
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFFF8FAFC), Color(0xFFCBD5E1), Color(0xFF64748B))),
            topLeft = Offset(w * 0.09f, h * 0.25f),
            size = Size(w * 0.14f, h * 0.50f),
            cornerRadius = CornerRadius(w * 0.055f, w * 0.055f)
        )
        drawCircle(Color(0xFF0F172A), radius = w * 0.034f, center = Offset(w * 0.16f, h * 0.62f))
        // Dual SIM cutouts (one with realistic gold chip card inside)
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFFFDE047), Color(0xFFD97706))),
            topLeft = Offset(w * 0.28f, h * 0.34f),
            size = Size(w * 0.25f, h * 0.32f),
            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
        )
        // Chip contact grid lines
        drawLine(Color(0xFF92400E), Offset(w * 0.28f, h * 0.49f), Offset(w * 0.53f, h * 0.49f), strokeWidth = w * 0.015f)
        drawLine(Color(0xFF92400E), Offset(w * 0.405f, h * 0.34f), Offset(w * 0.405f, h * 0.66f), strokeWidth = w * 0.015f)
        // Empty second nano-SIM bay
        drawRoundRect(
            color = Color(0xFF0F172A).copy(alpha = 0.78f),
            topLeft = Offset(w * 0.57f, h * 0.34f),
            size = Size(w * 0.25f, h * 0.32f),
            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
        )
    }
}

private fun DrawScope.drawRingerArt() {
    val w = size.width
    val h = size.height

    drawOval(
        color = Color.Black.copy(alpha = 0.42f),
        topLeft = Offset(w * 0.12f, h * 0.74f),
        size = Size(w * 0.76f, h * 0.15f)
    )

    // Acoustic loudspeaker buzzer enclosure
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF475569), Color(0xFF1E293B), Color(0xFF0F172A)),
            start = Offset(w * 0.10f, h * 0.22f),
            end = Offset(w * 0.90f, h * 0.78f)
        ),
        topLeft = Offset(w * 0.10f, h * 0.22f),
        size = Size(w * 0.80f, h * 0.56f),
        cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
    )
    drawRoundRect(
        color = Color.White.copy(alpha = 0.18f),
        topLeft = Offset(w * 0.10f, h * 0.22f),
        size = Size(w * 0.80f, h * 0.56f),
        cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
        style = Stroke(width = w * 0.015f)
    )
    // Metallic silver speaker grille mesh plate
    drawRoundRect(
        brush = Brush.linearGradient(listOf(Color(0xFFE2E8F0), Color(0xFF94A3B8))),
        topLeft = Offset(w * 0.18f, h * 0.30f),
        size = Size(w * 0.45f, h * 0.40f),
        cornerRadius = CornerRadius(w * 0.065f, w * 0.065f)
    )
    // Fine mesh dot grid
    for (r in 0..3) {
        for (c in 0..4) {
            drawCircle(
                color = Color(0xFF0F172A),
                radius = w * 0.019f,
                center = Offset(w * (0.24f + c * 0.082f), h * (0.37f + r * 0.085f))
            )
        }
    }
    // Dual gold spring pogo contacts
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFEF08A), Color(0xFFD97706))), radius = w * 0.062f, center = Offset(w * 0.755f, h * 0.395f))
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFEF08A), Color(0xFFD97706))), radius = w * 0.062f, center = Offset(w * 0.755f, h * 0.605f))
}

private fun DrawScope.drawEarSpeakerArt() {
    val w = size.width
    val h = size.height

    drawOval(
        color = Color.Black.copy(alpha = 0.38f),
        topLeft = Offset(w * 0.14f, h * 0.69f),
        size = Size(w * 0.72f, h * 0.13f)
    )

    // Brushed metallic receiver capsule
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Color(0xFFE2E8F0), Color(0xFF64748B), Color(0xFF1E293B))),
        topLeft = Offset(w * 0.12f, h * 0.28f),
        size = Size(w * 0.76f, h * 0.42f),
        cornerRadius = CornerRadius(w * 0.13f, w * 0.13f)
    )
    // Recessed acoustic mesh slot
    drawRoundRect(
        color = Color(0xFF0B1222),
        topLeft = Offset(w * 0.22f, h * 0.39f),
        size = Size(w * 0.56f, h * 0.20f),
        cornerRadius = CornerRadius(w * 0.10f, w * 0.10f)
    )
    for (i in 0..7) {
        val x = w * (0.28f + i * 0.063f)
        drawLine(Color(0xFF94A3B8), Offset(x, h * 0.43f), Offset(x, h * 0.55f), strokeWidth = w * 0.018f, cap = StrokeCap.Round)
    }
    // Copper solder contact pads
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFDE047), Color(0xFFB45309))), radius = w * 0.045f, center = Offset(w * 0.18f, h * 0.34f))
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFDE047), Color(0xFFB45309))), radius = w * 0.045f, center = Offset(w * 0.82f, h * 0.34f))
}

private fun DrawScope.drawBackPanelArt() {
    val w = size.width
    val h = size.height

    drawOval(
        color = Color.Black.copy(alpha = 0.42f),
        topLeft = Offset(w * 0.18f, h * 0.89f),
        size = Size(w * 0.64f, h * 0.09f)
    )

    // Glossy sapphire rear glass panel
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF38BDF8), Color(0xFF2563EB), Color(0xFF1E3A8A), Color(0xFF0F172A)),
            start = Offset(w * 0.20f, h * 0.06f),
            end = Offset(w * 0.80f, h * 0.92f)
        ),
        topLeft = Offset(w * 0.21f, h * 0.06f),
        size = Size(w * 0.58f, h * 0.86f),
        cornerRadius = CornerRadius(w * 0.115f, w * 0.115f)
    )
    drawRoundRect(
        color = Color.White.copy(alpha = 0.30f),
        topLeft = Offset(w * 0.21f, h * 0.06f),
        size = Size(w * 0.58f, h * 0.86f),
        cornerRadius = CornerRadius(w * 0.115f, w * 0.115f),
        style = Stroke(width = w * 0.015f)
    )
    // Glossy diagonal light reflection
    val gloss = Path().apply {
        moveTo(w * 0.21f, h * 0.60f)
        lineTo(w * 0.79f, h * 0.22f)
        lineTo(w * 0.79f, h * 0.40f)
        lineTo(w * 0.21f, h * 0.78f)
        close()
    }
    drawPath(gloss, Color.White.copy(alpha = 0.22f))
    // Camera island module with metallic dual lens rings
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Color(0xFF1E293B), Color(0xFF090D16))),
        topLeft = Offset(w * 0.27f, h * 0.13f),
        size = Size(w * 0.25f, h * 0.35f),
        cornerRadius = CornerRadius(w * 0.07f, w * 0.07f)
    )
    listOf(Offset(w * 0.395f, h * 0.225f), Offset(w * 0.395f, h * 0.385f)).forEach { center ->
        drawCircle(Color(0xFFCBD5E1), radius = w * 0.068f, center = center, style = Stroke(w * 0.022f))
        drawCircle(Color(0xFF0F172A), radius = w * 0.052f, center = center)
        drawCircle(Color(0xFF38BDF8).copy(alpha = 0.6f), radius = w * 0.022f, center = Offset(center.x - w * 0.014f, center.y - w * 0.014f))
    }
}

private fun DrawScope.drawCamGlassArt() {
    val w = size.width
    val h = size.height

    drawOval(
        color = Color.Black.copy(alpha = 0.42f),
        topLeft = Offset(w * 0.16f, h * 0.80f),
        size = Size(w * 0.68f, h * 0.12f)
    )

    rotate(degrees = -9f, pivot = Offset(w * 0.5f, h * 0.48f)) {
        // Dark sapphire camera bezel plate
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFF475569), Color(0xFF0F172A), Color(0xFF060B16))),
            topLeft = Offset(w * 0.16f, h * 0.14f),
            size = Size(w * 0.68f, h * 0.70f),
            cornerRadius = CornerRadius(w * 0.15f, w * 0.15f)
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.26f),
            topLeft = Offset(w * 0.16f, h * 0.14f),
            size = Size(w * 0.68f, h * 0.70f),
            cornerRadius = CornerRadius(w * 0.15f, w * 0.15f),
            style = Stroke(width = w * 0.016f)
        )
        // Metallic triple lens rings with sapphire reflections
        val lenses = listOf(
            Offset(w * 0.36f, h * 0.33f) to w * 0.12f,
            Offset(w * 0.36f, h * 0.64f) to w * 0.12f,
            Offset(w * 0.65f, h * 0.49f) to w * 0.095f
        )
        lenses.forEach { (c, r) ->
            drawCircle(
                brush = Brush.linearGradient(listOf(Color(0xFFF8FAFC), Color(0xFF94A3B8), Color(0xFF475569))),
                radius = r,
                center = c,
                style = Stroke(w * 0.032f)
            )
            drawCircle(Color(0xFF0F172A), radius = r * 0.80f, center = c)
            drawCircle(Color(0xFF1D4ED8).copy(alpha = 0.55f), radius = r * 0.46f, center = c)
            drawCircle(Color(0xFF7DD3FC).copy(alpha = 0.75f), radius = r * 0.22f, center = Offset(c.x - r * 0.20f, c.y - r * 0.20f))
        }
        // Warm LED flash ring
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFEF9C3), Color(0xFFF59E0B))), radius = w * 0.048f, center = Offset(w * 0.65f, h * 0.28f))
    }
}

private fun DrawScope.drawPowerFlexArt() {
    val w = size.width
    val h = size.height

    drawOval(
        color = Color.Black.copy(alpha = 0.36f),
        topLeft = Offset(w * 0.20f, h * 0.86f),
        size = Size(w * 0.60f, h * 0.10f)
    )

    // Amber curved polyimide FPC ribbon cable
    val ribbon = Path().apply {
        moveTo(w * 0.23f, h * 0.11f)
        lineTo(w * 0.42f, h * 0.11f)
        lineTo(w * 0.42f, h * 0.57f)
        lineTo(w * 0.75f, h * 0.57f)
        lineTo(w * 0.75f, h * 0.89f)
        lineTo(w * 0.57f, h * 0.89f)
        lineTo(w * 0.57f, h * 0.72f)
        lineTo(w * 0.23f, h * 0.72f)
        close()
    }
    drawPath(
        path = ribbon,
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFFFBBF24), Color(0xFFF59E0B), Color(0xFFB45309)),
            start = Offset(w * 0.23f, h * 0.11f),
            end = Offset(w * 0.75f, h * 0.89f)
        )
    )
    drawPath(
        path = ribbon,
        color = Color(0xFFFEF08A).copy(alpha = 0.35f),
        style = Stroke(width = w * 0.015f, join = StrokeJoin.Round)
    )
    // Tactile metal dome switches (Power + Vol+ / Vol-)
    listOf(h * 0.23f, h * 0.41f, h * 0.59f).forEach { dy ->
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFFF8FAFC), Color(0xFF94A3B8))),
            topLeft = Offset(w * 0.19f, dy - h * 0.045f),
            size = Size(w * 0.17f, h * 0.09f),
            cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
        )
        drawCircle(Color(0xFFF59E0B), radius = w * 0.028f, center = Offset(w * 0.275f, dy))
    }
    // Gold contact fingers at connector tail
    for (i in 0..3) {
        val x = w * (0.60f + i * 0.038f)
        drawLine(Color(0xFFFEF08A), Offset(x, h * 0.76f), Offset(x, h * 0.865f), strokeWidth = w * 0.02f, cap = StrokeCap.Round)
    }
}

/**
 * Hero product illustration: matte blue-navy silicone back case with fine texture, raised edge lip,
 * triple camera cutout with glass lens reflections & flash, tactile side button covers, bottom
 * speaker & USB-C charging port cutouts, and soft ground shadow.
 */
private fun DrawScope.drawBackCoverArt() {
    val w = size.width
    val h = size.height

    // Soft elliptical ground shadow
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(Color.Black.copy(alpha = 0.52f), Color.Transparent),
            center = Offset(w * 0.50f, h * 0.93f),
            radius = w * 0.34f
        ),
        topLeft = Offset(w * 0.16f, h * 0.88f),
        size = Size(w * 0.68f, h * 0.10f)
    )

    // Left subtle edge shadow & Right tactile power/volume button covers
    drawRoundRect(
        color = Color(0xFF1E3A8A),
        topLeft = Offset(w * 0.755f, h * 0.255f),
        size = Size(w * 0.048f, h * 0.115f),
        cornerRadius = CornerRadius(w * 0.022f, w * 0.022f)
    )
    drawRoundRect(
        color = Color(0xFF2563EB),
        topLeft = Offset(w * 0.755f, h * 0.405f),
        size = Size(w * 0.048f, h * 0.085f),
        cornerRadius = CornerRadius(w * 0.022f, w * 0.022f)
    )

    // Matte blue-navy silicone protective outer shell with raised rim
    val caseLeft = w * 0.22f
    val caseTop = h * 0.05f
    val caseWidth = w * 0.55f
    val caseHeight = h * 0.86f
    val caseRadius = CornerRadius(w * 0.12f, w * 0.12f)

    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF263B63), Color(0xFF182848), Color(0xFF101C34), Color(0xFF0B1426)),
            start = Offset(caseLeft, caseTop),
            end = Offset(caseLeft + caseWidth, caseTop + caseHeight)
        ),
        topLeft = Offset(caseLeft, caseTop),
        size = Size(caseWidth, caseHeight),
        cornerRadius = caseRadius
    )

    // Raised matte outer edge lip highlight
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF60A5FA).copy(alpha = 0.65f), Color(0xFF1E3A8A).copy(alpha = 0.45f), Color(0xFF3B82F6).copy(alpha = 0.35f)),
            start = Offset(caseLeft, caseTop),
            end = Offset(caseLeft + caseWidth, caseTop + caseHeight)
        ),
        topLeft = Offset(caseLeft + w * 0.012f, caseTop + h * 0.008f),
        size = Size(caseWidth - w * 0.024f, caseHeight - h * 0.016f),
        cornerRadius = CornerRadius(w * 0.11f, w * 0.11f),
        style = Stroke(width = w * 0.022f)
    )

    // Inner recessed back surface bevel
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF1D2F52).copy(alpha = 0.65f), Color(0xFF101B32).copy(alpha = 0.85f))
        ),
        topLeft = Offset(caseLeft + w * 0.036f, caseTop + h * 0.028f),
        size = Size(caseWidth - w * 0.072f, caseHeight - h * 0.056f),
        cornerRadius = CornerRadius(w * 0.09f, w * 0.09f)
    )

    // Fine matte silicone micro-grip texture dots
    for (r in 0..7) {
        for (c in 0..6) {
            drawCircle(
                color = Color(0xFF93C5FD).copy(alpha = 0.06f),
                radius = w * 0.007f,
                center = Offset(w * (0.31f + c * 0.062f), h * (0.49f + r * 0.044f))
            )
        }
    }

    // Subtle MagSafe/emblem matte shine in center
    drawCircle(
        color = Color(0xFF93C5FD).copy(alpha = 0.08f),
        radius = w * 0.12f,
        center = Offset(w * 0.495f, h * 0.56f),
        style = Stroke(width = w * 0.016f)
    )

    // Raised rectangular camera island cutout bevel
    val camLeft = w * 0.275f
    val camTop = h * 0.105f
    val camW = w * 0.265f
    val camH = h * 0.305f
    drawRoundRect(
        brush = Brush.linearGradient(listOf(Color(0xFF60A5FA), Color(0xFF1D4ED8), Color(0xFF0F172A))),
        topLeft = Offset(camLeft, camTop),
        size = Size(camW, camH),
        cornerRadius = CornerRadius(w * 0.072f, w * 0.072f)
    )
    drawRoundRect(
        color = Color(0xFF070B16),
        topLeft = Offset(camLeft + w * 0.02f, camTop + h * 0.018f),
        size = Size(camW - w * 0.04f, camH - h * 0.036f),
        cornerRadius = CornerRadius(w * 0.056f, w * 0.056f)
    )

    // Triple camera lenses with glass reflections
    val lensCoords = listOf(
        Offset(camLeft + camW * 0.34f, camTop + camH * 0.28f) to w * 0.048f,
        Offset(camLeft + camW * 0.34f, camTop + camH * 0.69f) to w * 0.048f,
        Offset(camLeft + camW * 0.72f, camTop + camH * 0.48f) to w * 0.040f
    )
    lensCoords.forEach { (center, radius) ->
        drawCircle(
            brush = Brush.linearGradient(listOf(Color(0xFFCBD5E1), Color(0xFF334155))),
            radius = radius,
            center = center,
            style = Stroke(width = w * 0.016f)
        )
        drawCircle(Color(0xFF0F172A), radius = radius * 0.80f, center = center)
        drawCircle(Color(0xFF2563EB).copy(alpha = 0.50f), radius = radius * 0.48f, center = center)
        drawCircle(Color(0xFFBAE6FD).copy(alpha = 0.80f), radius = radius * 0.21f, center = Offset(center.x - radius * 0.22f, center.y - radius * 0.22f))
    }
    // Flash dot
    drawCircle(
        brush = Brush.radialGradient(listOf(Color(0xFFFEF9C3), Color(0xFFF59E0B))),
        radius = w * 0.022f,
        center = Offset(camLeft + camW * 0.72f, camTop + camH * 0.22f)
    )

    // Bottom cutouts: USB-C charging port & speaker grilles
    drawRoundRect(
        color = Color(0xFF050811),
        topLeft = Offset(w * 0.445f, h * 0.87f),
        size = Size(w * 0.10f, h * 0.026f),
        cornerRadius = CornerRadius(w * 0.014f, w * 0.014f)
    )
    for (i in 0..2) {
        drawCircle(Color(0xFF050811), radius = w * 0.010f, center = Offset(w * (0.335f + i * 0.028f), h * 0.883f))
        drawCircle(Color(0xFF050811), radius = w * 0.010f, center = Offset(w * (0.585f + i * 0.028f), h * 0.883f))
    }
}

/**
 * Hero product illustration: navy leather wallet flip cover shown open (left flap, right back shell),
 * crisp center spine fold, cream perimeter stitching, gold magnetic clasp, inner card slots,
 * rear camera cutout on right shell, and soft ground shadow.
 */
private fun DrawScope.drawFlipCoverArt() {
    val w = size.width
    val h = size.height

    // Soft elliptical ground shadow
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(Color.Black.copy(alpha = 0.50f), Color.Transparent),
            center = Offset(w * 0.50f, h * 0.90f),
            radius = w * 0.46f
        ),
        topLeft = Offset(w * 0.04f, h * 0.84f),
        size = Size(w * 0.92f, h * 0.12f)
    )

    val stitchColor = Color(0xFFF3E7C9).copy(alpha = 0.85f)
    val stitchEffect = PathEffect.dashPathEffect(floatArrayOf(w * 0.026f, w * 0.020f), 0f)

    // Left leather wallet flap
    val leftTop = h * 0.13f
    val panelH = h * 0.72f
    val leftPanelW = w * 0.395f
    val rightPanelX = w * 0.525f
    val spineX = w * 0.468f
    val spineW = w * 0.062f

    // Spine fold connector behind panels
    drawRoundRect(
        brush = Brush.horizontalGradient(
            colors = listOf(Color(0xFF0B1426), Color(0xFF223659), Color(0xFF0B1426))
        ),
        topLeft = Offset(spineX, leftTop - h * 0.006f),
        size = Size(spineW, panelH + h * 0.012f),
        cornerRadius = CornerRadius(w * 0.02f, w * 0.02f)
    )

    // Left flap body
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF21365C), Color(0xFF152544), Color(0xFF0D182D)),
            start = Offset(w * 0.08f, leftTop),
            end = Offset(w * 0.48f, leftTop + panelH)
        ),
        topLeft = Offset(w * 0.08f, leftTop),
        size = Size(leftPanelW, panelH),
        cornerRadius = CornerRadius(w * 0.07f, w * 0.07f)
    )
    // Cream stitching on left flap
    drawRoundRect(
        color = stitchColor,
        topLeft = Offset(w * 0.11f, leftTop + h * 0.028f),
        size = Size(leftPanelW - w * 0.06f, panelH - h * 0.056f),
        cornerRadius = CornerRadius(w * 0.048f, w * 0.048f),
        style = Stroke(width = w * 0.011f, pathEffect = stitchEffect)
    )
    // Inner leather card-slot pockets on left flap
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Color(0xFF1C2E52), Color(0xFF101B33))),
        topLeft = Offset(w * 0.135f, h * 0.46f),
        size = Size(w * 0.285f, h * 0.30f),
        cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
    )
    drawLine(stitchColor.copy(alpha = 0.7f), Offset(w * 0.155f, h * 0.56f), Offset(w * 0.40f, h * 0.56f), strokeWidth = w * 0.01f, cap = StrokeCap.Round)
    drawLine(stitchColor.copy(alpha = 0.7f), Offset(w * 0.155f, h * 0.66f), Offset(w * 0.40f, h * 0.66f), strokeWidth = w * 0.01f, cap = StrokeCap.Round)
    // Small embossed accent arc on upper left flap
    drawLine(Color(0xFF60A5FA).copy(alpha = 0.25f), Offset(w * 0.16f, h * 0.27f), Offset(w * 0.39f, h * 0.27f), strokeWidth = w * 0.015f, cap = StrokeCap.Round)

    // Right leather back shell panel
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF1D3156), Color(0xFF13223E), Color(0xFF0B1426)),
            start = Offset(rightPanelX, leftTop),
            end = Offset(rightPanelX + leftPanelW, leftTop + panelH)
        ),
        topLeft = Offset(rightPanelX, leftTop),
        size = Size(leftPanelW, panelH),
        cornerRadius = CornerRadius(w * 0.07f, w * 0.07f)
    )
    // Cream stitching on right back shell
    drawRoundRect(
        color = stitchColor,
        topLeft = Offset(rightPanelX + w * 0.03f, leftTop + h * 0.028f),
        size = Size(leftPanelW - w * 0.06f, panelH - h * 0.056f),
        cornerRadius = CornerRadius(w * 0.048f, w * 0.048f),
        style = Stroke(width = w * 0.011f, pathEffect = stitchEffect)
    )

    // Center spine crease lines
    drawLine(Color.Black.copy(alpha = 0.48f), Offset(w * 0.499f, leftTop + h * 0.02f), Offset(w * 0.499f, leftTop + panelH - h * 0.02f), strokeWidth = w * 0.014f)
    drawLine(Color.White.copy(alpha = 0.14f), Offset(w * 0.514f, leftTop + h * 0.02f), Offset(w * 0.514f, leftTop + panelH - h * 0.02f), strokeWidth = w * 0.008f)

    // Rear camera cutout on right back shell
    val camX = rightPanelX + w * 0.19f
    val camY = leftTop + h * 0.075f
    drawRoundRect(
        color = Color(0xFF070B16),
        topLeft = Offset(camX, camY),
        size = Size(w * 0.135f, h * 0.24f),
        cornerRadius = CornerRadius(w * 0.038f, w * 0.038f)
    )
    drawRoundRect(
        color = Color(0xFF60A5FA).copy(alpha = 0.35f),
        topLeft = Offset(camX, camY),
        size = Size(w * 0.135f, h * 0.24f),
        cornerRadius = CornerRadius(w * 0.038f, w * 0.038f),
        style = Stroke(width = w * 0.012f)
    )
    drawCircle(Color(0xFF94A3B8), radius = w * 0.029f, center = Offset(camX + w * 0.068f, camY + h * 0.068f), style = Stroke(w * 0.012f))
    drawCircle(Color(0xFF38BDF8).copy(alpha = 0.6f), radius = w * 0.013f, center = Offset(camX + w * 0.062f, camY + h * 0.062f))
    drawCircle(Color(0xFF94A3B8), radius = w * 0.029f, center = Offset(camX + w * 0.068f, camY + h * 0.165f), style = Stroke(w * 0.012f))
    drawCircle(Color(0xFF38BDF8).copy(alpha = 0.6f), radius = w * 0.013f, center = Offset(camX + w * 0.062f, camY + h * 0.159f))

    // Gold metallic magnetic clasp tab extending from spine/left flap edge
    drawRoundRect(
        color = Color.Black.copy(alpha = 0.42f),
        topLeft = Offset(w * 0.405f, h * 0.455f),
        size = Size(w * 0.19f, h * 0.115f),
        cornerRadius = CornerRadius(w * 0.045f, w * 0.045f)
    )
    drawRoundRect(
        brush = Brush.horizontalGradient(
            colors = listOf(Color(0xFFD97706), Color(0xFFFDE047), Color(0xFFF59E0B), Color(0xFFB45309))
        ),
        topLeft = Offset(w * 0.40f, h * 0.44f),
        size = Size(w * 0.185f, h * 0.11f),
        cornerRadius = CornerRadius(w * 0.042f, w * 0.042f)
    )
    drawRoundRect(
        color = Color.White.copy(alpha = 0.45f),
        topLeft = Offset(w * 0.405f, h * 0.446f),
        size = Size(w * 0.175f, h * 0.098f),
        cornerRadius = CornerRadius(w * 0.038f, w * 0.038f),
        style = Stroke(width = w * 0.008f)
    )
    drawCircle(
        brush = Brush.radialGradient(listOf(Color(0xFFFFFBEB), Color(0xFFD97706))),
        radius = w * 0.022f,
        center = Offset(w * 0.535f, h * 0.495f)
    )
}
