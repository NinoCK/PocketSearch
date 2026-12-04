package com.bestassistant.commands.match

import com.bestassistant.commands.Command
import com.bestassistant.commands.Dates
import com.bestassistant.commands.EventTime
import com.bestassistant.commands.ReminderTime
import com.bestassistant.commands.ReminderTimes
import com.bestassistant.commands.Spoken
import com.bestassistant.commands.match.WhenWords.whenParts
import com.bestassistant.commands.match.Words.normalize
import com.bestassistant.commands.match.Words.words
import com.bestassistant.commands.route.Matcher
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

/** Reading the calendar ("what's on my calendar tomorrow") and adding to it ("add dentist tomorrow at 3"). */
object CalendarMatchers {

    val calendar: Matcher = Matcher("calendar") { calendar(it.text, it.now) }

    private val agendaAsk = Regex(
        "^(?:what(?:'s| is) (?:on )?|show(?: me)? |read(?: me)? |check |tell me |list |what does |how does |how's |how is )?" +
            "(?:my |the )(?:calendar|schedule|agenda|diary)(?: (?:look|looks) like)?(?: (?:for|on|like))?(?: (.+))?$",
    )
    private val agendaQuestion = Regex(
        "^(?:what (?:do|did) i have to do|what (?:do|did) i have|what have i got|what(?:'s| is) (?:on|happening|going on|planned)|what am i doing|what are my plans|what plans do i have|" +
            "do i have (?:anything|any plans|plans)|is there anything|have i got anything|am i (?:free|busy|available))" +
            "(?: (?:on|planned|scheduled|booked|going on))?(?: (.+?))?(?: on my calendar| in my calendar)?$",
    )
    private val agendaMeetings = Regex(
        "^(?:(?:do i have|have i got|are there|is there) (?:any |an? )?|any |(?:what|which) )(?:meetings?|events?|appointments?|plans)" +
            "(?: (?:do i have|have i got|are there))?(?: (?:on|planned|scheduled))?(?: (.+?))?(?: on my calendar)?$",
    )
    private val dayLooks = Regex("^(?:what does|how does|how's|how is) (?:my day|(.+?)) (?:look|looks|looking)(?: like)?$")
    private val myDay = Regex(
        "^what(?:'s| is) my (day|week) (?:look(?:ing)? )?like$|^(?:how|what) does my (day|week) look(?: like)?$|^how(?:'s| is) my (day|week)(?: looking)?$",
    )
    private val nextEvent = Regex(
        "^(?:(?:what(?:'s| is)|what time(?:'s| is)|when(?:'s| is)|where(?:'s| is)|tell me|show me|read me)(?: my| the)? )?next " +
            "(?:meeting|event|appointment|calendar event|thing on my calendar)$|^what(?:'s| is) next on my (?:calendar|schedule|agenda)$|" +
            "^what do i have next$",
    )

    private val eventLead = Regex(
        "^(?:(add|put|schedule|pencil in|block out|block)|(create|make|set up|set|new|plan|book|organise|organize|arrange))" +
            "(?: (?:a|an|the|my))?(?: new)?(?: (calendar event|calendar entry|event|appointment|meeting|entry))?" +
            "(?: (?:called|named|titled|about|with the title))?(?: (.+))?$",
    )
    private val calendarMention = Regex("(?:^| )(?:to|in|on|into|onto|for) (?:my |the )?(?:calendar|diary|agenda|schedule)(?: |$)")
    private val titleFillers = setOf("a", "an", "the", "my", "to", "for", "about", "called", "named", "on", "at", "and", "in", "from")

    private fun calendar(text: String, now: LocalDateTime): Command? {
        val today = now.toLocalDate()
        if (nextEvent.matches(text)) return Command.NextEvent
        agendaAsk.matchEntire(text)?.let { m -> return agenda(m.groupValues[1], today, required = false) }
        agendaMeetings.matchEntire(text)?.let { m -> return agenda(m.groupValues[1], today, required = false) }
        agendaQuestion.matchEntire(text)?.let { m -> return agenda(m.groupValues[1], today, required = true) }
        myDay.matchEntire(text)?.let { m -> return agenda(if ("week" in m.groupValues) "this week" else "today", today, required = false) }
        dayLooks.matchEntire(text)?.let { m -> return agenda(m.groupValues[1], today, required = m.groupValues[1].isNotEmpty()) }
        if (text in setOf("my calendar", "my schedule", "my agenda", "my day")) return Command.Agenda(today)
        return addEvent(text, now)
    }

