package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import java.security.MessageDigest
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.core.FirebaseRuntimeConfig
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun resolveDefaultWebClientId(context: Context): String? {
    return try {
        val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        val resValue = if (resId != 0) context.getString(resId).takeIf { it.isNotBlank() } else null
        resValue ?: FirebaseRuntimeConfig.getRuntimeWebClientId(context)
    } catch (_: Exception) {
        FirebaseRuntimeConfig.getRuntimeWebClientId(context)
    }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope,
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val result = withTimeoutOrNull(3500L) {
                credentialManager.getCredential(activity, request)
            }
            val cred = result?.credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

private const val EXPECTED_FIREBASE_SHA1 = "2D:C7:3E:AE:0B:A9:42:83:62:9C:37:28:99:32:92:4C:9F:85:D1:21"

@Suppress("DEPRECATION")
fun getAppSigningSha1(context: Context): String? {
    return try {
        val pm = context.packageManager
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = info.signingInfo ?: return null
            if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners else signingInfo.signingCertificateHistory
        } else {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            info.signatures
        }
        val certBytes = signatures?.firstOrNull()?.toByteArray() ?: return null
        val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
        digest.joinToString(":") { byte -> "%02X".format(byte) }
    } catch (e: Exception) {
        Log.w("Auth", "Could not inspect APK signing SHA-1: ${e.message}")
        null
    }
}

private fun isGmsAuthFailureMessage(detail: String?): Boolean {
    if (detail.isNullOrBlank()) return false
    val lower = detail.lowercase()
    return lower.contains("[16]") ||
        lower.contains("reauth") ||
        lower.contains("developer") ||
        lower.contains("10:") ||
        lower.contains("16:") ||
        lower.contains("failed") ||
        lower.contains("error")
}

private fun buildAuthDiagnosticMessage(context: Context, rawDetail: String): Pair<String, String?> {
    val actualSha1 = getAppSigningSha1(context)
    val sha1Mismatch = actualSha1 != null && !actualSha1.equals(EXPECTED_FIREBASE_SHA1, ignoreCase = true)
    val msg = when {
        sha1Mismatch ->
            "Google Sign-In failed ($rawDetail).\n\n" +
                "This APK's signing SHA-1 ($actualSha1) does not match Firebase ($EXPECTED_FIREBASE_SHA1). " +
                "Add this SHA-1 in Firebase Console > Project Settings > Your Android App (com.aistudio.youtubemanager.kvtxmp), " +
                "or install the APK built in AI Studio."
        actualSha1 != null ->
            "Google Sign-In failed ($rawDetail).\n\n" +
                "APK SHA-1 matches Firebase ($actualSha1). " +
                "Your device's Google account session may need re-authentication: check Google Play Services updates, " +
                "ensure device time is automatic, or remove and re-add your Google account in Android Settings."
        else -> "Google Sign-In failed: $rawDetail"
    }
    return msg to actualSha1
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String, String?) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {},
    onStatusUpdate: (String) -> Unit = {},
) {
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to launch Google Sign-In without an Activity context", null)
        return
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
        onAuthError("Google Sign-In configuration missing: add app/google-services.json or configure Firebase", null)
        return
    }

    scope.launch {
        try {
            onStatusUpdate("Opening Google Account Picker...")
            val cred = try {
                val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
                val primaryRequest = GetCredentialRequest.Builder()
                    .addCredentialOption(signInOption)
                    .build()
                credentialManager.getCredential(activity, primaryRequest).credential
            } catch (primaryErr: GetCredentialException) {
                val primaryDetail = primaryErr.errorMessage?.toString() ?: primaryErr.message
                if (primaryErr is GetCredentialCancellationException && !isGmsAuthFailureMessage(primaryDetail)) {
                    throw primaryErr
                }
                Log.w("Auth", "Primary GetSignInWithGoogleOption failed (${primaryErr.type}: $primaryDetail), trying GetGoogleIdOption fallback", primaryErr)
                runCatching { credentialManager.clearCredentialState(ClearCredentialStateRequest()) }
                val fallbackOption = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(clientId)
                    .setAutoSelectEnabled(false)
                    .build()
                val fallbackRequest = GetCredentialRequest.Builder()
                    .addCredentialOption(fallbackOption)
                    .build()
                credentialManager.getCredential(activity, fallbackRequest).credential
            }

            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                onStatusUpdate("Verifying Google account with Firebase...")
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type returned by Google Sign-In.", null)
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            val detail = e.errorMessage?.toString()?.takeIf { it.isNotBlank() } ?: e.message?.takeIf { it.isNotBlank() }
            if (isGmsAuthFailureMessage(detail)) {
                val (msg, sha1) = buildAuthDiagnosticMessage(context, detail!!)
                onAuthError(msg, sha1)
            } else if (detail != null && !detail.contains("cancelled by the user", ignoreCase = true)) {
                val (msg, sha1) = buildAuthDiagnosticMessage(context, detail)
                onAuthError(msg, sha1)
            } else {
                onAuthCancelled()
            }
        } catch (e: NoCredentialException) {
            Log.e("Auth", "No Google credentials found", e)
            val (msg, sha1) = buildAuthDiagnosticMessage(context, e.localizedMessage ?: "NoCredentialException")
            onAuthError(msg, sha1)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            val (msg, sha1) = buildAuthDiagnosticMessage(context, e.localizedMessage ?: "Sign in failed")
            onAuthError(msg, sha1)
        }
    }
}

fun signOutFromGoogle(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {},
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}
