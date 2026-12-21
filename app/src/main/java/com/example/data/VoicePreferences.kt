package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.voiceDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "personal_ai_prefs"
)

enum class SpeechLanguage(
    val bcp47: String,
    val label: String,
    val sttLocaleTag: String,
    val ttsLanguage: String,
    val ttsCountry: String
) {
    ENGLISH_IN(
        bcp47 = "en-IN",
        label = "EN",
        sttLocaleTag = "en-IN",
        ttsLanguage = "en",
        ttsCountry = "IN"
    ),
    TAMIL_IN(
        bcp47 = "ta-IN",
        label = "TA",
        sttLocaleTag = "ta-IN",
        ttsLanguage = "ta",
        ttsCountry = "IN"
    ),
    TANGLISH(
        bcp47 = "ta-IN-tanglish",
        label = "Tanglish",
        sttLocaleTag = "ta-IN",
        ttsLanguage = "ta",
        ttsCountry = "IN"
    );

    fun next(): SpeechLanguage = when (this) {
        ENGLISH_IN -> TAMIL_IN
        TAMIL_IN -> TANGLISH
        TANGLISH -> ENGLISH_IN
    }

    companion object {
        fun fromCode(code: String?): SpeechLanguage =
            entries.firstOrNull { it.bcp47 == code } ?: TANGLISH
    }
}

fun resolveDisplayNameForLanguage(rawName: String, language: SpeechLanguage): String {
    val clean = rawName.trim()
    if (clean.isEmpty()) return ""
    return if (language == SpeechLanguage.TAMIL_IN && clean.equals("Sriram", ignoreCase = true)) {
        "ஸ்ரீராம்"
    } else {
        clean
    }
}

enum class VoiceStyle(val id: String, val label: String) {
    DEVICE_TTS("device_tts", "Device TTS"),
    GEMINI_LIVE("gemini_live", "Gemini Live Voice");

    companion object {
        fun fromId(id: String?): VoiceStyle =
            entries.firstOrNull { it.id == id } ?: DEVICE_TTS
    }
}

enum class GeminiVoice(val voiceName: String, val label: String) {
    AOEDE("Aoede", "Aoede"),
    PUCK("Puck", "Puck"),
    KORE("Kore", "Kore"),
    CHARON("Charon", "Charon");

    companion object {
        fun fromName(name: String?): GeminiVoice =
            entries.firstOrNull { it.voiceName.equals(name, ignoreCase = true) } ?: AOEDE
    }
}

enum class PanguPersona(val id: String, val label: String) {
    NORMAL("normal", "Normal Pangu"),
    STUDY_MENTOR("study_mentor", "Study Mentor"),
    MASS_MODE("mass_mode", "Mass Mode");

    companion object {
        fun fromId(id: String?): PanguPersona =
            entries.firstOrNull { it.id == id } ?: NORMAL
    }
}

const val DEFAULT_TTS_RATE = 1.0f
const val DEFAULT_TTS_PITCH = 1.0f
const val DEFAULT_WEATHER_CITY = "Madurai"

data class VoicePreferences(
    val autoGreetOnUnlock: Boolean = false,
    val readNotificationsAloud: Boolean = true,
    val privacyModeEarphonesOnly: Boolean = false,
    val liveConversationMode: Boolean = true,
    val briefModeEnabled: Boolean = false,
    val batteryAlertsEnabled: Boolean = true,
    val announceIncomingCalls: Boolean = false,
    val userName: String = "",
    val isOnboardingDone: Boolean = false,
    val speechLanguage: SpeechLanguage = SpeechLanguage.TANGLISH,
    val voiceStyle: VoiceStyle = VoiceStyle.DEVICE_TTS,
    val geminiVoice: GeminiVoice = GeminiVoice.AOEDE,
    val speechRate: Float = DEFAULT_TTS_RATE,
    val speechPitch: Float = DEFAULT_TTS_PITCH,
    val persona: PanguPersona = PanguPersona.NORMAL,
    val weatherCity: String = DEFAULT_WEATHER_CITY
)

