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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.ConnectedChannel
import com.example.data.model.YouTubeCommentThread
import com.example.data.model.YouTubePlaylist
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.GlassCard
import com.example.ui.components.ShimmerLoadingList
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.StudioErrorBanner
import com.example.ui.components.StudioSectionHeader
import com.example.ui.components.statusColor
import com.example.ui.shell.AppRoute
import com.example.ui.shell.AsyncSectionState
import com.example.ui.shell.StudioDashboardUiState
import com.example.ui.shell.StudioViewModel
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCardNavy
import com.example.ui.theme.StudioCrimson
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioVoidNavy

@Composable
fun PlaylistManagerScreen(
    uiState: StudioDashboardUiState,
    activeChannel: ConnectedChannel?,
    reducedMotion: Boolean,
    viewModel: StudioViewModel,
    onNavigate: (AppRoute) -> Unit,
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingPlaylist by remember { mutableStateOf<YouTubePlaylist?>(null) }
    var deletingPlaylist by remember { mutableStateOf<YouTubePlaylist?>(null) }
    var addVideoIdInput by remember { mutableStateOf("") }

    LaunchedEffect(activeChannel?.channelId) {
        if (activeChannel != null && uiState.playlistsState is AsyncSectionState.Idle) {
            viewModel.loadPlaylists()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            StudioSectionHeader(
                title = "Playlist Manager",
                subtitle = activeChannel?.let { "Organize playlists & item order for ${it.title}" } ?: "Connect a channel first",
                actionLabel = if (activeChannel != null) "Refresh" else null,
                onAction = { viewModel.loadPlaylists() },
            )
            if (activeChannel != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { showCreateDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioVoidNavy),
                    modifier = Modifier.testTag("create_playlist_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Create Playlist", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (activeChannel == null) {
            item {
                StudioEmptyState(
                    icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                    title = "No Active Channel",
                    description = "Connect a channel in Channel Manager to create, edit, and reorder playlists.",
                    actionLabel = "Channel Manager",
                    onAction = { onNavigate(AppRoute.CHANNEL_MANAGER) },
                )
            }
        } else {
            when (val state = uiState.playlistsState) {
                AsyncSectionState.Idle, AsyncSectionState.Loading -> {
                    item { ShimmerLoadingList(count = 3, reducedMotion = reducedMotion) }
                }
                is AsyncSectionState.Error -> {
                    item { StudioErrorBanner(state.message, onRetry = { viewModel.loadPlaylists() }) }
                }
                is AsyncSectionState.Success -> {
                    if (state.data.isEmpty()) {
                        item {
                            StudioEmptyState(
                                icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                title = "No Playlists Found",
                                description = "Create your first playlist above to curate channel videos.",
                            )
                        }
                    } else {
                        items(state.data, key = { it.id }) { pl ->
                            val isExpanded = uiState.selectedPlaylistId == pl.id
                            GlassCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(pl.title, style = MaterialTheme.typography.titleLarge)
                                        Text("${pl.itemCount} videos · ${pl.id}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    StatusPill(pl.privacyStatus.uppercase(), statusColor(pl.privacyStatus))
                                }
                                if (pl.description.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(pl.description, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedButton(onClick = { viewModel.loadPlaylistItems(pl.id) }, modifier = Modifier.weight(1f)) {
                                        Text(if (isExpanded) "Reload Items" else "View & Reorder Items")
                                    }
                                    IconButton(onClick = { editingPlaylist = pl }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit ${pl.title}")
                                    }
                                    IconButton(onClick = { deletingPlaylist = pl }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete ${pl.title}", tint = StudioCrimson)
                                    }
                                }

                                if (isExpanded) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = addVideoIdInput,
                                            onValueChange = { addVideoIdInput = it },
                                            label = { Text("Add Video ID") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Button(
                                            onClick = {
                                                viewModel.addVideoToPlaylist(pl.id, addVideoIdInput.trim())
                                                addVideoIdInput = ""
                                            },
                                            enabled = addVideoIdInput.isNotBlank(),
                                        ) { Text("Add") }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    when (val itemsState = uiState.playlistItemsState) {
                                        AsyncSectionState.Loading -> Text("Loading playlist items...", style = MaterialTheme.typography.bodyMedium)
                                        is AsyncSectionState.Error -> Text(itemsState.message, color = StudioCrimson)
                                        is AsyncSectionState.Success -> {
                                            itemsState.data.forEach { item ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Text("${item.position + 1}. ${item.title}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                                    IconButton(onClick = { viewModel.movePlaylistItem(item, -1) }, enabled = item.position > 0) {
                                                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up")
                                                    }
                                                    IconButton(onClick = { viewModel.movePlaylistItem(item, 1) }) {
                                                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down")
                                                    }
                                                    IconButton(onClick = { viewModel.removePlaylistItem(pl.id, item.id) }) {
                                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove video", tint = StudioCrimson)
                                                    }
                                                }
                                            }
                                        }
                                        AsyncSectionState.Idle -> {}
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        PlaylistFormDialog(
            titleLabel = "Create Playlist",
            initialTitle = "",
            initialDescription = "",
            initialPrivacy = "private",
            onSave = { title, desc, privacy ->
                viewModel.createPlaylist(title, desc, privacy)
                showCreateDialog = false
            },
            onDismiss = { showCreateDialog = false },
        )
    }

    editingPlaylist?.let { pl ->
        PlaylistFormDialog(
            titleLabel = "Edit Playlist",
            initialTitle = pl.title,
            initialDescription = pl.description,
            initialPrivacy = pl.privacyStatus,
            onSave = { title, desc, privacy ->
                viewModel.updatePlaylist(pl.id, title, desc, privacy)
                editingPlaylist = null
            },
            onDismiss = { editingPlaylist = null },
        )
    }

    deletingPlaylist?.let { pl ->
        ConfirmActionDialog(
            title = "Delete Playlist?",
            message = "Permanently delete playlist '${pl.title}' from YouTube? Videos inside are not deleted.",
            confirmLabel = "Delete Playlist",
            destructive = true,
            onConfirm = {
                viewModel.deletePlaylist(pl.id)
                deletingPlaylist = null
            },
            onDismiss = { deletingPlaylist = null },
        )
    }
}

@Composable
private fun PlaylistFormDialog(
    titleLabel: String,
    initialTitle: String,
    initialDescription: String,
    initialPrivacy: String,
    onSave: (String, String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember { mutableStateOf(initialTitle) }
    var description by remember { mutableStateOf(initialDescription) }
    var privacy by remember { mutableStateOf(initialPrivacy) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioCardNavy,
        title = { Text(titleLabel) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Playlist Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("private", "unlisted", "public").forEach { opt ->
                        FilterChip(selected = privacy == opt, onClick = { privacy = opt }, label = { Text(opt) })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title.trim(), description.trim(), privacy) },
                enabled = title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioVoidNavy),
            ) { Text("Save", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun CommentsManagerScreen(
    uiState: StudioDashboardUiState,
    activeChannel: ConnectedChannel?,
    reducedMotion: Boolean,
    viewModel: StudioViewModel,
    onNavigate: (AppRoute) -> Unit,
) {
    var searchTerms by remember { mutableStateOf("") }
    var replyingTo by remember { mutableStateOf<YouTubeCommentThread?>(null) }
    var deletingComment by remember { mutableStateOf<YouTubeCommentThread?>(null) }

    LaunchedEffect(activeChannel?.channelId) {
        if (activeChannel != null && uiState.commentsState is AsyncSectionState.Idle) {
            viewModel.loadComments()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            StudioSectionHeader(
                title = "Comments Manager",
                subtitle = activeChannel?.let { "Search, reply, moderate, and protect ${it.title}" } ?: "Connect a channel first",
                actionLabel = if (activeChannel != null) "Refresh" else null,
                onAction = { viewModel.loadComments(searchTerms.trim().takeIf { it.isNotBlank() }) },
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchTerms,
                    onValueChange = { searchTerms = it },
                    placeholder = { Text("Search channel comments...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = { viewModel.loadComments(searchTerms.trim().takeIf { it.isNotBlank() }) },
                    enabled = activeChannel != null,
                ) { Text("Filter") }
            }
        }

        if (activeChannel == null) {
            item {
                StudioEmptyState(
                    icon = Icons.AutoMirrored.Rounded.Comment,
                    title = "No Active Channel",
                    description = "Connect a YouTube channel with youtube.force-ssl scope to read and moderate comments.",
                    actionLabel = "Channel Manager",
                    onAction = { onNavigate(AppRoute.CHANNEL_MANAGER) },
                )
            }
        } else {
            when (val state = uiState.commentsState) {
                AsyncSectionState.Idle, AsyncSectionState.Loading -> {
                    item { ShimmerLoadingList(count = 4, reducedMotion = reducedMotion) }
                }
                is AsyncSectionState.Error -> {
                    item { StudioErrorBanner(state.message, onRetry = { viewModel.loadComments() }) }
                }
                is AsyncSectionState.Success -> {
                    if (state.data.isEmpty()) {
                        item {
                            StudioEmptyState(
                                icon = Icons.AutoMirrored.Rounded.Comment,
                                title = "No Comments Found",
                                description = "Try clearing your search filter or check back when viewers comment on your videos.",
                            )
                        }
                    } else {
                        items(state.data, key = { it.threadId }) { thread ->
                            GlassCard {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AsyncImage(
                                        model = thread.authorAvatarUrl,
                                        contentDescription = "${thread.authorDisplayName} avatar",
                                        modifier = Modifier.size(36.dp).clip(CircleShape),
                                        contentScale = ContentScale.Crop,
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(thread.authorDisplayName, style = MaterialTheme.typography.titleMedium)
                                        Text("Video: ${thread.videoId} · ${thread.likeCount} likes · ${thread.replyCount} replies", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (!thread.moderationStatus.isNullOrBlank()) {
                                        StatusPill(thread.moderationStatus.uppercase(), StudioCyan)
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(thread.textOriginal, style = MaterialTheme.typography.bodyMedium)
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedButton(onClick = { replyingTo = thread }) {
                                        Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Reply")
                                    }
                                    IconButton(onClick = { viewModel.moderateComment(thread.topCommentId, "published") }) {
                                        Icon(Icons.Rounded.Check, contentDescription = "Approve comment", tint = StudioEmerald)
                                    }
                                    IconButton(onClick = { viewModel.markCommentSpam(thread.topCommentId) }) {
                                        Icon(Icons.Rounded.Report, contentDescription = "Mark as spam", tint = StudioAmber)
                                    }
                                    IconButton(onClick = { deletingComment = thread }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete comment", tint = StudioCrimson)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    replyingTo?.let { thread ->
        var replyText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { replyingTo = null },
            containerColor = StudioCardNavy,
            title = { Text("Reply to ${thread.authorDisplayName}") },
            text = {
                OutlinedTextField(
                    value = replyText,
                    onValueChange = { replyText = it },
                    label = { Text("Your Reply") },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.replyToComment(thread.topCommentId, replyText.trim())
                        replyingTo = null
                    },
                    enabled = replyText.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioVoidNavy),
                ) { Text("Post Reply", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { replyingTo = null }) { Text("Cancel") }
            },
        )
    }

    deletingComment?.let { thread ->
        ConfirmActionDialog(
            title = "Delete Comment?",
            message = "Permanently delete this comment by ${thread.authorDisplayName}? This cannot be undone.",
            confirmLabel = "Delete Comment",
            destructive = true,
            onConfirm = {
                viewModel.deleteComment(thread.topCommentId)
                deletingComment = null
            },
            onDismiss = { deletingComment = null },
        )
    }
}
