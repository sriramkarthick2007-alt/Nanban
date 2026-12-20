package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.webkit.JavascriptInterface
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class MemoryItem(
    val id: String,
    val key: String,
    val value: String,
    val timestampMs: Long,
    val formattedTime: String
)

/**
 * Offline persistent personal memory store backed by SharedPreferences + JSONArray.
 * Supports save, search (Tamil/English/Tanglish tokens), delete, and reactive Flow updates.
 * Also exposes `@JavascriptInterface` methods (`saveMemory` and `getAllMemories`) so a
 * WebView JavaScript bridge can read and write memories seamlessly:
 *   webView.addJavascriptInterface(memoryManager, "AndroidMemory")
 */
class MemoryManager(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _memoriesFlow = MutableStateFlow(loadAllInternal())
    val memoriesFlow: StateFlow<List<MemoryItem>> = _memoriesFlow.asStateFlow()

    /**
     * WebView JS bridge method:
     *   window.AndroidMemory.saveMemory("bike key", "on the table")
     */
    @JavascriptInterface
    fun saveMemory(key: String, value: String): String {
        val saved = saveMemoryItem(key, value)
        return toJsonObject(saved).toString()
    }

    /**
     * WebView JS bridge method:
     *   const memories = JSON.parse(window.AndroidMemory.getAllMemories())
     */
    @JavascriptInterface
    fun getAllMemories(): String {
        return toJsonArray(_memoriesFlow.value).toString()
    }

    fun saveMemoryItem(rawKey: String, rawValue: String, timestampMs: Long = System.currentTimeMillis()): MemoryItem {
        val cleanKey = rawKey.trim().ifEmpty { "note" }
        val cleanValue = rawValue.trim()
        val formattedTime = formatTimestamp(timestampMs)

        val current = loadAllInternal().toMutableList()
        // Avoid duplicate exact keys by updating the existing entry when it matches case-insensitively.
        val existingIdx = current.indexOfFirst { it.key.equals(cleanKey, ignoreCase = true) }
        val item = MemoryItem(
            id = if (existingIdx >= 0) current[existingIdx].id else UUID.randomUUID().toString(),
            key = cleanKey,
            value = cleanValue,
            timestampMs = timestampMs,
            formattedTime = formattedTime
        )

        if (existingIdx >= 0) {
            current.removeAt(existingIdx)
        }
        current.add(0, item)
        val capped = current.take(MAX_MEMORIES)
        persist(capped)
        return item
    }

    fun listAll(): List<MemoryItem> = loadAllInternal().also { _memoriesFlow.value = it }

    fun search(query: String): List<MemoryItem> {
        val all = loadAllInternal()
        if (all.isEmpty()) return emptyList()

        val tokens = query.lowercase()
            .split(Regex("[\\s,.;:!?\"'()\\-_/]+"))
            .filter { it.length >= 2 }

        if (tokens.isEmpty()) return all.take(MAX_RECALL_CONTEXT)

        val scored = all.mapNotNull { item ->
            val keyLower = item.key.lowercase()
            val valueLower = item.value.lowercase()
            val score = tokens.count { token -> token in keyLower || token in valueLower }
            if (score > 0) item to score else null
        }.sortedByDescending { it.second }

        // If cross-language query (e.g., Tamil query vs Tanglish key) yielded zero exact token hits,
        // pass the most recent stored memories so Gemini can semantically match them accurately.
        return if (scored.isNotEmpty()) {
            scored.map { it.first }.take(MAX_RECALL_CONTEXT)
        } else {
            all.take(MAX_RECALL_CONTEXT)
        }
    }

    fun deleteMemory(id: String) {
        val updated = loadAllInternal().filterNot { it.id == id }
        persist(updated)
    }

    fun clearAll() {
        persist(emptyList())
    }

    private fun loadAllInternal(): List<MemoryItem> {
        val raw = prefs.getString(KEY_MEMORIES_JSON, null)
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val ts = obj.optLong("timestampMs", 0L)
                    add(
                        MemoryItem(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            key = obj.optString("key"),
                            value = obj.optString("value"),
                            timestampMs = ts,
                            formattedTime = obj.optString("formattedTime").ifBlank { formatTimestamp(ts) }
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun persist(items: List<MemoryItem>) {
        prefs.edit()
            .putString(KEY_MEMORIES_JSON, toJsonArray(items).toString())
            .commit()
        _memoriesFlow.value = items
    }

    private fun toJsonArray(items: List<MemoryItem>): JSONArray {
        val array = JSONArray()
        items.forEach { array.put(toJsonObject(it)) }
        return array
    }

    private fun toJsonObject(item: MemoryItem): JSONObject = JSONObject().apply {
        put("id", item.id)
        put("key", item.key)
        put("value", item.value)
        put("timestampMs", item.timestampMs)
        put("formattedTime", item.formattedTime)
    }

    private fun formatTimestamp(timestampMs: Long): String {
        val date = if (timestampMs > 0L) Date(timestampMs) else Date()
        return SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(date)
    }

    companion object {
        private const val PREFS_NAME = "personal_ai_memories"
        private const val KEY_MEMORIES_JSON = "saved_memories_json"
        private const val MAX_MEMORIES = 100
        private const val MAX_RECALL_CONTEXT = 12
    }
}
