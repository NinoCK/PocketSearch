package com.bestassistant.skills.weather

import com.bestassistant.commands.Command
import com.bestassistant.commands.match.KnowledgeMatchers
import com.bestassistant.commands.WeatherDay
import com.bestassistant.commands.route.Matcher
import com.bestassistant.integration.Step
import com.bestassistant.skills.Kind
import com.bestassistant.skills.Requirement
import com.bestassistant.skills.Skill
import com.bestassistant.skills.SkillHost
import com.bestassistant.skills.list
import com.bestassistant.speech.WeatherWords
import com.bestassistant.weather.Forecast
import com.fastsearch.R
import com.fastsearch.assist.WeatherUi
import com.fastsearch.data.Contact
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * "What's the weather in Paris tomorrow": the forecast from Open-Meteo, for a place or where the
 * phone is, shown on a card and read out.
 */
class WeatherSkill(private val host: SkillHost) : Skill<Command.Weather> {

    override val id = "weather"
    override val type = Command.Weather::class
    override val matchers: List<Matcher> = listOf(KnowledgeMatchers.weather)
    override val kind = Kind.INFORMATION

    // The local weather asks for location on its card, and a city needs none.
    override fun needs(c: Command.Weather): Set<Requirement> = emptySet()

    // Shown on its card: nothing to run.
    override fun plan(c: Command.Weather, contact: Contact?): Step = Step.Done(null)

    // Answered once the forecast has arrived.
    override fun reply(c: Command.Weather, contact: Contact?): String? = null

    override suspend fun answer(c: Command.Weather): String? = fromLoaded(load(c, host.sources.imperial, host.sources.hasLocation()))

    /** The forecast for [c], or why there is none; [located]: location access is granted. */
    suspend fun load(c: Command.Weather, imperial: Boolean, located: Boolean): WeatherUi {
        val day = c.day
        val place = c.place
        if (place == null) {
            if (!located) return WeatherUi.NeedsLocation(day)
            val (latitude, longitude) = host.sources.here() ?: return WeatherUi.NoFix(day)
            val forecast = host.sources.forecast(latitude, longitude, null, imperial)
            return forecast?.let { WeatherUi.Ready(it, day) } ?: WeatherUi.Unavailable(day)
        }
        val found = host.sources.geocode(place)
        val geo = found.getOrNull()
        return when {
            found.isFailure -> WeatherUi.Unavailable(day)
            geo == null -> WeatherUi.NotFound(place, day)
            else -> host.sources.forecast(geo.latitude, geo.longitude, geo.name, imperial)?.let { WeatherUi.Ready(it, day) }
                ?: WeatherUi.Unavailable(day)
        }
    }

    /** What is said for what the card shows; null while it's loading. */
    fun fromLoaded(weather: WeatherUi): String? = when (weather) {
        is WeatherUi.Ready -> forecast(weather.forecast, weather.day)
        is WeatherUi.NotFound -> s(R.string.say_weather_not_found, weather.place)
        is WeatherUi.NeedsLocation -> s(R.string.say_weather_needs_location)
        is WeatherUi.Unavailable, is WeatherUi.NoFix -> s(R.string.say_weather_unavailable)
        is WeatherUi.Loading -> null
    }

    private fun s(id: Int, vararg args: Any): String = host.texts.get(id, *args)

    private fun forecast(forecast: Forecast, day: WeatherDay): String {
        val place = forecast.place?.substringBefore(',') ?: ""
        val where = if (place.isNotEmpty()) s(R.string.say_in_place, place) else ""
        val unit = s(if (forecast.imperial) R.string.say_unit_f else R.string.say_unit_c)
        val today = forecast.days.firstOrNull()
        return when (day) {
            WeatherDay.TOMORROW -> forecast.days.getOrNull(1)?.let { d ->
                listOfNotNull(
                    s(R.string.say_weather_tomorrow, where, condition(d.code), d.max.roundToInt(), d.min.roundToInt(), unit),
                    rain(d.precipitation),
                ).joinToString(" ")
            } ?: now(forecast, where, unit)
            WeatherDay.WEEK -> {
                val days = forecast.days.take(WEEK_DAYS).drop(1)
                val warmest = days.maxByOrNull { it.max }
                val wettest = days.filter { (it.precipitation ?: 0) >= RAINY_PERCENT }.map { dayName(it.date.dayOfWeek) }
                listOfNotNull(
                    now(forecast, where, unit),
                    warmest?.let { s(R.string.say_weather_warmest, dayName(it.date.dayOfWeek), it.max.roundToInt(), unit) },
                    if (wettest.isEmpty()) s(R.string.say_weather_dry) else s(R.string.say_weather_rainy_days, host.texts.list(wettest)),
                ).joinToString(" ")
            }
            else -> listOfNotNull(
                now(forecast, where, unit),
                today?.let { s(R.string.say_weather_range, it.max.roundToInt(), it.min.roundToInt()) },
                rain(today?.precipitation),
            ).joinToString(" ")
        }
    }

    private fun now(f: Forecast, where: String, unit: String): String {
        val feels = f.feelsLike.roundToInt()
        val temperature = f.temperature.roundToInt()
        val base = s(R.string.say_weather_now, where, temperature, unit, condition(f.code)).replace("  ", " ").trim()
        return if (abs(feels - temperature) >= FEELS_LIKE_GAP) "$base ${s(R.string.say_weather_feels, feels)}" else base
    }

    private fun rain(percent: Int?): String? = when {
        percent == null -> null
        percent >= RAINY_PERCENT -> s(R.string.say_weather_rain, percent)
        percent <= DRY_PERCENT -> s(R.string.say_weather_no_rain)
        else -> s(R.string.say_weather_some_rain, percent)
    }

    private fun condition(code: Int): String = s(WeatherWords.condition(code)).lowercase(Locale.getDefault())

    private fun dayName(day: DayOfWeek) = day.getDisplayName(TextStyle.FULL, Locale.getDefault())

    private companion object {
        const val RAINY_PERCENT = 50
        const val DRY_PERCENT = 10
        const val FEELS_LIKE_GAP = 3
        const val WEEK_DAYS = 7
    }
}
