package com.bestassistant.commands.route

import com.bestassistant.commands.CommandParser
import com.bestassistant.commands.Spoken
import java.time.LocalDateTime

/** What the user typed or said, at [now], in the forms matchers read it in; each worked out once. */
class Utterance(val raw: String, val now: LocalDateTime) {

    /** Lowercase, without "please" and the like ([CommandParser.normalize]). */
    val text: String by lazy { CommandParser.normalize(raw) }

    val words: List<String> by lazy { text.split(' ').filter { it.isNotEmpty() } }

    /** [text] with numbers as digits ("five minutes" is "5 minutes"). */
    val digitized: String by lazy { Spoken.digitize(text) }
}
