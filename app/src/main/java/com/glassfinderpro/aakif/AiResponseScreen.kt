package com.glassfinderpro.aakif

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassfinderpro.aakif.ui.NeoActionButton
import com.glassfinderpro.aakif.ui.NeoCard
import com.glassfinderpro.aakif.ui.NeoChip
import com.glassfinderpro.aakif.ui.NeoDivider
import com.glassfinderpro.aakif.ui.NeoIconButton
import com.glassfinderpro.aakif.ui.NeoLeadingIconSquare
import com.glassfinderpro.aakif.ui.NeoSecondaryButton
import com.glassfinderpro.aakif.ui.NeoSkeletonShimmerCard
import com.glassfinderpro.aakif.ui.NeoStickerLabel
import com.glassfinderpro.aakif.ui.rememberNeoShimmerProgress
import com.glassfinderpro.aakif.ui.theme.AccentEmerald
import com.glassfinderpro.aakif.ui.theme.NeoDimens
import com.glassfinderpro.aakif.ui.theme.NeoTextStyles
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import com.glassfinderpro.aakif.ui.theme.performConfiguredHaptic
import java.util.Locale

private val AI_QUICK_SUGGESTIONS = listOf(
    "Vivo T2 Pro",
    "Redmi Note 13 Pro",
    "Samsung Galaxy A55",
    "OnePlus 12R",
    "iPhone 15",
    "Moto Edge 50 Pro"
)

