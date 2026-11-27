package com.bestassistant.skills.search

import com.bestassistant.commands.Command
import com.bestassistant.integration.Step
import com.bestassistant.skills.StringsXml
import com.bestassistant.skills.assertPhrases
import com.bestassistant.skills.assertSearches
import com.bestassistant.skills.replyTo
import com.fastsearch.data.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchSkillsTest {

    private val search = SearchSkills(StringsXml()) { AppSettings() }

    @Test
    fun phrases() = assertPhrases(
        search.all,
        mapOf(
            "search youtube for cat videos" to Command.YouTubeSearch("cat videos"),
            "search on YouTube for cat videos" to Command.YouTubeSearch("cat videos"),
            "look up how to tie a tie on youtube" to Command.YouTubeSearch("how to tie a tie"),
            "watch the new trailer on youtube" to Command.YouTubeSearch("the new trailer"),
            "search youtube" to Command.OpenApp("YouTube"),
            "search for cheap flights to rome" to Command.WebSearch("cheap flights to rome"),
            "google pizza near me" to Command.WebSearch("pizza near me"),
            "search the web for best headphones" to Command.WebSearch("best headphones"),
            "search for best headphones online" to Command.WebSearch("best headphones"),
            "look up train times online" to Command.WebSearch("train times"),
            "can you search online for kotlin coroutines" to Command.WebSearch("kotlin coroutines"),
            "open spotify" to Command.OpenApp("spotify"),
            "launch the google maps app" to Command.OpenApp("google maps"),
            "open waze" to Command.OpenApp("waze"),
            "open the calendar" to Command.OpenApp("calendar"),
        ),
    )

    @Test
    fun nearMisses() = assertSearches("google maps", "chrome", "github.com", "kotlin coroutines")

    @Test
    fun replies() {
        assertEquals("Searching the web for cheap flights.", search.webSearch.replyTo(Command.WebSearch("cheap flights")))
        assertEquals("Searching YouTube for cat videos.", search.youTube.replyTo(Command.YouTubeSearch("cat videos")))
        assertEquals("Opening spotify.", search.openApp.replyTo(Command.OpenApp("spotify")))
        // An app opens as the top app result: nothing to plan.
        assertEquals(Step.Done(null), search.openApp.plan(Command.OpenApp("spotify"), null))
    }
}
