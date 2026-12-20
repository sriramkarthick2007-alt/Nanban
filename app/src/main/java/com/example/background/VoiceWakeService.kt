package com.example.background

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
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

private const val TAG = "VoiceWakeService"
private const val CHANNEL_ID = "personal_ai_wake_channel"
private const val NOTIFICATION_ID = 4201
private const val WAKE_LOCK_TAG = "PersonalAI:WakeChimeLock"
private const val WAKE_LOCK_TIMEOUT_MS = 4_000L

/**
 * Persistent foreground service (type = microphone) for hands-free wake word detection.
 *
 * Uses Android's built-in SpeechRecognizer with audio-focus yielding and adaptive backoff
 * so it runs safely without extra SDK keys or runaway battery drain.
 *
 * Offline engine swap-in note (Picovoice Porcupine / PocketSphinx):
 * Replace `startSpeechRecognizerLoop()` with a lightweight AudioRecord PCM loop feeding
 * frames into `porcupineManager.process(pcm)` or PocketSphinx `SpeechRecognizer`. On a
 * keyword match, call `onWakeWordDetected()` to chime, wake the screen, and open listening UI.
 */
class VoiceWakeService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var isPausedForActiveSession = false
    private var consecutiveErrors = 0
    private var isDestroyed = false

    private val wakePhrases = listOf(
        "pangu",
        "hey pangu",
        "பங்கு",
        "personal ai",
        "hey personal",
        "hey ai",
        "ok ai",
        "okay ai",
        "vanakkam",
        "வணக்கம்"
    )

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                Log.d(TAG, "Audio focus lost ($change); pausing wake loop.")
                stopRecognizerOnly()
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (!isPausedForActiveSession && !isDestroyed) {
                    scheduleNextListen(delayMs = 800L)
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
                stopRecognizerOnly()
                abandonAudioFocus()
                return START_STICKY
            }
            ACTION_RESUME -> {
                isPausedForActiveSession = false
                if (_isRunning.value) {
                    scheduleNextListen(delayMs = 700L)
                }
                return START_STICKY
            }
        }

        val notification = buildOngoingNotification()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }

        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
            _isRunning.value = true
            isPausedForActiveSession = false
            consecutiveErrors = 0
            scheduleNextListen(delayMs = 400L)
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
        stopRecognizerOnly()
        abandonAudioFocus()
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

    private fun startSpeechRecognizerLoop() {
        if (isDestroyed || isPausedForActiveSession) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Log.w(TAG, "SpeechRecognizer unavailable on device; idling wake service.")
            return
        }
        if (!requestAmbientAudioFocus()) {
            scheduleNextListen(delayMs = 2_500L)
            return
        }

        stopRecognizerOnly()

        try {
            val sr = SpeechRecognizer.createSpeechRecognizer(this)
            speechRecognizer = sr
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit

                override fun onPartialResults(partialResults: Bundle?) {
                    val text = extractTranscript(partialResults)
                    if (matchesWakePhrase(text)) {
                        consecutiveErrors = 0
                        onWakeWordDetected()
                    }
                }

                override fun onResults(results: Bundle?) {
                    val text = extractTranscript(results)
                    consecutiveErrors = 0
                    if (matchesWakePhrase(text)) {
                        onWakeWordDetected()
                    } else {
                        scheduleNextListen(delayMs = 650L)
                    }
                }

                override fun onError(error: Int) {
                    if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        Log.e(TAG, "Microphone permission revoked; stopping wake service.")
                        stopSelf()
                        return
                    }
                    consecutiveErrors = (consecutiveErrors + 1).coerceAtMost(5)
                    val backoffMs = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 700L
                        else -> (800L * consecutiveErrors).coerceAtMost(4_000L)
                    }
                    scheduleNextListen(delayMs = backoffMs)
                }
            })

            val languageTag = NotificationStore.getSpeechLanguage(this).bcp47
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            }
            sr.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Error starting background wake recognizer", e)
            consecutiveErrors = (consecutiveErrors + 1).coerceAtMost(5)
            scheduleNextListen(delayMs = 2_000L)
        }
    }

    private fun extractTranscript(bundle: Bundle?): String =
        bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            ?.trim()
            ?.lowercase()
            .orEmpty()

    private fun matchesWakePhrase(transcript: String): Boolean {
        if (transcript.isEmpty()) return false
        return wakePhrases.any { phrase -> phrase in transcript }
    }

    private fun onWakeWordDetected() {
        Log.d(TAG, "Wake word detected!")
        isPausedForActiveSession = true
        stopRecognizerOnly()
        abandonAudioFocus()

        wakeScreenBriefly()
        playSubtleChime()
        launchAssistantListening()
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
        mainHandler.post {
            try {
                val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 42)
                tone.startTone(ToneGenerator.TONE_PROP_ACK, 180)
                mainHandler.postDelayed({
                    try {
                        tone.release()
                    } catch (_: Exception) {
                    }
                }, 260L)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to play wake chime", e)
            }
        }
    }

    private fun launchAssistantListening() {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_START_LISTENING, true)
        }
        try {
            startActivity(launchIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch MainActivity from wake service", e)
            isPausedForActiveSession = false
            scheduleNextListen(delayMs = 1_500L)
        }
    }

    private fun requestAmbientAudioFocus(): Boolean {
        val am = audioManager ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = audioFocusRequest ?: AudioFocusRequest.Builder(
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
            )
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener(focusChangeListener, mainHandler)
                .build()
                .also { audioFocusRequest = it }
            am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(
                focusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
            ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(focusChangeListener)
            }
        } catch (_: Exception) {
        }
    }

    private fun stopRecognizerOnly() {
        mainHandler.removeCallbacks(listenRunnable)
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

    private fun buildOngoingNotification(): Notification {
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
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.header_title))
            .setContentText(getString(R.string.wake_notification_text))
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