/**
 * Dedicated AI Response tab showing structured tempered glass compatibility matches
 * alongside the exact responding AI name, copy/share tools, and 1-tap cross-catalog verification.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiResponseScreen(
    activeQuery: String,
    viewModel: AiResponseViewModel,
    onSearchQuery: (String) -> Unit,
    onCheckInMeibo: (String) -> Unit,
    onCheckInNEMinute: (String) -> Unit,
    showSnackbar: (String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val modelPref by viewModel.modelPreference.collectAsStateWithLifecycle()
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val cardRadius = uiConfig.cornerRadiusDp.coerceIn(10, 22).dp

    fun shareModelList(query: String, aiName: String, models: List<String>) {
        val text = buildString {
            appendLine("Tempered Glass Match for $query")
            appendLine("AI: $aiName (Glass Finder)")
            appendLine()
            models.forEach { appendLine("• $it") }
        }.trim()
        try {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(Intent.createChooser(sendIntent, "Share compatible models"))
        } catch (_: Throwable) {
            clipboardManager.setText(AnnotatedString(text))
            showSnackbar("Copied match list to clipboard")
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("ai_response_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp),
            contentPadding = PaddingValues(
                start = NeoDimens.ScreenPadding,
                end = NeoDimens.ScreenPadding,
                top = 4.dp,
                bottom = 104.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (val state = uiState) {
                is AiResponseUiState.Idle -> {
                    item(key = "ai_idle_hero", contentType = "ai_idle_card") {
                        NeoCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = cardRadius,
                            backgroundColor = colors.card,
                            contentPadding = PaddingValues(18.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                NeoLeadingIconSquare(
                                    icon = Icons.Default.AutoAwesome,
                                    tintColor = colors.accentContainer,
                                    iconColor = colors.onAccentContainer,
                                    size = 44.dp,
                                    iconSize = 22.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "AI Glass Compatibility",
                                        style = NeoTextStyles.CardTitle.copy(fontSize = 17.sp),
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "Active engine: ${modelPref.primaryDisplayName}",
                                        style = NeoTextStyles.MonoSmall.copy(fontSize = 11.5.sp),
                                        color = colors.accent
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Search any smartphone model above to get a strict, confirmed bullet list of exact tempered glass matches — labeled with the exact responding AI.",
                                style = NeoTextStyles.Body.copy(fontSize = 13.5.sp),
                                color = colors.textSecondary
                            )

                            if (activeQuery.isNotBlank()) {
                                Spacer(modifier = Modifier.height(14.dp))
                                NeoActionButton(
                                    text = "Ask AI for \"${activeQuery.trim()}\"",
                                    leadingIcon = Icons.Default.AutoAwesome,
                                    onClick = {
                                        performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                        viewModel.searchWithQuery(activeQuery.trim())
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ai_query_current_button")
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))
                            NeoDivider()
                            Spacer(modifier = Modifier.height(12.dp))

                            Text(
                                text = "QUICK EXAMPLES",
                                style = NeoTextStyles.MonoSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.6.sp
                                ),
                                color = colors.textSecondary
                            )
                            Spacer(modifier = Modifier.height(8.dp))

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AI_QUICK_SUGGESTIONS.forEach { sample ->
                                    NeoChip(
                                        label = sample,
                                        selected = false,
                                        leadingIcon = Icons.Default.Search,
                                        onClick = {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                                            onSearchQuery(sample)
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                is AiResponseUiState.Loading -> {
                    item(key = "ai_loading_banner", contentType = "ai_loading_banner") {
                        NeoCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_loading_card"),
                            cornerRadius = cardRadius,
                            backgroundColor = colors.card,
                            contentPadding = PaddingValues(16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.5.dp,
                                    color = colors.accent
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (state.isFailover) {
                                            "Switching to ${state.targetAiName}..."
                                        } else {
                                            "Querying ${state.targetAiName}..."
                                        },
                                        style = NeoTextStyles.CardTitle.copy(fontSize = 15.sp),
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "Checking confirmed tempered glass matches for \"${state.query}\"",
                                        style = NeoTextStyles.Body.copy(fontSize = 12.5.sp),
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                    item(key = "ai_loading_shimmer", contentType = "ai_shimmer") {
                        val shimmerProgress = rememberNeoShimmerProgress()
                        NeoSkeletonShimmerCard(shimmerProgress = shimmerProgress)
                    }
                }

                is AiResponseUiState.Streaming -> {
                    item(key = "ai_streaming_header", contentType = "ai_header") {
                        AiResponderHeaderCard(
                            query = state.query,
                            respondingAiName = state.respondingAiName,
                            respondingModelId = state.respondingModelId,
                            latencyMs = null,
                            wasFailover = state.wasFailover,
                            fromCache = false,
                            isStreaming = true,
                            onRefresh = null
                        )
                    }

                    if (state.partialModels.isNotEmpty()) {
                        itemsIndexed(
                            items = state.partialModels,
                            key = { idx, model -> "stream_${idx}_$model" },
                            contentType = { _, _ -> "ai_model_row" }
                        ) { index, modelName ->
                            AiMatchedModelRow(
                                index = index + 1,
                                modelName = modelName,
                                onCopy = {
                                    clipboardManager.setText(AnnotatedString(modelName))
                                    showSnackbar("Copied: $modelName")
                                },
                                onSearchCatalog = {
                                    onCheckInMeibo(modelName)
                                }
                            )
                        }
                    } else {
                        item(key = "ai_streaming_raw", contentType = "ai_raw_preview") {
                            NeoCard(
                                modifier = Modifier.fillMaxWidth(),
                                cornerRadius = cardRadius,
                                backgroundColor = colors.secondaryCard,
                                contentPadding = PaddingValues(14.dp)
                            ) {
                                Text(
                                    text = state.rawText,
                                    style = NeoTextStyles.Body.copy(fontSize = 14.sp),
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }
                }

                is AiResponseUiState.Success -> {
                    val resp = state.response

                    item(key = "ai_success_header", contentType = "ai_header") {
                        AiResponderHeaderCard(
                            query = resp.query,
                            respondingAiName = resp.respondingAiName,
                            respondingModelId = resp.respondingModelId,
                            latencyMs = resp.latencyMs,
                            wasFailover = resp.wasFailover,
                            fromCache = resp.fromCache,
                            isStreaming = false,
                            onRefresh = {
                                performConfiguredHaptic(view, uiConfig.hapticStrength)
                                viewModel.refresh()
                            }
                        )
                    }

                    if (resp.matchedModels.isNotEmpty()) {
                        item(key = "ai_models_summary", contentType = "ai_summary_bar") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "CONFIRMED MATCHES (${resp.matchedModels.size})",
                                    style = NeoTextStyles.MonoSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp
                                    ),
                                    color = colors.textSecondary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    NeoChip(
                                        label = "Copy All",
                                        selected = false,
                                        leadingIcon = Icons.Default.ContentCopy,
                                        onClick = {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                                            val formatted = resp.matchedModels.joinToString("\n") { "• $it" }
                                            clipboardManager.setText(AnnotatedString(formatted))
                                            showSnackbar("Copied ${resp.matchedModels.size} models")
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("ai_copy_all_button")
                                    )
                                    NeoChip(
                                        label = "Share",
                                        selected = false,
                                        leadingIcon = Icons.Default.Share,
                                        onClick = {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                                            shareModelList(resp.query, resp.respondingAiName, resp.matchedModels)
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("ai_share_all_button")
                                    )
                                }
                            }
                        }

                        itemsIndexed(
                            items = resp.matchedModels,
                            key = { idx, model -> "match_${idx}_$model" },
                            contentType = { _, _ -> "ai_model_row" }
                        ) { index, modelName ->
                            AiMatchedModelRow(
                                index = index + 1,
                                modelName = modelName,
                                onCopy = {
                                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                                    clipboardManager.setText(AnnotatedString(modelName))
                                    showSnackbar("Copied: $modelName")
                                },
                                onSearchCatalog = {
                                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                                    onCheckInMeibo(modelName)
                                }
                            )
                        }
                    } else {
                        item(key = "ai_no_confirmed_match", contentType = "ai_empty_result") {
                            NeoCard(
                                modifier = Modifier.fillMaxWidth(),
                                cornerRadius = cardRadius,
                                backgroundColor = colors.card,
                                contentPadding = PaddingValues(16.dp)
                            ) {
                                Text(
                                    text = "No Confirmed Exact Matches",
                                    style = NeoTextStyles.CardTitle.copy(fontSize = 15.5.sp),
                                    color = colors.textPrimary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "${resp.respondingAiName} did not report any confirmed exact tempered glass twins for \"${resp.query}\". Try checking the live Meibo or NE-Minute catalogs below.",
                                    style = NeoTextStyles.Body.copy(fontSize = 13.sp),
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }

                    // Cross-Catalog Verification Card
                    item(key = "ai_cross_verify_footer", contentType = "ai_cross_verify") {
                        AiCrossVerifyCard(
                            query = resp.query,
                            onCheckInMeibo = { onCheckInMeibo(resp.query) },
                            onCheckInNEMinute = { onCheckInNEMinute(resp.query) }
                        )
                    }
                }

                is AiResponseUiState.Error -> {
                    item(key = "ai_error_card", contentType = "ai_error") {
                        NeoCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_error_card"),
                            cornerRadius = cardRadius,
                            backgroundColor = colors.card,
                            contentPadding = PaddingValues(18.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = colors.error,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = "AI Lookup Failed",
                                    style = NeoTextStyles.CardTitle.copy(fontSize = 16.sp),
                                    color = colors.textPrimary
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = state.message,
                                style = NeoTextStyles.Body.copy(fontSize = 13.sp),
                                color = colors.textSecondary
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            NeoActionButton(
                                text = "Retry AI Search",
                                leadingIcon = Icons.Default.Refresh,
                                onClick = {
                                    performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                    viewModel.searchWithQuery(state.query, bypassCache = true)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_retry_button")
                            )
                        }
                    }
                    item(key = "ai_error_cross_verify", contentType = "ai_cross_verify") {
                        AiCrossVerifyCard(
                            query = state.query,
                            onCheckInMeibo = { onCheckInMeibo(state.query) },
                            onCheckInNEMinute = { onCheckInNEMinute(state.query) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AiResponderHeaderCard(
    query: String,
    respondingAiName: String,
    respondingModelId: String,
    latencyMs: Long?,
    wasFailover: Boolean,
    fromCache: Boolean,
    isStreaming: Boolean,
    onRefresh: (() -> Unit)?
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val cardRadius = uiConfig.cornerRadiusDp.coerceIn(10, 22).dp

    NeoCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_responder_header_card"),
        cornerRadius = cardRadius,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            NeoStickerLabel(
                text = "AI: $respondingAiName",
                backgroundColor = colors.accentContainer,
                textColor = colors.onAccentContainer,
                icon = Icons.Default.AutoAwesome,
                modifier = Modifier.testTag("ai_responder_name_badge")
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isStreaming) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = colors.accent
                    )
                } else if (onRefresh != null) {
                    NeoIconButton(
                        icon = Icons.Default.Refresh,
                        contentDescription = "Regenerate AI response",
                        onClick = onRefresh,
                        size = 36.dp,
                        iconSize = 18.dp,
                        modifier = Modifier.testTag("ai_regenerate_button")
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = query,
            style = NeoTextStyles.ScreenTitle.copy(
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            ),
            color = colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(4.dp))

        val metaLine = remember(respondingModelId, latencyMs, wasFailover, fromCache, isStreaming) {
            buildList {
                add(respondingModelId)
                if (isStreaming) {
                    add("Streaming...")
                } else if (fromCache) {
                    add("Cached")
                } else if (latencyMs != null) {
                    add(String.format(Locale.US, "%.1fs", latencyMs / 1000.0))
                }
                if (wasFailover) {
                    add("Auto-Failover")
                }
            }.joinToString(" • ")
        }

        Text(
            text = metaLine,
            style = NeoTextStyles.MonoSmall.copy(fontSize = 11.sp),
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AiMatchedModelRow(
    index: Int,
    modelName: String,
    onCopy: () -> Unit,
    onSearchCatalog: () -> Unit
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val radius = uiConfig.cornerRadiusDp.coerceIn(10, 18).dp

    Surface(
        onClick = onSearchCatalog,
        shape = RoundedCornerShape(radius),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_matched_model_row_$index")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = AccentEmerald.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, AccentEmerald.copy(alpha = 0.35f)),
                modifier = Modifier.size(30.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = AccentEmerald,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = modelName,
                    style = NeoTextStyles.CardTitle.copy(
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Tap to check in Meibo catalog",
                    style = NeoTextStyles.MonoSmall.copy(fontSize = 10.5.sp),
                    color = colors.textSecondary
                )
            }

            NeoIconButton(
                icon = Icons.Default.ContentCopy,
                contentDescription = "Copy $modelName",
                onClick = onCopy,
                size = 36.dp,
                iconSize = 16.dp
            )
        }
    }
}

@Composable
private fun AiCrossVerifyCard(
    query: String,
    onCheckInMeibo: () -> Unit,
    onCheckInNEMinute: () -> Unit
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val radius = uiConfig.cornerRadiusDp.coerceIn(10, 20).dp

    NeoCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = radius,
        backgroundColor = colors.secondaryCard,
        contentPadding = PaddingValues(14.dp)
    ) {
        Text(
            text = "CROSS-VERIFY \"$query\"",
            style = NeoTextStyles.MonoSmall.copy(
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            ),
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NeoSecondaryButton(
                text = "Check in Meibo",
                leadingIcon = Icons.Default.Layers,
                onClick = onCheckInMeibo,
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_verify_meibo_button")
            )
            NeoSecondaryButton(
                text = "Check in NE-Minute",
                leadingIcon = Icons.Default.Speed,
                onClick = onCheckInNEMinute,
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_verify_neminute_button")
            )
        }
    }
}
