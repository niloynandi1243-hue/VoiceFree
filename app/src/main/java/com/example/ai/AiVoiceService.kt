package com.example.ai

import android.util.Log
import com.example.audio.WavAudioUtils
import com.example.model.DeliveryStyle
import com.example.model.EmotionIntensity
import com.example.model.EmotionMood
import com.example.model.ScriptAssistantMode
import com.example.model.VoiceLanguage
import com.example.model.detectEmotionLocally
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.MultiSpeakerVoiceConfig
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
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
import org.json.JSONObject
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

private val CONCRETE_MOOD_NAMES = EmotionMood.entries
    .filter { it != EmotionMood.AUTO }
    .map { it.name }

class AiVoiceService {

    data class PreparedPerformance(
        val spokenScript: String,
        val resolvedMood: EmotionMood,
        val actingNote: String,
        val wasGeneratedFromPrompt: Boolean
    )

    private val scriptSystemInstruction = content {
        text(
            """
            You are an expert voiceover director and scriptwriter for VoiceCraft Studio.
            Write clean, ready-to-read spoken scripts only. Never add markdown headers,
            explanations, or commentary outside the script itself.
            Use natural human vocal cues sparingly when appropriate, such as [warmly],
            [sighs], [laughs], [whispers], [deep breath], [excited], or [short pause],
            while keeping the spoken text natural in its original language.
            """.trimIndent()
        )
    }

    private fun createScriptModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                maxOutputTokens = 2048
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

    private val fastDirectorModel by lazy {
        createScriptModel(FALLBACK_SCRIPT_MODEL, ThinkingLevel.MINIMAL)
    }

