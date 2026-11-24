package com.bestassistant.commands

import com.bestassistant.integrations.homeassistant.HomeAssistantIntegration
import com.bestassistant.integrations.homeassistant.HomeRequests
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDateTime

/**
 * Pins the phrases whose patterns the parser compiles once instead of on every call (settings
 * panels, the torch, normalisation, the weather's day words, chance and reminder numbers), with
 * near-misses that must stay searches, so compiling them ahead of time can't change what they do.
 */
class CompiledPatternsTest {

    /** Saturday 17 Oct 2026, 08:15 in the morning. */
    private val morning = LocalDateTime.of(2026, 10, 17, 8, 15)

    /** With Home Assistant installed, as in the other parser tests. */
    @Before
    fun installHomeAssistant() {
        CommandParser.integrations = listOf(CommandParser.Installed(HomeAssistantIntegration.ID, HomeRequests))
    }

    @After
    fun uninstall() {
        CommandParser.integrations = emptyList()
    }

    /** Fails once, listing every phrase that doesn't parse to what's expected. */
    private fun assertParses(cases: List<Pair<String, Command?>>) {
        val wrong = cases.mapNotNull { (phrase, expected) ->
            val actual = CommandParser.parse(phrase, morning)
            if (actual == expected) null else "'$phrase': expected $expected, got $actual"
        }
        assertTrue(wrong.joinToString("\n", prefix = "\n"), wrong.isEmpty())
    }

    private fun panel(panel: SettingsPanel, requested: Switch? = null) = Command.OpenPanel(panel, requested)

    @Test
    fun settingsPanels() = assertParses(
        listOf(
            "turn on wifi" to panel(SettingsPanel.WIFI, Switch.ON),
            "wifi off" to panel(SettingsPanel.WIFI, Switch.OFF),
            "toggle wi fi" to panel(SettingsPanel.WIFI, Switch.TOGGLE),
            "wi-fi" to panel(SettingsPanel.WIFI),
            "wi-fi settings" to panel(SettingsPanel.WIFI),
            "wireless settings" to panel(SettingsPanel.WIFI),
            "turn the wifi on please" to panel(SettingsPanel.WIFI, Switch.ON),
            "bluetooth" to panel(SettingsPanel.BLUETOOTH),
            "bluetooth off" to panel(SettingsPanel.BLUETOOTH, Switch.OFF),
            "turn off blue tooth" to panel(SettingsPanel.BLUETOOTH, Switch.OFF),
            "open bluetooth settings" to panel(SettingsPanel.BLUETOOTH),
            "turn on mobile data" to panel(SettingsPanel.INTERNET, Switch.ON),
            "cellular data settings" to panel(SettingsPanel.INTERNET),
            "internet settings" to panel(SettingsPanel.INTERNET),
            "turn on airplane mode" to panel(SettingsPanel.AIRPLANE, Switch.ON),
            "flight mode" to panel(SettingsPanel.AIRPLANE),
            "nfc" to panel(SettingsPanel.NFC),
            "turn on hotspot" to panel(SettingsPanel.HOTSPOT, Switch.ON),
            "hot spot settings" to panel(SettingsPanel.HOTSPOT),
            "tethering" to panel(SettingsPanel.HOTSPOT),
            "volume" to panel(SettingsPanel.VOLUME),
            "sound settings" to panel(SettingsPanel.VOLUME),
            "battery saver" to panel(SettingsPanel.BATTERY),
            "turn on power saving" to panel(SettingsPanel.BATTERY, Switch.ON),
            "turn on dark mode" to panel(SettingsPanel.DISPLAY, Switch.ON),
            "display settings" to panel(SettingsPanel.DISPLAY),
            "turn off location" to panel(SettingsPanel.LOCATION, Switch.OFF),
            "gps" to panel(SettingsPanel.LOCATION),
            "location services" to panel(SettingsPanel.LOCATION),
            "do not disturb" to panel(SettingsPanel.DND),
            "focus mode" to panel(SettingsPanel.DND),
            // Near-misses: a bare ambiguous name, extra words, or the name inside another word.
            "data" to null,
            "display" to null,
            "location" to null,
            "airplane" to null,
            "sounds" to null,
            "wifi password" to null,
            "bluetooth speaker" to null,
            "best wifi router" to null,
            "data science" to null,
            "nfc tags" to null,
            "wifis" to null,
        ),
    )