    /** What days "today", "tomorrow", "on friday", "this week" are; null when [spec] says no day (and one is [required]). */
    private fun agenda(rawSpec: String, today: LocalDate, required: Boolean): Command.Agenda? {
        val spec = rawSpec.trim().removePrefix("for ").removePrefix("on ").removePrefix("like ").trim()
        if (spec.isEmpty()) return if (required) null else Command.Agenda(today)
        val untilSunday = DayOfWeek.SUNDAY.value - today.dayOfWeek.value + 1
        return when (spec) {
            "today", "this morning", "this afternoon", "this evening", "tonight", "now", "right now" -> Command.Agenda(today)
            "this week", "the week", "the rest of the week", "the rest of this week", "this week so far" -> Command.Agenda(today, untilSunday)
            "next week" -> Command.Agenda(today.plusDays(untilSunday.toLong()), 7)
            "this weekend", "the weekend", "weekend" -> when (today.dayOfWeek) {
                DayOfWeek.SATURDAY -> Command.Agenda(today, 2)
                DayOfWeek.SUNDAY -> Command.Agenda(today, 1)
                else -> Command.Agenda(today.with(java.time.temporal.TemporalAdjusters.next(DayOfWeek.SATURDAY)), 2)
            }
            "the next few days", "next few days", "the coming days" -> Command.Agenda(today, 3)
            else -> {
                val day = Dates.named(spec, today)?.resolve(today) ?: return null
                if (day.isBefore(today.minusDays(1))) null else Command.Agenda(day)
            }
        }
    }

    /** "add dentist tomorrow at 3", "schedule lunch with mom on friday at 1", "create an event". */
    private fun addEvent(text: String, now: LocalDateTime): Command.AddEvent? {
        val m = eventLead.matchEntire(text) ?: return null
        // "add" and "schedule" with a time are events; "put the heating on at 6" is the house's.
        val plainVerb = m.groupValues[1] in setOf("add", "schedule", "pencil in")
        val kind = m.groupValues[3]
        var rest = " ${m.groupValues[4]} "
        val mentioned = calendarMention.containsMatchIn(rest) || kind.startsWith("calendar")
        rest = rest.replace(calendarMention, " ")
        val words = words(rest).toMutableList()
        val minutes = cutDuration(words)
        val time = eventTime(words, now)
        // "create", "make" and "book" need to say it's an event: "book a table for 4 at 8" isn't one, "book a dentist appointment" is.
        val isEvent = time != null && words.any { it == "appointment" || it == "meeting" }
        if (!plainVerb && kind.isEmpty() && !mentioned && !isEvent) return null
        if (plainVerb && !mentioned && time == null && kind.isEmpty()) return null
        while (words.isNotEmpty() && words.first() in titleFillers) words.removeAt(0)
        while (words.isNotEmpty() && words.last() in titleFillers) words.removeAt(words.lastIndex)
        // A meeting or appointment is part of what it's called: "meeting with alex".
        if (kind == "meeting" || kind == "appointment") words.add(0, kind)
        val title = words.joinToString(" ").replaceFirstChar { it.titlecase(Locale.ROOT) }.takeIf { it.isNotEmpty() }
        return Command.AddEvent(title, time, minutes)
    }

    /** "for an hour", "for 30 minutes": how long the event lasts, removed from [words]. */
    private fun cutDuration(words: MutableList<String>): Int? {
        for (i in words.indices) {
            if (words[i] != "for") continue
            for (end in minOf(words.size, i + 6) downTo i + 2) {
                val seconds = Spoken.duration(words.subList(i + 1, end).joinToString(" ")) ?: continue
                repeat(end - i) { words.removeAt(i) }
                return (seconds / 60).coerceIn(1, MAX_EVENT_MINUTES)
            }
        }
        return null
    }

    /** When an event is: a time on a day, or (with only a day) the whole day. */
    private fun eventTime(words: MutableList<String>, now: LocalDateTime): EventTime? {
        val parts = whenParts(words, now)
        if (parts.after == null && parts.clock == null && parts.part == null) return parts.day?.let { EventTime.AllDay(it) }
        return when (val at = ReminderTimes.build(now, parts.after, parts.day, parts.clock, parts.part)) {
            is ReminderTime.At -> EventTime.At(at.date, at.hour, at.minute)
            is ReminderTime.After -> now.plusSeconds(at.seconds.toLong()).let { EventTime.At(it.toLocalDate(), it.hour, it.minute) }
            null -> null
        }
    }

    /** The answer to "When is it?": "tomorrow at 3", "on friday", "at 5". */
    fun eventTime(answer: String, now: LocalDateTime = LocalDateTime.now()): EventTime? {
        val text = normalize(answer)
        Spoken.clock(text.removePrefix("at "))?.let { clock ->
            val at = ReminderTimes.build(now, null, null, clock, null) as? ReminderTime.At ?: return null
            return EventTime.At(at.date, at.hour, at.minute)
        }
        return eventTime(words(text).toMutableList(), now)
    }

    private const val MAX_EVENT_MINUTES = 24 * 60
}
