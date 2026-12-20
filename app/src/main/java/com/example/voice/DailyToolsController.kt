package com.example.voice

import com.example.data.SpeechLanguage
import com.example.data.resolveDisplayNameForLanguage

sealed class DailyToolCommand {
    data class SetTimer(val seconds: Int, val label: String) : DailyToolCommand()
    data class SetAlarm(val hour: Int, val minute: Int, val label: String) : DailyToolCommand()
    data class AddReminder(val message: String, val delayMinutes: Int) : DailyToolCommand()
    data object ListReminders : DailyToolCommand()
    data class SetVolumePercent(val percent: Int) : DailyToolCommand()
    data object GoodMorning : DailyToolCommand()
    data object GoodNight : DailyToolCommand()
}

/**
 * Parses safe, battery-friendly daily assistant voice commands in Tamil, Tanglish, and English:
 * - Timers & Alarms via AlarmClock intents
 * - Local Reminders via AlarmManager + NotificationManager
 * - Exact media volume percentages (e.g., "volume 80%")
 * - "Good Morning Pangu" / "Good Night Pangu" routines
 */
object DailyToolsParser {

    private val DURATION_REGEX = Regex(
        """(\d{1,3})\s*(sec|secs|second|seconds|min|mins|minute|minutes|nimisham|nimishathula|hr|hrs|hour|hours|mani|manineram|மணி|நிமிடம்|நிமிஷம்|நிமிஷத்துல|வினாடி)""",
        RegexOption.IGNORE_CASE
    )
    private val ALARM_TIME_REGEX = Regex(
        """(\d{1,2})(?::(\d{2}))?\s*(am|pm|a\.m\.|p\.m\.|manikku|mani|மணிக்கு|மணி)?""",
        RegexOption.IGNORE_CASE
    )
    private val VOLUME_PCT_REGEX = Regex(
        """(?:volume|வால்யூம்|sound|சவுண்ட்)\s+(?:to\s+|at\s+)?(\d{1,3})\s*(?:%|percent|சதவீதம்)?""",
        RegexOption.IGNORE_CASE
    )

    fun parse(primaryText: String, alternatives: List<String> = emptyList()): DailyToolCommand? {
        val candidates = (listOf(primaryText) + alternatives)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        for (raw in candidates) {
            val cmd = parseSingle(raw)
            if (cmd != null) return cmd
        }
        return null
    }

    private fun parseSingle(raw: String): DailyToolCommand? {
        val text = raw.lowercase()

        // 1. Safe "Good Morning" / "Good Night" routines.
        if (text.contains("good morning") || text.contains("kaalai vanakkam") ||
            text.contains("காலை வணக்கம்") || text.contains("morning routine")
        ) {
            return DailyToolCommand.GoodMorning
        }
        if (text.contains("good night") || text.contains("goodnight") ||
            text.contains("iravu vanakkam") || text.contains("night routine") ||
            text.contains("குட் நைட்") || text.contains("இரவு வணக்கம்") ||
            text.contains("thoonga poren") || text.contains("தூங்க போறேன்")
        ) {
            return DailyToolCommand.GoodNight
        }

        // 2. Exact media volume percentage (e.g., "volume 80%", "volume 40 percent").
        VOLUME_PCT_REGEX.find(raw)?.let { m ->
            val pct = m.groupValues[1].toIntOrNull()
            if (pct != null && pct in 0..100) {
                return DailyToolCommand.SetVolumePercent(pct)
            }
        }

        // 3. List active reminders.
        if (text.contains("list reminder") || text.contains("my reminder") ||
            text.contains("show reminder") || text.contains("reminder enna") ||
            text.contains("reminders enna") || text.contains("என்ன reminder")
        ) {
            return DailyToolCommand.ListReminders
        }

        // 4. Add local reminder (e.g., "remind me to drink water in 30 mins", "30 nimishathula thanni kudikkanu nyabaga paduthu").
        val isReminder = text.contains("remind") || text.contains("nyabaga") ||
            text.contains("nyabagam") || text.contains("ஞாபக") || text.contains("ஞாபகம்")
        if (isReminder) {
            val mins = extractDurationSeconds(raw)?.let { (it + 59) / 60 } ?: 15
            val message = extractReminderMessage(raw)
            return DailyToolCommand.AddReminder(message = message, delayMinutes = mins.coerceIn(1, 24 * 60))
        }

        // 5. Timers via AlarmClock.ACTION_SET_TIMER.
        if (text.contains("timer") || text.contains("டைமர்")) {
            val secs = extractDurationSeconds(raw)
            if (secs != null && secs > 0) {
                return DailyToolCommand.SetTimer(seconds = secs, label = "Pangu Timer")
            }
        }

        // 6. Alarms via AlarmClock.ACTION_SET_ALARM.
        if (text.contains("alarm") || text.contains("அலாரம்")) {
            val match = ALARM_TIME_REGEX.find(raw)
            if (match != null) {
                var hour = match.groupValues[1].toIntOrNull() ?: return null
                val minute = match.groupValues[2].toIntOrNull() ?: 0
                val meridiem = match.groupValues[3].lowercase()
                val isPm = meridiem.startsWith("p") || text.contains("evening") ||
                    text.contains("night") || text.contains("saayangalam") ||
                    text.contains("இரவு") || text.contains("மாலை")
                val isAm = meridiem.startsWith("a") || text.contains("morning") ||
                    text.contains("kaalaila") || text.contains("kaalai") ||
                    text.contains("காலை") || text.contains("காலையில")

                if (isPm && hour in 1..11) hour += 12
                if (isAm && hour == 12) hour = 0
                if (hour in 0..23 && minute in 0..59) {
                    val label = if (text.contains("wake") || text.contains("kaalai") || text.contains("காலை")) {
                        "Wake up"
                    } else {
                        "Pangu Alarm"
                    }
                    return DailyToolCommand.SetAlarm(hour = hour, minute = minute, label = label)
                }
            }
        }

        return null
    }

