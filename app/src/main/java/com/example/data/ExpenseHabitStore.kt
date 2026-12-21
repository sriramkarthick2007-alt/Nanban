package com.example.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

data class ExpenseEntry(
    val id: String,
    val amount: Double,
    val category: String,
    val note: String,
    val timestampMillis: Long
) {
    fun formattedDate(): String =
        SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(timestampMillis))
}

data class DailyHabitSnapshot(
    val dateKey: String,
    val waterGlasses: Int = 0,
    val studyHours: Float = 0f
)

/**
 * 100% offline SharedPreferences JSON store for Expenses & Daily Habits (Water + Study Hours).
 * Uses its own dedicated SharedPreferences file so existing app keys remain untouched.
 */
class ExpenseHabitStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        "pangu_expenses_habits_prefs",
        Context.MODE_PRIVATE
    )

    fun loadExpenses(): List<ExpenseEntry> {
        val raw = prefs.getString(KEY_EXPENSES_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").ifBlank { UUID.randomUUID().toString() }
                    val amount = obj.optDouble("amount", 0.0)
                    val category = obj.optString("category", "General").ifBlank { "General" }
                    val note = obj.optString("note", category)
                    val ts = obj.optLong("ts", System.currentTimeMillis())
                    if (amount > 0.0) {
                        add(ExpenseEntry(id, amount, category, note, ts))
                    }
                }
            }.sortedByDescending { it.timestampMillis }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addExpense(amount: Double, category: String, note: String): List<ExpenseEntry> {
        val cleanCat = category.trim().ifEmpty { "General" }
        val cleanNote = note.trim().ifEmpty { cleanCat }
        val entry = ExpenseEntry(
            id = UUID.randomUUID().toString(),
            amount = amount,
            category = cleanCat,
            note = cleanNote,
            timestampMillis = System.currentTimeMillis()
        )
        val updated = (listOf(entry) + loadExpenses()).take(300)
        saveExpenses(updated)
        return updated
    }

    fun deleteExpense(id: String): List<ExpenseEntry> {
        val updated = loadExpenses().filterNot { it.id == id }
        saveExpenses(updated)
        return updated
    }

    fun totalToday(entries: List<ExpenseEntry> = loadExpenses()): Double {
        val today = todayKey()
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return entries.filter { fmt.format(Date(it.timestampMillis)) == today }.sumOf { it.amount }
    }

    fun totalThisWeek(entries: List<ExpenseEntry> = loadExpenses()): Double {
        val cal = Calendar.getInstance().apply {
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        }
        val weekStart = cal.timeInMillis
        return entries.filter { it.timestampMillis >= weekStart }.sumOf { it.amount }
    }

    fun loadTodayHabits(): DailyHabitSnapshot {
        val key = todayKey()
        val raw = prefs.getString(KEY_HABITS_JSON, null) ?: return DailyHabitSnapshot(key)
        return try {
            val map = JSONObject(raw)
            val obj = map.optJSONObject(key) ?: return DailyHabitSnapshot(key)
            DailyHabitSnapshot(
                dateKey = key,
                waterGlasses = obj.optInt("water", 0).coerceAtLeast(0),
                studyHours = obj.optDouble("study", 0.0).toFloat().coerceAtLeast(0f)
            )
        } catch (_: Exception) {
            DailyHabitSnapshot(key)
        }
    }

    fun adjustWater(delta: Int): DailyHabitSnapshot {
        val current = loadTodayHabits()
        val next = current.copy(waterGlasses = (current.waterGlasses + delta).coerceIn(0, 30))
        saveTodayHabits(next)
        return next
    }

    fun adjustStudyHours(delta: Float): DailyHabitSnapshot {
        val current = loadTodayHabits()
        val nextHours = ((current.studyHours + delta) * 2f).toInt() / 2f
        val next = current.copy(studyHours = nextHours.coerceIn(0f, 18f))
        saveTodayHabits(next)
        return next
    }

    private fun saveTodayHabits(snapshot: DailyHabitSnapshot) {
        val map = try {
            JSONObject(prefs.getString(KEY_HABITS_JSON, "{}") ?: "{}")
        } catch (_: Exception) {
            JSONObject()
        }
        map.put(
            snapshot.dateKey,
            JSONObject().apply {
                put("water", snapshot.waterGlasses)
                put("study", snapshot.studyHours.toDouble())
            }
        )
        prefs.edit().putString(KEY_HABITS_JSON, map.toString()).apply()
    }

    private fun saveExpenses(entries: List<ExpenseEntry>) {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("amount", e.amount)
                    put("category", e.category)
                    put("note", e.note)
                    put("ts", e.timestampMillis)
                }
            )
        }
        prefs.edit().putString(KEY_EXPENSES_JSON, arr.toString()).apply()
    }

    private fun todayKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private companion object {
        const val KEY_EXPENSES_JSON = "expenses_json"
        const val KEY_HABITS_JSON = "daily_habits_json"
    }
}

sealed class ExpenseHabitCommand {
    data class AddExpense(val amount: Double, val category: String, val note: String) : ExpenseHabitCommand()
    data class QueryTotal(val weekly: Boolean) : ExpenseHabitCommand()
    data class AddWater(val glasses: Int = 1) : ExpenseHabitCommand()
    data class AddStudyHours(val hours: Float) : ExpenseHabitCommand()
}

object ExpenseHabitParser {

    private val AMOUNT_REGEX = Regex("""(?:₹|rs\.?\s*)?(\d+(?:\.\d{1,2})?)\s*(?:rooba|ruba|rupees?|rs\.?|₹|ரூபாய்)?""", RegexOption.IGNORE_CASE)

