package com.bestassistant.run

import com.bestassistant.calendar.CalendarEvent
import com.bestassistant.commands.Command
import com.bestassistant.commands.WeatherDay
import com.bestassistant.money.Rates
import com.bestassistant.phone.PhoneCall
import com.bestassistant.skills.FakeHost
import com.bestassistant.skills.SkillRegistry
import com.bestassistant.skills.builtInSkills
import com.bestassistant.weather.Forecast
import com.bestassistant.weather.GeoPlace
import com.bestassistant.wiki.Article
import com.bestassistant.wiki.Definition
import com.bestassistant.wiki.Sense
import com.fastsearch.assist.AgendaUi
import com.fastsearch.assist.CallsUi
import com.fastsearch.assist.CurrencyUi
import com.fastsearch.assist.DefinitionUi
import com.fastsearch.assist.SearchUiState
import com.fastsearch.assist.WeatherUi
import com.fastsearch.assist.WikiUi
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * What's said for an information request is the same whether it's read from the card on screen
 * or looked up on the spot (a routine): same data in, same words out.
 */
class InfoRepliesTest {

    /** Fixed data, as the clients would return it. */
    private class FakeSources : InfoReplies.Sources {
        override var imperial = false
        var located = true
        var here: Pair<Double, Double>? = 37.98 to 23.73
        var places = mapOf<String, Result<GeoPlace?>>()
        var forecasts = mapOf<String?, Forecast>()
        var articles = mapOf<String, Result<Article?>>()
        var rates: Result<Rates> = Result.failure(Exception("offline"))
        var definitions = mapOf<String, Result<Definition?>>()
        var calendar = true
        var events = listOf<CalendarEvent>()
        var callLog = true
        var missed = listOf<PhoneCall>()

        override fun hasLocation() = located
        override fun hasPreciseLocation() = located
        override suspend fun here() = here
        override suspend fun geocode(place: String) = places.getValue(place)
        override suspend fun forecast(latitude: Double, longitude: Double, place: String?, imperial: Boolean) = forecasts[place]
        override suspend fun article(topic: String) = articles.getValue(topic)
        override suspend fun rates() = rates
        override suspend fun definition(word: String) = definitions.getValue(word)
        override fun canReadCalendar() = calendar
        override fun events(from: LocalDate, days: Int) = events
        override fun nextEvent() = events.firstOrNull()
        override fun canReadCalls() = callLog
        override fun missedCalls() = missed
        override fun lastIncoming() = missed.lastOrNull()
    }

    private val sources = FakeSources()
    /** The real skills, and their real words, over [sources]. */
    private val replies = InfoReplies(SkillRegistry(builtInSkills(FakeHost(lookups = sources))))

    private fun forecast(place: String?) = Forecast(place, 21.0, 20.0, 1, true, 10.0, 50, emptyList(), imperial = false)

    /** The reply from the card on screen equals the reply looked up now. */
    private fun assertSameReply(command: Command, state: SearchUiState) = runBlocking {
        val shown = replies.fromLoaded(command, state)
        assertNotNull(shown)
        assertEquals(shown, replies.now(command))
    }

    @Test
    fun weather() {
        val here = Command.Weather(null, WeatherDay.TODAY)
        sources.forecasts = mapOf(null to forecast(null), "Paris" to forecast("Paris"))
        assertSameReply(here, SearchUiState(weather = WeatherUi.Ready(forecast(null), WeatherDay.TODAY)))

        val paris = Command.Weather("paris", WeatherDay.TOMORROW)
        sources.places = mapOf("paris" to Result.success(GeoPlace("Paris", 48.85, 2.35)), "atlantis" to Result.success(null))
        assertSameReply(paris, SearchUiState(weather = WeatherUi.Ready(forecast("Paris"), WeatherDay.TOMORROW)))

        val atlantis = Command.Weather("atlantis", WeatherDay.NOW)
        assertSameReply(atlantis, SearchUiState(weather = WeatherUi.NotFound("atlantis", WeatherDay.NOW)))
    }

    @Test
    fun weatherWithoutLocation() {
        val here = Command.Weather(null, WeatherDay.NOW)
        sources.located = false
        assertSameReply(here, SearchUiState(weather = WeatherUi.NeedsLocation(WeatherDay.NOW)))
        sources.located = true
        sources.here = null
        assertSameReply(here, SearchUiState(weather = WeatherUi.NoFix(WeatherDay.NOW)))
    }

