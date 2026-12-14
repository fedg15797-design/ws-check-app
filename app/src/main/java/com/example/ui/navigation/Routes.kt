package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable sealed interface Route {
    @Serializable data object Login : Route
    @Serializable data object Register : Route
    @Serializable data object Home : Route
    @Serializable data object ConnectWa : Route
    @Serializable data object CheckNumbers : Route
    @Serializable data object MyLimit : Route
    @Serializable data object DownloadResults : Route
    @Serializable data object HowToUse : Route
    @Serializable data object AllNumberFile : Route
    @Serializable data object Inbox : Route
    @Serializable data object Support : Route
    @Serializable data object FirebaseSync : Route
    @Serializable data object Settings : Route

    // Admin routes
    @Serializable data object AdminDashboard : Route
    @Serializable data object AdminAllUsers : Route
    @Serializable data object AdminStatistics : Route
    @Serializable data object AdminExportUsers : Route
    @Serializable data object AdminBanUser : Route
    @Serializable data object AdminUnbanUser : Route
    @Serializable data object AdminBannedList : Route
    @Serializable data object AdminBroadcast : Route
    @Serializable data object AdminScheduledBroadcast : Route
    @Serializable data object AdminUserSearch : Route
    @Serializable data object AdminMessageUser : Route
    @Serializable data object AdminUserDetail : Route
    @Serializable data object AdminFullUserInfo : Route
    @Serializable data object AdminCheckHistory : Route
    @Serializable data object AdminTopUsers : Route
    @Serializable data object AdminDelaySet : Route
    @Serializable data object AdminCheckLimitSet : Route
    @Serializable data object AdminWelcomeMsgSet : Route
    @Serializable data object AdminPinMsgSet : Route
    @Serializable data object AdminDailyReportSet : Route
    @Serializable data object AdminUserWaMode : Route
    @Serializable data object AdminAppOnOff : Route
    @Serializable data object AdminAddAdmin : Route
    @Serializable data object AdminRemoveAdmin : Route
    @Serializable data object AdminAdminList : Route
    @Serializable data object AdminAddPremium : Route
    @Serializable data object AdminRemovePremium : Route
    @Serializable data object AdminPremiumList : Route
    @Serializable data object AdminSupport : Route
    @Serializable data class AdminSupportChat(val userId: String) : Route
    @Serializable data object AdminDatabase : Route
    @Serializable data object AdminGuide : Route
}
