package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AmberChampagne
import com.example.ui.theme.AmberRadiance
import com.example.ui.theme.MercuryMist
import com.example.ui.theme.MercuryPearl
import com.example.ui.theme.MercurySilver
import com.example.ui.theme.ObsidianGlassBorder
import com.example.ui.theme.ObsidianGlassHighlight
import com.example.ui.theme.PanguCyan
import com.example.ui.theme.PanguPurple
import com.example.ui.theme.SoftError
import com.example.ui.theme.TextFaint
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextWhisper

enum class TranscriptRole {
    USER,
    ASSISTANT,
    BRIEFING,
    AGENT_STEPS,
    LOG
}

data class TranscriptEntry(
    val id: String,
    val role: TranscriptRole,
    val text: String,
    val timestampLabel: String,
    val languageLabel: String = "",
    val isError: Boolean = false
)

@Composable
fun TranscriptSheet(
    entries: List<TranscriptEntry>,
    expanded: Boolean,
    maxExpandedHeight: Dp,
    onToggleExpanded: () -> Unit,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    onClear: () -> Unit,
    onReplayEntry: (TranscriptEntry) -> Unit,
    modifier: Modifier = Modifier,
    isModal: Boolean = false,
    speakingEntryId: String? = null,
    onSaveToNote: (TranscriptEntry) -> Unit = {},
    onToggleSpeakEntry: (TranscriptEntry) -> Unit = onReplayEntry
) {
    val haptics = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val sheetShape = RoundedCornerShape(28.dp)

    LaunchedEffect(entries.size, entries.lastOrNull()?.text, expanded) {
        if (expanded && entries.isNotEmpty()) {
            listState.animateScrollToItem(entries.lastIndex)
        }
    }

    val cdToggle = if (expanded) {
        stringResource(R.string.cd_transcript_collapse)
    } else {
        stringResource(R.string.cd_transcript_expand)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .clip(sheetShape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF141418).copy(alpha = if (expanded) 0.90f else 0.56f),
                        Color(0xFF09090C).copy(alpha = if (expanded) 0.94f else 0.62f)
                    )
                )
            )
            .border(
                width = 0.85.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        if (expanded) ObsidianGlassHighlight else ObsidianGlassBorder,
                        ObsidianGlassBorder.copy(alpha = 0.28f)
                    )
                ),
                shape = sheetShape
            )
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = 0.82f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
            .testTag("transcript_sheet")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header / Drag Handle — always >= 48.dp touch target
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .pointerInput(expanded) {
                        var accumulated = 0f
                        detectVerticalDragGestures(
                            onDragStart = { accumulated = 0f },
                            onVerticalDrag = { _, dragAmount ->
                                accumulated += dragAmount
                            },
                            onDragEnd = {
                                if (accumulated < -36f && !expanded) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onExpand()
                                } else if (accumulated > 36f && expanded) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onCollapse()
                                }
                            }
                        )
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(color = AmberRadiance.copy(alpha = 0.16f))
                    ) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleExpanded()
                    }
                    .semantics { contentDescription = cdToggle }
                    .padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
                    .testTag("transcript_sheet_header"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(
                                    if (entries.isNotEmpty()) AmberRadiance else MercuryMist.copy(alpha = 0.55f)
                                )
                        )
                        Text(
                            text = stringResource(R.string.transcript_title).uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                letterSpacing = 1.6.sp,
                                color = if (expanded) AmberChampagne else TextSecondary.copy(alpha = 0.80f)
                            ),
                            maxLines = 1
                        )
                        if (entries.isNotEmpty()) {
                            Text(
                                text = "${entries.size}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    letterSpacing = 0.4.sp,
                                    color = TextWhisper
                                ),
                                maxLines = 1
                            )
                        }
                    }

                    AnimatedVisibility(visible = !expanded && entries.isNotEmpty()) {
                        val latest = entries.lastOrNull()
                        Text(
                            text = latest?.text.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 12.sp,
                                color = TextWhisper
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp, start = 13.dp)
                        )
                    }
                }

                if (expanded && entries.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onClear()
                        },
                        modifier = Modifier.testTag("transcript_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteSweep,
                            contentDescription = stringResource(R.string.cd_transcript_clear),
                            tint = TextSecondary.copy(alpha = 0.72f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (isModal) {
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCollapse()
                        },
                        modifier = Modifier.testTag("history_modal_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_history_close),
                            tint = MercurySilver,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowUp,
                            contentDescription = null,
                            tint = if (expanded) AmberChampagne else MercurySilver.copy(alpha = 0.75f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Expanded scrollable conversation & voice log feed
            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        color = Color.White.copy(alpha = 0.06f),
                        thickness = 0.75.dp
                    )

                    AnimatedContent(
                        targetState = entries.isEmpty(),
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "transcript_body_state"
                    ) { isEmpty ->
                        if (isEmpty) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 132.dp, max = maxExpandedHeight)
                                    .padding(horizontal = 24.dp, vertical = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.GraphicEq,
                                    contentDescription = null,
                                    tint = MercuryMist.copy(alpha = 0.45f),
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = stringResource(R.string.transcript_empty_title),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 14.sp,
                                        color = TextSecondary
                                    )
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.transcript_empty_hint),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 12.sp,
                                        color = TextWhisper
                                    ),
                                    maxLines = 2
                                )
                            }
                        } else {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 120.dp, max = maxExpandedHeight)
                                    .testTag("transcript_lazy_list"),
                                contentPadding = PaddingValues(
                                    horizontal = 18.dp,
                                    vertical = 12.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(
                                    items = entries,
                                    key = { it.id }
                                ) { entry ->
                                    TranscriptEntryRow(
                                        entry = entry,
                                        isSpeakingThis = speakingEntryId == entry.id,
                                        onReplay = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onToggleSpeakEntry(entry)
                                        },
                                        onSaveToNote = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSaveToNote(entry)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TranscriptEntryRow(
    entry: TranscriptEntry,
    isSpeakingThis: Boolean,
    onReplay: () -> Unit,
    onSaveToNote: () -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    var copiedRecently by remember(entry.id) { mutableStateOf(false) }

    val isPlayable = entry.role == TranscriptRole.ASSISTANT || entry.role == TranscriptRole.BRIEFING
    val roleLabel = when (entry.role) {
        TranscriptRole.USER -> stringResource(R.string.transcript_role_you)
        TranscriptRole.ASSISTANT -> stringResource(R.string.transcript_role_ai)
        TranscriptRole.BRIEFING -> stringResource(R.string.transcript_role_briefing)
        TranscriptRole.AGENT_STEPS -> stringResource(R.string.agent_steps_label)
        TranscriptRole.LOG -> stringResource(R.string.transcript_role_log)
    }
    val accentColor = when {
        entry.isError -> SoftError
        entry.role == TranscriptRole.USER -> MercuryPearl
        entry.role == TranscriptRole.AGENT_STEPS -> PanguCyan
        entry.role == TranscriptRole.ASSISTANT -> PanguCyan
        entry.role == TranscriptRole.BRIEFING -> PanguPurple
        else -> MercuryMist
    }

    if (entry.role == TranscriptRole.AGENT_STEPS) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(PanguCyan.copy(alpha = 0.12f), PanguPurple.copy(alpha = 0.12f))
                    )
                )
                .border(
                    width = 0.75.dp,
                    brush = Brush.horizontalGradient(
                        listOf(PanguCyan.copy(alpha = 0.42f), PanguPurple.copy(alpha = 0.42f))
                    ),
                    shape = RoundedCornerShape(14.dp)
                )
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = PanguCyan,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = entry.text,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    color = TextPrimary.copy(alpha = 0.92f)
                )
            )
        }
        return
    }

    val cdReplay = stringResource(R.string.cd_transcript_replay)
    val rowModifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .background(
            when {
                entry.isError -> SoftError.copy(alpha = 0.08f)
                entry.role == TranscriptRole.USER -> Color.White.copy(alpha = 0.04f)
                entry.role == TranscriptRole.BRIEFING -> PanguPurple.copy(alpha = 0.09f)
                entry.role == TranscriptRole.ASSISTANT -> PanguCyan.copy(alpha = 0.07f)
                else -> Color.Transparent
            }
        )
        .let { base ->
            if (isPlayable) {
                base
                    .border(
                        width = 0.75.dp,
                        color = if (entry.role == TranscriptRole.BRIEFING) {
                            PanguPurple.copy(alpha = 0.25f)
                        } else {
                            PanguCyan.copy(alpha = 0.22f)
                        },
                        shape = RoundedCornerShape(16.dp)
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(color = PanguCyan.copy(alpha = 0.18f)),
                        onClick = onReplay
                    )
                    .semantics { contentDescription = cdReplay }
            } else {
                base
            }
        }
        .padding(horizontal = 14.dp, vertical = 11.dp)

    Column(modifier = rowModifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = roleLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 1.2.sp,
                        fontWeight = FontWeight.Medium,
                        color = accentColor.copy(alpha = 0.90f)
                    )
                )
                if (entry.languageLabel.isNotBlank()) {
                    Text(
                        text = entry.languageLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 0.6.sp,
                            color = TextFaint
                        )
                    )
                }
            }

            Text(
                text = entry.timestampLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    letterSpacing = 0.4.sp,
                    color = TextWhisper
                )
            )
        }

        Spacer(modifier = Modifier.height(5.dp))

        Text(
            text = entry.text,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                color = when {
                    entry.isError -> SoftError.copy(alpha = 0.92f)
                    entry.role == TranscriptRole.LOG -> TextWhisper
                    else -> TextPrimary.copy(alpha = 0.92f)
                }
            )
        )

        if (isPlayable) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HistoryMiniAction(
                    icon = if (isSpeakingThis) Icons.Rounded.Stop else Icons.Rounded.VolumeUp,
                    label = stringResource(
                        if (isSpeakingThis) R.string.rich_action_stop else R.string.rich_action_read_aloud
                    ),
                    tint = if (isSpeakingThis) AmberChampagne else PanguCyan,
                    onClick = onReplay
                )
                HistoryMiniAction(
                    icon = Icons.Outlined.BookmarkAdd,
                    label = stringResource(R.string.rich_action_save_note),
                    tint = PanguPurple,
                    onClick = onSaveToNote
                )
                HistoryMiniAction(
                    icon = Icons.Outlined.ContentCopy,
                    label = stringResource(
                        if (copiedRecently) R.string.rich_action_copied else R.string.rich_action_copy
                    ),
                    tint = MercurySilver,
                    onClick = {
                        clipboardManager.setText(AnnotatedString(entry.text))
                        copiedRecently = true
                    }
                )
            }
        }
    }
}

@Composable
private fun HistoryMiniAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint.copy(alpha = 0.88f),
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                color = tint.copy(alpha = 0.90f)
            ),
            maxLines = 1
        )
    }
}
