package com.glassfinderpro.aakif

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Pro in-canvas darkroom processing overlay:
 * - Mounted ONLY while `isProcessing == true` so zero GPU cycles are wasted when idle.
 * - Sweeps a smooth luminous scanline beam across the visible photo (`1400ms` `LinearEasing`).
 * - Shows a compact frosted capsule pill at the bottom with animated progress ring,
 *   stage status cycling via `AnimatedContent`, live tabular elapsed timer, and a working `Cancel` chip.
 */
@Composable
fun StudioLoadingOverlay(
    statusMessage: String,
    accentColor: Color,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "studio_scanline")
    val beamProgress by infinite.animateFloat(
        initialValue = -0.15f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "scanline_beam"
    )

    var elapsedMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        val start = System.currentTimeMillis()
        while (true) {
            elapsedMs = System.currentTimeMillis() - start
            delay(100L)
        }
    }
    val elapsedText = remember(elapsedMs) {
        String.format(Locale.US, "%.1fs", elapsedMs / 1000f)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.42f))
            .testTag("studio_loading_overlay")
    ) {
        // Luminous scanline beam sweeping vertically across canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            val beamY = beamProgress * size.height
            val beamHalfH = size.height * 0.14f
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        accentColor.copy(alpha = 0.22f),
                        accentColor.copy(alpha = 0.48f),
                        accentColor.copy(alpha = 0.18f),
                        Color.Transparent
                    ),
                    startY = beamY - beamHalfH,
                    endY = beamY + beamHalfH
                )
            )
            // Crisp glowing scanline core
            drawLine(
                color = accentColor.copy(alpha = 0.92f),
                start = Offset(0f, beamY),
                end = Offset(size.width, beamY),
                strokeWidth = 2.5f
            )
        }

        // Frosted bottom-center status capsule with Cancel button
        Surface(
            shape = CircleShape,
            color = Color(0xE614161D),
            border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.16f)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 18.dp)
        ) {
            Row(
                modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = accentColor,
                    modifier = Modifier.size(20.dp)
                )

                AnimatedContent(
                    targetState = statusMessage.ifBlank { "Processing..." },
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                    label = "loading_stage_text",
                    modifier = Modifier.weight(1f, fill = false)
                ) { text ->
                    Text(
                        text = text,
                        style = studioText(12.5f, FontWeight.Medium, Color.White),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = elapsedText,
                    style = studioText(11f, FontWeight.SemiBold, Color.White.copy(alpha = 0.65f), tabular = true)
                )

                Spacer(Modifier.width(2.dp))

                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onCancel)
                        .testTag("studio_loading_cancel")
                ) {
                    Text(
                        text = "Cancel",
                        style = studioText(11.5f, FontWeight.SemiBold, Color.White),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}
