package com.bestassistant.skills.namedays

import com.bestassistant.commands.Command
import com.bestassistant.commands.match.KnowledgeMatchers
import com.bestassistant.commands.route.Matcher
import com.bestassistant.integration.Step
import com.bestassistant.namedays.NameDayCalendar
import com.bestassistant.skills.Kind
import com.bestassistant.skills.Requirement
import com.bestassistant.skills.Skill
import com.bestassistant.skills.SkillHost
import com.bestassistant.skills.Texts
import com.bestassistant.skills.list
import com.fastsearch.R
import com.fastsearch.data.Contact
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "Whose name day is today": the Greek name days on a day, from [NameDayCalendar]. */
class NameDaysSkill(private val host: SkillHost) : Skill<Command.NameDays> {

    override val id = "nameDays"
    override val type = Command.NameDays::class

    /** "nameDays" also finds [Command.NameDay] ("when is Eleni's name day"). */
    override val matchers: List<Matcher> = listOf(KnowledgeMatchers.nameDays)
    override val kind = Kind.INFORMATION

    override fun needs(c: Command.NameDays): Set<Requirement> = emptySet()

    // Shown in its row: nothing to run.
    override fun plan(c: Command.NameDays, contact: Contact?): Step = Step.Done(null)

    override fun reply(c: Command.NameDays, contact: Contact?): String = spoken(c, LocalDate.now())

    /** "Today, the name days are: Konstantinos, Konstantina and Eleni." */
    fun spoken(c: Command.NameDays, today: LocalDate): String {
        val texts = host.texts
        val names = NameDayCalendar.on(c.date).map { nameShown(it.name) }
        val day = texts.nameDayWhen(c.date, today, capital = true)
        return if (names.isEmpty()) texts.get(R.string.say_nameday_none, day) else texts.get(R.string.say_namedays, day, texts.list(names))
    }
}

/** Greek names in Latin letters: "Κωνσταντίνος" is "Konstantinos". */
fun nameShown(name: String): String = NameDayCalendar.latin(name).replaceFirstChar { it.titlecase(Locale.ROOT) }

/** "today", "tomorrow", or "on 21 May". */
fun Texts.nameDayWhen(date: LocalDate, today: LocalDate, capital: Boolean): String {
    val text = when (date) {
        today -> get(R.string.nameday_today)
        today.plusDays(1) -> get(R.string.nameday_tomorrow)
        else -> get(R.string.nameday_on, date.format(DateTimeFormatter.ofPattern("d MMMM", locale)))
    }
    return if (capital) text.replaceFirstChar { it.titlecase(Locale.getDefault()) } else text
}
