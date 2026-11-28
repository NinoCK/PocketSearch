package com.bestassistant.commands

import com.bestassistant.commands.match.RoutineTrigger
import com.bestassistant.commands.route.CommandRouter
import com.bestassistant.commands.route.MatcherOrder
import com.bestassistant.integrations.homeassistant.HomeAssistantIntegration
import com.bestassistant.integrations.homeassistant.HomeRequests
import com.bestassistant.skills.FakeHost
import com.bestassistant.skills.SkillRegistry
import com.bestassistant.skills.builtInSkills
import com.bestassistant.skills.isInformation
import com.bestassistant.skills.isSelfContained
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/** What the app's skills make of what the parser read: which requests are information and which run on their own. */
class CommandSkillsTest {

    /** Saturday 17 Oct 2026, 08:15 in the morning. */
    private val morning = LocalDateTime.of(2026, 10, 17, 8, 15)

    /** The user's routines; none unless a test sets some up. */
    private val routines = emptyList<RoutineTrigger>()

    /** With Home Assistant installed, so none of these end up as smart-home requests. */
    private fun parse(text: String, now: LocalDateTime = morning) =
        CommandRouter(MatcherOrder.installed(listOf(HomeAssistantIntegration.ID to HomeRequests), routines)).parse(text, now)

    @Test
    fun informationIsNotRunOnItsOwn() {
        val skills = SkillRegistry(builtInSkills(FakeHost()))
        for (command in listOf(parse("battery"), parse("define serendipity"), parse("who called me"), parse("100 dollars in euros"))) {
            assertTrue("$command", command!!.isInformation(skills) && !command.isSelfContained(skills))
        }
        for (command in listOf(parse("flip a coin"), parse("silent mode"), parse("add dentist tomorrow at 3"), parse("call back"))) {
            assertTrue("$command", command!!.isSelfContained(skills))
        }
    }
}
