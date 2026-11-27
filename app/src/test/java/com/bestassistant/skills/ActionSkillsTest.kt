package com.bestassistant.skills

import com.bestassistant.commands.AlarmTarget
import com.bestassistant.commands.BrightnessChange
import com.bestassistant.commands.Command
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
import com.bestassistant.skills.routines.RoutineSkill
import com.bestassistant.skills.search.SearchSkills
import org.junit.Assert.assertEquals
import org.junit.Test

/** The actions and integrations are skills of the app's own list, one each, as the information requests are. */
class ActionSkillsTest {

    private val host = FakeHost()
    private val builtIn = SkillRegistry(builtInSkills(host))

    /** The action skills, by area. */
    private val areas: List<Skill<*>> =
        ClockSkills(host).all + DeviceSkills(host).all + MediaSkills(host).all + PeopleSkills(host).all +
            PlaceSkills(host).all + ReminderSkills(host).all + SearchSkills(host).all + RoutineSkill(host) + IntegrationSkill(host)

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
    fun theAppServesEachActionWithItsAreasSkill() {
        val byArea = SkillRegistry(areas)
        assertEquals(commands.size, areas.size)
        for (command in commands) {
            assertEquals("$command", byArea.of(command).id, builtIn.of(command).id)
        }
        assertEquals("ids are unique", builtIn.all.size, builtIn.all.map { it.id }.toSet().size)
    }

    /** Phrases that another area's matcher finds: "open bluetooth settings" is opening something, before it's a settings screen. */
    @Test
    fun phrasesAcrossAreas() {
        for ((phrase, expected) in mapOf(
            "open bluetooth settings" to Command.OpenPanel(SettingsPanel.BLUETOOTH, null),
            "play spotify" to Command.OpenApp("Spotify"),
        )) {
            assertEquals(phrase, expected, WITH_HOME_ASSISTANT.parse(phrase, MORNING))
            assertEquals(phrase, expected.javaClass, builtIn.of(expected).type.java)
        }
    }
}
