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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Crisp, layered studio Compose `Canvas` illustrations for every [SparePartType]
 * rendered on a soft rounded backing that reads cleanly in both dark-navy and light themes.
 */
@Composable
fun SparePartArtwork(
    partType: SparePartType,
    size: Dp = 44.dp,
    backingColor: Color = Color(0xFFF3F5FA),
    cornerRadius: Dp = size * 0.29f,
    innerPaddingFraction: Float = 0.11f,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(backingColor)
            .padding(size * innerPaddingFraction),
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
    // Copper FPC ribbon flex cable extending downward
    val flexPath = Path().apply {
        moveTo(w * 0.44f, h * 0.72f)
        lineTo(w * 0.56f, h * 0.72f)
        lineTo(w * 0.56f, h * 0.88f)
        lineTo(w * 0.72f, h * 0.90f)
        lineTo(w * 0.72f, h * 0.96f)
        lineTo(w * 0.48f, h * 0.96f)
        lineTo(w * 0.44f, h * 0.90f)
        close()
    }
    drawPath(flexPath, Brush.linearGradient(listOf(Color(0xFFD97706), Color(0xFFB45309))))
    // Gold pins on flex tail
    for (i in 0..3) {
        val px = w * (0.51f + i * 0.048f)
        drawLine(Color(0xFFFDE68A), Offset(px, h * 0.91f), Offset(px, h * 0.955f), strokeWidth = w * 0.022f)
    }

    rotate(degrees = -12f, pivot = Offset(w * 0.48f, h * 0.44f)) {
        // Outer LCD frame shadow
        drawRoundRect(
            color = Color(0xFF0F172A),
            topLeft = Offset(w * 0.22f, h * 0.06f),
            size = Size(w * 0.54f, h * 0.76f),
            cornerRadius = CornerRadius(w * 0.09f, w * 0.09f)
        )
        // Glowing blue/violet gradient screen
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF38BDF8), Color(0xFF6366F1), Color(0xFF8B5CF6)),
                start = Offset(w * 0.25f, h * 0.08f),
                end = Offset(w * 0.72f, h * 0.80f)
            ),
            topLeft = Offset(w * 0.25f, h * 0.09f),
            size = Size(w * 0.48f, h * 0.70f),
            cornerRadius = CornerRadius(w * 0.065f, w * 0.065f)
        )
        // Glass diagonal highlight
        val sheen = Path().apply {
            moveTo(w * 0.26f, h * 0.34f)
            lineTo(w * 0.58f, h * 0.09f)
            lineTo(w * 0.70f, h * 0.09f)
            lineTo(w * 0.26f, h * 0.48f)
            close()
        }
        drawPath(sheen, Color.White.copy(alpha = 0.26f))
        // Punch-hole camera dot
        drawCircle(Color(0xFF0F172A), radius = w * 0.032f, center = Offset(w * 0.49f, h * 0.145f))
    }
}

private fun DrawScope.drawBatteryArt() {
    val w = size.width
    val h = size.height
    // Top copper contact tab + flex ribbon
    drawRoundRect(
        color = Color(0xFFD97706),
        topLeft = Offset(w * 0.34f, h * 0.05f),
        size = Size(w * 0.22f, h * 0.13f),
        cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
    )
    drawRect(
        color = Color(0xFF1F2937),
        topLeft = Offset(w * 0.27f, h * 0.13f),
        size = Size(w * 0.46f, h * 0.08f)
    )
    // Sleek dark Li-ion pouch cell
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Color(0xFF334155), Color(0xFF0F172A))),
        topLeft = Offset(w * 0.21f, h * 0.18f),
        size = Size(w * 0.58f, h * 0.76f),
        cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
    )
    // Subtle metallic sheen border
    drawRoundRect(
        color = Color(0xFF94A3B8).copy(alpha = 0.4f),
        topLeft = Offset(w * 0.23f, h * 0.20f),
        size = Size(w * 0.54f, h * 0.72f),
        cornerRadius = CornerRadius(w * 0.065f, w * 0.065f),
        style = Stroke(width = w * 0.02f)
    )
    // Gold lightning bolt emblem
    val bolt = Path().apply {
        moveTo(w * 0.54f, h * 0.34f)
        lineTo(w * 0.41f, h * 0.54f)
        lineTo(w * 0.50f, h * 0.54f)
        lineTo(w * 0.45f, h * 0.72f)
        lineTo(w * 0.59f, h * 0.49f)
        lineTo(w * 0.50f, h * 0.49f)
        close()
    }
    drawPath(bolt, Brush.verticalGradient(listOf(Color(0xFFFDE047), Color(0xFFF59E0B))))
    // Printed cell lines
    drawLine(Color.White.copy(alpha = 0.28f), Offset(w * 0.31f, h * 0.80f), Offset(w * 0.69f, h * 0.80f), strokeWidth = w * 0.024f, cap = StrokeCap.Round)
    drawLine(Color.White.copy(alpha = 0.18f), Offset(w * 0.36f, h * 0.86f), Offset(w * 0.64f, h * 0.86f), strokeWidth = w * 0.02f, cap = StrokeCap.Round)
}

