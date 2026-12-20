package com.example.background

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

private const val TAG = "VoiceWakeService"
private const val CHANNEL_ID = "personal_ai_wake_channel"
private const val NOTIFICATION_ID = 4201
private const val WAKE_LOCK_TAG = "PersonalAI:WakeChimeLock"
private const val WAKE_LOCK_TIMEOUT_MS = 4_000L
private const val WAKE_COOLDOWN_MS = 3_000L
private const val FAST_RESTART_DELAY_MS = 350L
private const val CALL_BACKOFF_DELAY_MS = 2_500L
private const val EXTRA_ENABLE_LANGUAGE_SWITCH = "android.speech.extra.ENABLE_LANGUAGE_SWITCH"
private const val EXTRA_ADDITIONAL_LANGUAGES = "android.speech.extra.ADDITIONAL_LANGUAGES"
private const val LANGUAGE_SWITCH_BALANCED = "balanced"

/**
 * Persistent foreground service (type = microphone) for hands-free wake word detection.
 *
 * Improvements:
 * - Reuses a single SpeechRecognizer across normal silence/no-match loops (no audio pipeline churn).
 * - Uses valid BCP-47 `.sttLocaleTag` (`ta-IN`/`en-IN`) with Android 14+ bilingual auto-switching
 *   and automatic `ta-IN <-> en-IN` fallback on unsupported-language errors.
 * - Never ducks Spotify/YouTube continuously with ambient audio focus; pauses automatically during
 *   phone/VoIP calls (`AudioManager.mode`).
 * - Inspects top-5 N-best recognition candidates with whole-word phonetic matching for
 *   "Pangu" and "Vanakkam", debounced with a 3s cooldown.
 * - Supports one-shot wake + trailing command passthrough (e.g., "Hey Pangu, light on pannu").
 */
