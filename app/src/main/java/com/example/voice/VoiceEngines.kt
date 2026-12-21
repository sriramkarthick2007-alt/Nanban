package com.example.voice

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.data.SpeechLanguage
import java.util.Locale
import java.util.UUID
import kotlin.math.pow

private const val TAG = "VoiceEngines"
private const val EXTRA_ADDITIONAL_LANGUAGES = "android.speech.extra.ADDITIONAL_LANGUAGES"
private const val EXTRA_BIASING_STRINGS = "android.speech.extra.BIASING_STRINGS"
private const val EXTRA_ENABLE_LANGUAGE_SWITCH = "android.speech.extra.ENABLE_LANGUAGE_SWITCH"
private const val LANGUAGE_SWITCH_BALANCED = "balanced"
private const val ERROR_LANGUAGE_NOT_SUPPORTED_COMPAT = 12
private const val ERROR_LANGUAGE_UNAVAILABLE_COMPAT = 13
private const val DEFAULT_SPEECH_RATE = 1.0f
private const val DEFAULT_SPEECH_PITCH = 1.0f

private val TANGLISH_APP_BIAS_TERMS = arrayListOf(
    "YouTube", "WhatsApp", "Instagram", "Spotify", "Chrome", "Maps",
    "Camera", "Torch", "Flashlight", "Alarm", "Volume", "Mute",
    "Battery", "Morning briefing", "Notifications", "Messages",
    "Call", "SMS", "Missed call", "Amma", "Appa",
    "அம்மா", "அப்பா", "கால்", "டார்ச்", "அலாரம்"
)

/**
 * Subtle, lightweight audio tone + haptic cue player so the user can tell when
 * Speech-to-Text starts and finishes without looking at the screen.
 */
class VoiceCuePlayer(context: Context) {
    private val appContext = context.applicationContext
    private var toneGenerator: ToneGenerator? = try {
        ToneGenerator(AudioManager.STREAM_NOTIFICATION, 28)
    } catch (e: Exception) {
        Log.w(TAG, "ToneGenerator unavailable", e)
        null
    }

    private val vibrator: Vibrator? by lazy {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (_: Exception) {
            null
        }
    }

    fun playStartListeningHapticOnly() {
        performHaptic(durationMs = 28L, amplitude = 95, effectId = VibrationEffect.EFFECT_CLICK)
    }

    fun playStartListeningCue() {
        performHaptic(durationMs = 28L, amplitude = 95, effectId = VibrationEffect.EFFECT_CLICK)
        val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (am?.ringerMode == AudioManager.RINGER_MODE_SILENT) return
        try {
            toneGenerator?.startTone(ToneGenerator.TONE_PROP_ACK, 55)
        } catch (_: Exception) {
        }
    }

    fun playStopListeningCue() {
        performHaptic(durationMs = 18L, amplitude = 60, effectId = VibrationEffect.EFFECT_TICK)
        val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (am?.ringerMode == AudioManager.RINGER_MODE_SILENT) return
        try {
            toneGenerator?.startTone(ToneGenerator.TONE_PROP_ACK, 50)
        } catch (_: Exception) {
        }
    }

    fun playBriefSuccessChime() {
        performHaptic(durationMs = 24L, amplitude = 85, effectId = VibrationEffect.EFFECT_CLICK)
        val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (am?.ringerMode == AudioManager.RINGER_MODE_SILENT) return
        try {
            toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP2, 110)
        } catch (_: Exception) {
        }
    }

    private fun performHaptic(durationMs: Long, amplitude: Int, effectId: Int) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                v.vibrate(VibrationEffect.createPredefined(effectId))
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(durationMs)
            }
        } catch (_: Exception) {
        }
    }

    fun release() {
        try {
            toneGenerator?.release()
        } catch (_: Exception) {
        }
        toneGenerator = null
    }
}

/**
 * Manages transient audio focus (`AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`) for Pangu's TTS and mic,
 * automatically notifying callers to stop on `AUDIOFOCUS_LOSS` / `AUDIOFOCUS_LOSS_TRANSIENT`
 * (e.g., incoming phone call) so Pangu never interrupts calls or blasts over headphone music.
 */
