package com.example.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.WaCheckerApp
import com.example.util.AppLocaleState
import com.example.util.SystemMessageFormatter
import com.example.util.withLocale

class InboxSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        const val CHANNEL_ID = "wa_checker_alerts"
        const val WORK_NAME = "wa_checker_inbox_sync"

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val app = context.applicationContext as? WaCheckerApp
                val lang = runCatching { kotlinx.coroutines.runBlocking { app?.container?.prefs?.getLanguage() ?: "en" } }.getOrDefault("en")
                val localized = context.withLocale(lang)
                val state = AppLocaleState(language = lang, localizedContext = localized)
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    state.getString(localized, R.string.notif_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = state.getString(localized, R.string.notif_channel_desc)
                }
                val manager = context.getSystemService(NotificationManager::class.java)
                manager?.createNotificationChannel(channel)
            }
        }

        fun showNotification(
            context: Context,
            title: String,
            body: String,
            notificationId: Int,
            target: String = "inbox",
            targetUserId: String? = null
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }
            ensureChannel(context)
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                when (target) {
                    "support" -> putExtra("open_support", true)
                    "admin_support" -> {
                        putExtra("open_admin_support_user_id", targetUserId.orEmpty())
                    }
                    "wa" -> putExtra("open_wa", true)
                    else -> putExtra("open_inbox", true)
                }
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
    }

    override suspend fun doWork(): Result {
        val app = applicationContext as? WaCheckerApp ?: return Result.success()
        val container = app.container
        val token = container.prefs.getToken()
        if (token.isNullOrBlank()) return Result.success()
        container.tokenHolder.token = token

        val lang = container.prefs.getLanguage()
        val localized = applicationContext.withLocale(lang)
        val localeState = AppLocaleState(language = lang, localizedContext = localized)

        // 1. Check broadcasts & direct admin inbox messages
        val inboxResult = container.repository.getInbox()
        val messages = inboxResult.getOrNull() ?: return Result.retry()
        val unread = messages.filter { !it.read }
        if (unread.isNotEmpty()) {
            val lastSeenId = container.prefs.getLastSeenInboxId()
            val newest = unread.first()
            if (newest.id != lastSeenId) {
                val newItems = if (lastSeenId == null) {
                    listOf(newest)
                } else {
                    unread.takeWhile { it.id != lastSeenId }
                }
                newItems.take(3).forEachIndexed { index, msg ->
                    val (title, body) = SystemMessageFormatter.formatInboxMessage(localized, localeState, msg)
                    showNotification(
                        context = applicationContext,
                        title = title,
                        body = body,
                        notificationId = 1000 + (msg.id.hashCode() and 0x7FFF) + index,
                        target = "inbox"
                    )
                }
                container.prefs.setLastSeenInboxId(newest.id)
            }
        }

        // 2. Check user support chat replies from admin (peek=true so unread state stays intact)
        val supportMsgs = container.repository.getMySupportMessages(peek = true).getOrNull()
        if (!supportMsgs.isNullOrEmpty()) {
            val newestAdminReply = supportMsgs.lastOrNull { it.senderRole == "admin" && !it.readByUser }
            if (newestAdminReply != null) {
                val lastSupportId = container.prefs.getLastSeenSupportMsgId()
                if (newestAdminReply.id != lastSupportId) {
                    val replyBody = newestAdminReply.text.ifBlank {
                        newestAdminReply.fileName?.let { "📄 $it" }
                            ?: localeState.getString(localized, R.string.support_chat_title)
                    }
                    showNotification(
                        context = applicationContext,
                        title = localeState.getString(localized, R.string.notif_support_from_admin_title),
                        body = replyBody,
                        notificationId = 3000 + (newestAdminReply.id.hashCode() and 0x7FFF),
                        target = "support"
                    )
                    container.prefs.setLastSeenSupportMsgId(newestAdminReply.id)
                }
            }
        }

        // 3. If admin, check unread support messages from users
        val me = container.repository.getMe().getOrNull()
        if (me?.isAdmin == true) {
            val threads = container.repository.getAdminSupportThreads().getOrNull()
            val unreadThread = threads?.firstOrNull { it.unreadCount > 0 && it.lastSenderRole == "user" }
            if (unreadThread != null) {
                val key = "${unreadThread.userId}:${unreadThread.lastMessageAt}:${unreadThread.lastMessage.hashCode()}"
                val lastKey = container.prefs.getLastSeenAdminSupportKey()
                if (key != lastKey) {
                    showNotification(
                        context = applicationContext,
                        title = localeState.getString(localized, R.string.notif_support_from_user_title, unreadThread.username),
                        body = unreadThread.lastMessage,
                        notificationId = 4000 + (unreadThread.userId.hashCode() and 0x7FFF),
                        target = "admin_support",
                        targetUserId = unreadThread.userId
                    )
                    container.prefs.setLastSeenAdminSupportKey(key)
                }
            }
        }

        return Result.success()
    }
}
