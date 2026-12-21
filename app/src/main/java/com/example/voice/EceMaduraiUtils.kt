package com.example.voice

import com.example.data.SpeechLanguage
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow

/**
 * 100% offline local utilities for ECE Lab calculations/conversions
 * (Ohm's Law V=IR, power P=VI, dB, frequency/period/wavelength, R/C/metric/temp)
 * and quick Madurai shortcuts.
 */
object EceMaduraiUtils {

    private val VALUE_WITH_UNIT = Regex("""(-?\d+(?:\.\d+)?)\s*(ghz|mhz|khz|hz|kohm|mohm|ohm|Ω|kω|mω|uf|µf|nf|pf|mf|kv|mv|v|ma|a|db|cm|mm|m|km|in|inch|miles|mi|kg|g|c|f)\b""", RegexOption.IGNORE_CASE)

    fun tryAnswerLocally(primary: String, alternatives: List<String>, language: SpeechLanguage): String? {
        val candidates = (listOf(primary) + alternatives)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        for (raw in candidates) {
            val lower = raw.lowercase(Locale.ROOT)
            checkMaduraiShortcut(lower, language)?.let { return it }
            checkOhmsLaw(lower, language)?.let { return it }
            checkDbConversion(lower, language)?.let { return it }
            checkFrequencyPeriodWavelength(lower, language)?.let { return it }
            checkUnitConversion(lower, language)?.let { return it }
        }
        return null
    }

    private fun checkMaduraiShortcut(lower: String, language: SpeechLanguage): String? {
        return when {
            lower.contains("madurai") && (lower.contains("pin") || lower.contains("postal") || lower.contains("zipcode")) -> when (language) {
                SpeechLanguage.TAMIL_IN -> "மதுரை மெயின் பின் கோட் 625001 பங்கு!"
                SpeechLanguage.TANGLISH -> "Madurai main PIN code 625001 pangu!"
                SpeechLanguage.ENGLISH_IN -> "Madurai's main PIN code is 625001."
            }
            lower.contains("meenakshi") && (lower.contains("time") || lower.contains("timing") || lower.contains("open")) -> when (language) {
                SpeechLanguage.TAMIL_IN -> "மீனாட்சி அம்மன் கோவில் பொதுவாக காலை 5 மணி முதல் மதியம் 12:30 வரை, மாலை 4 மணி முதல் இரவு 9:30 வரை திறந்திருக்கும்."
                SpeechLanguage.TANGLISH -> "Meenakshi Amman temple usually morning 5 to 12:30, evening 4 to 9:30 open-la irukkum."
                SpeechLanguage.ENGLISH_IN -> "Meenakshi Amman Temple is generally open 5:00 AM–12:30 PM and 4:00 PM–9:30 PM."
            }
            lower.contains("madurai") && (lower.contains("emergency") || lower.contains("helpline") || lower.contains("police") || lower.contains("ambulance")) -> when (language) {
                SpeechLanguage.TAMIL_IN -> "மதுரை அவசர எண்கள்: போலீஸ்/ஆம்புலன்ஸ்/தீயணைப்பு அனைத்திற்கும் 112, ஆம்புலன்ஸ் 108, போலீஸ் 100."
                SpeechLanguage.TANGLISH -> "Emergency numbers: Unified 112, Ambulance 108, Police 100, Fire 101!"
                SpeechLanguage.ENGLISH_IN -> "Emergency numbers: 112 unified helpline, 108 ambulance, 100 police, 101 fire."
            }
            lower.contains("madurai") && lower.contains("bus stand") -> when (language) {
                SpeechLanguage.TAMIL_IN -> "மதுரை முக்கிய பஸ் ஸ்டாண்ட்கள்: மாட்டுத்தாவணி (MGR பேருந்து நிலையம்), ஆரப்பாளையம் மற்றும் பெரியார்."
                SpeechLanguage.TANGLISH -> "Madurai main bus stands: Mattuthavani (MGR), Arapalayam, and Periyar bus stand."
                SpeechLanguage.ENGLISH_IN -> "Madurai's main bus stands are Mattuthavani (MGR), Arapalayam, and Periyar."
            }
            lower.contains("aiims madurai") -> when (language) {
                SpeechLanguage.TAMIL_IN -> "AIIMS மதுரை தோப்பூர் (திருமங்கலம் சாலை) பகுதியில் இருக்கு பங்கு."
                SpeechLanguage.TANGLISH -> "AIIMS Madurai Thoppur (Tirumangalam road)-la irukku pangu."
                SpeechLanguage.ENGLISH_IN -> "AIIMS Madurai is located at Thoppur along the Tirumangalam road."
            }
            else -> null
        }
    }

