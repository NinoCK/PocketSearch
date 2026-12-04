package com.bestassistant.commands.match

import com.bestassistant.commands.Command
import com.bestassistant.commands.ReminderTime
import com.bestassistant.commands.ReminderTimes
import com.bestassistant.commands.Spoken
import com.bestassistant.commands.match.WhenWords.whenParts
import com.bestassistant.commands.match.Words.normalize
import com.bestassistant.commands.match.Words.words
import com.bestassistant.commands.route.Matcher
import java.time.LocalDateTime

/** Reminders: setting one ("remind me at 5 to call mom"), showing and cancelling them. */
object ReminderMatchers {

    val reminder: Matcher = Matcher("reminder") { reminder(it.text, it.now) }

    private val reminderLead = Regex(
        "^(?:remind me|set (?:a |me a |up a )?reminder|create (?:a )?reminder|add (?:a )?reminder|make (?:a )?reminder|" +
            "new reminder|reminder|don't let me forget|do not let me forget|remember to|don't forget to|do not forget to)(?: (.+))?$",
    )
    private val showReminders = Regex(
        "^(?:(?:show|list|read|check|open|see|tell me)(?: me)? |what are )?(?:all )?(?:my |the )?(?:upcoming )?reminders$|" +
            "^(?:do i have any|do i have|have i got any|any|what) reminders(?: do i have| are there)?(?: for today| today)?$|^what do i need to remember$",
    )
    private val cancelReminders = Regex("^(?:cancel|delete|remove|clear|turn off|stop)(?: all)?(?: of)?(?: my| the)? reminders?$")

    private val reminderFillers = setOf("to", "that", "about", "of", "for", "me", "and", "so", "on", "at", "later")

    private fun reminder(text: String, now: LocalDateTime): Command? {
        if (showReminders.matches(text)) return Command.ShowReminders
        if (cancelReminders.matches(text)) return Command.CancelReminders
        val m = reminderLead.matchEntire(text) ?: return null
        val words = words(m.groupValues[1]).toMutableList()
        val time = reminderTime(words, now)
        while (words.isNotEmpty() && words.first() in reminderFillers) words.removeAt(0)
        while (words.isNotEmpty() && words.last() in setOf("to", "please", "and", "later")) words.removeAt(words.lastIndex)
        return Command.Remind(words.joinToString(" ").takeIf { it.isNotEmpty() }, time)
    }

    /** Finds and removes the words that say when ("in 20 minutes", "tomorrow at 9"), leaving what to remind of. */
    private fun reminderTime(words: MutableList<String>, now: LocalDateTime): ReminderTime? {
        val parts = whenParts(words, now)
        return ReminderTimes.build(now, parts.after, parts.day, parts.clock, parts.part)
    }

    /**
     * The answer to "When should I remind you?": "at 5", "in ten minutes", "tomorrow", or a bare
     * "5 pm". Null when it doesn't say a time.
     */
    fun reminderTime(answer: String, now: LocalDateTime = LocalDateTime.now()): ReminderTime? {
        val text = normalize(answer)
        // A time alone first ("5", "5 pm"); then the way a whole request reads it ("tomorrow at 9").
        Spoken.clock(text.removePrefix("at ").removePrefix("for "))?.let { return ReminderTimes.build(now, null, null, it, null) }
        return (reminder("remind me $text", now) as? Command.Remind)?.time
    }

    /** "Remind me" said alone, then what it's about: the whole request again, with the answer in it. */
    fun reminderAbout(answer: String, now: LocalDateTime = LocalDateTime.now()): Command.Remind {
        return reminder("remind me ${normalize(answer)}", now) as? Command.Remind ?: Command.Remind(answer.trim(), null)
    }
}
