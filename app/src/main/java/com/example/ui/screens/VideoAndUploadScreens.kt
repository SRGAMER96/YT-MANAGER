package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.ConnectedChannel
import com.example.data.model.UploadJob
import com.example.data.model.YouTubeVideo
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.GlassCard
import com.example.ui.components.ShimmerLoadingList
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.StudioErrorBanner
import com.example.ui.components.StudioSectionHeader
import com.example.ui.components.formatCompactNumber
import com.example.ui.components.statusColor
import com.example.ui.shell.AppRoute
import com.example.ui.shell.AsyncSectionState
import com.example.ui.shell.StudioDashboardUiState
import com.example.ui.shell.StudioViewModel
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCardNavy
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioElectricBlue
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioVoidNavy

@Composable
fun VideoLibraryScreen(
    uiState: StudioDashboardUiState,
    activeChannel: ConnectedChannel?,
    reducedMotion: Boolean,
    viewModel: StudioViewModel,
    onNavigate: (AppRoute) -> Unit,
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var privacyFilter by remember { mutableStateOf("ALL") }
    var sortBy by remember { mutableStateOf("NEWEST") }
    var editingVideo by remember { mutableStateOf<YouTubeVideo?>(null) }

    LaunchedEffect(activeChannel?.channelId) {
        if (activeChannel != null && uiState.videosState is AsyncSectionState.Idle) {
            viewModel.loadVideosForActiveChannel()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            StudioSectionHeader(
                title = "Video Library",
                subtitle = activeChannel?.let { "Managing uploads for ${it.title}" } ?: "Select an active channel",
                actionLabel = "Refresh",
                onAction = { viewModel.loadVideosForActiveChannel() },
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                placeholder = { Text("Search title, description, or video ID...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("video_library_search"),
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("ALL", "public", "unlisted", "private")) { filter ->
                    FilterChip(
                        selected = privacyFilter == filter,
                        onClick = { privacyFilter = filter },
                        label = { Text(filter.replaceFirstChar { it.uppercase() }) },
                    )
                }
                items(listOf("NEWEST" to "Newest", "VIEWS" to "Most Views", "LIKES" to "Most Likes")) { (key, label) ->
                    FilterChip(
                        selected = sortBy == key,
                        onClick = { sortBy = key },
                        leadingIcon = { Icon(Icons.Rounded.FilterList, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(label) },
                    )
                }
            }
        }

        if (activeChannel == null) {
            item {
                StudioEmptyState(
                    icon = Icons.Rounded.VideoLibrary,
                    title = "No Active Channel Selected",
                    description = "Connect and activate a YouTube channel in Channel Manager to view and edit its videos.",
                    actionLabel = "Go to Channel Manager",
                    onAction = { onNavigate(AppRoute.CHANNEL_MANAGER) },
                )
            }
        } else {
            when (val state = uiState.videosState) {
                AsyncSectionState.Idle, AsyncSectionState.Loading -> {
                    item { ShimmerLoadingList(count = 4, reducedMotion = reducedMotion) }
                }
                is AsyncSectionState.Error -> {
                    item {
                        StudioErrorBanner(
                            message = state.message,
                            onRetry = { viewModel.loadVideosForActiveChannel() },
                        )
                    }
                }
                is AsyncSectionState.Success -> {
                    val combinedQuery = (searchQuery.ifBlank { uiState.globalSearchQuery }).trim().lowercase()
                    val filtered = state.data
                        .filter { v ->
                            (privacyFilter == "ALL" || v.privacyStatus.equals(privacyFilter, ignoreCase = true)) &&
                                (combinedQuery.isBlank() ||
                                    v.title.lowercase().contains(combinedQuery) ||
                                    v.description.lowercase().contains(combinedQuery) ||
                                    v.id.lowercase().contains(combinedQuery))
                        }
                        .let { list ->
                            when (sortBy) {
                                "VIEWS" -> list.sortedByDescending { it.viewCount }
                                "LIKES" -> list.sortedByDescending { it.likeCount }
                                else -> list.sortedByDescending { it.publishedAt }
                            }
                        }

                    if (filtered.isEmpty()) {
                        item {
                            StudioEmptyState(
                                icon = Icons.Rounded.VideoLibrary,
                                title = "No Videos Match Filter",
                                description = "Try clearing your search or upload a new video via Upload Center.",
                                actionLabel = "Upload Video",
                                onAction = { onNavigate(AppRoute.UPLOAD_CENTER) },
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { video ->
                            GlassCard {
                                Row(verticalAlignment = Alignment.Top) {
                                    AsyncImage(
                                        model = video.thumbnailUrl,
                                        contentDescription = "${video.title} thumbnail",
                                        modifier = Modifier
                                            .width(124.dp)
                                            .height(70.dp)
                                            .clip(RoundedCornerShape(10.dp)),
                                        contentScale = ContentScale.Crop,
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = video.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "ID: ${video.id} · ${video.durationIso.ifBlank { "--" }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        StatusPill(
                                            label = video.privacyStatus.uppercase(),
                                            color = statusColor(video.privacyStatus),
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("${formatCompactNumber(video.viewCount)} views", style = MaterialTheme.typography.labelLarge)
                                    Text("${formatCompactNumber(video.likeCount)} likes", style = MaterialTheme.typography.labelLarge)
                                    Text("${formatCompactNumber(video.commentCount)} comments", style = MaterialTheme.typography.labelLarge)
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    TextButton(
                                        onClick = {
                                            val ytIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=${video.id}"))
                                            runCatching { context.startActivity(ytIntent) }
                                        }
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Open")
                                    }
                                    Button(
                                        onClick = { editingVideo = video },
                                        colors = ButtonDefaults.buttonColors(containerColor = StudioElectricBlue),
                                    ) {
                                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Edit Metadata")
                                    }
                                }
                            }
                        }
                        if (!uiState.videosNextPageToken.isNullOrBlank()) {
                            item {
                                OutlinedButton(
                                    onClick = { viewModel.loadVideosForActiveChannel(loadMore = true) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Load More Videos")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingVideo?.let { video ->
        EditVideoMetadataDialog(
            video = video,
            onSave = { title, desc, tags, category, privacy ->
                viewModel.updateVideoMetadata(video.id, title, desc, tags, category, privacy)
                editingVideo = null
            },
            onDismiss = { editingVideo = null },
        )
    }
}

@Composable
private fun EditVideoMetadataDialog(
    video: YouTubeVideo,
    onSave: (String, String, List<String>, String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember(video.id) { mutableStateOf(video.title) }
    var description by remember(video.id) { mutableStateOf(video.description) }
    var tagsText by remember(video.id) { mutableStateOf(video.tags.joinToString(", ")) }
    var categoryId by remember(video.id) { mutableStateOf(video.categoryId.ifBlank { "22" }) }
    var privacy by remember(video.id) { mutableStateOf(video.privacyStatus) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioCardNavy,
        title = { Text("Edit Video (${video.id})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, maxLines = 4, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = tagsText, onValueChange = { tagsText = it }, label = { Text("Tags (comma separated)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = categoryId, onValueChange = { categoryId = it }, label = { Text("Category ID (e.g. 22, 28)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("private", "unlisted", "public").forEach { option ->
                        FilterChip(selected = privacy == option, onClick = { privacy = option }, label = { Text(option) })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val tags = tagsText.split(",").map { it.trim() }.filter { it.isNotBlank() }
                    onSave(title, description, tags, categoryId, privacy)
                },
                colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioVoidNavy),
            ) {
                Text("Save to YouTube", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun UploadCenterScreen(
    uiState: StudioDashboardUiState,
    activeChannel: ConnectedChannel?,
    uploadJobs: List<UploadJob>,
    viewModel: StudioViewModel,
) {
    val context = LocalContext.current
    var sourceMode by remember { mutableStateOf("LOCAL") }
    var selectedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var selectedThumbUri by remember { mutableStateOf<Uri?>(null) }
    var directUrl by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var tagsText by remember { mutableStateOf("") }
    var categoryId by remember { mutableStateOf("22") }
    var privacy by remember { mutableStateOf("private") }
    var scheduleIso by remember { mutableStateOf("") }
    var showPublicConfirm by remember { mutableStateOf(false) }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            selectedVideoUri = uri
            if (title.isBlank()) {
                title = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "New Upload"
            }
        }
    }

    val thumbPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        selectedThumbUri = uri
    }

    fun executeUpload() {
        val thumbBytes = selectedThumbUri?.let { uri ->
            runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
        }
        val thumbMime = selectedThumbUri?.let { context.contentResolver.getType(it) } ?: "image/jpeg"
        val tags = tagsText.split(",").map { it.trim() }.filter { it.isNotBlank() }
        val label = if (sourceMode == "LOCAL") {
            selectedVideoUri?.lastPathSegment ?: "local_video.mp4"
        } else {
            directUrl.trim()
        }
        viewModel.startUpload(
            contentResolver = context.contentResolver,
            localUri = if (sourceMode == "LOCAL") selectedVideoUri else null,
            directUrl = directUrl.trim(),
            sourceLabel = label,
            title = title.trim(),
            description = description.trim(),
            tags = tags,
            categoryId = categoryId.trim(),
            privacyStatus = privacy,
            publishAtIso = scheduleIso.trim().takeIf { it.isNotBlank() },
            thumbnailBytes = thumbBytes,
            thumbnailMime = thumbMime,
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            StudioSectionHeader(
                title = "Resumable Upload Center",
                subtitle = activeChannel?.let { "Uploading to: ${it.title}" } ?: "Connect a channel first",
            )
        }

        item {
            GlassCard {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = sourceMode == "LOCAL",
                        onClick = { sourceMode = "LOCAL" },
                        leadingIcon = { Icon(Icons.Rounded.VideoFile, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Local Video File") },
                    )
                    FilterChip(
                        selected = sourceMode == "URL",
                        onClick = { sourceMode = "URL" },
                        leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Direct Video URL") },
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (sourceMode == "LOCAL") {
                    OutlinedButton(
                        onClick = {
                            videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        },
                        modifier = Modifier.fillMaxWidth().testTag("pick_local_video_button"),
                    ) {
                        Icon(Icons.Rounded.VideoFile, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(selectedVideoUri?.lastPathSegment ?: "Select Video via System Photo Picker")
                    }
                } else {
                    OutlinedTextField(
                        value = directUrl,
                        onValueChange = { directUrl = it },
                        label = { Text("Direct Downloadable Video URL (HTTPS)") },
                        placeholder = { Text("https://cdn.example.com/video.mp4") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { viewModel.validateDirectUrl(directUrl) },
                        enabled = directUrl.isNotBlank(),
                    ) {
                        Text("Validate Video Source")
                    }
                    uiState.urlValidationState?.let { validation ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = validation.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (validation.valid) StudioEmerald else StudioAmber,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Video Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, maxLines = 4, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = tagsText, onValueChange = { tagsText = it }, label = { Text("Tags") }, modifier = Modifier.weight(1.5f))
                    OutlinedTextField(value = categoryId, onValueChange = { categoryId = it }, label = { Text("Category") }, singleLine = true, modifier = Modifier.weight(0.7f))
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = scheduleIso,
                    onValueChange = { scheduleIso = it },
                    label = { Text("Scheduled Publish UTC ISO-8601 (Optional)") },
                    placeholder = { Text("2026-12-25T15:00:00Z (requires Private)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(10.dp))

                Text("Privacy Visibility", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("private", "unlisted", "public").forEach { status ->
                        FilterChip(selected = privacy == status, onClick = { privacy = status }, label = { Text(status) })
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { thumbPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(selectedThumbUri?.let { "Custom Thumbnail Selected" } ?: "Attach Custom Thumbnail (Optional)")
                }

                if (uiState.isUploadingNow) {
                    Spacer(modifier = Modifier.height(14.dp))
                    LinearProgressIndicator(
                        progress = { uiState.activeUploadProgress / 100f },
                        modifier = Modifier.fillMaxWidth(),
                        color = StudioCyan,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Resumable upload in progress: ${uiState.activeUploadProgress}%", style = MaterialTheme.typography.labelMedium)
                }

                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = {
                        if (privacy == "public") showPublicConfirm = true else executeUpload()
                    },
                    enabled = activeChannel != null && !uiState.isUploadingNow && title.isNotBlank() &&
                        ((sourceMode == "LOCAL" && selectedVideoUri != null) || (sourceMode == "URL" && directUrl.isNotBlank())),
                    colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioVoidNavy),
                    modifier = Modifier.fillMaxWidth().testTag("start_upload_button"),
                ) {
                    Icon(Icons.Rounded.CloudUpload, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Start Resumable Upload", fontWeight = FontWeight.Bold)
                }
            }
        }

        item {
            StudioSectionHeader(title = "Upload History", subtitle = "Persisted per-account upload jobs")
        }

        if (uploadJobs.isEmpty()) {
            item {
                GlassCard {
                    Text(
                        "No uploads tracked yet. Completed and failed jobs appear here with retry context.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(uploadJobs, key = { it.id }) { job ->
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(job.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${job.sourceType} · ${job.privacyStatus} · ${job.progressPercent}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        StatusPill(label = job.status, color = statusColor(job.status))
                    }
                    if (!job.youtubeVideoId.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("YouTube Video ID: ${job.youtubeVideoId}", style = MaterialTheme.typography.labelSmall, color = StudioCyan)
                    }
                    if (!job.errorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(job.errorMessage, style = MaterialTheme.typography.bodyMedium, color = StudioAmber)
                        if (job.sourceType == "DIRECT_URL" && job.sourceLabel.startsWith("http")) {
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = {
                                    sourceMode = "URL"
                                    directUrl = job.sourceLabel
                                    title = job.title
                                    privacy = job.privacyStatus
                                    viewModel.showMessage("Loaded failed job into form. Validate and retry.")
                                }
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Load for Retry")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPublicConfirm) {
        ConfirmActionDialog(
            title = "Publish Video Publicly?",
            message = "You selected 'public' visibility for '${title}'. Confirm you want this video published publicly immediately after upload.",
            confirmLabel = "Confirm Public Upload",
            destructive = false,
            onConfirm = {
                showPublicConfirm = false
                executeUpload()
            },
            onDismiss = { showPublicConfirm = false },
        )
    }
}