    private fun extractDurationSeconds(raw: String): Int? {
        val m = DURATION_REGEX.find(raw) ?: return null
        val value = m.groupValues[1].toIntOrNull() ?: return null
        val unit = m.groupValues[2].lowercase()
        return when {
            unit.startsWith("sec") || unit.contains("வினாடி") -> value
            unit.startsWith("hr") || unit.startsWith("hour") || unit.contains("mani") ||
                unit.contains("மணி") -> value * 3600
            else -> value * 60
        }
    }

    private fun extractReminderMessage(raw: String): String {
        val cleaned = raw
            .replace(Regex("""(?i)remind\s+me\s+(?:to\s+|about\s+)?"""), "")
            .replace(Regex("""(?i)\bin\s+\d+\s*(?:sec|secs|second|seconds|min|mins|minute|minutes|hr|hrs|hour|hours)\b"""), "")
            .replace(Regex("""(?i)\b\d+\s*(?:nimishathula|nimisham|mani|manineram|min|mins|minute|minutes|hr|hrs|hour|hours)\b"""), "")
            .replace(Regex("""(?i)\b(?:nyabaga\s*paduthu|nyabagam\s*paduthu|nyabaga\s*vei|set\s+reminder)\b"""), "")
            .replace(Regex("""(?:ஞாபகப்படுத்து|ஞாபகம்\s*படுத்து|நிமிஷத்துல|நிமிடத்தில்)"""), "")
            .trim(' ', ',', '.', '-')
        return cleaned.ifBlank { "Reminder" }.replaceFirstChar { it.uppercaseChar() }
    }

    fun formatGoodMorningReply(
        rawName: String,
        language: SpeechLanguage,
        timeLabel: String,
        batteryPercent: Int?,
        wizTurnedOn: Boolean
    ): String {
        val name = resolveDisplayNameForLanguage(rawName, language)
        val batteryStr = batteryPercent?.let { "$it%" }
        return when (language) {
            SpeechLanguage.TAMIL_IN -> buildString {
                if (name.isNotEmpty()) append("காலை வணக்கம் $name! ") else append("காலை வணக்கம் பங்கு! ")
                if (timeLabel.isNotBlank()) append("இப்போ நேரம் $timeLabel. ")
                if (batteryStr != null) append("பேட்டரி $batteryStr இருக்கு. ")
                if (wizTurnedOn) append("ரூம் லைட்டும் ஆன் பண்ணிட்டேன்!")
                else append("இன்னைக்கு சூப்பர் நாளா இருக்கட்டும்!")
            }.trim()
            SpeechLanguage.TANGLISH -> buildString {
                if (name.isNotEmpty()) append("Kaalai vanakkam $name! ") else append("Kaalai vanakkam pangu! ")
                if (timeLabel.isNotBlank()) append("Time ippo $timeLabel. ")
                if (batteryStr != null) append("Battery $batteryStr irukku. ")
                if (wizTurnedOn) append("Room light-um on pannitten!")
                else append("Have a great day!")
            }.trim()
            SpeechLanguage.ENGLISH_IN -> buildString {
                if (name.isNotEmpty()) append("Good morning, $name! ") else append("Good morning! ")
                if (timeLabel.isNotBlank()) append("It's $timeLabel. ")
                if (batteryStr != null) append("Battery is at $batteryStr. ")
                if (wizTurnedOn) append("I also turned your room light on.")
                else append("Hope you have a great day!")
            }.trim()
        }
    }

