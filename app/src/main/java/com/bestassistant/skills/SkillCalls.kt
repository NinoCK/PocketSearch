package com.bestassistant.skills

import com.bestassistant.commands.Command
import com.bestassistant.integration.Step
import com.fastsearch.data.Contact

/** The skill for [command], typed for it: the registry only holds skills by the command they serve. */
@Suppress("UNCHECKED_CAST")
private fun SkillRegistry.skillFor(command: Command): Skill<Command> = of(command) as Skill<Command>

/** How [command] runs, planned by its skill. */
fun SkillRegistry.plan(command: Command, contact: Contact? = null): Step = skillFor(command).plan(command, contact)

/** What is said once [command] has run. */
fun SkillRegistry.reply(command: Command, contact: Contact? = null): String? = skillFor(command).reply(command, contact)

/** The spoken answer to an information request, looked up now. */
suspend fun SkillRegistry.answer(command: Command): String? = skillFor(command).answer(command)
