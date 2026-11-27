package com.bestassistant.skills.integrations

import com.bestassistant.commands.Command
import com.bestassistant.commands.route.CommandRouter
import com.bestassistant.commands.route.MatcherOrder
import com.bestassistant.commands.route.Utterance
import com.bestassistant.integration.Integration
import com.bestassistant.integration.Request
import com.bestassistant.integration.RequestParser
import com.bestassistant.integration.Setting
import com.bestassistant.integration.Slot
import com.bestassistant.integration.Step
import com.bestassistant.integrations.homeassistant.HomeAssistantIntegration
import com.bestassistant.integrations.homeassistant.HomeRequests
import com.bestassistant.integrations.tasker.TaskRequest
import com.bestassistant.integrations.tasker.TaskRequests
import com.bestassistant.integrations.tasker.TaskerIntegration
import com.bestassistant.skills.FakeHost
import com.bestassistant.skills.Kind
import com.bestassistant.skills.MORNING
import com.bestassistant.skills.assertPhrases
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IntegrationSkillTest {

    /** An installed integration as PocketSearch sees it: its [id], its [parser], and what running a request does. */
    private class Installed(override val id: String, override val parser: RequestParser?, private val done: String = "") : Integration {
        override val name: String = id
        override val description: String = ""
        override val icon: Int = 0
        override val summary: Flow<String> = flowOf("")
        override fun settings(): List<Setting> = emptyList()
        override fun plan(request: Request): Step = Step.Done(done)
    }

    private object LightsOn : Request

    private val lights = Installed(
        "lights",
        RequestParser { text, slot -> LightsOn.takeIf { text == if (slot == Slot.EARLY) "lights on" else "lights up" } },
        done = "Lights on",
    )
    private var installed: List<Integration> = listOf(lights)
    private val skill = IntegrationSkill(object : FakeHost() {
        override val integrations: List<Integration> get() = installed
    })

    @Test
    fun matchersAtEachSlot() {
        fun match(text: String, slot: Slot) = skill.matchers(slot).firstNotNullOfOrNull { it.match(Utterance(text, MORNING)) }
        assertEquals(Command.Integration("lights", LightsOn), match("lights on", Slot.EARLY))
        assertNull(match("lights on", Slot.LATE))
        assertEquals(Command.Integration("lights", LightsOn), match("Lights up!", Slot.LATE))
        assertEquals(listOf("lights.early", "lights.late"), skill.matchers.map { it.id })
        // Integrations that add no requests have no matchers.
        installed = listOf(Installed("music only", parser = null), lights)
        assertEquals(1, skill.matchers(Slot.EARLY).size)
    }

    /** In the order requests are matched in, whatever the order they were installed in. */
    @Test
    fun matchersInTheIntegrationsOrder() {
        installed = listOf(Installed(HomeAssistantIntegration.ID, HomeRequests), Installed(TaskerIntegration.ID, TaskRequests))
        assertEquals(listOf("${TaskerIntegration.ID}.early", "${HomeAssistantIntegration.ID}.early"), skill.matchers(Slot.EARLY).map { it.id })
    }

    @Test
    fun runsByTheIntegrationThatFoundIt() {
        assertEquals(Kind.ACTION, skill.kind)
        assertEquals(Step.Done("Lights on"), skill.plan(Command.Integration("lights", LightsOn), null))
        // Integrations answer for themselves.
        assertNull(skill.reply(Command.Integration("lights", LightsOn), null))
    }

    @Test
    fun removedIntegration() {
        installed = emptyList()
        assertEquals(Step.Failed("That needs an integration that is no longer installed."), skill.plan(Command.Integration("lights", LightsOn), null))
    }

    @Test
    fun phrases() {
        installed = listOf(Installed(TaskerIntegration.ID, TaskRequests), Installed(HomeAssistantIntegration.ID, HomeRequests))
        val router = CommandRouter(MatcherOrder.installed(listOf(TaskerIntegration.ID to TaskRequests, HomeAssistantIntegration.ID to HomeRequests)))
        assertPhrases(
            listOf(skill),
            mapOf(
                "run the task called lights out" to Command.Integration(TaskerIntegration.ID, TaskRequest("lights out")),
                "tasker good night" to Command.Integration(TaskerIntegration.ID, TaskRequest("good night")),
            ),
            router = router,
        )
        assertEquals(HomeAssistantIntegration.ID, (router.parse("turn off all the lights", MORNING) as Command.Integration).integration)
        assertEquals(
            router.parse("turn on the kitchen light", MORNING),
            skill.matchers.firstNotNullOfOrNull { it.match(Utterance("turn on the kitchen light", MORNING)) },
        )
    }
}
