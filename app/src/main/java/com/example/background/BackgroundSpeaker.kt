package com.example.background

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.SpeechLanguage
import java.util.Locale
import java.util.UUID

private const val TAG = "BackgroundSpeaker"

/**
 * Lightweight TextToSpeech singleton used by UnlockReceiver and NotificationService
 * when the app UI is in the background.
 */
object BackgroundSpeaker {
    private var tts: TextToSpeech? = null
    private var isReady = false
    private var pending: Pair<String, SpeechLanguage>? = null

    fun speak(context: Context, text: String, language: SpeechLanguage) {
        val clean = text.trim()
        if (clean.isEmpty()) return

        if (tts == null) {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    isReady = true
                    tts?.setSpeechRate(0.96f)
                    tts?.setPitch(1.0f)
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit
                        override fun onDone(utteranceId: String?) = Unit
                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) = Unit
                    })
                    pending?.let { (msg, lang) ->
                        pending = null
                        dispatch(msg, lang)
                    }
                } else {
                    Log.w(TAG, "Background TTS init failed: $status")
                    isReady = false
                }
            }
        }

        if (isReady) {
            dispatch(clean, language)
        } else {
            pending = clean to language
        }
    }

    private fun dispatch(text: String, language: SpeechLanguage) {
        val engine = tts ?: return
        val locale = if (language == SpeechLanguage.TAMIL_IN) {
            Locale.forLanguageTag("ta-IN")
        } else {
            Locale.forLanguageTag("en-IN")
        }
        engine.language = if (engine.isLanguageAvailable(locale) >= TextToSpeech.LANG_AVAILABLE) {
            locale
        } else if (engine.isLanguageAvailable(Locale.US) >= TextToSpeech.LANG_AVAILABLE) {
            Locale.US
        } else {
            Locale.getDefault()
        }
        engine.speak(text, TextToSpeech.QUEUE_ADD, null, UUID.randomUUID().toString())
    }

    fun shutdown() {
        pending = null
        isReady = false
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to shutdown background TTS", e)
        }
        tts = null
    }
}
