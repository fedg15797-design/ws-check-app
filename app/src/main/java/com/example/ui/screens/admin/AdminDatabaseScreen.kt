package com.example.ui.screens.admin

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.StatusPill
import com.example.ui.components.StyledText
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
    onBackupDatabase: () -> Unit,
    onRestoreDatabase: (Uri) -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    LaunchedEffect(Unit) { onClear() }

    val context = LocalContext.current
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }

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
                        verticalArrangement = Arrangement.spacedBy(14.dp)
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
            }
        }
    }
}
