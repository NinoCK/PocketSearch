package com.bestassistant.skills.places

import com.bestassistant.commands.Command
import com.bestassistant.commands.match.PlaceMatchers
import com.bestassistant.commands.route.Matcher
import com.bestassistant.skills.Requirement
import com.bestassistant.skills.SkillHost
import com.bestassistant.skills.facts.FactSkill
import com.fastsearch.R
import com.fastsearch.assist.FactUi

/** "Where am I": the address of where the phone is. */
class WhereAmISkill(
    host: SkillHost,
    private val whereabouts: Whereabouts = PhoneWhereabouts(context = { host.app }, location = { host.location }),
) : FactSkill<Command.WhereAmI>(host) {

    override val id = "where_am_i"
    override val type = Command.WhereAmI::class
    override val matchers: List<Matcher> = listOf(PlaceMatchers.whereAmI)

    override fun needs(c: Command.WhereAmI): Set<Requirement> = setOf(Requirement.LOCATION, Requirement.PRECISE_LOCATION)

    override suspend fun load(c: Command.WhereAmI, located: Boolean): FactUi {
        if (!located) return FactUi.NeedsLocation(c)
        val texts = host.texts
        val precise = host.sources.hasPreciseLocation()
        return when (val found = whereabouts.find()) {
            Whereabouts.Found.NoFix -> FactUi.Failed(c, texts.get(R.string.error_no_fix))
            Whereabouts.Found.NoAddress -> FactUi.Failed(c, texts.get(R.string.fact_no_address))
            is Whereabouts.Found.At -> FactUi.Ready(
                command = c,
                caption = texts.get(if (found.rough) R.string.here_rough else R.string.here),
                value = found.address.short,
                footnote = found.address.full,
                precise = precise,
                spoken = texts.get(if (found.rough) R.string.say_here_rough else R.string.say_here, found.address.short),
            )
        }
    }
}
