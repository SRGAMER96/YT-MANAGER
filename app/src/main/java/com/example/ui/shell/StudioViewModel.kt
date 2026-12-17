package com.example.ui.shell

import android.content.ContentResolver
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.CredentialConfigState
import com.example.core.KeystoreVault
import com.example.data.model.ActivityLog
import com.example.data.model.AnalyticsReport
import com.example.data.model.AppNotification
import com.example.data.model.ChannelConnectionStatus
import com.example.data.model.ConnectedChannel
import com.example.data.model.LogOutcome
import com.example.data.model.McpExecutionRecord
import com.example.data.model.McpToolDefinition
import com.example.data.model.NotificationSeverity
import com.example.data.model.PublicChannelProfile
import com.example.data.model.SeoGenerationResult
import com.example.data.model.UploadJob
import com.example.data.model.UploadJobStatus
import com.example.data.model.UploadSourceType
import com.example.data.model.UserProfile
import com.example.data.model.VideoAnalysisResult
import com.example.data.model.YouTubeCommentThread
import com.example.data.model.YouTubePlaylist
import com.example.data.model.YouTubePlaylistItem
import com.example.data.model.YouTubeVideo
import com.example.data.remote.DirectVideoUrlValidation
import com.example.data.remote.GeminiAiRepository
import com.example.data.remote.McpClient
import com.example.data.remote.YouTubeApiService
import com.example.data.remote.YouTubeOAuthManager
import com.example.data.repository.FirestoreStudioRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

sealed interface AsyncSectionState<out T> {
    data object Idle : AsyncSectionState<Nothing>
    data object Loading : AsyncSectionState<Nothing>
    data class Success<T>(val data: T) : AsyncSectionState<T>
    data class Error(val message: String) : AsyncSectionState<Nothing>
}

data class StudioDashboardUiState(
    val globalSearchQuery: String = "",
    val snackbarMessage: String? = null,
    val credentialReadiness: CredentialConfigState = CredentialConfigState(false, false, "Not Configured", "Not Configured"),
    val videosState: AsyncSectionState<List<YouTubeVideo>> = AsyncSectionState.Idle,
    val videosNextPageToken: String? = null,
    val analyticsState: AsyncSectionState<AnalyticsReport> = AsyncSectionState.Idle,
    val analyticsRangeDays: Int = 28,
    val analyticsGranularity: String = "day",
    val analyticsSelectedVideoId: String? = null,
    val playlistsState: AsyncSectionState<List<YouTubePlaylist>> = AsyncSectionState.Idle,
    val playlistItemsState: AsyncSectionState<List<YouTubePlaylistItem>> = AsyncSectionState.Idle,
    val selectedPlaylistId: String? = null,
    val commentsState: AsyncSectionState<List<YouTubeCommentThread>> = AsyncSectionState.Idle,
    val commentsNextPageToken: String? = null,
    val researchState: AsyncSectionState<List<PublicChannelProfile>> = AsyncSectionState.Idle,
    val comparedChannelA: PublicChannelProfile? = null,
    val comparedChannelB: PublicChannelProfile? = null,
    val seoState: AsyncSectionState<SeoGenerationResult> = AsyncSectionState.Idle,
    val videoAnalysisState: AsyncSectionState<VideoAnalysisResult> = AsyncSectionState.Idle,
    val urlValidationState: DirectVideoUrlValidation? = null,
    val isUploadingNow: Boolean = false,
    val activeUploadProgress: Int = 0,
    val mcpServerUrl: String = "",
    val mcpAuthHeaderName: String = "Authorization",
    val mcpAuthHeaderValue: String = "",
    val mcpConnectedServerName: String? = null,
    val mcpToolsState: AsyncSectionState<List<McpToolDefinition>> = AsyncSectionState.Idle,
    val mcpHistory: List<McpExecutionRecord> = emptyList(),
    val isOAuthBusy: Boolean = false,
)

