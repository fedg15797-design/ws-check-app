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
import com.example.util.*
import com.example.worker.InboxSyncWorker
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class AuthDest { CHECKING, AUTH, MAIN }

data class MainUiState(
    val authDest: AuthDest = AuthDest.CHECKING,
    val me: MeResponse? = null,
    val isLoadingMe: Boolean = false,
    val meError: String? = null,
    val isBannedGate: Boolean = false,
    val isMaintenanceGate: Boolean = false,

    // Auth form states
    val authLoading: Boolean = false,
    val authError: String? = null,
    val registerUsernameError: String? = null,
    val registerEmailError: String? = null,
    val registerPasswordError: String? = null,
    val registerConfirmError: String? = null,

    // WhatsApp state
    val waStatus: WaStatusResponse = WaStatusResponse(),
    val waLoading: Boolean = false,
    val waActionMessage: String? = null,
    val waConnectFailed: Boolean = false,

    // Check numbers state
    val activeJob: CheckJobDto? = null,
    val checkLoading: Boolean = false,
    val checkNotice: String? = null,
    val checkError: String? = null,
    val fileUploadStatus: String? = null,
    val limitInfo: LimitResponse? = null,
    val lastResult: LastResultResponse? = null,

    // Inbox
    val inbox: List<InboxMessageDto> = emptyList(),
    val inboxLoading: Boolean = false,

    // Support Chat (Text-only)
    val supportMessages: List<SupportMessageDto> = emptyList(),
    val supportLoading: Boolean = false,
    val supportSending: Boolean = false,
    val supportError: String? = null,

    // Preferences
    val language: String = "en",
    val themeMode: String = "system"
) {
    val unreadInboxCount: Int get() = inbox.count { !it.read }
}

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as WaCheckerApp
    private val container = app.container
    private val repo = container.repository
    private val prefs = container.prefs

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var waPollJob: Job? = null
    private var hasBaselineWaStatus: Boolean = false
    private var waLinkSessionInitiated: Boolean = false

    init {
        observePreferences()
        observeWebSocket()
        bootstrapSession()
    }

    private fun observePreferences() {
        viewModelScope.launch {
            prefs.languageFlow.collect { lang ->
                _uiState.update { it.copy(language = lang) }
            }
        }
        viewModelScope.launch {
            prefs.themeModeFlow.collect { mode ->
                _uiState.update { it.copy(themeMode = mode) }
            }
        }
    }

    private fun observeWebSocket() {
        viewModelScope.launch {
            container.wsManager.events.collect { event ->
                when (event) {
                    is WsEvent.WaStatus -> {
                        applyWaStatusUpdate(event.status)
                    }
                    is WsEvent.CheckProgress -> {
                        _uiState.update { it.copy(activeJob = event.job) }
                    }
                    is WsEvent.CheckDone -> {
                        val last = LastResultResponse(
                            checkedAt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
                                .format(java.util.Date()),
                            hasWa = event.job.hasWa,
                            noWa = event.job.noWa,
                            errors = event.job.errors
                        )
                        repo.cacheLastResult(last)
                        _uiState.update { it.copy(activeJob = event.job, lastResult = last) }
                        refreshLimit()
                    }
                    is WsEvent.InboxNew -> {
                        _uiState.update { state ->
                            val updated = listOf(event.message) + state.inbox.filterNot { it.id == event.message.id }
                            state.copy(inbox = updated)
                        }
                        prefs.setLastSeenInboxId(event.message.id)
                        val lang = _uiState.value.language
                        val localized = app.withLocale(lang)
                        val localeState = AppLocaleState(lang, localized)
                        val (title, body) = SystemMessageFormatter.formatInboxMessage(localized, localeState, event.message)
                        InboxSyncWorker.showNotification(
                            context = app,
                            title = title,
                            body = body,
                            notificationId = 1000 + (event.message.id.hashCode() and 0x7FFF),
                            target = "inbox"
                        )
                    }
                    is WsEvent.SupportMessage -> {
                        val myId = _uiState.value.me?.user?.id
                        if (myId != null && event.message.userId == myId) {
                            val isNew = _uiState.value.supportMessages.none { it.id == event.message.id }
                            _uiState.update { state ->
                                if (state.supportMessages.any { it.id == event.message.id }) {
                                    state
                                } else {
                                    state.copy(supportMessages = state.supportMessages + event.message)
                                }
                            }
                            if (isNew && event.message.senderRole == "admin") {
                                prefs.setLastSeenSupportMsgId(event.message.id)
                                val lang = _uiState.value.language
                                val localized = app.withLocale(lang)
                                val localeState = AppLocaleState(lang, localized)
                                val notifBody = event.message.text.ifBlank {
                                    event.message.fileName?.let { "📄 $it" }
                                        ?: localeState.getString(localized, R.string.support_chat_title)
                                }
                                InboxSyncWorker.showNotification(
                                    context = app,
                                    title = localeState.getString(localized, R.string.notif_support_from_admin_title),
                                    body = notifBody,
                                    notificationId = 3000 + (event.message.id.hashCode() and 0x7FFF),
                                    target = "support"
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    fun bootstrapSession() {
        viewModelScope.launch {
            val hasToken = repo.restoreSession()
            if (!hasToken) {
                _uiState.update { it.copy(authDest = AuthDest.AUTH) }
                return@launch
            }
            val cachedMe = repo.getCachedMe()
            val cachedLimit = repo.getCachedLimit()
            val cachedInbox = repo.getCachedInbox()
            val cachedSupport = repo.getCachedSupportMessages()
            val cachedResult = repo.getCachedLastResult()
            _uiState.update {
                it.copy(
                    authDest = if (cachedMe != null) AuthDest.MAIN else it.authDest,
                    me = cachedMe ?: it.me,
                    isBannedGate = cachedMe?.user?.banned ?: it.isBannedGate,
                    isMaintenanceGate = (cachedMe?.maintenance == true && !cachedMe.isAdmin),
                    limitInfo = cachedLimit ?: it.limitInfo,
                    inbox = if (cachedInbox.isNotEmpty()) cachedInbox else it.inbox,
                    supportMessages = if (cachedSupport.isNotEmpty()) cachedSupport else it.supportMessages,
                    lastResult = cachedResult ?: it.lastResult
                )
            }
            refreshMe(moveToMainOnSuccess = true)
        }
    }

    fun refreshMe(moveToMainOnSuccess: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMe = true, meError = null) }
            repo.getMe()
                .onSuccess { me ->
                    val banned = me.user.banned
                    val maintenanceGate = me.maintenance && !me.isAdmin
                    _uiState.update {
                        it.copy(
                            authDest = if (moveToMainOnSuccess || it.authDest == AuthDest.CHECKING) AuthDest.MAIN else it.authDest,
                            me = me,
                            isLoadingMe = false,
                            isBannedGate = banned,
                            isMaintenanceGate = maintenanceGate
                        )
                    }
                    if (!banned && !maintenanceGate) {
                        refreshDashboardDependencies()
                    }
                }
                .onFailure { err ->
                    val apiErr = err as? ApiException
                    when (apiErr?.code) {
                        "UNAUTHORIZED" -> {
                            repo.logout()
                            _uiState.update { it.copy(authDest = AuthDest.AUTH, isLoadingMe = false, me = null) }
                        }
                        "BANNED" -> {
                            _uiState.update { it.copy(authDest = AuthDest.MAIN, isLoadingMe = false, isBannedGate = true) }
                        }
                        "MAINTENANCE" -> {
                            _uiState.update { it.copy(authDest = AuthDest.MAIN, isLoadingMe = false, isMaintenanceGate = true) }
                        }
                        else -> {
                            _uiState.update {
                                it.copy(
                                    authDest = if (it.authDest == AuthDest.CHECKING) AuthDest.MAIN else it.authDest,
                                    isLoadingMe = false,
                                    meError = apiErr?.message ?: "no internet connection"
                                )
                            }
                        }
                    }
                }
        }
    }

    private fun refreshDashboardDependencies() {
        refreshWaStatus()
        refreshLimit()
        refreshInbox()
        refreshActiveChecks()
        refreshLastResult()
    }

    // --- Auth ---
    fun clearAuthErrors() {
        _uiState.update {
            it.copy(
                authError = null,
                registerUsernameError = null,
                registerEmailError = null,
                registerPasswordError = null,
                registerConfirmError = null
            )
        }
    }

    fun register(username: String, email: String, password: String, confirmPassword: String) {
        clearAuthErrors()
        val lang = _uiState.value.language
        val localized = app.withLocale(lang)
        val localeState = AppLocaleState(lang, localized)

        val trimmedUser = username.trim()
        val trimmedEmail = email.trim()
        val usernameRegex = Regex("^[A-Za-z0-9_]{3,20}$")
        val emailValid = android.util.Patterns.EMAIL_ADDRESS.matcher(trimmedEmail).matches()

        var hasLocalErr = false
        var uErr: String? = null
        var eErr: String? = null
        var pErr: String? = null
        var cErr: String? = null

        if (!usernameRegex.matches(trimmedUser)) {
            uErr = localeState.getString(localized, R.string.err_username_invalid)
            hasLocalErr = true
        }
        if (!emailValid) {
            eErr = localeState.getString(localized, R.string.err_email_invalid)
            hasLocalErr = true
        }
        if (password.length < 8) {
            pErr = localeState.getString(localized, R.string.err_password_short)
            hasLocalErr = true
        }
        if (password != confirmPassword) {
            cErr = localeState.getString(localized, R.string.err_password_mismatch)
            hasLocalErr = true
        }

        if (hasLocalErr) {
            _uiState.update {
                it.copy(
                    registerUsernameError = uErr,
                    registerEmailError = eErr,
                    registerPasswordError = pErr,
                    registerConfirmError = cErr
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(authLoading = true) }
            repo.register(trimmedUser, trimmedEmail, password)
                .onSuccess {
                    _uiState.update { it.copy(authLoading = false, authDest = AuthDest.MAIN) }
                    refreshMe(moveToMainOnSuccess = true)
                }
                .onFailure { err ->
                    val apiErr = err as? ApiException
                    when (apiErr?.code) {
                        "USERNAME_TAKEN" -> _uiState.update {
                            it.copy(authLoading = false, registerUsernameError = localeState.getString(localized, R.string.err_username_taken))
                        }
                        "EMAIL_TAKEN" -> _uiState.update {
                            it.copy(authLoading = false, registerEmailError = localeState.getString(localized, R.string.err_email_taken))
                        }
                        else -> _uiState.update {
                            it.copy(authLoading = false, authError = apiErr?.message ?: localeState.getString(localized, R.string.network_error))
                        }
                    }
                }
        }
    }

    fun login(identifier: String, password: String) {
        clearAuthErrors()
        val lang = _uiState.value.language
        val localized = app.withLocale(lang)
        val localeState = AppLocaleState(lang, localized)

        if (identifier.isBlank() || password.isBlank()) {
            _uiState.update { it.copy(authError = localeState.getString(localized, R.string.incorrect_login)) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(authLoading = true) }
            repo.login(identifier, password)
                .onSuccess {
                    _uiState.update { it.copy(authLoading = false, authDest = AuthDest.MAIN) }
                    refreshMe(moveToMainOnSuccess = true)
                }
                .onFailure { err ->
                    val apiErr = err as? ApiException
                    val msg = if (apiErr?.code == "INVALID_LOGIN" || apiErr?.httpStatus == 401) {
                        localeState.getString(localized, R.string.incorrect_login)
                    } else {
                        apiErr?.message ?: localeState.getString(localized, R.string.network_error)
                    }
                    _uiState.update { it.copy(authLoading = false, authError = msg) }
                }
        }
    }

    fun logout() {
        viewModelScope.launch {
            waPollJob?.cancel()
            repo.logout()
            _uiState.value = MainUiState(
                authDest = AuthDest.AUTH,
                language = _uiState.value.language,
                themeMode = _uiState.value.themeMode
            )
        }
    }

    // --- Language & Theme ---
    fun setLanguage(lang: String) {
        viewModelScope.launch {
            prefs.setLanguage(lang)
        }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch {
            prefs.setThemeMode(mode)
        }
    }

    // --- WhatsApp ---
    private fun applyWaStatusUpdate(status: WaStatusResponse) {
        val prevState = _uiState.value.waStatus.state.lowercase()
        val newState = status.state.lowercase()
        val shouldNotifyConnected = newState == "connected" &&
            ((hasBaselineWaStatus && prevState != "connected") || waLinkSessionInitiated)

        hasBaselineWaStatus = true
        if (newState == "connected") {
            waLinkSessionInitiated = false
        }

        _uiState.update { it.copy(waStatus = status, waConnectFailed = false) }

        if (shouldNotifyConnected) {
            val lang = _uiState.value.language
            val localized = app.withLocale(lang)
            val localeState = AppLocaleState(lang, localized)
            InboxSyncWorker.showNotification(
                context = app,
                title = localeState.getString(localized, R.string.notif_wa_linked_title),
                body = localeState.getString(localized, R.string.notif_wa_linked_body),
                notificationId = 2001,
                target = "wa"
            )
        }
    }

    fun refreshWaStatus() {
        viewModelScope.launch {
            repo.getWhatsAppStatus().onSuccess { status ->
                applyWaStatusUpdate(status)
            }
        }
    }

    fun connectWaQr() {
        viewModelScope.launch {
            waLinkSessionInitiated = true
            _uiState.update { it.copy(waLoading = true, waActionMessage = null, waConnectFailed = false) }
            repo.connectWhatsApp(method = "qr")
                .onSuccess { status ->
                    _uiState.update { it.copy(waLoading = false) }
                    applyWaStatusUpdate(status)
                    startWaPollingWhileConnecting()
                }
                .onFailure { err ->
                    waLinkSessionInitiated = false
                    _uiState.update {
                        it.copy(waLoading = false, waConnectFailed = true, waActionMessage = err.message)
                    }
                }
        }
    }

    fun connectWaPairing(phone: String) {
        val clean = PhoneNumberParser.normalizeForPairing(phone)
        val lang = _uiState.value.language
        val localized = app.withLocale(lang)
        val localeState = AppLocaleState(lang, localized)
        if (clean.length !in 7..15) {
            _uiState.update {
                it.copy(waActionMessage = localeState.getString(localized, R.string.err_phone_too_short))
            }
            return
        }
        viewModelScope.launch {
            waLinkSessionInitiated = true
            _uiState.update {
                it.copy(
                    waLoading = true,
                    waActionMessage = null,
                    waConnectFailed = false,
                    waStatus = it.waStatus.copy(error = null)
                )
            }
            repo.connectWhatsApp(method = "pairing", phone = clean)
                .onSuccess { status ->
                    _uiState.update { it.copy(waLoading = false) }
                    applyWaStatusUpdate(status)
                    startWaPollingWhileConnecting()
                }
                .onFailure { err ->
                    waLinkSessionInitiated = false
                    val apiErr = err as? ApiException
                    val reason = apiErr?.message?.takeIf { it.isNotBlank() }
                        ?: localeState.getString(localized, R.string.link_request_failed)
                    _uiState.update {
                        it.copy(
                            waLoading = false,
                            waConnectFailed = true,
                            waActionMessage = reason
                        )
                    }
                }
        }
    }

    fun disconnectWa() {
        val lang = _uiState.value.language
        val localized = app.withLocale(lang)
        val localeState = AppLocaleState(lang, localized)
        viewModelScope.launch {
            _uiState.update { it.copy(waLoading = true) }
            repo.disconnectWhatsApp()
                .onSuccess {
                    waPollJob?.cancel()
                    waLinkSessionInitiated = false
                    _uiState.update {
                        it.copy(
                            waLoading = false,
                            waStatus = WaStatusResponse(state = "disconnected"),
                            waActionMessage = localeState.getString(localized, R.string.wa_connection_closed)
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(waLoading = false, waActionMessage = err.message) }
                }
        }
    }

    private fun startWaPollingWhileConnecting() {
        waPollJob?.cancel()
        waPollJob = viewModelScope.launch {
            repeat(60) {
                delay(3000)
                val status = repo.getWhatsAppStatus().getOrNull() ?: return@repeat
                applyWaStatusUpdate(status)
                if (status.state == "connected" || status.state == "disconnected") {
                    return@launch
                }
            }
        }
    }

    // --- Check Numbers ---
    fun clearCheckMessages() {
        _uiState.update { it.copy(checkError = null, checkNotice = null, fileUploadStatus = null) }
    }

    fun startCheckText(rawText: String) {
        clearCheckMessages()
        val lang = _uiState.value.language
        val localized = app.withLocale(lang)
        val localeState = AppLocaleState(lang, localized)

        val parsed = PhoneNumberParser.parseNumbers(rawText)
        if (parsed.isEmpty()) {
            _uiState.update {
                it.copy(checkError = localeState.getString(localized, R.string.no_valid_number_found))
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(checkLoading = true) }
            repo.startCheckText(rawText)
                .onSuccess { res -> handleStartCheckResponse(res, localized, localeState) }
                .onFailure { err -> handleCheckFailure(err, localized, localeState) }
        }
    }

    fun uploadCheckFile(uri: Uri) {
        clearCheckMessages()
        val lang = _uiState.value.language
        val localized = app.withLocale(lang)
        val localeState = AppLocaleState(lang, localized)

        val fileName = FileHelper.getFileName(app, uri)
        if (!FileHelper.isValidNumberFileExtension(fileName)) {
            _uiState.update {
                it.copy(checkError = localeState.getString(localized, R.string.invalid_file_type))
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    checkLoading = true,
                    fileUploadStatus = localeState.getString(localized, R.string.downloading_file)
                )
            }
            val partResult = FileHelper.readUriAsMultipart(app, uri)
            val part = partResult.getOrNull()?.second
            if (part == null) {
                _uiState.update {
                    it.copy(
                        checkLoading = false,
                        fileUploadStatus = null,
                        checkError = localeState.getString(localized, R.string.file_processing_error)
                    )
                }
                return@launch
            }

            repo.startCheckFile(part)
                .onSuccess { res ->
                    val foundCount = if (res.found > 0) res.found else res.total
                    _uiState.update {
                        it.copy(
                            fileUploadStatus = if (foundCount > 0) {
                                localeState.getString(localized, R.string.found_numbers_in_file, foundCount)
                            } else {
                                localeState.getString(localized, R.string.no_numbers_in_file)
                            }
                        )
                    }
                    handleStartCheckResponse(res, localized, localeState)
                }
                .onFailure { err ->
                    val apiErr = err as? ApiException
                    if (apiErr?.code == "NO_VALID_NUMBERS") {
                        _uiState.update {
                            it.copy(
                                checkLoading = false,
                                fileUploadStatus = null,
                                checkError = localeState.getString(localized, R.string.no_numbers_in_file)
                            )
                        }
                    } else {
                        handleCheckFailure(err, localized, localeState)
                    }
                }
        }
    }

    private fun handleStartCheckResponse(
        res: StartCheckResponse,
        localized: android.content.Context,
        localeState: AppLocaleState
    ) {
        val noticeText = SystemMessageFormatter.formatNotice(localized, localeState, res.notice)
            ?: if (res.queuePosition > 0) {
                localeState.getString(localized, R.string.added_to_queue, res.total)
            } else null

        _uiState.update {
            it.copy(
                checkLoading = false,
                checkNotice = noticeText,
                activeJob = CheckJobDto(
                    id = res.jobId,
                    status = res.status,
                    total = res.total
                )
            )
        }
        pollJobFallback(res.jobId)
    }

    private fun handleCheckFailure(
        err: Throwable,
        localized: android.content.Context,
        localeState: AppLocaleState
    ) {
        val apiErr = err as? ApiException
        val ownWa = _uiState.value.me?.ownWaMode == true
        val msg = when (apiErr?.code) {
            "WA_NOT_CONNECTED" -> localeState.getString(
                localized,
                if (ownWa) R.string.user_wa_not_connected else R.string.wa_not_connected
            )
            "LIMIT_REACHED" -> localeState.getString(localized, R.string.daily_limit_over)
            "NO_VALID_NUMBERS" -> localeState.getString(localized, R.string.no_valid_number_found)
            else -> apiErr?.message ?: localeState.getString(localized, R.string.file_processing_error)
        }
        _uiState.update { it.copy(checkLoading = false, fileUploadStatus = null, checkError = msg) }
    }

    private fun pollJobFallback(jobId: String) {
        viewModelScope.launch {
            while (true) {
                delay(2500)
                val job = repo.getCheckJob(jobId).getOrNull() ?: break
                _uiState.update { it.copy(activeJob = job) }
                if (job.status == "done" || job.status == "failed") {
                    val last = LastResultResponse(
                        checkedAt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
                            .format(java.util.Date()),
                        hasWa = job.hasWa,
                        noWa = job.noWa,
                        errors = job.errors
                    )
                    repo.cacheLastResult(last)
                    _uiState.update { it.copy(lastResult = last) }
                    refreshLimit()
                    break
                }
            }
        }
    }

    fun refreshActiveChecks() {
        viewModelScope.launch {
            repo.getActiveChecks().onSuccess { jobs ->
                val runningOrQueued = jobs.firstOrNull { it.status == "running" || it.status == "queued" }
                if (runningOrQueued != null) {
                    _uiState.update { it.copy(activeJob = runningOrQueued) }
                    pollJobFallback(runningOrQueued.id)
                }
            }
        }
    }

    fun refreshLimit() {
        viewModelScope.launch {
            repo.getMyLimit().onSuccess { limit ->
                _uiState.update { it.copy(limitInfo = limit) }
            }
        }
    }

    fun refreshLastResult() {
        viewModelScope.launch {
            repo.getLastResult().onSuccess { res ->
                _uiState.update { it.copy(lastResult = res) }
            }
        }
    }

    // --- Inbox ---
    fun refreshInbox() {
        viewModelScope.launch {
            _uiState.update { it.copy(inboxLoading = true) }
            repo.getInbox()
                .onSuccess { list ->
                    _uiState.update { it.copy(inbox = list, inboxLoading = false) }
                    list.firstOrNull()?.id?.let { prefs.setLastSeenInboxId(it) }
                }
                .onFailure {
                    _uiState.update { it.copy(inboxLoading = false) }
                }
        }
    }

    fun markInboxRead(id: String) {
        viewModelScope.launch {
            repo.markInboxRead(id)
            _uiState.update { state ->
                state.copy(inbox = state.inbox.map { if (it.id == id) it.copy(read = true) else it })
            }
        }
    }

    // --- Support Chat (User text-only; can view/download admin .txt files) ---
    fun loadSupportMessages() {
        viewModelScope.launch {
            if (_uiState.value.supportMessages.isEmpty()) {
                val cached = repo.getCachedSupportMessages()
                if (cached.isNotEmpty()) {
                    _uiState.update { it.copy(supportMessages = cached) }
                }
            }
            _uiState.update { it.copy(supportLoading = true, supportError = null) }
            repo.getMySupportMessages()
                .onSuccess { list ->
                    _uiState.update { it.copy(supportLoading = false, supportMessages = list) }
                    list.lastOrNull { it.senderRole == "admin" }?.id?.let { prefs.setLastSeenSupportMsgId(it) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(supportLoading = false, supportError = err.message) }
                }
        }
    }

    fun sendSupportMessage(rawText: String) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(supportSending = true, supportError = null) }
            repo.sendMySupportMessage(trimmed)
                .onSuccess { msg ->
                    _uiState.update { state ->
                        val updated = if (state.supportMessages.any { it.id == msg.id }) {
                            state.supportMessages
                        } else {
                            state.supportMessages + msg
                        }
                        state.copy(supportSending = false, supportMessages = updated)
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(supportSending = false, supportError = err.message) }
                }
        }
    }

    fun downloadSupportTxtFile(fileUrl: String, fileName: String) {
        viewModelScope.launch {
            val lang = _uiState.value.language
            val localized = app.withLocale(lang)
            val localeState = AppLocaleState(lang, localized)
            val safeName = if (fileName.lowercase().endsWith(".txt")) fileName else "$fileName.txt"
            repo.downloadSupportFile(fileUrl)
                .onSuccess { bytes ->
                    FileHelper.saveToDownloads(app, safeName, "text/plain", bytes)
                        .onSuccess { savedName ->
                            android.widget.Toast.makeText(
                                app,
                                localeState.getString(localized, R.string.support_file_downloaded, savedName),
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        }
                        .onFailure { err ->
                            _uiState.update { it.copy(supportError = err.message) }
                        }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(supportError = err.message) }
                }
        }
    }
}
