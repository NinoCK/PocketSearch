package com.bestassistant.commands

import com.bestassistant.integrations.homeassistant.DeviceKind
import com.bestassistant.integrations.homeassistant.DeviceSetting
import com.bestassistant.integrations.homeassistant.DeviceVerb
import com.bestassistant.integrations.homeassistant.HomeAction
import com.bestassistant.integrations.homeassistant.HomeAssistantIntegration
import com.bestassistant.integrations.homeassistant.HomeGroup
import com.bestassistant.integrations.homeassistant.HomeRequest
import com.bestassistant.integrations.homeassistant.HomeRequests
import com.bestassistant.integrations.homeassistant.HomeSettings
import com.bestassistant.integrations.homeassistant.NumberUnit
import com.bestassistant.integrations.homeassistant.SettingValue
import com.bestassistant.integrations.jellyfin.ControlRequest
import com.bestassistant.integrations.jellyfin.JellyfinIntegration
import com.bestassistant.integrations.jellyfin.JellyfinRequests
import com.bestassistant.integrations.jellyfin.Library
import com.bestassistant.integrations.jellyfin.PlayRequest
import com.bestassistant.integrations.jellyfin.SeekRequest
import com.bestassistant.integrations.jellyfin.SubtitleRequest
import com.bestassistant.integrations.tasker.TaskRequest
import com.bestassistant.integrations.tasker.TaskRequests
import com.bestassistant.integrations.tasker.TaskerIntegration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDateTime

/**
 * What the parser makes of what was said with integrations installed: their requests, and
 * PocketSearch's own that stay its own. In the app rather than in :core with the parser's other
 * tests, because the integrations are Android modules.
 */
class IntegrationRequestsTest {

    /** Saturday 17 Oct 2026, 08:15 in the morning. */
    private val morning = LocalDateTime.of(2026, 10, 17, 8, 15)

    private fun parse(text: String, now: LocalDateTime = morning) = CommandParser.parse(text, now)

    /** With the Home Assistant integration installed, as most of these sentences assume. */
    @Before
    fun installHomeAssistant() {
        CommandParser.integrations = listOf(CommandParser.Installed(HomeAssistantIntegration.ID, HomeRequests))
    }

    @After
    fun uninstall() {
        CommandParser.integrations = emptyList()
    }

    private fun smartHome(text: String, group: HomeGroup? = null, setting: DeviceSetting? = null) =
        Command.Integration(HomeAssistantIntegration.ID, HomeRequest(text, group, setting))

    private fun homeRequest(text: String) = ((parse(text) as? Command.Integration)?.request as? HomeRequest)

    private fun home(text: String) = homeRequest(text)?.text

    /** With Tasker installed too, ahead of Home Assistant as in the app. */
    private fun installTasker() {
        CommandParser.integrations = listOf(CommandParser.Installed(TaskerIntegration.ID, TaskRequests)) + CommandParser.integrations
    }

    private fun task(name: String) = Command.Integration(TaskerIntegration.ID, TaskRequest(name))

    @Test
    fun taskerTasks() {
        installTasker()
        assertEquals(task("lights out"), parse("run the task called lights out"))
        assertEquals(task("lights out"), parse("run task lights out"))
        assertEquals(task("lights out"), parse("start the lights out task"))
        assertEquals(task("lights out"), parse("run lights out in tasker"))
        assertEquals(task("good night"), parse("tasker good night"))
        assertEquals(task("good night"), parse("trigger the tasker task good night"))
        assertEquals(Command.OpenApp("tasker"), parse("open tasker"))
        // PocketSearch's own and Home Assistant's requests stay theirs.
        assertEquals(Command.Flashlight(Switch.ON), parse("turn on the flashlight"))
        assertEquals(HomeAssistantIntegration.ID, (parse("turn off all the lights") as? Command.Integration)?.integration)
    }

    @Test
    fun withoutTaskerInstalled() {
        // What was said is then taken like any other words: an app to open, if there's one by that name, or a search.
        assertEquals(Command.OpenApp("task called lights out"), parse("run the task called lights out"))
        assertEquals(null, parse("tasker good night"))
        assertTrue(parse("start the lights out task") !is Command.Integration)
    }

    /** With Tasker and Jellyfin installed too, in the app's order, and a library with one movie PocketSearch knows by name. */
    private fun installJellyfin() {
        val library = Library().apply { set(listOf("Inception")) }
        CommandParser.integrations = listOf(
            CommandParser.Installed(TaskerIntegration.ID, TaskRequests),
            CommandParser.Installed(JellyfinIntegration.ID, JellyfinRequests({ true }, library)),
        ) + CommandParser.integrations
    }

