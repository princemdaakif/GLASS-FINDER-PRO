package com.glassfinderpro.aakif

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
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
import com.glassfinderpro.aakif.ui.theme.NeoDimens
import com.glassfinderpro.aakif.ui.theme.NeoTextStyles
import com.glassfinderpro.aakif.ui.theme.NeoTheme

/**
 * Sleek, non-intrusive top status pill displayed on the main screen whenever a background
 * update is downloading or installing (e.g. "Downloading v3.6.12 • 48%" -> "Installing update...").
 * Tapping opens the full UpdateDialog without interrupting the background download.
 */
@Composable
fun BackgroundUpdateStatusBanner(
    visible: Boolean,
    release: AppReleaseInfo?,
    downloadState: UpdateDownloadState,
    installState: InstallState,
    onExpandClick: () -> Unit,
    onCancelClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val versionLabel = release?.versionName ?: BuildConfig.VERSION_NAME

    val (headline, progressFraction, isIndeterminate, isError) = when {
        installState is InstallState.Verifying -> {
            QuadState("Verifying v$versionLabel signature...", null, true, false)
        }
        installState is InstallState.ReadyForBackgroundInstall -> {
            QuadState("Update v$versionLabel ready • Installs in background", null, false, false)
        }
        installState is InstallState.Installing -> {
            QuadState("Installing v$versionLabel...", null, true, false)
        }
        installState is InstallState.PendingUserConfirmation ||
            installState is InstallState.PendingLegacyOneTap -> {
            QuadState("Update ready, tap to install v$versionLabel", null, false, false)
        }
        installState is InstallState.Cancelled -> {
            QuadState("Update cancelled • Tap to install v$versionLabel", null, false, true)
        }
        installState is InstallState.SignatureConflict -> {
            QuadState("Update needs one-time signature fix • Tap", null, false, true)
        }
        installState is InstallState.Failed -> {
            QuadState("Update install failed • Tap for details", null, false, true)
        }
        downloadState is UpdateDownloadState.Downloading -> {
            val pct = (downloadState.progress * 100f).toInt().coerceIn(0, 100)
            val prefix = if (downloadState.resumedFromBytes > 0L) "Resuming" else "Downloading"
            val text = if (downloadState.totalBytes > 0L) {
                "$prefix v$versionLabel • $pct%"
            } else {
                "$prefix v$versionLabel..."
            }
            QuadState(text, downloadState.progress, downloadState.totalBytes <= 0L, false)
        }
        downloadState is UpdateDownloadState.Error -> {
            QuadState("Download paused • Tap to resume", null, false, true)
        }
        else -> QuadState("", null, false, false)
    }

    AnimatedVisibility(
        visible = visible && headline.isNotBlank(),
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier
    ) {
        Surface(
            onClick = onExpandClick,
            shape = RoundedCornerShape(12.dp),
            color = if (isError) colors.error.copy(alpha = 0.14f) else colors.accentContainer,
            border = BorderStroke(
                1.dp,
                if (isError) colors.error.copy(alpha = 0.45f) else colors.accent.copy(alpha = 0.4f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NeoDimens.ScreenPadding, vertical = 6.dp)
                .testTag("background_update_status_banner")
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when {
                        isError -> {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = "Update status warning",
                                tint = colors.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        isIndeterminate || progressFraction != null -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = colors.accent
                            )
                        }
                        else -> {
                            Icon(
                                imageVector = Icons.Default.SystemUpdate,
                                contentDescription = "Update ready",
                                tint = colors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Text(
                        text = headline,
                        style = NeoTextStyles.MonoSmall.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (isError) colors.error else colors.onAccentContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (downloadState is UpdateDownloadState.Downloading) {
                        NeoIconButton(
                            icon = Icons.Default.Close,
                            contentDescription = "Cancel background download",
                            onClick = onCancelClick,
                            size = 28.dp,
                            iconSize = 15.dp,
                            modifier = Modifier.testTag("background_update_cancel_button")
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = "Open update details",
                            tint = if (isError) colors.error else colors.onAccentContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (progressFraction != null || isIndeterminate) {
                    Spacer(modifier = Modifier.height(6.dp))
                    if (isIndeterminate) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = colors.accent,
                            trackColor = colors.border
                        )
                    } else {
                        LinearProgressIndicator(
                            progress = { (progressFraction ?: 0f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = colors.accent,
                            trackColor = colors.border
                        )
                    }
                }
            }
        }
    }
}

private data class QuadState(
    val headline: String,
    val progress: Float?,
    val isIndeterminate: Boolean,
    val isError: Boolean
)

/**
 * Professional Material 3 in-app auto-updater dialog backed by AppUpdateManager's
 * application-scoped singleton CoroutineScope:
 * - Minimizing or dismissing the dialog NEVER cancels an active background download or install.
 * - Launches Android 12+ confirmation intents and Android 11- one-tap installs directly from the
 *   foreground Activity via ActivityResultLauncher so BAL never blocks them and returning from
 *   the system sheet always reports the real Success, Cancelled, or Error status.
 */
@Composable
fun AppUpdateDialog(
    release: AppReleaseInfo,
    onDismiss: () -> Unit,
    showSnackbar: (String) -> Unit,
    onMinimizeToBackground: (() -> Unit)? = null,
    onOpenBackupSettings: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = NeoTheme.colors

    val activeRelease by AppUpdateManager.activeRelease.collectAsStateWithLifecycle()
    val rawDownloadState by AppUpdateManager.downloadState.collectAsStateWithLifecycle()
    val rawInstallState by AppUpdateManager.installState.collectAsStateWithLifecycle()

    // Scope visible progress to this release (or active release if same version)
    val isForThisRelease = activeRelease == null || activeRelease?.versionName == release.versionName
    val downloadState = if (isForThisRelease) rawDownloadState else UpdateDownloadState.Idle
    val installState = if (isForThisRelease) rawInstallState else InstallState.Idle

    var waitingForInstallPermission by remember { mutableStateOf(false) }
    var permissionDeniedHint by remember { mutableStateOf(false) }
    var launchedConfirmSessionId by remember { mutableIntStateOf(Int.MIN_VALUE) }
    var launchedLegacyApkPath by remember { mutableStateOf<String?>(null) }

    // Track dialog visibility so UpdateInstallReceiver knows whether to post fallback notification
    DisposableEffect(Unit) {
        AppUpdateManager.setUpdateDialogVisible(true)
        onDispose {
            AppUpdateManager.setUpdateDialogVisible(false)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Non-blocking: download & install continue regardless of notification permission
    }

    // Launches Android 12+ STATUS_PENDING_USER_ACTION confirmIntent directly from foreground Activity
    val confirmInstallLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val current = AppUpdateManager.installState.value
        if (current is InstallState.PendingUserConfirmation) {
            AppUpdateManager.reconcileAfterConfirmationReturned(
                context = context,
                expectedSessionId = current.sessionId,
                versionName = current.versionName
            )
        }
    }

    // Launches Android 11-and-lower normal one-tap install directly from foreground Activity
    val legacyOneTapLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val current = AppUpdateManager.installState.value
        if (current is InstallState.PendingLegacyOneTap) {
            AppUpdateManager.reconcileLegacyOneTapReturned(
                context = context,
                versionName = current.versionName
            )
        }
    }

    fun launchConfirmIntentNow(pending: InstallState.PendingUserConfirmation) {
        val confirm = pending.confirmIntent
        if (confirm == null) {
            AppUpdateManager.retryInstallOrDownload(context, release, forceRetry = true)
            return
        }
        try {
            // Strip FLAG_ACTIVITY_NEW_TASK so ActivityResultLauncher receives the return callback cleanly
            val foregroundIntent = android.content.Intent(confirm).apply {
                flags = flags and android.content.Intent.FLAG_ACTIVITY_NEW_TASK.inv()
            }
            confirmInstallLauncher.launch(foregroundIntent)
        } catch (e: Exception) {
            AppUpdateManager.showTapToInstallNotification(
                context = context,
                versionName = pending.versionName,
                apkPath = pending.apkPath
            )
            AppUpdateManager.reportInstallFailure(
                context,
                e.localizedMessage ?: "Unable to open Android installer confirmation."
            )
        }
    }

    fun launchLegacyOneTapNow(pending: InstallState.PendingLegacyOneTap) {
        val intent = AppUpdateManager.createLegacyOneTapInstallIntent(context, pending.apkFile)
        if (intent == null) {
            AppUpdateManager.reportInstallFailure(
                context,
                "Unable to open Android package installer."
            )
            return
        }
        try {
            legacyOneTapLauncher.launch(intent)
        } catch (e: Exception) {
            AppUpdateManager.reportInstallFailure(
                context,
                e.localizedMessage ?: "Unable to open Android package installer."
            )
        }
    }

    // Automatically open confirmation prompt once when PackageInstaller requests user action
    LaunchedEffect(installState) {
        when (val ist = installState) {
            is InstallState.PendingUserConfirmation -> {
                if (launchedConfirmSessionId != ist.sessionId) {
                    launchedConfirmSessionId = ist.sessionId
                    launchConfirmIntentNow(ist)
                }
            }
            is InstallState.PendingLegacyOneTap -> {
                if (launchedLegacyApkPath != ist.apkFile.absolutePath) {
                    launchedLegacyApkPath = ist.apkFile.absolutePath
                    launchLegacyOneTapNow(ist)
                }
            }
            else -> {
                launchedConfirmSessionId = Int.MIN_VALUE
                launchedLegacyApkPath = null
            }
        }
    }

    fun maybeRequestPostNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !AppUpdateManager.canPostNotifications(context)
        ) {
            try {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } catch (_: Exception) {}
        }
    }

    fun startForegroundDownloadAndInstall() {
        permissionDeniedHint = false
        AppUpdateManager.startBackgroundDownloadAndInstall(
            context = context,
            release = release,
            minimized = false,
            deferInstallUntilBackground = false
        )
    }

    fun resumeAfterPermissionSettings() {
        if (!waitingForInstallPermission) return
        waitingForInstallPermission = false
        if (AppUpdateManager.canInstallUnknownApps(context)) {
            permissionDeniedHint = false
            AppUpdateManager.retryInstallOrDownload(context, release, forceRetry = true)
        } else {
            permissionDeniedHint = true
        }
    }

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        resumeAfterPermissionSettings()
    }

    // Automatically begin downloading & installing on ON_RESUME once permission is granted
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
            when (val ist = installState) {
                is InstallState.PendingUserConfirmation -> {
                    launchConfirmIntentNow(ist)
                }
                is InstallState.PendingLegacyOneTap -> {
                    launchLegacyOneTapNow(ist)
                }
                is InstallState.ReadyForBackgroundInstall,
                is InstallState.Cancelled,
                is InstallState.Failed -> {
                    AppUpdateManager.retryInstallOrDownload(context, release, forceRetry = true)
                }
                else -> {
                    startForegroundDownloadAndInstall()
                }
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
    val isVerifying = installState is InstallState.Verifying
    val isInstalling = installState is InstallState.Installing
    val isBusy = isDownloading || isVerifying || isInstalling

    val sanitizedChangelog = remember(release.changelog) {
        AppUpdateManager.sanitizeReleaseChangelog(release.changelog)
    }

    fun handleMinimize() {
        maybeRequestPostNotifications()
        AppUpdateManager.minimizeToBackground()
        if (onMinimizeToBackground != null) {
            onMinimizeToBackground()
        } else {
            onDismiss()
        }
        showSnackbar("Updating Glass Finder v${release.versionName} in background...")
    }

    NeoDialogContainer(
        onDismissRequest = {
            if (isBusy) {
                handleMinimize()
            } else {
                onDismiss()
            }
        },
        title = "New Update Available",
        badgeText = "v${BuildConfig.VERSION_NAME} → v${release.versionName}",
        icon = Icons.Default.SystemUpdate,
        dismissOnBackPress = true,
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
                        text = "Allow 'Install unknown apps' for Glass Finder in Android Settings — download & install will start automatically when you return.",
                        style = NeoTextStyles.Subtitle.copy(fontSize = 12.sp, lineHeight = 17.sp),
                        color = colors.textPrimary
                    )
                }
            }
        }

        // Download progress / download error area
        when (val st = downloadState) {
            is UpdateDownloadState.Downloading -> {
                val pct = (st.progress * 100f).toInt().coerceIn(0, 100)
                val filledSegments = (st.progress * 10f).toInt().coerceIn(1, 10)
                val label = if (st.resumedFromBytes > 0L) "Resuming APK · $pct%" else "Downloading APK · $pct%"
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = label,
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
                        text = "Download paused: ${st.message}",
                        style = NeoTextStyles.Subtitle.copy(fontSize = 12.5.sp),
                        color = colors.error
                    )
                }
            }
            else -> Unit
        }

        // PackageInstaller / verification / real install status area
        when (val ist = installState) {
            is InstallState.Verifying -> {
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
                                text = "Verifying update package...",
                                style = NeoTextStyles.Subtitle.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Checking package name, version & signing certificate",
                                style = NeoTextStyles.MonoSmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }

            is InstallState.ReadyForBackgroundInstall -> {
                Spacer(modifier = Modifier.height(14.dp))
                NeoCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 12.dp,
                    backgroundColor = AccentEmerald.copy(alpha = 0.12f),
                    borderColor = AccentEmerald.copy(alpha = 0.45f),
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Verified,
                            contentDescription = "Update verified",
                            tint = AccentEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Update v${ist.versionName} verified & ready",
                                style = NeoTextStyles.Subtitle.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    "Installs automatically when you leave the app, or tap Install Now."
                                } else {
                                    "Tap Install Now to finish updating with one tap."
                                },
                                style = NeoTextStyles.Subtitle.copy(fontSize = 12.sp),
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }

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
                                text = "Installing update...",
                                style = NeoTextStyles.Subtitle.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Applying verified Glass Finder v${ist.versionName}",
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
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.TouchApp,
                            contentDescription = "Confirmation required",
                            tint = colors.accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Update ready, tap to install",
                                style = NeoTextStyles.Subtitle.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Confirm the Android prompt to install v${ist.versionName}.",
                                style = NeoTextStyles.Subtitle.copy(fontSize = 12.sp),
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }

            is InstallState.PendingLegacyOneTap -> {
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
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.TouchApp,
                            contentDescription = "One-tap install",
                            tint = colors.accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Update ready, tap to install",
                                style = NeoTextStyles.Subtitle.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Tap Install in Android's installer to update to v${ist.versionName}.",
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
                            text = "Updated to version ${ist.versionName}",
                            style = NeoTextStyles.Subtitle.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary
                        )
                    }
                }
            }

            is InstallState.Cancelled -> {
                Spacer(modifier = Modifier.height(14.dp))
                NeoCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 12.dp,
                    backgroundColor = AccentAmber.copy(alpha = 0.14f),
                    borderColor = AccentAmber.copy(alpha = 0.55f),
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Cancel,
                            contentDescription = "Installation cancelled",
                            tint = AccentAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Installation Cancelled",
                                style = NeoTextStyles.Subtitle.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary
                            )
                            Text(
                                text = ist.message,
                                style = NeoTextStyles.Subtitle.copy(fontSize = 12.sp, lineHeight = 17.sp),
                                color = colors.textSecondary
                            )
                        }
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
                            text = "This update is signed with a different certificate than the build on your phone. Export your settings in Settings → Backup, uninstall the old build once, and install this update — all future updates will install automatically.",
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

        // Action buttons driven by real download + verification + PackageInstaller state
        when {
            isDownloading -> {
                NeoPrimaryButton(
                    text = "Minimize to Background",
                    leadingIcon = Icons.Default.OpenInNewOff,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        handleMinimize()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("minimize_update_download_button")
                )
                Spacer(modifier = Modifier.height(10.dp))
                NeoSecondaryButton(
                    text = "Cancel Download",
                    leadingIcon = Icons.Default.Close,
                    backgroundColor = colors.error,
                    textColor = Color.White,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        AppUpdateManager.cancelActiveUpdate(context)
                        showSnackbar("Update download cancelled")
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cancel_update_download_button")
                )
            }

            isVerifying || isInstalling -> {
                NeoPrimaryButton(
                    text = "Minimize to Background",
                    leadingIcon = Icons.Default.OpenInNewOff,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        handleMinimize()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("minimize_installing_update_button")
                )
            }

            installState is InstallState.Success -> {
                NeoPrimaryButton(
                    text = "Close",
                    leadingIcon = Icons.Default.Check,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        AppUpdateManager.clearCompletedOrErrorStateIfIdle()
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
                        AppUpdateManager.clearCompletedOrErrorStateIfIdle()
                        onDismiss()
                    },
                    backgroundColor = colors.secondaryCard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dismiss_update_dialog_button")
                )
            }

            installState is InstallState.PendingUserConfirmation ||
                installState is InstallState.PendingLegacyOneTap -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    NeoSecondaryButton(
                        text = "Later",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            AppUpdateManager.clearCompletedOrErrorStateIfIdle()
                            onDismiss()
                        },
                        backgroundColor = colors.secondaryCard,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dismiss_update_dialog_button")
                    )
                    NeoPrimaryButton(
                        text = "Confirm Install",
                        leadingIcon = Icons.Default.SystemUpdate,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            requestPermissionThenStartUpdate()
                        },
                        modifier = Modifier
                            .weight(1.4f)
                            .testTag("confirm_install_update_button")
                    )
                }
            }

            installState is InstallState.ReadyForBackgroundInstall -> {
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
                        text = "Install Now",
                        leadingIcon = Icons.Default.SystemUpdate,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            requestPermissionThenStartUpdate()
                        },
                        modifier = Modifier
                            .weight(1.4f)
                            .testTag("install_ready_update_button")
                    )
                }
            }

            installState is InstallState.Cancelled -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    NeoSecondaryButton(
                        text = "Later",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            AppUpdateManager.clearCompletedOrErrorStateIfIdle()
                            onDismiss()
                        },
                        backgroundColor = colors.secondaryCard,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dismiss_update_dialog_button")
                    )
                    NeoPrimaryButton(
                        text = "Install Again",
                        leadingIcon = Icons.Default.SystemUpdate,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            requestPermissionThenStartUpdate()
                        },
                        modifier = Modifier
                            .weight(1.4f)
                            .testTag("install_again_update_button")
                    )
                }
            }

            installState is InstallState.Failed -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    NeoSecondaryButton(
                        text = "Later",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            AppUpdateManager.clearCompletedOrErrorStateIfIdle()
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
                    downloadState is UpdateDownloadState.Error -> "Resume Update"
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
                        AppUpdateManager.clearCompletedOrErrorStateIfIdle()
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