class PanguAudioFocusHelper(
    context: Context,
    private val onFocusLost: () -> Unit = {}
) {
    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var focusRequest: AudioFocusRequest? = null
    @Volatile
    private var hasFocus = false

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                hasFocus = false
                onFocusLost()
            }
        }
    }

    fun request(): Boolean {
        val am = audioManager ?: return false
        if (hasFocus) return true
        val granted = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setOnAudioFocusChangeListener(focusChangeListener)
                    .build()
                    .also { focusRequest = it }
                am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    focusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
        } catch (e: Exception) {
            Log.w(TAG, "Audio focus request failed", e)
            false
        }
        hasFocus = granted
        return granted
    }

    fun abandon() {
        val am = audioManager ?: return
        if (!hasFocus) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { am.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(focusChangeListener)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Audio focus abandon failed", e)
        } finally {
            hasFocus = false
        }
    }
}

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

/**
 * Shared helper that configures TextToSpeech with the highest-quality local/network
 * Tamil (ta-IN) or Indian English (en-IN) voice available on the device.
 */
object TtsVoiceSelector {
    private val MARKDOWN_SYMBOLS_REGEX = Regex("""[\*#`_~>]+""")
    private val BULLET_PREFIX_REGEX = Regex("""(?m)^\s*[-•+]\s+""")
    private val URL_REGEX = Regex("""https?://\S+""")
    private val WHITESPACE_REGEX = Regex("""\s{2,}""")

    /**
     * Strips markdown punctuation (*, #, -, backticks, bullets), URLs, and emojis
     * so TTS speaks cleanly without reading symbols aloud.
     */
    fun sanitizeForSpeech(rawText: String): String {
        val noUrls = URL_REGEX.replace(rawText, "")
        val noBullets = BULLET_PREFIX_REGEX.replace(noUrls, "")
        val noMarkdown = MARKDOWN_SYMBOLS_REGEX.replace(noBullets, "")
            .replace(" - ", " ")
            .replace("•", " ")
        val sb = StringBuilder(noMarkdown.length)
        var i = 0
        while (i < noMarkdown.length) {
            val cp = noMarkdown.codePointAt(i)
            val charCount = Character.charCount(cp)
            val isEmojiOrSymbol = cp in 0x1F000..0x1FAFF ||
                cp in 0x2600..0x27BF ||
                cp in 0xFE00..0xFE0F ||
                cp in 0x200D..0x200D ||
                cp in 0x2300..0x23FF ||
                cp in 0x2B00..0x2BFF
            if (!isEmojiOrSymbol) {
                sb.appendCodePoint(cp)
            }
            i += charCount
        }
        return WHITESPACE_REGEX.replace(sb.toString(), " ").trim()
    }

    fun targetLocaleFor(language: SpeechLanguage): Locale =
        when (language) {
            SpeechLanguage.TAMIL_IN, SpeechLanguage.TANGLISH -> Locale("ta", "IN")
            SpeechLanguage.ENGLISH_IN -> Locale("en", "IN")
        }

