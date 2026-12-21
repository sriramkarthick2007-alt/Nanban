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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.MarkChatUnread
import androidx.compose.material.icons.outlined.MicNone
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.RingVolume
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.VolumeMute
import androidx.compose.material.icons.outlined.WaterDrop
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.example.background.LocalReminder
import com.example.data.GeminiVoice
import com.example.data.PanguPersona
import com.example.data.SpeechLanguage
import com.example.data.VoicePreferences
import com.example.data.VoiceStyle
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
    userApiKeyMasked: String,
    hasBuildConfigApiKey: Boolean,
    apiKeyFeedback: String,
    onSaveApiKey: (String) -> Unit,
    onClearApiKey: () -> Unit,
    onAutoGreetChanged: (Boolean) -> Unit,
    onReadNotificationsChanged: (Boolean) -> Unit,
    onPrivacyModeChanged: (Boolean) -> Unit,
    onLiveModeChanged: (Boolean) -> Unit,
    onBriefModeChanged: (Boolean) -> Unit,
    onBatteryAlertsChanged: (Boolean) -> Unit,
    onAnnounceCallsChanged: (Boolean) -> Unit,
    onUserNameSaved: (String) -> Unit,
    onWakeWordChanged: (Boolean) -> Unit,
    onLanguageSelected: (SpeechLanguage) -> Unit,
    onVoiceStyleSelected: (VoiceStyle) -> Unit,
    onGeminiVoiceSelected: (GeminiVoice) -> Unit,
    onSpeechRateChanged: (Float) -> Unit,
    onSpeechPitchChanged: (Float) -> Unit,
    onTestTamilVoice: () -> Unit = {},
    onPersonaSelected: (PanguPersona) -> Unit,
    onWeatherCitySaved: (String) -> Unit,
    todayExpenseTotal: Double,
    onOpenExpensesHabits: () -> Unit,
    wizBulbIp: String,
    wizFeedback: String,
    onSaveWizIp: (String) -> Unit,
    onTestWizLight: () -> Unit,
    isAmbientRainPlaying: Boolean,
    sleepTimerMinutes: Int,
    onToggleAmbientRain: () -> Unit,
    onSleepTimerSelected: (Int) -> Unit,
    memoryCount: Int,
    notesCount: Int,
    activeReminders: List<LocalReminder>,
    onOpenMemoryVault: () -> Unit,
    onOpenQuickNotes: () -> Unit,
    onCancelReminder: (Int) -> Unit,
    backupFeedback: String,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onPlayBriefing: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val keyboardController = LocalSoftwareKeyboardController.current
    var apiKeyDraft by remember { mutableStateOf("") }
    var apiKeyVisible by remember { mutableStateOf(false) }
    var userNameDraft by remember(preferences.userName) { mutableStateOf(preferences.userName) }
    var userNameSavedFeedback by remember { mutableStateOf(false) }
    var cityDraft by remember(preferences.weatherCity) { mutableStateOf(preferences.weatherCity) }
    var wizIpDraft by remember(wizBulbIp) { mutableStateOf(wizBulbIp) }
    var rateDraft by remember(preferences.speechRate) { mutableFloatStateOf(preferences.speechRate) }
    var pitchDraft by remember(preferences.speechPitch) { mutableFloatStateOf(preferences.speechPitch) }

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
                icon = Icons.Outlined.GraphicEq,
                title = stringResource(R.string.setting_live_mode_title),
                description = stringResource(R.string.setting_live_mode_desc),
                checked = preferences.liveConversationMode,
                onCheckedChange = onLiveModeChanged,
                testTag = "toggle_live_mode"
            )

            HorizontalDivider(
                color = Color.White.copy(alpha = 0.06f),
                thickness = 0.75.dp,
                modifier = Modifier.padding(vertical = 4.dp)
            )

            SettingsToggleRow(
                icon = Icons.Outlined.VolumeMute,
                title = stringResource(R.string.setting_brief_mode_title),
                description = stringResource(R.string.setting_brief_mode_desc),
                checked = preferences.briefModeEnabled,
                onCheckedChange = onBriefModeChanged,
                testTag = "toggle_brief_mode"
            )

            HorizontalDivider(
                color = Color.White.copy(alpha = 0.06f),
                thickness = 0.75.dp,
                modifier = Modifier.padding(vertical = 4.dp)
            )

            SettingsToggleRow(
                icon = Icons.Outlined.BatteryChargingFull,
                title = stringResource(R.string.setting_battery_alerts_title),
                description = stringResource(R.string.setting_battery_alerts_desc),
                checked = preferences.batteryAlertsEnabled,
                onCheckedChange = onBatteryAlertsChanged,
                testTag = "toggle_battery_alerts"
            )

            HorizontalDivider(
                color = Color.White.copy(alpha = 0.06f),
                thickness = 0.75.dp,
                modifier = Modifier.padding(vertical = 4.dp)
            )

            SettingsToggleRow(
                icon = Icons.Outlined.RingVolume,
                title = stringResource(R.string.setting_announce_calls_title),
                description = stringResource(R.string.setting_announce_calls_desc),
                checked = preferences.announceIncomingCalls,
                onCheckedChange = onAnnounceCallsChanged,
                testTag = "toggle_announce_calls"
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
                    label = stringResource(R.string.lang_tanglish),
                    selected = preferences.speechLanguage == SpeechLanguage.TANGLISH,
                    onClick = { onLanguageSelected(SpeechLanguage.TANGLISH) },
                    modifier = Modifier
                        .weight(1.15f)
                        .testTag("lang_tanglish_chip")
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

            // Voice Style selector (Device TTS vs Gemini Live Voice)
            Text(
                text = stringResource(R.string.setting_voice_style_title).uppercase(),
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
                    label = stringResource(R.string.voice_style_device_tts),
                    selected = preferences.voiceStyle == VoiceStyle.DEVICE_TTS,
                    onClick = { onVoiceStyleSelected(VoiceStyle.DEVICE_TTS) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("voice_style_device_tts")
                )
                LanguageSegmentChip(
                    label = stringResource(R.string.voice_style_gemini_live),
                    selected = preferences.voiceStyle == VoiceStyle.GEMINI_LIVE,
                    onClick = { onVoiceStyleSelected(VoiceStyle.GEMINI_LIVE) },
                    modifier = Modifier
                        .weight(1.15f)
                        .testTag("voice_style_gemini_live")
                )
            }

            if (preferences.voiceStyle == VoiceStyle.GEMINI_LIVE) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.setting_gemini_voice_title).uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 1.2.sp,
                        fontSize = 10.sp,
                        color = TextWhisper.copy(alpha = 0.85f)
                    ),
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(50))
                        .background(ObsidianGlass)
                        .border(0.75.dp, ObsidianGlassBorder.copy(alpha = 0.45f), RoundedCornerShape(50))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    GeminiVoice.entries.forEach { voice ->
                        LanguageSegmentChip(
                            label = voice.label,
                            selected = preferences.geminiVoice == voice,
                            onClick = { onGeminiVoiceSelected(voice) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("gemini_voice_${voice.voiceName.lowercase()}")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Device TTS Speed & Pitch tuning (also powers automatic offline/fallback speech)
            VoiceSliderRow(
                label = stringResource(R.string.setting_voice_speed_title),
                valueText = String.format(java.util.Locale.US, "%.2fx", rateDraft),
                value = rateDraft,
                valueRange = 0.8f..1.3f,
                onValueChange = { rateDraft = it },
                onValueChangeFinished = { onSpeechRateChanged(rateDraft) },
                testTag = "slider_voice_speed"
            )

            Spacer(modifier = Modifier.height(8.dp))

            VoiceSliderRow(
                label = stringResource(R.string.setting_voice_pitch_title),
                valueText = String.format(java.util.Locale.US, "%.2fx", pitchDraft),
                value = pitchDraft,
                valueRange = 0.8f..1.2f,
                onValueChange = { pitchDraft = it },
                onValueChangeFinished = { onSpeechPitchChanged(pitchDraft) },
                testTag = "slider_voice_pitch"
            )

            Spacer(modifier = Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ObsidianGlass)
                    .border(0.75.dp, AmberRadiance.copy(alpha = 0.42f), RoundedCornerShape(14.dp))
                    .clickable(onClick = onTestTamilVoice)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .testTag("test_tamil_voice_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.test_tamil_voice_button),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = AmberChampagne
                    )
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Voice Persona selector (Normal Pangu / Study Mentor / Mass Mode)
            Text(
                text = stringResource(R.string.setting_persona_title).uppercase(),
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
                PanguPersona.entries.forEach { persona ->
                    val shortLabel = when (persona) {
                        PanguPersona.NORMAL -> "Normal"
                        PanguPersona.STUDY_MENTOR -> "Mentor"
                        PanguPersona.MASS_MODE -> "Mass"
                    }
                    LanguageSegmentChip(
                        label = shortLabel,
                        selected = preferences.persona == persona,
                        onClick = { onPersonaSelected(persona) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("persona_chip_${persona.id}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Weather City setting (Open-Meteo keyless, zero GPS permissions)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Cloud,
                    contentDescription = null,
                    tint = Color(0xFF22D3EE),
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = stringResource(R.string.setting_weather_city_title).uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 1.4.sp,
                        color = TextWhisper
                    )
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.setting_weather_city_status, preferences.weatherCity),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 11.5.sp,
                    color = TextSecondary.copy(alpha = 0.72f)
                )
            )
            Spacer(modifier = Modifier.height(10.dp))
            val cityChanged = cityDraft.trim().isNotEmpty() && cityDraft.trim() != preferences.weatherCity.trim()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = cityDraft,
                    onValueChange = { cityDraft = it },
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.setting_weather_city_placeholder),
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, color = TextWhisper)
                        )
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        keyboardController?.hide()
                        onWeatherCitySaved(cityDraft)
                    }),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF22D3EE).copy(alpha = 0.75f),
                        unfocusedBorderColor = ObsidianGlassBorder.copy(alpha = 0.6f),
                        focusedContainerColor = ObsidianGlass,
                        unfocusedContainerColor = ObsidianGlass,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = Color(0xFF22D3EE)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("weather_city_input")
                )
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (cityChanged) AmberRadiance.copy(alpha = 0.22f) else ObsidianGlass)
                        .border(
                            0.75.dp,
                            if (cityChanged) AmberRadiance.copy(alpha = 0.6f) else ObsidianGlassBorder.copy(alpha = 0.4f),
                            RoundedCornerShape(14.dp)
                        )
                        .clickable(enabled = cityChanged) {
                            keyboardController?.hide()
                            onWeatherCitySaved(cityDraft)
                        }
                        .padding(horizontal = 18.dp)
                        .testTag("save_weather_city_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.wiz_save_action),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (cityChanged) AmberChampagne else TextWhisper
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Offline Rain / Sleep Sounds controls
            SleepSoundsSection(
                isPlaying = isAmbientRainPlaying,
                timerMinutes = sleepTimerMinutes,
                onTogglePlay = onToggleAmbientRain,
                onTimerSelected = onSleepTimerSelected
            )

            Spacer(modifier = Modifier.height(22.dp))

            // Philips WiZ Smart Bulb local UDP control settings
            WizBulbSection(
                draft = wizIpDraft,
                savedIp = wizBulbIp,
                feedback = wizFeedback,
                onDraftChanged = { wizIpDraft = it },
                onSave = {
                    keyboardController?.hide()
                    onSaveWizIp(wizIpDraft)
                },
                onTestLight = {
                    keyboardController?.hide()
                    onTestWizLight()
                }
            )

            Spacer(modifier = Modifier.height(22.dp))

            // Personal Memory Vault & Offline Quick Notes entry rows
            VaultMenuRow(
                icon = Icons.Outlined.Psychology,
                title = stringResource(R.string.memory_vault_title),
                description = stringResource(R.string.settings_vault_row_desc, memoryCount),
                onClick = onOpenMemoryVault,
                testTag = "settings_open_memory_vault"
            )

            HorizontalDivider(
                color = Color.White.copy(alpha = 0.06f),
                thickness = 0.75.dp,
                modifier = Modifier.padding(vertical = 4.dp)
            )

            VaultMenuRow(
                icon = Icons.Outlined.StickyNote2,
                title = stringResource(R.string.quick_notes_title),
                description = stringResource(R.string.settings_notes_row_desc, notesCount),
                onClick = onOpenQuickNotes,
                testTag = "settings_open_quick_notes"
            )

            HorizontalDivider(
                color = Color.White.copy(alpha = 0.06f),
                thickness = 0.75.dp,
                modifier = Modifier.padding(vertical = 4.dp)
            )

            val todayFormatted = if (todayExpenseTotal % 1.0 == 0.0) {
                todayExpenseTotal.toInt().toString()
            } else {
                String.format(java.util.Locale.US, "%.0f", todayExpenseTotal)
            }
            VaultMenuRow(
                icon = Icons.Outlined.AccountBalanceWallet,
                title = stringResource(R.string.expenses_habits_title),
                description = stringResource(R.string.settings_expenses_row_desc, todayFormatted),
                onClick = onOpenExpensesHabits,
                testTag = "settings_open_expenses_habits"
            )

            if (activeReminders.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.reminders_section_title).uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 1.4.sp,
                        color = TextWhisper
                    ),
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                activeReminders.forEach { reminder ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ObsidianGlass)
                            .border(0.75.dp, ObsidianGlassBorder.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Alarm,
                            contentDescription = null,
                            tint = AmberRadiance,
                            modifier = Modifier.size(16.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = reminder.message,
                                style = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary, fontSize = 13.sp),
                                maxLines = 1
                            )
                            Text(
                                text = reminder.formattedTime(),
                                style = MaterialTheme.typography.labelSmall.copy(color = AmberChampagne.copy(alpha = 0.78f), fontSize = 11.sp)
                            )
                        }
                        IconButton(onClick = { onCancelReminder(reminder.id) }) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = stringResource(R.string.action_delete),
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // 1-Click Local Backup (Export / Import JSON via Storage Access Framework — zero permissions)
            LocalBackupSection(
                feedback = backupFeedback,
                onExport = onExportBackup,
                onImport = onImportBackup
            )

            Spacer(modifier = Modifier.height(22.dp))

            // Personalized user name section for warm greetings
            UserNameSection(
                draft = userNameDraft,
                savedName = preferences.userName,
                showSavedFeedback = userNameSavedFeedback,
                onDraftChanged = {
                    userNameDraft = it
                    userNameSavedFeedback = false
                },
                onSave = {
                    keyboardController?.hide()
                    onUserNameSaved(userNameDraft.trim())
                    userNameSavedFeedback = true
                }
            )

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
private fun VoiceSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    testTag: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.5.sp,
                    color = TextPrimary.copy(alpha = 0.9f)
                )
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    letterSpacing = 0.4.sp,
                    color = AmberChampagne
                )
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = AmberRadiance,
                activeTrackColor = AmberRadiance,
                inactiveTrackColor = ObsidianGlassBorder.copy(alpha = 0.45f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
    }
}