    private fun jellyfin(text: String) = (parse(text) as? Command.Integration)?.takeIf { it.integration == JellyfinIntegration.ID }?.request

    @Test
    fun jellyfin() {
        installJellyfin()
        assertTrue(jellyfin("play inception") is PlayRequest)
        assertTrue(jellyfin("watch the matrix") is PlayRequest)
        assertTrue(jellyfin("play season 2 episode 3 of the office on the bedroom tv") is PlayRequest)
        assertTrue(jellyfin("pause the movie") is ControlRequest)
        assertTrue(jellyfin("pause the movie on the tv") is ControlRequest)
        assertTrue(jellyfin("skip ahead 30 seconds") is SeekRequest)
        assertTrue(jellyfin("turn on subtitles") is SubtitleRequest)
        // The phone's own controls, music, Home Assistant and Tasker keep theirs.
        assertEquals(Command.Media(MediaAction.PAUSE), parse("pause"))
        assertEquals(Command.Media(MediaAction.PLAY), parse("resume"))
        assertTrue(parse("play thriller") is Command.PlayMusic)
        assertTrue(parse("play inception on spotify") is Command.PlayMusic)
        assertTrue(parse("continue") !is Command.Integration)
        assertTrue(jellyfin("watch netflix") == null)
        assertEquals(HomeAssistantIntegration.ID, (parse("turn off all the lights") as? Command.Integration)?.integration)
        assertEquals(HomeAssistantIntegration.ID, (parse("pause the tv") as? Command.Integration)?.integration)
        assertEquals(task("lights out"), parse("start the lights out task"))
    }

    @Test
    fun smartHome() {
        assertEquals("turn on the kitchen light", home("turn on the kitchen light"))
        assertEquals(
            smartHome("turn off all the lights", HomeGroup(HomeAction.OFF, DeviceKind.LIGHT)),
            parse("please turn off all the lights"),
        )
        assertEquals("turn the bedroom lamp off", home("turn the bedroom lamp off"))
        assertEquals("switch on the tv", home("switch on the tv"))
        assertEquals("dim the living room lights", home("dim the living room lights"))
        assertEquals("set the thermostat to 21 degrees", home("set the thermostat to 21 degrees"))
        assertEquals("set the living room lights to 40%", home("set the living room lights to 40%"))
        assertEquals("lock the front door", home("lock the front door"))
        assertEquals("close the garage door", home("close the garage door"))
        assertEquals(smartHome("open the blinds", HomeGroup(HomeAction.OPEN, DeviceKind.COVER)), parse("open the blinds"))
        assertEquals("activate movie night scene", home("activate movie night scene"))
        assertEquals("is the front door locked", home("ask home assistant is the front door locked"))
        assertEquals("start the vacuum", home("start the vacuum in home assistant"))
        // The phone's own switches come first.
        assertEquals(Command.Flashlight(Switch.ON), parse("turn on the flashlight"))
        assertEquals(Command.OpenPanel(SettingsPanel.WIFI, Switch.OFF), parse("turn off wifi"))
        assertEquals(Command.Volume(VolumeChange.Set(50)), parse("set the volume to 50"))
        assertEquals(Command.Shuffle(true), parse("turn on shuffle"))
        assertEquals(Command.OpenApp("calendar"), parse("open the calendar"))
        assertEquals(null, parse("set dark mode"))
    }

