package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AmberChampagne
import com.example.ui.theme.AmberRadiance
import com.example.ui.theme.MercuryPearl
import com.example.ui.theme.ObsidianGlassBorder
import com.example.ui.theme.ObsidianGlassHighlight
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun GlassPillMicBar(
    mode: OrbMode,
    languageTag: String,
    audioLevel: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val isListening = mode == OrbMode.LISTENING
    val isActive = mode == OrbMode.LISTENING || mode == OrbMode.SPEAKING || mode == OrbMode.THINKING

    val pillShape = RoundedCornerShape(50)
    val glowAlpha by animateFloatAsState(
        targetValue = when (mode) {
            OrbMode.LISTENING -> 0.34f + audioLevel * 0.25f
            OrbMode.SPEAKING -> 0.22f
            OrbMode.THINKING -> 0.18f
            else -> 0.07f
        },
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "pill_glow_alpha"
    )
    val borderTopColor by animateColorAsState(
        targetValue = if (isListening) AmberChampagne.copy(alpha = 0.72f)
        else if (isActive) AmberRadiance.copy(alpha = 0.45f)
        else ObsidianGlassHighlight,
        label = "pill_border_top"
    )
    val borderBottomColor by animateColorAsState(
        targetValue = if (isListening) AmberRadiance.copy(alpha = 0.38f)
        else ObsidianGlassBorder.copy(alpha = 0.55f),
        label = "pill_border_bottom"
    )
    val micBgColor by animateColorAsState(
        targetValue = if (isListening) AmberRadiance else Color.White.copy(alpha = 0.10f),
        label = "mic_bg"
    )
    val micTint by animateColorAsState(
        targetValue = if (isListening) Color(0xFF0A0A0A) else MercuryPearl,
        label = "mic_tint"
    )
    val dotWidth by animateDpAsState(
        targetValue = if (isListening) (10f + audioLevel * 14f).dp else 4.dp,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "pill_live_dot"
    )

    val labelText = when (mode) {
        OrbMode.IDLE, OrbMode.ERROR -> stringResource(R.string.mic_idle_label)
        OrbMode.LISTENING -> stringResource(R.string.mic_listening_label)
        OrbMode.THINKING -> stringResource(R.string.mic_thinking_label)
        OrbMode.SPEAKING -> stringResource(R.string.mic_speaking_label)
    }

    val cdText = if (isActive) {
        stringResource(R.string.cd_mic_pill_stop)
    } else {
        stringResource(R.string.cd_mic_pill_start)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .widthIn(min = 216.dp, max = 320.dp)
                .fillMaxWidth(0.76f)
                .height(58.dp)
                .drawBehind {
                    // Subtle luminous aura beneath the spatial glass pill
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                (if (isActive) AmberRadiance else MercuryPearl).copy(alpha = glowAlpha),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.5f),
                            radius = size.width * 0.68f
                        ),
                        radius = size.width * 0.68f,
                        center = Offset(size.width * 0.5f, size.height * 0.5f)
                    )
                }
                .clip(pillShape)
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isListening) 0.13f else 0.08f),
                            Color(0xFF0E0E12).copy(alpha = 0.86f)
                        )
                    )
                )
                .border(
                    width = 0.9.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(borderTopColor, borderBottomColor)
                    ),
                    shape = pillShape
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(color = AmberRadiance.copy(alpha = 0.25f))
                ) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
                .semantics { contentDescription = cdText }
                .testTag("mic_pill_button")
                .padding(start = 10.dp, end = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(micBgColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when (mode) {
                        OrbMode.LISTENING -> Icons.Rounded.Stop
                        OrbMode.SPEAKING -> Icons.Rounded.GraphicEq
                        else -> Icons.Rounded.Mic
                    },
                    contentDescription = null,
                    tint = micTint,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            AnimatedContent(
                targetState = labelText,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                modifier = Modifier.weight(1f),
                label = "mic_pill_label"
            ) { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.35.sp,
                        color = if (isListening) AmberChampagne else TextPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isListening) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .height(4.dp)
                        .width(dotWidth)
                        .clip(RoundedCornerShape(50))
                        .background(AmberRadiance)
                )
            } else if (languageTag.isNotBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = languageTag,
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 1.0.sp,
                        color = TextSecondary.copy(alpha = 0.55f)
                    ),
                    maxLines = 1
                )
            }
        }
    }
}