@Composable
private fun SleepSoundsSection(
    isPlaying: Boolean,
    timerMinutes: Int,
    onTogglePlay: () -> Unit,
    onTimerSelected: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.WaterDrop,
                contentDescription = null,
                tint = if (isPlaying) AmberRadiance else TextWhisper,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = stringResource(R.string.sleep_sounds_section_title).uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    letterSpacing = 1.4.sp,
                    color = TextWhisper
                )
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = stringResource(R.string.sleep_sounds_subtitle),
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 11.5.sp,
                color = TextSecondary.copy(alpha = 0.72f)
            )
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1.3f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (isPlaying) AmberRadiance.copy(alpha = 0.22f) else ObsidianGlass
                    )
                    .border(
                        0.75.dp,
                        if (isPlaying) AmberRadiance.copy(alpha = 0.6f) else ObsidianGlassBorder.copy(alpha = 0.5f),
                        RoundedCornerShape(14.dp)
                    )
                    .clickable(onClick = onTogglePlay)
                    .testTag("sleep_rain_toggle_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isPlaying) {
                        stringResource(R.string.sleep_sounds_stop)
                    } else {
                        stringResource(R.string.sleep_sounds_start)
                    },
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (isPlaying) AmberChampagne else TextPrimary
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(ObsidianGlass)
                .border(0.75.dp, ObsidianGlassBorder.copy(alpha = 0.45f), RoundedCornerShape(50))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            LanguageSegmentChip(
                label = stringResource(R.string.sleep_timer_15m),
                selected = timerMinutes == 15,
                onClick = { onTimerSelected(15) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("sleep_timer_15m")
            )
            LanguageSegmentChip(
                label = stringResource(R.string.sleep_timer_30m),
                selected = timerMinutes == 30,
                onClick = { onTimerSelected(30) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("sleep_timer_30m")
            )
            LanguageSegmentChip(
                label = stringResource(R.string.sleep_timer_off),
                selected = timerMinutes == 0,
                onClick = { onTimerSelected(0) },
                modifier = Modifier
                    .weight(1.1f)
                    .testTag("sleep_timer_off")
            )
        }
    }
}

