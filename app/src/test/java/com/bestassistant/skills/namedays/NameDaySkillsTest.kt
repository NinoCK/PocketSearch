package com.bestassistant.skills.namedays

import com.bestassistant.commands.Command
import com.bestassistant.commands.route.CommandRouter
import com.bestassistant.commands.route.MatcherOrder
import com.bestassistant.commands.route.Utterance
import com.bestassistant.integration.Step
import com.bestassistant.integrations.homeassistant.HomeAssistantIntegration
import com.bestassistant.integrations.homeassistant.HomeRequests
import com.bestassistant.skills.FakeHost
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

/** Name days: what finds them, and what PocketSearch says. */
class NameDaySkillsTest {

    /** Saturday 17 Oct 2026, 08:15 in the morning. */
    private val morning = LocalDateTime.of(2026, 10, 17, 8, 15)
    private val today = morning.toLocalDate()
    private val host = FakeHost()
    private val nameDays = NameDaysSkill(host)
    private val nameDay = NameDaySkill(host)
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
        assertEquals(Command.NameDays(today), parse("who celebrates today"))
        assertEquals(Command.NameDays(today), parse("whose name day is it today"))
        assertEquals(Command.NameDays(today.plusDays(1)), parse("name days tomorrow"))
        assertEquals(Command.NameDays(today), parse("name days"))
        assertEquals(Command.NameDay("Eleni"), parse("when is Eleni's name day"))
        assertEquals(Command.NameDay("Eleni"), parse("when is eleni's name day"))
        assertEquals(Command.NameDay("George"), parse("when does george celebrate"))
        assertEquals(Command.NameDay("Maria"), parse("name day of maria"))
    }

    @Test
    fun theSkillsNameTheirMatcher() {
        assertEquals(listOf("nameDays"), nameDays.matchers.map { it.id })
        assertEquals(emptyList<String>(), nameDay.matchers.map { it.id })
        val matcher = nameDays.matchers.single()
        assertEquals(Command.NameDays(today), matcher.match(Utterance("who celebrates today", morning)))
        assertEquals(Command.NameDay("Maria"), matcher.match(Utterance("name day of maria", morning)))
        assertNull(matcher.match(Utterance("what time is it", morning)))
    }

    @Test
    fun whenANameIsCelebrated() {
        assertEquals("The name Eleni is celebrated on 21 May.", nameDay.spoken(Command.NameDay("Eleni"), today))
        assertEquals("The name Anna is celebrated on 9 December and on 25 July.", nameDay.spoken(Command.NameDay("Άννα"), today))
        assertEquals("Eleni celebrates today. Many happy returns!", nameDay.spoken(Command.NameDay("Eleni"), LocalDate.of(2027, 5, 21)))
        assertEquals("I could not find the name Qwerty in the Greek name-day calendar.", nameDay.spoken(Command.NameDay("Qwerty"), today))
    }

    @Test
    fun whoCelebratesOnADay() {
        val may21 = LocalDate.of(2026, 5, 21)
        val onTheDay = nameDays.spoken(Command.NameDays(may21), may21)
        assertTrue(onTheDay, onTheDay.startsWith("Today, the name days are: ") && onTheDay.endsWith("."))
        assertTrue(onTheDay, "Konstantinos" in onTheDay && "Eleni" in onTheDay && " and " in onTheDay)
        assertTrue(nameDays.spoken(Command.NameDays(may21), may21.minusDays(1)).startsWith("Tomorrow, the name days are: "))
        assertTrue(nameDays.spoken(Command.NameDays(may21), may21.minusDays(2)).startsWith("On 21 May, the name days are: "))
        assertEquals("on 20 October", host.texts.nameDayWhen(LocalDate.of(2026, 10, 20), today, capital = false))
        assertEquals("Konstantinos", nameShown("Κωνσταντίνος"))
    }

    @Test
    fun answersRunNothing() {
        assertNull((nameDays.plan(Command.NameDays(today), null) as Step.Done).confirmation)
        assertNull((nameDay.plan(Command.NameDay("Eleni"), null) as Step.Done).confirmation)
    }
}
