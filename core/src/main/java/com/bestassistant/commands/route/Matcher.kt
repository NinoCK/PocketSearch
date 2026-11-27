package com.bestassistant.commands.route

import com.bestassistant.commands.Command

/**
 * One kind of request the assistant understands ("set a timer", "call mom"): the [Command] an
 * [Utterance] asks for, or null when it isn't one. Matchers are asked in the [CommandRouter]'s
 * order, and the first that accepts an utterance decides what it means.
 */
interface Matcher {

    /** Stable and never shown ("timer"): names the matcher in tests and in the order. */
    val id: String

    fun match(u: Utterance): Command?
}

/** A [Matcher] with the id [name] that accepts what [accept] makes a [Command] of. */
fun Matcher(name: String, accept: (Utterance) -> Command?): Matcher = object : Matcher {
    override val id = name
    override fun match(u: Utterance) = accept(u)
    override fun toString() = name
}