    fun applyBestVoice(engine: TextToSpeech, language: SpeechLanguage) {
        val targetLocale = targetLocaleFor(language)
        val fallbackEnIn = Locale("en", "IN")

        // 1. Explicitly set target locale first so Google TTS loads its downloaded voice pack.
        val langResult = engine.setLanguage(targetLocale)

        // 2. On API 21+, pick the best installed ta-IN voice preferring non-network (offline downloaded).
        val bestVoice = selectHighestQualityVoice(engine, targetLocale)
        if (bestVoice != null) {
            val result = engine.setVoice(bestVoice)
            if (result >= TextToSpeech.SUCCESS) {
                Log.d(
                    TAG,
                    "Selected TTS voice: ${bestVoice.name} (${bestVoice.locale}, offline=${!bestVoice.isNetworkConnectionRequired}, q=${bestVoice.quality})"
                )
                return
            }
        }

        // 3. If ta-IN is missing or unavailable, gracefully fall back to en-IN (then US/default).
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            val enInVoice = selectHighestQualityVoice(engine, fallbackEnIn)
            if (enInVoice != null && engine.setVoice(enInVoice) >= TextToSpeech.SUCCESS) {
                Log.d(TAG, "Fell back to en-IN voice: ${enInVoice.name}")
                return
            }
            val enInResult = engine.setLanguage(fallbackEnIn)
            if (enInResult == TextToSpeech.LANG_MISSING_DATA || enInResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.language = if (engine.isLanguageAvailable(Locale.US) >= TextToSpeech.LANG_AVAILABLE) {
                    Locale.US
                } else {
                    Locale.getDefault()
                }
            }
        }
    }

    private fun selectHighestQualityVoice(engine: TextToSpeech, targetLocale: Locale): Voice? {
        val voices = try {
            engine.voices
        } catch (e: Exception) {
            Log.w(TAG, "Unable to query TTS voices", e)
            null
        } ?: return null

        val matchingLanguage = voices.filter { voice ->
            voice.locale.language.equals(targetLocale.language, ignoreCase = true) &&
                (voice.features == null || !voice.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))
        }
        if (matchingLanguage.isEmpty()) return null

        return matchingLanguage.maxByOrNull { voice -> scoreVoice(voice, targetLocale) }
    }

    private fun scoreVoice(voice: Voice, targetLocale: Locale): Int {
        var score = 0
        if (voice.locale.country.equals(targetLocale.country, ignoreCase = true)) {
            score += 2_000
        }
        // Strongly prefer downloaded offline voices (!isNetworkConnectionRequired) for fast OnePlus 7T playback.
        if (!voice.isNetworkConnectionRequired) {
            score += 1_500
        }
        score += when (voice.quality) {
            Voice.QUALITY_VERY_HIGH -> 500
            Voice.QUALITY_HIGH -> 400
            Voice.QUALITY_NORMAL -> 200
            Voice.QUALITY_LOW -> 50
            else -> 0
        }
        if (voice.name.contains("neural", ignoreCase = true) ||
            voice.name.contains("wavenet", ignoreCase = true) ||
            voice.name.contains("x-ta", ignoreCase = true) ||
            voice.name.contains("tac", ignoreCase = true) ||
            voice.name.contains("tad", ignoreCase = true)
        ) {
            score += 120
        }
        if (voice.name.contains("legacy", ignoreCase = true)) {
            score -= 100
        }
        return score
    }
}

