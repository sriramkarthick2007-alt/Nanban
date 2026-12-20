package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.RoutedCommand
import com.example.ui.theme.AmberChampagne
import com.example.ui.theme.AmberRadiance
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MercuryMist
import com.example.ui.theme.MercuryPearl
import com.example.ui.theme.ObsidianGlass
import com.example.ui.theme.ObsidianGlassBorder
import com.example.ui.theme.ObsidianGlassHighlight
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextWhisper

@Composable
fun DebugRouterPill(
    routedCommand: RoutedCommand?,
    expanded: Boolean,
    isBusy: Boolean,
    onToggleExpanded: () -> Unit,
    onSendCommand: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    var commandDraft by rememberSaveable { mutableStateOf("") }

    val containerShape = if (expanded) RoundedCornerShape(22.dp) else RoundedCornerShape(50)
    val cdToggle = stringResource(R.string.cd_debug_pill_toggle)

    val summaryText = when {
        routedCommand == null -> stringResource(R.string.debug_pill_waiting)
        routedCommand.target.isNotBlank() ->
            "${routedCommand.type} · ${routedCommand.action} → ${routedCommand.target}"
        else -> "${routedCommand.type} · ${routedCommand.action}"
    }

    val samples = listOf(
        stringResource(R.string.debug_sample_save_key),
        stringResource(R.string.debug_sample_save_petrol),
        stringResource(R.string.debug_sample_recall_key),
        stringResource(R.string.debug_sample_youtube),
        stringResource(R.string.debug_sample_alarm),
        stringResource(R.string.debug_sample_torch)
    )

    val submitDraft = {
        val trimmed = commandDraft.trim()
        if (trimmed.isNotEmpty() && !isBusy) {
            onSendCommand(trimmed)
            commandDraft = ""
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = 0.84f,
                    stiffness = Spring.StiffnessMediumLow
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .let { if (expanded) it.fillMaxWidth() else it }
                .clip(containerShape)
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF141418).copy(alpha = if (expanded) 0.92f else 0.50f),
                            Color(0xFF09090C).copy(alpha = if (expanded) 0.95f else 0.58f)
                        )
                    )
                )
                .border(
                    width = 0.8.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            if (expanded || routedCommand?.type == "action") {
                                AmberRadiance.copy(alpha = if (expanded) 0.48f else 0.34f)
                            } else {
                                ObsidianGlassHighlight.copy(alpha = 0.55f)
                            },
                            ObsidianGlassBorder.copy(alpha = 0.25f)
                        )
                    ),
                    shape = containerShape
                )
                .testTag("debug_router_pill")
        ) {
            // Discreet collapsible header pill (always >= 48.dp touch target)
            Row(
                modifier = Modifier
                    .let { if (expanded) it.fillMaxWidth() else it }
                    .heightIn(min = 48.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(color = AmberRadiance.copy(alpha = 0.16f))
                    ) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleExpanded()
                    }
                    .semantics { contentDescription = cdToggle }
                    .padding(start = 14.dp, end = 10.dp)
                    .testTag("debug_router_pill_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Code,
                    contentDescription = null,
                    tint = if (routedCommand?.type == "action") AmberRadiance else MercuryMist,
                    modifier = Modifier.size(14.dp)
                )

                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.5.sp,
                        letterSpacing = 0.5.sp,
                        color = if (routedCommand?.type == "action") AmberChampagne else TextWhisper
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (expanded) Modifier.weight(1f) else Modifier.widthIn(max = 220.dp)
                )

                if (expanded && routedCommand != null) {
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(routedCommand.rawJson))
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                        modifier = Modifier.testTag("debug_copy_json_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = stringResource(R.string.cd_debug_copy),
                            tint = TextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                Icon(
                    imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = TextWhisper,
                    modifier = Modifier.size(16.dp)
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                ) {
                    HorizontalDivider(
                        color = Color.White.copy(alpha = 0.06f),
                        thickness = 0.75.dp
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Structured JSON inspector box
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF060608).copy(alpha = 0.85f))
                            .border(0.6.dp, ObsidianGlassBorder.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = routedCommand?.rawJson ?: stringResource(R.string.debug_pill_empty),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                letterSpacing = 0.2.sp,
                                color = if (routedCommand != null) {
                                    AmberChampagne.copy(alpha = 0.92f)
                                } else {
                                    TextWhisper
                                }
                            ),
                            modifier = Modifier.testTag("debug_json_text")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // One-tap Tanglish / Tamil test commands for quick verification
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        samples.forEachIndexed { idx, sample ->
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(ObsidianGlass)
                                    .border(0.6.dp, ObsidianGlassBorder.copy(alpha = 0.45f), RoundedCornerShape(50))
                                    .clickable(enabled = !isBusy) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSendCommand(sample)
                                    }
                                    .padding(horizontal = 14.dp)
                                    .testTag("debug_sample_chip_$idx"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = sample,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        letterSpacing = 0.2.sp,
                                        color = if (isBusy) TextWhisper else MercuryPearl.copy(alpha = 0.85f)
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Discreet inline text input for typing any Tamil / English / Tanglish command
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.05f))
                            .border(0.7.dp, ObsidianGlassBorder.copy(alpha = 0.50f), RoundedCornerShape(50))
                            .padding(start = 16.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (commandDraft.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.debug_input_placeholder),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 12.sp,
                                        color = TextWhisper
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = commandDraft,
                                onValueChange = { commandDraft = it },
                                singleLine = true,
                                enabled = !isBusy,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 12.5.sp,
                                    color = TextPrimary
                                ),
                                cursorBrush = SolidColor(AmberRadiance),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { submitDraft() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("debug_command_input")
                            )
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        IconButton(
                            onClick = submitDraft,
                            enabled = commandDraft.isNotBlank() && !isBusy,
                            modifier = Modifier.testTag("debug_send_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (commandDraft.isNotBlank() && !isBusy) {
                                            AmberRadiance
                                        } else {
                                            Color.White.copy(alpha = 0.08f)
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = stringResource(R.string.cd_debug_send),
                                    tint = if (commandDraft.isNotBlank() && !isBusy) {
                                        Color(0xFF090909)
                                    } else {
                                        TextWhisper
                                    },
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
