package com.example.voice

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.SystemClock
import android.provider.MediaStore
import android.view.KeyEvent
import com.example.data.SpeechLanguage

sealed class MusicFunCommand {
    data object PlayPause : MusicFunCommand()
    data object NextTrack : MusicFunCommand()
    data object PreviousTrack : MusicFunCommand()
    data object VolumeUp : MusicFunCommand()
    data object VolumeDown : MusicFunCommand()
    data class SearchAndPlay(val query: String) : MusicFunCommand()
    data class StartRain(val timerMinutes: Int?) : MusicFunCommand()
    data object StopAmbientSound : MusicFunCommand()
    data object TellJoke : MusicFunCommand()
    data object TellRiddle : MusicFunCommand()
}

/**
 * Parses Tamil, Tanglish, and English voice commands for Music Playback,
 * Offline Sleep/Rain Sounds, and Tamil Jokes/Vidukathai (Riddles).
 */
object MusicFunParser {

    private val TIMER_REGEX = Regex("""(\d{1,2})\s*(min|mins|minute|minutes|நிமிடம்|நிமிஷம்)""")

    fun parse(primaryText: String, alternatives: List<String> = emptyList()): MusicFunCommand? {
        val candidates = (listOf(primaryText) + alternatives)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        for (raw in candidates) {
            val cmd = parseSingle(raw)
            if (cmd != null) return cmd
        }
        return null
    }

    private fun parseSingle(raw: String): MusicFunCommand? {
        val text = raw.lowercase()

        // 1. Stop ambient / sleep sound.
        if (text.contains("stop sound") || text.contains("stop rain") ||
            text.contains("satham nirutha") || text.contains("satham stop") ||
            text.contains("mazhai nirutha") || text.contains("rain off") ||
            text.contains("sleep sound off") || text.contains("சத்தம் நிறுத்து") ||
            text.contains("மழை சத்தம் நிறுத்து") || text.contains("சத்தம் ஆஃப்")
        ) {
            return MusicFunCommand.StopAmbientSound
        }

        // 2. Start ambient rain / sleep sound.
        if (text.contains("rain sound") || text.contains("mazhai satham") ||
            text.contains("mazhai sound") || text.contains("sleep sound") ||
            text.contains("sleep mode") || text.contains("pink noise") ||
            text.contains("white noise") || text.contains("மழை சத்தம்") ||
            text.contains("தூக்க சத்தம்")
        ) {
            val mins = TIMER_REGEX.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val cleanTimer = when {
                mins == null -> null
                mins <= 15 -> 15
                else -> 30
            }
            return MusicFunCommand.StartRain(cleanTimer)
        }

        // 3. Fun Mode: Riddles (Vidukathai) & Jokes — routed to Gemini with tailored prompt hint.
        if (text.contains("vidukathai") || text.contains("vidukadhai") ||
            text.contains("riddle") || text.contains("விடுகதை") || text.contains("புதிர்")
        ) {
            return MusicFunCommand.TellRiddle
        }
        if (text.contains("joke") || text.contains("sirippu") || text.contains("comedy") ||
            text.contains("ஜோக்") || text.contains("சிரிப்பு") || text.contains("காமெடி")
        ) {
            return MusicFunCommand.TellJoke
        }

        // 4. Media volume (STREAM_MUSIC).
        if (text.contains("volume") || text.contains("வால்யூம்") || text.contains("சவுண்ட்") ||
            text.contains("sound")
        ) {
            if (text.contains("up") || text.contains("kootu") || text.contains("yethu") ||
                text.contains("increase") || text.contains("louder") || text.contains("high") ||
                text.contains("கூட்டு") || text.contains("ஜாஸ்தி") || text.contains("அதிகம்")
            ) {
                return MusicFunCommand.VolumeUp
            }
            if (text.contains("down") || text.contains("kammi") || text.contains("korai") ||
                text.contains("decrease") || text.contains("lower") || text.contains("low") ||
                text.contains("கம்மி") || text.contains("குறை")
            ) {
                return MusicFunCommand.VolumeDown
            }
        }

        // 5. Next / Previous track.
        if (text.contains("next song") || text.contains("next track") ||
            text.contains("adutha paattu") || text.contains("adutha pattu") ||
            text.contains("adutha song") || text.contains("skip song") ||
            text.contains("அடுத்த பாட்டு") || text.contains("நெக்ஸ்ட் சாங்")
        ) {
            return MusicFunCommand.NextTrack
        }
        if (text.contains("previous song") || text.contains("prev song") ||
            text.contains("previous track") || text.contains("munthaiya paattu") ||
            text.contains("munthaiya pattu") || text.contains("mundhaiya paattu") ||
            text.contains("last song") || text.contains("முந்தைய பாட்டு")
        ) {
            return MusicFunCommand.PreviousTrack
        }

        // 6. Play / Pause toggle.
        val isExactPlayPause = text == "play" || text == "pause" || text == "stop music" ||
            text == "resume" || text == "resume music" || text == "pause music" ||
            text == "play music" || text == "pause song"
        if (isExactPlayPause ||
            text.contains("paattu pause") || text.contains("pattu pause") ||
            text.contains("paattu stop") || text.contains("pattu stop") ||
            text.contains("song pause") || text.contains("music pause") ||
            text.contains("stop music") || text.contains("stop song") ||
            text.contains("pause pannu") || text.contains("music stop") ||
            text.contains("பாட்டு நிறுத்து") || text.contains("பாஸ் பண்ணு")
        ) {
            return MusicFunCommand.PlayPause
        }

        // 7. Search & Play song requests (e.g., "Yuvan paattu podu", "play En Kadhal Solla").
        val songQuery = extractSongQuery(raw)
        if (!songQuery.isNullOrBlank()) {
            return MusicFunCommand.SearchAndPlay(songQuery)
        }

        return null
    }