class SpeechRecognitionManager(
    private val context: Context,
    private val onReady: () -> Unit,
    private val onSpeechEnded: () -> Unit = {},
    private val onRmsNormalized: (Float) -> Unit,
    private val onPartialText: (String) -> Unit,
    private val onFinalText: (String) -> Unit,
    private val onFinalCandidates: (primary: String, alternatives: List<String>) -> Unit = { primary, _ ->
        onFinalText(primary)
    },
    private val onErrorMessage: (String) -> Unit
) {
    private var recognizer: SpeechRecognizer? = null
    private var lastPartialText: String = ""
    private var activeLanguage: SpeechLanguage = SpeechLanguage.TANGLISH
    private var triedLocaleFallback: Boolean = false
    private var deliveredFinal: Boolean = false

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(language: SpeechLanguage) {
        activeLanguage = language
        triedLocaleFallback = false
        startListeningInternal(language, forceLocaleOverride = null)
    }

    private fun startListeningInternal(language: SpeechLanguage, forceLocaleOverride: String?) {
        stop()
        lastPartialText = ""
        deliveredFinal = false
        if (!isAvailable()) {
            onErrorMessage(localizedError(language, "Voice recognition is unavailable on this device.", "இந்த போனில் voice recognition வேலை செய்யல."))
            return
        }

        micAudioFocus.request()
        val sr = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                onReady()
            }

            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rmsdB: Float) {
                val linear = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                val shaped = linear.pow(0.78f).coerceIn(0f, 1f)
                onRmsNormalized(shaped)
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                onRmsNormalized(0f)
                micAudioFocus.abandon()
                onSpeechEnded()
            }

            override fun onError(error: Int) {
                onRmsNormalized(0f)
                micAudioFocus.abandon()
                Log.w(TAG, "SpeechRecognizer error=$error locale=${forceLocaleOverride ?: language.sttLocaleTag} lastPartial='$lastPartialText'")

                if (deliveredFinal) return

                // If ta-IN language pack isn't installed/available on this device, retry automatically with en-IN.
                if (!triedLocaleFallback &&
                    forceLocaleOverride == null &&
                    language.sttLocaleTag == "ta-IN" &&
                    (error == ERROR_LANGUAGE_NOT_SUPPORTED_COMPAT || error == ERROR_LANGUAGE_UNAVAILABLE_COMPAT)
                ) {
                    triedLocaleFallback = true
                    Log.i(TAG, "ta-IN pack unavailable; retrying speech recognition with en-IN")
                    startListeningInternal(language, forceLocaleOverride = "en-IN")
                    return
                }

                // Recover useful partial speech if the endpointer timed out before finalizing.
                val salvaged = lastPartialText.trim()
                if (salvaged.isNotEmpty() &&
                    (error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                        error == SpeechRecognizer.ERROR_CLIENT)
                ) {
                    deliveredFinal = true
                    lastPartialText = ""
                    onFinalCandidates(salvaged, emptyList())
                    return
                }

                val message = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH -> localizedError(
                        language,
                        "Didn't catch that. Tap and speak clearly.",
                        "சரியா கேக்கலப்பா. Mic தட்டி கொஞ்சம் மெதுவா சொல்லுங்க!"
                    )
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> localizedError(
                        language,
                        "No speech heard. Tap to speak.",
                        "ஒண்ணும் கேக்கல. Mic தட்டி பேசுங்க!"
                    )
                    SpeechRecognizer.ERROR_AUDIO -> localizedError(
                        language,
                        "Audio recording issue.",
                        "Mic ஆடியோல சின்ன பிரச்சனை இருக்கு."
                    )
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> localizedError(
                        language,
                        "Internet needed for speech recognition.",
                        "பேசுவதை புரிய இன்டர்நெட் வேணும்பா."
                    )
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> localizedError(
                        language,
                        "Microphone permission required.",
                        "பேச Mic permission வேணும்பா."
                    )
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> localizedError(
                        language,
                        "Voice service busy. Tap again.",
                        "Mic இப்போ busy-ஆ இருக்கு, மறுபடியும் தட்டுங்க."
                    )
                    ERROR_LANGUAGE_NOT_SUPPORTED_COMPAT,
                    ERROR_LANGUAGE_UNAVAILABLE_COMPAT -> localizedError(
                        language,
                        "Tamil voice pack missing. Switch to EN or download Tamil in Google Voice settings.",
                        "Tamil voice pack இல்லைப்பா. Google Voice settings-ல download பண்ணுங்க."
                    )
                    else -> localizedError(
                        language,
                        "Voice input paused. Tap to try again.",
                        "Voice input நின்னுடுச்சு. மறுபடியும் தட்டுங்க!"
                    )
                }
                onErrorMessage(message)
            }

            override fun onResults(results: Bundle?) {
                onRmsNormalized(0f)
                micAudioFocus.abandon()
                if (deliveredFinal) return
                val candidates = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    ?.distinct()
                    .orEmpty()

                val primary = candidates.firstOrNull() ?: lastPartialText.trim()
                if (primary.isNotEmpty()) {
                    deliveredFinal = true
                    lastPartialText = ""
                    val extras = if (candidates.size > 1) candidates.drop(1).take(2) else emptyList()
                    Log.d(TAG, "STT final='$primary' extras=$extras")
                    onFinalCandidates(primary, extras)
                } else {
                    onErrorMessage(
                        localizedError(
                            language,
                            "Didn't catch that. Tap and speak clearly.",
                            "சரியா கேக்கலப்பா. Mic தட்டி கொஞ்சம் மெதுவா சொல்லுங்க!"
                        )
                    )
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (partial.isNotEmpty()) {
                    lastPartialText = partial
                    onPartialText(partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        // For Tanglish mode, honor primary ta-IN unless forced to en-IN fallback,
        // and enable Android 14+ bilingual code-switching with en-IN.
        val primaryLocale = forceLocaleOverride ?: language.sttLocaleTag
        val secondaryLocales = when (primaryLocale) {
            "en-IN" -> arrayListOf("ta-IN")
            else -> arrayListOf("en-IN")
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, primaryLocale)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, primaryLocale)
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putStringArrayListExtra(EXTRA_ADDITIONAL_LANGUAGES, secondaryLocales)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            // Generous endpointer timings so natural Tamil/Tanglish pauses don't cut off mid-sentence.
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1300L)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                putExtra(EXTRA_ENABLE_LANGUAGE_SWITCH, LANGUAGE_SWITCH_BALANCED)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                putStringArrayListExtra(EXTRA_BIASING_STRINGS, TANGLISH_APP_BIAS_TERMS)
            }
        }

        try {
            sr.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start speech recognizer", e)
            onErrorMessage(
                localizedError(
                    language,
                    "Unable to start microphone.",
                    "Mic start பண்ண முடியலப்பா."
                )
            )
        }
    }

    private fun localizedError(language: SpeechLanguage, en: String, ta: String): String =
        when (language) {
            SpeechLanguage.TAMIL_IN -> ta
            SpeechLanguage.TANGLISH -> en
            SpeechLanguage.ENGLISH_IN -> en
        }

    private val micAudioFocus = PanguAudioFocusHelper(context) {
        stop()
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
        micAudioFocus.abandon()
        onRmsNormalized(0f)
    }
}

