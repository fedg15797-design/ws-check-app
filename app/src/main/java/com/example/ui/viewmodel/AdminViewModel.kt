package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.WaCheckerApp
import com.example.data.model.*
import com.example.data.remote.ApiException
import com.example.data.remote.WsEvent
import com.example.util.AppLocaleState
import com.example.util.FileHelper
import com.example.util.withLocale
import com.example.worker.InboxSyncWorker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AdminUiState(
    val loading: Boolean = false,
    val message: String? = null,
    val error: String? = null,

    val dashboard: AdminDashboardResponse? = null,
    val stats: AdminStatsResponse? = null,
    val allUsers: List<UserDto> = emptyList(),
    val bannedUsers: List<UserDto> = emptyList(),
    val searchResults: List<UserDto> = emptyList(),
    val searchExecutedQuery: String? = null,
    val userDetail: AdminUserDetailResponse? = null,
    val recentHistory: List<HistoryUserDto> = emptyList(),
    val topUsers: List<TopUserDto> = emptyList(),
    val settings: AppSettingsDto? = null,
    val admins: List<AdminEntryDto> = emptyList(),
    val premiumList: PremiumListResponse? = null,
    val scheduledBroadcasts: List<ScheduledBroadcastDto> = emptyList(),
    val createdScheduledBroadcast: ScheduledBroadcastDto? = null,
    val grantedPremium: GrantPremiumResponse? = null,
    val exportedBytes: ByteArray? = null,
    val exportedFileName: String? = null,
    val exportedCount: Int = 0,

    // Database Connect, Backup & Restore
    val dbConnected: Boolean = false,
    val dbStatus: DatabaseStatusResponse? = null,
    val dbBackupBytes: ByteArray? = null,
    val dbBackupFileName: String? = null,

    // Support Chat (1-to-1 with User)
    val supportThreads: List<SupportThreadDto> = emptyList(),
    val activeSupportUser: UserDto? = null,
    val activeSupportMessages: List<SupportMessageDto> = emptyList(),
    val supportSending: Boolean = false
)

class AdminViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as WaCheckerApp
    private val repo = app.container.repository
    private val prefs = app.container.prefs

    private val _state = MutableStateFlow(AdminUiState())
    val state: StateFlow<AdminUiState> = _state.asStateFlow()

    @Volatile
    private var isAdminSession: Boolean = false

    fun setAdminSession(isAdmin: Boolean) {
        isAdminSession = isAdmin
    }

    init {
        viewModelScope.launch {
            app.container.wsManager.events.collect { event ->
                if (event is WsEvent.SupportMessage && isAdminSession) {
                    val msg = event.message
                    _state.update { s ->
                        val updatedMsgs = if (s.activeSupportUser?.id == msg.userId && s.activeSupportMessages.none { it.id == msg.id }) {
                            s.activeSupportMessages + msg
                        } else {
                            s.activeSupportMessages
                        }
                        s.copy(activeSupportMessages = updatedMsgs)
                    }
                    repo.getAdminSupportThreads().onSuccess { threads ->
                        _state.update { it.copy(supportThreads = threads) }
                    }
                    if (msg.senderRole == "user") {
                        val (ctx, ls) = localeHelper()
                        val senderLabel = _state.value.supportThreads
                            .firstOrNull { it.userId == msg.userId }?.username
                            ?: msg.userId
                        val notifBody = msg.text.ifBlank {
                            msg.fileName?.let { "📄 $it" } ?: ""
                        }
                        prefs.setLastSeenAdminSupportKey("${msg.userId}:${msg.createdAt}:${notifBody.hashCode()}")
                        InboxSyncWorker.showNotification(
                            context = app,
                            title = ls.getString(ctx, R.string.notif_support_from_user_title, senderLabel),
                            body = notifBody,
                            notificationId = 4000 + (msg.id.hashCode() and 0x7FFF),
                            target = "admin_support",
                            targetUserId = msg.userId
                        )
                    }
                }
            }
        }
    }

    private suspend fun localeHelper(): Pair<android.content.Context, AppLocaleState> {
        val lang = prefs.getLanguage()
        val localized = app.withLocale(lang)
        return localized to AppLocaleState(lang, localized)
    }

    fun clearFeedback() {
        _state.update {
            it.copy(
                message = null,
                error = null,
                createdScheduledBroadcast = null,
                grantedPremium = null
            )
        }
    }

    fun loadDashboard() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            repo.getAdminDashboard()
                .onSuccess { d -> _state.update { it.copy(loading = false, dashboard = d) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun loadStats() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            repo.getAdminStats()
                .onSuccess { s -> _state.update { it.copy(loading = false, stats = s) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun loadAllUsers() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            repo.getAdminUsers()
                .onSuccess { u -> _state.update { it.copy(loading = false, allUsers = u) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun exportUsers() {
        viewModelScope.launch {
            val (ctx, ls) = localeHelper()
            _state.update { it.copy(loading = true, error = null, message = null) }
            repo.exportUsers()
                .onSuccess { resp ->
                    val body = resp.body()
                    if (!resp.isSuccessful || body == null) {
                        _state.update { it.copy(loading = false, error = ls.getString(ctx, R.string.file_processing_error)) }
                        return@onSuccess
                    }
                    val bytes = body.bytes()
                    val headerCount = resp.headers()["X-Total-Users"]?.toIntOrNull()
                    val total = headerCount ?: _state.value.dashboard?.totalUsers
                        ?: repo.getAdminUsers().getOrNull()?.size ?: 0
                    val fileName = "users_export_${FileHelper.timestampTag()}.xlsx"
                    val mime = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                    FileHelper.saveToDownloads(app, fileName, mime, bytes)
                    _state.update {
                        it.copy(
                            loading = false,
                            exportedBytes = bytes,
                            exportedFileName = fileName,
                            exportedCount = total,
                            message = ls.getString(ctx, R.string.export_complete, total)
                        )
                    }
                }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun loadBannedUsers() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            repo.getBannedUsers()
                .onSuccess { list -> _state.update { it.copy(loading = false, bannedUsers = list) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun banUser(userId: String) {
        viewModelScope.launch {
            val (ctx, ls) = localeHelper()
            _state.update { it.copy(loading = true, error = null, message = null) }
            repo.banUser(userId.trim())
                .onSuccess { res ->
                    val u = res.user
                    val msg = if (u != null) {
                        ls.getString(ctx, R.string.user_has_been_banned, u.username, u.id)
                    } else {
                        ls.getString(ctx, R.string.user_has_been_banned, userId, userId)
                    }
                    _state.update { it.copy(loading = false, message = msg) }
                }
                .onFailure { e ->
                    val apiErr = e as? ApiException
                    val errMsg = when (apiErr?.code) {
                        "FORBIDDEN", "BAD_INPUT" -> {
                            if (apiErr.message.contains("admin", ignoreCase = true)) {
                                ls.getString(ctx, R.string.admins_cannot_be_banned)
                            } else apiErr.message
                        }
                        "NOT_FOUND" -> ls.getString(ctx, R.string.user_not_found)
                        else -> apiErr?.message ?: e.message
                    }
                    _state.update { it.copy(loading = false, error = errMsg) }
                }
        }
    }

    fun unbanUser(userId: String) {
        viewModelScope.launch {
            val (ctx, ls) = localeHelper()
            _state.update { it.copy(loading = true, error = null, message = null) }
            repo.unbanUser(userId.trim())
                .onSuccess { res ->
                    val u = res.user
                    val msg = if (u != null) {
                        ls.getString(ctx, R.string.user_has_been_unbanned, u.username, u.id)
                    } else {
                        ls.getString(ctx, R.string.user_has_been_unbanned, userId, userId)
                    }
                    _state.update { it.copy(loading = false, message = msg) }
                    loadBannedUsers()
                }
                .onFailure { e ->
                    val apiErr = e as? ApiException
                    val errMsg = if (apiErr?.code == "NOT_FOUND") ls.getString(ctx, R.string.user_not_found) else apiErr?.message
                    _state.update { it.copy(loading = false, error = errMsg) }
                }
        }
    }

    fun sendBroadcast(text: String, mediaUri: Uri?) {
        viewModelScope.launch {
            val (ctx, ls) = localeHelper()
            _state.update {
                it.copy(
                    loading = true,
                    error = null,
                    message = ls.getString(ctx, R.string.broadcast_starting)
                )
            }
            val mediaPart = mediaUri?.let { FileHelper.readUriAsMultipart(app, it, "media").getOrNull()?.second }
            repo.sendBroadcast(text.trim(), mediaPart)
                .onSuccess { res ->
                    _state.update {
                        it.copy(
                            loading = false,
                            message = ls.getString(ctx, R.string.broadcast_done, res.sent, res.failed)
                        )
                    }
                }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message, message = null) } }
        }
    }

    fun loadScheduledBroadcasts() {
        viewModelScope.launch {
            repo.getScheduledBroadcasts()
                .onSuccess { list -> _state.update { it.copy(scheduledBroadcasts = list) } }
        }
    }

    fun createScheduledBroadcast(dateTimeStr: String, text: String) {
        viewModelScope.launch {
            val (ctx, ls) = localeHelper()
            _state.update { it.copy(loading = true, error = null, createdScheduledBroadcast = null) }
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply { isLenient = false }
            val parsed = runCatching { sdf.parse(dateTimeStr.trim()) }.getOrNull()
            if (parsed == null) {
                _state.update { it.copy(loading = false, error = ls.getString(ctx, R.string.time_format_invalid)) }
                return@launch
            }
            if (!parsed.after(Date())) {
                _state.update { it.copy(loading = false, error = ls.getString(ctx, R.string.time_must_be_future)) }
                return@launch
            }
            repo.createScheduledBroadcast(dateTimeStr.trim(), text.trim())
                .onSuccess { dto ->
                    _state.update { it.copy(loading = false, createdScheduledBroadcast = dto) }
                    loadScheduledBroadcasts()
                }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun deleteScheduledBroadcast(id: String) {
        viewModelScope.launch {
            repo.deleteScheduledBroadcast(id).onSuccess { loadScheduledBroadcasts() }
        }
    }

    fun searchUsers(query: String) {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null, searchExecutedQuery = query.trim()) }
            repo.getAdminUsers(query.trim())
                .onSuccess { list -> _state.update { it.copy(loading = false, searchResults = list) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun sendMessageToUser(userId: String, text: String) {
        viewModelScope.launch {
            val (ctx, ls) = localeHelper()
            _state.update { it.copy(loading = true, error = null, message = null) }
            repo.messageUser(userId.trim(), text.trim())
                .onSuccess {
                    _state.update {
                        it.copy(
                            loading = false,
                            message = ls.getString(ctx, R.string.message_sent_to_user, userId.trim())
                        )
                    }
                }
                .onFailure { e ->
                    val apiErr = e as? ApiException
                    val errMsg = if (apiErr?.code == "NOT_FOUND") ls.getString(ctx, R.string.user_not_found) else apiErr?.message
                    _state.update { it.copy(loading = false, error = errMsg) }
                }
        }
    }

    fun loadUserDetail(userId: String) {
        viewModelScope.launch {
            val (ctx, ls) = localeHelper()
            _state.update { it.copy(loading = true, error = null, userDetail = null) }
            repo.getAdminUserDetail(userId.trim())
                .onSuccess { detail -> _state.update { it.copy(loading = false, userDetail = detail) } }
                .onFailure { e ->
                    val apiErr = e as? ApiException
                    val errMsg = if (apiErr?.code == "NOT_FOUND") ls.getString(ctx, R.string.user_not_found) else apiErr?.message
                    _state.update { it.copy(loading = false, error = errMsg) }
                }
        }
    }

    fun loadRecentHistory() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            repo.getRecentHistory()
                .onSuccess { list -> _state.update { it.copy(loading = false, recentHistory = list) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun loadTopUsers() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            repo.getTopUsers()
                .onSuccess { list -> _state.update { it.copy(loading = false, topUsers = list) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun loadSettings() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            repo.getAdminSettings()
                .onSuccess { s -> _state.update { it.copy(loading = false, settings = s) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun updateDelay(rawDelay: String) {
        viewModelScope.launch {
            val (ctx, ls) = localeHelper()
            val value = rawDelay.trim().toDoubleOrNull()
            if (value == null || value < 0.5 || value > 30.0) {
                _state.update { it.copy(error = ls.getString(ctx, R.string.delay_out_of_range), message = null) }
                return@launch
            }
            _state.update { it.copy(loading = true, error = null) }
            repo.updateAdminSettings(UpdateSettingsRequest(delay = value))
                .onSuccess { s ->
                    _state.update {
                        it.copy(loading = false, settings = s, message = ls.getString(ctx, R.string.delay_set_to, value.toString()))
                    }
                }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun updateCheckLimit(rawLimit: String) {
        viewModelScope.launch {
            val (ctx, ls) = localeHelper()
            val value = rawLimit.trim().toIntOrNull()
            if (value == null || value < 0) {
                _state.update { it.copy(error = ls.getString(ctx, R.string.limit_must_be_non_negative), message = null) }
                return@launch
            }
            _state.update { it.copy(loading = true, error = null) }
            repo.updateAdminSettings(UpdateSettingsRequest(checkLimit = value))
                .onSuccess { s ->
                    val display = if (value == 0) ls.getString(ctx, R.string.unlimited) else value.toString()
                    _state.update {
                        it.copy(loading = false, settings = s, message = ls.getString(ctx, R.string.limit_set_to, display))
                    }
                }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun updateWelcomeMessage(text: String) {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null, message = null) }
            repo.updateAdminSettings(UpdateSettingsRequest(welcomeMessage = text))
                .onSuccess { s -> _state.update { it.copy(loading = false, settings = s, message = "✓") } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun updatePinMessage(text: String) {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null, message = null) }
            repo.updateAdminSettings(UpdateSettingsRequest(pinMessage = text))
                .onSuccess { s -> _state.update { it.copy(loading = false, settings = s, message = "✓") } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun updateDailyReport(enabled: Boolean, hourRaw: String) {
        viewModelScope.launch {
            val (ctx, ls) = localeHelper()
            val hour = hourRaw.trim().toIntOrNull()?.coerceIn(0, 23) ?: 0
            _state.update { it.copy(loading = true, error = null) }
            repo.updateAdminSettings(UpdateSettingsRequest(dailyReportEnabled = enabled, dailyReportHour = hour))
                .onSuccess { s ->
                    val msg = if (s.dailyReportEnabled) {
                        ls.getString(ctx, R.string.daily_report_enabled_msg, s.dailyReportHour)
                    } else {
                        ls.getString(ctx, R.string.daily_report_disabled_msg)
                    }
                    _state.update { it.copy(loading = false, settings = s, message = msg) }
                }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun updateUserWaMode(enabled: Boolean) {
        viewModelScope.launch {
            val (ctx, ls) = localeHelper()
            _state.update { it.copy(loading = true, error = null) }
            repo.updateAdminSettings(UpdateSettingsRequest(userOwnWaMode = enabled))
                .onSuccess { s ->
                    val msg = ls.getString(ctx, if (s.userOwnWaMode) R.string.user_wa_mode_on_desc else R.string.user_wa_mode_off_desc)
                    _state.update { it.copy(loading = false, settings = s, message = msg) }
                }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun updateMaintenanceMode(maintenance: Boolean) {
        viewModelScope.launch {
            val (ctx, ls) = localeHelper()
            _state.update { it.copy(loading = true, error = null) }
            repo.updateAdminSettings(UpdateSettingsRequest(maintenance = maintenance))
                .onSuccess { s ->
                    val msg = ls.getString(ctx, if (s.maintenance) R.string.maintenance_on_msg else R.string.maintenance_off_msg)
                    _state.update { it.copy(loading = false, settings = s, message = msg) }
                }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun loadAdmins() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            repo.getAdminList()
                .onSuccess { list -> _state.update { it.copy(loading = false, admins = list) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun addAdmin(userId: String) {
        viewModelScope.launch {
            val (ctx, ls) = localeHelper()
            _state.update { it.copy(loading = true, error = null, message = null) }
            repo.addAdmin(userId.trim())
                .onSuccess { res ->
                    val u = res.user
                    val msg = if (u != null) ls.getString(ctx, R.string.user_now_admin, u.username, u.id)
                    else ls.getString(ctx, R.string.user_now_admin, userId, userId)
                    _state.update { it.copy(loading = false, message = msg) }
                    loadAdmins()
                }
                .onFailure { e ->
                    val apiErr = e as? ApiException
                    val errMsg = if (apiErr?.code == "NOT_FOUND") ls.getString(ctx, R.string.user_not_found) else apiErr?.message
                    _state.update { it.copy(loading = false, error = errMsg) }
                }
        }
    }

    fun addAdminWithCredentials(username: String, email: String, password: String) {
        viewModelScope.launch {
            val (ctx, ls) = localeHelper()
            val uTrim = username.trim()
            val eTrim = email.trim()
            if (!Regex("^[A-Za-z0-9_]{3,20}$").matches(uTrim)) {
                _state.update { it.copy(error = ls.getString(ctx, R.string.err_username_invalid), message = null) }
                return@launch
            }
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(eTrim).matches()) {
                _state.update { it.copy(error = ls.getString(ctx, R.string.err_email_invalid), message = null) }
                return@launch
            }
            if (password.length < 8) {
                _state.update { it.copy(error = ls.getString(ctx, R.string.err_password_short), message = null) }
                return@launch
            }

            _state.update { it.copy(loading = true, error = null, message = null) }
            repo.addAdminWithCredentials(uTrim, eTrim, password)
                .onSuccess { res ->
                    val u = res.user
                    val msg = if (u != null) ls.getString(ctx, R.string.user_now_admin, u.username, u.id)
                    else ls.getString(ctx, R.string.user_now_admin, uTrim, eTrim)
                    _state.update { it.copy(loading = false, message = msg) }
                    loadAdmins()
                }
                .onFailure { e ->
                    val apiErr = e as? ApiException
                    val errMsg = when (apiErr?.code) {
                        "USERNAME_TAKEN" -> ls.getString(ctx, R.string.err_username_taken)
                        "EMAIL_TAKEN" -> ls.getString(ctx, R.string.err_email_taken)
                        else -> apiErr?.message ?: e.message
                    }
                    _state.update { it.copy(loading = false, error = errMsg) }
                }
        }
    }

    fun removeAdmin(userId: String) {
        viewModelScope.launch {
            val (ctx, ls) = localeHelper()
            _state.update { it.copy(loading = true, error = null, message = null) }
            repo.removeAdmin(userId.trim())
                .onSuccess { res ->
                    val u = res.user
                    val msg = if (u != null) ls.getString(ctx, R.string.user_removed_as_admin, u.username, u.id)
                    else ls.getString(ctx, R.string.user_removed_as_admin, userId, userId)
                    _state.update { it.copy(loading = false, message = msg) }
                    loadAdmins()
                }
                .onFailure { e ->
                    val apiErr = e as? ApiException
                    val errMsg = when {
                        apiErr?.code == "FORBIDDEN" -> ls.getString(ctx, R.string.cannot_remove_root_admin)
                        apiErr?.code == "NOT_FOUND" -> ls.getString(ctx, R.string.user_not_an_admin)
                        else -> apiErr?.message
                    }
                    _state.update { it.copy(loading = false, error = errMsg) }
                }
        }
    }

    fun loadPremiumUsers() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            repo.getPremiumUsers()
                .onSuccess { list -> _state.update { it.copy(loading = false, premiumList = list) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun isValidDuration(duration: String): Boolean {
        val trimmed = duration.trim()
        if (trimmed.isEmpty()) return false
        if (Regex("^\\d+$").matches(trimmed)) return trimmed.toIntOrNull()?.let { it > 0 } == true
        val tokenRegex = Regex("^(\\s*\\d+\\s*[mdhsMDHS]\\s*)+$")
        return tokenRegex.matches(trimmed)
    }

    fun addPremium(userId: String, duration: String, dailyLimit: Int) {
        viewModelScope.launch {
            val (ctx, ls) = localeHelper()
            _state.update { it.copy(loading = true, error = null, grantedPremium = null) }
            repo.addPremium(userId.trim(), duration.trim(), dailyLimit)
                .onSuccess { res -> _state.update { it.copy(loading = false, grantedPremium = res) } }
                .onFailure { e ->
                    val apiErr = e as? ApiException
                    val errMsg = if (apiErr?.code == "NOT_FOUND") ls.getString(ctx, R.string.user_not_found) else apiErr?.message
                    _state.update { it.copy(loading = false, error = errMsg) }
                }
        }
    }

    fun removePremium(userId: String) {
        viewModelScope.launch {
            val (ctx, ls) = localeHelper()
            _state.update { it.copy(loading = true, error = null, message = null) }
            repo.removePremium(userId.trim())
                .onSuccess {
                    _state.update { it.copy(loading = false, message = ls.getString(ctx, R.string.premium_access_removed)) }
                    loadPremiumUsers()
                }
                .onFailure { e ->
                    val apiErr = e as? ApiException
                    val errMsg = if (apiErr?.code == "NOT_FOUND") ls.getString(ctx, R.string.premium_user_not_found) else apiErr?.message
                    _state.update { it.copy(loading = false, error = errMsg) }
                }
        }
    }

    // --- Database Connect, Backup & Restore ---
    fun connectDatabase() {
        viewModelScope.launch {
            val (ctx, ls) = localeHelper()
            _state.update { it.copy(loading = true, error = null, message = null) }
            repo.connectDatabase()
                .onSuccess { info ->
                    _state.update {
                        it.copy(
                            loading = false,
                            dbConnected = info.connected,
                            dbStatus = info,
                            message = ls.getString(ctx, R.string.db_connected_success, info.databaseName, info.latencyMs)
                        )
                    }
                }
                .onFailure { e ->
                    _state.update {
                        it.copy(
                            loading = false,
                            dbConnected = false,
                            error = e.message ?: ls.getString(ctx, R.string.db_connect_failed)
                        )
                    }
                }
        }
    }

    fun connectCustomDatabase(request: ConnectCustomDatabaseRequest) {
        viewModelScope.launch {
            val (ctx, ls) = localeHelper()
            _state.update { it.copy(loading = true, error = null, message = null) }
            repo.connectCustomDatabase(request)
                .onSuccess { info ->
                    _state.update {
                        it.copy(
                            loading = false,
                            dbConnected = info.connected,
                            dbStatus = info,
                            message = ls.getString(ctx, R.string.db_connected_success, info.databaseName, info.latencyMs)
                        )
                    }
                }
                .onFailure { e ->
                    _state.update {
                        it.copy(
                            loading = false,
                            error = e.message ?: ls.getString(ctx, R.string.db_connect_failed)
                        )
                    }
                }
        }
    }

    fun backupDatabase() {
        viewModelScope.launch {
            val (ctx, ls) = localeHelper()
            _state.update { it.copy(loading = true, error = null, message = null) }
            repo.backupDatabase()
                .onSuccess { resp ->
                    val body = resp.body()
                    if (!resp.isSuccessful || body == null) {
                        _state.update { it.copy(loading = false, error = ls.getString(ctx, R.string.db_backup_failed)) }
                        return@onSuccess
                    }
                    val bytes = body.bytes()
                    val fileName = "wa_checker_backup_${FileHelper.timestampTag()}.json"
                    FileHelper.saveToDownloads(app, fileName, "application/json", bytes)
                    _state.update {
                        it.copy(
                            loading = false,
                            dbBackupBytes = bytes,
                            dbBackupFileName = fileName,
                            message = ls.getString(ctx, R.string.db_backup_success, fileName)
                        )
                    }
                }
                .onFailure { e ->
                    _state.update { it.copy(loading = false, error = e.message ?: ls.getString(ctx, R.string.db_backup_failed)) }
                }
        }
    }

    fun restoreDatabase(uri: Uri) {
        viewModelScope.launch {
            val (ctx, ls) = localeHelper()
            _state.update { it.copy(loading = true, error = null, message = null) }
            val bytes = FileHelper.readUriBytes(app, uri).getOrNull()
            if (bytes == null) {
                _state.update { it.copy(loading = false, error = ls.getString(ctx, R.string.file_processing_error)) }
                return@launch
            }
            repo.restoreDatabase(bytes)
                .onSuccess { res ->
                    _state.update {
                        it.copy(
                            loading = false,
                            message = ls.getString(ctx, R.string.db_restore_success, res.restoredUsers, res.restoredJobs)
                        )
                    }
                    repo.connectDatabase().onSuccess { info ->
                        _state.update { it.copy(dbConnected = info.connected, dbStatus = info) }
                    }
                }
                .onFailure { e ->
                    _state.update { it.copy(loading = false, error = e.message ?: ls.getString(ctx, R.string.db_restore_failed)) }
                }
        }
    }

    // --- Admin Support Chat (1-to-1 text only) ---
    fun loadSupportThreads() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            repo.getAdminSupportThreads()
                .onSuccess { list -> _state.update { it.copy(loading = false, supportThreads = list) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun openSupportChat(userId: String) {
        val cleanId = userId.trim()
        if (cleanId.isEmpty()) return
        viewModelScope.launch {
            val (ctx, ls) = localeHelper()
            _state.update { it.copy(loading = true, error = null) }
            repo.getAdminSupportMessages(cleanId)
                .onSuccess { res ->
                    _state.update {
                        it.copy(
                            loading = false,
                            activeSupportUser = res.user,
                            activeSupportMessages = res.messages
                        )
                    }
                    repo.getAdminSupportThreads().onSuccess { list ->
                        _state.update { it.copy(supportThreads = list) }
                    }
                }
                .onFailure { e ->
                    val apiErr = e as? ApiException
                    val errMsg = if (apiErr?.code == "NOT_FOUND") ls.getString(ctx, R.string.user_not_found) else apiErr?.message
                    _state.update { it.copy(loading = false, error = errMsg) }
                }
        }
    }

    fun sendAdminSupportReply(userId: String, rawText: String, fileUri: Uri? = null, onSuccessReset: () -> Unit = {}) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty() && fileUri == null) return
        viewModelScope.launch {
            val (ctx, ls) = localeHelper()
            var filePart: okhttp3.MultipartBody.Part? = null
            if (fileUri != null) {
                val fileName = FileHelper.getFileName(app, fileUri)
                val mime = app.contentResolver.getType(fileUri).orEmpty().lowercase()
                val isTxt = fileName.lowercase().endsWith(".txt") || mime.startsWith("text/plain")
                if (!isTxt) {
                    _state.update { it.copy(error = ls.getString(ctx, R.string.only_txt_allowed)) }
                    return@launch
                }
                filePart = FileHelper.readUriAsMultipart(app, fileUri, "file").getOrNull()?.second
                if (filePart == null) {
                    _state.update { it.copy(error = ls.getString(ctx, R.string.file_processing_error)) }
                    return@launch
                }
            }
            _state.update { it.copy(supportSending = true, error = null) }
            repo.sendAdminSupportMessage(userId.trim(), trimmed, filePart)
                .onSuccess { msg ->
                    _state.update { s ->
                        val updated = if (s.activeSupportMessages.any { it.id == msg.id }) {
                            s.activeSupportMessages
                        } else {
                            s.activeSupportMessages + msg
                        }
                        s.copy(supportSending = false, activeSupportMessages = updated)
                    }
                    onSuccessReset()
                }
                .onFailure { e ->
                    _state.update { it.copy(supportSending = false, error = e.message) }
                }
        }
    }

    fun downloadSupportTxtFile(fileUrl: String, fileName: String) {
        viewModelScope.launch {
            val (ctx, ls) = localeHelper()
            val safeName = if (fileName.lowercase().endsWith(".txt")) fileName else "$fileName.txt"
            repo.downloadSupportFile(fileUrl)
                .onSuccess { bytes ->
                    FileHelper.saveToDownloads(app, safeName, "text/plain", bytes)
                        .onSuccess { savedName ->
                            android.widget.Toast.makeText(
                                app,
                                ls.getString(ctx, R.string.support_file_downloaded, savedName),
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        }
                        .onFailure { e -> _state.update { it.copy(error = e.message) } }
                }
                .onFailure { e -> _state.update { it.copy(error = e.message) } }
        }
    }
}
