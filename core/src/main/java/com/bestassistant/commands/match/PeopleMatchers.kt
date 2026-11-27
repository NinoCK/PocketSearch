package com.bestassistant.commands.match

import com.bestassistant.commands.Command
import com.bestassistant.commands.route.Matcher

/** Calling and texting people, and the call history ("who called me", "call back"). */
object PeopleMatchers {

    val calls: Matcher = Matcher("calls") { calls(it.text) }
    val call: Matcher = Matcher("call") { call(it.text) }
    val message: Matcher = Matcher("message") { message(it.text) }

    private val missedCalls = setOf(
        "who called me", "who called", "who called me today", "who just called", "who just called me", "who called me earlier",
        "who called me last", "who was the last person to call me", "who was the last caller", "who was that calling",
        "missed calls", "missed call", "my missed calls", "any missed calls", "show my missed calls", "show missed calls",
        "show me my missed calls", "check missed calls", "check my missed calls", "read my missed calls", "do i have any missed calls",
        "did i miss any calls", "did i miss a call", "did i miss any phone calls", "have i missed any calls", "did anyone call",
        "did anyone call me", "did somebody call", "did somebody call me", "did someone call", "did someone call me", "has anyone called",
        "has anyone called me", "has anybody called me", "did anybody call me", "last call", "my last call", "who rang me", "who rang",
        "who's been calling me", "who has been calling me", "recent calls", "my recent calls", "who tried to call me",
    )
    private val callBack = Regex(
        "^(?:call (?:them |him |her |it |that number |the last number |the last caller |the last missed call |my last missed call |the missed call |" +
            "whoever called |whoever that was )?back|call back(?: (?:the|my) (?:last )?(?:missed )?(?:call|caller|number))?|" +
            "return (?:the |my |that )?(?:last )?(?:missed )?(?:phone )?call|call (?:the|my) last (?:missed )?(?:call|caller)|" +
            "call the person who (?:just )?called(?: me)?|call whoever (?:just )?called(?: me)?)$",
    )
    private val redial = Regex(
        "^(?:redial|redial (?:the |that )?(?:last )?number|call (?:the |that )?last number(?: (?:again|i called|i dialed|i dialled))?|" +
            "call that number again|call the last person i called|call again)$",
    )

    /** "who called me", "call back", "redial". */
    private fun calls(text: String): Command? = when {
        text in missedCalls -> Command.MissedCalls
        callBack.matches(text) -> Command.CallBack()
        redial.matches(text) -> Command.CallBack(redial = true)
        else -> null
    }

    private val callPattern = Regex("^(?:call|phone|ring|dial|facetime|video call)(?: up)? (.+?)(?: (?:on|at) (?:their |his |her )?(?:mobile|cell|work|home|phone))?$")
    private val phoneNumber = Regex("^\\+?[\\d][\\d\\s().-]{2,}$")

    private fun call(text: String): Command? {
        // "call mom back" is calling mom.
        val who = callPattern.matchEntire(text)?.groupValues?.get(1)?.trim()?.removeSuffix(" back")?.trim() ?: return null
        if (who.isEmpty() || who in setOf("me", "back", "it", "them")) return null
        if (phoneNumber.matches(who)) return Command.DialNumber(who.filter { it.isDigit() || it == '+' })
        return Command.Call(who)
    }

    private val messagePattern = Regex(
        "^(?:text|message|msg|sms|send (?:a |an )?(?:text|message|sms|msg)(?: message)? to|send) (.+?)" +
            "(?:(?: saying| that says| that| with the message| with|:) (.+))?$",
    )

    private fun message(text: String): Command? {
        val m = messagePattern.matchEntire(text) ?: return null
        // A bare "send" only counts with a message body ("send mom i'm on my way" is too ambiguous).
        if (text.startsWith("send ") && !text.startsWith("send a") && m.groupValues[2].isEmpty()) return null
        val who = m.groupValues[1].trim()
        if (who.isEmpty()) return null
        return Command.Message(who, m.groupValues[2].trim().takeIf { it.isNotEmpty() })
    }
}
