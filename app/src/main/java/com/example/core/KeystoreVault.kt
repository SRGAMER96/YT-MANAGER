package com.example.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import org.json.JSONObject
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class ChannelTokenRecord(
    val channelId: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochMs: Long,
    val scope: String,
    val googleAccountEmail: String,
)

data class OAuthPendingSession(
    val state: String,
    val codeVerifier: String,
    val redirectUri: String,
    val clientId: String,
    val expectedChannelId: String?,
    val createdAtMs: Long,
)

data class McpStoredConfig(
    val serverUrl: String,
    val authHeaderName: String,
    val authHeaderValue: String,
)

data class CredentialConfigState(
    val youtubeApiKeyConfigured: Boolean,
    val youtubeOAuthClientIdConfigured: Boolean,
    val youtubeApiKeySource: String,
    val youtubeOAuthClientIdSource: String,
)

/**
 * Hardware-backed Android Keystore AES-256-GCM encrypted vault for sensitive OAuth tokens,
 * optional user-supplied Google Cloud credentials, and MCP server credentials.
 * Tokens are strictly isolated per (userId, channelId) so switching or removing a channel
 * never overwrites or removes another channel's credentials.
 */
class KeystoreVault(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun getOrCreateSecretKey(forceRecreate: Boolean = false): SecretKey? {
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (forceRecreate && keyStore.containsAlias(KEY_ALIAS)) {
                keyStore.deleteEntry(KEY_ALIAS)
            }
            val existing = runCatching { keyStore.getKey(KEY_ALIAS, null) as? SecretKey }.getOrNull()
            if (existing != null) return existing

            if (keyStore.containsAlias(KEY_ALIAS)) {
                runCatching { keyStore.deleteEntry(KEY_ALIAS) }
            }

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
            keyGenerator.generateKey()
        } catch (e: Exception) {
            Log.e(TAG, "AndroidKeyStore key creation failed", e)
            null
        }
    }

    private fun encrypt(plaintext: String): String? {
        for (attempt in 0..1) {
            try {
                val key = getOrCreateSecretKey(forceRecreate = attempt == 1) ?: continue
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, key)
                val iv = cipher.iv
                val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
                val combined = ByteBuffer.allocate(4 + iv.size + ciphertext.size)
                    .putInt(iv.size)
                    .put(iv)
                    .put(ciphertext)
                    .array()
                return Base64.encodeToString(combined, Base64.NO_WRAP)
            } catch (e: Exception) {
                Log.w(TAG, "Encryption attempt ${attempt + 1} failed, retrying with fresh key", e)
            }
        }
        Log.e(TAG, "Unable to encrypt vault entry on this device")
        return null
    }

    private fun decrypt(encoded: String): String? {
        return try {
            val raw = Base64.decode(encoded, Base64.NO_WRAP)
            val buffer = ByteBuffer.wrap(raw)
            val ivLen = buffer.int
            if (ivLen !in 12..16) return null
            val iv = ByteArray(ivLen)
            buffer.get(iv)
            val ciphertext = ByteArray(buffer.remaining())
            buffer.get(ciphertext)
            val key = getOrCreateSecretKey() ?: return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decrypt vault entry", e)
            null
        }
    }

    private fun putEncrypted(key: String, value: String) {
        val cipherText = encrypt(value) ?: return
        prefs.edit().putString(key, cipherText).apply()
    }

    private fun getDecrypted(key: String): String? {
        val raw = prefs.getString(key, null) ?: return null
        return decrypt(raw)
    }

    fun saveChannelToken(userId: String, record: ChannelTokenRecord) {
        require(userId.isNotBlank() && record.channelId.isNotBlank())
        val json = JSONObject().apply {
            put("channelId", record.channelId)
            put("accessToken", record.accessToken)
            put("refreshToken", record.refreshToken)
            put("expiresAtEpochMs", record.expiresAtEpochMs)
            put("scope", record.scope)
            put("googleAccountEmail", record.googleAccountEmail)
        }
        putEncrypted(tokenKey(userId, record.channelId), json.toString())
    }

    fun getChannelToken(userId: String, channelId: String): ChannelTokenRecord? {
        if (userId.isBlank() || channelId.isBlank()) return null
        val raw = getDecrypted(tokenKey(userId, channelId)) ?: return null
        return try {
            val json = JSONObject(raw)
            ChannelTokenRecord(
                channelId = json.getString("channelId"),
                accessToken = json.getString("accessToken"),
                refreshToken = json.optString("refreshToken", ""),
                expiresAtEpochMs = json.optLong("expiresAtEpochMs", 0L),
                scope = json.optString("scope", ""),
                googleAccountEmail = json.optString("googleAccountEmail", ""),
            )
        } catch (e: Exception) {
            Log.e(TAG, "Corrupt channel token record", e)
            null
        }
    }

    fun deleteChannelToken(userId: String, channelId: String) {
        prefs.edit().remove(tokenKey(userId, channelId)).apply()
    }

    fun savePendingOAuth(userId: String, session: OAuthPendingSession) {
        val json = JSONObject().apply {
            put("state", session.state)
            put("codeVerifier", session.codeVerifier)
            put("redirectUri", session.redirectUri)
            put("clientId", session.clientId)
            put("expectedChannelId", session.expectedChannelId ?: "")
            put("createdAtMs", session.createdAtMs)
        }
        putEncrypted("oauth_pending_$userId", json.toString())
    }

    fun consumePendingOAuth(userId: String): OAuthPendingSession? {
        val key = "oauth_pending_$userId"
        val raw = getDecrypted(key) ?: return null
        prefs.edit().remove(key).apply()
        return try {
            val json = JSONObject(raw)
            OAuthPendingSession(
                state = json.getString("state"),
                codeVerifier = json.getString("codeVerifier"),
                redirectUri = json.getString("redirectUri"),
                clientId = json.getString("clientId"),
                expectedChannelId = json.optString("expectedChannelId").takeIf { it.isNotBlank() },
                createdAtMs = json.optLong("createdAtMs", 0L),
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse pending OAuth session", e)
            null
        }
    }

    fun saveMcpConfig(userId: String, config: McpStoredConfig) {
        val json = JSONObject().apply {
            put("serverUrl", config.serverUrl)
            put("authHeaderName", config.authHeaderName)
            put("authHeaderValue", config.authHeaderValue)
        }
        putEncrypted("mcp_config_$userId", json.toString())
    }

    fun getMcpConfig(userId: String): McpStoredConfig {
        val raw = getDecrypted("mcp_config_$userId") ?: return McpStoredConfig("", "Authorization", "")
        return try {
            val json = JSONObject(raw)
            McpStoredConfig(
                serverUrl = json.optString("serverUrl", ""),
                authHeaderName = json.optString("authHeaderName", "Authorization"),
                authHeaderValue = json.optString("authHeaderValue", ""),
            )
        } catch (_: Exception) {
            McpStoredConfig("", "Authorization", "")
        }
    }

    fun saveYouTubeCredentials(userId: String, apiKey: String?, oauthClientId: String?, oauthClientSecret: String?) {
        val json = JSONObject().apply {
            put("apiKey", apiKey.orEmpty().trim())
            put("oauthClientId", oauthClientId.orEmpty().trim())
            put("oauthClientSecret", oauthClientSecret.orEmpty().trim())
        }
        putEncrypted("yt_creds_$userId", json.toString())
    }

    fun resolveYouTubeApiKey(userId: String): String {
        val vaultKey = getVaultCreds(userId)?.optString("apiKey", "").orEmpty().trim()
        if (vaultKey.isNotBlank()) return vaultKey
        return BuildConfig.YOUTUBE_API_KEY.trim().takeIf {
            it.isNotBlank() && !it.startsWith("YOUR_")
        }.orEmpty()
    }

    fun resolveYouTubeOAuthClientId(userId: String): String {
        val vaultClientId = getVaultCreds(userId)?.optString("oauthClientId", "").orEmpty().trim()
        if (vaultClientId.isNotBlank()) return vaultClientId
        return BuildConfig.YOUTUBE_OAUTH_CLIENT_ID.trim().takeIf {
            it.isNotBlank() && !it.startsWith("YOUR_")
        }.orEmpty()
    }

    fun resolveYouTubeOAuthClientSecret(userId: String): String {
        return getVaultCreds(userId)?.optString("oauthClientSecret", "").orEmpty().trim()
    }

    fun getCredentialReadiness(userId: String): CredentialConfigState {
        val vaultJson = getVaultCreds(userId)
        val vaultApiKey = vaultJson?.optString("apiKey", "").orEmpty().trim()
        val vaultClientId = vaultJson?.optString("oauthClientId", "").orEmpty().trim()
        val buildApiKey = BuildConfig.YOUTUBE_API_KEY.trim().takeIf { it.isNotBlank() && !it.startsWith("YOUR_") }.orEmpty()
        val buildClientId = BuildConfig.YOUTUBE_OAUTH_CLIENT_ID.trim().takeIf { it.isNotBlank() && !it.startsWith("YOUR_") }.orEmpty()

        return CredentialConfigState(
            youtubeApiKeyConfigured = vaultApiKey.isNotBlank() || buildApiKey.isNotBlank(),
            youtubeOAuthClientIdConfigured = vaultClientId.isNotBlank() || buildClientId.isNotBlank(),
            youtubeApiKeySource = when {
                vaultApiKey.isNotBlank() -> "Encrypted Device Vault"
                buildApiKey.isNotBlank() -> "AI Studio Secrets (BuildConfig)"
                else -> "Not Configured"
            },
            youtubeOAuthClientIdSource = when {
                vaultClientId.isNotBlank() -> "Encrypted Device Vault"
                buildClientId.isNotBlank() -> "AI Studio Secrets (BuildConfig)"
                else -> "Not Configured"
            },
        )
    }

    private fun getVaultCreds(userId: String): JSONObject? {
        val raw = getDecrypted("yt_creds_$userId") ?: return null
        return try {
            JSONObject(raw)
        } catch (_: Exception) {
            null
        }
    }

    private fun tokenKey(userId: String, channelId: String) = "yt_token_${userId}_${channelId}"

    private companion object {
        const val TAG = "KeystoreVault"
        const val PREFS_NAME = "yt_manager_secure_vault"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "yt_manager_aes256_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
