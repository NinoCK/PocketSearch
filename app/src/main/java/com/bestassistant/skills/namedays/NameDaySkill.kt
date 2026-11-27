package com.bestassistant.skills.namedays

import com.bestassistant.commands.Command
import com.bestassistant.commands.route.Matcher
import com.bestassistant.integration.Step
import com.bestassistant.namedays.NameDayCalendar
import com.bestassistant.skills.Kind
import com.bestassistant.skills.Requirement
import com.bestassistant.skills.Skill
import com.bestassistant.skills.SkillHost
import com.bestassistant.skills.list
import com.fastsearch.R
import com.fastsearch.data.Contact
import java.time.LocalDate

/** "When is Eleni's name day": the next days the name is celebrated. */
class NameDaySkill(private val host: SkillHost) : Skill<Command.NameDay> {

    override val id = "nameDay"
    override val type = Command.NameDay::class

    // Found by "nameDays", which [NameDaysSkill] names.
    override val matchers: List<Matcher> = emptyList()
    override val kind = Kind.INFORMATION

    override fun needs(c: Command.NameDay): Set<Requirement> = emptySet()

    // Shown in its row: nothing to run.
    override fun plan(c: Command.NameDay, contact: Contact?): Step = Step.Done(null)

    override fun reply(c: Command.NameDay, contact: Contact?): String = spoken(c, LocalDate.now())

    /** "The name Eleni is celebrated on 21 May." */
    fun spoken(c: Command.NameDay, today: LocalDate): String {
        val texts = host.texts
        val found = NameDayCalendar.find(c.name) ?: return texts.get(R.string.say_nameday_unknown, c.name)
        val dates = NameDayCalendar.next(found, today)
        val shown = nameShown(found.name)
        return when {
            dates.isEmpty() -> texts.get(R.string.say_nameday_unknown, c.name)
            dates.first() == today -> texts.get(R.string.say_nameday_today, shown)
            else -> texts.get(R.string.say_nameday, shown, texts.list(dates.map { texts.nameDayWhen(it, today, capital = false) }))
        }
    }
}
