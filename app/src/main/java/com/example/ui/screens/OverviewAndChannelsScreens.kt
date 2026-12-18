package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.ChannelConnectionStatus
import com.example.data.model.ConnectedChannel
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.GlassCard
import com.example.ui.components.LineSeriesChart
import com.example.ui.components.MetricKpiCard
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioSectionHeader
import com.example.ui.components.formatCompactNumber
import com.example.ui.components.statusColor
import com.example.ui.shell.AppRoute
import com.example.ui.shell.AsyncSectionState
import com.example.ui.shell.StudioDashboardUiState
import com.example.ui.shell.StudioViewModel
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioBorderNavy
import com.example.ui.theme.StudioCardNavy
import com.example.ui.theme.StudioCrimson
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioElectricBlue
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioViolet
import com.example.ui.theme.StudioVoidNavy

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OverviewScreen(
    uiState: StudioDashboardUiState,
    channels: List<ConnectedChannel>,
    activeChannel: ConnectedChannel?,
    onNavigate: (AppRoute) -> Unit,
    viewModel: StudioViewModel,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            GlassCard(
                contentPadding = PaddingValues(0.dp),
                borderColor = StudioCyan.copy(alpha = 0.4f),
            ) {
                Box(modifier = Modifier.fillMaxWidth().height(176.dp)) {
                    Image(
                        painter = painterResource(id = R.drawable.img_studio_hero),
                        contentDescription = "Studio overview backdrop",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(StudioVoidNavy.copy(alpha = 0.35f), StudioCardNavy.copy(alpha = 0.96f))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(18.dp),
                    ) {
                        StatusPill(
                            label = if (activeChannel != null) "ACTIVE CHANNEL · ${activeChannel.connectionStatus}" else "NO CHANNEL CONNECTED",
                            color = if (activeChannel?.statusEnum == ChannelConnectionStatus.CONNECTED) StudioEmerald else StudioAmber,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = activeChannel?.title ?: "Welcome to YOUTUBE MANAGER",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = activeChannel?.let {
                                "${it.customUrl ?: it.channelId} · ${channels.size} linked channel(s)"
                            } ?: "Connect your first YouTube channel via Google OAuth to unlock live metrics, uploads, and AI tools.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        if (activeChannel != null) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MetricKpiCard(
                        title = "Subscribers",
                        value = if (activeChannel.hiddenSubscriberCount) "Hidden" else formatCompactNumber(activeChannel.subscriberCount),
                        caption = "Channel Total",
                        icon = Icons.Rounded.People,
                        accent = StudioCyan,
                        modifier = Modifier.weight(1f),
                    )
                    MetricKpiCard(
                        title = "Total Views",
                        value = formatCompactNumber(activeChannel.viewCount),
                        caption = "Lifetime Views",
                        icon = Icons.Rounded.Visibility,
                        accent = StudioElectricBlue,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MetricKpiCard(
                        title = "Videos",
                        value = formatCompactNumber(activeChannel.videoCount),
                        caption = "Published Items",
                        icon = Icons.Rounded.VideoLibrary,
                        accent = StudioViolet,
                        modifier = Modifier.weight(1f),
                    )
                    MetricKpiCard(
                        title = "Connected",
                        value = channels.size.toString(),
                        caption = "Isolated OAuth",
                        icon = Icons.Rounded.AccountTree,
                        accent = StudioEmerald,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else {
            item {
                GlassCard {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_empty_channels),
                            contentDescription = "Connect YouTube channels illustration",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(14.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text("Connect Your First YouTube Channel", style = MaterialTheme.typography.titleLarge)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Each Google account and channel is authorized independently with AES-256 encrypted token isolation.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = { onNavigate(AppRoute.CHANNEL_MANAGER) },
                            colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioVoidNavy),
                            modifier = Modifier.testTag("overview_connect_channel_button"),
                        ) {
                            Icon(Icons.Rounded.AddLink, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Open Channel Manager", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        item {
            StudioSectionHeader(
                title = "Quick Studio Actions",
                subtitle = "Jump directly into creator workflows",
            )
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickActionChip("Upload Video", Icons.Rounded.CloudUpload, StudioCyan) { onNavigate(AppRoute.UPLOAD_CENTER) }
                QuickActionChip("AI SEO Studio", Icons.Rounded.AutoAwesome, StudioViolet) { onNavigate(AppRoute.AI_SEO_STUDIO) }
                QuickActionChip("Analytics", Icons.Rounded.Analytics, StudioElectricBlue) { onNavigate(AppRoute.ANALYTICS_STUDIO) }
                QuickActionChip("Switch Channel", Icons.Rounded.AccountTree, StudioEmerald) { onNavigate(AppRoute.CHANNEL_MANAGER) }
            }
        }

        item {
            StudioSectionHeader(
                title = "Recent Performance",
                subtitle = "Live YouTube Analytics snapshot",
                actionLabel = "Open Analytics",
                onAction = { onNavigate(AppRoute.ANALYTICS_STUDIO) },
            )
            Spacer(modifier = Modifier.height(10.dp))
            when (val reportState = uiState.analyticsState) {
                is AsyncSectionState.Success -> {
                    val report = reportState.data
                    GlassCard {
                        Text(
                            "${report.startDate} to ${report.endDate} · ${formatCompactNumber(report.totalViews)} views",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        if (report.series.isNotEmpty()) {
                            LineSeriesChart(
                                values = report.series.map { it.views.toFloat() },
                                labels = report.series.map { it.label },
                            )
                        } else {
                            Text(
                                "No daily view data returned for this window yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                is AsyncSectionState.Loading -> {
                    GlassCard { Text("Loading live analytics...", style = MaterialTheme.typography.bodyMedium) }
                }
                is AsyncSectionState.Error -> {
                    GlassCard {
                        Text(reportState.message, style = MaterialTheme.typography.bodyMedium, color = StudioAmber)
                    }
                }
                AsyncSectionState.Idle -> {
                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                if (activeChannel == null) "Connect a channel to load analytics." else "Fetch real YouTube Analytics for ${activeChannel.title}.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            if (activeChannel != null) {
                                Spacer(modifier = Modifier.width(8.dp))
                                OutlinedButton(onClick = { viewModel.loadAnalytics() }) {
                                    Text("Sync")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
fun ChannelManagerScreen(
    uiState: StudioDashboardUiState,
    channels: List<ConnectedChannel>,
    activeChannel: ConnectedChannel?,
    viewModel: StudioViewModel,
) {
    val context = LocalContext.current
    val redirectUri = stringResource(R.string.oauth_redirect_uri)

    var showCredentialsDialog by remember { mutableStateOf(false) }
    var showManualCodeDialog by remember { mutableStateOf(false) }
    var channelPendingRemoval by remember { mutableStateOf<ConnectedChannel?>(null) }
    var channelPendingDisconnect by remember { mutableStateOf<ConnectedChannel?>(null) }

    fun launchOAuth(expectedChannelId: String? = null) {
        viewModel.prepareOAuthLaunchUri(redirectUri, expectedChannelId)
            .onSuccess { uri ->
                val intent = Intent(Intent.ACTION_VIEW, uri)
                runCatching { context.startActivity(intent) }
                    .onFailure {
                        viewModel.showMessage("No browser found to launch OAuth URL.")
                    }
            }
            .onFailure { err ->
                viewModel.showMessage(err.message ?: "Configure YouTube OAuth Client ID first.")
                showCredentialsDialog = true
            }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            StudioSectionHeader(
                title = "Multi-Channel OAuth Manager",
                subtitle = "Connect multiple Google accounts & YouTube channels with isolated encrypted tokens",
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = { launchOAuth(null) },
                    enabled = !uiState.isOAuthBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioVoidNavy),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("add_youtube_channel_button"),
                ) {
                    Icon(Icons.Rounded.AddLink, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (channels.isEmpty()) "Add YouTube Channel" else "Connect Another Account",
                        fontWeight = FontWeight.Bold,
                    )
                }
                OutlinedButton(
                    onClick = { showCredentialsDialog = true },
                    modifier = Modifier.testTag("configure_oauth_credentials_button"),
                ) {
                    Icon(Icons.Rounded.Key, contentDescription = "Configure Credentials", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Credentials")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(onClick = { showManualCodeDialog = true }) {
                    Text("Paste OAuth Redirect URL Manually", color = StudioCyan)
                }
            }
            if (uiState.isOAuthBusy) {
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = StudioCyan)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Completing YouTube OAuth token exchange...",
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioCyan,
                )
            }
        }

        item {
            GlassCard(borderColor = StudioElectricBlue.copy(alpha = 0.4f)) {
                Text("Credential Readiness & OAuth Publishing Checklist", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "• YouTube Data API Key: ${uiState.credentialReadiness.youtubeApiKeySource}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (uiState.credentialReadiness.youtubeApiKeyConfigured) StudioEmerald else StudioAmber,
                )
                Text(
                    "• YouTube OAuth Client ID: ${uiState.credentialReadiness.youtubeOAuthClientIdSource}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (uiState.credentialReadiness.youtubeOAuthClientIdConfigured) StudioEmerald else StudioAmber,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "To connect ANY eligible Google account without manually adding test-user Gmail addresses: in Google Cloud Console > OAuth consent screen, publish the app status to 'In Production' and complete Google's sensitive/restricted YouTube scope verification. While in 'Testing', Google limits OAuth sign-ins to up to 100 listed test users.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (channels.isEmpty()) {
            item {
                GlassCard {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.PlayCircle, contentDescription = null, tint = StudioCyan, modifier = Modifier.size(44.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("No YouTube Channels Linked Yet", style = MaterialTheme.typography.titleLarge)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Tap 'Add YouTube Channel' to authorize your channel via Google OAuth 2.0 PKCE. You can repeat this with different Google accounts to manage multiple channels.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(channels, key = { it.channelId }) { ch ->
                val isActive = ch.channelId == activeChannel?.channelId
                GlassCard(
                    borderColor = if (isActive) StudioCyan else StudioBorderNavy,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!ch.thumbnailUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = ch.thumbnailUrl,
                                contentDescription = "${ch.title} avatar",
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape),
                                contentScale = ContentScale.Crop,
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(StudioElectricBlue.copy(alpha = 0.25f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(ch.title.take(1).uppercase(), style = MaterialTheme.typography.titleLarge)
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(ch.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f, fill = false))
                                if (ch.defaultChannel) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(Icons.Rounded.Star, contentDescription = "Default channel", tint = StudioAmber, modifier = Modifier.size(18.dp))
                                }
                            }
                            Text(
                                "${ch.customUrl ?: ""} · ID: ${ch.channelId}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (!ch.googleAccountEmail.isNullOrBlank()) {
                                Text(
                                    "Google Account: ${ch.googleAccountEmail}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = StudioCyan,
                                )
                            }
                        }
                        StatusPill(
                            label = ch.connectionStatus,
                            color = statusColor(ch.connectionStatus),
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "Subs: ${if (ch.hiddenSubscriberCount) "Hidden" else formatCompactNumber(ch.subscriberCount)}",
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text("Views: ${formatCompactNumber(ch.viewCount)}", style = MaterialTheme.typography.labelLarge)
                        Text("Videos: ${formatCompactNumber(ch.videoCount)}", style = MaterialTheme.typography.labelLarge)
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = StudioBorderNavy.copy(alpha = 0.6f))
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = { viewModel.switchActiveChannel(ch.channelId) },
                            enabled = !isActive,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isActive) StudioEmerald else StudioElectricBlue,
                                contentColor = Color.White,
                            ),
                            modifier = Modifier.weight(1f),
                        ) {
                            if (isActive) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Active")
                            } else {
                                Text("Switch")
                            }
                        }

                        if (!ch.defaultChannel) {
                            OutlinedButton(onClick = { viewModel.setDefaultChannel(ch.channelId) }) {
                                Text("Default")
                            }
                        }

                        IconButton(onClick = { viewModel.refreshChannelData(ch.channelId) }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh ${ch.title}")
                        }
                        IconButton(onClick = { launchOAuth(ch.channelId) }) {
                            Icon(Icons.Rounded.AddLink, contentDescription = "Reconnect ${ch.title}", tint = StudioCyan)
                        }
                        IconButton(onClick = { channelPendingDisconnect = ch }) {
                            Icon(Icons.Rounded.LinkOff, contentDescription = "Disconnect ${ch.title}", tint = StudioAmber)
                        }
                        IconButton(onClick = { channelPendingRemoval = ch }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove ${ch.title}", tint = StudioCrimson)
                        }
                    }
                }
            }
        }
    }

    if (showCredentialsDialog) {
        CredentialsConfigDialog(
            onSave = { apiKey, clientId, clientSecret ->
                viewModel.saveYouTubeCredentials(apiKey, clientId, clientSecret)
                showCredentialsDialog = false
            },
            onDismiss = { showCredentialsDialog = false },
        )
    }

    if (showManualCodeDialog) {
        ManualOAuthRedirectDialog(
            onSubmit = { rawUrl ->
                runCatching { Uri.parse(rawUrl.trim()) }
                    .onSuccess { viewModel.handleOAuthCallbackUri(it) }
                    .onFailure { viewModel.showMessage("Invalid redirect URL format.") }
                showManualCodeDialog = false
            },
            onDismiss = { showManualCodeDialog = false },
        )
    }

    channelPendingDisconnect?.let { target ->
        ConfirmActionDialog(
            title = "Disconnect Channel?",
            message = "This revokes and deletes the encrypted OAuth token for '${target.title}' only. Other connected channels stay untouched.",
            confirmLabel = "Disconnect",
            destructive = false,
            onConfirm = {
                viewModel.disconnectChannel(target.channelId)
                channelPendingDisconnect = null
            },
            onDismiss = { channelPendingDisconnect = null },
        )
    }

    channelPendingRemoval?.let { target ->
        ConfirmActionDialog(
            title = "Remove Channel?",
            message = "Remove '${target.title}' (${target.channelId}) and revoke its OAuth token? Your other connected channels will not be affected.",
            confirmLabel = "Remove Channel",
            destructive = true,
            onConfirm = {
                viewModel.removeChannel(target.channelId)
                channelPendingRemoval = null
            },
            onDismiss = { channelPendingRemoval = null },
        )
    }
}

@Composable
private fun CredentialsConfigDialog(
    onSave: (String, String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var apiKey by remember { mutableStateOf("") }
    var clientId by remember { mutableStateOf("") }
    var clientSecret by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioCardNavy,
        title = { Text("YouTube Cloud Credentials") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Stored encrypted on-device in Android Keystore. You can also set YOUTUBE_API_KEY and YOUTUBE_OAUTH_CLIENT_ID in the AI Studio Secrets panel.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("YouTube Data API v3 Key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = clientId,
                    onValueChange = { clientId = it },
                    label = { Text("YouTube OAuth 2.0 Client ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = clientSecret,
                    onValueChange = { clientSecret = it },
                    label = { Text("OAuth Client Secret (Optional for Web Client)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Redirect URI: com.aistudio.youtubemanager.kvtxmp:/oauth2redirect",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioCyan,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(apiKey, clientId, clientSecret) },
                colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioVoidNavy),
            ) {
                Text("Save Encrypted", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun ManualOAuthRedirectDialog(
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var redirectUrl by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioCardNavy,
        title = { Text("Complete OAuth Callback") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "If your browser didn't automatically return to the app, paste the full redirect URL containing ?code=...&state=...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = redirectUrl,
                    onValueChange = { redirectUrl = it },
                    label = { Text("Redirect URL") },
                    placeholder = { Text("com.aistudio.youtubemanager.kvtxmp:/oauth2redirect?code=...") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(redirectUrl) },
                enabled = redirectUrl.contains("code="),
            ) {
                Text("Verify & Exchange")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
