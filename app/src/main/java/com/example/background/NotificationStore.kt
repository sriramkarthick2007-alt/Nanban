package com.example.background

import android.content.Context
import android.content.SharedPreferences
import androidx.core.app.NotificationManagerCompat
import com.example.data.SpeechLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class NotificationCategory(val label: String) {
    WHATSAPP("WhatsApp"),
    MISSED_CALL("Missed Call"),
    SMS("Messages")
}

data class CapturedNotification(
    val id: String,
    val category: NotificationCategory,
    val appName: String,
    val title: String,
    val text: String,
    val timestampMs: Long
)

data class NotificationSummary(
    val whatsappCount: Int = 0,
    val missedCallCount: Int = 0,
    val smsCount: Int = 0,
    val recent: List<CapturedNotification> = emptyList()
) {
    val totalCount: Int get() = whatsappCount + missedCallCount + smsCount
}

object NotificationStore {
    private const val PREFS_NAME = "personal_ai_background_prefs"
    private const val KEY_LAST_GREETED_DATE = "last_greeted_date"
    private const val KEY_WHATSAPP_COUNT = "unread_whatsapp_count"
    private const val KEY_MISSED_CALL_COUNT = "unread_missed_call_count"
    private const val KEY_SMS_COUNT = "unread_sms_count"
    private const val KEY_RECENT_JSON = "recent_notifications_json"
    private const val KEY_AUTO_GREET = "bg_auto_greet"
    private const val KEY_READ_NOTIFICATIONS = "bg_read_notifications"
    private const val KEY_PRIVACY_MODE = "bg_privacy_mode"
    private const val KEY_LANGUAGE = "bg_language"
    private const val MAX_STORED_NOTIFICATIONS = 20

    private val _summaryFlow = MutableStateFlow(NotificationSummary())
    val summaryFlow: StateFlow<NotificationSummary> = _summaryFlow.asStateFlow()

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isNotificationAccessGranted(context: Context): Boolean {
        val enabledPackages = NotificationManagerCompat.getEnabledListenerPackages(context)
        return enabledPackages.contains(context.packageName)
    }

    fun hydrate(context: Context): NotificationSummary {
        val p = prefs(context)
        val summary = NotificationSummary(
            whatsappCount = p.getInt(KEY_WHATSAPP_COUNT, 0),
            missedCallCount = p.getInt(KEY_MISSED_CALL_COUNT, 0),
            smsCount = p.getInt(KEY_SMS_COUNT, 0),
            recent = decodeRecent(p.getString(KEY_RECENT_JSON, null))
        )
        _summaryFlow.value = summary
        return summary
    }

    fun recordNotification(context: Context, item: CapturedNotification): NotificationSummary {
        val p = prefs(context)
        val whatsapp = p.getInt(KEY_WHATSAPP_COUNT, 0) +
            if (item.category == NotificationCategory.WHATSAPP) 1 else 0
        val missed = p.getInt(KEY_MISSED_CALL_COUNT, 0) +
            if (item.category == NotificationCategory.MISSED_CALL) 1 else 0
        val sms = p.getInt(KEY_SMS_COUNT, 0) +
            if (item.category == NotificationCategory.SMS) 1 else 0

        val updatedRecent = (listOf(item) + decodeRecent(p.getString(KEY_RECENT_JSON, null)))
            .take(MAX_STORED_NOTIFICATIONS)

        p.edit()
            .putInt(KEY_WHATSAPP_COUNT, whatsapp)
            .putInt(KEY_MISSED_CALL_COUNT, missed)
            .putInt(KEY_SMS_COUNT, sms)
            .putString(KEY_RECENT_JSON, encodeRecent(updatedRecent))
            .apply()

        val summary = NotificationSummary(whatsapp, missed, sms, updatedRecent)
        _summaryFlow.value = summary
        return summary
    }

    fun clearUnreadCounts(context: Context) {
        prefs(context).edit()
            .putInt(KEY_WHATSAPP_COUNT, 0)
            .putInt(KEY_MISSED_CALL_COUNT, 0)
            .putInt(KEY_SMS_COUNT, 0)
            .putString(KEY_RECENT_JSON, "[]")
            .apply()
        _summaryFlow.value = NotificationSummary()
    }

    // Mirror user preferences synchronously so background BroadcastReceiver & Service stay in sync.
    fun syncPreferences(
        context: Context,
        autoGreet: Boolean? = null,
        readNotifications: Boolean? = null,
        privacyMode: Boolean? = null,
        language: SpeechLanguage? = null
    ) {
        val editor = prefs(context).edit()
        autoGreet?.let { editor.putBoolean(KEY_AUTO_GREET, it) }
        readNotifications?.let { editor.putBoolean(KEY_READ_NOTIFICATIONS, it) }
        privacyMode?.let { editor.putBoolean(KEY_PRIVACY_MODE, it) }
        language?.let { editor.putString(KEY_LANGUAGE, it.bcp47) }
        editor.apply()
    }

