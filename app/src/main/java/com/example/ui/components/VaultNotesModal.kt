package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.VaultNoteEntry
import com.example.ui.theme.AmberChampagne
import com.example.ui.theme.AmberRadiance
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianGlass
import com.example.ui.theme.ObsidianGlassBorder
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SoftError
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextWhisper

enum class VaultScreenType {
    MEMORY_VAULT,
    QUICK_NOTES
}

@Composable
fun VaultNotesFullScreen(
    type: VaultScreenType,
    entries: List<VaultNoteEntry>,
    onAdd: (String) -> Unit,
    onEdit: (id: String, newText: String) -> Unit,
    onDelete: (id: String) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    var searchQuery by remember { mutableStateOf("") }
    var editingEntry by remember { mutableStateOf<VaultNoteEntry?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val filtered = remember(entries, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) entries else entries.filter { it.text.lowercase().contains(q) }
    }

    val isMemory = type == VaultScreenType.MEMORY_VAULT
    val title = stringResource(if (isMemory) R.string.memory_vault_title else R.string.quick_notes_title)
    val subtitle = stringResource(if (isMemory) R.string.memory_vault_subtitle else R.string.quick_notes_subtitle)
    val emptyTitle = stringResource(if (isMemory) R.string.memory_vault_empty else R.string.quick_notes_empty)
    val emptyHint = stringResource(if (isMemory) R.string.memory_vault_empty_hint else R.string.quick_notes_empty_hint)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .testTag(if (isMemory) "memory_vault_screen" else "quick_notes_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(AmberRadiance.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isMemory) Icons.Outlined.Psychology else Icons.Outlined.StickyNote2,
                        contentDescription = null,
                        tint = AmberRadiance,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            color = TextWhisper
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("vault_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = TextSecondary
                    )
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = TextWhisper,
                        modifier = Modifier.size(18.dp)
                    )
                },
                placeholder = {
                    Text(
                        text = stringResource(R.string.vault_search_placeholder),
                        style = MaterialTheme.typography.bodyMedium.copy(color = TextWhisper, fontSize = 13.sp)
                    )
                },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AmberRadiance.copy(alpha = 0.7f),
                    unfocusedBorderColor = ObsidianGlassBorder.copy(alpha = 0.55f),
                    focusedContainerColor = ObsidianGlass,
                    unfocusedContainerColor = ObsidianGlass,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = AmberRadiance
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .testTag("vault_search_input")
            )

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = emptyTitle,
                            style = MaterialTheme.typography.titleMedium.copy(color = TextSecondary),
                            fontSize = 15.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = emptyHint,
                            style = MaterialTheme.typography.bodyMedium.copy(color = TextWhisper),
                            fontSize = 12.5.sp
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id }) { entry ->
                        VaultEntryCard(
                            entry = entry,
                            onEditClick = { editingEntry = entry },
                            onDeleteClick = { onDelete(entry.id) }
                        )
                    }
                    item { Spacer(modifier = Modifier.height(84.dp)) }
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddDialog = true },
            containerColor = AmberRadiance,
            contentColor = ObsidianVoid,
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 24.dp, bottom = 24.dp)
                .testTag("vault_add_fab")
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = stringResource(if (isMemory) R.string.memory_add_title else R.string.note_add_title)
            )
        }
    }

    if (showAddDialog) {
        EntryEditorDialog(
            title = stringResource(if (isMemory) R.string.memory_add_title else R.string.note_add_title),
            initialText = "",
            placeholder = stringResource(if (isMemory) R.string.memory_editor_placeholder else R.string.note_editor_placeholder),
            confirmLabel = stringResource(R.string.wiz_save_action),
            onDismiss = { showAddDialog = false },
            onConfirm = { text ->
                onAdd(text)
                showAddDialog = false
            }
        )
    }

    editingEntry?.let { current ->
        EntryEditorDialog(
            title = stringResource(if (isMemory) R.string.memory_edit_title else R.string.note_edit_title),
            initialText = current.text,
            placeholder = stringResource(if (isMemory) R.string.memory_editor_placeholder else R.string.note_editor_placeholder),
            confirmLabel = stringResource(R.string.wiz_save_action),
            onDismiss = { editingEntry = null },
            onConfirm = { updated ->
                onEdit(current.id, updated)
                editingEntry = null
            }
        )
    }
}

@Composable
private fun VaultEntryCard(
    entry: VaultNoteEntry,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(ObsidianElevated)
            .border(0.75.dp, ObsidianGlassBorder.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
            .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.text,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 14.5.sp,
                        lineHeight = 20.sp,
                        color = TextPrimary
                    )
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = entry.formattedTimestamp(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        color = AmberChampagne.copy(alpha = 0.72f)
                    )
                )
            }

            IconButton(
                onClick = onEditClick,
                modifier = Modifier.testTag("vault_edit_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = stringResource(R.string.action_edit),
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier.testTag("vault_delete_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.action_delete),
                    tint = SoftError.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun EntryEditorDialog(
    title: String,
    initialText: String,
    placeholder: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var draft by remember(initialText) { mutableStateOf(initialText) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF101116),
        titleContentColor = TextPrimary,
        textContentColor = TextPrimary,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 17.sp
                )
            )
        },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                minLines = 2,
                maxLines = 5,
                placeholder = {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium.copy(color = TextWhisper, fontSize = 13.sp)
                    )
                },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AmberRadiance.copy(alpha = 0.75f),
                    unfocusedBorderColor = ObsidianGlassBorder.copy(alpha = 0.55f),
                    focusedContainerColor = ObsidianGlass,
                    unfocusedContainerColor = ObsidianGlass,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = AmberRadiance
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vault_editor_input")
            )
        },
        confirmButton = {
            TextButton(
                enabled = draft.isNotBlank(),
                onClick = { onConfirm(draft.trim()) },
                modifier = Modifier.testTag("vault_editor_save")
            ) {
                Text(
                    text = confirmLabel,
                    color = if (draft.isNotBlank()) AmberChampagne else TextWhisper
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.action_close),
                    color = TextSecondary
                )
            }
        }
    )
}
