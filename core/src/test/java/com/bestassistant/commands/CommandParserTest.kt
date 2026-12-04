package com.bestassistant.commands

import com.bestassistant.commands.route.CommandRouter
import com.bestassistant.commands.route.MatcherOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId

class CommandParserTest {

    /** Saturday 17 Oct 2026, 08:15 in the morning. */
    private val morning = LocalDateTime.of(2026, 10, 17, 8, 15)

    /** With no integrations installed: these are PocketSearch's own requests. */
    private fun parse(text: String, now: LocalDateTime = morning) = CommandRouter(MatcherOrder.installed(emptyList())).parse(text, now)

    private fun alarm(text: String, now: LocalDateTime = morning): Command.SetAlarm {
        val command = parse(text, now)
        assertTrue("expected an alarm for '$text', got $command", command is Command.SetAlarm)
        return command as Command.SetAlarm
    }

    private fun timer(text: String): Command.SetTimer {
        val command = parse(text)
        assertTrue("expected a timer for '$text', got $command", command is Command.SetTimer)
        return command as Command.SetTimer
    }

    @Test
    fun alarmsWithExplicitTimes() {
        assertEquals(Command.SetAlarm(7, 30), alarm("set an alarm for 7:30 am"))
        assertEquals(Command.SetAlarm(19, 30), alarm("alarm 7:30pm"))
        assertEquals(Command.SetAlarm(6, 0), alarm("wake me up at 6am"))
        assertEquals(Command.SetAlarm(7, 0), alarm("alarm 07:00"))
        assertEquals(Command.SetAlarm(21, 45), alarm("Set alarm 21:45."))
        assertEquals(Command.SetAlarm(7, 30), alarm("alarm 0730"))
        assertEquals(Command.SetAlarm(12, 0), alarm("alarm at noon"))
        assertEquals(Command.SetAlarm(0, 0), alarm("alarm midnight"))
        assertEquals(Command.SetAlarm(7, 30), alarm("alarm for half past 7 am"))
        assertEquals(Command.SetAlarm(7, 45), alarm("alarm at quarter to 8 in the morning"))
        assertEquals(Command.SetAlarm(6, 0), alarm("hey, could you wake me up at six tomorrow morning please?"))
    }

    @Test
    fun ambiguousAlarmTimesPickTheNextOccurrence() {
        // At 08:15, "7" next happens at 19:00, "9" at 09:00.
        assertEquals(19, alarm("alarm 7").hour)
        assertEquals(9, alarm("alarm 9").hour)
        // Late in the evening, "7" means tomorrow morning.
        assertEquals(7, alarm("alarm 7", LocalDateTime.of(2026, 10, 17, 23, 0)).hour)
        assertEquals(7, alarm("alarm 7 in the morning").hour)
        assertEquals(21, alarm("alarm 9 tonight").hour)
    }

    @Test
    fun relativeAlarmsAndLabels() {
        assertEquals(Command.SetAlarm(8, 45), alarm("alarm in 30 minutes"))
        assertEquals(Command.SetAlarm(16, 15), alarm("wake me up in 8 hours"))
        assertEquals(Command.SetAlarm(6, 0, "gym"), alarm("alarm 6am gym"))
        assertEquals(Command.SetAlarm(6, 0, "gym"), alarm("set an alarm for 6am called gym"))
    }

    private fun days(vararg days: DayOfWeek) = days.toSet()

