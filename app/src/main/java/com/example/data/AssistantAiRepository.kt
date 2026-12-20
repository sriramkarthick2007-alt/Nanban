package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "AssistantAiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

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

class AssistantAiRepository {
    private val conversationHistory = mutableListOf<Content>()

    private val actionRouterSchema = Schema.obj(
        properties = mapOf(
            "type" to Schema.enumeration(
                values = listOf("action", "chat"),
                description = "Whether the command triggers a device or memory action, or normal chat."
            ),
            "action" to Schema.enumeration(
                values = listOf(
                    "open_app",
                    "set_alarm",
                    "toggle_torch",
                    "volume",
                    "read_notifications",
                    "save_memory",
                    "recall_memory",
                    "none"
                ),
                description = "The routed assistant action or none for chat."
            ),
            "target" to Schema.string(
                description = "Normalized parameter such as youtube, 06:00, on/off, up/down/mute, memory key, or empty string."
            ),
            "memory_key" to Schema.string(
                description = "Short searchable key for save_memory or recall_memory, otherwise empty string."
            ),
            "memory_value" to Schema.string(
                description = "Fact or value to persist for save_memory, otherwise empty string."
            ),
            "timestamp" to Schema.string(
                description = "Timestamp string for save_memory, otherwise empty string."
            ),
            "spoken_reply" to Schema.string(
                description = "Short, friendly natural Tanglish reply to speak aloud via TTS without markdown or emojis."
            )
        )
    )

    private fun routerConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = actionRouterSchema
        // maxOutputTokens is shared with internal thinking tokens; keep generous headroom.
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = routerConfig(level),
            systemInstruction = content { text(ROUTER_SYSTEM_PROMPT.trimIndent()) }
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW minimizes latency safely.
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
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

        val jsonString = runWithFallback { model ->
            val chat = model.startChat(history = conversationHistory.toList())
            val buffer = StringBuilder()
            chat.sendMessageStream(promptWithHints).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString().trim()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Router returned an empty JSON response.")
        }

        // Parse raw structured JSON directly (no regex or markdown stripping).
        val json = JSONObject(jsonString)
        val routed = parseRoutedCommand(json, nowIso)

        conversationHistory.add(content("user") { text(userText) })
        conversationHistory.add(content("model") { text(json.toString()) })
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

        val jsonString = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(synthesisPrompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString().trim()
        }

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
