package com.example.ui.screens.admin

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ConnectCustomDatabaseRequest
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.StatusPill
import com.example.ui.components.StyledText
import com.example.ui.screens.user.FirebaseDatabaseStatusCard
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.WaGreen
import com.example.ui.viewmodel.AdminUiState
import com.example.util.FileHelper
import com.example.util.uiStr

@Composable
fun AdminDatabaseScreen(
    state: AdminUiState,
    onClear: () -> Unit,
    onConnectDatabase: () -> Unit,
    onConnectNewDatabase: (ConnectCustomDatabaseRequest) -> Unit,
    onBackupDatabase: () -> Unit,
    onRestoreDatabase: (Uri) -> Unit,
    onOpenFirebaseSync: () -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    LaunchedEffect(Unit) { onClear() }

    val context = LocalContext.current
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var showNewDbDialog by remember { mutableStateOf(false) }
    var showGuideViewer by remember { mutableStateOf(false) }

    val guideText = remember(context) {
        runCatching {
            context.resources.openRawResource(R.raw.railway_database_guide)
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
        }.getOrDefault("")
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingRestoreUri = uri
        }
    }

    if (pendingRestoreUri != null) {
        ConfirmDialog(
            title = uiStr(R.string.db_restore_confirm_title),
            message = uiStr(R.string.db_restore_confirm_msg),
            isDestructive = true,
            onConfirm = {
                val target = pendingRestoreUri
                pendingRestoreUri = null
                if (target != null) {
                    onRestoreDatabase(target)
                }
            },
            onDismiss = { pendingRestoreUri = null }
        )
    }

    if (showNewDbDialog) {
        ConnectNewDatabaseDialog(
            loading = state.loading,
            onDismiss = { showNewDbDialog = false },
            onSubmit = { req ->
                showNewDbDialog = false
                onConnectNewDatabase(req)
            }
        )
    }

    if (showGuideViewer) {
        RailwayGuideViewerDialog(
            guideText = guideText,
            onShare = {
                FileHelper.shareBytesAsFile(
                    context = context,
                    fileName = "railway_database_guide.txt",
                    mimeType = "text/plain",
                    bytes = guideText.toByteArray(Charsets.UTF_8),
                    chooserTitle = "railway_database_guide.txt"
                )
            },
            onDismiss = { showGuideViewer = false }
        )
    }

    AdminScaffold(uiStr(R.string.nav_database), onOpenDrawer, onBackToHome) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Card(shape = MaterialTheme.shapes.extraLarge) {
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
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Storage,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                StyledText(
                                    text = uiStr(R.string.nav_database),
                                    style = MaterialTheme.typography.titleLarge
                                )
                            }
                            StatusPill(
                                label = uiStr(if (state.dbConnected) R.string.db_status_connected else R.string.db_status_disconnected),
                                color = if (state.dbConnected) StatusSuccess else StatusDanger
                            )
                        }

                        state.error?.let { ErrorBannerCard(it) }

                        state.message?.let { msg ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                StyledText(
                                    text = msg,
                                    modifier = Modifier.fillMaxWidth().padding(14.dp)
                                )
                            }
                        }

                        Button(
                            onClick = onConnectDatabase,
                            enabled = !state.loading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("admin_connect_database_button"),
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = WaGreen,
                                contentColor = Color(0xFF03210E)
                            )
                        ) {
                            if (state.loading) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                StyledText(
                                    text = uiStr(if (state.dbConnected) R.string.db_reconnect_btn else R.string.db_connect_btn)
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { showNewDbDialog = true },
                            enabled = !state.loading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("admin_connect_new_database_button"),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Icon(Icons.Default.AddLink, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            StyledText(text = uiStr(R.string.db_connect_new_btn))
                        }

                        state.dbStatus?.takeIf { state.dbConnected }?.let { db ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${db.databaseName} • ${db.serverVersion} (${db.latencyMs} ms)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    StyledText(
                                        text = uiStr(
                                            R.string.db_records_summary,
                                            db.tables.users,
                                            db.tables.admins,
                                            db.tables.checkJobs,
                                            db.tables.supportMessages
                                        ),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }

                // Backup & Restore buttons appear once Database is connected
                AnimatedVisibility(visible = state.dbConnected) {
                    Card(shape = MaterialTheme.shapes.extraLarge) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = onBackupDatabase,
                                    enabled = !state.loading,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                        .testTag("admin_db_backup_button"),
                                    shape = MaterialTheme.shapes.medium
                                ) {
                                    Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    StyledText(text = uiStr(R.string.db_backup_btn), maxLines = 1)
                                }

                                OutlinedButton(
                                    onClick = {
                                        restoreLauncher.launch(arrayOf("application/json", "*/*"))
                                    },
                                    enabled = !state.loading,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                        .testTag("admin_db_restore_button"),
                                    shape = MaterialTheme.shapes.medium
                                ) {
                                    Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    StyledText(text = uiStr(R.string.db_restore_btn), maxLines = 1)
                                }
                            }

                            val backupBytes = state.dbBackupBytes
                            val backupName = state.dbBackupFileName
                            if (backupBytes != null && !backupName.isNullOrBlank()) {
                                val shareTitle = uiStr(R.string.db_share_backup)
                                OutlinedButton(
                                    onClick = {
                                        FileHelper.shareBytesAsFile(
                                            context = context,
                                            fileName = backupName,
                                            mimeType = "application/json",
                                            bytes = backupBytes,
                                            chooserTitle = shareTitle
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_db_share_backup_button"),
                                    shape = MaterialTheme.shapes.medium
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    StyledText(text = shareTitle)
                                }
                            }
                        }
                    }
                }

                // Firebase Firestore Cloud Sync Card
                FirebaseDatabaseStatusCard(onOpenCloudSync = onOpenFirebaseSync)

                // Railway Setup Guide (.txt) Card
                Card(shape = MaterialTheme.shapes.extraLarge) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            StyledText(
                                text = uiStr(R.string.db_guide_card_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        StyledText(
                            text = uiStr(R.string.db_guide_card_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val savedToastMsg = uiStr(R.string.db_guide_saved, "railway_database_guide.txt")
                            Button(
                                onClick = {
                                    val bytes = guideText.toByteArray(Charsets.UTF_8)
                                    FileHelper.saveToDownloads(
                                        context = context,
                                        fileName = "railway_database_guide.txt",
                                        mimeType = "text/plain",
                                        bytes = bytes
                                    )
                                    Toast.makeText(context, savedToastMsg, Toast.LENGTH_LONG).show()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("admin_db_guide_download_btn"),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                StyledText(text = uiStr(R.string.db_guide_download_btn), maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { showGuideViewer = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("admin_db_guide_view_btn"),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                StyledText(text = uiStr(R.string.db_guide_view_btn), maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectNewDatabaseDialog(
    loading: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (ConnectCustomDatabaseRequest) -> Unit
) {
    var useUrlMode by remember { mutableStateOf(true) }
    var connectionUrl by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("5432") }
    var database by remember { mutableStateOf("railway") }
    var username by remember { mutableStateOf("postgres") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var useSsl by remember { mutableStateOf(true) }

    val canSubmit = if (useUrlMode) {
        connectionUrl.trim().startsWith("postgres://") || connectionUrl.trim().startsWith("postgresql://")
    } else {
        host.isNotBlank() && database.isNotBlank() && username.isNotBlank() && password.isNotBlank()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { StyledText(text = uiStr(R.string.db_new_dialog_title), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = useUrlMode,
                        onClick = { useUrlMode = true },
                        label = { StyledText(uiStr(R.string.db_mode_url), maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = !useUrlMode,
                        onClick = { useUrlMode = false },
                        label = { StyledText(uiStr(R.string.db_mode_details), maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (useUrlMode) {
                    OutlinedTextField(
                        value = connectionUrl,
                        onValueChange = { connectionUrl = it },
                        label = { StyledText(uiStr(R.string.db_url_hint)) },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("new_db_url_input")
                    )
                } else {
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it },
                        label = { StyledText(uiStr(R.string.db_host_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("new_db_host_input")
                    )
                    OutlinedTextField(
                        value = port,
                        onValueChange = { port = it.filter { ch -> ch.isDigit() } },
                        label = { StyledText(uiStr(R.string.db_port_hint)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().testTag("new_db_port_input")
                    )
                    OutlinedTextField(
                        value = database,
                        onValueChange = { database = it },
                        label = { StyledText(uiStr(R.string.db_name_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("new_db_name_input")
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { StyledText(uiStr(R.string.db_user_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("new_db_user_input")
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { StyledText(uiStr(R.string.db_pass_hint)) },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = uiStr(if (showPassword) R.string.hide_password else R.string.show_password)
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("new_db_password_input")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StyledText(text = uiStr(R.string.db_ssl_label), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = useSsl, onCheckedChange = { useSsl = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val req = if (useUrlMode) {
                        ConnectCustomDatabaseRequest(
                            connectionUrl = connectionUrl.trim(),
                            ssl = useSsl
                        )
                    } else {
                        ConnectCustomDatabaseRequest(
                            host = host.trim(),
                            port = port.toIntOrNull() ?: 5432,
                            database = database.trim(),
                            username = username.trim(),
                            password = password,
                            ssl = useSsl
                        )
                    }
                    onSubmit(req)
                },
                enabled = canSubmit && !loading,
                modifier = Modifier.testTag("confirm_connect_new_db_btn"),
                colors = ButtonDefaults.buttonColors(containerColor = WaGreen, contentColor = Color(0xFF03210E))
            ) {
                StyledText(uiStr(R.string.db_connect_btn))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                StyledText(uiStr(R.string.cancel))
            }
        }
    )
}

@Composable
private fun RailwayGuideViewerDialog(
    guideText: String,
    onShare: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val copiedMsg = uiStr(R.string.copied)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { StyledText(text = "railway_database_guide.txt", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            FileHelper.copyToClipboard(context, "Railway Guide", guideText)
                            Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        StyledText(uiStr(R.string.copy_all), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onShare,
                        modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        StyledText(uiStr(R.string.db_guide_share_btn), maxLines = 1)
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    SelectionContainer {
                        Text(
                            text = guideText,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                StyledText(uiStr(R.string.close))
            }
        }
    )
}

