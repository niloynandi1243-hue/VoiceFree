package com.example.ai

import android.util.Log
import com.example.audio.WavAudioUtils
import com.example.model.DeliveryStyle
import com.example.model.ScriptAssistantMode
import com.example.model.VoiceLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.MultiSpeakerVoiceConfig
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.SpeakerVoiceConfig
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.io.File

private const val TAG = "AiVoiceService"
private const val TTS_MODEL_NAME = "gemini-3.1-flash-tts-preview"
private const val PRIMARY_SCRIPT_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_SCRIPT_MODEL = "gemini-3.5-flash-lite"
private const val TTS_TIMEOUT_MS = 45_000L
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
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

class AiVoiceService {

    private val scriptSystemInstruction = content {
        text(
            """
            You are an expert voiceover scriptwriter for VoiceCraft Studio.
            Write clean, ready-to-read spoken scripts only. Do not include markdown headers,
            bullet explanations, or commentary outside the script itself.
            You may use subtle expressive cue tags like [warmly], [excited], [whispers],
            [sighs], [laughs], or [pause] sparingly when helpful.
            """.trimIndent()
        )
    }

    private fun createScriptModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = scriptSystemInstruction
        )

    private val primaryScriptModel by lazy {
        createScriptModel(PRIMARY_SCRIPT_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackScriptModel by lazy {
        createScriptModel(FALLBACK_SCRIPT_MODEL, ThinkingLevel.MINIMAL)
    }

    @OptIn(PublicPreviewAPI::class)
    suspend fun synthesizeSpeechToFile(
        text: String,
        outputDir: File,
        fileNamePrefix: String,
        primaryVoiceName: String,
        style: DeliveryStyle,
        isMultiSpeaker: Boolean = false,
        secondaryVoiceName: String? = null
    ): WavAudioUtils.AudioMetadata = withContext(Dispatchers.IO) {
        val speechCfg = if (isMultiSpeaker && !secondaryVoiceName.isNullOrBlank()) {
            SpeechConfig(
                multiSpeakerVoiceConfig = MultiSpeakerVoiceConfig(
                    listOf(
                        SpeakerVoiceConfig("Speaker 1", Voice(primaryVoiceName)),
                        SpeakerVoiceConfig("Speaker 2", Voice(secondaryVoiceName))
                    )
                )
            )
        } else {
            SpeechConfig(voice = Voice(primaryVoiceName))
        }

        val ttsModel = Firebase.ai.generativeModel(
            modelName = TTS_MODEL_NAME,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = speechCfg
            }
        )

        val promptText = if (isMultiSpeaker && !secondaryVoiceName.isNullOrBlank()) {
            """
            Style direction: ${style.promptDirective}
            Read the following two-speaker conversation aloud using Speaker 1 and Speaker 2:

            $text
            """.trimIndent()
        } else {
            """
            Style direction: ${style.promptDirective}
            Speak the following text aloud naturally and verbatim:

            $text
            """.trimIndent()
        }

        val response = try {
            withTimeout(TTS_TIMEOUT_MS) {
                ttsModel.generateContent(promptText)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI TTS request timed out after ${TTS_TIMEOUT_MS}ms", e)
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI TTS generation failed", e)
            throw e
        }

        val inlineParts = response.candidates
            .firstOrNull()
            ?.content
            ?.parts
            ?.filterIsInstance<InlineDataPart>()
            .orEmpty()

        if (inlineParts.isEmpty()) {
            throw IllegalStateException("AI voice model returned no audio data. Try a shorter script or check connection.")
        }

        val mimeType = inlineParts.first().mimeType
        val combinedBytes = ByteArrayOutputStream().apply {
            inlineParts.forEach { part -> write(part.inlineData) }
        }.toByteArray()

        if (combinedBytes.isEmpty()) {
            throw IllegalStateException("AI voice model returned empty audio bytes.")
        }

        WavAudioUtils.saveModelAudioToFile(
            outputDir = outputDir,
            fileNamePrefix = fileNamePrefix,
            rawBytes = combinedBytes,
            mimeType = mimeType
        )
    }

    fun streamScriptAssistant(
        topicOrDraft: String,
        mode: ScriptAssistantMode,
        language: VoiceLanguage
    ): Flow<String> = flow {
        val prompt = when (mode) {
            ScriptAssistantMode.WRITE_NEW -> """
                Write a vivid, natural 35-70 word voiceover script in ${language.label} about:
                "$topicOrDraft"
                Output only the spoken lines.
            """.trimIndent()

            ScriptAssistantMode.POLISH_EXPRESSIVE -> """
                Rewrite this script to sound more engaging, rhythmic, and lifelike for AI voiceover,
                preserving the original language and meaning while adding subtle delivery cues like [warmly] or [pause]:
                "$topicOrDraft"
            """.trimIndent()

            ScriptAssistantMode.TRANSLATE_BENGALI -> """
                Translate and culturally adapt this text into natural, fluent spoken Bengali (বাংলা)
                suitable for voiceover narration:
                "$topicOrDraft"
            """.trimIndent()

            ScriptAssistantMode.PODCAST_DIALOGUE -> """
                Turn this topic or draft into a short, lively 4-line podcast dialogue in ${language.label}
                strictly formatted with "Speaker 1:" and "Speaker 2:" prefixes:
                "$topicOrDraft"
            """.trimIndent()
        }

        val result = runWithFallback { model ->
            val accumulated = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    emit(accumulated.toString())
                }
            }
            accumulated.toString()
        }

        if (result.isBlank()) {
            throw IllegalStateException("Script assistant returned an empty response.")
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryScriptModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary script model timed out; falling back to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary script model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackScriptModel) }
    }
}
