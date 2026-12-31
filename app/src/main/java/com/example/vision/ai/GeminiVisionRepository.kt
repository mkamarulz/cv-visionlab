package com.example.vision.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.core.ImageUtils
import com.example.domain.interfaces.AiVisionAssistant
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "GeminiVisionRepo"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

class GeminiVisionRepository : AiVisionAssistant {

    override val primaryModelName: String = PRIMARY_MODEL

    private val systemPrompt = content {
        text(
            "You are VisionLab's senior computer vision assistant. " +
                "Analyze images accurately, describe visible objects and spatial layout, " +
                "explain relevant CV/ML concepts concisely, and suggest practical filters or models " +
                "without hallucinating details that are not present in the image."
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = systemPrompt
        )

    private val primaryModel by lazy {
        createModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    override fun analyzeImageStream(
        bitmap: Bitmap?,
        prompt: String,
        historyPairs: List<Pair<Boolean, String>>
    ): Flow<String> = flow {
        val safeBitmap = bitmap?.let { ImageUtils.prepareForGemini(it) }
        val userContent: Content = content("user") {
            if (safeBitmap != null) image(safeBitmap)
            text(prompt)
        }
        val history = historyPairs.map { (isUser, text) ->
            content(if (isUser) "user" else "model") { text(text) }
        }

        val accumulated = StringBuilder()
        var succeeded = false

        suspend fun streamFrom(model: GenerativeModel) {
            accumulated.clear()
            if (history.isEmpty()) {
                model.generateContentStream(userContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        emit(accumulated.toString())
                    }
                }
            } else {
                val chat = model.startChat(history = history)
                chat.sendMessageStream(userContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        emit(accumulated.toString())
                    }
                }
            }
        }

        try {
            withTimeout(PRIMARY_TIMEOUT_MS) { streamFrom(primaryModel) }
            succeeded = true
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) {
                Log.e(TAG, "Non-transient Gemini AI failure", e)
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; failing over to $FALLBACK_MODEL", e)
        }

        if (!succeeded) {
            withTimeout(FALLBACK_TIMEOUT_MS) { streamFrom(fallbackModel) }
        }

        if (accumulated.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response. Please try again.")
        }
    }
}
