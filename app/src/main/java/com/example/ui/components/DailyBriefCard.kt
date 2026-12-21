package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Wallet
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.VaultNoteEntry
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianGlass
import com.example.ui.theme.PanguCyan
import com.example.ui.theme.PanguCyanGlow
import com.example.ui.theme.PanguPurple
import com.example.ui.theme.PanguPurpleGlow
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextWhisper
import com.example.background.LocalReminder

data class DailyBriefUiData(
    val greeting: String = "",
    val city: String = "Madurai",
    val weatherLine: String = "",
    val isWeatherLoading: Boolean = false,
    val batteryPercent: Int = 100,
    val activeReminders: List<LocalReminder> = emptyList(),
    val latestNotes: List<VaultNoteEntry> = emptyList()
)

@Composable
fun DailyBriefCard(
    visible: Boolean,
    data: DailyBriefUiData,
    onToggleLight: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenExpenses: () -> Unit,
    onReadBrief: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { -it / 4 },
        exit = fadeOut() + slideOutVertically { -it / 4 },
        modifier = modifier
    ) {
        val cardShape = RoundedCornerShape(24.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .clip(cardShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            PanguCyanGlow.copy(alpha = 0.24f),
                            ObsidianElevated.copy(alpha = 0.96f),
                            PanguPurpleGlow.copy(alpha = 0.24f)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            PanguCyan.copy(alpha = 0.55f),
                            PanguPurple.copy(alpha = 0.55f)
                        )
                    ),
                    shape = cardShape
                )
                .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 10.dp)
                .testTag("daily_brief_card")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(listOf(PanguCyan, PanguPurple))
                                )
                        )
                        Text(
                            text = stringResource(R.string.daily_brief_title).uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                letterSpacing = 1.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = PanguCyan
                            )
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = data.greeting,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("daily_brief_dismiss")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_daily_brief_dismiss),
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Live weather & battery badges
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 10.dp, top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val weatherDisplay = when {
                    data.weatherLine.isNotBlank() -> data.weatherLine
                    data.isWeatherLoading -> stringResource(R.string.daily_brief_weather_loading)
                    else -> "${data.city} • ${stringResource(R.string.daily_brief_weather_unavailable)}"
                }
                BriefMetaBadge(
                    icon = Icons.Outlined.WbSunny,
                    text = weatherDisplay,
                    tint = PanguCyan,
                    modifier = Modifier.weight(1f)
                )
                BriefMetaBadge(
                    icon = Icons.Outlined.BatteryStd,
                    text = stringResource(R.string.daily_brief_battery, data.batteryPercent),
                    tint = PanguPurple
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Reminders & Latest 2 Notes compact summary
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Alarm,
                            contentDescription = null,
                            tint = PanguCyan.copy(alpha = 0.85f),
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = stringResource(R.string.daily_brief_reminders_label),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                color = TextWhisper
                            )
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    if (data.activeReminders.isEmpty()) {
                        Text(
                            text = stringResource(R.string.daily_brief_no_reminders),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.5.sp,
                                color = TextSecondary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        data.activeReminders.take(2).forEach { reminder ->
                            Text(
                                text = "• ${reminder.message} (${reminder.formattedTime()})",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 11.5.sp,
                                    color = TextPrimary.copy(alpha = 0.90f)
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.StickyNote2,
                            contentDescription = null,
                            tint = PanguPurple.copy(alpha = 0.85f),
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = stringResource(R.string.daily_brief_notes_label),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                color = TextWhisper
                            )
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    if (data.latestNotes.isEmpty()) {
                        Text(
                            text = stringResource(R.string.daily_brief_no_notes),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.5.sp,
                                color = TextSecondary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        data.latestNotes.take(2).forEach { note ->
                            Text(
                                text = "• ${note.text}",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 11.5.sp,
                                    color = TextPrimary.copy(alpha = 0.90f)
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Quick 1-tap action chips (48.dp touch targets)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(end = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BriefActionChip(
                    icon = Icons.Rounded.VolumeUp,
                    label = stringResource(R.string.daily_brief_chip_speak),
                    accent = PanguCyan,
                    onClick = onReadBrief,
                    testTag = "brief_chip_read"
                )
                BriefActionChip(
                    icon = Icons.Outlined.Lightbulb,
                    label = stringResource(R.string.daily_brief_chip_light),
                    accent = PanguPurple,
                    onClick = onToggleLight,
                    testTag = "brief_chip_light"
                )
                BriefActionChip(
                    icon = Icons.Outlined.StickyNote2,
                    label = stringResource(R.string.daily_brief_chip_notes),
                    accent = PanguCyan,
                    onClick = onOpenNotes,
                    testTag = "brief_chip_notes"
                )
                BriefActionChip(
                    icon = Icons.Outlined.Wallet,
                    label = stringResource(R.string.daily_brief_chip_expenses),
                    accent = PanguPurple,
                    onClick = onOpenExpenses,
                    testTag = "brief_chip_expenses"
                )
            }
        }
    }
}

@Composable
private fun BriefMetaBadge(
    icon: ImageVector,
    text: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(ObsidianGlass)
            .border(0.75.dp, tint.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                color = TextPrimary.copy(alpha = 0.92f)
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BriefActionChip(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.05f))
            .border(0.75.dp, accent.copy(alpha = 0.42f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.5.sp,
                color = TextPrimary
            ),
            maxLines = 1
        )
    }
}
