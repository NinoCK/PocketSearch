package com.bestassistant.skills

import android.app.Application
import com.bestassistant.commands.AlarmTarget
import com.bestassistant.commands.BrightnessChange
import com.bestassistant.commands.Command
import com.bestassistant.commands.CommandParser
import com.bestassistant.commands.MediaAction
import com.bestassistant.commands.RingerMode
import com.bestassistant.commands.SettingsPanel
import com.bestassistant.commands.Switch
import com.bestassistant.commands.VolumeChange
import com.bestassistant.integration.Request
import com.bestassistant.skills.clock.ClockSkills
import com.bestassistant.skills.device.DeviceSkills
import com.bestassistant.skills.integrations.IntegrationSkill
import com.bestassistant.skills.media.MediaSkills
import com.bestassistant.skills.people.PeopleSkills
import com.bestassistant.skills.places.PlaceSkills
import com.bestassistant.skills.reminders.ReminderSkills
import com.bestassistant.skills.routines.routineSkill
import com.bestassistant.skills.search.SearchSkills
import com.fastsearch.data.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Every action command has a skill of its own, and none is left to the old way of running commands. */
class ActionSkillsTest {

    private val texts = StringsXml()
    private val skills: List<Skill<*>> =
        ClockSkills(texts).all +
            DeviceSkills(unused<Application>(), texts, unused()).all +
            MediaSkills(unused<Application>(), texts, unused(), unused()).all +
            PeopleSkills(texts, unused()).all +
            PlaceSkills(unused<Application>(), texts, { AppSettings() }, unused(), unused()).all +
            ReminderSkills(texts, unused()).all +
            SearchSkills(texts) { AppSettings() }.all +
            routineSkill() +
            IntegrationSkill({ emptyList() }, texts)

    private object SomeRequest : Request

    /** One of each command the action skills serve. */
    private val commands = listOf(
        Command.SetAlarm(7, 0), Command.ShowAlarms, Command.SetTimer(60), Command.ShowTimers,
        Command.DismissAlarm(AlarmTarget.All), Command.SnoozeAlarm(), Command.StopTimer,
        Command.Flashlight(Switch.ON), Command.Volume(VolumeChange.Up), Command.Brightness(BrightnessChange.Up),
        Command.Ringer(RingerMode.SILENT), Command.OpenPanel(SettingsPanel.WIFI, null), Command.Battery(), Command.Camera(false),
        Command.Media(MediaAction.PLAY), Command.NowPlaying, Command.LikeSong, Command.Shuffle(true), Command.Repeat(true),
        Command.PlayMusic("jazz", null),
        Command.Call("mom"), Command.DialNumber("123"), Command.Message("mom", null), Command.ShareLocation("mom"),
        Command.Navigate("airport"), Command.SaveParking, Command.FindCar(false),
        Command.Remind(null, null), Command.ShowReminders, Command.CancelReminders,
        Command.WebSearch("x"), Command.YouTubeSearch("x"), Command.OpenApp("x"),
        Command.Routine("Good morning"),
        Command.Integration("tasker", SomeRequest),
    )

    @Test
    fun oneSkillForEachActionCommand() {
        val registry = SkillRegistry(skills)
        assertEquals(commands.size, skills.size)
        for (command in commands) {
            val skill = registry.of(command)
            assertEquals(command.javaClass, skill.type.java)
            assertFalse("$command is still run the old way", skill is LegacySkill<*>)
        }
        assertEquals("ids are unique", skills.size, skills.map { it.id }.toSet().size)
    }

    /** Phrases that another area's matcher finds: "open bluetooth settings" is opening something, before it's a settings screen. */
    @Test
    fun phrasesAcrossAreas() {
        val registry = SkillRegistry(skills)
        for ((phrase, expected) in mapOf(
            "open bluetooth settings" to Command.OpenPanel(SettingsPanel.BLUETOOTH, null),
            "do not disturb" to Command.OpenPanel(SettingsPanel.DND, null),
            "play spotify" to Command.OpenApp("Spotify"),
        )) {
            assertEquals(phrase, expected, CommandParser.parse(phrase, MORNING))
            assertEquals(phrase, expected.javaClass, registry.of(expected).type.java)
        }
    }
}