private fun DrawScope.drawCcBoardArt() {
    val w = size.width
    val h = size.height
    // Green/teal PCB substrate
    val pcb = Path().apply {
        moveTo(w * 0.08f, h * 0.32f)
        lineTo(w * 0.38f, h * 0.32f)
        lineTo(w * 0.42f, h * 0.18f)
        lineTo(w * 0.62f, h * 0.18f)
        lineTo(w * 0.66f, h * 0.32f)
        lineTo(w * 0.92f, h * 0.32f)
        lineTo(w * 0.92f, h * 0.74f)
        lineTo(w * 0.08f, h * 0.74f)
        close()
    }
    drawPath(pcb, Brush.linearGradient(listOf(Color(0xFF047857), Color(0xFF0F766E))))
    // Subtle PCB trace lines
    drawLine(Color(0xFF34D399).copy(alpha = 0.45f), Offset(w * 0.16f, h * 0.46f), Offset(w * 0.36f, h * 0.46f), strokeWidth = w * 0.022f)
    drawLine(Color(0xFF34D399).copy(alpha = 0.45f), Offset(w * 0.66f, h * 0.56f), Offset(w * 0.84f, h * 0.56f), strokeWidth = w * 0.022f)
    // Silver USB-C port shell
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Color(0xFFE2E8F0), Color(0xFF94A3B8))),
        topLeft = Offset(w * 0.37f, h * 0.56f),
        size = Size(w * 0.26f, h * 0.27f),
        cornerRadius = CornerRadius(w * 0.045f, w * 0.045f)
    )
    drawRoundRect(
        color = Color(0xFF1E293B),
        topLeft = Offset(w * 0.42f, h * 0.71f),
        size = Size(w * 0.16f, h * 0.06f),
        cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
    )
    // Tiny black IC chip + gold test pads + mic hole
    drawRect(Color(0xFF0F172A), topLeft = Offset(w * 0.16f, h * 0.52f), size = Size(w * 0.14f, h * 0.14f))
    drawCircle(Color(0xFFFBBF24), radius = w * 0.042f, center = Offset(w * 0.22f, h * 0.41f))
    drawCircle(Color(0xFFFBBF24), radius = w * 0.038f, center = Offset(w * 0.79f, h * 0.42f))
    drawCircle(Color(0xFFE2E8F0), radius = w * 0.055f, center = Offset(w * 0.76f, h * 0.62f))
    drawCircle(Color(0xFF0F172A), radius = w * 0.022f, center = Offset(w * 0.76f, h * 0.62f))
    // Top flex connector pins
    drawRect(Color(0xFF1E293B), topLeft = Offset(w * 0.45f, h * 0.22f), size = Size(w * 0.14f, h * 0.08f))
    drawLine(Color(0xFFFDE047), Offset(w * 0.47f, h * 0.26f), Offset(w * 0.57f, h * 0.26f), strokeWidth = w * 0.022f)
}

