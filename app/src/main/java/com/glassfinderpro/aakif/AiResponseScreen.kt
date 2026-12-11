package com.glassfinderpro.aakif

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
    "vivo Y600",
    "Honor 200 Lite",
    "vivo T2 Pro",
    "Redmi Note 13 Pro",
    "Samsung Galaxy A55",
    "OnePlus 12R",
    "iPhone 15"
)

private data class LightboxPhotoState(
    val imageUrl: String,
    val title: String,
    val subtitle: String
)

private fun formatResponseTimeBadge(latencyMs: Long, fromCache: Boolean): String {
    if (fromCache) return "CACHED"
    val seconds = latencyMs / 1000.0
    return if (seconds < 0.1) {
        "${latencyMs}ms"
    } else {
        String.format(Locale.US, "%.1fs", seconds)
    }
}

/**
 * Dedicated 3-Source Fusion AI Response tab displaying:
 * 1) Responding AI Engine header + source badges + refresh
 * 2) Visual Hero Device Spec Card (GSMArena photo, 4-column precision metrics, Grid/List/Share toggles)
 * 3) Group Match & Technician Verification Card (Searched -> Master + persisted Room fit votes)
 * 4) Brand-Grouped 3-Column Phone Photo Grid (with pin badge, × sibling exclude, and quick actions)
 * 5) 1-tap Gemini/ChatGPT fallback & Meibo/NE-Minute live stock verification footer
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
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val cardRadius = uiConfig.cornerRadiusDp.coerceIn(10, 22).dp

    var viewMode by rememberSaveable { mutableStateOf(DeviceResultViewMode.PHOTO_GRID) }
    var lightboxState by remember { mutableStateOf<LightboxPhotoState?>(null) }

    fun buildSharePayload(resp: AiCompatibilityResponse): String = buildString {
        appendLine("Tempered Glass Match for ${resp.normalizedQuery.uppercase(Locale.ROOT)}")
        appendLine("Responding AI: ${resp.respondingAiName}")
        resp.heroSpec?.takeIf { it.hasValidDimensions() }?.let { spec ->
            appendLine(
                String.format(
                    Locale.US,
                    "Dimensions: %.1f×%.1fmm • %.2f\" (%s)",
                    spec.heightMm,
                    spec.widthMm,
                    spec.displayInches,
                    if (spec.isCurved) "Curved" else "Flat"
                )
            )
        } ?: resp.specSummary?.let { appendLine("Display Spec: $it") }
        appendLine()
        appendLine("★ ${resp.normalizedQuery.uppercase(Locale.ROOT)}")
        resp.matchedModels.forEach { appendLine("- $it") }
        appendLine()
        append("— Glass Finder by AAKIF")
    }.trim()

    fun copyModelList(resp: AiCompatibilityResponse) {
        val bullets = resp.rawText.ifBlank {
            resp.matchedModels.joinToString("\n") { "- $it" }
        }
        clipboardManager.setText(AnnotatedString(bullets.ifBlank { resp.normalizedQuery }))
        showSnackbar("Copied ${resp.matchedModels.size.coerceAtLeast(1)} models")
    }

    fun shareSystem(resp: AiCompatibilityResponse) {
        val text = buildSharePayload(resp)
        try {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(Intent.createChooser(sendIntent, "Share compatible glass models"))
        } catch (_: Throwable) {
            clipboardManager.setText(AnnotatedString(text))
            showSnackbar("Copied list to clipboard")
        }
    }

    fun shareWhatsApp(resp: AiCompatibilityResponse) {
        shareToWhatsApp(context, buildSharePayload(resp))
    }

    fun launchExternalAi(providerName: String, baseUrl: String, query: String) {
        val prompt = viewModel.buildExternalAiPrompt(query)
        val encoded = Uri.encode(prompt)
        clipboardManager.setText(AnnotatedString(prompt))
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("$baseUrl$encoded"))
            context.startActivity(intent)
        } catch (_: Throwable) {
            showSnackbar("Prompt copied — paste into $providerName")
        }
    }

    val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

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
                bottom = navBarBottomPadding + 96.dp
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
                                        text = "3-Source Glass Fusion",
                                        style = NeoTextStyles.CardTitle.copy(fontSize = 17.sp),
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "GSMArena + MEIBO + NE-MINUTE • OFFLINE READY",
                                        style = NeoTextStyles.MonoSmall.copy(
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = AccentEmerald
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Type any phone model above for live autocomplete with product photos, exact millimeter dimensions, official rebrands, and a brand-grouped 3-column compatibility photo grid.",
                                style = NeoTextStyles.Body.copy(fontSize = 13.5.sp),
                                color = colors.textSecondary
                            )

                            if (activeQuery.isNotBlank()) {
                                Spacer(modifier = Modifier.height(14.dp))
                                NeoActionButton(
                                    text = "Analyze Specs & Glass for \"${activeQuery.trim()}\"",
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
                                text = "TRY INSTANT SPEC & PHOTO GROUPS",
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
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp)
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
                                        text = state.stageAiName,
                                        style = NeoTextStyles.CardTitle.copy(fontSize = 15.sp),
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = state.stageSubtitle,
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

                is AiResponseUiState.Success -> {
                    val resp = state.response
                    val latencyLabel = formatResponseTimeBadge(resp.latencyMs, resp.fromCache)

                    // 1. Compact Responding AI + 3-Source Status Header
                    item(key = "ai_responder_header", contentType = "ai_header") {
                        NeoCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_output_card"),
                            cornerRadius = cardRadius,
                            backgroundColor = colors.card,
                            contentPadding = PaddingValues(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = colors.accentContainer,
                                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                        .testTag("ai_responder_name_badge")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = "Responding AI",
                                            tint = colors.onAccentContainer,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = resp.respondingAiName,
                                            style = NeoTextStyles.MonoSmall.copy(
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = colors.onAccentContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                NeoIconButton(
                                    icon = Icons.Default.Refresh,
                                    contentDescription = "Refresh 3-source compatibility",
                                    onClick = {
                                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                                        viewModel.refresh()
                                    },
                                    size = 36.dp,
                                    iconSize = 17.dp,
                                    modifier = Modifier.testTag("ai_regenerate_button")
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                NeoStickerLabel(
                                    text = latencyLabel,
                                    backgroundColor = AccentEmerald.copy(alpha = 0.14f),
                                    textColor = AccentEmerald
                                )
                                resp.activeSources.forEach { source ->
                                    NeoStickerLabel(
                                        text = source.uppercase(Locale.ROOT),
                                        backgroundColor = colors.secondaryCard,
                                        textColor = colors.textSecondary
                                    )
                                }
                            }

                            if (resp.wasTypoCorrected) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Auto-corrected \"${resp.query}\" → \"${resp.normalizedQuery}\"",
                                    style = NeoTextStyles.MonoSmall.copy(fontSize = 10.5.sp),
                                    color = colors.accent
                                )
                            }
                        }
                    }

                    // 2. Top Hero Device Spec Card (Photo + 4-Column Metrics + Grid/List/Share)
                    item(key = "hero_spec_card", contentType = "hero_spec") {
                        HeroDeviceSpecCard(
                            response = resp,
                            viewMode = viewMode,
                            onViewModeChange = { viewMode = it },
                            onCopyList = { copyModelList(resp) },
                            onShareWhatsApp = { shareWhatsApp(resp) },
                            onShareSystem = { shareSystem(resp) },
                            onOpenLightbox = { url, title, subtitle ->
                                lightboxState = LightboxPhotoState(url, title, subtitle)
                            }
                        )
                    }

                    // 3. Group Match & Technician Verification Card (Yes, it fits / No, wrong group)
                    if (resp.matchedItems.isNotEmpty()) {
                        item(key = "group_verify_card", contentType = "group_verify") {
                            GroupVerificationCard(
                                response = resp,
                                onVoteFitYes = {
                                    viewModel.voteFitYes()
                                    showSnackbar("Saved: Confirmed fit ✓")
                                },
                                onVoteFitNo = {
                                    viewModel.voteFitNo()
                                    showSnackbar("Saved: Marked wrong group")
                                }
                            )
                        }
                    }

                    // 4. Brand-Grouped 3-Column Phone Photo Grid OR Compact List View
                    if (resp.matchedItems.isNotEmpty()) {
                        item(key = "matched_models_showcase", contentType = "matched_models") {
                            if (viewMode == DeviceResultViewMode.PHOTO_GRID) {
                                BrandGroupedPhotoGridCard(
                                    response = resp,
                                    onSelectModelSpecs = { model -> onSearchQuery(model) },
                                    onCheckInMeibo = { model -> onCheckInMeibo(model) },
                                    onCheckInNEMinute = { model -> onCheckInNEMinute(model) },
                                    onCopyModelName = { model ->
                                        clipboardManager.setText(AnnotatedString(model))
                                        showSnackbar("Copied \"$model\"")
                                    },
                                    onExcludeSibling = { model ->
                                        viewModel.excludeSiblingModel(model)
                                        showSnackbar("Hidden \"$model\" from group")
                                    },
                                    onRestoreExcluded = {
                                        viewModel.restoreExcludedModels()
                                        showSnackbar("Restored hidden models")
                                    }
                                )
                            } else {
                                CompactMatchedModelListCard(
                                    response = resp,
                                    onSelectModel = { model -> onSearchQuery(model) },
                                    onExcludeSibling = { model ->
                                        viewModel.excludeSiblingModel(model)
                                        showSnackbar("Hidden \"$model\" from group")
                                    }
                                )
                            }
                        }
                    }

                    // 5. 1-Tap Ask Gemini & Ask ChatGPT Second Opinion Card
                    item(key = "ai_external_prompt_card", contentType = "ai_external_prompt") {
                        AiExternalPromptCard(
                            query = resp.normalizedQuery,
                            isHighlightedFallback = resp.isFuzzyFallback,
                            onAskGemini = {
                                performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                launchExternalAi("Gemini", "https://gemini.google.com/app?q=", resp.normalizedQuery)
                            },
                            onAskChatGpt = {
                                performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                launchExternalAi("ChatGPT", "https://chatgpt.com/?q=", resp.normalizedQuery)
                            }
                        )
                    }

                    // 6. Cross-Catalog Stock Verification Footer
                    item(key = "ai_cross_verify_footer", contentType = "ai_cross_verify") {
                        AiCrossVerifyCard(
                            query = resp.normalizedQuery,
                            onCheckInMeibo = { onCheckInMeibo(resp.normalizedQuery) },
                            onCheckInNEMinute = { onCheckInNEMinute(resp.normalizedQuery) }
                        )
                    }
                }

                is AiResponseUiState.Error -> {
                    item(key = "ai_error_fallback", contentType = "ai_error") {
                        AiExternalPromptCard(
                            query = state.query,
                            isHighlightedFallback = true,
                            onAskGemini = {
                                launchExternalAi("Gemini", "https://gemini.google.com/app?q=", state.query)
                            },
                            onAskChatGpt = {
                                launchExternalAi("ChatGPT", "https://chatgpt.com/?q=", state.query)
                            }
                        )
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

            item(key = "ai_bottom_clearance_spacer", contentType = "spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Pinch-to-Zoom Lightbox for Hero Phone Photo
    lightboxState?.let { photo ->
        ImageLightboxDialog(
            imageUrl = photo.imageUrl,
            title = photo.title,
            subtitle = photo.subtitle,
            onDismiss = { lightboxState = null }
        )
    }
}

@Composable
private fun AiExternalPromptCard(
    query: String,
    isHighlightedFallback: Boolean,
    onAskGemini: () -> Unit,
    onAskChatGpt: () -> Unit
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val radius = uiConfig.cornerRadiusDp.coerceIn(10, 20).dp

    NeoCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_external_prompt_card"),
        cornerRadius = radius,
        backgroundColor = if (isHighlightedFallback) colors.card else colors.secondaryCard,
        contentPadding = PaddingValues(14.dp)
    ) {
        Text(
            text = if (isHighlightedFallback) {
                "ASK EXTERNAL AI (PRE-FILLED PROMPT • ZERO KEY)"
            } else {
                "SECOND OPINION IN 1 TAP (ZERO KEY)"
            },
            style = NeoTextStyles.MonoSmall.copy(
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            ),
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (isHighlightedFallback) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Opens Gemini or ChatGPT directly with the exact tempered glass prompt for \"$query\" pre-filled.",
                style = NeoTextStyles.Body.copy(fontSize = 12.5.sp),
                color = colors.textSecondary
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NeoActionButton(
                text = "Ask Gemini",
                leadingIcon = Icons.Default.AutoAwesome,
                onClick = onAskGemini,
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_ask_gemini_button")
            )
            NeoSecondaryButton(
                text = "Ask ChatGPT",
                leadingIcon = Icons.AutoMirrored.Filled.OpenInNew,
                onClick = onAskChatGpt,
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_ask_chatgpt_button")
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
            text = "CHECK LIVE STOCK FOR \"${query.uppercase(Locale.ROOT)}\"",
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
