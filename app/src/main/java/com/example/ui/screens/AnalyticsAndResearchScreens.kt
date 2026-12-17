package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.ConnectedChannel
import com.example.ui.components.BarBreakdownChart
import com.example.ui.components.GlassCard
import com.example.ui.components.LineSeriesChart
import com.example.ui.components.MetricKpiCard
import com.example.ui.components.ShimmerLoadingList
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.StudioErrorBanner
import com.example.ui.components.StudioSectionHeader
import com.example.ui.components.formatCompactNumber
import com.example.ui.shell.AppRoute
import com.example.ui.shell.AsyncSectionState
import com.example.ui.shell.StudioDashboardUiState
import com.example.ui.shell.StudioViewModel
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioElectricBlue
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioViolet
import com.example.ui.theme.StudioVoidNavy
import java.util.Locale

@Composable
fun AnalyticsStudioScreen(
    uiState: StudioDashboardUiState,
    activeChannel: ConnectedChannel?,
    reducedMotion: Boolean,
    viewModel: StudioViewModel,
    onNavigate: (AppRoute) -> Unit,
) {
    var videoIdFilter by remember { mutableStateOf(uiState.analyticsSelectedVideoId.orEmpty()) }

    LaunchedEffect(activeChannel?.channelId) {
        if (activeChannel != null && uiState.analyticsState is AsyncSectionState.Idle) {
            viewModel.loadAnalytics()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            StudioSectionHeader(
                title = "Analytics Studio",
                subtitle = activeChannel?.let { "Real YouTube Analytics API v2 · ${it.title}" } ?: "Connect a channel first",
                actionLabel = "Refresh",
                onAction = { viewModel.loadAnalytics(videoId = videoIdFilter.trim().takeIf { it.isNotBlank() }) },
            )
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf(7 to "7D", 28 to "28D", 90 to "90D", 365 to "1Y")) { (days, label) ->
                    FilterChip(
                        selected = uiState.analyticsRangeDays == days,
                        onClick = { viewModel.loadAnalytics(rangeDays = days, videoId = videoIdFilter.trim().takeIf { it.isNotBlank() }) },
                        label = { Text(label) },
                    )
                }
                items(listOf("day" to "Daily", "month" to "Monthly")) { (gran, label) ->
                    FilterChip(
                        selected = uiState.analyticsGranularity == gran,
                        onClick = { viewModel.loadAnalytics(granularity = gran, videoId = videoIdFilter.trim().takeIf { it.isNotBlank() }) },
                        label = { Text(label) },
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = videoIdFilter,
                    onValueChange = { videoIdFilter = it },
                    label = { Text("Video-Level ID (blank = Channel-Level)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = { viewModel.loadAnalytics(videoId = videoIdFilter.trim().takeIf { it.isNotBlank() }) },
                    enabled = activeChannel != null,
                    colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioVoidNavy),
                ) {
                    Text("Apply", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (activeChannel == null) {
            item {
                StudioEmptyState(
                    icon = Icons.Rounded.Analytics,
                    title = "No Channel Connected",
                    description = "Connect a YouTube channel with yt-analytics.readonly scope to inspect authentic channel and video metrics.",
                    actionLabel = "Connect Channel",
                    onAction = { onNavigate(AppRoute.CHANNEL_MANAGER) },
                )
            }
        } else {
            when (val state = uiState.analyticsState) {
                AsyncSectionState.Idle, AsyncSectionState.Loading -> {
                    item { ShimmerLoadingList(count = 4, reducedMotion = reducedMotion) }
                }
                is AsyncSectionState.Error -> {
                    item {
                        StudioErrorBanner(
                            message = state.message,
                            onRetry = { viewModel.loadAnalytics() },
                        )
                    }
                }
                is AsyncSectionState.Success -> {
                    val report = state.data
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            MetricKpiCard(
                                title = "Views",
                                value = formatCompactNumber(report.totalViews),
                                caption = "${report.startDate} → ${report.endDate}",
                                icon = Icons.Rounded.Visibility,
                                accent = StudioCyan,
                                modifier = Modifier.weight(1f),
                            )
                            MetricKpiCard(
                                title = "Watch Time",
                                value = "${formatCompactNumber(report.watchTimeMinutes)}m",
                                caption = "Avg ${String.format(Locale.US, "%.0fs", report.avgViewDurationSeconds)}",
                                icon = Icons.Rounded.Timer,
                                accent = StudioElectricBlue,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            MetricKpiCard(
                                title = "Net Subs",
                                value = "${report.subscribersGained - report.subscribersLost}",
                                caption = "+${report.subscribersGained} / -${report.subscribersLost}",
                                icon = Icons.Rounded.People,
                                accent = StudioEmerald,
                                modifier = Modifier.weight(1f),
                            )
                            MetricKpiCard(
                                title = "Engagement",
                                value = formatCompactNumber(report.likes + report.comments + report.shares),
                                caption = "${report.likes}L · ${report.comments}C · ${report.shares}S",
                                icon = Icons.Rounded.ThumbUp,
                                accent = StudioViolet,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    item {
                        GlassCard {
                            Text("Performance Trend (${uiState.analyticsGranularity})", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(10.dp))
                            if (report.series.isNotEmpty()) {
                                LineSeriesChart(
                                    values = report.series.map { it.views.toFloat() },
                                    labels = report.series.map { it.label },
                                    lineColor = StudioCyan,
                                )
                            } else {
                                Text("No rows returned for the selected date range.", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    item {
                        GlassCard {
                            Text("Restricted & Eligibility-Gated Metrics", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(8.dp))
                            if (report.estimatedRevenue != null) {
                                Text(
                                    "Estimated Revenue: $${String.format(Locale.US, "%.2f", report.estimatedRevenue)}",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = StudioEmerald,
                                )
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Info, contentDescription = null, tint = StudioAmber, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(report.revenueUnavailableReason, style = MaterialTheme.typography.bodyMedium, color = StudioAmber)
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                "Impressions & CTR: ${report.impressionsUnavailableReason}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (report.trafficSources.isNotEmpty()) {
                        item {
                            GlassCard {
                                Text("Traffic Sources", style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.height(10.dp))
                                BarBreakdownChart(
                                    items = report.trafficSources.map { it.key to it.views },
                                    accent = StudioCyan,
                                )
                            }
                        }
                    }
                    if (report.topCountries.isNotEmpty()) {
                        item {
                            GlassCard {
                                Text("Top Geographies", style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.height(10.dp))
                                BarBreakdownChart(
                                    items = report.topCountries.map { it.key to it.views },
                                    accent = StudioElectricBlue,
                                )
                            }
                        }
                    }
                    if (report.deviceTypes.isNotEmpty()) {
                        item {
                            GlassCard {
                                Text("Device Types", style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.height(10.dp))
                                BarBreakdownChart(
                                    items = report.deviceTypes.map { it.key to it.views },
                                    accent = StudioViolet,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChannelResearchScreen(
    uiState: StudioDashboardUiState,
    reducedMotion: Boolean,
    viewModel: StudioViewModel,
) {
    var query by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            StudioSectionHeader(
                title = "Public Channel Research",
                subtitle = "Search public channels & compare public statistics only (private competitor analytics are never accessible)",
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search creator or channel topic...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("research_search_input"),
                )
                Button(
                    onClick = { viewModel.searchPublicChannels(query.trim()) },
                    enabled = query.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioVoidNavy),
                    modifier = Modifier.testTag("research_search_button"),
                ) {
                    Text("Search", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (uiState.comparedChannelA != null || uiState.comparedChannelB != null) {
            item {
                GlassCard(borderColor = StudioViolet.copy(alpha = 0.5f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CompareArrows, contentDescription = null, tint = StudioViolet)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Side-by-Side Public Comparison", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf(uiState.comparedChannelA, uiState.comparedChannelB).forEachIndexed { idx, slot ->
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    slot?.title ?: "Slot ${if (idx == 0) "A" else "B"} empty",
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (slot != null) {
                                    Text("Subs: ${if (slot.hiddenSubscriberCount) "Hidden" else formatCompactNumber(slot.subscriberCount)}", style = MaterialTheme.typography.bodyMedium)
                                    Text("Views: ${formatCompactNumber(slot.viewCount)}", style = MaterialTheme.typography.bodyMedium)
                                    Text("Videos: ${formatCompactNumber(slot.videoCount)}", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
        }

        when (val state = uiState.researchState) {
            AsyncSectionState.Idle -> {
                item {
                    StudioEmptyState(
                        icon = Icons.Rounded.Search,
                        title = "Explore Public Channels",
                        description = "Search any public YouTube channel to inspect subscriber totals, lifetime views, recent uploads, and compare public metrics.",
                    )
                }
            }
            AsyncSectionState.Loading -> {
                item { ShimmerLoadingList(count = 3, reducedMotion = reducedMotion) }
            }
            is AsyncSectionState.Error -> {
                item { StudioErrorBanner(message = state.message) }
            }
            is AsyncSectionState.Success -> {
                items(state.data, key = { it.channelId }) { ch ->
                    GlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AsyncImage(
                                model = ch.thumbnailUrl,
                                contentDescription = "${ch.title} avatar",
                                modifier = Modifier.size(50.dp).clip(CircleShape),
                                contentScale = ContentScale.Crop,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ch.title, style = MaterialTheme.typography.titleLarge)
                                Text("${ch.customUrl} · ${ch.channelId}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusPill("PUBLIC ONLY", StudioCyan)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Subs: ${if (ch.hiddenSubscriberCount) "Hidden" else formatCompactNumber(ch.subscriberCount)}", style = MaterialTheme.typography.labelLarge)
                            Text("Views: ${formatCompactNumber(ch.viewCount)}", style = MaterialTheme.typography.labelLarge)
                            Text("Videos: ${formatCompactNumber(ch.videoCount)}", style = MaterialTheme.typography.labelLarge)
                        }
                        if (ch.recentVideos.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Recent Public Uploads:", style = MaterialTheme.typography.labelLarge, color = StudioCyan)
                            ch.recentVideos.take(3).forEach { v ->
                                Text("• ${v.title} (${formatCompactNumber(v.viewCount)} views)", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { viewModel.setComparisonSlot(ch, slotA = true) }) {
                                Text("Compare A")
                            }
                            OutlinedButton(onClick = { viewModel.setComparisonSlot(ch, slotA = false) }) {
                                Text("Compare B")
                            }
                        }
                    }
                }
            }
        }
    }
}
