package com.bestassistant.commands.route

import com.bestassistant.commands.CommandParser
import com.bestassistant.commands.Spoken
import java.time.LocalDateTime

/**
 * What the user typed or said, as each [Matcher] reads it: [raw] as it came, said at [now]. The
 * forms matchers need are worked out once, the first time one asks for them.
 */
class Utterance(val raw: String, val now: LocalDateTime) {

    /** Lowercase, without "hey pocket", "please" and the like: what matchers match. */
    val text: String by lazy { CommandParser.normalize(raw) }

    /** The words of [text]. */
    val words: List<String> by lazy { text.split(' ').filter { it.isNotEmpty() } }

    /** [text] with spoken numbers as digits: "twenty-five minutes" is "25 minutes". */
    val digitized: String by lazy { Spoken.digitize(text) }
}
