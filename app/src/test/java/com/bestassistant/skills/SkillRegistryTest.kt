package com.bestassistant.skills

import com.bestassistant.commands.AlarmTarget
import com.bestassistant.commands.BrightnessChange
import com.bestassistant.commands.ChanceKind
import com.bestassistant.commands.Command
import com.bestassistant.commands.MediaAction
import com.bestassistant.commands.RingerMode
import com.bestassistant.commands.SettingsPanel
import com.bestassistant.commands.Switch
import com.bestassistant.commands.UnitConverter
import com.bestassistant.commands.VolumeChange
import com.bestassistant.commands.WeatherDay
import com.bestassistant.integration.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SkillRegistryTest {

    private val skills = builtInSkills(FakeHost())
    private val registry = SkillRegistry(skills)

    /** Every kind of command: they are all nested in [Command]. */
    private val commandTypes: List<Class<*>> =
        Command::class.java.declaredClasses.filter { Command::class.java.isAssignableFrom(it) }

    @Test
    fun everyCommandHasOneSkill() {
        assertTrue(Command.Weather::class.java in commandTypes && Command.NextEvent::class.java in commandTypes)
        for (type in commandTypes) {
            assertEquals("skills serving ${type.simpleName}", 1, skills.count { it.type.java == type })
        }
        assertEquals("skills serving something that isn't a command", 0, skills.count { it.type.java !in commandTypes })
    }

    /** One of each command, to ask the registry about. */
    private val samples = listOf(
        Command.SetAlarm(7, 0), Command.ShowAlarms, Command.SetTimer(60), Command.ShowTimers,
        Command.DismissAlarm(AlarmTarget.All), Command.SnoozeAlarm(), Command.StopTimer, Command.Battery(),
        Command.DaysUntil(LocalDate.of(2026, 12, 25), "christmas"), Command.WhatDay(LocalDate.of(2027, 3, 3), null),
        Command.Chance(ChanceKind.Coin), Command.Currency(100.0, "USD", "EUR"), Command.Define("serendipity"),
        Command.Spell("necessary"), Command.Agenda(LocalDate.of(2026, 10, 17)), Command.NextEvent,
        Command.AddEvent("dentist", null), Command.Brightness(BrightnessChange.Up), Command.Ringer(RingerMode.SILENT),
        Command.Routine("good morning"), Command.MissedCalls, Command.CallBack(), Command.Flashlight(Switch.ON),
        Command.Volume(VolumeChange.Up), Command.Media(MediaAction.PLAY), Command.NowPlaying, Command.LikeSong,
        Command.Shuffle(true), Command.Repeat(true), Command.Weather(null, WeatherDay.NOW), Command.Clock(null, null),
        Command.Convert(UnitConverter.parse("5 km in miles")!!), Command.Call("mom"), Command.DialNumber("123"),
        Command.Message("alex", null), Command.OpenApp("spotify"), Command.PlayMusic("iron maiden", null),
        Command.Lookup("quasar"), Command.Navigate("airport"), Command.WebSearch("flights"), Command.YouTubeSearch("cats"),
        Command.Remind("call mom", null), Command.ShowReminders, Command.CancelReminders,
        Command.NameDays(LocalDate.of(2026, 10, 17)), Command.NameDay("eleni"), Command.SaveParking, Command.FindCar(true),
        Command.ShareLocation("alex"), Command.Integration("homeassistant", object : Request {}), Command.Camera(false),
        Command.OpenPanel(SettingsPanel.WIFI, null), Command.Sun(rises = false), Command.SayAgain, Command.WhereAmI,
    )

    /** What `Command`'s own flags said before they moved into the skills. */
    @Test
    fun flagsAreWhatTheyWere() {
        assertEquals(commandTypes.toSet(), samples.map { it.javaClass }.toSet())
        val information = setOf(
            Command.Weather::class, Command.Clock::class, Command.Convert::class, Command.Lookup::class, Command.NameDays::class,
            Command.NameDay::class, Command.Battery::class, Command.DaysUntil::class, Command.WhatDay::class, Command.Currency::class,
            Command.Define::class, Command.Spell::class, Command.Agenda::class, Command.NextEvent::class, Command.MissedCalls::class,
            Command.Sun::class, Command.SayAgain::class, Command.WhereAmI::class,
        )
        val contact = setOf(Command.Call::class, Command.Message::class, Command.ShareLocation::class)
        val media = setOf(Command.NowPlaying::class, Command.LikeSong::class, Command.Shuffle::class, Command.Repeat::class)
        val location = setOf(Command.SaveParking::class, Command.ShareLocation::class, Command.Sun::class, Command.WhereAmI::class)
        val calendar = setOf(Command.Agenda::class, Command.NextEvent::class, Command.AddEvent::class)
        val callLog = setOf(Command.MissedCalls::class, Command.CallBack::class)
        for (c in samples) {
            val type = c::class
            val name = type.java.simpleName
            assertEquals("$name isInformation", type in information, c.isInformation(registry))
            assertEquals("$name needsContact", type in contact, c.needsContact(registry))
            assertEquals("$name isSelfContained", type !in contact && type != Command.OpenApp::class && type !in information, c.isSelfContained(registry))
            assertEquals("$name isConfident", type != Command.OpenApp::class && type !in contact, c.isConfident(registry))
            assertEquals("$name usesMediaSession", type in media, c.usesMediaSession(registry))
            assertEquals("$name needsLocation", type in location, c.needsLocation(registry))
            assertEquals("$name needsCalendar", type in calendar, c.needsCalendar(registry))
            assertEquals("$name needsCallLog", type in callLog, c.needsCallLog(registry))
        }
        assertEquals(setOf(Requirement.CALENDAR_READ, Requirement.CALENDAR_WRITE), registry.needs(Command.AddEvent(null, null)))
        assertEquals(setOf(Requirement.NOTIFICATIONS), registry.needs(Command.Remind(null, null)))
    }
}
