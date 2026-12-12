package com.example.data.remote

import com.example.data.model.*
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.*

interface WaApiService {

    // --- Auth ---
    @POST("auth/register")
    suspend fun register(@Body body: RegisterRequest): AuthResponse

    @POST("auth/login")
    suspend fun login(@Body body: LoginRequest): AuthResponse

    @GET("me")
    suspend fun getMe(): MeResponse

    // --- User ---
    @GET("me/limit")
    suspend fun getMyLimit(): LimitResponse

    @GET("me/results/last")
    suspend fun getLastResult(): LastResultResponse

    @GET("me/inbox")
    suspend fun getInbox(): List<InboxMessageDto>

    @POST("me/inbox/{id}/read")
    suspend fun markInboxRead(@Path("id") id: String): SimpleOkResponse

    @POST("checks")
    suspend fun startCheckText(@Body body: CheckTextRequest): StartCheckResponse

    @Multipart
    @POST("checks/file")
    suspend fun startCheckFile(@Part file: MultipartBody.Part): StartCheckResponse

    @GET("checks/active")
    suspend fun getActiveChecks(): List<CheckJobDto>

    @GET("checks/{id}")
    suspend fun getCheckJob(@Path("id") id: String): CheckJobDto

    // --- WhatsApp ---
    @POST("wa/connect")
    suspend fun connectWhatsApp(@Body body: WaConnectRequest): WaStatusResponse

    @GET("wa/status")
    suspend fun getWhatsAppStatus(): WaStatusResponse

    @POST("wa/disconnect")
    suspend fun disconnectWhatsApp(): SimpleOkResponse

    // --- Admin ---
    @GET("admin/dashboard")
    suspend fun getAdminDashboard(): AdminDashboardResponse

    @GET("admin/stats")
    suspend fun getAdminStats(): AdminStatsResponse

    @GET("admin/users")
    suspend fun getAdminUsers(@Query("q") query: String? = null): List<UserDto>

    @Streaming
    @GET("admin/users/export")
    suspend fun exportUsers(): Response<ResponseBody>

    @GET("admin/users/{id}")
    suspend fun getAdminUserDetail(@Path("id") userId: String): AdminUserDetailResponse

    @GET("admin/banned")
    suspend fun getBannedUsers(): List<UserDto>

    @POST("admin/users/{id}/ban")
    suspend fun banUser(@Path("id") userId: String): BanActionResponse

    @POST("admin/users/{id}/unban")
    suspend fun unbanUser(@Path("id") userId: String): BanActionResponse

    @Multipart
    @POST("admin/broadcast")
    suspend fun sendBroadcast(
        @Part("text") text: RequestBody,
        @Part media: MultipartBody.Part? = null
    ): BroadcastResponse

    @GET("admin/broadcasts/scheduled")
    suspend fun getScheduledBroadcasts(): List<ScheduledBroadcastDto>

    @POST("admin/broadcasts/scheduled")
    suspend fun createScheduledBroadcast(@Body body: ScheduledBroadcastCreateRequest): ScheduledBroadcastDto

    @DELETE("admin/broadcasts/scheduled/{id}")
    suspend fun deleteScheduledBroadcast(@Path("id") id: String): SimpleOkResponse

    @POST("admin/users/{id}/message")
    suspend fun messageUser(
        @Path("id") userId: String,
        @Body body: MessageUserRequest
    ): SimpleOkResponse

    @GET("admin/history/recent")
    suspend fun getRecentHistory(): List<HistoryUserDto>

    @GET("admin/history/top")
    suspend fun getTopUsers(): List<TopUserDto>

    @GET("admin/settings")
    suspend fun getAdminSettings(): AppSettingsDto

    @PATCH("admin/settings")
    suspend fun updateAdminSettings(@Body body: UpdateSettingsRequest): AppSettingsDto

    @GET("admin/admins")
    suspend fun getAdminList(): List<AdminEntryDto>

    @POST("admin/admins")
    suspend fun addAdmin(@Body body: AddAdminRequest): AdminActionResponse

    @DELETE("admin/admins/{userId}")
    suspend fun removeAdmin(@Path("userId") userId: String): AdminActionResponse

    @GET("admin/premium")
    suspend fun getPremiumUsers(): PremiumListResponse

    @POST("admin/premium")
    suspend fun addPremium(@Body body: AddPremiumRequest): GrantPremiumResponse

    @DELETE("admin/premium/{userId}")
    suspend fun removePremium(@Path("userId") userId: String): SimpleOkResponse

    // --- Support Chat ---
    @GET("me/support/messages")
    suspend fun getMySupportMessages(@Query("peek") peek: String? = null): List<SupportMessageDto>

    @POST("me/support/messages")
    suspend fun sendMySupportMessage(@Body body: SendSupportMessageRequest): SupportMessageDto

    @GET("admin/support/threads")
    suspend fun getAdminSupportThreads(): List<SupportThreadDto>

    @GET("admin/support/{userId}/messages")
    suspend fun getAdminSupportMessages(@Path("userId") userId: String): AdminSupportMessagesResponse

    @Multipart
    @POST("admin/support/{userId}/messages")
    suspend fun sendAdminSupportMessage(
        @Path("userId") userId: String,
        @Part("text") text: RequestBody,
        @Part file: MultipartBody.Part? = null
    ): SupportMessageDto

    @Streaming
    @GET
    suspend fun downloadFile(@Url url: String): Response<ResponseBody>

    // --- Admin Database ---
    @GET("admin/database/status")
    suspend fun getDatabaseStatus(): DatabaseStatusResponse

    @POST("admin/database/connect")
    suspend fun connectDatabase(): DatabaseStatusResponse

    @POST("admin/database/connect-custom")
    suspend fun connectCustomDatabase(@Body body: ConnectCustomDatabaseRequest): DatabaseStatusResponse

    @Streaming
    @GET("admin/database/backup")
    suspend fun backupDatabase(): Response<ResponseBody>

    @POST("admin/database/restore")
    suspend fun restoreDatabase(@Body body: RequestBody): DatabaseRestoreResponse
}
