package com.example.data.model

import com.squareup.moshi.JsonClass

// --- Error ---
@JsonClass(generateAdapter = true)
data class ApiErrorBody(
    val error: ApiErrorDetail? = null
)

@JsonClass(generateAdapter = true)
data class ApiErrorDetail(
    val code: String? = null,
    val message: String? = null
)

// --- Auth ---
@JsonClass(generateAdapter = true)
data class RegisterRequest(
    val username: String,
    val email: String,
    val password: String
)

@JsonClass(generateAdapter = true)
data class LoginRequest(
    val identifier: String,
    val password: String
)

@JsonClass(generateAdapter = true)
data class AuthResponse(
    val token: String,
    val user: UserDto
)

@JsonClass(generateAdapter = true)
data class UserDto(
    val id: String,
    val username: String,
    val email: String,
    val banned: Boolean = false,
    val joinedAt: String? = null
)

@JsonClass(generateAdapter = true)
data class PremiumInfoDto(
    val active: Boolean = false,
    val duration: String? = null,
    val expiresAt: String? = null,
    val dailyLimit: Int? = null
)

@JsonClass(generateAdapter = true)
data class MeResponse(
    val user: UserDto,
    val isAdmin: Boolean = false,
    val isRootAdmin: Boolean = false,
    val isPremium: Boolean = false,
    val premium: PremiumInfoDto? = null,
    val maintenance: Boolean = false,
    val ownWaMode: Boolean = false,
    val pinMessage: String? = null,
    val welcomeMessage: String? = null
)

// --- Limit & Results ---
@JsonClass(generateAdapter = true)
data class LimitResponse(
    val limit: Int = 0,
    val used: Int = 0,
    val remaining: Int = 999999,
    val unlimited: Boolean = true,
    val premium: PremiumInfoDto? = null
)

@JsonClass(generateAdapter = true)
data class LastResultResponse(
    val checkedAt: String? = null,
    val hasWa: List<String> = emptyList(),
    val noWa: List<String> = emptyList(),
    val errors: List<String> = emptyList()
)

// --- Inbox ---
@JsonClass(generateAdapter = true)
data class InboxMessageDto(
    val id: String,
    val type: String? = null,
    val params: Map<String, Any?>? = null,
    val text: String? = null,
    val mediaUrl: String? = null,
    val mediaType: String? = null,
    val createdAt: String? = null,
    val read: Boolean = false
)

// --- Checks ---
@JsonClass(generateAdapter = true)
data class CheckTextRequest(
    val text: String
)

@JsonClass(generateAdapter = true)
data class NoticeDto(
    val type: String? = null,
    val params: Map<String, Any?>? = null
)

@JsonClass(generateAdapter = true)
data class StartCheckResponse(
    val jobId: String,
    val status: String,
    val total: Int = 0,
    val found: Int = 0,
    val queuePosition: Int = 0,
    val notice: NoticeDto? = null
)

@JsonClass(generateAdapter = true)
data class CheckJobDto(
    val id: String,
    val status: String = "queued",
    val total: Int = 0,
    val done: Int = 0,
    val has: Int = 0,
    val no: Int = 0,
    val err: Int = 0,
    val hasWa: List<String> = emptyList(),
    val noWa: List<String> = emptyList(),
    val errors: List<String> = emptyList()
)

// --- WhatsApp ---
@JsonClass(generateAdapter = true)
data class WaConnectRequest(
    val method: String,
    val phone: String? = null
)

@JsonClass(generateAdapter = true)
data class WaStatusResponse(
    val state: String = "disconnected",
    val qr: String? = null,
    val pairingCode: String? = null,
    val expiresAt: String? = null,
    val error: String? = null,
    val loggedOut: Boolean = false
)

@JsonClass(generateAdapter = true)
data class SimpleOkResponse(
    val ok: Boolean = true,
    val message: String? = null
)

// --- Admin ---
@JsonClass(generateAdapter = true)
data class AdminDashboardResponse(
    val totalUsers: Int = 0,
    val activeUsers: Int = 0,
    val bannedUsers: Int = 0,
    val maintenance: Boolean = false
)

@JsonClass(generateAdapter = true)
data class AdminStatsResponse(
    val totalUsers: Int = 0,
    val activeUsers: Int = 0,
    val bannedUsers: Int = 0,
    val joinedToday: Int = 0,
    val totalChecksToday: Int = 0,
    val waConnected: Boolean = false,
    val maintenance: Boolean = false
)

@JsonClass(generateAdapter = true)
data class AdminUserDetailResponse(
    val user: UserDto,
    val isAdmin: Boolean = false,
    val isRootAdmin: Boolean = false,
    val totalChecks: Int = 0,
    val todayChecks: Int = 0,
    val lastCheckAt: String? = null,
    val lastHasCount: Int = 0,
    val lastNoCount: Int = 0,
    val recentChecks: List<RecentCheckItemDto> = emptyList(),
    val premium: PremiumInfoDto? = null
)

@JsonClass(generateAdapter = true)
data class RecentCheckItemDto(
    val checkedAt: String? = null,
    val total: Int = 0,
    val hasCount: Int = 0,
    val noCount: Int = 0,
    val errCount: Int = 0
)

@JsonClass(generateAdapter = true)
data class BanActionResponse(
    val ok: Boolean = true,
    val user: UserDto? = null
)

