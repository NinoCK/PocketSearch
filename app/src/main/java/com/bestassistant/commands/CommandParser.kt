package com.bestassistant.commands

import com.bestassistant.commands.match.CalendarMatchers
import com.bestassistant.commands.match.ReminderMatchers
import com.bestassistant.commands.match.Words
import java.time.LocalDateTime

/**
 * How requests are read, for what isn't a whole request: answers to "When is it?" and "When should
 * I remind you?", and text the way matchers see it. Whole requests are the app's `CommandRouter`'s.
 *
 * Deliberately rule-based: every phrase that works is one a matcher in `commands/match` accepts,
 * so the same words always do the same thing. Matchers are strict about leftover words, so "alarm
 * clock app" or "call of duty" stay searches instead of turning into commands.
 */
object CommandParser {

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
