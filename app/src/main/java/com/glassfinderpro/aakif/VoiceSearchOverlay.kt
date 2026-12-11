package com.glassfinderpro.aakif

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassfinderpro.aakif.ui.NeoDivider
import com.glassfinderpro.aakif.ui.NeoIconButton
import com.glassfinderpro.aakif.ui.NeoPrimaryButton
import com.glassfinderpro.aakif.ui.NeoSecondaryButton
import com.glassfinderpro.aakif.ui.theme.NeoTextStyles
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import com.glassfinderpro.aakif.ui.theme.SpaceGroteskFontFamily
import com.glassfinderpro.aakif.ui.theme.performConfiguredHaptic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Rambler-style Professional Material 3 Voice Capture Overlay.
 *
 * Keeps raw speech transcription out of the search bar while speaking,
 * visualizes live microphone RMS levels via GPU-accelerated drawBehind/graphicsLayer
 * rings & equalizer bars, and previews the cleaned extracted phone model in real time.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RamblerVoiceOverlay(
    voiceState: VoiceSearchState,
    onDoneAndSearch: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit
) {
    if (!voiceState.isOverlayVisible) return

    val context = LocalContext.current
    val view = LocalView.current
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // Lazily warm up offline model_codes.json dictionary on IO for richer N-best scoring
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            ModelCodeMapper.ensureLoaded(context)
        }
    }

    val isListening = voiceState.isListening
    val rawTranscript = voiceState.rawTranscript
    val extractedPreview = voiceState.extractedPreview
    val errorMessage = voiceState.errorMessage
    val canSubmit = extractedPreview.isNotBlank()

    // Smooth GPU-friendly audio reactivity
    val smoothedRms by animateFloatAsState(
        targetValue = if (isListening) voiceState.rmsLevel.coerceIn(0f, 1f) else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "VoiceRmsSmooth"
    )

    val ambientPulse = if (!uiConfig.animationsDisabled && isListening) {
        val transition = rememberInfiniteTransition(label = "RamblerAmbientPulse")
        val anim by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "PulseValue"
        )
        anim
    } else {
        0f
    }

    ModalBottomSheet(
        onDismissRequest = onCancel,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = colors.card,
        contentColor = colors.textPrimary,
        tonalElevation = 0.dp,
        scrimColor = Color.Black.copy(alpha = 0.58f),
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = colors.border,
                modifier = Modifier.testTag("voice_overlay_drag_handle")
            )
        },
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 18.dp)
                .testTag("rambler_voice_overlay"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Live Status Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    val statusDotColor = when {
                        isListening -> colors.accent
                        errorMessage != null -> colors.error
                        else -> colors.textSecondary
                    }
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .graphicsLayer {
                                if (isListening && !uiConfig.animationsDisabled) {
                                    val s = 0.88f + 0.32f * ambientPulse
                                    scaleX = s
                                    scaleY = s
                                }
                            }
                            .clip(CircleShape)
                            .background(statusDotColor)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = when {
                                isListening -> "Listening naturally…"
                                canSubmit -> "Ready to search"
                                errorMessage != null -> "Voice paused"
                                else -> "Voice Search"
                            },
                            style = NeoTextStyles.CardTitle.copy(fontSize = 16.5.sp),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isListening) {
                                "Speak at your pace — self-corrections work automatically"
                            } else {
                                "Glass Finder · Natural English & Hinglish"
                            },
                            style = NeoTextStyles.Subtitle.copy(fontSize = 12.sp),
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                NeoIconButton(
                    icon = Icons.Default.Close,
                    contentDescription = "Cancel voice search",
                    onClick = {
                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                        onCancel()
                    },
                    size = 40.dp,
                    iconSize = 19.dp,
                    backgroundColor = colors.secondaryCard,
                    cornerRadius = 12.dp,
                    modifier = Modifier.testTag("voice_overlay_close_button")
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            NeoDivider()
            Spacer(modifier = Modifier.height(20.dp))

            // 2. Glowing Accent Ring + Reactive Audio-Level Bars (Zero-Jank drawBehind / graphicsLayer)
            val accentColor = colors.accent
            val ringOuterAlpha = if (isListening) (0.20f + 0.24f * smoothedRms + 0.08f * ambientPulse) else 0.08f
            val ringScale = if (isListening) (1f + 0.14f * smoothedRms + 0.04f * ambientPulse) else 1f

            Box(
                modifier = Modifier
                    .size(116.dp)
                    .drawBehind {
                        val radius = (size.minDimension / 2f) * ringScale
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = ringOuterAlpha),
                                    accentColor.copy(alpha = ringOuterAlpha * 0.35f),
                                    Color.Transparent
                                ),
                                center = center,
                                radius = radius
                            ),
                            radius = radius,
                            center = center
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    onClick = {
                        performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                        if (isListening && canSubmit) {
                            onDoneAndSearch()
                        } else if (!isListening) {
                            onRetry()
                        }
                    },
                    shape = CircleShape,
                    color = if (isListening) colors.accent else colors.secondaryCard,
                    contentColor = if (isListening) colors.onAccent else colors.textPrimary,
                    border = BorderStroke(
                        width = if (isListening) 2.dp else 1.dp,
                        color = if (isListening) colors.accent.copy(alpha = 0.85f) else colors.border
                    ),
                    shadowElevation = if (isListening && !colors.isAmoled) 6.dp else 0.dp,
                    modifier = Modifier
                        .size(72.dp)
                        .graphicsLayer {
                            val micScale = 1f + (0.06f * smoothedRms)
                            scaleX = micScale
                            scaleY = micScale
                        }
                        .testTag("voice_overlay_mic_orb")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isListening) Icons.Default.Mic else Icons.Default.MicOff,
                            contentDescription = if (isListening) "Listening" else "Tap to retry",
                            tint = if (isListening) colors.onAccent else colors.textSecondary,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Reactive 7-Bar Audio Level Visualizer
            RamblerAudioLevelBars(
                rmsLevel = smoothedRms,
                ambientPulse = ambientPulse,
                isActive = isListening,
                barColor = colors.accent,
                inactiveColor = colors.border,
                modifier = Modifier
                    .width(128.dp)
                    .height(26.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 3. Highlighted Extracted Model Preview Pill
            AnimatedVisibility(
                visible = extractedPreview.isNotBlank(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.accentContainer,
                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .testTag("voice_extracted_preview_pill")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Searching: ",
                            style = NeoTextStyles.Body.copy(
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = colors.onAccentContainer.copy(alpha = 0.8f)
                        )
                        Text(
                            text = extractedPreview,
                            style = NeoTextStyles.CardTitle.copy(
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.2.sp
                            ),
                            color = colors.onAccentContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 4. Muted Raw Speech Transcript Box / Helper Hint
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.secondaryCard,
                border = BorderStroke(1.dp, colors.border.copy(alpha = 0.8f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("voice_raw_transcript_box")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (rawTranscript.isNotBlank()) {
                        Text(
                            text = "\"$rawTranscript\"",
                            style = NeoTextStyles.Body.copy(
                                fontSize = 13.5.sp,
                                fontStyle = FontStyle.Italic,
                                lineHeight = 19.sp
                            ),
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (errorMessage != null) {
                        Text(
                            text = errorMessage,
                            style = NeoTextStyles.Body.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                lineHeight = 18.sp
                            ),
                            color = colors.error,
                            textAlign = TextAlign.Center
                        )
                    } else {
                        Text(
                            text = "Try saying naturally:",
                            style = NeoTextStyles.MonoSmall.copy(fontSize = 10.5.sp),
                            color = colors.textSecondary
                        )
                        Text(
                            text = "\"Redmi Note 13 Pro ka glass\"  •  \"Vivo T2 Pro wait no X80 Pro\"",
                            style = NeoTextStyles.Subtitle.copy(
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp
                            ),
                            color = colors.textPrimary.copy(alpha = 0.82f),
                            textAlign = TextAlign.Center
                        )
                    }

                    if (rawTranscript.isNotBlank() && errorMessage != null) {
                        Text(
                            text = errorMessage,
                            style = NeoTextStyles.Subtitle.copy(fontSize = 11.5.sp),
                            color = colors.error,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // 5. Crisp Action Row: Cancel | Retry | Done & Search
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NeoSecondaryButton(
                    text = "Cancel",
                    onClick = onCancel,
                    backgroundColor = colors.secondaryCard,
                    cornerRadius = 13.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(0.85f)
                        .testTag("voice_overlay_cancel_button")
                )

                NeoSecondaryButton(
                    text = "Retry",
                    leadingIcon = Icons.Default.Refresh,
                    onClick = onRetry,
                    backgroundColor = colors.secondaryCard,
                    cornerRadius = 13.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(0.95f)
                        .testTag("voice_overlay_retry_button")
                )

                NeoPrimaryButton(
                    text = "Done & Search",
                    leadingIcon = Icons.Default.Search,
                    enabled = canSubmit,
                    onClick = onDoneAndSearch,
                    cornerRadius = 13.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1.35f)
                        .testTag("voice_overlay_done_button")
                )
            }
        }
    }
}

@Composable
private fun RamblerAudioLevelBars(
    rmsLevel: Float,
    ambientPulse: Float,
    isActive: Boolean,
    barColor: Color,
    inactiveColor: Color,
    modifier: Modifier = Modifier
) {
    // Symmetric weights for 7-bar studio audio meter
    val barMultipliers = floatArrayOf(0.42f, 0.72f, 0.94f, 1.0f, 0.94f, 0.72f, 0.42f)

    Canvas(modifier = modifier) {
        val barCount = barMultipliers.size
        val gap = 6.dp.toPx()
        val totalGap = gap * (barCount - 1)
        val barWidth = ((size.width - totalGap) / barCount).coerceAtLeast(4.dp.toPx())
        val minBarHeight = 5.dp.toPx()
        val maxBarHeight = size.height

        for (i in 0 until barCount) {
            val weight = barMultipliers[i]
            val waveOffset = if (i % 2 == 0) ambientPulse * 0.16f else (1f - ambientPulse) * 0.16f
            val level = if (isActive) {
                (0.18f + (rmsLevel * 0.82f + waveOffset) * weight).coerceIn(0.16f, 1f)
            } else {
                0.18f
            }
            val barH = minBarHeight + (maxBarHeight - minBarHeight) * level
            val x = i * (barWidth + gap)
            val y = (size.height - barH) / 2f

            drawRoundRect(
                color = if (isActive) barColor.copy(alpha = 0.55f + 0.45f * level) else inactiveColor.copy(alpha = 0.55f),
                topLeft = Offset(x, y),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
