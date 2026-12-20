package com.example.voice

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.SpeechLanguage
import java.util.Locale
import java.util.UUID
import kotlin.math.pow

private const val TAG = "VoiceEngines"

object AudioRouteChecker {
    fun areEarphonesConnected(context: Context): Boolean {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return false
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        return outputs.any { device ->
            when (device.type) {
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_BLE_HEADSET,
                AudioDeviceInfo.TYPE_BLE_SPEAKER,
                AudioDeviceInfo.TYPE_HEARING_AID -> true
                else -> false
            }
        }
    }
}

class SpeechRecognitionManager(
    private val context: Context,
    private val onReady: () -> Unit,
    private val onRmsNormalized: (Float) -> Unit,
    private val onPartialText: (String) -> Unit,
    private val onFinalText: (String) -> Unit,
    private val onErrorMessage: (String) -> Unit
) {
    private var recognizer: SpeechRecognizer? = null

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(language: SpeechLanguage) {
        stop()
        if (!isAvailable()) {
            onErrorMessage("Voice recognition is unavailable on this device.")
            return
        }

        val sr = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                onReady()
            }

            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rmsdB: Float) {
                // Typical Android RMS dB ranges from -2 to 10+. Apply gentle perceptual curve for whisper sensitivity.
                val linear = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                val shaped = linear.pow(0.78f).coerceIn(0f, 1f)
                onRmsNormalized(shaped)
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                onRmsNormalized(0f)
            }

            override fun onError(error: Int) {
                onRmsNormalized(0f)
                val message = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Tap to try again."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech heard. Tap to speak."
                    SpeechRecognizer.ERROR_AUDIO -> "Audio recording issue."
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network needed for speech recognition."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required."
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Voice service busy. Try again."
                    else -> "Voice input paused."
                }
                onErrorMessage(message)
            }

            override fun onResults(results: Bundle?) {
                onRmsNormalized(0f)
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (text.isNotEmpty()) {
                    onFinalText(text)
                } else {
                    onErrorMessage("Didn't catch that. Tap to try again.")
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (partial.isNotEmpty()) {
                    onPartialText(partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.bcp47)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language.bcp47)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }

        try {
            sr.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start speech recognizer", e)
            onErrorMessage("Unable to start microphone.")
        }
    }

    fun stop() {
        recognizer?.let {
            try {
                it.cancel()
                it.destroy()
            } catch (e: Exception) {
                Log.w(TAG, "Error releasing speech recognizer", e)
            }
        }
        recognizer = null
        onRmsNormalized(0f)
    }
}

class TextToSpeechManager(
    context: Context,
    private val onSpeakingChanged: (Boolean) -> Unit,
    private val onSpeechPulse: (Float) -> Unit = {}
) : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    private var isReady = false
    private var pendingUtterance: Pair<String, SpeechLanguage>? = null

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isReady = true
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    onSpeakingChanged(true)
                    onSpeechPulse(0.72f)
                }

                override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                    val spanLen = (end - start).coerceAtLeast(1)
                    // Longer emphasized words produce slightly stronger ripple energy (0.48..1.0).
                    val strength = (0.48f + (spanLen.coerceAtMost(10) / 10f) * 0.52f).coerceIn(0.45f, 1f)
                    onSpeechPulse(strength)
                }

                override fun onDone(utteranceId: String?) {
                    onSpeechPulse(0f)
                    onSpeakingChanged(false)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    onSpeechPulse(0f)
                    onSpeakingChanged(false)
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    onSpeechPulse(0f)
                    onSpeakingChanged(false)
                }
            })
            tts?.setSpeechRate(0.96f)
            tts?.setPitch(1.0f)

            pendingUtterance?.let { (text, lang) ->
                pendingUtterance = null
                speak(text, lang)
            }
        } else {
            Log.w(TAG, "TTS initialization failed with status $status")
            isReady = false
        }
    }

    fun speak(text: String, language: SpeechLanguage) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return

        if (!isReady) {
            pendingUtterance = cleanText to language
            return
        }

        val engine = tts ?: return
        val targetLocale = when (language) {
            SpeechLanguage.TAMIL_IN -> Locale.forLanguageTag("ta-IN")
            SpeechLanguage.ENGLISH_IN -> Locale.forLanguageTag("en-IN")
        }

        val langResult = engine.isLanguageAvailable(targetLocale)
        engine.language = if (langResult >= TextToSpeech.LANG_AVAILABLE) {
            targetLocale
        } else if (engine.isLanguageAvailable(Locale.US) >= TextToSpeech.LANG_AVAILABLE) {
            Locale.US
        } else {
            Locale.getDefault()
        }

        val utteranceId = UUID.randomUUID().toString()
        engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun stop() {
        pendingUtterance = null
        try {
            tts?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping TTS", e)
        }
        onSpeechPulse(0f)
        onSpeakingChanged(false)
    }

    fun shutdown() {
        stop()
        try {
            tts?.shutdown()
        } catch (e: Exception) {
            Log.w(TAG, "Error shutting down TTS", e)
        }
        tts = null
    }
}
