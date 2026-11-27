package com.bestassistant.skills.facts

import com.bestassistant.commands.Command
import com.bestassistant.commands.match.KnowledgeMatchers
import com.bestassistant.commands.route.Matcher
import com.bestassistant.integration.Step
import com.bestassistant.skills.Kind
import com.bestassistant.skills.Requirement
import com.bestassistant.skills.Skill
import com.bestassistant.skills.SkillHost
import com.bestassistant.skills.longDate
import com.fastsearch.R
import com.fastsearch.data.Contact
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

/** "How many days until Christmas", "how long since new year": counted in days (or weeks), with the date. */
class DaysUntilSkill(private val host: SkillHost) : Skill<Command.DaysUntil> {

    override val id = "daysUntil"
    override val type = Command.DaysUntil::class

    /** "dates" also finds [Command.WhatDay] ("what day is March 3rd"). */
    override val matchers: List<Matcher> = listOf(KnowledgeMatchers.dates)
    override val kind = Kind.INFORMATION

    override fun needs(c: Command.DaysUntil): Set<Requirement> = emptySet()

    // Shown in its row: nothing to run.
    override fun plan(c: Command.DaysUntil, contact: Contact?): Step = Step.Done(null)

    override fun reply(c: Command.DaysUntil, contact: Contact?): String = spoken(c, LocalDate.now())

    /** "Christmas is in 68 days, on Friday, 25 December." */
    fun spoken(c: Command.DaysUntil, today: LocalDate): String {
        val texts = host.texts
        val days = abs(ChronoUnit.DAYS.between(today, c.date)).toInt()
        val date = texts.longDate(c.date, today)
        val count = count(days, c.weeks)
        val name = c.name?.replaceFirstChar { it.titlecase(Locale.ROOT) }
        return when {
            days == 0 -> if (name != null) texts.get(R.string.say_occasion_today, name) else texts.get(R.string.say_date_today, date)
            c.since -> if (name != null) texts.get(R.string.say_occasion_ago, name, count, date) else texts.get(R.string.say_date_ago, date, count)
            days == 1 -> if (name != null) texts.get(R.string.say_occasion_tomorrow, name) else texts.get(R.string.say_date_tomorrow, date)
            name != null -> texts.get(R.string.say_occasion_in, name, count, date)
            else -> texts.get(R.string.say_date_in, count, date)
        }
    }

    /** "5 days", "9 weeks and 3 days". */
    private fun count(days: Int, weeks: Boolean): String {
        val texts = host.texts
        if (!weeks || days < 7) return texts.plural(R.plurals.spoken_days, days, days)
        val whole = texts.plural(R.plurals.spoken_weeks, days / 7, days / 7)
        return if (days % 7 == 0) whole else "$whole ${texts.get(R.string.say_and)} ${texts.plural(R.plurals.spoken_days, days % 7, days % 7)}"
    }
}