class TextToSpeechManager(
    context: Context,
    private val onSpeakingChanged: (Boolean) -> Unit,
    private val onSpeechPulse: (Float) -> Unit = {}
) : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    private val ttsAudioFocus = PanguAudioFocusHelper(context) {
        Log.i(TAG, "Audio focus lost (call/interruption) — stopping TTS immediately")
        stop()
    }
    private var isReady = false
    private var pendingUtterance: Pair<String, SpeechLanguage>? = null
    private var configuredLanguage: SpeechLanguage? = null
    private var speechRate: Float = DEFAULT_SPEECH_RATE
    private var speechPitch: Float = DEFAULT_SPEECH_PITCH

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
                    ttsAudioFocus.abandon()
                    onSpeechPulse(0f)
                    onSpeakingChanged(false)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    ttsAudioFocus.abandon()
                    onSpeechPulse(0f)
                    onSpeakingChanged(false)
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    ttsAudioFocus.abandon()
                    onSpeechPulse(0f)
                    onSpeakingChanged(false)
                }
            })
            tts?.let { engine ->
                // Explicitly prioritize downloaded ta-IN voice immediately on init.
                val initialLang = configuredLanguage ?: SpeechLanguage.TAMIL_IN
                TtsVoiceSelector.applyBestVoice(engine, initialLang)
                configuredLanguage = initialLang
                engine.setSpeechRate(speechRate)
                engine.setPitch(speechPitch)
            }

            pendingUtterance?.let { (text, lang) ->
                pendingUtterance = null
                speak(text, lang)
            }
        } else {
            Log.w(TAG, "TTS initialization failed with status $status")
            isReady = false
        }
    }

    fun applyVoiceTuning(rate: Float, pitch: Float) {
        speechRate = rate.coerceIn(0.8f, 1.3f)
        speechPitch = pitch.coerceIn(0.8f, 1.2f)
        tts?.setSpeechRate(speechRate)
        tts?.setPitch(speechPitch)
    }

    fun applyLanguage(language: SpeechLanguage) {
        val engine = tts ?: return
        if (!isReady) {
            configuredLanguage = null
            return
        }
        if (configuredLanguage != language) {
            TtsVoiceSelector.applyBestVoice(engine, language)
            engine.setSpeechRate(speechRate)
            engine.setPitch(speechPitch)
            configuredLanguage = language
        }
    }

    fun speak(text: String, language: SpeechLanguage) {
        val cleanText = TtsVoiceSelector.sanitizeForSpeech(text)
        if (cleanText.isEmpty()) return

        if (!isReady) {
            pendingUtterance = cleanText to language
            return
        }

        val engine = tts ?: return
        applyLanguage(language)
        ttsAudioFocus.request()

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
        ttsAudioFocus.abandon()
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
