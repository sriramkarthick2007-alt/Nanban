package com.example.background

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.telephony.TelephonyManager
import com.example.data.SpeechLanguage
import com.example.voice.ContactLookup

/**
 * Lightweight receiver that announces incoming caller names in warm Tamil/Tanglish/English
 * when "Announce Incoming Calls" is enabled and the device ringer is in NORMAL mode.
 */
class IncomingCallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        if (!NotificationStore.isAnnounceCallsEnabled(context)) return

        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
        if (state != TelephonyManager.EXTRA_STATE_RINGING) return

        // Respect silent and vibrate modes so we never announce loudly when muted.
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL) return

        val now = System.currentTimeMillis()
        if (now - lastAnnouncedAtMs < DEDUPE_WINDOW_MS) return
        lastAnnouncedAtMs = now

        @Suppress("DEPRECATION")
        val incomingNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
        val contactName = ContactLookup.findContactNameByNumber(context, incomingNumber)
        val language = NotificationStore.getSpeechLanguage(context)

        val announcement = when (language) {
            SpeechLanguage.TAMIL_IN -> if (!contactName.isNullOrBlank()) {
                "$contactName கால் பண்றாங்க!"
            } else {
                "ஒரு புதிய கால் வருது!"
            }
            SpeechLanguage.TANGLISH -> if (!contactName.isNullOrBlank()) {
                "$contactName call pandraanga!"
            } else {
                "Oru pudhu call varudhu!"
            }
            SpeechLanguage.ENGLISH_IN -> if (!contactName.isNullOrBlank()) {
                "Incoming call from $contactName"
            } else {
                "Incoming call"
            }
        }

        val pendingResult = goAsync()
        BackgroundSpeaker.speak(context, announcement, language) {
            pendingResult.finish()
        }
    }

    companion object {
        private const val DEDUPE_WINDOW_MS = 4_000L
        @Volatile
        private var lastAnnouncedAtMs: Long = 0L
    }
}
