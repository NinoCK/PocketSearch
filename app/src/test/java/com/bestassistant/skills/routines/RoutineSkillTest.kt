package com.bestassistant.skills.routines

import com.bestassistant.commands.Command
import com.bestassistant.commands.CommandParser
import com.bestassistant.commands.route.Utterance
import com.bestassistant.integration.Step
import com.bestassistant.skills.MORNING
import com.bestassistant.skills.assertPhrases
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutineSkillTest {

    private val routine = routineSkill()

    @After
    fun forgetRoutines() {
        CommandParser.routines = emptyList()
    }

    @Test
    fun phrases() {
        CommandParser.routines = listOf(CommandParser.RoutineTrigger("Good morning", setOf("good morning", "morning routine")))
        assertPhrases(
            listOf(routine),
            mapOf(
                "good morning" to Command.Routine("Good morning"),
                "Hey Pocket, good morning!" to Command.Routine("Good morning"),
                "morning routine" to Command.Routine("Good morning"),
            ),
        )
        CommandParser.routines = emptyList()
        assertNull(routine.matchers.single().match(Utterance("good morning", MORNING)))
        assertTrue(CommandParser.parse("good morning", MORNING) !is Command.Routine)
    }

    @Test
    fun stepsAreRunOneByOneElsewhere() {
        assertEquals(Step.Done(null), routine.plan(Command.Routine("Good morning"), null))
        assertNull(routine.reply(Command.Routine("Good morning"), null))
    }
}
