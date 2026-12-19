package com.glassfinderpro.aakif

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import java.util.Locale
import kotlin.math.abs

/**
 * Sort columns supported by the spec-grouped compatibility [PartsTableView].
 */
@Immutable
enum class TableSortColumn {
    RANK,
    MODEL,
    SIZE,
    DIMS,
    THUMBS_UP,
    THUMBS_DOWN
}

/**
 * Immutable display row representing either the Master device or a compatible candidate model
 * inside the spec-grouped sortable Table view.
 */
@Immutable
data class PartsTableRow(
    val modelKey: String,
    val name: String,
    val isMaster: Boolean,
    val canonicalBrand: String,
    val crossBrandRelation: CrossBrandRelation,
    val tierTag: String? = null,
    val marketTag: String? = null,
    val variantNote: String? = null,
    val hitCount: Int = 1,
    val displayInches: Double = 0.0,
    val heightMm: Double = 0.0,
    val widthMm: Double = 0.0,
    val thicknessMm: Float? = null,
    val screenToBodyPct: String? = null,
    val screenAreaCm2: Double = 0.0,
    val batteryMah: String? = null,
    val displayPanel: String? = null,
    val imageUrl: String? = null,
    val gsmArenaUrl: String? = null,
    val specFetched: Boolean = false,
    val isSizeMismatch: Boolean = false,
    val isBodyMismatch: Boolean = false,
    val isPanelMismatch: Boolean = false,
    val thumbsUp: Int = 0,
    val thumbsDown: Int = 0,
    val userVote: Int = 0,
    val spec: DeviceSpecEntity? = null
) {
    val hasValidDims: Boolean
        get() = heightMm in 100.0..360.0 && widthMm in 45.0..260.0

    val hasAnySpec: Boolean
        get() = displayInches > 4.0 || hasValidDims

    val batteryMahNumber: Int
        get() = batteryMah?.filter(Char::isDigit)?.toIntOrNull() ?: 0

    val specClusterKey: String
        get() {
            if (!hasAnySpec) return CLUSTER_FETCHING
            val inchesBucket = if (displayInches > 4.0) String.format(Locale.US, "%.2f", displayInches) else "-"
            val hBucket = if (hasValidDims) String.format(Locale.US, "%.1f", heightMm) else "-"
            val wBucket = if (hasValidDims) String.format(Locale.US, "%.1f", widthMm) else "-"
            return "$inchesBucket|$hBucket|$wBucket"
        }

    fun formatClusterHeader(): String {
        if (!hasAnySpec) return "Fetching specs…"
        val parts = ArrayList<String>(4)
        if (displayInches > 4.0) {
            parts.add(String.format(Locale.US, "%.2f\"", displayInches).replace(".00\"", "\""))
        }
        if (hasValidDims) {
            parts.add(String.format(Locale.US, "%.1f×%.1f mm", heightMm, widthMm))
        }
        screenToBodyPct?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        if (screenAreaCm2 > 0.0) {
            parts.add(String.format(Locale.US, "%.1f cm²", screenAreaCm2))
        }
        return parts.joinToString(" · ")
    }

    fun formatCompactDims(): String = if (hasValidDims) {
        String.format(Locale.US, "%.1f×%.1f", heightMm, widthMm)
    } else {
        "—"
    }

    fun formatFullDims(): String = when {
        hasValidDims && thicknessMm != null && thicknessMm in 4f..20f ->
            String.format(Locale.US, "%.1f × %.1f × %.1f mm", heightMm, widthMm, thicknessMm)
        hasValidDims ->
            String.format(Locale.US, "%.1f × %.1f mm", heightMm, widthMm)
        else -> "Specs pending"
    }

    companion object {
        const val CLUSTER_FETCHING = "__FETCHING__"
    }
}

@Immutable
private data class TableClusterGroup(
    val clusterKey: String,
    val headerText: String,
    val isFetching: Boolean,
    val isMismatchVsMaster: Boolean,
    val rows: List<PartsTableRow>
)

private val CROSS_BRAND_DOT = Color(0xFFA855F7)
private val SIBLING_BADGE = Color(0xFF38BDF8)
private val AMBER_WARN = Color(0xFFF59E0B)
private val EMERALD_FIT = Color(0xFF10B981)
private val RED_REJECT = Color(0xFFEF4444)
private val GOLD_CROWN = Color(0xFFFBBF24)

