package com.example.audio

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.model.DeviceVoiceOption
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class DeviceTtsSynthesizer(context: Context) {
    private val appContext = context.applicationContext
    private val readyDeferred = CompletableDeferred<Boolean>()
    private var tts: TextToSpeech? = null

    init {
        tts = TextToSpeech(appContext) { status ->
            readyDeferred.complete(status == TextToSpeech.SUCCESS)
        }
    }

    private suspend fun ensureReady(): TextToSpeech {
        val ok = withTimeout(6_000L) { readyDeferred.await() }
        val engine = tts
        if (!ok || engine == null) {
            throw IllegalStateException("On-device TextToSpeech engine is unavailable on this device.")
        }
        return engine
    }

    suspend fun getAvailableVoices(): List<DeviceVoiceOption> = withContext(Dispatchers.Default) {
        try {
            val engine = ensureReady()
            val voices: Set<Voice> = engine.voices.orEmpty()
            voices
                .filter { !it.isNetworkConnectionRequired }
                .sortedWith(
                    compareBy<Voice>(
                        {
                            when (it.locale.language) {
                                "bn" -> 0
                                "en" -> 1
                                "hi" -> 2
                                else -> 3
                            }
                        },
                        { it.locale.displayName },
                        { it.name }
                    )
                )
                .take(30)
                .map { voice ->
                    val tag = voice.locale.toLanguageTag()
                    val shortName = voice.name
                        .substringAfterLast("#")
                        .substringBefore("-local")
                        .replace('_', ' ')
                    DeviceVoiceOption(
                        name = voice.name,
                        localeTag = tag,
                        displayLabel = "${voice.locale.displayLanguage} (${voice.locale.country.ifBlank { tag }}) • $shortName"
                    )
                }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun synthesizeToWavFile(
        text: String,
        outputDir: File,
        fileNamePrefix: String,
        languageCode: String,
        deviceVoiceName: String?,
        pitch: Float,
        speechRate: Float
    ): WavAudioUtils.AudioMetadata = withContext(Dispatchers.IO) {
        val engine = ensureReady()
        if (!outputDir.exists()) {
            outputDir.mkdirs()
        }
        val outFile = File(outputDir, "${fileNamePrefix}.wav")

        val selectedVoice = deviceVoiceName?.let { target ->
            engine.voices?.firstOrNull { it.name == target }
        }
        if (selectedVoice != null) {
            engine.voice = selectedVoice
        } else {
            val primaryLocale = Locale.forLanguageTag(languageCode)
            val langPrefix = primaryLocale.language.lowercase()
            val installedMatch = engine.voices
                ?.filter { !it.isNetworkConnectionRequired && it.locale.language.equals(langPrefix, ignoreCase = true) }
                ?.firstOrNull()
            when {
                engine.setLanguage(primaryLocale) !in listOf(TextToSpeech.LANG_MISSING_DATA, TextToSpeech.LANG_NOT_SUPPORTED) -> Unit
                installedMatch != null -> engine.voice = installedMatch
                langPrefix == "bn" && engine.setLanguage(Locale("bn", "IN")) !in listOf(TextToSpeech.LANG_MISSING_DATA, TextToSpeech.LANG_NOT_SUPPORTED) -> Unit
                langPrefix == "bn" && engine.setLanguage(Locale("bn")) !in listOf(TextToSpeech.LANG_MISSING_DATA, TextToSpeech.LANG_NOT_SUPPORTED) -> Unit
                else -> engine.language = Locale.US
            }
        }

        engine.setPitch(pitch.coerceIn(0.6f, 1.6f))
        engine.setSpeechRate(speechRate.coerceIn(0.6f, 1.8f))

        val cleanSpeechText = text
            .replace(Regex("[\\[<](?:short )?pause[\\]>]|[\\[<]deep breath[\\]>]|[\\[<]sighs?[^\\]>]*[\\]>]\\s*", RegexOption.IGNORE_CASE), ", ")
            .replace(Regex("\\[[^\\]]+]|<[^>]+>"), "")
            .replace(Regex("Speaker\\s*[12]:", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifBlank { text }

        val utteranceId = UUID.randomUUID().toString()
        withTimeout(30_000L) {
            suspendCancellableCoroutine<Unit> { cont ->
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}

                    override fun onDone(id: String?) {
                        if (id == utteranceId && cont.isActive) {
                            cont.resume(Unit)
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) {
                        if (id == utteranceId && cont.isActive) {
                            cont.resumeWithException(IllegalStateException("Offline voice synthesis failed."))
                        }
                    }

                    override fun onError(id: String?, errorCode: Int) {
                        if (id == utteranceId && cont.isActive) {
                            cont.resumeWithException(
                                IllegalStateException("Offline voice synthesis failed (code $errorCode).")
                            )
                        }
                    }
                })

                val params = Bundle()
                val queueResult = engine.synthesizeToFile(cleanSpeechText, params, outFile, utteranceId)
                if (queueResult != TextToSpeech.SUCCESS && cont.isActive) {
                    cont.resumeWithException(
                        IllegalStateException("Could not queue offline speech synthesis.")
                    )
                }

                cont.invokeOnCancellation {
                    try {
                        engine.stop()
                    } catch (_: Exception) {
                    }
                }
            }
        }

        if (!outFile.exists() || outFile.length() <= 44L) {
            throw IllegalStateException("Offline device voice did not produce audio output. Try switching to AI Neural Voice or installing a device voice pack.")
        }

        WavAudioUtils.inspectExistingWavFile(outFile)
    }

    fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
    }
}
