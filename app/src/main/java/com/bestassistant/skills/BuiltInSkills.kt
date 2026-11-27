package com.bestassistant.skills

import com.bestassistant.skills.facts.ChanceSkill
import com.bestassistant.skills.facts.ClockSkill
import com.bestassistant.skills.facts.ConvertSkill
import com.bestassistant.skills.facts.CurrencySkill
import com.bestassistant.skills.facts.DaysUntilSkill
import com.bestassistant.skills.facts.WhatDaySkill
import com.bestassistant.skills.knowledge.DefineSkill
import com.bestassistant.skills.knowledge.LookupSkill
import com.bestassistant.skills.knowledge.SpellSkill
import com.bestassistant.skills.namedays.NameDaySkill
import com.bestassistant.skills.namedays.NameDaysSkill
import com.bestassistant.skills.weather.WeatherSkill

/** Every skill the assistant has; [LegacySkill] serves the commands not yet moved into one. */
fun builtInSkills(host: SkillHost): List<Skill<*>> = listOf<Skill<*>>(
    WeatherSkill(host),
    LookupSkill(host),
    DefineSkill(host),
    SpellSkill(host),
    ClockSkill(host),
    ConvertSkill(host),
    CurrencySkill(host),
    DaysUntilSkill(host),
    WhatDaySkill(host),
    ChanceSkill(host),
    NameDaysSkill(host),
    NameDaySkill(host),
) + LegacySkill.all(host)
