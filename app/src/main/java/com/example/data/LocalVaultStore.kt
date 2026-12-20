package com.example.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class VaultNoteEntry(
    val id: String,
    val text: String,
    val timestampMillis: Long
) {
    fun formattedTimestamp(): String =
        SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(timestampMillis))
}

/**
 * Strictly offline SharedPreferences JSON store used for both Personal Memory Vault
 * and Offline Quick Notes (separate preference files so existing keys stay untouched).
 */
class LocalJsonEntryStore(
    context: Context,
    prefsName: String,
    private val keyName: String,
    private val maxEntries: Int = 200
) {
    private val prefs = context.applicationContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    fun loadAll(): List<VaultNoteEntry> {
        val raw = prefs.getString(keyName, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").ifBlank { UUID.randomUUID().toString() }
                    val text = obj.optString("text", "").trim()
                    val ts = obj.optLong("ts", 0L).let { if (it > 0L) it else System.currentTimeMillis() }
                    if (text.isNotEmpty()) {
                        add(VaultNoteEntry(id = id, text = text, timestampMillis = ts))
                    }
                }
            }.sortedByDescending { it.timestampMillis }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun add(rawText: String): List<VaultNoteEntry> {
        val clean = rawText.trim()
        if (clean.isEmpty()) return loadAll()
        val entry = VaultNoteEntry(
            id = UUID.randomUUID().toString(),
            text = clean,
            timestampMillis = System.currentTimeMillis()
        )
        val updated = (listOf(entry) + loadAll()).take(maxEntries)
        saveAll(updated)
        return updated
    }

    fun update(id: String, newText: String): List<VaultNoteEntry> {
        val clean = newText.trim()
        if (clean.isEmpty()) return loadAll()
        val updated = loadAll().map { entry ->
            if (entry.id == id) entry.copy(text = clean, timestampMillis = System.currentTimeMillis())
            else entry
        }.sortedByDescending { it.timestampMillis }
        saveAll(updated)
        return updated
    }

    fun delete(id: String): List<VaultNoteEntry> {
        val updated = loadAll().filterNot { it.id == id }
        saveAll(updated)
        return updated
    }

    fun replaceAll(entries: List<VaultNoteEntry>): List<VaultNoteEntry> {
        val cleaned = entries
            .filter { it.text.isNotBlank() }
            .distinctBy { it.id }
            .sortedByDescending { it.timestampMillis }
            .take(maxEntries)
        saveAll(cleaned)
        return cleaned
    }

    private fun saveAll(entries: List<VaultNoteEntry>) {
        val array = JSONArray()
        entries.forEach { e ->
            array.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("text", e.text)
                    put("ts", e.timestampMillis)
                }
            )
        }
        prefs.edit().putString(keyName, array.toString()).apply()
    }
}

class MemoryVaultStore(context: Context) {
    private val delegate = LocalJsonEntryStore(
        context = context,
        prefsName = "pangu_memory_vault_prefs",
        keyName = "saved_memories_json",
        maxEntries = 100
    )

    fun loadAll(): List<VaultNoteEntry> = delegate.loadAll()
    fun add(fact: String): List<VaultNoteEntry> = delegate.add(fact)
    fun update(id: String, newFact: String): List<VaultNoteEntry> = delegate.update(id, newFact)
    fun delete(id: String): List<VaultNoteEntry> = delegate.delete(id)
    fun replaceAll(entries: List<VaultNoteEntry>): List<VaultNoteEntry> = delegate.replaceAll(entries)

    fun buildPromptContext(maxItems: Int = 20): String {
        val items = delegate.loadAll().take(maxItems)
        if (items.isEmpty()) return ""
        return items.joinToString("\n") { "- ${it.text}" }
    }
}

class QuickNotesStore(context: Context) {
    private val delegate = LocalJsonEntryStore(
        context = context,
        prefsName = "pangu_quick_notes_prefs",
        keyName = "quick_notes_json",
        maxEntries = 200
    )

    fun loadAll(): List<VaultNoteEntry> = delegate.loadAll()
    fun add(note: String): List<VaultNoteEntry> = delegate.add(note)
    fun update(id: String, newNote: String): List<VaultNoteEntry> = delegate.update(id, newNote)
    fun delete(id: String): List<VaultNoteEntry> = delegate.delete(id)
    fun replaceAll(entries: List<VaultNoteEntry>): List<VaultNoteEntry> = delegate.replaceAll(entries)
}

sealed class VaultNotesCommand {
    data class SaveMemory(val fact: String) : VaultNotesCommand()
    data class SaveNote(val text: String) : VaultNotesCommand()
    data object ShowAndReadNotes : VaultNotesCommand()
}

/**
 * Parses Tamil, Tanglish, and English voice commands for Personal Memory Vault
 * and Offline Quick Notes BEFORE calling Gemini API (works 100% offline).
 */
object VaultNotesParser {