    @Test
    fun smartHomeSettings() {
        fun setting(text: String) = homeRequest(text)?.setting
        assertEquals(DeviceSetting("the ac", SettingValue.Number(22.0)), setting("set the ac to 22"))
        assertEquals(DeviceSetting("the bedroom ac", SettingValue.Number(22.5, NumberUnit.DEGREES)), setting("set the bedroom ac to 22.5 degrees"))
        assertEquals(DeviceSetting("the ac in the bedroom", SettingValue.Word("cooling")), setting("set the ac in the bedroom to cooling"))
        assertEquals(DeviceSetting("the air purifier", SettingValue.Word("sleep mode")), setting("put the air purifier in sleep mode"))
        assertEquals(DeviceSetting("the ac fan", SettingValue.Word("high")), setting("set the ac fan to high"))
        assertEquals(DeviceSetting("the purifier speed", SettingValue.Number(40.0, NumberUnit.PERCENT)), setting("set the purifier speed to 40%"))
        assertEquals(DeviceSetting("the ac", SettingValue.Number(21.0, NumberUnit.DEGREES)), setting("set 21 degrees on the ac"))
        assertEquals(DeviceSetting("the temperature", SettingValue.Number(23.0)), setting("set the temperature to 23"))
        assertEquals(DeviceSetting("the heating", SettingValue.Step(true)), setting("turn up the heating"))
        assertEquals(DeviceSetting("the ac", SettingValue.Step(false)), setting("turn the ac down"))
        assertEquals(DeviceSetting("the bedroom temperature", SettingValue.Step(true)), setting("make the bedroom warmer"))
        assertEquals(DeviceSetting("the ac swing", SettingValue.Word("on")), setting("turn on the ac swing"))
        // Any "turn on/off ..." goes to PocketSearch's own matching first, whatever the device is called.
        assertEquals(DeviceSetting("desk ac", SettingValue.Word("on")), setting("turn desk ac on"))
        assertEquals(DeviceSetting("the fridge plug", SettingValue.Word("off")), setting("turn off the fridge plug"))
        assertEquals(DeviceSetting("desk ac", SettingValue.Number(22.0, NumberUnit.DEGREES)), setting("turn desk ac to 22 degrees"))
        assertEquals(DeviceSetting("the purifier child lock", SettingValue.Word("off")), setting("disable the purifier child lock"))
        assertEquals(DeviceSetting("bedroom ac", SettingValue.Number(24.0)), setting("bedroom ac to 24"))
        assertEquals(
            smartHome("set kevin to sleep mode", setting = DeviceSetting("kevin", SettingValue.Word("sleep mode"))),
            parse("ask home assistant to set kevin to sleep mode"),
        )
        // Not about a device in the house.
        assertNull(setting("set the timer to 5 minutes"))
        assertEquals(Command.Volume(VolumeChange.Set(50)), parse("set the volume to 50"))
        assertNull(setting("set the mood to happy"))
        assertEquals(DeviceSetting("kevin", SettingValue.Word("sleep mode")), HomeSettings.loose(CommandParser.normalize("set Kevin to sleep mode")))
    }

    @Test
    fun smartHomeColoursMediaAndActions() {
        fun setting(text: String) = homeRequest(text)?.setting
        fun action(verb: DeviceVerb, mode: String? = null) = SettingValue.Action(verb, mode)
        assertEquals(DeviceSetting("the kitchen light", SettingValue.Word("red")), setting("turn the kitchen light red"))
        assertEquals(DeviceSetting("all the lights", SettingValue.Word("warm white")), setting("make all the lights warm white"))
        assertEquals(DeviceSetting("the lamp", SettingValue.Number(3000.0, NumberUnit.KELVIN)), setting("set the lamp to 3000 kelvin"))
        assertEquals(DeviceSetting("the kitchen light warmth", SettingValue.Step(false)), setting("make the kitchen light warmer"))
        assertEquals(DeviceSetting("the light effect", SettingValue.Word("rainbow")), setting("set the light effect to rainbow"))
        assertEquals(DeviceSetting("the tv volume", SettingValue.Number(20.0)), setting("set the tv volume to 20"))
        assertEquals(DeviceSetting("the tv", SettingValue.Step(true)), setting("turn up the tv"))
        assertEquals(DeviceSetting("the tv", SettingValue.Word("hdmi 2")), setting("switch the tv to hdmi 2"))
        assertEquals(DeviceSetting("the tv mute", SettingValue.Word("on")), setting("mute the tv"))
        assertEquals(DeviceSetting("the vacuum", action(DeviceVerb.START)), setting("start the vacuum"))
        assertEquals(DeviceSetting("the robot", action(DeviceVerb.PAUSE)), setting("pause the robot"))
        assertEquals(DeviceSetting("the vacuum", action(DeviceVerb.DOCK)), setting("send the vacuum back to its dock"))
        assertEquals(DeviceSetting("vacuum", action(DeviceVerb.START)), setting("vacuum the house"))
        assertEquals(DeviceSetting("the mower", action(DeviceVerb.DOCK)), setting("dock the mower"))
        assertEquals(DeviceSetting("the front door", action(DeviceVerb.UNLOCK)), setting("unlock the front door"))
        assertEquals(DeviceSetting("the front door", action(DeviceVerb.LOCK)), setting("lock the front door"))
        assertEquals(DeviceSetting("the alarm", action(DeviceVerb.ARM, "night")), setting("arm the alarm for the night"))
        assertEquals(DeviceSetting("alarm", action(DeviceVerb.ARM, "away")), setting("arm away"))
        assertEquals(DeviceSetting("the alarm", action(DeviceVerb.ARM)), setting("arm the alarm"))
        assertEquals(DeviceSetting("the security system", action(DeviceVerb.DISARM)), setting("disarm the security system"))
        assertEquals(DeviceSetting("the garden valve", action(DeviceVerb.OPEN)), setting("open the garden valve"))
        assertEquals(DeviceSetting("the doorbell", action(DeviceVerb.PRESS)), setting("press the doorbell button"))
        // Not about a device in the house.
        assertNull(setting("lock the screen"))
        assertNull(setting("arm wrestling"))
        assertEquals(Command.Navigate("home", SavedPlace.HOME), parse("take me home"))
        assertEquals(Command.OpenApp("spotify"), parse("open spotify"))
    }