private fun DrawScope.drawMiddleFrameArt() {
    val w = size.width
    val h = size.height
    // Metallic chamfered outer chassis
    drawRoundRect(
        brush = Brush.linearGradient(listOf(Color(0xFFCBD5E1), Color(0xFF475569), Color(0xFF94A3B8))),
        topLeft = Offset(w * 0.20f, h * 0.06f),
        size = Size(w * 0.60f, h * 0.88f),
        cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
    )
    // Inner recessed bay cutout
    drawRoundRect(
        color = Color(0xFF1E293B),
        topLeft = Offset(w * 0.26f, h * 0.12f),
        size = Size(w * 0.48f, h * 0.76f),
        cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
    )
    // Mid structural cross-rib
    drawRect(Color(0xFF64748B), topLeft = Offset(w * 0.26f, h * 0.36f), size = Size(w * 0.48f, h * 0.06f))
    // Top camera window cutout
    drawRoundRect(
        color = Color(0xFFE2E8F0),
        topLeft = Offset(w * 0.31f, h * 0.16f),
        size = Size(w * 0.16f, h * 0.16f),
        cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
    )
    // Side button slots
    drawRect(Color(0xFF334155), topLeft = Offset(w * 0.79f, h * 0.28f), size = Size(w * 0.04f, h * 0.13f))
    drawRect(Color(0xFF334155), topLeft = Offset(w * 0.79f, h * 0.45f), size = Size(w * 0.04f, h * 0.09f))
}

private fun DrawScope.drawSimTrayArt() {
    val w = size.width
    val h = size.height
    rotate(degrees = -16f, pivot = Offset(w * 0.5f, h * 0.5f)) {
        // Outer metallic tray frame
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFF94A3B8), Color(0xFF475569))),
            topLeft = Offset(w * 0.12f, h * 0.28f),
            size = Size(w * 0.76f, h * 0.44f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
        )
        // Left bevel bar + pin hole
        drawRoundRect(
            color = Color(0xFFCBD5E1),
            topLeft = Offset(w * 0.10f, h * 0.26f),
            size = Size(w * 0.13f, h * 0.48f),
            cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
        )
        drawCircle(Color(0xFF0F172A), radius = w * 0.032f, center = Offset(w * 0.165f, h * 0.62f))
        // Dual nano-SIM cutouts
        drawRoundRect(
            color = Color(0xFFF1F5F9),
            topLeft = Offset(w * 0.28f, h * 0.34f),
            size = Size(w * 0.25f, h * 0.32f),
            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
        )
        drawRoundRect(
            color = Color(0xFFF1F5F9),
            topLeft = Offset(w * 0.57f, h * 0.34f),
            size = Size(w * 0.25f, h * 0.32f),
            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
        )
    }
}

private fun DrawScope.drawRingerArt() {
    val w = size.width
    val h = size.height
    // Acoustic loudspeaker buzzer box
    drawRoundRect(
        brush = Brush.linearGradient(listOf(Color(0xFF334155), Color(0xFF0F172A))),
        topLeft = Offset(w * 0.12f, h * 0.22f),
        size = Size(w * 0.76f, h * 0.56f),
        cornerRadius = CornerRadius(w * 0.11f, w * 0.11f)
    )
    // Silver speaker grille mesh frame
    drawRoundRect(
        color = Color(0xFFCBD5E1),
        topLeft = Offset(w * 0.20f, h * 0.31f),
        size = Size(w * 0.42f, h * 0.38f),
        cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
    )
    // Fine mesh dots
    for (r in 0..2) {
        for (c in 0..3) {
            drawCircle(
                color = Color(0xFF1E293B),
                radius = w * 0.022f,
                center = Offset(w * (0.265f + c * 0.095f), h * (0.39f + r * 0.11f))
            )
        }
    }
    // Dual gold spring contacts
    drawCircle(Color(0xFFFBBF24), radius = w * 0.055f, center = Offset(w * 0.74f, h * 0.40f))
    drawCircle(Color(0xFFFBBF24), radius = w * 0.055f, center = Offset(w * 0.74f, h * 0.60f))
}

