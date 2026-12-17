package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.KeystoreVault
import com.example.core.configureAppCheck
import com.example.data.remote.GeminiAiRepository
import com.example.data.remote.McpClient
import com.example.data.remote.YouTubeApiService
import com.example.data.remote.YouTubeOAuthManager
import com.example.data.repository.FirestoreStudioRepository
import com.example.ui.auth.AuthScreen
import com.example.ui.shell.DashboardShell
import com.example.ui.shell.StudioViewModel
import com.example.ui.theme.YouTubeManagerTheme
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow

class MainActivity : ComponentActivity() {

    private val pendingOAuthUri = MutableStateFlow<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Mandatory App Check setup with launch intent before Compose UI or ViewModels
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        captureOAuthUri(intent)

        setContent {
            AppNavigation(
                pendingOAuthUriFlow = pendingOAuthUri,
                onOAuthUriConsumed = { pendingOAuthUri.value = null },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureOAuthUri(intent)
    }

    private fun captureOAuthUri(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "com.aistudio.youtubemanager.kvtxmp" && data.path == "/oauth2redirect") {
            pendingOAuthUri.value = data
        }
    }
}

private fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
private fun AppNavigation(
    pendingOAuthUriFlow: MutableStateFlow<Uri?>,
    onOAuthUriConsumed: () -> Unit,
) {
    val context = LocalContext.current
    val firebaseReady = remember(context) {
        runCatching {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            }
            FirebaseApp.getApps(context).isNotEmpty()
        }.getOrDefault(false)
    }

    if (!firebaseReady) {
        YouTubeManagerTheme(darkTheme = true) {
            Surface(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Firebase Configuration Required", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Ensure app/google-services.json and firebase_applet_config.xml are included in the build.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
        return
    }

    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    var refreshTrigger by remember { mutableStateOf(0) }

    val user = currentUser
    if (user == null) {
        YouTubeManagerTheme(darkTheme = true) {
            AuthScreen(
                onAuthSuccess = { refreshTrigger++ }
            )
        }
    } else {
        val uid = user.uid
        key(uid, refreshTrigger) {
            val studioViewModel: StudioViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        val vault = KeystoreVault(app)
                        val api = YouTubeApiService()
                        val oAuth = YouTubeOAuthManager(vault, api)
                        val firestoreRepo = FirestoreStudioRepository(app)
                        val gemini = GeminiAiRepository()
                        val mcp = McpClient()
                        StudioViewModel(
                            currentUserId = uid,
                            userDisplayName = user.displayName ?: user.email ?: "Creator",
                            userEmail = user.email,
                            userPhotoUrl = user.photoUrl?.toString(),
                            firestoreRepo = firestoreRepo,
                            vault = vault,
                            oAuthManager = oAuth,
                            youTubeApi = api,
                            geminiAi = gemini,
                            mcpClient = mcp,
                        )
                    }
                }
            )

            val profile by studioViewModel.userProfile.collectAsStateWithLifecycle()
            val pendingUri by pendingOAuthUriFlow.collectAsStateWithLifecycle()

            LaunchedEffect(pendingUri) {
                val uri = pendingUri ?: return@LaunchedEffect
                studioViewModel.handleOAuthCallbackUri(uri)
                onOAuthUriConsumed()
            }

            YouTubeManagerTheme(darkTheme = profile?.darkTheme ?: true) {
                DashboardShell(
                    viewModel = studioViewModel,
                    onSignedOut = { refreshTrigger++ },
                )
            }
        }
    }
}
