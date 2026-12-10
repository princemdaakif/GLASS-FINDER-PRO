package com.glassfinderpro.aakif

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassfinderpro.aakif.ui.*
import com.glassfinderpro.aakif.ui.theme.AccentAmber
import com.glassfinderpro.aakif.ui.theme.NeoDimens
import com.glassfinderpro.aakif.ui.theme.NeoInkDark
import com.glassfinderpro.aakif.ui.theme.NeoTextStyles
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

/**
 * Neo-Brutalist in-app updater dialog with Markdown changelog log viewer,
 * live 10-segment download progress bar, skip-version button, and Android 8+ install flow.
 */
@Composable
fun AppUpdateDialog(
    release: AppReleaseInfo,
    onDismiss: () -> Unit,
    onSkipVersion: (String) -> Unit,
    showSnackbar: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val colors = NeoTheme.colors

    var downloadState by remember { mutableStateOf<UpdateDownloadState>(UpdateDownloadState.Idle) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    var pendingInstallFile by remember { mutableStateOf<File?>(null) }
    var needsInstallPermissionPrompt by remember { mutableStateOf(false) }

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val file = pendingInstallFile
        if (file != null && AppUpdateManager.canInstallUnknownApps(context)) {
            needsInstallPermissionPrompt = false
            val launched = AppUpdateManager.installApk(context, file)
            if (!launched) {
                showSnackbar("Unable to launch APK installer")
            }
        } else if (file != null) {
            needsInstallPermissionPrompt = true
        }
    }

    fun triggerInstall(apkFile: File) {
        pendingInstallFile = apkFile
        if (AppUpdateManager.canInstallUnknownApps(context)) {
            needsInstallPermissionPrompt = false
            val launched = AppUpdateManager.installApk(context, apkFile)
            if (!launched) {
                showSnackbar("Unable to open APK installer")
            }
        } else {
            needsInstallPermissionPrompt = true
            try {
                unknownSourcesLauncher.launch(AppUpdateManager.createUnknownAppSourcesIntent(context))
            } catch (_: Exception) {
                showSnackbar("Enable 'Install unknown apps' in Android Settings")
            }
        }
    }

    fun startDownload() {
        downloadJob?.cancel()
        downloadJob = scope.launch {
            val res = AppUpdateManager.downloadApk(context, release) { st ->
                downloadState = st
            }
            res.onSuccess { file ->
                triggerInstall(file)
            }
        }
    }

    val isDownloading = downloadState is UpdateDownloadState.Downloading

    NeoDialogContainer(
        onDismissRequest = {
            if (!isDownloading) onDismiss()
        },
        title = "Update Available",
        badgeText = "v${BuildConfig.VERSION_NAME} → v${release.versionName}",
        icon = Icons.Default.SystemUpdate,
        dismissOnBackPress = !isDownloading,
        dismissOnClickOutside = !isDownloading
    ) {
        // Metadata strip: APK size + release date
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NeoFlatTag(
                text = AppUpdateManager.formatBytes(release.apkSizeBytes),
                backgroundColor = colors.secondaryCard,
                textColor = colors.textPrimary
            )
            NeoFlatTag(
                text = AppUpdateManager.formatReleaseDate(release.publishedAt),
                backgroundColor = colors.secondaryCard,
                textColor = colors.textSecondary
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "CHANGELOG LOG",
            style = NeoTextStyles.MonoSmall.copy(letterSpacing = 1.2.sp),
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(6.dp))

        // Scrollable Markdown changelog card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 220.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.secondaryCard)
                .border(2.dp, colors.border, RoundedCornerShape(14.dp))
                .padding(12.dp)
        ) {
            MarkdownChangelogContent(
                markdown = release.changelog,
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            )
        }

        when (val st = downloadState) {
            is UpdateDownloadState.Downloading -> {
                val pct = (st.progress * 100f).toInt().coerceIn(0, 100)
                val filledSegments = (st.progress * 10f).toInt().coerceIn(1, 10)
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "DOWNLOADING APK · $pct%",
                        style = NeoTextStyles.MonoSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    Text(
                        text = "${AppUpdateManager.formatBytes(st.downloadedBytes)} / ${AppUpdateManager.formatBytes(st.totalBytes)}",
                        style = NeoTextStyles.MonoSmall,
                        color = colors.textSecondary
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                NeoProgressSegments(
                    totalSegments = 10,
                    filledSegments = filledSegments,
                    segmentHeight = 12.dp
                )
            }
            is UpdateDownloadState.ReadyToInstall -> {
                Spacer(modifier = Modifier.height(14.dp))
                if (needsInstallPermissionPrompt) {
                    NeoCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 14.dp,
                        backgroundColor = AccentAmber,
                        contentPadding = PaddingValues(12.dp)
                    ) {
                        Text(
                            text = "Allow 'Install unknown apps' in the next screen, then return here to finish installing v${release.versionName}.",
                            style = NeoTextStyles.Subtitle.copy(fontWeight = FontWeight.SemiBold),
                            color = NeoInkDark
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
            is UpdateDownloadState.Error -> {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Error: ${st.message}",
                    style = NeoTextStyles.Subtitle,
                    color = colors.error
                )
            }
            UpdateDownloadState.Idle -> Unit
        }

        Spacer(modifier = Modifier.height(16.dp))

        when (val st = downloadState) {
            is UpdateDownloadState.Downloading -> {
                NeoSecondaryButton(
                    text = "Cancel Download",
                    leadingIcon = Icons.Default.Close,
                    backgroundColor = colors.error,
                    textColor = NeoInkDark,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        downloadJob?.cancel()
                        downloadState = UpdateDownloadState.Idle
                        showSnackbar("Update download cancelled")
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cancel_update_download_button")
                )
            }
            is UpdateDownloadState.ReadyToInstall -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    NeoSecondaryButton(
                        text = "Later",
                        onClick = onDismiss,
                        backgroundColor = colors.secondaryCard,
                        modifier = Modifier.weight(1f)
                    )
                    NeoPrimaryButton(
                        text = "Install APK",
                        leadingIcon = Icons.Default.InstallMobile,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            triggerInstall(st.apkFile)
                        },
                        modifier = Modifier
                            .weight(1.4f)
                            .testTag("install_downloaded_apk_button")
                    )
                }
            }
            else -> {
                NeoPrimaryButton(
                    text = if (st is UpdateDownloadState.Error) "Retry Download" else "Download & Install",
                    leadingIcon = Icons.Default.Download,
                    showChevron = true,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        startDownload()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("download_update_button")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    NeoSecondaryButton(
                        text = "Skip v${release.versionName}",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSkipVersion(release.versionName)
                        },
                        backgroundColor = colors.secondaryCard,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("skip_update_version_button")
                    )
                    NeoSecondaryButton(
                        text = "Later",
                        onClick = onDismiss,
                        backgroundColor = colors.card,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dismiss_update_dialog_button")
                    )
                }
            }
        }
    }
}

