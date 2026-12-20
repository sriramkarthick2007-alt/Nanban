package com.example.background

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.BatteryManager
import androidx.core.app.NotificationManagerCompat
import com.example.data.SpeechLanguage
import com.example.data.resolveDisplayNameForLanguage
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
    private const val KEY_USER_NAME = "bg_user_name"
    private const val KEY_ANNOUNCE_CALLS = "bg_announce_incoming_calls"
    private const val KEY_SPEECH_RATE = "bg_speech_rate"
    private const val KEY_SPEECH_PITCH = "bg_speech_pitch"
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
        language: SpeechLanguage? = null,
        userName: String? = null,
        announceCalls: Boolean? = null,
        speechRate: Float? = null,
        speechPitch: Float? = null
    ) {
        val editor = prefs(context).edit()
        autoGreet?.let { editor.putBoolean(KEY_AUTO_GREET, it) }
        readNotifications?.let { editor.putBoolean(KEY_READ_NOTIFICATIONS, it) }
        privacyMode?.let { editor.putBoolean(KEY_PRIVACY_MODE, it) }
        language?.let { editor.putString(KEY_LANGUAGE, it.bcp47) }
        userName?.let { editor.putString(KEY_USER_NAME, it.trim()) }
        announceCalls?.let { editor.putBoolean(KEY_ANNOUNCE_CALLS, it) }
        speechRate?.let { editor.putFloat(KEY_SPEECH_RATE, it.coerceIn(0.8f, 1.4f)) }
        speechPitch?.let { editor.putFloat(KEY_SPEECH_PITCH, it.coerceIn(0.8f, 1.2f)) }
        editor.apply()
    }

    fun isAutoGreetEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_GREET, false)

    fun isReadNotificationsEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_READ_NOTIFICATIONS, true)

    fun isPrivacyModeEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PRIVACY_MODE, false)

    fun isAnnounceCallsEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ANNOUNCE_CALLS, false)

    fun getSpeechRate(context: Context): Float =
        prefs(context).getFloat(KEY_SPEECH_RATE, 1.05f).coerceIn(0.8f, 1.4f)

    fun getSpeechPitch(context: Context): Float =
        prefs(context).getFloat(KEY_SPEECH_PITCH, 1.0f).coerceIn(0.8f, 1.2f)

    fun getUserName(context: Context): String =
        prefs(context).getString(KEY_USER_NAME, "").orEmpty().trim()

    fun getSpeechLanguage(context: Context): SpeechLanguage =
        SpeechLanguage.fromCode(prefs(context).getString(KEY_LANGUAGE, SpeechLanguage.TANGLISH.bcp47))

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

    fun readBatteryPercent(context: Context): Int? {
        return try {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val prop = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            if (prop != null && prop in 0..100) {
                prop
            } else {
                val sticky = context.applicationContext.registerReceiver(
                    null,
                    IntentFilter(Intent.ACTION_BATTERY_CHANGED)
                )
                val level = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
                if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun formatCurrentTime(date: Date = Date()): String =
        SimpleDateFormat("h:mm a", Locale.US).format(date)

    fun buildMorningBriefingText(
        summary: NotificationSummary,
        language: SpeechLanguage,
        includeNotifications: Boolean,
        earphonesConnected: Boolean,
        privacyModeEnabled: Boolean,
        batteryPercent: Int? = null,
        nowTimeLabel: String = formatCurrentTime(),
        userName: String = ""
    ): String {
        val hasRealNotifications = summary.totalCount > 0
        val allowDetailed = !privacyModeEnabled || earphonesConnected
        val nameTa = resolveDisplayNameForLanguage(userName, SpeechLanguage.TAMIL_IN)
        val nameLatin = resolveDisplayNameForLanguage(userName, SpeechLanguage.TANGLISH)
        val greetTa = if (nameTa.isNotEmpty()) "காலை வணக்கம் $nameTa!" else "காலை வணக்கம்!"
        val greetTanglish = if (nameLatin.isNotEmpty()) "Kaalai vanakkam $nameLatin!" else "Kaalai vanakkam!"
        val greetEn = if (nameLatin.isNotEmpty()) "Good morning, $nameLatin!" else "Good morning!"
        val timeTa = if (nowTimeLabel.isNotBlank()) " இப்போ நேரம் $nowTimeLabel." else ""
        val timeTanglish = if (nowTimeLabel.isNotBlank()) " Ippo time $nowTimeLabel." else ""
        val timeEn = if (nowTimeLabel.isNotBlank()) " It's $nowTimeLabel." else ""
        val batteryTa = batteryPercent?.let { " பேட்டரி $it சதவீதம் இருக்கு." }.orEmpty()
        val batteryTanglish = batteryPercent?.let { " Battery $it% irukku." }.orEmpty()
        val batteryEn = batteryPercent?.let { " Battery is at $it%." }.orEmpty()

        if (!includeNotifications) {
            return when (language) {
                SpeechLanguage.TAMIL_IN ->
                    "$greetTa$timeTa$batteryTa அமைதியான காலைக்காக மெசேஜ் அலர்ட் ஆஃப் பண்ணியிருக்கு."
                SpeechLanguage.TANGLISH ->
                    "$greetTanglish$timeTanglish$batteryTanglish Peaceful morning-kaga notifications mute panniruken."
                SpeechLanguage.ENGLISH_IN ->
                    "$greetEn$timeEn$batteryEn Notifications are muted for a quiet start."
            }
        }

        if (!hasRealNotifications) {
            return when (language) {
                SpeechLanguage.TAMIL_IN ->
                    "$greetTa$timeTa$batteryTa இன்னைக்கு முக்கியமான மெசேஜ் எதுவும் இல்லை, மதுரையில 32°C வெப்பம் இருக்கும்."
                SpeechLanguage.TANGLISH ->
                    "$greetTanglish$timeTanglish$batteryTanglish Ippo pudhusa important message edhuvum illa, Madurai-la 32°C veppama irukum."
                SpeechLanguage.ENGLISH_IN ->
                    "$greetEn$timeEn$batteryEn You have no unread important messages, and Madurai is warm at 32°C."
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

        return when (language) {
            SpeechLanguage.TAMIL_IN -> {
                if (allowDetailed && summary.recent.isNotEmpty()) {
                    val latest = summary.recent.first()
                    "$greetTa$timeTa$batteryTa உங்களுக்கு $summaryLine வந்திருக்கு. லேட்டஸ்ட் மெசேஜ்: ${latest.appName} - ${latest.title}."
                } else {
                    "$greetTa$timeTa$batteryTa உங்களுக்கு $summaryLine வந்திருக்கு."
                }
            }
            SpeechLanguage.TANGLISH -> {
                if (allowDetailed && summary.recent.isNotEmpty()) {
                    val latest = summary.recent.first()
                    "$greetTanglish$timeTanglish$batteryTanglish Ungalukku $summaryLine vandhirukku. Latest ${latest.appName} message ${latest.title}-kitta irundhu."
                } else {
                    "$greetTanglish$timeTanglish$batteryTanglish Ungalukku $summaryLine vandhirukku."
                }
            }
            SpeechLanguage.ENGLISH_IN -> {
                if (allowDetailed && summary.recent.isNotEmpty()) {
                    val latest = summary.recent.first()
                    "$greetEn$timeEn$batteryEn You have $summaryLine. Latest from ${latest.title}: ${latest.text}."
                } else {
                    "$greetEn$timeEn$batteryEn You have $summaryLine."
                }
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

    fun buildMissedCallSummaryText(
        summary: NotificationSummary,
        language: SpeechLanguage,
        earphonesConnected: Boolean,
        privacyModeEnabled: Boolean
    ): String {
        val missed = summary.recent.filter { it.category == NotificationCategory.MISSED_CALL }
        val count = maxOf(summary.missedCallCount, missed.size)
        if (count == 0) {
            return when (language) {
                SpeechLanguage.TAMIL_IN -> "இப்போ missed call எதுவும் இல்ல!"
                SpeechLanguage.TANGLISH -> "Ippo missed call edhuvum illa!"
                SpeechLanguage.ENGLISH_IN -> "You have no missed calls right now."
            }
        }
        val allowDetailed = !privacyModeEnabled || earphonesConnected
        val callers = missed.map { it.title.trim() }.filter { it.isNotEmpty() }.distinct().take(3)
        return when (language) {
            SpeechLanguage.TAMIL_IN -> if (allowDetailed && callers.isNotEmpty()) {
                "உங்களுக்கு $count missed call வந்திருக்கு: ${callers.joinToString(", ")}."
            } else {
                "உங்களுக்கு $count missed call வந்திருக்கு."
            }
            SpeechLanguage.TANGLISH -> if (allowDetailed && callers.isNotEmpty()) {
                "Ungalukku $count missed call vandhirukku: ${callers.joinToString(", ")}."
            } else {
                "Ungalukku $count missed call vandhirukku."
            }
            SpeechLanguage.ENGLISH_IN -> if (allowDetailed && callers.isNotEmpty()) {
                val noun = if (count == 1) "missed call" else "missed calls"
                "You have $count $noun from ${callers.joinToString(", ")}."
            } else {
                val noun = if (count == 1) "missed call" else "missed calls"
                "You have $count $noun."
            }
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
