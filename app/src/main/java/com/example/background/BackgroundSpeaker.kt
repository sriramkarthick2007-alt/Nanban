package com.example.background

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.SpeechLanguage
import com.example.voice.TtsVoiceSelector
import java.util.UUID

private const val TAG = "BackgroundSpeaker"

/**
 * Lightweight TextToSpeech singleton used by UnlockReceiver and NotificationService
 * when the app UI is in the background.
 */
object BackgroundSpeaker {
    private var tts: TextToSpeech? = null
    private var isReady = false
    private var pending: Triple<String, SpeechLanguage, (() -> Unit)?>? = null
    private val completionCallbacks = java.util.concurrent.ConcurrentHashMap<String, () -> Unit>()

    fun speak(
        context: Context,
        text: String,
        language: SpeechLanguage,
        onComplete: (() -> Unit)? = null
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) {
            onComplete?.invoke()
            return
        }

        if (tts == null) {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    isReady = true
                    tts?.setSpeechRate(NotificationStore.getSpeechRate(context))
                    tts?.setPitch(NotificationStore.getSpeechPitch(context))
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit
                        override fun onDone(utteranceId: String?) {
                            utteranceId?.let { completionCallbacks.remove(it)?.invoke() }
                        }
                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            utteranceId?.let { completionCallbacks.remove(it)?.invoke() }
                        }
                        override fun onError(utteranceId: String?, errorCode: Int) {
                            utteranceId?.let { completionCallbacks.remove(it)?.invoke() }
                        }
                    })
                    pending?.let { (msg, lang, cb) ->
                        pending = null
                        dispatch(context, msg, lang, cb)
                    }
                } else {
                    Log.w(TAG, "Background TTS init failed: $status")
                    isReady = false
                    pending?.third?.invoke()
                    pending = null
                    onComplete?.invoke()
                }
            }
        }

        if (isReady) {
            dispatch(context, clean, language, onComplete)
        } else {
            pending?.third?.invoke()
            pending = Triple(clean, language, onComplete)
        }
    }

    private fun dispatch(
        context: Context,
        text: String,
        language: SpeechLanguage,
        onComplete: (() -> Unit)?
    ) {
        val engine = tts ?: run {
            onComplete?.invoke()
            return
        }
        val utteranceId = UUID.randomUUID().toString()
        if (onComplete != null) {
            completionCallbacks[utteranceId] = onComplete
        }
        TtsVoiceSelector.applyBestVoice(engine, language)
        engine.setSpeechRate(NotificationStore.getSpeechRate(context))
        engine.setPitch(NotificationStore.getSpeechPitch(context))
        val result = engine.speak(text, TextToSpeech.QUEUE_ADD, null, utteranceId)
        if (result == TextToSpeech.ERROR) {
            completionCallbacks.remove(utteranceId)?.invoke()
        }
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
