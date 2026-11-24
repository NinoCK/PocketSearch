package com.bestassistant.skills

import com.bestassistant.skills.weather.WeatherSkill

/** Every skill the assistant has; [LegacySkill] serves the commands not yet moved into one. */
fun builtInSkills(host: SkillHost): List<Skill<*>> = listOf<Skill<*>>(
    WeatherSkill(host),
) + LegacySkill.all(host)