    private fun group(text: String) = homeRequest(text)?.group

    @Test
    fun smartHomeGroups() {
        val allLightsOff = HomeGroup(HomeAction.OFF, DeviceKind.LIGHT)
        for (text in listOf(
            "turn off all the lights", "turn off all lights", "turn off the lights", "turn the lights off", "switch off every light",
            "lights off", "all lights off", "turn off the lights everywhere", "turn off all the lights in the house", "shut off the lamps",
        )) assertEquals(text, allLightsOff, group(text))
        assertEquals(HomeGroup(HomeAction.ON, DeviceKind.LIGHT), group("turn on all the lights"))
        assertEquals(HomeGroup(HomeAction.ON, DeviceKind.LIGHT), group("lights on"))
        assertEquals(HomeGroup(HomeAction.OFF, DeviceKind.LIGHT, "kitchen"), group("turn off the lights in the kitchen"))
        assertEquals(HomeGroup(HomeAction.OFF, DeviceKind.LIGHT, "kitchen"), group("turn the kitchen lights off"))
        assertEquals(HomeGroup(HomeAction.ON, DeviceKind.LIGHT, "living room"), group("living room lights on"))
        assertEquals(HomeGroup(HomeAction.ON, DeviceKind.LIGHT, "living room"), group("turn on all the lights in the living room"))
        assertEquals(HomeGroup(HomeAction.CLOSE, DeviceKind.COVER, "bedroom"), group("close the blinds in the bedroom"))
        assertEquals(HomeGroup(HomeAction.CLOSE, DeviceKind.COVER), group("lower all the shutters"))
        assertEquals(HomeGroup(HomeAction.LOCK, DeviceKind.LOCK), group("lock all the doors"))
        assertEquals(HomeGroup(HomeAction.OFF, DeviceKind.MEDIA), group("turn off the tvs"))
        assertEquals(HomeGroup(HomeAction.OFF, DeviceKind.SWITCH), group("turn off all plugs"))
        assertEquals(HomeGroup(HomeAction.OFF, DeviceKind.CLIMATE), group("turn off the air conditioners"))
        assertEquals(HomeGroup(HomeAction.OFF, null), group("turn off everything"))
        assertEquals(HomeGroup(HomeAction.OFF, null), group("turn everything off"))
        assertEquals(HomeGroup(HomeAction.OFF, null, "kitchen"), group("turn off everything in the kitchen"))
        assertEquals(
            smartHome("turn off all the lights", HomeGroup(HomeAction.OFF, DeviceKind.LIGHT)),
            parse("ask home assistant to turn off all the lights"),
        )
        // One device stays with Home Assistant's Assist.
        assertEquals("turn on the kitchen light", home("turn on the kitchen light"))
        assertEquals("switch on the tv", home("switch on the tv"))
        assertEquals("close the garage door", home("close the garage door"))
        // Never everything on, and never unlock everything.
        assertNull(group("turn on everything"))
        assertNull(group("unlock all the doors"))
        assertNull(group("close all the doors"))
        // The phone's own switches still come first.
        assertEquals(Command.Flashlight(Switch.OFF), parse("turn off the flashlight"))
        assertEquals(Command.OpenPanel(SettingsPanel.WIFI, Switch.OFF), parse("turn off wifi"))
    }

    @Test
    fun questionsNotAboutTheHouse() {
        assertTrue(parse("what's the temperature in london") is Command.Weather)
        assertTrue(parse("what's the temperature outside") is Command.Weather)
        assertTrue(parse("what's the temperature") is Command.Weather)
        assertNull(homeRequest("is the bakery open"))
        assertTrue(homeRequest("lower the bedroom temperature").let { it != null && it.query == null })
    }

    @Test
    fun withoutHomeAssistantInstalled() {
        CommandParser.integrations = emptyList()
        assertTrue(parse("turn off all the lights") !is Command.Integration)
        assertTrue(parse("is the front door locked") !is Command.Integration)
        assertEquals(Command.Flashlight(Switch.ON), parse("turn on the flashlight"))
    }

    @Test
    fun houseLightsAreHomeAssistants() {
        // The phone's own brightness is PocketSearch's; the house's lights are Home Assistant's.
        assertTrue(parse("set the kitchen light brightness to 50") is Command.Integration)
    }
}
