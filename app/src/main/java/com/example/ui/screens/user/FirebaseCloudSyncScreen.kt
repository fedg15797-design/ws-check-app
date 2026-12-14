package com.example.ui.screens.user

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.firebase.CheckBackup
import com.example.data.firebase.CloudNote
import com.example.data.firebase.CloudUiState
import com.example.data.firebase.FirestoreSyncRepository
import com.example.ui.components.*
import com.example.ui.firebase.FirebaseSignInGateCard
import com.example.ui.firebase.authStateFlow
import com.example.ui.firebase.signOutFirebase
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.WaGreen
import com.example.ui.viewmodel.FirebaseSyncViewModel
import com.example.ui.viewmodel.MainUiState
import com.example.util.FileHelper
import com.example.util.PhoneNumberParser
import com.example.util.uiStr
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FirebaseCloudSyncScreen(
    appState: MainUiState,
    onBack: () -> Unit
) {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    Scaffold(
        topBar = {
            WaTopBar(
                title = uiStr(R.string.firebase_cloud_title),
                showBack = true,
                onBackClick = onBack
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        val user = currentUser
        if (user == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                FirebaseSignInGateCard(
                    modifier = Modifier.widthIn(max = 560.dp)
                )
            }
        } else {
            key(user.uid) {
                FirebaseAuthenticatedCloudContent(
                    firebaseUser = user,
                    appState = appState,
                    contentPadding = padding
                )
            }
        }
    }
}

@Composable
private fun FirebaseAuthenticatedCloudContent(
    firebaseUser: FirebaseUser,
    appState: MainUiState,
    contentPadding: PaddingValues
) {
    val uid = firebaseUser.uid
    val syncViewModel: FirebaseSyncViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                FirebaseSyncViewModel(FirestoreSyncRepository(db), uid)
            }
        }
    )

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val actionState by syncViewModel.actionState.collectAsStateWithLifecycle()
    val profileState by syncViewModel.profileState.collectAsStateWithLifecycle()
    val backupsState by syncViewModel.backupsState.collectAsStateWithLifecycle()
    val notesState by syncViewModel.notesState.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddNoteDialog by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<CloudNote?>(null) }
    var editingBackup by remember { mutableStateOf<CheckBackup?>(null) }
    var showSaveBackupDialog by remember { mutableStateOf(false) }
    var pendingDeleteBackupId by remember { mutableStateOf<String?>(null) }
    var pendingDeleteNoteId by remember { mutableStateOf<String?>(null) }

    val profileSyncedMsg = uiStr(R.string.firebase_profile_synced)
    val backupSavedMsg = uiStr(R.string.firebase_backup_saved)
    val backupUpdatedMsg = uiStr(R.string.firebase_backup_updated)
    val noteSavedMsg = uiStr(R.string.firebase_note_saved)
    val copiedMsg = uiStr(R.string.copied)
    val shareTitle = uiStr(R.string.share)

    // Auto-sync user cloud profile once authenticated
    LaunchedEffect(uid, appState.language, appState.themeMode, appState.me?.user?.id) {
        syncViewModel.syncProfile(
            displayName = firebaseUser.displayName ?: appState.me?.user?.username ?: "WA User",
            email = firebaseUser.email ?: appState.me?.user?.email ?: "user@google.local",
            waUsername = appState.me?.user?.username,
            waUserId = appState.me?.user?.id,
            language = appState.language,
            themeMode = appState.themeMode,
            successMsg = ""
        )
    }

    if (showSaveBackupDialog && appState.lastResult != null) {
        val last = appState.lastResult
        SaveCheckBackupDialog(
            defaultTitle = "Check ${last.checkedAt ?: SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())}",
            busy = actionState.busy,
            onDismiss = { showSaveBackupDialog = false },
            onSave = { title, note ->
                showSaveBackupDialog = false
                syncViewModel.saveCheckBackup(
                    title = title,
                    checkedAt = last.checkedAt ?: SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date()),
                    hasWa = last.hasWa,
                    noWa = last.noWa,
                    errorCount = last.errors.size,
                    note = note,
                    successMsg = backupSavedMsg
                )
            }
        )
    }

    editingBackup?.let { backup ->
        EditBackupDialog(
            backup = backup,
            busy = actionState.busy,
            onDismiss = { editingBackup = null },
            onSave = { title, note ->
                editingBackup = null
                syncViewModel.updateBackup(backup.id, title, note, backupUpdatedMsg)
            }
        )
    }

    if (showAddNoteDialog || editingNote != null) {
        CloudNoteEditorDialog(
            existing = editingNote,
            busy = actionState.busy,
            onDismiss = {
                showAddNoteDialog = false
                editingNote = null
            },
            onSave = { title, content, category, pinned ->
                val target = editingNote
                showAddNoteDialog = false
                editingNote = null
                if (target == null) {
                    syncViewModel.addNote(title, content, category, pinned, noteSavedMsg)
                } else {
                    syncViewModel.updateNote(target.id, title, content, category, pinned, noteSavedMsg)
                }
            }
        )
    }

    pendingDeleteBackupId?.let { id ->
        ConfirmDialog(
            title = uiStr(R.string.firebase_delete_confirm_title),
            message = uiStr(R.string.firebase_delete_confirm_msg),
            isDestructive = true,
            onConfirm = {
                pendingDeleteBackupId = null
                syncViewModel.deleteBackup(id)
            },
            onDismiss = { pendingDeleteBackupId = null }
        )
    }

    pendingDeleteNoteId?.let { id ->
        ConfirmDialog(
            title = uiStr(R.string.firebase_delete_confirm_title),
            message = uiStr(R.string.firebase_delete_confirm_msg),
            isDestructive = true,
            onConfirm = {
                pendingDeleteNoteId = null
                syncViewModel.deleteNote(id)
            },
            onDismiss = { pendingDeleteNoteId = null }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. Account & Live Firestore Sync Card
        item {
            Card(
                modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                border = BorderStroke(1.dp, WaGreen.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = firebaseUser.displayName ?: "Google User",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = firebaseUser.email ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(label = uiStr(R.string.firebase_connected_badge), color = StatusSuccess)
                    }

                    if (profileState is CloudUiState.Error) {
                        ErrorBannerCard((profileState as CloudUiState.Error).message)
                    }
                    actionState.error?.let { ErrorBannerCard(it) }
                    actionState.message?.takeIf { it.isNotBlank() }?.let { msg ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            StyledText(
                                text = msg,
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                syncViewModel.syncProfile(
                                    displayName = firebaseUser.displayName ?: appState.me?.user?.username ?: "WA User",
                                    email = firebaseUser.email ?: appState.me?.user?.email ?: "user@google.local",
                                    waUsername = appState.me?.user?.username,
                                    waUserId = appState.me?.user?.id,
                                    language = appState.language,
                                    themeMode = appState.themeMode,
                                    successMsg = profileSyncedMsg
                                )
                            },
                            enabled = !actionState.busy,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("firebase_sync_profile_button")
                        ) {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            StyledText(text = uiStr(R.string.firebase_sync_profile_btn), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                signOutFirebase(credentialManager, scope)
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("firebase_sign_out_button"),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            StyledText(text = uiStr(R.string.firebase_sign_out_btn), maxLines = 1)
                        }
                    }
                }
            }
        }

        // 2. Quick Save Latest Check Result + Add Note Row
        item {
            Card(
                modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                shape = MaterialTheme.shapes.large
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val last = appState.lastResult
                    if (last != null && (last.hasWa.isNotEmpty() || last.noWa.isNotEmpty())) {
                        StyledText(
                            text = uiStr(R.string.firebase_last_result_ready, last.hasWa.size, last.noWa.size),
                            style = MaterialTheme.typography.bodyMedium,
                            color = WaGreen,
                            fontWeight = FontWeight.SemiBold
                        )
                        Button(
                            onClick = { showSaveBackupDialog = true },
                            enabled = !actionState.busy,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("firebase_save_check_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = WaGreen, contentColor = Color(0xFF03210E))
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            StyledText(text = uiStr(R.string.firebase_save_last_check_btn))
                        }
                    }

                    OutlinedButton(
                        onClick = { showAddNoteDialog = true },
                        enabled = !actionState.busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("firebase_add_note_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        StyledText(text = uiStr(R.string.firebase_add_note_btn))
                    }
                }
            }
        }

        // 3. Tab Switcher: Check Backups vs Cloud Notes
        item {
            Row(
                modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilterChip(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    label = { StyledText(uiStr(R.string.firebase_tab_backups), maxLines = 1) },
                    leadingIcon = { Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("firebase_tab_backups")
                )
                FilterChip(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    label = { StyledText(uiStr(R.string.firebase_tab_notes), maxLines = 1) },
                    leadingIcon = { Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("firebase_tab_notes")
                )
            }
        }

        if (selectedTab == 0) {
            when (val bs = backupsState) {
                is CloudUiState.Loading -> {
                    item {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is CloudUiState.Error -> {
                    item {
                        Box(Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
                            ErrorBannerCard(bs.message)
                        }
                    }
                }
                is CloudUiState.Success -> {
                    if (bs.data.isEmpty()) {
                        item {
                            Box(Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
                                EmptyStateCard(Icons.Default.CloudQueue, uiStr(R.string.firebase_no_backups))
                            }
                        }
                    } else {
                        items(bs.data, key = { it.id }) { backup ->
                            CheckBackupCard(
                                backup = backup,
                                onEdit = { editingBackup = backup },
                                onDelete = { pendingDeleteBackupId = backup.id },
                                onCopyHasWa = {
                                    val txt = PhoneNumberParser.formatForExport(backup.hasWaPreview)
                                    FileHelper.copyToClipboard(context, backup.title, txt)
                                    Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show()
                                },
                                onShareHasWa = {
                                    val txt = PhoneNumberParser.formatForExport(backup.hasWaPreview)
                                    FileHelper.shareBytesAsFile(
                                        context,
                                        "has_wa_${backup.id.take(8)}.txt",
                                        "text/plain",
                                        txt.toByteArray(),
                                        shareTitle
                                    )
                                }
                            )
                        }
                    }
                }
            }
        } else {
            when (val ns = notesState) {
                is CloudUiState.Loading -> {
                    item {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is CloudUiState.Error -> {
                    item {
                        Box(Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
                            ErrorBannerCard(ns.message)
                        }
                    }
                }
                is CloudUiState.Success -> {
                    if (ns.data.isEmpty()) {
                        item {
                            Box(Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
                                EmptyStateCard(Icons.Default.NoteAlt, uiStr(R.string.firebase_no_notes))
                            }
                        }
                    } else {
                        items(ns.data, key = { it.id }) { note ->
                            CloudNoteCard(
                                note = note,
                                onTogglePin = { syncViewModel.toggleNotePinned(note.id, !note.pinned) },
                                onCopy = {
                                    FileHelper.copyToClipboard(context, note.title, note.content)
                                    Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show()
                                },
                                onEdit = { editingNote = note },
                                onDelete = { pendingDeleteNoteId = note.id }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckBackupCard(
    backup: CheckBackup,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onCopyHasWa: () -> Unit,
    onShareHasWa: () -> Unit
) {
    Card(
        modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = backup.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = backup.checkedAt,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit backup")
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete backup", tint = StatusDanger)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusPill(label = "✅ ${backup.hasWaCount}", color = StatusSuccess)
                StatusPill(label = "❌ ${backup.noWaCount}", color = StatusDanger)
                if (backup.errorCount > 0) {
                    StatusPill(label = "⚠️ ${backup.errorCount}", color = MaterialTheme.colorScheme.tertiary)
                }
            }

            backup.note?.takeIf { it.isNotBlank() }?.let { note ->
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (backup.hasWaPreview.isNotEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Text(
                        text = backup.hasWaPreview.take(5).joinToString("\n"),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().padding(10.dp)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onCopyHasWa,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        StyledText(uiStr(R.string.copy_all), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onShareHasWa,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        StyledText(uiStr(R.string.share), maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun CloudNoteCard(
    note: CloudNote,
    onTogglePin: () -> Unit,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        border = if (note.pinned) BorderStroke(1.dp, WaGreen.copy(alpha = 0.6f)) else null
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (note.pinned) {
                        Icon(Icons.Default.PushPin, contentDescription = null, tint = WaGreen, modifier = Modifier.size(18.dp))
                    }
                    Text(
                        text = note.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                StatusPill(label = note.category.uppercase(Locale.US), color = MaterialTheme.colorScheme.primary)
            }

            Text(
                text = note.content,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(onClick = onTogglePin, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = "Pin note",
                        tint = if (note.pinned) WaGreen else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onCopy, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy note")
                }
                IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit note")
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete note", tint = StatusDanger)
                }
            }
        }
    }
}

@Composable
fun FirebaseDatabaseStatusCard(
    onOpenCloudSync: () -> Unit,
    modifier: Modifier = Modifier
) {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        border = BorderStroke(1.dp, WaGreen.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudDone,
                        contentDescription = null,
                        tint = WaGreen
                    )
                    StyledText(
                        text = uiStr(R.string.firebase_cloud_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                StatusPill(
                    label = uiStr(if (currentUser != null) R.string.db_status_connected else R.string.db_status_disconnected),
                    color = if (currentUser != null) StatusSuccess else StatusDanger
                )
            }

            StyledText(
                text = uiStr(R.string.firebase_db_card_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            currentUser?.email?.let { email ->
                Text(
                    text = email,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Button(
                onClick = onOpenCloudSync,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("admin_open_firebase_cloud_button"),
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(containerColor = WaGreen, contentColor = Color(0xFF03210E))
            ) {
                Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                StyledText(text = uiStr(R.string.firebase_open_cloud_sync))
            }
        }
    }
}
