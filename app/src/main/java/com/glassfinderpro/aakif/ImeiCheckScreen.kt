package com.glassfinderpro.aakif

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.glassfinderpro.aakif.ui.PremiumGradientCard
import com.glassfinderpro.aakif.ui.theme.InterFontFamily
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun imeiTextStyle(
    sizeSp: Float,
    weight: FontWeight = FontWeight.Normal,
    color: Color = Color.Unspecified,
    tabular: Boolean = false
) = TextStyle(
    fontFamily = InterFontFamily,
    fontSize = sizeSp.sp,
    fontWeight = weight,
    color = color,
    fontFeatureSettings = if (tabular) "tnum" else null
)

@Composable
fun ImeiCheckScreen(
    isOnline: Boolean,
    showSnackbar: (String) -> Unit,
    onSearchModelInGlass: (String) -> Unit,
    onSearchModelInParts: (String) -> Unit = {},
    onSearchModelInCovers: (String) -> Unit = {},
    onBack: () -> Unit,
    bottomSafePaddingOverride: Dp? = null,
    onLaunchExternalUrl: ((Context, String) -> Boolean)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = NeoTheme.colors
    val clipboard = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()

    val imeiDao = remember(context) { AppDatabase.getDatabase(context).imeiCheckDao() }
    val savedEntries by imeiDao.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())

    var imeiInput by rememberSaveable { mutableStateOf("") }
    var showScannerDialog by remember { mutableStateOf(false) }
    var offlineErrorMessage by remember { mutableStateOf<String?>(null) }

    var showSaveDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<ImeiCheckEntity?>(null) }
    var pendingDeleteEntry by remember { mutableStateOf<ImeiCheckEntity?>(null) }
    var historySearchQuery by rememberSaveable { mutableStateOf("") }
    var previewScreenshotPath by remember { mutableStateOf<String?>(null) }

    val cleanImei = remember(imeiInput) { ImeiCandidateExtractor.sanitizeInput(imeiInput) }
    val isImeiLengthValid = cleanImei.length == 15
    val isImeiLuhnValid = remember(cleanImei) { isImeiLengthValid && isValidImei(cleanImei) }

    val filteredHistory = remember(savedEntries, historySearchQuery) {
        ImeiCandidateExtractor.filterHistory(savedEntries, historySearchQuery)
    }

    val navBottom = bottomSafePaddingOverride
        ?: WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    BackHandler {
        onBack()
    }

    fun openExternalImeiCheck() {
        val url = ImeiUrlPolicy.IMEI_INFO_HOME_URL
        if (!ImeiUrlPolicy.isAllowedHttpsUrl(url)) {
            showSnackbar("Blocked non-HTTPS link for security")
            return
        }
        val launched = onLaunchExternalUrl?.invoke(context, url) ?: openImeiInfoInBrowser(context, url)
        if (launched) {
            showSnackbar("IMEI copied. Paste it, then complete the check.")
        } else {
            showSnackbar("No browser app found to open imei.info")
        }
    }

    fun startFreeCheck() {
        focusManager.clearFocus()
        keyboard?.hide()
        if (!isImeiLengthValid) {
            showSnackbar("Enter a 15-digit IMEI number first")
            return
        }
        if (!isImeiLuhnValid) {
            showSnackbar("Invalid IMEI check digit. Please verify all 15 digits.")
            return
        }

        clipboard.setText(AnnotatedString(cleanImei))

        if (!isOnline) {
            offlineErrorMessage = "No internet connection. Connect to Wi-Fi or mobile data and tap Try again."
            showSnackbar("IMEI copied. Connect to internet to open imei.info.")
            return
        }

        offlineErrorMessage = null
        openExternalImeiCheck()
    }

    val fieldBg = if (colors.isDark && !colors.isAmoled) Color(0xFF1F2A42) else colors.secondaryCard
    val fieldBorder = if (colors.isDark && !colors.isAmoled) Color(0xFF283755) else Color.Transparent
    val tonalBtnBg = if (colors.isDark && !colors.isAmoled) Color(0xFF1F2A42) else colors.secondaryCard
    val emerald = if (colors.isDark) Color(0xFF4ADE80) else Color(0xFF15803D)

    Box(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .testTag("imei_check_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .testTag("imei_check_list"),
            contentPadding = PaddingValues(
                start = 18.dp,
                end = 18.dp,
                top = 8.dp,
                bottom = navBottom + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Card 1: Enter or scan IMEI
            item(key = "imei_input_card") {
                PremiumGradientCard(
                    cornerRadius = 26.dp,
                    contentPadding = PaddingValues(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("imei_entry_card")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(
                            text = "Enter or scan IMEI",
                            style = imeiTextStyle(18f, FontWeight.Bold, colors.textPrimary)
                        )

                        OutlinedTextField(
                            value = cleanImei,
                            onValueChange = { raw ->
                                imeiInput = ImeiCandidateExtractor.sanitizeInput(raw)
                            },
                            placeholder = {
                                Text(
                                    text = "15-digit IMEI number",
                                    style = imeiTextStyle(14.5f, color = colors.textSecondary.copy(alpha = 0.88f)),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            trailingIcon = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (cleanImei.isNotEmpty()) {
                                        IconButton(
                                            onClick = { imeiInput = "" },
                                            modifier = Modifier.testTag("imei_clear_input_btn")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Clear IMEI",
                                                tint = colors.textSecondary,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    } else {
                                        IconButton(
                                            onClick = {
                                                val clipText = clipboard.getText()?.text.orEmpty()
                                                val extracted = ImeiCandidateExtractor.extractFirstValidImei(clipText)
                                                    ?: ImeiCandidateExtractor.sanitizeInput(clipText)
                                                if (extracted.isNotEmpty()) {
                                                    imeiInput = extracted
                                                } else {
                                                    showSnackbar("No IMEI digits found in clipboard")
                                                }
                                            },
                                            modifier = Modifier.testTag("imei_paste_input_btn")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentPaste,
                                                contentDescription = "Paste IMEI",
                                                tint = colors.textSecondary,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                }
                            },
                            singleLine = true,
                            textStyle = imeiTextStyle(15.5f, FontWeight.SemiBold, colors.textPrimary, tabular = true),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { startFreeCheck() }
                            ),
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = when {
                                    isImeiLengthValid && !isImeiLuhnValid -> colors.error
                                    isImeiLuhnValid -> emerald
                                    else -> colors.accent
                                },
                                unfocusedBorderColor = when {
                                    isImeiLengthValid && !isImeiLuhnValid -> colors.error.copy(alpha = 0.7f)
                                    isImeiLuhnValid -> emerald.copy(alpha = 0.65f)
                                    else -> fieldBorder
                                },
                                focusedContainerColor = fieldBg,
                                unfocusedContainerColor = fieldBg
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .testTag("imei_number_input")
                        )

                        // Luhn & digit count status
                        if (cleanImei.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.testTag("imei_validation_status")
                            ) {
                                when {
                                    isImeiLuhnValid -> {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = emerald,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Valid 15-digit IMEI (Luhn verified)",
                                            style = imeiTextStyle(12f, FontWeight.SemiBold, emerald)
                                        )
                                    }
                                    isImeiLengthValid -> {
                                        Icon(
                                            imageVector = Icons.Rounded.ErrorOutline,
                                            contentDescription = null,
                                            tint = colors.error,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Invalid 15-digit IMEI check digit",
                                            style = imeiTextStyle(12f, FontWeight.SemiBold, colors.error)
                                        )
                                    }
                                    else -> {
                                        Text(
                                            text = "${cleanImei.length}/15 digits",
                                            style = imeiTextStyle(12f, FontWeight.Medium, colors.textSecondary, tabular = true)
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Button(
                                onClick = {
                                    focusManager.clearFocus()
                                    keyboard?.hide()
                                    showScannerDialog = true
                                },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accent,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 50.dp)
                                    .testTag("imei_scan_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.QrCodeScanner,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    text = "Scan",
                                    style = imeiTextStyle(15f, FontWeight.SemiBold, Color.White),
                                    maxLines = 1
                                )
                            }

                            Button(
                                onClick = { startFreeCheck() },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accent,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 50.dp)
                                    .testTag("imei_check_free_button")
                            ) {
                                Text(
                                    text = "Check free",
                                    style = imeiTextStyle(15f, FontWeight.SemiBold, Color.White),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Card 2: Offline notice (if needed) + Save result CTA
            item(key = "imei_save_result_card") {
                PremiumGradientCard(
                    cornerRadius = 26.dp,
                    contentPadding = PaddingValues(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("imei_save_card")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInBrowser,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Complete & save check",
                                style = imeiTextStyle(17f, FontWeight.Bold, colors.textPrimary)
                            )
                        }

                        Text(
                            text = "Tap Check free to copy your IMEI and open imei.info in your browser. When you return, tap Save result to record phone model, notes & a screenshot.",
                            style = imeiTextStyle(13f, color = colors.textSecondary)
                        )

                        if (offlineErrorMessage != null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(colors.error.copy(alpha = 0.12f))
                                    .border(1.dp, colors.error.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                                    .padding(14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WifiOff,
                                    contentDescription = null,
                                    tint = colors.error,
                                    modifier = Modifier.size(24.dp)
                                )
                                Text(
                                    text = offlineErrorMessage.orEmpty(),
                                    style = imeiTextStyle(12.5f, FontWeight.Medium, colors.textPrimary),
                                    textAlign = TextAlign.Center
                                )
                                Button(
                                    onClick = { startFreeCheck() },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.accent,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("imei_retry_button")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Try again", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        Surface(
                            onClick = {
                                focusManager.clearFocus()
                                keyboard?.hide()
                                showSaveDialog = true
                            },
                            shape = CircleShape,
                            color = tonalBtnBg,
                            border = BorderStroke(1.dp, colors.border.copy(alpha = if (colors.isDark) 0.7f else 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("imei_save_result_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                            ) {
                                Text(
                                    text = "Save result",
                                    style = imeiTextStyle(15f, FontWeight.SemiBold, colors.textPrimary),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Dial tip footer directly matching mockup
            item(key = "imei_dial_tip") {
                Text(
                    text = "Dial *#06# to see your IMEI",
                    style = imeiTextStyle(12.5f, FontWeight.Medium, colors.textSecondary),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                        .testTag("imei_dial_tip")
                )
            }

            // Searchable Local IMEI History Section
            item(key = "imei_history_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Saved IMEI results (${savedEntries.size})",
                            style = imeiTextStyle(14.5f, FontWeight.Bold, colors.textPrimary, tabular = true)
                        )
                    }

                    if (savedEntries.isNotEmpty()) {
                        OutlinedTextField(
                            value = historySearchQuery,
                            onValueChange = { historySearchQuery = it },
                            placeholder = {
                                Text(
                                    text = "Search saved IMEI, model or notes…",
                                    style = imeiTextStyle(13.5f, color = colors.textSecondary)
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = {
                                if (historySearchQuery.isNotEmpty()) {
                                    IconButton(onClick = { historySearchQuery = "" }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Clear history filter",
                                            tint = colors.textSecondary
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            textStyle = imeiTextStyle(14f, FontWeight.Medium, colors.textPrimary),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.accent,
                                unfocusedBorderColor = colors.border,
                                focusedContainerColor = colors.card,
                                unfocusedContainerColor = colors.card
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("imei_history_search_input")
                        )
                    }
                }
            }

            if (filteredHistory.isEmpty()) {
                item(key = "imei_history_empty") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.card,
                        border = BorderStroke(1.dp, colors.border.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("imei_history_empty")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkAdded,
                                contentDescription = null,
                                tint = colors.textSecondary.copy(alpha = 0.7f),
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = if (savedEntries.isEmpty()) "No saved IMEI results yet" else "No matching IMEI entries",
                                style = imeiTextStyle(14f, FontWeight.Bold, colors.textPrimary)
                            )
                            Text(
                                text = if (savedEntries.isEmpty()) {
                                    "After checking on imei.info, tap Save result to store model, notes & a screenshot on this phone."
                                } else {
                                    "Try another IMEI digit, model name, or note keyword."
                                },
                                style = imeiTextStyle(12f, color = colors.textSecondary),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(
                    items = filteredHistory,
                    key = { "imei_hist_${it.id}" },
                    contentType = { "imei_history_row" }
                ) { entry ->
                    ImeiHistoryEntryCard(
                        entry = entry,
                        onCopyImei = {
                            clipboard.setText(AnnotatedString(entry.imei))
                            showSnackbar("IMEI copied")
                        },
                        onSearchGlass = {
                            if (entry.modelName.isNotBlank()) {
                                onSearchModelInGlass(entry.modelName)
                            }
                        },
                        onSearchParts = {
                            if (entry.modelName.isNotBlank()) {
                                onSearchModelInParts(entry.modelName)
                            }
                        },
                        onSearchCovers = {
                            if (entry.modelName.isNotBlank()) {
                                onSearchModelInCovers(entry.modelName)
                            }
                        },
                        onOpenScreenshot = { path -> previewScreenshotPath = path },
                        onEdit = {
                            focusManager.clearFocus()
                            keyboard?.hide()
                            editingEntry = entry
                        },
                        onDelete = { pendingDeleteEntry = entry }
                    )
                }
            }
        }
    }

    if (showScannerDialog) {
        ImeiCameraScannerDialog(
            onImeiDetected = { validImei ->
                imeiInput = validImei
                showScannerDialog = false
                showSnackbar("Scanned valid IMEI")
            },
            onDismiss = { showScannerDialog = false }
        )
    }

    if (showSaveDialog) {
        SaveImeiResultDialog(
            initialImei = cleanImei,
            existingEntry = null,
            onDismiss = { showSaveDialog = false },
            onSave = { imeiToSave, modelName, notes, pickedUri, _ ->
                scope.launch {
                    val savedPath = pickedUri?.let { uri ->
                        ImeiScreenshotStorage.saveFromPickedUri(context, uri)
                    }
                    imeiDao.insert(
                        ImeiCheckEntity(
                            imei = imeiToSave,
                            modelName = modelName.trim(),
                            notes = notes.trim(),
                            screenshotPath = savedPath,
                            createdAtMs = System.currentTimeMillis()
                        )
                    )
                    showSaveDialog = false
                    showSnackbar("Saved IMEI result")
                }
            }
        )
    }

    editingEntry?.let { existing ->
        SaveImeiResultDialog(
            initialImei = existing.imei,
            existingEntry = existing,
            onDismiss = { editingEntry = null },
            onSave = { imeiToSave, modelName, notes, pickedUri, removeExistingScreenshot ->
                scope.launch {
                    val updatedScreenshotPath = when {
                        pickedUri != null -> {
                            val newPath = ImeiScreenshotStorage.saveFromPickedUri(context, pickedUri)
                            if (newPath != null && newPath != existing.screenshotPath) {
                                ImeiScreenshotStorage.deleteFileIfPresent(existing.screenshotPath)
                            }
                            newPath ?: existing.screenshotPath
                        }
                        removeExistingScreenshot -> {
                            ImeiScreenshotStorage.deleteFileIfPresent(existing.screenshotPath)
                            null
                        }
                        else -> existing.screenshotPath
                    }
                    imeiDao.insert(
                        existing.copy(
                            imei = imeiToSave,
                            modelName = modelName.trim(),
                            notes = notes.trim(),
                            screenshotPath = updatedScreenshotPath
                        )
                    )
                    editingEntry = null
                    showSnackbar("Updated IMEI result")
                }
            }
        )
    }

    pendingDeleteEntry?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteEntry = null },
            containerColor = colors.card,
            title = {
                Text(
                    text = "Delete saved IMEI?",
                    style = imeiTextStyle(17f, FontWeight.Bold, colors.textPrimary)
                )
            },
            text = {
                val label = listOfNotNull(
                    target.modelName.takeIf { it.isNotBlank() },
                    target.imei.takeIf { it.isNotBlank() }?.let { "IMEI $it" }
                ).joinToString(" • ").ifBlank { "this saved entry" }
                Text(
                    text = "Remove $label and any attached screenshot from this phone?",
                    style = imeiTextStyle(13.5f, color = colors.textSecondary)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteEntry = null
                        scope.launch {
                            ImeiScreenshotStorage.deleteFileIfPresent(target.screenshotPath)
                            imeiDao.deleteById(target.id)
                            showSnackbar("Saved IMEI removed")
                        }
                    },
                    modifier = Modifier.testTag("imei_delete_confirm_button")
                ) {
                    Text("Delete", style = imeiTextStyle(13.5f, FontWeight.Bold, colors.error))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteEntry = null },
                    modifier = Modifier.testTag("imei_delete_cancel_button")
                ) {
                    Text("Cancel", style = imeiTextStyle(13.5f, FontWeight.SemiBold, colors.textSecondary))
                }
            },
            modifier = Modifier.testTag("imei_delete_confirm_dialog")
        )
    }

    previewScreenshotPath?.let { imgPath ->
        ImeiScreenshotPreviewDialog(
            imagePath = imgPath,
            onDismiss = { previewScreenshotPath = null }
        )
    }
}

private fun openImeiInfoInBrowser(context: Context, url: String): Boolean {
    val uri = Uri.parse(url)
    return runCatching {
        CustomTabsIntent.Builder()
            .setShowTitle(true)
            .setUrlBarHidingEnabled(false)
            .build()
            .launchUrl(context, uri)
    }.isSuccess || runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }.isSuccess
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ImeiHistoryEntryCard(
    entry: ImeiCheckEntity,
    onCopyImei: () -> Unit,
    onSearchGlass: () -> Unit,
    onSearchParts: () -> Unit,
    onSearchCovers: () -> Unit,
    onOpenScreenshot: (String) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = NeoTheme.colors
    val dateLabel = remember(entry.createdAtMs) {
        SimpleDateFormat("dd MMM, hh:mm a", Locale.US).format(Date(entry.createdAtMs))
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border.copy(alpha = 0.75f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("imei_history_card_${entry.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!entry.screenshotPath.isNullOrBlank()) {
                val context = LocalContext.current
                val req = remember(entry.screenshotPath) {
                    ImageRequest.Builder(context)
                        .data(File(entry.screenshotPath))
                        .crossfade(true)
                        .build()
                }
                Image(
                    painter = rememberAsyncImagePainter(model = req),
                    contentDescription = "IMEI screenshot",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                        .clickable { onOpenScreenshot(entry.screenshotPath) }
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = entry.modelName.ifBlank { "Saved IMEI check" },
                    style = imeiTextStyle(15f, FontWeight.Bold, colors.textPrimary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = if (entry.imei.isNotBlank()) "IMEI: ${entry.imei} • $dateLabel" else dateLabel,
                    style = imeiTextStyle(12f, FontWeight.Medium, colors.textSecondary, tabular = true),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (entry.notes.isNotBlank()) {
                    Text(
                        text = entry.notes,
                        style = imeiTextStyle(12.5f, color = colors.textPrimary.copy(alpha = 0.85f)),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (entry.modelName.isNotBlank() || entry.imei.isNotBlank()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (entry.modelName.isNotBlank()) {
                            ImeiHistoryActionChip(
                                label = "Glass",
                                containerColor = colors.accent.copy(alpha = 0.14f),
                                contentColor = colors.accent,
                                onClick = onSearchGlass,
                                testTag = "imei_history_glass_${entry.id}"
                            )
                            ImeiHistoryActionChip(
                                label = "Parts",
                                containerColor = colors.accent.copy(alpha = 0.10f),
                                contentColor = colors.accent,
                                onClick = onSearchParts,
                                testTag = "imei_history_parts_${entry.id}"
                            )
                            ImeiHistoryActionChip(
                                label = "Covers",
                                containerColor = colors.secondaryCard,
                                contentColor = colors.textPrimary,
                                onClick = onSearchCovers,
                                testTag = "imei_history_covers_${entry.id}"
                            )
                        }
                        if (entry.imei.isNotBlank()) {
                            ImeiHistoryActionChip(
                                label = "Copy IMEI",
                                containerColor = colors.secondaryCard,
                                contentColor = colors.textPrimary,
                                onClick = onCopyImei,
                                testTag = "imei_history_copy_${entry.id}"
                            )
                        }
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("imei_history_edit_${entry.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit IMEI result",
                        tint = colors.accent,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("imei_history_delete_${entry.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete IMEI result",
                        tint = colors.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ImeiHistoryActionChip(
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = containerColor,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 34.dp)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = label,
                style = imeiTextStyle(11.5f, FontWeight.SemiBold, contentColor),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SaveImeiResultDialog(
    initialImei: String,
    existingEntry: ImeiCheckEntity? = null,
    onDismiss: () -> Unit,
    onSave: (
        imei: String,
        modelName: String,
        notes: String,
        screenshotUri: Uri?,
        removeExistingScreenshot: Boolean
    ) -> Unit
) {
    val isEditing = existingEntry != null
    val colors = NeoTheme.colors
    val context = LocalContext.current
    var imei by remember(existingEntry?.id, initialImei) {
        mutableStateOf(existingEntry?.imei ?: initialImei)
    }
    var modelName by remember(existingEntry?.id) {
        mutableStateOf(existingEntry?.modelName.orEmpty())
    }
    var notes by remember(existingEntry?.id) {
        mutableStateOf(existingEntry?.notes.orEmpty())
    }
    var selectedScreenshotUri by remember(existingEntry?.id) { mutableStateOf<Uri?>(null) }
    var removeExistingScreenshot by remember(existingEntry?.id) { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    val existingPath = existingEntry?.screenshotPath?.takeIf { it.isNotBlank() && !removeExistingScreenshot }
    val hasScreenshotPreview = selectedScreenshotUri != null || existingPath != null

    // Zero-permission Android Photo Picker for attaching result screenshot
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedScreenshotUri = uri
            removeExistingScreenshot = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = colors.card,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 440.dp)
                    .testTag("save_imei_result_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                Text(
                    text = if (isEditing) "Edit IMEI result" else "Save IMEI result",
                    style = imeiTextStyle(18f, FontWeight.Bold, colors.textPrimary)
                )

                OutlinedTextField(
                    value = imei,
                    onValueChange = { imei = ImeiCandidateExtractor.sanitizeInput(it) },
                    label = { Text("IMEI (optional if noted)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = modelName,
                    onValueChange = { modelName = it },
                    label = { Text("Phone model (e.g. Vivo T5)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_imei_model_input")
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (warranty, status, storage…)") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_imei_notes_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("save_imei_attach_screenshot_btn")
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (!hasScreenshotPreview) "Attach screenshot" else "Change screenshot",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val previewData: Any? = selectedScreenshotUri ?: existingPath?.let { File(it) }
                    if (previewData != null) {
                        val req = remember(previewData) {
                            ImageRequest.Builder(context)
                                .data(previewData)
                                .crossfade(true)
                                .build()
                        }
                        Image(
                            painter = rememberAsyncImagePainter(model = req),
                            contentDescription = "Selected screenshot preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, colors.accent, RoundedCornerShape(10.dp))
                        )
                    }
                }

                if (hasScreenshotPreview) {
                    TextButton(
                        onClick = {
                            selectedScreenshotUri = null
                            removeExistingScreenshot = true
                        },
                        modifier = Modifier
                            .align(Alignment.End)
                            .testTag("save_imei_remove_screenshot_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = colors.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Remove screenshot",
                            style = imeiTextStyle(12.5f, FontWeight.SemiBold, colors.error)
                        )
                    }
                }

                val canSave = (modelName.isNotBlank() || notes.isNotBlank() || imei.isNotBlank()) && !isSaving

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Close")
                    }
                    Button(
                        onClick = {
                            isSaving = true
                            onSave(imei, modelName, notes, selectedScreenshotUri, removeExistingScreenshot)
                        },
                        enabled = canSave,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("save_imei_confirm_button")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Text(if (isEditing) "Update" else "Save", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun ImeiScreenshotPreviewDialog(
    imagePath: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val req = remember(imagePath) {
        ImageRequest.Builder(context)
            .data(File(imagePath))
            .crossfade(true)
            .build()
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .clickable(onClick = onDismiss)
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = rememberAsyncImagePainter(model = req),
                contentDescription = "Saved IMEI screenshot",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close preview",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

internal fun formatElapsedMmSs(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}
