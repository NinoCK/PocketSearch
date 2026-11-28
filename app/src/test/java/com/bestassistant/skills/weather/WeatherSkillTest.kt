package com.bestassistant.skills.weather

import com.bestassistant.commands.Command
import com.bestassistant.commands.WeatherDay
import com.bestassistant.commands.route.CommandRouter
import com.bestassistant.commands.route.MatcherOrder
import com.bestassistant.commands.route.Utterance
import com.bestassistant.integration.Step
import com.bestassistant.integrations.homeassistant.HomeAssistantIntegration
import com.bestassistant.integrations.homeassistant.HomeRequests
import com.bestassistant.skills.FakeHost
import com.bestassistant.weather.DayForecast
import com.bestassistant.weather.Forecast
import com.fastsearch.assist.WeatherUi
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

class WeatherSkillTest {

    /** Saturday 17 Oct 2026, 08:15 in the morning. */
    private val morning = LocalDateTime.of(2026, 10, 17, 8, 15)
    private val skill = WeatherSkill(FakeHost())
    private lateinit var locale: Locale

    private val router = CommandRouter(MatcherOrder.installed(listOf(HomeAssistantIntegration.ID to HomeRequests)))

    private fun parse(text: String) = router.parse(text, morning)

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
        assertEquals(Command.Weather(null, WeatherDay.NOW), parse("weather"))
        assertEquals(Command.Weather(null, WeatherDay.NOW), parse("what's the weather like?"))
        assertEquals(Command.Weather(null, WeatherDay.NOW), parse("what's the weather"))
        assertEquals(Command.Weather("london", WeatherDay.NOW), parse("weather in London"))
        assertEquals(Command.Weather("london", WeatherDay.NOW), parse("weather london"))
        assertEquals(Command.Weather("london", WeatherDay.NOW), parse("london weather"))
        assertEquals(Command.Weather("paris", WeatherDay.TOMORROW), parse("weather tomorrow in paris"))
        assertEquals(Command.Weather(null, WeatherDay.TOMORROW), parse("will it rain tomorrow"))
        assertEquals(Command.Weather(null, WeatherDay.TOMORROW), parse("tomorrow's weather"))
        assertEquals(Command.Weather("new york", WeatherDay.WEEK), parse("forecast for new york this week"))
        assertEquals(Command.Weather(null, WeatherDay.NOW), parse("how cold is it outside"))
        assertEquals(Command.Weather(null, WeatherDay.TODAY), parse("do i need an umbrella today"))
        assertTrue(parse("what's the temperature in london") is Command.Weather)
        assertTrue(parse("what's the temperature outside") is Command.Weather)
        assertTrue(parse("what's the temperature") is Command.Weather)
        assertNull(parse("weather channel app"))
        assertNull(parse("bad weather"))
    }

    @Test
    fun theSkillNamesItsMatcher() {
        assertEquals(listOf("weather"), skill.matchers.map { it.id })
        val matcher = skill.matchers.single()
        assertEquals(Command.Weather("paris", WeatherDay.TOMORROW), matcher.match(Utterance("Weather tomorrow in Paris, please", morning)))
        assertNull(matcher.match(Utterance("weather radar", morning)))
    }

    private val london = Forecast(
        place = "London, United Kingdom", temperature = 12.4, feelsLike = 9.6, code = 2, isDay = true, wind = 10.0, humidity = 70,
        days = listOf(
            DayForecast(LocalDate.of(2026, 10, 17), 2, 14.6, 8.2, 60),
            DayForecast(LocalDate.of(2026, 10, 18), 0, 16.0, 7.0, 5),
            DayForecast(LocalDate.of(2026, 10, 19), 3, 13.0, 6.0, 30),
            DayForecast(LocalDate.of(2026, 10, 20), 61, 12.0, 6.0, 80),
            DayForecast(LocalDate.of(2026, 10, 21), 61, 15.0, 9.0, 55),
            DayForecast(LocalDate.of(2026, 10, 22), 0, 17.5, 9.0, 0),
            DayForecast(LocalDate.of(2026, 10, 23), 0, 18.4, 10.0, 0),
            DayForecast(LocalDate.of(2026, 10, 24), 0, 25.0, 12.0, 90),
        ),
        imperial = false,
    )

    private val here = Forecast(
        place = null, temperature = 20.0, feelsLike = 15.2, code = 0, isDay = true, wind = 5.0, humidity = 40,
        days = listOf(DayForecast(LocalDate.of(2026, 10, 17), 0, 22.0, 12.0, 30)),
        imperial = false,
    )

    @Test
    fun replies() {
        assertEquals(
            "Right now in London it is 12 degrees and partly cloudy. Today's high is 15 and the low is 8. " +
                "There is a 60 percent chance of rain. I recommend an umbrella.",
            skill.fromLoaded(WeatherUi.Ready(london, WeatherDay.NOW)),
        )
        assertEquals(
            "Tomorrow in London: clear, with a high of 16 and a low of 7 degrees. No rain is expected.",
            skill.fromLoaded(WeatherUi.Ready(london, WeatherDay.TOMORROW)),
        )
        assertEquals(
            "Right now in London it is 12 degrees and partly cloudy. The warmest day this week is Friday, at 18 degrees. " +
                "Rain is likely on Tuesday and Wednesday.",
            skill.fromLoaded(WeatherUi.Ready(london, WeatherDay.WEEK)),
        )
        assertEquals(
            "Right now it is 20 degrees and clear. It feels like 15. Today's high is 22 and the low is 12. There is a 30 percent chance of rain.",
            skill.fromLoaded(WeatherUi.Ready(here, WeatherDay.TODAY)),
        )
        // No forecast for tomorrow: what it's like now.
        assertEquals("Right now it is 20 degrees and clear. It feels like 15.", skill.fromLoaded(WeatherUi.Ready(here, WeatherDay.TOMORROW)))
        assertEquals("Right now it is 20 degrees and clear. It feels like 15. It looks dry all week.", skill.fromLoaded(WeatherUi.Ready(here, WeatherDay.WEEK)))
    }

    @Test
    fun repliesWithoutAForecast() {
        assertEquals("I could not find a place called atlantis.", skill.fromLoaded(WeatherUi.NotFound("atlantis", WeatherDay.NOW)))
        assertEquals("I am unable to reach the weather service at the moment.", skill.fromLoaded(WeatherUi.Unavailable(WeatherDay.NOW)))
        assertEquals("I am unable to reach the weather service at the moment.", skill.fromLoaded(WeatherUi.NoFix(WeatherDay.NOW)))
        assertEquals(
            "To report the local weather I require your approximate location. Tap Allow, or ask about a city.",
            skill.fromLoaded(WeatherUi.NeedsLocation(WeatherDay.NOW)),
        )
        assertNull(skill.fromLoaded(WeatherUi.Loading("paris", WeatherDay.NOW)))
    }

    @Test
    fun localWeatherWithoutLocationAccess() = runBlocking {
        assertEquals(WeatherUi.NeedsLocation(WeatherDay.TOMORROW), skill.load(Command.Weather(null, WeatherDay.TOMORROW), imperial = false, located = false))
    }

    @Test
    fun runsNothingAndWaitsForTheForecast() {
        val command = Command.Weather(null, WeatherDay.NOW)
        assertNull((skill.plan(command, null) as Step.Done).confirmation)
        assertNull(skill.reply(command, null))
    }
}
