package com.bestassistant.commands.route

import com.bestassistant.commands.Command

/** One kind of request: the [Command] for an [Utterance] it understands, or null when it doesn't. */
interface Matcher {

    /** What it's called in tests and in the matching order. */
    val id: String

    fun match(u: Utterance): Command?
}
