package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.MarkChatUnread
import androidx.compose.material.icons.outlined.MicNone
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.MemoryItem
import com.example.data.SpeechLanguage
import com.example.data.VoicePreferences
import com.example.ui.theme.AmberChampagne
import com.example.ui.theme.AmberRadiance
import com.example.ui.theme.MercuryPearl
import com.example.ui.theme.MercurySilver
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianGlass
import com.example.ui.theme.ObsidianGlassBorder
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextWhisper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsModalSheet(
    preferences: VoicePreferences,
    earphonesConnected: Boolean,
    notificationAccessGranted: Boolean,
    wakeServiceRunning: Boolean,
    savedMemories: List<MemoryItem>,
    userApiKeyMasked: String,
    hasBuildConfigApiKey: Boolean,
    apiKeyFeedback: String,
    onSaveApiKey: (String) -> Unit,
    onClearApiKey: () -> Unit,
    onAutoGreetChanged: (Boolean) -> Unit,
    onReadNotificationsChanged: (Boolean) -> Unit,
    onPrivacyModeChanged: (Boolean) -> Unit,
    onWakeWordChanged: (Boolean) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onLanguageSelected: (SpeechLanguage) -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onPlayBriefing: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val keyboardController = LocalSoftwareKeyboardController.current
    var apiKeyDraft by remember { mutableStateOf("") }
    var apiKeyVisible by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0C0C0F),
        contentColor = TextPrimary,
        scrimColor = ObsidianVoid.copy(alpha = 0.72f),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 4.dp)
                    .width(38.dp)
                    .height(3.5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.22f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 24.dp)
                .padding(top = 8.dp, bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.titleLarge.copy(letterSpacing = (-0.2).sp),
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.settings_subtitle),
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 0.4.sp,
                            color = TextWhisper
                        )
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("settings_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            SettingsToggleRow(
                icon = Icons.Outlined.WbSunny,
                title = stringResource(R.string.setting_auto_greet_title),
                description = stringResource(R.string.setting_auto_greet_desc),
                checked = preferences.autoGreetOnUnlock,
                onCheckedChange = onAutoGreetChanged,
                testTag = "toggle_auto_greet"
            )

            HorizontalDivider(
                color = Color.White.copy(alpha = 0.06f),
                thickness = 0.75.dp,
                modifier = Modifier.padding(vertical = 4.dp)
            )

            SettingsToggleRow(
                icon = Icons.Outlined.NotificationsActive,
                title = stringResource(R.string.setting_read_notifications_title),
                description = stringResource(R.string.setting_read_notifications_desc),
                checked = preferences.readNotificationsAloud,
                onCheckedChange = onReadNotificationsChanged,
                testTag = "toggle_read_notifications"
            )

            HorizontalDivider(
                color = Color.White.copy(alpha = 0.06f),
                thickness = 0.75.dp,
                modifier = Modifier.padding(vertical = 4.dp)
            )

            val privacyStatusSuffix = if (earphonesConnected) {
                stringResource(R.string.earphones_connected)
            } else {
                stringResource(R.string.earphones_not_connected)
            }

            SettingsToggleRow(
                icon = Icons.Outlined.Headphones,
                title = stringResource(R.string.setting_privacy_mode_title),
                description = "${stringResource(R.string.setting_privacy_mode_desc)} • $privacyStatusSuffix",
                checked = preferences.privacyModeEarphonesOnly,
                onCheckedChange = onPrivacyModeChanged,
                testTag = "toggle_privacy_mode"
            )

            HorizontalDivider(
                color = Color.White.copy(alpha = 0.06f),
                thickness = 0.75.dp,
                modifier = Modifier.padding(vertical = 4.dp)
            )

            SettingsToggleRow(
                icon = Icons.Outlined.MicNone,
                title = stringResource(R.string.setting_wake_word_title),
                description = stringResource(R.string.setting_wake_word_desc),
                checked = wakeServiceRunning,
                onCheckedChange = onWakeWordChanged,
                testTag = "toggle_wake_word"
            )

            HorizontalDivider(
                color = Color.White.copy(alpha = 0.06f),
                thickness = 0.75.dp,
                modifier = Modifier.padding(vertical = 4.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenNotificationAccess)
                    .padding(vertical = 12.dp)
                    .testTag("settings_notification_access_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            if (notificationAccessGranted) {
                                AmberRadiance.copy(alpha = 0.14f)
                            } else {
                                ObsidianGlass
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MarkChatUnread,
                        contentDescription = null,
                        tint = if (notificationAccessGranted) AmberRadiance else MercurySilver,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.setting_notification_access_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (notificationAccessGranted) {
                            stringResource(R.string.setting_notification_access_granted)
                        } else {
                            stringResource(R.string.setting_notification_access_missing)
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = if (notificationAccessGranted) {
                                AmberChampagne.copy(alpha = 0.85f)
                            } else {
                                TextSecondary.copy(alpha = 0.7f)
                            }
                        )
                    )
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    tint = TextWhisper,
                    modifier = Modifier.size(16.dp)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = stringResource(R.string.setting_language_title).uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    letterSpacing = 1.4.sp,
                    color = TextWhisper
                ),
                modifier = Modifier.padding(bottom = 10.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .background(ObsidianGlass)
                    .border(0.75.dp, ObsidianGlassBorder.copy(alpha = 0.5f), RoundedCornerShape(50))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                LanguageSegmentChip(
                    label = stringResource(R.string.lang_english_in),
                    selected = preferences.speechLanguage == SpeechLanguage.ENGLISH_IN,
                    onClick = { onLanguageSelected(SpeechLanguage.ENGLISH_IN) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("lang_en_chip")
                )
                LanguageSegmentChip(
                    label = stringResource(R.string.lang_tamil),
                    selected = preferences.speechLanguage == SpeechLanguage.TAMIL_IN,
                    onClick = { onLanguageSelected(SpeechLanguage.TAMIL_IN) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("lang_ta_chip")
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Gemini API Key section (encrypted locally in private SharedPreferences)
            GeminiApiKeySection(
                draft = apiKeyDraft,
                visible = apiKeyVisible,
                userApiKeyMasked = userApiKeyMasked,
                hasBuildConfigApiKey = hasBuildConfigApiKey,
                feedback = apiKeyFeedback,
                onDraftChanged = { apiKeyDraft = it },
                onToggleVisible = { apiKeyVisible = !apiKeyVisible },
                onSave = {
                    keyboardController?.hide()
                    if (apiKeyDraft.isNotBlank()) {
                        onSaveApiKey(apiKeyDraft)
                        apiKeyDraft = ""
                        apiKeyVisible = false
                    }
                },
                onClear = {
                    keyboardController?.hide()
                    apiKeyDraft = ""
                    onClearApiKey()
                }
            )

            Spacer(modifier = Modifier.height(22.dp))

            // Offline Personal Memory viewer & delete controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.memory_section_title).uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 1.4.sp,
                        color = TextWhisper
                    )
                )
                if (savedMemories.isNotEmpty()) {
                    Text(
                        text = "${savedMemories.size}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = AmberChampagne.copy(alpha = 0.85f)
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (savedMemories.isEmpty()) {
                Text(
                    text = stringResource(R.string.memory_empty_hint),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = TextWhisper
                    ),
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    savedMemories.take(10).forEach { memory ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(ObsidianGlass)
                                .border(0.6.dp, ObsidianGlassBorder.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                                .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = memory.key.uppercase(),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            letterSpacing = 0.9.sp,
                                            color = AmberRadiance.copy(alpha = 0.9f)
                                        ),
                                        maxLines = 1
                                    )
                                    Text(
                                        text = memory.formattedTime,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 9.5.sp,
                                            color = TextWhisper
                                        ),
                                        maxLines = 1
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = memory.value,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 12.5.sp,
                                        color = TextPrimary.copy(alpha = 0.88f)
                                    ),
                                    maxLines = 2
                                )
                            }
                            IconButton(
                                onClick = { onDeleteMemory(memory.id) },
                                modifier = Modifier.testTag("delete_memory_${memory.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.cd_delete_memory),
                                    tint = TextSecondary.copy(alpha = 0.7f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(ObsidianElevated)
                    .border(0.75.dp, ObsidianGlassBorder.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                    .clickable {
                        onDismiss()
                        onPlayBriefing()
                    }
                    .testTag("settings_play_briefing_button")
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.action_play_briefing),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = AmberChampagne
                )
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(AmberRadiance.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = AmberRadiance,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (checked) AmberRadiance.copy(alpha = 0.14f) else ObsidianGlass),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) AmberRadiance else MercurySilver,
                modifier = Modifier.size(18.dp)
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = TextSecondary.copy(alpha = 0.7f)
                )
            )
        }

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianVoid,
                checkedTrackColor = AmberRadiance,
                checkedBorderColor = AmberRadiance,
                uncheckedThumbColor = MercuryPearl.copy(alpha = 0.75f),
                uncheckedTrackColor = ObsidianElevated,
                uncheckedBorderColor = ObsidianGlassBorder
            )
        )
    }
}

