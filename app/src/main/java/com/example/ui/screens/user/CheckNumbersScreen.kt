package com.example.ui.screens.user

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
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
    // 0 = All, 1 = Has WA, 2 = No WA, 3 = Error
    var selectedOutputTab by remember { mutableIntStateOf(0) }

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

            // Live Progress Card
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

                // Live Output Box Card directly below Input & Progress
                item {
                    val allCheckedCount = job.hasWa.size + job.noWa.size + job.errors.size
                    val outputLines = remember(job, selectedOutputTab) {
                        when (selectedOutputTab) {
                            0 -> buildList {
                                job.hasWa.forEach { add("✅ +${it.removePrefix("+")}") }
                                job.noWa.forEach { add("❌ +${it.removePrefix("+")}") }
                                job.errors.forEach { add("⚠️ +${it.removePrefix("+")}") }
                            }
                            1 -> job.hasWa.map { "+${it.removePrefix("+")}" }
                            2 -> job.noWa.map { "+${it.removePrefix("+")}" }
                            else -> job.errors.map { "+${it.removePrefix("+")}" }
                        }
                    }
                    val exportContent = remember(job, selectedOutputTab, outputLines) {
                        when (selectedOutputTab) {
                            0 -> outputLines.joinToString("\n")
                            1 -> PhoneNumberParser.formatForExport(job.hasWa)
                            2 -> PhoneNumberParser.formatForExport(job.noWa)
                            else -> PhoneNumberParser.formatForExport(job.errors)
                        }
                    }
                    val filePrefix = when (selectedOutputTab) {
                        0 -> "all_checked"
                        1 -> "has_whatsapp"
                        2 -> "no_whatsapp"
                        else -> "error_numbers"
                    }

                    Card(
                        modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StyledText(
                                    text = uiStr(R.string.output_box_title),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${outputLines.size}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            ScrollableTabRow(
                                selectedTabIndex = selectedOutputTab,
                                edgePadding = 0.dp
                            ) {
                                Tab(
                                    selected = selectedOutputTab == 0,
                                    onClick = { selectedOutputTab = 0 },
                                    modifier = Modifier.testTag("tab_all_output"),
                                    text = { StyledText("${uiStr(R.string.output_tab_all)} ($allCheckedCount)", maxLines = 1) }
                                )
                                Tab(
                                    selected = selectedOutputTab == 1,
                                    onClick = { selectedOutputTab = 1 },
                                    modifier = Modifier.testTag("tab_has_wa"),
                                    text = { StyledText("${uiStr(R.string.has_whatsapp)} (${job.hasWa.size})", maxLines = 1) }
                                )
                                Tab(
                                    selected = selectedOutputTab == 2,
                                    onClick = { selectedOutputTab = 2 },
                                    modifier = Modifier.testTag("tab_no_wa"),
                                    text = { StyledText("${uiStr(R.string.no_whatsapp)} (${job.noWa.size})", maxLines = 1) }
                                )
                                Tab(
                                    selected = selectedOutputTab == 3,
                                    onClick = { selectedOutputTab = 3 },
                                    modifier = Modifier.testTag("tab_err_wa"),
                                    text = { StyledText("${uiStr(R.string.output_tab_error)} (${job.errors.size})", maxLines = 1) }
                                )
                            }

                            // Dedicated Output Box
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 160.dp, max = 300.dp)
                                    .testTag("check_output_box"),
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                if (outputLines.isEmpty()) {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        StyledText(
                                            text = if (job.status == "done" || job.status == "failed") {
                                                uiStr(R.string.no_items_in_list)
                                            } else {
                                                uiStr(R.string.output_waiting)
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                } else {
                                    SelectionContainer {
                                        Text(
                                            text = outputLines.joinToString("\n"),
                                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .verticalScroll(rememberScrollState())
                                                .padding(14.dp)
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        FileHelper.copyToClipboard(context, "Numbers", exportContent)
                                        Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show()
                                    },
                                    enabled = outputLines.isNotEmpty(),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("result_copy_all_btn")
                                ) {
                                    StyledText(text = uiStr(R.string.copy_all), maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val name = "${filePrefix}_${FileHelper.timestampTag()}.txt"
                                        FileHelper.shareBytesAsFile(context, name, "text/plain", exportContent.toByteArray(), shareTitle)
                                    },
                                    enabled = outputLines.isNotEmpty(),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("result_share_btn")
                                ) {
                                    StyledText(text = uiStr(R.string.share), maxLines = 1)
                                }
                                Button(
                                    onClick = {
                                        val name = "${filePrefix}_${FileHelper.timestampTag()}.txt"
                                        FileHelper.saveToDownloads(context, name, "text/plain", exportContent.toByteArray())
                                            .onSuccess {
                                                Toast.makeText(context, name, Toast.LENGTH_LONG).show()
                                            }
                                    },
                                    enabled = outputLines.isNotEmpty(),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("result_download_txt_btn")
                                ) {
                                    StyledText(text = uiStr(R.string.download_txt), maxLines = 1)
                                }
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
