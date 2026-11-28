package com.bestassistant.skills.routines

import com.bestassistant.commands.Command
import com.bestassistant.commands.match.RoutineTrigger
import com.bestassistant.commands.route.CommandRouter
import com.bestassistant.commands.route.MatcherOrder
import com.bestassistant.commands.route.Utterance
import com.bestassistant.integration.Step
import com.bestassistant.integrations.homeassistant.HomeAssistantIntegration
import com.bestassistant.integrations.homeassistant.HomeRequests
import com.bestassistant.skills.FakeHost
import com.bestassistant.skills.MORNING
import com.bestassistant.skills.assertPhrases
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutineSkillTest {

    private val goodMorning = listOf(RoutineTrigger("Good morning", setOf("good morning", "morning routine")))
    private val routine = RoutineSkill(FakeHost(routines = goodMorning))

    @Test
    fun phrases() {
        assertPhrases(
            listOf(routine),
            mapOf(
                "good morning" to Command.Routine("Good morning"),
                "Hey Pocket, good morning!" to Command.Routine("Good morning"),
                "morning routine" to Command.Routine("Good morning"),
            ),
            router = CommandRouter(MatcherOrder.installed(listOf(HomeAssistantIntegration.ID to HomeRequests), goodMorning)),
        )
        // Without the routine, the same words are something else, or nothing.
        assertNull(RoutineSkill(FakeHost()).matchers.single().match(Utterance("good morning", MORNING)))
        val withoutIt = CommandRouter(MatcherOrder.installed(listOf(HomeAssistantIntegration.ID to HomeRequests)))
        assertTrue(withoutIt.parse("good morning", MORNING) !is Command.Routine)
    }

    @Test
    fun stepsAreRunOneByOneElsewhere() {
        assertEquals(Step.Done(null), routine.plan(Command.Routine("Good morning"), null))
        assertNull(routine.reply(Command.Routine("Good morning"), null))
    }
}
