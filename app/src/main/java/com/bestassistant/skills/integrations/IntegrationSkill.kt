package com.bestassistant.skills.integrations

import com.bestassistant.commands.Command
import com.bestassistant.commands.route.Matcher
import com.bestassistant.commands.route.Utterance
import com.bestassistant.integration.Integration
import com.bestassistant.integration.RequestParser
import com.bestassistant.integration.Slot
import com.bestassistant.integration.Step
import com.bestassistant.skills.Kind
import com.bestassistant.skills.Requirement
import com.bestassistant.skills.Skill
import com.bestassistant.skills.Texts
import com.fastsearch.R
import com.fastsearch.data.Contact
import kotlin.reflect.KClass

/**
 * The requests installed integrations add ("turn on the kitchen light" for Home Assistant): found
 * by their own parsers, and run by the integration that found them, looked up by its id when the
 * request runs. One that has been removed since says so.
 */
class IntegrationSkill(
    /** The installed integrations, in the order they are asked. */
    private val installed: () -> List<Integration>,
    private val texts: Texts,
) : Skill<Command.Integration> {

    override val id: String = "integration"
    override val type: KClass<Command.Integration> = Command.Integration::class
    override val kind: Kind = Kind.ACTION

    /** Each installed integration that adds requests, asked at [slot] of PocketSearch's own order. */
    fun matchers(slot: Slot): List<Matcher> = installed().mapNotNull { integration ->
        integration.parser?.let { parser -> SlotMatcher(integration.id, parser, slot) }
    }

    /** Every integration's matchers, early ones first; where they go in the order is [Slot]'s to say. */
    override val matchers: List<Matcher> get() = matchers(Slot.EARLY) + matchers(Slot.LATE)

    override fun needs(c: Command.Integration): Set<Requirement> = emptySet()

    override fun plan(c: Command.Integration, contact: Contact?): Step =
        installed().firstOrNull { it.id == c.integration }?.plan(c.request) ?: Step.Failed(texts.get(R.string.error_integration_removed))

    /** Integrations answer for themselves, in their steps. */
    override fun reply(c: Command.Integration, contact: Contact?): String? = null

    private class SlotMatcher(private val integration: String, private val parser: RequestParser, private val slot: Slot) : Matcher {
        override val id: String = "integration.$integration.${slot.name.lowercase()}"
        override fun match(u: Utterance): Command? = parser.parse(u.text, slot)?.let { Command.Integration(integration, it) }
    }
}