@JsonClass(generateAdapter = true)
data class BroadcastResponse(
    val sent: Int = 0,
    val failed: Int = 0
)

@JsonClass(generateAdapter = true)
data class ScheduledBroadcastCreateRequest(
    val scheduledAt: String,
    val text: String
)

@JsonClass(generateAdapter = true)
data class ScheduledBroadcastDto(
    val id: String,
    val scheduledAt: String,
    val text: String,
    val status: String = "pending"
)

@JsonClass(generateAdapter = true)
data class MessageUserRequest(
    val text: String
)

@JsonClass(generateAdapter = true)
data class HistoryUserDto(
    val userId: String,
    val username: String,
    val totalChecks: Int = 0,
    val lastCheckAt: String? = null,
    val hasCount: Int = 0,
    val noCount: Int = 0
)

@JsonClass(generateAdapter = true)
data class TopUserDto(
    val userId: String,
    val username: String,
    val totalChecks: Int = 0
)

@JsonClass(generateAdapter = true)
data class AppSettingsDto(
    val delay: Double = 2.5,
    val checkLimit: Int = 0,
    val welcomeMessage: String? = null,
    val pinMessage: String? = null,
    val dailyReportEnabled: Boolean = false,
    val dailyReportHour: Int = 0,
    val userOwnWaMode: Boolean = false,
    val maintenance: Boolean = false
)

@JsonClass(generateAdapter = true)
data class UpdateSettingsRequest(
    val delay: Double? = null,
    val checkLimit: Int? = null,
    val welcomeMessage: String? = null,
    val pinMessage: String? = null,
    val dailyReportEnabled: Boolean? = null,
    val dailyReportHour: Int? = null,
    val userOwnWaMode: Boolean? = null,
    val maintenance: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class AdminEntryDto(
    val userId: String,
    val username: String,
    val email: String? = null,
    val isRoot: Boolean = false
)

@JsonClass(generateAdapter = true)
data class AddAdminRequest(
    val userId: String? = null,
    val username: String? = null,
    val email: String? = null,
    val password: String? = null
)

@JsonClass(generateAdapter = true)
data class AdminActionResponse(
    val ok: Boolean = true,
    val user: UserDto? = null
)

@JsonClass(generateAdapter = true)
data class AddPremiumRequest(
    val userId: String,
    val duration: String,
    val dailyLimit: Int
)

@JsonClass(generateAdapter = true)
data class PremiumUserDto(
    val userId: String,
    val username: String,
    val email: String? = null,
    val duration: String? = null,
    val expiresAt: String? = null,
    val dailyLimit: Int = 0,
    val active: Boolean = false
)

@JsonClass(generateAdapter = true)
data class PremiumListResponse(
    val total: Int = 0,
    val activeCount: Int = 0,
    val users: List<PremiumUserDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GrantPremiumResponse(
    val ok: Boolean = true,
    val user: UserDto? = null,
    val duration: String? = null,
    val expiresAt: String? = null,
    val dailyLimit: Int = 0
)

// --- Support Chat ---
@JsonClass(generateAdapter = true)
data class SupportMessageDto(
    val id: String,
    val userId: String,
    val senderRole: String,
    val senderAdminId: String? = null,
    val text: String = "",
    val fileUrl: String? = null,
    val fileName: String? = null,
    val readByAdmin: Boolean = false,
    val readByUser: Boolean = false,
    val createdAt: String? = null
)

@JsonClass(generateAdapter = true)
data class SendSupportMessageRequest(
    val text: String
)

@JsonClass(generateAdapter = true)
data class SupportThreadDto(
    val userId: String,
    val username: String,
    val email: String? = null,
    val lastMessage: String = "",
    val lastSenderRole: String = "user",
    val lastMessageAt: String? = null,
    val unreadCount: Int = 0
)

@JsonClass(generateAdapter = true)
data class AdminSupportMessagesResponse(
    val user: UserDto,
    val messages: List<SupportMessageDto> = emptyList()
)

// --- Database Management ---
@JsonClass(generateAdapter = true)
data class DatabaseTablesCountDto(
    val users: Int = 0,
    val admins: Int = 0,
    val premiumUsers: Int = 0,
    val checkJobs: Int = 0,
    val checkHistory: Int = 0,
    val inboxMessages: Int = 0,
    val supportMessages: Int = 0,
    val scheduledBroadcasts: Int = 0
)

@JsonClass(generateAdapter = true)
data class DatabaseStatusResponse(
    val connected: Boolean = false,
    val databaseName: String = "",
    val serverVersion: String = "",
    val latencyMs: Int = 0,
    val checkedAt: String? = null,
    val tables: DatabaseTablesCountDto = DatabaseTablesCountDto()
)

@JsonClass(generateAdapter = true)
data class DatabaseRestoreResponse(
    val ok: Boolean = true,
    val restoredUsers: Int = 0,
    val restoredJobs: Int = 0,
    val restoredMessages: Int = 0
)

@JsonClass(generateAdapter = true)
data class ConnectCustomDatabaseRequest(
    val connectionUrl: String? = null,
    val host: String? = null,
    val port: Int? = null,
    val database: String? = null,
    val username: String? = null,
    val password: String? = null,
    val ssl: Boolean? = null
)