@Composable
private fun LanguageSegmentChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) AmberRadiance.copy(alpha = 0.20f) else Color.Transparent,
        label = "lang_chip_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) AmberRadiance.copy(alpha = 0.55f) else Color.Transparent,
        label = "lang_chip_border"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) AmberChampagne else TextSecondary,
        label = "lang_chip_text"
    )

    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .border(0.75.dp, borderColor, RoundedCornerShape(50))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                fontSize = 13.sp,
                color = textColor
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun GeminiApiKeySection(
    draft: String,
    visible: Boolean,
    userApiKeyMasked: String,
    hasBuildConfigApiKey: Boolean,
    feedback: String,
    onDraftChanged: (String) -> Unit,
    onToggleVisible: () -> Unit,
    onSave: () -> Unit,
    onClear: () -> Unit
) {
    val hasSavedUserKey = userApiKeyMasked.isNotBlank()
    val statusText = when {
        hasSavedUserKey -> stringResource(R.string.api_key_status_saved, userApiKeyMasked)
        hasBuildConfigApiKey -> stringResource(R.string.api_key_status_build)
        else -> stringResource(R.string.api_key_status_missing)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Key,
                contentDescription = null,
                tint = if (hasSavedUserKey || hasBuildConfigApiKey) AmberRadiance else TextWhisper,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = stringResource(R.string.api_key_section_title).uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    letterSpacing = 1.4.sp,
                    color = TextWhisper
                )
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = statusText,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 11.5.sp,
                color = if (hasSavedUserKey || hasBuildConfigApiKey) {
                    AmberChampagne.copy(alpha = 0.85f)
                } else {
                    TextSecondary.copy(alpha = 0.72f)
                }
            ),
            modifier = Modifier.testTag("api_key_status_text")
        )

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = draft,
            onValueChange = onDraftChanged,
            singleLine = true,
            placeholder = {
                Text(
                    text = if (hasSavedUserKey) {
                        stringResource(R.string.api_key_saved_placeholder)
                    } else {
                        stringResource(R.string.api_key_placeholder)
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        color = TextWhisper
                    )
                )
            },
            visualTransformation = if (visible) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { onSave() }),
            trailingIcon = {
                IconButton(
                    onClick = onToggleVisible,
                    modifier = Modifier.testTag("api_key_visibility_toggle")
                ) {
                    Icon(
                        imageVector = if (visible) {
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
                unfocusedBorderColor = ObsidianGlassBorder.copy(alpha = 0.6f),
                focusedContainerColor = ObsidianGlass,
                unfocusedContainerColor = ObsidianGlass,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                cursorColor = AmberRadiance
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("gemini_api_key_input")
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val canSave = draft.isNotBlank()
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (canSave) AmberRadiance.copy(alpha = 0.22f) else ObsidianGlass
                    )
                    .border(
                        0.75.dp,
                        if (canSave) AmberRadiance.copy(alpha = 0.6f) else ObsidianGlassBorder.copy(alpha = 0.4f),
                        RoundedCornerShape(14.dp)
                    )
                    .clickable(enabled = canSave, onClick = onSave)
                    .testTag("save_api_key_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.api_key_save_action),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (canSave) AmberChampagne else TextWhisper
                    )
                )
            }

            if (hasSavedUserKey) {
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ObsidianGlass)
                        .border(0.75.dp, ObsidianGlassBorder.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .clickable(onClick = onClear)
                        .padding(horizontal = 18.dp)
                        .testTag("clear_api_key_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.api_key_clear_action),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.sp,
                            color = TextSecondary
                        )
                    )
                }
            }
        }

        if (feedback.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = feedback,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    color = AmberChampagne.copy(alpha = 0.9f)
                ),
                modifier = Modifier.testTag("api_key_feedback_text")
            )
        }
    }
}

