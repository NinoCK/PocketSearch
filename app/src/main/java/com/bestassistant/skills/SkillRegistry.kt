package com.bestassistant.skills

import com.bestassistant.commands.Command

/** Every skill, by the command it serves: exactly one for each kind of [Command]. */
class SkillRegistry(skills: List<Skill<*>>) {

    private val byType = skills.associateBy { it.type }

    init {
        require(byType.size == skills.size) { "Two skills serve the same command" }
    }

    fun of(c: Command): Skill<*> = byType[c::class] ?: error("No skill serves ${c::class.simpleName}")
}
