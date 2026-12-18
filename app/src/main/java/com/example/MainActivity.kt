package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.FirebaseRuntimeConfig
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
import com.example.ui.theme.StudioBorderNavy
import com.example.ui.theme.StudioCardNavy
import com.example.ui.theme.StudioCrimson
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioVoidNavy
import com.example.ui.theme.YouTubeManagerTheme
import com.google.firebase.Firebase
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
                launchIntent = intent,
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
        if (data.scheme == "com.aistudio.youtubemanager.kvtxmp" &&
            (data.path == "/oauth2redirect" || data.host == "oauth2redirect")
        ) {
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
    launchIntent: Intent?,
    pendingOAuthUriFlow: MutableStateFlow<Uri?>,
    onOAuthUriConsumed: () -> Unit,
) {
    val context = LocalContext.current
    var firebaseReady by remember(context) {
        mutableStateOf(FirebaseRuntimeConfig.ensureInitialized(context))
    }

    if (!firebaseReady) {
        YouTubeManagerTheme(darkTheme = true) {
            FirebaseConfigSetupScreen(
                onConfigured = {
                    configureAppCheck(context, launchIntent)
                    firebaseReady = FirebaseRuntimeConfig.ensureInitialized(context)
                }
            )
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
                onAuthSuccess = { /* authStateFlow automatically transitions to DashboardShell */ }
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

@Composable
private fun FirebaseConfigSetupScreen(
    onConfigured: () -> Unit,
) {
    val context = LocalContext.current
    var pastedJson by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val jsonFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Could not read selected file.")
                FirebaseRuntimeConfig.applyGoogleServicesJson(context, text).getOrThrow()
            }.onSuccess {
                errorText = null
                onConfigured()
            }.onFailure { err ->
                errorText = err.message ?: "Invalid google-services.json file."
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = StudioCardNavy,
                border = BorderStroke(1.dp, StudioBorderNavy),
                modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Icon(Icons.Rounded.Security, contentDescription = null, tint = StudioCyan)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        "Connect Firebase Configuration",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "This APK was built without app/google-services.json (GitHub export excludes Firebase config files by default). Import your google-services.json below to activate Google Sign-In, Firestore & Gemini AI — or install the APK directly from AI Studio.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    OutlinedButton(
                        onClick = { jsonFilePicker.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.FileOpen, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Import google-services.json File")
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = pastedJson,
                        onValueChange = { pastedJson = it },
                        label = { Text("Or paste google-services.json content") },
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (!errorText.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = errorText.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = StudioCrimson,
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = {
                            FirebaseRuntimeConfig.applyGoogleServicesJson(context, pastedJson)
                                .onSuccess {
                                    errorText = null
                                    onConfigured()
                                }
                                .onFailure { err ->
                                    errorText = err.message ?: "Invalid google-services.json JSON."
                                }
                        },
                        enabled = pastedJson.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioVoidNavy),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Activate Firebase & Continue", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

