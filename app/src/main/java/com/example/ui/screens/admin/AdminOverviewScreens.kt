package com.example.ui.screens.admin

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.UserDto
import com.example.ui.components.*
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.WaGreen
import com.example.ui.viewmodel.AdminUiState
import com.example.util.FileHelper
import com.example.util.uiStr
import com.example.util.uiText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    val context = LocalContext.current
    val copiedMsg = uiStr(R.string.copied)
    val shareTitle = uiStr(R.string.share)

    AdminScaffold(uiStr(R.string.nav_statistics), onOpenDrawer, onBackToHome) { padding ->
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
                if (state.loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                state.error?.let { ErrorBannerCard(it, onRetry = onLoad) }

                val s = state.stats
                if (s != null) {
                    val activePct = if (s.totalUsers > 0) {
                        ((s.activeUsers * 100f) / s.totalUsers).toInt().coerceIn(0, 100)
                    } else 100
                    val updatedStamp = remember(s) {
                        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
                    }

                    val headerTxt = uiStr(R.string.stats_message_header)
                    val totalLbl = uiStr(R.string.total_users)
                    val activeLbl = uiStr(R.string.active_users)
                    val bannedLbl = uiStr(R.string.banned)
                    val joinedTodayLbl = uiStr(R.string.joined_today)
                    val checksTodayLbl = uiStr(R.string.total_checks_today)
                    val waStatusLbl = uiStr(R.string.wa_status_label)
                    val waStatusVal = uiStr(if (s.waConnected) R.string.wa_connected else R.string.wa_disconnected)
                    val appModeLbl = uiStr(R.string.app_mode)
                    val appModeVal = uiStr(if (s.maintenance) R.string.mode_maintenance else R.string.mode_on)
                    val activeRateLine = uiStr(R.string.stats_active_ratio, activePct)
                    val footerLine = uiStr(R.string.stats_message_footer, updatedStamp)

                    val formattedMessage = remember(
                        s, headerTxt, totalLbl, activeLbl, bannedLbl,
                        joinedTodayLbl, checksTodayLbl, waStatusVal, appModeVal, activeRateLine, footerLine
                    ) {
                        buildString {
                            appendLine(headerTxt)
                            appendLine("━━━━━━━━━━━━━━━━━━━━")
                            appendLine("👥 $totalLbl: ${s.totalUsers}")
                            appendLine("✅ $activeLbl: ${s.activeUsers}")
                            appendLine("🚫 $bannedLbl: ${s.bannedUsers}")
                            appendLine("📈 $activeRateLine")
                            appendLine("🆕 $joinedTodayLbl: ${s.joinedToday}")
                            appendLine("🔍 $checksTodayLbl: ${s.totalChecksToday}")
                            appendLine("📱 $waStatusLbl: $waStatusVal")
                            appendLine("⚙️ $appModeLbl: $appModeVal")
                            appendLine("━━━━━━━━━━━━━━━━━━━━")
                            append(footerLine)
                        }
                    }

                    // 1. Styled Report Message Card
                    Card(
                        shape = MaterialTheme.shapes.extraLarge,
                        border = BorderStroke(1.dp, WaGreen.copy(alpha = 0.45f)),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier.fillMaxWidth().testTag("stats_message_card")
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // Gradient Header Banner
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(
                                                WaGreen.copy(alpha = 0.22f),
                                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                            )
                                        )
                                    )
                                    .padding(horizontal = 18.dp, vertical = 14.dp)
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
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(WaGreen.copy(alpha = 0.24f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Insights,
                                                contentDescription = null,
                                                tint = WaGreen,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                        Column {
                                            StyledText(
                                                text = uiStr(R.string.stats_report_title),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = footerLine,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        StatusPill(label = uiStr(R.string.stats_live_badge), color = WaGreen)
                                        IconButton(
                                            onClick = onLoad,
                                            modifier = Modifier.size(48.dp).testTag("stats_refresh_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Refresh,
                                                contentDescription = uiStr(R.string.refresh)
                                            )
                                        }
                                    }
                                }
                            }

                            // Formatted Message Body (Left Accent Bubble Style)
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                            ) {
                                Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .fillMaxHeight()
                                            .background(WaGreen)
                                    )
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 14.dp, vertical = 14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        StyledText(
                                            text = headerTxt,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                                        StyledStatMessageLine(
                                            icon = Icons.Default.People,
                                            emoji = "👥",
                                            label = totalLbl,
                                            value = s.totalUsers.toString(),
                                            accent = MaterialTheme.colorScheme.primary
                                        )
                                        StyledStatMessageLine(
                                            icon = Icons.Default.CheckCircle,
                                            emoji = "✅",
                                            label = activeLbl,
                                            value = s.activeUsers.toString(),
                                            accent = StatusSuccess
                                        )
                                        StyledStatMessageLine(
                                            icon = Icons.Default.Block,
                                            emoji = "🚫",
                                            label = bannedLbl,
                                            value = s.bannedUsers.toString(),
                                            accent = StatusDanger
                                        )
                                        StyledStatMessageLine(
                                            icon = Icons.Default.PersonAdd,
                                            emoji = "🆕",
                                            label = joinedTodayLbl,
                                            value = s.joinedToday.toString(),
                                            accent = WaGreen
                                        )
                                        StyledStatMessageLine(
                                            icon = Icons.Default.FactCheck,
                                            emoji = "🔍",
                                            label = checksTodayLbl,
                                            value = s.totalChecksToday.toString(),
                                            accent = MaterialTheme.colorScheme.tertiary
                                        )

                                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            StyledText(
                                                text = "📱 $waStatusLbl",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            StatusPill(
                                                label = waStatusVal,
                                                color = if (s.waConnected) StatusSuccess else StatusDanger
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            StyledText(
                                                text = "⚙️ $appModeLbl",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            StatusPill(
                                                label = appModeVal,
                                                color = if (s.maintenance) StatusWarning else StatusSuccess
                                            )
                                        }

                                        // Active User Ratio Bar inside Message
                                        Column(
                                            modifier = Modifier.padding(top = 4.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                StyledText(
                                                    text = activeRateLine,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = StatusSuccess,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = "${s.activeUsers}/${s.totalUsers}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontFamily = FontFamily.Monospace,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            LinearProgressIndicator(
                                                progress = { activePct / 100f },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(8.dp)
                                                    .clip(CircleShape),
                                                color = StatusSuccess,
                                                trackColor = StatusDanger.copy(alpha = 0.25f)
                                            )
                                        }
                                    }
                                }
                            }

                            // Copy & Share Styled Message Buttons
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        FileHelper.copyToClipboard(context, "WA Checker Stats", formattedMessage)
                                        Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("stats_copy_button"),
                                    shape = MaterialTheme.shapes.medium
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    StyledText(text = uiStr(R.string.stats_copy_message), maxLines = 1)
                                }

                                Button(
                                    onClick = {
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, formattedMessage)
                                        }
                                        val chooser = Intent.createChooser(sendIntent, shareTitle).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(chooser)
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("stats_share_button"),
                                    shape = MaterialTheme.shapes.medium,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = WaGreen,
                                        contentColor = Color(0xFF03210E)
                                    )
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    StyledText(text = uiStr(R.string.stats_share_message), maxLines = 1)
                                }
                            }
                        }
                    }

                    // 2. Quick Visual KPI Highlights
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StyledStatTile(
                            label = joinedTodayLbl,
                            value = s.joinedToday.toString(),
                            icon = Icons.Default.PersonAdd,
                            accent = WaGreen,
                            modifier = Modifier.weight(1f)
                        )
                        StyledStatTile(
                            label = checksTodayLbl,
                            value = s.totalChecksToday.toString(),
                            icon = Icons.Default.FactCheck,
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StyledStatMessageLine(
    icon: ImageVector,
    emoji: String,
    label: String,
    value: String,
    accent: Color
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
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
            }
            StyledText(
                text = "$emoji $label",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = accent.copy(alpha = 0.14f)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = accent,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun StyledStatTile(
    label: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
                StyledText(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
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
