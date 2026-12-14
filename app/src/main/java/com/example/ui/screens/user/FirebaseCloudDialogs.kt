package com.example.ui.screens.user

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.firebase.CheckBackup
import com.example.data.firebase.CloudNote
import com.example.ui.components.StyledText
import com.example.ui.theme.WaGreen
import com.example.util.uiStr

@Composable
internal fun SaveCheckBackupDialog(
    defaultTitle: String,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (title: String, note: String?) -> Unit
) {
    var title by remember(defaultTitle) { mutableStateOf(defaultTitle.take(120)) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { StyledText(uiStr(R.string.firebase_save_last_check_btn), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 120) title = it },
                    label = { StyledText(uiStr(R.string.firebase_title_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("firebase_backup_title_input")
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 500) note = it },
                    label = { StyledText(uiStr(R.string.firebase_note_label)) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("firebase_backup_note_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title.trim(), note.trim().ifBlank { null }) },
                enabled = title.trim().isNotEmpty() && !busy,
                colors = ButtonDefaults.buttonColors(containerColor = WaGreen, contentColor = Color(0xFF03210E)),
                modifier = Modifier.testTag("firebase_confirm_save_backup_btn")
            ) {
                StyledText(uiStr(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { StyledText(uiStr(R.string.cancel)) }
        }
    )
}

@Composable
internal fun EditBackupDialog(
    backup: CheckBackup,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (title: String, note: String) -> Unit
) {
    var title by remember(backup.id) { mutableStateOf(backup.title) }
    var note by remember(backup.id) { mutableStateOf(backup.note.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { StyledText(uiStr(R.string.firebase_edit_backup_title), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 120) title = it },
                    label = { StyledText(uiStr(R.string.firebase_title_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 500) note = it },
                    label = { StyledText(uiStr(R.string.firebase_note_label)) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title.trim(), note.trim()) },
                enabled = title.trim().isNotEmpty() && !busy,
                colors = ButtonDefaults.buttonColors(containerColor = WaGreen, contentColor = Color(0xFF03210E))
            ) {
                StyledText(uiStr(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { StyledText(uiStr(R.string.cancel)) }
        }
    )
}

@Composable
internal fun CloudNoteEditorDialog(
    existing: CloudNote?,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (title: String, content: String, category: String, pinned: Boolean) -> Unit
) {
    var title by remember(existing?.id) { mutableStateOf(existing?.title.orEmpty()) }
    var content by remember(existing?.id) { mutableStateOf(existing?.content.orEmpty()) }
    var category by remember(existing?.id) { mutableStateOf(existing?.category ?: "numbers") }
    var pinned by remember(existing?.id) { mutableStateOf(existing?.pinned ?: false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            StyledText(
                text = uiStr(if (existing == null) R.string.firebase_add_note_btn else R.string.firebase_edit_note_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 120) title = it },
                    label = { StyledText(uiStr(R.string.firebase_title_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("firebase_note_title_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = category == "numbers",
                        onClick = { category = "numbers" },
                        label = { StyledText(uiStr(R.string.firebase_cat_numbers), maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = category == "support",
                        onClick = { category = "support" },
                        label = { StyledText(uiStr(R.string.firebase_cat_support), maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = category == "backup",
                        onClick = { category = "backup" },
                        label = { StyledText(uiStr(R.string.firebase_cat_backup), maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = content,
                    onValueChange = { if (it.length <= 4000) content = it },
                    label = { StyledText(uiStr(R.string.firebase_content_label)) },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth().testTag("firebase_note_content_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StyledText(text = uiStr(R.string.firebase_pin_note), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = pinned, onCheckedChange = { pinned = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title.trim(), content.trim(), category, pinned) },
                enabled = title.trim().isNotEmpty() && content.trim().isNotEmpty() && !busy,
                colors = ButtonDefaults.buttonColors(containerColor = WaGreen, contentColor = Color(0xFF03210E)),
                modifier = Modifier.testTag("firebase_confirm_save_note_btn")
            ) {
                StyledText(uiStr(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { StyledText(uiStr(R.string.cancel)) }
        }
    )
}
