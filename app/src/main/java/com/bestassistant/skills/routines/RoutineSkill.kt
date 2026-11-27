package com.bestassistant.skills.routines

import com.bestassistant.commands.Command
import com.bestassistant.commands.match.RoutineMatcher
import com.bestassistant.commands.route.Matcher
import com.bestassistant.integration.Step
import com.bestassistant.skills.Kind
import com.bestassistant.skills.Requirement
import com.bestassistant.skills.Skill
import com.bestassistant.skills.SkillHost
import com.fastsearch.data.Contact
import kotlin.reflect.KClass

/**
 * "Good morning": a routine the user set up in settings. Its phrases come before everything else;
 * its steps are run one by one (each by its own skill), so there is nothing to plan or say here,
 * and what it needs is what its steps need.
 */
class RoutineSkill(private val host: SkillHost) : Skill<Command.Routine> {

    override val id: String = "routine"
    override val type: KClass<Command.Routine> = Command.Routine::class
    override val kind: Kind = Kind.ACTION

    /** The user's routines as they are now. */
    override val matchers: List<Matcher> get() = listOf(RoutineMatcher(host.routines))

    override fun needs(c: Command.Routine): Set<Requirement> = emptySet()

    override fun plan(c: Command.Routine, contact: Contact?): Step = Step.Done(null)

    override fun reply(c: Command.Routine, contact: Contact?): String? = null
}
