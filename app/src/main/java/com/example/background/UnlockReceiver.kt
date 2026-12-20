package com.example.background

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.voice.AudioRouteChecker

private const val TAG = "UnlockReceiver"

/**
 * Listens for Intent.ACTION_USER_PRESENT (fired when the user unlocks the phone).
 * Tracks the last greeted date in SharedPreferences via NotificationStore so the
 * Good Morning briefing plays at most ONCE per day after 5:00 AM.
 */
class UnlockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_USER_PRESENT) return

        if (!NotificationStore.shouldTriggerUnlockBriefingNow(context)) {
            Log.d(TAG, "Unlock ignored: either disabled, before 5:00 AM, or already greeted today.")
            return
        }

        // Persist today's date immediately so rapid lock/unlock cycles don't double-greet.
        NotificationStore.markGreetedToday(context)

        val summary = NotificationStore.hydrate(context)
        val earphonesConnected = AudioRouteChecker.areEarphonesConnected(context)
        val privacyMode = NotificationStore.isPrivacyModeEnabled(context)
        val includeNotifications = NotificationStore.isReadNotificationsEnabled(context)
        val language = NotificationStore.getSpeechLanguage(context)

        val batteryPercent = NotificationStore.readBatteryPercent(context)
        val nowTimeLabel = NotificationStore.formatCurrentTime()
        val userName = NotificationStore.getUserName(context)
        val briefing = NotificationStore.buildMorningBriefingText(
            summary = summary,
            language = language,
            includeNotifications = includeNotifications,
            earphonesConnected = earphonesConnected,
            privacyModeEnabled = privacyMode,
            batteryPercent = batteryPercent,
            nowTimeLabel = nowTimeLabel,
            userName = userName
        )

        Log.d(TAG, "Speaking unlock briefing (earphones=$earphonesConnected, privacy=$privacyMode)")
        BackgroundSpeaker.speak(context, briefing, language)
    }
}
