package com.example.ui.screens.user

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.*
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.WaGreen
import com.example.ui.viewmodel.MainUiState
import com.example.util.FileHelper
import com.example.util.QrGenerator
import com.example.util.uiStr
import kotlinx.coroutines.delay

@Composable
fun ConnectWaScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onConnectQr: () -> Unit,
    onConnectPairing: (String) -> Unit,
    onDisconnect: () -> Unit,
    onRefreshStatus: () -> Unit
) {
    val context = LocalContext.current
    val me = state.me
    val isSharedNonAdmin = me != null && !me.ownWaMode && !me.isAdmin
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = QR, 1 = Phone
    var phoneInput by remember { mutableStateOf("") }
    var showDisconnectConfirm by remember { mutableStateOf(false) }

    val waState = state.waStatus.state.lowercase()
    val qrString = state.waStatus.qr
    val pairingCode = state.waStatus.pairingCode

    // Countdown timers
    var qrSecondsLeft by remember(qrString) { mutableIntStateOf(if (!qrString.isNullOrBlank()) 60 else 0) }
    LaunchedEffect(qrString, waState) {
        if (!qrString.isNullOrBlank() && waState != "connected") {
            qrSecondsLeft = 60
            while (qrSecondsLeft > 0) {
                delay(1000)
                qrSecondsLeft--
            }
            if (state.waStatus.state != "connected") {
                onConnectQr()
            }
        }
    }

    var pairingSecondsLeft by remember(pairingCode) { mutableIntStateOf(if (!pairingCode.isNullOrBlank()) 180 else 0) }
    LaunchedEffect(pairingCode, waState) {
        if (!pairingCode.isNullOrBlank() && waState != "connected") {
            pairingSecondsLeft = 180
            while (pairingSecondsLeft > 0) {
                delay(1000)
                pairingSecondsLeft--
            }
        }
    }

    if (showDisconnectConfirm) {
        ConfirmDialog(
            title = uiStr(R.string.disconnect),
            message = uiStr(R.string.disconnect_confirm),
            isDestructive = true,
            onConfirm = {
                showDisconnectConfirm = false
                onDisconnect()
            },
            onDismiss = { showDisconnectConfirm = false }
        )
    }

    Scaffold(
        topBar = {
            WaTopBar(
                title = uiStr(R.string.btn_connect_wa),
                showBack = true,
                onBackClick = onBack
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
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
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Status Header Card
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StyledText(
                            text = uiStr(R.string.wa_status_label),
                            style = MaterialTheme.typography.titleMedium
                        )
                        val label = when (waState) {
                            "connected" -> uiStr(R.string.wa_connected)
                            "connecting" -> uiStr(R.string.wa_connecting)
                            else -> uiStr(R.string.wa_disconnected)
                        }
                        StatusPill(label = label, color = waStateColor(waState))
                    }
                }

                if (state.waStatus.loggedOut) {
                    ErrorBannerCard(message = uiStr(R.string.wa_logged_out_reconnect))
                } else if (!state.waStatus.error.isNullOrBlank()) {
                    ErrorBannerCard(message = state.waStatus.error, onRetry = onRefreshStatus)
                }

                if (!state.waActionMessage.isNullOrBlank()) {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = if (state.waConnectFailed) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            }
                        )
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            StyledText(
                                text = state.waActionMessage,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (state.waConnectFailed) {
                                StyledText(
                                    text = uiStr(R.string.link_request_reasons),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }

                if (isSharedNonAdmin) {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = if (waState == "connected") Icons.Default.CheckCircle else Icons.Default.HourglassTop,
                                contentDescription = null,
                                tint = if (waState == "connected") StatusSuccess else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp)
                            )
                            StyledText(
                                text = if (waState == "connected") {
                                    uiStr(R.string.wa_connected_ready)
                                } else {
                                    uiStr(R.string.wait_admin_connect_wa)
                                },
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else if (waState == "connected") {
                    // Already Connected Card
                    Card(
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(containerColor = StatusSuccess.copy(alpha = 0.12f))
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = StatusSuccess,
                                modifier = Modifier.size(64.dp)
                            )
                            StyledText(
                                text = uiStr(R.string.wa_already_connected),
                                style = MaterialTheme.typography.titleLarge,
                                textAlign = TextAlign.Center
                            )
                            StyledText(
                                text = uiStr(R.string.wa_connected_ready),
                                style = MaterialTheme.typography.bodyMedium,
                                color = StatusSuccess,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(6.dp))
                            Button(
                                onClick = { showDisconnectConfirm = true },
                                colors = ButtonDefaults.buttonColors(containerColor = StatusDanger),
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("wa_disconnect_button"),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                StyledText(text = uiStr(R.string.disconnect))
                            }
                        }
                    }
                } else {
                    // Method Selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilterChip(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            label = { StyledText(uiStr(R.string.connect_qr), maxLines = 2) },
                            modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("wa_tab_qr")
                        )
                        FilterChip(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            label = { StyledText(uiStr(R.string.connect_phone), maxLines = 2) },
                            modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("wa_tab_phone")
                        )
                    }

                    if (state.waLoading || (waState == "connecting" && qrString.isNullOrBlank() && pairingCode.isNullOrBlank())) {
                        Card(shape = MaterialTheme.shapes.large) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(26.dp))
                                Spacer(Modifier.width(14.dp))
                                StyledText(text = uiStr(R.string.connecting_please_wait))
                            }
                        }
                    }

                    if (selectedTab == 0) {
                        // QR Code Mode
                        Card(shape = MaterialTheme.shapes.extraLarge) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Button(
                                    onClick = onConnectQr,
                                    enabled = !state.waLoading,
                                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("wa_generate_qr_button"),
                                    shape = MaterialTheme.shapes.medium,
                                    colors = ButtonDefaults.buttonColors(containerColor = WaGreen, contentColor = Color(0xFF03210E))
                                ) {
                                    StyledText(text = uiStr(R.string.connect_qr))
                                }

                                val qrBitmap = remember(qrString) {
                                    qrString?.takeIf { it.isNotBlank() }?.let { QrGenerator.generateQrBitmap(it) }
                                }
                                if (qrBitmap != null) {
                                    Surface(
                                        shape = MaterialTheme.shapes.medium,
                                        color = Color.White,
                                        tonalElevation = 2.dp
                                    ) {
                                        Image(
                                            bitmap = qrBitmap.asImageBitmap(),
                                            contentDescription = "WhatsApp QR Code",
                                            modifier = Modifier.size(240.dp).padding(12.dp)
                                        )
                                    }
                                    StyledText(
                                        text = uiStr(R.string.expires_in_seconds, qrSecondsLeft),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                StyledText(
                                    text = uiStr(R.string.qr_instructions),
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        // Phone Number Pairing Mode
                        Card(shape = MaterialTheme.shapes.extraLarge) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                OutlinedTextField(
                                    value = phoneInput,
                                    onValueChange = { phoneInput = it },
                                    label = { StyledText(uiStr(R.string.phone_number_hint)) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("wa_pairing_phone_input")
                                )
                                Button(
                                    onClick = { onConnectPairing(phoneInput) },
                                    enabled = !state.waLoading,
                                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("wa_get_pairing_code_button"),
                                    shape = MaterialTheme.shapes.medium,
                                    colors = ButtonDefaults.buttonColors(containerColor = WaGreen, contentColor = Color(0xFF03210E))
                                ) {
                                    StyledText(text = uiStr(R.string.send_pairing_code))
                                }

                                if (!pairingCode.isNullOrBlank()) {
                                    val formattedCode = formatPairingCode(pairingCode)
                                    Surface(
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Text(
                                                text = formattedCode,
                                                fontSize = 28.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 3.sp,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                            val copiedMsg = uiStr(R.string.copied)
                                            OutlinedButton(
                                                onClick = {
                                                    FileHelper.copyToClipboard(context, "Pairing Code", formattedCode)
                                                    Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show()
                                                },
                                                modifier = Modifier.testTag("copy_pairing_code_button")
                                            ) {
                                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                StyledText(text = uiStr(R.string.copy))
                                            }
                                            val mm = pairingSecondsLeft / 60
                                            val ss = pairingSecondsLeft % 60
                                            StyledText(
                                                text = uiStr(R.string.expires_in_mm_ss, String.format("%d:%02d", mm, ss)),
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                        }
                                    }
                                }

                                StyledText(
                                    text = uiStr(R.string.pairing_instructions),
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatPairingCode(raw: String): String {
    val clean = raw.replace("-", "").trim().uppercase()
    return if (clean.length == 8) {
        "${clean.substring(0, 4)}-${clean.substring(4, 8)}"
    } else {
        raw.uppercase()
    }
}
