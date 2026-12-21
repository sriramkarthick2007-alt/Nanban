package com.example.voice

import com.example.data.ExpenseHabitCommand
import com.example.data.ExpenseHabitParser
import com.example.data.SpeechLanguage
import com.example.data.VaultNotesCommand
import com.example.data.VaultNotesParser
import java.util.Locale

/**
 * Splits compound utterances into sequential local commands (e.g.,
 * "light off pannu and 10 nimishathula timer vai and note pottuko: sleep early").
 * Also detects Daily Brief requests and generates smart contextual follow-up chips.
 */
sealed interface CompoundStep {
    data class WiZ(val command: WiZCommand) : CompoundStep
    data class DailyTool(val command: DailyToolCommand) : CompoundStep
    data class Vault(val command: VaultNotesCommand) : CompoundStep
    data class ExpenseHabit(val command: ExpenseHabitCommand) : CompoundStep
    data class Music(val command: MusicFunCommand) : CompoundStep
    data class Torch(val target: String) : CompoundStep
}

object CompoundCommandParser {

    private val CONNECTOR_REGEX = Regex(
        """\s+(?:and|then|apram|appuram|approm|athoda|adhoda|மற்றும்|அப்புறம்|அதோட)\s+|;\s*|\s*&\s*""",
        RegexOption.IGNORE_CASE
    )

    private val DAILY_BRIEF_PHRASES = listOf(
        "daily brief",
        "morning brief",
        "today brief",
        "today's brief",
        "todays brief",
        "good morning",
        "kaalai vanakkam",
        "kalai vanakkam",
        "காலை வணக்கம்",
        "டெய்லி பிரீஃப்",
        "தினசரி சுருக்கம்",
        "my day",
        "morning update",
        "daily update"
    )

    fun isDailyBriefTrigger(primaryText: String, alternatives: List<String> = emptyList()): Boolean {
        val candidates = (listOf(primaryText) + alternatives).map { it.trim().lowercase(Locale.ROOT) }
        return candidates.any { text ->
            if (text.isEmpty()) return@any false
            DAILY_BRIEF_PHRASES.any { phrase -> text.contains(phrase) }
        }
    }

    /**
     * Parses compound commands ONLY when the input splits into >= 2 clauses AND at least 2 clauses
     * match a known safe local action. Returns null for single commands or normal conversation.
     */
    fun parseCompoundSteps(
        rawText: String,
        parseTorch: (String) -> String?
    ): List<CompoundStep>? {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return null

        val primarySplit = CONNECTOR_REGEX.split(trimmed)
            .map { it.trim().trimEnd('.', ',') }
            .filter { it.isNotEmpty() }

        val segments = when {
            primarySplit.size >= 2 -> primarySplit
            trimmed.contains(',') -> trimmed.split(',')
                .map { it.trim().trimEnd('.') }
                .filter { it.isNotEmpty() }
            else -> return null
        }
        if (segments.size < 2) return null

        val steps = mutableListOf<CompoundStep>()
        for (segment in segments) {
            val step = parseSingleClause(segment, parseTorch) ?: continue
            steps.add(step)
        }
        return if (steps.size >= 2) steps else null
    }

    private fun parseSingleClause(
        clause: String,
        parseTorch: (String) -> String?
    ): CompoundStep? {
        // Check notes/memory first so "note pottuko: light off" keeps text verbatim.
        VaultNotesParser.parse(clause)?.let { cmd ->
            if (cmd is VaultNotesCommand.SaveNote || cmd is VaultNotesCommand.SaveMemory) {
                return CompoundStep.Vault(cmd)
            }
        }
        ExpenseHabitParser.parse(clause)?.let { cmd ->
            return CompoundStep.ExpenseHabit(cmd)
        }
        DailyToolsParser.parse(clause)?.let { cmd ->
            if (cmd !is DailyToolCommand.GoodMorning && cmd !is DailyToolCommand.GoodNight) {
                return CompoundStep.DailyTool(cmd)
            }
        }
        parseTorch(clause)?.let { target ->
            return CompoundStep.Torch(target)
        }
        WiZCommandParser.parse(clause)?.let { cmd ->
            return CompoundStep.WiZ(cmd)
        }
        MusicFunParser.parse(clause)?.let { cmd ->
            return CompoundStep.Music(cmd)
        }
        return null
    }