@Composable
private fun WizBulbSection(
    draft: String,
    savedIp: String,
    feedback: String,
    onDraftChanged: (String) -> Unit,
    onSave: () -> Unit,
    onTestLight: () -> Unit
) {
    val hasSavedIp = savedIp.isNotBlank()
    val hasChanges = draft.trim() != savedIp.trim()
    val statusText = when {
        feedback.isNotBlank() -> feedback
        hasSavedIp -> stringResource(R.string.wiz_status_saved, savedIp)
        else -> stringResource(R.string.wiz_status_unset)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Lightbulb,
                contentDescription = null,
                tint = if (hasSavedIp) AmberRadiance else TextWhisper,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = stringResource(R.string.wiz_section_title).uppercase(),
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
                color = if (hasSavedIp || feedback.isNotBlank()) {
                    AmberChampagne.copy(alpha = 0.85f)
                } else {
                    TextSecondary.copy(alpha = 0.72f)
                }
            ),
            modifier = Modifier.testTag("wiz_status_text")
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = onDraftChanged,
                singleLine = true,
                placeholder = {
                    Text(
                        text = stringResource(R.string.wiz_ip_placeholder),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.sp,
                            color = TextWhisper
                        )
                    )
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { onSave() }),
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
                    .weight(1f)
                    .testTag("wiz_ip_input")
            )

            Box(
                modifier = Modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (hasChanges) AmberRadiance.copy(alpha = 0.22f) else ObsidianGlass
                    )
                    .border(
                        0.75.dp,
                        if (hasChanges) AmberRadiance.copy(alpha = 0.6f) else ObsidianGlassBorder.copy(alpha = 0.4f),
                        RoundedCornerShape(14.dp)
                    )
                    .clickable(enabled = hasChanges, onClick = onSave)
                    .padding(horizontal = 18.dp)
                    .testTag("wiz_save_ip_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.wiz_save_action),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (hasChanges) AmberChampagne else TextWhisper
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(ObsidianElevated)
                .border(0.75.dp, ObsidianGlassBorder.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                .clickable(onClick = onTestLight)
                .testTag("wiz_test_light_button"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.wiz_test_light_action),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (hasSavedIp) AmberChampagne else TextSecondary
                )
            )
        }
    }
}