class VoicePreferencesRepository(private val context: Context) {
    private object Keys {
        val AUTO_GREET = booleanPreferencesKey("auto_greet_on_unlock")
        val READ_NOTIFICATIONS = booleanPreferencesKey("read_notifications_aloud")
        val PRIVACY_MODE = booleanPreferencesKey("privacy_mode_earphones_only")
        val LIVE_CONVERSATION = booleanPreferencesKey("live_conversation_mode")
        val BRIEF_MODE = booleanPreferencesKey("brief_mode_enabled")
        val BATTERY_ALERTS = booleanPreferencesKey("battery_alerts_enabled")
        val ANNOUNCE_INCOMING_CALLS = booleanPreferencesKey("announce_incoming_calls")
        val USER_NAME = stringPreferencesKey("user_name")
        val IS_ONBOARDING_DONE = booleanPreferencesKey("is_onboarding_done")
        val SPEECH_LANGUAGE = stringPreferencesKey("speech_language")
        val VOICE_STYLE = stringPreferencesKey("voice_style")
        val GEMINI_VOICE = stringPreferencesKey("gemini_voice")
        val SPEECH_RATE = androidx.datastore.preferences.core.floatPreferencesKey("speech_rate")
        val SPEECH_PITCH = androidx.datastore.preferences.core.floatPreferencesKey("speech_pitch")
        val PANGU_PERSONA = stringPreferencesKey("pangu_persona")
        val WEATHER_CITY = stringPreferencesKey("weather_city")
    }

    val preferences: Flow<VoicePreferences> = context.voiceDataStore.data.map { prefs ->
        VoicePreferences(
            autoGreetOnUnlock = prefs[Keys.AUTO_GREET] ?: false,
            readNotificationsAloud = prefs[Keys.READ_NOTIFICATIONS] ?: true,
            privacyModeEarphonesOnly = prefs[Keys.PRIVACY_MODE] ?: false,
            liveConversationMode = prefs[Keys.LIVE_CONVERSATION] ?: true,
            briefModeEnabled = prefs[Keys.BRIEF_MODE] ?: false,
            batteryAlertsEnabled = prefs[Keys.BATTERY_ALERTS] ?: true,
            announceIncomingCalls = prefs[Keys.ANNOUNCE_INCOMING_CALLS] ?: false,
            userName = prefs[Keys.USER_NAME].orEmpty().trim(),
            isOnboardingDone = prefs[Keys.IS_ONBOARDING_DONE] ?: false,
            speechLanguage = SpeechLanguage.fromCode(prefs[Keys.SPEECH_LANGUAGE]),
            voiceStyle = VoiceStyle.fromId(prefs[Keys.VOICE_STYLE]),
            geminiVoice = GeminiVoice.fromName(prefs[Keys.GEMINI_VOICE]),
            speechRate = (prefs[Keys.SPEECH_RATE] ?: DEFAULT_TTS_RATE).coerceIn(0.8f, 1.4f),
            speechPitch = (prefs[Keys.SPEECH_PITCH] ?: DEFAULT_TTS_PITCH).coerceIn(0.8f, 1.2f),
            persona = PanguPersona.fromId(prefs[Keys.PANGU_PERSONA]),
            weatherCity = prefs[Keys.WEATHER_CITY].orEmpty().trim().ifEmpty { DEFAULT_WEATHER_CITY }
        )
    }

    suspend fun setAutoGreet(enabled: Boolean) {
        context.voiceDataStore.edit { it[Keys.AUTO_GREET] = enabled }
    }

    suspend fun setReadNotificationsAloud(enabled: Boolean) {
        context.voiceDataStore.edit { it[Keys.READ_NOTIFICATIONS] = enabled }
    }

    suspend fun setPrivacyMode(enabled: Boolean) {
        context.voiceDataStore.edit { it[Keys.PRIVACY_MODE] = enabled }
    }

