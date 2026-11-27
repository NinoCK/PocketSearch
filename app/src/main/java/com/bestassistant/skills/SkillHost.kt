package com.bestassistant.skills

import com.bestassistant.calendar.CalendarStore
import com.bestassistant.commands.Command
import com.bestassistant.device.CommandRunner
import com.bestassistant.device.TimeText
import com.bestassistant.phone.CallHistory
import com.bestassistant.run.InfoReplies
import com.bestassistant.speech.Responder
import com.fastsearch.FastSearchApp

/** What skills use of the app: its words, data sources and settings, reached when a skill runs. */
interface SkillHost {
    val texts: Texts

    /**
     * "15:00" or "3:00 PM" as the phone's own setting has it: the app's clock rather than the
     * assistant language's ([Texts.clock]), which is what events were always said with.
     */
    fun phoneClock(hour: Int, minute: Int): String

    /** Where information requests are looked up: the forecast, Wikipedia, the rates, the calendar, the call log. */
    val sources: InfoReplies.Sources

    /** What [text] asks for, with what's installed now: tells a new request from an answer to a question. */
    fun parse(text: String): Command?

    /** For adding an event; reading it goes through [sources]. */
    val calendar: CalendarStore
    val calls: CallHistory

    /** Run and answer the commands not yet moved into skills of their own ([LegacySkill]). */
    val commands: CommandRunner
    val responder: Responder
}

/** The app's [SkillHost]. */
class AppSkillHost(private val app: FastSearchApp) : SkillHost {
    override val texts: Texts get() = app.texts
    override fun phoneClock(hour: Int, minute: Int): String = TimeText.clock(app, hour, minute)
    override val sources: InfoReplies.Sources get() = app.answers
    override fun parse(text: String): Command? = app.parse(text)
    override val calendar: CalendarStore get() = app.calendar
    override val calls: CallHistory get() = app.calls
    override val commands: CommandRunner get() = app.commands
    override val responder: Responder get() = app.responder
}
