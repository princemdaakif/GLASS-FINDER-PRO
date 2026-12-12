package com.glassfinderpro.aakif

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.TabletAndroid
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import com.glassfinderpro.aakif.ui.theme.AccentEmerald
import com.glassfinderpro.aakif.ui.theme.NeoTextStyles
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import com.glassfinderpro.aakif.ui.theme.SpaceGroteskFontFamily

/**
 * Elevated Material 3 live GSMArena Phone & Tablet autocomplete dropdown rendered directly below PillSearchBar.
 * - Stays visible while typing (query.length >= 2) with a subtle 2.dp top LinearProgressIndicator during fetch
 * - Interactive All / Phones / Tablets filter pills with dynamic live counts
 * - Up to 25 scrollable live/cached devices with real GSMArena product photos (42.dp × 54.dp)
 * - Clean 1-tap direct-search fallback row if live GSMArena returns 0 hits so the dropdown never vanishes mid-typing
 */
@Composable
fun SearchAutocompleteDropdown(
    query: String,
    suggestions: List<AutocompletePhoneItem>,
    selectedFilter: DeviceTypeFilter,
    onFilterChange: (DeviceTypeFilter) -> Unit,
    isLiveSearching: Boolean,
    onSelect: (AutocompletePhoneItem) -> Unit,
    onSearchDirect: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val context = LocalContext.current
    val trimmedQuery = query.trim()

    val phoneCount = remember(suggestions) { suggestions.count { !it.isTablet() } }
    val tabletCount = remember(suggestions) { suggestions.count { it.isTablet() } }
    val visibleSuggestions = remember(suggestions, selectedFilter) {
        when (selectedFilter) {
            DeviceTypeFilter.ALL -> suggestions
            DeviceTypeFilter.PHONE -> suggestions.filter { !it.isTablet() }
            DeviceTypeFilter.TABLET -> suggestions.filter { it.isTablet() }
        }.take(25)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("autocomplete_dropdown_card"),
        shape = RoundedCornerShape(16.dp),
        color = colors.card,
        tonalElevation = 6.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, colors.border)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Subtle 2.dp top linear progress indicator while live GSMArena results fetch
            if (isLiveSearching) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .testTag("autocomplete_live_progress"),
                    color = colors.accent,
                    trackColor = colors.accent.copy(alpha = 0.14f)
                )
            }

            // Compact header bar with live count + close button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.secondaryCard)
                    .padding(start = 12.dp, end = 4.dp, top = 5.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = when {
                        visibleSuggestions.isNotEmpty() -> "SELECT DEVICE • ${visibleSuggestions.size}"
                        isLiveSearching -> "SELECT DEVICE • SEARCHING GSMARENA..."
                        suggestions.isNotEmpty() -> "NO ${selectedFilter.label.uppercase()} MATCHED"
                        else -> "SELECT DEVICE"
                    },
                    style = NeoTextStyles.MonoSmall.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    ),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(34.dp)
                        .testTag("autocomplete_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close suggestions",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Dynamic Filter Pills: All | Phones | Tablets
            if (suggestions.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.secondaryCard)
                        .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DeviceFilterPill(
                        label = "All (${suggestions.size})",
                        selected = selectedFilter == DeviceTypeFilter.ALL,
                        onClick = { onFilterChange(DeviceTypeFilter.ALL) },
                        modifier = Modifier.testTag("autocomplete_filter_all")
                    )
                    DeviceFilterPill(
                        label = "Phones ($phoneCount)",
                        selected = selectedFilter == DeviceTypeFilter.PHONE,
                        onClick = { onFilterChange(DeviceTypeFilter.PHONE) },
                        modifier = Modifier.testTag("autocomplete_filter_phones")
                    )
                    DeviceFilterPill(
                        label = "Tablets ($tabletCount)",
                        selected = selectedFilter == DeviceTypeFilter.TABLET,
                        onClick = { onFilterChange(DeviceTypeFilter.TABLET) },
                        modifier = Modifier.testTag("autocomplete_filter_tablets")
                    )
                }
            }

            HorizontalDivider(thickness = 0.8.dp, color = colors.border.copy(alpha = 0.7f))

            if (visibleSuggestions.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                ) {
                    itemsIndexed(
                        items = visibleSuggestions,
                        key = { _, item -> "${item.modelKey}_${item.isCached}" },
                        contentType = { _, _ -> "autocomplete_device_row" }
                    ) { index, item ->
                        val isTablet = item.isTablet()
                        val placeholderIcon = if (isTablet) Icons.Default.TabletAndroid else Icons.Default.Smartphone

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 66.dp)
                                .clickable { onSelect(item) }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                .testTag("autocomplete_item_$index"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // 42.dp x 54.dp Ultra HD GSMArena Product Photo Thumbnail (zero subcomposition)
                            Box(
                                modifier = Modifier
                                    .size(width = 42.dp, height = 54.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.White)
                                    .padding(2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                var isLoaded by remember(item.imageUrl) { mutableStateOf(false) }
                                var isError by remember(item.imageUrl) { mutableStateOf(false) }

                                if (!isLoaded || isError || item.imageUrl.isBlank()) {
                                    Icon(
                                        imageVector = placeholderIcon,
                                        contentDescription = null,
                                        tint = Color(0xFF94A3B8),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                if (item.imageUrl.isNotBlank() && !isError) {
                                    val rowImageRequest = remember(item.imageUrl, context) {
                                        ImageRequest.Builder(context)
                                            .data(item.imageUrl)
                                            .addHeader(
                                                "User-Agent",
                                                "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36"
                                            )
                                            .addHeader("Referer", "https://www.gsmarena.com/")
                                            .bitmapConfig(Bitmap.Config.ARGB_8888)
                                            .allowHardware(true)
                                            .precision(Precision.INEXACT)
                                            .size(220, 280)
                                            .diskCachePolicy(CachePolicy.ENABLED)
                                            .memoryCachePolicy(CachePolicy.ENABLED)
                                            .crossfade(true)
                                            .build()
                                    }
                                    AsyncImage(
                                        model = rowImageRequest,
                                        contentDescription = item.model,
                                        contentScale = ContentScale.Fit,
                                        filterQuality = FilterQuality.High,
                                        onSuccess = { isLoaded = true },
                                        onError = { isError = true },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = item.model,
                                        style = NeoTextStyles.Body.copy(
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isTablet) {
                                        Surface(
                                            shape = RoundedCornerShape(5.dp),
                                            color = colors.accentContainer
                                        ) {
                                            Text(
                                                text = "TAB",
                                                style = NeoTextStyles.MonoSmall.copy(
                                                    fontSize = 8.5.sp,
                                                    fontWeight = FontWeight.ExtraBold
                                                ),
                                                color = colors.onAccentContainer,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = item.brand,
                                        style = NeoTextStyles.Subtitle.copy(fontSize = 11.5.sp),
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    val specText = item.specPillLabel()
                                    if (specText.isNotBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = colors.secondaryCard
                                        ) {
                                            Text(
                                                text = specText,
                                                style = NeoTextStyles.MonoSmall.copy(
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Medium
                                                ),
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            // LIVE / CACHED badge
                            val badgeColor = if (item.isCached) AccentEmerald else colors.accent
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = badgeColor.copy(alpha = 0.14f),
                                border = BorderStroke(0.8.dp, badgeColor.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    text = if (item.isCached) "CACHED" else "LIVE",
                                    style = NeoTextStyles.MonoSmall.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = badgeColor,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }

                        if (index < visibleSuggestions.lastIndex) {
                            HorizontalDivider(
                                thickness = 0.6.dp,
                                color = colors.border.copy(alpha = 0.6f),
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                        }
                    }
                }
            } else if (!isLiveSearching && suggestions.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No ${selectedFilter.label.lowercase()} matched — tap \"All\" to view ${suggestions.size} device(s).",
                        style = NeoTextStyles.Subtitle.copy(fontSize = 12.sp),
                        color = colors.textSecondary
                    )
                }
            } else if (trimmedQuery.length >= 2) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clickable { onSearchDirect(trimmedQuery) }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("autocomplete_direct_search_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.accentContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search directly",
                            tint = colors.onAccentContainer,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Text(
                            text = "Search \"$trimmedQuery\" directly",
                            style = NeoTextStyles.Body.copy(
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isLiveSearching) {
                                "Fetching live GSMArena models..."
                            } else {
                                "Run AI Response + Meibo + NE-Minute lookup now"
                            },
                            style = NeoTextStyles.Subtitle.copy(fontSize = 11.5.sp),
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        color = if (selected) colors.accent else colors.card,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) colors.accent else colors.border
        ),
        modifier = modifier.heightIn(min = 30.dp)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = NeoTextStyles.MonoSmall.copy(
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = if (selected) colors.onAccent else colors.textPrimary,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
