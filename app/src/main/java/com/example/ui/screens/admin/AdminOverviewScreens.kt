package com.example.ui.screens.admin

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.UserDto
import com.example.ui.components.*
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess
import com.example.ui.viewmodel.AdminUiState
import com.example.util.FileHelper
import com.example.util.uiStr
import com.example.util.uiText

@Composable
fun AdminScaffold(
    title: String,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit,
    content: @Composable (PaddingValues) -> Unit
) {
    Scaffold(
        topBar = {
            WaTopBar(
                title = title,
                isAdmin = true,
                onMenuClick = onOpenDrawer,
                onSettingsClick = onBackToHome
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing,
        content = content
    )
}

@Composable
fun AdminDashboardScreen(
    state: AdminUiState,
    onLoad: () -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    LaunchedEffect(Unit) { onLoad() }
    AdminScaffold(uiStr(R.string.nav_dashboard), onOpenDrawer, onBackToHome) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state.loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                state.error?.let { ErrorBannerCard(it, onRetry = onLoad) }

                val d = state.dashboard
                if (d != null) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MetricCard(uiStr(R.string.total_users), d.totalUsers.toString(), Modifier.weight(1f))
                        MetricCard(uiStr(R.string.active), d.activeUsers.toString(), Modifier.weight(1f))
                        MetricCard(uiStr(R.string.banned), d.bannedUsers.toString(), Modifier.weight(1f))
                    }
                    Card(shape = MaterialTheme.shapes.large) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StyledText(
                                text = uiStr(if (d.maintenance) R.string.status_maintenance else R.string.status_on),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (d.maintenance) StatusDanger else StatusSuccess
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminAllUsersScreen(
    state: AdminUiState,
    onLoad: () -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    LaunchedEffect(Unit) { onLoad() }
    AdminScaffold(uiStr(R.string.nav_all_users), onOpenDrawer, onBackToHome) { padding ->
        if (state.loading && state.allUsers.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (state.allUsers.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding).padding(16.dp), contentAlignment = Alignment.Center) {
                EmptyStateCard(Icons.Default.People, uiStr(R.string.there_are_no_users))
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                contentPadding = PaddingValues(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                items(state.allUsers, key = { it.id }) { user ->
                    UserSummaryCard(user = user)
                }
            }
        }
    }
}

@Composable
fun UserSummaryCard(user: UserDto) {
    Card(
        modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
        shape = MaterialTheme.shapes.large
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(text = "${user.username} (#${user.id})", style = MaterialTheme.typography.titleMedium)
                StyledText(
                    text = uiStr(if (user.banned) R.string.status_banned_badge else R.string.status_active_badge),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (user.banned) StatusDanger else StatusSuccess
                )
            }
            Text(text = user.email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            user.joinedAt?.let {
                StyledText(
                    text = uiText("%s: %s", uiStr(R.string.joined_label), it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun AdminStatisticsScreen(
    state: AdminUiState,
    onLoad: () -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    LaunchedEffect(Unit) { onLoad() }
    AdminScaffold(uiStr(R.string.nav_statistics), onOpenDrawer, onBackToHome) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state.loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                state.error?.let { ErrorBannerCard(it, onRetry = onLoad) }

                val s = state.stats
                if (s != null) {
                    Card(shape = MaterialTheme.shapes.extraLarge) {
                        Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            StatRow(uiStr(R.string.total_users), s.totalUsers.toString())
                            StatRow(uiStr(R.string.active_users), s.activeUsers.toString())
                            StatRow(uiStr(R.string.banned), s.bannedUsers.toString())
                            StatRow(uiStr(R.string.joined_today), s.joinedToday.toString())
                            StatRow(uiStr(R.string.total_checks_today), s.totalChecksToday.toString())
                            StatRow(
                                uiStr(R.string.wa_status_label),
                                uiStr(if (s.waConnected) R.string.wa_connected else R.string.wa_disconnected)
                            )
                            StatRow(
                                uiStr(R.string.app_mode),
                                uiStr(if (s.maintenance) R.string.mode_maintenance else R.string.mode_on)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminExportUsersScreen(
    state: AdminUiState,
    onExport: () -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    val context = LocalContext.current
    val shareTitle = uiStr(R.string.share)
    AdminScaffold(uiStr(R.string.nav_export_users), onOpenDrawer, onBackToHome) { padding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(52.dp), tint = MaterialTheme.colorScheme.primary)
                    StyledText(text = uiStr(R.string.nav_export_users), style = MaterialTheme.typography.titleLarge)
                    state.error?.let { ErrorBannerCard(it) }
                    state.message?.let {
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
                            StyledText(text = it, modifier = Modifier.fillMaxWidth().padding(14.dp))
                        }
                    }
                    Button(
                        onClick = onExport,
                        enabled = !state.loading,
                        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("admin_export_xlsx_button")
                    ) {
                        if (state.loading) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        else StyledText(uiStr(R.string.nav_export_users))
                    }
                    if (state.exportedBytes != null && state.exportedFileName != null) {
                        OutlinedButton(
                            onClick = {
                                FileHelper.shareBytesAsFile(
                                    context,
                                    state.exportedFileName,
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    state.exportedBytes,
                                    shareTitle
                                )
                                Toast.makeText(context, state.exportedFileName, Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            StyledText(uiStr(R.string.share))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminCheckHistoryScreen(
    state: AdminUiState,
    onLoad: () -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    LaunchedEffect(Unit) { onLoad() }
    AdminScaffold(uiStr(R.string.nav_check_history), onOpenDrawer, onBackToHome) { padding ->
        if (state.loading && state.recentHistory.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (state.recentHistory.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding).padding(16.dp), contentAlignment = Alignment.Center) {
                EmptyStateCard(Icons.Default.History, uiStr(R.string.no_check_history))
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                contentPadding = PaddingValues(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                items(state.recentHistory) { item ->
                    Card(modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(text = "${item.username} (#${item.userId})", style = MaterialTheme.typography.titleMedium)
                            StyledText(text = uiText("%s: %d", uiStr(R.string.total_checks_label), item.totalChecks))
                            StyledText(
                                text = uiText(
                                    "%s: %s | %s: %d | %s: %d",
                                    uiStr(R.string.last_check_time, item.lastCheckAt ?: "-"),
                                    "",
                                    uiStr(R.string.has_whatsapp),
                                    item.hasCount,
                                    uiStr(R.string.no_whatsapp),
                                    item.noCount
                                ).replace(":  |", " |"),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminTopUsersScreen(
    state: AdminUiState,
    onLoad: () -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    LaunchedEffect(Unit) { onLoad() }
    AdminScaffold(uiStr(R.string.nav_top_users), onOpenDrawer, onBackToHome) { padding ->
        if (state.loading && state.topUsers.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (state.topUsers.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding).padding(16.dp), contentAlignment = Alignment.Center) {
                EmptyStateCard(Icons.Default.EmojiEvents, uiStr(R.string.no_check_yet))
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                contentPadding = PaddingValues(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                itemsIndexed(state.topUsers) { idx, user ->
                    val medal = when (idx) {
                        0 -> "🥇 "
                        1 -> "🥈 "
                        2 -> "🥉 "
                        else -> "${idx + 1}. "
                    }
                    Card(modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "$medal${user.username} (#${user.userId})", style = MaterialTheme.typography.titleMedium)
                            Text(text = user.totalChecks.toString(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminGuideScreen(
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    val entries = listOf(
        uiStr(R.string.nav_dashboard) to "View total, active, banned users and maintenance state.",
        uiStr(R.string.nav_all_users) to "Browse all registered users with ID, email, status, and join date.",
        uiStr(R.string.nav_statistics) to "View daily signups, today's checks, WhatsApp and app mode.",
        uiStr(R.string.nav_export_users) to "Download an Excel (.xlsx) report of all registered users.",
        uiStr(R.string.nav_ban_user) to "Ban a user by User ID (admins cannot be banned).",
        uiStr(R.string.nav_unban_user) to "View banned users and unban by User ID.",
        uiStr(R.string.nav_banned_list) to "List all currently banned accounts.",
        uiStr(R.string.nav_broadcast) to "Send text and optional media to all active users.",
        uiStr(R.string.nav_scheduled_broadcast) to "Schedule a future broadcast and manage pending items.",
        uiStr(R.string.nav_user_search) to "Find users by exact ID or partial username/email.",
        uiStr(R.string.nav_message_to_user) to "Send a direct inbox message to a user by ID.",
        uiStr(R.string.nav_user_detail) to "Inspect user checks, today's checks, and last 5 check jobs.",
        uiStr(R.string.nav_full_user_info) to "View complete user details including Premium status.",
        uiStr(R.string.nav_check_history) to "Inspect the most recent 20 users who checked numbers.",
        uiStr(R.string.nav_top_users) to "View the top 10 users ranked by total checks.",
        uiStr(R.string.nav_delay_set) to "Set delay (0.5 to 30 seconds) between number checks.",
        uiStr(R.string.nav_check_limit_set) to "Set default daily check limit (0 uses 100).",
        uiStr(R.string.nav_welcome_msg_set) to "Customize or clear the Home welcome banner.",
        uiStr(R.string.nav_pin_msg) to "Pin or clear an announcement card on Home.",
        uiStr(R.string.nav_daily_report_set) to "Enable or disable automated daily admin reports (0–23h).",
        uiStr(R.string.nav_user_wa_mode) to "Switch between shared admin WhatsApp or per-user WhatsApp.",
        uiStr(R.string.nav_app_on_off) to "Toggle maintenance mode for normal users.",
        uiStr(R.string.nav_add_admin) to "Promote a user to admin by User ID.",
        uiStr(R.string.nav_remove_admin) to "Demote an admin (root admins cannot be removed).",
        uiStr(R.string.nav_admin_list) to "View all admins and root admin locks.",
        uiStr(R.string.nav_add_premium) to "Grant timed Premium access and custom daily limit in 3 steps.",
        uiStr(R.string.nav_remove_premium) to "Revoke Premium access by User ID.",
        uiStr(R.string.nav_premium_list) to "View all active and expired Premium users."
    )

    AdminScaffold(uiStr(R.string.nav_admin_guide), onOpenDrawer, onBackToHome) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            items(entries) { (title, desc) ->
                Card(modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        StyledText(text = title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        StyledText(text = uiText(desc), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier, shape = MaterialTheme.shapes.large) {
        Column(modifier = Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = value, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(4.dp))
            StyledText(text = label, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        StyledText(text = label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = MaterialTheme.typography.titleMedium)
    }
}
