package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.theme.AmberChampagne
import com.example.ui.theme.AmberRadiance
import com.example.ui.theme.ObsidianGlass
import com.example.ui.theme.ObsidianGlassBorder
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SoftError
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextWhisper

private const val AI_STUDIO_KEY_URL = "https://aistudio.google.com/app/apikey"

@Composable
fun WelcomeSetupDialog(
    initialName: String = "",
    errorMessage: String = "",
    onSaveAndStart: (userName: String, apiKey: String) -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var nameDraft by remember { mutableStateOf(initialName) }
    var apiKeyDraft by remember { mutableStateOf("") }
    var apiKeyVisible by remember { mutableStateOf(false) }
    var showMissingKeyWarning by remember { mutableStateOf(false) }

    val trySubmit = {
        val trimmedKey = apiKeyDraft.trim()
        if (trimmedKey.isEmpty()) {
            showMissingKeyWarning = true
        } else {
            showMissingKeyWarning = false
            keyboardController?.hide()
            onSaveAndStart(nameDraft.trim(), trimmedKey)
        }
    }

    Dialog(
        onDismissRequest = { /* Non-dismissible until setup is saved */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF0C0C0F),
            tonalElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .padding(horizontal = 24.dp)
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            AmberRadiance.copy(alpha = 0.45f),
                            ObsidianGlassBorder.copy(alpha = 0.35f)
                        )
                    ),
                    shape = RoundedCornerShape(28.dp)
                )
                .testTag("welcome_setup_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 26.dp)
            ) {
                // Subtle glowing amber emblem
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    AmberRadiance.copy(alpha = 0.28f),
                                    AmberRadiance.copy(alpha = 0.06f)
                                )
                            )
                        )
                        .border(0.75.dp, AmberRadiance.copy(alpha = 0.42f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(AmberChampagne)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = stringResource(R.string.welcome_dialog_title),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 20.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextPrimary
                    )
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = stringResource(R.string.welcome_dialog_subtitle),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = TextSecondary.copy(alpha = 0.80f)
                    )
                )

                Spacer(modifier = Modifier.height(22.dp))

                // Field 1: Optional Name
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PersonOutline,
                        contentDescription = null,
                        tint = TextWhisper,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.welcome_name_label).uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 1.2.sp,
                            color = TextWhisper
                        )
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.welcome_name_placeholder),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.5.sp,
                                color = TextWhisper
                            )
                        )
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                    ),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AmberRadiance.copy(alpha = 0.75f),
                        unfocusedBorderColor = ObsidianGlassBorder.copy(alpha = 0.6f),
                        focusedContainerColor = ObsidianGlass,
                        unfocusedContainerColor = ObsidianGlass,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = AmberRadiance
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("welcome_name_input")
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Field 2: Gemini API Key (required)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Key,
                        contentDescription = null,
                        tint = AmberRadiance.copy(alpha = 0.9f),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.welcome_api_key_label).uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 1.2.sp,
                            color = TextWhisper
                        )
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = apiKeyDraft,
                    onValueChange = {
                        apiKeyDraft = it
                        if (showMissingKeyWarning && it.isNotBlank()) {
                            showMissingKeyWarning = false
                        }
                    },
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.welcome_api_key_placeholder),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.5.sp,
                                color = TextWhisper
                            )
                        )
                    },
                    visualTransformation = if (apiKeyVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { trySubmit() }),
                    trailingIcon = {
                        IconButton(
                            onClick = { apiKeyVisible = !apiKeyVisible },
                            modifier = Modifier.testTag("welcome_api_key_visibility_toggle")
                        ) {
                            Icon(
                                imageVector = if (apiKeyVisible) {
                                    Icons.Outlined.VisibilityOff
                                } else {
                                    Icons.Outlined.Visibility
                                },
                                contentDescription = stringResource(R.string.cd_api_key_toggle_visibility),
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AmberRadiance.copy(alpha = 0.75f),
                        unfocusedBorderColor = if (showMissingKeyWarning) {
                            SoftError.copy(alpha = 0.75f)
                        } else {
                            ObsidianGlassBorder.copy(alpha = 0.6f)
                        },
                        focusedContainerColor = ObsidianGlass,
                        unfocusedContainerColor = ObsidianGlass,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = AmberRadiance
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("welcome_api_key_input")
                )

                val warningText = when {
                    showMissingKeyWarning -> stringResource(R.string.welcome_api_key_required_warning)
                    errorMessage.isNotBlank() -> errorMessage
                    else -> ""
                }
                if (warningText.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = warningText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            color = SoftError.copy(alpha = 0.92f)
                        ),
                        modifier = Modifier.testTag("welcome_error_text")
                    )
                }

                // External link to get free Gemini API key (48.dp touch target)
                Row(
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(AI_STUDIO_KEY_URL)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            } catch (_: Exception) {
                            }
                        }
                        .padding(horizontal = 4.dp)
                        .testTag("welcome_get_api_key_link"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.welcome_get_api_key_link),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            color = AmberChampagne.copy(alpha = 0.92f),
                            textDecoration = TextDecoration.Underline
                        )
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = AmberChampagne.copy(alpha = 0.85f),
                        modifier = Modifier.size(13.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Primary Save & Start button
                val hasKey = apiKeyDraft.isNotBlank()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (hasKey) {
                                Brush.horizontalGradient(
                                    colors = listOf(AmberRadiance, AmberChampagne)
                                )
                            } else {
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        AmberRadiance.copy(alpha = 0.25f),
                                        AmberChampagne.copy(alpha = 0.22f)
                                    )
                                )
                            }
                        )
                        .clickable(onClick = trySubmit)
                        .testTag("welcome_save_start_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.welcome_save_start_button),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (hasKey) ObsidianVoid else TextSecondary
                        )
                    )
                }
            }
        }
    }
}
