package com.bestassistant.skills

import com.bestassistant.commands.Command
import com.bestassistant.commands.route.Matcher
import com.bestassistant.integration.Step
import com.fastsearch.data.Contact
import kotlin.reflect.KClass

/** A [Skill] put together from its parts, which is how most skills are written: see [skillOf]. */
class SkillOf<C : Command>(
    override val id: String,
    override val type: KClass<C>,
    override val kind: Kind,
    override val matchers: List<Matcher>,
    private val requirements: Set<Requirement>,
    private val replyTo: (C, Contact?) -> String?,
    private val answerTo: (suspend (C) -> String?)?,
    private val planFor: (C, Contact?) -> Step,
) : Skill<C> {
    override fun needs(c: C): Set<Requirement> = requirements
    override fun plan(c: C, contact: Contact?): Step = planFor(c, contact)
    override fun reply(c: C, contact: Contact?): String? = replyTo(c, contact)
    override suspend fun answer(c: C): String? = answerTo?.invoke(c)
}

/**
 * The skill for commands of type [C]: found by [matchers], needing [needs], run by [plan], and
 * [reply] said once it has run (nothing when the plan's step says it itself).
 */
inline fun <reified C : Command> skillOf(
    id: String,
    kind: Kind = Kind.ACTION,
    matchers: List<Matcher> = emptyList(),
    needs: Set<Requirement> = emptySet(),
    noinline reply: (C, Contact?) -> String? = { _, _ -> null },
    noinline answer: (suspend (C) -> String?)? = null,
    noinline plan: (C, Contact?) -> Step,
): Skill<C> = SkillOf(id, C::class, kind, matchers, needs, reply, answer, plan)