    /**
     * Generates 1–2 concise contextual follow-up suggestion chips displayed below Gemini cards.
     */
    fun generateFollowUpSuggestions(
        userPrompt: String,
        reply: String,
        language: SpeechLanguage
    ): List<String> {
        val combined = "$userPrompt $reply".lowercase(Locale.ROOT)
        return when {
            combined.contains("weather") || combined.contains("rain") || combined.contains("mazhai") || combined.contains("°c") -> {
                when (language) {
                    SpeechLanguage.TAMIL_IN -> listOf("இப்போ மழை வருமா?", "வெளிய போலாமா?")
                    SpeechLanguage.TANGLISH -> listOf("Rain chance evlo?", "Tomorrow forecast sollu")
                    SpeechLanguage.ENGLISH_IN -> listOf("Any rain chance today?", "What should I carry?")
                }
            }
            combined.contains("ohm") || combined.contains("volt") || combined.contains("db") ||
                combined.contains("frequency") || combined.contains("circuit") || combined.contains("resistor") ||
                combined.contains("exam") || combined.contains("study") -> {
                when (language) {
                    SpeechLanguage.TAMIL_IN -> listOf("இன்னொரு example கொடு", "சுருக்கமா சொல்லு")
                    SpeechLanguage.TANGLISH -> listOf("Innoru example sollu", "Simple-ah explain pannu")
                    SpeechLanguage.ENGLISH_IN -> listOf("Give an example", "Explain simpler")
                }
            }
            combined.contains("₹") || combined.contains("expense") || combined.contains("selavu") || combined.contains("spent") -> {
                when (language) {
                    SpeechLanguage.TAMIL_IN -> listOf("இந்த வாரம் செலவு எவ்வளவு?", "இன்னைக்கு summary")
                    SpeechLanguage.TANGLISH -> listOf("This week total evlo?", "Save pannanum, tip sollu")
                    SpeechLanguage.ENGLISH_IN -> listOf("This week's total?", "Saving tip")
                }
            }
            combined.contains("image") || combined.contains("photo") || combined.contains("picture") || combined.contains("text") -> {
                when (language) {
                    SpeechLanguage.TAMIL_IN -> listOf("தமிழ்ல மொழிபெயர்த்து சொல்லு", "முக்கிய பாயிண்ட்ஸ்")
                    SpeechLanguage.TANGLISH -> listOf("Bullet points-ah sollu", "Tamil-la translate pannu")
                    SpeechLanguage.ENGLISH_IN -> listOf("Summarize in 3 bullets", "Translate to Tamil")
                }
            }
            combined.contains("• ") || reply.length > 160 -> {
                when (language) {
                    SpeechLanguage.TAMIL_IN -> listOf("இன்னும் சுருக்கமா சொல்லு", "அடுத்த step என்ன?")
                    SpeechLanguage.TANGLISH -> listOf("Short-ah sollu", "Next step enna?")
                    SpeechLanguage.ENGLISH_IN -> listOf("Make it shorter", "What's the next step?")
                }
            }
            else -> {
                when (language) {
                    SpeechLanguage.TAMIL_IN -> listOf("விவரமா சொல்லு", "இன்னும் ஒரு ஐடியா")
                    SpeechLanguage.TANGLISH -> listOf("Detail-ah sollu", "Innoru idea kodu")
                    SpeechLanguage.ENGLISH_IN -> listOf("Tell me more", "Give 1 quick tip")
                }
            }
        }
    }
}
