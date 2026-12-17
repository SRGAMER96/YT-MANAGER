package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.ActivityLog
import com.example.data.model.AppNotification
import com.example.data.model.McpToolDefinition
import com.example.data.model.UserProfile
import com.example.ui.components.GlassCard
import com.example.ui.components.ShimmerLoadingList
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.StudioErrorBanner
import com.example.ui.components.StudioSectionHeader
import com.example.ui.components.statusColor
import com.example.ui.shell.AsyncSectionState
import com.example.ui.shell.StudioDashboardUiState
import com.example.ui.shell.StudioViewModel
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCrimson
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioViolet
import com.example.ui.theme.StudioVoidNavy
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun McpToolCenterScreen(
    uiState: StudioDashboardUiState,
    reducedMotion: Boolean,
    viewModel: StudioViewModel,
) {
    var serverUrl by remember(uiState.mcpServerUrl) { mutableStateOf(uiState.mcpServerUrl) }
    var headerName by remember(uiState.mcpAuthHeaderName) { mutableStateOf(uiState.mcpAuthHeaderName.ifBlank { "Authorization" }) }
    var headerValue by remember(uiState.mcpAuthHeaderValue) { mutableStateOf(uiState.mcpAuthHeaderValue) }
    var selectedTool by remember { mutableStateOf<McpToolDefinition?>(null) }
    var argumentsJson by remember { mutableStateOf("{}") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            StudioSectionHeader(
                title = "MCP Tool Center",
                subtitle = "Live HTTP JSON-RPC 2.0 Model Context Protocol client (no simulated tools)",
            )
            Spacer(modifier = Modifier.height(10.dp))
            GlassCard(borderColor = StudioCyan.copy(alpha = 0.4f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Server Configuration", style = MaterialTheme.typography.titleMedium)
                    StatusPill(
                        label = uiState.mcpConnectedServerName ?: "DISCONNECTED",
                        color = if (uiState.mcpConnectedServerName != null) StudioEmerald else StudioAmber,
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = { Text("MCP Server Endpoint URL") },
                    placeholder = { Text("https://your-mcp-server.workers.dev/mcp") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("mcp_server_url_input"),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = headerName,
                        onValueChange = { headerName = it },
                        label = { Text("Auth Header") },
                        singleLine = true,
                        modifier = Modifier.weight(0.9f),
                    )
                    OutlinedTextField(
                        value = headerValue,
                        onValueChange = { headerValue = it },
                        label = { Text("Bearer Token / Secret") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.weight(1.3f),
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { viewModel.connectMcpServer(serverUrl.trim(), headerName.trim(), headerValue.trim()) },
                    enabled = serverUrl.isNotBlank() && uiState.mcpToolsState !is AsyncSectionState.Loading,
                    colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioVoidNavy),
                    modifier = Modifier.fillMaxWidth().testTag("mcp_connect_button"),
                ) {
                    Icon(Icons.Rounded.Hub, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Connect, Test & Discover Tools", fontWeight = FontWeight.Bold)
                }
            }
        }

        when (val state = uiState.mcpToolsState) {
            AsyncSectionState.Idle -> {
                item {
                    StudioEmptyState(
                        icon = Icons.Rounded.Hub,
                        title = "Configure Your MCP Endpoint",
                        description = "Enter your live MCP server URL and optional authentication header above to run initialize + tools/list.",
                    )
                }
            }
            AsyncSectionState.Loading -> {
                item { ShimmerLoadingList(count = 2, reducedMotion = reducedMotion) }
            }
            is AsyncSectionState.Error -> {
                item { StudioErrorBanner(state.message) }
            }
            is AsyncSectionState.Success -> {
                item {
                    StudioSectionHeader(title = "Discovered Tools (${state.data.size})")
                }
                items(state.data, key = { it.name }) { tool ->
                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tool.name, style = MaterialTheme.typography.titleMedium, color = StudioCyan)
                                Text(tool.description, style = MaterialTheme.typography.bodyMedium)
                            }
                            OutlinedButton(onClick = {
                                selectedTool = tool
                                val template = tool.properties.joinToString(",\n  ") { "\"${it.name}\": \"\"" }
                                argumentsJson = if (template.isBlank()) "{}" else "{\n  $template\n}"
                            }) {
                                Text("Select")
                            }
                        }
                        if (tool.properties.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                "Schema Params: " + tool.properties.joinToString { p ->
                                    "${p.name}:${p.type}${if (p.required) "*" else ""}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        selectedTool?.let { tool ->
            item {
                GlassCard(borderColor = StudioViolet.copy(alpha = 0.55f)) {
                    Text("Execute Tool: ${tool.name}", style = MaterialTheme.typography.titleMedium, color = StudioViolet)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = argumentsJson,
                        onValueChange = { argumentsJson = it },
                        label = { Text("JSON Arguments") },
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { viewModel.executeMcpTool(tool.name, argumentsJson) },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioVoidNavy),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Run tools/call", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (uiState.mcpHistory.isNotEmpty()) {
            item {
                StudioSectionHeader(title = "Execution History")
            }
            items(uiState.mcpHistory, key = { it.id }) { rec ->
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("${rec.toolName} · ${rec.timestampLabel}", style = MaterialTheme.typography.titleMedium)
                        StatusPill(if (rec.success) "SUCCESS" else "ERROR", if (rec.success) StudioEmerald else StudioCrimson)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(rec.outputText, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
fun NotificationsScreen(
    notifications: List<AppNotification>,
    viewModel: StudioViewModel,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            StudioSectionHeader(
                title = "Notification Center",
                subtitle = "${notifications.count { !it.read }} unread alert(s)",
            )
        }
        if (notifications.isEmpty()) {
            item {
                StudioEmptyState(
                    icon = Icons.Rounded.Notifications,
                    title = "All Caught Up",
                    description = "OAuth connection updates, resumable upload results, and system alerts appear here.",
                )
            }
        } else {
            items(notifications, key = { it.id }) { notif ->
                GlassCard(
                    borderColor = if (!notif.read) StudioCyan.copy(alpha = 0.5f) else statusColor(notif.severity).copy(alpha = 0.25f)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatusPill(notif.severity, statusColor(notif.severity))
                                if (!notif.read) StatusPill("NEW", StudioCyan)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(notif.title, style = MaterialTheme.typography.titleMedium)
                            Text(notif.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (!notif.read) {
                            IconButton(onClick = { viewModel.markNotificationRead(notif.id) }) {
                                Icon(Icons.Rounded.MarkEmailRead, contentDescription = "Mark read", tint = StudioCyan)
                            }
                        }
                        IconButton(onClick = { viewModel.deleteNotification(notif.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete alert", tint = StudioCrimson)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ActivityHistoryScreen(
    logs: List<ActivityLog>,
) {
    val dateFormat = remember { SimpleDateFormat("MMM d · HH:mm", Locale.US) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            StudioSectionHeader(
                title = "Activity & Audit History",
                subtitle = "Immutable log of OAuth, channel switch, upload, AI, and MCP actions",
            )
        }
        if (logs.isEmpty()) {
            item {
                StudioEmptyState(
                    icon = Icons.Rounded.History,
                    title = "No Recorded Events Yet",
                    description = "Sensitive operations and channel switches are automatically audited here.",
                )
            }
        } else {
            items(logs, key = { it.id }) { log ->
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(log.action, style = MaterialTheme.typography.titleMedium, color = StudioCyan)
                            Text(log.summary, style = MaterialTheme.typography.bodyMedium)
                            val ts = log.createdAt?.toDate()?.let { dateFormat.format(it) } ?: "Just now"
                            Text(
                                "$ts${log.channelId?.let { " · Channel: $it" }.orEmpty()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        StatusPill(log.outcome, statusColor(log.outcome))
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    userProfile: UserProfile?,
    uiState: StudioDashboardUiState,
    viewModel: StudioViewModel,
    onSignOut: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            StudioSectionHeader(
                title = "Studio Settings",
                subtitle = "Google account session, theme preferences & security posture",
            )
        }

        item {
            GlassCard {
                Text("Google Account Session", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                Text(userProfile?.displayName ?: "Signed-In Creator", style = MaterialTheme.typography.titleLarge)
                if (!userProfile?.email.isNullOrBlank()) {
                    Text(userProfile?.email.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = StudioCyan)
                }
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onSignOut,
                    colors = ButtonDefaults.buttonColors(containerColor = StudioCrimson),
                    modifier = Modifier.fillMaxWidth().testTag("settings_sign_out_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Sign Out of Google", fontWeight = FontWeight.Bold)
                }
            }
        }

        item {
            GlassCard {
                Text("Appearance & Accessibility", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(10.dp))
                SettingToggleRow(
                    title = "Dark Midnight Theme",
                    subtitle = "Deep navy glassmorphic studio palette",
                    checked = userProfile?.darkTheme ?: true,
                    onCheckedChange = { viewModel.updateThemePreferences(darkTheme = it) },
                )
                SettingToggleRow(
                    title = "Reduced Motion",
                    subtitle = "Disables continuous shimmer animations",
                    checked = userProfile?.reducedMotion ?: false,
                    onCheckedChange = { viewModel.updateThemePreferences(reducedMotion = it) },
                )
                SettingToggleRow(
                    title = "Compact Metrics",
                    subtitle = "Higher-density analytics summaries",
                    checked = userProfile?.compactMetrics ?: false,
                    onCheckedChange = { viewModel.updateThemePreferences(compactMetrics = it) },
                )
            }
        }

        item {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Security, contentDescription = null, tint = StudioEmerald)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Credential & Vault Diagnostics", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("• Firebase AI Logic (Gemini): Active via App Check", style = MaterialTheme.typography.bodyMedium, color = StudioEmerald)
                Text("• YouTube Data API v3 Key: ${uiState.credentialReadiness.youtubeApiKeySource}", style = MaterialTheme.typography.bodyMedium)
                Text("• YouTube OAuth Client ID: ${uiState.credentialReadiness.youtubeOAuthClientIdSource}", style = MaterialTheme.typography.bodyMedium)
                Text("• Token Isolation: Android Keystore AES-256-GCM per (uid, channelId)", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun HelpSupportScreen() {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            StudioSectionHeader(
                title = "Help & Credential Checklist",
                subtitle = "Google OAuth publishing, verification & YouTube API guidance",
            )
        }

        item {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = StudioCyan)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Credential Setup Checklist", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("1. Google Sign-In & Gemini AI: Provisioned automatically via Firebase Auth + App Check (no GEMINI_API_KEY needed).", style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Text("2. YouTube Data API v3 & Analytics API: Enable both APIs in your Google Cloud Console project.", style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Text("3. YouTube OAuth 2.0 Client ID: Create an Android or Web OAuth Client ID and authorize redirect URI 'com.aistudio.youtubemanager.kvtxmp:/oauth2redirect'. Configure YOUTUBE_API_KEY and YOUTUBE_OAUTH_CLIENT_ID in AI Studio Secrets or in Channel Manager > Credentials.", style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Text("4. MCP Server (Optional): Enter your HTTPS MCP JSON-RPC endpoint and Bearer token inside MCP Tool Center.", style = MaterialTheme.typography.bodyMedium)
            }
        }

        item {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Rounded.HelpOutline, contentDescription = null, tint = StudioViolet)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Connecting Any Google Account (OAuth Verification)", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "While your Google Cloud OAuth consent screen is in 'Testing' mode, Google restricts authorization to up to 100 manually listed test-user Gmail addresses. To allow any eligible Google account to authorize without adding test users:\n\n" +
                        "• Open Google Cloud Console > APIs & Services > OAuth consent screen.\n" +
                        "• Fill out app branding, privacy policy URL, and authorized domains.\n" +
                        "• Click 'Publish App' to move status from Testing to In Production.\n" +
                        "• Submit Google's OAuth App Verification for sensitive/restricted scopes (youtube, youtube.upload, youtube.force-ssl, yt-analytics.readonly) with a short screencast showing how YOUTUBE MANAGER uses each scope.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
