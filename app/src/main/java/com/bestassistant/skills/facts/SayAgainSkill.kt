package com.bestassistant.skills.facts

import com.bestassistant.commands.Command
import com.bestassistant.commands.match.KnowledgeMatchers
import com.bestassistant.commands.route.Matcher
import com.bestassistant.integration.Step
import com.bestassistant.skills.Kind
import com.bestassistant.skills.Requirement
import com.bestassistant.skills.Skill
import com.bestassistant.skills.SkillHost
import com.fastsearch.R
import com.fastsearch.data.Contact

/** "Say that again": the last thing PocketSearch said, on screen and read out. */
class SayAgainSkill(private val host: SkillHost) : Skill<Command.SayAgain> {

    override val id = "say_again"
    override val type = Command.SayAgain::class
    override val matchers: List<Matcher> = listOf(KnowledgeMatchers.sayAgain)
    override val kind = Kind.INFORMATION

    override fun needs(c: Command.SayAgain): Set<Requirement> = emptySet()

    // Shown in its row: nothing to run.
    override fun plan(c: Command.SayAgain, contact: Contact?): Step = Step.Done(null)

    override fun reply(c: Command.SayAgain, contact: Contact?): String = host.lastSaid ?: host.texts.get(R.string.say_nothing_yet)
}
