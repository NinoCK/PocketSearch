package com.bestassistant.skills

import com.bestassistant.calendar.CalendarStore
import com.bestassistant.commands.Command
import com.bestassistant.commands.route.CommandRouter
import com.bestassistant.commands.route.MatcherOrder
import com.bestassistant.device.CommandRunner
import com.bestassistant.integrations.homeassistant.HomeAssistantIntegration
import com.bestassistant.integrations.homeassistant.HomeRequests
import com.bestassistant.phone.CallHistory
import com.bestassistant.run.InfoReplies
import com.bestassistant.speech.Responder

/**
 * A [SkillHost] with the app's real words, requests understood as with Home Assistant installed,
 * and [lookups] when a test gives them; anything else a skill reaches for fails the test.
 */
open class FakeHost(
    override val texts: Texts = StringsXml(),
    private val lookups: InfoReplies.Sources? = null,
) : SkillHost {
    private val router = CommandRouter(MatcherOrder.installed(listOf(HomeAssistantIntegration.ID to HomeRequests)))

    override fun phoneClock(hour: Int, minute: Int): String = texts.clock(hour, minute)
    override val sources: InfoReplies.Sources get() = lookups ?: unused()
    override fun parse(text: String): Command? = router.parse(text)
    override val calendar: CalendarStore get() = unused()
    override val calls: CallHistory get() = unused()
    override val commands: CommandRunner get() = unused()
    override val responder: Responder get() = unused()

    private fun unused(): Nothing = error("Not used by this test")
}
