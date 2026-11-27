package com.bestassistant.skills.calendar

import com.bestassistant.calendar.CalendarEvent
import com.bestassistant.commands.Command
import com.bestassistant.commands.EventTime
import com.bestassistant.commands.route.CommandRouter
import com.bestassistant.commands.route.MatcherOrder
import com.bestassistant.commands.route.Utterance
import com.bestassistant.integration.Step
import com.bestassistant.integrations.homeassistant.HomeAssistantIntegration
import com.bestassistant.integrations.homeassistant.HomeRequests
import com.bestassistant.skills.FakeHost
import com.fastsearch.assist.AgendaUi
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

/** The calendar: what finds it, what PocketSearch says, and what it asks before adding an event. */
class CalendarSkillsTest {

    /** Saturday 17 Oct 2026, 08:15 in the morning. */
    private val morning = LocalDateTime.of(2026, 10, 17, 8, 15)
    private val today = morning.toLocalDate()
    private val host = FakeHost()
    private val agenda = AgendaSkill(host)
    private val next = NextEventSkill(host)
    private val add = AddEventSkill(host)
    private lateinit var locale: Locale

    private val router = CommandRouter(MatcherOrder.installed(listOf(HomeAssistantIntegration.ID to HomeRequests)))

    private fun parse(text: String, now: LocalDateTime = morning) = router.parse(text, now)

    private fun event(title: String, day: LocalDate, hour: Int? = null, minute: Int = 0, location: String? = null) = CalendarEvent(
        title = title,
        start = hour?.let { day.atTime(it, minute) },
        end = hour?.let { day.atTime(it + 1, minute) },
        day = day,
        days = 1,
        location = location,
    )

    @Before
    fun setUp() {
        locale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        Locale.setDefault(locale)
    }

    @Test
    fun phrases() {
        assertEquals(Command.Agenda(today), parse("what's on my calendar today"))
        assertEquals(Command.Agenda(today), parse("what's on my calendar"))
        assertEquals(Command.Agenda(today.plusDays(1)), parse("what do I have tomorrow"))
        assertEquals(Command.Agenda(LocalDate.of(2026, 10, 23)), parse("what's on my schedule for friday"))
        assertEquals(Command.Agenda(LocalDate.of(2026, 10, 23)), parse("do i have anything on friday"))
        assertEquals(Command.Agenda(today), parse("what does my day look like"))
        assertEquals(Command.Agenda(today), parse("do I have any meetings today"))
        assertEquals(Command.Agenda(today, 2), parse("what's on my calendar this weekend"))
        assertEquals(Command.Agenda(LocalDate.of(2026, 10, 19), 7), parse("what's on my calendar next week"))
        assertEquals(Command.Agenda(LocalDate.of(2026, 10, 20), 6), parse("what's on my calendar this week", LocalDateTime.of(2026, 10, 20, 9, 0)))
        assertEquals(Command.NextEvent, parse("what's my next meeting"))
        assertEquals(Command.NextEvent, parse("when is my next appointment"))
        assertEquals(Command.AddEvent("Dentist", EventTime.At(today.plusDays(1), 15, 0)), parse("add dentist tomorrow at 3"))
        assertEquals(Command.AddEvent("Lunch with mom", EventTime.At(today, 13, 0), 90), parse("schedule lunch with mom at 1 for an hour and a half"))
        assertEquals(Command.AddEvent("Team lunch", EventTime.At(today.plusDays(1), 12, 0)), parse("create an event called team lunch tomorrow at noon"))
        assertEquals(Command.AddEvent(null, null), parse("create an event"))
        assertEquals(Command.AddEvent("Meeting", null), parse("schedule a meeting"))
        assertTrue(parse("book a table for 4 at 8") !is Command.AddEvent)
        assertTrue(parse("add milk to my shopping list") !is Command.AddEvent)
        assertTrue(parse("put the heating on at 6") !is Command.AddEvent)
    }

    @Test
    fun theSkillsNameTheirMatcher() {
        assertEquals(listOf("calendar"), agenda.matchers.map { it.id })
        assertEquals(emptyList<String>(), next.matchers.map { it.id })
        assertEquals(emptyList<String>(), add.matchers.map { it.id })
        val calendar = agenda.matchers.single()
        assertEquals(Command.NextEvent, calendar.match(Utterance("what's my next meeting", morning)))
        assertEquals(Command.AddEvent("Meeting", null), calendar.match(Utterance("schedule a meeting", morning)))
        assertEquals(Command.Agenda(today), calendar.match(Utterance("what's on my calendar", morning)))
    }