class VoiceWakeService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var audioManager: AudioManager? = null
    private var isPausedForActiveSession = false
    private var isPausedForCall = false
    private var isListeningActive = false
    private var consecutiveErrors = 0
    private var lastWakeTriggerMs = 0L
    private var isDestroyed = false
    private var localeOverride: String? = null

    private data class WakeMatch(val phrase: String, val trailingCommand: String)

    // Ordered longest-first so prefixes like "hey pangu" are stripped cleanly before "pangu".
    private val wakePhrases = listOf(
        "hey pangu",
        "hi pangu",
        "ok pangu",
        "okay pangu",
        "hello pangu",
        "ஹே பங்கு",
        "personal ai",
        "hey personal",
        "hey ai",
        "ok ai",
        "okay ai",
        "vanakkam",
        "vanakam",
        "வணக்கம்",
        "pangoo",
        "pangu",
        "pango",
        "panku",
        "bungu",
        "bango",
        "பங்கூ",
        "பங்கு"
    )

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            isListeningActive = true
        }

        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() {
            isListeningActive = false
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        override fun onPartialResults(partialResults: Bundle?) {
            if (isDestroyed || isPausedForActiveSession) return
            val candidates = extractCandidates(partialResults)
            val match = findWakeMatch(candidates) ?: return
            // Only trigger early on partial if there is no long trailing command still being spoken,
            // or if it's a bare wake word / short phrase; wait slightly longer when user keeps speaking.
            if (match.trailingCommand.isBlank()) {
                consecutiveErrors = 0
                onWakeWordDetected(trailingCommand = "")
            }
        }

        override fun onResults(results: Bundle?) {
            isListeningActive = false
            if (isDestroyed || isPausedForActiveSession) return
            val candidates = extractCandidates(results)
            consecutiveErrors = 0
            val match = findWakeMatch(candidates)
            if (match != null) {
                onWakeWordDetected(trailingCommand = match.trailingCommand)
            } else {
                scheduleNextListen(delayMs = FAST_RESTART_DELAY_MS)
            }
        }

        override fun onError(error: Int) {
            isListeningActive = false
            if (isDestroyed || isPausedForActiveSession) return

            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                Log.e(TAG, "Microphone permission revoked; stopping wake service.")
                stopSelf()
                return
            }

            // Fall back ta-IN <-> en-IN if the active locale is unavailable on device.
            if (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
            ) {
                val current = localeOverride ?: NotificationStore.getSpeechLanguage(this@VoiceWakeService).sttLocaleTag
                localeOverride = if (current == "ta-IN") "en-IN" else "ta-IN"
                Log.w(TAG, "Locale $current unavailable (err=$error); switching wake recognizer to $localeOverride")
                destroyRecognizer()
                scheduleNextListen(delayMs = 500L)
                return
            }

            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    consecutiveErrors = 0
                    // Reuse existing SpeechRecognizer instance for minimal dead zone.
                    scheduleNextListen(delayMs = FAST_RESTART_DELAY_MS)
                }
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                SpeechRecognizer.ERROR_AUDIO,
                SpeechRecognizer.ERROR_CLIENT,
                SpeechRecognizer.ERROR_SERVER -> {
                    consecutiveErrors = (consecutiveErrors + 1).coerceAtMost(5)
                    destroyRecognizer()
                    val backoffMs = (1_200L * consecutiveErrors).coerceAtMost(5_000L)
                    Log.w(TAG, "Hard wake STT error=$error; recreating recognizer in ${backoffMs}ms")
                    scheduleNextListen(delayMs = backoffMs)
                }
                else -> {
                    consecutiveErrors = (consecutiveErrors + 1).coerceAtMost(5)
                    val backoffMs = (900L * consecutiveErrors).coerceAtMost(4_000L)
                    scheduleNextListen(delayMs = backoffMs)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                Log.d(TAG, "Stopping VoiceWakeService via action.")
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                isPausedForActiveSession = true
                cancelListeningOnly()
                updateOngoingNotification(getString(R.string.wake_notification_paused))
                return START_STICKY
            }
            ACTION_RESUME -> {
                isPausedForActiveSession = false
                if (_isRunning.value) {
                    updateOngoingNotification(getString(R.string.wake_notification_text))
                    scheduleNextListen(delayMs = 600L)
                }
                return START_STICKY
            }
        }

        val notification = buildOngoingNotification(getString(R.string.wake_notification_text))
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }

        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
            _isRunning.value = true
            isPausedForActiveSession = false
            isPausedForCall = false
            consecutiveErrors = 0
            localeOverride = null
            scheduleNextListen(delayMs = 350L)
        } catch (e: SecurityException) {
            Log.e(TAG, "Missing microphone permission for foreground service", e)
            _isRunning.value = false
            stopSelf()
            return START_NOT_STICKY
        } catch (e: Exception) {
            Log.e(TAG, "Failed to enter foreground mode", e)
            _isRunning.value = false
            stopSelf()
            return START_NOT_STICKY
        }

        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        isDestroyed = true
        _isRunning.value = false
        mainHandler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        super.onDestroy()
    }

    private fun scheduleNextListen(delayMs: Long) {
        if (isDestroyed || isPausedForActiveSession) return
        mainHandler.removeCallbacks(listenRunnable)
        mainHandler.postDelayed(listenRunnable, delayMs)
    }

    private val listenRunnable = Runnable {
        startSpeechRecognizerLoop()
    }

    private fun isPhoneOrVoipCallActive(): Boolean {
        val mode = audioManager?.mode ?: AudioManager.MODE_NORMAL
        return mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION ||
            mode == AudioManager.MODE_RINGTONE
    }

    private fun startSpeechRecognizerLoop() {
        if (isDestroyed || isPausedForActiveSession) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Log.w(TAG, "SpeechRecognizer unavailable on device; idling wake service.")
            return
        }

        // Back off cleanly during phone or VoIP calls without touching music audio focus.
        if (isPhoneOrVoipCallActive()) {
            if (!isPausedForCall) {
                isPausedForCall = true
                cancelListeningOnly()
                updateOngoingNotification(getString(R.string.wake_notification_call_paused))
            }
            scheduleNextListen(delayMs = CALL_BACKOFF_DELAY_MS)
            return
        } else if (isPausedForCall) {
            isPausedForCall = false
            updateOngoingNotification(getString(R.string.wake_notification_text))
        }

        try {
            val sr = ensureRecognizer()
            if (isListeningActive) {
                try {
                    sr.cancel()
                } catch (_: Exception) {
                }
                isListeningActive = false
            }

            val primaryLocale = localeOverride ?: NotificationStore.getSpeechLanguage(this).sttLocaleTag
            val secondaryLocales = if (primaryLocale == "en-IN") {
                arrayListOf("ta-IN")
            } else {
                arrayListOf("en-IN")
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, primaryLocale)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, primaryLocale)
                putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
                putStringArrayListExtra(EXTRA_ADDITIONAL_LANGUAGES, secondaryLocales)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1_500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1_200L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    putExtra(EXTRA_ENABLE_LANGUAGE_SWITCH, LANGUAGE_SWITCH_BALANCED)
                }
            }
            sr.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Error starting background wake recognizer", e)
            destroyRecognizer()
            consecutiveErrors = (consecutiveErrors + 1).coerceAtMost(5)
            scheduleNextListen(delayMs = (1_200L * consecutiveErrors).coerceAtMost(5_000L))
        }
    }

    private fun ensureRecognizer(): SpeechRecognizer {
        speechRecognizer?.let { return it }
        return SpeechRecognizer.createSpeechRecognizer(this).also { sr ->
            sr.setRecognitionListener(recognitionListener)
            speechRecognizer = sr
        }
    }

    private fun extractCandidates(bundle: Bundle?): List<String> =
        bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()

    private fun findWakeMatch(candidates: List<String>): WakeMatch? {
        for (raw in candidates) {
            val lower = raw.lowercase(Locale.ROOT)
            for (phrase in wakePhrases) {
                val pattern = buildWholeWordPattern(phrase)
                val match = pattern.find(lower) ?: continue
                val afterIdx = match.range.last + 1
                val trailing = if (afterIdx < raw.length) {
                    raw.substring(afterIdx).trim(' ', ',', '.', '!', '?', ':', '-', ';')
                } else {
                    ""
                }
                return WakeMatch(phrase = phrase, trailingCommand = trailing)
            }
        }
        return null
    }

    private fun buildWholeWordPattern(phrase: String): Regex {
        val escaped = Regex.escape(phrase)
        // Use boundary guards compatible with both Latin and Tamil Unicode scripts.
        return Regex("""(?<!\p{L})$escaped(?!\p{L})""")
    }

    private fun onWakeWordDetected(trailingCommand: String) {
        val now = System.currentTimeMillis()
        if (now - lastWakeTriggerMs < WAKE_COOLDOWN_MS) {
            Log.d(TAG, "Wake trigger debounced (${now - lastWakeTriggerMs}ms since last trigger).")
            return
        }
        lastWakeTriggerMs = now
        Log.d(TAG, "Wake word detected! trailingCommand='$trailingCommand'")

        isPausedForActiveSession = true
        cancelListeningOnly()
        updateOngoingNotification(getString(R.string.wake_detected_title))

        wakeScreenBriefly()
        playSubtleChime()
        launchAssistantListening(trailingCommand)
    }

    private fun wakeScreenBriefly() {
        try {
            val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            @Suppress("DEPRECATION")
            val wakeLock = powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                WAKE_LOCK_TAG
            )
            wakeLock.acquire(WAKE_LOCK_TIMEOUT_MS)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to acquire brief wake lock", e)
        }
    }

    private fun playSubtleChime() {
        val ringerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        if (ringerMode == AudioManager.RINGER_MODE_SILENT) return
        mainHandler.post {
            try {
                val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 42)
                tone.startTone(ToneGenerator.TONE_PROP_ACK, 160)
                mainHandler.postDelayed({
                    try {
                        tone.release()
                    } catch (_: Exception) {
                    }
                }, 240L)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to play wake chime", e)
            }
        }
    }

    private fun launchAssistantListening(trailingCommand: String) {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            putExtra(EXTRA_START_LISTENING, true)
            if (trailingCommand.isNotBlank()) {
                putExtra(EXTRA_WAKE_COMMAND, trailingCommand)
            }
        }
        try {
            startActivity(launchIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch MainActivity from wake service", e)
            isPausedForActiveSession = false
            updateOngoingNotification(getString(R.string.wake_notification_text))
            scheduleNextListen(delayMs = 1_500L)
        }
    }

    private fun cancelListeningOnly() {
        mainHandler.removeCallbacks(listenRunnable)
        isListeningActive = false
        speechRecognizer?.let {
            try {
                it.cancel()
            } catch (_: Exception) {
            }
        }
    }

    private fun destroyRecognizer() {
        mainHandler.removeCallbacks(listenRunnable)
        isListeningActive = false
        speechRecognizer?.let {
            try {
                it.cancel()
                it.destroy()
            } catch (_: Exception) {
            }
        }
        speechRecognizer = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.wake_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.wake_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun updateOngoingNotification(statusText: String) {
        try {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            nm.notify(NOTIFICATION_ID, buildOngoingNotification(statusText))
        } catch (_: Exception) {
        }
    }

    private fun buildOngoingNotification(statusText: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, VoiceWakeService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nanban_tile)
            .setContentTitle(getString(R.string.header_title))
            .setContentText(statusText)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPending)
            .addAction(0, getString(R.string.wake_action_stop), stopPending)
            .build()
    }

    companion object {
        const val ACTION_STOP = "com.example.action.STOP_WAKE_SERVICE"
        const val ACTION_PAUSE = "com.example.action.PAUSE_WAKE_SERVICE"
        const val ACTION_RESUME = "com.example.action.RESUME_WAKE_SERVICE"
        const val EXTRA_START_LISTENING = "extra_start_listening"
        const val EXTRA_WAKE_COMMAND = "extra_wake_command"

        private val _isRunning = MutableStateFlow(false)
        val isRunningFlow: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, VoiceWakeService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, VoiceWakeService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun pause(context: Context) {
            if (!_isRunning.value) return
            val intent = Intent(context, VoiceWakeService::class.java).apply {
                action = ACTION_PAUSE
            }
            context.startService(intent)
        }

        fun resume(context: Context) {
            if (!_isRunning.value) return
            val intent = Intent(context, VoiceWakeService::class.java).apply {
                action = ACTION_RESUME
            }
            context.startService(intent)
        }
    }
}
