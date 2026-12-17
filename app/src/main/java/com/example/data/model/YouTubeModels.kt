package com.example.data.model

data class YouTubeVideo(
    val id: String,
    val channelId: String,
    val title: String,
    val description: String,
    val thumbnailUrl: String,
    val publishedAt: String,
    val privacyStatus: String,
    val durationIso: String,
    val categoryId: String,
    val tags: List<String>,
    val viewCount: Long,
    val likeCount: Long,
    val commentCount: Long,
)

data class YouTubePlaylist(
    val id: String,
    val channelId: String,
    val title: String,
    val description: String,
    val privacyStatus: String,
    val itemCount: Int,
    val thumbnailUrl: String,
)

data class YouTubePlaylistItem(
    val id: String,
    val playlistId: String,
    val videoId: String,
    val title: String,
    val thumbnailUrl: String,
    val position: Int,
)

data class YouTubeCommentThread(
    val threadId: String,
    val topCommentId: String,
    val videoId: String,
    val authorDisplayName: String,
    val authorAvatarUrl: String,
    val textOriginal: String,
    val likeCount: Long,
    val publishedAt: String,
    val replyCount: Int,
    val moderationStatus: String?,
)

data class AnalyticsTimePoint(
    val label: String,
    val views: Long,
    val watchMinutes: Long,
    val subscribersNet: Long,
)

data class AnalyticsBreakdownRow(
    val key: String,
    val views: Long,
    val watchMinutes: Long,
)

data class AnalyticsReport(
    val channelId: String,
    val videoId: String?,
    val startDate: String,
    val endDate: String,
    val totalViews: Long,
    val watchTimeMinutes: Long,
    val avgViewDurationSeconds: Double,
    val subscribersGained: Long,
    val subscribersLost: Long,
    val likes: Long,
    val comments: Long,
    val shares: Long,
    val estimatedRevenue: Double?,
    val revenueUnavailableReason: String,
    val impressions: Long?,
    val ctrPercent: Double?,
    val impressionsUnavailableReason: String,
    val series: List<AnalyticsTimePoint>,
    val trafficSources: List<AnalyticsBreakdownRow>,
    val topCountries: List<AnalyticsBreakdownRow>,
    val deviceTypes: List<AnalyticsBreakdownRow>,
)

data class PublicChannelProfile(
    val channelId: String,
    val title: String,
    val customUrl: String,
    val description: String,
    val thumbnailUrl: String,
    val subscriberCount: Long,
    val hiddenSubscriberCount: Boolean,
    val viewCount: Long,
    val videoCount: Long,
    val recentVideos: List<YouTubeVideo>,
)

data class SeoGenerationResult(
    val viralTitles: List<String>,
    val seoTitles: List<String>,
    val description: String,
    val hashtags: List<String>,
    val tags: List<String>,
    val keywords: List<String>,
    val recommendedCategory: String,
    val audienceTargeting: String,
    val optimizationTips: List<String>,
    val competitorKeywordAngles: List<String>,
)

data class VideoAnalysisResult(
    val summary: String,
    val contentUnderstanding: String,
    val hookAnalysis: String,
    val retentionSuggestions: List<String>,
    val titleSuggestions: List<String>,
    val descriptionSuggestion: String,
    val thumbnailSuggestions: List<String>,
    val qualityFeedback: String,
    val shortsOptimization: List<String>,
    val improvementRecommendations: List<String>,
)

data class McpToolDefinition(
    val name: String,
    val description: String,
    val inputSchemaJson: String,
    val requiredParams: List<String>,
    val properties: List<McpParamProperty>,
)

data class McpParamProperty(
    val name: String,
    val type: String,
    val description: String,
    val required: Boolean,
)

data class McpExecutionRecord(
    val id: String,
    val toolName: String,
    val argumentsJson: String,
    val outputText: String,
    val success: Boolean,
    val timestampLabel: String,
)
