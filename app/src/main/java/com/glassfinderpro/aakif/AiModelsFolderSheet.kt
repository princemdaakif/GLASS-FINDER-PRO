package com.glassfinderpro.aakif

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Legacy-compatible delegate so existing `PhotoStudioHubScreen` seamlessly opens the new
 * dedicated Offline AI Models Folder sheet.
 */
@Composable
fun OfflineModelManagerSheet(
    onDismiss: () -> Unit,
    showSnackbar: (String) -> Unit
) {
    AiModelsFolderSheet(
        onDismiss = onDismiss,
        showSnackbar = showSnackbar
    )
}

/**
 * Dedicated Folder-Style Offline AI Models Manager (`context.filesDir/ai_models/`):
 * - Header with folder path hint, ready dot count, and total disk usage.
 * - Quick actions: `Recommended Pack` & `Download All`.
 * - Per-model Download / Cancel / Retry / Delete with live MB progress and SHA-256 verification.
 * - Clean Material 3 SansSerif typography (`letterSpacing = 0.sp`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiModelsFolderSheet(
    onDismiss: () -> Unit,
    showSnackbar: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = NeoTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val registryState by OfflineModelManager.registryState.collectAsStateWithLifecycle()
    var mobileDataConfirmTargets by remember { mutableStateOf<List<OfflineModelId>?>(null) }

    LaunchedEffect(Unit) {
        OfflineModelManager.refreshAsync(context)
    }

    val modelsList = remember { OfflineModelId.folderDownloadOrder }
    val recommendedMissing = remember(registryState) {
        OfflineModelId.recommendedPack.filter { !registryState.isReady(it) }
    }
    val allMissing = remember(registryState) {
        modelsList.filter { it != OfflineModelId.LAMA_FP32 && !registryState.isReady(it) }
    }

    fun requestDownloadBatch(targets: List<OfflineModelId>) {
        if (targets.isEmpty()) {
            showSnackbar("All selected AI models are already ready offline.")
            return
        }
        val totalBytes = targets.sumOf { it.expectedApproxBytes }
        if (totalBytes > OfflineModelManager.MOBILE_DATA_WARNING_BYTES &&
            NetworkMonitor.isOnMobileData(context)
        ) {
            mobileDataConfirmTargets = targets
        } else {
            OfflineModelManager.startPackDownloadInBackground(context, targets)
            showSnackbar("Downloading ${targets.size} model${if (targets.size == 1) "" else "s"} in background")
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = colors.background,
        contentColor = colors.textPrimary,
        tonalElevation = 0.dp,
        scrimColor = Color.Black.copy(alpha = 0.56f),
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.border) },
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 620.dp)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("offline_model_manager_sheet")
        ) {
            // Folder Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.accentContainer,
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = "Offline AI Models Folder",
                            tint = colors.onAccentContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Offline AI Models",
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.sp
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "ai_models/ · ${registryState.readyCount}/${modelsList.size} ready · ${OfflineModelManager.formatSizeMb(registryState.totalDownloadedBytes)}",
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 12.sp,
                            letterSpacing = 0.sp
                        ),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = {
                        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
                    },
                    modifier = Modifier.testTag("offline_model_sheet_close")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close AI models folder",
                        tint = colors.textPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Folder Actions: Recommended Pack & Download All
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val recMb = OfflineModelManager.formatSizeMb(recommendedMissing.sumOf { it.expectedApproxBytes })
                Surface(
                    onClick = { requestDownloadBatch(recommendedMissing) },
                    enabled = recommendedMissing.isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                    color = if (recommendedMissing.isNotEmpty()) colors.accent else colors.secondaryCard,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 44.dp)
                        .testTag("ai_models_recommended_pack_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = if (recommendedMissing.isNotEmpty()) colors.onAccent else colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (recommendedMissing.isNotEmpty()) "Recommended ($recMb)" else "Recommended Ready",
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.sp
                            ),
                            color = if (recommendedMissing.isNotEmpty()) colors.onAccent else colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                val allMb = OfflineModelManager.formatSizeMb(allMissing.sumOf { it.expectedApproxBytes })
                Surface(
                    onClick = { requestDownloadBatch(allMissing) },
                    enabled = allMissing.isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                    color = colors.secondaryCard,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .weight(0.9f)
                        .defaultMinSize(minHeight = 44.dp)
                        .testTag("ai_models_download_all_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            tint = if (allMissing.isNotEmpty()) colors.textPrimary else colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (allMissing.isNotEmpty()) "Download All" else "All Ready",
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.sp
                            ),
                            color = if (allMissing.isNotEmpty()) colors.textPrimary else colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                contentPadding = PaddingValues(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                items(
                    items = modelsList,
                    key = { it.id },
                    contentType = { "ai_model_row" }
                ) { model ->
                    AiModelFolderRow(
                        model = model,
                        status = registryState.statusOf(model),
                        onDownload = { requestDownloadBatch(listOf(model)) },
                        onCancel = { OfflineModelManager.cancelDownload(context, model) },
                        onDelete = {
                            scope.launch {
                                OfflineModelManager.deleteModel(context, model)
                                showSnackbar("${model.displayName} removed")
                            }
                        }
                    )
                }
            }
        }
    }

    mobileDataConfirmTargets?.let { targets ->
        val totalStr = OfflineModelManager.formatSizeMb(targets.sumOf { it.expectedApproxBytes })
        val titleStr = if (targets.size == 1) {
            "Download ${targets.first().badgeText} on mobile data?"
        } else {
            "Download ${targets.size} models ($totalStr)?"
        }
        AlertDialog(
            onDismissRequest = { mobileDataConfirmTargets = null },
            containerColor = colors.card,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = {
                Text(
                    text = titleStr,
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.sp
                    )
                )
            },
            text = {
                Text(
                    text = "You are on mobile data. These ONNX files are saved once in ai_models/ and work 100% offline forever.",
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 13.5.sp,
                        letterSpacing = 0.sp
                    )
                )
            },
            dismissButton = {
                TextButton(onClick = { mobileDataConfirmTargets = null }) {
                    Text("Cancel", color = colors.textSecondary, fontFamily = FontFamily.SansSerif)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val toStart = targets
                    mobileDataConfirmTargets = null
                    OfflineModelManager.startPackDownloadInBackground(context, toStart)
                }) {
                    Text(
                        "Download",
                        color = colors.accent,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.SansSerif
                    )
                }
            }
        )
    }
}

@Composable
private fun AiModelFolderRow(
    model: OfflineModelId,
    status: OfflineModelStatus,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = NeoTheme.colors
    val icon: ImageVector = when (model) {
        OfflineModelId.LAMA_INT8, OfflineModelId.LAMA_FP32, OfflineModelId.MIGAN_512 -> Icons.Default.AutoFixHigh
        OfflineModelId.MODNET_CUTOUT, OfflineModelId.MODNET_Q8, OfflineModelId.RMBG_1_4_Q8 -> Icons.Default.BlurOn
        OfflineModelId.U2NETP_OBJECT -> Icons.Default.Inventory2
        OfflineModelId.REALESR_X4V3 -> Icons.Default.HighQuality
        OfflineModelId.GFPGAN_V1_4_INT8 -> Icons.Default.FaceRetouchingNatural
        OfflineModelId.DDCOLOR_TINY_INT8 -> Icons.Default.Palette
        OfflineModelId.DEPTH_ANYTHING_V2_SMALL -> Icons.Default.AutoAwesome
    }
    val readyDotColor = if (status is OfflineModelStatus.Ready) Color(0xFF10B981) else colors.textSecondary.copy(alpha = 0.35f)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, colors.border.copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("offline_model_row_${model.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.accentContainer,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = model.displayName,
                            tint = colors.onAccentContainer,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(readyDotColor)
                        )
                        Text(
                            text = model.displayName,
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.sp
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = colors.secondaryCard
                        ) {
                            Text(
                                text = model.categoryLabel,
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = 0.sp
                                ),
                                color = colors.textSecondary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = model.description,
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 11.5.sp,
                            letterSpacing = 0.sp
                        ),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                when (status) {
                    is OfflineModelStatus.Ready -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Ready offline",
                                tint = Color(0xFF10B981),
                                modifier = Modifier.size(18.dp)
                            )
                            IconButton(
                                onClick = onDelete,
                                modifier = Modifier.testTag("offline_model_delete_${model.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Delete ${model.displayName}",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }

                    is OfflineModelStatus.Downloading -> {
                        IconButton(
                            onClick = onCancel,
                            modifier = Modifier.testTag("offline_model_cancel_${model.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cancel download",
                                tint = colors.textPrimary
                            )
                        }
                    }

                    is OfflineModelStatus.Error -> {
                        Surface(
                            onClick = onDownload,
                            shape = RoundedCornerShape(10.dp),
                            color = colors.error.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, colors.error.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .testTag("offline_model_retry_${model.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Retry",
                                    tint = colors.error,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Retry",
                                    style = TextStyle(
                                        fontFamily = FontFamily.SansSerif,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.sp
                                    ),
                                    color = colors.error
                                )
                            }
                        }
                    }

                    OfflineModelStatus.NotDownloaded -> {
                        Surface(
                            onClick = onDownload,
                            shape = RoundedCornerShape(10.dp),
                            color = colors.accentContainer,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .testTag("offline_model_download_${model.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = "Download ${model.badgeText}",
                                    tint = colors.onAccentContainer,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = model.badgeText,
                                    style = TextStyle(
                                        fontFamily = FontFamily.SansSerif,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.sp
                                    ),
                                    color = colors.onAccentContainer
                                )
                            }
                        }
                    }
                }
            }

            if (status is OfflineModelStatus.Downloading) {
                val pct = (status.progress * 100f).roundToInt().coerceIn(0, 100)
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    LinearProgressIndicator(
                        progress = { status.progress.coerceIn(0.03f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape),
                        color = colors.accent,
                        trackColor = colors.secondaryCard
                    )
                    Text(
                        text = "$pct% · ${OfflineModelManager.formatSizeMb(status.downloadedBytes)} / ${OfflineModelManager.formatSizeMb(status.totalBytes)}",
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 10.5.sp,
                            letterSpacing = 0.sp
                        ),
                        color = colors.textSecondary
                    )
                }
            } else if (status is OfflineModelStatus.Ready) {
                Text(
                    text = "Ready offline · ${OfflineModelManager.formatSizeMb(status.sizeBytes)} · ${model.fileName}",
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 10.5.sp,
                        letterSpacing = 0.sp
                    ),
                    color = Color(0xFF10B981),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else if (status is OfflineModelStatus.Error) {
                Text(
                    text = status.message,
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 11.sp,
                        letterSpacing = 0.sp
                    ),
                    color = colors.error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
