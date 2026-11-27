package com.bestassistant.skills.calendar

import com.bestassistant.commands.Command
import com.bestassistant.commands.CommandParser
import com.bestassistant.commands.EventTime
import com.bestassistant.commands.route.Matcher
import com.bestassistant.integration.Step
import com.bestassistant.skills.Kind
import com.bestassistant.skills.Requirement
import com.bestassistant.skills.Skill
import com.bestassistant.skills.SkillHost
import com.bestassistant.skills.isCancel
import com.fastsearch.R
import com.fastsearch.data.Contact
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * "Add dentist tomorrow at 3": an event on the user's main calendar, after asking what's missing
 * ("What shall I call the event?", "When is it?"). Without calendar access, the calendar app's own
 * new-event screen opens filled in.
 */
class AddEventSkill(private val host: SkillHost) : Skill<Command.AddEvent> {

    override val id = "addEvent"
    override val type = Command.AddEvent::class

    // Found by "calendar", which [AgendaSkill] names.
    override val matchers: List<Matcher> = emptyList()
    override val kind = Kind.ACTION

    override fun needs(c: Command.AddEvent): Set<Requirement> = setOf(Requirement.CALENDAR_READ, Requirement.CALENDAR_WRITE)

    override fun plan(c: Command.AddEvent, contact: Contact?): Step = add(c)

    // Said by [plan], which knows what it added.
    override fun reply(c: Command.AddEvent, contact: Contact?): String? = null

    private fun add(command: Command.AddEvent): Step {
        val texts = host.texts
        val title = command.title ?: return Step.Ask(texts.get(R.string.ask_event_what)) { answer ->
            when {
                isCancel(answer, texts.locale) -> cancelled()
                else -> add(command.copy(title = answer.trim().replaceFirstChar { it.titlecase(texts.locale) }))
            }
        }
        val time = command.time ?: return Step.Ask(texts.get(R.string.ask_event_when)) { answer ->
            val at = CommandParser.eventTime(answer)
            when {
                at != null -> add(command.copy(time = at))
                isCancel(answer, texts.locale) -> cancelled()
                // A new request instead of an answer.
                CommandParser.parse(answer) != null -> null
                else -> Step.Failed(texts.get(R.string.error_event_time))
            }
        }
        val minutes = command.minutes ?: DEFAULT_EVENT_MINUTES
        val start = (time as? EventTime.At)?.let { it.date.atTime(it.hour, it.minute) }
        val day = (time as? EventTime.AllDay)?.date
        val whenText = eventWhen(time, LocalDateTime.now())
        val calendar = host.calendar
        if (!calendar.canWrite()) {
            return Step.Launch(listOf(calendar.insertIntent(title, start, day, minutes)), spoken = texts.get(R.string.say_event_editor, title, whenText))
        }
        calendar.add(title, start, day, minutes)
            ?: return Step.Launch(listOf(calendar.insertIntent(title, start, day, minutes)), spoken = texts.get(R.string.say_event_editor, title, whenText))
        return Step.Done(texts.get(R.string.done_event, title), spoken = texts.get(R.string.say_event_added, title, whenText))
    }

    private fun cancelled(): Step = host.texts.get(R.string.say_event_cancelled).let { Step.Done(it, spoken = it) }

    /** "tomorrow at 15:00", "on Friday", "on 3 March at 10:00". */
    fun eventWhen(time: EventTime, now: LocalDateTime): String {
        val texts = host.texts
        val weekdays by lazy { texts.array(R.array.reminder_weekdays) }
        return when (time) {
            is EventTime.At -> {
                val at = time.date.atTime(time.hour, time.minute)
                val clock = host.phoneClock(at.hour, at.minute)
                val days = ChronoUnit.DAYS.between(now.toLocalDate(), at.toLocalDate())
                when {
                    days == 0L -> texts.get(R.string.reminder_when_today, clock)
                    days == 1L -> texts.get(R.string.reminder_when_tomorrow, clock)
                    days in 2..6 -> texts.get(R.string.reminder_when_day, weekdays[at.dayOfWeek.value - 1], clock)
                    else -> texts.get(R.string.reminder_when_date, at.format(DateTimeFormatter.ofPattern("d MMMM", texts.locale)), clock)
                }
            }
            is EventTime.AllDay -> {
                val days = ChronoUnit.DAYS.between(now.toLocalDate(), time.date)
                when {
                    days == 0L -> texts.get(R.string.day_today)
                    days == 1L -> texts.get(R.string.day_tomorrow)
                    days in 2..6 -> texts.get(R.string.day_on, weekdays[time.date.dayOfWeek.value - 1])
                    else -> texts.get(R.string.day_on, time.date.format(DateTimeFormatter.ofPattern("d MMMM", texts.locale)))
                }
            }
        }
    }

    private companion object {
        /** How long an event lasts when the user didn't say. */
        const val DEFAULT_EVENT_MINUTES = 60
    }
}