    @Test
    fun agendaReplies() {
        val day = Command.Agenda(today)
        assertEquals(
            "Today you have 2 events: Dentist at 10:00 and Lunch with Alex at 13:00.",
            agenda.spoken(day, listOf(event("Dentist", today, 10), event("Lunch with Alex", today, 13)), today),
        )
        assertEquals("Your calendar is clear today.", agenda.spoken(day, emptyList(), today))
        assertEquals("Your calendar is clear tomorrow.", agenda.spoken(Command.Agenda(today.plusDays(1)), emptyList(), today))
        assertEquals("Your calendar is clear on Friday.", agenda.spoken(Command.Agenda(LocalDate.of(2026, 10, 23)), emptyList(), today))
        assertEquals("Your calendar is clear on 3 November.", agenda.spoken(Command.Agenda(LocalDate.of(2026, 11, 3)), emptyList(), today))
        assertEquals(
            "This weekend you have 2 events: today, Market, all day and tomorrow, Brunch at 11:00.",
            agenda.spoken(Command.Agenda(today, 2), listOf(event("Market", today), event("Brunch", today.plusDays(1), 11)), today),
        )
        assertEquals(
            "Next week you have one event: on Wednesday, Review at 9:30.",
            agenda.spoken(Command.Agenda(LocalDate.of(2026, 10, 19), 7), listOf(event("Review", LocalDate.of(2026, 10, 21), 9, 30)), today),
        )
        assertEquals("Your calendar is clear in the next few days.", agenda.spoken(Command.Agenda(today, 3), emptyList(), today))
        assertEquals("Your calendar is clear this week.", agenda.spoken(Command.Agenda(today, 6), emptyList(), today))
        val ten = (1..10).map { event("Event $it", today, 8 + it) }
        val said = (1..8).map { "Event $it at ${8 + it}:00" }
        assertEquals(
            "Today you have 10 events: ${said.dropLast(1).joinToString(", ")} and ${said.last()}. And 2 more.",
            agenda.spoken(day, ten, today),
        )
        // The card still shows another day's events.
        assertNull(agenda.fromLoaded(day, AgendaUi.Ready(Command.Agenda(today.plusDays(1)), emptyList())))
    }

    @Test
    fun nextEventReplies() {
        val tomorrow = today.plusDays(1)
        assertEquals(
            "Your next event is Dentist, tomorrow at 15:00, at Smile Clinic.",
            next.spoken(event("Dentist", tomorrow, 15, location = "Smile Clinic"), morning),
        )
        assertEquals("Your next event is Dentist, tomorrow at 15:00.", next.spoken(event("Dentist", tomorrow, 15), morning))
        assertEquals("Your next event is Review, on Monday at 10:00.", next.spoken(event("Review", LocalDate.of(2026, 10, 19), 10), morning))
        assertEquals("Your next event is Trip, on 3 November at 7:00.", next.spoken(event("Trip", LocalDate.of(2026, 11, 3), 7), morning))
        assertEquals("Nothing else is on your calendar for the next month.", next.spoken(null, morning))
        // An all-day event has no time to say.
        assertEquals("Nothing else is on your calendar for the next month.", next.spoken(event("Holiday", tomorrow), morning))
        assertNull(next.fromLoaded(AgendaUi.Ready(Command.Agenda(today), emptyList())))
    }

    @Test
    fun addingAnEventAsksWhatIsMissing() = runBlocking {
        val what = add.plan(Command.AddEvent(null, null), null) as Step.Ask
        assertEquals("What shall I call the event?", what.question)
        assertEquals(Step.Done("Very well. No event.", spoken = "Very well. No event."), what.answer("never mind"))
        val whenIsIt = what.answer("dentist") as Step.Ask
        assertEquals("When is it?", whenIsIt.question)
        val asked = add.plan(Command.AddEvent("Dentist", null), null) as Step.Ask
        assertEquals("When is it?", asked.question)
        assertEquals(Step.Done("Very well. No event.", spoken = "Very well. No event."), asked.answer("Cancel."))
        // A new request instead of an answer.
        assertNull(asked.answer("what time is it"))
        assertEquals(
            Step.Failed("I did not catch when. Try something like “tomorrow at 3” or “on Friday”."),
            asked.answer("xyzzy"),
        )
        assertNull(add.reply(Command.AddEvent("Dentist", null), null))
    }

    @Test
    fun whenAnEventIs() {
        assertEquals("tomorrow at 15:00", add.eventWhen(EventTime.At(today.plusDays(1), 15, 0), morning))
        assertEquals("today at 18:30", add.eventWhen(EventTime.At(today, 18, 30), morning))
        assertEquals("on Tuesday at 9:00", add.eventWhen(EventTime.At(LocalDate.of(2026, 10, 20), 9, 0), morning))
        assertEquals("on 3 November at 10:00", add.eventWhen(EventTime.At(LocalDate.of(2026, 11, 3), 10, 0), morning))
        assertEquals("today", add.eventWhen(EventTime.AllDay(today), morning))
        assertEquals("tomorrow", add.eventWhen(EventTime.AllDay(today.plusDays(1)), morning))
        assertEquals("on Friday", add.eventWhen(EventTime.AllDay(LocalDate.of(2026, 10, 23)), morning))
        assertEquals("on 3 November", add.eventWhen(EventTime.AllDay(LocalDate.of(2026, 11, 3)), morning))
    }

    /** As the old runner did: the phone's own 12- or 24-hour setting, not the assistant language's. */
    @Test
    fun eventTimesFollowThePhonesClock() {
        val twelveHour = object : FakeHost() {
            override fun phoneClock(hour: Int, minute: Int) = String.format(Locale.ROOT, "%d:%02d %s", (hour + 11) % 12 + 1, minute, if (hour < 12) "AM" else "PM")
        }
        assertEquals("tomorrow at 3:00 PM", AddEventSkill(twelveHour).eventWhen(EventTime.At(today.plusDays(1), 15, 0), morning))
        assertEquals("on Tuesday at 9:30 AM", AddEventSkill(twelveHour).eventWhen(EventTime.At(LocalDate.of(2026, 10, 20), 9, 30), morning))
    }

    @Test
    fun answersRunNothing() {
        assertNull((agenda.plan(Command.Agenda(today), null) as Step.Done).confirmation)
        assertNull((next.plan(Command.NextEvent, null) as Step.Done).confirmation)
        assertNull(agenda.reply(Command.Agenda(today), null))
        assertNull(next.reply(Command.NextEvent, null))
    }
}
