package com.example.background

import android.app.Notification
import android.content.Intent
import android.content.IntentFilter
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.voice.AudioRouteChecker
import java.util.UUID

private const val TAG = "NotificationService"

/**
 * Captures important incoming notifications (WhatsApp, Phone/Missed Calls, Messages/SMS),
 * filters out spam/promotional alerts, persists unread counts for the Morning Briefing,
 * and reads alerts aloud while respecting Privacy Mode (full text on earphones, count-only on speaker).
 */
class NotificationService : NotificationListenerService() {
    private var unlockReceiver: UnlockReceiver? = null

    private val whatsappPackages = setOf(
        "com.whatsapp",
        "com.whatsapp.w4b"
    )
    private val phonePackages = setOf(
        "com.android.dialer",
        "com.google.android.dialer",
        "com.android.server.telecom",
        "com.samsung.android.incallui",
        "com.oneplus.dialer"
    )
    private val smsPackages = setOf(
        "com.google.android.apps.messaging",
        "com.android.mms",
        "com.samsung.android.messaging"
    )
    private val promoKeywords = listOf(
        "% off", "cashback", "discount", "limited time", "offer ends",
        "coupon", "promo", "flat rs", "flat ₹", "mega sale", "claim now"
    )

    override fun onListenerConnected() {
        super.onListenerConnected()
        NotificationStore.hydrate(this)
        registerUnlockReceiver()
        Log.d(TAG, "NotificationService connected.")
    }

    override fun onListenerDisconnected() {
        unregisterUnlockReceiver()
        super.onListenerDisconnected()
        Log.d(TAG, "NotificationService disconnected.")
    }

    override fun onDestroy() {
        unregisterUnlockReceiver()
        BackgroundSpeaker.shutdown()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val pkg = sbn.packageName.orEmpty()
        val notification = sbn.notification ?: return

        // Skip ongoing or grouped container notifications.
        val isOngoing = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
        val isGroupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        if (isOngoing || isGroupSummary) return

        val category = classifyPackage(pkg, notification) ?: return
        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()

        if (title.isEmpty() && text.isEmpty()) return
        if (isPromotionalSpam(title, text)) {
            Log.d(TAG, "Filtered promotional notification from $pkg")
            return
        }

        val appName = when (category) {
            NotificationCategory.WHATSAPP -> "WhatsApp"
            NotificationCategory.MISSED_CALL -> "Phone"
            NotificationCategory.SMS -> "Messages"
        }

        val captured = CapturedNotification(
            id = "${sbn.key}_${sbn.postTime}_${UUID.randomUUID().toString().take(6)}",
            category = category,
            appName = appName,
            title = title.ifEmpty { appName },
            text = text,
            timestampMs = sbn.postTime
        )

        val updatedSummary = NotificationStore.recordNotification(this, captured)
        Log.d(TAG, "Captured $category notification; total unread = ${updatedSummary.totalCount}")

        if (!NotificationStore.isReadNotificationsEnabled(this)) return

        val earphonesConnected = AudioRouteChecker.areEarphonesConnected(this)
        val privacyMode = NotificationStore.isPrivacyModeEnabled(this)
        val speech = NotificationStore.buildIncomingNotificationSpeech(
            item = captured,
            summary = updatedSummary,
            earphonesConnected = earphonesConnected,
            privacyModeEnabled = privacyMode
        )

        BackgroundSpeaker.speak(
            context = this,
            text = speech,
            language = NotificationStore.getSpeechLanguage(this)
        )
    }

    private fun classifyPackage(pkg: String, notification: Notification): NotificationCategory? {
        return when {
            pkg in whatsappPackages -> NotificationCategory.WHATSAPP
            pkg in phonePackages -> {
                if (notification.category == Notification.CATEGORY_MISSED_CALL ||
                    notification.category == Notification.CATEGORY_CALL ||
                    "missed" in notification.extras?.getCharSequence(Notification.EXTRA_TITLE)
                        ?.toString().orEmpty().lowercase()
                ) {
                    NotificationCategory.MISSED_CALL
                } else {
                    null
                }
            }
            pkg in smsPackages -> NotificationCategory.SMS
            else -> null
        }
    }

    private fun isPromotionalSpam(title: String, text: String): Boolean {
        val combined = "$title $text".lowercase()
        return promoKeywords.any { keyword -> keyword in combined }
    }

    private fun registerUnlockReceiver() {
        if (unlockReceiver != null) return
        val receiver = UnlockReceiver()
        unlockReceiver = receiver
        val filter = IntentFilter(Intent.ACTION_USER_PRESENT)
        ContextCompat.registerReceiver(
            this,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    private fun unregisterUnlockReceiver() {
        unlockReceiver?.let {
            try {
                unregisterReceiver(it)
            } catch (_: Exception) {
            }
        }
        unlockReceiver = null
    }
}
