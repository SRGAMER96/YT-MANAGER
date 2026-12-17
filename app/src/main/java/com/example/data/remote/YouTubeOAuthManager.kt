package com.example.data.remote

import android.net.Uri
import android.util.Base64
import android.util.Log
import com.example.core.ChannelTokenRecord
import com.example.core.KeystoreVault
import com.example.core.OAuthPendingSession
import com.example.data.model.ChannelConnectionStatus
import com.example.data.model.ConnectedChannel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

data class OAuthExchangeResult(
    val channels: List<ConnectedChannel>,
    val googleAccountEmail: String,
)

/**
 * Implements Google OAuth 2.0 Authorization Code Flow with PKCE and cryptographic CSRF `state`
 * validation for connecting multiple YouTube accounts/channels independently.
 */
class YouTubeOAuthManager(
    private val vault: KeystoreVault,
    private val youTubeApi: YouTubeApiService,
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    fun buildAuthorizationUri(
        userId: String,
        redirectUri: String,
        expectedChannelId: String? = null,
    ): Result<Uri> {
        val clientId = vault.resolveYouTubeOAuthClientId(userId)
        if (clientId.isBlank()) {
            return Result.failure(
                IllegalStateException(
                    "YouTube OAuth Client ID is not configured. Add YOUTUBE_OAUTH_CLIENT_ID in AI Studio Secrets or in Channel Manager Credentials."
                )
            )
        }

        val state = generateRandomUrlSafe(24)
        val codeVerifier = generateRandomUrlSafe(48)
        val codeChallenge = sha256Base64Url(codeVerifier)

        vault.savePendingOAuth(
            userId = userId,
            session = OAuthPendingSession(
                state = state,
                codeVerifier = codeVerifier,
                redirectUri = redirectUri,
                clientId = clientId,
                expectedChannelId = expectedChannelId,
                createdAtMs = System.currentTimeMillis(),
            )
        )

        val uri = Uri.parse(AUTH_ENDPOINT).buildUpon()
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("redirect_uri", redirectUri)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", REQUIRED_SCOPES.joinToString(" "))
            .appendQueryParameter("access_type", "offline")
            .appendQueryParameter("include_granted_scopes", "true")
            .appendQueryParameter("prompt", "consent select_account")
            .appendQueryParameter("state", state)
            .appendQueryParameter("code_challenge", codeChallenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .build()

        return Result.success(uri)
    }

    suspend fun handleOAuthRedirect(
        userId: String,
        callbackUri: Uri,
    ): Result<OAuthExchangeResult> = withContext(Dispatchers.IO) {
        try {
            val errorParam = callbackUri.getQueryParameter("error")
            if (!errorParam.isNullOrBlank()) {
                val errorDesc = callbackUri.getQueryParameter("error_description") ?: errorParam
                return@withContext Result.failure(IllegalStateException("Google OAuth rejected: $errorDesc"))
            }

            val returnedState = callbackUri.getQueryParameter("state").orEmpty()
            val code = callbackUri.getQueryParameter("code").orEmpty()
            if (code.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Authorization code missing in OAuth callback."))
            }

            val pending = vault.consumePendingOAuth(userId)
                ?: return@withContext Result.failure(
                    IllegalStateException("No active OAuth session found or session already consumed. Please retry.")
                )

            if (returnedState.isBlank() || returnedState != pending.state) {
                return@withContext Result.failure(
                    SecurityException("OAuth CSRF state validation failed. Authorization aborted.")
                )
            }

            if (System.currentTimeMillis() - pending.createdAtMs > 15 * 60_000L) {
                return@withContext Result.failure(
                    IllegalStateException("OAuth authorization session expired. Please start again.")
                )
            }

            val formBuilder = FormBody.Builder()
                .add("client_id", pending.clientId)
                .add("code", code)
                .add("code_verifier", pending.codeVerifier)
                .add("redirect_uri", pending.redirectUri)
                .add("grant_type", "authorization_code")

            val clientSecret = vault.resolveYouTubeOAuthClientSecret(userId)
            if (clientSecret.isNotBlank()) {
                formBuilder.add("client_secret", clientSecret)
            }

            val tokenRequest = Request.Builder()
                .url(TOKEN_ENDPOINT)
                .post(formBuilder.build())
                .build()

            val tokenJson = httpClient.newCall(tokenRequest).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val errMsg = runCatching { JSONObject(body).optString("error_description", body) }
                        .getOrDefault(body)
                    return@withContext Result.failure(
                        IllegalStateException("Token exchange failed (${response.code}): $errMsg")
                    )
                }
                JSONObject(body)
            }

            val accessToken = tokenJson.getString("access_token")
            val refreshToken = tokenJson.optString("refresh_token", "")
            val expiresInSec = tokenJson.optLong("expires_in", 3600L)
            val grantedScope = tokenJson.optString("scope", REQUIRED_SCOPES.joinToString(" "))
            val expiresAtMs = System.currentTimeMillis() + (expiresInSec - 60L).coerceAtLeast(60L) * 1000L

            val googleEmail = fetchGoogleUserEmail(accessToken)
            val channels = youTubeApi.fetchOwnedChannels(accessToken).getOrElse { err ->
                return@withContext Result.failure(err)
            }

            if (channels.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("This Google account has no YouTube channel associated with it.")
                )
            }

            val matchedChannels = if (pending.expectedChannelId != null) {
                val target = channels.filter { it.channelId == pending.expectedChannelId }
                if (target.isEmpty()) {
                    return@withContext Result.failure(
                        SecurityException(
                            "Authorized account does not own target channel ${pending.expectedChannelId}."
                        )
                    )
                }
                target
            } else {
                channels
            }

            val savedChannels = matchedChannels.map { channel ->
                val existingRefresh = vault.getChannelToken(userId, channel.channelId)?.refreshToken.orEmpty()
                val effectiveRefresh = refreshToken.ifBlank { existingRefresh }
                vault.saveChannelToken(
                    userId = userId,
                    record = ChannelTokenRecord(
                        channelId = channel.channelId,
                        accessToken = accessToken,
                        refreshToken = effectiveRefresh,
                        expiresAtEpochMs = expiresAtMs,
                        scope = grantedScope,
                        googleAccountEmail = googleEmail,
                    )
                )
                channel.copy(
                    userId = userId,
                    googleAccountEmail = googleEmail.ifBlank { null },
                    connectionStatus = ChannelConnectionStatus.CONNECTED.name,
                )
            }

            Result.success(OAuthExchangeResult(savedChannels, googleEmail))
        } catch (e: Exception) {
            Log.e(TAG, "OAuth redirect exchange failed", e)
            Result.failure(e)
        }
    }

    /**
     * Resolves a valid access token strictly for the specified [channelId], refreshing via its
     * dedicated refresh token if expired. Never falls back to another channel's credentials.
     */
    suspend fun getValidAccessToken(userId: String, channelId: String): Result<String> = withContext(Dispatchers.IO) {
        val record = vault.getChannelToken(userId, channelId)
            ?: return@withContext Result.failure(
                IllegalStateException("No encrypted OAuth token stored for channel $channelId. Please reconnect this channel.")
            )

        if (System.currentTimeMillis() < record.expiresAtEpochMs && record.accessToken.isNotBlank()) {
            return@withContext Result.success(record.accessToken)
        }

        if (record.refreshToken.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Access token expired and no refresh token is available for $channelId. Please reconnect.")
            )
        }

        val clientId = vault.resolveYouTubeOAuthClientId(userId)
        if (clientId.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("YouTube OAuth Client ID is required to refresh the token.")
            )
        }

        val formBuilder = FormBody.Builder()
            .add("client_id", clientId)
            .add("refresh_token", record.refreshToken)
            .add("grant_type", "refresh_token")

        val clientSecret = vault.resolveYouTubeOAuthClientSecret(userId)
        if (clientSecret.isNotBlank()) {
            formBuilder.add("client_secret", clientSecret)
        }

        val refreshRequest = Request.Builder()
            .url(TOKEN_ENDPOINT)
            .post(formBuilder.build())
            .build()

        try {
            val tokenJson = httpClient.newCall(refreshRequest).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Token refresh failed (${response.code}). Please reconnect this channel.")
                    )
                }
                JSONObject(body)
            }

            val newAccess = tokenJson.getString("access_token")
            val expiresIn = tokenJson.optLong("expires_in", 3600L)
            val newExpiry = System.currentTimeMillis() + (expiresIn - 60L).coerceAtLeast(60L) * 1000L

            vault.saveChannelToken(
                userId = userId,
                record = record.copy(
                    accessToken = newAccess,
                    expiresAtEpochMs = newExpiry,
                )
            )
            Result.success(newAccess)
        } catch (e: Exception) {
            Log.e(TAG, "Token refresh error for $channelId", e)
            Result.failure(e)
        }
    }

    suspend fun revokeAndDeleteChannelToken(userId: String, channelId: String) = withContext(Dispatchers.IO) {
        val record = vault.getChannelToken(userId, channelId)
        if (record != null) {
            val tokenToRevoke = record.refreshToken.ifBlank { record.accessToken }
            if (tokenToRevoke.isNotBlank()) {
                runCatching {
                    val body = FormBody.Builder().add("token", tokenToRevoke).build()
                    val req = Request.Builder().url(REVOKE_ENDPOINT).post(body).build()
                    httpClient.newCall(req).execute().close()
                }.onFailure {
                    Log.w(TAG, "Remote OAuth revocation failed (clearing local token anyway): ${it.message}")
                }
            }
        }
        vault.deleteChannelToken(userId, channelId)
    }

    private fun fetchGoogleUserEmail(accessToken: String): String {
        return try {
            val req = Request.Builder()
                .url("https://www.googleapis.com/oauth2/v2/userinfo")
                .header("Authorization", "Bearer $accessToken")
                .build()
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return ""
                val json = JSONObject(res.body?.string().orEmpty())
                json.optString("email", "")
            }
        } catch (_: Exception) {
            ""
        }
    }

    private fun generateRandomUrlSafe(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun sha256Base64Url(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    companion object {
        private const val TAG = "YouTubeOAuthManager"
        private const val AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth"
        private const val TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token"
        private const val REVOKE_ENDPOINT = "https://oauth2.googleapis.com/revoke"

        val REQUIRED_SCOPES = listOf(
            "https://www.googleapis.com/auth/youtube",
            "https://www.googleapis.com/auth/youtube.upload",
            "https://www.googleapis.com/auth/youtube.force-ssl",
            "https://www.googleapis.com/auth/yt-analytics.readonly",
            "https://www.googleapis.com/auth/userinfo.email",
        )
    }
}