class StudioViewModel(
    private val currentUserId: String,
    private val userDisplayName: String,
    private val userEmail: String?,
    private val userPhotoUrl: String?,
    private val firestoreRepo: FirestoreStudioRepository,
    private val vault: KeystoreVault,
    private val oAuthManager: YouTubeOAuthManager,
    private val youTubeApi: YouTubeApiService,
    private val geminiAi: GeminiAiRepository,
    private val mcpClient: McpClient,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        StudioDashboardUiState(
            credentialReadiness = vault.getCredentialReadiness(currentUserId),
            mcpServerUrl = vault.getMcpConfig(currentUserId).serverUrl,
            mcpAuthHeaderName = vault.getMcpConfig(currentUserId).authHeaderName,
            mcpAuthHeaderValue = vault.getMcpConfig(currentUserId).authHeaderValue,
        )
    )
    val uiState: StateFlow<StudioDashboardUiState> = _uiState.asStateFlow()

    val userProfile: StateFlow<UserProfile?> = firestoreRepo.observeUserProfile()
        .catch { err ->
            unwrapFirestoreError(err, "profile")
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val channels: StateFlow<List<ConnectedChannel>> = firestoreRepo.observeChannels()
        .catch { err ->
            unwrapFirestoreError(err, "channels")
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val uploadJobs: StateFlow<List<UploadJob>> = firestoreRepo.observeUploadJobs()
        .catch { err ->
            unwrapFirestoreError(err, "uploadJobs")
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val notifications: StateFlow<List<AppNotification>> = firestoreRepo.observeNotifications()
        .catch { err ->
            unwrapFirestoreError(err, "notifications")
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val activityLogs: StateFlow<List<ActivityLog>> = firestoreRepo.observeActivityLogs()
        .catch { err ->
            unwrapFirestoreError(err, "activityLogs")
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        viewModelScope.launch {
            firestoreRepo.ensureUserProfile(userDisplayName, userEmail, userPhotoUrl)
        }
    }

    fun activeChannel(): ConnectedChannel? {
        val list = channels.value
        if (list.isEmpty()) return null
        val targetId = userProfile.value?.activeChannelId ?: userProfile.value?.defaultChannelId
        return list.firstOrNull { it.channelId == targetId }
            ?: list.firstOrNull { it.defaultChannel }
            ?: list.firstOrNull()
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun showMessage(msg: String) {
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    fun updateGlobalSearch(query: String) {
        _uiState.update { it.copy(globalSearchQuery = query) }
    }

    fun saveYouTubeCredentials(apiKey: String, clientId: String, clientSecret: String) {
        vault.saveYouTubeCredentials(currentUserId, apiKey, clientId, clientSecret)
        _uiState.update {
            it.copy(
                credentialReadiness = vault.getCredentialReadiness(currentUserId),
                snackbarMessage = "Google Cloud credentials encrypted and stored in device Keystore.",
            )
        }
        viewModelScope.launch {
            firestoreRepo.logActivity("CREDENTIALS_UPDATED", "Updated encrypted YouTube API/OAuth config")
        }
    }

    fun prepareOAuthLaunchUri(redirectUri: String, expectedChannelId: String? = null): Result<Uri> {
        return oAuthManager.buildAuthorizationUri(currentUserId, redirectUri, expectedChannelId)
    }

    fun handleOAuthCallbackUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isOAuthBusy = true) }
            val result = oAuthManager.handleOAuthRedirect(currentUserId, uri)
            result.onSuccess { exchange ->
                val existingIds = channels.value.map { it.channelId }.toSet()
                var firstNewId: String? = null
                exchange.channels.forEachIndexed { idx, ch ->
                    val shouldBeDefault = existingIds.isEmpty() && idx == 0
                    firestoreRepo.upsertChannel(ch.copy(defaultChannel = shouldBeDefault || ch.channelId == userProfile.value?.defaultChannelId))
                    if (firstNewId == null) firstNewId = ch.channelId
                }
                if (firstNewId != null) {
                    firestoreRepo.updatePreferences(
                        activeChannelId = firstNewId,
                        defaultChannelId = if (existingIds.isEmpty()) firstNewId else null,
                    )
                    clearChannelScopedCaches()
                }
                firestoreRepo.logActivity(
                    action = "OAUTH_CONNECT",
                    summary = "Connected ${exchange.channels.joinToString { it.title }} (${exchange.googleAccountEmail.ifBlank { "Google Account" }})",
                    outcome = LogOutcome.SUCCESS,
                    channelId = firstNewId,
                )
                firestoreRepo.addNotification(
                    title = "YouTube Channel Connected",
                    message = "Authorized ${exchange.channels.size} channel(s) with isolated encrypted tokens.",
                    severity = NotificationSeverity.SUCCESS,
                    channelId = firstNewId,
                )
                _uiState.update {
                    it.copy(
                        isOAuthBusy = false,
                        snackbarMessage = "Connected ${exchange.channels.joinToString { ch -> ch.title }}",
                    )
                }
                loadVideosForActiveChannel()
            }.onFailure { err ->
                viewModelScope.launch {
                    firestoreRepo.logActivity("OAUTH_CONNECT", err.message ?: "OAuth failed", LogOutcome.FAILED)
                }
                _uiState.update {
                    it.copy(
                        isOAuthBusy = false,
                        snackbarMessage = err.message ?: "Google OAuth authorization failed.",
                    )
                }
            }
        }
    }

    fun switchActiveChannel(channelId: String) {
        viewModelScope.launch {
            clearChannelScopedCaches()
            firestoreRepo.updatePreferences(activeChannelId = channelId)
            firestoreRepo.logActivity("CHANNEL_SWITCH", "Switched active channel to $channelId", LogOutcome.SUCCESS, channelId)
            _uiState.update { it.copy(snackbarMessage = "Switched active channel.") }
            loadVideosForActiveChannel()
        }
    }

    fun setDefaultChannel(channelId: String) {
        viewModelScope.launch {
            val allIds = channels.value.map { it.channelId }
            firestoreRepo.setDefaultChannel(channelId, allIds).onSuccess {
                firestoreRepo.logActivity("SET_DEFAULT_CHANNEL", "Set $channelId as default", LogOutcome.SUCCESS, channelId)
                _uiState.update { it.copy(snackbarMessage = "Default channel updated.") }
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "Failed to set default channel.")
            }
        }
    }

    fun refreshChannelData(channelId: String) {
        viewModelScope.launch {
            val token = resolveChannelTokenOrMarkExpired(channelId) ?: return@launch
            youTubeApi.fetchOwnedChannels(token).onSuccess { owned ->
                val updated = owned.firstOrNull { it.channelId == channelId }
                if (updated != null) {
                    val existing = channels.value.firstOrNull { it.channelId == channelId }
                    firestoreRepo.upsertChannel(
                        updated.copy(
                            defaultChannel = existing?.defaultChannel ?: false,
                            googleAccountEmail = existing?.googleAccountEmail,
                        )
                    )
                    firestoreRepo.logActivity("CHANNEL_REFRESH", "Synced stats for ${updated.title}", LogOutcome.SUCCESS, channelId)
                    showMessage("Refreshed ${updated.title}.")
                }
            }.onFailure { err ->
                showMessage(err.message ?: "Refresh failed.")
            }
        }
    }

    fun disconnectChannel(channelId: String) {
        viewModelScope.launch {
            oAuthManager.revokeAndDeleteChannelToken(currentUserId, channelId)
            firestoreRepo.updateChannelStatus(channelId, ChannelConnectionStatus.DISCONNECTED)
            firestoreRepo.logActivity("OAUTH_DISCONNECT", "Revoked & disconnected $channelId", LogOutcome.SUCCESS, channelId)
            showMessage("Channel disconnected and encrypted token removed.")
        }
    }

    fun removeChannel(channelId: String) {
        viewModelScope.launch {
            oAuthManager.revokeAndDeleteChannelToken(currentUserId, channelId)
            firestoreRepo.removeChannel(channelId).onSuccess {
                val remaining = channels.value.filter { it.channelId != channelId }
                val nextActive = remaining.firstOrNull { it.defaultChannel }?.channelId ?: remaining.firstOrNull()?.channelId ?: ""
                firestoreRepo.updatePreferences(activeChannelId = nextActive)
                if (activeChannel()?.channelId == channelId) {
                    clearChannelScopedCaches()
                }
                firestoreRepo.logActivity("CHANNEL_REMOVE", "Removed channel $channelId", LogOutcome.SUCCESS, channelId)
                showMessage("Channel removed without affecting other connected channels.")
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "Failed to remove channel.")
            }
        }
    }

    fun loadVideosForActiveChannel(loadMore: Boolean = false) {
        val ch = activeChannel() ?: run {
            _uiState.update { it.copy(videosState = AsyncSectionState.Idle) }
            return
        }
        viewModelScope.launch {
            val pageToken = if (loadMore) _uiState.value.videosNextPageToken else null
            if (!loadMore) {
                _uiState.update { it.copy(videosState = AsyncSectionState.Loading) }
            }
            val token = resolveChannelTokenOrMarkExpired(ch.channelId) ?: run {
                _uiState.update { it.copy(videosState = AsyncSectionState.Error("Channel OAuth token expired or disconnected. Reconnect in Channel Manager.")) }
                return@launch
            }
            youTubeApi.fetchChannelVideos(token, ch.channelId, pageToken).onSuccess { page ->
                val combined = if (loadMore) {
                    val prev = (_uiState.value.videosState as? AsyncSectionState.Success)?.data.orEmpty()
                    (prev + page.videos).distinctBy { it.id }
                } else {
                    page.videos
                }
                _uiState.update {
                    it.copy(
                        videosState = AsyncSectionState.Success(combined),
                        videosNextPageToken = page.nextPageToken,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(videosState = AsyncSectionState.Error(err.message ?: "Failed to fetch channel videos."))
                }
            }
        }
    }

    fun updateVideoMetadata(
        videoId: String,
        title: String,
        description: String,
        tags: List<String>,
        categoryId: String,
        privacyStatus: String,
    ) {
        val ch = activeChannel() ?: return
        viewModelScope.launch {
            val token = resolveChannelTokenOrMarkExpired(ch.channelId) ?: return@launch
            youTubeApi.updateVideoMetadata(token, videoId, title, description, tags, categoryId, privacyStatus)
                .onSuccess { updated ->
                    val currentList = (_uiState.value.videosState as? AsyncSectionState.Success)?.data.orEmpty()
                    val patched = currentList.map { if (it.id == videoId) it.copy(title = updated.title, description = updated.description, tags = updated.tags, privacyStatus = updated.privacyStatus, categoryId = updated.categoryId) else it }
                    _uiState.update { it.copy(videosState = AsyncSectionState.Success(patched), snackbarMessage = "Updated video metadata on YouTube.") }
                    firestoreRepo.logActivity("VIDEO_UPDATE", "Updated video $videoId (${updated.privacyStatus})", LogOutcome.SUCCESS, ch.channelId)
                }.onFailure { err ->
                    showMessage(err.message ?: "Failed to update video.")
                }
        }
    }

    fun validateDirectUrl(url: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(urlValidationState = null) }
            val result = youTubeApi.validateDirectVideoUrl(url)
            _uiState.update { it.copy(urlValidationState = result) }
        }
    }

    fun startUpload(
        contentResolver: ContentResolver,
        localUri: Uri?,
        directUrl: String,
        sourceLabel: String,
        title: String,
        description: String,
        tags: List<String>,
        categoryId: String,
        privacyStatus: String,
        publishAtIso: String?,
        thumbnailBytes: ByteArray? = null,
        thumbnailMime: String = "image/jpeg",
    ) {
        val ch = activeChannel() ?: run {
            showMessage("Connect and select an active channel before uploading.")
            return
        }
        val sourceType = if (localUri != null) UploadSourceType.LOCAL_FILE else UploadSourceType.DIRECT_URL
        viewModelScope.launch {
            val token = resolveChannelTokenOrMarkExpired(ch.channelId) ?: return@launch
            val jobId = firestoreRepo.createUploadJob(
                UploadJob(
                    userId = currentUserId,
                    channelId = ch.channelId,
                    sourceType = sourceType.name,
                    sourceLabel = sourceLabel,
                    title = title,
                    privacyStatus = privacyStatus,
                    status = UploadJobStatus.UPLOADING.name,
                    progressPercent = 2L,
                )
            ).getOrNull()

            _uiState.update { it.copy(isUploadingNow = true, activeUploadProgress = 2) }

            val uploadResult = if (localUri != null) {
                youTubeApi.resumableUploadFromUri(
                    accessToken = token,
                    contentResolver = contentResolver,
                    videoUri = localUri,
                    title = title,
                    description = description,
                    tags = tags,
                    categoryId = categoryId,
                    privacyStatus = privacyStatus,
                    publishAtIso = publishAtIso,
                ) { pct ->
                    _uiState.update { it.copy(activeUploadProgress = pct) }
                }
            } else {
                youTubeApi.resumableUploadFromUrl(
                    accessToken = token,
                    sourceUrl = directUrl,
                    title = title,
                    description = description,
                    tags = tags,
                    categoryId = categoryId,
                    privacyStatus = privacyStatus,
                    publishAtIso = publishAtIso,
                ) { pct ->
                    _uiState.update { it.copy(activeUploadProgress = pct) }
                }
            }

            uploadResult.onSuccess { videoId ->
                if (thumbnailBytes != null && videoId.isNotBlank()) {
                    youTubeApi.uploadThumbnail(token, videoId, thumbnailBytes, thumbnailMime)
                }
                if (jobId != null) {
                    firestoreRepo.updateUploadJob(jobId, UploadJobStatus.COMPLETED.name, 100L, youtubeVideoId = videoId)
                }
                firestoreRepo.logActivity("UPLOAD_VIDEO", "Uploaded '$title' ($videoId)", LogOutcome.SUCCESS, ch.channelId)
                firestoreRepo.addNotification("Upload Complete", "'$title' uploaded to ${ch.title}.", NotificationSeverity.SUCCESS, ch.channelId)
                _uiState.update {
                    it.copy(
                        isUploadingNow = false,
                        activeUploadProgress = 100,
                        snackbarMessage = "Uploaded '$title' (ID: $videoId)",
                    )
                }
                loadVideosForActiveChannel()
            }.onFailure { err ->
                if (jobId != null) {
                    firestoreRepo.updateUploadJob(jobId, UploadJobStatus.FAILED.name, _uiState.value.activeUploadProgress.toLong(), errorMessage = err.message)
                }
                firestoreRepo.logActivity("UPLOAD_VIDEO", "Failed upload '$title': ${err.message}", LogOutcome.FAILED, ch.channelId)
                _uiState.update {
                    it.copy(
                        isUploadingNow = false,
                        snackbarMessage = err.message ?: "Upload failed.",
                    )
                }
            }
        }
    }

    fun loadAnalytics(rangeDays: Int = _uiState.value.analyticsRangeDays, granularity: String = _uiState.value.analyticsGranularity, videoId: String? = _uiState.value.analyticsSelectedVideoId) {
        val ch = activeChannel() ?: run {
            _uiState.update { it.copy(analyticsState = AsyncSectionState.Idle) }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    analyticsState = AsyncSectionState.Loading,
                    analyticsRangeDays = rangeDays,
                    analyticsGranularity = granularity,
                    analyticsSelectedVideoId = videoId,
                )
            }
            val token = resolveChannelTokenOrMarkExpired(ch.channelId) ?: run {
                _uiState.update { it.copy(analyticsState = AsyncSectionState.Error("Reconnect channel OAuth to load Analytics.")) }
                return@launch
            }
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val cal = Calendar.getInstance()
            val endDate = fmt.format(cal.time)
            cal.add(Calendar.DAY_OF_YEAR, -rangeDays)
            val startDate = fmt.format(cal.time)

            youTubeApi.fetchAnalyticsReport(token, ch.channelId, startDate, endDate, granularity, videoId)
                .onSuccess { report ->
                    _uiState.update { it.copy(analyticsState = AsyncSectionState.Success(report)) }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(analyticsState = AsyncSectionState.Error(err.message ?: "YouTube Analytics query failed."))
                    }
                }
        }
    }

    fun generateSeo(topic: String, audience: String, tone: String, competitorNotes: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(seoState = AsyncSectionState.Loading) }
            val ch = activeChannel()
            val chCtx = ch?.let { "${it.title} (${it.customUrl.orEmpty()}) - ${it.subscriberCount} subscribers" }.orEmpty()
            geminiAi.generateSeoMetadata(topic, audience, tone, chCtx, competitorNotes)
                .onSuccess { seo ->
                    _uiState.update { it.copy(seoState = AsyncSectionState.Success(seo)) }
                    firestoreRepo.logActivity("AI_SEO_GENERATE", "Generated SEO package for '$topic'", LogOutcome.SUCCESS, ch?.channelId)
                }.onFailure { err ->
                    _uiState.update { it.copy(seoState = AsyncSectionState.Error(err.message ?: "AI SEO generation failed.")) }
                }
        }
    }

    fun analyzeVideo(titleOrTopic: String, notes: String, format: String, frameBitmap: Bitmap?) {
        viewModelScope.launch {
            _uiState.update { it.copy(videoAnalysisState = AsyncSectionState.Loading) }
            geminiAi.analyzeVideo(titleOrTopic, notes, format, frameBitmap)
                .onSuccess { res ->
                    _uiState.update { it.copy(videoAnalysisState = AsyncSectionState.Success(res)) }
                    firestoreRepo.logActivity("AI_VIDEO_ANALYZE", "Analyzed '$titleOrTopic'", LogOutcome.SUCCESS, activeChannel()?.channelId)
                }.onFailure { err ->
                    _uiState.update { it.copy(videoAnalysisState = AsyncSectionState.Error(err.message ?: "AI Video Analysis failed.")) }
                }
        }
    }

    fun uploadVideoThumbnail(videoId: String, bytes: ByteArray, mimeType: String) {
        val ch = activeChannel() ?: return
        viewModelScope.launch {
            val token = resolveChannelTokenOrMarkExpired(ch.channelId) ?: return@launch
            youTubeApi.uploadThumbnail(token, videoId, bytes, mimeType).onSuccess {
                firestoreRepo.logActivity("THUMBNAIL_UPDATE", "Updated thumbnail for $videoId", LogOutcome.SUCCESS, ch.channelId)
                showMessage("Thumbnail updated on YouTube.")
                loadVideosForActiveChannel()
            }.onFailure { err ->
                showMessage(err.message ?: "Thumbnail upload failed.")
            }
        }
    }

    fun loadPlaylists() {
        val ch = activeChannel() ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(playlistsState = AsyncSectionState.Loading) }
            val token = resolveChannelTokenOrMarkExpired(ch.channelId) ?: run {
                _uiState.update { it.copy(playlistsState = AsyncSectionState.Error("Reconnect channel OAuth to load playlists.")) }
                return@launch
            }
            youTubeApi.fetchPlaylists(token, ch.channelId).onSuccess { list ->
                _uiState.update { it.copy(playlistsState = AsyncSectionState.Success(list)) }
            }.onFailure { err ->
                _uiState.update { it.copy(playlistsState = AsyncSectionState.Error(err.message ?: "Failed to load playlists.")) }
            }
        }
    }

    fun createPlaylist(title: String, description: String, privacy: String) {
        val ch = activeChannel() ?: return
        viewModelScope.launch {
            val token = resolveChannelTokenOrMarkExpired(ch.channelId) ?: return@launch
            youTubeApi.createPlaylist(token, title, description, privacy).onSuccess {
                firestoreRepo.logActivity("PLAYLIST_CREATE", "Created playlist '$title'", LogOutcome.SUCCESS, ch.channelId)
                showMessage("Playlist '$title' created.")
                loadPlaylists()
            }.onFailure { err -> showMessage(err.message ?: "Failed to create playlist.") }
        }
    }

    fun updatePlaylist(playlistId: String, title: String, description: String, privacy: String) {
        val ch = activeChannel() ?: return
        viewModelScope.launch {
            val token = resolveChannelTokenOrMarkExpired(ch.channelId) ?: return@launch
            youTubeApi.updatePlaylist(token, playlistId, title, description, privacy).onSuccess {
                firestoreRepo.logActivity("PLAYLIST_UPDATE", "Updated playlist '$title'", LogOutcome.SUCCESS, ch.channelId)
                showMessage("Playlist updated.")
                loadPlaylists()
            }.onFailure { err -> showMessage(err.message ?: "Failed to update playlist.") }
        }
    }

    fun deletePlaylist(playlistId: String) {
        val ch = activeChannel() ?: return
        viewModelScope.launch {
            val token = resolveChannelTokenOrMarkExpired(ch.channelId) ?: return@launch
            youTubeApi.deletePlaylist(token, playlistId).onSuccess {
                firestoreRepo.logActivity("PLAYLIST_DELETE", "Deleted playlist $playlistId", LogOutcome.SUCCESS, ch.channelId)
                showMessage("Playlist deleted.")
                if (_uiState.value.selectedPlaylistId == playlistId) {
                    _uiState.update { it.copy(selectedPlaylistId = null, playlistItemsState = AsyncSectionState.Idle) }
                }
                loadPlaylists()
            }.onFailure { err -> showMessage(err.message ?: "Failed to delete playlist.") }
        }
    }

    fun loadPlaylistItems(playlistId: String) {
        val ch = activeChannel() ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(selectedPlaylistId = playlistId, playlistItemsState = AsyncSectionState.Loading) }
            val token = resolveChannelTokenOrMarkExpired(ch.channelId) ?: return@launch
            youTubeApi.fetchPlaylistItems(token, playlistId).onSuccess { items ->
                _uiState.update { it.copy(playlistItemsState = AsyncSectionState.Success(items)) }
            }.onFailure { err ->
                _uiState.update { it.copy(playlistItemsState = AsyncSectionState.Error(err.message ?: "Failed to load playlist items.")) }
            }
        }
    }

    fun addVideoToPlaylist(playlistId: String, videoId: String) {
        val ch = activeChannel() ?: return
        viewModelScope.launch {
            val token = resolveChannelTokenOrMarkExpired(ch.channelId) ?: return@launch
            youTubeApi.addVideoToPlaylist(token, playlistId, videoId).onSuccess {
                showMessage("Added video $videoId to playlist.")
                loadPlaylistItems(playlistId)
                loadPlaylists()
            }.onFailure { err -> showMessage(err.message ?: "Failed to add video.") }
        }
    }

    fun movePlaylistItem(item: YouTubePlaylistItem, delta: Int) {
        val ch = activeChannel() ?: return
        val newPos = (item.position + delta).coerceAtLeast(0)
        viewModelScope.launch {
            val token = resolveChannelTokenOrMarkExpired(ch.channelId) ?: return@launch
            youTubeApi.reorderPlaylistItem(token, item.id, item.playlistId, item.videoId, newPos).onSuccess {
                loadPlaylistItems(item.playlistId)
            }.onFailure { err -> showMessage(err.message ?: "Reorder failed.") }
        }
    }

    fun removePlaylistItem(playlistId: String, itemId: String) {
        val ch = activeChannel() ?: return
        viewModelScope.launch {
            val token = resolveChannelTokenOrMarkExpired(ch.channelId) ?: return@launch
            youTubeApi.removePlaylistItem(token, itemId).onSuccess {
                showMessage("Removed video from playlist.")
                loadPlaylistItems(playlistId)
                loadPlaylists()
            }.onFailure { err -> showMessage(err.message ?: "Remove failed.") }
        }
    }

    fun loadComments(searchTerms: String? = null) {
        val ch = activeChannel() ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(commentsState = AsyncSectionState.Loading) }
            val token = resolveChannelTokenOrMarkExpired(ch.channelId) ?: run {
                _uiState.update { it.copy(commentsState = AsyncSectionState.Error("Reconnect channel OAuth to load comments.")) }
                return@launch
            }
            youTubeApi.fetchComments(token, ch.channelId, searchTerms).onSuccess { page ->
                _uiState.update { it.copy(commentsState = AsyncSectionState.Success(page.comments), commentsNextPageToken = page.nextPageToken) }
            }.onFailure { err ->
                _uiState.update { it.copy(commentsState = AsyncSectionState.Error(err.message ?: "Failed to load comments.")) }
            }
        }
    }

    fun replyToComment(parentCommentId: String, replyText: String) {
        val ch = activeChannel() ?: return
        viewModelScope.launch {
            val token = resolveChannelTokenOrMarkExpired(ch.channelId) ?: return@launch
            youTubeApi.replyToComment(token, parentCommentId, replyText).onSuccess {
                firestoreRepo.logActivity("COMMENT_REPLY", "Replied to comment $parentCommentId", LogOutcome.SUCCESS, ch.channelId)
                showMessage("Reply posted.")
                loadComments()
            }.onFailure { err -> showMessage(err.message ?: "Reply failed.") }
        }
    }

    fun moderateComment(commentId: String, status: String) {
        val ch = activeChannel() ?: return
        viewModelScope.launch {
            val token = resolveChannelTokenOrMarkExpired(ch.channelId) ?: return@launch
            youTubeApi.setCommentModerationStatus(token, commentId, status).onSuccess {
                firestoreRepo.logActivity("COMMENT_MODERATE", "Set comment $commentId to $status", LogOutcome.SUCCESS, ch.channelId)
                showMessage("Comment status updated ($status).")
                loadComments()
            }.onFailure { err -> showMessage(err.message ?: "Moderation failed.") }
        }
    }

    fun markCommentSpam(commentId: String) {
        val ch = activeChannel() ?: return
        viewModelScope.launch {
            val token = resolveChannelTokenOrMarkExpired(ch.channelId) ?: return@launch
            youTubeApi.markCommentAsSpam(token, commentId).onSuccess {
                firestoreRepo.logActivity("COMMENT_SPAM", "Marked comment $commentId as spam", LogOutcome.SUCCESS, ch.channelId)
                showMessage("Comment flagged as spam.")
                loadComments()
            }.onFailure { err -> showMessage(err.message ?: "Failed to mark spam.") }
        }
    }

    fun deleteComment(commentId: String) {
        val ch = activeChannel() ?: return
        viewModelScope.launch {
            val token = resolveChannelTokenOrMarkExpired(ch.channelId) ?: return@launch
            youTubeApi.deleteComment(token, commentId).onSuccess {
                firestoreRepo.logActivity("COMMENT_DELETE", "Deleted comment $commentId", LogOutcome.SUCCESS, ch.channelId)
                showMessage("Comment deleted.")
                loadComments()
            }.onFailure { err -> showMessage(err.message ?: "Failed to delete comment.") }
        }
    }

    fun searchPublicChannels(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(researchState = AsyncSectionState.Loading) }
            val ch = activeChannel()
            val token = ch?.let { oAuthManager.getValidAccessToken(currentUserId, it.channelId).getOrNull() }
            val apiKey = vault.resolveYouTubeApiKey(currentUserId).takeIf { it.isNotBlank() }
            youTubeApi.searchPublicChannels(query, token, apiKey).onSuccess { list ->
                val enriched = list.take(5).map { profile ->
                    val recent = youTubeApi.fetchPublicChannelRecentVideos(profile.channelId, token, apiKey).getOrDefault(emptyList())
                    profile.copy(recentVideos = recent)
                } + list.drop(5)
                _uiState.update { it.copy(researchState = AsyncSectionState.Success(enriched)) }
            }.onFailure { err ->
                _uiState.update { it.copy(researchState = AsyncSectionState.Error(err.message ?: "Public channel search failed.")) }
            }
        }
    }

    fun setComparisonSlot(channel: PublicChannelProfile, slotA: Boolean) {
        _uiState.update {
            if (slotA) it.copy(comparedChannelA = channel) else it.copy(comparedChannelB = channel)
        }
    }

    fun connectMcpServer(serverUrl: String, headerName: String, headerValue: String) {
        vault.saveMcpConfig(currentUserId, com.example.core.McpStoredConfig(serverUrl, headerName, headerValue))
        _uiState.update {
            it.copy(
                mcpServerUrl = serverUrl,
                mcpAuthHeaderName = headerName,
                mcpAuthHeaderValue = headerValue,
                mcpToolsState = AsyncSectionState.Loading,
            )
        }
        viewModelScope.launch {
            mcpClient.connectAndListTools(serverUrl, headerName, headerValue).onSuccess { res ->
                firestoreRepo.logActivity("MCP_CONNECT", "Connected to ${res.serverName} (${res.tools.size} tools)", LogOutcome.SUCCESS)
                _uiState.update {
                    it.copy(
                        mcpConnectedServerName = "${res.serverName} (${res.protocolVersion})",
                        mcpToolsState = AsyncSectionState.Success(res.tools),
                        snackbarMessage = "Connected to ${res.serverName}. Discovered ${res.tools.size} tool(s).",
                    )
                }
            }.onFailure { err ->
                firestoreRepo.logActivity("MCP_CONNECT", "MCP failed: ${err.message}", LogOutcome.FAILED)
                _uiState.update {
                    it.copy(
                        mcpConnectedServerName = null,
                        mcpToolsState = AsyncSectionState.Error(err.message ?: "MCP connection failed."),
                    )
                }
            }
        }
    }

    fun executeMcpTool(toolName: String, argumentsJson: String) {
        val state = _uiState.value
        viewModelScope.launch {
            val timestamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
            mcpClient.callTool(
                serverUrl = state.mcpServerUrl,
                authHeaderName = state.mcpAuthHeaderName,
                authHeaderValue = state.mcpAuthHeaderValue,
                toolName = toolName,
                argumentsJson = argumentsJson,
            ).onSuccess { output ->
                val record = McpExecutionRecord(
                    id = System.currentTimeMillis().toString(),
                    toolName = toolName,
                    argumentsJson = argumentsJson,
                    outputText = output,
                    success = true,
                    timestampLabel = timestamp,
                )
                firestoreRepo.logActivity("MCP_TOOL_CALL", "Executed $toolName", LogOutcome.SUCCESS)
                _uiState.update { it.copy(mcpHistory = listOf(record) + it.mcpHistory) }
            }.onFailure { err ->
                val record = McpExecutionRecord(
                    id = System.currentTimeMillis().toString(),
                    toolName = toolName,
                    argumentsJson = argumentsJson,
                    outputText = err.message ?: "Execution failed.",
                    success = false,
                    timestampLabel = timestamp,
                )
                firestoreRepo.logActivity("MCP_TOOL_CALL", "Tool $toolName failed: ${err.message}", LogOutcome.FAILED)
                _uiState.update { it.copy(mcpHistory = listOf(record) + it.mcpHistory) }
            }
        }
    }

    fun markNotificationRead(notifId: String) {
        viewModelScope.launch { firestoreRepo.markNotificationRead(notifId) }
    }

    fun deleteNotification(notifId: String) {
        viewModelScope.launch { firestoreRepo.deleteNotification(notifId) }
    }

    fun updateThemePreferences(darkTheme: Boolean? = null, reducedMotion: Boolean? = null, compactMetrics: Boolean? = null) {
        viewModelScope.launch {
            firestoreRepo.updatePreferences(darkTheme = darkTheme, reducedMotion = reducedMotion, compactMetrics = compactMetrics)
        }
    }

    private suspend fun resolveChannelTokenOrMarkExpired(channelId: String): String? {
        return oAuthManager.getValidAccessToken(currentUserId, channelId).getOrElse { err ->
            firestoreRepo.updateChannelStatus(channelId, ChannelConnectionStatus.TOKEN_EXPIRED)
            showMessage(err.message ?: "Channel token expired.")
            null
        }
    }

    private fun clearChannelScopedCaches() {
        _uiState.update {
            it.copy(
                videosState = AsyncSectionState.Idle,
                videosNextPageToken = null,
                analyticsState = AsyncSectionState.Idle,
                analyticsSelectedVideoId = null,
                playlistsState = AsyncSectionState.Idle,
                playlistItemsState = AsyncSectionState.Idle,
                selectedPlaylistId = null,
                commentsState = AsyncSectionState.Idle,
                commentsNextPageToken = null,
            )
        }
    }

    private fun unwrapFirestoreError(error: Throwable, section: String) {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsError == null && error is CancellationException) throw error
        Log.w("StudioVM", "Firestore stream error in $section", fsError ?: error)
    }
}