private fun DrawScope.drawEarSpeakerArt() {
    val w = size.width
    val h = size.height
    // Compact metallic receiver body
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Color(0xFF94A3B8), Color(0xFF334155))),
        topLeft = Offset(w * 0.14f, h * 0.30f),
        size = Size(w * 0.72f, h * 0.40f),
        cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
    )
    // Fine center mesh slot
    drawRoundRect(
        color = Color(0xFF0F172A),
        topLeft = Offset(w * 0.23f, h * 0.41f),
        size = Size(w * 0.54f, h * 0.18f),
        cornerRadius = CornerRadius(w * 0.09f, w * 0.09f)
    )
    for (i in 0..6) {
        val x = w * (0.28f + i * 0.073f)
        drawLine(Color(0xFF64748B), Offset(x, h * 0.44f), Offset(x, h * 0.56f), strokeWidth = w * 0.02f)
    }
    // Side solder pads
    drawCircle(Color(0xFFF59E0B), radius = w * 0.04f, center = Offset(w * 0.19f, h * 0.35f))
    drawCircle(Color(0xFFF59E0B), radius = w * 0.04f, center = Offset(w * 0.81f, h * 0.35f))
}

private fun DrawScope.drawBackPanelArt() {
    val w = size.width
    val h = size.height
    // Glossy smartphone rear glass shell
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF0EA5E9), Color(0xFF2563EB), Color(0xFF1E3A8A)),
            start = Offset(w * 0.20f, h * 0.06f),
            end = Offset(w * 0.80f, h * 0.94f)
        ),
        topLeft = Offset(w * 0.22f, h * 0.06f),
        size = Size(w * 0.56f, h * 0.88f),
        cornerRadius = CornerRadius(w * 0.11f, w * 0.11f)
    )
    // Glossy diagonal light reflection
    val gloss = Path().apply {
        moveTo(w * 0.22f, h * 0.62f)
        lineTo(w * 0.78f, h * 0.26f)
        lineTo(w * 0.78f, h * 0.44f)
        lineTo(w * 0.22f, h * 0.80f)
        close()
    }
    drawPath(gloss, Color.White.copy(alpha = 0.20f))
    // Camera island cutout with dual rings
    drawRoundRect(
        color = Color(0xFF0F172A),
        topLeft = Offset(w * 0.28f, h * 0.13f),
        size = Size(w * 0.23f, h * 0.34f),
        cornerRadius = CornerRadius(w * 0.065f, w * 0.065f)
    )
    drawCircle(Color(0xFF94A3B8), radius = w * 0.072f, center = Offset(w * 0.395f, h * 0.225f), style = Stroke(w * 0.025f))
    drawCircle(Color(0xFF94A3B8), radius = w * 0.072f, center = Offset(w * 0.395f, h * 0.38f), style = Stroke(w * 0.025f))
}

private fun DrawScope.drawCamGlassArt() {
    val w = size.width
    val h = size.height
    rotate(degrees = -10f, pivot = Offset(w * 0.5f, h * 0.5f)) {
        // Dark glossy camera strip
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFF334155), Color(0xFF090D16))),
            topLeft = Offset(w * 0.18f, h * 0.16f),
            size = Size(w * 0.64f, h * 0.68f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
        )
        // Metallic triple lens rings
        val centers = listOf(
            Offset(w * 0.36f, h * 0.34f) to w * 0.115f,
            Offset(w * 0.36f, h * 0.65f) to w * 0.115f,
            Offset(w * 0.64f, h * 0.50f) to w * 0.088f
        )
        centers.forEach { (c, r) ->
            drawCircle(Color(0xFFCBD5E1), radius = r, center = c, style = Stroke(w * 0.03f))
            drawCircle(Color(0xFF1E293B), radius = r * 0.82f, center = c)
            drawCircle(Color(0xFF38BDF8).copy(alpha = 0.55f), radius = r * 0.35f, center = Offset(c.x - r * 0.18f, c.y - r * 0.18f))
        }
        // Flash ring
        drawCircle(Color(0xFFFEF08A), radius = w * 0.042f, center = Offset(w * 0.64f, h * 0.30f))
    }
}

