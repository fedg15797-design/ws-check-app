package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ui.components.BlockedGateScreen
import com.example.ui.components.StyledText
import com.example.ui.navigation.Route
import com.example.ui.screens.admin.*
import com.example.ui.screens.auth.CreateAccountScreen
import com.example.ui.screens.auth.LoginScreen
import com.example.ui.screens.user.*
import com.example.ui.theme.WaCheckerTheme
import com.example.ui.theme.WaGreen
import com.example.ui.viewmodel.AdminViewModel
import com.example.ui.viewmodel.AppViewModel
import com.example.ui.viewmodel.AuthDest
import com.example.util.AppLocaleState
import com.example.util.LocalAppLocale
import com.example.util.uiStr
import com.example.util.withLocale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var notificationTargetState by mutableStateOf<Route?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        notificationTargetState = extractNotificationRoute(intent)
        setContent {
            WaCheckerRoot(
                pendingRoute = notificationTargetState,
                onConsumedPendingRoute = { notificationTargetState = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractNotificationRoute(intent)?.let { route ->
            notificationTargetState = route
        }
    }

    private fun extractNotificationRoute(intent: Intent?): Route? {
        if (intent == null) return null
        val adminSupportUserId = intent.getStringExtra("open_admin_support_user_id")
        return when {
            !adminSupportUserId.isNullOrBlank() -> Route.AdminSupportChat(adminSupportUserId)
            intent.getBooleanExtra("open_support", false) -> Route.Support
            intent.getBooleanExtra("open_wa", false) -> Route.ConnectWa
            intent.getBooleanExtra("open_inbox", false) -> Route.Inbox
            else -> null
        }
    }
}

@Composable
fun WaCheckerRoot(
    pendingRoute: Route? = null,
    onConsumedPendingRoute: () -> Unit = {},
    appViewModel: AppViewModel = viewModel(),
    adminViewModel: AdminViewModel = viewModel()
) {
    val state by appViewModel.uiState.collectAsStateWithLifecycle()
    val adminState by adminViewModel.state.collectAsStateWithLifecycle()
    val baseContext = LocalContext.current
    val localizedContext = remember(baseContext, state.language) {
        baseContext.withLocale(state.language)
    }
    val localeState = remember(state.language, localizedContext) {
        AppLocaleState(language = state.language, localizedContext = localizedContext)
    }

    val darkTheme = when (state.themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }

    // Request POST_NOTIFICATIONS on Android 13+
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(state.me?.isAdmin) {
        adminViewModel.setAdminSession(state.me?.isAdmin == true)
    }

    LaunchedEffect(state.authDest) {
        if (state.authDest == AuthDest.MAIN && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                baseContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    var showLaunchSplash by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(1400)
        showLaunchSplash = false
    }

    CompositionLocalProvider(LocalAppLocale provides localeState) {
        WaCheckerTheme(darkTheme = darkTheme) {
            if (showLaunchSplash || state.authDest == AuthDest.CHECKING) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = WaGreen,
                                modifier = Modifier.size(84.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.VerifiedUser,
                                        contentDescription = uiStr(R.string.app_name),
                                        tint = Color(0xFF03210E),
                                        modifier = Modifier.size(46.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            StyledText(
                                text = uiStr(R.string.app_name),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            StyledText(
                                text = uiStr(R.string.developer_credit),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(12.dp))
                            CircularProgressIndicator(color = WaGreen, modifier = Modifier.size(28.dp))
                        }
                    }
                }
            } else when (state.authDest) {
                AuthDest.CHECKING -> Unit
                AuthDest.AUTH -> {
                    val authNav = rememberNavController()
                    NavHost(navController = authNav, startDestination = Route.Login) {
                        composable<Route.Login> {
                            LoginScreen(
                                state = state,
                                onLogin = { id, pass -> appViewModel.login(id, pass) },
                                onGoToRegister = {
                                    appViewModel.clearAuthErrors()
                                    authNav.navigate(Route.Register)
                                }
                            )
                        }
                        composable<Route.Register> {
                            CreateAccountScreen(
                                state = state,
                                onRegister = { u, e, p, c -> appViewModel.register(u, e, p, c) },
                                onGoToLogin = {
                                    appViewModel.clearAuthErrors()
                                    authNav.popBackStack()
                                }
                            )
                        }
                    }
                }
                AuthDest.MAIN -> {
                    if (state.isBannedGate || state.isMaintenanceGate) {
                        BlockedGateScreen(
                            isBanned = state.isBannedGate,
                            isMaintenance = state.isMaintenanceGate,
                            onRetry = { appViewModel.refreshMe() },
                            onLogout = { appViewModel.logout() }
                        )
                    } else {
                        MainAuthenticatedShell(
                            pendingRoute = pendingRoute,
                            onConsumedPendingRoute = onConsumedPendingRoute,
                            state = state,
                            adminState = adminState,
                            appViewModel = appViewModel,
                            adminViewModel = adminViewModel
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MainAuthenticatedShell(
    pendingRoute: Route?,
    onConsumedPendingRoute: () -> Unit,
    state: com.example.ui.viewmodel.MainUiState,
    adminState: com.example.ui.viewmodel.AdminUiState,
    appViewModel: AppViewModel,
    adminViewModel: AdminViewModel
) {
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val isAdmin = state.me?.isAdmin == true
    val backStackEntry by navController.currentBackStackEntryAsState()
    var currentRoute by remember { mutableStateOf<Route>(Route.Home) }

    LaunchedEffect(pendingRoute, isAdmin) {
        if (pendingRoute != null) {
            val dest = if (pendingRoute is Route.AdminSupportChat && !isAdmin) {
                Route.Inbox
            } else {
                pendingRoute
            }
            navController.navigate(dest) { launchSingleTop = true }
            onConsumedPendingRoute()
        }
    }

    LaunchedEffect(backStackEntry) {
        val routeName = backStackEntry?.destination?.route ?: return@LaunchedEffect
        currentRoute = when {
            routeName.contains("ConnectWa") -> Route.ConnectWa
            routeName.contains("CheckNumbers") -> Route.CheckNumbers
            routeName.contains("MyLimit") -> Route.MyLimit
            routeName.contains("DownloadResults") -> Route.DownloadResults
            routeName.contains("HowToUse") -> Route.HowToUse
            routeName.contains("AllNumberFile") -> Route.AllNumberFile
            routeName.contains("Inbox") -> Route.Inbox
            routeName.contains("AdminSupportChat") -> Route.AdminSupport
            routeName.contains("AdminSupport") -> Route.AdminSupport
            routeName.contains("Support") -> Route.Support
            routeName.contains("FirebaseSync") -> Route.FirebaseSync
            routeName.contains("Settings") -> Route.Settings
            routeName.contains("AdminDashboard") -> Route.AdminDashboard
            routeName.contains("AdminAllUsers") -> Route.AdminAllUsers
            routeName.contains("AdminStatistics") -> Route.AdminStatistics
            routeName.contains("AdminExportUsers") -> Route.AdminExportUsers
            routeName.contains("AdminBanUser") -> Route.AdminBanUser
            routeName.contains("AdminUnbanUser") -> Route.AdminUnbanUser
            routeName.contains("AdminBannedList") -> Route.AdminBannedList
            routeName.contains("AdminBroadcast") -> Route.AdminBroadcast
            routeName.contains("AdminScheduledBroadcast") -> Route.AdminScheduledBroadcast
            routeName.contains("AdminUserSearch") -> Route.AdminUserSearch
            routeName.contains("AdminMessageUser") -> Route.AdminMessageUser
            routeName.contains("AdminUserDetail") -> Route.AdminUserDetail
            routeName.contains("AdminFullUserInfo") -> Route.AdminFullUserInfo
            routeName.contains("AdminCheckHistory") -> Route.AdminCheckHistory
            routeName.contains("AdminTopUsers") -> Route.AdminTopUsers
            routeName.contains("AdminDelaySet") -> Route.AdminDelaySet
            routeName.contains("AdminCheckLimitSet") -> Route.AdminCheckLimitSet
            routeName.contains("AdminWelcomeMsgSet") -> Route.AdminWelcomeMsgSet
            routeName.contains("AdminPinMsgSet") -> Route.AdminPinMsgSet
            routeName.contains("AdminDailyReportSet") -> Route.AdminDailyReportSet
            routeName.contains("AdminUserWaMode") -> Route.AdminUserWaMode
            routeName.contains("AdminAppOnOff") -> Route.AdminAppOnOff
            routeName.contains("AdminAddAdmin") -> Route.AdminAddAdmin
            routeName.contains("AdminRemoveAdmin") -> Route.AdminRemoveAdmin
            routeName.contains("AdminAdminList") -> Route.AdminAdminList
            routeName.contains("AdminAddPremium") -> Route.AdminAddPremium
            routeName.contains("AdminRemovePremium") -> Route.AdminRemovePremium
            routeName.contains("AdminPremiumList") -> Route.AdminPremiumList
            routeName.contains("AdminDatabase") -> Route.AdminDatabase
            routeName.contains("AdminGuide") -> Route.AdminGuide
            else -> Route.Home
        }
    }

    val openDrawer: () -> Unit = { scope.launch { drawerState.open() } }
    val closeDrawer: () -> Unit = { scope.launch { drawerState.close() } }
    val navigateTo: (Route) -> Unit = { dest ->
        navController.navigate(dest) { launchSingleTop = true }
    }
    val backToHome: () -> Unit = {
        navController.popBackStack(Route.Home, inclusive = false)
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = true,
        drawerContent = {
            AdminDrawerSheet(
                isAdmin = isAdmin,
                unreadInboxCount = state.unreadInboxCount,
                currentRoute = currentRoute,
                onNavigate = { route ->
                    if (route == Route.Home) {
                        backToHome()
                    } else {
                        navigateTo(route)
                    }
                },
                onCloseDrawer = closeDrawer,
                onLogout = { appViewModel.logout() }
            )
        }
    ) {
        NavHost(navController = navController, startDestination = Route.Home) {
            composable<Route.Home> {
                HomeScreen(
                    state = state,
                    onOpenDrawer = openDrawer,
                    onNavigateInbox = { navigateTo(Route.Inbox) },
                    onNavigateSettings = { navigateTo(Route.Settings) },
                    onRefresh = { appViewModel.refreshMe() }
                )
            }
            composable<Route.ConnectWa> {
                ConnectWaScreen(
                    state = state,
                    onBack = { navController.popBackStack() },
                    onConnectQr = { appViewModel.connectWaQr() },
                    onConnectPairing = { phone -> appViewModel.connectWaPairing(phone) },
                    onDisconnect = { appViewModel.disconnectWa() },
                    onRefreshStatus = { appViewModel.refreshWaStatus() }
                )
            }
            composable<Route.CheckNumbers> {
                CheckNumbersScreen(
                    state = state,
                    onBack = { navController.popBackStack() },
                    onStartTextCheck = { text -> appViewModel.startCheckText(text) },
                    onUploadFile = { uri -> appViewModel.uploadCheckFile(uri) }
                )
            }
            composable<Route.MyLimit> {
                MyLimitScreen(
                    state = state,
                    onBack = { navController.popBackStack() },
                    onRefresh = { appViewModel.refreshLimit() }
                )
            }
            composable<Route.DownloadResults> {
                DownloadResultsScreen(
                    state = state,
                    onBack = { navController.popBackStack() },
                    onRefresh = { appViewModel.refreshLastResult() },
                    onOpenCloudSync = { navigateTo(Route.FirebaseSync) }
                )
            }
            composable<Route.HowToUse> {
                HowToUseScreen(onBack = { navController.popBackStack() })
            }
            composable<Route.AllNumberFile> {
                AllNumberFileScreen(onBack = { navController.popBackStack() })
            }
            composable<Route.Inbox> {
                InboxScreen(
                    state = state,
                    onBack = { navController.popBackStack() },
                    onRefresh = { appViewModel.refreshInbox() },
                    onMarkRead = { id -> appViewModel.markInboxRead(id) }
                )
            }
            composable<Route.Support> {
                SupportChatScreen(
                    state = state,
                    onBack = { navController.popBackStack() },
                    onLoad = { appViewModel.loadSupportMessages() },
                    onSend = { text -> appViewModel.sendSupportMessage(text) },
                    onDownloadFile = { url, name -> appViewModel.downloadSupportTxtFile(url, name) }
                )
            }
            composable<Route.FirebaseSync> {
                FirebaseCloudSyncScreen(
                    appState = state,
                    onBack = { navController.popBackStack() }
                )
            }
            composable<Route.Settings> {
                SettingsScreen(
                    state = state,
                    onBack = { navController.popBackStack() },
                    onSetLanguage = { lang -> appViewModel.setLanguage(lang) },
                    onSetThemeMode = { mode -> appViewModel.setThemeMode(mode) },
                    onOpenCloudSync = { navigateTo(Route.FirebaseSync) },
                    onLogout = { appViewModel.logout() }
                )
            }

            // Admin Screens
            composable<Route.AdminDashboard> {
                AdminDashboardScreen(
                    state = adminState,
                    onLoad = { adminViewModel.loadDashboard() },
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminAllUsers> {
                AdminAllUsersScreen(
                    state = adminState,
                    onLoad = { adminViewModel.loadAllUsers() },
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminStatistics> {
                AdminStatisticsScreen(
                    state = adminState,
                    onLoad = { adminViewModel.loadStats() },
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminExportUsers> {
                AdminExportUsersScreen(
                    state = adminState,
                    onExport = { adminViewModel.exportUsers() },
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminBanUser> {
                AdminBanUserScreen(
                    state = adminState,
                    onClear = { adminViewModel.clearFeedback() },
                    onBanUser = { id -> adminViewModel.banUser(id) },
                    onCancel = backToHome,
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminUnbanUser> {
                AdminUnbanUserScreen(
                    state = adminState,
                    onLoadBanned = { adminViewModel.clearFeedback(); adminViewModel.loadBannedUsers() },
                    onUnbanUser = { id -> adminViewModel.unbanUser(id) },
                    onCancel = backToHome,
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminBannedList> {
                AdminBannedListScreen(
                    state = adminState,
                    onLoadBanned = { adminViewModel.loadBannedUsers() },
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminBroadcast> {
                AdminBroadcastScreen(
                    state = adminState,
                    onClear = { adminViewModel.clearFeedback() },
                    onSendBroadcast = { text, uri -> adminViewModel.sendBroadcast(text, uri) },
                    onCancel = backToHome,
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminScheduledBroadcast> {
                AdminScheduledBroadcastScreen(
                    state = adminState,
                    onLoad = { adminViewModel.clearFeedback(); adminViewModel.loadScheduledBroadcasts() },
                    onCreate = { dt, txt -> adminViewModel.createScheduledBroadcast(dt, txt) },
                    onDelete = { id -> adminViewModel.deleteScheduledBroadcast(id) },
                    onCancel = backToHome,
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminUserSearch> {
                AdminUserSearchScreen(
                    state = adminState,
                    onSearch = { q -> adminViewModel.searchUsers(q) },
                    onCancel = backToHome,
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminMessageUser> {
                AdminMessageUserScreen(
                    state = adminState,
                    onClear = { adminViewModel.clearFeedback() },
                    onSend = { id, txt -> adminViewModel.sendMessageToUser(id, txt) },
                    onCancel = backToHome,
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminUserDetail> {
                AdminUserDetailScreen(
                    state = adminState,
                    showPremiumSection = false,
                    onClear = { adminViewModel.clearFeedback() },
                    onLookup = { id -> adminViewModel.loadUserDetail(id) },
                    onCancel = backToHome,
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminFullUserInfo> {
                AdminUserDetailScreen(
                    state = adminState,
                    showPremiumSection = true,
                    onClear = { adminViewModel.clearFeedback() },
                    onLookup = { id -> adminViewModel.loadUserDetail(id) },
                    onCancel = backToHome,
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminCheckHistory> {
                AdminCheckHistoryScreen(
                    state = adminState,
                    onLoad = { adminViewModel.loadRecentHistory() },
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminTopUsers> {
                AdminTopUsersScreen(
                    state = adminState,
                    onLoad = { adminViewModel.loadTopUsers() },
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminDelaySet> {
                AdminDelaySetScreen(
                    state = adminState,
                    onLoad = { adminViewModel.clearFeedback(); adminViewModel.loadSettings() },
                    onSave = { d -> adminViewModel.updateDelay(d) },
                    onCancel = backToHome,
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminCheckLimitSet> {
                AdminCheckLimitSetScreen(
                    state = adminState,
                    onLoad = { adminViewModel.clearFeedback(); adminViewModel.loadSettings() },
                    onSave = { l -> adminViewModel.updateCheckLimit(l) },
                    onCancel = backToHome,
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminWelcomeMsgSet> {
                AdminMessageSettingScreen(
                    title = uiStr(R.string.nav_welcome_msg_set),
                    hint = uiStr(R.string.welcome_message_hint),
                    currentValue = adminState.settings?.welcomeMessage,
                    state = adminState,
                    onLoad = { adminViewModel.clearFeedback(); adminViewModel.loadSettings() },
                    onSave = { txt -> adminViewModel.updateWelcomeMessage(txt); appViewModel.refreshMe() },
                    onCancel = backToHome,
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminPinMsgSet> {
                AdminMessageSettingScreen(
                    title = uiStr(R.string.nav_pin_msg),
                    hint = uiStr(R.string.pin_message_hint),
                    currentValue = adminState.settings?.pinMessage,
                    state = adminState,
                    onLoad = { adminViewModel.clearFeedback(); adminViewModel.loadSettings() },
                    onSave = { txt -> adminViewModel.updatePinMessage(txt); appViewModel.refreshMe() },
                    onCancel = backToHome,
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminDailyReportSet> {
                AdminDailyReportSetScreen(
                    state = adminState,
                    onLoad = { adminViewModel.clearFeedback(); adminViewModel.loadSettings() },
                    onSave = { en, hr -> adminViewModel.updateDailyReport(en, hr) },
                    onCancel = backToHome,
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminUserWaMode> {
                AdminSwitchSettingScreen(
                    title = uiStr(R.string.nav_user_wa_mode),
                    description = uiStr(
                        if (adminState.settings?.userOwnWaMode == true) R.string.user_wa_mode_on_desc
                        else R.string.user_wa_mode_off_desc
                    ),
                    checked = adminState.settings?.userOwnWaMode ?: false,
                    state = adminState,
                    onLoad = { adminViewModel.clearFeedback(); adminViewModel.loadSettings() },
                    onToggle = { enabled -> adminViewModel.updateUserWaMode(enabled); appViewModel.refreshMe() },
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminAppOnOff> {
                AdminSwitchSettingScreen(
                    title = uiStr(R.string.nav_app_on_off),
                    description = uiStr(
                        if (adminState.settings?.maintenance == true) R.string.maintenance_on_msg
                        else R.string.maintenance_off_msg
                    ),
                    checked = !(adminState.settings?.maintenance ?: false),
                    state = adminState,
                    onLoad = { adminViewModel.clearFeedback(); adminViewModel.loadSettings() },
                    onToggle = { appOn -> adminViewModel.updateMaintenanceMode(!appOn); appViewModel.refreshMe() },
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminAddAdmin> {
                AdminAddAdminScreen(
                    state = adminState,
                    onClear = { adminViewModel.clearFeedback() },
                    onAddAdmin = { id -> adminViewModel.addAdmin(id) },
                    onAddAdminWithCredentials = { u, e, p -> adminViewModel.addAdminWithCredentials(u, e, p) },
                    onCancel = backToHome,
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminRemoveAdmin> {
                AdminRemoveAdminScreen(
                    state = adminState,
                    onLoadAdmins = { adminViewModel.clearFeedback(); adminViewModel.loadAdmins() },
                    onRemoveAdmin = { id -> adminViewModel.removeAdmin(id) },
                    onCancel = backToHome,
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminAdminList> {
                AdminListScreen(
                    state = adminState,
                    onLoad = { adminViewModel.loadAdmins() },
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminAddPremium> {
                AdminAddPremiumScreen(
                    state = adminState,
                    isValidDuration = { adminViewModel.isValidDuration(it) },
                    onClear = { adminViewModel.clearFeedback() },
                    onLoadSummary = { adminViewModel.loadPremiumUsers() },
                    onGrant = { id, dur, lim -> adminViewModel.addPremium(id, dur, lim) },
                    onCancel = backToHome,
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminRemovePremium> {
                AdminRemovePremiumScreen(
                    state = adminState,
                    onLoad = { adminViewModel.clearFeedback(); adminViewModel.loadPremiumUsers() },
                    onRemove = { id -> adminViewModel.removePremium(id) },
                    onCancel = backToHome,
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminPremiumList> {
                AdminPremiumListScreen(
                    state = adminState,
                    onLoad = { adminViewModel.loadPremiumUsers() },
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminSupport> {
                AdminSupportListScreen(
                    state = adminState,
                    onLoadThreads = { adminViewModel.clearFeedback(); adminViewModel.loadSupportThreads() },
                    onOpenUserChat = { uid -> navigateTo(Route.AdminSupportChat(uid)) },
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminSupportChat> { entry ->
                val route = entry.toRoute<Route.AdminSupportChat>()
                AdminSupportChatScreen(
                    userId = route.userId,
                    state = adminState,
                    onLoadChat = { uid -> adminViewModel.openSupportChat(uid) },
                    onSendReply = { uid, txt, uri, reset -> adminViewModel.sendAdminSupportReply(uid, txt, uri, reset) },
                    onDownloadFile = { url, name -> adminViewModel.downloadSupportTxtFile(url, name) },
                    onBack = { navController.popBackStack() }
                )
            }
            composable<Route.AdminDatabase> {
                AdminDatabaseScreen(
                    state = adminState,
                    onClear = { adminViewModel.clearFeedback() },
                    onConnectDatabase = { adminViewModel.connectDatabase() },
                    onConnectNewDatabase = { req -> adminViewModel.connectCustomDatabase(req) },
                    onBackupDatabase = { adminViewModel.backupDatabase() },
                    onRestoreDatabase = { uri -> adminViewModel.restoreDatabase(uri) },
                    onOpenFirebaseSync = { navigateTo(Route.FirebaseSync) },
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
            composable<Route.AdminGuide> {
                AdminGuideScreen(
                    onOpenDrawer = openDrawer,
                    onBackToHome = { navigateTo(Route.Settings) }
                )
            }
        }
    }
}
