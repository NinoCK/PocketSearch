package com.bestassistant.run

import com.bestassistant.calendar.CalendarEvent
import com.bestassistant.commands.Command
import com.bestassistant.commands.WeatherDay
import com.bestassistant.money.Rates
import com.bestassistant.phone.PhoneCall
import com.bestassistant.speech.Responder
import com.bestassistant.weather.Forecast
import com.bestassistant.weather.GeoPlace
import com.bestassistant.wiki.Article
import com.bestassistant.wiki.Definition
import com.fastsearch.assist.AgendaUi
import com.fastsearch.assist.CallsUi
import com.fastsearch.assist.CurrencyUi
import com.fastsearch.assist.DefinitionUi
import com.fastsearch.assist.SearchUiState
import com.fastsearch.assist.WeatherUi
import com.fastsearch.assist.WikiUi
import java.time.LocalDate

/**
 * The spoken answer to an information request (the weather, Wikipedia, a currency, a definition,
 * the calendar, missed calls): read from the card on screen, or looked up now when there's no card
 * to read from, as in a routine. A lookup comes to the same kinds of data the cards hold, and both
 * are put into words by the same functions, so the two always say the same.
 */
class InfoReplies internal constructor(private val words: Words, private val sources: Sources) {

    constructor(responder: Responder, sources: Sources) : this(ResponderWords(responder), sources)

    /** Where a lookup comes from: the same clients the overlay's cards are loaded with. */
    interface Sources {
        /** Temperatures in °F and wind in mph. */
        val imperial: Boolean
        fun hasLocation(): Boolean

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
        is Command.Weather -> state.weather?.let(::weather)
        is Command.Lookup -> state.wiki?.let(::wiki)
        is Command.Currency -> state.currency?.let { currency(command, it) }
        is Command.Define -> state.definition?.let(::definition)
        is Command.Agenda, Command.NextEvent -> state.agenda?.let { agenda(command, it) }
        Command.MissedCalls -> state.calls?.let(::calls)
        else -> words.forCommand(command)
    }

    /** The answer for [command], looked up now. */
    suspend fun now(command: Command): String? = when (command) {
        is Command.Weather -> weather(lookUp(command))
        is Command.Lookup -> wiki(lookUp(command))
        is Command.Currency -> currency(command, lookUp(command))
        is Command.Define -> definition(lookUp(command))
        is Command.Agenda, Command.NextEvent -> agenda(command, agendaNow(command))
        Command.MissedCalls -> calls(callsNow())
        else -> words.forCommand(command)
    }

    // region Looking up, into what the cards hold

    private suspend fun lookUp(command: Command.Weather): WeatherUi {
        val day = command.day
        val place = command.place
        if (place == null) {
            if (!sources.hasLocation()) return WeatherUi.NeedsLocation(day)
            val (latitude, longitude) = sources.here() ?: return WeatherUi.NoFix(day)
            return sources.forecast(latitude, longitude, null, sources.imperial)?.let { WeatherUi.Ready(it, day) } ?: WeatherUi.Unavailable(day)
        }
        val found = sources.geocode(place)
        val geo = found.getOrNull() ?: return if (found.isFailure) WeatherUi.Unavailable(day) else WeatherUi.NotFound(place, day)
        return sources.forecast(geo.latitude, geo.longitude, geo.name, sources.imperial)?.let { WeatherUi.Ready(it, day) } ?: WeatherUi.Unavailable(day)
    }

    private suspend fun lookUp(command: Command.Lookup): WikiUi {
        val found = sources.article(command.topic)
        val article = found.getOrNull()
        return when {
            found.isFailure -> WikiUi.Unavailable
            article == null -> WikiUi.NotFound(command.topic)
            else -> WikiUi.Ready(article)
        }
    }

    private suspend fun lookUp(command: Command.Currency): CurrencyUi {
        val rates = sources.rates().getOrNull() ?: return CurrencyUi.Unavailable
        val result = rates.convert(command.amount, command.from, command.to) ?: return CurrencyUi.Unsupported(command)
        return CurrencyUi.Ready(command, result, rates.date)
    }

    private suspend fun lookUp(command: Command.Define): DefinitionUi {
        val found = sources.definition(command.word)
        val definition = found.getOrNull()
        return when {
            found.isFailure -> DefinitionUi.Unavailable
            definition == null -> DefinitionUi.NotFound(command.word)
            else -> DefinitionUi.Ready(definition)
        }
    }

    private fun agendaNow(command: Command): AgendaUi = when {
        !sources.canReadCalendar() -> AgendaUi.NeedsAccess
        command is Command.Agenda -> AgendaUi.Ready(command, sources.events(command.from, command.days))
        else -> AgendaUi.Ready(command, listOfNotNull(sources.nextEvent()))
    }

    private fun callsNow(): CallsUi =
        if (!sources.canReadCalls()) CallsUi.NeedsAccess else CallsUi.Ready(sources.missedCalls(), sources.lastIncoming())

    // endregion

    // region Into words; null while still loading