@Composable
private fun VaultMenuRow(
    icon: ImageVector,
    title: String,
    description: String,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(AmberRadiance.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = AmberRadiance,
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
                    color = TextSecondary.copy(alpha = 0.72f)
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
}

@Composable
private fun LocalBackupSection(
    feedback: String,
    onExport: () -> Unit,
    onImport: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.SaveAlt,
                contentDescription = null,
                tint = AmberRadiance,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = stringResource(R.string.backup_section_title).uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    letterSpacing = 1.4.sp,
                    color = TextWhisper
                )
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = if (feedback.isNotBlank()) feedback else stringResource(R.string.backup_section_subtitle),
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 11.5.sp,
                color = if (feedback.isNotBlank()) {
                    AmberChampagne.copy(alpha = 0.88f)
                } else {
                    TextSecondary.copy(alpha = 0.72f)
                }
            ),
            modifier = Modifier.testTag("backup_status_text")
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ObsidianElevated)
                    .border(0.75.dp, ObsidianGlassBorder.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                    .clickable(onClick = onExport)
                    .testTag("backup_export_button"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SaveAlt,
                        contentDescription = null,
                        tint = AmberChampagne,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.backup_export_action),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary
                        ),
                        maxLines = 1
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ObsidianGlass)
                    .border(0.75.dp, ObsidianGlassBorder.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                    .clickable(onClick = onImport)
                    .testTag("backup_import_button"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.UploadFile,
                        contentDescription = null,
                        tint = MercurySilver,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.backup_import_action),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun UserNameSection(
    draft: String,
    savedName: String,
    showSavedFeedback: Boolean,
    onDraftChanged: (String) -> Unit,
    onSave: () -> Unit
) {
    val hasSavedName = savedName.isNotBlank()
    val statusText = if (hasSavedName) {
        stringResource(R.string.user_name_status_saved, savedName)
    } else {
        stringResource(R.string.user_name_status_unset)
    }
    val hasChanges = draft.trim() != savedName.trim()

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.PersonOutline,
                contentDescription = null,
                tint = if (hasSavedName) AmberRadiance else TextWhisper,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = stringResource(R.string.user_name_section_title).uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    letterSpacing = 1.4.sp,
                    color = TextWhisper
                )
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = if (showSavedFeedback) {
                stringResource(R.string.user_name_saved_feedback)
            } else {
                statusText
            },
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 11.5.sp,
                color = if (hasSavedName || showSavedFeedback) {
                    AmberChampagne.copy(alpha = 0.85f)
                } else {
                    TextSecondary.copy(alpha = 0.72f)
                }
            ),
            modifier = Modifier.testTag("user_name_status_text")
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = onDraftChanged,
                singleLine = true,
                placeholder = {
                    Text(
                        text = stringResource(R.string.user_name_placeholder),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.sp,
                            color = TextWhisper
                        )
                    )
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { onSave() }),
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
                    .weight(1f)
                    .testTag("user_name_input")
            )

            Box(
                modifier = Modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (hasChanges) AmberRadiance.copy(alpha = 0.22f) else ObsidianGlass
                    )
                    .border(
                        0.75.dp,
                        if (hasChanges) AmberRadiance.copy(alpha = 0.6f) else ObsidianGlassBorder.copy(alpha = 0.4f),
                        RoundedCornerShape(14.dp)
                    )
                    .clickable(enabled = hasChanges, onClick = onSave)
                    .padding(horizontal = 18.dp)
                    .testTag("save_user_name_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.user_name_save_action),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (hasChanges) AmberChampagne else TextWhisper
                    )
                )
            }
        }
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

