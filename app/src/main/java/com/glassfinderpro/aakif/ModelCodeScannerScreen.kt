package com.glassfinderpro.aakif

import androidx.compose.runtime.Composable

/**
 * Compatibility entry point that launches the unified Smart Scanner Studio
 * directly in Hardware Model Code OCR mode.
 */
@Composable
fun ModelCodeScannerScreen(
    defaultFlashlight: Boolean = false,
    hapticFeedbackEnabled: Boolean = true,
    recentScans: List<ScanHistoryRecord> = emptyList(),
    onSaveScanRecord: (ScanHistoryRecord) -> Unit = {},
    onLaunchGoogleLens: () -> Unit = {},
    onSearchModel: (String) -> Unit,
    showSnackbar: (String) -> Unit,
    onBackClick: () -> Unit
) {
    SmartScannerScreen(
        initialMode = SmartScannerMode.MODEL_CODE,
        defaultFlashlight = defaultFlashlight,
        hapticFeedbackEnabled = hapticFeedbackEnabled,
        autoSearchAfterScan = false,
        saveScanHistory = true,
        recentScans = recentScans,
        onSaveScanRecord = onSaveScanRecord,
        onSearchModel = onSearchModel,
        onLaunchGoogleLens = onLaunchGoogleLens,
        showSnackbar = showSnackbar,
        onDismiss = onBackClick
    )
}
