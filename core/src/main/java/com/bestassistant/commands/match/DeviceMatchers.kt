package com.bestassistant.commands.match

import com.bestassistant.commands.BrightnessChange
import com.bestassistant.commands.Command
import com.bestassistant.commands.RingerMode
import com.bestassistant.commands.SettingsPanel
import com.bestassistant.commands.Spoken
import com.bestassistant.commands.Switch
import com.bestassistant.commands.VolumeChange
import com.bestassistant.commands.match.Words.onlyWords
import com.bestassistant.commands.match.Words.words
import com.bestassistant.commands.route.Matcher

/** The phone itself: the torch, volume, brightness and ringer, the battery, quick settings and the camera. */
object DeviceMatchers {

    val flashlight: Matcher = Matcher("flashlight") { flashlight(it.text) }
    val volume: Matcher = Matcher("volume") { volume(it.text) }
    val phoneSettings: Matcher = Matcher("phoneSettings") { phoneSettings(it.text) }
    val battery: Matcher = Matcher("battery") { battery(it.text) }
    val panel: Matcher = Matcher("panel") { panel(it.text) }
    val camera: Matcher = Matcher("camera") { camera(it.text) }

    private val torchMention = Regex("\\b(?:flashlight|flash light|torch)\\b")

    private val torchWords = setOf(
        "turn", "switch", "toggle", "the", "my", "on", "off", "flashlight", "flash", "light", "torch", "enable",
        "disable", "activate", "deactivate", "use", "put", "open", "close", "start", "stop", "shut",
    )
    private val torchOn = setOf("on", "enable", "activate", "open", "start")
    private val torchOff = setOf("off", "disable", "deactivate", "close", "stop", "shut")

    /** The torch by other names: "the light on my phone", "my phone's light", and "flash on". */
    private val phoneLight = Regex("\\b(?:phone(?:'s)? (?:flash ?light|light|torch|flash)|(?:flash ?light|light|torch|flash) (?:on|of) (?:my|the) phone)\\b")
    private val flashSwitch = Regex("^(?:(?:turn|switch|put) )?(?:(on|off) )?(?:the |my )?flash(?: (on|off))?$")

    private fun flashlight(said: String): Command? {
        flashSwitch.matchEntire(said)?.let { m ->
            val state = m.groupValues[1].ifEmpty { m.groupValues[2] }
            return if (state.isEmpty()) null else Command.Flashlight(if (state == "on") Switch.ON else Switch.OFF)
        }
        val text = said.replace(phoneLight, "flashlight")
        val mentionsTorch = torchMention.containsMatchIn(text)
        if (!mentionsTorch || !onlyWords(text, torchWords)) return null
        val words = words(text)
        val state = when {
            words.any { it in torchOn } -> Switch.ON
            words.any { it in torchOff } -> Switch.OFF
            else -> Switch.TOGGLE
        }
        return Command.Flashlight(state)
    }

    private val volumeSet = Regex(
        "^(?:set |turn |change |put |make |adjust )?(?:the |my |media |the media |phone )?volume (?:up to |down to |to |at )?(\\d{1,3})(?: ?%| percent)?$|" +
            // "raise the volume 10" would be by 10: these need a "to".
            "^(?:turn up|turn down|raise|lower|increase|decrease|reduce|bring up|bring down) (?:the |my )?(?:media )?volume to (\\d{1,3})(?: ?%| percent)?$|" +
            "^(\\d{1,3})(?: ?%| percent) volume$",
    )

