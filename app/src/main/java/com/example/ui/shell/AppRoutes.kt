package com.example.ui.shell

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.ui.graphics.vector.ImageVector

enum class NavGroup(val title: String) {
    CORE("Core Studio"),
    AI_GROWTH("AI & Growth"),
    ENGAGEMENT("Engagement & Tools"),
    SYSTEM("System"),
}

enum class AppRoute(
    val route: String,
    val label: String,
    val shortLabel: String,
    val icon: ImageVector,
    val group: NavGroup,
) {
    OVERVIEW("overview", "Overview", "Overview", Icons.Rounded.Dashboard, NavGroup.CORE),
    CHANNEL_MANAGER("channel_manager", "Channel Manager", "Channels", Icons.Rounded.AccountTree, NavGroup.CORE),
    VIDEO_LIBRARY("video_library", "Video Library", "Videos", Icons.Rounded.VideoLibrary, NavGroup.CORE),
    UPLOAD_CENTER("upload_center", "Upload Center", "Upload", Icons.Rounded.CloudUpload, NavGroup.CORE),
    ANALYTICS_STUDIO("analytics_studio", "Analytics Studio", "Analytics", Icons.Rounded.Analytics, NavGroup.CORE),

    AI_SEO_STUDIO("ai_seo_studio", "AI SEO Studio", "AI SEO", Icons.Rounded.AutoAwesome, NavGroup.AI_GROWTH),
    AI_VIDEO_ANALYZER("ai_video_analyzer", "AI Video Analyzer", "Analyzer", Icons.Rounded.Psychology, NavGroup.AI_GROWTH),
    THUMBNAIL_STUDIO("thumbnail_studio", "Thumbnail Studio", "Thumbnails", Icons.Rounded.Image, NavGroup.AI_GROWTH),
    CHANNEL_RESEARCH("channel_research", "Channel Research", "Research", Icons.Rounded.Search, NavGroup.AI_GROWTH),

    PLAYLIST_MANAGER("playlist_manager", "Playlist Manager", "Playlists", Icons.AutoMirrored.Rounded.PlaylistPlay, NavGroup.ENGAGEMENT),
    COMMENTS_MANAGER("comments_manager", "Comments Manager", "Comments", Icons.AutoMirrored.Rounded.Comment, NavGroup.ENGAGEMENT),
    MCP_TOOL_CENTER("mcp_tool_center", "MCP Tool Center", "MCP Tools", Icons.Rounded.Hub, NavGroup.ENGAGEMENT),

    NOTIFICATIONS("notifications", "Notifications", "Alerts", Icons.Rounded.Notifications, NavGroup.SYSTEM),
    ACTIVITY_HISTORY("activity_history", "Activity History", "History", Icons.Rounded.History, NavGroup.SYSTEM),
    SETTINGS("settings", "Settings", "Settings", Icons.Rounded.Settings, NavGroup.SYSTEM),
    HELP_SUPPORT("help_support", "Help & Support", "Help", Icons.AutoMirrored.Rounded.HelpOutline, NavGroup.SYSTEM);

    companion object {
        fun fromRoute(route: String?): AppRoute =
            entries.firstOrNull { it.route == route } ?: OVERVIEW
    }
}
