package com.example.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ai.AiVoiceService
import com.example.audio.AudioPlayerController
import com.example.audio.AudioStorageExporter
import com.example.audio.DeviceTtsSynthesizer
import com.example.audio.DownloadResult
import com.example.audio.PlaybackState
import com.example.data.ClipRepository
import com.example.data.StudioPreferences
import com.example.data.StudioPreferencesRepository
import com.example.data.local.GeneratedClipEntity
import com.example.data.local.VoiceCraftDatabase
import com.example.model.DeliveryStyle
import com.example.model.DeviceVoiceOption
import com.example.model.EmotionIntensity
import com.example.model.EmotionMood
import com.example.model.QuickPromptIdea
import com.example.model.ScriptAssistantMode
import com.example.model.VoiceCatalog
import com.example.model.VoiceEngine
import com.example.model.VoiceLanguage
import com.example.model.VoicePersona
import com.example.model.detectEmotionLocally
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

private const val TAG = "MainViewModel"

sealed interface SynthesisUiState {
    data object Idle : SynthesisUiState
    data class Synthesizing(val engineLabel: String) : SynthesisUiState
    data class Success(
        val clip: GeneratedClipEntity,
        val detectedMood: EmotionMood = EmotionMood.NATURAL,
        val wasGeneratedFromPrompt: Boolean = false
    ) : SynthesisUiState
    data class Error(val message: String) : SynthesisUiState
}

sealed interface ScriptAssistantUiState {
    data object Idle : ScriptAssistantUiState
    data class Streaming(val partialText: String) : ScriptAssistantUiState
    data class Completed(val text: String) : ScriptAssistantUiState
    data class Error(val message: String) : ScriptAssistantUiState
}

data class StudioControlsState(
    val scriptText: String = "",
    val isMultiSpeaker: Boolean = false,
    val selectedVoice: VoicePersona = VoiceCatalog.personas.first(),
    val secondaryVoice: VoicePersona = VoiceCatalog.personas[1],
    val selectedEngine: VoiceEngine = VoiceEngine.AI_NEURAL,
    val selectedStyle: DeliveryStyle = DeliveryStyle.NATURAL,
    val selectedMood: EmotionMood = EmotionMood.AUTO,
    val emotionIntensity: EmotionIntensity = EmotionIntensity.EXPRESSIVE,
    val autoHumanize: Boolean = true,
    val isHumanizing: Boolean = false,
    val selectedLanguage: VoiceLanguage = VoiceLanguage.BENGALI,
    val deviceVoices: List<DeviceVoiceOption> = emptyList(),
    val selectedDeviceVoiceName: String? = null,
    val devicePitch: Float = 1.0f,
    val deviceSpeed: Float = 1.0f,
    val auditioningVoiceId: String? = null,
    val librarySearchQuery: String = "",
    val favoritesOnly: Boolean = false
)

