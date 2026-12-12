package com.example.ui.screens.admin

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.*
import com.example.ui.viewmodel.AdminUiState
import com.example.util.FileHelper
import com.example.util.uiStr
import com.example.util.uiText
import java.util.Calendar

@Composable
fun AdminBanUserScreen(
    state: AdminUiState,
    onClear: () -> Unit,
    onBanUser: (String) -> Unit,
    onCancel: () -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    LaunchedEffect(Unit) { onClear() }
    var userId by remember { mutableStateOf("") }
    var showConfirm by remember { mutableStateOf(false) }

    if (showConfirm) {
        ConfirmDialog(
            title = uiStr(R.string.nav_ban_user),
            message = uiStr(R.string.ban_confirm),
            isDestructive = true,
            onConfirm = { showConfirm = false; onBanUser(userId) },
            onDismiss = { showConfirm = false }
        )
    }

    AdminScaffold(uiStr(R.string.nav_ban_user), onOpenDrawer, onBackToHome) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Card(modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    state.error?.let { ErrorBannerCard(it) }
                    state.message?.let {
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
                            StyledText(text = it, modifier = Modifier.fillMaxWidth().padding(14.dp))
                        }
                    }

                    OutlinedTextField(
                        value = userId,
                        onValueChange = { userId = it },
                        label = { StyledText(uiStr(R.string.user_id_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("ban_user_id_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(48.dp)) {
                            StyledText(uiStr(R.string.cancel))
                        }
                        Button(
                            onClick = { showConfirm = true },
                            enabled = userId.isNotBlank() && !state.loading,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("ban_submit_button")
                        ) {
                            StyledText(uiStr(R.string.nav_ban_user))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminUnbanUserScreen(
    state: AdminUiState,
    onLoadBanned: () -> Unit,
    onUnbanUser: (String) -> Unit,
    onCancel: () -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    LaunchedEffect(Unit) { onLoadBanned() }
    var userId by remember { mutableStateOf("") }

    AdminScaffold(uiStr(R.string.nav_unban_user), onOpenDrawer, onBackToHome) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Card(modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        state.error?.let { ErrorBannerCard(it) }
                        state.message?.let {
                            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
                                StyledText(text = it, modifier = Modifier.fillMaxWidth().padding(14.dp))
                            }
                        }
                        OutlinedTextField(
                            value = userId,
                            onValueChange = { userId = it },
                            label = { StyledText(uiStr(R.string.user_id_label)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("unban_user_id_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(48.dp)) {
                                StyledText(uiStr(R.string.cancel))
                            }
                            Button(
                                onClick = { onUnbanUser(userId) },
                                enabled = userId.isNotBlank() && !state.loading,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("unban_submit_button")
                            ) {
                                StyledText(uiStr(R.string.nav_unban_user))
                            }
                        }
                    }
                }
            }

            if (state.bannedUsers.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.LockOpen,
                        message = uiStr(R.string.no_banned_users),
                        modifier = Modifier.widthIn(max = 560.dp)
                    )
                }
            } else {
                items(state.bannedUsers, key = { it.id }) { user ->
                    UserSummaryCard(user = user)
                }
            }
        }
    }
}

@Composable
fun AdminBannedListScreen(
    state: AdminUiState,
    onLoadBanned: () -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    LaunchedEffect(Unit) { onLoadBanned() }
    AdminScaffold(uiStr(R.string.nav_banned_list), onOpenDrawer, onBackToHome) { padding ->
        if (state.loading && state.bannedUsers.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (state.bannedUsers.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding).padding(16.dp), contentAlignment = Alignment.Center) {
                EmptyStateCard(Icons.Default.Block, uiStr(R.string.no_banned_users))
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                contentPadding = PaddingValues(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                item {
                    StyledText(
                        text = uiText("%s: %d", uiStr(R.string.banned), state.bannedUsers.size),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                items(state.bannedUsers, key = { it.id }) { user ->
                    UserSummaryCard(user = user)
                }
            }
        }
    }
}

@Composable
fun AdminBroadcastScreen(
    state: AdminUiState,
    onClear: () -> Unit,
    onSendBroadcast: (String, Uri?) -> Unit,
    onCancel: () -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    LaunchedEffect(Unit) { onClear() }
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    var mediaUri by remember { mutableStateOf<Uri?>(null) }
    var showConfirm by remember { mutableStateOf(false) }

    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) mediaUri = uri
    }

    if (showConfirm) {
        ConfirmDialog(
            title = uiStr(R.string.nav_broadcast),
            message = uiStr(R.string.broadcast_confirm),
            onConfirm = { showConfirm = false; onSendBroadcast(text, mediaUri) },
            onDismiss = { showConfirm = false }
        )
    }

    AdminScaffold(uiStr(R.string.nav_broadcast), onOpenDrawer, onBackToHome) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Card(modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    state.error?.let { ErrorBannerCard(it) }
                    state.message?.let {
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
                            StyledText(text = it, modifier = Modifier.fillMaxWidth().padding(14.dp))
                        }
                    }

                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { StyledText(uiStr(R.string.message_text)) },
                        minLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("broadcast_text_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { mediaPicker.launch(arrayOf("image/*", "video/*", "audio/*")) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            StyledText(uiStr(R.string.attach_media), maxLines = 1)
                        }
                        if (mediaUri != null) {
                            TextButton(onClick = { mediaUri = null }) {
                                StyledText(uiStr(R.string.remove_media))
                            }
                        }
                    }
                    if (mediaUri != null) {
                        Text(
                            text = FileHelper.getFileName(context, mediaUri!!),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(48.dp)) {
                            StyledText(uiStr(R.string.cancel))
                        }
                        Button(
                            onClick = { showConfirm = true },
                            enabled = (text.isNotBlank() || mediaUri != null) && !state.loading,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("broadcast_submit_button")
                        ) {
                            StyledText(uiStr(R.string.nav_broadcast))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminScheduledBroadcastScreen(
    state: AdminUiState,
    onLoad: () -> Unit,
    onCreate: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    onCancel: () -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    LaunchedEffect(Unit) { onLoad() }
    val context = LocalContext.current
    var dateTimeText by remember { mutableStateOf("") }
    var messageText by remember { mutableStateOf("") }

    fun openPickers() {
        val cal = Calendar.getInstance()
        DatePickerDialog(
            context,
            { _, year, month, day ->
                TimePickerDialog(
                    context,
                    { _, hour, minute ->
                        dateTimeText = String.format("%04d-%02d-%02d %02d:%02d", year, month + 1, day, hour, minute)
                    },
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE),
                    true
                ).show()
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    AdminScaffold(uiStr(R.string.nav_scheduled_broadcast), onOpenDrawer, onBackToHome) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Card(modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        state.error?.let { ErrorBannerCard(it) }
                        state.createdScheduledBroadcast?.let { created ->
                            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
                                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    StyledText(uiStr(R.string.scheduled_broadcast_created), style = MaterialTheme.typography.titleMedium)
                                    Text(text = created.scheduledAt, style = MaterialTheme.typography.bodySmall)
                                    Text(text = created.text.take(100), style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }

                        OutlinedTextField(
                            value = dateTimeText,
                            onValueChange = { dateTimeText = it },
                            label = { StyledText(uiStr(R.string.schedule_time_hint)) },
                            trailingIcon = {
                                IconButton(onClick = ::openPickers) {
                                    Icon(Icons.Default.CalendarMonth, contentDescription = uiStr(R.string.pick_date_time))
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("scheduled_time_input")
                        )

                        OutlinedTextField(
                            value = messageText,
                            onValueChange = { messageText = it },
                            label = { StyledText(uiStr(R.string.message_text)) },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth().testTag("scheduled_text_input")
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(48.dp)) {
                                StyledText(uiStr(R.string.cancel))
                            }
                            Button(
                                onClick = { onCreate(dateTimeText, messageText) },
                                enabled = dateTimeText.isNotBlank() && messageText.isNotBlank() && !state.loading,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("scheduled_submit_button")
                            ) {
                                StyledText(uiStr(R.string.submit))
                            }
                        }
                    }
                }
            }

            if (state.scheduledBroadcasts.isNotEmpty()) {
                item {
                    StyledText(
                        text = uiStr(R.string.pending_scheduled_broadcasts),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                items(state.scheduledBroadcasts, key = { it.id }) { item ->
                    Card(modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(text = item.scheduledAt, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                Text(text = item.text.take(100), style = MaterialTheme.typography.bodyMedium)
                            }
                            IconButton(onClick = { onDelete(item.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = uiStr(R.string.cancel), tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}
