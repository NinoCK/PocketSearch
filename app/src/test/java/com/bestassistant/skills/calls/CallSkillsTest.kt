package com.bestassistant.skills.calls

import com.bestassistant.commands.Command
import com.bestassistant.commands.route.CommandRouter
import com.bestassistant.commands.route.MatcherOrder
import com.bestassistant.commands.route.Utterance
import com.bestassistant.integration.Step
import com.bestassistant.integrations.homeassistant.HomeAssistantIntegration
import com.bestassistant.integrations.homeassistant.HomeRequests
import com.bestassistant.phone.PhoneCall
import com.bestassistant.skills.FakeHost
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

/** The call history: what finds it, and what PocketSearch says about missed calls. */
class CallSkillsTest {

    /** Saturday 17 Oct 2026, 08:15 in the morning. */
    private val morning = LocalDateTime.of(2026, 10, 17, 8, 15)
    private val host = FakeHost()
    private val missedCalls = MissedCallsSkill(host)
    private val callBack = CallBackSkill(host)
    private lateinit var locale: Locale

    private val router = CommandRouter(MatcherOrder.installed(listOf(HomeAssistantIntegration.ID to HomeRequests)))

    private fun parse(text: String) = router.parse(text, morning)

    private fun call(name: String, number: String, at: LocalDateTime, missed: Boolean = true) =
        PhoneCall(number, name, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), missed)

    @Before
    fun setUp() {
        locale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        Locale.setDefault(locale)
    }

    @Test
    fun phrases() {
        assertEquals(Command.MissedCalls, parse("who called me"))
        assertEquals(Command.MissedCalls, parse("did I miss any calls?"))
        assertEquals(Command.MissedCalls, parse("any missed calls"))
        assertEquals(Command.CallBack(), parse("call back"))
        assertEquals(Command.CallBack(), parse("call them back"))
        assertEquals(Command.CallBack(), parse("return the call"))
        assertEquals(Command.CallBack(redial = true), parse("redial"))
        assertEquals(Command.CallBack(redial = true), parse("call the last number again"))
    }

    @Test
    fun theSkillsNameTheirMatcher() {
        assertEquals(listOf("calls"), missedCalls.matchers.map { it.id })
        assertEquals(emptyList<String>(), callBack.matchers.map { it.id })
        val calls = missedCalls.matchers.single()
        assertEquals(Command.MissedCalls, calls.match(Utterance("who called me", morning)))
        assertEquals(Command.CallBack(redial = true), calls.match(Utterance("redial", morning)))
    }

    @Test
    fun missedCallReplies() {
        val alex = call("Alex", "+306900000001", morning.withHour(7).withMinute(5))
        val mom = call("Mom", "6900000002", morning.withHour(6).withMinute(40))
        val momAgain = call("Mom", "+30 690 000 0002", morning.withHour(6).withMinute(10))
        assertEquals(
            "You have 3 missed calls: Alex, today at 7:05 and Mom, 2 times, last today at 6:40.",
            missedCalls.spoken(listOf(alex, mom, momAgain), null, morning),
        )
        assertEquals("You have one missed call: Alex, today at 7:05.", missedCalls.spoken(listOf(alex), null, morning))
        val yesterday = call("Alex", "+306900000001", morning.minusDays(1).withHour(18).withMinute(30), missed = false)
        assertEquals("No missed calls today. The last call was from Alex, yesterday at 18:30.", missedCalls.spoken(emptyList(), yesterday, morning))
        assertEquals("You have no missed calls.", missedCalls.spoken(emptyList(), null, morning))
    }

    @Test
    fun answersRunNothing() {
        assertNull((missedCalls.plan(Command.MissedCalls, null) as Step.Done).confirmation)
        assertNull(missedCalls.reply(Command.MissedCalls, null))
        assertNull(callBack.reply(Command.CallBack(), null))
    }
}
