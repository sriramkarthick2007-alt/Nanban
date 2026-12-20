package com.example.background

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "ReminderManager"
private const val REMINDERS_PREFS_NAME = "pangu_reminders_prefs"
private const val KEY_REMINDERS_JSON = "active_reminders_json"
private const val CHANNEL_ID_REMINDERS = "pangu_reminders"
const val EXTRA_REMINDER_ID = "extra_reminder_id"
const val EXTRA_REMINDER_MESSAGE = "extra_reminder_message"

data class LocalReminder(
    val id: Int,
    val message: String,
    val triggerAtMillis: Long
) {
    fun formattedTime(): String =
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(triggerAtMillis))
}

/**
 * Battery-friendly local reminders persisted as JSON in dedicated SharedPreferences
 * and scheduled via AlarmManager.setAndAllowWhileIdle (no SCHEDULE_EXACT_ALARM needed).
 */
class ReminderManager(private val context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(REMINDERS_PREFS_NAME, Context.MODE_PRIVATE)
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = appContext.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID_REMINDERS) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID_REMINDERS,
                    appContext.getString(R.string.reminders_channel_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = appContext.getString(R.string.reminders_channel_desc)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun getActiveReminders(): List<LocalReminder> {
        val now = System.currentTimeMillis()
        val all = loadAll().filter { it.triggerAtMillis > now - 30_000L }
        saveAll(all)
        return all.sortedBy { it.triggerAtMillis }
    }

    fun scheduleReminder(rawMessage: String, delayMinutes: Int): LocalReminder {
        ensureChannel()
        val safeMinutes = delayMinutes.coerceIn(1, 24 * 60)
        val cleanMessage = rawMessage.trim().ifEmpty { "Reminder" }
        val triggerAt = System.currentTimeMillis() + safeMinutes * 60_000L
        val id = ((System.currentTimeMillis() / 1000L) and 0x7FFFFFFFL).toInt()
        val reminder = LocalReminder(id = id, message = cleanMessage, triggerAtMillis = triggerAt)

        val updated = (loadAll() + reminder).takeLast(25)
        saveAll(updated)

        val pendingIntent = buildPendingIntent(reminder)
        try {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAt,
                pendingIntent
            )
        } catch (e: Exception) {
            Log.w(TAG, "Unable to schedule reminder alarm", e)
        }
        return reminder
    }

    fun cancelReminder(id: Int) {
        val remaining = loadAll().filterNot { it.id == id }
        saveAll(remaining)
        try {
            val intent = Intent(appContext, ReminderReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                appContext,
                id,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.cancel(pi)
        } catch (_: Exception) {
        }
    }

    fun removeById(id: Int) {
        saveAll(loadAll().filterNot { it.id == id })
    }

    fun restoreReminders(reminders: List<LocalReminder>): List<LocalReminder> {
        ensureChannel()
        val now = System.currentTimeMillis()
        // Cancel any previously scheduled alarms before replacing.
        loadAll().forEach { cancelReminder(it.id) }
        val future = reminders
            .filter { it.id != 0 && it.message.isNotBlank() && it.triggerAtMillis > now + 5_000L }
            .distinctBy { it.id }
            .sortedBy { it.triggerAtMillis }
            .take(25)
        saveAll(future)
        future.forEach { reminder ->
            try {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    reminder.triggerAtMillis,
                    buildPendingIntent(reminder)
                )
            } catch (e: Exception) {
                Log.w(TAG, "Unable to reschedule restored reminder", e)
            }
        }
        return future
    }

    private fun buildPendingIntent(reminder: LocalReminder): PendingIntent {
        val intent = Intent(appContext, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_REMINDER_ID, reminder.id)
            putExtra(EXTRA_REMINDER_MESSAGE, reminder.message)
        }
        return PendingIntent.getBroadcast(
            appContext,
            reminder.id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun loadAll(): List<LocalReminder> {
        val raw = prefs.getString(KEY_REMINDERS_JSON, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optInt("id", 0)
                    val msg = obj.optString("message", "").trim()
                    val trigger = obj.optLong("triggerAt", 0L)
                    if (id != 0 && msg.isNotEmpty() && trigger > 0L) {
                        add(LocalReminder(id, msg, trigger))
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveAll(reminders: List<LocalReminder>) {
        val array = JSONArray()
        reminders.forEach { r ->
            array.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("message", r.message)
                    put("triggerAt", r.triggerAtMillis)
                }
            )
        }
        prefs.edit().putString(KEY_REMINDERS_JSON, array.toString()).apply()
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(EXTRA_REMINDER_ID, 0)
        val message = intent.getStringExtra(EXTRA_REMINDER_MESSAGE).orEmpty().ifBlank { "Reminder" }

        val manager = ReminderManager(context)
        manager.ensureChannel()
        if (id != 0) manager.removeById(id)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                Log.w(TAG, "POST_NOTIFICATIONS not granted; skipping reminder notification")
                return
            }
        }

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val tapPending = PendingIntent.getActivity(
            context,
            id,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID_REMINDERS)
            .setSmallIcon(R.drawable.ic_nanban_tile)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(tapPending)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(if (id != 0) id else 1001, notification)
        } catch (e: SecurityException) {
            Log.w(TAG, "Unable to post reminder notification", e)
        }
    }
}
