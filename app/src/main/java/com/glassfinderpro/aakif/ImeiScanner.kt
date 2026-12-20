package com.glassfinderpro.aakif

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.glassfinderpro.aakif.ui.NeoCard
import com.glassfinderpro.aakif.ui.NeoDialogContainer
import com.glassfinderpro.aakif.ui.NeoDivider
import com.glassfinderpro.aakif.ui.NeoLeadingIconSquare
import com.glassfinderpro.aakif.ui.NeoPrimaryButton
import com.glassfinderpro.aakif.ui.NeoProgressSegments
import com.glassfinderpro.aakif.ui.NeoSecondaryButton
import com.glassfinderpro.aakif.ui.NeoStickerLabel
import com.glassfinderpro.aakif.ui.NeoTextField
import com.glassfinderpro.aakif.ui.theme.NeoDimens
import com.glassfinderpro.aakif.ui.theme.NeoTextStyles
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * Validates 15-digit IMEI with standard Luhn mod-10 algorithm.
 */
fun isValidImei(imei: String): Boolean {
    val clean = imei.trim().filter { it.isDigit() }
    if (clean.length != 15) return false
    var sum = 0
    for (i in clean.indices) {
        val digit = clean[i] - '0'
        if (i % 2 == 1) {
            val doubled = digit * 2
            sum += if (doubled >= 10) (doubled - 9) else doubled
        } else {
            sum += digit
        }
    }
    return sum % 10 == 0
}

data class PhonecheckResult(
    val imei: String,
    val make: String?,
    val model: String?,
    val error: String? = null
)

/**
 * Fetches phone make & model from Phonecheck API using the shared lazy OkHttpClient.
 */
suspend fun fetchPhonecheckReport(imei: String): PhonecheckResult = withContext(Dispatchers.IO) {
    val client = NetworkHelper.sharedClient()
    try {
        val json = JSONObject().apply { put("imei", imei) }.toString()
        val mediaType = "application/json; charset=utf-8".toMediaType()
        val body = json.toRequestBody(mediaType)
        val request = Request.Builder()
            .url("https://api.phonecheck.com/v2/report/intent")
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "application/json")
            .post(body)
            .build()

        client.newCall(request).execute().use { response ->
            val respBody = response.body?.string() ?: ""
            if (response.isSuccessful && respBody.isNotBlank()) {
                val jsonObj = JSONObject(respBody)
                val make = if (jsonObj.has("make") && !jsonObj.isNull("make")) jsonObj.getString("make") else null
                val model = if (jsonObj.has("model") && !jsonObj.isNull("model")) jsonObj.getString("model") else null
                PhonecheckResult(
                    imei = imei,
                    make = make,
                    model = model,
                    error = if (make.isNullOrBlank() && model.isNullOrBlank()) "No model information found in database" else null
                )
            } else {
                PhonecheckResult(
                    imei = imei,
                    make = null,
                    model = null,
                    error = "Phonecheck responded with status ${response.code}"
                )
            }
        }
    } catch (e: Exception) {
        PhonecheckResult(
            imei = imei,
            make = null,
            model = null,
            error = e.localizedMessage ?: "Network connection failed"
        )
    }
}

/**
 * Theme-aware Material 3 Dialog for typing a 15-digit IMEI manually with live Luhn validation.
 */
