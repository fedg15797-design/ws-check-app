package com.example.ui.screens.user

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.*
import com.example.ui.theme.PremiumGold
import com.example.ui.theme.WaGreen
import com.example.ui.viewmodel.MainUiState
import com.example.util.FileHelper
import com.example.util.uiStr
import com.example.util.uiText

@Composable
fun HomeScreen(
    state: MainUiState,
    onOpenDrawer: () -> Unit,
    onNavigateConnectWa: () -> Unit,
    onNavigateCheckNumbers: () -> Unit,
    onNavigateMyLimit: () -> Unit,
    onNavigateDownloadResults: () -> Unit,
    onNavigateHowToUse: () -> Unit,
    onNavigateAllNumberFile: () -> Unit,
    onNavigateInbox: () -> Unit,
    onNavigateSettings: () -> Unit,
    onRefresh: () -> Unit
) {
    val context = LocalContext.current
    val me = state.me
    val isAdmin = me?.isAdmin == true
    val copiedMsg = uiStr(R.string.copied)

    Scaffold(
        topBar = {
            WaTopBar(
                title = uiStr(R.string.app_name),
                isAdmin = isAdmin,
                unreadInboxCount = state.unreadInboxCount,
                onMenuClick = onOpenDrawer,
                onInboxClick = onNavigateInbox,
                onSettingsClick = onNavigateSettings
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
                modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (!state.meError.isNullOrBlank()) {
                    ErrorBannerCard(message = state.meError, onRetry = onRefresh)
                }

                // Welcome Banner
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(28.dp)
                        )
                        val welcome = me?.welcomeMessage?.takeIf { it.isNotBlank() }
                        if (welcome != null) {
                            Text(
                                text = welcome,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        } else {
                            StyledText(
                                text = uiStr(R.string.default_welcome),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                // Pin Message
                val pinMsg = me?.pinMessage?.takeIf { it.isNotBlank() }
                if (pinMsg != null) {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StyledText(
                                text = uiStr(R.string.pin_message_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = pinMsg,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }

                // Premium Card
                if (me?.isPremium == true && me.premium != null) {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = PremiumGold.copy(alpha = 0.14f)),
                        border = BorderStroke(1.dp, PremiumGold.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StyledText(
                                text = uiStr(R.string.premium_member_banner),
                                style = MaterialTheme.typography.titleMedium,
                                color = PremiumGold
                            )
                            me.premium.expiresAt?.let { exp ->
                                StyledText(
                                    text = uiStr(R.string.expires_on, exp),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            me.premium.dailyLimit?.let { limit ->
                                StyledText(
                                    text = uiText("%s: %d", uiStr(R.string.daily_limit), limit),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }

                // Profile & WhatsApp Status Card
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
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
                            StyledText(
                                text = uiStr(R.string.wa_status_label),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val waLabel = when (state.waStatus.state.lowercase()) {
                                "connected" -> uiStr(R.string.wa_connected)
                                "connecting" -> uiStr(R.string.wa_connecting)
                                else -> uiStr(R.string.wa_disconnected)
                            }
                            StatusPill(label = waLabel, color = waStateColor(state.waStatus.state))
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                        if (me != null) {
                            ProfileRow(label = uiStr(R.string.username), value = me.user.username)
                            ProfileRow(label = uiStr(R.string.email), value = me.user.email)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    StyledText(
                                        text = uiStr(R.string.user_id_label),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = me.user.id,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        FileHelper.copyToClipboard(context, "User ID", me.user.id)
                                        Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("copy_user_id_button"),
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    StyledText(text = uiStr(R.string.copy))
                                }
                            }
                        }
                    }
                }

                // 7 Primary User Action Buttons
                HomeActionButton(
                    label = uiStr(R.string.btn_connect_wa),
                    isPrimary = true,
                    testTag = "home_btn_connect_wa",
                    onClick = onNavigateConnectWa
                )
                HomeActionButton(
                    label = uiStr(R.string.btn_check_numbers),
                    isPrimary = true,
                    testTag = "home_btn_check_numbers",
                    onClick = onNavigateCheckNumbers
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HomeActionButton(
                        label = uiStr(R.string.btn_my_limit),
                        modifier = Modifier.weight(1f),
                        testTag = "home_btn_my_limit",
                        onClick = onNavigateMyLimit
                    )
                    HomeActionButton(
                        label = uiStr(R.string.btn_download_results),
                        modifier = Modifier.weight(1f),
                        testTag = "home_btn_download_results",
                        onClick = onNavigateDownloadResults
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HomeActionButton(
                        label = uiStr(R.string.btn_how_to_use),
                        modifier = Modifier.weight(1f),
                        testTag = "home_btn_how_to_use",
                        onClick = onNavigateHowToUse
                    )
                    HomeActionButton(
                        label = uiStr(R.string.btn_all_number_file),
                        modifier = Modifier.weight(1f),
                        testTag = "home_btn_all_number_file",
                        onClick = onNavigateAllNumberFile
                    )
                }

                HomeActionButton(
                    label = if (state.unreadInboxCount > 0) {
                        "${uiStr(R.string.btn_inbox)} (${state.unreadInboxCount})"
                    } else {
                        uiStr(R.string.btn_inbox)
                    },
                    testTag = "home_btn_inbox",
                    onClick = onNavigateInbox
                )

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun ProfileRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        StyledText(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun HomeActionButton(
    label: String,
    modifier: Modifier = Modifier,
    isPrimary: Boolean = false,
    testTag: String,
    onClick: () -> Unit
) {
    if (isPrimary) {
        Button(
            onClick = onClick,
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .testTag(testTag),
            shape = MaterialTheme.shapes.large,
            colors = ButtonDefaults.buttonColors(
                containerColor = WaGreen,
                contentColor = Color(0xFF03210E)
            )
        ) {
            StyledText(text = label, style = MaterialTheme.typography.titleMedium)
        }
    } else {
        ElevatedButton(
            onClick = onClick,
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp)
                .testTag(testTag),
            shape = MaterialTheme.shapes.large,
            colors = ButtonDefaults.elevatedButtonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            )
        ) {
            StyledText(text = label, style = MaterialTheme.typography.labelLarge, maxLines = 2)
        }
    }
}