    private fun checkOhmsLaw(lower: String, language: SpeechLanguage): String? {
        val hasOhmIntent = lower.contains("ohm") || lower.contains("v=ir") || lower.contains("v = ir") ||
            lower.contains("current") || lower.contains("voltage") || lower.contains("resistance") ||
            (lower.contains("power") && (lower.contains("v") || lower.contains("a")))
        if (!hasOhmIntent) return null

        var volts: Double? = null
        var amps: Double? = null
        var ohms: Double? = null

        VALUE_WITH_UNIT.findAll(lower).forEach { m ->
            val value = m.groupValues[1].toDoubleOrNull() ?: return@forEach
            val unit = m.groupValues[2].lowercase(Locale.ROOT)
            when (unit) {
                "v" -> volts = value
                "mv" -> volts = value / 1_000.0
                "kv" -> volts = value * 1_000.0
                "a" -> amps = value
                "ma" -> amps = value / 1_000.0
                "ohm", "ω" -> ohms = value
                "kohm", "kω" -> ohms = value * 1_000.0
                "mohm", "mω" -> ohms = value * 1_000_000.0
            }
        }
        // Fallback for "4.7k ohm" style written with space.
        if (ohms == null) {
            Regex("""(\d+(?:\.\d+)?)\s*k\s*ohm""").find(lower)?.let {
                ohms = it.groupValues[1].toDoubleOrNull()?.times(1_000.0)
            }
        }

        val v = volts
        val i = amps
        val r = ohms
        return when {
            v != null && r != null && r > 0.0 -> {
                val curr = v / r
                val pwr = v * curr
                formatOhmsReply(
                    "I = ${fmt(curr)} A (${fmt(curr * 1000)} mA), Power = ${fmt(pwr)} W",
                    language
                )
            }
            i != null && r != null -> {
                val voltage = i * r
                val pwr = voltage * i
                formatOhmsReply("V = ${fmt(voltage)} V, Power = ${fmt(pwr)} W", language)
            }
            v != null && i != null && i > 0.0 -> {
                val res = v / i
                val pwr = v * i
                formatOhmsReply("R = ${fmt(res)} Ω, Power = ${fmt(pwr)} W", language)
            }
            else -> null
        }
    }

    private fun formatOhmsReply(result: String, language: SpeechLanguage): String = when (language) {
        SpeechLanguage.TAMIL_IN -> "ஓம் விதிப்படி: $result"
        SpeechLanguage.TANGLISH -> "Ohm's law result: $result"
        SpeechLanguage.ENGLISH_IN -> "By Ohm's law: $result"
    }

    private fun checkDbConversion(lower: String, language: SpeechLanguage): String? {
        if (!lower.contains("db")) return null
        // dB to linear ratio (e.g., "6 dB to linear" / "20 dB ratio")
        Regex("""(-?\d+(?:\.\d+)?)\s*db\s*(?:to|in)\s*(?:linear|ratio|gain|voltage|power)""").find(lower)?.let { m ->
            val db = m.groupValues[1].toDoubleOrNull() ?: return null
            val vRatio = 10.0.pow(db / 20.0)
            val pRatio = 10.0.pow(db / 10.0)
            return when (language) {
                SpeechLanguage.TAMIL_IN -> "${fmt(db)} dB என்பது voltage ratio ${fmt(vRatio)}x, power ratio ${fmt(pRatio)}x."
                SpeechLanguage.TANGLISH -> "${fmt(db)} dB na voltage ratio ${fmt(vRatio)}x, power ratio ${fmt(pRatio)}x!"
                SpeechLanguage.ENGLISH_IN -> "${fmt(db)} dB equals a ${fmt(vRatio)}x voltage ratio and ${fmt(pRatio)}x power ratio."
            }
        }
        // Linear gain to dB (e.g., "gain 100 in dB" / "100 to dB")
        Regex("""(?:gain\s+)?(\d+(?:\.\d+)?)\s*(?:to|in)\s*db""").find(lower)?.let { m ->
            val gain = m.groupValues[1].toDoubleOrNull()?.takeIf { it > 0.0 } ?: return null
            val vDb = 20.0 * log10(gain)
            val pDb = 10.0 * log10(gain)
            return when (language) {
                SpeechLanguage.TAMIL_IN -> "Gain ${fmt(gain)}: Voltage = ${fmt(vDb)} dB, Power = ${fmt(pDb)} dB."
                SpeechLanguage.TANGLISH -> "Gain ${fmt(gain)}: Voltage = ${fmt(vDb)} dB, Power = ${fmt(pDb)} dB."
                SpeechLanguage.ENGLISH_IN -> "A gain of ${fmt(gain)} is ${fmt(vDb)} dB (voltage) or ${fmt(pDb)} dB (power)."
            }
        }
        return null
    }

