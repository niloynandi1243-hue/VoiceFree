package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.DeliveryStyle
import com.example.model.EmotionIntensity
import com.example.model.EmotionMood
import com.example.model.VoiceEngine
import com.example.model.VoiceLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(name = "voicecraft_prefs")

data class StudioPreferences(
    val selectedVoiceId: String = "kore",
    val secondaryVoiceId: String = "charon",
    val selectedEngine: VoiceEngine = VoiceEngine.AI_NEURAL,
    val selectedStyle: DeliveryStyle = DeliveryStyle.NATURAL,
    val selectedMood: EmotionMood = EmotionMood.NATURAL,
    val emotionIntensity: EmotionIntensity = EmotionIntensity.EXPRESSIVE,
    val autoHumanize: Boolean = false,
    val selectedLanguage: VoiceLanguage = VoiceLanguage.BENGALI,
    val devicePitch: Float = 1.0f,
    val deviceSpeed: Float = 1.0f
)

class StudioPreferencesRepository(private val context: Context) {
    private object Keys {
        val VOICE_ID = stringPreferencesKey("selected_voice_id")
        val SECONDARY_VOICE_ID = stringPreferencesKey("secondary_voice_id")
        val ENGINE = stringPreferencesKey("selected_engine")
        val STYLE = stringPreferencesKey("selected_style")
        val MOOD = stringPreferencesKey("selected_mood")
        val INTENSITY = stringPreferencesKey("emotion_intensity")
        val AUTO_HUMANIZE = booleanPreferencesKey("auto_humanize")
        val LANGUAGE = stringPreferencesKey("selected_language")
        val PITCH = floatPreferencesKey("device_pitch")
        val SPEED = floatPreferencesKey("device_speed")
    }

    val preferences: Flow<StudioPreferences> = context.studioDataStore.data.map { prefs ->
        StudioPreferences(
            selectedVoiceId = prefs[Keys.VOICE_ID] ?: "kore",
            secondaryVoiceId = prefs[Keys.SECONDARY_VOICE_ID] ?: "charon",
            selectedEngine = prefs[Keys.ENGINE]?.let { name ->
                VoiceEngine.entries.firstOrNull { it.name == name }
            } ?: VoiceEngine.AI_NEURAL,
            selectedStyle = prefs[Keys.STYLE]?.let { id ->
                DeliveryStyle.entries.firstOrNull { it.id == id }
            } ?: DeliveryStyle.NATURAL,
            selectedMood = prefs[Keys.MOOD]?.let { id ->
                EmotionMood.entries.firstOrNull { it.id == id }
            } ?: EmotionMood.NATURAL,
            emotionIntensity = prefs[Keys.INTENSITY]?.let { id ->
                EmotionIntensity.entries.firstOrNull { it.id == id }
            } ?: EmotionIntensity.EXPRESSIVE,
            autoHumanize = prefs[Keys.AUTO_HUMANIZE] ?: false,
            selectedLanguage = prefs[Keys.LANGUAGE]?.let { code ->
                VoiceLanguage.entries.firstOrNull { it.code == code }
            } ?: VoiceLanguage.BENGALI,
            devicePitch = prefs[Keys.PITCH] ?: 1.0f,
            deviceSpeed = prefs[Keys.SPEED] ?: 1.0f
        )
    }

    suspend fun updateSelectedVoice(voiceId: String) {
        context.studioDataStore.edit { it[Keys.VOICE_ID] = voiceId }
    }

    suspend fun updateSecondaryVoice(voiceId: String) {
        context.studioDataStore.edit { it[Keys.SECONDARY_VOICE_ID] = voiceId }
    }

    suspend fun updateEngine(engine: VoiceEngine) {
        context.studioDataStore.edit { it[Keys.ENGINE] = engine.name }
    }

    suspend fun updateStyle(style: DeliveryStyle) {
        context.studioDataStore.edit { it[Keys.STYLE] = style.id }
    }

    suspend fun updateMood(mood: EmotionMood) {
        context.studioDataStore.edit { it[Keys.MOOD] = mood.id }
    }

    suspend fun updateIntensity(intensity: EmotionIntensity) {
        context.studioDataStore.edit { it[Keys.INTENSITY] = intensity.id }
    }

    suspend fun updateAutoHumanize(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.AUTO_HUMANIZE] = enabled }
    }

    suspend fun updateLanguage(language: VoiceLanguage) {
        context.studioDataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun updateDeviceTuning(pitch: Float, speed: Float) {
        context.studioDataStore.edit {
            it[Keys.PITCH] = pitch
            it[Keys.SPEED] = speed
        }
    }
}
