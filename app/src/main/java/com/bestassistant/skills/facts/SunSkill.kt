package com.bestassistant.skills.facts

import com.bestassistant.commands.Command
import com.bestassistant.commands.WeatherDay
import com.bestassistant.commands.match.KnowledgeMatchers
import com.bestassistant.commands.route.Matcher
import com.bestassistant.skills.Requirement
import com.bestassistant.skills.SkillHost
import com.bestassistant.weather.Forecast
import com.fastsearch.R
import com.fastsearch.assist.FactUi
import java.time.LocalDateTime

/** "What time is sunset", "sunrise in Paris tomorrow": from the forecast, in that place's own time. */
class SunSkill(host: SkillHost, private val now: () -> LocalDateTime = LocalDateTime::now) : FactSkill<Command.Sun>(host) {

    override val id = "sun"
    override val type = Command.Sun::class
    override val matchers: List<Matcher> = listOf(KnowledgeMatchers.sun)

    override fun needs(c: Command.Sun): Set<Requirement> = if (c.place == null) setOf(Requirement.LOCATION) else emptySet()

    override suspend fun load(c: Command.Sun, located: Boolean): FactUi {
        val sources = host.sources
        val place = c.place
        val forecast = if (place == null) {
            if (!located) return FactUi.NeedsLocation(c)
            val (latitude, longitude) = sources.here() ?: return failed(c, R.string.error_no_fix)
            sources.forecast(latitude, longitude, null, sources.imperial)
        } else {
            val found = sources.geocode(place)
            if (found.isFailure) return failed(c, R.string.fact_unavailable)
            val geo = found.getOrNull() ?: return failed(c, R.string.fact_no_place, place)
            sources.forecast(geo.latitude, geo.longitude, geo.name, sources.imperial)
        }
        return forecast?.let { ready(c, it) } ?: failed(c, R.string.fact_unavailable)
    }

    private fun failed(c: Command.Sun, message: Int, vararg args: Any) = FactUi.Failed(c, host.texts.get(message, *args))

    private fun ready(c: Command.Sun, forecast: Forecast): FactUi {
        val times = forecast.days.take(2).map { if (c.rises) it.sunrise else it.sunset }
        // Without a day it's the next one: at night, "what time is sunrise" is about the morning.
        val passed = times.firstOrNull()?.isAfter(forecast.time ?: now()) == false
        val tomorrow = c.day == WeatherDay.TOMORROW || c.day == null && passed
        val texts = host.texts
        val day = texts.get(if (tomorrow) R.string.weather_tomorrow else R.string.weather_today)
        val at = times.getOrNull(if (tomorrow) 1 else 0) ?: return failed(c, if (c.rises) R.string.sun_never_rises else R.string.sun_never_sets)
        val where = forecast.place?.let { texts.get(R.string.say_in_place, it.substringBefore(',')) }.orEmpty()
        val event = texts.get(if (c.rises) R.string.sun_rise else R.string.sun_set)
        return FactUi.Ready(
            command = c,
            caption = "$event$where · $day",
            value = host.phoneClock(at.hour, at.minute),
            spoken = texts.get(R.string.say_sun, event, where, texts.clock(at.hour, at.minute), day.lowercase(texts.locale)),
        )
    }
}
