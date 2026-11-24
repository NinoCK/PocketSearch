package com.bestassistant.commands.route

import com.bestassistant.commands.CommandParser
import com.bestassistant.commands.Spoken
import java.time.LocalDateTime

/** One request as typed or said at [now], with the forms matchers read it in, each worked out once. */
class Utterance(val raw: String, val now: LocalDateTime) {

    /** Lower case, without the punctuation and politeness ("please", "can you") around the request. */
    val text: String by lazy { CommandParser.normalize(raw) }

    val words: List<String> by lazy { text.split(' ').filter { it.isNotEmpty() } }

    /** [text] with numbers in figures: "twenty five" is "25". */
    val digitized: String by lazy { Spoken.digitize(text) }
}
