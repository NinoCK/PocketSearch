package com.bestassistant.skills

import android.content.Context
import com.bestassistant.calendar.CalendarStore
import com.bestassistant.commands.Command
import com.bestassistant.commands.match.RoutineTrigger
import com.bestassistant.device.TimeText
import com.bestassistant.integration.Integration
import com.bestassistant.integration.MusicService
import com.bestassistant.media.MediaControl
import com.bestassistant.parking.Parking
import com.bestassistant.phone.CallHistory
import com.bestassistant.reminders.Reminders
import com.bestassistant.routines.Routines
import com.bestassistant.run.InfoReplies
import com.bestassistant.skills.device.Torch
import com.bestassistant.weather.DeviceLocation
import com.fastsearch.FastSearchApp
import com.fastsearch.data.AppSettings

/** What skills use of the app: its words, data sources and settings, reached when a skill runs. */
interface SkillHost {
    val texts: Texts

    /**
     * "15:00" or "3:00 PM" as the phone's own setting has it: the app's clock rather than the
     * assistant language's ([Texts.clock]), which is what events, reminders and alarms set were always said with.
     */
    fun phoneClock(hour: Int, minute: Int): String

    /** Where information requests are looked up: the forecast, Wikipedia, the rates, the calendar, the call log. */
    val sources: InfoReplies.Sources

    /** What [text] asks for, with what's installed now: tells a new request from an answer to a question. */
    fun parse(text: String): Command?

    /** The last thing PocketSearch said out loud; null when it hasn't said anything since it started. */
    val lastSaid: String?

    /** For adding an event; reading it goes through [sources]. */
    val calendar: CalendarStore
    val calls: CallHistory

    /** The app, for the system services and intents the phone's own controls use. */
    val app: Context

    /** The settings as they are now: the search engine, the navigation app, home and work. */
    val settings: AppSettings

    val torch: Torch
    val media: MediaControl
    val location: DeviceLocation
    val parking: Parking
    val reminders: Reminders

    /** The installed integrations, as they are now, in the order they were installed. */
    val integrations: List<Integration>

    /** How an installed integration plays music in the app with [packageName], if one does. */
    fun music(packageName: String): MusicService?

    /** The user's routines, by the phrases that run them. */
    val routines: List<RoutineTrigger>
}

/** The app's [SkillHost]. */
class AppSkillHost(private val fastSearch: FastSearchApp) : SkillHost {
    override val texts: Texts get() = fastSearch.texts
    override fun phoneClock(hour: Int, minute: Int): String = TimeText.clock(fastSearch, hour, minute)
    override val sources: InfoReplies.Sources get() = fastSearch.answers
    override fun parse(text: String): Command? = fastSearch.parse(text)
    override val lastSaid: String? get() = fastSearch.speaker.lastSaid
    override val calendar: CalendarStore get() = fastSearch.calendar
    override val calls: CallHistory get() = fastSearch.calls
    override val app: Context get() = fastSearch
    override val settings: AppSettings get() = fastSearch.preferences.settings.value
    override val torch: Torch get() = fastSearch.torch
    override val media: MediaControl get() = fastSearch.media
    override val location: DeviceLocation get() = fastSearch.location
    override val parking: Parking get() = fastSearch.parking
    override val reminders: Reminders get() = fastSearch.reminders
    override val integrations: List<Integration> get() = fastSearch.integrations.installed.value
    override fun music(packageName: String): MusicService? = fastSearch.integrations.music(packageName)
    override val routines: List<RoutineTrigger> get() = Routines.triggers(fastSearch.routines.all.value)
}
