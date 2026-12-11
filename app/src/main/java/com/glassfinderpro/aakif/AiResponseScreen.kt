package com.glassfinderpro.aakif

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
    "Honor 200 Lite",
    "Tecno Spark 5 Pro",
    "Vivo T2 Pro",
    "Redmi Note 13 Pro",
    "Samsung Galaxy A55",
    "OnePlus 12R",
    "iPhone 15"
)

private enum class AiOutputViewMode {
    CHIP_CLOUD,
    BULLET_LIST
}

private enum class AiCatalogTapTarget(val label: String) {
    MEIBO("Meibo"),
    NE_MINUTE("NE-Minute")
}

private val DISPLAY_MATCH_NOTE_REGEX = Regex("""\s*\(Display Size Match[^)]*\)$""", RegexOption.IGNORE_CASE)

private fun cleanModelForCatalogLookup(raw: String): String =
    raw.replace(DISPLAY_MATCH_NOTE_REGEX, "").trim()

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
 * Dedicated Keyless & Unlimited AI Response tab displaying structured tempered glass matches,
 * exact responding AI engine name, toggleable Chip Cloud / Bullet List views, 1-tap copy & WhatsApp share,
 * direct catalog verification jumps, and 1-tap Gemini/ChatGPT web prompt launchers.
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

    var viewMode by rememberSaveable { mutableStateOf(AiOutputViewMode.CHIP_CLOUD) }
    var tapTarget by rememberSaveable { mutableStateOf(AiCatalogTapTarget.MEIBO) }

    fun jumpToSelectedCatalog(rawModel: String) {
        val cleanModel = cleanModelForCatalogLookup(rawModel)
        performConfiguredHaptic(view, uiConfig.hapticStrength)
        when (tapTarget) {
            AiCatalogTapTarget.MEIBO -> onCheckInMeibo(cleanModel)
            AiCatalogTapTarget.NE_MINUTE -> onCheckInNEMinute(cleanModel)
        }
    }

    fun buildSharePayload(resp: AiCompatibilityResponse): String = buildString {
        appendLine("Tempered Glass Match for ${resp.normalizedQuery.uppercase(Locale.ROOT)}")
        appendLine("Responding AI: ${resp.respondingAiName}")
        resp.specSummary?.let { appendLine("Display Spec: $it") }
        appendLine()
        appendLine("★ ${resp.normalizedQuery.uppercase(Locale.ROOT)}")
        resp.matchedModels.forEach { appendLine("- $it") }
        appendLine()
        append("— Glass Finder by AAKIF")
    }.trim()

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
            showSnackbar("Copied bullet list to clipboard")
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
                                        text = "Glass Finder AI",
                                        style = NeoTextStyles.CardTitle.copy(fontSize = 17.sp),
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "FREE • UNLIMITED • ZERO API KEY",
                                        style = NeoTextStyles.MonoSmall.copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = AccentEmerald
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "4-stage tempered glass compatibility engine: auto-fixes brand typos (e.g. Techno → Tecno), searches 160+ verified twin groups, synthesizes live Meibo & NE-Minute catalogs, and matches display specs with zero tokens.",
                                style = NeoTextStyles.Body.copy(fontSize = 13.5.sp),
                                color = colors.textSecondary
                            )

                            if (activeQuery.isNotBlank()) {
                                Spacer(modifier = Modifier.height(14.dp))
                                NeoActionButton(
                                    text = "Check AI Match for \"${activeQuery.trim()}\"",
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
                                text = "TRY INSTANT EXAMPLES",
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

                    // Main Clean Output Card
                    item(key = "ai_output_card", contentType = "ai_output_card") {
                        NeoCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_output_card"),
                            cornerRadius = cardRadius,
                            backgroundColor = colors.card,
                            contentPadding = PaddingValues(16.dp)
                        ) {
                            // Top Header Badge: Sparkle + Responding AI Name + Refresh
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
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = "Responding AI",
                                            tint = colors.onAccentContainer,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "Responding AI: ${resp.respondingAiName}",
                                            style = NeoTextStyles.MonoSmall.copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = colors.onAccentContainer,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                NeoIconButton(
                                    icon = Icons.Default.Refresh,
                                    contentDescription = "Re-run compatibility search",
                                    onClick = {
                                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                                        viewModel.refresh()
                                    },
                                    size = 38.dp,
                                    iconSize = 18.dp,
                                    modifier = Modifier.testTag("ai_regenerate_button")
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Space Mono Meta Badges: FREE • UNLIMITED + Response Time + Spec
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                NeoStickerLabel(
                                    text = "FREE • UNLIMITED",
                                    backgroundColor = AccentEmerald.copy(alpha = 0.14f),
                                    textColor = AccentEmerald
                                )
                                NeoStickerLabel(
                                    text = latencyLabel,
                                    backgroundColor = colors.secondaryCard,
                                    textColor = colors.textSecondary
                                )
                                if (resp.specSummary != null) {
                                    NeoStickerLabel(
                                        text = resp.specSummary,
                                        backgroundColor = colors.secondaryCard,
                                        textColor = colors.textPrimary
                                    )
                                }
                            }

                            // Typo Auto-Correction Banner if Stage 0 fixed brand spelling
                            if (resp.wasTypoCorrected) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Auto-corrected \"${resp.query}\" → \"${resp.normalizedQuery}\"",
                                    style = NeoTextStyles.MonoSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = colors.accent
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Searched Model Pill (★ TECNO SPARK 5 PRO) in Primary Accent Fill
                            Surface(
                                onClick = { jumpToSelectedCatalog(resp.normalizedQuery) },
                                shape = RoundedCornerShape(12.dp),
                                color = colors.accent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 46.dp)
                                    .testTag("ai_searched_model_pill")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Star,
                                        contentDescription = "Searched phone model",
                                        tint = colors.onAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = resp.normalizedQuery.uppercase(Locale.ROOT),
                                        style = NeoTextStyles.CardTitle.copy(
                                            fontSize = 15.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.4.sp
                                        ),
                                        color = colors.onAccent,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = if (resp.matchedModels.isNotEmpty()) "${resp.matchedModels.size} MATCHES" else "CHECK",
                                        style = NeoTextStyles.MonoSmall.copy(
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = colors.onAccent.copy(alpha = 0.9f)
                                    )
                                }
                            }

                            if (resp.matchedModels.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(14.dp))
                                NeoDivider()
                                Spacer(modifier = Modifier.height(12.dp))

                                // View Mode Toggle (Chip Cloud vs Bullet List) + Tap Target Switcher
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        AiTogglePill(
                                            label = "Chips",
                                            icon = Icons.Default.GridView,
                                            selected = viewMode == AiOutputViewMode.CHIP_CLOUD,
                                            onClick = {
                                                performConfiguredHaptic(view, uiConfig.hapticStrength)
                                                viewMode = AiOutputViewMode.CHIP_CLOUD
                                            },
                                            modifier = Modifier.testTag("ai_view_chip_cloud_toggle")
                                        )
                                        AiTogglePill(
                                            label = "Bullets",
                                            icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                                            selected = viewMode == AiOutputViewMode.BULLET_LIST,
                                            onClick = {
                                                performConfiguredHaptic(view, uiConfig.hapticStrength)
                                                viewMode = AiOutputViewMode.BULLET_LIST
                                            },
                                            modifier = Modifier.testTag("ai_view_bullet_list_toggle")
                                        )
                                    }

                                    // Tap target pill (Meibo vs NE-Minute)
                                    Surface(
                                        onClick = {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                                            tapTarget = if (tapTarget == AiCatalogTapTarget.MEIBO) {
                                                AiCatalogTapTarget.NE_MINUTE
                                            } else {
                                                AiCatalogTapTarget.MEIBO
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = colors.secondaryCard,
                                        border = BorderStroke(1.dp, colors.border),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("ai_tap_target_toggle")
                                    ) {
                                        Text(
                                            text = "Tap → ${tapTarget.label}",
                                            style = NeoTextStyles.MonoSmall.copy(
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = colors.textSecondary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                        )
                                    }
                                }

                                if (resp.isFuzzyFallback) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "No exact catalog twin found — showing closest similar models from Glass Finder's local database:",
                                        style = NeoTextStyles.Body.copy(fontSize = 12.5.sp),
                                        color = colors.textSecondary
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                if (viewMode == AiOutputViewMode.CHIP_CLOUD) {
                                    // Readable 14.sp Space Grotesk Chip Cloud matching Meibo/NE-Minute
                                    FlowRow(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("ai_chip_cloud_container"),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        resp.matchedModels.forEachIndexed { idx, modelName ->
                                            Surface(
                                                onClick = { jumpToSelectedCatalog(modelName) },
                                                shape = RoundedCornerShape(10.dp),
                                                color = colors.secondaryCard,
                                                border = BorderStroke(1.dp, colors.border),
                                                modifier = Modifier
                                                    .heightIn(min = 42.dp)
                                                    .testTag("ai_model_chip_$idx")
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.CheckCircle,
                                                        contentDescription = null,
                                                        tint = if (resp.isFuzzyFallback) colors.accent else AccentEmerald,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                    Text(
                                                        text = modelName,
                                                        style = NeoTextStyles.Body.copy(
                                                            fontSize = 14.sp,
                                                            fontWeight = FontWeight.SemiBold
                                                        ),
                                                        color = colors.textPrimary,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    // Exact Gemini / ChatGPT Bullet List View
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(colors.secondaryCard, RoundedCornerShape(12.dp))
                                            .padding(horizontal = 12.dp, vertical = 10.dp)
                                            .testTag("ai_bullet_list_container"),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        resp.matchedModels.forEachIndexed { idx, modelName ->
                                            Surface(
                                                onClick = { jumpToSelectedCatalog(modelName) },
                                                shape = RoundedCornerShape(8.dp),
                                                color = Color.Transparent,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 38.dp)
                                                    .testTag("ai_bullet_row_$idx")
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 6.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Text(
                                                        text = "-",
                                                        style = NeoTextStyles.MonoSmall.copy(
                                                            fontSize = 14.sp,
                                                            fontWeight = FontWeight.Bold
                                                        ),
                                                        color = colors.accent
                                                    )
                                                    Text(
                                                        text = modelName,
                                                        style = NeoTextStyles.Body.copy(
                                                            fontSize = 14.sp,
                                                            fontWeight = FontWeight.Medium
                                                        ),
                                                        color = colors.textPrimary,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))
                                NeoDivider()
                                Spacer(modifier = Modifier.height(12.dp))

                                // 1-Tap Copy Bullet List, WhatsApp Share, System Share
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    NeoSecondaryButton(
                                        text = "Copy List",
                                        leadingIcon = Icons.Default.ContentCopy,
                                        onClick = {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                                            val bullets = resp.rawText.ifBlank {
                                                resp.matchedModels.joinToString("\n") { "- $it" }
                                            }
                                            clipboardManager.setText(AnnotatedString(bullets))
                                            showSnackbar("Copied ${resp.matchedModels.size} models")
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("ai_copy_bullets_button")
                                    )
                                    NeoSecondaryButton(
                                        text = "WhatsApp",
                                        leadingIcon = Icons.AutoMirrored.Filled.Chat,
                                        onClick = {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                                            shareWhatsApp(resp)
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("ai_whatsapp_share_button")
                                    )
                                    NeoSecondaryButton(
                                        text = "Share",
                                        leadingIcon = Icons.Default.Share,
                                        onClick = {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                                            shareSystem(resp)
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .weight(0.85f)
                                            .testTag("ai_system_share_button")
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "No exact catalog match was found for \"${resp.normalizedQuery}\" yet. Check Meibo / NE-Minute directly or ask Gemini / ChatGPT in 1 tap below (zero API key required).",
                                    style = NeoTextStyles.Body.copy(fontSize = 13.5.sp),
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }

                    // Stage 4 Prominent 1-Tap Ask Gemini & Ask ChatGPT Card (or secondary helper card)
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

                    // Cross-Catalog Stock & Goods Code Verification Card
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
}

@Composable
private fun AiTogglePill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) colors.accentContainer else colors.secondaryCard,
        border = BorderStroke(1.dp, if (selected) colors.accent else colors.border),
        modifier = modifier.heightIn(min = 36.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) colors.onAccentContainer else colors.textSecondary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = NeoTextStyles.MonoSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = if (selected) colors.onAccentContainer else colors.textSecondary
            )
        }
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