/**
 * Formatted Markdown changelog modal shown from Settings -> About -> What's New.
 */
@Composable
fun WhatsNewChangelogDialog(
    versionName: String,
    markdownNotes: String,
    onDismiss: () -> Unit
) {
    val colors = NeoTheme.colors
    NeoDialogContainer(
        onDismissRequest = onDismiss,
        title = "What's New in v$versionName",
        badgeText = "CHANGELOG",
        icon = Icons.Default.NewReleases
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 320.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.secondaryCard)
                .border(2.dp, colors.border, RoundedCornerShape(14.dp))
                .padding(12.dp)
        ) {
            MarkdownChangelogContent(
                markdown = markdownNotes,
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        NeoPrimaryButton(
            text = "Close",
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("close_whats_new_button")
        )
    }
}

/**
 * Lightweight, allocation-conscious Markdown renderer supporting headings (## / ###),
 * bullet points (- / * / •), and inline **bold** spans in Neo-Brutalist typography.
 */
@Composable
fun MarkdownChangelogContent(
    markdown: String,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val lines = remember(markdown) {
        markdown.lines().map { it.trim() }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        lines.forEach { line ->
            when {
                line.isBlank() -> {
                    Spacer(modifier = Modifier.height(2.dp))
                }
                line.startsWith("### ") -> {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = line.removePrefix("### ").uppercase(),
                        style = NeoTextStyles.MonoSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        ),
                        color = colors.accent
                    )
                }
                line.startsWith("## ") -> {
                    Text(
                        text = line.removePrefix("## "),
                        style = NeoTextStyles.CardTitle.copy(fontSize = 15.sp),
                        color = colors.textPrimary
                    )
                }
                line.startsWith("# ") -> {
                    Text(
                        text = line.removePrefix("# "),
                        style = NeoTextStyles.CardTitle.copy(fontSize = 16.sp),
                        color = colors.textPrimary
                    )
                }
                line.startsWith("- ") || line.startsWith("* ") || line.startsWith("• ") -> {
                    val body = line.drop(2).trim()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "▸",
                            style = NeoTextStyles.MonoSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.accent
                        )
                        Text(
                            text = parseInlineBold(body),
                            style = NeoTextStyles.Subtitle.copy(fontSize = 12.5.sp, lineHeight = 18.sp),
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                else -> {
                    Text(
                        text = parseInlineBold(line),
                        style = NeoTextStyles.Subtitle.copy(fontSize = 12.5.sp, lineHeight = 18.sp),
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}

private fun parseInlineBold(text: String): AnnotatedString {
    if (!text.contains("**")) return AnnotatedString(text)
    return buildAnnotatedString {
        var idx = 0
        while (idx < text.length) {
            val start = text.indexOf("**", idx)
            if (start == -1) {
                append(text.substring(idx))
                break
            }
            if (start > idx) {
                append(text.substring(idx, start))
            }
            val end = text.indexOf("**", start + 2)
            if (end == -1) {
                append(text.substring(start))
                break
            }
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                append(text.substring(start + 2, end))
            }
            idx = end + 2
        }
    }
}
