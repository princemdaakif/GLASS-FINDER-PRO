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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassfinderpro.aakif.ui.*
import com.glassfinderpro.aakif.ui.theme.AccentAmber
import com.glassfinderpro.aakif.ui.theme.AccentEmerald
import com.glassfinderpro.aakif.ui.theme.NeoTextStyles
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

/**
 * Professional Material 3 in-app auto-updater dialog with:
 * - Sanitized GitHub commit changelog (no SHA-256 hash clutter)
 * - Android 8+ "Install unknown apps" permission check BEFORE downloading with ON_RESUME auto-start
 * - Live segmented APK download progress bar
 * - Immediate automatic installation at 100% download via PackageInstaller.Session (no second tap)
 * - Guided recovery UI for signature conflicts (Open Backup Settings + Uninstall Old Build)
 */
@Composable
fun AppUpdateDialog(
    release: AppReleaseInfo,
    onDismiss: () -> Unit,
    showSnackbar: (String) -> Unit,
    onOpenBackupSettings: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = NeoTheme.colors

    val installState by AppUpdateManager.installState.collectAsStateWithLifecycle()

    var downloadState by remember { mutableStateOf<UpdateDownloadState>(UpdateDownloadState.Idle) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    var installJob by remember { mutableStateOf<Job?>(null) }
    var downloadedApkFile by remember { mutableStateOf<File?>(null) }
    var waitingForInstallPermission by remember { mutableStateOf(false) }
    var permissionDeniedHint by remember { mutableStateOf(false) }

    // Ensure clean install state when opening/closing the dialog for a release
    DisposableEffect(release.versionName) {
        AppUpdateManager.resetInstallState()
        onDispose {
            downloadJob?.cancel()
            installJob?.cancel()
            AppUpdateManager.resetInstallState()
        }
    }

    fun startAutomaticInstall(apkFile: File) {
        installJob?.cancel()
        installJob = scope.launch {
            AppUpdateManager.installApkAutomatically(
                context = context,
                apkFile = apkFile,
                versionName = release.versionName
            )
        }
    }

    fun startDownloadAndAutoInstall() {
        downloadJob?.cancel()
        installJob?.cancel()
        permissionDeniedHint = false
        AppUpdateManager.resetInstallState()

        downloadJob = scope.launch {
            val res = AppUpdateManager.downloadApk(context, release) { st ->
                downloadState = st
            }
            res.onSuccess { file ->
                downloadedApkFile = file
                startAutomaticInstall(file)
            }
        }
    }

    fun resumeAfterPermissionSettings() {
        if (!waitingForInstallPermission) return
        waitingForInstallPermission = false
        if (AppUpdateManager.canInstallUnknownApps(context)) {
            permissionDeniedHint = false
            val existingFile = downloadedApkFile
            if (existingFile != null && existingFile.exists() && existingFile.length() > 0L) {
                startAutomaticInstall(existingFile)
            } else {
                startDownloadAndAutoInstall()
            }
        } else {
            permissionDeniedHint = true
        }
    }

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        resumeAfterPermissionSettings()
    }

    // Automatically resume downloading/installing when the user returns from Android Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && waitingForInstallPermission) {
                resumeAfterPermissionSettings()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    fun requestPermissionThenStartUpdate() {
        if (AppUpdateManager.canInstallUnknownApps(context)) {
            val existingFile = downloadedApkFile
            if (existingFile != null && existingFile.exists() && existingFile.length() > 0L &&
                (installState is InstallState.Failed || installState is InstallState.PendingUserConfirmation)
            ) {
                startAutomaticInstall(existingFile)
            } else {
                startDownloadAndAutoInstall()
            }
        } else {
            permissionDeniedHint = false
            waitingForInstallPermission = true
            try {
                unknownSourcesLauncher.launch(AppUpdateManager.createUnknownAppSourcesIntent(context))
            } catch (_: Exception) {
                waitingForInstallPermission = false
                permissionDeniedHint = true
                showSnackbar("Enable 'Install unknown apps' for Glass Finder in Android Settings")
            }
        }
    }

    val isDownloading = downloadState is UpdateDownloadState.Downloading
    val isInstalling = installState is InstallState.Installing
    val isBusy = isDownloading || isInstalling

    val sanitizedChangelog = remember(release.changelog) {
        AppUpdateManager.sanitizeReleaseChangelog(release.changelog)
    }

    NeoDialogContainer(
        onDismissRequest = {
            if (!isBusy) onDismiss()
        },
        title = "New Update Available",
        badgeText = "v${BuildConfig.VERSION_NAME} → v${release.versionName}",
        icon = Icons.Default.SystemUpdate,
        dismissOnBackPress = !isBusy,
        dismissOnClickOutside = !isBusy
    ) {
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
            text = "What's New",
            style = NeoTextStyles.MonoSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp),
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 76.dp, max = 210.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.secondaryCard)
                .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            MarkdownChangelogContent(
                markdown = sanitizedChangelog,
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            )
        }

        if (permissionDeniedHint && !isBusy && installState is InstallState.Idle) {
            Spacer(modifier = Modifier.height(12.dp))
            NeoCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 12.dp,
                backgroundColor = AccentAmber.copy(alpha = 0.14f),
                borderColor = AccentAmber.copy(alpha = 0.55f),
                contentPadding = PaddingValues(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Default.SecurityUpdateWarning,
                        contentDescription = "Install permission required",
                        tint = AccentAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Allow 'Install unknown apps' for Glass Finder in Android Settings, then tap Update Now to download and install automatically.",
                        style = NeoTextStyles.Subtitle.copy(fontSize = 12.sp, lineHeight = 17.sp),
                        color = colors.textPrimary
                    )
                }
            }
        }

        // Download progress / download error area (shown while downloading or failed before install)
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
                        text = "Downloading APK · $pct%",
                        style = NeoTextStyles.MonoSmall.copy(fontWeight = FontWeight.SemiBold),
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
                    segmentHeight = 10.dp
                )
            }
            is UpdateDownloadState.Error -> {
                Spacer(modifier = Modifier.height(12.dp))
                NeoCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 12.dp,
                    backgroundColor = colors.error.copy(alpha = 0.12f),
                    borderColor = colors.error.copy(alpha = 0.45f),
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Text(
                        text = "Download failed: ${st.message}",
                        style = NeoTextStyles.Subtitle.copy(fontSize = 12.5.sp),
                        color = colors.error
                    )
                }
            }
            else -> Unit
        }

        // Automatic PackageInstaller session status area
        when (val ist = installState) {
            is InstallState.Installing -> {
                Spacer(modifier = Modifier.height(14.dp))
                NeoCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 12.dp,
                    backgroundColor = colors.accentContainer,
                    borderColor = colors.accent.copy(alpha = 0.45f),
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.5.dp,
                            color = colors.accent
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Installing update automatically...",
                                style = NeoTextStyles.Subtitle.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Committing Glass Finder v${ist.versionName}",
                                style = NeoTextStyles.MonoSmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }

            is InstallState.PendingUserConfirmation -> {
                Spacer(modifier = Modifier.height(14.dp))
                NeoCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 12.dp,
                    backgroundColor = colors.accentContainer,
                    borderColor = colors.accent.copy(alpha = 0.45f),
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.5.dp,
                            color = colors.accent
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Opening system installer confirmation...",
                                style = NeoTextStyles.Subtitle.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Confirm the Android prompt to finish installing v${ist.versionName}.",
                                style = NeoTextStyles.Subtitle.copy(fontSize = 12.sp),
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }

            is InstallState.Success -> {
                Spacer(modifier = Modifier.height(14.dp))
                NeoCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 12.dp,
                    backgroundColor = AccentEmerald.copy(alpha = 0.14f),
                    borderColor = AccentEmerald.copy(alpha = 0.5f),
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Update installed",
                            tint = AccentEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Glass Finder v${ist.versionName} installed successfully!",
                            style = NeoTextStyles.Subtitle.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary
                        )
                    }
                }
            }

            is InstallState.SignatureConflict -> {
                Spacer(modifier = Modifier.height(14.dp))
                NeoCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 12.dp,
                    backgroundColor = AccentAmber.copy(alpha = 0.15f),
                    borderColor = AccentAmber.copy(alpha = 0.6f),
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = "Signature conflict",
                                tint = AccentAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Existing Build Signature Mismatch",
                                style = NeoTextStyles.Subtitle.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary
                            )
                        }
                        Text(
                            text = "This update is signed with a new release certificate that differs from the older version on your phone. Export your settings in Settings → Backup, uninstall the old build once, and install this update — all future updates will install automatically.",
                            style = NeoTextStyles.Subtitle.copy(fontSize = 12.sp, lineHeight = 17.sp),
                            color = colors.textPrimary
                        )
                    }
                }
            }

            is InstallState.Failed -> {
                Spacer(modifier = Modifier.height(14.dp))
                NeoCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 12.dp,
                    backgroundColor = colors.error.copy(alpha = 0.12f),
                    borderColor = colors.error.copy(alpha = 0.45f),
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = "Install failed",
                            tint = colors.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = ist.message,
                            style = NeoTextStyles.Subtitle.copy(fontSize = 12.sp, lineHeight = 17.sp),
                            color = colors.error
                        )
                    }
                }
            }

            InstallState.Idle -> Unit
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Action buttons driven by combined download + PackageInstaller state
        when {
            isDownloading -> {
                NeoSecondaryButton(
                    text = "Cancel Download",
                    leadingIcon = Icons.Default.Close,
                    backgroundColor = colors.error,
                    textColor = Color.White,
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

            installState is InstallState.Installing -> {
                // Non-interactive status footer while PackageInstaller session streams & commits
                NeoSecondaryButton(
                    text = "Installing v${release.versionName}...",
                    leadingIcon = Icons.Default.InstallMobile,
                    backgroundColor = colors.secondaryCard,
                    textColor = colors.textSecondary,
                    onClick = {},
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("installing_update_status_button")
                )
            }

            installState is InstallState.Success -> {
                NeoPrimaryButton(
                    text = "Close",
                    leadingIcon = Icons.Default.Check,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("close_update_success_button")
                )
            }

            installState is InstallState.SignatureConflict -> {
                if (onOpenBackupSettings != null) {
                    NeoPrimaryButton(
                        text = "Open Backup Settings",
                        leadingIcon = Icons.Default.Backup,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenBackupSettings()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("conflict_open_backup_button")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }
                NeoSecondaryButton(
                    text = "Uninstall Old Build",
                    leadingIcon = Icons.Default.DeleteForever,
                    backgroundColor = colors.error,
                    textColor = Color.White,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        try {
                            context.startActivity(AppUpdateManager.createUninstallCurrentAppIntent(context))
                        } catch (_: Exception) {
                            showSnackbar("Uninstall Glass Finder from Android Settings → Apps")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("conflict_uninstall_old_build_button")
                )
                Spacer(modifier = Modifier.height(10.dp))
                NeoSecondaryButton(
                    text = "Later",
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDismiss()
                    },
                    backgroundColor = colors.secondaryCard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dismiss_update_dialog_button")
                )
            }

            installState is InstallState.Failed || installState is InstallState.PendingUserConfirmation -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    NeoSecondaryButton(
                        text = "Later",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDismiss()
                        },
                        backgroundColor = colors.secondaryCard,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dismiss_update_dialog_button")
                    )
                    NeoPrimaryButton(
                        text = "Retry Install",
                        leadingIcon = Icons.Default.Refresh,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            requestPermissionThenStartUpdate()
                        },
                        modifier = Modifier
                            .weight(1.4f)
                            .testTag("retry_install_update_button")
                    )
                }
            }

            else -> {
                val primaryLabel = when {
                    downloadState is UpdateDownloadState.Error -> "Retry Update"
                    permissionDeniedHint -> "Grant & Update Now"
                    else -> "Update Now"
                }
                NeoPrimaryButton(
                    text = primaryLabel,
                    leadingIcon = Icons.Default.SystemUpdate,
                    showChevron = true,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        requestPermissionThenStartUpdate()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("download_update_button")
                )
                Spacer(modifier = Modifier.height(10.dp))
                NeoSecondaryButton(
                    text = "Later",
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDismiss()
                    },
                    backgroundColor = colors.secondaryCard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dismiss_update_dialog_button")
                )
            }
        }
    }
}

/**
 * Formatted Markdown changelog modal shown from Settings -> About -> What's New / View Latest Log.
 */
@Composable
fun WhatsNewChangelogDialog(
    versionName: String,
    markdownNotes: String,
    onDismiss: () -> Unit
) {
    val colors = NeoTheme.colors
    val cleanNotes = remember(markdownNotes) {
        AppUpdateManager.sanitizeReleaseChangelog(markdownNotes)
    }

    NeoDialogContainer(
        onDismissRequest = onDismiss,
        title = "What's New in v$versionName",
        badgeText = "Update Log",
        icon = Icons.Default.NewReleases
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 320.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.secondaryCard)
                .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            MarkdownChangelogContent(
                markdown = cleanNotes,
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
 * Lightweight Markdown renderer supporting headings (## / ###),
 * bullet points (- / * / •), and inline **bold** spans.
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
                        text = line.removePrefix("### "),
                        style = NeoTextStyles.MonoSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.4.sp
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
                            text = "•",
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