    @Test
    fun torch() = assertParses(
        listOf(
            "turn on the flashlight" to Command.Flashlight(Switch.ON),
            "torch off" to Command.Flashlight(Switch.OFF),
            "flashlight" to Command.Flashlight(Switch.TOGGLE),
            "flash light on" to Command.Flashlight(Switch.ON),
            "switch off my torch" to Command.Flashlight(Switch.OFF),
            "use the torch" to Command.Flashlight(Switch.TOGGLE),
            "okay pocket, could you turn on the torch please?" to Command.Flashlight(Switch.ON),
            // Near-misses: the word inside another word, or with extra intent.
            "light" to null,
            "torchlight" to null,
            "flashlights" to null,
            "best flashlight 2026" to null,
            "torch song" to null,
        ),
    )

    @Test
    fun normalisation() {
        val cases = listOf(
            "Hey, set a timer" to "set a timer",
            "convert 2,5 kg to pounds" to "convert 2,5 kg to pounds",
            "1,000,000" to "1,000,000",
            "  what's   the\tweather?  " to "what's the weather",
            "timer 5 min," to "timer 5 min",
            "Okay pocket, could you turn on the torch please?" to "turn on the torch",
            "it’s raining" to "it's raining",
            "thanks" to "thanks",
        )
        val wrong = cases.mapNotNull { (input, expected) ->
            val actual = CommandParser.normalize(input)
            if (actual == expected) null else "'$input': expected '$expected', got '$actual'"
        }
        assertTrue(wrong.joinToString("\n", prefix = "\n"), wrong.isEmpty())
    }

    @Test
    fun weatherDays() = assertParses(
        listOf(
            "weather" to Command.Weather(null, WeatherDay.NOW),
            "weather today" to Command.Weather(null, WeatherDay.TODAY),
            "weather tonight" to Command.Weather(null, WeatherDay.TODAY),
            "weather tomorrow" to Command.Weather(null, WeatherDay.TOMORROW),
            "what's the weather this week" to Command.Weather(null, WeatherDay.WEEK),
            "weather for the weekend" to Command.Weather(null, WeatherDay.WEEK),
            "forecast for the next few days" to Command.Weather(null, WeatherDay.WEEK),
            "weather this weekend in paris" to Command.Weather("paris", WeatherDay.WEEK),
            "weather tomorrow in paris" to Command.Weather("paris", WeatherDay.TOMORROW),
            "weather for today in athens" to Command.Weather("athens", WeatherDay.TODAY),
            "weather in new york this week" to Command.Weather("new york", WeatherDay.WEEK),
            "how's the weather going to be tomorrow" to Command.Weather(null, WeatherDay.TOMORROW),
            "what's the weather like in london today" to Command.Weather("london", WeatherDay.TODAY),
            "is it going to rain this weekend" to Command.Weather(null, WeatherDay.WEEK),
            "will it snow in oslo tomorrow" to Command.Weather("oslo", WeatherDay.TOMORROW),
            "weather in my area" to Command.Weather(null, WeatherDay.NOW),
            "weather near me" to Command.Weather(null, WeatherDay.NOW),
            "weather london" to Command.Weather("london", WeatherDay.NOW),
            // Longer day words are tried first, and the last one found wins.
            "weather today and tomorrow" to Command.Weather("and", WeatherDay.TODAY),
            // Near-misses.
            "weather radar" to null,
            "bad weather" to null,
            "weather channel app" to null,
            "weatherman" to null,
        ),
    )

    @Test
    fun numbersInWords() = assertParses(
        listOf(
            "pick a random number between one and a hundred" to Command.Chance(ChanceKind.Number(1, 100)),
            "pick a number between 1 and a thousand" to Command.Chance(ChanceKind.Number(1, 1000)),
            "roll a hundred sided die" to Command.Chance(ChanceKind.Dice(1, 100)),
            "remind me in a week to call mom" to Command.Remind("call mom", ReminderTime.After(7 * 86400)),
            "remind me in 3 days to water the plants" to Command.Remind("water the plants", ReminderTime.After(3 * 86400)),
            "alarm at quarter to 8 in the morning" to Command.SetAlarm(7, 45),
            "hey, could you wake me up at six tomorrow morning please?" to Command.SetAlarm(6, 0),
            "alarm 9 tonight" to Command.SetAlarm(21, 0),
        ),
    )
}
