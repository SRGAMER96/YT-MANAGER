package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ChannelConnectionStatus {
    CONNECTED,
    TOKEN_EXPIRED,
    DISCONNECTED;

    companion object {
        fun fromRaw(raw: String?): ChannelConnectionStatus =
            entries.firstOrNull { it.name == raw } ?: DISCONNECTED
    }
}

enum class UploadSourceType {
    LOCAL_FILE,
    DIRECT_URL;

    companion object {
        fun fromRaw(raw: String?): UploadSourceType =
            entries.firstOrNull { it.name == raw } ?: LOCAL_FILE
    }
}

enum class UploadJobStatus {
    QUEUED,
    UPLOADING,
    COMPLETED,
    FAILED;

    companion object {
        fun fromRaw(raw: String?): UploadJobStatus =
            entries.firstOrNull { it.name == raw } ?: FAILED
    }
}

enum class NotificationSeverity {
    INFO,
    SUCCESS,
    WARNING,
    ERROR;

    companion object {
        fun fromRaw(raw: String?): NotificationSeverity =
            entries.firstOrNull { it.name == raw } ?: INFO
    }
}

enum class LogOutcome {
    SUCCESS,
    FAILED,
    CANCELLED;

    companion object {
        fun fromRaw(raw: String?): LogOutcome =
            entries.firstOrNull { it.name == raw } ?: FAILED
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val photoUrl: String? = null,
    val activeChannelId: String? = null,
    val defaultChannelId: String? = null,
    val darkTheme: Boolean = true,
    val reducedMotion: Boolean = false,
    val compactMetrics: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "displayName" to displayName.take(100).ifBlank { "Creator" },
        "email" to email?.take(160),
        "photoUrl" to photoUrl?.take(500),
        "activeChannelId" to activeChannelId?.take(128),
        "defaultChannelId" to defaultChannelId?.take(128),
        "darkTheme" to darkTheme,
        "reducedMotion" to reducedMotion,
        "compactMetrics" to compactMetrics,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    ).filterValues { it != null } as Map<String, Any>
}

@Keep
@IgnoreExtraProperties
data class ConnectedChannel(
    @DocumentId val id: String = "",
    val userId: String = "",
    val channelId: String = "",
    val title: String = "",
    val customUrl: String? = null,
    val description: String? = null,
    val thumbnailUrl: String? = null,
    val googleAccountEmail: String? = null,
    val connectionStatus: String = ChannelConnectionStatus.CONNECTED.name,
    val defaultChannel: Boolean = false,
    val subscriberCount: Long = 0L,
    val viewCount: Long = 0L,
    val videoCount: Long = 0L,
    val hiddenSubscriberCount: Boolean = false,
    @ServerTimestamp val lastSyncedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val statusEnum: ChannelConnectionStatus
        get() = ChannelConnectionStatus.fromRaw(connectionStatus)

    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "channelId" to channelId,
        "title" to title.take(120).ifBlank { "YouTube Channel" },
        "customUrl" to customUrl?.take(120),
        "description" to description?.take(5000),
        "thumbnailUrl" to thumbnailUrl?.take(500),
        "googleAccountEmail" to googleAccountEmail?.take(160),
        "connectionStatus" to connectionStatus,
        "defaultChannel" to defaultChannel,
        "subscriberCount" to subscriberCount.coerceAtLeast(0L),
        "viewCount" to viewCount.coerceAtLeast(0L),
        "videoCount" to videoCount.coerceAtLeast(0L),
        "hiddenSubscriberCount" to hiddenSubscriberCount,
        "lastSyncedAt" to FieldValue.serverTimestamp(),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    ).filterValues { it != null } as Map<String, Any>
}

@Keep
@IgnoreExtraProperties
data class UploadJob(
    @DocumentId val id: String = "",
    val userId: String = "",
    val channelId: String = "",
    val sourceType: String = UploadSourceType.LOCAL_FILE.name,
    val sourceLabel: String = "",
    val title: String = "",
    val privacyStatus: String = "private",
    val status: String = UploadJobStatus.QUEUED.name,
    val progressPercent: Long = 0L,
    val youtubeVideoId: String? = null,
    val errorMessage: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val statusEnum: UploadJobStatus
        get() = UploadJobStatus.fromRaw(status)

    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "channelId" to channelId,
        "sourceType" to sourceType,
        "sourceLabel" to sourceLabel.take(300).ifBlank { "video.mp4" },
        "title" to title.take(120).ifBlank { "Untitled Video" },
        "privacyStatus" to privacyStatus,
        "status" to status,
        "progressPercent" to progressPercent.coerceIn(0L, 100L),
        "youtubeVideoId" to youtubeVideoId?.take(64),
        "errorMessage" to errorMessage?.take(500),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    ).filterValues { it != null } as Map<String, Any>
}

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val channelId: String? = null,
    val severity: String = NotificationSeverity.INFO.name,
    val title: String = "",
    val message: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val severityEnum: NotificationSeverity
        get() = NotificationSeverity.fromRaw(severity)

    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "channelId" to channelId?.take(128),
        "severity" to severity,
        "title" to title.take(120).ifBlank { "Studio Alert" },
        "message" to message.take(500).ifBlank { "Update available." },
        "read" to read,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    ).filterValues { it != null } as Map<String, Any>
}

@Keep
@IgnoreExtraProperties
data class ActivityLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val channelId: String? = null,
    val action: String = "",
    val summary: String = "",
    val outcome: String = LogOutcome.SUCCESS.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    val outcomeEnum: LogOutcome
        get() = LogOutcome.fromRaw(outcome)

    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "channelId" to channelId?.take(128),
        "action" to action.take(64).ifBlank { "ACTION" },
        "summary" to summary.take(300).ifBlank { "Completed" },
        "outcome" to outcome,
        "createdAt" to FieldValue.serverTimestamp(),
    ).filterValues { it != null } as Map<String, Any>
}