    private val directorSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "detectedMood" to Schema.enumeration(
                    values = CONCRETE_MOOD_NAMES,
                    description = "Best matching human emotion mood for the voice performance"
                ),
                "isPromptInstruction" to Schema.boolean(
                    description = "True if the user gave an instruction/request to write or tell something; false if they entered a ready script to read aloud"
                ),
                "spokenScript" to Schema.string(
                    description = "The final natural spoken script in the target language with subtle inline audio cues like [sighs], [warmly], [whispers], or [short pause]"
                ),
                "actingNote" to Schema.string(
                    description = "Concise one-sentence voice acting direction describing tone, breath, and emotional state"
                )
            )
        )
    }

    private fun createDirectorModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = directorSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryDirectorModel by lazy {
        createDirectorModel(PRIMARY_SCRIPT_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackDirectorModel by lazy {
        createDirectorModel(FALLBACK_SCRIPT_MODEL, ThinkingLevel.MINIMAL)
    }

    suspend fun prepareZeroFrictionPerformance(
        rawInput: String,
        requestedMood: EmotionMood,
        intensity: EmotionIntensity,
        language: VoiceLanguage,
        autoHumanize: Boolean,
        isMultiSpeaker: Boolean
    ): PreparedPerformance {
        val cleaned = rawInput.trim()
        val fallbackMood = if (requestedMood == EmotionMood.AUTO) {
            detectEmotionLocally(cleaned)
        } else {
            requestedMood
        }

        if (cleaned.isEmpty()) {
            return PreparedPerformance(
                spokenScript = cleaned,
                resolvedMood = fallbackMood,
                actingNote = fallbackMood.prosodyDirective,
                wasGeneratedFromPrompt = false
            )
        }

        val moodInstruction = if (requestedMood == EmotionMood.AUTO) {
            "Analyze the feeling, context, and emotional state of the user input and pick the single best detectedMood."
        } else {
            "Set detectedMood to \"${requestedMood.name}\" and follow its emotional tone (${requestedMood.prosodyDirective})."
        }

        val dialogueRule = if (isMultiSpeaker) {
            "Format the spokenScript strictly as a two-speaker dialogue using 'Speaker 1:' and 'Speaker 2:' prefixes."
        } else {
            "Write a natural single-speaker voiceover without speaker prefixes."
        }

        val humanizeRule = if (autoHumanize) {
            "Subtly weave in 1 to 3 natural human expression tags such as [sighs], [warmly], [laughs], [whispers], [deep breath], [excited], or [short pause] and natural ellipses (…) ONLY where a real living human feels emotion or pauses to breathe."
        } else {
            "Preserve the user's phrasing without adding extra bracket tags."
        }

        val directorPrompt = """
            You are an ElevenLabs-style AI Voice Director. Turn ANY user input into an effortlessly lifelike human voice script.

            Rule 1 (Prompt vs Script detection):
            - Set isPromptInstruction = true when the user writes an idea, request, or prompt asking to create/tell/say something (e.g., "একটা দুঃখের গল্প বলো", "বৃষ্টির রাত নিয়ে আবেগী কথা বলো", "create a romantic message", "tell a suspense story", "make a 2-speaker podcast"). Write a vivid, deeply human 35-65 word spokenScript in the requested or implied language (default ${language.label} if unspecified). $dialogueRule $humanizeRule
            - Set isPromptInstruction = false when the user writes actual dialogue, story lines, or sentences meant to be spoken directly. Keep all original words and language intact, and $humanizeRule

            Rule 2 (Emotion):
            $moodInstruction
            Emotional depth: ${intensity.label} — ${intensity.directive}

            User input:
            $cleaned
        """.trimIndent()

        val rawJson = try {
            runWithFallback(
                primary = primaryDirectorModel,
                fallback = fallbackDirectorModel
            ) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(directorPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString().trim()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                val msg = e.message.orEmpty().lowercase()
                if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                    throw e
                }
            }
            Log.w(TAG, "Director call failed; falling back to local emotion detection", e)
            return PreparedPerformance(
                spokenScript = cleaned,
                resolvedMood = fallbackMood,
                actingNote = fallbackMood.prosodyDirective,
                wasGeneratedFromPrompt = false
            )
        }

        if (rawJson.isBlank()) {
            return PreparedPerformance(
                spokenScript = cleaned,
                resolvedMood = fallbackMood,
                actingNote = fallbackMood.prosodyDirective,
                wasGeneratedFromPrompt = false
            )
        }

        return try {
            val obj = JSONObject(rawJson)
            val moodName = obj.optString("detectedMood", fallbackMood.name).trim().uppercase()
            val resolvedMood = if (requestedMood != EmotionMood.AUTO) {
                requestedMood
            } else {
                EmotionMood.entries.firstOrNull {
                    it != EmotionMood.AUTO && (it.name == moodName || it.id.equals(moodName, ignoreCase = true))
                } ?: fallbackMood
            }
            val isPrompt = obj.optBoolean("isPromptInstruction", false)
            val script = obj.optString("spokenScript", cleaned).trim().ifBlank { cleaned }
            val actingNote = obj.optString("actingNote", resolvedMood.prosodyDirective)
                .trim()
                .ifBlank { resolvedMood.prosodyDirective }

            PreparedPerformance(
                spokenScript = script,
                resolvedMood = resolvedMood,
                actingNote = actingNote,
                wasGeneratedFromPrompt = isPrompt
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse director JSON; using original input", e)
            PreparedPerformance(
                spokenScript = cleaned,
                resolvedMood = fallbackMood,
                actingNote = fallbackMood.prosodyDirective,
                wasGeneratedFromPrompt = false
            )
        }
    }

    suspend fun humanizeScriptForEmotion(
        rawText: String,
        mood: EmotionMood,
        intensity: EmotionIntensity
    ): String {
        val cleaned = rawText.trim()
        if (cleaned.isEmpty()) return rawText
        val targetMood = if (mood == EmotionMood.AUTO) detectEmotionLocally(cleaned) else mood

        val prompt = """
            Prepare the following spoken text so a neural TTS voice performs it like a real human being
            feeling "${targetMood.shortLabel}" (${targetMood.prosodyDirective}) at "${intensity.label}" intensity.
            Rules:
            - Keep the exact language (e.g., Bengali, English, Hindi) and all original meaning/words intact.
            - Insert 1 to 4 natural human punctuation/vocal cues such as ellipses (…), [short pause], [sighs],
              [warmly], [deep breath], or [whispers] ONLY where a real human speaker would breathe or feel emotion.
            - Return ONLY the prepared spoken text with no explanation or quotes.

            Text:
            $cleaned
        """.trimIndent()

        return runWithFallback(
            primary = primaryScriptModel,
            fallback = fastDirectorModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString().trim().ifBlank { cleaned }
        }
    }

    @OptIn(PublicPreviewAPI::class)
    suspend fun synthesizeSpeechToFile(
        text: String,
        outputDir: File,
        fileNamePrefix: String,
        primaryVoiceName: String,
        style: DeliveryStyle,
        mood: EmotionMood = EmotionMood.NATURAL,
        intensity: EmotionIntensity = EmotionIntensity.EXPRESSIVE,
        actingNote: String? = null,
        isMultiSpeaker: Boolean = false,
        secondaryVoiceName: String? = null
    ): WavAudioUtils.AudioMetadata = withContext(Dispatchers.IO) {
        val effectiveMood = if (mood == EmotionMood.AUTO) detectEmotionLocally(text) else mood
        val hasBothSpeakers = text.contains("Speaker 1:", ignoreCase = true) &&
            text.contains("Speaker 2:", ignoreCase = true)
        val useMultiSpeaker = isMultiSpeaker && !secondaryVoiceName.isNullOrBlank() && hasBothSpeakers

        val speechCfg = if (useMultiSpeaker) {
            SpeechConfig(
                multiSpeakerVoiceConfig = MultiSpeakerVoiceConfig(
                    listOf(
                        SpeakerVoiceConfig("Speaker 1", Voice(primaryVoiceName)),
                        SpeakerVoiceConfig("Speaker 2", Voice(secondaryVoiceName!!))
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

        val sceneDirection = actingNote?.takeIf { it.isNotBlank() } ?: effectiveMood.prosodyDirective
        val promptText = if (useMultiSpeaker) {
            """
            # AUDIO PROFILE: Natural Human Conversation
            ## DIRECTOR'S NOTES
            Emotion: ${effectiveMood.shortLabel} — $sceneDirection
            Intensity: ${intensity.label} — ${intensity.directive}
            Style: ${style.promptDirective}
            Performance: Deliver as two real living people speaking naturally with organic breath, heartfelt emotion, and realistic turn-taking. Perform only the lines under TRANSCRIPT.

            #### TRANSCRIPT
            $text
            """.trimIndent()
        } else {
            """
            # AUDIO PROFILE: Natural Human Voice
            ## DIRECTOR'S NOTES
            Emotion: ${effectiveMood.shortLabel} — $sceneDirection
            Intensity: ${intensity.label} — ${intensity.directive}
            Style: ${style.promptDirective}
            Performance: Perform like a real living person speaking naturally with authentic breath, emotional warmth, subtle pitch inflection, and organic pauses. Speak only the lines under TRANSCRIPT verbatim.

            #### TRANSCRIPT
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
        language: VoiceLanguage,
        mood: EmotionMood = EmotionMood.NATURAL
    ): Flow<String> = flow {
        val prompt = when (mode) {
            ScriptAssistantMode.HUMANIZE_EMOTION -> """
                Analyze the emotional feeling and state of mind of this text, and adapt it so a voice actor
                performs it like a deeply real human feeling "${mood.shortLabel}" (${mood.prosodyDirective}).
                Keep the same language and core words, adding natural breath pauses (…) and subtle cues like
                [sighs softly], [warmly], [whispers], or [pause] where a real person would pause or feel emotion:
                "$topicOrDraft"
            """.trimIndent()

            ScriptAssistantMode.WRITE_NEW -> """
                Write a vivid, deeply human 35-70 word voiceover script in ${language.label} with a "${mood.shortLabel}"
                emotional tone (${mood.prosodyDirective}) about:
                "$topicOrDraft"
                Output only the spoken lines with subtle human cues like [pause] or [warmly] if fitting.
            """.trimIndent()

            ScriptAssistantMode.POLISH_EXPRESSIVE -> """
                Rewrite this script to sound like a real emotional human speaker, preserving the original language
                and meaning while adding subtle delivery cues like [warmly], [sighs softly], or [pause]:
                "$topicOrDraft"
            """.trimIndent()

            ScriptAssistantMode.TRANSLATE_BENGALI -> """
                Translate and culturally adapt this text into natural, heartfelt spoken Bengali (বাংলা)
                suitable for an emotional human voiceover:
                "$topicOrDraft"
            """.trimIndent()

            ScriptAssistantMode.PODCAST_DIALOGUE -> """
                Turn this topic or draft into a short, lively 4-line human conversation in ${language.label}
                strictly formatted with "Speaker 1:" and "Speaker 2:" prefixes, reflecting natural emotion:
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
    ): T = runWithFallback(primaryScriptModel, fallbackScriptModel, block)

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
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
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }
}