    private fun extractSongQuery(raw: String): String? {
        val lower = raw.trim().lowercase()

        // Skip generic "open youtube" or WiZ/torch commands.
        if (lower.startsWith("open ") || lower.contains("light ") || lower.contains("torch") ||
            lower.contains("call ") || lower.contains("whatsapp") || lower.contains("alarm")
        ) {
            return null
        }

        // Tanglish pattern: "<artist/song> paattu podu" / "pattu podu" / "song podu" / "songs podu"
        val tamilSongRegex = Regex(
            """(.+?)\s+(?:paattu|pattu|paatu|song|songs|பாட்டு|பாடல்)\s*(?:podu|play|vechu|போடு|வை)?$""",
            RegexOption.IGNORE_CASE
        )
        tamilSongRegex.find(raw.trim())?.groupValues?.getOrNull(1)?.trim()?.let { q ->
            val cleaned = q.replace(Regex("""^(play|podu)\s+""", RegexOption.IGNORE_CASE), "").trim()
            if (cleaned.length >= 2 && !cleaned.equals("next", true) &&
                !cleaned.equals("previous", true) && !cleaned.equals("adutha", true) &&
                !cleaned.equals("munthaiya", true)
            ) {
                return cleaned
            }
        }

        // English pattern: "play <song name>" (excluding plain "play music" / "play song")
        val playRegex = Regex("""^(?:play|stream)\s+(.+)$""", RegexOption.IGNORE_CASE)
        playRegex.find(raw.trim())?.groupValues?.getOrNull(1)?.trim()?.let { q ->
            val ql = q.lowercase()
            if (ql != "music" && ql != "song" && ql != "songs" && ql != "something" && q.length >= 2) {
                return q
            }
        }

        return null
    }
}

/**
 * Executes Android media key controls, STREAM_MUSIC volume steps, and song search/play intents.
 */
