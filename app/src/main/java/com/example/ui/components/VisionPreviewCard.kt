package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AmberChampagne
import com.example.ui.theme.AmberRadiance
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianGlass
import com.example.ui.theme.ObsidianGlassBorder
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextWhisper

@Composable
fun VisionPreviewCard(
    bitmap: Bitmap,
    isBusy: Boolean,
    onQuickAction: (String) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val explainPrompt = stringResource(R.string.vision_prompt_explain)
    val readTextPrompt = stringResource(R.string.vision_prompt_read_text)
    val translatePrompt = stringResource(R.string.vision_prompt_translate_ta)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 480.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(ObsidianElevated)
            .border(0.75.dp, AmberRadiance.copy(alpha = 0.28f), RoundedCornerShape(20.dp))
            .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 8.dp)
            .testTag("vision_preview_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = stringResource(R.string.cd_vision_preview),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(0.75.dp, ObsidianGlassBorder.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.vision_card_title),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextPrimary
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.vision_card_hint),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        color = TextWhisper
                    )
                )
            }

            IconButton(
                onClick = onRemove,
                modifier = Modifier.testTag("vision_remove_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.cd_vision_remove),
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VisionQuickChip(
                label = stringResource(R.string.vision_chip_explain),
                enabled = !isBusy,
                onClick = { onQuickAction(explainPrompt) },
                testTag = "vision_chip_explain"
            )
            VisionQuickChip(
                label = stringResource(R.string.vision_chip_read_text),
                enabled = !isBusy,
                onClick = { onQuickAction(readTextPrompt) },
                testTag = "vision_chip_read_text"
            )
            VisionQuickChip(
                label = stringResource(R.string.vision_chip_translate_ta),
                enabled = !isBusy,
                onClick = { onQuickAction(translatePrompt) },
                testTag = "vision_chip_translate"
            )
        }
    }
}

@Composable
private fun VisionQuickChip(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .background(ObsidianGlass)
            .border(0.75.dp, AmberRadiance.copy(alpha = 0.4f), RoundedCornerShape(50))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                color = if (enabled) AmberChampagne else TextWhisper
            ),
            maxLines = 1
        )
    }
}
