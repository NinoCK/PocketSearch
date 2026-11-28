package com.bestassistant.skills.calendar

import com.bestassistant.calendar.CalendarEvent
import com.bestassistant.commands.Command
import com.bestassistant.commands.route.Matcher
import com.bestassistant.integration.Step
import com.bestassistant.skills.Kind
import com.bestassistant.skills.Requirement
import com.bestassistant.skills.Skill
import com.bestassistant.skills.SkillHost
import com.bestassistant.skills.moment
import com.fastsearch.R
import com.fastsearch.assist.AgendaUi
import com.fastsearch.data.Contact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDateTime

/** "What's my next meeting": the next event on the phone's calendars, when and where. */
class NextEventSkill(private val host: SkillHost) : Skill<Command.NextEvent> {

    override val id = "nextEvent"
    override val type = Command.NextEvent::class

    // Found by "calendar", which [AgendaSkill] names.
    override val matchers: List<Matcher> = emptyList()
    override val kind = Kind.INFORMATION

    override fun needs(c: Command.NextEvent): Set<Requirement> = setOf(Requirement.CALENDAR_READ)

    // Shown on its card: nothing to run.
    override fun plan(c: Command.NextEvent, contact: Contact?): Step = Step.Done(null)

    // Answered once the calendar has been read.
    override fun reply(c: Command.NextEvent, contact: Contact?): String? = null

    override suspend fun answer(c: Command.NextEvent): String? = fromLoaded(load(host.sources.canReadCalendar()))

    /** The next event, if any; [granted]: calendar access is allowed. */
    suspend fun load(granted: Boolean): AgendaUi =
        if (!granted) AgendaUi.NeedsAccess else AgendaUi.Ready(Command.NextEvent, listOfNotNull(withContext(Dispatchers.IO) { host.sources.nextEvent() }))

    /** What is said for what the card shows; null while it's loading. */
    fun fromLoaded(agenda: AgendaUi): String? = when (agenda) {
        is AgendaUi.Ready -> if (agenda.command != Command.NextEvent) null else spoken(agenda.events.firstOrNull(), LocalDateTime.now())
        // Just allowed: the event is on its way.
        AgendaUi.NeedsAccess -> if (host.sources.canReadCalendar()) null else host.texts.get(R.string.say_calendar_access)
    }

    /** "Your next event is Dentist, tomorrow at 15:00, at Smile Clinic." */
    fun spoken(event: CalendarEvent?, now: LocalDateTime): String {
        val texts = host.texts
        val start = event?.start ?: return texts.get(R.string.say_next_event_none)
        val whenText = texts.moment(start, now)
        return if (event.location != null) {
            texts.get(R.string.say_next_event_at, event.title, whenText, event.location)
        } else {
            texts.get(R.string.say_next_event, event.title, whenText)
        }
    }
}
