package com.bestassistant.commands.match

import com.bestassistant.commands.Command
import com.bestassistant.commands.route.Matcher
import com.bestassistant.commands.route.Utterance
import com.bestassistant.integration.RequestParser
import com.bestassistant.integration.Slot
import java.util.Locale

/**
 * An installed integration's own requests at one [slot] of the order: found by its [parser], and
 * run by the integration with the id [integration].
 */
class IntegrationMatcher(val integration: String, private val parser: RequestParser, private val slot: Slot) : Matcher {

    override val id: String = "$integration.${slot.name.lowercase(Locale.ROOT)}"

    override fun match(u: Utterance): Command? = parser.parse(u.text, slot)?.let { Command.Integration(integration, it) }

    override fun toString() = id
}
