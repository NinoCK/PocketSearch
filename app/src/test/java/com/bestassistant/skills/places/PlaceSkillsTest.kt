package com.bestassistant.skills.places

import android.app.Application
import com.bestassistant.commands.Command
import com.bestassistant.commands.NavigationApp
import com.bestassistant.commands.SavedPlace
import com.bestassistant.skills.StringsXml
import com.bestassistant.skills.assertPhrases
import com.bestassistant.skills.assertSearches
import com.bestassistant.skills.replyTo
import com.bestassistant.skills.unused
import com.fastsearch.data.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class PlaceSkillsTest {

    private val places = PlaceSkills(unused<Application>(), StringsXml(), { AppSettings() }, unused(), unused())
    private val words = places.words

    @Test
    fun phrases() = assertPhrases(
        places.all,
        mapOf(
            "remember where I parked" to Command.SaveParking,
            "I parked here" to Command.SaveParking,
            "take me to my car" to Command.FindCar(directions = true),
            "navigate back to my car" to Command.FindCar(directions = true),
            "where did I park" to Command.FindCar(directions = false),
            "where's my car" to Command.FindCar(directions = false),
            "navigate to the airport" to Command.Navigate("airport"),
            "take me to eiffel tower" to Command.Navigate("eiffel tower"),
            "let's go to the airport" to Command.Navigate("airport"),
            "show berlin on the map" to Command.Navigate("berlin", map = true),
            "take me home" to Command.Navigate("home", SavedPlace.HOME),
            "hey pocket, take me home please" to Command.Navigate("home", SavedPlace.HOME),
            "drive home" to Command.Navigate("home", SavedPlace.HOME),
            "directions to the office" to Command.Navigate("work", SavedPlace.WORK),
            "take me home with waze" to Command.Navigate("home", SavedPlace.HOME, NavigationApp.WAZE),
            "navigate to work using google maps" to Command.Navigate("work", SavedPlace.WORK, NavigationApp.GOOGLE_MAPS),
            "waze to the airport" to Command.Navigate("airport", app = NavigationApp.WAZE),
        ),
    )

    @Test
    fun nearMisses() = assertSearches("drive", "drive files", "ways to save money", "where is the liver")

    @Test
    fun replies() {
        assertEquals("Plotting a course to airport.", places.navigate.replyTo(Command.Navigate("airport")))
        assertEquals("Plotting a course home.", places.navigate.replyTo(Command.Navigate("home", SavedPlace.HOME)))
        assertEquals("Plotting a course to work.", places.navigate.replyTo(Command.Navigate("work", SavedPlace.WORK)))
        assertEquals("Here is berlin on the map.", places.navigate.replyTo(Command.Navigate("berlin", map = true)))
        assertEquals("Plotting a walking course to your car. ", places.findCar.replyTo(Command.FindCar(directions = true)))
        // Said by its step, which knows how exact the spot is.
        assertNull(places.saveParking.replyTo(Command.SaveParking))
    }

    @Test
    fun whatStepsSay() {
        val day = LocalDate.of(2026, 10, 3)
        assertEquals("You parked a moment ago.", words.parkedAgo(0, day))
        assertEquals("You parked 45 minutes ago.", words.parkedAgo(45, day))
        assertEquals("You parked 5 hours ago.", words.parkedAgo(5 * 60 + 20, day))
        assertEquals("You parked on 3 October.", words.parkedAgo(3 * 24 * 60, day))
        assertEquals("Here is your car. You parked 45 minutes ago.", words.findCar(directions = false, words.parkedAgo(45, day)))
        assertEquals("Parking spot logged. I shall remember where you left the car.", words.parkedReply(roughMeters = null))
        assertEquals(
            "Parking spot logged, though only to within about 250 meters. Allowing precise location would help.",
            words.parkedReply(roughMeters = 250),
        )
        assertEquals(
            "I do not know where home is yet. Add your home address in PocketSearch settings, under Connections.",
            words.noAddress(SavedPlace.HOME),
        )
    }
}
