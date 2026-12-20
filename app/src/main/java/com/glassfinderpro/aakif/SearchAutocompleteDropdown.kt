package com.glassfinderpro.aakif

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassfinderpro.aakif.ui.theme.NeoTextStyles
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import com.glassfinderpro.aakif.ui.theme.SpaceGroteskFontFamily

/**
 * Simple, focused search suggestion dropdown rendered directly below PillSearchBar.
 * Shows only models that match the typed text in a clean list with no device-type filter tabs.
 */
@Composable
fun SearchAutocompleteDropdown(
    query: String,
    suggestions: List<AutocompletePhoneItem>,
    isLiveSearching: Boolean,
    onSelect: (AutocompletePhoneItem) -> Unit,
    onSearchDirect: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val trimmedQuery = query.trim()

    val matchingSuggestions = remember(suggestions, trimmedQuery) {
        suggestions
            .filter { item ->
                GlassGroupMerger.matchesTypedQuery(
                    candidateModel = item.model,
                    candidateBrand = item.brand,
                    typedQuery = trimmedQuery
                )
            }
            .take(15)
    }

    if (matchingSuggestions.isEmpty() && !isLiveSearching && trimmedQuery.length < 2) {
        return
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("autocomplete_dropdown_card"),
        shape = RoundedCornerShape(14.dp),
        color = colors.card,
        tonalElevation = 6.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, colors.border)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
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

            if (matchingSuggestions.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                ) {
                    itemsIndexed(
                        items = matchingSuggestions,
                        key = { index, item -> "${index}_${item.modelKey}_${item.model}" },
                        contentType = { _, _ -> "autocomplete_device_row" }
                    ) { index, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { onSelect(item) }
                                .padding(horizontal = 14.dp, vertical = 11.dp)
                                .testTag("autocomplete_item_$index"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )

                            Spacer(modifier = Modifier.width(10.dp))

                            Text(
                                text = item.model,
                                style = NeoTextStyles.Body.copy(
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (index < matchingSuggestions.lastIndex) {
                            HorizontalDivider(
                                thickness = 0.6.dp,
                                color = colors.border.copy(alpha = 0.55f),
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                        }
                    }
                }
            } else if (trimmedQuery.length >= 2) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .clickable { onSearchDirect(trimmedQuery) }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("autocomplete_direct_search_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.secondaryCard),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search directly",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = "Search \"$trimmedQuery\"",
                        style = NeoTextStyles.Body.copy(
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
