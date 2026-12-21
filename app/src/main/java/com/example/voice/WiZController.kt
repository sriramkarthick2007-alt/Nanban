package com.example.voice

import android.content.Context
import android.util.Log
import com.example.data.SpeechLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException

private const val TAG = "WiZController"
private const val WIZ_UDP_PORT = 38899
private const val WIZ_TIMEOUT_MS = 1500
private const val WIZ_BROADCAST_IP = "255.255.255.255"
private const val WIZ_PREFS_NAME = "pangu_wiz_prefs"
private const val KEY_WIZ_BULB_IP = "wiz_bulb_ip"

sealed class WiZResult {
    data class Success(val stateOn: Boolean?, val detail: String) : WiZResult()
    data object MissingIp : WiZResult()
    data object InvalidIp : WiZResult()
    data class Failed(val reason: String) : WiZResult()
}

data class WiZColorSpec(
    val key: String,
    val labelEn: String,
    val labelTa: String,
    val labelTanglish: String,
    val r: Int? = null,
    val g: Int? = null,
    val b: Int? = null,
    val temp: Int? = null,
    val dimming: Int? = null
)

sealed class WiZCommand {
    data object TurnOn : WiZCommand()
    data object TurnOff : WiZCommand()
    data class SetBrightness(val percent: Int) : WiZCommand()
    data class SetColor(val spec: WiZColorSpec) : WiZCommand()
}

/**
 * Lightweight Philips WiZ local Wi-Fi controller using UDP JSON commands on port 38899.
 * Runs all network I/O on Dispatchers.IO and stores the bulb IP in dedicated SharedPreferences
 * without touching existing app preferences or API key storage.
 */
