package com.bestassistant.commands.route

import com.bestassistant.commands.match.RoutineTrigger
import com.bestassistant.integrations.homeassistant.HomeAssistantIntegration
import com.bestassistant.integrations.homeassistant.HomeRequests
import com.bestassistant.integrations.jellyfin.JellyfinIntegration
import com.bestassistant.integrations.jellyfin.JellyfinRequests
import com.bestassistant.integrations.jellyfin.Library
import com.bestassistant.integrations.tasker.TaskRequests
import com.bestassistant.integrations.tasker.TaskerIntegration
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/**
 * The phrases two matchers both accept, where [MatcherOrder] alone decides what they mean. Each
 * pair allowed below says why the one asked first is right; a pair that isn't there fails the
 * test, naming a phrase, so a new overlap is a decision made on purpose.
 */
class MatcherOverlapTest {

    /** Saturday 17 Oct 2026, 08:15 in the morning, as in the parser tests. */
    private val now = LocalDateTime.of(2026, 10, 17, 8, 15)

    /** Tasker, Jellyfin (knowing one movie) and Home Assistant installed, and one routine, as in the corpus. */
    private val router = CommandRouter(
        MatcherOrder.installed(
            listOf(
                TaskerIntegration.ID to TaskRequests,
                JellyfinIntegration.ID to JellyfinRequests({ true }, Library().apply { set(listOf("Inception")) }),
                HomeAssistantIntegration.ID to HomeRequests,
            ),
            listOf(RoutineTrigger("Good morning", setOf("good morning", "morning routine"))),
        ),
    )

    private val allowedOverlaps: Set<Set<String>> = setOf(
        // An integration asked at both slots answers at the first: "turn off all the lights".
        setOf("home_assistant.early", "home_assistant.late"),
        setOf("jellyfin.early", "jellyfin.late"),
        // At the same slot, Tasker, then Jellyfin, then Home Assistant (Integrations.ORDER): "tasker lights on"
        // names Tasker, "pause the movie on the tv" is what's playing, not a device.
        setOf("tasker.late", "home_assistant.late"),
        setOf("jellyfin.early", "home_assistant.early"),
        // The early slot before the late one: "turn on subtitles" is Jellyfin's; Home Assistant only takes it late.
        setOf("jellyfin.early", "home_assistant.late"),
        // The phone's own controls before Home Assistant's: "turn on the flashlight", "mute my phone",
        // "turn on shuffle", "turn off wifi", "turn off the 7:30 pm alarm".
        setOf("flashlight", "home_assistant.late"),
        setOf("phoneSettings", "home_assistant.late"),
        setOf("media", "home_assistant.late"),
        setOf("panel", "home_assistant.late"),
        setOf("clockControls", "home_assistant.late"),
        setOf("alarm", "home_assistant.late"),
        // The house before the weather and Wikipedia: "what's the temperature in the bedroom".
        setOf("home_assistant.early", "weather"),
        setOf("home_assistant.early", "lookup"),
        // A movie before a song: "play inception". "play the next episode" is Jellyfin's too: the early
        // slot takes it, before music and long before Jellyfin is asked again late.
        setOf("jellyfin.early", "music"),
        setOf("music", "jellyfin.late"),
        // Integrations before apps: "run task bedtime", "open the blinds", "start the vacuum".
        setOf("tasker.late", "openApp"),
        setOf("home_assistant.early", "openApp"),
        setOf("home_assistant.late", "openApp"),
        // "cancel my 7am alarm" cancels it, rather than setting a 7am alarm called "cancel".
        setOf("clockControls", "alarm"),
        // The player's keys before music: "play next song", "shuffle off".
        setOf("media", "music"),
        // "battery" is the level, not the battery saver.
        setOf("battery", "panel"),
        // "ring mode" is the ringer, not calling someone called "mode".
        setOf("phoneSettings", "call"),
        // "call the last number again" redials.
        setOf("calls", "call"),
        // "take me to my car" is the parked car.
        setOf("parking", "navigate"),
        // "text alex my current location" sends where I am.
        setOf("shareLocation", "message"),
        // "what's the date today" is the clock's.
        setOf("clock", "dates"),
        // The phone's clock, reminders, calendar and volume before the house: "set alarm for 8 in the evening",
        // "set reminder to call mom at 5", "put dentist on my calendar tomorrow at 5", "turn the volume up to 50".
        setOf("alarm", "home_assistant.early"),
        setOf("reminder", "home_assistant.late"),
        setOf("calendar", "home_assistant.late"),
        setOf("volume", "home_assistant.late"),
        // "add a reminder to call mom at 5" is a reminder, not an event.
        setOf("reminder", "calendar"),
        // "put on the flashlight" isn't a song.
        setOf("flashlight", "music"),
        // Muting the sound and changing the ringer, rather than their settings: "turn the sound off", "sound mode".
        setOf("volume", "panel"),
        setOf("phoneSettings", "panel"),
        // YouTube before the web search: "search youtube for cat videos".
        setOf("youTube", "webSearch"),
        // What PocketSearch answers itself, before a Wikipedia article: "what's on my calendar", "what's the
        // weather", "define serendipity", "what is 5 km in miles", "look up train times online".
        setOf("youTube", "lookup"),
        setOf("reminder", "lookup"),
        setOf("currency", "lookup"),
        setOf("conversion", "lookup"),
        setOf("calendar", "lookup"),
        setOf("battery", "lookup"),
        setOf("weather", "lookup"),
        setOf("clock", "lookup"),
        setOf("dates", "lookup"),
        setOf("dictionary", "lookup"),
        setOf("webSearch", "lookup"),
        setOf("alarm", "lookup"),
        setOf("media", "lookup"),
        setOf("whereAmI", "lookup"),
        setOf("sun", "lookup"),
        // What PocketSearch does itself, before opening an app of that name: "show me my schedule",
        // "show me berlin on the map", "start recording video", "open wifi settings".
        setOf("youTube", "openApp"),
        setOf("reminder", "openApp"),
        setOf("timer", "openApp"),
        setOf("alarm", "openApp"),
        setOf("flashlight", "openApp"),
        setOf("media", "openApp"),
        setOf("calendar", "openApp"),
        setOf("camera", "openApp"),
        setOf("navigate", "openApp"),
        setOf("panel", "openApp"),
    )

    /** The golden corpus's phrases once it's merged, and the characterisation phrases while they're here. */
    private fun phrases(): List<String> = listOf("/golden/commands.tsv", "/characterisation/router.tsv")
        .flatMap { path -> javaClass.getResourceAsStream(path)?.bufferedReader()?.readLines().orEmpty() }
        .filter { it.isNotBlank() && !it.startsWith("#") }
        .map { it.substringBefore('\t') }
        .distinct()

    @Test
    fun noNewOverlaps() {
        val phrases = phrases()
        assertTrue("only ${phrases.size} phrases", phrases.size >= 700)
        val found = LinkedHashMap<Set<String>, String>()
        for (phrase in phrases) {
            val ids = router.matching(phrase, now)
            for (i in ids.indices) for (j in i + 1 until ids.size) found.getOrPut(setOf(ids[i], ids[j])) { phrase }
        }
        val unexpected = found.filterKeys { it !in allowedOverlaps }
        assertTrue(
            "new overlaps, decide their order in MatcherOrder and allow them here:\n" +
                unexpected.entries.joinToString("\n") { (pair, phrase) -> "'$phrase': ${pair.joinToString(" and ")}" },
            unexpected.isEmpty(),
        )
    }
}
