package com.bestassistant.commands.route

import com.bestassistant.commands.Command
import com.bestassistant.commands.Switch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class CommandRouterTest {

    /** Saturday 17 Oct 2026, 08:15 in the morning, as in the parser tests. */
    private val morning = LocalDateTime.of(2026, 10, 17, 8, 15)

    private val torch = Matcher("torch") { u -> Command.Flashlight(Switch.ON).takeIf { u.text == "torch" } }
    private val anything = Matcher("anything") { u -> Command.WebSearch(u.text) }

    @Test
    fun firstMatchWins() {
        assertEquals(Command.Flashlight(Switch.ON), CommandRouter(listOf(torch, anything)).parse("torch", morning))
        assertEquals(Command.WebSearch("torch"), CommandRouter(listOf(anything, torch)).parse("torch", morning))
        assertEquals(Command.WebSearch("lamp"), CommandRouter(listOf(torch, anything)).parse("lamp", morning))
        // Every matcher that accepts it is still found, in order.
        assertEquals(listOf("torch", "anything"), CommandRouter(listOf(torch, anything)).matching("torch", morning))
        assertEquals(listOf("anything"), CommandRouter(listOf(torch, anything)).matching("lamp", morning))
        assertNull(CommandRouter(listOf(torch)).parse("lamp", morning))
    }

    @Test
    fun emptyAndTooLongAreSearches() {
        val router = CommandRouter(listOf(anything))
        for (input in listOf("", "   ", "?!", "a".repeat(161), "please ${"a".repeat(161)}")) {
            assertNull("'$input'", router.parse(input, morning))
            assertEquals("'$input'", emptyList<String>(), router.matching(input, morning))
        }
        // Up to 160 characters once "please" and the like are gone.
        assertEquals(Command.WebSearch("a".repeat(160)), router.parse("please ${"a".repeat(160)}", morning))
    }

    @Test
    fun utteranceForms() {
        val u = Utterance("Hey Pocket, timer for twenty-five minutes please!", morning)
        assertEquals("timer for twenty-five minutes", u.text)
        assertEquals(listOf("timer", "for", "twenty-five", "minutes"), u.words)
        assertEquals("timer for 25 minutes", u.digitized)
        assertEquals(morning, u.now)
    }
}
