package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.SpeechLanguage
import com.example.data.TimeGreeting
import com.example.ui.components.AuroraMercuryRing
import com.example.ui.components.DailyBriefCard
import com.example.ui.components.DebugRouterPill
import com.example.ui.components.ExpensesHabitsFullScreen
import com.example.ui.components.GlassPillMicBar
import com.example.ui.components.OrbMode
import com.example.ui.components.SettingsModalSheet
import android.os.Build
import com.example.ui.components.TranscriptSheet
import com.example.ui.components.VaultNotesFullScreen
import com.example.ui.components.VaultScreenType
import com.example.ui.components.VisionPreviewCard
import com.example.ui.components.WelcomeSetupDialog
import com.example.ui.theme.ObsidianGlass
import com.example.ui.theme.ObsidianGlassBorder
import com.example.ui.theme.AmberChampagne
import com.example.ui.theme.AmberRadiance
import com.example.ui.theme.MercuryPearl
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SoftError
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextWhisper

@Composable
fun AssistantScreen(
    viewModel: AssistantViewModel,
    onRequestStartWakeService: () -> Unit = {},
    onStopWakeService: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current

    // Keep screen awake ONLY while Pangu is actively Listening, Thinking, or Speaking.
    val shouldKeepScreenOn = state.orbMode == OrbMode.LISTENING ||
        state.orbMode == OrbMode.THINKING ||
        state.orbMode == OrbMode.SPEAKING
    DisposableEffect(context, shouldKeepScreenOn) {
        val window = (context as? Activity)?.window
        if (shouldKeepScreenOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.onMicPillTapped(hasAudioPermission = true)
        } else {
            viewModel.onPermissionDenied()
        }
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onContactsPermissionResult(granted)
    }

    val callPhonePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onCallPhonePermissionResult(granted)
    }

    val announceCallsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val phoneGranted = results[Manifest.permission.READ_PHONE_STATE] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        if (phoneGranted) {
            viewModel.setAnnounceIncomingCalls(true)
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val takePicturePreviewLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            viewModel.onImageBitmapCaptured(bitmap)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            takePicturePreviewLauncher.launch(null)
        } else {
            viewModel.onCameraPermissionDenied()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onImageUriSelected(uri)
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackup(uri)
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importBackup(uri)
        }
    }

    val onCameraButtonTapped = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            takePicturePreviewLauncher.launch(null)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(state.cameraLaunchNonce) {
        if (state.cameraLaunchNonce > 0) {
            onCameraButtonTapped()
        }
    }

    LaunchedEffect(state.permissionRequestNonce) {
        val pendingType = state.pendingPermissionType ?: return@LaunchedEffect
        viewModel.onPermissionPromptLaunched()
        when (pendingType) {
            CommsPermissionType.READ_CONTACTS ->
                contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
            CommsPermissionType.CALL_PHONE ->
                callPhonePermissionLauncher.launch(Manifest.permission.CALL_PHONE)
            CommsPermissionType.POST_NOTIFICATIONS ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
        }
    }

    val requestMicAndListen = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.onMicPillTapped(hasAudioPermission = true)
        } else if (state.orbMode != OrbMode.IDLE && state.orbMode != OrbMode.ERROR) {
            viewModel.onMicPillTapped(hasAudioPermission = true)
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val cdAuroraOrb = stringResource(R.string.cd_aurora_orb)

    BackHandler(enabled = state.isDebugPillExpanded || state.showHistoryModal || state.showDailyBrief) {
        when {
            state.showHistoryModal -> viewModel.closeHistoryModal()
            state.showDailyBrief -> viewModel.dismissDailyBrief()
            else -> viewModel.collapseDebugPill()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.openSettings()
                    }
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Ultra-minimal header: "Personal AI" + discreet corner settings dot (48.dp touch target)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.header_title),
                    style = MaterialTheme.typography.labelMedium.copy(
                        letterSpacing = 2.0.sp,
                        fontWeight = FontWeight.Normal,
                        color = TextWhisper
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 4.dp)
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    val liveOn = state.preferences.liveConversationMode
                    val livePulse = rememberInfiniteTransition(label = "live_badge_pulse")
                        .animateFloat(
                            initialValue = 0.45f,
                            targetValue = 1.0f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(900),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "live_dot_alpha"
                        ).value
                    val cdLiveToggle = stringResource(R.string.cd_live_mode_toggle)
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(bounded = true, color = AmberRadiance.copy(alpha = 0.22f))
                            ) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.setLiveConversationMode(!liveOn)
                            }
                            .semantics { contentDescription = cdLiveToggle }
                            .padding(horizontal = 10.dp)
                            .testTag("header_live_mode_toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(
                                    if (liveOn) AmberRadiance.copy(alpha = livePulse)
                                    else MercuryPearl.copy(alpha = 0.28f)
                                )
                        )
                        Text(
                            text = stringResource(R.string.live_badge_label),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                letterSpacing = 1.4.sp,
                                fontWeight = if (liveOn) FontWeight.Medium else FontWeight.Normal,
                                color = if (liveOn) AmberChampagne else TextWhisper.copy(alpha = 0.52f)
                            )
                        )
                    }

                    val cdHistory = stringResource(R.string.cd_history_open)
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.openHistoryModal()
                        },
                        modifier = Modifier
                            .semantics { contentDescription = cdHistory }
                            .testTag("header_history_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.History,
                            contentDescription = null,
                            tint = MercuryPearl.copy(alpha = 0.72f),
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    val cdSettings = stringResource(R.string.cd_settings_dot)
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.openSettings()
                        },
                        modifier = Modifier
                            .semantics { contentDescription = cdSettings }
                            .testTag("settings_corner_dot")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (state.preferences.privacyModeEarphonesOnly) {
                                        AmberRadiance
                                    } else {
                                        MercuryPearl.copy(alpha = 0.55f)
                                    }
                                )
                        )
                    }
                }
            }

            // Subtle collapsible developer JSON router pill
            DebugRouterPill(
                routedCommand = state.latestRoutedCommand,
                expanded = state.isDebugPillExpanded,
                isBusy = state.orbMode == OrbMode.THINKING,
                onToggleExpanded = viewModel::toggleDebugPill,
                onSendCommand = viewModel::submitTextCommand,
                modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
            )

            // Responsive spatial stage housing the orb + scrollable transcript sheet
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val totalHeight = maxHeight
                val maxOrbTarget = minOf(maxWidth, totalHeight * 0.64f, 360.dp)
                val animatedOrbSize by animateDpAsState(
                    targetValue = maxOrbTarget,
                    animationSpec = spring(
                        dampingRatio = 0.80f,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "orb_responsive_size"
                )

                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f, fill = true)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(animatedOrbSize)
                                .aspectRatio(1f)
                                .semantics { contentDescription = cdAuroraOrb }
                                .pointerInput(state.orbMode) {
                                    detectTapGestures(
                                        onTap = {
                                            if (state.orbMode == OrbMode.SPEAKING || state.orbMode == OrbMode.THINKING) {
                                                // Barge-in: immediately interrupt TTS and start listening!
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                val granted = ContextCompat.checkSelfPermission(
                                                    context,
                                                    Manifest.permission.RECORD_AUDIO
                                                ) == PackageManager.PERMISSION_GRANTED
                                                if (granted) {
                                                    viewModel.bargeInAndListen(hasAudioPermission = true)
                                                } else {
                                                    viewModel.onMicPillTapped(hasAudioPermission = false)
                                                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                }
                                            } else {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                viewModel.playMorningBriefing()
                                            }
                                        },
                                        onDoubleTap = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            viewModel.openSettings()
                                        }
                                    )
                                }
                                .testTag("aurora_voice_orb"),
                            contentAlignment = Alignment.Center
                        ) {
                            AuroraMercuryRing(
                                mode = state.orbMode,
                                audioLevel = state.audioLevel,
                                speechBeat = state.speechBeat,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    // Pure Voice-First live 1–2 line captions (subtitle of user & Pangu)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 460.dp)
                            .padding(horizontal = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AnimatedVisibility(
                            visible = state.liveTranscript.isNotBlank(),
                            enter = fadeIn(tween(220)) + slideInVertically { it / 3 },
                            exit = fadeOut(tween(180)) + slideOutVertically { it / 3 }
                        ) {
                            Text(
                                text = "“${state.liveTranscript}”",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = AmberChampagne.copy(alpha = 0.82f),
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp
                                ),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .padding(bottom = 6.dp)
                                    .testTag("live_transcript_text")
                            )
                        }

                        AnimatedVisibility(
                            visible = state.assistantText.isNotBlank() && state.orbMode != OrbMode.LISTENING,
                            enter = fadeIn(tween(260)) + slideInVertically { it / 4 },
                            exit = fadeOut(tween(180))
                        ) {
                            Text(
                                text = state.assistantText,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    color = TextPrimary.copy(alpha = 0.90f),
                                    fontSize = 14.5.sp,
                                    lineHeight = 21.sp
                                ),
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .padding(bottom = 10.dp)
                                    .testTag("assistant_reply_text")
                            )
                        }

                            AnimatedVisibility(
                                visible = state.errorMessage.isNotBlank() && state.orbMode == OrbMode.ERROR,
                                enter = fadeIn(tween(200)),
                                exit = fadeOut(tween(160))
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = state.errorMessage,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            color = SoftError.copy(alpha = 0.90f),
                                            letterSpacing = 0.3.sp,
                                            fontSize = 12.sp
                                        ),
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .padding(bottom = if (state.isMissingApiKeyError) 4.dp else 8.dp)
                                            .testTag("error_whisper_text")
                                    )
                                    if (state.isMissingApiKeyError) {
                                        Box(
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .clip(CircleShape)
                                                .clickable {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    viewModel.openSettings()
                                                }
                                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                                .testTag("open_preferences_error_cta"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = stringResource(R.string.action_open_preferences),
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    color = AmberChampagne,
                                                    letterSpacing = 0.6.sp,
                                                    fontSize = 12.sp
                                                )
                                            )
                                    }
                                }
                            }
                        }
                    }

                    // Minimal greeting & Madurai whisper
                    val primaryHeading = when (state.orbMode) {
                        OrbMode.LISTENING -> stringResource(R.string.status_state_listening)
                        OrbMode.THINKING -> stringResource(R.string.status_state_thinking)
                        OrbMode.SPEAKING -> stringResource(R.string.status_state_speaking)
                        OrbMode.IDLE, OrbMode.ERROR -> {
                            TimeGreeting.headerTitle(
                                hourOfDay = state.currentHourOfDay,
                                language = state.preferences.speechLanguage,
                                rawUserName = state.preferences.userName
                            )
                        }
                    }

                    AnimatedContent(
                        targetState = primaryHeading,
                        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
                        label = "greeting_heading"
                    ) { heading ->
                        val isActiveMode = state.orbMode == OrbMode.LISTENING ||
                            state.orbMode == OrbMode.THINKING ||
                            state.orbMode == OrbMode.SPEAKING
                        val dotPulse = rememberInfiniteTransition(label = "mode_dot_pulse")
                            .animateFloat(
                                initialValue = 0.35f,
                                targetValue = 1.0f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(if (state.orbMode == OrbMode.THINKING) 550 else 750),
                                    repeatMode = RepeatMode.Reverse
                                ),
                                label = "mode_dot_alpha"
                            ).value
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            if (isActiveMode) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when (state.orbMode) {
                                                OrbMode.LISTENING -> AmberRadiance.copy(alpha = dotPulse)
                                                OrbMode.SPEAKING -> AmberChampagne.copy(alpha = dotPulse)
                                                else -> MercuryPearl.copy(alpha = dotPulse)
                                            }
                                        )
                                )
                            }
                            Text(
                                text = heading,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Normal,
                                    letterSpacing = 0.4.sp,
                                    color = if (state.orbMode == OrbMode.LISTENING || state.orbMode == OrbMode.SPEAKING) {
                                        AmberChampagne
                                    } else {
                                        TextPrimary.copy(alpha = 0.92f)
                                    }
                                ),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier.testTag("greeting_title")
                            )
                        }
                    }

                    val whisperLine = when {
                        state.noticeText.isNotBlank() -> state.noticeText
                        state.notificationSummary.totalCount > 0 -> {
                            val count = state.notificationSummary.totalCount
                            val label = if (count == 1) "update" else "updates"
                            "Madurai 32° • $count $label"
                        }
                        else -> stringResource(R.string.briefing_whisper)
                    }
                    val cdBriefing = stringResource(R.string.cd_briefing_whisper)

                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(bounded = true, color = AmberRadiance.copy(alpha = 0.2f))
                            ) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.playMorningBriefing()
                            }
                            .semantics { contentDescription = cdBriefing }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("briefing_whisper_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = whisperLine,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 11.sp,
                                letterSpacing = 0.85.sp,
                                color = if (state.noticeText.isNotBlank()) {
                                    AmberRadiance.copy(alpha = 0.80f)
                                } else {
                                    TextSecondary.copy(alpha = 0.56f)
                                }
                            ),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Attached photo preview card with Explain / Read Text / Translate to Tamil chips
            AnimatedVisibility(
                visible = state.attachedImageBitmap != null,
                enter = fadeIn(tween(200)) + slideInVertically { it / 3 },
                exit = fadeOut(tween(160)) + slideOutVertically { it / 3 }
            ) {
                state.attachedImageBitmap?.let { bmp ->
                    VisionPreviewCard(
                        bitmap = bmp,
                        isBusy = state.isAnalyzingImage || state.orbMode == OrbMode.THINKING,
                        onQuickAction = viewModel::analyzeAttachedImage,
                        onRemove = viewModel::clearAttachedImage,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                }
            }

            // Very bottom edge: Camera icon + glowing frosted-glass mic pill + zero-permission Photo Picker icon
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val cdCamera = stringResource(R.string.cd_vision_camera)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(ObsidianGlass)
                        .border(0.75.dp, ObsidianGlassBorder.copy(alpha = 0.55f), CircleShape)
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCameraButtonTapped()
                        }
                        .semantics { contentDescription = cdCamera }
                        .testTag("vision_camera_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PhotoCamera,
                        contentDescription = null,
                        tint = MercuryPearl.copy(alpha = 0.85f),
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    GlassPillMicBar(
                        mode = state.orbMode,
                        languageTag = "",
                        audioLevel = state.audioLevel,
                        onClick = requestMicAndListen
                    )
                }

                val cdGallery = stringResource(R.string.cd_vision_gallery)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(ObsidianGlass)
                        .border(0.75.dp, ObsidianGlassBorder.copy(alpha = 0.55f), CircleShape)
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        .semantics { contentDescription = cdGallery }
                        .testTag("vision_gallery_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PhotoLibrary,
                        contentDescription = null,
                        tint = MercuryPearl.copy(alpha = 0.85f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Whisper-minimal 3-way language toggle (EN / TA / Tanglish) with 48.dp touch targets
            val cdLanguageToggle = stringResource(R.string.cd_language_toggle)
            Row(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .semantics { contentDescription = cdLanguageToggle }
                    .testTag("main_language_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                SpeechLanguage.entries.forEachIndexed { index, lang ->
                    val selected = state.preferences.speechLanguage == lang
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(bounded = true, color = AmberRadiance.copy(alpha = 0.22f))
                            ) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.setSpeechLanguage(lang)
                            }
                            .padding(horizontal = 12.dp)
                            .testTag("main_lang_${lang.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = lang.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                letterSpacing = 0.9.sp,
                                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                                color = if (selected) AmberChampagne else TextWhisper.copy(alpha = 0.65f)
                            ),
                            maxLines = 1
                        )
                    }
                    if (index < SpeechLanguage.entries.lastIndex) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                color = TextWhisper.copy(alpha = 0.35f)
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }

        if (state.showSettings) {
            SettingsModalSheet(
                preferences = state.preferences,
                earphonesConnected = state.earphonesConnected,
                notificationAccessGranted = state.notificationAccessGranted,
                wakeServiceRunning = state.wakeServiceRunning,
                userApiKeyMasked = state.userApiKeyMasked,
                hasBuildConfigApiKey = state.hasBuildConfigApiKey,
                apiKeyFeedback = state.apiKeyFeedback,
                onSaveApiKey = viewModel::saveApiKey,
                onClearApiKey = viewModel::clearApiKey,
                onAutoGreetChanged = viewModel::setAutoGreet,
                onReadNotificationsChanged = viewModel::setReadNotificationsAloud,
                onPrivacyModeChanged = viewModel::setPrivacyMode,
                onLiveModeChanged = viewModel::setLiveConversationMode,
                onBriefModeChanged = viewModel::setBriefModeEnabled,
                onBatteryAlertsChanged = viewModel::setBatteryAlertsEnabled,
                onAnnounceCallsChanged = { enabled ->
                    if (!enabled) {
                        viewModel.setAnnounceIncomingCalls(false)
                    } else {
                        val hasPhone = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.READ_PHONE_STATE
                        ) == PackageManager.PERMISSION_GRANTED
                        val hasContacts = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.READ_CONTACTS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasPhone && hasContacts) {
                            viewModel.setAnnounceIncomingCalls(true)
                        } else {
                            val needed = buildList {
                                if (!hasPhone) add(Manifest.permission.READ_PHONE_STATE)
                                if (!hasContacts) add(Manifest.permission.READ_CONTACTS)
                            }
                            announceCallsPermissionLauncher.launch(needed.toTypedArray())
                        }
                    }
                },
                onUserNameSaved = viewModel::setUserName,
                onWakeWordChanged = { enabled ->
                    if (enabled) onRequestStartWakeService() else onStopWakeService()
                },
                onLanguageSelected = viewModel::setSpeechLanguage,
                onVoiceStyleSelected = viewModel::setVoiceStyle,
                onGeminiVoiceSelected = viewModel::setGeminiVoice,
                onSpeechRateChanged = viewModel::setSpeechRate,
                onSpeechPitchChanged = viewModel::setSpeechPitch,
                onTestTamilVoice = viewModel::testTamilVoice,
                onPersonaSelected = viewModel::setPersona,
                onWeatherCitySaved = viewModel::setWeatherCity,
                todayExpenseTotal = state.todayExpenseTotal,
                onOpenExpensesHabits = viewModel::openExpensesScreen,
                wizBulbIp = state.wizBulbIp,
                wizFeedback = state.wizFeedback,
                onSaveWizIp = viewModel::saveWizBulbIp,
                onTestWizLight = viewModel::testWizLight,
                isAmbientRainPlaying = state.isAmbientRainPlaying,
                sleepTimerMinutes = state.sleepTimerMinutes,
                onToggleAmbientRain = viewModel::toggleAmbientRain,
                onSleepTimerSelected = viewModel::setSleepTimerMinutes,
                memoryCount = state.memoryItems.size,
                notesCount = state.quickNotes.size,
                activeReminders = state.activeReminders,
                onOpenMemoryVault = viewModel::openMemoryVault,
                onOpenQuickNotes = viewModel::openQuickNotes,
                onCancelReminder = viewModel::cancelReminder,
                backupFeedback = state.backupFeedback,
                onExportBackup = {
                    exportBackupLauncher.launch("pangu_backup.json")
                },
                onImportBackup = {
                    importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                },
                onOpenNotificationAccess = {
                    val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    try {
                        context.startActivity(intent)
                    } catch (_: Exception) {
                    }
                },
                onPlayBriefing = viewModel::playMorningBriefing,
                onDismiss = viewModel::closeSettings
            )
        }

        state.activeVaultScreen?.let { screenType ->
            when (screenType) {
                VaultScreenType.MEMORY_VAULT -> VaultNotesFullScreen(
                    type = VaultScreenType.MEMORY_VAULT,
                    entries = state.memoryItems,
                    onAdd = viewModel::addMemory,
                    onEdit = viewModel::updateMemory,
                    onDelete = viewModel::deleteMemory,
                    onClose = viewModel::closeVaultScreen
                )
                VaultScreenType.QUICK_NOTES -> VaultNotesFullScreen(
                    type = VaultScreenType.QUICK_NOTES,
                    entries = state.quickNotes,
                    onAdd = viewModel::addQuickNote,
                    onEdit = viewModel::updateQuickNote,
                    onDelete = viewModel::deleteQuickNote,
                    onClose = viewModel::closeVaultScreen
                )
            }
        }

        if (state.showDailyBrief) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f))
                    .clickable(onClick = viewModel::dismissDailyBrief)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                DailyBriefCard(
                    visible = true,
                    data = state.dailyBriefData,
                    onToggleLight = viewModel::toggleWizFromBrief,
                    onOpenNotes = {
                        viewModel.dismissDailyBrief()
                        viewModel.openQuickNotes()
                    },
                    onOpenExpenses = {
                        viewModel.dismissDailyBrief()
                        viewModel.openExpensesScreen()
                    },
                    onReadBrief = { viewModel.triggerDailyBrief(speak = true) },
                    onDismiss = viewModel::dismissDailyBrief,
                    modifier = Modifier.clickable(enabled = false) {}
                )
            }
        }

        if (state.showHistoryModal) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .clickable(onClick = viewModel::closeHistoryModal)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 18.dp, vertical = 28.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                TranscriptSheet(
                    entries = state.transcriptEntries,
                    expanded = true,
                    isModal = true,
                    speakingEntryId = state.speakingEntryId,
                    maxExpandedHeight = 520.dp,
                    onToggleExpanded = viewModel::closeHistoryModal,
                    onExpand = {},
                    onCollapse = viewModel::closeHistoryModal,
                    onClear = viewModel::clearTranscript,
                    onReplayEntry = viewModel::replayTranscriptEntry,
                    onSaveToNote = viewModel::saveEntryToNote,
                    onToggleSpeakEntry = viewModel::toggleSpeakEntry,
                    modifier = Modifier.clickable(enabled = false) {}
                )
            }
        }

        if (state.showExpensesScreen) {
            ExpensesHabitsFullScreen(
                expenses = state.expenses,
                todayTotal = state.todayExpenseTotal,
                weekTotal = state.weekExpenseTotal,
                habits = state.todayHabits,
                onAddExpense = viewModel::addManualExpense,
                onDeleteExpense = viewModel::deleteExpense,
                onAdjustWater = viewModel::adjustWater,
                onAdjustStudyHours = viewModel::adjustStudyHours,
                onClose = viewModel::closeExpensesScreen
            )
        }

        if (state.showWelcomeDialog) {
            WelcomeSetupDialog(
                initialName = state.preferences.userName,
                errorMessage = state.welcomeErrorMessage,
                onSaveAndStart = viewModel::completeWelcomeSetup
            )
        }
    }
}
