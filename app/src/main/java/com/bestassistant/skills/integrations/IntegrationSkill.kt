package com.bestassistant.skills.integrations

import com.bestassistant.commands.Command
import com.bestassistant.commands.match.IntegrationMatcher
import com.bestassistant.commands.route.Matcher
import com.bestassistant.device.planIntegration
import com.bestassistant.integration.Integration
import com.bestassistant.integration.Slot
import com.bestassistant.integration.Step
import com.bestassistant.integrations.Integrations
import com.bestassistant.skills.Kind
import com.bestassistant.skills.Requirement
import com.bestassistant.skills.Skill
import com.bestassistant.skills.SkillHost
import com.fastsearch.R
import com.fastsearch.data.Contact
import kotlin.reflect.KClass

/**
 * The requests installed integrations add ("turn on the kitchen light" for Home Assistant): found
 * by their own parsers, and run by the integration that found them, looked up by its id when the
 * request runs. One that has been removed since says so.
 */
class IntegrationSkill(private val host: SkillHost) : Skill<Command.Integration> {

    override val id: String = "integration"
    override val type: KClass<Command.Integration> = Command.Integration::class
    override val kind: Kind = Kind.ACTION

    /** The installed integrations' matchers at [slot] of PocketSearch's own order. */
    fun matchers(slot: Slot): List<Matcher> = matchers(host.integrations, slot)

    /** Every integration's matchers, early ones first; where they go in the order is [Slot]'s to say. */
    override val matchers: List<Matcher> get() = matchers(Slot.EARLY) + matchers(Slot.LATE)

    override fun needs(c: Command.Integration): Set<Requirement> = emptySet()

    override fun plan(c: Command.Integration, contact: Contact?): Step =
        planIntegration(c, { id -> host.integrations.firstOrNull { it.id == id } }) { host.texts.get(R.string.error_integration_removed) }

    /** Integrations answer for themselves, in their steps. */
    override fun reply(c: Command.Integration, contact: Contact?): String? = null

    companion object {
        /**
         * Each of [integrations] that adds requests, in [Integrations.ORDER], asked at [slot]: what
         * [com.bestassistant.commands.route.MatcherOrder.builtIn] takes for its integrations.
         */
        fun matchers(integrations: List<Integration>, slot: Slot): List<Matcher> =
            Integrations.inOrder(integrations).mapNotNull { integration ->
                integration.parser?.let { parser -> IntegrationMatcher(integration.id, parser, slot) }
            }
    }
}
