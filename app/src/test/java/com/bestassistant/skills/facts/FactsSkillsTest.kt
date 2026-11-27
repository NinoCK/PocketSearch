package com.bestassistant.skills.facts

import com.bestassistant.commands.ChanceKind
import com.bestassistant.commands.Command
import com.bestassistant.commands.UnitConverter
import com.bestassistant.commands.route.CommandRouter
import com.bestassistant.commands.route.MatcherOrder
import com.bestassistant.commands.route.Utterance
import com.bestassistant.integration.Step
import com.bestassistant.integrations.homeassistant.HomeAssistantIntegration
import com.bestassistant.integrations.homeassistant.HomeRequests
import com.bestassistant.skills.FakeHost
import com.fastsearch.assist.CurrencyUi
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import kotlin.random.Random

/** The time, units, currencies, dates and chance: what finds them, and what PocketSearch says. */
class FactsSkillsTest {

    /** Saturday 17 Oct 2026, 08:15 in the morning. */
    private val morning = LocalDateTime.of(2026, 10, 17, 8, 15)
    private val today = morning.toLocalDate()
    private val host = FakeHost()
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
        assertEquals(Command.Clock(null, null), parse("what time is it"))
        assertEquals(Command.Clock(null, null), parse("what's the date today"))
        assertEquals(Command.Clock(null, null), parse("what day is it"))
        assertEquals(ZoneId.of("Asia/Tokyo"), (parse("time in tokyo") as Command.Clock).zone)
        assertEquals(ZoneId.of("America/New_York"), (parse("what time is it in new york") as Command.Clock).zone)
        assertEquals(ZoneId.of("America/Los_Angeles"), (parse("sf time") as Command.Clock).zone)
        assertTrue(parse("5 km to miles") is Command.Convert)
        assertTrue(parse("what is 5 km in miles") is Command.Convert)
        assertTrue(parse("10 pounds in kg") is Command.Convert)
        assertTrue(parse("how many ounces in a pound") is Command.Convert)
        assertEquals(Command.Currency(100.0, "USD", "EUR"), parse("100 dollars in euros"))
        assertEquals(Command.Currency(100.0, "USD", "EUR"), parse("convert $100 to euros"))
        assertEquals(Command.Currency(50.0, "EUR", "GBP"), parse("50€ to £"))
        assertEquals(Command.Currency(1.0, "EUR", "JPY"), parse("how many yen in a euro"))
        assertEquals(Command.Currency(20.0, "GBP", "USD"), parse("how many dollars is 20 pounds"))
        assertEquals(Command.Currency(1500.0, "EUR", "TRY"), parse("1,500 euros to turkish lira"))
        assertTrue(parse("how to say hello in french") !is Command.Currency)
        assertEquals(Command.DaysUntil(LocalDate.of(2026, 12, 25), "Christmas"), parse("how many days until Christmas"))
        assertEquals(Command.DaysUntil(LocalDate.of(2026, 12, 25), "Christmas", weeks = true), parse("how many weeks until christmas"))
        assertEquals(Command.DaysUntil(LocalDate.of(2026, 1, 1), "New Year's Day", since = true), parse("how many days since new year's day"))
        assertEquals(Command.DaysUntil(LocalDate.of(2027, 5, 2), "Easter"), parse("when is easter"))
        assertEquals(Command.WhatDay(LocalDate.of(2027, 3, 3), null), parse("what day is March 3rd"))
        assertEquals(Command.WhatDay(LocalDate.of(2026, 12, 25), "Christmas"), parse("what day does christmas fall on"))
        assertEquals(Command.WhatDay(LocalDate.of(2026, 11, 7), null), parse("what's the date in 3 weeks"))
        assertEquals(Command.Chance(ChanceKind.Coin), parse("flip a coin"))
        assertEquals(Command.Chance(ChanceKind.Dice(2, 6)), parse("roll two dice"))
        assertEquals(Command.Chance(ChanceKind.Dice(1, 20)), parse("roll a d20"))
        assertEquals(Command.Chance(ChanceKind.Number(1, 10)), parse("pick a number from 1 to 10"))
        assertEquals(Command.Chance(ChanceKind.Number(1, 100)), parse("pick a random number between one and a hundred"))
        assertEquals(Command.Chance(ChanceKind.Number(5, 50)), parse("random number between 50 and 5"))
    }

    @Test
    fun theSkillsNameTheirMatchers() {
        assertEquals(listOf("clock"), ClockSkill(host).matchers.map { it.id })
        assertEquals(listOf("conversion"), ConvertSkill(host).matchers.map { it.id })
        assertEquals(listOf("currency"), CurrencySkill(host).matchers.map { it.id })
        assertEquals(listOf("dates"), DaysUntilSkill(host).matchers.map { it.id })
        assertEquals(emptyList<String>(), WhatDaySkill(host).matchers.map { it.id })
        assertEquals(listOf("chance"), ChanceSkill(host).matchers.map { it.id })
        val dates = DaysUntilSkill(host).matchers.single()
        assertEquals(Command.WhatDay(LocalDate.of(2027, 3, 3), null), dates.match(Utterance("what day is March 3rd", morning)))
        assertEquals(Command.DaysUntil(LocalDate.of(2026, 12, 25), "Christmas"), dates.match(Utterance("how many days until Christmas", morning)))
        assertEquals(Command.Chance(ChanceKind.Coin), ChanceSkill(host).matchers.single().match(Utterance("heads or tails", morning)))
        assertEquals(Command.Currency(100.0, "USD", "EUR"), CurrencySkill(host).matchers.single().match(Utterance("100 dollars in euros", morning)))
    }

    @Test
    fun clockReplies() {
        val clock = ClockSkill(host, date = { "Saturday, October 17" })
        val now = Instant.parse("2026-10-17T05:15:00Z")
        val athens = ZoneId.of("Europe/Athens")
        assertEquals("It is 8:15 on Saturday, October 17.", clock.spoken(Command.Clock(null, null), now, athens))
        assertEquals("It is 14:15 in Tokyo. That is 6 hours ahead of you.", clock.spoken(Command.Clock(ZoneId.of("Asia/Tokyo"), "Tokyo"), now, athens))
        assertEquals("It is 1:15 in New York. That is 7 hours behind you.", clock.spoken(Command.Clock(ZoneId.of("America/New_York"), "New York"), now, athens))
        assertEquals(
            "It is 10:45 in Mumbai. That is 2 hours and 30 minutes ahead of you.",
            clock.spoken(Command.Clock(ZoneId.of("Asia/Kolkata"), "Mumbai"), now, athens),
        )
        assertEquals("It is 8:15 in Europe/Athens. That is the same time as here.", clock.spoken(Command.Clock(athens, null), now, athens))
    }

    @Test
    fun conversionReplies() {
        val convert = ConvertSkill(host)
        val km = UnitConverter.parse("5 km to miles")!!
        assertEquals("${km.formattedAmount()} kilometers is ${km.formattedResult()} miles.", convert.reply(Command.Convert(km), null))
        val kg = UnitConverter.parse("1 kg in grams")!!
        assertEquals("1 kilogram is ${kg.formattedResult()} grams.", convert.reply(Command.Convert(kg), null))
    }

    @Test
    fun currencyReplies() {
        val currency = CurrencySkill(host)
        val dollars = Command.Currency(100.0, "USD", "EUR")
        val date = LocalDate.of(2026, 10, 16)
        assertEquals("100 US dollars is 88.87 euros.", currency.fromLoaded(dollars, CurrencyUi.Ready(dollars, 88.87, date)))
        assertEquals("1 euro is 1.09 US dollars.", currency.fromLoaded(Command.Currency(1.0, "EUR", "USD"), CurrencyUi.Ready(Command.Currency(1.0, "EUR", "USD"), 1.0912, date)))
        // Still showing the amount typed before.
        assertNull(currency.fromLoaded(Command.Currency(1000.0, "USD", "EUR"), CurrencyUi.Ready(dollars, 88.87, date)))
        val krona = Command.Currency(5.0, "USD", "ISK")
        assertEquals("The European Central Bank publishes no rate between USD and ISK.", currency.fromLoaded(krona, CurrencyUi.Unsupported(krona)))
        assertEquals(
            "I am unable to reach the European Central Bank for exchange rates at the moment.",
            currency.fromLoaded(dollars, CurrencyUi.Unavailable),
        )
        assertNull(currency.fromLoaded(dollars, CurrencyUi.Loading(dollars)))
        assertEquals("1,234.50", host.texts.money(1234.5))
        assertEquals("100", host.texts.money(100.0))
    }

    @Test
    fun dateReplies() {
        val until = DaysUntilSkill(host)
        val christmas = LocalDate.of(2026, 12, 25)
        assertEquals("Christmas is in 69 days, on Friday, 25 December.", until.spoken(Command.DaysUntil(christmas, "christmas"), today))
        assertEquals("Christmas is in 9 weeks and 6 days, on Friday, 25 December.", until.spoken(Command.DaysUntil(christmas, "christmas", weeks = true), today))
        assertEquals(
            "New Year's Day was 289 days ago, on Thursday, 1 January.",
            until.spoken(Command.DaysUntil(LocalDate.of(2026, 1, 1), "New Year's Day", since = true), today),
        )
        assertEquals("That is tomorrow, Sunday, 18 October.", until.spoken(Command.DaysUntil(LocalDate.of(2026, 10, 18), null), today))
        assertEquals("My birthday is today!", until.spoken(Command.DaysUntil(today, "my birthday"), today))
        assertEquals("There are 137 days until Wednesday, 3 March 2027.", until.spoken(Command.DaysUntil(LocalDate.of(2027, 3, 3), null), today))
        val whatDay = WhatDaySkill(host)
        assertEquals("3 March 2027 is a Wednesday.", whatDay.spoken(Command.WhatDay(LocalDate.of(2027, 3, 3), null), today))
        assertEquals("Christmas is on Friday, 25 December.", whatDay.spoken(Command.WhatDay(christmas, "christmas"), today))
    }

    /** Comes up with [ints] in turn, and heads (or tails) for a coin. */
    private class FixedRandom(private val heads: Boolean, vararg ints: Int) : Random() {
        private val next = ints.toMutableList()
        val asked = mutableListOf<Pair<Int, Int>>()

        override fun nextBits(bitCount: Int): Int = error("Not used")
        override fun nextBoolean(): Boolean = heads
        override fun nextInt(from: Int, until: Int): Int {
            asked += from to until
            return next.removeAt(0)
        }
    }

    @Test
    fun chanceIsDecidedWhenItRuns() {
        assertEquals(Step.Done("Heads", spoken = "It is heads."), ChanceSkill(host, FixedRandom(heads = true)).plan(Command.Chance(ChanceKind.Coin), null))
        assertEquals(Step.Done("Tails", spoken = "It is tails."), ChanceSkill(host, FixedRandom(heads = false)).plan(Command.Chance(ChanceKind.Coin), null))
        val die = FixedRandom(true, 4)
        assertEquals(Step.Done("4", spoken = "You rolled a 4."), ChanceSkill(host, die).plan(Command.Chance(ChanceKind.Dice()), null))
        assertEquals(listOf(1 to 7), die.asked)
        assertEquals(
            Step.Done("3 + 5 = 8", spoken = "You rolled 3 and 5, for a total of 8."),
            ChanceSkill(host, FixedRandom(true, 3, 5)).plan(Command.Chance(ChanceKind.Dice(2, 6)), null),
        )
        val number = FixedRandom(true, 7)
        assertEquals(Step.Done("7", spoken = "Your number is 7."), ChanceSkill(host, number).plan(Command.Chance(ChanceKind.Number(1, 10)), null))
        assertEquals(listOf(1 to 11), number.asked)
        assertNull(ChanceSkill(host).reply(Command.Chance(ChanceKind.Coin), null))
    }
}
