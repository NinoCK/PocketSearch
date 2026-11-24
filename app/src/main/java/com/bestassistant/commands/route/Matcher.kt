package com.bestassistant.commands.route

import com.bestassistant.commands.Command

/** One kind of request PocketSearch understands: the [Command] in an [Utterance], or null when it isn't one. */
interface Matcher {
    /** Stable, for tests and for saying which matcher took a phrase ("timer"). */
    val id: String

    fun match(u: Utterance): Command?
}
