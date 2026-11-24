package com.bestassistant.skills.device

import android.app.Application
import com.bestassistant.commands.BrightnessChange
import com.bestassistant.commands.Command
import com.bestassistant.commands.RingerMode
import com.bestassistant.commands.SettingsPanel
import com.bestassistant.commands.Switch
import com.bestassistant.commands.VolumeChange
import com.bestassistant.device.BatteryState
import com.bestassistant.skills.StringsXml
import com.bestassistant.skills.assertPhrases
import com.bestassistant.skills.assertSearches
import com.bestassistant.skills.replyTo
import com.bestassistant.skills.unused
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeviceSkillsTest {

    private val device = DeviceSkills(unused<Application>(), StringsXml(), unused())
    private val words = device.words

    @Test
    fun phrases() = assertPhrases(
        device.all,
        mapOf(
            "turn on the flashlight" to Command.Flashlight(Switch.ON),
            "torch off" to Command.Flashlight(Switch.OFF),
            "flashlight" to Command.Flashlight(Switch.TOGGLE),
            "volume up" to Command.Volume(VolumeChange.Up),
            "turn it down" to Command.Volume(VolumeChange.Down),
            "set volume to 40%" to Command.Volume(VolumeChange.Set(40)),
            "max volume" to Command.Volume(VolumeChange.Set(100)),
            "mute" to Command.Volume(VolumeChange.Mute),
            "brightness 50%" to Command.Brightness(BrightnessChange.Set(50)),
            "set the brightness to thirty percent" to Command.Brightness(BrightnessChange.Set(30)),
            "make the screen brighter" to Command.Brightness(BrightnessChange.Up),
            "dim the screen" to Command.Brightness(BrightnessChange.Down),
            "turn on adaptive brightness" to Command.Brightness(BrightnessChange.Auto(true)),
            "auto-brightness off" to Command.Brightness(BrightnessChange.Auto(false)),
            "silent mode" to Command.Ringer(RingerMode.SILENT),
            "mute my phone" to Command.Ringer(RingerMode.SILENT),
            "put the phone on vibrate" to Command.Ringer(RingerMode.VIBRATE),
            "turn off silent mode" to Command.Ringer(RingerMode.NORMAL),
            "how much battery do I have" to Command.Battery(),
            "battery" to Command.Battery(),
            "is my phone charging?" to Command.Battery(charging = true),
            "how long until my phone is fully charged" to Command.Battery(charging = true),
            "take a selfie" to Command.Camera(video = false),
            "record a video" to Command.Camera(video = true),
            "turn on wifi" to Command.OpenPanel(SettingsPanel.WIFI, Switch.ON),
            "bluetooth off" to Command.OpenPanel(SettingsPanel.BLUETOOTH, Switch.OFF),
            "wi-fi" to Command.OpenPanel(SettingsPanel.WIFI, null),
            "volume" to Command.OpenPanel(SettingsPanel.VOLUME, null),
            "battery saver" to Command.OpenPanel(SettingsPanel.BATTERY, null),
            "brightness" to Command.OpenPanel(SettingsPanel.DISPLAY, null),
            "turn on do not disturb" to Command.OpenPanel(SettingsPanel.DND, Switch.ON),
        ),
    )

    @Test
    fun nearMisses() = assertSearches("light", "data", "display", "screen time")

    @Test
    fun replies() {
        assertEquals("Illumination activated.", words.torchReply(on = true))
        assertEquals("Illumination deactivated.", words.torchReply(on = false))
        assertEquals("Increasing the volume.", device.volume.replyTo(Command.Volume(VolumeChange.Up)))
        assertEquals("Silence engaged.", device.volume.replyTo(Command.Volume(VolumeChange.Mute)))
        assertEquals("Media volume set to 40 percent.", device.volume.replyTo(Command.Volume(VolumeChange.Set(40))))
        assertEquals(
            "Here is the Wi-Fi switch. I am afraid Android insists you flip it yourself.",
            device.openPanel.replyTo(Command.OpenPanel(SettingsPanel.WIFI, Switch.ON)),
        )
        assertEquals("Here are your Do Not Disturb settings.", device.openPanel.replyTo(Command.OpenPanel(SettingsPanel.DND, null)))
        assertEquals("Opening the camera. Do smile.", device.camera.replyTo(Command.Camera(video = false)))
        assertEquals("Opening the camera to record.", device.camera.replyTo(Command.Camera(video = true)))
        // Brightness and the ringer are said by their steps.
        assertNull(device.brightness.replyTo(Command.Brightness(BrightnessChange.Up)))
        assertNull(device.ringer.replyTo(Command.Ringer(RingerMode.SILENT)))
    }

    @Test
    fun whatStepsSay() {
        assertEquals("Flashlight on", words.torch(on = true))
        assertEquals("Brightness 50%", words.brightness(50))
        assertEquals("Brightness set to 50 percent.", words.brightnessReply(50, wasAdaptive = false))
        assertEquals(
            "Brightness set to 50 percent. I have turned adaptive brightness off, so it stays there.",
            words.brightnessReply(50, wasAdaptive = true),
        )
        assertEquals("Silent mode engaged.", words.ringer(RingerMode.SILENT))
        assertEquals("Ringer on.", words.ringer(RingerMode.NORMAL))
        assertEquals("Do Not Disturb is on.", words.doNotDisturb(on = true))
    }

    private fun battery(percent: Int, charging: Boolean = false, full: Boolean = false, minutesToFull: Int? = null) =
        BatteryState(percent, charging, pluggedIn = charging || full, full = full, minutesToFull = minutesToFull)

    @Test
    fun battery() {
        val level = Command.Battery()
        assertEquals("Your battery is at 80 percent.", words.battery(level, battery(80)))
        assertEquals("Your battery is at 10 percent. I recommend charging soon.", words.battery(level, battery(10)))
        assertEquals("Your battery is at 60 percent and charging.", words.battery(level, battery(60, charging = true)))
        assertEquals(
            "Your battery is at 60 percent and charging. It will be full in about 1 hour and 5 minutes.",
            words.battery(level, battery(60, charging = true, minutesToFull = 65)),
        )
        assertEquals("Your phone is not charging. The battery is at 50 percent.", words.battery(Command.Battery(charging = true), battery(50)))
        assertEquals("Your battery is full.", words.battery(level, battery(100, full = true)))
        assertEquals("I am unable to read the battery right now.", words.battery(level, null))
    }
}
