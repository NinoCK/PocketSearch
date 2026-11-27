package com.bestassistant.skills

import com.bestassistant.calendar.CalendarStore
import com.bestassistant.device.CommandRunner
import com.bestassistant.device.TimeText
import com.bestassistant.money.ExchangeRates
import com.bestassistant.phone.CallHistory
import com.bestassistant.speech.Responder
import com.bestassistant.weather.DeviceLocation
import com.bestassistant.weather.WeatherClient
import com.bestassistant.wiki.WikipediaClient
import com.bestassistant.wiki.WiktionaryClient
import com.fastsearch.FastSearchApp

/** What skills use of the app: its words, data sources and settings, reached when a skill runs. */
interface SkillHost {
    val texts: Texts

    /**
     * "15:00" or "3:00 PM" as the phone's own setting has it: the app's clock rather than the
     * assistant language's ([Texts.clock]), which is what events were always said with.
     */
    fun phoneClock(hour: Int, minute: Int): String
    val weather: WeatherClient
    val location: DeviceLocation

    /** Temperatures in Fahrenheit, as chosen in settings. */
    val imperial: Boolean
    val wikipedia: WikipediaClient
    val wiktionary: WiktionaryClient
    val exchangeRates: ExchangeRates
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
    override val weather: WeatherClient get() = app.weather
    override val location: DeviceLocation get() = app.location
    override val imperial: Boolean get() = app.preferences.settings.value.units.isImperial()
    override val wikipedia: WikipediaClient get() = app.wikipedia
    override val wiktionary: WiktionaryClient get() = app.wiktionary
    override val exchangeRates: ExchangeRates get() = app.exchangeRates
    override val calendar: CalendarStore get() = app.calendar
    override val calls: CallHistory get() = app.calls
    override val commands: CommandRunner get() = app.commands
    override val responder: Responder get() = app.responder
}