    @Test
    fun weatherWhileLoadingSaysNothingYet() {
        assertNull(replies.fromLoaded(Command.Weather(null, WeatherDay.NOW), SearchUiState(weather = WeatherUi.Loading(null, WeatherDay.NOW))))
        assertNull(replies.fromLoaded(Command.Weather(null, WeatherDay.NOW), SearchUiState()))
    }

    @Test
    fun wiki() {
        val article = Article("Serendipity", null, "Serendipity is an unplanned fortunate discovery.", null, null)
        sources.articles = mapOf(
            "serendipity" to Result.success(article),
            "zzzx" to Result.success(null),
            "offline" to Result.failure(Exception("offline")),
        )
        assertSameReply(Command.Lookup("serendipity"), SearchUiState(wiki = WikiUi.Ready(article)))
        assertSameReply(Command.Lookup("zzzx"), SearchUiState(wiki = WikiUi.NotFound("zzzx")))
        assertSameReply(Command.Lookup("offline"), SearchUiState(wiki = WikiUi.Unavailable))
    }

    @Test
    fun currency() {
        val dollars = Command.Currency(100.0, "USD", "EUR")
        val dong = Command.Currency(100.0, "USD", "VND")
        assertSameReply(dollars, SearchUiState(currency = CurrencyUi.Unavailable))
        val rates = Rates(LocalDate.of(2026, 10, 16), mapOf("USD" to 1.25))
        sources.rates = Result.success(rates)
        assertSameReply(dollars, SearchUiState(currency = CurrencyUi.Ready(dollars, 80.0, rates.date)))
        assertSameReply(dong, SearchUiState(currency = CurrencyUi.Unsupported(dong)))
        // A card for an earlier amount isn't the answer to this one.
        assertNull(replies.fromLoaded(dong, SearchUiState(currency = CurrencyUi.Ready(dollars, 80.0, rates.date))))
    }

    @Test
    fun definition() {
        val found = Definition("serendipity", listOf(Sense("noun", "A happy accident.")), "https://en.wiktionary.org/wiki/serendipity")
        sources.definitions = mapOf("serendipity" to Result.success(found), "zzzx" to Result.success(null), "offline" to Result.failure(Exception()))
        assertSameReply(Command.Define("serendipity"), SearchUiState(definition = DefinitionUi.Ready(found)))
        assertSameReply(Command.Define("zzzx"), SearchUiState(definition = DefinitionUi.NotFound("zzzx")))
        assertSameReply(Command.Define("offline"), SearchUiState(definition = DefinitionUi.Unavailable))
    }

    @Test
    fun agenda() {
        val today = LocalDate.of(2026, 10, 17)
        val dentist = CalendarEvent("Dentist", LocalDateTime.of(2026, 10, 17, 10, 0), null, today, 1, null)
        sources.events = listOf(dentist)
        val agenda = Command.Agenda(today)
        assertSameReply(agenda, SearchUiState(agenda = AgendaUi.Ready(agenda, listOf(dentist))))
        assertSameReply(Command.NextEvent, SearchUiState(agenda = AgendaUi.Ready(Command.NextEvent, listOf(dentist))))
        sources.calendar = false
        assertSameReply(agenda, SearchUiState(agenda = AgendaUi.NeedsAccess))
    }

    @Test
    fun missedCalls() {
        val alex = PhoneCall("+30 210 000 0000", "Alex", 0L, missed = true)
        sources.missed = listOf(alex)
        assertSameReply(Command.MissedCalls, SearchUiState(calls = CallsUi.Ready(listOf(alex), alex)))
        sources.callLog = false
        assertSameReply(Command.MissedCalls, SearchUiState(calls = CallsUi.NeedsAccess))
    }

    @Test
    fun justAllowedWaitsForTheData() {
        // Access was just given: the card still says "needs access", but the events are on their way.
        assertNull(replies.fromLoaded(Command.NextEvent, SearchUiState(agenda = AgendaUi.NeedsAccess)))
        assertNull(replies.fromLoaded(Command.MissedCalls, SearchUiState(calls = CallsUi.NeedsAccess)))
    }

    @Test
    fun answersWithoutACardUseTheCommandReply() = runBlocking {
        val spell = Command.Spell("rhythm")
        assertEquals("Rhythm is spelled: R, H, Y, T, H, M.", replies.fromLoaded(spell, SearchUiState()))
        assertEquals("Rhythm is spelled: R, H, Y, T, H, M.", replies.now(spell))
    }
}
