package com.example.ui.screens.admin

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.StyledText
import com.example.ui.navigation.Route
import com.example.util.uiStr

@Composable
fun AdminDrawerSheet(
    isAdmin: Boolean,
    unreadInboxCount: Int = 0,
    currentRoute: Route?,
    onNavigate: (Route) -> Unit,
    onCloseDrawer: () -> Unit,
    onLogout: () -> Unit
) {
    var banExpanded by remember { mutableStateOf(false) }
    var broadcastExpanded by remember { mutableStateOf(false) }
    var userToolsExpanded by remember { mutableStateOf(false) }
    var appSettingsExpanded by remember { mutableStateOf(false) }
    var adminMgmtExpanded by remember { mutableStateOf(false) }
    var premiumExpanded by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }

    if (showLogoutConfirm) {
        ConfirmDialog(
            title = uiStr(R.string.logout),
            message = uiStr(R.string.logout_confirm),
            isDestructive = true,
            onConfirm = {
                showLogoutConfirm = false
                onCloseDrawer()
                onLogout()
            },
            onDismiss = { showLogoutConfirm = false }
        )
    }

    ModalDrawerSheet(
        modifier = Modifier.widthIn(max = 310.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            StyledText(
                text = uiStr(R.string.user_panel),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
            HorizontalDivider(modifier = Modifier.padding(bottom = 8.dp))

            // User Panel — vibrant colorful buttons inside the 3-line menu
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ColorfulUserDrawerButton(
                    title = "Home",
                    icon = Icons.Default.Home,
                    accentColor = Color(0xFF10B981),
                    selected = currentRoute == Route.Home,
                    testTag = "drawer_home",
                    onClick = { onCloseDrawer(); onNavigate(Route.Home) }
                )
                ColorfulUserDrawerButton(
                    title = uiStr(R.string.btn_connect_wa),
                    icon = Icons.Default.QrCode2,
                    accentColor = Color(0xFF25D366),
                    selected = currentRoute == Route.ConnectWa,
                    testTag = "drawer_connect_wa",
                    onClick = { onCloseDrawer(); onNavigate(Route.ConnectWa) }
                )
                ColorfulUserDrawerButton(
                    title = uiStr(R.string.btn_check_numbers),
                    icon = Icons.Default.FactCheck,
                    accentColor = Color(0xFF3B82F6),
                    selected = currentRoute == Route.CheckNumbers,
                    testTag = "drawer_check_numbers",
                    onClick = { onCloseDrawer(); onNavigate(Route.CheckNumbers) }
                )
                ColorfulUserDrawerButton(
                    title = uiStr(R.string.btn_my_limit),
                    icon = Icons.Default.Speed,
                    accentColor = Color(0xFFF59E0B),
                    selected = currentRoute == Route.MyLimit,
                    testTag = "drawer_my_limit",
                    onClick = { onCloseDrawer(); onNavigate(Route.MyLimit) }
                )
                ColorfulUserDrawerButton(
                    title = uiStr(R.string.btn_download_results),
                    icon = Icons.Default.Download,
                    accentColor = Color(0xFF06B6D4),
                    selected = currentRoute == Route.DownloadResults,
                    testTag = "drawer_download_results",
                    onClick = { onCloseDrawer(); onNavigate(Route.DownloadResults) }
                )
                ColorfulUserDrawerButton(
                    title = uiStr(R.string.btn_how_to_use),
                    icon = Icons.AutoMirrored.Filled.MenuBook,
                    accentColor = Color(0xFF8B5CF6),
                    selected = currentRoute == Route.HowToUse,
                    testTag = "drawer_how_to_use",
                    onClick = { onCloseDrawer(); onNavigate(Route.HowToUse) }
                )
                ColorfulUserDrawerButton(
                    title = uiStr(R.string.btn_all_number_file),
                    icon = Icons.Default.FolderOpen,
                    accentColor = Color(0xFFF97316),
                    selected = currentRoute == Route.AllNumberFile,
                    testTag = "drawer_all_number_file",
                    onClick = { onCloseDrawer(); onNavigate(Route.AllNumberFile) }
                )
                ColorfulUserDrawerButton(
                    title = uiStr(R.string.btn_inbox),
                    icon = Icons.Default.Email,
                    accentColor = Color(0xFFEC4899),
                    badgeCount = unreadInboxCount,
                    selected = currentRoute == Route.Inbox,
                    testTag = "drawer_inbox",
                    onClick = { onCloseDrawer(); onNavigate(Route.Inbox) }
                )
                ColorfulUserDrawerButton(
                    title = uiStr(R.string.btn_support),
                    icon = Icons.Default.SupportAgent,
                    accentColor = Color(0xFF0EA5E9),
                    selected = currentRoute == Route.Support,
                    testTag = "drawer_support",
                    onClick = { onCloseDrawer(); onNavigate(Route.Support) }
                )
                ColorfulUserDrawerButton(
                    title = uiStr(R.string.settings),
                    icon = Icons.Default.Settings,
                    accentColor = Color(0xFF14B8A6),
                    selected = currentRoute == Route.Settings,
                    testTag = "drawer_settings",
                    onClick = { onCloseDrawer(); onNavigate(Route.Settings) }
                )
            }

            if (isAdmin) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                StyledText(
                    text = uiStr(R.string.admin_panel),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )

                DrawerLeafItem(uiStr(R.string.nav_dashboard), currentRoute == Route.AdminDashboard, "drawer_dashboard") {
                    onCloseDrawer(); onNavigate(Route.AdminDashboard)
                }
                DrawerLeafItem(uiStr(R.string.nav_all_users), currentRoute == Route.AdminAllUsers, "drawer_all_users") {
                    onCloseDrawer(); onNavigate(Route.AdminAllUsers)
                }
                DrawerLeafItem(uiStr(R.string.nav_statistics), currentRoute == Route.AdminStatistics, "drawer_statistics") {
                    onCloseDrawer(); onNavigate(Route.AdminStatistics)
                }
                DrawerLeafItem(uiStr(R.string.nav_export_users), currentRoute == Route.AdminExportUsers, "drawer_export_users") {
                    onCloseDrawer(); onNavigate(Route.AdminExportUsers)
                }

                // Ban Tools ▼
                DrawerGroupHeader(
                    title = uiStr(R.string.nav_ban_tools),
                    expanded = banExpanded,
                    testTag = "drawer_group_ban",
                    onToggle = { banExpanded = !banExpanded }
                )
                AnimatedVisibility(visible = banExpanded) {
                    Column(modifier = Modifier.padding(start = 16.dp)) {
                        DrawerLeafItem(uiStr(R.string.nav_ban_user), currentRoute == Route.AdminBanUser, "drawer_ban_user") {
                            onCloseDrawer(); onNavigate(Route.AdminBanUser)
                        }
                        DrawerLeafItem(uiStr(R.string.nav_unban_user), currentRoute == Route.AdminUnbanUser, "drawer_unban_user") {
                            onCloseDrawer(); onNavigate(Route.AdminUnbanUser)
                        }
                        DrawerLeafItem(uiStr(R.string.nav_banned_list), currentRoute == Route.AdminBannedList, "drawer_banned_list") {
                            onCloseDrawer(); onNavigate(Route.AdminBannedList)
                        }
                    }
                }

                // Broadcast ▼
                DrawerGroupHeader(
                    title = uiStr(R.string.nav_broadcast_group),
                    expanded = broadcastExpanded,
                    testTag = "drawer_group_broadcast",
                    onToggle = { broadcastExpanded = !broadcastExpanded }
                )
                AnimatedVisibility(visible = broadcastExpanded) {
                    Column(modifier = Modifier.padding(start = 16.dp)) {
                        DrawerLeafItem(uiStr(R.string.nav_broadcast), currentRoute == Route.AdminBroadcast, "drawer_broadcast") {
                            onCloseDrawer(); onNavigate(Route.AdminBroadcast)
                        }
                        DrawerLeafItem(uiStr(R.string.nav_scheduled_broadcast), currentRoute == Route.AdminScheduledBroadcast, "drawer_scheduled_broadcast") {
                            onCloseDrawer(); onNavigate(Route.AdminScheduledBroadcast)
                        }
                    }
                }

                // User Tools ▼
                DrawerGroupHeader(
                    title = uiStr(R.string.nav_user_tools),
                    expanded = userToolsExpanded,
                    testTag = "drawer_group_user_tools",
                    onToggle = { userToolsExpanded = !userToolsExpanded }
                )
                AnimatedVisibility(visible = userToolsExpanded) {
                    Column(modifier = Modifier.padding(start = 16.dp)) {
                        DrawerLeafItem(uiStr(R.string.nav_user_search), currentRoute == Route.AdminUserSearch, "drawer_user_search") {
                            onCloseDrawer(); onNavigate(Route.AdminUserSearch)
                        }
                        DrawerLeafItem(uiStr(R.string.nav_message_to_user), currentRoute == Route.AdminMessageUser, "drawer_message_user") {
                            onCloseDrawer(); onNavigate(Route.AdminMessageUser)
                        }
                        DrawerLeafItem(uiStr(R.string.nav_user_detail), currentRoute == Route.AdminUserDetail, "drawer_user_detail") {
                            onCloseDrawer(); onNavigate(Route.AdminUserDetail)
                        }
                        DrawerLeafItem(uiStr(R.string.nav_full_user_info), currentRoute == Route.AdminFullUserInfo, "drawer_full_user_info") {
                            onCloseDrawer(); onNavigate(Route.AdminFullUserInfo)
                        }
                    }
                }

                DrawerLeafItem(uiStr(R.string.nav_check_history), currentRoute == Route.AdminCheckHistory, "drawer_check_history") {
                    onCloseDrawer(); onNavigate(Route.AdminCheckHistory)
                }
                DrawerLeafItem(uiStr(R.string.nav_top_users), currentRoute == Route.AdminTopUsers, "drawer_top_users") {
                    onCloseDrawer(); onNavigate(Route.AdminTopUsers)
                }

                // App Settings ▼
                DrawerGroupHeader(
                    title = uiStr(R.string.nav_app_settings),
                    expanded = appSettingsExpanded,
                    testTag = "drawer_group_settings",
                    onToggle = { appSettingsExpanded = !appSettingsExpanded }
                )
                AnimatedVisibility(visible = appSettingsExpanded) {
                    Column(modifier = Modifier.padding(start = 16.dp)) {
                        DrawerLeafItem(uiStr(R.string.nav_delay_set), currentRoute == Route.AdminDelaySet, "drawer_delay_set") {
                            onCloseDrawer(); onNavigate(Route.AdminDelaySet)
                        }
                        DrawerLeafItem(uiStr(R.string.nav_check_limit_set), currentRoute == Route.AdminCheckLimitSet, "drawer_limit_set") {
                            onCloseDrawer(); onNavigate(Route.AdminCheckLimitSet)
                        }
                        DrawerLeafItem(uiStr(R.string.nav_welcome_msg_set), currentRoute == Route.AdminWelcomeMsgSet, "drawer_welcome_set") {
                            onCloseDrawer(); onNavigate(Route.AdminWelcomeMsgSet)
                        }
                        DrawerLeafItem(uiStr(R.string.nav_pin_msg), currentRoute == Route.AdminPinMsgSet, "drawer_pin_set") {
                            onCloseDrawer(); onNavigate(Route.AdminPinMsgSet)
                        }
                        DrawerLeafItem(uiStr(R.string.nav_daily_report_set), currentRoute == Route.AdminDailyReportSet, "drawer_daily_report_set") {
                            onCloseDrawer(); onNavigate(Route.AdminDailyReportSet)
                        }
                        DrawerLeafItem(uiStr(R.string.nav_user_wa_mode), currentRoute == Route.AdminUserWaMode, "drawer_user_wa_mode") {
                            onCloseDrawer(); onNavigate(Route.AdminUserWaMode)
                        }
                        DrawerLeafItem(uiStr(R.string.nav_app_on_off), currentRoute == Route.AdminAppOnOff, "drawer_app_on_off") {
                            onCloseDrawer(); onNavigate(Route.AdminAppOnOff)
                        }
                    }
                }

                // Admin Management ▼
                DrawerGroupHeader(
                    title = uiStr(R.string.nav_admin_management),
                    expanded = adminMgmtExpanded,
                    testTag = "drawer_group_admin_mgmt",
                    onToggle = { adminMgmtExpanded = !adminMgmtExpanded }
                )
                AnimatedVisibility(visible = adminMgmtExpanded) {
                    Column(modifier = Modifier.padding(start = 16.dp)) {
                        DrawerLeafItem(uiStr(R.string.nav_add_admin), currentRoute == Route.AdminAddAdmin, "drawer_add_admin") {
                            onCloseDrawer(); onNavigate(Route.AdminAddAdmin)
                        }
                        DrawerLeafItem(uiStr(R.string.nav_remove_admin), currentRoute == Route.AdminRemoveAdmin, "drawer_remove_admin") {
                            onCloseDrawer(); onNavigate(Route.AdminRemoveAdmin)
                        }
                        DrawerLeafItem(uiStr(R.string.nav_admin_list), currentRoute == Route.AdminAdminList, "drawer_admin_list") {
                            onCloseDrawer(); onNavigate(Route.AdminAdminList)
                        }
                    }
                }

                // Premium Users ▼
                DrawerGroupHeader(
                    title = uiStr(R.string.nav_premium_users),
                    expanded = premiumExpanded,
                    testTag = "drawer_group_premium",
                    onToggle = { premiumExpanded = !premiumExpanded }
                )
                AnimatedVisibility(visible = premiumExpanded) {
                    Column(modifier = Modifier.padding(start = 16.dp)) {
                        DrawerLeafItem(uiStr(R.string.nav_add_premium), currentRoute == Route.AdminAddPremium, "drawer_add_premium") {
                            onCloseDrawer(); onNavigate(Route.AdminAddPremium)
                        }
                        DrawerLeafItem(uiStr(R.string.nav_remove_premium), currentRoute == Route.AdminRemovePremium, "drawer_remove_premium") {
                            onCloseDrawer(); onNavigate(Route.AdminRemovePremium)
                        }
                        DrawerLeafItem(uiStr(R.string.nav_premium_list), currentRoute == Route.AdminPremiumList, "drawer_premium_list") {
                            onCloseDrawer(); onNavigate(Route.AdminPremiumList)
                        }
                    }
                }

                DrawerLeafItem(
                    uiStr(R.string.nav_support_chat),
                    currentRoute == Route.AdminSupport || currentRoute is Route.AdminSupportChat,
                    "drawer_admin_support"
                ) {
                    onCloseDrawer(); onNavigate(Route.AdminSupport)
                }
                DrawerLeafItem(uiStr(R.string.nav_database), currentRoute == Route.AdminDatabase, "drawer_admin_database") {
                    onCloseDrawer(); onNavigate(Route.AdminDatabase)
                }
                DrawerLeafItem(uiStr(R.string.nav_admin_guide), currentRoute == Route.AdminGuide, "drawer_admin_guide") {
                    onCloseDrawer(); onNavigate(Route.AdminGuide)
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            NavigationDrawerItem(
                label = { StyledText(uiStr(R.string.logout), color = MaterialTheme.colorScheme.error) },
                icon = { Icon(Icons.Default.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                selected = false,
                onClick = { showLogoutConfirm = true },
                modifier = Modifier.testTag("drawer_logout")
            )
        }
    }
}

@Composable
private fun ColorfulUserDrawerButton(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    selected: Boolean,
    testTag: String,
    badgeCount: Int = 0,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = accentColor.copy(alpha = if (selected) 0.26f else 0.13f),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = accentColor.copy(alpha = if (selected) 0.85f else 0.35f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentColor.copy(alpha = 0.24f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(19.dp)
                )
            }
            StyledText(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(accentColor)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = badgeCount.coerceAtMost(99).toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerLeafItem(
    title: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    NavigationDrawerItem(
        label = { StyledText(text = title, maxLines = 1) },
        selected = selected,
        onClick = onClick,
        modifier = Modifier.heightIn(min = 48.dp).testTag(testTag)
    )
}

@Composable
private fun DrawerGroupHeader(
    title: String,
    expanded: Boolean,
    testTag: String,
    onToggle: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (expanded) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f) else MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onToggle)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StyledText(text = title, style = MaterialTheme.typography.labelLarge)
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null
            )
        }
    }
}
