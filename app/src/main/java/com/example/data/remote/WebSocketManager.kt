package com.example.data.remote

import com.example.Config
import com.example.data.model.CheckJobDto
import com.example.data.model.InboxMessageDto
import com.example.data.model.SupportMessageDto
import com.example.data.model.WaStatusResponse
import com.squareup.moshi.Moshi
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import okhttp3.*
import org.json.JSONObject

sealed class WsEvent {
    data class WaStatus(val status: WaStatusResponse) : WsEvent()
    data class CheckProgress(val job: CheckJobDto) : WsEvent()
    data class CheckDone(val job: CheckJobDto) : WsEvent()
    data class InboxNew(val message: InboxMessageDto) : WsEvent()
    data class SupportMessage(val message: SupportMessageDto) : WsEvent()
}

class WebSocketManager(
    private val okHttpClient: OkHttpClient,
    private val moshi: Moshi
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _events = MutableSharedFlow<WsEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<WsEvent> = _events.asSharedFlow()

    private var webSocket: WebSocket? = null
    private var currentToken: String? = null
    private var reconnectJob: Job? = null
    private var reconnectAttempt = 0
    private var shouldStayConnected = false

    fun connect(token: String) {
        if (token.isBlank()) return
        if (shouldStayConnected && currentToken == token && webSocket != null) return
        currentToken = token
        shouldStayConnected = true
        reconnectAttempt = 0
        openSocket()
    }

    fun disconnect() {
        shouldStayConnected = false
        currentToken = null
        reconnectJob?.cancel()
        reconnectJob = null
        webSocket?.close(1000, "User disconnected")
        webSocket = null
    }

    private fun openSocket() {
        val token = currentToken ?: return
        webSocket?.cancel()
        val request = Request.Builder()
            .url(Config.wsUrl(token))
            .build()

        webSocket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                reconnectAttempt = 0
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleMessage(text)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                scheduleReconnect()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                scheduleReconnect()
            }
        })
    }

    private fun scheduleReconnect() {
        if (!shouldStayConnected || currentToken.isNullOrBlank()) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            reconnectAttempt = (reconnectAttempt + 1).coerceAtMost(6)
            val delayMs = (1000L * (1 shl (reconnectAttempt - 1))).coerceAtMost(30_000L)
            delay(delayMs)
            if (shouldStayConnected) {
                openSocket()
            }
        }
    }

    private fun handleMessage(raw: String) {
        runCatching {
            val obj = JSONObject(raw)
            val type = obj.optString("type").ifBlank { obj.optString("event") }
            val payloadStr = obj.optJSONObject("data")?.toString()
                ?: obj.optJSONObject("payload")?.toString()
                ?: raw

            when (type) {
                "wa_status" -> {
                    moshi.adapter(WaStatusResponse::class.java).fromJson(payloadStr)?.let {
                        _events.tryEmit(WsEvent.WaStatus(it))
                    }
                }
                "check_progress" -> {
                    moshi.adapter(CheckJobDto::class.java).fromJson(payloadStr)?.let {
                        _events.tryEmit(WsEvent.CheckProgress(it))
                    }
                }
                "check_done" -> {
                    moshi.adapter(CheckJobDto::class.java).fromJson(payloadStr)?.let {
                        _events.tryEmit(WsEvent.CheckDone(it))
                    }
                }
                "inbox_new" -> {
                    moshi.adapter(InboxMessageDto::class.java).fromJson(payloadStr)?.let {
                        _events.tryEmit(WsEvent.InboxNew(it))
                    }
                }
                "support_message" -> {
                    moshi.adapter(SupportMessageDto::class.java).fromJson(payloadStr)?.let {
                        _events.tryEmit(WsEvent.SupportMessage(it))
                    }
                }
            }
        }
    }
}
