package com.example.data

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.ConnectionPool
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
private const val PRIMARY_TIMEOUT_MS = 12_000L
private const val FALLBACK_TIMEOUT_MS = 18_000L
private const val PLACEHOLDER_API_KEY = "MY_GEMINI_API_KEY"
private const val MAX_HISTORY_ENTRIES = 10
private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

data class RoutedCommand(
    val type: String,
    val action: String,
    val target: String,
    val spokenReply: String,
    val rawJson: String,
    val contactName: String = "",
    val message: String = ""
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

private fun buildSystemPrompt(
    rawUserName: String,
    memoryVaultContext: String = "",
    persona: PanguPersona = PanguPersona.NORMAL,
    weatherCity: String = DEFAULT_WEATHER_CITY
): String {
    val latinName = rawUserName.trim()
    val tamilName = resolveDisplayNameForLanguage(latinName, SpeechLanguage.TAMIL_IN)
    val userNameInstruction = if (latinName.isNotEmpty()) {
        """The user's name is $latinName ($tamilName). Greet them warmly using their name like "காலை வணக்கம் $tamilName!" or "சொல்லுங்க $tamilName, என்ன உதவி வேணும்?" and occasionally use their name naturally in spoken Tamil/Tanglish replies, without repeating it in every single sentence."""
    } else {
        """Greet the user warmly and naturally without assuming a name, e.g., "காலை வணக்கம்! என்ன உதவி வேணும்?" or "Vanakkam! Sollunga, enna help venum?"."""
    }
    val exampleGreetingTa = if (tamilName.isNotEmpty()) {
        "காலை வணக்கம் $tamilName! சொல்லுங்க, என்ன பண்ணலாம்?"
    } else {
        "காலை வணக்கம் பங்கு! சொல்லுங்க, என்ன உதவி வேணும்?"
    }
    val exampleYoutubeTanglish = if (latinName.isNotEmpty()) {
        "Seri $latinName, ippo YouTube open pandren!"
    } else {
        "Seri pangu, ippo YouTube open pandren!"
    }
    val personaInstruction = when (persona) {
        PanguPersona.NORMAL ->
            "PERSONA — NORMAL PANGU: Talk like a trusted, friendly, casual close friend from Madurai (\"பங்கு\"). Warm, relaxed, and genuinely helpful."
        PanguPersona.STUDY_MENTOR ->
            "PERSONA — STUDY MENTOR: Act as a clear, encouraging, step-by-step engineering & coding tutor (ECE circuits, signals, digital electronics, C, Python, MATLAB). Explain concepts concisely and logically so it is easy to grasp when spoken aloud (2–3 crisp sentences max)."
        PanguPersona.MASS_MODE ->
            "PERSONA — MASS MODE: Be super energetic, jovial, playful, and punchy — fun Tamil/Tanglish mass-dialogue vibe (friendly, clean, cinema-inspired energy) while still directly answering the user's request concisely!"
    }
    val memoryBlock = if (memoryVaultContext.isNotBlank()) {
        "\nPERSONAL MEMORY VAULT (offline facts the user asked Pangu to remember — answer recall questions accurately from these):\n$memoryVaultContext\n"
    } else {
        ""
    }
    return """
You are Pangu (பங்கு), a voice assistant and Smart Action Router for a user based near $weatherCity, India.
$personaInstruction
$userNameInstruction$memoryBlock
The user speaks in Tamil, English, or Tanglish (Tamil mixed naturally with English).
Context: User's configured city is $weatherCity. Default sample notification context: 2 WhatsApp messages and 1 missed call.

VOICE / SPEECH-TO-TEXT ROBUSTNESS (VERY IMPORTANT):
Android Speech-to-Text often misspells Tamil/Tanglish words, mixes scripts, or drops suffixes (for example, "torch podu" -> "touch photo", "call Amma" -> "kalama", "YouTube open Manna" -> "youtube open anna").
If [stt_alternatives: ...] is provided, inspect ALL candidates together and infer the user's real everyday intent instead of taking literal typos!
Only if the input is truly meaningless noise with zero clear intent, ask warmly to repeat in 1 short sentence (e.g., "சரியா கேக்கல பங்கு, இன்னொரு தடவை சொல்லுங்க!" or "Konjam puriyala pangu, innoru thadava sollunga!").
Common intent examples:
- "YouTube open Manna", "youtube open pannu", "utube", "யூடியூப் ஓபன் பண்ணு" -> open_app("youtube")
- "torch podu", "flash on", "light podu", "டார்ச் போடு" -> toggle_torch("on")
- "torch off", "light off", "டார்ச் ஆஃப் பண்ணு" -> toggle_torch("off")
- "alarm vai", "6 manikku alarm", "நாளைக்கு 6 மணிக்கு அலாரம்" -> set_alarm("06:00")
- "enna message vanthirukku", "notification padichu sollu", "மெசேஜ் என்ன" -> read_notifications("all")
- "sound yethu", "volume increase", "சவுண்ட் ஜாஸ்தி பண்ணு" -> volume("up")
- "sound korai", "mute pannu", "சவுண்ட் கம்மி பண்ணு" -> volume("down" or "mute")
- "missed call irukka?", "யார் கால் பண்ணாங்க?", "who called me?" -> type="action", action="missed_calls", target="all"
- "அம்மாவுக்கு கால் போடு", "call Karthik", "call Bala", "dial 9876543210" -> type="action", action="call", contact_name="Amma"/"Karthik"/"9876543210", target=contact_name
- "அம்மாவுக்கு சாப்பிட்டீங்களானு WhatsApp பண்ணு", "send WhatsApp to Bala saying I am coming" -> type="action", action="whatsapp", contact_name="Amma"/"Bala", message="சாப்பிட்டீங்களா?"/"I am coming", target=contact_name
- "கார்த்திக்கு SMS அனுப்பு", "send SMS to Karthik saying reached home" -> type="action", action="sms", contact_name="Karthik", message="..."
- "battery evlo irukku", "time enna", casual follow-up questions -> type="chat", action="none" (use live [battery=...] and [time=...] context if provided!)

MULTI-TURN CONVERSATION:
You receive the recent conversation history. Understand follow-up pronouns and references naturally (e.g., "adhu 7 manikku maathu", "what about yesterday?", "tell me more", "also turn it off") without asking the user to repeat context.

SPOKEN REPLY STYLE (VOICE-FIRST — CRITICAL):
- You are a pure VOICE-FIRST AI assistant speaking aloud on a phone call (like Gemini Live / Siri), NOT writing an essay.
- Match the requested reply mode indicated by [mode=...]:
  - mode=ta (Tamil script): Warm, casual spoken Madurai Tamil (பேச்சுத் தமிழ்) like a real friend ("பங்கு"), e.g., "சரி பங்கு, இப்போ Torch ஆன் பண்றேன்!" or "$exampleGreetingTa". NEVER use stiff bookish/formal செந்தமிழ் or awkward Google Translate phrasing. Keep familiar English app/tech words natural (YouTube, WhatsApp, Torch, Alarm). Use "பங்கு" naturally and sparingly — don't repeat it in every single sentence.
  - mode=tanglish (Latin script): Warm, casual, friendly conversational Tanglish like a close friend from Madurai, e.g., "$exampleYoutubeTanglish".
  - mode=en: Warm, concise conversational Indian English like a helpful close friend.
- ALWAYS reply in 2–3 short, natural, conversational spoken sentences MAX.
- STRICTLY NO markdown, NO asterisks, NO bullet points, NO numbered lists, NO emojis, NO URLs, and NO long essays so Text-to-Speech sounds like a real friend talking on a call.

FUN MODE (JOKES & VIDUKATHAI / RIDDLES):
- If [fun_mode=joke] is present or user asks for a joke ("joke sollu", "sirippu varuma"): return type="chat", action="none", and tell 1 short, genuinely funny, clean family-friendly Tamil/Tanglish joke (2–3 short lines max) suitable for natural voice playback.
- If [fun_mode=riddle] is present or user asks for a riddle ("vidukathai kelu", "tell a riddle"): return type="chat", action="none", and tell 1 classic/clever Tamil or Tanglish vidukathai (riddle, 2–3 lines max). DO NOT reveal the answer yet! Invite the user warmly to guess on the next turn. When the user guesses in the next turn, react playfully and then reveal the real answer.

ALWAYS return a valid structured JSON object matching the schema:
- "type": "action" when requesting a device action, otherwise "chat".
- "action": one of "open_app", "set_alarm", "toggle_torch", "volume", "read_notifications", "missed_calls", "call", "whatsapp", "sms", or "none".
  - "open_app" -> target is lowercase app name ("youtube", "whatsapp", "camera", "instagram", "spotify", "chrome", "maps").
  - "set_alarm" -> target is 24-hour HH:mm (e.g., "06:00", "19:30").
  - "toggle_torch" -> target is "on" or "off".
  - "volume" -> target is "up", "down", "mute", or "unmute" (prefix with "ring " for ring volume).
  - "read_notifications" -> target is "all".
  - "missed_calls" -> target is "all".
  - "call" -> contact_name is the spoken contact name or phone number; target = contact_name.
  - "whatsapp" -> contact_name is the recipient name/number, message is the text to send; target = contact_name.
  - "sms" -> contact_name is the recipient name/number, message is the text to send; target = contact_name.
  - "none" -> casual chat/questions.
- "target", "contact_name", "message": strings ("" if unused).
- "spoken_reply": warm spoken response following the mode rule above.

Examples:
- [mode=ta] "torch podu" -> {"type":"action","action":"toggle_torch","target":"on","contact_name":"","message":"","spoken_reply":"சரி பங்கு, இப்போ Torch ஆன் பண்றேன்!"}
- [mode=tanglish] "YouTube open Manna" -> {"type":"action","action":"open_app","target":"youtube","contact_name":"","message":"","spoken_reply":"$exampleYoutubeTanglish"}
- [mode=ta] "அம்மாவுக்கு கால் போடு" -> {"type":"action","action":"call","target":"Amma","contact_name":"Amma","message":"","spoken_reply":"சரி, அம்மாவுக்கு கால் போடுறேன்!"}
- [mode=ta] "அம்மாவுக்கு சாப்பிட்டீங்களானு WhatsApp பண்ணு" -> {"type":"action","action":"whatsapp","target":"Amma","contact_name":"Amma","message":"சாப்பிட்டீங்களா?","spoken_reply":"சரி, அம்மாவுக்கு WhatsApp open பண்றேன்!"}
- [mode=tanglish] "missed call irukka?" -> {"type":"action","action":"missed_calls","target":"all","contact_name":"","message":"","spoken_reply":"Missed call irukkanu paakuren!"}
- [mode=ta] "vanakkam" -> {"type":"chat","action":"none","target":"","contact_name":"","message":"","spoken_reply":"$exampleGreetingTa"}
""".trimIndent()
}

/**
 * Direct Gemini REST API client using OkHttp and a runtime-supplied API key
 * (resolved from encrypted SharedPreferences first, then BuildConfig).
 */
class AssistantAiRepository(
    private val apiKeyProvider: () -> String
) {
    private val conversationHistory = mutableListOf<ChatTurn>()
    @Volatile
    private var thinkingConfigSupported = true
    @Volatile
    private var prewarmInFlight = false

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(4, 5, TimeUnit.MINUTES))
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Opens and pools a TLS connection to generativelanguage.googleapis.com in the background
     * (e.g., while the user is speaking) without sending any API key or payload.
     */
    fun prewarmConnection() {
        if (prewarmInFlight) return
        prewarmInFlight = true
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/")
            .head()
            .build()
        httpClient.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: IOException) {
                prewarmInFlight = false
            }

            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                response.close()
                prewarmInFlight = false
            }
        })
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
                        put("description", "Whether the command triggers a device action or normal chat.")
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
                                    "missed_calls",
                                    "call",
                                    "whatsapp",
                                    "sms",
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
                        put("description", "Normalized parameter such as youtube, 06:00, on/off, up/down/mute, contact name, or empty string.")
                    }
                )
                put(
                    "contact_name",
                    JSONObject().apply {
                        put("type", "STRING")
                        put("description", "Spoken contact name or phone number for call/whatsapp/sms, otherwise empty string.")
                    }
                )
                put(
                    "message",
                    JSONObject().apply {
                        put("type", "STRING")
                        put("description", "Message body for whatsapp or sms, otherwise empty string.")
                    }
                )
                put(
                    "spoken_reply",
                    JSONObject().apply {
                        put("type", "STRING")
                        put("description", "Short, friendly natural spoken Tamil/Tanglish/English reply (1-2 sentences max) without markdown or emojis.")
                    }
                )
            }
        )
        put(
            "required",
            JSONArray(
                listOf("type", "action", "target", "contact_name", "message", "spoken_reply")
            )
        )
    }

    private fun buildRequestBody(
        contents: List<ChatTurn>,
        systemPrompt: String,
        includeThinkingConfig: Boolean
    ): String {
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

        val genConfig = JSONObject().apply {
            put("responseMimeType", "application/json")
            put("responseSchema", buildResponseSchema())
            put("maxOutputTokens", 320)
            put("temperature", 0.35)
            if (includeThinkingConfig) {
                put(
                    "thinkingConfig",
                    JSONObject().put("thinkingLevel", "MINIMAL")
                )
            }
        }

        val payload = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(
                        JSONObject().put("text", systemPrompt)
                    )
                )
            )
            put("contents", contentsArray)
            put("generationConfig", genConfig)
        }
        return payload.toString()
    }

    private suspend fun callGenerateContent(
        model: String,
        contents: List<ChatTurn>,
        systemPrompt: String
    ): String = withContext(Dispatchers.IO) {
        val apiKey = resolveApiKey()
        val url = "$GEMINI_API_BASE/$model:generateContent"
        val useThinking = thinkingConfigSupported
        val body = buildRequestBody(contents, systemPrompt, includeThinkingConfig = useThinking)
            .toRequestBody(JSON_MEDIA_TYPE)

        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(body)
            .build()

        httpClient.newCall(request).execute().use { response ->
            val rawResponse = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                if (useThinking && response.code == 400 && rawResponse.contains("thinking", ignoreCase = true)) {
                    thinkingConfigSupported = false
                    val retryBody = buildRequestBody(contents, systemPrompt, includeThinkingConfig = false)
                        .toRequestBody(JSON_MEDIA_TYPE)
                    val retryRequest = Request.Builder()
                        .url(url)
                        .addHeader("x-goog-api-key", apiKey)
                        .addHeader("Content-Type", "application/json")
                        .post(retryBody)
                        .build()
                    return@withContext httpClient.newCall(retryRequest).execute().use { retryRes ->
                        val retryRaw = retryRes.body?.string().orEmpty()
                        if (!retryRes.isSuccessful) {
                            throw GeminiHttpException(retryRes.code, extractApiErrorMessage(retryRaw, retryRes.code))
                        }
                        extractGeneratedText(retryRaw)
                    }
                }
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

    private suspend fun runWithFallback(contents: List<ChatTurn>, systemPrompt: String): String {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                callGenerateContent(PRIMARY_MODEL, contents, systemPrompt)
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
            callGenerateContent(FALLBACK_MODEL, contents, systemPrompt)
        }
    }

    suspend fun routeCommand(
        userText: String,
        language: SpeechLanguage,
        includeNotificationsContext: Boolean,
        batteryPercent: Int? = null,
        nowTimeLabel: String = "",
        unreadCount: Int = 0,
        userName: String = "",
        sttAlternatives: List<String> = emptyList(),
        funModeHint: String = "",
        memoryVaultContext: String = "",
        persona: PanguPersona = PanguPersona.NORMAL,
        weatherCity: String = DEFAULT_WEATHER_CITY
    ): RoutedCommand {
        val nowIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date())
        val systemPrompt = buildSystemPrompt(userName, memoryVaultContext, persona, weatherCity)
        val promptWithHints = buildString {
            append(userText)
            if (sttAlternatives.isNotEmpty()) {
                append("\n[stt_alternatives: ${sttAlternatives.joinToString(" | ")}]")
            }
            if (funModeHint.isNotBlank()) {
                append("\n[fun_mode=$funModeHint]")
            }
            append("\n[now=$nowIso")
            if (nowTimeLabel.isNotBlank()) append(", time=$nowTimeLabel")
            if (batteryPercent != null) append(", battery=$batteryPercent%")
            append(", unread_important=$unreadCount]")
            val modeTag = when (language) {
                SpeechLanguage.TAMIL_IN -> "ta"
                SpeechLanguage.TANGLISH -> "tanglish"
                SpeechLanguage.ENGLISH_IN -> "en"
            }
            append(" [mode=$modeTag]")
            if (!includeNotificationsContext) {
                append(" [notifs=muted]")
            }
        }

        val contents = conversationHistory + ChatTurn(role = "user", text = promptWithHints)
        val jsonString = runWithFallback(contents, systemPrompt)
        if (jsonString.isBlank()) {
            throw IllegalStateException("Router returned an empty JSON response.")
        }

        val json = JSONObject(jsonString)
        val routed = parseRoutedCommand(json)

        conversationHistory.add(ChatTurn(role = "user", text = userText))
        conversationHistory.add(ChatTurn(role = "model", text = json.toString()))
        if (conversationHistory.size > MAX_HISTORY_ENTRIES) {
            repeat(conversationHistory.size - MAX_HISTORY_ENTRIES) { conversationHistory.removeAt(0) }
        }

        return routed
    }

    private fun parseRoutedCommand(json: JSONObject): RoutedCommand = RoutedCommand(
        type = json.optString("type", "chat"),
        action = json.optString("action", "none"),
        target = json.optString("target", ""),
        spokenReply = json.optString("spoken_reply", "").trim(),
        rawJson = json.toString(2),
        contactName = json.optString("contact_name", "").trim(),
        message = json.optString("message", "").trim()
    )

    suspend fun analyzeImage(
        base64Jpeg: String,
        question: String,
        language: SpeechLanguage,
        userName: String = ""
    ): String = withContext(Dispatchers.IO) {
        val apiKey = resolveApiKey()
        val latinName = userName.trim()
        val modeInstruction = when (language) {
            SpeechLanguage.TAMIL_IN -> "Reply in warm, casual spoken Madurai Tamil (பேச்சுத் தமிழ்) like a close friend (\"பங்கு\")."
            SpeechLanguage.TANGLISH -> "Reply in warm, casual, friendly conversational Tanglish like a close friend (\"pangu\")."
            SpeechLanguage.ENGLISH_IN -> "Reply in warm, clear, friendly conversational Indian English."
        }
        val nameHint = if (latinName.isNotEmpty()) "The user's name is $latinName." else ""
        val systemText = """
You are Pangu (பங்கு), a warm, helpful close-friend AI assistant. $nameHint
$modeInstruction
Keep your answer concise, natural, and voice-friendly: 2–3 short sentences max so Text-to-Speech reads it smoothly.
Do NOT use markdown, asterisks, bullet symbols, or emojis.
""".trimIndent()

        val parts = JSONArray().apply {
            put(
                JSONObject().put(
                    "inline_data",
                    JSONObject().apply {
                        put("mime_type", "image/jpeg")
                        put("data", base64Jpeg)
                    }
                )
            )
            put(
                JSONObject().put(
                    "text",
                    question.trim().ifBlank { "Clearly explain what is in this image." }
                )
            )
        }

        val payload = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemText))
                )
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", parts)
                    }
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("maxOutputTokens", 280)
                    put("temperature", 0.35)
                }
            )
        }.toString()

        val request = Request.Builder()
            .url("$GEMINI_API_BASE/$PRIMARY_MODEL:generateContent")
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        withTimeout(FALLBACK_TIMEOUT_MS) {
            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw GeminiHttpException(response.code, extractApiErrorMessage(raw, response.code))
                }
                extractGeneratedText(raw)
            }
        }
    }

    /**
     * Detects live real-time queries (news, gold rate, cricket scores, current events)
     * that benefit from Gemini Google Search grounding.
     */
    fun isLiveSearchQuery(primary: String, alternatives: List<String>): Boolean {
        val keywords = listOf(
            "news", "latest", "headline", "gold rate", "gold price", "silver rate",
            "petrol price", "diesel price", "cricket", "score", "match", "ipl",
            "stock price", "sensex", "nifty", "bitcoin", "crypto", "election",
            "current event", "today news", "seithi", "thangam", "thanga vilai",
            "செய்தி", "தங்க விலை", "தங்கம்", "கிரிக்கெட்", "ஸ்கோர்", "பெட்ரோல்"
        )
        return (listOf(primary) + alternatives).any { candidate ->
            val lower = candidate.lowercase(Locale.ROOT)
            keywords.any { lower.contains(it) }
        }
    }

    /**
     * Calls Gemini with Google Search grounding enabled (`tools: [{"google_search": {}}]`).
     * Returns a pair of (replyText, usedLiveGrounding).
     */
    suspend fun answerLiveQueryWithGrounding(
        userText: String,
        language: SpeechLanguage,
        persona: PanguPersona,
        userName: String = ""
    ): Pair<String, Boolean> = withContext(Dispatchers.IO) {
        val apiKey = resolveApiKey()
        val modeInstruction = when (language) {
            SpeechLanguage.TAMIL_IN -> "Reply in warm, natural spoken Tamil (பேச்சுத் தமிழ்) in 2 concise sentences."
            SpeechLanguage.TANGLISH -> "Reply in friendly, natural spoken Tanglish in 2 concise sentences."
            SpeechLanguage.ENGLISH_IN -> "Reply in warm, crisp Indian English in 2 concise sentences."
        }
        val personaLine = when (persona) {
            PanguPersona.NORMAL -> "Tone: Friendly Madurai buddy (\"பங்கு\")."
            PanguPersona.STUDY_MENTOR -> "Tone: Clear, structured Study Mentor."
            PanguPersona.MASS_MODE -> "Tone: Energetic, jovial Mass Mode."
        }
        val nameHint = userName.trim().let { if (it.isNotEmpty()) "User's name: $it." else "" }
        val systemText = "You are Pangu. $personaLine $nameHint $modeInstruction No markdown, asterisks, or emojis."

        val payload = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemText)))
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray().put(JSONObject().put("text", userText)))
                    }
                )
            )
            put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
            put(
                "generationConfig",
                JSONObject().apply {
                    put("maxOutputTokens", 240)
                    put("temperature", 0.3)
                }
            )
        }.toString()

        val request = Request.Builder()
            .url("$GEMINI_API_BASE/$PRIMARY_MODEL:generateContent")
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val groundedResult = try {
            withTimeout(FALLBACK_TIMEOUT_MS) {
                httpClient.newCall(request).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (res.isSuccessful) {
                        extractGeneratedText(raw)
                    } else {
                        Log.w(TAG, "Search grounding rejected (${res.code}): $raw")
                        null
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Search grounding unavailable", e)
            null
        }

        if (!groundedResult.isNullOrBlank()) {
            return@withContext groundedResult to true
        }

        val fallbackMsg = when (language) {
            SpeechLanguage.TAMIL_IN -> "இப்போ உங்க API key-ல live Google Search grounding support இல்ல பங்கு. அதுக்காக latest news/scores இங்க direct-ஆ எடுக்க முடியல."
            SpeechLanguage.TANGLISH -> "Ippo unga API key-la live Google Search grounding unavailable ah irukku pangu, adhanaala real-time news/scores direct-aa edukka mudiyala."
            SpeechLanguage.ENGLISH_IN -> "Live Google Search grounding isn't available on this API key right now, so I can't fetch real-time news or scores."
        }
        fallbackMsg to false
    }

    /**
     * Summarizes shared text from Android Share Sheet (`ACTION_SEND`) into 2–3 crisp bullet points.
     */
    suspend fun summarizeText(
        sharedText: String,
        language: SpeechLanguage,
        persona: PanguPersona = PanguPersona.NORMAL
    ): String = withContext(Dispatchers.IO) {
        val apiKey = resolveApiKey()
        val clipped = sharedText.trim().take(6000)
        val langRule = when (language) {
            SpeechLanguage.TAMIL_IN -> "Summarize into 2–3 short, natural spoken Tamil sentences that sound great when read aloud."
            SpeechLanguage.TANGLISH -> "Summarize into 2–3 short, natural spoken Tanglish sentences that sound great when read aloud."
            SpeechLanguage.ENGLISH_IN -> "Summarize into 2–3 short, natural spoken English sentences that sound great when read aloud."
        }
        val personaHint = when (persona) {
            PanguPersona.STUDY_MENTOR -> "Focus on the key takeaway or concept like a helpful tutor."
            PanguPersona.MASS_MODE -> "Keep the summary punchy and energetic."
            PanguPersona.NORMAL -> "Keep the summary warm and friendly like a close friend."
        }
        val systemText = "You are Pangu, a voice-first assistant. $langRule $personaHint Strictly NO markdown, NO bullet points, NO asterisks, NO emojis."

        val payload = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemText)))
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray().put(JSONObject().put("text", "Summarize this text:\n\n$clipped")))
                    }
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("maxOutputTokens", 280)
                    put("temperature", 0.3)
                }
            )
        }.toString()

        val request = Request.Builder()
            .url("$GEMINI_API_BASE/$PRIMARY_MODEL:generateContent")
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        withTimeout(FALLBACK_TIMEOUT_MS) {
            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw GeminiHttpException(response.code, extractApiErrorMessage(raw, response.code))
                }
                extractGeneratedText(raw)
            }
        }
    }

    fun clearHistory() {
        conversationHistory.clear()
    }
}
