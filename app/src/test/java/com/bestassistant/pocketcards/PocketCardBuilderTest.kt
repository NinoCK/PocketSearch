package com.bestassistant.pocketcards

import com.bestassistant.parking.Parking
import com.bestassistant.reminders.Reminder
import com.bestassistant.routines.Routine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PocketCardBuilderTest {

    private val words = object : CardWords {
        override val remindersTitle = "Reminders"
        override val noReminders = "No reminders set"
        override val plainReminder = "Reminder"
        override val parkingTitle = "Parking"
        override val noParking = "No parking spot saved yet"
        override val navigate = "Navigate"
        override val clear = "Clear"
        override val routinesTitle = "Routines"
        override val noRoutines = "No routines yet"
        override fun remindersCount(count: Int) = "$count reminders"
        override fun routinesCount(count: Int) = "$count routines"
        override fun reminderAt(epochMillis: Long) = "at $epochMillis"
        override fun parkedAt(epochMillis: Long) = "Parked $epochMillis"
    }
    private val builder = PocketCardBuilder(words)

    @Test
    fun `there are always the three cards, in order`() {
        assertEquals(listOf("reminders", "parking", "routines"), builder.build(emptyList(), null, emptyList()).map { it.id })
    }

    @Test
    fun `reminders show text and time, at most five lines, and say how many in all`() {
        val reminders = (1..7).map { Reminder(it, it * 1000L, if (it == 1) null else "item $it") }
        val card = builder.remindersCard(reminders)
        assertEquals("7 reminders", card.subtitle)
        assertEquals(5, card.lines.size)
        assertEquals(CardLine("Reminder", "at 1000", CardTap.Ask("show my reminders")), card.lines[0])
        assertEquals("item 2", card.lines[1].text)
        assertEquals(CardTap.Ask("show my reminders"), card.tap)
    }

    @Test
    fun `no reminders gives the empty line and no rows`() {
        val card = builder.remindersCard(emptyList())
        assertTrue(card.lines.isEmpty())
        assertNull(card.subtitle)
        assertEquals("No reminders set", card.empty)
    }

    @Test
    fun `a saved spot has a line and the navigate and clear buttons`() {
        val card = builder.parkingCard(Parking.Spot(37.97, 23.72, 12f, 5000L))
        assertEquals(listOf(CardLine("Parked 5000", tap = CardTap.Navigate(37.97, 23.72))), card.lines)
        assertEquals(listOf(CardAction("Navigate", CardTap.Navigate(37.97, 23.72)), CardAction("Clear", CardTap.ClearParking)), card.actions)
    }

    @Test
    fun `no spot gives the empty line and no buttons`() {
        val card = builder.parkingCard(null)
        assertTrue(card.lines.isEmpty())
        assertTrue(card.actions.isEmpty())
        assertEquals("No parking spot saved yet", card.empty)
    }

    @Test
    fun `routines become up to four buttons that run them, unusable ones left out`() {
        val routines = listOf(
            Routine("a", listOf("good morning"), listOf("weather today")),
            Routine("empty", listOf("nothing"), emptyList()),
            Routine("b", listOf("leaving"), listOf("alarm 7am")),
            Routine("c", listOf("bedtime"), listOf("torch off")),
            Routine("d", listOf("work"), listOf("volume up")),
            Routine("e", listOf("fifth"), listOf("volume down")),
        )
        val card = builder.routinesCard(routines)
        assertEquals("5 routines", card.subtitle)
        assertEquals(listOf("Good morning", "Leaving", "Bedtime", "Work"), card.actions.map { it.label })
        assertEquals(CardTap.RunRoutine("a"), card.actions[0].tap)
        assertFalse(card.actions.any { it.tap == CardTap.RunRoutine("empty") })
    }

    @Test
    fun `only the home app may read`() {
        assertTrue(isHomeApp("io.github.ninock.pocketlauncher", "io.github.ninock.pocketlauncher"))
        assertFalse(isHomeApp("com.other", "io.github.ninock.pocketlauncher"))
        assertFalse(isHomeApp("android", "android"))
        assertFalse(isHomeApp(null, "io.github.ninock.pocketlauncher"))
        assertFalse(isHomeApp("com.other", null))
    }
}