    /** "a bit louder", "turn it up a little": how much doesn't change what is done. */
    private val slightly = Regex("^(?:a (?:little )?bit|a little|slightly|much) | (?:a (?:little )?bit|a little|slightly|a lot)(?: more)?$| more$")
    private const val SOUND = "(?:the |my )?(?:media |phone )?(?:volume|sound|music|audio)"
    private val soundUp = Regex("^(?:turn|crank|bring) up $SOUND$|^(?:turn|bring) $SOUND up$|^(?:increase|raise|boost) $SOUND$|^music up$|^(?:it's |that's |the music is )?too quiet$")
    private val soundDown = Regex("^(?:turn|bring) down $SOUND$|^(?:turn|bring) $SOUND down$|^(?:decrease|lower|reduce) $SOUND$|^music down$|^(?:it's |that's |the music is )?too loud$")
    private val soundOff = Regex("^(?:turn|switch) off (?:the |my )?(?:sound|volume|audio)$|^(?:turn|switch) (?:the |my )?(?:sound|volume|audio) off$|^(?:sound|volume|audio) off$")
    private val soundOn = Regex("^(?:turn|switch) (?:back )?on (?:the |my )?(?:sound|volume|audio)$|^(?:turn|switch) (?:the |my )?(?:sound|volume|audio) (?:back )?on$|^(?:sound|volume|audio) on$")
    private val volumeSetReverse = Regex("^(?:set |turn |change |put )?(?:the )?(?:media )?volume (?:to |at )?(max|maximum|full|min|minimum|half|zero)$")

    private fun volume(said: String): Command? {
        val text = Spoken.numbers(said).replace(slightly, "")
        volumeSet.matchEntire(text)?.let { m ->
            val percent = m.groupValues.drop(1).first { it.isNotEmpty() }.toInt()
            return if (percent in 0..100) Command.Volume(VolumeChange.Set(percent)) else null
        }
        volumeSetReverse.matchEntire(text)?.let { m ->
            val percent = when (m.groupValues[1]) {
                "max", "maximum", "full" -> 100
                "half" -> 50
                else -> 0
            }
            return Command.Volume(VolumeChange.Set(percent))
        }
        val change = when (text) {
            "max volume", "maximum volume", "full volume" -> VolumeChange.Set(100)
            "volume up", "turn up the volume", "turn the volume up", "turn volume up", "turn it up", "louder",
            "increase volume", "increase the volume", "raise volume", "raise the volume", "make it louder", "volume +",
            -> VolumeChange.Up
            "volume down", "turn down the volume", "turn the volume down", "turn volume down", "turn it down",
            "quieter", "softer", "decrease volume", "decrease the volume", "lower volume", "lower the volume",
            "reduce volume", "reduce the volume", "make it quieter", "volume -",
            -> VolumeChange.Down
            "mute", "mute volume", "mute the volume", "volume mute", "mute media", "mute sound", "mute audio",
            "mute music",
            -> VolumeChange.Mute
            "unmute", "unmute volume", "unmute the volume", "volume unmute", "unmute media", "unmute sound",
            "unmute audio", "unmute music",
            -> VolumeChange.Unmute
            else -> when {
                soundUp.matches(text) -> VolumeChange.Up
                soundDown.matches(text) -> VolumeChange.Down
                soundOff.matches(text) -> VolumeChange.Mute
                soundOn.matches(text) -> VolumeChange.Unmute
                else -> return null
            }
        }
        return Command.Volume(change)
    }

