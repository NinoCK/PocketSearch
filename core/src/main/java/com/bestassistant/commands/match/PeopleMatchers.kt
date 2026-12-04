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
    private val giveACall = Regex("^give (.+?) a (?:quick )?(?:phone )?(?:call|ring|buzz)$")
    private val makeACall = Regex("^(?:make|place|start)(?: a| an)? (?:phone |video |voice )?call (?:to|with) (.+)$")
    private val someCall = Regex("^(?:make|place)(?: a| an)? (?:phone )?call$|^call (?:someone|somebody)$")
    private val onSpeaker = Regex(" on (?:the )?(?:speaker|speakerphone|loudspeaker)$")
    private val notPeople = setOf("me", "us", "him", "her", "them", "it", "you", "myself", "everyone", "everybody")
    private val phoneNumber = Regex("^\\+?[\\d][\\d\\s().-]{2,}$")

    private fun call(said: String): Command? {
        if (someCall.matches(said)) return Command.OpenApp("phone")
        val text = said.replace(onSpeaker, "")
        (giveACall.matchEntire(text) ?: makeACall.matchEntire(text))?.let { m ->
            return m.groupValues[1].trim().takeIf { it !in notPeople }?.let(Command::Call)
        }
        // "call mom back" is calling mom.
        val who = callPattern.matchEntire(text)?.groupValues?.get(1)?.trim()?.removeSuffix(" back")?.trim() ?: return null
        if (who.isEmpty() || who in setOf("me", "back", "it", "them")) return null
        if (phoneNumber.matches(who)) return Command.DialNumber(who.filter { it.isDigit() || it == '+' })
        return Command.Call(who)
    }

    /** What comes between who a message is for and what it says. */
    private const val SAYING = "(?:(?: to say| and say| and tell (?:him|her|them)| saying| that says)(?: that)?| that| with the message| with|:)"
    private const val A_MESSAGE = "(?:a |an )?(?:new |quick )?(?:text|message|sms|msg)(?: message)?"
    private val messagePattern = Regex("^(?:text|message|msg|sms|(?:send|write|compose) $A_MESSAGE to|send) (.+?)(?:$SAYING (.+))?$")
    private val messageTo = Regex("^(?:send|write|compose) $A_MESSAGE to ")

    /** "send mom a message saying i'm late", "tell mom that i'm late", "let mom know i'm late". */
    private val sendPerson = Regex("^(?:send|write|drop) (.+?) an? (?:new |quick )?(?:text|message|sms|msg)(?: message)?(?:$SAYING (.+))?$")
    private val tellPerson = Regex("^tell (.+?) that (.+)$")
    private val letKnow = Regex("^let (.+?) know (?:that )?(.+)$")
    private val someMessage = Regex("^(?:send|write|compose) $A_MESSAGE$|^(?:text|message) (?:someone|somebody)$")

    /**
     * Where a message starts when nothing announces it: "text mom i'm late", "tell alex happy
     * birthday". Only words that begin a sentence and aren't in anyone's name.
     */
    private val unannounced = Regex(
        "^(.+?) ((?:i|i'm|im|i'll|i've|i'd|we|we're|we'll|we've|can you|can we|could you|will you|do you|did you|are you|is it|where|where's|" +
            "what|what's|when|when's|why|how|how's|please|happy|thank you|thanks for|sorry|good (?:morning|night|luck|afternoon|evening)|" +
            "see you|let's|it's|that's|there's|you|you're|don't|on my way|call me|come|running late|yes|no) .+|" +
            "on my way|running late|thank you|thanks|sorry|yes|no|hi|hello|good (?:morning|night)|call me)$",
    )

    private fun message(text: String): Command? {
        if (someMessage.matches(text)) return Command.OpenApp("messages")
        val told = sendPerson.matchEntire(text) ?: tellPerson.matchEntire(text) ?: letKnow.matchEntire(text)
            ?: text.takeIf { it.startsWith("tell ") }?.let { unannounced.matchEntire(it.removePrefix("tell ")) }
        if (told != null) return messageTo(told.groupValues[1], told.groupValues[2])

        val m = messagePattern.matchEntire(text) ?: return null
        if (m.groupValues[2].isEmpty()) {
            unannounced.matchEntire(m.groupValues[1])?.let { return messageTo(it.groupValues[1], it.groupValues[2]) }
            // A bare "send" only counts with a message ("send alex the report" isn't one).
            if (text.startsWith("send ") && !messageTo.containsMatchIn(text)) return null
        }
        return messageTo(m.groupValues[1], m.groupValues[2])
    }

    private fun messageTo(person: String, body: String): Command? {
        val who = person.trim()
        if (who.isEmpty() || who in notPeople) return null
        return Command.Message(who, body.trim().takeIf { it.isNotEmpty() })
    }
}