    suspend fun setLiveConversationMode(enabled: Boolean) {
        context.voiceDataStore.edit { it[Keys.LIVE_CONVERSATION] = enabled }
    }

    suspend fun setBriefModeEnabled(enabled: Boolean) {
        context.voiceDataStore.edit { it[Keys.BRIEF_MODE] = enabled }
    }

    suspend fun setBatteryAlertsEnabled(enabled: Boolean) {
        context.voiceDataStore.edit { it[Keys.BATTERY_ALERTS] = enabled }
    }

    suspend fun setAnnounceIncomingCalls(enabled: Boolean) {
        context.voiceDataStore.edit { it[Keys.ANNOUNCE_INCOMING_CALLS] = enabled }
    }

    suspend fun setUserName(name: String) {
        context.voiceDataStore.edit { it[Keys.USER_NAME] = name.trim() }
    }

    suspend fun setOnboardingDone(done: Boolean) {
        context.voiceDataStore.edit { it[Keys.IS_ONBOARDING_DONE] = done }
    }

    suspend fun setSpeechLanguage(language: SpeechLanguage) {
        context.voiceDataStore.edit { it[Keys.SPEECH_LANGUAGE] = language.bcp47 }
    }

    suspend fun setVoiceStyle(style: VoiceStyle) {
        context.voiceDataStore.edit { it[Keys.VOICE_STYLE] = style.id }
    }

    suspend fun setGeminiVoice(voice: GeminiVoice) {
        context.voiceDataStore.edit { it[Keys.GEMINI_VOICE] = voice.voiceName }
    }

    suspend fun setSpeechRate(rate: Float) {
        context.voiceDataStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.8f, 1.4f) }
    }

    suspend fun setSpeechPitch(pitch: Float) {
        context.voiceDataStore.edit { it[Keys.SPEECH_PITCH] = pitch.coerceIn(0.8f, 1.2f) }
    }

    suspend fun setPersona(persona: PanguPersona) {
        context.voiceDataStore.edit { it[Keys.PANGU_PERSONA] = persona.id }
    }

    suspend fun setWeatherCity(city: String) {
        val clean = city.trim().ifEmpty { DEFAULT_WEATHER_CITY }
        context.voiceDataStore.edit { it[Keys.WEATHER_CITY] = clean }
    }

    suspend fun restoreNonSensitive(restored: VoicePreferences) {
        context.voiceDataStore.edit { prefs ->
            prefs[Keys.AUTO_GREET] = restored.autoGreetOnUnlock
            prefs[Keys.READ_NOTIFICATIONS] = restored.readNotificationsAloud
            prefs[Keys.PRIVACY_MODE] = restored.privacyModeEarphonesOnly
            prefs[Keys.LIVE_CONVERSATION] = restored.liveConversationMode
            prefs[Keys.BRIEF_MODE] = restored.briefModeEnabled
            prefs[Keys.BATTERY_ALERTS] = restored.batteryAlertsEnabled
            prefs[Keys.ANNOUNCE_INCOMING_CALLS] = restored.announceIncomingCalls
            prefs[Keys.USER_NAME] = restored.userName.trim()
            prefs[Keys.SPEECH_LANGUAGE] = restored.speechLanguage.bcp47
            prefs[Keys.VOICE_STYLE] = restored.voiceStyle.id
            prefs[Keys.GEMINI_VOICE] = restored.geminiVoice.voiceName
            prefs[Keys.SPEECH_RATE] = restored.speechRate.coerceIn(0.8f, 1.4f)
            prefs[Keys.SPEECH_PITCH] = restored.speechPitch.coerceIn(0.8f, 1.2f)
            prefs[Keys.PANGU_PERSONA] = restored.persona.id
            prefs[Keys.WEATHER_CITY] = restored.weatherCity.trim().ifEmpty { DEFAULT_WEATHER_CITY }
        }
    }
}
