package com.example.data

import java.util.Calendar

/**
 * Single source of truth for dynamic time-of-day greetings based on the device's local hour.
 *
 * - 5..11   (5:00 AM – 11:59 AM): Good Morning / Kaalai vanakkam
 * - 12..16  (12:00 PM – 4:59 PM): Good Afternoon / Mathiya vanakkam
 * - 17..20  (5:00 PM – 8:59 PM):  Good Evening / Maalai vanakkam
 * - 21..23, 0..4 (9:00 PM – 4:59 AM): Good Night / Iravu vanakkam
 */
object TimeGreeting {

    fun currentHour(): Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

    fun headline(
        hourOfDay: Int = currentHour(),
        language: SpeechLanguage = SpeechLanguage.ENGLISH_IN,
        rawUserName: String = ""
    ): String {
        val displayName = resolveDisplayNameForLanguage(rawUserName, language)
        val hasName = displayName.isNotEmpty()
        return when (hourOfDay) {
            in 5..11 -> when (language) {
                SpeechLanguage.TAMIL_IN -> if (hasName) "காலை வணக்கம், $displayName!" else "காலை வணக்கம், பங்கு!"
                SpeechLanguage.TANGLISH -> if (hasName) "Kaalai vanakkam, $displayName!" else "Kaalai vanakkam, pangu!"
                SpeechLanguage.ENGLISH_IN -> if (hasName) "Good Morning, $displayName!" else "Good Morning, Pangu!"
            }
            in 12..16 -> when (language) {
                SpeechLanguage.TAMIL_IN -> if (hasName) "மதிய வணக்கம், $displayName!" else "மதிய வணக்கம், பங்கு!"
                SpeechLanguage.TANGLISH -> if (hasName) "Mathiya vanakkam, $displayName!" else "Mathiya vanakkam, pangu!"
                SpeechLanguage.ENGLISH_IN -> if (hasName) "Good Afternoon, $displayName!" else "Good Afternoon, Pangu!"
            }
            in 17..20 -> when (language) {
                SpeechLanguage.TAMIL_IN -> if (hasName) "மாலை வணக்கம், $displayName!" else "மாலை வணக்கம், பங்கு!"
                SpeechLanguage.TANGLISH -> if (hasName) "Maalai vanakkam, $displayName!" else "Maalai vanakkam, pangu!"
                SpeechLanguage.ENGLISH_IN -> if (hasName) "Good Evening, $displayName!" else "Good Evening, Pangu!"
            }
            else -> when (language) {
                SpeechLanguage.TAMIL_IN -> if (hasName) "இரவு வணக்கம், $displayName!" else "இரவு வணக்கம், பங்கு!"
                SpeechLanguage.TANGLISH -> if (hasName) "Iravu vanakkam, $displayName!" else "Iravu vanakkam, pangu!"
                SpeechLanguage.ENGLISH_IN -> if (hasName) "Good Night, $displayName!" else "Good Night, Pangu!"
            }
        }
    }

    /**
     * Header greeting shown below the orb (clean English/Tanglish/Tamil matching user's mode).
     */
    fun headerTitle(
        hourOfDay: Int = currentHour(),
        language: SpeechLanguage = SpeechLanguage.ENGLISH_IN,
        rawUserName: String = ""
    ): String = headline(hourOfDay, language, rawUserName)
}