    fun parse(primary: String, alternatives: List<String> = emptyList()): ExpenseHabitCommand? {
        val candidates = (listOf(primary) + alternatives).map { it.trim() }.filter { it.isNotEmpty() }
        for (raw in candidates) {
            parseSingle(raw)?.let { return it }
        }
        return null
    }

    private fun parseSingle(raw: String): ExpenseHabitCommand? {
        val lower = raw.lowercase(Locale.ROOT)

        // 1. Totals query ("indha vaaram evlo selavu?", "today total expense").
        val isExpenseTotal = (lower.contains("selavu") || lower.contains("expense") || lower.contains("spent") || lower.contains("செலவு")) &&
            (lower.contains("evlo") || lower.contains("how much") || lower.contains("total") || lower.contains("எவ்வளவு") || lower.contains("மொத்தம்"))
        if (isExpenseTotal) {
            val weekly = lower.contains("vaaram") || lower.contains("week") || lower.contains("வாரம்")
            return ExpenseHabitCommand.QueryTotal(weekly = weekly)
        }

        // 2. Water intake habit check-in.
        if (lower.contains("water kudichen") || lower.contains("drank water") ||
            lower.contains("had water") || lower.contains("thanni kudichen") ||
            lower.contains("தண்ணி குடிச்சேன்") || lower.contains("தண்ணீர் குடித்தேன்")
        ) {
            return ExpenseHabitCommand.AddWater(1)
        }

        // 3. Study hour check-in.
        if (lower.contains("studied") || lower.contains("padichen") || lower.contains("படிச்சேன்")) {
            val num = Regex("""(\d+(?:\.\d+)?)""").find(lower)?.groupValues?.getOrNull(1)?.toFloatOrNull() ?: 1f
            return ExpenseHabitCommand.AddStudyHours(num.coerceIn(0.5f, 12f))
        }

        // 4. Add expense ("tea-ku 20 rooba selavu", "spent 150 on food").
        val hasExpenseWord = lower.contains("selavu") || lower.contains("spent") ||
            lower.contains("rooba") || lower.contains("ruba") || lower.contains("rupee") ||
            lower.contains("rs ") || lower.contains("₹") || lower.contains("செலவு") || lower.contains("ரூபாய்")
        if (!hasExpenseWord) return null

        val amount = AMOUNT_REGEX.findAll(lower)
            .mapNotNull { it.groupValues[1].toDoubleOrNull() }
            .firstOrNull { it in 1.0..1_000_000.0 } ?: return null

        val category = when {
            lower.contains("tea") || lower.contains("coffee") || lower.contains("டீ") || lower.contains("காபி") -> "Tea/Snacks"
            lower.contains("food") || lower.contains("lunch") || lower.contains("dinner") || lower.contains("breakfast") || lower.contains("biryani") || lower.contains("சாப்பாடு") -> "Food"
            lower.contains("petrol") || lower.contains("diesel") || lower.contains("fuel") || lower.contains("பெட்ரோல்") -> "Fuel"
            lower.contains("auto") || lower.contains("bus") || lower.contains("cab") || lower.contains("train") || lower.contains("uber") || lower.contains("ஆட்டோ") -> "Travel"
            lower.contains("recharge") || lower.contains("bill") || lower.contains("rent") || lower.contains("wifi") -> "Bills"
            lower.contains("grocery") || lower.contains("groceries") || lower.contains("veg") || lower.contains("milk") -> "Groceries"
            lower.contains("book") || lower.contains("print") || lower.contains("xerox") || lower.contains("lab") -> "Study"
            else -> "General"
        }

        val cleanNote = raw
            .replace(Regex("""(?:selavu|spent|rooba|ruba|rupees?|rs\.?|₹|செலவு|ரூபாய்)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\b\d+(?:\.\d{1,2})?\b"""), "")
            .replace(Regex("""\b(?:on|for|ku|-ku)\b""", RegexOption.IGNORE_CASE), "")
            .trim(' ', '-', ',', '.', ':', '!')
            .ifBlank { category }

        return ExpenseHabitCommand.AddExpense(
            amount = amount,
            category = category,
            note = cleanNote
        )
    }

    fun formatAddedReply(cmd: ExpenseHabitCommand.AddExpense, language: SpeechLanguage): String {
        val amt = if (cmd.amount % 1.0 == 0.0) cmd.amount.toInt().toString() else String.format(Locale.US, "%.2f", cmd.amount)
        return when (language) {
            SpeechLanguage.TAMIL_IN -> "சரி பங்கு, ${cmd.note}-க்கு ₹$amt செலவு சேவ் பண்ணிட்டேன்!"
            SpeechLanguage.TANGLISH -> "Done pangu, ${cmd.note}-ku ₹$amt selavu save pannitten!"
            SpeechLanguage.ENGLISH_IN -> "Saved ₹$amt under ${cmd.category} (${cmd.note})."
        }
    }

    fun formatTotalReply(total: Double, weekly: Boolean, language: SpeechLanguage): String {
        val amt = if (total % 1.0 == 0.0) total.toInt().toString() else String.format(Locale.US, "%.2f", total)
        return when (language) {
            SpeechLanguage.TAMIL_IN ->
                if (weekly) "இந்த வாரம் மொத்த செலவு ₹$amt பங்கு." else "இன்னைக்கு மொத்த செலவு ₹$amt பங்கு."
            SpeechLanguage.TANGLISH ->
                if (weekly) "Indha vaaram total selavu ₹$amt pangu." else "Innaiku total selavu ₹$amt pangu."
            SpeechLanguage.ENGLISH_IN ->
                if (weekly) "Your total expense this week is ₹$amt." else "Your total expense today is ₹$amt."
        }
    }
}