    private val SAVE_MEMORY_PATTERNS = listOf(
        Regex("""^(?:nyabagam|nyabakam|nabagam)\s+(?:vachiko|vachikonga|vaiko|vechiko|vei)[:,\-\s]+(.+)$""", RegexOption.IGNORE_CASE),
        Regex("""^remember\s+(?:that|this)?[:,\-\s]+(.+)$""", RegexOption.IGNORE_CASE),
        Regex("""^save\s+(?:this|fact|memory)[:,\-\s]+(.+)$""", RegexOption.IGNORE_CASE),
        Regex("""^(?:ஞாபகம்\s*வச்சுக்கோ|ஞாபகம்\s*வைத்துக்கொள்|சேமித்து\s*வை)[:,\-\s]+(.+)$""")
    )

    private val SAVE_NOTE_PATTERNS = listOf(
        Regex("""^note\s+(?:pottuko|pottukonga|podu|eduthuko|save)[:,\-\s]+(.+)$""", RegexOption.IGNORE_CASE),
        Regex("""^(?:take\s+a\s+note|add\s+(?:a\s+)?note|save\s+(?:a\s+)?note|new\s+note|write\s+(?:a\s+)?note)[:,\-\s]+(.+)$""", RegexOption.IGNORE_CASE),
        Regex("""^(?:நோட்\s*போடு|நோட்\s*போட்டுக்கோ|நோட்ஸ்ல\s*சேர்|நோட்\s*எடு)[:,\-\s]+(.+)$""")
    )

    fun parse(primaryText: String, alternatives: List<String> = emptyList()): VaultNotesCommand? {
        val candidates = (listOf(primaryText) + alternatives)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        for (raw in candidates) {
            val cmd = parseSingle(raw)
            if (cmd != null) return cmd
        }
        return null
    }

    private fun parseSingle(raw: String): VaultNotesCommand? {
        val lower = raw.lowercase()

        // Show / read notes commands.
        if (lower.contains("notes kaattu") || lower.contains("notes kattu") ||
            lower.contains("en notes enna") || lower.contains("read my notes") ||
            lower.contains("show notes") || lower.contains("show my notes") ||
            lower.contains("open notes") || lower.contains("my notes") ||
            lower.contains("நோட்ஸ் காட்டு") || lower.contains("என் நோட்ஸ்")
        ) {
            return VaultNotesCommand.ShowAndReadNotes
        }

        // Save memory fact commands.
        for (regex in SAVE_MEMORY_PATTERNS) {
            val match = regex.find(raw)
            val fact = match?.groupValues?.getOrNull(1)?.trim()?.trim('"', '\'', ' ')
            if (!fact.isNullOrBlank() && fact.length >= 2) {
                return VaultNotesCommand.SaveMemory(fact)
            }
        }

        // Save quick note commands.
        for (regex in SAVE_NOTE_PATTERNS) {
            val match = regex.find(raw)
            val noteText = match?.groupValues?.getOrNull(1)?.trim()?.trim('"', '\'', ' ')
            if (!noteText.isNullOrBlank() && noteText.length >= 2) {
                return VaultNotesCommand.SaveNote(noteText)
            }
        }

        return null
    }

    fun formatMemorySavedReply(language: SpeechLanguage): String = when (language) {
        SpeechLanguage.TAMIL_IN -> "சரி பங்கு, ஞாபகம் வச்சிக்கிட்டேன்!"
        SpeechLanguage.TANGLISH -> "Done pangu, nyabagam vachikitten!"
        SpeechLanguage.ENGLISH_IN -> "Got it! Saved that to your Memory Vault."
    }

    fun formatNoteSavedReply(language: SpeechLanguage): String = when (language) {
        SpeechLanguage.TAMIL_IN -> "சரி பங்கு, நோட் சேவ் பண்ணிட்டேன்!"
        SpeechLanguage.TANGLISH -> "Done pangu, note save pannitten!"
        SpeechLanguage.ENGLISH_IN -> "Saved to your Quick Notes!"
    }

    fun formatReadNotesReply(notes: List<VaultNoteEntry>, language: SpeechLanguage): String {
        val latest = notes.take(3)
        if (latest.isEmpty()) {
            return when (language) {
                SpeechLanguage.TAMIL_IN -> "இப்போ எந்த நோட்ஸும் இல்ல பங்கு!"
                SpeechLanguage.TANGLISH -> "Ippo endha notes-um illa pangu!"
                SpeechLanguage.ENGLISH_IN -> "You don't have any saved notes yet."
            }
        }
        val spokenList = latest.mapIndexed { idx, entry -> "${idx + 1}. ${entry.text}" }.joinToString(". ")
        return when (language) {
            SpeechLanguage.TAMIL_IN -> "உங்க கடைசி ${latest.size} நோட்ஸ் இதோ பங்கு: $spokenList"
            SpeechLanguage.TANGLISH -> "Unga latest ${latest.size} notes idho pangu: $spokenList"
            SpeechLanguage.ENGLISH_IN -> "Here are your latest ${latest.size} notes: $spokenList"
        }
    }
}
