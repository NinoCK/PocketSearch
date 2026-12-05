package com.bestassistant.run

import com.bestassistant.calendar.CalendarEvent
import com.bestassistant.commands.Command
import com.bestassistant.money.Rates
import com.bestassistant.phone.PhoneCall
import com.bestassistant.skills.SkillRegistry
import com.bestassistant.skills.answer
import com.bestassistant.skills.calendar.AgendaSkill
import com.bestassistant.skills.calendar.NextEventSkill
import com.bestassistant.skills.calls.MissedCallsSkill
import com.bestassistant.skills.facts.CurrencySkill
import com.bestassistant.skills.facts.factSkill
import com.bestassistant.skills.knowledge.DefineSkill
import com.bestassistant.skills.knowledge.LookupSkill
import com.bestassistant.skills.reply
import com.bestassistant.skills.weather.WeatherSkill
import com.bestassistant.weather.Forecast
import com.bestassistant.weather.GeoPlace
import com.bestassistant.wiki.Article
import com.bestassistant.wiki.Definition
import com.fastsearch.assist.SearchUiState
import java.time.LocalDate

/**
 * The spoken answer to an information request (the weather, Wikipedia, a currency, a definition,
 * the calendar, missed calls): read from the card on screen, or looked up now when there's no card
 * to read from, as in a routine. Each request's skill looks it up into the same kind of data its
 * card holds and puts both into words with the same function, so the two always say the same.
 */
class InfoReplies(private val skills: SkillRegistry) {

    /** Where a lookup comes from: the same clients the overlay's cards are loaded with. */
    interface Sources {
        /** Temperatures in °F and wind in mph. */
        val imperial: Boolean
        fun hasLocation(): Boolean
        fun hasPreciseLocation(): Boolean

        /** Where the phone is, latitude to longitude; null without a recent fix. */
        suspend fun here(): Pair<Double, Double>?
        suspend fun geocode(place: String): Result<GeoPlace?>
        suspend fun forecast(latitude: Double, longitude: Double, place: String?, imperial: Boolean): Forecast?
        suspend fun article(topic: String): Result<Article?>
        suspend fun rates(): Result<Rates>
        suspend fun definition(word: String): Result<Definition?>
        fun canReadCalendar(): Boolean
        fun events(from: LocalDate, days: Int): List<CalendarEvent>
        fun nextEvent(): CalendarEvent?
        fun canReadCalls(): Boolean
        fun missedCalls(): List<PhoneCall>
        fun lastIncoming(): PhoneCall?
    }

    /** The answer for [command] from what's on screen in [state]; null while its data is still loading. */
    fun fromLoaded(command: Command, state: SearchUiState): String? = when (command) {
        is Command.Weather -> state.weather?.let(skills.get<WeatherSkill>()::fromLoaded)
        is Command.Lookup -> state.wiki?.let(skills.get<LookupSkill>()::fromLoaded)
        is Command.Currency -> state.currency?.let { skills.get<CurrencySkill>().fromLoaded(command, it) }
        is Command.Define -> state.definition?.let(skills.get<DefineSkill>()::fromLoaded)
        is Command.Agenda -> state.agenda?.let { skills.get<AgendaSkill>().fromLoaded(command, it) }
        Command.NextEvent -> state.agenda?.let(skills.get<NextEventSkill>()::fromLoaded)
        Command.MissedCalls -> state.calls?.let(skills.get<MissedCallsSkill>()::fromLoaded)
        else -> when (val fact = skills.factSkill(command)) {
            null -> skills.reply(command)
            else -> state.fact?.let { fact.fromLoaded(command, it) }
        }
    }

    /** The answer for [command], looked up now; a request with nothing to look up says its reply. */
    suspend fun now(command: Command): String? = skills.answer(command) ?: skills.reply(command)
}
