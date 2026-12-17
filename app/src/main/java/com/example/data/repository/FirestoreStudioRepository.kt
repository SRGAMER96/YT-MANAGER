package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.ActivityLog
import com.example.data.model.AppNotification
import com.example.data.model.ChannelConnectionStatus
import com.example.data.model.ConnectedChannel
import com.example.data.model.LogOutcome
import com.example.data.model.NotificationSeverity
import com.example.data.model.UploadJob
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreStudioRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun safeDocId(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
        return cleaned.ifBlank { "doc_${System.currentTimeMillis()}" }
    }

    suspend fun ensureUserProfile(
        displayName: String,
        email: String?,
        photoUrl: String?,
    ): Result<Unit> {
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            docPath = ref.path
            val snap = ref.get().await()
            if (!snap.exists()) {
                val profile = UserProfile(
                    userId = uid,
                    displayName = displayName.take(100).ifBlank { "Creator" },
                    email = email?.take(160),
                    photoUrl = photoUrl?.take(500),
                    darkTheme = true,
                    reducedMotion = false,
                    compactMetrics = false,
                )
                ref.set(profile.toCreateMap()).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to displayName.take(100).ifBlank { "Creator" },
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (!email.isNullOrBlank()) updates["email"] = email.take(160)
                if (!photoUrl.isNullOrBlank()) updates["photoUrl"] = photoUrl.take(500)
                ref.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeUserProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val ref = db.collection("users").document(uid)
        emitAll(
            ref.snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.GET, ref.path, uid)
                    throw error
                }
        )
    }

    suspend fun updatePreferences(
        darkTheme: Boolean? = null,
        reducedMotion: Boolean? = null,
        compactMetrics: Boolean? = null,
        activeChannelId: String? = null,
        defaultChannelId: String? = null,
    ): Result<Unit> {
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            docPath = ref.path
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (darkTheme != null) updates["darkTheme"] = darkTheme
            if (reducedMotion != null) updates["reducedMotion"] = reducedMotion
            if (compactMetrics != null) updates["compactMetrics"] = compactMetrics
            if (activeChannelId != null) updates["activeChannelId"] = activeChannelId.take(128)
            if (defaultChannelId != null) updates["defaultChannelId"] = defaultChannelId.take(128)
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    fun observeChannels(): Flow<List<ConnectedChannel>> = flow {
        val uid = requireUserId()
        val col = db.collection("users").document(uid).collection("channels")
        emitAll(
            col.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ConnectedChannel::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareByDescending<ConnectedChannel> { it.defaultChannel }.thenBy { it.title.lowercase() })
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, col.path, uid)
                    throw error
                }
        )
    }

    suspend fun upsertChannel(channel: ConnectedChannel): Result<Unit> {
        var docPath = "users/unauthenticated/channels"
        return try {
            val uid = requireUserId()
            val cid = safeDocId(channel.channelId)
            val ref = db.collection("users").document(uid).collection("channels").document(cid)
            docPath = ref.path
            val snap = ref.get().await()
            if (!snap.exists()) {
                val model = channel.copy(userId = uid, channelId = cid)
                ref.set(model.toCreateMap()).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "title" to channel.title.take(120).ifBlank { "YouTube Channel" },
                    "connectionStatus" to channel.connectionStatus,
                    "defaultChannel" to channel.defaultChannel,
                    "subscriberCount" to channel.subscriberCount.coerceAtLeast(0L),
                    "viewCount" to channel.viewCount.coerceAtLeast(0L),
                    "videoCount" to channel.videoCount.coerceAtLeast(0L),
                    "hiddenSubscriberCount" to channel.hiddenSubscriberCount,
                    "lastSyncedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                channel.customUrl?.take(120)?.let { updates["customUrl"] = it }
                channel.description?.take(5000)?.let { updates["description"] = it }
                channel.thumbnailUrl?.take(500)?.let { updates["thumbnailUrl"] = it }
                channel.googleAccountEmail?.take(160)?.let { updates["googleAccountEmail"] = it }
                ref.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateChannelStatus(channelId: String, status: ChannelConnectionStatus): Result<Unit> {
        var docPath = "users/unauthenticated/channels/$channelId"
        return try {
            val uid = requireUserId()
            val cid = safeDocId(channelId)
            val ref = db.collection("users").document(uid).collection("channels").document(cid)
            docPath = ref.path
            ref.update(
                mapOf(
                    "connectionStatus" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setDefaultChannel(targetChannelId: String, allChannelIds: List<String>): Result<Unit> {
        var docPath = "users/unauthenticated/channels"
        return try {
            val uid = requireUserId()
            val targetId = safeDocId(targetChannelId)
            val batch = db.batch()
            val userRef = db.collection("users").document(uid)
            docPath = userRef.path
            batch.update(
                userRef,
                mapOf(
                    "defaultChannelId" to targetId,
                    "activeChannelId" to targetId,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            allChannelIds.forEach { rawId ->
                val cid = safeDocId(rawId)
                val chRef = userRef.collection("channels").document(cid)
                batch.update(
                    chRef,
                    mapOf(
                        "defaultChannel" to (cid == targetId),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeChannel(channelId: String): Result<Unit> {
        var docPath = "users/unauthenticated/channels/$channelId"
        return try {
            val uid = requireUserId()
            val cid = safeDocId(channelId)
            val ref = db.collection("users").document(uid).collection("channels").document(cid)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeUploadJobs(): Flow<List<UploadJob>> = flow {
        val uid = requireUserId()
        val col = db.collection("users").document(uid).collection("uploadJobs")
        emitAll(
            col.orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(UploadJob::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, col.path, uid)
                    throw error
                }
        )
    }

    suspend fun createUploadJob(job: UploadJob): Result<String> {
        var docPath = "users/unauthenticated/uploadJobs"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("uploadJobs").document()
            docPath = docRef.path
            docRef.set(job.copy(userId = uid).toCreateMap()).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateUploadJob(
        jobId: String,
        status: String,
        progressPercent: Long,
        youtubeVideoId: String? = null,
        errorMessage: String? = null,
    ): Result<Unit> {
        var docPath = "users/unauthenticated/uploadJobs/$jobId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("uploadJobs").document(safeDocId(jobId))
            docPath = ref.path
            val updates = mutableMapOf<String, Any>(
                "status" to status,
                "progressPercent" to progressPercent.coerceIn(0L, 100L),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            youtubeVideoId?.take(64)?.let { updates["youtubeVideoId"] = it }
            errorMessage?.take(500)?.let { updates["errorMessage"] = it }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    fun observeNotifications(): Flow<List<AppNotification>> = flow {
        val uid = requireUserId()
        val col = db.collection("users").document(uid).collection("notifications")
        emitAll(
            col.orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, col.path, uid)
                    throw error
                }
        )
    }

    suspend fun addNotification(
        title: String,
        message: String,
        severity: NotificationSeverity = NotificationSeverity.INFO,
        channelId: String? = null,
    ): Result<Unit> {
        var docPath = "users/unauthenticated/notifications"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("notifications").document()
            docPath = ref.path
            val model = AppNotification(
                userId = uid,
                channelId = channelId?.take(128),
                severity = severity.name,
                title = title.take(120),
                message = message.take(500),
                read = false,
            )
            ref.set(model.toCreateMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notifId: String): Result<Unit> {
        var docPath = "users/unauthenticated/notifications/$notifId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("notifications").document(safeDocId(notifId))
            docPath = ref.path
            ref.update(
                mapOf(
                    "read" to true,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteNotification(notifId: String): Result<Unit> {
        var docPath = "users/unauthenticated/notifications/$notifId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("notifications").document(safeDocId(notifId))
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeActivityLogs(): Flow<List<ActivityLog>> = flow {
        val uid = requireUserId()
        val col = db.collection("users").document(uid).collection("activityLogs")
        emitAll(
            col.orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ActivityLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, col.path, uid)
                    throw error
                }
        )
    }

    suspend fun logActivity(
        action: String,
        summary: String,
        outcome: LogOutcome = LogOutcome.SUCCESS,
        channelId: String? = null,
    ): Result<Unit> {
        var docPath = "users/unauthenticated/activityLogs"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("activityLogs").document()
            docPath = ref.path
            val model = ActivityLog(
                userId = uid,
                channelId = channelId?.take(128),
                action = action.take(64),
                summary = summary.take(300),
                outcome = outcome.name,
            )
            ref.set(model.toCreateMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    private fun unwrapAndLog(error: Throwable, op: OperationType, path: String, expectedUid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}
