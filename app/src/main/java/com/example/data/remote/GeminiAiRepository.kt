package com.example.data.remote

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.SeoGenerationResult
import com.example.data.model.VideoAnalysisResult
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

class GeminiAiRepository {

    private val seoSchema = Schema.obj(
        properties = mapOf(
            "viralTitles" to Schema.array(Schema.string(), "5 high-CTR viral YouTube title ideas"),
            "seoTitles" to Schema.array(Schema.string(), "5 search-optimized YouTube title ideas"),
            "description" to Schema.string("Structured, keyword-rich YouTube video description with hooks and chapters template"),
            "hashtags" to Schema.array(Schema.string(), "5-8 relevant hashtags starting with #"),
            "tags" to Schema.array(Schema.string(), "12-15 YouTube video tags"),
            "keywords" to Schema.array(Schema.string(), "8-10 high-intent search keywords"),
            "recommendedCategory" to Schema.string("Best-fit YouTube category name and ID"),
            "audienceTargeting" to Schema.string("Target viewer persona, intent, and geography/language cues"),
            "optimizationTips" to Schema.array(Schema.string(), "Actionable metadata and CTR optimization suggestions"),
            "competitorKeywordAngles" to Schema.array(Schema.string(), "Differentiation keyword angles based on provided context"),
        )
    )

    private val analysisSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string("Concise summary of the video concept or frame"),
            "contentUnderstanding" to Schema.string("Core topic, pacing, and value proposition"),
            "hookAnalysis" to Schema.string("Evaluation of the opening hook and first 30 seconds"),
            "retentionSuggestions" to Schema.array(Schema.string(), "Concrete retention and pacing improvements"),
            "titleSuggestions" to Schema.array(Schema.string(), "3 improved title options"),
            "descriptionSuggestion" to Schema.string("Improved description draft"),
            "thumbnailSuggestions" to Schema.array(Schema.string(), "3 thumbnail visual/text composition improvements"),
            "qualityFeedback" to Schema.string("Clarity, audio/visual framing, and production feedback"),
            "shortsOptimization" to Schema.array(Schema.string(), "How to adapt or clip this for YouTube Shorts"),
            "improvementRecommendations" to Schema.array(Schema.string(), "Prioritized next steps"),
        )
    )

    private fun seoConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = seoSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun analysisConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = analysisSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primarySeoModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = seoConfig(ThinkingLevel.LOW),
            systemInstruction = content {
                text("You are an expert YouTube growth strategist and SEO specialist. Return accurate, practical, policy-compliant YouTube metadata tailored to the creator's topic and channel context.")
            }
        )
    }

    private val fallbackSeoModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = seoConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content {
                text("You are an expert YouTube growth strategist and SEO specialist. Return accurate, practical, policy-compliant YouTube metadata tailored to the creator's topic and channel context.")
            }
        )
    }

    private val primaryAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = analysisConfig(ThinkingLevel.LOW),
            systemInstruction = content {
                text("You are a senior YouTube creative director and retention analyst. Provide candid, actionable critique without inventing false metrics.")
            }
        )
    }

    private val fallbackAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = analysisConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content {
                text("You are a senior YouTube creative director and retention analyst. Provide candid, actionable critique without inventing false metrics.")
            }
        )
    }

    suspend fun generateSeoMetadata(
        topic: String,
        targetAudience: String,
        tone: String,
        channelContext: String,
        competitorContext: String,
    ): Result<SeoGenerationResult> {
        val prompt = buildString {
            appendLine("Generate a comprehensive YouTube SEO package for:")
            appendLine("Video Topic / Working Title: $topic")
            if (targetAudience.isNotBlank()) appendLine("Target Audience: $targetAudience")
            if (tone.isNotBlank()) appendLine("Desired Tone: $tone")
            if (channelContext.isNotBlank()) appendLine("Channel Context: $channelContext")
            if (competitorContext.isNotBlank()) appendLine("Competitor Context Observed: $competitorContext")
        }

        return try {
            val rawJson = runWithFallback(primarySeoModel, fallbackSeoModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("Gemini returned an empty SEO response."))
            }
            val json = JSONObject(rawJson)
            Result.success(
                SeoGenerationResult(
                    viralTitles = json.optStringList("viralTitles"),
                    seoTitles = json.optStringList("seoTitles"),
                    description = json.optString("description", ""),
                    hashtags = json.optStringList("hashtags"),
                    tags = json.optStringList("tags"),
                    keywords = json.optStringList("keywords"),
                    recommendedCategory = json.optString("recommendedCategory", ""),
                    audienceTargeting = json.optString("audienceTargeting", ""),
                    optimizationTips = json.optStringList("optimizationTips"),
                    competitorKeywordAngles = json.optStringList("competitorKeywordAngles"),
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "SEO generation timed out", e)
            Result.failure(IllegalStateException("AI SEO generation timed out. Please retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "SEO generation failed", e)
            Result.failure(e)
        }
    }

    suspend fun analyzeVideo(
        videoTitleOrTopic: String,
        scriptOrNotes: String,
        targetFormat: String,
        frameBitmap: Bitmap? = null,
    ): Result<VideoAnalysisResult> {
        val promptContent: Content = content {
            if (frameBitmap != null) {
                image(frameBitmap)
            }
            text(
                buildString {
                    appendLine("Analyze this YouTube video concept/content and return structured feedback.")
                    appendLine("Title / Video Focus: $videoTitleOrTopic")
                    appendLine("Format: $targetFormat")
                    if (scriptOrNotes.isNotBlank()) {
                        appendLine("Script / Transcript / Notes:")
                        appendLine(scriptOrNotes.take(6000))
                    }
                    if (frameBitmap != null) {
                        appendLine("A keyframe/thumbnail image is attached—evaluate its visual clarity, focal hierarchy, and click appeal.")
                    }
                }
            )
        }

        return try {
            val rawJson = runWithFallback(primaryAnalysisModel, fallbackAnalysisModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(promptContent).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("Gemini returned an empty analysis."))
            }
            val json = JSONObject(rawJson)
            Result.success(
                VideoAnalysisResult(
                    summary = json.optString("summary", ""),
                    contentUnderstanding = json.optString("contentUnderstanding", ""),
                    hookAnalysis = json.optString("hookAnalysis", ""),
                    retentionSuggestions = json.optStringList("retentionSuggestions"),
                    titleSuggestions = json.optStringList("titleSuggestions"),
                    descriptionSuggestion = json.optString("descriptionSuggestion", ""),
                    thumbnailSuggestions = json.optStringList("thumbnailSuggestions"),
                    qualityFeedback = json.optString("qualityFeedback", ""),
                    shortsOptimization = json.optStringList("shortsOptimization"),
                    improvementRecommendations = json.optStringList("improvementRecommendations"),
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Video analysis timed out", e)
            Result.failure(IllegalStateException("Video analysis timed out. Please try a shorter excerpt or retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Video analysis failed", e)
            Result.failure(e)
        }
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private fun JSONObject.optStringList(key: String): List<String> {
        val arr: JSONArray = optJSONArray(key) ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i -> arr.optString(i).takeIf { it.isNotBlank() } }
    }

    private companion object {
        const val TAG = "GeminiAiRepository"
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L
        val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded",
        )
    }
}
