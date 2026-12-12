package com.example.ui.screens.user

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.*
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.WaGreen
import com.example.ui.viewmodel.MainUiState
import com.example.util.FileHelper
import com.example.util.PhoneNumberParser
import com.example.util.uiStr
import com.example.util.uiText

@Composable
fun CheckNumbersScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onStartTextCheck: (String) -> Unit,
    onUploadFile: (android.net.Uri) -> Unit
) {
    val context = LocalContext.current
    var numbersText by remember { mutableStateOf("") }
    var selectedResultTab by remember { mutableIntStateOf(0) } // 0 = Has WA, 1 = No WA

    val fileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onUploadFile(uri)
        }
    }

    val job = state.activeJob
    val copiedMsg = uiStr(R.string.copied)
    val shareTitle = uiStr(R.string.share)

    Scaffold(
        topBar = {
            WaTopBar(
                title = uiStr(R.string.btn_check_numbers),
                showBack = true,
                onBackClick = onBack
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Input Card
            item {
                Card(
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StyledText(
                            text = uiStr(R.string.country_code_instruction),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )

                        OutlinedTextField(
                            value = numbersText,
                            onValueChange = { numbersText = it },
                            label = { StyledText(uiStr(R.string.enter_numbers_hint)) },
                            minLines = 4,
                            maxLines = 8,
                            modifier = Modifier.fillMaxWidth().testTag("check_numbers_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    fileLauncher.launch(
                                        arrayOf(
                                            "text/plain",
                                            "text/csv",
                                            "text/comma-separated-values",
                                            "application/vnd.ms-excel",
                                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                            "*/*"
                                        )
                                    )
                                },
                                enabled = !state.checkLoading,
                                modifier = Modifier.weight(1f).height(50.dp).testTag("upload_file_button"),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                StyledText(text = uiStr(R.string.upload_file), maxLines = 1)
                            }

                            Button(
                                onClick = { onStartTextCheck(numbersText) },
                                enabled = !state.checkLoading,
                                modifier = Modifier.weight(1f).height(50.dp).testTag("start_check_button"),
                                shape = MaterialTheme.shapes.medium,
                                colors = ButtonDefaults.buttonColors(containerColor = WaGreen, contentColor = Color(0xFF03210E))
                            ) {
                                if (state.checkLoading) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    StyledText(text = uiStr(R.string.start_check), maxLines = 1)
                                }
                            }
                        }

                        if (!state.fileUploadStatus.isNullOrBlank()) {
                            StyledText(
                                text = state.fileUploadStatus,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (!state.checkNotice.isNullOrBlank()) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                StyledText(
                                    text = state.checkNotice,
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                        if (!state.checkError.isNullOrBlank()) {
                            ErrorBannerCard(message = state.checkError)
                        }
                    }
                }
            }

            // Live Progress / Final Results Card
            if (job != null) {
                item {
                    val isDone = job.status == "done" || job.status == "failed"
                    Card(
                        modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StyledText(
                                text = if (isDone) uiStr(R.string.final_check_results) else uiStr(R.string.checking_in_progress),
                                style = MaterialTheme.typography.titleLarge
                            )

                            val progress = if (job.total > 0) (job.done.toFloat() / job.total).coerceIn(0f, 1f) else 0f
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth().height(8.dp),
                                color = WaGreen
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                StatMiniChip(
                                    label = "✅ ${uiStr(R.string.label_found)}",
                                    value = job.has.toString(),
                                    color = StatusSuccess
                                )
                                StatMiniChip(
                                    label = "❌ ${uiStr(R.string.label_not_found)}",
                                    value = job.no.toString(),
                                    color = StatusDanger
                                )
                                StatMiniChip(
                                    label = "⚠️ ${uiStr(R.string.label_error)}",
                                    value = job.err.toString(),
                                    color = StatusWarning
                                )
                                StatMiniChip(
                                    label = "📊 ${uiStr(R.string.label_progress)}",
                                    value = "${job.done}/${job.total}",
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            if (isDone) {
                                StyledText(
                                    text = uiText("%s: %d", uiStr(R.string.total_checked), job.total),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }

                // Result Tabs & Actions
                val currentList = if (selectedResultTab == 0) job.hasWa else job.noWa
                item {
                    Column(
                        modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TabRow(selectedTabIndex = selectedResultTab) {
                            Tab(
                                selected = selectedResultTab == 0,
                                onClick = { selectedResultTab = 0 },
                                modifier = Modifier.testTag("tab_has_wa"),
                                text = { StyledText("${uiStr(R.string.has_whatsapp)} (${job.hasWa.size})") }
                            )
                            Tab(
                                selected = selectedResultTab == 1,
                                onClick = { selectedResultTab = 1 },
                                modifier = Modifier.testTag("tab_no_wa"),
                                text = { StyledText("${uiStr(R.string.no_whatsapp)} (${job.noWa.size})") }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val formatted = PhoneNumberParser.formatForExport(currentList)
                                    FileHelper.copyToClipboard(context, "Numbers", formatted)
                                    Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show()
                                },
                                enabled = currentList.isNotEmpty(),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("result_copy_all_btn")
                            ) {
                                StyledText(text = uiStr(R.string.copy_all), maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    val prefix = if (selectedResultTab == 0) "has_whatsapp" else "no_whatsapp"
                                    val name = "${prefix}_${FileHelper.timestampTag()}.txt"
                                    val bytes = PhoneNumberParser.formatForExport(currentList).toByteArray()
                                    FileHelper.shareBytesAsFile(context, name, "text/plain", bytes, shareTitle)
                                },
                                enabled = currentList.isNotEmpty(),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("result_share_btn")
                            ) {
                                StyledText(text = uiStr(R.string.share), maxLines = 1)
                            }
                            Button(
                                onClick = {
                                    val prefix = if (selectedResultTab == 0) "has_whatsapp" else "no_whatsapp"
                                    val name = "${prefix}_${FileHelper.timestampTag()}.txt"
                                    val bytes = PhoneNumberParser.formatForExport(currentList).toByteArray()
                                    FileHelper.saveToDownloads(context, name, "text/plain", bytes)
                                        .onSuccess {
                                            Toast.makeText(context, name, Toast.LENGTH_LONG).show()
                                        }
                                },
                                enabled = currentList.isNotEmpty(),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("result_download_txt_btn")
                            ) {
                                StyledText(text = uiStr(R.string.download_txt), maxLines = 1)
                            }
                        }
                    }
                }

                if (currentList.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.FormatListBulleted,
                            message = uiStr(R.string.no_items_in_list),
                            modifier = Modifier.widthIn(max = 600.dp)
                        )
                    }
                } else {
                    items(currentList) { number ->
                        Card(
                            modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "+${number.removePrefix("+")}",
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Icon(
                                    imageVector = if (selectedResultTab == 0) Icons.Default.CheckCircle else Icons.Default.Cancel,
                                    contentDescription = null,
                                    tint = if (selectedResultTab == 0) StatusSuccess else StatusDanger
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatMiniChip(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = value, style = MaterialTheme.typography.titleMedium, color = color)
        StyledText(text = label, style = MaterialTheme.typography.labelSmall)
    }
}
