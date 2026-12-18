package com.example.core

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import org.json.JSONObject

/**
 * Allows runtime initialization of Firebase when the APK was built outside AI Studio
 * (for example via GitHub Actions) without an embedded app/google-services.json file.
 */
object FirebaseRuntimeConfig {

    private const val TAG = "FirebaseRuntimeConfig"
    private const val PREFS_NAME = "yt_manager_firebase_runtime"
    private const val KEY_API_KEY = "api_key"
    private const val KEY_APP_ID = "app_id"
    private const val KEY_PROJECT_ID = "project_id"
    private const val KEY_STORAGE_BUCKET = "storage_bucket"
    private const val KEY_GCM_SENDER_ID = "gcm_sender_id"
    private const val KEY_WEB_CLIENT_ID = "web_client_id"

    fun ensureInitialized(context: Context): Boolean {
        val appContext = context.applicationContext
        if (FirebaseApp.getApps(appContext).isNotEmpty()) {
            return true
        }
        val defaultApp = runCatching { FirebaseApp.initializeApp(appContext) }.getOrNull()
        if (defaultApp != null || FirebaseApp.getApps(appContext).isNotEmpty()) {
            return true
        }

        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val apiKey = prefs.getString(KEY_API_KEY, null).orEmpty()
        val appId = prefs.getString(KEY_APP_ID, null).orEmpty()
        val projectId = prefs.getString(KEY_PROJECT_ID, null).orEmpty()
        if (apiKey.isBlank() || appId.isBlank() || projectId.isBlank()) {
            return false
        }

        return runCatching {
            val builder = FirebaseOptions.Builder()
                .setApiKey(apiKey)
                .setApplicationId(appId)
                .setProjectId(projectId)
            prefs.getString(KEY_STORAGE_BUCKET, null)?.takeIf { it.isNotBlank() }?.let {
                builder.setStorageBucket(it)
            }
            prefs.getString(KEY_GCM_SENDER_ID, null)?.takeIf { it.isNotBlank() }?.let {
                builder.setGcmSenderId(it)
            }
            FirebaseApp.initializeApp(appContext, builder.build())
            FirebaseApp.getApps(appContext).isNotEmpty()
        }.onFailure {
            Log.e(TAG, "Failed to initialize Firebase from saved runtime config", it)
        }.getOrDefault(false)
    }

    fun applyGoogleServicesJson(context: Context, rawJson: String): Result<Unit> {
        return runCatching {
            val appContext = context.applicationContext
            val root = JSONObject(rawJson.trim())
            val projectInfo = root.getJSONObject("project_info")
            val projectId = projectInfo.getString("project_id").trim()
            val projectNumber = projectInfo.optString("project_number", "").trim()
            val storageBucket = projectInfo.optString("storage_bucket", "").trim()

            val clients = root.getJSONArray("client")
            if (clients.length() == 0) {
                throw IllegalArgumentException("No client entries found inside google-services.json.")
            }

            var chosenClient: JSONObject? = null
            for (i in 0 until clients.length()) {
                val candidate = clients.getJSONObject(i)
                val pkg = candidate.optJSONObject("client_info")
                    ?.optJSONObject("android_client_info")
                    ?.optString("package_name", "")
                if (pkg == appContext.packageName) {
                    chosenClient = candidate
                    break
                }
            }
            val client = chosenClient ?: clients.getJSONObject(0)

            val appId = client.getJSONObject("client_info").getString("mobilesdk_app_id").trim()
            val apiKey = client.getJSONArray("api_key").getJSONObject(0).getString("current_key").trim()

            var webClientId = ""
            val oauthClients = client.optJSONArray("oauth_client")
            if (oauthClients != null) {
                for (i in 0 until oauthClients.length()) {
                    val oauth = oauthClients.getJSONObject(i)
                    if (oauth.optInt("client_type") == 3) {
                        webClientId = oauth.optString("client_id", "").trim()
                        if (webClientId.isNotBlank()) break
                    }
                }
            }

            require(projectId.isNotBlank() && appId.isNotBlank() && apiKey.isNotBlank()) {
                "google-services.json is missing required project_id, mobilesdk_app_id, or api_key."
            }

            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_API_KEY, apiKey)
                .putString(KEY_APP_ID, appId)
                .putString(KEY_PROJECT_ID, projectId)
                .putString(KEY_STORAGE_BUCKET, storageBucket)
                .putString(KEY_GCM_SENDER_ID, projectNumber)
                .putString(KEY_WEB_CLIENT_ID, webClientId)
                .apply()

            if (!ensureInitialized(appContext)) {
                throw IllegalStateException("Could not initialize FirebaseApp with the provided configuration.")
            }
        }
    }

    fun getRuntimeWebClientId(context: Context): String? {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_WEB_CLIENT_ID, null)
            ?.takeIf { it.isNotBlank() }
    }
}
