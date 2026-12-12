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

                // Daily Limit Summary (if loaded)
                state.limitInfo?.let { lim ->
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StyledText(
                                text = uiStr(R.string.your_daily_limit_status),
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (lim.unlimited) {
                                ProfileRow(label = uiStr(R.string.todays_limit), value = uiStr(R.string.unlimited))
                                ProfileRow(label = uiStr(R.string.checked), value = lim.used.toString())
                            } else {
                                ProfileRow(label = uiStr(R.string.todays_limit), value = lim.limit.toString())
                                ProfileRow(label = uiStr(R.string.checked), value = lim.used.toString())
                                ProfileRow(label = uiStr(R.string.remaining), value = lim.remaining.toString())
                            }
                        }
                    }
                }

                // 3-Line Menu Access Card (all user panel tools live inside ☰ Menu)
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StyledText(
                            text = uiStr(R.string.home_menu_hint_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        StyledText(
                            text = uiStr(R.string.home_menu_hint_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onOpenDrawer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("home_open_menu_button"),
                            shape = MaterialTheme.shapes.large,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = WaGreen,
                                contentColor = Color(0xFF03210E)
                            )
                        ) {
                            Icon(Icons.Default.Menu, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            StyledText(text = uiStr(R.string.open_user_menu), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }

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
