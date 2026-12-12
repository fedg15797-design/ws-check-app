package com.example.data.repository

import com.example.Config
import com.example.data.local.SecurePreferences
import com.example.data.model.*
import com.example.data.remote.*
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import retrofit2.Response

class WaRepository(
    private val api: WaApiService,
    private val prefs: SecurePreferences,
    private val tokenHolder: TokenHolder,
    private val wsManager: WebSocketManager,
    private val moshi: Moshi
) {
    suspend fun restoreSession(): Boolean {
        val token = prefs.getToken()
        tokenHolder.token = token
        if (!token.isNullOrBlank()) {
            wsManager.connect(token)
            return true
        }
        return false
    }

    suspend fun register(username: String, email: String, password: String): Result<AuthResponse> =
        safeCall {
            val res = api.register(RegisterRequest(username.trim(), email.trim(), password))
            prefs.saveToken(res.token)
            tokenHolder.token = res.token
            wsManager.connect(res.token)
            res
        }

    suspend fun login(identifier: String, password: String): Result<AuthResponse> =
        safeCall {
            val res = api.login(LoginRequest(identifier.trim(), password))
            prefs.saveToken(res.token)
            tokenHolder.token = res.token
            wsManager.connect(res.token)
            res
        }

    suspend fun logout() {
        wsManager.disconnect()
        tokenHolder.token = null
        prefs.clearToken()
    }

    private val inboxListAdapter = moshi.adapter<List<InboxMessageDto>>(
        Types.newParameterizedType(List::class.java, InboxMessageDto::class.java)
    )
    private val supportListAdapter = moshi.adapter<List<SupportMessageDto>>(
        Types.newParameterizedType(List::class.java, SupportMessageDto::class.java)
    )

    suspend fun getMe(): Result<MeResponse> = safeCall {
        val res = api.getMe()
        runCatching { prefs.saveMeJson(moshi.adapter(MeResponse::class.java).toJson(res)) }
        res
    }

    suspend fun getCachedMe(): MeResponse? {
        val json = prefs.getMeJson() ?: return null
        return runCatching { moshi.adapter(MeResponse::class.java).fromJson(json) }.getOrNull()
    }

    suspend fun getMyLimit(): Result<LimitResponse> = safeCall {
        val res = api.getMyLimit()
        runCatching { prefs.saveLimitJson(moshi.adapter(LimitResponse::class.java).toJson(res)) }
        res
    }

    suspend fun getCachedLimit(): LimitResponse? {
        val json = prefs.getLimitJson() ?: return null
        return runCatching { moshi.adapter(LimitResponse::class.java).fromJson(json) }.getOrNull()
    }

    suspend fun getLastResult(): Result<LastResultResponse> = safeCall {
        val res = api.getLastResult()
        runCatching {
            val json = moshi.adapter(LastResultResponse::class.java).toJson(res)
            prefs.saveLastResultJson(json)
        }
        res
    }

    suspend fun getCachedLastResult(): LastResultResponse? {
        val json = prefs.getLastResultJson() ?: return null
        return runCatching {
            moshi.adapter(LastResultResponse::class.java).fromJson(json)
        }.getOrNull()
    }

    suspend fun cacheLastResult(result: LastResultResponse) {
        runCatching {
            val json = moshi.adapter(LastResultResponse::class.java).toJson(result)
            prefs.saveLastResultJson(json)
        }
    }

    suspend fun getInbox(): Result<List<InboxMessageDto>> = safeCall {
        val list = api.getInbox()
        runCatching { prefs.saveInboxJson(inboxListAdapter.toJson(list)) }
        list
    }

    suspend fun getCachedInbox(): List<InboxMessageDto> {
        val json = prefs.getInboxJson() ?: return emptyList()
        return runCatching { inboxListAdapter.fromJson(json) }.getOrNull() ?: emptyList()
    }

    suspend fun markInboxRead(id: String): Result<SimpleOkResponse> = safeCall { api.markInboxRead(id) }

    suspend fun startCheckText(text: String): Result<StartCheckResponse> =
        safeCall { api.startCheckText(CheckTextRequest(text)) }

    suspend fun startCheckFile(filePart: MultipartBody.Part): Result<StartCheckResponse> =
        safeCall { api.startCheckFile(filePart) }

    suspend fun getActiveChecks(): Result<List<CheckJobDto>> = safeCall { api.getActiveChecks() }
    suspend fun getCheckJob(id: String): Result<CheckJobDto> = safeCall { api.getCheckJob(id) }

    suspend fun connectWhatsApp(method: String, phone: String? = null): Result<WaStatusResponse> =
        safeCall { api.connectWhatsApp(WaConnectRequest(method, phone)) }

    suspend fun getWhatsAppStatus(): Result<WaStatusResponse> = safeCall { api.getWhatsAppStatus() }
    suspend fun disconnectWhatsApp(): Result<SimpleOkResponse> = safeCall { api.disconnectWhatsApp() }

    // --- Admin ---
    suspend fun getAdminDashboard(): Result<AdminDashboardResponse> = safeCall { api.getAdminDashboard() }
    suspend fun getAdminStats(): Result<AdminStatsResponse> = safeCall { api.getAdminStats() }
    suspend fun getAdminUsers(q: String? = null): Result<List<UserDto>> = safeCall { api.getAdminUsers(q) }
    suspend fun exportUsers(): Result<Response<ResponseBody>> = safeCall { api.exportUsers() }
    suspend fun getAdminUserDetail(userId: String): Result<AdminUserDetailResponse> = safeCall { api.getAdminUserDetail(userId) }
    suspend fun getBannedUsers(): Result<List<UserDto>> = safeCall { api.getBannedUsers() }
    suspend fun banUser(userId: String): Result<BanActionResponse> = safeCall { api.banUser(userId) }
    suspend fun unbanUser(userId: String): Result<BanActionResponse> = safeCall { api.unbanUser(userId) }

    suspend fun sendBroadcast(text: String, mediaPart: MultipartBody.Part?): Result<BroadcastResponse> =
        safeCall {
            val textBody = text.toRequestBody("text/plain".toMediaTypeOrNull())
            api.sendBroadcast(textBody, mediaPart)
        }

    suspend fun getScheduledBroadcasts(): Result<List<ScheduledBroadcastDto>> = safeCall { api.getScheduledBroadcasts() }
    suspend fun createScheduledBroadcast(scheduledAt: String, text: String): Result<ScheduledBroadcastDto> =
        safeCall { api.createScheduledBroadcast(ScheduledBroadcastCreateRequest(scheduledAt, text)) }

    suspend fun deleteScheduledBroadcast(id: String): Result<SimpleOkResponse> =
        safeCall { api.deleteScheduledBroadcast(id) }

    suspend fun messageUser(userId: String, text: String): Result<SimpleOkResponse> =
        safeCall { api.messageUser(userId, MessageUserRequest(text)) }

    suspend fun getRecentHistory(): Result<List<HistoryUserDto>> = safeCall { api.getRecentHistory() }
    suspend fun getTopUsers(): Result<List<TopUserDto>> = safeCall { api.getTopUsers() }
    suspend fun getAdminSettings(): Result<AppSettingsDto> = safeCall { api.getAdminSettings() }
    suspend fun updateAdminSettings(req: UpdateSettingsRequest): Result<AppSettingsDto> =
        safeCall { api.updateAdminSettings(req) }

    suspend fun getAdminList(): Result<List<AdminEntryDto>> = safeCall { api.getAdminList() }
    suspend fun addAdmin(userId: String): Result<AdminActionResponse> =
        safeCall { api.addAdmin(AddAdminRequest(userId = userId)) }

    suspend fun addAdminWithCredentials(
        username: String,
        email: String,
        password: String
    ): Result<AdminActionResponse> =
        safeCall {
            api.addAdmin(
                AddAdminRequest(
                    username = username.trim(),
                    email = email.trim(),
                    password = password
                )
            )
        }

    suspend fun removeAdmin(userId: String): Result<AdminActionResponse> =
        safeCall { api.removeAdmin(userId) }

    suspend fun getPremiumUsers(): Result<PremiumListResponse> = safeCall { api.getPremiumUsers() }
    suspend fun addPremium(userId: String, duration: String, dailyLimit: Int): Result<GrantPremiumResponse> =
        safeCall { api.addPremium(AddPremiumRequest(userId, duration, dailyLimit)) }

    suspend fun removePremium(userId: String): Result<SimpleOkResponse> =
        safeCall { api.removePremium(userId) }

    // --- Support Chat ---
    suspend fun getMySupportMessages(peek: Boolean = false): Result<List<SupportMessageDto>> =
        safeCall {
            val list = api.getMySupportMessages(if (peek) "1" else null)
            runCatching { prefs.saveSupportJson(supportListAdapter.toJson(list)) }
            list
        }

    suspend fun getCachedSupportMessages(): List<SupportMessageDto> {
        val json = prefs.getSupportJson() ?: return emptyList()
        return runCatching { supportListAdapter.fromJson(json) }.getOrNull() ?: emptyList()
    }

    suspend fun sendMySupportMessage(text: String): Result<SupportMessageDto> =
        safeCall { api.sendMySupportMessage(SendSupportMessageRequest(text.trim())) }

    suspend fun getAdminSupportThreads(): Result<List<SupportThreadDto>> =
        safeCall { api.getAdminSupportThreads() }

    suspend fun getAdminSupportMessages(userId: String): Result<AdminSupportMessagesResponse> =
        safeCall { api.getAdminSupportMessages(userId.trim()) }

    suspend fun sendAdminSupportMessage(
        userId: String,
        text: String,
        filePart: MultipartBody.Part? = null
    ): Result<SupportMessageDto> =
        safeCall {
            val textBody = text.trim().toRequestBody("text/plain".toMediaTypeOrNull())
            api.sendAdminSupportMessage(userId.trim(), textBody, filePart)
        }

    suspend fun downloadSupportFile(fileUrl: String): Result<ByteArray> =
        safeCall {
            val resolved = Config.resolveMediaUrl(fileUrl) ?: error("Invalid file URL")
            val resp = api.downloadFile(resolved)
            val body = resp.body()
            if (!resp.isSuccessful || body == null) error("Download failed")
            body.bytes()
        }

    // --- Database ---
    suspend fun getDatabaseStatus(): Result<DatabaseStatusResponse> =
        safeCall { api.getDatabaseStatus() }

    suspend fun connectDatabase(): Result<DatabaseStatusResponse> =
        safeCall { api.connectDatabase() }

    suspend fun connectCustomDatabase(request: ConnectCustomDatabaseRequest): Result<DatabaseStatusResponse> =
        safeCall { api.connectCustomDatabase(request) }

    suspend fun backupDatabase(): Result<Response<ResponseBody>> =
        safeCall { api.backupDatabase() }

    suspend fun restoreDatabase(jsonBytes: ByteArray): Result<DatabaseRestoreResponse> =
        safeCall {
            val body = jsonBytes.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull())
            api.restoreDatabase(body)
        }

    private suspend inline fun <T> safeCall(crossinline block: suspend () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (t: Throwable) {
            Result.failure(NetworkModule.parseException(t))
        }
    }
}
