package com.example.data.remote

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import com.example.data.model.AnalyticsBreakdownRow
import com.example.data.model.AnalyticsReport
import com.example.data.model.AnalyticsTimePoint
import com.example.data.model.ChannelConnectionStatus
import com.example.data.model.ConnectedChannel
import com.example.data.model.PublicChannelProfile
import com.example.data.model.YouTubeCommentThread
import com.example.data.model.YouTubePlaylist
import com.example.data.model.YouTubePlaylistItem
import com.example.data.model.YouTubeVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class VideoPageResult(
    val videos: List<YouTubeVideo>,
    val nextPageToken: String?,
)

data class CommentPageResult(
    val comments: List<YouTubeCommentThread>,
    val nextPageToken: String?,
)

data class DirectVideoUrlValidation(
    val valid: Boolean,
    val contentType: String,
    val contentLengthBytes: Long,
    val message: String,
)

class YouTubeApiService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    private fun authGet(url: String, accessToken: String?, apiKey: String? = null): Result<JSONObject> {
        val builder = Request.Builder().url(
            if (accessToken == null && !apiKey.isNullOrBlank()) {
                url.toHttpUrl().newBuilder().addQueryParameter("key", apiKey).build().toString()
            } else {
                url
            }
        )
        if (!accessToken.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $accessToken")
        }
        return executeJson(builder.get().build())
    }

    private fun executeJson(request: Request): Result<JSONObject> {
        return try {
            client.newCall(request).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val parsedMsg = extractGoogleApiError(raw, res.code)
                    return Result.failure(IllegalStateException(parsedMsg))
                }
                if (raw.isBlank()) Result.success(JSONObject()) else Result.success(JSONObject(raw))
            }
        } catch (e: Exception) {
            Log.e(TAG, "YouTube API request error", e)
            Result.failure(e)
        }
    }

    private fun extractGoogleApiError(rawBody: String, statusCode: Int): String {
        return try {
            val err = JSONObject(rawBody).optJSONObject("error")
            val msg = err?.optString("message").orEmpty()
            val reason = err?.optJSONArray("errors")?.optJSONObject(0)?.optString("reason").orEmpty()
            when {
                msg.isNotBlank() && reason.isNotBlank() -> "YouTube API ($statusCode · $reason): $msg"
                msg.isNotBlank() -> "YouTube API ($statusCode): $msg"
                else -> "YouTube API error ($statusCode)"
            }
        } catch (_: Exception) {
            "YouTube API error ($statusCode)"
        }
    }

    suspend fun fetchOwnedChannels(accessToken: String): Result<List<ConnectedChannel>> = withContext(Dispatchers.IO) {
        val url = "$YT_BASE/channels?part=snippet,statistics&mine=true&maxResults=50"
        authGet(url, accessToken).map { json ->
            val items = json.optJSONArray("items") ?: JSONArray()
            (0 until items.length()).map { idx ->
                val obj = items.getJSONObject(idx)
                val id = obj.getString("id")
                val snippet = obj.optJSONObject("snippet") ?: JSONObject()
                val stats = obj.optJSONObject("statistics") ?: JSONObject()
                val thumb = snippet.optJSONObject("thumbnails")?.optJSONObject("high")?.optString("url")
                    ?: snippet.optJSONObject("thumbnails")?.optJSONObject("default")?.optString("url")
                ConnectedChannel(
                    channelId = id,
                    title = snippet.optString("title", "YouTube Channel"),
                    customUrl = snippet.optString("customUrl").takeIf { it.isNotBlank() },
                    description = snippet.optString("description").takeIf { it.isNotBlank() },
                    thumbnailUrl = thumb?.takeIf { it.isNotBlank() },
                    connectionStatus = ChannelConnectionStatus.CONNECTED.name,
                    subscriberCount = stats.optString("subscriberCount", "0").toLongOrNull() ?: 0L,
                    viewCount = stats.optString("viewCount", "0").toLongOrNull() ?: 0L,
                    videoCount = stats.optString("videoCount", "0").toLongOrNull() ?: 0L,
                    hiddenSubscriberCount = stats.optBoolean("hiddenSubscriberCount", false),
                )
            }
        }
    }

    suspend fun fetchChannelVideos(
        accessToken: String,
        channelId: String,
        pageToken: String? = null,
        maxResults: Int = 20,
    ): Result<VideoPageResult> = withContext(Dispatchers.IO) {
        val chUrl = "$YT_BASE/channels?part=contentDetails&id=$channelId"
        val chRes = authGet(chUrl, accessToken).getOrElse { return@withContext Result.failure(it) }
        val chItems = chRes.optJSONArray("items") ?: JSONArray()
        if (chItems.length() == 0) {
            return@withContext Result.failure(IllegalStateException("Channel $channelId not found or not accessible."))
        }
        val uploadsPlaylistId = chItems.getJSONObject(0)
            .optJSONObject("contentDetails")
            ?.optJSONObject("relatedPlaylists")
            ?.optString("uploads")
            .orEmpty()
        if (uploadsPlaylistId.isBlank()) {
            return@withContext Result.success(VideoPageResult(emptyList(), null))
        }

        val plUrlBuilder = "$YT_BASE/playlistItems".toHttpUrl().newBuilder()
            .addQueryParameter("part", "contentDetails")
            .addQueryParameter("playlistId", uploadsPlaylistId)
            .addQueryParameter("maxResults", maxResults.toString())
        if (!pageToken.isNullOrBlank()) {
            plUrlBuilder.addQueryParameter("pageToken", pageToken)
        }
        val plRes = authGet(plUrlBuilder.build().toString(), accessToken).getOrElse {
            return@withContext Result.failure(it)
        }
        val nextToken = plRes.optString("nextPageToken").takeIf { it.isNotBlank() }
        val plItems = plRes.optJSONArray("items") ?: JSONArray()
        val videoIds = (0 until plItems.length()).mapNotNull { i ->
            plItems.getJSONObject(i).optJSONObject("contentDetails")?.optString("videoId")?.takeIf { it.isNotBlank() }
        }
        if (videoIds.isEmpty()) {
            return@withContext Result.success(VideoPageResult(emptyList(), nextToken))
        }

        val videosUrl = "$YT_BASE/videos".toHttpUrl().newBuilder()
            .addQueryParameter("part", "snippet,statistics,status,contentDetails")
            .addQueryParameter("id", videoIds.joinToString(","))
            .build().toString()

        authGet(videosUrl, accessToken).map { vidJson ->
            VideoPageResult(parseVideos(vidJson, channelId), nextToken)
        }
    }

    suspend fun updateVideoMetadata(
        accessToken: String,
        videoId: String,
        title: String,
        description: String,
        tags: List<String>,
        categoryId: String,
        privacyStatus: String,
    ): Result<YouTubeVideo> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("id", videoId)
            put("snippet", JSONObject().apply {
                put("title", title.take(100))
                put("description", description.take(5000))
                put("categoryId", categoryId.ifBlank { "22" })
                put("tags", JSONArray(tags.filter { it.isNotBlank() }.take(30)))
            })
            put("status", JSONObject().apply {
                put("privacyStatus", privacyStatus)
            })
        }
        val req = Request.Builder()
            .url("$YT_BASE/videos?part=snippet,status")
            .header("Authorization", "Bearer $accessToken")
            .put(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        executeJson(req).map { json ->
            val obj = json
            val snippet = obj.optJSONObject("snippet") ?: JSONObject()
            val status = obj.optJSONObject("status") ?: JSONObject()
            val tagsArr = snippet.optJSONArray("tags") ?: JSONArray()
            val parsedTags = (0 until tagsArr.length()).map { tagsArr.getString(it) }
            YouTubeVideo(
                id = obj.optString("id", videoId),
                channelId = snippet.optString("channelId", ""),
                title = snippet.optString("title", title),
                description = snippet.optString("description", description),
                thumbnailUrl = snippet.optJSONObject("thumbnails")?.optJSONObject("high")?.optString("url").orEmpty(),
                publishedAt = snippet.optString("publishedAt", ""),
                privacyStatus = status.optString("privacyStatus", privacyStatus),
                durationIso = "",
                categoryId = snippet.optString("categoryId", categoryId),
                tags = parsedTags,
                viewCount = 0L,
                likeCount = 0L,
                commentCount = 0L,
            )
        }
    }

    suspend fun uploadThumbnail(
        accessToken: String,
        videoId: String,
        imageBytes: ByteArray,
        mimeType: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        val url = "$YT_UPLOAD_BASE/thumbnails/set?videoId=${URLEncoder.encode(videoId, "UTF-8")}"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .post(imageBytes.toRequestBody(mimeType.toMediaType()))
            .build()

        executeJson(req).map { json ->
            val items = json.optJSONArray("items") ?: JSONArray()
            if (items.length() > 0) {
                items.getJSONObject(0).optJSONObject("high")?.optString("url")
                    ?: items.getJSONObject(0).optJSONObject("default")?.optString("url").orEmpty()
            } else {
                ""
            }
        }
    }

    suspend fun validateDirectVideoUrl(url: String): DirectVideoUrlValidation = withContext(Dispatchers.IO) {
        val parsed = runCatching { url.toHttpUrl() }.getOrNull()
            ?: return@withContext DirectVideoUrlValidation(false, "", 0L, "Enter a valid http(s) direct video URL.")
        if (parsed.scheme != "https" && parsed.scheme != "http") {
            return@withContext DirectVideoUrlValidation(false, "", 0L, "Only HTTP/HTTPS direct download URLs are supported.")
        }
        try {
            val headReq = Request.Builder().url(parsed).head().build()
            client.newCall(headReq).execute().use { res ->
                if (!res.isSuccessful) {
                    return@withContext DirectVideoUrlValidation(
                        false,
                        "",
                        0L,
                        "Source URL returned HTTP ${res.code}. Ensure the URL points directly to a downloadable video file."
                    )
                }
                val contentType = res.header("Content-Type").orEmpty().lowercase()
                val contentLength = res.header("Content-Length")?.toLongOrNull() ?: -1L
                val looksLikeVideo = contentType.startsWith("video/") ||
                    contentType.contains("octet-stream") ||
                    parsed.encodedPath.endsWith(".mp4", ignoreCase = true) ||
                    parsed.encodedPath.endsWith(".mov", ignoreCase = true) ||
                    parsed.encodedPath.endsWith(".webm", ignoreCase = true)
                if (!looksLikeVideo) {
                    return@withContext DirectVideoUrlValidation(
                        false,
                        contentType,
                        contentLength,
                        "URL returned '$contentType', not a direct video stream."
                    )
                }
                DirectVideoUrlValidation(
                    valid = true,
                    contentType = contentType.ifBlank { "video/mp4" },
                    contentLengthBytes = contentLength.coerceAtLeast(0L),
                    message = "Verified direct video source (${contentType.ifBlank { "video" }})."
                )
            }
        } catch (e: Exception) {
            DirectVideoUrlValidation(false, "", 0L, "URL validation failed: ${e.localizedMessage ?: "Network error"}")
        }
    }

    suspend fun resumableUploadFromUri(
        accessToken: String,
        contentResolver: ContentResolver,
        videoUri: Uri,
        title: String,
        description: String,
        tags: List<String>,
        categoryId: String,
        privacyStatus: String,
        publishAtIso: String?,
        onProgress: (Int) -> Unit,
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val mimeType = contentResolver.getType(videoUri) ?: "video/mp4"
            val sizeBytes = contentResolver.openAssetFileDescriptor(videoUri, "r")?.use { it.length } ?: -1L
            val sessionUrl = initiateResumableSession(
                accessToken = accessToken,
                title = title,
                description = description,
                tags = tags,
                categoryId = categoryId,
                privacyStatus = privacyStatus,
                publishAtIso = publishAtIso,
                mimeType = mimeType,
                contentLength = sizeBytes,
            ).getOrElse { return@withContext Result.failure(it) }

            val streamBody = object : RequestBody() {
                override fun contentType() = mimeType.toMediaType()
                override fun contentLength(): Long = sizeBytes
                override fun writeTo(sink: BufferedSink) {
                    contentResolver.openInputStream(videoUri)?.use { input ->
                        streamWithProgress(input, sizeBytes, sink, onProgress)
                    } ?: throw IllegalStateException("Unable to open selected video file.")
                }
            }

            uploadToSessionUrl(sessionUrl, accessToken, streamBody, onProgress)
        } catch (e: Exception) {
            Log.e(TAG, "Local file resumable upload failed", e)
            Result.failure(e)
        }
    }

    suspend fun resumableUploadFromUrl(
        accessToken: String,
        sourceUrl: String,
        title: String,
        description: String,
        tags: List<String>,
        categoryId: String,
        privacyStatus: String,
        publishAtIso: String?,
        onProgress: (Int) -> Unit,
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val validation = validateDirectVideoUrl(sourceUrl)
            if (!validation.valid) {
                return@withContext Result.failure(IllegalStateException(validation.message))
            }

            val downloadReq = Request.Builder().url(sourceUrl).get().build()
            client.newCall(downloadReq).execute().use { downloadRes ->
                if (!downloadRes.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Download failed: HTTP ${downloadRes.code}"))
                }
                val body = downloadRes.body
                    ?: return@withContext Result.failure(IllegalStateException("Empty video response from URL."))
                val contentLength = body.contentLength()
                val mime = validation.contentType.ifBlank { "video/mp4" }

                val sessionUrl = initiateResumableSession(
                    accessToken = accessToken,
                    title = title,
                    description = description,
                    tags = tags,
                    categoryId = categoryId,
                    privacyStatus = privacyStatus,
                    publishAtIso = publishAtIso,
                    mimeType = mime,
                    contentLength = contentLength,
                ).getOrElse { return@withContext Result.failure(it) }

                val streamBody = object : RequestBody() {
                    override fun contentType() = mime.toMediaType()
                    override fun contentLength(): Long = contentLength
                    override fun writeTo(sink: BufferedSink) {
                        body.byteStream().use { input ->
                            streamWithProgress(input, contentLength, sink, onProgress)
                        }
                    }
                }
                uploadToSessionUrl(sessionUrl, accessToken, streamBody, onProgress)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Direct URL resumable upload failed", e)
            Result.failure(e)
        }
    }

    private fun initiateResumableSession(
        accessToken: String,
        title: String,
        description: String,
        tags: List<String>,
        categoryId: String,
        privacyStatus: String,
        publishAtIso: String?,
        mimeType: String,
        contentLength: Long,
    ): Result<String> {
        val statusObj = JSONObject().apply {
            put("privacyStatus", privacyStatus)
            if (!publishAtIso.isNullOrBlank() && privacyStatus == "private") {
                put("publishAt", publishAtIso)
            }
        }
        val metadata = JSONObject().apply {
            put("snippet", JSONObject().apply {
                put("title", title.take(100))
                put("description", description.take(5000))
                put("categoryId", categoryId.ifBlank { "22" })
                if (tags.isNotEmpty()) put("tags", JSONArray(tags.take(30)))
            })
            put("status", statusObj)
        }

        val reqBuilder = Request.Builder()
            .url("$YT_UPLOAD_BASE/videos?uploadType=resumable&part=snippet,status")
            .header("Authorization", "Bearer $accessToken")
            .header("X-Upload-Content-Type", mimeType)
            .post(metadata.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
        if (contentLength > 0) {
            reqBuilder.header("X-Upload-Content-Length", contentLength.toString())
        }

        client.newCall(reqBuilder.build()).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                return Result.failure(IllegalStateException(extractGoogleApiError(body, res.code)))
            }
            val location = res.header("Location").orEmpty()
            if (location.isBlank()) {
                return Result.failure(IllegalStateException("YouTube did not return a resumable upload Location header."))
            }
            return Result.success(location)
        }
    }

    private fun streamWithProgress(
        input: InputStream,
        totalBytes: Long,
        sink: BufferedSink,
        onProgress: (Int) -> Unit,
    ) {
        val buffer = ByteArray(64 * 1024)
        var uploaded = 0L
        var lastReported = -1
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            sink.write(buffer, 0, read)
            uploaded += read
            if (totalBytes > 0) {
                val pct = ((uploaded * 95L) / totalBytes).toInt().coerceIn(1, 95)
                if (pct != lastReported) {
                    lastReported = pct
                    onProgress(pct)
                }
            }
        }
    }

    private fun uploadToSessionUrl(
        sessionUrl: String,
        accessToken: String,
        body: RequestBody,
        onProgress: (Int) -> Unit,
    ): Result<String> {
        val req = Request.Builder()
            .url(sessionUrl)
            .header("Authorization", "Bearer $accessToken")
            .put(body)
            .build()
        return executeJson(req).map { json ->
            onProgress(100)
            json.optString("id", "")
        }
    }

    suspend fun fetchAnalyticsReport(
        accessToken: String,
        channelId: String,
        startDate: String,
        endDate: String,
        granularityDimension: String, // "day" or "month"
        videoId: String? = null,
    ): Result<AnalyticsReport> = withContext(Dispatchers.IO) {
        val baseFilter = buildString {
            append("channel==$channelId")
            if (!videoId.isNullOrBlank()) {
                append(";video==$videoId")
            }
        }

        val coreUrl = "$YT_ANALYTICS_BASE/reports".toHttpUrl().newBuilder()
            .addQueryParameter("ids", "channel==$channelId")
            .addQueryParameter("startDate", startDate)
            .addQueryParameter("endDate", endDate)
            .addQueryParameter("metrics", "views,estimatedMinutesWatched,averageViewDuration,subscribersGained,subscribersLost,likes,comments,shares")
            .addQueryParameter("dimensions", granularityDimension)
            .addQueryParameter("sort", granularityDimension)
            .apply {
                if (!videoId.isNullOrBlank()) addQueryParameter("filters", "video==$videoId")
            }
            .build().toString()

        val coreJson = authGet(coreUrl, accessToken).getOrElse {
            return@withContext Result.failure(it)
        }

        val series = parseAnalyticsSeries(coreJson)
        val totalViews = series.sumOf { it.views }
        val totalMinutes = series.sumOf { it.watchMinutes }
        val rows = coreJson.optJSONArray("rows") ?: JSONArray()
        var avgDurationSum = 0.0
        var subsGained = 0L
        var subsLost = 0L
        var likes = 0L
        var comments = 0L
        var shares = 0L
        for (i in 0 until rows.length()) {
            val row = rows.getJSONArray(i)
            avgDurationSum += row.optDouble(3, 0.0)
            subsGained += row.optLong(4, 0L)
            subsLost += row.optLong(5, 0L)
            likes += row.optLong(6, 0L)
            comments += row.optLong(7, 0L)
            shares += row.optLong(8, 0L)
        }
        val avgDuration = if (rows.length() > 0) avgDurationSum / rows.length() else 0.0

        // Revenue probe (only available for monetized channels with yt-analytics-monetary.readonly)
        var revenue: Double? = null
        var revenueReason = "Requires YouTube Partner monetization & yt-analytics-monetary.readonly scope."
        val revUrl = "$YT_ANALYTICS_BASE/reports".toHttpUrl().newBuilder()
            .addQueryParameter("ids", "channel==$channelId")
            .addQueryParameter("startDate", startDate)
            .addQueryParameter("endDate", endDate)
            .addQueryParameter("metrics", "estimatedRevenue")
            .apply { if (!videoId.isNullOrBlank()) addQueryParameter("filters", "video==$videoId") }
            .build().toString()
        authGet(revUrl, accessToken).onSuccess { revJson ->
            val revRows = revJson.optJSONArray("rows")
            if (revRows != null && revRows.length() > 0) {
                revenue = revRows.getJSONArray(0).optDouble(0, 0.0)
                revenueReason = ""
            } else {
                revenueReason = "No monetary data returned for this period/channel."
            }
        }.onFailure { err ->
            revenueReason = "Revenue restricted: ${err.message ?: "Not eligible"}"
        }

        val traffic = fetchBreakdown(accessToken, channelId, startDate, endDate, "insightTrafficSourceType", videoId)
        val countries = fetchBreakdown(accessToken, channelId, startDate, endDate, "country", videoId)
        val devices = fetchBreakdown(accessToken, channelId, startDate, endDate, "deviceType", videoId)

        Result.success(
            AnalyticsReport(
                channelId = channelId,
                videoId = videoId,
                startDate = startDate,
                endDate = endDate,
                totalViews = totalViews,
                watchTimeMinutes = totalMinutes,
                avgViewDurationSeconds = avgDuration,
                subscribersGained = subsGained,
                subscribersLost = subsLost,
                likes = likes,
                comments = comments,
                shares = shares,
                estimatedRevenue = revenue,
                revenueUnavailableReason = revenueReason,
                impressions = null,
                ctrPercent = null,
                impressionsUnavailableReason = "Impressions & CTR are only exposed in YouTube Studio / Reporting bulk CSV API, not YouTube Analytics v2 queries.",
                series = series,
                trafficSources = traffic,
                topCountries = countries,
                deviceTypes = devices,
            )
        )
    }

    private fun parseAnalyticsSeries(json: JSONObject): List<AnalyticsTimePoint> {
        val rows = json.optJSONArray("rows") ?: return emptyList()
        return (0 until rows.length()).map { i ->
            val row = rows.getJSONArray(i)
            val gained = row.optLong(4, 0L)
            val lost = row.optLong(5, 0L)
            AnalyticsTimePoint(
                label = row.optString(0, ""),
                views = row.optLong(1, 0L),
                watchMinutes = row.optLong(2, 0L),
                subscribersNet = gained - lost,
            )
        }
    }

    private fun fetchBreakdown(
        accessToken: String,
        channelId: String,
        startDate: String,
        endDate: String,
        dimension: String,
        videoId: String?,
    ): List<AnalyticsBreakdownRow> {
        val url = "$YT_ANALYTICS_BASE/reports".toHttpUrl().newBuilder()
            .addQueryParameter("ids", "channel==$channelId")
            .addQueryParameter("startDate", startDate)
            .addQueryParameter("endDate", endDate)
            .addQueryParameter("metrics", "views,estimatedMinutesWatched")
            .addQueryParameter("dimensions", dimension)
            .addQueryParameter("sort", "-views")
            .addQueryParameter("maxResults", "8")
            .apply { if (!videoId.isNullOrBlank()) addQueryParameter("filters", "video==$videoId") }
            .build().toString()
        val res = authGet(url, accessToken).getOrNull() ?: return emptyList()
        val rows = res.optJSONArray("rows") ?: return emptyList()
        return (0 until rows.length()).map { i ->
            val row = rows.getJSONArray(i)
            AnalyticsBreakdownRow(
                key = row.optString(0, "Unknown"),
                views = row.optLong(1, 0L),
                watchMinutes = row.optLong(2, 0L),
            )
        }
    }

    suspend fun fetchPlaylists(accessToken: String, channelId: String): Result<List<YouTubePlaylist>> =
        withContext(Dispatchers.IO) {
            val url = "$YT_BASE/playlists?part=snippet,status,contentDetails&channelId=$channelId&maxResults=50"
            authGet(url, accessToken).map { json ->
                val items = json.optJSONArray("items") ?: JSONArray()
                (0 until items.length()).map { i ->
                    val obj = items.getJSONObject(i)
                    val snippet = obj.optJSONObject("snippet") ?: JSONObject()
                    val status = obj.optJSONObject("status") ?: JSONObject()
                    val details = obj.optJSONObject("contentDetails") ?: JSONObject()
                    YouTubePlaylist(
                        id = obj.getString("id"),
                        channelId = channelId,
                        title = snippet.optString("title", "Playlist"),
                        description = snippet.optString("description", ""),
                        privacyStatus = status.optString("privacyStatus", "private"),
                        itemCount = details.optInt("itemCount", 0),
                        thumbnailUrl = snippet.optJSONObject("thumbnails")?.optJSONObject("high")?.optString("url").orEmpty(),
                    )
                }
            }
        }

    suspend fun createPlaylist(
        accessToken: String,
        title: String,
        description: String,
        privacyStatus: String,
    ): Result<YouTubePlaylist> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("snippet", JSONObject().apply {
                put("title", title.take(150))
                put("description", description.take(5000))
            })
            put("status", JSONObject().put("privacyStatus", privacyStatus))
        }
        val req = Request.Builder()
            .url("$YT_BASE/playlists?part=snippet,status,contentDetails")
            .header("Authorization", "Bearer $accessToken")
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        executeJson(req).map { obj ->
            val snippet = obj.optJSONObject("snippet") ?: JSONObject()
            val status = obj.optJSONObject("status") ?: JSONObject()
            YouTubePlaylist(
                id = obj.getString("id"),
                channelId = snippet.optString("channelId", ""),
                title = snippet.optString("title", title),
                description = snippet.optString("description", description),
                privacyStatus = status.optString("privacyStatus", privacyStatus),
                itemCount = 0,
                thumbnailUrl = "",
            )
        }
    }

    suspend fun updatePlaylist(
        accessToken: String,
        playlistId: String,
        title: String,
        description: String,
        privacyStatus: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("id", playlistId)
            put("snippet", JSONObject().apply {
                put("title", title.take(150))
                put("description", description.take(5000))
            })
            put("status", JSONObject().put("privacyStatus", privacyStatus))
        }
        val req = Request.Builder()
            .url("$YT_BASE/playlists?part=snippet,status")
            .header("Authorization", "Bearer $accessToken")
            .put(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        executeJson(req).map { Unit }
    }

    suspend fun deletePlaylist(accessToken: String, playlistId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$YT_BASE/playlists?id=$playlistId")
            .header("Authorization", "Bearer $accessToken")
            .delete()
            .build()
        executeJson(req).map { Unit }
    }

    suspend fun fetchPlaylistItems(accessToken: String, playlistId: String): Result<List<YouTubePlaylistItem>> =
        withContext(Dispatchers.IO) {
            val url = "$YT_BASE/playlistItems?part=snippet,contentDetails&playlistId=$playlistId&maxResults=50"
            authGet(url, accessToken).map { json ->
                val items = json.optJSONArray("items") ?: JSONArray()
                (0 until items.length()).map { i ->
                    val obj = items.getJSONObject(i)
                    val snippet = obj.optJSONObject("snippet") ?: JSONObject()
                    val details = obj.optJSONObject("contentDetails") ?: JSONObject()
                    YouTubePlaylistItem(
                        id = obj.getString("id"),
                        playlistId = playlistId,
                        videoId = details.optString("videoId", snippet.optJSONObject("resourceId")?.optString("videoId").orEmpty()),
                        title = snippet.optString("title", "Video"),
                        thumbnailUrl = snippet.optJSONObject("thumbnails")?.optJSONObject("medium")?.optString("url").orEmpty(),
                        position = snippet.optInt("position", i),
                    )
                }.sortedBy { it.position }
            }
        }

    suspend fun addVideoToPlaylist(accessToken: String, playlistId: String, videoId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val body = JSONObject().apply {
                put("snippet", JSONObject().apply {
                    put("playlistId", playlistId)
                    put("resourceId", JSONObject().apply {
                        put("kind", "youtube#video")
                        put("videoId", videoId)
                    })
                })
            }
            val req = Request.Builder()
                .url("$YT_BASE/playlistItems?part=snippet")
                .header("Authorization", "Bearer $accessToken")
                .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            executeJson(req).map { Unit }
        }

    suspend fun reorderPlaylistItem(
        accessToken: String,
        playlistItemId: String,
        playlistId: String,
        videoId: String,
        newPosition: Int,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("id", playlistItemId)
            put("snippet", JSONObject().apply {
                put("playlistId", playlistId)
                put("position", newPosition.coerceAtLeast(0))
                put("resourceId", JSONObject().apply {
                    put("kind", "youtube#video")
                    put("videoId", videoId)
                })
            })
        }
        val req = Request.Builder()
            .url("$YT_BASE/playlistItems?part=snippet")
            .header("Authorization", "Bearer $accessToken")
            .put(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        executeJson(req).map { Unit }
    }

    suspend fun removePlaylistItem(accessToken: String, playlistItemId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("$YT_BASE/playlistItems?id=$playlistItemId")
                .header("Authorization", "Bearer $accessToken")
                .delete()
                .build()
            executeJson(req).map { Unit }
        }

    suspend fun fetchComments(
        accessToken: String,
        channelId: String,
        searchTerms: String? = null,
        pageToken: String? = null,
    ): Result<CommentPageResult> = withContext(Dispatchers.IO) {
        val url = "$YT_BASE/commentThreads".toHttpUrl().newBuilder()
            .addQueryParameter("part", "snippet")
            .addQueryParameter("allThreadsRelatedToChannelId", channelId)
            .addQueryParameter("maxResults", "30")
            .apply {
                if (!searchTerms.isNullOrBlank()) addQueryParameter("searchTerms", searchTerms)
                if (!pageToken.isNullOrBlank()) addQueryParameter("pageToken", pageToken)
            }
            .build().toString()

        authGet(url, accessToken).map { json ->
            val nextToken = json.optString("nextPageToken").takeIf { it.isNotBlank() }
            val items = json.optJSONArray("items") ?: JSONArray()
            val list = (0 until items.length()).map { i ->
                val obj = items.getJSONObject(i)
                val threadSnippet = obj.optJSONObject("snippet") ?: JSONObject()
                val top = threadSnippet.optJSONObject("topLevelComment") ?: JSONObject()
                val topSnippet = top.optJSONObject("snippet") ?: JSONObject()
                YouTubeCommentThread(
                    threadId = obj.getString("id"),
                    topCommentId = top.optString("id", obj.getString("id")),
                    videoId = threadSnippet.optString("videoId", topSnippet.optString("videoId", "")),
                    authorDisplayName = topSnippet.optString("authorDisplayName", "Viewer"),
                    authorAvatarUrl = topSnippet.optString("authorProfileImageUrl", ""),
                    textOriginal = topSnippet.optString("textOriginal", topSnippet.optString("textDisplay", "")),
                    likeCount = topSnippet.optLong("likeCount", 0L),
                    publishedAt = topSnippet.optString("publishedAt", ""),
                    replyCount = threadSnippet.optInt("totalReplyCount", 0),
                    moderationStatus = topSnippet.optString("moderationStatus").takeIf { it.isNotBlank() },
                )
            }
            CommentPageResult(list, nextToken)
        }
    }

    suspend fun replyToComment(accessToken: String, parentCommentId: String, text: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val body = JSONObject().apply {
                put("snippet", JSONObject().apply {
                    put("parentId", parentCommentId)
                    put("textOriginal", text.take(2000))
                })
            }
            val req = Request.Builder()
                .url("$YT_BASE/comments?part=snippet")
                .header("Authorization", "Bearer $accessToken")
                .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            executeJson(req).map { Unit }
        }

    suspend fun setCommentModerationStatus(
        accessToken: String,
        commentId: String,
        moderationStatus: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val url = "$YT_BASE/comments/setModerationStatus".toHttpUrl().newBuilder()
            .addQueryParameter("id", commentId)
            .addQueryParameter("moderationStatus", moderationStatus)
            .build().toString()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .post("".toRequestBody(null))
            .build()
        executeJson(req).map { Unit }
    }

    suspend fun markCommentAsSpam(accessToken: String, commentId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("$YT_BASE/comments/markAsSpam?id=$commentId")
                .header("Authorization", "Bearer $accessToken")
                .post("".toRequestBody(null))
                .build()
            executeJson(req).map { Unit }
        }

    suspend fun deleteComment(accessToken: String, commentId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("$YT_BASE/comments?id=$commentId")
                .header("Authorization", "Bearer $accessToken")
                .delete()
                .build()
            executeJson(req).map { Unit }
        }

    suspend fun searchPublicChannels(
        query: String,
        accessToken: String?,
        apiKey: String?,
    ): Result<List<PublicChannelProfile>> = withContext(Dispatchers.IO) {
        if (accessToken.isNullOrBlank() && apiKey.isNullOrBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Provide a YouTube Data API v3 Key or connect a YouTube channel via OAuth to search public channels.")
            )
        }
        val searchUrl = "$YT_BASE/search".toHttpUrl().newBuilder()
            .addQueryParameter("part", "snippet")
            .addQueryParameter("type", "channel")
            .addQueryParameter("maxResults", "10")
            .addQueryParameter("q", query)
            .build().toString()

        val searchJson = authGet(searchUrl, accessToken, apiKey).getOrElse {
            return@withContext Result.failure(it)
        }
        val items = searchJson.optJSONArray("items") ?: JSONArray()
        val ids = (0 until items.length()).mapNotNull { i ->
            items.getJSONObject(i).optJSONObject("id")?.optString("channelId")?.takeIf { it.isNotBlank() }
        }
        if (ids.isEmpty()) return@withContext Result.success(emptyList())

        val detailsUrl = "$YT_BASE/channels".toHttpUrl().newBuilder()
            .addQueryParameter("part", "snippet,statistics")
            .addQueryParameter("id", ids.joinToString(","))
            .build().toString()

        authGet(detailsUrl, accessToken, apiKey).map { chJson ->
            val chItems = chJson.optJSONArray("items") ?: JSONArray()
            (0 until chItems.length()).map { i ->
                val obj = chItems.getJSONObject(i)
                val snippet = obj.optJSONObject("snippet") ?: JSONObject()
                val stats = obj.optJSONObject("statistics") ?: JSONObject()
                PublicChannelProfile(
                    channelId = obj.getString("id"),
                    title = snippet.optString("title", "Channel"),
                    customUrl = snippet.optString("customUrl", ""),
                    description = snippet.optString("description", ""),
                    thumbnailUrl = snippet.optJSONObject("thumbnails")?.optJSONObject("high")?.optString("url").orEmpty(),
                    subscriberCount = stats.optString("subscriberCount", "0").toLongOrNull() ?: 0L,
                    hiddenSubscriberCount = stats.optBoolean("hiddenSubscriberCount", false),
                    viewCount = stats.optString("viewCount", "0").toLongOrNull() ?: 0L,
                    videoCount = stats.optString("videoCount", "0").toLongOrNull() ?: 0L,
                    recentVideos = emptyList(),
                )
            }
        }
    }

    suspend fun fetchPublicChannelRecentVideos(
        channelId: String,
        accessToken: String?,
        apiKey: String?,
    ): Result<List<YouTubeVideo>> = withContext(Dispatchers.IO) {
        if (accessToken.isNullOrBlank() && apiKey.isNullOrBlank()) {
            return@withContext Result.failure(IllegalStateException("Missing API Key or OAuth token."))
        }
        val chUrl = "$YT_BASE/channels?part=contentDetails&id=$channelId"
        val chRes = authGet(chUrl, accessToken, apiKey).getOrElse { return@withContext Result.failure(it) }
        val uploads = chRes.optJSONArray("items")?.optJSONObject(0)
            ?.optJSONObject("contentDetails")?.optJSONObject("relatedPlaylists")?.optString("uploads").orEmpty()
        if (uploads.isBlank()) return@withContext Result.success(emptyList())

        val plUrl = "$YT_BASE/playlistItems?part=contentDetails&playlistId=$uploads&maxResults=10"
        val plRes = authGet(plUrl, accessToken, apiKey).getOrElse { return@withContext Result.failure(it) }
        val items = plRes.optJSONArray("items") ?: JSONArray()
        val videoIds = (0 until items.length()).mapNotNull { i ->
            items.getJSONObject(i).optJSONObject("contentDetails")?.optString("videoId")?.takeIf { it.isNotBlank() }
        }
        if (videoIds.isEmpty()) return@withContext Result.success(emptyList())
        val vUrl = "$YT_BASE/videos?part=snippet,statistics,status,contentDetails&id=${videoIds.joinToString(",")}"
        authGet(vUrl, accessToken, apiKey).map { parseVideos(it, channelId) }
    }

    private fun parseVideos(vidJson: JSONObject, channelId: String): List<YouTubeVideo> {
        val items = vidJson.optJSONArray("items") ?: JSONArray()
        return (0 until items.length()).map { i ->
            val obj = items.getJSONObject(i)
            val snippet = obj.optJSONObject("snippet") ?: JSONObject()
            val stats = obj.optJSONObject("statistics") ?: JSONObject()
            val status = obj.optJSONObject("status") ?: JSONObject()
            val details = obj.optJSONObject("contentDetails") ?: JSONObject()
            val tagsArr = snippet.optJSONArray("tags") ?: JSONArray()
            val tags = (0 until tagsArr.length()).map { tagsArr.getString(it) }
            val thumbs = snippet.optJSONObject("thumbnails")
            val thumbUrl = thumbs?.optJSONObject("maxres")?.optString("url")
                ?: thumbs?.optJSONObject("high")?.optString("url")
                ?: thumbs?.optJSONObject("medium")?.optString("url")
                ?: thumbs?.optJSONObject("default")?.optString("url").orEmpty()

            YouTubeVideo(
                id = obj.getString("id"),
                channelId = snippet.optString("channelId", channelId),
                title = snippet.optString("title", "Untitled"),
                description = snippet.optString("description", ""),
                thumbnailUrl = thumbUrl,
                publishedAt = snippet.optString("publishedAt", ""),
                privacyStatus = status.optString("privacyStatus", "private"),
                durationIso = details.optString("duration", ""),
                categoryId = snippet.optString("categoryId", "22"),
                tags = tags,
                viewCount = stats.optString("viewCount", "0").toLongOrNull() ?: 0L,
                likeCount = stats.optString("likeCount", "0").toLongOrNull() ?: 0L,
                commentCount = stats.optString("commentCount", "0").toLongOrNull() ?: 0L,
            )
        }
    }

    private companion object {
        const val TAG = "YouTubeApiService"
        const val YT_BASE = "https://www.googleapis.com/youtube/v3"
        const val YT_UPLOAD_BASE = "https://www.googleapis.com/upload/youtube/v3"
        const val YT_ANALYTICS_BASE = "https://youtubeanalytics.googleapis.com/v2"
    }
}
