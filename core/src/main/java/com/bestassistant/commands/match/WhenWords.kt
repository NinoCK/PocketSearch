package com.bestassistant.commands.match

import com.bestassistant.commands.Dates
import com.bestassistant.commands.DayPart
import com.bestassistant.commands.ReminderTimes
import com.bestassistant.commands.Spoken
import com.bestassistant.commands.match.Words.cut
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

/** The words that say when, shared by reminders and calendar events: "in 20 minutes", "tomorrow at 9", "on March 3rd". */
internal object WhenWords {

    private val weekdays = DayOfWeek.entries.associateBy { it.name.lowercase(Locale.ROOT) }
    private val dayParts = mapOf("morning" to DayPart.MORNING, "afternoon" to DayPart.AFTERNOON, "evening" to DayPart.EVENING, "night" to DayPart.NIGHT)
    private val partPhrases = listOf(
        "in the morning" to DayPart.MORNING, "this morning" to DayPart.MORNING, "in the afternoon" to DayPart.AFTERNOON,
        "this afternoon" to DayPart.AFTERNOON, "in the evening" to DayPart.EVENING, "this evening" to DayPart.EVENING,
        "tonight" to DayPart.EVENING, "at night" to DayPart.NIGHT,
    )

    private val manyDays = Regex("^(\\d+) (days?|weeks?)$")
    private val anAmount = Regex("^an? ")

    /** The pieces of a "when": [after] seconds from now, or a [day] with a [clock] time or a [part] of the day. */
    class WhenParts(val after: Int?, val day: LocalDate?, val clock: Spoken.ClockTime?, val part: DayPart?)

    /** Finds and removes the words that say when ("in 20 minutes", "tomorrow at 9", "on March 3rd"). */
    fun whenParts(words: MutableList<String>, now: LocalDateTime): WhenParts {
        val today = now.toLocalDate()
        var part: DayPart? = null
        var day: LocalDate? = null
        for ((phrase, value) in partPhrases) {
            if (words.cut(phrase) >= 0) {
                part = value
                if (phrase == "tonight") day = today
                break
            }
        }
        var after = relative(words)

        val dayWords = listOf("the day after tomorrow" to 2L, "day after tomorrow" to 2L, "tomorrow" to 1L, "today" to 0L, "next week" to 7L)
        for ((phrase, offset) in dayWords) {
            val at = words.cut(phrase)
            if (at < 0) continue
            // "next week on monday": the weekday says which day.
            if (phrase == "next week" && words.any { it in weekdays }) continue
            day = today.plusDays(offset)
            // "tomorrow morning"
            words.getOrNull(at)?.let { dayParts[it] }?.let { part = it; words.removeAt(at) }
            break
        }
        if (day == null) {
            for (i in words.indices) {
                val weekday = weekdays[words[i]] ?: continue
                val before = words.getOrNull(i - 1)
                day = ReminderTimes.next(today, weekday, thisWeek = before == "this")
                words.removeAt(i)
                words.getOrNull(i)?.let { dayParts[it] }?.let { part = it; words.removeAt(i) }
                if (before in setOf("on", "this", "next")) words.removeAt(i - 1)
                break
            }
        }
        // "on March 3rd", "the 3rd of March", "on Christmas Eve".
        if (day == null) day = Dates.cut(words, today)

        // "set a reminder for 10 minutes", before "for 10" can read as 10 o'clock.
        if (after == null && words.firstOrNull() == "for") {
            after = (words.size downTo 2).firstNotNullOfOrNull { end ->
                Spoken.duration(words.subList(1, end).joinToString(" "))?.also { repeat(end) { words.removeAt(0) } }
            }
        }
        val clock = if (after == null) clockIn(words) else null
        return WhenParts(after, day, clock, part)
    }

    /** "in 20 minutes", "in an hour and a half", "20 minutes from now", "in 3 days": seconds from now. */
    private fun relative(words: MutableList<String>): Int? {
        for (i in words.indices) {
            if (words[i] != "in") continue
            for (end in minOf(words.size, i + 7) downTo i + 2) {
                val span = words.subList(i + 1, end).joinToString(" ")
                val seconds = Spoken.duration(span) ?: days(span) ?: continue
                repeat(end - i) { words.removeAt(i) }
                return seconds
            }
        }
        val fromNow = words.cut("from now")
        if (fromNow > 0) {
            for (start in maxOf(0, fromNow - 6) until fromNow) {
                val seconds = Spoken.duration(words.subList(start, fromNow).joinToString(" ")) ?: continue
                repeat(fromNow - start) { words.removeAt(start) }
                return seconds
            }
        }
        return null
    }

    private fun days(span: String): Int? {
        val m = manyDays.matchEntire(Spoken.digitize(span).replace(anAmount, "1 ")) ?: return null
        val count = m.groupValues[1].toInt().takeIf { it in 1..MAX_REMINDER_DAYS } ?: return null
        return count * (if (m.groupValues[2].startsWith("week")) 7 else 1) * SECONDS_PER_DAY
    }

    /**
     * "at 5", "at 7:30 pm", "5pm", "for noon": the time of day, removed from [words]. "At" comes
     * first, so "book a table for 4 at 8" is at 8.
     */
    fun clockIn(words: MutableList<String>): Spoken.ClockTime? {
        val passes = listOf(setOf("at", "by", "around"), null, setOf("for"))
        for (prepositions in passes) {
            for (i in words.indices) {
                val preposition = prepositions != null
                if (preposition && words[i] !in prepositions!!) continue
                val start = if (preposition) i + 1 else i
                for (end in minOf(words.size, start + 5) downTo start + 1) {
                    val span = words.subList(start, end).joinToString(" ")
                    // Without "at", only times that can't be anything else: "5pm", "17:30", "noon".
                    if (!preposition && !explicitTime.containsMatchIn(span)) continue
                    val time = Spoken.clock(span) ?: continue
                    repeat(end - i) { words.removeAt(i) }
                    return time
                }
            }
        }
        return null
    }

    private val explicitTime = Regex("\\d[:.]\\d|\\d ?[ap]\\.?m|^noon$|^midnight$|o'?clock")

    private const val SECONDS_PER_DAY = 24 * 3600
    private const val MAX_REMINDER_DAYS = 365
}