class MainViewModel(
    private val aiVoiceService: AiVoiceService,
    private val deviceTtsSynthesizer: DeviceTtsSynthesizer,
    private val clipRepository: ClipRepository,
    private val preferencesRepository: StudioPreferencesRepository,
    private val playerController: AudioPlayerController
) : ViewModel() {

    private val _controls = MutableStateFlow(StudioControlsState())
    val controls: StateFlow<StudioControlsState> = _controls.asStateFlow()

    private val _synthesisState = MutableStateFlow<SynthesisUiState>(SynthesisUiState.Idle)
    val synthesisState: StateFlow<SynthesisUiState> = _synthesisState.asStateFlow()

    private val _assistantState = MutableStateFlow<ScriptAssistantUiState>(ScriptAssistantUiState.Idle)
    val assistantState: StateFlow<ScriptAssistantUiState> = _assistantState.asStateFlow()

    data class SafDownloadRequest(
        val sourceFile: File,
        val suggestedFileName: String
    )

    data class SnackbarEvent(
        val message: String,
        val savedUri: Uri? = null,
        val mimeType: String = "audio/wav"
    )

    private val _pendingSafDownload = MutableStateFlow<SafDownloadRequest?>(null)
    val pendingSafDownload: StateFlow<SafDownloadRequest?> = _pendingSafDownload.asStateFlow()

    private val _snackbarEvent = MutableStateFlow<SnackbarEvent?>(null)
    val snackbarEvent: StateFlow<SnackbarEvent?> = _snackbarEvent.asStateFlow()

    val playbackState: StateFlow<PlaybackState> = playerController.playbackState

    val allClips: StateFlow<List<GeneratedClipEntity>> = clipRepository.allClips
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val filteredClips: StateFlow<List<GeneratedClipEntity>> = combine(
        allClips,
        _controls
    ) { clips, ctrl ->
        val query = ctrl.librarySearchQuery.trim().lowercase()
        clips.filter { clip ->
            val matchesFav = !ctrl.favoritesOnly || clip.isFavorite
            val matchesQuery = query.isEmpty() ||
                clip.title.lowercase().contains(query) ||
                clip.scriptText.lowercase().contains(query) ||
                clip.voiceDisplayName.lowercase().contains(query)
            matchesFav && matchesQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    init {
        viewModelScope.launch {
            preferencesRepository.preferences.collect { prefs: StudioPreferences ->
                _controls.update { current ->
                    current.copy(
                        selectedVoice = VoiceCatalog.findById(prefs.selectedVoiceId),
                        secondaryVoice = VoiceCatalog.findById(prefs.secondaryVoiceId),
                        selectedEngine = prefs.selectedEngine,
                        selectedStyle = prefs.selectedStyle,
                        selectedMood = prefs.selectedMood,
                        emotionIntensity = prefs.emotionIntensity,
                        autoHumanize = prefs.autoHumanize,
                        selectedLanguage = prefs.selectedLanguage,
                        devicePitch = prefs.devicePitch,
                        deviceSpeed = prefs.deviceSpeed
                    )
                }
            }
        }
        viewModelScope.launch {
            val voices = deviceTtsSynthesizer.getAvailableVoices()
            _controls.update { current ->
                current.copy(
                    deviceVoices = voices,
                    selectedDeviceVoiceName = current.selectedDeviceVoiceName ?: voices.firstOrNull()?.name
                )
            }
        }
    }

    fun updateScriptText(text: String) {
        _controls.update { it.copy(scriptText = text) }
        if (_synthesisState.value is SynthesisUiState.Error) {
            _synthesisState.value = SynthesisUiState.Idle
        }
    }

    fun clearScript() {
        _controls.update { it.copy(scriptText = "") }
    }

    fun insertTag(tag: String) {
        _controls.update { current ->
            val existing = current.scriptText
            val updated = when {
                existing.isBlank() -> "$tag "
                existing.endsWith(" ") || existing.endsWith("\n") -> "$existing$tag "
                else -> "$existing $tag "
            }
            current.copy(scriptText = updated)
        }
    }

    fun loadQuickPrompt(idea: QuickPromptIdea) {
        _controls.update {
            it.copy(
                scriptText = idea.promptText,
                isMultiSpeaker = idea.isDialogue && it.selectedEngine == VoiceEngine.AI_NEURAL
            )
        }
        if (_synthesisState.value !is SynthesisUiState.Synthesizing) {
            generateSpeech()
        }
    }

    fun loadSampleScript(isDialogue: Boolean = false) {
        val current = _controls.value
        val sample = if (isDialogue) {
            if (current.selectedLanguage == VoiceLanguage.BENGALI) {
                "Speaker 1: আজকের এআই ভয়েস স্টুডিও পডকাস্টে সবাইকে স্বাগতম!\nSpeaker 2: একদম ঠিক, এখন যে কেউ ঘরে বসেই একদম ফ্রি-তে প্রো কোয়ালিটির ভয়েস বানাতে পারবে।"
            } else {
                "Speaker 1: Welcome back to the studio! Have you tried the new free AI voice engine?\nSpeaker 2: Yes! The natural pacing and warmth sound remarkably lifelike."
            }
        } else {
            current.selectedLanguage.sampleText
        }
        _controls.update {
            it.copy(
                scriptText = sample,
                isMultiSpeaker = isDialogue && it.selectedEngine == VoiceEngine.AI_NEURAL
            )
        }
    }

    fun toggleMultiSpeaker(enabled: Boolean) {
        _controls.update { current ->
            val effectiveEngine = if (enabled) VoiceEngine.AI_NEURAL else current.selectedEngine
            current.copy(isMultiSpeaker = enabled, selectedEngine = effectiveEngine)
        }
        if (enabled) {
            viewModelScope.launch { preferencesRepository.updateEngine(VoiceEngine.AI_NEURAL) }
        }
    }

    fun selectPrimaryVoice(persona: VoicePersona) {
        _controls.update { it.copy(selectedVoice = persona) }
        viewModelScope.launch { preferencesRepository.updateSelectedVoice(persona.id) }
    }

    fun selectSecondaryVoice(persona: VoicePersona) {
        _controls.update { it.copy(secondaryVoice = persona) }
        viewModelScope.launch { preferencesRepository.updateSecondaryVoice(persona.id) }
    }

    fun selectEngine(engine: VoiceEngine) {
        _controls.update {
            it.copy(
                selectedEngine = engine,
                isMultiSpeaker = if (engine == VoiceEngine.OFFLINE_DEVICE) false else it.isMultiSpeaker
            )
        }
        viewModelScope.launch { preferencesRepository.updateEngine(engine) }
    }

    fun selectStyle(style: DeliveryStyle) {
        _controls.update { it.copy(selectedStyle = style) }
        viewModelScope.launch { preferencesRepository.updateStyle(style) }
    }

    fun selectMood(mood: EmotionMood) {
        _controls.update { it.copy(selectedMood = mood) }
        viewModelScope.launch { preferencesRepository.updateMood(mood) }
    }

    fun selectIntensity(intensity: EmotionIntensity) {
        _controls.update { it.copy(emotionIntensity = intensity) }
        viewModelScope.launch { preferencesRepository.updateIntensity(intensity) }
    }

    fun toggleAutoHumanize(enabled: Boolean) {
        _controls.update { it.copy(autoHumanize = enabled) }
        viewModelScope.launch { preferencesRepository.updateAutoHumanize(enabled) }
    }

    fun humanizeCurrentScript() {
        val state = _controls.value
        val trimmed = state.scriptText.trim()
        if (trimmed.isEmpty()) {
            _snackbarEvent.value = SnackbarEvent("আগে একটি স্ক্রিপ্ট লিখুন (Enter a script first).")
            return
        }
        if (state.isHumanizing) return

        viewModelScope.launch {
            _controls.update { it.copy(isHumanizing = true) }
            try {
                val humanized = aiVoiceService.humanizeScriptForEmotion(
                    rawText = trimmed,
                    mood = state.selectedMood,
                    intensity = state.emotionIntensity
                )
                _controls.update { it.copy(scriptText = humanized) }
                _snackbarEvent.value = SnackbarEvent("আবেগ ও স্বাভাবিক বিরতি যোগ হয়েছে (${state.selectedMood.shortLabel})")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Humanize script failed", e)
                _snackbarEvent.value = SnackbarEvent(e.localizedMessage ?: "Failed to humanize script.")
            } finally {
                _controls.update { it.copy(isHumanizing = false) }
            }
        }
    }

    fun selectLanguage(language: VoiceLanguage) {
        _controls.update { current ->
            val matchingDeviceVoice = current.deviceVoices.firstOrNull {
                it.localeTag.startsWith(language.code.substringBefore("-"), ignoreCase = true)
            }?.name ?: current.selectedDeviceVoiceName
            current.copy(
                selectedLanguage = language,
                selectedDeviceVoiceName = matchingDeviceVoice
            )
        }
        viewModelScope.launch { preferencesRepository.updateLanguage(language) }
    }

    fun selectDeviceVoice(voiceName: String) {
        _controls.update { it.copy(selectedDeviceVoiceName = voiceName) }
    }

    fun updateDeviceTuning(pitch: Float, speed: Float) {
        _controls.update { it.copy(devicePitch = pitch, deviceSpeed = speed) }
        viewModelScope.launch { preferencesRepository.updateDeviceTuning(pitch, speed) }
    }

    fun updateLibrarySearch(query: String) {
        _controls.update { it.copy(librarySearchQuery = query) }
    }

    fun toggleFavoritesFilter() {
        _controls.update { it.copy(favoritesOnly = !it.favoritesOnly) }
    }

    fun generateSpeech() {
        val state = _controls.value
        val trimmed = state.scriptText.trim()
        if (trimmed.isEmpty()) {
            _synthesisState.value = SynthesisUiState.Error("যেকোনো লেখা বা প্রম্পট লিখুন (Enter text or a prompt first).")
            return
        }

        viewModelScope.launch {
            _synthesisState.value = SynthesisUiState.Synthesizing(state.selectedEngine.label)
            try {
                val timestamp = System.currentTimeMillis()
                val filePrefix = "vc_${timestamp}"

                val spokenText: String
                val resolvedMood: EmotionMood
                val wasPrompt: Boolean

                val metadata = if (state.selectedEngine == VoiceEngine.AI_NEURAL) {
                    val prepared = aiVoiceService.prepareZeroFrictionPerformance(
                        rawInput = trimmed,
                        requestedMood = state.selectedMood,
                        intensity = state.emotionIntensity,
                        language = state.selectedLanguage,
                        autoHumanize = state.autoHumanize,
                        isMultiSpeaker = state.isMultiSpeaker
                    )
                    spokenText = prepared.spokenScript
                    resolvedMood = prepared.resolvedMood
                    wasPrompt = prepared.wasGeneratedFromPrompt

                    aiVoiceService.synthesizeSpeechToFile(
                        text = spokenText,
                        outputDir = clipRepository.audioOutputDir,
                        fileNamePrefix = filePrefix,
                        primaryVoiceName = state.selectedVoice.geminiVoiceName,
                        style = state.selectedStyle,
                        mood = resolvedMood,
                        intensity = state.emotionIntensity,
                        actingNote = prepared.actingNote,
                        isMultiSpeaker = state.isMultiSpeaker,
                        secondaryVoiceName = state.secondaryVoice.geminiVoiceName
                    )
                } else {
                    resolvedMood = if (state.selectedMood == EmotionMood.AUTO) {
                        detectEmotionLocally(trimmed)
                    } else {
                        state.selectedMood
                    }
                    val expandedOffline = expandOfflinePromptIfNeeded(trimmed, resolvedMood, state.selectedLanguage)
                    spokenText = expandedOffline.first
                    wasPrompt = expandedOffline.second

                    val adjustedPitch = (state.devicePitch + resolvedMood.offlinePitchOffset * state.emotionIntensity.offlineScale)
                        .coerceIn(0.6f, 1.5f)
                    val adjustedSpeed = (state.deviceSpeed * (1f + (resolvedMood.offlineSpeedMultiplier - 1f) * state.emotionIntensity.offlineScale))
                        .coerceIn(0.6f, 1.6f)
                    deviceTtsSynthesizer.synthesizeToWavFile(
                        text = spokenText,
                        outputDir = clipRepository.audioOutputDir,
                        fileNamePrefix = filePrefix,
                        languageCode = state.selectedLanguage.code,
                        deviceVoiceName = state.selectedDeviceVoiceName,
                        pitch = adjustedPitch,
                        speechRate = adjustedSpeed
                    )
                }

                val clipTitle = buildClipTitle(spokenText)
                val voiceLabel = if (state.selectedEngine == VoiceEngine.AI_NEURAL) {
                    if (state.isMultiSpeaker) {
                        "${state.selectedVoice.displayName.substringBefore(" (")} & ${state.secondaryVoice.displayName.substringBefore(" (")}"
                    } else {
                        state.selectedVoice.displayName
                    }
                } else {
                    state.deviceVoices.firstOrNull { it.name == state.selectedDeviceVoiceName }
                        ?.displayLabel ?: "Device Voice (${state.selectedLanguage.code})"
                }

                val styleBadge = if (state.selectedEngine == VoiceEngine.AI_NEURAL) {
                    if (state.selectedMood == EmotionMood.AUTO) {
                        "Auto • ${resolvedMood.shortLabel}"
                    } else {
                        "${resolvedMood.shortLabel} • ${state.selectedStyle.label}"
                    }
                } else {
                    if (state.selectedMood == EmotionMood.AUTO) {
                        "Auto • ${resolvedMood.shortLabel}"
                    } else {
                        "${resolvedMood.shortLabel} • ${String.format("%.1f", state.deviceSpeed)}x"
                    }
                }

                val saved = clipRepository.saveClip(
                    GeneratedClipEntity(
                        title = clipTitle,
                        scriptText = spokenText,
                        voiceId = state.selectedVoice.id,
                        voiceDisplayName = voiceLabel,
                        engineType = state.selectedEngine.badge,
                        styleLabel = styleBadge,
                        languageLabel = state.selectedLanguage.label,
                        filePath = metadata.filePath,
                        durationMs = metadata.durationMs,
                        waveformCsv = metadata.waveformCsv,
                        isMultiSpeaker = state.isMultiSpeaker,
                        createdAtMillis = timestamp
                    )
                )

                _synthesisState.value = SynthesisUiState.Success(
                    clip = saved,
                    detectedMood = resolvedMood,
                    wasGeneratedFromPrompt = wasPrompt
                )
                playerController.playNew(saved.id, saved.filePath, saved.durationMs)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Voice synthesis timed out", e)
                _synthesisState.value = SynthesisUiState.Error(
                    "ভয়েস তৈরিতে সময় বেশি লাগছে (Timed out)। ছোট লেখা দিয়ে চেষ্টা করুন অথবা নিচের Offline বাটনে ট্যাপ করুন।"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice synthesis failed", e)
                val rawMessage = e.localizedMessage ?: "Failed to generate speech."
                val friendlyMessage = if (
                    rawMessage.contains("app check", ignoreCase = true) ||
                    rawMessage.contains("403", ignoreCase = true)
                ) {
                    "ফোনে সাইডলোড করা Debug APK থেকে ক্লাউড AI সার্ভার যাচাই (403 App Check) অনুমোদিত নয়। এখনই ভয়েস বানাতে ও ফোনে ডাউনলোড করতে নিচের 'অফলাইন ডিভাইস ভয়েসে বানান' বাটনে ট্যাপ করুন।\n($rawMessage)"
                } else {
                    rawMessage
                }
                _synthesisState.value = SynthesisUiState.Error(friendlyMessage)
            }
        }
    }

    fun retryWithOfflineDevice() {
        selectEngine(VoiceEngine.OFFLINE_DEVICE)
        generateSpeech()
    }

    fun auditionVoice(persona: VoicePersona) {
        viewModelScope.launch {
            _controls.update { it.copy(auditioningVoiceId = persona.id) }
            try {
                val previewDir = File(clipRepository.audioOutputDir, "previews")
                val cachedFile = File(previewDir, "preview_${persona.id}.wav")
                val filePath: String
                val durationMs: Long
                if (cachedFile.exists() && cachedFile.length() > 44L) {
                    filePath = cachedFile.absolutePath
                    durationMs = 0L
                } else {
                    val meta = aiVoiceService.synthesizeSpeechToFile(
                        text = persona.sampleLine,
                        outputDir = previewDir,
                        fileNamePrefix = "preview_${persona.id}",
                        primaryVoiceName = persona.geminiVoiceName,
                        style = DeliveryStyle.NATURAL,
                        isMultiSpeaker = false
                    )
                    filePath = meta.filePath
                    durationMs = meta.durationMs
                }
                playerController.playNew(-persona.id.hashCode().toLong(), filePath, durationMs)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice audition failed for ${persona.id}", e)
                val msg = e.localizedMessage ?: "Check internet connection."
                _snackbarEvent.value = SnackbarEvent("প্রিভিউ প্লে করা যায়নি: $msg")
                _synthesisState.value = SynthesisUiState.Error("Preview failed: $msg")
            } finally {
                _controls.update { it.copy(auditioningVoiceId = null) }
            }
        }
    }

    fun runScriptAssistant(topicOrDraft: String, mode: ScriptAssistantMode) {
        val cleaned = topicOrDraft.trim()
        if (cleaned.isEmpty()) {
            _assistantState.value = ScriptAssistantUiState.Error("Enter a topic or draft first.")
            return
        }

        viewModelScope.launch {
            _assistantState.value = ScriptAssistantUiState.Streaming("")
            try {
                var finalOutput = ""
                aiVoiceService.streamScriptAssistant(
                    topicOrDraft = cleaned,
                    mode = mode,
                    language = _controls.value.selectedLanguage,
                    mood = _controls.value.selectedMood
                ).collect { partial ->
                    finalOutput = partial
                    _assistantState.value = ScriptAssistantUiState.Streaming(partial)
                }
                _assistantState.value = ScriptAssistantUiState.Completed(finalOutput.trim())
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Script assistant timed out", e)
                _assistantState.value = ScriptAssistantUiState.Error("Script assistant timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Script assistant failed", e)
                _assistantState.value = ScriptAssistantUiState.Error(
                    e.localizedMessage ?: "Unable to generate script."
                )
            }
        }
    }

    fun applyAssistantScript(text: String, isDialogueMode: Boolean) {
        _controls.update {
            it.copy(
                scriptText = text,
                isMultiSpeaker = isDialogueMode && it.selectedEngine == VoiceEngine.AI_NEURAL
            )
        }
        _assistantState.value = ScriptAssistantUiState.Idle
    }

    fun resetAssistantState() {
        _assistantState.value = ScriptAssistantUiState.Idle
    }

    fun dismissSynthesisFeedback() {
        _synthesisState.value = SynthesisUiState.Idle
    }

    fun togglePlayClip(clip: GeneratedClipEntity) {
        val file = File(clip.filePath)
        if (!file.exists()) {
            _synthesisState.value = SynthesisUiState.Error("Audio file no longer exists on device.")
            return
        }
        playerController.togglePlay(clip.id, clip.filePath, clip.durationMs)
    }

    fun seekPlayback(fraction: Float) {
        playerController.seekToFraction(fraction)
    }

    fun cyclePlaybackSpeed() {
        val next = when (playerController.playbackState.value.playbackSpeed) {
            1.0f -> 1.25f
            1.25f -> 1.5f
            1.5f -> 0.85f
            else -> 1.0f
        }
        playerController.setPlaybackSpeed(next)
    }

    fun stopPlayback() {
        playerController.stop()
    }

    fun toggleFavorite(clip: GeneratedClipEntity) {
        viewModelScope.launch {
            clipRepository.toggleFavorite(clip.id, clip.isFavorite)
        }
    }

    fun renameClip(clipId: Long, newTitle: String) {
        viewModelScope.launch {
            clipRepository.renameClip(clipId, newTitle)
        }
    }

    fun deleteClip(clip: GeneratedClipEntity) {
        viewModelScope.launch {
            playerController.stopIfPlayingClip(clip.id)
            if ((_synthesisState.value as? SynthesisUiState.Success)?.clip?.id == clip.id) {
                _synthesisState.value = SynthesisUiState.Idle
            }
            clipRepository.deleteClip(clip)
        }
    }

    fun downloadClipToStorage(context: Context, clip: GeneratedClipEntity) {
        val sourceFile = File(clip.filePath)
        downloadFileToStorage(context, sourceFile, clip.title)
    }

    fun downloadVoiceSample(context: Context, persona: VoicePersona) {
        viewModelScope.launch {
            _controls.update { it.copy(auditioningVoiceId = persona.id) }
            try {
                val previewDir = File(clipRepository.audioOutputDir, "previews")
                val cachedFile = File(previewDir, "preview_${persona.id}.wav")
                val targetFile = if (cachedFile.exists() && cachedFile.length() > 44L) {
                    cachedFile
                } else {
                    val meta = aiVoiceService.synthesizeSpeechToFile(
                        text = persona.sampleLine,
                        outputDir = previewDir,
                        fileNamePrefix = "preview_${persona.id}",
                        primaryVoiceName = persona.geminiVoiceName,
                        style = DeliveryStyle.NATURAL,
                        isMultiSpeaker = false
                    )
                    File(meta.filePath)
                }
                downloadFileToStorage(context, targetFile, "${persona.displayName}_Sample")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice sample download failed for ${persona.id}", e)
                _snackbarEvent.value = SnackbarEvent(e.localizedMessage ?: "Failed to download voice sample.")
            } finally {
                _controls.update { it.copy(auditioningVoiceId = null) }
            }
        }
    }

    private fun downloadFileToStorage(context: Context, sourceFile: File, title: String) {
        val appContext = context.applicationContext
        val mime = AudioStorageExporter.resolveMimeType(sourceFile)
        viewModelScope.launch {
            when (val result = AudioStorageExporter.saveClipToPhoneStorage(appContext, sourceFile, title)) {
                is DownloadResult.SavedToDownloads -> {
                    _snackbarEvent.value = SnackbarEvent(
                        message = "✅ ফোনে সেভ হয়েছে: ${result.displayPath}",
                        savedUri = result.savedUri,
                        mimeType = mime
                    )
                }
                is DownloadResult.RequiresSafPicker -> {
                    _pendingSafDownload.value = SafDownloadRequest(
                        sourceFile = sourceFile,
                        suggestedFileName = result.suggestedFileName
                    )
                }
                is DownloadResult.Failed -> {
                    _snackbarEvent.value = SnackbarEvent(result.message)
                }
            }
        }
    }

    fun completeSafDownload(context: Context, destinationUri: Uri?) {
        val request = _pendingSafDownload.value
        _pendingSafDownload.value = null
        if (request == null || destinationUri == null) return

        val appContext = context.applicationContext
        val mime = AudioStorageExporter.resolveMimeType(request.sourceFile)
        viewModelScope.launch {
            val res = AudioStorageExporter.writeToDocumentUri(appContext, request.sourceFile, destinationUri)
            _snackbarEvent.value = res.fold(
                onSuccess = {
                    SnackbarEvent(
                        message = "✅ ফোনের নির্বাচিত ফোল্ডারে সেভ হয়েছে!",
                        savedUri = destinationUri,
                        mimeType = mime
                    )
                },
                onFailure = { SnackbarEvent(it.localizedMessage ?: "Failed to save audio file.") }
            )
        }
    }

    fun openSavedAudioUri(context: Context, uri: Uri, mimeType: String) {
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent.createChooser(viewIntent, "Open Saved Voice"))
        } catch (e: Exception) {
            _snackbarEvent.value = SnackbarEvent("ফাইলটি আপনার ফোনের Files / Downloads ফোল্ডারে সেভ আছে।")
        }
    }

    fun clearSnackbarEvent() {
        _snackbarEvent.value = null
    }

    fun shareClip(context: Context, clip: GeneratedClipEntity) {
        val file = File(clip.filePath)
        if (!file.exists()) {
            _synthesisState.value = SynthesisUiState.Error("Cannot export: audio file missing.")
            return
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val mime = if (file.extension.equals("mp3", ignoreCase = true)) "audio/mpeg" else "audio/wav"
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, clip.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share Voice Clip"))
    }

    private fun expandOfflinePromptIfNeeded(
        rawInput: String,
        mood: EmotionMood,
        language: VoiceLanguage
    ): Pair<String, Boolean> {
        val lower = rawInput.lowercase()
        val isInstruction = Regex("(বলো|তৈরি কর|বানাও|লিখে দাও|শোনাও|ভয়েস তৈরি|গল্প|মেসেজ|create|write|tell me|make a|generate a|story about|speech about)").containsMatchIn(lower)
        if (!isInstruction) return rawInput to false

        val hasBengali = rawInput.any { it in '\u0980'..'\u09FF' } || language == VoiceLanguage.BENGALI
        val expanded = if (hasBengali) {
            when (mood) {
                EmotionMood.SAD_HEARTFELT -> "জানো তো… বাইরের ওই বৃষ্টির শব্দ শুনলেই মনটা কেমন যেন ভারী হয়ে ওঠে। কিছু মানুষের শূন্যতা সময় পেরোলেও আর ভরে না, শুধু বুকের ভেতর নিঃশব্দে বেঁচে থাকে।"
                EmotionMood.ROMANTIC_TENDER -> "শোনো… হাজারো ব্যস্ততার মাঝেও তোমার একটা ছোট্ট হাসি আমার পুরো দিনটাকে বদলে দেয়। পাশে থেকো সবসময়, ঠিক এইভাবেই।"
                EmotionMood.MOTIVATED_BOLD -> "শোনো, আজ হয়তো পথটা কঠিন লাগছে, কিন্তু তুমি থেমে যেও না! নিজের ওপর বিশ্বাস রাখো—তোমার ভেতরের শক্তিই একদিন তোমার সব স্বপ্ন সত্যি করবে!"
                EmotionMood.FEARFUL_SUSPENSE -> "মাঝরাতে ঘরের সব আলো নিভে যাওয়ার পর… জানালার বাইরে যেন কারো চাপা নিঃশ্বাস শোনা যাচ্ছে। একদম নড়বে না… কেউ যেন খুব কাছ থেকে তাকিয়ে আছে।"
                EmotionMood.JOYFUL, EmotionMood.EXCITED_AMAZED -> "দারুণ খবর! এতদিনের অপেক্ষার পর অবশেষে আজ সেই সুন্দর দিনটা এসে গেছে! সবার সাথে এই আনন্দ ভাগ করে নিতে মনটা সত্যিই ভরে উঠছে!"
                EmotionMood.PEACEFUL_CALM -> "একটা গভীর নিঃশ্বাস নাও… সব চিন্তা কিছুক্ষণের জন্য সরিয়ে রাখো। এই শান্ত নীরবতায় মনটাকে একটু বিশ্রাম দাও।"
                EmotionMood.ANGRY_INTENSE -> "অনেক হয়েছে! আর চুপ করে মেনে নেওয়া সম্ভব নয়। সত্যি আর ন্যায়ের পক্ষে এবার স্পষ্টভাবে কথা বলতেই হবে!"
                else -> "হ্যালো, কেমন আছো? আজকের দিনটা বেশ সুন্দর, তাই ভাবলাম তোমার সাথে কিছু মনের কথা ভাগ করে নিই।"
            }
        } else {
            when (mood) {
                EmotionMood.SAD_HEARTFELT -> "You know… listening to the rain outside always brings back quiet memories. Some people leave a silence behind that time never truly fills."
                EmotionMood.ROMANTIC_TENDER -> "Listen closely… even on the busiest days, one thought of your smile makes everything feel lighter. Stay right here with me."
                EmotionMood.MOTIVATED_BOLD -> "Stop doubting yourself! Every step you take today, even when nobody is watching, is building the strength you need to win tomorrow."
                EmotionMood.FEARFUL_SUSPENSE -> "Did you hear that? Right outside the window… footsteps in the dark, stopping right at our door."
                EmotionMood.JOYFUL, EmotionMood.EXCITED_AMAZED -> "Amazing news! After all that hard work, today is finally our moment to celebrate and smile from the heart!"
                EmotionMood.PEACEFUL_CALM -> "Take a slow breath in… let your shoulders drop, and allow this quiet moment to bring you peace."
                else -> "Hey there! I am speaking in a natural, conversational human voice—ready for whatever story you want to bring to life."
            }
        }
        return expanded to true
    }

    private fun buildClipTitle(text: String): String {
        val clean = text
            .replace(Regex("\\[[^\\]]+]|<[^>]+>"), "")
            .replace(Regex("Speaker\\s*[12]:", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        return if (clean.length <= 36) clean.ifBlank { "Untitled Voice Clip" }
        else clean.take(36).trimEnd() + "…"
    }

    override fun onCleared() {
        super.onCleared()
        playerController.release()
        deviceTtsSynthesizer.shutdown()
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val appContext = context.applicationContext
            val db = VoiceCraftDatabase.getInstance(appContext)
            return MainViewModel(
                aiVoiceService = AiVoiceService(),
                deviceTtsSynthesizer = DeviceTtsSynthesizer(appContext),
                clipRepository = ClipRepository(appContext, db.generatedClipDao()),
                preferencesRepository = StudioPreferencesRepository(appContext),
                playerController = AudioPlayerController()
            ) as T
        }
    }
}
