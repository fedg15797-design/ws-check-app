package com.example.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "wa_checker_prefs")

class SecurePreferences(private val context: Context) {

    private object Keys {
        val ENCRYPTED_TOKEN = stringPreferencesKey("encrypted_auth_token")
        val LANGUAGE = stringPreferencesKey("app_language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LAST_SEEN_INBOX_ID = stringPreferencesKey("last_seen_inbox_id")
        val LAST_SEEN_SUPPORT_MSG_ID = stringPreferencesKey("last_seen_support_msg_id")
        val LAST_SEEN_ADMIN_SUPPORT_KEY = stringPreferencesKey("last_seen_admin_support_key")
        val CACHED_LAST_RESULT_JSON = stringPreferencesKey("cached_last_result_json")
        val CACHED_ME_JSON = stringPreferencesKey("cached_me_json")
        val CACHED_LIMIT_JSON = stringPreferencesKey("cached_limit_json")
        val CACHED_INBOX_JSON = stringPreferencesKey("cached_inbox_json")
        val CACHED_SUPPORT_JSON = stringPreferencesKey("cached_support_json")
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "wa_checker_token_aes_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
    }

    val tokenFlow: Flow<String?> = context.dataStore.data.map { prefs ->
        val encoded = prefs[Keys.ENCRYPTED_TOKEN] ?: return@map null
        decryptToken(encoded)
    }

    val languageFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.LANGUAGE] ?: "en"
    }

    val themeModeFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.THEME_MODE] ?: "system"
    }

    suspend fun getToken(): String? = tokenFlow.first()

    suspend fun saveToken(token: String) {
        val encrypted = encryptToken(token)
        context.dataStore.edit { prefs ->
            prefs[Keys.ENCRYPTED_TOKEN] = encrypted
        }
    }

    suspend fun clearToken() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.ENCRYPTED_TOKEN)
            prefs.remove(Keys.CACHED_ME_JSON)
            prefs.remove(Keys.CACHED_LIMIT_JSON)
            prefs.remove(Keys.CACHED_INBOX_JSON)
            prefs.remove(Keys.CACHED_SUPPORT_JSON)
            prefs.remove(Keys.CACHED_LAST_RESULT_JSON)
        }
    }

    suspend fun setLanguage(language: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LANGUAGE] = language
        }
    }

    suspend fun getLanguage(): String = languageFlow.first()

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode
        }
    }

    suspend fun getLastSeenInboxId(): String? =
        context.dataStore.data.first()[Keys.LAST_SEEN_INBOX_ID]

    suspend fun setLastSeenInboxId(id: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_SEEN_INBOX_ID] = id
        }
    }

    suspend fun getLastSeenSupportMsgId(): String? =
        context.dataStore.data.first()[Keys.LAST_SEEN_SUPPORT_MSG_ID]

    suspend fun setLastSeenSupportMsgId(id: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_SEEN_SUPPORT_MSG_ID] = id
        }
    }

    suspend fun getLastSeenAdminSupportKey(): String? =
        context.dataStore.data.first()[Keys.LAST_SEEN_ADMIN_SUPPORT_KEY]

    suspend fun setLastSeenAdminSupportKey(key: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_SEEN_ADMIN_SUPPORT_KEY] = key
        }
    }

    suspend fun saveLastResultJson(json: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.CACHED_LAST_RESULT_JSON] = json
        }
    }

    suspend fun getLastResultJson(): String? =
        context.dataStore.data.first()[Keys.CACHED_LAST_RESULT_JSON]

    suspend fun saveMeJson(json: String) {
        context.dataStore.edit { prefs -> prefs[Keys.CACHED_ME_JSON] = json }
    }

    suspend fun getMeJson(): String? =
        context.dataStore.data.first()[Keys.CACHED_ME_JSON]

    suspend fun saveLimitJson(json: String) {
        context.dataStore.edit { prefs -> prefs[Keys.CACHED_LIMIT_JSON] = json }
    }

    suspend fun getLimitJson(): String? =
        context.dataStore.data.first()[Keys.CACHED_LIMIT_JSON]

    suspend fun saveInboxJson(json: String) {
        context.dataStore.edit { prefs -> prefs[Keys.CACHED_INBOX_JSON] = json }
    }

    suspend fun getInboxJson(): String? =
        context.dataStore.data.first()[Keys.CACHED_INBOX_JSON]

    suspend fun saveSupportJson(json: String) {
        context.dataStore.edit { prefs -> prefs[Keys.CACHED_SUPPORT_JSON] = json }
    }

    suspend fun getSupportJson(): String? =
        context.dataStore.data.first()[Keys.CACHED_SUPPORT_JSON]

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encryptToken(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val buffer = ByteBuffer.allocate(4 + iv.size + cipherBytes.size)
        buffer.putInt(iv.size)
        buffer.put(iv)
        buffer.put(cipherBytes)
        return Base64.encodeToString(buffer.array(), Base64.NO_WRAP)
    }

    private fun decryptToken(encoded: String): String? {
        return runCatching {
            val bytes = Base64.decode(encoded, Base64.NO_WRAP)
            val buffer = ByteBuffer.wrap(bytes)
            val ivSize = buffer.int
            val iv = ByteArray(ivSize)
            buffer.get(iv)
            val cipherBytes = ByteArray(buffer.remaining())
            buffer.get(cipherBytes)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }.getOrNull()
    }
}