    private val brightnessSet = Regex(
        "^(?:set |turn |change |put |make |adjust )?(?:the )?(?:screen |display |phone )?brightness (?:to |at |level to |up to |down to )?(\\d{1,3})(?: ?%| percent)?$|" +
            "^(\\d{1,3})(?: ?%| percent) brightness$|" +
            "^(?:turn up|turn down|raise|lower|increase|decrease|reduce|dim) (?:the |my )?(?:screen |display |phone )?brightness to (\\d{1,3})(?: ?%| percent)?$",
    )
    private val brightnessWords = Regex(
        "^(?:set |turn |change |put )?(?:the )?(?:screen |display )?brightness (?:to |at |all the way )?(max|maximum|full|highest|min|minimum|lowest|half|zero|up all the way)$|" +
            "^(max|maximum|full|highest|min|minimum|lowest|half) (?:screen )?brightness$",
    )
    private const val BRIGHTNESS = "(?:the |my )?(?:screen |display |phone )?brightness"
    private val moreBrightness = Regex("^(?:turn up|raise|increase|boost) $BRIGHTNESS$|^turn $BRIGHTNESS up$|^(?:the |my )?screen(?:'s| is) too (?:dark|dim)$")
    private val lessBrightness = Regex("^(?:turn down|lower|reduce|decrease) $BRIGHTNESS$|^turn $BRIGHTNESS down$|^(?:the |my )?screen(?:'s| is) too bright$|^dim screen$")
    private val brightnessUp = setOf(
        "brightness up", "increase brightness", "increase the brightness", "turn up the brightness", "turn the brightness up",
        "turn brightness up", "raise the brightness", "raise brightness", "brighter", "make it brighter", "make the screen brighter",
        "screen brighter", "more brightness", "brighten the screen", "brighten my screen", "brighten the display", "turn up brightness",
        "increase screen brightness", "make my screen brighter",
    )
    private val brightnessDown = setOf(
        "brightness down", "decrease brightness", "decrease the brightness", "lower the brightness", "lower brightness",
        "reduce the brightness", "reduce brightness", "turn down the brightness", "turn the brightness down", "turn brightness down",
        "dimmer", "dim the screen", "dim my screen", "dim the display", "make it darker", "make the screen darker",
        "make the screen dimmer", "screen dimmer", "less brightness", "turn down brightness", "decrease screen brightness",
        "make my screen darker", "make my screen dimmer",
    )
    private val autoBrightness = Regex(
        "^(?:(turn on|switch on|enable|activate|use)|(turn off|switch off|disable|deactivate|stop using))? ?(?:the )?" +
            "(?:auto|automatic|adaptive)[ -]?brightness(?: mode| setting)?(?: (on|off))?$",
    )

    private val ringerSilent = Regex(
        "^(?:(?:turn on|switch on|enable|activate|set|go|switch|change|put it) (?:to |on )?)?(?:the )?silent(?: mode)?(?: on)?$|" +
            "^(?:put|set|switch|turn|make|change) (?:my |the )?(?:phone|ringer|device|it|mobile) (?:on |to |into )?(?:silent|mute|silent mode)$|" +
            "^(?:silence|mute|quiet) (?:my |the )?(?:phone|ringer|ringtone|calls|device|mobile)$|^silence$|" +
            "^(?:turn|switch) off (?:my |the )?(?:ringer|ringtone)$|^(?:turn|switch) (?:my |the )?(?:ringer|ringtone) off$|^(?:ringer|ringtone) off$",
    )
    private val ringerVibrate = Regex(
        "^(?:(?:turn on|switch on|enable|activate|set|go|switch|change|put it) (?:to |on )?)?(?:the )?(?:vibrate|vibration|vibrate only)(?: mode)?(?: on| only)?$|" +
            "^(?:put|set|switch|turn|make|change) (?:my |the )?(?:phone|ringer|device|it|mobile) (?:on |to |into )?(?:vibrate|vibration|vibrate mode)$",
    )
    private val ringerNormal = Regex(
        "^(?:turn on|switch on|enable) (?:my |the )?(?:ringer|ringtone)$|^(?:turn|switch) (?:my |the )?(?:ringer|ringtone) (?:back )?on$|^(?:ringer|ringtone) on$|" +
            "^(?:ring|normal|sound|loud|ringer|general) mode$|" +
            "^(?:turn off|switch off|disable|deactivate|exit|stop|end|cancel|leave) (?:the )?(?:silent|vibrate|vibration)(?: mode)?$|^(?:silent|vibrate|vibration)(?: mode)? off$|" +
            "^(?:take|get) (?:my |the )?(?:phone|ringer|it) off (?:silent|vibrate|mute)$|^(?:unmute|unsilence) (?:my |the )?(?:phone|ringer|calls|device|mobile)$|" +
            "^(?:put|set|switch|turn|change) (?:my |the )?(?:phone|ringer|it) (?:on |to |back to |back on )?(?:ring|normal|sound|loud)(?: mode)?$",
    )

