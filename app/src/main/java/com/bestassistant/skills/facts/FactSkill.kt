package com.bestassistant.skills.facts

import com.bestassistant.commands.Command
import com.bestassistant.integration.Step
import com.bestassistant.skills.Kind
import com.bestassistant.skills.Skill
import com.bestassistant.skills.SkillHost
import com.bestassistant.skills.SkillRegistry
import com.fastsearch.R
import com.fastsearch.assist.FactUi
import com.fastsearch.data.Contact

/** An answer of one line that has to be looked up (sunset, where the phone is): shown on a card and read out. */
abstract class FactSkill<C : Command>(protected val host: SkillHost) : Skill<C> {

    final override val kind = Kind.INFORMATION

    // Shown on its card: nothing to run.
    final override fun plan(c: C, contact: Contact?): Step = Step.Done(null)

    // Answered once it has been looked up.
    final override fun reply(c: C, contact: Contact?): String? = null

    final override suspend fun answer(c: C): String? = fromLoaded(c, load(c, host.sources.hasLocation()))

    /** The answer for [c], or why there is none; [located]: location access is granted. */
    abstract suspend fun load(c: C, located: Boolean): FactUi

    /** What is said for what the card shows; null while it's loading, or still showing an earlier question. */
    fun fromLoaded(c: Command, fact: FactUi): String? = when {
        fact.command != c -> null
        // Precise location was just allowed: a better answer is on its way.
        fact is FactUi.Ready -> if (!fact.precise && host.sources.hasPreciseLocation()) null else fact.spoken
        fact is FactUi.Failed -> fact.message
        // Just allowed: the answer is on its way.
        fact is FactUi.NeedsLocation -> if (host.sources.hasLocation()) null else host.texts.get(R.string.error_location_permission)
        else -> null
    }
}

/** The [FactSkill] that serves [command], if one does. */
@Suppress("UNCHECKED_CAST")
fun SkillRegistry.factSkill(command: Command): FactSkill<Command>? = of(command) as? FactSkill<Command>
