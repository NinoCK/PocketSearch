package com.bestassistant.skills.facts

import com.bestassistant.commands.Command
import com.bestassistant.commands.route.Matcher
import com.bestassistant.integration.Step
import com.bestassistant.skills.Kind
import com.bestassistant.skills.Requirement
import com.bestassistant.skills.Skill
import com.bestassistant.skills.SkillHost
import com.bestassistant.skills.longDate
import com.bestassistant.skills.shortDate
import com.fastsearch.R
import com.fastsearch.data.Contact
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** "What day is March 3rd", "when is Easter": the weekday of a date, or the date of an occasion. */
class WhatDaySkill(private val host: SkillHost) : Skill<Command.WhatDay> {

    override val id = "whatDay"
    override val type = Command.WhatDay::class

    // Found by "dates", which [DaysUntilSkill] names.
    override val matchers: List<Matcher> = emptyList()
    override val kind = Kind.INFORMATION

    override fun needs(c: Command.WhatDay): Set<Requirement> = emptySet()

    // Shown in its row: nothing to run.
    override fun plan(c: Command.WhatDay, contact: Contact?): Step = Step.Done(null)

    override fun reply(c: Command.WhatDay, contact: Contact?): String = spoken(c, LocalDate.now())

    /** "Christmas is on Friday, 25 December." or "3 March 2027 is a Wednesday." */
    fun spoken(c: Command.WhatDay, today: LocalDate): String {
        val texts = host.texts
        val name = c.name?.replaceFirstChar { it.titlecase(Locale.ROOT) }
        if (name != null) return texts.get(R.string.say_what_day_named, name, texts.longDate(c.date, today))
        return texts.get(R.string.say_what_day, texts.shortDate(c.date, today), c.date.dayOfWeek.getDisplayName(TextStyle.FULL, texts.locale))
    }
}
