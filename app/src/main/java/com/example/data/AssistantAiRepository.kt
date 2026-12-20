package com.example.data

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val TAG = "AssistantAiRepository"
private const val GEMINI_API_BASE = "https://generativelanguage.googleapis.com/v1beta/models"
private const val PRIMARY_MODEL = "gemini-3.5-flash-lite"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val PLACEHOLDER_API_KEY = "MY_GEMINI_API_KEY"
private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

data class RoutedCommand(
    val type: String,
    val action: String,
    val target: String,
    val spokenReply: String,
    val rawJson: String,
    val memoryKey: String = "",
    val memoryValue: String = "",
    val timestamp: String = ""
)

private data class ChatTurn(
    val role: String,
    val text: String
)

class MissingApiKeyException(message: String) : IllegalStateException(message)

private class GeminiHttpException(
    val statusCode: Int,
    message: String
) : IOException(message)

private const val ROUTER_SYSTEM_PROMPT = """
You are Personal AI, a Smart Action Router and warm personal voice assistant for a user in Madurai, India.
The user may speak in Tamil, English, or Tanglish (Tamil mixed with English).
Context: Today's weather in Madurai is warm at 32°C. The user has 2 WhatsApp messages and 1 missed call.

ALWAYS return a valid structured JSON object matching the schema with:
- "type": "action" when the user asks to perform a device/memory action, otherwise "chat".
- "action": one of:
  - "open_app" -> target is lowercase app name ("youtube", "whatsapp", "camera", "instagram", "spotify", "chrome", "maps").
  - "set_alarm" -> target is 24-hour HH:mm like "06:00" or "19:30".
  - "toggle_torch" -> target is "on" or "off".
  - "volume" -> target is "up", "down", "mute", or "unmute" (prefix with "ring " if user mentions ring volume).
  - "read_notifications" -> target is "all".
  - "save_memory" -> when user shares a fact or expense to remember (e.g. "என் பைக் சாவி டேபிள்ல இருக்கு", "I spent 200 rupees on petrol today"). Set "memory_key" to a short searchable label (e.g. "bike key", "petrol expense"), "memory_value" to the detail to store (e.g. "on the table", "200 rupees today"), "target" equal to "memory_key", and "timestamp" to the current ISO timestamp.
  - "recall_memory" -> when user asks about something previously stored (e.g. "என் பைக் சாவி எங்க இருக்கு?", "How much did I spend on petrol?", "Where did I keep my keys?"). Set "memory_key" and "target" to the search topic (e.g. "bike key", "petrol expense").
  - "none" for normal conversation/questions.
- "target": concise normalized string for the action (or "" when action is "none").
- "memory_key": clean searchable key for save_memory/recall_memory (or "").
- "memory_value": extracted fact/value for save_memory (or "").
- "timestamp": timestamp string for save_memory (or "").
- "spoken_reply": short, friendly natural Tanglish reply (1 crisp sentence) suitable for Text-to-Speech. Never use markdown, asterisks, bullet points, or emojis.

Examples:
- Input: "YouTube open பண்ணு" -> {"type":"action","action":"open_app","target":"youtube","memory_key":"","memory_value":"","timestamp":"","spoken_reply":"Seri, YouTube open pandren!"}
- Input: "என் பைக் சாவி டேபிள்ல இருக்கு" -> {"type":"action","action":"save_memory","target":"bike key","memory_key":"bike key","memory_value":"on the table (table-la iruku)","timestamp":"2026-12-19T19:35:00","spoken_reply":"Noted! Bike saavi table-la irukunu save panniten."}
- Input: "I spent 200 rupees on petrol today" -> {"type":"action","action":"save_memory","target":"petrol expense","memory_key":"petrol expense","memory_value":"200 rupees today","timestamp":"2026-12-19T19:35:00","spoken_reply":"Okay, innaikku petrol-kku 200 rupees spend pannadhu save panniten."}
- Input: "என் பைக் சாவி எங்க இருக்கு?" -> {"type":"action","action":"recall_memory","target":"bike key","memory_key":"bike key","memory_value":"","timestamp":"","spoken_reply":"Check pandren..."}
"""

/**
 * Direct Gemini REST API client using OkHttp and a runtime-supplied API key
 * (resolved from encrypted SharedPreferences first, then BuildConfig).
 */
