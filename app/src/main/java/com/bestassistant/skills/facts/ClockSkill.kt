package com.bestassistant.skills.facts

import com.bestassistant.commands.Command
import com.bestassistant.commands.match.KnowledgeMatchers
import com.bestassistant.commands.route.Matcher
import com.bestassistant.device.TimeText
import com.bestassistant.integration.Step
import com.bestassistant.skills.Kind
import com.bestassistant.skills.Requirement
import com.bestassistant.skills.Skill
import com.bestassistant.skills.SkillHost
import com.bestassistant.skills.spokenDuration
import com.fastsearch.R
import com.fastsearch.data.Contact
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.roundToInt

/**
 * "What time is it", "time in Tokyo": the time here or somewhere else, and how far ahead or behind
 * that is. [date] reads a day out ("Saturday, October 17") the way the phone's locale writes it.
 */
class ClockSkill(
    private val host: SkillHost,
    private val date: (ZonedDateTime) -> String = { TimeText.date(it) },
) : Skill<Command.Clock> {

    override val id = "clock"
    override val type = Command.Clock::class
    override val matchers: List<Matcher> = listOf(KnowledgeMatchers.clock)
    override val kind = Kind.INFORMATION

    override fun needs(c: Command.Clock): Set<Requirement> = emptySet()

    // Shown in its row: nothing to run.
    override fun plan(c: Command.Clock, contact: Contact?): Step = Step.Done(null)

    override fun reply(c: Command.Clock, contact: Contact?): String = spoken(c, Instant.now(), ZoneId.systemDefault())

    /** "It is 8:15 on Saturday, October 17." or "It is 14:15 in Tokyo. That is 6 hours ahead of you." */
    fun spoken(c: Command.Clock, now: Instant, here: ZoneId): String {
        val texts = host.texts
        val zone = c.zone ?: here
        val at = now.atZone(zone)
        val time = texts.clock(at.hour, at.minute)
        if (c.zone == null) return texts.get(R.string.say_time_here, time, date(at))
        val hours = (zone.rules.getOffset(now).totalSeconds - here.rules.getOffset(now).totalSeconds) / 3600.0
        val place = c.place ?: zone.id
        val difference = when {
            hours == 0.0 -> texts.get(R.string.say_time_same)
            hours > 0 -> texts.get(R.string.say_time_ahead, spokenHours(hours))
            else -> texts.get(R.string.say_time_behind, spokenHours(-hours))
        }
        return "${texts.get(R.string.say_time_in, place, time)} $difference"
    }

    private fun spokenHours(hours: Double): String = host.texts.spokenDuration((hours * 3600).roundToInt())
}
