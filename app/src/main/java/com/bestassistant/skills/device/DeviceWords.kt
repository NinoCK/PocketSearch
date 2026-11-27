package com.bestassistant.skills.device

import com.bestassistant.commands.Command
import com.bestassistant.commands.RingerMode
import com.bestassistant.commands.SettingsPanel
import com.bestassistant.commands.Switch
import com.bestassistant.commands.VolumeChange
import com.bestassistant.device.BatteryState
import com.bestassistant.skills.Texts
import com.bestassistant.skills.spokenDuration
import com.fastsearch.R

/** What the phone's own controls show and say: the torch, volume, brightness, ringer, settings screens, battery, camera. */
class DeviceWords(private val texts: Texts) {

    private fun s(id: Int, vararg args: Any): String = texts.get(id, *args)

    fun torch(on: Boolean): String = s(if (on) R.string.done_torch_on else R.string.done_torch_off)

    fun torchFailed(): String = s(R.string.error_torch)

    fun torchReply(on: Boolean): String = s(if (on) R.string.say_torch_on else R.string.say_torch_off)

    fun volumeReply(change: VolumeChange): String = when (change) {
        VolumeChange.Up -> s(R.string.say_volume_up)
        VolumeChange.Down -> s(R.string.say_volume_down)
        VolumeChange.Mute -> s(R.string.say_mute)
        VolumeChange.Unmute -> s(R.string.say_unmute)
        is VolumeChange.Set -> s(R.string.say_volume_set, change.percent)
    }

    fun volumeFailed(): String = s(R.string.error_volume)

    fun brightnessPermission(): String = s(R.string.say_brightness_permission)

    fun brightnessFailed(): String = s(R.string.error_brightness)

    fun adaptiveBrightness(on: Boolean): String = s(if (on) R.string.say_brightness_auto_on else R.string.say_brightness_auto_off)

    /** Shown once the slider is at [percent]. */
    fun brightness(percent: Int): String = s(R.string.done_brightness, percent)

    /** Said once the slider is at [percent], and that adaptive brightness is off now when it was on. */
    fun brightnessReply(percent: Int, wasAdaptive: Boolean): String = listOfNotNull(
        s(R.string.say_brightness, percent),
        if (wasAdaptive) s(R.string.say_brightness_adaptive_off) else null,
    ).joinToString(" ")

    fun ringerPermission(): String = s(R.string.say_ringer_permission)

    fun ringer(mode: RingerMode): String = s(
        when (mode) {
            RingerMode.NORMAL -> R.string.say_ringer_normal
            RingerMode.VIBRATE -> R.string.say_ringer_vibrate
            RingerMode.SILENT -> R.string.say_ringer_silent
        },
    )

    fun doNotDisturb(on: Boolean): String = s(if (on) R.string.say_dnd_on else R.string.say_dnd_off)

    fun panelReply(c: Command.OpenPanel): String {
        val name = s(panelName(c.panel))
        return when (c.requested) {
            Switch.ON -> s(R.string.say_panel_on, name)
            Switch.OFF -> s(R.string.say_panel_off, name)
            else -> s(R.string.say_panel, name)
        }
    }

    fun cameraReply(c: Command.Camera): String = s(if (c.video) R.string.say_video else R.string.say_photo)

    /** The battery as [state] has it; null [state]: it couldn't be read. */
    fun battery(c: Command.Battery, state: BatteryState?): String {
        state ?: return s(R.string.say_battery_unknown)
        val untilFull = state.minutesToFull?.let { texts.spokenDuration(it * 60) }
        return when {
            state.full -> s(R.string.say_battery_full)
            state.charging && untilFull != null -> s(R.string.say_battery_charging_until, state.percent, untilFull)
            state.charging -> s(R.string.say_battery_charging, state.percent)
            c.charging -> s(R.string.say_battery_not_charging, state.percent)
            state.percent <= LOW_BATTERY -> s(R.string.say_battery_low, state.percent)
            else -> s(R.string.say_battery, state.percent)
        }
    }

    private fun panelName(panel: SettingsPanel): Int = when (panel) {
        SettingsPanel.WIFI -> R.string.panel_wifi
        SettingsPanel.BLUETOOTH -> R.string.panel_bluetooth
        SettingsPanel.INTERNET -> R.string.panel_internet
        SettingsPanel.AIRPLANE -> R.string.panel_airplane
        SettingsPanel.NFC -> R.string.panel_nfc
        SettingsPanel.HOTSPOT -> R.string.panel_hotspot
        SettingsPanel.VOLUME -> R.string.panel_volume
        SettingsPanel.BATTERY -> R.string.panel_battery
        SettingsPanel.DISPLAY -> R.string.panel_display
        SettingsPanel.LOCATION -> R.string.panel_location
        SettingsPanel.DND -> R.string.panel_dnd
    }

    private companion object {
        const val LOW_BATTERY = 15
    }
}
