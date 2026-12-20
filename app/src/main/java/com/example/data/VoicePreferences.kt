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

enum class SpeechLanguage(val bcp47: String, val label: String) {
    ENGLISH_IN("en-IN", "EN"),
    TAMIL_IN("ta-IN", "தமிழ்");

    companion object {
        fun fromCode(code: String?): SpeechLanguage =
            entries.firstOrNull { it.bcp47 == code } ?: ENGLISH_IN
    }
}

data class VoicePreferences(
    val autoGreetOnUnlock: Boolean = false,
    val readNotificationsAloud: Boolean = true,
    val privacyModeEarphonesOnly: Boolean = false,
    val speechLanguage: SpeechLanguage = SpeechLanguage.ENGLISH_IN
)

class VoicePreferencesRepository(private val context: Context) {
    private object Keys {
        val AUTO_GREET = booleanPreferencesKey("auto_greet_on_unlock")
        val READ_NOTIFICATIONS = booleanPreferencesKey("read_notifications_aloud")
        val PRIVACY_MODE = booleanPreferencesKey("privacy_mode_earphones_only")
        val SPEECH_LANGUAGE = stringPreferencesKey("speech_language")
    }

    val preferences: Flow<VoicePreferences> = context.voiceDataStore.data.map { prefs ->
        VoicePreferences(
            autoGreetOnUnlock = prefs[Keys.AUTO_GREET] ?: false,
            readNotificationsAloud = prefs[Keys.READ_NOTIFICATIONS] ?: true,
            privacyModeEarphonesOnly = prefs[Keys.PRIVACY_MODE] ?: false,
            speechLanguage = SpeechLanguage.fromCode(prefs[Keys.SPEECH_LANGUAGE])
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

    suspend fun setSpeechLanguage(language: SpeechLanguage) {
        context.voiceDataStore.edit { it[Keys.SPEECH_LANGUAGE] = language.bcp47 }
    }
}
