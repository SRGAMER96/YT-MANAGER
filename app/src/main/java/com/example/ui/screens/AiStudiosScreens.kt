package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Publish
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.ConnectedChannel
import com.example.data.model.YouTubeVideo
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.GlassCard
import com.example.ui.components.ShimmerLoadingList
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.StudioErrorBanner
import com.example.ui.components.StudioSectionHeader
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
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiSeoStudioScreen(
    uiState: StudioDashboardUiState,
    reducedMotion: Boolean,
    viewModel: StudioViewModel,
) {
    val clipboard = LocalClipboardManager.current
    var topic by remember { mutableStateOf("") }
    var audience by remember { mutableStateOf("") }
    var tone by remember { mutableStateOf("Engaging & Authoritative") }
    var competitorNotes by remember { mutableStateOf("") }

    var editableTitle by remember { mutableStateOf("") }
    var editableDescription by remember { mutableStateOf("") }
    var editableTags by remember { mutableStateOf("") }
    var selectedVideoForApply by remember { mutableStateOf<YouTubeVideo?>(null) }
    var confirmApply by remember { mutableStateOf(false) }

    val videos = (uiState.videosState as? AsyncSectionState.Success)?.data.orEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            StudioSectionHeader(
                title = "AI SEO Studio",
                subtitle = "Powered by Gemini via Firebase AI Logic · Review & edit before applying",
            )
            Spacer(modifier = Modifier.height(10.dp))
            GlassCard(borderColor = StudioViolet.copy(alpha = 0.45f)) {
                OutlinedTextField(
                    value = topic,
                    onValueChange = { topic = it },
                    label = { Text("Video Topic or Working Title") },
                    placeholder = { Text("e.g., M4 Mac Mini Studio Setup for 4K Creators") },
                    modifier = Modifier.fillMaxWidth().testTag("seo_topic_input"),
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = audience,
                    onValueChange = { audience = it },
                    label = { Text("Target Audience (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = tone,
                    onValueChange = { tone = it },
                    label = { Text("Style / Tone") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = competitorNotes,
                    onValueChange = { competitorNotes = it },
                    label = { Text("Competitor Keywords or Notes (Optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { viewModel.generateSeo(topic.trim(), audience.trim(), tone.trim(), competitorNotes.trim()) },
                    enabled = topic.isNotBlank() && uiState.seoState !is AsyncSectionState.Loading,
                    colors = ButtonDefaults.buttonColors(containerColor = StudioViolet, contentColor = MaterialTheme.colorScheme.onTertiary),
                    modifier = Modifier.fillMaxWidth().testTag("generate_seo_button"),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Generate SEO Package", fontWeight = FontWeight.Bold)
                }
            }
        }

        when (val state = uiState.seoState) {
            AsyncSectionState.Idle -> {}
            AsyncSectionState.Loading -> {
                item { ShimmerLoadingList(count = 3, reducedMotion = reducedMotion) }
            }
            is AsyncSectionState.Error -> {
                item { StudioErrorBanner(message = state.message) }
            }
            is AsyncSectionState.Success -> {
                val seo = state.data
                item {
                    LaunchedEffect(seo) {
                        editableTitle = seo.seoTitles.firstOrNull() ?: seo.viralTitles.firstOrNull().orEmpty()
                        editableDescription = buildString {
                            appendLine(seo.description)
                            if (seo.hashtags.isNotEmpty()) {
                                appendLine()
                                appendLine(seo.hashtags.joinToString(" "))
                            }
                        }.trim()
                        editableTags = seo.tags.joinToString(", ")
                    }
                    GlassCard {
                        Text("Viral Title Ideas (Tap to Use)", style = MaterialTheme.typography.titleMedium, color = StudioCyan)
                        Spacer(modifier = Modifier.height(6.dp))
                        seo.viralTitles.forEach { t ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("• $t", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                OutlinedButton(onClick = {
                                    editableTitle = t
                                    clipboard.setText(AnnotatedString(t))
                                    viewModel.showMessage("Selected & copied title.")
                                }) { Text("Use") }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("SEO-Friendly Titles", style = MaterialTheme.typography.titleMedium, color = StudioElectricBlue)
                        seo.seoTitles.forEach { t ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("• $t", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                OutlinedButton(onClick = {
                                    editableTitle = t
                                    clipboard.setText(AnnotatedString(t))
                                    viewModel.showMessage("Selected & copied title.")
                                }) { Text("Use") }
                            }
                        }
                    }
                }

                item {
                    GlassCard {
                        Text("Keywords, Hashtags & Category", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Recommended Category: ${seo.recommendedCategory}", style = MaterialTheme.typography.bodyMedium, color = StudioCyan)
                        Text("Audience Targeting: ${seo.audienceTargeting}", style = MaterialTheme.typography.bodyMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            seo.keywords.forEach { kw ->
                                AssistChip(onClick = {
                                    clipboard.setText(AnnotatedString(kw))
                                    viewModel.showMessage("Copied '$kw'")
                                }, label = { Text(kw) })
                            }
                        }
                        if (seo.optimizationTips.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("Optimization Suggestions", style = MaterialTheme.typography.labelLarge, color = StudioViolet)
                            seo.optimizationTips.forEach { tip ->
                                Text("• $tip", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        if (seo.competitorKeywordAngles.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Competitor Keyword Angles", style = MaterialTheme.typography.labelLarge, color = StudioEmerald)
                            seo.competitorKeywordAngles.forEach { angle ->
                                Text("• $angle", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }

                item {
                    GlassCard {
                        Text("Editable Draft (Never Auto-Published)", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(value = editableTitle, onValueChange = { editableTitle = it }, label = { Text("Selected Title") }, modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(value = editableDescription, onValueChange = { editableDescription = it }, label = { Text("Description & Hashtags") }, maxLines = 6, modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(value = editableTags, onValueChange = { editableTags = it }, label = { Text("Tags") }, modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString("$editableTitle\n\n$editableDescription\n\nTags: $editableTags"))
                                    viewModel.showMessage("Copied full SEO draft to clipboard.")
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy All")
                            }
                            if (videos.isNotEmpty()) {
                                Button(
                                    onClick = {
                                        if (selectedVideoForApply == null) selectedVideoForApply = videos.first()
                                        confirmApply = true
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioVoidNavy),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.Publish, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Apply to Video", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (videos.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Target Video for Apply:", style = MaterialTheme.typography.labelMedium)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(videos.take(10), key = { it.id }) { v ->
                                    FilterChip(
                                        selected = selectedVideoForApply?.id == v.id,
                                        onClick = { selectedVideoForApply = v },
                                        label = { Text(v.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val targetForApply = selectedVideoForApply
    if (confirmApply && targetForApply != null) {
        ConfirmActionDialog(
            title = "Apply SEO Draft to YouTube?",
            message = "Update title, description, and tags for '${targetForApply.title}' (${targetForApply.id})? Existing privacy '${targetForApply.privacyStatus}' will be preserved.",
            confirmLabel = "Update Video",
            destructive = false,
            onConfirm = {
                confirmApply = false
                val tagList = editableTags.split(",").map { it.trim() }.filter { it.isNotBlank() }
                viewModel.updateVideoMetadata(
                    videoId = targetForApply.id,
                    title = editableTitle,
                    description = editableDescription,
                    tags = tagList,
                    categoryId = targetForApply.categoryId,
                    privacyStatus = targetForApply.privacyStatus,
                )
            },
            onDismiss = { confirmApply = false },
        )
    }
}

@Composable
fun AiVideoAnalyzerScreen(
    uiState: StudioDashboardUiState,
    reducedMotion: Boolean,
    viewModel: StudioViewModel,
) {
    val context = LocalContext.current
    var titleOrTopic by remember { mutableStateOf("") }
    var scriptOrNotes by remember { mutableStateOf("") }
    var format by remember { mutableStateOf("Long-Form YouTube Video") }
    var selectedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var frameLabel by remember { mutableStateOf<String?>(null) }

    val framePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
                val maxDim = 1280
                var sampleSize = 1
                while (bounds.outWidth / sampleSize > maxDim * 2 || bounds.outHeight / sampleSize > maxDim * 2) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                }
                if (decoded != null) {
                    val scale = minOf(maxDim.toFloat() / decoded.width, maxDim.toFloat() / decoded.height, 1f)
                    selectedBitmap = if (scale < 1f) {
                        Bitmap.createScaledBitmap(
                            decoded,
                            (decoded.width * scale).toInt().coerceAtLeast(1),
                            (decoded.height * scale).toInt().coerceAtLeast(1),
                            true,
                        )
                    } else {
                        decoded
                    }
                    frameLabel = uri.lastPathSegment ?: "Attached Keyframe"
                }
            }.onFailure {
                viewModel.showMessage("Could not load selected image frame.")
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            StudioSectionHeader(
                title = "AI Video Analyzer",
                subtitle = "Gemini multimodal analysis for hooks, retention, quality & Shorts optimization",
            )
            Spacer(modifier = Modifier.height(10.dp))
            GlassCard(borderColor = StudioViolet.copy(alpha = 0.45f)) {
                OutlinedTextField(
                    value = titleOrTopic,
                    onValueChange = { titleOrTopic = it },
                    label = { Text("Video Title or URL / Topic") },
                    modifier = Modifier.fillMaxWidth().testTag("analyzer_title_input"),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Long-Form YouTube Video", "YouTube Shorts (<60s)").forEach { opt ->
                        FilterChip(selected = format == opt, onClick = { format = opt }, label = { Text(opt) })
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = scriptOrNotes,
                    onValueChange = { scriptOrNotes = it },
                    label = { Text("Transcript, Hook Script, or Production Notes") },
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { framePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(frameLabel ?: "Attach Keyframe / Thumbnail for Visual Critique (Optional)")
                }
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        viewModel.analyzeVideo(titleOrTopic.trim(), scriptOrNotes.trim(), format, selectedBitmap)
                    },
                    enabled = titleOrTopic.isNotBlank() && uiState.videoAnalysisState !is AsyncSectionState.Loading,
                    colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioVoidNavy),
                    modifier = Modifier.fillMaxWidth().testTag("analyze_video_button"),
                ) {
                    Icon(Icons.Rounded.Psychology, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Run AI Video Analysis", fontWeight = FontWeight.Bold)
                }
            }
        }

        when (val state = uiState.videoAnalysisState) {
            AsyncSectionState.Idle -> {}
            AsyncSectionState.Loading -> {
                item { ShimmerLoadingList(count = 3, reducedMotion = reducedMotion) }
            }
            is AsyncSectionState.Error -> {
                item { StudioErrorBanner(message = state.message) }
            }
            is AsyncSectionState.Success -> {
                val res = state.data
                item {
                    GlassCard {
                        Text("Summary & Content Understanding", style = MaterialTheme.typography.titleMedium, color = StudioCyan)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(res.summary, style = MaterialTheme.typography.bodyMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(res.contentUnderstanding, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                item {
                    GlassCard {
                        Text("Hook Analysis & Retention", style = MaterialTheme.typography.titleMedium, color = StudioViolet)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(res.hookAnalysis, style = MaterialTheme.typography.bodyMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        res.retentionSuggestions.forEach { tip ->
                            Text("• $tip", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                item {
                    GlassCard {
                        Text("Packaging, Quality & Shorts Optimization", style = MaterialTheme.typography.titleMedium, color = StudioEmerald)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Quality Feedback: ${res.qualityFeedback}", style = MaterialTheme.typography.bodyMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Title Suggestions:", style = MaterialTheme.typography.labelLarge)
                        res.titleSuggestions.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Thumbnail Suggestions:", style = MaterialTheme.typography.labelLarge)
                        res.thumbnailSuggestions.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Shorts Adaptation:", style = MaterialTheme.typography.labelLarge)
                        res.shortsOptimization.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            }
        }
    }
}

@Composable
fun ThumbnailStudioScreen(
    uiState: StudioDashboardUiState,
    activeChannel: ConnectedChannel?,
    viewModel: StudioViewModel,
    onNavigate: (AppRoute) -> Unit,
) {
    val context = LocalContext.current
    val videos = (uiState.videosState as? AsyncSectionState.Success)?.data.orEmpty()
    var selectedVideo by remember(videos) { mutableStateOf(videos.firstOrNull()) }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var pickedWidth by remember { mutableStateOf(0) }
    var pickedHeight by remember { mutableStateOf(0) }
    var pickedSizeKb by remember { mutableStateOf(0L) }
    var pickedBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pickedMime by remember { mutableStateOf("image/jpeg") }

    LaunchedEffect(activeChannel?.channelId) {
        if (activeChannel != null && uiState.videosState is AsyncSectionState.Idle) {
            viewModel.loadVideosForActiveChannel()
        }
    }

    val thumbPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            pickedUri = uri
            pickedMime = context.contentResolver.getType(uri) ?: "image/jpeg"
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes != null) {
                    pickedBytes = bytes
                    pickedSizeKb = bytes.size / 1024L
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                    pickedWidth = opts.outWidth
                    pickedHeight = opts.outHeight
                }
            }
        }
    }

    val ratioValid = if (pickedWidth > 0 && pickedHeight > 0) {
        val ratio = pickedWidth.toFloat() / pickedHeight.toFloat()
        abs(ratio - (16f / 9f)) <= 0.12f
    } else false
    val sizeValid = pickedSizeKb in 1L..2048L

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            StudioSectionHeader(
                title = "Thumbnail Studio",
                subtitle = "16:9 validation, before/after preview & official YouTube thumbnails.set upload",
            )
        }

        if (activeChannel == null) {
            item {
                StudioEmptyState(
                    icon = Icons.Rounded.Image,
                    title = "Connect a Channel First",
                    description = "Select an active YouTube channel to choose a video and upload custom thumbnails.",
                    actionLabel = "Channel Manager",
                    onAction = { onNavigate(AppRoute.CHANNEL_MANAGER) },
                )
            }
        } else {
            item {
                GlassCard {
                    Text("1. Target Video", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    if (videos.isEmpty()) {
                        OutlinedButton(onClick = { viewModel.loadVideosForActiveChannel() }) {
                            Text("Load Channel Videos")
                        }
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(videos.take(15), key = { it.id }) { video ->
                                FilterChip(
                                    selected = selectedVideo?.id == video.id,
                                    onClick = { selectedVideo = video },
                                    label = { Text(video.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("2. Select & Validate Thumbnail (Recommended 1280×720, 16:9, <= 2 MB)", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { thumbPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.fillMaxWidth().testTag("pick_thumbnail_button"),
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (pickedUri != null) "Change Selected Thumbnail" else "Pick Thumbnail Image")
                    }

                    if (pickedUri != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (ratioValid && sizeValid) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = if (ratioValid && sizeValid) StudioEmerald else StudioAmber,
                            )
                            Text(
                                "${pickedWidth}×${pickedHeight} px · ${pickedSizeKb} KB · " +
                                    if (ratioValid && sizeValid) "Meets YouTube 16:9 & <= 2MB spec"
                                    else "Check aspect ratio (16:9 recommended) or keep <= 2048 KB",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (ratioValid && sizeValid) StudioEmerald else StudioAmber,
                            )
                        }
                    }
                }
            }

            val currentTargetVideo = selectedVideo
            if (currentTargetVideo != null) {
                item {
                    GlassCard {
                        Text("Before / After Preview", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                StatusPill("BEFORE (LIVE)", StudioElectricBlue)
                                Spacer(modifier = Modifier.height(6.dp))
                                AsyncImage(
                                    model = currentTargetVideo.thumbnailUrl,
                                    contentDescription = "Current YouTube thumbnail",
                                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)),
                                    contentScale = ContentScale.Crop,
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                StatusPill("AFTER (NEW)", StudioCyan)
                                Spacer(modifier = Modifier.height(6.dp))
                                if (pickedUri != null) {
                                    AsyncImage(
                                        model = pickedUri,
                                        contentDescription = "New selected thumbnail",
                                        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)),
                                        contentScale = ContentScale.Crop,
                                    )
                                } else {
                                    Text(
                                        "Pick an image above to preview.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = {
                                val bytes = pickedBytes ?: return@Button
                                viewModel.uploadVideoThumbnail(currentTargetVideo.id, bytes, pickedMime)
                            },
                            enabled = pickedBytes != null && sizeValid,
                            colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioVoidNavy),
                            modifier = Modifier.fillMaxWidth().testTag("upload_thumbnail_button"),
                        ) {
                            Text("Update YouTube Thumbnail", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
