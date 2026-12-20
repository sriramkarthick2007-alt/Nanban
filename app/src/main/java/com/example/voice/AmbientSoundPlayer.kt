package com.example.voice

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private const val TAG = "AmbientSoundPlayer"
private const val SAMPLE_RATE = 22_050
const val DEFAULT_SLEEP_TIMER_MINUTES = 30

/**
 * Lightweight offline rain / sleep sound generator using filtered pink noise on AudioTrack.
 * Requires zero bundled MP3 assets and zero internet connectivity.
 */
class AmbientSoundPlayer(
    private val onStateChanged: (playing: Boolean, timerMinutes: Int) -> Unit = { _, _ -> }
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var playJob: Job? = null
    private var timerJob: Job? = null

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _selectedTimerMinutes = MutableStateFlow(DEFAULT_SLEEP_TIMER_MINUTES)
    val selectedTimerMinutes: StateFlow<Int> = _selectedTimerMinutes.asStateFlow()

    fun setTimerMinutes(minutes: Int) {
        val clean = when {
            minutes <= 0 -> 0
            minutes <= 15 -> 15
            else -> 30
        }
        _selectedTimerMinutes.value = clean
        if (_isPlaying.value) {
            scheduleSleepTimer(clean)
        }
        onStateChanged(_isPlaying.value, clean)
    }

    fun startRain(timerMinutes: Int = _selectedTimerMinutes.value) {
        stop()
        val cleanTimer = when {
            timerMinutes <= 0 -> 0
            timerMinutes <= 15 -> 15
            else -> 30
        }
        _selectedTimerMinutes.value = cleanTimer
        _isPlaying.value = true
        onStateChanged(true, cleanTimer)

        playJob = scope.launch {
            var track: AudioTrack? = null
            try {
                val minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                if (minBuf <= 0) return@launch
                val bufferBytes = maxOf(minBuf, SAMPLE_RATE / 4 * 2)
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(bufferBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                track.play()

                val chunkSamples = 1024
                val pcmChunk = ShortArray(chunkSamples)

                // Paul Kellet's lightweight pink noise filter + soft low-pass smoothing for warm rain.
                var b0 = 0.0
                var b1 = 0.0
                var b2 = 0.0
                var b3 = 0.0
                var b4 = 0.0
                var b5 = 0.0
                var b6 = 0.0
                var lpPrev = 0.0
                var phase = 0.0
                val lfoStep = (2.0 * PI) / (SAMPLE_RATE * 9.0) // slow 9-second rain breeze swell

                val fadeSamples = SAMPLE_RATE * 2
                var sampleCount = 0L

                while (isActive && _isPlaying.value) {
                    for (i in 0 until chunkSamples) {
                        val white = Random.nextDouble(-1.0, 1.0)
                        b0 = 0.99886 * b0 + white * 0.0555179
                        b1 = 0.99332 * b1 + white * 0.0750759
                        b2 = 0.96900 * b2 + white * 0.1538520
                        b3 = 0.86650 * b3 + white * 0.3104856
                        b4 = 0.55000 * b4 + white * 0.5329522
                        b5 = -0.7616 * b5 - white * 0.0168980
                        val pink = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362) * 0.09
                        b6 = white * 0.115926

                        // Soft low-pass filter to reduce harsh hiss so it feels like gentle rain.
                        lpPrev += 0.24 * (pink - lpPrev)
                        val swell = 0.78 + 0.22 * sin(phase)
                        phase += lfoStep
                        if (phase > 2.0 * PI) phase -= 2.0 * PI

                        // Gentle 2-second fade-in on start.
                        val fadeIn = if (sampleCount < fadeSamples) {
                            sampleCount.toDouble() / fadeSamples
                        } else {
                            1.0
                        }
                        sampleCount++

                        val sample = (lpPrev * swell * fadeIn * 0.58).coerceIn(-0.9, 0.9)
                        pcmChunk[i] = (sample * Short.MAX_VALUE).toInt().toShort()
                    }
                    val written = track.write(pcmChunk, 0, pcmChunk.size)
                    if (written < 0) break
                }
            } catch (e: Exception) {
                Log.w(TAG, "Ambient rain playback interrupted", e)
            } finally {
                try {
                    track?.pause()
                    track?.flush()
                    track?.stop()
                } catch (_: Exception) {
                }
                try {
                    track?.release()
                } catch (_: Exception) {
                }
                if (_isPlaying.value) {
                    _isPlaying.value = false
                    onStateChanged(false, _selectedTimerMinutes.value)
                }
            }
        }

        scheduleSleepTimer(cleanTimer)
    }

    private fun scheduleSleepTimer(minutes: Int) {
        timerJob?.cancel()
        if (minutes <= 0) return
        timerJob = scope.launch {
            delay(minutes * 60_000L)
            stop()
        }
    }

    fun stop() {
        val wasPlaying = _isPlaying.value
        _isPlaying.value = false
        timerJob?.cancel()
        timerJob = null
        playJob?.cancel()
        playJob = null
        if (wasPlaying) {
            onStateChanged(false, _selectedTimerMinutes.value)
        }
    }

    fun release() {
        stop()
    }
}
