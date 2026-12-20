package com.example.data

import android.content.Context
import android.net.Uri
import com.example.background.LocalReminder
import com.example.background.ReminderManager
import com.example.voice.WiZController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.UUID

data class BackupStats(
    val memoryCount: Int,
    val notesCount: Int,
    val remindersCount: Int
)

/**
 * Zero-permission local JSON backup & restore using Android's Storage Access Framework
 * (`ACTION_CREATE_DOCUMENT` / `ACTION_OPEN_DOCUMENT` URIs).
 *
 * Includes Memory Vault items, Quick Notes, active Reminders, WiZ bulb IP, and non-sensitive
 * assistant preferences. Explicitly excludes the Gemini API key.
 */
object PanguBackupManager {

    private const val BACKUP_FORMAT = "pangu_local_backup"
    private const val BACKUP_VERSION = 1

    suspend fun exportToUri(
        context: Context,
        uri: Uri,
        preferences: VoicePreferences,
        memoryVaultStore: MemoryVaultStore,
        quickNotesStore: QuickNotesStore,
        reminderManager: ReminderManager,
        wizController: WiZController
    ): BackupStats = withContext(Dispatchers.IO) {
        val memories = memoryVaultStore.loadAll()
        val notes = quickNotesStore.loadAll()
        val reminders = reminderManager.getActiveReminders()

        val root = JSONObject().apply {
            put("format", BACKUP_FORMAT)
            put("version", BACKUP_VERSION)
            put("exportedAt", System.currentTimeMillis())

            put("memories", JSONArray().apply {
                memories.forEach { entry ->
                    put(
                        JSONObject().apply {
                            put("id", entry.id)
                            put("text", entry.text)
                            put("ts", entry.timestampMillis)
                        }
                    )
                }
            })

            put("quickNotes", JSONArray().apply {
                notes.forEach { entry ->
                    put(
                        JSONObject().apply {
                            put("id", entry.id)
                            put("text", entry.text)
                            put("ts", entry.timestampMillis)
                        }
                    )
                }
            })

            put("reminders", JSONArray().apply {
                reminders.forEach { reminder ->
                    put(
                        JSONObject().apply {
                            put("id", reminder.id)
                            put("message", reminder.message)
                            put("triggerAt", reminder.triggerAtMillis)
                        }
                    )
                }
            })

            put("preferences", JSONObject().apply {
                put("autoGreetOnUnlock", preferences.autoGreetOnUnlock)
                put("readNotificationsAloud", preferences.readNotificationsAloud)
                put("privacyModeEarphonesOnly", preferences.privacyModeEarphonesOnly)
                put("liveConversationMode", preferences.liveConversationMode)
                put("briefModeEnabled", preferences.briefModeEnabled)
                put("batteryAlertsEnabled", preferences.batteryAlertsEnabled)
                put("announceIncomingCalls", preferences.announceIncomingCalls)
                put("userName", preferences.userName)
                put("speechLanguage", preferences.speechLanguage.bcp47)
                put("voiceStyle", preferences.voiceStyle.id)
                put("geminiVoice", preferences.geminiVoice.voiceName)
                put("speechRate", preferences.speechRate.toDouble())
                put("speechPitch", preferences.speechPitch.toDouble())
                put("wizBulbIp", wizController.loadBulbIp())
            })
        }

        val resolver = context.applicationContext.contentResolver
        resolver.openOutputStream(uri, "wt")?.use { out ->
            out.write(root.toString(2).toByteArray(Charsets.UTF_8))
            out.flush()
        } ?: throw IllegalStateException("Unable to open destination file for writing")

        BackupStats(
            memoryCount = memories.size,
            notesCount = notes.size,
            remindersCount = reminders.size
        )
    }