class WiZController(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(WIZ_PREFS_NAME, Context.MODE_PRIVATE)
    @Volatile
    private var lastKnownOnState: Boolean = false

    fun loadBulbIp(): String = prefs.getString(KEY_WIZ_BULB_IP, "").orEmpty().trim()

    fun saveBulbIp(rawIp: String): Boolean {
        val clean = rawIp.trim()
        if (clean.isEmpty()) {
            prefs.edit().remove(KEY_WIZ_BULB_IP).apply()
            return true
        }
        if (!isValidIpv4(clean)) return false
        prefs.edit().putString(KEY_WIZ_BULB_IP, clean).apply()
        return true
    }

    fun isValidIpv4(ip: String): Boolean {
        val parts = ip.trim().split('.')
        if (parts.size != 4) return false
        return parts.all { part ->
            part.isNotEmpty() && part.length <= 3 && part.all { it.isDigit() } &&
                (part.toIntOrNull()?.let { it in 0..255 } == true)
        }
    }

    suspend fun execute(command: WiZCommand): WiZResult {
        val ip = loadBulbIp()
        if (ip.isEmpty()) return WiZResult.MissingIp
        if (!isValidIpv4(ip)) return WiZResult.InvalidIp

        val params = JSONObject().apply {
            when (command) {
                WiZCommand.TurnOn -> put("state", true)
                WiZCommand.TurnOff -> put("state", false)
                is WiZCommand.SetBrightness -> {
                    val clamped = command.percent.coerceIn(10, 100)
                    put("state", true)
                    put("dimming", clamped)
                }
                is WiZCommand.SetColor -> {
                    put("state", true)
                    val spec = command.spec
                    if (spec.temp != null) {
                        put("temp", spec.temp)
                    } else if (spec.r != null && spec.g != null && spec.b != null) {
                        put("r", spec.r)
                        put("g", spec.g)
                        put("b", spec.b)
                    }
                    if (spec.dimming != null) {
                        put("dimming", spec.dimming.coerceIn(10, 100))
                    }
                }
            }
        }
        val payload = JSONObject().apply {
            put("method", "setState")
            put("params", params)
        }
        val json = payload.toString()
        var result = sendUdpJson(ip, json, isBroadcast = false)
        if (result !is WiZResult.Success) {
            Log.i(TAG, "Direct WiZ IP ($ip) failed; falling back to UDP broadcast $WIZ_BROADCAST_IP:$WIZ_UDP_PORT")
            val broadcastResult = sendUdpJson(WIZ_BROADCAST_IP, json, isBroadcast = true)
            if (broadcastResult is WiZResult.Success) {
                result = broadcastResult
            }
        }
        if (result is WiZResult.Success) {
            lastKnownOnState = command !is WiZCommand.TurnOff
        }
        return result
    }

    /**
     * Queries the bulb's current state (getPilot) when possible and toggles it ON/OFF.
     */
    suspend fun toggleTestLight(): WiZResult {
        val ip = loadBulbIp()
        if (ip.isEmpty()) return WiZResult.MissingIp
        if (!isValidIpv4(ip)) return WiZResult.InvalidIp

        val currentOn = queryCurrentState(ip) ?: lastKnownOnState
        val targetOn = !currentOn
        val command = if (targetOn) WiZCommand.TurnOn else WiZCommand.TurnOff
        return when (val res = execute(command)) {
            is WiZResult.Success -> WiZResult.Success(
                stateOn = targetOn,
                detail = if (targetOn) "ON" else "OFF"
            )
            else -> res
        }
    }

    private suspend fun queryCurrentState(ip: String): Boolean? = withContext(Dispatchers.IO) {
        val payload = """{"method":"getPilot","params":{}}"""
        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket().apply { soTimeout = 900 }
            val address = InetAddress.getByName(ip)
            val bytes = payload.toByteArray(Charsets.UTF_8)
            socket.send(DatagramPacket(bytes, bytes.size, address, WIZ_UDP_PORT))
            val recvBuf = ByteArray(2048)
            val packet = DatagramPacket(recvBuf, recvBuf.size)
            socket.receive(packet)
            val body = String(packet.data, 0, packet.length, Charsets.UTF_8)
            val json = JSONObject(body)
            val resultObj = json.optJSONObject("result") ?: return@withContext null
            if (resultObj.has("state")) resultObj.optBoolean("state") else null
        } catch (_: Exception) {
            null
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun sendUdpJson(
        ip: String,
        jsonPayload: String,
        isBroadcast: Boolean = false
    ): WiZResult =
        withContext(Dispatchers.IO) {
            var socket: DatagramSocket? = null
            try {
                socket = DatagramSocket().apply {
                    soTimeout = WIZ_TIMEOUT_MS
                    if (isBroadcast) {
                        broadcast = true
                    }
                }
                val address = InetAddress.getByName(ip)
                val bytes = jsonPayload.toByteArray(Charsets.UTF_8)
                val sendPacket = DatagramPacket(bytes, bytes.size, address, WIZ_UDP_PORT)
                socket.send(sendPacket)

                val recvBuf = ByteArray(1024)
                val recvPacket = DatagramPacket(recvBuf, recvBuf.size)
                socket.receive(recvPacket)
                val responseText = String(recvPacket.data, 0, recvPacket.length, Charsets.UTF_8)
                val sourceIp = recvPacket.address?.hostAddress ?: ip
                Log.d(TAG, "WiZ ($sourceIp, broadcast=$isBroadcast) reply: $responseText")
                val ok = try {
                    val obj = JSONObject(responseText)
                    obj.optJSONObject("result")?.optBoolean("success", true) ?: !obj.has("error")
                } catch (_: Exception) {
                    true
                }
                if (ok) {
                    WiZResult.Success(stateOn = null, detail = if (isBroadcast) "Broadcast OK" else "OK")
                } else {
                    WiZResult.Failed("Bulb rejected command")
                }
            } catch (_: SocketTimeoutException) {
                WiZResult.Failed("No response from $ip:$WIZ_UDP_PORT")
            } catch (e: Exception) {
                Log.w(TAG, "UDP send failed for $ip (broadcast=$isBroadcast)", e)
                WiZResult.Failed(e.localizedMessage ?: "Network error")
            } finally {
                try {
                    socket?.close()
                } catch (_: Exception) {
                }
            }
        }
}

object WiZCommandParser {

    private val COLORS = listOf(
        WiZColorSpec(
            key = "warm_white",
            labelEn = "warm white",
            labelTa = "வார்ம் வைட்",
            labelTanglish = "warm white",
            temp = 2700
        ),
        WiZColorSpec(
            key = "study_mode",
            labelEn = "study mode",
            labelTa = "study mode",
            labelTanglish = "study mode",
            temp = 6500,
            dimming = 100
        ),
        WiZColorSpec(
            key = "cool_white",
            labelEn = "cool white",
            labelTa = "கூல் வைட்",
            labelTanglish = "cool white",
            temp = 6500
        ),
        WiZColorSpec(
            key = "cyan",
            labelEn = "cyan",
            labelTa = "சயான்",
            labelTanglish = "cyan",
            r = 0, g = 255, b = 255
        ),
        WiZColorSpec(
            key = "purple",
            labelEn = "purple",
            labelTa = "ஊதா",
            labelTanglish = "purple",
            r = 160, g = 32, b = 240
        ),
        WiZColorSpec(
            key = "pink",
            labelEn = "pink",
            labelTa = "பிங்க்",
            labelTanglish = "pink",
            r = 255, g = 105, b = 180
        ),
        WiZColorSpec(
            key = "yellow",
            labelEn = "yellow",
            labelTa = "மஞ்சள்",
            labelTanglish = "yellow",
            r = 255, g = 220, b = 0
        ),
        WiZColorSpec(
            key = "green",
            labelEn = "green",
            labelTa = "பச்சை",
            labelTanglish = "green",
            r = 0, g = 255, b = 0
        ),
        WiZColorSpec(
            key = "blue",
            labelEn = "blue",
            labelTa = "நீலம்",
            labelTanglish = "blue",
            r = 0, g = 0, b = 255
        ),
        WiZColorSpec(
            key = "red",
            labelEn = "red",
            labelTa = "சிவப்பு",
            labelTanglish = "red",
            r = 255, g = 0, b = 0
        )
    )

    private val PERCENT_REGEX = Regex("""(\d{1,3})\s*(%|percent|சதவீதம்)?""")

    fun parse(primaryText: String, alternatives: List<String> = emptyList()): WiZCommand? {
        val candidates = (listOf(primaryText) + alternatives)
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
        for (text in candidates) {
            val matched = parseSingle(text)
            if (matched != null) return matched
        }
        return null
    }

    private fun parseSingle(text: String): WiZCommand? {
        // Leave phone flashlight commands for ActionExecutor's torch handler.
        if (text.contains("torch") || text.contains("flashlight") || text.contains("flash on") ||
            text.contains("flash off") || text.contains("டார்ச்")
        ) {
            return null
        }

        val mentionsLight = text.contains("light") || text.contains("bulb") ||
            text.contains("lamp") || text.contains("wiz") ||
            text.contains("vilakku") || text.contains("vilaku") ||
            text.contains("லைட்") || text.contains("விளக்கு") || text.contains("பல்ப்")

        // Study / sleep / warm white / cool white modes (can trigger even without saying "light").
        if (text.contains("study mode") || text.contains("படிப்பு") || text.contains("study light")) {
            return WiZCommand.SetColor(COLORS.first { it.key == "study_mode" })
        }
        if (text.contains("warm white") || text.contains("warm light") || text.contains("வார்ம் வைட்")) {
            return WiZCommand.SetColor(COLORS.first { it.key == "warm_white" })
        }
        if (text.contains("cool white") || text.contains("cool light") || text.contains("daylight") ||
            text.contains("கூல் வைட்")
        ) {
            return WiZCommand.SetColor(COLORS.first { it.key == "cool_white" })
        }

        // Brightness commands (explicit percentage, dim, or full).
        val mentionsBrightness = text.contains("brightness") || text.contains("dim") ||
            text.contains("பிரைட்னஸ்") || text.contains("வெளிச்சம்") || text.contains("டிம்")
        if (mentionsBrightness) {
            val percentMatch = PERCENT_REGEX.findAll(text)
                .mapNotNull { it.groupValues[1].toIntOrNull() }
                .firstOrNull { it in 1..100 }
            if (percentMatch != null) {
                return WiZCommand.SetBrightness(percentMatch.coerceIn(10, 100))
            }
            if (text.contains("full") || text.contains("max") || text.contains("yethu") ||
                text.contains("increase") || text.contains("high") || text.contains("முழு") ||
                text.contains("ஜாஸ்தி") || text.contains("அதிகம்")
            ) {
                return WiZCommand.SetBrightness(100)
            }
            if (text.contains("dim") || text.contains("low") || text.contains("korai") ||
                text.contains("kammi") || text.contains("குறை") || text.contains("கம்மி") ||
                text.contains("டிம்")
            ) {
                return WiZCommand.SetBrightness(25)
            }
        }

        // Explicit percentage combined with "light" (e.g., "light 50%", "bulb 30 percent").
        if (mentionsLight && (text.contains("%") || text.contains("percent") || text.contains("சதவீதம்"))) {
            val percent = PERCENT_REGEX.findAll(text)
                .mapNotNull { it.groupValues[1].toIntOrNull() }
                .firstOrNull { it in 1..100 }
            if (percent != null) {
                return WiZCommand.SetBrightness(percent.coerceIn(10, 100))
            }
        }

        // Color commands.
        val hasColorIntent = mentionsLight || text.contains("color") || text.contains("colour") ||
            text.contains("kalara") || text.contains("நிறம்") || text.contains("கலர்")
        if (hasColorIntent) {
            val matchedColor = matchColor(text)
            if (matchedColor != null) {
                return WiZCommand.SetColor(matchedColor)
            }
        }

        if (!mentionsLight) return null

        // Light OFF commands.
        val isOff = text.contains("off") || text.contains("anai") || text.contains("aana") && text.contains("vendam") ||
            text.contains("அணை") || text.contains("ஆஃப்") || text.contains("ஆப்") ||
            text.contains("shut") || text.contains("niruthu")
        if (isOff) return WiZCommand.TurnOff

        // Light ON commands.
        val isOn = Regex("""\bon\b""").containsMatchIn(text) || text.contains("podu") ||
            text.contains("போடு") || text.contains("ஆன்") || text.contains("turn on") ||
            text.contains("switch on") || text.contains("on pannu") || text.contains("light podu")
        if (isOn) return WiZCommand.TurnOn

        return null
    }

    private fun matchColor(text: String): WiZColorSpec? {
        return when {
            text.contains("cyan") || text.contains("aqua") || text.contains("sky blue") ||
                text.contains("சயான்") -> COLORS.first { it.key == "cyan" }
            text.contains("purple") || text.contains("violet") || text.contains("lavender") ||
                text.contains("ஊதா") -> COLORS.first { it.key == "purple" }
            text.contains("pink") || text.contains("rose") || text.contains("பிங்க்") ||
                text.contains("இளஞ்சிவப்பு") -> COLORS.first { it.key == "pink" }
            text.contains("yellow") || text.contains("gold") || text.contains("மஞ்சள்") ->
                COLORS.first { it.key == "yellow" }
            text.contains("green") || text.contains("பச்சை") ->
                COLORS.first { it.key == "green" }
            text.contains("blue") || text.contains("நீலம்") || text.contains("நீல") ->
                COLORS.first { it.key == "blue" }
            Regex("""\bred\b""").containsMatchIn(text) || text.contains("சிவப்பு") ||
                text.contains("சிகப்பு") -> COLORS.first { it.key == "red" }
            text.contains("warm") || text.contains("வார்ம்") ->
                COLORS.first { it.key == "warm_white" }
            text.contains("cool") || text.contains("white") || text.contains("வெள்ளை") ||
                text.contains("கூல்") -> COLORS.first { it.key == "cool_white" }
            else -> null
        }
    }

    fun formatSuccessReply(command: WiZCommand, language: SpeechLanguage): String {
        return when (command) {
            WiZCommand.TurnOn -> when (language) {
                SpeechLanguage.TAMIL_IN -> "சரி பங்கு, லைட் ஆன் பண்ணிட்டேன்!"
                SpeechLanguage.TANGLISH -> "Done pangu, light on pannitten!"
                SpeechLanguage.ENGLISH_IN -> "Done, turned the light on!"
            }
            WiZCommand.TurnOff -> when (language) {
                SpeechLanguage.TAMIL_IN -> "சரி பங்கு, லைட் ஆஃப் பண்ணிட்டேன்!"
                SpeechLanguage.TANGLISH -> "Done pangu, light off pannitten!"
                SpeechLanguage.ENGLISH_IN -> "Done, turned the light off!"
            }
            is WiZCommand.SetBrightness -> when (language) {
                SpeechLanguage.TAMIL_IN -> "சரி பங்கு, பிரைட்னஸ் ${command.percent} சதவீதமா மாத்திட்டேன்!"
                SpeechLanguage.TANGLISH -> "Done pangu, brightness ${command.percent} percent set pannitten!"
                SpeechLanguage.ENGLISH_IN -> "Done, set brightness to ${command.percent} percent!"
            }
            is WiZCommand.SetColor -> when (language) {
                SpeechLanguage.TAMIL_IN -> "சரி பங்கு, லைட்டை ${command.spec.labelTa} கலருக்கு மாத்திட்டேன்!"
                SpeechLanguage.TANGLISH -> "Done pangu, light ${command.spec.labelTanglish} ah maathitten!"
                SpeechLanguage.ENGLISH_IN -> "Done, switched the light to ${command.spec.labelEn}!"
            }
        }
    }

    fun formatMissingIpReply(language: SpeechLanguage): String = when (language) {
        SpeechLanguage.TAMIL_IN -> "பங்கு, முதல்ல Preferences-ல WiZ Bulb IP address add பண்ணுங்க!"
        SpeechLanguage.TANGLISH -> "Pangu, first Preferences-la WiZ Bulb IP address add pannunga!"
        SpeechLanguage.ENGLISH_IN -> "Please add your WiZ Bulb IP address in Preferences first."
    }

    fun formatFailedReply(language: SpeechLanguage): String = when (language) {
        SpeechLanguage.TAMIL_IN -> "லைட் கூட கனெக்ட் ஆகல பங்கு! பல்ப் ஒரே Wi-Fi-ல இருக்கான்னு, Preferences-ல IP address மாறியிருக்கான்னு செக் பண்ணுங்க."
        SpeechLanguage.TANGLISH -> "Light kooda connect aagala pangu! Bulb same Wi-Fi-la irukka, illa Preferences-la IP address maariduchaanu check pannunga."
        SpeechLanguage.ENGLISH_IN -> "Couldn't reach the WiZ bulb. Please check if it's on the same Wi-Fi or if its IP changed in Preferences."
    }
}