    /** Brightness and the ringer: "brightness 50%", "dim the screen", "silent mode", "vibrate". */
    private fun phoneSettings(raw: String): Command? {
        val text = Spoken.digitize(raw).replace(slightly, "")
        brightnessSet.matchEntire(text)?.let { m ->
            val percent = m.groupValues.drop(1).first { it.isNotEmpty() }.toInt()
            return if (percent in 0..100) Command.Brightness(BrightnessChange.Set(percent)) else null
        }
        brightnessWords.matchEntire(text)?.let { m ->
            val percent = when (m.groupValues[1].ifEmpty { m.groupValues[2] }) {
                "max", "maximum", "full", "highest", "up all the way" -> 100
                "half" -> 50
                else -> 0
            }
            return Command.Brightness(BrightnessChange.Set(percent))
        }
        if (text in brightnessUp || moreBrightness.matches(text)) return Command.Brightness(BrightnessChange.Up)
        if (text in brightnessDown || lessBrightness.matches(text)) return Command.Brightness(BrightnessChange.Down)
        autoBrightness.matchEntire(text)?.let { m ->
            val off = m.groupValues[2].isNotEmpty() || m.groupValues[3] == "off"
            return Command.Brightness(BrightnessChange.Auto(on = !off))
        }
        return when {
            ringerNormal.matches(text) -> Command.Ringer(RingerMode.NORMAL)
            ringerSilent.matches(text) -> Command.Ringer(RingerMode.SILENT)
            ringerVibrate.matches(text) -> Command.Ringer(RingerMode.VIBRATE)
            else -> null
        }
    }

    private val batteryLevel = Regex(
        "^(?:(?:what(?:'s| is)|how(?:'s| is)|check|show(?: me)?|tell me|read)(?: me)? )?(?:the |my )?(?:phone(?:'s)? |current )?battery" +
            "(?: level| status| percentage| percent| life| charge| left)?(?: at| now| like| level)?$|" +
            "^how much (?:battery|charge|power|juice)(?: life)?(?: (?:do i have|have i got|is|does my phone have|does the phone have|is there|remains))?" +
            "(?: left)?(?: on (?:my|the) phone)?$|" +
            "^(?:what|which) (?:percentage|percent) is (?:my|the) (?:battery|phone)(?: at)?$|^how charged is (?:my|the) (?:phone|battery)$|" +
            "^is (?:my|the) battery (?:low|full|dying|ok|okay|good)$",
    )
    private val batteryCharging = Regex(
        "^(?:is|are) (?:my |the )?(?:phone|battery|device|it) (?:charging|plugged in|being charged|on charge|connected to (?:the |a )?charger)$|" +
            "^am i charging$|^is it charging$|" +
            "^how long (?:until|till|before|to|will it take(?: for)?|does it take(?: for)?) (?:my |the )?(?:phone |battery |it )?(?:is |to be |to get |gets |will be )?(?:fully )?(?:charged|full|charge)$|" +
            "^when will (?:my |the )?(?:phone|battery|it) be (?:fully )?(?:charged|full)$",
    )

    private fun battery(text: String): Command? = when {
        batteryCharging.matches(text) -> Command.Battery(charging = true)
        batteryLevel.matches(text) -> Command.Battery()
        else -> null
    }

    private val photo = Regex("^(?:take|snap|shoot|capture|grab)(?: me)? (?:a |an |my )?(?:photo|picture|pic|selfie|snapshot|photograph)(?: of (?:me|us|this|that|myself))?$")
    private val video = Regex(
        "^(?:record|take|shoot|capture|film|make|start recording)(?: a| an)?(?: new)? video(?: of (?:me|us|this|that|myself))?$|^start (?:a )?video recording$",
    )

    private fun camera(text: String): Command? = when {
        photo.matches(text) -> Command.Camera(video = false)
        video.matches(text) -> Command.Camera(video = true)
        else -> null
    }

