package com.example

object Config {
    const val BASE_URL = "https://carefree-happiness-production-bacbfdcf.up.railway.app"

    const val OFFICIAL_CHANNEL_URL = "https://t.me/SXNumberhub"
    const val FAST_ADMIN_URL = "https://t.me/Limonff143"
    const val SECOND_ADMIN_URL = "https://t.me/saikatff143"

    fun apiBaseUrl(): String {
        val trimmed = BASE_URL.trimEnd('/')
        return "$trimmed/api/"
    }

    fun wsUrl(token: String): String {
        val trimmed = BASE_URL.trimEnd('/')
        val wsBase = when {
            trimmed.startsWith("https://") -> "wss://" + trimmed.removePrefix("https://")
            trimmed.startsWith("http://") -> "ws://" + trimmed.removePrefix("http://")
            else -> "wss://$trimmed"
        }
        return "$wsBase/ws?token=$token"
    }

    fun resolveMediaUrl(mediaUrl: String?): String? {
        if (mediaUrl.isNullOrBlank()) return null
        if (mediaUrl.startsWith("http://") || mediaUrl.startsWith("https://")) return mediaUrl
        val base = BASE_URL.trimEnd('/')
        val path = if (mediaUrl.startsWith("/")) mediaUrl else "/$mediaUrl"
        return "$base$path"
    }
}