    fun formatGoodNightReply(
        rawName: String,
        language: SpeechLanguage,
        wizTurnedOff: Boolean
    ): String {
        val name = resolveDisplayNameForLanguage(rawName, language)
        return when (language) {
            SpeechLanguage.TAMIL_IN -> buildString {
                if (name.isNotEmpty()) append("குட் நைட் $name! ") else append("குட் நைட் பங்கு! ")
                if (wizTurnedOff) append("லைட் ஆஃப் பண்ணி வால்யூம் குறைச்சிட்டேன். ")
                else append("வால்யூம் கொஞ்சம் குறைச்சிட்டேன். ")
                append("நல்லா தூங்குங்க!")
            }.trim()
            SpeechLanguage.TANGLISH -> buildString {
                if (name.isNotEmpty()) append("Good night $name! ") else append("Good night pangu! ")
                if (wizTurnedOff) append("Light off panni volume korachitten. ")
                else append("Volume konjam korachitten. ")
                append("Nalla thoongunga!")
            }.trim()
            SpeechLanguage.ENGLISH_IN -> buildString {
                if (name.isNotEmpty()) append("Good night, $name! ") else append("Good night! ")
                if (wizTurnedOff) append("I turned your light off and lowered the volume. ")
                else append("I lowered the media volume a bit. ")
                append("Sleep well!")
            }.trim()
        }
    }

    fun formatTimerReply(seconds: Int, language: SpeechLanguage): String {
        val display = when {
            seconds >= 3600 && seconds % 3600 == 0 -> "${seconds / 3600} hr"
            seconds >= 60 && seconds % 60 == 0 -> "${seconds / 60} min"
            else -> "$seconds sec"
        }
        return when (language) {
            SpeechLanguage.TAMIL_IN -> "சரி பங்கு, $display timer செட் பண்ணிட்டேன்!"
            SpeechLanguage.TANGLISH -> "Done pangu, $display timer set pannitten!"
            SpeechLanguage.ENGLISH_IN -> "Done, set a $display timer!"
        }
    }

    fun formatAlarmReply(hour: Int, minute: Int, language: SpeechLanguage): String {
        val formatted = String.format("%d:%02d %s", if (hour % 12 == 0) 12 else hour % 12, minute, if (hour < 12) "AM" else "PM")
        return when (language) {
            SpeechLanguage.TAMIL_IN -> "சரி பங்கு, $formatted alarm வச்சிட்டேன்!"
            SpeechLanguage.TANGLISH -> "Done pangu, $formatted alarm vachitten!"
            SpeechLanguage.ENGLISH_IN -> "Done, set an alarm for $formatted!"
        }
    }

    fun formatReminderAddedReply(message: String, delayMinutes: Int, language: SpeechLanguage): String = when (language) {
        SpeechLanguage.TAMIL_IN -> "சரி பங்கு, $delayMinutes நிமிஷத்துல '$message' ஞாபகப்படுத்துறேன்!"
        SpeechLanguage.TANGLISH -> "Done pangu, $delayMinutes mins-la '$message' nyabaga paduthuren!"
        SpeechLanguage.ENGLISH_IN -> "Got it! I'll remind you to $message in $delayMinutes minutes."
    }

    fun formatRemindersListReply(count: Int, preview: String, language: SpeechLanguage): String = when {
        count == 0 -> when (language) {
            SpeechLanguage.TAMIL_IN -> "இப்போ எந்த reminder-உம் இல்ல பங்கு."
            SpeechLanguage.TANGLISH -> "Ippo endha reminder-um illa pangu."
            SpeechLanguage.ENGLISH_IN -> "You have no active reminders right now."
        }
        else -> when (language) {
            SpeechLanguage.TAMIL_IN -> "$count reminder இருக்கு பங்கு: $preview"
            SpeechLanguage.TANGLISH -> "$count reminder irukku pangu: $preview"
            SpeechLanguage.ENGLISH_IN -> "You have $count active reminders: $preview"
        }
    }
}
