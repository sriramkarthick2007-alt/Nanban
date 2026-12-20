package com.example.voice

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Base64
import android.util.Log
import com.example.data.GeminiVoice
import com.example.data.SpeechLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

private const val TAG = "GeminiLiveAudio"
private const val GEMINI_API_BASE = "https://generativelanguage.googleapis.com/v1beta/models"
private const val DEFAULT_SAMPLE_RATE = 24_000
private val TTS_MODELS = listOf(
    "gemini-2.5-flash-preview-tts",
    "gemini-3.5-flash-tts"
)
private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

/**
 * Lightweight Gemini REST TTS audio player.
 * Fetches expressive spoken PCM audio from Gemini using the user's saved API key,
 * plays it directly via AudioTrack while emitting live amplitude pulses for the voice orb,
 * and supports instant barge-in cancellation. Returns false on failure so callers
 * can fall back seamlessly to Device TTS.
 */
class GeminiLiveAudioPlayer(
    private val apiKeyProvider: () -> String,
    private val onSpeakingChanged: (Boolean) -> Unit,
    private val onSpeechPulse: (Float) -> Unit
) {
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(2, 5, TimeUnit.MINUTES))
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(16, TimeUnit.SECONDS)
            .build()
    }

    private val lock = Any()
    @Volatile
    private var cancelled = false
    private var activeCall: Call? = null
    private var activeTrack: AudioTrack? = null

    /**
     * Requests spoken audio from Gemini and plays it through AudioTrack.
     * Returns true if playback started and finished (or was cleanly stopped via barge-in),
     * or false if unavailable/failed so the caller should fall back to Android Device TTS.
     */
    suspend fun speakOrFallback(
        text: String,
        voice: GeminiVoice,
        language: SpeechLanguage
    ): Boolean = withContext(Dispatchers.IO) {
        val cleanText = text.trim()
        val apiKey = apiKeyProvider().trim()
        if (cleanText.isEmpty() || apiKey.isEmpty()) return@withContext false

        stop()
        cancelled = false

        val audioPayload = fetchAudioPayload(cleanText, voice, language, apiKey)
            ?: return@withContext false

        if (cancelled) return@withContext true

        val (pcmBytes, sampleRate) = audioPayload
        return@withContext playPcmStream(pcmBytes, sampleRate)
    }

    private suspend fun fetchAudioPayload(
        text: String,
        voice: GeminiVoice,
        language: SpeechLanguage,
        apiKey: String
    ): Pair<ByteArray, Int>? {
        val stylePrompt = when (language) {
            SpeechLanguage.TAMIL_IN ->
                "Read this naturally in a warm, friendly spoken Tamil (Madurai companion) tone. Do not add extra words:\n$text"
            SpeechLanguage.TANGLISH ->
                "Read this naturally in a warm, friendly conversational Tanglish/Indian tone. Do not add extra words:\n$text"
            SpeechLanguage.ENGLISH_IN ->
                "Read this naturally in a warm, expressive conversational Indian English tone. Do not add extra words:\n$text"
        }

        val bodyJson = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", stylePrompt))
                    )
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("responseModalities", JSONArray().put("AUDIO"))
                    put(
                        "speechConfig",
                        JSONObject().put(
                            "voiceConfig",
                            JSONObject().put(
                                "prebuiltVoiceConfig",
                                JSONObject().put("voiceName", voice.voiceName)
                            )
                        )
                    )
                }
            )
        }.toString()

        for (model in TTS_MODELS) {
            if (cancelled) return null
            currentCoroutineContext().ensureActive()
            val request = Request.Builder()
                .url("$GEMINI_API_BASE/$model:generateContent")
                .addHeader("x-goog-api-key", apiKey)
                .addHeader("Content-Type", "application/json")
                .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            val call = httpClient.newCall(request)
            synchronized(lock) { activeCall = call }

            try {
                call.execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        Log.w(TAG, "Gemini TTS ($model) HTTP ${response.code}; trying fallback")
                        continue
                    }
                    val parsed = parseInlinePcmAudio(raw)
                    if (parsed != null) return parsed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (cancelled) return null
                Log.w(TAG, "Gemini TTS ($model) failed: ${e.message}")
            } finally {
                synchronized(lock) {
                    if (activeCall === call) activeCall = null
                }
            }
        }
        return null
    }

    private fun parseInlinePcmAudio(rawResponse: String): Pair<ByteArray, Int>? {
        return try {
            val root = JSONObject(rawResponse)
            val parts = root.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?: return null

            for (i in 0 until parts.length()) {
                val inlineData = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
                val base64 = inlineData.optString("data", "")
                if (base64.isEmpty()) continue
                val mimeType = inlineData.optString("mimeType", "")
                val rateMatch = Regex("rate=(\\d+)").find(mimeType)
                val sampleRate = rateMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
                    ?: DEFAULT_SAMPLE_RATE
                val bytes = Base64.decode(base64, Base64.DEFAULT)
                if (bytes.isNotEmpty()) return bytes to sampleRate
            }
            null
        } catch (e: Exception) {
            Log.w(TAG, "Failed parsing Gemini inline audio", e)
            null
        }
    }

    private fun playPcmStream(pcmBytes: ByteArray, sampleRate: Int): Boolean {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return false

        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(minBuf, sampleRate / 5 * 2))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to initialize AudioTrack", e)
            return false
        }

        synchronized(lock) {
            if (cancelled) {
                track.release()
                return true
            }
            activeTrack = track
        }

        var notifiedStart = false
        return try {
            track.play()
            notifiedStart = true
            onSpeakingChanged(true)

            val chunkSize = 2400 // ~50ms chunks at 24kHz 16-bit mono for smooth orb waveform pulses
            var offset = 0
            while (offset < pcmBytes.size && !cancelled) {
                val toWrite = minOf(chunkSize, pcmBytes.size - offset)
                val written = track.write(pcmBytes, offset, toWrite)
                if (written <= 0) break
                val level = computeRmsLevel(pcmBytes, offset, written)
                onSpeechPulse(level)
                offset += written
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "AudioTrack playback interrupted: ${e.message}")
            cancelled
        } finally {
            synchronized(lock) {
                if (activeTrack === track) activeTrack = null
            }
            try {
                track.stop()
            } catch (_: Exception) {
            }
            try {
                track.release()
            } catch (_: Exception) {
            }
            onSpeechPulse(0f)
            if (notifiedStart) {
                onSpeakingChanged(false)
            }
        }
    }

    private fun computeRmsLevel(pcm: ByteArray, offset: Int, length: Int): Float {
        var sumSq = 0.0
        var samples = 0
        var i = offset
        val end = offset + length - 1
        while (i < end) {
            val lo = pcm[i].toInt() and 0xFF
            val hi = pcm[i + 1].toInt()
            val sample = (hi shl 8) or lo
            val normalized = sample / 32768.0
            sumSq += normalized * normalized
            samples++
            i += 2
        }
        if (samples == 0) return 0f
        val rms = sqrt(sumSq / samples).toFloat()
        return (rms * 3.8f).coerceIn(0.18f, 1.0f)
    }

    fun stop() {
        cancelled = true
        synchronized(lock) {
            activeCall?.cancel()
            activeCall = null
            activeTrack?.let { track ->
                try {
                    track.pause()
                    track.flush()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun shutdown() {
        stop()
    }
}
