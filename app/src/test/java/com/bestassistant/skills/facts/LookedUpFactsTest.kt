package com.bestassistant.skills.facts

import com.bestassistant.commands.Command
import com.bestassistant.commands.WeatherDay
import com.bestassistant.run.InfoReplies
import com.bestassistant.skills.FakeHost
import com.bestassistant.skills.places.ShortAddress
import com.bestassistant.skills.places.WhereAmISkill
import com.bestassistant.skills.places.Whereabouts
import com.bestassistant.skills.replyTo
import com.bestassistant.weather.DayForecast
import com.bestassistant.weather.Forecast
import com.fastsearch.assist.FactUi
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.lang.reflect.Proxy
import java.time.LocalDate
import java.time.LocalDateTime

/** Sunrise and sunset, where the phone is, and "say that again". */
class LookedUpFactsTest {

    private val saturday = LocalDate.of(2026, 10, 17)

    private fun day(date: LocalDate, polar: Boolean = false) = DayForecast(
        date, 0, 20.0, 10.0, null,
        sunrise = if (polar) null else date.atTime(7, 37),
        sunset = if (polar) null else date.atTime(18, 45),
    )

    /** Only what these skills ask for. */
    private class Sources(val time: LocalDateTime, val days: List<DayForecast>, val located: Boolean = true) {
        val fake = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(InfoReplies.Sources::class.java)) { _, method, args ->
            when {
                method.name == "hasLocation" || method.name == "hasPreciseLocation" -> located
                method.name == "getImperial" -> false
                method.name == "here" -> 37.98 to 23.73
                method.name == "forecast" -> Forecast(args[2] as String?, 20.0, 20.0, 0, true, 5.0, 50, days, false, time)
                else -> error("Not used by this test: ${method.name}")
            }
        } as InfoReplies.Sources
    }

    private fun sun(time: LocalDateTime, polar: Boolean = false, located: Boolean = true) =
        SunSkill(FakeHost(lookups = Sources(time, listOf(day(saturday, polar), day(saturday.plusDays(1), polar)), located).fake))

    private fun said(skill: SunSkill, c: Command.Sun) = runBlocking { skill.answer(c) }

    @Test
    fun sunriseAndSunset() {
        val morning = saturday.atTime(8, 15)
        assertEquals("Sunset is at 18:45 today.", said(sun(morning), Command.Sun(rises = false)))
        // Already up: the next one.
        assertEquals("Sunrise is at 7:37 tomorrow.", said(sun(morning), Command.Sun(rises = true)))
        assertEquals("Sunrise is at 7:37 today.", said(sun(morning), Command.Sun(rises = true, day = WeatherDay.TODAY)))
        assertEquals("Sunset is at 18:45 tomorrow.", said(sun(morning), Command.Sun(rises = false, day = WeatherDay.TOMORROW)))
        assertEquals("The sun doesn't set there that day.", said(sun(morning, polar = true), Command.Sun(rises = false)))
    }

    @Test
    fun withoutLocation() = runBlocking {
        val skill = sun(saturday.atTime(8, 15), located = false)
        val c = Command.Sun(rises = false)
        assertEquals(FactUi.NeedsLocation(c), skill.load(c, located = false))
        // An answer to an earlier question isn't read out for this one.
        assertNull(skill.fromLoaded(c, FactUi.Ready(Command.WhereAmI, "", "", "You are at home.")))
    }

    @Test
    fun whereTheUserIs() {
        fun said(found: Whereabouts.Found) = runBlocking {
            WhereAmISkill(FakeHost(lookups = Sources(saturday.atTime(8, 15), emptyList()).fake)) { found }.answer(Command.WhereAmI)
        }
        val address = ShortAddress("Ermou 12, Athens", "Ermou 12, Athens 105 63, Greece")
        assertEquals("You are at Ermou 12, Athens.", said(Whereabouts.Found.At(address, rough = false)))
        assertEquals("You are around Plaka, Athens.", said(Whereabouts.Found.At(ShortAddress("Plaka, Athens", null), rough = true)))
        // Found with approximate location, then precise was allowed: waits for the better answer.
        val skill = WhereAmISkill(FakeHost(lookups = Sources(saturday.atTime(8, 15), emptyList()).fake)) { Whereabouts.Found.NoFix }
        assertNull(skill.fromLoaded(Command.WhereAmI, FactUi.Ready(Command.WhereAmI, "", "", "You are around Athens.", precise = false)))
        assertEquals("I am unable to find where you are right now. Is location turned on?", said(Whereabouts.Found.NoFix))
    }

    @Test
    fun shortAddresses() {
        fun short(line: String?, street: String?, number: String?, area: String?, city: String?, rough: Boolean = false) =
            ShortAddress.of(line, street, number, area, city, "Greece", rough)?.short
        // The number goes where that country puts it.
        assertEquals("Ermou 12, Athens", short("Ermou 12, Athens 105 63, Greece", "Ermou", "12", "Plaka", "Athens"))
        assertEquals("10 Main Street, Boston", short("10 Main Street, Boston, MA", "Main Street", "10", null, "Boston"))
        assertEquals("Ermou 12, Athens", short(null, "Ermou", "12", null, "Athens"))
        assertEquals("Plaka, Athens", short("Ermou 12, Athens 105 63, Greece", "Ermou", "12", "Plaka", "Athens", rough = true))
        assertEquals("Plaka, Athens", short("Athens 105 63, Greece", null, null, "Plaka", "Athens"))
        assertEquals("Greece", short(null, null, null, null, null))
        assertNull(ShortAddress.of(null, null, null, null, null, null, rough = false))
    }

    @Test
    fun sayThatAgain() {
        val host = FakeHost()
        assertEquals("I haven't said anything yet.", SayAgainSkill(host).replyTo(Command.SayAgain))
        host.lastSaid = "Sunset is at 18:45 today."
        assertEquals("Sunset is at 18:45 today.", SayAgainSkill(host).replyTo(Command.SayAgain))
    }
}
