package com.bestassistant.skills.device

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import com.bestassistant.commands.BrightnessChange
import com.bestassistant.commands.Command
import com.bestassistant.commands.match.DeviceMatchers
import com.bestassistant.commands.RingerMode
import com.bestassistant.commands.SettingsPanel
import com.bestassistant.commands.Switch
import com.bestassistant.commands.VolumeChange
import com.bestassistant.device.Battery
import com.bestassistant.device.Brightness
import com.bestassistant.integration.Step
import com.bestassistant.skills.Kind
import com.bestassistant.skills.Skill
import com.bestassistant.skills.SkillHost
import com.bestassistant.skills.skillOf
import kotlin.math.roundToInt

/**
 * The phone's own controls, with public platform APIs only: the torch, media volume, brightness,
 * the ringer and Do Not Disturb, settings screens apps may open but not switch, the battery, and the camera.
 */
class DeviceSkills(private val host: SkillHost) {

    val words = DeviceWords(host.texts)

    private val context: Context get() = host.app
    private val torch: Torch get() = host.torch

    private val audio by lazy { context.getSystemService(AudioManager::class.java) }
    private val notifications by lazy { context.getSystemService(NotificationManager::class.java) }

    val flashlight = skillOf<Command.Flashlight>(
        "flashlight",
        matchers = listOf(DeviceMatchers.flashlight),
        reply = { _, _ -> words.torchReply(torch.isOn) },
    ) { c, _ -> flashlight(c.state) }

    val volume = skillOf<Command.Volume>(
        "volume",
        matchers = listOf(DeviceMatchers.volume),
        reply = { c, _ -> words.volumeReply(c.change) },
    ) { c, _ -> volume(c.change) }

    /** Said by its step, which knows what it set. */
    val brightness = skillOf<Command.Brightness>("brightness", matchers = listOf(DeviceMatchers.phoneSettings)) { c, _ ->
        brightness(c.change)
    }

    /** Said by its step, which knows whether it could. */
    val ringer = skillOf<Command.Ringer>("ringer") { c, _ -> ringer(c.mode) }

    val battery = skillOf<Command.Battery>(
        "battery",
        kind = Kind.INFORMATION,
        matchers = listOf(DeviceMatchers.battery),
        reply = { c, _ -> words.battery(c, Battery.read(context)) },
        answer = { c -> words.battery(c, Battery.read(context)) },
    ) { _, _ -> Step.Done(null) }