private fun DrawScope.drawPowerFlexArt() {
    val w = size.width
    val h = size.height
    // Amber/orange curved FPC ribbon cable
    val ribbon = Path().apply {
        moveTo(w * 0.24f, h * 0.12f)
        lineTo(w * 0.42f, h * 0.12f)
        lineTo(w * 0.42f, h * 0.58f)
        lineTo(w * 0.72f, h * 0.58f)
        lineTo(w * 0.72f, h * 0.88f)
        lineTo(w * 0.56f, h * 0.88f)
        lineTo(w * 0.56f, h * 0.72f)
        lineTo(w * 0.24f, h * 0.72f)
        close()
    }
    drawPath(ribbon, Brush.linearGradient(listOf(Color(0xFFF59E0B), Color(0xFFD97706))))
    // Tactile dome switches (Power + Vol+ / Vol-)
    val domes = listOf(h * 0.24f, h * 0.41f, h * 0.58f)
    domes.forEach { dy ->
        drawRoundRect(
            color = Color(0xFFCBD5E1),
            topLeft = Offset(w * 0.20f, dy - h * 0.045f),
            size = Size(w * 0.16f, h * 0.09f),
            cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
        )
        drawCircle(Color(0xFFFDE68A), radius = w * 0.025f, center = Offset(w * 0.28f, dy))
    }
    // Gold contact fingers at connector tail
    for (i in 0..2) {
        val x = w * (0.59f + i * 0.048f)
        drawLine(Color(0xFFFEF08A), Offset(x, h * 0.76f), Offset(x, h * 0.86f), strokeWidth = w * 0.022f)
    }
}

private fun DrawScope.drawBackCoverArt() {
    val w = size.width
    val h = size.height
    // Side tactile power & volume button bumps
    drawRoundRect(
        color = Color(0xFF1E3A8A),
        topLeft = Offset(w * 0.76f, h * 0.27f),
        size = Size(w * 0.075f, h * 0.14f),
        cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
    )
    drawRoundRect(
        color = Color(0xFF1E3A8A),
        topLeft = Offset(w * 0.76f, h * 0.45f),
        size = Size(w * 0.075f, h * 0.09f),
        cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
    )
    // Molded dark/cobalt TPU protective outer bumper shell
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF1E293B), Color(0xFF0F172A), Color(0xFF1E3A8A)),
            start = Offset(w * 0.18f, h * 0.06f),
            end = Offset(w * 0.78f, h * 0.94f)
        ),
        topLeft = Offset(w * 0.20f, h * 0.06f),
        size = Size(w * 0.59f, h * 0.88f),
        cornerRadius = CornerRadius(w * 0.13f, w * 0.13f)
    )
    // Inner matte rim highlight
    drawRoundRect(
        color = Color(0xFF60A5FA).copy(alpha = 0.55f),
        topLeft = Offset(w * 0.22f, h * 0.08f),
        size = Size(w * 0.55f, h * 0.84f),
        cornerRadius = CornerRadius(w * 0.115f, w * 0.115f),
        style = Stroke(width = w * 0.025f)
    )
    // Subtle matte micro-grip texture dots in lower body
    for (r in 0..3) {
        for (c in 0..3) {
            drawCircle(
                color = Color(0xFF94A3B8).copy(alpha = 0.18f),
                radius = w * 0.015f,
                center = Offset(w * (0.34f + c * 0.10f), h * (0.56f + r * 0.08f))
            )
        }
    }
    // Raised rectangular camera-island cutout with corner chamfer
    drawRoundRect(
        brush = Brush.linearGradient(listOf(Color(0xFF3B82F6), Color(0xFF1D4ED8))),
        topLeft = Offset(w * 0.27f, h * 0.13f),
        size = Size(w * 0.26f, h * 0.34f),
        cornerRadius = CornerRadius(w * 0.07f, w * 0.07f)
    )
    drawRoundRect(
        color = Color(0xFFE2E8F0),
        topLeft = Offset(w * 0.30f, h * 0.16f),
        size = Size(w * 0.20f, h * 0.28f),
        cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
    )
    // Inner camera lens hint silhouettes inside cutout
    drawCircle(Color(0xFF334155), radius = w * 0.048f, center = Offset(w * 0.40f, h * 0.24f), style = Stroke(w * 0.02f))
    drawCircle(Color(0xFF334155), radius = w * 0.048f, center = Offset(w * 0.40f, h * 0.365f), style = Stroke(w * 0.02f))
}