    private fun checkFrequencyPeriodWavelength(lower: String, language: SpeechLanguage): String? {
        val m = Regex("""(\d+(?:\.\d+)?)\s*(ghz|mhz|khz|hz)\b""").find(lower) ?: return null
        val value = m.groupValues[1].toDoubleOrNull()?.takeIf { it > 0.0 } ?: return null
        val unit = m.groupValues[2]
        val hz = when (unit) {
            "ghz" -> value * 1e9
            "mhz" -> value * 1e6
            "khz" -> value * 1e3
            else -> value
        }
        return when {
            lower.contains("wavelength") || lower.contains("lambda") -> {
                val meters = 299_792_458.0 / hz
                val formatted = if (meters < 1.0) "${fmt(meters * 100)} cm" else "${fmt(meters)} m"
                "Wavelength for ${fmt(value)} ${unit.uppercase(Locale.ROOT)} ≈ $formatted"
            }
            lower.contains("period") || lower.contains("time") -> {
                val sec = 1.0 / hz
                val formatted = when {
                    sec < 1e-6 -> "${fmt(sec * 1e9)} ns"
                    sec < 1e-3 -> "${fmt(sec * 1e6)} µs"
                    sec < 1.0 -> "${fmt(sec * 1e3)} ms"
                    else -> "${fmt(sec)} s"
                }
                "Time period T = 1/f ≈ $formatted"
            }
            lower.contains("to khz") -> "${fmt(value)} ${unit.uppercase(Locale.ROOT)} = ${fmt(hz / 1e3)} kHz"
            lower.contains("to mhz") -> "${fmt(value)} ${unit.uppercase(Locale.ROOT)} = ${fmt(hz / 1e6)} MHz"
            lower.contains("to hz") -> "${fmt(value)} ${unit.uppercase(Locale.ROOT)} = ${fmt(hz)} Hz"
            else -> null
        }?.let { result ->
            when (language) {
                SpeechLanguage.TAMIL_IN -> "கணக்கீடு: $result"
                SpeechLanguage.TANGLISH -> "Result pangu: $result"
                SpeechLanguage.ENGLISH_IN -> result
            }
        }
    }

    private fun checkUnitConversion(lower: String, language: SpeechLanguage): String? {
        val conv = Regex("""(-?\d+(?:\.\d+)?)\s*(uf|µf|nf|pf|mf|kohm|mohm|ohm|cm|inch|in|km|miles|mi|c|f)\s+(?:to|in)\s+(uf|µf|nf|pf|mf|kohm|mohm|ohm|cm|inch|in|km|miles|mi|c|f)\b""").find(lower)
            ?: return null
        val value = conv.groupValues[1].toDoubleOrNull() ?: return null
        val from = conv.groupValues[2].replace('µ', 'u')
        val to = conv.groupValues[3].replace('µ', 'u')

        val capFactor = mapOf("pf" to 1e-12, "nf" to 1e-9, "uf" to 1e-6, "mf" to 1e-3)
        val resFactor = mapOf("ohm" to 1.0, "kohm" to 1e3, "mohm" to 1e6)

        val converted = when {
            from in capFactor && to in capFactor -> value * capFactor.getValue(from) / capFactor.getValue(to)
            from in resFactor && to in resFactor -> value * resFactor.getValue(from) / resFactor.getValue(to)
            from == "cm" && (to == "in" || to == "inch") -> value / 2.54
            (from == "in" || from == "inch") && to == "cm" -> value * 2.54
            from == "km" && (to == "mi" || to == "miles") -> value * 0.621371
            (from == "mi" || from == "miles") && to == "km" -> value / 0.621371
            from == "c" && to == "f" -> (value * 9.0 / 5.0) + 32.0
            from == "f" && to == "c" -> (value - 32.0) * 5.0 / 9.0
            else -> null
        } ?: return null

        return "${fmt(value)} ${from.uppercase(Locale.ROOT)} = ${fmt(converted)} ${to.uppercase(Locale.ROOT)}"
    }

    private fun fmt(v: Double): String {
        val rounded = if (abs(v) >= 100) String.format(Locale.US, "%.1f", v)
        else if (abs(v) >= 1) String.format(Locale.US, "%.2f", v)
        else String.format(Locale.US, "%.3f", v)
        return rounded.trimEnd('0').trimEnd('.')
    }
}