    val camera = skillOf<Command.Camera>(
        "camera",
        matchers = listOf(DeviceMatchers.camera),
        reply = { c, _ -> words.cameraReply(c) },
    ) { c, _ ->
        Step.Launch(
            listOf(
                Intent(if (c.video) MediaStore.INTENT_ACTION_VIDEO_CAMERA else MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
                Intent(if (c.video) MediaStore.ACTION_VIDEO_CAPTURE else MediaStore.ACTION_IMAGE_CAPTURE),
            ),
        )
    }

    val openPanel = skillOf<Command.OpenPanel>(
        "open_panel",
        matchers = listOf(DeviceMatchers.panel),
        reply = { c, _ -> words.panelReply(c) },
    ) { c, _ -> doNotDisturb(c) ?: Step.Launch(panelIntents(c.panel)) }

    /** In the order their matchers are asked. */
    val all: List<Skill<*>> = listOf(flashlight, volume, brightness, ringer, battery, camera, openPanel)

    private fun flashlight(state: Switch): Step {
        val on = when (state) {
            Switch.ON -> true
            Switch.OFF -> false
            Switch.TOGGLE -> !torch.isOn
        }
        return if (torch.set(on)) Step.Done(words.torch(on)) else Step.Failed(words.torchFailed())
    }

    private fun volume(change: VolumeChange): Step {
        val stream = AudioManager.STREAM_MUSIC
        val flags = AudioManager.FLAG_SHOW_UI
        return try {
            when (change) {
                VolumeChange.Up -> audio.adjustStreamVolume(stream, AudioManager.ADJUST_RAISE, flags)
                VolumeChange.Down -> audio.adjustStreamVolume(stream, AudioManager.ADJUST_LOWER, flags)
                VolumeChange.Mute -> audio.adjustStreamVolume(stream, AudioManager.ADJUST_MUTE, flags)
                VolumeChange.Unmute -> audio.adjustStreamVolume(stream, AudioManager.ADJUST_UNMUTE, flags)
                is VolumeChange.Set -> {
                    val min = audio.getStreamMinVolume(stream)
                    val max = audio.getStreamMaxVolume(stream)
                    val index = (min + (max - min) * change.percent / 100.0).roundToInt().coerceIn(min, max)
                    audio.setStreamVolume(stream, index, flags)
                }
            }
            // The system volume panel is the confirmation.
            Step.Done(null)
        } catch (e: SecurityException) {
            Log.w(TAG, "Volume change refused", e)
            Step.Failed(words.volumeFailed())
        }
    }

    /**
     * The brightness slider, through "Modify system settings". Without that permission yet, its
     * settings screen opens so the user can grant it once.
     */
    private fun brightness(change: BrightnessChange): Step {
        if (!Brightness.canChange(context)) {
            return Step.Launch(listOf(Brightness.permissionIntent(context)), spoken = words.brightnessPermission())
        }
        if (change is BrightnessChange.Auto) {
            if (!Brightness.setAdaptive(context, change.on)) return Step.Failed(words.brightnessFailed())
            val said = words.adaptiveBrightness(change.on)
            return Step.Done(said, spoken = said)
        }
        val current = Brightness.percent(context) ?: 50
        val target = when (change) {
            BrightnessChange.Up -> (current + Brightness.STEP).coerceAtMost(100)
            BrightnessChange.Down -> (current - Brightness.STEP).coerceAtLeast(0)
            is BrightnessChange.Set -> change.percent
            is BrightnessChange.Auto -> current
        }
        val wasAdaptive = Brightness.set(context, target) ?: return Step.Failed(words.brightnessFailed())
        return Step.Done(words.brightness(target), spoken = words.brightnessReply(target, wasAdaptive))
    }

    /**
     * Silent, vibrate or ring. Android lets apps with Do Not Disturb access (which media control
     * already gives) switch to silent; without it, that permission's screen opens.
     */
    private fun ringer(mode: RingerMode): Step {
        val wanted = when (mode) {
            RingerMode.NORMAL -> AudioManager.RINGER_MODE_NORMAL
            RingerMode.VIBRATE -> AudioManager.RINGER_MODE_VIBRATE
            RingerMode.SILENT -> AudioManager.RINGER_MODE_SILENT
        }
        val changed = runCatching { audio.ringerMode = wanted }.isSuccess && audio.ringerMode == wanted
        if (!changed) {
            return Step.Launch(listOf(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)), spoken = words.ringerPermission())
        }
        val said = words.ringer(mode)
        return Step.Done(said, spoken = said)
    }

    /** "Turn on do not disturb": switched directly when PocketSearch has Do Not Disturb access; null opens the switch instead. */
    private fun doNotDisturb(command: Command.OpenPanel): Step? {
        val requested = command.requested
        if (command.panel != SettingsPanel.DND || requested == null) return null
        if (!notifications.isNotificationPolicyAccessGranted) return null
        val on = when (requested) {
            Switch.ON -> true
            Switch.OFF -> false
            Switch.TOGGLE -> notifications.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL
        }
        val filter = if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL
        if (runCatching { notifications.setInterruptionFilter(filter) }.isFailure) return null
        val said = words.doNotDisturb(on)
        return Step.Done(said, spoken = said)
    }

    private fun panelIntents(panel: SettingsPanel): List<Intent> = when (panel) {
        SettingsPanel.WIFI -> listOf(Intent(Settings.Panel.ACTION_WIFI), Intent(Settings.ACTION_WIFI_SETTINGS))
        SettingsPanel.BLUETOOTH -> listOf(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        SettingsPanel.INTERNET -> listOf(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY), Intent(Settings.ACTION_WIRELESS_SETTINGS))
        SettingsPanel.AIRPLANE -> listOf(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS), Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
        SettingsPanel.NFC -> listOf(Intent(Settings.Panel.ACTION_NFC), Intent(Settings.ACTION_NFC_SETTINGS))
        SettingsPanel.HOTSPOT -> listOf(Intent("android.settings.TETHER_SETTINGS"), Intent(Settings.ACTION_WIRELESS_SETTINGS))
        SettingsPanel.VOLUME -> listOf(Intent(Settings.Panel.ACTION_VOLUME), Intent(Settings.ACTION_SOUND_SETTINGS))
        SettingsPanel.BATTERY -> listOf(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS), Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
        SettingsPanel.DISPLAY -> listOf(Intent(Settings.ACTION_DISPLAY_SETTINGS))
        SettingsPanel.LOCATION -> listOf(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        SettingsPanel.DND -> listOf(Intent("android.settings.ZEN_MODE_SETTINGS"), Intent(Settings.ACTION_SOUND_SETTINGS))
    }

    private companion object {
        const val TAG = "DeviceSkills"
    }
}
