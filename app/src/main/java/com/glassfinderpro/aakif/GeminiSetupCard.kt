package com.glassfinderpro.aakif

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassfinderpro.aakif.ui.NeoDialogContainer
import com.glassfinderpro.aakif.ui.NeoPrimaryButton
import com.glassfinderpro.aakif.ui.NeoSecondaryButton
import com.glassfinderpro.aakif.ui.theme.AccentEmerald
import com.glassfinderpro.aakif.ui.theme.NeoTextStyles
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import com.glassfinderpro.aakif.ui.theme.SpaceGroteskFontFamily
import kotlinx.coroutines.launch

private const val GOOGLE_AI_STUDIO_API_KEY_URL = "https://aistudio.google.com/apikey"

/**
 * Guided setup & verification card for Free Google Gemini Real-Time Search Grounding.
 * Reused both inline inside the Glass Finder AI card and in Settings -> Smart Search.
 */
@Composable
fun GeminiSetupCard(
    initialApiKey: String,
    isKeyConfigured: Boolean,
    onVerifyAndSaveKey: suspend (String) -> GeminiKeyVerifyResult,
    showSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier,
    onRemoveKey: (() -> Unit)? = null,
    onSetupCompleted: (() -> Unit)? = null,
    showHeaderBanner: Boolean = true
) {
    val colors = NeoTheme.colors
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()

    var keyInput by remember(initialApiKey) { mutableStateOf(initialApiKey) }
    var showKey by remember { mutableStateOf(false) }
    var isVerifying by remember { mutableStateOf(false) }
    var verifyResult by remember(initialApiKey, isKeyConfigured) {
        mutableStateOf<GeminiKeyVerifyResult?>(
            if (isKeyConfigured && initialApiKey.isNotBlank()) {
                GeminiKeyVerifyResult(isSuccess = true, message = "Connected • Gemini 2.5 Flash Ready")
            } else {
                null
            }
        )
    }

    fun submitVerifyAndSave() {
        val trimmed = keyInput.trim()
        if (trimmed.isEmpty()) {
            verifyResult = GeminiKeyVerifyResult(
                isSuccess = false,
                message = "Paste your AIza... Gemini API key first."
            )
            return
        }
        if (isVerifying) return
        isVerifying = true
        verifyResult = null
        coroutineScope.launch {
            val result = try {
                onVerifyAndSaveKey(trimmed)
            } catch (t: Throwable) {
                GeminiKeyVerifyResult(
                    isSuccess = false,
                    message = "Verification error: ${t.localizedMessage ?: "Try again"}"
                )
            }
            verifyResult = result
            isVerifying = false
            if (result.isSuccess) {
                showSnackbar(result.message)
                onSetupCompleted?.invoke()
            } else {
                showSnackbar(result.message)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("gemini_setup_card"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (showHeaderBanner) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.accentContainer)
                            .border(1.dp, colors.accent.copy(alpha = 0.25f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = "Gemini Real-Time AI",
                            tint = colors.onAccentContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = "Set Up Free Gemini Real-Time AI",
                            style = NeoTextStyles.CardTitle.copy(
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Live Google Search specs for newest phones",
                            style = NeoTextStyles.Subtitle.copy(fontSize = 12.sp),
                            color = colors.textSecondary
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = if (isKeyConfigured) AccentEmerald.copy(alpha = 0.15f) else colors.accentContainer
                ) {
                    Text(
                        text = if (isKeyConfigured) "CONNECTED" else "FREE • NO CARD",
                        style = NeoTextStyles.MonoSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.35.sp
                        ),
                        color = if (isKeyConfigured) AccentEmerald else colors.onAccentContainer,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // 3-Step Visual Guide
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.secondaryCard,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                GeminiSetupStepRow(
                    stepNumber = "1",
                    title = "Open Google AI Studio",
                    description = "Sign in with Gmail (free, no credit card needed)."
                )
                GeminiSetupStepRow(
                    stepNumber = "2",
                    title = "Create API Key",
                    description = "Tap \"Create API key\" (or \"Create API key in new project\")."
                )
                GeminiSetupStepRow(
                    stepNumber = "3",
                    title = "Paste & Verify",
                    description = "Paste your AIza... key below and tap Save & Verify."
                )
            }
        }

        // 1-Tap "Get Free API Key" Browser Launch Button
        NeoSecondaryButton(
            text = "Get Free API Key",
            leadingIcon = Icons.AutoMirrored.Filled.OpenInNew,
            onClick = {
                try {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(GOOGLE_AI_STUDIO_API_KEY_URL))
                    )
                } catch (_: Throwable) {
                    showSnackbar("Open aistudio.google.com/apikey in your browser")
                }
            },
            backgroundColor = colors.accentContainer,
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .testTag("gemini_get_free_key_button")
        )

        // Masked / Toggleable OutlinedTextField with Paste + Clear
        OutlinedTextField(
            value = keyInput,
            onValueChange = {
                keyInput = it
                verifyResult = null
            },
            placeholder = {
                Text(
                    text = "Paste AIza... key here",
                    style = NeoTextStyles.Body,
                    color = colors.textSecondary.copy(alpha = 0.7f)
                )
            },
            label = {
                Text(
                    text = "Gemini API Key",
                    style = NeoTextStyles.MonoSmall.copy(fontSize = 11.sp)
                )
            },
            singleLine = true,
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { submitVerifyAndSave() }),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                focusedContainerColor = colors.secondaryCard,
                unfocusedContainerColor = colors.secondaryCard,
                focusedBorderColor = colors.accent,
                unfocusedBorderColor = colors.border,
                cursorColor = colors.accent,
                focusedLabelColor = colors.accent,
                unfocusedLabelColor = colors.textSecondary
            ),
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Key,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(18.dp)
                )
            },
            trailingIcon = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(end = 4.dp)
                ) {
                    IconButton(
                        onClick = {
                            val clip = clipboardManager.getText()?.text?.trim().orEmpty()
                            if (clip.isNotEmpty()) {
                                keyInput = clip
                                verifyResult = null
                                showSnackbar("Pasted from clipboard")
                            } else {
                                showSnackbar("Clipboard is empty")
                            }
                        },
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("gemini_paste_key_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentPaste,
                            contentDescription = "Paste API key",
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { showKey = !showKey },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (showKey) "Hide API key" else "Show API key",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (keyInput.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                keyInput = ""
                                verifyResult = null
                            },
                            modifier = Modifier
                                .size(34.dp)
                                .testTag("gemini_clear_key_input_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear key field",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("gemini_api_key_outlined_field")
        )

        // Verification Status Feedback
        verifyResult?.let { res ->
            val statusColor = if (res.isSuccess) AccentEmerald else colors.error
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = statusColor.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gemini_verify_status_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (res.isSuccess) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = res.message,
                        style = NeoTextStyles.Body.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = statusColor,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Save & Verify Primary Action + Optional Remove Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isKeyConfigured && onRemoveKey != null) {
                NeoSecondaryButton(
                    text = "Remove",
                    leadingIcon = Icons.Default.DeleteOutline,
                    onClick = {
                        keyInput = ""
                        verifyResult = null
                        onRemoveKey()
                    },
                    backgroundColor = colors.secondaryCard,
                    modifier = Modifier
                        .weight(0.55f)
                        .height(48.dp)
                        .testTag("gemini_remove_key_button"),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                )
            }

            NeoPrimaryButton(
                text = if (isVerifying) "Verifying..." else "Save & Verify Key",
                leadingIcon = if (isVerifying) null else Icons.Default.Check,
                enabled = !isVerifying,
                onClick = { submitVerifyAndSave() },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("gemini_save_verify_key_button")
            )
        }

        if (isVerifying) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = colors.accent
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Testing key with Google Gemini v1beta...",
                    style = NeoTextStyles.MonoSmall.copy(fontSize = 11.sp),
                    color = colors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun GeminiSetupStepRow(
    stepNumber: String,
    title: String,
    description: String
) {
    val colors = NeoTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .padding(top = 1.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(colors.accent),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stepNumber,
                style = NeoTextStyles.MonoSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = colors.onAccent
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = title,
                style = NeoTextStyles.RowTitle.copy(
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = colors.textPrimary
            )
            Text(
                text = description,
                style = NeoTextStyles.Subtitle.copy(
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                ),
                color = colors.textSecondary
            )
        }
    }
}

/**
 * Compact modal dialog opened from the Key / Edit icon button on the Gemini Real-Time card header
 * so users can inspect, update, verify, or remove their API key anytime.
 */
@Composable
fun GeminiKeyManageDialog(
    currentApiKey: String,
    isKeyConfigured: Boolean,
    onVerifyAndSaveKey: suspend (String) -> GeminiKeyVerifyResult,
    onRemoveKey: () -> Unit,
    onDismiss: () -> Unit,
    showSnackbar: (String) -> Unit
) {
    NeoDialogContainer(
        onDismissRequest = onDismiss,
        title = "Gemini Real-Time Key",
        badgeText = if (isKeyConfigured) "ACTIVE" else "SETUP",
        icon = Icons.Default.Key
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GeminiSetupCard(
                initialApiKey = currentApiKey,
                isKeyConfigured = isKeyConfigured,
                onVerifyAndSaveKey = onVerifyAndSaveKey,
                onRemoveKey = {
                    onRemoveKey()
                    onDismiss()
                },
                onSetupCompleted = onDismiss,
                showHeaderBanner = false,
                showSnackbar = showSnackbar
            )
        }
    }
}
