package com.example.voice

import android.util.Log
import com.example.data.SpeechLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

private const val TAG = "WeatherController"

data class CityCoords(val name: String, val lat: Double, val lon: Double)

data class WeatherReport(
    val city: String,
    val temperatureC: Int,
    val maxC: Int?,
    val minC: Int?,
    val humidityPercent: Int,
    val rainChancePercent: Int,
    val windKmh: Int,
    val weatherCode: Int
)

/**
 * Privacy-first live weather fetcher using the free, keyless Open-Meteo API.
 * Uses saved city coordinates (defaults to Madurai: 9.9252, 78.1198) — ZERO GPS permission needed.
 */
object WeatherController {

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(9, TimeUnit.SECONDS)
            .build()
    }

    private val KNOWN_CITIES = mapOf(
        "madurai" to CityCoords("Madurai", 9.9252, 78.1198),
        "chennai" to CityCoords("Chennai", 13.0827, 80.2707),
        "coimbatore" to CityCoords("Coimbatore", 11.0168, 76.9558),
        "trichy" to CityCoords("Trichy", 10.7905, 78.7047),
        "tiruchirappalli" to CityCoords("Trichy", 10.7905, 78.7047),
        "salem" to CityCoords("Salem", 11.6643, 78.1460),
        "tirunelveli" to CityCoords("Tirunelveli", 8.7139, 77.7567),
        "erode" to CityCoords("Erode", 11.3410, 77.7172),
        "vellore" to CityCoords("Vellore", 12.9165, 79.1325),
        "thanjavur" to CityCoords("Thanjavur", 10.7870, 79.1378),
        "kanchipuram" to CityCoords("Kanchipuram", 12.8342, 79.7036),
        "dindigul" to CityCoords("Dindigul", 10.3673, 77.9803),
        "karur" to CityCoords("Karur", 10.9601, 78.0766),
        "nagercoil" to CityCoords("Nagercoil", 8.1833, 77.4119),
        "hosur" to CityCoords("Hosur", 12.7409, 77.8253),
        "thoothukudi" to CityCoords("Thoothukudi", 8.7642, 78.1348),
        "tuticorin" to CityCoords("Thoothukudi", 8.7642, 78.1348),
        "puducherry" to CityCoords("Puducherry", 11.9416, 79.8083),
        "pondicherry" to CityCoords("Puducherry", 11.9416, 79.8083),
        "bengaluru" to CityCoords("Bengaluru", 12.9716, 77.5946),
        "bangalore" to CityCoords("Bengaluru", 12.9716, 77.5946),
        "hyderabad" to CityCoords("Hyderabad", 17.3850, 78.4867),
        "kochi" to CityCoords("Kochi", 9.9312, 76.2673),
        "mumbai" to CityCoords("Mumbai", 19.0760, 72.8777),
        "delhi" to CityCoords("Delhi", 28.6139, 77.2090)
    )

    private val WEATHER_KEYWORDS = listOf(
        "weather", "temperature", "forecast", "rain", "climate",
        "mazhai", "veyil", "kulir", "vaanilai",
        "வானிலை", "மழை", "வெயில்", "வெப்பம்", "குளிர்"
    )

    /**
     * Returns the city to query if this utterance is a weather question, or null otherwise.
     */
    fun parseWeatherCityQuery(primary: String, alternatives: List<String>, defaultCity: String): String? {
        val candidates = (listOf(primary) + alternatives)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        for (raw in candidates) {
            val lower = raw.lowercase(Locale.ROOT)
            val isWeather = WEATHER_KEYWORDS.any { lower.contains(it) }
            if (!isWeather) continue

            // Check if the user mentioned a known city explicitly.
            KNOWN_CITIES.forEach { (key, coords) ->
                if (lower.contains(key)) return coords.name
            }
            // Also check Tamil city names for common hubs.
            if (raw.contains("மதுரை")) return "Madurai"
            if (raw.contains("சென்னை")) return "Chennai"
            if (raw.contains("கோவை") || raw.contains("கோயம்புத்தூர்")) return "Coimbatore"
            if (raw.contains("திருச்சி")) return "Trichy"
            if (raw.contains("சேலம்")) return "Salem"
            if (raw.contains("திருநெல்வேலி")) return "Tirunelveli"

            return defaultCity.trim().ifEmpty { "Madurai" }
        }
        return null
    }

    suspend fun fetchWeather(cityName: String): WeatherReport? = withContext(Dispatchers.IO) {
        try {
            val coords = resolveCityCoords(cityName) ?: return@withContext null
            val url = String.format(
                Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f" +
                    "&current=temperature_2m,relative_humidity_2m,precipitation,weather_code,wind_speed_10m" +
                    "&daily=precipitation_probability_max,temperature_2m_max,temperature_2m_min" +
                    "&timezone=auto&forecast_days=1",
                coords.lat,
                coords.lon
            )
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    Log.w(TAG, "Open-Meteo HTTP ${res.code} for ${coords.name}")
                    return@withContext null
                }
                val body = res.body?.string().orEmpty()
                val root = JSONObject(body)
                val current = root.optJSONObject("current") ?: return@withContext null
                val daily = root.optJSONObject("daily")
                WeatherReport(
                    city = coords.name,
                    temperatureC = current.optDouble("temperature_2m", 30.0).roundToInt(),
                    humidityPercent = current.optInt("relative_humidity_2m", 55),
                    windKmh = current.optDouble("wind_speed_10m", 10.0).roundToInt(),
                    weatherCode = current.optInt("weather_code", 0),
                    rainChancePercent = daily?.optJSONArray("precipitation_probability_max")?.optInt(0, 0) ?: 0,
                    maxC = daily?.optJSONArray("temperature_2m_max")?.optDouble(0)?.takeIf { !it.isNaN() }?.roundToInt(),
                    minC = daily?.optJSONArray("temperature_2m_min")?.optDouble(0)?.takeIf { !it.isNaN() }?.roundToInt()
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Open-Meteo fetch failed for $cityName", e)
            null
        }
    }

    private fun resolveCityCoords(rawCity: String): CityCoords? {
        val clean = rawCity.trim().ifEmpty { "Madurai" }
        val known = KNOWN_CITIES[clean.lowercase(Locale.ROOT)]
        if (known != null) return known

        return try {
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val url = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=en&format=json"
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val root = JSONObject(res.body?.string().orEmpty())
                val first = root.optJSONArray("results")?.optJSONObject(0) ?: return@use null
                CityCoords(
                    name = first.optString("name", clean),
                    lat = first.optDouble("latitude"),
                    lon = first.optDouble("longitude")
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Geocoding fallback failed for $clean; defaulting to Madurai", e)
            KNOWN_CITIES["madurai"]
        }
    }

    fun formatSpokenReport(report: WeatherReport, language: SpeechLanguage): String {
        val rainHintTa = when {
            report.rainChancePercent >= 60 -> "மழை வர அதிக வாய்ப்பு இருக்கு (${report.rainChancePercent}%), குடை எடுத்துக்கோங்க!"
            report.rainChancePercent >= 25 -> "லேசாக மழை வர சான்ஸ் இருக்கு (${report.rainChancePercent}%)."
            else -> "இன்னைக்கு மழை சான்ஸ் கம்மிதான் (${report.rainChancePercent}%)."
        }
        val rainHintTanglish = when {
            report.rainChancePercent >= 60 -> "Mazhai vara neraya chance irukku (${report.rainChancePercent}%), umbrella eduthukonga!"
            report.rainChancePercent >= 25 -> "Konjam mazhai chance irukku (${report.rainChancePercent}%)."
            else -> "Mazhai chance romba kammi (${report.rainChancePercent}%)."
        }
        val rainHintEn = when {
            report.rainChancePercent >= 60 -> "High chance of rain (${report.rainChancePercent}%), carry an umbrella!"
            report.rainChancePercent >= 25 -> "Slight chance of rain (${report.rainChancePercent}%)."
            else -> "Low chance of rain (${report.rainChancePercent}%)."
        }
        return when (language) {
            SpeechLanguage.TAMIL_IN ->
                "${report.city}-ல இப்போ ${report.temperatureC}°C, ஈரப்பதம் ${report.humidityPercent}%. $rainHintTa"
            SpeechLanguage.TANGLISH ->
                "${report.city}-la ippo ${report.temperatureC}°C, humidity ${report.humidityPercent}%. $rainHintTanglish"
            SpeechLanguage.ENGLISH_IN ->
                "It's ${report.temperatureC}°C in ${report.city} with ${report.humidityPercent}% humidity. $rainHintEn"
        }
    }
}
