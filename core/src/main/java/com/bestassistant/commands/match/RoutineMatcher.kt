package com.bestassistant.commands.match

import com.bestassistant.commands.Command
import com.bestassistant.commands.route.Matcher
import com.bestassistant.commands.route.Utterance

/** A routine the user set up: what it's called, and the [phrases] that run it (already normalised). */
class RoutineTrigger(val name: String, val phrases: Set<String>)

/** The user's [routines]: saying one of a routine's phrases runs it. */
class RoutineMatcher(private val routines: List<RoutineTrigger>) : Matcher {

    override val id = "routine"

    override fun match(u: Utterance): Command? = routine(u.text)

    private fun routine(text: String): Command? =
        routines.firstOrNull { text in it.phrases }?.let { Command.Routine(it.name) }

    override fun toString() = id
}