    fun isAutoGreetEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_GREET, false)

    fun isReadNotificationsEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_READ_NOTIFICATIONS, true)

    fun isPrivacyModeEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PRIVACY_MODE, false)

    fun getSpeechLanguage(context: Context): SpeechLanguage =
        SpeechLanguage.fromCode(prefs(context).getString(KEY_LANGUAGE, SpeechLanguage.ENGLISH_IN.bcp47))

    fun shouldTriggerUnlockBriefingNow(context: Context, calendar: Calendar = Calendar.getInstance()): Boolean {
        if (!isAutoGreetEnabled(context)) return false
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        if (hour < 5) return false

        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(calendar.time)
        val lastGreeted = prefs(context).getString(KEY_LAST_GREETED_DATE, null)
        return lastGreeted != today
    }

    fun markGreetedToday(context: Context, date: Date = Date()) {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date)
        prefs(context).edit().putString(KEY_LAST_GREETED_DATE, today).commit()
    }

    fun getLastGreetedDate(context: Context): String? =
        prefs(context).getString(KEY_LAST_GREETED_DATE, null)

    fun buildMorningBriefingText(
        summary: NotificationSummary,
        language: SpeechLanguage,
        includeNotifications: Boolean,
        earphonesConnected: Boolean,
        privacyModeEnabled: Boolean
    ): String {
        val hasRealNotifications = summary.totalCount > 0
        val allowDetailed = !privacyModeEnabled || earphonesConnected

        if (!includeNotifications) {
            return if (language == SpeechLanguage.TAMIL_IN) {
                "காலை வணக்கம்! இன்னைக்கு மதுரையில 32°C வெப்பம் இருக்கும். அமைதியான காலைக்காக notifications mute செய்யப்பட்டுள்ளது."
            } else {
                "Good morning! Today's weather in Madurai looks warm at 32°C. Notifications are muted for a quiet start."
            }
        }

        if (!hasRealNotifications) {
            return if (language == SpeechLanguage.TAMIL_IN) {
                "காலை வணக்கம்! இன்னைக்கு மதுரையில 32°C வெப்பம் இருக்கும். உங்களுக்கு 2 WhatsApp messages மற்றும் 1 missed call இருக்கு."
            } else {
                "Good morning! Today's weather in Madurai looks warm at 32°C. You have 2 WhatsApp messages and 1 missed call."
            }
        }

        val parts = mutableListOf<String>()
        if (summary.whatsappCount > 0) {
            val noun = if (summary.whatsappCount == 1) "message" else "messages"
            parts.add("${summary.whatsappCount} WhatsApp $noun")
        }
        if (summary.missedCallCount > 0) {
            val noun = if (summary.missedCallCount == 1) "missed call" else "missed calls"
            parts.add("${summary.missedCallCount} $noun")
        }
        if (summary.smsCount > 0) {
            val noun = if (summary.smsCount == 1) "SMS" else "SMS messages"
            parts.add("${summary.smsCount} $noun")
        }
        val summaryLine = parts.joinToString(" and ")

        return if (language == SpeechLanguage.TAMIL_IN) {
            if (allowDetailed && summary.recent.isNotEmpty()) {
                val latest = summary.recent.first()
                "காலை வணக்கம்! மதுரையில 32°C வெப்பம். உங்களுக்கு $summaryLine இருக்கு. Latest: ${latest.appName} - ${latest.title}."
            } else {
                "காலை வணக்கம்! மதுரையில 32°C வெப்பம். உங்களுக்கு $summaryLine இருக்கு."
            }
        } else {
            if (allowDetailed && summary.recent.isNotEmpty()) {
                val latest = summary.recent.first()
                "Good morning! Madurai looks warm at 32°C. You have $summaryLine. Latest from ${latest.title}: ${latest.text}."
            } else {
                "Good morning! Madurai looks warm at 32°C. You have $summaryLine."
            }
        }
    }

    fun buildIncomingNotificationSpeech(
        item: CapturedNotification,
        summary: NotificationSummary,
        earphonesConnected: Boolean,
        privacyModeEnabled: Boolean
    ): String {
        val speakFullDetails = earphonesConnected || !privacyModeEnabled
        return if (speakFullDetails) {
            val body = if (item.text.isNotBlank()) ": ${item.text}" else ""
            "${item.appName} from ${item.title}$body"
        } else {
            val count = when (item.category) {
                NotificationCategory.WHATSAPP -> summary.whatsappCount
                NotificationCategory.MISSED_CALL -> summary.missedCallCount
                NotificationCategory.SMS -> summary.smsCount
            }
            val noun = when (item.category) {
                NotificationCategory.WHATSAPP -> if (count == 1) "new WhatsApp message" else "new WhatsApp messages"
                NotificationCategory.MISSED_CALL -> if (count == 1) "missed call" else "missed calls"
                NotificationCategory.SMS -> if (count == 1) "new SMS message" else "new SMS messages"
            }
            "You have $count $noun"
        }
    }

    private fun encodeRecent(items: List<CapturedNotification>): String {
        val array = JSONArray()
        items.forEach { item ->
            val obj = JSONObject().apply {
                put("id", item.id)
                put("category", item.category.name)
                put("appName", item.appName)
                put("title", item.title)
                put("text", item.text)
                put("timestampMs", item.timestampMs)
            }
            array.put(obj)
        }
        return array.toString()
    }

    private fun decodeRecent(raw: String?): List<CapturedNotification> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val category = NotificationCategory.entries.firstOrNull {
                        it.name == obj.optString("category")
                    } ?: NotificationCategory.WHATSAPP
                    add(
                        CapturedNotification(
                            id = obj.optString("id"),
                            category = category,
                            appName = obj.optString("appName"),
                            title = obj.optString("title"),
                            text = obj.optString("text"),
                            timestampMs = obj.optLong("timestampMs", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
