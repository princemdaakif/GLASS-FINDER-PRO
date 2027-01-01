package com.glassfinderpro.aakif

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassfinderpro.aakif.ui.NeoCard
import com.glassfinderpro.aakif.ui.theme.NeoTextStyles
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import com.glassfinderpro.aakif.ui.theme.SpaceGroteskFontFamily

/**
 * Sleek inline card shown under the local catalog result whenever no shared glass models exist
 * (including `"No other shared models"`). Streams compatible tempered glass models live across
 * the 6-prompt Google AI Mode sweep with animated progress, per-step pills, and quick actions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GlassAiFallbackCard(
    state: GlassAiFallbackState,
    query: String,
    cardRadius: Dp,
    animationsDisabled: Boolean,
    onModelClick: (String) -> Unit,
    onStop: () -> Unit,
    onRetry: () -> Unit,
    onOpenVerify: () -> Unit,
    onCopy: () -> Unit,
    onWhatsApp: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val displayTarget = state.query.ifBlank { query }
    val rawProgress = when {
        state.hasCompleted && !state.isRunning -> 1f
        state.isRunning -> state.progress.coerceIn(0.05f, 0.98f)
        else -> state.progress.coerceIn(0f, 1f)
    }
    val smoothProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = if (animationsDisabled) tween(0) else tween(durationMillis = 320),
        label = "glass_ai_fallback_progress"
    )

    val subtitle = when {
        state.isPausedBlocked -> if (state.blockReason == "consent") {
            "Accept Google consent to continue"
        } else {
            "Verification needed — tap Verify to resume"
        }
        state.isOfflineBlocked -> "You're offline — connect to run Google Glass Check"
        state.isRunning -> state.statusText.ifBlank {
            "Step ${(state.completedSteps + 1).coerceAtMost(state.totalSteps)} of ${state.totalSteps}"
        }
        state.fromSessionCache -> "Session cache • ${state.models.size} model${if (state.models.size == 1) "" else "s"}"
        state.hasCompleted && state.models.isNotEmpty() ->
            "Done • ${state.completedSteps}/${state.totalSteps} prompts • ${state.models.size} match${if (state.models.size == 1) "" else "es"}"
        state.hasCompleted -> "Done • ${state.completedSteps}/${state.totalSteps} prompts • No extra matches"
        !state.errorMessage.isNullOrBlank() -> state.errorMessage
        else -> "Ready to search Google for \"$displayTarget\""
    }

    val cardModifier = if (animationsDisabled) {
        modifier.fillMaxWidth()
    } else {
        modifier
            .fillMaxWidth()
            .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
    }

    NeoCard(
        modifier = cardModifier.testTag("glass_ai_fallback_card"),
        cornerRadius = cardRadius,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            // Header row: icon + title/subtitle + Stop/Retry button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (state.isPausedBlocked) {
                        colors.accent.copy(alpha = 0.16f)
                    } else {
                        colors.secondaryCard
                    },
                    border = BorderStroke(0.8.dp, colors.accent.copy(alpha = 0.35f)),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (state.isRunning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.2.dp,
                                color = colors.accent
                            )
                        } else {
                            Icon(
                                imageVector = when {
                                    state.isPausedBlocked -> Icons.Default.Warning
                                    state.hasCompleted && state.models.isNotEmpty() -> Icons.Default.CheckCircle
                                    else -> Icons.Default.Language
                                },
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Google Glass Check",
                            style = NeoTextStyles.CardTitle.copy(
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (state.isRunning) {
                            Surface(
                                shape = CircleShape,
                                color = colors.accent.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "${(smoothProgress * 100f).toInt()}%",
                                    style = NeoTextStyles.MonoSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = colors.accent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = subtitle,
                        style = NeoTextStyles.Body.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("glass_ai_fallback_status")
                    )
                }

                if (state.isRunning) {
                    Surface(
                        onClick = onStop,
                        shape = RoundedCornerShape(10.dp),
                        color = colors.secondaryCard,
                        border = BorderStroke(0.8.dp, colors.border),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("glass_ai_fallback_stop_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Stop,
                                contentDescription = "Stop Google Glass Check",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Stop",
                                style = NeoTextStyles.MonoSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.textPrimary
                            )
                        }
                    }
                } else {
                    Surface(
                        onClick = onRetry,
                        shape = RoundedCornerShape(10.dp),
                        color = colors.secondaryCard,
                        border = BorderStroke(0.8.dp, colors.border),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("glass_ai_fallback_retry_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Run Google Glass Check again",
                                tint = colors.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (state.hasCompleted || state.fromSessionCache) "Retry" else "Check",
                                style = NeoTextStyles.MonoSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.accent
                            )
                        }
                    }
                }
            }

            // Smooth animated progress bar while running or paused
            if (state.isRunning || state.isPausedBlocked) {
                LinearProgressIndicator(
                    progress = { smoothProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .testTag("glass_ai_fallback_progress"),
                    color = colors.accent,
                    trackColor = colors.secondaryCard,
                    strokeCap = StrokeCap.Round
                )
            }

            // Compact 6-step sweep progress pills
            if (state.roundSpecs.isNotEmpty() && (state.isRunning || state.isPausedBlocked || state.completedSteps > 0)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .testTag("glass_ai_fallback_steps_row"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    state.roundSpecs.forEachIndexed { idx, spec ->
                        val status = state.stepStatuses.getOrElse(idx) { SweepRoundStatus.PENDING }
                        val gained = state.stepGains[idx] ?: 0
                        val pillBg by animateColorAsState(
                            targetValue = when (status) {
                                SweepRoundStatus.RUNNING -> colors.accent.copy(alpha = 0.16f)
                                SweepRoundStatus.DONE_WITH_MODELS -> colors.accent.copy(alpha = 0.12f)
                                SweepRoundStatus.PAUSED_BLOCKED -> colors.accent.copy(alpha = 0.2f)
                                else -> colors.secondaryCard
                            },
                            animationSpec = if (animationsDisabled) tween(0) else tween(200),
                            label = "step_pill_bg_$idx"
                        )
                        val pillTextColor = when (status) {
                            SweepRoundStatus.RUNNING,
                            SweepRoundStatus.DONE_WITH_MODELS,
                            SweepRoundStatus.PAUSED_BLOCKED -> colors.accent
                            SweepRoundStatus.DONE_EMPTY -> colors.textSecondary
                            SweepRoundStatus.PENDING -> colors.textSecondary.copy(alpha = 0.72f)
                        }
                        Surface(
                            shape = CircleShape,
                            color = pillBg,
                            border = BorderStroke(
                                width = if (status == SweepRoundStatus.RUNNING) 1.dp else 0.7.dp,
                                color = if (status == SweepRoundStatus.RUNNING || status == SweepRoundStatus.DONE_WITH_MODELS) {
                                    colors.accent.copy(alpha = 0.48f)
                                } else {
                                    colors.border
                                }
                            ),
                            modifier = Modifier.testTag("glass_ai_step_pill_$idx")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (status == SweepRoundStatus.RUNNING) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(10.dp),
                                        strokeWidth = 1.6.dp,
                                        color = colors.accent
                                    )
                                }
                                Text(
                                    text = GlassAiFallbackEngine.formatCompactStepLabel(spec, idx, status, gained),
                                    style = NeoTextStyles.MonoSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = if (status == SweepRoundStatus.RUNNING || status == SweepRoundStatus.DONE_WITH_MODELS) {
                                            FontWeight.Bold
                                        } else {
                                            FontWeight.Medium
                                        }
                                    ),
                                    color = pillTextColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // CAPTCHA / consent resume banner
            AnimatedVisibility(
                visible = state.isPausedBlocked,
                enter = fadeIn(tween(160)) + expandVertically(tween(180)),
                exit = fadeOut(tween(120)) + shrinkVertically(tween(140))
            ) {
                Button(
                    onClick = onOpenVerify,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("glass_ai_fallback_verify_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = colors.onAccent,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (state.blockReason == "consent") "Accept consent & continue" else "Verify with Google",
                        style = NeoTextStyles.Body.copy(
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.onAccent
                    )
                }
            }

            // Live compatible tempered glass model chips
            if (state.models.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("glass_ai_fallback_models_list"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.models.forEachIndexed { idx, model ->
                        val verifiedMulti = model.hitCount >= 2
                        Surface(
                            onClick = { onModelClick(model.name) },
                            shape = RoundedCornerShape(10.dp),
                            color = colors.secondaryCard,
                            border = BorderStroke(
                                width = if (verifiedMulti) 1.dp else 0.9.dp,
                                color = if (verifiedMulti) colors.accent.copy(alpha = 0.5f) else colors.border
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("glass_ai_model_chip_$idx")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = model.name,
                                    style = NeoTextStyles.Body.copy(
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = colors.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (verifiedMulti) {
                                    Surface(
                                        shape = CircleShape,
                                        color = colors.accent.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = "${model.hitCount}×",
                                            style = NeoTextStyles.MonoSmall.copy(
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = colors.accent,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Quick Copy / WhatsApp / Share row for Google fallback matches
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onCopy,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("glass_ai_copy_button")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Copy", fontSize = 12.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onWhatsApp,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1.15f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("glass_ai_whatsapp_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("WhatsApp", fontSize = 12.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onShare,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("glass_ai_share_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Share", fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}