private fun DrawScope.drawFlipCoverArt() {
    val w = size.width
    val h = size.height
    // Rear shell slightly visible behind open folio flap
    drawRoundRect(
        color = Color(0xFF1E293B),
        topLeft = Offset(w * 0.42f, h * 0.10f),
        size = Size(w * 0.44f, h * 0.80f),
        cornerRadius = CornerRadius(w * 0.09f, w * 0.09f)
    )
    // Rear camera cutout peeking on right back panel
    drawRoundRect(
        color = Color(0xFFE2E8F0),
        topLeft = Offset(w * 0.62f, h * 0.17f),
        size = Size(w * 0.15f, h * 0.24f),
        cornerRadius = CornerRadius(w * 0.045f, w * 0.045f)
    )
    drawCircle(Color(0xFF475569), radius = w * 0.032f, center = Offset(w * 0.695f, h * 0.24f), style = Stroke(w * 0.018f))
    drawCircle(Color(0xFF475569), radius = w * 0.032f, center = Offset(w * 0.695f, h * 0.34f), style = Stroke(w * 0.018f))
    // Faint inner card-slot lines on inner folio lining
    drawRoundRect(
        color = Color(0xFF334155),
        topLeft = Offset(w * 0.46f, h * 0.50f),
        size = Size(w * 0.34f, h * 0.32f),
        cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
    )
    drawLine(Color(0xFF94A3B8).copy(alpha = 0.55f), Offset(w * 0.48f, h * 0.60f), Offset(w * 0.78f, h * 0.60f), strokeWidth = w * 0.02f)
    drawLine(Color(0xFF94A3B8).copy(alpha = 0.55f), Offset(w * 0.48f, h * 0.71f), Offset(w * 0.78f, h * 0.71f), strokeWidth = w * 0.02f)

    // Front stitched leather-look folio flap (slightly angled book cover)
    val flap = Path().apply {
        moveTo(w * 0.14f, h * 0.10f)
        lineTo(w * 0.52f, h * 0.16f)
        lineTo(w * 0.52f, h * 0.90f)
        lineTo(w * 0.14f, h * 0.84f)
        close()
    }
    drawPath(
        path = flap,
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF2563EB), Color(0xFF1E3A8A), Color(0xFF0F172A)),
            start = Offset(w * 0.14f, h * 0.10f),
            end = Offset(w * 0.52f, h * 0.90f)
        )
    )
    // Stitched leather border line
    drawLine(Color(0xFF93C5FD).copy(alpha = 0.65f), Offset(w * 0.18f, h * 0.15f), Offset(w * 0.48f, h * 0.20f), strokeWidth = w * 0.016f, cap = StrokeCap.Round)
    drawLine(Color(0xFF93C5FD).copy(alpha = 0.65f), Offset(w * 0.48f, h * 0.20f), Offset(w * 0.48f, h * 0.84f), strokeWidth = w * 0.016f, cap = StrokeCap.Round)
    drawLine(Color(0xFF93C5FD).copy(alpha = 0.65f), Offset(w * 0.18f, h * 0.79f), Offset(w * 0.48f, h * 0.84f), strokeWidth = w * 0.016f, cap = StrokeCap.Round)
    // Subtle magnetic clasp tab
    drawRoundRect(
        brush = Brush.horizontalGradient(listOf(Color(0xFF3B82F6), Color(0xFF1D4ED8))),
        topLeft = Offset(w * 0.45f, h * 0.44f),
        size = Size(w * 0.19f, h * 0.14f),
        cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
    )
    drawCircle(Color(0xFFDBEAFE), radius = w * 0.022f, center = Offset(w * 0.59f, h * 0.51f))
}
