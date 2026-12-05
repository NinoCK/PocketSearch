package com.bestassistant.device

import com.bestassistant.calendar.CalendarEvent
import com.bestassistant.run.InfoReplies
import com.fastsearch.FastSearchApp
import java.time.LocalDate

/**
 * Where an information request is looked up on the spot, for when there's no card to read from (a
 * routine's steps): the same clients the overlay's cards load from. [InfoReplies] puts it into words.
 */
class Answers(private val app: FastSearchApp) : InfoReplies.Sources {
    override val imperial: Boolean get() = app.preferences.settings.value.units.isImperial()
    override fun hasLocation() = app.location.hasPermission()
    override fun hasPreciseLocation() = app.location.hasPrecisePermission()
    override suspend fun here() = app.location.current()?.let { it.latitude to it.longitude }
    override suspend fun geocode(place: String) = app.weather.geocode(place)
    override suspend fun forecast(latitude: Double, longitude: Double, place: String?, imperial: Boolean) =
        app.weather.forecast(latitude, longitude, place, imperial)
    override suspend fun article(topic: String) = app.wikipedia.lookup(topic)
    override suspend fun rates() = app.exchangeRates.rates()
    override suspend fun definition(word: String) = app.wiktionary.define(word)
    override fun canReadCalendar() = app.calendar.canRead()
    override fun events(from: LocalDate, days: Int): List<CalendarEvent> = app.calendar.events(from, days)
    override fun nextEvent() = app.calendar.next()
    override fun canReadCalls() = app.calls.canRead()
    override fun missedCalls() = app.calls.missed()
    override fun lastIncoming() = app.calls.lastIncoming()
}