class MediaControlExecutor(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun dispatchMediaKey(keyCode: Int): Boolean {
        return try {
            val eventTime = SystemClock.uptimeMillis()
            val downEvent = KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0)
            val upEvent = KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0)
            audioManager.dispatchMediaKeyEvent(downEvent)
            audioManager.dispatchMediaKeyEvent(upEvent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun adjustMediaVolume(up: Boolean): Int {
        val direction = if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
        repeat(2) {
            audioManager.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                direction,
                AudioManager.FLAG_SHOW_UI
            )
        }
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return ((current * 100f) / max).toInt()
    }

    fun playSongByQuery(query: String): String {
        val cleanQuery = query.trim()
        // 1. Try MediaStore play-from-search targeting Spotify or YouTube Music first.
        val preferredPackages = listOf(
            "com.spotify.music",
            "com.google.android.apps.youtube.music",
            "com.google.android.youtube"
        )
        for (pkg in preferredPackages) {
            try {
                val intent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                    putExtra(SearchManager.QUERY, cleanQuery)
                    putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                    setPackage(pkg)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                    return "Playing '$cleanQuery' via $pkg"
                }
            } catch (_: Exception) {
            }
        }

        // 2. Generic MediaStore play-from-search if installed media app handles it.
        try {
            val generic = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                putExtra(SearchManager.QUERY, cleanQuery)
                putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (generic.resolveActivity(context.packageManager) != null) {
                context.startActivity(generic)
                return "Playing '$cleanQuery'"
            }
        } catch (_: Exception) {
        }

        // 3. Fallback to YouTube search URL.
        val encoded = Uri.encode(cleanQuery)
        val fallback = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.youtube.com/results?search_query=$encoded")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(fallback)
            "Opened YouTube search for '$cleanQuery'"
        } catch (_: Exception) {
            "Could not launch media app for '$cleanQuery'"
        }
    }

    fun formatReply(command: MusicFunCommand, language: SpeechLanguage, volumePercent: Int? = null, timerMin: Int = DEFAULT_SLEEP_TIMER_MINUTES): String {
        return when (command) {
            MusicFunCommand.PlayPause -> when (language) {
                SpeechLanguage.TAMIL_IN -> "சரி பங்கு, பாட்டை toggle பண்ணிட்டேன்!"
                SpeechLanguage.TANGLISH -> "Done pangu, music play pause toggle pannitten!"
                SpeechLanguage.ENGLISH_IN -> "Toggled playback!"
            }
            MusicFunCommand.NextTrack -> when (language) {
                SpeechLanguage.TAMIL_IN -> "அடுத்த பாட்டு போடுறேன் பங்கு!"
                SpeechLanguage.TANGLISH -> "Adutha paattu poduren pangu!"
                SpeechLanguage.ENGLISH_IN -> "Skipping to the next song!"
            }
            MusicFunCommand.PreviousTrack -> when (language) {
                SpeechLanguage.TAMIL_IN -> "முந்தைய பாட்டு போடுறேன் பங்கு!"
                SpeechLanguage.TANGLISH -> "Munthaiya paattu poduren pangu!"
                SpeechLanguage.ENGLISH_IN -> "Going back to the previous song!"
            }
            MusicFunCommand.VolumeUp -> when (language) {
                SpeechLanguage.TAMIL_IN -> "வால்யூம் ஏத்திட்டேன் பங்கு${volumePercent?.let { ", $it%" } ?: ""}!"
                SpeechLanguage.TANGLISH -> "Volume kootitten pangu${volumePercent?.let { ", $it%" } ?: ""}!"
                SpeechLanguage.ENGLISH_IN -> "Turned media volume up${volumePercent?.let { " to $it%" } ?: ""}!"
            }
            MusicFunCommand.VolumeDown -> when (language) {
                SpeechLanguage.TAMIL_IN -> "வால்யூம் குறைச்சிட்டேன் பங்கு${volumePercent?.let { ", $it%" } ?: ""}!"
                SpeechLanguage.TANGLISH -> "Volume kammi pannitten pangu${volumePercent?.let { ", $it%" } ?: ""}!"
                SpeechLanguage.ENGLISH_IN -> "Turned media volume down${volumePercent?.let { " to $it%" } ?: ""}!"
            }
            is MusicFunCommand.SearchAndPlay -> when (language) {
                SpeechLanguage.TAMIL_IN -> "சரி பங்கு, ${command.query} பாட்டு open பண்றேன்!"
                SpeechLanguage.TANGLISH -> "Seri pangu, ${command.query} paattu open pandren!"
                SpeechLanguage.ENGLISH_IN -> "Searching and playing ${command.query}!"
            }
            is MusicFunCommand.StartRain -> when (language) {
                SpeechLanguage.TAMIL_IN -> "மென்மையான மழை சத்தம் போடுறேன் பங்கு, $timerMin நிமிஷம் sleep timer-ஓட!"
                SpeechLanguage.TANGLISH -> "Soft mazhai satham poduren pangu, $timerMin mins sleep timer set pannitten!"
                SpeechLanguage.ENGLISH_IN -> "Playing gentle rain sounds with a $timerMin-minute sleep timer!"
            }
            MusicFunCommand.StopAmbientSound -> when (language) {
                SpeechLanguage.TAMIL_IN -> "சரி பங்கு, மழை சத்தம் நிறுத்திட்டேன்!"
                SpeechLanguage.TANGLISH -> "Done pangu, rain sound stop pannitten!"
                SpeechLanguage.ENGLISH_IN -> "Stopped the rain sound!"
            }
            MusicFunCommand.TellJoke, MusicFunCommand.TellRiddle -> ""
        }
    }
}