    @Test
    fun alarmsOnDays() {
        // Saturday, 08:15.
        val workweek = days(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
        assertEquals(Command.SetAlarm(7, 0, days = days(DayOfWeek.MONDAY), once = true), alarm("set an alarm for monday at 7"))
        assertEquals(Command.SetAlarm(7, 0, days = days(DayOfWeek.MONDAY)), alarm("wake me up every monday at 7"))
        assertEquals(Command.SetAlarm(7, 0, days = DayOfWeek.entries.toSet()), alarm("set an alarm every day at 7"))
        assertEquals(Command.SetAlarm(7, 0, days = DayOfWeek.entries.toSet()), alarm("wake me up every morning at 7"))
        assertEquals(Command.SetAlarm(22, 0, days = DayOfWeek.entries.toSet()), alarm("set an alarm every night at 10"))
        assertEquals(Command.SetAlarm(6, 30, days = workweek), alarm("set an alarm for 6:30 on weekdays"))
        assertEquals(Command.SetAlarm(6, 30, days = workweek), alarm("wake me up at 6:30 monday to friday"))
        assertEquals(Command.SetAlarm(10, 0, days = days(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)), alarm("alarm at 10 on weekends"))
        assertEquals(
            Command.SetAlarm(18, 0, "gym", days(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY)),
            alarm("set an alarm for 6 pm every tuesday and thursday called gym"),
        )
        assertEquals(Command.SetAlarm(18, 0, "sunday roast"), alarm("set an alarm for 6 pm called sunday roast"))
        // It would ring then anyway: once is enough.
        assertEquals(Command.SetAlarm(7, 0), alarm("wake me up tomorrow at 7"))
        assertEquals(Command.SetAlarm(7, 0), alarm("set an alarm for sunday at 7"))
        assertEquals(Command.SetAlarm(21, 0), alarm("set an alarm for saturday at 9 pm"))
        // Not today at 20:00.
        assertEquals(Command.SetAlarm(20, 0, days = days(DayOfWeek.SUNDAY), once = true), alarm("set an alarm for 8 pm tomorrow"))
    }

    @Test
    fun alarmsRingNext() {
        val monday = Command.SetAlarm(7, 0, days = days(DayOfWeek.MONDAY))
        assertEquals(LocalDateTime.of(2026, 10, 19, 7, 0), monday.next(morning))
        assertEquals(LocalDateTime.of(2026, 10, 26, 7, 0), monday.next(LocalDateTime.of(2026, 10, 19, 7, 0)))
        assertEquals(LocalDateTime.of(2026, 10, 18, 7, 0), Command.SetAlarm(7, 0).next(morning))
    }

    @Test
    fun timers() {
        assertEquals(Command.SetTimer(300), timer("timer 5 min"))
        assertEquals(Command.SetTimer(300), timer("set a timer for 5 minutes"))
        assertEquals(Command.SetTimer(300), timer("5 minute timer"))
        assertEquals(Command.SetTimer(300), timer("timer 5"))
        assertEquals(Command.SetTimer(5400), timer("set a timer for 1 hour and 30 minutes"))
        assertEquals(Command.SetTimer(5400), timer("timer 1h30"))
        assertEquals(Command.SetTimer(5400), timer("timer for an hour and a half"))
        assertEquals(Command.SetTimer(1800), timer("half an hour timer"))
        assertEquals(Command.SetTimer(90), timer("countdown 90 seconds"))
        assertEquals(Command.SetTimer(1500), timer("set a timer for twenty-five minutes"))
        assertEquals(Command.SetTimer(600, "pasta"), timer("10 minute pasta timer"))
        assertEquals(Command.SetTimer(600, "pasta"), timer("set a timer for 10 minutes for pasta"))
        assertEquals(Command.SetTimer(150), timer("timer 2.5 min"))
    }

    @Test
    fun showClockScreens() {
        assertEquals(Command.ShowAlarms, parse("alarms"))
        assertEquals(Command.ShowAlarms, parse("show my alarms"))
        assertEquals(Command.ShowTimers, parse("timer"))
        assertEquals(Command.ShowTimers, parse("timers"))
    }

    @Test
    fun deviceControls() {
        assertEquals(Command.Flashlight(Switch.ON), parse("turn on the flashlight"))
        assertEquals(Command.Flashlight(Switch.OFF), parse("torch off"))
        assertEquals(Command.Flashlight(Switch.TOGGLE), parse("flashlight"))
        assertEquals(Command.Volume(VolumeChange.Up), parse("volume up"))
        assertEquals(Command.Volume(VolumeChange.Down), parse("turn it down"))
        assertEquals(Command.Volume(VolumeChange.Set(40)), parse("set volume to 40%"))
        assertEquals(Command.Volume(VolumeChange.Set(100)), parse("max volume"))
        assertEquals(Command.Volume(VolumeChange.Mute), parse("mute"))
        assertEquals(Command.Media(MediaAction.PAUSE), parse("pause the music"))
        assertEquals(Command.Media(MediaAction.NEXT), parse("next song"))
        assertEquals(Command.Media(MediaAction.PLAY), parse("resume"))
        assertEquals(Command.OpenPanel(SettingsPanel.WIFI, Switch.ON), parse("turn on wifi"))
        assertEquals(Command.OpenPanel(SettingsPanel.BLUETOOTH, Switch.OFF), parse("bluetooth off"))
        assertEquals(Command.OpenPanel(SettingsPanel.WIFI, null), parse("wi-fi"))
        assertEquals(Command.OpenPanel(SettingsPanel.DND, null), parse("do not disturb"))
        assertEquals(Command.OpenPanel(SettingsPanel.BLUETOOTH, null), parse("open bluetooth settings"))
        assertEquals(Command.OpenPanel(SettingsPanel.VOLUME, null), parse("volume"))
    }

    @Test
    fun weather() {
        assertEquals(Command.Weather(null, WeatherDay.NOW), parse("weather"))
        assertEquals(Command.Weather(null, WeatherDay.NOW), parse("what's the weather like?"))
        assertEquals(Command.Weather("london", WeatherDay.NOW), parse("weather in London"))
        assertEquals(Command.Weather("london", WeatherDay.NOW), parse("weather london"))
        assertEquals(Command.Weather("london", WeatherDay.NOW), parse("london weather"))
        assertEquals(Command.Weather("paris", WeatherDay.TOMORROW), parse("weather tomorrow in paris"))
        assertEquals(Command.Weather(null, WeatherDay.TOMORROW), parse("will it rain tomorrow"))
        assertEquals(Command.Weather(null, WeatherDay.TOMORROW), parse("tomorrow's weather"))
        assertEquals(Command.Weather("new york", WeatherDay.WEEK), parse("forecast for new york this week"))
        assertEquals(Command.Weather(null, WeatherDay.NOW), parse("how cold is it outside"))
        assertEquals(Command.Weather(null, WeatherDay.TODAY), parse("do i need an umbrella today"))
    }

    @Test
    fun clockAndConversions() {
        assertEquals(Command.Clock(null, null), parse("what time is it"))
        assertEquals(Command.Clock(null, null), parse("what's the date today"))
        val tokyo = parse("time in tokyo") as Command.Clock
        assertEquals(ZoneId.of("Asia/Tokyo"), tokyo.zone)
        assertEquals("Tokyo", tokyo.place)
        assertEquals(ZoneId.of("America/New_York"), (parse("what time is it in new york") as Command.Clock).zone)
        assertEquals(ZoneId.of("America/Los_Angeles"), (parse("sf time") as Command.Clock).zone)

        val km = (parse("5 km to miles") as Command.Convert).conversion
        assertEquals(3.10686, km.result, 1e-5)
        val f = (parse("100f in c") as Command.Convert).conversion
        assertEquals(37.7778, f.result, 1e-4)
        val grams = (parse("how many grams in a pound") as Command.Convert).conversion
        assertEquals(453.592, grams.result, 1e-3)
        assertEquals("3.10686", km.plainResult)
    }

    @Test
    fun peopleAppsAndPlaces() {
        assertEquals(Command.Call("mom"), parse("call mom"))
        assertEquals(Command.Call("alex smith"), parse("call alex smith on mobile"))
        assertEquals(Command.DialNumber("+15551234567"), parse("call +1 555 123 4567"))
        assertEquals(Command.Message("alex", "on my way"), parse("text alex saying on my way"))
        assertEquals(Command.Message("mom", null), parse("send a message to mom"))
        assertEquals(Command.OpenApp("spotify"), parse("open spotify"))
        assertEquals(Command.OpenApp("google maps"), parse("launch the google maps app"))
        assertEquals(Command.Navigate("airport"), parse("navigate to the airport"))
        assertEquals(Command.Navigate("eiffel tower"), parse("take me to eiffel tower"))
        assertEquals(Command.Navigate("berlin", map = true), parse("show berlin on the map"))
        assertEquals(Command.Camera(video = false), parse("take a selfie"))
        assertEquals(Command.Camera(video = true), parse("record a video"))
    }

    @Test
    fun music() {
        assertEquals(Command.PlayMusic("iron maiden", MusicApp.SPOTIFY), parse("playing Iron maiden in spotify"))
        assertEquals(Command.PlayMusic("iron maiden", MusicApp.SPOTIFY), parse("play iron maiden on spotify"))
        assertEquals(Command.PlayMusic("iron maiden", MusicApp.SPOTIFY), parse("Play Iron Maiden on Spotify."))
        assertEquals(Command.PlayMusic("metallica", MusicApp.YOUTUBE_MUSIC), parse("play some Metallica on YouTube Music"))
        assertEquals(Command.PlayMusic("lofi beats", MusicApp.YOUTUBE), parse("put on lofi beats on youtube"))
        assertEquals(Command.PlayMusic("the number of the beast", null), parse("play the number of the beast"))
        assertEquals(Command.PlayMusic("jazz", null), parse("I want to listen to some jazz"))
        assertEquals(Command.OpenApp("Spotify"), parse("play spotify"))
        // The media keys keep their meaning.
        assertEquals(Command.Media(MediaAction.PLAY), parse("play music"))
        assertEquals(Command.Media(MediaAction.NEXT), parse("play next song"))
    }

    @Test
    fun musicKinds() {
        assertEquals(
            Command.PlayMusic("fear of the dark", MusicApp.SPOTIFY, MusicKind.SONG, "iron maiden"),
            parse("play the song fear of the dark by iron maiden on spotify"),
        )
        assertEquals(Command.PlayMusic("fear of the dark", null, MusicKind.SONG, "iron maiden"), parse("play fear of the dark by iron maiden"))
        assertEquals(Command.PlayMusic("stand by me", null, MusicKind.SONG, "ben e king"), parse("play stand by me by ben e king"))
        assertEquals(Command.PlayMusic("stand by me", null), parse("play stand by me"))
        assertEquals(Command.PlayMusic("hallowed be thy name", null, MusicKind.SONG), parse("play the song hallowed be thy name"))
        assertEquals(Command.PlayMusic("powerslave", null, MusicKind.ALBUM), parse("play the album powerslave"))
        assertEquals(Command.PlayMusic("metallica", MusicApp.SPOTIFY, MusicKind.ARTIST), parse("play songs by metallica on spotify"))
        assertEquals(Command.PlayMusic("the beatles", null), parse("play the beatles"))

        assertEquals(Command.PlayMusic("workout", MusicApp.SPOTIFY, MusicKind.PLAYLIST), parse("play my workout playlist on spotify"))
        assertEquals(Command.PlayMusic("road trip", null, MusicKind.PLAYLIST), parse("play the playlist road trip"))
        assertEquals(Command.PlayMusic("chill vibes", null, MusicKind.PLAYLIST), parse("play playlist called chill vibes"))
        assertEquals(Command.PlayMusic("road trip", null, MusicKind.PLAYLIST), parse("play my playlist road trip"))
        assertEquals(Command.PlayMusic("my liked songs", MusicApp.SPOTIFY, MusicKind.LIKED), parse("play my liked songs on spotify"))
    }

    @Test
    fun wikipedia() {
        assertEquals(Command.Lookup("quasar"), parse("what is a quasar?"))
        assertEquals(Command.Lookup("ada lovelace"), parse("Who was Ada Lovelace"))
        assertEquals(Command.Lookup("eiffel tower"), parse("what's the eiffel tower"))
        assertEquals(Command.Lookup("capital of australia"), parse("what is the capital of Australia"))
        assertEquals(Command.Lookup("lisbon"), parse("tell me about Lisbon"))
        assertEquals(Command.Lookup("theory of relativity"), parse("tell me about the theory of relativity"))
        assertEquals(Command.Lookup("black holes"), parse("black holes wikipedia"))
        // Other parts of the assistant answer these.
        assertEquals(Command.Clock(null, null), parse("what time is it"))
        assertEquals(Command.Weather(null, WeatherDay.NOW), parse("what's the weather"))
        assertTrue(parse("what is 5 km in miles") is Command.Convert)
        assertNull(parse("what is 12*7"))
        assertNull(parse("what's up"))
    }

    @Test
    fun ordinarySearchesStaySearches() {
        val searches = listOf(
            "", "chrome", "play", "next", "alarm clock", "fire alarm", "weather channel app", "bad weather",
            "screen time", "drive", "drive files", "where is the liver", "kotlin coroutines", "data", "display",
            "12*(3+4)", "github.com", "light", "2 apples to oranges", "youtube music", "spotify",
            "play store", "play games", "playstation",
        )
        for (text in searches) {
            assertNull("'$text' should be a plain search, got ${parse(text)}", parse(text))
        }
    }

    @Test
    fun playerControls() {
        assertEquals(Command.NowPlaying, parse("what's playing?"))
        assertEquals(Command.NowPlaying, parse("what song is this"))
        assertEquals(Command.LikeSong, parse("like this song"))
        assertEquals(Command.LikeSong, parse("add this to my liked songs"))
        assertEquals(Command.Shuffle(true), parse("turn on shuffle"))
        assertEquals(Command.Shuffle(false), parse("shuffle off"))
        assertEquals(Command.Repeat(true), parse("repeat this song"))
        assertEquals(Command.Repeat(false), parse("stop repeating"))
        // "shuffle <artist>" still plays music.
        assertEquals(Command.PlayMusic("metallica", null), parse("shuffle metallica"))
    }

    @Test
    fun wakePhraseIsNotPartOfTheRequest() {
        assertEquals(Command.SetTimer(300), parse("ok pocket, set a timer for 5 minutes"))
        assertEquals(Command.Media(MediaAction.NEXT), parse("hey pocket next song"))
    }

    @Test
    fun spokenNumbers() {
        assertEquals("25 minutes", Spoken.digitize("twenty-five minutes"))
        assertEquals("7 30", Spoken.digitize("seven thirty"))
        assertNotNull(Spoken.clock("7 30"))
        assertNull(Spoken.clock("25:00"))
        assertNull(Spoken.clock("13pm"))
        assertNull(Spoken.duration("pasta"))
    }

    @Test
    fun directionsHomeAndWork() {
        val home = Command.Navigate("home", SavedPlace.HOME)
        val work = Command.Navigate("work", SavedPlace.WORK)
        assertEquals(home, parse("take me home"))
        assertEquals(home, parse("navigate home"))
        assertEquals(home, parse("navigate to my house"))
        assertEquals(home, parse("go home"))
        assertEquals(home, parse("drive home"))
        assertEquals(home, parse("hey pocket, take me home please"))
        assertEquals(work, parse("take me to work"))
        assertEquals(work, parse("directions to the office"))
        assertEquals(work, parse("go to work"))
        assertEquals(Command.Navigate("home", SavedPlace.HOME, NavigationApp.WAZE), parse("take me home with waze"))
        assertEquals(Command.Navigate("home", SavedPlace.HOME, NavigationApp.WAZE), parse("waze home"))
        assertEquals(Command.Navigate("work", SavedPlace.WORK, NavigationApp.GOOGLE_MAPS), parse("navigate to work using google maps"))
        assertEquals(Command.Navigate("airport", app = NavigationApp.WAZE), parse("navigate to the airport on waze"))
        assertEquals(Command.Navigate("airport", app = NavigationApp.WAZE), parse("waze to the airport"))
        assertEquals(Command.Navigate("airport"), parse("let's go to the airport"))
        // A place on a map is shown, not routed to.
        assertEquals(Command.Navigate("berlin", map = true), parse("show me berlin on the map"))
        // Still not navigation.
        assertEquals(Command.OpenApp("waze"), parse("open waze"))
        assertEquals(null, parse("ways to save money"))
        assertEquals(Command.OpenApp("google maps"), parse("open google maps"))
    }

    @Test
    fun webSearch() {
        assertEquals(Command.WebSearch("cheap flights to rome"), parse("search for cheap flights to rome"))
        assertEquals(Command.WebSearch("pizza near me"), parse("search pizza near me"))
        assertEquals(Command.WebSearch("pizza near me"), parse("google pizza near me"))
        assertEquals(Command.WebSearch("best headphones"), parse("search the web for best headphones"))
        assertEquals(Command.WebSearch("best headphones"), parse("search for best headphones online"))
        assertEquals(Command.WebSearch("train times"), parse("look up train times online"))
        assertEquals(Command.WebSearch("kotlin coroutines"), parse("can you search online for kotlin coroutines"))
        // "google maps" is the app; Wikipedia keeps its own phrasing.
        assertEquals(null, parse("google maps"))
        assertEquals(Command.Lookup("quasar"), parse("search wikipedia for quasar"))
        assertEquals(Command.Lookup("quasar"), parse("look up quasar"))
    }

    private val today = morning.toLocalDate()

    @Test
    fun youTubeSearches() {
        assertEquals(Command.YouTubeSearch("cat videos"), parse("search youtube for cat videos"))
        assertEquals(Command.YouTubeSearch("cat videos"), parse("search on YouTube for cat videos"))
        assertEquals(Command.YouTubeSearch("how to tie a tie"), parse("look up how to tie a tie on youtube"))
        assertEquals(Command.YouTubeSearch("lofi beats"), parse("youtube search lofi beats"))
        assertEquals(Command.YouTubeSearch("the new trailer"), parse("watch the new trailer on youtube"))
        assertEquals(Command.OpenApp("YouTube"), parse("search youtube"))
        // Music on YouTube is still "play", and other searches stay web searches.
        assertEquals(Command.PlayMusic("lofi beats", MusicApp.YOUTUBE), parse("play lofi beats on youtube"))
        assertEquals(Command.WebSearch("pizza near me"), parse("search pizza near me"))
    }

    @Test
    fun reminders() {
        // Saturday 08:15: "at 5" is this afternoon.
        assertEquals(Command.Remind("call mom", ReminderTime.At(today, 17, 0)), parse("remind me at 5 to call mom"))
        assertEquals(Command.Remind("call mom", ReminderTime.At(today, 17, 0)), parse("remind me to call mom at 5"))
        assertEquals(Command.Remind("check the oven", ReminderTime.After(1200)), parse("remind me in 20 minutes to check the oven"))
        assertEquals(Command.Remind(null, ReminderTime.After(1200)), parse("remind me in twenty minutes"))
        assertEquals(Command.Remind("pay the rent", ReminderTime.At(today.plusDays(1), 9, 0)), parse("remind me tomorrow at 9 to pay the rent"))
        assertEquals(Command.Remind("pay the rent", ReminderTime.At(today.plusDays(1), 9, 0)), parse("remind me tomorrow to pay the rent"))
        assertEquals(Command.Remind("take out the trash", ReminderTime.At(today, 20, 0)), parse("remind me to take out the trash tonight"))
        assertEquals(Command.Remind("watch the game", ReminderTime.At(today, 19, 30)), parse("set a reminder for 7:30 pm to watch the game"))
        assertEquals(Command.Remind("book a table for 4", ReminderTime.At(today, 20, 0)), parse("remind me to book a table for 4 at 8"))
        assertEquals(Command.Remind("call the bank", ReminderTime.At(today.plusDays(2), 9, 0)), parse("remind me on monday to call the bank"))
        assertEquals(Command.Remind("call the bank", ReminderTime.At(today.plusDays(2), 15, 0)), parse("remind me on monday at 3 to call the bank"))
        assertEquals(Command.Remind("put the cake in", ReminderTime.After(600)), parse("remind me to put the cake in in 10 minutes"))
        assertEquals(Command.Remind("water the plants", ReminderTime.After(3 * 86400)), parse("remind me in 3 days to water the plants"))
        assertEquals(Command.Remind(null, ReminderTime.After(600)), parse("set a reminder for 10 minutes"))
        assertEquals(Command.Remind("call mom", null), parse("remind me to call mom"))
        assertEquals(Command.Remind(null, null), parse("remind me"))
        assertEquals(Command.ShowReminders, parse("show my reminders"))
        assertEquals(Command.ShowReminders, parse("what are my reminders"))
        assertEquals(Command.CancelReminders, parse("cancel all my reminders"))
        // Alarms and timers are still theirs.
        assertEquals(Command.SetAlarm(7, 0), parse("set an alarm for 7 am"))
        assertEquals(Command.SetTimer(600), parse("set a timer for 10 minutes"))
    }

    @Test
    fun reminderAnswers() {
        assertEquals(ReminderTime.At(today, 17, 0), CommandParser.reminderTime("at 5", morning))
        assertEquals(ReminderTime.At(today, 17, 0), CommandParser.reminderTime("5 pm", morning))
        assertEquals(ReminderTime.After(600), CommandParser.reminderTime("in ten minutes", morning))
        assertEquals(ReminderTime.At(today.plusDays(1), 9, 0), CommandParser.reminderTime("tomorrow", morning))
        assertNull(CommandParser.reminderTime("whenever", morning))
        assertEquals(Command.Remind("call mom", ReminderTime.At(today, 17, 0)), CommandParser.reminderAbout("to call mom at 5", morning))
    }

    @Test
    fun nameDays() {
        assertEquals(Command.NameDays(today), parse("who celebrates today"))
        assertEquals(Command.NameDays(today), parse("whose name day is it today"))
        assertEquals(Command.NameDays(today.plusDays(1)), parse("name days tomorrow"))
        assertEquals(Command.NameDays(today), parse("name days"))
        assertEquals(Command.NameDay("Eleni"), parse("when is Eleni's name day"))
        assertEquals(Command.NameDay("George"), parse("when does george celebrate"))
        assertEquals(Command.NameDay("Maria"), parse("name day of maria"))
    }

    @Test
    fun parkingAndLocation() {
        assertEquals(Command.SaveParking, parse("remember where I parked"))
        assertEquals(Command.SaveParking, parse("I parked here"))
        assertEquals(Command.FindCar(directions = true), parse("take me to my car"))
        assertEquals(Command.FindCar(directions = true), parse("navigate back to my car"))
        assertEquals(Command.FindCar(directions = false), parse("where did I park"))
        assertEquals(Command.FindCar(directions = false), parse("where's my car"))
        assertEquals(Command.ShareLocation("alex"), parse("send alex my location"))
        assertEquals(Command.ShareLocation("alex"), parse("send my location to alex"))
        assertEquals(Command.ShareLocation("mom"), parse("tell mom where I am"))
        assertEquals(Command.ShareLocation("dad"), parse("share my location with dad"))
        // Directions elsewhere and plain messages are unchanged.
        assertTrue(parse("take me to the airport") is Command.Navigate)
        assertEquals(Command.Message("alex", "on my way"), parse("text alex saying on my way"))
    }
}
