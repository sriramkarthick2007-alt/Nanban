package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.ui.components.AuroraMercuryRing
import com.example.ui.components.DebugRouterPill
import com.example.ui.components.GlassPillMicBar
import com.example.ui.components.OrbMode
import com.example.ui.components.SettingsModalSheet
import com.example.ui.components.TranscriptSheet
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

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.onMicPillTapped(hasAudioPermission = true)
        } else {
            viewModel.onPermissionDenied()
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

    BackHandler(enabled = state.isDebugPillExpanded || state.isTranscriptExpanded) {
        if (state.isDebugPillExpanded) {
            viewModel.collapseDebugPill()
        } else {
            viewModel.collapseTranscriptSheet()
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
                val maxOrbTarget = if (state.isTranscriptExpanded) {
                    minOf(maxWidth, totalHeight * 0.34f, 200.dp)
                } else {
                    minOf(maxWidth, totalHeight * 0.62f, 340.dp)
                }
                val animatedOrbSize by animateDpAsState(
                    targetValue = maxOrbTarget,
                    animationSpec = spring(
                        dampingRatio = 0.80f,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "orb_responsive_size"
                )
                val maxSheetListHeight = (totalHeight * 0.42f).coerceIn(150.dp, 320.dp)

                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .weight(if (state.isTranscriptExpanded) 0.45f else 1f, fill = true)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(animatedOrbSize)
                                .aspectRatio(1f)
                                .semantics { contentDescription = cdAuroraOrb }
                                .pointerInput(Unit) {
                                    detectTapGestures(
                                        onTap = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            viewModel.playMorningBriefing()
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

                    // Live whispers stay clean and uncluttered when transcript sheet is collapsed
                    AnimatedVisibility(visible = !state.isTranscriptExpanded) {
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
                                        color = AmberChampagne.copy(alpha = 0.85f),
                                        fontSize = 13.sp,
                                        lineHeight = 19.sp
                                    ),
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .padding(bottom = 8.dp)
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
                                        color = TextPrimary.copy(alpha = 0.88f),
                                        fontSize = 14.sp,
                                        lineHeight = 21.sp
                                    ),
                                    textAlign = TextAlign.Center,
                                    maxLines = 3,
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
                    }

                    // Minimal greeting & Madurai whisper
                    val primaryHeading = when (state.orbMode) {
                        OrbMode.LISTENING -> stringResource(R.string.status_state_listening)
                        OrbMode.THINKING -> stringResource(R.string.status_state_thinking)
                        OrbMode.SPEAKING -> stringResource(R.string.status_state_speaking)
                        OrbMode.IDLE, OrbMode.ERROR -> stringResource(R.string.greeting_title)
                    }

                    AnimatedContent(
                        targetState = primaryHeading,
                        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
                        label = "greeting_heading"
                    ) { heading ->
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

                    Spacer(modifier = Modifier.height(6.dp))

                    // Scrollable frosted-glass transcript sheet directly below the liquid orb
                    TranscriptSheet(
                        entries = state.transcriptEntries,
                        expanded = state.isTranscriptExpanded,
                        maxExpandedHeight = maxSheetListHeight,
                        onToggleExpanded = viewModel::toggleTranscriptSheet,
                        onExpand = viewModel::expandTranscriptSheet,
                        onCollapse = viewModel::collapseTranscriptSheet,
                        onClear = viewModel::clearTranscript,
                        onReplayEntry = viewModel::replayTranscriptEntry
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Very bottom edge: single delicate glowing frosted-glass pill microphone bar
            GlassPillMicBar(
                mode = state.orbMode,
                languageTag = state.preferences.speechLanguage.label,
                audioLevel = state.audioLevel,
                onClick = requestMicAndListen
            )

            Spacer(modifier = Modifier.height(22.dp))
        }

        if (state.showSettings) {
            SettingsModalSheet(
                preferences = state.preferences,
                earphonesConnected = state.earphonesConnected,
                notificationAccessGranted = state.notificationAccessGranted,
                wakeServiceRunning = state.wakeServiceRunning,
                savedMemories = state.savedMemories,
                userApiKeyMasked = state.userApiKeyMasked,
                hasBuildConfigApiKey = state.hasBuildConfigApiKey,
                apiKeyFeedback = state.apiKeyFeedback,
                onSaveApiKey = viewModel::saveApiKey,
                onClearApiKey = viewModel::clearApiKey,
                onAutoGreetChanged = viewModel::setAutoGreet,
                onReadNotificationsChanged = viewModel::setReadNotificationsAloud,
                onPrivacyModeChanged = viewModel::setPrivacyMode,
                onWakeWordChanged = { enabled ->
                    if (enabled) onRequestStartWakeService() else onStopWakeService()
                },
                onDeleteMemory = viewModel::deleteMemory,
                onLanguageSelected = viewModel::setSpeechLanguage,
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
    }
}
