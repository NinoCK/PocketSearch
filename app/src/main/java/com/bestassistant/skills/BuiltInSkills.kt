package com.bestassistant.skills

import com.bestassistant.skills.calendar.AddEventSkill
import com.bestassistant.skills.calendar.AgendaSkill
import com.bestassistant.skills.calendar.NextEventSkill
import com.bestassistant.skills.calls.CallBackSkill
import com.bestassistant.skills.calls.MissedCallsSkill
import com.bestassistant.skills.clock.ClockSkills
import com.bestassistant.skills.device.DeviceSkills
import com.bestassistant.skills.facts.ChanceSkill
import com.bestassistant.skills.facts.ClockSkill
import com.bestassistant.skills.facts.ConvertSkill
import com.bestassistant.skills.facts.CurrencySkill
import com.bestassistant.skills.facts.DaysUntilSkill
import com.bestassistant.skills.facts.SayAgainSkill
import com.bestassistant.skills.facts.SunSkill
import com.bestassistant.skills.facts.WhatDaySkill
import com.bestassistant.skills.integrations.IntegrationSkill
import com.bestassistant.skills.knowledge.DefineSkill
import com.bestassistant.skills.knowledge.LookupSkill
import com.bestassistant.skills.knowledge.SpellSkill
import com.bestassistant.skills.media.MediaSkills
import com.bestassistant.skills.namedays.NameDaySkill
import com.bestassistant.skills.namedays.NameDaysSkill
import com.bestassistant.skills.people.PeopleSkills
import com.bestassistant.skills.places.PlaceSkills
import com.bestassistant.skills.places.WhereAmISkill
import com.bestassistant.skills.reminders.ReminderSkills
import com.bestassistant.skills.routines.RoutineSkill
import com.bestassistant.skills.search.SearchSkills
import com.bestassistant.skills.weather.WeatherSkill

/** Every skill the assistant has: one for each kind of command. */
fun builtInSkills(host: SkillHost): List<Skill<*>> = listOf<Skill<*>>(
    WeatherSkill(host),
    LookupSkill(host),
    DefineSkill(host),
    SpellSkill(host),
    SunSkill(host),
    SayAgainSkill(host),
    WhereAmISkill(host),
    ClockSkill(host),
    ConvertSkill(host),
    CurrencySkill(host),
    DaysUntilSkill(host),
    WhatDaySkill(host),
    ChanceSkill(host),
    NameDaysSkill(host),
    NameDaySkill(host),
    AgendaSkill(host),
    NextEventSkill(host),
    AddEventSkill(host),
    MissedCallsSkill(host),
    CallBackSkill(host),
    RoutineSkill(host),
    IntegrationSkill(host),
) + ClockSkills(host).all +
    DeviceSkills(host).all +
    MediaSkills(host).all +
    PeopleSkills(host).all +
    PlaceSkills(host).all +
    ReminderSkills(host).all +
    SearchSkills(host).all
