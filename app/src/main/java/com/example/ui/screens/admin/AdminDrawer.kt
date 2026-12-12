package com.example.ui.screens.admin

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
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

            // User Panel — all items inside the 3-line menu
            NavigationDrawerItem(
                label = { StyledText("Home") },
                icon = { Icon(Icons.Default.Home, contentDescription = null) },
                selected = currentRoute == Route.Home,
                onClick = { onCloseDrawer(); onNavigate(Route.Home) },
                modifier = Modifier.testTag("drawer_home")
            )
            DrawerLeafItem(uiStr(R.string.btn_connect_wa), currentRoute == Route.ConnectWa, "drawer_connect_wa") {
                onCloseDrawer(); onNavigate(Route.ConnectWa)
            }
            DrawerLeafItem(uiStr(R.string.btn_check_numbers), currentRoute == Route.CheckNumbers, "drawer_check_numbers") {
                onCloseDrawer(); onNavigate(Route.CheckNumbers)
            }
            DrawerLeafItem(uiStr(R.string.btn_my_limit), currentRoute == Route.MyLimit, "drawer_my_limit") {
                onCloseDrawer(); onNavigate(Route.MyLimit)
            }
            DrawerLeafItem(uiStr(R.string.btn_download_results), currentRoute == Route.DownloadResults, "drawer_download_results") {
                onCloseDrawer(); onNavigate(Route.DownloadResults)
            }
            DrawerLeafItem(uiStr(R.string.btn_how_to_use), currentRoute == Route.HowToUse, "drawer_how_to_use") {
                onCloseDrawer(); onNavigate(Route.HowToUse)
            }
            DrawerLeafItem(uiStr(R.string.btn_all_number_file), currentRoute == Route.AllNumberFile, "drawer_all_number_file") {
                onCloseDrawer(); onNavigate(Route.AllNumberFile)
            }
            val inboxLabel = if (unreadInboxCount > 0) {
                "${uiStr(R.string.btn_inbox)} ($unreadInboxCount)"
            } else {
                uiStr(R.string.btn_inbox)
            }
            DrawerLeafItem(inboxLabel, currentRoute == Route.Inbox, "drawer_inbox") {
                onCloseDrawer(); onNavigate(Route.Inbox)
            }
            DrawerLeafItem(uiStr(R.string.btn_support), currentRoute == Route.Support, "drawer_support") {
                onCloseDrawer(); onNavigate(Route.Support)
            }
            DrawerLeafItem("⚙️ ${uiStr(R.string.settings)}", currentRoute == Route.Settings, "drawer_settings") {
                onCloseDrawer(); onNavigate(Route.Settings)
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