    private val panelVerbs = setOf(
        "turn", "switch", "toggle", "enable", "disable", "on", "off", "the", "my", "settings", "setting", "open",
        "show", "panel", "connect", "to", "a", "go", "check", "manage", "options", "menu", "page",
        "mode", "activate", "deactivate", "disconnect", "from",
    )

    /** "put my phone in airplane mode", "take my phone off do not disturb": the phone, not a device called that. */
    private val phoneInto = Regex("^(?:put|set|switch|turn) (?:my |the )?phone (?:on|in|into|to) ")
    private val phoneOutOf = Regex("^(?:take|get) (?:my |the )?phone (?:off|out of) ")
    private val panelNames = listOf(
        "wi-fi" to SettingsPanel.WIFI, "wifi" to SettingsPanel.WIFI, "wi fi" to SettingsPanel.WIFI,
        "wireless" to SettingsPanel.WIFI,
        "bluetooth" to SettingsPanel.BLUETOOTH, "blue tooth" to SettingsPanel.BLUETOOTH,
        "mobile data" to SettingsPanel.INTERNET, "cellular data" to SettingsPanel.INTERNET,
        "cellular" to SettingsPanel.INTERNET, "internet" to SettingsPanel.INTERNET, "data" to SettingsPanel.INTERNET,
        "airplane mode" to SettingsPanel.AIRPLANE, "aeroplane mode" to SettingsPanel.AIRPLANE,
        "flight mode" to SettingsPanel.AIRPLANE, "airplane" to SettingsPanel.AIRPLANE,
        "nfc" to SettingsPanel.NFC,
        "hotspot" to SettingsPanel.HOTSPOT, "hot spot" to SettingsPanel.HOTSPOT, "tethering" to SettingsPanel.HOTSPOT,
        "volume" to SettingsPanel.VOLUME, "sound" to SettingsPanel.VOLUME, "sounds" to SettingsPanel.VOLUME,
        "battery saver" to SettingsPanel.BATTERY, "power saving" to SettingsPanel.BATTERY,
        "power saver" to SettingsPanel.BATTERY, "low power" to SettingsPanel.BATTERY, "battery" to SettingsPanel.BATTERY,
        "brightness" to SettingsPanel.DISPLAY, "display" to SettingsPanel.DISPLAY, "dark mode" to SettingsPanel.DISPLAY,
        "dark theme" to SettingsPanel.DISPLAY, "light mode" to SettingsPanel.DISPLAY,
        "location" to SettingsPanel.LOCATION, "gps" to SettingsPanel.LOCATION,
        "location services" to SettingsPanel.LOCATION,
        "do not disturb" to SettingsPanel.DND, "dnd" to SettingsPanel.DND, "focus mode" to SettingsPanel.DND,
    ).sortedByDescending { it.first.length }
        .map { (name, panel) -> Triple(Regex("(?:^| )${Regex.escape(name)}(?: |$)"), panel, name) }

    fun panel(said: String): Command? {
        val text = said.replace(phoneInto, "turn on ").replace(phoneOutOf, "turn off ")
        for ((pattern, panel, name) in panelNames) {
            if (!pattern.containsMatchIn(text)) continue
            val rest = text.replace(pattern, " ").trim()
            if (!onlyWords(rest, panelVerbs)) return null
            // A bare "data" or "display" is more likely a search; require a verb or "settings".
            if (rest.isEmpty() && name in setOf("data", "display", "sound", "sounds", "location", "airplane")) return null
            val words = words(rest)
            val requested = when {
                words.any { it == "on" || it == "enable" || it == "activate" } -> Switch.ON
                words.any { it == "off" || it == "disable" || it == "deactivate" || it == "disconnect" } -> Switch.OFF
                "toggle" in words -> Switch.TOGGLE
                else -> null
            }
            return Command.OpenPanel(panel, requested)
        }
        return null
    }
}