private fun tableStyle(
    sizeSp: Float,
    weight: FontWeight = FontWeight.Normal,
    color: Color = Color.Unspecified,
    tabular: Boolean = false
) = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontSize = sizeSp.sp,
    fontWeight = weight,
    letterSpacing = 0.sp,
    color = color,
    fontFeatureSettings = if (tabular) "tnum" else null
)

/**
 * Spec-grouped, sortable, Room-backed compatibility Table view shared by both
 * **Spare Parts** and **Covers** in **Glass Finder** (*Developed by Mohammed Aakif*).
 *
 * Uses a flat keyed `Column` (no nested `LazyColumn`) so it sits smoothly inside the
 * outer screen `LazyColumn` without height-infinity measurement conflicts.
 */
@Composable
fun PartsTableView(
    masterRow: PartsTableRow,
    candidateRows: List<PartsTableRow>,
    sparePart: SparePartType,
    hiddenCount: Int,
    onRestoreHidden: () -> Unit,
    onThumbsUp: (PartsTableRow) -> Unit,
    onThumbsDown: (PartsTableRow) -> Unit,
    onHideRow: (PartsTableRow) -> Unit,
    onCopySingle: (String) -> Unit,
    onCopyList: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onRecheckLive: () -> Unit,
    onViewSource: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val isBattery = sparePart == SparePartType.BATTERY
    var showBatteryMah by remember(sparePart) { mutableStateOf(isBattery) }
    var sortColumn by remember(masterRow.modelKey, sparePart) { mutableStateOf(TableSortColumn.RANK) }
    var sortAscending by remember(masterRow.modelKey, sparePart) { mutableStateOf(true) }
    var quickSheetRow by remember { mutableStateOf<PartsTableRow?>(null) }

    val onSortTap: (TableSortColumn) -> Unit = { col ->
        if (sortColumn == col) {
            sortAscending = !sortAscending
        } else {
            sortColumn = col
            sortAscending = when (col) {
                TableSortColumn.THUMBS_UP, TableSortColumn.THUMBS_DOWN -> false
                else -> true
            }
        }
    }

    val groupedClusters by remember(
        masterRow,
        candidateRows,
        sortColumn,
        sortAscending,
        showBatteryMah,
        sparePart
    ) {
        derivedStateOf {
            val allRows = listOf(masterRow) + candidateRows
            val masterClusterKey = masterRow.specClusterKey

            val comparator = Comparator<PartsTableRow> { a, b ->
                // Keep Master pinned at top of its cluster
                if (a.isMaster != b.isMaster) return@Comparator if (a.isMaster) -1 else 1
                val raw = when (sortColumn) {
                    TableSortColumn.RANK -> 0
                    TableSortColumn.MODEL -> a.name.compareTo(b.name, ignoreCase = true)
                    TableSortColumn.SIZE -> {
                        if (showBatteryMah) {
                            a.batteryMahNumber.compareTo(b.batteryMahNumber)
                        } else {
                            a.displayInches.compareTo(b.displayInches)
                        }
                    }
                    TableSortColumn.DIMS -> {
                        val hCmp = a.heightMm.compareTo(b.heightMm)
                        if (hCmp != 0) hCmp else a.widthMm.compareTo(b.widthMm)
                    }
                    TableSortColumn.THUMBS_UP -> a.thumbsUp.compareTo(b.thumbsUp)
                    TableSortColumn.THUMBS_DOWN -> a.thumbsDown.compareTo(b.thumbsDown)
                }
                if (sortAscending) raw else -raw
            }

            val buckets = linkedMapOf<String, MutableList<PartsTableRow>>()
            allRows.forEach { row ->
                buckets.getOrPut(row.specClusterKey) { mutableListOf() }.add(row)
            }

            val orderedKeys = buckets.keys.sortedWith(
                Comparator { k1, k2 ->
                    when {
                        k1 == masterClusterKey -> -1
                        k2 == masterClusterKey -> 1
                        k1 == PartsTableRow.CLUSTER_FETCHING -> 1
                        k2 == PartsTableRow.CLUSTER_FETCHING -> -1
                        else -> (buckets[k2]?.size ?: 0).compareTo(buckets[k1]?.size ?: 0)
                    }
                }
            )

            orderedKeys.map { key ->
                val rawRows = buckets[key].orEmpty()
                val sortedRows = if (sortColumn == TableSortColumn.RANK) {
                    rawRows.sortedWith(
                        compareByDescending<PartsTableRow> { it.isMaster }
                            .thenByDescending { it.hitCount }
                            .thenBy { it.name.lowercase(Locale.US) }
                    )
                } else {
                    rawRows.sortedWith(comparator)
                }
                val isFetching = key == PartsTableRow.CLUSTER_FETCHING
                val representative = sortedRows.firstOrNull { it.hasAnySpec } ?: sortedRows.first()
                val mismatch = !isFetching &&
                    key != masterClusterKey &&
                    masterRow.hasAnySpec &&
                    (
                        (masterRow.displayInches > 4.0 && representative.displayInches > 4.0 &&
                            abs(representative.displayInches - masterRow.displayInches) >= 0.08) ||
                            (sparePart.isCover && representative.hasValidDims && masterRow.hasValidDims &&
                                hasCoverDimensionMismatch(
                                    sparePart,
                                    BodyDimensionsMm(masterRow.heightMm, masterRow.widthMm, masterRow.thicknessMm?.toDouble()),
                                    BodyDimensionsMm(representative.heightMm, representative.widthMm, representative.thicknessMm?.toDouble())
                                ))
                        )
                TableClusterGroup(
                    clusterKey = key,
                    headerText = representative.formatClusterHeader(),
                    isFetching = isFetching,
                    isMismatchVsMaster = mismatch,
                    rows = sortedRows
                )
            }
        }
    }

    val bannerBg = if (colors.isDark) Color(0xFF0E2A22) else Color(0xFFECFDF5)
    val bannerText = if (colors.isDark) Color(0xFF6EE7B7) else Color(0xFF047857)
    val fetchingBg = if (colors.isDark) Color(0xFF172033) else Color(0xFFF1F5F9)
    val altRowBg = if (colors.isDark) Color.White.copy(alpha = 0.025f) else Color.Black.copy(alpha = 0.02f)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Hidden restore pill + tiny legend for cross-brand dot & crown
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.WorkspacePremium,
                        contentDescription = null,
                        tint = GOLD_CROWN,
                        modifier = Modifier.size(13.dp)
                    )
                    Text("Master", style = tableStyle(10.5f, FontWeight.Medium, colors.textSecondary))
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(CROSS_BRAND_DOT)
                    )
                    Text("Cross-Brand", style = tableStyle(10.5f, FontWeight.Medium, colors.textSecondary))
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isBattery) {
                    Surface(
                        onClick = { showBatteryMah = !showBatteryMah },
                        shape = CircleShape,
                        color = colors.accent.copy(alpha = 0.14f),
                        border = BorderStroke(0.5.dp, colors.accent.copy(alpha = 0.35f)),
                        modifier = Modifier.testTag("table_battery_toggle")
                    ) {
                        Text(
                            text = if (showBatteryMah) "Show \"" else "Show mAh",
                            style = tableStyle(10f, FontWeight.SemiBold, colors.accent),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                if (hiddenCount > 0) {
                    Surface(
                        onClick = onRestoreHidden,
                        shape = CircleShape,
                        color = RED_REJECT.copy(alpha = 0.14f),
                        border = BorderStroke(0.5.dp, RED_REJECT.copy(alpha = 0.4f)),
                        modifier = Modifier.testTag("table_restore_hidden_pill")
                    ) {
                        Text(
                            text = "Hidden ($hiddenCount) • Restore",
                            style = tableStyle(10f, FontWeight.SemiBold, RED_REJECT, tabular = true),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }

        // Main bordered Table Card
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.background,
            border = BorderStroke(0.75.dp, colors.border),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("parts_spec_table")
        ) {
            val hScroll = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(hScroll)
            ) {
                val minTableWidth = 420.dp
                Column(modifier = Modifier.defaultMinSize(minWidth = minTableWidth).fillMaxWidth()) {
                    // Sortable 34.dp Header Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .background(colors.secondaryCard)
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HeaderCell("#", 28.dp, sortColumn == TableSortColumn.RANK, sortAscending, TextAlign.Center) {
                            onSortTap(TableSortColumn.RANK)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1.35f)
                                .defaultMinSize(minWidth = 112.dp)
                                .fillMaxHeight()
                                .clickable { onSortTap(TableSortColumn.MODEL) }
                                .padding(horizontal = 4.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = headerLabel("Model", sortColumn == TableSortColumn.MODEL, sortAscending),
                                style = tableStyle(
                                    10.5f,
                                    FontWeight.Bold,
                                    if (sortColumn == TableSortColumn.MODEL) colors.accent else colors.textSecondary
                                ),
                                maxLines = 1
                            )
                        }
                        HeaderCell(
                            label = if (showBatteryMah) "mAh" else "Size",
                            width = 50.dp,
                            active = sortColumn == TableSortColumn.SIZE,
                            ascending = sortAscending,
                            align = TextAlign.Center
                        ) { onSortTap(TableSortColumn.SIZE) }
                        HeaderCell(
                            label = "H × W mm",
                            width = 84.dp,
                            active = sortColumn == TableSortColumn.DIMS,
                            ascending = sortAscending,
                            align = TextAlign.Center
                        ) { onSortTap(TableSortColumn.DIMS) }
                        HeaderCell(
                            label = "👍",
                            width = 38.dp,
                            active = sortColumn == TableSortColumn.THUMBS_UP,
                            ascending = sortAscending,
                            align = TextAlign.Center
                        ) { onSortTap(TableSortColumn.THUMBS_UP) }
                        HeaderCell(
                            label = "👎",
                            width = 38.dp,
                            active = sortColumn == TableSortColumn.THUMBS_DOWN,
                            ascending = sortAscending,
                            align = TextAlign.Center
                        ) { onSortTap(TableSortColumn.THUMBS_DOWN) }
                        Box(modifier = Modifier.width(28.dp), contentAlignment = Alignment.Center) {
                            Text("×", style = tableStyle(12f, FontWeight.Bold, colors.textSecondary))
                        }
                    }

                    HorizontalDivider(thickness = 0.75.dp, color = colors.border)

                    var globalRowIndex = 0
                    groupedClusters.forEach { cluster ->
                        key(cluster.clusterKey) {
                            // Spec-grouped section banner
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (cluster.isFetching) fetchingBg else bannerBg)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${cluster.headerText} (${cluster.rows.size})",
                                    style = tableStyle(
                                        11f,
                                        FontWeight.Bold,
                                        if (cluster.isFetching) colors.textSecondary else bannerText,
                                        tabular = true
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (cluster.isMismatchVsMaster) {
                                    Spacer(Modifier.width(6.dp))
                                    Surface(
                                        shape = CircleShape,
                                        color = AMBER_WARN.copy(alpha = 0.18f),
                                        border = BorderStroke(0.5.dp, AMBER_WARN.copy(alpha = 0.5f))
                                    ) {
                                        Text(
                                            text = "≠ Master size",
                                            style = tableStyle(9f, FontWeight.Bold, AMBER_WARN),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = colors.border)

                            cluster.rows.forEachIndexed { localIdx, row ->
                                globalRowIndex++
                                val rankNumber = globalRowIndex
                                key("${cluster.clusterKey}_${row.modelKey}_${row.isMaster}") {
                                    val rowBg = if (localIdx % 2 == 1) altRowBg else Color.Transparent
                                    PartsTableCompactRow(
                                        rank = rankNumber,
                                        row = row,
                                        showBatteryMah = showBatteryMah,
                                        rowBackground = rowBg,
                                        onTapModel = { quickSheetRow = row },
                                        onThumbsUp = { onThumbsUp(row) },
                                        onThumbsDown = { onThumbsDown(row) },
                                        onHide = { onHideRow(row) }
                                    )
                                    HorizontalDivider(thickness = 0.5.dp, color = colors.border.copy(alpha = 0.7f))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Local-only sticky-style bottom action bar (ZERO cloud buttons)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp)
                .testTag("table_bottom_action_bar"),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TableBottomActionChip(
                icon = Icons.Default.ContentCopy,
                label = "Copy List",
                tint = colors.textPrimary,
                onClick = onCopyList,
                modifier = Modifier.weight(1f).testTag("table_action_copy")
            )
            TableBottomActionChip(
                icon = Icons.AutoMirrored.Filled.OpenInNew,
                label = "WhatsApp",
                tint = EMERALD_FIT,
                onClick = onShareWhatsApp,
                modifier = Modifier.weight(1f).testTag("table_action_whatsapp")
            )
            TableBottomActionChip(
                icon = Icons.Default.Refresh,
                label = "Re-Check",
                tint = colors.accent,
                onClick = onRecheckLive,
                modifier = Modifier.weight(1f).testTag("table_action_recheck")
            )
            TableBottomActionChip(
                icon = Icons.Default.Smartphone,
                label = "Source",
                tint = colors.textSecondary,
                onClick = onViewSource,
                modifier = Modifier.weight(1f).testTag("table_action_source")
            )
        }
    }

    quickSheetRow?.let { selected ->
        val currentRow = if (selected.isMaster) masterRow else {
            candidateRows.firstOrNull { it.modelKey == selected.modelKey } ?: selected
        }
        DeviceSpecQuickSheet(
            row = currentRow,
            sparePart = sparePart,
            onDismiss = { quickSheetRow = null },
            onCopyName = {
                onCopySingle(currentRow.name)
                quickSheetRow = null
            },
            onThumbsUp = { onThumbsUp(currentRow) },
            onThumbsDown = { onThumbsDown(currentRow) }
        )
    }
}

private fun headerLabel(base: String, active: Boolean, ascending: Boolean): String =
    if (!active) "$base ↕" else if (ascending) "$base ↑" else "$base ↓"

@Composable
private fun HeaderCell(
    label: String,
    width: androidx.compose.ui.unit.Dp,
    active: Boolean,
    ascending: Boolean,
    align: TextAlign,
    onClick: () -> Unit
) {
    val colors = NeoTheme.colors
    Box(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (label == "👍" || label == "👎" || label == "#") {
                if (active) "$label${if (ascending) "↑" else "↓"}" else label
            } else {
                headerLabel(label, active, ascending)
            },
            style = tableStyle(
                10f,
                FontWeight.Bold,
                if (active) colors.accent else colors.textSecondary,
                tabular = true
            ),
            textAlign = align,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PartsTableCompactRow(
    rank: Int,
    row: PartsTableRow,
    showBatteryMah: Boolean,
    rowBackground: Color,
    onTapModel: () -> Unit,
    onThumbsUp: () -> Unit,
    onThumbsDown: () -> Unit,
    onHide: () -> Unit
) {
    val colors = NeoTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 46.dp)
            .background(rowBackground)
            .clickable(onClick = onTapModel)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .testTag("table_row_${row.modelKey}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // # Rank
        Text(
            text = "$rank",
            style = tableStyle(11f, FontWeight.Medium, colors.textSecondary, tabular = true),
            textAlign = TextAlign.Center,
            modifier = Modifier.width(28.dp)
        )

        // Model name + gold crown (Master) or violet cross-brand dot
        Row(
            modifier = Modifier
                .weight(1.35f)
                .defaultMinSize(minWidth = 112.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (row.isMaster) {
                Icon(
                    imageVector = Icons.Default.WorkspacePremium,
                    contentDescription = "Master model",
                    tint = GOLD_CROWN,
                    modifier = Modifier.size(14.dp)
                )
            } else if (row.crossBrandRelation == CrossBrandRelation.CROSS_BRAND) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(CROSS_BRAND_DOT)
                )
            } else if (row.crossBrandRelation == CrossBrandRelation.SIBLING_BRAND) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(SIBLING_BADGE)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.name,
                    style = tableStyle(
                        11.5f,
                        if (row.isMaster) FontWeight.Bold else FontWeight.SemiBold,
                        colors.textPrimary
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!row.tierTag.isNullOrBlank() && !row.isMaster) {
                    Text(
                        text = row.tierTag,
                        style = tableStyle(9f, FontWeight.Medium, colors.textSecondary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Size (or battery mAh)
        val sizeText = when {
            showBatteryMah -> row.batteryMah?.replace(" mAh", "") ?: "—"
            row.displayInches > 4.0 -> String.format(Locale.US, "%.2f\"", row.displayInches).replace(".00\"", "\"")
            else -> "—"
        }
        Text(
            text = sizeText,
            style = tableStyle(
                10.5f,
                if (row.isSizeMismatch) FontWeight.Bold else FontWeight.Medium,
                if (row.isSizeMismatch) AMBER_WARN else colors.textPrimary,
                tabular = true
            ),
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.width(50.dp)
        )

        // H × W mm
        Text(
            text = row.formatCompactDims(),
            style = tableStyle(
                10.5f,
                if (row.isBodyMismatch) FontWeight.Bold else FontWeight.Medium,
                if (row.isBodyMismatch) AMBER_WARN else colors.textSecondary,
                tabular = true
            ),
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.width(84.dp)
        )

        // 👍 Pill
        Box(
            modifier = Modifier
                .width(38.dp)
                .defaultMinSize(minHeight = 36.dp)
                .clickable(enabled = !row.isMaster, onClick = onThumbsUp),
            contentAlignment = Alignment.Center
        ) {
            if (!row.isMaster) {
                Surface(
                    shape = CircleShape,
                    color = if (row.userVote == 1) EMERALD_FIT.copy(alpha = 0.25f) else EMERALD_FIT.copy(alpha = 0.11f),
                    border = BorderStroke(if (row.userVote == 1) 1.dp else 0.5.dp, EMERALD_FIT.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = if (row.thumbsUp > 0) "${row.thumbsUp}" else "👍",
                        style = tableStyle(9.5f, FontWeight.Bold, EMERALD_FIT, tabular = true),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }
        }

        // 👎 Pill
        Box(
            modifier = Modifier
                .width(38.dp)
                .defaultMinSize(minHeight = 36.dp)
                .clickable(enabled = !row.isMaster, onClick = onThumbsDown),
            contentAlignment = Alignment.Center
        ) {
            if (!row.isMaster) {
                Surface(
                    shape = CircleShape,
                    color = if (row.userVote == -1) RED_REJECT.copy(alpha = 0.25f) else RED_REJECT.copy(alpha = 0.11f),
                    border = BorderStroke(if (row.userVote == -1) 1.dp else 0.5.dp, RED_REJECT.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = if (row.thumbsDown > 0) "${row.thumbsDown}" else "👎",
                        style = tableStyle(9.5f, FontWeight.Bold, RED_REJECT, tabular = true),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }
        }

        // × Hide button
        Box(
            modifier = Modifier
                .width(28.dp)
                .defaultMinSize(minHeight = 36.dp)
                .clickable(enabled = !row.isMaster, onClick = onHide),
            contentAlignment = Alignment.Center
        ) {
            if (!row.isMaster) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Hide ${row.name}",
                    tint = RED_REJECT.copy(alpha = 0.72f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun TableBottomActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = colors.secondaryCard,
        border = BorderStroke(0.5.dp, colors.border),
        modifier = modifier.defaultMinSize(minHeight = 48.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
            Text(
                text = label,
                style = tableStyle(10f, FontWeight.SemiBold, tint),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeviceSpecQuickSheet(
    row: PartsTableRow,
    sparePart: SparePartType,
    onDismiss: () -> Unit,
    onCopyName: () -> Unit,
    onThumbsUp: () -> Unit,
    onThumbsDown: () -> Unit
) {
    val colors = NeoTheme.colors
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val safeUrl = row.imageUrl?.trim()?.takeIf { GsmArenaRepository.isTrustedDeviceImageUrl(it) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.card,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 72.dp, height = 92.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFFF3F5FA)),
                    contentAlignment = Alignment.Center
                ) {
                    if (safeUrl != null) {
                        val req = remember(safeUrl) {
                            ImageRequest.Builder(context)
                                .data(safeUrl)
                                .size(220, 280)
                                .addHeader("User-Agent", GsmArenaRepository.userAgentForImageUrl(safeUrl))
                                .addHeader("Referer", GsmArenaRepository.refererForImageUrl(safeUrl))
                                .crossfade(120)
                                .memoryCachePolicy(CachePolicy.ENABLED)
                                .diskCachePolicy(CachePolicy.ENABLED)
                                .build()
                        }
                        SubcomposeAsyncImage(
                            model = req,
                            contentDescription = row.name,
                            contentScale = ContentScale.Fit,
                            error = { SparePartArtwork(partType = sparePart, size = 54.dp) },
                            modifier = Modifier.fillMaxSize().padding(4.dp)
                        )
                    } else {
                        SparePartArtwork(partType = sparePart, size = 54.dp)
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = row.name,
                        style = tableStyle(18f, FontWeight.Bold, colors.textPrimary),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val relColor = when {
                            row.isMaster -> GOLD_CROWN
                            row.crossBrandRelation == CrossBrandRelation.CROSS_BRAND -> CROSS_BRAND_DOT
                            row.crossBrandRelation == CrossBrandRelation.SIBLING_BRAND -> SIBLING_BADGE
                            else -> colors.accent
                        }
                        val relLabel = if (row.isMaster) "Master Model" else row.crossBrandRelation.label
                        Surface(
                            shape = CircleShape,
                            color = relColor.copy(alpha = 0.15f),
                            border = BorderStroke(0.5.dp, relColor.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = relLabel,
                                style = tableStyle(10.5f, FontWeight.Bold, relColor),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        row.tierTag?.takeIf { it.isNotBlank() && !row.isMaster }?.let { tier ->
                            Surface(shape = CircleShape, color = colors.secondaryCard) {
                                Text(
                                    text = tier,
                                    style = tableStyle(10.5f, FontWeight.SemiBold, colors.textSecondary),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    if (!row.variantNote.isNullOrBlank()) {
                        Text(
                            text = row.variantNote,
                            style = tableStyle(11.5f, color = AMBER_WARN),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Key Specs Surface
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.secondaryCard,
                border = BorderStroke(0.5.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SpecQuickRow("Display", buildString {
                        if (row.displayInches > 4.0) append(String.format(Locale.US, "%.2f\"", row.displayInches))
                        if (!row.displayPanel.isNullOrBlank()) {
                            if (isNotEmpty()) append(" • ")
                            append(row.displayPanel)
                        }
                        if (isEmpty()) append("Specs pending")
                    })
                    SpecQuickRow("Dimensions", row.formatFullDims())
                    row.screenToBodyPct?.takeIf { it.isNotBlank() }?.let { SpecQuickRow("Screen / Body", it) }
                    if (row.screenAreaCm2 > 0.0) {
                        SpecQuickRow("Screen Area", String.format(Locale.US, "%.1f cm²", row.screenAreaCm2))
                    }
                    row.batteryMah?.takeIf { it.isNotBlank() }?.let { SpecQuickRow("Battery", it) }
                    row.marketTag?.takeIf { it.isNotBlank() }?.let { SpecQuickRow("Market", it) }
                }
            }

            if (!row.isMaster) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onThumbsUp,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, EMERALD_FIT.copy(alpha = if (row.userVote == 1) 0.9f else 0.4f)),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(Icons.Default.ThumbUp, contentDescription = null, tint = EMERALD_FIT, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Fits (${row.thumbsUp})", style = tableStyle(12.5f, FontWeight.Bold, EMERALD_FIT, tabular = true))
                    }
                    OutlinedButton(
                        onClick = onThumbsDown,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, RED_REJECT.copy(alpha = if (row.userVote == -1) 0.9f else 0.4f)),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(Icons.Default.ThumbDown, contentDescription = null, tint = RED_REJECT, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Mismatch (${row.thumbsDown})", style = tableStyle(12.5f, FontWeight.Bold, RED_REJECT, tabular = true))
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onCopyName,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy Name", style = tableStyle(13f, FontWeight.Bold, Color.White))
                }
                if (!row.gsmArenaUrl.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = { runCatching { uriHandler.openUri(row.gsmArenaUrl) } },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("GSMArena", style = tableStyle(13f, FontWeight.SemiBold))
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun SpecQuickRow(label: String, value: String) {
    val colors = NeoTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = tableStyle(11.5f, FontWeight.Medium, colors.textSecondary))
        Text(value, style = tableStyle(12f, FontWeight.SemiBold, colors.textPrimary, tabular = true))
    }
}