    private fun weather(weather: WeatherUi): String? = when (weather) {
        is WeatherUi.Ready -> words.forWeather(weather.forecast, weather.day)
        is WeatherUi.NotFound -> words.forWeatherNotFound(weather.place)
        is WeatherUi.NeedsLocation -> words.forWeatherNeedsLocation()
        is WeatherUi.Unavailable, is WeatherUi.NoFix -> words.forWeatherUnavailable()
        is WeatherUi.Loading -> null
    }

    private fun wiki(wiki: WikiUi): String? = when (wiki) {
        is WikiUi.Ready -> words.forArticle(wiki.article)
        is WikiUi.NotFound -> words.forArticleMissing(wiki.topic)
        WikiUi.Unavailable -> words.forArticleUnavailable()
        is WikiUi.Loading -> null
    }

    private fun currency(command: Command.Currency, currency: CurrencyUi): String? = when (currency) {
        // A card for an amount still being typed isn't the answer to this one.
        is CurrencyUi.Ready -> if (currency.command == command) words.forCurrency(command, currency.result) else null
        is CurrencyUi.Unsupported -> words.forCurrencyUnsupported(command)
        CurrencyUi.Unavailable -> words.forCurrencyUnavailable()
        is CurrencyUi.Loading -> null
    }

    private fun definition(definition: DefinitionUi): String? = when (definition) {
        is DefinitionUi.Ready -> words.forDefinition(definition.definition)
        is DefinitionUi.NotFound -> words.forDefinitionMissing(definition.word)
        DefinitionUi.Unavailable -> words.forDefinitionUnavailable()
        is DefinitionUi.Loading -> null
    }

    private fun agenda(command: Command, agenda: AgendaUi): String? = when (agenda) {
        is AgendaUi.Ready -> when {
            agenda.command != command -> null
            command is Command.Agenda -> words.forAgenda(command, agenda.events)
            else -> words.forNextEvent(agenda.events.firstOrNull())
        }
        // Just allowed: the events are on their way.
        AgendaUi.NeedsAccess -> if (sources.canReadCalendar()) null else words.forCalendarNeedsAccess()
    }

    private fun calls(calls: CallsUi): String? = when (calls) {
        is CallsUi.Ready -> words.forMissedCalls(calls.missed, calls.last)
        CallsUi.NeedsAccess -> if (sources.canReadCalls()) null else words.forCallsNeedAccess()
    }

    // endregion

    /** The sentences used, as [Responder] says them; a seam so replies can be compared without Android's resources. */
    internal interface Words {
        fun forWeather(forecast: Forecast, day: WeatherDay): String
        fun forWeatherNotFound(place: String): String
        fun forWeatherNeedsLocation(): String
        fun forWeatherUnavailable(): String
        fun forArticle(article: Article): String
        fun forArticleMissing(topic: String): String
        fun forArticleUnavailable(): String
        fun forCurrency(command: Command.Currency, result: Double): String
        fun forCurrencyUnsupported(command: Command.Currency): String
        fun forCurrencyUnavailable(): String
        fun forDefinition(definition: Definition): String
        fun forDefinitionMissing(word: String): String
        fun forDefinitionUnavailable(): String
        fun forAgenda(command: Command.Agenda, events: List<CalendarEvent>): String
        fun forNextEvent(event: CalendarEvent?): String
        fun forCalendarNeedsAccess(): String
        fun forMissedCalls(missed: List<PhoneCall>, last: PhoneCall?): String
        fun forCallsNeedAccess(): String
        fun forCommand(command: Command): String?
    }

    private class ResponderWords(private val responder: Responder) : Words {
        override fun forWeather(forecast: Forecast, day: WeatherDay) = responder.forWeather(forecast, day)
        override fun forWeatherNotFound(place: String) = responder.forWeatherNotFound(place)
        override fun forWeatherNeedsLocation() = responder.forWeatherNeedsLocation()
        override fun forWeatherUnavailable() = responder.forWeatherUnavailable()
        override fun forArticle(article: Article) = responder.forArticle(article)
        override fun forArticleMissing(topic: String) = responder.forArticleMissing(topic)
        override fun forArticleUnavailable() = responder.forArticleUnavailable()
        override fun forCurrency(command: Command.Currency, result: Double) = responder.forCurrency(command, result)
        override fun forCurrencyUnsupported(command: Command.Currency) = responder.forCurrencyUnsupported(command)
        override fun forCurrencyUnavailable() = responder.forCurrencyUnavailable()
        override fun forDefinition(definition: Definition) = responder.forDefinition(definition)
        override fun forDefinitionMissing(word: String) = responder.forDefinitionMissing(word)
        override fun forDefinitionUnavailable() = responder.forDefinitionUnavailable()
        override fun forAgenda(command: Command.Agenda, events: List<CalendarEvent>) = responder.forAgenda(command, events)
        override fun forNextEvent(event: CalendarEvent?) = responder.forNextEvent(event)
        override fun forCalendarNeedsAccess() = responder.forCalendarNeedsAccess()
        override fun forMissedCalls(missed: List<PhoneCall>, last: PhoneCall?) = responder.forMissedCalls(missed, last)
        override fun forCallsNeedAccess() = responder.forCallsNeedAccess()
        override fun forCommand(command: Command) = responder.forCommand(command)
    }
}
