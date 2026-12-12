package com.example.util

import android.content.Context
import com.example.R
import com.example.data.model.InboxMessageDto
import com.example.data.model.NoticeDto

object SystemMessageFormatter {

    fun formatNotice(context: Context, localeState: AppLocaleState, notice: NoticeDto?): String? {
        if (notice == null) return null
        return formatTypeAndParams(context, localeState, notice.type, notice.params, null)
    }

    fun formatInboxMessage(
        context: Context,
        localeState: AppLocaleState,
        msg: InboxMessageDto
    ): Pair<String, String> {
        val title = when (msg.type) {
            "admin_message" -> localeState.getString(context, R.string.message_from_admin)
            "premium_granted" -> localeState.getString(context, R.string.premium_access_granted_title)
            "premium_removed", "premium_expired", "premium_expired_admin" ->
                localeState.getString(context, R.string.premium_member_title)
            "daily_report" -> localeState.getString(context, R.string.daily_report_title)
            "broadcast" -> localeState.getString(context, R.string.nav_broadcast)
            else -> localeState.getString(context, R.string.system_notification)
        }
        val body = formatTypeAndParams(context, localeState, msg.type, msg.params, msg.text)
        return title to body
    }

    private fun formatTypeAndParams(
        context: Context,
        localeState: AppLocaleState,
        type: String?,
        params: Map<String, Any?>?,
        fallbackText: String?
    ): String {
        val p = params ?: emptyMap()
        return when (type) {
            "queue_added" -> {
                val count = (p["count"] as? Number)?.toInt() ?: 0
                localeState.getString(context, R.string.added_to_queue, count)
            }
            "queue_started" -> {
                val count = (p["count"] as? Number)?.toInt() ?: 0
                localeState.getString(context, R.string.starting_from_queue, count)
            }
            "close_to_limit" -> {
                val count = (p["count"] as? Number)?.toInt() ?: 0
                localeState.getString(context, R.string.close_to_daily_limit, count)
            }
            "limit_over" -> localeState.getString(context, R.string.daily_limit_over)
            "premium_granted" -> {
                val duration = p["duration"]?.toString().orEmpty()
                val expiresAt = p["expiresAt"]?.toString().orEmpty()
                val dailyLimit = (p["dailyLimit"] as? Number)?.toInt() ?: 0
                localeState.getString(context, R.string.premium_granted_msg, duration, expiresAt, dailyLimit)
            }
            "premium_removed" -> localeState.getString(context, R.string.premium_removed_msg)
            "premium_expired" -> localeState.getString(context, R.string.premium_expired_user_msg)
            "premium_expired_admin" -> {
                val id = p["userId"]?.toString().orEmpty()
                val username = p["username"]?.toString().orEmpty()
                val email = p["email"]?.toString().orEmpty()
                val duration = p["duration"]?.toString().orEmpty()
                val limit = (p["dailyLimit"] as? Number)?.toInt() ?: 0
                localeState.getString(context, R.string.premium_expired_admin_msg, id, username, email, duration, limit)
            }
            "scheduled_broadcast_done" -> {
                val sent = (p["sent"] as? Number)?.toInt() ?: 0
                val failed = (p["failed"] as? Number)?.toInt() ?: 0
                localeState.getString(context, R.string.scheduled_broadcast_done_msg, sent, failed)
            }
            else -> {
                if (!fallbackText.isNullOrBlank()) {
                    fallbackText
                } else {
                    type ?: ""
                }
            }
        }
    }
}
