package com.example.data.repository

import android.util.Log
import com.example.core.AudioPlaybackHelper
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AudioTranscriptionConfig
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.LiveAudioConversationConfig
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.liveGenerationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "AiFinanceRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

data class AiChatTurn(
    val isUser: Boolean,
    val text: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

@OptIn(PublicPreviewAPI::class)
class AiFinanceRepository {

    private fun createChatModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstruction: Content
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = systemInstruction
    )

    private val assistantSystemInstruction by lazy {
        content {
            text(
                """
                You are SmartHome Finance AI, a secure household financial advisor embedded in an Android family finance app.
                STRICT RULES:
                1. Ground every answer exclusively in the authorized family financial snapshot provided in the prompt.
                2. Never fabricate balances, transactions, exchange rates, or stock market prices.
                3. Clearly state assumptions behind calculations, label projections as estimates, and never present investment outcomes as guaranteed.
                4. Never execute financial transactions or request sensitive credentials (full card numbers, CVVs, PINs, passwords).
                5. Be concise, structured, and helpful for everyday household decisions.
                """.trimIndent()
            )
        }
    }

    private val primaryChatModel by lazy {
        createChatModel("gemini-4-hydrogen", ThinkingLevel.LOW, assistantSystemInstruction)
    }

    private val fallbackChatModel by lazy {
        createChatModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, assistantSystemInstruction)
    }

    // Gemini TTS models (primary: gemini-3.1-flash-tts-preview / gemini-3.8-flash-tts)
    private val primaryTtsModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.1-flash-tts-preview",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(voice = Voice("Kore"))
            }
        )
    }

    private val fallbackTtsModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash-tts",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(voice = Voice("Kore"))
            }
        )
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

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel = primaryChatModel,
        fallback: GenerativeModel = fallbackChatModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun streamAssistantReply(
        financialContextSummary: String,
        history: List<AiChatTurn>,
        userQuestion: String
    ): Flow<String> = flow {
        val chatHistory = buildList {
            add(content("user") { text("Authorized Family Financial Snapshot:\n$financialContextSummary") })
            add(content("model") { text("Understood. I will answer strictly using this authorized household snapshot.") })
            history.takeLast(8).forEach { turn ->
                add(content(if (turn.isUser) "user" else "model") { text(turn.text) })
            }
        }

        val fullText = runWithFallback { model ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(userQuestion).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    emit(buffer.toString())
                }
            }
            buffer.toString()
        }
        if (fullText.isBlank()) {
            throw IllegalStateException("AI model returned an empty response.")
        }
    }

    suspend fun speakText(textToRead: String): Result<Unit> {
        return try {
            val cleanPrompt = "Read this financial summary clearly and naturally:\n\n${textToRead.take(1200)}"
            val response = try {
                withTimeout(PRIMARY_TIMEOUT_MS) {
                    primaryTtsModel.generateContent(cleanPrompt)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Primary TTS model unavailable, trying fallback TTS", e)
                withTimeout(FALLBACK_TIMEOUT_MS) {
                    fallbackTtsModel.generateContent(cleanPrompt)
                }
            }
            val audioPart = response.candidates.firstOrNull()
                ?.content?.parts
                ?.filterIsInstance<InlineDataPart>()
                ?.firstOrNull { it.mimeType.startsWith("audio/") }
                ?: return Result.failure(IllegalStateException("TTS model did not return audio output."))

            AudioPlaybackHelper.playAudioBytes(audioPart.inlineData, audioPart.mimeType)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "TTS failed", e)
            Result.failure(e)
        }
    }

    @OptIn(PublicPreviewAPI::class)
    suspend fun startLiveVoiceSession(
        financialContextSummary: String,
        onTranscript: (userText: String?, modelText: String?) -> Unit,
        onSessionEnded: (String?) -> Unit
    ): LiveSession {
        val liveModel = Firebase.ai.liveModel(
            modelName = "gemini-3.8-live",
            generationConfig = liveGenerationConfig {
                responseModality = ResponseModality.AUDIO
                speechConfig = SpeechConfig(voice = Voice("Aoede"))
                inputAudioTranscription = AudioTranscriptionConfig()
                outputAudioTranscription = AudioTranscriptionConfig()
            },
            systemInstruction = content {
                text(
                    """
                    You are SmartHome Finance Voice Assistant. Speak clearly, concisely, and warmly.
                    Answer strictly from this family's authorized financial snapshot and label estimates clearly:
                    $financialContextSummary
                    """.trimIndent()
                )
            }
        )
        val session = liveModel.connect()
        val audioConfig = LiveAudioConversationConfig.Builder()
            .setTranscriptHandler { userT, modelT ->
                onTranscript(userT?.text, modelT?.text)
            }
            .setGoAwayHandler { goAway ->
                onSessionEnded("Live session ending: ${goAway.timeLeft ?: "timeout"}")
            }
            .setEnableInterruptions(true)
            .build()
        session.startAudioConversation(audioConfig)
        return session
    }
}
