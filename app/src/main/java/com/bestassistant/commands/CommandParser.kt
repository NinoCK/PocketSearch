package com.bestassistant.commands

import com.bestassistant.commands.match.CalendarMatchers
import com.bestassistant.commands.match.ReminderMatchers
import com.bestassistant.commands.match.Words
import com.bestassistant.commands.route.CommandRouter
import com.bestassistant.commands.route.Matcher
import com.bestassistant.commands.route.MatcherOrder
import com.bestassistant.integration.RequestParser
import com.bestassistant.integration.Slot
import java.time.LocalDateTime
import java.util.Locale

/**
 * Turns what the user typed or said into a [Command], or null when it's an ordinary search.
 *
 * Deliberately rule-based: every phrase that works is one a matcher in `commands/match` accepts,
 * so the same words always do the same thing. Matchers are strict about leftover words, so "alarm
 * clock app" or "call of duty" stay searches instead of turning into commands.
 */
object CommandParser {

    /** An installed integration's own requests, found by [parser] and run by the integration with [id]. */
    class Installed(val id: String, val parser: RequestParser)

    /** The installed integrations, asked in this order at their [Slot]s; kept up to date by the app. */
    @Volatile
    var integrations: List<Installed> = emptyList()

    /** A routine the user set up: what it's called, and the [phrases] that run it (already [normalize]d). */
    class RoutineTrigger(val name: String, val phrases: Set<String>)

    /** The user's routines; their phrases come before everything else. Kept up to date by the app. */
    @Volatile
    var routines: List<RoutineTrigger> = emptyList()

    fun parse(input: String, now: LocalDateTime = LocalDateTime.now()): Command? = router().parse(input, now)

    /**
     * The matchers in [MatcherOrder], with the user's [routines] and the installed [integrations];
     * built again for each request while those two are kept here.
     */
    internal fun router() = CommandRouter(
        MatcherOrder.builtIn(integrations(Slot.EARLY), integrations(Slot.LATE), Matcher("routine") { routine(it.text) }),
    )

    /** Each installed integration's requests at [slot], in the order they're asked. */
    private fun integrations(slot: Slot): List<Matcher> = integrations.map { installed ->
        Matcher("${installed.id}.${slot.name.lowercase(Locale.ROOT)}") { u ->
            installed.parser.parse(u.text, slot)?.let { Command.Integration(installed.id, it) }
        }
    }

    private fun routine(text: String): Command? =
        routines.firstOrNull { text in it.phrases }?.let { Command.Routine(it.name) }

    /** [input] the way requests are matched: lowercase, without "hey pocket", "please" and the like. */
    internal fun normalize(input: String): String = Words.normalize(input)

    /** The answer to "When is it?": "tomorrow at 3", "on friday", "at 5". */
    fun eventTime(answer: String, now: LocalDateTime = LocalDateTime.now()): EventTime? = CalendarMatchers.eventTime(answer, now)

    /**
     * The answer to "When should I remind you?": "at 5", "in ten minutes", "tomorrow", or a bare
     * "5 pm". Null when it doesn't say a time.
     */
    fun reminderTime(answer: String, now: LocalDateTime = LocalDateTime.now()): ReminderTime? = ReminderMatchers.reminderTime(answer, now)

    /** "Remind me" said alone, then what it's about: the whole request again, with the answer in it. */
    fun reminderAbout(answer: String, now: LocalDateTime = LocalDateTime.now()): Command.Remind = ReminderMatchers.reminderAbout(answer, now)
}
