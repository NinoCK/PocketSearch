package com.bestassistant.skills.calendar

import com.bestassistant.calendar.CalendarEvent
import com.bestassistant.commands.Command
import com.bestassistant.commands.match.CalendarMatchers
import com.bestassistant.commands.route.Matcher
import com.bestassistant.integration.Step
import com.bestassistant.skills.Kind
import com.bestassistant.skills.Requirement
import com.bestassistant.skills.Skill
import com.bestassistant.skills.SkillHost
import com.bestassistant.skills.list
import com.bestassistant.skills.shortDate
import com.fastsearch.R
import com.fastsearch.assist.AgendaUi
import com.fastsearch.data.Contact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit

/** "What's on my calendar today", "what do I have next week": the events on the phone's calendars. */
class AgendaSkill(private val host: SkillHost) : Skill<Command.Agenda> {

    override val id = "agenda"
    override val type = Command.Agenda::class

    /** "calendar" also finds [Command.NextEvent] and [Command.AddEvent]. */
    override val matchers: List<Matcher> = listOf(CalendarMatchers.calendar)
    override val kind = Kind.INFORMATION

    override fun needs(c: Command.Agenda): Set<Requirement> = setOf(Requirement.CALENDAR_READ)

    // Shown on its card: nothing to run.
    override fun plan(c: Command.Agenda, contact: Contact?): Step = Step.Done(null)

    // Answered once the events have been read.
    override fun reply(c: Command.Agenda, contact: Contact?): String? = null

    override suspend fun answer(c: Command.Agenda): String? = fromLoaded(c, load(c, host.sources.canReadCalendar()))

    /** The events [c] asks about; [granted]: calendar access is allowed. */
    suspend fun load(c: Command.Agenda, granted: Boolean): AgendaUi =
        if (!granted) AgendaUi.NeedsAccess else AgendaUi.Ready(c, withContext(Dispatchers.IO) { host.sources.events(c.from, c.days) })

    /** What is said for what the card shows; null while it's loading. */
    fun fromLoaded(c: Command.Agenda, agenda: AgendaUi): String? = when (agenda) {
        is AgendaUi.Ready -> if (agenda.command != c) null else spoken(c, agenda.events, LocalDate.now())
        // Just allowed: the events are on their way.
        AgendaUi.NeedsAccess -> if (host.sources.canReadCalendar()) null else host.texts.get(R.string.say_calendar_access)
    }

    /** "Today you have 2 events: Dentist at 10:00 and Lunch with Alex at 13:00." */
    fun spoken(c: Command.Agenda, events: List<CalendarEvent>, today: LocalDate): String {
        val texts = host.texts
        val span = span(c, today)
        if (events.isEmpty()) return texts.get(R.string.say_agenda_empty, span)
        val manyDays = c.days > 1
        val items = events.take(MAX_EVENTS).map { event ->
            val day = if (manyDays) day(event.day, today) + ", " else ""
            day + if (event.allDay) texts.get(R.string.say_event_all_day, event.title) else texts.get(R.string.say_event_at, event.title, texts.clock(event.start!!.hour, event.start.minute))
        }
        val more = (events.size - MAX_EVENTS).takeIf { it > 0 }?.let { texts.get(R.string.say_agenda_more, it) }
        val count = texts.plural(R.plurals.say_events, events.size, events.size)
        return listOfNotNull(texts.get(R.string.say_agenda, span.replaceFirstChar { it.titlecase(texts.locale) }, count, texts.list(items)), more).joinToString(" ")
    }

    /** "today", "tomorrow", "on Friday", "this week", "on 3 March". */
    private fun span(c: Command.Agenda, today: LocalDate): String = when {
        c.days == 1 -> day(c.from, today)
        c.from.dayOfWeek == DayOfWeek.SATURDAY && c.days == 2 -> host.texts.get(R.string.agenda_weekend)
        c.from == today && c.days == COMING_DAYS -> host.texts.get(R.string.agenda_coming_days)
        c.from == today -> host.texts.get(R.string.agenda_this_week)
        else -> host.texts.get(R.string.agenda_next_week)
    }

    private fun day(date: LocalDate, today: LocalDate): String {
        val texts = host.texts
        val days = ChronoUnit.DAYS.between(today, date)
        return when {
            days == 0L -> texts.get(R.string.day_today)
            days == 1L -> texts.get(R.string.day_tomorrow)
            days == -1L -> texts.get(R.string.day_yesterday)
            days in 2..6 -> texts.get(R.string.day_on, date.dayOfWeek.getDisplayName(TextStyle.FULL, texts.locale))
            else -> texts.get(R.string.day_on, texts.shortDate(date, today))
        }
    }

    private companion object {
        const val MAX_EVENTS = 8

        /** "The next few days" (see CommandParser). */
        const val COMING_DAYS = 3
    }
}