    suspend fun importFromUri(
        context: Context,
        uri: Uri,
        currentPreferences: VoicePreferences,
        prefsRepo: VoicePreferencesRepository,
        memoryVaultStore: MemoryVaultStore,
        quickNotesStore: QuickNotesStore,
        reminderManager: ReminderManager,
        wizController: WiZController
    ): BackupStats = withContext(Dispatchers.IO) {
        val resolver = context.applicationContext.contentResolver
        val rawJson = resolver.openInputStream(uri)?.use { stream ->
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
        } ?: throw IllegalStateException("Unable to read selected backup file")

        val root = JSONObject(rawJson)
        val memories = parseEntries(root.optJSONArray("memories"))
        val notes = parseEntries(root.optJSONArray("quickNotes"))
        val reminders = parseReminders(root.optJSONArray("reminders"))

        val restoredMemories = memoryVaultStore.replaceAll(memories)
        val restoredNotes = quickNotesStore.replaceAll(notes)
        val restoredReminders = reminderManager.restoreReminders(reminders)

        root.optJSONObject("preferences")?.let { p ->
            val updatedPrefs = currentPreferences.copy(
                autoGreetOnUnlock = p.optBoolean("autoGreetOnUnlock", currentPreferences.autoGreetOnUnlock),
                readNotificationsAloud = p.optBoolean("readNotificationsAloud", currentPreferences.readNotificationsAloud),
                privacyModeEarphonesOnly = p.optBoolean("privacyModeEarphonesOnly", currentPreferences.privacyModeEarphonesOnly),
                liveConversationMode = p.optBoolean("liveConversationMode", currentPreferences.liveConversationMode),
                briefModeEnabled = p.optBoolean("briefModeEnabled", currentPreferences.briefModeEnabled),
                batteryAlertsEnabled = p.optBoolean("batteryAlertsEnabled", currentPreferences.batteryAlertsEnabled),
                announceIncomingCalls = p.optBoolean("announceIncomingCalls", currentPreferences.announceIncomingCalls),
                userName = p.optString("userName", currentPreferences.userName).trim(),
                speechLanguage = SpeechLanguage.fromCode(p.optString("speechLanguage", currentPreferences.speechLanguage.bcp47)),
                voiceStyle = VoiceStyle.fromId(p.optString("voiceStyle", currentPreferences.voiceStyle.id)),
                geminiVoice = GeminiVoice.fromName(p.optString("geminiVoice", currentPreferences.geminiVoice.voiceName)),
                speechRate = p.optDouble("speechRate", currentPreferences.speechRate.toDouble()).toFloat().coerceIn(0.8f, 1.4f),
                speechPitch = p.optDouble("speechPitch", currentPreferences.speechPitch.toDouble()).toFloat().coerceIn(0.8f, 1.2f)
            )
            prefsRepo.restoreNonSensitive(updatedPrefs)

            if (p.has("wizBulbIp")) {
                val ip = p.optString("wizBulbIp", "").trim()
                if (ip.isEmpty() || wizController.isValidIpv4(ip)) {
                    wizController.saveBulbIp(ip)
                }
            }
        }

        BackupStats(
            memoryCount = restoredMemories.size,
            notesCount = restoredNotes.size,
            remindersCount = restoredReminders.size
        )
    }

    private fun parseEntries(array: JSONArray?): List<VaultNoteEntry> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").ifBlank { UUID.randomUUID().toString() }
                val text = obj.optString("text", "").trim()
                val ts = obj.optLong("ts", 0L).let { if (it > 0L) it else System.currentTimeMillis() }
                if (text.isNotEmpty()) {
                    add(VaultNoteEntry(id = id, text = text, timestampMillis = ts))
                }
            }
        }
    }

    private fun parseReminders(array: JSONArray?): List<LocalReminder> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optInt("id", 0)
                val msg = obj.optString("message", "").trim()
                val triggerAt = obj.optLong("triggerAt", 0L)
                if (id != 0 && msg.isNotEmpty() && triggerAt > 0L) {
                    add(LocalReminder(id = id, message = msg, triggerAtMillis = triggerAt))
                }
            }
        }
    }
}
