package com.bestassistant.skills

import com.bestassistant.skills.knowledge.DefineSkill
import com.bestassistant.skills.knowledge.LookupSkill
import com.bestassistant.skills.knowledge.SpellSkill
import com.bestassistant.skills.weather.WeatherSkill

/** Every skill the assistant has; [LegacySkill] serves the commands not yet moved into one. */
fun builtInSkills(host: SkillHost): List<Skill<*>> = listOf<Skill<*>>(
    WeatherSkill(host),
    LookupSkill(host),
    DefineSkill(host),
    SpellSkill(host),
) + LegacySkill.all(host)