@Composable
fun ManualImeiInputDialog(
    onDismiss: () -> Unit,
    onSubmitImei: (String) -> Unit
) {
    var imeiInput by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val isLuhnValid = remember(imeiInput) { imeiInput.length == 15 && isValidImei(imeiInput) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = scheme.surfaceContainerHigh,
            border = androidx.compose.foundation.BorderStroke(1.dp, scheme.outlineVariant),
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = scheme.primaryContainer,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Dialpad,
                                contentDescription = null,
                                tint = scheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Enter 15-Digit IMEI",
                            style = NeoTextStyles.CardTitle.copy(fontSize = 17.sp),
                            color = scheme.onSurface
                        )
                        Text(
                            text = "Dial *#06# or check the device box",
                            style = NeoTextStyles.Body.copy(fontSize = 12.sp),
                            color = scheme.onSurfaceVariant
                        )
                    }
                }

                NeoTextField(
                    value = imeiInput,
                    onValueChange = { newText ->
                        val digits = newText.filter { it.isDigit() }
                        if (digits.length <= 15) {
                            imeiInput = digits
                            errorMessage = null
                        }
                    },
                    label = "IMEI Number",
                    placeholder = "354021960432431",
                    isError = errorMessage != null || (imeiInput.length == 15 && !isLuhnValid),
                    supportingText = when {
                        errorMessage != null -> errorMessage
                        isLuhnValid -> "15 / 15 DIGITS • LUHN CHECK OK"
                        imeiInput.length == 15 -> "15 / 15 DIGITS • INVALID LUHN CHECKSUM"
                        else -> "${imeiInput.length} / 15 DIGITS"
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (isValidImei(imeiInput)) {
                                onSubmitImei(imeiInput)
                            } else {
                                errorMessage = "Invalid IMEI Luhn checksum, try again"
                            }
                        }
                    )
                )

                NeoProgressSegments(
                    totalSegments = 5,
                    filledSegments = (imeiInput.length / 3).coerceIn(0, 5),
                    segmentHeight = 8.dp
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, scheme.outlineVariant),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = "Cancel",
                            style = NeoTextStyles.Button.copy(fontSize = 13.5.sp),
                            color = scheme.onSurface
                        )
                    }
                    Button(
                        onClick = {
                            if (isValidImei(imeiInput)) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSubmitImei(imeiInput)
                            } else {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                errorMessage = "Invalid IMEI Luhn checksum, try again"
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = scheme.primary,
                            contentColor = scheme.onPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = "Verify",
                            style = NeoTextStyles.Button.copy(fontSize = 13.5.sp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Result Bottom Sheet with IMEI, Brand, Model, and editable input box.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImeiResultPopupSheet(
    result: PhonecheckResult,
    onSearchModel: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var editableModel by remember { mutableStateOf(result.model ?: "") }
    val haptic = LocalHapticFeedback.current
    val colors = NeoTheme.colors

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        tonalElevation = 0.dp,
        dragHandle = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(NeoDimens.BorderWidth)
                        .background(colors.border)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .width(44.dp)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(colors.border)
                )
                Spacer(modifier = Modifier.height(10.dp))
            }
        },
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NeoDimens.ScreenPadding)
                .padding(bottom = 32.dp)
        ) {
            NeoStickerLabel(
                text = "PHONECHECK REPORT",
                rotationDegrees = 2f,
                backgroundColor = colors.accent,
                textColor = colors.onAccent
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                NeoLeadingIconSquare(
                    icon = Icons.Default.PhoneAndroid,
                    size = 44.dp,
                    iconSize = 22.dp
                )
                Column {
                    Text(
                        text = "IMEI Device Lookup",
                        style = NeoTextStyles.CardTitle,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "VERIFIED HARDWARE MATCH",
                        style = NeoTextStyles.MonoSmall,
                        color = colors.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            NeoCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = NeoDimens.SecondaryCardRadius,
                backgroundColor = colors.secondaryCard,
                contentPadding = PaddingValues(14.dp)
            ) {
                ResultDetailRow(label = "IMEI", value = result.imei)
                Spacer(modifier = Modifier.height(10.dp))
                NeoDivider()
                Spacer(modifier = Modifier.height(10.dp))
                ResultDetailRow(label = "BRAND (MAKE)", value = result.make ?: "Not available")
                Spacer(modifier = Modifier.height(10.dp))
                NeoDivider()
                Spacer(modifier = Modifier.height(10.dp))
                ResultDetailRow(
                    label = "DETECTED MODEL",
                    value = result.model ?: "Not available",
                    highlight = result.model != null
                )
            }

            if (result.error != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Notice: ${result.error}. You can type the model manually below.",
                    style = NeoTextStyles.Subtitle,
                    color = colors.textSecondary
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            NeoTextField(
                value = editableModel,
                onValueChange = { editableModel = it },
                label = "Model to search",
                placeholder = "e.g. A05s, V70, X300",
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        if (editableModel.trim().isNotEmpty()) {
                            onSearchModel(editableModel.trim())
                            onDismiss()
                        }
                    }
                ),
                trailingContent = if (editableModel.isNotEmpty()) {
                    {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.card)
                                .border(1.5.dp, colors.border, RoundedCornerShape(8.dp))
                                .clickable { editableModel = "" },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Clear",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                } else null
            )

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NeoSecondaryButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    backgroundColor = colors.secondaryCard,
                    modifier = Modifier.weight(1f)
                )

                NeoPrimaryButton(
                    text = "Search",
                    leadingIcon = Icons.Default.Search,
                    showChevron = true,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val queryToRun = editableModel.trim()
                        if (queryToRun.isNotEmpty()) {
                            onSearchModel(queryToRun)
                        }
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ResultDetailRow(
    label: String,
    value: String,
    highlight: Boolean = false
) {
    val colors = NeoTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = NeoTextStyles.MonoSmall,
            color = colors.textSecondary
        )
        Text(
            text = value,
            style = NeoTextStyles.RowTitle.copy(fontSize = 13.5.sp),
            color = if (highlight) colors.accent else colors.textPrimary
        )
    }
}

/**
 * Loading dialog with animated segmented progress blocks.
 */
@Composable
fun ImeiLoadingDialog(imei: String) {
    val colors = NeoTheme.colors
    var activeSegment by remember { mutableStateOf(1) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(250)
            activeSegment = (activeSegment % 5) + 1
        }
    }

    NeoDialogContainer(
        onDismissRequest = {},
        title = "Checking Phone Details",
        badgeText = "LOOKUP",
        icon = Icons.Default.Search,
        dismissOnBackPress = false,
        dismissOnClickOutside = false
    ) {
        Text(
            text = "QUERYING PHONECHECK FOR IMEI:\n$imei",
            style = NeoTextStyles.MonoCode,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(18.dp))
        NeoProgressSegments(
            totalSegments = 5,
            filledSegments = activeSegment,
            segmentHeight = 14.dp
        )
    }
}