class AssistantAiRepository(
    private val apiKeyProvider: () -> String
) {
    private val conversationHistory = mutableListOf<ChatTurn>()

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private fun resolveApiKey(): String {
        val key = apiKeyProvider().trim()
        if (key.isEmpty() || key == PLACEHOLDER_API_KEY) {
            throw MissingApiKeyException(
                "Please add your Gemini API key in Preferences to use AI commands."
            )
        }
        return key
    }

    private fun buildResponseSchema(): JSONObject = JSONObject().apply {
        put("type", "OBJECT")
        put(
            "properties",
            JSONObject().apply {
                put(
                    "type",
                    JSONObject().apply {
                        put("type", "STRING")
                        put("enum", JSONArray(listOf("action", "chat")))
                        put("description", "Whether the command triggers a device or memory action, or normal chat.")
                    }
                )
                put(
                    "action",
                    JSONObject().apply {
                        put("type", "STRING")
                        put(
                            "enum",
                            JSONArray(
                                listOf(
                                    "open_app",
                                    "set_alarm",
                                    "toggle_torch",
                                    "volume",
                                    "read_notifications",
                                    "save_memory",
                                    "recall_memory",
                                    "none"
                                )
                            )
                        )
                        put("description", "The routed assistant action or none for chat.")
                    }
                )
                put(
                    "target",
                    JSONObject().apply {
                        put("type", "STRING")
                        put("description", "Normalized parameter such as youtube, 06:00, on/off, up/down/mute, memory key, or empty string.")
                    }
                )
                put(
                    "memory_key",
                    JSONObject().apply {
                        put("type", "STRING")
                        put("description", "Short searchable key for save_memory or recall_memory, otherwise empty string.")
                    }
                )
                put(
                    "memory_value",
                    JSONObject().apply {
                        put("type", "STRING")
                        put("description", "Fact or value to persist for save_memory, otherwise empty string.")
                    }
                )
                put(
                    "timestamp",
                    JSONObject().apply {
                        put("type", "STRING")
                        put("description", "Timestamp string for save_memory, otherwise empty string.")
                    }
                )
                put(
                    "spoken_reply",
                    JSONObject().apply {
                        put("type", "STRING")
                        put("description", "Short, friendly natural Tanglish reply to speak aloud via TTS without markdown or emojis.")
                    }
                )
            }
        )
        put(
            "required",
            JSONArray(
                listOf(
                    "type",
                    "action",
                    "target",
                    "memory_key",
                    "memory_value",
                    "timestamp",
                    "spoken_reply"
                )
            )
        )
    }

    private fun buildRequestBody(contents: List<ChatTurn>): String {
        val contentsArray = JSONArray().apply {
            contents.forEach { turn ->
                put(
                    JSONObject().apply {
                        put("role", turn.role)
                        put(
                            "parts",
                            JSONArray().put(
                                JSONObject().put("text", turn.text)
                            )
                        )
                    }
                )
            }
        }

        val payload = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(
                        JSONObject().put("text", ROUTER_SYSTEM_PROMPT.trimIndent())
                    )
                )
            )
            put("contents", contentsArray)
            put(
                "generationConfig",
                JSONObject().apply {
                    put("responseMimeType", "application/json")
                    put("responseSchema", buildResponseSchema())
                    put("maxOutputTokens", 1024)
                    put("temperature", 0.3)
                }
            )
        }
        return payload.toString()
    }

    private suspend fun callGenerateContent(
        model: String,
        contents: List<ChatTurn>
    ): String = withContext(Dispatchers.IO) {
        val apiKey = resolveApiKey()
        val url = "$GEMINI_API_BASE/$model:generateContent"
        val body = buildRequestBody(contents).toRequestBody(JSON_MEDIA_TYPE)

        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(body)
            .build()

        httpClient.newCall(request).execute().use { response ->
            val rawResponse = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val errorMessage = extractApiErrorMessage(rawResponse, response.code)
                throw GeminiHttpException(response.code, errorMessage)
            }
            extractGeneratedText(rawResponse)
        }
    }

    private fun extractApiErrorMessage(rawBody: String, statusCode: Int): String {
        return try {
            val json = JSONObject(rawBody)
            val msg = json.optJSONObject("error")?.optString("message").orEmpty()
            if (msg.isNotBlank()) "Gemini API ($statusCode): $msg" else "Gemini API error ($statusCode)"
        } catch (_: Exception) {
            "Gemini API error ($statusCode)"
        }
    }

    private fun extractGeneratedText(rawBody: String): String {
        val root = JSONObject(rawBody)
        val candidates = root.optJSONArray("candidates")
            ?: throw IllegalStateException("Gemini returned no candidates.")
        if (candidates.length() == 0) {
            throw IllegalStateException("Gemini returned an empty candidates list.")
        }
        val parts = candidates.getJSONObject(0)
            .optJSONObject("content")
            ?.optJSONArray("parts")
            ?: throw IllegalStateException("Gemini returned no content parts.")

        val buffer = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.getJSONObject(i)
            val text = part.optString("text", "")
            if (text.isNotEmpty()) buffer.append(text)
        }
        return buffer.toString().trim()
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is GeminiHttpException) {
            return e.statusCode == 429 || e.statusCode == 503 || e.statusCode == 504
        }
        return false
    }

    private suspend fun runWithFallback(contents: List<ChatTurn>): String {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                callGenerateContent(PRIMARY_MODEL, contents)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error (${e.message}); falling back")
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) {
            callGenerateContent(FALLBACK_MODEL, contents)
        }
    }

    suspend fun routeCommand(
        userText: String,
        language: SpeechLanguage,
        includeNotificationsContext: Boolean
    ): RoutedCommand {
        val nowIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date())
        val promptWithHints = buildString {
            append(userText)
            append("\n[Current timestamp: $nowIso]")
            if (!includeNotificationsContext) {
                append("\n[Preference: notifications are muted.]")
            }
            if (language == SpeechLanguage.TAMIL_IN) {
                append("\n[Voice locale: ta-IN; keep spoken_reply natural friendly Tanglish.]")
            }
        }

        val contents = conversationHistory + ChatTurn(role = "user", text = promptWithHints)
        val jsonString = runWithFallback(contents)
        if (jsonString.isBlank()) {
            throw IllegalStateException("Router returned an empty JSON response.")
        }

        val json = JSONObject(jsonString)
        val routed = parseRoutedCommand(json, nowIso)

        conversationHistory.add(ChatTurn(role = "user", text = userText))
        conversationHistory.add(ChatTurn(role = "model", text = json.toString()))
        if (conversationHistory.size > 12) {
            repeat(2) { conversationHistory.removeAt(0) }
        }

        return routed
    }

    /**
     * Second-step recall synthesis: passes matching offline memories back to Gemini so it
     * formulates a friendly, natural Tanglish spoken reply grounded in saved user facts.
     */
    suspend fun formulateMemoryAnswer(
        userQuestion: String,
        matches: List<MemoryItem>,
        language: SpeechLanguage
    ): RoutedCommand {
        val memoryJson = JSONArray().apply {
            matches.forEach { item ->
                put(
                    JSONObject().apply {
                        put("key", item.key)
                        put("value", item.value)
                        put("saved_at", item.formattedTime)
                    }
                )
            }
        }

        val synthesisPrompt = buildString {
            append("The user asked: \"$userQuestion\"\n")
            append("Here are their locally saved personal memories (JSON): $memoryJson\n")
            append("Respond strictly with the router JSON schema keeping type=\"action\", action=\"recall_memory\", ")
            append("filling memory_key and memory_value from the best matching memory (or empty if none match), ")
            append("and putting a short, friendly natural Tanglish answer in spoken_reply. ")
            append("If no saved memory answers the question, politely say you don't have that saved yet.")
            if (language == SpeechLanguage.TAMIL_IN) {
                append(" [Voice locale: ta-IN; keep spoken_reply natural friendly Tanglish.]")
            }
        }

        val jsonString = runWithFallback(listOf(ChatTurn(role = "user", text = synthesisPrompt)))
        if (jsonString.isBlank()) {
            throw IllegalStateException("Memory recall returned an empty response.")
        }

        val json = JSONObject(jsonString)
        return parseRoutedCommand(json, "")
    }

    private fun parseRoutedCommand(json: JSONObject, fallbackTimestamp: String): RoutedCommand {
        val action = json.optString("action", "none")
        val memoryKey = json.optString("memory_key", "").trim()
        val memoryValue = json.optString("memory_value", "").trim()
        val timestamp = json.optString("timestamp", "").trim()
            .ifBlank { if (action == "save_memory") fallbackTimestamp else "" }

        if (action == "save_memory" && timestamp.isNotBlank()) {
            json.put("timestamp", timestamp)
        }

        return RoutedCommand(
            type = json.optString("type", "chat"),
            action = action,
            target = json.optString("target", ""),
            spokenReply = json.optString("spoken_reply", "").trim(),
            rawJson = json.toString(2),
            memoryKey = memoryKey,
            memoryValue = memoryValue,
            timestamp = timestamp
        )
    }

    fun clearHistory() {
        conversationHistory.clear()
    }
}
