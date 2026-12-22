package com.glassfinderpro.aakif

import androidx.compose.runtime.Composable

/**
 * **Covers** (`Back Cover & Flip Cover`) tab for **Glass Finder** (*Developed by Mohammed Aakif*).
 *
 * Reuses the exact same always-on 8–10 prompt max-recall single-`WebView` engine ([AiModeWebViewPool]),
 * progressive live streaming, Room cache/history layer, and `GsmArenaRepository` photo/spec
 * hydration as **Spare Parts** — strictly isolated under [PartGroup.COVER] with custom cover
 * artwork, cover-specific prompts, `All | Back Cover | Flip Cover` history filtering, and
 * physical body-dimension mismatch warnings (`Exact Body` filter chip).
 */
@Composable
fun CoversScreen(
    showSnackbar: (String) -> Unit,
    onBackClick: () -> Unit = {},
    embeddedInShell: Boolean = false,
    initialQuery: String? = null,
    initialPart: SparePartType = SparePartType.BACK_COVER,
    initialLookupNonce: Int = 0,
    glassRecentSearches: List<RecentSearch>? = null,
    pinnedGlassItems: List<PinnedGlassItem>? = null,
    onDeleteGlassRecentSearch: ((String) -> Unit)? = null,
    onRemovePinnedGlass: ((String) -> Unit)? = null,
    onFindTemperedGlass: (String) -> Unit = {},
    onFindSpareParts: (String, SparePartType) -> Unit = { _, _ -> },
    onFindCover: (String, SparePartType) -> Unit = { _, _ -> }
) {
    DisplayComboScreen(
        showSnackbar = showSnackbar,
        onBackClick = onBackClick,
        embeddedInShell = embeddedInShell,
        initialQuery = initialQuery,
        initialPart = if (initialPart.isCover) initialPart else SparePartType.BACK_COVER,
        initialLookupNonce = initialLookupNonce,
        partGroup = PartGroup.COVER,
        glassRecentSearches = glassRecentSearches,
        pinnedGlassItems = pinnedGlassItems,
        onDeleteGlassRecentSearch = onDeleteGlassRecentSearch,
        onRemovePinnedGlass = onRemovePinnedGlass,
        onFindTemperedGlass = onFindTemperedGlass,
        onFindSpareParts = onFindSpareParts,
        onFindCover = onFindCover
    )
}
